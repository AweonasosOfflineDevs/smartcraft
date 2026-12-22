package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.ExioBalance;
import net.smartgo.smartcraft.ability.ExioSongs;
import net.smartgo.smartcraft.ability.ExioUltimate;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Exio's ultimate, client side: R, the song (one continuous sound from the challenge to the end of the state, then a
 * fade-out), the osu! challenge screen, the critical points drawn on the enemies' bodies, the aimed lunge on attack,
 * hit effects and the HUD. Damage, points and timing are decided by the server.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class ExioClient {
    static final int CYAN = 0x6FE8FF, WHITE = 0xF4FDFF, ROSE = 0xFF6FB0, BLESS_GREEN = 0x5CFF7A;
    static int cooldown, phase, remaining, song = -1, hits;
    static long seed;
    static boolean serverFullSet, requestPending, blessed;
    /** Piece passives: parry reserve, guard ticks left, combo stacks and ticks left, flip cooldown. */
    static float parry;
    static int guard, combo, comboLeft, flipCooldown;
    private static long pendingUntil, strikeReadyAt;
    /** Entity id -> zone bits (FRONT..RIGHT): one point (helmet) or up to four (the duel). */
    static final Map<Integer, Integer> POINTS = new HashMap<>();
    /** value = true damage (white), normal = the multiplied normal hit (orange). */
    /** start = when the combo move's blow lands (FX and numbers wait for it); fx = shape; forward = the attacker's facing. */
    private record Crit(Vec3 at, long start, float value, float normal, int fx, float second, Vec3 forward) {}
    static final int NORMAL_ORANGE = 0xFFA040;
    private record Burst(int entity, long start) {}
    private static final List<Crit> CRITS = new ArrayList<>();
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static Music music;
    private ExioClient() {}

    // ------------------------------------------------------------------ network
    public static void state(AbilityNetwork.ExioState s) {
        int before = phase; long seedBefore = seed;
        cooldown = s.cooldown(); serverFullSet = s.fullSet(); phase = s.phase(); remaining = s.remaining(); hits = s.hits();
        parry = s.parry(); guard = s.guard(); combo = s.combo(); comboLeft = s.comboLeft(); flipCooldown = s.flipCooldown(); blessed = s.blessed();
        if (s.song() >= 0) song = s.song();
        seed = s.seed();
        requestPending = false;
        if (phase == ExioUltimate.Phase.CHALLENGE.ordinal() && (before != phase || seedBefore != seed)) openChallenge();
    }
    public static void points(AbilityNetwork.ExioPoints p) {
        POINTS.clear();
        for (int i = 0; i < p.entities().length; i++) if (p.entities()[i] >= 0) POINTS.put(p.entities()[i], (int)p.zones()[i]);
    }
    public static void end(AbilityNetwork.ExioEnd e) {
        stopMusic(e.reason() == ExioUltimate.END_COMPLETED ? ExioBalance.FADE_TICKS : ExioBalance.FADE_INTERRUPTED_TICKS);
        if (Minecraft.getInstance().screen instanceof ExioChallengeScreen screen) screen.serverEnded(e.reason());
    }
    public static void fx(AbilityNetwork.ExioFx fx) {
        long now = AbilityClient.now();
        if (fx.kind() == AbilityNetwork.EXIO_FX_CRIT) {
            Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
            var level = Minecraft.getInstance().level;
            var attacker = level == null ? null : level.getEntity(fx.entity());
            Vec3 forward = attacker == null ? new Vec3(0, 0, 1) : new Vec3(at.x - attacker.getX(), 0, at.z - attacker.getZ());
            forward = forward.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : forward.normalize();
            ExioMoves.Impact impact = ExioMoves.impact(fx.entity());
            long start = impact == null ? now : Math.max(now, Math.min(now + 10, impact.at()));
            CRITS.add(new Crit(at, start, fx.value(), fx.normal(), impact == null ? ExioMoves.FX_PUNCH : impact.fx(),
                    impact == null ? 0 : impact.second(), forward));
        }
        else if (fx.kind() == AbilityNetwork.EXIO_FX_START || fx.kind() == AbilityNetwork.EXIO_FX_BLESSING) BURSTS.add(new Burst(fx.entity(), now));
        else ExioPassivesClient.fx(fx);
    }
    static void clear() {
        POINTS.clear(); CRITS.clear(); BURSTS.clear(); ExioMoves.clear(); dashTarget = -1;
        if (music != null) { music.kill(); music = null; }
        phase = 0; remaining = 0; requestPending = false;
    }

    // ------------------------------------------------------------------ music: one sound, never restarted, faded out
    static final class Music extends AbstractTickableSoundInstance {
        private int fade, fadeLeft;
        Music(SoundEvent event) {
            super(event, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            looping = false; delay = 0; volume = 1; relative = true; attenuation = SoundInstance.Attenuation.NONE; x = y = z = 0;
        }
        void fade(int ticks) { if (fade == 0 || ticks < fadeLeft) { fade = Math.max(1, ticks); fadeLeft = fade; } }
        void kill() { stop(); }
        @Override public void tick() {
            if (Minecraft.getInstance().player == null) { stop(); return; }
            if (fade > 0) { fadeLeft--; volume = Math.max(0, (float)fadeLeft / fade); if (fadeLeft <= 0) stop(); }
        }
    }
    private static void startMusic() {
        var mc = Minecraft.getInstance();
        if (music != null) music.kill();
        mc.getMusicManager().stopPlaying();
        music = new Music(ExioSongs.get(song).sound().get());
        mc.getSoundManager().play(music);
    }
    private static void stopMusic(int fadeTicks) { if (music != null) { music.fade(fadeTicks); music = null; } }
    public static boolean musicPlaying() { return music != null && !music.isStopped(); }
    private static void openChallenge() {
        var mc = Minecraft.getInstance();
        if (song < 0 || mc.player == null) return;
        startMusic();
        mc.setScreen(new ExioChallengeScreen(ExioSongs.get(song), seed));
    }

    // ------------------------------------------------------------------ R and the HUD helpers
    static boolean wearsFullSet() { var p = Minecraft.getInstance().player; return p != null && CharacterAbilities.fullSet(p, CharacterAbilities.EXIO); }
    static boolean running() { return phase != ExioUltimate.Phase.IDLE.ordinal(); }
    static boolean dueling() { return phase == ExioUltimate.Phase.ACTIVE.ordinal(); }
    static boolean handlesKey() { return wearsFullSet() || running(); }
    static boolean ready() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isAlive() && !p.isSpectator() && wearsFullSet() && serverFullSet && cooldown <= 0 && !running()
                && AbilityClient.muted <= 0 && AbilityClient.timeout <= 0;
    }
    static void press() {
        if (requestPending) return;
        if (ready()) {
            requestPending = true; pendingUntil = AbilityClient.now() + 20;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Use(CharacterAbilities.EXIO, 0, false));
        } else AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .18F, .65F);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { if (music != null || !POINTS.isEmpty()) clear(); return; }
        if (mc.isPaused()) return;
        cooldown = Math.max(0, cooldown - 1); remaining = Math.max(0, remaining - 1);
        guard = Math.max(0, guard - 1); comboLeft = Math.max(0, comboLeft - 1); flipCooldown = Math.max(0, flipCooldown - 1);
        if (comboLeft == 0) combo = 0;
        if (requestPending && AbilityClient.now() > pendingUntil) requestPending = false;
        long now = AbilityClient.now();
        ExioMoves.tick();
        dash(mc.player);
        CRITS.removeIf(c -> now - c.start > 30);
        BURSTS.removeIf(b -> now - b.start > 20);
        POINTS.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof LivingEntity e) || !e.isAlive());
    }

    // ------------------------------------------------------------------ aimed melee strike with a lunge
    /** Vital point position of an entity, following its rendered (interpolated) body rotation. */
    static Vec3 pointAt(LivingEntity e, int zone, float partial) {
        return ExioUltimate.point(e, zone, e.getPosition(partial), Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
    }
    /** Attack click with vital points shown (helmet or duel): if the crosshair is on one within lunge range, lunge and strike it. */
    static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || POINTS.isEmpty()) return false;
        var mc = Minecraft.getInstance(); var player = mc.player;
        if (player == null) return false;
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        LivingEntity best = null; double bestAlong = Double.MAX_VALUE;
        for (var entry : POINTS.entrySet()) {
            if (!(mc.level.getEntity(entry.getKey()) instanceof LivingEntity e) || !e.isAlive()) continue;
            if (ExioUltimate.gap(player, e) > ExioBalance.LUNGE_RANGE) continue;
            // The crit is a whole profile: any blow that enters the body on that side counts.
            Vec3 at = null;
            for (int zone = 0; zone < 4 && at == null; zone++) if ((entry.getValue() & 1 << zone) != 0)
                at = ExioUltimate.profileHit(eye, eye.add(look.scale(ExioBalance.LUNGE_RANGE + 3)), e, zone, e.position(), e.yBodyRot, .1, ExioBalance.PROFILE_MARGIN);
            if (at == null) continue;
            if (mc.level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            double along = at.subtract(eye).dot(look);
            if (along < bestAlong) { bestAlong = along; best = e; }
        }
        // Not aimed at a profile: a normal attack (vanilla swing; it never consumes points).
        if (best == null) return false;
        event.setCanceled(true); event.setSwingHand(false);
        if (AbilityClient.now() < strikeReadyAt) return true;
        strikeReadyAt = AbilityClient.now() + 6;
        ExioMoves.crit(); // one of the five combo moves
        player.swing(InteractionHand.MAIN_HAND);
        AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioStrike(best.getId()));
        // Dash up to LUNGE_STOP from the enemy (driven every tick in dash(); velocity, so normal collision applies).
        if (ExioUltimate.gap(player, best) > ExioBalance.LUNGE_STOP + .05) {
            dashTarget = best.getId(); dashUntil = AbilityClient.now() + ExioBalance.LUNGE_MAX_TICKS;
            if (player.onGround()) player.setDeltaMovement(player.getDeltaMovement().x, .12, player.getDeltaMovement().z);
            dash(player);
        }
        AbilityClient.sound(SoundEvents.PLAYER_ATTACK_SWEEP, .5F, 1.6F);
        return true;
    }
    private static int dashTarget = -1;
    private static long dashUntil;
    /** One tick of the dash: straight at the enemy, fast, and slowing so it stops LUNGE_STOP from its hitbox. */
    private static void dash(net.minecraft.client.player.LocalPlayer player) {
        var level = Minecraft.getInstance().level;
        if (dashTarget < 0 || level == null) return;
        long now = AbilityClient.now();
        boolean blocked = player.horizontalCollision && now > dashUntil - ExioBalance.LUNGE_MAX_TICKS; // ran into a wall
        if (!(level.getEntity(dashTarget) instanceof LivingEntity target) || !target.isAlive() || now > dashUntil || !player.isAlive() || blocked) {
            endDash(player); return;
        }
        double left = ExioUltimate.gap(player, target) - ExioBalance.LUNGE_STOP;
        if (left <= .05) { endDash(player); return; }
        Vec3 dir = new Vec3(target.getX() - player.getX(), 0, target.getZ() - player.getZ()).normalize();
        double speed = Math.min(ExioBalance.LUNGE_SPEED, left);
        player.setDeltaMovement(dir.x * speed, player.getDeltaMovement().y, dir.z * speed);
    }
    private static void endDash(net.minecraft.client.player.LocalPlayer player) {
        if (dashTarget >= 0) player.setDeltaMovement(player.getDeltaMovement().multiply(.15, 1, .15));
        dashTarget = -1;
    }

    // ------------------------------------------------------------------ world: points, crit impacts, start burst
    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (POINTS.isEmpty() && CRITS.isEmpty() && BURSTS.isEmpty() && !(blessed && dueling()) && !ExioPassivesClient.drawsWorld()) return;
        var mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return;
        float partial = event.getPartialTick(); long now = AbilityClient.now(); float time = now + partial;
        PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition(); Quaternionf facing = event.getCamera().rotation();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f m = pose.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        Vec3 eye = mc.player.getEyePosition(partial), look = mc.player.getViewVector(partial);
        for (var entry : POINTS.entrySet()) for (int zone = 0; zone < 4; zone++) {
            if ((entry.getValue() & 1 << zone) == 0 || !(mc.level.getEntity(entry.getKey()) instanceof LivingEntity e)) continue;
            float bodyYaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
            Vec3 normal = ExioUltimate.normal(zone, bodyYaw), position = e.getPosition(partial);
            Vec3 side = new Vec3(-normal.z, 0, normal.x), up = new Vec3(0, 1, 0);
            boolean inRange = ExioUltimate.gap(mc.player, e) <= ExioBalance.LUNGE_RANGE;
            boolean aimed = ExioUltimate.hits(eye, eye.add(look.scale(64)), e, zone, position, bodyYaw, .1, ExioBalance.PROFILE_MARGIN);
            float pulse = .85F + .15F * Mth.sin(time * .35F + entry.getKey());
            int rim = aimed ? WHITE : inRange ? CYAN : 0x58B8D0;
            // The whole profile: a glowing panel over that side of the body (its edges are the 45° limits of the zone).
            float half = e.getBbWidth() * .5F, height = e.getBbHeight();
            Vec3 base = position.add(normal.scale(half + .05)).add(0, .02, 0);
            Vec3 l0 = base.add(side.scale(-half)), r0 = base.add(side.scale(half)), l1 = l0.add(0, height, 0), r1 = r0.add(0, height, 0);
            quad(glow, m, l1, r1, r0, l0, aimed ? CYAN : 0x2E7F99, (aimed ? .3F : .14F) * pulse);
            float t = Math.max(.035F, Math.min(half, height) * .06F);
            Vec3 in = side.scale(t);
            quad(glow, m, l1, l1.add(in), l0.add(in), l0, rim, .85F);                                     // left edge
            quad(glow, m, r1.subtract(in), r1, r0, r0.subtract(in), rim, .85F);                           // right edge
            quad(glow, m, l1, r1, r1.add(0, -t, 0), l1.add(0, -t, 0), rim, .85F);                         // top edge
            quad(glow, m, l0.add(0, t, 0), r0.add(0, t, 0), r0, l0, rim, .85F);                           // bottom edge
            // Rose corner brackets and a scan line sweeping up the panel.
            float b = Math.min(half, height) * .45F;
            Vec3[] corners = {l1, r1, r0, l0};
            Vec3[] dx = {side, side.reverse(), side.reverse(), side}, dy = {up.reverse(), up.reverse(), up, up};
            for (int i = 0; i < 4; i++) {
                Vec3 c = corners[i].add(normal.scale(.01));
                quad(glow, m, c, c.add(dx[i].scale(b)), c.add(dx[i].scale(b)).add(dy[i].scale(t * 1.6)), c.add(dy[i].scale(t * 1.6)), ROSE, .9F);
                quad(glow, m, c, c.add(dx[i].scale(t * 1.6)), c.add(dx[i].scale(t * 1.6)).add(dy[i].scale(b)), c.add(dy[i].scale(b)), ROSE, .9F);
            }
            float scan = (time * .045F + entry.getKey() * .37F) % 1F;
            Vec3 s0 = l0.add(0, height * scan, 0).add(normal.scale(.01)), s1 = r0.add(0, height * scan, 0).add(normal.scale(.01));
            quad(glow, m, s0.add(0, t * .6, 0), s1.add(0, t * .6, 0), s1, s0, WHITE, .5F * pulse);
        }
        for (Burst b : BURSTS) {
            if (!(mc.level.getEntity(b.entity) instanceof LivingEntity e)) continue;
            float k = Mth.clamp((time - b.start) / 16F, 0, 1), fade = (1 - k) * (1 - k);
            Vec3 c = e.getPosition(partial);
            PulgaRenderer.ring(glow, m, c.add(0, .08, 0), .4F + 4.5F * k, .35F, 0, CYAN, .8F * fade);
            PulgaRenderer.ring(glow, m, c.add(0, .09, 0), .3F + 3F * k, .2F, 0, ROSE, .6F * fade);
            PulgaRenderer.disc(glow, pose, facing, c.add(0, 1, 0), 1.6F * (1 + k), WHITE, .5F * fade);
        }
        for (Crit c : CRITS) impactFx(glow, m, pose, facing, camera, c, time);
        // The blessing: a green area of radius 4 following Exio.
        if (blessed && dueling()) {
            Vec3 c = mc.player.getPosition(partial).add(0, .06, 0);
            float pulse = .75F + .25F * Mth.sin(time * .2F), radius = (float)ExioBalance.BLESSING_RADIUS;
            PulgaRenderer.ring(glow, m, c, radius, radius, 0, BLESS_GREEN, .12F * pulse);                   // the area
            PulgaRenderer.ring(glow, m, c.add(0, .01, 0), radius, .12F, 0, BLESS_GREEN, .7F * pulse);       // its edge
            PulgaRenderer.ring(glow, m, c.add(0, .02, 0), radius - .25F, .05F, 0, 0xC8FFD0, .4F * pulse);
        }
        ExioPassivesClient.world(glow, m, pose, facing, camera, partial, time);
        buffers.endBatch(ModerationRenderType.GLOW);
        // Two numbers, like League: the normal hit (orange, left) and the true damage right after it (white, right, bigger).
        Font font = mc.font;
        for (Crit c : CRITS) {
            float t = time - c.start;
            if (c.normal > 0) number(pose, font, buffers, facing, c.at, t, -.32, String.format(Locale.ROOT, "%.1f", c.normal), NORMAL_ORANGE, 1);
            if (c.value > 0) number(pose, font, buffers, facing, c.at, t - 3, .32, String.format(Locale.ROOT, "%.1f", c.value), WHITE, 1.25F);
        }
        buffers.endBatch();
        pose.popPose();
    }

    /** The crit's impact, shaped by the combo move: a burst for punches, cut lines for blades (an X for the X cut). */
    private static void impactFx(VertexConsumer glow, Matrix4f m, PoseStack pose, Quaternionf facing, Vec3 camera, Crit c, float time) {
        float t = time - c.start;
        if (t < 0) return;
        float k = Mth.clamp(t / 10F, 0, 1), fade = (1 - k) * (1 - k);
        Vec3 up = new Vec3(0, 1, 0), right = new Vec3(-c.forward.z, 0, c.forward.x);
        if (c.fx == ExioMoves.FX_PUNCH || c.fx == ExioMoves.FX_FLURRY) {
            PulgaRenderer.disc(glow, pose, facing, c.at, .5F + 1.4F * k, WHITE, .9F * fade);
            PulgaRenderer.disc(glow, pose, facing, c.at, .3F + .8F * k, ROSE, .6F * fade);
            // Shock lines bursting out of the blow.
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3;
                Vec3 dir = up.scale(Math.sin(a)).add(right.scale(Math.cos(a)));
                PulgaRenderer.ribbon(glow, m, c.at.add(dir.scale(.25 + .5 * k)), c.at.add(dir.scale(.55 + .9 * k)), camera, .07F * fade, .01F, WHITE, fade, 0);
            }
            if (c.fx == ExioMoves.FX_FLURRY) for (int i = 1; i < 6; i++) {
                // The flurry's other punches: smaller bursts around the first, one every two ticks.
                float ti = t - i * 2, ki = Mth.clamp(ti / 6F, 0, 1), fi = (1 - ki) * (1 - ki);
                if (ti < 0 || fi <= 0) continue;
                Vec3 at = c.at.add(right.scale((i % 2 == 0 ? .25 : -.25) * (1 + i * .1))).add(0, ((i * 37) % 5 - 2) * .1, 0);
                PulgaRenderer.disc(glow, pose, facing, at, .3F + .7F * ki, i % 2 == 0 ? WHITE : ROSE, .8F * fi);
            }
            return;
        }
        PulgaRenderer.disc(glow, pose, facing, c.at, .3F + .9F * k, ROSE, .45F * fade);
        switch (c.fx) {
            case ExioMoves.FX_THRUST -> {
                // A piercing line along the attack, out the other side.
                PulgaRenderer.ribbon(glow, m, c.at.add(c.forward.scale(-.9)), c.at.add(c.forward.scale(.4 + 1.2 * k)), camera, .03F, .1F * fade, WHITE, fade * .4F, fade);
                PulgaRenderer.ring(glow, m, c.at, .2F + 1.1F * k, .08F, 0, CYAN, .8F * fade);
            }
            case ExioMoves.FX_VERTICAL -> slash(glow, m, camera, c.at, up, t, 1.1);
            case ExioMoves.FX_HORIZONTAL -> slash(glow, m, camera, c.at, right.add(up.scale(.15)).normalize(), t, 1.2);
            case ExioMoves.FX_X -> {
                slash(glow, m, camera, c.at, up.add(right).normalize(), t, 1.1);
                slash(glow, m, camera, c.at, up.subtract(right).normalize(), t - c.second, 1.1);
            }
            default -> {}
        }
    }
    /** A cut through {@code at} along {@code dir}: drawn in 2 ticks, then fades. */
    private static void slash(VertexConsumer glow, Matrix4f m, Vec3 camera, Vec3 at, Vec3 dir, float t, double half) {
        if (t < 0) return;
        float grow = Mth.clamp(t / 2F, 0, 1), k = Mth.clamp((t - 2) / 9F, 0, 1), fade = (1 - k) * (1 - k);
        if (fade <= 0) return;
        Vec3 a = at.add(dir.scale(half)), b = at.add(dir.scale(half - 2 * half * grow));
        PulgaRenderer.ribbon(glow, m, a, b, camera, .03F * fade, .16F * fade, CYAN, fade * .5F, fade);
        PulgaRenderer.ribbon(glow, m, a, b, camera, .01F * fade, .07F * fade, WHITE, fade, fade);
    }
    private static void quad(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        PulgaRenderer.vertex(out, m, a, color, alpha); PulgaRenderer.vertex(out, m, b, color, alpha);
        PulgaRenderer.vertex(out, m, c, color, alpha); PulgaRenderer.vertex(out, m, d, color, alpha);
    }
    /** A damage number popping and rising from {@code at}, shifted sideways (screen space) by {@code side}. */
    private static void number(PoseStack pose, Font font, net.minecraft.client.renderer.MultiBufferSource buffers, Quaternionf facing,
                               Vec3 at, float t, double side, String text, int color, float size) {
        if (t < 0 || t > 30) return;
        float alpha = 1 - Mth.clamp((t - 18) / 12F, 0, 1);
        pose.pushPose();
        pose.translate(at.x, at.y + .4 + t * .03, at.z);
        pose.mulPose(facing);
        pose.translate(side, 0, 0);
        float scale = .03F * size * (1 + .5F * (1 - Mth.clamp(t / 5F, 0, 1)));
        pose.scale(-scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2F, 0, ModerationUi.alpha(color, alpha), true, pose.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    // ------------------------------------------------------------------ HUD
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof ExioChallengeScreen) return;
        Font font = mc.font;
        if (dueling()) {
            int w = 182, x = width / 2 - w / 2, y = 8;
            ModerationUi.panel(g, x, y, w, 30, CYAN, 1);
            String title = "DUELO · ♪ " + ExioSongs.get(song).name();
            g.drawString(font, font.plainSubstrByWidth(title, w - 50), x + 6, y + 5, 0xFF000000 | WHITE, false);
            String right = hits + " ✦  " + (remaining + 19) / 20 + " s";
            g.drawString(font, right, x + w - 6 - font.width(right), y + 5, 0xFF000000 | ROSE, false);
            float k = Mth.clamp((remaining - partial) / ExioBalance.ULTIMATE_TICKS, 0, 1);
            g.fill(x + 6, y + 19, x + w - 6, y + 23, 0xFF22303A);
            g.fill(x + 6, y + 19, x + 6 + (int)((w - 12) * k), y + 23, 0xFF000000 | CYAN);
        }
        card(g, font, width, height, partial);
    }
    /** Whether the Exio card is on screen (for the cards stacked above it). */
    public static boolean cardVisible() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
            if (CharacterAbilities.wears(p, slot, CharacterAbilities.EXIO)) return true;
        return cooldown > 0 || running();
    }
    /** Set card in the bottom-right corner, like CheemsFroger's, Kannodi's and Franco's, stacked above the visible ones. */
    private static void card(GuiGraphics g, Font font, int width, int height, float partial) {
        var mc = Minecraft.getInstance();
        int pieces = 0;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.EXIO)) pieces++;
        if (pieces == 0 && cooldown <= 0 && !running()) return;
        int w = 158, h = 32;
        float scale = Mth.clamp(width / 640F, .6F, .85F);
        int below = (KannodiClient.cheemsCardVisible() ? 1 : 0) + (KannodiClient.cardVisible() ? 1 : 0) + (PulgaClient.cardVisible() ? 1 : 0);
        g.pose().pushPose();
        g.pose().translate(width - 6 - w * scale, height - 6 - h * scale - below * (h * scale + 4), 0); g.pose().scale(scale, scale, 1);
        String text; float progress; int color;
        if (dueling()) {
            color = CYAN; text = "Duelo · " + (remaining + 19) / 20 + " s · " + hits + " ✦" + (blessed ? " · ✚" : "");
            progress = Mth.clamp((remaining - partial) / ExioBalance.ULTIMATE_TICKS, 0, 1);
        } else if (running()) {
            color = ROSE; text = "Desafío de ritmo..."; progress = 1;
        } else if (cooldown > 0) {
            color = 0x4F7F86; text = "Recarga · " + (cooldown + 19) / 20 + " s";
            progress = 1 - cooldown / (float)ExioBalance.COOLDOWN_TICKS;
        } else if (pieces < 4 || !serverFullSet) {
            color = 0x58695D; text = "Conjunto incompleto"; progress = pieces / 4F;
        } else if (AbilityClient.muted > 0 || AbilityClient.timeout > 0) {
            color = ModerationUi.RED; text = AbilityClient.muted > 0 ? "Bloqueada · MUTE" : "Bloqueada · TIMEOUT"; progress = 0;
        } else {
            color = CYAN; text = "Disponible [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "]"; progress = 1;
        }
        ModerationUi.panel(g, 0, 0, w, h, color, 1);
        CharacterIcons.rushia(g, 4, 5, 22);
        g.drawString(font, "EXIO · DUELISTA", 30, 4, 0xFF000000 | CYAN, false);
        for (int i = 0; i < 4; i++) g.fill(w - 24 + i * 5, 6, w - 21 + i * 5, 9, i < pieces ? 0xFF6FE8FF : 0xFF3F4A42);
        g.drawString(font, font.plainSubstrByWidth(text, w - 36), 30, 15, ModerationUi.TEXT, false);
        g.fill(30, 26, w - 6, 28, 0xFF344138);
        g.fill(30, 26, 30 + (int)((w - 36) * Mth.clamp(progress, 0, 1)), 28, 0xFF000000 | color);
        g.pose().popPose();
    }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ExioRegistration {
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("exio_ultimate", (gui, g, partial, width, height) -> render(g, partial, width, height));
            event.registerAboveAll("exio_passives", (gui, g, partial, width, height) -> ExioPassivesClient.gauge(g, partial, width, height));
        }
    }
}

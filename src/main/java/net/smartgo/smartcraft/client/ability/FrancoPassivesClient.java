package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.FrancoBalance;
import net.smartgo.smartcraft.ability.FrancoPassives;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Client side of Franco's passives: momentum trail and HUD gauge, dodge afterimage, enemy marks of the helmet
 * (seen through walls, discreet), and the knocked-down / staggered pose of fouled mobs with the yellow card.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class FrancoPassivesClient {
    static final int SKY = 0x6EC8FF, WHITE = 0xEAF6FF, SILVER = 0xCFE3FF, YELLOW = 0xFFE23A;
    private static final String[] LEVEL_NAMES = {"", "Calentamiento", "Aceleración", "Alta velocidad", "100 FPS"};

    private record Dodge(int entity, long start, Vec3 from, float side) {}
    private record Knock(long start, long end, float yaw, boolean boss) {}
    private record Mark(long seen, boolean visible) {}
    /** Momentum of every visible Franco (own one included). */
    private static final Map<Integer, Float> MOMENTUM = new HashMap<>();
    private static final Map<Integer, ArrayDeque<Vec3>> TRAILS = new HashMap<>();
    private static final List<Dodge> DODGES = new ArrayList<>();
    private static final Map<Integer, Knock> KNOCKS = new HashMap<>();
    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static long lastPing = -100;
    private static float dodgeFlash;
    private FrancoPassivesClient() {}

    public static void fx(AbilityNetwork.FrancoFx fx) {
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        long now = AbilityClient.now();
        switch (fx.kind()) {
            case FrancoPassives.FX_MOMENTUM -> { if (fx.value() <= 0) MOMENTUM.remove(fx.entity()); else MOMENTUM.put(fx.entity(), fx.value()); }
            case FrancoPassives.FX_DODGE -> {
                if (mc.level.getEntity(fx.entity()) instanceof LivingEntity e) DODGES.add(new Dodge(fx.entity(), now, e.position(), fx.value()));
                if (isLocal(fx.entity())) dodgeFlash = 1;
            }
            case FrancoPassives.FX_FOUL -> KNOCKS.put(fx.entity(), new Knock(now, now + fx.duration(), fx.value(), fx.boss()));
            case FrancoPassives.FX_STUN_END -> { Knock k = KNOCKS.get(fx.entity()); if (k != null && k.end > now) KNOCKS.put(fx.entity(), new Knock(k.start, now, k.yaw, k.boss)); }
            default -> { }
        }
    }
    static void clear() { MOMENTUM.clear(); TRAILS.clear(); DODGES.clear(); KNOCKS.clear(); MARKS.clear(); dodgeFlash = 0; }
    private static boolean isLocal(int id) { var p = Minecraft.getInstance().player; return p != null && p.getId() == id; }
    static float ownMomentum() { var p = Minecraft.getInstance().player; return p == null ? 0 : MOMENTUM.getOrDefault(p.getId(), 0F); }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    // ------------------------------------------------------------------ tick: trails, vision scan
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { clear(); return; }
        if (mc.isPaused()) return;
        long now = AbilityClient.now();
        dodgeFlash = Math.max(0, dodgeFlash - .12F);
        DODGES.removeIf(d -> now - d.start > 12);
        KNOCKS.entrySet().removeIf(e -> now > e.getValue().end + 10 || mc.level.getEntity(e.getKey()) == null);
        MOMENTUM.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        // Trails: a short history of positions for every accelerated Franco (level 2+).
        TRAILS.keySet().removeIf(id -> FrancoBalance.level(MOMENTUM.getOrDefault(id, 0F)) < 2);
        for (var e : MOMENTUM.entrySet()) {
            int level = FrancoBalance.level(e.getValue());
            if (level < 2 || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            var trail = TRAILS.computeIfAbsent(e.getKey(), id -> new ArrayDeque<>());
            trail.addFirst(living.position());
            int max = level >= 4 ? 14 : level == 3 ? 10 : 6;
            while (trail.size() > max) trail.removeLast();
        }
        // Dizzy stars over knocked-down mobs.
        for (var e : KNOCKS.entrySet()) {
            if (now > e.getValue().end || now % 4 != 0 || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            float a = now * .4F;
            mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.CRIT, living.getX() + Mth.cos(a) * .4, living.getY() + living.getBbHeight() * (e.getValue().boss ? 1 : .5) + .3,
                    living.getZ() + Mth.sin(a) * .4, 0, 0, 0);
        }
        // Helmet: discreet marks on nearby enemies, also behind walls. Only what this client already tracks.
        if (!CharacterAbilities.wears(mc.player, EquipmentSlot.HEAD, CharacterAbilities.FRANCO)) { MARKS.clear(); return; }
        if (now % 4 != 0) return;
        double r = FrancoBalance.VISION_RADIUS;
        Set<Integer> seen = new HashSet<>();
        boolean fresh = false;
        Vec3 eye = mc.player.getEyePosition();
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(mc.player.blockPosition()).inflate(r),
                x -> x instanceof Enemy && x.isAlive() && x != mc.player && x.distanceToSqr(mc.player) <= r * r && !x.isInvisible())) {
            seen.add(e.getId());
            boolean visible = mc.level.clip(new ClipContext(eye, e.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
            Mark old = MARKS.get(e.getId());
            if (old == null) fresh = true;
            MARKS.put(e.getId(), new Mark(old == null ? now : old.seen, visible));
        }
        MARKS.keySet().retainAll(seen);
        if (fresh && now - lastPing > 40) { lastPing = now; AbilityClient.sound(SoundEvents.AMETHYST_BLOCK_CHIME, .25F, 1.8F); }
    }

    // ------------------------------------------------------------------ fouled mobs fall over (bosses just stagger)
    private static final Set<Integer> POSED = new HashSet<>();
    /** 0..1 how far down the mob is. */
    private static float fall(Knock k, float time) {
        float t = time - k.start;
        if (t < 0) return 0;
        float down = t < 5 ? bounce(t / 5F) : 1;
        float up = time > k.end ? 1 - smooth((time - k.end) / 8F) : 1;
        return down * up;
    }
    private static float bounce(float k) { return k < .7F ? smooth(k / .7F) * 1.06F : 1.06F - .06F * smooth((k - .7F) / .3F); }
    @SubscribeEvent public static void renderLiving(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        Knock k = KNOCKS.get(e.getId());
        if (k == null) return;
        float time = AbilityClient.now() + event.getPartialTick();
        var stack = event.getPoseStack(); stack.pushPose(); POSED.add(e.getId());
        if (k.boss) {
            // Stagger: a short wobble that dies out.
            float t = time - k.start, w = Math.max(0, 1 - t / (k.end - k.start + 4F));
            stack.mulPose(Axis.YP.rotationDegrees(k.yaw));
            stack.mulPose(Axis.XP.rotationDegrees(10 * w * Mth.sin(t * 1.6F)));
            stack.mulPose(Axis.YP.rotationDegrees(-k.yaw));
            return;
        }
        float f = fall(k, time);
        // Fall forward (along the shove) pivoting on the feet; lift a little so the body lies on the ground.
        stack.translate(0, e.getBbWidth() * .5F * Mth.clamp(f, 0, 1), 0);
        stack.mulPose(Axis.YP.rotationDegrees(k.yaw));
        stack.mulPose(Axis.XP.rotationDegrees(90 * f));
        stack.mulPose(Axis.YP.rotationDegrees(-k.yaw));
    }
    @SubscribeEvent(receiveCanceled = true) public static void renderLivingPost(RenderLivingEvent.Post<?, ?> event) {
        if (POSED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ world: trails, afterimages, marks, cards
    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (TRAILS.isEmpty() && DODGES.isEmpty() && MARKS.isEmpty() && KNOCKS.isEmpty()) return;
        var mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return;
        float partial = event.getPartialTick(); long now = AbilityClient.now(); float time = now + partial;
        PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition(); Quaternionf facing = event.getCamera().rotation();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f m = pose.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        // Momentum trail: starts one tick behind Franco, never in front of him.
        for (var e : TRAILS.entrySet()) {
            if (firstPerson && isLocal(e.getKey())) continue;
            int level = FrancoBalance.level(MOMENTUM.getOrDefault(e.getKey(), 0F));
            var points = new ArrayList<>(e.getValue());
            if (points.size() < 3) continue;
            float width = level >= 4 ? .5F : level == 3 ? .36F : .24F, alpha = level >= 4 ? .75F : level == 3 ? .5F : .32F;
            for (int i = 1; i < points.size() - 1; i++) {
                float a = 1 - (i - 1F) / (points.size() - 2), b = 1 - (float)i / (points.size() - 2);
                for (double h : level >= 4 ? new double[]{.35, 1.05} : new double[]{.7}) {
                    PulgaRenderer.ribbon(glow, m, points.get(i).add(0, h, 0), points.get(i + 1).add(0, h, 0), camera, width * a, width * b,
                            level >= 4 ? (i % 2 == 0 ? WHITE : SKY) : SKY, alpha * a, alpha * b);
                }
            }
        }
        // Dodge: silver afterimage where he was, streak to where he is.
        for (Dodge d : DODGES) {
            float k = Mth.clamp((time - d.start) / 12F, 0, 1), fade = (1 - k) * (1 - k);
            if (fade <= 0) continue;
            for (int i = 0; i < 4; i++) PulgaRenderer.disc(glow, pose, facing, d.from.add(0, .3 + i * .45, 0), .42F * (1 + k * .6F), SILVER, .45F * fade);
            if (mc.level.getEntity(d.entity) instanceof LivingEntity e)
                PulgaRenderer.ribbon(glow, m, d.from.add(0, 1, 0), e.getPosition(partial).add(0, 1, 0), camera, .5F * fade, .1F, SILVER, .6F * fade, .2F * fade);
        }
        buffers.endBatch(ModerationRenderType.GLOW);

        // Yellow card over a freshly fouled mob.
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        for (var e : KNOCKS.entrySet()) {
            float t = time - e.getValue().start;
            if (t > 26 || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            float s = smooth(t / 4F) * (1 - smooth((t - 20) / 6F));
            if (s <= 0) continue;
            Vec3 at = living.getPosition(partial).add(0, living.getBbHeight() + .7 + t * .015, 0);
            pose.pushPose(); pose.translate(at.x, at.y, at.z); pose.mulPose(facing); pose.mulPose(Axis.ZP.rotationDegrees(-12 + 6 * Mth.sin(t * .5F)));
            Matrix4f c = pose.last().pose();
            float w = .17F * s, h = .24F * s;
            PulgaRenderer.vertex(solid, c, new Vec3(-w, -h, 0), YELLOW, 1); PulgaRenderer.vertex(solid, c, new Vec3(w, -h, 0), YELLOW, 1);
            PulgaRenderer.vertex(solid, c, new Vec3(w, h, 0), YELLOW, 1); PulgaRenderer.vertex(solid, c, new Vec3(-w, h, 0), YELLOW, 1);
            pose.popPose();
        }
        buffers.endBatch(ModerationRenderType.SOLID);

        // Helmet marks: small sky diamonds over enemies; behind walls a faint ring at the body too. Drawn through blocks.
        if (!MARKS.isEmpty()) {
            VertexConsumer xray = buffers.getBuffer(ModerationRenderType.XRAY);
            for (var e : MARKS.entrySet()) {
                if (!(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
                Mark mark = e.getValue();
                double dist = Math.sqrt(living.distanceToSqr(mc.player));
                float in = smooth((time - mark.seen) / 8F), far = 1 - smooth((float)((dist - FrancoBalance.VISION_RADIUS * .7) / (FrancoBalance.VISION_RADIUS * .3)));
                float alpha = .55F * in * far;
                if (alpha <= .01F) continue;
                Vec3 base = living.getPosition(partial);
                Vec3 top = base.add(0, living.getBbHeight() + .35 + .05 * Mth.sin(time * .15F + e.getKey()), 0);
                float s = (.09F + (float)dist * .004F) * (1 + .25F * (1 - in));
                pose.pushPose(); pose.translate(top.x, top.y, top.z); pose.mulPose(facing);
                Matrix4f c = pose.last().pose();
                int color = mark.visible ? SKY : 0xA8C8FF;
                PulgaRenderer.vertex(xray, c, new Vec3(0, s * 1.3, 0), color, alpha); PulgaRenderer.vertex(xray, c, new Vec3(-s, 0, 0), color, alpha);
                PulgaRenderer.vertex(xray, c, new Vec3(0, -s * 1.3, 0), color, alpha); PulgaRenderer.vertex(xray, c, new Vec3(s, 0, 0), color, alpha);
                pose.popPose();
                if (!mark.visible) PulgaRenderer.ring(xray, m, base.add(0, living.getBbHeight() * .5, 0), living.getBbWidth() * .7F + .15F, .05F,
                        time * .05F, color, alpha * .55F);
            }
            buffers.endBatch(ModerationRenderType.XRAY);
        }
        pose.popPose();
    }

    // ------------------------------------------------------------------ HUD: momentum gauge (left of the hotbar), dodge flash
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        if (dodgeFlash > 0) {
            int edge = Math.max(24, width / 8), strong = ModerationUi.alpha(SILVER, .35F * dodgeFlash), none = ModerationUi.alpha(SILVER, 0);
            SlowdownClient.horizontalGradient(g, 0, 0, edge, height, strong, none);
            SlowdownClient.horizontalGradient(g, width - edge, 0, width, height, none, strong);
            String text = "¡ESQUIVA!";
            g.drawString(mc.font, text, width / 2 - mc.font.width(text) / 2, height / 2 + 14, ModerationUi.alpha(WHITE, dodgeFlash), true);
        }
        if (!CharacterAbilities.wears(mc.player, EquipmentSlot.FEET, CharacterAbilities.FRANCO)) return;
        Font font = mc.font;
        float momentum = ownMomentum();
        int level = FrancoBalance.level(momentum);
        int w = 92, h = 21, x = width / 2 - 98 - w, y = height - 23;
        ModerationUi.panel(g, x, y, w, h, level >= 4 ? SKY : 0x6E7680, 1);
        int bx = x + 5, bw = w - 10, seg = bw / 4;
        for (int i = 0; i < 4; i++) {
            int sx = bx + i * seg, ex = sx + seg - 2;
            g.fill(sx, y + 5, ex, y + 9, 0xFF2B2F36);
            float fill = Mth.clamp(momentum * 4 - i, 0, 1);
            if (fill > 0) g.fill(sx, y + 5, sx + (int)((ex - sx) * fill), y + 9, i == 3 ? 0xFFEAF6FF : ModerationUi.alpha(SKY, .6F + .1F * i));
        }
        String text = level == 0 ? "Corre para acelerar" : "Nv " + level + " · " + LEVEL_NAMES[level];
        if (FrancoBalance.LEVEL_DAMAGE[level] > 0) text += " +" + Math.round(FrancoBalance.LEVEL_DAMAGE[level] * 100) + "%";
        float pulse = level >= 4 ? .75F + .25F * Mth.sin((AbilityClient.now() + partial) * .5F) : 1;
        g.drawString(font, font.plainSubstrByWidth(text, bw), bx, y + 11, level >= 4 ? ModerationUi.alpha(WHITE, pulse) : ModerationUi.TEXT, false);
    }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class FrancoPassivesRegistration {
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("franco_passives", (gui, g, partial, width, height) -> render(g, partial, width, height));
        }
    }
}

package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.KannodiBalance;
import net.smartgo.smartcraft.ability.KannodiPassives;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of Kannodi's passives: the nails key, the HUD (reserve gauge, EUFORIA timer), the red EUFORIA screen
 * filter, the rage aura and the nails (orbiting while they charge, flying out on release) for every visible Kannodi,
 * and the two body animations (EUFORIA roar, nails release). The server decides everything; this only shows it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class KannodiPassivesClient {
    public static final KeyMapping NAILS_KEY = new KeyMapping("key.smartcraft.kannodi_nails", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.smartcraft");
    static final int RED = 0xFF2A1E, DARK_RED = 0x8A0A0A, STEEL = 0xB9BEC6, GOLD = 0xF8D86C;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1F, .2F, .1F), .8F);

    // ---- own state (from KannodiState, counted down locally)
    static int euforia, euforiaCooldown, nailsCooldown;
    static float charge, maxCharge = KannodiBalance.NAILS_MAX_CHARGE;
    private static float filter, deniedFlash;
    private static long readyAt = -100;

    // ---- every visible Kannodi
    private record Aura(long start, long end, boolean roar) {}
    private record Release(int entity, long start, float radius) {}
    private static final Map<Integer, Aura> AURAS = new HashMap<>();
    private static final Map<Integer, Float> CHARGES = new HashMap<>();
    private static final List<Release> RELEASES = new ArrayList<>();
    private KannodiPassivesClient() {}

    public static void state(AbilityNetwork.KannodiState s) {
        boolean evolved = s.charge() >= s.maxCharge() && charge < maxCharge;
        if (evolved) readyAt = AbilityClient.now();
        euforia = s.euforia(); euforiaCooldown = s.euforiaCooldown(); charge = s.charge(); maxCharge = s.maxCharge(); nailsCooldown = s.nailsCooldown();
        if (evolved) LactosilClient.onEvolved();
    }
    public static void fx(AbilityNetwork.KannodiFx fx) {
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        long now = AbilityClient.now();
        switch (fx.kind()) {
            case KannodiPassives.FX_EUFORIA -> AURAS.put(fx.entity(), new Aura(now, now + fx.duration(), fx.value() == 0));
            case KannodiPassives.FX_EUFORIA_END -> { Aura a = AURAS.get(fx.entity()); if (a != null) AURAS.put(fx.entity(), new Aura(a.start, Math.min(a.end, now), a.roar)); }
            case KannodiPassives.FX_NAILS -> RELEASES.add(new Release(fx.entity(), now, fx.value()));
            case KannodiPassives.FX_POINT -> LactosilClient.point(fx.entity(), (int)fx.value(), fx.duration());
            case KannodiPassives.FX_CHARGE -> { if (fx.value() <= 0) CHARGES.remove(fx.entity()); else CHARGES.put(fx.entity(), fx.value()); }
            default -> { }
        }
    }
    static void clear() { AURAS.clear(); CHARGES.clear(); RELEASES.clear(); }
    private static boolean isLocal(int id) { var p = Minecraft.getInstance().player; return p != null && p.getId() == id; }
    static boolean ownEuforia() { return euforia > 0; }
    static boolean ready() { return charge >= maxCharge && nailsCooldown <= 0; }

    // ------------------------------------------------------------------ tick + key
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { clear(); euforia = euforiaCooldown = nailsCooldown = 0; charge = 0; filter = 0; return; }
        if (mc.isPaused()) return;
        euforia = Math.max(0, euforia - 1); euforiaCooldown = Math.max(0, euforiaCooldown - 1); nailsCooldown = Math.max(0, nailsCooldown - 1);
        filter = Mth.approach(filter, euforia > 0 ? 1 : 0, euforia > 0 ? .25F : .08F);
        deniedFlash = Math.max(0, deniedFlash - .1F);
        long now = AbilityClient.now();
        AURAS.entrySet().removeIf(e -> now > e.getValue().end + 10 || mc.level.getEntity(e.getKey()) == null);
        RELEASES.removeIf(r -> now - r.start > 20);
        CHARGES.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        // Embers rising from enraged Kannodis.
        for (var e : AURAS.entrySet()) {
            if (now > e.getValue().end || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            var r = mc.level.random;
            for (int i = 0; i < 2; i++) mc.level.addParticle(i == 0 ? EMBER : ParticleTypes.SMOKE, living.getX() + r.nextGaussian() * .35,
                    living.getY() + r.nextDouble() * 1.9, living.getZ() + r.nextGaussian() * .35, 0, .04, 0);
        }
        while (NAILS_KEY.consumeClick()) {
            if (mc.screen != null) continue;
            // Matiasmanco's helmet: the encyclopedia.
            if (net.smartgo.smartcraft.client.matias.MatiasClient.encyclopediaKey()) continue;
            // The same key is Exio's parry (chestplate): only one set is worn at a time.
            if (CharacterAbilities.wears(mc.player, EquipmentSlot.CHEST, CharacterAbilities.EXIO)) { ExioPassivesClient.parryKey(); continue; }
            if (!CharacterAbilities.wears(mc.player, EquipmentSlot.LEGS, CharacterAbilities.KANNODI)) continue;
            if (ready()) AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.KannodiNails());
            else { deniedFlash = 1; AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .2F, .6F); }
        }
    }

    // ------------------------------------------------------------------ animations (skipped while Lactoblast poses the body)
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_KANNODI_PASSIVE", false, KannodiPassivesClient::limbs);
    private static final Set<Integer> LEANING = new HashSet<>();
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** 0..1 progress of the roar / release animation, or -1. */
    private static float roar(int id, float partial) {
        Aura a = AURAS.get(id);
        if (a == null || !a.roar) return -1;
        float k = (AbilityClient.now() - a.start + partial) / KannodiBalance.EUFORIA_ROAR_TICKS;
        return k >= 0 && k <= 1 ? k : -1;
    }
    private static float release(int id, float partial) {
        for (Release r : RELEASES) if (r.entity == id) {
            float k = (AbilityClient.now() - r.start + partial) / KannodiBalance.NAILS_RELEASE_TICKS;
            if (k >= 0 && k <= 1) return k;
        }
        return -1;
    }
    /**
     * Render scale of a Kannodi: grows with an overshoot while he roars into EUFORIA (a heartbeat throb while it lasts),
     * shrinks back smoothly when it ends.
     */
    static float scale(int id, float partial) {
        Aura a = AURAS.get(id);
        if (a == null) return 1;
        float now = AbilityClient.now() + partial;
        float grow = a.roar ? backOut((now - a.start) / 10F) : 1, shrink = 1 - smooth((now - a.end) / 12F);
        float throb = 1 + .02F * Mth.abs(Mth.sin(now * .32F));
        return 1 + (KannodiBalance.EUFORIA_SCALE * throb - 1) * Mth.clamp(grow, 0, 1.2F) * Math.max(0, shrink);
    }
    private static float backOut(float k) { k = Mth.clamp(k, 0, 1) - 1; return 1 + 2.7F * k * k * k + 1.7F * k * k; }
    private static float envelope(float k) { return smooth(k / .2F) * smooth((1 - k) / .25F); }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        float partial = event.getPartialTick(), scale = scale(player.getId(), partial);
        boolean posed = !KannodiClient.CASTS.containsKey(player.getId());
        float roar = posed ? roar(player.getId(), partial) : -1, rel = posed ? release(player.getId(), partial) : -1;
        if (roar < 0 && rel < 0 && scale == 1) return;
        var stack = event.getPoseStack(); stack.pushPose(); LEANING.add(player.getId());
        // EUFORIA: he swells with rage (from the feet, so he stays on the ground).
        if (scale != 1) stack.scale(scale, scale, scale);
        if (roar < 0 && rel < 0) return;
        var model = event.getRenderer().getModel(); model.rightArmPose = POSE; model.leftArmPose = POSE; model.crouching = false;
        // Roar: chest out, leaning back. Release: crouch in, then thrown open.
        float lean = roar >= 0 ? -14 * envelope(roar) : (rel < .3F ? 22 * smooth(rel / .3F) : -10 * smooth((rel - .3F) / .2F)) * envelope(rel);
        float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot), time = player.tickCount + partial;
        float shake = roar >= 0 ? envelope(roar) : 0;
        stack.translate(Mth.sin(time * 11F) * .025F * shake, 0, Mth.cos(time * 9F) * .025F * shake);
        stack.translate(0, .72F, 0);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - body));
        stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-lean));
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(body - 180));
        stack.translate(0, -.72F, 0);
    }
    @SubscribeEvent(receiveCanceled = true) public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        if (LEANING.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        float partial = Minecraft.getInstance().getFrameTime(), roar = roar(entity.getId(), partial), rel = release(entity.getId(), partial);
        float out = arm == HumanoidArm.RIGHT ? 1 : -1;
        ModelPart limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, leg = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
        if (roar >= 0) {
            // Double-biceps roar: arms up and out, fists by the head, head thrown back, wide stance.
            float w = envelope(roar), tremble = Mth.sin((entity.tickCount + partial) * 13F + out) * .06F;
            limb.xRot = Mth.lerp(w, limb.xRot, -2.3F + tremble); limb.yRot = Mth.lerp(w, limb.yRot, 0); limb.zRot = Mth.lerp(w, limb.zRot, 1.1F * out);
            leg.xRot = Mth.lerp(w, leg.xRot, -.24F); leg.zRot = Mth.lerp(w, leg.zRot, .22F * out);
            model.head.xRot = Mth.lerp(w, model.head.xRot, -.75F);
            return;
        }
        // Nails: arms crossed in front while gathering, then flung open and down as the nails burst out.
        float w = envelope(rel), open = smooth((rel - .3F) / .15F);
        limb.xRot = Mth.lerp(w, limb.xRot, Mth.lerp(open, -1.2F, .3F));
        limb.yRot = Mth.lerp(w, limb.yRot, Mth.lerp(open, -.7F * out, 0));
        limb.zRot = Mth.lerp(w, limb.zRot, Mth.lerp(open, .2F * out, 1.35F * out));
        leg.xRot = Mth.lerp(w, leg.xRot, .1F); leg.zRot = Mth.lerp(w, leg.zRot, .25F * out);
        model.head.xRot = Mth.lerp(w, model.head.xRot, Mth.lerp(open, .4F, -.35F));
    }

    // ------------------------------------------------------------------ world: aura, nails
    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (AURAS.isEmpty() && CHARGES.isEmpty() && RELEASES.isEmpty()) return;
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        float partial = event.getPartialTick(); long now = AbilityClient.now();
        PoseStack pose = event.getPoseStack(); Vec3 camera = event.getCamera().getPosition(); Quaternionf facing = event.getCamera().rotation();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f m = pose.last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        // ---- solid nails: orbiting reserve, flying release
        VertexConsumer solid = buffers.getBuffer(ModerationRenderType.SOLID);
        for (var e : CHARGES.entrySet()) {
            if (firstPerson && isLocal(e.getKey()) || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            Vec3 c = living.getPosition(partial).add(0, .85, 0);
            int count = Math.max(1, Math.round(e.getValue() * 12));
            boolean full = e.getValue() >= 1;
            float spin = (now + partial) * (full ? .2F : .07F);
            for (int i = 0; i < count; i++) {
                float a = spin + i * Mth.TWO_PI / 12;
                Vec3 dir = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                Vec3 at = c.add(dir.scale(.72)).add(0, .12 * Mth.sin(a * 2 + spin), 0);
                nail(solid, m, at, dir, .32F, full ? GOLD : STEEL);
            }
        }
        for (Release r : RELEASES) {
            if (!(mc.level.getEntity(r.entity) instanceof LivingEntity living)) continue;
            float k = Mth.clamp((now - r.start + partial) / 6F, 0, 1);
            if (k >= 1) continue;
            Vec3 c = living.getPosition(partial).add(0, .9, 0);
            RandomSource rnd = RandomSource.create(r.entity * 31L + r.start);
            for (int i = 0; i < 36; i++) {
                float a = i * Mth.TWO_PI / 36 + rnd.nextFloat() * .1F, y = (rnd.nextFloat() - .5F) * .6F;
                Vec3 dir = new Vec3(Mth.cos(a), y, Mth.sin(a)).normalize();
                nail(solid, m, c.add(dir.scale(.6 + (r.radius - .6) * (1 - (1 - k) * (1 - k)))), dir, .45F, STEEL);
            }
        }
        buffers.endBatch(ModerationRenderType.SOLID);

        // ---- additive light: rage aura, ready glow, release shockwave
        VertexConsumer glow = buffers.getBuffer(ModerationRenderType.GLOW);
        for (var e : AURAS.entrySet()) {
            Aura a = e.getValue();
            if (!(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            float in = smooth((now - a.start + partial) / 6F), out = 1 - smooth((now - a.end + partial) / 10F), w = in * out;
            if (w <= 0 || firstPerson && isLocal(e.getKey())) continue;
            Vec3 feet = living.getPosition(partial);
            float pulse = .8F + .2F * Mth.sin((now + partial) * .5F), sc = scale(e.getKey(), partial);
            PulgaRenderer.disc(glow, pose, facing, feet.add(0, sc, 0), 1.5F * pulse * sc, RED, .38F * w);
            PulgaRenderer.disc(glow, pose, facing, feet.add(0, sc, 0), .8F * sc, 0xFF7A50, .25F * w);
            // Flame tongues licking up around the body.
            for (int i = 0; i < 7; i++) {
                float base = i * Mth.TWO_PI / 7 + (now + partial) * .05F, h = (1.6F + .5F * Mth.sin((now + partial) * .4F + i * 1.7F)) * sc;
                Vec3 prev = feet.add(Mth.cos(base) * .45 * sc, .05, Mth.sin(base) * .45 * sc);
                for (int s = 1; s <= 6; s++) {
                    float t = s / 6F, wob = Mth.sin((now + partial) * .7F + i + t * 4) * .12F;
                    Vec3 p = feet.add(Mth.cos(base) * (.45 - .25 * t) * sc + wob, h * t, Mth.sin(base) * (.45 - .25 * t) * sc - wob);
                    PulgaRenderer.ribbon(glow, m, prev, p, camera, .16F * (1 - t + .2F), .16F * (1 - t), t < .5F ? RED : DARK_RED, .55F * w * (1 - t + .3F), .5F * w * (1 - t));
                    prev = p;
                }
            }
        }
        for (var e : CHARGES.entrySet()) {
            if (e.getValue() < 1 || !(mc.level.getEntity(e.getKey()) instanceof LivingEntity living)) continue;
            Vec3 c = living.getPosition(partial).add(0, .05, 0);
            PulgaRenderer.ring(glow, m, c, .95F, .18F, (now + partial) * .15F, GOLD, .7F);
        }
        for (Release r : RELEASES) {
            if (!(mc.level.getEntity(r.entity) instanceof LivingEntity living)) continue;
            float k = Mth.clamp((now - r.start + partial) / 10F, 0, 1), fade = (1 - k) * (1 - k);
            Vec3 c = living.getPosition(partial);
            PulgaRenderer.ring(glow, m, c.add(0, .06, 0), .5F + r.radius * k, .6F, 0, STEEL, .8F * fade);
            PulgaRenderer.ring(glow, m, c.add(0, .07, 0), .3F + r.radius * .8F * k, .3F, 0, RED, .6F * fade);
            PulgaRenderer.disc(glow, pose, facing, c.add(0, 1, 0), 1.2F * (1 + k), 0xFFE0C0, .7F * fade);
        }
        buffers.endBatch(ModerationRenderType.GLOW);
        pose.popPose();
    }
    /** A nail: square shank (two crossed quads) pointing along {@code dir}, with a wider flat head at the back. */
    private static void nail(VertexConsumer out, Matrix4f m, Vec3 at, Vec3 dir, float length, int color) {
        Vec3 up = Math.abs(dir.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 s1 = dir.cross(up).normalize(), s2 = dir.cross(s1).normalize();
        Vec3 tip = at.add(dir.scale(length * .5)), back = at.subtract(dir.scale(length * .5));
        float w = .025F, hw = .07F;
        int dark = (color >> 1) & 0x7F7F7F;
        for (Vec3 side : new Vec3[]{s1, s2}) {
            quad(out, m, back.add(side.scale(w)), tip, tip, back.subtract(side.scale(w)), color);
            quad(out, m, back.add(side.scale(hw)), back.add(side.scale(hw)).add(dir.scale(.03)), back.subtract(side.scale(hw)).add(dir.scale(.03)), back.subtract(side.scale(hw)), dark);
        }
    }
    private static void quad(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        PulgaRenderer.vertex(out, m, a, color, 1); PulgaRenderer.vertex(out, m, b, color, 1);
        PulgaRenderer.vertex(out, m, c, color, 1); PulgaRenderer.vertex(out, m, d, color, 1);
    }

    // ------------------------------------------------------------------ HUD
    /** Red EUFORIA filter (below the rest of the HUD). */
    static void renderFilter(GuiGraphics g, float partial, int width, int height) {
        if (filter <= .01F) return;
        float beat = .75F + .25F * Mth.abs(Mth.sin((AbilityClient.now() + partial) * .32F)), f = filter * beat;
        g.fill(0, 0, width, height, ModerationUi.alpha(0x9A0000, .2F * filter));
        int edge = Math.max(36, width / 5);
        int strong = ModerationUi.alpha(0xB00000, .75F * f), none = ModerationUi.alpha(0xB00000, 0);
        g.fillGradient(0, 0, width, edge, strong, none);
        g.fillGradient(0, height - edge, width, height, none, strong);
        SlowdownClient.horizontalGradient(g, 0, 0, edge, height, strong, none);
        SlowdownClient.horizontalGradient(g, width - edge, 0, width, height, none, strong);
    }
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        Font font = mc.font;
        if (euforia > 0) {
            String title = "EUFORIA";
            float pop = 1 + .08F * Mth.sin((AbilityClient.now() + partial) * .6F);
            g.pose().pushPose(); g.pose().translate(width / 2F, 26, 0); g.pose().scale(2.2F * pop, 2.2F * pop, 1);
            g.drawString(font, title, -font.width(title) / 2, 0, 0xFFFF3B2E, true);
            g.pose().popPose();
            String left = String.format(Locale.ROOT, "%.1f s · daño +%d %%", euforia / 20F, Math.round(KannodiBalance.EUFORIA_DAMAGE_BONUS * 100));
            g.drawString(font, left, width / 2 - font.width(left) / 2, 50, 0xFFFFC0B0, true);
        }
        boolean legs = CharacterAbilities.wears(mc.player, EquipmentSlot.LEGS, CharacterAbilities.KANNODI);
        boolean head = CharacterAbilities.wears(mc.player, EquipmentSlot.HEAD, CharacterAbilities.KANNODI);
        // Leftover nails without Kannodi pieces: hidden if Exio's gauge takes this place.
        if (!legs && !head && (charge <= 0 || ExioPassivesClient.wearsAny(mc.player))) return;
        // Gauge right of the hotbar.
        int x = width / 2 + 98, y = height - 23, w = 92, h = 21;
        boolean full = charge >= maxCharge;
        float flash = full && nailsCooldown <= 0 ? .5F + .5F * Mth.sin((AbilityClient.now() + partial) * .5F) : 0;
        ModerationUi.panel(g, x, y, w, h, full ? GOLD : deniedFlash > 0 ? ModerationUi.RED : 0x6E7680, 1);
        if (legs || charge > 0) {
            // Nail icon.
            g.fill(x + 5, y + 4, x + 11, y + 6, 0xFFB9BEC6); g.fill(x + 7, y + 6, x + 9, y + 14, 0xFFB9BEC6); g.fill(x + 7, y + 14, x + 8, y + 16, 0xFFB9BEC6);
            int bx = x + 15, bw = w - 20;
            g.fill(bx, y + 5, bx + bw, y + 9, 0xFF2B2F36);
            g.fill(bx, y + 5, bx + (int)(bw * Mth.clamp(charge / maxCharge, 0, 1)), y + 9, full ? ModerationUi.alpha(GOLD, .7F + .3F * flash) : 0xFFB9BEC6);
            String text = nailsCooldown > 0 ? "Recarga " + (nailsCooldown + 19) / 20 + " s"
                    : full ? "¡LISTO! [" + NAILS_KEY.getTranslatedKeyMessage().getString() + "]" : Math.round(charge) + " / " + Math.round(maxCharge);
            g.drawString(font, font.plainSubstrByWidth(text, bw), bx, y + 11, full && nailsCooldown <= 0 ? ModerationUi.alpha(GOLD, .75F + .25F * flash) : ModerationUi.TEXT, false);
        }
        if (head) {
            // EUFORIA state dot: red = active, grey with seconds = cooldown, green = armed.
            int color = euforia > 0 ? 0xFFFF3B2E : euforiaCooldown > 0 ? 0xFF59616B : 0xFF7CF07C;
            g.fill(x + w - 7, y + 2, x + w - 3, y + 6, color);
            if (euforiaCooldown > 0 && euforia <= 0) {
                String cd = (euforiaCooldown + 19) / 20 + "";
                g.pose().pushPose(); g.pose().translate(x + w - 8 - font.width(cd) * .6F, y + 1.5F, 0); g.pose().scale(.6F, .6F, 1);
                g.drawString(font, cd, 0, 0, 0xFF9CA89D, false); g.pose().popPose();
            }
        }
    }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class KannodiPassivesRegistration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(NAILS_KEY); }
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("kannodi_euforia_filter", (gui, g, partial, width, height) -> renderFilter(g, partial, width, height));
            event.registerAboveAll("kannodi_passives", (gui, g, partial, width, height) -> render(g, partial, width, height));
        }
    }
}

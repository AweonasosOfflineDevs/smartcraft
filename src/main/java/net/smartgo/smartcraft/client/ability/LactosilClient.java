package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.LactoblastBalance;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;

/**
 * Lactosil on the client: aiming (R, then pick an enemy like CheemsFroger's target: left click launches, right click
 * or R cancels), the pointing pose for every visible Kannodi, and the "evolved" notice when the Clavos de la Venganza
 * reserve fills up and R becomes Lactoblast. The server decides everything; this only shows it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class LactosilClient {
    private LactosilClient() {}
    static final int GOLD = 0xF8D86C, MILK = 0xFFF8EC;
    private static boolean aiming;
    private static LivingEntity target;
    private static boolean targetValid;
    /** Visible Kannodis pointing: entity -> (target, start, ticks). */
    private record Point(int target, long start, int ticks) {}
    private static final Map<Integer, Point> POINTS = new HashMap<>();
    /** When the ultimate evolved (for the banner). */
    private static long evolvedAt = Long.MIN_VALUE;

    // ------------------------------------------------------------------ evolution
    /** The reserve filled up: R is Lactoblast now. */
    static boolean evolved() { return KannodiPassivesClient.charge >= KannodiPassivesClient.maxCharge; }
    static void onEvolved() {
        if (!KannodiClient.wearsFullSet()) return;
        evolvedAt = AbilityClient.now();
        if (aiming) cancel(false);
        AbilityClient.sound(SoundEvents.BEACON_POWER_SELECT, .9F, 1.2F);
        AbilityClient.sound(SoundEvents.PLAYER_LEVELUP, .6F, .8F);
    }

    // ------------------------------------------------------------------ aiming
    static boolean aiming() { return aiming; }
    static void toggle() {
        if (aiming) { cancel(true); return; }
        aiming = true; target = null;
        AbilityClient.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, .2F, 1.4F);
    }
    static void cancel(boolean sound) {
        if (aiming && sound) AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .18F, .7F);
        aiming = false; target = null;
    }
    /** Left click launches at the target, right click cancels. Returns true when it took the click. */
    static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
        if (!aiming) return false;
        event.setCanceled(true); event.setSwingHand(false);
        if (event.isUseItem()) { cancel(true); return true; }
        if (!event.isAttack()) return true;
        if (target != null && targetValid && KannodiClient.ready()) {
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Use(CharacterAbilities.KANNODI, target.getId(), false));
            aiming = false; target = null;
        } else AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .18F, .55F);
        return true;
    }
    private static LivingEntity pick() {
        var mc = Minecraft.getInstance(); var player = mc.player;
        if (player == null || mc.level == null) return null;
        Vec3 start = player.getEyePosition(), end = start.add(player.getLookAngle().scale(LactoblastBalance.LACTOSIL_RANGE));
        var wall = mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, start, end, player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
                e -> parent(e) != null && parent(e).isAlive() && !e.isSpectator() && e.isPickable(), start.distanceToSqr(end));
        return hit == null ? null : parent(hit.getEntity());
    }
    private static LivingEntity parent(Entity e) {
        if (e instanceof LivingEntity living) return living;
        if (e instanceof net.minecraftforge.entity.PartEntity<?> part && part.getParent() instanceof LivingEntity living) return living;
        return null;
    }
    /** Client guess (the server checks again): enemies only, no allies, pets or armor stands. */
    private static boolean enemy(LivingEntity e) {
        var player = Minecraft.getInstance().player;
        if (player == null || e == player || e instanceof ArmorStand || !(e instanceof Mob || e instanceof Player)) return false;
        if (player.isAlliedTo(e)) return false;
        return !(e instanceof TamableAnimal tame && tame.isTame() && player.getUUID().equals(tame.getOwnerUUID()));
    }

    // ------------------------------------------------------------------ pointing (all Kannodis)
    static void point(int entity, int target, int ticks) { POINTS.put(entity, new Point(target, AbilityClient.now(), ticks)); }
    private static float pointAmount(Point p, float t) {
        return smooth(t / 4) * smooth((p.ticks - t) / 6);
    }
    private static final HumanoidModel.ArmPose POINT_POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_LACTOSIL", false, LactosilClient::arm);
    private static Vec3 aimOf(LivingEntity entity, Point p) {
        var level = Minecraft.getInstance().level;
        Entity t = level == null ? null : level.getEntity(p.target);
        return t != null ? t.getBoundingBox().getCenter() : entity.getEyePosition().add(entity.getLookAngle().scale(10));
    }
    @SubscribeEvent(priority = EventPriority.LOW) public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity(); Point p = POINTS.get(player.getId());
        if (p == null || KannodiClient.CASTS.containsKey(player.getId())) return;
        float t = AbilityClient.now() - p.start + event.getPartialTick();
        if (t > p.ticks) return;
        // Square the body to the target so the arm points straight at it.
        Vec3 to = aimOf(player, p).subtract(player.getPosition(event.getPartialTick()));
        float yaw = (float)(Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
        float k = pointAmount(p, t);
        player.yBodyRot = player.yBodyRotO = Mth.rotLerp(k, player.yBodyRot, yaw);
        event.getRenderer().getModel().rightArmPose = POINT_POSE;
    }
    private static void arm(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        Point p = POINTS.get(entity.getId());
        if (p == null || arm != HumanoidArm.RIGHT) return;
        float partial = Minecraft.getInstance().getFrameTime(), t = AbilityClient.now() - p.start + partial, k = pointAmount(p, t);
        Vec3 shoulder = entity.getPosition(partial).add(0, entity.getBbHeight() * .76, 0), to = aimOf(entity, p).subtract(shoulder);
        float pitch = (float)Mth.atan2(-to.y, Math.sqrt(to.x * to.x + to.z * to.z));
        // A kick back up at every launch.
        float since = t - LactoblastBalance.LACTOSIL_POINT_TICKS, kick = 0;
        if (since >= 0 && since < LactoblastBalance.LACTOSIL_MISSILES * LactoblastBalance.LACTOSIL_GAP)
            kick = .18F * (1 - (since % LactoblastBalance.LACTOSIL_GAP) / LactoblastBalance.LACTOSIL_GAP);
        model.rightArm.xRot = Mth.lerp(k, model.rightArm.xRot, -Mth.HALF_PI + pitch - kick);
        model.rightArm.yRot = Mth.lerp(k, model.rightArm.yRot, -.08F);
        model.rightArm.zRot = Mth.lerp(k, model.rightArm.zRot, 0);
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { aiming = false; target = null; POINTS.clear(); return; }
        long now = AbilityClient.now();
        POINTS.values().removeIf(p -> now - p.start > p.ticks + 2 || now < p.start - 200);
        if (!aiming) return;
        if (!KannodiClient.ready() || evolved() || !KannodiClient.wearsFullSet()) { cancel(false); return; }
        target = pick(); targetValid = target != null && enemy(target);
    }

    // ------------------------------------------------------------------ world: the lock-on reticle
    @SubscribeEvent public static void renderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !aiming || target == null) return;
        var mc = Minecraft.getInstance(); float partial = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack(); pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        var buffers = mc.renderBuffers().bufferSource(); VertexConsumer out = buffers.getBuffer(ModerationRenderType.GLOW);
        Matrix4f m = pose.last().pose();
        Vec3 feet = target.getPosition(partial);
        float r = target.getBbWidth() * .75F + .45F, h = target.getBbHeight(), spin = (AbilityClient.now() + partial) * .12F;
        int color = targetValid ? GOLD : ModerationUi.RED;
        ring(out, m, feet.add(0, .05, 0), r, spin, color, .85F);
        ring(out, m, feet.add(0, h + .25, 0), r * .7F, -spin * 1.5F, color, .7F);
        // Four vertical lines joining them, turning.
        for (int i = 0; i < 4; i++) {
            float a = spin + i * Mth.HALF_PI;
            Vec3 bottom = feet.add(Mth.cos(a) * r, .05, Mth.sin(a) * r), top = feet.add(Mth.cos(a) * r * .7F, h + .25, Mth.sin(a) * r * .7F);
            Vec3 across = new Vec3(-Mth.sin(a), 0, Mth.cos(a)).scale(.035);
            quad(out, m, bottom.subtract(across), bottom.add(across), top.add(across), top.subtract(across), color, .45F);
        }
        buffers.endBatch(ModerationRenderType.GLOW);
        pose.popPose();
    }
    private static void ring(VertexConsumer out, Matrix4f m, Vec3 c, float r, float spin, int color, float alpha) {
        int n = 32; float w = .07F;
        for (int i = 0; i < n; i++) {
            if (i % 8 >= 6) continue; // dashed
            float a0 = spin + Mth.TWO_PI * i / n, a1 = spin + Mth.TWO_PI * (i + 1) / n;
            quad(out, m, c.add(Mth.cos(a0) * (r - w), 0, Mth.sin(a0) * (r - w)), c.add(Mth.cos(a1) * (r - w), 0, Mth.sin(a1) * (r - w)),
                    c.add(Mth.cos(a1) * (r + w), 0, Mth.sin(a1) * (r + w)), c.add(Mth.cos(a0) * (r + w), 0, Mth.sin(a0) * (r + w)), color, alpha);
        }
    }
    private static void quad(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        int r = color >> 16 & 255, g = color >> 8 & 255, bl = color & 255, A = (int)(Mth.clamp(alpha, 0, 1) * 255);
        for (Vec3 v : new Vec3[]{a, b, c, d}) out.vertex(m, (float)v.x, (float)v.y, (float)v.z).color(r, g, bl, A).endVertex();
    }

    // ------------------------------------------------------------------ HUD: aiming panel and the evolution banner
    static void render(GuiGraphics g, int width, int height) {
        var mc = Minecraft.getInstance(); var font = mc.font;
        if (aiming) {
            int cx = width / 2, cy = height / 2, color = target == null ? ModerationUi.MUTED : targetValid ? GOLD : ModerationUi.RED;
            for (int sign : new int[]{-1, 1}) {
                g.fill(cx + sign * 9 - (sign < 0 ? 0 : 4), cy - 9, cx + sign * 9 + (sign < 0 ? 4 : 0), cy - 7, color | 0xFF000000);
                g.fill(cx + sign * 9 - (sign < 0 ? 0 : 4), cy + 7, cx + sign * 9 + (sign < 0 ? 4 : 0), cy + 9, color | 0xFF000000);
            }
            String what = target == null ? "Apunta a un enemigo" : targetValid ? "Objetivo: " + target.getDisplayName().getString() : "No es un enemigo";
            g.drawCenteredString(font, "LACTOSIL · 6 misiles de leche", cx, height - 116, GOLD);
            g.drawCenteredString(font, font.plainSubstrByWidth(what, width - 40), cx, height - 105, color);
            g.drawCenteredString(font, "[Clic izquierdo] Lanzar  ·  [Clic derecho] Cancelar", cx, height - 94, ModerationUi.MUTED);
        }
        long since = AbilityClient.now() - evolvedAt;
        float alpha = smooth(since / 6F) * smooth((80 - since) / 15F);
        // Text with almost no alpha would be drawn opaque (Font treats it as unset): skip those frames.
        if (evolvedAt != Long.MIN_VALUE && since < 80 && evolved() && alpha > .05F) {
            float pulse = .5F + .5F * Mth.sin(since * .5F);
            int a = (int)(alpha * 255) << 24, y = height / 5;
            g.pose().pushPose(); g.pose().translate(width / 2F, y, 0); g.pose().scale(2, 2, 1);
            g.drawCenteredString(font, "¡LA ULTI EVOLUCIONÓ!", 0, 0, a | (pulse > .5F ? 0xFFF6D8 : GOLD));
            g.pose().popPose();
            g.drawCenteredString(font, "LACTOSIL  ➜  LACTOBLAST MK-IV", width / 2, y + 22, a | GOLD);
            g.drawCenteredString(font, "Pulsa [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "] para usarlo (gasta los Clavos de la Venganza)",
                    width / 2, y + 34, a | 0xE9F9E7);
        }
    }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
}

package net.smartgo.smartcraft.client.armor;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.smartgo.smartcraft.ability.LactoblastBalance;
import net.smartgo.smartcraft.ability.LactoblastGeometry;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Integration layer between Lactoblast MK-IV and the (pending) Blockbench Kannodi model.
 * Combat never depends on this class: it only drives animation and visual beam origins.
 *
 * <p>How the future model plugs in:
 * <ol>
 *   <li>Implement {@link Model} (bake the Blockbench layers, return one HumanoidModel per slot) and call
 *       {@link #install(Model)} from a client MOD-bus setup event.</li>
 *   <li>In {@link Model#armorModel} drive the bones from the {@link Pose} channels (jacket/shirt opening,
 *       arms, udder, emitter glow...).</li>
 *   <li>While rendering the CHEST piece, transform the pivot of emitter_1..emitter_4 with the current
 *       PoseStack matrix and call {@link #reportEmitter}; beams then start exactly at the bones.</li>
 * </ol>
 * Installed: {@link KannodiArmorClient} (steps 1 and 2: jacket and shirt). The limbs still use the vanilla-limb
 * pose from KannodiClient (copied onto the armor), and the suit has no udder or emitter_1..4 bones yet, so the
 * beams start at the config offsets from {@link LactoblastBalance#EMITTER_OFFSETS}.
 */
@OnlyIn(Dist.CLIENT)
public final class KannodiRig {
    private KannodiRig() {}

    /**
     * Animation channels, each 0..1 unless noted. Two-beat "power up" like a super transformation:
     * {@code crouch}: hunched forward, fists clenched low, trembling while it charges;
     * {@code burst}: the release, chest out, arms flung down and back, head up (may overshoot past 1 on the snap).
     * The beams start exactly when {@code burst} lands (end of the charge).
     */
    public record Pose(float stance, float armsBack, float torsoLean, float jacketOpen, float shirtOpen,
            float udderExposed, float emitterCharge, float channel, float crouch, float burst) {
        public static final Pose REST = new Pose(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        public boolean rest() { return equals(REST); }
    }

    /** Implemented by the Blockbench-based armor renderer once the model exists. */
    public interface Model {
        /** Return the model to render for this slot (or {@code original}), already posed with {@code pose}. */
        HumanoidModel<?> armorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original, Pose pose);
        /** False while the model only covers some slots; vanilla limbs keep the placeholder pose then. */
        default boolean drivesBody() { return false; }
    }
    private static Model model;
    public static void install(Model implementation) { model = implementation; }
    public static boolean modelDrivesBody() { return model != null && model.drivesBody(); }
    public static HumanoidModel<?> armorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        if (model == null) return original;
        return model.armorModel(wearer, stack, slot, original, pose(wearer, Minecraft.getInstance().getFrameTime()));
    }

    // ------------------------------------------------------------------ timeline (cosmetic, client only)
    /** Keyframe windows inside the 30-tick preparation, in ticks: {start, end}. */
    private static final float C = LactoblastBalance.CHARGE_TICKS;
    /** Quick hunch, then charge while trembling; the release snaps in the last ticks and the beams fire as it lands. */
    public static final float[] STANCE = {0, 4}, CROUCH = {0, 5}, CHARGE = {4, C}, RELEASE = {C - 4, C},
            JACKET_OPEN = {C - 4, C - 1}, SHIRT_OPEN = {C - 3, C}, UDDER = {C - 3, C};
    /** Recovery windows after the ability ends, in ticks: suit closes first, then the posture. */
    public static final float[] CLOSE_SUIT = {0, 6}, RECOVER_POSTURE = {4, LactoblastBalance.RECOVER_TICKS};

    private static float ramp(float t, float[] window) { return Mth.clamp((t - window[0]) / (window[1] - window[0]), 0, 1); }
    private static float smooth(float k) { return k * k * (3 - 2 * k); }
    /** Snap with a small overshoot (ends at exactly 1). */
    private static float backOut(float k) { k = Mth.clamp(k, 0, 1) - 1; return 1 + 2.4F * k * k * k + 1.4F * k * k; }

    /** Pose at {@code elapsed} ticks since activation (no recovery). */
    public static Pose timeline(float elapsed) {
        if (elapsed < 0) return Pose.REST;
        float channel = elapsed >= C ? 1 : 0;
        float release = ramp(elapsed, RELEASE), burst = release <= 0 ? 0 : backOut(release);
        float crouch = smooth(ramp(elapsed, CROUCH)) * (1 - smooth(release));
        return new Pose(smooth(ramp(elapsed, STANCE)), burst, crouch - burst,
                smooth(ramp(elapsed, JACKET_OPEN)), smooth(ramp(elapsed, SHIRT_OPEN)), smooth(ramp(elapsed, UDDER)),
                smooth(ramp(elapsed, CHARGE)), channel, crouch, burst);
    }
    /** Pose while recovering: starts from the pose the ability ended in (also if it was cancelled early). */
    public static Pose recovery(float endElapsed, float sinceEnd) {
        Pose from = timeline(Math.min(endElapsed, LactoblastBalance.TOTAL_TICKS - 1));
        float suit = 1 - smooth(ramp(sinceEnd, CLOSE_SUIT)), posture = 1 - smooth(ramp(sinceEnd, RECOVER_POSTURE));
        return new Pose(from.stance() * posture, from.armsBack() * posture, from.torsoLean() * posture,
                from.jacketOpen() * suit, from.shirtOpen() * suit, from.udderExposed() * suit, 0, 0,
                from.crouch() * posture, Math.min(from.burst(), 1) * posture);
    }
    /** Current pose of an entity, from the server-driven cast state. */
    public static Pose pose(LivingEntity entity, float partial) {
        return net.smartgo.smartcraft.client.ability.KannodiClient.pose(entity.getId(), partial);
    }

    // ------------------------------------------------------------------ emitters
    private record Reported(Vec3 position, long frame) {}
    private static final Map<Long, Reported> EMITTERS = new HashMap<>();
    private static long frame;
    /** Call once per rendered frame (done by KannodiClient). */
    public static void nextFrame() { frame++; if (frame % 600 == 0) EMITTERS.values().removeIf(r -> frame - r.frame > 2); }
    private static long key(int entityId, int index) { return ((long)entityId << 2) | index; }

    /** Report a bone position in world space for this frame (index 0..3 = emitter_1..emitter_4). */
    public static void reportEmitter(LivingEntity entity, int index, Vec3 world) {
        if (index >= 0 && index < LactoblastBalance.LASERS) EMITTERS.put(key(entity.getId(), index), new Reported(world, frame));
    }
    /**
     * Convenience for model code: {@code pose} is the PoseStack matrix at the emitter bone while the entity is
     * rendered (level PoseStack: view rotation + camera-relative translation), {@code x,y,z} the bone pivot in that
     * space (model units / 16 already applied). The view rotation (GameRenderer: Rx(pitch) * Ry(yaw + 180)) is
     * undone here; camera roll is assumed to be 0.
     */
    public static void reportEmitter(LivingEntity entity, int index, Matrix4f pose, float x, float y, float z) {
        Vector4f p = pose.transform(new Vector4f(x, y, z, 1));
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        org.joml.Vector3f v = new org.joml.Vector3f(p.x(), p.y(), p.z());
        v.rotate(com.mojang.math.Axis.XP.rotationDegrees(-camera.getXRot()));
        v.rotate(com.mojang.math.Axis.YP.rotationDegrees(-(camera.getYRot() + 180F)));
        Vec3 c = camera.getPosition();
        reportEmitter(entity, index, new Vec3(v.x() + c.x, v.y() + c.y, v.z() + c.z));
    }
    /** Beam origin used by the visuals: the reported bone this frame, otherwise the shared config offsets. */
    public static Vec3 emitter(LivingEntity entity, int index, Vec3 feet, float yaw) {
        Reported reported = EMITTERS.get(key(entity.getId(), index));
        if (reported != null && frame - reported.frame <= 1) return reported.position;
        return LactoblastGeometry.fallbackEmitter(feet, yaw, index);
    }
}

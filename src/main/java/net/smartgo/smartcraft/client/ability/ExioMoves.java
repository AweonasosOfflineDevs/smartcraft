package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.ExioBalance;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Exio's critical-strike combos (cosmetic). Every blow that lands on a critical profile plays one of five moves,
 * never the same one twice in a row. Empty-handed (or holding something that is not a weapon): hook, kick, flurry of
 * punches, off-hand hook, jab. With a weapon (sword, axe, trident...): thrust, rising cut, falling cut, horizontal cut
 * and an X cut (two diagonals, a Zorro mark in the shape of an X). Visible in third person (arms, legs, torso) and in
 * first person (held item, both bare arms and the kicking leg). Exio's client picks the move and tells the server,
 * which relays it to the players watching him.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class ExioMoves {
    private ExioMoves() {}
    private static final float N = Float.NaN;

    // ================================================================ data
    /** Third-person columns (radians; arm yaw and roll are "outward" positive, mirrored per arm). NaN = keep vanilla. */
    static final int M_ARM_X = 0, M_ARM_Y = 1, M_ARM_Z = 2, O_ARM_X = 3, O_ARM_Y = 4, O_ARM_Z = 5, M_LEG = 6, O_LEG = 7, BODY = 8;
    /** Crit FX shapes, chosen by the move. */
    public static final int FX_PUNCH = 0, FX_FLURRY = 1, FX_THRUST = 2, FX_VERTICAL = 3, FX_HORIZONTAL = 4, FX_X = 5;

    /** Keyframes: each key is {time, values...}; values between keys are eased (smoothstep). NaN stays NaN. */
    private static final class Track {
        final float[][] keys;
        Track(float[]... keys) { this.keys = keys; }
        float[] at(float t) {
            if (t <= keys[0][0]) return row(keys[0]);
            for (int i = 0; i < keys.length - 1; i++) {
                float[] a = keys[i], b = keys[i + 1];
                if (t > b[0]) continue;
                float k = smooth((t - a[0]) / Math.max(1.0E-3F, b[0] - a[0]));
                float[] out = new float[a.length - 1];
                for (int j = 1; j < a.length; j++) out[j - 1] = Float.isNaN(a[j]) || Float.isNaN(b[j]) ? N : Mth.lerp(k, a[j], b[j]);
                return out;
            }
            return row(keys[keys.length - 1]);
        }
        private static float[] row(float[] key) { float[] out = new float[key.length - 1]; System.arraycopy(key, 1, out, 0, out.length); return out; }
    }
    private static float[] k(float t, float... v) { float[] key = new float[v.length + 1]; key[0] = t; System.arraycopy(v, 0, key, 1, v.length); return key; }

    /** A pose at one instant: third-person columns, and first-person offsets (x, y, z, pitch, yaw, roll) or null if hidden. */
    record Frame(float weight, float[] tp, float[] fpMain, float[] fpOff, float[] fpLeg, float[] body) {}
    /** Whole-body columns: lean forward (deg), twist (deg, same sense as BODY), roll (deg), lift (blocks), step forward (blocks). */
    static final int B_LEAN = 0, B_TWIST = 1, B_ROLL = 2, B_LIFT = 3, B_STEP = 4;

    /** One move. {@code impacts}: ticks at which a blow lands (the crit FX wait for the first one). */
    abstract static class Move {
        final String name; final float duration; final float[] impacts; final int fx;
        /** The whole body (see B_*): leaning, twisting, crouching, stepping in. Null = still. */
        Track body;
        Move(String name, float duration, int fx, float... impacts) { this.name = name; this.duration = duration; this.fx = fx; this.impacts = impacts; }
        abstract Frame frame(float t, float weight);
    }
    private static final class Keyed extends Move {
        final Track tp, main, off, leg;
        Keyed(String name, float duration, int fx, float[] impacts, Track tp, Track main, Track off, Track leg) {
            super(name, duration, fx, impacts); this.tp = tp; this.main = main; this.off = off; this.leg = leg;
        }
        @Override Frame frame(float t, float w) {
            return new Frame(w, tp.at(t), main == null ? new float[6] : main.at(t), off == null ? null : off.at(t), leg == null ? null : leg.at(t),
                    body == null ? new float[5] : body.at(t));
        }
    }
    /** Flurry: six alternating straight punches, two ticks each. */
    private static final class Flurry extends Move {
        static final float FIRST = 2, EACH = 2; static final int COUNT = 6;
        Flurry() { super("Lluvia de golpes", FIRST + EACH * COUNT + 3, FX_FLURRY, FIRST + 1); }
        @Override Frame frame(float t, float w) {
            float eMain = 0, eOff = 0;
            if (t >= FIRST && t < FIRST + EACH * COUNT) {
                int i = (int)((t - FIRST) / EACH); float f = (t - FIRST) / EACH - i, e = Mth.sin(f * Mth.PI);
                if (i % 2 == 0) eMain = e; else eOff = e;
            }
            float[] tp = {-1.05F - .55F * eMain, -.25F + .2F * eMain, .1F, -1.05F - .55F * eOff, -.25F + .2F * eOff, .1F, N, N, .3F * (eOff - eMain)};
            float[] main = {-.06F * eMain, -.04F + .08F * eMain, .06F - .5F * eMain, 0, -6 * eMain, 0};
            float[] off = {-.06F * eOff, -.04F + .08F * eOff, .06F - .5F * eOff, 0, -6 * eOff, 0};
            // The whole torso drives each punch: twisting to the punching side, leaning in, a small bounce.
            float swing = eOff - eMain, ramp = smooth(t / FIRST);
            float[] body = {12 * ramp, 22 * swing, 4 * swing, -.06F * ramp + .03F * Math.abs(swing), .18F * ramp + .08F * Math.max(eMain, eOff)};
            return new Frame(w, tp, main, off, null, body);
        }
    }

    private static final Move[] FIST = {
            // Hook with the main arm: elbow out, torso winds back, swings across.
            new Keyed("Gancho", 11, FX_PUNCH, new float[]{5},
                    new Track(k(0, -1.3F, .6F, .6F, -1F, -.3F, .1F, N, N, .4F), k(3, -1.3F, .6F, .6F, -1F, -.3F, .1F, N, N, .4F),
                            k(5, -1.55F, -.9F, .4F, -1F, -.3F, .1F, N, N, -.55F), k(11, -1.55F, -.9F, .4F, -1F, -.3F, .1F, N, N, -.55F)),
                    new Track(k(0, .18F, -.02F, .08F, 0, 30, -10), k(3, .18F, -.02F, .08F, 0, 30, -10),
                            k(5, -.42F, .06F, -.22F, 0, -60, -15), k(11, -.42F, .06F, -.22F, 0, -60, -15)),
                    null, null),
            // Front kick with the main-side leg: chamber, snap forward, hold, back down.
            new Keyed("Patada", 12, FX_PUNCH, new float[]{5.5F},
                    new Track(k(0, -.8F, -.2F, .2F, -.9F, -.3F, .1F, 0, 0, -.1F), k(3, -.8F, -.2F, .2F, -.9F, -.3F, .1F, .5F, .1F, .2F),
                            k(5.5F, .3F, .1F, .3F, -1F, -.3F, .2F, -1.6F, .25F, -.25F), k(12, .3F, .1F, .3F, -1F, -.3F, .2F, -1.6F, .25F, -.25F)),
                    new Track(k(0, 0, -.06F, .04F, 0, 0, 0), k(12, 0, -.12F, .06F, 0, 0, 0)),
                    null,
                    new Track(k(0, 0, -.45F, .35F, -60, 0, 0), k(3, 0, -.5F, .35F, -70, 0, 0),
                            k(5.5F, -.05F, 0, -.15F, 10, 0, 0), k(12, -.05F, 0, -.15F, 10, 0, 0))),
            new Flurry(),
            // Hook with the other arm.
            new Keyed("Gancho izquierdo", 11, FX_PUNCH, new float[]{5},
                    new Track(k(0, -1F, -.3F, .1F, -1.3F, .6F, .6F, N, N, -.4F), k(3, -1F, -.3F, .1F, -1.3F, .6F, .6F, N, N, -.4F),
                            k(5, -1F, -.3F, .1F, -1.55F, -.9F, .4F, N, N, .55F), k(11, -1F, -.3F, .1F, -1.55F, -.9F, .4F, N, N, .55F)),
                    new Track(k(0, 0, -.05F, .05F, 0, 0, 0), k(11, 0, -.05F, .05F, 0, 0, 0)),
                    new Track(k(0, .18F, -.02F, .08F, 0, 30, -10), k(3, .18F, -.02F, .08F, 0, 30, -10),
                            k(5, -.42F, .06F, -.22F, 0, -60, -15), k(11, -.42F, .06F, -.22F, 0, -60, -15)),
                    null),
            // Jab: short and fast.
            new Keyed("Jab", 9, FX_PUNCH, new float[]{3.5F},
                    new Track(k(0, -1.2F, .1F, .1F, -1F, -.3F, .1F, N, N, .2F), k(2, -1.2F, .1F, .1F, -1F, -.3F, .1F, N, N, .2F),
                            k(3.5F, -1.6F, -.1F, 0, -1F, -.3F, .1F, N, N, -.35F), k(9, -1.6F, -.1F, 0, -1F, -.3F, .1F, N, N, -.35F)),
                    new Track(k(0, 0, -.05F, .12F, 0, 0, 0), k(2, 0, -.05F, .12F, 0, 0, 0), k(3.5F, -.1F, .08F, -.5F, 0, -8, 0), k(9, -.1F, .08F, -.5F, 0, -8, 0)),
                    new Track(k(0, 0, -.1F, .1F, 0, 10, 0), k(9, 0, -.1F, .1F, 0, 10, 0)),
                    null),
    };
    private static final Move[] BLADE = {
            // Thrust: pull back, lunge with the point forward (front foot steps in).
            new Keyed("Estocada", 11, FX_THRUST, new float[]{5},
                    new Track(k(0, -1F, .2F, .1F, N, N, N, 0, 0, .3F), k(3, -1F, .2F, .1F, N, N, N, 0, 0, .3F),
                            k(5, -1.6F, -.05F, 0, N, N, N, -.5F, .4F, -.3F), k(11, -1.6F, -.05F, 0, N, N, N, -.5F, .4F, -.3F)),
                    new Track(k(0, .05F, -.05F, .25F, -55, 10, 0), k(3, .05F, -.05F, .25F, -55, 10, 0),
                            k(5, -.12F, .05F, -.65F, -80, -5, 0), k(11, -.12F, .05F, -.65F, -80, -5, 0)),
                    null, null),
            // Rising cut: blade low, sweeps up and over.
            new Keyed("Corte ascendente", 11, FX_VERTICAL, new float[]{5},
                    new Track(k(0, -.2F, .3F, .3F, N, N, N, N, N, .2F), k(3, -.2F, .3F, .3F, N, N, N, N, N, .2F),
                            k(5, -2.9F, -.1F, 0, N, N, N, N, N, -.2F), k(11, -2.9F, -.1F, 0, N, N, N, N, N, -.2F)),
                    new Track(k(0, .05F, -.35F, .05F, -110, 10, 0), k(3, .05F, -.35F, .05F, -110, 10, 0),
                            k(5, -.05F, .3F, -.25F, 40, -5, 0), k(11, -.05F, .3F, -.25F, 40, -5, 0)),
                    null, null),
            // Falling cut: blade over the head, down through the target.
            new Keyed("Corte descendente", 11, FX_VERTICAL, new float[]{5},
                    new Track(k(0, -3F, .1F, .1F, N, N, N, N, N, .1F), k(3, -3F, .1F, .1F, N, N, N, N, N, .1F),
                            k(5, -.7F, -.1F, 0, N, N, N, N, N, -.15F), k(11, -.7F, -.1F, 0, N, N, N, N, N, -.15F)),
                    new Track(k(0, -.05F, .25F, .1F, 65, 5, 0), k(3, -.05F, .25F, .1F, 65, 5, 0),
                            k(5, -.15F, -.3F, -.3F, -85, -10, 0), k(11, -.15F, -.3F, -.3F, -85, -10, 0)),
                    null, null),
            // Horizontal cut, right to left.
            new Keyed("Corte horizontal", 11, FX_HORIZONTAL, new float[]{5},
                    new Track(k(0, -1.9F, .9F, .3F, N, N, N, N, N, .35F), k(3, -1.9F, .9F, .3F, N, N, N, N, N, .35F),
                            k(5, -1.3F, -1F, -.1F, N, N, N, N, N, -.5F), k(11, -1.3F, -1F, -.1F, N, N, N, N, N, -.5F)),
                    new Track(k(0, .12F, .02F, .05F, 0, 55, -60), k(3, .12F, .02F, .05F, 0, 55, -60),
                            k(5, -.45F, -.02F, -.25F, -10, -75, -70), k(11, -.45F, -.02F, -.25F, -10, -75, -70)),
                    null, null),
            // The X: two diagonal cuts, upper right to lower left, then upper left to lower right.
            new Keyed("Corte en X", 15, FX_X, new float[]{5, 9},
                    new Track(k(0, -2.7F, .8F, .4F, N, N, N, N, N, .4F), k(3, -2.7F, .8F, .4F, N, N, N, N, N, .4F),
                            k(5, -.7F, -.9F, -.1F, N, N, N, N, N, -.4F), k(7, -2.7F, -.8F, -.3F, N, N, N, N, N, -.4F),
                            k(9, -.7F, .8F, .3F, N, N, N, N, N, .35F), k(15, -.7F, .8F, .3F, N, N, N, N, N, .35F)),
                    new Track(k(0, .25F, .25F, .05F, 40, 50, -45), k(3, .25F, .25F, .05F, 40, 50, -45),
                            k(5, -.35F, -.3F, -.3F, -60, -60, -45), k(7, -.3F, .25F, 0, 40, -50, 45),
                            k(9, .3F, -.3F, -.3F, -60, 60, 45), k(15, .3F, -.3F, -.3F, -60, 60, 45)),
                    null, null),
    };

    static {
        // Fists. The torso winds up against the blow, then the whole body turns, leans and steps through it.
        FIST[0].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -4, 28, 6, -.06F, -.05F), k(5, 16, -38, -10, -.1F, .3F), k(11, 16, -38, -10, -.1F, .3F));
        FIST[1].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -6, 12, 4, .06F, 0), k(5.5F, -24, -18, -6, .12F, .2F), k(12, -24, -18, -6, .12F, .2F));
        FIST[3].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -4, -28, -6, -.06F, -.05F), k(5, 16, 38, 10, -.1F, .3F), k(11, 16, 38, 10, -.1F, .3F));
        FIST[4].body = new Track(k(0, 0, 0, 0, 0, 0), k(2, 3, 12, 2, -.03F, 0), k(3.5F, 12, -20, -4, -.05F, .35F), k(9, 12, -20, -4, -.05F, .35F));
        // Blades. Lunges, a crouch that springs up, a jump that cuts down, full-body turns.
        BLADE[0].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -6, 22, 4, -.04F, -.12F), k(5, 22, -26, -4, -.18F, .55F), k(11, 22, -26, -4, -.18F, .55F));
        BLADE[1].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, 20, 16, 4, -.25F, .05F), k(5, -16, -12, -4, .28F, .15F), k(11, -16, -12, -4, .28F, .15F));
        BLADE[2].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -14, 8, 0, .18F, 0), k(5, 30, -8, 0, -.28F, .25F), k(11, 30, -8, 0, -.28F, .25F));
        BLADE[3].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, 6, 42, 6, -.08F, -.05F), k(5, 12, -58, -8, -.12F, .2F), k(11, 12, -58, -8, -.12F, .2F));
        BLADE[4].body = new Track(k(0, 0, 0, 0, 0, 0), k(3, -6, 36, 10, .05F, 0), k(5, 18, -36, -12, -.12F, .2F),
                k(7, -6, -30, -10, .06F, .2F), k(9, 18, 36, 12, -.12F, .35F), k(15, 18, 36, 12, -.12F, .35F));
    }

    // ================================================================ state
    private record Anim(int step, long start) {}
    /** Entity id -> its current combo move. */
    private static final Map<Integer, Anim> ANIMS = new HashMap<>();
    private static int lastStep = -1;
    private static final RandomSource RANDOM = RandomSource.create();

    static void clear() { ANIMS.clear(); lastStep = -1; }

    /** Exio landed (or is lunging into) a critical profile: plays a combo move, never the last one again, and tells the server. */
    static void crit() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int count = ExioBalance.COMBO_STEPS, step = RANDOM.nextInt(lastStep < 0 ? count : count - 1);
        if (lastStep >= 0 && step >= lastStep) step++;
        lastStep = step;
        ANIMS.put(player.getId(), new Anim(step, AbilityClient.now()));
        AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioCombo(step));
    }
    /** Another player's combo move, relayed by the server. */
    public static void remote(int entity, int step) {
        if (step >= 0 && step < ExioBalance.COMBO_STEPS) ANIMS.put(entity, new Anim(step, AbilityClient.now()));
    }
    static void tick() {
        long now = AbilityClient.now();
        ANIMS.values().removeIf(a -> now < a.start || now - a.start > 24);
    }

    static boolean weapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof TieredItem || stack.getItem() instanceof TridentItem
                || stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE);
    }
    private static Move move(LivingEntity entity, Anim anim) { return (weapon(entity.getMainHandItem()) ? BLADE : FIST)[anim.step]; }

    /** For the crit FX of {@code entity}'s strike: when the blow lands (game time) and the shape; null if no move is playing. */
    record Impact(long at, int fx, float second) {}
    static Impact impact(int entityId) {
        Anim anim = ANIMS.get(entityId);
        var level = Minecraft.getInstance().level;
        if (anim == null || level == null || !(level.getEntity(entityId) instanceof LivingEntity e)) return null;
        Move move = move(e, anim);
        float first = move.impacts[0];
        return new Impact(anim.start + Math.round(first), move.fx, move.impacts.length > 1 ? move.impacts[1] - first : 0);
    }

    private static Frame frame(LivingEntity entity, Anim anim, float partial) {
        Move move = move(entity, anim);
        float t = AbilityClient.now() - anim.start + partial;
        if (t < 0 || t >= move.duration) return null;
        float w = Math.min(smooth(t / 2), smooth((move.duration - t) / 4));
        return move.frame(t, w);
    }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    // ================================================================ third person
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_EXIO_COMBO", false, ExioMoves::limbs);
    /** Players whose vanilla swing was hidden this frame: entity id -> the values to restore. */
    private static final Map<Integer, float[]> SWING = new HashMap<>();

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        Anim anim = ANIMS.get(player.getId());
        if (anim == null || frame(player, anim, event.getPartialTick()) == null) return;
        var model = event.getRenderer().getModel();
        model.rightArmPose = POSE; model.leftArmPose = POSE;
        // The vanilla swing would play on top of the move: hidden for this frame, restored in Post.
        SWING.put(player.getId(), new float[]{player.attackAnim, player.oAttackAnim});
        player.attackAnim = player.oAttackAnim = 0;
        // The whole body moves with the blow (popped in Post).
        Frame f = frame(player, anim, event.getPartialTick());
        float mirror = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1, w = f.weight;
        float bodyYaw = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        PUSHED.add(player.getId());
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));   // into the body's frame: forward is -Z
        pose.translate(0, f.body[B_LIFT] * w, -f.body[B_STEP] * w);
        pose.translate(0, .9F, 0);                               // pivot at the hips
        pose.mulPose(Axis.XP.rotationDegrees(-f.body[B_LEAN] * w));
        pose.mulPose(Axis.ZP.rotationDegrees(f.body[B_ROLL] * mirror * w));
        pose.mulPose(Axis.YP.rotationDegrees(-f.body[B_TWIST] * mirror * w));
        pose.translate(0, -.9F, 0);
        pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - 180));
    }
    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();
    @SubscribeEvent(receiveCanceled = true)
    public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        var player = event.getEntity();
        float[] swing = SWING.remove(player.getId());
        if (swing != null) { player.attackAnim = swing[0]; player.oAttackAnim = swing[1]; }
        if (PUSHED.remove(player.getId())) event.getPoseStack().popPose();
    }

    /** First person: the camera follows a little of the body's lean, turn and roll. */
    @SubscribeEvent
    public static void camera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        Anim anim = ANIMS.get(mc.player.getId());
        if (anim == null) return;
        Frame f = frame(mc.player, anim, (float)event.getPartialTick());
        if (f == null) return;
        float mirror = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1, w = f.weight;
        event.setPitch(event.getPitch() + f.body[B_LEAN] * .25F * w);
        event.setYaw(event.getYaw() - f.body[B_TWIST] * .12F * mirror * w);
        event.setRoll(event.getRoll() + (f.body[B_ROLL] * .45F + f.body[B_TWIST] * .06F) * mirror * w);
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        Anim anim = ANIMS.get(entity.getId());
        if (anim == null) return;
        Frame f = frame(entity, anim, Minecraft.getInstance().getFrameTime());
        if (f == null) return;
        float w = f.weight; float[] p = f.tp;
        HumanoidArm mainArm = entity.getMainArm();
        float mirror = mainArm == HumanoidArm.RIGHT ? 1 : -1;
        float body = Float.isNaN(p[BODY]) ? model.body.yRot : p[BODY] * mirror * w;
        model.body.yRot = body;
        boolean main = arm == mainArm;
        float out = arm == HumanoidArm.RIGHT ? 1 : -1;
        ModelPart limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart leg = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
        // The arms follow the torso twist, like the vanilla swing.
        limb.z = out * Mth.sin(body) * 5; limb.x = -out * Mth.cos(body) * 5;
        int c = main ? M_ARM_X : O_ARM_X;
        if (!Float.isNaN(p[c])) {
            limb.xRot = Mth.lerp(w, limb.xRot, p[c]);
            limb.yRot = Mth.lerp(w, limb.yRot, p[c + 1] * out) + body;
            limb.zRot = Mth.lerp(w, limb.zRot, p[c + 2] * out);
        } else limb.yRot += body;
        float legX = p[main ? M_LEG : O_LEG];
        if (!Float.isNaN(legX)) { leg.xRot = Mth.lerp(w, leg.xRot, legX); leg.zRot = Mth.lerp(w, leg.zRot, .05F * out); }
    }

    // ================================================================ first person
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void renderHand(RenderHandEvent event) {
        if (event.isCanceled()) return;
        var mc = Minecraft.getInstance(); AbstractClientPlayer player = mc.player;
        if (player == null || player.isUsingItem()) return;
        Anim anim = ANIMS.get(player.getId());
        if (anim == null) return;
        Frame f = frame(player, anim, event.getPartialTick());
        if (f == null) return;
        // The off hand is drawn by the main hand's pass while a move plays (hidden if the move does not use it).
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        HumanoidArm mainArm = player.getMainArm();
        float s = mainArm == HumanoidArm.RIGHT ? 1 : -1, w = f.weight, equip = event.getEquipProgress();
        PoseStack pose = event.getPoseStack(); MultiBufferSource buffers = event.getMultiBufferSource(); int light = event.getPackedLight();
        PlayerRenderer renderer = (PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(player);
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) arm(pose, renderer, player, buffers, light, s, equip, f.fpMain, w, 0);
        else {
            // The held item, from vanilla's hand position (without its swing), the move applied at the grip.
            pose.pushPose();
            pose.translate(s * .56F, -.52F + equip * -.6F, -.72F);
            offset(pose, f.fpMain, s, w);
            mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                    s > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    s < 0, pose, buffers, light);
            pose.popPose();
        }
        // Off arm and kicking leg slide in from below the screen as the move starts, and out as it ends.
        if (f.fpOff != null) arm(pose, renderer, player, buffers, light, -s, 0, f.fpOff, w, (1 - w) * -.7F);
        if (f.fpLeg != null) leg(pose, renderer, player, buffers, light, s, f.fpLeg, w);
    }
    /** A bare arm built like vanilla's (without its swing), side {@code f} (1 right, -1 left), the move applied at the shoulder. */
    static void arm(PoseStack pose, PlayerRenderer renderer, AbstractClientPlayer player, MultiBufferSource buffers, int light,
                            float f, float equip, float[] o, float w, float drop) {
        pose.pushPose();
        pose.translate(f * .64F, -.6F + equip * -.6F + drop, -.72F);
        offset(pose, o, f, w);
        pose.mulPose(Axis.YP.rotationDegrees(f * 45));
        pose.translate(f * -1F, 3.6F, 3.5F);
        pose.mulPose(Axis.ZP.rotationDegrees(f * 120));
        pose.mulPose(Axis.XP.rotationDegrees(200));
        pose.mulPose(Axis.YP.rotationDegrees(f * -135));
        pose.translate(f * 5.6F, 0, 0);
        if (f > 0) renderer.renderRightHand(pose, buffers, light, player); else renderer.renderLeftHand(pose, buffers, light, player);
        pose.popPose();
    }
    /** The kicking leg, from the hip under the camera, pointing forward, with the skin's trouser layer. */
    private static void leg(PoseStack pose, PlayerRenderer renderer, AbstractClientPlayer player, MultiBufferSource buffers, int light,
                            float s, float[] o, float w) {
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelPart leg = s > 0 ? model.rightLeg : model.leftLeg, pants = s > 0 ? model.rightPants : model.leftPants;
        PartPose legPose = leg.storePose(), pantsPose = pants.storePose();
        leg.loadPose(PartPose.ZERO); pants.loadPose(PartPose.ZERO); pants.visible = true; leg.visible = true;
        pose.pushPose();
        pose.translate(s * .22F, -.75F + (1 - w) * -.8F, -.2F);
        offset(pose, o, s, w);
        pose.mulPose(Axis.XP.rotationDegrees(-90)); // the leg's length (model +Y) points forward
        pose.mulPose(Axis.YP.rotationDegrees(180)); // shin and instep facing up, towards the camera
        var skin = player.getSkinTextureLocation();
        leg.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        pants.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        leg.loadPose(legPose); pants.loadPose(pantsPose);
    }
    private static void offset(PoseStack pose, float[] o, float s, float w) {
        pose.translate(s * o[0] * w, o[1] * w, o[2] * w);
        pose.mulPose(Axis.YP.rotationDegrees(s * o[4] * w));
        pose.mulPose(Axis.XP.rotationDegrees(o[3] * w));
        pose.mulPose(Axis.ZP.rotationDegrees(s * o[5] * w));
    }
}

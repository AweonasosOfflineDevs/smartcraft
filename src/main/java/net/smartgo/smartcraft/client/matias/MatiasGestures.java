package net.smartgo.smartcraft.client.matias;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.matias.MatiasGesture;
import net.smartgo.smartcraft.client.ability.MatiasUltCinematic;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Matiasmanco's body as he uses an ability: the arm without the book throws, slams the ground, rises or goes to his
 * chest, his feet and head go along. Everyone near sees it; in first person the book jolts instead.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasGestures {
    private MatiasGestures() {}
    private record Playing(MatiasGesture gesture, long start) {}
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_MATIAS_GESTURE", false, MatiasGestures::limbs);

    /** Where a right arm points (and its elbow): x = towards his left, y = down, z = behind him. */
    private record Arm(Quaternionf turn, float bend) {
        static Arm of(Vector3f upper, float bend) {
            upper.normalize();
            // The inside of the elbow looks forward, or up when the arm already points forward.
            var inside = Math.abs(upper.z) > .8F ? new Vector3f(0, -1, 0) : new Vector3f(0, 0, -1);
            inside.sub(new Vector3f(upper).mul(inside.dot(upper))).normalize();
            var x = new Vector3f(upper).cross(new Vector3f(inside).negate());
            return new Arm(new Matrix3f(x, upper, new Vector3f(x).cross(upper)).getNormalizedRotation(new Quaternionf()), bend);
        }
        Arm to(Arm o, float k) { return new Arm(new Quaternionf(turn).slerp(o.turn, k), Mth.lerp(k, bend, o.bend)); }
        Arm mirrored(boolean mirror) { return mirror ? new Arm(new Quaternionf(turn.x, -turn.y, -turn.z, turn.w), bend) : this; }
    }
    private static final Arm BACK = Arm.of(new Vector3f(-.35F, .6F, .7F), 1.9F), FORTH = Arm.of(new Vector3f(.1F, -.05F, -1), 0),
            UP = Arm.of(new Vector3f(-.8F, -1, -.3F), .15F), DOWN = Arm.of(new Vector3f(.1F, .75F, -.65F), .1F),
            CHEST = Arm.of(new Vector3f(-.25F, .85F, -.45F), 1.9F), BEHIND = Arm.of(new Vector3f(-.45F, .55F, .7F), .3F);

    public static void start(int entity, MatiasGesture gesture) {
        var level = Minecraft.getInstance().level;
        if (level != null && gesture != MatiasGesture.NONE) PLAYING.put(entity, new Playing(gesture, level.getGameTime()));
    }
    /** Ticks into the gesture, or -1. */
    private static float time(int entity, float partial) {
        var g = PLAYING.get(entity);
        var level = Minecraft.getInstance().level;
        if (g == null || level == null) return -1;
        float t = level.getGameTime() - g.start + partial;
        if (t >= MatiasGesture.TICKS || t < 0) { PLAYING.remove(entity); return -1; }
        return t;
    }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** 0 to 1 and back: how much the first-person book jolts. */
    static float kick(int entity, float partial) {
        float t = time(entity, partial);
        return t < 0 ? 0 : smooth(t / 3) * (1 - smooth((t - 4) / 9));
    }
    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { PLAYING.clear(); }

    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre event) {
        var p = event.getEntity();
        if (time(p.getId(), event.getPartialTick()) < 0 || p.isInvisible() || p.isSpectator() || MatiasUltCinematic.posing(p.getId())) return;
        var model = event.getRenderer().getModel();
        if (p.getMainArm() == HumanoidArm.RIGHT) model.leftArmPose = POSE; else model.rightArmPose = POSE;
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        float t = time(entity.getId(), Minecraft.getInstance().getFrameTime());
        if (t < 0 || arm == entity.getMainArm() || !(entity instanceof Player p)) return;
        if (model instanceof PlayerModel<?> skin) MatiasBookArm.cut(skin, p, arm);
        shape(model, arm, PLAYING.get(entity.getId()).gesture, t);
    }
    /** Poses the free arm, the legs and the head {@code t} ticks into a gesture. */
    static void shape(HumanoidModel<?> model, HumanoidArm arm, MatiasGesture gesture, float t) {
        float w = smooth(t / 3) * (1 - smooth((t - 12) / (MatiasGesture.TICKS - 12F)));
        float hit = smooth((t - 3) / 3);
        Arm pose = switch (gesture) {
            case SHOT -> BACK.to(FORTH, hit);
            case SLAM -> UP.to(DOWN, smooth((t - 5) / 2.5F));
            case RAISE -> UP;
            case CHEST -> CHEST;
            default -> BEHIND;
        };
        pose = pose.mirrored(arm == HumanoidArm.LEFT);
        MatiasBookArm.blend(model, arm, pose.turn, pose.bend, w);
        float stride = switch (gesture) { case SHOT -> .35F; case SLAM -> .3F; case LEAN -> .7F; default -> 0; };
        if (stride > 0) {
            var front = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
            var back = arm == HumanoidArm.RIGHT ? model.leftLeg : model.rightLeg;
            front.xRot = Mth.lerp(w, front.xRot, -stride); back.xRot = Mth.lerp(w, back.xRot, stride);
        }
        float nod = switch (gesture) { case RAISE -> -.45F; case SLAM -> Mth.lerp(smooth((t - 5) / 2.5F), -.35F, .3F); case CHEST -> .25F; default -> 0; };
        model.head.xRot += nod * w;
    }
}

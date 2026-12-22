package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.client.matias.MatiasBookArm;
import net.smartgo.smartcraft.client.matias.MatiasBookHeld;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Matiasmanco opens his ultimate: six and a half seconds in two film shots (letterbox and hidden HUD: {@link ModerationCinematic}).
 * <ol>
 * <li>From his main hand's side: the arm shoots out straight, the hand open, a torn white aura around him; after a
 *     moment the closed Offlinepedia appears in that hand as a dark silhouette, and lightning strikes behind him.</li>
 * <li>Cut to the front, low and tilted: arms spread wide, he looks away over his shoulder; then the arm swings in and
 *     the book lands across his chest, cover to the camera, the other hand raised beside his head, and lightning strikes again.</li>
 * </ol>
 * Then the arm settles into holding the open book ({@link MatiasBookArm}). Every client near sees the poses, the book
 * and the aura; only his own client films it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasUltCinematic {
    private MatiasUltCinematic() {}
    /** Length of the whole sequence (6.5 s): the server holds him still and unhurt for as long. */
    public static final int TICKS = net.smartgo.smartcraft.ability.matias.MatiasBalance.ULT_FILM_TICKS;
    /** Timeline, in ticks: arm out, the book appears, cut to the second shot, the arm swings in and lands, the pose lets go. */
    private static final float REACH = 6, APPEAR = 32, APPEARED = 36, CUT = 62, SWING = 71, LAND = 76, RELAX = 8;
    /**
     * Lightning, only seen and heard (each client makes its own: no fire, no damage): when, and where from him in blocks
     * (towards the main hand, forward), always behind him for the shot under way. Two together, then two more.
     */
    private record Strike(int at, float right, float ahead) {}
    private static final Strike[] STRIKES = {new Strike(42, -5, 2), new Strike(45, -6, -4.6F), new Strike(88, 2.6F, -5), new Strike(91, -3, -6)};
    private static int bolts;

    /** An arm pose: its orientation (what a model part takes) and its elbow. */
    private record Arm(Quaternionf turn, float bend) {
        /**
         * For a right arm, from where the upper arm and the forearm point, in the model's space: x = his left, y = down,
         * z = behind him. {@code front}: where the inside of the elbow looks when the arm is straight.
         */
        static Arm of(Vector3f upper, Vector3f fore, Vector3f front) {
            upper.normalize(); fore.normalize();
            float bend = (float) Math.acos(Mth.clamp(upper.dot(fore), -1, 1));
            var inside = new Vector3f(bend > .05F ? fore : front);
            inside.sub(new Vector3f(upper).mul(inside.dot(upper))).normalize();
            return new Arm(rotation(new Vector3f(upper).cross(new Vector3f(inside).negate()), upper), bend);
        }
        Arm to(Arm o, float k) { return new Arm(new Quaternionf(turn).slerp(o.turn, k), Mth.lerp(k, bend, o.bend)); }
        /** The same pose for the other arm. */
        Arm mirrored(boolean mirror) { return mirror ? new Arm(new Quaternionf(turn.x, -turn.y, -turn.z, turn.w), bend) : this; }
    }
    private static Vector3f v(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }
    /** The rotation that takes x and y to these (perpendicular, unit) directions. */
    private static Quaternionf rotation(Vector3f x, Vector3f y) { return new Matrix3f(x, y, new Vector3f(x).cross(y)).getNormalizedRotation(new Quaternionf()); }

    // Main arm (as if it were the right one): straight out; spread to the side; across the chest, hand on top of the book.
    private static final Arm OUT = Arm.of(v(-.12, -.04, -1), v(-.12, -.04, -1), v(0, -1, 0));
    private static final Arm WIDE = Arm.of(v(-1, .22, -.1), v(-1, .02, -.35), v(0, 0, -1));
    private static final Arm CHEST = Arm.of(v(-.45, .6, -.65), v(.75, -.6, -.5), v(0, 0, -1));
    // Other arm (as if it were the left one): down; spread; elbow out and the hand raised beside his head.
    private static final Arm DOWN = Arm.of(v(.2, 1, .15), v(.15, 1, -.05), v(0, 0, -1));
    private static final Arm OPEN = Arm.of(v(1, .15, -.1), v(.9, -.4, -.3), v(0, 0, -1));
    private static final Arm RAISED = Arm.of(v(.95, .25, -.2), v(.35, -.8, -.5), v(0, 0, -1));

    private static final class Pose {
        final long start;
        final float yaw;
        /** Where he was aiming: his view stays there. */
        float aimYaw, aimPitch;
        /** How many of the STRIKES already fell. */
        int struck;
        Pose(long start, float yaw) { this.start = start; this.yaw = yaw; }
    }
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_MATIAS_ULT", false, MatiasUltCinematic::limbs);
    /** Entity id -> client game time the sequence started and where he faced (he keeps facing there). */
    private static final Map<Integer, Pose> POSES = new HashMap<>();

    /** Server: this player just opened his ultimate. */
    public static void start(int entity) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var e = mc.level.getEntity(entity);
        if (e == null) return;
        var pose = new Pose(AbilityClient.now(), e.getYHeadRot());
        pose.aimYaw = e.getYRot(); pose.aimPitch = e.getXRot();
        POSES.put(entity, pose);
        // The open book comes up as the pose lets go.
        MatiasBookHeld.delay(entity, TICKS - (int) RELAX);
        if (mc.player == e) ModerationCinematic.film(MatiasUltCinematic.class, 0, TICKS, new ModerationCinematic.Framing(0, 0, 0, SIDE.fov));
    }
    /** Ticks into the sequence, or -1 if this player is not in it. */
    private static float time(int entity, float partial) {
        Pose pose = POSES.get(entity);
        if (pose == null) return -1;
        float t = AbilityClient.now() - pose.start + partial;
        if (t >= TICKS || t < -20) { POSES.remove(entity); return -1; }
        return Math.max(0, t);
    }
    /** By the clock, not by whether it was drawn: in first person nobody draws him, and the book in his hands waits for this. */
    public static boolean posing(int entity) { return time(entity, 0) >= 0; }
    /** 0 -> 1 -> 0: how far into the pose. */
    private static float weight(float t) { return smooth(t / REACH) * (1 - smooth((t - (TICKS - RELAX)) / RELAX)); }
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** From the first shot's pose to the spread arms, around the cut; and the swing onto the chest (fast, then it stops dead). */
    private static float spread(float t) { return smooth((t - CUT + 1) / 4); }
    private static float swing(float t) { float k = 1 - Mth.clamp((t - SWING) / (LAND - SWING), 0, 1); return 1 - k * k * k; }
    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) { POSES.clear(); }

    // ---------------------------------------------------------------- he does not move (the server enforces it: MatiasOpening)
    @SubscribeEvent
    public static void keys(MovementInputUpdateEvent event) {
        if (!posing(event.getEntity().getId())) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }
    /** Before his position is sent: no speed left (nor falling), and the mouse does not turn him. */
    @SubscribeEvent
    public static void still(TickEvent.PlayerTickEvent event) {
        var p = Minecraft.getInstance().player;
        if (event.phase != TickEvent.Phase.END || p == null || event.player != p || !posing(p.getId())) return;
        Pose pose = POSES.get(p.getId());
        p.setDeltaMovement(Vec3.ZERO);
        p.setSprinting(false);
        p.setYRot(pose.aimYaw); p.setXRot(pose.aimPitch);
        p.yRotO = pose.aimYaw; p.xRotO = pose.aimPitch;
    }

    // ---------------------------------------------------------------- the lightning
    @SubscribeEvent
    public static void strike(TickEvent.ClientTickEvent event) {
        var level = Minecraft.getInstance().level;
        if (event.phase != TickEvent.Phase.END || level == null || POSES.isEmpty()) return;
        for (int id : List.copyOf(POSES.keySet())) {
            float t = time(id, 0);
            if (t < 0 || !(level.getEntity(id) instanceof Player p)) continue;
            Pose pose = POSES.get(id);
            while (pose.struck < STRIKES.length && t >= STRIKES[pose.struck].at) {
                Strike s = STRIKES[pose.struck++];
                float side = p.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
                Vec3 at = p.position().add(Vec3.directionFromRotation(0, pose.yaw + 90 * side).scale(s.right)).add(Vec3.directionFromRotation(0, pose.yaw).scale(s.ahead));
                var bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt == null) continue;
                bolt.setVisualOnly(true);
                bolt.moveTo(at);
                // An id of its own, away from the server's.
                bolt.setId(-71_000_000 - bolts++ % 1000);
                level.putNonPlayerEntity(bolt.getId(), bolt);
                // The boom under the thunder, once per pair.
                if (pose.struck % 2 == 1) level.playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.6F, .55F, false);
            }
        }
    }
    /** 1 as each bolt falls, down to 0 in a few ticks. */
    private static float jolt(float t) {
        float most = 0;
        for (Strike s : STRIKES) if (t >= s.at && t < s.at + 8) most = Math.max(most, 1 - (t - s.at) / 8);
        return most;
    }

    // ---------------------------------------------------------------- the body
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        if (time(player.getId(), event.getPartialTick()) < 0) return;
        player.yBodyRot = player.yBodyRotO = POSES.get(player.getId()).yaw;
        var model = event.getRenderer().getModel();
        model.rightArmPose = POSE; model.leftArmPose = POSE; model.crouching = false;
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        float t = time(entity.getId(), Minecraft.getInstance().getFrameTime());
        if (t < 0 || !(entity instanceof Player p)) return;
        // This arm goes straight from the pose to holding the open book.
        if (arm == entity.getMainArm()) MatiasBookArm.hold(model, entity);
        if (!entity.isInvisible() && model instanceof PlayerModel<?> skin) MatiasBookArm.cut(skin, p, arm);
        shape(model, entity.getMainArm(), arm, t);
    }
    /** Poses one arm, the leg on its side and the head. */
    static void shape(HumanoidModel<?> model, HumanoidArm main, HumanoidArm arm, float t) {
        float w = weight(t), spread = spread(t), swing = swing(t), side = main == HumanoidArm.RIGHT ? 1 : -1, out = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean book = arm == main;
        Arm pose = (book ? OUT.to(WIDE, spread).to(CHEST, swing) : DOWN.to(OPEN, spread).to(RAISED, swing)).mirrored(side < 0);
        MatiasBookArm.blend(model, arm, pose.turn, pose.bend, w);
        // The shoulder goes with the arm: thrown forward, then in across the chest.
        if (book) {
            var limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            limb.x += 1.5F * swing * w * side;
            limb.z -= w * Mth.lerp(swing, 3 * (1 - spread), 1.5F);
        }
        // Feet apart, the book's side forward.
        var leg = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
        leg.xRot = Mth.lerp(w, leg.xRot, book ? -.4F : .35F); leg.yRot = Mth.lerp(w, leg.yRot, .06F * out); leg.zRot = Mth.lerp(w, leg.zRot, .1F * out);
        // First he looks along the arm, a little towards the camera; then away, over the book's shoulder, chin up.
        if (!book) return;
        model.head.xRot = Mth.lerp(w, model.head.xRot, Mth.lerp(spread, 0, -.25F));
        model.head.yRot = Mth.lerp(w, model.head.yRot, Mth.lerp(spread, .7F, .72F) * side);
    }

    // ---------------------------------------------------------------- the closed book
    /** Drawn with the player's layers ({@code pose} in the model's space): gripped in the hand, then across the chest. */
    public static void book(HumanoidModel<?> model, Player p, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = time(p.getId(), partial);
        if (t < APPEAR) return;
        pose.pushPose();
        pose.mulPoseMatrix(place(model, p.getMainArm(), t));
        MatiasBookHeld.book(pose, buffers, light, 0, 0, shade(t));
        pose.popPose();
    }
    /** A dark silhouette until the cut. */
    private static float shade(float t) { return t < CUT ? .16F : 1; }
    static Matrix4f place(HumanoidModel<?> model, HumanoidArm main, float t) {
        float side = main == HumanoidArm.RIGHT ? 1 : -1, held = 1 - smooth((t - (TICKS - RELAX)) / RELAX), swing = swing(t) * held;
        // In the hand: on the palm's side, standing, leaning forward. (A closed book: spine along y, pages towards x.)
        var hand = new PoseStack();
        MatiasBookArm.toForearm(model, main, hand);
        float lean = .28F, c = Mth.cos(lean), s = Mth.sin(lean);
        hand.translate(1.9F * side / 16, 11.5F / 16, -1.5F / 16);
        hand.mulPose(rotation(v(0, c, s), v(0, s, -c)));
        Matrix4f grip = hand.last().pose();
        // On the chest: cover to the front, the spine on the far side, tilted.
        float roll = .42F, cr = Mth.cos(roll), sr = Mth.sin(roll);
        var at = grip.getTranslation(new Vector3f()).lerp(v(1.4 * side / 16, 6.6 / 16, -7.6 / 16), swing);
        var turned = grip.getNormalizedRotation(new Quaternionf()).slerp(rotation(v(-cr * side, sr, 0), v(sr * side, cr, 0)), swing);
        float size = 1.05F * smooth((t - APPEAR) / (APPEARED - APPEAR)) * held;
        return new Matrix4f().translation(at).rotate(turned).scale(Math.max(size, .001F)).translate(-3F / 16, 0, 0);
    }

    // ---------------------------------------------------------------- the camera
    /**
     * A shot: the point it looks at (blocks: towards the main hand, up from the feet, forward), where from (degrees from
     * straight in front towards the main hand; degrees below level; blocks away), roll and field of view.
     */
    private record Shot(float right, float up, float ahead, float angle, float below, float distance, float roll, float fov) {}
    private static final Shot SIDE = new Shot(.2F, 1.4F, .5F, 78, 5, 2.4F, -3, 40);
    private static final Shot FRONT = new Shot(0, 1.36F, .2F, -6, 18, 2.1F, 7, 47);
    /** Shot at {@code t}: {right, up, ahead, angle, below, distance, roll, fov}, with a slow push in. */
    static float[] shot(float t) {
        Shot s = t < CUT ? SIDE : FRONT;
        float k = t < CUT ? t / CUT : (t - CUT) / (TICKS - CUT);
        // The book landing and the lightning shake the frame.
        float hit = Math.max(1.6F * jolt(t), t >= LAND - 1 && t < LAND + 6 ? 1 - (t - LAND + 1) / 7 : 0);
        return new float[] {s.right, s.up, s.ahead, s.angle - 5 * k + Mth.sin(t * 7.1F + 1) * hit * .7F, s.below + Mth.sin(t * 8.3F) * hit * .7F, s.distance - .22F * k, s.roll + Mth.sin(t * 9.3F) * hit * 1.6F, s.fov};
    }
    private static final java.lang.reflect.Method SET_POSITION = net.minecraftforge.fml.util.ObfuscationReflectionHelper
            .findMethod(net.minecraft.client.Camera.class, "m_90581_", Vec3.class);
    private static float filming(double partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !ModerationCinematic.filming(MatiasUltCinematic.class)) return -1;
        return time(mc.player.getId(), (float) partial);
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float t = filming(event.getPartialTick());
        if (t < 0) return;
        var mc = Minecraft.getInstance();
        float[] s = shot(t);
        float side = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1, facing = POSES.get(mc.player.getId()).yaw;
        Vec3 ahead = Vec3.directionFromRotation(0, facing), right = Vec3.directionFromRotation(0, facing + 90 * side);
        Vec3 look = mc.player.getPosition((float) event.getPartialTick()).add(0, s[1], 0).add(right.scale(s[0])).add(ahead.scale(s[2]));
        Vec3 away = Vec3.directionFromRotation(s[4], facing + side * s[3]);
        Vec3 want = look.add(away.scale(s[5]));
        var clip = mc.level.clip(new ClipContext(look, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (clip.getType() != HitResult.Type.MISS) want = clip.getLocation().subtract(away.scale(.15));
        try { SET_POSITION.invoke(event.getCamera(), want); } catch (ReflectiveOperationException e) { return; }
        event.setYaw(facing + side * s[3] + 180);
        event.setPitch(-s[4]);
        event.setRoll(s[6] * side);
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void fov(ViewportEvent.ComputeFov event) {
        float t = filming(event.getPartialTick());
        if (t >= 0 && event.usedConfiguredFov()) event.setFOV(shot(t)[7]);
    }

    // ---------------------------------------------------------------- the aura
    /** Size of its "pixels" and how far behind him its plane stands, in blocks. */
    private static final float CELL = .05F, BEHIND = .45F;
    /** After the player: a flat, torn, whitish aura behind him, in the shape of his body, arms and book, facing the camera. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void aura(RenderPlayerEvent.Post event) {
        var p = event.getEntity();
        float t = time(p.getId(), event.getPartialTick());
        var mc = Minecraft.getInstance();
        if (t < 0 || p.isInvisible() || p == mc.player && mc.screen != null) return;   // (his portrait in the inventory)
        // From its angles: the camera's own quaternion does not follow the ones set by the shot.
        var eye = mc.gameRenderer.getMainCamera();
        var turn = new Quaternionf().rotationYXZ(-eye.getYRot() * Mth.DEG_TO_RAD, eye.getXRot() * Mth.DEG_TO_RAD, 0);
        var back = new Quaternionf(turn).conjugate();
        Vec3 at = p.getPosition(event.getPartialTick()).subtract(eye.getPosition());
        // His outline, from the model's space to the camera's (x, y across the view, z away from it).
        var toView = new Matrix4f().rotate(back).translate((float) at.x, (float) at.y, (float) at.z)
                .rotateY((180 - POSES.get(p.getId()).yaw) * Mth.DEG_TO_RAD).scale(-.9375F, -.9375F, .9375F).translate(0, -1.501F, 0);
        var model = event.getRenderer().getModel();
        float[][] bones = outline(model, p.getMainArm(), t);
        float depth = back.transform(new Vector3f((float) at.x, (float) at.y + 1, (float) at.z)).z + BEHIND;
        if (depth < .5F) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-at.x, -at.y, -at.z);
        pose.mulPose(turn);
        paint(bones, toView, depth, t, pose.last().pose(), event.getMultiBufferSource().getBuffer(ModerationRenderType.SPECTRAL));
        pose.popPose();
    }
    /** The body as thick segments in the model's space: {x0, y0, z0, x1, y1, z1, radius}, in blocks. */
    static float[][] outline(HumanoidModel<?> model, HumanoidArm main, float t) {
        var bones = new java.util.ArrayList<float[]>();
        bones.add(new float[] {0, -5 / 16F, 0, 0, -3 / 16F, 0, .27F});
        bones.add(new float[] {-.12F, 3 / 16F, 0, -.12F, 12 / 16F, 0, .2F});
        bones.add(new float[] {.12F, 3 / 16F, 0, .12F, 12 / 16F, 0, .2F});
        bones.add(new float[] {-.14F, 12 / 16F, 0, -.2F, 22 / 16F, 0, .16F});
        bones.add(new float[] {.14F, 12 / 16F, 0, .2F, 22 / 16F, 0, .16F});
        for (HumanoidArm arm : HumanoidArm.values()) {
            var upper = new PoseStack(); (arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm).translateAndRotate(upper);
            var fore = new PoseStack(); MatiasBookArm.toForearm(model, arm, fore);
            float x = (arm == HumanoidArm.RIGHT ? -1 : 1) / 16F;
            var a = upper.last().pose().transformPosition(new Vector3f(x, 0, 0));
            var b = upper.last().pose().transformPosition(new Vector3f(x, 5 / 16F, 0));
            var c = fore.last().pose().transformPosition(new Vector3f(x, 9 / 16F, 0));
            bones.add(new float[] {a.x, a.y, a.z, b.x, b.y, b.z, .14F});
            bones.add(new float[] {b.x, b.y, b.z, c.x, c.y, c.z, .14F});
        }
        if (t >= APPEAR) {
            var m = place(model, main, t);
            var a = m.transformPosition(new Vector3f(3 / 16F, -3 / 16F, 0));
            var b = m.transformPosition(new Vector3f(3 / 16F, 3 / 16F, 0));
            bones.add(new float[] {a.x, a.y, a.z, b.x, b.y, b.z, .22F * smooth((t - APPEAR) / 4)});
        }
        return bones.toArray(new float[0][]);
    }
    static void paint(float[][] bones, Matrix4f toView, float depth, float t, Matrix4f m, com.mojang.blaze3d.vertex.VertexConsumer out) {
        // Everything projected from the eye onto one plane behind him, so nothing overlaps.
        int n = bones.length;
        float[] ax = new float[n], ay = new float[n], bx = new float[n], by = new float[n], r = new float[n];
        float x0 = 1e9F, x1 = -1e9F, y0 = 1e9F, y1 = -1e9F;
        // In the second shot it tears apart into big loose pieces.
        float torn = spread(t), reach = Mth.lerp(torn, .26F, .55F);
        for (int i = 0; i < n; i++) {
            float[] b = bones[i];
            var p = toView.transformPosition(new Vector3f(b[0], b[1], b[2]));
            var q = toView.transformPosition(new Vector3f(b[3], b[4], b[5]));
            float kp = depth / Math.max(.3F, p.z), kq = depth / Math.max(.3F, q.z);
            ax[i] = p.x * kp; ay[i] = p.y * kp; bx[i] = q.x * kq; by[i] = q.y * kq; r[i] = b[6] * .9375F * (kp + kq) / 2;
            float far = r[i] + reach * 1.5F;
            x0 = Math.min(x0, Math.min(ax[i], bx[i]) - far); x1 = Math.max(x1, Math.max(ax[i], bx[i]) + far);
            y0 = Math.min(y0, Math.min(ay[i], by[i]) - far); y1 = Math.max(y1, Math.max(ay[i], by[i]) + far);
        }
        float fade = weight(t) * .5F, crawl = t * .06F;
        int w = Math.min(160, Mth.ceil((x1 - x0) / CELL)), h = Math.min(160, Mth.ceil((y1 - y0) / CELL));
        for (int j = 0; j < h; j++) {
            int run = 0, kind = 0;
            for (int i = 0; i <= w; i++) {
                int now = 0;
                if (i < w) {
                    float x = x0 + (i + .5F) * CELL, y = y0 + (j + .5F) * CELL, d = 1e9F;
                    for (int b = 0; b < n; b++) d = Math.min(d, distance(x, y, ax[b], ay[b], bx[b], by[b]) - r[b]);
                    float edge = reach * (.75F + Mth.lerp(torn, .5F, 1.3F) * (noise(x * Mth.lerp(torn, 7, 3.2F), y * Mth.lerp(torn, 7, 3.2F) - crawl * 4, crawl) - .5F));
                    now = d > edge ? 0 : d > edge - CELL * 1.4F ? 2 : 1;
                }
                if (now == kind) continue;
                if (kind != 0) cell(out, m, x0 + run * CELL, x0 + i * CELL, y0 + j * CELL, y0 + (j + 1) * CELL, depth, kind == 2 ? fade * 1.45F : fade);
                run = i; kind = now;
            }
        }
    }
    private static void cell(com.mojang.blaze3d.vertex.VertexConsumer out, Matrix4f m, float x0, float x1, float y0, float y1, float z, float a) {
        out.vertex(m, x0, y0, z).color(1, .96F, .9F, a).endVertex(); out.vertex(m, x1, y0, z).color(1, .96F, .9F, a).endVertex();
        out.vertex(m, x1, y1, z).color(1, .96F, .9F, a).endVertex(); out.vertex(m, x0, y1, z).color(1, .96F, .9F, a).endVertex();
    }
    private static float distance(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay, l = dx * dx + dy * dy, k = l < 1e-6F ? 0 : Mth.clamp(((x - ax) * dx + (y - ay) * dy) / l, 0, 1);
        return Mth.sqrt(Mth.square(x - ax - dx * k) + Mth.square(y - ay - dy * k));
    }
    /** Smooth value noise, 0..1. */
    private static float noise(float x, float y, float z) {
        int i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        float fx = smooth(x - i), fy = smooth(y - j), fz = smooth(z - k);
        return (float) Mth.lerp3(fx, fy, fz, hash(i, j, k), hash(i + 1, j, k), hash(i, j + 1, k), hash(i + 1, j + 1, k),
                hash(i, j, k + 1), hash(i + 1, j, k + 1), hash(i, j + 1, k + 1), hash(i + 1, j + 1, k + 1));
    }
    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535F;
    }
}

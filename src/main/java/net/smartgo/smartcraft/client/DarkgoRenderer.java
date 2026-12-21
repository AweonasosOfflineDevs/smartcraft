package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoAnim;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Darkgo. Geometry generated from textures/models/darkgo/Darkgo.bbmodel (tools/convert-darkgo.cjs) on the vanilla
 * humanoid bones, so walking and swinging are vanilla's. Extra poses by state: arms raised and legs hanging while he
 * rises and channels, slumped while vulnerable. The white channel shield is a sphere of glowing cells that flicker
 * and fall out as it loses resistance.
 */
public final class DarkgoRenderer extends HumanoidMobRenderer<Darkgo, DarkgoRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "darkgo"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/darkgo.png");

    public DarkgoRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), .5F); }
    @Override public ResourceLocation getTextureLocation(Darkgo entity) { return TEXTURE; }

    @Override protected void setupRotations(Darkgo entity, PoseStack pose, float age, float yaw, float partial) {
        super.setupRotations(entity, pose, age, yaw, partial);
        // In this frame forward is -Z: a negative X rotation leans forward. Pivot at the hips.
        float[] b = body(entity, age, partial);   // lean, twist, roll (deg), lift, step (blocks)
        if (b == null) return;
        pose.translate(0, b[3], -b[4]);
        pose.translate(0, .95F, 0);
        pose.mulPose(Axis.YP.rotationDegrees(b[1]));
        pose.mulPose(Axis.XP.rotationDegrees(-b[0]));
        pose.mulPose(Axis.ZP.rotationDegrees(b[2]));
        pose.translate(0, -.95F, 0);
    }
    static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    /** Superhero landing weight: full at once, held, then up over the last 6 ticks. */
    static float landing(float t) { return 1 - smooth((t - DarkgoBalance.LANDING_TICKS + 6) / 6); }
    /** Rage: he swells (like Kannodi's EUFORIA), with a throb; from the feet, so he stays on the ground. */
    @Override protected void scale(Darkgo entity, PoseStack pose, float partial) {
        if (entity.state() != Darkgo.State.RAGE) return;
        float t = entity.stateTime(partial), k = smooth(t / DarkgoBalance.RAGE_TICKS);
        float s = 1 + .2F * k + .04F * k * Mth.sin(t * 1.4F);
        pose.scale(s, s, s);
    }
    /**
     * The whole body for this frame: {lean forward, twist, roll, lift, step forward}; null when standing normally. The
     * duel's windup, typing and exchange (and the normal fight) are the model's own animations instead.
     */
    private static float[] body(Darkgo e, float age, float partial) {
        float t = e.stateTime(partial);
        switch (e.state()) {
            case VULNERABLE -> { float k = smooth(t / 6); return new float[]{22 * k, 0, 0, -.25F * k, 0}; }
            case DASH, COMBO_DASH -> { return new float[]{30, 0, 0, .1F, 0}; }
            case LANDING -> {
                // Superhero landing: low, leaning over the fist on the ground (pressed lower at the impact), then up.
                float k = landing(t), hit = 1 - smooth(t / 3);
                return new float[]{25 * k, 0, 0, (-.6F - .15F * hit) * k, 0};
            }
            case TRANSITION -> {
                // Kneeling with a hand on the ground, trembling; phase2_roar takes over from there.
                float k = kneel(t), shake = Mth.sin(age * 4) * 1.5F * k;
                return k <= 0 ? null : new float[]{25 * k, shake, shake * .5F, -.6F * k, 0};
            }
            case RAGE -> {
                // Roaring: chest out, leaning back, shaking harder and harder.
                float k = smooth(t / 6), shake = Mth.sin(age * 5) * 2.5F * Mth.clamp(t / DarkgoBalance.RAGE_TICKS, 0, 1);
                return new float[]{-14 * k + shake * .5F, shake, shake * .6F, 0, 0};
            }
            case PILLAR -> { return null; }
            case FLY_UP -> { float k = smooth(t / 4); return new float[]{-10 * k, 0, 0, 0, 0}; }
            // Gliding: lying forward on the elytra, swaying a little.
            case FLY -> { float k = smooth(t / 6); return new float[]{Mth.lerp(k, -10, 70), 0, 8 * Mth.sin(age * .15F) * k, 0, 0}; }
            case FLY_LAND -> { return new float[]{Mth.lerp(smooth(t / DarkgoBalance.FLY_DIVE_TICKS), 70, 20), 0, 0, 0, 0}; }
            case SLASH_DRAW -> { float k = smooth(t / 7); return new float[]{5 * k, 30 * k - 20 * smooth((t - 7) / 7), 0, -.05F * k, 0}; }
            case SLASH_AIM -> {
                // Iaido stance: low, leaning in, torso wound up, trembling more and more.
                float k = smooth(t / 6), shake = Mth.sin(age * 4) * 2.5F * Mth.clamp(t / DarkgoBalance.SLASH_AIM_TICKS, 0, 1);
                return new float[]{22 * k, 40 * k + shake, shake * .5F, -.32F * k, -.05F * k};
            }
            case SLASH_DASH -> { return new float[]{38, 40, 6, -.12F, 0}; }
            case SLASH_RECOVER -> {
                // The big cut: the whole body sweeps from one side to the other, then holds and straightens up.
                float sweep = smooth(t / 3), k = 1 - smooth((t - 8) / 10);
                return new float[]{(38 - 18 * sweep) * k, Mth.lerp(sweep, 40, -75) * k, Mth.lerp(sweep, 6, -10) * k, -.22F * k, .15F * sweep * k};
            }
            case LEAP_CROUCH -> { float k = smooth(t / 8), shake = Mth.sin(age * 3.3F) * k; return new float[]{28 * k, shake * 2, shake * 2, -.55F * k, 0}; }
            case LEAP_AIR -> {
                // A front flip at the top of the jump.
                float a = Mth.clamp(t / DarkgoBalance.LEAP_AIR_TICKS, 0, 1);
                return new float[]{360 * smooth((a - .15F) / .6F), 0, 0, 0, 0};
            }
            case LEAP_LAND -> {
                if (e.anim() == DarkgoAnim.SWORD_SLAM) return null; // phase 2: sword_slam kneels by itself
                // Kneeling over the sword driven into the ground; straightens up as he pulls it out.
                float k = 1 - smooth((t - (DarkgoBalance.LEAP_LAND_TICKS - DarkgoBalance.LEAP_PULL_BEFORE_END - 2)) / 6);
                return new float[]{32 * k, 0, 0, -.55F * k, 0};
            }
            case STORM_CAST -> { float sway = Mth.sin(age * .2F); return new float[]{-8, 6 * sway, 4 * sway, 0, 0}; }
            case DODGE -> {
                float side = e.moveValue() == 1 ? 1 : -1, k = t < 3 ? smooth(t / 3) : 1 - smooth((t - 3) / 5);
                return new float[]{-8 * k, 15 * side * k, 28 * side * k, -.2F * k, 0};
            }
            case SHIELD -> {
                float k = Math.min(smooth(t / 2.5F), 1 - smooth((t - DarkgoBalance.SHIELD_TICKS + 3) / 3));
                return new float[]{10 * k, -25 * k, 0, -.15F * k, 0};
            }
            case GRAPPLE_CATCH, GRAPPLE_LOCK -> {
                // Leaning into the player, sliding back and forth with the struggle, trembling with the effort.
                float k = grappleLocked(e, partial), g = e.smoothGrip(partial) * k;
                return new float[]{grappleLean(e, partial) + .6F * k * Mth.sin(age * 2.9F), 0, .8F * k * Mth.sin(age * 2.3F), 0, -.18F * g};
            }
            case GRAPPLE_OPEN -> {
                // Thrown off balance: rocking back, arms out.
                float k = Math.min(smooth(t / 4), 1 - smooth((t - DarkgoBalance.GRAPPLE_OPEN_TICKS + 4) / 4));
                return new float[]{(-16 + 6 * Mth.sin(age * .6F)) * k, 0, 5 * Mth.sin(age * .45F) * k, 0, 0};
            }
            case GRAPPLE_FLUNG -> {
                // Flying back, then flat on his back.
                if (t < DarkgoBalance.GRAPPLE_FLING_TICKS) return new float[]{-50 * smooth(t / 4), 0, 0, 0, 0};
                float k = smooth((t - DarkgoBalance.GRAPPLE_FLING_TICKS) / 4);
                return new float[]{Mth.lerp(k, -50, -86), 0, 0, -.8F * k, 0};
            }
            // ---- phase 3
            case CHECKPOINT -> { float k = smooth(t / 5); return new float[]{-6 * k, 0, 0, 0, 0}; }
            case HUNG -> {
                // Frozen mid-move, tilted, stuttering: a window that stopped responding.
                float k = smooth(t / 3), stutter = ((int)(t / 4) % 5 == 0) ? 1.5F : 0;
                return new float[]{7 * k, -12 * k, 9 * k + stutter, 0, 0};
            }
            case LAG_CAST -> { float j = ((int)age % 3 == 0) ? Mth.sin(age * 13) * 6 : 0; return new float[]{-4, j, j * .5F, 0, 0}; }
            case BSOD -> { float k = smooth(t / 10); return new float[]{-10 * k, 0, 2 * Mth.sin(age * .2F) * k, 0, 0}; }
            case KICK_HOLD -> { float k = smooth(t / 4); return new float[]{-8 * k, 0, 0, 0, 0}; }
            case FORCE_PULL -> {
                // Leaning back harder as he hauls them in along the ground.
                float k = smooth(t / 6), haul = DarkgoBalance.forceStage(t) == 1 ? DarkgoBalance.forceStageProgress(t) : DarkgoBalance.forceStage(t) == 2 ? 1 : 0;
                return new float[]{(-6 - 8 * haul) * k, 0, 0, 0, 0};
            }
            case FORCE_CHOKE -> {
                // The fist slams shut: a jolt forward, then leaning back, straining.
                float snap = t < 6 ? Mth.sin(t / 6 * Mth.PI) : 0;
                return new float[]{-10 + 9 * snap, 0, Mth.sin(age * 4) * .8F, 0, 0};
            }
            case FORCE_BROKEN -> {
                float k = Math.min(smooth(t / 3), 1 - smooth((t - DarkgoBalance.FORCE_BROKEN_TICKS + 6) / 6));
                return new float[]{(-14 + 4 * Mth.sin(age * .6F)) * k, 0, 5 * Mth.sin(age * .45F) * k, 0, 0};
            }
            case KICK_STAGGER -> {
                float k = Math.min(smooth(t / 3), 1 - smooth((t - DarkgoBalance.KICK_STAGGER + 6) / 6));
                return new float[]{(-18 + 5 * Mth.sin(age * .7F)) * k, 0, 6 * Mth.sin(age * .5F) * k, 0, 0};
            }
            case SHUTDOWN -> {
                float k = smooth(t / 10), shake = Mth.sin(age * 5) * (1 + 3 * t / DarkgoBalance.SHUTDOWN_TICKS) * k;
                return new float[]{-15 * k + shake * .4F, shake, shake * .6F, 0, 0};
            }
            default -> { return null; }
        }
    }

    @Override public void render(Darkgo entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        // El Cubo: he trembles while he holds it, harder the more it holds; out of control, violently.
        float tremble = switch (entity.state()) {
            case CUBE_CHARGE -> .015F + .05F * entity.stateTime(partial) / DarkgoBalance.CUBE_CHARGE_TICKS;
            case CUBE_LOST -> .05F + .1F * entity.stateTime(partial) / DarkgoBalance.CUBE_LOST_TICKS;
            case CUBE_THROW -> .05F * Math.max(0, 1 - entity.stateTime(partial) / DarkgoBalance.CUBE_RELEASE_AT);
            default -> 0;
        };
        float age = entity.tickCount + partial;
        // His death (phase 3's end): no falling over; he trembles harder and harder and flickers out of existence.
        int dying = entity.deathTime;
        if (dying > 0) {
            tremble = .04F + dying * .005F;
            if ((entity.tickCount * 31 + dying * 7) % 9 < 1 + dying / 15) return;
            entity.deathTime = 0;
        }
        if (entity.state() == Darkgo.State.SHUTDOWN) tremble = Math.max(tremble, .02F + .05F * entity.stateTime(partial) / DarkgoBalance.SHUTDOWN_TICKS);
        pose.pushPose();
        if (tremble > 0) pose.translate(Mth.sin(age * 5.3F) * tremble, 0, Mth.sin(age * 6.1F + 1) * tremble);
        super.render(entity, yaw, partial, pose, buffers, light);
        if (entity.state() == Darkgo.State.HUNG) hungWash(entity, partial, pose, buffers, light);
        pose.popPose();
        entity.deathTime = dying;
        net.smartgo.smartcraft.client.ability.DarkgoCubeRenderer.render(entity, partial, pose, buffers);
        if (!entity.trail.isEmpty()) afterimages(entity, partial, pose, buffers, light);
        if (entity.state() == Darkgo.State.LEAP_LAND && entity.stateTime(partial) < DarkgoBalance.LEAP_LAND_TICKS - DarkgoBalance.LEAP_PULL_BEFORE_END)
            stuckSword(entity, partial, pose, buffers, light);
        if (entity.shieldUp() && entity.shieldFraction() > 0) shield(entity, partial, pose, buffers);
        // Phase 2: black Super Saiyan aura with red SSJ2 sparks.
        net.smartgo.smartcraft.client.ability.DarkgoAuraRenderer.render(entity, partial, pose, buffers);
    }
    /** «Sin respuesta»: washed out in grey-white, like a window that stopped responding. */
    private void hungWash(Darkgo entity, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float bodyYaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        float k = Mth.clamp(entity.stateTime(partial) / 6, 0, 1);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));
        pose.scale(-1.02F, -1.02F, 1.02F);
        pose.translate(0, -1.501F, 0);
        getModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)), light, OverlayTexture.NO_OVERLAY, .92F, .92F, .95F, .6F * k);
        pose.popPose();
    }
    /** Forcejeo: 0 until both hands are caught, 1 locked. */
    static float grappleLocked(Darkgo e, float partial) {
        if (e.state() == Darkgo.State.GRAPPLE_LOCK) return 1;
        return e.state() == Darkgo.State.GRAPPLE_CATCH ? smooth((e.stateTime(partial) - DarkgoBalance.GRAPPLE_CATCH_SECOND) / 6) : 0;
    }
    /** His lean into the player (degrees): far forward while winning, pushed upright while losing. */
    static float grappleLean(Darkgo e, float partial) { return grappleLocked(e, partial) * (9 - 15 * e.smoothGrip(partial)); }
    /** Transition into phase 2: down on one knee, a hand on the ground, until the roar takes over. */
    static float kneel(float t) { return smooth(t / 4) * (1 - smooth((t - DarkgoBalance.TRANSITION_KNEEL_TICKS) / 6)); }

    // ------------------------------------------------------------------ the sword driven into the ground (Caída del Servidor)
    private static final net.minecraft.world.item.ItemStack SWORD = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD);
    private void stuckSword(Darkgo entity, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float bodyYaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        // A small shake right after it goes in.
        float shake = Mth.clamp(1 - entity.stateTime(partial) / 6, 0, 1) * Mth.sin(entity.stateTime(partial) * 5) * 4;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));      // forward is -Z
        pose.translate(0, .42F, -(float)DarkgoBalance.LEAP_SWORD_REACH);
        pose.mulPose(Axis.XP.rotationDegrees(shake));
        pose.mulPose(Axis.YP.rotationDegrees(90));                 // flat side towards his sides
        pose.mulPose(Axis.ZP.rotationDegrees(-135));               // the sprite's tip (up-right) points down
        pose.scale(1.15F, 1.15F, 1.15F);
        net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(SWORD, net.minecraft.world.item.ItemDisplayContext.FIXED,
                light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
        pose.popPose();
    }

    // ------------------------------------------------------------------ afterimages (dash and blinks)
    private void afterimages(Darkgo entity, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        double x = Mth.lerp(partial, entity.xo, entity.getX()), y = Mth.lerp(partial, entity.yo, entity.getY()), z = Mth.lerp(partial, entity.zo, entity.getZ());
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        int n = entity.trail.size(), i = 0;
        for (double[] ghost : entity.trail) {
            i++;
            double dx = ghost[0] - x, dy = ghost[1] - y, dz = ghost[2] - z;
            if (dx * dx + dy * dy + dz * dz < .09) continue; // on top of him: nothing to show
            float alpha = .5F * (1 - (i - 1) / (float)n);
            pose.pushPose();
            pose.translate(dx, dy, dz);
            pose.mulPose(Axis.YP.rotationDegrees(180 - (float)ghost[3]));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501F, 0);
            getModel().renderToBuffer(pose, out, light, OverlayTexture.NO_OVERLAY, .55F, .35F, .85F, alpha);
            pose.popPose();
        }
    }

    // ------------------------------------------------------------------ shield
    private static final int RINGS = 10, SEGMENTS = 20;
    private static void shield(Darkgo entity, float partial, PoseStack pose, MultiBufferSource buffers) {
        float time = entity.tickCount + partial, health = entity.shieldFraction();
        float grow = entity.state() == Darkgo.State.ASCEND ? Mth.clamp(entity.stateTime(partial) / 10F, 0, 1) : 1;
        float radius = (entity.getBbHeight() * .62F + .15F) * (.3F + .7F * grow);
        VertexConsumer out = buffers.getBuffer(ShieldType.GLOW);
        pose.pushPose();
        pose.translate(0, entity.getBbHeight() * .5F, 0);
        pose.mulPose(Axis.YP.rotationDegrees(time * 1.5F));
        Matrix4f m = pose.last().pose();
        for (int ring = 0; ring < RINGS; ring++) {
            float t0 = Mth.PI * ring / RINGS, t1 = Mth.PI * (ring + 1) / RINGS;
            for (int seg = 0; seg < SEGMENTS; seg++) {
                // Each cell has a fixed "strength": as the shield wears, the weakest cells flicker and then fall out.
                int hash = (ring * 73856093) ^ (seg * 19349663);
                float strength = ((hash >>> 8) & 1023) / 1023F;
                float gone = 1 - health;
                if (strength < gone - .1F) continue;
                boolean cracking = strength < gone + .15F;
                float flicker = cracking ? .35F + .65F * Mth.abs(Mth.sin(time * .9F + seg * 1.7F + ring)) : 1;
                float pulse = .75F + .25F * Mth.sin(time * .15F + ring * .6F + seg * .4F);
                float alpha = (.1F + .12F * pulse) * flicker * grow;
                float p0 = Mth.TWO_PI * seg / SEGMENTS, p1 = Mth.TWO_PI * (seg + 1) / SEGMENTS;
                // Cells are inset a little so the gaps read as a lattice.
                float in = .06F;
                vertex(out, m, radius, t0 + in * .5F, p0 + in, alpha);
                vertex(out, m, radius, t0 + in * .5F, p1 - in, alpha);
                vertex(out, m, radius, t1 - in * .5F, p1 - in, alpha);
                vertex(out, m, radius, t1 - in * .5F, p0 + in, alpha);
            }
        }
        // A bright band sweeping around the equator.
        float band = radius * 1.02F;
        for (int seg = 0; seg < SEGMENTS * 2; seg++) {
            float p0 = Mth.TWO_PI * seg / (SEGMENTS * 2), p1 = Mth.TWO_PI * (seg + 1) / (SEGMENTS * 2);
            float a = .35F * grow * (.5F + .5F * Mth.sin(time * .3F - seg * .5F)) * (.4F + .6F * health);
            out.vertex(m, Mth.cos(p0) * band, -.04F, Mth.sin(p0) * band).color(1, 1, 1, a).endVertex();
            out.vertex(m, Mth.cos(p1) * band, -.04F, Mth.sin(p1) * band).color(1, 1, 1, a).endVertex();
            out.vertex(m, Mth.cos(p1) * band, .04F, Mth.sin(p1) * band).color(1, 1, 1, a).endVertex();
            out.vertex(m, Mth.cos(p0) * band, .04F, Mth.sin(p0) * band).color(1, 1, 1, a).endVertex();
        }
        pose.popPose();
    }
    private static void vertex(VertexConsumer out, Matrix4f m, float r, float theta, float phi, float alpha) {
        float s = Mth.sin(theta);
        out.vertex(m, r * s * Mth.cos(phi), r * Mth.cos(theta), r * s * Mth.sin(phi)).color(.92F, .96F, 1F, alpha).endVertex();
    }
    /** Additive, see-through glow that still depth-tests against the world. */
    private static final class ShieldType extends RenderType {
        static final RenderType GLOW = create("smartcraft_darkgo_shield", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        private ShieldType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sorting, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sorting, setup, clear);
        }
    }

    // ------------------------------------------------------------------ model
    public static final class Model extends HumanoidModel<Darkgo> {
        @Override public void setupAnim(Darkgo entity, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbAmount, age, headYaw, headPitch);
            float partial = age - entity.tickCount, t = entity.stateTime(partial);
            switch (entity.state()) {
                case ASCEND, CHANNEL, RAIN -> {
                    float k = entity.state() == Darkgo.State.ASCEND ? Mth.clamp(t / 10F, 0, 1) : 1, sway = Mth.sin(age * .12F);
                    // Channelling: arms raised and open, palms up; legs hanging loose; looking up a little.
                    rightArm.xRot = Mth.lerp(k, rightArm.xRot, -2.75F + .08F * sway); rightArm.zRot = Mth.lerp(k, rightArm.zRot, .45F);
                    leftArm.xRot = Mth.lerp(k, leftArm.xRot, -2.75F - .08F * sway); leftArm.zRot = Mth.lerp(k, leftArm.zRot, -.45F);
                    rightArm.yRot = leftArm.yRot = 0;
                    rightLeg.xRot = Mth.lerp(k, rightLeg.xRot, .15F + .06F * sway); leftLeg.xRot = Mth.lerp(k, leftLeg.xRot, -.05F - .06F * sway);
                    rightLeg.zRot = Mth.lerp(k, rightLeg.zRot, .06F); leftLeg.zRot = Mth.lerp(k, leftLeg.zRot, -.06F);
                    head.xRot = Mth.lerp(k, head.xRot, -.25F);
                }
                case VULNERABLE -> {
                    float k = Mth.clamp(t / 6F, 0, 1), breath = Mth.sin(age * .25F) * .05F;
                    // Exhausted: head down, arms hanging, knees giving way.
                    head.xRot = Mth.lerp(k, head.xRot, .65F + breath);
                    rightArm.xRot = Mth.lerp(k, rightArm.xRot, -.35F + breath); leftArm.xRot = Mth.lerp(k, leftArm.xRot, -.3F + breath);
                    rightArm.zRot = Mth.lerp(k, rightArm.zRot, .12F); leftArm.zRot = Mth.lerp(k, leftArm.zRot, -.12F);
                    rightLeg.xRot = Mth.lerp(k, rightLeg.xRot, -.55F); leftLeg.xRot = Mth.lerp(k, leftLeg.xRot, .25F);
                }
                case DESCEND -> {
                    float k = 1 - Mth.clamp(t / 15F, 0, 1);
                    rightArm.xRot = Mth.lerp(k, rightArm.xRot, -2.75F); rightArm.zRot = Mth.lerp(k, rightArm.zRot, .45F);
                    leftArm.xRot = Mth.lerp(k, leftArm.xRot, -2.75F); leftArm.zRot = Mth.lerp(k, leftArm.zRot, -.45F);
                }
                case SLASH_DRAW -> {
                    // Reaches across to the left hip, then draws the sword up and out.
                    float a = smooth(t / 7), b = smooth((t - 7) / 7);
                    pose(rightArm, a, Mth.lerp(b, -.6F, -2.6F), Mth.lerp(b, .95F, -.3F), Mth.lerp(b, -.3F, .2F));
                    pose(leftArm, a, -.4F, .3F, 0);
                }
                case SLASH_AIM -> {
                    float k = smooth(t / 6);
                    pose(rightArm, k, .55F, .3F, .6F);      // sword low and back
                    pose(leftArm, k, -1.5F, .2F, 0);        // pointing at the path
                    pose(rightLeg, k, .7F, 0, .1F); pose(leftLeg, k, -.75F, 0, -.1F);
                    head.xRot = Mth.lerp(k, head.xRot, -.1F);
                }
                case SLASH_DASH -> {
                    // Sword held back and out to the side, ready for the big cut.
                    pose(rightArm, 1, -.9F, .95F, .35F); pose(leftArm, 1, .8F, 0, -.3F);
                    pose(rightLeg, 1, .9F, 0, 0); pose(leftLeg, 1, -.45F, 0, 0);
                }
                case SLASH_RECOVER -> {
                    float sweep = smooth(t / 3), k = 1 - smooth((t - 8) / 10);
                    pose(rightArm, k, -1.45F, Mth.lerp(sweep, .95F, -1.5F), Mth.lerp(sweep, .35F, .4F)); pose(leftArm, k, .5F, 0, -.4F);
                    pose(rightLeg, k, .6F, 0, 0); pose(leftLeg, k, -.6F, 0, 0);
                }
                case LEAP_CROUCH -> {
                    float k = smooth(t / 8);
                    pose(rightArm, k, .6F, .2F, .3F); pose(leftArm, k, 1.1F, 0, -.3F);
                    pose(rightLeg, k, -.75F, 0, .1F); pose(leftLeg, k, -.75F, 0, -.1F);
                    head.xRot = Mth.lerp(k, head.xRot, -.35F);
                }
                case LEAP_AIR -> {
                    float a = Mth.clamp(t / DarkgoBalance.LEAP_AIR_TICKS, 0, 1);
                    if (a < .15F) { pose(rightArm, 1, -2.8F, 0, .2F); pose(leftArm, 1, -2.8F, 0, -.2F); pose(rightLeg, 1, .3F, 0, 0); pose(leftLeg, 1, .3F, 0, 0); }
                    else if (a < .75F) { pose(rightArm, 1, -1, 0, .3F); pose(leftArm, 1, -1, 0, -.3F); pose(rightLeg, 1, -1.4F, 0, .1F); pose(leftLeg, 1, -1.4F, 0, -.1F); }
                    else {
                        // Coming down: both hands on the sword over his head, driving it down at the very end.
                        float drive = smooth((a - .88F) / .12F);
                        pose(rightArm, 1, Mth.lerp(drive, -2.95F, -1.2F), -.3F, .05F); pose(leftArm, 1, Mth.lerp(drive, -2.95F, -1.2F), .3F, -.05F);
                        pose(rightLeg, 1, -.35F, 0, .1F); pose(leftLeg, 1, .3F, 0, -.1F);
                    }
                }
                case LEAP_LAND -> {
                    // Both hands on the hilt of the sword stuck in the ground, one knee forward.
                    float k = 1 - smooth((t - (DarkgoBalance.LEAP_LAND_TICKS - DarkgoBalance.LEAP_PULL_BEFORE_END - 2)) / 6);
                    pose(rightArm, k, -1.0F, -.3F, 0); pose(leftArm, k, -1.0F, .3F, 0);
                    pose(rightLeg, k, -1.3F, 0, .05F); pose(leftLeg, k, .9F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, -.2F);
                }
                case STORM_RISE -> {
                    float k = smooth(t / 10);
                    pose(rightArm, k, -2.8F, 0, .45F); pose(leftArm, k, -2.8F, 0, -.45F);
                    pose(rightLeg, k, .15F, 0, .06F); pose(leftLeg, k, -.05F, 0, -.06F);
                }
                case STORM_CAST -> {
                    // One arm raised to the sky, the other throws the wave at the ground (alternating per wave).
                    boolean right = (Math.max(0, entity.moveValue()) & 1) == 0;
                    float snap = smooth(entity.moveTime(partial) / 3);
                    ModelPart cast = right ? rightArm : leftArm, sky = right ? leftArm : rightArm;
                    float side = right ? 1 : -1;
                    pose(sky, 1, -2.9F, 0, -.3F * side);
                    pose(cast, 1, Mth.lerp(snap, -2.9F, -1.1F), -.2F * side, .3F * side);
                    pose(rightLeg, 1, .15F, 0, .06F); pose(leftLeg, 1, -.05F, 0, -.06F);
                    head.xRot = .45F;
                }
                case STORM_FALL -> {
                    float k = 1 - smooth(t / 15);
                    pose(rightArm, k, -2.75F, 0, .45F); pose(leftArm, k, -2.75F, 0, -.45F);
                }
                case DODGE -> {
                    float k = t < 3 ? smooth(t / 3) : 1 - smooth((t - 3) / 5), side = entity.moveValue() == 1 ? 1 : -1;
                    pose(rightArm, k, -.5F, 0, .9F); pose(leftArm, k, -.5F, 0, -.9F);
                    pose(rightLeg, k, -.2F, 0, .35F * side + .1F); pose(leftLeg, k, .2F, 0, .35F * side - .1F);
                }
                case GRAPPLE_CATCH, GRAPPLE_LOCK -> grapplePose(entity, partial, age);
                case GRAPPLE_OPEN -> {
                    float k = Math.min(smooth(t / 4), 1 - smooth((t - DarkgoBalance.GRAPPLE_OPEN_TICKS + 4) / 4)), w = Mth.sin(age * .7F);
                    pose(rightArm, k, -1.6F + .3F * w, 0, 1.1F); pose(leftArm, k, -1.4F - .3F * w, 0, -1.2F);
                    pose(rightLeg, k, .45F, 0, .1F); pose(leftLeg, k, -.3F, 0, -.1F);
                }
                case GRAPPLE_FLUNG -> {
                    boolean down = t >= DarkgoBalance.GRAPPLE_FLING_TICKS;
                    pose(rightArm, 1, down ? -.2F : -2.6F, 0, down ? 1.3F : .6F); pose(leftArm, 1, down ? -.1F : -2.5F, 0, down ? -1.3F : -.6F);
                    pose(rightLeg, 1, down ? -.15F : -.5F, 0, .15F); pose(leftLeg, 1, down ? .05F : .35F, 0, -.15F);
                }
                case SHIELD -> {
                    // The shield comes out from his back and up in front of him.
                    float k = Math.min(smooth(t / 2.5F), 1 - smooth((t - DarkgoBalance.SHIELD_TICKS + 3) / 3));
                    pose(leftArm, k, -1.15F, .65F, 0); pose(rightArm, k, -.5F, -.2F, .2F);
                    pose(rightLeg, k, .4F, 0, .05F); pose(leftLeg, k, -.4F, 0, -.05F);
                }
                default -> {}
            }
            switch (entity.state()) {
                case LANDING -> {
                    // One knee down behind, the other foot forward, right fist on the ground, left arm back, head down.
                    float k = landing(t);
                    pose(rightLeg, k, .95F, 0, .05F); pose(leftLeg, k, -1.35F, 0, -.1F);
                    pose(rightArm, k, -.55F, 0, .12F); pose(leftArm, k, .85F, 0, -.55F);
                    head.xRot = Mth.lerp(k, head.xRot, Mth.lerp(smooth((t - DarkgoBalance.LANDING_TICKS + 8) / 4), .5F, -.15F));
                }
                case TRANSITION -> {
                    // Same kneel as the superhero landing, held until the roar.
                    float k = kneel(t);
                    pose(rightLeg, k, .95F, 0, .05F); pose(leftLeg, k, -1.35F, 0, -.1F);
                    pose(rightArm, k, -.55F, 0, .12F); pose(leftArm, k, .85F, 0, -.55F);
                    head.xRot = Mth.lerp(k, head.xRot, .5F);
                }
                case RAGE -> {
                    // Arms flung down and out, fists clenched, roaring at the sky.
                    float k = smooth(t / 6), tremble = Mth.sin(age * 4.5F) * .06F;
                    pose(rightArm, k, .2F + tremble, 0, .75F); pose(leftArm, k, .2F - tremble, 0, -.75F);
                    pose(rightLeg, k, 0, 0, .18F); pose(leftLeg, k, 0, 0, -.18F);
                    head.xRot = Mth.lerp(k, head.xRot, -.6F);
                }
                // El Cubo: the right hand up holding it, trembling; both hands once it gets away from him; the throw; the fall.
                case CUBE_RISE, CUBE_CHARGE -> {
                    float k = smooth(t / 12), charge = entity.state() == Darkgo.State.CUBE_CHARGE ? t / DarkgoBalance.CUBE_CHARGE_TICKS : 0;
                    float tremble = Mth.sin(age * 4.7F) * (.02F + .08F * charge);
                    pose(rightArm, k, -3.05F + tremble, 0, .35F);
                    pose(leftArm, k, -.25F - tremble, 0, -.35F - .2F * charge);
                    pose(rightLeg, k, .1F, 0, .05F); pose(leftLeg, k, -.05F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, -.45F);
                }
                case CUBE_LOST -> {
                    float both = smooth((t - DarkgoBalance.CUBE_BOTH_HANDS_AT) / 6), tremble = Mth.sin(age * 6.3F) * (.06F + .12F * t / DarkgoBalance.CUBE_LOST_TICKS);
                    pose(rightArm, 1, Mth.lerp(both, -3.05F, -2.85F) + tremble, 0, Mth.lerp(both, .35F, .5F));
                    pose(leftArm, 1, Mth.lerp(both, -.25F, -2.85F) - tremble, 0, Mth.lerp(both, -.55F, -.5F));
                    pose(rightLeg, 1, .3F + tremble, 0, .1F); pose(leftLeg, 1, -.2F - tremble, 0, -.1F);
                    head.xRot = -.6F + tremble;
                }
                case CUBE_THROW -> {
                    float k = smooth((t - DarkgoBalance.CUBE_RELEASE_AT + 6) / 6);
                    pose(rightArm, 1, Mth.lerp(k, -3.05F, -.9F), 0, Mth.lerp(k, .35F, .1F));
                    pose(leftArm, 1, -.25F, 0, -.35F);
                    head.xRot = Mth.lerp(k, -.45F, .7F);
                }
                case CUBE_FALL -> {
                    // Knocked out of the sky: limbs thrown about.
                    float a = age * .9F;
                    pose(rightArm, 1, -2.2F + Mth.sin(a) * .8F, 0, .9F); pose(leftArm, 1, -2.0F + Mth.sin(a + 2) * .8F, 0, -.9F);
                    pose(rightLeg, 1, -.6F + Mth.sin(a + 1) * .5F, 0, .2F); pose(leftLeg, 1, .4F + Mth.sin(a + 3) * .5F, 0, -.2F);
                    head.xRot = .5F;
                }
                case FLY_UP -> {
                    float k = smooth(t / 4);
                    pose(rightArm, k, .35F, 0, .25F); pose(leftArm, k, .35F, 0, -.25F);
                    pose(rightLeg, k, .05F, 0, .03F); pose(leftLeg, k, .05F, 0, -.03F);
                }
                case FLY -> {
                    // Arms swept back along his sides, legs together, looking ahead.
                    pose(rightArm, 1, .3F, 0, .4F); pose(leftArm, 1, .3F, 0, -.4F);
                    pose(rightLeg, 1, .12F, 0, .04F); pose(leftLeg, 1, .12F, 0, -.04F);
                    head.xRot = -1.1F;
                }
                // ---- phase 3
                case CHECKPOINT -> {
                    // Right hand up, snapping the save.
                    float k = smooth(t / 5);
                    pose(rightArm, k, -2.9F, 0, .15F); pose(leftArm, k, -.2F, 0, -.2F);
                    head.xRot = Mth.lerp(k, head.xRot, -.4F);
                }
                case HUNG -> {
                    // Caught mid-move: one arm up, one down, head cocked, all of it stuck.
                    float k = smooth(t / 3);
                    pose(rightArm, k, -1.7F, .2F, .3F); pose(leftArm, k, .4F, 0, -.5F);
                    pose(rightLeg, k, -.4F, 0, .05F); pose(leftLeg, k, .3F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, .3F); head.zRot = .35F * k;
                }
                case LAG_CAST -> {
                    // Both hands out, twitching from frame to frame.
                    float j = ((int)age % 3 == 0) ? .25F * Mth.sin(age * 11) : 0;
                    pose(rightArm, 1, -1.5F + j, -.3F, 0); pose(leftArm, 1, -1.5F - j, .3F, 0);
                }
                case BSOD -> {
                    // Up in the air, arms spread wide: the whole screen is his.
                    float k = smooth(t / 10);
                    pose(rightArm, k, -.3F, 0, 1.9F); pose(leftArm, k, -.3F, 0, -1.9F);
                    pose(rightLeg, k, .15F, 0, .1F); pose(leftLeg, k, -.05F, 0, -.1F);
                    head.xRot = Mth.lerp(k, head.xRot, -.3F);
                }
                case KICK_HOLD -> {
                    // Holding the player up by the collar, right arm high in front.
                    float k = smooth(t / 4), strain = Mth.sin(age * 3) * .03F;
                    pose(rightArm, k, -2.6F + strain, 0, -.15F); pose(leftArm, k, .3F, 0, -.4F);
                    pose(rightLeg, k, -.3F, 0, .05F); pose(leftLeg, k, .35F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, -.45F);
                }
                case FORCE_PULL -> {
                    int stage = DarkgoBalance.forceStage(t);
                    float p = DarkgoBalance.forceStageProgress(t), k = smooth(t / 4);
                    float arm;
                    if (stage == 0) {
                        // Hand thrust out low at their legs, then a sharp flick upwards: the legs go.
                        arm = p < .5F ? Mth.lerp(smooth(p * 2), -.6F, -1.2F) : Mth.lerp(smooth((p - .5F) * 2), -1.2F, -1.85F);
                    } else if (stage == 1) {
                        // Hauling them in hand over fist: the arm comes back towards his chest, trembling.
                        arm = Mth.lerp(smooth(p), -1.75F, -1.05F) + Mth.sin(age * 3.5F) * .04F;
                    } else {
                        // Lifting them up into the air in front of him.
                        arm = Mth.lerp(smooth(p), -1.05F, -1.95F);
                    }
                    pose(rightArm, k, arm, stage == 1 ? .25F * p : -.15F, 0); pose(leftArm, k, .35F, 0, -.3F);
                    pose(rightLeg, k, -.25F, 0, .05F); pose(leftLeg, k, .3F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, stage == 1 ? .25F : -.2F);
                }
                case FORCE_CHOKE -> {
                    // The fist slams shut: the arm jerks up past the hold and settles, shaking hard with the effort.
                    float k = smooth(t / 3), snap = t < 8 ? Mth.sin(t / 8 * Mth.PI) : 0, strain = Mth.sin(age * 5) * .07F;
                    pose(rightArm, k, -1.95F - .45F * snap + strain, -.1F, strain); pose(leftArm, k, .4F, 0, -.5F);
                    pose(rightLeg, k, -.35F, 0, .05F); pose(leftLeg, k, .4F, 0, -.05F);
                    head.xRot = Mth.lerp(k, head.xRot, -.3F + .15F * snap);
                }
                case FORCE_BROKEN -> {
                    // The grip lost: clutching the right arm, bent over.
                    float k = Math.min(smooth(t / 3), 1 - smooth((t - DarkgoBalance.FORCE_BROKEN_TICKS + 6) / 6)), w = Mth.sin(age * .6F);
                    pose(rightArm, k, -.4F + .15F * w, 0, .2F); pose(leftArm, k, -.9F, .6F, 0);
                    pose(rightLeg, k, .35F, 0, .1F); pose(leftLeg, k, -.2F, 0, -.1F);
                    head.xRot = Mth.lerp(k, head.xRot, .5F);
                }
                case KICK_STAGGER -> {
                    float k = Math.min(smooth(t / 3), 1 - smooth((t - DarkgoBalance.KICK_STAGGER + 6) / 6)), w = Mth.sin(age * .7F);
                    pose(rightArm, k, -1.3F + .3F * w, 0, 1F); pose(leftArm, k, -1.1F - .3F * w, 0, -1F);
                    pose(rightLeg, k, .4F, 0, .1F); pose(leftLeg, k, -.25F, 0, -.1F);
                }
                case SHUTDOWN -> {
                    // Arms flung up, fists clenched, head back: everything shutting down.
                    float k = smooth(t / 10), tremble = Mth.sin(age * 4.5F) * (.04F + .1F * t / DarkgoBalance.SHUTDOWN_TICKS);
                    pose(rightArm, k, -2.6F + tremble, 0, .7F); pose(leftArm, k, -2.6F - tremble, 0, -.7F);
                    pose(rightLeg, k, 0, 0, .2F); pose(leftLeg, k, 0, 0, -.2F);
                    head.xRot = Mth.lerp(k, head.xRot, -.7F);
                }
                case FLY_LAND -> {
                    // The dive: arms back, legs ready under him.
                    float k = smooth(t / DarkgoBalance.FLY_DIVE_TICKS);
                    pose(rightArm, 1, .3F, 0, .4F); pose(leftArm, 1, .3F, 0, -.4F);
                    pose(rightLeg, k, -.4F, 0, .05F); pose(leftLeg, k, .2F, 0, -.05F);
                    head.xRot = -1.1F * (1 - k);
                }
                default -> {}
            }
            hat.copyFrom(head);
            animateBones(entity, partial, headYaw, headPitch);
            if (entity.state() == Darkgo.State.GRAPPLE_CATCH || entity.state() == Darkgo.State.GRAPPLE_LOCK) grappleJoints(entity, partial);
        }
        /**
         * Forcejeo: his right fist swings in (caught at GRAPPLE_CATCH_FIRST), then his left (GRAPPLE_CATCH_SECOND); locked,
         * both arms straight out at the player's hands, pushed up while losing. Feet staggered: the right forward with the
         * knee bent, the left dug in behind.
         */
        private void grapplePose(Darkgo e, float partial, float age) {
            float t = e.stateTime(partial), lean = grappleLean(e, partial) * Mth.DEG_TO_RAD, g = e.smoothGrip(partial) * grappleLocked(e, partial);
            float armX = -1.57F - lean - .3F * Math.max(0, g), tremble = .04F * grappleLocked(e, partial) * Mth.sin(age * 3.1F);
            boolean lock = e.state() == Darkgo.State.GRAPPLE_LOCK;
            // Each arm: wound back wide, swung in, then held where it was caught.
            float r = lock ? 1 : smooth(t / DarkgoBalance.GRAPPLE_CATCH_FIRST);
            float wind = lock ? 1 : smooth((t + 1) / 3);
            pose(rightArm, wind, armX + tremble, 1.1F * (1 - r), 0);
            if (lock || t >= DarkgoBalance.GRAPPLE_CATCH_FIRST - 2) {
                float l = lock ? 1 : smooth((t - DarkgoBalance.GRAPPLE_CATCH_FIRST) / (DarkgoBalance.GRAPPLE_CATCH_SECOND - DarkgoBalance.GRAPPLE_CATCH_FIRST));
                float lw = lock ? 1 : smooth((t - DarkgoBalance.GRAPPLE_CATCH_FIRST + 2) / 3);
                pose(leftArm, lw, armX - tremble, -1.1F * (1 - l), 0);
            }
            float k = Math.max(grappleLocked(e, partial), .4F * smooth(t / 4));
            pose(rightLeg, k, -.55F + lean * .5F, 0, .06F); pose(leftLeg, k, .5F + lean * .5F + .12F * Math.max(0, -g), 0, -.06F);
        }
        /** Elbows bending as he is pushed back; the front knee bent, the back one nearly straight. */
        private void grappleJoints(Darkgo e, float partial) {
            float k = grappleLocked(e, partial), g = e.smoothGrip(partial) * k;
            float elbow = -(.12F + .9F * Math.max(0, g)) * k;
            if (bForeR != null) bForeR.xRot += elbow;
            if (bForeL != null) bForeL.xRot += elbow;
            float legs = Math.max(k, .4F);
            if (bShinR != null) bShinR.xRot += .7F * legs;
            if (bShinL != null) bShinL.xRot += .15F * legs;
        }
        private static void pose(ModelPart part, float k, float x, float y, float z) {
            part.xRot = Mth.lerp(k, part.xRot, x); part.yRot = Mth.lerp(k, part.yRot, y); part.zRot = Mth.lerp(k, part.zRot, z);
        }

        // -------------------------------------------------------------- the Blockbench bones and animations
        /**
         * The bones get either a Blockbench animation (synched by the server) or the procedural pose above, copied from the
         * vanilla humanoid parts (same pivots: head, upper arms, upper legs). A new animation fades in over the pose the
         * previous one (or the procedural pose) had reached, in ANIM_BLEND_TICKS.
         */
        private void animateBones(Darkgo entity, float partial, float headYaw, float headPitch) {
            for (ModelPart bone : bones.values()) bone.resetPose();
            DarkgoAnim now = entity.anim(), before = entity.prevAnim();
            float blend = entity.animBlend(partial);
            float procedural = (now == null ? blend : 0) + (before == null ? 1 - blend : 0);
            // Procedural share: the humanoid parts; the rest of the head simply looks at what he looks at.
            float look = 1 - procedural;
            bHead.setRotation(head.xRot * procedural + headPitch * Mth.DEG_TO_RAD * look, head.yRot * procedural + headYaw * Mth.DEG_TO_RAD * look, head.zRot * procedural);
            copy(rightArm, bArmR, procedural); copy(leftArm, bArmL, procedural);
            copy(rightLeg, bLegR, procedural); copy(leftLeg, bLegL, procedural);
            if (before != null && blend < 1) apply(DarkgoAnimations.get(before), entity.prevAnimSeconds(), 1 - blend);
            if (now != null) {
                float seconds = seconds(entity, now, partial);
                entity.renderedSeconds = seconds;
                apply(DarkgoAnimations.get(now), seconds, blend);
            }
        }
        /** A still pose of one animation at {@code seconds}, nothing else (the shadows of the Danza de las Sombras). */
        public void ghostPose(DarkgoAnim anim, float seconds) {
            for (ModelPart bone : bones.values()) bone.resetPose();
            apply(DarkgoAnimations.get(anim), seconds, 1);
        }
        private static void copy(ModelPart from, ModelPart to, float k) { to.setRotation(from.xRot * k, from.yRot * k, from.zRot * k); }
        /** Where an animation is, in seconds: the duel's are fitted to the duel's timing. */
        private static float seconds(Darkgo e, DarkgoAnim anim, float partial) {
            float t = e.animTime(partial);
            if (anim == DarkgoAnim.SLOW_PUNCH) {
                // Typing: the fist creeps in over the typing time. Time up: the rest at normal punching speed.
                if (e.state() == Darkgo.State.GUARD) return DarkgoBalance.DUEL_SLOW_HOLD * Mth.clamp(t / e.duelTypeTicks(), 0, 1);
                return Math.min(anim.seconds, DarkgoBalance.DUEL_SLOW_HOLD + t / 20 * DarkgoBalance.DUEL_SLOW_FAST_RATE);
            }
            // The rush in: fist drawn back over the windup, held through the dash.
            if (anim == DarkgoAnim.CHARGE_APPROACH) return Math.min(anim.seconds, t / DarkgoBalance.DUEL_WINDUP_TICKS * anim.seconds);
            float s = t / 20;
            return anim.loop && !anim.combo ? s % anim.seconds : Math.min(s, anim.seconds); // a combo plays once
        }
        /** Adds {@code weight} of the animation at {@code seconds} to the bones (vanilla's keyframe sampling). */
        private void apply(AnimationDefinition def, float seconds, float weight) {
            if (def == null || weight <= 0) return;
            for (var entry : def.boneAnimations().entrySet()) {
                ModelPart bone = bones.get(entry.getKey());
                if (bone == null) continue;
                for (AnimationChannel channel : entry.getValue()) {
                    Keyframe[] keys = channel.keyframes();
                    int i = Math.max(0, Mth.binarySearch(0, keys.length, k -> seconds <= keys[k].timestamp()) - 1);
                    int j = Math.min(keys.length - 1, i + 1);
                    float span = keys[j].timestamp() - keys[i].timestamp();
                    float alpha = span > 0 ? Mth.clamp((seconds - keys[i].timestamp()) / span, 0, 1) : 0;
                    keys[j].interpolation().apply(CACHE, alpha, keys, i, j, weight);
                    channel.target().apply(bone, CACHE);
                }
            }
        }
        private static final Vector3f CACHE = new Vector3f();
        private final Map<String, ModelPart> bones = new HashMap<>();
        private final ModelPart skeleton, bHead, bArmR, bArmL, bLegR, bLegL, bForeR, bForeL, bShinR, bShinL;
        /** Bones from the root down to each forearm (where the held items go). */
        private final List<ModelPart> handR = new ArrayList<>(), handL = new ArrayList<>();
        public Model(ModelPart root) {
            super(root);
            for (String path : DarkgoGeometry.BONES) {
                ModelPart part = root;
                for (String name : path.split("/")) part = part.getChild(name);
                bones.put(path.substring(path.lastIndexOf('/') + 1), part);
            }
            skeleton = bones.get("root"); bHead = bones.get("head");
            bArmR = bones.get("arm_upper_right"); bArmL = bones.get("arm_upper_left");
            bLegR = bones.get("leg_upper_right"); bLegL = bones.get("leg_upper_left");
            bForeR = bones.get("arm_lower_right"); bForeL = bones.get("arm_lower_left");
            bShinR = bones.get("leg_lower_right"); bShinL = bones.get("leg_lower_left");
            for (String path : DarkgoGeometry.BONES) {
                if (path.endsWith("/arm_lower_right")) for (String name : path.split("/")) handR.add(bones.get(name));
                if (path.endsWith("/arm_lower_left")) for (String name : path.split("/")) handL.add(bones.get(name));
            }
        }
        @Override public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            skeleton.render(pose, out, light, overlay, r, g, b, a);
        }
        /** Held items follow the forearm; ItemInHandLayer expects the vanilla arm pivot, 4 px above and 1 px in from the elbow. */
        @Override public void translateToHand(HumanoidArm arm, PoseStack pose) {
            boolean right = arm == HumanoidArm.RIGHT;
            for (ModelPart part : right ? handR : handL) part.translateAndRotate(pose);
            pose.translate((right ? 1 : -1) / 16F, -4 / 16F, 0);
        }
    }
}

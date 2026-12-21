package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Esocristian;

/** Bipedal sheep. Model converted from textures/models/esocristian.bbmodel; animations are procedural. */
public final class EsocristianRenderer extends MobRenderer<Esocristian, EsocristianRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("smartcraft", "esocristian"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/esocristian.png");
    /** The Blockbench model is 23 px tall; this brings it to roughly Steve's 1.8 blocks. */
    private static final float SCALE = 1.25F;

    public EsocristianRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.4F); }

    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition p_body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3F, -4F, -2F, 6F, 6F, 4F) /* wool_body */
                .texOffs(94, 0).addBox(-2F, -3F, -3F, 4F, 4F, 1F) /* wool_front */
                .texOffs(106, 0).addBox(-2F, -3.9F, 2F, 4F, 5F, 1F) /* wool_back */
                .texOffs(54, 0).addBox(-3F, -5F, -2F, 6F, 2F, 4F, new CubeDeformation(0.05F)) /* wool_collar */
                .texOffs(76, 0).addBox(-2F, 1F, -2F, 4F, 2F, 4F, new CubeDeformation(0.05F)) /* wool_hem */
                .texOffs(30, 19).addBox(-2F, -5F, -3F, 3F, 2F, 2F) /* wool_chest_upper */
                .texOffs(82, 25).addBox(1F, -4F, -3F, 2F, 1F, 2F, new CubeDeformation(0.1F)) /* wool_chest_upper_right */
                .texOffs(42, 19).addBox(-1F, -3F, -3.4F, 2F, 3F, 2F, new CubeDeformation(0.05F)) /* wool_chest_tuft */
                .texOffs(52, 19).addBox(-3F, 0F, -3F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* wool_front_lower_left */
                .texOffs(62, 19).addBox(1F, 0F, -3F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* wool_front_lower_right */
                .texOffs(72, 19).addBox(-1F, 1F, -3F, 2F, 2F, 2F) /* wool_hem_center */
                .texOffs(82, 19).addBox(-1F, 1F, 1F, 2F, 2F, 2F) /* wool_hem_back */
                .texOffs(92, 25).addBox(-4F, -4F, -1F, 2F, 1F, 2F, new CubeDeformation(0.2F)) /* wool_shoulder_left */
                .texOffs(92, 19).addBox(-4F, -3F, 0F, 2F, 2F, 2F, new CubeDeformation(0.15F)) /* wool_flank_upper_left */
                .texOffs(102, 19).addBox(-4F, -1F, -1F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_flank_lower_left */
                .texOffs(112, 19).addBox(-3F, 1F, 0F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_hem_corner_left */
                .texOffs(102, 25).addBox(-3F, -2F, 2F, 2F, 2F, 1F, new CubeDeformation(0.05F)) /* wool_back_tuft_left */
                .texOffs(110, 25).addBox(2F, -4F, -1F, 2F, 1F, 2F, new CubeDeformation(0.2F)) /* wool_shoulder_right */
                .texOffs(0, 25).addBox(2F, -3F, 0F, 2F, 2F, 2F, new CubeDeformation(0.15F)) /* wool_flank_upper_right */
                .texOffs(10, 25).addBox(2F, -1F, -1F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_flank_lower_right */
                .texOffs(20, 25).addBox(1F, 1F, 0F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_hem_corner_right */
                .texOffs(120, 25).addBox(1F, -2F, 2F, 2F, 2F, 1F, new CubeDeformation(0.05F)) /* wool_back_tuft_right */,
                PartPose.offset(0F, 15F, 0F));
        PartDefinition p_head = p_body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(118, 0).addBox(-1F, -2F, -1F, 2F, 3F, 2F) /* black_neck */
                .texOffs(22, 0).addBox(-2F, -7F, -2F, 4F, 5F, 3F) /* black_head */
                .texOffs(74, 12).addBox(-2F, -5F, -3F, 4F, 2F, 2F, new CubeDeformation(0.05F)) /* black_muzzle */
                .texOffs(30, 25).addBox(-1F, -5F, -3.7F, 2F, 1F, 2F) /* nose */
                .texOffs(88, 12).addBox(-2F, -8F, -2F, 4F, 1F, 3F) /* wool_cap */
                .texOffs(40, 25).addBox(-1F, -9F, -1F, 2F, 1F, 2F) /* wool_cap_top */
                .texOffs(18, 31).addBox(-1.7F, -5.7F, -2.6F, 1F, 1F, 1F, new CubeDeformation(0.22F)) /* eye_white_left */
                .texOffs(50, 25).addBox(-1.3F, -6.2F, -3.2F, 1F, 2F, 1F, new CubeDeformation(-0.28F)) /* pupil_left */
                .texOffs(0, 12).addBox(-3F, -8F, -2F, 2F, 2F, 3F, new CubeDeformation(0.05F)) /* wool_cap_side_left */
                .texOffs(34, 31).addBox(0.8F, -5.7F, -2.6F, 1F, 1F, 1F, new CubeDeformation(0.22F)) /* eye_white_right */
                .texOffs(56, 25).addBox(0.4F, -6.2F, -3.2F, 1F, 2F, 1F, new CubeDeformation(-0.28F)) /* pupil_right */
                .texOffs(32, 12).addBox(1F, -8F, -2F, 2F, 2F, 3F, new CubeDeformation(0.05F)) /* wool_cap_side_right */
                .texOffs(0, 19).addBox(-1F, -9F, -3F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* wool_forelock_center */
                .texOffs(10, 19).addBox(-3F, -8F, -3F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_forelock_left */
                .texOffs(20, 19).addBox(1F, -8F, -3F, 2F, 2F, 2F, new CubeDeformation(0.1F)) /* wool_forelock_right */
                .texOffs(62, 25).addBox(-2F, -9F, -1F, 2F, 1F, 2F, new CubeDeformation(0.1F)) /* wool_crown_left */
                .texOffs(72, 25).addBox(0F, -9F, 0F, 2F, 1F, 2F, new CubeDeformation(0.05F)) /* wool_crown_right */
                .texOffs(40, 31).addBox(-2F, -8F, 1F, 4F, 1F, 1F) /* wool_crown_back */
                .texOffs(40, 31).addBox(-2F, -7.2F, 0.8F, 4F, 1F, 1F) /* wool_crown_back */,
                PartPose.offset(0F, -5F, 0F));
        PartDefinition p_jaw = p_head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(64, 12).addBox(-1F, 0F, -1F, 2F, 2F, 2F, new CubeDeformation(0.05F)) /* black_jaw */
                .texOffs(0, 31).addBox(-1F, -0.4F, -1.8F, 2F, 1F, 1F) /* mouth */,
                PartPose.offset(0F, -3F, -1F));
        PartDefinition p_ear_left = p_head.addOrReplaceChild("ear_left", CubeListBuilder.create()
                .texOffs(8, 31).addBox(-3F, -0.5F, -0.5F, 3F, 1F, 1F) /* black_ear_left */,
                PartPose.offset(-2F, -6.5F, -0.5F));
        PartDefinition p_ear_right = p_head.addOrReplaceChild("ear_right", CubeListBuilder.create()
                .texOffs(24, 31).addBox(0F, -0.5F, -0.5F, 3F, 1F, 1F) /* black_ear_right */,
                PartPose.offset(2F, -6.5F, -0.5F));
        PartDefinition p_arm_right = p_body.addOrReplaceChild("arm_right", CubeListBuilder.create()
                .texOffs(44, 12).addBox(0F, 0F, -1F, 1F, 3F, 2F, new CubeDeformation(0.05F)) /* black_arm_right */
                .texOffs(114, 12).addBox(0F, 2F, -2F, 2F, 2F, 2F) /* black_hand_right */,
                PartPose.offset(3F, -3F, 0F));
        PartDefinition p_arm_left = p_body.addOrReplaceChild("arm_left", CubeListBuilder.create()
                .texOffs(12, 12).addBox(-1F, 0F, -1F, 1F, 3F, 2F, new CubeDeformation(0.05F)) /* black_arm_left */
                .texOffs(104, 12).addBox(-2F, 2F, -2F, 2F, 2F, 2F) /* black_hand_left */,
                PartPose.offset(-3F, -3F, 0F));
        PartDefinition p_leg_left = root.addOrReplaceChild("leg_left", CubeListBuilder.create()
                .texOffs(38, 0).addBox(0F, 0F, -1F, 1F, 5F, 2F) /* black_leg_left */
                .texOffs(20, 12).addBox(-1F, 5F, -2F, 2F, 2F, 3F) /* hoof_left */,
                PartPose.offset(-2F, 17F, 0F));
        PartDefinition p_leg_right = root.addOrReplaceChild("leg_right", CubeListBuilder.create()
                .texOffs(46, 0).addBox(-1F, 0F, -1F, 1F, 5F, 2F) /* black_leg_right */
                .texOffs(52, 12).addBox(-1F, 5F, -2F, 2F, 2F, 3F) /* hoof_right */,
                PartPose.offset(2F, 17F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override public ResourceLocation getTextureLocation(Esocristian entity) { return TEXTURE; }
    @Override protected void scale(Esocristian entity, PoseStack pose, float partialTick) { pose.scale(SCALE, SCALE, SCALE); }

    @Override protected void setupRotations(Esocristian entity, PoseStack pose, float age, float yaw, float partialTick) {
        super.setupRotations(entity, pose, age, yaw, partialTick);
        float dance = entity.danceTime(partialTick);
        if (dance >= 0) {
            // A little hop on every beat, turning a quarter each way like a showman.
            float beat = dance * Mth.TWO_PI / 20;
            float blend = edge(dance, Esocristian.DANCE_TICKS);
            pose.translate(0, Math.abs(Mth.sin(beat)) * 0.12F * blend, 0);
            pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(beat * 0.5F) * 35 * blend));
        }
    }

    static float smooth(float v) { v = Mth.clamp(v, 0, 1); return v * v * (3 - 2 * v); }
    /** Fade in and out over the first and last 6 ticks of a timed reaction. */
    static float edge(float time, float length) { return smooth(Math.min(time, length - time) / 6); }

    static final class Model extends HierarchicalModel<Esocristian> {
        private final ModelPart root, body, head, jaw, earLeft, earRight, armLeft, armRight, legLeft, legRight;

        Model(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            head = body.getChild("head");
            jaw = head.getChild("jaw");
            earLeft = head.getChild("ear_left");
            earRight = head.getChild("ear_right");
            armLeft = body.getChild("arm_left");
            armRight = body.getChild("arm_right");
            legLeft = root.getChild("leg_left");
            legRight = root.getChild("leg_right");
        }

        @Override public ModelPart root() { return root; }

        @Override public void setupAnim(Esocristian entity, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(part -> { part.resetPose(); part.xScale = part.yScale = part.zScale = 1; });
            float partial = Mth.clamp(age - entity.tickCount, 0, 1);
            float speed = Math.min(amount, 1);
            float run = smooth((speed - 0.45F) / 0.35F);   // panic sprint
            float walk = speed * (1 - run);
            float phase = swing * 0.6662F;
            float stride = Mth.cos(phase);
            float bob = Math.abs(Mth.sin(phase));

            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;

            // Idle: breathing, ear twitches and a slow head tilt.
            float idle = 1 - smooth(speed / 0.15F);
            body.y += Mth.sin(age * 0.09F) * 0.25F * idle;
            float twitch = earTwitch(age + entity.getId() * 13);
            earLeft.zRot = -0.35F + twitch * 0.5F;
            earRight.zRot = 0.35F - twitch * 0.35F;
            head.zRot = Mth.sin(age * 0.035F) * 0.08F * idle;

            // Walk: a proud, slightly bouncy waddle with counter-swinging arms.
            legRight.xRot = stride * (1.0F * walk + 1.45F * run);
            legLeft.xRot = -stride * (1.0F * walk + 1.45F * run);
            body.y -= bob * (0.6F * walk + 0.9F * run);
            body.zRot += Mth.sin(phase) * 0.09F * walk;
            body.yRot += stride * 0.12F * walk;
            head.zRot -= Mth.sin(phase) * 0.06F * walk;
            armRight.xRot = -stride * 0.9F * walk;
            armLeft.xRot = stride * 0.9F * walk;
            armRight.zRot = -0.08F * walk;
            armLeft.zRot = 0.08F * walk;
            earLeft.zRot += -bob * 0.25F * walk;
            earRight.zRot += bob * 0.25F * walk;

            // Run (panic): leans forward, arms flailing over its head, mouth open screaming.
            body.xRot += 0.32F * run;
            head.xRot -= 0.45F * run;
            armRight.xRot += (-2.7F + Mth.sin(age * 1.3F) * 0.55F) * run;
            armLeft.xRot += (-2.7F + Mth.sin(age * 1.3F + 2.2F) * 0.55F) * run;
            armRight.zRot += (-0.35F + Mth.cos(age * 1.7F) * 0.35F) * run;
            armLeft.zRot += (0.35F - Mth.cos(age * 1.7F + 1.4F) * 0.35F) * run;
            jaw.xRot += (0.45F + Mth.sin(age * 0.9F) * 0.15F) * run;
            earLeft.zRot += (0.6F + Mth.sin(age * 1.1F) * 0.4F) * run;
            earRight.zRot -= (0.6F + Mth.sin(age * 1.1F + 1) * 0.4F) * run;

            // Bleat: tilt the head back, open wide, ears pop up.
            float bleat = entity.bleatProgress(partial);
            if (bleat > 0) {
                float open = Mth.sin(bleat * Mth.PI);
                head.xRot -= 0.55F * open;
                jaw.xRot += 0.6F * open * (0.8F + 0.2F * Mth.sin(age * 2.4F));
                earLeft.zRot += 0.5F * open;
                earRight.zRot -= 0.5F * open;
            }

            // Happy dance after eating wheat: disco point, hips and head on the beat.
            float danceTime = entity.danceTime(partial);
            if (danceTime >= 0) {
                float blend = edge(danceTime, Esocristian.DANCE_TICKS);
                float beat = danceTime * Mth.TWO_PI / 20;
                float side = Mth.sin(beat * 0.5F);
                armRight.xRot = Mth.lerp(blend, armRight.xRot, side > 0 ? -2.6F : -0.3F);
                armRight.zRot = Mth.lerp(blend, armRight.zRot, side > 0 ? -0.5F : 0.6F);
                armLeft.xRot = Mth.lerp(blend, armLeft.xRot, side > 0 ? -0.3F : -2.6F);
                armLeft.zRot = Mth.lerp(blend, armLeft.zRot, side > 0 ? -0.6F : 0.5F);
                body.zRot += Mth.sin(beat) * 0.14F * blend;
                head.xRot += Mth.sin(beat * 2) * 0.18F * blend;
                legRight.xRot += Math.max(0, Mth.sin(beat)) * -0.5F * blend;
                legLeft.xRot += Math.max(0, -Mth.sin(beat)) * -0.5F * blend;
                jaw.xRot += 0.25F * blend;
            }

            // Hit reaction: recoil back, arms fling out, head shakes "no no no".
            if (entity.hurtTime > 0) {
                float hit = (entity.hurtTime - partial) / 10F;
                body.xRot -= 0.45F * hit;
                head.yRot += Mth.sin(age * 2.6F) * 0.6F * hit;
                armRight.zRot -= 1.3F * hit;
                armLeft.zRot += 1.3F * hit;
                armRight.xRot -= 0.6F * hit;
                armLeft.xRot -= 0.6F * hit;
                jaw.xRot += 0.6F * hit;
                earLeft.zRot += 0.9F * hit;
                earRight.zRot -= 0.9F * hit;
            }
        }

        /** Short double flick of the ears every few seconds. */
        private static float earTwitch(float age) {
            float cycle = age % 90;
            return cycle < 10 ? Mth.sin(cycle / 10 * Mth.TWO_PI) : 0;
        }
    }
}

package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Cownnodi;

public final class CownnodiRenderer extends MobRenderer<Cownnodi, CownnodiRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("smartcraft", "cownnodi"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/cownnodi.png");
    public CownnodiRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.7F); }

    /** Converted from textures/models/cow.bbmodel: preserve its 64x64 UV atlas and extra muzzle. */
    public static LayerDefinition createBodyLayer() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -4, -6, 8, 8, 6)
                .texOffs(22, 0).addBox(-5, -5, -5, 1, 3, 1)
                .texOffs(22, 0).addBox(4, -5, -5, 1, 3, 1)
                .texOffs(1, 33).addBox(-3, 1, -7, 6, 3, 1), PartPose.offset(0, 4, -8));
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(18, 4).addBox(-6, -10, -7, 12, 18, 10)
                .texOffs(52, 0).addBox(-2, 2, -8, 4, 6, 1),
                PartPose.offsetAndRotation(0, 5, 2, Mth.HALF_PI, 0, 0));
        root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-4, 12, 7));
        root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(4, 12, 7));
        root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2, 0, -1, 4, 12, 4), PartPose.offset(-4, 12, -6));
        root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(0, 16)
                .addBox(-2, 0, -1, 4, 12, 4), PartPose.offset(4, 12, -6));
        return LayerDefinition.create(mesh, 64, 64);
    }
    @Override public ResourceLocation getTextureLocation(Cownnodi cow) { return TEXTURE; }
    @Override protected void setupRotations(Cownnodi cow, PoseStack pose, float time, float yaw, float partialTick) {
        super.setupRotations(cow, pose, time, yaw, partialTick);
        if (cow.isDancing()) {
            float elapsed = cow.danceTime(partialTick);
            float phase = elapsed * Mth.TWO_PI / Cownnodi.DANCE_CYCLE;
            float blend = danceBlend(elapsed);
            float sway = Mth.sin(phase);
            // Lean onto one side's two hooves, then hop briefly as the supporting pair changes.
            float change = Mth.cos(phase);
            float hop = (float) Math.pow(change * change, 6) * 0.13F * blend;
            float pivot = sway * 0.25F;
            pose.translate(sway * 0.18F * blend + pivot, hop, 0);
            pose.mulPose(Axis.YP.rotationDegrees(sway * 4 * blend));
            pose.mulPose(Axis.ZP.rotationDegrees(-sway * 14 * blend));
            pose.translate(-pivot, 0, 0);
        }
    }
    private static float danceBlend(float elapsed) {
        float value = Mth.clamp(Math.min(elapsed, Cownnodi.DANCE_DURATION - elapsed) / 6, 0, 1);
        return value * value * (3 - 2 * value);
    }
    static final class Model extends CowModel<Cownnodi> {
        Model(ModelPart root) { super(root); }
        @Override public void setupAnim(Cownnodi cow, float swing, float speed, float time, float yaw, float pitch) {
            head.resetPose(); body.resetPose();
            rightHindLeg.resetPose(); leftHindLeg.resetPose(); rightFrontLeg.resetPose(); leftFrontLeg.resetPose();
            super.setupAnim(cow, swing, speed, time, yaw, pitch);
            if (cow.isDancing()) {
                float elapsed = cow.danceTime(Mth.clamp(time - cow.tickCount, 0, 1));
                float phase = elapsed * Mth.TWO_PI / Cownnodi.DANCE_CYCLE;
                float blend = danceBlend(elapsed), step = Mth.sin(phase);
                float leftStep = liftedPair(step), rightStep = liftedPair(-step);
                float shake = Mth.sin(phase * 4);
                // Lift and shake the front AND rear leg on the same side; roots stay attached.
                leftFrontLeg.xRot = Mth.lerp(blend, leftFrontLeg.xRot, leftStep * (0.85F + shake * 0.25F));
                rightFrontLeg.xRot = Mth.lerp(blend, rightFrontLeg.xRot, rightStep * (0.85F - shake * 0.25F));
                leftHindLeg.xRot = Mth.lerp(blend, leftHindLeg.xRot, leftStep * (-0.75F + shake * 0.22F));
                rightHindLeg.xRot = Mth.lerp(blend, rightHindLeg.xRot, rightStep * (-0.75F - shake * 0.22F));
                float tilt = step * 14 * Mth.DEG_TO_RAD;
                leftFrontLeg.zRot = leftHindLeg.zRot = (tilt * (1 - leftStep) + leftStep * 0.12F) * blend;
                rightFrontLeg.zRot = rightHindLeg.zRot = (tilt * (1 - rightStep) - rightStep * 0.12F) * blend;
                head.xRot = Mth.lerp(blend, head.xRot, -0.10F + Mth.sin(phase * 2) * 0.14F);
                head.yRot *= 1 - blend;
                head.zRot = -step * 0.10F * blend;
                body.zRot = step * 0.035F * blend;
            } else if (cow.ramPhase() > 0) {
                head.xRot = 0.65F;
                head.yRot = 0;
                body.xRot += cow.ramPhase() == 1 ? 0.08F : 0.14F;
            }
        }
        private static float liftedPair(float sway) {
            float value = Mth.clamp(sway * 1.5F, 0, 1);
            return value * value * (3 - 2 * value);
        }
    }
}

package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.smartgo.smartcraft.entity.SmartZombie;

/**
 * Guneitor, the SmartCraft zombie: the user's model (textures/models/Guneitor.bbmodel, converted by
 * tools/convert-mob.cjs --humanoid). The vanilla zombie poses (walking, arms raised to attack, swinging the sword) are
 * computed on the empty humanoid parts and copied onto the bones; the Netherite sword is held in the right hand.
 */
public final class GuneitorRenderer extends HumanoidMobRenderer<SmartZombie, GuneitorRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "guneitor"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/guneitor.png");

    public GuneitorRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.5F); }
    @Override public ResourceLocation getTextureLocation(SmartZombie entity) { return TEXTURE; }
    /** The bones are drawn by hand, so the baby is scaled here (HumanoidModel's own baby scaling is bypassed). */
    @Override protected void scale(SmartZombie entity, PoseStack pose, float partialTick) { if (entity.isBaby()) pose.scale(.5F, .5F, .5F); }

    public static final class Model extends ZombieModel<SmartZombie> {
        private final Map<String, ModelPart> bones = new HashMap<>();
        private final ModelPart skeleton, bHead, bArmR, bArmL, bLegR, bLegL;

        public Model(ModelPart root) {
            super(root);
            for (String path : GuneitorGeometry.BONES) {
                ModelPart part = root;
                for (String name : path.split("/")) part = part.getChild(name);
                bones.put(path.substring(path.lastIndexOf('/') + 1), part);
            }
            skeleton = bones.get("root"); bHead = bones.get("head");
            bArmR = bones.get("arm_right"); bArmL = bones.get("arm_left");
            bLegR = bones.get("leg_right"); bLegL = bones.get("leg_left");
        }

        @Override public void setupAnim(SmartZombie entity, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(entity, swing, amount, age, yaw, pitch);
            for (ModelPart bone : bones.values()) bone.resetPose();
            bHead.setRotation(head.xRot, head.yRot, head.zRot);
            bArmR.setRotation(rightArm.xRot, rightArm.yRot, rightArm.zRot);
            bArmL.setRotation(leftArm.xRot, leftArm.yRot, leftArm.zRot);
            bLegR.setRotation(rightLeg.xRot, rightLeg.yRot, rightLeg.zRot);
            bLegL.setRotation(leftLeg.xRot, leftLeg.yRot, leftLeg.zRot);
        }

        @Override public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            skeleton.render(pose, out, light, overlay, r, g, b, a);
        }

        /** Held items follow the arm bone; its pivot is the shoulder, as in vanilla, so no extra offset. */
        @Override public void translateToHand(HumanoidArm arm, PoseStack pose) {
            skeleton.translateAndRotate(pose);
            bones.get("body").translateAndRotate(pose);
            (arm == HumanoidArm.RIGHT ? bArmR : bArmL).translateAndRotate(pose);
        }
    }
}

package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.client.model.SkeletonModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.smartgo.smartcraft.entity.SmartSkeleton;

/**
 * DavidSleepo, the SmartCraft skeleton with a cap: the user's model (textures/models/Esqueleto_Gorra.bbmodel, converted
 * by tools/convert-mob.cjs --humanoid). The vanilla skeleton poses (walking, aiming the bow, swinging) are computed on
 * the empty humanoid parts and copied onto the bones; knees, elbows and the jaw are animated here.
 */
public final class DavidSleepoRenderer extends HumanoidMobRenderer<SmartSkeleton, DavidSleepoRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "david_sleepo"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/david_sleepo.png");

    public DavidSleepoRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.5F);
        addLayer(new GunLayer(this, new M16Model(context.bakeLayer(M16Model.LAYER))));
    }

    /** Seated on the ground: legs out in front (the model's riding pose), the body lowered onto the hips. */
    @Override protected void setupRotations(SmartSkeleton entity, com.mojang.blaze3d.vertex.PoseStack pose, float bob, float yaw, float partial) {
        super.setupRotations(entity, pose, bob, yaw, partial);
        if (entity.isStaying()) pose.translate(0, -0.6F, 0);
    }

    /** A tame DavidSleepo's M16: in his hands once drawn, slung across his back otherwise. */
    static final class GunLayer extends net.minecraft.client.renderer.entity.layers.RenderLayer<SmartSkeleton, Model> {
        private final M16Model gun;
        GunLayer(net.minecraft.client.renderer.entity.RenderLayerParent<SmartSkeleton, Model> parent, M16Model gun) { super(parent); this.gun = gun; }
        @Override public void render(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, SmartSkeleton entity,
                                     float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (!entity.isTamed()) return;
            pose.pushPose();
            if (entity.gunInHand(age)) {
                getParentModel().toRightHand(pose);
                pose.translate(0, 4.4F / 16, 0);          // the grip, in the closed hand; the barrel runs on down the arm
                // The crossbow hold turns the right arm 0.3 rad inwards and 0.1 down: undo both so the barrel points where he looks.
                pose.mulPose(com.mojang.math.Axis.ZP.rotation(.3F));
                pose.mulPose(com.mojang.math.Axis.XP.rotation(-.1F));
            } else {
                getParentModel().toChest(pose);
                pose.translate(0, -1.5F / 16, 2.6F / 16); // across the back, muzzle up over the left shoulder
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-145));
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90)); // flat against his back
                pose.translate(0, -2F / 16, 0);
            }
            pose.scale(.8F, .8F, .8F);
            gun.render(pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(M16Model.TEXTURE)), light,
                    net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(entity, 0));
            pose.popPose();
        }
    }
    @Override public ResourceLocation getTextureLocation(SmartSkeleton entity) { return TEXTURE; }

    public static final class Model extends SkeletonModel<SmartSkeleton> {
        private final Map<String, ModelPart> bones = new HashMap<>();
        private final ModelPart skeleton, bHead, bJaw, bArmR, bArmL, bForeR, bForeL, bLegR, bLegL, bShinR, bShinL, bChest;
        private final List<ModelPart> handR = new ArrayList<>(), handL = new ArrayList<>(), chestChain = new ArrayList<>();

        public Model(ModelPart root) {
            super(root);
            for (String path : DavidSleepoGeometry.BONES) {
                ModelPart part = root;
                for (String name : path.split("/")) part = part.getChild(name);
                bones.put(path.substring(path.lastIndexOf('/') + 1), part);
            }
            skeleton = bones.get("root"); bHead = bones.get("head"); bJaw = bones.get("jaw"); bChest = bones.get("chest");
            bArmR = bones.get("arm_upper_right"); bArmL = bones.get("arm_upper_left");
            bForeR = bones.get("arm_lower_right"); bForeL = bones.get("arm_lower_left");
            bLegR = bones.get("leg_upper_right"); bLegL = bones.get("leg_upper_left");
            bShinR = bones.get("leg_lower_right"); bShinL = bones.get("leg_lower_left");
            for (String path : DavidSleepoGeometry.BONES) {
                if (path.endsWith("/arm_lower_right")) for (String name : path.split("/")) handR.add(bones.get(name));
                if (path.endsWith("/arm_lower_left")) for (String name : path.split("/")) handL.add(bones.get(name));
                if (path.endsWith("/chest")) for (String name : path.split("/")) chestChain.add(bones.get(name));
            }
        }

        @Override public void setupAnim(SmartSkeleton entity, float swing, float amount, float age, float yaw, float pitch) {
            riding = entity.isStaying(); // seated: legs out in front
            super.setupAnim(entity, swing, amount, age, yaw, pitch);
            boolean gun = gunPose(entity, age);
            for (ModelPart bone : bones.values()) bone.resetPose();
            bHead.setRotation(head.xRot, head.yRot, head.zRot);
            bArmR.setRotation(rightArm.xRot, rightArm.yRot, rightArm.zRot);
            bArmL.setRotation(leftArm.xRot, leftArm.yRot, leftArm.zRot);
            bLegR.setRotation(rightLeg.xRot, rightLeg.yRot, rightLeg.zRot);
            bLegL.setRotation(leftLeg.xRot, leftLeg.yRot, leftLeg.zRot);
            // Knees bend when the leg swings back; elbows a little all the time (bony, loose joints).
            bShinR.xRot = entity.isStaying() ? 0 : Math.max(0, -rightLeg.xRot) * 0.9F;
            bShinL.xRot = entity.isStaying() ? 0 : Math.max(0, -leftLeg.xRot) * 0.9F;
            boolean aiming = entity.isAggressive() && entity.getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem;
            if (gun) {
                // Arms out straight to hold it; a small bend only while it comes round.
                float d = entity.gunDraw(age);
                bForeR.xRot = d < 1 ? -0.5F * Mth.sin(d * Mth.PI) : 0;
                bForeL.xRot = d < 1 ? -0.4F * (1 - d) : 0;
            } else if (!aiming) {
                bForeR.xRot = -0.15F - Math.max(0, rightArm.xRot) * 0.4F;
                bForeL.xRot = -0.15F - Math.max(0, leftArm.xRot) * 0.4F;
            }
            // Loose jaw: it rattles while walking and clacks when it attacks.
            float rattle = Mth.abs(Mth.sin(swing * 1.3F)) * Math.min(amount, 1);
            float clack = entity.isAggressive() ? Mth.abs(Mth.sin(age * 0.6F)) * 0.35F : 0;
            bJaw.xRot = 0.05F + rattle * 0.18F + clack + Mth.sin(age * 0.07F) * 0.03F;
            // A slight hunch, swaying with the step.
            bChest.xRot = 0.06F + Mth.cos(swing * 0.6662F * 2) * 0.03F * amount;
            if (gun) bChest.xRot -= 0.08F * entity.gunRecoil(age); // the kick rocks him back
        }

        /**
         * The M16 poses on the vanilla arm parts (copied to the bones next). Drawing: the right hand reaches back over
         * the shoulder for it, then both arms come round and out in front; aiming: both arms out (crossbow hold);
         * each shot kicks the arms up a little.
         */
        private boolean gunPose(SmartSkeleton entity, float age) {
            if (!entity.isTamed() || entity.gunState() == SmartSkeleton.GUN_SLUNG) return false;
            float restRX = rightArm.xRot, restRY = rightArm.yRot, restRZ = rightArm.zRot, restLX = leftArm.xRot, restLY = leftArm.yRot, restLZ = leftArm.zRot;
            net.minecraft.client.model.AnimationUtils.animateCrossbowHold(rightArm, leftArm, head, true);
            float aimRX = rightArm.xRot, aimRY = rightArm.yRot, aimLX = leftArm.xRot, aimLY = leftArm.yRot;
            float d = entity.gunDraw(age);
            if (d < .45F) {
                float k = smooth(d / .45F);                 // reach over the right shoulder
                rightArm.setRotation(Mth.lerp(k, restRX, -2.9F), Mth.lerp(k, restRY, .25F), Mth.lerp(k, restRZ, -.15F));
                leftArm.setRotation(restLX, restLY, restLZ);
            } else if (d < 1) {
                float k = smooth((d - .45F) / .55F);         // bring it round and out
                rightArm.setRotation(Mth.lerp(k, -2.9F, aimRX), Mth.lerp(k, .25F, aimRY), Mth.lerp(k, -.15F, 0));
                leftArm.setRotation(Mth.lerp(k, restLX, aimLX), Mth.lerp(k, restLY, aimLY), Mth.lerp(k, restLZ, 0));
            } else {
                rightArm.zRot = leftArm.zRot = 0;
                float kick = entity.gunRecoil(age) * .22F;
                rightArm.xRot -= kick; leftArm.xRot -= kick;
            }
            return true;
        }
        private static float smooth(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
        void toRightHand(PoseStack pose) { for (ModelPart part : handR) part.translateAndRotate(pose); }
        void toChest(PoseStack pose) { for (ModelPart part : chestChain) part.translateAndRotate(pose); }

        @Override public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
            skeleton.render(pose, out, light, overlay, r, g, b, a);
        }

        /** Held items (the bow) follow the forearm; ItemInHandLayer expects the vanilla arm pivot, 4 px above the elbow. */
        @Override public void translateToHand(HumanoidArm arm, PoseStack pose) {
            for (ModelPart part : arm == HumanoidArm.RIGHT ? handR : handL) part.translateAndRotate(pose);
            pose.translate(0, -4 / 16F, 0);
        }
    }
}

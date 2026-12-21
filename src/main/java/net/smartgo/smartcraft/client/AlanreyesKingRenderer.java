package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.AlanreyesBalance;
import net.smartgo.smartcraft.entity.AlanreyesKing;

/**
 * Alanreyes, rey de la Sapofuerte: the user's caterpillar (textures/models/Alan_Reyes.bbmodel, the same layer as
 * AlanreyesRenderer) four times bigger, with procedural poses for the throne fight: rising and rearing, the charge
 * (stretched out, legs racing), dazed after hitting a wall, aiming his silk, spitting eggs and casting a copied ability.
 */
public final class AlanreyesKingRenderer extends MobRenderer<AlanreyesKing, AlanreyesKingRenderer.Model> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/alanreyes.png");

    public AlanreyesKingRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(AlanreyesRenderer.LAYER)), 0.5F * AlanreyesBalance.KING_SCALE);
    }
    @Override public ResourceLocation getTextureLocation(AlanreyesKing king) { return TEXTURE; }
    @Override protected void scale(AlanreyesKing king, PoseStack pose, float partialTick) {
        float s = AlanreyesBalance.KING_SCALE * king.growth(partialTick);
        pose.scale(s, s, s);
        // Knocked out: rolled onto his side (and back up while rising). Crouching before a leap: squashed; in the air: stretched.
        float age = king.tickCount + partialTick;
        switch (king.pose()) {
            case AlanreyesKing.KNOCKED -> { pose.translate(-0.35F, 0, 0); pose.mulPose(Axis.ZP.rotationDegrees(80 + Mth.sin(age * 0.15F) * 2)); }
            case AlanreyesKing.RISING -> {
                float k = 1 - Math.min(1, (king.poseTime() + partialTick) / AlanreyesBalance.RISE_TICKS);
                pose.translate(-0.35F * k, 0, 0); pose.mulPose(Axis.ZP.rotationDegrees(80 * k * k));
            }
            case AlanreyesKing.CROUCHING -> { float k = Math.min(1, (king.poseTime() + partialTick) / AlanreyesBalance.SLAM_PREP); pose.scale(1 + .12F * k, 1 - .25F * k, 1 + .12F * k); }
            case AlanreyesKing.LEAPING -> pose.scale(.92F, 1.15F, .92F);
            default -> {}
        }
    }

    static final class Model extends HierarchicalModel<AlanreyesKing> {
        private final ModelPart mesh, body, mid, upper, neck, head, browR, browL;
        private final ModelPart[] legsR = new ModelPart[3], legsL = new ModelPart[3], tail = new ModelPart[4];
        Model(ModelPart mesh) {
            this.mesh = mesh;
            ModelPart root = mesh.getChild("root");
            body = root.getChild("body_base");
            mid = body.getChild("body_mid"); upper = mid.getChild("body_upper"); neck = upper.getChild("neck"); head = neck.getChild("head");
            browR = head.getChild("brow_right"); browL = head.getChild("brow_left");
            legsR[0] = mid.getChild("leg_right_1"); legsL[0] = mid.getChild("leg_left_1");
            legsR[1] = upper.getChild("leg_right_2"); legsL[1] = upper.getChild("leg_left_2");
            legsR[2] = head.getChild("leg_right_3"); legsL[2] = head.getChild("leg_left_3");
            tail[0] = body.getChild("tail_1");
            for (int i = 1; i < 4; i++) tail[i] = tail[i - 1].getChild("tail_" + (i + 1));
        }
        @Override public ModelPart root() { return mesh; }

        @Override public void setupAnim(AlanreyesKing king, float swing, float amount, float age, float yaw, float pitch) {
            root().getAllParts().forEach(ModelPart::resetPose);
            float move = Math.min(amount * 2.5F, 1);
            head.yRot = Mth.clamp(yaw, -50, 50) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -30, 30) * Mth.DEG_TO_RAD;
            for (int i = 0; i < 4; i++) tail[i].yRot = Mth.sin(swing * 0.9F - i * 0.8F) * 0.35F * move + Mth.sin(age * 0.06F - i * 0.7F) * 0.08F;
            mid.zRot = Mth.sin(swing * 0.9F) * 0.06F * move;
            upper.zRot = -Mth.sin(swing * 0.9F - 0.8F) * 0.06F * move;
            upper.xRot = Mth.sin(age * 0.05F) * 0.025F;
            for (int i = 0; i < 3; i++) {
                float paddle = Mth.sin(swing * 1.4F + i * 1.2F) * 0.6F * move + Mth.sin(age * 0.1F + i) * 0.06F;
                legsR[i].xRot = paddle; legsL[i].xRot = -paddle;
            }
            float frown = 0.3F;
            switch (king.pose()) {
                case AlanreyesKing.INTRO, AlanreyesKing.REARING -> {
                    // Up and back, looking down on them, legs flailing.
                    mid.xRot = 0.18F; upper.xRot = 0.4F; head.xRot -= 0.5F;
                    for (int i = 0; i < 3; i++) {
                        float flail = Mth.sin(age * 1.6F + i * 1.3F) * 0.5F;
                        legsR[i].xRot = -1.1F + flail; legsL[i].xRot = -1.1F - flail;
                    }
                    frown = 0.45F;
                }
                case AlanreyesKing.CHARGING -> {
                    // Stretched out forward, legs racing, tail straight.
                    mid.xRot = -0.5F; upper.xRot = -0.35F; head.xRot += 0.25F;
                    for (int i = 0; i < 3; i++) {
                        float race = Mth.sin(age * 2.4F + i * 1.1F) * 0.9F;
                        legsR[i].xRot = -0.9F + race; legsL[i].xRot = -0.9F - race;
                    }
                    for (int i = 0; i < 4; i++) tail[i].yRot *= 0.2F;
                    frown = 0.45F;
                }
                case AlanreyesKing.STUNNED -> {
                    // Dazed: slumped, head lolling in circles, legs limp.
                    mid.xRot = -0.2F; upper.xRot = -0.25F;
                    head.zRot = Mth.sin(age * 0.35F) * 0.3F; head.xRot = 0.3F + Mth.cos(age * 0.35F) * 0.15F;
                    for (int i = 0; i < 3; i++) { legsR[i].xRot = 0.4F; legsL[i].xRot = 0.4F; }
                    frown = -0.1F;
                }
                case AlanreyesKing.AIMING -> {
                    // Leaning in towards the spot, still, legs drawn in.
                    mid.xRot = -0.15F; upper.xRot = -0.2F;
                    for (int i = 0; i < 3; i++) { legsR[i].xRot = -0.6F; legsL[i].xRot = -0.6F; }
                    frown = 0.5F;
                }
                case AlanreyesKing.SPITTING -> {
                    // Gulps back, then thrusts the head forward.
                    float k = Mth.sin(age * 0.5F);
                    upper.xRot = 0.25F * k; head.xRot += 0.4F * k;
                    frown = 0.35F;
                }
                case AlanreyesKing.CASTING -> {
                    // Reared up with every leg spread, trembling: copying somebody.
                    mid.xRot = 0.1F; upper.xRot = 0.3F; head.xRot -= 0.3F;
                    float shake = Mth.sin(age * 2.9F) * 0.05F;
                    for (int i = 0; i < 3; i++) { legsR[i].zRot = -0.9F + shake; legsL[i].zRot = 0.9F - shake; legsR[i].xRot = -0.5F; legsL[i].xRot = -0.5F; }
                    frown = 0.5F;
                }
                case AlanreyesKing.BEAMING, AlanreyesKing.FIRING -> {
                    // Head thrown up and forward, mouth to the target, legs braced and trembling.
                    mid.xRot = 0.15F; upper.xRot = 0.35F;
                    float shake = king.pose() == AlanreyesKing.FIRING ? Mth.sin(age * 4F) * 0.08F : Mth.sin(age * 2.5F) * 0.03F;
                    head.xRot += -0.15F + shake; head.zRot = shake;
                    for (int i = 0; i < 3; i++) { legsR[i].xRot = 0.5F; legsL[i].xRot = 0.5F; legsR[i].zRot = -0.5F; legsL[i].zRot = 0.5F; }
                    frown = 0.6F;
                }
                case AlanreyesKing.KNOCKED, AlanreyesKing.RISING -> {
                    // Out cold: limp, legs twitching, head hanging.
                    mid.xRot = 0; upper.xRot = 0; head.xRot = 0.35F; head.yRot = 0;
                    for (int i = 0; i < 3; i++) { float tw = Mth.sin(age * 0.7F + i * 2) > 0.85F ? 0.3F : 0; legsR[i].xRot = 0.7F + tw; legsL[i].xRot = 0.7F - tw; }
                    for (int i = 0; i < 4; i++) tail[i].yRot = 0.05F * i;
                    frown = -0.25F;
                }
                case AlanreyesKing.CROUCHING -> {
                    // Gathering himself: low, legs folded under, tail coiled.
                    mid.xRot = -0.25F; upper.xRot = -0.2F; head.xRot += 0.2F;
                    for (int i = 0; i < 3; i++) { legsR[i].xRot = 1.0F; legsL[i].xRot = 1.0F; }
                    for (int i = 0; i < 4; i++) tail[i].yRot = 0.3F;
                    frown = 0.55F;
                }
                case AlanreyesKing.LEAPING -> {
                    // In the air: legs spread out, tail streaming back.
                    mid.xRot = 0.1F; upper.xRot = 0.15F;
                    for (int i = 0; i < 3; i++) { legsR[i].zRot = -1.0F; legsL[i].zRot = 1.0F; legsR[i].xRot = -0.3F; legsL[i].xRot = -0.3F; }
                    for (int i = 0; i < 4; i++) tail[i].yRot = 0;
                    frown = 0.5F;
                }
                default -> {}
            }
            browR.zRot = frown; browL.zRot = -frown;
        }
    }
}

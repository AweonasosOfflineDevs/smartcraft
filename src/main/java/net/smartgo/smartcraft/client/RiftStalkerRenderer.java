package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.RiftStalker;

/** The Rift stalker: no legs, long arms, a crack for a face and pieces of stone turning about it. Textures: tools/containment-textures.cjs. */
public final class RiftStalkerRenderer extends MobRenderer<RiftStalker, RiftStalkerRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "rift_stalker"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/rift_stalker.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/rift_stalker_glow.png"));

    public RiftStalkerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.4F);
        addLayer(new EyesLayer<>(this) { @Override public RenderType renderType() { return GLOW; } });
    }
    @Override public ResourceLocation getTextureLocation(RiftStalker stalker) { return TEXTURE; }
    @Override protected void scale(RiftStalker stalker, PoseStack pose, float partialTick) { float fold = stalker.folded(partialTick), thin = 1 - fold * 0.92F; pose.scale(1.05F * thin, 1.05F * (1 + fold * 0.35F), 1.05F * thin); }

    public static LayerDefinition body() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 16).addBox(-4, 0, -2.5F, 8, 12, 5), PartPose.offset(0, -5, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.offset(0, 0, 0));
        body.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(0, 33).addBox(-4, 0, -2, 8, 9, 4, new net.minecraft.client.model.geom.builders.CubeDeformation(0.3F)), PartPose.offset(0, 11, 0))
                .addOrReplaceChild("tail", CubeListBuilder.create().texOffs(24, 35).addBox(-2, 0, -1.5F, 4, 9, 3), PartPose.offset(0, 7, 0));
        for (int side : new int[]{-1, 1}) {
            body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", CubeListBuilder.create().mirror(side > 0).texOffs(40, 24).addBox(side < 0 ? -4 : -1, -2, -3, 5, 3, 6)
                    .texOffs(28, 16).addBox(side < 0 ? -3 : 0, 1, -1.5F, 3, 16, 3), PartPose.offset(side * 4.5F, 2, 0));
        }
        for (int i = 0; i < 4; i++) { mesh.getRoot().addOrReplaceChild("shard" + i, CubeListBuilder.create().texOffs(40, 16).addBox(-1.5F, -3, -1, 3, 6, 2), PartPose.ZERO); }
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static final class Model extends HierarchicalModel<RiftStalker> {
        private final ModelPart root, body, head, rightArm, leftArm, skirt, tail;
        private final ModelPart[] shards = new ModelPart[4];
        Model(ModelPart root) {
            this.root = root; body = root.getChild("body"); head = body.getChild("head"); rightArm = body.getChild("right_arm"); leftArm = body.getChild("left_arm");
            skirt = body.getChild("skirt"); tail = skirt.getChild("tail");
            for (int i = 0; i < 4; i++) { shards[i] = root.getChild("shard" + i); }
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(RiftStalker stalker, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            amount = Math.min(amount, 1);
            float sway = Mth.sin(age * 0.09F);
            head.yRot = Mth.clamp(yaw, -60, 60) * Mth.DEG_TO_RAD; head.xRot = pitch * Mth.DEG_TO_RAD; head.zRot = Mth.sin(age * 0.05F) * 0.12F;
            body.y += sway * 1.2F; body.xRot = 0.08F + amount * 0.35F;
            skirt.xRot = 0.1F + amount * 0.3F + sway * 0.05F; tail.xRot = 0.15F + amount * 0.4F + Mth.sin(age * 0.09F - 0.8F) * 0.15F;
            rightArm.xRot = -0.25F - amount * 0.5F + sway * 0.08F; leftArm.xRot = -0.25F - amount * 0.5F - sway * 0.08F;
            rightArm.zRot = 0.12F; leftArm.zRot = -0.12F;
            if (attackTime > 0) { float blow = Mth.sin(Mth.sqrt(attackTime) * Mth.PI) * 1.7F; rightArm.xRot -= blow; leftArm.xRot -= blow; }
            for (int i = 0; i < 4; i++) {
                float turn = age * 0.06F + i * Mth.HALF_PI;
                shards[i].setPos(Mth.cos(turn) * 11, 2 + i * 3 + Mth.sin(age * 0.07F + i * 2) * 2, Mth.sin(turn) * 11);
                shards[i].yRot = -turn; shards[i].zRot = Mth.sin(age * 0.05F + i) * 0.6F;
            }
        }
    }
}

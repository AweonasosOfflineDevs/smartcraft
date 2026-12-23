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
import net.smartgo.smartcraft.entity.SmartCommander;

/** The Smart commander: black armour with red light in it, a crest, a cape and a lance. Textures: tools/command-textures.cjs. */
public final class SmartCommanderRenderer extends MobRenderer<SmartCommander, SmartCommanderRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "smart_commander"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/smart_commander.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/smart_commander_glow.png"));
    private static final float SIZE = 1.5F;

    public SmartCommanderRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.9F);
        addLayer(new EyesLayer<>(this) { @Override public RenderType renderType() { return GLOW; } });
    }
    @Override public ResourceLocation getTextureLocation(SmartCommander commander) { return TEXTURE; }
    @Override protected void scale(SmartCommander commander, PoseStack pose, float partialTick) { pose.scale(SIZE, SIZE, SIZE); }

    public static LayerDefinition body() {
        var mesh = new MeshDefinition();
        // Its feet are at 24 and the waist at 12, as a player's; the crest goes up to -13.
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 18).addBox(-5, -13, -3, 10, 13, 6).texOffs(32, 18).addBox(-5.5F, -13.5F, -3.8F, 11, 7, 1).texOffs(32, 26).addBox(-5.5F, -2, -3.5F, 11, 3, 7), PartPose.offset(0, 12, 0));
        var head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8).texOffs(32, 0).addBox(-1, -13, -3, 2, 5, 9).texOffs(54, 0).addBox(-5, -10, -1, 1, 6, 2).texOffs(54, 0).addBox(4, -10, -1, 1, 6, 2), PartPose.offset(0, -13, 0));
        body.addOrReplaceChild("cape", CubeListBuilder.create().texOffs(0, 64).addBox(-6, 0, 0, 12, 22, 1), PartPose.offset(0, -12, 3.2F));
        for (int side : new int[]{-1, 1}) {
            var arm = body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", CubeListBuilder.create().mirror(side > 0).texOffs(0, 38).addBox(-2, -2, -2, 4, 14, 4).texOffs(18, 38).addBox(side < 0 ? -4 : -2, -4, -3, 6, 5, 6).texOffs(42, 38).addBox(-2.5F, 6, -2.5F, 5, 5, 5), PartPose.offset(side * 7, -10, 0));
            if (side < 0) { arm.addOrReplaceChild("lance", CubeListBuilder.create().texOffs(68, 0).addBox(-0.5F, -20, -0.5F, 1, 36, 1).texOffs(74, 0).addBox(-1.5F, -30, -0.5F, 3, 10, 1).texOffs(74, 12).addBox(-2.5F, -21, -1, 5, 2, 2), PartPose.offset(0, 10, 0)); }
            mesh.getRoot().addOrReplaceChild(side < 0 ? "right_leg" : "left_leg", CubeListBuilder.create().mirror(side > 0).texOffs(64, 40).addBox(-2, 0, -2, 4, 12, 4).texOffs(80, 40).addBox(-2.5F, 5, -2.8F, 5, 7, 5), PartPose.offset(side * 2.6F, 12, 0));
        }
        return LayerDefinition.create(mesh, 104, 88);
    }

    public static final class Model extends HierarchicalModel<SmartCommander> {
        private final ModelPart root, body, head, cape, rightArm, leftArm, lance, rightLeg, leftLeg;
        Model(ModelPart root) {
            this.root = root; body = root.getChild("body"); head = body.getChild("head"); cape = body.getChild("cape"); rightArm = body.getChild("right_arm"); leftArm = body.getChild("left_arm"); lance = rightArm.getChild("lance");
            rightLeg = root.getChild("right_leg"); leftLeg = root.getChild("left_leg");
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(SmartCommander commander, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            amount = Math.min(amount, 1);
            float step = Mth.cos(swing * 0.55F), up = commander.raised(age - commander.tickCount), breath = Mth.sin(age * 0.07F);
            head.yRot = Mth.clamp(yaw, -60, 60) * Mth.DEG_TO_RAD; head.xRot = pitch * Mth.DEG_TO_RAD;
            rightLeg.xRot = step * 0.9F * amount; leftLeg.xRot = -step * 0.9F * amount;
            leftArm.xRot = step * 0.7F * amount; leftArm.zRot = -0.12F - breath * 0.02F;
            // At rest the lance stands by its side.
            rightArm.xRot = -0.35F - step * 0.25F * amount; rightArm.zRot = 0.16F + breath * 0.02F; lance.xRot = 0.35F + step * 0.25F * amount;
            cape.xRot = 0.1F + amount * 0.55F + breath * 0.03F;
            body.xRot = amount * 0.06F;
            switch (commander.order()) {
                case SmartCommander.BEAM -> { rightArm.xRot = Mth.lerp(up, rightArm.xRot, -1.5F); lance.xRot = Mth.lerp(up, lance.xRot, 1.45F); leftArm.xRot = Mth.lerp(up, leftArm.xRot, -1.2F); leftArm.yRot = up * 0.6F; body.xRot += up * 0.12F; cape.xRot += up * 0.5F; }
                case SmartCommander.BOMBARD, SmartCommander.CALL -> { rightArm.xRot = Mth.lerp(up, rightArm.xRot, -2.9F); lance.xRot = Mth.lerp(up, lance.xRot, 2.9F - 3.05F); leftArm.zRot -= up * 0.9F; head.xRot -= up * 0.3F; }
                case SmartCommander.SHIELD -> { rightArm.xRot = Mth.lerp(up, rightArm.xRot, -0.9F); rightArm.yRot = -up * 0.6F; lance.xRot = Mth.lerp(up, lance.xRot, 0.9F); leftArm.xRot = Mth.lerp(up, leftArm.xRot, -0.9F); leftArm.yRot = up * 0.6F; head.xRot += up * 0.35F; body.xRot += up * 0.15F; }
                default -> {}
            }
            if (attackTime > 0) { float blow = Mth.sin(Mth.sqrt(attackTime) * Mth.PI); rightArm.xRot -= blow * 1.3F; lance.xRot += blow * 1.5F; body.yRot = blow * 0.4F; }
        }
    }
}

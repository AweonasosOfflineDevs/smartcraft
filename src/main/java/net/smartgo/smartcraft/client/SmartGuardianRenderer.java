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
import net.smartgo.smartcraft.entity.SmartGuardian;

/** The Smart guardian: a stocky machine with a visor, a burning core in its chest and two chimneys. Textures: tools/factory-textures.cjs. */
public final class SmartGuardianRenderer extends MobRenderer<SmartGuardian, SmartGuardianRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "smart_guardian"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/smart_guardian.png"),
            HEAVY = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/smart_guardian_heavy.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/smart_guardian_glow.png"));

    public SmartGuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.6F);
        addLayer(new EyesLayer<>(this) { @Override public RenderType renderType() { return GLOW; } });
    }
    @Override public ResourceLocation getTextureLocation(SmartGuardian guardian) { return guardian.heavy() ? HEAVY : TEXTURE; }
    @Override protected void scale(SmartGuardian guardian, PoseStack pose, float partialTick) { float size = 1.12F * (guardian.heavy() ? SmartGuardian.HEAVY_SCALE : 1); pose.scale(size, size, size); }

    public static LayerDefinition body() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 15).addBox(-6, -11, -3.5F, 12, 11, 7)
                .texOffs(32, 0).addBox(-3, -9, -4.5F, 6, 5, 1).texOffs(46, 0).addBox(-5, -15, 3, 2, 7, 2).texOffs(46, 0).addBox(3, -15, 3, 2, 7, 2), PartPose.offset(0, 14, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -7, -4, 8, 7, 8), PartPose.offset(0, -11, 0));
        for (int side : new int[]{-1, 1}) {
            body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", CubeListBuilder.create().mirror(side > 0).texOffs(0, 33).addBox(side < 0 ? -5 : -1, -2, -3.5F, 6, 5, 7)
                    .texOffs(38, 15).addBox(side < 0 ? -4 : 0, 3, -2.5F, 4, 11, 5), PartPose.offset(side * 7, -9, 0));
            mesh.getRoot().addOrReplaceChild(side < 0 ? "right_leg" : "left_leg", CubeListBuilder.create().mirror(side > 0).texOffs(26, 35).addBox(-2.5F, 0, -2.5F, 5, 10, 5), PartPose.offset(side * 3.2F, 14, 0));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    public static final class Model extends HierarchicalModel<SmartGuardian> {
        private final ModelPart root, body, head, rightArm, leftArm, rightLeg, leftLeg;
        private float raise;
        Model(ModelPart root) {
            this.root = root; body = root.getChild("body"); head = body.getChild("head"); rightArm = body.getChild("right_arm"); leftArm = body.getChild("left_arm");
            rightLeg = root.getChild("right_leg"); leftLeg = root.getChild("left_leg");
        }
        @Override public ModelPart root() { return root; }
        @Override public void prepareMobModel(SmartGuardian guardian, float swing, float amount, float partialTick) { raise = guardian.arms(partialTick); }
        @Override public void setupAnim(SmartGuardian guardian, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            amount = Math.min(amount, 1);
            head.yRot = Mth.clamp(yaw, -50, 50) * Mth.DEG_TO_RAD; head.xRot = pitch * Mth.DEG_TO_RAD;
            float step = Mth.cos(swing * 0.75F);
            rightLeg.xRot = step * 0.9F * amount; leftLeg.xRot = -step * 0.9F * amount;
            body.y += Math.abs(step) * -0.6F * amount; body.zRot = step * 0.05F * amount;
            rightArm.xRot = -step * 0.6F * amount; leftArm.xRot = step * 0.6F * amount;
            rightArm.zRot = 0.06F + Mth.sin(age * 0.08F) * 0.02F; leftArm.zRot = -rightArm.zRot;
            if (attackTime > 0) { float blow = Mth.sin(Mth.sqrt(attackTime) * Mth.PI); rightArm.xRot -= blow * 1.9F; body.yRot = blow * 0.35F; }
            rightArm.xRot = Mth.lerp(raise, rightArm.xRot, -2.9F); leftArm.xRot = Mth.lerp(raise, leftArm.xRot, -2.9F);
            body.xRot = raise * -0.18F;
        }
    }
}

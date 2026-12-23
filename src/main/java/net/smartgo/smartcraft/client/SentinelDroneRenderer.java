package net.smartgo.smartcraft.client;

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
import net.smartgo.smartcraft.entity.SentinelDrone;

/** The sentinel drone: a small armoured cube with one big eye, a rotor on each side and an antenna. Textures: tools/command-textures.cjs. */
public final class SentinelDroneRenderer extends MobRenderer<SentinelDrone, SentinelDroneRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "sentinel_drone"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/sentinel_drone.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/sentinel_drone_glow.png"));

    public SentinelDroneRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.35F);
        addLayer(new EyesLayer<>(this) { @Override public RenderType renderType() { return GLOW; } });
    }
    @Override public ResourceLocation getTextureLocation(SentinelDrone drone) { return TEXTURE; }

    public static LayerDefinition body() {
        var mesh = new MeshDefinition();
        var body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -4, -4, 8, 8, 8).texOffs(32, 0).addBox(-2.5F, -2.5F, -5, 5, 5, 1)
                .texOffs(44, 0).addBox(-0.5F, -8, 1, 1, 4, 1).texOffs(32, 6).addBox(-3, 4, -3, 6, 2, 6), PartPose.offset(0, 18, 0));
        for (int side : new int[]{-1, 1}) {
            body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", CubeListBuilder.create().texOffs(0, 16).addBox(side < 0 ? -4 : 0, -1, -1, 4, 2, 2), PartPose.offset(side * 4, -2, 0))
                    .addOrReplaceChild("rotor", CubeListBuilder.create().texOffs(0, 20).addBox(-4, -0.5F, -1, 8, 1, 2).texOffs(20, 20).addBox(-1, -1, -1, 2, 2, 2), PartPose.offset(side * 4, -2, 0));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    public static final class Model extends HierarchicalModel<SentinelDrone> {
        private final ModelPart root, body, right, left;
        Model(ModelPart root) { this.root = root; body = root.getChild("body"); right = body.getChild("right_arm").getChild("rotor"); left = body.getChild("left_arm").getChild("rotor"); }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(SentinelDrone drone, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            body.y += Mth.sin(age * 0.12F) * 0.8F;
            body.yRot = yaw * Mth.DEG_TO_RAD; body.xRot = pitch * Mth.DEG_TO_RAD + Math.min(amount, 1) * 0.25F;
            body.zRot = drone.aiming() ? Mth.sin(age * 2.4F) * 0.04F : Mth.sin(age * 0.07F) * 0.06F;
            right.yRot = age * 1.3F; left.yRot = -age * 1.3F;
        }
    }
}

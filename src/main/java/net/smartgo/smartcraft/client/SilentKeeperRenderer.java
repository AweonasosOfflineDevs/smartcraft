package net.smartgo.smartcraft.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.SilentKeeper;

/** The keeper of silence: a tall robe, a hood, a golden blindfold, a book in one hand and a candle in the other. Textures: tools/archive-textures.cjs. */
public final class SilentKeeperRenderer extends MobRenderer<SilentKeeper, SilentKeeperRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "silent_keeper"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/silent_keeper.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/silent_keeper_glow.png"));

    public SilentKeeperRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 0.5F);
        addLayer(new EyesLayer<>(this) { @Override public RenderType renderType() { return GLOW; } });
    }
    @Override public ResourceLocation getTextureLocation(SilentKeeper keeper) { return TEXTURE; }

    public static LayerDefinition body() {
        var mesh = new MeshDefinition();
        // Its feet are at 24: 42 pixels from there to the top of the hood.
        var robe = mesh.getRoot().addOrReplaceChild("robe", CubeListBuilder.create().texOffs(0, 32).addBox(-5, 0, -4, 10, 20, 8), PartPose.offset(0, 4, 0));
        var body = robe.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 16).addBox(-4.5F, -11, -2.5F, 9, 11, 5).texOffs(28, 16).addBox(-6, -12, -3.5F, 12, 4, 7), PartPose.offset(0, 0, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8).texOffs(32, 0).addBox(-4, -8, -4, 8, 8, 8, new CubeDeformation(0.6F)), PartPose.offset(0, -11.5F, 0));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(36, 27).addBox(-3, -2, -2, 4, 15, 4), PartPose.offset(-6, -9, 0))
                .addOrReplaceChild("candle", CubeListBuilder.create().texOffs(52, 27).addBox(-1, -6, -1, 2, 6, 2).texOffs(52, 35).addBox(-0.5F, -8.5F, -0.5F, 1, 3, 1), PartPose.offset(-1, 13, -2));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(36, 27).addBox(-1, -2, -2, 4, 15, 4), PartPose.offset(6, -9, 0))
                .addOrReplaceChild("book", CubeListBuilder.create().texOffs(36, 48).addBox(-4, -1, -5, 8, 2, 10), PartPose.offset(1, 13, -2));
        return LayerDefinition.create(mesh, 80, 64);
    }

    public static final class Model extends HierarchicalModel<SilentKeeper> {
        private final ModelPart root, robe, body, head, rightArm, leftArm, candle, book;
        Model(ModelPart root) {
            this.root = root; robe = root.getChild("robe"); body = robe.getChild("body"); head = body.getChild("head"); rightArm = body.getChild("right_arm"); leftArm = body.getChild("left_arm");
            candle = rightArm.getChild("candle"); book = leftArm.getChild("book");
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(SilentKeeper keeper, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            amount = Math.min(amount, 1);
            float up = keeper.raised(age - keeper.tickCount), sway = Mth.sin(age * 0.06F), step = Mth.cos(swing * 0.6662F);
            // Listening, it turns an ear.
            float ear = up > 0.05F && up < 0.6F ? 1 : 0;
            head.yRot = Mth.clamp(yaw, -60, 60) * Mth.DEG_TO_RAD + ear * 0.35F; head.xRot = pitch * Mth.DEG_TO_RAD * 0.5F + 0.12F - up * 0.2F; head.zRot = ear * 0.4F + sway * 0.03F;
            robe.xRot = amount * 0.12F; robe.zRot = step * amount * 0.05F; body.xRot = amount * 0.1F + up * 0.18F;
            rightArm.xRot = -1.15F + sway * 0.05F - up * 0.9F; rightArm.yRot = -0.2F; rightArm.zRot = 0.08F;
            leftArm.xRot = -0.95F - sway * 0.05F - up * 1.35F; leftArm.yRot = 0.25F * (1 - up); leftArm.zRot = -0.08F;
            candle.xRot = -rightArm.xRot - body.xRot - robe.xRot; book.xRot = -leftArm.xRot * (1 - up) - 0.2F;
            if (attackTime > 0) { float blow = Mth.sin(Mth.sqrt(attackTime) * Mth.PI) * 1.8F; leftArm.xRot += blow; rightArm.xRot += blow * 0.5F; }
        }
    }
}

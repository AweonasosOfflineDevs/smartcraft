package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.HeadCrawler;

/**
 * A dead player's head (their skin, hat layer included) on eight spider legs. The legs scuttle; on someone's face they
 * curl round it and twitch.
 */
public final class HeadCrawlerRenderer extends MobRenderer<HeadCrawler, HeadCrawlerRenderer.HeadModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "head_crawler"), "main");
    public static final ModelLayerLocation LEGS = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "head_crawler"), "legs");
    private static final ResourceLocation SPIDER = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/spider/spider.png");

    public HeadCrawlerRenderer(EntityRendererProvider.Context context) {
        super(context, new HeadModel(context.bakeLayer(LAYER)), 0.3F);
        addLayer(new LegsLayer(this, new LegsModel(context.bakeLayer(LEGS))));
    }

    /** The head: 8×8×8 with the hat layer, from the player skin (64×64). */
    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var head = mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4F, -8F, -4F, 8F, 8F, 8F)
                .texOffs(32, 0).addBox(-4F, -8F, -4F, 8F, 8F, 8F, new CubeDeformation(0.5F)), PartPose.offset(0, 21, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }
    /** Eight legs from the spider texture (64×32), four a side. */
    public static LayerDefinition legs() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (int i = 0; i < 4; i++) {
            float z = -2.25F + i * 1.5F;
            root.addOrReplaceChild("right_" + i, CubeListBuilder.create().texOffs(18, 0).addBox(-1F, -0.75F, -0.75F, 10F, 1.5F, 1.5F), PartPose.offset(3F, 19, z));
            root.addOrReplaceChild("left_" + i, CubeListBuilder.create().texOffs(18, 0).addBox(-9F, -0.75F, -0.75F, 10F, 1.5F, 1.5F), PartPose.offset(-3F, 19, z));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override public ResourceLocation getTextureLocation(HeadCrawler crawler) {
        var id = crawler.face();
        if (id.isEmpty()) return DefaultPlayerSkin.getDefaultSkin();
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id.get());
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id.get());
    }

    public static final class HeadModel extends HierarchicalModel<HeadCrawler> {
        private final ModelPart root, head;
        HeadModel(ModelPart root) { this.root = root; head = root.getChild("head"); }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(HeadCrawler crawler, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            head.yRot = Mth.clamp(yaw, -40, 40) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -25, 25) * Mth.DEG_TO_RAD;
            // Bobbing as it scuttles; a hungry shiver on a face.
            head.y += Math.abs(Mth.sin(swing * 1.3F)) * -1.2F * Math.min(amount, 1);
            if (crawler.isPassenger()) { head.zRot = Mth.sin(age * 2.1F) * 0.06F; head.xRot = Mth.sin(age * 1.7F) * 0.05F; }
        }
    }

    static final class LegsModel extends HierarchicalModel<HeadCrawler> {
        private final ModelPart root;
        private final ModelPart[] right = new ModelPart[4], left = new ModelPart[4];
        LegsModel(ModelPart root) {
            this.root = root;
            for (int i = 0; i < 4; i++) { right[i] = root.getChild("right_" + i); left[i] = root.getChild("left_" + i); }
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(HeadCrawler crawler, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            boolean clinging = crawler.isPassenger();
            for (int i = 0; i < 4; i++) {
                float spread = (i - 1.5F) * 0.45F;
                float step = Mth.cos(swing * 1.33F + i * Mth.PI / 2) * 0.4F * Math.min(amount, 1);
                float lift = Math.abs(Mth.sin(swing * 0.67F + i * Mth.PI / 2)) * 0.4F * Math.min(amount, 1);
                // Standing: down and out like a spider. Clinging: curled forward round the face, twitching.
                float down = clinging ? 1.25F + Mth.sin(age * 2.5F + i) * 0.12F : 0.55F - lift;
                float yRot = clinging ? spread * 0.6F - 0.5F : spread + step;
                right[i].zRot = down; right[i].yRot = -yRot;
                left[i].zRot = -down; left[i].yRot = yRot;
            }
        }
    }

    static final class LegsLayer extends RenderLayer<HeadCrawler, HeadModel> {
        private final LegsModel legs;
        LegsLayer(RenderLayerParent<HeadCrawler, HeadModel> parent, LegsModel legs) { super(parent); this.legs = legs; }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, HeadCrawler crawler, float swing, float amount,
                                     float partialTick, float age, float yaw, float pitch) {
            legs.setupAnim(crawler, swing, amount, age, yaw, pitch);
            legs.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(SPIDER)), light,
                    LivingEntityRenderer.getOverlayCoords(crawler, 0), 1, 1, 1, 1);
        }
    }
}

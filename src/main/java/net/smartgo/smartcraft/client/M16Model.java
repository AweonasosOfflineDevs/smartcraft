package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;

/**
 * The tame DavidSleepo's M16, built from boxes. Its frame: +Y is where the barrel points, -Z is up (carry handle) and the
 * origin is the pistol grip, where the hand closes. The texture (textures/entity/m16.png) is a pale grain; every part is
 * tinted when drawn: black receiver, dark-grey furniture, steel barrel, grey magazine.
 */
public final class M16Model {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "m16"), "main");
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/m16.png");
    private static final String[] BLACK = {"receiver", "carry_handle", "rear_sight", "front_sight", "front_sight_post", "flash_hider", "trigger_guard"};
    private static final String[] FURNITURE = {"stock", "butt", "grip", "handguard"};
    private final ModelPart root;

    public M16Model(ModelPart root) { this.root = root; }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        box(r, "receiver", -.75F, -2.5F, -3.5F, 1.5F, 5.5F, 2.5F);
        box(r, "carry_handle", -.5F, -1.6F, -4.5F, 1F, 3.6F, .6F);
        box(r, "rear_sight", -.5F, -1.6F, -4.9F, 1F, .8F, .5F);
        box(r, "stock", -.7F, -8.6F, -3.4F, 1.4F, 6.2F, 2.6F);
        box(r, "butt", -.75F, -8.9F, -3.5F, 1.5F, .5F, 3.1F);
        box(r, "grip", -.6F, -1.3F, -1F, 1.2F, 1.3F, 2.8F);
        box(r, "trigger_guard", -.35F, 0F, -1F, .7F, 1.4F, .9F);
        r.addOrReplaceChild("magazine", CubeListBuilder.create().texOffs(0, 0).addBox(-.6F, 0F, 0F, 1.2F, 1.6F, 3.8F),
                PartPose.offsetAndRotation(0, .9F, -1F, .25F, 0, 0)); // a slight forward curve
        box(r, "handguard", -.95F, 3F, -3.4F, 1.9F, 5F, 2.3F);
        box(r, "front_sight", -.45F, 7.7F, -3.6F, .9F, .7F, 1.6F);
        box(r, "front_sight_post", -.25F, 7.8F, -4.8F, .5F, .5F, 1.3F);
        box(r, "barrel", -.35F, 8F, -2.75F, .7F, 4.2F, .7F);
        box(r, "flash_hider", -.45F, 12.2F, -2.85F, .9F, 1.2F, .9F);
        return LayerDefinition.create(mesh, 32, 32);
    }
    private static void box(PartDefinition r, String name, float x, float y, float z, float w, float h, float d) {
        r.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }

    public void render(PoseStack pose, VertexConsumer out, int light, int overlay) {
        for (String n : BLACK) root.getChild(n).render(pose, out, light, overlay, .16F, .16F, .17F, 1);
        for (String n : FURNITURE) root.getChild(n).render(pose, out, light, overlay, .23F, .23F, .21F, 1);
        root.getChild("magazine").render(pose, out, light, overlay, .3F, .3F, .31F, 1);
        root.getChild("barrel").render(pose, out, light, overlay, .42F, .43F, .45F, 1);
    }
}

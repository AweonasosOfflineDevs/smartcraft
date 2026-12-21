package net.smartgo.smartcraft.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.Tenksit;

/** TenkSit with the user's Blockbench model and animations (tools/convert-mob.cjs, textures/models/Tenksit.bbmodel). */
public final class TenksitRenderer extends MobRenderer<Tenksit, TenksitRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "tenksit"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/tenksit.png");

    public TenksitRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.5F); }
    @Override public ResourceLocation getTextureLocation(Tenksit entity) { return TEXTURE; }

    static final class Model extends HierarchicalModel<Tenksit> {
        private final ModelPart mesh, head;
        Model(ModelPart mesh) { this.mesh = mesh; head = mesh.getChild("root").getChild("body").getChild("head"); }
        @Override public ModelPart root() { return mesh; }

        @Override public void setupAnim(Tenksit entity, float swing, float amount, float age, float yaw, float pitch) {
            root().getAllParts().forEach(ModelPart::resetPose);
            head.yRot = Mth.clamp(yaw, -40, 40) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -25, 25) * Mth.DEG_TO_RAD;
            // Fleeing it hops; otherwise it waddles.
            if (amount > 0.55F) animateWalk(TenksitAnimations.HOP, swing, amount, 1.6F, 1.5F);
            else animateWalk(TenksitAnimations.WALK, swing, amount, 2.0F, 2.5F);
            animate(entity.idle, TenksitAnimations.IDLE, age);
            animate(entity.lookAround, TenksitAnimations.LOOK_AROUND, age);
            animate(entity.sigh, TenksitAnimations.SAD_SIGH, age);
            animate(entity.slap, TenksitAnimations.SLAP, age);
        }
    }
}

package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.SmartCreeper;
import org.joml.Vector3f;

/**
 * AngelWD with the user's Blockbench model and animations (tools/convert-mob.cjs, textures/models/Angelwd.bbmodel):
 * walk without a bomb when calm; run_bomb (bomb in both hands) when he has a target; throw_bomb when he throws (the
 * bomb in his hands is hidden from the moment the real one leaves them); death plays out whole (the body pops, the bomb
 * falls and blows up), with neither the vanilla corpse tilt nor its red tint.
 */
public final class AngelwdRenderer extends MobRenderer<SmartCreeper, AngelwdRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("smartcraft", "angelwd"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/mobs/angelwd.png");

    public AngelwdRenderer(EntityRendererProvider.Context context) { super(context, new Model(context.bakeLayer(LAYER)), 0.45F); }
    @Override public ResourceLocation getTextureLocation(SmartCreeper entity) { return TEXTURE; }

    @Override public void render(SmartCreeper entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        // The death animation is the whole death: hide deathTime from the vanilla renderer (tilt, red overlay).
        int deathTime = entity.deathTime;
        entity.deathTime = 0;
        try { super.render(entity, yaw, partialTick, pose, buffers, light); }
        finally { entity.deathTime = deathTime; }
    }

    static final class Model extends HierarchicalModel<SmartCreeper> {
        private static final long RELEASE_MS = SmartCreeper.RELEASE_TICK * 50L;
        private final ModelPart mesh, head, bomb;
        private final Vector3f cache = new Vector3f();
        Model(ModelPart mesh) {
            this.mesh = mesh;
            ModelPart body = mesh.getChild("root").getChild("body");
            head = body.getChild("head"); bomb = body.getChild("bomb");
        }
        @Override public ModelPart root() { return mesh; }

        @Override public void setupAnim(SmartCreeper entity, float swing, float amount, float age, float yaw, float pitch) {
            root().getAllParts().forEach(ModelPart::resetPose);
            bomb.visible = true;
            if (entity.deathAnim.isStarted()) { animate(entity.deathAnim, AngelwdAnimations.DEATH, age); return; }
            head.yRot = Mth.clamp(yaw, -40, 40) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -25, 25) * Mth.DEG_TO_RAD;
            if (entity.throwAnim.isStarted()) {
                animate(entity.throwAnim, AngelwdAnimations.THROW_BOMB, age);
                // The real bomb is flying from the release on: the one in his hands is gone until the next.
                if (entity.throwAnim.getAccumulatedTime() >= RELEASE_MS) bomb.visible = false;
            } else if (entity.isAggressive()) {
                // Bomb held up in both hands: the run cycle while he moves, its first pose while he stands.
                long time = amount > 0.05F ? (long)(swing * 50 * 2.2F) : 0;
                KeyframeAnimations.animate(this, AngelwdAnimations.RUN_BOMB, time, 1, cache);
            } else {
                animateWalk(AngelwdAnimations.WALK, swing, amount, 2.0F, 2.5F);
                bomb.visible = false;
            }
        }
    }
}

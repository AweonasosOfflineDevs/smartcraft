package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.smartgo.smartcraft.entity.DarkgoAnim;
import net.smartgo.smartcraft.entity.DarkgoGhost;

/**
 * Darkgo's copies in phase 3, with his own model and animations: the Rollback's checkpoint (red, see-through, flickering,
 * with its countdown over it) and the Copias corruptas (exactly like him, but no shadow: the only way to tell).
 */
public final class DarkgoGhostRenderer extends EntityRenderer<DarkgoGhost> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("smartcraft", "textures/entity/darkgo.png");
    private final DarkgoRenderer.Model model;

    public DarkgoGhostRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new DarkgoRenderer.Model(context.bakeLayer(DarkgoRenderer.LAYER));
        shadowRadius = 0;
    }
    @Override public ResourceLocation getTextureLocation(DarkgoGhost ghost) { return TEXTURE; }

    @Override public void render(DarkgoGhost ghost, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        DarkgoAnim anim = ghost.anim();
        if (anim == null) anim = DarkgoAnim.SHADOW_STANCE;
        float seconds = ghost.animSeconds(partial);
        seconds = anim.loop ? seconds % anim.seconds : Math.min(seconds, anim.seconds);
        boolean checkpoint = ghost.kind() == DarkgoGhost.CHECKPOINT;
        // The checkpoint is frozen in time: its pose does not move.
        model.ghostPose(anim, checkpoint ? 0 : Math.max(0, seconds));
        float bodyYaw = Mth.rotLerp(partial, ghost.yRotO, ghost.getYRot());
        float age = ghost.tickCount + partial;
        pose.pushPose();
        if (checkpoint) {
            // A glitchy hologram: jumps sideways now and then.
            if (((int)age * 7919) % 23 == 0) pose.translate(Mth.sin(age * 9) * .15F, 0, Mth.cos(age * 7) * .15F);
        }
        pose.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.501F, 0);
        if (checkpoint) {
            float flicker = .45F + .2F * Mth.abs(Mth.sin(age * .7F)) + (((int)age % 17) == 0 ? -.3F : 0);
            RenderType type = RenderType.entityTranslucent(TEXTURE);
            model.renderToBuffer(pose, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY, 1F, .18F, .18F, flicker);
        } else if (ghost.kind() == DarkgoGhost.SHADOW) {
            // A black silhouette of him, a little see-through, wavering like smoke; full dark whatever the light.
            float waver = .78F + .12F * Mth.sin(age * 1.3F);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)), 0, OverlayTexture.NO_OVERLAY,
                    .05F, .02F, .06F, waver);
        } else {
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
        pose.popPose();
        super.render(ghost, yaw, partial, pose, buffers, light);
    }
}

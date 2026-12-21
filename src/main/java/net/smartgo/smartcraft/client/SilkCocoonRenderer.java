package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.smartgo.smartcraft.entity.SilkCocoon;

/**
 * Alanreyes' silk cocoon: stacked rounds of white silk, wider in the middle, a few strands of cobweb on the outside.
 * It trembles when hit and sags as it tears.
 */
public final class SilkCocoonRenderer extends EntityRenderer<SilkCocoon> {
    /** Width of each round of silk, bottom to top; each one is ROUND tall. */
    private static final float[] WIDTHS = {0.62F, 0.9F, 1.02F, 1.06F, 1.04F, 0.94F, 0.74F, 0.42F};
    private static final float ROUND = 0.29F;

    public SilkCocoonRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = 0.5F; }

    @Override public void render(SilkCocoon cocoon, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        float torn = cocoon.torn(), time = cocoon.tickCount + partial;
        float shake = cocoon.shake > 0 ? (cocoon.shake - partial) / 6F : 0;
        pose.pushPose();
        // A slow sway, as if something inside were struggling; a hard shudder on each blow.
        pose.mulPose(Axis.YP.rotationDegrees(-yaw + Mth.sin(time * 0.07F) * 6));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.11F) * 1.5F + Mth.sin(time * 2.3F) * 7 * shake));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(time * 1.9F) * 5 * shake));
        float sag = 1 - torn * 0.12F;
        for (int k = 0; k < WIDTHS.length; k++) {
            float w = WIDTHS[k] * (1 - torn * 0.08F * ((k * 7) % 3)), y = k * ROUND * sag;
            pose.pushPose();
            pose.translate(-w / 2, y, -w / 2);
            pose.scale(w, ROUND * sag + 0.01F, w);
            blocks.renderSingleBlock(Blocks.WHITE_WOOL.defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        // Loose strands of web around the middle.
        for (int k = 0; k < 4; k++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(k * 90 + 20));
            pose.translate(-0.35F, 0.35F + k * 0.38F, 0.42F);
            pose.scale(0.7F, 0.7F, 0.7F);
            blocks.renderSingleBlock(Blocks.COBWEB.defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        super.render(cocoon, yaw, partial, pose, buffers, light);
    }

    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(SilkCocoon cocoon) { return TextureAtlas.LOCATION_BLOCKS; }
}

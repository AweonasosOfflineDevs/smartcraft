package net.smartgo.smartcraft.client.matias;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.MatiasBook;
import net.smartgo.smartcraft.entity.ModEntities;

/** The thrown book: the enchanting table's book, open, spinning flat like a boomerang, pages flapping. */
public final class MatiasBookRenderer extends EntityRenderer<MatiasBook> {
    private static final ResourceLocation TEXTURE = ResourceLocation.tryParse("textures/entity/enchanting_table_book.png");
    private final BookModel model;
    public MatiasBookRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new BookModel(context.bakeLayer(ModelLayers.BOOK));
    }
    @Override public void render(MatiasBook book, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = book.tickCount + partial;
        pose.pushPose();
        pose.translate(0, 0.15, 0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 40));
        pose.mulPose(Axis.ZP.rotationDegrees(80));
        float flip = Mth.frac(t * 0.08F);
        model.setupAnim(t, Mth.clamp(flip, 0, 1), Mth.clamp(1 - flip, 0, 1), 1.15F);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        pose.popPose();
        super.render(book, yaw, partial, pose, buffers, light);
    }
    @Override public ResourceLocation getTextureLocation(MatiasBook book) { return TEXTURE; }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MatiasBookRendererRegistration {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.MATIAS_BOOK.get(), MatiasBookRenderer::new);
        }
    }
}

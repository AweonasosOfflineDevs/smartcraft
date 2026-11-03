package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/** Localized high-altitude cloud passage masks the image/proxy/real-block transition. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartMonumentClouds {
    private static final ResourceLocation CLOUDS = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/nubes_smartcraft.png");
    private static float strength() {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || minecraft.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) { return 0; }
        return SmartMonument.cloudStrength(minecraft.gameRenderer.getMainCamera().getPosition());
    }
    @SubscribeEvent public static void color(ViewportEvent.ComputeFogColor event) {
        float blend = strength();
        event.setRed(Mth.lerp(blend, event.getRed(), 0.36F));
        event.setGreen(Mth.lerp(blend, event.getGreen(), 0.24F));
        event.setBlue(Mth.lerp(blend, event.getBlue(), 0.29F));
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog event) {
        float strength = strength();
        if (strength < 0.001F || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) { return; }
        event.setNearPlaneDistance(Mth.lerp(strength, event.getNearPlaneDistance(), 0));
        event.setFarPlaneDistance(Mth.lerp(strength, event.getFarPlaneDistance(), 6));
        event.setCanceled(true);
    }
    @SubscribeEvent public static void passingClouds(RenderGuiEvent.Pre event) {
        float strength = strength();
        if (strength < 0.001F) { return; }
        var minecraft = Minecraft.getInstance();
        int width = minecraft.getWindow().getGuiScaledWidth(), height = minecraft.getWindow().getGuiScaledHeight();
        // This layer also obscures the distant sky image, which terrain fog alone cannot hide.
        event.getGuiGraphics().fill(0, 0, width, height, ((int) (strength * 250) << 24) | 0x5C3D4A);
    }

    public static void renderSea(PoseStack pose, Camera camera, double time, boolean distant) {
        // A world-altitude cloud sea follows the visible area, while UVs stay anchored to world X/Z.
        var center = new net.minecraft.world.phys.Vec3(camera.getPosition().x, SmartMonument.CENTER.getY() + 0.5, camera.getPosition().z);
        var relative = center.subtract(camera.getPosition());
        float scale = distant ? (float) (48 / Math.max(2200, relative.length())) : 1;
        float above = Mth.clamp((float) ((camera.getPosition().y - SmartMonument.CLOUD_DENSE_BOTTOM) / 260), 0, 1);
        float opacity = 0.03F + above * 0.94F;
        // Transparent silhouettes below, a mist sea above; no overhead dome after ascending.
        float detailOpacity = Mth.lerp(above, 0.32F, 0.46F)
                * (1 - SmartMonument.cloudStrength(camera.getPosition()));
        pose.pushPose(); pose.translate(relative.x * scale, relative.y * scale, relative.z * scale); pose.scale(scale, scale, scale);
        try {
            for (int layer = 0; layer < 2; layer++) {
                float y = SmartMonument.CLOUD_DENSE_TOP + layer * 45 - SmartMonument.CENTER.getY() - 0.5F;
                // Solid, softly faded mist underlay, followed by drifting cloud detail.
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                cloudGrid(pose, camera, time, y, opacity * (layer == 0 ? 1 : 0.35F), false);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, CLOUDS);
                cloudGrid(pose, camera, time + layer * 1500,
                        y + (camera.getPosition().y >= SmartMonument.CLOUD_DENSE_TOP ? 0.15F : -0.15F),
                        detailOpacity * (layer == 0 ? 1 : 0.28F), true);
            }
        } finally { pose.popPose(); RenderSystem.setShaderColor(1, 1, 1, 1); }
    }

    private static void cloudGrid(PoseStack pose, Camera camera, double time, float y, float alpha, boolean textured) {
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, textured ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
        int divisions = 32; float radius = SmartMonument.RADIUS + 900;
        for (int z = 0; z < divisions; z++) {
            for (int x = 0; x < divisions; x++) {
                for (int corner = 0; corner < 4; corner++) {
                    float px = -radius + (x + (corner == 1 || corner == 2 ? 1 : 0)) * radius * 2 / divisions;
                    float pz = -radius + (z + (corner >= 2 ? 1 : 0)) * radius * 2 / divisions;
                    float fade = Mth.clamp((1 - (float) Math.sqrt(px * px + pz * pz) / radius) / 0.25F, 0, 1);
                    var vertex = buffer.vertex(pose.last().pose(), px, y, pz);
                    if (textured) { vertex.uv((float) ((px + camera.getPosition().x) / 1500 + time * 0.000008),
                            (float) ((pz + camera.getPosition().z) / 750 + time * 0.000003)); }
                    vertex.color(textured ? 0.85F : 0.36F, textured ? 0.80F : 0.24F, textured ? 0.85F : 0.29F, alpha * fade).endVertex();
                }
            }
        }
        Tesselator.getInstance().end();
    }

    @SubscribeEvent public static void seaBelow(RenderLevelStageEvent event) {
        var minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.level == null
                || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || event.getCamera().getFluidInCamera() != FogType.NONE) { return; }
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(1,1,1,1);
        try { renderSea(event.getPoseStack(), event.getCamera(), minecraft.level.getGameTime() + event.getPartialTick(), false); }
        finally { RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend(); RenderSystem.setShaderColor(1,1,1,1); }
    }
}

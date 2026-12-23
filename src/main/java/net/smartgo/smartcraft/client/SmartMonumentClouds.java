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
    private static float fracturedStrength(float partialTick) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || minecraft.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE
                || (minecraft.gameRenderer.getMainCamera().getEntity() != null
                    && minecraft.gameRenderer.getMainCamera().getEntity().getEyeInFluidType() != net.minecraftforge.common.ForgeMod.EMPTY_TYPE.get())
                || !(minecraft.level.effects() instanceof SmartDimensionSky sky)) { return -1; }
        return sky.ruinsBlend(minecraft.level, partialTick);
    }
    private static final ResourceLocation CLOUDS = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/nubes_smartcraft.png");
    private static float strength() {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || minecraft.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) { return 0; }
        return SmartMonument.cloudStrength(minecraft.gameRenderer.getMainCamera().getPosition());
    }
    @SubscribeEvent public static void color(ViewportEvent.ComputeFogColor event) {
        float fractured = Math.max(0, fracturedStrength((float) event.getPartialTick()));
        // Match the fractured biome's violet sky palette, rather than the Nether's cyan fog.
        event.setRed(Mth.lerp(fractured, event.getRed(), 43 / 255F));
        event.setGreen(Mth.lerp(fractured, event.getGreen(), 27 / 255F));
        event.setBlue(Mth.lerp(fractured, event.getBlue(), 54 / 255F));
        // Above the clouds the fog takes the haze colour of the sky around the ring, as the projection's veil does.
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float high = Minecraft.getInstance().level != null && Minecraft.getInstance().level.dimension().equals(SmartDimensionTravel.SMART)
                && camera.getFluidInCamera() == FogType.NONE ? SmartMonument.highAltitude(camera.getPosition()) : 0;
        if (high > 0) {
            float[] haze = SmartMonumentRenderer.hazeColour(Math.max(0, fractured));
            event.setRed(Mth.lerp(high, event.getRed(), haze[0]));
            event.setGreen(Mth.lerp(high, event.getGreen(), haze[1]));
            event.setBlue(Mth.lerp(high, event.getBlue(), haze[2]));
        }
        float blend = strength();
        event.setRed(Mth.lerp(blend, event.getRed(), 0.36F));
        event.setGreen(Mth.lerp(blend, event.getGreen(), 0.24F));
        event.setBlue(Mth.lerp(blend, event.getBlue(), 0.29F));
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog event) {
        float fractured = fracturedStrength((float) event.getPartialTick());
        if (fractured >= 0 && event.getMode() == FogRenderer.FogMode.FOG_TERRAIN) {
            // Forest haze stays gentle; blend smoothly into the closer fractured mist.
            float far = Math.min(event.getFarPlaneDistance(), Mth.lerp(fractured, 160, 88));
            // Keep fog distances non-negative so Vanilla, Embeddium/Sodium, and Oculus behave identically.
            float near = Math.max(0, Math.min(event.getNearPlaneDistance(), Mth.lerp(fractured, 12, 2)));
            float high = SmartMonument.highAltitude(event.getCamera().getPosition());
            if (high > 0) {
                // Above the cloud sea, on the ring, distance haze as in the fractured lands: real blocks fade into the
                // haze colour over the same distances the projection's veil uses (SmartMonumentRenderer.highVeil), so
                // near and far parts of the ring read at their true depth.
                far = Mth.lerp(high, far, SmartMonumentRenderer.highFogEnd(Math.max(0, fractured)));
                near = Mth.lerp(high, near, SmartMonumentRenderer.HIGH_FOG_NEAR);
            }
            event.setNearPlaneDistance(Math.min(near, far));
            event.setFarPlaneDistance(far);
            event.setCanceled(true);
        }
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
                if (!MIST.built()) { MIST.build(DefaultVertexFormat.POSITION_COLOR, buffer -> cloudGrid(buffer, 0, 0, 1, false)); }
                RenderSystem.setShaderColor(1, 1, 1, opacity * (layer == 0 ? 1 : 0.35F));
                MIST.draw(new org.joml.Matrix4f(pose.last().pose()).translate(0, y, 0), GameRenderer.getPositionColorShader());
                RenderSystem.setShaderColor(1, 1, 1, 1);
                RenderSystem.setShaderTexture(0, CLOUDS);
                DETAIL[layer].draw(pose, camera, time + layer * 1500,
                        y + (camera.getPosition().y >= SmartMonument.CLOUD_DENSE_TOP ? 0.15F : -0.15F),
                        detailOpacity * (layer == 0 ? 1 : 0.28F));
            }
        } finally { pose.popPose(); RenderSystem.setShaderColor(1, 1, 1, 1); }
    }

    private static final SmartSkyMesh MIST = new SmartSkyMesh();
    private static final Detail[] DETAIL = {new Detail(), new Detail()};
    /**
     * The drifting clouds of one layer. Their picture is anchored to the world while their edge follows the observer, so
     * the mesh is kept and only shifted, and it is built again after every few blocks, long before its edge looks off centre.
     */
    private static final class Detail {
        private static final double SLACK = 6;
        private final SmartSkyMesh mesh = new SmartSkyMesh();
        private double atX, atZ;
        private float opacity;
        void draw(PoseStack pose, Camera camera, double time, float y, float alpha) {
            double x = camera.getPosition().x + time * 0.000008 * 1500, z = camera.getPosition().z + time * 0.000003 * 750;
            if (!mesh.built() || Math.abs(x - atX) > SLACK || Math.abs(z - atZ) > SLACK || Math.abs(alpha - opacity) > 0.004F) {
                atX = x; atZ = z; opacity = alpha;
                mesh.build(DefaultVertexFormat.POSITION_TEX_COLOR, buffer -> cloudGrid(buffer, atX, atZ, alpha, true));
            }
            mesh.draw(new org.joml.Matrix4f(pose.last().pose()).translate((float) (atX - x), y, (float) (atZ - z)), GameRenderer.getPositionTexColorShader());
        }
    }

    private static void cloudGrid(BufferBuilder buffer, double atX, double atZ, float alpha, boolean textured) {
        int divisions = 32; float radius = SmartMonument.RADIUS + 900;
        // The picture repeats: near zero, its coordinates stay exact however far from the world's centre this is.
        double fromU = Math.floor(atX / 1500), fromV = Math.floor(atZ / 750);
        for (int z = 0; z < divisions; z++) {
            for (int x = 0; x < divisions; x++) {
                for (int corner = 0; corner < 4; corner++) {
                    float px = -radius + (x + (corner == 1 || corner == 2 ? 1 : 0)) * radius * 2 / divisions;
                    float pz = -radius + (z + (corner >= 2 ? 1 : 0)) * radius * 2 / divisions;
                    float fade = Mth.clamp((1 - (float) Math.sqrt(px * px + pz * pz) / radius) / 0.25F, 0, 1);
                    var vertex = buffer.vertex(px, 0, pz);
                    if (textured) { vertex.uv((float) ((px + atX) / 1500 - fromU), (float) ((pz + atZ) / 750 - fromV)); }
                    vertex.color(textured ? 0.85F : 0.36F, textured ? 0.80F : 0.24F, textured ? 0.85F : 0.29F, alpha * fade).endVertex();
                }
            }
        }
    }

    @SubscribeEvent public static void seaBelow(RenderLevelStageEvent event) {
        var minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.level == null
                || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || event.getCamera().getFluidInCamera() != FogType.NONE) { return; }
        // Only while passing through the cloud layer. Above or below it no real terrain is ever
        // close enough (vertically) to need hiding, and this world-space layer would otherwise
        // paint over the monument projection at steep viewing angles. The sky-pass sea stays.
        double y = event.getCamera().getPosition().y;
        if (y < SmartMonument.CLOUD_BOTTOM || y > SmartMonument.CLOUD_TOP) { return; }
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(1,1,1,1);
        try { renderSea(event.getPoseStack(), event.getCamera(), minecraft.level.getGameTime() + event.getPartialTick(), false); }
        finally { RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend(); RenderSystem.setShaderColor(1,1,1,1); }
    }
}

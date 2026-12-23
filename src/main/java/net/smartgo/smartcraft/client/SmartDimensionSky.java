package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartFracturedTerrain;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Camera-centered sky geometry with celestial objects fixed to a world direction. */
public final class SmartDimensionSky extends DimensionSpecialEffects {
    private static final ResourceLocation PANORAMA = texture("smart_sky.png");
    private static final ResourceLocation BELOW_PANORAMA = texture("smart_sky_below.png");
    private static final ResourceLocation RUINS_PANORAMA = texture("smart_sky_ruins.png");
    private static final ResourceLocation CLOUD_PANORAMA = texture("nubes_360.png");
    private static final ResourceLocation DISTANT_LANDSCAPE = texture("estructuras.png");
    private static final ResourceLocation STARS = texture("red_stars.png");
    private static final ResourceLocation VORTEX = texture("smart_vortex_2.png");
    /** Strength of the glow behind the planet outside the fractured lands (there it is 1). */
    private static final float PLANET_GLOW = 0.85F;
    private ClientLevel atmosphereLevel;
    private long atmosphereTick = Long.MIN_VALUE;
    private float previousRuinsBlend, currentRuinsBlend;

    public SmartDimensionSky() { super(Float.NaN, true, SkyType.NONE, false, false); }
    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/" + name);
    }

    @Override public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        float blend = ruinsBlend(Minecraft.getInstance().level, 1);
        return color.multiply(Mth.lerp(blend, 0.53, 0.85), Mth.lerp(blend, 0.45, 0.73),
                Mth.lerp(blend, 0.57, 0.89));
    }
    /** A client lightmap adjustment keeps the brighter atmosphere local to this biome. */
    @Override public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken,
            float blockLightRedFlicker, float skyLight, int pixelX, int pixelY, Vector3f colors) {
        float blend = ruinsBlend(level, partialTicks);
        float lift = blend * (0.025F + 0.18F * (float) Math.pow(pixelY / 15F, 1.3));
        colors.set(colors.x + (1 - colors.x) * lift, colors.y + (1 - colors.y) * lift * 0.93F,
                colors.z + (1 - colors.z) * lift);
    }

    public float ruinsBlend(ClientLevel level, float partialTick) {
        if (level == null) { return 0; }
        long tick = level.getGameTime();
        if (level != atmosphereLevel || tick != atmosphereTick) {
            var center = Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition();
            float weight = 0, sum = 0;
            // A spatial blend prevents abrupt changes at the biome boundary.
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    float sampleWeight = (3 - Math.abs(x)) * (3 - Math.abs(z));
                    weight += sampleWeight;
                    if (level.getBiome(center.offset(x * 8, 0, z * 8)).is(SmartFracturedTerrain.BIOME)) {
                        sum += sampleWeight;
                    }
                }
            }
            float target = sum / weight;
            if (level != atmosphereLevel || tick < atmosphereTick) {
                previousRuinsBlend = currentRuinsBlend = target;
            } else {
                previousRuinsBlend = currentRuinsBlend;
                currentRuinsBlend += (target - currentRuinsBlend) * 0.1F;
                if (Math.abs(target - currentRuinsBlend) < 0.001F) { currentRuinsBlend = target; }
            }
            atmosphereLevel = level; atmosphereTick = tick;
        }
        return Mth.lerp(Mth.clamp(partialTick, 0, 1), previousRuinsBlend, currentRuinsBlend);
    }
    @Override public boolean isFoggyAt(int x, int z) { return false; }
    @Override public float[] getSunriseColor(float time, float partialTick) { return null; }

    @Override public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack pose,
                                        Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        setupFog.run();
        if (foggy || camera.getFluidInCamera() != FogType.NONE) { return true; }
        double time = level.getGameTime() + partialTick;
        float ruins = ruinsBlend(level, partialTick);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        pose.pushPose();
        try {
            // Cross-fade the cloudy lower sky into the clean upper sky across the cloud bank.
            float skyTransition = Mth.clamp((float) ((camera.getPosition().y - SmartMonument.CLOUD_BOTTOM)
                    / (SmartMonument.CLOUD_TOP - SmartMonument.CLOUD_BOTTOM)), 0, 1);
            skyTransition = skyTransition * skyTransition * (3 - 2 * skyTransition);
            // Darken the atmospheric backdrop, preserving stars and emissive celestial objects. The three panoramas are
            // opaque: one that another covers completely is not drawn at all.
            float red = Mth.lerp(ruins, 0.73F, 0.94F), green = Mth.lerp(ruins, 0.73F, 0.92F), blue = Mth.lerp(ruins, 0.79F, 0.98F);
            if (ruins < 1 && skyTransition > 0) { dome(pose, PANORAMA, Dome.FULL, 0, red, green, blue, 1); }
            if (ruins < 1 && skyTransition < 1) { dome(pose, BELOW_PANORAMA, Dome.FULL, 0, red, green, blue, 1 - skyTransition); }
            if (ruins > 0) { dome(pose, RUINS_PANORAMA, Dome.FULL, 0, red, green, blue, ruins); }
            dome(pose, STARS, Dome.STARS, 0.13, 1, 1, 1, 1 + 0.025F / Dome.STARS.opacity * (float) Math.sin(time * 0.008));
            // The planet's crimson glow (first seen from the fractured lands) now shines over the whole
            // dimension; the fractured lands still brighten it to full strength.
            solarGlow(pose, camera, Math.max(ruins, PLANET_GLOW));
            // Surround the observer, including the horizon; disappear inside the ascent fog.
            float ascent = Mth.clamp((float) ((camera.getPosition().y - SmartMonument.CLOUD_BOTTOM)
                    / (SmartMonument.CLOUD_DENSE_BOTTOM - SmartMonument.CLOUD_BOTTOM)), 0, 1);
            ascent = ascent * ascent * (3 - 2 * ascent);
            if (ascent < 1) {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                dome(pose, CLOUD_PANORAMA, Dome.CLOUDS, (time * 0.000002) % 1, 1, 1, 1, (1 - ascent) * (1 - ruins));
            }
            SmartMonumentClouds.renderSea(pose, camera, time, true);
            // Last sky layer: world-aligned horizon silhouettes, independent of chunk loading.
            // Real terrain is rendered afterward and naturally occludes this distant backdrop.
            if (skyTransition < 1) {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                dome(pose, DISTANT_LANDSCAPE, Dome.LANDSCAPE, 0, 1, 1, 1, 1 - skyTransition);
            }
            // The monument projection goes last: no cloud dome or cloud sea may veil it, from any altitude.
            // (Above the clouds the whole ring lies above the sea, so this order is also geometrically right.)
            SmartMonumentRenderer.renderDistant(level, pose, camera, time, partialTick, projection);
        } finally {
            pose.popPose();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
        return true;
    }

    // Our separate cloud bank stays at a fixed world altitude.
    @Override public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack pose,
                                           double camX, double camY, double camZ, Matrix4f projection) { return true; }

    /** Soft sunlight behind the monument and foreground PNGs, without a visible sun disk. */
    private static void solarGlow(PoseStack pose, Camera camera, float strength) {
        if (strength < 0.001F) { return; }
        Vec3 direction = Vec3.atCenterOf(SmartMonument.CENTER).subtract(camera.getPosition());
        if (direction.lengthSqr() < 1) { return; }
        direction = direction.normalize();
        Vec3 reference = Math.abs(direction.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = direction.cross(reference).normalize(), up = right.cross(direction).normalize();
        if (!GLOW.built()) {
            GLOW.build(DefaultVertexFormat.POSITION_COLOR, buffer -> {
                for (int ring = 0; ring < 24; ring++) {
                    float inner = ring / 24F, outer = (ring + 1) / 24F;
                    for (int segment = 0; segment < 64; segment++) {
                        double a = segment * Math.PI * 2 / 64, b = (segment + 1) * Math.PI * 2 / 64;
                        sunlightVertex(buffer, inner, a);
                        sunlightVertex(buffer, outer, a);
                        sunlightVertex(buffer, outer, b);
                        sunlightVertex(buffer, inner, b);
                    }
                }
            });
        }
        // The disc is built facing Z: turn it to the planet, 100 blocks away.
        Matrix4f facing = new Matrix4f(pose.last().pose()).mul(new Matrix4f((float) right.x, (float) right.y, (float) right.z, 0,
                (float) up.x, (float) up.y, (float) up.z, 0, (float) direction.x, (float) direction.y, (float) direction.z, 0,
                (float) direction.x * 100, (float) direction.y * 100, (float) direction.z * 100, 1));
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(1, 1, 1, strength);
        try { GLOW.draw(facing, GameRenderer.getPositionColorShader()); }
        finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
    }
    private static final SmartSkyMesh GLOW = new SmartSkyMesh();

    private static void sunlightVertex(BufferBuilder buffer, float radius, double angle) {
        float fade = (float) Math.exp(-radius * radius * 6) * (1 - radius * radius);
        buffer.vertex(Math.cos(angle) * radius * 65, Math.sin(angle) * radius * 65, 0).color(1F, 0.22F, 0.48F, fade * 0.6F).endVertex();
    }

    /** The kinds of sphere around the observer. Their opacity is in the vertices: the shader drops what is fainter than 0.1. */
    private enum Dome {
        FULL(1), STARS(0.12F), CLOUDS(0.45F), LANDSCAPE(0.35F);
        final float opacity;
        final SmartSkyMesh mesh = new SmartSkyMesh();
        Dome(float opacity) { this.opacity = opacity; }
    }

    /** @param scroll how much of a turn the picture has moved round, which is the same as turning the sphere back */
    private static void dome(PoseStack pose, ResourceLocation texture, Dome dome, double scroll, float red, float green, float blue, float opacity) {
        if (opacity < 0.002F) { return; }
        if (!dome.mesh.built()) { dome.mesh.build(DefaultVertexFormat.POSITION_TEX_COLOR, buffer -> sphere(buffer, dome)); }
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(red, green, blue, opacity);
        Matrix4f matrix = scroll == 0 ? pose.last().pose() : new Matrix4f(pose.last().pose()).rotateY((float) (scroll * Math.PI * 2));
        dome.mesh.draw(matrix, GameRenderer.getPositionTexColorShader());
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void sphere(BufferBuilder buffer, Dome dome) {
        int bands = 24, columns = dome == Dome.LANDSCAPE ? 128 : 64;
        for (int row = 0; row < bands; row++) {
            double low = -Math.PI / 2 + row * Math.PI / bands;
            double high = -Math.PI / 2 + (row + 1) * Math.PI / bands;
            for (int col = 0; col < columns; col++) {
                double a = col * Math.PI * 2 / columns, b = (col + 1) * Math.PI * 2 / columns;
                sphereVertex(buffer, a, low, col / (double) columns, dome);
                sphereVertex(buffer, b, low, (col + 1) / (double) columns, dome);
                sphereVertex(buffer, b, high, (col + 1) / (double) columns, dome);
                sphereVertex(buffer, a, high, col / (double) columns, dome);
            }
        }
    }

    private static void sphereVertex(BufferBuilder buffer, double longitude, double latitude, double u, Dome dome) {
        double horizontal = Math.cos(latitude) * 100;
        // The panorama's bright horizon is at approximately 80% of its image height.
        double v = latitude >= 0 ? 0.8 * (1 - latitude / (Math.PI / 2)) : 0.8 - 0.2 * latitude / (Math.PI / 2);
        float alpha = dome.opacity;
        if (dome == Dome.LANDSCAPE) {
            // Virtual transparent padding above the original PNG lowers its skyline.
            v = (v - 0.20) / 0.80;
            if (v < 0 || v > 1) { alpha = 0; }
            v = Mth.clamp(v, 0, 1);
            // Dissolve both mismatched ends into the underlying sky instead of a hard seam.
            float seam = Mth.clamp((float) (Math.min(u, 1 - u) / 0.08), 0, 1);
            alpha *= seam * seam * (3 - 2 * seam);
        }
        // Match the sky panorama's horizon, without duplicating the 360-degree image.
        if (dome == Dome.CLOUDS) { alpha *= (float) Math.min(1, Math.cos(latitude) * 4); }
        buffer.vertex(Math.sin(longitude) * horizontal, Math.sin(latitude) * 100, -Math.cos(longitude) * horizontal).uv((float) u, (float) v)
                .color(1, 1, 1, alpha).endVertex();
    }

    public static void renderMonumentVortex(PoseStack pose, double time) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees((float) ((time * 0.035) % 360)));
        float scale = net.smartgo.smartcraft.worldgen.SmartMonument.RADIUS / 96.0F;
        texturedQuad(pose, VORTEX, 155 * scale, 0.12F);
        texturedQuad(pose, VORTEX, 118 * scale, 0.32F);
        pose.popPose();
    }

    private static void texturedQuad(PoseStack pose, ResourceLocation texture, float halfSize, float alpha) {
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f matrix = pose.last().pose();
        // Fade radially in geometry, preserving the original image and hiding its noisy square edges.
        int divisions = 32;
        for (int y = 0; y < divisions; y++) {
            for (int x = 0; x < divisions; x++) {
                haloVertex(buffer, matrix, x / (float) divisions, y / (float) divisions, halfSize, alpha);
                haloVertex(buffer, matrix, (x + 1) / (float) divisions, y / (float) divisions, halfSize, alpha);
                haloVertex(buffer, matrix, (x + 1) / (float) divisions, (y + 1) / (float) divisions, halfSize, alpha);
                haloVertex(buffer, matrix, x / (float) divisions, (y + 1) / (float) divisions, halfSize, alpha);
            }
        }
        Tesselator.getInstance().end();
    }

    private static void haloVertex(BufferBuilder buffer, Matrix4f matrix, float u, float v, float size, float alpha) {
        float x = u * 2 - 1, y = v * 2 - 1;
        float radius = (float) Math.sqrt(x * x + y * y);
        float fade = Math.max(0, Math.min(1, (1 - radius) / 0.55F));
        fade = fade * fade * (3 - 2 * fade);
        buffer.vertex(matrix, x * size, y * size, 0).uv(u, 1 - v).color(1, 1, 1, alpha * fade).endVertex();
    }
}

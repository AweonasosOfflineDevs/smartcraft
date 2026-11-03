package net.smartgo.smartcraft.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import org.joml.Matrix4f;

/** World-anchored landscape rendering; sections hand off independently as real chunks become ready. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartMonumentRenderer {
    private static final ResourceLocation CORE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/smart_moon.png");
    private static final ResourceLocation RING_IMAGE = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/sky/ring_structure.png");
    private static final List<Mesh> meshes = new ArrayList<>();
    private static ClientLevel observed;
    private static float nearCore, previousNearCore;
    private static float detail, previousDetail;

    private static final class Mesh {
        final VertexBuffer buffer;
        final BlockPos sample;
        final BlockState expected;
        float near, previousNear;
        Mesh(VertexBuffer buffer, BlockPos sample, BlockState expected) { this.buffer = buffer; this.sample = sample; this.expected = expected; }
    }

    public static void clearMeshes() {
        for (Mesh mesh : meshes) { mesh.buffer.close(); }
        meshes.clear();
    }

    private static void bake() {
        if (!meshes.isEmpty()) { return; }
        var plan = SmartMonument.blueprint();
        Map<Long, List<Map.Entry<BlockPos, BlockState>>> sections = new HashMap<>();
        for (var entry : plan.entrySet()) {
            BlockPos p = entry.getKey();
            long section = SectionPos.asLong(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4);
            sections.computeIfAbsent(section, ignored -> new ArrayList<>()).add(entry);
        }
        var blockModels = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
        var builder = Tesselator.getInstance().getBuilder();
        for (var section : sections.values()) {
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (var entry : section) {
                BlockPos p = entry.getKey();
                var sprite = blockModels.getParticleIcon(entry.getValue());
                float glow = entry.getValue().getLightEmission();
                float x = p.getX() - SmartMonument.CENTER.getX() - 0.5F;
                float y = p.getY() - SmartMonument.CENTER.getY() - 0.5F;
                float z = p.getZ() - SmartMonument.CENTER.getZ() - 0.5F;
                for (Direction face : Direction.values()) {
                    if (plan.containsKey(p.relative(face, SmartMonument.LOD_STEP))) { continue; }
                    float shade = glow >= 7 ? 1 : face == Direction.UP ? 0.9F : face == Direction.DOWN ? 0.4F
                            : face.getAxis() == Direction.Axis.X ? 0.60F : 0.72F;
                    float[][] corners = corners(face, x, y, z, SmartMonument.LOD_STEP);
                    float[] us = {sprite.getU0(), sprite.getU0(), sprite.getU1(), sprite.getU1()};
                    float[] vs = {sprite.getV1(), sprite.getV0(), sprite.getV0(), sprite.getV1()};
                    for (int i = 0; i < 4; i++) {
                        builder.vertex(corners[i][0], corners[i][1], corners[i][2]).uv(us[i], vs[i])
                                .color(shade, shade * 0.96F, shade, 1).endVertex();
                    }
                }
            }
            var vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vbo.bind(); vbo.upload(builder.end()); VertexBuffer.unbind();
            var sample = section.get(0);
            meshes.add(new Mesh(vbo, sample.getKey(), sample.getValue()));
        }
    }

    private static boolean ready(ClientLevel level, BlockPos sample, BlockState expected) {
        var minecraft = Minecraft.getInstance();
        double radius = Math.max(16, minecraft.options.getEffectiveRenderDistance() * 16 - 32);
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        double dx = sample.getX() - camera.x, dz = sample.getZ() - camera.z;
        if (dx * dx + dz * dz >= radius * radius || !level.hasChunkAt(sample) || !minecraft.levelRenderer.isChunkCompiled(sample)) { return false; }
        double viewRange = Math.max(128, minecraft.options.getEffectiveRenderDistance() * 64);
        if (sample.equals(SmartMonument.CORE_MARKER)) {
            return level.getBlockState(sample).is(expected.getBlock())
                    && Vec3.atCenterOf(SmartMonument.CENTER).distanceTo(camera) + SmartMonument.CORE_HALF_SIZE * 1.8 < viewRange * 0.9;
        }
        if (Vec3.atCenterOf(sample).distanceTo(camera) > viewRange * 0.75) { return false; }
        for (int dy = 0; dy < SmartMonument.LOD_STEP; dy++) { if (!level.isEmptyBlock(sample.above(dy))) { return true; } }
        return false;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { return; }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != observed) {
            clearMeshes(); observed = level; nearCore = previousNearCore = detail = previousDetail = 0;
        }
        if (level == null || !level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        previousDetail = detail;
        detail = Mth.approach(detail, SmartMonument.approachDetail(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()), 0.05F);
        for (Mesh mesh : meshes) {
            mesh.previousNear = mesh.near;
            mesh.near = Mth.approach(mesh.near, ready(level, mesh.sample, mesh.expected) ? 1 : 0, 0.1F);
        }
        previousNearCore = nearCore;
        nearCore = Mth.approach(nearCore, ready(level, SmartMonument.CORE_MARKER,
                net.smartgo.smartcraft.block.ModBlocks.SMART_RESONATOR.get().defaultBlockState()) ? 1 : 0, 0.1F);
    }

    public static void renderDistant(ClientLevel level, PoseStack pose, Camera camera, double time, float partialTick, Matrix4f projection) {
        float detailBlend = Mth.lerp(partialTick, previousDetail, detail);
        if (detailBlend > 0.005F) { bake(); }
        Vec3 relative = Vec3.atCenterOf(SmartMonument.CENTER).subtract(camera.getPosition());
        // Fit even a two-chunk view distance's far plane without changing angular size.
        float scale = (float) (48 / Math.max(SmartMonument.RADIUS * 2.2, relative.length()));
        pose.pushPose();
        pose.translate(relative.x * scale, relative.y * scale, relative.z * scale);
        // Give the distant artwork the old prominent silhouette; resolve to exact world scale in clouds.
        float emphasis = Mth.lerp(detailBlend, 1.7F, 1.0F);
        pose.scale(scale * emphasis, scale * emphasis, scale * emphasis);
        float cloud = SmartMonument.cloudStrength(camera.getPosition());
        if (detailBlend < 0.995F) {
            pose.pushPose(); orientPanorama(pose, camera.getPosition()); pose.mulPose(Axis.ZP.rotationDegrees(-12));
            drawRingImage(pose, (1 - detailBlend) * 0.66F * (1 - cloud * 0.7F));
            pose.popPose();
        }
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        var shader = GameRenderer.getPositionTexColorShader();
        float atmosphere = Mth.clamp((float) ((relative.length() - 800) / 15000), 0, 0.25F);
        float opacity = 1 - Mth.lerp(partialTick, previousNearCore, nearCore);
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull();
        RenderSystem.colorMask(false, false, false, false);
        try {
            // Depth-only pass avoids seeing the backs of distant ruins through their front faces.
            for (Mesh mesh : meshes) {
                if (detailBlend < 0.005F || Mth.lerp(partialTick, mesh.previousNear, mesh.near) > 0.995F) { continue; }
                mesh.buffer.bind(); mesh.buffer.drawWithShader(pose.last().pose(), projection, shader);
            }
            VertexBuffer.unbind();
            if (opacity > 0.005F) { renderCore(pose, time, 1); }
        } finally { RenderSystem.colorMask(true, true, true, true); }
        RenderSystem.depthMask(false);
        RenderSystem.enableCull(); RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        for (Mesh mesh : meshes) {
            float sectionOpacity = detailBlend * (1 - Mth.lerp(partialTick, mesh.previousNear, mesh.near))
                    * (0.82F - atmosphere) * (1 - cloud * 0.7F);
            if (sectionOpacity < 0.005F) { continue; }
            RenderSystem.setShaderColor(1, 0.96F, 1, sectionOpacity);
            mesh.buffer.bind();
            mesh.buffer.drawWithShader(pose.last().pose(), projection, shader);
        }
        VertexBuffer.unbind();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (opacity > 0.005F) { renderCore(pose, time, opacity * 0.55F * (1 - cloud * 0.7F)); }
        pose.popPose();
        // This pass runs inside the sky renderer, before terrain: leave no compressed-depth values behind.
        RenderSystem.depthMask(true); RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.depthMask(false); RenderSystem.disableDepthTest(); RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static void orientPanorama(PoseStack pose, Vec3 observer) {
        // Use observer POSITION, never camera rotation. Looking around cannot turn or flatten the ring.
        double dx = observer.x - SmartMonument.CENTER.getX() - 0.5;
        double dz = observer.z - SmartMonument.CENTER.getZ() - 0.5;
        float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
        double horizontal = Math.max(0.001, Math.hypot(dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(SmartMonument.CENTER.getY() + 0.5 - observer.y, horizontal));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
    }

    private static void drawRingImage(PoseStack pose, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, RING_IMAGE);
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float width = SmartMonument.RADIUS * 1.03F, height = width * 0.5F;
        var matrix = pose.last().pose();
        buffer.vertex(matrix,-width,-height,0).uv(0,1).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,width,-height,0).uv(1,1).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,width,height,0).uv(1,0).color(0.86F,0.80F,0.85F,alpha).endVertex();
        buffer.vertex(matrix,-width,height,0).uv(0,0).color(0.86F,0.80F,0.85F,alpha).endVertex();
        Tesselator.getInstance().end();
    }

    @SubscribeEvent public static void renderNearbyCore(RenderLevelStageEvent event) {
        var minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.level == null
                || !minecraft.level.dimension().equals(SmartDimensionTravel.SMART)
                || event.getCamera().getFluidInCamera() != FogType.NONE) { return; }
        float opacity = Mth.lerp(event.getPartialTick(), previousNearCore, nearCore);
        if (opacity < 0.005F) { return; }
        Vec3 relative = Vec3.atCenterOf(SmartMonument.CENTER).subtract(event.getCamera().getPosition());
        var pose = event.getPoseStack();
        pose.pushPose(); pose.translate(relative.x, relative.y, relative.z);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(opacity > 0.99F);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        try { renderCore(pose, minecraft.level.getGameTime() + event.getPartialTick(), opacity); }
        finally {
            pose.popPose(); RenderSystem.depthMask(true); RenderSystem.disableBlend();
            RenderSystem.enableCull(); RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    private static void renderCore(PoseStack pose, double time, float alpha) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(18)); pose.mulPose(Axis.XP.rotationDegrees(12));
        pose.mulPose(Axis.YP.rotationDegrees((float) ((time * 0.13) % 360)));
        RenderSystem.enableCull(); RenderSystem.setShaderTexture(0, CORE);
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float half = SmartMonument.CORE_HALF_SIZE;
        for (Direction face : Direction.values()) {
            float brightness = face == Direction.UP ? 1 : face == Direction.DOWN ? 0.65F : face.getAxis() == Direction.Axis.X ? 0.85F : 0.92F;
            float[][] corners = corners(face, -half, -half, -half, half * 2);
            float[][] uv = {{0,1},{0,0},{1,0},{1,1}};
            for (int i = 0; i < 4; i++) {
                buffer.vertex(pose.last().pose(), corners[i][0], corners[i][1], corners[i][2])
                        .uv(uv[i][0], uv[i][1]).color(brightness, brightness * 0.94F, brightness * 0.97F, alpha).endVertex();
            }
        }
        Tesselator.getInstance().end(); RenderSystem.disableCull(); pose.popPose();
    }

    private static float[][] corners(Direction face, float x, float y, float z, float size) {
        float xx = x + size, yy = y + size, zz = z + size;
        return switch (face) {
            case NORTH -> new float[][]{{x,y,z},{x,yy,z},{xx,yy,z},{xx,y,z}};
            case SOUTH -> new float[][]{{xx,y,zz},{xx,yy,zz},{x,yy,zz},{x,y,zz}};
            case WEST -> new float[][]{{x,y,zz},{x,yy,zz},{x,yy,z},{x,y,z}};
            case EAST -> new float[][]{{xx,y,z},{xx,yy,z},{xx,yy,zz},{xx,y,zz}};
            case UP -> new float[][]{{x,yy,z},{x,yy,zz},{xx,yy,zz},{xx,yy,z}};
            case DOWN -> new float[][]{{x,y,zz},{x,y,z},{xx,y,z},{xx,y,zz}};
        };
    }
}

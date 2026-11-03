package net.smartgo.smartcraft.client;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;
import net.smartgo.smartcraft.worldgen.SmartIslandEnergy;
import org.joml.Matrix4f;

/** Opaque emissive volumes occlude rear geometry; cached additive ribbons provide only the outer glow. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartIslandEnergyRenderer implements BlockEntityRenderer<SmartEnergyEmitterBlockEntity> {
    private static final int[] COLORS = {0xE51B50, 0xFF4C89, 0xFFD6E3};
    private static final float[] INTENSITY = {0.26F, 0.52F, 1.0F};
    private static final float[] RING_X = new float[65], RING_Z = new float[65];
    private static final float[] TUBE_X = new float[9], TUBE_Y = new float[9];
    static {
        for (int i = 0; i <= 64; i++) {
            RING_X[i] = (float) Math.cos(i * Math.PI * 2 / 64);
            RING_Z[i] = (float) Math.sin(i * Math.PI * 2 / 64);
        }
        for (int i = 0; i <= 8; i++) {
            TUBE_X[i] = (float) Math.cos(i * Math.PI * 2 / 8);
            TUBE_Y[i] = (float) Math.sin(i * Math.PI * 2 / 8);
        }
    }
    private static final Map<SmartEnergyEmitterBlockEntity, Mesh> CACHE = new WeakHashMap<>();
    private static int renderedRays, renderedChips, renderedPillars;
    private final net.minecraft.client.renderer.block.BlockRenderDispatcher blocks;
    private static Frustum frustum;
    private record Quad(float ax, float az, float bx, float bz, float bottom, float top,
                        float alphaBottom, float alphaTop, float u0, float u1, float v0, float v1, int layer) {}
    private record RayMesh(SmartIslandEnergy.Ray ray, List<Quad> quads) {}
    private record Chip(float angle, float radius, float drop, float size, float phase, boolean fractured) {}
    private record Mesh(List<SmartIslandEnergy.Ray> source, List<RayMesh> rays, List<Chip> chips) {}

    public SmartIslandEnergyRenderer(BlockEntityRendererProvider.Context context) { blocks = context.getBlockRenderDispatcher(); }
    @SubscribeEvent public static void frame(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            renderedRays = 0; renderedChips = 0; renderedPillars = 0; frustum = event.getFrustum();
        }
    }
    public static void clear() { CACHE.clear(); SmartEnergySurfaceLight.clear(); frustum = null; renderedRays = 0; renderedChips = 0; renderedPillars = 0; }
    @Override public boolean shouldRenderOffScreen(SmartEnergyEmitterBlockEntity emitter) { return true; }
    @Override public int getViewDistance() { return SmartIslandEnergy.VIEW_DISTANCE; }
    @Override public boolean shouldRender(SmartEnergyEmitterBlockEntity emitter, Vec3 camera) {
        return !emitter.rays().isEmpty() && emitter.getRenderBoundingBox().distanceToSqr(camera)
                < (double) getViewDistance() * getViewDistance();
    }

    @Override public void render(SmartEnergyEmitterBlockEntity emitter, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        if (emitter.getLevel() == null || emitter.rays().isEmpty() || renderedRays >= 64
                || frustum != null && !frustum.isVisible(emitter.getRenderBoundingBox())) { return; }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distance = Math.sqrt(emitter.getRenderBoundingBox().distanceToSqr(camera));
        float fade = Mth.clamp((float) ((getViewDistance() - distance) / 48), 0, 1);
        if (fade <= 0) { return; }
        Mesh mesh = CACHE.get(emitter);
        if (mesh == null || mesh.source() != emitter.rays()) {
            mesh = mesh(emitter.rays()); CACHE.put(emitter, mesh);
        }
        double time = emitter.getLevel().getGameTime() + partialTick;
        Matrix4f matrix = pose.last().pose();
        for (RayMesh ray : mesh.rays()) {
            if (renderedRays >= 64) { break; }
            renderedRays++;
            float pulse = (float) (0.9 + 0.06 * Math.sin(time * 0.045 + ray.ray().phase())
                    + 0.04 * Math.sin(time * 0.017 + ray.ray().phase() * 2));
            float scroll = (float) ((time * 0.0125) % 1);
            int ringStep = distance < 96 ? 1 : distance < 160 ? 2 : 4;
            var ringOrigin = ray.ray().origin();
            pose.pushPose();
            pose.translate(ringOrigin.x, ringOrigin.y, ringOrigin.z);
            pose.mulPose(Axis.YP.rotation((float) (time * 0.0135 + ray.ray().phase())));
            pose.translate(-ringOrigin.x, -ringOrigin.y, -ringOrigin.z);
            var ringMatrix = pose.last().pose();
            var solid = buffers.getBuffer(EnergyType.SOLID);
            solidBeam(solid, matrix, ray.ray(), pulse);
            ring(solid, ringMatrix, ringOrigin, -1.2F, 2.05F, 0.11F, 0xFF4C69, pulse, false, ringStep, true);
            ring(solid, ringMatrix, ringOrigin, -0.6F, 1.7F, 0.10F, 0xFF4C69, pulse, true, ringStep, true);
            var vertices = buffers.getBuffer(EnergyType.TYPE);
            if (distance < 96) {
                ring(vertices, ringMatrix, ringOrigin, -1.2F, 2.05F, 0.22F, 0xE51B50, pulse * fade * 0.16F, false, 2, false);
                ring(vertices, ringMatrix, ringOrigin, -0.6F, 1.7F, 0.17F, 0xE51B50, pulse * fade * 0.10F, true, 2, false);
            }
            pose.popPose();
            for (Quad quad : ray.quads()) {
                int color = COLORS[quad.layer()];
                float intensity = INTENSITY[quad.layer()] * pulse * fade;
                // Two halves per ribbon: transparent outer edge, luminous center, transparent outer edge.
                float left = quad.u0() == 0 ? 0 : 1, right = quad.u1() == 1 ? 0 : 1;
                vertex(vertices, matrix, quad.ax(), quad.bottom(), quad.az(), quad.u0(), quad.v0() + scroll,
                        color, quad.alphaBottom() * intensity * left);
                vertex(vertices, matrix, quad.bx(), quad.bottom(), quad.bz(), quad.u1(), quad.v0() + scroll,
                        color, quad.alphaBottom() * intensity * right);
                vertex(vertices, matrix, quad.bx(), quad.top(), quad.bz(), quad.u1(), quad.v1() + scroll,
                        color, quad.alphaTop() * intensity * right);
                vertex(vertices, matrix, quad.ax(), quad.top(), quad.az(), quad.u0(), quad.v1() + scroll,
                        color, quad.alphaTop() * intensity * left);
            }
        }
        if (distance < 80) { SmartEnergySurfaceLight.render(emitter, pose, buffers, blocks, distance); }
        if (distance < 128) {
            var origin = emitter.rays().get(0).origin();
            for (int pillar = 0; pillar < 2 && renderedPillars < 128; pillar++) {
                renderedPillars++;
                // Opposite miniature columns orbit 50% faster than the surrounding rock fragments.
                double angle = time * 0.0135 + emitter.rays().get(0).phase() + pillar * Math.PI;
                pose.pushPose();
                pose.translate(origin.x + Math.cos(angle) * 2.85,
                        origin.y - 4.8 + Math.sin(time * 0.025 + emitter.rays().get(0).phase()) * 0.12,
                        origin.z + Math.sin(angle) * 2.85);
                pose.mulPose(Axis.YP.rotation((float) -angle));
                for (int part = 0; part < 4; part++) {
                    boolean cap = part == 0 || part == 3;
                    pose.pushPose();
                    pose.translate(0, part == 0 ? -2.3 : part == 3 ? 2.3 : part == 1 ? -1.0 : 1.0, 0);
                    pose.scale(cap ? 1.5F : 1.1F, cap ? 0.6F : 2.0F, cap ? 1.5F : 1.1F);
                    pose.translate(-0.5, -0.5, -0.5);
                    blocks.renderSingleBlock((cap ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_PILLAR.get())
                            .defaultBlockState(), pose, buffers, 0xD000D0,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                    pose.popPose();
                }
                pose.popPose();
            }
            for (Chip chip : mesh.chips()) {
                if (renderedChips >= 192) { break; }
                renderedChips++;
                double angle = chip.angle() + time * 0.009;
                pose.pushPose();
                pose.translate(origin.x + Math.cos(angle) * chip.radius(),
                        origin.y - chip.drop() + Math.sin(time * 0.025 + chip.phase()) * 0.35,
                        origin.z + Math.sin(angle) * chip.radius());
                pose.mulPose(Axis.YP.rotationDegrees((float) (time * 0.6 + chip.phase() * 60)));
                pose.mulPose(Axis.XP.rotationDegrees(28 + (float) Math.sin(chip.phase()) * 20));
                pose.mulPose(Axis.ZP.rotationDegrees(38 + (float) Math.sin(time * 0.015 + chip.phase()) * 18));
                pose.scale(chip.size(), chip.size(), chip.size()); pose.translate(-0.5, -0.5, -0.5);
                blocks.renderSingleBlock(ModBlocks.SMART_FLOATING_STONE.get().defaultBlockState(), pose, buffers, 0xC000C0,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
    }

    private static void ring(VertexConsumer vertices, Matrix4f matrix, Vec3 origin, float height,
            float radius, float width, int color, float alpha, boolean broken, int step, boolean opaque) {
        // An eight-sided tube around the circumference, with real vertical and radial thickness.
        for (int i = 0; i < 64; i += step) {
            if (broken && i % 16 >= 12) { continue; }
            for (int section = 0; section < 8; section++) {
                float shading = 0.72F + 0.28F * Math.max(0, TUBE_Y[section]);
                tubeVertex(vertices, matrix, origin, height, radius, width, i, section, color, alpha * shading, opaque);
                tubeVertex(vertices, matrix, origin, height, radius, width, i + step, section, color, alpha * shading, opaque);
                tubeVertex(vertices, matrix, origin, height, radius, width, i + step, section + 1, color, alpha * shading, opaque);
                tubeVertex(vertices, matrix, origin, height, radius, width, i, section + 1, color, alpha * shading, opaque);
                if (broken && (i % 16 == 0 || (i + step) % 16 == 12)) {
                    int end = i % 16 == 0 ? i : i + step;
                    float x = (float) origin.x + RING_X[end] * radius, y = (float) origin.y + height;
                    float z = (float) origin.z + RING_Z[end] * radius;
                    surfaceVertex(vertices, matrix, x, y, z, color, alpha * 0.7F, opaque);
                    tubeVertex(vertices, matrix, origin, height, radius, width, end, section, color, alpha * 0.7F, opaque);
                    tubeVertex(vertices, matrix, origin, height, radius, width, end, section + 1, color, alpha * 0.7F, opaque);
                    surfaceVertex(vertices, matrix, x, y, z, color, alpha * 0.7F, opaque);
                }
            }
        }
    }
    private static void tubeVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 origin, float height,
            float radius, float width, int around, int section, int color, float alpha, boolean opaque) {
        float radial = radius + TUBE_X[section] * width;
        surfaceVertex(vertices, matrix, (float) origin.x + RING_X[around] * radial,
                (float) origin.y + height + TUBE_Y[section] * width,
                (float) origin.z + RING_Z[around] * radial, color, alpha, opaque);
    }

    private static void surfaceVertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, float z,
            int color, float intensity, boolean opaque) {
        if (!opaque) { vertex(vertices, matrix, x, y, z, 0, 0, color, intensity); return; }
        float brightness = Mth.clamp(intensity, 0.55F, 1);
        vertices.vertex(matrix, x, y, z).color((int) ((color >> 16 & 255) * brightness),
                (int) ((color >> 8 & 255) * brightness), (int) ((color & 255) * brightness), 255).endVertex();
    }

    private static void solidBeam(VertexConsumer vertices, Matrix4f matrix, SmartIslandEnergy.Ray ray, float pulse) {
        float solidLength = Math.min(10, ray.length());
        int segments = 10;
        float x = (float) ray.origin().x, z = (float) ray.origin().z, top = (float) ray.origin().y;
        // Keep the broad luminous halo, but make its opaque occluder much less visually dominant.
        float radius = ray.coreWidth() * 0.22F;
        // Closed sixteen-sided core: no gaps between crossed planes and no visibility through its center.
        for (int segment = 0; segment < segments; segment++) {
            float a = solidLength * segment / segments, b = solidLength * (segment + 1) / segments;
            float ra = radius * Mth.clamp((solidLength - a) / 2.5F, 0, 1);
            float rb = radius * Mth.clamp((solidLength - b) / 2.5F, 0, 1);
            for (int side = 0; side < 64; side += 4) {
                // Unshaded near-white occluder: no colored facets or brightness bands resembling a solid pipe.
                surfaceVertex(vertices, matrix, x + RING_X[side] * ra, top - a, z + RING_Z[side] * ra, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side + 4] * ra, top - a, z + RING_Z[side + 4] * ra, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side + 4] * rb, top - b, z + RING_Z[side + 4] * rb, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side] * rb, top - b, z + RING_Z[side] * rb, 0xFFF9FC, 1, true);
                if (segment == 0) {
                    surfaceVertex(vertices, matrix, x, top, z, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side] * radius, top, z + RING_Z[side] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side + 4] * radius, top, z + RING_Z[side + 4] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x, top, z, 0xFFF9FC, 1, true);
                }
            }
        }
    }

    private static Mesh mesh(List<SmartIslandEnergy.Ray> rays) {
        var meshes = new ArrayList<RayMesh>();
        for (var ray : rays) {
            var quads = new ArrayList<Quad>();
            var cuts = new TreeSet<Float>();
            int segments = Math.max(6, Math.min(24, (int) Math.ceil(ray.length() / 4)));
            for (int i = 0; i <= segments; i++) { cuts.add(ray.length() * i / segments); }
            if (ray.gapStart() >= 0) { cuts.add(ray.gapStart()); cuts.add(ray.gapEnd()); }
            Float previous = null;
            for (float end : cuts) {
                if (previous == null) { previous = end; continue; }
                float start = previous; previous = end;
                if (ray.gapStart() >= 0 && start >= ray.gapStart() && end <= ray.gapEnd()) { continue; }
                for (int layer = 0; layer < 3; layer++) {
                    float width = layer == 0 ? ray.haloWidth() : layer == 1 ? ray.coreWidth() * 2.1F : ray.coreWidth() * 1.4F;
                    for (int plane = 0; plane < 3; plane++) {
                        float dx = (float) Math.cos(plane * Math.PI / 3 + ray.phase()) * width * 0.5F;
                        float dz = (float) Math.sin(plane * Math.PI / 3 + ray.phase()) * width * 0.5F;
                        for (int half = 0; half < 2; half++) {
                            float a = half == 0 ? -1 : 0, b = half == 0 ? 0 : 1;
                            quads.add(new Quad((float) ray.origin().x + a * dx, (float) ray.origin().z + a * dz,
                                    (float) ray.origin().x + b * dx, (float) ray.origin().z + b * dz,
                                    (float) ray.origin().y - end, (float) ray.origin().y - start,
                                    endFade(ray, end), endFade(ray, start), half * 0.5F, (half + 1) * 0.5F,
                                    end / 8, start / 8, layer));
                        }
                    }
                }
            }
            meshes.add(new RayMesh(ray, List.copyOf(quads)));
        }
        var random = RandomSource.create(Float.floatToIntBits(rays.get(0).phase()) ^ 0x4348495053L);
        var chips = new ArrayList<Chip>();
        int count = 8 + random.nextInt(4);
        for (int i = 0; i < count; i++) {
            chips.add(new Chip(random.nextFloat() * 6.283185F, 0.7F + random.nextFloat() * 0.3F,
                    0.8F + random.nextFloat() * 7.2F,
                    0.45F + random.nextFloat() * 0.40F, random.nextFloat() * 6.283185F, random.nextBoolean()));
        }
        return new Mesh(rays, List.copyOf(meshes), List.copyOf(chips));
    }
    private static float endFade(SmartIslandEnergy.Ray ray, float distance) {
        float fade = Math.min(distance / 2.5F, (ray.length() - distance) / 4);
        if (ray.gapStart() >= 0) {
            fade = Math.min(fade, distance <= ray.gapStart() ? (ray.gapStart() - distance) / 1.6F
                    : (distance - ray.gapEnd()) / 1.6F);
        }
        return Mth.clamp(fade, 0, 1);
    }
    private static void vertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, float z,
            float u, float v, int color, float alpha) {
        // The moving energy bands are procedural; no beacon texture or rectangular sprite is used.
        float flow = 0.94F + 0.06F * (float) Math.sin(v * Math.PI * 2);
        vertices.vertex(matrix, x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255,
                (int) (Mth.clamp(alpha * flow, 0, 1) * 255)).endVertex();
    }
    private static final class EnergyType extends RenderType {
        static final RenderType SOLID = create("smart_island_energy_core", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                        .setTransparencyState(NO_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE).createCompositeState(false));
        static final RenderType TYPE = create("smart_island_energy", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        private EnergyType() {
            super("smart_island_energy", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                    4096, false, false, () -> {}, () -> {});
        }
    }
}

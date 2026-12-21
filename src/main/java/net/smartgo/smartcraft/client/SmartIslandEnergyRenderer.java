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
            float edge = Math.max(Math.abs(RING_X[i]), Math.abs(RING_Z[i]));
            RING_X[i] /= edge;
            RING_Z[i] /= edge;
        }
        for (int i = 0; i <= 8; i++) {
            TUBE_X[i] = (float) Math.cos(i * Math.PI * 2 / 8);
            TUBE_Y[i] = (float) Math.sin(i * Math.PI * 2 / 8);
            float edge = Math.max(Math.abs(TUBE_X[i]), Math.abs(TUBE_Y[i]));
            TUBE_X[i] /= edge;
            TUBE_Y[i] /= edge;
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
    public static void clear() { CACHE.clear(); REACH.clear(); SmartEnergySurfaceLight.clear(); frustum = null; renderedRays = 0; renderedChips = 0; renderedPillars = 0; }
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
        var rays = reaching(emitter);
        Mesh mesh = CACHE.get(emitter);
        if (mesh == null || mesh.source() != rays) {
            mesh = mesh(rays); CACHE.put(emitter, mesh);
        }
        double time = emitter.getLevel().getGameTime() + partialTick;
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
            solidBeam(solid, ringMatrix, ray.ray(), pulse);
            ring(solid, ringMatrix, ringOrigin, -1.2F, 2.05F, 0.11F, 0xFF4C69, pulse, false, ringStep, true);
            ring(solid, ringMatrix, ringOrigin, -0.6F, 1.7F, 0.10F, 0xFF4C69, pulse, true, ringStep, true);
            var vertices = buffers.getBuffer(EnergyType.TYPE);
            if (distance < 96) {
                ring(vertices, ringMatrix, ringOrigin, -1.2F, 2.05F, 0.22F, 0xE51B50, pulse * fade * 0.16F, false, 2, false);
                ring(vertices, ringMatrix, ringOrigin, -0.6F, 1.7F, 0.17F, 0xE51B50, pulse * fade * 0.10F, true, 2, false);
            }
            for (Quad quad : ray.quads()) {
                int color = COLORS[quad.layer()];
                float intensity = INTENSITY[quad.layer()] * pulse * fade;
                // Two halves per ribbon: transparent outer edge, luminous center, transparent outer edge.
                float left = quad.u0() == 0 ? 0 : 1, right = quad.u1() == 1 ? 0 : 1;
                vertex(vertices, ringMatrix, quad.ax(), quad.bottom(), quad.az(), quad.u0(), quad.v0() + scroll,
                        color, quad.alphaBottom() * intensity * left);
                vertex(vertices, ringMatrix, quad.bx(), quad.bottom(), quad.bz(), quad.u1(), quad.v0() + scroll,
                        color, quad.alphaBottom() * intensity * right);
                vertex(vertices, ringMatrix, quad.bx(), quad.top(), quad.bz(), quad.u1(), quad.v1() + scroll,
                        color, quad.alphaTop() * intensity * right);
                vertex(vertices, ringMatrix, quad.ax(), quad.top(), quad.az(), quad.u0(), quad.v1() + scroll,
                        color, quad.alphaTop() * intensity * left);
            }
            pose.popPose();
        }
        if (distance < 80) { SmartEnergySurfaceLight.render(emitter, pose, buffers, blocks, distance); }
        if (distance < 128) {
            var origin = emitter.rays().get(0).origin();
            for (int pillar = 0; pillar < 2 && renderedPillars < 128; pillar++) {
                renderedPillars++;
                // Original columns and orbit, with a modest increase in rotation speed.
                double angle = time * 0.0165 + emitter.rays().get(0).phase() + pillar * Math.PI;
                pose.pushPose();
                pose.translate(origin.x + Math.cos(angle) * 2.85,
                        origin.y - 3.8 + Math.sin(time * 0.025 + emitter.rays().get(0).phase()) * 0.12,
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
        // Square perimeter and square tube profile retain Minecraft's angular silhouette.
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
        float solidLength = ray.length() + 1.5F;
        int segments = Math.max(1, (int) Math.ceil(solidLength / 4));
        float x = (float) ray.origin().x, z = (float) ray.origin().z, top = (float) ray.origin().y + 1.5F;
        // Full-height opaque core, born inside the island; preserve its existing width.
        float radius = ray.coreWidth() * 0.22F;
        // Closed square core rotates with the surrounding square energy shells.
        for (int segment = 0; segment < segments; segment++) {
            float a = solidLength * segment / segments, b = solidLength * (segment + 1) / segments;
            float ra = radius;
            float rb = radius;
            for (int side = 0; side < 64; side += 16) {
                // Unshaded near-white occluder: no colored facets or brightness bands resembling a solid pipe.
                surfaceVertex(vertices, matrix, x + RING_X[side] * ra, top - a, z + RING_Z[side] * ra, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side + 16] * ra, top - a, z + RING_Z[side + 16] * ra, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side + 16] * rb, top - b, z + RING_Z[side + 16] * rb, 0xFFF9FC, 1, true);
                surfaceVertex(vertices, matrix, x + RING_X[side] * rb, top - b, z + RING_Z[side] * rb, 0xFFF9FC, 1, true);
                if (segment == 0) {
                    surfaceVertex(vertices, matrix, x, top, z, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side] * radius, top, z + RING_Z[side] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side + 16] * radius, top, z + RING_Z[side + 16] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x, top, z, 0xFFF9FC, 1, true);
                }
                if (segment == segments - 1) {
                    float bottom = top - solidLength;
                    surfaceVertex(vertices, matrix, x, bottom, z, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side] * radius, bottom, z + RING_Z[side] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x + RING_X[side + 16] * radius, bottom, z + RING_Z[side + 16] * radius, 0xFFF9FC, 1, true);
                    surfaceVertex(vertices, matrix, x, bottom, z, 0xFFF9FC, 1, true);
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
                    for (int plane = 0; plane < 4; plane++) {
                        float ax = RING_X[plane * 16] * width * 0.5F;
                        float az = RING_Z[plane * 16] * width * 0.5F;
                        float bx = RING_X[(plane + 1) * 16] * width * 0.5F;
                        float bz = RING_Z[(plane + 1) * 16] * width * 0.5F;
                        for (int half = 0; half < 2; half++) {
                            float a = half * 0.5F, b = (half + 1) * 0.5F;
                            quads.add(new Quad((float) ray.origin().x + Mth.lerp(a, ax, bx), (float) ray.origin().z + Mth.lerp(a, az, bz),
                                    (float) ray.origin().x + Mth.lerp(b, ax, bx), (float) ray.origin().z + Mth.lerp(b, az, bz),
                                    (float) ray.origin().y - end, (float) ray.origin().y - start + (start == 0 ? 1.5F : 0),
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
        int count = 12 + random.nextInt(5);
        for (int i = 0; i < count; i++) {
            // Wide beneath the island, narrowing down toward a point: an inverted triangle in profile.
            float depth = i / (float) (count - 1);
            float drop = 1.8F + depth * 7.0F * 0.75F;
            float radius = (2.6F + (1 - depth) * 3.2F + random.nextFloat() * 0.35F) * 0.75F;
            chips.add(new Chip(i * 2.399963F + random.nextFloat() * 0.25F, radius, drop,
                    0.40F + random.nextFloat() * 0.32F, random.nextFloat() * 6.283185F, random.nextBoolean()));
        }
        return new Mesh(rays, List.copyOf(meshes), List.copyOf(chips));
    }
    /**
     * The rays stop at the first block they meet, going one block into it (the user's choice: not through everything).
     * Solid blocks and fluids stop them; grass, flowers and other blocks without collision do not. Rechecked every
     * second, so a block placed under a ray (or removed) changes it; the list stays the same object while nothing
     * changes, so the cached mesh is kept.
     */
    private static List<SmartIslandEnergy.Ray> reaching(SmartEnergyEmitterBlockEntity emitter) {
        var level = emitter.getLevel();
        var known = REACH.get(emitter);
        long now = level.getGameTime();
        if (known != null && known.source() == emitter.rays() && now - known.checked() < 20) return known.rays();
        var rays = new ArrayList<SmartIslandEnergy.Ray>();
        boolean same = known != null && known.source() == emitter.rays();
        for (int i = 0; i < emitter.rays().size(); i++) {
            var ray = emitter.rays().get(i);
            float length = SmartIslandEnergy.reach(level, emitter.getBlockPos(), ray);
            if (same && Math.abs(known.rays().get(i).length() - length) > 1.0E-3F) same = false;
            rays.add(new SmartIslandEnergy.Ray(ray.origin(), length, ray.coreWidth(), ray.haloWidth(), ray.phase(),
                    ray.gapStart() >= 0 && ray.gapStart() < length ? ray.gapStart() : -1,
                    ray.gapStart() >= 0 && ray.gapStart() < length ? Math.min(ray.gapEnd(), length) : -1));
        }
        var result = same ? known.rays() : List.copyOf(rays);
        REACH.put(emitter, new Reach(emitter.rays(), result, now));
        return result;
    }
    private record Reach(List<SmartIslandEnergy.Ray> source, List<SmartIslandEnergy.Ray> rays, long checked) {}
    private static final Map<SmartEnergyEmitterBlockEntity, Reach> REACH = new WeakHashMap<>();

    private static float endFade(SmartIslandEnergy.Ray ray, float distance) {
        float fade = 1; // Uniform ends: neither the island outlet nor the bottom tapers to a point.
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

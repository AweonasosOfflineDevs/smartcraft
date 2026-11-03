package net.smartgo.smartcraft.client;

import java.util.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;
import net.minecraftforge.client.model.data.ModelData;

/** Bounded, textured light reflection on the base. Purely visual; does not change server light or mob spawning. */
public final class SmartEnergySurfaceLight {
    private static final double RADIUS = 4.8;
    private record LitBlock(BlockPos pos, BlockState state, float intensity) {}
    private record Patch(long tick, List<LitBlock> blocks) {}
    private static final Map<SmartEnergyEmitterBlockEntity, Patch> CACHE = new WeakHashMap<>();
    public static void clear() { CACHE.clear(); }

    public static void render(SmartEnergyEmitterBlockEntity emitter, PoseStack pose, MultiBufferSource buffers,
            BlockRenderDispatcher renderer, double distance) {
        var level = emitter.getLevel();
        if (level == null || emitter.rays().isEmpty()) { return; }
        long tick = level.getGameTime();
        var patch = CACHE.get(emitter);
        if (patch == null || tick < patch.tick() || tick - patch.tick() >= 10) {
            Vec3 point = emitter.rays().get(0).origin().add(emitter.getBlockPos().getX(),
                    emitter.getBlockPos().getY() - 0.4, emitter.getBlockPos().getZ());
            var found = new ArrayList<LitBlock>();
            BlockPos center = BlockPos.containing(point);
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
                if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) { continue; }
                double d = Math.sqrt(pos.distToCenterSqr(point));
                if (d >= RADIUS) { continue; }
                var state = level.getBlockState(pos);
                if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || !state.isSolidRender(level, pos)) { continue; }
                boolean exposed = false;
                for (Direction side : Direction.values()) {
                    BlockPos neighbor = pos.relative(side);
                    if (level.hasChunk(neighbor.getX() >> 4, neighbor.getZ() >> 4)
                            && !level.getBlockState(neighbor).isSolidRender(level, neighbor)) { exposed = true; break; }
                }
                if (exposed) { found.add(new LitBlock(pos.immutable(), state, (float) Math.pow(1 - d / RADIUS, 1.15))); }
            }
            found.sort(Comparator.comparingDouble(block -> -block.intensity()));
            patch = new Patch(tick, List.copyOf(found.subList(0, Math.min(64, found.size()))));
            CACHE.put(emitter, patch);
        }
        if (patch.blocks().isEmpty()) { return; }
        float distanceFade = Mth.clamp((float) ((80 - distance) / 20), 0, 1);
        var tint = new LitVertices(buffers.getBuffer(LightType.TYPE));
        MultiBufferSource litBuffers = ignored -> tint;
        for (LitBlock block : patch.blocks()) {
            if (!level.getBlockState(block.pos()).equals(block.state())) { continue; }
            tint.opacity = Mth.clamp(block.intensity() * 1.8F, 0, 1) * distanceFade;
            pose.pushPose();
            pose.translate(block.pos().getX() - emitter.getBlockPos().getX(),
                    block.pos().getY() - emitter.getBlockPos().getY(), block.pos().getZ() - emitter.getBlockPos().getZ());
            renderer.renderSingleBlock(block.state(), pose, litBuffers, 0xF000F0,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, LightType.TYPE);
            pose.popPose();
        }
    }

    private static final class LitVertices implements VertexConsumer {
        final VertexConsumer target;
        float opacity;
        LitVertices(VertexConsumer target) { this.target = target; }
        @Override public VertexConsumer vertex(double x, double y, double z) { target.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int red, int green, int blue, int alpha) {
            target.color(red, (int) (green * 0.86F), (int) (blue * 0.94F), (int) (alpha * opacity)); return this;
        }
        @Override public VertexConsumer uv(float u, float v) { target.uv(u, v); return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { target.overlayCoords(u, v); return this; }
        @Override public VertexConsumer uv2(int u, int v) { target.uv2(240, 240); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { target.normal(x, y, z); return this; }
        @Override public void endVertex() { target.endVertex(); }
        @Override public void defaultColor(int red, int green, int blue, int alpha) { target.defaultColor(red, green, blue, (int) (alpha * opacity)); }
        @Override public void unsetDefaultColor() { target.unsetDefaultColor(); }
    }
    private static final class LightType extends RenderType {
        static final RenderType TYPE = create("smart_energy_surface_light", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 4096, false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).setOverlayState(OVERLAY)
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING).createCompositeState(false));
        private LightType() { super("smart_energy_surface_light", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 4096, false, false, () -> {}, () -> {}); }
    }
}

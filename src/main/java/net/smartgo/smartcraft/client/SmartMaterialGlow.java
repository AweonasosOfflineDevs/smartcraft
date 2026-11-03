package net.smartgo.smartcraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.fluid.ModFluids;
import net.smartgo.smartcraft.fluid.SmartWaterColor;
import org.joml.Matrix4f;

/** Water-only surface glow. Crystals use their standard baked material without a distance-based pass. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartMaterialGlow {
    private static final ResourceLocation STILL = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/smart_water_still");
    private static final ResourceLocation FLOW = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "block/smart_water_flow");
    private record Emitter(BlockPos pos, int[] colors) {}
    private static ClientLevel world;
    private static final Map<SectionPos, List<Emitter>> sections = new HashMap<>();
    private static final ArrayDeque<SectionPos> queue = new ArrayDeque<>();
    private static List<Emitter> visible = List.of();
    private static SectionPos focus;
    private static int ticks;

    public static void clear() {
        world = null; focus = null; ticks = 0; sections.clear(); queue.clear(); visible = List.of();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { return; }
        if (!ModFluids.USE_ADDITIVE_WATER_GLOW) { if (world != null) { clear(); } return; }
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) { if (world != null) { clear(); } return; }
        if (world != level) { clear(); world = level; }
        SectionPos center = SectionPos.of(minecraft.gameRenderer.getMainCamera().getBlockPosition());
        ticks++;
        if (!center.equals(focus) || queue.isEmpty()) {
            focus = center;
            sections.keySet().removeIf(section -> Math.abs(section.x() - center.x()) > 2
                    || Math.abs(section.y() - center.y()) > 2 || Math.abs(section.z() - center.z()) > 2);
            List<SectionPos> pending = new ArrayList<>();
            for (int x = -2; x <= 2; x++) {
                for (int y = -2; y <= 2; y++) {
                    for (int z = -2; z <= 2; z++) {
                        int sy = center.y() + y;
                        if (sy >= level.getMinSection() && sy < level.getMaxSection()) {
                            pending.add(SectionPos.of(center.x() + x, sy, center.z() + z));
                        }
                    }
                }
            }
            pending.sort(Comparator.comparingInt(section -> Math.abs(section.x() - center.x())
                    + Math.abs(section.y() - center.y()) + Math.abs(section.z() - center.z())));
            queue.clear(); queue.addAll(pending);
        }
        // Amortized scanning; only loaded sections containing these materials are examined.
        for (int count = 0; count < 6 && !queue.isEmpty(); count++) { scan(level, queue.removeFirst()); }
        if (ticks % 5 == 0) {
            var camera = minecraft.gameRenderer.getMainCamera().getPosition();
            visible = sections.values().stream().flatMap(List::stream)
                    .filter(emitter -> emitter.pos().distToCenterSqr(camera) < 32 * 32)
                    .sorted(Comparator.comparingDouble(emitter -> emitter.pos().distToCenterSqr(camera)))
                    .limit(2048).toList();
        }
    }

    private static void scan(ClientLevel level, SectionPos section) {
        var chunk = level.getChunkSource().getChunk(section.x(), section.z(), ChunkStatus.FULL, false);
        if (chunk == null) { sections.remove(section); return; }
        var data = chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()));
        if (data.hasOnlyAir() || !data.maybeHas(state -> state.is(ModBlocks.SMART_WATER.get()))) {
            sections.remove(section); return;
        }
        List<Emitter> found = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    var state = data.getBlockState(x, y, z);
                    if (!state.is(ModBlocks.SMART_WATER.get())) { continue; }
                    BlockPos pos = section.origin().offset(x, y, z);
                    boolean exposed = !SmartWaterColor.isWater(level.getFluidState(pos.above()));
                    if (!exposed && state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL) >= 8) {
                        for (Direction side : Direction.Plane.HORIZONTAL) { exposed |= level.isEmptyBlock(pos.relative(side)); }
                    }
                    if (exposed) {
                        found.add(new Emitter(pos, new int[] {
                                SmartWaterColor.corner(level, pos.getX(), pos.getY(), pos.getZ()),
                                SmartWaterColor.corner(level, pos.getX(), pos.getY(), pos.getZ() + 1),
                                SmartWaterColor.corner(level, pos.getX() + 1, pos.getY(), pos.getZ() + 1),
                                SmartWaterColor.corner(level, pos.getX() + 1, pos.getY(), pos.getZ())}));
                    }
                }
            }
        }
        sections.put(section, found);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (!ModFluids.USE_ADDITIVE_WATER_GLOW) { return; }
        var minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || minecraft.level == null
                || visible.isEmpty() || event.getCamera().getFluidInCamera() != FogType.NONE) { return; }
        var level = minecraft.level;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS); RenderSystem.setShaderColor(1, 1, 1, 1);
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        try {
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            var atlas = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
            var still = atlas.apply(STILL); var flow = atlas.apply(FLOW);
            for (Emitter emitter : visible) {
                double distance = Math.sqrt(emitter.pos().distToCenterSqr(camera));
                float fade = Mth.clamp((float) ((32 - distance) / 10), 0, 1);
                if (fade <= 0) { continue; }
                var state = level.getBlockState(emitter.pos());
                if (state.is(ModBlocks.SMART_WATER.get()) && emitter.colors() != null) {
                    water(buffer, pose.last().pose(), level, emitter, still, flow, fade);
                }
            }
            Tesselator.getInstance().end();
        } finally {
            pose.popPose(); RenderSystem.depthMask(true); RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend(); RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    private static void water(BufferBuilder buffer, Matrix4f matrix, ClientLevel level, Emitter emitter,
            TextureAtlasSprite still, TextureAtlasSprite flow, float fade) {
        BlockPos pos = emitter.pos(); FluidState fluid = level.getFluidState(pos);
        double x = pos.getX(), z = pos.getZ(), y = pos.getY();
        float height = fluid.getHeight(level, pos);
        if (!SmartWaterColor.isWater(level.getFluidState(pos.above()))) {
            vertex(buffer, matrix, x, y + cornerHeight(level, pos, -1, -1) + 0.0015, z,
                    still.getU0(), still.getV0(), emitter.colors()[0], fade * 0.22F);
            vertex(buffer, matrix, x, y + cornerHeight(level, pos, -1, 1) + 0.0015, z + 1,
                    still.getU0(), still.getV1(), emitter.colors()[1], fade * 0.22F);
            vertex(buffer, matrix, x + 1, y + cornerHeight(level, pos, 1, 1) + 0.0015, z + 1,
                    still.getU1(), still.getV1(), emitter.colors()[2], fade * 0.22F);
            vertex(buffer, matrix, x + 1, y + cornerHeight(level, pos, 1, -1) + 0.0015, z,
                    still.getU1(), still.getV0(), emitter.colors()[3], fade * 0.22F);
        }
        if (fluid.is(ModFluids.FLOWING_SMART_WATER.get())
                && fluid.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (!level.isEmptyBlock(pos.relative(side))) { continue; }
                double ax, az, bx, bz;
                switch (side) {
                    case NORTH -> { ax = x; az = z - 0.001; bx = x + 1; bz = az; }
                    case SOUTH -> { ax = x + 1; az = z + 1.001; bx = x; bz = az; }
                    case EAST -> { ax = x + 1.001; az = z; bx = ax; bz = z + 1; }
                    default -> { ax = x - 0.001; az = z + 1; bx = ax; bz = z; }
                }
                int color = 0xFFFFD8E8;
                vertex(buffer, matrix, ax, y + height, az, flow.getU0(), flow.getV0(), color, fade * 0.35F);
                vertex(buffer, matrix, bx, y + height, bz, flow.getU1(), flow.getV0(), color, fade * 0.35F);
                vertex(buffer, matrix, bx, y, bz, flow.getU1(), flow.getV1(), color, fade * 0.35F);
                vertex(buffer, matrix, ax, y, az, flow.getU0(), flow.getV1(), color, fade * 0.35F);
            }
        }
    }

    private static float cornerHeight(ClientLevel level, BlockPos pos, int dx, int dz) {
        float center = height(level, pos), sideX = height(level, pos.offset(dx, 0, 0)), sideZ = height(level, pos.offset(0, 0, dz));
        if (center >= 1 || sideX >= 1 || sideZ >= 1) { return 1; }
        float sum = 0, weight = 0;
        float diagonal = sideX > 0 || sideZ > 0 ? height(level, pos.offset(dx, 0, dz)) : -1;
        if (diagonal >= 1) { return 1; }
        for (float value : new float[] {center, sideX, sideZ, diagonal}) {
            if (value < 0) { continue; }
            float multiplier = value >= 0.8F ? 10 : 1;
            sum += value * multiplier; weight += multiplier;
        }
        return weight == 0 ? 0 : sum / weight;
    }

    private static float height(ClientLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (SmartWaterColor.isWater(fluid)) {
            return SmartWaterColor.isWater(level.getFluidState(pos.above())) ? 1 : fluid.getOwnHeight();
        }
        return level.getBlockState(pos).isSolid() ? -1 : 0;
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, double x, double y, double z,
            float u, float v, int color, float alpha) {
        buffer.vertex(matrix, (float) x, (float) y, (float) z).uv(u, v)
                .color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha).endVertex();
    }
}

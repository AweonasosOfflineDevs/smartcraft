package net.smartgo.smartcraft.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.Arrays;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;

/** Exact WORLD_SURFACE_WG queries batched by noise cell, with no live chunk access or retained evaluators. */
public final class SmartNoiseHeightSampler {
    // Diagnostic reference mode is used only by the isolated profiling run configuration.
    private static final boolean REFERENCE_QUERIES = Boolean.getBoolean("smartcraft.profile.vanillaHeightQueries");
    private static final Cache<ServerLevel, Cache<Long, int[]>> CELLS = CacheBuilder.newBuilder().weakKeys().build();

    public static int height(WorldGenLevel level, int x, int z) {
        var server = level.getLevel();
        var generator = server.getChunkSource().getGenerator();
        if (REFERENCE_QUERIES || !(generator instanceof NoiseBasedChunkGenerator noise)
                || generator.getClass() != NoiseBasedChunkGenerator.class
                || noise.generatorSettings().value().isAquifersEnabled()
                || noise.generatorSettings().value().oreVeinsEnabled()) {
            return generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, server.getChunkSource().randomState());
        }
        var settings = noise.generatorSettings().value();
        var noiseSettings = settings.noiseSettings().clampToHeightAccessor(level);
        int width = noiseSettings.getCellWidth();
        int cellX = Math.floorDiv(x, width), cellZ = Math.floorDiv(z, width);
        var cache = SmartWorldgenCache.get(CELLS, server, () -> SmartWorldgenCache.bounded(8192));
        int[] heights = SmartWorldgenCache.get(cache, ChunkPos.asLong(cellX, cellZ),
                () -> sampleCell(level, settings, noiseSettings, cellX * width, cellZ * width));
        return heights[Math.floorMod(x, width) + Math.floorMod(z, width) * width];
    }

    private static int[] sampleCell(WorldGenLevel level, NoiseGeneratorSettings settings, NoiseSettings noiseSettings, int firstX, int firstZ) {
        int width = noiseSettings.getCellWidth(), cellHeight = noiseSettings.getCellHeight();
        int minCellY = Math.floorDiv(noiseSettings.minY(), cellHeight);
        int cellsY = Math.floorDiv(noiseSettings.height(), cellHeight);
        int[] heights = new int[width * width];
        Arrays.fill(heights, level.getMinBuildHeight());
        if (cellsY <= 0) { return heights; }
        boolean[] found = new boolean[heights.length];
        int remaining = heights.length;
        var lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        var sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
        // Same picker as NoiseBasedChunkGenerator.createFluidPicker in Minecraft 1.20.1.
        Aquifer.FluidPicker fluids = (x, y, z) -> y < Math.min(-54, settings.seaLevel()) ? lava : sea;
        var evaluator = new CellNoise(level, settings, noiseSettings, firstX, firstZ, fluids);
        evaluator.initializeForFirstCellX();
        try {
            evaluator.advanceCellX(0);
            for (int cellY = cellsY - 1; cellY >= 0 && remaining > 0; cellY--) {
                evaluator.selectCellYZ(cellY, 0);
                for (int offsetY = cellHeight - 1; offsetY >= 0 && remaining > 0; offsetY--) {
                    int y = (minCellY + cellY) * cellHeight + offsetY;
                    evaluator.updateForY(y, offsetY / (double) cellHeight);
                    for (int x = 0; x < width; x++) {
                        evaluator.updateForX(firstX + x, x / (double) width);
                        for (int z = 0; z < width; z++) {
                            int index = x + z * width;
                            if (found[index]) { continue; }
                            evaluator.updateForZ(firstZ + z, z / (double) width);
                            BlockState state = evaluator.state();
                            if (state == null) { state = settings.defaultBlock(); }
                            if (Heightmap.Types.WORLD_SURFACE_WG.isOpaque().test(state)) {
                                found[index] = true; heights[index] = y + 1; remaining--;
                            }
                        }
                    }
                }
            }
        } finally { evaluator.stopInterpolation(); }
        return heights;
    }

    private enum NoStructures implements DensityFunctions.BeardifierOrMarker {
        INSTANCE;
        @Override public double compute(DensityFunction.FunctionContext context) { return 0; }
        @Override public double minValue() { return 0; }
        @Override public double maxValue() { return 0; }
    }

    private static final class CellNoise extends NoiseChunk {
        CellNoise(WorldGenLevel level, NoiseGeneratorSettings settings, NoiseSettings noiseSettings, int x, int z, Aquifer.FluidPicker fluids) {
            super(1, level.getLevel().getChunkSource().randomState(), x, z, noiseSettings,
                    NoStructures.INSTANCE, settings, fluids, Blender.empty());
        }
        BlockState state() { return getInterpolatedState(); }
    }
}

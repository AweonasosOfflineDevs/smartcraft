package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

/** Surface shaping is confined to new fractured-biome columns; the shared forest noise stays intact. */
public final class SmartFracturedTerrain extends Feature<NoneFeatureConfiguration> {
    private static final com.google.common.cache.Cache<net.minecraft.server.level.ServerLevel, Planning> PLANNING =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    private static final class Planning {
        final com.google.common.cache.Cache<Long, Boolean> biomes = SmartWorldgenCache.bounded(32768);
        final com.google.common.cache.Cache<Long, Float> blends = SmartWorldgenCache.bounded(16384);
        final com.google.common.cache.Cache<Long, Integer> heights = SmartWorldgenCache.bounded(16384);
    }
    private static Planning planning(WorldGenLevel level) {
        return SmartWorldgenCache.get(PLANNING, level.getLevel(), Planning::new);
    }

    /** Shared y=64 noise-biome query at its actual four-block resolution. */
    public static boolean isFracturedBiome(WorldGenLevel level, int x, int z) {
        int quartX = x >> 2, quartZ = z >> 2;
        return SmartWorldgenCache.get(planning(level).biomes,
                net.minecraft.world.level.ChunkPos.asLong(quartX, quartZ), () -> {
                    var server = level.getLevel();
                    return server.getChunkSource().getGenerator().getBiomeSource()
                            .getNoiseBiome(quartX, 16, quartZ, server.getChunkSource().randomState().sampler()).is(BIOME);
                });
    }
    public static final int DARKGOCUM_LEVEL = 67;
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_fractured_lands"));
    public record Column(int height, int soilDepth, boolean fault) {}

    public SmartFracturedTerrain() { super(NoneFeatureConfiguration.CODEC); }

    public static Column profile(long seed, int x, int z) {
        double wx = x + noise(seed, x, z, 53) * 13, wz = z + noise(seed + 1, x, z, 53) * 13;
        double broad = noise(seed + 2, wx, wz, 96);
        // Continuous rolling plateaus instead of quantized fourteen-block terraces.
        double mesa = 85 + broad * 20 + noise(seed + 8, wx, wz, 43) * 3;
        double canyon = Math.abs(noise(seed + 3, wx, wz, 68));
        double shoulder = smooth((canyon - 0.035) / 0.27);
        double floor = 43 + noise(seed + 4, x, z, 31) * 4;
        int top = (int) Math.round(Mth.lerp(shoulder, floor, mesa) + noise(seed + 5, x, z, 7) * 1.2);
        double fissure = Math.abs(noise(seed + 6, x, z, 24));
        boolean fault = fissure < 0.045;
        if (fault && canyon > 0.16) { top -= (int) Math.round((1 - fissure / 0.045) * 4); }
        double soil = noise(seed + 7, x, z, 19);
        int depth = soil > 0.25 ? 3 : soil < -0.3 ? 1 : 2;
        return new Column(Mth.clamp(top, 35, 125), depth, fault);
    }

    /** Fade the new relief into existing terrain at a biome boundary, never writing forest columns. */
    public static int targetHeight(WorldGenLevel level, int x, int z, int original) {
        return Math.round(Mth.lerp(boundaryBlend(level, x, z), original, profile(level.getSeed(), x, z).height()));
    }

    private static float boundaryBlend(WorldGenLevel level, int x, int z) {
        return SmartWorldgenCache.get(planning(level).blends, net.minecraft.world.level.ChunkPos.asLong(x, z),
                () -> computeBlend(level, x, z));
    }

    private static float computeBlend(WorldGenLevel level, int x, int z) {
        float blend = 1;
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            for (int distance : new int[] {2, 4, 8}) {
                if (!isFracturedBiome(level, x + direction.getStepX() * distance, z + direction.getStepZ() * distance)) {
                    blend = Math.min(blend, distance / 10F); break;
                }
            }
        }
        return blend * blend * (3 - 2 * blend);
    }

    public static int baseHeight(WorldGenLevel level, int x, int z) {
        return SmartWorldgenCache.get(planning(level).heights, net.minecraft.world.level.ChunkPos.asLong(x, z), () -> {
            float blend = boundaryBlend(level, x, z);
            int height = profile(level.getSeed(), x, z).height();
            // Interior columns fully replace vanilla relief, making its expensive density scan irrelevant.
            if (blend == 1) { return height; }
            int original = SmartNoiseHeightSampler.height(level, x, z) - 1;
            return Math.round(Mth.lerp(blend, original, height));
        });
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        var cursor = new BlockPos.MutableBlockPos();
        BlockState stone = ModBlocks.SMART_STONE.get().defaultBlockState();
        BlockState pavement = ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState();
        BlockState darkWater = ModBlocks.DARKGOCUM.get().defaultBlockState();
        boolean changed = false;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                if (!level.getBiome(new BlockPos(x, 64, z)).is(BIOME)) { continue; }
                int oldTop = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                Column column = profile(level.getSeed(), x, z);
                int top = Math.round(Mth.lerp(boundaryBlend(level, x, z), oldTop, column.height()));
                int bottom = Math.max(level.getMinBuildHeight() + 6, Math.min(oldTop, top) - 10);
                int highest = Math.max(oldTop, top);
                boolean safe = highest + 1 < level.getMaxBuildHeight();
                for (int y = bottom; safe && y <= highest; y++) {
                    var state = level.getBlockState(cursor.set(x, y, z));
                    if (!state.isAir() && !natural(state) && !state.is(Blocks.LAVA)) { safe = false; }
                }
                if (!safe) { continue; }
                BlockState surface = surface(level.getSeed(), x, z);
                BlockState belowSurface = subsurface(level.getSeed(), x, z);
                for (int y = bottom; y <= highest; y++) {
                    BlockPos pos = cursor.set(x, y, z);
                    BlockState state;
                    if (y > top) { state = Blocks.AIR.defaultBlockState(); }
                    else if (y == top) { state = surface; }
                    else if (y > top - column.soilDepth()) { state = belowSurface; }
                    else if (column.fault() && y >= top - 3) { state = pavement; }
                    else { state = stone; }
                    if (!level.getBlockState(pos).equals(state)) { level.setBlock(pos.immutable(), state, 2); changed = true; }
                }
                // Flood only empty space above the shaped valley floor, keeping solid terrain intact.
                for (int y = top + 1; y <= Math.min(DARKGOCUM_LEVEL, level.getMaxBuildHeight() - 1); y++) {
                    BlockPos pos = cursor.set(x, y, z);
                    if (level.isEmptyBlock(pos)) {
                        level.setBlock(pos.immutable(), darkWater, 2);
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    public static boolean natural(BlockState state) {
        return state.is(ModBlocks.SMART_STONE.get()) || state.is(ModBlocks.SMART_FRACTURED_SOIL.get())
                || state.is(ModBlocks.SMART_FLOATING_STONE.get())
                || state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get()) || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get())
                || state.is(ModBlocks.SMART_RUINED_METAL.get())
                || state.is(ModBlocks.SMART_FRACTURED_STONE.get()) || state.is(ModBlocks.SMART_CRUST.get()) || state.is(ModBlocks.SMART_ASH.get());
    }

    public static boolean isSurface(BlockState state) {
        return state.is(ModBlocks.SMART_FRACTURED_SOIL.get()) || state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get())
                || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get()) || state.is(ModBlocks.SMART_RUINED_METAL.get());
    }

    /** Independent seeded choice at each surface coordinate keeps materials finely interwoven. */
    public static BlockState surface(long seed, int x, int z) {
        // Do not use interpolated spatial noise here: it creates visible same-material patches.
        // Coordinate hashing gives each block an independent, repeatable roll across chunk borders.
        double roll = unit(seed + 23, x, z);
        return (roll < 0.40 ? ModBlocks.SMART_FRACTURED_SOIL.get()
                : roll < 0.70 ? ModBlocks.SMART_BROKEN_PAVEMENT.get()
                : roll < 0.90 ? ModBlocks.SMART_ANCIENT_PAVEMENT.get()
                : ModBlocks.SMART_RUINED_METAL.get()).defaultBlockState();
    }

    /** Preserve the previous subsurface materials: the new mix changes only the exposed top block. */
    private static BlockState subsurface(long seed, int x, int z) {
        double variation = noise(seed + 19, x, z, 5);
        double soilWeight = 0.40 + variation * 0.06;
        double pavementWeight = 0.30 - variation * 0.03;
        double roll = unit(seed + 23, x, z);
        return (roll < soilWeight ? ModBlocks.SMART_FRACTURED_SOIL.get()
                : roll < soilWeight + pavementWeight ? ModBlocks.SMART_ANCIENT_PAVEMENT.get()
                : ModBlocks.SMART_BROKEN_PAVEMENT.get()).defaultBlockState();
    }

    public static double noise(long seed, double x, double z, double scale) {
        double px = x / scale, pz = z / scale;
        int ix = Mth.floor(px), iz = Mth.floor(pz);
        double u = smooth(px - ix), v = smooth(pz - iz);
        return Mth.lerp(v, Mth.lerp(u, unit(seed, ix, iz), unit(seed, ix + 1, iz)),
                Mth.lerp(u, unit(seed, ix, iz + 1), unit(seed, ix + 1, iz + 1))) * 2 - 1;
    }
    public static double unit(long seed, int x, int z) {
        long value = seed ^ x * 341873128712L ^ z * 132897987541L;
        value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
        value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
        return ((value ^ value >>> 31) >>> 11) * 0x1.0p-53;
    }
    private static double smooth(double value) { value = Mth.clamp(value, 0, 1); return value * value * (3 - 2 * value); }
}

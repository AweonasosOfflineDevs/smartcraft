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
        int depth = noise(seed + 7, x, z, 19) > 0.25 ? 3 : noise(seed + 7, x, z, 19) < -0.3 ? 1 : 2;
        return new Column(Mth.clamp(top, 35, 125), depth, fault);
    }

    /** Fade the new relief into existing terrain at a biome boundary, never writing forest columns. */
    public static int targetHeight(WorldGenLevel level, int x, int z, int original) {
        float blend = 1;
        var server = level.getLevel();
        var source = server.getChunkSource().getGenerator().getBiomeSource();
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            for (int distance : new int[] {2, 4, 8}) {
                if (!source.getNoiseBiome((x + direction.getStepX() * distance) >> 2, 16,
                        (z + direction.getStepZ() * distance) >> 2,
                        server.getChunkSource().randomState().sampler()).is(BIOME)) {
                    blend = Math.min(blend, distance / 10F); break;
                }
            }
        }
        blend = blend * blend * (3 - 2 * blend);
        return Math.round(Mth.lerp(blend, original, profile(level.getSeed(), x, z).height()));
    }

    public static int baseHeight(WorldGenLevel level, int x, int z) {
        var server = level.getLevel();
        int original = server.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                level, server.getChunkSource().randomState()) - 1;
        return targetHeight(level, x, z, original);
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        boolean changed = false;
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                if (!level.getBiome(new BlockPos(x, 64, z)).is(BIOME)) { continue; }
                int oldTop = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                int top = targetHeight(level, x, z, oldTop);
                int bottom = Math.max(level.getMinBuildHeight() + 6, Math.min(oldTop, top) - 10);
                int highest = Math.max(oldTop, top);
                boolean safe = highest + 1 < level.getMaxBuildHeight();
                for (int y = bottom; safe && y <= highest; y++) {
                    var state = level.getBlockState(new BlockPos(x, y, z));
                    if (!state.isAir() && !natural(state) && !state.is(Blocks.LAVA)) { safe = false; }
                }
                if (!safe) { continue; }
                Column column = profile(level.getSeed(), x, z);
                BlockState surface = surface(level.getSeed(), x, z);
                BlockState belowSurface = subsurface(level.getSeed(), x, z);
                for (int y = bottom; y <= highest; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state;
                    if (y > top) { state = Blocks.AIR.defaultBlockState(); }
                    else if (y == top) { state = surface; }
                    else if (y > top - column.soilDepth()) { state = belowSurface; }
                    else if (column.fault() && y >= top - 3) { state = ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState(); }
                    else { state = ModBlocks.SMART_STONE.get().defaultBlockState(); }
                    if (!level.getBlockState(pos).equals(state)) { level.setBlock(pos, state, 2); changed = true; }
                }
            }
        }
        return changed;
    }

    public static boolean natural(BlockState state) {
        return state.is(ModBlocks.SMART_STONE.get()) || state.is(ModBlocks.SMART_FRACTURED_SOIL.get())
                || state.is(ModBlocks.SMART_FLOATING_STONE.get())
                || state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get()) || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get())
                || state.is(ModBlocks.SMART_FRACTURED_STONE.get()) || state.is(ModBlocks.SMART_CRUST.get()) || state.is(ModBlocks.SMART_ASH.get());
    }

    public static boolean isSurface(BlockState state) {
        return state.is(ModBlocks.SMART_FRACTURED_SOIL.get()) || state.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get())
                || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get());
    }

    /** Seeded block-by-block debris mix; small local biases never turn into single-material regions. */
    public static BlockState surface(long seed, int x, int z) {
        double variation = noise(seed + 19, x, z, 2.2) * 0.65 + noise(seed + 20, x, z, 1.3) * 0.35;
        double soilWeight = 0.45 + variation * 0.08;
        double brokenWeight = 0.33 - variation * 0.04;
        double roll = unit(seed + 23, x, z);
        return (roll < soilWeight ? ModBlocks.SMART_FRACTURED_SOIL.get()
                : roll < soilWeight + brokenWeight ? ModBlocks.SMART_BROKEN_PAVEMENT.get()
                : ModBlocks.SMART_ANCIENT_PAVEMENT.get()).defaultBlockState();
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

package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.smartgo.smartcraft.block.ModBlocks;

/** Each chunk builds its own slice of shared, seed-stable islands, with no distant chunk writes. */
public final class SmartFloatingIslands {
    private static final int SPACING = 64;
    private static final int REACH = 48;

    private record Island(BlockPos center, int radius, int depth, double outline, double folds, long terrainSeed) {}
    private record Cell(long seed, int x, int z) {}
    private static final com.google.common.cache.Cache<Cell, Island> ISLANDS = SmartWorldgenCache.bounded(512);

    private static Island island(long seed, int gridX, int gridZ) {
        return SmartWorldgenCache.get(ISLANDS, new Cell(seed, gridX, gridZ), () -> createIsland(seed, gridX, gridZ));
    }

    private static Island createIsland(long seed, int gridX, int gridZ) {
        RandomSource random = RandomSource.create(seed ^ ((long) gridX * 341873128712L)
                ^ ((long) gridZ * 132897987541L) ^ 0x534D415254L);
        BlockPos center = new BlockPos(gridX * SPACING + 32 + random.nextInt(17) - 8,
                95 + random.nextInt(61), gridZ * SPACING + 32 + random.nextInt(17) - 8);
        return new Island(center, 32 + random.nextInt(9), 14 + random.nextInt(9),
                random.nextDouble() * Math.PI * 2, random.nextDouble() * Math.PI * 2, random.nextLong());
    }

    /** Useful for locating the shared anchor without generating or loading neighboring chunks. */
    public static BlockPos center(long seed, int gridX, int gridZ) { return island(seed, gridX, gridZ).center(); }

    /** Recognize seeded natural island surfaces before retrofitting an explored chunk. */
    public static boolean isNaturalSurface(long seed, BlockPos pos) {
        int gx = Math.floorDiv(pos.getX(), SPACING), gz = Math.floorDiv(pos.getZ(), SPACING);
        for (int x = gx - 1; x <= gx + 1; x++) {
            for (int z = gz - 1; z <= gz + 1; z++) {
                Island island = island(seed, x, z);
                int dx = pos.getX() - island.center().getX(), dz = pos.getZ() - island.center().getZ();
                if (Math.abs(dx) > island.radius() || Math.abs(dz) > island.radius()) { continue; }
                double angle = Math.atan2(dz, dx);
                double edge = island.radius() * (0.86 + 0.08 * Math.sin(angle * 3 + island.outline())
                        + 0.04 * Math.sin(angle * 7 + island.folds())
                        + 0.02 * Math.sin(dx * 0.7 + dz * 0.6 + island.folds()));
                double distance = Math.hypot(dx, dz);
                if (distance > edge) { continue; }
                double inward = 1 - distance / edge;
                double folds = Math.sin(dx * 0.25 + island.folds()) * Math.sin(dz * 0.22 + island.outline());
                int bottom = Math.max(-island.depth(), Math.min(-1,
                        -(int) Math.round(island.depth() * Math.pow(inward, 0.75) * (1 + 0.22 * folds))));
                if (pos.getY() == island.center().getY() + surfaceHeight(island, dx, dz, inward, bottom)) { return true; }
            }
        }
        return false;
    }

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        boolean[] fractured = new boolean[256];
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            fractured[x + z * 16] = level.getBiome(cursor.set(minX + x, 64, minZ + z)).is(SmartFracturedTerrain.BIOME);
        }
        boolean placed = false;
        for (int gx = Math.floorDiv(minX - REACH, SPACING); gx <= Math.floorDiv(minX + 15 + REACH, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ - REACH, SPACING); gz <= Math.floorDiv(minZ + 15 + REACH, SPACING); gz++) {
                Island island = island(level.getSeed(), gx, gz);
                if (island.center().getY() + 17 >= level.getMaxBuildHeight()) { continue; }
                for (int x = Math.max(minX, island.center().getX() - island.radius()); x <= Math.min(minX + 15, island.center().getX() + island.radius()); x++) {
                    for (int z = Math.max(minZ, island.center().getZ() - island.radius()); z <= Math.min(minZ + 15, island.center().getZ() + island.radius()); z++) {
                        // Fractured lands use compact, separated fragments instead of the forest's broad islands.
                        if (fractured[(x - minX) + (z - minZ) * 16]) { continue; }
                        int dx = x - island.center().getX(), dz = z - island.center().getZ();
                        if (Math.abs(dx) > island.radius() || Math.abs(dz) > island.radius()) { continue; }
                        double angle = Math.atan2(dz, dx);
                        double edge = island.radius() * (0.86 + 0.08 * Math.sin(angle * 3 + island.outline())
                                + 0.04 * Math.sin(angle * 7 + island.folds())
                                + 0.02 * Math.sin(dx * 0.7 + dz * 0.6 + island.folds()));
                        double distance = Math.sqrt(dx * dx + dz * dz);
                        if (distance > edge) { continue; }
                        double inward = 1 - distance / edge;
                        double folds = Math.sin(dx * 0.25 + island.folds()) * Math.sin(dz * 0.22 + island.outline());
                        int bottom = Math.max(-island.depth(), Math.min(-1,
                                -(int) Math.round(island.depth() * Math.pow(inward, 0.75) * (1 + 0.22 * folds))));
                        int top = surfaceHeight(island, dx, dz, inward, bottom);
                        boolean anchor = dx == 0 && dz == 0;
                        if (anchor) { bottom = -island.depth(); }
                        int lowest = anchor ? bottom - 8 : bottom;
                        // Preserve terrain and structures when a floating fragment meets a mountain.
                        boolean clear = true;
                        for (int dy = lowest; dy <= top + 1; dy++) {
                            if (!level.isEmptyBlock(cursor.set(x, island.center().getY() + dy, z))) { clear = false; break; }
                        }
                        if (!clear) { continue; }
                        for (int dy = bottom; dy <= top; dy++) {
                            var block = dy == top ? ModBlocks.SMART_CRUST.get()
                                    : Math.floorMod(dx * 734287L + dz * 912931L + dy * 438289L, 9) == 0
                                    ? ModBlocks.SMART_FRACTURED_STONE.get() : ModBlocks.SMART_STONE.get();
                            level.setBlock(island.center().offset(dx, dy, dz), block.defaultBlockState(), 2);
                        }
                        if (anchor) {
                            for (int dy = 1; dy <= 8; dy++) {
                                level.setBlock(island.center().below(island.depth() + dy),
                                        (dy % 3 == 0 ? ModBlocks.SMART_RESONATOR.get() : ModBlocks.SMART_PILLAR.get()).defaultBlockState(), 2);
                            }
                        }
                        double crystalChance = noise(island.terrainSeed() + 4, dx, dz, 11) > 0 ? 0.042 : 0.012;
                        if (unitHash(island.terrainSeed() + 5, dx, dz) < crystalChance
                                && SmartWaterwaysFeature.crystalSiteAllowed(level, island.center().offset(dx, top + 1, dz))) {
                            level.setBlock(island.center().offset(dx, top + 1, dz), ModBlocks.SMART_CRYSTAL.get().defaultBlockState(), 2);
                        }
                        placed = true;
                    }
                }
            }
        }
        return SmartFracturedIslands.place(level, origin) || placed;
    }

    private static int surfaceHeight(Island island, int x, int z, double inward, int bottom) {
        long seed = island.terrainSeed();
        // Warped noise at several scales produces different hills, gullies and rough edges,
        // rather than repeating sine-wave ripples or a flat cap on every island.
        double warpedX = x + noise(seed, x, z, 23) * 5;
        double warpedZ = z + noise(seed + 1, x, z, 23) * 5;
        double broad = noise(seed + 2, warpedX, warpedZ, 19);
        double hills = noise(seed + 3, warpedX, warpedZ, 9);
        double detail = noise(seed + 6, x, z, 4);
        double interior = Math.max(0, Math.min(1, inward / 0.35));
        interior = interior * interior * (3 - 2 * interior);
        int height = (int) Math.round(1 + (broad * 7 + hills * 4 + 2) * interior + detail * 1.5);
        return Math.max(bottom + 1, Math.max(-3, Math.min(14, height)));
    }

    private static double noise(long seed, double x, double z, double scale) {
        double px = x / scale, pz = z / scale;
        int ix = (int) Math.floor(px), iz = (int) Math.floor(pz);
        double u = px - ix, v = pz - iz;
        u = u * u * u * (u * (u * 6 - 15) + 10);
        v = v * v * v * (v * (v * 6 - 15) + 10);
        double low = unitHash(seed, ix, iz) * (1 - u) + unitHash(seed, ix + 1, iz) * u;
        double high = unitHash(seed, ix, iz + 1) * (1 - u) + unitHash(seed, ix + 1, iz + 1) * u;
        return (low * (1 - v) + high * v) * 2 - 1;
    }

    private static double unitHash(long seed, int x, int z) {
        long value = seed ^ (x * 341873128712L) ^ (z * 132897987541L);
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return (value >>> 11) * 0x1.0p-53;
    }
}

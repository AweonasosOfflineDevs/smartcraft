package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** Compact fractured-biome islands. Every chunk writes only its own slice of an immutable seeded plan. */
public final class SmartFracturedIslands {
    public static final int SPACING = 96;
    public static final int MIN_TERRAIN_CLEARANCE = 6;
    public record Island(BlockPos center, int radius, int thickness, int rotation, int sides,
                         boolean ruins, boolean energy, long seed) {}
    public record Column(int bottom, int top) {}

    public static List<Island> islands(long seed, int cellX, int cellZ) {
        RandomSource random = RandomSource.create(seed ^ cellX * 341873128712L ^ cellZ * 132897987541L ^ 0x465241474D454E54L);
        if (random.nextFloat() < 0.24F) { return List.of(); }
        int count = random.nextFloat() < 0.32F ? (random.nextBoolean() ? 2 : 3) : 1;
        double angle = random.nextDouble() * Math.PI * 2;
        int cx = cellX * SPACING + 48 + random.nextInt(13) - 6;
        int cz = cellZ * SPACING + 48 + random.nextInt(13) - 6;
        int clearance = 8 + random.nextInt(5);
        var result = new ArrayList<Island>();
        for (int i = 0; i < count; i++) {
            double phase = angle + i * Math.PI * 2 / count;
            int x = cx + (count == 1 ? 0 : (int) Math.round(Math.cos(phase) * 22));
            int z = cz + (count == 1 ? 0 : (int) Math.round(Math.sin(phase) * 22));
            int radius = count == 1 ? 6 + random.nextInt(9) : 6 + random.nextInt(5);
            int variation = random.nextInt(5) - 2;
            int thickness = 5 + random.nextInt(8);
            int ground = highestGround(seed, x, z, radius);
            int rotation = random.nextInt(4), sides = 5 + random.nextInt(4);
            boolean ruins = random.nextFloat() < 0.58F;
            random.nextInt(4); // Preserve existing island shapes/seeds while enabling energy on every island.
            result.add(new Island(new BlockPos(x, ground + thickness + clearance + variation, z), radius,
                    thickness, rotation, sides, ruins, true, random.nextLong()));
        }
        return List.copyOf(result);
    }

    private static int highestGround(long seed, int x, int z, int radius) {
        int highest = Integer.MIN_VALUE;
        for (int dx = -radius - 2; dx <= radius + 2; dx += 4) {
            for (int dz = -radius - 2; dz <= radius + 2; dz += 4) {
                highest = Math.max(highest, SmartFracturedTerrain.profile(seed, x + dx, z + dz).height());
            }
        }
        return highest;
    }

    /** A polygonal, chipped outline and a shallow uneven crown over a tapered stone underside. */
    public static Column column(Island island, int x, int z) {
        double angle = Math.atan2(z, x) - island.rotation() * Math.PI / 2;
        double sector = Math.PI * 2 / island.sides();
        double local = angle - sector * Math.floor((angle + sector / 2) / sector);
        double polygon = Math.cos(Math.PI / island.sides()) / Math.cos(local);
        double edge = island.radius() * polygon * (0.95 + 0.035 * Math.sin(angle * 7 + (island.seed() & 31)));
        edge -= Math.max(0, SmartFracturedTerrain.noise(island.seed(), x, z, 3.5)) * 0.8;
        double distance = Math.hypot(x, z);
        if (distance > edge) { return null; }
        double inward = 1 - distance / edge;
        int top = inward > 0.82 ? 2 : Math.max(-1, Math.min(2, (int) Math.round(inward * 0.8
                + SmartFracturedTerrain.noise(island.seed() + 1, x, z, 6) * 1.4
                + SmartFracturedTerrain.noise(island.seed() + 2, x, z, 2.5) * 0.6)));
        // The complete rock body, including its uneven crown, stays within the chosen 5-12 block thickness.
        double lobes = 0;
        for (int i = 0; i < 3; i++) {
            double phase = island.rotation() * Math.PI / 2 + i * Math.PI * 2 / 3;
            double distanceToTip = Math.hypot(x - Math.cos(phase) * island.radius() * 0.37,
                    z - Math.sin(phase) * island.radius() * 0.37);
            lobes = Math.max(lobes, Math.max(0, 1 - distanceToTip / (island.radius() * 0.33)) * 2.5);
        }
        int bottom = Math.min(top, Math.max(3 - island.thickness(),
                -1 - (int) Math.round((island.thickness() - 4) * Math.pow(inward, 0.68) + lobes)));
        return new Column(bottom, top);
    }

    public static Map<BlockPos, BlockState> blueprint(Island island) {
        var plan = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = -island.radius(); x <= island.radius(); x++) {
            for (int z = -island.radius(); z <= island.radius(); z++) {
                Column column = column(island, x, z);
                if (column == null) { continue; }
                for (int y = column.bottom(); y <= column.top(); y++) {
                    plan.put(island.center().offset(x, y, z), ModBlocks.SMART_FLOATING_STONE.get().defaultBlockState());
                }
            }
        }
        var random = RandomSource.create(island.seed());
        // Detached chips near the rim and small rock fragments below some islands.
        int chips = 1 + random.nextInt(4);
        for (int i = 0; i < chips; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int x = (int) Math.round(Math.cos(angle) * (island.radius() + 1));
            int z = (int) Math.round(Math.sin(angle) * (island.radius() + 1));
            put(plan, island, x, -2 - random.nextInt(4), z, ModBlocks.SMART_FLOATING_STONE.get());
        }
        if (random.nextFloat() < 0.45F) {
            int fragments = 1 + random.nextInt(3);
            for (int i = 0; i < fragments; i++) {
                int x = random.nextInt(9) - 4, z = random.nextInt(9) - 4;
                int y = -island.thickness() - 4 - random.nextInt(6);
                put(plan, island, x, y, z, ModBlocks.SMART_FLOATING_STONE.get());
                if (random.nextBoolean()) { put(plan, island, x, y + 1, z, ModBlocks.SMART_FLOATING_STONE.get()); }
            }
        }
        SmartIslandArchitecture.build(plan, island);
        // A single passive controller drives every beam belonging to this island.
        if (island.energy()) {
            Column center = column(island, 0, 0);
            put(plan, island, 0, (island.ruins() ? 3 : center.top()) + 1, 0, ModBlocks.SMART_ENERGY_EMITTER.get());
        }
        return Collections.unmodifiableMap(plan);
    }

    private static void put(Map<BlockPos, BlockState> plan, Island island, int x, int y, int z, Block block) {
        plan.put(island.center().offset(x, y, z), block.defaultBlockState());
    }

    private static boolean eligible(WorldGenLevel level, Island island) {
        var server = level.getLevel();
        var source = server.getChunkSource().getGenerator().getBiomeSource();
        var sampler = server.getChunkSource().randomState().sampler();
        // Check without requesting distant chunks. The full footprint must lie within this biome.
        for (int x = -island.radius() - 2; x <= island.radius() + 2; x += 4) {
            for (int z = -island.radius() - 2; z <= island.radius() + 2; z += 4) {
                int wx = island.center().getX() + x, wz = island.center().getZ() + z;
                if (!source.getNoiseBiome(wx >> 2, 16, wz >> 2, sampler).is(SmartFracturedTerrain.BIOME)
                        || SmartFracturedTerrain.profile(level.getSeed(), wx, wz).height()
                        > island.center().getY() - island.thickness() - MIN_TERRAIN_CLEARANCE) { return false; }
            }
        }
        return island.center().getY() + 17 < level.getMaxBuildHeight();
    }

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        boolean placed = false;
        for (int gx = Math.floorDiv(minX, SPACING); gx <= Math.floorDiv(minX + 15, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ, SPACING); gz <= Math.floorDiv(minZ + 15, SPACING); gz++) {
                for (Island island : islands(level.getSeed(), gx, gz)) {
                    if (Math.abs(island.center().getX() - (minX + 7.5)) > island.radius() + 10
                            || Math.abs(island.center().getZ() - (minZ + 7.5)) > island.radius() + 10
                            || !eligible(level, island)) { continue; }
                    for (var entry : blueprint(island).entrySet()) {
                        BlockPos pos = entry.getKey();
                        if (pos.getX() < minX || pos.getX() >= minX + 16 || pos.getZ() < minZ || pos.getZ() >= minZ + 16
                                || !level.getBiome(pos).is(SmartFracturedTerrain.BIOME)) { continue; }
                        if (level.isEmptyBlock(pos)) {
                            level.setBlock(pos, entry.getValue(), 2);
                            if (entry.getValue().is(ModBlocks.SMART_ENERGY_EMITTER.get())
                                    && level.getBlockEntity(pos) instanceof net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity emitter) {
                                emitter.configureForGeneration(island);
                            }
                            placed = true;
                        }
                    }
                }
            }
        }
        return placed;
    }
}

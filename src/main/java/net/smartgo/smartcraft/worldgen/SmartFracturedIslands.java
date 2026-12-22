package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** Compact fractured-biome islands. Every chunk writes only its own slice of an immutable seeded plan. */
public final class SmartFracturedIslands {
    private record Cell(long seed, int x, int z) {}
    private record Shape(int offset, int width, Column[] columns) {}
    private static final com.google.common.cache.Cache<Cell, List<Island>> CELLS = SmartWorldgenCache.bounded(256);
    private static final com.google.common.cache.Cache<Island, Shape> SHAPES = SmartWorldgenCache.bounded(64);
    private static final com.google.common.cache.Cache<Island, Map<BlockPos, BlockState>> BLUEPRINTS = SmartWorldgenCache.bounded(64);
    private static final com.google.common.cache.Cache<net.minecraft.server.level.ServerLevel,
            com.google.common.cache.Cache<Island, SmartStructurePlan>> PLANS =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    public static final int SPACING = 96;
    public static final int MIN_TERRAIN_CLEARANCE = 6;
    public record Island(BlockPos center, int radius, int thickness, int rotation, int sides,
                         boolean ruins, boolean energy, long seed) {}
    public record Column(int bottom, int top) {}

    /** Cheap, stable interleaving: no random generator or additional noise sampling. */
    public static BlockState upperSurface(Island island, int x, int z) {
        long tile = x * 73428767L ^ z * 912931L ^ island.seed();
        return ((tile & 3) < 2 ? ModBlocks.SMART_POLISHED_STONE.get()
                : ModBlocks.SMART_ANCIENT_BRICKS.get()).defaultBlockState();
    }

    public static boolean isUpperSurface(BlockState state) {
        return state.is(ModBlocks.SMART_POLISHED_STONE.get()) || state.is(ModBlocks.SMART_ANCIENT_BRICKS.get());
    }

    public static List<Island> islands(long seed, int cellX, int cellZ) {
        return SmartWorldgenCache.get(CELLS, new Cell(seed, cellX, cellZ), () -> createIslands(seed, cellX, cellZ));
    }

    private static List<Island> createIslands(long seed, int cellX, int cellZ) {
        RandomSource random = RandomSource.create(seed ^ cellX * 341873128712L ^ cellZ * 132897987541L ^ 0x465241474D454E54L);
        if (random.nextFloat() < 0.14F) { return List.of(); }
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
            int radius = count == 1 ? 8 + random.nextInt(9) : 8 + random.nextInt(5);
            int variation = random.nextInt(5) - 2;
            int thickness = Math.min(5 + random.nextInt(8), Math.max(5, radius - 4)) + 2 + (radius & 1);
            int rotation = random.nextInt(4), sides = 5 + random.nextInt(4);
            boolean ruins = random.nextFloat() < 0.58F;
            random.nextInt(4); // Preserve existing island shapes/seeds while enabling energy on every island.
            long islandSeed = random.nextLong();
            if (count == 1 && radius >= 14 && ruins && Math.floorMod(islandSeed, 13) == 0) {
                radius = 18 + Math.floorMod(islandSeed / 13, 3);
            }
            int ground = highestGround(seed, x, z, radius);
            result.add(new Island(new BlockPos(x, ground + thickness + clearance + variation, z), radius,
                    thickness, rotation, sides, ruins, true, islandSeed));
        }
        return List.copyOf(result);
    }

    /** The highest terrain under the island, or the Darkgocum over it: an island above a lake floats over its surface. */
    private static int highestGround(long seed, int x, int z, int radius) {
        int highest = SmartFracturedTerrain.DARKGOCUM_LEVEL;
        for (int dx = -radius - 2; dx <= radius + 2; dx += 4) {
            for (int dz = -radius - 2; dz <= radius + 2; dz += 4) {
                highest = Math.max(highest, SmartFracturedTerrain.profile(seed, x + dx, z + dz).height());
            }
        }
        return highest;
    }

    /** A polygonal, chipped outline and a shallow uneven crown over a tapered stone underside. */
    public static Column column(Island island, int x, int z) {
        int offset = island.radius() + 1;
        if (Math.abs(x) > offset || Math.abs(z) > offset) { return null; }
        Shape shape = SmartWorldgenCache.get(SHAPES, island, () -> {
            int width = offset * 2 + 1;
            Column[] columns = new Column[width * width];
            for (int dx = -offset; dx <= offset; dx++) {
                for (int dz = -offset; dz <= offset; dz++) {
                    columns[(dx + offset) * width + dz + offset] = computeColumn(island, dx, dz);
                }
            }
            return new Shape(offset, width, columns);
        });
        return shape.columns()[(x + shape.offset()) * shape.width() + z + shape.offset()];
    }

    private static Column computeColumn(Island island, int x, int z) {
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
        // Nearly linear sides converge on one short central point, rather than a blunt multi-lobed base.
        double roughness = SmartFracturedTerrain.noise(island.seed() + 3, x, z, 4) * 0.35 * (1 - inward);
        int bottom = Math.min(top, Math.max(3 - island.thickness(),
                (int) Math.round(1 - (island.thickness() - 2) * inward + roughness)));
        return new Column(bottom, top);
    }

    public static Map<BlockPos, BlockState> blueprint(Island island) {
        return SmartWorldgenCache.get(BLUEPRINTS, island, () -> createBlueprint(island));
    }
    /** Exact planned-block collision check; no neighboring chunks are requested. */
    public static boolean conflictsWithSurfaceRuins(WorldGenLevel level,Map<BlockPos,BlockState> ruins){
        if(ruins.isEmpty())return false;
        int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE,minY=Integer.MAX_VALUE,maxY=Integer.MIN_VALUE;
        for(var p:ruins.keySet()){minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());minY=Math.min(minY,p.getY());maxY=Math.max(maxY,p.getY());}
        for(int gx=Math.floorDiv(minX-64,SPACING);gx<=Math.floorDiv(maxX+64,SPACING);gx++)
            for(int gz=Math.floorDiv(minZ-64,SPACING);gz<=Math.floorDiv(maxZ+64,SPACING);gz++)
                for(var island:islands(level.getSeed(),gx,gz)){
                    int margin=island.radius()+8;
                    if(island.center().getX()+margin<minX||island.center().getX()-margin>maxX
                            ||island.center().getZ()+margin<minZ||island.center().getZ()-margin>maxZ
                            ||island.center().getY()-island.thickness()-14>maxY||island.center().getY()+46<minY||!eligible(level,island))continue;
                    var plan=blueprint(island);
                    for(var p:ruins.keySet())if(plan.containsKey(p))return true;
                }
        return false;
    }

    private static Map<BlockPos, BlockState> createBlueprint(Island island) {
        var plan = new LinkedHashMap<BlockPos, BlockState>();
        for (int x = -island.radius(); x <= island.radius(); x++) {
            for (int z = -island.radius(); z <= island.radius(); z++) {
                Column column = column(island, x, z);
                if (column == null) { continue; }
                for (int y = column.bottom(); y <= column.top(); y++) {
                    BlockState state = y == column.top() ? upperSurface(island, x, z)
                            : ModBlocks.SMART_FLOATING_STONE.get().defaultBlockState();
                    if (y == column.bottom() && (x != 0 || z != 0) && column.bottom() < column.top()) {
                        boolean step = false;
                        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                            var neighbor = column(island, x + side.getStepX(), z + side.getStepZ());
                            if (neighbor == null || neighbor.bottom() > column.bottom()) { step = true; break; }
                        }
                        if (step) {
                            state = ModBlocks.SMART_FLOATING_STONE_SLAB.get().defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                                            net.minecraft.world.level.block.state.properties.SlabType.TOP);
                        }
                    }
                    plan.put(island.center().offset(x, y, z), state);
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
        // Check without requesting distant chunks. The full footprint must lie within this biome.
        for (int x = -island.radius() - 2; x <= island.radius() + 2; x += 4) {
            for (int z = -island.radius() - 2; z <= island.radius() + 2; z += 4) {
                int wx = island.center().getX() + x, wz = island.center().getZ() + z;
                if (!SmartFracturedTerrain.isFracturedBiome(level, wx, wz)
                        || SmartFracturedTerrain.profile(level.getSeed(), wx, wz).height()
                        > island.center().getY() - island.thickness() - MIN_TERRAIN_CLEARANCE) { return false; }
            }
        }
        int headroom = SmartMonumentalTower.isSelected(island) ? SmartMonumentalTower.plan(island).height() + 5
                : island.ruins() && island.radius() >= 13 && Math.floorMod(island.seed(), 4) == 0 ? 24 : 17;
        return island.center().getY() + headroom < level.getMaxBuildHeight();
    }

    public static Map<BlockPos, BlockState> findMonumentalTower(WorldGenLevel level, BlockPos origin) {
        int cx = Math.floorDiv(origin.getX(), SPACING), cz = Math.floorDiv(origin.getZ(), SPACING);
        for (int radius = 0; radius <= 48; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) { continue; }
                    int gx = cx + dx, gz = cz + dz;
                    if (!SmartFracturedTerrain.isFracturedBiome(level, gx * SPACING + 48, gz * SPACING + 48)) { continue; }
                    for (Island island : islands(level.getSeed(), gx, gz)) {
                        if (!SmartMonumentalTower.isSelected(island) || !eligible(level, island)) { continue; }
                        var actual = blueprint(island);
                        var tower = SmartMonumentalTower.plan(island);
                        if (tower.chests().stream().allMatch(chest -> actual.containsKey(chest.pos())
                                && actual.get(chest.pos()).is(Blocks.CHEST))) { return tower.blocks(); }
                    }
                }
            }
        }
        return Map.of();
    }

    public static boolean place(WorldGenLevel level, BlockPos origin) {
        int minX = origin.getX() & ~15, minZ = origin.getZ() & ~15;
        var cache = SmartWorldgenCache.get(PLANS, level.getLevel(), () -> SmartWorldgenCache.bounded(96));
        boolean placed = false;
        for (int gx = Math.floorDiv(minX, SPACING); gx <= Math.floorDiv(minX + 15, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ, SPACING); gz <= Math.floorDiv(minZ + 15, SPACING); gz++) {
                for (Island island : islands(level.getSeed(), gx, gz)) {
                    if (Math.abs(island.center().getX() - (minX + 7.5)) > island.radius() + 10
                            || Math.abs(island.center().getZ() - (minZ + 7.5)) > island.radius() + 10) { continue; }
                    var plan = SmartWorldgenCache.get(cache, island,
                            () -> new SmartStructurePlan(eligible(level, island) ? blueprint(island) : Map.of()));
                    boolean tower = SmartMonumentalTower.isSelected(island);
                    for (var entry : plan.slice(minX >> 4, minZ >> 4)) {
                        BlockPos pos = entry.getKey();
                        if (!level.getBiome(pos).is(SmartFracturedTerrain.BIOME)) { continue; }
                        if (level.isEmptyBlock(pos)) {
                            level.setBlock(pos, entry.getValue(), 2);
                            if (tower && (entry.getValue().is(Blocks.CHEST) || entry.getValue().is(Blocks.SPAWNER))) {
                                SmartMonumentalTower.initialize(level, pos, island);
                            }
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

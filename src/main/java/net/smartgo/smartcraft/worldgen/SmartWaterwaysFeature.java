package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.fluid.ModFluids;

/** Shared lake nodes and terrain-checked river links, built one chunk at a time. */
public final class SmartWaterwaysFeature extends Feature<NoneFeatureConfiguration> {
    public static final int SPACING = 72;
    private static final int REACH = 160;
    // Lake centers: [14,58] relative to the cell; endpoints add at most 72.
    // Curve displacement <=22, tributary <=12, rounding <=1 and bank <=5.5.
    // [-28,172] conservatively encloses every possible layout, before sampling any heights.
    private static final int MIN_COURSE_OFFSET = -28;
    private static final int MAX_COURSE_OFFSET = 172;
    private static final com.google.common.cache.Cache<ServerLevel, com.google.common.cache.Cache<Long, List<Course>>> CACHE =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    private static final com.google.common.cache.Cache<ServerLevel, com.google.common.cache.Cache<Long, Column[]>> TILES =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    private static final com.google.common.cache.Cache<ServerLevel, com.google.common.cache.Cache<Long, Integer>> HEIGHTS =
            com.google.common.cache.CacheBuilder.newBuilder().weakKeys().build();
    private record Bounds(int minX, int maxX, int minZ, int maxZ) {}
    private static final com.google.common.cache.Cache<Course, Bounds> BOUNDS = SmartWorldgenCache.bounded(2048);
    public record Course(List<BlockPos> points, double lakeRadius, long shapeSeed, boolean brook) {
        public Course(List<BlockPos> points, double lakeRadius, long shapeSeed) { this(points, lakeRadius, shapeSeed, false); }
    }
    public record Column(int waterY, int depth, boolean water) {}
    private record Lake(BlockPos center, double radius, long seed) {}

    public SmartWaterwaysFeature() { super(NoneFeatureConfiguration.CODEC); }

    /** Height samples come from the noise generator, never neighboring live chunks. */
    private static Lake lake(long seed, int gx, int gz, IntBinaryOperator height) {
        RandomSource random = RandomSource.create(seed ^ gx * 341873128712L ^ gz * 132897987541L ^ 0x5741544552L);
        int cx = gx * SPACING + SPACING / 2 + random.nextInt(25) - 12;
        int cz = gz * SPACING + SPACING / 2 + random.nextInt(25) - 12;
        int lowest = height.applyAsInt(cx, cz);
        int originalX = cx, originalZ = cz;
        for (int x = -10; x <= 10; x += 10) {
            for (int z = -10; z <= 10; z += 10) {
                int sample = height.applyAsInt(originalX + x, originalZ + z);
                if (sample < lowest) { lowest = sample; cx = originalX + x; cz = originalZ + z; }
            }
        }
        double radius = random.nextInt(4) == 0 ? 12 + random.nextInt(5) : 19 + random.nextInt(7);
        double originalRadius = radius;
        int water = lowest - 1;
        // Shrink or reject exposed hilltop basins instead of spilling them over cliffs.
        boolean enclosed = false;
        for (int lowering = 0; lowering <= 4 && !enclosed; lowering += 2) {
          water = lowest - 1 - lowering;
          radius = originalRadius;
          while (radius >= 8 && !enclosed) {
            enclosed = true;
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI * 2 / 12;
                int x = cx + (int) Math.round(Math.cos(angle) * (radius + 2));
                int z = cz + (int) Math.round(Math.sin(angle) * (radius + 2) * 0.8);
                if (height.applyAsInt(x, z) - 1 < water - 1) { enclosed = false; break; }
            }
            if (!enclosed) { radius -= 3; }
          }
        }
        return new Lake(new BlockPos(cx, water, cz), enclosed ? radius : 0, random.nextLong());
    }

    /** Neighboring regions agree on the same lake positions, levels and connecting channels. */
    public static List<Course> layout(long seed, int gx, int gz, IntBinaryOperator height) {
        Lake origin = lake(seed, gx, gz, height);
        List<Course> result = new ArrayList<>();
        if (origin.radius() < 8 || origin.center().getY() < 22 || origin.center().getY() > 260) { return List.of(); }
        result.add(new Course(List.of(origin.center()), origin.radius(), origin.seed()));
        for (int direction = 0; direction < 3; direction++) {
            Lake end = lake(seed, gx + (direction != 1 ? 1 : 0), gz + (direction != 0 ? 1 : 0), height);
            // Link similar elevations; steep cliffs keep their separate lakes instead of forced falls.
            if (end.radius() < 8 || Math.abs(origin.center().getY() - end.center().getY()) > 8) { continue; }
            double dx = end.center().getX() - origin.center().getX(), dz = end.center().getZ() - origin.center().getZ();
            double length = Math.hypot(dx, dz);
            for (int attempt = 0; attempt < 6; attempt++) {
                List<BlockPos> points = new ArrayList<>();
                boolean suitable = true;
                for (int i = 0; i <= 24; i++) {
                    double t = i / 24.0;
                    double bend = Math.sin(t * Math.PI) * Math.sin(t * Math.PI * 3 + attempt * 2.1) * (7 + attempt * 3);
                    int x = (int) Math.round(origin.center().getX() + dx * t - dz / length * bend);
                    int z = (int) Math.round(origin.center().getZ() + dz * t + dx / length * bend);
                    int water = (int) Math.floor(Mth.lerp(t, origin.center().getY(), end.center().getY()));
                    int ground = height.applyAsInt(x, z) - 1;
                    if (ground < water - 2 || ground > water + 12) { suitable = false; break; }
                    if (i % 3 == 0) {
                        int bankX = (int) Math.round(-dz / length * 5), bankZ = (int) Math.round(dx / length * 5);
                        if (height.applyAsInt(x + bankX, z + bankZ) - 1 < water - 2
                                || height.applyAsInt(x - bankX, z - bankZ) - 1 < water - 2) { suitable = false; break; }
                    }
                    points.add(new BlockPos(x, water, z));
                }
                if (suitable) {
                    // Main east/south channels and a narrower diagonal tributary share lake nodes.
                    result.add(new Course(List.copyOf(points), 0, origin.seed() ^ end.seed(), direction == 2));
                    if (direction == 0) {
                        // Two arms split off and rejoin the main river, making actual confluences.
                        int from = 5, to = 19;
                        for (int arm : new int[] {-1, 1}) {
                            List<BlockPos> tributary = new ArrayList<>();
                            boolean valid = true;
                            for (int k = from; k <= to; k++) {
                                double u = (k - from) / (double) (to - from);
                                double offset = Math.sin(u * Math.PI) * 12 * arm;
                                BlockPos main = points.get(k);
                                int x = main.getX() + (int) Math.round(-dz / length * offset);
                                int z = main.getZ() + (int) Math.round(dx / length * offset);
                                int ground = height.applyAsInt(x, z) - 1;
                                if (ground < main.getY() - 2 || ground > main.getY() + 12) { valid = false; break; }
                                tributary.add(new BlockPos(x, main.getY(), z));
                            }
                            if (valid) { result.add(new Course(List.copyOf(tributary), 0, origin.seed() + arm, true)); }
                        }
                    }
                    break;
                }
            }
        }
        return List.copyOf(result);
    }

    public static Column column(Course course, int x, int z) {
        Bounds bounds = bounds(course);
        if (x < bounds.minX() || x > bounds.maxX() || z < bounds.minZ() || z > bounds.maxZ()) { return null; }
        BlockPos lake = course.points().get(course.points().size() - 1);
        double dx = x - lake.getX(), dz = z - lake.getZ();
        double angle = Math.atan2(dz, dx);
        double edge = course.lakeRadius() * (1 + 0.1 * Math.sin(angle * 3 + (course.shapeSeed() & 255))
                + 0.05 * Math.sin(angle * 7));
        double lakeDistance = edge > 0 ? Math.sqrt(dx * dx + dz * dz / 0.64) / edge : Double.POSITIVE_INFINITY;
        int maximumDepth = course.lakeRadius() >= 18 ? 8 + Math.floorMod(course.shapeSeed(), 5) : 4 + Math.floorMod(course.shapeSeed(), 3);
        Column result = lakeDistance < 1.14 ? new Column(lake.getY(),
                Math.max(1, (int) Math.round(maximumDepth * (1 - lakeDistance * lakeDistance))), lakeDistance < 0.93) : null;
        double closest = Double.MAX_VALUE;
        for (int i = 1; i < course.points().size(); i++) {
            BlockPos a = course.points().get(i - 1), b = course.points().get(i);
            // Widest possible river plus its bank is 5.5 blocks; this only skips impossible hits.
            if (x < Math.min(a.getX(), b.getX()) - 6 || x > Math.max(a.getX(), b.getX()) + 6
                    || z < Math.min(a.getZ(), b.getZ()) - 6 || z > Math.max(a.getZ(), b.getZ()) + 6) { continue; }
            double sx = b.getX() - a.getX(), sz = b.getZ() - a.getZ();
            double t = Mth.clamp(((x - a.getX()) * sx + (z - a.getZ()) * sz) / Math.max(1, sx * sx + sz * sz), 0, 1);
            double px = a.getX() + sx * t, pz = a.getZ() + sz * t;
            double distance = Math.hypot(x - px, z - pz);
            double width = (course.brook() ? 1.4 : 3.8) + (course.brook() ? 0.25 : 0.6)
                    * Math.sin((i + t) * 0.5 + (course.shapeSeed() & 31));
            if (distance <= width + 1.1 && distance < closest) {
                closest = distance;
                int centerDepth = course.brook() ? 2 + (int) (course.shapeSeed() & 1)
                        : 6 + (int) Math.round(Math.sin((i + t) * 0.45 + (course.shapeSeed() & 31)));
                int bankDepth = course.brook() ? 1 : 3 + (int) (course.shapeSeed() & 1);
                float edgeBlend = Mth.clamp((float) ((distance / width - 0.30) / 0.40), 0, 1);
                int depth = Math.round(Mth.lerp(edgeBlend, centerDepth, bankDepth));
                Column stream = new Column((int) Math.floor(Mth.lerp(t, a.getY(), b.getY())), depth, distance < width);
                if (result == null || !result.water()) { result = stream; }
            }
        }
        return result;
    }

    private static Bounds bounds(Course course) {
        return SmartWorldgenCache.get(BOUNDS, course, () -> {
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            // Lake edge modulation <=1.15 and distance cutoff 1.14: 1.32 is conservative.
            int margin = Math.max(6, (int) Math.ceil(course.lakeRadius() * 1.32) + 1);
            for (var point : course.points()) {
                minX = Math.min(minX, point.getX() - margin); maxX = Math.max(maxX, point.getX() + margin);
                minZ = Math.min(minZ, point.getZ() - margin); maxZ = Math.max(maxZ, point.getZ() + margin);
            }
            return new Bounds(minX, maxX, minZ, maxZ);
        });
    }

    private static List<Course> courses(WorldGenLevel level, int gx, int gz) {
        ServerLevel server = level.getLevel();
        var cache = SmartWorldgenCache.get(CACHE, server, () -> SmartWorldgenCache.bounded(1024));
        var heights = SmartWorldgenCache.get(HEIGHTS, server, () -> SmartWorldgenCache.bounded(32768));
        long key = net.minecraft.world.level.ChunkPos.asLong(gx, gz);
        return SmartWorldgenCache.get(cache, key, () -> layout(level.getSeed(), gx, gz, (x, z) ->
                SmartWorldgenCache.get(heights, net.minecraft.world.level.ChunkPos.asLong(x, z), () ->
                        SmartNoiseHeightSampler.height(level, x, z))));
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        boolean placed = false;
        Column[] planned = plannedChunk(level, minX >> 4, minZ >> 4);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                Column column = planned[x + z * 16];
                if (column != null) { placed |= carveColumn(level, minX + x, minZ + z, column); }
            }
        }
        return placed;
    }

    private static Column[] plannedChunk(WorldGenLevel level, int chunkX, int chunkZ) {
        var cache = SmartWorldgenCache.get(TILES, level.getLevel(), () -> SmartWorldgenCache.bounded(1024));
        return SmartWorldgenCache.get(cache, net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ),
                () -> planChunk(level, chunkX << 4, chunkZ << 4));
    }

    private static Column[] planChunk(WorldGenLevel level, int minX, int minZ) {
        Column[] planned = new Column[256];
        for (int gx = Math.floorDiv(minX - REACH, SPACING); gx <= Math.floorDiv(minX + 15 + REACH, SPACING); gx++) {
            for (int gz = Math.floorDiv(minZ - REACH, SPACING); gz <= Math.floorDiv(minZ + 15 + REACH, SPACING); gz++) {
                if (!cellCanReachChunk(gx, gz, minX, minZ)) { continue; }
                List<Course> candidates = courses(level, gx, gz);
                for (Course candidate : candidates) {
                    Bounds bounds = bounds(candidate);
                    for (int x = Math.max(minX, bounds.minX()); x <= Math.min(minX + 15, bounds.maxX()); x++) {
                        for (int z = Math.max(minZ, bounds.minZ()); z <= Math.min(minZ + 15, bounds.maxZ()); z++) {
                            Column column = column(candidate, x, z);
                            if (column != null) { planned[(x - minX) + (z - minZ) * 16] = merge(planned[(x - minX) + (z - minZ) * 16], column); }
                        }
                    }
                }
            }
        }
        return planned;
    }

    public static boolean cellCanReachChunk(int gx, int gz, int minX, int minZ) {
        long x = (long) gx * SPACING, z = (long) gz * SPACING;
        return x + MIN_COURSE_OFFSET <= (long) minX + 15 && x + MAX_COURSE_OFFSET >= minX
                && z + MIN_COURSE_OFFSET <= (long) minZ + 15 && z + MAX_COURSE_OFFSET >= minZ;
    }

    private static Column merge(Column a, Column b) {
        if (a == null) { return b; }
        if (a.water() != b.water()) { return a.water() ? a : b; }
        return new Column(Math.min(a.waterY(), b.waterY()), Math.max(a.depth(), b.depth()), a.water());
    }

    /** Used by both ground and island crystals, including water reserved across chunk borders. */
    public static boolean crystalSiteAllowed(WorldGenLevel level, BlockPos pos) {
        if (!ModBlocks.SMART_CRYSTAL.get().defaultBlockState().canSurvive(level, pos)) { return false; }
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -4; y <= 0; y++) {
                    if (!level.getFluidState(pos.offset(x, y, z)).isEmpty()) { return false; }
                }
            }
        }
        return !reservedForWater(level, pos, 4);
    }

    public static boolean reservedForWater(WorldGenLevel level, BlockPos pos, int headroom) {
        if (!level.getLevel().dimension().equals(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART)
                || !level.getBiome(pos).is(AweonasoGrooveWaterFeature.GROOVE)) { return false; }
        Column column = plannedChunk(level, pos.getX() >> 4, pos.getZ() >> 4)[(pos.getX() & 15) + (pos.getZ() & 15) * 16];
        return column != null && pos.getY() >= column.waterY() - column.depth()
                && pos.getY() <= column.waterY() + headroom;
    }

    public static void removeUnsupportedCrystal(WorldGenLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_CRYSTAL.get()) && !state.canSurvive(level, pos)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), level instanceof ServerLevel ? 3 : 2);
        }
    }

    public static boolean carveColumn(WorldGenLevel level, int x, int z, Column column) {
        int water = column.waterY();
        if (water < 22 || water > 260) { return false; }
        int highest = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        int surface = highest;
        while (surface > highest - 24 && decoration(level.getBlockState(new BlockPos(x, surface, z)))) { surface--; }
        if (surface < water - 2 || surface > water + 12) { return false; }
        BlockPos ground = new BlockPos(x, surface, z);
        if (!natural(level.getBlockState(ground))) { return false; }
        // Keep existing water connected; do not build dry retaining rings through a sea or another lake.
        if (!column.water() && level.getBlockState(ground).is(ModBlocks.SMART_WATER.get())) { return false; }
        int bed = water - column.depth();
        // A sealed two-block bed prevents basins draining into caves or lava below.
        for (int y = bed - 1; y <= Math.max(highest, water + 1); y++) {
            BlockPos pos = new BlockPos(x, y, z);
            var state = level.getBlockState(pos);
            if (!state.isAir() && !natural(state) && !decoration(state)) { return false; }
        }
        for (int y = bed - 1; y <= Math.max(highest, water + 1); y++) {
            BlockPos pos = new BlockPos(x, y, z);
            var state = !column.water() ? (y <= water ? ModBlocks.SMART_STONE.get() : ModBlocks.SMART_CRUST.get()).defaultBlockState()
                    : y <= bed ? ModBlocks.SMART_STONE.get().defaultBlockState()
                    : y <= water ? ModBlocks.SMART_WATER.get().defaultBlockState() : Blocks.AIR.defaultBlockState();
            // Leave banks at their natural height unless a low spot needs sealing.
            if (!column.water() && y > water + 1) { continue; }
            level.setBlock(pos, state, 2);
            if (column.water() && y == water) { level.scheduleTick(pos, ModFluids.SMART_WATER.get(), 5); }
        }
        removeUnsupportedCrystal(level, new BlockPos(x, Math.max(highest, water + 1) + 1, z));
        return true;
    }

    private static boolean decoration(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(ModBlocks.SMART_CRYSTAL.get()) || state.is(ModBlocks.SMART_CRIMSON_LOG.get())
                || state.is(ModBlocks.SMART_CRIMSON_LEAVES.get()) || state.is(ModBlocks.SMART_CRIMSON_SAPLING.get());
    }

    private static boolean natural(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(ModBlocks.SMART_STONE.get()) || state.is(ModBlocks.SMART_CRUST.get())
                || state.is(ModBlocks.SMART_ASH.get()) || state.is(ModBlocks.SMART_FRACTURED_STONE.get())
                || state.is(ModBlocks.SMART_WATER.get());
    }
}

package net.smartgo.smartcraft.worldgen;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;

/** One species with procedural, asymmetric crowns and connected, harvestable branches. */
public final class SmartCrimsonTreeFeature extends Feature<NoneFeatureConfiguration> {
    public static final int VARIANTS = 5;
    private static final Direction[] LEAF_NEIGHBORS = Direction.values();

    public SmartCrimsonTreeFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        BlockPos base = context.origin();
        if (!ModBlocks.SMART_CRIMSON_SAPLING.get().defaultBlockState().canSurvive(level, base)) { return false; }
        if (!SmartWaterwaysFeature.crystalSiteAllowed(level, base)) { return false; }
        // Keep dense groves from merging adjacent trunks into giant wooden walls.
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-2, 0, -2), base.offset(2, 2, 2))) {
            if (level.getBlockState(pos).is(ModBlocks.SMART_CRIMSON_LOG.get())) { return false; }
        }
        var plan = blueprint(base, context.random(), context.random().nextInt(VARIANTS));
        // Root flares follow the local ground instead of hanging over slopes.
        plan.entrySet().removeIf(entry -> entry.getKey().getY() == base.getY() && !entry.getKey().equals(base)
                && (!level.getBlockState(entry.getKey().below()).isFaceSturdy(level, entry.getKey().below(), Direction.UP)
                    || !replaceable(level.getBlockState(entry.getKey()))));
        // Check the entire woody skeleton before changing anything. Never cut through terrain or buildings.
        for (var entry : plan.entrySet()) {
            if (level.isOutsideBuildHeight(entry.getKey())) { return false; }
            if (!level.getFluidState(entry.getKey()).isEmpty()
                    || SmartWaterwaysFeature.reservedForWater(level, entry.getKey(), 14)) { return false; }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                var fluid = level.getFluidState(entry.getKey().relative(side));
                if (fluid.is(net.smartgo.smartcraft.fluid.ModFluids.FLOWING_SMART_WATER.get())
                        && fluid.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING)) { return false; }
            }
            if (entry.getValue().is(ModBlocks.SMART_CRIMSON_LOG.get())
                    && !replaceable(level.getBlockState(entry.getKey()))) { return false; }
        }
        for (var entry : plan.entrySet()) {
            if (replaceable(level.getBlockState(entry.getKey()))) {
                level.setBlock(entry.getKey(), entry.getValue(), 19);
            }
        }
        return true;
    }

    private static boolean replaceable(BlockState state) {
        return state.isAir() || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.is(ModBlocks.SMART_CRIMSON_LEAVES.get()) || state.is(ModBlocks.SMART_CRIMSON_SAPLING.get());
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos base, RandomSource random, int variant) {
        if (variant < 0 || variant >= VARIANTS) { throw new IllegalArgumentException("Unknown tree variant"); }
        Map<BlockPos, BlockState> logs = new LinkedHashMap<>(), leaves = new LinkedHashMap<>();
        int height = 7 + random.nextInt(3);
        Direction lean = Direction.from2DDataValue(random.nextInt(4));
        BlockPos trunk = base;
        log(logs, trunk, Direction.Axis.Y);
        for (int y = 1; y <= height; y++) {
            int bend = y >= 3 ? 1 : 0;
            if (y >= height - 1 && (variant == 3 || variant == 1)) { bend++; }
            BlockPos next = base.above(y).relative(lean, bend);
            branch(logs, trunk, next);
            trunk = next;
        }
        int salt = random.nextInt();
        // Irregular lobes replace the uniform ball; all start high enough to expose the trunk.
        crown(leaves, trunk, 3, 2, 3, salt);
        int branches = variant == 4 ? 4 : 3;
        for (int i = 0; i < branches; i++) {
            Direction direction = lean.getClockWise();
            for (int turn = 0; turn < i % 4; turn++) { direction = direction.getClockWise(); }
            int tipY = height - 1 + random.nextInt(2);
            if (variant == 2 && i % 2 == 0) { tipY--; }
            int reach = 2 + random.nextInt(2);
            BlockPos tip = base.above(tipY).relative(lean).relative(direction, reach);
            if (variant == 3) { tip = tip.relative(lean); }
            if (variant == 1 && i == 0) { tip = tip.above(); }
            branch(logs, base.above(4).relative(lean), tip);
            crown(leaves, tip, 2 + random.nextInt(2), 1 + random.nextInt(2), 2, salt + i * 7919);
            if (variant == 0 || variant == 4) {
                // Short leaf tassels, supported by each lobe; no floating, permanent foliage.
                BlockPos fringe = tip.relative(direction, 2).below();
                for (int j = 0, length = 1 + random.nextInt(2); j < length; j++) {
                    leaves.put(fringe.below(j), leaf());
                }
            }
        }
        log(logs, base.relative(lean.getOpposite()), lean.getAxis());
        log(logs, base.relative(lean.getClockWise()), lean.getClockWise().getAxis());
        // Compute real leaf distances from all branches, discarding unsupported outer fragments.
        leaves.keySet().removeAll(logs.keySet());
        Map<BlockPos, Integer> distances = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos wood : logs.keySet()) {
            for (Direction direction : LEAF_NEIGHBORS) {
                BlockPos neighbor = wood.relative(direction);
                if (leaves.containsKey(neighbor) && distances.putIfAbsent(neighbor, 1) == null) { queue.add(neighbor); }
            }
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            int distance = distances.get(pos);
            if (distance >= 6) { continue; }
            for (Direction direction : LEAF_NEIGHBORS) {
                BlockPos neighbor = pos.relative(direction);
                if (leaves.containsKey(neighbor) && distances.putIfAbsent(neighbor, distance + 1) == null) { queue.add(neighbor); }
            }
        }
        distances.forEach((pos, distance) -> logs.put(pos, leaf().setValue(LeavesBlock.DISTANCE, distance)));
        return logs;
    }

    private static void crown(Map<BlockPos, BlockState> leaves, BlockPos center, int rx, int ry, int rz, int salt) {
        for (int x = -rx; x <= rx; x++) {
            for (int y = -ry; y <= ry; y++) {
                for (int z = -rz; z <= rz; z++) {
                    double shape = x * x / (double) (rx * rx) + y * y / (double) (ry * ry)
                            + z * z / (double) (rz * rz);
                    long hash = (center.offset(x, y, z).asLong() ^ salt) * 0x9E3779B97F4A7C15L;
                    double edge = ((hash ^ hash >>> 29) & 255) / 255.0;
                    if (shape < 0.72 + edge * 0.48) { leaves.put(center.offset(x, y, z), leaf()); }
                }
            }
        }
    }

    private static BlockState leaf() {
        return ModBlocks.SMART_CRIMSON_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, false);
    }

    private static void log(Map<BlockPos, BlockState> logs, BlockPos pos, Direction.Axis axis) {
        logs.putIfAbsent(pos, ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
    }

    private static void branch(Map<BlockPos, BlockState> logs, BlockPos from, BlockPos to) {
        BlockPos current = from;
        int steps = Math.max(Math.abs(to.getX() - from.getX()),
                Math.max(Math.abs(to.getY() - from.getY()), Math.abs(to.getZ() - from.getZ())));
        for (int i = 1; i <= steps; i++) {
            BlockPos waypoint = from.offset(Math.round((to.getX() - from.getX()) * i / (float) steps),
                    Math.round((to.getY() - from.getY()) * i / (float) steps),
                    Math.round((to.getZ() - from.getZ()) * i / (float) steps));
            while (!current.equals(waypoint)) {
                int dx = waypoint.getX() - current.getX(), dy = waypoint.getY() - current.getY(), dz = waypoint.getZ() - current.getZ();
                Direction direction = dy != 0 ? (dy > 0 ? Direction.UP : Direction.DOWN)
                        : dx != 0 ? (dx > 0 ? Direction.EAST : Direction.WEST)
                        : dz > 0 ? Direction.SOUTH : Direction.NORTH;
                current = current.relative(direction);
                log(logs, current, direction.getAxis());
            }
        }
    }
}

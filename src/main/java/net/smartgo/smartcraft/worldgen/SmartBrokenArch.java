package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.smartgo.smartcraft.block.ModBlocks;

/** Seeded masonry, shared by supported mainland ruins and a few broad island courts. */
public final class SmartBrokenArch {
    public record Design(int halfSpan, int leftHeight, int rightHeight, Rotation rotation) {}

    public static Design design(long seed) {
        var random = RandomSource.create(seed ^ 0x415243484255494CL);
        int half = 4 + random.nextInt(2);
        int left = 11 + random.nextInt(4);
        int right = Math.max(9, left - 1 - random.nextInt(2));
        return new Design(half, left, right, Rotation.values()[random.nextInt(4)]);
    }

    public static Map<BlockPos, BlockState> blueprint(BlockPos origin, long seed, IntBinaryOperator ground) {
        var builder = new Builder(origin, seed, ground);
        builder.pillar(-builder.design.halfSpan(), builder.design.leftHeight(), true);
        builder.pillar(builder.design.halfSpan(), builder.design.rightHeight(), false);
        var random = RandomSource.create(seed ^ 0x525542424C45L);
        for (int side : new int[] {-1, 1}) {
            for (int i = 0; i < 3; i++) {
                int x = side * builder.design.halfSpan() + random.nextInt(7) - 3;
                int z = (i % 2 == 0 ? -1 : 1) * (3 + random.nextInt(2));
                BlockPos pos = builder.pos(x, 0, z);
                int y = ground.applyAsInt(pos.getX(), pos.getZ()) + 1 - origin.getY();
                builder.state(x, y, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
            }
        }
        return Collections.unmodifiableMap(builder.blocks);
    }

    /** Require a dry, fairly even footprint before filling foundations. No live neighbor chunk reads. */
    public static Map<BlockPos, BlockState> onTerrain(BlockPos origin, long seed, IntBinaryOperator ground) {
        Design design = design(seed);
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int x = -design.halfSpan() - 3; x <= design.halfSpan() + 3; x++) {
            for (int z = -4; z <= 4; z++) {
                BlockPos pos = new BlockPos(x, 0, z).rotate(design.rotation()).offset(origin.getX(), 0, origin.getZ());
                int height = ground.applyAsInt(pos.getX(), pos.getZ());
                low = Math.min(low, height); high = Math.max(high, height);
            }
        }
        if (low <= SmartFracturedTerrain.DARKGOCUM_LEVEL || high - low > 4) { return Map.of(); }
        return blueprint(new BlockPos(origin.getX(), high + 1, origin.getZ()), seed, ground);
    }

    public static boolean onIsland(Map<BlockPos, BlockState> islandPlan, SmartFracturedIslands.Island island) {
        IntBinaryOperator ground = (x, z) -> {
            var column = SmartFracturedIslands.column(island, x - island.center().getX(), z - island.center().getZ());
            return column == null ? Integer.MIN_VALUE / 2 : island.center().getY() + column.top();
        };
        var plan = new LinkedHashMap<>(blueprint(island.center().above(4), island.seed(), ground));
        Design design = design(island.seed());
        for (int x = -design.halfSpan() - 2; x <= design.halfSpan() + 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos column = new BlockPos(x, 0, z).rotate(design.rotation()).offset(island.center());
                int surface = ground.applyAsInt(column.getX(), column.getZ());
                if (surface < island.center().getY() - 3) { return false; }
                for (int y = surface + 1; y <= island.center().getY() + 3; y++) {
                    var state = y == island.center().getY() + 3
                            ? SmartFracturedIslands.upperSurface(island, column.getX() - island.center().getX(), column.getZ() - island.center().getZ())
                            : ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState();
                    plan.putIfAbsent(new BlockPos(column.getX(), y, column.getZ()), state);
                }
            }
        }
        for (var entry : plan.entrySet()) {
            var pos = entry.getKey();
            int surface = ground.applyAsInt(pos.getX(), pos.getZ());
            if (surface < island.center().getY() - 3) { return false; }
            var existing = islandPlan.get(pos);
            if (existing != null && pos.getY() > surface) { return false; }
        }
        islandPlan.putAll(plan);
        return true;
    }

    private static final class Builder {
        final BlockPos origin;
        final Design design;
        final long seed;
        final IntBinaryOperator ground;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Builder(BlockPos origin, long seed, IntBinaryOperator ground) {
            this.origin = origin; this.seed = seed; this.ground = ground; this.design = design(seed);
        }
        BlockPos pos(int x, int y, int z) { return new BlockPos(x, y, z).rotate(design.rotation()).offset(origin); }
        void state(int x, int y, int z, BlockState state) { blocks.put(pos(x, y, z), state.rotate(design.rotation())); }
        void put(int x, int y, int z, Block block) { state(x, y, z, block.defaultBlockState()); }
        void support(int x, int z) {
            var pos = pos(x, 0, z);
            int bottom = ground.applyAsInt(pos.getX(), pos.getZ()) + 1 - origin.getY();
            // A missing island column is rejected by onIsland; never iterate to a sentinel height.
            if (bottom < -16 || bottom > 0) { return; }
            for (int y = bottom; y < 0; y++) { put(x, y, z, ModBlocks.SMART_POLISHED_STONE.get()); }
        }
        void pillar(int center, int height, boolean left) {
            int cap = height - 2;
            for (int dx = -2; dx <= 2; dx++) {
                for (int z = -2; z <= 2; z++) {
                    if (Math.abs(dx) + Math.abs(z) > 3) { continue; }
                    support(center + dx, z);
                    put(center + dx, 0, z, ModBlocks.SMART_POLISHED_STONE.get());
                    if (Math.abs(dx) <= 1 && Math.abs(z) <= 1) {
                        put(center + dx, 1, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                        put(center + dx, 2, z, ModBlocks.SMART_POLISHED_STONE.get());
                    } else {
                        Direction facing = Math.abs(dx) == 2 ? (dx < 0 ? Direction.EAST : Direction.WEST)
                                : z < 0 ? Direction.SOUTH : Direction.NORTH;
                        state(center + dx, 1, z, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, facing));
                    }
                }
            }
            for (int y = 3; y < cap; y++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int z = -1; z <= 1; z++) {
                        Block material = dx == 0 && z == 0 ? ModBlocks.SMART_PILLAR.get()
                                : dx == 0 ? ModBlocks.SMART_POLISHED_STONE.get() : ModBlocks.SMART_ANCIENT_BRICKS.get();
                        if (dx == 0 && Math.abs(z) == 1 && (y == 4 || y == cap - 1)) { material = ModBlocks.SMART_RUNE_BRICKS.get(); }
                        put(center + dx, y, z, material);
                    }
                }
                if (y < cap - 1) {
                    for (int dx : new int[] {-1, 1}) { put(center + dx, y, -2, ModBlocks.SMART_ANCIENT_WALL.get()); }
                }
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int z = -2; z <= 2; z++) {
                    if (Math.abs(dx) + Math.abs(z) > 3) { continue; }
                    put(center + dx, cap, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    if (Math.abs(dx) <= 1 && Math.abs(z) <= 1) { put(center + dx, cap + 1, z, ModBlocks.SMART_POLISHED_STONE.get()); }
                    else if (Math.floorMod(seed + dx * 17 + z * 31, 4) != 0) {
                        state(center + dx, cap + 1, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                }
            }
            int direction = left ? 1 : -1;
            int reach = design.halfSpan() - (left ? 1 : 2);
            for (int step = 0; step <= reach; step++) {
                int x = center + direction * step;
                int top = cap + 2 + Math.min(step, 2);
                for (int z = -1; z <= 1; z++) {
                    put(x, top - 1, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    if (step < reach || z == 0) { put(x, top, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                    if (step < reach && Math.floorMod(seed + x + z * 13, 3) != 0) {
                        state(x, top + 1, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                    state(x, top - 2, z, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, left ? Direction.WEST : Direction.EAST).setValue(StairBlock.HALF, Half.TOP));
                }
            }
            put(center, cap - 1, -2, Blocks.CHAIN);
            state(center, cap - 2, -2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }
}

package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.fluid.ModFluids;

/** Small springs at real cliffs or island edges; never floating columns of source blocks. */
public final class SmartWaterfallFeature extends Feature<NoneFeatureConfiguration> {
    public SmartWaterfallFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        for (int attempt = 0; attempt < 20; attempt++) {
            int x = minX + 4 + context.random().nextInt(8), z = minZ + 4 + context.random().nextInt(8);
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            if (y < 45 || y > 220) { continue; }
            BlockPos edge = new BlockPos(x, y, z);
            if (!soil(level, edge)) { continue; }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos outlet = edge.relative(direction);
                int landing = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, outlet.getX(), outlet.getZ());
                if (y - landing < 8 || y - landing > 64) { continue; }
                if (spring(level, edge, direction, landing)) { return true; }
            }
        }
        return false;
    }

    public static boolean spring(WorldGenLevel level, BlockPos edge, Direction direction, int landing) {
        return spring(level, edge, direction, landing, false);
    }

    public static boolean islandSpring(WorldGenLevel level, BlockPos edge, Direction direction, int landing) {
        return spring(level, edge, direction, landing, true);
    }

    private static boolean spring(WorldGenLevel level, BlockPos edge, Direction direction, int landing, boolean islandPond) {
        Direction side = direction.getClockWise();
        BlockPos outlet = edge.relative(direction);
        BlockPos pool = new BlockPos(outlet.getX(), landing - 1, outlet.getZ());
        if (edge.getY() - pool.getY() < 8 || edge.getY() - pool.getY() > (islandPond ? 144 : 65)) { return false; }
        if (!soil(level, pool) && !level.getBlockState(pool).is(ModBlocks.SMART_WATER.get())) { return false; }
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        if (islandPond && !upperIslandPond(level, edge, direction, plan)) { return false; }
        int radius = 5 + Math.floorMod(edge.asLong(), 2);
        // Build and validate the receiving lagoon first. A failed lagoon leaves no partial spring.
        for (int x = -radius - 1; x <= radius + 1; x++) {
            for (int z = -radius - 1; z <= radius + 1; z++) {
                double angle = Math.atan2(z, x);
                double rim = radius * (1 + 0.07 * Math.sin(angle * 3 + (edge.asLong() & 31)));
                double distance = Math.sqrt(x * x + z * z / 0.81) / rim;
                if (distance > 1.12) { continue; }
                BlockPos column = pool.offset(x, 0, z);
                boolean wet = distance < 0.88;
                if (!soil(level, column) && !soil(level, column.below()) && !soil(level, column.below(2))
                        && !level.getBlockState(column).is(ModBlocks.SMART_WATER.get())) { return false; }
                if (!wet && level.getBlockState(column).is(ModBlocks.SMART_WATER.get())) { continue; }
                int depth = Math.max(2, (int) Math.round(6 * (1 - distance * distance)));
                for (int y = -depth - 1; y <= 2; y++) {
                    BlockState state = wet ? y <= -depth ? ModBlocks.SMART_STONE.get().defaultBlockState()
                            : y <= 0 ? ModBlocks.SMART_WATER.get().defaultBlockState() : Blocks.AIR.defaultBlockState()
                            : y <= 0 ? ModBlocks.SMART_STONE.get().defaultBlockState()
                            : y == 1 ? ModBlocks.SMART_CRUST.get().defaultBlockState() : Blocks.AIR.defaultBlockState();
                    plan.put(column.above(y), state);
                }
            }
        }
        // Validate the whole little basin before carving, including its two-block sealed bed.
        for (int along = -2; along <= 0; along++) {
            for (int across = -1; across <= 1; across++) {
                BlockPos pos = edge.relative(direction, along).relative(side, across);
                if (!islandPond) {
                    if (!soil(level, pos) || !soil(level, pos.below()) || !level.isEmptyBlock(pos.above())) { return false; }
                } else {
                    int surface = terrainHeight(level, pos);
                    if (surface < pos.getY() - 2 || surface > pos.getY() + 8) { return false; }
                    for (int y = pos.getY() + 1; y <= Math.max(surface + 1, pos.getY() + 2); y++) {
                        plan.put(new BlockPos(pos.getX(), y, pos.getZ()), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        if (!level.isEmptyBlock(outlet) || !level.getFluidState(outlet.below()).isEmpty()) { return false; }
        // A shallow stone lip guides the spring through one outlet into the lagoon.
        for (int along = -3; along <= 1; along++) {
            for (int across = -2; across <= 2; across++) {
                if (along != -3 && along != 1 && Math.abs(across) != 2) { continue; }
                if (along == 1 && across == 0) { continue; }
                if (islandPond && along == -3 && Math.abs(across) <= 1) { continue; }
                BlockPos bank = edge.relative(direction, along).relative(side, across);
                plan.put(bank.below(), ModBlocks.SMART_STONE.get().defaultBlockState());
                plan.put(bank, ModBlocks.SMART_CRUST.get().defaultBlockState());
            }
        }
        for (int along = -2; along <= 0; along++) {
            for (int across = -1; across <= 1; across++) {
                BlockPos pos = edge.relative(direction, along).relative(side, across);
                plan.put(pos.below(3), ModBlocks.SMART_STONE.get().defaultBlockState());
                plan.put(pos.below(2), ModBlocks.SMART_STONE.get().defaultBlockState());
                plan.put(pos.below(), ModBlocks.SMART_WATER.get().defaultBlockState());
                plan.put(pos, ModBlocks.SMART_WATER.get().defaultBlockState());
            }
        }
        // Fill connected falling states for immediate visibility; normal fluid ticks maintain the cascade.
        for (int y = edge.getY(); y > pool.getY(); y--) {
            BlockPos pos = new BlockPos(outlet.getX(), y, outlet.getZ());
            if (!level.isEmptyBlock(pos) && !level.getBlockState(pos).is(ModBlocks.SMART_WATER.get())) { return false; }
            plan.put(pos, ModBlocks.SMART_WATER.get().defaultBlockState().setValue(LiquidBlock.LEVEL, 8));
        }
        for (BlockPos pos : plan.keySet()) {
            // Generation stays local; a deferred retrofit may use adjacent chunks already fully loaded.
            boolean sameChunk = pos.getX() >> 4 == edge.getX() >> 4 && pos.getZ() >> 4 == edge.getZ() >> 4;
            if (!sameChunk && (!islandPond || !(level instanceof net.minecraft.server.level.ServerLevel server)
                    || server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null)) { return false; }
            if (level.isOutsideBuildHeight(pos)) { return false; }
            var original = level.getBlockState(pos);
            if (!original.isAir() && !soil(level, pos) && !original.is(ModBlocks.SMART_WATER.get())
                    && !original.is(ModBlocks.SMART_CRYSTAL.get())) { return false; }
        }
        for (var entry : plan.entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue(), 2);
            if (entry.getValue().is(ModBlocks.SMART_WATER.get())) {
                level.scheduleTick(entry.getKey(), entry.getValue().getValue(LiquidBlock.LEVEL) == 0
                        ? ModFluids.SMART_WATER.get() : ModFluids.FLOWING_SMART_WATER.get(), 5);
            }
        }
        // Excavation can remove a crystal's support just outside the lagoon's headroom.
        for (BlockPos pos : plan.keySet()) {
            for (Direction neighbor : Direction.values()) {
                BlockPos check = pos.relative(neighbor);
                if (check.getX() >> 4 == edge.getX() >> 4 && check.getZ() >> 4 == edge.getZ() >> 4) {
                    SmartWaterwaysFeature.removeUnsupportedCrystal(level, check);
                }
            }
        }
        return true;
    }

    private static boolean upperIslandPond(WorldGenLevel level, BlockPos edge, Direction direction,
            Map<BlockPos, BlockState> plan) {
        BlockPos center = edge.relative(direction, -4);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                double angle = Math.atan2(z, x);
                double radius = 3.25 * (1 + 0.06 * Math.sin(angle * 3 + (edge.asLong() & 31)));
                double distance = Math.sqrt(x * x + z * z) / radius;
                if (distance > 1.12) { continue; }
                BlockPos column = center.offset(x, 0, z);
                boolean wet = distance < 0.90;
                int depth = distance < 0.5 ? 3 : 2;
                int surface = terrainHeight(level, column);
                if (surface < column.getY() - 2 || surface > column.getY() + 8
                        || !soil(level, column.below(depth + 1))) { return false; }
                int top = Math.max(surface + 1, column.getY() + 2);
                for (int y = column.getY() - depth - 1; y <= top; y++) {
                    BlockState state = wet ? y <= column.getY() - depth ? ModBlocks.SMART_STONE.get().defaultBlockState()
                            : y <= column.getY() ? ModBlocks.SMART_WATER.get().defaultBlockState() : Blocks.AIR.defaultBlockState()
                            : y < column.getY() + 1 ? ModBlocks.SMART_STONE.get().defaultBlockState()
                            : y == column.getY() + 1 ? ModBlocks.SMART_CRUST.get().defaultBlockState() : Blocks.AIR.defaultBlockState();
                    plan.put(new BlockPos(column.getX(), y, column.getZ()), state);
                }
            }
        }
        return true;
    }

    static int terrainHeight(WorldGenLevel level, BlockPos column) {
        var map = level instanceof net.minecraft.server.level.ServerLevel ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        int top = level.getHeight(map, column.getX(), column.getZ()) - 1;
        int limit = top - 24;
        var cursor = new BlockPos.MutableBlockPos();
        while (top > limit) {
            var state = level.getBlockState(cursor.set(column.getX(), top, column.getZ()));
            if (!state.is(ModBlocks.SMART_CRYSTAL.get()) && !state.is(ModBlocks.SMART_CRIMSON_LEAVES.get())
                    && !state.is(ModBlocks.SMART_CRIMSON_LOG.get()) && !state.is(ModBlocks.SMART_CRIMSON_SAPLING.get())) { break; }
            top--;
        }
        return top;
    }

    private static boolean soil(WorldGenLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(ModBlocks.SMART_CRUST.get()) || state.is(ModBlocks.SMART_STONE.get())
                || state.is(ModBlocks.SMART_ASH.get()) || state.is(ModBlocks.SMART_FRACTURED_STONE.get());
    }
}

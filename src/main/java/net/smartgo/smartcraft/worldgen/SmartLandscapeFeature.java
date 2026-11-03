package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;

public class SmartLandscapeFeature extends Feature<NoneFeatureConfiguration> {
    public enum Kind { CRYSTALS, RUIN, ISLAND }
    private final Kind kind;
    public SmartLandscapeFeature(Kind kind) { super(NoneFeatureConfiguration.CODEC); this.kind = kind; }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return switch (kind) {
            case CRYSTALS -> crystals(context.level(), context.origin(), context.random());
            case RUIN -> ruin(context.level(), context.origin(), context.random());
            case ISLAND -> island(context.level(), context.origin(), context.random());
        };
    }

    private static boolean ground(BlockState state) {
        return state.is(ModBlocks.SMART_STONE.get()) || state.is(ModBlocks.SMART_CRUST.get()) || SmartFracturedTerrain.isSurface(state)
                || state.is(ModBlocks.SMART_FLOATING_STONE.get())
                || state.is(ModBlocks.SMART_ASH.get()) || state.is(ModBlocks.SMART_FRACTURED_STONE.get());
    }
    private static void put(WorldGenLevel level, BlockPos pos, Block block) { level.setBlock(pos, block.defaultBlockState(), 2); }

    private static boolean crystals(WorldGenLevel level, BlockPos origin, RandomSource random) {
        boolean placed = false;
        for (int i = 0; i < 12; i++) {
            int x = origin.getX() + random.nextInt(11) - 5, z = origin.getZ() + random.nextInt(11) - 5;
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
            if (level.isEmptyBlock(pos) && ground(level.getBlockState(pos.below()))
                    && SmartWaterwaysFeature.crystalSiteAllowed(level, pos)) {
                put(level, pos.below(), ModBlocks.SMART_FRACTURED_STONE.get());
                put(level, pos, ModBlocks.SMART_CRYSTAL.get());
                placed = true;
            }
        }
        return placed;
    }

    private static boolean ruin(WorldGenLevel level, BlockPos origin, RandomSource random) {
        Direction right = random.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        int radius = 3 + random.nextInt(2);
        BlockPos left = origin.relative(right, -radius), rightPos = origin.relative(right, radius);
        int leftY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, left.getX(), left.getZ());
        int rightY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, rightPos.getX(), rightPos.getZ());
        if (Math.abs(leftY - rightY) > 5 || !ground(level.getBlockState(new BlockPos(left.getX(), leftY - 1, left.getZ())))
                || !ground(level.getBlockState(new BlockPos(rightPos.getX(), rightY - 1, rightPos.getZ())))) { return false; }
        int top = Math.max(leftY, rightY) + 5 + random.nextInt(4);
        if (top + 2 >= level.getMaxBuildHeight()) { return false; }
        for (int side : new int[]{-1, 1}) {
            BlockPos column = origin.relative(right, radius * side);
            int bottom = side < 0 ? leftY : rightY;
            for (int y = bottom; y <= top; y++) {
                BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
                if (level.isEmptyBlock(pos)) {
                    put(level, pos, y % 4 == 0 ? ModBlocks.SMART_RESONATOR.get() : ModBlocks.SMART_PILLAR.get());
                }
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos cap = new BlockPos(column.getX() + dx, top + 1, column.getZ() + dz);
                    if (level.isEmptyBlock(cap)) { put(level, cap, Blocks.POLISHED_BLACKSTONE_BRICKS); }
                }
            }
        }
        for (int x = -radius + 1; x < radius; x++) {
            BlockPos pos = new BlockPos(origin.relative(right, x).getX(), top, origin.relative(right, x).getZ());
            if (level.isEmptyBlock(pos)) {
                level.setBlock(pos, ModBlocks.SMART_PILLAR.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()), 2);
            }
            if (Math.abs(x) < radius - 1 && level.isEmptyBlock(pos.below())) { put(level, pos.below(), ModBlocks.SMART_FRACTURED_STONE.get()); }
        }
        return true;
    }

    private static boolean island(WorldGenLevel level, BlockPos origin, RandomSource random) {
        return SmartFloatingIslands.place(level, origin);
    }
}

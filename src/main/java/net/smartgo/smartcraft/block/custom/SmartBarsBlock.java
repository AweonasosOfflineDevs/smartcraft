package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A flat grille across the block, perpendicular to its axis: upright like bars, or lying flush with the floor. Unlike iron bars it needs no neighbours. */
public class SmartBarsBlock extends RotatedPillarBlock {
    private static final VoxelShape ACROSS_X = Block.box(6, 0, 0, 10, 16, 16), ACROSS_Z = Block.box(0, 0, 6, 16, 16, 10), LYING = Block.box(0, 12, 0, 16, 16, 16);
    public SmartBarsBlock(Properties properties) { super(properties); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.isSecondaryUseActive() ? net.minecraft.core.Direction.Axis.Y : context.getHorizontalDirection().getAxis());
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) { case X -> ACROSS_X; case Z -> ACROSS_Z; default -> LYING; };
    }
    @Override public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) { return false; }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
    @Override public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1; }
}

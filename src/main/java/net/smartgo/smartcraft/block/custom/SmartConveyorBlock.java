package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;

/** A belt that carries whoever stands on it, and whatever lies on it, the way it faces. Redstone stops one placed by hand. */
public class SmartConveyorBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");
    /** Added each tick: on this ground it settles at about 0.15 blocks a tick, slower than one walks. */
    private static final double PUSH = 0.07;

    public SmartConveyorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(RUNNING, true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, RUNNING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection()).setValue(RUNNING, !context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }
    @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (level.isClientSide || !(block.defaultBlockState().isSignalSource() || level.hasNeighborSignal(pos))) { return; }
        boolean run = !level.hasNeighborSignal(pos);
        if (state.getValue(RUNNING) != run) { level.setBlock(pos, state.setValue(RUNNING, run), 2); }
    }
    @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (state.getValue(RUNNING) && !entity.isSteppingCarefully()) {
            Vec3 speed = entity.getDeltaMovement();
            Direction to = state.getValue(FACING);
            entity.setDeltaMovement(speed.x + to.getStepX() * PUSH, speed.y, speed.z + to.getStepZ() * PUSH);
        }
        super.stepOn(level, pos, state, entity);
    }
}

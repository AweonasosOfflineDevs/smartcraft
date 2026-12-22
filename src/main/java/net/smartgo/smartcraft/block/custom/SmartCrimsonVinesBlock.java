package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Decorative hanging vines: no random ticking, spreading or forced chunk loads. */
public final class SmartCrimsonVinesBlock extends Block {
    public static final BooleanProperty TIP = BooleanProperty.create("tip");
    public SmartCrimsonVinesBlock() {
        super(BlockBehaviour.Properties.copy(Blocks.WEEPING_VINES_PLANT).noCollission().noOcclusion()
                .lightLevel(state -> 10));
        registerDefaultState(stateDefinition.any().setValue(TIP, true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(TIP); }
    @Override public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var above = level.getBlockState(pos.above());
        return above.is(this) || above.isFaceSturdy(level, pos.above(), Direction.DOWN);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(TIP, !context.getLevel().getBlockState(context.getClickedPos().below()).is(this));
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }
    @Override public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == Direction.UP && !state.canSurvive(level, pos)) { return Blocks.AIR.defaultBlockState(); }
        return state.setValue(TIP, !level.getBlockState(pos.below()).is(this));
    }
    private static final VoxelShape SHAPE_TIP = box(3, 3, 3, 13, 16, 13), SHAPE_BODY = box(3, 0, 3, 13, 16, 13);
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(TIP) ? SHAPE_TIP : SHAPE_BODY;
    }
}

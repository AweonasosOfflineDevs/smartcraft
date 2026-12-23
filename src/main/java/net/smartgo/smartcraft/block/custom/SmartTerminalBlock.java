package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.dimension.SmartCommand;
import net.smartgo.smartcraft.dimension.SmartLaunch;

/** A terminal of the Command Centre (Sector VIII of the Smart Monument). Four of them matter there and four more in the hangar (Sector I); one placed anywhere else just goes on and off. */
public class SmartTerminalBlock extends HorizontalDirectionalBlock {
    /** Unlocked. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 15, 15);

    public SmartTerminalBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, LIT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            int index = SmartCommand.terminal(server, pos), launch = SmartLaunch.terminal(server, pos);
            if (launch >= 0) { SmartLaunch.touch(server, launch, player); }
            else if (index < 0) { SmartCommand.light(server, pos, !state.getValue(LIT)); }
            else if (state.getValue(LIT)) { SmartCommand.CIRCUITS.tell(server, player); }
            else { SmartCommand.touch(server, index, player); }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

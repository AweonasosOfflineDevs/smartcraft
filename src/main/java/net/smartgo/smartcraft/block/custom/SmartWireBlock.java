package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.smartgo.smartcraft.dimension.SmartLaunch;

/** A piece of wire set in a wall, straight or in a corner: each touch turns it clockwise. On the hangar's board (Sector I of the Smart Monument) they light up as far as the current gets. */
public class SmartWireBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty CORNER = BooleanProperty.create("corner"), LIT = BlockStateProperties.LIT;
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);

    public SmartWireBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CORNER, true).setValue(LIT, false).setValue(TURN, 0)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, CORNER, LIT, TURN); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(CORNER, !context.isSecondaryUseActive()); }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server && SmartLaunch.mayTurn(server, pos, player)) {
            level.setBlock(pos, state.cycle(TURN), 3);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.7F, 1.3F);
            SmartLaunch.turned(server, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

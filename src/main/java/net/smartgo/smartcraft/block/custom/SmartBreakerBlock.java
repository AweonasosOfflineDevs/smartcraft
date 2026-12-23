package net.smartgo.smartcraft.block.custom;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.smartgo.smartcraft.dimension.SmartFactory;

/**
 * A knife switch. The three of the Guardian Factory (Sector V of the Smart Monument) each stop a production line for good;
 * one placed anywhere else just goes up and down.
 */
public class SmartBreakerBlock extends HorizontalDirectionalBlock {
    /** Pulled down: its line is off. */
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 15, 15);

    public SmartBreakerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, OPEN); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            int index = SmartFactory.breaker(server, pos);
            if (index >= 0 && state.getValue(OPEN)) { SmartFactory.CIRCUITS.tell(server, player); return InteractionResult.CONSUME; }
            if (index >= 0 && SmartFactory.guarded(server, index)) {
                player.displayClientMessage(Component.translatable("message.smartcraft.factory.guarded").withStyle(ChatFormatting.RED), true);
                level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1, 0.6F);
                return InteractionResult.CONSUME;
            }
            level.setBlock(pos, state.cycle(OPEN), 3);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.4F, 0.5F);
            level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.4F, 0.5F);
            if (index >= 0) { SmartFactory.stop(server, index); }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

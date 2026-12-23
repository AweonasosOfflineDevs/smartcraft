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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.item.ModItems;

/** One of the three locks of the Prison (Sector III of the Smart Monument). It takes its own key, for good, and lets a part of the Pit open. */
public class SmartLockBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Which key fits. */
    public static final IntegerProperty KEY = IntegerProperty.create("key", 0, 2);
    public SmartLockBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(KEY, 0)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, OPEN, KEY); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }

    public static Item key(int index) { return (index == 0 ? ModItems.YARD_KEY : index == 1 ? ModItems.PIT_KEY : ModItems.ISOLATION_KEY).get(); }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) { return InteractionResult.SUCCESS; }
        int key = state.getValue(KEY), index = SmartPrison.lock(server, pos);
        if (state.getValue(OPEN)) { if (index >= 0) { SmartPrison.CIRCUITS.tell(server, player); } return InteractionResult.CONSUME; }
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(key(key))) {
            if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().is(key(key))) { return InteractionResult.PASS; }
            player.displayClientMessage(Component.translatable("message.smartcraft.prison.needs", key(key).getDescription()).withStyle(ChatFormatting.RED), true);
            level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1, 0.6F);
            return InteractionResult.CONSUME;
        }
        if (!player.getAbilities().instabuild) { held.shrink(1); }
        level.setBlock(pos, state.setValue(OPEN, true), 3);
        level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.4F, 0.6F);
        if (index >= 0) { SmartPrison.CIRCUITS.open(server, index); }
        return InteractionResult.CONSUME;
    }
}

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.dimension.SmartLabs;

/** The machine in the sphere of the Laboratories: it takes the three samples, in any order, and its tank fills with each. */
public class SmartSynthesizerBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty FILLED = IntegerProperty.create("filled", 0, 3);
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 16, 15);
    public SmartSynthesizerBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FILLED, 0)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, FILLED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) { return InteractionResult.SUCCESS; }
        if (hand != InteractionHand.MAIN_HAND) { return InteractionResult.PASS; }
        if (!SmartLabs.synthesizer(server, pos)) { return InteractionResult.CONSUME; }
        // Any sample they carry will do, in the hand or not.
        for (int i = 0; i < 3; i++) {
            if (SmartLabs.delivered(server, i)) { continue; }
            int slot = player.getInventory().findSlotMatchingItem(new ItemStack(SmartSampleBlock.flask(i)));
            if (slot < 0 && player.getOffhandItem().is(SmartSampleBlock.flask(i))) { slot = net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND; }
            if (slot < 0) { continue; }
            if (!player.getAbilities().instabuild) { player.getInventory().removeItem(slot, 1); }
            SmartLabs.CIRCUITS.open(server, i);
            level.setBlock(pos, state.setValue(FILLED, SmartLabs.count(server)), 3);
            level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 2, 0.7F);
            return InteractionResult.CONSUME;
        }
        if (SmartLabs.count(server) == 3) { SmartLabs.CIRCUITS.tell(server, player); }
        else { player.displayClientMessage(Component.translatable("message.smartcraft.labs.needs", SmartLabs.missing(server)).withStyle(ChatFormatting.RED), true); }
        return InteractionResult.CONSUME;
    }
}

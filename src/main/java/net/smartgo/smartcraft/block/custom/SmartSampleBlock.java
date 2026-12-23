package net.smartgo.smartcraft.block.custom;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.dimension.SmartLabs;
import net.smartgo.smartcraft.item.ModItems;

/**
 * A rack of flasks of one of the three samples of the Laboratories (Sector IV of the Smart Monument). Whoever carries
 * none of them can take one, as often as needed, so a lost flask never stops anybody.
 */
public class SmartSampleBlock extends Block {
    /** 0 Darkgocum, 1 gas, 2 mutant. */
    public static final IntegerProperty SAMPLE = IntegerProperty.create("sample", 0, 2);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 15, 14);
    public SmartSampleBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(SAMPLE, 0)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(SAMPLE); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    public static Item flask(int index) { return (index == 0 ? ModItems.GOCUM_SAMPLE : index == 1 ? ModItems.GAS_SAMPLE : ModItems.MUTANT_SAMPLE).get(); }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) { return InteractionResult.SUCCESS; }
        ItemStack flask = new ItemStack(flask(state.getValue(SAMPLE)));
        if (player.getInventory().contains(flask)) {
            player.displayClientMessage(Component.translatable("message.smartcraft.labs.carrying", flask.getHoverName()).withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.CONSUME;
        }
        int index = SmartLabs.rack(server, pos);
        if (index >= 0 && SmartLabs.delivered(server, index)) { SmartLabs.CIRCUITS.tell(server, player); return InteractionResult.CONSUME; }
        if (!player.getInventory().add(flask)) { player.drop(flask, false); }
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.2F, 0.8F);
        if (index >= 0) { SmartLabs.taken(server, index, player); }
        return InteractionResult.CONSUME;
    }
}

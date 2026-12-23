package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** One figure of a code, written like the face of a die: each touch adds one, and crouching takes one away. */
public class SmartDialBlock extends Block {
    public static final IntegerProperty PIPS = IntegerProperty.create("pips", 1, 6);

    public SmartDialBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(PIPS, 1)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(PIPS); }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            int pips = Math.floorMod(state.getValue(PIPS) - 1 + (player.isShiftKeyDown() ? -1 : 1), 6) + 1;
            level.setBlock(pos, state.setValue(PIPS, pips), 3);
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.4F, 0.9F + pips * 0.1F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}

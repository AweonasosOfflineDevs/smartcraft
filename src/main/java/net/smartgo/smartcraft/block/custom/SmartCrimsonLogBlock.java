package net.smartgo.smartcraft.block.custom;

import java.util.function.Supplier;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;

public final class SmartCrimsonLogBlock extends RotatedPillarBlock {
    private final Supplier<? extends Block> stripped;

    public SmartCrimsonLogBlock(Supplier<? extends Block> stripped) {
        super(BlockBehaviour.Properties.copy(Blocks.CRIMSON_STEM));
        this.stripped = stripped;
    }

    @Override public BlockState getToolModifiedState(BlockState state, UseOnContext context, ToolAction action, boolean simulate) {
        if (action == ToolActions.AXE_STRIP && context.getItemInHand().canPerformAction(action)) {
            return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
        }
        return super.getToolModifiedState(state, context, action, simulate);
    }
}

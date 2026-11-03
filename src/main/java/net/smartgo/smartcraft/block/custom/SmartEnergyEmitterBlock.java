package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;

public final class SmartEnergyEmitterBlock extends BaseEntityBlock {
    public SmartEnergyEmitterBlock(Properties properties) { super(properties); }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SmartEnergyEmitterBlockEntity(pos, state);
    }
}

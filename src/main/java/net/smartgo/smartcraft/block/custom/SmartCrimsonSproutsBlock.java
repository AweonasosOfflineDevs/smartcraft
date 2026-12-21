package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.block.ModBlocks;

public final class SmartCrimsonSproutsBlock extends BushBlock {
    public SmartCrimsonSproutsBlock() {
        super(BlockBehaviour.Properties.copy(Blocks.CRIMSON_ROOTS).lightLevel(state -> 2));
    }
    @Override protected boolean mayPlaceOn(BlockState soil, BlockGetter level, BlockPos pos) {
        return net.smartgo.smartcraft.worldgen.SmartFracturedTerrain.isSurface(soil) || soil.is(ModBlocks.SMART_STONE.get())
                || soil.is(ModBlocks.SMART_FLOATING_STONE.get())
                || net.smartgo.smartcraft.worldgen.SmartFracturedIslands.isUpperSurface(soil)
                || soil.is(ModBlocks.SMART_FRACTURED_STONE.get()) || soil.is(ModBlocks.SMART_ASH.get())
                || soil.is(ModBlocks.SMART_CRUST.get());
    }
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 12, 14);
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}

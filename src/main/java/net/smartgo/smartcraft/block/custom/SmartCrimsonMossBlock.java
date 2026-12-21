package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.worldgen.SmartFracturedTerrain;

/** Peepomoss: flat spots of crimson moss scattered over the ground with gaps between them, some with faintly glowing spores. */
public final class SmartCrimsonMossBlock extends BushBlock {
    public SmartCrimsonMossBlock() {
        super(BlockBehaviour.Properties.copy(Blocks.CRIMSON_ROOTS).noCollission().noOcclusion()
                .lightLevel(state -> 9));
    }

    @Override protected boolean mayPlaceOn(BlockState soil, BlockGetter level, BlockPos pos) {
        return SmartFracturedTerrain.natural(soil);
    }

    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 1, 16);
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}

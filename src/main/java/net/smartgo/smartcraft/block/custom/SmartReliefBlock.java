package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A full, solid block whose model has relief (floating stone, resonator, rune bricks).
 *
 * Its carvings are sunk below the block's faces, so it does not really cover them. If it hid its
 * neighbours' faces like an ordinary cube, those faces would vanish and the grooves would let you see
 * through the world (x-ray). So:
 * - its occlusion shape is empty: neighbours always draw the face that touches it (1 quad each);
 * - its own faces are still skipped against solid blocks and other relief blocks, so a buried relief
 *   block draws nothing (the client model closes the seams between two relief blocks);
 * - it still blocks light and skylight like the solid block it is.
 */
public class SmartReliefBlock extends Block {
    public SmartReliefBlock(Properties properties) { super(properties); }

    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) { return Shapes.empty(); }

    @Override public boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        return adjacent.getBlock() instanceof SmartReliefBlock || adjacent.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    @Override public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) { return level.getMaxLightLevel(); }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return false; }
}

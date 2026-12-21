package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Conducto Smart Adaptativo: a sealed channel of Smart water. Adjacent pipes merge on all three
 * axes into one continuous envelope; the shape is built client-side by SmartPipeModel from
 * {@link SmartPipeShape}, using the 26 surrounding blocks.
 *
 * Two separate kinds of "glow": the water is drawn full-bright by the model (it always looks
 * luminous), while the block's light level (properties) is the ambient light it casts around.
 */
public class SmartPipeBlock extends Block {
    public SmartPipeBlock(Properties properties) { super(properties); }

    /** Neighbourhood bit mask (see {@link SmartPipeShape#bit}); used by the model to pick its faces. */
    public static int mask(BlockGetter level, BlockPos pos) {
        int mask = SmartPipeShape.SELF;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx | dy | dz) == 0) { continue; }
                    if (level.getBlockState(cursor.setWithOffset(pos, dx, dy, dz)).getBlock() instanceof SmartPipeBlock) {
                        mask |= SmartPipeShape.bit(dx, dy, dz);
                    }
                }
            }
        }
        return mask;
    }

    // Partly see-through: let light and sky through, never darken or suffocate.
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
    @Override public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1.0F; }
}

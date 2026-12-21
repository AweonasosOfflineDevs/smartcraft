package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartReliefGameTests {
    /** Relief blocks must never let you see through the world, nor cost faces when buried. */
    @GameTest(template = "test/empty", timeoutTicks = 20)
    public static void reliefBlocksNeverXRay(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var relief : new Block[]{ModBlocks.SMART_FLOATING_STONE.get(), ModBlocks.SMART_RESONATOR.get(), ModBlocks.SMART_RUNE_BRICKS.get()}) {
            BlockPos a = helper.absolutePos(new BlockPos(1, 2, 1)), stone = a.below(), twin = a.east(), open = a.above();
            level.setBlock(a, relief.defaultBlockState(), 3);
            level.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(twin, relief.defaultBlockState(), 3);
            level.setBlock(open, Blocks.AIR.defaultBlockState(), 3);
            String name = relief.getName().getString();
            helper.assertTrue(Block.shouldRenderFace(Blocks.STONE.defaultBlockState(), level, stone, Direction.UP, a),
                    name + ": the stone under it must keep its top face (its carvings would show through otherwise)");
            helper.assertTrue(!Block.shouldRenderFace(relief.defaultBlockState(), level, a, Direction.DOWN, stone),
                    name + ": its own face against solid stone is hidden");
            helper.assertTrue(!Block.shouldRenderFace(relief.defaultBlockState(), level, a, Direction.EAST, twin),
                    name + ": faces between two relief blocks are hidden (the model closes the seam)");
            helper.assertTrue(Block.shouldRenderFace(relief.defaultBlockState(), level, a, Direction.UP, open),
                    name + ": an exposed face is drawn");
            helper.assertTrue(relief.defaultBlockState().getLightBlock(level, a) == 15, name + ": it still blocks light");
            level.setBlock(a, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(stone, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(twin, Blocks.AIR.defaultBlockState(), 3);
        }
        helper.succeed();
    }
}

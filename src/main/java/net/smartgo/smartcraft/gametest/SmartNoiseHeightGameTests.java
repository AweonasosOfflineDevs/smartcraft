package net.smartgo.smartcraft.gametest;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartNoiseHeightSampler;

@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class SmartNoiseHeightGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200)
    public static void batchedNoiseCellsMatchVanillaAtEveryColumn(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var generator = level.getChunkSource().getGenerator();
        for (int[] origin : new int[][] {{-8, -8}, {-4, 0}, {0, -4}, {4096, 4096}, {65536, -65536}, {65536, -64768}}) {
            for (int x = origin[0]; x < origin[0] + 4; x++) for (int z = origin[1]; z < origin[1] + 4; z++) {
                int expected = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                int actual = SmartNoiseHeightSampler.height(level, x, z);
                helper.assertTrue(actual == expected, "Batched query must exactly match vanilla at " + x + "," + z + ": " + actual + " != " + expected);
            }
        }
        helper.succeed();
    }
}

package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.ModWorldFeatures;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmartLandscapeGameTests {
    @GameTest(template = "test/ritual_empty", batch = "smart_landscape", timeoutTicks = 160)
    public static void pondsGenerateOnActualProceduralIslands(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = net.smartgo.smartcraft.worldgen.SmartFloatingIslands.center(level.getSeed(), 70, 32);
        for (int x = -48; x <= 48; x++) {
            for (int z = -48; z <= 48; z++) {
                for (int y = 43; y <= center.getY() + 20; y++) {
                    BlockPos pos = new BlockPos(center.getX() + x, y, center.getZ() + z);
                    if (!level.isEmptyBlock(pos)) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2); }
                }
                for (int y = 34; y <= 42; y++) {
                    level.setBlock(new BlockPos(center.getX() + x, y, center.getZ() + z),
                            (y == 42 ? ModBlocks.SMART_CRUST.get() : ModBlocks.SMART_STONE.get()).defaultBlockState(), 2);
                }
            }
        }
        for (int x = (center.getX() - 44) & ~15; x <= center.getX() + 44; x += 16) {
            for (int z = (center.getZ() - 44) & ~15; z <= center.getZ() + 44; z += 16) {
                ModWorldFeatures.ISLAND.get().place(NoneFeatureConfiguration.INSTANCE, level,
                        level.getChunkSource().getGenerator(), RandomSource.create(42), new BlockPos(x, 0, z));
            }
        }
        boolean placed = false;
        for (int x = (center.getX() - 40) & ~15; x <= center.getX() + 40 && !placed; x += 16) {
            for (int z = (center.getZ() - 40) & ~15; z <= center.getZ() + 40 && !placed; z += 16) {
                placed = ModWorldFeatures.ISLAND_PONDS.get().place(NoneFeatureConfiguration.INSTANCE, level,
                        level.getChunkSource().getGenerator(), RandomSource.create(42), new BlockPos(x, 0, z));
            }
        }
        helper.assertTrue(placed, "Pond generation must succeed on real irregular islands, not only a flat artificial shelf");
        int upperSources = 0;
        BlockPos falling = null;
        for (int x = -46; x <= 46; x++) {
            for (int z = -46; z <= 46; z++) {
                for (int y = 90; y <= 180; y++) {
                    BlockPos pos = new BlockPos(center.getX() + x, y, center.getZ() + z);
                    var fluid = level.getFluidState(pos);
                    if (fluid.is(net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER.get()) && fluid.isSource()) { upperSources++; }
                    if (falling == null && fluid.is(net.smartgo.smartcraft.fluid.ModFluids.FLOWING_SMART_WATER.get())) { falling = pos; }
                }
            }
        }
        helper.assertTrue(upperSources > 10 && falling != null, "A generated island must contain a real pond and falling water");
        boolean reachesLake = false;
        for (int y = 0; y <= 144; y++) {
            var fluid = level.getFluidState(falling.below(y));
            if (fluid.is(net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER.get()) && fluid.isSource()) { reachesLake = true; break; }
            if (!fluid.is(net.smartgo.smartcraft.fluid.ModFluids.FLOWING_SMART_WATER.get())) { break; }
        }
        helper.assertTrue(reachesLake, "The actual generated island fall must connect continuously to its lower lagoon");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_landscape", timeoutTicks = 80)
    public static void ruinsAndFloatingIslandsGenerateWithTheirOwnMaterials(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(7, 0, 7)).east(512);
        java.util.Set<net.minecraft.world.level.chunk.LevelChunk> chunks = new java.util.HashSet<>();
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                BlockPos ground = new BlockPos(center.getX() + x, 299, center.getZ() + z);
                for (int y = 300; y < level.getMaxBuildHeight(); y++) {
                    level.setBlock(new BlockPos(ground.getX(), y, ground.getZ()), Blocks.AIR.defaultBlockState(), 3);
                }
                level.setBlock(ground, ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
                chunks.add(level.getChunkAt(ground));
            }
        }
        // Full server chunks update WORLD_SURFACE, whereas features read the WG map.
        for (var chunk : chunks) {
            chunk.setHeightmap(Heightmap.Types.WORLD_SURFACE_WG,
                    chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE).getRawData());
        }
        int floor = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, center.getX(), center.getZ());
        helper.assertTrue(ModWorldFeatures.RUIN.get().place(NoneFeatureConfiguration.INSTANCE, level,
                level.getChunkSource().getGenerator(), RandomSource.create(42), center), "Ruin feature must generate on Smart ground");
        int pillars = 0, lights = 0, caps = 0;
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                for (int y = floor; y <= floor + 12; y++) {
                    var state = level.getBlockState(new BlockPos(center.getX() + x, y, center.getZ() + z));
                    if (state.is(ModBlocks.SMART_PILLAR.get())) { pillars++; }
                    if (state.is(ModBlocks.SMART_RESONATOR.get())) { lights++; }
                    if (state.is(Blocks.POLISHED_BLACKSTONE_BRICKS)) { caps++; }
                }
            }
        }
        helper.assertTrue(pillars > 8 && lights >= 2 && caps >= 8, "Ruin must contain dark columns, glowing seams and stone caps");
        BlockPos sky = net.smartgo.smartcraft.worldgen.SmartFloatingIslands.center(level.getSeed(),
                Math.floorDiv(center.getX() + 160, 64), Math.floorDiv(center.getZ(), 64));
        for (int x = -40; x <= 40; x++) {
            for (int z = -40; z <= 40; z++) {
                for (int y = sky.getY() - 32; y <= sky.getY() + 16; y++) {
                    BlockPos pos = new BlockPos(sky.getX() + x, y, sky.getZ() + z);
                    if (!level.isEmptyBlock(pos)) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); }
                }
            }
        }
        boolean placed = false;
        for (int x = (sky.getX() - 40) & ~15; x <= sky.getX() + 40; x += 16) {
            for (int z = (sky.getZ() - 40) & ~15; z <= sky.getZ() + 40; z += 16) {
                placed |= ModWorldFeatures.ISLAND.get().place(NoneFeatureConfiguration.INSTANCE, level,
                        level.getChunkSource().getGenerator(), RandomSource.create(42), new BlockPos(x, 0, z));
            }
        }
        helper.assertTrue(placed, "Large floating islands must generate across multiple chunks");
        int seam = (sky.getX() & ~15) + 16;
        helper.assertTrue(!level.isEmptyBlock(new BlockPos(seam - 1, sky.getY() - 4, sky.getZ()))
                && !level.isEmptyBlock(new BlockPos(seam, sky.getY() - 4, sky.getZ())),
                "Island surface must continue across chunk boundaries");
        helper.assertTrue(surfaceHeight(level, sky) != Integer.MIN_VALUE, "Floating island must have its own red surface");
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            helper.assertTrue(surfaceHeight(level, sky.relative(direction, 22)) != Integer.MIN_VALUE,
                    "Irregular floating island must retain a broad, connected surface");
        }
        int asymmetricColumns = 0;
        int crystals = 0;
        java.util.Set<Integer> heights = new java.util.HashSet<>();
        for (int x = -40; x <= 40; x++) {
            for (int z = -40; z <= 40; z++) {
                if (level.getBlockState(sky.offset(x, 0, z)).isAir()
                        != level.getBlockState(sky.offset(-x, 0, z)).isAir()) { asymmetricColumns++; }
                int height = surfaceHeight(level, sky.offset(x, 0, z));
                if (height != Integer.MIN_VALUE) {
                    heights.add(height);
                    if (level.getBlockState(sky.offset(x, height + 1, z)).is(ModBlocks.SMART_CRYSTAL.get())) { crystals++; }
                }
            }
        }
        helper.assertTrue(asymmetricColumns > 0 && heights.size() >= 6
                        && java.util.Collections.max(heights) - java.util.Collections.min(heights) >= 6,
                "Floating islands must have real hills and depressions, not a flat two-block cap");
        helper.assertTrue(crystals >= 10 && crystals < 150, "Large islands must have sparse crystals with ample open ground");
        boolean hanging = false;
        for (int y = 14; y <= 32; y++) {
            var state = level.getBlockState(sky.below(y));
            if (state.is(ModBlocks.SMART_PILLAR.get()) || state.is(ModBlocks.SMART_RESONATOR.get())) { hanging = true; }
        }
        helper.assertTrue(hanging, "Floating island must have a hanging illuminated remnant");
        helper.succeed();
    }

    private static int surfaceHeight(net.minecraft.world.level.Level level, BlockPos column) {
        for (int y = 14; y >= -3; y--) {
            if (level.getBlockState(column.above(y)).is(ModBlocks.SMART_CRUST.get())) { return y; }
        }
        return Integer.MIN_VALUE;
    }
}

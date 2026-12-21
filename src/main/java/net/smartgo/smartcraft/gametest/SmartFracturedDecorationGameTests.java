package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.SmartFracturedDecoration;
import net.smartgo.smartcraft.worldgen.SmartFracturedTerrain;

/** Dedicated namespace lets this worldgen regression suite run without unrelated dimension tests. */
@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class SmartFracturedDecorationGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void islandTopMixesMasonryWhileItsInteriorKeepsFloatingStone(GameTestHelper helper) {
        for (boolean ruins : new boolean[] {false, true}) {
            var island = new net.smartgo.smartcraft.worldgen.SmartFracturedIslands.Island(
                    new BlockPos(0, 150, 0), 14, 12, 0, 7, ruins, true, 721);
            var plan = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.blueprint(island);
            int polished = 0, bricks = 0, interior = 0;
            for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
                var column = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                var top = plan.get(island.center().offset(x, column.top(), z));
                helper.assertTrue(!top.is(ModBlocks.SMART_FLOATING_STONE.get()), "Floating stone must stay below the upper surface");
                if (top.is(ModBlocks.SMART_POLISHED_STONE.get())) { polished++; }
                if (top.is(ModBlocks.SMART_ANCIENT_BRICKS.get())) { bricks++; }
                for (int y = column.bottom(); y < column.top(); y++) {
                    if (plan.get(island.center().offset(x, y, z)).is(ModBlocks.SMART_FLOATING_STONE.get())) { interior++; }
                }
            }
            helper.assertTrue(polished > 20 && bricks > 20 && interior > 200,
                    "Both upper materials must be visible while the rock interior stays intact");
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void largerIslandsKeepSyncedEnergyAndAttachedVines(GameTestHelper helper) {
        var island = new net.smartgo.smartcraft.worldgen.SmartFracturedIslands.Island(
                new BlockPos(0, 150, 0), 16, 14, 1, 7, true, true, 9182);
        var plan = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.blueprint(island);
        int vines = 0;
        for (var entry : plan.entrySet()) {
            if (!entry.getValue().is(ModBlocks.SMART_CRIMSON_VINES.get())) { continue; }
            vines++;
            var above = plan.get(entry.getKey().above());
            helper.assertTrue(above != null && (above.is(ModBlocks.SMART_CRIMSON_VINES.get()) || above.is(ModBlocks.SMART_FLOATING_STONE.get())),
                    "Hanging vines must have continuous support from the island");
            helper.assertTrue(entry.getKey().getY() >= island.center().getY() + 3 - island.thickness(),
                    "Vines must not extend into the terrain clearance");
        }
        helper.assertTrue(vines >= 3 && vines <= 25, "Each large island should carry a few short vine chains");
        var pos = island.center().above(4);
        var emitter = new net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity(pos, ModBlocks.SMART_ENERGY_EMITTER.get().defaultBlockState());
        emitter.configure(island, false);
        var copy = new net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity(pos, ModBlocks.SMART_ENERGY_EMITTER.get().defaultBlockState());
        copy.load(emitter.getUpdateTag());
        helper.assertTrue(copy.rays().equals(emitter.rays()), "Larger dimensions must survive saving and syncing without changing the light");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void crimsonVinesHangAndBreakWhenSupportIsRemoved(GameTestHelper helper) {
        BlockPos top = helper.absolutePos(new BlockPos(3, 5, 3));
        var level = helper.getLevel();
        level.setBlock(top, ModBlocks.SMART_FLOATING_STONE.get().defaultBlockState(), 3);
        level.setBlock(top.below(), ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState(), 3);
        level.setBlock(top.below(2), ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState(), 3);
        helper.assertTrue(level.getBlockState(top.below()).canSurvive(level, top.below()), "Top vine must hang from the rock");
        helper.assertTrue(!level.getBlockState(top.below()).getValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP),
                "An extended vine must use the continuous stem model");
        helper.assertTrue(level.getBlockState(top.below(2)).getValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP),
                "The final segment must use the tip model");
        level.setBlock(top, Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(level.isEmptyBlock(top.below()) && level.isEmptyBlock(top.below(2)), "Unsupported chains must not float in the air");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void invertedConeIsWideShallowAndUsesRockSlabs(GameTestHelper helper) {
        for (int radius : new int[] {6, 10, 14}) {
            var island = new net.smartgo.smartcraft.worldgen.SmartFracturedIslands.Island(
                    new BlockPos(0, 150, 0), radius, Math.max(5, radius - 2), 0, 7, true, true, 53);
            var center = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.column(island, 0, 0);
            var middle = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.column(island, radius / 2, 0);
            var edge = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.column(island, (int) (radius * 0.8), 0);
            helper.assertTrue(center.bottom() < middle.bottom() && middle.bottom() < edge.bottom(),
                    "Underside must converge toward one central point");
            helper.assertTrue(radius * 2 >= (center.top() - center.bottom() + 1) * 2,
                    "Cone must remain at least twice as wide as it is deep");
            var plan = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.blueprint(island);
            long slabs = plan.values().stream().filter(s -> s.is(ModBlocks.SMART_FLOATING_STONE_SLAB.get())).count();
            helper.assertTrue(slabs >= 5, "Rock slabs must soften the underside terraces");
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void coneIslandsKeepTheirCompactSpacingAndThickness(GameTestHelper helper) {
        SmartFracturedGameTests.compactIslandsStaySeparatedAndTaperBelow(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void islandRuinsKeepTheirCornicesAndDistinctLayouts(GameTestHelper helper) {
        SmartFracturedGameTests.architecturalIslandsHaveCornicesCapitalsAndDifferentRuins(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void islandHangingMasonryIsAttachedAndGrowthStaysSparse(GameTestHelper helper) {
        for (int seed = 0; seed < 8; seed++) {
            var island = new net.smartgo.smartcraft.worldgen.SmartFracturedIslands.Island(
                    new BlockPos(0, 150, 0), 12, 10, seed % 4, 7, true, true, seed);
            var plan = net.smartgo.smartcraft.worldgen.SmartFracturedIslands.blueprint(island);
            int hanging = 0, growth = 0;
            for (var entry : plan.entrySet()) {
                var state = entry.getValue();
                if (state.is(ModBlocks.SMART_FRACTURED_CRYSTAL.get()) || state.is(ModBlocks.SMART_CRIMSON_SPROUTS.get())) { growth++; }
                var pos = entry.getKey();
                if (!state.is(ModBlocks.SMART_ANCIENT_WALL.get()) || pos.getY() >= island.center().getY()) { continue; }
                hanging++;
                boolean attached = false;
                for (int up = 1; up <= 5; up++) {
                    var above = plan.get(pos.above(up));
                    if (above == null) { break; }
                    if (!above.is(ModBlocks.SMART_ANCIENT_WALL.get()) && !above.is(ModBlocks.SMART_ANCIENT_SLAB.get())) {
                        attached = true; break;
                    }
                }
                helper.assertTrue(attached, "Hanging walls must attach to the island body");
                helper.assertTrue(pos.getY() >= island.center().getY() - island.thickness() - 1,
                        "Hanging ornaments must preserve terrain clearance");
            }
            helper.assertTrue(hanging >= 5, "The underside must visibly contain attached hanging masonry");
            helper.assertTrue(growth > 0 && growth <= 8, "Island plants must remain sparse");
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void dryShoreGeneratesCrystalsSproutsAndMossWithoutPedestals(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int crystals = 0, sprouts = 0, moss = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BlockPos pos = new BlockPos(origin.getX() + x, 82, origin.getZ() + z);
                level.setBlock(pos.below(), ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState(), 2);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                // A real fluid below an adjacent shore used to veto crystals through the forest helper.
                level.setBlock(pos.below(2), ModBlocks.DARKGOCUM.get().defaultBlockState(), 2);
                SmartFracturedDecoration.decorateSurface(level, pos, 12345);
                var growth = level.getBlockState(pos);
                if (growth.is(ModBlocks.SMART_FRACTURED_CRYSTAL.get())) { crystals++; }
                if (growth.is(ModBlocks.SMART_CRIMSON_SPROUTS.get())) { sprouts++; }
                if (growth.is(ModBlocks.SMART_CRIMSON_MOSS.get())) { moss++; }
                helper.assertTrue(level.getBlockState(pos.below()).is(ModBlocks.SMART_FRACTURED_SOIL.get()),
                        "Decoration must not replace the ground or add forest pedestals");
                if (!growth.isAir()) { helper.assertTrue(growth.canSurvive(level, pos), "Every growth needs valid support"); }
            }
        }
        helper.assertTrue(crystals >= 2 && sprouts >= 2 && moss >= 2,
                "A dry chunk must visibly contain all three growths: crystals=" + crystals + ", sprouts=" + sprouts + ", moss=" + moss);
        helper.assertTrue(crystals + sprouts + moss <= 80,
                "Decoration must leave most dry ground exposed");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void surfaceScanFindsMountainBelowIslandAndRejectsWater(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int x = origin.getX(), z = origin.getZ();
        for (int y = SmartFracturedTerrain.DARKGOCUM_LEVEL + 1; y <= 150; y++) {
            level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos ground = new BlockPos(x, 80, z);
        level.setBlock(ground, ModBlocks.SMART_ASH.get().defaultBlockState(), 2);
        level.setBlock(new BlockPos(x, 145, z), ModBlocks.SMART_FLOATING_STONE.get().defaultBlockState(), 2);
        helper.assertTrue(ground.above().equals(SmartFracturedDecoration.drySurface(level, x, z)),
                "A floating island must not hide the mountain surface");
        level.setBlock(ground.above(), ModBlocks.DARKGOCUM.get().defaultBlockState(), 2);
        helper.assertTrue(SmartFracturedDecoration.drySurface(level, x, z) == null, "Submerged ground must stay undecorated");
        helper.assertTrue(!SmartFracturedDecoration.decorateSurface(level, ground.above(), 12345),
                "Decoration must never replace Darkgocum");
        helper.succeed();
    }
}

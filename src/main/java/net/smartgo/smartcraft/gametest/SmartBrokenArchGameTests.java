package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class SmartBrokenArchGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void robustArchHasAsymmetricPillarsCarvingsAndHangingLanterns(GameTestHelper helper) {
        var variants = new HashSet<Integer>();
        for (long seed = 0; seed < 16; seed++) {
            var design = SmartBrokenArch.design(seed);
            var plan = SmartBrokenArch.blueprint(BlockPos.ZERO, seed, (x, z) -> -1);
            helper.assertTrue(design.leftHeight() > design.rightHeight() && design.leftHeight() <= 14 && design.rightHeight() >= 9,
                    "Pillars must retain the reference's asymmetric 9-14 block heights");
            helper.assertTrue(design.halfSpan() * 2 >= 7 && design.halfSpan() * 2 <= 11, "Pillars must stay 7-11 blocks apart");
            int lanterns = 0, carved = 0, red = 0;
            var rotatedX = new BlockPos(1, 0, 0).rotate(design.rotation());
            for (var entry : plan.entrySet()) {
                var state = entry.getValue();
                int localX = entry.getKey().getX() * rotatedX.getX() + entry.getKey().getZ() * rotatedX.getZ();
                helper.assertTrue(entry.getKey().getY() < 5 || localX < 0 || localX > 1, "The upper arms must never close the broken central gap");
                if (state.is(Blocks.LANTERN)) {
                    lanterns++;
                    helper.assertTrue(state.getValue(LanternBlock.HANGING) && plan.get(entry.getKey().above()).is(Blocks.CHAIN),
                            "Every lantern must hang from a real chain");
                }
                if (state.is(ModBlocks.SMART_ANCIENT_STAIRS.get()) || state.is(ModBlocks.SMART_ANCIENT_SLAB.get())) { carved++; }
                if (state.is(ModBlocks.SMART_RUNE_BRICKS.get())) { red++; }
            }
            helper.assertTrue(lanterns == 2 && carved >= 30 && red > 0 && red < plan.size() / 12,
                    "Robust masonry needs carved details and only restrained red accents");
            variants.add(plan.hashCode());
        }
        helper.assertTrue(variants.size() >= 8, "Seeds must vary heights, wear and orientation");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void brokenRuinsRemainConnectedToTheirFoundations(GameTestHelper helper) {
        SmartFracturedGameTests.groundedArchitectureHasSupportedFragments(helper);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void brokenArchRejectsWaterAndCliffs(GameTestHelper helper) {
        helper.assertTrue(SmartBrokenArch.onTerrain(new BlockPos(0, 64, 0), 41, (x, z) -> 60).isEmpty(), "Do not bury an arch in Darkgocum");
        helper.assertTrue(SmartBrokenArch.onTerrain(new BlockPos(0, 81, 0), 41, (x, z) -> x < 0 ? 80 : 94).isEmpty(), "Do not hang foundations over a cliff");
        helper.assertTrue(!SmartBrokenArch.onTerrain(new BlockPos(0, 81, 0), 41, (x, z) -> 80).isEmpty(), "Dry broad ground must accept an arch");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 100)
    public static void broadIslandCanCarryBrokenArchWithoutLosingItsController(GameTestHelper helper) {
        var island = new SmartFracturedIslands.Island(new BlockPos(0, 150, 0), 16, 14, 0, 7, true, true, 9280);
        var plan = SmartFracturedIslands.blueprint(island);
        long lanterns = plan.values().stream().filter(s -> s.is(Blocks.LANTERN)).count();
        helper.assertTrue(lanterns == 2, "A selected broad island must receive the robust arch variant");
        helper.assertTrue(plan.get(island.center().above(4)).is(ModBlocks.SMART_ENERGY_EMITTER.get())
                        && SmartFracturedIslands.isUpperSurface(plan.get(island.center().above(3))),
                "The island's light controller must retain a supported central platform");
        var occupied = new LinkedHashMap<>(plan);
        var before = new LinkedHashMap<>(occupied);
        helper.assertTrue(!SmartBrokenArch.onIsland(occupied, island) && occupied.equals(before),
                "An occupied court must be rejected atomically instead of overwriting an existing structure");
        helper.succeed();
    }
}

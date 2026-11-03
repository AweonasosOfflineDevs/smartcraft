package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmartIslandEnergyGameTests {
    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 240)
    public static void previewHasOneCentralSyncedBeamAndOneController(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(BlockPos.ZERO);
        BlockPos center = new BlockPos(origin.getX() + 2048, 220, origin.getZ() + 2048);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-14, -25, -14), center.offset(14, 14, 14))) {
            if (!level.isEmptyBlock(pos)) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2); }
        }
        helper.assertTrue(SmartEnergyTestIsland.generate(level, center), "The explicit preview island must generate");
        var controller = (SmartEnergyEmitterBlockEntity) level.getBlockEntity(center.above(4));
        helper.assertTrue(controller != null && controller.rays().size() == 1, "Preview must have exactly one central beam");
        int controllers = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-14, -25, -14), center.offset(14, 14, 14))) {
            if (level.getBlockState(pos).is(ModBlocks.SMART_ENERGY_EMITTER.get())) { controllers++; }
        }
        helper.assertTrue(controllers == 1, "The island must have a single controller");
        var copy = new SmartEnergyEmitterBlockEntity(controller.getBlockPos(), controller.getBlockState());
        copy.load(controller.getUpdateTag());
        helper.assertTrue(copy.rays().equals(controller.rays()), "Chunk synchronization must reproduce every ray exactly");
        var lengths = new java.util.HashSet<Float>();
        var widths = new java.util.HashSet<Float>();
        for (var ray : controller.rays()) {
            lengths.add(ray.length()); widths.add(ray.coreWidth());
            Vec3 top = ray.origin().add(controller.getBlockPos().getX(), controller.getBlockPos().getY(), controller.getBlockPos().getZ());
            helper.assertTrue(copy.getRenderBoundingBox().contains(top)
                            && copy.getRenderBoundingBox().contains(top.add(0, -ray.length(), 0)),
                    "Culling bounds must include both ends of every ray");
            var point = BlockPos.containing(top.add(0, -20, 0));
            helper.assertTrue(level.getBlockState(point).isAir(), "Energy must not create collision blocks below the island");
        }
        helper.assertTrue(lengths.size() == 1 && widths.size() == 1, "The preview must not retain the old five-beam layout");
        var empty = new SmartEnergyEmitterBlockEntity(center, ModBlocks.SMART_ENERGY_EMITTER.get().defaultBlockState());
        helper.assertTrue(empty.rays().isEmpty(), "A manually placed unconfigured controller must not create arbitrary rays");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "smart_fractured", timeoutTicks = 100)
    public static void everyIslandHasOneDeterministicCentralBeam(GameTestHelper helper) {
        int count = 0, exceptional = 0;
        for (int gx = -6; gx <= 6; gx++) {
            for (int gz = -6; gz <= 6; gz++) {
                for (var island : SmartFracturedIslands.islands(12345, gx, gz)) {
                    BlockPos emitter = island.center().above(4);
                    var rays = SmartIslandEnergy.layout(island, emitter, false);
                    helper.assertTrue(rays.equals(SmartIslandEnergy.layout(island, emitter, false)), "Layouts must be stable across reloads");
                    count++;
                    helper.assertTrue(island.energy() && rays.size() == 1, "Every fractured island must have exactly one beam");
                    var origins = new java.util.HashSet<net.minecraft.world.phys.Vec3>();
                    for (var ray : rays) {
                        origins.add(ray.origin());
                        helper.assertTrue(ray.coreWidth() >= 0.849F && ray.coreWidth() <= 1.101F
                                        && ray.haloWidth() >= 2.199F && ray.haloWidth() <= 2.801F
                                        && ray.length() >= 48 && ray.length() <= 120 && ray.gapStart() < 0,
                                "The single continuous beam must have medium thickness and a soft halo");
                        helper.assertTrue(Math.abs(emitter.getX() + ray.origin().x - island.center().getX() - 0.5) < 0.001
                                        && Math.abs(emitter.getZ() + ray.origin().z - island.center().getZ() - 0.5) < 0.001,
                                "The light must originate at the exact center of the island underside");
                        if (ray.length() > 90) { exceptional++; }
                    }
                    helper.assertTrue(origins.size() == rays.size(), "No duplicate origins per island");
                }
            }
        }
        helper.assertTrue(count > 30 && exceptional > 0, "All island layouts must be covered, including occasional long beams");
        helper.succeed();
    }
}

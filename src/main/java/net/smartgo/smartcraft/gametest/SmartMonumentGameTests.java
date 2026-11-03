package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.worldgen.SmartMonument;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartMonumentGameTests {
    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 120)
    public static void worldMonumentGeneratesOncePerChunkAndPreservesEdits(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        var plan = SmartMonument.blueprint();
        helper.assertTrue(level.getMaxBuildHeight() > SmartMonument.CENTER.getY() + SmartMonument.CORE_HALF_SIZE * 1.8,
                "Smart dimension must support the giant monument above the vanilla height limit");
        helper.assertTrue(SmartMonument.RADIUS * 2 > 1500, "Monument must have a kilometer-scale footprint");
        var below = new net.minecraft.world.phys.Vec3(SmartMonument.CENTER.getX(), 100, SmartMonument.CENTER.getZ());
        var clouds = new net.minecraft.world.phys.Vec3(SmartMonument.CENTER.getX(), 1050, SmartMonument.CENTER.getZ());
        var above = net.minecraft.world.phys.Vec3.atCenterOf(SmartMonument.CENTER);
        helper.assertTrue(SmartMonument.cloudStrength(below) == 0 && SmartMonument.cloudStrength(clouds) > 0.95
                        && SmartMonument.cloudStrength(above) == 0,
                "Cloud transition must be localized to the approach altitude, clearing above and below it");
        helper.assertTrue(SmartMonument.approachDetail(below) == 0 && SmartMonument.approachDetail(above) == 1,
                "Ground view must use the image, while high-altitude approach reveals detailed geometry");
        for (int height = 1000; height <= 1100; height += 10) {
            var transition = new net.minecraft.world.phys.Vec3(SmartMonument.CENTER.getX(), height, SmartMonument.CENTER.getZ());
            helper.assertTrue(SmartMonument.cloudStrength(transition) > 0.99F,
                    "The entire image/detail handoff must happen inside opaque clouds");
        }
        helper.assertTrue(SmartMonument.cloudStrength(new net.minecraft.world.phys.Vec3(0,1050,0)) > 0.99F,
                "Ascending from the arrival point must also pass through the dense cloud layer");
        helper.assertTrue(plan.size() > 15000, "Landscape monument must be a substantial explorable structure");
        helper.assertTrue(plan.get(SmartMonument.CORE_MARKER).is(ModBlocks.SMART_RESONATOR.get()), "World and distant core must share one marker position");
        long lit = plan.values().stream().filter(state -> state.is(ModBlocks.SMART_RESONATOR.get())).count();
        helper.assertTrue(lit > 500, "Ring silhouette must include its crimson illuminated seams");
        ChunkPos chunk = new ChunkPos(SmartMonument.CORE_MARKER);
        level.getChunk(chunk.x, chunk.z);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        BlockPos adjacent = new BlockPos(chunk.getMinBlockX() - 1, SmartMonument.CORE_MARKER.getY(), SmartMonument.CORE_MARKER.getZ());
        var adjacentBefore = level.getBlockState(adjacent);
        level.setBlock(adjacent, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        BlockPos container = SmartMonument.CORE_MARKER.east(4);
        level.setBlock(container, Blocks.CHEST.defaultBlockState(), 3);
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "Loaded monument chunk must generate");
        helper.assertTrue(level.getBlockState(SmartMonument.CORE_MARKER).is(ModBlocks.SMART_RESONATOR.get()), "Central observation platform must be physically built");
        helper.assertTrue(level.getBlockState(container).is(Blocks.CHEST), "Retrofit must preserve a player's container");
        helper.assertTrue(level.getBlockState(adjacent).is(Blocks.GOLD_BLOCK), "Chunk generation must never write into a neighbor");
        var data = level.getDataStorage().get(SmartMonumentGeneration.Data::load, "smartcraft_monument");
        CompoundTag saved = data.save(new CompoundTag());
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(saved));
        level.setBlock(SmartMonument.CORE_MARKER, Blocks.AIR.defaultBlockState(), 3);
        helper.assertTrue(!SmartMonumentGeneration.generateChunk(level, chunk)
                && level.isEmptyBlock(SmartMonument.CORE_MARKER), "Reloading must preserve edits rather than rebuild the monument");
        level.setBlock(SmartMonument.CORE_MARKER, plan.get(SmartMonument.CORE_MARKER), 3);
        level.setBlock(container, plan.get(container), 3);
        level.setBlock(adjacent, adjacentBefore, 3);
        helper.succeed();
    }
}

package net.smartgo.smartcraft.gametest;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartValveBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPlant;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV15;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/** Sector II of the Smart Monument: the Energy Distribution Plant and its four valves. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartPlantGameTests {
    /** From the first tower's gate, on foot and with every circuit dead: both halls of both halves, the hubs over the void, the valves and the second tower. */
    @GameTest(template = "test/empty", batch = "smart_plant", timeoutTicks = 400)
    public static void plantCanBeWalkedFromTowerToTower(GameTestHelper helper) {
        RingWalk ring = new RingWalk(296, 712, -60, 100, 296, 712);
        ring.walkFrom(660, 62, 316);
        // Half A has u along z and v along x; half B the other way round. {name, half A, u0, u1, first layer, v0, v1}
        Object[][] rooms = {{"reception", true, 312, 359, 62, 604, 691}, {"control", true, 362, 407, 54, 556, 643}, {"collectors", true, 410, 455, 46, 532, 619},
                {"pumps", true, 312, 359, 16, 604, 691}, {"tanks", true, 362, 407, 8, 556, 643}, {"aqueduct", true, 410, 455, 0, 532, 619},
                {"accumulators", false, 312, 359, 1, 604, 691}, {"reactor", false, 362, 407, 13, 556, 643}, {"turbines", false, 410, 455, 25, 532, 619},
                {"contaminated", false, 312, 359, -45, 604, 691}, {"filters", false, 362, 407, -33, 556, 643}, {"canals", false, 410, 455, -21, 532, 619}};
        for (Object[] r : rooms) {
            int stand = 0, reached = 0, y = (int) r[4];
            for (int u = (int) r[2]; u <= (int) r[3]; u++) {
                for (int v = (int) r[5]; v <= (int) r[6]; v++) {
                    int x = (boolean) r[1] ? v : u, z = (boolean) r[1] ? u : v;
                    if (!ring.stand(x, y, z)) { continue; }
                    stand++;
                    if (ring.reached(x, y, z)) { reached++; }
                }
            }
            helper.assertTrue(stand > 400 && reached > stand * 0.75, "Room not open to walkers: " + r[0] + " " + reached + "/" + stand);
        }
        helper.assertTrue(ring.reachedOnLevel(36, 536, 536, 14) > 300 && ring.reachedOnLevel(-10, 536, 536, 14) > 150, "Both platforms of the hub are reached over the void");
        for (int i = 0; i < SmartPlant.CIRCUITS.count; i++) {
            BlockPos at = SmartMonumentSectorTwo.valve(i).subtract(SmartMonument.CENTER);
            helper.assertTrue(ring.reachedNear(at.getX(), at.getY() - 1, at.getZ(), 3), "Valve " + i + " must be within reach before any circuit is on");
        }
        helper.assertTrue(ring.reachedNear(315, 1, 660, 2) && ring.reachedNear(315, -45, 660, 2), "The plant leads on to the second tower on both halls");
        helper.assertTrue(ring.reachedOnLevel(13, 371, 656, 8) == 0, "The reactor's vault is shut until the plant runs");
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_plant", timeoutTicks = 600)
    public static void fourValvesWakeTheirCircuitsAndThenTheReactor(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        level.getDataStorage().set("smartcraft_plant", new SmartCircuits.Data());
        // The chunks of the four valves and of the vault's door.
        var chunks = new HashSet<ChunkPos>();
        for (int i = 0; i < SmartPlant.CIRCUITS.count; i++) { chunks.add(new ChunkPos(SmartMonumentSectorTwo.valve(i))); }
        BlockPos door = SmartMonument.CENTER.offset(371, 14, 646);
        chunks.add(new ChunkPos(door));
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        var player = helper.makeMockPlayer();
        BlockPos first = SmartMonumentSectorTwo.valve(1);
        var tank = SmartMonumentSectorTwo.circuits(new ChunkPos(first)).stream().filter(cell -> cell.circuit() == 1).toList();
        helper.assertTrue(tank.size() > 20, "The second valve's own chunk has cells of its circuit");
        for (var cell : tank) { helper.assertTrue(level.getBlockState(cell.pos()).is(cell.off().getBlock()), "The plant is built dead: " + level.getBlockState(cell.pos()) + " at " + cell.pos()); }
        // What a player built where water should come stays.
        BlockPos mine = tank.stream().filter(cell -> cell.off().isAir()).findFirst().orElseThrow().pos();
        level.setBlock(mine, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
        turn(helper, level, player, 1);
        helper.assertTrue(SmartPlant.CIRCUITS.state(level) == 0b0010 && level.getBlockState(first).getValue(SmartValveBlock.OPEN), "Turning the valve opens its circuit");
        turn(helper, level, player, 1);
        helper.assertTrue(SmartPlant.CIRCUITS.state(level) == 0b0010 && level.getBlockState(first).getValue(SmartValveBlock.OPEN), "An open valve of the plant does not close again");
        helper.startSequence().thenExecuteAfter(100, () -> {
            for (var cell : tank) {
                if (cell.pos().equals(mine)) { continue; }
                helper.assertTrue(level.getBlockState(cell.pos()).is(cell.on().getBlock()), "The circuit is alive: " + level.getBlockState(cell.pos()) + " at " + cell.pos());
            }
            helper.assertTrue(level.getBlockState(mine).is(Blocks.GOLD_BLOCK), "The player's block stays");
            helper.assertTrue(!level.isEmptyBlock(door), "One valve does not open the vault");
            for (int i : new int[]{0, 2, 3}) { turn(helper, level, player, i); }
            helper.assertTrue(SmartPlant.CIRCUITS.state(level) == SmartPlant.CIRCUITS.all(), "Four valves open, the reactor not yet running");
        }).thenExecuteAfter(SmartPlant.CIRCUITS.delay + 100, () -> {
            helper.assertTrue(SmartPlant.CIRCUITS.state(level) == (SmartPlant.CIRCUITS.all() | SmartPlant.CIRCUITS.running()), "The reactor starts by itself after the last valve");
            helper.assertTrue(level.isEmptyBlock(door), "The running reactor opens its vault");
            // The plant remembers, also through a save.
            var saved = SmartCircuits.Data.load(new SmartPlantSnapshot(level).tag);
            level.getDataStorage().set("smartcraft_plant", saved);
            helper.assertTrue(SmartPlant.CIRCUITS.state(level) == (SmartPlant.CIRCUITS.all() | SmartPlant.CIRCUITS.running()) && SmartPlant.CIRCUITS.refresh(level, new ChunkPos(first)) == 0, "Saved and loaded, the plant still runs and repeats no work");
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getDataStorage().set("smartcraft_plant", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }
    private record SmartPlantSnapshot(CompoundTag tag) {
        SmartPlantSnapshot(net.minecraft.server.level.ServerLevel level) { this(level.getDataStorage().get(SmartCircuits.Data::load, "smartcraft_plant").save(new CompoundTag())); }
    }
    private static void turn(GameTestHelper helper, net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.player.Player player, int index) {
        BlockPos pos = SmartMonumentSectorTwo.valve(index);
        var state = level.getBlockState(pos);
        helper.assertTrue(state.is(ModBlocks.SMART_VALVE.get()), "Valve " + index + " stands where the plant expects it, found " + state);
        helper.assertTrue(state.getDestroySpeed(level, pos) < 0, "Valves cannot be broken");
        state.use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    @GameTest(template = "test/empty", batch = "smart_plant_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesThePlantAroundThePlayersWork(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(640, 0, 384));
        var old = LegacySmartMonumentV15.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 15);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 15 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the plant");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

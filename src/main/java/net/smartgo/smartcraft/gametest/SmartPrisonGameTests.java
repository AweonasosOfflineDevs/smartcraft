package net.smartgo.smartcraft.gametest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartCellDoorBlock;
import net.smartgo.smartcraft.block.custom.SmartLockBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV16;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorThree;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/** Sector III of the Smart Monument: the Prison, its jailers and its three locks. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartPrisonGameTests {
    /** {x0, x1, z0, z1, first free layer} of every room outside the Pit. */
    private static final int[][] ROOMS = {{194, 235, 652, 739, 1}, {194, 235, 652, 739, -22}, {194, 235, 652, 739, -45}, {144, 191, 652, 739, 1}, {144, 191, 652, 739, -14}, {144, 191, 652, 739, -32},
            {144, 191, 652, 739, -45}, {62, 139, 676, 763, -20}, {62, 139, 676, 763, -38}, {62, 139, 676, 763, -56}, {-140, -63, 676, 763, -52}, {-140, -63, 676, 763, -70}, {-140, -63, 676, 763, -88},
            {-140, -63, 676, 763, -106}, {-192, -145, 652, 739, -70}, {-192, -145, 652, 739, -88}, {-192, -145, 652, 739, -106}, {-192, -145, 652, 739, -120}, {-192, -145, 652, 739, -134},
            {-236, -195, 652, 739, -88}, {-236, -195, 652, 739, -112}, {-236, -195, 652, 739, -134}};
    private static final int[] TIERS = {-34, -43, -52, -61, -70, -79, -88, -97, -106};
    private static final int LAST_CELL = -134;

    /** What the locks hold back really is out of reach until they open, one after the other, and each key's holder is within reach before. */
    @GameTest(template = "test/empty", batch = "smart_prison", timeoutTicks = 600)
    public static void locksOpenThePrisonStepByStep(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-250, 250, -140, 8, 672 - 48, 767);
        walk(ring);
        for (int[] r : ROOMS) {
            int stand = 0, reached = 0;
            for (int x = r[0]; x <= r[1]; x++) { for (int z = r[2]; z <= r[3]; z++) { if (ring.stand(x, r[4], z)) { stand++; if (ring.reached(x, r[4], z)) { reached++; } } } }
            helper.assertTrue(stand > 500 && reached > stand * 0.7, "Room not open to walkers: x " + r[0] + " y " + r[4] + ": " + reached + "/" + stand);
        }
        helper.assertTrue(ring.reachedNear(0, 1, 690, 14) || ring.reachedNear(0, 1, 680, 3), "The ramp from the arena leads into the Pit");
        helper.assertTrue(ring.reachedNear(245, 1, 660, 3) && ring.reachedNear(245, -45, 660, 3) && ring.reachedNear(-246, -88, 660, 3) && ring.reachedNear(-246, -134, 660, 3), "Both towers are joined on both halls");
        // Upper tiers and the lowest ones (from isolation) are open; between the grates and under the Pit, nothing.
        expect(helper, ring, "locked", true, true, true, true, false, false, false, true, true, false);
        reach(helper, ring, SmartMonumentSectorThree.post(0), "the yard's jailer"); reach(helper, ring, SmartMonumentSectorThree.lock(0).north(), "the first lock");
        open(ring, 0);
        expect(helper, ring, "first lock", true, true, true, true, true, true, true, true, true, false);
        reach(helper, ring, SmartMonumentSectorThree.post(1), "the Pit's jailer"); reach(helper, ring, SmartMonumentSectorThree.lock(1).north(), "the second lock");
        open(ring, 1);
        reach(helper, ring, SmartMonumentSectorThree.post(2), "isolation's jailer"); reach(helper, ring, SmartMonumentSectorThree.lock(2).north(), "the third lock");
        expect(helper, ring, "second lock", true, true, true, true, true, true, true, true, true, false);
        open(ring, SmartMonumentSectorThree.LOCKS);
        expect(helper, ring, "last cell", true, true, true, true, true, true, true, true, true, true);
        helper.succeed();
    }
    private static void walk(RingWalk ring) { ring.walkFrom(248, 1, 660); }
    private static void open(RingWalk ring, int circuit) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-250, 0, 624)), high = new ChunkPos(SmartMonument.CENTER.offset(250, 0, 767));
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { for (var cell : SmartMonumentSectorThree.circuits(new ChunkPos(x, z))) { if (cell.circuit() == circuit) { ring.change(cell.pos(), cell.on()); } } } }
        walk(ring);
    }
    /** The nine tiers' galleries, away from the grates and stairs, and the last cell. */
    private static void expect(GameTestHelper helper, RingWalk ring, String when, boolean... open) {
        for (int i = 0; i <= TIERS.length; i++) {
            int y = i < TIERS.length ? TIERS[i] : LAST_CELL, count = i < TIERS.length ? ring.reachedOnLevel(y, 0, 686, 2) : ring.reachedOnLevel(y, 0, 720, 20);
            helper.assertTrue(count > 3 == open[i], when + ": level " + y + " should be " + (open[i] ? "open" : "shut") + ", reached " + count);
        }
    }
    private static void reach(GameTestHelper helper, RingWalk ring, BlockPos pos, String what) {
        BlockPos at = pos.subtract(SmartMonument.CENTER);
        helper.assertTrue(ring.reachedNear(at.getX(), at.getY(), at.getZ(), 3), "Out of reach: " + what);
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void reset(ServerLevel level) {
        level.getDataStorage().set("smartcraft_prison", new SmartCircuits.Data());
        level.getDataStorage().set("smartcraft_jailers", new SmartPrison.Jailers());
    }

    @GameTest(template = "test/empty", batch = "smart_prison_locks", timeoutTicks = 24000)
    public static void jailersDropTheKeysThatOpenTheGrates(GameTestHelper helper) {
        var level = smart(helper);
        reset(level);
        var chunks = new HashSet<ChunkPos>();
        for (int i = 0; i < SmartMonumentSectorThree.LOCKS; i++) { chunks.add(new ChunkPos(SmartMonumentSectorThree.lock(i))); chunks.add(new ChunkPos(SmartMonumentSectorThree.post(i))); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        ChunkPos shaft = new ChunkPos(SmartMonumentSectorThree.lock(0));
        Map<Integer, List<SmartMonumentSectorTwo.Powered>> cells = new HashMap<>();
        for (var cell : SmartMonumentSectorThree.circuits(shaft)) { cells.computeIfAbsent(cell.circuit(), k -> new java.util.ArrayList<>()).add(cell); }
        helper.assertTrue(cells.get(0).size() > 50 && cells.get(1).size() > 50, "Both grates cross the chunk of their locks");
        BlockPos hatch = SmartMonument.CENTER.offset(-20, -107, 700);
        chunks.add(new ChunkPos(hatch));
        level.setChunkForced(new ChunkPos(hatch).x, new ChunkPos(hatch).z, true);
        level.getChunk(hatch);
        SmartMonumentGeneration.generateChunk(level, new ChunkPos(hatch));
        // Entities only show once their chunk and those around it are all there, which takes a freshly made world a while.
        helper.startSequence().thenWaitUntil(() -> {
            for (int i = 0; i < SmartMonumentSectorThree.LOCKS; i++) {
                BlockPos post = SmartMonumentSectorThree.post(i);
                helper.assertTrue(level.isPositionEntityTicking(post) && level.areEntitiesLoaded(ChunkPos.asLong(post)), "The chunk of jailer " + i + " is not running yet");
            }
        }).thenExecute(() -> {
            // Without its key, or with another's, a lock stays shut.
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SmartLockBlock.key(2)));
            turn(helper, level, player, 0);
            helper.assertTrue(SmartPrison.CIRCUITS.state(level) == 0 && player.getMainHandItem().getCount() == 1, "The wrong key neither opens nor is lost");
            // Somebody comes out of a cell here too, though the ring lets no other mob in.
            BlockPos cell = SmartMonumentSectorThree.post(0).offset(0, 1, 0);
            level.setBlock(cell, ModBlocks.SMART_CELL_DOOR.get().defaultBlockState().setValue(SmartCellDoorBlock.OCCUPIED, true), 2 | 16);
            level.getBlockState(cell).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(cell), Direction.NORTH, cell, false));
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2 | 16);
            var inmates = level.getEntitiesOfClass(Monster.class, new AABB(cell).inflate(6));
            helper.assertTrue(inmates.size() == 1 && SmartPrison.belongs(inmates.get(0)), "A prisoner comes out inside the ring, found " + inmates.size());
            inmates.forEach(net.minecraft.world.entity.Entity::discard);
            for (int i = 0; i < 2; i++) {
                Mob jailer = SmartPrison.summon(level, i);
                helper.assertTrue(jailer != null, "Jailer " + i + " comes to their post");
                helper.assertTrue(jailer.getMaxHealth() >= 90 && jailer.isPersistenceRequired() && SmartPrison.jailer(jailer) == i, "Jailer " + i + " is stronger than the rest and stays: health " + jailer.getMaxHealth() + ", mark " + SmartPrison.jailer(jailer));
                helper.assertTrue(SmartPrison.summon(level, i) == jailer, "There is only one of each");
                jailer.kill();
                var keys = level.getEntitiesOfClass(ItemEntity.class, new AABB(SmartMonumentSectorThree.post(i)).inflate(6), item -> item.getItem().is(SmartLockBlock.key(i(jailer))));
                helper.assertTrue(keys.size() == 1, "The jailer drops exactly one key, found " + keys.size());
                helper.assertTrue(SmartPrison.summon(level, i) == null, "A fallen jailer does not come straight back");
                player.setItemInHand(InteractionHand.MAIN_HAND, keys.get(0).getItem().copy());
                keys.get(0).discard();
                turn(helper, level, player, i);
                helper.assertTrue(player.getMainHandItem().isEmpty(), "The lock keeps the key");
            }
            helper.assertTrue(SmartPrison.CIRCUITS.state(level) == 0b011, "Two locks open");
        }).thenExecuteAfter(80, () -> {
            for (int circuit = 0; circuit < 2; circuit++) { for (var wayOut : cells.get(circuit)) { helper.assertTrue(level.isEmptyBlock(wayOut.pos()), "The grate is gone at " + wayOut.pos()); } }
            helper.assertTrue(level.getBlockState(hatch).is(ModBlocks.SMART_SEALED_BARS.get()), "Two keys do not open the last cell, found " + level.getBlockState(hatch));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SmartLockBlock.key(2)));
            turn(helper, level, player, 2);
        }).thenExecuteAfter(SmartPrison.CIRCUITS.delay + 80, () -> {
            helper.assertTrue(SmartPrison.CIRCUITS.state(level) == (SmartPrison.CIRCUITS.all() | SmartPrison.CIRCUITS.running()), "The third key opens the last cell too");
            helper.assertTrue(level.isEmptyBlock(hatch), "The way down is clear, found " + level.getBlockState(hatch));
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            reset(level);
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }
    private static int i(Mob jailer) { return SmartPrison.jailer(jailer); }
    private static void turn(GameTestHelper helper, ServerLevel level, Player player, int index) {
        BlockPos pos = SmartMonumentSectorThree.lock(index);
        var state = level.getBlockState(pos);
        helper.assertTrue(state.is(ModBlocks.SMART_LOCK.get()) && state.getValue(SmartLockBlock.KEY) == index, "Lock " + index + " is where the prison expects it, found " + state);
        state.use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    /** A cell somebody is still in lets them out once, and only once; the signs beside the cells carry a name. */
    @GameTest(template = "test/empty", batch = "smart_prison_locks", timeoutTicks = 200)
    public static void occupiedCellReleasesItsPrisonerOnce(GameTestHelper helper) {
        BlockPos foot = new BlockPos(1, 2, 1);
        for (int x = 0; x < 3; x++) { for (int z = 0; z < 5; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); } }
        var door = ModBlocks.SMART_CELL_DOOR.get().defaultBlockState().setValue(SmartCellDoorBlock.FACING, Direction.SOUTH).setValue(SmartCellDoorBlock.OCCUPIED, true);
        helper.setBlock(foot, door);
        helper.setBlock(foot.above(), door.setValue(SmartCellDoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var player = helper.makeMockPlayer();
        BlockPos at = helper.absolutePos(foot.above());
        var area = new AABB(helper.absolutePos(foot)).inflate(5);
        for (int i = 0; i < 3; i++) { helper.getLevel().getBlockState(at).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false)); }
        var out = helper.getLevel().getEntitiesOfClass(Monster.class, area);
        helper.assertTrue(out.size() == 1, "One prisoner comes out, found " + out.size());
        helper.assertBlockProperty(foot, SmartCellDoorBlock.OCCUPIED, false);
        helper.assertBlockProperty(foot.above(), SmartCellDoorBlock.OCCUPIED, false);
        helper.assertBlockProperty(foot, SmartCellDoorBlock.OPEN, true);
        out.forEach(net.minecraft.world.entity.Entity::discard);
        BlockPos wall = new BlockPos(1, 2, 4);
        helper.setBlock(wall, Blocks.STONE);
        helper.setBlock(wall.north(), Blocks.CRIMSON_WALL_SIGN);
        SmartMonument.fill(helper.getLevel(), helper.absolutePos(wall.north()), helper.getBlockState(wall.north()));
        var sign = (SignBlockEntity) helper.getBlockEntity(wall.north());
        for (int line = 0; line < 4; line++) { helper.assertTrue(!sign.getFrontText().getMessage(line, false).getString().isBlank(), "Line " + line + " of the sign is written"); }
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_prison_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesThePrisonAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(160, 0, 708));
        var old = LegacySmartMonumentV16.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 16);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 16 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the prison");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

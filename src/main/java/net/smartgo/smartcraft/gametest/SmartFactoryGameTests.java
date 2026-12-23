package net.smartgo.smartcraft.gametest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBreakerBlock;
import net.smartgo.smartcraft.block.custom.SmartConveyorBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartFactory;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SmartGuardian;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV19;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorFive;

/** Sector V of the ring, the Guardian Factory: every floor can be walked to from the ramp, its three lines work, nothing leaks or burns. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartFactoryGameTests {
    /** {u0, u1, v0, v1, first free layer...}: z = u, x = -1 - v. */
    private static final int[][] ROOMS = {{194, 239, 652, 739, -149, -162, -173, -195, -213}, {144, 191, 652, 739, -145, -162, -178, -197, -214}, {62, 141, 676, 763, -151, -172, -192, -214},
            {-60, 59, 676, 763, -151, -172, -196, -214}, {-142, -63, 676, 763, -151, -172, -192, -214}, {-192, -145, 652, 739, -145, -162, -178, -197, -214}, {-240, -195, 652, 739, -149, -162, -173, -195, -213}};

    @GameTest(template = "test/empty", batch = "smart_factory", timeoutTicks = 600)
    public static void everyFloorIsWithinReachFromTheRamp(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-770, -640, -222, -90, -310, 310);
        ring.walkFrom(-660, -95, 0);
        var problems = new StringBuilder();
        int floors = 0;
        for (int[] r : ROOMS) {
            for (int f = 4; f < r.length; f++) {
                int stand = 0, reached = 0;
                for (int u = r[0]; u <= r[1]; u++) { for (int v = r[2]; v <= r[3]; v++) { if (ring.stand(-1 - v, r[f], u)) { stand++; if (ring.reached(-1 - v, r[f], u)) { reached++; } } } }
                floors++;
                if (stand < 500 || reached < stand * 0.7) { problems.append(" u ").append(r[0]).append(" y ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
        for (int[] gate : new int[][]{{246, -149}, {246, -195}, {-247, -149}, {-247, -195}}) { if (!ring.reachedNear(-661, gate[1], gate[0], 3)) { problems.append(" no way to the tower at u ").append(gate[0]).append(" y ").append(gate[1]); } }
        for (int i = 0; i < SmartMonumentSectorFive.LINES; i++) {
            near(ring, problems, SmartMonumentSectorFive.breaker(i), "breaker " + i);
            for (BlockPos hatch : SmartMonumentSectorFive.hatches(i)) { near(ring, problems, hatch, "hatch of line " + i); }
        }
        near(ring, problems, SmartMonumentSectorFive.post(), "the armoured guardian's post");
        BlockPos vault = SmartMonumentSectorFive.vault().subtract(SmartMonument.CENTER);
        if (!ring.reachedNear(vault.getX() + 3, vault.getY(), vault.getZ(), 1)) { problems.append(" the bridge does not get to the Titan"); }
        if (ring.reached(vault.getX() - 3, vault.getY(), vault.getZ())) { problems.append(" the vault is open from the start"); }
        for (int dz = -1; dz <= 0; dz++) { for (var cell : SmartMonumentSectorFive.circuits(new ChunkPos(SmartMonumentSectorFive.vault().offset(0, 0, dz)))) { if (cell.circuit() == SmartMonumentSectorFive.LINES) { ring.change(cell.pos(), cell.on()); } } }
        ring.walkFrom(-660, -95, 0);
        if (!ring.reached(vault.getX() - 3, vault.getY(), vault.getZ())) { problems.append(" the open vault lets nobody in"); }
        helper.assertTrue(problems.length() == 0, "Factory:" + problems);
        helper.assertTrue(floors == 32, "Floors: " + floors);
        helper.succeed();
    }
    private static void near(RingWalk ring, StringBuilder problems, BlockPos pos, String what) {
        BlockPos at = pos.subtract(SmartMonument.CENTER);
        if (!ring.reachedNear(at.getX(), at.getY(), at.getZ(), 2)) { problems.append(" out of reach: ").append(what); }
    }

    /** The molten metal is shut in on every side and has nothing near that it could set alight; the colour stays inside. */
    @GameTest(template = "test/empty", batch = "smart_factory", timeoutTicks = 600)
    public static void metalStaysWhereItIsAndNothingShowsOutside(GameTestHelper helper) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-770, 0, -312)), high = new ChunkPos(SmartMonument.CENTER.offset(-616, 0, 311));
        Map<BlockPos, BlockState> plan = new HashMap<>();
        Set<BlockPos> lava = new HashSet<>();
        int ember = 0, red = 0;
        for (int x = low.x; x <= high.x; x++) {
            for (int z = low.z; z <= high.z; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                if (SmartMonumentSectorFive.near(chunk)) { plan.putAll(SmartMonument.blueprint(chunk)); }
            }
        }
        var problems = new StringBuilder();
        int leaks = 0, fires = 0, outside = 0;
        for (var cell : plan.entrySet()) {
            BlockPos pos = cell.getKey(), at = pos.subtract(SmartMonument.CENTER);
            BlockState state = cell.getValue();
            boolean ours = at.getZ() >= -240 && at.getZ() <= 239;
            if (state.is(Blocks.LAVA)) { lava.add(pos); }
            if (state.is(SectorColour.EMBER.light())) { ember++; }
            boolean buried = at.getY() - (int) Math.floor(at.getX() * 0.16) >= -5;
            if (ours && !buried && state.is(ModBlocks.SMART_RESONATOR.get()) && SmartMonumentPalette.sectorAt(pos.getX(), pos.getY(), pos.getZ()) == 5) { red++; }
            if (SectorColour.EMBER.all().contains(state.getBlock())) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos beside = pos.relative(side);
                    if (!plan.containsKey(beside) && SmartMonumentPalette.sectorAt(beside.getX(), beside.getY(), beside.getZ()) != 5 && Math.abs(at.getZ()) < 239 && outside++ < 4) { problems.append(" colour outside at ").append(at); }
                }
            }
        }
        helper.assertTrue(!SmartMonumentSectorFive.melts(SmartMonument.CENTER) && !SmartMonumentSectorFive.melts(SmartMonument.CENTER.offset(-720, -900, 0)), "Everywhere else lava still turns into Smart water");
        for (BlockPos pos : lava) {
            helper.assertTrue(SmartMonumentSectorFive.melts(pos), "This metal would turn into Smart water: " + pos.subtract(SmartMonument.CENTER));
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                if (side != Direction.UP && !lava.contains(beside) && !plan.containsKey(beside) && leaks++ < 4) { problems.append(" leaks at ").append(pos.subtract(SmartMonument.CENTER)); }
            }
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 3, 2))) {
                BlockState state = plan.get(near);
                if (state != null && state.ignitedByLava() && fires++ < 4) { problems.append(" would burn: ").append(state.getBlock()).append(" at ").append(near.subtract(SmartMonument.CENTER)); }
            }
        }
        helper.assertTrue(problems.length() == 0, "Factory: " + leaks + " leaks, " + fires + " fires, " + outside + " outside:" + problems);
        helper.assertTrue(lava.size() > 3000, "Lava: " + lava.size());
        helper.assertTrue(ember > 2000 && red < ember / 10, "Its lights are of fire: " + ember + ", red " + red);
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void pull(ServerLevel level, Player player, int line) {
        BlockPos pos = SmartMonumentSectorFive.breaker(line);
        level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    @GameTest(template = "test/empty", batch = "smart_factory_mission", timeoutTicks = 24000)
    public static void threeBreakersOpenTheTitan(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_factory", new SmartCircuits.Data());
        level.getDataStorage().set("smartcraft_factory_guard", new SmartFactory.Guard());
        Difficulty before = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        BlockPos vault = SmartMonumentSectorFive.vault(), post = SmartMonumentSectorFive.post(), belt = SmartMonument.CENTER.offset(-1 - 738, -152, -112);
        var chunks = new HashSet<ChunkPos>();
        var places = new HashSet<BlockPos>();
        for (int i = 0; i < 3; i++) { places.add(SmartMonumentSectorFive.breaker(i)); places.addAll(SmartMonumentSectorFive.hatches(i)); }
        places.add(vault); places.add(post); places.add(belt); places.add(SmartMonumentSectorFive.breaker(0).offset(-4, 0, 8));
        for (BlockPos at : places) { chunks.add(new ChunkPos(at)); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        BlockPos metal = SmartMonumentSectorFive.breaker(0).offset(-4, -2, 8);
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos at : places) { helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)), "The factory is not running yet"); }
        }).thenExecute(() -> {
            for (int i = 0; i < 3; i++) { helper.assertTrue(level.getBlockState(SmartMonumentSectorFive.breaker(i)).is(ModBlocks.SMART_BREAKER.get()), "Breaker " + i + " is where it should be: " + level.getBlockState(SmartMonumentSectorFive.breaker(i))); }
            helper.assertTrue(level.getBlockState(metal).is(Blocks.LAVA), "The foundry runs at first: " + level.getBlockState(metal));
            helper.assertTrue(level.getBlockState(belt).is(ModBlocks.SMART_CONVEYOR.get()) && level.getBlockState(belt).getValue(SmartConveyorBlock.RUNNING), "So do the belts: " + level.getBlockState(belt));
            for (int i = 0; i < SmartFactory.MOST; i++) {
                SmartGuardian made = SmartFactory.produce(level, 0);
                helper.assertTrue(made != null && made.isAlive() && !made.isRemoved() && SmartPrison.belongs(made) && SmartFactory.line(made) == 0, "Guardian " + i + " comes out of the foundry");
            }
            helper.assertTrue(SmartFactory.produce(level, 0) == null, "No more than " + SmartFactory.MOST + " at once");
            SmartGuardian other = SmartFactory.produce(level, 1);
            pull(level, player, 0);
            helper.assertTrue(SmartFactory.stopped(level, 0) && SmartFactory.produce(level, 0) == null, "A stopped line makes no more");
            var left = level.getEntitiesOfClass(SmartGuardian.class, SmartMonumentSectorFive.room(0).inflate(20), g -> g.isAlive() && SmartFactory.line(g) == 0);
            helper.assertTrue(left.isEmpty() && other.isAlive(), "Its guardians fall apart, those of the others do not: " + left.size());
            pull(level, player, 1);
            helper.assertTrue(level.getBlockState(SmartMonumentSectorFive.breaker(1)).getValue(SmartBreakerBlock.OPEN), "The second breaker is down");
            pull(level, player, 2);
            helper.assertTrue(!SmartFactory.stopped(level, 2), "The third does not move while it is guarded");
            SmartGuardian heavy = SmartFactory.post(level);
            helper.assertTrue(heavy != null && heavy.heavy() && heavy.getHealth() == 160 && heavy == SmartFactory.post(level), "One armoured guardian at its post");
            helper.assertTrue(heavy.getBbHeight() > 3, "It is a big one: " + heavy.getBbHeight());
            heavy.kill();
            helper.assertTrue(SmartFactory.post(level) == null, "It falls once and for all");
        }).thenExecuteAfter(120, () -> {
            helper.assertTrue(level.getFluidState(metal).isEmpty() && !level.isEmptyBlock(metal), "The metal has set: " + level.getBlockState(metal));
            helper.assertTrue(!level.getBlockState(belt).getValue(SmartConveyorBlock.RUNNING), "The belts have stopped");
            helper.assertTrue(level.getBlockState(vault).is(ModBlocks.SMART_SEALED_BARS.get()), "Two lines do not open the Titan: " + level.getBlockState(vault));
            pull(level, player, 2);
            helper.assertTrue(SmartFactory.CIRCUITS.state(level) == SmartFactory.CIRCUITS.all(), "With it gone the third moves");
        }).thenExecuteAfter(SmartFactory.CIRCUITS.delay + 100, () -> {
            helper.assertTrue(SmartFactory.CIRCUITS.state(level) == (SmartFactory.CIRCUITS.all() | SmartFactory.CIRCUITS.running()), "The three open the Titan");
            helper.assertTrue(level.isEmptyBlock(vault), "Its chest is open: " + level.getBlockState(vault));
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getServer().setDifficulty(before, true);
            level.getDataStorage().set("smartcraft_factory", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_factory_guard", new SmartFactory.Guard());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    /** There is always time to cross: the two halves of the burners never burn at once, and each rests longer than it burns. */
    @GameTest(template = "test/empty", batch = "smart_factory", timeoutTicks = 20)
    public static void burnersTakeTurns(GameTestHelper helper) {
        int on = 0;
        for (long t = 0; t < SmartFactory.TURN; t++) {
            helper.assertTrue(!SmartFactory.burns(t, 0) || !SmartFactory.burns(t, 1), "Both halves burn at " + t);
            if (SmartFactory.burns(t, 0)) { on++; }
        }
        helper.assertTrue(on == SmartFactory.BURN && on * 2 < SmartFactory.TURN, "Burns " + on + " ticks");
        helper.succeed();
    }

    /** A running belt carries what is on it; a stopped one does not. */
    @GameTest(template = "test/empty", batch = "smart_factory_belts", timeoutTicks = 200)
    public static void beltsCarry(GameTestHelper helper) {
        for (int z = 0; z < 5; z++) {
            for (int x : new int[]{0, 2}) { helper.setBlock(new BlockPos(x, 1, z), ModBlocks.SMART_CONVEYOR.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH).setValue(SmartConveyorBlock.RUNNING, x == 0)); }
        }
        ItemEntity moved = helper.spawnItem(Items.IRON_INGOT, 0.5F, 2.1F, 0.5F), still = helper.spawnItem(Items.IRON_INGOT, 2.5F, 2.1F, 0.5F);
        for (ItemEntity item : new ItemEntity[]{moved, still}) { item.setDeltaMovement(Vec3.ZERO); }
        double from = moved.getZ();
        helper.succeedWhen(() -> {
            helper.assertTrue(Math.abs(moved.getZ() - from) > 1.5, "Not carried yet: " + (moved.getZ() - from));
            helper.assertTrue(Math.abs(still.getZ() - from) < 0.3, "A stopped belt moved it: " + (still.getZ() - from));
        });
    }

    /** The armoured guardian's blow hurts who stands next to it, after its warning; size and post are kept when saved. */
    @GameTest(template = "test/empty", batch = "smart_factory_heavy", timeoutTicks = 400)
    public static void armouredGuardianStrikesTheGround(GameTestHelper helper) {
        for (int x = 0; x < 7; x++) { for (int z = 0; z < 7; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); } }
        SmartGuardian heavy = helper.spawn(ModEntities.SMART_GUARDIAN.get(), new BlockPos(2, 2, 2));
        heavy.makeHeavy();
        heavy.restrictTo(heavy.blockPosition(), 9);
        var victim = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(5, 2, 5));
        victim.setNoAi(false);
        CompoundTag tag = new CompoundTag();
        heavy.setHealth(90);
        heavy.addAdditionalSaveData(tag);
        SmartGuardian copy = ModEntities.SMART_GUARDIAN.get().create(helper.getLevel());
        copy.readAdditionalSaveData(tag);
        helper.assertTrue(copy.heavy() && copy.getMaxHealth() == 160 && copy.getHealth() == 90 && copy.hasRestriction(), "It is saved as it was: " + copy.getHealth());
        heavy.setHealth(160);
        heavy.setTarget(victim);
        int[] raised = {0};
        float[] health = {0, 0};
        helper.onEachTick(() -> {
            if (heavy.isAlive()) { heavy.setTarget(victim); }
            if (heavy.raising()) { raised[0]++; health[0] = victim.getHealth(); }
            else if (raised[0] > 0 && health[1] == 0) { health[1] = health[0] - victim.getHealth(); }
        });
        // The arms go up, stay up for as long as its warning lasts, and come down hard.
        helper.succeedWhen(() -> {
            helper.assertTrue(raised[0] > 0 && !heavy.raising(), "Its arms do not come down: up for " + raised[0]);
            helper.assertTrue(raised[0] >= SmartGuardian.WINDUP - 2 && raised[0] <= SmartGuardian.WINDUP + 2, "Up for " + raised[0]);
            helper.assertTrue(health[1] >= 8, "The blow took " + health[1]);
        });
    }

    @GameTest(template = "test/empty", batch = "smart_factory_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesTheFactoryAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(-720, 0, -100));
        var old = LegacySmartMonumentV19.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 19);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 19 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the factory");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

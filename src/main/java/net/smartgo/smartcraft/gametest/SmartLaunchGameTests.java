package net.smartgo.smartcraft.gametest;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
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
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartWireBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartCommand;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartLaunch;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SiegeWalker;
import net.smartgo.smartcraft.entity.SmartMachine;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV23;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentLaunch;
import static net.smartgo.smartcraft.worldgen.SmartMonumentLaunch.*;

/** The mission of the ring's hangar: its controls are within reach and its puzzles have a solution, the walker gets up and can be brought down, and the ship flies out. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartLaunchGameTests {
    private static BlockState planned(BlockPos pos) { return SmartMonument.blueprint(new ChunkPos(pos)).getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    private static boolean at(RingWalk ring, BlockPos pos, int range) { BlockPos p = pos.subtract(SmartMonument.CENTER); return ring.reachedNear(p.getX(), p.getY(), p.getZ(), range); }
    private static List<ChunkPos> chunks(AABB area) {
        ChunkPos low = new ChunkPos(BlockPos.containing(area.minX, 0, area.minZ)), high = new ChunkPos(BlockPos.containing(area.maxX, 0, area.maxZ));
        return ChunkPos.rangeClosed(low, high).toList();
    }

    @GameTest(template = "test/empty", batch = "smart_launch", timeoutTicks = 600)
    public static void controlsAreWithinReachAndTheGateIsShut(GameTestHelper helper) {
        RingWalk ring = new RingWalk(610, 800, 0, 135, -345, 345);
        ring.walkFrom(620, 68, 0);   // on the bridge from the arena
        var problems = new StringBuilder();
        for (int index : new int[]{FUEL, LAUNCH, BACK, FORTH}) {
            if (!planned(SmartMonumentLaunch.terminal(index)).is(ModBlocks.SMART_TERMINAL.get()) || SmartMonumentLaunch.terminalAt(SmartMonumentLaunch.terminal(index)) != index) { problems.append(" no terminal ").append(index); }
            if (!at(ring, SmartMonumentLaunch.terminal(index), 2)) { problems.append(" terminal out of reach: ").append(index); }
        }
        for (int c = 0; c < COLUMNS; c++) { if (!at(ring, wire(c, 0).south(), 1)) { problems.append(" wires out of reach: ").append(c); } }
        BlockPos hoard = hoard().subtract(SmartMonument.CENTER);
        if (ring.reachedNear(785, 62, 0, 4)) { problems.append(" the gate is open from the start"); }
        if (ring.reachedNear(hoard.getX(), hoard.getY(), hoard.getZ(), 1)) { problems.append(" the pit is open from the start"); }
        for (ChunkPos chunk : chunks(hangar().inflate(30))) { for (var cell : circuits(chunk)) { ring.change(cell.pos(), cell.on()); } }
        ring.walkFrom(620, 68, 0);
        if (!ring.reachedNear(785, 62, 0, 4)) { problems.append(" the gate does not open"); }
        if (!ring.reachedNear(hoard.getX(), hoard.getY(), hoard.getZ() + 1, 1)) { problems.append(" the pit does not open"); }
        for (int[] place : new int[][]{{720, 62, -60}, {720, 62, 60}, {740, 62, 58}, {755, 62, 0}}) { if (!ring.reachedNear(place[0], place[1], place[2], 3)) { problems.append(" afterwards one cannot get to ").append(java.util.Arrays.toString(place)); } }
        ring.forget(); ring.walkFrom(745, 60, 0);
        if (!ring.reachedNear(720, 62, 60, 3)) { problems.append(" no way out of the pit"); }
        for (int i = 0; i < 2; i++) { helper.assertTrue(planned(hoard().east(i * 3)).is(Blocks.CHEST) && planned(hoard().east(i * 3).south(5)).is(Blocks.CHEST), "Chests in the pit"); }
        helper.assertTrue(problems.length() == 0, "Hangar:" + problems);
        helper.succeed();
    }

    /** The needle can be stopped, the crane can get there and the wires can be joined, and none of it is done from the start. */
    @GameTest(template = "test/empty", batch = "smart_launch", timeoutTicks = 200)
    public static void itsPuzzlesHaveASolution(GameTestHelper helper) {
        for (int round = 0; round < ROUNDS; round++) {
            int shortest = Integer.MAX_VALUE, run = 0, good = 0;
            for (int t = 0; t < 960; t++) {
                int needle = needle(t, round), next = needle(t + 1, round);
                helper.assertTrue(needle >= 0 && needle < GAUGE && Math.abs(next - needle) <= 1, "The needle runs smoothly");
                if (good(needle)) { good++; run++; if (!good(next)) { shortest = Math.min(shortest, run); run = 0; } }
            }
            helper.assertTrue(shortest >= 6 && good < 960 * 0.3, "Round " + round + ": at least " + shortest + " ticks to react, " + good + " of 960");
        }
        int[] steps = new int[STATIONS];
        java.util.Arrays.fill(steps, -1);
        steps[FIRST] = 0;
        var queue = new ArrayDeque<>(List.of(FIRST));
        while (!queue.isEmpty()) { int here = queue.poll(); for (int next : new int[]{here + FORWARDS, here - BACKWARDS}) { if (next >= 0 && next < STATIONS && steps[next] < 0) { steps[next] = steps[here] + 1; queue.add(next); } } }
        helper.assertTrue(steps[DOCK] > 2, "The crane gets there, but not at once: " + steps[DOCK]);
        int[][] begins = new int[ROWS][COLUMNS], solved = new int[ROWS][COLUMNS];
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLUMNS; c++) {
                begins[r][c] = begins(c, r); solved[r][c] = Math.max(0, solved(c, r));
                BlockState is = planned(wire(c, r));
                helper.assertTrue(is.is(ModBlocks.SMART_WIRE.get()) && is.getValue(SmartWireBlock.CORNER) == corner(c, r) && is.getValue(SmartWireBlock.TURN) == begins(c, r) && planned(wire(c, r).south()).isAir(), "Wire " + c + "," + r + ": " + is);
            }
        }
        helper.assertTrue(!current(begins)[COLUMNS * ROWS] && current(solved)[COLUMNS * ROWS], "The wires can be joined and are not yet");
        for (int i = 0; i < GAUGE; i++) { helper.assertTrue(planned(gauge(i)).is(ModBlocks.SMART_GAUGE.get()) && planned(gauge(i).south()).isAir(), "Mark " + i + " of the gauge"); }
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void click(ServerLevel level, Player player, BlockPos pos) { level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)); }
    private static List<SmartMachine> machines(ServerLevel level, boolean ship) { return level.getEntitiesOfClass(SmartMachine.class, hangar().inflate(200, 100, 60), one -> one.isAlive() && one.ship() == ship); }

    @GameTest(template = "test/empty", batch = "smart_launch_mission", timeoutTicks = 24000)
    public static void fuelShieldCurrentAndTheWalkerLeadToTheLaunch(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_launch", new SmartCircuits.Data());
        SmartLaunch.reset();
        Difficulty before = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        Set<ChunkPos> chunks = new HashSet<>(chunks(hangar()));
        chunks.add(new ChunkPos(SmartMonumentLaunch.terminal(FUEL)));
        for (int i = 0; i < GAUGE; i++) { chunks.add(new ChunkPos(gauge(i))); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        BlockPos fuel = SmartMonumentLaunch.terminal(FUEL), launch = SmartMonumentLaunch.terminal(LAUNCH), pad = BlockPos.containing(walkerHome()).above(7), hull = BlockPos.containing(shipHome()).above(3);
        SiegeWalker[] walker = new SiegeWalker[1];
        int[] pulls = {0}, levers = {FORTH, BACK, BACK, FORTH, BACK, BACK, FORTH};
        SmartMachine[] load = new SmartMachine[1];
        double[] left = new double[1];
        helper.startSequence().thenWaitUntil(() -> {
            for (ChunkPos chunk : chunks) { helper.assertTrue(level.isPositionEntityTicking(chunk.getWorldPosition()) && level.areEntitiesLoaded(chunk.toLong()), "The hangar is not running yet"); }
        }).thenWaitUntil(() -> {
            // Out of the green: steam, and nothing done.
            long time = level.getGameTime();
            helper.assertTrue(!good(needle(time, 0)) && !good(needle(time - 3, 0)), "Waiting for the needle to be off");
            float health = player.getHealth();
            click(level, player, fuel);
            helper.assertTrue(player.getHealth() < health && !SmartLaunch.open(level, FUEL), "A bad stop burns");
        }).thenWaitUntil(() -> {
            if (!SmartLaunch.open(level, FUEL)) { for (int round = 0; round < ROUNDS; round++) { if (good(needle(level.getGameTime(), round)) && SmartLaunch.round() == round) { click(level, player, fuel); break; } } }
            helper.assertTrue(SmartLaunch.open(level, FUEL), "Three good stops fill the tanks");
        }).thenExecute(() -> {
            click(level, player, launch);
            helper.assertTrue(!SmartLaunch.open(level, LAUNCH) && SmartLaunch.wake(level) == null, "Not everything is ready");
            SmartLaunch.hang(level);
            load[0] = SmartLaunch.crane();
            helper.assertTrue(load[0] != null && load[0].position().distanceTo(load(FIRST)) < 0.1, "The crane hangs in its place: " + load[0]);
            click(level, player, SmartMonumentLaunch.terminal(BACK)); click(level, player, SmartMonumentLaunch.terminal(BACK));
            helper.assertTrue(SmartLaunch.station() == FIRST - BACKWARDS, "One pull at a time: " + SmartLaunch.station());
        }).thenExecuteAfter(STATION * BACKWARDS + 4, () -> {
            helper.assertTrue(load[0].position().distanceTo(load(FIRST - BACKWARDS)) < 0.1, "It has moved: " + load[0].position());
            click(level, player, SmartMonumentLaunch.terminal(BACK));
            helper.assertTrue(SmartLaunch.station() == FIRST - BACKWARDS, "It does not leave its rail");
            SmartLaunch.reset(); SmartLaunch.hang(level);
        }).thenWaitUntil(() -> {
            if (!SmartLaunch.open(level, CRANE) && pulls[0] < levers.length) {
                int was = SmartLaunch.station();
                click(level, player, SmartMonumentLaunch.terminal(levers[pulls[0]]));
                if (SmartLaunch.station() != was) { pulls[0]++; }
            }
            helper.assertTrue(SmartLaunch.open(level, CRANE), "Seven pulls take the shield behind the ship: " + pulls[0]);
        }).thenExecuteAfter(2, () -> {
            helper.assertTrue(machines(level, false).isEmpty() && level.getBlockState(BlockPos.containing(load(DOCK)).below(DROP)).is(ModBlocks.SMART_RUINED_METAL.get()), "It is left there, of blocks: " + level.getBlockState(BlockPos.containing(load(DOCK)).below(DROP)));
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLUMNS; c++) {
                    helper.assertTrue(!SmartLaunch.open(level, WIRES) || solved(c, r) < 0 || r > 2, "The wires are not joined yet");
                    for (int i = 0; i < 4 && solved(c, r) >= 0 && !SmartLaunch.open(level, WIRES) && level.getBlockState(wire(c, r)).getValue(SmartWireBlock.TURN) != solved(c, r); i++) { click(level, player, wire(c, r)); }
                }
            }
            helper.assertTrue(SmartLaunch.open(level, WIRES) && level.getBlockState(wire(4, 2)).getValue(SmartWireBlock.LIT), "The current gets through");
            BlockState still = level.getBlockState(wire(0, 0));
            click(level, player, wire(0, 0));
            helper.assertTrue(level.getBlockState(wire(0, 0)) == still, "And nobody can cut it any more");
            helper.assertTrue(!level.isEmptyBlock(pad), "The walker stands on its pad");
            walker[0] = SmartLaunch.wake(level);
            helper.assertTrue(walker[0] != null && walker[0].waking() && SmartPrison.belongs(walker[0]) && level.getEntity(walker[0].getUUID()) == walker[0] && SmartLaunch.wake(level) == walker[0], "It gets up, and only one: " + walker[0]);
            helper.assertTrue(level.isEmptyBlock(pad), "Its blocks are gone: " + level.getBlockState(pad));
            helper.assertTrue(!walker[0].core().hurt(level.damageSources().generic(), 10), "Nothing hurts it while it gets up");
        }).thenExecuteAfter(SiegeWalker.WAKE + 5, () -> {
            helper.assertTrue(!walker[0].waking() && level.getEntityOrPart(walker[0].core().getId()) == walker[0].core(), "It is up, and its parts can be hit");
            click(level, player, launch);
            helper.assertTrue(!SmartLaunch.open(level, LAUNCH), "Not while it stands");
            walker[0].hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
            helper.assertTrue(SmartLaunch.open(level, SIEGE) && SmartLaunch.wake(level) == null, "It falls, and does not come back");
            helper.assertTrue(!level.isEmptyBlock(plate()) && !level.isEmptyBlock(hatch()) && !level.isEmptyBlock(hull), "Gate, pit and ship are as they were");
            click(level, player, launch);
            helper.assertTrue(SmartLaunch.open(level, LAUNCH) && !SmartCommand.done(level, 1), "Now the launch is given");
        }).thenExecuteAfter(100, () -> helper.assertTrue(level.isEmptyBlock(plate()) && !level.isEmptyBlock(hull) && machines(level, true).isEmpty(), "The gate opens first: " + level.getBlockState(plate())))
        .thenWaitUntil(() -> helper.assertTrue(SmartCommand.done(level, 1), "The countdown goes on"))
        .thenExecuteAfter(2, () -> {
            helper.assertTrue(machines(level, true).size() == 1 && level.isEmptyBlock(hull) && level.isEmptyBlock(hatch()), "The ship is leaving, and only once: " + machines(level, true).size() + " " + level.getBlockState(hull));
            helper.assertTrue(level.getBlockState(hoard()).is(Blocks.CHEST), "What it stood on: " + level.getBlockState(hoard()));
            left[0] = machines(level, true).get(0).getX();
        }).thenExecuteAfter(SmartMachine.RISE + 45, () -> {
            helper.assertTrue(machines(level, true).isEmpty() || machines(level, true).get(0).getX() > left[0] + 20, "It flies out");
            machines(level, true).forEach(net.minecraft.world.entity.Entity::discard);
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getServer().setDifficulty(before, true);
            SmartLaunch.reset();
            level.getDataStorage().set("smartcraft_launch", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    /** Nothing of the hangar is in the way of the ship: it goes out by the gate. */
    @GameTest(template = "test/empty", batch = "smart_launch", timeoutTicks = 400)
    public static void theShipFitsThroughTheGate(GameTestHelper helper) {
        Set<BlockPos> solid = new HashSet<>();
        for (ChunkPos chunk : chunks(hangar().inflate(50, 0, 0))) {
            for (var cell : SmartMonument.blueprint(chunk).entrySet()) { if (!cell.getValue().isAir()) { solid.add(cell.getKey()); } }
            for (var cell : circuits(chunk)) { if (cell.on().isAir()) { solid.remove(cell.pos()); } else { solid.add(cell.pos()); } }
        }
        for (int t = 0; t < 140; t++) {
            Vec3 at = shipHome().add(SmartMachine.flight(t));
            for (Piece piece : ship()) {
                if (piece.y() < 2) { continue; }   // its landing gear
                for (double corner : new double[]{0.05, 0.95}) {
                    BlockPos pos = BlockPos.containing(at.x + piece.x(), at.y + piece.y() + corner, at.z + piece.z());
                    if (solid.contains(pos)) { helper.fail("At tick " + t + " it runs into " + pos.subtract(SmartMonument.CENTER) + ": " + planned(pos)); }
                }
            }
        }
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) { for (int z = 0; z < 9; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); for (int y = 2; y < 8; y++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); } } }
    }
    private static IronGolem prey(GameTestHelper helper, BlockPos at) { var prey = helper.spawn(EntityType.IRON_GOLEM, at); prey.setNoAi(true); prey.setPersistenceRequired(); return prey; }

    @GameTest(template = "test/empty", batch = "smart_launch_walker", timeoutTicks = 400)
    public static void itsLegsBringItToItsKnees(GameTestHelper helper) {
        floor(helper);
        SiegeWalker walker = helper.spawn(ModEntities.SIEGE_WALKER.get(), new BlockPos(4, 2, 4));
        walker.setNoAi(true);
        var source = helper.getLevel().damageSources().magic();
        float[] lost = new float[4];
        java.util.function.ToDoubleFunction<Runnable> loses = blow -> { float was = walker.getHealth(); walker.invulnerableTime = 0; blow.run(); return was - walker.getHealth(); };
        helper.runAfterDelay(3, () -> {
            for (var part : walker.getParts()) { helper.assertTrue(part.distanceTo(walker) < 14 && helper.getLevel().getEntityOrPart(part.getId()) == part, "Its parts are about it, and can be found: " + part.position()); }
            lost[0] = (float) loses.applyAsDouble(() -> walker.body().hurt(source, 20));
            lost[1] = (float) loses.applyAsDouble(() -> walker.core().hurt(source, 20));
            lost[2] = (float) loses.applyAsDouble(() -> walker.leg(0).hurt(source, 20));
            helper.assertTrue(lost[0] > 0 && lost[0] < lost[2] && lost[2] < lost[1], "Armour, legs and resonator: " + java.util.Arrays.toString(lost));
            helper.assertTrue(!walker.kneeling(), "One blow is not enough");
            for (int i = 1; i < 4 && !walker.kneeling(); i++) { int leg = i; loses.applyAsDouble(() -> walker.leg(leg).hurt(source, 20)); }
            helper.assertTrue(walker.kneeling(), "Its legs give way");
            lost[3] = (float) loses.applyAsDouble(() -> walker.core().hurt(source, 20));
            helper.assertTrue(lost[3] > lost[1], "And then the resonator suffers more: " + java.util.Arrays.toString(lost));
        });
        helper.runAfterDelay(25, () -> { helper.assertTrue(walker.core().getY() - walker.getY() < 1.2, "Its resonator is at hand: " + (walker.core().getY() - walker.getY())); walker.discard(); helper.succeed(); });
    }

    @GameTest(template = "test/empty", batch = "smart_launch_attacks", timeoutTicks = 600)
    public static void itsBlowsHurtAndTheWaveCanBeJumped(GameTestHelper helper) {
        floor(helper);
        SiegeWalker walker = helper.spawn(ModEntities.SIEGE_WALKER.get(), new BlockPos(1, 2, 4));
        walker.setNoAi(true);
        helper.setBlock(new BlockPos(6, 2, 7), Blocks.STONE);
        IronGolem prey = prey(helper, new BlockPos(7, 2, 4)), above = prey(helper, new BlockPos(6, 3, 7));
        Runnable heal = () -> { for (IronGolem one : new IronGolem[]{prey, above}) { one.setHealth(one.getMaxHealth()); one.invulnerableTime = 0; one.setDeltaMovement(Vec3.ZERO); } prey.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 4)))); above.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(6, 3, 7)))); };
        helper.startSequence().thenExecuteAfter(3, () -> { heal.run(); walker.begin(SiegeWalker.STAMP, prey); })
                .thenExecuteAfter(SiegeWalker.LIFT - 3, () -> helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "It warns first"))
                .thenWaitUntil(() -> helper.assertTrue(walker.order() == SiegeWalker.NONE, "The wave runs its way"))
                .thenExecute(() -> { helper.assertTrue(prey.getHealth() < prey.getMaxHealth() && above.getHealth() == above.getMaxHealth(), "The wave hurts who is on the floor and not who is over it: " + prey.getHealth() + ", " + above.getHealth()); heal.run(); walker.begin(SiegeWalker.ROW, prey); })
                .thenExecuteAfter(SiegeWalker.ROW_WAIT - 3, () -> helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "The row warns first"))
                .thenWaitUntil(() -> helper.assertTrue(walker.order() == SiegeWalker.NONE, "The row runs its way"))
                .thenExecute(() -> { helper.assertTrue(prey.getHealth() < prey.getMaxHealth(), "The row hurts"); heal.run(); walker.begin(SiegeWalker.CANNON, prey); })
                .thenExecuteAfter(SiegeWalker.AIM - 3, () -> helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "The cannon aims first"))
                .thenWaitUntil(() -> helper.assertTrue(walker.order() == SiegeWalker.NONE, "The cannon fires"))
                .thenExecute(() -> {
                    helper.assertTrue(prey.getHealth() < prey.getMaxHealth() && walker.getHealth() == walker.getMaxHealth(), "The cannon hurts its prey and not itself");
                    prey.discard(); above.discard(); walker.discard();
                }).thenSucceed();
    }

    /** Left to itself it uses its three blows, gets up again after kneeling and stays on its pad. */
    @GameTest(template = "test/empty", batch = "smart_launch_fight", timeoutTicks = 1200)
    public static void walkerFightsByItself(GameTestHelper helper) {
        floor(helper);
        SiegeWalker walker = helper.spawn(ModEntities.SIEGE_WALKER.get(), new BlockPos(1, 2, 1));
        IronGolem prey = prey(helper, new BlockPos(7, 2, 7));
        Set<Integer> orders = new HashSet<>();
        int[] falls = new int[1];
        walker.awaken();
        Vec3 home = walker.position();
        helper.onEachTick(() -> {
            if (!walker.isAlive()) { return; }
            prey.setHealth(prey.getMaxHealth());
            if (walker.getTarget() == null) { walker.setTarget(prey); }
            if (walker.order() != SiegeWalker.NONE) { orders.add(walker.order()); }
            if (orders.size() == 3 && falls[0] == 0) { falls[0] = 1; orders.clear(); walker.fall(); }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(falls[0] == 1 && !walker.kneeling() && !orders.isEmpty(), "So far " + orders + ", falls " + falls[0]);
            helper.assertTrue(walker.position().distanceTo(home) < 27, "It stays about its pad");
            walker.discard(); prey.discard();
        });
    }

    @GameTest(template = "test/empty", batch = "smart_launch_upgrade", timeoutTicks = 400)
    public static void oldHangarGetsItsMissionAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(746, 0, -2));
        var old = LegacySmartMonumentV23.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos theirs = plan.keySet().stream().filter(pos -> !old.containsKey(pos)).findFirst().orElseThrow();
        level.setBlock(theirs, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16);
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 23);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(SmartMonumentGeneration.Data.load(tag).save(new CompoundTag())));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 23 chunk must be upgraded");
        int wrong = 0, fresh = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(theirs)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's block stays where it was"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
            if (!old.containsKey(pos)) { fresh++; }
        }
        helper.assertTrue(wrong == 0 && fresh > 100, wrong + " blocks differ from the new hangar; new ones: " + fresh);
        level.setBlock(theirs, plan.get(theirs), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

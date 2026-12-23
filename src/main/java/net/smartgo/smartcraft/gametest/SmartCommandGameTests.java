package net.smartgo.smartcraft.gametest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartDialBlock;
import net.smartgo.smartcraft.block.custom.SmartRelayBlock;
import net.smartgo.smartcraft.block.custom.SmartSocketBlock;
import net.smartgo.smartcraft.block.custom.SmartTerminalBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartCommand;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SentinelDrone;
import net.smartgo.smartcraft.entity.SmartCommander;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV22;
import net.smartgo.smartcraft.worldgen.SmartLaserFences;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorEight;

/** Sector VIII of the ring, the Command Centre: every floor and terminal is within reach, three barriers shut the bridge, its lasers can be passed and its commander opens the great window. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartCommandGameTests {
    /** {half, u0, u1, v0, v1, first free layer...}; in half 0 x = u and z = -1 - v, in half 1 x = v and z = -1 - u. */
    static final int[][] ROOMS = {{0, 312, 359, 604, 691, 23, 1, -22, -45}, {0, 362, 407, 556, 643, 27, 5, -17, -41}, {0, 410, 455, 532, 619, 36, 12, -13, -36},
            {1, 312, 359, 604, 691, 62, 39, 16, -5}, {1, 362, 407, 556, 643, 54, 31, 8, -14}, {1, 410, 455, 532, 619, 58, 36, 13, -12}};
    private static final int TERMINALS = SmartMonumentSectorEight.TERMINALS, CODE = SmartMonumentSectorEight.CODE, RELAYS = SmartMonumentSectorEight.RELAYS, LASERS = SmartMonumentSectorEight.LASERS, COMMANDER = SmartMonumentSectorEight.COMMANDER;

    private static RingWalk centre() { return new RingWalk(290, 700, -60, 95, -700, -290); }
    private static boolean at(RingWalk ring, BlockPos pos, int range) { BlockPos p = pos.subtract(SmartMonument.CENTER); return ring.reachedNear(p.getX(), p.getY(), p.getZ(), range); }
    private static void near(RingWalk ring, StringBuilder problems, BlockPos pos, String what) { if (!at(ring, pos, 2)) { problems.append(" out of reach: ").append(what); } }

    @GameTest(template = "test/empty", batch = "smart_command", timeoutTicks = 1200)
    public static void everyFloorIsWithinReachAndOnlyTheBridgeIsShut(GameTestHelper helper) {
        RingWalk ring = centre();
        ring.walkFrom(314, 1, -661);   // the gate of the seventh tower
        var problems = new StringBuilder();
        for (int[] gate : new int[][]{{314, 1, -661}, {314, -45, -661}, {660, 62, -315}, {660, 16, -315}}) { if (!ring.reachedNear(gate[0], gate[1], gate[2], 3)) { problems.append(" no way to the tower at ").append(java.util.Arrays.toString(gate)); } }
        for (int[] r : ROOMS) {
            for (int f = 5; f < r.length; f++) {
                int stand = 0, reached = 0;
                for (int u = r[1]; u <= r[2]; u++) { for (int v = r[3]; v <= r[4]; v++) { int x = r[0] == 0 ? u : v, z = -1 - (r[0] == 0 ? v : u); if (ring.stand(x, r[f], z)) { stand++; if (ring.reached(x, r[f], z)) { reached++; } } } }
                if (stand < 700 || reached < stand * 0.7) { problems.append(" half ").append(r[0]).append(" u ").append(r[1]).append(" y ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
        for (int i = 0; i < SmartMonumentSectorEight.DIALS; i++) { near(ring, problems, SmartMonumentSectorEight.dial(i), "dial " + i); near(ring, problems, SmartMonumentSectorEight.clue(i, 5, -1, 3), "clue " + i); }
        for (int i = 0; i < 3; i++) { near(ring, problems, SmartMonumentSectorEight.relay(i), "relay " + i); }
        for (int i = 0; i < 3; i++) { near(ring, problems, SmartMonumentSectorEight.terminal(i), "terminal " + i); }
        near(ring, problems, BlockPos.containing(SmartMonumentSectorEight.start()), "the lasers' way in");
        // The bridge, not yet; and each circuit takes one barrier away.
        for (int open = 0; open <= 3; open++) {
            boolean there = ring.reachedNear(536, 36, -537, 3);
            if (there != (open == 3)) { problems.append(" with ").append(open).append(" barriers down, on the bridge: ").append(there); }
            if (open == 3) { break; }
            switchOn(ring, open);
            ring.walkFrom(314, 1, -661);
        }
        near(ring, problems, SmartMonumentSectorEight.terminal(COMMANDER), "the console");
        for (int sector = 1; sector <= SmartMonumentSectorEight.SOCKETS; sector++) { near(ring, problems, SmartMonumentSectorEight.socket(sector), "socket " + sector); }
        if (!ring.reachedNear(536 + 28, 49, -537 - 10, 4)) { problems.append(" no way up to the balcony"); }
        if (!ring.reachedNear(536 + 10, 20, -537, 4)) { problems.append(" no way down to the engines"); }
        BlockPos hoard = SmartMonumentSectorEight.hoard().subtract(SmartMonument.CENTER);
        if (ring.reached(hoard.getX(), hoard.getY(), hoard.getZ())) { problems.append(" the cage is open from the start"); }
        switchOn(ring, COMMANDER); switchOn(ring, TERMINALS);
        ring.walkFrom(314, 1, -661);
        if (!ring.reached(hoard.getX(), hoard.getY(), hoard.getZ())) { problems.append(" the cage does not open"); }
        // And back up from the engines.
        ring.forget(); ring.walkFrom(536 + 10, 20, -537);
        if (!ring.reachedNear(536, 36, -537, 3)) { problems.append(" no way up from the engines"); }
        helper.assertTrue(problems.length() == 0, "Command centre:" + problems);
        helper.succeed();
    }
    private static void switchOn(RingWalk ring, int circuit) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(460, 0, -600)), high = new ChunkPos(SmartMonument.CENTER.offset(600, 0, -460));
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { for (var cell : SmartMonumentSectorEight.circuits(new ChunkPos(x, z))) { if (cell.circuit() == circuit) { ring.change(cell.pos(), cell.on()); } } } }
    }

    private static BlockState planned(BlockPos pos) { return SmartMonument.blueprint(new ChunkPos(pos)).getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    /** Each panel shows its dial's figure in its dial's colour, with nothing in front; the dials do not start solved, and the board can be. */
    @GameTest(template = "test/empty", batch = "smart_command", timeoutTicks = 400)
    public static void codeIsWrittenOnTheWallsAndTheBoardHasASolution(GameTestHelper helper) {
        boolean solved = true;
        for (int i = 0; i < SmartMonumentSectorEight.DIALS; i++) {
            int rim = 0, pips = 0, hidden = 0;
            for (int n = 0; n < 11; n++) {
                for (int k = 0; k < 11; k++) {
                    BlockState is = planned(SmartMonumentSectorEight.clue(i, n, k, 0));
                    if (is.is(SmartMonumentSectorEight.tint(i))) { rim++; }
                    if (is.is(SectorColour.SCARLET.light())) { pips++; }
                    for (int front = 1; front < 5; front++) { if (planned(SmartMonumentSectorEight.clue(i, n, k, front)).canOcclude()) { hidden++; } }
                }
            }
            helper.assertTrue(rim == 40 && pips == SmartMonumentSectorEight.figure(i) && hidden == 0, "Panel " + i + ": rim " + rim + ", pips " + pips + ", hidden " + hidden);
            BlockState dial = planned(SmartMonumentSectorEight.dial(i));
            helper.assertTrue(dial.is(ModBlocks.SMART_DIAL.get()) && planned(SmartMonumentSectorEight.dial(i).below()).is(SmartMonumentSectorEight.tint(i)), "Dial " + i + " stands on its colour: " + dial);
            solved &= dial.getValue(SmartDialBlock.PIPS) == SmartMonumentSectorEight.figure(i);
        }
        helper.assertTrue(!solved, "The code is not set from the start");
        boolean[] board = new boolean[9];
        for (int i = 0; i < 9; i++) { board[i] = SmartMonumentSectorEight.begins(i); BlockState is = planned(SmartMonumentSectorEight.relay(i)); helper.assertTrue(is.is(ModBlocks.SMART_RELAY.get()) && is.getValue(SmartRelayBlock.LIT) == board[i], "Relay " + i + ": " + is); }
        helper.assertTrue(java.util.stream.IntStream.range(0, 9).anyMatch(i -> !board[i]), "The board is not solved from the start");
        for (int press : SmartMonumentSectorEight.solution()) { for (int i = 0; i < 9; i++) { board[i] ^= SmartMonumentSectorEight.beside(press, i); } }
        for (boolean on : board) { helper.assertTrue(on, "The solution lights them all"); }
        for (int i = 0; i < TERMINALS; i++) { helper.assertTrue(planned(SmartMonumentSectorEight.terminal(i)).is(ModBlocks.SMART_TERMINAL.get()), "Terminal " + i); }
        for (int i = 1; i <= SmartMonumentSectorEight.SOCKETS; i++) { BlockState is = planned(SmartMonumentSectorEight.socket(i)); helper.assertTrue(is.is(ModBlocks.SMART_SOCKET.get()) && is.getValue(SmartSocketBlock.SECTOR) == i, "Socket " + i + ": " + is); }
        helper.succeed();
    }

    private static final double[] JUMP = {0, 0.42, 0.75, 1.0, 1.17, 1.25, 1.25, 1.18, 1.02, 0.79, 0.48, 0.1};
    private static AABB body(double u, double y, double v, double high) { Vec3 at = SmartMonumentSectorEight.inLane(u, y, v); return new AABB(at.x - 0.3, at.y, at.z - 0.3, at.x + 0.3, at.y + high, at.z + 0.3); }
    /** Whether somebody who sets off at this moment gets from one side of a fence to the other: walking, crouching, or with a jump after a few ticks. */
    private static boolean crosses(double u, double v0, double v1, int start, int mode) {
        double v = v0, step = mode == -2 ? 0.065 : 0.21, high = mode == -2 ? 1.5 : 1.8;
        for (int t = 0; v < v1; t++, v += step) {
            int jump = mode < 0 ? -1 : t - mode;
            if (SmartLaserFences.touches(body(u, jump >= 0 && jump < JUMP.length ? JUMP[jump] : 0, v, high), start + t)) { return false; }
        }
        return true;
    }
    /** Between fences there is always a safe place to wait, and each of them can be passed often enough by someone who watches it. */
    @GameTest(template = "test/empty", batch = "smart_command", timeoutTicks = 400)
    public static void theLasersCanBePassedWithCare(GameTestHelper helper) {
        var problems = new StringBuilder();
        double[] fences = {637.5, 642.5, 647.5, 652.5, 657.5, 662.5, 667.5, 672.5, 676.5};
        for (int i = 0; i <= fences.length; i++) {
            double rest = i == 0 ? 635 : i == fences.length ? 678.5 : (fences[i - 1] + fences[i]) / 2;
            for (int t = 0; t < 3600; t += 3) { if (SmartLaserFences.touches(body(344, 0, rest, 1.8), t)) { problems.append(" nowhere to wait at ").append(rest); break; } }
        }
        for (double fence : fences) {
            int good = 0, still = 0, all = 0;
            for (int start = 0; start < 1200; start += 7) {
                all++;
                boolean any = false;
                for (int mode = -2; mode <= 8 && !any; mode++) { for (double u : new double[]{341, 342.5, 344, 345.5, 347}) { if (crosses(u, fence - 1.6, fence + 1.6, start, mode)) { any = true; break; } } }
                if (any) { good++; }
                if (crosses(344, fence - 1.6, fence + 1.6, start, -1)) { still++; }
            }
            if (good < all * 0.2) { problems.append(" fence ").append(fence).append(" lets one by only ").append(good).append('/').append(all); }
            if (still > all * 0.8) { problems.append(" fence ").append(fence).append(" stops nobody"); }
        }
        helper.assertTrue(problems.length() == 0, "Lasers:" + problems);
        helper.succeed();
    }

    /** The red stays inside, nothing leaks, and the bridge keeps its own clear glass. */
    @GameTest(template = "test/empty", batch = "smart_command", timeoutTicks = 800)
    public static void nothingLeaksAndTheOutsideIsTheSame(GameTestHelper helper) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(288, 0, -704)), high = new ChunkPos(SmartMonument.CENTER.offset(704, 0, -288));
        Map<BlockPos, BlockState> plan = new HashMap<>();
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { ChunkPos chunk = new ChunkPos(x, z); if (SmartMonumentSectorEight.near(chunk)) { plan.putAll(SmartMonument.blueprint(chunk)); } } }
        int leaks = 0, outside = 0, scarlet = 0, clear = 0;
        var problems = new StringBuilder();
        for (var cell : plan.entrySet()) {
            BlockPos pos = cell.getKey(), at = pos.subtract(SmartMonument.CENTER);
            BlockState state = cell.getValue();
            boolean fluid = !state.getFluidState().isEmpty(), wall = state.is(SectorColour.SCARLET.stone()) || state.is(SectorColour.SCARLET.bricks()) || state.is(SectorColour.SCARLET.pavement());
            if (state.is(SectorColour.SCARLET.light())) { scarlet++; }
            if (state.is(ModBlocks.SMART_CLEAR_GLASS.get())) { clear++; }
            if (!fluid && !wall) { continue; }
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                if (side != Direction.UP && fluid && !plan.containsKey(beside) && leaks++ < 4) { problems.append(" leaks at ").append(at); }
                if (side.getAxis().isHorizontal() && wall && !plan.containsKey(beside) && Math.min(at.getX(), -1 - at.getZ()) > 312 && SmartMonumentSectorEight.near(new ChunkPos(beside)) && SmartMonumentPalette.sectorAt(beside.getX(), beside.getY(), beside.getZ()) != 8 && outside++ < 4) { problems.append(" red outside at ").append(at); }
            }
        }
        helper.assertTrue(problems.length() == 0, "Command centre: " + leaks + " leaks, " + outside + " outside:" + problems);
        helper.assertTrue(scarlet > 4000 && clear > 500, "Its lights are scarlet: " + scarlet + "; the great window is clear: " + clear);
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void click(ServerLevel level, Player player, BlockPos pos) { level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)); }
    private static List<SentinelDrone> drones(ServerLevel level, BlockPos near) { return level.getEntitiesOfClass(SentinelDrone.class, new AABB(near).inflate(40)); }

    @GameTest(template = "test/empty", batch = "smart_command_mission", timeoutTicks = 24000)
    public static void threeTerminalsAndTheCommanderOpenTheGreatWindow(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_command", new SmartCircuits.Data());
        Difficulty before = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        Set<BlockPos> places = new HashSet<>();
        for (int i = 0; i < TERMINALS; i++) { places.add(SmartMonumentSectorEight.terminal(i)); }
        for (int i = 0; i < 2; i++) { places.add(SmartMonumentSectorEight.alarm(CODE, i)); places.add(SmartMonumentSectorEight.alarm(LASERS, i)); }
        for (int i = 0; i < SmartMonumentSectorEight.DIALS; i++) { places.add(SmartMonumentSectorEight.dial(i)); }
        places.add(BlockPos.containing(SmartMonumentSectorEight.inLane(344, 0, 637.5)));
        places.add(BlockPos.containing(SmartMonumentSectorEight.start()));
        AABB hall = SmartMonumentSectorEight.hall();
        for (double x = hall.minX; x < hall.maxX + 16; x += 16) { for (double z = hall.minZ; z < hall.maxZ + 16; z += 16) { places.add(BlockPos.containing(Math.min(x, hall.maxX), hall.minY, Math.min(z, hall.maxZ))); } }
        Set<ChunkPos> chunks = new HashSet<>();
        for (BlockPos at : places) { chunks.add(new ChunkPos(at)); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        SmartCommander[] boss = new SmartCommander[1];
        BlockPos cage = SmartMonumentSectorEight.cage(), plate = SmartMonumentSectorEight.plate();
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos at : places) { helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)), "The centre is not running yet"); }
        }).thenExecute(() -> {
            // The code: a wrong one calls the drones.
            BlockPos code = SmartMonumentSectorEight.terminal(CODE);
            click(level, player, code);
            helper.assertTrue(!SmartCommand.open(level, CODE) && drones(level, code).size() == 2, "A wrong code calls two drones: " + drones(level, code).size());
            click(level, player, code);
            helper.assertTrue(drones(level, code).size() == 2, "And no more while they are about");
            drones(level, code).forEach(net.minecraft.world.entity.Entity::discard);
            for (int i = 0; i < SmartMonumentSectorEight.DIALS; i++) {
                BlockPos dial = SmartMonumentSectorEight.dial(i);
                for (int turns = 0; turns < 6 && level.getBlockState(dial).getValue(SmartDialBlock.PIPS) != SmartMonumentSectorEight.figure(i); turns++) { click(level, player, dial); }
            }
            click(level, player, code);
            helper.assertTrue(SmartCommand.open(level, CODE) && level.getBlockState(code).getValue(SmartTerminalBlock.LIT), "The right code opens it");
            // The board.
            click(level, player, SmartMonumentSectorEight.terminal(RELAYS));
            helper.assertTrue(!SmartCommand.open(level, RELAYS), "The board has to be lit first");
            for (int press : SmartMonumentSectorEight.solution()) { helper.assertTrue(!SmartCommand.open(level, RELAYS), "Not yet"); click(level, player, SmartMonumentSectorEight.relay(press)); }
            helper.assertTrue(SmartCommand.open(level, RELAYS), "The nine relays bring the power back");
            helper.assertTrue(SmartCommand.post(level) == null, "The commander waits for the third barrier");
            click(level, player, SmartMonumentSectorEight.terminal(COMMANDER));
            helper.assertTrue(!SmartCommand.open(level, COMMANDER), "The console does not answer yet");
            // The lasers: whoever touches one goes back.
            Vec3 on = SmartMonumentSectorEight.inLane(344, 0, 637.5), start = SmartMonumentSectorEight.start();
            float health = player.getHealth();
            player.setPos(SmartMonumentSectorEight.inLane(344, 0, 635));
            helper.assertTrue(!SmartCommand.burn(level, player, 0), "Before the first beam nothing happens");
            player.setPos(on);
            helper.assertTrue(SmartCommand.burn(level, player, 0) && player.position().distanceTo(start) < 0.1 && player.getHealth() < health, "A beam burns and sends back: " + player.position() + " " + player.getHealth());
            click(level, player, SmartMonumentSectorEight.terminal(LASERS));
            helper.assertTrue(SmartCommand.open(level, LASERS), "The third terminal");
            // The commander.
            boss[0] = SmartCommand.post(level);
            helper.assertTrue(boss[0] != null && SmartPrison.belongs(boss[0]) && SmartCommand.post(level) == boss[0], "The commander comes to its post, and only one: " + boss[0]);
            click(level, player, SmartMonumentSectorEight.terminal(COMMANDER));
            helper.assertTrue(!SmartCommand.open(level, COMMANDER), "It defends the console");
            helper.assertTrue(level.getBlockState(cage).is(ModBlocks.SMART_SEALED_BARS.get()) && !level.isEmptyBlock(plate), "Cage and window are shut: " + level.getBlockState(cage) + ", " + level.getBlockState(plate));
            // Its drones may come in too: the ring lets nobody else appear.
            boss[0].begin(SmartCommander.SHIELD, null);
            List<SentinelDrone> guard = boss[0].drones();
            helper.assertTrue(guard.size() == 4 && guard.stream().allMatch(drone -> level.getEntity(drone.getUUID()) == drone), "Its four drones come to the bridge: " + guard.size());
            helper.assertTrue(!boss[0].hurt(level.damageSources().magic(), 50), "And its shield holds while they fly");
            boss[0].hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
            helper.assertTrue(guard.stream().noneMatch(net.minecraft.world.entity.Entity::isAlive), "They fall with it");
            helper.assertTrue(SmartCommand.open(level, COMMANDER) && SmartCommand.post(level) == null, "When it falls the console is free, and it does not come back");
            // The sockets tell which sectors are done.
            CompoundTag done = new CompoundTag();
            done.putInt("Open", net.smartgo.smartcraft.dimension.SmartArchive.CIRCUITS.all() | net.smartgo.smartcraft.dimension.SmartArchive.CIRCUITS.running());
            level.getDataStorage().set("smartcraft_archive", SmartCircuits.Data.load(done));
            SmartCommand.sockets(level);
            for (int sector = 1; sector <= SmartMonumentSectorEight.SOCKETS; sector++) { helper.assertTrue(level.getBlockState(SmartMonumentSectorEight.socket(sector)).getValue(SmartSocketBlock.LIT) == SmartCommand.done(level, sector) && (sector < 7 || SmartCommand.done(level, 7)), "Socket " + sector); }
        }).thenExecuteAfter(SmartCommand.CIRCUITS.delay + 200, () -> {
            helper.assertTrue(level.isEmptyBlock(cage) && level.isEmptyBlock(plate), "The cage and the armour open: " + level.getBlockState(cage) + ", " + level.getBlockState(plate));
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            for (SentinelDrone drone : level.getEntitiesOfClass(SentinelDrone.class, hall.inflate(300))) { drone.discard(); }
            level.getServer().setDifficulty(before, true);
            for (String data : new String[]{"smartcraft_command", "smartcraft_archive"}) { level.getDataStorage().set(data, new SmartCircuits.Data()); }
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) { for (int z = 0; z < 9; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); for (int y = 2; y < 8; y++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); } } }
    }
    private static IronGolem prey(GameTestHelper helper, BlockPos at) { var prey = helper.spawn(EntityType.IRON_GOLEM, at); prey.setNoAi(true); prey.setPersistenceRequired(); return prey; }

    @GameTest(template = "test/empty", batch = "smart_command_drone", timeoutTicks = 300)
    public static void droneAimsBeforeItFires(GameTestHelper helper) {
        floor(helper);
        SentinelDrone drone = helper.spawn(ModEntities.SENTINEL_DRONE.get(), new BlockPos(1, 4, 1));
        drone.setPersistenceRequired();
        IronGolem prey = prey(helper, new BlockPos(7, 2, 7));
        boolean[] aimed = new boolean[1];
        helper.onEachTick(() -> {
            if (!drone.isAlive()) { return; }
            if (drone.getTarget() == null) { drone.setTarget(prey); }
            if (prey.getHealth() == prey.getMaxHealth()) { aimed[0] |= drone.aiming(); }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(prey.getHealth() < prey.getMaxHealth(), "Not fired yet");
            helper.assertTrue(aimed[0], "It fired without a warning");
            helper.assertTrue(drone.isNoGravity(), "It flies");
        });
    }

    /** The beam and the bombs strike only after their warning; behind the shield nothing hurts it until its drones have fallen. */
    @GameTest(template = "test/empty", batch = "smart_command_boss", timeoutTicks = 600)
    public static void commanderWarnsStrikesAndShutsItselfInUntilItsDronesFall(GameTestHelper helper) {
        floor(helper);
        SmartCommander boss = helper.spawn(ModEntities.SMART_COMMANDER.get(), new BlockPos(1, 2, 1));
        IronGolem prey = prey(helper, new BlockPos(7, 2, 7));
        var source = helper.getLevel().damageSources().magic();
        float[] health = new float[1];
        boss.begin(SmartCommander.BEAM, prey);
        helper.startSequence().thenExecuteAfter(SmartCommander.BEAM_AIM - 6, () -> helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "While it aims nothing happens yet"))
                .thenExecuteAfter(12, () -> helper.assertTrue(prey.getHealth() < prey.getMaxHealth(), "The beam strikes whoever stays in its line"))
                .thenWaitUntil(() -> helper.assertTrue(boss.order() == SmartCommander.NONE, "The beam goes on"))
                .thenExecute(() -> { prey.clearFire(); prey.setHealth(prey.getMaxHealth()); boss.begin(SmartCommander.BOMBARD, prey); helper.assertTrue(boss.marks().size() == 7, "It marks seven places"); })
                .thenExecuteAfter(SmartCommander.FALL - 6, () -> helper.assertTrue(prey.getHealth() == prey.getMaxHealth(), "The bombs take their time"))
                .thenExecuteAfter(12, () -> { helper.assertTrue(prey.getHealth() < prey.getMaxHealth() && boss.getHealth() == boss.getMaxHealth(), "They hurt its prey and not itself"); prey.discard(); boss.begin(SmartCommander.SHIELD, null); health[0] = boss.getHealth(); })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(boss.drones().size() == 4, "Four drones guard it: " + boss.drones().size());
                    helper.assertTrue(!boss.hurt(source, 50) && boss.getHealth() == health[0], "The shield stops everything");
                    boss.drones().forEach(drone -> drone.hurt(helper.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
                }).thenExecuteAfter(5, () -> {
                    helper.assertTrue(boss.order() == SmartCommander.NONE && boss.hurt(source, 50) && boss.getHealth() < health[0], "Without them the shield falls");
                    boss.discard();
                }).thenSucceed();
    }

    /** Left to itself it gives its orders one after another, and at half its health it shuts itself in, once. */
    @GameTest(template = "test/empty", batch = "smart_command_fight", timeoutTicks = 900)
    public static void commanderFightsByItself(GameTestHelper helper) {
        floor(helper);
        SmartCommander boss = helper.spawn(ModEntities.SMART_COMMANDER.get(), new BlockPos(1, 2, 1));
        IronGolem prey = prey(helper, new BlockPos(7, 2, 7));
        Set<Integer> orders = new HashSet<>();
        int[] shields = new int[1], last = new int[1];
        helper.onEachTick(() -> {
            if (!boss.isAlive()) { return; }
            prey.setHealth(prey.getMaxHealth());
            if (boss.getTarget() == null) { boss.setTarget(prey); }
            if (boss.order() == SmartCommander.SHIELD) { if (last[0] != SmartCommander.SHIELD) { shields[0]++; } boss.drones().forEach(net.minecraft.world.entity.Entity::discard); }
            last[0] = boss.order();
            if (last[0] != SmartCommander.NONE) { orders.add(last[0]); }
            if (orders.size() == 3 && shields[0] == 0) { boss.setHealth(boss.getMaxHealth() * 0.45F); }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(orders.containsAll(Set.of(SmartCommander.BEAM, SmartCommander.BOMBARD, SmartCommander.CALL, SmartCommander.SHIELD)), "So far only " + orders);
            helper.assertTrue(boss.order() == SmartCommander.BEAM || boss.order() == SmartCommander.BOMBARD || boss.order() == SmartCommander.CALL, "After the shield it goes on fighting");
            helper.assertTrue(shields[0] == 1, "One shield: " + shields[0]);
            boss.drones().forEach(net.minecraft.world.entity.Entity::discard);
            boss.discard(); prey.discard();
        });
    }

    @GameTest(template = "test/empty", batch = "smart_command_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesTheCommandCentreAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(384, 0, -600));
        var old = LegacySmartMonumentV22.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).canOcclude()).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 22);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 22 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the command centre");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

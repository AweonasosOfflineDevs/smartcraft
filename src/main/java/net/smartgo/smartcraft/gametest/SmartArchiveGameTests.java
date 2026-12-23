package net.smartgo.smartcraft.gametest;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartSecretShelfBlock;
import net.smartgo.smartcraft.block.custom.SmartStarBlock;
import net.smartgo.smartcraft.block.custom.SmartTomeBlock;
import net.smartgo.smartcraft.dimension.SmartArchive;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SilentKeeper;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV21;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorSeven;

/** Sector VII of the ring, the Archive of the Offline: every floor and tome is within reach, its maze needs its secret shelves, its keepers hunt by ear and four tomes wake the Great Book. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartArchiveGameTests {
    /** {u0, u1, v0, v1, first free layer...}; x = -1 - u, z = -1 - v. */
    private static final int[][] ROOMS = {{-240, -195, 652, 739, 1, -22, -45, -67}, {-192, -145, 652, 739, -3, -21, -39, -60}, {-142, -63, 676, 763, -20, -38, -56, -76}, {-60, 59, 676, 763, -36, -54, -72, -90, -110},
            {62, 141, 676, 763, -52, -70, -90, -110}, {144, 191, 652, 739, -60, -80, -98, -118, -134}, {194, 239, 652, 739, -63, -88, -112, -134}};

    private static RingWalk archive() { return new RingWalk(-262, 262, -140, 40, -768, -612); }
    private static void near(RingWalk ring, StringBuilder problems, BlockPos pos, String what) {
        BlockPos at = pos.subtract(SmartMonument.CENTER);
        if (!ring.reachedNear(at.getX(), at.getY(), at.getZ(), 2)) { problems.append(" out of reach: ").append(what); }
    }
    private static boolean at(RingWalk ring, BlockPos pos) { BlockPos p = pos.subtract(SmartMonument.CENTER); return ring.reachedNear(p.getX(), p.getY(), p.getZ(), 2); }

    @GameTest(template = "test/empty", batch = "smart_archive", timeoutTicks = 800)
    public static void everyFloorAndTomeIsWithinReachFromTheRamp(GameTestHelper helper) {
        RingWalk ring = archive();
        ring.walkFrom(0, 6, -660);
        var problems = new StringBuilder();
        int floors = 0;
        for (int[] r : ROOMS) {
            for (int f = 4; f < r.length; f++) {
                boolean maze = r[f] == -52;
                int stand = 0, reached = 0;
                for (int u = r[0]; u <= r[1]; u++) {
                    for (int v = r[2]; v <= r[3]; v++) {
                        if (maze && u >= 71 && u <= 131 && v >= 690 && v <= 750) { continue; }
                        if (ring.stand(-1 - u, r[f], -1 - v)) { stand++; if (ring.reached(-1 - u, r[f], -1 - v)) { reached++; } }
                    }
                }
                floors++;
                if (stand < 900 || reached < stand * 0.7) { problems.append(" u ").append(r[0]).append(" y ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
        helper.assertTrue(floors == 30, "Floors: " + floors);
        for (int[] gate : new int[][]{{246, 1}, {246, -45}, {-247, -88}, {-247, -134}}) { if (!ring.reachedNear(gate[0], gate[1], -661, 3)) { problems.append(" no way to the tower at x ").append(gate[0]).append(" y ").append(gate[1]); } }
        for (int i = 0; i < SmartMonumentSectorSeven.TOMES; i++) { if (i != SmartMonumentSectorSeven.MAZE) { near(ring, problems, SmartMonumentSectorSeven.tome(i), "tome " + i); } }
        for (int i = 0; i < SmartMonumentSectorSeven.VOICES; i++) { near(ring, problems, SmartMonumentSectorSeven.voice(i), "voice " + i); }
        for (int i = 0; i < SmartMonumentSectorSeven.KEEPERS; i++) { near(ring, problems, SmartMonumentSectorSeven.post(i), "keeper " + i); }
        // The sky over the planetarium shows which stars to light.
        for (int i = 0; i < SmartMonumentSectorSeven.SKY; i++) {
            BlockPos star = SmartMonumentSectorSeven.star(i), up = star.above();
            near(ring, problems, star, "star " + i);
            var plan = SmartMonument.blueprint(new ChunkPos(star));
            if (!plan.getOrDefault(star, Blocks.AIR.defaultBlockState()).is(ModBlocks.SMART_STAR.get())) { problems.append(" no star ").append(i); }
            while (up.getY() < star.getY() + 30 && !plan.containsKey(up)) { up = up.above(); }
            if (plan.get(up) == null || plan.get(up).is(SectorColour.NIGHT.light()) != SmartMonumentSectorSeven.shines(i)) { problems.append(" the sky is wrong over star ").append(i).append(": ").append(plan.get(up)); }
        }
        helper.assertTrue(problems.length() == 0, "Archive:" + problems);
        helper.succeed();
    }

    /** Stairs are for going up too: from the lowest floor under every room of sectors IV to VIII, all those over it. */
    @GameTest(template = "test/empty", batch = "smart_archive", timeoutTicks = 1200)
    public static void oneCanWalkUpFromTheBottomOfEveryRoom(GameTestHelper helper) {
        var problems = new StringBuilder();
        up(new RingWalk(-262, 262, -140, 40, -768, -612), problems, 7, ROOMS, (u, v) -> new int[]{-1 - u, -1 - v});
        up(new RingWalk(-770, -640, -222, -90, -310, 310), problems, 5, SmartFactoryGameTests.ROOMS, (u, v) -> new int[]{-1 - v, u});
        for (int half = 0; half < 2; half++) {
            int h = half;
            up(new RingWalk(-700, -290, -200, -60, 290, 700), problems, 4, java.util.Arrays.stream(SmartLabsGameTests.ROOMS).filter(r -> r[0] == h).map(r -> java.util.Arrays.copyOfRange(r, 1, r.length)).toArray(int[][]::new), (u, v) -> h == 0 ? new int[]{-1 - u, v} : new int[]{-1 - v, u});
            up(new RingWalk(-700, -290, -218, -60, -700, -290), problems, 6, java.util.Arrays.stream(SmartContainmentGameTests.ROOMS).filter(r -> r[0] == h).map(r -> java.util.Arrays.copyOfRange(r, 1, r.length)).toArray(int[][]::new), (u, v) -> h == 0 ? new int[]{-1 - u, -1 - v} : new int[]{-1 - v, -1 - u});
            up(new RingWalk(290, 700, -60, 95, -700, -290), problems, 8, java.util.Arrays.stream(SmartCommandGameTests.ROOMS).filter(r -> r[0] == h).map(r -> java.util.Arrays.copyOfRange(r, 1, r.length)).toArray(int[][]::new), (u, v) -> h == 0 ? new int[]{u, -1 - v} : new int[]{v, -1 - u});
        }
        helper.assertTrue(problems.length() == 0, "Stairs:" + problems);
        helper.succeed();
    }
    private static void up(RingWalk ring, StringBuilder problems, int sector, int[][] rooms, java.util.function.BiFunction<Integer, Integer, int[]> place) {
        for (int[] r : rooms) {
            ring.forget();
            int low = r[r.length - 1];
            // From wherever one can stand on the lowest floor.
            for (int u = r[0] + 2; u < r[1]; u += 7) { for (int v = r[2] + 2; v < r[3]; v += 7) { int[] at = place.apply(u, v); if (ring.stand(at[0], low, at[1])) { ring.walkFrom(at[0], low, at[1]); } } }
            for (int f = 4; f < r.length - 1; f++) {
                int stand = 0, reached = 0;
                for (int u = r[0]; u <= r[1]; u++) { for (int v = r[2]; v <= r[3]; v++) { int[] at = place.apply(u, v); if (ring.stand(at[0], r[f], at[1])) { stand++; if (ring.reached(at[0], r[f], at[1])) { reached++; } } } }
                if (reached < stand * 0.4) { problems.append(" sector ").append(sector).append(" u ").append(r[0]).append(" from ").append(low).append(" up to ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
    }

    /** Its tome cannot be reached by walking, nor with any two of the three secret shelves; with the three, yes. */
    @GameTest(template = "test/empty", batch = "smart_archive", timeoutTicks = 800)
    public static void theMazeNeedsItsThreeSecretShelves(GameTestHelper helper) {
        List<BlockPos> secrets = SmartMonumentSectorSeven.secrets();
        helper.assertTrue(secrets.size() == 3, "Secrets: " + secrets.size());
        var problems = new StringBuilder();
        for (int shut = -2; shut < 3; shut++) {   // -2 all shut, -1 all open, otherwise only that one shut
            RingWalk ring = new RingWalk(-145, -60, -53, -28, -766, -675);
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 3; k++) {
                    var state = SmartMonument.blueprint(new ChunkPos(secrets.get(i))).get(secrets.get(i).above(k));
                    if (state == null || !state.is(ModBlocks.SMART_SECRET_SHELF.get())) { problems.append(" no shelf at ").append(i); }
                    if (shut != -2 && shut != i) { ring.change(secrets.get(i).above(k), state.setValue(SmartSecretShelfBlock.OPEN, true)); }
                }
            }
            ring.walkFrom(-1 - 66, -52, -721);
            boolean there = at(ring, SmartMonumentSectorSeven.tome(SmartMonumentSectorSeven.MAZE));
            if (there != (shut == -1)) { problems.append(" reached ").append(there).append(" with case ").append(shut); }
            if (shut == -2 && !at(ring, secrets.get(0))) { problems.append(" the first shelf is out of reach"); }
        }
        helper.assertTrue(problems.length() == 0, "Maze:" + problems);
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_archive", timeoutTicks = 800)
    public static void theBookOpensItsCageAndNothingIsShutByIt(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-64, 64, -112, 40, -768, -640);
        BlockPos hoard = SmartMonumentSectorSeven.hoard().subtract(SmartMonument.CENTER);
        ring.walkFrom(0, 6, -660);
        helper.assertTrue(ring.reachedNear(-1 - 8, -72, -721, 1), "The bridges take one to the platform");
        helper.assertTrue(!ring.reached(hoard.getX(), hoard.getY(), hoard.getZ()), "The cage is open from the start");
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-64, 0, -768)), high = new ChunkPos(SmartMonument.CENTER.offset(64, 0, -640));
        int[] cells = new int[5];
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { for (var cell : SmartMonumentSectorSeven.circuits(new ChunkPos(x, z))) { cells[cell.circuit()]++; ring.change(cell.pos(), cell.on()); } } }
        for (int n : cells) { helper.assertTrue(n > 30, "Each tome writes its part: " + java.util.Arrays.toString(cells)); }
        ring.walkFrom(0, 6, -660);
        helper.assertTrue(ring.reached(hoard.getX(), hoard.getY(), hoard.getZ()), "The open cage lets one in to the chests");
        helper.assertTrue(ring.reachedNear(-1 - 40, -110, -721, 3), "And the pages in the air do not shut the way down");
        helper.succeed();
    }

    /** The blue stays inside, nothing leaks, and its lights are golden. */
    @GameTest(template = "test/empty", batch = "smart_archive", timeoutTicks = 800)
    public static void nothingLeaksAndTheOutsideIsTheSame(GameTestHelper helper) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-312, 0, -776)), high = new ChunkPos(SmartMonument.CENTER.offset(311, 0, -616));
        Map<BlockPos, BlockState> plan = new HashMap<>();
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { ChunkPos chunk = new ChunkPos(x, z); if (SmartMonumentSectorSeven.near(chunk)) { plan.putAll(SmartMonument.blueprint(chunk)); } } }
        int leaks = 0, outside = 0, gold = 0, red = 0, shelves = 0;
        var problems = new StringBuilder();
        for (var cell : plan.entrySet()) {
            BlockPos pos = cell.getKey(), at = pos.subtract(SmartMonument.CENTER);
            BlockState state = cell.getValue();
            boolean fluid = !state.getFluidState().isEmpty(), own = SmartMonumentPalette.sectorAt(pos.getX(), pos.getY(), pos.getZ()) == 7;
            if (state.is(SectorColour.NIGHT.light())) { gold++; }
            if (state.is(ModBlocks.SMART_ARCHIVE_SHELF.get())) { shelves++; }
            if (own && at.getY() - (int) Math.floor(at.getX() * 0.16) < -5 && state.is(ModBlocks.SMART_RESONATOR.get())) { red++; }
            boolean wall = state.is(SectorColour.NIGHT.stone()) || state.is(SectorColour.NIGHT.bricks()) || state.is(SectorColour.NIGHT.pavement());
            if (!fluid && !wall) { continue; }
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                if (side != Direction.UP && fluid && !plan.containsKey(beside) && leaks++ < 4) { problems.append(" leaks at ").append(at); }
                if (side.getAxis().isHorizontal() && wall && !plan.containsKey(beside) && SmartMonumentSectorSeven.near(new ChunkPos(beside)) && SmartMonumentPalette.sectorAt(beside.getX(), beside.getY(), beside.getZ()) != 7 && Math.abs(at.getX()) < 239 && outside++ < 4) { problems.append(" blue outside at ").append(at); }
            }
        }
        helper.assertTrue(problems.length() == 0, "Archive: " + leaks + " leaks, " + outside + " outside:" + problems);
        helper.assertTrue(gold > 3000 && red < gold / 10, "Its lights are golden: " + gold + ", red " + red);
        helper.assertTrue(shelves > 8000, "It is a library: " + shelves + " shelves");
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void click(ServerLevel level, Player player, BlockPos pos) { level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)); }
    private static void sung(GameTestHelper helper, ServerLevel level) {
        for (int i = 0; i < 400 && !SmartArchive.listening(); i++) { SmartArchive.perform(level); }
        helper.assertTrue(SmartArchive.listening(), "The song ends and waits for an answer");
    }

    @GameTest(template = "test/empty", batch = "smart_archive_mission", timeoutTicks = 24000)
    public static void fourTomesWakeTheGreatBook(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_archive", new SmartCircuits.Data());
        Difficulty before = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        BlockPos cage = SmartMonumentSectorSeven.cage();
        List<BlockPos> secrets = SmartMonumentSectorSeven.secrets();
        Set<BlockPos> places = new HashSet<>(secrets);
        for (int i = 0; i < SmartMonumentSectorSeven.TOMES; i++) { places.add(SmartMonumentSectorSeven.tome(i)); }
        for (int i = 0; i < SmartMonumentSectorSeven.SKY; i++) { places.add(SmartMonumentSectorSeven.star(i)); }
        for (int i = 0; i < SmartMonumentSectorSeven.VOICES; i++) { places.add(SmartMonumentSectorSeven.voice(i)); }
        for (int i = 0; i < SmartMonumentSectorSeven.KEEPERS; i++) { places.add(SmartMonumentSectorSeven.post(i)); }
        places.add(cage);
        Set<ChunkPos> chunks = new HashSet<>();
        for (BlockPos at : places) { chunks.add(new ChunkPos(at)); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        int stars = SmartMonumentSectorSeven.STARS, memory = SmartMonumentSectorSeven.MEMORY, silence = SmartMonumentSectorSeven.SILENCE, maze = SmartMonumentSectorSeven.MAZE;
        SilentKeeper[] keeper = new SilentKeeper[1];
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos at : places) { helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)), "The archive is not running yet"); }
        }).thenExecute(() -> {
            for (int i = 0; i < 4; i++) { helper.assertTrue(SmartMonumentSectorSeven.tomeAt(SmartMonumentSectorSeven.tome(i)) == i && level.getBlockState(SmartMonumentSectorSeven.tome(i)).is(ModBlocks.SMART_TOME.get()), "Tome " + i + " is where it should be: " + level.getBlockState(SmartMonumentSectorSeven.tome(i))); }
            // The stars: a wrong one spoils it until it is put out.
            click(level, player, SmartMonumentSectorSeven.tome(stars));
            helper.assertTrue(!SmartArchive.has(level, stars), "The first tome does not open just like that");
            click(level, player, SmartMonumentSectorSeven.star(2));
            for (int i = 0; i < SmartMonumentSectorSeven.SKY; i++) { if (SmartMonumentSectorSeven.shines(i)) { click(level, player, SmartMonumentSectorSeven.star(i)); } }
            helper.assertTrue(!SmartArchive.has(level, stars), "With one too many it stays shut");
            click(level, player, SmartMonumentSectorSeven.star(2));
            helper.assertTrue(SmartArchive.has(level, stars) && level.getBlockState(SmartMonumentSectorSeven.tome(stars)).getValue(SmartTomeBlock.OPEN), "The constellation opens the first tome");
            // The song.
            BlockPos tome = SmartMonumentSectorSeven.tome(memory);
            click(level, player, tome);
            helper.assertTrue(SmartArchive.song().size() == SmartArchive.FIRST, "It sings " + SmartArchive.song());
            sung(helper, level);
            int first = SmartArchive.song().get(0);
            click(level, player, SmartMonumentSectorSeven.voice((first + 1) % SmartMonumentSectorSeven.VOICES));
            helper.assertTrue(SmartArchive.song().isEmpty() && !SmartArchive.has(level, memory), "A mistake ends it");
            click(level, player, tome);
            for (int n = SmartArchive.FIRST; n <= SmartArchive.LAST; n++) {
                sung(helper, level);
                List<Integer> song = SmartArchive.song();
                helper.assertTrue(song.size() == n, "One more note each time: " + song);
                for (int voice : song) { helper.assertTrue(!SmartArchive.has(level, memory), "Not yet"); click(level, player, SmartMonumentSectorSeven.voice(voice)); }
            }
            helper.assertTrue(SmartArchive.has(level, memory) && SmartArchive.song().isEmpty(), "The whole song opens the second tome");
            // The keepers let the ring's own in, and rest with the third.
            keeper[0] = SmartArchive.post(level, 0);
            helper.assertTrue(keeper[0] != null && SmartPrison.belongs(keeper[0]) && level.getEntity(keeper[0].getUUID()) == keeper[0], "A keeper comes to its post");
            click(level, player, SmartMonumentSectorSeven.tome(silence));
            helper.assertTrue(SmartArchive.has(level, silence) && keeper[0].isRemoved(), "The third tome sends the keepers to rest");
            // A secret shelf gives way.
            click(level, player, secrets.get(0).above());
            for (int k = 0; k < 3; k++) { helper.assertTrue(level.getBlockState(secrets.get(0).above(k)).getValue(SmartSecretShelfBlock.OPEN), "The whole column opens"); }
            helper.assertTrue(level.getBlockState(cage).is(ModBlocks.SMART_SEALED_BARS.get()), "The cage waits for the fourth: " + level.getBlockState(cage));
            click(level, player, SmartMonumentSectorSeven.tome(maze));
            helper.assertTrue(SmartArchive.CIRCUITS.state(level) == 0b1111, "The four: " + SmartArchive.CIRCUITS.state(level));
        }).thenExecuteAfter(SmartArchive.CIRCUITS.delay + 100, () -> {
            helper.assertTrue(level.isEmptyBlock(cage), "The cage is open: " + level.getBlockState(cage));
            for (int k = 0; k < 3; k++) { helper.assertTrue(!level.getBlockState(secrets.get(0).above(k)).getValue(SmartSecretShelfBlock.OPEN), "The shelf shuts again"); }
            for (int i = 0; i < SmartMonumentSectorSeven.VOICES; i++) { helper.assertTrue(!level.getBlockState(SmartMonumentSectorSeven.voice(i)).getValue(SmartStarBlock.LIT), "Voice " + i + " went out"); }
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getServer().setDifficulty(before, true);
            level.getDataStorage().set("smartcraft_archive", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) { for (int z = 0; z < 9; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); for (int y = 2; y < 6; y++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); } } }
    }
    private static SilentKeeper keeper(GameTestHelper helper, BlockPos at) {
        SilentKeeper keeper = helper.spawn(ModEntities.SILENT_KEEPER.get(), at);
        keeper.setPersistenceRequired();
        return keeper;
    }
    /** Steps are heard, crouched ones are not, nor those on wool; the first noise only makes it look. */
    @GameTest(template = "test/empty", batch = "smart_archive_ears", timeoutTicks = 200)
    public static void keeperHearsStepsButNotCrouchedOnes(GameTestHelper helper) {
        floor(helper);
        var level = helper.getLevel();
        SilentKeeper keeper = keeper(helper, new BlockPos(1, 2, 1));
        Player thief = new Player(level, helper.absolutePos(new BlockPos(7, 2, 7)), 0, new GameProfile(UUID.randomUUID(), "Thief")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 7)));
        thief.moveTo(at);
        var stone = GameEvent.Context.of(thief, Blocks.STONE.defaultBlockState());
        helper.runAfterDelay(10, () -> {
            thief.setShiftKeyDown(true);
            level.gameEvent(GameEvent.STEP, at, stone);
            helper.assertTrue(keeper.mood() == SilentKeeper.CALM, "Crouched steps are not heard");
            thief.setShiftKeyDown(false);
            level.gameEvent(GameEvent.STEP, at, GameEvent.Context.of(thief, Blocks.BLUE_CARPET.defaultBlockState()));
            helper.assertTrue(keeper.mood() == SilentKeeper.CALM, "Nor are steps on carpet");
            level.gameEvent(GameEvent.STEP, at.add(30, 0, 0), stone);
            helper.assertTrue(keeper.mood() == SilentKeeper.CALM, "Nor far away ones");
            level.gameEvent(GameEvent.STEP, at, stone);
            helper.assertTrue(keeper.mood() == SilentKeeper.ALERT && keeper.getTarget() == null, "The first step makes it listen: " + keeper.mood());
        });
        helper.runAfterDelay(30, () -> {
            level.gameEvent(GameEvent.STEP, at, stone);
            helper.assertTrue(keeper.mood() == SilentKeeper.HUNTING && keeper.getTarget() == thief, "The second one gives them away: " + keeper.mood());
            helper.succeed();
        });
    }
    /** It strikes and darkens; and when its prey is quiet and away, it gives up. */
    @GameTest(template = "test/empty", batch = "smart_archive_hunt", timeoutTicks = 600)
    public static void keeperStrikesAndThenLosesAQuietPrey(GameTestHelper helper) {
        floor(helper);
        SilentKeeper keeper = keeper(helper, new BlockPos(1, 2, 1));
        var prey = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(7, 2, 7));
        prey.setNoAi(true); prey.setPersistenceRequired();
        helper.runAfterDelay(5, () -> keeper.hear(prey.position(), prey));
        helper.runAfterDelay(20, () -> keeper.hear(prey.position(), prey));
        boolean[] away = new boolean[1];
        helper.succeedWhen(() -> {
            if (!away[0]) {
                helper.assertTrue(prey.getHealth() < prey.getMaxHealth() && prey.hasEffect(MobEffects.DARKNESS), "Not struck yet");
                away[0] = true;
                prey.setPos(prey.getX(), prey.getY() + 12, prey.getZ()); prey.setNoGravity(true);
            }
            helper.assertTrue(keeper.mood() == SilentKeeper.CALM && keeper.getTarget() == null, "Still after it");
        });
    }

    @GameTest(template = "test/empty", batch = "smart_archive_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesTheArchiveAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(100, 0, -720));
        var old = LegacySmartMonumentV21.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).canOcclude()).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 21);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 21 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the archive");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

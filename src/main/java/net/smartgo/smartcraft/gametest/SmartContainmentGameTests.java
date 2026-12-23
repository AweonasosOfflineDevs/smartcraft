package net.smartgo.smartcraft.gametest;

import java.util.ArrayDeque;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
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
import net.smartgo.smartcraft.block.custom.SmartAnchorBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartContainment;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.RiftStalker;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV20;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorSix;

/** Sector VI of the ring, the Fractured Containment: every floor, jump, portal and anchor is within reach, and closing the Rift joins its halves. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartContainmentGameTests {
    /** {half (0 A, 1 B), u0, u1, v0, v1, first free layer...}; x = -1 - u, z = -1 - v in half A and the other way round in B. */
    private static final int[][] ROOMS = {{0, 324, 359, 604, 691, -88, -111, -134, -158}, {0, 362, 407, 556, 643, -112, -138, -160}, {0, 410, 455, 532, 619, -102, -126, -152},
            {1, 324, 359, 604, 691, -149, -172, -195, -213}, {1, 362, 407, 556, 643, -143, -166, -189, -207}, {1, 410, 455, 532, 619, -137, -160, -183}};
    private static int x(int half, int u, int v) { return -1 - (half == 0 ? u : v); }
    private static int z(int half, int u, int v) { return -1 - (half == 0 ? v : u); }

    @GameTest(template = "test/empty", batch = "smart_containment", timeoutTicks = 800)
    public static void everyFloorJumpAndPortalIsWithinReach(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-700, -290, -218, -60, -700, -290);
        ring.walkFrom(x(0, 330, 660), -88, z(0, 330, 660));
        var problems = new StringBuilder();
        if (ring.reachedNear(x(1, 440, 536), -137, z(1, 440, 536), 3)) { problems.append(" the halves are joined from the start"); }
        ring.walkFrom(x(1, 330, 640), -149, z(1, 330, 640));
        int floors = 0;
        for (int[] r : ROOMS) {
            for (int f = 5; f < r.length; f++) {
                boolean maze = r[f] == -166;   // the closed cells are left out: v up to 596
                int stand = 0, reached = 0;
                for (int u = r[1]; u <= r[2]; u++) { for (int v = r[3]; v <= (maze ? 596 : r[4]); v++) { int x = x(r[0], u, v), z = z(r[0], u, v); if (ring.stand(x, r[f], z)) { stand++; if (ring.reached(x, r[f], z)) { reached++; } } } }
                floors++;
                if (stand < 500 || reached < stand * 0.7) { problems.append(" half ").append(r[0]).append(" u ").append(r[1]).append(" y ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
        helper.assertTrue(floors == 21, "Floors: " + floors);
        for (int[] gate : new int[][]{{0, -88}, {0, -134}, {1, -149}, {1, -195}}) { if (!ring.reachedNear(x(gate[0], 306, 660), gate[1], z(gate[0], 306, 660), 3)) { problems.append(" no way to the tower at half ").append(gate[0]).append(" y ").append(gate[1]); } }
        near(ring, problems, SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.WAVE), "the defended anchor");
        for (BlockPos at : SmartMonumentSectorSix.breaches()) { near(ring, problems, at, "a breach"); }
        int cracks = 0;
        for (BlockPos at : SmartMonumentSectorSix.cracks()) { BlockPos p = at.subtract(SmartMonument.CENTER); if (ring.stand(p.getX(), p.getY(), p.getZ()) && ring.reached(p.getX(), p.getY(), p.getZ())) { cracks++; } }
        if (cracks < 38) { problems.append(" cracks with room to come out of: ").append(cracks); }

        // The jumps: from each pier, five pieces and the island, two blocks of nothing between them and one up or down.
        for (int half = 0; half < 2; half++) {
            int from = half == 0 ? -126 : -137, dir = half == 0 ? -1 : 1;
            if (!ring.reached(x(half, 484, 536), from, z(half, 484, 536))) { problems.append(" pier out of reach, half ").append(half); }
            for (int i = 0; i <= 5; i++) {
                int u = 487 + 7 * i, y = i == 5 ? -132 : from + dir * (i + 1);
                boolean room = true;
                for (int g = u - 2; g < u + (i == 5 ? 1 : 5); g++) { for (int k = Math.max(y, y - dir); k < y + 4; k++) { room &= ring.air(x(half, g, 536), k, z(half, g, 536)); } }
                if (!room || !ring.stand(x(half, u, 536), y, z(half, u, 536)) || !ring.stand(x(half, u + (i == 5 ? 0 : 4), 536), y, z(half, u + (i == 5 ? 0 : 4), 536))) { problems.append(" jump ").append(i).append(" of half ").append(half); }
            }
        }
        // The island's three parts, each less than three blocks from the next.
        BlockPos leap = SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.LEAP).subtract(SmartMonument.CENTER);
        ring.walkFrom(-1 - 524, -132, -537);
        if (ring.reachedNear(leap.getX(), leap.getY(), leap.getZ(), 2)) { problems.append(" the island is whole from the start"); }
        ring.walkFrom(leap.getX() + 2, -132, leap.getZ());
        ring.walkFrom(-537, -132, -1 - 524);
        near(ring, problems, SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.LEAP), "the island's anchor");
        for (int turn : new int[]{120, 225, 330}) {
            double t = Math.toRadians(turn);
            int px = -1 - (int) Math.floor(536 + Math.cos(t) * 11), pz = -1 - (int) Math.floor(536 + Math.sin(t) * 11), sides = 0;
            for (int dx = -2; dx <= 2; dx++) { for (int dz = -2; dz <= 2; dz++) { if (ring.reached(px + dx, -132, pz + dz)) { sides++; } } }
            if (sides < 6 || ring.reached(px, -132, pz)) { problems.append(" break at ").append(turn).append(" has ").append(sides).append(" places beside it"); }
        }
        // The room without gravity: open from the ground to both decks and the anchor.
        BlockPos[] up = SmartMonumentSectorSix.ascent().stream().map(at -> at.subtract(SmartMonument.CENTER)).toArray(BlockPos[]::new);
        if (!ring.reached(up[0].getX(), up[0].getY(), up[0].getZ())) { problems.append(" the first opening is out of reach"); }
        for (int k = 0; k < 16; k++) { if (!ring.air(up[0].getX(), up[0].getY() + k, up[0].getZ())) { problems.append(" shut at ").append(k); } if (!ring.air(up[2].getX(), up[2].getY() + k, up[2].getZ())) { problems.append(" shut over the first deck at ").append(k); } }
        if (ring.reached(up[1].getX(), up[1].getY(), up[1].getZ())) { problems.append(" one can walk to the first deck"); }
        ring.walkFrom(up[1].getX(), up[1].getY(), up[1].getZ());
        for (int dz = -5; dz <= 5; dz++) { if (ring.reached(up[2].getX(), up[2].getY(), up[2].getZ() - 5 + dz)) { up[1] = null; break; } }
        if (up[1] != null) { problems.append(" the first deck does not get to the second opening"); }
        ring.walkFrom(up[3].getX(), up[3].getY(), up[3].getZ());
        near(ring, problems, SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.GRAVITY), "the anchor on the second deck");
        // The portals, from the corridor to the cell with the anchor.
        BlockPos maze = SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.PORTALS).subtract(SmartMonument.CENTER);
        if (ring.reachedNear(maze.getX(), maze.getY(), maze.getZ(), 3)) { problems.append(" one can walk to the portals' anchor"); }
        var queue = new ArrayDeque<>(List.of(6));
        var seen = new HashSet<>(queue);
        while (!queue.isEmpty()) {
            int cell = queue.poll();
            BlockPos at = SmartMonumentSectorSix.arrival(cell).subtract(SmartMonument.CENTER);
            ring.walkFrom(at.getX(), at.getY(), at.getZ());
            for (int side = 0; side < (cell == 6 ? 1 : 2); side++) {
                BlockPos foot = SmartMonumentSectorSix.portal(cell, side), p = foot.subtract(SmartMonument.CENTER);
                int to = SmartMonumentSectorSix.leads(cell, side);
                if (!SmartMonument.blueprint(new ChunkPos(foot)).getOrDefault(foot, Blocks.AIR.defaultBlockState()).is(ModBlocks.SMART_RIFT.get())) { problems.append(" no portal at cell ").append(cell).append(" side ").append(side); }
                if (SmartMonumentSectorSix.through(foot) != to || !ring.reached(p.getX(), p.getY(), p.getZ())) { problems.append(" portal of cell ").append(cell).append(" side ").append(side).append(" out of reach"); }
                if (seen.add(to)) { queue.add(to); }
            }
        }
        if (seen.size() != 7) { problems.append(" cells reached: ").append(seen); }
        near(ring, problems, SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.PORTALS), "the portals' anchor");
        helper.assertTrue(problems.length() == 0, "Containment:" + problems);
        helper.succeed();
    }
    private static void near(RingWalk ring, StringBuilder problems, BlockPos pos, String what) {
        BlockPos at = pos.subtract(SmartMonument.CENTER);
        if (!ring.reachedNear(at.getX(), at.getY(), at.getZ(), 2)) { problems.append(" out of reach: ").append(what); }
    }

    /** With the Rift closed one walks from one half to the other, and to the chests; before, their cage is shut. */
    @GameTest(template = "test/empty", batch = "smart_containment", timeoutTicks = 800)
    public static void closingTheRiftJoinsTheHalves(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-620, -440, -215, -50, -620, -440);
        BlockPos hoard = SmartMonumentSectorSix.hoard().subtract(SmartMonument.CENTER);
        ring.walkFrom(-1 - 524, -132, -537);
        boolean shut = !ring.reached(hoard.getX(), hoard.getY(), hoard.getZ());
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-620, 0, -620)), high = new ChunkPos(SmartMonument.CENTER.offset(-440, 0, -440));
        int rift = 0;
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { for (var cell : SmartMonumentSectorSix.circuits(new ChunkPos(x, z))) { ring.change(cell.pos(), cell.on()); if (cell.on().isAir()) { rift++; } } } }
        helper.assertTrue(shut, "The cage is open from the start");
        helper.assertTrue(rift > 2000, "The Rift is big: " + rift);
        ring.walkFrom(x(0, 470, 536), -126, z(0, 470, 536));
        helper.assertTrue(ring.reachedNear(x(1, 470, 536), -137, z(1, 470, 536), 1), "The two bridges join the halves");
        helper.assertTrue(ring.reachedNear(hoard.getX(), hoard.getY(), hoard.getZ(), 0), "The open cage lets one in to the chests");
        helper.succeed();
    }

    /** The violet stays inside, nothing leaks, and its lights are its own. */
    @GameTest(template = "test/empty", batch = "smart_containment", timeoutTicks = 600)
    public static void nothingLeaksAndTheOutsideIsTheSame(GameTestHelper helper) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-700, 0, -700)), high = new ChunkPos(SmartMonument.CENTER.offset(-290, 0, -290));
        Map<BlockPos, BlockState> plan = new HashMap<>();
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { ChunkPos chunk = new ChunkPos(x, z); if (SmartMonumentSectorSix.near(chunk)) { plan.putAll(SmartMonument.blueprint(chunk)); } } }
        int leaks = 0, outside = 0, violet = 0, red = 0;
        var problems = new StringBuilder();
        for (var cell : plan.entrySet()) {
            BlockPos pos = cell.getKey(), at = pos.subtract(SmartMonument.CENTER);
            BlockState state = cell.getValue();
            boolean fluid = !state.getFluidState().isEmpty(), own = SmartMonumentPalette.sectorAt(pos.getX(), pos.getY(), pos.getZ()) == 6;
            if (state.is(SectorColour.VIOLET.light())) { violet++; }
            if (own && at.getY() - (int) Math.floor(at.getX() * 0.16) < -5 && state.is(ModBlocks.SMART_RESONATOR.get())) { red++; }
            boolean wall = state.is(SectorColour.VIOLET.stone()) || state.is(SectorColour.VIOLET.bricks()) || state.is(SectorColour.VIOLET.pavement());
            if (!fluid && !wall) { continue; }
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                if (side != Direction.UP && fluid && !plan.containsKey(beside) && leaks++ < 4) { problems.append(" leaks at ").append(at); }
                if (side.getAxis().isHorizontal() && wall && !plan.containsKey(beside) && SmartMonumentSectorSix.near(new ChunkPos(beside)) && SmartMonumentPalette.sectorAt(beside.getX(), beside.getY(), beside.getZ()) != 6 && Math.min(-1 - at.getX(), -1 - at.getZ()) < 455 && outside++ < 4) { problems.append(" violet outside at ").append(at); }
            }
        }
        helper.assertTrue(problems.length() == 0, "Containment: " + leaks + " leaks, " + outside + " outside:" + problems);
        helper.assertTrue(violet > 2000 && red < violet / 10, "Its lights are violet: " + violet + ", red " + red);
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void click(ServerLevel level, Player player, BlockPos pos) { level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false)); }

    @GameTest(template = "test/empty", batch = "smart_containment_mission", timeoutTicks = 24000)
    public static void fourAnchorsCloseTheRift(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_containment", new SmartCircuits.Data());
        Difficulty before = level.getDifficulty();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        BlockPos cage = SmartMonumentSectorSix.cage(), wave = SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.WAVE), entry = SmartMonumentSectorSix.portal(6, 0), first = SmartMonumentSectorSix.arrival(0);
        Set<BlockPos> places = new HashSet<>(SmartMonumentSectorSix.breaches());
        for (int i = 0; i < 4; i++) { places.add(SmartMonumentSectorSix.anchor(i)); }
        places.add(cage); places.add(entry); places.add(first);
        Set<ChunkPos> chunks = new HashSet<>();
        for (BlockPos at : places) { chunks.add(new ChunkPos(at)); }
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        AABB room = SmartMonumentSectorSix.defence();
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos at : places) { helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)), "The containment is not running yet"); }
        }).thenExecute(() -> {
            for (int i = 0; i < 4; i++) { helper.assertTrue(level.getBlockState(SmartMonumentSectorSix.anchor(i)).is(ModBlocks.SMART_ANCHOR.get()), "Anchor " + i + " is where it should be: " + level.getBlockState(SmartMonumentSectorSix.anchor(i))); }
            // Through the first portal goes whatever touches it.
            var walker = EntityType.IRON_GOLEM.create(level);
            walker.moveTo(entry.getX() + 0.5, entry.getY(), entry.getZ() + 0.5);
            SmartContainment.touched(level, entry, walker);
            helper.assertTrue(walker.blockPosition().equals(first), "The portal takes to the first cell: " + walker.blockPosition() + ", not " + first);
            for (int i = 0; i < 3; i++) { click(level, player, SmartMonumentSectorSix.anchor(i)); }
            helper.assertTrue(SmartContainment.CIRCUITS.state(level) == 0b0111, "Three hold at once: " + SmartContainment.CIRCUITS.state(level));
            click(level, player, wave);
            helper.assertTrue(SmartContainment.charge() == 0 && !SmartContainment.holds(level, 3), "The fourth has to charge");
            // Alone, it gives up.
            for (int i = 0; i <= SmartContainment.PATIENCE + 1; i++) { SmartContainment.advance(level, false, null); }
            helper.assertTrue(SmartContainment.charge() == -1, "Left alone it loses its charge");
            click(level, player, wave);
            for (int i = 0; i < 20; i++) { SmartContainment.advance(level, true, null); }
            var came = level.getEntitiesOfClass(RiftStalker.class, room);
            helper.assertTrue(came.size() == 3 && came.stream().allMatch(SmartPrison::belongs), "Three come at first: " + came.size());
            while (SmartContainment.charge() < SmartContainment.CHARGE - 1) {
                SmartContainment.advance(level, true, null);
                int about = level.getEntitiesOfClass(RiftStalker.class, room.inflate(20)).size();
                helper.assertTrue(about <= SmartContainment.MOST, "Never more than " + SmartContainment.MOST + ": " + about);
            }
            helper.assertTrue(!SmartContainment.holds(level, 3), "Not yet");
            SmartContainment.advance(level, true, null);
            helper.assertTrue(SmartContainment.holds(level, 3) && level.getBlockState(wave).getValue(SmartAnchorBlock.LIT), "Charged, it holds");
            helper.assertTrue(level.getEntitiesOfClass(RiftStalker.class, room.inflate(20)).isEmpty(), "And those who came for it are gone");
            helper.assertTrue(level.getBlockState(cage).is(ModBlocks.SMART_SEALED_BARS.get()), "The cage opens with the Rift closed, not before: " + level.getBlockState(cage));
        }).thenExecuteAfter(SmartContainment.CIRCUITS.delay + 100, () -> {
            helper.assertTrue(SmartContainment.closed(level), "The four close the Rift");
            helper.assertTrue(level.isEmptyBlock(cage), "The cage is open: " + level.getBlockState(cage));
            helper.assertTrue(level.isEmptyBlock(SmartMonumentSectorSix.middle().above(12)), "The Rift is gone: " + level.getBlockState(SmartMonumentSectorSix.middle().above(12)));
            helper.assertTrue(SmartContainment.intrude(level, player) == null, "Nothing else comes out");
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getServer().setDifficulty(before, true);
            level.getDataStorage().set("smartcraft_containment", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    /** Five seconds up take one from the ground to over the first deck, and going down never hurts. */
    @GameTest(template = "test/empty", batch = "smart_containment_gravity", timeoutTicks = 300)
    public static void gravityLiftsHighEnough(GameTestHelper helper) {
        int up = 0;
        for (long t = 0; t < SmartContainment.TURN; t++) { if (SmartContainment.rises(t)) { up++; } }
        helper.assertTrue(up == 100, "Up for " + up + " ticks");
        var golem = helper.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        golem.setNoAi(false);
        golem.goalSelector.removeAllGoals(goal -> true);
        double from = golem.getY(), health = golem.getHealth();
        double[] top = {from};
        long start = helper.getTick();
        helper.onEachTick(() -> {
            long t = helper.getTick() - start;
            if (t % 5 == 0) { SmartContainment.weigh(golem, t < 100); }
            top[0] = Math.max(top[0], golem.getY());
        });
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(top[0] - from > 13, "Rises " + (top[0] - from) + " blocks");
            helper.assertTrue(golem.getHealth() == health && !golem.hasEffect(MobEffects.LEVITATION), "And comes down unhurt");
            helper.succeed();
        });
    }

    /** A stalker marks where it will come out, and comes out by its prey; it needs room to do it. */
    @GameTest(template = "test/empty", batch = "smart_containment_stalker", timeoutTicks = 400)
    public static void stalkerStepsBesideItsPrey(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) { for (int z = 0; z < 9; z++) { helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE); for (int y = 2; y < 6; y++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); } } }
        RiftStalker stalker = helper.spawn(ModEntities.RIFT_STALKER.get(), new BlockPos(1, 2, 1));
        var prey = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(6, 2, 6));
        prey.setNoAi(true);
        Vec3 from = stalker.position();
        stalker.fold(prey.position().add(-2.2, 0, 0));
        helper.runAfterDelay(RiftStalker.FOLD - 6, () -> helper.assertTrue(stalker.position().distanceTo(from) < 1.5, "Folded up it stays where it is: " + stalker.position().distanceTo(from)));
        helper.runAfterDelay(RiftStalker.FOLD + 2, () -> helper.assertTrue(stalker.distanceTo(prey) < 4, "It comes out beside its prey: " + stalker.distanceTo(prey)));
        helper.succeedWhen(() -> { stalker.setTarget(prey); helper.assertTrue(prey.getHealth() < prey.getMaxHealth(), "Not struck yet"); });
    }

    @GameTest(template = "test/empty", batch = "smart_containment_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesTheContainmentAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(-390, 0, -590));
        var old = LegacySmartMonumentV20.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 20);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 20 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the containment");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

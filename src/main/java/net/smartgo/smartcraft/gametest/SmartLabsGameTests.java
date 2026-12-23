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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.smartgo.smartcraft.block.custom.SmartSampleBlock;
import net.smartgo.smartcraft.block.custom.SmartSynthesizerBlock;
import net.smartgo.smartcraft.dimension.SmartCircuits;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartLabs;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.HeadCrawler;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV18;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorFour;

/** Sector IV of the ring, the Laboratories: every floor can be walked to, the mission works, nothing leaks. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SmartLabsGameTests {
    /** {half (0 A, 1 B), u0, u1, v0, v1, first free layer...} of the six rooms; x = -1 - u, z = v in half A and x = -1 - v, z = u in B. */
    private static final int[][] ROOMS = {{0, 324, 359, 604, 691, -88, -99, -111, -134}, {0, 362, 407, 556, 643, -94, -110, -125, -142}, {0, 410, 455, 532, 619, -102, -120, -150},
            {1, 324, 359, 604, 691, -149, -161, -173, -195}, {1, 362, 407, 556, 643, -143, -160, -176, -189}, {1, 410, 455, 532, 619, -137, -154, -170, -185}};

    private static int x(int half, int u, int v) { return -1 - (half == 0 ? u : v); }
    private static int z(int half, int u, int v) { return half == 0 ? v : u; }

    @GameTest(template = "test/empty", batch = "smart_labs", timeoutTicks = 600)
    public static void everyFloorAndTheSphereAreWithinReach(GameTestHelper helper) {
        RingWalk ring = new RingWalk(-700, -290, -200, -60, 290, 700);
        ring.walkFrom(x(0, 330, 660), -88, 660);
        var problems = new StringBuilder();
        int floors = 0;
        for (int[] r : ROOMS) {
            for (int f = 5; f < r.length; f++) {
                int stand = 0, reached = 0;
                for (int u = r[1]; u <= r[2]; u++) { for (int v = r[3]; v <= r[4]; v++) { int x = x(r[0], u, v), z = z(r[0], u, v); if (ring.stand(x, r[f], z)) { stand++; if (ring.reached(x, r[f], z)) { reached++; } } } }
                floors++;
                if (stand < 500 || reached < stand * 0.7) { problems.append(" half ").append(r[0]).append(" u ").append(r[1]).append(" y ").append(r[f]).append(": ").append(reached).append('/').append(stand); }
            }
        }
        for (int[] gate : new int[][]{{0, -88}, {0, -134}, {1, -149}, {1, -195}}) { if (!ring.reachedNear(x(gate[0], 306, 660), gate[1], z(gate[0], 306, 660), 3)) { problems.append(" no way to the tower at half ").append(gate[0]).append(" y ").append(gate[1]); } }
        for (int y : new int[]{-112, -127, -142}) { int count = ring.reachedOnLevel(y, -537, 536, 20); if (count < 250) { problems.append(" sphere deck ").append(y).append(": ").append(count); } }
        for (int i = 0; i < SmartMonumentSectorFour.SAMPLES; i++) { near(ring, problems, SmartMonumentSectorFour.rack(i), "sample " + i); }
        near(ring, problems, SmartMonumentSectorFour.synthesizer(), "the synthesizer");
        BlockPos core = SmartMonumentSectorFour.cage().subtract(SmartMonument.CENTER);
        if (ring.reached(core.getX(), core.getY(), core.getZ() + 1)) { problems.append(" the core is open from the start"); }
        for (var cell : SmartMonumentSectorFour.circuits(new ChunkPos(SmartMonumentSectorFour.cage()))) { if (cell.circuit() == SmartMonumentSectorFour.SAMPLES) { ring.change(cell.pos(), cell.on()); } }
        ring.walkFrom(x(0, 330, 660), -88, 660);
        if (!ring.reached(core.getX(), core.getY(), core.getZ() + 1)) { problems.append(" the open cage lets nobody into the core"); }
        helper.assertTrue(problems.length() == 0, "Labs:" + problems);
        helper.assertTrue(floors == 23, "Floors: " + floors);
        helper.succeed();
    }
    private static void near(RingWalk ring, StringBuilder problems, BlockPos pos, String what) {
        BlockPos at = pos.subtract(SmartMonument.CENTER);
        if (!ring.reachedNear(at.getX(), at.getY(), at.getZ(), 3)) { problems.append(" out of reach: ").append(what); }
    }

    /** No liquid has air beside or under it, no wall of the band outside changed, and the green stays inside. */
    @GameTest(template = "test/empty", batch = "smart_labs", timeoutTicks = 600)
    public static void nothingLeaksAndTheOutsideIsTheSame(GameTestHelper helper) {
        ChunkPos low = new ChunkPos(SmartMonument.CENTER.offset(-700, 0, 290)), high = new ChunkPos(SmartMonument.CENTER.offset(-290, 0, 700));
        Map<BlockPos, BlockState> liquids = new HashMap<>();
        Set<BlockPos> solid = new HashSet<>();
        int green = 0, red = 0;
        for (int x = low.x; x <= high.x; x++) {
            for (int z = low.z; z <= high.z; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                if (!SmartMonumentSectorFour.near(chunk)) { continue; }
                for (var cell : SmartMonument.blueprint(chunk).entrySet()) {
                    BlockState state = cell.getValue();
                    if (!state.getFluidState().isEmpty()) { liquids.put(cell.getKey(), state); }
                    else { solid.add(cell.getKey()); }
                    if (state.is(SectorColour.TOXIC.light())) { green++; }
                    BlockPos at = cell.getKey().subtract(SmartMonument.CENTER);
                    boolean buried = at.getY() - (int) Math.floor(at.getX() * 0.16) >= -5;   // the old ceiling lights, in the rock over the rooms
                    if (!buried && state.is(ModBlocks.SMART_RESONATOR.get()) && SmartMonumentPalette.sectorAt(cell.getKey().getX(), cell.getKey().getY(), cell.getKey().getZ()) == 4) { red++; }
                }
            }
        }
        var leaks = new StringBuilder();
        int leaking = 0;
        for (BlockPos pos : liquids.keySet()) {
            for (Direction side : Direction.values()) {
                if (side == Direction.UP || solid.contains(pos.relative(side)) || liquids.containsKey(pos.relative(side))) { continue; }
                if (leaking++ < 5) { leaks.append(' ').append(pos.subtract(SmartMonument.CENTER)); }
            }
        }
        helper.assertTrue(leaking == 0, leaking + " places leak:" + leaks);
        helper.assertTrue(liquids.size() > 2000, "Liquids: " + liquids.size());
        helper.assertTrue(green > 1500 && red < green / 10, "Its lights are green: " + green + ", red " + red);
        // A stretch of each long wall, straight across: its three outer layers are the same as in the empty sector.
        for (int[] at : new int[][]{{-350, 690}, {-350, 610}, {-690, 350}, {-610, 350}}) {
            ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(at[0], 0, at[1]));
            var now = SmartMonument.blueprint(chunk);
            for (var was : LegacySmartMonumentV18.chunk(chunk).entrySet()) {
                BlockState is = now.get(was.getKey());
                if (is != null && SectorColour.TOXIC.all().contains(is.getBlock())) {
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        BlockPos beside = was.getKey().relative(side);
                        boolean here = new ChunkPos(beside).equals(chunk);
                        helper.assertTrue(!here || now.containsKey(beside) || SmartMonumentPalette.sectorAt(beside.getX(), beside.getY(), beside.getZ()) == 4, "Green shows outside at " + was.getKey());
                    }
                }
            }
        }
        helper.succeed();
    }

    private static ServerLevel smart(GameTestHelper helper) { return helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART); }
    private static void click(ServerLevel level, Player player, BlockPos pos) {
        level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }
    private static int flasks(Player player, int sample) { return player.getInventory().countItem(SmartSampleBlock.flask(sample)); }

    @GameTest(template = "test/empty", batch = "smart_labs_mission", timeoutTicks = 24000)
    public static void threeSamplesOpenTheCore(GameTestHelper helper) {
        var level = smart(helper);
        level.getDataStorage().set("smartcraft_labs", new SmartCircuits.Data());
        BlockPos synthesizer = SmartMonumentSectorFour.synthesizer(), cage = SmartMonumentSectorFour.cage(), mutants = SmartMonumentSectorFour.rack(2);
        var chunks = new HashSet<ChunkPos>();
        for (int i = 0; i < 3; i++) { chunks.add(new ChunkPos(SmartMonumentSectorFour.rack(i))); }
        for (BlockPos at : SmartMonumentSectorFour.specimens()) { chunks.add(new ChunkPos(at)); }
        chunks.add(new ChunkPos(synthesizer)); chunks.add(new ChunkPos(cage));
        for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, true); level.getChunk(chunk.x, chunk.z); SmartMonumentGeneration.generateChunk(level, chunk); }
        Player player = helper.makeMockPlayer();
        var pit = SmartMonumentSectorFour.circuits(new ChunkPos(SmartMonumentSectorFour.rack(0))).stream().filter(cell -> cell.off().is(ModBlocks.DARKGOCUM.get())).toList();
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos at : SmartMonumentSectorFour.specimens()) { helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)), "The mutants' room is not running yet"); }
        }).thenExecute(() -> {
            helper.assertTrue(pit.size() > 50, "The pit has Darkgocum by its sample: " + pit.size());
            helper.assertTrue(level.getBlockState(pit.get(0).pos()).is(ModBlocks.DARKGOCUM.get()), "The pit is full at first");
            click(level, player, synthesizer);
            helper.assertTrue(SmartLabs.CIRCUITS.state(level) == 0, "With no sample nothing happens");
            for (int i = 0; i < 3; i++) {
                BlockPos rack = SmartMonumentSectorFour.rack(i);
                helper.assertTrue(level.getBlockState(rack).is(ModBlocks.SMART_SAMPLE_RACK.get()) && level.getBlockState(rack).getValue(SmartSampleBlock.SAMPLE) == i, "Rack " + i + " is where it should be: " + level.getBlockState(rack));
                click(level, player, rack);
                click(level, player, rack);
                helper.assertTrue(flasks(player, i) == 1, "One flask each: " + flasks(player, i));
            }
            var keepers = level.getEntitiesOfClass(HeadCrawler.class, new AABB(mutants).inflate(20));
            helper.assertTrue(keepers.size() == 4 && keepers.stream().allMatch(SmartPrison::belongs), "Four keepers get out, found " + keepers.size());
            keepers.forEach(net.minecraft.world.entity.Entity::discard);
            for (int i = 0; i < 2; i++) { click(level, player, synthesizer); }
            helper.assertTrue(SmartLabs.CIRCUITS.state(level) == 0b011 && flasks(player, 0) + flasks(player, 1) == 0 && flasks(player, 2) == 1, "The synthesizer takes one at a time");
            helper.assertTrue(level.getBlockState(synthesizer).getValue(SmartSynthesizerBlock.FILLED) == 2, "Its tank shows two");
            click(level, player, SmartMonumentSectorFour.rack(0));
            helper.assertTrue(flasks(player, 0) == 0, "A delivered sample is not handed out again");
        }).thenExecuteAfter(120, () -> {
            for (var cell : pit) { helper.assertTrue(level.getBlockState(cell.pos()).getFluidState().isEmpty(), "The pit is dry at " + cell.pos() + ": " + level.getBlockState(cell.pos())); }
            helper.assertTrue(level.getBlockState(cage).is(ModBlocks.SMART_SEALED_BARS.get()), "Two samples do not open the core: " + level.getBlockState(cage));
            click(level, player, synthesizer);
        }).thenExecuteAfter(SmartLabs.CIRCUITS.delay + 100, () -> {
            helper.assertTrue(SmartLabs.CIRCUITS.state(level) == (SmartLabs.CIRCUITS.all() | SmartLabs.CIRCUITS.running()), "The three open the core");
            helper.assertTrue(level.isEmptyBlock(cage), "The cage is gone: " + level.getBlockState(cage));
            for (ChunkPos chunk : chunks) { level.setChunkForced(chunk.x, chunk.z, false); }
            level.getDataStorage().set("smartcraft_labs", new SmartCircuits.Data());
            level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        }).thenSucceed();
    }

    @GameTest(template = "test/empty", batch = "smart_labs_upgrade", timeoutTicks = 400)
    public static void emptySectorBecomesTheLaboratoriesAroundThePlayersWork(GameTestHelper helper) {
        var level = smart(helper);
        ChunkPos chunk = new ChunkPos(SmartMonument.CENTER.offset(-390, 0, 600));
        var old = LegacySmartMonumentV18.chunk(chunk);
        var plan = SmartMonument.blueprint(chunk);
        level.getChunk(chunk.x, chunk.z);
        var all = new HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        BlockPos inAir = old.keySet().stream().filter(pos -> !plan.containsKey(pos)).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !old.containsKey(pos) && plan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        for (BlockPos pos : new BlockPos[]{inAir, inWall}) { level.setBlock(pos, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16); }
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 18);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 18 chunk must be upgraded");
        int wrong = 0;
        for (BlockPos pos : all) {
            var is = level.getBlockState(pos);
            if (pos.equals(inAir) || pos.equals(inWall)) { helper.assertTrue(is.is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were"); continue; }
            var want = plan.get(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the laboratories");
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

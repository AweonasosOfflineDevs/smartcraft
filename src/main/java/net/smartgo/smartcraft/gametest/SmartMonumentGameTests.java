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
    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 20)
    public static void spinningCoreIsSolidAndCarriesWhatStandsOnIt(GameTestHelper helper) {
        var core = net.smartgo.smartcraft.dimension.SmartCore.class;
        double time = 1234;
        var c = net.smartgo.smartcraft.dimension.SmartCore.center();
        var axis = net.smartgo.smartcraft.dimension.SmartCore.axis();
        double half = net.smartgo.smartcraft.dimension.SmartCore.HALF;
        // A player-sized box sunk 0.5 blocks into the middle of the top face.
        var top = c.add(axis.x() * (half - 0.5), axis.y() * (half - 0.5), axis.z() * (half - 0.5));
        var box = new net.minecraft.world.phys.AABB(top.x - 0.3, top.y, top.z - 0.3, top.x + 0.3, top.y + 1.8, top.z + 0.3);
        var contact = net.smartgo.smartcraft.dimension.SmartCore.contact(box, time);
        helper.assertTrue(contact != null && contact.floor() && contact.push().y > 0 && contact.push().x == 0,
                core.getSimpleName() + " top face must be a floor that pushes straight up");
        var freed = box.move(contact.push());
        helper.assertTrue(net.smartgo.smartcraft.dimension.SmartCore.contact(freed, time) == null
                        && net.smartgo.smartcraft.dimension.SmartCore.touching(freed, time),
                "After the push the player must rest on the surface, not inside it");
        helper.assertTrue(net.smartgo.smartcraft.dimension.SmartCore.contact(box.move(0, 400, 0), time) == null,
                "Far from the cube there is no collision");
        var carried = net.smartgo.smartcraft.dimension.SmartCore.carry(top.add(40, 0, 0));
        helper.assertTrue(Math.abs(carried.distanceTo(c) - top.add(40, 0, 0).distanceTo(c)) < 1.0E-3
                        && carried.distanceTo(top.add(40, 0, 0)) > 0.01,
                "Riding the spin moves a standing player around the axis without changing their distance");
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 20)
    public static void ringIsAncientMasonryWithWidePipeLights(GameTestHelper helper) {
        int x = SmartMonument.CENTER.getX() + SmartMonument.RADIUS - 8, z = SmartMonument.CENTER.getZ() + 40;
        var edge = SmartMonument.blueprint(new ChunkPos(new BlockPos(x, 0, z)));
        helper.assertTrue(edge.values().stream().anyMatch(s -> s.is(ModBlocks.SMART_ANCIENT_BRICKS.get())), "The ring is built from Smart ancient bricks");
        helper.assertTrue(edge.values().stream().anyMatch(s -> s.is(ModBlocks.SMART_STONE.get())), "Dark joints outline the giant blocks");
        helper.assertTrue(edge.values().stream().filter(s -> s.is(ModBlocks.SMART_PIPE.get())).count() > 200, "Wall light bands are wide merged pipes");
        helper.assertTrue(edge.values().stream().noneMatch(s -> s.is(Blocks.DEEPSLATE_BRICKS) || s.is(Blocks.DEEPSLATE_TILES) || s.is(Blocks.POLISHED_DEEPSLATE)),
                "No vanilla deepslate masonry is left in the ring");
        // Tower 0 stands on the boundary between the first two sectors, 22.5 degrees off the bridges: square, 72 blocks
        // across on the footprint grid (centred on the pixel at (660, 276) from the ring's centre), with a hollow stairwell.
        int tx = SmartMonument.CENTER.getX() + 660, tz = SmartMonument.CENTER.getZ() + 276;
        int floor = SmartMonument.CENTER.getY() + (int) Math.floor(660 * 0.16);
        var tower = SmartMonument.blueprint(new ChunkPos(new BlockPos(tx, 0, tz)));
        var face = SmartMonument.blueprint(new ChunkPos(new BlockPos(tx + 35, 0, tz)));
        helper.assertTrue(face.containsKey(new BlockPos(tx + 35, floor + 45, tz)), "Tower base reaches 35 blocks from its axis");
        helper.assertTrue(!tower.containsKey(new BlockPos(tx, floor + 45, tz)), "Tower stairwell is hollow");
        helper.succeed();
    }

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
        helper.assertTrue(SmartMonument.highAltitude(below) == 0 && SmartMonument.highAltitude(above) == 1,
                "Ground haze must stay below the clouds and clear above them, where the real ring is explored");
        var east = SmartMonument.blueprint(new ChunkPos(new BlockPos(SmartMonument.CENTER.getX() + SmartMonument.RADIUS - 80,
                0, SmartMonument.CENTER.getZ() + 8)));
        helper.assertTrue(east.keySet().stream().anyMatch(pos -> pos.getX() == SmartMonument.CENTER.getX() + SmartMonument.RADIUS - 80),
                "The ring band must be monumental: masonry 80 blocks inward from its outer face");
        // Two-level hollow band: roof, upper hall, middle floor, lower hall, floor, deep keel.
        // On the west side, between the bridge at 180 degrees and the tower at 157.5 (clear of the hangar sector's rooms).
        int hallX = SmartMonument.CENTER.getX() - 720, hallZ = SmartMonument.CENTER.getZ() + 60;
        int deck = SmartMonument.CENTER.getY() + (int) Math.floor(-720 * 0.16);
        var hallChunk = SmartMonument.blueprint(new ChunkPos(new BlockPos(hallX, 0, hallZ)));
        helper.assertTrue(hallChunk.containsKey(new BlockPos(hallX, deck, hallZ))
                        && hallChunk.containsKey(new BlockPos(hallX, deck - 46, hallZ))
                        && hallChunk.containsKey(new BlockPos(hallX, deck - 92, hallZ))
                        && hallChunk.containsKey(new BlockPos(hallX, deck - 160, hallZ)),
                "The band keeps a walkable roof, a middle floor, a lower floor and a deep keel");
        for (int dy = -43; dy <= -4; dy++) {
            helper.assertTrue(!hallChunk.containsKey(new BlockPos(hallX, deck + dy, hallZ)), "The upper hall must be hollow and 40 blocks high");
        }
        for (int dy = -89; dy <= -50; dy++) {
            helper.assertTrue(!hallChunk.containsKey(new BlockPos(hallX, deck + dy, hallZ)), "The lower hall must be hollow and 40 blocks high");
        }
        for (int height = 1000; height <= 1100; height += 10) {
            var transition = new net.minecraft.world.phys.Vec3(SmartMonument.CENTER.getX(), height, SmartMonument.CENTER.getZ());
            helper.assertTrue(SmartMonument.cloudStrength(transition) > 0.99F,
                    "The entire image/detail handoff must happen inside opaque clouds");
        }
        helper.assertTrue(SmartMonument.cloudStrength(new net.minecraft.world.phys.Vec3(0,1050,0)) > 0.99F,
                "Ascending from the arrival point must also pass through the dense cloud layer");
        helper.assertTrue(plan.size() > 15000, "Landscape monument must be a substantial explorable structure");
        helper.assertTrue(plan.get(SmartMonument.CORE_MARKER).is(ModBlocks.SMART_RESONATOR.get()), "World and distant core must share one marker position");
        long lit = plan.values().stream().filter(state -> state.is(ModBlocks.SMART_RESONATOR.get()) || state.is(ModBlocks.SMART_PIPE.get())).count();
        helper.assertTrue(lit > 500, "Ring silhouette must include its crimson illuminated seams");
        ChunkPos chunk = new ChunkPos(SmartMonument.CORE_MARKER);
        level.getChunk(chunk.x, chunk.z);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        BlockPos adjacent = new BlockPos(chunk.getMinBlockX() - 1, SmartMonument.CORE_MARKER.getY(), SmartMonument.CORE_MARKER.getZ());
        var adjacentBefore = level.getBlockState(adjacent);
        level.setBlock(adjacent, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        BlockPos container = SmartMonument.CORE_MARKER.east(4);
        level.setBlock(container, Blocks.CHEST.defaultBlockState(), 3);
        // A world built while the ring stood lower (versions 7-10) still has it 400 blocks below.
        BlockPos oldMarker = SmartMonument.CORE_MARKER.below(400);
        var oldBefore = level.getBlockState(oldMarker);
        level.setBlock(oldMarker, ModBlocks.SMART_RESONATOR.get().defaultBlockState(), 3);
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "Loaded monument chunk must generate");
        helper.assertTrue(level.isEmptyBlock(oldMarker), "Raising the ring must clear the old ring where it stood");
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
        level.setBlock(oldMarker, oldBefore, 3);
        level.setBlock(adjacent, adjacentBefore, 3);
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 100)
    public static void hangarSectorHasItsRoomsAndTheGrandStair(GameTestHelper helper) {
        var c = SmartMonument.CENTER;
        // The grand stair from the arena's bridge: one block down per block outwards, from y 108 above the centre at x 676.
        var stairChunk = SmartMonument.blueprint(new ChunkPos(new BlockPos(c.getX() + 690, 0, c.getZ())));
        var step = stairChunk.get(new BlockPos(c.getX() + 690, c.getY() + 94, c.getZ()));
        helper.assertTrue(step != null && step.is(ModBlocks.SMART_POLISHED_STONE_STAIRS.get()), "The grand stair leads down into the Great Hangar");
        helper.assertTrue(!stairChunk.containsKey(new BlockPos(c.getX() + 690, c.getY() + 96, c.getZ())), "The deck is open above the stair");
        // The distribution core's glass column of Smart water, in the lower hall.
        var coreChunk = SmartMonument.blueprint(new ChunkPos(new BlockPos(c.getX() + 717, 0, c.getZ() + 60)));
        helper.assertTrue(coreChunk.values().stream().anyMatch(state -> state.is(ModBlocks.SMART_WATER.get())), "The distribution core holds Smart water");
        // The gate to the sky in the outer wall of the Great Hangar.
        // Across the outer wall at mid height of the gate, from inside the hall to beyond the face, nothing is left.
        int gateZ = c.getZ() - 30;
        for (int x = 752; x <= 769; x++) {
            var gateChunk = SmartMonument.blueprint(new ChunkPos(new BlockPos(c.getX() + x, 0, gateZ)));
            int gateY = c.getY() + (int) Math.floor(x * 0.16) - 43 + 20;
            helper.assertTrue(!gateChunk.containsKey(new BlockPos(c.getX() + x, gateY, gateZ)), "The Great Hangar opens to the sky through its outer wall");
        }
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 200)
    public static void centralArenaIsOpenDecoratedAndUpgradesOldPlatform(GameTestHelper helper) {
        BlockPos core = SmartMonument.CORE_MARKER;
        var plan = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        ChunkPos middle = new ChunkPos(core);
        for (int cx = middle.x - 6; cx <= middle.x + 6; cx++) {
            for (int cz = middle.z - 6; cz <= middle.z + 6; cz++) { plan.putAll(SmartMonument.blueprint(new ChunkPos(cx, cz))); }
        }
        helper.assertTrue(plan.get(core).is(ModBlocks.SMART_RESONATOR.get()), "The summoning mark keeps its central resonator");
        for (int dy = 1; dy <= 6; dy++) { helper.assertTrue(!plan.containsKey(core.above(dy)), "Nothing may stand in the centre of the arena"); }
        for (int x = -37; x <= 37; x++) {
            for (int z = -37; z <= 37; z++) {
                double r = Math.sqrt(x * x + z * z);
                if (r < 8 || r > 37) { continue; }
                helper.assertTrue(plan.containsKey(core.offset(x, 0, z)), "The main arena floor must have no holes");
                for (int dy = 1; dy <= 4; dy++) {
                    helper.assertTrue(!plan.containsKey(core.offset(x, dy, z)), "The main arena must stay clear of obstacles");
                }
            }
        }
        long banners = plan.values().stream().filter(state -> state.is(net.minecraft.tags.BlockTags.BANNERS)).count();
        helper.assertTrue(banners >= 16, "Buttresses and arches carry banners");
        long chains = plan.values().stream().filter(state -> state.is(Blocks.CHAIN)).count();
        helper.assertTrue(chains > 0, "Ruins carry hanging chains");
        // A world saved by version 11 still has the old plain platform with its raised centre.
        // The monument is only ever built in the Smart dimension.
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        level.getChunk(middle.x, middle.z);
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 11);
        tag.putLongArray("Chunks", new long[]{middle.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        var raised = core.above(2);
        var raisedBefore = level.getBlockState(raised);
        level.setBlock(raised, ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState(), 3);
        level.setBlock(core.east(2), ModBlocks.SMART_RESONATOR.get().defaultBlockState(), 3);
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, middle), "A version 11 chunk must be upgraded");
        helper.assertTrue(level.isEmptyBlock(raised), "The old raised centre must be cleared for the arena");
        helper.assertTrue(level.getBlockState(core.east(2)).is(ModBlocks.SMART_PIPE.get()), "The summoning symbol replaces the old floor");
        level.setBlock(raised, raisedBefore, 3);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
        helper.succeed();
    }
}

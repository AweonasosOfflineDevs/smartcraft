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
        helper.assertTrue(tower.get(new BlockPos(tx, floor + 36, tz)) != null && !tower.containsKey(new BlockPos(tx + 6, floor + 40, tz + 7)), "The tower's stairs wind around a solid column in an open well");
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
        // On the northeast side, between the seventh tower and the bridge at 315 degrees: a sector that has no rooms yet.
        int hallX = SmartMonument.CENTER.getX() + 378, hallZ = SmartMonument.CENTER.getZ() - 612;
        int deck = SmartMonument.CENTER.getY() + (int) Math.floor(378 * 0.16);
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

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 400)
    public static void hangarSectorCanBeWalkedFromTheArenaToEveryRoom(GameTestHelper helper) {
        RingWalk ring = new RingWalk(610, 800, 0, 135, -345, 345);
        ring.walkFrom(620, 68, 0);   // on the bridge from the arena
        Object[][] places = {
                {"deployment gallery", 698, 97, 0}, {"Great Hangar", 720, 62, 0}, {"launch platform", 785, 62, 0}, {"north catwalk", 678, 79, -60}, {"south catwalk", 678, 79, 60},
                {"north lower hall", 720, 16, -60}, {"core walk", 720, 16, -28}, {"workshops", 720, 16, 60}};
        for (Object[] place : places) { helper.assertTrue(ring.reachedNear((int) place[1], (int) place[2], (int) place[3], 4), "Not reachable on foot from the bridge: " + place[0]); }
        // Every room of both halls, and the neighbouring sectors behind both towers: most of the floor can be walked on.
        Object[][] rooms = {
                {"meeting room", 676, 707, 62, -118, -99}, {"flight control", 676, 707, 79, -118, -99}, {"mess", 732, 763, 62, -118, -99}, {"dormitory", 732, 763, 79, -118, -99},
                {"auxiliary hangar", 676, 707, 62, 98, 117}, {"armoury", 732, 763, 62, 98, 117}, {"upper armoury", 732, 763, 79, 98, 117},
                {"north gallery", 652, 763, 62, -144, -121}, {"south gallery", 652, 763, 62, 120, 143}, {"customs", 652, 739, 62, -216, -147}, {"commander's chamber", 652, 739, 62, 146, 215},
                {"north vestibule", 628, 739, 62, -240, -219}, {"south vestibule", 628, 739, 62, 218, 239}, {"tanks", 676, 763, 16, -96, -35}, {"workshops", 676, 763, 16, 34, 95},
                {"core", 676, 763, 16, -32, 31}, {"pumps", 676, 763, 16, -118, -99}, {"foundry", 676, 763, 16, 98, 117}, {"stores and loading", 652, 739, 16, -216, -147},
                {"waste and shelter", 652, 739, 16, 146, 215}, {"north lower vestibule", 628, 739, 16, -240, -219}, {"south lower vestibule", 628, 739, 16, 218, 239}};
        for (Object[] r : rooms) {
            int stand = 0, reached = 0;
            for (int x = (int) r[1]; x <= (int) r[2]; x++) {
                for (int z = (int) r[4]; z <= (int) r[5]; z++) {
                    if (!ring.stand(x, (int) r[3], z)) { continue; }
                    stand++;
                    if (ring.reached(x, (int) r[3], z)) { reached++; }
                }
            }
            helper.assertTrue(stand > 100 && reached > stand * 0.8, "Room not open to walkers: " + r[0] + " " + reached + "/" + stand);
        }
        for (int side = -1; side <= 1; side += 2) {
            int up = side > 0 ? 62 : 55;   // the plant, on level floors, to the south; the north sector still follows the tilt
            helper.assertTrue(ring.reachedNear(618, up, side * 335, 6) && ring.reachedNear(618, up - 46, side * 335, 6), "The tower must lead on to the next sector, on both halls: side " + side);
        }
        // The gate to the sky is open right through the outer wall.
        for (int x = 756; x <= 772; x++) { helper.assertTrue(ring.air(x, 68, 0) && ring.air(x, 68, 15), "The Great Hangar opens to the sky through its outer wall"); }
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 400)
    public static void everyTowerJoinsItsTwoSectorsAndAllItsFloors(GameTestHelper helper) {
        for (int index = 0; index < 8; index++) {
            double angle = Math.toRadians(22.5 + index * 45);
            int cx = (int) Math.round(720 * Math.cos(angle) / 24 - 0.5) * 24 + 12, cz = (int) Math.round(720 * Math.sin(angle) / 24 - 0.5) * 24 + 12;
            if (SmartMonument.blueprint(new ChunkPos(new BlockPos(SmartMonument.CENTER.getX() + cx, 0, SmartMonument.CENTER.getZ() + cz))).isEmpty()) { helper.fail("No tower at " + cx + "," + cz); }
            int deck = (int) Math.floor(cx * 0.16), height = 136 + index % 2 * 24;
            RingWalk ring = new RingWalk(cx - 62, cx + 62, deck - 100, deck + height + 6, cz - 62, cz + 62);
            ring.walkFrom(cx + 20, deck + 4, cz + 4);
            int[] floors = {-89, -43, 1, 28, 56, height - 38, height + 1};
            for (int dy : floors) {
                helper.assertTrue(ring.reachedOnLevel(deck + dy, cx, cz, 34) > 60, "Tower " + index + ": the floor at " + dy + " cannot be reached on foot");
            }
            for (int level : new int[]{-89, -43}) {
                int before = 0, after = 0;
                for (int x = cx - 60; x <= cx + 60; x++) {
                    for (int z = cz - 60; z <= cz + 60; z++) {
                        double off = Math.IEEEremainder(Math.atan2(z, x) - angle, Math.PI * 2) * 720;
                        if (Math.abs(off) < 46) { continue; }
                        for (int dy = -9; dy <= 9; dy++) { if (ring.reached(x, deck + level + dy, z)) { if (off < 0) { before++; } else { after++; } } }
                    }
                }
                helper.assertTrue(before > 100 && after > 100, "Tower " + index + " must open onto both sectors at " + level + ": " + before + " / " + after);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test/empty", batch = "smart_monument", timeoutTicks = 400)
    public static void tiltedHangarIsRebuiltAroundThePlayersWork(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        // A chunk where the old hangar had furniture with a block entity and the new one places a container.
        ChunkPos chunk = null;
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> old = null, plan = null;
        BlockPos furniture = null, container = null;
        ChunkPos from = new ChunkPos(SmartMonument.CENTER.offset(676, 0, -216)), to = new ChunkPos(SmartMonument.CENTER.offset(739, 0, 216));
        for (int x = from.x; x <= to.x && chunk == null; x++) {
            for (int z = from.z; z <= to.z && chunk == null; z++) {
                var at = new ChunkPos(x, z);
                var before = net.smartgo.smartcraft.worldgen.LegacySmartMonumentV14.chunk(at);
                var after = SmartMonument.blueprint(at);
                furniture = before.entrySet().stream().filter(e -> (e.getValue().is(Blocks.FURNACE) || e.getValue().is(Blocks.LECTERN)) && after.get(e.getKey()) != e.getValue()).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
                container = after.entrySet().stream().filter(e -> e.getValue().is(Blocks.CHEST) && !before.containsKey(e.getKey())).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
                if (container == null) { container = after.entrySet().stream().filter(e -> e.getValue().is(Blocks.BARREL) && !before.containsKey(e.getKey())).map(java.util.Map.Entry::getKey).findFirst().orElse(null); }
                if (furniture != null && container != null) { chunk = at; old = before; plan = after; }
            }
        }
        helper.assertTrue(chunk != null, "No chunk shows both the old furniture and the new containers");
        level.getChunk(chunk.x, chunk.z);
        var all = new java.util.HashSet<>(old.keySet());
        all.addAll(plan.keySet());
        for (BlockPos pos : all) { level.setBlock(pos, old.getOrDefault(pos, Blocks.AIR.defaultBlockState()), 2 | 16); }
        // The player's work: a block of theirs where the new hangar wants air, and one where it wants a wall.
        final var newPlan = plan; final var oldPlan = old;
        BlockPos inAir = old.keySet().stream().filter(pos -> !newPlan.containsKey(pos) && level.getBlockEntity(pos) == null).findFirst().orElseThrow();
        BlockPos inWall = plan.keySet().stream().filter(pos -> !oldPlan.containsKey(pos) && newPlan.get(pos).is(ModBlocks.SMART_POLISHED_STONE.get())).findFirst().orElseThrow();
        level.setBlock(inAir, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, Blocks.GOLD_BLOCK.defaultBlockState(), 2 | 16);
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 14);
        tag.putLongArray("Chunks", new long[]{chunk.toLong()});
        level.getDataStorage().set("smartcraft_monument", SmartMonumentGeneration.Data.load(tag));
        helper.assertTrue(SmartMonumentGeneration.generateChunk(level, chunk), "A version 14 chunk must be upgraded");
        helper.assertTrue(level.getBlockState(inAir).is(Blocks.GOLD_BLOCK) && level.getBlockState(inWall).is(Blocks.GOLD_BLOCK), "The player's blocks stay where they were");
        int wrong = 0;
        BlockPos sample = null;
        for (BlockPos pos : all) {
            if (pos.equals(inAir) || pos.equals(inWall)) { continue; }
            var want = plan.get(pos);
            var is = level.getBlockState(pos);
            if (want == null ? !is.isAir() : !is.is(want.getBlock())) { wrong++; sample = pos; }
        }
        helper.assertTrue(wrong == 0, wrong + " blocks differ from the new hangar, e.g. " + (sample == null ? "" : level.getBlockState(sample) + " instead of " + plan.get(sample)));
        helper.assertTrue(level.getBlockEntity(container) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity, "The new container is in place");
        helper.assertTrue(level.getServer().getLootData().getLootTable(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "chests/monumento_tesoro")) != net.minecraft.world.level.storage.loot.LootTable.EMPTY
                && level.getServer().getLootData().getLootTable(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "chests/monumento_suministros")) != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "The monument's loot tables load");
        var chest = container;
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2 | 16);
        SmartMonument.fill(level, chest, Blocks.CHEST.defaultBlockState());
        var loot = (net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) level.getBlockEntity(chest);
        loot.unpackLootTable(null);
        helper.assertTrue(!loot.isEmpty(), "Treasure chests hold something");
        loot.clearContent();
        level.setBlock(chest, plan.get(chest), 2 | 16);
        level.setBlock(inAir, Blocks.AIR.defaultBlockState(), 2 | 16);
        level.setBlock(inWall, plan.get(inWall), 2 | 16);
        level.getDataStorage().set("smartcraft_monument", new SmartMonumentGeneration.Data());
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

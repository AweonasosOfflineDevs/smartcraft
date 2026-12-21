package net.smartgo.smartcraft.gametest;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.*;
import net.smartgo.smartcraft.worldgen.*;

@GameTestHolder("smartcraft_decoration")
@PrefixGameTestTemplate(false)
public final class SmartMonumentalTowerGameTests {
    @GameTest(template = "test/ritual_empty", timeoutTicks = 2400)
    public static void naturalTowerChunksConfigureLootAndEnemiesOnce(GameTestHelper helper) throws Exception {
        var level = helper.getLevel().getServer().getLevel(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART);
        var eligible = SmartFracturedIslands.class.getDeclaredMethod("eligible", net.minecraft.world.level.WorldGenLevel.class, SmartFracturedIslands.Island.class);
        eligible.setAccessible(true);
        for (int gx = 256; gx < 320; gx++) for (int gz = 256; gz < 320; gz++) {
            for (var island : SmartFracturedIslands.islands(level.getSeed(), gx, gz)) {
                if (!SmartMonumentalTower.isSelected(island) || !(boolean) eligible.invoke(null, level, island)) { continue; }
                var tower = SmartMonumentalTower.plan(island);
                var blueprint = SmartFracturedIslands.blueprint(island);
                if (!blueprint.getOrDefault(tower.chests().get(0).pos(), Blocks.AIR.defaultBlockState()).is(Blocks.CHEST)) { continue; }
                var chunks = new HashSet<net.minecraft.world.level.ChunkPos>();
                for (var pos : blueprint.keySet()) { chunks.add(new net.minecraft.world.level.ChunkPos(pos)); }
                boolean fresh = true;
                for (var pos : chunks) { fresh &= !level.hasChunk(pos.x, pos.z) && level.getChunkSource().chunkMap.read(pos).join().isEmpty(); }
                if (!fresh) { continue; }
                for (var pos : chunks) { level.getChunk(pos.x, pos.z); }
                for (var chest : tower.chests()) {
                    var entity = level.getBlockEntity(chest.pos());
                    helper.assertTrue(entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                                    && entity.saveWithoutMetadata().getString("LootTable").equals(chest.table().toString()),
                            "Natural protochunk generation must retain chest loot: " + chest.pos());
                }
                for (var point : tower.encounters()) {
                    var entity = level.getBlockEntity(point.pos());
                    helper.assertTrue(entity instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity
                                    && entity.saveWithoutMetadata().getShort("SpawnRange") == 1,
                            "Natural protochunk generation must retain bounded encounter settings: " + point.pos());
                }
                helper.succeed(); return;
            }
        }
        throw new IllegalStateException("No unexplored eligible tower island found for verification");
    }

    private static SmartFracturedIslands.Island island(int variant) {
        return new SmartFracturedIslands.Island(new BlockPos(0, 150, 0), 18 + variant % 3, 14, 0, 7, true, true, variant * 13L);
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void everyTowerFloorAndChestHasASurvivalRoute(GameTestHelper helper) {
        for (int variant = 1; variant <= 8; variant++) {
            var island = island(variant);
            var tower = SmartMonumentalTower.plan(island);
            helper.assertTrue(tower.floors().size() >= 4 && tower.floors().size() <= 5 && tower.height() >= 28 && tower.height() <= 42,
                    "Fortress must have four or five floors and the requested height");
            helper.assertTrue(tower.halfWidth() * 2 + 1 >= 19 && tower.halfWidth() * 2 + 1 <= 25, "Fortress footprint must fit the specification");
            var reached = reachable(tower.blocks(), island.center().above(5));
            for (int floor : tower.floors()) {
                helper.assertTrue(reached.stream().anyMatch(p -> p.getY() == floor + 1), "Each floor needs a continuous survival route: variant=" + variant + ", floor=" + floor);
            }
            for (var chest : tower.chests()) {
                boolean accessible = false;
                for (var side : Direction.Plane.HORIZONTAL) { accessible |= reached.contains(chest.pos().relative(side)); }
                helper.assertTrue(accessible, "Chest must be reachable without flight: variant=" + variant + ", pos=" + chest.pos());
                helper.assertTrue(!tower.blocks().containsKey(chest.pos().above()), "Chest lid must remain clear");
            }
            helper.assertTrue(tower.blocks().size() < 12000, "Rare tower plans must stay bounded");
        }
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void towerMergesOnlyIntoSupportedEmptyIslands(GameTestHelper helper) {
        var island = island(2);
        var plan = SmartFracturedIslands.blueprint(island);
        var tower = SmartMonumentalTower.plan(island);
        for (var point : tower.encounters()) {
            helper.assertTrue(plan.get(point.pos()).is(Blocks.SPAWNER), "A selected large island must contain the encounter markers");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                var floor = plan.get(point.pos().offset(dx, -1, dz));
                helper.assertTrue(floor != null && SmartFracturedIslands.isUpperSurface(floor), "Spawner range must lie over a solid platform");
            }
        }
        var occupied = new LinkedHashMap<>(plan);
        helper.assertTrue(!SmartMonumentalTower.mergeIntoIsland(occupied, island) && occupied.equals(plan), "Occupied courts must be rejected without partial writes");
        var small = new SmartFracturedIslands.Island(new BlockPos(0, 150, 0), 10, 8, 0, 7, true, true, 26);
        helper.assertTrue(!SmartMonumentalTower.isSelected(small), "Normal small islands must not receive a fortress");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 400)
    public static void towerChestsAndSpawnersRetainConfiguredData(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(2048, 160, 2048));
        var island = new SmartFracturedIslands.Island(center, 20, 14, 0, 7, true, true, 26);
        var tower = SmartMonumentalTower.plan(island);
        for (var entry : SmartFracturedIslands.blueprint(island).entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue(), 2);
            if (entry.getValue().is(Blocks.CHEST) || entry.getValue().is(Blocks.SPAWNER)) {
                SmartMonumentalTower.initialize(level, entry.getKey(), island);
            }
        }
        for (var chest : tower.chests()) {
            var data = level.getBlockEntity(chest.pos()).saveWithoutMetadata();
            helper.assertTrue(data.getString("LootTable").equals(chest.table().toString()), "Chest must serialize its configurable loot table");
            helper.assertTrue(level.getServer().getLootData().getLootTable(chest.table()) != net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                    "Referenced loot table must actually exist");
        }
        for (var point : tower.encounters()) {
            var data = level.getBlockEntity(point.pos()).saveWithoutMetadata();
            helper.assertTrue(data.getShort("SpawnRange") == 1 && data.getShort("SpawnCount") == point.count()
                            && data.getShort("MaxNearbyEntities") == point.maximum(), "Encounter must retain safe bounded spawn settings");
            helper.assertTrue(data.getCompound("SpawnData").getCompound("entity").getString("id")
                    .equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(point.type()).toString()), "Spawner entity must be registered");
            // The codec omits 0-15 limits because they are defaults, while retaining the optional rules object.
            var spawn = net.minecraft.world.level.SpawnData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, data.getCompound("SpawnData"))
                    .result().orElseThrow();
            helper.assertTrue(spawn.getCustomSpawnRules().isPresent()
                            && spawn.getCustomSpawnRules().get().blockLightLimit().contains(new net.minecraft.util.InclusiveRange<>(0, 15)),
                    "Decorative light must not disable tower encounters");
        }
        helper.succeed();
    }

    private static Set<BlockPos> reachable(Map<BlockPos, BlockState> plan, BlockPos start) {
        var seen = new HashSet<BlockPos>(); var queue = new ArrayDeque<BlockPos>();
        if (!standable(plan, start)) { return seen; }
        seen.add(start); queue.add(start);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            for (var side : Direction.Plane.HORIZONTAL) for (int dy : new int[] {0, 1, -1}) {
                var next = pos.relative(side).above(dy);
                if (Math.abs(next.getX()) > 32 || Math.abs(next.getZ()) > 32 || seen.contains(next)) { continue; }
                if (dy == 1 && plan.containsKey(pos.above(2))) { continue; }
                if (standable(plan, next)) { seen.add(next); queue.addLast(next); }
            }
        }
        return seen;
    }
    private static boolean standable(Map<BlockPos, BlockState> plan, BlockPos feet) {
        if (plan.containsKey(feet) || plan.containsKey(feet.above())) { return false; }
        var floor = plan.get(feet.below());
        return floor != null && (SmartFracturedIslands.isUpperSurface(floor) || floor.getBlock() instanceof StairBlock || floor.getBlock() instanceof SlabBlock);
    }
}

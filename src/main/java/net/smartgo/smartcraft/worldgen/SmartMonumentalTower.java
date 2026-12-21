package net.smartgo.smartcraft.worldgen;

import com.google.common.cache.Cache;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

/** Rare explorable island fortress. Plans are immutable, bounded and sliced by the island generator. */
public final class SmartMonumentalTower {
    public static final ResourceLocation COMMON = loot("fractured_tower_common");
    public static final ResourceLocation IMPROVED = loot("fractured_tower_improved");
    public static final ResourceLocation REWARD = loot("fractured_tower_reward");
    public record Chest(BlockPos pos, ResourceLocation table) {}
    public record Encounter(BlockPos pos, EntityType<?> type, int count, int maximum) {}
    public record Plan(Map<BlockPos, BlockState> blocks, List<Chest> chests, List<Encounter> encounters,
                       List<Integer> floors, int height, int halfWidth) {}
    private static final Cache<SmartFracturedIslands.Island, Plan> PLANS = SmartWorldgenCache.bounded(16);
    private static ResourceLocation loot(String name) { return ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "chests/" + name); }

    public static boolean isSelected(SmartFracturedIslands.Island island) {
        return island.ruins() && island.radius() >= 18 && Math.floorMod(island.seed(), 13) == 0;
    }
    public static Plan plan(SmartFracturedIslands.Island island) {
        return SmartWorldgenCache.get(PLANS, island, () -> new Builder(island).build());
    }
    public static boolean mergeIntoIsland(Map<BlockPos, BlockState> target, SmartFracturedIslands.Island island) {
        Plan plan = plan(island);
        for (var entry : plan.blocks().entrySet()) {
            BlockPos pos = entry.getKey();
            var column = SmartFracturedIslands.column(island, pos.getX() - island.center().getX(), pos.getZ() - island.center().getZ());
            if (column == null) { return false; }
            var old = target.get(pos);
            // Only the original island crown/cornice may be integrated. Never overwrite another building.
            if (old != null && pos.getY() > island.center().getY() + 3) { return false; }
        }
        target.putAll(plan.blocks());
        return true;
    }

    /** Called only for newly placed chest/spawner blocks in the calling chunk; no entity-spawn queue. */
    public static void initialize(WorldGenLevel level, BlockPos pos, SmartFracturedIslands.Island island) {
        Plan plan = plan(island);
        for (Chest point : plan.chests()) {
            if (point.pos().equals(pos) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                chest.setLootTable(point.table(), island.seed() ^ pos.asLong());
            }
        }
        for (Encounter point : plan.encounters()) {
            if (!point.pos().equals(pos) || !(level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner)) { continue; }
            var data = new CompoundTag();
            data.putShort("Delay", (short) 200); data.putShort("MinSpawnDelay", (short) 400); data.putShort("MaxSpawnDelay", (short) 800);
            data.putShort("SpawnCount", (short) point.count()); data.putShort("MaxNearbyEntities", (short) point.maximum());
            data.putShort("RequiredPlayerRange", (short) 12); data.putShort("SpawnRange", (short) 1);
            var entity = new CompoundTag(); entity.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(point.type()).toString());
            var range = new CompoundTag(); range.putInt("min_inclusive", 0); range.putInt("max_inclusive", 15);
            var rules = new CompoundTag(); rules.put("block_light_limit", range.copy()); rules.put("sky_light_limit", range.copy());
            var spawn = new CompoundTag(); spawn.put("entity", entity); spawn.put("custom_spawn_rules", rules); data.put("SpawnData", spawn);
            // Null suppresses FULL-chunk update callbacks during protochunk generation.
            spawner.getSpawner().load(null, pos, data);
        }
    }

    private static final class Builder {
        final SmartFracturedIslands.Island island;
        final BlockPos origin;
        final int half, levels, height;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        final List<Chest> chests = new ArrayList<>();
        final List<Encounter> encounters = new ArrayList<>();
        Builder(SmartFracturedIslands.Island island) {
            this.island = island; origin = island.center().above(4);
            half = Math.max(9, Math.min(11, island.radius() - 9));
            levels = 4 + Math.floorMod(island.seed() / 13, 2);
            height = levels == 4 ? 29 + Math.floorMod(island.seed(), 3) : 37 + Math.floorMod(island.seed(), 3);
        }
        BlockPos pos(int x, int y, int z) { return origin.offset(x, y, z); }
        void put(int x, int y, int z, Block block) { state(x, y, z, block.defaultBlockState()); }
        void state(int x, int y, int z, BlockState state) { blocks.put(pos(x, y, z), state); }
        boolean inside(int x, int z) { return Math.abs(x) <= half && Math.abs(z) <= half && Math.abs(x) + Math.abs(z) <= half * 2 - 3; }
        boolean pad(int x, int z) { return Math.abs(Math.abs(x) - 3) <= 1 && Math.abs(Math.abs(z) - 3) <= 1; }
        boolean route(int x, int z) {
            return Math.abs(x) <= 1 || Math.abs(z) <= 1 || pad(x, z)
                    || Math.abs(x) >= half - 3 && Math.abs(x) <= half - 2
                    || Math.abs(z) >= half - 3 && Math.abs(z) <= half - 2;
        }
        Plan build() {
            foundations();
            var floors = new ArrayList<Integer>();
            for (int level = 0; level < levels; level++) {
                int y = level * 8;
                floors.add(origin.getY() + y);
                floor(level, y);
            }
            columns(); entrance(); rubble();
            for (int level = 0; level < levels - 1; level++) { stairs(level); }
            for (int level = 0; level < 4; level++) {
                int y = level * 8 + 1;
                int cx = level == 2 ? 3 : -3, cz = level == 1 || level == 2 ? -3 : 3;
                if (level != 1 || (island.seed() & 2) == 0) {
                    chest(cx, y, cz, level == 0 || level == 1 ? COMMON : level == 2 ? IMPROVED : REWARD);
                    if (level == 1) { alcove(y - 1); }
                }
                EntityType<?> type = level == 1 ? net.smartgo.smartcraft.entity.ModEntities.SMART_SKELETON.get()
                        : level == 3 ? net.smartgo.smartcraft.entity.ModEntities.SMART_CREEPER.get()
                        : net.smartgo.smartcraft.entity.ModEntities.SMART_ZOMBIE.get();
                put(3, y, 3, Blocks.SPAWNER);
                encounters.add(new Encounter(pos(3, y, 3), type, level == 1 ? 3 : level == 3 ? 1 : 2, level == 1 ? 4 : level == 3 ? 2 : 3));
            }
            if (levels == 5 && (island.seed() & 4) == 0) { chest(-3, 33, 3, REWARD); }
            for (int level = 0; level < levels - 1; level++) {
                int y = level * 8;
                for (int side : new int[] {-1, 1}) {
                    int x = side * (half - 3), z = half - 3;
                    put(x, y + 5, z + 2, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    put(x, y + 4, z + 2, Blocks.CHAIN);
                    state(x, y + 3, z + 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                }
            }
            // A handful of crystals on stable upper platforms, outside stairs and loot access.
            for (int side : new int[] {-1, 1}) {
                int y = (levels - 1) * 8;
                put(side * 3, y + 1, -3, ModBlocks.SMART_FRACTURED_CRYSTAL.get());
            }
            return new Plan(Collections.unmodifiableMap(blocks), List.copyOf(chests), List.copyOf(encounters), List.copyOf(floors), height, half);
        }
        void foundations() {
            for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
                if (!inside(x, z)) { continue; }
                var column = SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                for (int y = column.top() + 1 - 4; y < 0; y++) { put(x, y, z, ModBlocks.SMART_POLISHED_STONE.get()); }
            }
        }
        void floor(int level, int y) {
            for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
                if (!inside(x, z)) { continue; }
                if (level == 4 && (Math.abs(x) > half - 2 || Math.abs(z) > half - 2)) { continue; }
                double wear = SmartFracturedTerrain.unit(island.seed() + level * 71, x, z);
                if (level > 0 && !route(x, z) && wear < (level >= 2 ? 0.55 : 0.30)) { continue; }
                put(x, y, z, wear < 0.32 ? ModBlocks.SMART_POLISHED_STONE.get() : ModBlocks.SMART_ANCIENT_BRICKS.get());
                boolean edge = Math.abs(x) == half || Math.abs(z) == half;
                if (edge && level > 0 && wear > 0.46) { put(x, y + 1, z, ModBlocks.SMART_ANCIENT_WALL.get()); }
                if (edge && level == 0 && Math.abs(x) > 2 && wear > 0.5) {
                    put(x, y + 1, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    if (wear > 0.78) { state(x, y + 2, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState()); }
                }
            }
        }
        void columns() {
            int c = half - 3;
            for (int x : new int[] {-c, c}) for (int z : new int[] {-c, c}) {
                int top = height - 2 - Math.floorMod(x * 17 + z * 31 + island.seed(), 5);
                for (int y = 1; y <= top; y++) {
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        if (y > top - 2 && Math.abs(dx) + Math.abs(dz) == 2) { continue; }
                        Block block = dx == 0 && dz == 0 ? ModBlocks.SMART_PILLAR.get() : ModBlocks.SMART_ANCIENT_BRICKS.get();
                        if (dx == 0 && dz == -1 && y % 8 == 5) { block = ModBlocks.SMART_RUNE_BRICKS.get(); }
                        put(x + dx, y, z + dz, block);
                    }
                }
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > 3) { continue; }
                    state(x + dx, top + 1, z + dz, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                }
            }
            // Broken overhead beams stay connected to their own columns; no closed roof.
            int beamY = height - 4;
            for (int side : new int[] {-1, 1}) {
                int x = side * c;
                for (int z = -c; z <= -1; z++) {
                    if (z > -3 && side == 1) { break; }
                    put(x, beamY, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                }
            }
        }
        void entrance() {
            for (int step = 0; step < 4; step++) for (int x = -2; x <= 2; x++) {
                int z = -half - 3 + step, y = step - 3;
                var column = SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                for (int below = column.top() - 3; below < y; below++) { put(x, below, z, ModBlocks.SMART_POLISHED_STONE.get()); }
                state(x, y, z, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
            }
            for (int side : new int[] {-1, 1}) {
                for (int y = 1; y <= 5; y++) for (int dz = 0; dz <= 1; dz++) {
                    put(side * 3, y, -half + dz, y == 3 ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_ANCIENT_BRICKS.get());
                }
            }
            for (int x = -3; x <= 3; x++) {
                int top = 6 + (Math.abs(x) <= 1 ? 1 : 0);
                for (int z = -half; z <= -half + 1; z++) {
                    put(x, top, z, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    if (Math.abs(x) > 1) { put(x, top - 1, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                    state(x, top + 1, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                }
            }
        }
        void stairs(int level) {
            Rotation rotation = Rotation.values()[level % 4];
            int y0 = level * 8;
            // Side-access lower landing and an upper bridge to the central cross aisle.
            for (int x = -half + 2; x <= 0; x++) {
                for (int z : new int[] {-4, -3}) {
                    var p = origin.offset(new BlockPos(x, y0, z).rotate(rotation));
                    blocks.putIfAbsent(p, ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState());
                }
                for (int z : new int[] {3, 4}) {
                    var p = origin.offset(new BlockPos(x, y0 + 8, z).rotate(rotation));
                    blocks.putIfAbsent(p, ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState());
                }
            }
            for (int step = 1; step <= 8; step++) for (int w = 0; w < 2; w++) {
                var local = new BlockPos(-half + 2 + w, y0 + step, -5 + step).rotate(rotation);
                BlockPos p = origin.offset(local);
                // Remove only ceiling pieces above this flight; preserve the next landing.
                for (int head = 1; head <= 3; head++) { blocks.remove(p.above(head)); }
                blocks.put(p, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.SOUTH).rotate(rotation));
            }
        }
        void rubble() {
            for (int side : new int[] {-1, 1}) for (int z : new int[] {-4, -2, 2, 4}) {
                int x = side * (half + 1);
                if (SmartFracturedTerrain.unit(island.seed() + 391, x, z) < 0.25) { continue; }
                var column = SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                state(x, column.top() - 3, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
            }
        }
        void alcove(int floor) {
            for (int y = floor + 1; y <= floor + 2; y++) {
                for (int z = -4; z <= -2; z++) { put(-4, y, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                for (int x = -3; x <= -2; x++) { put(x, y, -4, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
            }
            for (int z = -4; z <= -2; z++) { state(-4, floor + 3, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState()); }
        }
        void chest(int x, int y, int z, ResourceLocation table) {
            put(x, y, z, Blocks.CHEST);
            chests.add(new Chest(pos(x, y, z), table));
        }
    }
}

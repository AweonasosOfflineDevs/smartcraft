package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.smartgo.smartcraft.block.ModBlocks;

/** Ruined masonry grows out of the same rock footprint, rather than resting on a separate floating pad. */
public final class SmartIslandArchitecture {
    public static void build(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island) {
        var random = RandomSource.create(island.seed() ^ 0x415243484954L);
        int radius = island.radius();
        // A layered cornice follows the chipped outline; broken parapets leave the views open.
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                var surface = SmartFracturedIslands.column(island, x, z);
                if (surface == null) { continue; }
                Direction outward = null;
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (SmartFracturedIslands.column(island, x + side.getStepX(), z + side.getStepZ()) == null) { outward = side; break; }
                }
                if (outward != null) {
                    for (int y = surface.top(); y <= 2; y++) { put(plan, island, x, y, z, ModBlocks.SMART_ANCIENT_BRICKS.get()); }
                    state(plan, island, x, 1, z, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, outward.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
                    if (Math.floorMod(x * 17 + z * 31 + island.seed(), 7) < 2) {
                        state(plan, island, x, 3, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                    if ((Math.abs(x) < 2 || Math.abs(z) < 2) && Math.floorMod(x + z, 3) == 0) {
                        put(plan, island, x, 1, z, ModBlocks.SMART_RUNE_BRICKS.get());
                    }
                }
            }
        }
        // Masonry ribs and unequal stone teeth around the central energy mechanism.
        for (int i = 0; i < 7; i++) {
            double angle = i * Math.PI * 2 / 7 + island.rotation() * Math.PI / 2;
            int x = (int) Math.round(Math.cos(angle) * radius * 0.52);
            int z = (int) Math.round(Math.sin(angle) * radius * 0.52);
            var surface = SmartFracturedIslands.column(island, x, z);
            if (surface == null) { continue; }
            int end = Math.max(3 - island.thickness(), surface.bottom() - 2 - random.nextInt(3));
            for (int y = end; y <= 0; y++) {
                put(plan, island, x, y, z, y == end + 1 && i % 3 == 0 ? ModBlocks.SMART_RUNE_BRICKS.get()
                        : i % 2 == 0 ? ModBlocks.SMART_POLISHED_STONE.get() : ModBlocks.SMART_FLOATING_STONE.get());
            }
        }
        if (island.ruins()) {
            int span = Math.max(2, Math.min(5, radius / 2 - 1));
            // A broad, incomplete court with supported blocks, not a flat roof across the whole island.
            for (int x = -span - 1; x <= span + 1; x++) {
                for (int z = -span - 1; z <= span + 1; z++) {
                    if (Math.hypot(x, z) > radius * 0.67 || x > 1 && z > 1 && random.nextFloat() < 0.25F) { continue; }
                    floor(plan, island, x, z);
                }
            }
            int style = Math.floorMod(island.seed(), 3);
            tower(plan, island, -span, -span, style == 1 ? 11 : 9);
            tower(plan, island, span, -span, style == 2 ? 5 : 8);
            if (radius >= 10 && style == 0) {
                tower(plan, island, span, span, 6);
                tower(plan, island, -span, span, 4);
            }
            if (style != 1) {
                for (int x = -span + 1; x < span; x++) {
                    if (style == 2 && x >= 0) { continue; }
                    int y = 9 + (int) Math.round(2 * (1 - Math.abs(x) / (double) span));
                    for (int dy = -1; dy <= 0; dy++) {
                        putRotated(plan, island, x, y + dy, -span, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    }
                }
                // Fill the springing of the arch into both towers.
                for (int x : new int[] {-span + 1, span - 1}) {
                    if (style == 2 && x >= 0) { continue; }
                    putRotated(plan, island, x, 8, -span, ModBlocks.SMART_ANCIENT_BRICKS.get());
                }
            }
        }
        // Crystals and small red growth cluster beside the court, never on unsupported caps.
        for (int i = 0; i < (radius >= 10 ? 14 : 8); i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = radius * (0.35 + random.nextDouble() * 0.38);
            int x = (int) Math.round(Math.cos(angle) * distance), z = (int) Math.round(Math.sin(angle) * distance);
            for (int y = 3; y >= -1; y--) {
                BlockPos below = island.center().offset(x, y, z), pos = below.above();
                BlockState support = plan.get(below);
                if (support == null || plan.containsKey(pos)) { continue; }
                if (SmartFracturedTerrain.isSurface(support) || support.is(ModBlocks.SMART_FLOATING_STONE.get()) || support.is(ModBlocks.SMART_ANCIENT_BRICKS.get())) {
                    plan.put(pos, (i % 3 == 0 && (SmartFracturedTerrain.isSurface(support) || support.is(ModBlocks.SMART_FLOATING_STONE.get()))
                            ? ModBlocks.SMART_CRIMSON_SPROUTS.get() : ModBlocks.SMART_CRYSTAL.get()).defaultBlockState());
                }
                break;
            }
        }
    }
    private static void floor(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int z) {
        var surface = SmartFracturedIslands.column(island, x, z);
        if (surface == null) { return; }
        for (int y = surface.top() + 1; y <= 3; y++) {
            put(plan, island, x, y, z, y == 3 ? ModBlocks.SMART_ANCIENT_BRICKS.get() : ModBlocks.SMART_POLISHED_STONE.get());
        }
    }
    private static void tower(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int z, int height) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int[] base = rotate(x + dx, z + dz, island.rotation());
                floor(plan, island, base[0], base[1]);
                // Solid bases and stepped broad capitals make the silhouette readable from below.
                putRotated(plan, island, x + dx, 4, z + dz, ModBlocks.SMART_POLISHED_STONE.get());
                stateRotated(plan, island, x + dx, height + 3, z + dz,
                        ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
            }
        }
        for (int y = 5; y <= height + 2; y++) {
            putRotated(plan, island, x, y, z, y == 6 || y == height + 1
                    ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_PILLAR.get());
            if (y < height + 1) {
                putRotated(plan, island, x - 1, y, z, ModBlocks.SMART_ANCIENT_WALL.get());
            }
        }
    }
    private static int[] rotate(int x, int z, int rotation) {
        return switch (rotation) { case 1 -> new int[] {-z, x}; case 2 -> new int[] {-x, -z};
            case 3 -> new int[] {z, -x}; default -> new int[] {x, z}; };
    }
    private static void putRotated(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int y, int z, Block block) {
        stateRotated(plan, island, x, y, z, block.defaultBlockState());
    }
    private static void stateRotated(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int y, int z, BlockState state) {
        int[] pos = rotate(x, z, island.rotation()); state(plan, island, pos[0], y, pos[1], state);
    }
    private static void put(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int y, int z, Block block) {
        state(plan, island, x, y, z, block.defaultBlockState());
    }
    private static void state(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int y, int z, BlockState state) {
        plan.put(island.center().offset(x, y, z), state);
    }
}

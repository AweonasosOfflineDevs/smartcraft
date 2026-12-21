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
                    for (int y = surface.top(); y <= 2; y++) {
                        state(plan, island, x, y, z, y == 2 ? SmartFracturedIslands.upperSurface(island, x, z)
                                : ModBlocks.SMART_ANCIENT_BRICKS.get().defaultBlockState());
                    }
                    state(plan, island, x, 1, z, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, outward.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
                    if (Math.floorMod(x * 17 + z * 31 + island.seed(), 7) < 2) {
                        state(plan, island, x, 3, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                    if ((Math.abs(x) < 2 || Math.abs(z) < 2) && Math.floorMod(x + z, 3) == 0) {
                        put(plan, island, x, 1, z, ModBlocks.SMART_RUNE_BRICKS.get());
                    }
                    // Broken projecting ledges give the rim two different silhouettes from above and below.
                    if (SmartFracturedTerrain.unit(island.seed() + 71, x, z) > 0.56) {
                        state(plan, island, x + outward.getStepX(), 1, z + outward.getStepZ(),
                                ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                    }
                    if (SmartFracturedTerrain.unit(island.seed() + 72, x, z) > 0.65) {
                        state(plan, island, x, surface.bottom() - 1, z,
                                ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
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
            random.nextInt(3); // Keep the upper ruin layout stable while shortening the underside ribs.
            int end = surface.bottom();
            for (int y = end; y <= 0; y++) {
                if (y >= surface.top()) { state(plan, island, x, y, z, SmartFracturedIslands.upperSurface(island, x, z)); }
                else { put(plan, island, x, y, z, y == end + 1 && i % 3 == 0 ? ModBlocks.SMART_RUNE_BRICKS.get()
                        : i % 2 == 0 ? ModBlocks.SMART_POLISHED_STONE.get() : ModBlocks.SMART_FLOATING_STONE.get()); }
            }
        }
        hangingMasonry(plan, island);
        boolean monumentalTower = SmartMonumentalTower.isSelected(island) && SmartMonumentalTower.mergeIntoIsland(plan, island);
        boolean brokenArch = !monumentalTower && island.ruins() && radius >= 13 && Math.floorMod(island.seed(), 4) == 0
                && SmartBrokenArch.onIsland(plan, island);
        if (island.ruins() && !brokenArch && !monumentalTower) {
            int span = Math.max(2, Math.min(5, radius / 2 - 1));
            // A broad, incomplete court with supported blocks, not a flat roof across the whole island.
            for (int x = -span - 1; x <= span + 1; x++) {
                for (int z = -span - 1; z <= span + 1; z++) {
                    if (Math.hypot(x, z) > radius * 0.67 || x > 1 && z > 1 && random.nextFloat() < 0.25F) { continue; }
                    floor(plan, island, x, z);
                }
            }
            int style = Math.floorMod(island.seed(), 3);
            tower(plan, island, -span, -span, style == 1 ? 12 : 10);
            tower(plan, island, span, -span, style == 2 ? 6 : 9);
            if (radius >= 10 && style == 0) {
                tower(plan, island, span, span, 6);
                tower(plan, island, -span, span, 4);
            }
            if (style != 1) {
                for (int x = -span + 1; x < span; x++) {
                    if (style == 2 && x >= 0) { continue; }
                    int y = 10 + (int) Math.round(3 * (1 - Math.abs(x) / (double) span));
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dy = -1; dy <= 0; dy++) {
                            putRotated(plan, island, x, y + dy, -span + dz, ModBlocks.SMART_ANCIENT_BRICKS.get());
                        }
                        stateRotated(plan, island, x, y - 2, -span + dz,
                                ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                    }
                }
                // Fill the springing of the arch into both towers.
                for (int x : new int[] {-span + 1, span - 1}) {
                    if (style == 2 && x >= 0) { continue; }
                    for (int y = 7; y <= 10; y++) {
                        putRotated(plan, island, x, y, -span, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    }
                }
            }
            // A second, shorter ruined arcade gives the court depth and an asymmetric skyline.
            if (radius >= 10) {
                tower(plan, island, -span, span, style == 1 ? 5 : 7);
                for (int t = -span + 1; t <= span - 2; t++) {
                    if (t > 0 && style != 0) { break; }
                    putRotated(plan, island, -span, 8, t, ModBlocks.SMART_ANCIENT_BRICKS.get());
                    stateRotated(plan, island, -span, 9, t, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                }
            }
            // Low, interrupted boundary walls and rubble leave the center open.
            for (int t = -span; t <= span; t++) {
                if (Math.floorMod(t + island.seed(), 4) == 0) { continue; }
                int[] p = rotate(t, span, island.rotation());
                floor(plan, island, p[0], p[1]);
                if (t % 3 == 0) {
                    putRotated(plan, island, t, 4, span, ModBlocks.SMART_ANCIENT_WALL.get());
                } else {
                    stateRotated(plan, island, t, 4, span, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                }
            }
        }
        // Crystals and small red growth cluster beside the court, never on unsupported caps.
        for (int i = 0; i < (radius >= 10 ? 8 : 4); i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = radius * (0.35 + random.nextDouble() * 0.38);
            int x = (int) Math.round(Math.cos(angle) * distance), z = (int) Math.round(Math.sin(angle) * distance);
            for (int y = 3; y >= -1; y--) {
                BlockPos below = island.center().offset(x, y, z), pos = below.above();
                BlockState support = plan.get(below);
                if (support == null || plan.containsKey(pos)) { continue; }
                if (SmartFracturedTerrain.isSurface(support) || support.is(ModBlocks.SMART_FLOATING_STONE.get()) || SmartFracturedIslands.isUpperSurface(support)) {
                    plan.put(pos, (i % 3 == 0 && (SmartFracturedTerrain.isSurface(support) || support.is(ModBlocks.SMART_FLOATING_STONE.get()) || SmartFracturedIslands.isUpperSurface(support))
                            ? ModBlocks.SMART_CRIMSON_SPROUTS.get() : ModBlocks.SMART_FRACTURED_CRYSTAL.get()).defaultBlockState());
                }
                break;
            }
        }
        hangingVines(plan, island);
    }
    private static void hangingVines(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island) {
        var roots = new java.util.ArrayList<BlockPos>();
        int radius = island.radius();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                double distance = Math.hypot(x, z);
                if (distance < radius * 0.6 || distance > radius * 0.9) { continue; }
                var column = SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                BlockPos support = island.center().offset(x, column.bottom(), z);
                var state = plan.get(support);
                if (state != null && state.is(ModBlocks.SMART_FLOATING_STONE.get()) && !plan.containsKey(support.below())) {
                    roots.add(support.below());
                }
            }
        }
        roots.sort(java.util.Comparator.comparingDouble(p -> SmartFracturedTerrain.unit(island.seed() + 87, p.getX(), p.getZ())));
        for (int i = 0; i < Math.min(roots.size(), Math.max(2, radius / 3)); i++) {
            BlockPos root = roots.get(i);
            int length = 2 + (int) (SmartFracturedTerrain.unit(island.seed() + 88, root.getX(), root.getZ()) * 4);
            var chain = new java.util.ArrayList<BlockPos>();
            for (int y = 0; y < length; y++) {
                BlockPos pos = root.below(y);
                if (pos.getY() < island.center().getY() + 3 - island.thickness() || plan.containsKey(pos)) { break; }
                chain.add(pos);
            }
            for (int y = 0; y < chain.size(); y++) {
                plan.put(chain.get(y), ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState()
                        .setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, y == chain.size() - 1));
            }
        }
    }
    private static void hangingMasonry(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island) {
        int radius = island.radius();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                double distance = Math.hypot(x, z);
                if (distance < Math.max(3, radius * 0.35) || distance > radius * 0.88
                        || SmartFracturedTerrain.unit(island.seed() + 81, x, z) > 0.11) { continue; }
                var column = SmartFracturedIslands.column(island, x, z);
                if (column == null) { continue; }
                int length = 1 + (int) (SmartFracturedTerrain.unit(island.seed() + 82, x, z) * 3);
                int bottom = Math.max(4 - island.thickness(), column.bottom() - length);
                for (int y = column.bottom() - 1; y >= bottom; y--) {
                    put(plan, island, x, y, z, ModBlocks.SMART_ANCIENT_WALL.get());
                }
                // Small masonry weights at some tips, attached rather than floating debris.
                if (SmartFracturedTerrain.unit(island.seed() + 83, x, z) < 0.45) {
                    state(plan, island, x, bottom, z,
                            ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                }
            }
        }
    }
    private static void floor(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int z) {
        var surface = SmartFracturedIslands.column(island, x, z);
        if (surface == null) { return; }
        for (int y = surface.top() + 1; y <= 3; y++) {
            state(plan, island, x, y, z, y == 3 ? SmartFracturedIslands.upperSurface(island, x, z)
                    : ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState());
        }
    }
    private static void tower(Map<BlockPos, BlockState> plan, SmartFracturedIslands.Island island, int x, int z, int height) {
        height--; // Sink the skyline one block closer to its original solid base.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int[] base = rotate(x + dx, z + dz, island.rotation());
                floor(plan, island, base[0], base[1]);
                // Solid bases and stepped broad capitals make the silhouette readable from below.
                putRotated(plan, island, x + dx, 4, z + dz, ModBlocks.SMART_POLISHED_STONE.get());
            }
        }
        for (int y = 5; y <= height + 2; y++) {
            putRotated(plan, island, x, y, z, y == 6 || y == height + 1
                    ? ModBlocks.SMART_RUNE_BRICKS.get() : ModBlocks.SMART_PILLAR.get());
            if (y < height + 1) {
                putRotated(plan, island, x - 1, y, z, ModBlocks.SMART_ANCIENT_WALL.get());
                putRotated(plan, island, x + 1, y, z, ModBlocks.SMART_ANCIENT_WALL.get());
            }
        }
        // Broad capitals with stepped corner brackets, luminous insets and broken upper teeth.
        int capital = island.radius() >= 10 ? 2 : 1;
        for (int dx = -capital; dx <= capital; dx++) {
            for (int dz = -capital; dz <= capital; dz++) {
                if (Math.abs(dx) + Math.abs(dz) > capital + 1) { continue; }
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                    putRotated(plan, island, x + dx, height + 2, z + dz, ModBlocks.SMART_ANCIENT_BRICKS.get());
                } else {
                    stateRotated(plan, island, x + dx, height + 2, z + dz,
                            ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                }
                if (Math.abs(dx) == capital || Math.abs(dz) == capital) {
                    if (Math.floorMod(dx * 17 + dz * 31 + island.seed() + height, 3) != 0) {
                        stateRotated(plan, island, x + dx, height + 3, z + dz,
                                ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                }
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

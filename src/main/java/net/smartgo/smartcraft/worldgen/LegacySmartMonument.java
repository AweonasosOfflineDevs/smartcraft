package net.smartgo.smartcraft.worldgen;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;

/** One world-space blueprint for both the explorable ruins and their distant representation. */
public final class LegacySmartMonument {
    public static final BlockPos CENTER = new BlockPos(192, 208, -272);
    public static final BlockPos CORE_MARKER = CENTER.below(33);
    public static final int RADIUS = 96;
    public static final float CORE_HALF_SIZE = 18;
    private static Map<BlockPos, BlockState> blueprint;

    public static synchronized Map<BlockPos, BlockState> blueprint() {
        if (blueprint != null) { return blueprint; }
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (int x = -RADIUS - 3; x <= RADIUS + 3; x++) {
            for (int z = -RADIUS - 3; z <= RADIUS + 3; z++) {
                double radius = Math.sqrt(x * x + z * z);
                double angle = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
                boolean gap = angle > 28 && angle < 34 || angle > 108 && angle < 114
                        || angle > 207 && angle < 213 || angle > 297 && angle < 303;
                int y = (int) Math.floor(x * 0.16);
                if (radius >= RADIUS - 9 && radius <= RADIUS && !gap) {
                    for (int dy = -3; dy <= 0; dy++) {
                        boolean glowing = dy == -2 && (radius < RADIUS - 8 || radius > RADIUS - 1.5);
                        var material = glowing ? ModBlocks.SMART_RESONATOR.get()
                                : Math.floorMod(x * 31 + z * 17 + dy, 11) == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS;
                        blocks.put(CENTER.offset(x, y + dy, z), material.defaultBlockState());
                    }
                    if (radius >= RADIUS - 1 || radius <= RADIUS - 8) {
                        blocks.put(CENTER.offset(x, y + 1, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    }
                }
                // Stepping stones in the broken spans, rather than invisible bridges.
                if (gap && radius > RADIUS - 6 && radius < RADIUS - 3
                        && Math.floorMod((int) Math.round(angle * 1.5), 5) < 2) {
                    blocks.put(CENTER.offset(x, y - 1, z), ModBlocks.SMART_FRACTURED_STONE.get().defaultBlockState());
                }
                // Low central observation platform beneath the rotating core.
                if (radius <= 12) {
                    int depth = radius < 6 ? 5 : 3;
                    for (int dy = 0; dy < depth; dy++) {
                        blocks.put(CENTER.offset(x, -33 - dy, z),
                                (dy == 1 && radius > 10 ? ModBlocks.SMART_FRACTURED_STONE.get() : Blocks.DEEPSLATE_TILES).defaultBlockState());
                    }
                }
                // Four narrow, slightly rising access arms connect the ring to the platform.
                boolean arm = Math.abs(x) <= 1 && Math.abs(z) >= 11 && Math.abs(z) <= RADIUS - 5
                        || Math.abs(z) <= 1 && Math.abs(x) >= 11 && Math.abs(x) <= RADIUS - 5;
                if (arm && !gap) {
                    double progress = Math.max(Math.abs(x), Math.abs(z)) / (double) (RADIUS - 5);
                    int armY = (int) Math.floor(-33 * (1 - progress) + x * 0.16 * progress);
                    blocks.put(CENTER.offset(x, armY, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    blocks.put(CENTER.offset(x, armY - 1, z), ModBlocks.SMART_PILLAR.get().defaultBlockState());
                }
            }
        }
        // Broken towers and hanging supports give the silhouette depth from any direction.
        for (int tower = 0; tower < 12; tower++) {
            double angle = (tower * 30 + 15) * Math.PI / 180;
            int x = (int) Math.round(Math.cos(angle) * (RADIUS - 4));
            int z = (int) Math.round(Math.sin(angle) * (RADIUS - 4));
            int floor = (int) Math.floor(x * 0.16);
            int height = 4 + tower % 4;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = -7 - tower % 5; dy <= height; dy++) {
                        if (Math.abs(dx) < 2 && Math.abs(dz) < 2 && dy > 0 && dy < height) { continue; }
                        blocks.put(CENTER.offset(x + dx, floor + dy, z + dz),
                                (dy == 2 && (dx == 0 || dz == 0) ? ModBlocks.SMART_RESONATOR.get()
                                        : ModBlocks.SMART_PILLAR.get()).defaultBlockState());
                    }
                }
            }
        }
        blocks.put(CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
        blueprint = java.util.Collections.unmodifiableMap(blocks);
        return blueprint;
    }

    public static boolean intersectsChunk(int chunkX, int chunkZ) {
        int minX = CENTER.getX() - RADIUS - 3, maxX = CENTER.getX() + RADIUS + 3;
        int minZ = CENTER.getZ() - RADIUS - 3, maxZ = CENTER.getZ() + RADIUS + 3;
        return chunkX >= Math.floorDiv(minX, 16) && chunkX <= Math.floorDiv(maxX, 16)
                && chunkZ >= Math.floorDiv(minZ, 16) && chunkZ <= Math.floorDiv(maxZ, 16);
    }
}

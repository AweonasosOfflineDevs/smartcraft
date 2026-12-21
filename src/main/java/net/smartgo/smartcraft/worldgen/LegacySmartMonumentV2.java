package net.smartgo.smartcraft.worldgen;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;


/** Version 2 ring layout, kept only to remove its untouched blocks from older worlds. */
public final class LegacySmartMonumentV2 {
    /** Height this layout was built at: the ring was lowered 400 blocks in version 7. */
    private static final BlockPos CENTER = new BlockPos(1280, 1536, -1792);
    private static final BlockPos CORE_MARKER = CENTER.below(264);
    private static final int V2_RADIUS = 768;

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) { column(result, x, z); }
        }
        return result;
    }
    private static void put(Map<BlockPos, BlockState> target, int x, int y, int z, Block block) {
        target.put(new BlockPos(x, CENTER.getY() + y, z), block.defaultBlockState());
    }
    private static void column(Map<BlockPos, BlockState> blocks, int worldX, int worldZ) {
        int x = worldX - CENTER.getX(), z = worldZ - CENTER.getZ();
        double radius = Math.sqrt((double) x * x + (double) z * z);
        double angle = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
        boolean gap = angle > 28 && angle < 34 || angle > 108 && angle < 114 || angle > 207 && angle < 213 || angle > 297 && angle < 303;
        int y = (int) Math.floor(x * 0.16);
        if (radius >= V2_RADIUS - 28 && radius <= V2_RADIUS && !gap) {
            for (int dy = -6; dy <= 0; dy++) {
                boolean glow = dy >= -4 && dy <= -2 && (radius < V2_RADIUS - 26 || radius > V2_RADIUS - 2);
                put(blocks, worldX, y + dy, worldZ, glow ? ModBlocks.SMART_RESONATOR.get()
                        : Math.floorMod(x * 31 + z * 17 + dy, 11) == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS);
            }
            if ((radius >= V2_RADIUS - 1 || radius <= V2_RADIUS - 27) && Math.abs(x) > 6 && Math.abs(z) > 6) {
                put(blocks, worldX, y + 1, worldZ, Blocks.POLISHED_DEEPSLATE); put(blocks, worldX, y + 2, worldZ, Blocks.POLISHED_DEEPSLATE);
            }
        }
        if (gap && radius > V2_RADIUS - 17 && radius < V2_RADIUS - 11
                && Math.floorMod((int) Math.floor(Math.toRadians(angle) * (V2_RADIUS - 14)), 6) < 3) {
            put(blocks, worldX, y - 1, worldZ, ModBlocks.SMART_FRACTURED_STONE.get());
        }
        if (radius <= 48) {
            for (int dy = 0; dy < (radius < 24 ? 12 : 8); dy++) {
                put(blocks, worldX, -264 - dy, worldZ, dy == 2 && radius > 40 ? ModBlocks.SMART_FRACTURED_STONE.get() : Blocks.DEEPSLATE_TILES);
            }
        }
        boolean arm = Math.abs(x) <= 3 && Math.abs(z) >= 44 && Math.abs(z) <= V2_RADIUS - 14
                || Math.abs(z) <= 3 && Math.abs(x) >= 44 && Math.abs(x) <= V2_RADIUS - 14;
        if (arm && !gap) {
            double progress = Math.max(0, (Math.max(Math.abs(x), Math.abs(z)) - 48) / (double) (V2_RADIUS - 14 - 48));
            int armY = (int) Math.floor(-264 * (1 - progress) + x * 0.16 * progress);
            put(blocks, worldX, armY, worldZ, Blocks.POLISHED_DEEPSLATE);
            put(blocks, worldX, armY - 1, worldZ, ModBlocks.SMART_PILLAR.get()); put(blocks, worldX, armY - 2, worldZ, ModBlocks.SMART_PILLAR.get());
        }
        if (radius > V2_RADIUS - 25 && radius < V2_RADIUS + 8) {
            for (int tower = 0; tower < 12; tower++) {
                double radians = (tower * 30 + 15) * Math.PI / 180;
                int tx = (int) Math.round(Math.cos(radians) * (V2_RADIUS - 14)), tz = (int) Math.round(Math.sin(radians) * (V2_RADIUS - 14));
                int dx = x - tx, dz = z - tz;
                if (Math.abs(dx) > 4 || Math.abs(dz) > 4) { continue; }
                int floor = (int) Math.floor(tx * 0.16), height = 24 + tower % 4 * 8;
                for (int dy = -26 - tower % 5 * 4; dy <= height; dy++) {
                    if (Math.abs(dx) < 3 && Math.abs(dz) < 3 && dy > 0 && dy < height) { continue; }
                    put(blocks, worldX, floor + dy, worldZ, dy >= 3 && dy <= 5 && (dx == 0 || dz == 0)
                            ? ModBlocks.SMART_RESONATOR.get() : ModBlocks.SMART_PILLAR.get());
                }
            }
        }
        if (worldX == CORE_MARKER.getX() && worldZ == CORE_MARKER.getZ()) { blocks.put(CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState()); }
    }
}

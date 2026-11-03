package net.smartgo.smartcraft.worldgen;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;

/** Generate a column or chunk on demand, rather than retaining a million-block blueprint. */
final class SmartMonumentShape {
    private static Map<BlockPos, BlockState> preview;
    static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) { column(result, x, z); }
        }
        return result;
    }
    static synchronized Map<BlockPos, BlockState> preview() {
        if (preview != null) { return preview; }
        Map<BlockPos, BlockState> result = new LinkedHashMap<>(), scratch = new LinkedHashMap<>();
        for (int x = CENTER.getX() - RADIUS - 8; x <= CENTER.getX() + RADIUS + 8; x += LOD_STEP) {
            for (int z = CENTER.getZ() - RADIUS - 8; z <= CENTER.getZ() + RADIUS + 8; z += LOD_STEP) {
                scratch.clear(); column(scratch, x, z);
                for (var entry : scratch.entrySet()) {
                    BlockPos p = entry.getKey(), cell = new BlockPos(p.getX(), Math.floorDiv(p.getY(), LOD_STEP) * LOD_STEP, p.getZ());
                    var old = result.get(cell);
                    if (old == null || entry.getValue().getLightEmission() > old.getLightEmission()) { result.put(cell, entry.getValue()); }
                }
            }
        }
        result.put(CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
        preview = java.util.Collections.unmodifiableMap(result); return preview;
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
        if (radius >= RADIUS - 28 && radius <= RADIUS && !gap) {
            for (int dy = -6; dy <= 0; dy++) {
                boolean glow = dy >= -4 && dy <= -2 && (radius < RADIUS - 26 || radius > RADIUS - 2);
                put(blocks, worldX, y + dy, worldZ, glow ? ModBlocks.SMART_RESONATOR.get()
                        : Math.floorMod(x * 31 + z * 17 + dy, 11) == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS);
            }
            if ((radius >= RADIUS - 1 || radius <= RADIUS - 27) && Math.abs(x) > 6 && Math.abs(z) > 6) {
                put(blocks, worldX, y + 1, worldZ, Blocks.POLISHED_DEEPSLATE); put(blocks, worldX, y + 2, worldZ, Blocks.POLISHED_DEEPSLATE);
            }
        }
        if (gap && radius > RADIUS - 17 && radius < RADIUS - 11
                && Math.floorMod((int) Math.floor(Math.toRadians(angle) * (RADIUS - 14)), 6) < 3) {
            put(blocks, worldX, y - 1, worldZ, ModBlocks.SMART_FRACTURED_STONE.get());
        }
        if (radius <= 48) {
            for (int dy = 0; dy < (radius < 24 ? 12 : 8); dy++) {
                put(blocks, worldX, -264 - dy, worldZ, dy == 2 && radius > 40 ? ModBlocks.SMART_FRACTURED_STONE.get() : Blocks.DEEPSLATE_TILES);
            }
        }
        boolean arm = Math.abs(x) <= 3 && Math.abs(z) >= 44 && Math.abs(z) <= RADIUS - 14
                || Math.abs(z) <= 3 && Math.abs(x) >= 44 && Math.abs(x) <= RADIUS - 14;
        if (arm && !gap) {
            double progress = Math.max(0, (Math.max(Math.abs(x), Math.abs(z)) - 48) / (double) (RADIUS - 14 - 48));
            int armY = (int) Math.floor(-264 * (1 - progress) + x * 0.16 * progress);
            put(blocks, worldX, armY, worldZ, Blocks.POLISHED_DEEPSLATE);
            put(blocks, worldX, armY - 1, worldZ, ModBlocks.SMART_PILLAR.get()); put(blocks, worldX, armY - 2, worldZ, ModBlocks.SMART_PILLAR.get());
        }
        if (radius > RADIUS - 25 && radius < RADIUS + 8) {
            for (int tower = 0; tower < 12; tower++) {
                double radians = (tower * 30 + 15) * Math.PI / 180;
                int tx = (int) Math.round(Math.cos(radians) * (RADIUS - 14)), tz = (int) Math.round(Math.sin(radians) * (RADIUS - 14));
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

package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;

/**
 * Version 5 sky ring (kept only to remove its untouched blocks when upgrading worlds): a 96-block wide, ~128-172 block tall HOLLOW band with TWO interior levels.
 * Under the fortified deck run an upper and a lower hall, each 40 blocks high, with pillars, light
 * lines and two rows of windows, above a deep keel with hanging spires. Twelve great towers are
 * stairwells linking both halls, the deck and their summits; four broken spans expose the halls.
 * Generated column by column, so a chunk never needs the full multi-million block plan.
 */
public final class LegacySmartMonumentV5 {
    /** Height this layout was built at: the ring was lowered 400 blocks in version 7. */
    private static final BlockPos CENTER = new BlockPos(1280, 1536, -1792);
    private static final BlockPos CORE_MARKER = CENTER.below(264);
    static final int BAND = 96, INNER = RADIUS - BAND, MID = RADIUS - BAND / 2;
    static final int PLATFORM = 72, ARM_HALF = 7, PLATFORM_Y = -264;
    /**
     * Cross-section, relative to the deck surface (0):
     * roof -3..0 | upper hall -43..-4 | middle floor -49..-44 | lower hall -89..-50 | floor -95..-90 | keel below.
     */
    static final int UPPER_TOP = -4, UPPER_BOTTOM = -43, LOWER_TOP = -50, LOWER_BOTTOM = -89, FLOOR_BOTTOM = -95;
    static final int WALL = 4, HULL_EDGE = -120, HULL_KEEL = -172;
    private static final double[] FLOOR_LIGHTS = {12, 30, 48, 66, 84}, CEILING_LIGHTS = {21, 39, 57, 75};
    private static final double[] GAPS = {31, 113, 210, 300};
    private static final double GAP_HALF = 4.5;
    private static final Map<Long, List<int[]>> DEBRIS = debris();
    private static Map<BlockPos, BlockState> preview;

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) { column(result, x, z, false); }
        }
        return result;
    }

    /**
     * Coarse plan for the distant mesh: one column every LOD_STEP blocks, LOD_STEP-high cells.
     * The hall is filled with {@link #FILLER} here: from afar its inner faces would be hidden
     * anyway, and leaving them out keeps the mesh light. FILLER cells are never hand-off samples.
     */
    static synchronized Map<BlockPos, BlockState> preview() {
        if (preview != null) { return preview; }
        Map<BlockPos, BlockState> result = new HashMap<>(), scratch = new LinkedHashMap<>();
        for (int x = CENTER.getX() - RADIUS - MARGIN; x <= CENTER.getX() + RADIUS + MARGIN; x += LOD_STEP) {
            for (int z = CENTER.getZ() - RADIUS - MARGIN; z <= CENTER.getZ() + RADIUS + MARGIN; z += LOD_STEP) {
                scratch.clear(); column(scratch, x, z, true);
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
    /** The coarse plan is large (over a million cells); drop it once the mesh has been built. */
    static synchronized void releasePreview() { preview = null; }

    private static void put(Map<BlockPos, BlockState> target, int x, int y, int z, Block block) {
        target.put(new BlockPos(x, CENTER.getY() + y, z), block.defaultBlockState());
    }
    private static void putState(Map<BlockPos, BlockState> target, int x, int y, int z, BlockState state) {
        target.put(new BlockPos(x, CENTER.getY() + y, z), state);
    }
    /** Preview-only stand-in for the hall's air; plain deepslate is used nowhere else in the ring. */
    static final Block FILLER = Blocks.DEEPSLATE;
    private static void clear(Map<BlockPos, BlockState> target, int x, int y, int z) {
        target.remove(new BlockPos(x, CENTER.getY() + y, z));
    }
    private static Block glow() { return ModBlocks.SMART_RESONATOR.get(); }
    private static int hash(int a, int b, int c) {
        int h = a * 734287 ^ b * 912931 ^ c * 438289;
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return h & 0x7fffffff;
    }
    private static Block masonry(int x, int y, int z) {
        int h = hash(x, y, z);
        return h % 11 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS : h % 13 == 1 ? Blocks.DEEPSLATE_TILES : Blocks.DEEPSLATE_BRICKS;
    }

    private static void column(Map<BlockPos, BlockState> blocks, int worldX, int worldZ, boolean preview) {
        int x = worldX - CENTER.getX(), z = worldZ - CENTER.getZ();
        double radius = Math.sqrt((double) x * x + (double) z * z);
        if (radius > RADIUS + MARGIN) { return; }
        double theta = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
        int base = (int) Math.floor(x * 0.16);
        if (radius <= PLATFORM) { platform(blocks, worldX, worldZ, x, z, radius, theta); }
        arm(blocks, worldX, worldZ, x, z);
        double gap = gapDistance(theta, radius);
        if (gap >= 0 && radius >= INNER && radius <= RADIUS) { band(blocks, worldX, worldZ, x, z, radius, theta, base, gap, preview); }
        tower(blocks, worldX, worldZ, x, z, theta);
        debris(blocks, worldX, worldZ);
        if (worldX == CORE_MARKER.getX() && worldZ == CORE_MARKER.getZ()) { blocks.put(CORE_MARKER, glow().defaultBlockState()); }
    }

    /** Negative inside a broken span; otherwise degrees beyond its jagged edge. */
    private static double gapDistance(double theta, double radius) {
        double best = 999;
        for (int i = 0; i < GAPS.length; i++) {
            double diff = Math.abs(((theta - GAPS[i]) % 360 + 540) % 360 - 180);
            double jag = ((hash((int) Math.floor(radius / 5), i, 31) & 255) / 255.0 - 0.5) * 3;
            best = Math.min(best, diff - (GAP_HALF + jag));
        }
        return best;
    }

    private static void band(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z,
                             double radius, double theta, int base, double gap, boolean preview) {
        double u = RADIUS - radius;                 // 0 at the outer face, BAND at the inner face
        double edge = Math.min(u, BAND - u);
        double d = Math.abs(u - BAND / 2.0);        // distance from the glowing centre channel
        int arc = (int) Math.floor(Math.toRadians(theta) * MID);
        int h = hash(wx, wz, 0);
        boolean rampMouth = Math.min(Math.abs(x), Math.abs(z)) <= ARM_HALF - 2;
        boolean wall = edge < WALL;
        // Deck features on the roof, as before.
        int top = 0;
        if (edge < 3) { top = rampMouth ? 0 : Math.floorMod(arc, 8) < 3 ? 3 : 5; }
        else if (edge < 6) { top = 1; }
        else if (d >= 22 && d < 34) { top = 2; }
        else if (d >= 6) {
            int cell = hash(Math.floorDiv(arc, 6), (int) Math.floor(u / 6), 11);
            if (cell % 7 == 0) { top = 1 + cell / 7 % 3; }
        }
        // Deep keel under the lower floor: a skirt along the walls, deepest under the centre.
        int bottom = wall ? HULL_EDGE : -104 - (int) Math.round((-HULL_KEEL - 104) * (1 - (d / 48) * (d / 48)));
        boolean roofGone = false, middleGone = false, floorGone = false;
        if (gap < 2.5) {
            // Broken spans: the cross-section crumbles away, exposing both halls.
            double crumble = 1 - gap / 2.5;
            if (h % 100 < crumble * 35) { return; }
            top -= (int) (crumble * 4 * (h % 7) / 6.0);
            bottom += (int) (crumble * 70 * ((h >> 3) % 5) / 4.0);
            roofGone = (h >> 6) % 100 < crumble * 55;
            middleGone = (h >> 9) % 100 < crumble * 45;
            floorGone = (h >> 12) % 100 < crumble * 40;
            if (bottom >= top) { return; }
        }
        boolean face = edge < 1.5;
        int window = Math.floorMod(arc, 96);
        boolean windowSpan = window <= 15;
        for (int dy = bottom; dy <= top; dy++) {
            boolean hall = !wall && (dy >= UPPER_BOTTOM && dy <= UPPER_TOP || dy >= LOWER_BOTTOM && dy <= LOWER_TOP);
            if (hall) {
                if (pillar(arc, u)) { put(blocks, wx, base + dy, wz, dy == -24 || dy == -23 || dy == -70 || dy == -69 ? glow() : ModBlocks.SMART_PILLAR.get()); }
                else if (preview) { put(blocks, wx, base + dy, wz, FILLER); }
                continue;
            }
            if (roofGone && dy > UPPER_TOP) { continue; }
            if (middleGone && dy < UPPER_BOTTOM && dy > LOWER_TOP) { continue; }
            if (floorGone && dy < LOWER_BOTTOM && dy >= FLOOR_BOTTOM) { continue; }
            // Two rows of tall windows through both walls, one per hall, framed in light.
            if (wall && windowSpan && (dy >= -36 && dy <= -11 || dy >= -82 && dy <= -57)) {
                boolean frame = window == 0 || window == 15 || dy == -36 || dy == -11 || dy == -82 || dy == -57;
                if (!frame) { if (preview) { put(blocks, wx, base + dy, wz, FILLER); } continue; }
                put(blocks, wx, base + dy, wz, glow());
                continue;
            }
            boolean upperFloor = dy == UPPER_BOTTOM - 1, lowerFloor = dy == LOWER_BOTTOM - 1;
            Block block;
            if (face && (dy == -3 || dy == -4 || dy == -46 || dy == -47 || dy == -92 || dy == -93) && Math.floorMod(arc, 48) < 40) { block = glow(); }
            else if (!wall && (upperFloor || lowerFloor) && near(u, FLOOR_LIGHTS)) { block = glow(); }
            else if (!wall && (dy == UPPER_TOP + 1 || dy == LOWER_TOP + 1) && near(u, CEILING_LIGHTS)) { block = glow(); }
            else if (d < 1.5 && dy == 0) { block = glow(); }
            else if (dy == top) {
                block = edge < 6 ? Blocks.POLISHED_DEEPSLATE : top >= 2 && d < 22 ? Blocks.CHISELED_DEEPSLATE
                        : h % 9 == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES;
            } else if (!wall && (upperFloor || lowerFloor)) {
                block = h % 7 == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.POLISHED_DEEPSLATE;
            } else { block = masonry(wx, dy, wz); }
            put(blocks, wx, base + dy, wz, block);
        }
        stalactite(blocks, wx, wz, arc, u, base + bottom);
    }

    /** Two rows of massive 5x5 pillars through both halls, every 32 blocks along the ring. */
    private static boolean pillar(int arc, double u) {
        return Math.floorMod(arc, 32) <= 4 && (Math.abs(u - 24) <= 2.5 || Math.abs(u - 72) <= 2.5);
    }

    private static boolean near(double u, double[] lines) {
        for (double line : lines) { if (Math.abs(u - line) < 0.75) { return true; } }
        return false;
    }

    private static void stalactite(Map<BlockPos, BlockState> blocks, int wx, int wz, int arc, double u, int bottom) {
        int cellArc = Math.floorDiv(arc, 10), cellU = (int) Math.floor(u / 10);
        int h = hash(cellArc, cellU, 23);
        if (h % 4 != 0) { return; }
        int size = 1 + (h >> 4) % 3;
        int distance = Math.max(Math.abs(arc - (cellArc * 10 + 5)), Math.abs((int) Math.floor(u) - (cellU * 10 + 5)));
        if (distance > size) { return; }
        int length = (8 + (h >> 8) % 28) * (size + 1 - distance) / (size + 1);
        for (int i = 1; i <= length; i++) {
            put(blocks, wx, bottom - i, wz, i == length && distance == 0 ? glow()
                    : i % 9 == 0 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES);
        }
    }

    private static void tower(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double theta) {
        int index = Math.floorMod((int) Math.round((theta - 15) / 30), 12);
        double radians = Math.toRadians(index * 30 + 15);
        int tx = (int) Math.round(Math.cos(radians) * MID), tz = (int) Math.round(Math.sin(radians) * MID);
        int ax = Math.abs(x - tx), az = Math.abs(z - tz), m = Math.max(ax, az);
        if (m > 10 || ax + az > 17) { return; }
        int floor = (int) Math.floor(tx * 0.16);
        int height = 56 + index % 4 * 14, depth = 50 + index % 3 * 25;
        // Overhanging crown balcony with merlons.
        put(blocks, wx, floor + height - 6, wz, Blocks.POLISHED_DEEPSLATE);
        put(blocks, wx, floor + height - 5, wz, m >= 9 ? glow() : Blocks.DEEPSLATE_TILES);
        if (m >= 9) {
            for (int dy = height - 4; dy <= height - 2; dy++) {
                if (dy == height - 4 || (ax + az) % 4 < 2) { put(blocks, wx, floor + dy, wz, Blocks.POLISHED_DEEPSLATE); }
            }
        }
        if (m > 8 || ax + az > 13) { return; }
        boolean wall = m >= 7 || ax + az >= 12;
        boolean door = m >= 7 && Math.min(ax, az) <= 1;
        // Stairwell: one ladder links the lower hall, the upper hall, the deck and every tower floor.
        boolean ladder = x - tx == -6 && z - tz == 3;   // backed by solid wall at dx=-7, clear of the doors
        for (int dy = HULL_KEEL; dy <= height; dy++) {
            if (dy >= LOWER_BOTTOM && dy < height && !wall) {
                // Landings level with the middle floor, the deck, and every 14 blocks above the deck.
                boolean landing = dy == UPPER_BOTTOM - 1 || dy >= 0 && dy % 14 == 0;
                if (ladder) { putState(blocks, wx, floor + dy, wz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST)); }
                else if (landing) { put(blocks, wx, floor + dy, wz, Blocks.DEEPSLATE_TILES); }
                else { clear(blocks, wx, floor + dy, wz); }
                continue;
            }
            // Doors into the lower hall, the upper hall and onto the deck, on all four sides.
            if (door && (dy >= 1 && dy <= 4 || dy >= UPPER_BOTTOM && dy <= UPPER_BOTTOM + 3
                    || dy >= LOWER_BOTTOM && dy <= LOWER_BOTTOM + 3)) { clear(blocks, wx, floor + dy, wz); continue; }
            Block block;
            if (m == 8 && Math.min(ax, az) <= 1 && (dy >= 6 && dy <= height - 10
                    || dy >= UPPER_BOTTOM + 6 && dy <= UPPER_TOP - 2 || dy >= LOWER_BOTTOM + 6 && dy <= LOWER_TOP - 2)) { block = glow(); }
            else if (wall && (dy == height - 8 || dy == height - 7)) { block = glow(); }
            else if (dy == height) { block = Blocks.POLISHED_DEEPSLATE; }
            else { block = dy > LOWER_BOTTOM ? ModBlocks.SMART_PILLAR.get() : masonry(wx, dy, wz); }
            put(blocks, wx, floor + dy, wz, block);
        }
        // Lantern spire on the roof.
        for (int i = 1; i <= 12; i++) {
            if (m <= 3 - i / 4) { put(blocks, wx, floor + height + i, wz, m == 0 && i >= 9 ? glow() : Blocks.POLISHED_BLACKSTONE_BRICKS); }
        }
        // Hanging spire beneath the hull.
        for (int i = 1; i <= depth; i++) {
            int half = (int) Math.round(8 * Math.pow(1 - i / (double) depth, 0.8));
            if (m > half) { continue; }
            put(blocks, wx, floor + HULL_KEEL - i, wz, m == half && Math.min(ax, az) == 0 || half == 0 ? glow()
                    : i % 11 == 0 ? Blocks.POLISHED_DEEPSLATE : ModBlocks.SMART_PILLAR.get());
        }
    }

    private static void arm(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z) {
        int across, along;
        if (Math.abs(z) <= ARM_HALF && Math.abs(x) >= PLATFORM - 4 && Math.abs(x) <= INNER + 6) { across = Math.abs(z); along = Math.abs(x); }
        else if (Math.abs(x) <= ARM_HALF && Math.abs(z) >= PLATFORM - 4 && Math.abs(z) <= INNER + 6) { across = Math.abs(x); along = Math.abs(z); }
        else { return; }
        double progress = Math.max(0, Math.min(1, (along - PLATFORM) / (double) (INNER - PLATFORM)));
        int deck = (int) Math.floor(PLATFORM_Y * (1 - progress) + x * 0.16 * progress);
        int top = across >= 6 ? (Math.floorMod(along, 6) < 2 ? 1 : 2) : 0;
        int bottom = across <= 2 ? -7 : -4;
        for (int dy = bottom; dy <= top; dy++) {
            Block block;
            if (across == 0 && dy == 0 && along % 4 != 0) { block = glow(); }
            else if (across == ARM_HALF && dy == -2) { block = glow(); }
            else if (dy == top) { block = across >= 6 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES; }
            else { block = masonry(wx, dy, wz); }
            put(blocks, wx, deck + dy, wz, block);
        }
        if (Math.floorMod(along, 64) < 3 && across <= 1 && along > PLATFORM + 20 && along < INNER - 20) {
            for (int i = 1; i <= 22; i++) { put(blocks, wx, deck + bottom - i, wz, i == 22 ? glow() : ModBlocks.SMART_PILLAR.get()); }
        }
    }

    private static void platform(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double radius, double theta) {
        boolean rim = radius >= PLATFORM - 2;
        boolean entrance = Math.min(Math.abs(x), Math.abs(z)) <= ARM_HALF - 2;
        boolean merlon = Math.floorMod((int) Math.floor(Math.toRadians(theta) * radius), 6) < 3;
        int top = rim ? (entrance ? 0 : merlon ? 4 : 2) : radius < 8 ? 2 : 0;
        double q = radius / PLATFORM;
        int bottom = rim ? -10 : -8 - (int) Math.round(36 * (1 - q * q));
        for (int dy = bottom; dy <= top; dy++) {
            Block block;
            if (dy == 0 && (radius < 4 || radius >= 64 && radius < 65.5 || radius >= 30 && radius < 31.5)) { block = glow(); }
            else if (dy == 0 && radius >= 40 && radius < 42) { block = ModBlocks.SMART_FRACTURED_STONE.get(); }
            else if (radius >= PLATFORM - 1.5 && dy == -4) { block = glow(); }
            else if (dy == top) { block = radius < 8 || rim ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES; }
            else { block = masonry(wx, dy, wz); }
            put(blocks, wx, PLATFORM_Y + dy, wz, block);
        }
        if (radius <= 7) {
            for (int i = 1; i <= 90; i++) {
                if (radius > 7 * (1 - i / 90.0)) { continue; }
                put(blocks, wx, PLATFORM_Y + bottom - i, wz, radius < 1 ? glow() : Blocks.DEEPSLATE_TILES);
            }
        }
    }

    /** Fixed set of floating masonry cubes, bucketed by chunk for cheap column lookups. */
    private static Map<Long, List<int[]>> debris() {
        Random random = new Random(0x5A4D0A1L);
        Map<Long, List<int[]>> result = new HashMap<>();
        for (int i = 0; i < 420; i++) {
            double angle, radius; int lift, half;
            if (i < 160) {
                angle = GAPS[i % GAPS.length] + (random.nextDouble() - 0.5) * 2 * (GAP_HALF + 3);
                radius = INNER - 6 + random.nextDouble() * (BAND + 12);
                lift = -150 + random.nextInt(162); half = 1 + random.nextInt(3);
            } else {
                angle = random.nextDouble() * 360;
                radius = random.nextBoolean() ? RADIUS + 6 + random.nextDouble() * 40 : INNER - 46 + random.nextDouble() * 40;
                lift = -170 + random.nextInt(180); half = 1 + random.nextInt(2);
            }
            double radians = Math.toRadians(angle);
            int cx = (int) Math.round(Math.cos(radians) * radius), cz = (int) Math.round(Math.sin(radians) * radius);
            int[] cube = {cx, cz, (int) Math.floor(cx * 0.16) + lift, half, random.nextInt(5) == 0 ? 1 : 0};
            int wx = CENTER.getX() + cx, wz = CENTER.getZ() + cz;
            for (int chunkX = (wx - half) >> 4; chunkX <= (wx + half) >> 4; chunkX++) {
                for (int chunkZ = (wz - half) >> 4; chunkZ <= (wz + half) >> 4; chunkZ++) {
                    result.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), ignored -> new ArrayList<>()).add(cube);
                }
            }
        }
        return result;
    }

    private static void debris(Map<BlockPos, BlockState> blocks, int wx, int wz) {
        var cubes = DEBRIS.get(ChunkPos.asLong(wx >> 4, wz >> 4));
        if (cubes == null) { return; }
        int x = wx - CENTER.getX(), z = wz - CENTER.getZ();
        for (int[] cube : cubes) {
            int half = cube[3];
            if (Math.abs(x - cube[0]) > half || Math.abs(z - cube[1]) > half) { continue; }
            for (int dy = -half; dy <= half; dy++) {
                put(blocks, wx, cube[2] + dy, wz, cube[4] == 1 && dy == 0 ? glow() : masonry(wx, cube[2] + dy, wz));
            }
        }
    }
}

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
 * Version 10 sky ring, at Y 1136 (kept only to recognise and remove its untouched blocks when upgrading worlds):
 * the circle pixelated in 24-block steps with the giant-block lattice on the deck. Version 11 raises it back to Y 1536.
 */
public final class LegacySmartMonumentV10 {
    /** Height this layout was built at (Y 1136): the ring went back up to Y 1536 in version 11. */
    private static final BlockPos CENTER = new BlockPos(1280, 1136, -1792);
    private static final BlockPos CORE_MARKER = CENTER.below(264);
    static final int BAND = 96, INNER = RADIUS - BAND, MID = RADIUS - BAND / 2;
    static final int PLATFORM = 72, ARM_HALF = 7, PLATFORM_Y = -264;
    /**
     * Cross-section, relative to the deck surface (0):
     * roof -3..0 | upper hall -43..-4 | middle floor -49..-44 | lower hall -89..-50 | floor -95..-90 | keel below.
     */
    static final int UPPER_TOP = -4, UPPER_BOTTOM = -43, LOWER_TOP = -50, LOWER_BOTTOM = -89, FLOOR_BOTTOM = -95;
    static final int WALL = 4, HULL_KEEL = -168;
    /** Giant-block lattice size, and the keel depth of each 12-block ring counted from either face. */
    static final int CUBE = 12;
    private static final int[] KEEL_STEPS = {-120, -144, -156, -168};
    /** Glowing pipe bands along both wall faces (inclusive dy ranges), each four blocks tall. */
    private static final int[][] WALL_BANDS = {{-8, -5}, {-48, -45}, {-93, -90}};
    /** Pipe lines under the keel, at these distances from the outer face (three blocks wide). */
    private static final int[] KEEL_LINES = {24, 48, 72};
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
     * Pixel of the pixelated circle: STEP blocks (2x2 giant blocks), so from above the outline steps in
     * clearly visible squares. A multiple of CUBE, so every face lies on the giant-block lattice.
     */
    static final int STEP = 2 * CUBE;
    /** Centre of a footprint cell, relative to the ring's centre (cells are STEP wide, a corner on the centre). */
    private static int cellCentre(int cell) { return cell * STEP + STEP / 2; }
    private static double cellRadius(int cellX, int cellZ) { return Math.hypot(cellCentre(cellX), cellCentre(cellZ)); }
    /** The pixelated footprint: a cell belongs to the band when its centre lies within it. */
    private static boolean bandCell(int cellX, int cellZ) {
        double radius = cellRadius(cellX, cellZ);
        return radius >= INNER && radius <= RADIUS;
    }
    /**
     * Chebyshev distance, in blocks, from a column to the nearest cell outside the band on one side
     * (beyond the outer face, or in the central hole): 0 for the outermost layer of blocks. The sign of
     * the result tells which axis that face is perpendicular to: positive for x, negative (bitwise not) for z.
     */
    private static int faceDistance(int x, int z, boolean outer) {
        int cellX = Math.floorDiv(x, STEP), cellZ = Math.floorDiv(z, STEP);
        for (int ring = 1; ring <= BAND / STEP + 2; ring++) {
            int best = Integer.MAX_VALUE; boolean alongX = true;
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) { continue; }
                    double radius = cellRadius(cellX + i, cellZ + j);
                    if (outer ? radius <= RADIUS : radius >= INNER) { continue; }
                    int minX = (cellX + i) * STEP, minZ = (cellZ + j) * STEP;
                    int dx = Math.max(Math.max(minX - x, x - (minX + STEP - 1)), 0);
                    int dz = Math.max(Math.max(minZ - z, z - (minZ + STEP - 1)), 0);
                    int distance = Math.max(dx, dz) - 1;
                    if (distance < best) { best = distance; alongX = dx >= dz; }
                }
            }
            // Cells one ring further are always at least STEP blocks farther: the first ring that has one is the nearest.
            if (best != Integer.MAX_VALUE) { return alongX ? best : ~best; }
        }
        return BAND;
    }

    /**
     * Coarse plan for the distant mesh: one column every LOD_STEP blocks, LOD_STEP-high cells.
     * The hall is filled with {@link #FILLER} here: from afar its inner faces would be hidden
     * anyway, and leaving them out keeps the mesh light. FILLER cells are never hand-off samples.
     * Within a cell, light wins over the dark lattice joints, which win over plain masonry, so
     * thin lines survive the coarse sampling.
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
                    if (old == null || rank(entry.getValue()) > rank(old)) { result.put(cell, entry.getValue()); }
                }
            }
        }
        result.put(CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
        preview = java.util.Collections.unmodifiableMap(result); return preview;
    }
    private static int rank(BlockState state) { return state.getLightEmission() * 4 + (state.is(joint()) ? 1 : 0); }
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
    /** Dark mortar of the giant-block lattice: Smart stone, the same purple as the bricks but much darker. */
    static Block joint() { return ModBlocks.SMART_STONE.get(); }
    private static void clear(Map<BlockPos, BlockState> target, int x, int y, int z) {
        target.remove(new BlockPos(x, CENTER.getY() + y, z));
    }
    private static Block glow() { return ModBlocks.SMART_RESONATOR.get(); }
    private static Block pipe() { return ModBlocks.SMART_PIPE.get(); }
    private static Block bricks() { return ModBlocks.SMART_ANCIENT_BRICKS.get(); }
    private static Block polished() { return ModBlocks.SMART_POLISHED_STONE.get(); }
    private static Block pavement() { return ModBlocks.SMART_ANCIENT_PAVEMENT.get(); }
    private static Block pillarBlock() { return ModBlocks.SMART_PILLAR.get(); }
    private static int hash(int a, int b, int c) {
        int h = a * 734287 ^ b * 912931 ^ c * 438289;
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return h & 0x7fffffff;
    }
    private static Block masonry(int x, int y, int z) {
        int h = hash(x, y, z);
        return h % 11 == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : h % 13 == 1 ? polished() : bricks();
    }

    /**
     * Giant-block lattice: the world grid of the pixelated footprint, CUBE blocks in x, z and height
     * (relative to the deck), outlined by one-block dark joints on the planes x, z = 0 (mod CUBE), so from
     * afar the ring reads as built from huge blocks. Where a joint plane is itself the outer layer of a
     * face, the face's texture is drawn there instead, so no face is ever a flat sheet of joint.
     *
     * Upscaled pixel art: every giant block wears one of the 12x12 {@link #TEXTURES}, one Smart block
     * per pixel, like a Minecraft block texture blown up. Row 0 is the top, column 0 and row 11 are the
     * joint. Side faces read the texture as (along the face, up); the keel's underside as (x, z).
     * Pixels: '#' joint (Smart stone), 'D' groove or mortar (fractured soil); 'd' dark, 'm' mid,
     * '.' base, 'l' light, 'h' highlight, picked from the Smart masonry brightness {@link #tone ramp} and
     * shifted one step darker or lighter per giant block so neighbours differ; 'c' glowing crack
     * (fractured stone), 'r' glowing rune (rune bricks). Base pixels are speckled one step either way,
     * as real textures are. The structure of each texture is drawn with the dark pixels, which carry
     * the strongest contrast in this narrow purple palette.
     * The coarse preview samples every LOD_STEP blocks, which divides CUBE and lands on the joint planes,
     * so it keeps the lattice; it cannot draw pixels and shows a three-band bevel per block instead.
     *
     * @param x,z column relative to the ring's centre
     * @param faceX whether the nearest face is perpendicular to x (else to z)
     * @param edge depth below that face, 0 on its outer layer
     */
    private static Block cube(int x, int z, int dy, boolean faceX, int edge, boolean underside, boolean preview) {
        int localX = Math.floorMod(x, CUBE), localZ = Math.floorMod(z, CUBE), up = Math.floorMod(dy + 1, CUBE);
        boolean jointX = localX == 0 && !(edge == 0 && faceX), jointZ = localZ == 0 && !(edge == 0 && !faceX);
        if (up == 0 || jointX || jointZ) { return joint(); }
        int cell = hash(Math.floorDiv(x, CUBE), Math.floorDiv(z, CUBE) * 131 + 7, Math.floorDiv(dy + 1, CUBE));
        int shade = SHADES[cell % SHADES.length];
        if (preview) { return tone((up >= 8 ? 4 : up <= 3 ? 1 : 3) + shade); }
        int pick = TEXTURE_PICK[(cell >>> 4) % TEXTURE_PICK.length];
        int along = underside ? localX : faceX ? localZ : localX;
        // Half the cracks run the other way, so the same fissure is not stamped on every cracked block
        // (only the inner columns flip: the bevel keeps its light on the left).
        int column = pick == CRACKED && (cell >>> 9 & 1) == 1 && along >= 2 && along <= CUBE - 2 ? CUBE - along : along;
        char pixel = TEXTURES[pick][CUBE - 1 - (underside ? localZ : up)].charAt(column);
        int level;
        switch (pixel) {
            case '#': return joint();
            case 'D': return ModBlocks.SMART_FRACTURED_SOIL.get();
            case 'c': return ModBlocks.SMART_FRACTURED_STONE.get();
            case 'r': return ModBlocks.SMART_RUNE_BRICKS.get();
            case 'd': level = 1; break;
            case 'm': level = 2; break;
            case 'l': level = 3; break;
            case 'h': level = 4; break;
            default: {   // '.' base
                int speckle = hash(x, dy * 31 + z, 91) % 100;
                level = speckle < 14 ? 2 : speckle < 24 ? 4 : 3;
            }
        }
        return tone(level + shade);
    }
    /**
     * Brightness ramp of the Smart masonry: 1 polished stone (texture luminance 40), 2 ancient bricks (43),
     * 3 ancient pavement (46), 4 broken pavement (47). Darker still, and never shifted: the grooves
     * (fractured soil, 36) and the joints (Smart stone, 32).
     */
    private static Block tone(int level) {
        return switch (Math.max(1, Math.min(4, level))) {
            case 1 -> polished();
            case 2 -> bricks();
            case 3 -> pavement();
            default -> ModBlocks.SMART_BROKEN_PAVEMENT.get();
        };
    }
    /** Per giant block: one step darker, as is, or one step lighter. */
    private static final int[] SHADES = {-1, 0, 0, 1};
    /** Weighted choice of texture: smooth 6, panel 4, bricks 4, tiles 3, cracked 2, rune 1 (out of 20). */
    private static final int[] TEXTURE_PICK = {0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 4, 4, 5};
    private static final int CRACKED = 4;
    static final String[][] TEXTURES = {
        {   // 0 smooth: bevelled, speckled face
            "#hhhhhhhhhhl",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#h.........d",
            "#ldddddddddd",
            "############"},
        {   // 1 panel: raised frame around an inset square, like chiseled stone
            "#hhhhhhhhhhh",
            "#h.........d",
            "#h.DDDDDDD.d",
            "#h.D.....h.d",
            "#h.D.....h.d",
            "#h.D.....h.d",
            "#h.D.....h.d",
            "#h.D.....h.d",
            "#h.hhhhhhh.d",
            "#h.........d",
            "#ddddddddddd",
            "############"},
        {   // 2 bricks: two offset courses, like stone bricks
            "#hhhhhDhhhhh",
            "#l....Dl....",
            "#l....Dl....",
            "#l....Dl....",
            "#l....Dl....",
            "#DDDDDDDDDDD",
            "#hhDhhhhhDhh",
            "#..Dl....Dl.",
            "#..Dl....Dl.",
            "#..Dl....Dl.",
            "#..Dl....Dl.",
            "############"},
        {   // 3 tiles: four bevelled square slabs
            "#hhhhlDhhhhl",
            "#h...dDh...d",
            "#h...dDh...d",
            "#h...dDh...d",
            "#lddddDldddd",
            "#DDDDDDDDDDD",
            "#hhhhlDhhhhl",
            "#h...dDh...d",
            "#h...dDh...d",
            "#h...dDh...d",
            "#lddddDldddd",
            "############"},
        {   // 4 cracked: a dark fissure with glowing embers
            "#hhhhhhhhhhl",
            "#h....#....d",
            "#h...#c....d",
            "#h...#.....d",
            "#h....#....d",
            "#h....#c#..d",
            "#h...#...#.d",
            "#h..#c....#d",
            "#h..#......d",
            "#h.#.......d",
            "#l#ddddddddd",
            "############"},
        {   // 5 rune: the panel with a glowing diamond glyph
            "#hhhhhhhhhhh",
            "#h.........d",
            "#h.DDDDDDD.d",
            "#h.D..r..h.d",
            "#h.D.r.r.h.d",
            "#h.Dr.r.rh.d",
            "#h.D.r.r.h.d",
            "#h.D..r..h.d",
            "#h.hhhhhhh.d",
            "#h.........d",
            "#ddddddddddd",
            "############"},
    };
    static {
        for (String[] texture : TEXTURES) {
            if (texture.length != CUBE) { throw new IllegalStateException("Giant-block texture needs " + CUBE + " rows"); }
            for (String row : texture) {
                if (row.length() != CUBE) { throw new IllegalStateException("Giant-block texture row needs " + CUBE + " pixels: " + row); }
            }
        }
    }


    private static void column(Map<BlockPos, BlockState> blocks, int worldX, int worldZ, boolean preview) {
        int x = worldX - CENTER.getX(), z = worldZ - CENTER.getZ();
        double radius = Math.sqrt((double) x * x + (double) z * z);
        if (radius > RADIUS + MARGIN) { return; }
        double theta = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
        int base = (int) Math.floor(x * 0.16);
        if (radius <= PLATFORM) { platform(blocks, worldX, worldZ, x, z, radius, theta); }
        arm(blocks, worldX, worldZ, x, z);
        int cellX = Math.floorDiv(x, STEP), cellZ = Math.floorDiv(z, STEP);
        if (bandCell(cellX, cellZ)) {
            // Broken spans are decided per giant block too, so their ends are blocky.
            double cellTheta = (Math.toDegrees(Math.atan2(cellCentre(cellZ), cellCentre(cellX))) + 360) % 360;
            double gap = gapDistance(cellTheta, cellRadius(cellX, cellZ));
            if (gap >= 0) { band(blocks, worldX, worldZ, x, z, base, gap, preview); }
        }
        tower(blocks, worldX, worldZ, x, z, theta, preview);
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

    private static boolean inBand(int dy) {
        for (int[] row : WALL_BANDS) { if (dy >= row[0] && dy <= row[1]) { return true; } }
        return false;
    }
    private static boolean keelLine(int ui, boolean preview) {
        for (int line : KEEL_LINES) { if (ui >= line - (preview ? 1 : 0) && ui <= line + 2) { return true; } }
        return false;
    }

    private static void band(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int base, double gap, boolean preview) {
        // Distances to the stepped outline: the outer face and the inner face (towards the central hole).
        int outer = faceDistance(x, z, true), inner = faceDistance(x, z, false);
        int toOuter = outer >= 0 ? outer : ~outer, toInner = inner >= 0 ? inner : ~inner;
        boolean faceX = toOuter <= toInner ? outer >= 0 : inner >= 0;
        int edge = Math.min(toOuter, toInner);
        double u = BAND * (toOuter + 0.5) / (toOuter + toInner + 1.0);   // 0 at the outer face, BAND at the inner face
        int ui = Math.min((int) Math.floor(u), BAND - 1);
        double d = Math.abs(u - BAND / 2.0);        // distance from the glowing centre channel
        int along = Math.floorMod(faceX ? z : x, CUBE);   // position along the nearest face, within its giant block
        int cellX = Math.floorDiv(x, CUBE), cellZ = Math.floorDiv(z, CUBE);
        int h = hash(wx, wz, 0);
        boolean rampMouth = Math.min(Math.abs(x), Math.abs(z)) <= ARM_HALF - 2;
        boolean wall = edge < WALL;
        // Deck features on the roof.
        int top = 0;
        if (edge < 3) { top = rampMouth ? 0 : Math.floorMod(along, 6) < 3 ? 3 : 5; }
        else if (edge < 6) { top = 1; }
        else if (d >= 22 && d < 34) { top = 2; }
        else if (d >= 6) {
            int cell = hash(Math.floorDiv(x, 6), Math.floorDiv(z, 6), 11);
            if (cell % 7 == 0) { top = 1 + cell / 7 % 3; }
        }
        // Keel terraced in whole giant blocks: deeper with each ring of cells from either face, with some hanging blocks.
        int fromFace = Math.min(edge / CUBE, KEEL_STEPS.length - 1);
        int bottom = KEEL_STEPS[fromFace];
        if (fromFace > 0 && hash(cellX, cellZ, 57) % 5 == 0) { bottom -= CUBE; }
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
        // The coarse preview samples one column every LOD_STEP blocks: give it the whole wall as the face,
        // or most samples miss the thin outer shell and the distant ring shows no light bands.
        boolean face = preview ? wall : edge <= 1;
        // One window per hall in every eighth giant block of each wall, framed by two-block pipe borders.
        boolean windowSpan = Math.floorMod(cellX * 7 + cellZ * 13, 8) == 0 && along >= 1;
        // Light runs break at each giant block's joint, so the bands read as segments of the lattice.
        boolean run = along != 0;
        int channel = preview ? 3 : 2;
        for (int dy = bottom; dy <= top; dy++) {
            boolean hall = !wall && (dy >= UPPER_BOTTOM && dy <= UPPER_TOP || dy >= LOWER_BOTTOM && dy <= LOWER_TOP);
            if (hall) {
                if (pillar(x, z, edge)) { put(blocks, wx, base + dy, wz, dy >= -25 && dy <= -22 || dy >= -71 && dy <= -68 ? pipe() : pillarBlock()); }
                else if (preview) { put(blocks, wx, base + dy, wz, FILLER); }
                continue;
            }
            if (roofGone && dy > UPPER_TOP) { continue; }
            if (middleGone && dy < UPPER_BOTTOM && dy > LOWER_TOP) { continue; }
            if (floorGone && dy < LOWER_BOTTOM && dy >= FLOOR_BOTTOM) { continue; }
            if (wall && windowSpan && (dy >= -36 && dy <= -11 || dy >= -82 && dy <= -57)) {
                boolean frame = along <= 2 || along >= CUBE - 2 || dy == -36 || dy == -35 || dy == -12 || dy == -11
                        || dy == -82 || dy == -81 || dy == -58 || dy == -57;
                if (!frame) { if (preview) { put(blocks, wx, base + dy, wz, FILLER); } continue; }
                put(blocks, wx, base + dy, wz, face ? pipe() : polished());
                continue;
            }
            boolean upperFloor = dy == UPPER_BOTTOM - 1, lowerFloor = dy == LOWER_BOTTOM - 1;
            Block block;
            if (face && run && inBand(dy)) { block = pipe(); }
            else if (!wall && (upperFloor || lowerFloor) && near(u, FLOOR_LIGHTS)) { block = glow(); }
            else if (!wall && (dy == UPPER_TOP + 1 || dy == LOWER_TOP + 1) && near(u, CEILING_LIGHTS)) { block = glow(); }
            else if (d < channel + 0.5 && dy == 0) { block = pipe(); }
            else if (dy == bottom && run && keelLine(ui, preview)) { block = pipe(); }
            else if (dy == top) {
                // The deck is the top face of the giant blocks: from above the ring reads as a mosaic of huge cubes.
                boolean lattice = Math.floorMod(x, CUBE) == 0 || Math.floorMod(z, CUBE) == 0;
                if (lattice && !(edge == 0 && Math.floorMod(faceX ? x : z, CUBE) == 0)) { block = joint(); }
                else if (edge >= 6 && top >= 2 && d < 22) { block = h % 4 == 0 ? ModBlocks.SMART_RUNE_BRICKS.get() : polished(); }
                else if (preview) {
                    block = edge < 6 ? polished() : h % 9 == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : pavement();
                } else { block = cube(x, z, dy, faceX, edge, true, false); }
            } else if (!wall && (upperFloor || lowerFloor)) {
                block = h % 7 == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : pavement();
            } else { block = cube(x, z, dy, faceX, edge, dy == bottom, preview); }
            put(blocks, wx, base + dy, wz, block);
        }
        stalactite(blocks, wx, wz, x, z, base + bottom);
    }

    /** Massive 5x5 pillars through both halls, centred in every third giant block of the second ring of cells from either face. */
    private static boolean pillar(int x, int z, int edge) {
        int localX = Math.floorMod(x, CUBE), localZ = Math.floorMod(z, CUBE);
        return edge / CUBE == 2 && localX >= 4 && localX <= 8 && localZ >= 4 && localZ <= 8
                && Math.floorMod(Math.floorDiv(x, CUBE) + Math.floorDiv(z, CUBE), 3) == 0;
    }

    private static boolean near(double u, double[] lines) {
        for (double line : lines) { if (Math.abs(u - line) < 0.75) { return true; } }
        return false;
    }

    /** Stalactites hang from the centre of a quarter of the giant blocks, on the same grid. */
    private static void stalactite(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int bottom) {
        int h = hash(Math.floorDiv(x, CUBE), Math.floorDiv(z, CUBE), 23);
        if (h % 4 != 0) { return; }
        int size = 1 + (h >> 4) % 3;
        int distance = Math.max(Math.abs(Math.floorMod(x, CUBE) - CUBE / 2), Math.abs(Math.floorMod(z, CUBE) - CUBE / 2));
        if (distance > size) { return; }
        int length = (8 + (h >> 8) % 28) * (size + 1 - distance) / (size + 1);
        for (int i = 1; i <= length; i++) {
            put(blocks, wx, bottom - i, wz, i == length && distance == 0 ? glow()
                    : i % 9 == 0 ? joint() : bricks());
        }
    }

    /**
     * Twelve great towers (27 blocks across, chamfered octagons) standing on the band's centre line.
     * Plinth with doors | shaft with buttress ribs, rings, pipe stripes and a framed rune panel |
     * corbelled crown balcony with a pipe ring and four pinnacles | belfry | roof turret and spire.
     * Inside, one ladder links the lower hall, the upper hall, the deck, the balcony and the roof.
     */
    private static void tower(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double theta, boolean preview) {
        int index = Math.floorMod((int) Math.round((theta - 15) / 30), 12);
        double radians = Math.toRadians(index * 30 + 15);
        // Centred on a giant block of the pixelated band, so the tower stands square on the lattice.
        int tx = cellCentre(Math.floorDiv((int) Math.round(Math.cos(radians) * MID), CUBE));
        int tz = cellCentre(Math.floorDiv((int) Math.round(Math.sin(radians) * MID), CUBE));
        int dx = x - tx, dz = z - tz, ax = Math.abs(dx), az = Math.abs(dz);
        int m = Math.max(ax, az), n = Math.min(ax, az), s = ax + az;
        if (m > 16 || s > 27) { return; }
        int floor = (int) Math.floor(tx * 0.16);
        int height = 96 + index % 4 * 16, depth = 72 + index % 3 * 28, crown = height - 12;
        for (int dy = HULL_KEEL; dy <= height + 18; dy++) {
            BlockState state = towerCell(dx, dz, ax, az, m, n, s, dy, height, crown, wx, wz, preview);
            if (state == null) { continue; }
            if (state.isAir()) { clear(blocks, wx, floor + dy, wz); } else { putState(blocks, wx, floor + dy, wz, state); }
        }
        // Roof spire above the turret, with a glowing tip.
        for (int i = 1; i <= 34; i++) {
            int half = (int) Math.round(7 * Math.pow(1 - i / 34.0, 1.1));
            if (m > half || s > half * 1.5 + 0.5) { continue; }
            put(blocks, wx, floor + height + 18 + i, wz, i == 34 ? glow() : i >= 27 && m == 0 ? pipe() : i % 6 == 0 ? polished() : bricks());
        }
        // Hanging spire beneath the hull, striped with pipes on its four faces.
        for (int i = 1; i <= depth; i++) {
            int half = (int) Math.round(13 * Math.pow(1 - i / (double) depth, 0.85));
            int chamfer = (int) (half * 1.6 + 1);
            if (m > half || s > chamfer) { continue; }
            boolean rim = m == half || s == chamfer;
            Block block = half == 0 ? glow() : rim && n <= 1 && half >= 3 ? pipe()
                    : i % CUBE == 0 ? joint() : rim ? bricks() : pillarBlock();
            put(blocks, wx, floor + HULL_KEEL - i, wz, block);
        }
    }

    private static boolean hallRows(int dy, int margin) {
        return dy >= UPPER_BOTTOM + margin && dy <= UPPER_TOP - margin || dy >= LOWER_BOTTOM + margin && dy <= LOWER_TOP - margin;
    }

    /** One tower cell; null leaves the column as it is, air carves it out. */
    private static BlockState towerCell(int dx, int dz, int ax, int az, int m, int n, int s, int dy,
                                        int height, int crown, int wx, int wz, boolean preview) {
        BlockState air = Blocks.AIR.defaultBlockState();
        boolean inside = m <= 10 && s <= 17;
        boolean ladder = dx == -10 && dz == 3;       // backed by the solid wall at dx = -11, clear of the doors
        // Four pinnacles on the crown balcony corners.
        if (ax >= 11 && ax <= 13 && az >= 11 && az <= 13 && dy > crown && dy <= height + 12) {
            boolean centre = ax == 12 && az == 12;
            if (centre) { return (dy <= height + 7 ? pillarBlock() : dy <= height + 11 ? pipe() : glow()).defaultBlockState(); }
            return dy <= height + 6 ? pillarBlock().defaultBlockState() : dy == height + 7 ? polished().defaultBlockState() : null;
        }
        // Stairwell.
        if (inside && dy >= LOWER_BOTTOM && dy <= height) {
            if (ladder) { return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST); }
            if (dy == height) { return polished().defaultBlockState(); }
            boolean landing = dy == UPPER_BOTTOM - 1 || dy >= 0 && dy % 14 == 0 || dy == crown;
            return landing ? pavement().defaultBlockState() : preview ? FILLER.defaultBlockState() : air;
        }
        // Doors into the lower hall, the upper hall and onto the deck (through the plinth), on all four sides.
        if (n <= 1 && m >= 11 && (dy >= 1 && dy <= 4 && m <= 16
                || (dy >= UPPER_BOTTOM && dy <= UPPER_BOTTOM + 3 || dy >= LOWER_BOTTOM && dy <= LOWER_BOTTOM + 3) && m <= 13)) { return air; }
        boolean belfry = m <= 11 && s <= 18;
        // Roof: turret, parapet.
        if (dy > height) {
            if (m <= 7 && s <= 11 && dy < height + 18) {
                if (m == 7 && n <= 1 && dy >= height + 3 && dy <= height + 15) { return pipe().defaultBlockState(); }
                return (dy % 6 == 0 ? polished() : bricks()).defaultBlockState();
            }
            if (dy == height + 18 && m <= 8 && s <= 12) { return polished().defaultBlockState(); }
            if (belfry && (m == 11 || s == 18) && (dy == height + 1 || dy == height + 2 && s % 3 == 0)) { return bricks().defaultBlockState(); }
            return null;
        }
        // Belfry above the balcony: arched openings onto the balcony, glowing corner lines.
        if (dy > crown) {
            if (belfry) {
                if (m == 11 && n <= 1 && dy <= crown + 5) { return air; }
                if (s == 18 && Math.abs(ax - az) <= 1 && dy < height - 1) { return pipe().defaultBlockState(); }
                return (dy == height - 1 ? polished() : bricks()).defaultBlockState();
            }
            // Crenellated balcony parapet.
            if ((m >= 16 || s >= 26) && m <= 16 && s <= 27) {
                if (dy == crown + 1 || dy <= crown + 3 && (s / 2) % 2 == 0) { return bricks().defaultBlockState(); }
            }
            return null;
        }
        // Corbelled crown balcony with a glowing pipe ring under its lip.
        if (dy == crown && m <= 16 && s <= 27) { return polished().defaultBlockState(); }
        if (dy == crown - 1 && m <= 15 && s <= 25) { return (m >= (preview ? 13 : 15) || s >= (preview ? 22 : 24) ? pipe() : bricks()).defaultBlockState(); }
        if (dy == crown - 2 && m <= 14 && s <= 23) { return bricks().defaultBlockState(); }
        boolean shaft = m <= 13 && s <= 21;
        boolean buttress = !shaft && m <= 15 && s <= 24 && n >= 7;
        boolean ring = dy >= 12 && Math.floorMod(dy - 12, 24) <= 1 && dy <= crown - 30;
        // Plinth: three stepped courses around the base, with a pipe course.
        int course = (dy - 1) / 3;
        if (dy >= 1 && dy <= 9 && m <= 16 - course && s <= 26 - course && !(shaft || buttress)) {
            if (dy == 6 && (m == 15 || s >= 25)) { return pipe().defaultBlockState(); }
            return (dy == 3 || dy == 9 ? polished() : bricks()).defaultBlockState();
        }
        if (ring && m <= 14 && s <= 22 && !shaft) { return polished().defaultBlockState(); }
        if (buttress && dy < crown - 2) {
            boolean rib = Math.abs(ax - az) <= 1 && s >= 23;
            if (rib && (dy >= 6 && dy <= crown - 4 || hallRows(dy, 4))) { return pipe().defaultBlockState(); }
            return (Math.floorMod(dy + 1, CUBE) == 0 ? polished() : pillarBlock()).defaultBlockState();
        }
        if (!shaft) { return null; }
        // The coarse preview samples every LOD_STEP blocks: widen the face so the stripes survive it.
        boolean faceCell = preview ? m >= 11 : m == 13;
        if (faceCell) {
            // Framed rune panel high on every face, ringed by a pipe square.
            int v = dy - (crown - 27);
            if (v >= 0 && v <= 10 && n <= 5) {
                boolean frame = n >= 4 || v <= 1 || v >= 9;
                return (frame ? pipe() : ModBlocks.SMART_RUNE_BRICKS.get()).defaultBlockState();
            }
            // Three-block pipe stripes up each face, broken by the protruding rings.
            if (n <= (preview ? 2 : 1) && !ring && (dy >= 14 && dy <= crown - 31 || hallRows(dy, 4))) { return pipe().defaultBlockState(); }
            if (ring) { return polished().defaultBlockState(); }
        }
        return (dy < LOWER_BOTTOM ? pillarBlock() : masonry(wx, dy, wz)).defaultBlockState();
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
            if (across <= 1 && dy == 0 && along % 16 >= 2) { block = pipe(); }
            else if (across == ARM_HALF && (dy == -2 || dy == -3)) { block = pipe(); }
            else if (dy == top) { block = across >= 6 ? polished() : pavement(); }
            else { block = masonry(wx, dy, wz); }
            put(blocks, wx, deck + dy, wz, block);
        }
        if (Math.floorMod(along, 64) < 3 && across <= 1 && along > PLATFORM + 20 && along < INNER - 20) {
            for (int i = 1; i <= 22; i++) { put(blocks, wx, deck + bottom - i, wz, i == 22 ? glow() : pillarBlock()); }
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
            else if (radius >= PLATFORM - 1.5 && (dy == -4 || dy == -5)) { block = pipe(); }
            else if (dy == top) { block = radius < 8 || rim ? polished() : pavement(); }
            else { block = masonry(wx, dy, wz); }
            put(blocks, wx, PLATFORM_Y + dy, wz, block);
        }
        if (radius <= 7) {
            for (int i = 1; i <= 90; i++) {
                if (radius > 7 * (1 - i / 90.0)) { continue; }
                put(blocks, wx, PLATFORM_Y + bottom - i, wz, radius < 1 ? glow() : pillarBlock());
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

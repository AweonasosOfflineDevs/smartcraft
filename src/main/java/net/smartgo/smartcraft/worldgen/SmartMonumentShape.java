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
 * Version 9 sky ring: the 96-block wide, two-level hollow band, pixelated like a circle drawn in Minecraft.
 *
 * - Pixelated circle: the footprint is made of whole 12x12 giant-block columns on a grid centred on
 *   the ring, kept where the cell's centre lies inside the band. Every face is straight and axis
 *   aligned, and the outline steps one giant block at a time, as a circle does in Minecraft.
 *   Inside, positions across the band come from the (Chebyshev) distance to that stepped outline,
 *   so walls, keel terraces, lights and the deck channel follow the steps too.
 * - Giant-block illusion: the lattice is the same world grid (12 in x, z and height), outlined in
 *   dark joints, and each giant block wears an upscaled pixel-art texture.
 * - Few but thick lights: one continuous glowing strip, a whole course of giant blocks tall, along the
 *   middle of both walls, plus the deck channel, keel lines and the towers' frames and spires.
 * - Eight great square towers, 48 blocks wide, with huge light-framed openings and hanging spires.
 * Generated column by column, so a chunk never needs the full multi-million block plan.
 */
final class SmartMonumentShape {
    static final int BAND = 96, INNER = RADIUS - BAND, MID = RADIUS - BAND / 2;
    static final int PLATFORM = 72, ARM_HALF = 7, PLATFORM_Y = -264;
    /** The arena's buttresses and banners stand out past the platform's rim, up to this radius. */
    static final int ARENA_REACH = PLATFORM + 8;
    /**
     * Cross-section, relative to the deck surface (0):
     * roof -3..0 | upper hall -43..-4 | middle floor -49..-44 | lower hall -89..-50 | floor -95..-90 | keel below.
     */
    static final int UPPER_TOP = -4, UPPER_BOTTOM = -43, LOWER_TOP = -50, LOWER_BOTTOM = -89, FLOOR_BOTTOM = -95;
    static final int WALL = 4, HULL_KEEL = -168;
    /** Giant-block lattice size, and the keel depth of each 12-block ring counted from either face. */
    static final int CUBE = 12;
    private static final int[] KEEL_STEPS = {-120, -144, -156, -168};
    /**
     * One thick glowing strip along the middle of both wall faces (inclusive dy range): a whole course of giant
     * blocks, between the joints at -49 and -37. Few lights, but thick ones, so the ring reads from afar without
     * being covered in thin red lines.
     */
    private static final int[][] WALL_BANDS = {{-48, -38}};
    /** Pipe lines under the keel, at these distances from the outer face (three blocks wide). */
    private static final int[] KEEL_LINES = {24, 48, 72};
    private static final double[] FLOOR_LIGHTS = {12, 30, 48, 66, 84}, CEILING_LIGHTS = {21, 39, 57, 75};
    /**
     * Broken spans, in the middle of the four sectors the bridges do not reach (well clear of the towers on the
     * sector boundaries). Up to version 12 they were at GAPS_V12.
     */
    private static final double[] GAPS = {45, 135, 225, 315}, GAPS_V12 = {31, 113, 210, 300};
    private static final double GAP_HALF = 4.5;
    private static final Map<Long, List<int[]>> DEBRIS = debris(GAPS), DEBRIS_V12 = debris(GAPS_V12);
    private static Map<BlockPos, BlockState> preview;

    /** Current layout version (see {@link #chunk(ChunkPos, int)}). */
    static final int LAYOUT = 24;

    static Map<BlockPos, BlockState> chunk(ChunkPos chunk) { return chunk(chunk, LAYOUT); }

    /**
     * One chunk of the ring as a given version built it (to upgrade worlds): 11 the plain central platform and the
     * first towers | 12 the arena and 48-wide towers on the bridges, with the old broken spans | 13 72-wide towers on
     * the sector boundaries with bulkheads, and the broken spans moved off them | 14 the inside of Sector I, the Great
     * Deployment Hangar, following the ring's tilt (SmartMonumentHangar) | 15 Sector I rebuilt on level floors
     * (SmartMonumentSectorOne) and the inside of the towers, with their gates (SmartMonumentTowerHalls) | 16 the inside of
     * Sector II, the Energy Distribution Plant (SmartMonumentSectorTwo) | 17 Sector III, the Prison (SmartMonumentSectorThree)
     * | 18 the inside of the sectors in their own colours (SmartMonumentPalette) | 19 Sector IV, the Laboratories (SmartMonumentSectorFour)
     * | 20 Sector V, the Guardian Factory (SmartMonumentSectorFive) | 21 Sector VI, the Fractured Containment (SmartMonumentSectorSix)
     * | 22 Sector VII, the Archive of the Offline (SmartMonumentSectorSeven), and the first step
     * of the stairs of sectors IV, V and VI, which had been left out | 23 Sector VIII, the Command Centre (SmartMonumentSectorEight)
     * | 24 the hangar's mission: its ship, its shut gate and its controls (SmartMonumentLaunch).
     */
    static Map<BlockPos, BlockState> chunk(ChunkPos chunk, int layout) {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) { column(result, x, z, false, layout); }
        }
        if (layout >= 15) {
            var canvas = new SmartMonumentCanvas(result, chunk.getMinBlockX() - CENTER.getX(), chunk.getMaxBlockX() - CENTER.getX(),
                    chunk.getMinBlockZ() - CENTER.getZ(), chunk.getMaxBlockZ() - CENTER.getZ(), 1);
            canvas.stepless = layout < 22;
            canvas.launch = layout >= 24;
            SmartMonumentSectorOne.build(canvas);
            if (layout >= 16) { SmartMonumentSectorTwo.build(canvas); }
            if (layout >= 17) { SmartMonumentSectorThree.build(canvas); }
            if (layout >= 19) { SmartMonumentSectorFour.build(canvas); }
            if (layout >= 20) { SmartMonumentSectorFive.build(canvas); }
            if (layout >= 21) { SmartMonumentSectorSix.build(canvas); }
            if (layout >= 22) { SmartMonumentSectorSeven.build(canvas); }
            if (layout >= 23) { SmartMonumentSectorEight.build(canvas); }
            if (layout >= 18) { SmartMonumentPalette.dress(result, chunk, layout); }
            SmartMonumentTowerHalls.build(canvas, layout);
        }
        return result;
    }

    /** Whether a chunk reaches one of the eight great towers of a layout (or, from layout 13, their bulkheads). */
    static boolean nearTower(ChunkPos chunk, int layout) {
        for (int index = 0; index < TOWERS; index++) {
            int cx, cz, reach;
            if (layout >= 13) {
                int[] centre = towerCentre(index);
                cx = CENTER.getX() + centre[0]; cz = CENTER.getZ() + centre[1]; reach = BAND / 2 + STEP;
            } else {
                double radians = Math.toRadians(index * 360.0 / TOWERS);
                cx = CENTER.getX() + Math.round((float) (Math.cos(radians) * MID / STEP)) * STEP;
                cz = CENTER.getZ() + Math.round((float) (Math.sin(radians) * MID / STEP)) * STEP;
                reach = T12_HALF + 4;
            }
            if (chunk.getMaxBlockX() >= cx - reach && chunk.getMinBlockX() < cx + reach
                    && chunk.getMaxBlockZ() >= cz - reach && chunk.getMinBlockZ() < cz + reach) { return true; }
        }
        return false;
    }

    /** Whether a chunk reaches a broken span (with its floating debris) of the current set or of the version 12 set. */
    static boolean nearGap(ChunkPos chunk, boolean current) {
        double x = chunk.getMinBlockX() + 8 - CENTER.getX(), z = chunk.getMinBlockZ() + 8 - CENTER.getZ();
        double radius = Math.hypot(x, z);
        if (radius < INNER - 60 || radius > RADIUS + 60) { return false; }
        double theta = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
        // Debris spreads GAP_HALF + 3 degrees either side, jagged ends 1.5 more; plus half a chunk's width.
        double slack = GAP_HALF + 3 + 1.5 + Math.toDegrees(12.0 / Math.max(radius, 1)) + 1;
        for (double gap : current ? GAPS : GAPS_V12) {
            if (Math.abs(((theta - gap) % 360 + 540) % 360 - 180) <= slack) { return true; }
        }
        return false;
    }

    /** Whether an older layout built this chunk differently from the current one. */
    static boolean differs(ChunkPos chunk, int layout) {
        if (layout <= 11 && nearArena(chunk)) { return true; }
        if (layout <= 14 && (SmartMonumentSectorOne.near(chunk) || nearTower(chunk, LAYOUT))) { return true; }
        if (layout <= 15 && (SmartMonumentSectorTwo.near(chunk) || nearTower(chunk, LAYOUT))) { return true; }
        if (layout <= 16 && SmartMonumentSectorThree.near(chunk)) { return true; }
        if (layout <= 17 && (SmartMonumentSectorOne.near(chunk) || SmartMonumentSectorTwo.near(chunk) || SmartMonumentSectorThree.near(chunk))) { return true; }
        if (layout <= 18 && SmartMonumentSectorFour.near(chunk)) { return true; }
        if (layout <= 19 && SmartMonumentSectorFive.near(chunk)) { return true; }
        if (layout <= 20 && SmartMonumentSectorSix.near(chunk)) { return true; }
        if (layout <= 21 && (SmartMonumentSectorSeven.near(chunk) || SmartMonumentSectorFour.near(chunk) || SmartMonumentSectorFive.near(chunk) || SmartMonumentSectorSix.near(chunk))) { return true; }
        if (layout <= 22 && SmartMonumentSectorEight.near(chunk)) { return true; }
        if (layout <= 23 && SmartMonumentLaunch.near(chunk)) { return true; }
        if (layout >= 13) { return false; }   // since version 13 only the hangar and the inside of the towers changed
        return nearTower(chunk, layout) || nearGap(chunk, false) || nearGap(chunk, true);
    }

    /** Whether a chunk reaches the central arena (its platform, buttresses and banners). */
    static boolean nearArena(ChunkPos chunk) {
        int reach = ARENA_REACH + 2;
        int dx = Math.max(Math.max(chunk.getMinBlockX() - CENTER.getX(), CENTER.getX() - chunk.getMaxBlockX()), 0);
        int dz = Math.max(Math.max(chunk.getMinBlockZ() - CENTER.getZ(), CENTER.getZ() - chunk.getMaxBlockZ()), 0);
        return dx * dx + dz * dz <= reach * reach;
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
    /** Whether a column is inside the band, clear of its walls. */
    static boolean interior(int x, int z) {
        if (!inBandAt(x, z)) { return false; }
        return fromFaces(x, z) >= WALL;
    }
    /** Layers of the band's wall between a column and the nearest face, outer or inner: 0 is the face itself. */
    static int fromFaces(int x, int z) {
        int outer = faceDistance(x, z, true), inner = faceDistance(x, z, false);
        return Math.min(outer >= 0 ? outer : ~outer, inner >= 0 ? inner : ~inner);
    }
    static boolean inBandAt(int x, int z) { return bandCell(Math.floorDiv(x, STEP), Math.floorDiv(z, STEP)); }
    /** Blocks (Chebyshev) from a column of the band to the nearest giant pixel lost to a broken span: 0 inside one, 99 when none is near. */
    static int toGap(int x, int z) {
        int cellX = Math.floorDiv(x, STEP), cellZ = Math.floorDiv(z, STEP), best = 99;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int cx = cellX + i, cz = cellZ + j;
                if (!bandCell(cx, cz)) { continue; }
                double theta = (Math.toDegrees(Math.atan2(cellCentre(cz), cellCentre(cx))) + 360) % 360;
                if (gapDistance(theta, cellRadius(cx, cz), GAPS) >= 0) { continue; }
                int dx = Math.max(Math.max(cx * STEP - x, x - (cx * STEP + STEP - 1)), 0), dz = Math.max(Math.max(cz * STEP - z, z - (cz * STEP + STEP - 1)), 0);
                best = Math.min(best, Math.max(dx, dz));
            }
        }
        return best;
    }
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
                scratch.clear(); column(scratch, x, z, true, LAYOUT);
                for (var entry : scratch.entrySet()) {
                    BlockPos p = entry.getKey(), cell = new BlockPos(p.getX(), Math.floorDiv(p.getY(), LOD_STEP) * LOD_STEP, p.getZ());
                    var old = result.get(cell);
                    if (old == null || rank(entry.getValue()) > rank(old)) { result.put(cell, entry.getValue()); }
                }
            }
        }
        // The hangar's windows, its launch gate and the platform outside it; the plant's windows, and its walkways over the void; the same of the laboratories, and their sphere; the factory's windows; the containment's, and its broken chamber; the archive's; the command centre's, and its bridge.
        scratch.clear();
        int reach = RADIUS + MARGIN;
        SmartMonumentSectorOne.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorTwo.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorFour.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorFive.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorSix.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorSeven.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        SmartMonumentSectorEight.build(new SmartMonumentCanvas(scratch, -reach, reach, -reach, reach, LOD_STEP));
        for (var entry : scratch.entrySet()) {
            BlockPos p = entry.getKey(), cell = new BlockPos(p.getX(), Math.floorDiv(p.getY(), LOD_STEP) * LOD_STEP, p.getZ());
            var old = result.get(cell);
            boolean opening = entry.getValue().is(FILLER);
            if (old == null || opening || rank(entry.getValue()) > rank(old)) { result.put(cell, entry.getValue()); }
        }
        result.put(CORE_MARKER, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
        preview = java.util.Collections.unmodifiableMap(result); return preview;
    }
    private static int rank(BlockState state) { return state.getLightEmission() * 4 + (state.is(joint()) ? 1 : 0); }
    /** The coarse plan is large (over a million cells); drop it once the mesh has been built. */
    static synchronized void releasePreview() { preview = null; }

    static void put(Map<BlockPos, BlockState> target, int x, int y, int z, Block block) {
        target.put(new BlockPos(x, CENTER.getY() + y, z), block.defaultBlockState());
    }
    static void putState(Map<BlockPos, BlockState> target, int x, int y, int z, BlockState state) {
        target.put(new BlockPos(x, CENTER.getY() + y, z), state);
    }
    /** Preview-only stand-in for the hall's air; plain deepslate is used nowhere else in the ring. */
    static final Block FILLER = Blocks.DEEPSLATE;
    /** Dark mortar of the giant-block lattice: Smart stone, the same purple as the bricks but much darker. */
    static Block joint() { return ModBlocks.SMART_STONE.get(); }
    static void clear(Map<BlockPos, BlockState> target, int x, int y, int z) {
        target.remove(new BlockPos(x, CENTER.getY() + y, z));
    }
    static Block glow() { return ModBlocks.SMART_RESONATOR.get(); }
    static Block pipe() { return ModBlocks.SMART_PIPE.get(); }
    static Block bricks() { return ModBlocks.SMART_ANCIENT_BRICKS.get(); }
    static Block polished() { return ModBlocks.SMART_POLISHED_STONE.get(); }
    static Block pavement() { return ModBlocks.SMART_ANCIENT_PAVEMENT.get(); }
    static Block pillarBlock() { return ModBlocks.SMART_PILLAR.get(); }
    static int hash(int a, int b, int c) {
        int h = a * 734287 ^ b * 912931 ^ c * 438289;
        h ^= h >>> 13; h *= 0x5bd1e995; h ^= h >>> 15;
        return h & 0x7fffffff;
    }
    static Block masonry(int x, int y, int z) {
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
    static Block cube(int x, int z, int dy, boolean faceX, int edge, boolean underside, boolean preview) {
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


    private static void column(Map<BlockPos, BlockState> blocks, int worldX, int worldZ, boolean preview, int layout) {
        int x = worldX - CENTER.getX(), z = worldZ - CENTER.getZ();
        double radius = Math.sqrt((double) x * x + (double) z * z);
        if (radius > RADIUS + MARGIN) { return; }
        double theta = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360;
        int base = (int) Math.floor(x * 0.16);
        if (layout <= 11) { if (radius <= PLATFORM) { platformV11(blocks, worldX, worldZ, x, z, radius, theta); } }
        else if (radius <= ARENA_REACH) { SmartMonumentArena.column(blocks, worldX, worldZ, x, z, radius, preview); }
        arm(blocks, worldX, worldZ, x, z);
        int cellX = Math.floorDiv(x, STEP), cellZ = Math.floorDiv(z, STEP);
        if (bandCell(cellX, cellZ)) {
            // Broken spans are decided per giant block too, so their ends are blocky.
            double cellTheta = (Math.toDegrees(Math.atan2(cellCentre(cellZ), cellCentre(cellX))) + 360) % 360;
            double gap = gapDistance(cellTheta, cellRadius(cellX, cellZ), layout >= 13 ? GAPS : GAPS_V12);
            if (gap >= 0) { band(blocks, worldX, worldZ, x, z, base, gap, preview, layout < 14 ? 0 : layout == 14 ? SmartMonumentHangar.contains(x, z) ? 14 : 0 : SmartMonumentSectorOne.contains(x, z) || layout >= 16 && SmartMonumentSectorTwo.contains(x, z) || layout >= 17 && SmartMonumentSectorThree.contains(x, z) || layout >= 19 && SmartMonumentSectorFour.contains(x, z) || layout >= 20 && SmartMonumentSectorFive.contains(x, z) || layout >= 21 && SmartMonumentSectorSix.contains(x, z) || layout >= 22 && SmartMonumentSectorSeven.contains(x, z) || layout >= 23 && SmartMonumentSectorEight.contains(x, z) ? layout : 0); }
        }
        if (layout <= 11) { towerV11(blocks, worldX, worldZ, x, z, theta, preview); }
        else if (layout == 12) { towerV12(blocks, worldX, worldZ, x, z, theta, preview); }
        else { tower(blocks, worldX, worldZ, x, z, theta, preview); }
        debris(blocks, worldX, worldZ, layout >= 13 ? DEBRIS : DEBRIS_V12);
        if (worldX == CORE_MARKER.getX() && worldZ == CORE_MARKER.getZ()) { blocks.put(CORE_MARKER, glow().defaultBlockState()); }
    }

    /** Negative inside a broken span; otherwise degrees beyond its jagged edge. */
    private static double gapDistance(double theta, double radius, double[] gaps) {
        double best = 999;
        for (int i = 0; i < gaps.length; i++) {
            double diff = Math.abs(((theta - gaps[i]) % 360 + 540) % 360 - 180);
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

    private static void band(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int base, double gap, boolean preview, int sector) {
        boolean hangar = sector > 0;   // a sector with rooms of its own, as built by that layout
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
        if (sector >= 15 && rampMouth && edge < 6) { top = 0; }   // the bridge meets the deck without a step
        else if (edge < 3) { top = rampMouth ? 0 : Math.floorMod(along, 6) < 3 ? 3 : 5; }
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
        // One window per hall in every eighth giant block of each wall, framed in polished stone (unlit: the wall's
        // light is its one thick strip).
        boolean windowSpan = sector < 15 && Math.floorMod(cellX * 7 + cellZ * 13, 8) == 0 && along >= 1;
        // Pipes are always continuous: they run over the giant-block joints, never broken by them.
        boolean run = true;
        int channel = preview ? 3 : 2;
        for (int dy = bottom; dy <= top; dy++) {
            boolean hall = !wall && (dy >= UPPER_BOTTOM && dy <= UPPER_TOP || dy >= LOWER_BOTTOM && dy <= LOWER_TOP);
            if (hall) {
                if (pillar(x, z, edge) && !hangar) { put(blocks, wx, base + dy, wz, dy >= -25 && dy <= -22 || dy >= -71 && dy <= -68 ? pipe() : pillarBlock()); }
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
                put(blocks, wx, base + dy, wz, polished());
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
        if (sector == 14) { SmartMonumentHangar.column(blocks, wx, wz, x, z, base, u, toOuter, toInner, preview); }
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

    /** Great towers, one on each boundary between the eight sectors (22.5 degrees off the bridges, every 45). */
    static final int TOWERS = 8;
    private static final double TOWER_OFFSET = 22.5;
    /** Half the base's width: 72 blocks across, exactly 3x3 footprint pixels (6x6 giant blocks), centred on a pixel. */
    static int towerHeight(int index) { return 136 + index % 2 * 24; }
    private static final int TOWER_HALF = STEP + STEP / 2;
    private static final int TOWER_WALL = 4;
    /**
     * Tower profile above the deck (half-widths): base 36 up to BASE_TOP | corbelled ledge 37-38 | shaft 24 |
     * corbel 27-30 | belfry 27 (BELFRY_TALL rows) with corner turrets out to 30 | crown. The shaft is the narrow
     * waist between the two framed sections, as in the concept art.
     */
    private static final int BASE_TOP = 52, SHAFT_HALF = 24, BELFRY_HALF = 27, CORBEL_HALF = 30, TURRET_IN = 21, BELFRY_TALL = 56;
    /** The single ladder, backed by a pillar to its west, runs up the stairwell off-centre so it clears the roof spire. */
    private static final int LADDER_X = -17;

    /** Centre of tower {@code index} relative to the ring's centre: the middle of a footprint pixel on the centre line. */
    static int[] towerCentre(int index) {
        double radians = Math.toRadians(TOWER_OFFSET + index * 360.0 / TOWERS);
        return new int[]{(int) Math.floor(Math.cos(radians) * MID / STEP) * STEP + STEP / 2,
                (int) Math.floor(Math.sin(radians) * MID / STEP) * STEP + STEP / 2};
    }

    /**
     * Eight great towers, square and on the giant-block grid, one on each boundary between sectors:
     * a wide base with a huge recessed square of light on every face, corner light plates and side lines | a
     * corbelled ledge | a narrower shaft with one line of light up each face, banners and chains under the next
     * corbel | a belfry with a huge square opening through every face, framed in light, and four corner turrets with
     * lines of light | a parapet, four turret pinnacles with glowing lanterns and a stepped central spire | under the
     * keel, a stepped hanging spire with a line of light down each face and a glowing box near its tip.
     * A hollow stairwell with one ladder links the lower hall, the upper hall, the deck and the roof. Inside the
     * band, a bulkhead closes both halls on either side of the tower, so the tower is the gate between sectors.
     */
    private static void tower(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double theta, boolean preview) {
        int index = Math.floorMod((int) Math.round((theta - TOWER_OFFSET) / (360.0 / TOWERS)), TOWERS);
        int[] centre = towerCentre(index);
        int cx = centre[0], cz = centre[1];
        int lx = x - cx, lz = z - cz, reach = TOWER_HALF + 2;
        int floor = (int) Math.floor(cx * 0.16);
        if (lx < -reach || lx >= reach || lz < -reach || lz >= reach) {
            bulkhead(blocks, wx, wz, x, z, index, preview);
            return;
        }
        // Blocks from the axis: 0 for the two middle columns, TOWER_HALF - 1 on the base's outer faces.
        int ix = lx < 0 ? -lx - 1 : lx, iz = lz < 0 ? -lz - 1 : lz;
        int m = Math.max(ix, iz), n = Math.min(ix, iz);
        if (m >= TOWER_HALF) { bulkhead(blocks, wx, wz, x, z, index, preview); }
        boolean faceX = ix >= iz;
        Direction out = faceX ? (lx >= 0 ? Direction.EAST : Direction.WEST) : (lz >= 0 ? Direction.SOUTH : Direction.NORTH);
        int height = towerHeight(index), depth = 132 + index % 3 * 24;
        for (int dy = HULL_KEEL; dy <= height; dy++) {
            BlockState state = towerCell(x, z, lx, lz, ix, iz, m, n, faceX, out, dy, height, preview);
            if (state == null) { continue; }
            if (state.isAir()) { clear(blocks, wx, floor + dy, wz); } else { putState(blocks, wx, floor + dy, wz, state); }
        }
        // Crown: cornice and parapet, four turret pinnacles with lanterns, a stepped central spire.
        boolean turret = ix >= TURRET_IN && iz >= TURRET_IN && m < CORBEL_HALF;
        boolean pinnacle = ix >= 23 && ix <= 28 && iz >= 23 && iz <= 28;
        boolean lantern = ix >= 25 && ix <= 26 && iz >= 25 && iz <= 26;
        boolean pinnacleLight = ix == 28 && iz >= 25 && iz <= 26 || iz == 28 && ix >= 25 && ix <= 26;
        for (int i = 1; i <= 44; i++) {
            int dy = height + i;
            Block block = null;
            if (turret && i <= 3) { block = i == 3 ? polished() : cube(x, z, dy, faceX, CORBEL_HALF - 1 - m, false, preview); }
            else if (pinnacle && i <= 16) { block = pinnacleLight && i >= 5 && i <= 14 ? pipe() : cube(x, z, dy, faceX, 28 - m, false, preview); }
            else if (lantern && i <= 19) { block = glow(); }
            else if (lantern && i <= 26) { block = pillarBlock(); }
            else if (lantern && i == 27) { block = glow(); }
            else if (!turret && m >= BELFRY_HALF - 1 && m < CORBEL_HALF && (i == 1 || i == 2 || i == 3 && n / 4 % 2 == 0)) { block = polished(); }
            else if (m < 16) {
                int half = 16 - 3 * ((i - 1) / 5);   // spire steps: 32, 26, 20, 14, 8 and 2 blocks across, 5 high each
                if (half > 0 && m < half) {
                    block = (i - 1) % 5 == 4 ? polished() : m == half - 1 && n == 0 ? pipe() : cube(x, z, dy, faceX, half - 1 - m, false, preview);
                } else if (half <= 0 && m < 1) { block = i <= 38 ? pipe() : i <= 42 ? glow() : null; }
            }
            if (block != null) { put(blocks, wx, floor + dy, wz, block); }
        }
        // Hanging spire under the keel: a corbel, then a stepped square pyramid stepping in by three blocks at a time.
        for (int i = 1; i <= depth; i++) {
            int half = i <= 2 ? TOWER_HALF + 1 : TOWER_HALF - 3 * ((i - 1) * 12 / depth);
            if (m >= half) { continue; }
            Block block;
            if (i <= 2) { block = polished(); }
            else if (half <= 3) { block = glow(); }
            else if (half == 9) { block = m == half - 1 ? pipe() : polished(); }   // the glowing box near the tip
            else if (m == half - 1 && n <= (preview ? 2 : 0) && half >= 6) { block = pipe(); }
            else { block = cube(x, z, HULL_KEEL - i, faceX, half - 1 - m, false, preview); }
            put(blocks, wx, floor + HULL_KEEL - i, wz, block);
        }
    }

    /**
     * Bulkhead: a wall across both halls on the radial line through a tower's centre, from the tower's faces out to
     * the band's walls, so the halls of neighbouring sectors only meet through the tower's doors.
     */
    private static void bulkhead(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int index, boolean preview) {
        double radians = Math.toRadians(TOWER_OFFSET + index * 360.0 / TOWERS);
        double across = -x * Math.sin(radians) + z * Math.cos(radians);
        if (Math.abs(across) >= 1.5 || !bandCell(Math.floorDiv(x, STEP), Math.floorDiv(z, STEP))) { return; }
        int base = (int) Math.floor(x * 0.16);   // the band's own deck height at this column (it is tilted)
        for (int dy = LOWER_BOTTOM; dy <= UPPER_TOP; dy++) {
            if (dy > LOWER_TOP && dy < UPPER_BOTTOM) { continue; }   // the middle floor is already solid
            put(blocks, wx, base + dy, wz, cube(x, z, dy, true, 1, false, preview));
        }
    }

    /** One cell of a tower below its roof line; null leaves the column as it is, air carves it out. */
    private static BlockState towerCell(int x, int z, int lx, int lz, int ix, int iz, int m, int n, boolean faceX, Direction out,
                                        int dy, int height, boolean preview) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int shaftTop = height - BELFRY_TALL - 4;
        // Banners and chains hang under the corbel below the belfry.
        if (!preview && dy == shaftTop - 1 && m == SHAFT_HALF && (n == 6 || n == 14)) {
            return (n == 6 ? Blocks.RED_WALL_BANNER : Blocks.BLACK_WALL_BANNER)
                    .defaultBlockState().setValue(net.minecraft.world.level.block.WallBannerBlock.FACING, out);
        }
        if (!preview && m == CORBEL_HALF - 1 && n == 18 && dy >= shaftTop - 5 && dy <= shaftTop + 1) {
            return Blocks.CHAIN.defaultBlockState();
        }
        // Outer half-width at this height, and the stairwell's.
        int half, inner;
        boolean ledge = false;
        if (dy <= BASE_TOP) { half = TOWER_HALF; inner = TOWER_HALF - TOWER_WALL; }
        else if (dy <= BASE_TOP + 3) { half = dy == BASE_TOP + 1 ? TOWER_HALF + 1 : TOWER_HALF + 2; inner = SHAFT_HALF - TOWER_WALL; ledge = true; }
        else if (dy <= shaftTop) { half = SHAFT_HALF; inner = SHAFT_HALF - TOWER_WALL; }
        else if (dy <= shaftTop + 3) { half = dy == shaftTop + 1 ? BELFRY_HALF : CORBEL_HALF; inner = SHAFT_HALF - TOWER_WALL; ledge = true; }
        else { half = BELFRY_HALF; inner = BELFRY_HALF - TOWER_WALL; }
        boolean belfry = dy > shaftTop + 3;
        boolean turret = belfry && ix >= TURRET_IN && iz >= TURRET_IN && m < CORBEL_HALF;
        if (m >= half && !turret) { return null; }
        if (dy == height) { return lx == LADDER_X && lz == 0 ? air : polished().defaultBlockState(); }   // roof, with a hatch
        // Stairwell: one ladder on a pillar, landings every 16 blocks.
        if (m < inner && dy >= LOWER_BOTTOM) {
            if (lx == LADDER_X && lz == 0) { return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST); }
            if (lx == LADDER_X - 1 && lz == 0) { return pillarBlock().defaultBlockState(); }
            boolean landing = dy == UPPER_BOTTOM - 1 || dy == 0 || dy > 0 && dy % 16 == 0;
            return landing ? pavement().defaultBlockState() : preview ? FILLER.defaultBlockState() : air;
        }
        // Gates onto the deck and into both halls, on all four sides.
        if (n <= 3 && (dy >= 1 && dy <= 8 || dy >= UPPER_BOTTOM && dy <= UPPER_BOTTOM + 7
                || dy >= LOWER_BOTTOM && dy <= LOWER_BOTTOM + 7)) { return air; }
        int line = preview ? 1 : 0;
        if (ledge) { return (m >= half - 2 ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
        if (turret) {
            boolean outer = preview ? m >= CORBEL_HALF - 4 : m == CORBEL_HALF - 1;
            boolean light = outer && n >= (preview ? 23 : 24) && n <= 26 && dy >= shaftTop + 10 && dy <= height - 6;
            return (light ? pipe() : cube(x, z, dy, faceX, CORBEL_HALF - 1 - m, false, preview)).defaultBlockState();
        }
        boolean outer = preview ? m >= half - TOWER_WALL : m == half - 1;
        if (dy >= 1 && dy <= BASE_TOP) {
            // Base: a huge recessed square of light, a carved trim, light plates at its corners and a line either side.
            int a = dy <= 26 ? 26 - dy : dy - 27, k = Math.max(n, a);
            if (k < 15) { return outer && !preview && m == half - 1 ? air : joint().defaultBlockState(); }
            if (k <= 17) { return (outer ? pipe() : polished()).defaultBlockState(); }
            if (k <= 20) { return (outer ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
            if (outer && Math.abs(n - 23) <= 1 && Math.abs(a - 23) <= 1) { return (n == 23 && a == 23 ? glow() : polished()).defaultBlockState(); }
            if (outer && n >= 27 && n <= 28 + line && a <= 14) { return pipe().defaultBlockState(); }
        } else if (dy > BASE_TOP && !belfry) {
            // Shaft: one line of light up the middle of each face.
            if (outer && n <= line && dy >= BASE_TOP + 6 && dy <= shaftTop - 5) { return pipe().defaultBlockState(); }
        } else if (belfry) {
            // Belfry: a huge square opening through every face, framed in light, carved trim and corner jewels.
            int mid = height - BELFRY_TALL / 2, a = dy < mid ? mid - 1 - dy : dy - mid, k = Math.max(n, a);
            if (k < 10) { return air; }
            if (k <= 12) { return (outer ? pipe() : polished()).defaultBlockState(); }
            if (k <= 15) { return (outer ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
            if (outer && Math.abs(n - 17) <= 1 && Math.abs(a - 17) <= 1) { return (n == 17 && a == 17 ? glow() : polished()).defaultBlockState(); }
        }
        return cube(x, z, dy, faceX, half - 1 - m, false, preview).defaultBlockState();
    }


    private static final int T12_HALF = STEP, T12_BASE_TOP = 40, T12_SHAFT_HALF = 16, T12_BELFRY_HALF = 18, T12_CORBEL_HALF = 20,
            T12_TURRET_IN = 14, T12_LADDER_X = -11;

    /** The version 12 towers (48 wide, on the bridges), kept only to recognise their untouched blocks when upgrading worlds. */
    private static void towerV12(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double theta, boolean preview) {
        int index = Math.floorMod((int) Math.round(theta / (360.0 / TOWERS)), TOWERS);
        double radians = Math.toRadians(index * 360.0 / TOWERS);
        // The footprint-grid corner nearest the centre line: the base covers the 2x2 footprint pixels around it.
        int cx = Math.round((float) (Math.cos(radians) * MID / STEP)) * STEP;
        int cz = Math.round((float) (Math.sin(radians) * MID / STEP)) * STEP;
        int lx = x - cx, lz = z - cz, reach = T12_HALF + 2;
        if (lx < -reach || lx >= reach || lz < -reach || lz >= reach) { return; }
        // Blocks from the axis: 0 for the two middle columns, T12_HALF - 1 on the base's outer faces.
        int ix = lx < 0 ? -lx - 1 : lx, iz = lz < 0 ? -lz - 1 : lz;
        int m = Math.max(ix, iz), n = Math.min(ix, iz);
        boolean faceX = ix >= iz;
        Direction out = faceX ? (lx >= 0 ? Direction.EAST : Direction.WEST) : (lz >= 0 ? Direction.SOUTH : Direction.NORTH);
        int floor = (int) Math.floor(cx * 0.16);
        int height = 112 + index % 2 * 24, depth = 120 + index % 3 * 24;
        for (int dy = HULL_KEEL; dy <= height; dy++) {
            BlockState state = towerCellV12(x, z, lx, lz, ix, iz, m, n, faceX, out, dy, height, preview);
            if (state == null) { continue; }
            if (state.isAir()) { clear(blocks, wx, floor + dy, wz); } else { putState(blocks, wx, floor + dy, wz, state); }
        }
        // Crown: cornice and parapet, four turret pinnacles with lanterns, a stepped central spire.
        boolean turret = ix >= T12_TURRET_IN && iz >= T12_TURRET_IN && m < T12_CORBEL_HALF;
        boolean pinnacle = ix >= 15 && ix <= 18 && iz >= 15 && iz <= 18;
        boolean lantern = ix >= 16 && ix <= 17 && iz >= 16 && iz <= 17;
        boolean pinnacleLight = ix == 18 && iz >= 16 && iz <= 17 || iz == 18 && ix >= 16 && ix <= 17;
        for (int i = 1; i <= 30; i++) {
            int dy = height + i;
            Block block = null;
            if (turret && i <= 3) { block = i == 3 ? polished() : cube(x, z, dy, faceX, T12_CORBEL_HALF - 1 - m, false, preview); }
            else if (pinnacle && i <= 12) { block = pinnacleLight && i >= 5 && i <= 10 ? pipe() : cube(x, z, dy, faceX, 18 - m, false, preview); }
            else if (lantern && i <= 14) { block = glow(); }
            else if (lantern && i <= 19) { block = pillarBlock(); }
            else if (lantern && i == 20) { block = glow(); }
            else if (!turret && m >= 17 && m < T12_CORBEL_HALF && (i == 1 || i == 2 || i == 3 && n / 3 % 2 == 0)) { block = polished(); }
            else if (m < 10) {
                int half = 10 - 2 * ((i - 1) / 4);   // spire steps: 20, 16, 12, 8 and 4 blocks across, 4 high each
                if (half > 0 && m < half) {
                    block = (i - 1) % 4 == 3 ? polished() : m == half - 1 && n == 0 ? pipe() : cube(x, z, dy, faceX, half - 1 - m, false, preview);
                } else if (half <= 0 && m < 1) { block = i <= 26 ? pipe() : i <= 29 ? glow() : null; }
            }
            if (block != null) { put(blocks, wx, floor + dy, wz, block); }
        }
        // Hanging spire under the keel: a corbel, then a stepped square pyramid stepping in by two blocks at a time.
        for (int i = 1; i <= depth; i++) {
            int half = i <= 2 ? T12_HALF + 1 : T12_HALF - 2 * ((i - 1) * 12 / depth);
            if (m >= half) { continue; }
            Block block;
            if (i <= 2) { block = polished(); }
            else if (half <= 2) { block = glow(); }
            else if (half == 6) { block = m == half - 1 ? pipe() : polished(); }   // the glowing box near the tip
            else if (m == half - 1 && n <= (preview ? 2 : 0) && half >= 4) { block = pipe(); }
            else { block = cube(x, z, HULL_KEEL - i, faceX, half - 1 - m, false, preview); }
            put(blocks, wx, floor + HULL_KEEL - i, wz, block);
        }
    }

    /** One cell of a tower below its roof line; null leaves the column as it is, air carves it out. */
    private static BlockState towerCellV12(int x, int z, int lx, int lz, int ix, int iz, int m, int n, boolean faceX, Direction out,
                                        int dy, int height, boolean preview) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int shaftTop = height - 44;
        // Banners and chains hang under the corbel below the belfry.
        if (!preview && dy == shaftTop - 1 && m == T12_SHAFT_HALF && n == 8) {
            return (Math.floorMod(lx + lz, 2) == 0 ? Blocks.RED_WALL_BANNER : Blocks.BLACK_WALL_BANNER)
                    .defaultBlockState().setValue(net.minecraft.world.level.block.WallBannerBlock.FACING, out);
        }
        if (!preview && m == T12_CORBEL_HALF - 1 && n == 11 && dy >= shaftTop - 3 && dy <= shaftTop + 1) {
            return Blocks.CHAIN.defaultBlockState();
        }
        // Outer half-width at this height, and the stairwell's.
        int half, inner;
        boolean ledge = false;
        if (dy <= T12_BASE_TOP) { half = T12_HALF; inner = T12_HALF - TOWER_WALL; }
        else if (dy <= T12_BASE_TOP + 3) { half = dy == T12_BASE_TOP + 1 ? T12_HALF + 1 : T12_HALF + 2; inner = T12_SHAFT_HALF - TOWER_WALL; ledge = true; }
        else if (dy <= shaftTop) { half = T12_SHAFT_HALF; inner = T12_SHAFT_HALF - TOWER_WALL; }
        else if (dy <= shaftTop + 3) { half = dy == shaftTop + 1 ? T12_BELFRY_HALF : T12_CORBEL_HALF; inner = T12_SHAFT_HALF - TOWER_WALL; ledge = true; }
        else { half = T12_BELFRY_HALF; inner = T12_BELFRY_HALF - TOWER_WALL; }
        boolean belfry = dy > shaftTop + 3;
        boolean turret = belfry && ix >= T12_TURRET_IN && iz >= T12_TURRET_IN && m < T12_CORBEL_HALF;
        if (m >= half && !turret) { return null; }
        if (dy == height) { return lx == T12_LADDER_X && lz == 0 ? air : polished().defaultBlockState(); }   // roof, with a hatch
        // Stairwell: one ladder on a pillar, landings every 16 blocks.
        if (m < inner && dy >= LOWER_BOTTOM) {
            if (lx == T12_LADDER_X && lz == 0) { return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST); }
            if (lx == T12_LADDER_X - 1 && lz == 0) { return pillarBlock().defaultBlockState(); }
            boolean landing = dy == UPPER_BOTTOM - 1 || dy == 0 || dy > 0 && dy % 16 == 0;
            return landing ? pavement().defaultBlockState() : preview ? FILLER.defaultBlockState() : air;
        }
        // Doors onto the deck and into both halls, on all four sides.
        if (n <= 2 && (dy >= 1 && dy <= 6 || dy >= UPPER_BOTTOM && dy <= UPPER_BOTTOM + 5
                || dy >= LOWER_BOTTOM && dy <= LOWER_BOTTOM + 5)) { return air; }
        int line = preview ? 1 : 0;
        if (ledge) { return (m >= half - 2 ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
        if (turret) {
            boolean outer = preview ? m >= T12_CORBEL_HALF - 4 : m == T12_CORBEL_HALF - 1;
            boolean light = outer && n >= (preview ? 15 : 16) && n <= 17 && dy >= shaftTop + 8 && dy <= height - 4;
            return (light ? pipe() : cube(x, z, dy, faceX, T12_CORBEL_HALF - 1 - m, false, preview)).defaultBlockState();
        }
        boolean outer = preview ? m >= half - TOWER_WALL : m == half - 1;
        if (dy >= 1 && dy <= T12_BASE_TOP) {
            // Base: a huge recessed square of light, a carved trim, light plates at its corners and a line either side.
            int a = dy <= 20 ? 20 - dy : dy - 21, k = Math.max(n, a);
            if (k < 10) { return outer && !preview && m == half - 1 ? air : joint().defaultBlockState(); }
            if (k <= 11) { return (outer ? pipe() : polished()).defaultBlockState(); }
            if (k <= 13) { return (outer ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
            if (outer && Math.abs(n - 15) <= 1 && Math.abs(a - 15) <= 1) { return (n == 15 && a == 15 ? glow() : polished()).defaultBlockState(); }
            if (outer && n >= 18 && n <= 18 + line && a <= 9) { return pipe().defaultBlockState(); }
        } else if (dy > T12_BASE_TOP && !belfry) {
            // Shaft: one line of light up the middle of each face.
            if (outer && n <= line && dy >= T12_BASE_TOP + 6 && dy <= shaftTop - 5) { return pipe().defaultBlockState(); }
        } else if (belfry) {
            // Belfry: a huge square opening through every face, framed in light, carved trim and corner jewels.
            int mid = height - 20, a = dy < mid ? mid - 1 - dy : dy - mid, k = Math.max(n, a);
            if (k < 7) { return air; }
            if (k <= 8) { return (outer ? pipe() : polished()).defaultBlockState(); }
            if (k <= 10) { return (outer ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview)).defaultBlockState(); }
            if (outer && n == 11 && a == 11) { return glow().defaultBlockState(); }
        }
        return cube(x, z, dy, faceX, half - 1 - m, false, preview).defaultBlockState();
    }

    /** The version 11 towers, kept only to recognise their untouched blocks when upgrading worlds. */
    private static void towerV11(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double theta, boolean preview) {
        int index = Math.floorMod((int) Math.round(theta / (360.0 / TOWERS)), TOWERS);
        double radians = Math.toRadians(index * 360.0 / TOWERS);
        // The footprint-grid corner nearest the centre line: the tower covers the 2x2 footprint pixels around it.
        int cx = Math.round((float) (Math.cos(radians) * MID / STEP)) * STEP;
        int cz = Math.round((float) (Math.sin(radians) * MID / STEP)) * STEP;
        int lx = x - cx, lz = z - cz;
        if (lx < -T12_HALF || lx >= T12_HALF || lz < -T12_HALF || lz >= T12_HALF) { return; }
        // Blocks from the axis: 0 for the four middle columns, T12_HALF - 1 on the outer faces.
        int ix = lx < 0 ? -lx - 1 : lx, iz = lz < 0 ? -lz - 1 : lz;
        int m = Math.max(ix, iz), n = Math.min(ix, iz);
        boolean faceX = ix >= iz;
        int floor = (int) Math.floor(cx * 0.16);
        int height = 112 + index % 2 * 24, depth = 120 + index % 3 * 24;
        boolean ladder = lx == -(T12_HALF - TOWER_WALL) && lz == 4;   // backed by the solid wall to its west
        for (int dy = HULL_KEEL; dy <= height; dy++) {
            BlockState state = towerCellV11(x, z, ix, iz, m, n, faceX, ladder, dy, height, preview);
            if (state == null) { continue; }
            if (state.isAir()) { clear(blocks, wx, floor + dy, wz); } else { putState(blocks, wx, floor + dy, wz, state); }
        }
        // Crown: blocky parapet, four glowing pinnacles and a stepped pyramid roof.
        int tipWidth = preview ? 2 : 1;
        for (int i = 1; i <= 40; i++) {
            int dy = height + i;
            Block block = null;
            boolean pinnacle = ix >= T12_HALF - 6 && iz >= T12_HALF - 6;
            boolean pinnacleCore = ix >= T12_HALF - 5 && ix <= T12_HALF - 2 && iz >= T12_HALF - 5 && iz <= T12_HALF - 2;
            if (pinnacle && i <= 16) { block = i == 16 ? polished() : pillarBlock(); }
            else if (pinnacleCore && i <= 24) { block = pipe(); }
            else if (pinnacleCore && i <= 27) { block = glow(); }
            else if (m >= T12_HALF - 2 && !pinnacle && (i == 1 || i <= 3 && n / 6 % 2 == 0)) { block = polished(); }
            else {
                int half = 16 - 4 * ((i - 1) / 6);   // roof steps: 32, 24, 16 and 8 blocks across, 6 high each
                if (half > 0 && m < half) { block = (i - 1) % 6 == 5 ? polished() : cube(x, z, dy, faceX, half - 1 - m, false, preview); }
                else if (half <= 0 && m < tipWidth) { block = i <= 34 ? pipe() : i <= 37 ? glow() : null; }
            }
            if (block != null) { put(blocks, wx, floor + dy, wz, block); }
        }
        // Hanging spire under the keel: a stepped square pyramid, its rim stepping in by two blocks at a time.
        for (int i = 1; i <= depth; i++) {
            int half = T12_HALF - 2 * ((i - 1) * 12 / depth);
            if (m >= half) { continue; }
            Block block;
            if (half <= 2) { block = glow(); }
            else if (m == half - 1 && n <= (preview ? 2 : 1) && half >= 4) { block = pipe(); }
            else { block = cube(x, z, HULL_KEEL - i, faceX, half - 1 - m, false, preview); }
            put(blocks, wx, floor + HULL_KEEL - i, wz, block);
        }
    }

    /** One cell of a tower's shaft; null leaves the column as it is, air carves it out. */
    private static BlockState towerCellV11(int x, int z, int ix, int iz, int m, int n, boolean faceX, boolean ladder,
                                        int dy, int height, boolean preview) {
        BlockState air = Blocks.AIR.defaultBlockState();
        boolean wall = m >= T12_HALF - TOWER_WALL;
        // The coarse preview samples every LOD_STEP blocks: lights there span the whole wall and four blocks across.
        boolean outer = preview ? wall : m == T12_HALF - 1;
        // Huge square opening, framed in light, through every face high on the shaft.
        int openTop = height - 37, openBottom = height - 56, frame = preview ? 4 : 2, half = 10;
        if (wall && n < half && dy >= openBottom && dy <= openTop) { return air; }
        if (wall && n < half + frame && dy >= openBottom - frame && dy <= openTop + frame) {
            return (outer ? pipe() : polished()).defaultBlockState();
        }
        // Doors onto the deck and into both halls, on all four sides.
        if (wall && n <= 2 && (dy >= 1 && dy <= 6 || dy >= UPPER_BOTTOM && dy <= UPPER_BOTTOM + 5
                || dy >= LOWER_BOTTOM && dy <= LOWER_BOTTOM + 5)) { return air; }
        if (!wall && dy >= LOWER_BOTTOM && dy < height) {
            if (ladder) { return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST); }
            boolean landing = dy == UPPER_BOTTOM - 1 || dy == 0 || dy > 0 && dy % 16 == 0;
            return landing ? pavement().defaultBlockState() : preview ? FILLER.defaultBlockState() : air;
        }
        if (dy == height) { return ladder ? air : polished().defaultBlockState(); }   // roof, with a hatch over the ladder
        // One line of light up the middle of each face, below the opening.
        if (outer && n <= (preview ? 2 : 1) && dy >= 8 && dy < openBottom - frame - 4) { return pipe().defaultBlockState(); }
        return cube(x, z, dy, faceX, T12_HALF - 1 - m, false, preview).defaultBlockState();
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

    /** The version 11 central platform, kept only to recognise its untouched blocks when upgrading worlds. */
    private static void platformV11(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double radius, double theta) {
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
    private static Map<Long, List<int[]>> debris(double[] gaps) {
        Random random = new Random(0x5A4D0A1L);
        Map<Long, List<int[]>> result = new HashMap<>();
        for (int i = 0; i < 420; i++) {
            double angle, radius; int lift, half;
            if (i < 160) {
                angle = gaps[i % gaps.length] + (random.nextDouble() - 0.5) * 2 * (GAP_HALF + 3);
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

    private static void debris(Map<BlockPos, BlockState> blocks, int wx, int wz, Map<Long, List<int[]>> debris) {
        var cubes = debris.get(ChunkPos.asLong(wx >> 4, wz >> 4));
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

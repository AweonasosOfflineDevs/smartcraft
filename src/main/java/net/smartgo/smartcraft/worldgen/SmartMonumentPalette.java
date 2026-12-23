package net.smartgo.smartcraft.worldgen;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Gives the inside of each sector its own colour, from version 18 on (docs/colores-sectores.md): once a sector is built,
 * its walls swap the Smart masonry for the sector's and its resonators for the sector's lights. Outside, nothing changes:
 * of the band's own walls only the innermost layer is touched. Floors, columns, furniture and the red pipes stay dark.
 * Lights set in the walls at regular steps let the colour be seen; the plant's wait for its valves, as all its lamps do.
 */
public final class SmartMonumentPalette {
    private SmartMonumentPalette() {}
    /** Masonry at least this high, on end, is a wall and not a floor or a piece of furniture. */
    private static final int WALL_HEIGHT = 5;

    /** The sector (1 to 8, or 0) a column of the ring belongs to, of those already built. */
    static int sector(int x, int z) { return sector(x, z, LAYOUT); }
    private static int sector(int x, int z, int layout) {
        return !inBandAt(x, z) ? 0 : SmartMonumentSectorOne.contains(x, z) ? 1 : SmartMonumentSectorTwo.contains(x, z) ? 2 : SmartMonumentSectorThree.contains(x, z) ? 3 : layout >= 19 && SmartMonumentSectorFour.contains(x, z) ? 4 : layout >= 20 && SmartMonumentSectorFive.contains(x, z) ? 5 : layout >= 21 && SmartMonumentSectorSix.contains(x, z) ? 6 : layout >= 22 && SmartMonumentSectorSeven.contains(x, z) ? 7 : layout >= 23 && SmartMonumentSectorEight.contains(x, z) ? 8 : 0;
    }
    /** The same, and the layer of wall that closes each sector's rooms at both ends, against the towers: 240 and 311 blocks from the axes. */
    private static int lined(int x, int z, int layout) {
        int sector = sector(x, z, layout), near = Math.min(x, z);
        if (sector > 0 || !inBandAt(x, z)) { return sector; }
        if (layout >= 19 && z > 0 && Math.min(-1 - x, z) == 311) { return 4; }
        if (layout >= 21 && x < 0 && z < 0 && Math.min(-1 - x, -1 - z) == 311) { return 6; }
        if (layout >= 23 && z < 0 && Math.min(x, -1 - z) == 311) { return 8; }
        if (layout >= 22 && z < -INNER / 2 && (x == 240 || x == -241)) { return 7; }
        if (layout >= 20 && x < -INNER / 2 && (z == 240 || z == -241)) { return 5; }
        return near == 311 ? 2 : x > z && (z == 240 || z == -241) ? 1 : z > x && (x == 240 || x == -241) ? 3 : 0;
    }
    static SectorColour colour(int sector) { return SectorColour.values()[sector - 1]; }
    /** The sector whose rooms are at this place in the world, or 0: also outside, over the deck and under the keel. */
    public static int sectorAt(double x, double y, double z) {
        int rx = (int) Math.floor(x) - CENTER.getX(), rz = (int) Math.floor(z) - CENTER.getZ(), dy = (int) Math.floor(y) - CENTER.getY() - (int) Math.floor(rx * 0.16);
        if (SmartMonumentSectorFour.inSphere(rx, (int) Math.floor(y) - CENTER.getY(), rz)) { return 4; }
        if (SmartMonumentSectorSix.inChamber(rx, (int) Math.floor(y) - CENTER.getY(), rz)) { return 6; }
        if (SmartMonumentSectorEight.onBridge(rx, (int) Math.floor(y) - CENTER.getY(), rz)) { return 8; }
        return dy > UPPER_TOP + 3 || dy < FLOOR_BOTTOM - 45 ? 0 : sector(rx, rz);
    }

    static void dress(Map<BlockPos, BlockState> blocks, ChunkPos chunk, int layout) {
        if (!SmartMonumentSectorOne.near(chunk) && !SmartMonumentSectorTwo.near(chunk) && !SmartMonumentSectorThree.near(chunk) && !(layout >= 19 && SmartMonumentSectorFour.near(chunk)) && !(layout >= 20 && SmartMonumentSectorFive.near(chunk)) && !(layout >= 21 && SmartMonumentSectorSix.near(chunk)) && !(layout >= 22 && SmartMonumentSectorSeven.near(chunk)) && !(layout >= 23 && SmartMonumentSectorEight.near(chunk))) { return; }
        Map<BlockPos, BlockState> changes = new HashMap<>();
        for (int wx = chunk.getMinBlockX(); wx <= chunk.getMaxBlockX(); wx++) {
            for (int wz = chunk.getMinBlockZ(); wz <= chunk.getMaxBlockZ(); wz++) {
                int x = wx - CENTER.getX(), z = wz - CENTER.getZ(), sector = lined(x, z, layout);
                if (sector == 0 || fromFaces(x, z) < WALL - 1 || sector == 8 && SmartMonumentSectorEight.underBridge(x, z)) { continue; }
                int base = (int) Math.floor(x * 0.16), low = base + FLOOR_BOTTOM;
                if (sector == 3) { low = Math.min(low, SmartMonumentSectorThree.lowest(x, z)); }
                if (sector == 4) { low = Math.min(low, SmartMonumentSectorFour.lowest(x, z)); }
                if (sector == 5) { low = Math.min(low, SmartMonumentSectorFive.lowest(x, z)); }
                if (sector == 6) { low = Math.min(low, SmartMonumentSectorSix.lowest(x, z)); }
                if (sector == 7) { low = Math.min(low, SmartMonumentSectorSeven.lowest(x, z)); }
                if (sector == 8) { low = Math.min(low, SmartMonumentSectorEight.lowest(x, z)); }
                column(blocks, changes, new BlockPos.MutableBlockPos(wx, 0, wz), CENTER.getY() + low, CENTER.getY() + base + UPPER_TOP, colour(sector));
            }
        }
        blocks.putAll(changes);
    }
    private static void column(Map<BlockPos, BlockState> blocks, Map<BlockPos, BlockState> changes, BlockPos.MutableBlockPos pos, int low, int high, SectorColour colour) {
        int run = 0;
        for (int y = low; y <= high + 1; y++) {
            BlockState state = y > high ? null : blocks.get(pos.setY(y));
            if (state != null && masonry(state)) { run++; continue; }
            // The first and the last block of the wall are the edges of a floor, a lintel or a ceiling: they stay dark.
            if (run >= WALL_HEIGHT) {
                for (int i = y - run + 1; i < y - 1; i++) {
                    BlockState was = blocks.get(pos.setY(i));
                    Block painted = painted(was.is(joint()) ? face(blocks, pos.immutable()) : was, colour);
                    if (painted == null) { continue; }
                    if (lamp(pos)) { painted = colour == SectorColour.TURQUOISE ? ModBlocks.SMART_LAMP.get() : colour.light(); }
                    changes.put(pos.immutable(), painted.defaultBlockState());
                }
            }
            run = 0;
            if (state != null && state.is(glow())) { changes.put(pos.setY(y).immutable(), colour.light().defaultBlockState()); }
        }
    }
    /** One light every 12 blocks along a wall, whichever way it runs, and every 12 up it, in staggered rows. */
    private static boolean lamp(BlockPos pos) {
        int x = pos.getX() - CENTER.getX(), y = pos.getY() - CENTER.getY(), z = pos.getZ() - CENTER.getZ(), row = Math.floorDiv(y, 8);
        return Math.floorMod(y, 8) == 5 && Math.floorMod(x + z + (row % 2 == 0 ? 0 : 6), 12) == 6;
    }
    /** The lights that {@link #dress} set in the plant's walls in this chunk. */
    static java.util.List<BlockPos> lamps(ChunkPos chunk) {
        return chunk(chunk).entrySet().stream().filter(cell -> cell.getValue().is(ModBlocks.SMART_LAMP.get()) && lamp(cell.getKey())).map(Map.Entry::getKey).toList();
    }
    /**
     * A wall that stands right on a joint plane of the giant-block lattice came out as a flat sheet of joint: this is
     * what its face should look like there. Anywhere else (the lattice's lines, the filling between rooms) it stays joint.
     */
    private static BlockState face(Map<BlockPos, BlockState> blocks, BlockPos pos) {
        int x = pos.getX() - CENTER.getX(), y = pos.getY() - CENTER.getY(), z = pos.getZ() - CENTER.getZ();
        boolean end = sector(x, z) == 0;   // the layer that closes a sector: always a face, though its room is in the next chunk
        for (boolean faceX : new boolean[]{true, false}) {
            if (Math.floorMod(faceX ? x : z, CUBE) != 0) { continue; }
            BlockPos beside = neighbour(pos, faceX ? 0 : 1, faceX ? 1 : 0), across = neighbour(pos, faceX ? 1 : 0, faceX ? 0 : 1);
            if (is(blocks, beside) && (end || !is(blocks, across))) { return cube(x, z, y, faceX, 0, false, false).defaultBlockState(); }
        }
        return joint().defaultBlockState();
    }
    /** The next column of the same chunk, off the lattice's planes: one step forwards or back. */
    private static BlockPos neighbour(BlockPos pos, int dx, int dz) {
        BlockPos next = pos.offset(dx, 0, dz);
        return next.getX() >> 4 == pos.getX() >> 4 && next.getZ() >> 4 == pos.getZ() >> 4 ? next : pos.offset(-dx, 0, -dz);
    }
    private static boolean is(Map<BlockPos, BlockState> blocks, BlockPos pos) { BlockState state = blocks.get(pos); return state != null && state.is(joint()); }
    private static boolean masonry(BlockState state) {
        return state.is(joint()) || state.is(bricks()) || state.is(polished()) || state.is(pavement()) || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get())
                || state.is(ModBlocks.SMART_FRACTURED_SOIL.get()) || state.is(ModBlocks.SMART_FRACTURED_STONE.get()) || state.is(ModBlocks.SMART_RUNE_BRICKS.get());
    }
    private static Block painted(BlockState state, SectorColour colour) {
        return state.is(polished()) ? colour.stone() : state.is(bricks()) ? colour.bricks()
                : state.is(pavement()) || state.is(ModBlocks.SMART_BROKEN_PAVEMENT.get()) ? colour.pavement() : null;
    }

    /**
     * After an upgrade, brings the lights of the plant up to date with the circuits that already ran there: the red ones
     * take its colour, and those new in the walls ({@code old} is the layout before) come on. Returns how many changed.
     */
    public static int relight(ServerLevel level, ChunkPos chunk, Map<BlockPos, BlockState> old, int circuits) {
        int changed = 0;
        if (circuits == 0) { return 0; }
        for (var cell : SmartMonumentSectorTwo.circuits(chunk)) {
            if ((circuits & 1 << cell.circuit()) == 0 || !cell.on().is(SectorColour.TURQUOISE.light())) { continue; }
            BlockState is = level.getBlockState(cell.pos()), was = old.get(cell.pos());
            if (is.is(glow()) || is == cell.off() && (was == null || !was.is(cell.off().getBlock()))) { level.setBlock(cell.pos(), cell.on(), 2); changed++; }
        }
        return changed;
    }
}

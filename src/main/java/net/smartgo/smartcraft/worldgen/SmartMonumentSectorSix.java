package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector VI, the Fractured Containment (docs/sector-6-contencion.md), from version 21 on: the band between the fifth
 * tower (202.5 degrees) and the sixth (247.5), broken in two by the gap at 225 degrees. What they kept there got out: in
 * the void between the halves stands the Rift, in what is left of the chamber that held it.
 *
 * The footprint is that of the laboratories seen in a mirror, so it shares their frame: X = -1 - x, Z = -1 - z, u runs
 * from each tower towards the gap and v across the band outwards. Half A (X = u, Z = v) hangs from the sixth tower, half B
 * (X = v, Z = u) from the fifth. Floating pieces lead from both halves to an island around the foot of the Rift.
 *
 * Four anchors close it. Circuits ("powered" cells switched by {@link net.smartgo.smartcraft.dimension.SmartContainment}):
 * 0 (on the island) its pieces join, 1 (over the chamber without gravity) nothing by itself, 2 (behind the portals) half
 * B's dead lamps come on, 3 (the one that has to be defended) half A's; 4 the Rift is gone, the cracks in the floors heal,
 * the floating pieces become two bridges and the cage on the island opens.
 */
public final class SmartMonumentSectorSix {
    private SmartMonumentSectorSix() {}

    public static final int ANCHORS = 4, LEAP = 0, GRAVITY = 1, PORTALS = 2, WAVE = 3;
    /** The Rift: its middle along X and Z, and the first free layer of the island at its foot. */
    static final int RIFT = 536, ISLE = -132;
    /** The piers end here; then five floating pieces, each PIECE long and two blocks from the next; the island begins at SHORE. */
    private static final int PIER = 484, PIECE = 5, PIECES = 5, SHORE = PIER + 3 + PIECES * (PIECE + 2);
    private static final int[] SIDEWAYS = {-1, 1, 0, 1, -1};
    private static final int[] U0 = {312, 362, 410}, U1 = {359, 407, 455}, V0 = {604, 556, 532}, V1 = {691, 643, 619};
    private static final int GATE_FIRST = 624, GATE_SECOND = 588, TORN = 482;

    /** A floor of one of the rooms: its half, which of the three, its first free layer, its height and its paving. */
    private record Room(boolean a, int r, int y, int high, int style) implements SmartMonumentFrame.Space {
        public int u0() { return U0[r]; } public int u1() { return U1[r]; } public int v0() { return V0[r]; } public int v1() { return V1[r]; } public boolean open() { return r == 2; }
        /** Where the crack in this floor runs. */
        int crack(int u) { return (v0() + v1()) / 2 + (int) Math.round(Math.sin(u * 0.17 + y) * 9 + Math.sin(u * 0.61 + y * 2) * 3); }
    }
    private static final Room[] ROOMS = {
            new Room(true, 0, -88, 22, 0), new Room(true, 0, -111, 19, 1), new Room(true, 0, -134, 19, 3), new Room(true, 0, -158, 20, 2),
            new Room(true, 1, -112, 38, 0), new Room(true, 1, -138, 22, 1), new Room(true, 1, -160, 18, 2),
            new Room(true, 2, -102, 20, 0), new Room(true, 2, -126, 20, 1), new Room(true, 2, -152, 22, 2),
            new Room(false, 0, -149, 30, 0), new Room(false, 0, -172, 18, 1), new Room(false, 0, -195, 18, 3), new Room(false, 0, -213, 14, 2),
            new Room(false, 1, -143, 30, 1), new Room(false, 1, -166, 19, 0), new Room(false, 1, -189, 19, 3), new Room(false, 1, -207, 14, 2),
            new Room(false, 2, -137, 28, 0), new Room(false, 2, -160, 19, 1), new Room(false, 2, -183, 19, 2)};
    private static final Room DEFENCE = ROOMS[3], WEIGHTLESS = ROOMS[4], MAZE = ROOMS[15];

    static boolean contains(int x, int z) { return SmartMonumentSectorTwo.contains(-1 - x, -1 - z); }
    public static boolean near(ChunkPos chunk) {
        int maxX = -1 - (chunk.getMinBlockX() - CENTER.getX()), minX = maxX - 15, maxZ = -1 - (chunk.getMinBlockZ() - CENTER.getZ()), minZ = maxZ - 15;
        if (maxX < 288 || maxZ < 288 || minX > 700 || minZ > 700) { return false; }
        return Math.hypot(maxX, maxZ) >= INNER - 40 && Math.hypot(Math.max(minX, 0), Math.max(minZ, 0)) <= RADIUS + MARGIN;
    }
    /** The lowest floor over this column (or over its walls): some are dug into the keel. */
    static int lowest(int x, int z) {
        int low = 0;
        for (Room room : ROOMS) {
            int u = -1 - (room.a ? x : z), v = -1 - (room.a ? z : x);
            if (u >= room.u0() - 1 && u <= room.u1() + 1 && v >= room.v0() - 1 && v <= room.v1() + 1) { low = Math.min(low, room.y - 2); }
        }
        return low;
    }
    /** Whether a place, relative to the ring's centre, is in what is left of the chamber around the Rift. */
    static boolean inChamber(int x, int y, int z) { return Math.abs(y - ISLE) < 48 && Math.hypot(-1 - x - RIFT + 0.5, -1 - z - RIFT + 0.5) < 30; }

    // ---------------------------------------------------------------- places the mission needs, in the world

    private static BlockPos place(boolean a, int u, int y, int v) { return CENTER.offset(-1 - (a ? u : v), y, -1 - (a ? v : u)); }
    /** The room without gravity: from here to its outer corner one floats; its two decks, and where each is open. */
    private static final int FLOAT_U = 374, FLOAT_V = 598, DECK_ONE = WEIGHTLESS.y + 12, DECK_TWO = WEIGHTLESS.y + 24;
    private static final int[] HOLE_ONE = {634, 641}, HOLE_TWO = {600, 607};
    private static final int[][] ANCHOR = {{RIFT + 8, ISLE + 1, RIFT + 8}, {391, DECK_TWO + 1, 638}, {400, MAZE.y + 1, 633}, {336, DEFENCE.y + 1, 648}};   // u, y, v
    public static BlockPos anchor(int index) { int[] at = ANCHOR[index]; return place(index != PORTALS, at[0], at[1], at[2]); }
    public static int anchorAt(BlockPos pos) {
        for (int i = 0; i < ANCHORS; i++) { if (anchor(i).equals(pos)) { return i; } }
        return -1;
    }
    public static BlockPos middle() { return place(true, RIFT, ISLE, RIFT); }
    /** One of the bars of the cage around the chests, and the place just inside. */
    public static BlockPos cage() { return place(true, RIFT - 5, ISLE, RIFT); }
    public static BlockPos hoard() { return place(true, RIFT - 3, ISLE, RIFT); }
    private static AABB space(Room r) { return new AABB(place(r.a, r.u0() - 1, r.y - 1, r.v0() - 1), place(r.a, r.u1() + 1, r.y + r.high, r.v1() + 1)); }
    /** The whole room without gravity, and the part of it where one goes up. */
    public static AABB weightless() { return space(WEIGHTLESS); }
    public static AABB lift() { return new AABB(place(true, FLOAT_U - 1, WEIGHTLESS.y - 1, FLOAT_V - 1), place(true, 407, WEIGHTLESS.y + 38, 643)); }
    /** The way up through it: the ground, below the first opening, both decks. */
    public static List<BlockPos> ascent() { return List.of(place(true, 390, WEIGHTLESS.y, 638), place(true, 390, DECK_ONE, 630), place(true, 390, DECK_ONE, 604), place(true, 390, DECK_TWO, 612)); }
    public static AABB defence() { return space(DEFENCE); }
    /** Where those who come for the last anchor appear. */
    public static List<BlockPos> breaches() { return List.of(place(true, 316, DEFENCE.y, 628), place(true, 316, DEFENCE.y, 668), place(true, 354, DEFENCE.y, 640), place(true, 354, DEFENCE.y, 670), place(true, 336, DEFENCE.y, 672), place(true, 336, DEFENCE.y, 622)); }
    /** Places by the cracks in the floors, where something may come through. */
    public static List<BlockPos> cracks() {
        List<BlockPos> cracks = new ArrayList<>();
        for (Room r : ROOMS) { if (r != WEIGHTLESS && r != MAZE) { for (int u : new int[]{r.u0() + 9, r.u0() + 23, r.u1() - 9}) { cracks.add(place(r.a, u, r.y, r.crack(u))); } } }
        return cracks;
    }
    /** Whether somebody falling here is between the halves; and the end of the pier they are nearest to. */
    public static boolean falls(double x, double y, double z) {
        double X = CENTER.getX() - x, Z = CENTER.getZ() - z, k = y - CENTER.getY();
        return k < -270 && k > -520 && X > 440 && Z > 440 && X < 660 && Z < 660;
    }
    public static BlockPos pier(double x, double z) { boolean a = CENTER.getX() - x < CENTER.getZ() - z; return place(a, 474, a ? -126 : -137, RIFT); }

    // The portals. Six closed cells, two by three; each has a portal at both ends. OUT is the corridor.
    private static final int OUT = 6;
    private static final int[][] LEADS = {{3, 1}, {0, 4}, {1, 5}, {OUT, 2}, {3, 0}, {OUT, OUT}};
    /** The end whose portal leads on: its frame is whole, the other's is cracked. */
    private static final int[] ONWARDS = {0, 1, 1, 1, 0, 0};
    private static int cellU(int cell) { return 386 + 14 * (cell % 2); }
    private static int cellV(int cell) { return 605 + 14 * (cell / 2); }
    /** Where one comes out in a cell, or in the corridor. */
    public static BlockPos arrival(int cell) { return cell == OUT ? place(false, 371, MAZE.y, 605) : place(false, cellU(cell) - 4, MAZE.y, cellV(cell)); }
    /** The middle of the foot of a portal: {@code side} 0 or 1 of a cell; of OUT there is only one. */
    public static BlockPos portal(int cell, int side) { return cell == OUT ? place(false, 378, MAZE.y, 605) : place(false, cellU(cell), MAZE.y, cellV(cell) + (side == 0 ? -6 : 6)); }
    public static int leads(int cell, int side) { return cell == OUT ? 0 : LEADS[cell][side]; }
    private static Map<BlockPos, Integer> portals;
    /** The cell a block of rift takes to, or -1 if it is not part of a portal. */
    public static synchronized int through(BlockPos pos) {
        if (portals == null) {
            portals = new java.util.HashMap<>();
            for (int cell = 0; cell <= OUT; cell++) {
                for (int side = 0; side < (cell == OUT ? 1 : 2); side++) {
                    BlockPos foot = portal(cell, side);
                    // Across: X in the cells (v is X there, and they open along v), Z in the corridor... in half B u runs along z.
                    for (int i = -1; i <= 1; i++) { for (int k = 0; k < 4; k++) { portals.put(cell == OUT ? foot.offset(i, k, 0) : foot.offset(0, k, i), leads(cell, side)); } }
                }
            }
        }
        return portals.getOrDefault(pos, -1);
    }

    public static List<SmartMonumentSectorTwo.Powered> circuits(ChunkPos chunk) {
        if (!near(chunk)) { return List.of(); }
        var canvas = new SmartMonumentCanvas(new java.util.HashMap<>(), chunk.getMinBlockX() - CENTER.getX(), chunk.getMaxBlockX() - CENTER.getX(),
                chunk.getMinBlockZ() - CENTER.getZ(), chunk.getMaxBlockZ() - CENTER.getZ(), 1);
        var cells = new java.util.LinkedHashMap<BlockPos, SmartMonumentSectorTwo.Powered>();
        canvas.record(cells);
        build(canvas);
        return List.copyOf(cells.values());
    }

    static void build(SmartMonumentCanvas c) {
        if (!c.touches(-701, -289, -701, -289)) { return; }
        for (Half h : new Half[]{new Half(c, true), new Half(c, false)}) {
            if (!c.preview()) {
                h.shell();
                c.clip(true);
                for (int i = 0; i < ROOMS.length; i++) { if (ROOMS[i].a == h.a) { h.carve(ROOMS[i]); h.drift(ROOMS[i], i); if (ROOMS[i] != WEIGHTLESS && ROOMS[i] != MAZE) { h.crack(ROOMS[i]); } } }
                h.torn();
                if (h.a) { h.lock(); h.suits(); h.stabilisers(); h.defended(); h.floating(); h.oddities(); h.pumps(); h.lookout(); h.quay(ROOMS[8]); h.cages(); }
                else { h.vestibule(); h.quarters(); h.workshop(); h.cistern(); h.upsideDown(); h.maze(); h.echoes(); h.collapse(); h.quay(ROOMS[18]); h.study(); h.depths(); }
                h.links();
                c.clip(false);
            }
            h.windows();
        }
        chamber(c);
        new Half(c, true).way(-126, -1); new Half(c, false).way(-137, 1);
        island(c);
    }

    private static BlockState b(Block block) { return block.defaultBlockState(); }
    private static BlockState violet() { return b(SectorColour.VIOLET.light()); }
    private static BlockState pane() { return b(Blocks.PURPLE_STAINED_GLASS); }
    private static BlockState rift() { return b(ModBlocks.SMART_RIFT.get()); }
    private static BlockState shattered() { return b(ModBlocks.SMART_FRACTURED_STONE.get()); }

    // ---------------------------------------------------------------- one half

    private static final class Half extends SmartMonumentFrame {
        Half(SmartMonumentCanvas c, boolean a) { super(c, a, true, SectorColour.VIOLET, Blocks.PURPLE_STAINED_GLASS); }
        /** A lamp that is dead until this half's anchor holds. */
        @Override void lit(int u, int y, int v) { power(u, y, v, a ? WAVE : PORTALS, light(), b(ModBlocks.SMART_LAMP.get())); }
        private void power(int u, int y, int v, int circuit, BlockState on, BlockState off) { c.power(x(u, v), y, z(u, v), circuit, on, off); }
        private boolean has(int u, int v) { return c.has(x(u, v), z(u, v)); }

        // ------------------------------------------------------------ structure

        /** The two halls are filled in up to where the ring is torn; the sliver beside the tower too. */
        void shell() {
            for (int x = Math.max(c.minX, -701); x <= Math.min(c.maxX, -289); x++) {
                for (int z = Math.max(c.minZ, -701); z <= Math.min(c.maxZ, -289); z++) {
                    int u = -1 - (a ? x : z), v = -1 - (a ? z : x);
                    if (u > v || u < 288 || u < 312 && v >= 624 || u > TORN || !interior(x, z) || toGap(x, z) <= (u < 456 ? 0 : hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 661) % 4)) { continue; }
                    int base = (int) Math.floor(x * 0.16);
                    c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
                }
            }
        }
        /** Past the last room every floor goes on until it breaks off over the void, behind a wall of shattered glass. */
        void torn() {
            for (int u = 456; u <= TORN; u++) {
                for (int v = V0[2]; v <= V1[2]; v++) {
                    if (!has(u, v)) { continue; }
                    int tear = toGap(x(u, v), z(u, v));
                    if (tear == 0) { continue; }
                    boolean gone = tear <= 1 + hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 661) % 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || r.r != 2) { continue; }
                        if (gone) { box(u, u, r.y - 2, r.y + r.high + 1, v, v, AIR); continue; }
                        box(u, u, r.y, r.y + r.high - 1, v, v, AIR);
                        set(u, r.y - 1, v, u > 466 && hash(u, v, r.y) % 5 == 0 ? shattered() : paving(u, v, 2, r.y));
                        if (u == 456) { for (int k = 0; k < r.high; k++) { set(u, r.y + k, v, k == 0 || v % 8 == 0 ? b(k == 4 && v % 8 == 0 ? glow() : polished()) : hash(v / 3, k / 3, r.y) % 5 < 3 ? AIR : pane()); } }
                    }
                }
            }
        }
        /** A crack across the floor, with the Rift's light in it until it is closed. */
        void crack(Room r) {
            for (int u = r.u0() + 2; u <= r.u1() - 2; u++) {
                int middle = r.crack(u), next = r.crack(u + 1), from = Math.min(middle, next), to = Math.max(middle, next);
                for (int v = from - 2; v <= to + 2; v++) {
                    if (!has(u, v)) { continue; }
                    boolean open = v >= from && v <= to;
                    if (open) { power(u, r.y - 1, v, ANCHORS, b(polished()), violet()); }
                    else if (hash(u, v, r.y) % 3 > 0) { set(u, r.y - 1, v, shattered()); }
                }
            }
        }
        /** Pieces of the building that no longer fall. */
        void drift(Room r, int salt) {
            if (r.high < 17 || r == WEIGHTLESS || r == MAZE) { return; }
            for (int i = r.u0() + 8; i <= r.u1() - 6; i += 11) {
                for (int j = r.v0() + 8; j <= r.v1() - 6; j += 11) {
                    int h = hash(i, j, salt + 610);
                    if (h % 5 > 1) { continue; }
                    int cu = i + h / 7 % 5 - 2, cv = j + h / 41 % 5 - 2, cy = r.y + 8 + h / 211 % Math.max(1, r.high - 13);
                    double size = 1.6 + h / 1009 % 3 * 0.7;
                    paint(cu - 3, cu + 3, cy - 3, cy + 2, cv - 3, cv + 3, (u, y, v) -> {
                        double d = Math.hypot(Math.hypot(u - cu, v - cv), (y - cy) * (y > cy ? 1.8 : 0.9));
                        return d > size - hash(u, y, v) % 3 * 0.3 ? null : u == cu && v == cv && y == cy - 1 ? violet() : y > cy - 1 ? b(polished()) : shattered();
                    });
                }
            }
        }
        void links() {
            if (a) {
                link(360, GATE_FIRST, -111, -112, 5, 8); link(360, GATE_FIRST, -134, -138, 5, 8); link(360, GATE_FIRST, -158, -160, 4, 7);
                link(408, GATE_SECOND, -112, -102, 6, 10); link(408, GATE_SECOND, -138, -126, 4, 8); link(408, GATE_SECOND, -160, -152, 4, 7);
                climb(318, 686, -158, -134, 1); climb(352, 605, -134, -111, -1); climb(318, 686, -111, -88, 1);
                climb(366, 638, -160, -138, 1); climb(400, 557, -138, -112, -1);
                climb(412, 613, -152, -126, 1); climb(446, 603, -126, -102, -1);
            } else {
                link(360, GATE_FIRST, -149, -143, 6, 10); link(360, GATE_FIRST, -172, -166, 4, 7); link(360, GATE_FIRST, -195, -189, 4, 7); link(360, GATE_FIRST, -213, -207, 3, 5);
                link(408, GATE_SECOND, -143, -137, 6, 10); link(408, GATE_SECOND, -166, -160, 4, 7); link(408, GATE_SECOND, -189, -183, 4, 7);
                climb(318, 686, -213, -195, 1); climb(352, 605, -195, -172, -1); climb(318, 686, -172, -149, 1);
                climb(366, 638, -207, -189, 1); climb(400, 557, -189, -166, -1); climb(366, 567, -166, -143, 1);
                climb(412, 613, -183, -160, 1); climb(446, 603, -160, -137, -1);
            }
        }
        /** Tall windows of red glass, as in the rest of the ring, wherever they clear the light strip outside and the floors inside. */
        void windows() {
            BlockState glass = c.preview() ? b(FILLER) : glass();
            int[][] outer = {{322, 692}, {344, 692}, {392, 644}, {418, 620}, {442, 620}}, inner = {{322, 600}, {344, 600}, {368, 552}, {392, 552}, {416, 528}};
            for (int[][] side : new int[][][]{outer, inner}) {
                for (int[] at : side) {
                    int u = at[0], v = at[1], strip = (int) Math.floor(x(u, v) * 0.16) - 43, room = side == outer ? v - 1 : v + 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || u < r.u0() || u > r.u1() || r.high < 15 || r == MAZE) { continue; }
                        for (int y1 : new int[]{r.y + 12, r.y + r.high - 4}) {
                            if (y1 - 10 <= strip + 5 && y1 + 1 >= strip - 5) { continue; }
                            paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? b(polished()) : pv == v + 1 || pv == v + 2 ? glass : AIR);
                            if (!c.preview()) { box(u, u + 5, y1 - 9, y1, room, room, AIR); }
                            break;
                        }
                    }
                }
            }
        }
        /** From the torn floor at {@code from}, a pier and five pieces adrift, each a block up or down, that end up as a bridge. */
        void way(int from, int dir) {
            for (int u = 456; u < SHORE; u++) {
                for (int v = RIFT - 5; v <= RIFT + 4; v++) {
                    if (!has(u, v)) { continue; }
                    int d = v < RIFT ? RIFT - 1 - v : v - RIFT;
                    if (u <= PIER) {
                        box(u, u, from, from + 6, v, v, AIR);
                        if (d <= 3) { set(u, from - 1, v, d == 0 && u % 6 == 2 ? c.preview() ? b(glow()) : light() : b(d == 3 ? pipe() : polished())); set(u, from - 2, v, d <= 1 || u % 8 < 2 ? metal() : null); }
                        else if (d == 4 && u < PIER - 3) { set(u, from - 1, v, metal()); set(u, from, v, u % 8 == 0 ? b(pillarBlock()) : c.preview() ? b(polished()) : glazing); if (u % 8 == 0) { set(u, from + 1, v, c.preview() ? b(glow()) : light()); } }
                        continue;
                    }
                    int k = u - PIER - 1, piece = k / (PIECE + 2), in = k % (PIECE + 2) - 2, y = piece == PIECES ? ISLE : from + dir * (piece + 1), off = piece == PIECES ? 0 : SIDEWAYS[piece];   // in < 0: the gap before the piece
                    box(u, u, y - 6, y + 6, v, v, AIR);
                    if (in >= 0) {
                        int away = Math.max(Math.abs(2 * (v - RIFT - off) + 1) / 2, Math.abs(in - 2));
                        for (int j = 1; j <= 5; j++) {
                            boolean solid = j == 1 ? v - RIFT - off >= -3 && v - RIFT - off <= 2 : away <= 3 - j / 2 && hash(u, j, v) % 5 > 0;
                            if (solid) { set(u, y - j, v, j == 1 ? b(in == 2 && away < 2 && v == RIFT + off ? c.preview() ? glow() : SectorColour.VIOLET.light() : hash(u, v, 63) % 4 == 0 ? ModBlocks.SMART_FRACTURED_STONE.get() : polished()) : j == 5 ? light() : shattered()); }
                        }
                    } else if (d <= 1 && !c.preview()) {
                        boolean second = in == -1;
                        int before = from + dir * piece, high = Math.max(y, before);
                        boolean step = y != before && (dir > 0 ? !second : second);
                        power(u, high - 1, v, ANCHORS, step ? stairs(dir > 0 ? fwd : back) : b(polished()), AIR);
                        power(u, high - 2, v, ANCHORS, b(pipe()), AIR);
                    }
                }
            }
        }

        // ------------------------------------------------------------ furniture

        /** The foot of an anchor. */
        private void anchor(int index) {
            int[] at = ANCHOR[index];
            box(at[0] - 1, at[0] + 1, at[1] - 1, at[1] - 1, at[2] - 1, at[2] + 1, slab()); set(at[0], at[1] - 1, at[2], polished());
            set(at[0], at[1], at[2], ModBlocks.SMART_ANCHOR.get());
        }
        /** A stabiliser: a column of metal with hoops of light, pointed. */
        private void pylon(int cu, int cv, int y, int high) {
            paint(cu - 2, cu + 2, y, y + high, cv - 2, cv + 2, (u, py, v) -> {
                int away = Math.abs(u - cu) + Math.abs(v - cv), k = py - y;
                if (k == 0) { return away <= 3 ? b(polished()) : null; }
                if (k >= high - 2) { return away == 0 ? k == high ? b(pipe()) : light() : away == 1 && k == high - 2 ? light() : null; }
                if (k % 5 == 0) { return away == 2 && u != cu && v != cv || away == 2 ? b(pipe()) : away < 2 ? light() : null; }
                return away == 0 ? b(joint()) : away == 1 ? metal() : null;
            });
        }
        /** A box of glass on dark edges, where something was kept; {@code torn} is how much of it is missing, out of ten. */
        private void box(int u0, int v0, int y, int size, int torn, Paint inside) {
            paint(u0, u0 + size, y, y + size, v0, v0 + size, (u, py, v) -> {
                int sides = (u == u0 || u == u0 + size ? 1 : 0) + (v == v0 || v == v0 + size ? 1 : 0) + (py == y || py == y + size ? 1 : 0);
                if (sides == 0) { return inside == null ? AIR : inside.at(u, py, v); }
                if (hash(u / 2, py / 2, v / 2) % 10 < torn && py > y) { return AIR; }
                return sides > 1 ? b(sides == 3 ? polished() : pipe()) : py == y ? metal() : glazing;
            });
        }

        // ------------------------------------------------------------ half A

        /** The way in from the sixth tower: three gates of hoops, desks and a gallery. */
        void lock() {
            Room r = ROOMS[0]; int y = r.y;
            for (int u = 322; u <= 338; u += 8) {
                paint(u, u + 1, y, y + 12, 650, 669, (pu, py, v) -> { double d = Math.hypot(v - 659.5, (py - y) * 1.0); return d > 8.6 && d < 10.3 ? (v + py) % 6 == 0 ? light() : b(pipe()) : null; });
            }
            for (int[] at : new int[][]{{344, 642}, {344, 676}}) { desk(at[0], at[0] + 12, at[1], y, at[1] < 660 ? in : out); }
            gallery(r, 11, 616, 318); shelves(326, 340, 604, y + 11, 4, 7); desk(344, 356, 607, y + 11, out);
            screen(326, 354, y + 9, y + 17, 691); pylon(316, 640, y, 14); pylon(316, 680, y, 14);
            bust(355, y, 652, back, 5); bust(355, y, 668, back, 9);
            lamp(330, y + 21, 632, 6); lamp(348, y + 21, 660, 4);
        }
        /** The suits they went down in, each in its case. Some are missing. */
        void suits() {
            int y = ROOMS[1].y;
            for (int v = 618; v <= 678; v += 10) { for (int u : new int[]{317, 326, 344}) { if (u < 340 || Math.abs(v - GATE_FIRST) > 9) { capsule(u, v, y, 7, hash(u, v, 5) % 4 == 0 ? 2 : 0, u < 330 ? fwd : back); } } }
            for (int v = 634; v <= 676; v += 6) { set(334, y, v, seat(back)); set(335, y, v, seat(fwd)); }
            crates(350, 357, 640, 650, y, 3, 611); lamp(335, y + 18, 650, 4);
        }
        void stabilisers() {
            int y = ROOMS[2].y;
            for (int v = 634; v <= 676; v += 14) { for (int u : new int[]{320, 336, 352}) { pylon(u, v, y, 15); } }
            for (int v : new int[]{641, 669}) { box(320, 352, y - 1, y - 1, v, v, light()); }
            desk(326, 340, 616, y, out); crates(316, 324, 612, 620, y, 3, 612);
        }
        /** The last anchor, in the middle of a ring of pillars: there is no wall to hide behind. */
        void defended() {
            int y = DEFENCE.y, cu = ANCHOR[WAVE][0], cv = ANCHOR[WAVE][2];
            paint(cu - 18, cu + 18, y - 1, y + 9, cv - 18, cv + 18, (u, py, v) -> {
                double d = Math.hypot(u - cu, v - cv); int k = py - y;
                if (k < 0) { return d < 17.5 && d > 16.2 || d < 5.4 && d > 4.2 ? light() : d < 16 ? b((u + v) % 2 == 0 ? polished() : pavement()) : null; }
                int turn = (int) Math.round(Math.atan2(v - cv, u - cu) * 4 / Math.PI);
                double off = Math.hypot(u - cu - Math.cos(turn * Math.PI / 4) * 13, v - cv - Math.sin(turn * Math.PI / 4) * 13), tall = 5 + hash(turn, cu, 9) % 5;
                return off < 1.5 && k < tall ? k == 3 ? light() : b(k == 0 ? polished() : pillarBlock()) : null;
            });
            anchor(WAVE);
            rubble(314, 330, 612, 624, y, 613); rubble(344, 358, 672, 684, y, 614);
        }
        /** The room without gravity: two decks of glass, open at opposite ends, and no stairs. */
        void floating() {
            Room r = WEIGHTLESS; int y = r.y;
            paint(FLOAT_U - 1, r.u1(), y - 1, y + r.high - 2, FLOAT_V - 1, r.v1(), (u, py, v) -> {
                boolean rim = u == FLOAT_U - 1 || v == FLOAT_V - 1; int k = py - y;
                if (k < 0) { return rim ? light() : (u + v) % 6 == 0 ? violet() : shattered(); }
                if (rim) { return u % 8 == 5 && v == FLOAT_V - 1 || v % 8 == 5 && u == FLOAT_U - 1 ? b(k % 6 == 4 ? glow() : pillarBlock()) : k < 8 ? AIR : k == 8 || k == 11 || k == 23 ? b(pipe()) : glazing; }
                if (k != 11 && k != 23) { return null; }
                int[] hole = k == 11 ? HOLE_ONE : HOLE_TWO;
                boolean inU = u >= 378 && u <= 403, inV = v >= hole[0] && v <= hole[1];
                if (inU && inV) { return AIR; }
                boolean edge = u >= 377 && u <= 404 && v >= hole[0] - 1 && v <= hole[1] + 1;
                return edge ? light() : u % 8 == 0 || v % 8 == 0 ? b(polished()) : glazing;
            });
            // Things that went up and stayed there.
            for (int[] at : new int[][]{{380, 618, 5}, {396, 610, 7}, {384, 606, 18}, {398, 622, 17}, {379, 626, 30}, {400, 616, 31}}) {
                int cu = at[0], cv = at[1], cy = y + at[2], kind = hash(cu, cv, 4) % 3;
                paint(cu - 1, cu + 1, cy, cy + 1, cv - 1, cv + 1, (u, py, v) -> kind == 0 ? b(ModBlocks.SMART_CRIMSON_PLANKS.get()) : kind == 1 ? py == cy ? shattered() : u == cu && v == cv ? violet() : null : u == cu || v == cv ? metal() : null);
            }
            anchor(GRAVITY);
            desk(364, 370, 606, y, out); screen(364, 370, y + 6, y + 14, 643); bust(366, y, 636, in, 17);
            lamp(368, y + 37, 580, 10); lamp(392, y + 37, 576, 8);
            shelves(384, 398, 566, y, 4, 615);
        }
        /** What they brought back, each in its box. */
        void oddities() {
            int y = ROOMS[5].y;
            for (int v = 566; v <= 626; v += 15) {
                for (int u : new int[]{367, 382}) {
                    int pu = u, pv = v, kind = hash(u, v, 616) % 5;
                    box(u, v, y, 8, kind == 0 ? 4 : 0, (qu, py, qv) -> {
                        int du = Math.abs(qu - pu - 4), dv = Math.abs(qv - pv - 4), k = py - y;
                        return switch (kind) {
                            case 0 -> k == 1 && hash(qu, qv, 3) % 3 == 0 ? shattered() : AIR;
                            case 1 -> du + dv + Math.abs(k - 4) <= 2 ? violet() : AIR;
                            case 2 -> du == 0 && dv == 0 ? k < 4 ? b(pillarBlock()) : k == 4 ? head(hero(hash(pu, pv, 8)), back) : AIR : AIR;
                            case 3 -> k == 7 && du + dv < 3 ? b(ModBlocks.SMART_CRUST.get()) : k == 6 && du == 0 && dv == 0 ? b(ModBlocks.SMART_CRIMSON_LOG.get()) : k == 5 && du + dv < 3 ? leaves() : AIR;   // grows downwards
                            default -> du == 0 && k > 1 && k < 7 && dv < 2 ? rift() : AIR;
                        };
                    });
                }
            }
            desk(394, 404, 620, y, in); lamp(400, y + 20, 610, 5);
        }
        void pumps() {
            int y = ROOMS[6].y;
            for (int v : new int[]{568, 606, 622}) { for (int u : new int[]{370, 384}) { rect(u, u, v, v, (x0, x1, z0, z1) -> c.tank(x0, y, z0, 3, 11, 8)); } }
            for (int v : new int[]{568, 606, 622}) { box(373, 381, y + 9, y + 9, v, v, pipe()); box(387, 407, y + 9, y + 9, v, v, pipe()); }
            crates(394, 404, 562, 572, y, 4, 617);
        }

        /** Where they watched the Rift from: scopes at the torn edge, desks behind. */
        void lookout() {
            Room r = ROOMS[7]; int y = r.y;
            for (int v = 546; v <= 594; v += 12) {
                int pv = v;
                box(446, 446, y, y + 2, v, v, pillarBlock()); set(446, y + 3, v, metal());
                for (int i = 0; i < 5; i++) { set(447 + i, y + 3 - i / 3, pv, i == 4 ? light() : b(pipe())); }
                set(443, y, v, seat(back));
            }
            for (int v = 540; v <= 576; v += 12) { desk(420, 434, v, y, out); }
            screen(414, 440, y + 6, y + 15, 619); bust(413, y, 550, fwd, 23); bust(413, y, 570, fwd, 24); lamp(428, y + 19, 556, 4);
        }
        /** The floor from which the way to the island starts. */
        void quay(Room r) {
            int y = r.y;
            for (int u = 416; u <= 448; u += 16) { pylon(u, 545, y, 13); }
            for (int u = 412; u <= 454; u += 3) { set(u, y - 1, RIFT - 1, light()); set(u, y - 1, RIFT, light()); }
            for (int v = 556; v <= 574; v += 9) { capsule(414, v, y, 9, hash(v, y, 2) % 5, fwd); }
            crates(424, 438, 556, 566, y, 4, 618); crates(442, 452, 572, 582, y, 3, 619);
            if (r.high > 24) { box(420, 578, y, 14, 4, (u, py, v) -> py == y + 1 && hash(u, v, 5) % 4 == 0 ? shattered() : AIR); }
            else { desk(422, 436, 584, y, in); }
            lamp(430, y + r.high - 1, 545, 4);
        }
        /** Cells of bars; whoever was inside went out through the walls. */
        void cages() {
            int y = ROOMS[9].y;
            for (int v = 540; v <= 588; v += 12) {
                for (int u : new int[]{420, 438}) {
                    if (u < 424 && Math.abs(v + 4 - GATE_SECOND) < 9) { continue; }
                    int pu = u, pv = v;
                    paint(u, u + 9, y, y + 7, v, v + 8, (qu, py, qv) -> {
                        boolean su = qu == pu || qu == pu + 9, sv = qv == pv || qv == pv + 8; int k = py - y;
                        if (!su && !sv) { return k == 7 ? b(polished()) : k == 0 && hash(qu, qv, 7) % 11 == 0 ? b(Blocks.BONE_BLOCK) : AIR; }
                        if (su && sv || k == 7) { return b(k == 7 ? pipe() : pillarBlock()); }
                        boolean hole = Math.hypot(sv ? qu - pu - 4.5 : qv - pv - 4, k - 1.5) < 2.7;
                        return hole ? AIR : b(ModBlocks.SMART_BARS.get()).setValue(SmartBarsBlock.AXIS, su == a ? Direction.Axis.X : Direction.Axis.Z); });
                }
            }
            rubble(412, 419, 540, 575, y, 620);
        }

        // ------------------------------------------------------------ half B

        /** The way in from the fifth tower, under the biggest box they had. It hangs from nothing. */
        void vestibule() {
            Room r = ROOMS[10]; int y = r.y;
            box(328, 652, y + 11, 15, 5, (u, py, v) -> { double d = Math.hypot(Math.hypot(u - 335.5, v - 659.5), py - y - 18.5); return d < 3.2 ? d < 2 ? violet() : shattered() : AIR; });
            for (int[] at : new int[][]{{322, 646}, {350, 646}, {322, 674}, {350, 674}}) { pylon(at[0], at[1], y, 17); }
            paint(326, 345, y - 1, y - 1, 650, 669, (u, py, v) -> { double d = Math.hypot(u - 335.5, v - 659.5); return d < 9.5 && d > 8.3 ? light() : null; });
            gallery(r, 12, 616, 350); shelves(316, 336, 604, y + 12, 4, 621); bust(344, y + 12, 607, out, 25);
            screen(318, 354, y + 14, y + 26, 691);
        }
        void quarters() {
            int y = ROOMS[11].y;
            for (int v = 634; v <= 676; v += 8) {
                for (int u : new int[]{316, 334}) {
                    for (int i = 0; i < 3; i++) { c.bed(x(u + i * 4, v), y, z(u + i * 4, v), out); set(u + i * 4 + 1, y, v + 1, barrel(Direction.UP)); set(u + i * 4 + 1, y + 1, v + 1, Blocks.LANTERN); }
                    box(u - 1, u + 10, y, y + 3, v + 3, v + 3, ModBlocks.SMART_CRIMSON_PLANKS.get()); box(u + 5, u + 6, y, y + 2, v + 3, v + 3, AIR);
                }
            }
            for (int u = 318; u <= 338; u += 5) { set(u, y, 618, table()); set(u, y + 1, 618, Blocks.LANTERN); set(u, y, 616, seat(in)); set(u, y, 620, seat(out)); }
        }
        /** Where the anchors were made: benches, and three that never worked. */
        void workshop() {
            int y = ROOMS[12].y;
            for (int v : new int[]{636, 676}) { bench(322, 346, v, y); }
            for (int u = 322; u <= 350; u += 14) { int pu = u; box(u - 2, u + 2, y, y, 654, 658, slab()); box(u - 1, u + 1, y, y, 655, 657, polished()); paint(u - 1, u + 1, y + 1, y + 6, 655, 657, (qu, py, v) -> Math.abs(qu - pu) + Math.abs(v - 656) <= 1 - Math.abs(py - y - 4) / 3 ? py == y + 4 ? shattered() : metal() : null); }
            crates(314, 322, 612, 622, y, 4, 622); lamp(336, y + 17, 656, 4);
        }
        void cistern() {
            int y = ROOMS[13].y;
            for (int v = 634; v <= 674; v += 12) { for (int u : new int[]{320, 334, 348}) { int half = 3; rect(u, u, v, v, (x0, x1, z0, z1) -> c.tank(x0, y, z0, half, 9, hash(v0(x0), v0(z0), 5) % 3 == 0 ? 2 : 7)); } }
            crates(318, 330, 612, 620, y, 3, 623);
        }
        private static int v0(int n) { return Math.floorDiv(n, 4); }
        /** A reading room as it should be, but on the ceiling; the lamps stand on the floor. */
        void upsideDown() {
            Room r = ROOMS[14]; int top = r.y + r.high - 2;
            for (int v = 580; v <= 634; v += 9) {
                for (int u : new int[]{372, 390}) {
                    paint(u, u + 12, top - 4, top, v, v + 1, (pu, py, pv) -> pu == u || pu == u + 12 ? b(ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get()) : py == top - 4 ? b(ModBlocks.SMART_CRIMSON_PLANKS.get()) : hash(pu, py, pv) % 6 == 0 ? glazing : b(Blocks.BOOKSHELF));
                }
            }
            for (int v = 584; v <= 630; v += 9) { for (int u : new int[]{374, 380, 392, 398}) { set(u, top, v, Blocks.CRIMSON_FENCE); set(u, top - 1, v, slab()); set(u + 2, top, v, seat(back).setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP)); } }
            for (int[] at : new int[][]{{372, 598}, {396, 598}, {372, 628}, {396, 628}}) {   // chandeliers, the wrong way up
                int cu = at[0], cv = at[1];
                box(cu, cu, r.y, r.y + 5, cv, cv, Blocks.CHAIN); paint(cu - 2, cu + 2, r.y + 6, r.y + 8, cv - 2, cv + 2, (u, py, v) -> { int d = Math.abs(u - cu) + Math.abs(v - cv); return d == 2 && py == r.y + 7 ? light() : d < 2 && py < r.y + 8 ? b(polished()) : null; });
            }
            for (int i = 0; i < 3; i++) { set(384, top - i, 612, i == 0 ? b(pillarBlock()) : i == 1 ? light() : null); }
            crates(396, 405, 634, 642, r.y, 3, 624);
        }
        /** Six closed cells, and portals from one to another. */
        void maze() {
            int y = MAZE.y;
            paint(379, 407, y, y + 9, 598, 640, (u, py, v) -> {
                boolean wall = u == 379 || u == 393 || u == 407 || (v - 598) % 14 == 0; int k = py - y;
                if (k == 9) { return wall ? b(polished()) : (u + v) % 5 == 0 ? light() : glazing; }
                return wall ? b(k == 0 || k == 8 ? pipe() : (u + v) % 7 == 0 && k == 4 ? glow() : bricks()) : null;
            });
            for (int cell = 0; cell < OUT; cell++) {
                int cu = cellU(cell), cv = cellV(cell);
                for (int side = 0; side < 2; side++) {
                    int v = cv + (side == 0 ? -6 : 6); boolean whole = ONWARDS[cell] == side || cell == 5;
                    paint(cu - 2, cu + 2, y, y + 4, v, v, (u, py, pv) -> Math.abs(u - cu) == 2 || py == y + 4 ? whole ? b(u == cu ? SectorColour.VIOLET.light() : pipe()) : hash(u, py, pv) % 3 == 0 ? b(ModBlocks.SMART_BROKEN_PAVEMENT.get()) : shattered() : rift());
                }
                switch (cell) {   // so that one knows where one is
                    case 0 -> { pylon(cu, cv, y, 7); }
                    case 1 -> { rect(cu, cu, cv, cv, (x0, x1, z0, z1) -> c.tank(x0, y, z0, 1, 5, 4)); }
                    case 2 -> { bust(cu, y, cv, back, 2); }
                    case 3 -> { shelves(cu - 1, cu + 3, cv, y, 4, 625); }
                    case 4 -> { capsule(cu + 1, cv, y, 7, 4, back); }
                    default -> { }
                }
            }
            // The one in the corridor.
            paint(378, 378, y, y + 4, 603, 607, (u, py, v) -> Math.abs(v - 605) == 2 || py == y + 4 ? b(v == 605 ? SectorColour.VIOLET.light() : pipe()) : rift());
            for (int u = 364; u <= 376; u += 3) { set(u, y - 1, 605, light()); }
            anchor(PORTALS);
            desk(364, 372, 636, y, in); capsule(366, 578, y, 9, 2, fwd); lamp(368, y + 18, 605, 5);
        }
        /** Frames for portals that lead nowhere any more. */
        void echoes() {
            int y = ROOMS[16].y;
            for (int v = 570; v <= 630; v += 12) {
                if (Math.abs(v - GATE_SECOND) < 5) { continue; }
                int pv = v; boolean alive = v == 606;
                paint(376, 394, y, y + 12, v, v + 1, (u, py, qv) -> { double d = Math.hypot(u - 385, py - y - 5); return d > 5.4 && d < 7.2 ? hash(u, py, pv) % 7 == 0 ? AIR : (u + py) % 6 == 0 ? light() : b(pipe()) : d <= 5.4 && alive && hash(u, py, 6) % 4 > 0 ? qv == pv ? shattered() : violet() : null; });
            }
            for (int v = 600; v <= 632; v += 8) { capsule(402, v, y, 8, hash(v, 1, 626) % 5, back); }
        }
        void collapse() {
            int y = ROOMS[17].y;
            rubble(376, 404, 560, 582, y, 627); rubble(364, 400, 606, 630, y, 628); crates(390, 404, 590, 600, y, 4, 629);
            for (int[] at : new int[][]{{372, 598}, {394, 616}}) { int cu = at[0], cv = at[1]; paint(cu - 2, cu + 9, y, y + 10, cv - 1, cv + 1, (u, py, v) -> Math.abs(u - cu - (py - y)) < 2 ? hash(u, py, v) % 5 == 0 ? shattered() : b(pillarBlock()) : null); }   // fallen columns
        }
        void study() {
            int y = ROOMS[19].y;
            for (int v : new int[]{546, 562}) { bench(418, 440, v, y); }
            vat(446, 548, y, 17, (u, py, v) -> { double d = Math.hypot(u - 445.5 - Math.sin(py * 0.7), v - 547.5 - Math.cos(py * 0.9)); return d < 1.7 ? rift() : AIR; });
            vat(444, 580, y, 17, (u, py, v) -> py == y + 2 && hash(u, v, 8) % 2 == 0 ? shattered() : AIR);
            shelves(414, 430, 576, y, 4, 630); screen(414, 440, y + 5, y + 14, 619);
        }
        /** The lowest floor: what the Rift does to stone when nobody stops it. */
        void depths() {
            int y = ROOMS[20].y;
            paint(414, 453, y - 1, y + 14, 538, 602, (u, py, v) -> {
                int cu = Math.floorDiv(u, 7), cv = Math.floorDiv(v, 7), cell = hash(cu, cv, 631), k = py - y;
                if (cell % 3 > 0 || u < 422 && Math.abs(v - GATE_SECOND) < 9) { return null; }
                double off = Math.hypot(Math.floorMod(u, 7) - 3 - k * (cell / 5 % 3 - 1) * 0.15, Math.floorMod(v, 7) - 3 - k * (cell / 17 % 3 - 1) * 0.15), tall = 5 + cell / 3 % 10;
                if (k < 0) { return off < 3 ? shattered() : null; }
                return k < tall && off < 2.4 * (1 - k / tall) + 0.4 ? off < 0.8 ? violet() : shattered() : null;
            });
        }
    }

    // ---------------------------------------------------------------- the void between the halves

    private static double fromPillar(double a, double b, double radius) {
        double turn = Math.toRadians(22.5 + 45 * Math.floor((Math.toDegrees(Math.atan2(b, a)) + 360) % 360 / 45));
        return Math.hypot(a - Math.cos(turn) * radius, b - Math.sin(turn) * radius);
    }
    /** What is left of the chamber: eight pillars, a hoop over them and another below, some glass, a lid and a foot. */
    private static void chamber(SmartMonumentCanvas c) {
        int from = -1 - (RIFT + 31), to = -1 - (RIFT - 32);
        c.paint(from, to, ISLE - 50, ISLE + 56, from, to, (x, y, z) -> {
            double a = -1 - x - RIFT + 0.5, b = -1 - z - RIFT + 0.5, r = Math.hypot(a, b);
            int k = y - ISLE, part = (int) Math.floor((Math.toDegrees(Math.atan2(b, a)) + 360) % 360 / 9);
            if (r > 30) { return null; }
            boolean path = k > -9 && k < 14 && (a < 0 && Math.abs(b) < 8 || b < 0 && Math.abs(a) < 8);
            for (int hoop : new int[]{-34, 38}) {
                if (Math.hypot(r - 27, k - hoop) < 2.2) { return hash(part, hoop, 640) % 6 == 0 ? null : part % 5 == 2 ? c.preview() ? b(glow()) : violet() : b(Math.abs(k - hoop) > 1 ? pipe() : polished()); }
            }
            if (k > -34 && k < 38) {
                double off = fromPillar(a, b, 27);
                if (off < 1.7) { return hash(part / 5, Math.floorDiv(k, 8), 641) % 4 == 0 ? hash(-1 - x, k, -1 - z) % 9 == 0 ? shattered() : null : Math.floorMod(k, 8) == 0 ? b(pipe()) : b(polished()); }
                if (!path && r > 26.4 && r < 27.5 && hash(part, Math.floorDiv(k, 5), 642) % 7 < 2) { return c.preview() ? null : hash(-1 - x, k, -1 - z) % 6 == 0 ? null : pane(); }
                return null;
            }
            int over = k > 0 ? k - 38 : -34 - k;   // the lid and the foot: ribs that close in, and a thick disc
            if (over >= 0 && over <= 12) {
                if (over >= 10 && r < 9.5) { return r < 5 && over == 10 ? c.preview() ? b(glow()) : violet() : b(r > 8.3 ? pipe() : bricks()); }
                double rib = Math.abs(r - 27 + over * 1.6);
                return rib < 1.8 && fromPillar(a, b, r) < 1.4 ? b(over % 4 == 0 ? pipe() : polished()) : null;
            }
            return null;
        });
    }
    /** The island and its cage, and the Rift through both. */
    private static void island(SmartMonumentCanvas c) {
        int from = -1 - (RIFT + 17), to = -1 - (RIFT - 18);
        if (!c.touches(from, to, from, to)) { return; }
        c.paint(from, to, ISLE - 9, ISLE + 6, from, to, (x, y, z) -> {
            double a = -1 - x - RIFT + 0.5, b = -1 - z - RIFT + 0.5, r = Math.hypot(a, b);
            int k = y - ISLE;
            if (r > 16.4) { return null; }
            if (k >= 0) { return AIR; }
            // Three breaks: between the two ways in, and on both sides of the anchor.
            boolean broken = false;
            for (int turn : new int[]{225, 120, 330}) { double dx = Math.cos(Math.toRadians(turn)), dz = Math.sin(Math.toRadians(turn)); broken |= a * dx + b * dz > 0 && Math.abs(a * dz - b * dx) < 1.25; }
            if (broken && r > 5.4) { return AIR; }
            if (k == -1) { return r > 15.4 ? b(pipe()) : r > 6.4 && r < 7.4 ? c.preview() ? b(glow()) : violet() : hash(-1 - x, -1 - z, 643) % 6 == 0 ? shattered() : b(polished()); }
            return r < 16.4 + k * 1.3 - hash(-1 - x, k, -1 - z) % 3 && r > -k * 0.4 ? hash(-1 - x, k, -1 - z) % 11 == 0 && !c.preview() ? violet() : b(k > -4 ? bricks() : joint()) : null;
        });
        for (int x = Math.max(c.minX, from); x <= Math.min(c.maxX, to); x++) {
            for (int z = Math.max(c.minZ, from); z <= Math.min(c.maxZ, to); z++) {
                double a = -1 - x - RIFT + 0.5, b = -1 - z - RIFT + 0.5, r = Math.hypot(a, b);
                if (!c.preview() && r > 5.4 && r < 15.4) {   // the breaks close with the anchor there
                    for (int turn : new int[]{225, 120, 330}) { double dx = Math.cos(Math.toRadians(turn)), dz = Math.sin(Math.toRadians(turn)); if (a * dx + b * dz > 0 && Math.abs(a * dz - b * dx) < 1.25) { c.power(x, ISLE - 1, z, LEAP, b(metal().getBlock()), AIR); } }
                }
                // Not in the distant mesh: that never changes, and gives way to real blocks only where it finds some.
                if (c.preview()) { continue; }
                // The Rift: a blade of light, thin one way and wide the other, twisting as it goes up.
                for (int k = -72; k <= 78; k++) {
                    if (k >= -9 && k <= 5) { continue; }
                    double t = (k - 3) / 76.0, wide = 7.5 * (1 - t * t), bend = Math.sin(k * 0.21) * 1.6 + Math.sin(k * 0.67) * 0.7, turn = 0.8 + k * 0.012;
                    double p = a * Math.cos(turn) + b * Math.sin(turn) - bend, q = b * Math.cos(turn) - a * Math.sin(turn) - bend * 0.4;
                    if (Math.abs(p) > wide || Math.abs(q) > wide * 0.32 + 0.3) { continue; }
                    boolean edge = Math.abs(p) > wide - 1.3 || Math.abs(q) > wide * 0.32 - 0.5;
                    c.power(x, ISLE + k, z, ANCHORS, AIR, edge && hash(x, k, z) % 3 > 0 ? violet() : rift());
                }
                if (r > 5.4) { continue; }
                // The cage.
                for (int k = 0; k <= 5; k++) {
                    int y = ISLE + k;
                    if (k == 5) { c.set(x, y, z, r > 3.9 ? b(pipe()) : b(polished())); }
                    else if (r > 3.9) { c.power(x, y, z, ANCHORS, AIR, b(ModBlocks.SMART_SEALED_BARS.get()).setValue(SmartBarsBlock.AXIS, Math.abs(a) > Math.abs(b) ? Direction.Axis.X : Direction.Axis.Z)); }
                    else { c.set(x, y, z, r < 1 ? k == 2 ? violet() : b(pillarBlock()) : AIR); }
                }
                c.set(x, ISLE - 1, z, r < 1 ? b(polished()) : r > 3.9 ? b(pipe()) : violet());
            }
        }
        if (c.preview()) { return; }
        int cx = -1 - RIFT;
        c.set(cx + 3, ISLE, cx, chest(Direction.EAST)); c.set(cx - 2, ISLE, cx, chest(Direction.WEST)); c.set(cx, ISLE, cx + 3, chest(Direction.SOUTH)); c.set(cx, ISLE, cx - 2, chest(Direction.NORTH));
        new Half(c, true).anchor(LEAP);
    }
}

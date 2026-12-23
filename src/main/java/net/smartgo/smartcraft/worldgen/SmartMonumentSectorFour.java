package net.smartgo.smartcraft.worldgen;

import java.util.List;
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
import net.smartgo.smartcraft.block.custom.SmartSampleBlock;
import net.smartgo.smartcraft.block.custom.SmartSynthesizerBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector IV, the Laboratories (docs/sector-4-laboratorios.md), from version 19 on: the band between the third tower
 * (112.5 degrees) and the fourth (157.5), broken in two by the gap at 135 degrees, where whatever they were doing here
 * went wrong.
 *
 * The footprint is that of the plant (SmartMonumentSectorTwo) seen in a mirror, so it shares its frame: X = -1 - x, u
 * runs from each tower towards the gap and v across the band outwards. Half A (X = u, z = v) hangs from the third tower,
 * half B (X = v, z = u) from the fourth. Each half has three rooms along u, and each room three or four floors one over
 * the other ({@link #ROOMS}), some with a gallery halfway up. In the void between the halves floats the containment
 * sphere, with three decks and four bridges.
 *
 * Three samples, each behind its own danger, go into the synthesizer in the sphere. Circuits ("powered" cells switched by
 * {@link net.smartgo.smartcraft.dimension.SmartLabs}): 0 the Darkgocum drains and half A's dead lamps come on, 1 the gas
 * is gone and half B's come on, 2 nothing by itself, 3 the cage around the sphere's core opens.
 */
public final class SmartMonumentSectorFour {
    private SmartMonumentSectorFour() {}

    public static final int SAMPLES = 3;
    /** The sphere: its middle along X and z, the first free layer of its middle deck (its centre) and its radius. */
    static final int SPHERE = 536, MIDDLE = -127, REACH = 26, UPPER_DECK = MIDDLE + 15, LOWER_DECK = MIDDLE - 15;
    private static final int[] U0 = {312, 362, 410}, U1 = {359, 407, 455}, V0 = {604, 556, 532}, V1 = {691, 643, 619};
    private static final int GATE_FIRST = 624, GATE_SECOND = 588, TORN = 482;

    /** A floor of one of the rooms: its half, which of the three, its first free layer, its height and its paving. */
    private record Room(boolean a, int r, int y, int high, int style) implements SmartMonumentFrame.Space {
        public int u0() { return U0[r]; } public int u1() { return U1[r]; } public int v0() { return V0[r]; } public int v1() { return V1[r]; } public boolean open() { return r == 2; }
    }
    private static final Room[] ROOMS = {
            new Room(true, 0, -88, 22, 0), new Room(true, 0, -99, 7, 1), new Room(true, 0, -111, 8, 2), new Room(true, 0, -134, 19, 1),
            new Room(true, 1, -94, 20, 0), new Room(true, 1, -110, 12, 3), new Room(true, 1, -125, 11, 1), new Room(true, 1, -142, 13, 2),
            new Room(true, 2, -102, 20, 0), new Room(true, 2, -120, 14, 1), new Room(true, 2, -150, 26, 2),
            new Room(false, 0, -149, 30, 0), new Room(false, 0, -161, 8, 1), new Room(false, 0, -173, 8, 0), new Room(false, 0, -195, 18, 2),
            new Room(false, 1, -143, 30, 0), new Room(false, 1, -160, 13, 1), new Room(false, 1, -176, 12, 2), new Room(false, 1, -189, 9, 2),
            new Room(false, 2, -137, 28, 2), new Room(false, 2, -154, 13, 1), new Room(false, 2, -170, 12, 2), new Room(false, 2, -185, 11, 2)};

    static boolean contains(int x, int z) { return SmartMonumentSectorTwo.contains(-1 - x, z); }
    public static boolean near(ChunkPos chunk) {
        int maxX = -1 - (chunk.getMinBlockX() - CENTER.getX()), minX = maxX - 15, minZ = chunk.getMinBlockZ() - CENTER.getZ(), maxZ = minZ + 15;
        if (maxX < 288 || maxZ < 288 || minX > 700 || minZ > 700) { return false; }
        return Math.hypot(maxX, maxZ) >= INNER - 40 && Math.hypot(Math.max(minX, 0), Math.max(minZ, 0)) <= RADIUS + MARGIN;
    }
    /** The lowest floor over this column (or over its walls): half B's are dug into the keel. */
    static int lowest(int x, int z) {
        int low = 0;
        for (Room room : ROOMS) {
            int u = room.a ? -1 - x : z, v = room.a ? z : -1 - x;
            if (u >= room.u0() - 1 && u <= room.u1() + 1 && v >= room.v0() - 1 && v <= room.v1() + 1) { low = Math.min(low, room.y - 2); }
        }
        return low;
    }
    /** Whether a place, relative to the ring's centre, is inside the sphere. */
    static boolean inSphere(int x, int y, int z) { return radius(-1 - x, y, z) <= REACH; }
    private static double radius(int X, int y, int z) { return Math.hypot(Math.hypot(X - SPHERE + 0.5, z - SPHERE + 0.5), y - MIDDLE + 0.5); }

    // ---------------------------------------------------------------- places the mission needs, in the world

    private static final int[][] RACKS = {{434, -149, 559}, {384, -175, 575}, {336, -194, 622}};   // u, y, v
    /** The rack that holds sample {@code index}: Darkgocum (half A), gas and mutant (half B). */
    public static BlockPos rack(int index) { int[] at = RACKS[index]; return place(index == 0, at[0], at[1], at[2]); }
    public static int rackAt(BlockPos pos) {
        for (int i = 0; i < SAMPLES; i++) { if (rack(i).equals(pos)) { return i; } }
        return -1;
    }
    private static BlockPos place(boolean a, int u, int y, int v) { return CENTER.offset(a ? -1 - u : -1 - v, y, a ? v : u); }
    public static BlockPos synthesizer() { return CENTER.offset(-1 - SPHERE, MIDDLE + 1, SPHERE - 9); }
    public static BlockPos middle() { return CENTER.offset(-1 - SPHERE, MIDDLE, SPHERE); }
    /** One of the bars of the core's cage. */
    public static BlockPos cage() { return CENTER.offset(-1 - SPHERE, LOWER_DECK, SPHERE - 5); }
    /** The room the gas fills until its sample is delivered. */
    public static AABB gas() { return new AABB(place(false, 362, -176, 643), place(false, 408, -164, 555)); }
    /** Where the mutant sample's keepers get out. */
    public static List<BlockPos> specimens() { return List.of(place(false, 328, -194, 614), place(false, 328, -194, 630), place(false, 344, -194, 614), place(false, 344, -194, 630)); }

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
        if (!c.touches(-701, -289, 288, 700)) { return; }
        for (Half h : new Half[]{new Half(c, true), new Half(c, false)}) {
            if (!c.preview()) {
                h.shell();
                c.clip(true);
                for (Room room : ROOMS) { if (room.a == h.a) { h.carve(room); } }
                h.torn();
                if (h.a) { h.reception(); h.lockers(); h.archive(); h.store(); h.laboratory(); h.crops(); h.terrariums(); h.containment(); h.lookout(); h.cryogenics(); h.pit(); }
                else { h.transformation(); h.surgery(); h.quarters(); h.mutants(); h.collider(); h.controls(); h.gasChamber(); h.waste(); h.groundZero(); h.airlock(); h.cages(); h.escape(); }
                h.links();
                c.clip(false);
            }
            h.windows();
        }
        sphere(c);
        new Half(c, true).leg(-102, UPPER_DECK); new Half(c, true).leg(-150, LOWER_DECK);
        new Half(c, false).leg(-137, MIDDLE); new Half(c, false).leg(-154, LOWER_DECK);
        if (!c.preview()) { sphereInside(c); }
    }

    private static BlockState b(Block block) { return block.defaultBlockState(); }
    private static BlockState green() { return b(SectorColour.TOXIC.light()); }
    private static BlockState glazing() { return b(Blocks.LIME_STAINED_GLASS); }
    private static BlockState gocum() { return b(ModBlocks.DARKGOCUM.get()); }
    private static BlockState off() { return b(ModBlocks.SMART_LAMP.get()); }

    // ---------------------------------------------------------------- one half

    private static final class Half extends SmartMonumentFrame {
        Half(SmartMonumentCanvas c, boolean a) { super(c, a, SectorColour.TOXIC, Blocks.LIME_STAINED_GLASS); }
        /** A lamp that is dead until this half's circuit runs. */
        @Override void lit(int u, int y, int v) { c.power(x(u, v), y, z(u, v), a ? 0 : 1, green(), off()); }

        // ------------------------------------------------------------ rooms

        /** The two halls are filled in up to where the ring is torn; the sliver beside the tower too. */
        void shell() {
            for (int x = Math.max(c.minX, -701); x <= Math.min(c.maxX, -289); x++) {
                for (int z = Math.max(c.minZ, 288); z <= Math.min(c.maxZ, 700); z++) {
                    int u = a ? -1 - x : z, v = a ? z : -1 - x;
                    if (u > v || u < 288 || u < 312 && v >= 624 || u > TORN || !interior(x, z) || toGap(x, z) <= (u < 456 ? 0 : hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 641) % 4)) { continue; }
                    int base = (int) Math.floor(x * 0.16);
                    c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
                }
            }
        }
        /** Past the last room every floor goes on until it breaks off over the void, behind a wall of shattered glass. */
        void torn() {
            for (int u = 456; u <= TORN; u++) {
                for (int v = V0[2]; v <= V1[2]; v++) {
                    if (!c.has(x(u, v), z(u, v))) { continue; }
                    int tear = toGap(x(u, v), z(u, v));
                    if (tear == 0) { continue; }
                    boolean gone = tear <= 1 + hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 641) % 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || r.r != 2) { continue; }
                        if (gone) { box(u, u, r.y - 2, r.y + r.high + 1, v, v, AIR); continue; }
                        box(u, u, r.y, r.y + r.high - 1, v, v, AIR);
                        set(u, r.y - 1, v, paving(u, v, 2, r.y));
                        if (u == 456) {
                            for (int k = 0; k < r.high; k++) {
                                set(u, r.y + k, v, k == 0 || v % 8 == 0 ? b(k == 4 && v % 8 == 0 ? glow() : polished()) : hash(v / 3, k / 3, r.y) % 5 < 2 ? AIR : glazing());
                            }
                        }
                    }
                }
            }
        }
        void links() {
            // Along each half, floor to floor.
            if (a) {
                link(360, GATE_FIRST, -88, -94, 6, 10); link(360, GATE_FIRST, -111, -110, 3, 5); link(360, GATE_FIRST, -134, -142, 4, 4);
                link(408, GATE_SECOND, -94, -102, 6, 10); link(408, GATE_SECOND, -110, -120, 3, 4); link(408, GATE_SECOND, -142, -150, 4, 8);
                climb(330, 686, -134, -111, 1); climb(346, 605, -111, -99, -1); climb(330, 686, -99, -88, 1);
                climb(366, 638, -142, -125, 1); climb(402, 557, -125, -110, -1); climb(366, 638, -110, -94, 1);
                climb(412, 613, -150, -120, 1); climb(446, 603, -120, -102, -1);
            } else {
                link(360, GATE_FIRST, -149, -143, 6, 10); link(360, GATE_FIRST, -161, -160, 3, 5); link(360, GATE_FIRST, -173, -176, 3, 5); link(360, GATE_FIRST, -195, -189, 4, 5);
                link(408, GATE_SECOND, -143, -137, 6, 10); link(408, GATE_SECOND, -160, -154, 3, 5); link(408, GATE_SECOND, -176, -170, 3, 5); link(408, GATE_SECOND, -189, -185, 3, 4);
                climb(330, 686, -195, -173, 1); climb(346, 605, -173, -161, -1); climb(330, 686, -161, -149, 1);
                climb(368, 638, -189, -176, 1); climb(400, 557, -176, -160, -1); climb(368, 638, -160, -143, 1);
                climb(416, 613, -185, -170, 1); climb(446, 603, -170, -154, -1); climb(416, 613, -154, -137, 1);
            }
        }
        /** Tall windows of red glass, as in the rest of the ring, wherever they clear the light strip outside and the floors inside. */
        void windows() {
            BlockState pane = c.preview() ? b(FILLER) : glass();
            int[][] outer = {{322, 692}, {344, 692}, {392, 644}, {418, 620}, {442, 620}}, inner = {{322, 600}, {344, 600}, {368, 552}, {392, 552}, {416, 528}};
            for (int[][] side : new int[][][]{outer, inner}) {
                for (int[] at : side) {
                    int u = at[0], v = at[1], strip = (int) Math.floor(x(u, v) * 0.16) - 43, room = side == outer ? v - 1 : v + 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || u < r.u0() || u > r.u1() || r.high < 13) { continue; }
                        for (int y1 : new int[]{r.y + 12, r.y + r.high - 4}) {
                            if (y1 - 10 <= strip + 5 && y1 + 1 >= strip - 5) { continue; }
                            paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? b(polished()) : pv == v + 1 || pv == v + 2 ? pane : AIR);
                            if (!c.preview()) { box(u, u + 5, y1 - 9, y1, room, room, AIR); }
                            break;
                        }
                    }
                }
            }
        }
        /** A bridge from a torn floor to a deck of the sphere, with glass sides. */
        void leg(int from, int to) {
            int steps = Math.abs(from - to), dir = Integer.signum(to - from), every = 50 / steps;
            for (int u = 456; u <= SPHERE - 14; u++) {
                for (int v = SPHERE - 5; v <= SPHERE + 4; v++) {
                    int x = x(u, v), z = z(u, v);
                    if (!c.has(x, z)) { continue; }
                    int d = v < SPHERE ? SPHERE - 1 - v : v - SPHERE, k = Math.floorDiv(u - 457, every) + 1, y = from + dir * Math.max(0, Math.min(steps, k));
                    boolean inside = radius(-1 - x, y, z) <= REACH - 1.3, step = u >= 457 && k <= steps && Math.floorMod(u - 457, every) == 0;
                    if (inside) { continue; }
                    if (d <= 3) {
                        c.air(x, x, y, y + 6, z, z);
                        set(u, y - 1, v, d == 0 && u % 6 == 2 ? c.preview() ? b(glow()) : green() : b(d == 3 ? pipe() : polished()));
                        if (step) { if (dir < 0) { set(u, y, v, stairs(back)); } else { set(u, y - 1, v, stairs(fwd)); } }
                        if (d <= 1 || u % 8 < 2) { set(u, y - 2, v, u % 8 < 2 ? b(polished()) : metal()); }
                    } else if (d == 4) {
                        boolean post = u % 8 == 0;
                        set(u, y - 1, v, metal()); set(u, y, v, post ? b(pillarBlock()) : c.preview() ? b(polished()) : glazing());
                        set(u, y + 1, v, post ? c.preview() ? b(glow()) : green() : null);
                        if (u % 8 < 2) { set(u, y - 2, v, polished()); }
                    }
                }
            }
        }

        // ------------------------------------------------------------ furniture

        private void rack(int index) {
            int[] at = RACKS[index];
            box(at[0] - 1, at[0] + 1, at[1] - 1, at[1] - 1, at[2] - 1, at[2] + 1, slab()); set(at[0], at[1] - 1, at[2], polished());
            set(at[0], at[1], at[2], b(ModBlocks.SMART_SAMPLE_RACK.get()).setValue(SmartSampleBlock.SAMPLE, index));
        }
        /** A pool of Darkgocum two deep in the floor, that goes away with the first circuit; {@code dry} are the places to stand. */
        private void pool(int u0, int u1, int v0, int v1, int y, boolean drains, java.util.function.BiPredicate<Integer, Integer> dry) {
            paint(u0 - 1, u1 + 1, y - 4, y - 1, v0 - 1, v1 + 1, (u, py, v) -> u < u0 || u > u1 || v < v0 || v > v1 ? py == y - 1 ? (u + v) % 6 == 0 ? green() : b(pipe()) : b(joint()) : py < y - 2 ? b(py == y - 3 && (u + v) % 7 == 0 ? glow() : joint()) : dry.test(u, v) ? b(py == y - 1 ? polished() : bricks()) : gocum());
            if (!drains) { return; }
            for (int u = u0; u <= u1; u++) { for (int v = v0; v <= v1; v++) { if (c.has(x(u, v), z(u, v)) && !dry.test(u, v)) { for (int k = 1; k <= 2; k++) { c.power(x(u, v), y - k, z(u, v), 0, AIR, gocum()); } } } }
        }

        // ------------------------------------------------------------ half A

        /** Quarantine: three arches that spray whoever comes in, desks behind glass and a gallery of offices. */
        void reception() {
            Room r = ROOMS[0]; int y = r.y;
            for (int v : new int[]{646, 660, 674}) {
                paint(334, 338, y, y + 8, v - 5, v + 4, (u, py, pv) -> {
                    int d = pv < v ? v - 1 - pv : pv - v, k = py - y;
                    if (d == 4 || k == 8) { return b(u == 336 ? pipe() : polished()); }
                    return d == 3 && k > 0 && u == 336 ? k % 3 == 1 ? green() : metal() : k == 7 && u % 2 == 0 && d < 3 ? b(Blocks.IRON_BARS) : null;
                });
                paint(334, 338, y - 1, y - 1, v - 3, v + 2, (u, py, pv) -> (u + pv) % 2 == 0 ? metal() : green());
            }
            box(336, 336, y, y + 5, 679, 684, glazing()); box(336, 336, y, y + 5, 650, 655, glazing()); box(336, 336, y, y + 5, 664, 669, glazing());
            desk(342, 354, 674, y, out); desk(342, 354, 650, y, in); screen(341, 356, y + 8, y + 16, 691);
            gallery(r, 11, 616, 350);
            shelves(314, 324, 604, y + 11, 4, 3); desk(330, 342, 607, y + 11, out); bust(356, y + 11, 607, out, 3);
            for (int u = 316; u <= 332; u += 8) { set(u, y, 612, seat(in)); set(u + 1, y, 612, seat(in)); set(u + 2, y, 612, table()); set(u + 2, y + 1, 612, Blocks.LANTERN); }
            bust(328, y, 643, back, 11); bust(328, y, 677, back, 12); bust(356, y, 640, back, 13);
            lamp(326, y + 21, 660, 5); lamp(348, y + 21, 660, 5);
        }
        void lockers() {
            int y = ROOMS[1].y;
            for (int v = 622; v <= 676; v += 9) {
                paint(320, 350, y, y + 2, v, v, (u, py, pv) -> u % 5 == 0 ? b(pillarBlock()) : py == y + 2 ? slab() : hash(u, py, pv) % 5 == 0 ? barrel(out) : metal());
                for (int u = 322; u <= 350; u += 5) { set(u, y, v + 3, seat(out)); set(u + 1, y, v + 3, seat(out)); }
            }
            for (int u = 352; u <= 358; u += 3) { box(u, u, y, y, 640, 672, b(Blocks.CAULDRON)); }
        }
        void archive() {
            int y = ROOMS[2].y;
            for (int v = 636; v <= 678; v += 7) { shelves(316, 334, v, y, 4, v); shelves(338, 356, v, y, 4, v + 40); }
            for (int u = 318; u <= 354; u += 9) { set(u, y, 616, table()); set(u + 1, y, 616, table()); set(u, y + 1, 616, Blocks.LANTERN); set(u, y, 618, seat(out)); set(u + 2, y, 616, c.preview() ? null : horizontal(Blocks.LECTERN, out)); }
        }
        /** Cold store: rows of jars on shelves two storeys high, and a gallery to reach the upper ones. */
        void store() {
            Room r = ROOMS[3]; int y = r.y;
            gallery(r, 10, 614, 318);
            for (int u = 316; u <= 352; u += 9) { capsule(u + 2, 608, y, 7, u % 5, out); }
            for (int u = 322; u <= 354; u += 8) { set(u, y + 10, 605, barrel(out)); set(u + 1, y + 10, 605, metal()); set(u + 2, y + 10, 605, barrel(out)); }
            crates(330, 344, 632, 644, y, 4, 71); crates(334, 356, 674, 682, y, 5, 72);
            for (int v : new int[]{636, 648, 672}) { rect(352, 352, v, v, (x0, x1, z0, z1) -> c.tank(x0, y, z0, 2, 9, 7)); }
        }
        /** The great laboratory: benches, vats of four things and a gallery to watch from. */
        void laboratory() {
            Room r = ROOMS[4]; int y = r.y;
            for (int v : new int[]{598, 607}) { bench(380, 400, v, y); }
            bench(376, 398, 632, y);
            gallery(r, 10, 570, 372);
            desk(384, 402, 567, y + 10, out); shelves(364, 380, 556, y + 10, 4, 21);
            for (int u : new int[]{380, 390, 400}) { capsule(u, 561, y, 7, u == 390 ? 1 : 3, out); }
            vat(388, 618, y, 19, (u, py, v) -> py < y + 13 ? gocum() : AIR);
            screen(372, 398, y + 7, y + 16, 643);
            lamp(370, y + 19, 604, 4); lamp(400, y + 19, 624, 4);
        }
        /** What they grew: beds of crimson plants under lamps, between glass walls. */
        void crops() {
            int y = ROOMS[5].y;
            for (int v = 568; v <= 608; v += 10) { for (int u : new int[]{368, 388}) { int pu = u, pv = v; rect(u, u + 13, v, v + 4, (x0, x1, z0, z1) -> c.planter(x0, x1, y, z0, z1)); box(pu, pu + 13, y + 9, y + 9, pv + 2, pv + 2, green()); for (int i : new int[]{0, 13}) { box(pu + i, pu + i, y + 9, y + 10, pv + 2, pv + 2, Blocks.CHAIN); } } }
            for (int[] t : new int[][]{{375, 620}, {397, 634}}) { c.tree(x(t[0], t[1]), y, z(t[0], t[1]), 7); }
        }
        void terrariums() {
            int y = ROOMS[6].y;
            for (int v = 568; v <= 628; v += 12) {
                for (int u = 366; u <= 398; u += 11) {
                    int pu = u, pv = v, kind = hash(u, v, 9) % 4;
                    paint(u, u + 7, y, y + 5, v, v + 5, (qu, py, qv) -> {
                        boolean su = qu == pu || qu == pu + 7, sv = qv == pv || qv == pv + 5; int k = py - y;
                        if (su && sv) { return b(k == 5 ? polished() : pillarBlock()); }
                        if (k == 0) { return b(su || sv ? polished() : ModBlocks.SMART_CRUST.get()); }
                        if (k == 5) { return (qu - pu) % 3 == 1 && !sv ? green() : b(polished()); }
                        if (su || sv) { return kind == 3 && hash(qu, py, qv) % 3 == 0 ? AIR : glazing(); }
                        return k == 1 ? hash(qu, qv, 4) % 3 == 0 ? b(ModBlocks.SMART_CRIMSON_SPROUTS.get()) : kind == 3 && hash(qu, qv, 6) % 3 == 0 ? b(Blocks.COBWEB) : qu == pu + 3 && qv == pv + 2 && kind < 3 ? head(hero(hash(pu, pv, y)), in) : AIR : AIR;
                    });
                }
            }
        }
        /** Two rows of capsules; some of them did not hold. */
        void containment() {
            int y = ROOMS[7].y;
            for (int v = 562; v <= 610; v += 8) { for (int u : new int[]{372, 396}) { if (Math.abs(v - GATE_SECOND) > 9 || u < 390) { capsule(u, v, y, 10, hash(u, v, 3) % 5, u < 380 ? fwd : back); } } }
            for (int v = 562; v <= 610; v += 4) { set(384, y - 1, v, green()); set(383, y - 1, v, green()); }
            rubble(376, 392, 560, 612, y, 15); desk(386, 400, 632, y, in);
        }

        /** Where they watched the sphere from. */
        void lookout() {
            Room r = ROOMS[8]; int y = r.y;
            for (int v = 548; v <= 596; v += 12) {   // instruments pointing at the sphere
                int pv = v;
                box(446, 446, y, y + 2, v, v, pillarBlock()); set(446, y + 3, v, metal());
                for (int i = 0; i < 5; i++) { set(447 + i, y + 3 + (i + 1) / 2, pv, i == 4 ? green() : b(pipe())); }
                set(443, y, v, seat(back));
            }
            for (int v = 542; v <= 578; v += 9) { desk(420, 432, v, y, out); }
            screen(414, 440, y + 6, y + 15, 619); bust(414, y, 540, fwd, 20); bust(414, y, 572, fwd, 21);
            lamp(426, y + 19, 560, 5); lamp(440, y + 19, 560, 5);
        }
        /** Everything here was kept frozen. */
        void cryogenics() {
            int y = ROOMS[9].y;
            paint(412, 454, y - 1, y, 542, 582, (u, py, v) -> py < y ? hash(u, v, 31) % 3 == 0 ? b(Blocks.PACKED_ICE) : null : hash(u / 2, v / 2, 32) % 4 == 0 ? b(Blocks.SNOW) : null);
            for (int v = 546; v <= 578; v += 8) {
                for (int u : new int[]{422, 432, 442}) {
                    int pu = u, pv = v;
                    paint(u - 2, u + 1, y, y + 7, v - 2, v + 1, (qu, py, qv) -> { boolean corner = (qu == pu - 2 || qu == pu + 1) && (qv == pv - 2 || qv == pv + 1); int k = py - y;
                        return k == 0 || k == 7 ? b(polished()) : corner ? b(pillarBlock()) : qu == pu - 2 || qu == pu + 1 || qv == pv - 2 || qv == pv + 1 ? b(Blocks.PACKED_ICE) : k == 3 ? green() : b(Blocks.BLUE_ICE); });
                }
            }
        }
        /** The pit: what they made of the Darkgocum, and the way over it to the first sample. */
        void pit() {
            int y = ROOMS[10].y;
            pool(416, 453, 542, 576, y, true, (u, v) -> {
                if (Math.abs(u - 434) <= 4 && Math.abs(v - 559) <= 4) { return true; }
                int k = 576 - v;
                return k < 13 && k % 5 < 3 && Math.abs(u - 434 - (k / 5 % 2 == 0 ? 1 : -1)) <= 1;   // stepping stones, two blocks apart
            });
            rack(0);
            for (int s : new int[]{-1, 1}) { for (int t : new int[]{-1, 1}) { box(434 + 4 * s, 434 + 4 * s, y, y + 3, 559 + 4 * t, 559 + 4 * t, pillarBlock()); set(434 + 4 * s, y + 4, 559 + 4 * t, green()); } }
            for (int u : new int[]{420, 448}) {   // what it pours from
                int pu = u;
                paint(u - 3, u + 3, y + 14, y + 25, 545, 551, (qu, py, v) -> { double d = Math.hypot(qu - pu, v - 548); return d < 3.4 ? d > 2.2 ? py % 6 == 0 ? b(polished()) : metal() : py == y + 14 ? green() : b(joint()) : null; });
            }
            crates(412, 418, 594, 600, y, 3, 81); vat(446, 592, y, 16, (u, py, v) -> py < y + 6 ? gocum() : AIR);
        }

        // ------------------------------------------------------------ half B

        /** Two chambers and the machine between them: somebody went in on one side and something came out on the other. */
        void transformation() {
            Room r = ROOMS[11]; int y = r.y;
            vat(334, 634, y, 22, (u, py, v) -> py > y + 1 && py < y + 4 && u == 334 && v == 634 ? py == y + 2 ? b(pillarBlock()) : head(hero(2), out) : AIR);
            vat(334, 678, y, 22, (u, py, v) -> py < y + 7 ? gocum() : AIR);
            for (int side : new int[]{0, 1}) {   // the coil: hoops over the walk from the gate
                for (int v = 642; v <= 672; v += 6) {
                    int pv = v, q = side;
                    paint(326, 342, y + 11, y + 27, v + side, v + side, (u, py, w) -> { double d = Math.hypot(u - 334, py - y - 19); return d > 6.2 && d < 8 ? (q == 0 && (u + py) % 5 == 0 ? green() : pv % 12 == 6 ? b(pipe()) : metal()) : null; });
                }
            }
            paint(332, 335, y + 17, y + 20, 640, 674, (u, py, v) -> (u == 332 || u == 335) && (py == y + 17 || py == y + 20) ? b(pipe()) : v % 6 == 0 ? green() : glazing());
            for (int v = 642; v <= 672; v += 30) { for (int u : new int[]{326, 342}) { box(u, u, y, y + 19, v, v, pillarBlock()); } }
            desk(348, 357, 672, y, in); desk(348, 357, 646, y, out); screen(316, 356, y + 14, y + 26, 691);
            gallery(r, 12, 612, 350); shelves(314, 330, 604, y + 12, 4, 51); bust(340, y + 12, 607, out, 15);
        }
        void surgery() {
            int y = ROOMS[12].y;
            for (int v = 634; v <= 678; v += 11) {
                for (int u : new int[]{322, 338}) {
                    box(u, u + 3, y, y, v, v + 1, b(Blocks.SMOOTH_QUARTZ_SLAB)); set(u - 1, y, v, polished()); set(u - 1, y + 1, v, Blocks.LANTERN); set(u - 1, y, v + 1, Blocks.CAULDRON);
                    box(u + 1, u + 2, y + 6, y + 6, v, v + 1, green()); set(u + 5, y, v, barrel(Direction.UP));
                    box(u - 3, u + 6, y, y + 3, v + 5, v + 5, (u + v) % 2 == 0 ? glazing() : b(Blocks.WHITE_WOOL)); set(u + 1, y - 1, v + 2, Blocks.RED_CONCRETE);
                }
            }
        }
        void quarters() {
            int y = ROOMS[13].y;
            for (int v = 636; v <= 676; v += 8) {
                for (int u : new int[]{316, 334}) {
                    for (int i = 0; i < 3; i++) { c.bed(x(u + i * 4, v), y, z(u + i * 4, v), out); set(u + i * 4 + 1, y, v + 1, barrel(Direction.UP)); set(u + i * 4 + 1, y + 1, v + 1, Blocks.LANTERN); }
                    box(u - 1, u + 10, y, y + 3, v + 3, v + 3, ModBlocks.SMART_CRIMSON_PLANKS.get()); box(u + 5, u + 6, y, y + 2, v + 3, v + 3, AIR);
                }
            }
            for (int u = 318; u <= 336; u += 4) { set(u, y, 616, table()); set(u, y, 614, seat(in)); set(u, y, 618, seat(out)); }
        }
        /** The last sample, with four capsules around it that are not as shut as they look. */
        void mutants() {
            Room r = ROOMS[14]; int y = r.y;
            box(324, 348, y - 1, y - 1, 610, 634, bricks());
            for (int[] at : new int[][]{{328, 614}, {328, 630}, {344, 614}, {344, 630}}) { capsule(at[0], at[1], y, 8, 2, at[0] < 336 ? fwd : back); set(at[0], y + 1, at[1], AIR); }
            for (int i = -11; i <= 11; i += 2) { set(336 + i, y - 1, 622 + i, green()); set(336 + i, y - 1, 622 - i, green()); }
            rack(2);
            rubble(346, 357, 640, 646, y, 91); rubble(314, 330, 672, 682, y, 92);
            for (int v : new int[]{642, 680}) { for (int u : new int[]{340, 350}) { capsule(u, v, y, 12, hash(u, v, 8) % 2 == 0 ? 0 : 3, back); } }
            lamp(336, y + 17, 622, 3);
        }
        /** The collider: a ring of tube around the hole it opened. */
        void collider() {
            Room r = ROOMS[15]; int y = r.y;
            paint(366, 403, y, y + 12, 584, 621, (u, py, v) -> {
                double d = Math.hypot(u - 384.5, v - 602.5), tube = Math.hypot(d - 15.5, py - y - 8);
                int ang = (int) Math.floor((Math.atan2(v - 602.5, u - 384.5) + Math.PI) * 24 / Math.PI);
                if (tube < 3.4) { return tube > 2.2 ? ang % 6 == 0 ? b(polished()) : ang % 6 == 3 ? glazing() : metal() : green(); }
                return py < y + 6 && Math.abs(d - 15.5) < 1.2 && ang % 6 == 0 ? b(pillarBlock()) : null;
            });
            paint(378, 391, y - 1, y + 26, 596, 609, (u, py, v) -> {   // what is left in the middle: a crack that never closed
                int k = py - y; double d = Math.hypot(u - 384.5, v - 602.5);
                if (k < 0) { return d < 6.5 ? hash(u, v, 77) % 3 == 0 ? green() : b(ModBlocks.SMART_FRACTURED_STONE.get()) : null; }
                double wide = 2.6 - Math.abs(k - 13) * 0.17;
                return k > 1 && Math.abs(u - 384.5 - Math.sin(k * 0.7) * 2) < wide && Math.abs(v - 602.5 - Math.cos(k * 0.9) * 1.4) < wide * 0.6 ? hash(u, py, v) % 3 == 0 ? b(ModBlocks.SMART_FRACTURED_STONE.get()) : green() : null;
            });
            gallery(r, 14, 568, 366); desk(384, 402, 565, y + 14, out); shelves(376, 394, 556, y + 14, 4, 61);
            screen(368, 402, y + 13, y + 25, 643);
        }
        void controls() {
            int y = ROOMS[16].y;
            for (int v = 570; v <= 606; v += 9) { if (Math.abs(v - GATE_SECOND) > 4) { desk(370, 384, v, y, in); desk(388, 400, v, y, in); } }
            screen(364, 384, y + 3, y + 11, 556);
            for (int v : new int[]{612, 632}) { rect(394, 394, v, v, (x0, x1, z0, z1) -> c.tank(x0, y, z0, 3, 9, 7)); }
        }
        /** The gas chamber: vents all over, and the second sample in a glass booth in the middle of it. */
        void gasChamber() {
            int y = ROOMS[17].y;
            for (int u = 368; u <= 402; u += 8) { for (int v = 566; v <= 634; v += 8) { set(u, y - 1, v, metal()); set(u, y, v, Blocks.IRON_TRAPDOOR); } }
            paint(379, 389, y, y + 6, 570, 580, (u, py, v) -> { int d = Math.max(Math.abs(u - 384), Math.abs(v - 575)), e = Math.min(Math.abs(u - 384), Math.abs(v - 575)), k = py - y;
                return k == 6 ? d == 5 ? b(pipe()) : d == 0 ? green() : glazing() : d < 5 ? null : e == 5 ? b(pillarBlock()) : v == 580 && e < 2 && k < 4 ? AIR : glazing(); });
            rack(1);
            for (int v = 596; v <= 632; v += 9) { int pv = v; paint(396, 402, y, y + 11, v, v + 5, (u, py, w) -> { double d = Math.hypot(u - 399, w - pv - 2.5); return d < 3.1 ? py % 5 == 0 ? b(pipe()) : metal() : null; }); }
            for (int[] at : new int[][]{{370, 600}, {376, 612}, {388, 620}}) { set(at[0], y, at[1], Blocks.BONE_BLOCK); set(at[0] + 1, y, at[1], Blocks.SKELETON_SKULL); }
        }
        void waste() {
            int y = ROOMS[18].y;
            crates(366, 376, 566, 580, y, 3, 95); crates(390, 404, 602, 616, y, 4, 96); crates(384, 404, 632, 642, y, 4, 97);
            pool(376, 390, 598, 612, y, false, (u, v) -> false);
        }
        /** Ground zero: the floor gave in and what is under it shows. */
        void groundZero() {
            Room r = ROOMS[19]; int y = r.y;
            paint(414, 453, y - 1, y + 16, 544, 600, (u, py, v) -> {
                double d = Math.hypot(u - 442, v - 566); int k = py - y;
                if (k < 0) { return d < 20 && hash(u / 2, v / 2, 101) % 20 > d - 3 ? hash(u, v, 102) % 4 == 0 ? green() : b(ModBlocks.SMART_FRACTURED_STONE.get()) : null; }
                int cell = hash(u / 5, v / 5, 103);   // shards thrust up around it
                double off = Math.hypot(u % 5 - 2, v % 5 - 2), tall = d < 6 || d > 21 || cell % 3 > 0 ? 0 : 4 + cell / 3 % 12;
                return k < tall - off * 4 ? off < 1 && k > 1 ? green() : b(ModBlocks.SMART_FRACTURED_STONE.get()) : null;
            });
            rubble(412, 430, 548, 580, y, 104);
        }
        /** The airlock before the lower bridge. */
        void airlock() {
            int y = ROOMS[20].y;
            for (int u : new int[]{436, 448}) { int pu = u; paint(u, u + 1, y, y + 11, 532, 552, (qu, py, v) -> { int d = v < SPHERE ? SPHERE - 1 - v : v - SPHERE; return d < 4 && py < y + 6 ? AIR : d <= 4 && py <= y + 6 ? b(pipe()) : py == y + 9 && v % 3 == 0 && qu == pu ? green() : b(polished()); }); }
            box(436, 449, y, y + 11, 553, 553, glazing());
            for (int v = 562; v <= 594; v += 8) { if (Math.abs(v - GATE_SECOND) > 5) { capsule(424, v, y, 9, v % 3 == 0 ? 2 : 0, fwd); } capsule(446, v, y, 9, v % 4 == 2 ? 1 : 4, back); }
        }
        /** Cages bent open from inside. */
        void cages() {
            int y = ROOMS[21].y;
            for (int v = 540; v <= 572; v += 11) {
                for (int u : new int[]{416, 430, 444}) {
                    int pu = u, pv = v;
                    paint(u, u + 8, y, y + 6, v, v + 7, (qu, py, qv) -> { boolean su = qu == pu || qu == pu + 8, sv = qv == pv || qv == pv + 7; int k = py - y;
                        if (!su && !sv) { return k == 6 ? b(polished()) : k == 0 && hash(qu, qv, 7) % 9 == 0 ? b(Blocks.BONE_BLOCK) : AIR; }
                        if (su && sv || k == 6) { return b(k == 6 ? pipe() : pillarBlock()); }
                        return hash(qu / 2, py / 2, qv / 2) % 4 == 0 || sv && qv > pv && Math.abs(qu - pu - 4) < 2 && k < 4 ? AIR : b(ModBlocks.SMART_BARS.get()).setValue(SmartBarsBlock.AXIS, su == a ? Direction.Axis.X : Direction.Axis.Z); });
                }
            }
        }
        void escape() {
            int y = ROOMS[22].y;
            rubble(414, 454, 536, 580, y, 121); crates(412, 422, 540, 552, y, 3, 122);
            pool(428, 446, 548, 566, y, false, (u, v) -> v == 556 || v == 557);
        }
    }

    // ---------------------------------------------------------------- the sphere

    /** Glass on dark ribs, torn open on the far side; around its waist runs a walkway, and a spire hangs under it. */
    private static void sphere(SmartMonumentCanvas c) {
        int from = SPHERE - 31, to = SPHERE + 30;
        c.paint(-1 - to, -1 - from, MIDDLE - 54, MIDDLE + 40, from, to, (x, y, z) -> {
            int X = -1 - x, k = y - MIDDLE;
            double a = X - SPHERE + 0.5, b = z - SPHERE + 0.5, dy = k + 0.5, h = Math.hypot(a, b), r = Math.hypot(h, dy);
            if (r <= REACH) {
                if (r <= REACH - 1.3 && !c.preview()) { return inside(X, k, z, h, r); }
                if (c.preview()) { return r > REACH - 5 ? b(k == 0 || k == -1 ? glow() : bricks()) : null; }
                if ((a + b + dy) / 1.732 > 21.5 + hash(X / 2, y / 2, z / 2) % 4) { return AIR; }
                boolean rib = Math.min(Math.abs(a), Math.abs(b)) < 1 || Math.abs(Math.abs(a) - Math.abs(b)) < 1;
                return rib ? b(polished()) : Math.floorMod(k, 9) == 4 ? metal() : k < -17 && hash(X, y, z) % 5 == 0 ? b(joint()) : glazing();
            }
            if (k == -1 && h <= 29.6) { return h > 28.6 ? b(pipe()) : (X + z) % 7 == 0 ? c.preview() ? b(glow()) : green() : b(polished()); }
            if (k == -2 && h <= 28.6 && h > 25) { return metal(); }
            if (k == 0 && h <= 29.6 && h > 28.6) { return (X + z) % 5 == 0 ? b(pillarBlock()) : b(ModBlocks.SMART_ANCIENT_WALL.get()); }
            if (k == 1 && h <= 29.6 && h > 28.6 && (X + z) % 10 == 0) { return b(glow()); }
            double side = Math.max(Math.abs(a), Math.abs(b));
            if (k < 0 && side < (k + 53) / 5.0) { return k == -52 ? b(glow()) : b(Math.floorMod(k, 8) == 0 ? polished() : Math.min(Math.abs(a), Math.abs(b)) < 1 ? pipe() : bricks()); }
            if (k > 0 && side < (39 - k) / 4.0) { return k >= 36 ? b(glow()) : b(k % 5 == 0 ? pipe() : bricks()); }
            return null;
        });
    }
    private static BlockState inside(int X, int k, int z, double h, double r) {
        boolean deck = k == -1 || k == 14 || k == -16;
        if (k < -17) { return r > REACH - 2.6 && hash(X, k, z) % 5 == 0 ? green() : b(joint()); }
        if (h < 5.2 && k >= -15 && k <= 20) { return null; }   // the core, below
        if (deck) { return h > 4 && h < 6.4 ? b(pipe()) : r > REACH - 3 ? b(polished()) : (Math.floorMod(X, 6) == 0) != (Math.floorMod(z, 6) == 0) ? b(pavement()) : Math.floorMod(X, 6) == 3 && Math.floorMod(z, 6) == 3 ? green() : b(polished()); }
        if (k == -2 || k == 13 || k == -17) { return Math.floorMod(X, 6) == 0 && Math.floorMod(z, 6) == 3 ? green() : b(bricks()); }
        return AIR;
    }
    private static void sphereInside(SmartMonumentCanvas c) {
        if (!c.touches(-2 - SPHERE - REACH, REACH - SPHERE, SPHERE - REACH - 5, SPHERE + REACH + 5)) { return; }
        // The core: the Fracture itself behind glass and, at its foot, the cage with what they saved from it.
        for (int X = SPHERE - 6; X <= SPHERE + 5; X++) {
            for (int z = SPHERE - 6; z <= SPHERE + 5; z++) {
                double a = X - SPHERE + 0.5, b = z - SPHERE + 0.5, h = Math.hypot(a, b);
                int x = -1 - X;
                if (h >= 5.2 || !c.has(x, z)) { continue; }
                boolean ring = h > 3.9, middle = Math.max(Math.abs(a), Math.abs(b)) < 1;
                for (int k = -15; k <= 20; k++) {
                    int y = MIDDLE + k;
                    if (k <= -10) {
                        if (k == -10) { c.set(x, y, z, ring ? b(pipe()) : green()); }
                        else if (ring) { c.power(x, y, z, SAMPLES, AIR, b(ModBlocks.SMART_SEALED_BARS.get()).setValue(SmartBarsBlock.AXIS, Math.abs(a) > Math.abs(b) ? Direction.Axis.X : Direction.Axis.Z)); }
                        else { c.set(x, y, z, middle && k < -12 ? k == -13 ? green() : b(ModBlocks.SMART_FRACTURED_STONE.get()) : AIR); }
                    } else if (ring) { c.set(x, y, z, k == 20 || k == -1 || k == 14 ? b(pipe()) : Math.min(Math.abs(a), Math.abs(b)) < 1 ? metal() : glazing()); }
                    else { double wave = Math.hypot(a - Math.sin(k * 0.6) * 1.2, b - Math.cos(k * 0.8) * 1.2); c.set(x, y, z, k == 20 ? metal() : wave < 1.6 ? hash(X, k, z) % 3 == 0 ? b(ModBlocks.SMART_FRACTURED_STONE.get()) : green() : AIR); }
                }
            }
        }
        int cx = -1 - SPHERE, foot = LOWER_DECK;
        c.set(cx + 3, foot, SPHERE, chest(Direction.EAST)); c.set(cx - 2, foot, SPHERE, chest(Direction.WEST)); c.set(cx, foot, SPHERE + 2, chest(Direction.SOUTH)); c.set(cx, foot, SPHERE - 3, chest(Direction.NORTH));
        // Stairs between the decks, each on its own side.
        for (int i = 0; i < 15; i++) {
            int x = -1 - (SPHERE - 7 + i), z = SPHERE - 7 + i;
            c.air(x, x, LOWER_DECK + i, i >= 6 ? MIDDLE - 1 : MIDDLE - 3, SPHERE + 12, SPHERE + 15);
            c.box(x, x, LOWER_DECK + i, LOWER_DECK + i, SPHERE + 12, SPHERE + 15, stairs(Direction.WEST));
            if (i > 0) { c.box(x, x, LOWER_DECK + i - 1, LOWER_DECK + i - 1, SPHERE + 12, SPHERE + 15, polished()); }
            int xa = -1 - (SPHERE + 15), xb = -1 - (SPHERE + 12);
            c.air(xa, xb, MIDDLE + i, i >= 6 ? UPPER_DECK - 1 : UPPER_DECK - 3, z, z);
            c.box(xa, xb, MIDDLE + i, MIDDLE + i, z, z, stairs(Direction.SOUTH));
            if (i > 0) { c.box(xa, xb, MIDDLE + i - 1, MIDDLE + i - 1, z, z, polished()); }
            if (i >= 5) { for (int s : new int[]{SPHERE + 11, SPHERE + 16}) { c.set(x, MIDDLE, s, i % 4 == 1 ? b(glow()) : b(ModBlocks.SMART_ANCIENT_WALL.get())); c.set(-1 - s, UPPER_DECK, z, i % 4 == 1 ? b(glow()) : b(ModBlocks.SMART_ANCIENT_WALL.get())); } }
        }
        c.box(-1 - (SPHERE - 2), -1 - (SPHERE - 2), MIDDLE, MIDDLE, SPHERE + 11, SPHERE + 16, ModBlocks.SMART_ANCIENT_WALL.get());
        c.box(-1 - (SPHERE + 16), -1 - (SPHERE + 11), UPPER_DECK, UPPER_DECK, SPHERE - 2, SPHERE - 2, ModBlocks.SMART_ANCIENT_WALL.get());
        // The way out to the walkway around it, opposite the bridge.
        c.paint(cx - 2, cx + 3, MIDDLE, MIDDLE + 5, SPHERE + 23, SPHERE + 26, (x, y, z) -> x == cx - 2 || x == cx + 3 || y == MIDDLE + 5 ? b(pipe()) : AIR);
        // The synthesizer, and the desks that ran it.
        BlockPos at = synthesizer().subtract(CENTER);
        c.box(at.getX() - 2, at.getX() + 2, at.getY() - 1, at.getY() - 1, at.getZ() - 1, at.getZ() + 1, slab());
        c.set(at.getX(), at.getY() - 1, at.getZ(), polished());
        c.set(at.getX(), at.getY(), at.getZ(), ModBlocks.SMART_SYNTHESIZER.get().defaultBlockState().setValue(SmartSynthesizerBlock.FACING, Direction.NORTH));
        for (int s : new int[]{-1, 1}) { c.box(at.getX() + 3 * s, at.getX() + 3 * s, at.getY() - 1, at.getY() + 2, at.getZ(), at.getZ(), pillarBlock()); c.set(at.getX() + 3 * s, at.getY() + 3, at.getZ(), green()); }
        for (int z = SPHERE - 6; z <= SPHERE + 6; z += 4) { c.console(cx + 15, UPPER_DECK, z, Direction.WEST, 1); c.set(cx + 13, MIDDLE, z, polished()); c.set(cx + 13, MIDDLE + 1, z, green()); }
    }
}

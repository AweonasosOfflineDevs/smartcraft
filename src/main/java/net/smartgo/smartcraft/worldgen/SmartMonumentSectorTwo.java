package net.smartgo.smartcraft.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartValveBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector II, the Energy Distribution Plant (docs/sector-2-planta.md), from version 16 on: the band between the first
 * tower (22.5 degrees) and the second (67.5), broken in two by the gap at 45 degrees.
 *
 * The band's footprint is its own mirror image across the diagonal x = z, so the two halves share one frame:
 * u runs from each tower towards the gap, v across the band outwards. Half A (x = v, z = u) hangs from the first tower,
 * half B (x = u, z = v) from the second, 61 blocks lower: each half has three rooms per hall on terraces, u 312..359 |
 * 362..407 | 410..455, with the walls between them and a ledge torn open to the void beyond. Two walkways on top of the
 * main pipes meet in the void, on a hub of two platforms at (536, 536).
 *
 * The plant is dead until its four valves are opened: lights and water are "powered" cells, painted dark or dry, that
 * {@link net.smartgo.smartcraft.dimension.SmartPlant} switches on circuit by circuit. Circuits: 0 half A's upper hall,
 * 1 its lower hall, 2 and 3 the same of half B, 4 the reactor, its vault and the hub, once the four are open.
 */
public final class SmartMonumentSectorTwo {
    private SmartMonumentSectorTwo() {}

    /** First free layer of each room's upper hall; the lower hall's is {@link #DROP} below. Level with the towers at the ends. */
    private static final int[][] LEVEL = {{62, 54, 46}, {1, 13, 25}}, TOP = {{90, 83, 79}, {36, 47, 58}};
    static final int DROP = 46, HUB = 536, HUB_LEVEL = 36, REACTOR = 4;
    /** Rooms along v: the widest rectangle within the band's walls; and the middle of the gates between them and to the tower. */
    private static final int[] V0 = {604, 556, 532}, V1 = {691, 643, 619};
    private static final int GATE_TOWER = 660, GATE_FIRST = 624, GATE_SECOND = 588, START = 312, FIRST = 360, SECOND = 408, REACH = 480, LEG = 536;
    private static final int VALVE_COUNT = 4;

    /** Whether a column belongs to this sector (the band there keeps none of its own pillars and windows). */
    static boolean contains(int x, int z) { return x > 0 && z > 0 && Math.min(x, z) >= 288 && Math.max(x, z) < 700 && !(Math.min(x, z) < START && Math.max(x, z) >= 624); }
    public static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), maxX = minX + 15, minZ = chunk.getMinBlockZ() - CENTER.getZ(), maxZ = minZ + 15;
        if (maxX < 288 || maxZ < 288 || minX > 700 || minZ > 700) { return false; }
        return Math.hypot(maxX, maxZ) >= INNER - 40 && Math.hypot(Math.max(minX, 0), Math.max(minZ, 0)) <= RADIUS + MARGIN;
    }

    /** Where valve {@code index} stands, in the world. */
    public static BlockPos valve(int index) {
        int[] at = switch (index) { case 0 -> new int[]{370, LEVEL[0][1] + 1, 660}; case 1 -> new int[]{386, LEVEL[0][1] - DROP + 1, 601};
            case 2 -> new int[]{446, LEVEL[1][2] + 1, 566}; default -> new int[]{386, LEVEL[1][1] - DROP + 1, 601}; };
        return index < 2 ? CENTER.offset(at[2], at[1], at[0]) : CENTER.offset(at[0], at[1], at[2]);
    }
    public static int valveAt(BlockPos pos) {
        for (int i = 0; i < VALVE_COUNT; i++) { if (valve(i).equals(pos)) { return i; } }
        return -1;
    }
    /** The middle of the reactor's chamber, in the world. */
    public static BlockPos reactor() { return CENTER.offset(384, LEVEL[1][1] + 10, 600); }

    /** A cell the plant's energy changes: its circuit, how it is left when dead and how it comes alive. */
    public record Powered(BlockPos pos, int circuit, BlockState off, BlockState on) {}
    public static List<Powered> circuits(ChunkPos chunk) {
        if (!near(chunk)) { return List.of(); }
        var canvas = new SmartMonumentCanvas(new java.util.HashMap<>(), chunk.getMinBlockX() - CENTER.getX(), chunk.getMaxBlockX() - CENTER.getX(),
                chunk.getMinBlockZ() - CENTER.getZ(), chunk.getMaxBlockZ() - CENTER.getZ(), 1);
        var cells = new java.util.LinkedHashMap<BlockPos, Powered>();
        canvas.record(cells);
        build(canvas);
        // Its lights shine in the sector's colour (SmartMonumentPalette).
        cells.replaceAll((pos, cell) -> cell.on().is(glow()) ? new Powered(pos, cell.circuit(), cell.off(), net.smartgo.smartcraft.block.SectorColour.TURQUOISE.light().defaultBlockState()) : cell);
        for (BlockPos pos : SmartMonumentPalette.lamps(chunk)) {
            cells.computeIfAbsent(pos, at -> new Powered(at, circuit(at), off(), net.smartgo.smartcraft.block.SectorColour.TURQUOISE.light().defaultBlockState()));
        }
        return List.copyOf(cells.values());
    }

    /** The circuit of a light set in the walls: that of the room next to it. */
    private static int circuit(BlockPos pos) {
        int x = pos.getX() - CENTER.getX(), y = pos.getY() - CENTER.getY(), z = pos.getZ() - CENTER.getZ();
        return new Half(null, x > z).circuit(Math.min(x, z), y);
    }

    static void build(SmartMonumentCanvas c) {
        if (!c.touches(288, 700, 288, 700)) { return; }
        for (Half h : new Half[]{new Half(c, true), new Half(c, false)}) {
            if (!c.preview()) { h.shell(); h.walls(); }
            h.windows();
            if (!c.preview()) {
                h.lights(); h.stairwell();
                if (h.a) { h.reception(); h.control(); h.collectors(); h.pumps(); h.tanks(); h.aqueduct(); }
                else { h.accumulators(); h.reactorHall(); h.turbines(); h.contaminated(); h.filters(); h.canals(); }
                h.valves();
            }
            h.leg(0); h.leg(DROP);
        }
        hub(c);
    }

    private static BlockState off() { return ModBlocks.SMART_LAMP.get().defaultBlockState(); }

    // ---------------------------------------------------------------- one half of the plant

    private static final class Half {
        final SmartMonumentCanvas c; final boolean a; final int[] level, top; final Direction fwd, back, out, in;
        Half(SmartMonumentCanvas c, boolean a) {
            this.c = c; this.a = a; level = LEVEL[a ? 0 : 1]; top = TOP[a ? 0 : 1];
            fwd = a ? Direction.SOUTH : Direction.EAST; out = a ? Direction.EAST : Direction.SOUTH; back = fwd.getOpposite(); in = out.getOpposite();
        }
        int x(int u, int v) { return a ? v : u; }
        int z(int u, int v) { return a ? u : v; }
        void set(int u, int y, int v, BlockState s) { c.set(x(u, v), y, z(u, v), s); }
        void set(int u, int y, int v, Block b) { set(u, y, v, b.defaultBlockState()); }
        /** Paint takes (u, y, v). */
        void paint(int u0, int u1, int y0, int y1, int v0, int v1, Paint p) { c.paint(x(u0, v0), x(u1, v1), y0, y1, z(u0, v0), z(u1, v1), (x, y, z) -> p.at(a ? z : x, y, a ? x : z)); }
        void box(int u0, int u1, int y0, int y1, int v0, int v1, BlockState s) { paint(u0, u1, y0, y1, v0, v1, (u, y, v) -> s); }
        void box(int u0, int u1, int y0, int y1, int v0, int v1, Block b) { box(u0, u1, y0, y1, v0, v1, b.defaultBlockState()); }
        void wall(int u0, int u1, int y0, int y1, int v0, int v1) { paint(u0, u1, y0, y1, v0, v1, (u, y, v) -> SmartMonumentCanvas.wall(x(u, v), y, z(u, v), !a)); }
        void flight(int u, int y, int v, Direction up, int width, int steps, int under) { c.flight(x(u, v), y, z(u, v), up, up == out || up == in ? fwd : out, width, steps, under); }

        static int room(int u) { return u <= FIRST ? 0 : u <= SECOND ? 1 : 2; }
        int circuit(int u, int y) { return (a ? 0 : 2) + (y < level[u == FIRST + 1 ? 1 : u == SECOND + 1 ? 2 : room(u)] - 4 ? 1 : 0); }
        void power(int u, int y, int v, BlockState on, BlockState off, int circuit) { c.power(x(u, v), y, z(u, v), circuit, on, off); }
        /** A light of the room's circuit. */
        void lit(int u, int y, int v, Block on) { power(u, y, v, on.defaultBlockState(), off(), circuit(u, y)); }
        void litBox(int u0, int u1, int y0, int y1, int v0, int v1, Block on) {
            for (int u = u0; u <= u1; u++) { for (int v = v0; v <= v1; v++) { if (c.has(x(u, v), z(u, v))) { for (int y = y0; y <= y1; y++) { lit(u, y, v, on); } } } }
        }
        void flood(int u0, int u1, int y0, int y1, int v0, int v1) {
            for (int u = u0; u <= u1; u++) { for (int v = v0; v <= v1; v++) { if (c.has(x(u, v), z(u, v))) { for (int y = y0; y <= y1; y++) { power(u, y, v, water(), AIR, circuit(u, y)); } } } }
        }

        // ------------------------------------------------------------ the empty rooms

        /** Blocks between a column and the nearest torn-off giant block of the gap; large away from it. */
        private int toVoid(int u, int v) { return u < 420 ? 99 : SmartMonumentShape.toGap(x(u, v), z(u, v)); }

        void shell() {
            paintColumns(START, REACH, 500, 700, (u, v) -> {
                int x = x(u, v), z = z(u, v), base = (int) Math.floor(x * 0.16), r = room(u);
                if (!interior(x, z)) { return; }
                int tear = toVoid(u, v);
                if (tear == 0) { return; }
                int up = level[r], low = up - DROP, ceiling = ceiling(u, v, r);
                boolean gone = tear <= hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 611) % 4;
                c.box(x, x, base + FLOOR_BOTTOM, low - 2, z, z, joint());
                c.set(x, low - 1, z, gone ? AIR : floor(u, v, low));
                if (gone) { c.set(x, low - 2, z, ModBlocks.SMART_BROKEN_PAVEMENT.get()); }
                c.air(x, x, low, up - 8, z, z);
                c.box(x, x, up - 7, up - 2, z, z, gone ? AIR : bricks().defaultBlockState());
                c.set(x, up - 1, z, gone ? AIR : floor(u, v, up));
                if (!gone && Math.floorMod(u, 8) == 0 && Math.floorMod(v, 6) == 0 && Math.floorMod(Math.floorDiv(u, 8) + Math.floorDiv(v, 6), 2) == 1) { lit(u, up - 1, v, glow()); lit(u, low - 1, v, glow()); }
                c.air(x, x, up, ceiling - 1, z, z);
                c.paint(x, x, ceiling, Math.max(ceiling, base - 4), z, z, (px, y, pz) -> gone ? AIR : y == ceiling ? bricks().defaultBlockState() : joint().defaultBlockState());
                if (gone) { return; }
                int k = Math.floorMod(u, 12), across = Math.floorMod(v, 8);
                if (k == 5 || k == 6) {   // beams, with lamps
                    c.set(x, ceiling - 1, z, polished());
                    c.set(x, up - 8, z, polished());
                    if (k == 5 && across == 4) { lit(u, ceiling - 1, v, glow()); lit(u, up - 8, v, glow()); }
                }
            });
            // The dead sliver between the tower's inner face and the first room.
            c.paint(x(288, 600), x(311, 623), -100, 110, z(288, 600), z(311, 623), (x, y, z) -> {
                int base = (int) Math.floor(x * 0.16);
                return interior(x, z) && y >= base + LOWER_BOTTOM && y <= base + UPPER_TOP ? SmartMonumentCanvas.wall(x, y, z, false) : null;
            });
        }
        private interface Column { void at(int u, int v); }
        private void paintColumns(int u0, int u1, int v0, int v1, Column column) {
            int cu0 = Math.max(u0, a ? c.minZ : c.minX), cu1 = Math.min(u1, a ? c.maxZ : c.maxX), cv0 = Math.max(v0, a ? c.minX : c.minZ), cv1 = Math.min(v1, a ? c.maxX : c.maxZ);
            for (int u = cu0; u <= cu1; u++) { for (int v = cv0; v <= cv1; v++) { column.at(u, v); } }
        }
        /** First solid layer over the upper hall: flat, curving down along both side walls. */
        private int ceiling(int u, int v, int r) {
            int side = Math.min(v - V0[r], V1[r] - v);
            if (side < 0 || side >= 7) { return side < 0 ? top[r] - 7 : top[r]; }
            return top[r] - 7 + (int) Math.sqrt(49 - (6.5 - side) * (6.5 - side));
        }
        /** The plant's paving: long plates along the flow, with a lamp at every other crossing; one in four never went out. */
        private BlockState floor(int u, int v, int y) {
            int lu = Math.floorMod(u, 8), lv = Math.floorMod(v, 6);
            if (lu == 0 && lv == 0) {
                int cross = Math.floorDiv(u, 8) + Math.floorDiv(v, 6);
                if (Math.floorMod(cross, 2) == 0) { return Math.floorMod(Math.floorDiv(u, 8), 2) == 0 ? glow().defaultBlockState() : ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState(); }
            }
            if (lu == 0 || lv == 0) { return joint().defaultBlockState(); }
            int h = hash(u, v, y) % 34;
            return (h == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : h == 1 ? metal().getBlock() : lv == 3 ? pavement() : polished()).defaultBlockState();
        }

        void walls() {
            for (int i = 0; i < 2; i++) {
                int u = i == 0 ? FIRST : SECOND, line = i == 0 ? GATE_FIRST : GATE_SECOND;
                int high = Math.max(level[i], level[i + 1]), lowest = Math.min(level[i], level[i + 1]) - DROP;
                int roof = Math.max(top[i], top[i + 1]);
                paint(u, u + 1, lowest - 1, roof, 500, 700, (pu, y, v) -> {
                    int x = x(pu, v), z = z(pu, v);
                    return interior(x, z) && y <= Math.floor(x * 0.16) - 4 ? SmartMonumentCanvas.wall(x, y, z, !a) : null;
                });
                for (int y : new int[]{high, high - DROP}) {
                    // Both faces: tall lights between pilasters, and a ring of light over the gate.
                    for (int side = 0; side < 2; side++) {
                        int r = i + side, face = u + side, floor = level[r] - (y == high ? 0 : DROP), roofHere = y == high ? top[r] - 8 : floor + 34;
                        for (int v = V0[r] + 3; v <= V1[r] - 4; v += 8) {
                            if (v > line - 24 && v < line + 20) { continue; }
                            box(face, face, floor + 3, roofHere, v - 1, v + 2, polished()); box(face, face, floor + 4, roofHere - 1, v, v + 1, joint());
                            for (int k = floor + 5; k < roofHere - 7; k += 9) { for (int j = 0; j < 6; j++) { lit(face == u ? u : u + 1, k + j, v, pipe()); lit(face == u ? u : u + 1, k + j, v + 1, pipe()); } }
                        }
                        int cy = y + 25;
                        if (cy + 5 < (y == high ? Math.min(top[i], top[i + 1]) : high - 7)) {
                            for (int v = line - 5; v < line + 5; v++) { for (int k = -5; k < 5; k++) {
                                double d = Math.hypot(v - line + 0.5, k + 0.5);
                                if (d < 5.2) { if (d > 4) { lit(face, cy + k, v, pipe()); } else if (d < 1.5) { lit(face, cy + k, v, glow()); } else { set(face, cy + k, v, d > 3 ? polished() : ModBlocks.SMART_RUNE_BRICKS.get()); } }
                            } }
                        }
                    }
                    gate(u, line, y);
                    int steps = Math.abs(level[i] - level[i + 1]);
                    if (a) { flight(u + 1 + steps, y - steps, line - 8, back, 16, steps, steps); } else { flight(u - steps, y - steps, line - 8, fwd, 16, steps, steps); }
                    box(a ? u + 2 : u - steps, a ? u + 1 + steps : u - 1, y - steps - 1, y - steps - 1, line - 8, line + 7, joint());
                    // Balustrades down both sides of the steps, and a waterfall beyond each.
                    for (int side = -1; side <= 1; side += 2) {
                        int v = side < 0 ? line - 9 : line + 8;
                        for (int k = 0; k < steps; k++) {
                            int pu = a ? u + 2 + k : u - 1 - k, py = y - 1 - k;
                            box(pu, pu, y - steps, py + 1, v, v, polished());
                            if (k % 4 == 1) { set(pu, py + 2, v, slab()); lit(pu, py + 1, v, glow()); }
                        }
                        int wide = side < 0 ? line - 15 : line + 14;
                        if (wide - 3 >= Math.max(V0[i], V0[i + 1]) && wide + 3 <= Math.min(V1[i], V1[i + 1])) { fall(a ? u + 2 : u - 1, a ? 1 : -1, wide, y - steps, y + 12); }
                    }
                }
            }
        }
        private void gate(int u, int line, int y0) {
            paint(u, u + 1, y0, y0 + 21, line - 12, line + 11, (pu, y, v) -> {
                int d = v < line ? line - 1 - v : v - line, k = y - y0, cut = d >= 7 ? 4 : d >= 5 ? 2 : d >= 3 ? 1 : 0;
                if (d < 8 && k < 15 - cut) { return AIR; }
                if (d <= 8 && k <= 15 - Math.max(0, cut - 1)) { return pipe().defaultBlockState(); }
                if (d <= 10 && k <= 17) { return polished().defaultBlockState(); }
                return d + Math.abs(k - 19) <= 1 ? glow().defaultBlockState() : null;
            });
        }
        /** Water out of a slot in the wall into a basin at its foot; it runs only when its circuit does. */
        private void fall(int u, int dir, int v, int floor, int spout) {
            int wall = u - dir;
            paint(wall, wall, spout - 1, spout + 2, v - 3, v + 3, (pu, y, pv) -> Math.abs(pv - v) <= 1 && y == spout ? AIR : metal());
            box(wall - dir, wall - dir, spout, spout, v - 1, v + 1, joint());
            for (int i = -1; i <= 1; i++) { power(wall, spout, v + i, water(), AIR, circuit(u, floor + 1)); }
            int far = u + dir * 3;
            paint(u, far, floor - 1, floor, v - 3, v + 3, (pu, y, pv) -> y == floor - 1 ? joint().defaultBlockState() : pu == far || Math.abs(pv - v) == 3 ? polished().defaultBlockState() : AIR);
            for (int k = 0; k < 3; k++) { for (int i = -2; i <= 2; i++) { power(u + dir * k, floor, v + i, water(), AIR, circuit(u, floor + 1)); } }
        }

        /** Tall windows of red glass on the straight stretches of both walls of the band. */
        void windows() {
            BlockState pane = c.preview() ? FILLER.defaultBlockState() : glass();
            int[][] outer = {{322, 692}, {344, 692}, {392, 644}, {418, 644}, {442, 620}}, inner = {{322, 600}, {344, 576}, {368, 552}, {392, 552}, {416, 528}};
            for (int[][] side : new int[][][]{outer, inner}) {
                for (int[] at : side) {
                    int u = at[0], v = at[1], r = room(u), base = (int) Math.floor(x(u, v) * 0.16);
                    int high = Math.min(base - 14, top[r] - 8), low = Math.min(base - 62, level[r] - 11);
                    for (int y1 : new int[]{high, low}) {
                        paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? polished().defaultBlockState()
                                : pv == v + 1 || pv == v + 2 ? pane : AIR);
                    }
                }
            }
        }

        /** Lines of light along both long walls, a big conduit over each, and hanging lamps. */
        void lights() {
            for (int r = 0; r < 3; r++) {
                int u0 = r == 0 ? START + 2 : r == 1 ? 364 : 412, u1 = r == 0 ? 357 : r == 1 ? 405 : 450;
                for (int y : new int[]{level[r], level[r] - DROP}) {
                    for (int v : new int[]{V0[r], V1[r]}) {
                        for (int u = u0; u <= u1; u++) {
                            if (!interior(x(u, v), z(u, v)) || interior(x(u, v), z(u, v)) && interior(x(u, v == V0[r] ? v - 1 : v + 1), z(u, v == V0[r] ? v - 1 : v + 1))) { continue; }
                            int k = Math.floorMod(u, 12);
                            if (k == 0 || k == 11) { box(u, u, y, y + 20, v, v, pillarBlock()); set(u, y + 6, v, glow()); }
                            else if (k >= 4 && k <= 7) { box(u, u, y + 4, y + 13, v, v, k == 4 || k == 7 ? polished() : joint()); if (k == 5 || k == 6) { litBox(u, u, y + 5, y + 12, v, v, pipe()); } }
                        }
                    }
                }
            }
            for (int[] at : new int[][]{{332, 640}, {332, 676}, {372, 580}, {396, 624}, {424, 556}, {424, 604}}) {
                int r = room(at[0]);
                hanging(at[0], top[r], at[1], 6); hanging(at[0], level[r] - 7, at[1], 9);
            }
        }
        private void hanging(int u, int ceiling, int v, int chain) {
            for (int i = 1; i <= chain; i++) { set(u, ceiling - i, v, Blocks.CHAIN); }
            int y = ceiling - chain - 1;
            box(u - 1, u + 1, y, y, v - 1, v + 1, metal()); litBox(u - 1, u + 1, y - 1, y - 1, v - 1, v + 1, glow()); set(u, y - 2, v, topSlab());
        }

        /** From the upper to the lower hall: 46 steps by the tower's wall. */
        void stairwell() {
            int up = level[0], low = up - DROP;
            box(316, 323, up - 8, up - 1, 607, 652, AIR);
            flight(316, low, 607, out, 8, DROP, 2);
            for (int v = 616; v <= 646; v += 10) { box(323, 323, low, low + v - 607 - 3, v, v + 1, pillarBlock()); box(316, 316, low, low + v - 607 - 3, v, v + 1, pillarBlock()); }
            paint(315, 324, up, up + 1, 606, 652, (u, y, v) -> {
                boolean rim = u == 315 || u == 324 || v == 606;
                return !rim ? null : y == up ? polished().defaultBlockState() : (u + v) % 6 == 0 ? glow().defaultBlockState() : null;
            });
            for (int v = 610; v < 650; v += 8) { lit(316, low + v - 607 + 1, v, glow()); }
        }

        // ------------------------------------------------------------ machinery

        /** Upright cylinder; radius measured from the corner shared by the four middle blocks. */
        private double around(int u, int v, int cu, int cv) { return Math.hypot(u - cu + 0.5, v - cv + 0.5); }
        /** A closed vertical pipe of metal, with collars and rings of light. */
        private void riser(int cu, int cv, double radius, int y0, int y1) {
            int reach = (int) Math.ceil(radius) + 2;
            paint(cu - reach, cu + reach - 1, y0, y1, cv - reach, cv + reach - 1, (u, y, v) -> {
                double r = around(u, v, cu, cv);
                int k = Math.floorMod(y - y0, 10);
                boolean collar = k == 0 || k == 9 || y == y1;
                return r <= radius ? (r > radius - 1.1 ? metal() : joint().defaultBlockState()) : collar && r <= radius + 1 ? polished().defaultBlockState() : null;
            });
            for (int y = y0 + 5; y < y1; y += 10) { ringLit(cu, cv, radius, y); }
        }
        private void ringLit(int cu, int cv, double radius, int y) {
            int reach = (int) Math.ceil(radius) + 1;
            for (int u = cu - reach; u < cu + reach; u++) { for (int v = cv - reach; v < cv + reach; v++) { double r = around(u, v, cu, cv); if (r <= radius && r > radius - 1.1) { lit(u, y, v, pipe()); } } }
        }
        /** A great pipe lying along u, at height cy; {@code torn} leaves its end ragged and open. */
        private void main(int u0, int u1, int cy, int cv, double radius, boolean torn) {
            int reach = (int) Math.ceil(radius) + 1;
            paint(u0, u1, cy - reach, cy + reach - 1, cv - reach, cv + reach - 1, (u, y, v) -> {
                double r = Math.hypot(y - cy + 0.5, v - cv + 0.5);
                if (torn && u > u1 - 6 && hash(y, v, 620) % 7 < u - u1 + 6) { return null; }
                int k = Math.floorMod(u - u0, 11);
                if (r <= radius - 1.2) { return AIR; }
                return r <= radius ? (k == 5 ? joint().defaultBlockState() : metal()) : r <= radius + 1 && (k == 0 || k == 10) ? polished().defaultBlockState() : null;
            });
            for (int u = u0 + 5; u < u1 - 6; u += 11) {
                for (int y = cy - reach; y < cy + reach; y++) { for (int v = cv - reach; v < cv + reach; v++) { double r = Math.hypot(y - cy + 0.5, v - cv + 0.5); if (r <= radius && r > radius - 1.2) { lit(u, y, v, pipe()); } } }
            }
        }
        /** A desk along v whose operators sit on the {@code seat} side (+1 or -1 in u). */
        private void desk(int u, int y, int v0, int v1, int seat) {
            for (int v = v0; v <= v1; v++) {
                set(u, y, v, metal());
                if ((v - v0) % 3 == 1) { lit(u, y + 1, v, glow()); set(u + 2 * seat, y, v, SmartMonumentCanvas.seat(seat > 0 ? fwd : back)); }
                else { set(u, y + 1, v, stairs(seat > 0 ? back : fwd)); }
            }
        }
        /** Water running under a floor of glass, flush with it. */
        private void glassChannel(int u0, int u1, int y, int v0, int v1) {
            paint(u0, u1, y - 3, y - 1, v0, v1, (u, py, v) -> {
                boolean rim = u == u0 || u == u1 || v == v0 || v == v1;
                return py == y - 1 ? (rim ? polished().defaultBlockState() : (u + v) % 9 == 0 ? polished().defaultBlockState() : glass()) : rim || py == y - 3 ? joint().defaultBlockState() : AIR;
            });
            flood(u0 + 1, u1 - 1, y - 2, y - 2, v0 + 1, v1 - 1);
        }
        /** An open basin sunk in the floor. */
        private void basin(int u0, int u1, int y, int v0, int v1, int deep, boolean dark) {
            paint(u0, u1, y - deep - 2, y - 1, v0, v1, (u, py, v) -> {
                boolean rim = u == u0 || u == u1 || v == v0 || v == v1;
                if (py == y - 1) { return rim ? polished().defaultBlockState() : AIR; }
                return rim || py == y - deep - 2 ? joint().defaultBlockState() : dark ? ModBlocks.DARKGOCUM.get().defaultBlockState() : AIR;
            });
            if (!dark) { flood(u0 + 1, u1 - 1, y - deep - 1, y - 2, v0 + 1, v1 - 1); }
        }
        /** A coil: a stack of dark discs around a core of light, with a sphere of light on top. */
        private void coil(int cu, int cv, int y, int high) {
            paint(cu - 4, cu + 3, y, y + high + 4, cv - 4, cv + 3, (u, py, v) -> {
                double r = around(u, v, cu, cv);
                int k = py - y;
                if (k < 2) { return r < 4.2 ? polished().defaultBlockState() : null; }
                if (k <= high) { return k % 3 == 2 ? r < 3.4 ? Blocks.RED_CONCRETE.defaultBlockState() : null : r < 2.3 ? joint().defaultBlockState() : null; }
                return null;
            });
            for (int u = cu - 3; u < cu + 3; u++) { for (int v = cv - 3; v < cv + 3; v++) { for (int k = 1; k <= 4; k++) {
                double r = Math.hypot(around(u, v, cu, cv), (k - 2.5) * 1.2);
                if (r < 2.7) { lit(u, y + high + k, v, pipe()); }
            } } }
        }

        /** The valve of each circuit: a wheel on a plinth before a pipe that climbs to the ceiling. */
        void valves() {
            for (int i = a ? 0 : 2; i < (a ? 2 : 4); i++) {
                BlockPos at = valve(i).subtract(CENTER);
                int u = a ? at.getZ() : at.getX(), v = a ? at.getX() : at.getZ(), y = at.getY() - 1;
                Direction face = i == 0 ? in : i == 1 ? back : fwd;
                int du = face == back ? 1 : face == fwd ? -1 : 0, dv = face == in ? 1 : 0, r = room(u);
                int roof = i % 2 == 0 ? top[r] - 1 : level[r] - 8;
                paint(u - 2, u + 2, y - 1, y - 1, v - 2, v + 2, (pu, py, pv) -> Math.max(Math.abs(pu - u), Math.abs(pv - v)) == 2 ? pipe().defaultBlockState() : polished().defaultBlockState());
                riser(u + du * 3 + (du == 0 ? 0 : 1), v + dv * 3 + (dv == 0 ? 0 : 1), 2, y, roof);
                box(u, u, y, y, v, v, polished()); box(u + du, u + du, y, y + 1, v + dv, v + dv, metal());
                set(u, y + 1, v, ModBlocks.SMART_VALVE.get().defaultBlockState().setValue(SmartValveBlock.FACING, face));
                for (int s = -2; s <= 2; s += 4) { int pu = du == 0 ? u + s : u, pv = du == 0 ? v : v + s; set(pu, y, pv, pillarBlock()); set(pu, y + 1, pv, glow()); set(pu, y + 2, pv, slab()); }
            }
        }

        // ------------------------------------------------------------ half A, upper hall

        /** Where visitors from the hangar were received: the network's model, a guardian, a counter and a garden. */
        void reception() {
            int y = level[0];
            c.guardian(x(338, 681), y, z(338, 681), in, true);
            for (int u : new int[]{326, 350}) { c.bust(x(u, 684), y, z(u, 684), in, 12 + u); }
            // Counter and waiting benches.
            for (int v = 636; v <= 648; v++) { set(346, y, v, ModBlocks.SMART_CRIMSON_PLANKS.get()); set(346, y + 1, v, v % 4 == 0 ? glow().defaultBlockState() : slab()); if (v % 3 == 0) { set(348, y, v, SmartMonumentCanvas.seat(fwd)); } }
            for (int v = 670; v <= 690; v++) { if (v % 7 != 0) { set(314, y, v, SmartMonumentCanvas.seat(back)); } }
            // The model: the sector's two halves and its four valves, on a round table.
            paint(330, 341, y, y + 1, 651, 662, (u, py, v) -> { double r = around(u, v, 336, 657); return r > 5.6 ? null : py == y ? (r > 4.6 ? polished() : joint()).defaultBlockState() : null; });
            for (int i = 0; i < 9; i++) { int u = i < 4 ? 332 + i : i == 4 ? 336 : 336 + (i - 4) / 2, v = i < 4 ? 653 : 653 + i - 4; lit(u, y + 2, v, pipe()); }
            for (int[] at : new int[][]{{332, 653}, {334, 653}, {337, 657}, {338, 659}}) { set(at[0], y + 1, at[1], pillarBlock()); lit(at[0], y + 3, at[1], glow()); }
            // The garden in the bay.
            basin(343, 356, y, 582, 598, 1, false); box(349, 350, y - 3, y + 3, 590, 591, pillarBlock()); litBox(349, 350, y + 4, y + 4, 590, 591, glow());
            c.tree(x(346, 602), y, z(346, 602), 9);
            glassChannel(326, 357, y, 664, 669);
            set(357, y, 688, chest(back)); set(357, y, 687, barrel(back)); set(313, y, 670, barrel(fwd));
            for (int u = 326; u <= 350; u += 8) { set(u, y + 10, 690, banner(u % 16 == 6, in)); }
        }

        /** The control room: rows of desks before the great board of the four circuits; coils, and the first valve in the bay. */
        void control() {
            int y = level[1];
            paint(372, 400, y + 5, y + 21, 556, 556, (u, py, v) -> u == 372 || u == 400 || py == y + 5 || py == y + 21 ? polished().defaultBlockState() : joint().defaultBlockState());
            // The board: each circuit's lamp and line light up with it, and the ring around the reactor with all of them.
            int[][] lamps = {{377, y + 17}, {377, y + 9}, {395, y + 17}, {395, y + 9}};
            for (int i = 0; i < 4; i++) {
                int bu = lamps[i][0], by = lamps[i][1], dir = i < 2 ? 1 : -1;
                for (int du = -1; du <= 1; du++) { for (int dy = -1; dy <= 1; dy++) { power(bu + du, by + dy, 556, glow().defaultBlockState(), off(), i); } }
                for (int k = 2; k <= 6; k++) { power(bu + dir * k, by, 556, pipe().defaultBlockState(), off(), i); }
            }
            for (int du = -2; du <= 2; du++) { for (int dy = -5; dy <= 5; dy++) { if (Math.abs(du) == 2 || Math.abs(dy) == 5) { power(386 + du, y + 13 + dy, 556, pipe().defaultBlockState(), off(), REACTOR); } } }
            // Desks across the room, seen from behind: rows along u.
            for (int v : new int[]{564, 571, 578}) {
                for (int u = 374; u <= 398; u++) {
                    if (u == 386 || u == 387) { continue; }
                    set(u, y, v, metal());
                    if (u % 3 == 0) { lit(u, y + 1, v, glow()); set(u, y, v + 2, SmartMonumentCanvas.seat(out)); } else { set(u, y + 1, v, stairs(in)); }
                }
            }
            for (int[] at : new int[][]{{374, 606}, {398, 612}, {398, 636}, {374, 594}}) { coil(at[0], at[1], y, 12); }
            glassChannel(380, 392, y, 588, 640);
            box(363, 363, y, y + 3, 560, 600, Blocks.BOOKSHELF); box(363, 363, y + 4, y + 4, 560, 600, slab());
            for (int v = 564; v <= 600; v += 9) { box(363, 363, y, y + 3, v, v, pillarBlock()); }
            set(404, y, 558, chest(back)); set(404, y, 559, barrel(back)); set(404, y, 641, chest(in)); set(364, y, 646, Blocks.LECTERN.defaultBlockState());
            c.crates(x(375, 652), x(378, 658), y, z(375, 652), z(378, 658), 3, 621);
        }

        /** The collectors: three mains as wide as a house that used to cross to the other half, torn off at the edge. */
        void collectors() {
            int y = level[2];
            for (int v : new int[]{560, 586, 606}) { main(v < 600 ? 410 : 416, v < 600 ? 474 : 450, y + 19, v, 5, true); for (int u : new int[]{424, 440}) { box(u, u + 1, y, y + 13, v - 1, v, pillarBlock()); box(u - 1, u + 2, y, y, v - 2, v + 1, polished()); } }
            paint(415, 415, y + 13, y + 24, 600, 611, (u, py, v) -> Math.hypot(py - y - 18.5, v - 605.5) <= 5 ? metal() : null);   // capped, clear of the waterfall
            for (int v : new int[]{546, 598}) { riser(432, v, 3, y, y + 15); }
            desk(446, y, 600, 611, -1);
            c.crates(x(430, 612), x(438, 618), y, z(430, 612), z(438, 618), 4, 622);
            c.crates(x(411, 536), x(414, 545), y, z(411, 536), z(414, 545), 3, 623);
            glassChannel(422, 450, y, 566, 578);
            set(412, y, 618, chest(in)); set(413, y, 618, barrel(in));
            rubble(y, 624);
        }
        /** Fallen masonry near the torn edge, and what is left of its railing. */
        private void rubble(int y, int salt) {
            paintColumns(436, REACH, 528, 612, (u, v) -> {
                if (!interior(x(u, v), z(u, v)) || v <= 544) { return; }
                int tear = toVoid(u, v), h = hash(u / 2, v / 2, salt);
                if (tear == 5 && h % 3 != 0) { set(u, y, v, h % 5 == 0 ? pillarBlock().defaultBlockState() : slab()); }
                else if (tear > 6 && tear < 16 && h % 23 == 0) { for (int k = 0; k <= h / 23 % 3; k++) { set(u, y + k, v, (h % 2 == 0 ? bricks() : ModBlocks.SMART_BROKEN_PAVEMENT.get())); } }
            });
        }

        // ------------------------------------------------------------ half A, lower hall

        /** Four pumps feeding the mains, by the foot of the stairs. */
        void pumps() {
            int y = level[0] - DROP;
            for (int[] at : new int[][]{{334, 644}, {334, 676}, {350, 660}, {350, 684}}) {
                int cu = at[0], cv = at[1];
                paint(cu - 6, cu + 5, y, y + 12, cv - 6, cv + 5, (u, py, v) -> {
                    double r = around(u, v, cu, cv);
                    int k = py - y;
                    if (k <= 1) { return r < 5.8 ? polished().defaultBlockState() : null; }
                    if (k <= 8) { return r < 4.6 ? r > 3.5 ? (k == 5 ? joint().defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState()) : joint().defaultBlockState() : null; }
                    return r < 4.6 - (k - 8) * 0.9 ? Blocks.RED_CONCRETE.defaultBlockState() : null;
                });
                ringLit(cu, cv, 4.6, y + 5);
                riser(cu, cv, 1.5, y + 13, level[0] - 8);
            }
            main(326, 359, y + 30, 672, 3, false); main(326, 359, y + 30, 650, 3, false);
            for (int u = 344; u <= 356; u += 4) { for (int v = 583; v <= 595; v += 6) { box(u, u + 1, y, y + 4, v, v + 3, metal()); lit(u, y + 2, v, glow()); } }
            glassChannel(326, 357, y, 632, 637);
            desk(342, y, 606, 616, -1);
            set(357, y, 690, chest(back)); set(356, y, 690, barrel(in)); set(326, y, 690, Blocks.ANVIL); set(327, y, 690, Blocks.SMITHING_TABLE);
            c.crates(x(314, 682), x(320, 690), y, z(314, 682), z(320, 690), 4, 625);
        }

        /** Two tanks 28 wide and 34 high; the way through the room is a tunnel of glass across the first. */
        void tanks() {
            int y = level[1] - DROP;
            for (int cv : new int[]{626, 576}) {
                boolean tunnel = cv == 626;
                int cu = 386;
                paintColumns(cu - 16, cu + 15, cv - 16, cv + 15, (u, v) -> {
                    double r = around(u, v, cu, cv);
                    if (r > 14.2) { return; }
                    boolean skin = r > 13, frame = Math.abs(u - cu + 0.5) < 1 || Math.abs(v - cv + 0.5) < 1 || Math.abs(Math.abs(u - cu + 0.5) - Math.abs(v - cv + 0.5)) < 1;
                    int dv = Math.abs(v - 624) + (v < 624 ? -1 : 0);   // from the gate's middle line
                    for (int k = -1; k <= 34; k++) {
                        if (tunnel && dv <= 4 && k <= 6) {
                            if (k < 0) { set(u, y - 1, v, dv == 3 ? pipe() : polished()); continue; }
                            if (dv <= 3 && k <= 5) { set(u, y + k, v, AIR); continue; }
                            set(u, y + k, v, u % 6 == 0 || skin ? polished().defaultBlockState() : glass());
                            continue;
                        }
                        if (k < 0) { set(u, y - 1, v, joint()); continue; }
                        if (k == 0 || k == 34) { set(u, y + k, v, skin ? polished() : k == 0 ? glow() : joint()); continue; }
                        if (skin) { set(u, y + k, v, frame || k % 11 == 0 ? metal() : glass()); if (k % 11 == 0 && !frame) { lit(u, y + k, v, pipe()); } continue; }
                        if (k <= 29) { power(u, y + k, v, water(), AIR, circuit(u, y)); } else { set(u, y + k, v, AIR); }
                    }
                });
                riser(cu, cv, 1.5, y + 35, level[1] - 8);
            }
            glassChannel(370, 379, y, 596, 606); glassChannel(393, 402, y, 596, 606);
            set(404, y, 641, chest(back)); set(404, y, 640, barrel(back)); set(363, y, 558, chest(fwd)); set(363, y, 559, barrel(fwd));
            // The control hut in the bay, with a view of the tanks.
            desk(370, y, 652, 660, 1); c.crates(x(363, 662), x(368, 667), y, z(363, 662), z(368, 667), 3, 626);
        }

        /** The aqueduct: open channels on arches, ending in the void. */
        void aqueduct() {
            int y = level[2] - DROP;
            for (int cv : new int[]{558, 612}) {
                int end = cv == 558 ? 462 : 452;
                paint(410, end, y, y + 14, cv - 4, cv + 3, (u, py, v) -> {
                    int k = py - y, bay = Math.floorMod(u - 410, 14), d = v < cv ? cv - 1 - v : v - cv;
                    if (k < 11) { return bay <= 2 || k >= 11 - (Math.abs(bay * 2 - 16) >= 12 ? 4 : Math.abs(bay * 2 - 16) >= 8 ? 2 : 1) ? (bay == 0 || bay == 2 ? pillarBlock() : bricks()).defaultBlockState() : null; }
                    if (k == 11) { return polished().defaultBlockState(); }
                    boolean side = d == 3 || u == end;
                    if (k == 14) { return side && u % 7 == 0 ? glow().defaultBlockState() : null; }
                    return side ? polished().defaultBlockState() : AIR;
                });
                flood(410, end - 1, y + 12, y + 13, cv - 3, cv + 2);
            }
            for (int v : new int[]{540, 584}) { riser(432, v == 584 ? 588 : v, 2.5, y, level[2] - 8); }
            glassChannel(414, 448, y, 572, 580);
            c.crates(x(438, 597), x(446, 604), y, z(438, 597), z(446, 604), 4, 627); c.crates(x(411, 534), x(416, 540), y, z(411, 534), z(416, 540), 3, 628);
            set(412, y, 618, chest(in)); set(413, y, 618, barrel(in));
            desk(424, y, 544, 552, 1);
            rubble(y, 629);
        }

        // ------------------------------------------------------------ half B, upper hall

        /** The way in from the far tower: ranks of accumulators, and the faces of those who kept the plant running. */
        void accumulators() {
            int y = level[0];
            for (int u : new int[]{332, 344}) {
                for (int v : new int[]{644, 674, 685}) {
                    paint(u - 3, u + 2, y, y + 15, v - 3, v + 2, (pu, py, pv) -> {
                        int d = Math.max(pu < u ? u - 1 - pu : pu - u, pv < v ? v - 1 - pv : pv - v), b = Math.min(pu < u ? u - 1 - pu : pu - u, pv < v ? v - 1 - pv : pv - v), k = py - y;
                        if (k <= 1 || k == 13) { return polished().defaultBlockState(); }
                        if (k > 13) { return d <= 1 ? (k == 14 ? metal() : null) : null; }
                        return d == 2 && b == 2 ? pillarBlock().defaultBlockState() : d == 2 ? Blocks.GRAY_CONCRETE.defaultBlockState() : joint().defaultBlockState();
                    });
                    for (int k = 3; k <= 11; k += 2) { litBox(u - 2, u + 1, y + k, y + k, v - 3, v - 3, pipe()); litBox(u - 2, u + 1, y + k, y + k, v + 2, v + 2, pipe()); litBox(u - 3, u - 3, y + k, y + k, v - 2, v + 1, pipe()); litBox(u + 2, u + 2, y + k, y + k, v - 2, v + 1, pipe()); }
                    litBox(u - 1, u, y + 15, y + 15, v - 1, v, glow());
                }
            }
            for (int v = 648; v <= 684; v += 12) { c.bust(x(357, v), y, z(357, v), back, v / 4); }
            basin(343, 356, y, 582, 598, 1, false); box(349, 350, y - 3, y + 3, 590, 591, pillarBlock()); litBox(349, 350, y + 4, y + 4, 590, 591, glow());
            glassChannel(326, 340, y, 654, 665);
            for (int v = 670; v <= 690; v++) { if (v % 7 != 0) { set(314, y, v, SmartMonumentCanvas.seat(back)); } }
            set(357, y, 690, chest(back)); set(356, y, 690, barrel(in));
            for (int u = 326; u <= 350; u += 8) { set(u, y + 10, 690, banner(u % 16 == 6, in)); }
        }

        /** The reactor, in a round and otherwise clear floor: a boss is to be fought here. Its vault opens when it starts. */
        void reactorHall() {
            int y = level[1], cu = 384, cv = 600, high = top[1];
            paintColumns(cu - 22, cu + 22, cv - 30, cv + 29, (u, v) -> {
                double r = around(u, v, cu, cv);
                if (r < 21 && r > 9 && interior(x(u, v), z(u, v)) && u >= 362 && u < 396) {   // rings and rays in the floor
                    int angle = (int) (Math.toDegrees(Math.atan2(v - cv + 0.5, u - cu + 0.5)) + 360) % 45;
                    if (r > 19.8 || r > 12 && r < 13.1) { power(u, y - 1, v, pipe().defaultBlockState(), off(), REACTOR); }
                    else if (angle < 3 || angle > 42) { set(u, y - 1, v, ModBlocks.SMART_RUNE_BRICKS.get()); }
                }
                if (r > 9) { return; }
                for (int py = y; py < high; py++) {
                    int k = py - y, down = high - 1 - py;
                    if (k <= 2 || down <= 2) { if (r <= 9 - Math.min(k, down)) { set(u, py, v, r > 8 - Math.min(k, down) ? polished() : metal().getBlock()); } continue; }
                    if (r > 6.6) { continue; }
                    if (r > 5.5) { if (k % 8 == 6) { set(u, py, v, metal()); } else { set(u, py, v, glass()); } continue; }
                    // The heart: a column that swells in the middle, dead stone until the plant runs.
                    double heart = 1.6 + 2.6 * Math.exp(-Math.pow((k - (high - y) / 2.0) / 5, 2));
                    if (r < heart) { power(u, py, v, (r < heart - 1 ? glow() : pipe()).defaultBlockState(), joint().defaultBlockState(), REACTOR); }
                    else { power(u, py, v, water(), AIR, REACTOR); }
                }
            });
            // Four braces from the floor to the reactor's waist.
            for (int[] at : new int[][]{{366, 576}, {402, 566}, {392, 638}, {402, 620}}) { coil(at[0], at[1], y, 15); }
            // The vault, in the bay: closed by a door of lamps and metal until the reactor starts.
            wall(362, 379, y - 1, y + 20, 646, 647);
            paint(366, 375, y, y + 9, 646, 647, (u, py, v) -> { boolean rim = u == 366 || u == 375 || py == y + 9; return rim ? pipe().defaultBlockState() : null; });
            for (int u = 367; u <= 374; u++) { for (int py = y; py <= y + 8; py++) { for (int v = 646; v <= 647; v++) { boolean seal = Math.hypot(u - 370.5, py - y - 4) < 2.2; power(u, py, v, AIR, seal ? off() : metal(), REACTOR); } } }
            for (int u = 364; u <= 377; u += 4) { set(u, y, 666, chest(in)); }
            set(379, y, 654, chest(back)); set(379, y, 660, chest(back));
            paint(368, 373, y, y + 2, 654, 659, (u, py, v) -> { double r = around(u, v, 371, 657); return r < 3.2 - (py - y) ? polished().defaultBlockState() : null; });
            power(370, y + 4, 656, glow().defaultBlockState(), off(), REACTOR); power(371, y + 4, 656, glow().defaultBlockState(), off(), REACTOR); power(370, y + 4, 657, glow().defaultBlockState(), off(), REACTOR); power(371, y + 4, 657, glow().defaultBlockState(), off(), REACTOR);
            for (int v = 650; v <= 662; v += 6) { box(362, 362, y, y + 8, v, v + 1, pillarBlock()); set(362, y + 5, v, glow()); }
            for (int v = 560; v <= 600; v += 10) { set(363, y + 9, v, banner(v % 20 == 0, fwd)); }
            set(404, y, 558, barrel(back)); set(404, y, 641, barrel(back));
        }

        /** Two turbines lying along the hall, each a long casing between two rotors; the third valve stands between them. */
        void turbines() {
            int y = level[2], cy = y + 9;
            for (int cv : new int[]{552, 608}) {
                int end = 446;
                paint(412, end, y, y + 20, cv - 11, cv + 10, (u, py, v) -> {
                    double r = Math.hypot(py - cy + 0.5, v - cv + 0.5);
                    boolean rotor = u == 414 || u == 415 || u == end - 3 || u == end - 2;
                    if (rotor && r <= 9.2) {
                        double angle = Math.toDegrees(Math.atan2(py - cy + 0.5, v - cv + 0.5)) + 360;
                        return r > 8.1 ? polished().defaultBlockState() : r < 2.5 ? glow().defaultBlockState() : (angle + r * 5) % 45 < 24 ? metal() : null;
                    }
                    if (u >= 418 && u <= end - 6 && r <= 6.3) {
                        int k = u - 418;
                        return k % 8 == 0 ? polished().defaultBlockState() : r > 5.2 ? (v - cv + 0.5) * (v - cv + 0.5) < 2 && py > cy ? Blocks.RED_CONCRETE.defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState() : joint().defaultBlockState();
                    }
                    if (r < 1.5) { return Blocks.GRAY_CONCRETE.defaultBlockState(); }
                    return py < cy - 4 && Math.abs(v - cv + 0.5) < 4 && u >= 418 && u <= end - 6 && (u - 418) % 8 <= 1 ? bricks().defaultBlockState() : null;
                });
                for (int u = 422; u <= end - 6; u += 8) { for (int py = cy - 7; py < cy + 7; py++) { for (int v = cv - 7; v < cv + 7; v++) { double r = Math.hypot(py - cy + 0.5, v - cv + 0.5); if (r <= 6.3 && r > 5.2) { lit(u, py, v, pipe()); } } } }
                riser(430, cv, 2, y + 16, top[2] - 1);
            }
            glassChannel(412, 440, y, 574, 579);
            desk(428, y, 566, 571, 1); desk(428, y, 590, 597, 1);
            set(450, y, 617, chest(in)); set(449, y, 617, barrel(in));
            c.crates(x(446, 606), x(450, 612), y, z(446, 606), z(450, 612), 3, 630);
            rubble(y, 631);
        }

        // ------------------------------------------------------------ half B, lower hall

        /** Where the Darkgocum got in: four black pools, cracked walls and glowing growths around the stairs' foot. */
        void contaminated() {
            int y = level[0] - DROP;
            for (int[] at : new int[][]{{328, 640}, {342, 640}, {328, 672}, {342, 672}}) {
                basin(at[0], at[0] + 10, y, at[1], at[1] + 16, 2, true);
                riser(at[0] + 5, at[1] + 8, 1.5, y + 9, level[0] - 8); set(at[0] + 5, y + 8, at[1] + 8, ModBlocks.SMART_FRACTURED_STONE.get());
            }
            paintColumns(313, 358, 604, 691, (u, v) -> {
                int h = hash(u / 3, v / 3, 640);
                if (h % 9 == 0 && hash(u, v, 641) % 3 != 0) { set(u, y - 1, v, h % 2 == 0 ? ModBlocks.SMART_FRACTURED_SOIL.get() : ModBlocks.SMART_FRACTURED_STONE.get()); }
            });
            paint(313, 358, y + 2, y + 24, 691, 691, (u, py, v) -> { int h = hash(u / 2, py / 2, 642) % 7; return h == 0 ? ModBlocks.SMART_FRACTURED_STONE.get().defaultBlockState() : h == 1 ? ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState() : null; });
            for (int[] at : new int[][]{{344, 586}, {351, 592}, {346, 596}, {356, 584}}) { for (int k = 0; k < 4; k++) { box(at[0] - (k < 2 ? 1 : 0), at[0], y + k, y + k, at[1] - (k < 1 ? 1 : 0), at[1], k == 3 ? glow() : ModBlocks.SMART_FRACTURED_STONE.get()); } }
            set(357, y, 690, chest(back)); set(326, y, 604, chest(out)); set(327, y, 604, barrel(out));
        }

        /** Six filters in two ranks over a grid of glass channels; the last valve in the middle. */
        void filters() {
            int y = level[1] - DROP;
            for (int cu : new int[]{372, 398}) {
                for (int cv : new int[]{564, 584, 634}) {
                    if (cu == 398 && cv == 584 ) { continue; }   // the steps come down here
                    paint(cu - 6, cu + 5, y, y + 25, cv - 6, cv + 5, (u, py, v) -> {
                        double r = around(u, v, cu, cv);
                        int k = py - y;
                        if (k <= 1 || k == 24) { return r < 5.7 ? polished().defaultBlockState() : null; }
                        if (k == 25) { return r < 4 ? metal() : null; }
                        if (r >= 5) { return null; }
                        if (r > 3.9) { return k % 6 == 1 ? metal() : glass(); }
                        return k <= 7 ? (k % 2 == 0 ? ModBlocks.SMART_ASH.get() : ModBlocks.SMART_CRUST.get()).defaultBlockState() : AIR;
                    });
                    paintColumns(cu - 5, cu + 4, cv - 5, cv + 4, (u, v) -> { if (around(u, v, cu, cv) <= 3.9) { for (int k = 8; k <= 21; k++) { power(u, y + k, v, water(), AIR, circuit(u, y)); } } });
                    riser(cu, cv, 1.5, y + 26, level[1] - 8);
                }
            }
            glassChannel(380, 392, y, 560, 594); glassChannel(380, 392, y, 610, 640);
            set(363, y, 600, Blocks.LECTERN.defaultBlockState()); set(363, y, 605, chest(fwd)); set(363, y, 606, barrel(fwd)); set(404, y, 641, chest(back));
            desk(368, y, 652, 662, 1); c.crates(x(374, 660), x(378, 666), y, z(374, 660), z(378, 666), 4, 643);
        }

        /** The flooded channels: a grid of walks between open water, once it flows. */
        void canals() {
            int y = level[2] - DROP;
            for (int u : new int[]{412, 424, 436}) { for (int v : new int[]{546, 559, 598}) { basin(u, u + 9, y, v, v + 10, 2, false); } }
            for (int v : new int[]{574, 602}) {
                paint(420, 421, y, y + 9, v, v + 1, (u, py, pv) -> pillarBlock().defaultBlockState()); paint(446, 447, y, y + 9, v, v + 1, (u, py, pv) -> pillarBlock().defaultBlockState());
            }
            main(410, 458, y + 28, 590, 4, true); main(410, 470, y + 28, 566, 4, true);
            set(450, y, 617, chest(in)); set(449, y, 617, barrel(in)); set(411, y, 534, barrel(fwd));
            for (int u : new int[]{417, 429, 441}) { box(u, u, y - 3, y + 1, 551, 551, pillarBlock()); set(u, y + 2, 551, glow()); box(u, u, y - 3, y + 1, 603, 603, pillarBlock()); set(u, y + 2, 603, glow()); }
            rubble(y, 644);
            // Two water wheels over the channels, on their trestles.
            for (int cv : new int[]{551, 603}) {
                int cu = 429, cy = y + 7;
                paint(cu - 9, cu + 8, y - 2, y + 16, cv - 3, cv + 2, (u, py, v) -> {
                    double r = Math.hypot(u - cu + 0.5, py - cy + 0.5), angle = (Math.toDegrees(Math.atan2(py - cy + 0.5, u - cu + 0.5)) + 360) % 45;
                    int d = v < cv ? cv - 1 - v : v - cv;
                    if (d == 2) { return r < 1.5 ? polished().defaultBlockState() : py >= y && py < cy && Math.abs(Math.abs(u - cu + 0.5) - (cy - py) * 0.6) < 1 ? ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState() : null; }
                    if (r < 1.5) { return metal(); }
                    if (r > 8.6) { return null; }
                    return r > 7.4 ? (d == 1 ? ModBlocks.SMART_CRIMSON_PLANKS.get() : ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get()).defaultBlockState() : d == 1 && (angle < 32 / r || angle > 45 - 32 / r) ? ModBlocks.SMART_CRIMSON_PLANKS.get().defaultBlockState() : null;
                });
            }
        }

        // ------------------------------------------------------------ across the void

        /** A walkway on top of a main pipe, from the torn edge to the hub, one step down every six blocks. */
        void leg(int below) {
            int from = level[2] - below, to = HUB_LEVEL - below, steps = Math.abs(from - to), dir = Integer.signum(to - from), circuit = (a ? 0 : 2) + (below > 0 ? 1 : 0);
            paintColumnsAny(446, HUB - 12, LEG - 9, LEG + 8, (u, v) -> {
                int d = v < LEG ? LEG - 1 - v : v - LEG, k = Math.floorDiv(u - 457, 6) + 1, done = Math.max(0, Math.min(steps, k)), y = from + dir * done;
                boolean step = u >= 457 && k <= steps && Math.floorMod(u - 457, 6) == 0;
                if (d <= 3) {
                    c.air(x(u, v), x(u, v), y, y + 9, z(u, v), z(u, v));
                    set(u, y - 1, v, u % 6 == 2 && d == 0 ? glow() : d == 3 ? joint() : polished());
                    if (step && dir < 0) { set(u, y, v, stairs(back)); }
                    if (step && dir > 0) { set(u, y - 1, v, stairs(fwd)); }
                }
                if (d == 4 && u >= 454) {
                    set(u, y - 1, v, metal()); set(u, y, v, u % 12 == 0 ? pillarBlock().defaultBlockState() : polished().defaultBlockState());
                    if (u % 12 == 0) { set(u, y + 1, v, glow()); } else { set(u, y + 1, v, slab()); }
                }
                if (u < 452) { return; }
                for (int py = y - 11; py <= y - 2; py++) {   // the pipe itself
                    double r = Math.hypot(py - y + 6.5, v - LEG + 0.5);
                    if (r <= 5 && r > 3.8) { if (u % 11 == 4 || u % 11 == 5) { c.power(x(u, v), py, z(u, v), circuit, pipe().defaultBlockState(), off()); } else { set(u, py, v, metal()); } }
                    else if (r <= 3.8) { set(u, py, v, joint()); }
                    else if (r <= 6 && u % 11 == 0) { set(u, py, v, polished()); }
                }
            });
        }
        private void paintColumnsAny(int u0, int u1, int v0, int v1, Column column) {
            for (int u = u0; u <= u1; u++) { for (int v = v0; v <= v1; v++) { if (c.has(x(u, v), z(u, v))) { column.at(u, v); } } }
        }
    }

    /**
     * The hub: two round platforms, one for each hall, hung around a column of light with a ladder, where the mains of the
     * two halves meet. When the reactor starts, water pours from the upper one into the ring of the lower one.
     */
    private static void hub(SmartMonumentCanvas c) {
        for (int x = HUB - 18; x < HUB + 18; x++) {
            for (int z = HUB - 18; z < HUB + 18; z++) {
                if (!c.has(x, z)) { continue; }
                double r = Math.hypot(x - HUB + 0.5, z - HUB + 0.5);
                if (r > 16.4) { continue; }
                boolean arrival = x < HUB && z >= LEG - 4 && z < LEG + 4 || z < HUB && x >= LEG - 4 && x < LEG + 4;
                int ax = x < HUB ? HUB - 1 - x : x - HUB, az = z < HUB ? HUB - 1 - z : z - HUB, a = Math.max(ax, az), b = Math.min(ax, az);
                for (int below : new int[]{0, DROP}) {
                    int y = HUB_LEVEL - below;
                    c.air(x, x, y, y + 9, z, z);
                    boolean ring = below > 0 && r > 10.4 && r < 13.6 && !arrival;
                    for (int k = 1; k <= 7; k++) {
                        double edge = 16.4 - (k > 2 ? (k - 2) * 2.4 : 0);
                        if (r > edge) { continue; }
                        if (ring && k == 1) { c.power(x, y - 1, z, REACTOR, water(), AIR); continue; }
                        c.set(x, y - k, z, k == 1 ? (r > 15.2 ? pipe() : r > 9 && r < 10.2 ? ModBlocks.SMART_RUNE_BRICKS.get() : b <= 1 ? glow() : (ax + az) % 6 == 0 ? joint() : polished()) : k == 2 ? bricks() : metal().getBlock());
                    }
                    if (r > 15.2 && !arrival) { c.set(x, y, z, (ax + az) % 5 == 0 ? pillarBlock() : polished()); if ((ax + az) % 5 == 0) { c.set(x, y + 1, z, glow()); } }
                }
                // The column between them, up to a crown over the upper platform.
                if (r < 3.7) {
                    for (int y = HUB_LEVEL - DROP; y <= HUB_LEVEL + 14; y++) {
                        int k = Math.floorMod(y - HUB_LEVEL, 9);
                        BlockState skin = k == 0 || k == 8 ? polished().defaultBlockState() : metal();
                        if (r > 2.6 && k == 4) { c.power(x, y, z, REACTOR, pipe().defaultBlockState(), off()); } else { c.set(x, y, z, r > 2.6 ? skin : joint().defaultBlockState()); }
                    }
                }
                if (r < 5) { for (int y = HUB_LEVEL + 15; y <= HUB_LEVEL + 24; y++) { double s = Math.hypot(r, y - HUB_LEVEL - 19.5); if (s < 4.8) { if (s > 3.6) { c.power(x, y, z, REACTOR, pipe().defaultBlockState(), off()); } else { c.set(x, y, z, joint()); } } } }
                // The spire under the lower platform.
                for (int k = 8; k <= 40; k++) { if (a <= (40 - k) / 7) { c.set(x, HUB_LEVEL - DROP - k, z, k == 40 ? glow() : a == (40 - k) / 7 && b == 0 ? pipe() : k % 8 == 0 ? polished() : bricks()); } }
            }
        }
        // The ladder, on the column's far side, through a hatch in the upper platform.
        int lx = HUB + 4, z = HUB;
        c.box(lx - 1, lx - 1, HUB_LEVEL - DROP, HUB_LEVEL + 1, z, z, polished());
        c.air(lx, lx, HUB_LEVEL - 8, HUB_LEVEL, z, z);
        c.box(lx, lx, HUB_LEVEL - DROP, HUB_LEVEL, z, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        // Spouts of the upper platform, over the ring of the lower one: water sources behind a lip, falling 40 blocks.
        for (int sx = 0; sx < 2; sx++) {
            for (int sz = 0; sz < 2; sz++) {
                for (int[] o : new int[][]{{8, 8}, {8, 9}, {9, 8}}) {
                    int[] p = {sx == 0 ? HUB + o[0] : HUB - 1 - o[0], sz == 0 ? HUB + o[1] : HUB - 1 - o[1]};
                    c.air(p[0], p[0], HUB_LEVEL - 8, HUB_LEVEL - 2, p[1], p[1]); c.set(p[0], HUB_LEVEL - 1, p[1], polished()); c.power(p[0], HUB_LEVEL - 2, p[1], REACTOR, water(), AIR); }
            }
        }
    }
}

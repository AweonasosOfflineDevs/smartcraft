package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector I, the Great Deployment Hangar, as rebuilt in version 15 (docs/sector-1-hangar.md). The first design
 * (SmartMonumentHangar, version 14) followed the ring's tilt and its stepped outline, so its floors rose a block every
 * six and its walls zigzagged. Here every floor is level and every room is a rectangle, mirrored north and south:
 *
 * w (blocks from the middle, both ways) 0..95 Great Hangar | 98..117 side rooms on two storeys | 120..143 gallery with a
 * garden and the stairs between halls | 146..215 wing (customs north, commander's chamber south) | 218..239 vestibule,
 * whose floor is level with the tower's. The same walls divide the lower hall.
 *
 * Coordinates are relative to the ring's centre: x grows outwards (east), s is the side (-1 north, 1 south).
 */
final class SmartMonumentSectorOne {
    private SmartMonumentSectorOne() {}

    /** First free layer of the upper and of the lower hall; the floor's top block is right below. Level with the towers' halls. */
    static final int UP = 62, LOW = 16;
    private static final int LOW_TOP = 55, CATWALK = UP + 16, END = 239;
    /** Middle line of the centre rooms and of the wings (which stand one footprint pixel closer to the arena), and the towers'. */
    private static final int CENTRE = 720, WING = 696, TOWER = 660;
    /** The launch gate in the outer wall, under the ring's strip of light, and how far its platform stands out. */
    private static final int GATE_HALF = 20, GATE_HIGH = 12, LAUNCH = 28;

    static boolean contains(int x, int z) { return x > 0 && z >= -END - 1 && z <= END; }
    static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), maxX = chunk.getMaxBlockX() - CENTER.getX();
        int minZ = chunk.getMinBlockZ() - CENTER.getZ(), maxZ = chunk.getMaxBlockZ() - CENTER.getZ();
        // The slivers of the band beside the towers (to z 290) are walled up too.
        return maxX >= INNER - 80 && minX <= RADIUS + LAUNCH + 2 && maxZ >= -290 && minZ <= 290;
    }

    static void build(SmartMonumentCanvas c) {
        if (!c.touches(INNER - 80, RADIUS + LAUNCH + 2, -290, 290)) { return; }
        if (!c.preview()) { shell(c); }
        for (int s = -1; s <= 1; s += 2) { outside(new Side(c, s)); }
        if (c.preview()) { return; }
        for (int s = -1; s <= 1; s += 2) {
            Side p = new Side(c, s);
            walls(p);
            hangar(p); gallery(p); vestibule(p);
            if (s < 0) { control(p); quarters(p); customs(p); } else { auxiliary(p); armoury(p); commander(p); }
            lowerCentre(p); lowerRooms(p); lowerWing(p); lowerVestibule(p);
        }
        grandStair(c);
        core(c);
        SmartMonumentLaunch.build(c);
    }

    /** One side of the sector, seen in w: the distance from its middle. */
    private static final class Side {
        final SmartMonumentCanvas c; final int s; final Direction out, in;
        Side(SmartMonumentCanvas c, int s) { this.c = c; this.s = s; out = s > 0 ? Direction.SOUTH : Direction.NORTH; in = out.getOpposite(); }
        int z(int w) { return s > 0 ? w : -w - 1; }
        int w(int z) { return z < 0 ? -z - 1 : z; }
        void box(int x0, int x1, int y0, int y1, int w0, int w1, BlockState state) { c.box(x0, x1, y0, y1, z(w0), z(w1), state); }
        void box(int x0, int x1, int y0, int y1, int w0, int w1, Block block) { c.box(x0, x1, y0, y1, z(w0), z(w1), block); }
        void air(int x0, int x1, int y0, int y1, int w0, int w1) { c.air(x0, x1, y0, y1, z(w0), z(w1)); }
        void paint(int x0, int x1, int y0, int y1, int w0, int w1, Paint paint) { c.paint(x0, x1, y0, y1, z(w0), z(w1), (x, y, z) -> paint.at(x, y, w(z))); }
        void set(int x, int y, int w, BlockState state) { c.set(x, y, z(w), state); }
        void set(int x, int y, int w, Block block) { c.set(x, y, z(w), block); }
        /** Masonry in the ring's giant blocks. */
        void wall(int x0, int x1, int y0, int y1, int w0, int w1, boolean faceX) { c.paint(x0, x1, y0, y1, z(w0), z(w1), (x, y, z) -> SmartMonumentCanvas.wall(x, y, z, faceX)); }
        void flight(int x, int y, int w, Direction up, int width, int steps, int under) {
            boolean alongX = up.getAxis() == Direction.Axis.X;
            c.flight(x, y, z(w), up, alongX ? out : Direction.EAST, width, steps, under);
        }
    }
    private static int fromLine(int x, int line) { return x < line ? line - 1 - x : x - line; }
    private static int line(int w) { return w < 144 ? CENTRE : WING; }

    // ---------------------------------------------------------------- the empty rooms

    /** First solid layer over the upper hall: a barrel vault over the hangar and the wings, flat elsewhere. */
    private static int vault(int x, int w) {
        if (w >= 98 && w <= 143) { return 93; }
        if (w >= 216) { return 90; }
        double d = Math.min(fromLine(x, line(w)) + 0.5, 44) / 44, rise = Math.sqrt(1 - d * d);
        return w < 98 ? 98 + (int) (11 * rise) : 95 + (int) (9.5 * rise);
    }

    private static void shell(SmartMonumentCanvas c) {
        for (int x = Math.max(c.minX, INNER - 80); x <= Math.min(c.maxX, RADIUS); x++) {
            for (int z = Math.max(c.minZ, -290); z <= Math.min(c.maxZ, 290); z++) {
                int w = z < 0 ? -z - 1 : z, base = (int) Math.floor(x * 0.16);
                if (!interior(x, z)) { continue; }
                if (w > END) {
                    // Beside the towers the band leaves a dead sliver: walled up.
                    if (x >= TOWER + 36) { c.paint(x, x, base + LOWER_BOTTOM, base + UPPER_TOP, z, z, (px, py, pz) -> SmartMonumentCanvas.wall(px, py, pz, false)); }
                    continue;
                }
                c.box(x, x, base + FLOOR_BOTTOM, LOW - 2, z, z, joint());
                c.set(x, LOW - 1, z, floor(x, w, LOW));
                c.air(x, x, LOW, LOW_TOP, z, z);
                boolean beam = Math.floorMod(w, 12) == 0 || Math.floorMod(w, 12) == 11;
                int d = fromLine(x, line(w));
                if (beam) { c.set(x, LOW_TOP, z, Math.floorMod(d, 10) == 4 ? glow() : polished()); }
                c.box(x, x, LOW_TOP + 1, UP - 2, z, z, bricks());
                c.set(x, UP - 1, z, floor(x, w, UP));
                int top = vault(x, w);
                c.air(x, x, UP, top - 1, z, z);
                c.paint(x, x, top, base - 4, z, z, (px, py, pz) -> py == top ? bricks().defaultBlockState() : joint().defaultBlockState());
                boolean rib = Math.floorMod(w, 24) >= 10 && Math.floorMod(w, 24) <= 13;
                if (rib) { c.set(x, top - 1, z, Math.floorMod(d, 8) == 3 ? glow() : polished()); }
                else if (d == 23 && (w < 96 || w > 145 && w < 216)) { c.set(x, top, z, pipe()); }
            }
        }
    }

    /** Paving in 6x6 slabs with dark joints and a light every 12 blocks, the same pattern everywhere so rooms read as regular. */
    private static BlockState floor(int x, int w, int level) {
        int lx = Math.floorMod(x, 6), lw = Math.floorMod(w, 6);
        boolean even = Math.floorMod(Math.floorDiv(x, 6) + Math.floorDiv(w, 6), 2) == 0;
        if (lx == 0 && lw == 0 && even) { return glow().defaultBlockState(); }
        if (lx == 0 || lw == 0) { return joint().defaultBlockState(); }
        int h = hash(x, w, level) % 40;
        if (h == 0) { return ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState(); }
        return (even ? polished() : pavement()).defaultBlockState();
    }

    private static void walls(Side p) {
        for (int level : new int[]{UP, LOW}) {
            int top = level == UP ? 104 : LOW_TOP;
            for (int w : new int[]{96, 118, 144, 216}) {
                p.c.paint(620, 767, level, top, p.z(w), p.z(w + 1), (x, y, z) -> interior(x, z) && (y < UP || y < vault(x, p.w(z))) ? SmartMonumentCanvas.wall(x, y, z, false) : null);
                boolean armoured = level == UP && w == 144 && p.s > 0;
                gate(p, w, w < 144 ? CENTRE : WING, level, armoured ? 10 : 8, armoured ? 20 : 14);
            }
        }
        p.wall(676, 763, LOW, LOW_TOP, 32, 33, false);
        gate(p, 32, CENTRE, LOW, 8, 14);
        rose(p, 96, CENTRE, 99, 4); rose(p, 144, WING, p.s > 0 ? 99 : 88, 4); rose(p, 216, WING, 87, 3); rose(p, 96, CENTRE, LOW + 27, 5); rose(p, 144, WING, LOW + 27, 5); rose(p, 216, WING, LOW + 27, 5); rose(p, 32, CENTRE, LOW + 27, 5);
        for (int x : new int[]{WING - 27, WING - 17, WING + 14, WING + 24}) { drape(p, x, 215, 70, 94); drape(p, x, 146, 70, 94); }
        for (int x : new int[]{736, 748}) { drape(p, x, 95, CATWALK + 4, 98); }
        for (int x : new int[]{684, 696, 741, 753}) { drape(p, x, 95, LOW + 10, LOW + 32); drape(p, x, 34, LOW + 10, LOW + 32); drape(p, x, 31, LOW + 10, LOW + 32); }
        // Lights set in the long walls, at regular steps: under the catwalks and on both sides of the lower hall.
        for (int level : new int[]{UP, LOW}) {
            for (int w = 3; w < END; w += 6) {
                if (w == 117 || w == 144 || w == 216) { continue; }   // the dividing walls
                int inner = w < 120 ? 675 : w < 218 ? 651 : 627, outer = w < 144 ? 764 : 740;
                for (int x : new int[]{inner, outer}) {
                    boolean gap = x == 764 && level == UP && w < 24;
                    for (int k : level == UP ? new int[]{6} : new int[]{6, 20, 34}) { if (!gap) { p.box(x, x, level + k, level + k, w, w + 1, glow()); p.box(x, x, level + k - 1, level + k - 1, w, w + 1, polished()); p.box(x, x, level + k + 1, level + k + 1, w, w + 1, polished()); } }
                }
            }
        }
        // And on both faces of the dividing walls, away from their gates.
        for (int w : new int[]{32, 96, 118, 144, 216}) {
            for (int level : new int[]{UP, LOW}) {
                if (w == 32 && level == UP) { continue; }
                int line = w < 144 ? CENTRE : WING;
                for (int d = 14; d < 44; d += 6) {
                    for (int x : new int[]{line - 1 - d, line + d}) {
                        for (int k : level == UP ? new int[]{6, 22} : new int[]{6, 20, 34}) { p.box(x, x, level + k, level + k, w, w + 1, glow()); p.box(x, x, level + k - 1, level + k - 1, w, w + 1, polished()); p.box(x, x, level + k + 1, level + k + 1, w, w + 1, polished()); }
                    }
                }
            }
        }
        // From the hangar's end gallery onto the upper storey of the side rooms.
        p.air(716, 723, CATWALK + 1, CATWALK + 6, 96, 97);
        p.box(715, 724, CATWALK + 7, CATWALK + 7, 96, 97, pipe());
        p.box(715, 715, CATWALK + 1, CATWALK + 6, 96, 97, polished()); p.box(724, 724, CATWALK + 1, CATWALK + 6, 96, 97, polished());
    }

    /** A round emblem of light in a dividing wall, seen from both rooms. */
    private static void rose(Side p, int w, int line, int y, int radius) {
        p.paint(line - radius - 2, line + radius + 1, y - radius - 2, y + radius + 1, w, w + 1, (x, py, pw) -> {
            if (py >= UP && py >= vault(x, w)) { return null; }
            double dx = Math.abs(x - line + 0.5), dy = Math.abs(py - y + 0.5), r = Math.hypot(dx, dy);
            if (r > radius + 1.4) { return null; }
            if (r > radius + 0.3) { return polished().defaultBlockState(); }
            if (r > radius - 0.8) { return pipe().defaultBlockState(); }
            return (r < 1.5 || Math.abs(dx - dy) < 0.4 ? glow() : dx < 1 || dy < 1 ? ModBlocks.SMART_RUNE_BRICKS.get() : joint()).defaultBlockState();
        });
    }
    /** A long red standard with a black border and a burning seal, hung flat against a wall. */
    private static void drape(Side p, int x0, int w, int y0, int y1) {
        p.paint(x0 - 1, x0 + 3, y0, y1, w, w, (x, y, pw) -> {
            int d = Math.abs(x - x0 - 1), k = y - y0;
            if (y >= UP && y >= vault(x, w)) { return null; }
            if (y == y1) { return polished().defaultBlockState(); }
            if (k < d) { return null; }   // it ends in a point
            return (d == 2 || k == d ? Blocks.BLACK_WOOL : k >= 10 && k <= 14 && d + Math.abs(k - 12) == 2 ? Blocks.BLACK_WOOL : d == 0 && k == 12 ? glow() : Blocks.RED_WOOL).defaultBlockState();
        });
    }

    /** A gate with cut corners through a 2-thick wall: a line of light, a carved frame and a jewel over it. */
    private static void gate(Side p, int w, int line, int level, int half, int high) {
        p.paint(line - half - 3, line + half + 2, level, level + high + 6, w, w + 1, (x, y, pw) -> {
            int d = fromLine(x, line), k = y - level, cut = d >= half - 1 ? 3 : d >= half - 3 ? 1 : 0;
            if (d < half && k < high - cut) { return AIR; }
            if (d <= half && k <= high - (d >= half - 1 ? 2 : 0)) { return pipe().defaultBlockState(); }
            if (d <= half + 2 && k <= high + 2) { return polished().defaultBlockState(); }
            int jewel = d + Math.abs(k - high - 4);
            return jewel <= 1 ? glow().defaultBlockState() : jewel <= 2 ? polished().defaultBlockState() : null;
        });
        // A red runner through the gate.
        p.box(line - 3, line + 2, level, level, w - 2, w + 3, Blocks.RED_CARPET);
    }

    /** What shows from outside: regular windows of red glass, and the launch gate with its platform. */
    private static void outside(Side p) {
        SmartMonumentCanvas c = p.c;
        BlockState pane = c.preview() ? FILLER.defaultBlockState() : glass();
        for (int w = 0; w < 216; w += 24) {
            int outer = w < 142 ? 764 : 740, inner = w < 122 ? 672 : 648, high = w >= 120 ? 91 : 96;
            if (w == 144) { continue; }   // the outline steps here
            for (int x : new int[]{outer, inner}) {
                boolean behindStair = x == inner && w == 0;
                if (!behindStair) { window(p, x, w, 86, high, pane); }
                window(p, x, w, 42, 52, pane);
            }
        }
        // The launch gate, right under the strip of light of the outer wall.
        if (!c.preview()) {
            p.paint(764, 767, UP - 1, UP + GATE_HIGH - 1, 0, GATE_HALF + 1, (x, y, w) -> y < UP ? polished().defaultBlockState()
                    : w < GATE_HALF ? AIR : pipe().defaultBlockState());
        } else { p.box(764, 767, UP, UP + GATE_HIGH - 1, 0, GATE_HALF - 1, FILLER); }
        p.paint(768, 767 + LAUNCH, UP - 9, UP, 0, GATE_HALF, (x, y, w) -> {
            int far = x - 768, half = GATE_HALF - Math.max(0, far - 14) / 2;   // it narrows towards its tip
            if (w > half) { return null; }
            boolean rim = w == half || far == LAUNCH - 1;
            if (y == UP) { return rim && far % 6 == 5 ? glow().defaultBlockState() : null; }
            if (y == UP - 1) {
                return (rim ? pipe() : w <= 1 && far % 4 < 2 || w == 12 - far % 12 && far < 24 ? glow() : (far + w) % 6 == 0 ? joint() : polished()).defaultBlockState();
            }
            int deep = UP - 1 - y;
            if (deep <= 2) { return (rim ? polished() : bricks()).defaultBlockState(); }
            return w % 10 >= 7 && deep <= 8 - far / 4 ? metal() : null;   // brackets back to the wall
        });
    }
    private static void window(Side p, int x, int w, int y0, int y1, BlockState pane) {
        for (int side = 0; side <= (w == 0 ? 0 : 1); side++) {
            boolean far = side == 0;
            int from = far ? w : w - 4;
            p.paint(x, x + 3, y0 - 1, y1 + 1, from, from + 3, (px, y, pw) -> {
                boolean frame = y < y0 || y > y1 || (far ? pw == from + 3 : pw == from);
                return frame ? polished().defaultBlockState() : px == x + 1 || px == x + 2 ? pane : AIR;
            });
        }
    }

    // ---------------------------------------------------------------- 04 the Great Hangar

    private static void hangar(Side p) {
        SmartMonumentCanvas c = p.c;
        // Catwalks along both walls and across the far end, over columns every 24 blocks.
        for (boolean inner : new boolean[]{true, false}) {
            int x0 = inner ? 676 : 753, x1 = inner ? 686 : 763, rail = inner ? 686 : 753, col = inner ? 681 : 754;
            p.paint(x0, x1, CATWALK, CATWALK, 0, 95, (x, y, w) -> (Math.floorMod(w, 12) == 0 && (x - x0) % 5 == 2 ? glow() : x == rail ? pipe() : polished()).defaultBlockState());
            p.paint(rail, rail, CATWALK + 1, CATWALK + 1, 0, 89, (x, y, w) -> inner && w >= 23 && w <= 27 ? null : w % 6 == 5 ? pillarBlock().defaultBlockState() : slab());
            for (int w = 12; w < 96; w += 24) {
                boolean overGate = !inner && w == 12;
                int cw = w;
                p.paint(col, col + 4, overGate ? CATWALK + 1 : UP, 104, w - 2, w + 1, (x, y, pw) -> {
                    if (y >= vault(x, pw)) { return null; }
                    int k = y - UP;
                    boolean corner = (x == col || x == col + 4) && (pw == cw - 2 || pw == cw + 1);
                    if (k <= 1 || k == 15 || k == 17 || k >= 33) { return polished().defaultBlockState(); }
                    return corner ? pillarBlock().defaultBlockState() : x == (inner ? col + 4 : col) ? pipe().defaultBlockState() : bricks().defaultBlockState();
                });
                Direction face = inner ? Direction.EAST : Direction.WEST;
                int bx = inner ? col + 5 : col - 1;
                if (!overGate) { for (int k = 13; k >= 7; k -= 6) { p.set(bx, UP + k, w, banner(k == 13, face)); p.set(bx, UP + k, w - 1, banner(k == 13, face)); } }
            }
            // Under the catwalk: benches, lockers and stores between the columns.
            int wallX = inner ? 676 : 763;
            for (int w = 24; w < 90; w += 24) {
                if (w == 24 && !inner) { continue; }
                for (int i = -7; i <= 6; i++) {
                    p.box(wallX, wallX, UP, UP + 4, w + i, w + i, Math.floorMod(i, 4) == 0 ? polished().defaultBlockState() : metal());
                    if (Math.floorMod(i, 4) == 2) { p.set(wallX, UP + 1, w + i, barrel(inner ? Direction.EAST : Direction.WEST)); }
                }
                p.set(wallX, UP + 3, w, glow()); p.set(wallX, UP + 3, w - 1, glow());
                int bench = inner ? 679 : 760;
                for (int i = -4; i <= 3; i++) { p.set(bench, UP, w + i, seat(inner ? Direction.EAST : Direction.WEST)); }
            }
        }
        p.paint(687, 752, CATWALK, CATWALK, 90, 95, (x, y, w) -> (w == 90 ? pipe() : Math.floorMod(x, 12) == 6 && w == 93 ? glow() : polished()).defaultBlockState());
        p.paint(687, 752, CATWALK + 1, CATWALK + 1, 90, 90, (x, y, w) -> x % 6 == 0 ? pillarBlock().defaultBlockState() : slab());
        for (int x : new int[]{700, 739}) { p.box(x, x + 1, UP, CATWALK - 1, 91, 92, pillarBlock()); }

        // Lamps under every rib.
        for (int w = 12; w < 96; w += 24) {
            for (int x : new int[]{704, 735}) { if (!(x == 704 && w == 12)) { c.lamp(x, vault(x, w) - 1, p.z(w), 7); } }
        }
        // Crane rail along the crown of the vault, with a trolley and its load.
        p.box(718, 721, 104, 105, 0, 95, polished()); p.paint(719, 720, 103, 103, 0, 95, (x, y, w) -> (w % 8 == 3 ? glow() : joint()).defaultBlockState());
        int load = p.s < 0 ? 40 : 78;
        boolean crane = p.s < 0 && c.launch;   // that load is the mission's (SmartMonumentLaunch)
        if (!crane) { p.box(717, 722, 100, 103, load - 2, load + 2, metal()); }
        for (int x : crane ? new int[0] : new int[]{717, 722}) { for (int w : new int[]{load - 2, load + 2}) { p.box(x, x, 92, 99, w, w, Blocks.CHAIN); } }
        if (!crane) { p.paint(716, 723, 86, 91, load - 4, load + 4, (x, y, w) -> {
            boolean ex = x == 716 || x == 723, ew = w == load - 4 || w == load + 4, ey = y == 86 || y == 91;
            return (ex && ew || ex && ey || ew && ey ? polished() : ex && w % 3 == 0 ? pipe() : ModBlocks.SMART_RUINED_METAL.get()).defaultBlockState();
        }); }

        // The nave: guiding lights from the end gate to the middle, and from the statue out to the launch gate.
        p.paint(714, 725, UP - 1, UP - 1, 14, 95, (x, y, w) -> x == 714 || x == 725 ? pipe().defaultBlockState() : fromLine(x, CENTRE) == Math.floorMod(w, 8) / 2 ? glow().defaultBlockState() : null);
        p.paint(700, 763, UP - 1, UP - 1, 0, 13, (x, y, w) -> w == 13 ? pipe().defaultBlockState() : x > 727 && w == Math.floorMod(-x, 10) ? glow().defaultBlockState() : null);
        // A round seal in the middle of the hall.
        p.paint(708, 731, UP - 1, UP - 1, 0, 11, (x, y, w) -> {
            double r = Math.hypot(x - 719.5, w + 0.5);
            return r > 11.6 ? null : r > 10.4 ? pipe().defaultBlockState() : r > 9 ? polished().defaultBlockState() : r > 5.4 && r < 6.6 ? glow().defaultBlockState()
                    : (Math.abs(x - 719.5) - w - 0.5) * (Math.abs(x - 719.5) - w - 0.5) < 1.2 ? ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState() : joint().defaultBlockState();
        });

        pad(p, 728, 18); pad(p, 728, 46); pad(p, 688, 46);
        if (p.s < 0) {
            fighter(p, 740, 30, false); transport(p, 740, 58); fighter(p, 700, 58, true);
        } else {
            fighter(p, 740, 30, false); if (!c.launch) { walker(p, 740, 58); }
            c.guardian(696, UP, p.z(52), Direction.EAST, true); c.guardian(696, UP, p.z(69), Direction.EAST, false);
        }
        // The corners by the far gate: cargo on the inner side, fuel on the outer one.
        c.crates(688, 697, UP, p.z(74), p.z(81), 5, 401); c.crates(688, 693, UP, p.z(82), p.z(87), 3, 405); c.crates(700, 707, UP, p.z(76), p.z(81), 3, 409);
        p.set(699, UP, 84, barrel(Direction.UP)); p.set(700, UP, 84, barrel(Direction.UP)); p.set(700, UP + 1, 84, barrel(p.in));
        c.tank(738, UP, p.z(80), 4, 11, 9); c.tank(748, UP, p.z(80), 4, 11, p.s < 0 ? 9 : 4);
        p.box(738, 748, UP + 12, UP + 12, 80, 80, pipe()); p.box(743, 743, UP, UP + 11, 80, 80, pipe());
        // Control desks facing the pads.
        c.console(p.s < 0 ? 730 : 737, UP, p.z(44), p.in, 8);
        c.console(p.s < 0 ? 702 : 709, UP, p.z(44), p.in, 8);
    }

    /** A deployment pad, 24x24 and flush with the floor: a border of light, corner marks and a target in the middle. */
    private static void pad(Side p, int x0, int w0) {
        p.paint(x0, x0 + 23, UP - 1, UP - 1, w0, w0 + 23, (x, y, w) -> {
            int a = Math.min(x - x0, x0 + 23 - x), b = Math.min(w - w0, w0 + 23 - w), edge = Math.min(a, b), wide = Math.max(a, b);
            if (edge == 0) { return pipe().defaultBlockState(); }
            if (edge == 1) { return polished().defaultBlockState(); }
            if (edge == 3 && wide <= 7) { return glow().defaultBlockState(); }
            double r = Math.hypot(x - x0 - 11.5, w - w0 - 11.5);
            if (r > 6.4 && r < 7.6) { return glow().defaultBlockState(); }
            return ((x + w) % 8 == 0 ? joint() : (x + w) % 8 < 4 ? pavement() : polished()).defaultBlockState();
        });
    }

    /** A swept-wing fighter, 21 long and 19 wide, its nose outwards. A wreck has lost a wing and part of its hull. */
    private static void fighter(Side p, int cx, int cw, boolean wreck) {
        p.paint(cx - 11, cx + 10, UP, UP + 9, cw - 10, cw + 9, (x, y, w) -> {
            int f = x - cx, a = fromLine(w, cw), k = y - UP;
            if (wreck && (w > cw + 4 || hash(x, y * 57 + w, 77) % 5 == 0 && k > 2)) { return null; }
            BlockState hull = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), trim = Blocks.GRAY_CONCRETE.defaultBlockState(), red = Blocks.RED_CONCRETE.defaultBlockState(), light = pipe().defaultBlockState();
            if (k <= 1) { return (f == 4 && a == 0 || f == -5 && a == 3) ? pillarBlock().defaultBlockState() : null; }
            int body = f >= 8 ? 0 : f >= 5 ? 1 : f >= -8 ? 2 : 1;
            if (k == 2) { return a <= body - 1 && f <= 7 ? joint().defaultBlockState() : null; }
            // Wings: swept back, two blocks thick at the root, edged with light.
            int span = f > 2 || f < -8 ? 0 : f > -5 ? 4 - f : 9;
            if (k == 3 && a > body && a <= Math.min(span, 9)) { return a == Math.min(span, 9) ? light : f == -8 ? trim : a == 6 || a == 7 ? red : hull; }
            if (k == 4 && a > body && a <= 4 && f <= 0 && f >= -8) { return trim; }
            if (k == 4 && a == 8 && f >= -8 && f <= -4) { return hull; }
            if (a <= body && k <= 4) { return f == 10 ? glow().defaultBlockState() : f <= -10 ? (a == 1 || k == 4 ? glow() : joint()).defaultBlockState() : k == 3 && a == body ? trim : f == 6 || f == 7 ? red : hull; }
            if (k == 5 && a <= 1 && f <= 6 && f >= -9) { return f >= 1 && f <= 5 ? Blocks.TINTED_GLASS.defaultBlockState() : hull; }
            if (k == 6 && a == 0 && f <= 4 && f >= -8) { return f >= 1 ? Blocks.TINTED_GLASS.defaultBlockState() : trim; }
            // Twin tail fins.
            return a == 3 && k >= 5 && k <= 8 && f >= -10 && f <= -5 - (k - 5) ? k == 8 ? light : k == 7 ? red : trim : null;
        });
        if (!wreck) { return; }
        // Scaffolding, parts and tools around it.
        p.box(cx - 9, cx + 6, UP + 6, UP + 6, cw + 6, cw + 8, ModBlocks.SMART_CRIMSON_SLAB.get());
        for (int x : new int[]{cx - 9, cx - 2, cx + 6}) { for (int w : new int[]{cw + 6, cw + 8}) { p.box(x, x, UP, UP + 6, w, w, ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get()); } }
        p.box(cx + 7, cx + 7, UP, UP + 6, cw + 7, cw + 7, pillarBlock());
        p.box(cx + 8, cx + 8, UP, UP + 6, cw + 7, cw + 7, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.set(cx - 6, UP, cw + 7, Blocks.ANVIL); p.set(cx - 4, UP, cw + 7, Blocks.SMITHING_TABLE); p.set(cx + 1, UP, cw + 7, barrel(Direction.UP)); p.set(cx + 3, UP, cw + 7, Blocks.CRAFTING_TABLE);
        for (int i = 0; i < 9; i++) { p.set(cx - 8 + 2 * i, UP, cw + 4 - i % 3, i % 3 == 0 ? glow().defaultBlockState() : metal()); }
    }

    /** A heavy transport, 20 long, 11 wide and 9 high, its ramp down towards the nave and its hold open. */
    private static void transport(Side p, int cx, int cw) {
        p.paint(cx - 10, cx + 10, UP, UP + 10, cw - 8, cw + 7, (x, y, w) -> {
            int f = x - cx, a = fromLine(w, cw), k = y - UP;
            if (a >= 6) {   // engines on both sides
                int e = Math.abs(f + 3), r = Math.abs(k - 5) + Math.abs(a - 6);
                return e <= 5 && a <= 7 && k >= 4 && k <= 6 ? (f == -8 ? glow() : e == 5 || r == 2 ? Blocks.GRAY_CONCRETE : Blocks.RED_CONCRETE).defaultBlockState() : null;
            }
            if (f < -8) { return null; }
            int roof = f > 6 ? 9 - (f - 6) : 9;
            if (k < 1 || k > roof) { return k == 0 && (Math.abs(f) == 6 && a == 4) ? pillarBlock().defaultBlockState() : null; }
            boolean skin = k == 1 || k == roof || a == 5 || f == 10 || f == 6;
            if (!skin) { return f > 6 ? joint().defaultBlockState() : AIR; }
            if (f == -8 && k > 1 && k < roof && a < 5) { return AIR; }
            if (f == 10 || f > 6 && k == roof) { return a <= 3 && k > 2 ? Blocks.TINTED_GLASS.defaultBlockState() : Blocks.GRAY_CONCRETE.defaultBlockState(); }
            if (a == 5 && k == 7) { return Blocks.RED_CONCRETE.defaultBlockState(); }
            if (a == 5 && k == 5) { return pipe().defaultBlockState(); }
            if (k == roof && a == 0 && Math.floorMod(f, 4) == 0) { return glow().defaultBlockState(); }
            return (a == 5 && (k == 1 || k == roof) || k == 1 ? Blocks.GRAY_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
        });
        // Its ramp, and the cargo in the hold.
        p.box(cx - 9, cx - 9, UP + 1, UP + 1, cw - 4, cw + 3, stairs(Direction.EAST)); p.box(cx - 10, cx - 10, UP, UP, cw - 4, cw + 3, stairs(Direction.EAST));
        p.box(cx - 9, cx - 9, UP, UP, cw - 4, cw + 3, polished());
        for (int w : new int[]{cw - 4, cw + 3}) { for (int f = -5; f <= 3; f += 2) { p.set(cx + f, UP + 2, w, barrel(w < cw ? p.out : p.in)); p.set(cx + f, UP + 3, w, metal()); } }
        p.set(cx + 5, UP + 2, cw, chest(Direction.WEST));
    }

    /** A siege walker: four jointed legs, an armoured body, a turret with a long cannon and a burning resonator underneath. */
    private static void walker(Side p, int cx, int cw) {
        p.paint(cx - 11, cx + 11, UP, UP + 14, cw - 9, cw + 8, (x, y, w) -> walkerAt(x - cx, y - UP, fromLine(w, cw)));
    }
    /** One of its blocks: f forwards from its middle, k up from the floor, a to either side. */
    static BlockState walkerAt(int f, int k, int a) {
            int af = Math.abs(f);
            BlockState hull = Blocks.GRAY_CONCRETE.defaultBlockState(), trim = Blocks.RED_CONCRETE.defaultBlockState();
            if (k <= 8 && af >= 5 && af <= 9 && a >= 4) {
                int foot = k <= 1 ? 8 : k <= 4 ? 8 : 7;   // legs lean in as they rise
                if (Math.abs(af - (k <= 4 ? 7 : 6)) <= (k <= 1 ? 2 : 1) && a <= foot && a >= foot - (k <= 1 ? 3 : 1)) { return k == 4 || k <= 1 ? trim : hull; }
            }
            if (k == 5 && af <= 1 && a <= 1) { return glow().defaultBlockState(); }
            if (k >= 6 && k <= 9 && af <= 7 && a <= 5) { return (af == 7 && a == 5) ? null : k == 6 ? joint().defaultBlockState() : k == 8 && (af == 7 || a == 5) ? pipe().defaultBlockState() : k == 9 ? trim : hull; }
            if (k >= 10 && k <= 13 && af <= 3 && a <= 2) { return k == 13 && (af == 3 || a == 2) ? null : f == 3 && k == 12 ? glow().defaultBlockState() : k == 10 ? trim : hull; }
            return k == 11 && a == 0 && f > 3 ? (f == 11 ? glow().defaultBlockState() : f % 3 == 0 ? trim : pillarBlock().defaultBlockState()) : null;
    }

    /**
     * The way in from the arena. A first flight comes down from the deck, where the bridge ends, to a landing with a
     * balcony over the hall; from there two flights go down along the inner wall, one to each side, past the catwalk. A
     * colossal guardian with its sword stands beneath, looking at the launch gate.
     */
    private static void grandStair(SmartMonumentCanvas c) {
        c.paint(676, 687, 97, 120, -6, 5, (x, y, z) -> {
            int w = z < 0 ? -z - 1 : z, step = 108 - (x - 676), base = (int) Math.floor(x * 0.16);
            boolean open = x <= 684;   // open to the sky; further in, under the roof
            if (w == 5 && y == step + 1 && x % 3 == 0) { return glow().defaultBlockState(); }   // lamps along both balustrades
            if (w == 5) { return y <= step + 1 && y >= step - 1 || open && y == base + 1 ? polished().defaultBlockState() : open && y > base + 1 || y > step + 1 && y <= step + 6 ? AIR : null; }
            if (y == step) { return stairs(Direction.WEST); }
            if (y < step) { return y >= step - 2 ? polished().defaultBlockState() : null; }
            return open || y <= step + 6 ? AIR : null;
        });
        c.box(685, 685, 110, 110, -6, 5, polished());
        for (int side = -1; side <= 1; side += 2) {   // two beacons on the deck mark the way down
            Side p = new Side(c, side);
            for (int x : new int[]{678, 687}) {
                p.box(x, x + 1, 108, 111, 8, 9, polished()); p.box(x, x + 1, 112, 117, 8, 9, pillarBlock());
                p.box(x, x + 1, 113, 115, 8, 8, pipe()); p.box(x, x + 1, 118, 118, 8, 9, glow()); p.box(x, x + 1, 119, 119, 8, 9, slab());
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            Side p = new Side(c, s);
            p.paint(688, 700, 93, 97, 0, 7, (x, y, w) -> {
                boolean balcony = x > 695;
                if (balcony && w > 4) { return null; }
                boolean rim = balcony ? x == 700 || w == 4 : x == 695 && w > 4;
                if (y == 97) { return rim ? (x + w) % 4 == 0 ? pillarBlock().defaultBlockState() : slab() : null; }
                if (y == 96) { return (rim ? pipe() : w == 0 || x == 692 ? ModBlocks.SMART_RUNE_BRICKS.get() : polished()).defaultBlockState(); }
                return balcony && y == 93 && (x > 698 || w > 2) ? null : y == 93 && w % 4 == 2 && x % 4 == 0 ? glow().defaultBlockState() : bricks().defaultBlockState();
            });
            // 34 steps from the hall's floor (w 41) up to the landing (w 8), on arches, with a stepped balustrade.
            p.paint(688, 695, UP, 97, 8, 41, (x, y, w) -> {
                int step = 95 - (w - 8);
                boolean rail = x == 695 || x == 688 && (w < 23 || w > 27);
                if (y == step) { return rail ? polished().defaultBlockState() : stairs(p.in); }
                if (y == step + 1) { return rail ? (w % 6 == 2 ? glow() : polished()).defaultBlockState() : null; }
                if (y > step) { return null; }
                int bay = Math.floorMod(w - 8, 11), arch = bay >= 8 ? 99 : 3 + (Math.abs(bay * 2 - 7) >= 6 ? 3 : Math.abs(bay * 2 - 7) >= 4 ? 1 : 0);
                return step - y <= arch ? (step - y == 2 && (x == 688 || x == 695) ? pipe() : bay >= 8 && (x == 688 || x == 695) ? pillarBlock() : bricks()).defaultBlockState() : null;
            });
            p.box(687, 687, CATWALK, CATWALK, 23, 27, polished());
            p.set(694, UP, 6, glow()); c.bust(700, UP, p.z(8), Direction.EAST, s < 0 ? 0 : 1);
        }
        c.box(686, 698, UP - 1, UP - 1, -8, 7, ModBlocks.SMART_RUNE_BRICKS.get());
        c.guardian(690, UP, 0, Direction.EAST, true);
        c.sword(698, UP, 0, true, 17);
    }

    // ---------------------------------------------------------------- side rooms of the upper hall

    /** Nave between two rooms of two storeys: walls with doors on both storeys and the bridge that joins the upper ones. */
    private static void sideRooms(Side p, boolean innerFloor) {
        p.box(711, 728, CATWALK - 1, CATWALK - 1, 98, 117, bricks());
        p.paint(710, 729, CATWALK, CATWALK, 98, 117, (x, y, w) -> floor(x, w, UP));
        p.paint(712, 727, CATWALK - 2, CATWALK - 2, 98, 117, (x, y, w) -> w % 6 == 3 ? (x % 5 == 0 ? glow() : polished()).defaultBlockState() : null);
        for (int x : new int[]{708, 730}) {
            p.wall(x, x + 1, UP, 92, 98, 117, true);
            for (int y : new int[]{UP, CATWALK + 1}) {
                p.paint(x, x + 1, y, y + 7, 103, 112, (px, py, w) -> w >= 105 && w <= 110 && py < y + 6 ? AIR : (py == y + 6 && w >= 104 && w <= 111 ? pipe() : polished()).defaultBlockState());
            }
            Direction face = x == 708 ? Direction.EAST : Direction.WEST;
            int bx = x == 708 ? 710 : 729;
            for (int w : new int[]{100, 115}) { p.set(bx, UP + 9, w, banner(w == 100, face)); p.box(bx, bx, UP, UP + 2, w, w, polished()); p.set(bx, UP + 3, w, head(hero(x + w), face)); }
        }
        // Upper storeys, reached inside each room by a stair along its far wall.
        for (boolean inner : new boolean[]{true, false}) {
            if (inner && !innerFloor) { continue; }
            int x0 = inner ? 676 : 732, x1 = inner ? 707 : 763;
            p.paint(x0, x1, CATWALK, CATWALK, 98, 117, (x, y, w) -> floor(x, w, UP));
            p.paint(x0, x1, CATWALK - 1, CATWALK - 1, 98, 117, (x, y, w) -> Math.floorMod(x, 8) == 4 && w % 6 == 3 ? glow().defaultBlockState() : null);
            Direction up = inner ? Direction.WEST : Direction.EAST;
            int foot = inner ? 705 : 734, topX = foot + 16 * up.getStepX();
            p.air(foot, topX, CATWALK - 1, CATWALK, 114, 116);
            p.flight(foot, UP, 114, up, 3, 17, 1);
            p.paint(Math.min(foot, topX), Math.max(foot, topX), CATWALK + 1, CATWALK + 1, 113, 113, (x, y, w) -> x % 4 == 0 ? pillarBlock().defaultBlockState() : slab());
            p.paint(foot, foot, CATWALK + 1, CATWALK + 1, 113, 116, (x, y, w) -> slab());
            for (int x = x0 + 5; x < x1; x += 21) { for (int w : new int[]{103, 111}) { p.c.lamp(x, 93, p.z(w), 3); } }
            for (int x = x0 + 3; x < x1; x += 8) { p.set(x, UP + 7, 97, glow()); p.set(x, UP + 7, 118, glow()); p.set(x, CATWALK + 7, 118, glow()); }
        }
    }

    /** 02 flight control: desks at a wide window over the hangar, a hologram and a wall map; a briefing room below. */
    private static void control(Side p) {
        SmartMonumentCanvas c = p.c;
        sideRooms(p, true);
        p.paint(679, 705, CATWALK + 2, CATWALK + 12, 96, 97, (x, y, w) -> x == 679 || x == 705 || y == CATWALK + 2 || y == CATWALK + 12 ? polished().defaultBlockState() : x % 9 == 8 ? pillarBlock().defaultBlockState() : glass());
        c.console(681, CATWALK + 1, p.z(99), p.out, 23);
        p.box(689, 693, CATWALK + 1, CATWALK + 1, 105, 109, polished()); p.box(690, 692, CATWALK + 2, CATWALK + 2, 106, 108, joint());
        ringModel(c, 691, CATWALK + 6, p.z(107), 4);
        // The map of the monument on the far wall.
        p.paint(678, 706, CATWALK + 3, CATWALK + 13, 117, 117, (x, y, w) -> {
            double r = Math.hypot(x - 692, (y - CATWALK - 8) * 1.0);
            if (x == 678 || x == 706 || y == CATWALK + 3 || y == CATWALK + 13) { return polished().defaultBlockState(); }
            return (r > 3.4 && r < 4.6 || r < 0.8 || (x == 692 || y == CATWALK + 8) && r < 4 && r > 1.5 ? glow() : (x + y) % 6 == 0 ? ModBlocks.SMART_RUNE_BRICKS.get() : joint()).defaultBlockState();
        });
        // Briefing room: benches before a board, shelves of records.
        for (int w : new int[]{101, 104, 107, 110}) { for (int x = 686; x <= 704; x++) { if (x != 695) { p.set(x, UP, w, seat(w == 0 ? p.in : Direction.EAST)); } } }
        p.paint(676, 676, UP + 1, UP + 8, 101, 111, (x, y, w) -> (w == 101 || w == 111 || y == UP + 1 || y == UP + 8 ? polished() : hash(w, y, 5) % 4 == 0 ? glow() : joint()).defaultBlockState());
        p.box(679, 681, UP, UP, 104, 108, polished()); p.set(680, UP + 1, 106, horizontal(Blocks.LECTERN, Direction.EAST));
        for (int x = 678; x <= 706; x++) { if (x % 7 != 0) { p.box(x, x, UP, UP + 3, 98, 98, Blocks.BOOKSHELF); } else { p.box(x, x, UP, UP + 4, 98, 98, pillarBlock()); } }
        p.set(677, UP, 113, chest(Direction.EAST)); c.crates(678, 684, UP, p.z(114), p.z(116), 2, 421); p.set(686, UP, 116, barrel(Direction.UP)); p.set(687, UP, 116, barrel(Direction.UP));
        p.set(678, CATWALK + 1, 103, barrel(Direction.EAST)); p.set(678, CATWALK + 1, 104, barrel(Direction.EAST));
    }

    /** A model of the monument floating over a table: the ring with its towers, and the cube in the middle. */
    private static void ringModel(SmartMonumentCanvas c, int cx, int y, int cz, int radius) {
        c.paint(cx - radius - 1, cx + radius + 1, y - 1, y + 2, cz - radius - 1, cz + radius + 1, (x, py, z) -> {
            double r = Math.hypot(x - cx, z - cz);
            if (r < 1.2 && py >= y && py <= y + 2 && (Math.abs(x - cx) + Math.abs(z - cz) == 0 || py == y + 1)) { return glow().defaultBlockState(); }
            if (Math.abs(r - radius) > 0.55) { return null; }
            boolean tower = (Math.abs(x - cx) == Math.abs(z - cz) || x == cx || z == cz);
            return py == y ? pipe().defaultBlockState() : tower && py == y + 1 ? pillarBlock().defaultBlockState() : null;
        });
    }

    /** 03 guardian quarters: a mess with its kitchen, and a dormitory above. */
    private static void quarters(Side p) {
        for (int w : new int[]{102, 108}) {
            for (int x = 736; x <= 754; x++) {
                p.set(x, UP, w, x % 6 == 4 ? pillarBlock().defaultBlockState() : table());
                if (x % 6 == 1) { p.set(x, UP + 1, w, slab()); }
                if (x % 2 == 0) { p.set(x, UP, w - 1, seat(p.in)); p.set(x, UP, w + 1, seat(p.out)); }
            }
        }
        Block[] kitchen = {Blocks.SMOKER, Blocks.FURNACE, Blocks.CAULDRON, Blocks.CRAFTING_TABLE, Blocks.SMOKER, Blocks.BARREL, Blocks.BARREL, Blocks.FURNACE, Blocks.CAULDRON, Blocks.BARREL};
        for (int i = 0; i < kitchen.length; i++) {
            Block block = kitchen[i];
            p.set(763, UP, 100 + i, block == Blocks.BARREL ? barrel(Direction.WEST) : block == Blocks.SMOKER || block == Blocks.FURNACE ? horizontal2(block, Direction.WEST) : block.defaultBlockState());
            p.box(763, 763, UP + 3, UP + 4, 100 + i, 100 + i, i % 3 == 1 ? glow() : ModBlocks.SMART_CRIMSON_PLANKS.get());
        }
        for (int x = 733; x <= 761; x += 4) {
            p.c.bed(x, CATWALK + 1, p.z(100), p.in); p.set(x + 1, CATWALK + 1, 99, barrel(Direction.UP));
            p.box(x + 2, x + 2, CATWALK + 1, CATWALK + 4, 98, 100, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.set(x, CATWALK + 4, 98, glow());
            if (x > 750) { p.c.bed(x, CATWALK + 1, p.z(115), p.out); }
        }
        p.box(736, 758, CATWALK + 1, CATWALK + 1, 104, 109, Blocks.RED_CARPET);
        for (int x = 740; x <= 752; x += 6) { p.set(x, CATWALK + 1, 107, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.set(x - 1, CATWALK + 1, 107, seat(Direction.WEST)); p.set(x + 1, CATWALK + 1, 107, seat(Direction.EAST)); }
        p.set(763, CATWALK + 1, 107, chest(Direction.WEST));
        for (int w = 103; w <= 111; w++) { if (w != 107) { p.box(763, 763, CATWALK + 1, CATWALK + 3, w, w, Blocks.BOOKSHELF); } }
    }
    private static BlockState horizontal2(Block block, Direction facing) { return block.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.FACING, facing); }

    /** 05 auxiliary hangar: its floor has fallen in; drones on stands, spare parts, torn pipes and a ladder down. */
    private static void auxiliary(Side p) {
        SmartMonumentCanvas c = p.c;
        sideRooms(p, false);
        p.paint(680, 700, LOW_TOP, UP - 1, 98, 117, (x, y, w) -> hole(x, w) < 1 ? AIR : null);
        p.paint(678, 702, UP, UP, 98, 117, (x, y, w) -> { double r = hole(x, w); return r >= 1 && r < 1.3 && hash(x, w, 64) % 3 == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState() : null; });
        p.paint(680, 700, LOW, LOW + 4, 98, 117, (x, y, w) -> y - LOW <= 4 * (1 - hole(x, w)) + hash(x, w, 62) % 2 - 0.5 && hole(x, w) < 1
                ? (hash(x, w, y) % 3 == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get() : bricks()).defaultBlockState() : null);
        p.box(680, 680, LOW, UP - 1, 107, 107, pillarBlock());
        p.box(681, 681, LOW, UP - 1, 107, 107, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        p.air(682, 682, LOW, UP - 1, 107, 107);
        // A balcony from the upper bridge.
        p.paint(700, 707, CATWALK, CATWALK, 98, 117, (x, y, w) -> x == 700 ? pipe().defaultBlockState() : floor(x, w, UP));
        p.paint(700, 700, CATWALK + 1, CATWALK + 1, 98, 117, (x, y, w) -> w % 5 == 0 ? pillarBlock().defaultBlockState() : slab());
        for (int w : new int[]{99, 116}) { p.box(701, 701, UP, CATWALK - 1, w, w, pillarBlock()); p.set(704, CATWALK - 1, w, glow()); }
        for (int i = 0; i < 9; i++) {
            int x = 679 + hash(i, 3, 90) % 20, w = 98 + hash(i, 5, 91) % 19, long_ = 4 + hash(i, 7, 92) % 9;
            p.box(x, x, 93 - long_, 92, w, w, pipe());
        }
        for (int x : new int[]{679, 704}) { drone(p, x, UP, x == 679 ? 114 : 114); }
        drone(p, 679, UP, 100);
        p.set(706, UP, 99, barrel(Direction.WEST)); p.set(706, UP + 1, 99, barrel(Direction.WEST)); p.set(706, UP, 101, Blocks.ANVIL); p.set(706, UP, 102, Blocks.SMITHING_TABLE);
        p.set(706, CATWALK + 1, 116, chest(Direction.WEST));
        c.lamp(690, 93, p.z(107), 6);
        for (int x = 679; x < 706; x += 8) { for (int y : new int[]{UP + 7, CATWALK + 7}) { p.set(x, y, 97, glow()); p.set(x, y, 118, glow()); } }
    }
    private static double hole(int x, int w) {
        double r = Math.hypot((x - 690.5) / 9.0, (w - 107.5) / 7.5);
        return r / (1 - (hash(x >> 1, w >> 1, 61) % 100) / 500.0);
    }
    /** A scout drone, 5x5, resting on a stand. */
    private static void drone(Side p, int cx, int y, int cw) {
        p.paint(cx - 2, cx + 2, y, y + 4, cw - 2, cw + 2, (x, py, w) -> {
            int a = Math.abs(x - cx), b = Math.abs(w - cw), k = py - y;
            if (k == 0) { return a + b == 0 ? pillarBlock().defaultBlockState() : null; }
            if (k == 1) { return a + b == 0 ? pillarBlock().defaultBlockState() : null; }
            if (k == 2) { return a <= 1 && b <= 1 ? a + b == 0 ? glow().defaultBlockState() : metal() : a == 2 && b == 2 ? polished().defaultBlockState() : a == b || a + b == 3 ? slab() : null; }
            return k == 3 ? a + b == 0 ? polished().defaultBlockState() : a == 2 && b == 2 ? slab() : null : null;
        });
    }

    /** 06 armoury: giant blades on a dais, racks and vaults below; a firing range and the trophies above. */
    private static void armoury(Side p) {
        SmartMonumentCanvas c = p.c;
        p.box(757, 763, UP, UP, 99, 112, polished()); p.box(756, 756, UP, UP, 99, 112, stairs(Direction.EAST));
        for (int w = 101; w <= 111; w += 5) { c.sword(760, UP + 1, p.z(w), true, 13); }
        for (int x = 734; x <= 752; x += 6) {
            p.box(x, x + 3, UP, UP + 4, 98, 98, metal()); p.box(x - 1, x - 1, UP, UP + 5, 98, 98, pillarBlock()); p.box(x + 4, x + 4, UP, UP + 5, 98, 98, pillarBlock());
            p.set(x + 1, UP + 1, 98, barrel(p.out)); p.set(x + 2, UP + 1, 98, barrel(p.out)); p.box(x + 1, x + 2, UP + 3, UP + 3, 98, 98, glow());
        }
        for (int x = 738; x <= 750; x += 6) {
            p.box(x, x + 2, UP, UP, 106, 108, polished()); p.set(x + 1, UP + 1, 107, x == 744 ? chest(p.in) : Blocks.SMITHING_TABLE.defaultBlockState());
            p.set(x, UP + 1, 108, slab()); p.set(x + 2, UP + 1, 106, slab());
        }
        // Above: the range towards the outer wall, trophies by the window side.
        for (int w = 100; w <= 110; w += 5) {
            p.box(763, 763, CATWALK + 1, CATWALK + 4, w - 1, w + 1, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.set(763, CATWALK + 2, w, Blocks.TARGET);
            p.box(742, 742, CATWALK + 1, CATWALK + 1, w - 1, w + 1, polished()); p.set(742, CATWALK + 2, w, slab());
        }
        for (int w : new int[]{98, 103, 108, 112}) { p.box(742, 762, CATWALK + 1, CATWALK + 1, w == 112 ? 112 : w - (w == 98 ? 0 : 1), w == 112 ? 112 : w - (w == 98 ? 0 : 1), slab()); }
        for (int x = 734; x <= 739; x += 5) { c.bust(x, CATWALK + 1, p.z(100), p.out, x); }
        p.set(733, CATWALK + 1, 111, Blocks.ANVIL); p.set(733, CATWALK + 1, 112, Blocks.GRINDSTONE); p.set(735, CATWALK + 1, 112, barrel(Direction.UP));
    }

    // ---------------------------------------------------------------- galleries

    /** Where the middle line shifts from the hangar to the wing: a garden with a healing spring, busts and the stairs between halls. */
    private static void gallery(Side p) {
        SmartMonumentCanvas c = p.c;
        // Stairs to the lower hall: 46 steps, 8 wide, in an open well.
        p.air(712, 757, LOW_TOP, UP - 1, 130, 137);
        p.flight(712, LOW, 130, Direction.EAST, 8, 46, 2);
        for (int x = 720; x <= 750; x += 10) { p.box(x, x + 1, LOW, LOW + (x - 712) - 2, 130, 130, pillarBlock()); p.box(x, x + 1, LOW, LOW + (x - 712) - 2, 137, 137, pillarBlock()); }
        p.paint(711, 757, UP, UP, 129, 138, (x, y, w) -> w == 129 || w == 138 || x == 711 ? (x + w) % 6 == 0 ? pillarBlock().defaultBlockState() : polished().defaultBlockState() : null);
        p.paint(711, 757, UP + 1, UP + 1, 129, 138, (x, y, w) -> (w == 129 || w == 138 || x == 711) && (x + w) % 6 == 0 ? glow().defaultBlockState() : null);
        for (int x = 716; x <= 756; x += 10) { p.paint(x, x, LOW + 2, UP, 130, 137, (px, y, w) -> (w == 130 || w == 137) && y == LOW + (px - 712) + 1 ? glow().defaultBlockState() : null); }
        // The spring: a round basin of Smart water between two trees, with benches around.
        p.paint(664, 681, UP - 2, UP, 125, 142, (x, y, w) -> {
            double r = Math.hypot(x - 672.5, w - 133.5);
            if (r > 7.6) { return null; }
            if (r > 6.4) { return y == UP ? ((x + w) % 5 == 0 ? glow().defaultBlockState() : slab()) : polished().defaultBlockState(); }
            if (r < 1.6) { return (y == UP ? glow() : polished()).defaultBlockState(); }
            return y == UP ? AIR : y == UP - 1 ? water() : (hash(x, w, 8) % 6 == 0 ? glow() : joint()).defaultBlockState();
        });
        p.box(672, 673, UP + 1, UP + 5, 133, 134, pillarBlock()); p.box(672, 673, UP + 6, UP + 6, 133, 134, glow());
        c.tree(657, UP, p.z(130), 11); c.tree(657, UP, p.z(138), 9); c.tree(690, UP, p.z(134), 12);
        for (int w = 129; w <= 138; w += 9) { for (int x = 668; x <= 677; x++) { p.set(x, UP, w == 129 ? 124 : 143, seat(w == 129 ? p.in : p.out)); } }
        // Busts and banners along the walls.
        for (int i = 0; i < 5; i++) {
            int x = 734 + i * 6;
            c.bust(x, UP, p.z(121), p.out, 2 + i + (p.s < 0 ? 0 : 5)); p.set(x, UP + 9, 120, banner(i % 2 == 0, p.out));
        }
        for (int i = 0; i < 3; i++) { p.set(716 + i * 7, UP + 9, 143, banner(i % 2 == 0, p.in)); }
        for (int x : new int[]{684, 708, 746}) { c.lamp(x, 93, p.z(x == 746 ? 134 : 126), 8); }
        c.lamp(672, 93, p.z(134), 12); c.lamp(728, 93, p.z(134), 8);
        p.set(763, UP, 137, chest(Direction.WEST)); p.set(763, UP, 138, barrel(Direction.WEST));
    }

    // ---------------------------------------------------------------- wings and vestibules of the upper hall

    /** Columns, side balconies with their stairs and lamps, shared by both wings (w 146..215). */
    private static void wing(Side p) {
        for (boolean inner : new boolean[]{true, false}) {
            int col = inner ? 657 : 730, x0 = inner ? 652 : 729, x1 = inner ? 662 : 739, rail = inner ? 662 : 729, deep0 = inner ? 652 : 735;
            // The stair runs behind the columns; the balcony covers everything else.
            p.paint(x0, x1, CATWALK, CATWALK, 146, 215, (x, y, w) -> x >= deep0 && x <= deep0 + 4 && w < 164 ? null
                    : (x == rail ? pipe() : w % 12 == 0 && (x - x0) % 5 == 2 ? glow() : polished()).defaultBlockState());
            p.paint(rail, rail, CATWALK + 1, CATWALK + 1, 146, 215, (x, y, w) -> w % 6 == 2 ? pillarBlock().defaultBlockState() : slab());
            p.flight(deep0, UP, 147, p.out, 5, 17, 1);
            int inside = inner ? 656 : 735;
            p.paint(inner ? 657 : 734, inner ? 657 : 734, CATWALK + 1, CATWALK + 1, 146, 162, (x, y, w) -> slab());
            for (int w = 156; w < 216; w += 24) {
                int cw = w;
                p.paint(col, col + 3, UP, 102, w - 2, w + 1, (x, y, pw) -> {
                    if (y >= vault(x, pw)) { return null; }
                    int k = y - UP;
                    if (k <= 1 || k == 15 || k == 17 || k >= 30) { return polished().defaultBlockState(); }
                    boolean corner = (x == col || x == col + 3) && (pw == cw - 2 || pw == cw + 1);
                    return (corner ? pillarBlock() : x == (inner ? col + 3 : col) ? pipe() : bricks()).defaultBlockState();
                });
                Direction face = inner ? Direction.EAST : Direction.WEST;
                p.set(inner ? col + 4 : col - 1, UP + 13, w, banner(true, face)); p.set(inner ? col + 4 : col - 1, UP + 13, w - 1, banner(false, face));
            }
        }
    }

    /** 01 customs: the way in from the north tower. Waiting benches, a barrier with three scanner arches and four still guardians. */
    private static void customs(Side p) {
        SmartMonumentCanvas c = p.c;
        wing(p);
        p.paint(663, 728, UP, UP + 13, 180, 181, (x, y, w) -> {
            int d = fromLine(x, WING), k = y - UP, side = Math.abs(d - 20);
            boolean middle = d < 5 && k < 10, flank = side <= 2 && k < 8;
            if (middle || flank) { return AIR; }
            if (d <= 5 && k <= 10 || side <= 3 && k <= 8) { return pipe().defaultBlockState(); }
            if (k == 12) { return d % 4 < 2 ? glow().defaultBlockState() : polished().defaultBlockState(); }
            return k == 13 ? slab() : SmartMonumentCanvas.wall(x, y, p.z(w), false);
        });
        for (int x : new int[]{687, 704}) { for (int w : new int[]{179, 182}) { p.set(x, UP + 9, w, head(hero(w), w == 179 ? p.in : p.out)); } }
        // Beyond the barrier: queue rails, benches and check-in desks. Before it: the model of the monument.
        for (int x : new int[]{690, 701}) { p.paint(x, x, UP, UP, 184, 205, (px, y, w) -> w % 5 == 4 ? pillarBlock().defaultBlockState() : slab()); }
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 666 : 713;
            for (int w : new int[]{200, 204, 208}) { for (int x = x0; x < x0 + 12; x++) { if (x % 6 != 0) { p.set(x, UP, w, seat(p.out)); } else { p.set(x, UP, w, polished()); p.set(x, UP + 1, w, slab()); } } }
            p.box(x0 + 2, x0 + 9, UP, UP, 184, 184, polished()); p.set(x0 + 4, UP + 1, 184, horizontal(Blocks.LECTERN, p.out)); p.set(x0 + 7, UP + 1, 184, glow());
            p.box(x0 + 2, x0 + 2, UP, UP, 182, 183, polished()); p.box(x0 + 9, x0 + 9, UP, UP, 182, 183, polished());
            int gx = side == 0 ? 668 : 723;
            Direction look = side == 0 ? Direction.EAST : Direction.WEST;
            c.guardian(gx, UP, p.z(168), look, true); c.guardian(gx, UP, p.z(192), look, true);
            // Lockers behind the columns.
            int wall = side == 0 ? 652 : 739;
            p.paint(wall, wall, UP, UP + 5, 168, 213, (x, y, w) -> w % 5 == 0 || y == UP + 5 ? polished().defaultBlockState() : y == UP + 2 && w % 5 == 2 ? barrel(look) : y == UP + 4 && w % 5 == 3 ? glow().defaultBlockState() : metal());
        }
        p.paint(686, 705, UP - 1, UP - 1, 152, 171, (x, y, w) -> { double r = Math.hypot(x - 695.5, w - 161.5); return r > 9.7 ? null : r > 8.5 ? pipe().defaultBlockState() : r > 7.4 ? polished().defaultBlockState() : null; });
        p.box(693, 698, UP, UP, 159, 164, polished()); p.box(694, 697, UP + 1, UP + 1, 160, 163, joint());
        ringModel(c, 696, UP + 6, p.z(162), 7);
        for (int x : new int[]{684, 707}) { for (int w : new int[]{156, 204}) { c.lamp(x, vault(x, w) - 1, p.z(w), 6); } }
        p.set(652, CATWALK + 1, 212, chest(Direction.EAST)); c.crates(653, 656, CATWALK + 1, p.z(205), p.z(210), 2, 431);
        for (int w = 168; w <= 206; w += 6) { p.set(739, CATWALK + 1, w, seat(Direction.EAST)); p.set(739, CATWALK + 1, w + 1, seat(Direction.EAST)); p.set(739, CATWALK + 1, w + 3, barrel(Direction.UP)); }
    }

    /** 07 the commander's chamber: a clear floor with four energy stations, and the command dais with its throne. */
    private static void commander(Side p) {
        SmartMonumentCanvas c = p.c;
        wing(p);
        for (int x : new int[]{671, 720}) {
            for (int w : new int[]{162, 192}) {
                p.paint(x - 3, x + 3, UP - 1, UP + 19, w - 3, w + 3, (px, y, pw) -> {
                    int a = Math.max(Math.abs(px - x), Math.abs(pw - w)), b = Math.min(Math.abs(px - x), Math.abs(pw - w)), k = y - UP;
                    if (k < 0) { return (a == 3 ? glow() : polished()).defaultBlockState(); }
                    if (a > 2) { return null; }
                    if (k <= 14) { return a == 2 && b == 2 ? pillarBlock().defaultBlockState() : a == 2 && b == 0 ? pipe().defaultBlockState() : a == 2 && k % 5 == 4 ? polished().defaultBlockState() : a == 2 ? bricks().defaultBlockState() : joint().defaultBlockState(); }
                    return k == 15 ? (a <= 1 ? glow() : polished()).defaultBlockState() : k <= 18 && a == 0 ? glow().defaultBlockState() : null;
                });
                Direction to = x < WING ? Direction.EAST : Direction.WEST;   // a conduit in the floor, to the platform in the middle
                p.box(x + 4 * to.getStepX(), x < WING ? 684 : 707, UP - 1, UP - 1, w, w, pipe());
            }
        }
        p.paint(684, 707, UP - 1, UP - 1, 165, 188, (x, y, w) -> {
            double r = Math.hypot(x - 695.5, w - 176.5);
            return r > 11.7 ? null : r > 10.5 ? pipe().defaultBlockState() : r > 7.5 && r < 8.6 ? glow().defaultBlockState() : r < 2.2 ? glow().defaultBlockState()
                    : (Math.abs(Math.abs(x - 695.5) - Math.abs(w - 176.5)) < 0.8 ? ModBlocks.SMART_RUNE_BRICKS.get() : joint()).defaultBlockState();
        });
        // The dais: three steps, a throne of dark stone and light, desks and the standards. The gate behind stays clear on both sides.
        for (int k = 0; k < 3; k++) {
            int half = 11 - k, w0 = 199 + k, w1 = 209 - k, y = UP + k;
            p.paint(WING - half, WING + half - 1, y, y, w0, w1, (x, py, w) -> w == w0 ? stairs(p.out) : fromLine(x, WING) == half - 1 ? stairs(x < WING ? Direction.EAST : Direction.WEST) : w == w1 ? stairs(p.in) : polished().defaultBlockState());
        }
        int seat = UP + 3;
        p.paint(692, 699, seat, seat + 11, 205, 206, (x, y, w) -> {
            int d = fromLine(x, WING), k = y - seat;
            if (w == 206) { return d <= 3 && k <= 11 - d * 2 ? (d <= 1 && k >= 3 && k <= 8 ? pipe() : d == 0 && k == 10 ? glow() : joint()).defaultBlockState() : null; }
            return d == 3 && k <= 2 ? pillarBlock().defaultBlockState() : d <= 1 && k == 0 ? stairs(p.out) : d == 2 && k <= 1 ? polished().defaultBlockState() : null;
        });
        p.box(695, 696, seat, seat, 202, 204, Blocks.RED_CARPET);
        c.sword(689, seat, p.z(204), false, 11); c.sword(702, seat, p.z(204), false, 11);
        p.set(694, seat, 207, chest(p.out)); p.set(697, seat, 207, chest(p.out));
        for (int x : new int[]{666, 725}) { c.guardian(x, UP, p.z(207), x < WING ? Direction.EAST : Direction.WEST, true); }
        for (int x : new int[]{684, 707}) { for (int w : new int[]{156, 180, 204}) { c.lamp(x, vault(x, w) - 1, p.z(w), 5); } }
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 652 : 739;
            for (int w = 168; w <= 208; w += 8) { p.set(x, CATWALK + 1, w, w % 16 == 8 ? barrel(Direction.UP) : polished().defaultBlockState()); if (w % 16 != 8) { p.set(x, CATWALK + 2, w, head(hero(w / 8 + side * 7), side == 0 ? Direction.EAST : Direction.WEST)); } }
        }
    }

    /** The rooms level with the towers' upper halls: a compass on the floor, and the tower's gate at x 660. */
    private static void vestibule(Side p) {
        SmartMonumentCanvas c = p.c;
        // A lit way from the tower's gate, round to the sector's.
        p.paint(652, 700, UP - 1, UP - 1, 218, 239, (x, y, w) -> {
            double r = Math.hypot(x - 677.5, w - 228.5);
            if (r < 8.7) { return (r > 7.5 ? pipe() : r < 1.6 ? glow() : Math.abs(x - 677.5) < 0.8 || Math.abs(w - 228.5) < 0.8 ? glow() : Math.abs(Math.abs(x - 677.5) - Math.abs(w - 228.5)) < 0.8 ? ModBlocks.SMART_RUNE_BRICKS.get() : joint()).defaultBlockState(); }
            return (x == 654 || x == 665) && w >= 229 || (x == 690 || x == 701) && w <= 228 ? pipe().defaultBlockState() : null;
        });
        for (int x : new int[]{648, 671, 684, 708}) { p.box(x, x + 1, UP, 89, 236, 237, pillarBlock()); p.box(x, x + 1, UP + 8, UP + 9, 236, 237, pipe()); p.box(x, x + 1, UP, UP, 236, 237, polished()); }
        for (int x : new int[]{655, 677, 690}) { c.lamp(x, 90, p.z(228), 5); }
        for (int x : new int[]{668, 675, 681}) { p.set(x, UP + 9, 239, banner(x == 675, p.in)); }
        for (int x = 666; x <= 682; x++) { if (x < 672 || x > 676) { p.set(x, UP, 218, seat(p.in)); } }
        c.planter(630, 637, UP, p.z(222), p.z(226)); c.planter(630, 637, UP, p.z(232), p.z(236));
        c.bust(642, UP, p.z(229), Direction.EAST, p.s < 0 ? 3 : 9);
        if (p.s < 0) {
            // Luggage and a guard's desk.
            c.crates(720, 731, UP, p.z(220), p.z(226), 4, 441); c.crates(716, 723, UP, p.z(230), p.z(234), 3, 444);
            p.set(733, UP, 224, barrel(Direction.UP)); p.set(734, UP, 224, barrel(Direction.UP)); p.set(734, UP, 226, chest(Direction.WEST));
            c.console(706, UP, p.z(222), p.out, 6);
        } else {
            // 07b the core's shrine: where the sector's authorization core will rest, behind the commander.
            p.paint(717, 735, UP, UP + 1, 219, 235, (x, y, w) -> { double r = Math.hypot(x - 726, w - 227); return y == UP ? r < 7.5 ? r > 6.4 ? slab() : polished().defaultBlockState() : null : r < 4.5 ? r > 3.4 ? slab() : ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState() : null; });
            p.box(726, 726, UP + 2, UP + 3, 227, 227, pillarBlock()); p.set(726, UP + 4, 227, glow()); p.box(726, 726, UP + 12, 89, 227, 227, Blocks.CHAIN);
            p.paint(724, 728, UP + 6, UP + 12, 225, 229, (x, y, w) -> { int a = Math.abs(x - 726) + Math.abs(w - 227) + Math.abs(y - UP - 9); return a <= 1 ? glow().defaultBlockState() : a == 3 ? glass() : null; });
            for (int[] at : new int[][]{{721, 222}, {731, 222}, {721, 232}, {731, 232}}) { p.box(at[0], at[0], UP, UP + 6, at[1], at[1], pillarBlock()); p.set(at[0], UP + 7, at[1], glow()); }
            p.set(738, UP, 226, chest(Direction.WEST)); p.set(738, UP, 228, chest(Direction.WEST));
        }
    }

    // ---------------------------------------------------------------- the lower hall: maintenance

    /** A raised walkway along both walls, with a stair at its near end: w0..w1, 18 blocks up. */
    private static void sideWalks(Side p, int w0, int w1, int left, int right) {
        int y = LOW + 17;
        for (boolean inner : new boolean[]{true, false}) {
            int x0 = inner ? left : right - 6, x1 = inner ? left + 6 : right, rail = inner ? x1 : x0;
            p.paint(x0, x1, y, y, w0 + 17, w1, (x, py, w) -> (x == rail ? pipe() : w % 10 == 5 && x == (x0 + x1) / 2 ? glow() : polished()).defaultBlockState());
            p.paint(rail, rail, y + 1, y + 1, w0 + 18, w1, (x, py, w) -> w % 6 == 0 ? pillarBlock().defaultBlockState() : slab());
            p.flight(x0 + 1, LOW, w0, p.out, 5, 18, 2);
            for (int w = w0 + 24; w <= w1; w += 12) { p.box(rail, rail, LOW, y - 1, w, w, pillarBlock()); }
        }
    }
    private static void hangingLights(Side p, int x0, int x1, int w0, int w1) {
        for (int w = w0; w <= w1; w += 12) { for (int x = x0; x <= x1; x += 22) { p.c.lamp(x, LOW_TOP + 1, p.z(w), 6); } }
    }

    /** 10 the Smart water tanks (north) and 11/12 the workshops with the guardians' assembly line (south): w 34..95. */
    private static void lowerCentre(Side p) {
        SmartMonumentCanvas c = p.c;
        sideWalks(p, 36, 95, 676, 763);
        p.paint(714, 725, LOW - 1, LOW - 1, 34, 95, (x, y, w) -> x == 714 || x == 725 ? pipe().defaultBlockState() : null);
        hangingLights(p, 709, 731, 42, 90);
        if (p.s < 0) {
            int i = 0;
            for (int w : new int[]{46, 65, 84}) {
                for (int x : new int[]{696, 743}) {
                    c.tank(x, LOW, p.z(w), 6, 27, i == 3 ? 12 : i == 4 ? 3 : 25);
                    p.box(x, x, LOW + 28, LOW_TOP, w, w, pipe());
                    int side = x < CENTRE ? 1 : -1;   // the tap, its gauge and the pipe under the nave's edge
                    p.box(x + 7 * side, x + 9 * side, LOW + 2, LOW + 2, w, w, pipe()); p.box(x + 9 * side, x + 9 * side, LOW, LOW + 1, w, w, pipe());
                    p.set(x + 7 * side, LOW + 4, w, glow()); p.set(x + 7 * side, LOW + 5, w, polished());
                    i++;
                }
                p.box(702, 737, LOW + 22, LOW + 22, w, w, pipe());
            }
            for (int w : new int[]{55, 74}) {
                c.crates(690, 696, LOW, p.z(w), p.z(w + 1), 2, 451); c.crates(742, 748, LOW, p.z(w), p.z(w + 1), 3, 454);
                p.set(698, LOW, w, barrel(Direction.UP)); p.set(740, LOW, w, barrel(Direction.UP));
            }
            c.console(705, LOW, p.z(37), p.out, 6); c.console(729, LOW, p.z(37), p.out, 6);
            return;
        }
        // The assembly line: guardians at three stages on a belt, under arms; benches and tools beside the inner walkway.
        p.box(736, 749, LOW - 1, LOW - 1, 38, 94, joint());
        p.paint(736, 749, LOW, LOW, 38, 94, (x, y, w) -> x == 736 || x == 749 ? (w % 6 == 0 ? glow() : polished()).defaultBlockState() : w % 3 == 0 ? slab() : null);
        for (int i = 0; i < 3; i++) {
            int w = 48 + i * 19;
            int stage = i;
            if (i == 2) { c.guardian(743, LOW + 1, p.z(w), Direction.WEST, true); }
            else if (i == 1) { c.guardian(743, LOW + 1, p.z(w), Direction.WEST, false); }
            else { p.paint(740, 746, LOW + 1, LOW + 13, w - 3, w + 3, (x, y, pw) -> { int a = Math.abs(pw - w), f = Math.abs(x - 743); return a >= 1 && f <= 1 && y <= LOW + 11 ? metal() : y > LOW + 11 && f <= 1 ? joint().defaultBlockState() : null; }); }
            // An arm from the ceiling over each station.
            p.box(742, 743, LOW_TOP - 1, LOW_TOP, w - 4, w + 4, polished());
            for (int side : new int[]{-4, 4}) { p.box(743, 743, LOW + (stage == 0 ? 17 : 33), LOW_TOP - 2, w + side, w + side, side < 0 ? Blocks.CHAIN : pillarBlock()); p.set(743, LOW + (stage == 0 ? 16 : 32), w + side, glow()); }
        }
        for (int row = 0; row < 4; row++) {
            int w = 46 + row * 13;
            p.box(686, 706, LOW, LOW + 4, w + 6, w + 6, bricks()); p.box(686, 706, LOW + 5, LOW + 5, w + 6, w + 6, slab()); p.box(695, 698, LOW, LOW + 4, w + 6, w + 6, AIR);
            Block[] tools = {Blocks.CRAFTING_TABLE, Blocks.SMITHING_TABLE, Blocks.ANVIL, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.GRINDSTONE, Blocks.CARTOGRAPHY_TABLE, Blocks.STONECUTTER};
            for (int i = 0; i < 3; i++) { p.set(700 + i * 2, LOW, w + 5, tools[(row * 3 + i) % tools.length]); }
            p.box(688, 692, LOW, LOW, w, w + 1, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.set(689, LOW + 1, w, metal()); p.set(691, LOW + 1, w + 1, glow());
            p.set(687, LOW, w + 5, barrel(Direction.UP)); if (row == 2) { p.set(689, LOW, w + 5, chest(p.in)); }
            drone(p, 703, LOW, w + 1);
        }
    }

    /**
     * 13 the distribution core, under the middle of the hangar: a column of Smart water from floor to ceiling, two ring
     * walkways reached by stairs, and four condensers.
     */
    private static void core(SmartMonumentCanvas c) {
        c.paint(700, 739, LOW - 1, LOW_TOP, -20, 19, (x, y, z) -> {
            double r = Math.hypot(x - 719.5, z + 0.5);
            int k = y - LOW;
            if (k < 0) { return r > 19 ? null : r > 17.8 ? pipe().defaultBlockState() : r > 10 && r < 11.2 ? glow().defaultBlockState() : r < 17.8 && (int) (Math.toDegrees(Math.atan2(z + 0.5, x - 719.5)) + 360) % 45 < 4 ? ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState() : null; }
            if (r < 9 && (k <= 1 || k >= 37)) { return (r > 7.8 && k == 1 ? glow() : polished()).defaultBlockState(); }
            if (r < 6.6) { return water(); }
            if (r < 7.8) { return (k % 12 == 6 ? pipe() : Blocks.TINTED_GLASS).defaultBlockState(); }
            if ((k == 11 || k == 23) && r < 14.5) { return (r > 13.4 ? pipe() : (x + z) % 7 == 0 ? glow() : polished()).defaultBlockState(); }
            if ((k == 12 || k == 24) && r > 13.4 && r < 14.5) {
                boolean way = z >= -3 && z <= 2 && (k == 12 || x > 719) || k == 24 && x > 719 && z >= 3 && z <= 7;
                return way ? null : slab();
            }
            return null;
        });
        // Up to the first ring from the inner side, and from its far side to the second.
        c.flight(695, LOW, -3, Direction.EAST, Direction.SOUTH, 6, 12, 2);
        c.flight(734, LOW + 12, -3, Direction.EAST, Direction.SOUTH, 6, 12, 2);
        c.box(746, 751, LOW + 23, LOW + 23, -3, 7, polished()); c.box(733, 745, LOW + 23, LOW + 23, 3, 7, polished());
        c.box(752, 752, LOW + 24, LOW + 24, -3, 7, slab()); c.box(733, 751, LOW + 24, LOW + 24, 8, 8, slab()); c.box(733, 752, LOW + 23, LOW + 23, 8, 8, pipe()); c.box(752, 752, LOW + 23, LOW + 23, -3, 8, pipe());
        for (int z : new int[]{-3, 7}) { c.box(750, 751, LOW, LOW + 22, z, z, pillarBlock()); }
        for (int x : new int[]{690, 749}) {
            for (int z : new int[]{-22, 21}) {
                c.paint(x - 3, x + 3, LOW, LOW + 24, z - 3, z + 3, (px, y, pz) -> {
                    int a = Math.max(Math.abs(px - x), Math.abs(pz - z)), b = Math.min(Math.abs(px - x), Math.abs(pz - z)), k = y - LOW;
                    if (k == 0 || k == 20) { return a == 3 ? slab() : polished().defaultBlockState(); }
                    if (a > 2 || k > 20) { return a == 0 ? pipe().defaultBlockState() : null; }
                    return (a == 2 && b == 2 ? pillarBlock() : k % 4 == 2 ? glow() : a == 2 ? pipe() : joint()).defaultBlockState();
                });
                c.box(x, x, LOW + 24, LOW_TOP, z, z, pipe());
                int zs = z < 0 ? z + 4 : 12, ze = z < 0 ? -13 : z - 4;   // conduits set in the floor
                c.box(x, x, LOW - 1, LOW - 1, zs, ze, pipe());
            }
            c.crates(x < CENTRE ? 676 : 758, x < CENTRE ? 681 : 763, LOW, -29, -22, 3, 460 + x); c.crates(x < CENTRE ? 676 : 758, x < CENTRE ? 681 : 763, LOW, 22, 29, 3, 470 + x);
            for (int z = -14; z <= 13; z++) { if (Math.floorMod(z, 7) != 0) { c.set(x < CENTRE ? 676 : 763, LOW, z, seat(x < CENTRE ? Direction.WEST : Direction.EAST)); } else { c.set(x < CENTRE ? 676 : 763, LOW, z, barrel(x < CENTRE ? Direction.EAST : Direction.WEST)); } }
        }
        for (int x : new int[]{698, 741}) { for (int z : new int[]{-14, 13}) { c.lamp(x, LOW_TOP + 1, z, 5); } }
        c.set(763, LOW + 0, 16, chest(Direction.WEST));
    }

    /** The rooms under the side rooms, and the gallery where the stairs land. */
    private static void lowerRooms(Side p) {
        SmartMonumentCanvas c = p.c;
        for (int x : new int[]{708, 730}) {
            p.wall(x, x + 1, LOW, LOW_TOP, 98, 117, true);
            p.paint(x, x + 1, LOW, LOW + 9, 103, 112, (px, y, w) -> w >= 105 && w <= 110 && y < LOW + 8 ? AIR : (y == LOW + 8 && w >= 104 && w <= 111 ? pipe() : polished()).defaultBlockState());
        }
        for (int x : new int[]{680, 688, 696, 704, 735, 743, 751, 759}) { for (int k : new int[]{7, 22}) { p.set(x, LOW + k, 97, glow()); p.set(x, LOW + k, 118, glow()); } }
        for (int w : new int[]{102, 113}) { c.lamp(720, LOW_TOP + 1, p.z(w), 12); c.lamp(747, LOW_TOP + 1, p.z(w), 14); if (p.s < 0) { c.lamp(692, LOW_TOP + 1, p.z(w), 14); } }
        if (p.s < 0) {
            // Pumps on the inner side, filters on the outer one.
            for (int x = 680; x <= 700; x += 10) {
                c.tank(x, LOW, p.z(103), 3, 9, 7); p.box(x, x, LOW + 10, LOW + 20, 103, 103, pipe()); p.box(676, x, LOW + 20, LOW + 20, 103, 103, pipe());
                p.box(x - 1, x + 1, LOW, LOW + 3, 114, 116, metal()); p.box(x, x, LOW + 4, LOW + 12, 115, 115, pipe()); p.set(x, LOW + 2, 113, glow());
            }
            p.box(678, 702, LOW + 12, LOW + 12, 115, 115, pipe());
            for (int x = 735; x <= 759; x += 6) { p.box(x, x + 2, LOW, LOW + 14, 98, 100, Blocks.TINTED_GLASS); p.box(x + 1, x + 1, LOW + 1, LOW + 13, 99, 99, glow()); p.box(x, x + 2, LOW, LOW, 98, 100, polished()); p.box(x, x + 2, LOW + 14, LOW + 14, 98, 100, polished()); p.box(x + 1, x + 1, LOW + 15, LOW_TOP, 99, 99, pipe()); }
            c.console(738, LOW, p.z(112), p.in, 11); p.set(763, LOW, 114, chest(Direction.WEST)); p.set(763, LOW, 113, barrel(Direction.WEST)); p.set(763, LOW, 112, barrel(Direction.WEST));
        } else {
            // The foundry: two furnaces with their mouths alight and chimneys, ingots and moulds.
            for (int x : new int[]{741, 755}) {
                p.paint(x - 5, x + 4, LOW, LOW + 15, 98, 103, (px, y, w) -> {
                    int d = fromLine(px, x), k = y - LOW;
                    if (k > 10) { return d <= 2 && w <= 101 ? (k == 15 ? polished() : bricks()).defaultBlockState() : null; }
                    if (w == 103 && d <= 2 && k >= 1 && k <= 4 - d) { return AIR; }
                    if (w == 102 && d <= 2 && k >= 1 && k <= 4) { return glow().defaultBlockState(); }
                    return (d == 4 || k == 0 || k == 10 ? polished() : w == 103 && k == 6 ? pipe() : bricks()).defaultBlockState();
                });
                p.box(x - 1, x, LOW + 16, LOW_TOP, 99, 100, pillarBlock());
            }
            for (int x = 736; x <= 760; x += 4) { p.box(x, x + 1, LOW, LOW, 109, 113, x % 8 == 0 ? metal() : polished().defaultBlockState()); p.set(x, LOW + 1, 111, slab()); }
            p.set(763, LOW, 116, Blocks.BLAST_FURNACE); p.set(763, LOW, 115, Blocks.BLAST_FURNACE); p.set(763, LOW, 113, barrel(Direction.WEST)); p.set(763, LOW, 112, chest(Direction.WEST));
            c.crates(702, 706, LOW, p.z(112), p.z(116), 3, 481); c.crates(677, 680, LOW, p.z(98), p.z(102), 3, 484);
        }
        // The landing: way signs of light in the floor, columns, planters, and stores under the stair.
        p.paint(700, 711, LOW - 1, LOW - 1, 121, 142, (x, y, w) -> w == 129 || w == 138 ? pipe().defaultBlockState() : (x + Math.abs(w * 2 - 267) / 2) % 6 == 0 && w > 129 && w < 138 ? glow().defaultBlockState() : null);
        for (int x : new int[]{664, 684}) { for (int w : new int[]{127, 139}) { p.box(x, x + 2, LOW, LOW_TOP, w, w + 2, pillarBlock()); p.box(x, x + 2, LOW + 12, LOW + 13, w, w + 2, pipe()); p.box(x, x + 2, LOW, LOW + 1, w, w + 2, polished()); } }
        c.planter(653, 661, LOW, p.z(130), p.z(136)); c.tank(675, LOW, p.z(134), 4, 14, 12); p.box(675, 675, LOW + 15, LOW_TOP, 134, 134, pipe());
        c.crates(742, 755, LOW, p.z(132), p.z(135), 4, 491); p.set(757, LOW, 133, barrel(Direction.UP)); p.set(757, LOW, 134, barrel(Direction.UP));
        for (int x : new int[]{740, 750, 760}) { c.bust(x, LOW, p.z(121), p.out, x); }
        for (int x : new int[]{694, 730, 752}) { c.lamp(x, LOW_TOP + 1, p.z(x == 694 ? 134 : 125), 9); }
        for (int x = 716; x <= 760; x += 6) { p.box(x, x + 3, LOW + 7, LOW + 7, 139, 139, x % 12 == 8 ? glow() : polished()); }
    }

    /** 08/09 stores and loading bay (north), 14/15 waste treatment and emergency chamber (south): w 146..215. */
    private static void lowerWing(Side p) {
        SmartMonumentCanvas c = p.c;
        for (int x : new int[]{684, 706}) {
            p.wall(x, x + 1, LOW, LOW_TOP, 146, 215, true);
            for (int w : new int[]{156, 180, 204}) {
                p.paint(x, x + 1, LOW, LOW + 11, w - 6, w + 5, (px, y, pw) -> { int d = fromLine(pw, w), k = y - LOW; return d < 4 && k < 9 - (d == 3 ? 1 : 0) ? AIR : d <= 4 && k <= 9 ? pipe().defaultBlockState() : k <= 10 ? polished().defaultBlockState() : null; });
            }
            for (int w = 168; w <= 192; w += 24) { p.set(x == 684 ? 686 : 705, LOW + 9, w, banner(w == 168, x == 684 ? Direction.EAST : Direction.WEST)); p.box(x == 684 ? 686 : 705, x == 684 ? 686 : 705, LOW, LOW, w - 3, w + 2, seat(x == 684 ? Direction.WEST : Direction.EAST)); }
        }
        for (int w = 150; w <= 212; w += 12) { c.lamp(696, LOW_TOP + 1, p.z(w), 16); }
        if (p.s < 0) { stores(p); loading(p); } else { waste(p); emergency(p); }
    }

    /** 08: racks 20 high in straight rows, full of crates, with a walkway along their tops. */
    private static void stores(Side p) {
        for (int row = 0; row < 3; row++) {
            int x0 = 657 + row * 9;
            p.paint(x0, x0 + 2, LOW, LOW + 20, 149, 212, (x, y, w) -> {
                if (Math.abs(w - 180) <= 3 || Math.abs(w - 156) <= 1 || Math.abs(w - 204) <= 1) { return y >= LOW + 20 ? polished().defaultBlockState() : null; }
                int k = y - LOW, bay = Math.floorMod(w, 6);
                if (bay == 0) { return pillarBlock().defaultBlockState(); }
                if (k % 5 == 0) { return (k == 20 && w % 12 == 3 && x == x0 + 1 ? glow() : k > 0 && bay == 3 && x == x0 + 1 ? glow() : polished()).defaultBlockState(); }
                int h = hash(Math.floorDiv(w, 2), x * 7 + k / 5, 510);
                if (k % 5 > 1 + h % 3) { return null; }
                return h % 23 == 0 && k % 5 == 1 ? barrel(Direction.UP) : h % 5 <= 1 ? metal() : h % 5 == 2 ? bricks().defaultBlockState() : ModBlocks.SMART_CRIMSON_PLANKS.get().defaultBlockState();
            });
        }
        // Up to the tops of the racks, and across them.
        p.flight(652, LOW, 188, p.out, 3, 21, 1);
        p.box(652, 656, LOW + 20, LOW + 20, 209, 211, polished()); p.box(655, 683, LOW + 20, LOW + 20, 209, 211, polished()); p.box(655, 683, LOW + 20, LOW + 20, 150, 152, polished());
        p.set(676, LOW + 21, 151, chest(Direction.WEST)); p.set(683, LOW, 214, chest(Direction.WEST));
        for (int w : new int[]{162, 174, 198}) { for (int x : new int[]{663, 672, 681}) { p.set(x, LOW_TOP, w, glow()); } }
    }

    /** 09: two docks with a freight sled each, a bridge crane and pallets. */
    private static void loading(Side p) {
        SmartMonumentCanvas c = p.c;
        for (int w : new int[]{162, 198}) {
            p.box(724, 739, LOW, LOW, w - 9, w + 8, polished()); p.box(723, 723, LOW, LOW, w - 9, w + 8, stairs(Direction.EAST));
            p.paint(727, 737, LOW + 1, LOW + 4, w - 6, w + 5, (x, y, pw) -> {
                int k = y - LOW - 1, d = fromLine(pw, w); boolean rim = x == 727 || x == 737 || d == 5;
                return k == 0 ? (Math.abs(x - 732) >= 3 && d >= 2 && d <= 4 ? pipe().defaultBlockState() : null) : k == 1 ? (rim ? polished().defaultBlockState() : metal()) : k == 2 && rim && x == 737 ? pipe().defaultBlockState() : null;
            });
            c.crates(729, 735, LOW + 3, p.z(w - 4), p.z(w + 3), 3, 520 + w);
            p.set(725, LOW + 1, w - 8, barrel(Direction.UP)); p.set(725, LOW + 1, w + 7, barrel(Direction.UP));
        }
        for (int w : new int[]{170, 186}) { p.box(708, 739, LOW + 30, LOW + 31, w, w + 1, polished()); }
        p.box(720, 725, LOW + 32, LOW + 33, 168, 189, joint()); p.box(722, 723, LOW + 29, LOW + 31, 178, 179, metal()); p.box(722, 722, LOW + 12, LOW + 28, 178, 178, Blocks.CHAIN);
        p.box(720, 724, LOW + 8, LOW + 11, 176, 180, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.box(720, 724, LOW + 11, LOW + 11, 178, 178, metal());
        for (int w : new int[]{152, 175, 210}) { c.crates(710, 717, LOW, p.z(w), p.z(w + 4), 3, 530 + w); }
        for (int w : new int[]{156, 180, 204}) { c.lamp(714, LOW_TOP + 1, p.z(w), 10); c.lamp(733, LOW_TOP + 1, p.z(w), 10); }
        p.set(738, LOW, 180, chest(Direction.WEST));
    }

    /** 14: four pools of Darkgocum between walkways, fed by pipes; glowing growths on the walls. */
    private static void waste(Side p) {
        SmartMonumentCanvas c = p.c;
        for (int w : new int[]{150, 184}) {
            for (int x0 : new int[]{655, 671}) {
                int x1 = x0 + 10, w0 = w, w1 = w + 26;
                p.paint(x0, x1, LOW - 4, LOW, w0, w1, (x, y, pw) -> {
                    boolean rim = x == x0 || x == x1 || pw == w0 || pw == w1;
                    if (y == LOW) { return rim ? (x + pw) % 7 == 0 ? glow().defaultBlockState() : slab() : AIR; }
                    return rim || y == LOW - 4 ? polished().defaultBlockState() : ModBlocks.DARKGOCUM.get().defaultBlockState();
                });
                int px = x0 + 5;
                p.box(px, px, LOW + 6, LOW_TOP, w + 13, w + 13, pipe()); p.box(px - 1, px + 1, LOW + 4, LOW + 5, w + 12, w + 14, metal());
                for (int i = 0; i < 3; i++) { p.set(x0 + 2 + i * 3, LOW, w0 + 5 + i * 7, ModBlocks.SMART_BROKEN_PAVEMENT.get()); }
            }
        }
        for (int w = 148; w <= 214; w++) { for (int y = LOW + 2; y < LOW + 22; y++) { if (hash(w / 2, y / 2, 540) % 9 == 0) { p.set(652, y, w, hash(w, y, 541) % 3 == 0 ? ModBlocks.SMART_FRACTURED_STONE.get() : ModBlocks.SMART_FRACTURED_SOIL.get()); } } }
        for (int w : new int[]{156, 180, 204}) { c.lamp(668, LOW_TOP + 1, p.z(w), 14); }
        p.set(652, LOW, 214, barrel(Direction.EAST)); p.set(653, LOW, 214, barrel(p.in)); p.set(652, LOW, 147, chest(Direction.EAST));
    }

    /** 15: the emergency chamber: bunks, supplies and records; behind a cracked wall, a secret room. */
    private static void emergency(Side p) {
        SmartMonumentCanvas c = p.c;
        for (int w = 149; w <= 170; w += 4) {
            c.bed(737, LOW, p.z(w), Direction.EAST); c.bed(712, LOW, p.z(w), Direction.WEST);
            p.box(734, 739, LOW, LOW + 3, w + 2, w + 2, ModBlocks.SMART_CRIMSON_PLANKS.get()); p.set(739, LOW, w + 1, barrel(Direction.WEST)); p.set(739, LOW + 3, w, glow());
        }
        p.box(718, 730, LOW, LOW, 148, 170, Blocks.RED_CARPET);
        for (int w = 176; w <= 198; w++) {
            p.set(739, LOW, w, w % 4 == 0 ? barrel(Direction.WEST) : metal()); p.set(739, LOW + 1, w, w % 6 == 1 ? barrel(Direction.WEST) : w % 6 == 4 ? glow().defaultBlockState() : null); p.box(738, 739, LOW + 2, LOW + 2, w, w, topSlab());
            if (w % 3 != 0) { p.box(715, 716, LOW, LOW + 2, w, w, Blocks.BOOKSHELF); }
        }
        for (int w = 178; w <= 196; w += 6) { p.set(724, LOW, w, horizontal(Blocks.LECTERN, Direction.WEST)); p.set(728, LOW, w, table()); p.set(729, LOW, w, seat(Direction.EAST)); }
        // The secret room: enter through the cracked blocks.
        p.wall(728, 739, LOW, LOW + 8, 202, 202, false); p.wall(728, 728, LOW, LOW + 8, 202, 215, true); p.box(728, 739, LOW + 9, LOW + 9, 202, 215, polished());
        p.box(728, 728, LOW, LOW + 1, 208, 209, ModBlocks.SMART_BROKEN_PAVEMENT.get());
        p.paint(729, 739, LOW, LOW, 203, 215, (x, y, w) -> x > 731 && x < 737 && w > 205 && w < 213 ? Blocks.RED_CARPET.defaultBlockState() : null);
        p.set(738, LOW, 209, polished()); p.set(738, LOW + 1, 209, head(ModBlocks.SMARTGO.get(), Direction.WEST)); p.set(739, LOW + 4, 209, glow()); p.set(734, LOW + 9, 209, glow());
        p.set(738, LOW, 206, chest(Direction.WEST)); p.set(738, LOW, 212, chest(Direction.WEST)); p.set(733, LOW, 203, horizontal(Blocks.LECTERN, p.out));
        p.set(730, LOW, 215, ModBlocks.SMART_CRIMSON_STAIRS.get()); p.set(736, LOW, 215, Blocks.BOOKSHELF);
        for (int w : new int[]{159, 187}) { c.lamp(724, LOW_TOP + 1, p.z(w), 14); }
    }

    /** The rooms level with the towers' lower halls. */
    private static void lowerVestibule(Side p) {
        SmartMonumentCanvas c = p.c;
        p.paint(652, 702, LOW - 1, LOW - 1, 218, 239, (x, y, w) -> (x == 654 || x == 665) && w >= 229 || (x == 690 || x == 701) && w <= 227 || (w == 227 || w == 229) && x >= 654 && x <= 701 && !(w == 227 && x > 690) ? pipe().defaultBlockState() : null);
        for (int x : new int[]{648, 671, 684, 708}) { p.box(x, x + 1, LOW, LOW_TOP, 236, 237, pillarBlock()); p.box(x, x + 1, LOW + 8, LOW + 9, 236, 237, pipe()); p.box(x, x + 1, LOW, LOW, 236, 237, polished()); }
        for (int x : new int[]{655, 677, 700, 726}) { c.lamp(x, LOW_TOP + 1, p.z(228), 14); }
        c.tank(634, LOW, p.z(230), 5, 20, 18); p.box(634, 634, LOW + 21, LOW_TOP, 230, 230, pipe());
        c.crates(714, 731, LOW, p.z(220), p.z(224), 4, 551 + p.s); c.crates(714, 724, LOW, p.z(230), p.z(233), 3, 555 + p.s);
        p.set(733, LOW, 222, barrel(Direction.UP)); p.set(733, LOW, 223, barrel(Direction.UP)); p.set(733, LOW, 224, chest(Direction.WEST));
        c.bust(676, LOW, p.z(221), p.out, p.s < 0 ? 12 : 17);
        for (int x : new int[]{668, 675, 681}) { p.set(x, LOW + 11, 239, banner(x != 675, p.in)); }
    }
}

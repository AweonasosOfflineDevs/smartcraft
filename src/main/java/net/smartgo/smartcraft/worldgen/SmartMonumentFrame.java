package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Rooms, stairs, doors and furniture for the sectors from the fourth on, written in a frame of their own:
 * v runs across the band outwards and u along it, so the same room can be built whichever way the band turns. With
 * {@code a}, u is -1 - x and v is z; without it, u is z and v is -1 - x. North of the middle
 * ({@code north}) z is mirrored too: -1 - z takes its place; and on the eastern side ({@code east}) x is itself, not -1 - x. Changing anything here changes the sectors built
 * with it: that needs a new layout, as in {@link SmartMonumentShape#chunk}.
 */
abstract class SmartMonumentFrame {
    /** One floor of a room: its space (both ends included), its first free layer, its height and its paving. */
    interface Space { int u0(); int u1(); int v0(); int v1(); int y(); int high(); int style(); /** No wall at u1. */ default boolean open() { return false; } }
    interface Rect { void at(int x0, int x1, int z0, int z1); }

    final SmartMonumentCanvas c; final boolean a, north, east; final Direction fwd, back, out, in; final BlockState glazing;
    private final SectorColour colour;
    SmartMonumentFrame(SmartMonumentCanvas c, boolean a, SectorColour colour, Block glass) { this(c, a, false, colour, glass); }
    SmartMonumentFrame(SmartMonumentCanvas c, boolean a, boolean north, SectorColour colour, Block glass) { this(c, a, north, false, colour, glass); }
    SmartMonumentFrame(SmartMonumentCanvas c, boolean a, boolean north, boolean east, SectorColour colour, Block glass) {
        this.c = c; this.a = a; this.north = north; this.east = east; this.colour = colour; glazing = b(glass);
        Direction along = north ? Direction.NORTH : Direction.SOUTH, side = east ? Direction.EAST : Direction.WEST;
        fwd = a ? side : along; out = a ? along : side; back = fwd.getOpposite(); in = out.getOpposite();
    }
    static BlockState b(Block block) { return block.defaultBlockState(); }
    /** The glowing trim of doors, rims and machines: the ring's red pipe, unless the sector has its own. */
    Block pipe() { return SmartMonumentShape.pipe(); }
    static BlockState gocum() { return b(ModBlocks.DARKGOCUM.get()); }
    final BlockState light() { return b(colour.light()); }
    /** Every other lamp of the ceilings, which a sector may link to its mission. */
    abstract void lit(int u, int y, int v);
    int x(int u, int v) { int x = a ? u : v; return east ? x : -1 - x; }
    int z(int u, int v) { int z = a ? v : u; return north ? -1 - z : z; }
    void set(int u, int y, int v, BlockState s) { c.set(x(u, v), y, z(u, v), s); }
    void set(int u, int y, int v, Block block) { set(u, y, v, b(block)); }
    /** Paint takes (u, y, v). */
    void paint(int u0, int u1, int y0, int y1, int v0, int v1, Paint p) {
        c.paint(x(u0, v0), x(u1, v1), y0, y1, z(u0, v0), z(u1, v1), (x, y, z) -> { int w = north ? -1 - z : z, s = east ? x : -1 - x; return p.at(a ? s : w, y, a ? w : s); });
    }
    void box(int u0, int u1, int y0, int y1, int v0, int v1, BlockState s) { paint(u0, u1, y0, y1, v0, v1, (u, y, v) -> s); }
    void box(int u0, int u1, int y0, int y1, int v0, int v1, Block block) { box(u0, u1, y0, y1, v0, v1, b(block)); }
    final void rect(int u0, int u1, int v0, int v1, Rect r) {
        int xa = x(u0, v0), xb = x(u1, v1), za = z(u0, v0), zb = z(u1, v1);
        r.at(Math.min(xa, xb), Math.max(xa, xb), Math.min(za, zb), Math.max(za, zb));
    }
    void carve(Space r) {
        paint(r.u0() - 1, r.u1() + 1, r.y() - 2, r.y() + r.high() + 1, r.v0() - 1, r.v1() + 1, (u, y, v) -> {
            boolean end = u < r.u0() || u > r.u1();
            if (end || v < r.v0() || v > r.v1()) { return r.open() && u > r.u1() ? null : b(cube(x(u, v), z(u, v), y, end == a, 0, false, false)); }
            int k = y - r.y();
            if (k < 0) { return k == -2 ? b(joint()) : paving(u, v, r.style(), r.y()); }
            if (k < r.high() - 1) { return AIR; }
            if (k == r.high() - 1) { return Math.floorMod(u, 8) == 0 ? b(Math.floorMod(v, 8) == 4 ? glow() : polished()) : AIR; }   // beams
            return b(k == r.high() ? bricks() : joint());
        });
        for (int u = r.u0() + Math.floorMod(-r.u0(), 16); u <= r.u1(); u += 16) { for (int v = r.v0() + Math.floorMod(12 - r.v0(), 16); v <= r.v1(); v += 16) { lit(u, r.y() + r.high() - 1, v); } }
        for (int v : new int[]{r.v0(), r.v1()}) {
            for (int u = r.u0() + 3; u < r.u1(); u += 8) { box(u, u, r.y(), r.y() + r.high() - 2, v, v, pillarBlock()); set(u, r.y() + 4, v, glow()); }
        }
    }
    final BlockState paving(int u, int v, int style, int y) {
        int lu = Math.floorMod(u, 8), lv = Math.floorMod(v, 8), h = hash(u, v, y) % 30;
        if (lu == 4 && lv == 4) { return b(glow()); }
        if (h == 0) { return b(ModBlocks.SMART_BROKEN_PAVEMENT.get()); }
        return switch (style) {
            case 1 -> b((lu < 4) == (lv < 4) ? polished() : pavement());   // a laboratory's big tiles
            case 2 -> b(lu == 0 && lv % 2 == 0 ? joint() : h < 5 ? ModBlocks.SMART_FRACTURED_STONE.get() : bricks());
            case 3 -> b(lu == 0 || lv == 0 ? polished() : h < 12 ? ModBlocks.SMART_CRUST.get() : pavement());
            default -> b(lu == 0 || lv == 0 ? pavement() : (lu + lv) % 8 == 0 ? joint() : polished());
        };
    }
    final void doorway(int u, int line, int y, int half, int high) {
        paint(u, u + 1, y - 1, y + high + 1, line - half - 2, line + half + 1, (pu, py, v) -> {
            int d = v < line ? line - 1 - v : v - line, k = py - y;
            if (k < 0) { return d <= half ? b(polished()) : null; }
            if (d < half && k < high) { return AIR; }
            return k <= high && d <= half ? b(pipe()) : b(polished());
        });
    }
    /** Joins two floors through the wall at u, u + 1; the steps are in the lower one. */
    final void link(int wall, int line, int before, int after, int half, int high) {
        int y = Math.max(before, after), n = Math.abs(before - after);
        for (int i = 0; i < n; i++) {
            int u = after < before ? wall + 2 + n - 1 - i : wall - 1 - (n - 1 - i), low = y - n;
            box(u, u, low + i + 1, y + high - 1, line - half, line + half - 1, AIR);
            box(u, u, low, low + i - 1, line - half, line + half - 1, joint());
            box(u, u, low + i, low + i, line - half, line + half - 1, stairs(after < before ? back : fwd));
        }
        doorway(wall, line, y, half, high);
    }
    /** A staircase from one floor to the next along u, five wide, starting at u and going {@code dir}, with a railing around its hole. */
    final void climb(int u, int v, int low, int high, int dir) {
        int n = high - low, end = u + dir * (n - 1), hole = u + dir * Math.max(0, n - 9);
        for (int i = 0; i < n; i++) {
            int at = u + dir * i;
            box(at, at, low + i, i >= n - 9 ? high - 1 : high - 5, v, v + 4, AIR);
            box(at, at, low + i, low + i, v, v + 4, stairs(dir > 0 ? fwd : back));
            if (i > 0) { box(at, at, Math.max(low, low + i - 2), low + i - 1, v, v + 4, polished()); } else if (c.stepless) { box(at, at, low - 1, low, v, v + 4, AIR); }
        }
        box(u, u, low - 1, low - 1, v, v + 4, polished());
        paint(hole - dir, end, high, high + 1, v - 1, v + 5, (pu, y, pv) -> {
            boolean rim = pu == hole - dir || pv == v - 1 || pv == v + 5;
            return !rim ? null : y == high ? b(polished()) : Math.floorMod(pu + pv, 5) == 0 ? b(glow()) : AIR;
        });
        for (int i = 3; i < n; i += 5) { for (int s : new int[]{v - 1, v + 5}) { box(u + dir * i, u + dir * i, low, Math.min(low + i, high - 5), s, s, pillarBlock()); if (low + i + 1 < high - 4) { set(u + dir * i, low + i + 1, s, glow()); } } }
    }
    /** A gallery {@code n} blocks over the floor, from the room's inner wall up to v1, with its own steps in front at u. */
    final void gallery(Space r, int n, int v1, int stair) {
        int y = r.y() + n;
        paint(r.u0(), r.u1(), y - 2, y, r.v0(), v1, (u, py, v) -> {
            boolean edge = v == v1, open = u >= stair && u < stair + 4;
            if (py == y) { return edge && !open ? b(u % 6 == 0 ? pillarBlock() : ModBlocks.SMART_ANCIENT_WALL.get()) : AIR; }
            if (py == y - 2) { return u % 8 == 0 ? b(v % 8 == 4 ? glow() : polished()) : null; }
            return b(edge ? pipe() : u % 8 == 4 && v % 8 == 4 ? glow() : polished());
        });
        for (int u = r.u0() + 7; u < r.u1(); u += 16) { box(u, u, r.y(), y - 2, v1, v1, pillarBlock()); set(u, r.y() + 4, v1, glow()); }
        for (int i = 0; i < n; i++) {
            int v = v1 + n - i;
            box(stair, stair + 3, r.y() + i + 1, y + 3, v, v, AIR);
            box(stair, stair + 3, r.y(), r.y() + i - 1, v, v, joint());
            box(stair, stair + 3, r.y() + i, r.y() + i, v, v, stairs(in));
        }
    }
    /**
     * A capsule five blocks wide. Kinds: 0 somebody's head on a stand | 1 full of Darkgocum | 2 broken from inside |
     * 3 full of Smart water | 4 something growing.
     */
    final void capsule(int u, int v, int y, int high, int kind, Direction front) {
        paint(u - 2, u + 2, y, y + high, v - 2, v + 2, (pu, py, pv) -> {
            int du = Math.abs(pu - u), dv = Math.abs(pv - v), far = Math.max(du, dv), k = py - y;
            if (du == 2 && dv == 2) { return k == 0 || k == high ? b(pipe()) : null; }
            if (k == 0 || k == high) { return far == 0 ? light() : far == 2 ? b(polished()) : metal(); }
            if (k == high - 1 && far == 0 && kind != 0) { return light(); }
            if (far == 2) { return kind == 2 && (hash(pu, py, pv) % 5 < 2 || k < 4 && dv == 2) ? AIR : k == high - 1 && Math.min(du, dv) == 0 ? metal() : glazing; }
            return switch (kind) {
                case 1 -> k < high - 1 ? gocum() : AIR;
                case 3 -> k < high - 1 ? water() : AIR;
                case 4 -> k == 1 ? b(ModBlocks.SMART_CRUST.get()) : k == 2 && hash(pu, pv, y) % 3 > 0 ? b(ModBlocks.SMART_CRIMSON_SPROUTS.get()) : far == 0 && k >= 2 && k <= 4 ? b(ModBlocks.SMART_CRIMSON_LOG.get()) : k == 5 && high > 6 ? leaves() : AIR;
                case 2 -> k == 1 && hash(pu, pv, y + 5) % 3 == 0 ? b(Blocks.COBWEB) : AIR;
                default -> far > 0 ? AIR : k == 1 ? b(pillarBlock()) : k == 2 ? head(hero(hash(u, y, v)), front) : k == high - 1 ? b(Blocks.CHAIN) : AIR;
            };
        });
    }
    /** The same, eleven wide and as high as one likes, for what did not fit in the others. */
    final void vat(int cu, int cv, int y, int high, Paint inside) {
        paint(cu - 6, cu + 5, y, y + high, cv - 6, cv + 5, (u, py, v) -> {
            double r = Math.hypot(u - cu + 0.5, v - cv + 0.5);
            int k = py - y, au = u < cu ? cu - 1 - u : u - cu, av = v < cv ? cv - 1 - v : v - cv;
            if (r > 5.8) { return null; }
            if (k <= 1 || k >= high - 1) { return k == 1 && r > 4.6 && (au + av) % 3 == 0 ? light() : r > 4.6 || k == 0 || k == high ? b(k == 0 || k == high ? pipe() : polished()) : k == 1 && r < 2 ? light() : metal(); }
            if (r > 4.6) { return au == 0 || av == 0 ? metal() : k % 7 == 0 ? b(polished()) : glazing; }
            return inside.at(u, py, v);
        });
    }
    /** A lab bench: worktop, burners, jars and stools on both sides. */
    final void bench(int u0, int u1, int v, int y) {
        for (int u = u0; u <= u1; u++) {
            int k = u - u0, h = hash(u, v, y) % 6;
            set(u, y, v, k % 5 == 0 || u == u1 ? b(polished()) : metal()); set(u, y, v + 1, k % 5 == 2 ? barrel(out) : b(polished()));
            set(u, y + 1, v, h == 0 ? b(Blocks.BREWING_STAND) : h == 1 ? b(Blocks.LANTERN) : h == 2 ? b(Blocks.POTTED_WARPED_FUNGUS) : h == 3 ? b(Blocks.POTTED_CRIMSON_FUNGUS) : null);
            if (h == 4) { set(u, y + 1, v + 1, glazing); set(u, y + 2, v + 1, slab()); } else if (h == 5) { set(u, y + 1, v + 1, Blocks.LANTERN); }
            if (k % 4 == 2) { set(u, y, v - 2, seat(in)); set(u, y, v + 3, seat(out)); }
        }
    }
    /** A desk of screens along u, seen from {@code viewer} (in or out). */
    final void desk(int u0, int u1, int v, int y, Direction viewer) {
        int s = viewer == out ? 1 : -1;
        for (int u = u0; u <= u1; u++) {
            boolean screen = (u - u0) % 3 == 1;
            set(u, y, v, polished()); set(u, y + 1, v, screen ? light() : stairs(viewer.getOpposite()));
            if (screen) { set(u, y, v + 2 * s, seat(viewer)); }
        }
    }
    final void shelves(int u0, int u1, int v, int y, int high, int salt) {
        paint(u0, u1, y, y + high, v, v + 1, (u, py, pv) -> {
            int h = hash(u, py, pv + salt) % 9;
            if (py == y + high) { return b(ModBlocks.SMART_CRIMSON_SLAB.get()); }
            if (u == u0 || u == u1) { return b(ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get()); }
            return h < 4 ? b(Blocks.BOOKSHELF) : h == 4 ? glazing : h == 5 ? barrel(pv == v ? in : out) : h == 6 ? metal() : b(ModBlocks.SMART_CRIMSON_PLANKS.get());
        });
    }
    /** A big screen on a wall across v: rows of light like a readout. */
    final void screen(int u0, int u1, int y0, int y1, int v) {
        paint(u0, u1, y0, y1, v, v, (u, y, pv) -> u == u0 || u == u1 || y == y0 || y == y1 ? b(pipe()) : (y - y0) % 2 == 0 && u - u0 < 2 + hash(y, v, u0) % (u1 - u0) && hash(u, y, 5) % 5 > 0 ? light() : b(joint()));
    }
    final void rubble(int u0, int u1, int v0, int v1, int y, int salt) {
        paint(u0, u1, y, y + 2, v0, v1, (u, py, v) -> {
            int h = hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), salt) % 12, tall = h == 0 ? 3 : h == 1 ? 2 : h < 4 ? 1 : 0, k = py - y;
            if (k < tall) { return hash(u, py, v) % 4 == 0 ? null : b(h == 1 ? ModBlocks.SMART_FRACTURED_STONE.get() : ModBlocks.SMART_BROKEN_PAVEMENT.get()); }
            return k == 0 && hash(u, v, salt + 3) % 23 == 0 ? slab() : k == 0 && hash(u, v, salt + 4) % 41 == 0 ? b(Blocks.COBWEB) : null;
        });
    }
    final void crates(int u0, int u1, int v0, int v1, int y, int high, int salt) { rect(u0, u1, v0, v1, (x0, x1, z0, z1) -> c.crates(x0, x1, y, z0, z1, high, salt)); }
    final void bust(int u, int y, int v, Direction facing, int hero) { c.bust(x(u, v), y, z(u, v), facing, hero); }
    final void lamp(int u, int top, int v, int chain) { c.lamp(x(u, v), top, z(u, v), chain); }
}

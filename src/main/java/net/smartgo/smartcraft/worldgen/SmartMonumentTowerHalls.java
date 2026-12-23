package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * The inside of the eight great towers, from version 15 on. Until then each was an empty shaft with one ladder, and
 * in half of them the doors missed the neighbouring sector's floor by six blocks.
 *
 * A square staircase winds around a column of light from the machine room to the lookout in the belfry, stopping at
 * every floor: machine room (lower hall) | sector hall (upper hall) | hall of heroes (deck) | archive | quarters |
 * armoury (only the taller towers) | lookout, and a ladder on to the roof. Two gates 14 wide and 16 high join the
 * neighbouring sectors on both halls; wherever the band's tilt leaves its floor higher or lower than the tower's,
 * wide steps make up the difference.
 *
 * Heights (dy) are relative to the tower's deck; lx, lz to its centre (-36..35), and ix = blocks from the axis.
 */
final class SmartMonumentTowerHalls {
    private SmartMonumentTowerHalls() {}

    private static final int INSIDE = 32, SHAFT = 20, LOW = LOWER_BOTTOM - 1, UP = UPPER_BOTTOM - 1, ARCHIVE = 27, QUARTERS = 55, ARMOURY = 79;
    private static final int GATE = 7, GATE_HIGH = 16, REACH = 12, STAIR = 7;

    static void build(SmartMonumentCanvas c, int layout) {
        for (int index = 0; index < TOWERS; index++) {
            int[] centre = towerCentre(index);
            int far = 36 + REACH;
            if (c.touches(centre[0] - far, centre[0] + far, centre[1] - far, centre[1] + far)) { new SmartMonumentTowerHalls(c, index, centre[0], centre[1], layout).tower(); }
        }
    }

    private SmartMonumentCanvas c;
    private int index, cx, cz, deck, height, lookout, layout;
    private boolean tall;
    private SmartMonumentTowerHalls(SmartMonumentCanvas c, int index, int cx, int cz, int layout) {
        this.layout = layout; this.c = c; this.index = index; this.cx = cx; this.cz = cz;
        deck = (int) Math.floor(cx * 0.16); tall = index % 2 == 1; height = towerHeight(index); lookout = height - 39;
    }

    private static int axis(int l) { return l < 0 ? -l - 1 : l; }
    private int m(int x, int z) { return Math.max(axis(x - cx), axis(z - cz)); }
    /** Box in the tower's own coordinates. */
    private void box(int x0, int x1, int y0, int y1, int z0, int z1, BlockState state) { c.box(cx + x0, cx + x1, deck + y0, deck + y1, cz + z0, cz + z1, state); }
    private void box(int x0, int x1, int y0, int y1, int z0, int z1, Block block) { box(x0, x1, y0, y1, z0, z1, block.defaultBlockState()); }
    private void paint(int x0, int x1, int y0, int y1, int z0, int z1, Paint paint) {
        c.paint(cx + x0, cx + x1, deck + y0, deck + y1, cz + z0, cz + z1, (x, y, z) -> paint.at(x - cx, y - deck, z - cz));
    }
    private void set(int x, int y, int z, BlockState state) { c.set(cx + x, deck + y, cz + z, state); }
    private void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }

    private void tower() {
        // Out with the old shaft: its landings and its ladder, up to the lookout.
        c.air(cx - INSIDE, cx + INSIDE - 1, deck + LOW + 1, deck + 52, cz - INSIDE, cz + INSIDE - 1);
        box(-SHAFT, SHAFT - 1, 53, lookout, -SHAFT, SHAFT - 1, AIR);
        paint(-23, 22, height - 56, height - 1, -23, 22, (x, y, z) -> x == -17 && z == 0 && y > lookout || x == -18 && z == 0 && y > lookout ? null : AIR);
        floor(LOW, INSIDE, 1); floor(UP, INSIDE, 4); floor(0, INSIDE, 3); floor(ARCHIVE, INSIDE, 2); floor(QUARTERS, SHAFT, 3);
        if (tall) { floor(ARMOURY, SHAFT, 2); }
        floor(lookout, 23, 2);
        for (Direction side : Direction.Plane.HORIZONTAL) { gates(side); }
        machines(); sectorHall(); heroes(); archive(); quarters();
        if (tall) { armoury(); }
        lookout();
        stairs();
    }

    /** Paving with a border of light, set around the stairwell; lamps set in its underside light the floor below. */
    private void floor(int y, int half, int thick) {
        paint(-half, half - 1, y - thick + 1, y, -half, half - 1, (x, py, z) -> {
            int ix = axis(x), iz = axis(z), a = Math.max(ix, iz), b = Math.min(ix, iz);
            if (py < y) { return (py == y - thick + 1 && ix % 9 == 4 && iz % 9 == 4 ? glow() : bricks()).defaultBlockState(); }
            if (a == half - 3 || a == 9) { return pipe().defaultBlockState(); }
            if (ix % 9 == 4 && iz % 9 == 4 && a > 9) { return glow().defaultBlockState(); }
            if (b <= 1 && a > 9 && a < half - 3) { return ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState(); }
            return (a % 6 == 0 || a > 9 && a == b ? joint() : (ix / 6 + iz / 6) % 2 == 0 ? polished() : pavement()).defaultBlockState();
        });
        paint(-half, half - 1, y - thick, y - thick, -half, half - 1, (x, py, z) -> {   // beams
            int ix = axis(x), iz = axis(z);
            return thick > 1 && Math.max(ix, iz) > 8 && (ix % 12 == 11 || iz % 12 == 11) ? polished().defaultBlockState() : null;
        });
    }

    // ---------------------------------------------------------------- the staircase

    /** The square of the stairs: 4 wide around the core. Side 0 runs along +x going south, then clockwise; corner i ends side i. */
    private void stairs() {
        paint(-3, 2, LOW + 1, lookout + 3, -3, 2, (x, y, z) -> {
            int a = Math.max(axis(x), axis(z)), b = Math.min(axis(x), axis(z)), k = Math.floorMod(y, 12);
            if (a < 2) { return joint().defaultBlockState(); }
            if (k == 0 || k == 11) { return (b == 0 && k == 0 ? glow() : polished()).defaultBlockState(); }
            return (b == 2 ? pillarBlock() : b == 0 ? pipe() : bricks()).defaultBlockState();
        });
        // The well, open from floor to floor.
        paint(-STAIR, STAIR - 1, LOW + 1, lookout, -STAIR, STAIR - 1, (x, y, z) -> Math.max(axis(x), axis(z)) > 2 ? AIR : null);
        int side = 0;
        corner(3, LOW, true, true);
        side = climb(LOW, UP, side, 8, 4);
        side = climb(UP, 0, side, 8, -1);
        side = climb(0, ARCHIVE, side, 5, -1);
        side = climb(ARCHIVE, QUARTERS, side, 5, -1);
        if (tall) { side = climb(QUARTERS, ARMOURY, side, 4, -1); }
        climb(tall ? ARMOURY : QUARTERS, lookout, side, 7, -1);
    }

    /** Climbs from one floor to the next in {@code sides} flights; after flight {@code bridge} a gangway leaves for the gallery. */
    private int climb(int from, int to, int first, int sides, int bridge) {
        int low = from;
        for (int i = 1; i <= sides; i++) {
            int high = from + Math.round((to - from) * i / (float) sides), side = (first + i - 1) % 4;
            for (int j = 0; j < 6; j++) {
                int flat = 6 - (high - low), y = j < flat ? low : low + j - flat + 1;
                BlockState tread = j < flat ? polished().defaultBlockState() : SmartMonumentCanvas.stairs(heading(side));
                for (int d = 3; d <= STAIR; d++) {
                    int[] at = onSide(side, j, d);
                    if (d == STAIR) {   // the string: a low wall along the open side
                        if (!atFloor(y)) { set(at[0], y, at[1], polished()); }
                        set(at[0], y + 1, at[1], j == 2 ? glow() : polished());
                        continue;
                    }
                    set(at[0], y, at[1], tread); set(at[0], y - 1, at[1], polished());
                }
            }
            corner(side, high, i == sides, i == bridge);
            if (i == bridge) { gangway(side, high); }
            low = high;
        }
        return (first + sides) % 4;
    }
    private boolean atFloor(int y) { return y == LOW || y == UP || y == 0 || y == ARCHIVE || y == QUARTERS || tall && y == ARMOURY || y == lookout; }
    private static Direction heading(int side) { return switch (side) { case 0 -> Direction.SOUTH; case 1 -> Direction.WEST; case 2 -> Direction.NORTH; default -> Direction.EAST; }; }
    /** Column j (0..5, in the direction of the climb) of a side, d blocks from the axis. */
    private static int[] onSide(int side, int j, int d) {
        return switch (side) { case 0 -> new int[]{d, j - 3}; case 1 -> new int[]{2 - j, d}; case 2 -> new int[]{-d - 1, 2 - j}; default -> new int[]{j - 3, -d - 1}; };
    }
    /** Landing at the end of a side; an open one gives on to a floor (or the gangway). */
    private void corner(int side, int y, boolean floor, boolean open) {
        int sx = side == 0 || side == 3 ? 1 : -1, sz = side <= 1 ? 1 : -1;
        for (int a = 3; a <= STAIR; a++) {
            for (int b = 3; b <= STAIR; b++) {
                int x = sx > 0 ? a : -a - 1, z = sz > 0 ? b : -b - 1;
                if (a < STAIR && b < STAIR) { if (y != LOW) { set(x, y, z, a == b ? glow() : polished()); set(x, y - 1, z, polished()); } }
                else if (!floor && !open) { set(x, y, z, polished()); set(x, y + 1, z, a == b ? glow() : polished()); }
            }
        }
        if (!floor || y == LOW) { return; }
        // Around the well, a balustrade everywhere but at this landing.
        paint(-STAIR - 1, STAIR, y + 1, y + 1, -STAIR - 1, STAIR, (x, py, z) -> {
            int ix = axis(x), iz = axis(z);
            if (Math.max(ix, iz) != STAIR) { return null; }
            boolean landing = ix >= 3 && iz >= 3 && (x > 0) == (sx > 0) && (z > 0) == (sz > 0);
            return landing ? AIR : ix == iz ? glow().defaultBlockState() : polished().defaultBlockState();
        });
    }

    // ---------------------------------------------------------------- gates

    /** Whether the way from sector to sector goes through this side of the tower (its two other sides look out). */
    private boolean main(Direction side) { return (side.getAxis() == Direction.Axis.Z) == (Math.abs(cx) > Math.abs(cz)); }

    /** Cells around the middle of a side: {@code out} blocks outwards from the axis, {@code n} along the face (-7..6 is the gate). */
    private interface FacePaint { BlockState at(int out, int y, int n); }
    private void face(Direction side, int out0, int out1, int y0, int y1, int half, FacePaint paint) {
        boolean alongX = side.getAxis() == Direction.Axis.X, positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int a = positive ? out0 : -out0 - 1, b = positive ? out1 : -out1 - 1;
        Paint cell = (x, y, z) -> paint.at(axis(alongX ? x : z), y, alongX ? z : x);
        if (alongX) { paint(a, b, y0, y1, -half, half - 1, cell); } else { paint(-half, half - 1, y0, y1, a, b, cell); }
    }

    private void gates(Direction side) {
        boolean main = main(side);
        int ox = cx + side.getStepX() * 37, oz = cz + side.getStepZ() * 37;
        boolean band = inBandAt(ox, oz);
        for (int level : new int[]{LOW, UP}) {
            if (!main) {
                // A closed side: the old door is walled up and a tall window of red glass takes its place (a mural where it would face stone).
                face(side, INSIDE, 35, level + 1, level + 8, 4, (o, y, n) -> wall(cx + side.getStepX() * o, y + deck, cz + side.getStepZ() * o, side.getAxis() == Direction.Axis.X));
                face(side, INSIDE, 35, level + 3, level + 21, 8, (o, y, n) -> {
                    int d = axis(n), k = y - level - 3, top = 18 - Math.max(0, d - 3);
                    if (k > top) { return null; }
                    boolean frame = d == 7 || k == 0 || k == top || k == top - 1 && d >= 4;
                    if (frame) { return (o == INSIDE ? pipe() : polished()).defaultBlockState(); }
                    if (o < 34) { return AIR; }
                    if (o == 35) { return band ? joint().defaultBlockState() : AIR; }
                    return band ? (d + k) % 5 == 0 ? glow().defaultBlockState() : ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState()
                            : d % 4 == 3 || k % 6 == 5 ? polished().defaultBlockState() : glass();
                });
                continue;
            }
            face(side, INSIDE - 1, 36, level + 1, level + GATE_HIGH + 5, GATE + 3, (o, y, n) -> {
                int d = axis(n), k = y - level - 1, cut = d >= GATE - 1 ? 4 : d >= GATE - 2 ? 2 : d >= GATE - 4 ? 1 : 0;
                if (d < GATE && k < GATE_HIGH - cut) { return AIR; }
                boolean skin = o == INSIDE - 1 || o == 36;   // the frame stands out one block on both faces
                if (d <= GATE && k <= GATE_HIGH - Math.max(0, cut - 1)) { return (o == INSIDE + 1 || o == 34 ? polished() : pipe()).defaultBlockState(); }
                if (d <= GATE + 2 && k <= GATE_HIGH + 2) { return polished().defaultBlockState(); }
                int jewel = d + Math.abs(k - GATE_HIGH - 3);
                return skin && jewel <= 1 ? glow().defaultBlockState() : null;
            });
            face(side, INSIDE, 35, level, level, GATE, (o, y, n) -> (axis(n) == 5 ? pipe() : polished()).defaultBlockState());
            face(side, 11, 35, level + 1, level + 1, 2, (o, y, n) -> Blocks.RED_CARPET.defaultBlockState());
            for (int n : new int[]{-11, 10}) {
                int x = side.getAxis() == Direction.Axis.X ? side.getStepX() > 0 ? INSIDE - 1 : -INSIDE : n, z = side.getAxis() == Direction.Axis.Z ? side.getStepZ() > 0 ? INSIDE - 1 : -INSIDE : n;
                for (int up : new int[]{12, 7}) { set(x, level + up, z, banner(up == 12, side.getOpposite())); }
            }
            boolean flat = SmartMonumentSectorOne.contains(ox, oz) || layout >= 16 && SmartMonumentSectorTwo.contains(ox, oz) || layout >= 17 && SmartMonumentSectorThree.contains(ox, oz) || layout >= 19 && SmartMonumentSectorFour.contains(ox, oz) || layout >= 20 && SmartMonumentSectorFive.contains(ox, oz) || layout >= 21 && SmartMonumentSectorSix.contains(ox, oz) || layout >= 22 && SmartMonumentSectorSeven.contains(ox, oz) || layout >= 23 && SmartMonumentSectorEight.contains(ox, oz);
            approach(side, level, GATE, flat && layout >= 16 ? GATE_HIGH + 2 : 40, flat);   // a sector's own rooms keep their ceilings
        }
        // The deck's door: twice as wide as before, under the great square of light. Where there is no deck outside, a window.
        face(side, INSIDE, 35, 1, 8, 6, (o, y, n) -> {
            int d = axis(n);
            if (d == 5) { return (o == INSIDE || o == 35 ? pipe() : polished()).defaultBlockState(); }
            return band ? AIR : o == 34 ? (d == 2 || y == 1 || y == 8 ? polished().defaultBlockState() : glass()) : y == 1 ? polished().defaultBlockState() : AIR;
        });
        face(side, INSIDE, 35, 0, 0, 6, (o, y, n) -> polished().defaultBlockState());
        if (band) { approach(side, 0, 5, 9, false); }
    }

    /**
     * The ground before a gate: the band is tilted, so its floor may meet the tower several blocks above or below the
     * gate. Steps run outwards until they reach it, and everything in the way is cleared up to {@code clear}.
     */
    private void approach(Direction side, int level, int half, int clear, boolean flat) {
        int from = level == 0 ? 36 : 37;
        face(side, 36, 36 + REACH - 1, level - 12, level + clear, half, (o, y, n) -> {
            int j = o - 36, x = cx + (side.getAxis() == Direction.Axis.X ? (side.getStepX() > 0 ? o : -o - 1) : n);
            int ground = flat ? level : (int) Math.floor(x * 0.16) - deck + level, step = ground > level ? Math.min(ground, level + j) : Math.max(ground, level - j);
            if (y > Math.max(step, ground > level ? 0 : ground) || y > step) {
                boolean frame = o < from && (y > level + GATE_HIGH - 4 || axis(n) > GATE - 1);
                return frame || level != 0 && y > level + 38 + Math.min(0, ground - level) ? null : y > step && y <= level + clear ? AIR : null;
            }
            if (step == ground) { return y == step ? polished().defaultBlockState() : null; }
            if (y == step) { return j == 0 ? polished().defaultBlockState() : SmartMonumentCanvas.stairs(ground > level ? side : side.getOpposite()); }
            return ground > level ? y >= step - 2 ? polished().defaultBlockState() : null : y > ground ? polished().defaultBlockState() : null;
        });
    }

    // ---------------------------------------------------------------- floors

    private interface Corner { void at(int sx, int sz, int x, int z, Direction toX, Direction toZ); }
    /** Runs something in the four corners, {@code far} blocks from the axis; toX and toZ look back to the middle. */
    private void corners(int farX, int farZ, Corner corner) {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) { corner.at(sx, sz, sx > 0 ? farX : -farX - 1, sz > 0 ? farZ : -farZ - 1, sx > 0 ? Direction.WEST : Direction.EAST, sz > 0 ? Direction.NORTH : Direction.SOUTH); }
        }
    }

    /** The lower hall: tanks of Smart water in the corners under a gallery that goes all the way round, and the pumps between them. */
    private void machines() {
        int gallery = LOW + 23;
        paint(-INSIDE, INSIDE - 1, gallery, gallery + 1, -INSIDE, INSIDE - 1, (x, y, z) -> {
            int a = Math.max(axis(x), axis(z)), b = Math.min(axis(x), axis(z));
            if (a < 25) { return null; }
            if (y == gallery) { return (a == 25 ? pipe() : a == 28 && b % 7 == 3 ? glow() : a == 31 ? polished() : pavement()).defaultBlockState(); }
            return a == 25 ? b % 6 == 5 || b == 25 ? pillarBlock().defaultBlockState() : slab() : null;
        });
        for (int n : new int[]{12, 24}) {   // columns that carry it
            corners(25, n, (sx, sz, x, z, tx, tz) -> { box(x, x, LOW + 1, gallery - 1, z, z, pillarBlock()); set(x, LOW + 12, z, glow()); box(z, z, LOW + 1, gallery - 1, x, x, pillarBlock()); set(z, LOW + 12, x, glow()); });
        }
        corners(20, 20, (sx, sz, x, z, tx, tz) -> {
            c.tank(cx + x, deck + LOW + 1, cz + z, 4, 18, sx * sz > 0 ? 16 : 11);
            box(x, x, LOW + 20, UP - 5, z, z, pipe());
            box(sx > 0 ? x : -INSIDE, sx > 0 ? INSIDE - 1 : x, LOW + 30, LOW + 30, z, z, pipe());
            // Pumps by the walls and supplies next to them.
            int px = sx > 0 ? 29 : -30, pz = sz > 0 ? 13 : -14;
            box(px - 1, px + 1, LOW + 1, LOW + 3, pz - 1, pz + 1, metal()); set(px, LOW + 4, pz, glow()); box(px, px, LOW + 5, gallery - 1, pz, pz, pipe());
            set(px, LOW + 1, sz > 0 ? 16 : -17, barrel(Direction.UP)); set(px, LOW + 1, sz > 0 ? 17 : -18, barrel(tx));
            c.crates(cx + px - 1, cx + px + 1, deck + LOW + 1, cz + (sz > 0 ? 26 : -31), cz + (sz > 0 ? 30 : -27), 3, 600 + index * 8 + sx + sz);
            c.crates(cx + px - 2, cx + px + 1, deck + gallery + 1, cz + (sz > 0 ? 27 : -31), cz + (sz > 0 ? 30 : -28), 2, 640 + index * 8 + sx + sz);
        });
        set(30, gallery + 1, 0, chest(Direction.WEST));
        corners(14, 14, (sx, sz, x, z, tx, tz) -> c.lamp(cx + x, deck + UP - 3, cz + z, 6));
    }
    private void gangway(int side, int y) {
        boolean east = side == 0 || side == 3; int z0 = side <= 1 ? 3 : -7;
        paint(east ? 7 : -25, east ? 24 : -8, y, y + 1, z0 - 1, z0 + 4, (x, py, z) -> {
            boolean rail = z == z0 - 1 || z == z0 + 4;
            return py == y ? (rail ? pipe() : axis(x) % 6 == 4 && z == z0 + 1 ? glow() : polished()).defaultBlockState() : rail ? axis(x) % 6 == 0 ? pillarBlock().defaultBlockState() : slab() : AIR;
        });
        for (int x : new int[]{25}) { box(east ? x : -x - 1, east ? x : -x - 1, y + 1, y + 1, z0, z0 + 3, AIR); }
    }

    /** The upper hall: four colossal guardians watch the way between the two sectors. */
    private void sectorHall() {
        corners(21, 21, (sx, sz, x, z, tx, tz) -> {
            boolean alongZ = main(Direction.NORTH);
            box(x - 4, x + 4, UP + 1, UP + 1, z - 4, z + 4, polished()); paint(x - 5, x + 5, UP + 1, UP + 1, z - 5, z + 5, (px, y, pz) -> Math.max(Math.abs(px - x), Math.abs(pz - z)) == 5 ? slab() : null);
            c.guardian(cx + x, deck + UP + 2, cz + z, alongZ ? tx : tz, true);
        });
        corners(17, 10, (sx, sz, x, z, tx, tz) -> c.lamp(cx + (main(Direction.NORTH) ? x : z), deck - 3, cz + (main(Direction.NORTH) ? z : x), 5));
        // Along the closed sides, benches under the windows, planters and a record of the sector.
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (main(side)) { continue; }
            face(side, 30, 30, UP + 1, UP + 1, 6, (o, y, n) -> axis(n) == 5 ? polished().defaultBlockState() : seat(side));
            face(side, 26, 26, UP + 1, UP + 1, 1, (o, y, n) -> n == 0 ? horizontal(Blocks.LECTERN, side.getOpposite()) : polished().defaultBlockState());
            face(side, 31, 31, UP + 1, UP + 2, 12, (o, y, n) -> axis(n) == 9 ? barrel(side.getOpposite()) : axis(n) == 10 && y == UP + 1 ? n > 0 ? chest(side.getOpposite()) : barrel(Direction.UP) : null);
        }
    }

    /** Level with the deck: the faces of the Offline on their pedestals, four trees and benches. */
    private void heroes() {
        int shown = index * 12;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int n : new int[]{-22, -13, 12, 21}) {
                boolean alongX = side.getAxis() == Direction.Axis.X;
                int out = (alongX ? side.getStepX() : side.getStepZ()) > 0 ? 29 : -30;
                c.bust(cx + (alongX ? out : n), deck + 1, cz + (alongX ? n : out), side.getOpposite(), shown++);
                int wall = out > 0 ? INSIDE - 1 : -INSIDE;
                set(alongX ? wall : n, 11, alongX ? n : wall, banner((n & 1) == 0, side.getOpposite()));
            }
        }
        corners(20, 20, (sx, sz, x, z, tx, tz) -> {
            c.tree(cx + x, deck + 1, cz + z, 10);
            for (int i = -2; i <= 2; i++) { set(x + i, 1, z + (sz > 0 ? -5 : 5), seat(tz.getOpposite())); set(x + (sx > 0 ? -5 : 5), 1, z + i, seat(tx.getOpposite())); }
        });
        corners(14, 14, (sx, sz, x, z, tx, tz) -> c.lamp(cx + x, deck + ARCHIVE - 2, cz + z, 4));
    }

    /** The archive: rows of shelves two storeys high, reading tables and lecterns. */
    private void archive() {
        int y = ARCHIVE + 1;
        paint(-30, 29, y, y + 8, -30, 29, (x, py, z) -> {
            int ix = axis(x), iz = axis(z), k = py - y;
            if (iz < 12 || iz > 28 || ix < 4 || ix > 28 || ix % 6 > 1) { return null; }
            if (iz % 8 == 4 || k == 8) { return k == 8 && iz % 8 == 0 ? glow().defaultBlockState() : polished().defaultBlockState(); }
            return k == 4 ? (iz % 8 == 0 ? glow() : ModBlocks.SMART_CRIMSON_PLANKS.get()).defaultBlockState() : hash(x, py, z) % 17 == 0 ? AIR : Blocks.BOOKSHELF.defaultBlockState();
        });
        corners(20, 5, (sx, sz, x, z, tx, tz) -> {
            box(x - 4, x + 4, y, y, z, z, table()); set(x - 4, y, z, ModBlocks.SMART_CRIMSON_PLANKS.get()); set(x + 4, y, z, ModBlocks.SMART_CRIMSON_PLANKS.get()); set(x - 4, y + 1, z, glow());
            for (int i = -3; i <= 3; i += 2) { set(x + i, y, z + (sz > 0 ? 1 : -1), seat(tz.getOpposite())); }
            set(sx > 0 ? 28 : -29, y, z, horizontal(Blocks.LECTERN, tx));
        });
        set(30, y, 0, chest(Direction.WEST)); set(30, y, -1, barrel(Direction.WEST)); set(-31, y, 0, Blocks.CARTOGRAPHY_TABLE); set(-31, y, -1, Blocks.ENCHANTING_TABLE);
        corners(14, 8, (sx, sz, x, z, tx, tz) -> c.lamp(cx + x, deck + 53, cz + z, 8));
    }

    /** The watch's quarters, in the shaft: beds, a table and a stove. */
    private void quarters() {
        int y = QUARTERS + 1;
        corners(17, 17, (sx, sz, x, z, tx, tz) -> {
            for (int i = 0; i < 3; i++) {
                int bz = z - sz * i * 3;
                c.bed(cx + (sx > 0 ? 18 : -19), deck + y, cz + bz, tx.getOpposite());
                set(sx > 0 ? 19 : -20, y, bz - sz, barrel(Direction.UP)); set(sx > 0 ? 19 : -20, y + 3, bz, glow());
            }
        });
        for (int s = -1; s <= 1; s += 2) {
            int z = s > 0 ? 15 : -16;
            box(-5, 4, y, y, z, z, table()); set(-5, y, z, ModBlocks.SMART_CRIMSON_PLANKS.get()); set(4, y, z, ModBlocks.SMART_CRIMSON_PLANKS.get()); set(0, y + 1, z, glow());
            for (int x = -4; x <= 3; x += 2) { set(x, y, z + s, seat(s > 0 ? Direction.SOUTH : Direction.NORTH)); set(x, y, z - s, seat(s > 0 ? Direction.NORTH : Direction.SOUTH)); }
            Block[] stove = {Blocks.SMOKER, Blocks.CRAFTING_TABLE, Blocks.CAULDRON, Blocks.FURNACE};
            for (int i = 0; i < 4; i++) { set(-10 + i, y, s > 0 ? 19 : -20, stove[i]); }
        }
        set(9, y, 19, chest(Direction.NORTH)); set(10, y, 19, barrel(Direction.NORTH));
        int ceiling = (tall ? ARMOURY - 2 : lookout - 2);
        corners(12, 12, (sx, sz, x, z, tx, tz) -> c.lamp(cx + x, deck + ceiling, cz + z, tall ? 6 : 14));
    }

    /** The taller towers' armoury: giant blades in the corners and workbenches. */
    private void armoury() {
        int y = ARMOURY + 1;
        corners(15, 15, (sx, sz, x, z, tx, tz) -> { box(x - 3, x + 3, y, y, z - 3, z + 3, polished()); c.sword(cx + x, deck + y + 1, cz + z, true, 14); });
        Block[] bench = {Blocks.ANVIL, Blocks.SMITHING_TABLE, Blocks.GRINDSTONE, Blocks.BLAST_FURNACE, Blocks.CRAFTING_TABLE};
        for (int i = 0; i < bench.length; i++) { set(-3 + i, y, 19, bench[i]); set(-3 + i, y, -20, i % 2 == 0 ? barrel(Direction.SOUTH) : metal()); }
        set(19, y, 0, chest(Direction.WEST)); set(19, y, 1, barrel(Direction.WEST));
        corners(12, 12, (sx, sz, x, z, tx, tz) -> c.lamp(cx + x, deck + lookout - 2, cz + z, 14));
    }

    /** The lookout in the belfry: four openings over the ring, with a parapet, and the tower's heart burning over the stairs. */
    private void lookout() {
        int y = lookout + 1;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            face(side, 26, 26, y, y, 10, (o, py, n) -> axis(n) % 3 == 0 ? pillarBlock().defaultBlockState() : polished().defaultBlockState());
            face(side, 26, 26, y + 1, y + 1, 10, (o, py, n) -> axis(n) % 3 == 0 ? slab() : null);
            face(side, 23, 26, y - 1, y - 1, 10, (o, py, n) -> polished().defaultBlockState());
        }
        corners(17, 17, (sx, sz, x, z, tx, tz) -> {
            box(x - 1, x + 1, y, y + 2, z - 1, z + 1, polished()); box(x, x, y + 3, y + 9, z, z, pillarBlock()); set(x, y + 10, z, glow());
            for (int i = -1; i <= 1; i++) { set(x + (sx > 0 ? -2 : 2), y, z + i, seat(tx.getOpposite())); set(x + i, y, z + (sz > 0 ? -2 : 2), seat(tz.getOpposite())); }
        });
        paint(-4, 3, y + 6, y + 13, -4, 3, (x, py, z) -> {
            int d = axis(x) + axis(z) + Math.abs(2 * (py - y) - 19) / 2;
            return d <= 2 ? glow().defaultBlockState() : d == 3 ? pipe().defaultBlockState() : null;
        });
        for (int x : new int[]{-2, 1}) { for (int z : new int[]{-2, 1}) { box(x, x, y + 13, height - 1, z, z, Blocks.CHAIN); } }
        set(-18, y, 1, chest(Direction.EAST)); set(-18, y, -1, barrel(Direction.UP));
        box(-18, -18, y, height - 1, 0, 0, pillarBlock());
        box(-17, -17, y, height, 0, 0, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        corners(19, 5, (sx, sz, x, z, tx, tz) -> set(x, height - 1, z, glow()));
        paint(-23, 22, height - 1, height - 1, -23, 22, (x, py, z) -> axis(x) % 9 == 4 && axis(z) % 9 == 4 ? glow().defaultBlockState() : null);
    }
}

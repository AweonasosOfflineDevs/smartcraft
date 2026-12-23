package net.smartgo.smartcraft.block.custom;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/**
 * Geometry of the adaptive Smart pipe, as plain faces (no client classes, so it can be tested).
 *
 * The cell is split per axis into three segments [0,2] [2,14] [14,16], giving 6 face panels,
 * 12 edge bars and 8 corner cubes, as in smart_pipe.bbmodel. Neighbouring pipes (26 directions,
 * including diagonals) merge into one envelope with no internal divisions:
 *  - a face is glass/frame only where there is no pipe beyond it;
 *  - an edge bar is drawn on a convex edge (both side neighbours missing) or a concave edge
 *    (both present, the diagonal missing); otherwise that strip of the face becomes glass;
 *  - a corner cube is drawn wherever a bar or a frame square meets it, or in a concave notch;
 *  - the water fills every sub-cell whose full neighbourhood is pipe, so it flows through joints
 *    and only shows faces where it meets the frame or glass, never between two pipes.
 */
public final class SmartPipeShape {
    public enum Material { FRAME, GLASS, FLUID }

    /**
     * One quad: the face of box [from, to] that points in {@code direction}.
     * For water, {@code edges} marks which sides are a real border of the merged water surface
     * (bits: low/high on the first in-plane axis = 1/2, on the second = 4/8; in-plane axes are
     * (axis+1)%3 and (axis+2)%3). Unmarked sides continue into another water face, so the neon
     * gradient (white core, red rim) runs across joints without seams.
     */
    public record Face(Material material, Direction direction, float[] from, float[] to, @Nullable Direction cull, int edges) {
        public Face(Material material, Direction direction, float[] from, float[] to, @Nullable Direction cull) {
            this(material, direction, from, to, cull, 0);
        }
    }
    public static final int EDGE_U_LOW = 1, EDGE_U_HIGH = 2, EDGE_V_LOW = 4, EDGE_V_HIGH = 8;

    /** Glass sits 1 px below the surface, the water 2 px: never coplanar, so no flicker. */
    public static final float GLASS_INSET = 1, FRAME = 2;

    private SmartPipeShape() {}

    /** Bit for neighbour offset (dx, dy, dz), each in -1..1. Bit 13 is the pipe itself. */
    public static int bit(int dx, int dy, int dz) { return 1 << (dx + 1 + (dy + 1) * 3 + (dz + 1) * 9); }
    public static final int SELF = bit(0, 0, 0);

    public static List<Face> build(int mask) {
        mask |= SELF;
        List<Face> faces = new ArrayList<>();
        glass(mask, faces);
        bars(mask, faces);
        corners(mask, faces);
        fluid(mask, faces);
        return merge(faces, false);
    }

    /** build(mask) as the game draws it: the frame joined too. It looks the same with fewer quads, and the ring has pipes by the thousand. */
    public static List<Face> drawn(int mask) { return merge(build(mask), true); }

    /**
     * Joins coplanar glass and water pieces that share a whole side into single rectangles. Inside a
     * merged run, each block face is otherwise 9 glass pieces and 9 water pieces; joined, it is one of
     * each, which keeps the chunk meshes light. Water pieces only join where their shared side is not a
     * border and their other borders agree, so the neon gradient is unchanged. Frame faces only join
     * when asked (the tests count them one by one).
     */
    static List<Face> merge(List<Face> faces, boolean frames) {
        List<Face> result = new ArrayList<>(faces);
        boolean changed = true;
        while (changed) {
            changed = false;
            outer:
            for (int i = 0; i < result.size(); i++) {
                Face a = result.get(i);
                if (a.material() == Material.FRAME && !frames) { continue; }
                for (int j = i + 1; j < result.size(); j++) {
                    Face joined = join(a, result.get(j));
                    if (joined != null) { result.set(i, joined); result.remove(j); changed = true; break outer; }
                }
            }
        }
        return result;
    }

    /** a and b joined into one rectangle, or null when they cannot be. */
    @Nullable private static Face join(Face a, Face b) {
        if (a.material() != b.material() || a.direction() != b.direction() || a.cull() != b.cull()) { return null; }
        int axis = a.direction().getAxis().ordinal();
        if (a.from()[axis] != b.from()[axis]) { return null; }
        int[] inPlane = {(axis + 1) % 3, (axis + 2) % 3};
        for (int w = 0; w < 2; w++) {
            int along = inPlane[w], other = inPlane[1 - w];
            if (a.from()[other] != b.from()[other] || a.to()[other] != b.to()[other]) { continue; }
            Face low, high;
            if (a.to()[along] == b.from()[along]) { low = a; high = b; }
            else if (b.to()[along] == a.from()[along]) { low = b; high = a; }
            else { continue; }
            int lowBit = w == 0 ? EDGE_U_LOW : EDGE_V_LOW, highBit = w == 0 ? EDGE_U_HIGH : EDGE_V_HIGH;
            int otherBits = w == 0 ? EDGE_V_LOW | EDGE_V_HIGH : EDGE_U_LOW | EDGE_U_HIGH;
            // The shared side must not be a border, and the borders across the join must match.
            if ((low.edges() & highBit) != 0 || (high.edges() & lowBit) != 0
                    || (low.edges() & otherBits) != (high.edges() & otherBits)) { return null; }
            float[] from = low.from().clone(), to = high.to().clone();
            int edges = (low.edges() & lowBit) | (high.edges() & highBit) | (low.edges() & otherBits);
            return new Face(a.material(), a.direction(), from, to, a.cull(), edges);
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private static boolean occ(int mask, int dx, int dy, int dz) { return (mask & bit(dx, dy, dz)) != 0; }
    private static boolean occ(int mask, int[] d) { return occ(mask, d[0], d[1], d[2]); }

    private static float lo(int segment) { return segment < 0 ? 0 : segment == 0 ? FRAME : 16 - FRAME; }
    private static float hi(int segment) { return segment < 0 ? FRAME : segment == 0 ? 16 - FRAME : 16; }

    private static Direction dir(int axis, int sign) {
        return switch (axis) {
            case 0 -> sign > 0 ? Direction.EAST : Direction.WEST;
            case 1 -> sign > 0 ? Direction.UP : Direction.DOWN;
            default -> sign > 0 ? Direction.SOUTH : Direction.NORTH;
        };
    }

    private static int[] offset(int axis, int sign) { int[] d = new int[3]; d[axis] = sign; return d; }
    private static int[] offset(int a1, int s1, int a2, int s2) { int[] d = new int[3]; d[a1] = s1; d[a2] = s2; return d; }

    /** Box of sub-cell (segX, segY, segZ). */
    private static float[][] box(int[] seg) {
        return new float[][]{{lo(seg[0]), lo(seg[1]), lo(seg[2])}, {hi(seg[0]), hi(seg[1]), hi(seg[2])}};
    }

    private static void add(List<Face> faces, Material material, int axis, int sign, float[][] box, @Nullable Direction cull) {
        faces.add(new Face(material, dir(axis, sign), box[0].clone(), box[1].clone(), cull));
    }

    /** Edge bar along {@code axis}, at side {@code s1} on axis p and {@code s2} on axis q. */
    static boolean bar(int mask, int p, int s1, int q, int s2) {
        boolean a = occ(mask, offset(p, s1)), b = occ(mask, offset(q, s2)), ab = occ(mask, offset(p, s1, q, s2));
        return !a && !b || a && b && !ab;
    }

    // ---------------------------------------------------------------- glass

    private static void glass(int mask, List<Face> faces) {
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            for (int sign = -1; sign <= 1; sign += 2) {
                if (occ(mask, offset(axis, sign))) { continue; }       // joined: no face here
                for (int iu = -1; iu <= 1; iu++) {
                    for (int iv = -1; iv <= 1; iv++) {
                        boolean pane;
                        if (iu == 0 && iv == 0) { pane = true; }
                        else if (iv == 0) { pane = occ(mask, offset(u, iu)); }   // strip: the face continues past u
                        else if (iu == 0) { pane = occ(mask, offset(v, iv)); }
                        else { pane = occ(mask, offset(u, iu)) && occ(mask, offset(v, iv)) && occ(mask, offset(u, iu, v, iv)); }
                        if (!pane) { continue; }
                        int[] seg = new int[3]; seg[u] = iu; seg[v] = iv;
                        float[][] b = box(seg);
                        float plane = sign > 0 ? 16 - GLASS_INSET : GLASS_INSET;
                        b[0][axis] = plane; b[1][axis] = plane;
                        add(faces, Material.GLASS, axis, sign, b, dir(axis, sign));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- edge bars

    private static void bars(int mask, List<Face> faces) {
        for (int axis = 0; axis < 3; axis++) {
            int p = (axis + 1) % 3, q = (axis + 2) % 3;
            for (int s1 = -1; s1 <= 1; s1 += 2) {
                for (int s2 = -1; s2 <= 1; s2 += 2) {
                    if (!bar(mask, p, s1, q, s2)) { continue; }
                    int[] seg = new int[3]; seg[p] = s1; seg[q] = s2;
                    float[][] b = box(seg);
                    boolean convex = !occ(mask, offset(p, s1));
                    // Outer sides (cull against solid neighbours when on the outside), and the two inner sides.
                    add(faces, Material.FRAME, p, s1, b, convex ? dir(p, s1) : null);
                    add(faces, Material.FRAME, q, s2, b, convex ? dir(q, s2) : null);
                    add(faces, Material.FRAME, p, -s1, b, null);
                    add(faces, Material.FRAME, q, -s2, b, null);
                    // Bar ends always touch a corner cube (a bar implies its corners), so they stay hidden.
                }
            }
        }
    }

    // ---------------------------------------------------------------- corner cubes

    /** Neighbourhood around one corner point, seen from a cell: c(a,b,c) for a,b,c in {0,1}. */
    @FunctionalInterface private interface Corner { boolean c(int a, int b, int c); }

    static boolean cornerExists(Corner n) {
        boolean x = n.c(1, 0, 0), y = n.c(0, 1, 0), z = n.c(0, 0, 1);
        boolean xy = n.c(1, 1, 0), xz = n.c(1, 0, 1), yz = n.c(0, 1, 1), xyz = n.c(1, 1, 1);
        if (!y && !z || y && z && !yz) { return true; }   // bar along x
        if (!x && !z || x && z && !xz) { return true; }   // bar along y
        if (!x && !y || x && y && !xy) { return true; }   // bar along z
        if (!x && !(y && z && yz)) { return true; }        // frame square on the x face
        if (!y && !(x && z && xz)) { return true; }
        if (!z && !(x && y && xy)) { return true; }
        return x && y && z && xy && xz && yz && !xyz;     // concave notch of a 2x2x2 minus one
    }

    private static void corners(int mask, List<Face> faces) {
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    final int fx = sx, fy = sy, fz = sz;
                    if (!cornerExists((a, b, c) -> occ(mask, a * fx, b * fy, c * fz))) { continue; }
                    int[] s = {sx, sy, sz};
                    float[][] box = box(s);
                    for (int ax = 0; ax < 3; ax++) {
                        final int axis = ax;
                        int p = (axis + 1) % 3, q = (axis + 2) % 3;
                        // Inner side: hidden by the edge bar running along this axis, if any.
                        if (!bar(mask, p, s[p], q, s[q])) { add(faces, Material.FRAME, axis, -s[axis], box, null); }
                        // Outer side: an outside face, or a joint where the neighbour has no corner cube.
                        if (!occ(mask, offset(axis, s[axis]))) {
                            add(faces, Material.FRAME, axis, s[axis], box, dir(axis, s[axis]));
                        } else if (!cornerExists((a, b, c) -> {
                            int[] k = {a, b, c};
                            int[] d = new int[3];
                            for (int i = 0; i < 3; i++) { d[i] = i == axis ? s[i] * (1 - k[i]) : s[i] * k[i]; }
                            return occ(mask, d);
                        })) {
                            add(faces, Material.FRAME, axis, s[axis], box, null);
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- water

    /** A sub-cell holds water when every pipe cell it reaches towards exists. */
    static boolean wet(int mask, int i, int j, int k) {
        for (int a = 0; a <= (i != 0 ? 1 : 0); a++) {
            for (int b = 0; b <= (j != 0 ? 1 : 0); b++) {
                for (int c = 0; c <= (k != 0 ? 1 : 0); c++) {
                    if (!occ(mask, a * i, b * j, c * k)) { return false; }
                }
            }
        }
        return true;
    }

    private static void fluid(int mask, List<Face> faces) {
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                for (int k = -1; k <= 1; k++) {
                    if (!wet(mask, i, j, k)) { continue; }
                    int[] seg = {i, j, k};
                    float[][] box = box(seg);
                    for (int axis = 0; axis < 3; axis++) {
                        for (int sign = -1; sign <= 1; sign += 2) {
                            int next = seg[axis] + sign;
                            if (next < -1 || next > 1) { continue; }      // continues into the next pipe
                            int[] n = seg.clone(); n[axis] = next;
                            if (wet(mask, n[0], n[1], n[2])) { continue; } // water to water: no division
                            // An outward face with no pipe beyond can be culled by a solid neighbour (pipes set into walls).
                            Direction cull = occ(mask, offset(axis, sign)) ? null : dir(axis, sign);
                            faces.add(new Face(Material.FLUID, dir(axis, sign), box[0].clone(), box[1].clone(), cull,
                                    waterEdges(mask, seg, axis, sign)));
                        }
                    }
                }
            }
        }
    }

    /**
     * Wetness of a sub-cell that may lie in an adjacent pipe ({@code cell} offset in -1..1).
     * Only called for sub-cells whose neighbourhood stays inside this pipe's 3x3x3 mask.
     */
    private static boolean wetAt(int mask, int[] cell, int[] seg) {
        for (int a = 0; a <= (seg[0] != 0 ? 1 : 0); a++) {
            for (int b = 0; b <= (seg[1] != 0 ? 1 : 0); b++) {
                for (int c = 0; c <= (seg[2] != 0 ? 1 : 0); c++) {
                    int x = cell[0] + a * seg[0], y = cell[1] + b * seg[1], z = cell[2] + c * seg[2];
                    if (Math.abs(x) > 1 || Math.abs(y) > 1 || Math.abs(z) > 1 || !occ(mask, x, y, z)) { return false; }
                }
            }
        }
        return true;
    }

    /** Which sides of a water face are a border of the merged surface (see {@link Face}). */
    private static int waterEdges(int mask, int[] seg, int axis, int sign) {
        int edges = 0;
        int[] inPlane = {(axis + 1) % 3, (axis + 2) % 3};
        for (int w = 0; w < 2; w++) {
            int along = inPlane[w];
            for (int side = -1; side <= 1; side += 2) {
                int[] cell = new int[3], next = seg.clone();
                next[along] += side;
                if (next[along] < -1 || next[along] > 1) { cell[along] = side; next[along] = -side; }  // into the next pipe
                int[] beyond = next.clone(); beyond[axis] += sign;
                // The surface continues only if the next sub-cell is water with open space beyond it, on the same plane.
                boolean continues = wetAt(mask, cell, next) && !wetAt(mask, cell, beyond);
                if (!continues) { edges |= side < 0 ? (w == 0 ? EDGE_U_LOW : EDGE_V_LOW) : (w == 0 ? EDGE_U_HIGH : EDGE_V_HIGH); }
            }
        }
        return edges;
    }
}

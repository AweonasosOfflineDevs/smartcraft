package net.smartgo.smartcraft.gametest;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/**
 * Walks through a box of the ring's plan (coordinates relative to its centre) the way a player would: one block up by
 * jumping, up to three down, ladders and water. Used to prove that rooms and gates can be reached without any building.
 */
final class RingWalk {
    private static final byte FREE = 0, SOLID = 1, CLIMB = 2, LOW = 3;
    private final int x0, y0, z0, nx, ny, nz;
    private final byte[] cells;
    private final BitSet seen;

    RingWalk(int x0, int x1, int y0, int y1, int z0, int z1) {
        this.x0 = x0; this.y0 = y0; this.z0 = z0;
        nx = x1 - x0 + 1; ny = y1 - y0 + 1; nz = z1 - z0 + 1;
        cells = new byte[nx * ny * nz];
        seen = new BitSet(cells.length);
        BlockPos c = SmartMonument.CENTER;
        ChunkPos from = new ChunkPos(c.offset(x0, 0, z0)), to = new ChunkPos(c.offset(x1, 0, z1));
        Map<BlockState, Byte> kinds = new IdentityHashMap<>();
        for (int cx = from.x; cx <= to.x; cx++) {
            for (int cz = from.z; cz <= to.z; cz++) {
                for (var entry : SmartMonument.blueprint(new ChunkPos(cx, cz)).entrySet()) {
                    int x = entry.getKey().getX() - c.getX(), y = entry.getKey().getY() - c.getY(), z = entry.getKey().getZ() - c.getZ();
                    if (in(x, y, z)) { cells[at(x, y, z)] = kinds.computeIfAbsent(entry.getValue(), RingWalk::kind); }
                }
            }
        }
    }

    /** Puts one more block in the plan (a position in the world), as the sectors' switches do, and forgets where one had walked. */
    void change(BlockPos pos, BlockState state) {
        int x = pos.getX() - SmartMonument.CENTER.getX(), y = pos.getY() - SmartMonument.CENTER.getY(), z = pos.getZ() - SmartMonument.CENTER.getZ();
        if (in(x, y, z)) { cells[at(x, y, z)] = kind(state); }
        seen.clear();
    }

    private static byte kind(BlockState state) {
        if (state.is(Blocks.LADDER) || !state.getFluidState().isEmpty()) { return CLIMB; }
        var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        double top = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
        return top < 0.1 ? FREE : top <= 0.6 && shape.min(Direction.Axis.Y) < 0.1 ? LOW : SOLID;
    }

    private boolean in(int x, int y, int z) { return x >= x0 && x < x0 + nx && y >= y0 && y < y0 + ny && z >= z0 && z < z0 + nz; }
    private int at(int x, int y, int z) { return ((x - x0) * nz + z - z0) * ny + y - y0; }
    private byte get(int x, int y, int z) { return in(x, y, z) ? cells[at(x, y, z)] : SOLID; }
    private boolean pass(int x, int y, int z) { byte k = get(x, y, z); return k == FREE || k == CLIMB; }
    boolean air(int x, int y, int z) { return get(x, y, z) == FREE; }

    boolean stand(int x, int y, int z) {
        byte here = get(x, y, z), under = get(x, y - 1, z);
        if (here == LOW) { return pass(x, y + 1, z) && pass(x, y + 2, z); }
        return pass(x, y, z) && pass(x, y + 1, z) && (here == CLIMB || under == SOLID || under == CLIMB);
    }

    /** Forgets where one had walked. */
    void forget() { seen.clear(); }

    /** Starts from the first place to stand at or below y in that column. */
    void walkFrom(int x, int y, int z) {
        while (!stand(x, y, z) && y > y0) { y--; }
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        visit(queue, x, y, z);
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            int px = p[0], py = p[1], pz = p[2];
            if (get(px, py, pz) == CLIMB || get(px, py + 1, pz) == CLIMB) { visit(queue, px, py + 1, pz); }
            if (get(px, py - 1, pz) == CLIMB) { visit(queue, px, py - 1, pz); }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int qx = px + side.getStepX(), qz = pz + side.getStepZ();
                if (stand(qx, py, qz)) { visit(queue, qx, py, qz); continue; }
                if (pass(px, py + 2, pz) && stand(qx, py + 1, qz) && (get(px, py, pz) == LOW || get(qx, py + 1, qz) != LOW)) { visit(queue, qx, py + 1, qz); continue; }
                for (int down = 0; down <= 3 && pass(qx, py - down, qz) && pass(qx, py - down + 1, qz); down++) {
                    if (stand(qx, py - down - 1, qz)) { visit(queue, qx, py - down - 1, qz); break; }
                }
            }
        }
    }

    private void visit(ArrayDeque<int[]> queue, int x, int y, int z) {
        if (in(x, y, z) && stand(x, y, z) && !seen.get(at(x, y, z))) { seen.set(at(x, y, z)); queue.add(new int[]{x, y, z}); }
    }

    boolean reached(int x, int y, int z) { return in(x, y, z) && seen.get(at(x, y, z)); }

    boolean reachedNear(int x, int y, int z, int range) {
        for (int dx = -range; dx <= range; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -range; dz <= range; dz++) { if (reached(x + dx, y + dy, z + dz)) { return true; } }
            }
        }
        return false;
    }

    int reachedOnLevel(int y, int cx, int cz, int range) {
        int count = 0;
        for (int x = cx - range; x <= cx + range; x++) {
            for (int z = cz - range; z <= cz + range; z++) { if (reached(x, y, z)) { count++; } }
        }
        return count;
    }
}

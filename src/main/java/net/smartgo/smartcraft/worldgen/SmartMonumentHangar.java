package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector I, the Great Deployment Hangar: the inside of the band in the east sector (between the towers at -22.5 and
 * 22.5 degrees, z -240..239 from the ring's centre), where the bridge from the arena arrives.
 *
 * Upper hall (deployment), along z: 01 customs and access | 02 flight control (inner) and 03 guardian quarters (outer)
 * | 04 the Great Hangar, with six deployment pads, catwalks, a crane rail, gantries, a gate to the sky in the outer
 * wall and the grand stair down from the arena bridge | 05 auxiliary hangar (inner, its floor caved in) and 06 upper
 * armoury (outer) | 07 the commander's chamber (boss arena).
 * Lower hall (maintenance): 08 stores (inner) and 09 loading bay with a lift shaft (outer) | 10 Smart water tanks |
 * 11 workshops (inner) and 12 repair bay with hanging guardians (outer) | 13 distribution core | 14 waste treatment,
 * flooded with Darkgocum (inner) and 15 emergency chamber with a secret room (outer).
 * Split rooms share a corridor down the middle of the band; full rooms span it. Heights inside a hall are counted in
 * k (0 = first air layer above the floor, 39 = under the ceiling), relative to each column's own deck height, so the
 * rooms follow the ring's tilt like the halls do. Mobs, loot and mechanisms come later; their places are ready.
 */
final class SmartMonumentHangar {
    private SmartMonumentHangar() {}

    static final int Z_MIN = -240, Z_MAX = 239;
    private static final int HALL = 40;
    /** First z of each room after the first (a 2-block wall stands there), upper and lower hall. */
    private static final int[] UPPER = {-180, -130, 70, 135}, LOWER = {-170, -90, 10, 110};
    private static final double MIDDLE = BAND / 2.0;
    /** Deployment pads of the Great Hangar: (u, z) of their centres. Contents: 0 unit, 1 guardian, 2 empty, 3 guardian, 4 wrecked, 5 unit. */
    private static final int[][] PADS = {{28, -90}, {28, -30}, {28, 35}, {66, -90}, {66, -30}, {66, 35}};

    static boolean contains(int x, int z) { return x > 0 && z >= Z_MIN && z <= Z_MAX; }
    /** Whether a chunk reaches the sector (for upgrading worlds). */
    static boolean near(net.minecraft.world.level.ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), maxX = chunk.getMaxBlockX() - CENTER.getX();
        int minZ = chunk.getMinBlockZ() - CENTER.getZ(), maxZ = chunk.getMaxBlockZ() - CENTER.getZ();
        return maxX >= INNER - 80 && minX <= RADIUS + 4 && maxZ >= Z_MIN - 2 && minZ <= Z_MAX + 2;
    }

    private static final class Cell {
        final Map<BlockPos, BlockState> blocks;
        final int wx, wz, x, z, base, wi;
        final double u, cw;
        Cell(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int base, double u) {
            this.blocks = blocks; this.wx = wx; this.wz = wz; this.x = x; this.z = z; this.base = base; this.u = u;
            this.wi = (int) Math.floor(u); this.cw = Math.abs(u - MIDDLE);
        }
        void set(int level, int k, Block block) { put(blocks, wx, base + level + k, wz, block); }
        void set(int level, int k, BlockState state) { putState(blocks, wx, base + level + k, wz, state); }
        void air(int level, int k) { clear(blocks, wx, base + level + k, wz); }
        Block wall(int level, int k, boolean faceX) { return cube(x, z, level + k, faceX, 1, false, false); }
    }

    private static int room(int z, int[] bounds) { int i = 0; while (i < bounds.length && z >= bounds[i]) { i++; } return i; }
    private static int start(int room, int[] bounds) { return room == 0 ? Z_MIN : bounds[room - 1]; }
    private static int end(int room, int[] bounds) { return room == bounds.length ? Z_MAX : bounds[room] - 1; }
    private static BlockState stair(Direction facing) {
        return ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, facing);
    }
    private static Block slab() { return ModBlocks.SMART_POLISHED_STONE_SLAB.get(); }
    private static Block metal() { return ModBlocks.SMART_RUINED_METAL.get(); }
    private static Block broken() { return ModBlocks.SMART_BROKEN_PAVEMENT.get(); }

    /**
     * One column of the sector inside the band; toOuter/toInner are the distances to the band's faces, u runs from 0
     * at the outer face to BAND at the inner face.
     */
    static void column(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int base, double u,
                       int toOuter, int toInner, boolean preview) {
        if (toOuter < WALL) { skyGate(blocks, wx, wz, z, base, toOuter); return; }
        if (toInner < WALL || preview) { return; }
        Cell c = new Cell(blocks, wx, wz, x, z, base, u);
        upper(c);
        lower(c);
        shafts(c);
        arenaStair(c);
    }

    // ---------------------------------------------------------------- shared pieces

    /** A wall across the hall with a gate down the middle (the corridor's line), framed in carved stone. */
    private static void gate(Cell c, int level, int half, int height) {
        for (int k = 0; k < HALL; k++) {
            if (c.cw <= half + 0.5 && k < height) { continue; }
            boolean frame = c.cw <= half + 2.5 && k <= height + 1;
            c.set(level, k, frame ? polished() : c.wall(level, k, false));
        }
    }

    /** Corridor down the middle of a split room; returns 1 in the inner room, 0 in the outer room, -1 elsewhere. */
    private static int split(Cell c, int level, int s, int e, int ceiling) {
        int mid = (s + e) / 2;
        if (c.cw < 6.5) {
            c.set(level, ceiling, Math.floorMod(c.z, 6) == 0 && c.cw < 1 ? glow() : polished());
            c.set(level, ceiling + 1, c.wall(level, ceiling + 1, true));
            return -1;
        }
        if (c.cw < 8.5) {
            int dz = Math.abs(c.z - mid);
            for (int k = 0; k < HALL; k++) {
                if (dz <= 3 && k < 8) { continue; }   // doors into both side rooms
                c.set(level, k, dz <= 4 && k <= 8 ? polished() : c.wall(level, k, true));
            }
            return -1;
        }
        return c.u > MIDDLE ? 1 : 0;
    }

    /** Stacks of crates on a 2x2 grid. */
    private static void crates(Cell c, int level, int salt, int chance) {
        int h = hash(c.x >> 1, c.z >> 1, salt);
        if (h % chance != 0) { return; }
        int height = 1 + (h >> 4) % 3;
        for (int k = 0; k < height; k++) { c.set(level, k, (h >> 8) % 3 == 0 ? bricks() : metal()); }
    }

    /**
     * A guardian unit, 26 blocks tall, facing the corridor (+u): legs, hips, torso with a glowing core, arms at its
     * sides and a head with two glowing eyes. An incomplete one lacks its head and one arm.
     */
    private static Block guardian(int dw, int dz, int k, boolean complete) {
        int aw = Math.abs(dw);
        if (k <= 9) { return aw >= 1 && aw <= 2 && dz >= -1 && dz <= 0 ? metal() : null; }
        if (k <= 11) { return aw <= 2 && dz >= -1 && dz <= 0 ? polished() : null; }
        if (k <= 21) {
            if (aw <= 3 && Math.abs(dz) <= 2) { return dw == 3 && dz == 0 && k >= 16 && k <= 17 ? glow() : metal(); }
            if (aw <= 1 && Math.abs(dz) >= 3 && Math.abs(dz) <= 4 && k <= 20 && (complete || dz > 0)) { return bricks(); }
            return null;
        }
        if (!complete || k > 25 || aw > 1 || Math.abs(dz) > 1) { return null; }
        return k == 24 && dw == 1 && Math.abs(dz) == 1 ? glow() : polished();
    }

    /** An energy station: a 5x5 pillar with a light conduit up each face and a glowing crown. */
    private static Block station(int dw, int dz, int k) {
        int m = Math.max(Math.abs(dw), Math.abs(dz)), n = Math.min(Math.abs(dw), Math.abs(dz));
        if (m > 2) { return null; }
        if (k <= 14) { return m == 2 && n == 2 ? pillarBlock() : m == 2 && n == 0 ? pipe() : bricks(); }
        if (k == 15) { return m <= 1 ? glow() : polished(); }
        return k <= 17 && m == 0 ? glow() : null;
    }

    // ---------------------------------------------------------------- upper hall: deployment

    private static void upper(Cell c) {
        int level = UPPER_BOTTOM, room = room(c.z, UPPER), s = start(room, UPPER), e = end(room, UPPER);
        if (room > 0 && c.z - s <= 1) {
            if (room == 4) { armouredGate(c, level, c.z - s); return; }
            gate(c, level, 6, 14);
            if (room == 2) { controlWindow(c, level); }
            return;
        }
        switch (room) {
            case 0 -> customs(c, level);
            case 1 -> { int side = split(c, level, s, e, 14); if (side == 1) { control(c, level, s, e); } else if (side == 0) { quarters(c, level, s, e); } }
            case 2 -> hangar(c, level);
            case 3 -> { int side = split(c, level, s, e, 14); if (side == 1) { auxiliary(c, level); } else if (side == 0) { armoury(c, level, s); } }
            default -> commander(c, level, s, e);
        }
    }

    /** 01: a security barrier with three scanner gates, terminals, raised guard booths and side lockers. */
    private static void customs(Cell c, int level) {
        int z = c.z;
        if (z == -206 || z == -205) {
            double g0 = c.cw, g1 = Math.abs(c.u - 26), g2 = Math.abs(c.u - 70);
            for (int k = 0; k < HALL; k++) {
                if (g0 <= 4.5 && k < 10 || (g1 <= 2.5 || g2 <= 2.5) && k < 8) { continue; }
                boolean scanner = g0 <= 6 && k <= 11 || (g1 <= 4 || g2 <= 4) && k <= 9;
                Block block = scanner ? (z == -206 ? pipe() : polished())
                        : k >= 16 && k <= 17 && Math.floorMod(c.wi, 4) < 2 ? glow() : c.wall(level, k, false);
                c.set(level, k, block);
            }
            return;
        }
        if (z == -209 && (c.wi == 34 || c.wi == 38 || c.wi == 58 || c.wi == 62)) {   // dead terminals
            c.set(level, 0, polished()); c.set(level, 1, joint());
            return;
        }
        // Guard booths beyond the barrier, raised on four pillars, reached by a stair from the hall.
        boolean outerBooth = c.wi >= 12 && c.wi <= 24, innerBooth = c.wi >= 72 && c.wi <= 84;
        if (outerBooth || innerBooth) {
            int lo = outerBooth ? 12 : 72;
            if (z >= -200 && z <= -188) {
                boolean edgeW = c.wi == lo || c.wi == lo + 12, edgeZ = z == -200 || z == -188;
                boolean corner = edgeW && edgeZ, doorway = z == -188 && c.wi >= lo + 4 && c.wi <= lo + 6;
                if (corner) { for (int k = 0; k <= 13; k++) { c.set(level, k, pillarBlock()); } }
                c.set(level, 14, polished());
                if (edgeW || edgeZ) {
                    for (int k = 15; k <= 18; k++) {
                        boolean open = !corner && (k == 16 || k == 17) || doorway && k <= 17;
                        if (!open) { c.set(level, k, k == 18 ? polished() : bricks()); }
                    }
                }
                c.set(level, 19, polished());
                return;
            }
            if (z >= -187 && z <= -173 && c.wi >= lo + 4 && c.wi <= lo + 6) {
                c.set(level, -173 - z, stair(Direction.NORTH));
                return;
            }
        }
        // Lockers along both walls beyond the barrier.
        if (z >= -200 && z <= -182 && (c.wi >= 4 && c.wi <= 9 || c.wi >= 87 && c.wi <= 92)) {
            if (Math.floorMod(z, 6) == 0) { for (int k = 0; k <= 7; k++) { c.set(level, k, c.wall(level, k, false)); } }
            c.set(level, 8, slab());
        }
    }

    /** The window from flight control onto the Great Hangar, in the wall between them. */
    private static void controlWindow(Cell c, int level) {
        for (int k = 20; k <= 34; k++) {
            if (c.u >= 60 && c.u <= 88 && k >= 21 && k <= 33) { c.air(level, k); }
            else if (c.u >= 58.5 && c.u <= 89.5) { c.set(level, k, polished()); }
        }
    }

    /** 02: a raised control floor with consoles at the window and a holographic table of the monument; stores below. */
    private static void control(Cell c, int level, int s, int e) {
        int z = c.z;
        boolean stairs = c.wi >= 58 && c.wi <= 60 && z >= s + 3 && z <= s + 21;
        if (stairs) { c.set(level, z - (s + 3), stair(Direction.SOUTH)); return; }
        c.set(level, 18, polished());
        if (z >= e - 2) { c.set(level, 19, polished()); c.set(level, 20, Math.floorMod(c.wi, 4) == 0 ? glow() : joint()); return; }
        int dw = (int) Math.round(c.u - 74), dz = z - (s + e) / 2;
        if (Math.abs(dw) <= 2 && Math.abs(dz) <= 2) {
            c.set(level, 19, polished()); c.set(level, 20, joint());
            for (int j = 0; j <= 4; j++) {
                if (Math.abs(dw) + Math.abs(dz) <= Math.min(j, 4 - j)) { c.set(level, 22 + j, glow()); }
            }
        }
        crates(c, level, 41, 6);
    }

    /** 03: two tiers of bunk cells along the outer wall, a mess table with benches and a raised watch post. */
    private static void quarters(Cell c, int level, int s, int e) {
        int z = c.z;
        if (c.wi >= 4 && c.wi <= 13) {
            int cell = Math.floorMod(z, 6);
            if (cell == 0) { for (int k = 0; k <= 17; k++) { c.set(level, k, c.wall(level, k, false)); } return; }
            c.set(level, 9, polished());
            if (c.wi <= 6 && cell >= 2 && cell <= 4) { c.set(level, 0, slab()); c.set(level, 10, slab()); }
            return;
        }
        if (z >= s + 8 && z <= e - 8) {
            if (c.wi == 24 || c.wi == 25) { c.set(level, 0, polished()); return; }
            if ((c.wi == 22 || c.wi == 27) && Math.floorMod(z, 2) == 0) { c.set(level, 0, slab()); return; }
        }
        if (c.wi >= 30 && c.wi <= 37 && z >= s + 2 && z <= s + 9) {
            boolean post = (c.wi == 30 || c.wi == 37) && (z == s + 2 || z == s + 9);
            if (post) { for (int k = 0; k <= 9; k++) { c.set(level, k, pillarBlock()); } }
            c.set(level, 10, polished());
            if (c.wi == 30 || c.wi == 37 || z == s + 2 || z == s + 9) { c.set(level, 11, slab()); }
        }
    }

    /** 04: the Great Hangar. */
    private static void hangar(Cell c, int level) {
        int z = c.z;
        // Structural columns along both walls, every 24 blocks, through the catwalks.
        boolean columnZ = Math.floorMod(z + 128, 24) >= 10 && Math.floorMod(z + 128, 24) <= 14;
        boolean column = columnZ && (c.wi >= 10 && c.wi <= 14 || c.wi >= 82 && c.wi <= 86);
        if (column) {
            for (int k = 0; k < HALL; k++) { c.set(level, k, k == 21 || k == 22 ? glow() : pillarBlock()); }
            return;
        }
        // Catwalks along both walls at mid height, with a stair up to each.
        boolean outerWalk = c.wi >= 4 && c.wi <= 17, innerWalk = c.wi >= 79 && c.wi <= 92;
        boolean outerStair = c.wi >= 15 && c.wi <= 17, innerStair = c.wi >= 79 && c.wi <= 81;
        if ((outerStair || innerStair) && z >= -127 && z <= -105) { c.set(level, z + 127, stair(Direction.SOUTH)); }
        else if (outerWalk || innerWalk) {
            c.set(level, 22, polished());
            if ((c.wi == 17 || c.wi == 79) && z > -103) { c.set(level, 23, slab()); }
        }
        // Crane rail down the middle with two trolleys and their hooks; two gantries across the hall.
        if (c.wi >= 46 && c.wi <= 50) {
            c.set(level, 34, polished()); c.set(level, 35, joint());
            for (int trolley : new int[]{-35, 30}) {
                int dz = z - trolley;
                if (Math.abs(dz) <= 2) {
                    for (int k = 30; k <= 33; k++) { c.set(level, k, bricks()); }
                    if (dz == 0 && c.wi == 48) { for (int k = 21; k <= 29; k++) { c.set(level, k, Blocks.CHAIN); } c.set(level, 20, polished()); }
                    if (dz == 0 && c.wi >= 47 && c.wi <= 49) { c.set(level, 19, polished()); }
                }
            }
        }
        if (z >= -66 && z <= -64 || z >= 36 && z <= 38) {
            c.set(level, 34, polished()); c.set(level, 35, polished());
            if (z == -65 || z == 37) { c.set(level, 33, Math.floorMod(c.wi, 8) == 0 ? glow() : joint()); }
        }
        // Deployment pads.
        for (int i = 0; i < PADS.length; i++) {
            int pw = (int) Math.floor(c.u - (PADS[i][0] - 12)), pz = z - (PADS[i][1] - 12);
            if (pw < 0 || pw > 23 || pz < 0 || pz > 23) { continue; }
            boolean outline = pw == 0 || pw == 23 || pz == 0 || pz == 23, ring = pw == 2 || pw == 21 || pz == 2 || pz == 21;
            if (i == 4) { c.set(level, 0, hash(c.x, c.z, 9) % 3 == 0 ? broken() : outline ? joint() : polished()); }
            else { c.set(level, 0, outline ? glow() : ring && pw >= 2 && pw <= 21 && pz >= 2 && pz <= 21 ? joint() : polished()); }
            int dw = pw - 12, dz = pz - 12;
            if (i == 0 || i == 5) { unit(c, level, dw, dz); }
            else if (i == 1 || i == 3) {
                for (int k = 1; k <= 26; k++) { Block block = guardian(dw, dz, k - 1, i == 1); if (block != null) { c.set(level, k, block); } }
            } else if (i == 4 && hash(c.x >> 1, c.z >> 1, 19) % 4 == 0) { c.set(level, 1, bricks()); }
            return;
        }
    }

    /** A deployment unit on a pad: a wide, flat, arrow-shaped craft with a glowing cockpit and a red nose. */
    private static void unit(Cell c, int level, int dw, int dz) {
        int[] reach = {5, 10, 11, 8, 4};
        for (int k = 1; k <= 5; k++) {
            int r = reach[k - 1], d = Math.abs(dw) + 2 * Math.abs(dz);
            if (d > r) { continue; }
            Block block = k == 3 && d > r - 2 ? joint() : k >= 4 ? bricks() : polished();
            if (k == 5 && dw == 0 && dz == 0) { block = glow(); }
            if (k == 3 && dz == -5 && dw == 0) { block = glow(); }
            c.set(level, k, block);
        }
    }

    /** 05: the auxiliary hangar, its floor caved in (see shafts), with broken pipes hanging from the ceiling. */
    private static void auxiliary(Cell c, int level) {
        int h = hash(c.x >> 2, c.z >> 2, 63);
        if (h % 11 == 0 && Math.floorMod(c.x, 4) == 1 && Math.floorMod(c.z, 4) == 1) {
            for (int k = 39 - (h >> 5) % 9; k < HALL; k++) { c.set(level, k, pipe()); }
        }
        double r = hole(c.x, c.z);
        if (r >= 1 && r < 1.35 && hash(c.x, c.z, 64) % 3 == 0) { c.set(level, 0, hash(c.x, c.z, 65) % 2 == 0 ? bricks() : broken()); }
    }

    /** 06: armoured vaults along the outer wall, with racks inside, and crates in the hall. */
    private static void armoury(Cell c, int level, int s) {
        int cell = Math.floorMod(c.z - s, 10);
        if (c.wi >= 4 && c.wi <= 16) {
            boolean partition = cell <= 1, front = c.wi >= 15;
            for (int k = 0; k <= 11; k++) {
                if (front && cell >= 4 && cell <= 6 && k < 4) { continue; }
                if (partition || front) { c.set(level, k, front && cell >= 3 && cell <= 7 && k == 4 ? polished() : c.wall(level, k, front)); }
            }
            c.set(level, 12, polished());
            if (!partition && !front && c.wi <= 5 && (cell == 3 || cell == 7)) {
                for (int k = 0; k <= 2; k++) { c.set(level, k, metal()); }
                c.set(level, 3, glow());
            }
            return;
        }
        if (c.wi >= 22) { crates(c, level, 66, 5); }
    }

    /** The armoured gate into the commander's chamber: 17 wide, 20 high, framed in light on the approach. */
    private static void armouredGate(Cell c, int level, int depth) {
        for (int k = 0; k < HALL; k++) {
            if (c.cw <= 8.5 && k < 20) { continue; }
            boolean frame = c.cw <= 10.5 && k <= 21;
            c.set(level, k, frame ? (depth == 0 ? pipe() : polished()) : c.wall(level, k, false));
        }
    }

    /** 07: the commander's chamber: an open floor, four energy stations, side balconies and an activation platform. */
    private static void commander(Cell c, int level, int s, int e) {
        int z = c.z;
        for (int cu : new int[]{20, 76}) {
            for (int cz : new int[]{160, 214}) {
                int dw = (int) Math.round(c.u - cu), dz = z - cz;
                if (Math.abs(dw) > 2 || Math.abs(dz) > 2) { continue; }
                for (int k = 0; k <= 17; k++) { Block block = station(dw, dz, k); if (block != null) { c.set(level, k, block); } }
                return;
            }
        }
        boolean outerBalcony = c.wi >= 4 && c.wi <= 12, innerBalcony = c.wi >= 84 && c.wi <= 92;
        if ((outerBalcony || innerBalcony) && z >= s + 5 && z <= e - 5) {
            c.set(level, 18, polished());
            if ((c.wi == 12 || c.wi == 84) && z > s + 23) { c.set(level, 19, slab()); }
            return;
        }
        if ((c.wi == 13 || c.wi == 14 || c.wi == 82 || c.wi == 83) && z >= s + 4 && z <= s + 22) {
            c.set(level, z - (s + 4), stair(Direction.SOUTH));
            return;
        }
        int dw = (int) Math.round(c.u - MIDDLE), dz = z - (s + e) / 2, m = Math.max(Math.abs(dw), Math.abs(dz));
        if (m <= 6) { c.set(level, 0, m == 6 ? glow() : m <= 1 ? (m == 0 ? glow() : joint()) : polished()); }
    }

    // ---------------------------------------------------------------- lower hall: maintenance

    private static void lower(Cell c) {
        int level = LOWER_BOTTOM, room = room(c.z, LOWER), s = start(room, LOWER), e = end(room, LOWER);
        if (room > 0 && c.z - s <= 1) { gate(c, level, 6, 12); return; }
        switch (room) {
            case 0 -> { int side = split(c, level, s, e, 12); if (side == 1) { stores(c, level, s, e); } else if (side == 0) { loading(c, level, s); } }
            case 1 -> tanks(c, level);
            case 2 -> { int side = split(c, level, s, e, 12); if (side == 1) { workshops(c, level, s); } else if (side == 0) { repair(c, level, s, e); } }
            case 3 -> core(c, level);
            default -> { int side = split(c, level, s, e, 12); if (side == 1) { waste(c, level, s, e); } else if (side == 0) { emergency(c, level, s, e); } }
        }
    }

    /** 08: racks up to 25 blocks high in rows, with crates on their shelves; some have collapsed. */
    private static void stores(Cell c, int level, int s, int e) {
        if (c.wi < 59 || c.wi > 90 || c.z < s + 3 || c.z > e - 3 || Math.abs(c.z - (s + e) / 2) <= 2) { return; }
        int lane = Math.floorMod(c.wi - 59, 7);
        if (lane > 1) { return; }
        int rack = Math.floorDiv(c.wi - 59, 7), segment = Math.floorDiv(c.z, 12);
        boolean collapsed = hash(rack, segment, 71) % 7 == 0;
        int top = collapsed ? 5 : 24;
        for (int k = 0; k <= top; k++) {
            Block block = null;
            if (Math.floorMod(c.z, 6) == 0) { block = pillarBlock(); }
            else if (k % 5 == 4) { block = polished(); }
            else if (k % 5 < 3 && hash(c.x, c.z, k / 5 + 70) % 3 == 0) { block = hash(c.x, c.z, k) % 2 == 0 ? metal() : bricks(); }
            if (block != null) { c.set(level, k, block); }
        }
        if (collapsed && hash(c.x, c.z, 72) % 2 == 0) { c.set(level, 0, bricks()); }
    }

    /** 09: loading docks along the outer wall, crate stacks and a crane beam; the lift shaft is in shafts(). */
    private static void loading(Cell c, int level, int s) {
        if (c.wi >= 4 && c.wi <= 9) { c.set(level, 0, c.wi == 9 ? slab() : polished()); return; }
        if (c.z == s + 30 || c.z == s + 31) { c.set(level, 30, polished()); c.set(level, 31, polished()); }
        if (c.wi >= 12 && c.wi <= 34 && !inLift(c.x, c.z)) { crates(c, level, 74, 7); }
    }

    /** 10: four Smart water tanks, 13x13 and 26 high: two full, one half full, one broken and empty, linked by pipes. */
    private static void tanks(Cell c, int level) {
        int t = 0;
        for (int cu : new int[]{26, 70}) {
            for (int cz : new int[]{-145, -115}) {
                int dw = (int) Math.round(c.u - cu), dz = c.z - cz, m = Math.max(Math.abs(dw), Math.abs(dz));
                if (m <= 7) {
                    c.set(level, 0, polished());
                    if (dz == -7 && dw == 0) { for (int k = 1; k <= 3; k++) { c.set(level, k, pillarBlock()); } c.set(level, 4, glow()); }
                    if (m <= 6) {
                        int fill = t <= 1 ? 25 : t == 2 ? 12 : 0;
                        boolean corner = Math.abs(dw) == 6 && Math.abs(dz) == 6;
                        for (int k = 1; k <= 25; k++) {
                            if (m == 6) {
                                if (corner) { c.set(level, k, pillarBlock()); }
                                else if (!(t == 3 && hash(c.x, k, c.z) % 3 == 0)) { c.set(level, k, Blocks.TINTED_GLASS); }
                            } else if (k <= fill) { c.set(level, k, ModBlocks.SMART_WATER.get()); }
                        }
                        c.set(level, 26, polished());
                        if (m <= 1) { c.set(level, 27, pipe()); }
                    }
                    return;
                }
                t++;
            }
        }
        // Pipes between the tanks, high up.
        boolean alongZ = (Math.abs(c.u - 26) < 0.5 || Math.abs(c.u - 70) < 0.5) && c.z > -138 && c.z < -122;
        boolean acrossU = c.z == -130 && c.u > 33 && c.u < 63;
        if (alongZ || acrossU) { c.set(level, 22, pipe()); }
    }

    /** 11: a grid of workshop cells with work stations, roofed by a mezzanine reached by a stair. */
    private static void workshops(Cell c, int level, int s) {
        if (c.wi < 57 || c.wi > 92) { return; }
        boolean stairs = c.wi >= 58 && c.wi <= 59 && c.z >= s + 3 && c.z <= s + 13;
        if (stairs) { c.set(level, c.z - (s + 3), stair(Direction.SOUTH)); return; }
        int zl = Math.floorMod(c.z - (s + 2), 13), ul = Math.floorMod(c.wi - 57, 12);
        if (zl == 0 || ul == 0) {
            for (int k = 0; k <= 9; k++) {
                boolean door = k < 4 && (zl == 0 && ul >= 5 && ul <= 7 || ul == 0 && zl >= 5 && zl <= 7);
                if (!door) { c.set(level, k, c.wall(level, k, ul == 0)); }
            }
        } else if (ul == 2 && hash(Math.floorDiv(c.z - (s + 2), 13), Math.floorDiv(c.wi - 57, 12), 81) % 3 != 0) {
            Block station = zl == 3 ? Blocks.CRAFTING_TABLE : zl == 5 ? Blocks.FURNACE : zl == 7 ? Blocks.ANVIL
                    : zl == 9 ? Blocks.SMITHING_TABLE : null;
            if (station != null) { c.set(level, 0, station); }
        }
        c.set(level, 10, polished());
    }

    /** 12: giant guardians held up by chains for repair (one incomplete) under a maintenance walkway. */
    private static void repair(Cell c, int level, int s, int e) {
        int dw = (int) Math.round(c.u - 22);
        for (int i = 0; i < 3; i++) {
            int dz = c.z - (-70 + 30 * i);
            if (Math.abs(dw) > 5 || Math.abs(dz) > 5) { continue; }
            boolean complete = i != 1;
            for (int k = 0; k <= 25; k++) { Block block = guardian(dw, dz, k, complete); if (block != null) { c.set(level, k, block); } }
            if (dw == 0 && Math.abs(dz) == 3) { for (int k = 21; k < HALL; k++) { c.set(level, k, Blocks.CHAIN); } }
            return;
        }
        if (c.wi >= 32 && c.wi <= 34 && c.z >= s + 2) {
            c.set(level, 28, polished());
            if (c.wi == 33 && Math.floorMod(c.z, 12) == 0) { for (int k = 29; k < HALL; k++) { c.set(level, k, Blocks.CHAIN); } }
        }
    }

    /** 13: the sector's distribution core: a glass column of Smart water with ring walkways, four condensers, conduits. */
    private static void core(Cell c, int level) {
        double m = Math.hypot(c.u - MIDDLE, c.z - 60);
        if (m <= 10.5) {
            if (m <= 8.5) { c.set(level, 0, polished()); c.set(level, 1, polished()); }
            for (int k = 2; k <= 33; k++) {
                if (m <= 5.5) { c.set(level, k, ModBlocks.SMART_WATER.get()); }
                else if (m <= 6.5) { c.set(level, k, Blocks.TINTED_GLASS); }
            }
            if (m <= 7.5) { c.set(level, 34, polished()); c.set(level, 35, polished()); }
            if (m <= 2) { for (int k = 36; k < HALL; k++) { c.set(level, k, pipe()); } }
            if (m > 6.5) {
                for (int ring : new int[]{12, 24}) {
                    c.set(level, ring, polished());
                    if (m > 9.5) { c.set(level, ring + 1, slab()); }
                }
            }
            return;
        }
        for (int cu : new int[]{20, 76}) {
            for (int cz : new int[]{28, 92}) {
                int dw = (int) Math.round(c.u - cu), dz = c.z - cz;
                if (Math.abs(dw) > 2 || Math.abs(dz) > 2) { continue; }
                for (int k = 0; k <= 17; k++) { Block block = station(dw, dz, k); if (block != null) { c.set(level, k, block); } }
                return;
            }
        }
        // Thick conduits along the floor between the core and the condensers, with crossings.
        boolean main = c.cw <= 1.5 && c.z >= 20 && c.z <= 100 && Math.floorMod(c.z, 12) >= 3;
        boolean branch = (Math.abs(c.z - 28) <= 1 || Math.abs(c.z - 92) <= 1) && c.u > 22.5 && c.u < 73.5 && Math.floorMod(c.wi, 12) >= 3;
        if (main || branch) {
            boolean centre = main ? c.cw < 0.5 : c.z == 28 || c.z == 92;
            for (int k = 0; k <= 2; k++) { c.set(level, k, k == 2 && centre ? pipe() : polished()); }
        }
    }

    /** 14: waste treatment, flooded two blocks deep with Darkgocum, crossed by walkways; dim, its ceiling lights dead. */
    private static void waste(Cell c, int level, int s, int e) {
        c.set(level, HALL, c.wall(level, HALL, true));
        if (c.wi < 58 || c.wi > 91 || c.z < s + 2) { return; }
        boolean rim = c.wi <= 59 || c.wi >= 90 || c.z <= s + 3 || c.z >= e - 3;
        boolean walkway = Math.floorMod(c.z - s, 18) < 3 || Math.abs(c.u - 74) < 1.5;
        if (rim || walkway) { c.set(level, 0, polished()); return; }
        c.set(level, -1, ModBlocks.DARKGOCUM.get());
        c.set(level, 0, ModBlocks.DARKGOCUM.get());
        int h = hash(c.x >> 2, c.z >> 2, 67);
        if (h % 9 == 0 && Math.floorMod(c.x, 4) == 2 && Math.floorMod(c.z, 4) == 2) {
            for (int k = 39 - (h >> 5) % 12; k < HALL; k++) { c.set(level, k, pipe()); }
        }
    }

    /** 15: the sealed emergency chamber: supply racks, bunks, records, and a secret room behind a crumbling block. */
    private static void emergency(Cell c, int level, int s, int e) {
        int z = c.z;
        boolean secret = c.wi >= 4 && c.wi <= 13 && z >= e - 14 && z <= e - 3;
        if (secret) {
            boolean wall = c.wi >= 12 || z <= e - 13;
            if (wall) {
                for (int k = 0; k <= 7; k++) {
                    boolean crumbling = k <= 1 && z == e - 8 && c.wi == 12;
                    c.set(level, k, crumbling ? broken() : c.wall(level, k, c.wi >= 12));
                }
            } else if (c.wi == 7 && z == e - 8) { c.set(level, 0, Blocks.LECTERN); }
            c.set(level, 8, polished());
            if (c.wi == 8 && z == e - 8) { c.set(level, 7, glow()); }
            return;
        }
        if (c.wi >= 4 && c.wi <= 6 && z >= s + 3) {
            c.set(level, 2, polished()); c.set(level, 5, polished());
            if (hash(c.x, z, 91) % 3 == 0) { c.set(level, 0, metal()); }
            if (hash(c.x, z, 92) % 3 == 0) { c.set(level, 3, bricks()); }
            return;
        }
        if (c.wi >= 14 && c.wi <= 16 && Math.floorMod(z, 5) != 0 && z >= s + 3) { c.set(level, 0, slab()); c.set(level, 3, slab()); return; }
        if (c.wi >= 14 && c.wi <= 16 && z >= s + 3) { for (int k = 0; k <= 3; k++) { c.set(level, k, pillarBlock()); } return; }
        if (c.wi == 30 && z == (s + e) / 2) { c.set(level, 0, Blocks.LECTERN); }
    }

    // ---------------------------------------------------------------- links between the halls, and the outside

    /** The loading bay's lift shaft through the middle floor (world-aligned), up into customs. */
    private static boolean inLift(int x, int z) { return x >= 712 && x <= 722 && z >= -236 && z <= -226; }
    /** Distance (1 at the edge) from the middle of the auxiliary hangar's caved-in floor; the edge is ragged. */
    private static double hole(int x, int z) {
        double r = Math.hypot((x - 686) / 10.0, (z - 110) / 14.0);
        return r / (1 - (hash(x >> 1, z >> 1, 61) % 100) / 400.0);
    }

    private static void shafts(Cell c) {
        int x = c.x, z = c.z, up = UPPER_BOTTOM, low = LOWER_BOTTOM;
        // Lift shaft: an open well with four corner posts and a frame, a platform below, a ladder up its west side.
        if (inLift(x, z)) {
            for (int k = -6; k <= -1; k++) { c.air(up, k); }
            boolean corner = (x == 712 || x == 722) && (z == -236 || z == -226);
            boolean edge = x == 712 || x == 722 || z == -236 || z == -226;
            if (corner) { for (int dy = low; dy <= up + 8; dy++) { c.set(0, dy, pillarBlock()); } }
            if (edge) { c.set(up, 9, polished()); }
            c.set(low, 0, x == 717 && z == -231 ? glow() : polished());
        }
        ladder(c, 710, -231, Direction.EAST);
        // Caved-in floor of the auxiliary hangar, its rubble heaped below, and a ladder at its edge.
        double r = hole(x, z);
        if (r < 1) {
            for (int k = -6; k <= -1; k++) { c.air(up, k); }
            int heap = (int) (3 * (1 - r)) + hash(x, z, 62) % 2;
            for (int k = -1; k <= heap; k++) { c.set(low, k, hash(x, z, k + 60) % 3 == 0 ? broken() : bricks()); }
        }
        ladder(c, 686, 94, Direction.SOUTH);
    }

    /** A ladder from the lower hall's floor up to the upper hall's floor, on a pillar at (px, pz). */
    private static void ladder(Cell c, int px, int pz, Direction facing) {
        boolean pillar = c.x == px && c.z == pz, rungs = c.x == px + facing.getStepX() && c.z == pz + facing.getStepZ();
        if (!pillar && !rungs) { return; }
        for (int dy = LOWER_BOTTOM; dy <= UPPER_BOTTOM - 1; dy++) {
            c.set(0, dy, pillar ? pillarBlock().defaultBlockState() : Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing));
        }
    }

    /**
     * The grand stair from the arena's bridge, which reaches the deck at the inner wall, down into the Great Hangar:
     * seven blocks wide, one block down for every block outwards, through an opening in the deck, with low rails.
     */
    private static void arenaStair(Cell c) {
        int x = c.x, z = c.z;
        if (Math.abs(z) > 4 || x < 676 || x > 713) { return; }
        int step = 108 - (x - 676);   // the bridge's end is flush with the deck at y 108 (above the centre's)
        if (Math.abs(z) == 4) {
            put(c.blocks, c.wx, step, c.wz, polished()); put(c.blocks, c.wx, step + 1, c.wz, polished());
            return;
        }
        for (int y = step + 1; y <= c.base + 5; y++) { clear(c.blocks, c.wx, y, c.wz); }
        putState(c.blocks, c.wx, step, c.wz, stair(Direction.WEST));
        put(c.blocks, c.wx, step - 1, c.wz, polished());
    }

    /** The hangar's gate to the sky: a 36x29 opening in the outer wall, framed in light on the outside. */
    private static void skyGate(Map<BlockPos, BlockState> blocks, int wx, int wz, int z, int base, int toOuter) {
        if (z < -49 || z > -12) { return; }
        for (int k = 7; k <= 37; k++) {
            boolean inside = z >= -48 && z <= -13 && k >= 8 && k <= 36;
            int y = base + UPPER_BOTTOM + k;
            if (inside) { clear(blocks, wx, y, wz); }
            else if (toOuter == 0) { put(blocks, wx, y, wz, pipe()); }
        }
    }
}

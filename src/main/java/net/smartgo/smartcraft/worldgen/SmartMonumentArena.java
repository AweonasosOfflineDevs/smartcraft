package net.smartgo.smartcraft.worldgen;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * The central platform of the Smart Monument as an ancient, half-ruined combat arena (radius 72, deck at
 * PLATFORM_Y). Five concentric zones, from the centre out:
 *
 * core 0..7         flush summoning mark: carved red symbol, four cardinal energy points, a half-slab curb
 * main arena 8..37  open, flat floor of annular tiles with dark joints, an energy ring around the core,
 *                   four radial lines toward the bridges and a few glowing cracks (no holes, no obstacles)
 * belt 38..49       energy ring that closes the arena, then a ceremonial band of glowing plates
 * outer 50..64      rubble, broken pavement and eight small ruins (arches, obelisks, broken pillars) as cover
 * perimeter 65..72  step, bench and a 2-3 block parapet with merlons and small pillars, gate towers by each
 *                   bridge, and eight buttresses with light conduits, great resonators and banners outside
 *
 * Nothing stands in the centre: it belongs to the boss and to the Smart Cube floating above.
 */
final class SmartMonumentArena {
    private SmartMonumentArena() {}

    static final int CORE = 8, BELT_IN = 41, BELT_OUT = 49, PERIMETER = 65;
    /** Energy rings: radius of the 1-block light line (carved stone either side), resonator spacing and offset (degrees). */
    private static final double[][] RINGS = {{10, 45, 22.5}, {39, 22.5, 11.25}, {63, 15, 7.5}};
    private static final int RUINS = 8;
    private static final int[][] RUIN = centres(56, 22.5), BUTTRESS = centres(74, 22.5), PLATES = plates();
    private static final Map<Long, Integer> CRACKS = cracks();

    private static int[][] centres(double radius, double offset) {
        int[][] result = new int[RUINS][];
        for (int k = 0; k < RUINS; k++) {
            double a = Math.toRadians(offset + 45 * k);
            result[k] = new int[]{(int) Math.round(Math.cos(a) * radius), (int) Math.round(Math.sin(a) * radius)};
        }
        return result;
    }
    /** Sixteen glowing plates on the ceremonial belt, every 22.5 degrees (on the radial lines too). */
    private static int[][] plates() {
        int[][] result = new int[16][];
        for (int j = 0; j < 16; j++) {
            double a = Math.toRadians(22.5 * j);
            result[j] = new int[]{(int) Math.round(Math.cos(a) * 44.5), (int) Math.round(Math.sin(a) * 44.5)};
        }
        return result;
    }
    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    /** Fixed, irregular cracks across the floor: 0 broken pavement, 1 fractured stone, 2 glowing. Surface only. */
    private static Map<Long, Integer> cracks() {
        Random random = new Random(0xA7E4AL);
        Map<Long, Integer> result = new HashMap<>();
        for (int i = 0; i < 14; i++) {
            double angle = random.nextDouble() * Math.PI * 2, radius = 14 + random.nextDouble() * 46;
            double px = Math.cos(angle) * radius, pz = Math.sin(angle) * radius;
            double heading = random.nextDouble() * Math.PI * 2;
            int length = 8 + random.nextInt(14);
            for (int s = 0; s < length; s++) {
                int cx = (int) Math.round(px), cz = (int) Math.round(pz);
                double r = Math.hypot(cx, cz);
                if (r < CORE + 3 || r > PERIMETER - 2) { break; }
                result.put(key(cx, cz), random.nextInt(4) == 0 ? 2 : 1);
                if (random.nextInt(3) == 0) { result.putIfAbsent(key(cx + 1, cz), 0); }
                if (random.nextInt(3) == 0) { result.putIfAbsent(key(cx, cz + 1), 0); }
                if (random.nextInt(3) == 0) { result.putIfAbsent(key(cx - 1, cz), 0); }
                if (random.nextInt(3) == 0) { result.putIfAbsent(key(cx, cz - 1), 0); }
                heading += (random.nextDouble() - 0.5) * 1.2;
                px += Math.cos(heading); pz += Math.sin(heading);
            }
        }
        return result;
    }

    private static void set(Map<BlockPos, BlockState> blocks, int wx, int dy, int wz, Block block) { put(blocks, wx, PLATFORM_Y + dy, wz, block); }
    private static void set(Map<BlockPos, BlockState> blocks, int wx, int dy, int wz, BlockState state) { putState(blocks, wx, PLATFORM_Y + dy, wz, state); }
    private static Block slab() { return ModBlocks.SMART_POLISHED_STONE_SLAB.get(); }
    private static Block broken() { return ModBlocks.SMART_BROKEN_PAVEMENT.get(); }
    private static Direction outward(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST) : (z > 0 ? Direction.SOUTH : Direction.NORTH);
    }
    private static double degrees(int x, int z) { return (Math.toDegrees(Math.atan2(z, x)) + 360) % 360; }

    static void column(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double radius, boolean preview) {
        if (radius <= PLATFORM) {
            body(blocks, wx, wz, x, z, radius);
            Block surface = surface(x, z, radius);
            Integer crack = CRACKS.get(key(x, z));
            if (crack != null && surface != glow()) {
                surface = crack == 2 ? pipe() : crack == 1 ? ModBlocks.SMART_FRACTURED_STONE.get() : broken();
            }
            set(blocks, wx, 0, wz, surface);
            int n = Math.min(Math.abs(x), Math.abs(z));
            if (radius >= CORE - 1 && radius < CORE && n > 1) { set(blocks, wx, 1, wz, slab()); }   // the core's half-block curb
            perimeter(blocks, wx, wz, x, z, radius);
            rubble(blocks, wx, wz, x, z, radius);
        }
        for (int k = 0; k < RUINS; k++) { buttress(blocks, wx, wz, x, z, radius, k, preview); }
        for (int k = 0; k < RUINS; k++) { ruin(blocks, wx, wz, x, z, k, preview); }
    }

    /** The platform's body: a bowl under the arena, a thicker skirt at the rim with a dashed light strip outside. */
    private static void body(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double radius) {
        double q = radius / PLATFORM;
        boolean skirt = radius >= PLATFORM - 3, face = radius >= PLATFORM - 1.5;
        int bottom = skirt ? -14 : -8 - (int) Math.round(36 * (1 - q * q));
        boolean strip = Math.floorMod((int) Math.floor(Math.atan2(z, x) * PLATFORM), 12) < 9;
        for (int dy = bottom; dy < 0; dy++) {
            Block block;
            if (face && dy >= -7 && dy <= -5) { block = strip ? pipe() : polished(); }
            else if (face && (dy == -1 || dy == bottom)) { block = polished(); }
            else { block = masonry(wx, dy, wz); }
            set(blocks, wx, dy, wz, block);
        }
        // The column of light hanging under the core.
        if (radius <= 7) {
            for (int i = 1; i <= 90; i++) {
                if (radius > 7 * (1 - i / 90.0)) { continue; }
                set(blocks, wx, bottom - i, wz, radius < 1 ? glow() : pillarBlock());
            }
        }
    }

    /** The floor block (deck level 0) of one column. */
    private static Block surface(int x, int z, double r) {
        int ax = Math.abs(x), az = Math.abs(z), c = Math.max(ax, az), n = Math.min(ax, az);
        boolean radial = n == 0;
        if (r < CORE) {
            // Summoning mark: red diamond around a red square, a resonator in the very centre and four cardinal points.
            if (c == 0 || radial && c == 6) { return glow(); }
            if (r >= CORE - 1) { return polished(); }
            if (ax + az == 5 || c == 2) { return pipe(); }
            if (c <= 1) { return polished(); }
            return ax + az < 5 ? joint() : bricks();
        }
        double theta = degrees(x, z);
        for (int i = 0; i < RINGS.length; i++) {
            double d = r - RINGS[i][0];
            if (d >= -0.5 && d < 0.5) {
                if (radial) { return glow(); }   // where the radial lines cross the rings
                double spacing = RINGS[i][1], from = (theta - RINGS[i][2]) / spacing;
                double off = Math.abs(from - Math.round(from)) * Math.toRadians(spacing) * r;
                if (off < 0.5) { return glow(); }
                // Small breaks where the structure has decayed.
                if (hash((int) Math.floor(Math.toRadians(theta) * r / 3), i, 13) % 9 == 0) { return broken(); }
                return pipe();
            }
            if (d >= -1.5 && d < 1.5) { return radial ? pipe() : polished(); }
        }
        // The ceremonial plates.
        if (r >= BELT_IN - 1 && r < BELT_OUT) {
            for (int[] plate : PLATES) {
                int m = Math.max(Math.abs(x - plate[0]), Math.abs(z - plate[1]));
                if (m == 0) { return glow(); }
                if (m == 1) { return radial ? pipe() : joint(); }
                if (m == 2) { return pipe(); }
            }
        }
        if (radial && r < PLATFORM - 2.5) { return pipe(); }   // four radial lines toward the bridges
        if (r < 37.5) {
            // Main arena: courses of annular tiles, dark joints between them, laid as a checkerboard.
            double t = r - 11.5;
            int course = (int) (t / 5);
            if (t - course * 5 < 1) { return joint(); }
            double size = course < 3 ? 22.5 : 11.25, s = theta / size;
            int sector = (int) Math.floor(s);
            if (Math.min(s - sector, sector + 1 - s) * Math.toRadians(size) * r < 0.5) { return joint(); }
            if ((course + sector) % 2 == 0) { return hash(x, z, 5) % 15 == 0 ? broken() : pavement(); }
            return bricks();
        }
        if (r < BELT_OUT) {
            // Ceremonial belt: dark borders and a dashed light line through carved bricks.
            if (r < BELT_IN + 0.5 || r >= 47.5 && r < 48.5) { return joint(); }
            if (r >= 48.5) { return polished(); }
            if (r >= 44 && r < 45 && Math.floorMod((int) Math.floor(Math.toRadians(theta) * r), 8) < 3) { return pipe(); }
            return bricks();
        }
        if (r < 61.5) {
            // Outer zone: worn pavement in patches.
            if (hash(Math.floorDiv(x, 3), Math.floorDiv(z, 3), 77) % 5 < 2 || hash(x, z, 79) % 9 == 0) { return broken(); }
            return pavement();
        }
        return polished();
    }

    /** Step, bench and parapet with merlons and small pillars; gate towers flank the four bridges. */
    private static void perimeter(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double r) {
        int c = Math.max(Math.abs(x), Math.abs(z)), n = Math.min(Math.abs(x), Math.abs(z));
        int across = n - ARM_HALF;
        if (across >= 1 && across <= 3 && c >= 64 && c <= 69) {
            // Gate tower: a light conduit facing the entrance and a great resonator on top.
            for (int dy = 1; dy <= 6; dy++) {
                set(blocks, wx, dy, wz, across == 1 && c >= 65 && c <= 68 && dy >= 2 && dy <= 5 ? pipe()
                        : (across == 1 || across == 3) && (c == 64 || c == 69) ? pillarBlock() : bricks());
            }
            set(blocks, wx, 7, wz, polished());
            if (across == 2 && c == 66) { set(blocks, wx, 8, wz, glow()); set(blocks, wx, 9, wz, glow()); }
            return;
        }
        if (r < 66.5 || n <= ARM_HALF) { return; }   // the bridges' entrances stay open and flush
        if (r < 68) { set(blocks, wx, 1, wz, slab()); return; }
        if (r < 69.5) {
            set(blocks, wx, 1, wz, ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, outward(x, z)));
            return;
        }
        int arc = (int) Math.floor(Math.toRadians(degrees(x, z)) * 70);
        if (Math.floorMod(arc, 18) == 0) {
            for (int dy = 1; dy <= 4; dy++) { set(blocks, wx, dy, wz, pillarBlock()); }
            set(blocks, wx, 5, wz, slab());
            return;
        }
        set(blocks, wx, 1, wz, bricks());
        if (Math.floorMod(arc, 6) < 3) { set(blocks, wx, 2, wz, bricks()); set(blocks, wx, 3, wz, polished()); }
        else { set(blocks, wx, 2, wz, polished()); }
    }

    /** Low heaps of fallen masonry in the outer zone, clear of the bridges, the ruins and the lines. */
    private static void rubble(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double r) {
        if (r < BELT_OUT + 1 || r >= 61) { return; }
        if (Math.min(Math.abs(x), Math.abs(z)) <= ARM_HALF + 3) { return; }
        for (int[] ruin : RUIN) { if (Math.max(Math.abs(x - ruin[0]), Math.abs(z - ruin[1])) <= 6) { return; } }
        int cx = Math.floorDiv(x, 3), cz = Math.floorDiv(z, 3);
        if (hash(cx, cz, 91) % 9 != 0) { return; }
        boolean middle = Math.floorMod(x, 3) == 1 && Math.floorMod(z, 3) == 1;
        if (middle) {
            set(blocks, wx, 1, wz, bricks());
            if (hash(cx, cz, 92) % 2 == 0) { set(blocks, wx, 2, wz, ModBlocks.SMART_ANCIENT_SLAB.get()); }
        } else if (hash(x, z, 93) % 3 == 0) {
            set(blocks, wx, 1, wz, ModBlocks.SMART_ANCIENT_SLAB.get());
        }
    }

    /** Eight buttresses outside the rim: a corbelled mass with a light conduit, a great resonator and two banners. */
    private static void buttress(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, double r, int k, boolean preview) {
        int[] b = BUTTRESS[k];
        int dx = x - b[0], dz = z - b[1];
        Direction out = outward(b[0], b[1]);
        boolean alongX = out.getAxis() == Direction.Axis.X;
        int depth = alongX ? dx * out.getStepX() : dz * out.getStepZ(), side = alongX ? dz : dx;
        if (depth == 3 && Math.abs(side) == 1) {
            if (!preview) {
                Block banner = k % 2 == 0 ? Blocks.RED_WALL_BANNER : Blocks.BLACK_WALL_BANNER;
                set(blocks, wx, 3, wz, banner.defaultBlockState().setValue(WallBannerBlock.FACING, out));
            }
            return;
        }
        if (Math.abs(dx) > 2 || Math.abs(dz) > 2 || r <= 68) { return; }
        double t = r - 68;
        int top = 5, bottom = -30 + (int) Math.round(t * 2.2);
        boolean centre = side == 0, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
        for (int dy = bottom; dy <= top; dy++) {
            Block block;
            if (dy == top || dy == bottom) { block = polished(); }
            else if (centre && depth == 2 && dy >= bottom + 2) { block = pipe(); }
            else if (corner) { block = pillarBlock(); }
            else { block = bricks(); }
            set(blocks, wx, dy, wz, block);
        }
        if (dx == 0 && dz == 0) { set(blocks, wx, top + 1, wz, glow()); set(blocks, wx, top + 2, wz, glow()); }
        else if (corner && depth > 0) { set(blocks, wx, top + 1, wz, polished()); }
    }

    /**
     * Eight small ruins around the arena, alternating ceremonial arches, obelisks and broken pillars,
     * symmetric in design but each worn in its own way.
     */
    private static void ruin(Map<BlockPos, BlockState> blocks, int wx, int wz, int x, int z, int k, boolean preview) {
        int[] centre = RUIN[k];
        int lx = x - centre[0], lz = z - centre[1];
        if (Math.abs(lx) > 5 || Math.abs(lz) > 5) { return; }
        Direction out = outward(centre[0], centre[1]);
        boolean alongX = out.getAxis() == Direction.Axis.X;
        // u runs along the ring (tangent), v outward (radial).
        int u = alongX ? lz : lx, v = alongX ? lx * out.getStepX() : lz * out.getStepZ();
        switch (k % 4) {
            case 0 -> arch(blocks, wx, wz, u, v, k, out, preview);
            case 2 -> brokenPillar(blocks, wx, wz, u, v, k, preview);
            default -> obelisk(blocks, wx, wz, u, v, k, out, preview);
        }
    }

    private static void arch(Map<BlockPos, BlockState> blocks, int wx, int wz, int u, int v, int k, Direction out, boolean preview) {
        int au = Math.abs(u), av = Math.abs(v), height = 10;
        boolean damaged = k == 4;
        boolean pillar = (au == 2 || au == 3) && av <= 1, opening = au <= 1 && av <= 1;
        boolean lintel = au <= 3 && av <= 1 && !(damaged && u >= 1);
        int pillarTop = damaged && u > 0 ? height - 5 + hash(u, v, 11) % 3 : height - 3;
        if (pillar) { set(blocks, wx, 1, wz, polished()); }
        else if (opening) { set(blocks, wx, 1, wz, slab()); }
        else if (au == 4 && av <= 1 || (au == 2 || au == 3) && av == 2) { set(blocks, wx, 1, wz, slab()); }   // stepped plinth
        if (pillar) {
            for (int dy = 2; dy <= pillarTop; dy++) {
                Block block;
                if (au == 3 && av == 1) { block = pillarBlock(); }
                else if (au == 2 && v == 0) { block = pipe(); }               // conduit on the inner faces
                else if (au == 3 && v == 0 && dy == height / 2) { block = glow(); }
                else { block = bricks(); }
                set(blocks, wx, dy, wz, block);
            }
        }
        if (lintel) {
            set(blocks, wx, height - 2, wz, polished());
            set(blocks, wx, height - 1, wz, u == 0 && av == 1 ? glow() : bricks());
            set(blocks, wx, height, wz, polished());
            if (au == 3) { set(blocks, wx, height + 1, wz, polished()); }
            if (au == 1 && v == 0 && !preview) {
                set(blocks, wx, height - 3, wz, Blocks.CHAIN.defaultBlockState());
                set(blocks, wx, height - 4, wz, Blocks.CHAIN.defaultBlockState());
            }
        }
        // Banners hang from the lintel on both sides.
        if (u == 0 && av == 2 && !preview) {
            Block banner = Blocks.RED_WALL_BANNER;
            set(blocks, wx, height - 1, wz, banner.defaultBlockState().setValue(WallBannerBlock.FACING, v > 0 ? out : out.getOpposite()));
        }
        // The fallen half of the damaged arch lies at its foot.
        if (damaged && u >= 2 && u <= 5 && v >= 2 && v <= 4 && hash(u, v, k) % 3 != 0) {
            set(blocks, wx, 1, wz, hash(u, v, k + 1) % 2 == 0 ? bricks() : ModBlocks.SMART_ANCIENT_SLAB.get());
        }
    }

    private static void obelisk(Map<BlockPos, BlockState> blocks, int wx, int wz, int u, int v, int k, Direction out, boolean preview) {
        int au = Math.abs(u), av = Math.abs(v), m = Math.max(au, av), n = Math.min(au, av);
        boolean broken = k == 3;
        int height = k == 5 ? 11 : 12;
        if (m <= 2) {
            set(blocks, wx, 1, wz, polished());
            set(blocks, wx, 2, wz, m == 2 ? slab() : bricks());
        }
        if (m <= 1) {
            set(blocks, wx, 3, wz, polished());
            int top = broken ? height - 5 - hash(u, v, k) % 3 : height - 3;
            for (int dy = 4; dy <= top; dy++) {
                Block block;
                if (au == 1 && av == 1) { block = pillarBlock(); }
                else if (m == 1) { block = dy == top && !broken ? glow() : pipe(); }   // conduits up each face
                else { block = bricks(); }
                set(blocks, wx, dy, wz, block);
            }
        }
        if (!broken) {
            if (m <= 2) { set(blocks, wx, height - 2, wz, m == 2 ? slab() : polished()); }
            if (m == 0) { set(blocks, wx, height - 1, wz, pillarBlock()); set(blocks, wx, height, wz, glow()); }
            if (au == 2 && av == 2 && !preview) {   // chains from the corners of the cap
                set(blocks, wx, height - 3, wz, Blocks.CHAIN.defaultBlockState());
                set(blocks, wx, height - 4, wz, Blocks.CHAIN.defaultBlockState());
            }
        } else if (u >= 3 && u <= 4 && v >= -4 && v <= -1 && hash(u, v, 21) % 4 != 0) {
            // Its fallen top lies beside it, pointing at the arena.
            set(blocks, wx, 1, wz, ModBlocks.SMART_PILLAR.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, out.getAxis()));
        }
    }

    private static void brokenPillar(Map<BlockPos, BlockState> blocks, int wx, int wz, int u, int v, int k, boolean preview) {
        int au = Math.abs(u), av = Math.abs(v), m = Math.max(au, av);
        int base = k == 2 ? 9 : 6;
        if (m <= 2) {
            set(blocks, wx, 1, wz, polished());
            set(blocks, wx, 2, wz, m == 2 ? slab() : bricks());
        }
        if (m <= 1) {
            int top = base - hash(u, v, k * 7) % 4;
            for (int dy = 3; dy <= top; dy++) {
                Block block;
                if (u == 0 && v == -1) { block = pipe(); }                    // conduit facing the arena
                else if (u == 0 && v == 1 && dy == 5) { block = glow(); }
                else { block = pillarBlock(); }
                set(blocks, wx, dy, wz, block);
            }
        }
        if (k == 2 && au == 2 && v == 0) {
            set(blocks, wx, base - 3, wz, polished());   // corbels with hanging chains
            if (!preview) {
                set(blocks, wx, base - 4, wz, Blocks.CHAIN.defaultBlockState());
                set(blocks, wx, base - 5, wz, Blocks.CHAIN.defaultBlockState());
            }
        }
        if (k != 2 && m >= 3 && m <= 4 && hash(u, v, 31) % 3 == 0) {
            set(blocks, wx, 1, wz, hash(u, v, 32) % 2 == 0 ? bricks() : ModBlocks.SMART_ANCIENT_SLAB.get());
        }
    }
}

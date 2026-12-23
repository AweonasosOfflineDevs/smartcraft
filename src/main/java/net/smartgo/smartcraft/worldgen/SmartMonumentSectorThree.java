package net.smartgo.smartcraft.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import net.smartgo.smartcraft.block.custom.SmartCellDoorBlock;
import net.smartgo.smartcraft.block.custom.SmartLockBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector III, the Prison (docs/sector-3-prision.md), from version 17 on: the band south of the arena, between the second
 * tower (67.5 degrees) and the third (112.5), where the southern ramp arrives.
 *
 * Here the band's two tall halls are gone: it is filled in and carved again into many low floors. From east to west (x):
 * 194..239 entrance | 144..191 guards | 62..141 yard | -60..59 the Pit | -142..-63 isolation | -192..-145 cellars |
 * -240..-195 exit. The Pit has nine tiers of cells, nine blocks apart ({@link #TIER}), around a shaft with a watchtower;
 * under it, inside the keel, lies the maximum security cell.
 *
 * Two great grates close the shaft after its fourth and seventh tiers, and two stairs under a third lead to the last
 * cell. They are "powered" cells that {@link net.smartgo.smartcraft.dimension.SmartPrison} takes away lock by lock.
 * Circuits: 0 the upper grate, 1 the lower grate and the doors of isolation, 2 nothing by itself, 3 the last cell.
 */
public final class SmartMonumentSectorThree {
    private SmartMonumentSectorThree() {}

    /** First free layer of each tier of the Pit. */
    static final int[] TIER = {-34, -43, -52, -61, -70, -79, -88, -97, -106};
    static final int LAST_CELL = -134, FINAL = 3;
    private static final int PIT_TOP = -13, SHAFT_X0 = -44, SHAFT_X1 = 43, SHAFT_Z0 = 690, SHAFT_Z1 = 749, LINE = 720, WING_LINE = 700;

    /** A room: its floor space, its first free layer and how high it is; {@code style} picks the paving. */
    private record Room(int x0, int x1, int z0, int z1, int y, int high, int style) {}
    private static final Room[] ROOMS = {
            // Entrance, level with the second tower
            new Room(194, 239, 652, 739, 1, 25, 0), new Room(194, 239, 652, 739, -22, 20, 1), new Room(194, 239, 652, 739, -45, 20, 0),
            // Guards
            new Room(144, 191, 652, 739, 1, 15, 0), new Room(144, 191, 652, 739, -14, 12, 1), new Room(144, 191, 652, 739, -32, 15, 2), new Room(144, 191, 652, 739, -45, 10, 2),
            // Yard, canteen, workshops
            new Room(62, 141, 676, 763, -20, 24, 3), new Room(62, 141, 676, 763, -38, 15, 1), new Room(62, 141, 676, 763, -56, 15, 0),
            // Infirmary, isolation, the pits under it
            new Room(-142, -63, 676, 763, -52, 22, 1), new Room(-142, -63, 676, 763, -70, 15, 2), new Room(-142, -63, 676, 763, -88, 15, 2), new Room(-142, -63, 676, 763, -106, 15, 2),
            // Cellars
            new Room(-192, -145, 652, 739, -70, 18, 2), new Room(-192, -145, 652, 739, -88, 15, 1), new Room(-192, -145, 652, 739, -106, 15, 0),
            new Room(-192, -145, 652, 739, -120, 10, 2), new Room(-192, -145, 652, 739, -134, 10, 2),
            // Exit, level with the third tower
            new Room(-240, -195, 652, 739, -88, 40, 0), new Room(-240, -195, 652, 739, -112, 20, 1), new Room(-240, -195, 652, 739, -134, 19, 0)};

    /** The lowest floor whose room (or its walls) takes in this column: some are dug into the keel. */
    static int lowest(int x, int z) {
        int low = x >= -61 && x <= 60 && z >= 676 && z <= 763 ? TIER[8] - 2 : 0;
        if (x >= -46 && x <= 45 && z >= 694 && z <= 745) { low = LAST_CELL - 2; }
        for (Room r : ROOMS) { if (x >= r.x0 - 1 && x <= r.x1 + 1 && z >= r.z0 - 1 && z <= r.z1 + 1) { low = Math.min(low, r.y - 2); } }
        return low;
    }
    static boolean contains(int x, int z) { return z > 0 && x >= -240 && x <= 239; }
    public static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), minZ = chunk.getMinBlockZ() - CENTER.getZ();
        return minX + 15 >= -312 && minX <= 311 && minZ + 15 >= 616 && minZ <= RADIUS + 8;
    }

    /** Where lock {@code index} is, in the world. */
    public static BlockPos lock(int index) { return CENTER.offset(index == 2 ? 4 : 0, TIER[index == 0 ? 3 : index == 1 ? 6 : 8] + 1, index == 2 ? 700 : 689); }
    public static final int LOCKS = 3;
    public static int lockAt(BlockPos pos) {
        for (int i = 0; i < LOCKS; i++) { if (lock(i).equals(pos)) { return i; } }
        return -1;
    }
    /** Where jailer {@code index} stands guard, in the world. */
    public static BlockPos post(int index) {
        return switch (index) { case 0 -> CENTER.offset(100, -20, 726); case 1 -> CENTER.offset(0, TIER[4], 709); default -> CENTER.offset(-102, -88, 720); };
    }
    public static BlockPos middle() { return CENTER.offset(0, TIER[4], LINE); }
    /** What the locks change in a chunk. */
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
        if (c.preview() || !c.touches(-312, 311, 624, RADIUS)) { return; }
        shell(c);
        c.clip(true);
        for (Room room : ROOMS) { if (c.touches(room.x0 - 1, room.x1 + 1, room.z0 - 1, room.z1 + 1)) { carve(c, room); } }
        if (c.touches(-62, 61, 672, 767)) { pit(c); lastCell(c); descent(c); }
        entrance(c); guards(c); yard(c); canteen(c); workshops(c);
        infirmary(c); isolation(c); cellars(c); exit(c);
        links(c); columns(c); runners(c);
        c.clip(false);
        outside(c);
    }

    // ---------------------------------------------------------------- pieces

    private static BlockState bars(Direction.Axis axis) { return ModBlocks.SMART_BARS.get().defaultBlockState().setValue(SmartBarsBlock.AXIS, axis); }
    private static BlockState sealed(Direction.Axis axis) { return ModBlocks.SMART_SEALED_BARS.get().defaultBlockState().setValue(SmartBarsBlock.AXIS, axis); }
    private static final Direction.Axis X = Direction.Axis.X, Y = Direction.Axis.Y, Z = Direction.Axis.Z;
    private static BlockState b(Block block) { return block.defaultBlockState(); }
    private static BlockState planks() { return b(ModBlocks.SMART_CRIMSON_PLANKS.get()); }

    /** The two halls are filled in, from below the lowest floors up to the roof; the slivers beside the towers too. */
    private static void shell(SmartMonumentCanvas c) {
        for (int x = Math.max(c.minX, -312); x <= Math.min(c.maxX, 311); x++) {
            for (int z = Math.max(c.minZ, 624); z <= Math.min(c.maxZ, RADIUS); z++) {
                if (x < -240 || x > 239) { if (z < 696) { continue; } }
                if (!interior(x, z)) { continue; }
                int base = (int) Math.floor(x * 0.16);
                c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
            }
        }
    }
    private static void carve(SmartMonumentCanvas c, Room r) {
        c.paint(r.x0 - 1, r.x1 + 1, r.y - 2, r.y + r.high + 1, r.z0 - 1, r.z1 + 1, (x, y, z) -> {
            boolean side = x < r.x0 || x > r.x1 || z < r.z0 || z > r.z1;
            if (side) { return interior(x, z) ? SmartMonumentCanvas.wall(x, y, z, x < r.x0 || x > r.x1) : null; }
            int k = y - r.y, lx = Math.floorMod(x, 8), lz = Math.floorMod(z, 8);
            if (k == -2) { return b(joint()); }
            if (k == -1) { return paving(x, z, r.style, r.y); }
            if (k < r.high - 1) { return AIR; }
            if (k == r.high - 1) { return lx == 0 ? lz == 4 ? b(glow()) : b(polished()) : AIR; }   // beams
            return b(k == r.high ? bricks() : joint());
        });
        // Every other bay of the long walls: a pilaster with a lamp, and a dado of dark stone.
        for (int z : new int[]{r.z0, r.z1}) {
            for (int x = r.x0 + 4; x < r.x1; x += 8) {
                c.box(x, x, r.y, r.y + r.high - 2, z, z, pillarBlock()); c.set(x, r.y + 5, z, glow());
            }
        }
    }
    private static BlockState paving(int x, int z, int style, int y) {
        int lx = Math.floorMod(x, 8), lz = Math.floorMod(z, 8), h = hash(x, z, y) % 30;
        if (lx == 4 && lz == 4) { return b(glow()); }
        if (h == 0) { return b(ModBlocks.SMART_BROKEN_PAVEMENT.get()); }
        return switch (style) {
            case 1 -> b(lx == 0 || lz == 0 ? joint() : polished());
            case 2 -> b(lx == 0 && lz % 2 == 0 ? joint() : h < 6 ? ModBlocks.SMART_FRACTURED_STONE.get() : bricks());
            case 3 -> b(h < 12 ? ModBlocks.SMART_CRUST.get() : pavement());
            default -> b(lx == 0 || lz == 0 ? pavement() : (lx + lz) % 8 == 0 ? joint() : polished());
        };
    }
    /** A doorway through a two-thick wall at x, x + 1: {@code half} blocks to each side of the line; barred when {@code circuit} is not -1. */
    private static void doorway(SmartMonumentCanvas c, int x, int line, int y, int half, int high, int circuit) {
        c.paint(x, x + 1, y - 1, y + high + 1, line - half - 2, line + half + 1, (px, py, z) -> {
            int d = z < line ? line - 1 - z : z - line, k = py - y;
            if (k < 0) { return d <= half ? b(polished()) : null; }
            if (d < half && k < high) { return AIR; }
            return k <= high && d <= half ? b(pipe()) : b(polished());
        });
        if (circuit < 0) { return; }
        for (int z = line - half; z < line + half; z++) { for (int k = 0; k < high; k++) { c.power(x, y + k, z, circuit, AIR, sealed(X)); } }
    }
    /** Steps up along {@code up}, with everything over them cleared up to {@code clear}. */
    private static void steps(SmartMonumentCanvas c, int x, int y, int z, Direction up, int width, int count, int clear) {
        for (int i = 0; i < count; i++) { int sx = x + up.getStepX() * i, sz = z + up.getStepZ() * i; boolean alongX = up.getStepX() != 0;
            c.air(sx, alongX ? sx : sx + width - 1, y + i, clear, sz, alongX ? sz + width - 1 : sz); }
        c.flight(x, y, z, up, up.getStepX() != 0 ? Direction.SOUTH : Direction.EAST, width, count, 2);
    }
    /** A staircase from one floor to the next through its paving, five wide, along x, with a balustrade around the hole. */
    private static void climb(SmartMonumentCanvas c, int x, int z, int low, int high, int dir) {
        int n = high - low, end = x + dir * (n - 1), hole = x + dir * Math.max(0, n - 9);
        steps(c, x, low, z, dir > 0 ? Direction.EAST : Direction.WEST, 5, n, high - 4);
        for (int i = Math.max(0, n - 9); i < n; i++) { c.air(x + dir * i, x + dir * i, low + i + 1, high - 1, z, z + 4); }
        c.paint(hole - dir, end, high, high + 1, z - 1, z + 5, (px, y, pz) -> {
            boolean rim = px == hole - dir || pz == z - 1 || pz == z + 5;
            return !rim ? null : y == high ? b(polished()) : Math.floorMod(px + pz, 5) == 0 ? b(glow()) : null;
        });
        for (int i = 2; i < n; i += 5) { for (int s : new int[]{z - 1, z + 5}) { c.box(x + dir * i, x + dir * i, low, low + i, s, s, pillarBlock()); c.set(x + dir * i, low + i + 1, s, glow()); } }
    }
    /** A balcony floor one block thick on beams, railed along the given sides ("nsew"). */
    private static void loft(SmartMonumentCanvas c, int x0, int x1, int y, int z0, int z1, String rails) {
        c.paint(x0, x1, y - 2, y, z0, z1, (x, py, z) -> {
            boolean rail = rails.indexOf('w') >= 0 && x == x0 || rails.indexOf('e') >= 0 && x == x1 || rails.indexOf('n') >= 0 && z == z0 || rails.indexOf('s') >= 0 && z == z1;
            if (py == y) { return rail ? b((x + z) % 6 == 0 ? pillarBlock() : ModBlocks.SMART_ANCIENT_WALL.get()) : null; }
            if (py == y - 2) { return Math.floorMod(x, 8) == 0 ? b(Math.floorMod(z, 8) == 4 ? glow() : polished()) : null; }
            return b(rail ? pipe() : Math.floorMod(x, 8) == 4 && Math.floorMod(z, 8) == 4 ? glow() : polished());
        });
        for (int x : new int[]{x0, x1}) { for (int z : new int[]{z0, z1}) { c.box(x, x, y - 7, y - 2, z, z, pillarBlock()); } }
    }
    /**
     * A row of cells eight long along x and eight deep: {@code back} is the row of their back wall, {@code s} the way to
     * their front. Some are sealed with their prisoner inside, some locked up with something else, some stand open.
     */
    private static void cells(SmartMonumentCanvas c, int x0, int count, int y, int back, int s, int high) {
        int x1 = x0 + count * 8;
        if (!c.touches(x0, x1, Math.min(back, back + s * 7), Math.max(back, back + s * 7))) { return; }
        Direction front = s > 0 ? Direction.SOUTH : Direction.NORTH;
        for (int i = 0; i <= count; i++) { c.paint(x0 + i * 8, x0 + i * 8, y, y + high - 1, back, back + s * 7, (x, py, z) -> b(z == back + s * 7 ? pillarBlock() : bricks())); }
        for (int i = 0; i < count; i++) {
            int x = x0 + i * 8, kind = hash(x, y, back) % 12, f = back + s * 7;
            c.air(x + 1, x + 7, y, y + high - 1, back + s, f);
            c.paint(x + 1, x + 7, y - 1, y - 1, back + s, f, (px, py, z) -> b(z == f ? polished() : (px + z) % 5 == 0 ? pavement() : bricks()));
            c.box(x + 1, x + 7, y, y + 4, f, f, bars(Z));
            c.box(x + 1, x + 7, y + 5, y + high - 1, f, f, polished()); c.set(x + 4, y + 5, f, glow());
            c.set(x + 4, y + high - 1, back + s * 3, glow());
            // Bed, bucket, table.
            c.bed(x + 1, y, back + s * 2, front.getOpposite());
            c.set(x + 7, y, back + s, Blocks.CAULDRON); c.set(x + 7, y, back + s * 3, table()); c.set(x + 7, y, back + s * 4, seat(front));
            c.set(x, y + 2, f + s, b(Blocks.CRIMSON_WALL_SIGN).setValue(BlockStateProperties.HORIZONTAL_FACING, front));
            if (kind < 4) {   // sealed, its prisoner looking out
                c.box(x + 4, x + 4, y, y, back + s * 4, back + s * 4, pillarBlock()); c.set(x + 4, y + 1, back + s * 4, head(hero(hash(x, y, 77)), front));
                c.set(x + 3, y + high - 1, back + s, Blocks.CHAIN); c.set(x + 5, y + high - 1, back + s, Blocks.CHAIN); c.set(x + 3, y + high - 2, back + s, Blocks.CHAIN);
                continue;
            }
            if (kind < 6) {   // broken out of: bars missing, a hole in the masonry
                c.air(x + 3, x + 5, y, y + 3, f, f); c.set(x + 5, y, f, bars(Y)); c.set(x + 2, y, back + s * 5, ModBlocks.SMART_BROKEN_PAVEMENT.get());
                c.set(x + 5, y, back + s * 2, Blocks.COBWEB); c.set(x + 1, y + high - 1, back + s, Blocks.COBWEB);
                continue;
            }
            boolean occupied = kind >= 9;
            BlockState door = b(ModBlocks.SMART_CELL_DOOR.get()).setValue(SmartCellDoorBlock.FACING, front.getOpposite()).setValue(SmartCellDoorBlock.OCCUPIED, occupied);
            c.set(x + 4, y, f, door); c.set(x + 4, y + 1, f, door.setValue(SmartCellDoorBlock.HALF, DoubleBlockHalf.UPPER));
            if (kind == 6 && hash(x, y, back + 3) % 3 == 0) { c.set(x + 4, y, back + s, chest(front)); } else if (!occupied) { c.set(x + 4, y, back + s, barrel(front)); }
            else { c.set(x + 3, y, back + s * 5, Blocks.BONE_BLOCK); c.set(x + 5, y, back + s, Blocks.COBWEB); }
        }
    }
    private static void bench(SmartMonumentCanvas c, int x0, int x1, int y, int z) {   // a long table with seats on both sides
        for (int x = x0; x <= x1; x++) { c.set(x, y, z, x == x0 || x == x1 ? planks() : table()); if ((x - x0) % 2 == 1) { c.set(x, y, z - 1, seat(Direction.NORTH)); c.set(x, y, z + 1, seat(Direction.SOUTH)); } }
        c.set((x0 + x1) / 2, y + 1, z, Blocks.LANTERN);
    }
    private static void shelves(SmartMonumentCanvas c, int x0, int x1, int y, int high, int z, int salt) {
        c.paint(x0, x1, y, y + high, z, z + 1, (x, py, pz) -> {
            int k = py - y, h = hash(x, py, pz + salt) % 9;
            if (k == high) { return b(ModBlocks.SMART_CRIMSON_SLAB.get()); }
            if (x == x0 || x == x1) { return b(ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get()); }
            return h < 5 ? b(salt % 2 == 0 ? Blocks.BOOKSHELF : ModBlocks.SMART_CRIMSON_PLANKS.get()) : h == 5 ? hash(x, py, pz + salt + 9) % 4 == 0 ? barrel(pz == z ? Direction.NORTH : Direction.SOUTH) : b(ModBlocks.SMART_CRIMSON_WOOD.get()) : h == 6 ? metal() : b(Blocks.CHISELED_BOOKSHELF);
        });
    }
    private static void beds(SmartMonumentCanvas c, int x0, int x1, int y, int z, Direction head) {
        for (int x = x0; x <= x1; x += 4) { c.bed(x, y, z, head); c.set(x + 1, y, z + head.getStepZ(), barrel(Direction.UP)); c.set(x + 1, y + 1, z + head.getStepZ(), Blocks.LANTERN); }
    }
    private static void desk(SmartMonumentCanvas c, int x0, int x1, int y, int z, Direction viewer) {
        c.console(viewer == Direction.SOUTH ? x1 : x0, y, z, viewer, x1 - x0 + 1);
    }

    // ---------------------------------------------------------------- the Pit

    private static void pit(SmartMonumentCanvas c) {
        c.paint(-61, 60, TIER[8] - 2, PIT_TOP - 1, 676, 763, (x, y, z) -> interior(x, z) && (x == -61 || x == 60) ? SmartMonumentCanvas.wall(x, y, z, true) : null);
        for (int t = 0; t < TIER.length; t++) {
            int y = TIER[t], roof = t == 0 ? PIT_TOP : TIER[t - 1] - 2, tier = t;
            c.paint(-60, 59, y - 2, roof - 1, 676, 763, (x, py, z) -> {
                boolean shaft = x >= SHAFT_X0 && x <= SHAFT_X1 && z >= SHAFT_Z0 && z <= SHAFT_Z1;
                int k = py - y;
                if (shaft && tier < 8) { return AIR; }
                if (k >= 0) { return AIR; }
                boolean rim = (x == SHAFT_X0 - 1 || x == SHAFT_X1 + 1) && z >= SHAFT_Z0 - 1 && z <= SHAFT_Z1 + 1 || (z == SHAFT_Z0 - 1 || z == SHAFT_Z1 + 1) && x >= SHAFT_X0 - 1 && x <= SHAFT_X1 + 1;
                if (k == -2) { return b(rim ? pipe() : Math.floorMod(x, 8) == 4 && Math.floorMod(z, 8) == 7 ? glow() : bricks()); }
                return rim ? b(polished()) : paving(x, z, tier == 8 ? 0 : tier % 2 == 0 ? 1 : 0, y);
            });
            if (t < 8) {   // the railing around the shaft
                c.paint(SHAFT_X0 - 1, SHAFT_X1 + 1, y, y + 1, SHAFT_Z0 - 1, SHAFT_Z1 + 1, (x, py, z) -> {
                    boolean rim = x == SHAFT_X0 - 1 || x == SHAFT_X1 + 1 || z == SHAFT_Z0 - 1 || z == SHAFT_Z1 + 1;
                    int along = x == SHAFT_X0 - 1 || x == SHAFT_X1 + 1 ? z : x;
                    return !rim ? null : Math.floorMod(along, 11) == 5 ? b(py == y ? pillarBlock() : glow()) : py == y ? b(ModBlocks.SMART_ANCIENT_WALL.get()) : null;
                });
            }
            if (t == 0) { cells(c, -60, 2, y, 676, 1, 7); cells(c, 46, 1, y, 676, 1, 7); c.paint(-60, 59, y + 7, y + 8, 676, 683, (x, py, z) -> x < -43 || x > 45 ? b(py == y + 7 ? polished() : bricks()) : null); }
            else { cells(c, -60, 14, y, 676, 1, 7); c.box(53, 59, y, y + 6, 676, 683, bricks()); }
            cells(c, -60, 14, y, 763, -1, 7); c.box(53, 59, y, y + 6, 756, 763, bricks());
            if (t == 0) { c.box(-60, 59, y + 7, y + 8, 756, 763, polished()); }
            // Rows of short cells would hide the doors at both ends: benches, chains and weapon racks instead.
            for (int x : new int[]{-59, 58}) {
                for (int z : new int[]{694, 742}) {
                    c.paint(x, x, y, y + 4, z, z + 3, (px, py, pz) -> py == y ? barrel(px < 0 ? Direction.EAST : Direction.WEST) : py == y + 4 ? b(glow()) : (py + pz) % 2 == 0 ? metal() : b(joint()));
                }
            }
        }
        // The two great grates over the shaft, before anything that goes through them.
        for (int g = 0; g < 2; g++) {
            int y = TIER[g == 0 ? 3 : 6] - 1;
            for (int x = Math.max(c.minX, SHAFT_X0); x <= Math.min(c.maxX, SHAFT_X1); x++) {
                for (int z = Math.max(c.minZ, SHAFT_Z0); z <= Math.min(c.maxZ, SHAFT_Z1); z++) {
                    boolean beam = Math.floorMod(x, 11) == 0 || Math.floorMod(z, 10) == 0;
                    c.power(x, y, z, g, AIR, beam ? b(ModBlocks.SMART_SEALED_METAL.get()) : sealed(Y));
                }
            }
        }
        watchtower(c);
        // Stairs from tier to tier: north side, then south side, so one has to walk around the Pit to go down.
        for (int t = 0; t < 8; t++) {
            boolean north = t % 2 == 0;
            int y = TIER[t], z0 = north ? SHAFT_Z0 : SHAFT_Z1 - 3, rail = north ? SHAFT_Z0 - 1 : SHAFT_Z1 + 1, dir = north ? 1 : -1, top = north ? -31 : 30;
            int far = north ? z0 + 3 : z0;
            landing(c, top - dir * 3, top, y, z0, rail, far);
            landing(c, top + dir * 10, top + dir * 13, TIER[t + 1], z0, rail, far);
            c.flight(top + dir * 9, TIER[t + 1], z0, north ? Direction.WEST : Direction.EAST, Direction.SOUTH, 4, 9, 2);
            for (int i = 1; i <= 9; i++) { c.set(top + dir * i, y - i + 1, far, i % 4 == 0 ? glow() : ModBlocks.SMART_ANCIENT_WALL.get()); }
        }
        for (int i = 0; i < 2; i++) {   // the locks of the grates, on a pulpit in the railing
            BlockPos at = lock(i).subtract(CENTER);
            pulpit(c, at, i);
        }
        // Cages on chains, some with somebody left inside.
        int[][] cages = {{-30, -46, 704}, {24, -52, 735}, {-22, -78, 736}, {30, -83, 703}, {33, -100, 737}, {-34, -98, 704}};
        for (int[] at : cages) { cage(c, at[0], at[1], at[2]); }
        // The floor of the shaft: a great seal of light, and glass over the last cell.
        int y = TIER[8];
        c.paint(-30, 29, y - 1, y - 1, 694, 745, (x, py, z) -> { double r = Math.hypot(x + 0.5, z - LINE + 0.5); return Math.abs(r - 21) < 0.8 || Math.abs(r - 16) < 0.6 ? b(pipe()) : r < 20 && r > 17 && Math.floorMod((int) Math.toDegrees(Math.atan2(z - LINE, x)), 30) < 6 ? b(ModBlocks.SMART_RUNE_BRICKS.get()) : null; });
        c.paint(24, 39, y - 5, y - 1, 712, 727, (x, py, z) -> { boolean rim = x == 24 || x == 39 || z == 712 || z == 727; return rim ? b(py == y - 1 ? pipe() : bricks()) : py == y - 1 ? glass() : AIR; });
        for (int x : new int[]{-42, 41}) { for (int z : new int[]{692, 747}) { c.bust(x, y, z, z < LINE ? Direction.SOUTH : Direction.NORTH, x + z); } }
    }
    private static void landing(SmartMonumentCanvas c, int xa, int xb, int y, int z0, int rail, int far) {
        c.box(xa, xb, y - 2, y - 1, z0, z0 + 3, polished());
        c.air(xa, xb, y, y + 1, rail, rail);
        c.box(xa, xb, y, y, far, far, ModBlocks.SMART_ANCIENT_WALL.get()); c.set(xa, y + 1, far, glow());
        c.air(xa, xb, y, y + 3, Math.min(z0, z0 + 3) + (far == z0 ? 1 : 0), z0 + 3 - (far == z0 ? 0 : 1));
    }
    private static void pulpit(SmartMonumentCanvas c, BlockPos at, int index) {
        int x = at.getX(), y = at.getY(), z = at.getZ();
        c.box(x - 1, x + 1, y - 1, y - 1, z, z, polished()); c.box(x - 1, x + 1, y, y, z, z, metal()); c.box(x - 1, x + 1, y + 1, y + 1, z, z, slab());
        c.box(x - 2, x - 2, y - 1, y + 2, z, z, pillarBlock()); c.box(x + 2, x + 2, y - 1, y + 2, z, z, pillarBlock()); c.set(x - 2, y + 3, z, glow()); c.set(x + 2, y + 3, z, glow());
        c.set(x, y, z, b(ModBlocks.SMART_LOCK.get()).setValue(SmartLockBlock.FACING, Direction.NORTH).setValue(SmartLockBlock.KEY, index));
        c.box(x - 1, x + 1, y - 2, y - 2, z - 2, z - 1, pipe());
    }
    private static double off(int x, int z) { return Math.hypot(x + 0.5, z - LINE + 0.5); }
    private static void watchtower(SmartMonumentCanvas c) {
        int foot = TIER[8], top = -22;
        c.paint(-10, 9, foot, top + 6, LINE - 10, LINE + 9, (x, y, z) -> {
            double r = off(x, z);
            int k = y - foot;
            if (y > top) { return y < top + 5 ? r < 7.6 - (y - top) && r > 5.6 - (y - top) ? b(pipe()) : r < 5.6 - (y - top) ? b(joint()) : null : r < 2 ? b(glow()) : null; }
            if (y > top - 5) { return r < 8.6 ? r > 7.4 ? b((x + z) % 4 == 0 ? pillarBlock() : Blocks.RED_STAINED_GLASS) : b(joint()) : null; }   // the lantern room, watching every cell
            if (y == top - 5) { return r < 9.8 ? b(polished()) : null; }
            if (k < 3) { return r < 9.8 - k ? b(polished()) : null; }
            if (r > 7) { return null; }
            boolean slit = (Math.abs(x + 0.5) < 1 || Math.abs(z - LINE + 0.5) < 1) && Math.floorMod(k, 9) >= 3 && Math.floorMod(k, 9) <= 6;
            return b(r < 5.8 ? joint() : slit ? pipe() : Math.floorMod(k, 9) == 0 ? polished() : Math.floorMod(k, 9) == 8 ? pillarBlock() : bricks());
        });
        c.paint(-9, 8, -17, PIT_TOP - 1, LINE - 9, LINE + 8, (x, y, z) -> x >= -1 && x <= 0 && z >= LINE - 1 && z <= LINE && y > top + 6 ? b(Blocks.CHAIN) : null);
        for (int t : new int[]{1, 4, 6}) {   // a ring of planking around it, and two bridges on chains
            int y = TIER[t];
            boolean alongX = t != 4;
            c.paint(-14, 13, y - 2, y + 1, LINE - 14, LINE + 13, (x, py, z) -> {
                double r = off(x, z);
                if (r <= 7 || r > 13.4) { return null; }
                if (py == y - 1) { return b(r > 12.4 ? pipe() : r > 9 && r < 10 ? joint() : polished()); }
                if (py == y - 2) { return r < 11 ? b(bricks()) : null; }
                int across = alongX ? Math.abs(2 * (z - LINE) + 1) / 2 : Math.abs(2 * x + 1) / 2;
                return r > 12.4 && across >= 4 ? py == y ? b(ModBlocks.SMART_ANCIENT_WALL.get()) : (x + z) % 5 == 0 ? b(glow()) : null : AIR;
            });
            int from = alongX ? SHAFT_X0 - 1 : SHAFT_Z0 - 1, to = alongX ? SHAFT_X1 + 1 : SHAFT_Z1 + 1, mid = alongX ? 0 : LINE;
            Paint bridge = (x, py, z) -> {
                int along = (alongX ? x : z) - mid, across = Math.abs(alongX ? 2 * (z - LINE) + 1 : 2 * x + 1) / 2;
                if (Math.abs(along) < 13 && off(x, z) <= 13.4) { return null; }
                if (py == y - 1) { return b(across == 3 ? pipe() : Math.floorMod(along, 6) == 0 ? joint() : polished()); }
                if (py == y) { return across == 3 && Math.abs(along) < (alongX ? 44 : 30) ? b(ModBlocks.SMART_ANCIENT_WALL.get()) : AIR; }
                return across == 3 && Math.floorMod(along, 12) == 6 && Math.abs(along) < (alongX ? 44 : 30) ? b(py == y + 1 ? pillarBlock() : glow()) : across < 3 ? AIR : null;
            };
            if (alongX) { c.paint(from, to, y - 1, y + 2, LINE - 4, LINE + 3, bridge); } else { c.paint(-4, 3, y - 1, y + 2, from, to, bridge); }
        }
    }
    private static void cage(SmartMonumentCanvas c, int cx, int y, int cz) {
        c.paint(cx - 2, cx + 2, y - 1, y + 5, cz - 2, cz + 2, (x, py, z) -> {
            int dx = Math.abs(x - cx), dz = Math.abs(z - cz);
            if (py == y - 1 || py == y + 5) { return dx == 2 && dz == 2 ? null : metal(); }
            if (dx == 2 && dz == 2) { return b(pillarBlock()); }
            return dx == 2 ? bars(X) : dz == 2 ? bars(Z) : py == y && dx + dz == 0 ? b(Blocks.BONE_BLOCK) : AIR;
        });
        c.set(cx, y + 1, cz, head(hero(hash(cx, y, cz)), Direction.SOUTH)); c.set(cx, y + 4, cz, glow());
        c.box(cx, cx, y + 6, PIT_TOP - 1, cz, cz, Blocks.CHAIN);
    }

    /** From the ramp: a landing cut in the deck, and two long flights down along the wall to the first tier. */
    private static void descent(SmartMonumentCanvas c) {
        int foot = TIER[0];
        for (int x = Math.max(c.minX, -43); x <= Math.min(c.maxX, 45); x++) {
            int deck = (int) Math.floor(x * 0.16);
            boolean flat = x >= -9 && x <= 8;
            int step = flat ? deck : x > 8 ? 1 - (x - 8) : -2 - (-9 - x);   // the top solid block
            boolean open = flat || step > deck - 12;
            int px = x;
            c.paint(x, x, foot, 7, 676, 684, (x0, y, z) -> {
                if (z == 684) { return y == step + 1 && step < -4 ? b(px % 5 == 0 ? glow() : ModBlocks.SMART_ANCIENT_WALL.get()) : y <= step && step < -4 ? b(y > step - 2 ? polished() : bricks())
                        : y > step + 1 && y < PIT_TOP ? AIR : open && y >= PIT_TOP ? y > deck ? y == deck + 1 ? b(polished()) : AIR : SmartMonumentCanvas.wall(px, y, z, false) : null; }
                if (y < step) { return b(y > step - 3 ? polished() : bricks()); }
                if (y == step) { return flat ? b(z == 680 ? ModBlocks.SMART_RUNE_BRICKS.get() : polished()) : stairs(x0 > 0 ? Direction.WEST : Direction.EAST); }
                return open || y <= Math.max(step + 7, PIT_TOP - 1) ? AIR : null;
            });
        }
        for (int x : new int[]{-13, 12}) { c.box(x, x, -4, 6, 685, 686, pillarBlock()); c.box(x, x, 7, 7, 685, 686, glow()); }
        // The eye of the deck: a skylight over the watchtower.
        c.paint(-13, 12, PIT_TOP, 4, LINE - 13, LINE + 12, (x, y, z) -> {
            double r = off(x, z);
            return r > 13 ? null : r > 11 ? y <= 3 ? b(y == 3 ? pipe() : polished()) : AIR : y == -3 ? (Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0 ? metal() : glass()) : AIR;
        });
    }

    /** The maximum security cell, in the keel: broken chains, a cracked seal and a hole where its prisoner went. */
    private static void lastCell(SmartMonumentCanvas c) {
        int y = LAST_CELL, roof = -112;
        c.paint(-46, 45, y - 3, roof + 1, 694, 745, (x, py, z) -> {
            int corner = Math.max(0, Math.abs(2 * x + 1) / 2 - 34) + Math.max(0, Math.abs(2 * (z - LINE) + 1) / 2 - 14);
            boolean in = x >= -44 && x <= 43 && z >= 696 && z <= 743 && corner <= 12;
            double r = off(x, z);
            if (!in) { return SmartMonumentCanvas.wall(x, py, z, Math.abs(x) > 40); }
            if (py < y - 1) { return b(joint()); }
            if (py == y - 1) {
                boolean crack = Math.abs(Math.sin(x * 0.31) * 5 + z - LINE - 2) < 1.2 && x > -14;
                return b(crack ? ModBlocks.SMART_FRACTURED_STONE.get() : Math.abs(r - 20) < 1 || Math.abs(r - 11) < 0.7 ? pipe() : r < 20 && Math.abs(Math.abs(x + 0.5) - Math.abs(z - LINE + 0.5)) < 1 ? ModBlocks.SMART_RUNE_BRICKS.get() : Math.floorMod(x, 9) == 4 && Math.floorMod(z, 9) == 4 ? glow() : (x + z) % 7 == 0 ? joint() : polished());
            }
            if (py >= roof) { return b(py == roof ? Math.floorMod(x, 11) == 5 && Math.floorMod(z, 8) == 4 ? glow() : bricks() : joint()); }
            return AIR;
        });
        c.air(25, 38, roof, TIER[8] - 6, 713, 726);   // under the glass
        // Four great chains that held it; one still hangs from the roof with its shackle.
        for (int i = 0; i < 4; i++) {
            int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1;
            for (int k = 0; k < 20; k++) {
                if (i != 2 && k > 5 + i * 2) { break; }
                int px = sx * (26 - k), pz = LINE + sz * (16 - k * 2 / 3), py = roof - 1 - k;
                c.box(px, px + 1, py, py, pz, pz + (k % 2), metal());
            }
            c.box(sx * 27 - 1, sx * 27 + 1, y, y + 3, LINE + sz * 17 - 1, LINE + sz * 17 + 1, polished()); c.set(sx * 27, y + 4, LINE + sz * 17, glow());
        }
        // The bed of stone it lay on, the wardens' tribute behind it, and the hole.
        c.paint(-4, 3, y, y + 1, LINE - 4, LINE + 3, (x, py, z) -> py == y ? b(off(x, z) < 4.4 ? polished() : ModBlocks.SMART_BROKEN_PAVEMENT.get()) : off(x, z) < 1.5 ? AIR : (x + z) % 5 == 0 ? bars(Y) : null);
        c.set(-41, y, LINE - 1, chest(Direction.EAST)); c.set(-41, y, LINE + 1, chest(Direction.EAST));
        for (int z : new int[]{LINE - 5, LINE + 5}) { c.bust(-40, y, z, Direction.EAST, z); }
        c.paint(42, 56, y - 1, y + 8, LINE - 7, LINE + 6, (x, py, z) -> { double d = Math.hypot(py - y - 3, z - LINE + 0.5) + hash(x / 2, py / 2, z / 2) % 3 * 0.7; return d < 6 - (x - 42) * 0.2 ? py < y ? b(ModBlocks.SMART_BROKEN_PAVEMENT.get()) : AIR : d < 7 && x > 43 ? b(ModBlocks.SMART_FRACTURED_STONE.get()) : null; });
        // Two stairs down from the shaft's floor, under the last grates.
        int up = TIER[8];
        for (int z : new int[]{698, 734}) {
            for (int i = 0; i < 28; i++) { c.air(-9 - i, -9 - i, y + i + 1, up - 1, z, z + 7); }
            c.flight(-9, y, z, Direction.WEST, Direction.SOUTH, 8, 28, 2);
            for (int x = Math.max(c.minX, -35); x <= Math.min(c.maxX, -9); x++) { for (int pz = z; pz < z + 8; pz++) { if (c.has(x, pz)) { c.power(x, up - 1, pz, FINAL, AIR, sealed(Y)); } } }
            c.paint(-37, -8, up - 1, up, z - 1, z + 8, (x, py, pz) -> pz != z - 1 && pz != z + 8 && x != -8 ? null : py < up ? b(pipe()) : Math.floorMod(x, 6) == 0 ? b(glow()) : b(ModBlocks.SMART_ANCIENT_WALL.get()));
            for (int i = 3; i < 28; i += 6) { for (int pz : new int[]{z - 1, z + 8}) { if (pz > 696 && pz < 743) { c.box(-9 - i, -9 - i, y, y + i, pz, pz, pillarBlock()); c.set(-9 - i, y + i + 1, pz, glow()); } } }
        }
        pulpit(c, lock(2).subtract(CENTER), 2);
    }

    // ---------------------------------------------------------------- the east wing

    private static void entrance(SmartMonumentCanvas c) {
        if (!c.touches(192, 240, 650, 742)) { return; }
        // Reception: three arches that search whoever comes in, desks of record, benches and a guardian.
        {   // y 1
            int y = 1;
            for (int z : new int[]{676, 686, 706}) {
                c.paint(214, 217, y, y + 8, z - 4, z + 3, (x, py, pz) -> { int d = Math.abs(2 * (pz - z) + 1) / 2; return d == 3 || py == y + 8 ? b(x == 215 || x == 216 ? pipe() : polished()) : py == y + 7 ? b(glow()) : null; });
                c.box(212, 219, y - 1, y - 1, z - 2, z + 1, pipe());
            }
            c.box(215, 216, y, y + 5, 666, 671, bars(X)); c.box(215, 216, y, y + 5, 690, 701, bars(X)); c.box(215, 216, y, y + 5, 711, 719, bars(X));
            desk(c, 196, 206, y, 676, Direction.NORTH); desk(c, 196, 206, y, 714, Direction.SOUTH);
            for (int x = 222; x <= 234; x += 3) { c.set(x, y, 674, seat(Direction.NORTH)); c.set(x, y, 712, seat(Direction.SOUTH)); }
            c.guardian(228, y, 730, Direction.NORTH, true);
            c.bust(236, y, 672, Direction.WEST, 3); c.bust(236, y, 690, Direction.WEST, 9);
            loft(c, 194, 239, 14, 720, 739, "n"); c.air(219, 237, 12, 15, 720, 739); c.box(218, 218, 14, 14, 720, 739, ModBlocks.SMART_ANCIENT_WALL.get()); c.box(238, 238, 14, 14, 720, 739, ModBlocks.SMART_ANCIENT_WALL.get());
            climb(c, 210, 733, 1, 14, -1);
            shelves(c, 200, 215, 14, 4, 724, 0); shelves(c, 200, 215, 14, 4, 728, 2); c.set(216, 14, 737, chest(Direction.NORTH));
            for (int x : new int[]{204, 226}) { c.lamp(x, 25, 696, 6); }
            // Confiscated goods: aisles of shelves and crates under a crane.
        }
        {   // y -22
            int y = -22;
            for (int z = 672; z <= 732; z += 10) { if (z >= 692 && z <= 706) { continue; } shelves(c, 200, 216, y, 8, z, 1); shelves(c, 220, 236, y, 8, z, 3); }
            c.crates(198, 208, y, 654, 664, 5, 71); c.crates(214, 236, y, 654, 662, 6, 72); c.set(196, y, 737, chest(Direction.EAST)); c.set(238, y, 654, chest(Direction.WEST));
            c.box(196, 237, -5, -4, 697, 698, metal()); c.box(217, 218, -5, -4, 656, 736, metal()); c.box(218, 218, -13, -6, 698, 698, Blocks.CHAIN); c.box(217, 219, -14, -14, 697, 699, metal());
            // The lower door: a guardroom with sentry boxes and the register of prisoners.
        }
        {   // y -45
            int y = -45;
            for (int z : new int[]{674, 712}) {
                c.paint(222, 228, y, y + 7, z, z + 6, (x, py, pz) -> { boolean rim = x == 222 || x == 228 || pz == z || pz == z + 6; boolean corner = (x == 222 || x == 228) && (pz == z || pz == z + 6);
                    return py == -38 ? b(polished()) : !rim ? AIR : corner ? b(pillarBlock()) : x == 222 && pz == z + 3 && py < -42 ? AIR : py < -43 ? b(bricks()) : x == 222 || x == 228 ? bars(X) : bars(Z); });
                c.set(226, y, z + 3, barrel(Direction.WEST)); c.set(225, -39, z + 3, glow());
            }
            for (int z = 720; z <= 736; z += 5) { shelves(c, 196, 218, y, 7, z, 0); }
            for (int x = 198; x <= 212; x += 7) { c.set(x, y, 678, planks()); c.set(x + 1, y, 678, table()); c.set(x, y, 679, seat(Direction.SOUTH)); c.set(x, y + 1, 678, Blocks.LANTERN); }
            c.guardian(206, y, 662, Direction.EAST, false);
        }
    }

    private static void guards(SmartMonumentCanvas c) {
        if (!c.touches(143, 192, 650, 742)) { return; }
        // Guard hall: armour racks, tables and a map; the stairs of the wing run along the arena's wall.
        {   // y 1
            int y = 1;
            for (int z = 678; z <= 730; z += 8) { if (Math.abs(z - WING_LINE) < 7) { continue; } bench(c, 152, 160, y, z); bench(c, 166, 174, y, z); }
            for (int z = 716; z <= 736; z += 4) { c.box(186, 187, y, y + 2, z, z, metal()); c.sword(188, y, z, true, 9); }
            c.paint(150, 170, y + 3, y + 11, 739, 739, (x, py, z) -> { int dx = Math.abs(x - 160), dy = Math.abs(py - y - 7); return b(dx == 10 || dy == 4 ? polished() : dx < 3 && dy < 3 ? pipe() : (x * 3 + py) % 7 == 0 ? glow() : joint()); });
            // Visits: booths on both sides of a wall of glass.
        }
        {   // y -14
            int y = -14;
            c.paint(148, 186, y, y + 9, 716, 716, (x, py, z) -> b(py == y || py > y + 5 ? polished() : (x - 148) % 6 == 0 ? pillarBlock() : Blocks.RED_STAINED_GLASS));
            for (int x = 151; x <= 185; x += 6) { c.set(x, y, 715, table()); c.set(x, y, 714, seat(Direction.NORTH)); c.set(x, y, 717, table()); c.set(x, y, 718, seat(Direction.SOUTH)); c.box(x + 3, x + 3, y, y + 3, 713, 719, planks()); c.set(x, y + 1, 717, head(hero(x), Direction.NORTH)); }
            c.box(148, 149, y, y + 9, 717, 739, bricks()); c.box(186, 186, y, y + 1, 716, 716, AIR);
            for (int x = 150; x <= 186; x += 5) { c.set(x, y, 672, seat(Direction.NORTH)); c.set(x, y, 684, seat(Direction.SOUTH)); c.set(x, y, 678, ModBlocks.SMART_CRIMSON_LOG.get()); c.set(x, y + 1, 678, leaves()); }
            // Holding cells, and the kennels under them.
        }
        {   // y -32
            int y = -32;
            cells(c, 146, 5, y, 739, -1, 14); cells(c, 146, 5, y, 670, 1, 14);
        }
        {   // y -45
            int y = -45;
            for (int x = 148; x <= 180; x += 11) {
                for (int z : new int[]{672, 718}) {
                    int fx = x;
                    c.paint(x, x + 7, y, y + 5, z, z + 9, (px, py, pz) -> { boolean ex = px == fx || px == fx + 7, ez = pz == z || pz == z + 9; return py == y + 5 ? bars(Y) : ex && ez ? b(pillarBlock()) : ez && px >= fx + 3 && px <= fx + 4 && py < y + 3 && hash(fx, z, 5) % 2 == 0 ? AIR : ex ? bars(X) : ez ? bars(Z) : py == y ? hash(px, pz, 9) % 7 == 0 ? b(Blocks.BONE_BLOCK) : hash(px, pz, 8) % 5 == 0 ? b(ModBlocks.SMART_CRIMSON_MOSS.get()) : AIR : AIR; });
                }
            }
            climb(c, 170, 653, -45, -32, 1); climb(c, 166, 660, -32, -14, 1); climb(c, 168, 653, -14, 1, 1);
        }
    }

    private static void yard(SmartMonumentCanvas c) {
        if (!c.touches(60, 143, 674, 765)) { return; }
        int y = -20;
        c.paint(100, 141, y + 23, 11, 676, 763, (x, py, z) -> py == 11 ? b(bricks()) : py == 10 && Math.floorMod(x, 8) == 0 ? b(Math.floorMod(z, 8) == 4 ? glow() : polished()) : AIR);   // the higher half of the vault
        // The gallery all the way round, for the guards.
        loft(c, 126, 141, -8, 676, 763, "w"); loft(c, 62, 125, -8, 756, 763, "n"); loft(c, 62, 125, -8, 676, 683, "s"); loft(c, 62, 69, -8, 684, 755, "e");
        c.set(126, -8, 756, AIR); c.box(126, 126, -8, -8, 757, 762, AIR); c.box(126, 126, -8, -8, 677, 682, AIR); c.box(69, 69, -8, -8, 684, 684, AIR); c.box(62, 68, -8, -8, 683, 683, AIR); c.box(62, 68, -8, -8, 756, 756, AIR);
        climb(c, 100, 750, -20, -8, 1); c.air(111, 113, -8, -7, 756, 756);
        // Watch posts at the corners of the yard.
        for (int x : new int[]{74, 118}) { for (int z : new int[]{690, 742}) {
            c.paint(x - 3, x + 2, y, y + 17, z - 3, z + 2, (px, py, pz) -> { int k = py - y, dx = Math.abs(2 * (px - x) + 1) / 2, dz = Math.abs(2 * (pz - z) + 1) / 2, m = Math.max(dx, dz);
                if (k < 10) { return m < 2 ? b(k % 5 == 4 ? pipe() : bricks()) : k == 9 ? b(polished()) : null; }
                if (k == 10) { return b(polished()); }
                return k == 17 ? b(polished()) : m < 2 ? k == 16 && m == 0 ? b(glow()) : null : dx == 2 && dz == 2 ? b(pillarBlock()) : k == 11 ? b(ModBlocks.SMART_ANCIENT_WALL.get()) : null; });
        } }
        // The ring for exercise, a statue without head, benches and weights.
        c.paint(84, 115, y - 1, y - 1, 704, 735, (x, py, z) -> { double r = Math.hypot(x - 99.5, z - 719.5); return Math.abs(r - 15) < 0.8 || Math.abs(r - 12) < 0.6 ? b(joint()) : r < 5 ? b(polished()) : null; });
        c.guardian(100, y, 716, Direction.NORTH, false);
        for (int x = 86; x <= 112; x += 6) { c.set(x, y, 700, seat(Direction.NORTH)); c.set(x + 1, y, 700, seat(Direction.NORTH)); c.set(x, y, 738, seat(Direction.SOUTH)); c.set(x + 1, y, 738, seat(Direction.SOUTH)); }
        for (int z = 694; z <= 698; z += 4) { c.box(84, 88, y, y, z, z, bars(Y)); c.set(83, y, z, metal()); c.set(89, y, z, metal()); }
        c.tree(82, y, 748, 8); c.tree(120, y, 716, 8);
        for (int x : new int[]{80, 110}) { c.lamp(x, 4, 720, 7); }
    }

    private static void canteen(SmartMonumentCanvas c) {
        if (!c.touches(60, 143, 674, 765)) { return; }
        int y = -38;
        for (int z = 692; z <= 736; z += 6) { if (z > 702 && z < 714) { continue; } bench(c, 76, 90, y, z); bench(c, 96, 110, y, z); }
        c.box(116, 116, y, y, 716, 744, planks()); c.paint(116, 116, y + 1, y + 6, 716, 744, (x, py, z) -> py == y + 1 ? (z % 3 == 0 ? b(Blocks.LANTERN) : null) : py >= y + 5 ? b(polished()) : z % 7 == 2 ? b(pillarBlock()) : null);
        for (int z = 718; z <= 742; z += 4) { c.set(124, y, z, b(Blocks.SMOKER).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)); c.set(124, y, z + 1, Blocks.CAULDRON); c.set(124, y, z + 2, metal()); c.box(124, 124, y + 6, y + 14, z, z, pipe()); }
        c.crates(130, 140, y, 740, 760, 4, 73); shelves(c, 120, 138, y, 5, 748, 1); c.set(139, y, 730, chest(Direction.WEST));
        climb(c, 112, 754, -38, -20, -1);
    }
    private static void workshops(SmartMonumentCanvas c) {
        if (!c.touches(60, 143, 674, 765)) { return; }
        int y = -56;
        // Laundry vats on one side, a press line on the other.
        for (int x = 76; x <= 124; x += 12) {
            int fx = x;
            c.paint(x, x + 7, y, y + 3, 690, 697, (px, py, z) -> { boolean rim = px == fx || px == fx + 7 || z == 690 || z == 697; return py == y ? b(polished()) : rim ? py < y + 3 ? metal() : null : py < y + 3 ? water() : null; });
            c.box(x + 1, x + 6, y + 9, y + 9, 700, 700, Blocks.CHAIN); for (int i = 1; i < 7; i += 2) { c.box(x + i, x + i, y + 6, y + 8, 700, 700, i % 4 == 1 ? Blocks.RED_WOOL : Blocks.BLACK_WOOL); }
            c.box(x + 2, x + 5, y, y + 1, 728, 734, metal()); c.box(x + 2, x + 5, y + 5, y + 6, 729, 733, metal()); c.box(x + 3, x + 4, y + 7, y + 14, 730, 732, pillarBlock()); c.box(x + 3, x + 4, y + 2, y + 2, 730, 732, pipe());
        }
        c.box(72, 132, y, y, 738, 739, metal()); c.paint(72, 132, y + 1, y + 1, 738, 739, (x, py, z) -> hash(x / 2, z, 12) % 3 == 0 ? planks() : null);   // the belt
        c.crates(126, 140, y, 750, 762, 5, 74); c.crates(64, 78, y, 678, 686, 4, 75); c.set(139, y, 700, chest(Direction.WEST));
        climb(c, 108, 744, -56, -38, 1);
    }

    // ---------------------------------------------------------------- the west wing

    private static void infirmary(SmartMonumentCanvas c) {
        if (!c.touches(-144, -61, 674, 765)) { return; }
        int y = -52;
        for (int z : new int[]{690, 746}) { beds(c, -132, -76, y, z, z < LINE ? Direction.NORTH : Direction.SOUTH); }
        for (int x = -130; x <= -76; x += 8) { for (int z : new int[]{693, 743}) { c.box(x, x, y, y + 2, z - 4, z + 3, Blocks.RED_STAINED_GLASS_PANE); } }
        for (int x : new int[]{-120, -98, -80}) {   // operating tables under their lamps
            c.box(x, x + 1, y, y, 710, 713, polished()); c.box(x, x + 1, y + 1, y + 1, 710, 713, slab()); c.lamp(x, y + 21, 712, 11); c.set(x + 3, y, 711, Blocks.BREWING_STAND); c.set(x + 3, y, 712, Blocks.CAULDRON);
            c.tank(x, y, 730, 3, 9, 7);
        }
        shelves(c, -140, -120, y, 6, 757, 0); shelves(c, -112, -92, y, 6, 757, 2); c.set(-141, y, 700, chest(Direction.EAST));
        loft(c, -142, -128, y + 11, 676, 763, "e");
        for (int i = 0; i < 6; i++) { c.crates(-140, -136, y + 11, 682 + i * 13, 686 + i * 13, 3, 80 + i); }
        c.box(-127, -127, y, y + 11, 720, 720, pillarBlock()); c.paint(-126, -126, y, y + 11, 720, 720, (x, py, z) -> b(Blocks.LADDER).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)); c.box(-128, -128, y + 11, y + 11, 719, 721, AIR); c.set(-127, y + 11, 720, slab());
        // The way out somebody dug: behind loose crates in a corner, down to a cell of isolation.
        c.paint(-84, -62, -72, y + 3, 751, 763, (x, py, z) -> {
            int i = -66 - x, floor = y - 1 - Math.max(0, i);   // down to the west, a block a step
            if (z < 759 || z > 761 || x > -65 || i > 17) { return null; }
            if (py < floor - 1 || py > floor + 3 || py >= y) { return null; }
            return b(py <= floor ? ModBlocks.SMART_FRACTURED_SOIL.get() : Blocks.AIR);
        });
        c.air(-66, -64, y - 1, y - 1, 759, 761); c.box(-66, -64, y - 2, y - 2, 759, 761, ModBlocks.SMART_FRACTURED_SOIL.get());
        c.paint(-68, -63, y, y + 2, 756, 763, (x, py, z) -> (x == -68 || z == 756) && hash(x, py, z) % 4 != 0 && z != 760 ? planks() : z >= 759 && z <= 761 && x >= -66 ? AIR : null);
        c.set(-63, y, 763, Blocks.LANTERN);
    }

    private static void isolation(SmartMonumentCanvas c) {
        if (!c.touches(-144, -61, 674, 765)) { return; }
        // First floor: four rows of cells along two narrow corridors.
        {   // y -70
            int y = -70;
            cells(c, -136, 6, y, 763, -1, 14); cells(c, -128, 7, y, 747, 1, 14); cells(c, -128, 7, y, 746, -1, 14);
            cells(c, -128, 7, y, 694, 1, 14); cells(c, -128, 7, y, 693, -1, 14);
            c.box(-88, -81, y, y + 13, 756, 763, AIR); c.box(-88, -88, y, y + 13, 756, 763, bricks());   // where the tunnel comes out
            c.paint(-87, -80, y - 1, y - 1, 756, 763, (x, py, z) -> b(ModBlocks.SMART_FRACTURED_SOIL.get()));
            c.box(-87, -84, y, y, 757, 757, planks()); c.set(-86, y, 762, barrel(Direction.NORTH));
            for (int x = -132; x <= -68; x += 16) { c.lamp(x, y + 14, 720, 3); }
            // Second floor: the jailer's court, with cells around a round pit of Darkgocum.
        }
        {   // y -88
            int y = -88;
            cells(c, -136, 8, y, 763, -1, 14); cells(c, -128, 7, y, 676, 1, 14);
            int f = y;
            c.paint(-114, -91, y - 2, y, 708, 731, (x, py, z) -> { double r = Math.hypot(x + 102.5, z - 719.5); return r > 11.5 ? null : r > 10.5 ? b(py == f ? AIR.getBlock() : pipe()) : py == f - 1 && r < 4 ? b(polished()) : py == f - 1 ? r > 8 ? b(polished()) : bars(Y) : py == f - 2 ? b(r < 8 && r > 4 ? glow() : joint()) : null; });
            for (int i = 0; i < 8; i++) { double t = Math.toRadians(i * 45 + 22.5); int px = (int) Math.round(-102.5 + Math.cos(t) * 17), pz = (int) Math.round(719.5 + Math.sin(t) * 17); c.box(px - 1, px, y, y + 13, pz - 1, pz, pillarBlock()); c.box(px - 1, px, y + 6, y + 6, pz - 1, pz, pipe()); c.set(px, y + 11, pz - 2, Blocks.CHAIN); }
            for (int z : new int[]{700, 740}) { for (int x = -130; x <= -74; x += 14) { c.bust(x, y, z, z < LINE ? Direction.SOUTH : Direction.NORTH, x + z); } }
            // Third floor: the graves, niches in thick walls and pools of Darkgocum.
        }
        {   // y -106
            int y = -106;
            for (int z : new int[]{698, 710, 732, 744}) {
                int fz = z, fy = y;
                c.paint(-128, -76, y, y + 13, z, z + 3, (x, py, pz) -> { int lx = Math.floorMod(x + 128, 7), k = py - fy; boolean niche = lx >= 2 && lx <= 5 && k % 4 != 3 && k < 11 && (pz == fz || pz == fz + 3); return !niche ? b(k % 4 == 3 ? polished() : bricks()) : k % 4 == 0 ? b(hash(x, py, pz) % 3 == 0 ? Blocks.BONE_BLOCK : ModBlocks.SMART_ANCIENT_SLAB.get()) : AIR; });
            }
            for (int x = -122; x <= -80; x += 14) { c.paint(x, x + 5, y - 2, y - 1, 682, 687, (px, py, z) -> { boolean rim = z == 682 || z == 687; return py == -108 ? b(joint()) : rim ? b(polished()) : b(ModBlocks.DARKGOCUM.get()); }); c.box(x - 1, x - 1, y - 1, y - 1, 682, 687, polished()); c.box(x + 5, x + 5, y - 1, y - 1, 682, 687, polished()); }
            c.set(-66, y, 678, chest(Direction.SOUTH)); c.set(-141, y, 760, barrel(Direction.EAST));
            climb(c, -100, 748, -106, -88, -1); climb(c, -112, 700, -88, -70, 1);
        }
    }

    private static void cellars(SmartMonumentCanvas c) {
        if (!c.touches(-194, -143, 650, 742)) { return; }
        // Interrogation: rooms of glass, each with one chair under one lamp.
        {   // y -70
            int y = -70;
            for (int x : new int[]{-190, -168}) { for (int z : new int[]{672, 712}) {
                int fy = y;
                c.paint(x, x + 19, y, y + 8, z, z + 17, (px, py, pz) -> { boolean ex = px == x || px == x + 19, ez = pz == z || pz == z + 17; int k = py - fy;
                    if (k == 8) { return b(polished()); }
                    if (!ex && !ez) { return AIR; }
                    return ex && ez ? b(pillarBlock()) : ez && pz == (z < 700 ? z + 17 : z) && px >= x + 9 && px <= x + 10 && k < 4 ? AIR : b(k < 1 || k > 6 ? bricks() : Blocks.TINTED_GLASS); });
                c.box(x + 9, x + 10, y, y, z + 8, z + 9, table()); c.set(x + 9, y, z + 6, seat(Direction.NORTH)); c.set(x + 10, y, z + 11, seat(Direction.SOUTH)); c.lamp(x + 9, y + 8, z + 8, 1); c.set(x + 2, y, z + 2, barrel(Direction.SOUTH));
            } }
            // Barracks.
        }
        {   // y -88
            int y = -88;
            for (int z : new int[]{674, 684, 716, 726}) { beds(c, -188, -152, y, z, Direction.NORTH); }
            for (int x = -186; x <= -152; x += 10) { bench(c, x, x + 6, y, 735); }
            c.set(-146, y, 737, chest(Direction.WEST));
            // Boilers: what keeps the prison warm.
        }
        {   // y -106
            int y = -106;
            for (int x : new int[]{-182, -168, -154}) { for (int z : new int[]{680, 724}) {
                int fy = y;
                c.paint(x - 5, x + 4, y, y + 14, z - 5, z + 4, (px, py, pz) -> { double r = Math.hypot(px - x + 0.5, pz - z + 0.5); int k = py - fy; return k < 9 ? r < 4.6 ? k == 0 || k == 8 ? b(polished()) : k == 4 ? b(pipe()) : r > 3.5 ? metal() : b(joint()) : null : r < 1.6 ? metal() : null; });
                c.box(x - 1, x, y + 1, y + 2, z < 700 ? z + 4 : z - 5, z < 700 ? z + 4 : z - 5, Blocks.MAGMA_BLOCK);
            } }
            // Tunnels and the cistern.
        }
        {   // y -120
            int y = -120;
            for (int x = -188; x <= -150; x += 12) { for (int z = 672; z <= 732; z += 12) { if (Math.abs(z - 700) < 6) { continue; } c.box(x, x + 5, y, y + 9, z, z + 5, bricks()); c.set(x + 2, y + 3, z - 1, glow()); c.set(x + 2, y + 3, z + 6, glow()); } }
            c.crates(-160, -148, y, 734, 738, 3, 90); c.set(-190, y, 738, chest(Direction.EAST));
        }
        {   // y -134
            int y = -134;
            int fy = y;
            c.paint(-188, -149, y - 2, y, 672, 735, (x, py, z) -> { int lx = Math.floorMod(x + 188, 20), lz = Math.floorMod(z - 672, 32); if (lx > 15 || lz > 23) { return null; } boolean rim = lx == 0 || lx == 15 || lz == 0 || lz == 23;
                return py == fy ? rim && (lx + lz) % 5 == 0 ? b(ModBlocks.SMART_ANCIENT_WALL.get()) : null : rim || py == fy - 2 ? b(polished()) : water(); });
            for (int x : new int[]{-170, -150}) { c.box(x, x + 1, y, y + 9, 699, 700, AIR); }
            climb(c, -168, 653, -134, -120, -1); climb(c, -168, 660, -120, -106, -1); climb(c, -166, 653, -106, -88, -1); climb(c, -166, 660, -88, -70, -1);
        }
    }

    private static void exit(SmartMonumentCanvas c) {
        if (!c.touches(-241, -192, 650, 742)) { return; }
        // The hall towards the laboratories, two storeys high.
        {   // y -88
            int y = -88;
            c.guardian(-216, y, 728, Direction.NORTH, true); c.bust(-232, y, 676, Direction.EAST, 5); c.bust(-232, y, 694, Direction.EAST, 6);
            desk(c, -214, -204, y, 676, Direction.NORTH);
            for (int x = -230; x <= -206; x += 4) { c.set(x, y, 712, seat(Direction.SOUTH)); }
            loft(c, -210, -195, -70, 652, 739, "w"); climb(c, -227, 673, -88, -70, 1); c.air(-210, -209, -70, -69, 673, 677);
            shelves(c, -206, -197, -70, 5, 716, 2); shelves(c, -206, -197, -70, 5, 722, 2); c.set(-197, -70, 737, chest(Direction.WEST));
            for (int z : new int[]{690, 712}) { c.lamp(-222, y + 40, z, 14); }
            // Transfers: the armoured wagons that took prisoners to the laboratories.
        }
        {   // y -112
            int y = -112;
            for (int z : new int[]{668, 724}) {
                int fz = z, fy = y;
                c.box(-238, -197, y - 1, y - 1, z - 1, z - 1, pipe()); c.box(-238, -197, y - 1, y - 1, z + 8, z + 8, pipe());
                for (int x : new int[]{-234, -216}) { c.paint(x, x + 14, y, y + 8, z, z + 7, (px, py, pz) -> { int k = py - fy; boolean ex = px == x || px == x + 14, ez = pz == fz || pz == fz + 7;
                    if (k == 0) { return (px - x) % 4 == 1 && ez ? b(joint()) : null; }
                    if (k == 1 || k == 8) { return ex && ez ? null : metal(); }
                    return !ex && !ez ? AIR : ex && ez ? b(pillarBlock()) : ex ? k < 5 && pz >= fz + 3 && pz <= fz + 4 ? AIR : metal() : k > 3 && k < 7 ? bars(Z) : metal(); }); c.set(x + 7, y + 2, z + 1, barrel(Direction.SOUTH)); c.set(x + 7, y + 7, z + 4, glow()); }
            }
            c.crates(-236, -226, y, 690, 700, 5, 91); c.set(-238, y, 738, chest(Direction.EAST));
            // The lower door.
        }
        {   // y -134
            int y = -134;
            c.guardian(-210, y, 726, Direction.NORTH, false);
            for (int z : new int[]{676, 694}) { c.bust(-234, y, z, Direction.EAST, z); desk(c, -216, -208, y, z, Direction.NORTH); }
            cells(c, -238, 2, y, 739, -1, 12);
            c.crates(-202, -196, y, 720, 736, 4, 92);
        }
    }

    /** Doors between the rooms, with steps where the floors do not match. */
    private static void links(SmartMonumentCanvas c) {
        // Entrance - guards
        doorway(c, 192, WING_LINE, 1, 6, 9, -1); doorway(c, 192, WING_LINE, -45, 5, 7, -1);
        doorway(c, 192, WING_LINE, -22, 4, 4, -1); steps(c, 182, -32, WING_LINE - 4, Direction.EAST, 8, 10, -18);
        // Guards - yard
        doorway(c, 142, 708, 1, 5, 6, -1); steps(c, 133, -8, 703, Direction.EAST, 10, 9, 6);
        doorway(c, 142, 696, -14, 5, 6, -1); steps(c, 136, -20, 691, Direction.EAST, 10, 6, -10);
        doorway(c, 142, WING_LINE, -32, 5, 7, -1); steps(c, 136, -38, WING_LINE - 5, Direction.EAST, 10, 6, -24);
        doorway(c, 142, WING_LINE, -45, 5, 3, -1); steps(c, 131, -56, WING_LINE - 5, Direction.EAST, 10, 11, -42);
        // Yard - Pit; the floors below go down in a trench before the wall
        doorway(c, 60, LINE, -20, 5, 6, -1); steps(c, 46, -34, LINE - 5, Direction.EAST, 10, 14, PIT_TOP - 1);
        for (int[] at : new int[][]{{-38, TIER[1]}, {-56, TIER[3]}}) {
            int n = at[0] - at[1];
            c.box(62, 62 + n, at[1] - 2, at[0] - 2, LINE - 6, LINE + 5, bricks()); c.box(62, 62 + n, at[0] - 1, at[0] - 1, LINE - 6, LINE + 5, polished());
            steps(c, 62, at[1], LINE - 5, Direction.EAST, 10, n, at[0] - 1);
            doorway(c, 60, LINE, at[1], 5, 6, -1);
            for (int x = 62; x < 62 + n; x += 2) { for (int z : new int[]{LINE - 6, LINE + 5}) { c.set(x, at[0], z, x % 4 == 2 ? glow() : pillarBlock()); } }
        }
        // Pit - infirmary, isolation and graves
        doorway(c, -62, LINE, TIER[2], 5, 6, -1); doorway(c, -62, LINE, TIER[4], 5, 6, 1); doorway(c, -62, LINE, TIER[6], 5, 6, 1); doorway(c, -62, LINE, TIER[8], 5, 6, -1);
        // Isolation - cellars - exit
        for (int y : new int[]{-70, -88, -106}) { doorway(c, -144, 704, y, 5, 8, -1); }
        doorway(c, -194, WING_LINE, -70, 5, 9, -1); doorway(c, -194, WING_LINE, -88, 6, 9, -1); doorway(c, -194, WING_LINE, -134, 5, 7, -1);
        doorway(c, -194, WING_LINE, -106, 5, 8, -1); steps(c, -200, -112, WING_LINE - 5, Direction.EAST, 10, 6, -98);
    }

    /** Columns that carry the wide rooms: a carved foot, a ring of light, standards on two sides and a corbel. {first free layer, height, x, z...} */
    private static final int[][] COLUMNS = {
            {-45, 20, 198, 690, 198, 708, 214, 690, 214, 708, 232, 690, 232, 706}, {1, 15, 150, 690, 150, 706, 163, 690, 163, 706, 180, 690, 180, 706},
            {-32, 15, 152, 690, 168, 690, 184, 690, 152, 712, 168, 712, 184, 712}, {-88, 15, -182, 692, -168, 692, -154, 692, -182, 708, -168, 708, -154, 708},
            {-88, 40, -228, 684, -214, 684, -228, 708, -214, 708}, {-112, 20, -220, 688, -206, 688, -220, 712, -206, 712}, {-134, 19, -222, 690, -206, 690, -222, 710, -206, 710},
            {-38, 15, 72, 706, 94, 706, 116, 706, 72, 734, 94, 734}, {-22, 20, 206, 694, 230, 694, 206, 706, 230, 706}};
    private static void columns(SmartMonumentCanvas c) {
        for (int[] row : COLUMNS) {
            int y = row[0], high = row[1];
            for (int i = 2; i < row.length; i += 2) {
                int cx = row[i], cz = row[i + 1];
                if (!c.touches(cx - 3, cx + 2, cz - 3, cz + 2)) { continue; }
                c.paint(cx - 3, cx + 2, y, y + high - 1, cz - 3, cz + 2, (x, py, z) -> {
                    int dx = Math.abs(2 * (x - cx) + 1) / 2, dz = Math.abs(2 * (z - cz) + 1) / 2, m = Math.max(dx, dz), k = py - y, down = y + high - 1 - py;
                    if (k == 0 || down == 0) { return m < 2 || m == 2 && dx + dz < 4 ? b(polished()) : null; }
                    if (m < 1) { return b(k % 7 == 5 ? glow() : k % 7 == 6 ? polished() : pillarBlock()); }
                    if (down < 3 && m == 1) { return b(polished()); }
                    if (m != 1 || dx == dz || high > 30 && k % 7 != 5) { return m == 1 && k == 1 ? b(polished()) : null; }
                    return k == Math.min(high - 5, 9) && dz == 1 && dx == 0 ? banner(x + 1 > cx, z < cz ? Direction.NORTH : Direction.SOUTH) : k == 5 && high > 30 ? b(pipe()) : null;
                });
            }
        }
        // Between the columns: lockers in the barracks, a post and stocks among the holding cells, racks in the guard hall.
        for (int z : new int[]{679, 721}) {
            c.paint(-188, -150, -88, -86, z, z, (x, y, pz) -> Math.floorMod(x, 8) < 2 ? null : y == -86 ? slab() : Math.floorMod(x, 8) == 7 && y == -88 ? barrel(Direction.NORTH) : Math.floorMod(x, 2) == 0 ? metal() : planks());
        }
        for (int x : new int[]{156, 172}) {
            c.box(x, x + 6, -32, -32, 696, 696, metal()); c.box(x, x + 6, -31, -31, 696, 696, slab()); c.set(x + 3, -31, 696, Blocks.LANTERN);
            for (int i = 1; i < 6; i += 2) { c.set(x + i, -32, 698, seat(Direction.SOUTH)); }
            for (int i = 0; i < 3; i++) { int sx = x + i * 3; c.box(sx, sx, -32, -30, 722, 722, b(ModBlocks.SMART_CRIMSON_FENCE.get())); c.set(sx, -29, 722, planks()); c.box(sx, sx, -28, -19, 722, 722, Blocks.CHAIN); }
        }
        for (int x = 148; x <= 186; x += 6) { c.box(x, x + 3, 1, 1, 670, 670, metal()); c.box(x, x + 3, 2, 4, 669, 669, planks()); c.set(x + 1, 3, 670, pipe()); c.set(x + 2, 2, 670, barrel(Direction.SOUTH)); }
        c.guardian(188, 1, 684, Direction.WEST, false);
        // Pipes from the boilers to the rooms above.
        for (int x : new int[]{-182, -168, -154}) { c.box(x - 1, x, -93, -92, 684, 720, metal()); for (int z = 688; z < 720; z += 8) { c.box(x - 1, x, -93, -92, z, z, pipe()); } }
    }
    /** Red runners from door to door, over whatever floor is free. */
    private static void runners(SmartMonumentCanvas c) {
        int[][] lines = {{194, 239, 1, 660}, {194, 211, 1, 700}, {144, 191, 1, 700}, {194, 239, -45, 660}, {194, 239, -45, 700}, {144, 191, -45, 700}, {194, 239, -22, 700}, {144, 181, -32, 700},
                {-192, -145, -70, 704}, {-192, -145, -88, 704}, {-192, -145, -106, 704}, {-192, -145, -134, 700}, {-240, -195, -88, 700}, {-240, -195, -134, 700}, {-240, -195, -88, 660}, {-240, -195, -134, 660}, {-142, -63, -52, 720}, {62, 141, -38, 720}};
        for (int[] at : lines) {
            for (int x = Math.max(at[0], c.minX); x <= Math.min(at[1], c.maxX); x++) {
                for (int z = Math.max(at[3] - 2, c.minZ); z <= Math.min(at[3] + 1, c.maxZ); z++) {
                    BlockState under = c.get(x, at[2] - 1, z);
                    if (c.get(x, at[2], z) != null || under == null || !under.canOcclude() || under.getBlock() instanceof net.minecraft.world.level.block.StairBlock) { continue; }
                    c.set(x, at[2], z, z == at[3] - 2 || z == at[3] + 1 ? Blocks.BLACK_CARPET : Blocks.RED_CARPET);
                }
            }
        }
    }

    /** Rows of small barred windows on both faces, some of them lit. */
    private static void outside(SmartMonumentCanvas c) {
        for (int cell = -20; cell < 20; cell++) {
            int x = cell * 12 + 4, base = (int) Math.floor(x * 0.16), m = Math.abs(cell * 12 + 6);
            for (int side = 0; side < 2; side++) {
                int z = side == 0 ? (m < 144 ? 767 : 743) : m < 120 ? 672 : m < 216 ? 648 : 624, in = side == 0 ? -1 : 1;
                if (side == 1 && m < 12) { continue; }
                for (int row = 0; row < 5; row++) {
                    int y = base - (row < 2 ? 21 + row * 12 : 57 + (row - 2) * 12);
                    boolean lit = hash(cell, row, side + 41) % 3 == 0;
                    c.paint(x - 1, x + 5, y - 1, y + 5, z, z + in * 2, (px, py, pz) -> {
                        boolean frame = px == x - 1 || px == x + 5 || py == y - 1 || py == y + 5;
                        return frame ? b(polished()) : pz == z ? bars(Z) : pz == z + in ? glass() : b(lit ? glow() : joint());
                    });
                }
            }
        }
    }
}

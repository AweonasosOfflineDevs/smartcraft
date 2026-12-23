package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import net.smartgo.smartcraft.block.custom.SmartWireBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.CENTER;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentSectorOne.LOW;
import static net.smartgo.smartcraft.worldgen.SmartMonumentSectorOne.UP;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * The last launch: what version 24 adds to the Great Hangar (docs/sector-1-hangar.md). A ship waits before the shut
 * launch gate, over a sealed pit; in the pump room there is a pressure gauge, in the workshops a board of wires, and on
 * the hangar's end gallery the controls of the crane and of the launch. The siege walker of the southern pad is the one
 * that was there already. The ship, the walker and the crane's load are lists of blocks, so that the entities that take
 * their places when they move look just the same. Coordinates are relative to the ring's centre.
 */
public final class SmartMonumentLaunch {
    private SmartMonumentLaunch() {}
    /** The five circuits; the ship leaves with the last one, that follows them all. */
    public static final int STEPS = 5, FUEL = 0, CRANE = 1, WIRES = 2, SIEGE = 3, LAUNCH = 4;
    /** The two levers of the crane, which open no circuit by themselves. */
    public static final int BACK = 5, FORTH = 6;
    private static final int SHIP_X = 745, GALLERY = UP + 17, GATE = 765;
    private static final int[][] TERMINAL = {{753, LOW + 1, -114}, null, null, null, {720, GALLERY, -92}, {713, GALLERY, -92}, {727, GALLERY, -92}};

    /** One block of a machine, from its middle: x forwards (outwards), z to the south; halves because their middles are between blocks. */
    public record Piece(double x, int y, double z, BlockState state) {}

    private static BlockPos at(int x, int y, int z) { return CENTER.offset(x, y, z); }
    private static Vec3 point(double x, double y, double z) { return new Vec3(CENTER.getX() + x, CENTER.getY() + y, CENTER.getZ() + z); }
    public static boolean near(ChunkPos chunk) { return SmartMonumentSectorOne.near(chunk); }
    public static BlockPos middle() { return at(720, UP, 0); }
    public static BlockPos terminal(int index) { int[] at = TERMINAL[index]; return at(at[0], at[1], at[2]); }
    public static int terminalAt(BlockPos pos) {
        for (int i = 0; i < TERMINAL.length; i++) { if (TERMINAL[i] != null && terminal(i).equals(pos)) { return i; } }
        return -1;
    }
    /** Where each circuit spreads from. */
    public static BlockPos origin(int circuit) { return circuit == CRANE ? BlockPos.containing(load(DOCK)) : circuit == WIRES ? wire(2, 1) : circuit == SIEGE ? BlockPos.containing(walkerHome()) : circuit == LAUNCH ? at(GATE, UP, 0) : circuit == STEPS ? BlockPos.containing(shipHome()) : terminal(circuit); }
    /** The whole of the Great Hangar, up to its vault. */
    public static AABB hangar() { return new AABB(at(676, UP - 1, -96), at(768, UP + 48, 96)); }

    // ---------------------------------------------------------------- the gauge

    /** The needle runs from one end of the gauge to the other and back; it has to be stopped in the middle, three times, each faster. */
    public static final int GAUGE = 13, GOOD_FROM = 5, GOOD_TO = 7, ROUNDS = 3;
    public static int pace(int round) { return 4 - Math.min(round, ROUNDS - 1); }
    public static int needle(long time, int round) { int step = (int) Math.floorMod(time / pace(round), 2L * (GAUGE - 1)); return step < GAUGE ? step : 2 * (GAUGE - 1) - step; }
    public static boolean good(int needle) { return needle >= GOOD_FROM && needle <= GOOD_TO; }
    public static BlockPos gauge(int index) { return at(753 - GAUGE / 2 + index, LOW + 5, -118); }
    /** One light over the gauge for each time it has been stopped well. */
    public static BlockPos stopped(int round) { return at(751 + round * 2, LOW + 7, -118); }

    // ---------------------------------------------------------------- the crane

    /** The crane runs along the vault by stations, eight blocks from one to the next: so many at once forwards, so many back. */
    public static final int STATIONS = 19, FIRST = 5, DOCK = 10, FORWARDS = 7, BACKWARDS = 4, STATION = 8, DROP = 24;
    /** The middle of the load's underside when the crane is at a station (which may be between two). */
    public static Vec3 load(double station) { return point(720, UP + DROP, -80.5 + station * STATION); }
    private static BlockState loadAt(int f, int k, int d) {
        if (f < 0 || f > 7 || k < 0 || k > 5 || d < 0 || d > 8) { return null; }
        boolean ex = f == 0 || f == 7, ey = k == 0 || k == 5, ez = d == 0 || d == 8;
        if (ex && ey || ex && ez || ey && ez) { return polished().defaultBlockState(); }
        if (f == 7) { return ((d + k) % 4 < 2 ? Blocks.ORANGE_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState(); }
        return ex && d % 3 == 1 ? pipe().defaultBlockState() : metal();
    }
    private static final List<Piece> LOAD = new ArrayList<>(), TROLLEY = new ArrayList<>(), SHIP = new ArrayList<>(), WALKER = new ArrayList<>();
    /** The shield the crane carries. */
    public static synchronized List<Piece> load() {
        if (LOAD.isEmpty()) { for (int f = 0; f < 8; f++) { for (int k = 0; k < 6; k++) { for (int d = 0; d < 9; d++) { LOAD.add(new Piece(f - 3.5, k, d - 4, loadAt(f, k, d))); } } } }
        return LOAD;
    }
    /** What stays up on the rail; its chains, which grow, are drawn apart. */
    public static synchronized List<Piece> trolley() {
        if (TROLLEY.isEmpty()) { for (int f = 1; f < 7; f++) { for (int k = 14; k < 18; k++) { for (int d = 2; d < 7; d++) { TROLLEY.add(new Piece(f - 3.5, k, d - 4, metal())); } } } }
        return TROLLEY;
    }

    // ---------------------------------------------------------------- the wires

    /** Straight pieces join left and right, or up and down after a turn; corners join up and right, and then clockwise. */
    public static final int COLUMNS = 5, ROWS = 4;
    private static final int UPWARDS = 0, RIGHT = 1, DOWNWARDS = 2, LEFT = 3;
    /** From the bottom row up. L is a corner, I a straight piece. */
    private static final String[] BOARD = {"LLILL", "LILLI", "LIILL", "ILLLI"};
    private static final int[][] BEGINS = {{2, 1, 0, 3, 1}, {0, 0, 3, 0, 0}, {1, 0, 0, 2, 3}, {1, 0, 3, 1, 0}};
    /** One way of solving it: how each piece has to be turned, or -1 where it does not matter. */
    private static final int[][] SOLVED = {{0, 3, -1, 0, 3}, {2, 1, 0, 2, 1}, {-1, 1, 1, -1, 1}, {-1, 1, 2, -1, -1}};
    public static boolean corner(int column, int row) { return BOARD[row].charAt(column) == 'L'; }
    public static int begins(int column, int row) { return BEGINS[row][column]; }
    public static int solved(int column, int row) { return SOLVED[row][column]; }
    public static BlockPos wire(int column, int row) { return at(690 + column, LOW + 1 + row, 34); }
    /** Whether a piece has an end on one of its sides. */
    private static boolean ends(boolean corner, int turn, int side) { return corner ? side == turn || side == (turn + 1) % 4 : side % 2 == (turn + 1) % 2; }
    /** The pieces the current reaches, given how each is turned (by row and column), entering by the left of the second row; the last one tells whether it gets out on the right of the third. */
    public static boolean[] current(int[][] turns) {
        boolean[] live = new boolean[COLUMNS * ROWS + 1];
        var queue = new java.util.ArrayDeque<int[]>();
        queue.add(new int[]{0, 1, LEFT});
        while (!queue.isEmpty()) {
            int[] step = queue.poll();
            int column = step[0], row = step[1];
            if (column == COLUMNS && row == 2 && step[2] == LEFT) { live[COLUMNS * ROWS] = true; }
            if (column < 0 || column >= COLUMNS || row < 0 || row >= ROWS || !ends(corner(column, row), turns[row][column], step[2]) || live[row * COLUMNS + column]) { continue; }
            live[row * COLUMNS + column] = true;
            for (int side = 0; side < 4; side++) {
                if (side == step[2] || !ends(corner(column, row), turns[row][column], side)) { continue; }
                queue.add(new int[]{column + (side == RIGHT ? 1 : side == LEFT ? -1 : 0), row + (side == UPWARDS ? 1 : side == DOWNWARDS ? -1 : 0), (side + 2) % 4});
            }
        }
        return live;
    }

    // ---------------------------------------------------------------- the ship and the walker

    /** Where the ship stands: the middle of its underside, on the floor. */
    public static Vec3 shipHome() { return point(SHIP_X + 0.5, UP, 0); }
    /** The ship "Humildadcraft", 24 long, 20 wide and 10 high, on its landing gear: f along it, k up, a to each side. */
    private static BlockState shipAt(int f, int k, int a) {
        if (f < -12 || f > 11 || k < 0 || k > 9 || a > 9) { return null; }
        BlockState hull = Blocks.WHITE_CONCRETE.defaultBlockState(), grey = Blocks.GRAY_CONCRETE.defaultBlockState(), dark = Blocks.BLACK_CONCRETE.defaultBlockState(), trim = Blocks.ORANGE_CONCRETE.defaultBlockState(), window = Blocks.TINTED_GLASS.defaultBlockState(), light = SectorColour.AMBER.light().defaultBlockState();
        if (k <= 1) { return f == 6 && a == 0 || f == -5 && a == 4 ? k == 0 ? dark : grey : null; }
        if (a >= 5 && a <= 7 && k >= 3 && k <= 5 && f >= -12 && f <= -4) {   // an engine under each wing's root
            if (a != 6 && k != 4) { return f == -12 ? null : grey; }
            return a == 6 && k == 4 && f == -12 ? light : f == -12 || f == -4 ? dark : k == 5 && f == -8 ? trim : grey;
        }
        int half = f >= 11 ? 0 : f >= 9 ? 1 : f >= 6 ? 2 : f >= -9 ? 3 : 2;
        if (k == 2) { return a < half && f <= 9 ? dark : null; }
        if (k == 3 || k == 4) {
            if (a <= half) { return f == -12 ? (a <= 1 ? light : dark) : f == 11 ? trim : k == 4 && a == half ? trim : k == 3 && a == half ? grey : hull; }
            int span = Math.min(9, 3 + (4 - f) * 3 / 4);
            if (k == 3 && f <= 4 && f >= -9 && a <= span) { return a == span ? trim : a == 8 && f < -5 ? dark : f == -9 ? grey : hull; }
            return k == 4 && a == 9 && f <= -5 && f >= -9 ? trim : null;
        }
        if (k == 5) { return a < half && f >= -12 && f <= 8 ? f == -12 ? light : f >= 5 ? window : a == half - 1 && f % 3 == 0 && f < 4 ? window : hull : null; }
        if (k == 6 && a <= 1 && f >= -11 && f <= 5) { return f >= 2 ? window : a == 0 && f < 1 ? trim : hull; }
        if (a == 3 && k <= 8 && f >= -12 + (k - 5) / 2 && f <= -7 - (k - 6)) { return k == 8 ? trim : grey; }   // two fins
        return a == 0 && k >= 7 && f >= -11 && f <= -6 - (k - 7) ? k == 9 ? light : k == 8 ? trim : hull : null;
    }
    public static synchronized List<Piece> ship() {
        if (SHIP.isEmpty()) { for (int f = -12; f <= 11; f++) { for (int k = 0; k <= 9; k++) { for (int z = -10; z <= 9; z++) { BlockState state = shipAt(f, k, z < 0 ? -z - 1 : z); if (state != null) { SHIP.add(new Piece(f, k, z + 0.5, state)); } } } } }
        return SHIP;
    }
    /** Where the walker stands: the middle of its pad. */
    public static Vec3 walkerHome() { return point(740.5, UP, 58); }
    private static BlockState walkerAt(int f, int k, int a) { BlockState state = SmartMonumentSectorOne.walkerAt(f, k, a); return state != null && state.is(glow()) ? SectorColour.AMBER.light().defaultBlockState() : state; }
    public static synchronized List<Piece> walker() {
        if (WALKER.isEmpty()) { for (int f = -11; f <= 11; f++) { for (int k = 0; k <= 14; k++) { for (int z = -9; z <= 8; z++) { BlockState state = walkerAt(f, k, z < 0 ? -z - 1 : z); if (state != null) { WALKER.add(new Piece(f, k, z + 0.5, state)); } } } } }
        return WALKER;
    }
    /** Whether a block of the walker belongs to one of its legs. */
    public static boolean leg(Piece piece) { return piece.y() <= 8 && Math.abs(piece.x()) >= 5 && Math.abs(piece.x()) <= 9 && Math.abs(piece.z()) > 4; }

    // ---------------------------------------------------------------- in the ring

    /** One of the four chests of the pit under the ship. */
    public static BlockPos hoard() { return at(746, UP - 2, -3); }
    /** One of the plates of the shut gate, and one of those over the pit. */
    public static BlockPos plate() { return at(GATE, UP + 3, 4); }
    public static BlockPos hatch() { return at(746, UP - 1, 0); }

    public static List<SmartMonumentSectorTwo.Powered> circuits(ChunkPos chunk) {
        if (!near(chunk)) { return List.of(); }
        var canvas = new SmartMonumentCanvas(new java.util.HashMap<>(), chunk.getMinBlockX() - CENTER.getX(), chunk.getMaxBlockX() - CENTER.getX(),
                chunk.getMinBlockZ() - CENTER.getZ(), chunk.getMaxBlockZ() - CENTER.getZ(), 1);
        canvas.launch = true;
        var cells = new java.util.LinkedHashMap<BlockPos, SmartMonumentSectorTwo.Powered>();
        canvas.record(cells);
        build(canvas);
        return List.copyOf(cells.values());
    }

    static void build(SmartMonumentCanvas c) {
        if (!c.launch || c.preview() || !c.touches(676, 768, -120, 100)) { return; }
        BlockState sealed = ModBlocks.SMART_SEALED_METAL.get().defaultBlockState(), light = SectorColour.AMBER.light().defaultBlockState(), dark = ModBlocks.SMART_LAMP.get().defaultBlockState();
        // The gate: plates with a slit of bars at eye level, that go when the launch begins.
        for (int z = -20; z <= 19; z++) {
            for (int k = 0; k < 12; k++) {
                boolean slit = k == 1 || k == 2 || k == 8;
                c.power(GATE, UP + k, z, LAUNCH, AIR, slit ? ModBlocks.SMART_SEALED_BARS.get().defaultBlockState().setValue(SmartBarsBlock.AXIS, Direction.Axis.X) : sealed);
            }
        }
        // The runway: its two rows of lights wait for the current.
        for (int x = 733; x <= 763; x += 3) { for (int z : new int[]{-12, 11}) { c.power(x, UP - 1, z, WIRES, light, dark); } }
        // The pit, the plates over it and the ship.
        c.box(741, 750, UP - 3, UP - 2, -4, 3, polished()); c.air(742, 749, UP - 2, UP - 2, -3, 2);
        c.box(742, 742, UP - 2, UP - 2, -3, 2, stairs(Direction.WEST));
        for (int x : new int[]{746, 749}) { c.set(x, UP - 2, -3, chest(Direction.SOUTH)); c.set(x, UP - 2, 2, chest(Direction.NORTH)); }
        c.set(744, UP - 3, -1, light); c.set(744, UP - 3, 0, light);
        for (int x = 742; x <= 749; x++) { for (int z = -3; z <= 2; z++) { c.power(x, UP - 1, z, STEPS, AIR, sealed); } }
        for (Piece piece : ship()) { c.power(SHIP_X + (int) piece.x(), UP + piece.y(), (int) Math.floor(piece.z()), STEPS, AIR, piece.state()); }
        for (Piece piece : walker()) { c.power(740 + (int) piece.x(), UP + piece.y(), 58 + (int) Math.floor(piece.z()), SIEGE, AIR, piece.state()); }
        // The shield, where the crane leaves it: behind the ship, over the seal in the floor.
        for (Piece piece : load()) { c.power((int) Math.floor(720 + piece.x()), UP + piece.y(), (int) piece.z() - 1, CRANE, piece.state(), AIR); }
        for (Piece piece : trolley()) { c.power((int) Math.floor(720 + piece.x()), UP + DROP + piece.y(), (int) piece.z() - 1, CRANE, piece.state(), AIR); }
        // The gauge, on the far wall of the pump room.
        c.paint(745, 761, LOW + 3, LOW + 8, -118, -118, (x, y, z) -> polished().defaultBlockState());
        c.paint(746, 760, LOW + 4, LOW + 7, -118, -118, (x, y, z) -> joint().defaultBlockState());
        for (int x : new int[]{745, 761}) { c.box(x, x, LOW + 4, LOW + 7, -118, -118, light); }
        for (int x = 748; x <= 758; x += 2) { if (x < 751 || x > 755) { c.set(x, LOW + 7, -118, light); } }
        for (int i = 0; i < GAUGE; i++) { set(c, gauge(i), ModBlocks.SMART_GAUGE.get().defaultBlockState().setValue(net.smartgo.smartcraft.block.custom.SmartGaugeBlock.GOOD, good(i))); }
        for (int i = 0; i < ROUNDS; i++) { set(c, stopped(i), ModBlocks.SMART_GAUGE.get().defaultBlockState().setValue(net.smartgo.smartcraft.block.custom.SmartGaugeBlock.GOOD, true)); }
        c.box(752, 754, LOW, LOW, -114, -114, polished()); set(c, terminal(FUEL), horizontal(ModBlocks.SMART_TERMINAL.get(), Direction.SOUTH));
        // Its fuel: the two tanks of the north hall that were running dry fill up.
        for (int[] tank : new int[][]{{743, 65, 13}, {696, 84, 4}}) {
            for (int x = tank[0] - 5; x <= tank[0] + 5; x++) { for (int w = tank[1] - 5; w <= tank[1] + 5; w++) { for (int k = tank[2]; k <= 25; k++) { c.power(x, LOW + k, -1 - w, FUEL, water(), AIR); } } }
        }
        // The board of wires, on the near wall of the workshops: the current comes in by the left and has to get out by the right.
        c.box(688, 696, LOW, LOW + 6, 34, 34, polished()); c.box(689, 695, LOW, LOW + 5, 34, 34, joint());
        for (int x : new int[]{688, 696}) { c.set(x, LOW + 5, 34, light); }
        c.set(689, LOW + 2, 34, light); c.power(695, LOW + 3, 34, WIRES, light, dark);
        for (int column = 0; column < COLUMNS; column++) {
            for (int row = 0; row < ROWS; row++) {
                set(c, wire(column, row), ModBlocks.SMART_WIRE.get().defaultBlockState().setValue(SmartWireBlock.FACING, Direction.SOUTH).setValue(SmartWireBlock.CORNER, corner(column, row)).setValue(SmartWireBlock.TURN, begins(column, row)));
            }
        }
        // The controls, at the rail of the end gallery, in front of flight control: the crane's two levers and the launch between them.
        for (int i : new int[]{LAUNCH, BACK, FORTH}) { set(c, terminal(i), horizontal(ModBlocks.SMART_TERMINAL.get(), Direction.NORTH)); }
        for (int x : new int[]{716, 723}) { c.set(x, GALLERY, -92, polished()); c.set(x, GALLERY + 1, -92, light); }
    }
    private static void set(SmartMonumentCanvas c, BlockPos pos, BlockState state) { c.set(pos.getX() - CENTER.getX(), pos.getY() - CENTER.getY(), pos.getZ() - CENTER.getZ(), state); }
}

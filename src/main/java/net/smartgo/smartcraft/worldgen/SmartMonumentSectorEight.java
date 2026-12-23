package net.smartgo.smartcraft.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import net.smartgo.smartcraft.block.custom.SmartDialBlock;
import net.smartgo.smartcraft.block.custom.SmartRelayBlock;
import net.smartgo.smartcraft.block.custom.SmartSocketBlock;
import net.smartgo.smartcraft.block.custom.SmartTerminalBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector VIII, the Command Centre (docs/sector-8-mando.md), from version 23 on: the band between the seventh tower
 * (292.5 degrees) and the eighth (337.5), broken in two by the gap at 315 degrees. Everything in the ring was ruled from
 * here. In the void between the halves hangs the command bridge, a dome that looks at the Smart Cube.
 *
 * The footprint is that of the plant (SmartMonumentSectorTwo) with z mirrored, Z = -1 - z: u runs from each tower towards
 * the gap and v across the band outwards. Half A (x = u, Z = v) hangs from the seventh tower, half B (x = v, Z = u) from
 * the eighth. Each half has three rooms along u, each with four floors ({@link #ROOMS}).
 *
 * Circuits ("powered" cells switched by {@link net.smartgo.smartcraft.dimension.SmartCommand}): 0 the code, 1 the relays,
 * 2 the lasers; each lights its rooms and takes away one of the three barriers before the bridge. 3 the commander has
 * fallen: the bridge's lamps. 4 its armour plates open upon the Cube, and so does the cage.
 */
public final class SmartMonumentSectorEight {
    private SmartMonumentSectorEight() {}

    public static final int TERMINALS = 4, CODE = 0, RELAYS = 1, LASERS = 2, COMMANDER = 3;
    /** The bridge: its middle along x and Z, the first free layer of its deck, its radius, and its other two floors, over and under it. */
    static final int BRIDGE = 536, DECK = 36, REACH = 36, BALCONY = DECK + 13, ENGINES = DECK - 16;
    private static final int[] U0 = {312, 362, 410}, U1 = {359, 407, 455}, V0 = {604, 556, 532}, V1 = {691, 643, 619};
    private static final int GATE_FIRST = 624, GATE_SECOND = 588, TORN = 482, PASS = 480;

    /** A floor of one of the rooms: its half, which of the three, its first free layer, its height and its paving. */
    private record Room(boolean a, int r, int y, int high, int style) implements SmartMonumentFrame.Space {
        public int u0() { return U0[r]; } public int u1() { return U1[r]; } public int v0() { return V0[r]; } public int v1() { return V1[r]; } public boolean open() { return r == 2; }
    }
    private static final Room[] ROOMS = {
            new Room(true, 0, 23, 17, 1), new Room(true, 0, 1, 19, 0), new Room(true, 0, -22, 20, 1), new Room(true, 0, -45, 20, 0),
            new Room(true, 1, 27, 19, 0), new Room(true, 1, 5, 19, 1), new Room(true, 1, -17, 19, 0), new Room(true, 1, -41, 21, 2),
            new Room(true, 2, 36, 19, 0), new Room(true, 2, 12, 21, 1), new Room(true, 2, -13, 22, 0), new Room(true, 2, -36, 20, 2),
            new Room(false, 0, 62, 24, 0), new Room(false, 0, 39, 20, 1), new Room(false, 0, 16, 20, 0), new Room(false, 0, -5, 18, 1),
            new Room(false, 1, 54, 25, 1), new Room(false, 1, 31, 20, 0), new Room(false, 1, 8, 20, 1), new Room(false, 1, -14, 19, 2),
            new Room(false, 2, 58, 17, 1), new Room(false, 2, 36, 19, 0), new Room(false, 2, 13, 20, 1), new Room(false, 2, -12, 22, 0)};
    private static final Room RADAR = ROOMS[2], CIPHER = ROOMS[5], WATCH = ROOMS[6], BOARD = ROOMS[7], SERVERS = ROOMS[15], COUNCIL = ROOMS[16], DOCKS = ROOMS[22];

    static boolean contains(int x, int z) { return SmartMonumentSectorTwo.contains(x, -1 - z); }
    public static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), maxX = minX + 15, maxZ = -1 - (chunk.getMinBlockZ() - CENTER.getZ()), minZ = maxZ - 15;
        if (maxX < 288 || maxZ < 288 || minX > 700 || minZ > 700) { return false; }
        return Math.hypot(maxX, maxZ) >= INNER - 40 && Math.hypot(Math.max(minX, 0), Math.max(minZ, 0)) <= RADIUS + MARGIN;
    }
    /** The lowest floor over this column (or over its walls): some are dug into the keel. */
    static int lowest(int x, int z) {
        int low = Integer.MAX_VALUE;
        for (Room room : ROOMS) {
            int u = room.a ? x : -1 - z, v = room.a ? -1 - z : x;
            if (u >= room.u0() - 1 && u <= room.u1() + 1 && v >= room.v0() - 1 && v <= room.v1() + 1) { low = Math.min(low, room.y - 2); }
        }
        return low;
    }
    private static double off(int x, int z) { return Math.hypot(x - BRIDGE + 0.5, -1 - z - BRIDGE + 0.5); }
    /** Whether this column belongs to the bridge, which has walls of its own. */
    static boolean underBridge(int x, int z) { return off(x, z) < REACH + 3; }
    /** Whether a place, relative to the ring's centre, is inside the bridge. */
    static boolean onBridge(int x, int y, int z) { return y >= ENGINES - 2 && y <= DECK + 36 && off(x, z) < REACH; }
    /** The same, for a place in the world. */
    public static boolean aboard(double x, double y, double z) { return onBridge((int) Math.floor(x) - CENTER.getX(), (int) Math.floor(y) - CENTER.getY(), (int) Math.floor(z) - CENTER.getZ()); }

    // ---------------------------------------------------------------- places the mission needs, in the world

    private static BlockPos place(boolean a, int u, int y, int v) { return CENTER.offset(a ? u : v, y, -1 - (a ? v : u)); }
    private static final int[][] TERMINAL = {{384, CIPHER.y + 1, 600}, {390, BOARD.y + 1, 594}, {343, SERVERS.y + 1, 680}, {BRIDGE - 16, DECK + 1, BRIDGE - 16}};   // u, y, v
    public static BlockPos terminal(int index) { int[] at = TERMINAL[index]; return place(index != LASERS, at[0], at[1], at[2]); }
    public static int terminalAt(BlockPos pos) {
        for (int i = 0; i < TERMINALS; i++) { if (terminal(i).equals(pos)) { return i; } }
        return -1;
    }
    /** The code: its figures, and where one turns each of them. Four panels around the sector show them, each framed in its dial's colour. */
    private static final int[] FIGURES = {5, 2, 6, 3}, DIAL_U = {376, 380, 388, 392};
    public static final int DIALS = FIGURES.length;
    public static int figure(int dial) { return FIGURES[dial]; }
    public static BlockPos dial(int index) { return place(true, DIAL_U[index], CIPHER.y + 1, 600); }
    /** Where each figure is shown: its half (0 is A), the low corner of its panel and its wall. */
    private static final int[][] CLUES = {{0, 339, RADAR.y + 2, 677}, {0, 394, WATCH.y + 2, 643}, {1, 385, COUNCIL.y + 2, 556}, {1, 430, DOCKS.y + 2, 532}};
    /** A block of one of those panels, eleven by eleven; {@code front} blocks before it. */
    public static BlockPos clue(int dial, int n, int k, int front) { int[] at = CLUES[dial]; return place(at[0] == 0, at[1] + n, at[2] + k, at[3] + (at[3] > 620 ? -front : front)); }
    public static Block tint(int dial) { return new Block[]{Blocks.WHITE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.LIME_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE}[dial]; }
    /** The board: three relays by three. Touching one changes it and those beside it. */
    public static final int SIDE = 3;
    private static final int[] PRESSED = {0, 4, 5, 7};
    public static BlockPos relay(int index) { return place(true, 382 + index % SIDE * 2, BOARD.y + 1 + index / SIDE * 2, 596); }
    public static boolean beside(int one, int other) { return Math.abs(one % SIDE - other % SIDE) + Math.abs(one / SIDE - other / SIDE) <= 1; }
    /** Whether a relay is on to begin with: the whole board as it would be after touching a few. */
    public static boolean begins(int relay) { boolean on = true; for (int pressed : PRESSED) { on ^= beside(pressed, relay); } return on; }
    public static int[] solution() { return PRESSED.clone(); }

    // The corridor of lasers, a closed passage through the server room, along v.
    public static final int LANE0 = 340, LANE1 = 347, WAY_IN = 632, WAY_OUT = 682, LANE_HIGH = 5;
    public static int lane() { return SERVERS.y; }
    /** Where the corridor's own coordinates (u, y, v), which are continuous, are in the world. */
    public static net.minecraft.world.phys.Vec3 inLane(double u, double y, double v) { return new net.minecraft.world.phys.Vec3(CENTER.getX() + v, CENTER.getY() + SERVERS.y + y, CENTER.getZ() - u); }
    public static AABB corridor() { return new AABB(inLane(LANE0, 0, WAY_IN), inLane(LANE1 + 1, LANE_HIGH, WAY_OUT)); }
    public static net.minecraft.world.phys.Vec3 start() { return inLane(344, 0, WAY_IN - 2.5); }

    public static BlockPos middle() { return place(true, BRIDGE, DECK, BRIDGE); }
    /** Where the commander waits. */
    public static BlockPos post() { return place(true, BRIDGE - 2, DECK, BRIDGE - 2); }
    public static AABB hall() { return new AABB(place(true, BRIDGE - REACH, DECK - 1, BRIDGE - REACH), place(true, BRIDGE + REACH, DECK + 34, BRIDGE + REACH)); }
    public static final int SOCKETS = 7;
    public static BlockPos socket(int sector) {
        double turn = Math.toRadians(202.5 + 7.5 * (sector - 1));
        return place(true, BRIDGE + (int) Math.floor(Math.cos(turn) * 25.5), DECK + 2, BRIDGE + (int) Math.floor(Math.sin(turn) * 25.5));
    }
    private static final int CAGE = BRIDGE + 17;
    /** One of the bars of the cage, and the place just inside. */
    public static BlockPos cage() { return place(true, CAGE - 5, DECK, CAGE); }
    public static BlockPos hoard() { return place(true, CAGE - 3, DECK, CAGE); }
    /** One of the plates over the great window. */
    public static BlockPos plate() { return place(true, BRIDGE - 27, DECK + 12, BRIDGE - 26); }
    /** Where the drones of the docks hover. */
    private static final int[][] DRONES = {{426, 556}, {440, 580}, {428, 598}};
    public static final int DRONE_POSTS = DRONES.length;
    public static BlockPos drone(int index) { return place(false, DRONES[index][0], DOCKS.y + 5, DRONES[index][1]); }
    public static AABB docks() { return new AABB(place(false, DOCKS.u0(), DOCKS.y, DOCKS.v0()), place(false, DOCKS.u1() + 1, DOCKS.y + DOCKS.high, DOCKS.v1() + 1)); }
    /** Where an alarm lets drones in: by the lasers' way in, or by the code. */
    public static BlockPos alarm(int terminal, int index) { return terminal == LASERS ? place(false, 334 + index * 18, SERVERS.y + 6, 622) : place(true, 374 + index * 20, CIPHER.y + 6, 588); }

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
        if (!c.touches(288, 700, -701, -289)) { return; }
        for (Half h : new Half[]{new Half(c, true), new Half(c, false)}) {
            if (!c.preview()) {
                h.shell();
                c.clip(true);
                for (Room room : ROOMS) { if (room.a == h.a) { h.carve(room); } }
                h.torn();
                h.links();
                for (Room room : ROOMS) { if (room.a == h.a) { h.walls(room); } }
                if (h.a) { h.radio(); h.checkpoint(); h.radar(); h.stores(); h.ringMap(); h.cipher(); h.watch(); h.board(); h.anteroom(ROOMS[8]); h.armoury(); h.range(); h.batteries(); }
                else { h.war(); h.staff(); h.barracks(); h.servers(); h.council(); h.quarters(); h.canteen(); h.cooling(); h.telescope(); h.anteroom(ROOMS[21]); h.docks(); h.core(); }
                h.neon(); h.runners();
                c.clip(false);
            }
            h.windows();
        }
        new Bridge(c).build();
        new Half(c, true).way(); new Half(c, false).way();
    }

    private static BlockState b(Block block) { return block.defaultBlockState(); }
    private static BlockState off() { return b(ModBlocks.SMART_LAMP.get()); }
    private static BlockState black() { return b(Blocks.BLACK_CONCRETE); }
    private static BlockState grey() { return b(Blocks.GRAY_CONCRETE); }
    private static BlockState red() { return b(Blocks.RED_CONCRETE); }
    private static BlockState bars(Direction.Axis axis) { return b(ModBlocks.SMART_SEALED_BARS.get()).setValue(SmartBarsBlock.AXIS, axis); }

    // ---------------------------------------------------------------- one half

    private static final class Half extends SmartMonumentFrame {
        Half(SmartMonumentCanvas c, boolean a) { super(c, a, true, true, SectorColour.SCARLET, Blocks.RED_STAINED_GLASS); }
        /** The rooms next to the gap wait for the code, the rest of half A for the relays and of half B for the lasers. */
        @Override void lit(int u, int y, int v) { power(u, y, v, u >= U0[2] ? CODE : a ? RELAYS : LASERS, light(), off()); }
        private void power(int u, int y, int v, int circuit, BlockState on, BlockState off) { c.power(x(u, v), y, z(u, v), circuit, on, off); }
        private boolean has(int u, int v) { return c.has(x(u, v), z(u, v)); }
        private BlockState at(int u, int y, int v) { return c.get(x(u, v), y, z(u, v)); }
        private boolean solid(int u, int y, int v) { BlockState is = at(u, y, v); return is != null && is.canOcclude(); }

        // ------------------------------------------------------------ structure

        /** The two halls are filled in up to where the ring is torn; the sliver beside the tower too. */
        void shell() {
            for (int x = Math.max(c.minX, 288); x <= Math.min(c.maxX, 700); x++) {
                for (int z = Math.max(c.minZ, -701); z <= Math.min(c.maxZ, -289); z++) {
                    int u = a ? x : -1 - z, v = a ? -1 - z : x;
                    if (u > v || u < 288 || u < 312 && v >= 624 || u > TORN || !interior(x, z) || toGap(x, z) <= (u < 456 ? 0 : hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 801) % 4)) { continue; }
                    int base = (int) Math.floor(x * 0.16);
                    c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
                }
            }
        }
        /** Past the last room every floor goes on until it breaks off over the void, behind a wall of glass. */
        void torn() {
            for (int u = 456; u <= TORN; u++) {
                for (int v = V0[2]; v <= V1[2]; v++) {
                    if (!has(u, v)) { continue; }
                    int tear = toGap(x(u, v), z(u, v));
                    if (tear == 0) { continue; }
                    boolean gone = tear <= 1 + hash(Math.floorDiv(u, 2), Math.floorDiv(v, 2), 801) % 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || r.r != 2) { continue; }
                        if (gone) { box(u, u, r.y - 2, r.y + r.high + 1, v, v, AIR); continue; }
                        box(u, u, r.y, r.y + r.high - 1, v, v, AIR);
                        set(u, r.y - 1, v, paving(u, v, 0, r.y));
                        if (u == 456) {
                            boolean door = v >= 573 && v <= 577;
                            for (int k = 0; k < r.high; k++) { set(u, r.y + k, v, door && k < 4 ? AIR : door && k == 4 || k == 0 || v % 8 == 0 ? b(k == 4 ? pipe() : polished()) : k % 7 == 6 ? metal() : glazing); }
                        }
                    }
                }
            }
        }
        void links() {
            if (a) {
                link(360, GATE_FIRST, 23, 27, 5, 8); link(360, GATE_FIRST, 1, 5, 6, 9); link(360, GATE_FIRST, -22, -17, 5, 8); link(360, GATE_FIRST, -45, -41, 6, 9);
                link(408, GATE_SECOND, 27, 36, 5, 8); link(408, GATE_SECOND, 5, 12, 5, 8); link(408, GATE_SECOND, -17, -13, 5, 8); link(408, GATE_SECOND, -41, -36, 5, 8);
                climb(318, 686, -45, -22, 1); climb(352, 605, -22, 1, -1); climb(318, 686, 1, 23, 1);
                climb(366, 638, -41, -17, 1); climb(400, 557, -17, 5, -1); climb(366, 638, 5, 27, 1);
                climb(412, 613, -36, -13, 1); climb(446, 603, -13, 12, -1); climb(412, 613, 12, 36, 1);
            } else {
                link(360, GATE_FIRST, 62, 54, 6, 10); link(360, GATE_FIRST, 39, 31, 5, 8); link(360, GATE_FIRST, 16, 8, 5, 8); link(360, GATE_FIRST, -5, -14, 5, 7);
                link(408, GATE_SECOND, 54, 58, 5, 9); link(408, GATE_SECOND, 31, 36, 5, 8); link(408, GATE_SECOND, 8, 13, 5, 8); link(408, GATE_SECOND, -14, -12, 5, 8);
                climb(318, 686, -5, 16, 1); climb(352, 605, 16, 39, -1); climb(318, 686, 39, 62, 1);
                climb(366, 638, -14, 8, 1); climb(400, 557, 8, 31, -1); climb(366, 638, 31, 54, 1);
                climb(412, 613, -12, 13, 1); climb(446, 603, 13, 36, -1); climb(412, 613, 36, 58, 1);
            }
        }
        /** Tall windows of red glass, as in the rest of the ring, wherever they clear the light strip outside and the floors inside. */
        void windows() {
            BlockState glass = c.preview() ? b(FILLER) : glass();
            int[][] outer = {{322, 692}, {344, 692}, {392, 644}, {418, 620}, {442, 620}}, inner = {{322, 600}, {344, 600}, {368, 552}, {392, 552}, {416, 528}};
            for (int[][] side : new int[][][]{outer, inner}) {
                for (int[] at : side) {
                    int u = at[0], v = at[1], strip = (int) Math.floor(x(u, v) * 0.16) - 43, room = side == outer ? v - 1 : v + 4;
                    for (Room r : ROOMS) {
                        if (r.a != a || u < r.u0() || u > r.u1() || r == SERVERS || r == DOCKS || side == inner && (r == COUNCIL && u == 392) || side == outer && r == WATCH) { continue; }
                        for (int y1 : new int[]{r.y + 12, r.y + r.high - 4}) {
                            if (y1 - 10 <= strip + 5 && y1 + 1 >= strip - 5) { continue; }
                            paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? b(polished()) : pv == v + 1 || pv == v + 2 ? glass : AIR);
                            if (!c.preview()) { box(u, u + 5, y1 - 9, y1, room, room, AIR); }
                            break;
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------ what covers the walls

        /** Between the pillars of the long walls: screens, racks, banners, weapons. */
        void walls(Room r) {
            for (int v : new int[]{r.v0(), r.v1()}) {
                Direction inwards = v == r.v0() ? out : in;
                for (int u = r.u0(); u <= r.u1(); u++) {
                    int bay = Math.floorDiv(u - r.u0() - 3, 8), n = Math.floorMod(u - r.u0() - 3, 8);
                    if (!has(u, v)) { continue; }
                    if (n == 0) { if (b(pillarBlock()).equals(at(u, r.y + 7, v))) { set(u, r.y + 7, v, light()); } continue; }
                    int kind = hash(bay, v, r.y) % 5, high = Math.min(11, r.high - 5);
                    for (int k = 0; k <= high; k++) { if (at(u, r.y + k, v) == null) { set(u, r.y + k, v, panel(kind, n, k, high, u, r.y, v, inwards)); } }
                }
            }
            // The walls across, clear of doors and stairs.
            for (int u : r.r == 2 ? new int[]{r.u0()} : new int[]{r.u0(), r.u1()}) {
                for (int v = r.v0() + 9; v <= r.v1() - 9; v++) {
                    boolean door = Math.abs(v - 660) < 11 && r.r == 0 && u == r.u0() || Math.abs(v - GATE_FIRST) < 10 && r.r < 2 && (r.r == 0) == (u == r.u1()) || Math.abs(v - GATE_SECOND) < 10 && r.r > 0 && (r.r == 1) == (u == r.u1());
                    if (door || !has(u, v)) { continue; }
                    int bay = Math.floorDiv(v, 8), n = Math.floorMod(v, 8), high = Math.min(11, r.high - 5);
                    for (int k = 0; k <= high; k++) {
                        if (at(u, r.y + k, v) == null) { set(u, r.y + k, v, n == 0 ? k == 7 ? light() : b(pillarBlock()) : panel(hash(bay, u, r.y) % 5, n, k, high, v, r.y, u, u == r.u0() ? fwd : back)); }
                    }
                }
            }
        }
        /** Seven blocks of wall, n from 1 to 7. */
        private BlockState panel(int kind, int n, int k, int high, int along, int y, int salt, Direction inwards) {
            boolean edge = n == 1 || n == 7 || k == high;
            if (k == 0) { return b(polished()); }
            return switch (kind) {
                case 0 -> k < 3 ? edge ? metal() : grey() : edge || k == 3 ? b(pipe()) : k % 2 == 0 && n - 1 < 2 + hash(k, salt, y) % 6 && hash(along, k, 5) % 5 > 0 ? light() : black();   // a readout
                case 1 -> edge ? metal() : k % 3 == 1 && hash(along, k, salt) % 3 == 0 ? light() : k % 3 == 0 ? grey() : black();   // servers
                case 2 -> k == high - 1 && n % 2 == 0 && n > 1 && n < 7 ? banner(n == 4, inwards) : null;
                case 3 -> edge ? b(pillarBlock()) : k == high - 1 || k == 1 ? metal() : n == 4 ? red() : n % 2 == 1 ? grey() : black();
                default -> edge ? b(polished()) : Math.abs(n - 4) + Math.abs(k - high / 2 - 1) == 2 ? light() : Math.abs(n - 4) + Math.abs(k - high / 2 - 1) < 2 ? red() : black();   // the badge
            };
        }
        /** Lines of light: over the panels all along the long walls, and two under every ceiling. */
        void neon() {
            for (Room r : ROOMS) {
                if (r.a != a) { continue; }
                for (int u = r.u0(); u <= r.u1(); u++) { for (int v : new int[]{r.v0(), r.v1()}) { neon(u, r.y + Math.min(11, r.high - 5) + 1, v, true); } }
                for (int v = r.v0() + 2; v <= r.v1() - 2; v++) { for (int u : new int[]{r.u0() + 14, r.u1() - 14}) { neon(u, r.y + r.high - 1, v, solid(u, r.y + r.high, v)); } }
            }
        }
        private void neon(int u, int y, int v, boolean held) { if (held && has(u, v) && at(u, y, v) == null) { set(u, y, v, pipe()); } }
        /** Red carpet along the way from door to door, wherever the floor is bare. */
        void runners() {
            for (Room r : ROOMS) {
                if (r.a != a || r == SERVERS || r.style == 2) { continue; }
                if (r.r == 0) { carpet(326, 334, 658, 661, r.y); carpet(331, 334, 624, 661, r.y); carpet(331, 359, 622, 625, r.y); }
                if (r.r == 1) { carpet(362, 370, 622, 625, r.y); carpet(367, 370, 586, 625, r.y); carpet(367, 407, 586, 589, r.y); }
                if (r.r == 2) { carpet(410, 417, 586, 589, r.y); }
            }
        }
        private void carpet(int u0, int u1, int v0, int v1, int y) {
            for (int u = u0; u <= u1; u++) {
                for (int v = v0; v <= v1; v++) {
                    if (!has(u, v) || at(u, y, v) != null || !solid(u, y - 1, v) || at(u, y - 1, v).getBlock() instanceof net.minecraft.world.level.block.StairBlock) { continue; }
                    boolean border = u1 - u0 > v1 - v0 ? v == v0 || v == v1 : u == u0 || u == u1;
                    set(u, y, v, border ? Blocks.BLACK_CARPET : Blocks.RED_CARPET);
                }
            }
        }

        // ------------------------------------------------------------ furniture

        /** A row of servers. */
        private void rack(int u0, int u1, int v0, int v1, int y, int high) {
            paint(u0, u1, y, y + high, v0, v1, (u, py, v) -> {
                int k = py - y, n = u1 - u0 > v1 - v0 ? u - u0 : v - v0, last = Math.max(u1 - u0, v1 - v0);
                return k == 0 || k == high ? b(polished()) : n % 6 == 0 || n == last ? metal() : k % 3 == 2 && hash(u, py, v) % 3 == 0 ? light() : k % 3 == 0 ? grey() : black();
            });
        }
        /** A desk of screens along v, seen from {@code viewer} (fwd or back). */
        private void bank(int v0, int v1, int u, int y, Direction viewer) {
            int s = viewer == fwd ? 1 : -1;
            for (int v = v0; v <= v1; v++) {
                boolean screen = (v - v0) % 3 == 1;
                set(u, y, v, polished()); set(u, y + 1, v, screen ? light() : stairs(viewer.getOpposite()));
                if (screen) { set(u + 2 * s, y, v, seat(viewer)); }
            }
        }
        /** A round table that throws its light up. */
        private void projector(int cu, int cv, int y, double r) {
            int e = (int) Math.ceil(r);
            paint(cu - e, cu + e, y, y, cv - e, cv + e, (u, py, v) -> { double d = Math.hypot(u - cu, v - cv); return d > r ? null : d > r - 1.1 ? b(polished()) : d > r - 2.2 ? b(pipe()) : black(); });
        }
        private void ball(int cu, int cy, int cv, double r, Paint p) {
            int e = (int) Math.ceil(r);
            paint(cu - e, cu + e, cy - e, cy + e, cv - e, cv + e, (u, y, v) -> Math.sqrt((u - cu) * (u - cu) + (y - cy) * (y - cy) + (v - cv) * (v - cv)) <= r ? p.at(u, y, v) : null);
        }
        /** A dish on a mast, looking up and to one side. */
        private void dish(int cu, int cv, int y, int mast, int r) {
            box(cu - 1, cu + 1, y, y, cv - 1, cv + 1, polished()); box(cu, cu, y + 1, y + mast, cv, cv, pillarBlock());
            int cy = y + mast + r;
            paint(cu - r, cu + r, cy - r, cy + r, cv - r, cv + r, (u, py, v) -> {
                double d = Math.sqrt((u - cu) * (u - cu) + (py - cy) * (py - cy) + (v - cv) * (v - cv)), lean = (u - cu) * 0.6 + (py - cy) * 0.8;
                return lean < 0.5 && d <= r + 0.3 && d > r - 0.9 ? lean > -1 ? b(pipe()) : metal() : d < 1 ? light() : null;
            });
        }
        /** The panel of one of the code's figures, eleven by eleven, on a wall across v. */
        private void clue(int dial) {
            int u0 = CLUES[dial][1], y0 = CLUES[dial][2], v = CLUES[dial][3];
            paint(u0, u0 + 10, y0, y0 + 10, v, v, (u, y, pv) -> {
                int n = u - u0, k = 10 - (y - y0);
                if (n == 0 || n == 10 || k == 0 || k == 10) { return b(tint(dial)); }
                int col = (n - 1) / 3, row = (k - 1) / 3;
                if ((n - 1) % 3 == 1 && (k - 1) % 3 == 1) { return pip(FIGURES[dial], col, row) ? light() : black(); }
                return pip(FIGURES[dial], col, row) && ((n - 1) % 3 == 1 || (k - 1) % 3 == 1) ? red() : black();
            });
        }
        private static boolean pip(int figure, int col, int row) {
            if (col == 1) { return row == 1 && figure % 2 == 1; }
            if (row == 1) { return figure == 6; }
            return figure >= 4 || figure >= 2 && (col == 0) == (row == 0);
        }

        // ------------------------------------------------------------ half A, by the seventh tower

        /** Where the ring talked to the rest of the Offline. */
        void radio() {
            int y = ROOMS[0].y;
            dish(342, 668, y, 4, 5); dish(342, 640, y, 4, 5);
            for (int v = 630; v <= 680; v += 10) { box(355, 355, y, y + 13, v, v, metal()); for (int k = 3; k < 14; k += 4) { box(354, 356, y + k, y + k, v, v, pipe()); } set(355, y + 14, v, light()); }
            bank(636, 652, 327, y, fwd); bank(666, 680, 327, y, fwd);
            desk(338, 354, 626, y, in);
            rack(336, 348, 612, 613, y, 7); projector(341, 654, y, 3); set(341, y + 1, 654, light());
        }
        /** Everybody who came in was looked at here. */
        void checkpoint() {
            int y = ROOMS[1].y;
            for (int v : new int[]{648, 670}) {
                for (int u : new int[]{327, 332, 337}) { paint(u, u, y, y + 7, v - 4, v + 3, (pu, py, pv) -> { int d = pv < v ? v - 1 - pv : pv - v; return d == 3 || py == y + 7 ? (py - y) % 3 == 1 ? light() : metal() : null; }); }
            }
            for (int v : new int[]{644, 653, 666, 675}) { box(340, 347, y, y, v, v, polished()); box(340, 347, y + 1, y + 1, v, v, slab()); set(343, y + 1, v, light()); }
            for (int v : new int[]{640, 678}) { bust(350, y, v, back, v); }
            c.guardian(x(351, 660), y, z(351, 660), back, false);
            desk(340, 350, 614, y, in); crates(327, 330, 616, 622, y, 2, 802);
        }
        /** The great radar, and the first figure. */
        void radar() {
            int y = RADAR.y, cu = 344, cv = 650;
            paint(cu - 11, cu + 10, y, y + 1, cv - 11, cv + 10, (u, py, v) -> {
                double r = Math.hypot(u - cu + 0.5, v - cv + 0.5), turn = (Math.toDegrees(Math.atan2(v - cv + 0.5, u - cu + 0.5)) + 360) % 360;
                if (r > 10.8) { return null; }
                if (py > y) { return r > 9.8 ? (int) turn % 45 < 6 ? light() : b(polished()) : r < 9 && hash(u, v, 803) % 47 == 0 ? b(Blocks.REDSTONE_TORCH) : null; }
                return r > 9.8 ? b(polished()) : (int) r == 3 || (int) r == 6 || (int) r == 9 ? red() : turn > 20 && turn < 62 ? turn < 34 ? light() : b(Blocks.RED_STAINED_GLASS) : u == cu || v == cv ? grey() : black();
            });
            for (int[] at : new int[][]{{cu, cv}, {cu - 5, cv + 3}, {cu + 4, cv - 6}}) { set(at[0], y, at[1], light()); }
            desk(334, 354, 636, y, in); desk(334, 354, 665, y, out); bank(642, 658, 328, y, back);
            box(338, 350, y, y + 13, 677, 678, polished()); box(338, 350, y + 1, y + 1, 677, 677, pipe()); box(338, 350, y + 1, y + 12, 679, 679, metal()); rack(326, 332, 676, 677, y, 9);
            lamp(cu, y + 19, cv, 6);
            clue(0);
        }
        void stores() {
            int y = ROOMS[3].y;
            for (int v : new int[]{632, 642, 672}) { crates(338, 354, v, v + 5, y, 5, v); }
            for (int v : new int[]{610, 640, 680}) { box(327, 327, y, y + 10, v, v, pillarBlock()); set(327, y + 5, v, light()); }
            for (int s : new int[]{0, 1}) {   // two loaders
                int v = 650 + s * 16;
                box(344, 350, y + 1, y + 2, v, v + 3, red()); box(343, 343, y, y + 6, v, v + 3, metal()); box(338, 342, y + 1, y + 1, v, v, metal()); box(338, 342, y + 1, y + 1, v + 3, v + 3, metal());
                for (int u : new int[]{345, 349}) { for (int w : new int[]{v, v + 3}) { set(u, y, w, black()); } }
                box(346, 349, y + 3, y + 4, v, v + 3, Blocks.RED_STAINED_GLASS); box(346, 349, y + 5, y + 5, v, v + 3, polished()); set(344, y + 3, v + 1, light());
            }
            shelves(330, 346, 614, y, 6, 804);
        }
        /** The ring itself, small and made of light: each sector in its own colour, the Cube in the middle. */
        void ringMap() {
            int y = ROOMS[4].y, cu = 386, cv = 600;
            projector(cu, cv, y, 13);
            paint(cu - 13, cu + 12, y + 4, y + 11, cv - 13, cv + 12, (u, py, v) -> {
                double du = u - cu + 0.5, dv = v - cv + 0.5, r = Math.hypot(du, dv), turn = (Math.toDegrees(Math.atan2(-dv, du)) + 360) % 360;   // as on a map: u is x, and v goes north
                int tilt = (int) Math.round(du * 0.16), k = py - y - 7 - tilt;
                for (int i = 0; i < 8; i++) { double t = Math.toRadians(22.5 + 45 * i); if (Math.hypot(du - Math.cos(t) * 11, dv + Math.sin(t) * 11) < 1.3) { return k >= -2 && k <= 3 ? k == 3 ? light() : b(polished()) : null; } }
                double side = Math.floorMod((int) Math.round(turn), 90);
                if (r < 12.7 && r > 9.7 && Math.abs(k) <= 1) { return side > 43 && side < 48 && ((int) turn / 90) % 2 >= 0 ? null : Math.abs(k) == 1 ? b(polished()) : b(SectorColour.values()[(int) (((turn + 22.5) % 360) / 45)].light()); }
                return Math.max(Math.abs(du), Math.abs(dv)) < 2 && Math.abs(py - y - 7) < 2 ? red() : null;
            });
            for (int[] at : new int[][]{{0, 0}, {-11, -4}, {10, 3}, {-4, 10}, {3, -11}}) { box(cu + at[0], cu + at[0], y + 1, y + 4, cv + at[1], cv + at[1], Blocks.RED_STAINED_GLASS); }
            desk(378, 394, 581, y, in); desk(378, 394, 618, y, out); lamp(cu, y + 18, cv, 4);
            for (int v : new int[]{570, 632}) { bust(400, y, v, back, v); bust(372, y, v, fwd, v + 1); }
        }
        /** Four dials and a terminal: the code. */
        void cipher() {
            int y = CIPHER.y;
            paint(372, 396, y, y + 9, 603, 604, (u, py, v) -> {
                int k = py - y;
                if (k == 0 || k == 9 || u == 372 || u == 396) { return k == 9 || k == 0 ? b(polished()) : metal(); }
                for (int i = 0; i < DIALS; i++) { int d = Math.abs(u - DIAL_U[i]); if (d <= 1 && k >= 3 && k <= 6) { return b(tint(i)); } }
                return Math.abs(u - 384) <= 1 && k > 2 && k < 8 ? light() : (u + k) % 4 == 0 ? red() : black();
            });
            for (int i = 0; i < DIALS; i++) {
                box(DIAL_U[i] - 1, DIAL_U[i] + 1, y - 1, y - 1, 599, 601, tint(i)); set(DIAL_U[i], y, 600, tint(i));
                set(DIAL_U[i], y + 1, 600, ModBlocks.SMART_DIAL.get());
            }
            set(384, y, 600, polished()); terminal(CODE, in);
            for (int u = 374; u <= 394; u += 5) { set(u, y - 1, 596, light()); }
            for (int v : new int[]{572, 612, 620}) { rack(376, 396, v, v + 1, y, 8); }
            desk(376, 392, 590, y, out);
            for (int u : new int[]{372, 396}) { lamp(u, y + 18, 596, 6); }
        }
        private void terminal(int index, Direction facing) {
            int[] at = TERMINAL[index];
            set(at[0], at[1], at[2], horizontal(ModBlocks.SMART_TERMINAL.get(), facing));
        }
        /** A wall of screens from which the whole ring was watched, and the second figure. */
        void watch() {
            int y = WATCH.y;
            paint(374, 398, y + 1, y + 13, 610, 611, (u, py, v) -> {
                int n = (u - 374) % 6, k = (py - y - 1) % 4, one = (u - 374) / 6 + (py - y - 1) / 4 * 4;
                if (n == 0 || k == 0) { return metal(); }
                SectorColour colour = SectorColour.values()[one % 8];
                return hash(u, py, 805) % 4 == 0 ? b(colour.light()) : hash(u / 2, py, one) % 3 == 0 ? b(colour.bricks()) : black();
            });
            box(374, 398, y, y, 609, 612, polished());
            for (int v : new int[]{604, 598}) { desk(376, 396, v, y, in); }
            for (int v : new int[]{576, 570}) { desk(376, 396, v, y, out); }
            box(382, 390, y, y, 581, 583, table()); for (int u = 382; u <= 390; u += 4) { set(u, y, 580, seat(in)); }
            rack(376, 396, 618, 619, y, 8);
            clue(1);
        }
        /** The board of relays: three by three, all of them have to be on. */
        void board() {
            int y = BOARD.y;
            paint(376, 394, y, y + 9, 597, 599, (u, py, v) -> {
                int k = py - y;
                boolean rim = u == 376 || u == 394 || k == 9 || k == 0;
                return rim ? metal() : v == 597 && k >= 1 && k <= 6 && u >= 381 && u <= 387 ? black() : (u + k) % 5 == 0 && v == 597 && (u < 380 || u > 388) ? light() : b(joint());
            });
            for (int i = 0; i < SIDE * SIDE; i++) { set(382 + i % SIDE * 2, y + 1 + i / SIDE * 2, 596, b(ModBlocks.SMART_RELAY.get()).setValue(SmartRelayBlock.LIT, begins(i))); }
            box(389, 391, y, y, 593, 595, polished()); terminal(RELAYS, in);
            paint(380, 388, y - 1, y - 1, 590, 595, (u, py, v) -> u == 380 || u == 388 || v == 590 ? light() : grey());
            // Transformers, joined over one's head.
            for (int v : new int[]{572, 610, 624}) {
                for (int u : new int[]{378, 386, 394}) {
                    box(u - 2, u + 2, y, y + 4, v - 1, v + 2, metal()); box(u - 2, u + 2, y + 2, y + 2, v - 1, v + 2, pipe());
                    for (int d : new int[]{-1, 1}) { box(u + d, u + d, y + 5, y + 8, v, v, polished()); set(u + d, y + 9, v, light()); }
                }
                box(376, 396, y + 10, y + 10, v, v, pipe());
            }
            box(384, 384, y + 10, y + 10, 572, 624, pipe());
        }
        /** The last room before the bridge: two colossi, banners, and the pier beyond the glass. */
        void anteroom(Room r) {
            int y = r.y;
            for (int v : new int[]{549, 569}) { c.guardian(x(448, v), y, z(448, v), back, true); box(422, 426, y, y, v - 1, v + 1, polished()); c.sword(x(424, v), y + 1, z(424, v), a, 14); }
            for (int u = 418; u <= 452; u += 8) { for (int v : new int[]{541, 580}) { box(u, u, y, y + r.high - 2, v, v, pillarBlock()); set(u, y + 6, v, light()); set(u, y + 1, v, light()); } }
            for (int u : new int[]{421, 429, 437}) { bust(u, y, 596, in, u); }
            box(418, 455, y - 1, y - 1, 556, 561, red()); box(418, 455, y - 1, y - 1, 558, 559, light());
            desk(430, 442, 590, y, in);
        }
        void armoury() {
            int y = ROOMS[9].y;
            for (int v : new int[]{540, 552, 564}) {
                paint(420, 446, y, y + 6, v, v + 1, (u, py, pv) -> { int n = (u - 420) % 4, k = py - y; return k == 0 || k == 6 ? b(polished()) : n == 0 ? metal() : n == 2 ? k == 2 ? b(pipe()) : k > 2 ? pv == v ? light() : grey() : grey() : black(); });
            }
            for (int u = 422; u <= 446; u += 8) { c.sword(x(u, 576), y, z(u, 576), a, 12); }
            for (int v : new int[]{534, 546, 558}) { box(450, 452, y, y + 2, v, v + 3, metal()); box(450, 452, y + 3, y + 3, v, v + 3, slab()); }
            crates(424, 440, 594, 599, y, 3, 806); shelves(420, 446, 583, y, 5, 820);
            for (int u = 422; u <= 446; u += 6) { bust(u, y, 589, in, u); }
        }
        /** Targets at the end of six lanes. */
        void range() {
            int y = ROOMS[10].y;
            for (int i = 0; i < 6; i++) {
                int v = 536 + i * 7;
                box(424, 452, y, y + 2, v + 6, v + 6, metal()); box(424, 452, y + 3, y + 3, v + 6, v + 6, slab());
                ball(450, y + 4, v + 3, 2.4, (u, py, pv) -> u != 450 ? null : Math.hypot(py - y - 4, pv - v - 3) < 0.8 ? light() : Math.hypot(py - y - 4, pv - v - 3) < 1.8 ? b(Blocks.WHITE_CONCRETE) : red());
                box(450, 450, y, y + 1, v + 3, v + 3, pillarBlock()); box(424, 424, y, y, v + 1, v + 5, polished()); set(424, y + 1, v + 1, Blocks.LANTERN);
                box(425, 449, y - 1, y - 1, v + 3, v + 3, i % 2 == 0 ? grey() : red());
            }
            shelves(426, 444, 598, y, 4, 807); rack(424, 446, 591, 592, y, 6); crates(424, 446, 582, 587, y, 3, 821);
        }
        void batteries() {
            int y = ROOMS[11].y;
            for (int u : new int[]{426, 438, 449}) {
                for (int v : new int[]{542, 554, 566}) {
                    box(u - 3, u + 2, y, y, v - 3, v + 2, polished());
                    paint(u - 3, u + 2, y + 1, y + 11, v - 3, v + 2, (pu, py, pv) -> { double d = Math.hypot(pu - u + 0.5, pv - v + 0.5); int k = py - y; return d > 3 ? null : k == 11 ? d < 1.5 ? light() : metal() : k % 4 == 1 ? b(pipe()) : d > 2 ? k > 8 - hash(u, v, 808) % 6 ? b(Blocks.RED_STAINED_GLASS) : metal() : light(); });
                }
            }
            for (int v : new int[]{542, 554, 566}) { box(429, 446, y, y, v, v, pipe()); }
            bank(574, 580, 446, y, back); rack(422, 446, 584, 585, y, 9); desk(424, 444, 592, y, in);
        }

        // ------------------------------------------------------------ half B, by the eighth tower

        /** The great war room: a table with the whole dimension on it, tiers of seats and a balcony. */
        void war() {
            int y = ROOMS[12].y;
            gallery(ROOMS[12], 11, 615, 328);
            paint(334, 349, y, y + 5, 634, 655, (u, py, v) -> {
                boolean rim = u == 334 || u == 349 || v == 634 || v == 655;
                int k = py - y, land = (int) Math.round(2.2 + 1.3 * Math.sin(u * 0.7) + 1.3 * Math.cos(v * 0.5 + u * 0.2));
                if (k == 0) { return rim ? b(polished()) : metal(); }
                return rim ? k == 1 ? (u + v) % 5 == 0 ? light() : b(polished()) : null : k < land ? b(k == land - 1 ? ModBlocks.SMART_CRUST.get() : ModBlocks.SMART_FRACTURED_SOIL.get()) : k == 1 ? b(Blocks.RED_STAINED_GLASS) : k == land && hash(u, v, 809) % 13 == 0 ? b(Blocks.REDSTONE_TORCH) : null;
            });
            for (int v = 636; v <= 654; v += 3) { set(332, y, v, seat(back)); set(351, y, v, seat(fwd)); }
            for (int i = 0; i < 5; i++) { int v = 670 + i * 3; box(328, 352, y, y + i, v, v + 2, polished()); for (int u = 329; u <= 351; u++) { if (u % 8 != 0) { set(u, y + i + 1, v + 1, seat(out)); } else { set(u, y + i + 1, v + 1, light()); } } if (i > 0) { box(338, 342, y + i, y + i, v, v, stairs(out)); } }
            for (int v : new int[]{640, 650}) { lamp(341, y + 23, v, 8); }
        }
        void staff() {
            int y = ROOMS[13].y;
            for (int v : new int[]{632, 640, 648, 668, 676}) { desk(338, 354, v, y, in); }
            for (int v : new int[]{636, 644, 672}) { set(336, y, v, Blocks.POTTED_CRIMSON_FUNGUS); }
            shelves(338, 350, 613, y, 5, 810); shelves(326, 329, 676, y, 5, 811); screen(338, 354, y + 6, y + 14, 684);
            box(338, 354, y, y + 5, 684, 684, metal());
            for (int v : new int[]{644, 672}) { lamp(346, y + 19, v, 6); }
        }
        void barracks() {
            int y = ROOMS[14].y;
            for (int v : new int[]{632, 637, 642, 672, 677}) {
                for (int u = 340; u <= 355; u += 5) {
                    for (int k : new int[]{0, 3}) { c.bed(x(u, v), y + k, z(u, v), fwd); }
                    box(u, u + 1, y + 2, y + 2, v, v, slab()); box(u + 2, u + 2, y, y + 4, v, v, pillarBlock()); set(u + 2, y + 5, v, light());
                }
            }
            for (int v : new int[]{613, 616}) { for (int u = 338; u <= 350; u += 2) { set(u, y, v, barrel(out)); set(u, y + 1, v, metal()); } }
            box(340, 352, y, y, 625, 626, table()); for (int u = 341; u <= 351; u += 2) { set(u, y, 624, seat(in)); set(u, y, 627, seat(out)); }
            box(327, 329, y, y, 636, 644, table()); for (int v = 637; v < 645; v += 3) { set(330, y, v, seat(fwd)); }
        }
        /** Rows of servers around a closed corridor full of lasers. */
        void servers() {
            int y = SERVERS.y;
            for (int v = 634; v <= 676; v += 7) { rack(326, 334, v, v + 1, y, 12); rack(352, 358, v, v + 1, y, 12); }
            rack(326, 330, 612, 613, y, 10); rack(338, 350, 612, 613, y, 10);
            paint(LANE0 - 1, LANE1 + 1, y - 1, y + LANE_HIGH, WAY_IN, WAY_OUT, (u, py, v) -> {
                int k = py - y; boolean side = u < LANE0 || u > LANE1;
                if (k == -1) { return b(ModBlocks.SMART_SEALED_METAL.get()); }
                if (k == LANE_HIGH) { return side || v % 10 != 5 ? b(ModBlocks.SMART_SEALED_METAL.get()) : light(); }
                if (v == WAY_OUT) { return b(ModBlocks.SMART_SEALED_METAL.get()); }
                return !side ? AIR : k > 0 && k < 4 && v % 5 > 1 && v < 670 ? bars(a ? Direction.Axis.X : Direction.Axis.Z) : b(ModBlocks.SMART_SEALED_METAL.get());
            });
            // A frame of light where each fence of beams is; the way in wears a brighter one.
            for (int v : SmartLaserFences.lines()) { for (int u = LANE0; u <= LANE1; u++) { set(u, y - 1, v, red()); set(u, y + LANE_HIGH, v, b(pipe())); } for (int k = 0; k < LANE_HIGH; k++) { set(LANE0 - 1, y + k, v, k % 2 == 0 ? pipe() : ModBlocks.SMART_SEALED_METAL.get()); set(LANE1 + 1, y + k, v, k % 2 == 0 ? pipe() : ModBlocks.SMART_SEALED_METAL.get()); } }
            paint(LANE0 - 2, LANE1 + 2, y, y + LANE_HIGH + 1, WAY_IN - 1, WAY_IN - 1, (u, py, v) -> u >= LANE0 && u <= LANE1 && py < y + LANE_HIGH ? null : u == LANE0 - 2 || u == LANE1 + 2 || py == y + LANE_HIGH + 1 ? b(polished()) : light());
            box(LANE0, LANE1, y - 1, y - 1, WAY_IN - 3, WAY_IN - 1, Blocks.YELLOW_CONCRETE); for (int u = LANE0; u <= LANE1; u += 2) { box(u, u, y - 1, y - 1, WAY_IN - 3, WAY_IN - 1, black()); }
            set(343, y, 680, b(ModBlocks.SMART_SEALED_METAL.get())); terminal(LASERS, in);
        }
        /** Eight chairs, one for each sector, under the eyes of the Offline. The third figure. */
        void council() {
            int y = COUNCIL.y;
            paint(377, 392, y, y, 596, 616, (u, py, v) -> { double d = Math.hypot((u - 384.5) / 7.5, (v - 606) / 10.5); return d > 1 ? null : d > 0.82 ? b(polished()) : d > 0.68 ? b(pipe()) : table(); });
            for (int i = 0; i < 8; i++) {
                double turn = Math.toRadians(22.5 + 45 * i);
                int u = (int) Math.round(384.5 + Math.cos(turn) * 9.6), v = (int) Math.round(606 + Math.sin(turn) * 12.6);
                Direction back = Math.abs(Math.cos(turn)) * 1.2 > Math.abs(Math.sin(turn)) ? Math.cos(turn) > 0 ? fwd : this.back : Math.sin(turn) > 0 ? out : in;
                SectorColour colour = SectorColour.values()[i];
                set(u, y, v, seat(back));
                int bu = back == fwd ? u + 1 : back == this.back ? u - 1 : u, bv = back == out ? v + 1 : back == in ? v - 1 : v;
                box(bu, bu, y, y + 2, bv, bv, colour.bricks()); set(bu, y + 3, bv, colour.light());
            }
            for (int v = 600; v <= 612; v += 6) { set(384, y + 1, v, Blocks.LANTERN); }
            for (int v : new int[]{572, 632}) { for (int u = 376; u <= 400; u += 8) { bust(u, y, v, v < 600 ? out : in, u + v); } }
            // The Cube, for them to look at.
            projector(384, 584, y, 5.5); box(381, 387, y + 4, y + 10, 581, 587, Blocks.RED_STAINED_GLASS); box(383, 385, y + 6, y + 8, 583, 585, light());
            clue(2);
            for (int v : new int[]{598, 614}) { lamp(384, y + 24, v, 9); }
        }
        /** The commander's own rooms. */
        void quarters() {
            int y = ROOMS[17].y;
            for (int d = 0; d < 2; d++) { c.bed(x(392, 618 + d), y, z(392, 618 + d), fwd); }
            box(389, 397, y, y, 615, 616, polished()); box(396, 397, y, y + 5, 615, 622, red()); box(396, 397, y + 6, y + 6, 615, 622, polished()); set(390, y + 1, 615, Blocks.LANTERN);
            box(384, 398, y + 7, y + 7, 612, 624, polished()); for (int u : new int[]{384, 398}) { for (int v : new int[]{612, 624}) { box(u, u, y, y + 6, v, v, pillarBlock()); } }
            box(385, 397, y + 7, y + 7, 613, 623, light());
            shelves(376, 398, 632, y, 7, 812); shelves(376, 390, 570, y, 6, 813);
            box(378, 386, y, y, 598, 600, table()); set(382, y, 602, seat(out)); set(380, y + 1, 599, Blocks.LANTERN); set(384, y + 1, 599, head(hero(2), in));
            for (int u : new int[]{394, 400}) { bust(u, y, 602, back, u); }
            // Where the commander rests: a rug, a low table between two sofas, and a tank.
            for (int u = 376; u <= 390; u++) { for (int v = 577; v <= 591; v++) { set(u, y, v, u == 376 || u == 390 || v == 577 || v == 591 ? Blocks.BLACK_CARPET : Blocks.RED_CARPET); } }
            box(380, 386, y, y, 583, 585, table()); set(383, y + 1, 584, Blocks.LANTERN);
            for (int u = 379; u <= 387; u++) { set(u, y, 580, seat(in)); set(u, y, 588, seat(out)); }
            vat(397, 590, y, 8, (u, py, v) -> water());
            c.sword(x(400, 574), y, z(400, 574), a, 13); box(399, 401, y, y, 573, 575, polished());
        }
        void canteen() {
            int y = ROOMS[18].y;
            for (int v : new int[]{580, 588, 598, 606, 614, 622}) {
                box(376, 396, y, y, v, v + 1, table());
                for (int u = 377; u <= 395; u += 2) { set(u, y, v - 1, seat(in)); set(u, y, v + 2, seat(out)); if (u % 4 == 1) { set(u, y + 1, v, u % 8 == 1 ? b(Blocks.LANTERN) : b(Blocks.CAKE)); } }
            }
            box(376, 396, y, y, 572, 572, polished()); box(376, 396, y + 1, y + 1, 572, 572, slab());
            for (int u = 376; u <= 396; u += 4) { set(u, y, 568, b(Blocks.SMOKER)); box(u + 1, u + 2, y, y, 568, 568, barrel(out)); set(u, y + 1, 568, metal()); box(u, u, y + 2, y + 17, 568, 568, pillarBlock()); }
            for (int v : new int[]{602, 618}) { lamp(386, y + 19, v, 7); }
        }
        /** Smart water keeps the servers next door cool. */
        void cooling() {
            int y = ROOMS[19].y;
            for (int v : new int[]{566, 598, 612}) {
                paint(376, 398, y - 1, y + 1, v, v + 9, (u, py, pv) -> { boolean rim = u == 376 || u == 398 || pv == v || pv == v + 9; return rim ? py == y + 1 ? null : b(py == y ? polished() : joint()) : py == y ? water() : py < y ? (u + pv) % 6 == 0 ? light() : b(polished()) : null; });
                for (int u : new int[]{382, 392}) { box(u - 1, u, y, y + 17, v + 4, v + 5, metal()); for (int k = 4; k < 16; k += 5) { box(u - 1, u, y + k, y + k, v + 4, v + 5, pipe()); } }
            }
            for (int u : new int[]{370, 402}) { box(u, u, y + 14, y + 14, 566, 621, pipe()); }
        }
        /** A telescope as big as a house, pointed at the Cube. */
        void telescope() {
            int y = ROOMS[20].y;
            box(434, 442, y, y, 560, 568, polished()); box(436, 440, y + 1, y + 4, 562, 566, metal()); box(436, 440, y + 3, y + 3, 562, 566, pipe());
            paint(420, 452, y + 2, y + 15, 546, 580, (u, py, v) -> {   // its axis goes towards the gap, down a little and inwards
                double s = ((u - 438) * 0.8 - (v - 564) * 0.55 + (py - y - 8) * 0.24), du = u - 438 - s * 0.8, dv = v - 564 + s * 0.55, dy = py - y - 8 - s * 0.24, r = Math.sqrt(du * du + dv * dv + dy * dy), wide = s > 6 ? 3.6 : s > -6 ? 2.8 : 1.8;
                if (s < -14 || s > 15 || r > wide) { return null; }
                return s > 13.6 ? b(Blocks.RED_STAINED_GLASS) : s < -13 ? light() : r > wide - 1.1 ? Math.floorMod((int) Math.round(s), 7) == 0 ? b(pipe()) : metal() : AIR;
            });
            desk(418, 430, 590, y, in); shelves(434, 446, 596, y, 4, 814);
            for (int v : new int[]{540, 552}) { projector(422, v, y, 2.5); set(422, y + 1, v, light()); }
            // The sky as it was seen from here.
            projector(428, 582, y, 4.4); box(428, 428, y + 1, y + 2, 582, 582, pipe()); ball(428, y + 6, 582, 3.4, (u, py, v) -> hash(u, py, v) % 5 == 0 ? light() : black());
            bank(576, 594, 446, y, back);
        }
        /** Drones asleep in their docks, and some that are not. The fourth figure. */
        void docks() {
            int y = DOCKS.y;
            for (int v : new int[]{540, 550, 568, 578}) {
                for (int u = 420; u <= 444; u += 8) {
                    box(u, u + 3, y, y, v, v + 3, polished()); box(u, u, y + 1, y + 7, v, v, metal()); box(u + 3, u + 3, y + 1, y + 7, v + 3, v + 3, metal()); box(u, u + 3, y + 8, y + 8, v, v + 3, pipe());
                    if (hash(u, v, 815) % 4 > 0) { box(u + 1, u + 2, y + 3, y + 4, v + 1, v + 2, grey()); set(u + 1, y + 4, v + 1, red()); set(u + 2, y + 3, v + 1, light()); box(u + 1, u + 1, y + 5, y + 7, v + 1, v + 1, Blocks.CHAIN); }
                }
            }
            box(418, 450, y + 15, y + 15, 558, 559, pipe()); box(434, 435, y + 10, y + 14, 558, 559, metal()); desk(424, 440, 592, y, in);
            crates(420, 430, 584, 588, y, 3, 822); rack(436, 448, 585, 586, y, 7);
            clue(3);
        }
        /** The memory of the whole ring: a column of light in a cage of rings. */
        void core() {
            int y = ROOMS[23].y, cu = 436, cv = 562;
            paint(cu - 13, cu + 12, y - 1, y + 20, cv - 13, cv + 12, (u, py, v) -> {
                double du = u - cu + 0.5, dv = v - cv + 0.5, r = Math.hypot(du, dv);
                int k = py - y, turn = (int) ((Math.toDegrees(Math.atan2(dv, du)) + 360) % 360);
                if (k == -1) { return r < 12.5 ? (int) r % 4 == 0 ? light() : black() : null; }
                if (r < 3.2) { return r > 2.2 ? k % 5 == 0 ? metal() : b(Blocks.RED_STAINED_GLASS) : hash(u, py, v) % 3 == 0 ? b(SectorColour.values()[Math.floorDiv(k, 3) % 8].light()) : light(); }
                int ring = Math.floorMod(k + 1, 6);
                if (ring == 5 && r > 4.6 && r < 6.2) { return turn % 45 < 8 ? light() : metal(); }
                if (r > 9 && r < 11.4 && turn % 45 < 13 && k < 12) { return k % 4 == 3 ? light() : k == 11 ? b(polished()) : r > 10.6 || r < 9.8 ? metal() : black(); }
                return r > 3.2 && r < 6 && ring == 5 && (Math.abs(du) < 1 || Math.abs(dv) < 1) ? b(pipe()) : null;
            });
            for (int v : new int[]{541, 582}) { desk(428, 444, v, y, v < 562 ? out : in); }
            rack(422, 448, 592, 593, y, 10);
        }

        // ------------------------------------------------------------ the pier to the bridge

        /** From the torn floor to the bridge's door, through three barriers: one for each terminal. */
        void way() {
            int y = DECK;
            for (int u = 456; u <= BRIDGE - REACH + 2; u++) {
                for (int v = BRIDGE - 7; v <= BRIDGE + 6; v++) {
                    if (!has(u, v)) { continue; }
                    int d = v < BRIDGE ? BRIDGE - 1 - v : v - BRIDGE, gate = u == 486 ? CODE : u == 490 ? RELAYS : u == 494 ? LASERS : -1;
                    if (u < BRIDGE - REACH && d <= 4) { box(u, u, y, y + 8, v, v, AIR); }
                    if (d <= 3) { set(u, y - 1, v, d == 0 && u % 6 == 2 ? shine() : b(d == 3 ? pipe() : d == 0 ? ModBlocks.SMART_RUNE_BRICKS.get() : polished())); set(u, y - 2, v, d <= 1 || u % 8 < 2 ? metal() : null); if (d == 0) { set(u, y - 3, v, u % 4 == 0 ? shine() : metal()); } }
                    else if (d == 4 && u < BRIDGE - REACH) { set(u, y - 1, v, metal()); set(u, y, v, u % 8 == 0 ? b(pillarBlock()) : c.preview() ? b(polished()) : glazing); if (u % 8 == 0) { set(u, y + 1, v, shine()); } }
                    if (d == 4 && v < BRIDGE && u > PASS && u < PASS + 4) { set(u, y - 1, v, polished()); set(u, y, v, AIR); }   // on to the passage
                    if (gate < 0) { continue; }
                    for (int k = -3; k <= 8; k++) {
                        if (d >= 4 && d <= 5 || k == 7 || k == 8) { if (d <= 5) { set(u, y + k, v, k == 7 || d == 4 ? b(d == 4 && k >= 0 && k % 3 == 0 ? pipe() : polished()) : metal()); } }
                        else if (d < 4 && k >= 0 && !c.preview()) { power(u, y + k, v, gate, AIR, bars(a ? Direction.Axis.Z : Direction.Axis.X)); }
                    }
                    if (d <= gate) { set(u, y + 9, v, shine()); }   // one light, two or three on top
                }
            }
            passage();
        }
        /** While the barriers stand, one goes from one half to the other round the outside, before the great window. Each half builds its arm. */
        private void passage() {
            int y = DECK;
            for (int u = PASS; u <= PASS + 4; u++) {
                for (int v = PASS; v < BRIDGE - 5; v++) {
                    if (!has(u, v)) { continue; }
                    boolean rail = u == PASS || v == PASS || u == PASS + 4 && v >= PASS + 4;
                    box(u, u, y, y + 6, v, v, AIR);
                    set(u, y - 1, v, u == PASS + 2 && v % 6 == 2 ? shine() : b(rail ? pipe() : polished())); set(u, y - 2, v, u == PASS + 2 || v % 8 < 2 ? metal() : null);
                    if (rail) { set(u, y, v, (u + v) % 8 == 0 ? b(pillarBlock()) : c.preview() ? b(polished()) : glazing); if ((u + v) % 8 == 0) { set(u, y + 1, v, shine()); } }
                }
            }
            // The first barrier spreads its wings, so that nobody jumps round it from here.
            for (int v = BRIDGE - 12; v <= BRIDGE + 11; v++) {
                int d = v < BRIDGE ? BRIDGE - 1 - v : v - BRIDGE;
                if (d > 5) { for (int k = -3; k <= 8 - (d - 6) / 2; k++) { set(486, y + k, v, d == 8 && k % 3 == 0 ? shine() : k == 8 - (d - 6) / 2 || k == -3 ? b(polished()) : metal()); } }
            }
        }
        private BlockState shine() { return c.preview() ? b(glow()) : light(); }
    }

    // ---------------------------------------------------------------- the bridge

    /** Everything here goes by (a, b), blocks from the bridge's axis along x and Z; seen from it, the Smart Cube is at 225 degrees. */
    private record Bridge(SmartMonumentCanvas c) {
        private static final int FRONT = 225;
        private BlockState shine() { return c.preview() ? b(glow()) : b(SectorColour.SCARLET.light()); }
        private static int x(int a) { return BRIDGE + a; }
        private static int z(int b) { return -1 - (BRIDGE + b); }
        private void set(int a, int y, int b, BlockState state) { c.set(x(a), y, z(b), state); }
        private void box(int a0, int a1, int y0, int y1, int b0, int b1, BlockState state) { c.box(x(a0), x(a1), y0, y1, z(b0), z(b1), state); }
        private void power(int a, int y, int b, int circuit, BlockState on, BlockState off) { c.power(x(a), y, z(b), circuit, on, off); }
        private static double turn(double a, double b) { return (Math.toDegrees(Math.atan2(b, a)) + 360) % 360; }
        private static double from(double turn, double other) { return Math.abs(((turn - other) % 360 + 540) % 360 - 180); }

        /** Blocks from the dome's outer face inwards; negative outside. {@code k} from the deck up. */
        private static double depth(double r, int k) {
            if (k < -8) { return REACH + 1 - (-8 - k) * 1.2 - r; }
            if (k <= 12) { return REACH + (k < 0 ? 1 : 0) - r; }
            return (1 - Math.hypot(r / REACH, (k - 12) / 24.0)) * 29;
        }
        void build() {
            int reach = REACH + 3;
            if (!c.touches(x(-reach), x(reach), z(reach), z(-reach))) { return; }
            c.paint(x(-reach), x(reach), DECK - 60, DECK + 50, z(-reach), z(reach), (px, y, pz) -> {
                double a = px - BRIDGE + 0.5, b = -1 - pz - BRIDGE + 0.5;
                return cell(a, b, Math.hypot(a, b), turn(a, b), y - DECK);
            });
            if (c.preview()) { return; }   // the armour is left out from afar: the real ring only takes over where every block of the image is there
            floors(); stairs(); console(); throne(); cage(); hologram(); engines(); balcony(); plates();
        }
        private BlockState cell(double a, double b, double r, double turn, int k) {
            boolean preview = c.preview();
            if (k < -34) { return r < 2.6 - (k < -52 ? 1.4 : 0) ? k % 6 == 0 ? shine() : metal() : (k == -40 || k == -46) && r < 6.2 && r > 4.4 ? b(pipeBlock()) : (k == -40 || k == -46) && r < 5 && Math.min(Math.abs(a), Math.abs(b)) < 1 ? metal() : null; }
            if (k > 36) { return r < 1.5 ? k % 5 == 0 ? shine() : metal() : (k == 38 || k == 42) && r < 5 && Math.min(Math.abs(a), Math.abs(b)) < 1 ? b(polished()) : null; }
            double d = depth(r, k);
            if (d < 0) { return d > -2 && k > -9 ? AIR : null; }
            // The two doors, where the piers arrive.
            double side = a < -20 && Math.abs(b) < 7 ? Math.abs(b) : b < -20 && Math.abs(a) < 7 ? Math.abs(a) : 99;
            if (d < 4 && side < 7 && k >= 0 && k <= 9) { return side < 4.2 && k < 7 ? AIR : k == 9 || side > 5.6 ? b(polished()) : b(pipeBlock()); }
            double rib = Math.abs(Math.sin(Math.toRadians(((turn + 7.5) % 15) - 7.5)) * r);
            if (d < 2.4) {
                boolean front = from(turn, FRONT) < 34, middle = from(turn, FRONT) < 14, outer = d < 1.2;
                if (rib < 0.9 && !(middle && k > 0 && k < 27)) { return outer ? k % 9 == 4 ? shine() : metal() : k % 9 == 4 ? shine() : b(polished()); }
                if (k == -4 || k == -3 || k == 0 || k == -14 || k == -24) { return outer ? b(pipeBlock()) : b(polished()); }
                if (front && k > 0 && k < 27) { return k == 13 && !middle ? metal() : preview ? null : outer ? b(ModBlocks.SMART_CLEAR_GLASS.get()) : AIR; }
                if (k > 3 && k < 24 && !front) { return k == 4 || k == 23 || k == 13 ? b(polished()) : preview ? b(FILLER) : outer ? glass() : AIR; }
                return outer ? metal() : b(k % 6 == 5 ? SectorColour.SCARLET.pavement() : k % 2 == 0 ? SectorColour.SCARLET.bricks() : SectorColour.SCARLET.stone());
            }
            if (k >= 0) { return AIR; }
            if (k >= -3) { return k == -1 ? b(polished()) : metal(); }
            if (k >= -16) { return AIR; }
            return k == -17 ? b(polished()) : b(joint());
        }
        private static Block pipeBlock() { return SmartMonumentShape.pipe(); }

        /** Rings and rays of light on the deck and under it. */
        private void floors() {
            c.paint(x(-34), x(33), DECK - 1, DECK - 1, z(-34), z(33), (px, y, pz) -> {
                double a = px - BRIDGE + 0.5, b = -1 - pz - BRIDGE + 0.5, r = Math.hypot(a, b), ray = Math.abs(Math.sin(Math.toRadians(((turn(a, b) + 22.5) % 45) - 22.5)) * r);
                if (r > 33.4) { return null; }
                if (r > 18 && r < 19.2 || r > 31 && r < 32) { return shine(); }
                if (r < 5.5) { return r < 1.5 ? shine() : r > 4.4 ? b(pipeBlock()) : red(); }
                if (ray < 0.8 && r > 6 && r < 31) { return (int) r % 3 == 0 ? shine() : b(ModBlocks.SMART_RUNE_BRICKS.get()); }
                return r > 19 ? b(((int) r + (int) (turn(a, b) / 7.5)) % 2 == 0 ? polished() : pavement()) : (int) r % 6 == 0 ? grey() : hash(px, pz, 816) % 9 == 0 ? b(pavement()) : black();
            });
            c.paint(x(-25), x(24), ENGINES - 1, ENGINES - 1, z(-25), z(24), (px, y, pz) -> {
                double r = Math.hypot(px - BRIDGE + 0.5, -1 - pz - BRIDGE + 0.5);
                return r > 24 ? null : (int) r % 8 == 7 ? shine() : (px + pz) % 5 == 0 ? grey() : metal();
            });
            // Lamps under the deck, and in the dome: these wait for the commander's fall.
            for (int a = -30; a <= 29; a++) {
                for (int b = -30; b <= 29; b++) {
                    double r = Math.hypot(a + 0.5, b + 0.5);
                    if (r < 23 && Math.floorMod(a, 7) == 3 && Math.floorMod(b, 7) == 3) { set(a, DECK - 4, b, shine()); }
                    if (r > 20 && r < 21.4) { power(a, DECK + 28, b, COMMANDER, shine(), off()); }
                    if (r > 21.4 && r < 22.6) { set(a, DECK + 28, b, metal()); }
                }
            }
        }
        /** Two flights down to the engines and two up to the balcony, each pair the same seen in a mirror. */
        private void stairs() {
            for (boolean swap : new boolean[]{false, true}) {
                Direction down = swap ? Direction.WEST : Direction.SOUTH, up = swap ? Direction.SOUTH : Direction.WEST;   // Z grows to the north
                for (int i = 0; i < 16; i++) {
                    for (int n = 19; n <= 22; n++) {
                        int s = -1 - i, k = i - 16;
                        for (int over = k + 1; over <= (i > 6 ? 0 : -5); over++) { put(swap, n, DECK + over, s, AIR); }
                        put(swap, n, DECK + k, s, SmartMonumentCanvas.stairs(down)); put(swap, n, DECK + k - 1, s, b(polished()));
                    }
                    if (i > 5) { for (int n : new int[]{18, 23}) { put(swap, n, DECK, -1 - i, i % 4 == 0 ? shine() : b(ModBlocks.SMART_ANCIENT_WALL.get())); } }
                }
                for (int n = 18; n <= 23; n++) { put(swap, n, DECK, -6, b(ModBlocks.SMART_ANCIENT_WALL.get())); }
                for (int i = 0; i < 13; i++) {
                    for (int n = 25; n <= 28; n++) { put(swap, 17 - i, DECK + i, n, SmartMonumentCanvas.stairs(up)); if (i > 0) { put(swap, 17 - i, DECK + i - 1, n, b(polished())); } }
                }
            }
        }
        private void put(boolean swap, int a, int y, int b, BlockState state) { if (swap) { set(b, y, a, state); } else { set(a, y, b, state); } }
        /** The balcony, all around but for the great window; with the stairs' wells in it. */
        private void balcony() {
            for (int a = -35; a <= 34; a++) {
                for (int b = -35; b <= 34; b++) {
                    double r = Math.hypot(a + 0.5, b + 0.5), turn = turn(a + 0.5, b + 0.5);
                    if (r < 24.4 || r > 33.7 || from(turn, FRONT) < 38 || !c.has(x(a), z(b))) { continue; }
                    boolean well = b >= 25 && b <= 28 && a >= 6 && a <= 14 || a >= 25 && a <= 28 && b >= 6 && b <= 14;
                    boolean by = !well && (b >= 24 && b <= 29 && a >= 6 && a <= 15 || a >= 24 && a <= 29 && b >= 6 && b <= 15);
                    if (!well) {
                        set(a, BALCONY - 2, b, r < 25.6 ? b(pipeBlock()) : (a + b) % 5 == 0 ? shine() : metal()); set(a, BALCONY - 1, b, r < 25.6 ? shine() : paving(a, b));
                        if (r < 25.4 || by || from(turn, FRONT) < 40) { set(a, BALCONY, b, (a + b) % 6 == 0 ? b(pillarBlock()) : b(ModBlocks.SMART_ANCIENT_WALL.get())); }
                        else if (r > 31.6 && r < 32.8 && from(turn, 45) > 20) { set(a, BALCONY, b, metal()); set(a, BALCONY + 1, b, (int) (turn / 3) % 3 == 0 ? shine() : grey()); }
                    }
                }
            }
            for (int turn = 0; turn < 360; turn += 15) {   // what holds it up, and banners over the doors
                int a = (int) Math.floor(Math.cos(Math.toRadians(turn)) * 32.6), b = (int) Math.floor(Math.sin(Math.toRadians(turn)) * 32.6);
                if (from(turn, FRONT) > 40 && from(turn, 180) > 9 && from(turn, 270) > 9) { box(a, a, DECK, BALCONY - 3, b, b, b(pillarBlock())); set(a, DECK + 5, b, shine()); }
            }
        }
        private static BlockState paving(int a, int b) { return Math.floorMod(a, 4) == 0 || Math.floorMod(b, 4) == 0 ? grey() : b(polished()); }
        /** The console: a horseshoe of screens before the great window, with a socket for each of the other sectors. */
        private void console() {
            for (int a = -34; a <= 0; a++) {
                for (int b = -34; b <= 0; b++) {
                    double r = Math.hypot(a + 0.5, b + 0.5), turn = turn(a + 0.5, b + 0.5), aside = from(turn, FRONT);
                    if (r < 22 || r > 33.4 || aside > 32) { continue; }
                    set(a, DECK, b, r < 23 || aside > 30.5 ? slab() : r > 28 && r < 29 ? shine() : b(polished()));
                    if (r >= 26.4 && r < 28 && aside < 29) { set(a, DECK + 1, b, metal()); set(a, DECK + 2, b, (int) (turn * 2) % 9 < 5 ? shine() : black()); if (r >= 27.2) { set(a, DECK + 3, b, (int) (turn * 2) % 15 < 3 ? shine() : metal()); } }
                }
            }
            for (int sector = 1; sector <= SOCKETS; sector++) {
                BlockPos at = SmartMonumentSectorEight.socket(sector).subtract(CENTER);
                c.set(at.getX(), DECK + 1, at.getZ(), SectorColour.values()[sector - 1].stone().defaultBlockState());
                c.set(at.getX(), DECK + 2, at.getZ(), b(ModBlocks.SMART_SOCKET.get()).setValue(SmartSocketBlock.SECTOR, sector));
            }
            set(-16, DECK, -16, b(polished()));
            for (int[] n : new int[][]{{-15, -17}, {-17, -15}, {-15, -16}, {-16, -15}, {-17, -17}, {-17, -16}, {-16, -17}, {-15, -15}}) { set(n[0], DECK, n[1], slab()); }
            set(-16, DECK + 1, -16, horizontal(ModBlocks.SMART_TERMINAL.get(), Direction.EAST));
        }
        /** The commander's seat, with its back to the cage. */
        private void throne() {
            for (int a = 1; a <= 12; a++) {
                for (int b = 1; b <= 12; b++) {
                    double da = a - 6, db = b - 6, r = Math.hypot(da, db), along = (da + db) * 0.7071, across = Math.abs(da - db) * 0.7071;
                    if (r > 5.2) { continue; }
                    set(a, DECK, b, r > 4.2 ? slab() : b(polished()));
                    if (along > 1.4 && r < 4.3 && across < 3.4) { int high = 9 - (int) (across * 1.7); for (int k = 1; k <= high; k++) { set(a, DECK + k, b, k == high ? shine() : across < 1 ? red() : k % 4 == 0 ? metal() : black()); } }
                    else if (Math.abs(across - 2.4) < 0.8 && along > -1.6 && r < 4.2) { set(a, DECK + 1, b, metal()); set(a, DECK + 2, b, slab()); }
                }
            }
            set(6, DECK + 1, 6, b(polished()));
        }
        private void cage() {
            for (int a = 11; a <= 22; a++) {
                for (int b = 11; b <= 22; b++) {
                    double r = Math.hypot(a - 17, b - 17);
                    if (r > 5.4) { continue; }
                    for (int k = 0; k <= 6; k++) {
                        if (k == 6) { set(a, DECK + k, b, r > 4.4 ? b(pipeBlock()) : b(polished())); }
                        else if (r > 4.4) { power(a, DECK + k, b, TERMINALS, AIR, bars(Math.abs(a - 17) > Math.abs(b - 17) ? Direction.Axis.X : Direction.Axis.Z)); }
                        else { set(a, DECK + k, b, r < 0.5 ? k == 2 ? shine() : b(pillarBlock()) : AIR); }
                    }
                    set(a, DECK - 1, b, r > 4.4 ? b(pipeBlock()) : shine());
                }
            }
            set(19, DECK, 17, chest(Direction.WEST)); set(15, DECK, 17, chest(Direction.EAST)); set(17, DECK, 19, chest(Direction.SOUTH)); set(17, DECK, 15, chest(Direction.NORTH));
        }
        /** A small Cube over the middle of the deck, and around it a light for each sector where it stands in the ring. */
        private void hologram() {
            int y = DECK + 22;
            c.paint(x(-3), x(2), y - 3, y + 2, z(-3), z(2), (px, py, pz) -> {
                int a = px - BRIDGE, b = -1 - pz - BRIDGE, k = py - y, edge = (a == -3 || a == 2 ? 1 : 0) + (b == -3 || b == 2 ? 1 : 0) + (k == -3 || k == 2 ? 1 : 0);
                return edge >= 2 ? shine() : edge == 1 ? glass() : Math.max(Math.abs(a + 0.5), Math.max(Math.abs(b + 0.5), Math.abs(k + 0.5))) < 1 ? shine() : AIR;
            });
            for (int a : new int[]{-3, 2}) { for (int b : new int[]{-3, 2}) { box(a, a, y + 3, DECK + 33, b, b, b(Blocks.CHAIN)); } }
            for (int a = -12; a <= 11; a++) {
                for (int b = -12; b <= 11; b++) {
                    double r = Math.hypot(a + 0.5, b + 0.5), turn = turn(a + 0.5, b + 0.5);
                    if (r < 10 || r > 11.4) { continue; }
                    // Here Z grows to the north; the sectors go round from the east by the south.
                    int sector = (int) (((360 - turn + 22.5) % 360) / 45);
                    set(a, y, b, from((360 - turn) % 45, 22.5) < 5 ? metal() : b(SectorColour.values()[sector].light()));
                }
            }
            for (int s : new int[]{-1, 1}) { int at = s < 0 ? -11 : 10; box(at, at, y + 1, DECK + 27, 0, 0, b(Blocks.CHAIN)); box(0, 0, y + 1, DECK + 27, at, at, b(Blocks.CHAIN)); }
        }
        /** Under the deck: what keeps all of this in the air. */
        private void engines() {
            int y = ENGINES;
            c.paint(x(-7), x(6), y, y + 11, z(-7), z(6), (px, py, pz) -> {
                double r = Math.hypot(px - BRIDGE + 0.5, -1 - pz - BRIDGE + 0.5); int k = py - y;
                return r > 6.4 ? null : k == 0 || k == 11 ? b(polished()) : r > 5.4 ? k % 4 == 0 ? b(pipeBlock()) : glass() : r < 2.4 ? hash(px, py, pz) % 3 == 0 ? glass() : shine() : AIR;
            });
            for (int turn = 22; turn < 360; turn += 45) {
                int a = (int) Math.floor(Math.cos(Math.toRadians(turn)) * 14), b = (int) Math.floor(Math.sin(Math.toRadians(turn)) * 14);
                box(a - 1, a + 1, y, y + 5, b - 1, b + 1, metal()); box(a - 1, a + 1, y + 3, y + 3, b - 1, b + 1, b(pipeBlock())); box(a, a, y + 6, y + 11, b, b, b(pillarBlock())); set(a, y + 6, b, shine());
            }
        }
        /** The armour over the great window. It opens when the commander has fallen. */
        private void plates() {
            for (int a = -REACH - 3; a <= 0; a++) {
                for (int b = -REACH - 3; b <= 0; b++) {
                    if (!c.has(x(a), z(b))) { continue; }
                    double r = Math.hypot(a + 0.5, b + 0.5), turn = turn(a + 0.5, b + 0.5);
                    if (r < 24 || from(turn, FRONT) >= 32) { continue; }
                    for (int k = 1; k < 27; k++) {
                        double d = depth(r, k);
                        if (d >= 0 || d < -1.5) { continue; }
                        BlockState plate = k % 5 == 1 || Math.floorMod((int) (turn * 2), 15) == 0 ? b(polished()) : metal();
                        power(a, DECK + k, b, TERMINALS, AIR, plate);
                    }
                }
            }
        }
    }
}

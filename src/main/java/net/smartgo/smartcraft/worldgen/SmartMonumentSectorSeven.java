package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector VII, the Archive of the Offline (docs/sector-7-archivo.md), from version 22 on: the band north of the arena,
 * between the sixth tower (247.5 degrees) and the seventh (292.5), where the northern ramp arrives. Everything the Offline
 * remembers is kept here, around a well with the Great Book open in the middle of it.
 *
 * It is the prison's footprint seen from the other side, in the frame of the western sectors: u = -1 - x, from the seventh
 * tower (-240) to the sixth (239), and v = -1 - z, across the band outwards.
 *
 * Four tomes are missing from the Great Book. Circuits ("powered" cells switched by
 * {@link net.smartgo.smartcraft.dimension.SmartArchive}): 0 stars, 1 memory, 2 silence, 3 maze; each writes a quarter of the
 * Great Book again and lights its rooms' lamps. 4 the Book wakes: a column of light, pages in the air, and the cage under it open.
 */
public final class SmartMonumentSectorSeven {
    private SmartMonumentSectorSeven() {}

    public static final int TOMES = 4, STARS = 0, MEMORY = 1, SILENCE = 2, MAZE = 3;
    private static final int LINE = 720, WING_LINE = 700, EAST_LINE = 708, WEST_LINE = 704;
    /** First free layer of each gallery around the well, of its floor, and the layer where its ceiling starts. */
    static final int[] GALLERY = {-36, -54, -72, -90};
    private static final int FLOOR = -110, TOP = -16, MIDDLE = GALLERY[2], BOOK = -58;

    private record Room(int u0, int u1, int v0, int v1, int y, int high, int style) implements SmartMonumentFrame.Space {
        static Room wing(int u0, int u1, int y, int high, int style) { return new Room(u0, u1, 652, 739, y, high, style); }
        static Room bay(int u0, int u1, int y, int high, int style) { return new Room(u0, u1, 676, 763, y, high, style); }
    }
    private static final Room[] ROOMS = {
            // Beside the seventh tower
            Room.wing(-240, -195, 1, 25, 0), Room.wing(-240, -195, -22, 20, 1), Room.wing(-240, -195, -45, 20, 0), Room.wing(-240, -195, -67, 19, 1),
            // Where books are made
            Room.wing(-192, -145, -3, 20, 1), Room.wing(-192, -145, -21, 15, 0), Room.wing(-192, -145, -39, 15, 0), Room.wing(-192, -145, -60, 18, 0),
            // Planetarium, maps, carrels, memory
            Room.bay(-142, -63, -20, 24, 1), Room.bay(-142, -63, -38, 15, 0), Room.bay(-142, -63, -56, 15, 1), Room.bay(-142, -63, -76, 17, 1),
            // The well
            Room.bay(-60, 59, FLOOR, TOP - FLOOR, 1),
            // Maze, voices, silence, the burnt books
            Room.bay(62, 141, -52, 22, 1), Room.bay(62, 141, -70, 15, 0), Room.bay(62, 141, -90, 17, 1), Room.bay(62, 141, -110, 17, 2),
            // Garden, dormitory, relics, restoration, the well of ink
            Room.wing(144, 191, -60, 22, 3), Room.wing(144, 191, -80, 17, 0), Room.wing(144, 191, -98, 15, 1), Room.wing(144, 191, -118, 17, 1), Room.wing(144, 191, -134, 13, 1),
            // Beside the sixth tower
            Room.wing(194, 239, -63, 17, 1), Room.wing(194, 239, -88, 22, 0), Room.wing(194, 239, -112, 21, 0), Room.wing(194, 239, -134, 19, 0)};
    private static final Room PLANETARIUM = ROOMS[8], RECALL = ROOMS[11], LABYRINTH = ROOMS[13], QUIET = ROOMS[15];

    static boolean contains(int x, int z) { return z < 0 && x >= -240 && x <= 239; }
    public static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), minZ = chunk.getMinBlockZ() - CENTER.getZ();
        return minX + 15 >= -312 && minX <= 311 && minZ <= -616 && minZ + 15 >= -RADIUS - 8;
    }
    /** The lowest floor over this column (or over its walls): some are dug into the keel. */
    static int lowest(int x, int z) {
        int low = 0, u = -1 - x, v = -1 - z;
        for (Room r : ROOMS) { if (u >= r.u0 - 1 && u <= r.u1 + 1 && v >= r.v0 - 1 && v <= r.v1 + 1) { low = Math.min(low, r.y - 2); } }
        return low;
    }

    // ---------------------------------------------------------------- places the mission needs, in the world

    private static BlockPos place(int u, int y, int v) { return CENTER.offset(-1 - u, y, -1 - v); }
    private static final int DOME_U = -102, DOME_V = 722, SPACING = 8, STAGE_U = -100, STAGE_V = 720;
    private static final int[][] TOME = {{DOME_U, PLANETARIUM.y + 1, DOME_V + 16}, {STAGE_U, RECALL.y + 1, STAGE_V}, {101, QUIET.y + 1, 722}, {0, LABYRINTH.y + 1, 0}};   // u, y, v; the maze's is worked out
    public static BlockPos tome(int index) {
        if (index == MAZE) { return place(Maze.U + Maze.PITCH * Maze.GOAL_U + 3, TOME[MAZE][1], Maze.V + Maze.PITCH * Maze.GOAL_V + 3); }
        return place(TOME[index][0], TOME[index][1], TOME[index][2]);
    }
    public static int tomeAt(BlockPos pos) {
        for (int i = 0; i < TOMES; i++) { if (tome(i).equals(pos)) { return i; } }
        return -1;
    }
    /** The nine stars on the planetarium's floor, row by row; the constellation overhead shows which ones to light. */
    public static final int SKY = 9;
    private static final int[] FIGURE = {0, 1, 4, 5, 8};
    public static boolean shines(int star) { for (int i : FIGURE) { if (i == star) { return true; } } return false; }
    public static BlockPos star(int index) { return place(DOME_U + (index % 3 - 1) * SPACING, PLANETARIUM.y + 1, DOME_V + (index / 3 - 1) * SPACING); }
    /** The five voices of the hall of memory, from one side to the other. */
    public static final int VOICES = 5;
    private static final int[][] VOICE = {{-106, 709}, {-110, 714}, {-112, 720}, {-110, 726}, {-106, 731}};
    public static BlockPos voice(int index) { return place(VOICE[index][0], RECALL.y + 1, VOICE[index][1]); }
    /** Where the keepers of silence stand, and the hall they listen in. */
    private static final int[][] POSTS = {{78, 700}, {125, 742}, {125, 694}};
    public static final int KEEPERS = POSTS.length;
    public static BlockPos post(int index) { return place(POSTS[index][0], QUIET.y, POSTS[index][1]); }
    public static AABB quiet() { return new AABB(place(QUIET.u0, QUIET.y, QUIET.v0), place(QUIET.u1 + 1, QUIET.y + QUIET.high, QUIET.v1 + 1)); }
    /** The foot of each shelf of the maze that gives way. */
    public static List<BlockPos> secrets() { return Maze.get().secrets.stream().map(at -> place(at[0], LABYRINTH.y, at[1])).toList(); }
    public static BlockPos middle() { return place(0, MIDDLE, LINE); }
    /** One of the bars of the cage under the Great Book, and the place just inside. */
    public static BlockPos cage() { return place(-5, MIDDLE, LINE); }
    public static BlockPos hoard() { return place(-3, MIDDLE, LINE); }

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
        if (!c.touches(-312, 311, -RADIUS, -625)) { return; }
        Stacks s = new Stacks(c);
        if (!c.preview()) {
            s.shell();
            c.clip(true);
            for (Room r : ROOMS) { if (s.touches(r.u0 - 1, r.u1 + 1)) { s.carve(r); } }
            if (s.touches(-61, 60)) { s.galleries(); s.ground(); s.heart(); s.greatBook(); s.descent(); }
            if (s.touches(-241, -194)) { s.reception(); s.catalogue(); s.returns(); s.forbidden(); }
            if (s.touches(-193, -144)) { s.scriptorium(); s.bindery(); s.inkMill(); s.paper(); }
            if (s.touches(-143, -62)) { s.planetarium(); s.maps(); s.carrels(); s.recall(); }
            if (s.touches(61, 142)) { s.maze(); s.voices(); s.quiet(); s.burnt(); }
            if (s.touches(143, 192)) { s.garden(); s.dormitory(); s.relics(); s.restoration(); s.inkWell(); }
            if (s.touches(193, 240)) { s.observatory(); s.vestibule(); s.portraits(); s.stores(); }
            s.links();
            s.walls();
            s.runners();
            c.clip(false);
        }
        s.windows();
    }

    /** The maze of shelves: ten cells by ten, always the same; its way to the middle is shut by three shelves that give way. */
    private static final class Maze {
        static final int N = 10, PITCH = 6, U = 71, V = 690, GOAL_U = 6, GOAL_V = 4;
        private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        private static Maze maze;
        /** Whether one can pass from a cell to the next along u, and along v. */
        final boolean[][] alongU = new boolean[N][N], alongV = new boolean[N][N];
        final List<int[]> secrets = new ArrayList<>();
        static synchronized Maze get() { if (maze == null) { maze = new Maze(); } return maze; }
        private Maze() {
            int[][] from = new int[N][N];
            boolean[][] seen = new boolean[N][N];
            var stack = new java.util.ArrayDeque<int[]>();
            stack.push(new int[]{0, N / 2}); seen[0][N / 2] = true;
            for (int salt = 0; !stack.isEmpty(); salt++) {
                int[] at = stack.peek();
                int first = hash(at[0] * 13 + salt, at[1] * 7, 711) % 4;
                boolean moved = false;
                for (int i = 0; i < 4 && !moved; i++) {
                    int[] side = SIDES[(first + i) % 4];
                    int u = at[0] + side[0], v = at[1] + side[1];
                    if (u < 0 || v < 0 || u >= N || v >= N || seen[u][v]) { continue; }
                    seen[u][v] = true; from[u][v] = at[0] * N + at[1];
                    pass(at[0], at[1], u, v, true);
                    // The goal is a dead end: its only way in is the shelf.
                    if (u != GOAL_U || v != GOAL_V) { stack.push(new int[]{u, v}); }
                    moved = true;
                }
                if (!moved) { stack.pop(); }
            }
            List<int[]> way = new ArrayList<>();
            for (int u = GOAL_U, v = GOAL_V; u != 0 || v != N / 2; ) { way.add(0, new int[]{u, v}); int f = from[u][v]; u = f / N; v = f % N; }
            way.add(0, new int[]{0, N / 2});
            for (int i : new int[]{way.size() / 3, way.size() * 2 / 3, way.size() - 1}) {
                int[] a = way.get(i - 1), b = way.get(i);
                pass(a[0], a[1], b[0], b[1], false);
                secrets.add(a[0] != b[0] ? new int[]{U + PITCH * Math.max(a[0], b[0]), V + PITCH * a[1] + 3} : new int[]{U + PITCH * a[0] + 3, V + PITCH * Math.max(a[1], b[1])});
            }
        }
        private void pass(int u, int v, int u2, int v2, boolean open) { if (u != u2) { alongU[Math.min(u, u2)][v] = open; } else { alongV[u][Math.min(v, v2)] = open; } }
        /** Whether there is wall here; the corners always. */
        boolean wall(int u, int v) {
            int du = u - U, dv = v - V, lu = du % PITCH, lv = dv % PITCH, cu = du / PITCH, cv = dv / PITCH;
            if (lu != 0 && lv != 0) { return false; }
            if (lu == 0 && lv == 0) { return true; }
            if (lu == 0) { return cu == 0 ? cv != N / 2 : cu == N || !alongU[cu - 1][cv]; }
            return cv == 0 || cv == N || !alongV[cu][cv - 1];
        }
        boolean secret(int u, int v) { for (int[] at : secrets) { if (at[0] == u && at[1] == v) { return true; } } return false; }
    }

    private static final class Stacks extends SmartMonumentFrame {
        Stacks(SmartMonumentCanvas c) { super(c, true, true, SectorColour.NIGHT, Blocks.BLUE_STAINED_GLASS); }

        /** Each quarter of the archive waits in the dark for its tome. */
        private static int circuit(int u) { return u < -143 ? STARS : u < -61 ? MEMORY : u <= 60 ? TOMES : u < 143 ? MAZE : SILENCE; }
        @Override void lit(int u, int y, int v) { power(u, y, v, circuit(u), light(), b(ModBlocks.SMART_LAMP.get())); }
        private void power(int u, int y, int v, int circuit, BlockState on, BlockState off) { c.power(x(u, v), y, z(u, v), circuit, on, off); }
        private boolean has(int u, int v) { return c.has(x(u, v), z(u, v)); }
        boolean touches(int u0, int u1) { return c.touches(-1 - u1, -1 - u0, -RADIUS, -625); }
        private static int axis(int n) { return n < 0 ? -1 - n : n; }
        private static double off(int u, int v) { return Math.hypot(u + 0.5, v - LINE + 0.5); }

        /** Golden, like its lamps. */
        @Override Block pipe() { return Blocks.OCHRE_FROGLIGHT; }
        private static BlockState shelf() { return b(ModBlocks.SMART_ARCHIVE_SHELF.get()); }
        private static BlockState planks() { return b(Blocks.DARK_OAK_PLANKS); }
        private static BlockState post() { return b(Blocks.STRIPPED_DARK_OAK_LOG); }
        private static BlockState fence() { return b(Blocks.DARK_OAK_FENCE); }
        private static BlockState rail() { return b(ModBlocks.SMART_ANCIENT_WALL.get()); }
        private static BlockState top() { return b(Blocks.DARK_OAK_SLAB).setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP); }
        private static BlockState chair(Direction back) { return b(Blocks.DARK_OAK_STAIRS).setValue(net.minecraft.world.level.block.StairBlock.FACING, back); }
        private static BlockState candle(int n) { return b(Blocks.CANDLE).setValue(BlockStateProperties.CANDLES, n).setValue(BlockStateProperties.LIT, true); }
        private static BlockState page() { return b(Blocks.CALCITE); }
        private static BlockState ink() { return b(Blocks.BLACK_CONCRETE); }
        private static BlockState leaf() { return b(Blocks.SMOOTH_QUARTZ_SLAB); }

        // ------------------------------------------------------------ structure

        void shell() {
            for (int x = Math.max(c.minX, -312); x <= Math.min(c.maxX, 311); x++) {
                for (int z = Math.max(c.minZ, -RADIUS); z <= Math.min(c.maxZ, -625); z++) {
                    if ((x < -240 || x > 239) && -1 - z < 696 || !interior(x, z)) { continue; }
                    int base = (int) Math.floor(x * 0.16);
                    c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
                }
            }
        }
        void links() {
            link(-194, WING_LINE, 1, -3, 6, 9); link(-194, WING_LINE, -22, -21, 6, 9); link(-194, WING_LINE, -45, -39, 6, 9); link(-194, WING_LINE, -67, -60, 5, 8);
            link(-144, EAST_LINE, -21, -20, 5, 8); link(-144, EAST_LINE, -39, -38, 5, 8); link(-144, EAST_LINE, -60, -56, 5, 8);
            link(-62, LINE, -38, GALLERY[0], 6, 8); link(-62, LINE, -56, GALLERY[1], 6, 8); link(-62, LINE, -76, MIDDLE, 6, 8);
            link(60, LINE, GALLERY[1], -52, 6, 8); link(60, LINE, MIDDLE, -70, 6, 8); link(60, LINE, GALLERY[3], -90, 6, 8); link(60, LINE, FLOOR, -110, 6, 8);
            link(142, WEST_LINE, -52, -60, 5, 8); link(142, WEST_LINE, -70, -80, 5, 7); link(142, WEST_LINE, -90, -98, 5, 6); link(142, WEST_LINE, -110, -118, 5, 7);
            link(192, WING_LINE, -60, -63, 6, 9); link(192, WING_LINE, -80, -88, 6, 8); link(192, WING_LINE, -118, -112, 6, 8); link(192, WING_LINE, -134, -134, 5, 7);
            climb(-202, 734, -67, -45, -1); climb(-223, 653, -45, -22, 1); climb(-202, 734, -22, 1, -1);
            climb(-150, 734, -60, -39, -1); climb(-186, 653, -39, -21, 1); climb(-150, 734, -21, -3, -1);
            climb(-120, 758, -76, -56, 1); climb(-85, 677, -56, -38, -1); climb(-120, 758, -38, -20, 1);
            climb(20, 757, FLOOR, GALLERY[3], 1); climb(-21, 677, GALLERY[3], MIDDLE, -1); climb(20, 757, MIDDLE, GALLERY[1], 1); climb(-21, 757, GALLERY[1], GALLERY[0], -1);
            climb(80, 758, -110, -90, 1); climb(120, 677, -90, -70, -1); climb(80, 758, -70, -52, 1);
            climb(150, 734, -134, -118, 1); climb(186, 653, -118, -98, -1); climb(150, 734, -98, -80, 1); climb(186, 653, -80, -60, -1);
            climb(200, 734, -134, -112, 1); climb(224, 653, -112, -88, -1); climb(200, 734, -88, -63, 1);
        }
        /** Tall windows of red glass, as in the rest of the ring, wherever they clear the light strip outside and the floors inside. */
        void windows() {
            BlockState pane = c.preview() ? b(FILLER) : glass();
            int[][] places = {{68, 764, 1}, {112, 764, 1}, {128, 764, 1}, {68, 672, 0}, {92, 672, 0}, {148, 740, 1}, {172, 740, 1}, {150, 648, 0}, {206, 740, 1}, {226, 740, 1}};
            for (int[] at : places) {
                for (int u : new int[]{at[0], -6 - at[0]}) {
                    int v = at[1], strip = (int) Math.floor(x(u, v) * 0.16) - 43, room = at[2] == 1 ? v - 1 : v + 4;
                    for (Room r : ROOMS) {
                        if (u < r.u0 || u + 5 > r.u1 || r.high < 15) { continue; }
                        int y1 = r.y + 12;
                        if (y1 - 10 <= strip + 5 && y1 + 1 >= strip - 5) { continue; }
                        paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? b(polished()) : pv == v + 1 || pv == v + 2 ? pane : AIR);
                        if (!c.preview()) { box(u, u + 5, y1 - 9, y1, room, room, AIR); }
                    }
                }
            }
        }
        /** Books between the pillars of the long walls, and a light on each pillar. */
        void walls() {
            boolean[] bare = new boolean[ROOMS.length];
            for (int i : new int[]{3, 6, 7, 8, 12, 16, 21, 25}) { bare[i] = true; }
            for (int i = 0; i < ROOMS.length; i++) { if (i != 12 && touches(ROOMS[i].u0, ROOMS[i].u1)) { wall(ROOMS[i], ROOMS[i].y, ROOMS[i].high, bare[i], false); if (i != 8) { ends(ROOMS[i], ROOMS[i].y, ROOMS[i].high); } } }
            if (touches(-60, 59)) { for (int y : GALLERY) { wall(ROOMS[12], y, 14, false, y == GALLERY[0]); ends(ROOMS[12], y, 14); } wall(ROOMS[12], FLOOR, 17, false, false); ends(ROOMS[12], FLOOR, 17); }
        }
        /** {@code stairs}: the way down from the deck runs along the inner wall here. */
        private void wall(Room r, int y, int high, boolean bare, boolean stairs) {
            for (int v : new int[]{r.v0, r.v1}) {
                for (int u = r.u0; u <= r.u1; u++) {
                    if (!has(u, v) || stairs && v == r.v0 && Math.abs(u) < 52) { continue; }
                    if (Math.floorMod(u - r.u0, 8) == 3) { if (b(pillarBlock()).equals(c.get(x(u, v), y + 6, z(u, v)))) { set(u, y + 6, v, pipe()); } continue; }
                    int tall = Math.min(8, high - 5);
                    for (int k = 0; !bare && k <= tall; k++) {
                        if (c.get(x(u, v), y + k, z(u, v)) == null) { set(u, y + k, v, k == tall ? b(Blocks.DARK_OAK_SLAB) : k == 0 || hash(u, y + k, v) % 19 == 0 ? planks() : shelf()); }
                    }
                }
            }
        }
        /** The same on the walls with the doors, keeping well clear of them and of the stairs. */
        private void ends(Room r, int y, int high) {
            for (int u : new int[]{r.u0, r.u1}) {
                for (int v = r.v0 + 9; v <= r.v1 - 13; v++) {
                    boolean door = false;
                    for (int line : new int[]{660, WING_LINE, WEST_LINE, EAST_LINE, LINE}) { door |= Math.abs(v - line) <= 10 && (line != LINE || r.v0 > 652) && (line == LINE || r.v0 == 652 || line == WEST_LINE && r.u1 == 141 || line == EAST_LINE && r.u0 == -142); }
                    if (door || !has(u, v)) { continue; }
                    boolean post = Math.floorMod(v, 8) == 3;
                    int tall = Math.min(8, high - 5);
                    for (int k = 0; k <= tall; k++) {
                        if (c.get(x(u, v), y + k, z(u, v)) == null) { set(u, y + k, v, post ? k == 6 ? b(pipe()) : post() : k == tall ? b(Blocks.DARK_OAK_SLAB) : k == 0 || hash(u, y + k, v) % 19 == 0 ? planks() : shelf()); }
                    }
                }
            }
        }
        /** The Smart furniture in crimson wood turns to dark oak and blue here. */
        private void oak(int u0, int u1, int y0, int y1, int v0, int v1) {
            paint(u0, u1, y0, y1, v0, v1, (u, y, v) -> {
                if (!has(u, v)) { return null; }
                BlockState is = c.get(x(u, v), y, z(u, v));
                return is == null ? null : is.is(ModBlocks.SMART_CRIMSON_STAIRS.get()) ? Blocks.DARK_OAK_STAIRS.withPropertiesOf(is) : is.is(Blocks.RED_BED) ? Blocks.BLUE_BED.withPropertiesOf(is) : null;
            });
        }
        /** Boxes two blocks wide, in piles. */
        private void boxes(int u0, int u1, int v0, int v1, int y, int high, int salt) {
            paint(u0, u1, y, y + high * 2 - 1, v0, v1, (u, py, v) -> {
                int a = Math.floorDiv(u - u0, 2), d = Math.floorDiv(v - v0, 2), k = (py - y) / 2, kind = hash(a, d * 7 + k, salt + 1) % 6;
                if (k >= hash(a, d, salt) % (high + 1)) { return null; }
                return kind == 0 ? b(Blocks.BLUE_WOOL) : kind == 1 ? shelf() : kind == 2 ? b(Blocks.STRIPPED_DARK_OAK_WOOD) : kind == 3 ? b(Blocks.CHISELED_BOOKSHELF) : planks();
            });
        }
        /** Blue carpet with a golden border along the ways between doors, wherever the floor is bare. */
        void runners() {
            int[][] lines = {{-240, -195, 1, 660}, {-240, -195, 1, 700}, {-240, -195, -22, 700}, {-240, -195, -45, 660}, {-240, -195, -45, 700}, {-192, -145, -3, 700}, {-192, -145, -21, 700}, {-192, -145, -39, 700}, {-192, -145, -60, 700},
                    {-142, -63, -38, 720}, {-142, -63, -56, 720}, {-60, -31, GALLERY[0], 720}, {-60, -31, GALLERY[1], 720}, {-60, -31, MIDDLE, 720}, {30, 59, GALLERY[1], 720}, {30, 59, MIDDLE, 720}, {30, 59, GALLERY[3], 720},
                    {62, 141, -70, 704}, {144, 191, -60, 700}, {144, 191, -80, 700}, {144, 191, -98, 704}, {144, 191, -118, 700}, {194, 239, -63, 700}, {194, 239, -88, 700}, {194, 239, -88, 660}, {194, 239, -112, 700}, {194, 239, -134, 660}, {194, 239, -134, 700}};
            for (int[] at : lines) {
                for (int u = at[0]; u <= at[1]; u++) { for (int v = at[3] - 2; v <= at[3] + 1; v++) { carpet(u, at[2], v, v == at[3] - 2 || v == at[3] + 1 ? Blocks.YELLOW_CARPET : Blocks.BLUE_CARPET); } }
            }
        }
        private void carpet(int u, int y, int v, Block block) {
            if (!has(u, v)) { return; }
            BlockState under = c.get(x(u, v), y - 1, z(u, v));
            if (c.get(x(u, v), y, z(u, v)) != null || under == null || !under.canOcclude() || under.getBlock() instanceof net.minecraft.world.level.block.StairBlock) { return; }
            set(u, y, v, block);
        }

        // ------------------------------------------------------------ furniture

        /** A bookcase, solid shelves between posts every seven blocks; its longer side is its front. */
        private void bookcase(int u0, int u1, int v0, int v1, int y, int high) {
            boolean along = u1 - u0 >= v1 - v0;
            paint(u0, u1, y, y + high, v0, v1, (u, py, v) -> {
                int k = py - y, n = along ? u - u0 : v - v0, last = along ? u1 - u0 : v1 - v0;
                boolean end = n == last || n % 7 == 0;
                if (k == high) { return end ? b(polished()) : b(Blocks.DARK_OAK_SLAB); }
                if (k == 0) { return planks(); }
                return end ? k == 4 && n % 14 == 0 ? light() : post() : hash(u, py, v) % 23 == 0 ? planks() : shelf();
            });
        }
        /** A ladder against a bookcase, on the side given. */
        private void ladder(int u, int v, int y, int high, Direction front) { box(u, u, y, y + high - 1, v, v, b(Blocks.LADDER).setValue(BlockStateProperties.HORIZONTAL_FACING, front)); }
        /** A long reading table with seats, lamps and candles. */
        private void table(int u0, int u1, int v, int y) {
            for (int u = u0; u <= u1; u++) {
                int k = u - u0;
                boolean end = u == u0 || u == u1;
                set(u, y, v, end ? planks() : top()); set(u, y, v + 1, end ? planks() : top());
                set(u, y + 1, v, k % 6 == 3 ? b(Blocks.LANTERN) : hash(u, v, y) % 5 == 0 ? candle(1 + hash(u, v, 3) % 4) : null);
                if (k % 3 == 1) { set(u, y, v - 1, chair(in)); set(u, y, v + 2, chair(out)); }
            }
        }
        /** Three arms of candles on a post. */
        private void candelabrum(int u, int y, int v) {
            set(u, y, v, polished()); box(u, u, y + 1, y + 2, v, v, fence()); set(u, y + 3, v, light());
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { set(u + d[0], y + 3, v + d[1], topSlab()); set(u + d[0], y + 4, v + d[1], candle(3)); }
            set(u, y + 4, v, candle(4));
        }
        /** A hoop of lights on chains. */
        private void chandelier(int cu, int cv, int top, int chain, int r) {
            int y = top - chain;
            paint(cu - r, cu + r, y, y + 1, cv - r, cv + r, (u, py, v) -> {
                double d = Math.hypot(u - cu, v - cv);
                boolean hoop = d <= r + 0.3 && d > r - 0.8, spoke = d < r && (u == cu || v == cv);
                if (py == y) { return hoop ? (u + v) % 3 == 0 ? light() : metal() : spoke ? b(polished()) : null; }
                return hoop && (u + v) % 3 != 0 ? candle(3) : null;
            });
            box(cu, cu, y + 1, top, cv, cv, Blocks.CHAIN);
        }
        /** A thick line from one place to another. */
        private void limb(double u0, double y0, double v0, double u1, double y1, double v1, double r, Paint p) {
            int e = (int) Math.ceil(r);
            double du = u1 - u0, dy = y1 - y0, dv = v1 - v0, all = du * du + dy * dy + dv * dv;
            paint((int) Math.min(u0, u1) - e, (int) Math.max(u0, u1) + e, (int) Math.min(y0, y1) - e, (int) Math.max(y0, y1) + e, (int) Math.min(v0, v1) - e, (int) Math.max(v0, v1) + e, (u, y, v) -> {
                double t = Math.max(0, Math.min(1, ((u - u0) * du + (y - y0) * dy + (v - v0) * dv) / all));
                return Math.sqrt(Math.pow(u - u0 - du * t, 2) + Math.pow(y - y0 - dy * t, 2) + Math.pow(v - v0 - dv * t, 2)) <= r ? p.at(u, y, v) : null;
            });
        }
        private void ball(int cu, int cy, int cv, double r, Paint p) {
            int e = (int) Math.ceil(r);
            paint(cu - e, cu + e, cy - e, cy + e, cv - e, cv + e, (u, y, v) -> Math.sqrt((u - cu) * (u - cu) + (y - cy) * (y - cy) + (v - cv) * (v - cv)) <= r ? p.at(u, y, v) : null);
        }
        /** A globe on its stand, in a hoop of light. */
        private void globe(int cu, int cv, int y, int r) {
            int cy = y + r + 3;
            box(cu - 2, cu + 2, y, y, cv - 2, cv + 2, polished()); box(cu, cu, y + 1, cy - r, cv, cv, pillarBlock());
            ball(cu, cy, cv, r, (u, py, v) -> b(hash(Math.floorDiv(u + py, 3), Math.floorDiv(py, 3), Math.floorDiv(v, 3)) % 3 == 0 ? Blocks.GREEN_CONCRETE : hash(u, py, v) % 9 == 0 ? Blocks.LIGHT_BLUE_CONCRETE : Blocks.BLUE_CONCRETE));
            paint(cu - r - 2, cu + r + 2, cy - r - 2, cy + r + 2, cv, cv, (u, py, v) -> { double d = Math.hypot(u - cu, py - cy); return d > r + 0.8 && d < r + 2 ? (u + py) % 4 == 0 ? light() : metal() : null; });
        }
        /** Books left in heaps. */
        private void heap(int cu, int cv, int y, int r, int salt) {
            paint(cu - r, cu + r, y, y + 3, cv - r, cv + r, (u, py, v) -> {
                double tall = (r - Math.hypot(u - cu, v - cv)) * 0.7 + hash(u, v, salt) % 3 - 1;
                return py - y < tall ? hash(u, py, v + salt) % 4 == 0 ? planks() : shelf() : null;
            });
        }
        /** The stand of a tome, with candles around it. */
        private void lectern(int index) {
            int[] at = index == MAZE ? new int[]{Maze.U + Maze.PITCH * Maze.GOAL_U + 3, TOME[MAZE][1], Maze.V + Maze.PITCH * Maze.GOAL_V + 3} : TOME[index];
            box(at[0] - 1, at[0] + 1, at[1] - 1, at[1] - 1, at[2] - 1, at[2] + 1, slab()); set(at[0], at[1] - 1, at[2], polished());
            for (int s : new int[]{-1, 1}) { for (int t : new int[]{-1, 1}) { set(at[0] + s, at[1] - 1, at[2] + t, polished()); set(at[0] + s, at[1], at[2] + t, candle(4)); } }
            set(at[0], at[1], at[2], ModBlocks.SMART_TOME.get());
        }
        private void star(int u, int y, int v) { box(u - 1, u + 1, y - 1, y - 1, v - 1, v + 1, slab()); set(u, y - 1, v, polished()); set(u, y, v, ModBlocks.SMART_STAR.get()); }

        // ------------------------------------------------------------ the well

        void galleries() {
            for (int y : GALLERY) {
                paint(-60, 59, y - 2, y, 676, 763, (u, py, v) -> {
                    double r = off(u, v);
                    int au = axis(u), av = axis(v - LINE);
                    boolean bridge = y == MIDDLE && (au <= 2 || av <= 2);
                    if (r < 30) {
                        if (y != MIDDLE) { return null; }
                        if (r < 10) { return py == y ? r > 9 && !bridge ? rail() : null : py == y - 2 ? r < 8.5 ? b(bricks()) : null : r > 8.8 ? b(pipe()) : (int) r == 7 ? light() : b(polished()); }
                        if (!bridge) { return null; }
                        int d = Math.min(au, av);
                        return py == y ? d == 2 ? (u + v) % 7 == 0 ? candle(4) : rail() : null : py == y - 2 ? d < 2 && (au + av) % 6 < 2 ? metal() : null : d == 2 ? b(pipe()) : (au + av) % 8 == 0 && d == 0 ? light() : b(polished());
                    }
                    boolean rim = r < 31.2;
                    if (py == y) { return rim && !bridge ? (u + v) % 6 == 0 ? b(pillarBlock()) : rail() : null; }
                    if (py == y - 2) { return rim ? b(pipe()) : Math.floorMod(u, 8) == 4 && Math.floorMod(v, 8) == 4 ? light() : au % 8 == 0 ? b(polished()) : b(joint()); }
                    return rim ? b(polished()) : r < 32.4 ? light() : paving(u, v, 1, y);
                });
                // Shelves on both sides, leaving the way from door to rail free.
                for (int s : new int[]{-1, 1}) {
                    int u0 = s < 0 ? -56 : 37, u1 = u0 + 18;
                    for (int v : new int[]{690, 697, 704, 733, 740, 747}) { bookcase(u0 + (s > 0 && (v == 704 || v == 733) ? 3 : 0), u1 - (s < 0 && (v == 704 || v == 733) ? 3 : 0), v, v + 1, y, 7); }
                    ladder(s < 0 ? -50 : 48, 689, y, 7, in); ladder(s < 0 ? -50 : 48, 749, y, 7, out);
                    for (int v : new int[]{694, 744}) { candelabrum(s * 58 + (s < 0 ? 0 : -1), y, v); }
                }
            }
            for (int s : new int[]{-1, 1}) { for (int t : new int[]{-1, 1}) { chandelier(s * 14, LINE + t * 14, TOP, s * t > 0 ? 9 : 27, 4); } }
            chandelier(-20, LINE, TOP, 40, 3); chandelier(19, LINE, TOP, 40, 3);
        }
        /** The bottom of the well: a star of light, tables, and books up to the walls. */
        void ground() {
            int y = FLOOR;
            paint(-28, 27, y - 1, y - 1, LINE - 28, LINE + 27, (u, py, v) -> {
                double r = off(u, v), turn = Math.atan2(v - LINE + 0.5, u + 0.5), points = 16 + 10 * Math.abs(Math.cos(turn * 4));
                return r > 28 ? null : r > 26.6 || Math.abs(r - points) < 0.7 ? light() : r < points ? b(Blocks.BLUE_CONCRETE) : b((int) r % 4 == 0 ? pavement() : polished());
            });
            for (int s : new int[]{-1, 1}) {
                int u0 = s < 0 ? -56 : 37;
                for (int v : new int[]{690, 698, 734, 742}) { bookcase(u0, u0 + 18, v, v + 1, y, 9); }
                candelabrum(s * 34, y, 700); candelabrum(s * 34, y, 740);
            }
            for (int u : new int[]{-24, 10}) { for (int v : new int[]{699, 739}) { table(u, u + 13, v, y); } }
            for (int u : new int[]{-52, -10, 9, 51}) { bust(u, y, 679, out, u + 90); }
            heap(-14, 755, y, 4, 701); heap(-30, 750, y, 3, 702);
        }
        /** The column under the platform, made of books, and the cage on it. */
        void heart() {
            paint(-6, 5, FLOOR, MIDDLE - 3, LINE - 6, LINE + 5, (u, y, v) -> {
                double r = off(u, v); int k = y - FLOOR, up = MIDDLE - 3 - y;
                double wide = up < 3 ? 5.8 - up * 0.4 : k < 2 ? 5.8 : 4.6;
                return r > wide ? null : k < 2 || up < 3 || k % 9 == 0 ? b(k % 9 == 0 && r > wide - 1 ? pipe() : polished()) : axis(u) == axis(v - LINE) ? light() : r > 3.4 ? shelf() : b(joint());
            });
            for (int u = -6; u <= 5; u++) {
                for (int v = LINE - 6; v <= LINE + 5; v++) {
                    double r = off(u, v);
                    if (r > 5.4 || !has(u, v)) { continue; }
                    for (int k = 0; k <= 5; k++) {
                        if (k == 5) { set(u, MIDDLE + k, v, r > 3.9 ? b(pipe()) : b(polished())); }
                        else if (r > 3.9) { power(u, MIDDLE + k, v, TOMES, AIR, b(ModBlocks.SMART_SEALED_BARS.get()).setValue(SmartBarsBlock.AXIS, axis(u) > axis(v - LINE) ? Direction.Axis.X : Direction.Axis.Z)); }
                        else { set(u, MIDDLE + k, v, r < 1 ? k == 2 ? light() : b(pillarBlock()) : AIR); }
                    }
                    set(u, MIDDLE - 1, v, r < 1 ? b(polished()) : r > 3.9 ? b(pipe()) : light());
                }
            }
            set(-3, MIDDLE, LINE + 1, chest(back)); set(2, MIDDLE, LINE - 1, chest(fwd)); set(0, MIDDLE, LINE + 2, chest(out)); set(-1, MIDDLE, LINE - 3, chest(in));
        }
        private static final int[] LIFT = {0, 1, 2, 3, 3, 4, 4, 4, 3, 3, 3, 2, 2, 2, 1, 1, 1};
        /** The Great Book, open over the well. Each tome writes one of its quarters again. */
        void greatBook() {
            for (int u = -17; u <= 16; u++) {
                for (int v = LINE - 13; v <= LINE + 12; v++) {
                    if (!has(u, v)) { continue; }
                    int a = axis(u), d = axis(v - LINE), y = BOOK + LIFT[a];
                    boolean cover = a == 16 || d == 12;
                    set(u, y - 2, v, cover ? b((a + d) % 5 == 0 ? glow() : pipe()) : b(Blocks.BLUE_CONCRETE)); set(u, y - 3, v, a < 2 || a == 16 || d == 12 ? metal() : null);
                    if (cover) { set(u, y - 1, v, metal()); continue; }
                    set(u, y - 1, v, page());
                    // Lines of writing, and a drawing on two of the pages.
                    boolean drawing = v < LINE && u >= 0 || v >= LINE && u < 0;
                    double r = Math.hypot(a - 8, d - 5.5);
                    boolean writing = a > 1 && a < 15 && d > 0 && d < 11 && (drawing ? Math.abs(r - 4.2) < 0.6 || r < 1.5 || r < 6 && (Math.abs(a - 8) == Math.round(Math.abs(d - 5.5) - 0.5) && r > 5) : d % 2 == 1 && a < 9 + hash(d, u < 0 ? 1 : 2, v < LINE ? 3 : 4) % 6 && hash(u, v, 704) % 6 > 0);
                    if (writing) { power(u, y, v, (u < 0 ? 0 : 1) + (v < LINE ? 0 : 2), light(), b(Blocks.LIGHT_GRAY_CONCRETE)); } else { set(u, y, v, a == 0 ? b(Blocks.BLUE_CONCRETE) : page()); }
                }
            }
            for (int s : new int[]{-1, 1}) { for (int t : new int[]{-1, 1}) { int u = s < 0 ? -16 : 15, v = t < 0 ? LINE - 12 : LINE + 11; box(u, u, BOOK + 2, TOP - 1, v, v, Blocks.CHAIN); } }
            // Loose pages, and those that join them when it wakes.
            for (int i = 0; i < 260; i++) {
                boolean loose = i < 60;
                double turn = loose ? hash(i, 1, 705) % 628 / 100.0 : i * 0.21, r = loose ? 13 + hash(i, 2, 705) % 14 : 19 + 4 * Math.sin(i * 0.05);
                int u = (int) Math.floor(Math.cos(turn) * r), v = LINE + (int) Math.floor(Math.sin(turn) * r), y = loose ? -104 + hash(i, 3, 705) % 78 : -104 + (i - 60) * 80 / 200;
                if (!has(u, v) || c.get(x(u, v), y, z(u, v)) != null || c.get(x(u, v), y - 1, z(u, v)) != null || c.get(x(u, v), y - 2, z(u, v)) != null || Math.abs(y - MIDDLE) < 4 && (axis(u) < 5 || axis(v - LINE) < 5)) { continue; }
                if (loose) { set(u, y, v, leaf()); } else { power(u, y, v, TOMES, i % 9 == 0 ? light() : leaf(), AIR); }
            }
            for (int u = -1; u <= 0; u++) { for (int v = LINE - 1; v <= LINE; v++) { if (has(u, v)) { for (int y = BOOK + 1; y < TOP; y++) { power(u, y, v, TOMES, y % 6 == 0 ? b(Blocks.YELLOW_STAINED_GLASS) : light(), AIR); } } } }
        }
        /** From the deck, where the ramp arrives, down both sides to the first gallery; and the eye over the Great Book. */
        void descent() {
            paint(-48, 44, GALLERY[0], 7, 676, 684, (u, y, v) -> {
                int px = -1 - u, deck = (int) Math.floor(px * 0.16);
                boolean flat = px >= -9 && px <= 8;
                int step = flat ? deck : px > 8 ? 1 - (px - 8) : -2 - (-9 - px);
                if (step < GALLERY[0] - 1) { return null; }
                boolean open = flat || step > deck - 12;
                if (v == 684) {
                    return y == step + 1 && step < -4 ? px % 5 == 0 ? light() : rail() : y <= step && step < -4 ? b(y > step - 2 ? polished() : bricks())
                            : y > step + 1 && y < TOP ? AIR : open && y >= TOP ? y > deck ? y == deck + 1 ? b(polished()) : AIR : SmartMonumentCanvas.wall(px, y, z(u, v), false) : null;
                }
                if (y < step) { return b(y > step - 3 ? polished() : bricks()); }
                if (y == step) { return flat ? b(v == 680 ? ModBlocks.SMART_RUNE_BRICKS.get() : polished()) : stairs(px > 0 ? fwd : back); }
                return open || y <= Math.max(step + 7, TOP - 1) ? AIR : null;
            });
            for (int u : new int[]{-13, 12}) { box(u, u, -4, 6, 685, 686, pillarBlock()); box(u, u, 7, 7, 685, 686, glow()); }
            paint(-13, 12, TOP - 1, 4, LINE - 13, LINE + 12, (u, y, v) -> {
                double r = off(u, v);
                return r > 13 ? null : r > 11 ? y <= 3 && y >= TOP ? b(y == 3 ? SmartMonumentShape.pipe() : polished()) : y == TOP - 1 ? null : AIR : y == -3 ? (Math.floorMod(u, 5) == 0 || Math.floorMod(v, 5) == 0 ? metal() : glazing) : AIR;
            });
            for (int s : new int[]{-1, 1}) { for (int t : new int[]{-1, 1}) { int u = s < 0 ? -16 : 15, v = t < 0 ? LINE - 12 : LINE + 11; set(u, TOP - 1, v, polished()); } }
        }

        // ------------------------------------------------------------ beside the seventh tower

        void reception() {
            int y = ROOMS[0].y;
            globe(-218, 719, y, 6);
            paint(-228, -208, y, y + 1, 676, 688, (u, py, v) -> { double d = Math.hypot((u + 218) * 0.8, v - 690); return d > 6.5 && d < 8.2 && v < 688 ? py == y ? planks() : Math.floorMod(u, 4) == 0 ? b(Blocks.LANTERN) : b(Blocks.DARK_OAK_SLAB) : null; });
            for (int u : new int[]{-236, -200}) { for (int v : new int[]{674, 688, 712}) { candelabrum(u, y, v); } }
            for (int v : new int[]{672, 690, 710}) { bust(-239 + 3, y, v + 4, fwd, v); }
            bookcase(-240, -239, 710, 730, y, 12); bookcase(-196, -195, 712, 731, y, 12); bookcase(-196, -195, 670, 690, y, 12); ladder(-197, 680, y, 12, back);
            chandelier(-218, 676, y + 24, 8, 5); chandelier(-218, 700, y + 24, 10, 4);
        }
        /** Drawers and drawers of cards. */
        void catalogue() {
            int y = ROOMS[1].y;
            for (int v : new int[]{664, 671, 678, 685, 712, 719, 726}) {
                paint(-234, -206, y, y + 5, v, v + 1, (u, py, pv) -> py == y + 5 ? b(Blocks.DARK_OAK_SLAB) : py == y || u == -234 || u == -206 || u == -220 ? post()
                        : b(Blocks.CHISELED_BOOKSHELF).setValue(BlockStateProperties.HORIZONTAL_FACING, pv == v ? in : out));
            }
            for (int v : new int[]{668, 682, 723}) { candelabrum(-238, y, v); candelabrum(-202, y, v); }
            desk(-228, -212, 689, y, out); oak(-228, -212, y, y, 687, 691); chandelier(-218, 700, y + 19, 5, 4);
        }
        /** Books that came back: heaps, carts and shelves half full. */
        void returns() {
            int y = ROOMS[2].y;
            for (int[] at : new int[][]{{-232, 676, 5}, {-216, 678, 6}, {-202, 682, 4}, {-230, 716, 6}, {-214, 720, 5}}) { heap(at[0], at[1], y, at[2], at[0]); }
            for (int u : new int[]{-228, -208}) { box(u, u + 3, y + 1, y + 1, 688, 689, planks()); box(u, u + 3, y + 2, y + 2, 688, 689, shelf()); for (int d : new int[]{0, 3}) { set(u + d, y, 688, Blocks.DARK_OAK_FENCE); set(u + d, y, 689, Blocks.DARK_OAK_FENCE); } }
            boxes(-238, -230, 726, 732, y, 3, 703); bookcase(-240, -239, 708, 724, y, 8); bookcase(-196, -195, 710, 730, y, 8);
            lamp(-216, y + 19, 676, 5); lamp(-216, y + 19, 716, 5);
        }
        /** Books nobody may read: each in its own box of glass, on chains. */
        void forbidden() {
            int y = ROOMS[3].y;
            for (int v : new int[]{664, 676, 712, 724}) {
                for (int u : new int[]{-234, -222, -210}) {
                    int pu = u, pv = v;
                    paint(u, u + 6, y, y + 8, v, v + 6, (qu, py, qv) -> {
                        int k = py - y, sides = (qu == pu || qu == pu + 6 ? 1 : 0) + (qv == pv || qv == pv + 6 ? 1 : 0), du = Math.abs(qu - pu - 3), dv = Math.abs(qv - pv - 3);
                        if (sides > 0) { return k == 0 || k == 8 ? b(polished()) : sides == 2 ? b(pillarBlock()) : glazing; }
                        if (k == 0 || k == 8) { return du + dv == 0 ? light() : metal(); }
                        if (k == 4 && du < 2 && dv < 2) { return dv == 1 ? b(Blocks.BLUE_CONCRETE) : page(); }
                        return du == 0 && dv == 0 && k > 4 ? b(Blocks.CHAIN) : AIR;
                    });
                }
            }
            for (int v : new int[]{686, 710}) { candelabrum(-238, y, v); }
        }

        // ------------------------------------------------------------ where books are made

        void scriptorium() {
            int y = ROOMS[4].y;
            for (int v : new int[]{660, 668, 676, 684}) { table(-188, -173, v, y); table(-166, -151, v, y); }
            // An inkwell as big as a room, and its quill.
            paint(-176, -164, y, y + 7, 714, 726, (u, py, v) -> { double d = Math.hypot(u + 170, v - 720); int k = py - y; return d > (k < 5 ? 6.3 : 4.2) ? null : k == 0 || k == 5 ? metal() : d > (k < 5 ? 5.2 : 3.1) ? k == 7 ? b(pipe()) : k == 6 ? metal() : glazing : k < 5 ? ink() : AIR; });
            limb(-170, y + 3, 720, -178, y + 16, 712, 0.8, (u, py, v) -> page());
            limb(-174, y + 9, 716, -178, y + 16, 712, 2.1, (u, py, v) -> (u + v) % 2 == 0 ? page() : b(Blocks.WHITE_CONCRETE));
            for (int v : new int[]{690, 712}) { candelabrum(-190, y, v); candelabrum(-147, y, v); }
            bookcase(-192, -191, 716, 730, y, 10); chandelier(-170, 672, y + 19, 6, 5);
        }
        void bindery() {
            int y = ROOMS[5].y;
            for (int v : new int[]{664, 684}) {
                for (int u = -188; u <= -152; u += 12) {   // presses, with a book under each
                    box(u, u + 6, y, y, v, v + 4, polished()); box(u + 1, u + 5, y + 1, y + 1, v + 1, v + 3, Blocks.BLUE_CONCRETE); box(u + 1, u + 5, y + 2, y + 2, v + 1, v + 3, page()); box(u + 1, u + 5, y + 3, y + 3, v + 1, v + 3, metal());
                    for (int s : new int[]{0, 6}) { box(u + s, u + s, y + 1, y + 6, v + 2, v + 2, pillarBlock()); }
                    box(u, u + 6, y + 7, y + 7, v + 2, v + 2, pipe()); box(u + 3, u + 3, y + 4, y + 6, v + 2, v + 2, Blocks.CHAIN); set(u + 3, y + 8, v + 2, light());
                }
            }
            table(-186, -172, 718, y); table(-166, -152, 718, y); bookcase(-190, -174, 726, 727, y, 6);
            heap(-182, 676, y, 3, 706); heap(-158, 676, y, 3, 707);
        }
        void inkMill() {
            int y = ROOMS[6].y;
            for (int[] at : new int[][]{{-182, 668}, {-164, 668}, {-182, 722}, {-164, 722}}) { vat(at[0], at[1], y, 11, (u, py, v) -> py - y < 8 ? ink() : AIR); }
            box(-176, -170, y + 9, y + 9, 667, 667, pipe()); box(-176, -170, y + 9, y + 9, 722, 722, pipe());
            boxes(-154, -147, 662, 676, y, 3, 708); boxes(-190, -182, 682, 690, y, 3, 709);
        }
        void paper() {
            int y = ROOMS[7].y;
            for (int[] at : new int[][]{{-188, 660}, {-176, 660}, {-164, 660}, {-188, 672}, {-176, 672}, {-164, 672}, {-188, 684}, {-176, 684}, {-188, 716}, {-176, 716}, {-164, 716}}) {
                int tall = 3 + hash(at[0], at[1], 710) % 5;
                paint(at[0], at[0] + 7, y, y + tall, at[1], at[1] + 7, (u, py, v) -> { int k = py - y, e = Math.min(Math.min(u - at[0], at[0] + 7 - u), Math.min(v - at[1], at[1] + 7 - v)); return e < k / 3 ? null : k == 0 ? planks() : e == k / 3 && (u + v) % 5 == 0 ? b(Blocks.YELLOW_TERRACOTTA) : page(); });
            }
            lamp(-168, y + 17, 690, 4);
        }

        // ------------------------------------------------------------ stars, maps and memory

        /** A dome with the sky in it. On the floor, nine stars laid out like those over them. */
        void planetarium() {
            int y = PLANETARIUM.y;
            paint(DOME_U - 34, DOME_U + 34, y - 1, y + 21, DOME_V - 34, DOME_V + 34, (u, py, v) -> {
                int du = u - DOME_U, dv = v - DOME_V, k = py - y;
                double d = Math.hypot(du, dv), e = Math.hypot(d / 33.4, (k + 0.5) / 21.4);
                if (k < 0) { return d < 33 ? d > 31.5 ? b(pipe()) : Math.abs(d - 14) < 0.6 ? light() : Math.abs(du) % 8 == 0 && Math.abs(dv) % 8 == 0 && d < 13 ? b(pipe()) : b((int) d % 6 == 0 ? pavement() : ModBlocks.SMART_POLISHED_STONE.get()) : null; }
                if (e > 1) { return null; }
                if (e < 0.94) { return AIR; }
                boolean door = (Math.abs(du) <= 4 || Math.abs(dv) <= 4) && k < 9;
                if (door) { return Math.min(Math.abs(du), Math.abs(dv)) == 4 || k == 8 ? b(k == 8 ? pipe() : polished()) : AIR; }
                if (d < 13.5 && k > 14) { return sky(du, dv); }
                return hash(u, py, v) % 31 == 0 ? b(Blocks.PEARLESCENT_FROGLIGHT) : hash(u, py, v) % 5 == 0 ? b(Blocks.BLACK_CONCRETE) : b(Blocks.BLUE_CONCRETE);
            });
            for (int i = 0; i < SKY; i++) { BlockPos at = SmartMonumentSectorSeven.star(i).subtract(CENTER); star(-1 - at.getX(), at.getY(), -1 - at.getZ()); }
            lectern(STARS);
            for (int[] at : new int[][]{{DOME_U - 20, DOME_V - 14}, {DOME_U + 20, DOME_V - 14}, {DOME_U - 20, DOME_V + 14}, {DOME_U + 20, DOME_V + 14}}) { limb(at[0], y + 2, at[1], at[0] + (at[0] < DOME_U ? 4 : -4), y + 6, at[1], 1, (u, py, v) -> metal()); box(at[0], at[0], y, y + 1, at[1], at[1], pillarBlock()); set(at[0] + (at[0] < DOME_U ? 5 : -5), y + 6, at[1], light()); }
            for (int u : new int[]{-139, -66}) { for (int v : new int[]{682, 696, 748}) { candelabrum(u, y, v); } }
        }
        /** The constellation: its stars and the lines between them; the other four are only dots. */
        private BlockState sky(int du, int dv) {
            for (int i = 0; i < SKY; i++) {
                int away = Math.abs(du - (i % 3 - 1) * SPACING) + Math.abs(dv - (i / 3 - 1) * SPACING);
                if (shines(i) ? away <= 1 : away == 0) { return shines(i) ? light() : b(Blocks.LIGHT_BLUE_CONCRETE); }
            }
            for (int i = 1; i < FIGURE.length; i++) {
                double u0 = (FIGURE[i - 1] % 3 - 1) * SPACING, v0 = (FIGURE[i - 1] / 3 - 1) * SPACING, u1 = (FIGURE[i] % 3 - 1) * SPACING, v1 = (FIGURE[i] / 3 - 1) * SPACING;
                double t = Math.max(0, Math.min(1, ((du - u0) * (u1 - u0) + (dv - v0) * (v1 - v0)) / ((u1 - u0) * (u1 - u0) + (v1 - v0) * (v1 - v0))));
                if (Math.hypot(du - u0 - (u1 - u0) * t, dv - v0 - (v1 - v0) * t) < 0.5) { return b(Blocks.YELLOW_CONCRETE); }
            }
            return b(Blocks.BLUE_CONCRETE);
        }
        /** The Smart dimension drawn on the floor: islands, and the ring around them. */
        void maps() {
            int y = ROOMS[9].y;
            paint(-134, -74, y - 1, y - 1, 730, 754, (u, py, v) -> { double d = Math.hypot((u + 104) * 0.45, v - 742); boolean edge = u == -134 || u == -74 || v == 730 || v == 754;
                return edge ? b(pipe()) : Math.abs(d - 10) < 0.7 ? light() : hash(Math.floorDiv(u, 4), Math.floorDiv(v, 4), 712) % 4 == 0 ? b(hash(u, v, 713) % 3 == 0 ? Blocks.PURPLE_CONCRETE : Blocks.GREEN_CONCRETE) : b(Blocks.BLUE_CONCRETE); });
            for (int u : new int[]{-138, -122, -106}) { table(u, u + 11, 688, y); }
            for (int v : new int[]{694, 700}) { bookcase(-132, -100, v, v, y, 5); }
            globe(-76, 700, y, 3); globe(-138, 740, y, 3); screen(-130, -84, y + 2, y + 11, 763);
            lamp(-90, y + 14, 692, 3); lamp(-110, y + 14, 742, 3);
        }
        /** Rows of small rooms with a desk, a chair and a lamp: some have had the same reader for a long time. */
        void carrels() {
            int y = ROOMS[10].y;
            for (int row : new int[]{688, 734, 746}) {
                for (int u = -136; u <= -76; u += 7) {
                    int pu = u, h = hash(u, row, 714) % 5;
                    paint(u, u + 7, y, y + 5, row, row + 6, (qu, py, v) -> {
                        boolean side = qu == pu || qu == pu + 7, far = v == row + 6; int k = py - y;
                        if (k == 5) { return side || far || v == row ? b(Blocks.DARK_OAK_SLAB) : null; }
                        return side ? k == 4 ? post() : planks() : far ? k > 1 && k < 4 ? shelf() : planks() : AIR;
                    });
                    set(u + 3, y, row + 5, top()); set(u + 4, y, row + 5, top()); set(u + 3, y + 1, row + 5, Blocks.LANTERN);
                    if (h == 0) { set(u + 4, y, row + 3, polished()); set(u + 4, y + 1, row + 3, head(hero(hash(u, row, 8)), out)); set(u + 1, y + 3, row + 5, Blocks.COBWEB); } else { set(u + 4, y, row + 3, chair(in)); }
                    if (h == 1) { set(u + 1, y, row + 5, barrel(in)); }
                }
            }
            for (int v : new int[]{699, 703}) { candelabrum(-138, y, v); candelabrum(-66, y, v); }
        }
        /** Five voices around a stage: they sing something, and one has to give it back. */
        void recall() {
            int y = RECALL.y;
            paint(STAGE_U - 20, STAGE_U + 9, y - 1, y - 1, STAGE_V - 20, STAGE_V + 20, (u, py, v) -> { double d = Math.hypot(u - STAGE_U, v - STAGE_V); return d < 4.5 && d > 3.4 || Math.abs(d - 12) < 0.6 && u < STAGE_U - 3 ? light() : d < 19 ? b((int) d % 3 == 0 ? pavement() : polished()) : null; });
            lectern(MEMORY);
            for (int i = 0; i < VOICES; i++) {
                star(VOICE[i][0], y + 1, VOICE[i][1]);
                int u = STAGE_U + (int) Math.round((VOICE[i][0] - STAGE_U) * 1.55), v = STAGE_V + (int) Math.round((VOICE[i][1] - STAGE_V) * 1.55);
                box(u - 1, u + 1, y, y + 3, v - 1, v + 1, polished()); box(u, u, y + 4, y + 4, v, v, light()); set(u, y + 5, v, head(hero(i * 5 + 3), fwd)); set(u - 1, y + 6, v, light()); box(u - 2, u - 2, y, y + 9, v - 1, v + 1, pillarBlock());
            }
            for (int v : new int[]{684, 692, 744, 752}) { bookcase(-92, -68, v, v + 1, y, 8); bookcase(-138, -124, v, v + 1, y, 8); }
            for (int v : new int[]{700, 738}) { candelabrum(-78, y, v); candelabrum(-90, y, v); }
            chandelier(STAGE_U, STAGE_V, y + 16, 5, 4);
        }

        // ------------------------------------------------------------ maze, voices, silence, ashes

        void maze() {
            int y = LABYRINTH.y; Maze maze = Maze.get();
            paint(Maze.U, Maze.U + Maze.N * Maze.PITCH, y - 1, y + 7, Maze.V, Maze.V + Maze.N * Maze.PITCH, (u, py, v) -> {
                int k = py - y, lu = (u - Maze.U) % Maze.PITCH, lv = (v - Maze.V) % Maze.PITCH;
                if (k < 0) { return lu == 3 && lv == 3 && ((u - Maze.U) / Maze.PITCH + (v - Maze.V) / Maze.PITCH) % 2 == 0 ? light() : b((u + v) % 2 == 0 ? polished() : pavement()); }
                if (!maze.wall(u, v)) { return AIR; }
                if (lu == 0 && lv == 0) { return k == 7 ? candle(4) : k == 3 || k == 6 ? light() : b(ModBlocks.SMART_SEALED_SHELF.get()); }
                if (k == 7) { return b(Blocks.DARK_OAK_SLAB); }
                return k < 3 && maze.secret(u, v) ? b(ModBlocks.SMART_SECRET_SHELF.get()) : b(ModBlocks.SMART_SEALED_SHELF.get());
            });
            lectern(MAZE);
            for (int v : new int[]{684, 702}) { candelabrum(66, y, v); }
            for (int v : new int[]{682, 730, 748}) { candelabrum(137, y, v); }
            for (int v : new int[]{677, 681}) { bookcase(72, 98, v, v + 1, y, 6); }
            chandelier(101, 720, y + 21, 5, 6);
        }
        /** Voices that were recorded: horns, and shelves of discs. */
        void voices() {
            int y = ROOMS[14].y;
            for (int u : new int[]{72, 90, 108}) {
                box(u - 2, u + 2, y, y + 1, 738, 742, planks()); set(u, y + 2, 740, polished());
                for (int k = 0; k < 7; k++) { int cy = y + 4 + k / 2, cv = 740 - k; double r = 0.5 + k * 0.55; int at = k; paint(u - 4, u + 4, cy - 4, cy + 4, cv, cv, (qu, py, v) -> { double d = Math.hypot(qu - u, py - cy); return d <= r + 0.4 && d > r - 0.7 ? at == 6 ? light() : metal() : null; }); }
                box(u, u, y + 2, y + 3, 740, 740, pipe());
            }
            for (int v : new int[]{686, 692, 716, 722}) { paint(70, 98, y, y + 5, v, v, (u, py, pv) -> py == y + 5 ? b(Blocks.DARK_OAK_SLAB) : (u - 70) % 7 == 0 || py == y ? post() : hash(u, py, pv) % 5 == 0 ? b(Blocks.NOTE_BLOCK) : (u + py) % 3 == 0 ? ink() : shelf()); }
            for (int v : new int[]{716, 728}) { table(110, 128, v, y); }
            for (int u : new int[]{66, 136}) { candelabrum(u, y, 712); candelabrum(u, y, 748); }
        }
        /** The hall where nobody may make a noise. Carpet hushes one's steps, but it does not get everywhere. */
        void quiet() {
            int y = QUIET.y;
            for (int v : new int[]{686, 694, 742, 750}) { for (int u : new int[]{68, 100}) { if (v < 700 || u > 90) { bookcase(u, u + 16, v, v + 1, y, 8); } } }
            for (int u : new int[]{70, 78}) { bookcase(u, u + 1, 728, 746, y, 8); }
            // The room in the middle, open on its far side.
            for (int v : new int[]{709, 734}) { bookcase(88, 114, v, v + 1, y, 10); }
            bookcase(88, 89, 711, 733, y, 10); bookcase(113, 114, 711, 717, y, 10); bookcase(113, 114, 727, 733, y, 10);
            paint(90, 112, y - 1, y - 1, 711, 733, (u, py, v) -> { double d = Math.hypot(u - 101, v - 722); return Math.abs(d - 5) < 0.6 || Math.abs(d - 9) < 0.5 ? light() : b((u + v) % 2 == 0 ? polished() : pavement()); });
            lectern(SILENCE);
            for (int u : new int[]{93, 109}) { for (int v : new int[]{714, 730}) { candelabrum(u, y, v); } }
            for (int[] at : new int[][]{{64, 710}, {64, 732}, {138, 712}, {138, 730}, {120, 760}, {66, 758}}) { candelabrum(at[0], y, at[1]); }
            int[][] way = {{62, 720}, {84, 720}, {84, 737}, {120, 737}, {120, 722}, {104, 722}};
            for (int i = 1, done = 0; i < way.length; i++) {
                int du = Integer.signum(way[i][0] - way[i - 1][0]), dv = Integer.signum(way[i][1] - way[i - 1][1]), n = Math.abs(way[i][0] - way[i - 1][0]) + Math.abs(way[i][1] - way[i - 1][1]);
                for (int k = 0; k <= n; k++, done++) { if (done / 5 % 4 == 3) { continue; } for (int s = -1; s <= 1; s++) { carpet(way[i - 1][0] + du * k + (dv != 0 ? s : 0), y, way[i - 1][1] + dv * k + (du != 0 ? s : 0), s == 0 ? Blocks.BLUE_CARPET : Blocks.LIGHT_BLUE_CARPET); } }
            }
        }
        /** What was left after somebody tried to make the Offline forget. */
        void burnt() {
            int y = ROOMS[16].y;
            for (int v : new int[]{686, 696, 734, 744}) {
                for (int u : new int[]{68, 88, 108}) {
                    int h = hash(u, v, 715) % 3, pv = v;
                    if (h == 0) { limb(u, y + 1, v, u + 11, y + 6, v + 3, 1.4, (pu, py, qv) -> hash(pu, py, qv) % 4 == 0 ? null : hash(pu, py, qv) % 3 == 0 ? shelf() : b(Blocks.BLACKSTONE)); continue; }
                    paint(u, u + 14, y, y + 7, v, v + 1, (pu, py, qv) -> { int k = py - y, tall = 2 + hash(Math.floorDiv(pu, 2), pv, 716) % 6; return k > tall ? null : hash(pu, py, qv) % 5 == 0 ? shelf() : hash(pu, py, qv) % 3 == 0 ? b(Blocks.BLACKSTONE) : b(Blocks.POLISHED_BLACKSTONE); });
                }
            }
            paint(66, 138, y - 1, y - 1, 684, 750, (u, py, v) -> hash(Math.floorDiv(u, 3), Math.floorDiv(v, 3), 717) % 4 == 0 && hash(u, v, 718) % 4 > 0 ? b(Blocks.BLACKSTONE) : null);
            rubble(120, 138, 720, 750, y, 719); rubble(66, 84, 708, 712, y, 720);
            for (int[] at : new int[][]{{100, 706}, {130, 712}, {72, 750}}) { set(at[0], y, at[1], b(Blocks.SOUL_LANTERN)); }
        }

        // ------------------------------------------------------------ garden, beds, relics, workshop, ink

        void garden() {
            int y = ROOMS[17].y;
            for (int[] at : new int[][]{{152, 666, 9}, {172, 668, 10}, {154, 686, 10}, {178, 686, 8}, {154, 720, 10}, {174, 722, 9}}) { c.tree(x(at[0], at[1]), y, z(at[0], at[1]), at[2]); }
            for (int[] at : new int[][]{{163, 676}, {164, 716}}) { rect(at[0] - 3, at[0] + 3, at[1] - 3, at[1] + 3, (x0, x1, z0, z1) -> { c.box(x0, x1, y - 1, y - 1, z0, z1, light()); c.box(x0 + 1, x1 - 1, y - 1, y - 1, z0 + 1, z1 - 1, polished()); }); candelabrum(at[0], y, at[1]); for (int s : new int[]{-3, 3}) { set(at[0] + s, y, at[1], chair(s < 0 ? back : fwd)); set(at[0], y, at[1] + s, chair(s < 0 ? in : out)); } }
            bookcase(144, 145, 714, 730, y, 6); bookcase(144, 145, 664, 690, y, 6);
        }
        void dormitory() {
            int y = ROOMS[18].y;
            for (int v : new int[]{662, 672, 682, 716, 726}) {
                for (int u = 150; u <= 182; u += 8) {
                    c.bed(x(u, v), y, z(u, v), out); set(u + 1, y, v + 1, barrel(Direction.UP)); set(u + 1, y + 1, v + 1, candle(2)); set(u + 2, y, v + 1, planks()); set(u + 2, y + 1, v + 1, shelf());
                }
                oak(148, 186, y, y, v - 2, v + 2); box(148, 186, y, y + 3, v + 3, v + 3, planks()); for (int u = 153; u <= 186; u += 8) { box(u, u + 1, y, y + 2, v + 3, v + 3, AIR); }
            }
            lamp(168, y + 16, 678, 5); lamp(168, y + 16, 720, 5);
        }
        /** Things of the Offline's people that somebody thought worth keeping. */
        void relics() {
            int y = ROOMS[19].y;
            for (int v : new int[]{664, 676, 714, 726}) {
                for (int u : new int[]{150, 162, 174}) { if (v < 670 && u > 160) { continue; }
                    int pu = u, pv = v, kind = hash(u, v, 721) % 5;
                    paint(u - 2, u + 2, y, y + 6, v - 2, v + 2, (qu, py, qv) -> {
                        int k = py - y, du = Math.abs(qu - pu), dv = Math.abs(qv - pv);
                        if (k == 0) { return b(du == 2 || dv == 2 ? polished() : bricks()); }
                        if (k == 6) { return du == 2 && dv == 2 ? b(polished()) : du == 2 || dv == 2 ? metal() : glazing; }
                        if (du == 2 || dv == 2) { return du == dv ? b(pillarBlock()) : glazing; }
                        if (du + dv > 0) { return AIR; }
                        return k == 1 ? light() : k == 2 ? kind == 0 ? b(Blocks.JUKEBOX) : kind == 1 ? b(Blocks.ANVIL) : kind == 2 ? b(Blocks.CAKE) : kind == 3 ? b(Blocks.TARGET) : head(hero(hash(pu, pv, 9)), in) : AIR;
                    });
                }
            }
            c.sword(x(184, 720), y, z(184, 720), true, 12); c.sword(x(184, 676), y, z(184, 676), true, 12);
            for (int v : new int[]{690, 710}) { candelabrum(147, y, v); }
        }
        void restoration() {
            int y = ROOMS[20].y;
            for (int v : new int[]{664, 676, 716, 726}) { bench(150, 164, v, y); oak(150, 164, y, y, v - 2, v + 3); }
            for (int v : new int[]{668, 684, 718}) { capsule(182, v, y, 8, v == 684 ? 0 : 3, back); }
            bookcase(170, 172, 662, 688, y, 7); heap(176, 720, y, 4, 722); lamp(158, y + 16, 684, 5); lamp(176, y + 16, 712, 5);
        }
        void inkWell() {
            int y = ROOMS[21].y;
            for (int[] at : new int[][]{{154, 664}, {172, 664}, {154, 682}, {172, 682}, {176, 720}}) { paint(at[0] - 6, at[0] + 5, y - 1, y + 1, at[1] - 6, at[1] + 5, (u, py, v) -> { double d = Math.hypot(u - at[0] + 0.5, v - at[1] + 0.5); return d > 6 ? null : py > y ? null : d > 4.8 ? b(py == y ? pipe() : polished()) : py < y ? ink() : null; }); }
            for (int[] at : new int[][]{{154, 664}, {172, 682}, {176, 720}}) { box(at[0], at[0], y + 5, y + 12, at[1], at[1], pipe()); box(at[0], at[0], y, y + 4, at[1], at[1], ink()); }
            boxes(146, 152, 712, 722, y, 3, 723);
        }

        // ------------------------------------------------------------ beside the sixth tower

        void observatory() {
            int y = ROOMS[22].y;
            // A telescope that looks out over the arena.
            box(212, 222, y, y, 668, 678, polished()); box(215, 219, y + 1, y + 1, 671, 675, polished()); box(217, 217, y + 2, y + 5, 673, 673, pillarBlock());
            limb(217, y + 5, 684, 217, y + 11, 664, 2.3, (u, py, v) -> Math.floorMod(v, 7) == 0 ? b(pipe()) : metal());
            limb(217, y + 11, 663, 217, y + 12, 659, 3, (u, py, v) -> v < 660 ? glazing : metal()); ball(217, y + 5, 686, 1, (u, py, v) -> light());
            for (int u : new int[]{198, 234}) { bookcase(u, u + 1, 668, 690, y, 9); }
            table(202, 214, 712, y); table(220, 232, 712, y); globe(216, 724, y, 3); chandelier(204, 680, y + 16, 3, 3);
        }
        void vestibule() {
            int y = ROOMS[23].y;
            globe(217, 720, y, 5);
            for (int u : new int[]{198, 235}) { for (int v : new int[]{674, 688, 712}) { candelabrum(u, y, v); } }
            bookcase(238, 239, 672, 692, y, 12); bookcase(238, 239, 708, 730, y, 12); bookcase(194, 195, 670, 690, y, 12); ladder(237, 680, y, 12, back);
            desk(206, 228, 678, y, in); oak(206, 228, y, y, 676, 680); bust(204, y, 686, in, 11); bust(230, y, 686, in, 12); chandelier(217, 680, y + 21, 7, 5);
        }
        /** The faces of all those who were here. */
        void portraits() {
            int y = ROOMS[24].y;
            for (int v : new int[]{668, 682, 712, 726}) {
                paint(204, 230, y, y + 9, v, v, (u, py, pv) -> { int k = py - y, n = (u - 204) % 6; return k == 0 || k == 9 || n == 0 || k == 5 ? b(k == 0 || k == 9 ? polished() : bricks()) : null; });
                for (int u = 204; u < 230; u += 6) { for (int k : new int[]{1, 6}) { int hero = hash(u, v, k); paint(u + 1, u + 5, y + k, y + k + (k == 1 ? 3 : 2), v, v, (qu, py, pv) -> b(Blocks.BLUE_CONCRETE)); set(u + 3, y + k, v - 1, slab()); set(u + 3, y + k + 1, v - 1, head(hero(hero), in)); set(u + 3, y + k, v + 1, slab()); set(u + 3, y + k + 1, v + 1, head(hero(hero + 7), out)); } }
            }
            for (int v : new int[]{675, 690, 719}) { candelabrum(198, y, v); candelabrum(236, y, v); }
        }
        void stores() {
            int y = ROOMS[25].y;
            boxes(200, 212, 676, 688, y, 4, 724); boxes(222, 236, 676, 690, y, 4, 725); boxes(198, 210, 712, 726, y, 3, 726); bookcase(238, 239, 710, 732, y, 9); heap(226, 718, y, 6, 727);
            lamp(217, y + 18, 684, 6); lamp(217, y + 18, 716, 6);
        }
    }
}

package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.SectorColour;
import net.smartgo.smartcraft.block.custom.SmartBarsBlock;
import net.smartgo.smartcraft.block.custom.SmartConveyorBlock;
import static net.smartgo.smartcraft.worldgen.SmartMonument.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentCanvas.*;
import static net.smartgo.smartcraft.worldgen.SmartMonumentShape.*;

/**
 * Sector V, the Guardian Factory (docs/sector-5-fabrica.md), from version 20 on: the band west of the arena, between the
 * fourth tower (157.5 degrees) and the fifth (202.5), where the western ramp arrives.
 *
 * It uses the frame of {@link SmartMonumentFrame} with u = z (north to south) and v = -1 - x (outwards). Seven rooms along
 * u, the same sizes on both sides of the middle, each with several floors ({@link #ROOMS}): south of it metal is cast and
 * rolled, north of it guardians are put together and armoured. The middle is one great hall with two galleries around the
 * Titan, a guardian sixty blocks high they never finished.
 *
 * Three production lines make guardians until their breakers are pulled. Circuits ("powered" cells switched by
 * {@link net.smartgo.smartcraft.dimension.SmartFactory}): 0 the foundry's metal sets, 1 the belts of the assembly stop,
 * 2 armoury; each also turns half of its rooms' lamps red. 3 the Titan opens its eyes and the vault in its chest.
 */
public final class SmartMonumentSectorFive {
    private SmartMonumentSectorFive() {}

    public static final int LINES = 3;
    private static final int LINE = 720, WING_LINE = 700, UPPER = -151, LOWER = -172, HALL = -196, VAULT = -168, TITAN = 722;

    /** One floor of a room: its space, its first free layer, its height and its paving. */
    private record Room(int u0, int u1, int v0, int v1, int y, int high, int style) implements SmartMonumentFrame.Space {
        static Room wing(int u0, int u1, int y, int high, int style) { return new Room(u0, u1, 652, 739, y, high, style); }
        static Room bay(int u0, int u1, int y, int high, int style) { return new Room(u0, u1, 676, 763, y, high, style); }
    }
    private static final Room[] ROOMS = {
            // South: beside the fourth tower, then towards the middle
            Room.wing(194, 239, -149, 24, 0), Room.wing(194, 239, -162, 9, 1), Room.wing(194, 239, -173, 7, 1), Room.wing(194, 239, -195, 18, 2), Room.wing(194, 239, -213, 14, 2),
            Room.wing(144, 191, -145, 20, 1), Room.wing(144, 191, -162, 13, 0), Room.wing(144, 191, -178, 12, 1), Room.wing(144, 191, -197, 15, 0), Room.wing(144, 191, -214, 13, 2),
            Room.bay(62, 141, UPPER, 23, 0), Room.bay(62, 141, LOWER, 17, 0), Room.bay(62, 141, -192, 16, 1), Room.bay(62, 141, -214, 18, 2),
            // The Titan's hall and the machines under it
            Room.bay(-60, 59, HALL, 65, 0), Room.bay(-60, 59, -214, 14, 2),
            // North: from the middle to the fifth tower
            Room.bay(-142, -63, UPPER, 23, 1), Room.bay(-142, -63, LOWER, 17, 1), Room.bay(-142, -63, -192, 16, 0), Room.bay(-142, -63, -214, 18, 2),
            Room.wing(-192, -145, -145, 20, 1), Room.wing(-192, -145, -162, 13, 1), Room.wing(-192, -145, -178, 12, 0), Room.wing(-192, -145, -197, 15, 0), Room.wing(-192, -145, -214, 13, 2),
            Room.wing(-240, -195, -149, 24, 0), Room.wing(-240, -195, -162, 9, 1), Room.wing(-240, -195, -173, 7, 1), Room.wing(-240, -195, -195, 18, 0), Room.wing(-240, -195, -213, 14, 2)};

    static boolean contains(int x, int z) { return x < 0 && z >= -240 && z <= 239; }
    public static boolean near(ChunkPos chunk) {
        int minX = chunk.getMinBlockX() - CENTER.getX(), minZ = chunk.getMinBlockZ() - CENTER.getZ();
        return minX <= -616 && minX + 15 >= -RADIUS - 8 && minZ + 15 >= -312 && minZ <= 311;
    }
    /** Whether a place is in the factory, whose lava is molten metal and not a leftover to be turned into Smart water. */
    public static boolean melts(BlockPos pos) { return near(new ChunkPos(pos)) && pos.getY() >= CENTER.getY() + HALL - 24 && pos.getY() <= CENTER.getY() - 100; }
    /** The lowest floor over this column (or over its walls): some are dug into the keel. */
    static int lowest(int x, int z) {
        int low = 0;
        for (Room r : ROOMS) { if (z >= r.u0 - 1 && z <= r.u1 + 1 && -1 - x >= r.v0 - 1 && -1 - x <= r.v1 + 1) { low = Math.min(low, r.y - 2); } }
        return low;
    }

    // ---------------------------------------------------------------- places the mission needs, in the world

    private static final int[][] BREAKERS = {{105, -150, 720}, {-138, -150, 738}, {-169, -196, 666}};   // u, y, v
    private static final int[][][] HATCHES = {{{133, UPPER, 686}, {133, UPPER, 744}}, {{-70, UPPER, 704}, {-70, UPPER, 746}}, {{-150, -197, 682}, {-187, -197, 682}}};
    private static final int[] LINE_ROOM = {10, 16, 23};
    private static BlockPos place(int u, int y, int v) { return CENTER.offset(-1 - v, y, u); }
    /** The breaker of production line {@code index}: foundry, assembly, armoury. */
    public static BlockPos breaker(int index) { int[] at = BREAKERS[index]; return place(at[0], at[1], at[2]); }
    public static int breakerAt(BlockPos pos) {
        for (int i = 0; i < LINES; i++) { if (breaker(i).equals(pos)) { return i; } }
        return -1;
    }
    /** Where a line's guardians come out. */
    public static List<BlockPos> hatches(int index) { return java.util.Arrays.stream(HATCHES[index]).map(at -> place(at[0], at[1], at[2])).toList(); }
    /** The room a line works in. */
    public static AABB room(int index) { Room r = ROOMS[LINE_ROOM[index]]; return new AABB(place(r.u0, r.y, r.v1), place(r.u1 + 1, r.y + r.high, r.v0 - 1)); }
    /** Where the armoured guardian of the third line stands. */
    public static BlockPos post() { return place(-169, -197, 690); }
    public static BlockPos middle() { return place(0, LOWER, TITAN); }
    /** One of the bars of the vault in the Titan's chest. */
    public static BlockPos vault() { return place(0, VAULT, TITAN - 5); }
    /** A burner in the foundry's causeways, and in which half of the cycle it burns. */
    public record Jet(BlockPos pos, int phase) {}
    private static final int[] JETS = {88, 92, 96, 114, 118, 122};
    public static List<Jet> jets() {
        List<Jet> jets = new ArrayList<>();
        for (int i = 0; i < JETS.length; i++) { for (int v = LINE - 1; v <= LINE + 1; v++) { jets.add(new Jet(place(JETS[i], UPPER, v), i % 2)); } }
        return jets;
    }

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
        if (!c.touches(-RADIUS, -624, -312, 311)) { return; }
        Works w = new Works(c);
        if (!c.preview()) {
            w.shell();
            c.clip(true);
            for (Room r : ROOMS) { if (c.touches(-2 - r.v1, -r.v0, r.u0 - 1, r.u1 + 1)) { w.carve(r); } }
            if (c.touches(-768, -672, -61, 60)) { w.galleries(); w.hall(); w.titan(); w.machines(); w.descent(); }
            if (c.touches(-768, -672, 61, 142)) { w.foundry(); w.casting(); w.rolling(); w.furnaces(); }
            if (c.touches(-768, -648, 143, 192)) { w.design(); w.moulds(); w.ingots(); w.boilers(); w.slag(); }
            if (c.touches(-768, -648, 193, 240)) { w.entrance(); w.lockers(); w.canteen(); w.ore(); w.coal(); }
            if (c.touches(-768, -672, -143, -62)) { w.assembly(); w.limbs(); w.arena(); w.scrap(); }
            if (c.touches(-768, -648, -193, -144)) { w.heads(); w.paint(); w.batteries(); w.armoury(); w.cores(); }
            if (c.touches(-768, -648, -241, -194)) { w.dispatch(); w.quality(); w.quarters(); w.ranks(); w.repairs(); }
            w.links();
            c.clip(false);
        }
        w.windows();
    }

    private static final class Works extends SmartMonumentFrame {
        Works(SmartMonumentCanvas c) { super(c, false, SectorColour.EMBER, Blocks.ORANGE_STAINED_GLASS); }

        private static int circuit(int u) { return u >= 60 ? 0 : u >= -61 ? LINES : u >= -143 ? 1 : 2; }
        /** Half of the lamps go from fire to emergency red when their line stops. */
        @Override void lit(int u, int y, int v) { power(u, y, v, circuit(u), b(glow()), light()); }
        private void power(int u, int y, int v, int circuit, BlockState on, BlockState off) { c.power(x(u, v), y, z(u, v), circuit, on, off); }
        private boolean has(int u, int v) { return c.has(x(u, v), z(u, v)); }
        /** The same distance to both sides of the middle: 0 for u -1 and 0. */
        private static int axis(int n) { return n < 0 ? -1 - n : n; }
        private static BlockState bars(Direction.Axis axis) { return b(ModBlocks.SMART_BARS.get()).setValue(SmartBarsBlock.AXIS, axis); }
        private static BlockState fence() { return b(ModBlocks.SMART_ANCIENT_WALL.get()); }

        // ------------------------------------------------------------ structure

        void shell() {
            for (int x = Math.max(c.minX, -RADIUS); x <= Math.min(c.maxX, -624); x++) {
                for (int z = Math.max(c.minZ, -312); z <= Math.min(c.maxZ, 311); z++) {
                    if (z < -240 || z > 239) { if (-1 - x < 696) { continue; } }
                    if (!interior(x, z)) { continue; }
                    int base = (int) Math.floor(x * 0.16);
                    c.box(x, x, base + FLOOR_BOTTOM, base + UPPER_TOP, z, z, joint());
                }
            }
        }
        /** A link through the wall between two rooms, given as south of the middle, and its mirror image to the north. */
        private void links(int wall, int line, int nearer, int farther, int half, int high) { link(wall, line, nearer, farther, half, high); link(-2 - wall, line, farther, nearer, half, high); }
        private void climbs(int u, int v, int low, int high, int dir) { climb(u, v, low, high, dir); climb(-1 - u, v, low, high, -dir); }
        void links() {
            links(60, LINE, UPPER, UPPER, 6, 9); links(60, LINE, LOWER, LOWER, 6, 9); links(60, LINE, HALL, -192, 6, 9); links(60, LINE, -214, -214, 5, 8);
            links(142, 708, UPPER, -145, 5, 8); links(142, 708, LOWER, -178, 5, 7); links(142, 708, -192, -197, 5, 7); links(142, 708, -214, -214, 5, 7);
            links(192, WING_LINE, -145, -149, 6, 9); links(192, WING_LINE, -162, -162, 4, 5); links(192, WING_LINE, -178, -173, 4, 5); links(192, WING_LINE, -197, -195, 5, 8); links(192, WING_LINE, -214, -213, 4, 7);
            // Beside the towers
            climbs(198, 734, -213, -195, 1); climbs(222, 653, -195, -173, -1); climbs(200, 734, -173, -162, 1); climbs(220, 653, -162, -149, -1);
            // Between
            climbs(150, 734, -214, -197, 1); climbs(186, 653, -197, -178, -1); climbs(150, 734, -178, -162, 1); climbs(186, 653, -162, -145, -1);
            climbs(80, 758, -214, -192, 1); climbs(120, 677, -192, LOWER, -1); climbs(80, 758, LOWER, UPPER, 1);
            // The hall
            climb(30, 677, -214, HALL, 1); climb(20, 758, HALL, LOWER, 1); climb(-20, 758, LOWER, UPPER, -1);
        }
        /** Tall windows of red glass, as in the rest of the ring, wherever they clear the light strip outside. */
        void windows() {
            BlockState pane = c.preview() ? b(FILLER) : glass();
            int[][] places = {{68, 764, 1}, {112, 764, 1}, {128, 764, 1}, {68, 672, 0}, {92, 672, 0}, {148, 740, 1}, {172, 740, 1}, {150, 648, 0}, {206, 740, 1}, {226, 740, 1}, {4, 764, 1}, {40, 764, 1}, {12, 672, 0}, {40, 672, 0}};
            for (int[] at : places) {
                for (int u : new int[]{at[0], -6 - at[0]}) {
                    int v = at[1], strip = (int) Math.floor(x(u, v) * 0.16) - 43, room = at[2] == 1 ? v - 1 : v + 4;
                    for (Room r : ROOMS) {
                        if (u < r.u0 || u + 5 > r.u1 || r.high < 13) { continue; }
                        boolean hall = r.high > 30;
                        for (int y1 : hall ? new int[]{r.y + 14, r.y + 38, r.y + 60} : new int[]{r.y + 12, r.y + r.high - 4}) {
                            if (y1 - 10 <= strip + 5 && y1 + 1 >= strip - 5 || hall && at[2] == 0 && y1 > -156) { continue; }
                            paint(u - 1, u + 6, y1 - 10, y1 + 1, v, v + 3, (pu, y, pv) -> pu < u || pu > u + 5 || y < y1 - 9 || y > y1 ? b(polished()) : pv == v + 1 || pv == v + 2 ? pane : AIR);
                            if (!c.preview()) { box(u, u + 5, y1 - 9, y1, room, room, AIR); }
                            if (!hall) { break; }
                        }
                    }
                }
            }
        }

        // ------------------------------------------------------------ machinery

        /** Molten metal two deep in the floor, that sets with its circuit; {@code dry} are the places to stand. */
        private void molten(int u0, int u1, int v0, int v1, int y, int circuit, BiPredicate<Integer, Integer> dry) {
            paint(u0 - 1, u1 + 1, y - 4, y - 1, v0 - 1, v1 + 1, (u, py, v) -> u < u0 || u > u1 || v < v0 || v > v1 ? py == y - 1 ? (u + v) % 6 == 0 ? light() : b(pipe()) : b(joint())
                    : py < y - 2 ? b(joint()) : dry.test(u, v) ? b(py == y - 1 ? polished() : bricks()) : null);
            for (int u = u0; u <= u1; u++) { for (int v = v0; v <= v1; v++) { if (has(u, v) && !dry.test(u, v)) { for (int k = 1; k <= 2; k++) { power(u, y - k, v, circuit, cold(u, v), b(Blocks.LAVA)); } } } }
        }
        private static BlockState cold(int u, int v) { return b(hash(u, v, 501) % 5 == 0 ? Blocks.MAGMA_BLOCK : Blocks.SMOOTH_BASALT); }
        /** A belt whose top is at y, moving towards {@code to}, with a rail on each side. */
        private void belt(int u0, int u1, int v0, int v1, int y, Direction to, int circuit) {
            BlockState on = b(ModBlocks.SMART_CONVEYOR.get()).setValue(HorizontalDirectionalBlock.FACING, to);
            boolean along = to.getAxis() == fwd.getAxis();
            for (int u = u0; u <= u1; u++) {
                for (int v = v0; v <= v1; v++) {
                    if (!has(u, v)) { continue; }
                    if (along ? v == v0 || v == v1 : u == u0 || u == u1) { set(u, y, v, (along ? u : v) % 8 == 0 ? light() : metal()); }
                    else { power(u, y, v, circuit, on.setValue(SmartConveyorBlock.RUNNING, false), on); }
                }
            }
        }
        /** A guardian, five blocks high, as far as it got: 0 legs, 1 body, 2 arms, 3 finished. */
        private void dummy(int u, int y, int v, Direction front, int stage) {
            int cx = x(u, v), cz = z(u, v);
            Direction side = front.getClockWise();
            for (int s = -2; s <= 2; s++) {
                int px = cx + side.getStepX() * s, pz = cz + side.getStepZ() * s, a = Math.abs(s);
                if (a == 1) { c.box(px, px, y, y + 1, pz, pz, fence()); }
                if (stage > 0 && a < 2) { c.set(px, y + 2, pz, metal()); c.set(px, y + 3, pz, a == 0 ? light() : metal()); }
                if (stage > 1 && a == 2) { c.box(px, px, y + 2, y + 3, pz, pz, fence()); }
                if (stage > 2 && a == 0) { c.set(px, y + 4, pz, head(hero(hash(u, y, v)), front)); }
            }
        }
        /** A robot arm on a post, reaching out over v towards {@code dir} (1 outwards, -1 inwards). */
        private void robot(int u, int y, int v, int dir) {
            box(u - 1, u + 1, y, y, v - 1, v + 1, polished()); box(u, u, y + 1, y + 4, v, v, pillarBlock()); box(u - 1, u + 1, y + 5, y + 6, v, v, metal());
            for (int i = 1; i <= 4; i++) { set(u, y + 6 + (i < 3 ? 1 : 0), v + dir * i, i == 2 ? b(pipe()) : metal()); }
            set(u, y + 5, v + dir * 4, pipe()); set(u, y + 4, v + dir * 4, light());
        }
        /** A gear lying flat: a toothed wheel with spokes. */
        private void gear(int cu, int cv, int y, int r, int salt) {
            paint(cu - r - 2, cu + r + 2, y, y + 1, cv - r - 2, cv + r + 2, (u, py, v) -> cog(u - cu, v - cv, r, salt));
        }
        /** The same standing against a wall across v. */
        private void wheel(int cu, int cy, int v, int r, int salt) { paint(cu - r - 2, cu + r + 2, cy - r - 2, cy + r + 2, v, v, (u, y, pv) -> cog(u - cu, y - cy, r, salt)); }
        private BlockState cog(int a, int d, int r, int salt) {
            double far = Math.hypot(a, d), turn = (Math.atan2(d, a) / Math.PI + 1) * r + salt * 0.5;
            if (far > r) { return far <= r + 1.8 && Math.floorMod((int) Math.floor(turn), 2) == 0 ? metal() : null; }
            return far > r - 2 ? metal() : far < 1.2 ? light() : far < 2.6 ? b(polished()) : Math.min(Math.abs(a), Math.abs(d)) < 1 ? b(pipe()) : far > r - 3 ? b(polished()) : null;
        }
        /** A press: an anvil on the floor and the hammer over it, on a shaft from the ceiling. */
        private void press(int u, int v, int y, int high, int gap) {
            box(u - 2, u + 2, y, y, v - 2, v + 2, metal()); box(u - 1, u + 1, y, y, v - 1, v + 1, polished());
            box(u - 2, u + 2, y + gap, y + gap + 2, v - 2, v + 2, polished()); box(u - 2, u + 2, y + gap, y + gap, v - 2, v + 2, pipe());
            box(u - 1, u + 1, y + gap + 3, y + high - 1, v - 1, v + 1, metal()); box(u, u, y + gap + 3, y + high - 1, v, v, pillarBlock());
            for (int s : new int[]{-3, 3}) { box(u + s, u + s, y, y + high - 1, v, v, pillarBlock()); set(u + s, y + 3, v, light()); }
        }
        /** A furnace nine blocks high; its mouth looks towards {@code front} (in or out) and goes out with the foundry. */
        private void furnace(int u, int y, int back, Direction front) {
            int s = front == out ? 1 : -1;
            for (int d = 0; d < 6; d++) {
                int v = back + s * d, at = d;
                paint(u - 4, u + 4, y, y + 9, v, v, (pu, py, pv) -> {
                    int a = Math.abs(pu - u), k = py - y;
                    if (k == 9) { return at < 5 && a < 4 ? b(polished()) : null; }
                    if (at == 5) { return a == 4 || k == 6 ? b(k == 6 ? pipe() : pillarBlock()) : k == 0 && a < 3 ? slab() : null; }
                    return a < 3 && k > 0 && k < 5 - (a == 2 ? 1 : 0) ? at == 4 ? AIR : null : b(k == 6 || a == 4 ? polished() : (a + k) % 4 == 0 ? joint() : bricks());
                });
                if (d < 4) { for (int pu = u - 2; pu <= u + 2; pu++) { for (int k = 1; k < 5; k++) { if (Math.abs(pu - u) < 2 || k < 4) { if (has(pu, v)) { power(pu, y + k, v, 0, b(ModBlocks.SMART_LAMP.get()), light()); } } } } }
            }
            box(u - 1, u + 1, y + 10, y + 13, back + s, back + 3 * s, bricks());
        }
        private void boiler(int cu, int cv, int y, int high) {
            paint(cu - 4, cu + 4, y, y + high, cv - 4, cv + 4, (u, py, v) -> {
                double d = Math.hypot(u - cu, v - cv); int k = py - y;
                if (d > 4.3 - (k >= high - 1 ? 1.2 : 0)) { return null; }
                if (k == 0) { return b(polished()); }
                return d > 3.2 && (u == cu || v == cv) && k >= 3 && k <= 5 ? light() : k % 5 == 2 ? b(pipe()) : metal();
            });
        }
        /** Bars of metal, stacked criss-cross. */
        private void bullion(int u0, int u1, int v0, int v1, int y, int high) {
            paint(u0, u1, y, y + high - 1, v0, v1, (u, py, v) -> {
                int k = py - y, edge = Math.min(Math.min(u - u0, u1 - u), Math.min(v - v0, v1 - v));
                if (edge < k / 2) { return null; }
                return ((k % 2 == 0 ? u : v) & 3) == 3 ? b(joint()) : (hash(u / 4, k, v / 4) % 6 == 0) ? b(Blocks.IRON_BLOCK) : metal();
            });
        }
        private void heap(int cu, int cv, int y, int r, Block one, Block other) {
            paint(cu - r, cu + r, y, y + r, cv - r, cv + r, (u, py, v) -> Math.hypot(u - cu, v - cv) + (py - y) * 1.3 + hash(u / 2, v / 2, cu) % 3 * 0.7 < r ? b(hash(u, py, v) % 4 == 0 ? other : one) : null);
        }
        private void column(int cu, int cv, int y, int high) {
            paint(cu - 2, cu + 1, y, y + high - 1, cv - 2, cv + 1, (u, py, v) -> {
                int a = axis(u - cu), d = axis(v - cv), k = py - y;
                if (a == 1 && d == 1) { return k == 0 || k == high - 1 ? b(polished()) : null; }
                return a == 0 && d == 0 ? b(k % 7 == 5 ? glow() : pillarBlock()) : k < 2 || k > high - 3 ? b(polished()) : k % 7 == 5 ? b(pipe()) : null;
            });
        }
        /** A ladle hanging from the ceiling, full of metal, that pours into what is under it. */
        private void ladle(int cu, int cv, int y, int top, int floor, int circuit) {
            paint(cu - 6, cu + 6, y - 6, y, cv - 6, cv + 6, (u, py, v) -> { double d = Math.sqrt((u - cu) * (u - cu) + (v - cv) * (v - cv) + (py - y) * (py - y)); return d > 6.2 ? null : d > 4.6 || py == y ? d > 4.6 ? py == y ? b(pipe()) : metal() : null : null; });
            for (int u = cu - 5; u <= cu + 5; u++) { for (int v = cv - 5; v <= cv + 5; v++) { for (int k = -5; k < 0; k++) { if (has(u, v) && Math.sqrt((u - cu) * (u - cu) + (v - cv) * (v - cv) + k * k) <= 4.6) { power(u, y + k, v, circuit, cold(u, v), b(Blocks.LAVA)); } } } }
            for (int s : new int[]{-5, 5}) { box(cu + s, cu + s, y + 1, top, cv, cv, Blocks.CHAIN); box(cu, cu, y + 1, top, cv + s, cv + s, Blocks.CHAIN); }
            for (int py = floor; py < y - 5; py++) { if (has(cu, cv)) { power(cu, py, cv, circuit, AIR, light()); } }
        }
        /** The gate a line's guardians come out of, against whatever is behind it. */
        private void hatch(int[] at, Direction to) {
            int cx = x(at[0], at[2]), cz = z(at[0], at[2]);
            Direction side = to.getClockWise();
            for (int d = -3; d <= -1; d++) {
                for (int s = -3; s <= 3; s++) {
                    int px = cx + to.getStepX() * d + side.getStepX() * s, pz = cz + to.getStepZ() * d + side.getStepZ() * s, a = Math.abs(s);
                    for (int k = 0; k <= 5; k++) { c.set(px, at[1] + k, pz, a == 3 || k == 5 ? b(d == -1 ? pipe() : polished()) : d == -3 ? k == 2 && a < 2 ? light() : b(joint()) : AIR); }
                }
            }
            c.box(cx, cx, at[1] - 1, at[1] - 1, cz, cz, b(pipe()));
        }
        private void breaker(int index, Direction front) {
            int[] at = BREAKERS[index];
            box(at[0] - 1, at[0] + 1, at[1] - 1, at[1] - 1, at[2] - 1, at[2] + 1, slab()); set(at[0], at[1] - 1, at[2], polished());
            set(at[0], at[1], at[2], b(ModBlocks.SMART_BREAKER.get()).setValue(HorizontalDirectionalBlock.FACING, front));
        }
        private void hook(int u, int top, int v, int chain) { box(u, u, top - chain, top, v, v, Blocks.CHAIN); }

        // ------------------------------------------------------------ the middle

        /** Two galleries all around the hall, the upper one where the stairs from the ramp arrive. */
        void galleries() {
            for (int y : new int[]{LOWER, UPPER}) {
                paint(-60, 59, y - 2, y, 676, 763, (u, py, v) -> {
                    int a = axis(u);
                    if (v > 687 && v < 752 && a < 50) { return null; }
                    boolean rim = (v == 687 || v == 752) && a <= 50 || a == 50 && v >= 687 && v <= 752;
                    if (py == y) { return !rim || y == LOWER && v == 687 && a < 3 ? null : (u + v) % 6 == 0 ? b(pillarBlock()) : fence(); }
                    if (py == y - 2) { return rim || a % 8 == 0 ? b(polished()) : null; }
                    return rim ? b(pipe()) : a % 8 == 4 && v % 8 == 4 ? light() : a % 8 == 0 || v % 8 == 0 ? b(pavement()) : b(polished());
                });
            }
            for (int u : new int[]{-50, -34, -18, 17, 33, 49}) { for (int v : new int[]{687, 752}) { box(u, u, HALL, UPPER - 3, v, v, pillarBlock()); for (int k : new int[]{5, 14, 31, 40}) { set(u, HALL + k, v, light()); } } }
        }
        void hall() {
            molten(-46, -14, 698, 704, HALL, LINES, (u, v) -> Math.floorMod(u, 16) < 3);
            molten(13, 45, 698, 704, HALL, LINES, (u, v) -> Math.floorMod(u, 16) < 3);
            molten(-46, -20, 740, 746, HALL, LINES, (u, v) -> Math.floorMod(u, 16) < 3);
            molten(19, 45, 740, 746, HALL, LINES, (u, v) -> Math.floorMod(u, 16) < 3);
            ladle(-26, 701, -158, -132, HALL, LINES); ladle(25, 743, -158, -132, HALL, LINES);
            // Rails for the cranes under the ceiling, and what they carry.
            for (int v : new int[]{709, 735}) { box(-60, 59, -134, -133, v - 1, v, metal()); box(-60, 59, -135, -135, v - 1, v, pipe()); }
            for (int u : new int[]{-24, 34}) { box(u - 2, u + 2, -137, -136, 706, 738, polished()); box(u, u, -138, -138, 708, 736, pipe()); }
            for (int u : new int[]{32, 35}) { box(u, u, -161, -139, 722, 722, Blocks.CHAIN); }
            // Scaffolding on both sides of the Titan, with a floor every twelve blocks.
            for (int s : new int[]{-1, 1}) {
                int u0 = s < 0 ? -26 : 20;
                paint(u0, u0 + 5, HALL, HALL + 48, 728, 739, (u, y, v) -> {
                    boolean eu = u == u0 || u == u0 + 5, ev = v == 728 || v == 739; int k = y - HALL;
                    if (eu && ev) { return b(k % 12 == 6 ? glow() : pillarBlock()); }
                    if (k % 12 == 0 && k > 0) { return eu || ev ? b(pipe()) : metal(); }
                    return k % 12 == 1 && k > 1 && (eu || ev) ? b(Blocks.IRON_BARS) : (eu || ev) && k % 12 == (eu ? v - 727 : u - u0 + 3) ? b(Blocks.CHAIN) : null;
                });
            }
            for (int u : new int[]{-44, 43}) { bust(u, HALL, 722, u < 0 ? fwd : back, u); }
            crates(48, 56, 690, 704, HALL, 4, 511); crates(-57, -48, 736, 748, HALL, 4, 512);
            wheel(-34, -184, 763, 8, 0); wheel(-52, -184, 763, 6, 1);
            for (int u : new int[]{-46, 45}) { lamp(u, -132, 722, 12); }
        }
        /** Sixty blocks of guardian. It has no right arm yet: a crane holds it beside him. Its chest is a vault. */
        void titan() {
            if (!c.touches(-1 - TITAN - 6, -688, -18, 44)) { return; }
            paint(-16, 15, HALL, HALL + 59, TITAN - 7, TITAN + 4, (u, y, v) -> {
                int s = (u < 0 ? -1 : 1) * ((axis(u) + 1) / 2), f = Math.floorDiv(TITAN - v, 2), k = (y - HALL) / 2, a = Math.abs(s);
                if (s >= 5) { return null; }
                BlockState cell = guardianCell(f, s, k, true);
                if (k >= 14 && k <= 21 && a <= 3 && Math.abs(f) <= 1) { return AIR; }
                if (cell == null) { return null; }
                if (f == 2 && y >= VAULT && y < VAULT + 5 && axis(u) < 2) { return AIR; }   // the way in, below
                if (cell.is(glow())) { return light(); }
                return cell.is(ModBlocks.SMART_RUINED_METAL.get()) && hash(Math.floorDiv(u, 3), Math.floorDiv(y, 4), v / 3) % 6 == 0 ? (y & 1) == 0 ? light() : b(joint()) : cell;   // plates still missing
            });
            paint(26, 42, -190, -160, TITAN - 7, TITAN + 4, (u, y, v) -> { int k = Math.floorDiv(y + 206, 2), s = 5 + Math.floorDiv(u - 31, 2); return s < 5 || s > 7 ? null : guardianCell(Math.floorDiv(TITAN - v, 2), s, Math.min(22, k), true); });
            for (int u = -2; u <= 1; u++) {
                for (int v = TITAN - 5; v <= TITAN - 4; v++) { for (int k = 0; k < 5; k++) { if (has(u, v)) { if (v == TITAN - 5) { power(u, VAULT + k, v, LINES, AIR, b(ModBlocks.SMART_SEALED_BARS.get()).setValue(SmartBarsBlock.AXIS, Direction.Axis.X)); } } } }
            }
            // The eyes, shut until the factory stops.
            for (int u = -5; u <= 4; u++) { for (int k = 52; k <= 53; k++) { for (int v = TITAN - 5; v <= TITAN - 4; v++) { if (axis(u) >= 1 && has(u, v)) { power(u, HALL + k, v, LINES, light(), b(joint())); } } } }
            for (int u : new int[]{-5, -2, 1, 4}) { set(u, VAULT, TITAN + 2, chest(in)); }
            box(-1, 0, VAULT, VAULT, TITAN, TITAN, light()); for (int u : new int[]{-7, 6}) { box(u, u, VAULT, VAULT + 13, TITAN, TITAN, pillarBlock()); set(u, VAULT + 4, TITAN, light()); }
            // The bridge to it, from the lower gallery.
            paint(-4, 3, LOWER - 2, VAULT + 1, 688, 716, (u, y, v) -> {
                int a = axis(u), rise = Math.max(0, Math.min(4, v - 706)), top = LOWER + rise;
                if (a == 3) { return y == top - 1 ? b(pipe()) : y == top ? v % 6 == 0 ? b(pillarBlock()) : fence() : y == top + 1 && v % 6 == 0 ? light() : null; }
                if (y == top - 1) { return rise > 0 && v - 706 <= 4 ? stairs(out) : a == 0 && v % 4 == 0 ? light() : b(polished()); }
                return y == top - 2 && v % 6 < 2 ? metal() : null;
            });
        }
        /** Under the hall: the gears that move all of it. */
        void machines() {
            int y = -214;
            for (int[] g : new int[][]{{-42, 698, 10, 0}, {-20, 698, 10, 1}, {2, 698, 10, 0}, {-42, 743, 10, 1}, {-20, 743, 10, 0}, {2, 743, 10, 1}, {24, 743, 10, 0}, {46, 743, 10, 1}}) {
                gear(g[0], g[1], y + 7, g[2], g[3]); box(g[0], g[0], y, y + 13, g[1], g[1], pillarBlock()); box(g[0] - 1, g[0] + 1, y, y, g[1] - 1, g[1] + 1, polished()); set(g[0], y + 3, g[1], light());
            }
            for (int u : new int[]{26, 40, 52}) { boiler(u, 698, y, 8); box(u, u, y + 8, y + 13, 698, 698, pipe()); }
            box(-58, 57, y + 10, y + 10, 712, 712, pipe()); box(-58, 57, y + 10, y + 10, 727, 727, pipe());
            for (int u = -54; u <= 54; u += 12) { column(u, 712, y, 14); column(u, 728, y, 14); }
        }
        /** From the ramp's mouth two stairs go down along the inner wall to the upper gallery, face to face with the Titan. */
        void descent() {
            int deck = -109;
            paint(-53, 52, UPPER - 1, -104, 676, 684, (u, y, v) -> {
                int a = axis(u), step = a <= 9 ? deck : deck - (a - 9);
                boolean open = a < 21;
                if (step < UPPER - 1) { return null; }
                if (v == 684) {
                    if (y > step && y <= step + 8 && step < -131 && y != step + 1) { return y < -129 ? AIR : null; }
                    if (y == step + 1 && step < -131) { return u % 5 == 0 ? light() : fence(); }
                    if (open && y >= deck) { return y <= deck + 1 && (a > 4 || y < deck) ? b(polished()) : AIR; }
                    return y > step && y > -131 && y < -113 ? SmartMonumentCanvas.wall(x(u, v), y, z(u, v), true) : null;
                }
                if (y == step) { return a <= 9 ? b(a % 5 == 0 ? pipe() : polished()) : stairs(u > 0 ? back : fwd); }
                if (y < step) { return y > step - 3 ? b(polished()) : null; }
                if (open) { return AIR; }
                if (a <= 22 && y >= deck && y <= deck + 1) { return b(polished()); }
                return y <= Math.min(step + 8, -114) ? AIR : null;
            });
            for (int u : new int[]{-11, 10}) { box(u, u, deck + 1, deck + 6, 685, 686, pillarBlock()); box(u, u, deck + 7, deck + 7, 685, 686, glow()); }
        }

        // ------------------------------------------------------------ south: metal

        /** A lake of metal with the first breaker on an island in it; burners cross the way there. */
        void foundry() {
            int y = UPPER;
            molten(84, 126, 692, 748, y, 0, (u, v) -> Math.abs(u - 105) <= 5 && Math.abs(v - LINE) <= 5 || Math.abs(v - LINE) <= 1);
            for (int u : JETS) { box(u, u, y - 1, y - 1, LINE - 1, LINE + 1, metal()); }
            for (int s : new int[]{-5, 5}) { for (int t : new int[]{-5, 5}) { box(105 + s, 105 + s, y, y + 3, LINE + t, LINE + t, pillarBlock()); set(105 + s, y + 4, LINE + t, light()); } }
            breaker(0, back);
            ladle(94, 704, y + 14, y + 21, y, 0); ladle(116, 736, y + 14, y + 21, y, 0); ladle(116, 704, y + 14, y + 21, y, 0); ladle(94, 736, y + 14, y + 21, y, 0);
            for (int[] at : HATCHES[0]) { hatch(at, back); }
            for (int u : new int[]{70, 78}) { column(u, 700, y, 23); column(u, 740, y, 23); }
            screen(108, 124, y + 12, y + 20, 676);
        }
        /** Channels that lead the metal into the moulds beside them. */
        void casting() {
            int y = LOWER;
            for (int v : new int[]{692, 732}) {
                molten(70, 134, v, v + 2, y, 0, (u, pv) -> u % 16 < 3);
                for (int u = 74; u <= 130; u += 16) {
                    int cu = u;
                    for (int side : new int[]{v - 7, v + 6}) { int sv = side; paint(u, u + 7, y, y, side, side + 3, (pu, py, pv) -> pu == cu || pu == cu + 7 || pv == sv || pv == sv + 3 ? b(polished()) : null); box(u + 1, u + 6, y - 1, y - 1, side + 1, side + 2, light()); }
                }
            }
            for (int u : new int[]{76, 92, 108, 124}) { press(u, 748, y, 17, 5); column(u + 8, 704, y, 17); }
            for (int u = 72; u <= 132; u += 10) { hook(u, y + 15, 720, 5); set(u, y + 9, 720, metal()); }
        }
        /** Rolling mill: belts under heavy rollers. */
        void rolling() {
            int y = -192;
            for (int v : new int[]{690, 732, 744}) {
                belt(72, 132, v, v + 6, y, fwd, 0);
                for (int u = 80; u <= 128; u += 16) {
                    int cu = u;
                    paint(u - 3, u + 3, y + 1, y + 9, v - 1, v + 7, (pu, py, pv) -> { double d = Math.hypot(pu - cu, py - y - 5); return pv == v - 1 || pv == v + 7 ? Math.abs(pu - cu) < 2 ? b(py == y + 9 ? pipe() : polished()) : null : d < 2.6 ? d < 1 ? b(pipe()) : metal() : null; });
                    box(u - 1, u + 1, y, y, v - 1, v - 1, polished()); box(u - 1, u + 1, y, y, v + 7, v + 7, polished());
                }
                for (int u = 87; u <= 124; u += 12) { box(u, u + 2, y + 1, y + 1, v + 2, v + 4, light()); }
            }
            bullion(72, 79, 700, 707, y, 5); bullion(84, 91, 700, 707, y, 5); bullion(96, 103, 700, 707, y, 5);
        }
        void furnaces() {
            int y = -214;
            for (int u = 68; u <= 134; u += 11) { furnace(u, y, 676, out); if (u > 106) { furnace(u, y, 763, in); } }
            molten(78, 124, 700, 706, y, 0, (u, v) -> u % 16 < 3);
            for (int u : new int[]{76, 92, 108, 124}) { column(u, 734, y, 18); }
            heap(72, 744, y, 5, ModBlocks.SMART_FRACTURED_STONE.get(), ModBlocks.SMART_RUINED_METAL.get());
            for (int u = 70; u < 136; u += 13) { hook(u, y + 16, 728, 6); set(u, y + 9, 728, light()); }
        }
        /** Where they were drawn: how a guardian grows, on four stands, and the tables. */
        void design() {
            int y = -145;
            for (int i = 0; i < 4; i++) { int u = 151 + i * 10; box(u - 3, u + 3, y, y, 722, 726, slab()); box(u - 2, u + 2, y, y, 723, 725, polished()); dummy(u, y + 1, 724, in, i); lamp(u, y + 19, 724, 6); }
            for (int v : new int[]{668, 676, 684}) { desk(150, 164, v, y, out); }
            for (int v : new int[]{668, 680}) { box(172, 186, y, y, v, v + 3, table()); for (int u = 173; u < 186; u += 4) { set(u, y + 1, v + 1, u % 8 == 1 ? b(Blocks.LANTERN) : b(Blocks.WHITE_CARPET)); set(u, y, v + 5, seat(out)); } }
            screen(150, 186, y + 7, y + 17, 739); shelves(148, 164, 652, y, 4, 531); bust(188, y, 716, back, 7); bust(188, y, 684, back, 8);
        }
        void moulds() {
            int y = -162;
            for (int u : new int[]{152, 166, 180}) {
                for (int v : new int[]{668, 682, 712}) {
                    int cu = u, cv = v;
                    paint(u - 5, u + 5, y - 1, y, v - 4, v + 7, (pu, py, pv) -> {   // the shape of a guardian lying down
                        int a = Math.abs(pu - cu), k = pv - cv + 4; boolean shape = k < 1 ? false : k < 5 ? a == 1 || a == 2 : k < 9 ? a < 5 && a != 3 : k < 11 && a < 2;
                        return py == y ? a == 5 || k == 0 || k == 11 ? b(polished()) : shape ? null : slab() : shape ? light() : null;
                    });
                }
            }
            for (int u = 150; u <= 186; u += 9) { hook(u, y + 11, 700, 3); set(u, y + 7, 700, metal()); }
        }
        void ingots() {
            int y = -178;
            for (int u : new int[]{148, 160, 172}) { bullion(u, u + 7, 664, 673, y, 6); bullion(u, u + 7, 678, 687, y, 4 + u % 3); bullion(u + 4, u + 11, 714, 723, y, 5); }
            box(148, 188, y + 9, y + 9, 690, 690, metal()); box(148, 188, y + 9, y + 9, 710, 710, metal());
            crates(180, 190, 726, 738, y, 4, 541); set(188, y, 690, barrel(back)); set(188, y, 692, barrel(back));
        }
        void boilers() {
            int y = -197;
            for (int v : new int[]{672, 684, 718}) { for (int u : new int[]{152, 164, 176, 186}) { boiler(u, v, y, 11); box(u, u, y + 11, y + 14, v, v, pipe()); } box(150, 188, y + 13, y + 13, v, v, pipe()); }
            desk(152, 184, 692, y, out);
        }
        void slag() {
            int y = -214;
            for (int v : new int[]{668, 684, 720}) { molten(150, 184, v, v + 4, y, 0, (u, pv) -> u % 12 < 3); }
            heap(186, 676, y, 5, ModBlocks.SMART_FRACTURED_STONE.get(), Blocks.MAGMA_BLOCK);
            for (int u : new int[]{154, 168, 182}) { column(u, 678, y, 13); column(u, 714, y, 13); }
        }
        /** The way in from the laboratories' tower: turnstiles and a row of what was made here. */
        void entrance() {
            int y = -149;
            paint(225, 225, y, y + 4, 659, 739, (u, py, v) -> { int m = v % 12; return m < 4 ? null : m == 4 || m == 11 ? b(py == y + 4 ? glow() : pillarBlock()) : py == y ? b(polished()) : py == y + 4 ? b(pipe()) : glazing; });
            for (int v = 712; v <= 734; v += 7) { for (int u : new int[]{200, 214}) { box(u - 1, u + 1, y, y, v - 3, v + 3, slab()); box(u, u, y, y, v - 2, v + 2, polished()); dummy(u, y + 1, v, fwd, 3); } }
            desk(200, 220, 684, y, out); desk(200, 220, 672, y, out); screen(198, 220, y + 9, y + 19, 739); wheel(214, y + 13, 652, 7, 0);
            lamp(208, y + 23, 700, 7); lamp(232, y + 23, 700, 7); bust(234, y, 690, back, 4); bust(234, y, 714, back, 5);
        }
        void lockers() {
            int y = -162;
            for (int v = 664; v <= 728; v += 8) { if (Math.abs(v - 699) > 8) { paint(200, 232, y, y + 2, v, v, (u, py, pv) -> u % 6 == 0 ? b(pillarBlock()) : py == y + 2 ? slab() : hash(u, py, pv) % 6 == 0 ? barrel(out) : metal()); for (int u = 203; u < 232; u += 6) { set(u, y, v + 3, seat(out)); } } }
        }
        void canteen() {
            int y = -173;
            for (int v : new int[]{664, 672, 680, 712, 720}) { for (int u = 200; u <= 228; u += 9) { box(u, u + 5, y, y, v, v, table()); set(u + 2, y + 1, v, Blocks.LANTERN); for (int i = 0; i < 6; i += 2) { set(u + i, y, v - 1, seat(in)); set(u + i, y, v + 1, seat(out)); } } }
            box(236, 236, y, y, 664, 724, polished()); for (int v = 666; v < 724; v += 5) { set(238, y, v, v % 2 == 0 ? b(Blocks.SMOKER) : barrel(back)); }
        }
        void ore() {
            int y = -195;
            heap(204, 670, y, 8, ModBlocks.SMART_FRACTURED_STONE.get(), Blocks.RAW_IRON_BLOCK); heap(206, 722, y, 8, ModBlocks.SMART_FRACTURED_STONE.get(), Blocks.RAW_COPPER_BLOCK); heap(230, 720, y, 9, ModBlocks.SMART_FRACTURED_STONE.get(), Blocks.RAW_IRON_BLOCK);
            for (int v : new int[]{690, 710}) { box(196, 236, y - 1, y - 1, v, v, polished()); box(196, 236, y, y, v, v, Blocks.RAIL); }
            for (int u : new int[]{200, 216, 232}) { hook(u, y + 16, 700, 6); box(u - 1, u + 1, y + 8, y + 9, 699, 701, metal()); column(u, 684, y, 18); }
            crates(196, 203, 684, 692, y, 4, 551); set(196, y, 700 + 8, chest(fwd));
        }
        void coal() {
            int y = -213;
            for (int[] h : new int[][]{{204, 668, 8}, {228, 666, 9}, {230, 722, 9}, {216, 680, 6}}) { heap(h[0], h[1], y, h[2], Blocks.COAL_BLOCK, Blocks.COAL_ORE); }
            belt(196, 236, 708, 713, y, back, 0);
            for (int u = 202; u < 236; u += 7) { set(u, y + 1, 710, Blocks.COAL_BLOCK); }
            for (int u : new int[]{200, 214, 228}) { column(u, 692, y, 14); }
        }

        // ------------------------------------------------------------ north: guardians

        /** The assembly: open belts with guardians half made and, behind glass, the one that leads against its will to the second breaker. */
        void assembly() {
            int y = UPPER;
            for (int v : new int[]{680, 692}) {
                belt(-136, -78, v, v + 5, y, fwd, 1);
                for (int i = 0; i < 5; i++) { dummy(-130 + i * 12, y + 1, v + 2, v < 690 ? out : in, Math.min(3, i)); }
            }
            for (int u = -124; u <= -82; u += 12) { robot(u, y, 688, -1); robot(u, y, 689, 1); robot(u, y, 701, -1); }
            // The tunnel: its belt fills it from wall to wall and runs outwards.
            box(-141, -90, y, y + 7, 732, 732, glazing); box(-141, -90, y, y + 7, 744, 744, glazing); box(-141, -90, y + 7, y + 7, 732, 744, glazing); box(-141, -141, y, y + 7, 732, 744, glazing);
            for (int u = -140; u <= -90; u += 10) { for (int v : new int[]{732, 744}) { box(u, u, y, y + 7, v, v, pillarBlock()); set(u, y + 4, v, light()); } box(u, u, y + 7, y + 7, 733, 743, pipe()); }
            for (int u = -133; u <= -92; u++) { for (int v = 733; v <= 743; v++) { if (has(u, v)) { BlockState on = b(ModBlocks.SMART_CONVEYOR.get()).setValue(HorizontalDirectionalBlock.FACING, fwd); power(u, y - 1, v, 1, on.setValue(SmartConveyorBlock.RUNNING, false), on); } } }
            for (int u = -128; u <= -98; u += 10) { int v = u % 20 == -8 ? 734 : 739; box(u, u, y, y + 3, v, v + 3, metal()); box(u, u, y + 3, y + 3, v, v + 3, pipe()); }   // to be dodged
            breaker(1, fwd);
            for (int[] at : HATCHES[1]) { hatch(at, back); }
            column(-84, 728, y, 23); column(-100, 724, y, 23); column(-120, 724, y, 23); screen(-130, -106, y + 11, y + 20, 763);
        }
        /** Arms and legs waiting on hooks. */
        void limbs() {
            int y = LOWER;
            for (int u = -136; u <= -72; u += 8) {
                for (int v : new int[]{690, 698, 736, 744}) {
                    boolean leg = (u / 8 + v) % 2 == 0;
                    hook(u, y + 15, v, 4); set(u, y + 10, v, light()); box(u, u, y + 6, y + 9, v, v, fence()); if (leg) { box(u, u + 1, y + 5, y + 5, v, v, metal()); } else { set(u, y + 5, v, Blocks.IRON_BARS); }
                }
            }
            for (int v : new int[]{690, 698, 736, 744}) { box(-140, -66, y + 16, y + 16, v, v, pipe()); }
            for (int u : new int[]{-132, -112, -92}) { shelves(u, u + 11, 704, y, 5, u + 700); shelves(u, u + 11, 728, y, 5, u + 740); }
            bullion(-78, -71, 704, 709, y, 4); robot(-74, y, 732, 1);
        }
        /** Where they were tried against each other: a ring behind bars. */
        void arena() {
            int y = -192;
            paint(-133, -73, y - 1, y + 5, 692, 752, (u, py, v) -> {
                double a = u + 102.5, d = v - 721.5, far = Math.hypot(a, d); int k = py - y;
                if (k < 0) { return far < 26 && (Math.abs(far - 14) < 0.8 || Math.abs(far - 5) < 0.7) ? light() : far < 25 ? b(hash(u, v, 561) % 6 == 0 ? ModBlocks.SMART_FRACTURED_STONE.get() : hash(u / 3, v / 3, 562) % 9 == 0 ? Blocks.COAL_BLOCK : ModBlocks.SMART_CRUST.get()) : null; }
                if (far < 26 || far > 27.5) { return null; }
                if (Math.min(Math.abs(a), Math.abs(d)) < 5) { return k == 5 ? b(pipe()) : AIR; }
                return k == 0 || k == 5 ? b(k == 5 ? pipe() : polished()) : (u + v) % 7 == 0 ? b(pillarBlock()) : bars(Math.abs(a) > Math.abs(d) ? Direction.Axis.Z : Direction.Axis.X);
            });
            for (int[] at : new int[][]{{-114, 708, 2}, {-90, 736, 1}, {-112, 734, 0}, {-90, 709, 2}}) { dummy(at[0], y, at[1], at[1] < 720 ? out : in, at[2]); }
            for (int u : new int[]{-136, -70}) { for (int v : new int[]{696, 740}) { bust(u, y, v, u < -100 ? fwd : back, u + v); } }
            for (int v : new int[]{700, 743}) { lamp(-103, y + 15, v, 3); }
        }
        void scrap() {
            int y = -214;
            Block metal = ModBlocks.SMART_RUINED_METAL.get();
            for (int[] h : new int[][]{{-130, 690, 10}, {-106, 692, 9}, {-80, 690, 8}, {-128, 744, 9}, {-76, 742, 9}}) { heap(h[0], h[1], y, h[2], metal, h[0] % 3 == 0 ? Blocks.IRON_BLOCK : ModBlocks.SMART_PIPE.get()); }
            for (int u : new int[]{-118, -104, -90}) { press(u, 736, y, 18, 4); }
            for (int[] at : new int[][]{{-94, 704, 1}, {-116, 706, 0}, {-70, 708, 2}}) { dummy(at[0], y, at[1], out, at[2]); }
            crates(-140, -134, 716, 726, y, 3, 571);
        }
        /** Heads on shelves behind glass, every one of them somebody's. */
        void heads() {
            int y = -145;
            for (int v : new int[]{666, 676, 686, 716, 726}) {
                paint(-188, -164, y, y + 7, v, v + 1, (u, py, pv) -> {
                    int k = py - y, m = Math.floorMod(u, 4);
                    if (k % 3 == 0 || k == 7) { return b(k == 0 ? polished() : ModBlocks.SMART_CRIMSON_PLANKS.get()); }
                    if (m == 0) { return b(pillarBlock()); }
                    return k % 3 == 1 && m == 2 ? head(hero(hash(u, py, pv)), pv == v ? in : out) : k % 3 == 2 && m == 2 ? null : k % 3 == 1 ? hash(u, py, pv) % 5 == 0 ? light() : null : null;
                });
            }
            for (int v : new int[]{668, 680, 720}) { desk(-160, -150, v, y, out); }
            capsule(-157, 730, y, 8, 0, in); capsule(-150, 730, y, 8, 0, in); lamp(-168, y + 19, 701, 5);
        }
        void paint() {
            int y = -162;
            Block[] colours = {Blocks.RED_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.BLACK_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.YELLOW_CONCRETE};
            for (int i = 0; i < 6; i++) {
                int u = -186 + i % 3 * 14, v = i < 3 ? 672 : 716; Block colour = colours[i]; boolean near = i < 3;
                paint(u, u + 9, y - 1, y + 7, v, v + 9, (pu, py, pv) -> {
                    int k = py - y; boolean eu = pu == u || pu == u + 9, shut = pv == (near ? v : v + 9);
                    if (k < 0) { return hash(pu, pv, u) % 3 == 0 ? b(colour) : null; }
                    if (k == 7) { return b(polished()); }
                    return shut ? b(k > 0 && hash(pu / 2, py / 2, u) % 3 == 0 ? colour : bricks()) : eu ? k == 0 ? b(polished()) : glazing : null;
                });
                dummy(u + 4, y, v + 4, near ? out : in, 3); set(u + 2, y, v + (near ? 1 : 8), Blocks.CAULDRON); set(u + 7, y + 6, v + 4, light());
            }
        }
        /** Finished guardians charging in rows. */
        void batteries() {
            int y = -178;
            for (int v : new int[]{668, 680, 714}) {
                for (int u = -186; u <= -152; u += 8) {
                    int cu = u;
                    paint(u - 3, u + 3, y, y + 7, v - 1, v + 2, (pu, py, pv) -> { int a = Math.abs(pu - cu), k = py - y; return k == 0 || k == 7 ? b(k == 7 ? pipe() : polished()) : a == 3 ? pv == v - 1 ? b(pillarBlock()) : null : pv == v - 1 ? (a + k) % 3 == 0 ? light() : metal() : null; });
                    dummy(u, y + 1, v + 1, out, 3);
                }
            }
            box(-190, -148, y + 9, y + 9, 690, 690, pipe()); desk(-184, -156, 728, y, in);
        }
        /** The armour shop: the last line, with its breaker on a stand and the best of its work in front. */
        void armoury() {
            int y = -197;
            box(-174, -164, y - 1, y - 1, 672, 694, bricks()); for (int v = 672; v <= 694; v += 2) { set(-174, y - 1, v, light()); set(-164, y - 1, v, light()); }
            breaker(2, out);
            for (int u : new int[]{-173, -165}) { box(u, u, y, y + 5, 666, 666, pillarBlock()); set(u, y + 6, 666, light()); }
            for (int[] at : HATCHES[2]) { hatch(at, out); }
            for (int u : new int[]{-186, -176, -162, -152}) { press(u, 720, y, 15, 4); }
            for (int u = -188; u <= -150; u += 9) { box(u, u + 1, y, y + 2, 712, 712, fence()); set(u, y + 3, 712, metal()); set(u + 1, y + 3, 712, metal()); }
            belt(-190, -148, 726, 730, y, fwd, 2);
        }
        void cores() {
            int y = -214;
            for (int v : new int[]{668, 678, 688, 716, 726}) {
                for (int u = -186; u <= -152; u += 8) {
                    int cu = u, cv = v;
                    paint(u - 1, u + 1, y, y + 4, v - 1, v + 1, (pu, py, pv) -> { int k = py - y; boolean mid = pu == cu && pv == cv; return k == 0 ? b(polished()) : k == 4 ? slab() : mid ? k == 2 ? hash(cu, cv, 581) % 4 == 0 ? b(ModBlocks.SMART_FRACTURED_STONE.get()) : light() : b(pillarBlock()) : glazing; });
                }
            }
        }
        /** Ready to go: ranks in front of the gate to the next tower. */
        void dispatch() {
            int y = -149;
            for (int v : new int[]{676, 684, 714, 722, 730}) { for (int u : new int[]{-228, -218, -208}) { dummy(u, y, v, back, 3); box(u - 1, u + 1, y - 1, y - 1, v - 3, v + 3, polished()); } }
            crates(-204, -196, 712, 736, y, 5, 591); crates(-204, -197, 672, 690, y, 4, 592); desk(-224, -210, 737, y, in); screen(-232, -204, y + 9, y + 19, 739);
            for (int u : new int[]{-230, -206}) { lamp(u, y + 23, 700, 7); } bust(-236, y, 690, fwd, 9); bust(-236, y, 712, fwd, 10);
        }
        void quality() {
            int y = -162;
            for (int v : new int[]{666, 676, 686, 714, 724}) { desk(-232, -212, v, y, out); if (v != 686) { for (int u : new int[]{-206, -200}) { dummy(u, y, v, fwd, 2 + (u + v) % 2); } } }
        }
        void quarters() {
            int y = -173;
            for (int v : new int[]{666, 676, 712, 722}) {
                for (int u : new int[]{-234, -216}) { for (int i = 0; i < 3; i++) { c.bed(x(u + i * 4, v), y, z(u + i * 4, v), out); set(u + i * 4 + 1, y, v + 1, barrel(Direction.UP)); set(u + i * 4 + 1, y + 1, v + 1, Blocks.LANTERN); } box(u - 1, u + 10, y, y + 3, v + 3, v + 3, ModBlocks.SMART_CRIMSON_PLANKS.get()); }
            }
            for (int u = -230; u <= -206; u += 6) { set(u, y, 690, table()); set(u, y, 688, seat(in)); set(u, y, 692, seat(out)); }
        }
        /** Rank upon rank, switched off. */
        void ranks() {
            int y = -195;
            for (int v : new int[]{672, 680, 688, 712, 720, 728}) { for (int u = -224; u <= -200; u += 6) { dummy(u, y, v, v < 700 ? out : in, hash(u, v, 601) % 9 == 0 ? 2 : 3); } box(-228, -197, y - 1, y - 1, v, v, pipe()); }
            for (int u : new int[]{-232, -212, -198}) { lamp(u, y + 17, 700, 5); } set(-197, y, 692, chest(back));
        }
        void repairs() {
            int y = -213;
            for (int v : new int[]{668, 682, 714}) { for (int u : new int[]{-230, -216, -203}) { box(u - 3, u + 3, y, y, v, v + 2, polished()); box(u - 1, u + 1, y + 1, y + 1, v, v + 2, metal()); set(u, y + 1, v + 1, light()); robot(u, y, v + 6, -1); } }
            set(-238, y, 690, Blocks.ANVIL); set(-238, y, 692, Blocks.SMITHING_TABLE); set(-238, y, 694, barrel(fwd)); set(-238, y, 695, barrel(fwd)); crates(-238, -230, 724, 736, y, 4, 611);
        }
    }
}

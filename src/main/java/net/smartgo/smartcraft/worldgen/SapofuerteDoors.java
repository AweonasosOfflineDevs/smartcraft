package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

/**
 * Alanreyes' piston doors (Piso 3): metal walls that rise out of the floor and shut an opening between two maze
 * corridors, then sink back after a while, so the maze keeps changing under the players' feet. They prefer the
 * openings that would split a group. A door never closes on anybody standing in the opening, and it cannot be broken
 * or blown up. Closed doors are saved with the world and reopen on time even after a restart.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteDoors {
    private SapofuerteDoors() {}

    /** The maze floor (code level) where the doors work: Piso 3. */
    public static final int LEVEL = 2;
    /** At most this many closed doors per complex; one more every PERIOD while players are on the floor. */
    public static final int MAX_CLOSED = 4, PERIOD_MIN = 8 * 20, PERIOD_MAX = 14 * 20;
    /** How long a door stays shut. */
    public static final int SHUT_MIN = 25 * 20, SHUT_MAX = 45 * 20;
    /** Doors close within this many maze cells of a player. */
    public static final int CELL_RADIUS = 3;
    /** Ticks between two rows while rising or sinking (the piston motion). */
    private static final int ROW_TICKS = 2;

    static BlockState material() { return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState(); }

    /** One door: its blocks, bottom row first, and when it opens again (game time). */
    private record Door(long site, List<BlockPos> rows, int width, long reopen) {
        int height() { return rows.size() / width; }
    }

    // ---------------------------------------------------------------- saved state
    private static final class Saved extends SavedData {
        final List<Door> doors = new ArrayList<>();
        final Set<BlockPos> blocks = new HashSet<>();
        void add(Door d) { doors.add(d); blocks.addAll(d.rows()); setDirty(); }
        void remove(Door d) { doors.remove(d); d.rows().forEach(blocks::remove); setDirty(); }
        @Override public CompoundTag save(CompoundTag tag) {
            var list = new ListTag();
            for (var d : doors) {
                var t = new CompoundTag();
                t.putLong("site", d.site()); t.putInt("width", d.width()); t.putLong("reopen", d.reopen());
                t.put("blocks", new LongArrayTag(d.rows().stream().mapToLong(BlockPos::asLong).toArray()));
                list.add(t);
            }
            tag.put("doors", list);
            return tag;
        }
        static Saved load(CompoundTag tag) {
            var s = new Saved();
            for (Tag e : tag.getList("doors", Tag.TAG_COMPOUND)) {
                var t = (CompoundTag) e;
                var rows = Arrays.stream(t.getLongArray("blocks")).mapToObj(BlockPos::of).toList();
                s.add(new Door(t.getLong("site"), rows, Math.max(1, t.getInt("width")), t.getLong("reopen")));
            }
            return s;
        }
    }
    private static Saved saved(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Saved::load, Saved::new, "smartcraft_sapofuerte_doors");
    }

    /** Whether this block is part of a piston door (they are indestructible). */
    public static boolean isDoor(ServerLevel level, BlockPos pos) {
        return level.dimension().equals(SmartDimensionTravel.SMART) && saved(level).blocks.contains(pos);
    }

    // ---------------------------------------------------------------- motion
    /** Rows still to move: +1 rising, -1 sinking; the row index done so far. */
    private static final class Motion { final Door door; final int dir; int row, wait; Motion(Door d, int dir) { door = d; this.dir = dir; } }
    private static final List<Motion> MOVING = new ArrayList<>();
    private static final Map<Long, Integer> TIMERS = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        var saved = saved(level);
        long now = level.getGameTime();
        for (var d : List.copyOf(saved.doors))
            if (now >= d.reopen() && MOVING.stream().noneMatch(m -> m.door == d)) MOVING.add(new Motion(d, -1));
        List<Motion> added = new ArrayList<>();
        MOVING.removeIf(m -> step(level, saved, m, added));
        MOVING.addAll(added);
        if (event.getServer().getTickCount() % 20 == 0) shuffle(level, saved);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART)) {
            MOVING.clear(); TIMERS.clear(); ROOM_CELLS.invalidateAll();
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        MOVING.clear(); TIMERS.clear(); ROOM_CELLS.invalidateAll();
    }

    /** Advances one motion; true when it is over. */
    private static boolean step(ServerLevel level, Saved saved, Motion m, List<Motion> added) {
        if (--m.wait > 0) return false;
        m.wait = ROW_TICKS;
        var d = m.door; int h = d.height(), w = d.width();
        if (h <= 0) { saved.remove(d); return true; }
        if (m.dir > 0) {
            // Rising, bottom row first; stops and sinks back if someone stepped into the opening.
            int row = m.row;
            var box = rowBox(d, row);
            if (!level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
                if (row <= 0) { saved.remove(d); return true; }
                d = shortened(saved, d, row);
                added.add(new Motion(d, -1));
                return true;
            }
            for (int k = 0; k < w; k++) {
                var pos = d.rows().get(row * w + k);
                if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) level.setBlock(pos, material(), Block.UPDATE_ALL);
            }
            effects(level, d, row, true);
            return ++m.row >= h;
        }
        // Sinking, top row first.
        int row = h - 1 - m.row;
        for (int k = 0; k < w; k++) {
            var pos = d.rows().get(row * w + k);
            if (level.isLoaded(pos) && level.getBlockState(pos).is(material().getBlock())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        effects(level, d, row, false);
        if (++m.row >= h) { saved.remove(d); return true; }
        return false;
    }
    /** An interrupted door keeps only its rows already raised; the caller sinks it. */
    private static Door shortened(Saved saved, Door d, int rows) {
        saved.remove(d);
        var kept = new Door(d.site(), List.copyOf(d.rows().subList(0, rows * d.width())), d.width(), 0);
        saved.add(kept);
        return kept;
    }
    private static AABB rowBox(Door d, int row) {
        var a = d.rows().get(row * d.width()); var b = d.rows().get(row * d.width() + d.width() - 1);
        return new AABB(a).minmax(new AABB(b)).inflate(0.05);
    }
    private static void effects(ServerLevel level, Door d, int row, boolean rising) {
        var mid = d.rows().get(row * d.width() + d.width() / 2);
        if (row == 0 || row == d.height() - 1 && !rising) level.playSound(null, mid, rising ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT,
                SoundSource.BLOCKS, 1.0F, 0.6F + level.random.nextFloat() * 0.15F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material()), mid.getX() + 0.5, mid.getY() + 0.5, mid.getZ() + 0.5,
                6, d.width() * 0.25, 0.2, d.width() * 0.25, 0.05);
    }

    // ---------------------------------------------------------------- choosing where
    /**
     * Every few seconds, in each complex with players on Piso 3, one more door shuts near one of them. The maze is
     * Alanreyes': while he creeps up on someone, no door ever shuts on his way to them (a shut one sinks to let him
     * through), and the doors shut faster, round his quarry, cutting them off from everything else.
     */
    private static void shuffle(ServerLevel level, Saved saved) {
        for (var entry : SapofuerteTracker.occupied(level).entrySet()) {
            var site = entry.getValue();
            var onFloor = SapofuerteTracker.playersIn(level, site.key()).stream()
                    .filter(p -> SapofuerteTracker.of(p).map(SapofuerteTracker.Location::level).orElse(-1) == LEVEL && !p.isSpectator()).toList();
            if (onFloor.isEmpty()) { TIMERS.remove(site.key()); continue; }
            var maze = site.layout().mazes().stream().filter(m -> m.level() == LEVEL).findFirst().orElse(null);
            // His hunt: the corridor cells between him and his quarry stay open.
            var alan = net.smartgo.smartcraft.entity.AlanreyesDirector.current(level, site.key(), LEVEL);
            var hunted = alan == null || alan.stalkLevel() != LEVEL ? null : alan.hunted();
            var quarry = hunted == null ? null : onFloor.stream().filter(p -> p.getUUID().equals(hunted)).findFirst().orElse(null);
            Set<Long> path = Set.of();
            if (quarry != null && maze != null) {
                path = path(site, maze, alan.blockPosition(), quarry.blockPosition());
                clearPath(level, saved, site, maze, path);
            }
            int timer = TIMERS.getOrDefault(site.key(), PERIOD_MIN / 2) - 20;
            if (quarry != null) timer = Math.min(timer, HUNT_PERIOD);
            if (timer > 0) { TIMERS.put(site.key(), timer); continue; }
            TIMERS.put(site.key(), quarry != null ? HUNT_PERIOD : PERIOD_MIN + level.random.nextInt(PERIOD_MAX - PERIOD_MIN + 1));
            if (saved.doors.stream().filter(d -> d.site() == site.key()).count() >= MAX_CLOSED) continue;
            close(level, saved, site, quarry != null ? List.of(quarry) : onFloor, path, quarry);
        }
    }
    /** While he hunts, a door shuts this often. */
    private static final int HUNT_PERIOD = 3 * 20;

    private static long edge(int i, int j, boolean east) { return ((long) i << 32 | j & 0xffffffffL) * 2 + (east ? 1 : 0); }
    private static int cell(SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze, BlockPos world) {
        var local = site.local(world);
        int p = maze.pitch(), i = Math.floorDiv(local.getX() - maze.x0(), p), j = Math.floorDiv(local.getZ() - maze.z0(), p);
        return maze.inside(i, j) ? maze.index(i, j) : -1;
    }
    /** Which room (layout id) each maze cell belongs to, or -1: cells of one room are joined inside it. */
    private static final com.google.common.cache.Cache<Long, int[]> ROOM_CELLS = SmartWorldgenCache.bounded(64);
    private static int[] roomCells(SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze) {
        return SmartWorldgenCache.get(ROOM_CELLS, site.key(), () -> {
            int p = maze.pitch(); int[] out = new int[maze.nx() * maze.nz()];
            for (int i = 0; i < maze.nx(); i++) for (int j = 0; j < maze.nz(); j++)
                out[maze.index(i, j)] = site.layout().roomAt(LEVEL, maze.x0() + i * p + p / 2, maze.z0() + j * p + p / 2).map(SmartUndergroundDungeon.Room::id).orElse(-1);
            return out;
        });
    }
    /** The corridor edges (openings) of the shortest way through the maze between two positions; doors ignored. */
    public static Set<Long> path(SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze, BlockPos from, BlockPos to) {
        int start = cell(site, maze, from), goal = cell(site, maze, to);
        if (start < 0 || goal < 0 || start == goal) return Set.of();
        int n = maze.nx(); int[] rooms = roomCells(site, maze);
        int[] parent = new int[maze.nx() * maze.nz()]; Arrays.fill(parent, -2); parent[start] = -1;
        var queue = new ArrayDeque<Integer>(); queue.add(start);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty() && parent[goal] == -2) {
            int c = queue.poll(), i = c % n, j = c / n;
            for (var d : dirs) {
                int ni = i + d[0], nj = j + d[1];
                if (!maze.inside(ni, nj)) continue;
                int nb = maze.index(ni, nj);
                if (parent[nb] != -2) continue;
                if (!maze.open(i, j, d[0], d[1]) && !(rooms[c] >= 0 && rooms[c] == rooms[nb])) continue;
                parent[nb] = c; queue.add(nb);
            }
        }
        if (parent[goal] == -2) return Set.of();
        Set<Long> edges = new HashSet<>();
        for (int c = goal; parent[c] >= 0; c = parent[c]) {
            int a = Math.min(c, parent[c]), b = Math.max(c, parent[c]);
            edges.add(edge(a % n, a / n, b == a + 1));
        }
        return edges;
    }
    /** Shut doors on his way sink now (not those still moving). */
    private static void clearPath(ServerLevel level, Saved saved, SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze, Set<Long> path) {
        if (path.isEmpty()) return;
        int f = site.layout().floor(LEVEL);
        Set<BlockPos> firsts = new HashSet<>();
        for (long e : path) {
            int i = (int) ((e / 2) >> 32), j = (int) (e / 2); boolean east = (e & 1) == 1;
            var rows = opening(site, maze, f, i, j, east ? 1 : 0);
            if (!rows.isEmpty()) firsts.add(rows.get(0));
        }
        long now = level.getGameTime();
        for (var d : List.copyOf(saved.doors)) {
            if (d.site() != site.key() || d.reopen() <= now || !firsts.contains(d.rows().get(0)) || MOVING.stream().anyMatch(m -> m.door == d)) continue;
            saved.remove(d);
            saved.add(new Door(d.site(), d.rows(), d.width(), now));
        }
    }

    /** Shuts one opening near the players (one that splits two of them if there is one). True if a door started rising. */
    public static boolean close(ServerLevel level, SmartUndergroundDungeon.Site site, List<ServerPlayer> players) {
        return close(level, saved(level), site, players, Set.of(), null);
    }
    /**
     * With a quarry (Alanreyes is creeping up on them), the openings right round the quarry go first, so they are cut
     * off from the rest; the openings on his way ({@code avoid}) never shut.
     */
    private static boolean close(ServerLevel level, Saved saved, SmartUndergroundDungeon.Site site, List<ServerPlayer> players,
                                 Set<Long> avoid, @javax.annotation.Nullable ServerPlayer quarry) {
        var maze = site.layout().mazes().stream().filter(m -> m.level() == LEVEL).findFirst().orElse(null);
        if (maze == null || players.isEmpty()) return false;
        int p = maze.pitch(), f = site.layout().floor(LEVEL);
        List<List<BlockPos>> splitting = new ArrayList<>(), near = new ArrayList<>(), around = new ArrayList<>();
        int quarryCell = quarry == null ? -1 : cell(site, maze, quarry.blockPosition());
        Set<Long> seenEdges = new HashSet<>();
        for (var player : players) {
            var local = site.local(player.blockPosition());
            int pi = Math.floorDiv(local.getX() - maze.x0(), p), pj = Math.floorDiv(local.getZ() - maze.z0(), p);
            for (int i = pi - CELL_RADIUS; i <= pi + CELL_RADIUS; i++) for (int j = pj - CELL_RADIUS; j <= pj + CELL_RADIUS; j++)
                for (int[] dir : new int[][] {{1, 0}, {0, 1}}) {
                    if (!maze.open(i, j, dir[0], dir[1]) || !seenEdges.add(edge(i, j, dir[0] == 1)) || avoid.contains(edge(i, j, dir[0] == 1))) continue;
                    if (room(site, maze, i, j) || room(site, maze, i + dir[0], j + dir[1])) continue;
                    var rows = opening(site, maze, f, i, j, dir[0]);
                    if (rows == null || rows.stream().anyMatch(saved.blocks::contains)) continue;
                    if (rows.stream().anyMatch(b -> !level.isLoaded(b) || !level.getBlockState(b).isAir())) continue;
                    boolean touches = quarryCell >= 0 && (maze.index(i, j) == quarryCell
                            || maze.inside(i + dir[0], j + dir[1]) && maze.index(i + dir[0], j + dir[1]) == quarryCell);
                    (touches ? around : splits(rows.get(rows.size() / 2), dir[0], site, players) ? splitting : near).add(rows);
                }
        }
        var pool = !around.isEmpty() ? around : splitting.isEmpty() ? near : splitting;
        if (pool.isEmpty()) return false;
        var rows = pool.get(level.random.nextInt(pool.size()));
        int width = p - 1;
        var door = new Door(site.key(), rows, width, level.getGameTime() + SHUT_MIN + level.random.nextInt(SHUT_MAX - SHUT_MIN + 1));
        // Nobody may be standing in it.
        var box = new AABB(rows.get(0)).minmax(new AABB(rows.get(rows.size() - 1))).inflate(0.05);
        if (!level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator()).isEmpty()) return false;
        saved.add(door);
        MOVING.add(new Motion(door, 1));
        return true;
    }
    private static boolean room(SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze, int i, int j) {
        int p = maze.pitch();
        return site.layout().roomAt(LEVEL, maze.x0() + i * p + p / 2, maze.z0() + j * p + p / 2).isPresent();
    }
    /** The opening on the wall line east (dx=1) or south of cell (i,j): rows bottom-up, in world coordinates. */
    private static List<BlockPos> opening(SmartUndergroundDungeon.Site site, SmartUndergroundDungeon.Maze maze, int f, int i, int j, int dx) {
        int p = maze.pitch();
        List<BlockPos> rows = new ArrayList<>();
        for (int y = f + 1; y < f + SmartUndergroundDungeon.MAZE_HEIGHT; y++)
            for (int k = 1; k < p; k++) {
                int x = dx == 1 ? maze.x0() + (i + 1) * p : maze.x0() + i * p + k;
                int z = dx == 1 ? maze.z0() + j * p + k : maze.z0() + (j + 1) * p;
                rows.add(site.world(new BlockPos(x, y, z)));
            }
        return rows;
    }
    /** Whether two players stand close to this opening on opposite sides of it. */
    private static boolean splits(BlockPos middle, int dx, SmartUndergroundDungeon.Site site, List<ServerPlayer> players) {
        var m = site.local(middle);
        boolean before = false, after = false;
        for (var player : players) {
            var l = site.local(player.blockPosition());
            double along = dx == 1 ? l.getX() - m.getX() : l.getZ() - m.getZ();
            double across = dx == 1 ? l.getZ() - m.getZ() : l.getX() - m.getX();
            if (Math.abs(across) > 4 || Math.abs(along) > 6 || along == 0) continue;
            if (along < 0) before = true; else after = true;
        }
        return before && after;
    }
}

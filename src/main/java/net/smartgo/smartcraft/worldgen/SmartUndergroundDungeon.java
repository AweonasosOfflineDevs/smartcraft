package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.entity.ModEntities;

/**
 * La Sapofuerte: the dungeon under the small towers of the fractured lands. Five fixed floors:
 * <ol start="0">
 *   <li>Las Ruinas: calm, softly lit ruins of the Sapogang with lore signs, a lever puzzle, a rune bridge puzzle and
 *       a hidden vault; ends at a well with no way back up.</li>
 *   <li>1-3: large maze floors (141 x 141) of corridors with decorated rooms; darker and tighter each floor.
 *       Each floor is entered by falling into a pool of Smart water and left by the next well.</li>
 *   <li>4: the throne floor of Alanreyes: a maze around a sunken throne hall with a gallery. Behind the throne a
 *       ladder climbs to a sealed room of the Ruins whose iron door only opens from inside (the way out).</li>
 * </ol>
 * The layout is immutable and seeded; geometry is evaluated only inside the requested chunk.
 */
public final class SmartUndergroundDungeon {
    public static final int LEVELS = 5, LEVEL_SPACING = 10, THRONE_LEVEL = 4, THRONE_SINK = 6, MAZE_HEIGHT = 4;
    /** Piso 4 (code level 3) traps: share of corridor cells with silk snares and with ember tiles; none this close to the arrival and well rooms. */
    public static final int P4_TRAPS_LEVEL = 3, P4_TRAP_CLEARANCE = 8;
    public static final float P4_SNARE_CELLS = 0.09F, P4_EMBER_CELLS = 0.07F;
    public static final int MAZE_MIN_X = -70, MAZE_MIN_Z = -48, MAZE_SPAN = 141;
    /** No block of the complex is farther than this (on either horizontal axis) from the entrance. */
    public static final int RADIUS = 92;
    /** Local x/z of the one-way exit ladder (throne floor up to the Ruins). */
    public static final int EXIT_X = -18, EXIT_Z = 16;
    /** Local x of the Ruins vestibule wall where the way out ends: a metal wall until Alanreyes is first defeated. */
    public static final int EXIT_WALL_X = -9;
    public static final int RUINS_WELL_X = -44, RUINS_WELL_Z = 55;
    /** Room styles. */
    public static final int BARRACKS = 0, STORES = 1, TOMBS = 2, LIBRARY = 3, PRISON = 4, MONUMENT = 5, GARDEN = 6,
            CRYSTALS = 7, MACHINES = 8, FOUNTAIN = 9, BANQUET = 10, ARRIVAL = 11, WELL = 12, THRONE = 13, EXIT = 14, HALL = 15,
            GALLERY = 16, LEVERS = 17, BRIDGE = 18, VAULT = 19, DRY_WELL = 20;

    /**
     * Puzzle door of the Ruins (local coordinates, Ruins floor at y=-1). The iron door sits in a wall running along z;
     * its lever hangs on the same wall two blocks up, and a redstone groove hidden behind a cornice, one block above the
     * lintel, carries the lever's signal to the door. Decoy levers are wired to nothing.
     */
    public record Gate(BlockPos door, BlockPos lever, Direction inward, List<BlockPos> decoys) {}
    public static final List<Gate> RUINS_GATES = List.of(
            // Sala de las Palancas -> Puente de las Runas: only the Dictator's lever works.
            new Gate(new BlockPos(-8, 0, 55), new BlockPos(-7, 2, 52), Direction.EAST, List.of(new BlockPos(-7, 2, 57), new BlockPos(-7, 2, 59))),
            // Sala de las Palancas -> Tesoro de Mitrox: a lever hidden behind crimson leaves.
            new Gate(new BlockPos(8, 0, 55), new BlockPos(7, 2, 51), Direction.WEST, List.of()));
    /** A sign of the Ruins; its text is written when the block entity is created. */
    public record Plaque(BlockPos local, BlockState state, DyeColor color, List<String> lines) {}
    public static final List<Plaque> RUINS_PLAQUES = List.of(
            // Vestíbulo
            standing(-3, 0, 11, 8, DyeColor.LIME, "Bienvenido a", "la SAPOFUERTE", "Ruinas de la", "Sapogang"),
            wallSign(8, 1, 13, Direction.WEST, DyeColor.LIME, "-> GALERÍA DE", "LA HISTORIA", "", ""),
            wallSign(-8, 1, 18, Direction.EAST, DyeColor.RED, "MURALLA", "SELLADA", "Cae cuando cae", "ALANREYES"),
            // Galería de la Historia: north wall west to east, then south wall east to west.
            wallSign(18, 1, 11, Direction.SOUTH, DyeColor.LIME, "LA SAPOGANG", "Reino nacido", "del lodo y", "la sombra."),
            wallSign(22, 1, 11, Direction.SOUTH, DyeColor.LIME, "Su amo fue", "MITROX,", "el Dictador.", "Nadie lo votó."),
            wallSign(26, 1, 11, Direction.SOUTH, DyeColor.LIME, "Su rival:", "la AWEONASO", "GANG, reino", "de los libres."),
            wallSign(30, 1, 11, Direction.SOUTH, DyeColor.LIME, "Hubo guerras.", "Muchas", "guerras.", "Sin final."),
            wallSign(30, 1, 21, Direction.NORTH, DyeColor.LIME, "En cada guerra", "cayeron miles:", "usuarios", "BANEADOS."),
            wallSign(26, 1, 21, Direction.NORTH, DyeColor.LIME, "El reino se", "pudrió desde", "dentro, sapo", "a sapo."),
            wallSign(22, 1, 21, Direction.NORTH, DyeColor.LIME, "Hoy la", "Sapogang casi", "desapareció.", "Solo ruinas."),
            wallSign(18, 1, 21, Direction.NORTH, DyeColor.LIME, "Pero abajo,", "en lo hondo,", "algo sigue", "despierto..."),
            wallSign(30, 0, 16, Direction.WEST, DyeColor.YELLOW, "Estatua de", "MITROX", "Dictador de la", "Sapogang"),
            wallSign(35, 1, 16, Direction.WEST, DyeColor.WHITE, "MURO DE LOS", "BANEADOS", "Que el ban les", "sea leve."),
            // Patio del Árbol
            standing(2, 0, 32, 8, DyeColor.LIME, "Este árbol", "vio nacer a", "la Sapogang.", "Y morir."),
            // Sala de las Palancas
            standing(-3, 0, 50, 8, DyeColor.YELLOW, "Solo obedece", "a quien manda", "en la", "Sapogang."),
            wallSign(-7, 1, 52, Direction.EAST, DyeColor.YELLOW, "MITROX", "el Dictador", "", ""),
            wallSign(-7, 1, 57, Direction.EAST, DyeColor.YELLOW, "LA AWEONASO", "GANG", "", ""),
            wallSign(-7, 1, 59, Direction.EAST, DyeColor.YELLOW, "EL PUEBLO", "SAPO", "", ""),
            // Tesoro de Mitrox
            wallSign(19, 1, 55, Direction.WEST, DyeColor.YELLOW, "TESORO DE", "MITROX", "No es tuyo.", "Llévatelo."),
            // Puente de las Runas
            standing(-16, 2, 52, 12, DyeColor.LIME, "PUENTE DE", "LAS RUNAS", "Pisa solo lo", "que brilla."),
            standing(-16, 2, 58, 12, DyeColor.LIME, "Quien cae,", "vuelve a", "empezar.", ""),
            // Sala del Pozo
            standing(-39, 0, 57, 12, DyeColor.RED, "No hay vuelta", "atrás.", "Abajo reina", "ALANREYES."));
    /** Lecterns of the Ruins holding the chronicle of the Sapogang. */
    public static final List<BlockPos> RUINS_LECTERNS = List.of(new BlockPos(19, 0, 16));
    private static final List<String> CHRONICLE = List.of(
            "CRÓNICA DE LA SAPOGANG\n\nHubo una vez un reino de lodo y sombra: la Sapogang. Su amo fue MITROX, el Dictador, y nadie se atrevía a llevarle la contraria.",
            "Al otro lado vivía la Aweonaso Gang, el reino de los libres. Los dos reinos nunca se soportaron, y la rivalidad acabó en guerra.",
            "Hubo muchas guerras. En cada una cayeron miles, y usuarios enteros fueron BANEADOS. Sus nombres se borraron para siempre.",
            "El reino se pudrió desde dentro, sapo a sapo. Hoy la Sapogang casi ha desaparecido. Solo quedan estas ruinas... y lo que duerme debajo.",
            "Dicen que en lo más hondo de la Sapofuerte aún reina ALANREYES, y que acompaña en silencio a quien se atreve a bajar.",
            "Notas de un guardia:\n\n- Las palancas solo obedecen al Dictador.\n- En el puente, pisa solo lo que brilla.\n- Mitrox guardaba algo tras las hojas carmesí.");
    /** The written book placed on the lecterns of the Ruins. */
    public static ItemStack chronicle() {
        var book = new ItemStack(Items.WRITTEN_BOOK);
        var tag = book.getOrCreateTag();
        tag.putString("title", "Crónica de la Sapogang");
        tag.putString("author", "Un sapo arrepentido");
        tag.putBoolean("resolved", true);
        var pages = new ListTag();
        for (String page : CHRONICLE) pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page))));
        tag.put("pages", pages);
        return book;
    }
    private static Plaque wallSign(int x, int y, int z, Direction facing, DyeColor color, String... lines) {
        return new Plaque(new BlockPos(x, y, z), Blocks.CRIMSON_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing), color, List.of(lines));
    }
    private static Plaque standing(int x, int y, int z, int rotation, DyeColor color, String... lines) {
        return new Plaque(new BlockPos(x, y, z), Blocks.CRIMSON_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation), color, List.of(lines));
    }

    public record Room(int level, int id, int x, int z, int width, int length, int height, int style, int descent, boolean deep) {
        public int floor() { return floorOf(level, descent, deep); }
        public boolean contains(int px, int pz) { return Math.abs(px - x) <= width / 2 && Math.abs(pz - z) <= length / 2; }
    }
    /** Straight tunnel between rooms of the Ruins. */
    public record Corridor(int level, int x1, int z1, int x2, int z2, int width, int height) {}
    /** Opening in a maze room's wall: the columns x1..x2, z1..z2 on the wall line, three blocks high. */
    public record Door(int level, int room, int x1, int z1, int x2, int z2) {}
    /** Grid maze of one floor. A cell spans pitch blocks; wall lines sit on multiples of the pitch. */
    public record Maze(int level, int x0, int z0, int pitch, int nx, int nz, BitSet east, BitSet south, BitSet solid) {
        public int index(int i, int j) { return j * nx + i; }
        public boolean inside(int i, int j) { return i >= 0 && j >= 0 && i < nx && j < nz; }
        /** Whether the edge from cell (i,j) towards (i+di, j+dj) is open. */
        public boolean open(int i, int j, int di, int dj) {
            if (!inside(i, j) || !inside(i + di, j + dj)) { return false; }
            if (di == 1) { return east.get(index(i, j)); }
            if (di == -1) { return east.get(index(i - 1, j)); }
            if (dj == 1) { return south.get(index(i, j)); }
            return south.get(index(i, j - 1));
        }
        public int exits(int i, int j) {
            return (open(i, j, 1, 0) ? 1 : 0) + (open(i, j, -1, 0) ? 1 : 0) + (open(i, j, 0, 1) ? 1 : 0) + (open(i, j, 0, -1) ? 1 : 0);
        }
    }
    /** A hole in the floor of {@code level}, falling into a Smart water pool on the floor below. */
    public record Well(int level, int x, int z) {}
    public record Treasure(BlockPos local, ResourceLocation table) {}
    public record Encounter(BlockPos local, EntityType<?> type, int count) {}
    /**
     * {@code deep}: the Sapofuertes made since Piso 3 has its traps (see {@link SapofuerteTraps}) have Pisos 4 and 5
     * {@link #DEEP_DROP} blocks lower, so the Darkgocum pits and the horde arena fit under Piso 3. Older ones keep the
     * old depths ({@link SapofuerteVersions} decides which is which).
     */
    public record Layout(long seed, int levels, int descent, List<Room> rooms, List<Corridor> corridors, List<Door> doors,
                         List<Maze> mazes, List<Well> wells, List<Treasure> treasures, List<Encounter> encounters, boolean deep, boolean renewed) {
        public int floor(int level) { return floorOf(level, descent, deep); }
        public Optional<Room> roomAt(int level, int x, int z) {
            return rooms.stream().filter(r -> r.level() == level && r.contains(x, z)).findFirst();
        }
        public Optional<Room> throne() { return rooms.stream().filter(r -> r.style() == THRONE).findFirst(); }
    }
    public record Site(BlockPos bottom, Rotation rotation, Layout layout) {
        public BlockPos world(BlockPos local) { return local.rotate(rotation).offset(bottom); }
        public BlockPos entranceFeet() { return world(new BlockPos(2, 31, 0)); }
        /** Inverse of {@link #world}: the local position of a world position. */
        public BlockPos local(BlockPos world) {
            return world.subtract(bottom).rotate(Rotation.values()[(4 - rotation.ordinal()) % 4]);
        }
        /** Stable identity of the complex (its stair bottom). */
        public long key() { return bottom.asLong(); }
    }
    /** Floors as the players count them: Piso 1 = Las Ruinas (level 0) ... Piso 5 = el trono (level 4). */
    public static int piso(int level) { return level + 1; }
    /**
     * The level a world position belongs to, or -1 outside the complex. Between two floors (a well shaft, the exit
     * ladder) the position counts as the floor below. The tower above the Ruins is not part of any floor.
     */
    public static int levelAt(Site site, BlockPos world) {
        var p = site.local(world);
        if (SapofuerteCocoonChamber.containsLocal(site.layout(), p)) return SapofuerteCocoonChamber.LEVEL;
        // The pits and the horde arena under Piso 3 belong to Piso 3.
        if (SapofuerteTraps.containsLocal(site.layout(), p)) return SapofuerteTraps.LEVEL;
        if (p.getX() < MAZE_MIN_X - 1 || p.getX() > MAZE_MIN_X + MAZE_SPAN + 1
                || p.getZ() < MAZE_MIN_Z - 1 || p.getZ() > MAZE_MIN_Z + MAZE_SPAN + 1) return -1;
        var layout = site.layout();
        if (p.getY() > layout.floor(0) + 10 || p.getY() < throneFloor(layout) - 1) return -1;
        for (int level = 0; level < LEVELS; level++) {
            int bottom = layout.floor(level) - (level == THRONE_LEVEL ? THRONE_SINK : 0);
            if (p.getY() >= bottom) return level;
        }
        return THRONE_LEVEL;
    }
    /** Floor level relative to the bottom of the tower stair; the extra descent only lowers the floors under the Ruins. */
    public static int floorOf(int level, int descent) { return floorOf(level, descent, false); }
    public static int floorOf(int level, int descent, boolean deep) {
        return -1 - level * LEVEL_SPACING - (level > 0 ? descent : 0) - (deep && level > SapofuerteTraps.LEVEL ? DEEP_DROP : 0);
    }
    /** How much lower Pisos 4 and 5 are in the Sapofuertes with traps. */
    public static final int DEEP_DROP = 14;
    public static int throneFloor(Layout layout) { return layout.floor(THRONE_LEVEL) - THRONE_SINK; }

    private static final com.google.common.cache.Cache<Long, Layout> LAYOUTS = SmartWorldgenCache.bounded(24);
    private static final com.google.common.cache.Cache<Long, Layout> RENEWED_LAYOUTS = SmartWorldgenCache.bounded(24);
    private record MazeKey(long seed, int id, int level, int width, int length) {}
    private static final com.google.common.cache.Cache<MazeKey, Set<BlockPos>> BOOK_MAZES = SmartWorldgenCache.bounded(128);
    public static Layout layout(long seed) { return SmartWorldgenCache.get(LAYOUTS, seed, () -> create(seed, false)); }
    /** {@code renewed}: the second plan (more halls on Piso 4, the new throne hall), see SapofuerteVersions.renewed. */
    public static Layout layout(long seed, boolean renewed) { return renewed ? SmartWorldgenCache.get(RENEWED_LAYOUTS, seed, () -> create(seed, true)) : layout(seed); }

    /** Seeded depth-first maze with two-wide aisles, turns, branches and a few loops. */
    public static Set<BlockPos> libraryWalls(Layout layout, Room room) {
        var key = new MazeKey(layout.seed(), room.id(), room.level(), room.width(), room.length());
        return SmartWorldgenCache.get(BOOK_MAZES, key, () -> {
            int nx = (room.width() - 5) / 3, nz = (room.length() - 5) / 3, w = nx * 3 + 1, d = nz * 3 + 1;
            boolean[][] wall = new boolean[w][d];
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) wall[x][z] = x % 3 == 0 || z % 3 == 0;
            var random = RandomSource.create(layout.seed() ^ room.id() * 73428767L ^ room.level() * 912931L ^ 0x424f4f4b4d415a45L);
            boolean[] seen = new boolean[nx * nz]; var stack = new ArrayDeque<Integer>();
            stack.push(random.nextInt(nx * nz)); seen[stack.peek()] = true;
            while (!stack.isEmpty()) {
                int cell = stack.peek(), x = cell % nx, z = cell / nx; List<Integer> choices = new ArrayList<>(4);
                if (x > 0 && !seen[cell - 1]) choices.add(cell - 1);
                if (x + 1 < nx && !seen[cell + 1]) choices.add(cell + 1);
                if (z > 0 && !seen[cell - nx]) choices.add(cell - nx);
                if (z + 1 < nz && !seen[cell + nx]) choices.add(cell + nx);
                if (choices.isEmpty()) { stack.pop(); continue; }
                int next = choices.get(random.nextInt(choices.size())), xx = next % nx, zz = next / nx;
                if (x != xx) for (int k = 1; k <= 2; k++) wall[Math.max(x, xx) * 3][z * 3 + k] = false;
                else for (int k = 1; k <= 2; k++) wall[x * 3 + k][Math.max(z, zz) * 3] = false;
                seen[next] = true; stack.push(next);
            }
            // Four irregular perimeter entrances connect the interior maze with the outer aisle.
            for (int side = 0; side < 4; side++) {
                int slot = random.nextInt(side < 2 ? nz : nx) * 3;
                for (int k = 1; k <= 2; k++) if (side < 2) wall[side == 0 ? 0 : w - 1][slot + k] = false;
                else wall[slot + k][side == 2 ? 0 : d - 1] = false;
            }
            Set<BlockPos> result = new HashSet<>();
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) if (wall[x][z]) result.add(new BlockPos(x - w / 2, 0, z - d / 2));
            return Set.copyOf(result);
        });
    }

    // ================================================================== layout
    private static Layout create(long seed, boolean renewed) {
        var builder = new Builder(seed, RandomSource.create(seed ^ 0x5341504f46554eL), renewed);
        builder.ruins();
        int[][] corners = {{-56, -34}, {56, -34}, {56, 78}, {-56, 78}}; // NW, NE, SE, SW
        int[] arrival = {RUINS_WELL_X, RUINS_WELL_Z};
        // Piso 2: the well hides anywhere far from the landing pool, not in a predictable corner.
        arrival = builder.mazeFloor(1, arrival, builder.farTarget(arrival, corners));
        int second = farthestCorner(corners, arrival), third = second ^ 1; // NW<->NE, SE<->SW
        arrival = builder.mazeFloor(2, arrival, corners[second]);
        arrival = builder.mazeFloor(3, arrival, corners[third]);
        builder.mazeFloor(THRONE_LEVEL, arrival, null);
        return builder.build();
    }

    static int farthestCorner(int[][] corners, int[] from) {
        int best = 0; long bestDistance = -1;
        for (int k = 0; k < corners.length; k++) {
            long dx = corners[k][0] - from[0], dz = corners[k][1] - from[1], d = dx * dx + dz * dz;
            if (d > bestDistance) { bestDistance = d; best = k; }
        }
        return best;
    }

    private static final class Builder {
        /** A well spot at least 85 blocks from the landing, clear of the exit shaft and the maze border. */
        int[] farTarget(int[] from, int[][] corners) {
            int lo = MAZE_MIN_X + 14, span = MAZE_SPAN - 28;
            for (int attempt = 0; attempt < 400; attempt++) {
                int x = lo + random.nextInt(span), z = MAZE_MIN_Z + 14 + random.nextInt(span);
                long dx = x - from[0], dz = z - from[1];
                if (dx * dx + dz * dz < 85L * 85L) continue;
                if (Math.max(Math.abs(x - EXIT_X), Math.abs(z - EXIT_Z)) < 30) continue;
                return new int[] {x, z};
            }
            return corners[farthestCorner(corners, from)];
        }
        final long seed; final RandomSource random; final boolean renewed;
        final List<Room> rooms = new ArrayList<>(); final List<Corridor> corridors = new ArrayList<>();
        final List<Door> doors = new ArrayList<>(); final List<Maze> mazes = new ArrayList<>();
        final List<Well> wells = new ArrayList<>(); final List<Treasure> treasures = new ArrayList<>();
        final List<Encounter> encounters = new ArrayList<>();
        Builder(long seed, RandomSource random, boolean renewed) { this.seed = seed; this.random = random; this.renewed = renewed; }
        Layout build() {
            extraChests();
            return new Layout(seed, LEVELS, 0, List.copyOf(rooms), List.copyOf(corridors), List.copyOf(doors),
                    List.copyOf(mazes), List.copyOf(wells), List.copyOf(treasures), List.copyOf(encounters), false, renewed);
        }
        Room room(int level, int style, int x, int z, int width, int length, int height) {
            var room = new Room(level, rooms.size(), x, z, width, length, height, style, 0, false); rooms.add(room); return room;
        }

        /**
         * Las Ruinas: a fixed, calm floor at the bottom of the tower stair. Vestíbulo -> Galería de la Historia (lore),
         * Patio del Árbol with its side rooms, Sala de las Palancas (lever puzzle, hidden vault), Puente de las Runas
         * (path puzzle over a pool) and the Sala del Pozo. The way out from the throne ends in the sealed room.
         */
        void ruins() {
            room(0, HALL, 0, 16, 19, 15, 7);
            room(0, EXIT, EXIT_X, EXIT_Z, 9, 9, 6);
            room(0, GALLERY, 25, 16, 23, 13, 7);
            room(0, GARDEN, 0, 36, 23, 19, 9);
            var stores = room(0, STORES, -19, 36, 9, 11, 6);
            var tombs = room(0, TOMBS, 19, 36, 9, 11, 6);
            room(0, LEVERS, 0, 55, 17, 15, 8);
            room(0, VAULT, 16, 55, 9, 9, 6);
            room(0, BRIDGE, -23, 55, 21, 17, 8);
            room(0, WELL, RUINS_WELL_X, RUINS_WELL_Z, 13, 13, 7);
            corridors.add(new Corridor(0, 0, 5, 0, 9, 3, 4));
            corridors.add(new Corridor(0, -14, EXIT_Z, -9, EXIT_Z, 1, 3));
            corridors.add(new Corridor(0, 9, 16, 14, 16, 3, 4));
            corridors.add(new Corridor(0, 0, 23, 0, 27, 3, 4));
            corridors.add(new Corridor(0, -15, 36, -11, 36, 1, 3));
            corridors.add(new Corridor(0, 11, 36, 15, 36, 1, 3));
            corridors.add(new Corridor(0, 0, 45, 0, 48, 3, 4));
            corridors.add(new Corridor(0, -13, 55, -8, 55, 1, 3));
            corridors.add(new Corridor(0, 8, 55, 12, 55, 1, 3));
            corridors.add(new Corridor(0, -38, 55, -33, 55, 3, 4));
            wells.add(new Well(0, RUINS_WELL_X, RUINS_WELL_Z));
            treasures.add(new Treasure(new BlockPos(8, floorOf(0, 0) + 1, 39), SapofuerteLoot.common(0)));
            chest(stores, SapofuerteLoot.common(0));
            chest(tombs, SapofuerteLoot.treasure(0));
            treasures.add(new Treasure(new BlockPos(19, floorOf(0, 0) + 1, 53), SapofuerteLoot.treasure(0)));
            treasures.add(new Treasure(new BlockPos(19, floorOf(0, 0) + 1, 57), SapofuerteLoot.common(0)));
            spawner(tombs, ModEntities.SMART_ZOMBIE.get(), 1);
        }

        /** Builds one maze floor and returns the well point (centre of its well room) for the next floor. */
        int[] mazeFloor(int level, int[] arrival, int[] target) {
            int p = level == 3 ? 3 : 4, n = (MAZE_SPAN - 1) / p, x0 = MAZE_MIN_X, z0 = MAZE_MIN_Z;
            int[] owner = new int[n * n]; Arrays.fill(owner, -1);
            BitSet solid = new BitSet(n * n);
            // The exit ladder crosses every maze floor inside solid masonry.
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                int ax = x0 + i * p, az = z0 + j * p;
                if (ax <= EXIT_X + 2 && ax + p >= EXIT_X - 2 && az <= EXIT_Z + 2 && az + p >= EXIT_Z - 2) solid.set(j * n + i);
            }
            List<Room> floorRooms = new ArrayList<>(); List<int[]> cells = new ArrayList<>(); List<Integer> maxDoors = new ArrayList<>();
            int small = cells(13, p);
            // Arrival room around the pool, directly under the previous well; wide enough to walk round the pool
            // even when the well does not fall on this grid's centre.
            int landing = cells(p == 3 ? 19 : 13, p);
            int ai = clamp(Math.floorDiv(arrival[0] - x0, p) - landing / 2, 1, n - landing - 1);
            int aj = clamp(Math.floorDiv(arrival[1] - z0, p) - landing / 2, 1, n - landing - 1);
            if (place(level, ARRIVAL, ai, aj, landing, landing, 8, p, x0, z0, n, owner, floorRooms, cells) == null)
                throw new IllegalStateException("Arrival room must fit under its well");
            maxDoors.add(2);
            int[] next = null;
            boolean[] gate = null; int gateRoom = -1;
            if (target == null) {
                if (p != 4) { throw new IllegalStateException("The throne hall is laid out on a four-block grid"); }
                // Sunken throne hall: x -14..26, z -4..36, next to the exit ladder.
                place(level, THRONE, (-14 - x0) / p, (-4 - z0) / p, 10, 10, 8, p, x0, z0, n, owner, floorRooms, cells); maxDoors.add(2);
                // Renewed Sapofuertes: the hall is entered only from the east, at the head of the grand stair, so
                // whoever comes in looks straight across at the throne (and at the king waiting before it).
                if (renewed) {
                    int throne = floorRooms.size() - 1; var hall = floorRooms.get(throne);
                    gate = new boolean[n * n]; gateRoom = throne;
                    for (int c = 0; c < n * n; c++) {
                        int i = c % n, j = c / n, az = z0 + j * p;
                        if (owner[c] == throne && i + 1 < n && owner[c + 1] != throne && az + 1 <= hall.z() + 2 && az + p - 1 >= hall.z() - 2) gate[c] = true;
                    }
                }
            } else {
                int wi = clamp(Math.floorDiv(target[0] - x0, p) - small / 2, 1, n - small - 1);
                int wj = clamp(Math.floorDiv(target[1] - z0, p) - small / 2, 1, n - small - 1);
                var well = place(level, WELL, wi, wj, small, small, 7, p, x0, z0, n, owner, floorRooms, cells);
                if (well == null) { throw new IllegalStateException("Well room must fit at its corner"); }
                // On Piso 2 the real well is a single dead end.
                maxDoors.add(level == 1 ? 1 : 1 + random.nextInt(2));
                wells.add(new Well(level, well.x(), well.z()));
                next = new int[] {well.x(), well.z()};
            }
            // Themed rooms; each floor draws from its own pool, cycling for variety.
            int[] pool = switch (level) {
                // Piso 2 is crowded with look-alike halls, so whoever crosses it keeps wondering whether they were here before.
                case 1 -> new int[] {BANQUET, GARDEN, LIBRARY, FOUNTAIN, BARRACKS, DRY_WELL, MACHINES, STORES, CRYSTALS, GARDEN,
                        DRY_WELL, BANQUET, BARRACKS, STORES, CRYSTALS, FOUNTAIN, MACHINES, BARRACKS, STORES, GARDEN, CRYSTALS,
                        BANQUET, STORES, BARRACKS, CRYSTALS, DRY_WELL};
                case 2 -> new int[] {STORES, LIBRARY, CRYSTALS, BANQUET, TOMBS, MACHINES, FOUNTAIN, STORES, LIBRARY, TOMBS, CRYSTALS, STORES};
                // The hunting floor; renewed Sapofuertes (asked for on 2026-12-20) get twice the halls to hide and be hunted in.
                case 3 -> renewed ? new int[] {PRISON, TOMBS, LIBRARY, PRISON, MACHINES, GARDEN, CRYSTALS, TOMBS, PRISON, BARRACKS,
                        STORES, FOUNTAIN, TOMBS, CRYSTALS, PRISON, MACHINES, BANQUET, STORES}
                        : new int[] {PRISON, TOMBS, LIBRARY, PRISON, MACHINES, GARDEN, CRYSTALS, TOMBS, PRISON};
                default -> new int[] {TOMBS, CRYSTALS, MONUMENT, PRISON, TOMBS, CRYSTALS};
            };
            int offset = random.nextInt(pool.length);
            for (int k = 0; k < pool.length; k++) {
                int style = pool[(k + offset) % pool.length];
                int[] size = size(style);
                int cw = cells(size[0], p), cl = cells(size[1], p);
                if (random.nextBoolean() && style != BANQUET) { int t = cw; cw = cl; cl = t; }
                int height = style == LIBRARY || style == PRISON || style == GARDEN || style == FOUNTAIN || cw * p >= 24 ? 8 : 7;
                Room placed = null;
                for (int attempt = 0; attempt < 300 && placed == null; attempt++)
                    placed = place(level, style, 1 + random.nextInt(n - cw - 1), 1 + random.nextInt(n - cl - 1), cw, cl, height,
                            p, x0, z0, n, owner, floorRooms, cells);
                // Piso 2: every hall is a crossroads with 3-4 exits, so the maze folds into loops and people walk in circles.
                if (placed != null) maxDoors.add(level == 1 ? 3 + random.nextInt(2) : 2 + random.nextInt(2));
            }
            // Depth-first maze in which each room is one node with a limited number of doors.
            BitSet east = new BitSet(n * n), south = new BitSet(n * n);
            boolean[] seen = new boolean[n * n]; int[] doorCount = new int[floorRooms.size()];
            Deque<Integer> stack = new ArrayDeque<>();
            enter(0, cells, n, seen, stack);
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            while (!stack.isEmpty()) {
                int c = stack.peek(), i = c % n, j = c / n;
                List<Integer> options = new ArrayList<>(4);
                for (int d = 0; d < 4; d++) {
                    int ni = i + dirs[d][0], nj = j + dirs[d][1];
                    if (ni < 0 || nj < 0 || ni >= n || nj >= n) continue;
                    int nb = nj * n + ni;
                    if (seen[nb] || solid.get(nb)) continue;
                    if (owner[c] >= 0 && (owner[nb] >= 0 || doorCount[owner[c]] >= maxDoors.get(owner[c]))) continue;
                    if (owner[nb] >= 0 && doorCount[owner[nb]] >= maxDoors.get(owner[nb])) continue;
                    if (!gateOk(gate, gateRoom, owner, c, nb)) continue;
                    options.add(d);
                }
                if (options.isEmpty()) { stack.pop(); continue; }
                int d = options.get(random.nextInt(options.size())), nb = (j + dirs[d][1]) * n + i + dirs[d][0];
                openEdge(east, south, n, c, nb);
                if (owner[c] >= 0) doorCount[owner[c]]++;
                if (owner[nb] >= 0) { doorCount[owner[nb]]++; enter(owner[nb], cells, n, seen, stack); }
                else { seen[nb] = true; stack.push(nb); }
            }
            // Anything the door limits cut off is joined to a visited neighbour.
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int c = 0; c < n * n; c++) {
                    if (seen[c] || solid.get(c)) continue;
                    int i = c % n, j = c / n;
                    for (var dir : dirs) {
                        int ni = i + dir[0], nj = j + dir[1];
                        if (ni < 0 || nj < 0 || ni >= n || nj >= n) continue;
                        int nb = nj * n + ni;
                        if (!seen[nb] || owner[nb] >= 0 && owner[nb] == owner[c] || owner[nb] >= 0 && owner[c] >= 0) continue;
                        if (!gateOk(gate, gateRoom, owner, c, nb)) continue;
                        openEdge(east, south, n, c, nb);
                        if (owner[nb] >= 0) doorCount[owner[nb]]++;
                        if (owner[c] >= 0) { doorCount[owner[c]]++; for (int cc : roomCells(owner[c], cells, n)) seen[cc] = true; }
                        else seen[c] = true;
                        changed = true; break;
                    }
                }
            }
            // A few extra openings between corridors: loops to run around (more on the hunting floor).
            float loops = level == 1 ? 0.015F : level == 2 ? 0.04F : level == 3 ? 0.16F : 0.06F;
            for (int c = 0; c < n * n; c++) {
                if (owner[c] >= 0 || solid.get(c)) continue;
                int i = c % n, j = c / n;
                if (i + 1 < n && owner[c + 1] < 0 && !solid.get(c + 1) && random.nextFloat() < loops) east.set(c);
                if (j + 1 < n && owner[c + n] < 0 && !solid.get(c + n) && random.nextFloat() < loops) south.set(c);
            }
            // Piso 2: halls use up their spare exits on corridors that are already connected. Each extra exit
            // closes a circuit through the hall, so the floor is full of rings that bring you back where you were.
            if (level == 1) for (int r = 0; r < floorRooms.size(); r++) {
                int style = floorRooms.get(r).style();
                if (style == WELL || style == ARRIVAL) continue;
                int[] rc = cells.get(r); List<int[]> edges = new ArrayList<>();
                for (int i = rc[0]; i < rc[0] + rc[2]; i++) for (int j = rc[1]; j < rc[1] + rc[3]; j++) for (var dir : dirs) {
                    int ni = i + dir[0], nj = j + dir[1];
                    if (ni < 0 || nj < 0 || ni >= n || nj >= n) continue;
                    int c = j * n + i, nb = nj * n + ni;
                    if (owner[nb] == r || owner[nb] >= 0 || solid.get(nb)) continue;
                    boolean open = nb == c + 1 ? east.get(c) : nb == c - 1 ? east.get(nb) : nb == c + n ? south.get(c) : south.get(nb);
                    if (!open) edges.add(new int[] {c, nb});
                }
                for (int k = edges.size() - 1; k > 0; k--) { int s = random.nextInt(k + 1); var t = edges.get(k); edges.set(k, edges.get(s)); edges.set(s, t); }
                for (var edge : edges) {
                    if (doorCount[r] >= maxDoors.get(r)) break;
                    // Spread the exits: skip an edge next to an existing door of the same side.
                    int c = edge[0], nb = edge[1], di = nb % n - c % n, dj = nb / n - c / n;
                    boolean crowded = false;
                    for (int s = -1; s <= 1; s += 2) {
                        int sc = di != 0 ? c + s * n : c + s, snb = di != 0 ? nb + s * n : nb + s;
                        if (sc < 0 || snb < 0 || sc >= n * n || snb >= n * n || owner[sc] != r) continue;
                        crowded |= snb == sc + 1 ? east.get(sc) : snb == sc - 1 ? east.get(snb) : snb == sc + n ? south.get(sc) : snb == sc - n && south.get(snb);
                    }
                    if (crowded) continue;
                    openEdge(east, south, n, c, nb); doorCount[r]++;
                }
            }
            var maze = new Maze(level, x0, z0, p, n, n, east, south, solid);
            mazes.add(maze); rooms.addAll(floorRooms);
            // Doors are the open edges that cross a room's wall line.
            for (int r = 0; r < floorRooms.size(); r++) {
                var room = floorRooms.get(r); int[] rc = cells.get(r);
                for (int i = rc[0]; i < rc[0] + rc[2]; i++) for (int j = rc[1]; j < rc[1] + rc[3]; j++) {
                    int lo = 1, hi = p - 1;
                    if (i == rc[0] && maze.open(i, j, -1, 0)) doors.add(new Door(level, room.id(), x0 + i * p, z0 + j * p + lo, x0 + i * p, z0 + j * p + hi));
                    if (i == rc[0] + rc[2] - 1 && maze.open(i, j, 1, 0)) doors.add(new Door(level, room.id(), x0 + (i + 1) * p, z0 + j * p + lo, x0 + (i + 1) * p, z0 + j * p + hi));
                    if (j == rc[1] && maze.open(i, j, 0, -1)) doors.add(new Door(level, room.id(), x0 + i * p + lo, z0 + j * p, x0 + i * p + hi, z0 + j * p));
                    if (j == rc[1] + rc[3] - 1 && maze.open(i, j, 0, 1)) doors.add(new Door(level, room.id(), x0 + i * p + lo, z0 + (j + 1) * p, x0 + i * p + hi, z0 + (j + 1) * p));
                }
            }
            // Loot and encounters in the rooms.
            for (var room : floorRooms) {
                if (room.style() == ARRIVAL) continue;
                if (room.style() == THRONE) {
                    int f = floorOf(level, 0) - THRONE_SINK, hx = room.width() / 2;
                    treasures.add(new Treasure(new BlockPos(room.x() - hx + 6, f + 1, room.z() + 7), SapofuerteLoot.THRONE));
                    treasures.add(new Treasure(new BlockPos(room.x() - hx + 6, f + 1, room.z() - 7), SapofuerteLoot.treasure(3)));
                    continue;
                }
                // Its own hash, not this.random: a change in draws would shift every later floor of dungeons already begun.
                // (The old rule drew one boolean per Piso 3 room; that draw is kept, unused, for the same reason.)
                if (level == 2) random.nextBoolean();
                boolean rich = Math.floorMod(hash(seed, level, room.x(), room.z(), 0x5A90), 1000) < SapofuerteLoot.roomTreasureChance(level) * 1000;
                var table = rich ? SapofuerteLoot.treasure(level) : SapofuerteLoot.common(level);
                if (room.style() == LIBRARY) treasures.add(new Treasure(new BlockPos(room.x(), room.floor() + 1, room.z()), table));
                // Piso 2 is generous with chests (the user asked for more); spawners stay rarer there.
                else if (room.style() == WELL ? random.nextFloat() < 0.3F : random.nextFloat() < (room.style() == STORES ? 0.85F : level == 1 ? 0.75F : 0.55F)) chest(room, table);
                if (room.style() != WELL && random.nextFloat() < (level == 1 ? 0.28F : 0.45F)) {
                    EntityType<?> type = switch (level) {
                        case 1 -> random.nextInt(3) == 0 ? ModEntities.SMART_SKELETON.get() : ModEntities.SMART_ZOMBIE.get();
                        case 2 -> random.nextInt(3) == 0 ? ModEntities.SMART_CREEPER.get() : ModEntities.SMART_SKELETON.get();
                        case 3 -> switch (random.nextInt(3)) { case 0 -> ModEntities.SMART_ZOMBIE.get(); case 1 -> ModEntities.SMART_SKELETON.get(); default -> ModEntities.SMART_CREEPER.get(); };
                        default -> random.nextBoolean() ? ModEntities.SMART_CREEPER.get() : ModEntities.SMART_SKELETON.get();
                    };
                    spawner(room, type, level >= 3 ? 3 : 2);
                }
            }
            // Dead ends sometimes reward whoever explores them.
            // Raising these keeps the draws (one per dead end either way). Piso 3 stays: its dead-end chests feed the mimics' draws.
            float deadEndLoot = level == 1 ? 0.3F : level == 2 ? 0.12F : level == 3 ? 0.22F : 0.12F;
            for (int c = 0; c < n * n; c++) {
                int i = c % n, j = c / n;
                if (owner[c] >= 0 || solid.get(c) || maze.exits(i, j) != 1 || random.nextFloat() >= deadEndLoot) continue;
                int centre = p / 2;
                treasures.add(new Treasure(new BlockPos(x0 + i * p + centre, floorOf(level, 0) + 1, z0 + j * p + centre),
                        level >= 2 ? SapofuerteLoot.treasure(level) : SapofuerteLoot.common(level)));
            }
            return next;
        }
        Room place(int level, int style, int ci, int cj, int cw, int cl, int height, int p, int x0, int z0, int n,
                   int[] owner, List<Room> floorRooms, List<int[]> cells) {
            if (ci < 1 || cj < 1 || ci + cw > n - 1 || cj + cl > n - 1) return null;
            // One free cell of maze around every room: walls are never shared between rooms.
            for (int i = ci - 1; i <= ci + cw; i++) for (int j = cj - 1; j <= cj + cl; j++) if (owner[j * n + i] >= 0) return null;
            int x = x0 + ci * p + cw * p / 2, z = z0 + cj * p + cl * p / 2;
            if (style != THRONE) {
                // Keep the exit ladder's reservation outside every room.
                if (x0 + ci * p <= EXIT_X + 3 && x0 + (ci + cw) * p >= EXIT_X - 3 && z0 + cj * p <= EXIT_Z + 3 && z0 + (cj + cl) * p >= EXIT_Z - 3) return null;
            }
            for (int i = ci; i < ci + cw; i++) for (int j = cj; j < cj + cl; j++) owner[j * n + i] = floorRooms.size();
            var room = new Room(level, rooms.size() + floorRooms.size(), x, z, cw * p + 1, cl * p + 1, height, style, 0, false);
            floorRooms.add(room); cells.add(new int[] {ci, cj, cw, cl});
            return room;
        }
        static int[] roomCells(int r, List<int[]> cells, int n) {
            int[] rc = cells.get(r); int[] out = new int[rc[2] * rc[3]]; int k = 0;
            for (int i = rc[0]; i < rc[0] + rc[2]; i++) for (int j = rc[1]; j < rc[1] + rc[3]; j++) out[k++] = j * n + i;
            return out;
        }
        void enter(int r, List<int[]> cells, int n, boolean[] seen, Deque<Integer> stack) {
            var list = new ArrayList<Integer>(); for (int c : roomCells(r, cells, n)) { seen[c] = true; list.add(c); }
            for (int k = list.size() - 1; k > 0; k--) { int s = random.nextInt(k + 1); var t = list.get(k); list.set(k, list.get(s)); list.set(s, t); }
            for (int c : list) stack.push(c);
        }
        /** An edge into or out of the gated room must go through one of its gate cells, eastwards. */
        static boolean gateOk(@javax.annotation.Nullable boolean[] gate, int room, int[] owner, int a, int b) {
            if (gate == null) return true;
            boolean ar = owner[a] == room, br = owner[b] == room;
            if (ar == br) return true;
            int inside = ar ? a : b, outside = ar ? b : a;
            return gate[inside] && outside == inside + 1;
        }
        static void openEdge(BitSet east, BitSet south, int n, int a, int b) {
            if (b == a + 1) east.set(a); else if (b == a - 1) east.set(b); else if (b == a + n) south.set(a); else south.set(b);
        }
        static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
        static int cells(int blocks, int p) {
            int c = Math.max(2, Math.round((blocks - 1) / (float) p));
            if (p % 2 == 1 && c % 2 == 1) c++;
            return c;
        }
        static int[] size(int style) {
            return switch (style) {
                case LIBRARY -> new int[] {21, 25};
                case PRISON -> new int[] {25, 21};
                case BANQUET -> new int[] {17, 25};
                case FOUNTAIN, GARDEN -> new int[] {21, 21};
                case DRY_WELL -> new int[] {13, 13};
                case MONUMENT -> new int[] {25, 25};
                case MACHINES, BARRACKS -> new int[] {17, 21};
                case CRYSTALS -> new int[] {17, 17};
                default -> new int[] {13, 17};
            };
        }
        void chest(Room room, ResourceLocation table) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int[] s : corners()) {
                int x = room.x() + s[0] * (hx - 2), z = room.z() + s[1] * (hz - 2);
                if (reserved(room, x, z, 0) || used(x, z)) continue;
                treasures.add(new Treasure(new BlockPos(x, floorOf(room.level(), 0) + 1, z), table)); return;
            }
        }
        /**
         * More chests (the user asked again): up to two extra per maze room, each with its own table. Hash only and last
         * of all, once every floor is laid out: no draw of this.random and no earlier position moves, so dungeons
         * already begun keep their layout.
         */
        void extraChests() {
            for (var room : rooms) {
                if (room.level() < 1 || room.style() == ARRIVAL || room.style() == THRONE || room.style() == WELL) continue;
                int level = room.level();
                for (int k = 0; k < SapofuerteLoot.EXTRA_ROOM_CHESTS.length; k++) {
                    if (Math.floorMod(hash(seed, level, room.x(), room.z(), 0x7C40 + k), 1000) >= SapofuerteLoot.EXTRA_ROOM_CHESTS[k] * 1000) break;
                    boolean rich = Math.floorMod(hash(seed, level, room.x(), room.z(), 0x7C50 + k), 1000) < SapofuerteLoot.roomTreasureChance(level) * 1000;
                    extraChest(room, rich ? SapofuerteLoot.treasure(level) : SapofuerteLoot.common(level), k);
                }
            }
        }
        /** Like {@link #chest} (corners first, then the middle of each wall), but the order comes from a hash, not this.random. */
        void extraChest(Room room, ResourceLocation table, int salt) {
            int hx = room.width() / 2, hz = room.length() / 2;
            int[][] spots = {{1, -1}, {-1, 1}, {1, 1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            int start = (int) Math.floorMod(hash(seed, room.level(), room.x(), room.z(), 0x7C60 + salt), 4L);
            for (int k = 0; k < spots.length; k++) {
                int[] s = spots[k < 4 ? (start + k) % 4 : k];
                int x = room.x() + s[0] * (hx - 2), z = room.z() + s[1] * (hz - 2);
                if (reserved(room, x, z, 0) || used(x, z)) continue;
                treasures.add(new Treasure(new BlockPos(x, floorOf(room.level(), 0) + 1, z), table)); return;
            }
        }
        void spawner(Room room, EntityType<?> type, int count) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int[] s : corners()) {
                int x = room.x() + s[0] * (hx - 3), z = room.z() + s[1] * (hz - 3);
                boolean free = true;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) free &= !reserved(room, x + dx, z + dz, 0) && !used(x + dx, z + dz);
                if (!free) continue;
                encounters.add(new Encounter(new BlockPos(x, floorOf(room.level(), 0) + 1, z), type, count)); return;
            }
        }
        int[][] corners() {
            var list = new ArrayList<>(List.of(new int[] {1, -1}, new int[] {-1, 1}, new int[] {1, 1}, new int[] {-1, -1}));
            for (int k = list.size() - 1; k > 0; k--) { int s = random.nextInt(k + 1); var t = list.get(k); list.set(k, list.get(s)); list.set(s, t); }
            return list.toArray(int[][]::new);
        }
        boolean used(int x, int z) {
            for (var t : treasures) if (Math.abs(t.local().getX() - x) <= 1 && Math.abs(t.local().getZ() - z) <= 1) return true;
            for (var e : encounters) if (Math.abs(e.local().getX() - x) <= 2 && Math.abs(e.local().getZ() - z) <= 2) return true;
            return false;
        }
        boolean reserved(Room room, int x, int z, int extra) { return SmartUndergroundDungeon.reserved(corridors, doors, wells, room, x, z, extra); }
    }

    /** Walking space a room keeps free: corridor mouths, door approaches, wells/pools and the exit ladder. */
    static boolean reserved(List<Corridor> corridors, List<Door> doors, List<Well> wells, Room room, int x, int z, int extra) {
        if (room.level() == 0) {
            for (var h : corridors) if (h.level() == 0) {
                int margin = h.width() / 2 + 1 + extra;
                if (h.z1() == h.z2() && x >= Math.min(h.x1(), h.x2()) - 4 && x <= Math.max(h.x1(), h.x2()) + 4 && Math.abs(z - h.z1()) <= margin) return true;
                if (h.x1() == h.x2() && z >= Math.min(h.z1(), h.z2()) - 4 && z <= Math.max(h.z1(), h.z2()) + 4 && Math.abs(x - h.x1()) <= margin) return true;
            }
        }
        for (var d : doors) if (d.room() == room.id()
                && x >= Math.min(d.x1(), d.x2()) - 3 - extra && x <= Math.max(d.x1(), d.x2()) + 3 + extra
                && z >= Math.min(d.z1(), d.z2()) - 3 - extra && z <= Math.max(d.z1(), d.z2()) + 3 + extra) return true;
        for (var w : wells) {
            boolean here = room.style() == WELL && w.level() == room.level() || room.style() == ARRIVAL && w.level() == room.level() - 1;
            if (here && room.contains(w.x(), w.z()) && Math.abs(x - w.x()) <= 4 + extra && Math.abs(z - w.z()) <= 4 + extra) return true;
        }
        return room.style() == EXIT && Math.abs(x - EXIT_X) <= 1 + extra && Math.abs(z - EXIT_Z) <= 1 + extra;
    }

    /** The floors under the Ruins are lowered when valleys need a deeper roof; the first well just gets longer. */
    public static Layout withDescent(Layout layout, int descent) {
        if (descent < 0) throw new IllegalArgumentException("Descent cannot be negative");
        if (descent == layout.descent()) return layout;
        int shift = descent - layout.descent();
        return new Layout(layout.seed(), layout.levels(), descent,
                layout.rooms().stream().map(r -> new Room(r.level(), r.id(), r.x(), r.z(), r.width(), r.length(), r.height(), r.style(), descent, r.deep())).toList(),
                layout.corridors(), layout.doors(), layout.mazes(), layout.wells(),
                layout.treasures().stream().map(t -> t.local().getY() < -3 ? new Treasure(t.local().below(shift), t.table()) : t).toList(),
                layout.encounters().stream().map(e -> e.local().getY() < -3 ? new Encounter(e.local().below(shift), e.type(), e.count()) : e).toList(),
                layout.deep(), layout.renewed());
    }
    /** The same complex with Pisos 4 and 5 {@link #DEEP_DROP} blocks lower and the traps of Piso 3. */
    public static Layout withDeep(Layout layout) {
        if (layout.deep()) return layout;
        // Chests and spawners below Piso 3 (its floor is at floorOf(2) and they stand one block above theirs).
        int below = layout.floor(SapofuerteTraps.LEVEL) - 3;
        return new Layout(layout.seed(), layout.levels(), layout.descent(),
                layout.rooms().stream().map(r -> new Room(r.level(), r.id(), r.x(), r.z(), r.width(), r.length(), r.height(), r.style(), r.descent(), true)).toList(),
                layout.corridors(), layout.doors(), layout.mazes(), layout.wells(),
                layout.treasures().stream().map(t -> t.local().getY() < below ? new Treasure(t.local().below(DEEP_DROP), t.table()) : t).toList(),
                layout.encounters().stream().map(e -> e.local().getY() < below ? new Encounter(e.local().below(DEEP_DROP), e.type(), e.count()) : e).toList(),
                true, layout.renewed());
    }

    // ================================================================== geometry
    public static Map<BlockPos, BlockState> slice(Site site, ChunkPos chunk) {
        Render r = new Render(site, chunk);
        var layout = site.layout();
        if (r.maxX < -RADIUS - 2 || r.minX > RADIUS + 2 || r.maxZ < -RADIUS - 2 || r.minZ > RADIUS + 2) return Map.of();
        for (Maze maze : layout.mazes()) r.maze(maze);
        for (Room room : layout.rooms()) r.room(room);
        for (Corridor hall : layout.corridors()) r.hall(hall, false);
        for (Corridor hall : layout.corridors()) r.hall(hall, true);
        for (Door door : layout.doors()) r.door(door);
        for (Well well : layout.wells()) r.well(well);
        for (Room room : layout.rooms()) r.decorate(room);
        r.exit();
        SapofuerteCocoonChamber.plan(layout, r::put);
        for (Plaque plaque : RUINS_PLAQUES) r.put(plaque.local(), plaque.state());
        for (var entry : SmartDungeonEntrance.original().entrySet()) r.put(entry.getKey(), entry.getValue());
        // Only the wall beyond the bottom landing is opened. Every saved stair block is retained.
        for (int x = -1; x <= 1; x++) for (int z = 1; z <= 5; z++) {
            r.put(x, -1, z, ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState());
            for (int y = 0; z >= 2 && y <= 2; y++) {
                var p = new BlockPos(x, y, z);
                var old = SmartDungeonEntrance.original().get(p);
                if (old == null || !(old.getBlock() instanceof StairBlock) && !(x == 0 && z == 0)) r.put(p, Blocks.AIR.defaultBlockState());
            }
        }
        for (Treasure t : layout.treasures()) {
            r.put(t.local(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
            r.put(t.local().above(), Blocks.AIR.defaultBlockState());
        }
        for (Encounter e : layout.encounters()) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                r.put(e.local().offset(x, -1, z), ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState());
                for (int y = 0; y < 3; y++) r.put(e.local().offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
            r.put(e.local(), Blocks.SPAWNER.defaultBlockState());
        }
        // Piso 3's traps and puzzles go last: they replace some of the floor, chests and furniture planned above.
        if (layout.deep()) SapofuerteTraps.plan(layout, r::put);
        return Collections.unmodifiableMap(r.blocks);
    }

    /**
     * Rooms of the Ruins are not boxes: the garden is an oval and the other large rooms have cut corners.
     * True where the room's footprint is solid masonry instead of floor.
     */
    public static boolean cut(Room room, int dx, int dz) {
        int hx = room.width() / 2, hz = room.length() / 2;
        if (room.level() != 0 || hx < 6 || hz < 6) return false;
        if (room.style() == GARDEN) {
            double a = dx / (hx - 0.5), b = dz / (hz - 0.5);
            return a * a + b * b > 1;
        }
        return Math.abs(dx) + Math.abs(dz) > hx + hz - 3;
    }

    static long hash(long seed, int level, int x, int z, int salt) {
        long v = seed ^ level * 0x9E3779B97F4A7C15L ^ x * 341873128712L ^ z * 132897987541L ^ salt * 0x632BE59BD9B4E019L;
        v ^= v >>> 33; v *= 0xff51afd7ed558ccdL; v ^= v >>> 33; v *= 0xc4ceb9fe1a85ec53L; return v ^ (v >>> 33);
    }

    private static final class Render {
        final Site site; final Layout layout; final int minX, maxX, minZ, maxZ;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        final Map<Integer, List<Room>> byLevel = new HashMap<>();
        final Set<Long> treasureColumns = new HashSet<>();
        final BlockState stone = ModBlocks.SMART_ANCIENT_BRICKS.get().defaultBlockState();
        final BlockState floor = ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState();
        final BlockState air = Blocks.AIR.defaultBlockState();
        final BlockState pillar = ModBlocks.SMART_PILLAR.get().defaultBlockState();
        final BlockState rune = ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState();
        final BlockState topSlab = ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        Render(Site site, ChunkPos chunk) {
            this.site = site; this.layout = site.layout();
            Rotation inverse = Rotation.values()[(4 - site.rotation().ordinal()) % 4];
            List<BlockPos> corners = new ArrayList<>();
            for (int x : new int[] {chunk.getMinBlockX(), chunk.getMaxBlockX()}) for (int z : new int[] {chunk.getMinBlockZ(), chunk.getMaxBlockZ()})
                corners.add(new BlockPos(x - site.bottom().getX(), 0, z - site.bottom().getZ()).rotate(inverse));
            minX = corners.stream().mapToInt(BlockPos::getX).min().orElseThrow(); maxX = corners.stream().mapToInt(BlockPos::getX).max().orElseThrow();
            minZ = corners.stream().mapToInt(BlockPos::getZ).min().orElseThrow(); maxZ = corners.stream().mapToInt(BlockPos::getZ).max().orElseThrow();
            for (var room : layout.rooms()) byLevel.computeIfAbsent(room.level(), k -> new ArrayList<>()).add(room);
            for (var t : layout.treasures()) treasureColumns.add(ChunkPos.asLong(t.local().getX(), t.local().getZ()));
        }
        boolean inside(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }
        void put(int x, int y, int z, BlockState state) { put(new BlockPos(x, y, z), state); }
        void put(BlockPos p, BlockState state) { if (inside(p.getX(), p.getZ())) blocks.put(site.world(p), state.rotate(site.rotation())); }
        /** True only for positions this slice already planned as air (never natural terrain). */
        boolean air(int x, int y, int z) {
            if (!inside(x, z)) return false;
            var s = blocks.get(site.world(new BlockPos(x, y, z))); return s != null && s.isAir();
        }
        void putIfAir(int x, int y, int z, BlockState state) { if (air(x, y, z)) put(x, y, z, state); }
        long hash(int level, int x, int z, int salt) { return SmartUndergroundDungeon.hash(layout.seed(), level, x, z, salt); }
        int roll(int level, int x, int z, int salt, int n) { return (int) Math.floorMod(hash(level, x, z, salt), (long) n); }
        Room roomAt(int level, int x, int z) {
            for (var room : byLevel.getOrDefault(level, List.of())) if (room.contains(x, z)) return room;
            return null;
        }
        BlockState lamp(int level) {
            return (level >= 3 ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true);
        }
        BlockState wallStone(int level, int x, int y, int z) {
            int v = roll(level, x, z, y * 31 + 7, 20);
            if (level <= 2 && v == 0) return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState();
            if (v < 3) return floor;
            return stone;
        }
        BlockState floorStone(int level, int x, int z) {
            int v = roll(level, x, z, 3, 40);
            if (v < 4) return ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState();
            if (v < 7) return ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState();
            if (level == 3 && v < 10) return ModBlocks.SMART_ASH.get().defaultBlockState();
            return floor;
        }

        // ---------------------------------------------------------------- maze corridors
        void maze(Maze m) {
            int f = layout.floor(m.level()), p = m.pitch(), top = f + MAZE_HEIGHT + 1;
            int xmax = m.x0() + m.nx() * p, zmax = m.z0() + m.nz() * p;
            for (int x = Math.max(minX, m.x0()); x <= Math.min(maxX, xmax); x++)
                for (int z = Math.max(minZ, m.z0()); z <= Math.min(maxZ, zmax); z++) {
                    if (roomAt(m.level(), x, z) != null) continue;
                    int ox = x - m.x0(), oz = z - m.z0(), i = ox / p, j = oz / p, oi = ox % p, oj = oz % p;
                    boolean wall, post = false, opening = false;
                    if (oi == 0 && oj == 0) { wall = true; post = true; }
                    else if (oi == 0) { opening = j < m.nz() && m.open(i - 1, j, 1, 0); wall = !opening; }
                    else if (oj == 0) { opening = i < m.nx() && m.open(i, j - 1, 0, 1); wall = !opening; }
                    else wall = i >= m.nx() || j >= m.nz() || m.solid().get(m.index(i, j));
                    for (int y = f; y <= top; y++) {
                        BlockState s;
                        if (wall) s = post ? (y == f + 2 && m.level() <= 2 && roll(m.level(), x, z, 11, 6) == 0 ? rune : pillar) : wallStone(m.level(), x, y, z);
                        else if (y == f) s = floorStone(m.level(), x, z);
                        else if (y == top) s = stone;
                        else if (opening && y == f + MAZE_HEIGHT) s = topSlab;
                        else s = air;
                        put(x, y, z, s);
                    }
                    if (!wall && !opening) corridorDetail(m, f, x, z, i, j, oi, oj);
                }
        }
        void corridorDetail(Maze m, int f, int x, int z, int i, int j, int oi, int oj) {
            int level = m.level(), p = m.pitch(), centre = p / 2, ceiling = f + MAZE_HEIGHT;
            boolean middle = oi == centre && oj == centre, byWall = oi == 1 || oi == p - 1 || oj == 1 || oj == p - 1;
            boolean deadEnd = m.exits(i, j) == 1;
            if (level == P4_TRAPS_LEVEL && layout.deep() && !deadEnd && p4Trap(m, f, x, z, i, j, oi, oj)) return;
            if (middle && !treasureColumns.contains(ChunkPos.asLong(x, z))) {
                if (deadEnd) {
                    // Small scenes at the end of blind corridors.
                    switch (level) {
                        case 1 -> put(x, f + 1, z, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + roll(level, x, z, 5, 3)).setValue(CandleBlock.LIT, true));
                        case 2 -> { if (roll(level, x, z, 5, 2) == 0) put(x, f + 1, z, Blocks.BARREL.defaultBlockState()); else put(x, f + 1, z, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true)); }
                        case 3 -> { put(x, f + 1, z, Blocks.BONE_BLOCK.defaultBlockState()); put(x, ceiling, z, Blocks.COBWEB.defaultBlockState()); }
                        default -> put(x, f + 1, z, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
                    }
                } else {
                    int every = level == 1 ? 6 : level == 2 ? 11 : level == 3 ? 31 : 19;
                    if (roll(level, x, z, 13, every) == 0) put(x, ceiling, z, lamp(level));
                }
                return;
            }
            if (!byWall) return;
            if (roll(level, x, z, 17, 13) == 0) { put(x, ceiling, z, Blocks.COBWEB.defaultBlockState()); return; }
            if (level <= 2 && roll(level, x, z, 19, 21) == 0) {
                int length = 1 + roll(level, x, z, 23, 2);
                for (int k = 0; k < length; k++) put(x, ceiling - k, z, ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState()
                        .setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, k == length - 1));
                return;
            }
            if (p >= 4 && roll(level, x, z, 29, 27) == 0) put(x, f + 1, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
        }

        /**
         * Piso 4 traps, one kind per corridor cell, chosen by the cell hash (never this.random): silk snares drawn on
         * the floor that catch whoever steps on them (they break, and grow back), and ember tiles in a checkerboard
         * that set on fire whoever steps on the wrong one. None near the arrival room or the well.
         */
        boolean p4Trap(Maze m, int f, int x, int z, int i, int j, int oi, int oj) {
            int level = m.level(), ax = m.x0() + i * m.pitch(), az = m.z0() + j * m.pitch();
            for (var room : byLevel.getOrDefault(level, List.of())) {
                if (room.style() != ARRIVAL && room.style() != WELL) continue;
                if (Math.abs(ax - room.x()) <= room.width() / 2 + P4_TRAP_CLEARANCE && Math.abs(az - room.z()) <= room.length() / 2 + P4_TRAP_CLEARANCE) return false;
            }
            int kind = roll(level, ax, az, 0x7A90, 1000);
            if (kind < P4_SNARE_CELLS * 1000) {
                if (treasureColumns.contains(ChunkPos.asLong(x, z)) || roll(level, x, z, 0x7A91, 3) == 0) return false;
                put(x, f + 1, z, ModBlocks.SAPOFUERTE_SNARE.get().defaultBlockState());
                return true;
            }
            if (kind < (P4_SNARE_CELLS + P4_EMBER_CELLS) * 1000) {
                if ((oi + oj + roll(level, ax, az, 0x7A92, 2)) % 2 != 0) return false;
                put(x, f, z, ModBlocks.SAPOFUERTE_EMBER.get().defaultBlockState());
                return true;
            }
            return false;
        }

        // ---------------------------------------------------------------- shells
        void room(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor(), bottom = f - (room.style() == THRONE ? THRONE_SINK : 0);
            for (int x = Math.max(minX, room.x() - hx); x <= Math.min(maxX, room.x() + hx); x++)
                for (int z = Math.max(minZ, room.z() - hz); z <= Math.min(maxZ, room.z() + hz); z++) {
                    int dx = x - room.x(), dz = z - room.z();
                    boolean wall = Math.abs(dx) == hx || Math.abs(dz) == hz || cut(room, dx, dz);
                    for (int y = bottom; y <= f + room.height(); y++) {
                        BlockState s = y == f + room.height() ? stone : wall ? wallStone(room.level(), x, y, z) : y == bottom ? floorStone(room.level(), x, z) : air;
                        put(x, y, z, s);
                    }
                }
        }
        void hall(Corridor h, boolean carve) {
            boolean alongX = h.z1() == h.z2(); int half = h.width() / 2 + 1, f = layout.floor(h.level());
            int x1 = Math.min(h.x1(), h.x2()) - (alongX ? 0 : half), x2 = Math.max(h.x1(), h.x2()) + (alongX ? 0 : half);
            int z1 = Math.min(h.z1(), h.z2()) - (alongX ? half : 0), z2 = Math.max(h.z1(), h.z2()) + (alongX ? half : 0);
            for (int x = Math.max(minX, x1); x <= Math.min(maxX, x2); x++) for (int z = Math.max(minZ, z1); z <= Math.min(maxZ, z2); z++) {
                boolean wall = alongX ? Math.abs(z - h.z1()) == half : Math.abs(x - h.x1()) == half;
                boolean insideRoom = roomAt(h.level(), x, z) != null;
                for (int y = f; y <= f + h.height() + 1; y++) {
                    if (carve) { if (!wall && y > f && y <= f + h.height()) put(x, y, z, air); continue; }
                    if (insideRoom && (wall || y == f + h.height() + 1)) continue;
                    if (y == f) put(x, y, z, floor);
                    else if (y == f + h.height() + 1) put(x, y, z, topSlab.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
                    else if (wall) {
                        int axis = alongX ? x : z;
                        put(x, y, z, Math.floorMod(axis, 5) == 0 ? pillar : stone);
                        if (y == f + 2 && Math.floorMod(axis, 9) == 0) put(x, y, z, rune);
                    }
                }
            }
        }
        void door(Door d) {
            var room = layout.rooms().get(d.room()); int f = room.floor();
            for (int x = Math.min(d.x1(), d.x2()); x <= Math.max(d.x1(), d.x2()); x++)
                for (int z = Math.min(d.z1(), d.z2()); z <= Math.max(d.z1(), d.z2()); z++) {
                    put(x, f, z, floor);
                    for (int y = 1; y <= 3; y++) put(x, f + y, z, air);
                    put(x, f + 4, z, floor);
                }
        }
        /** The hole, the masonry shaft and the Smart water pool it falls into. */
        void well(Well w) {
            int top = layout.floor(w.level()), f = layout.floor(w.level() + 1);
            Room pool = roomAt(w.level() + 1, w.x(), w.z());
            int ceiling = f + (pool == null ? 8 : pool.height());
            if (w.x() + 3 < minX || w.x() - 3 > maxX || w.z() + 3 < minZ || w.z() - 3 > maxZ) return;
            for (int y = ceiling; y <= top; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean inner = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                if (inner) put(w.x() + dx, y, w.z() + dz, air);
                else if (y < top) put(w.x() + dx, y, w.z() + dz, roll(w.level(), dx, dz, y, 9) == 0 ? rune : stone);
            }
            var water = ModBlocks.SMART_WATER.get().defaultBlockState();
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int y = f - 4; y <= f; y++) {
                boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                put(w.x() + dx, y, w.z() + dz, rim || y == f - 4 ? (y == f ? ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState() : stone) : water);
            }
        }
        /** Ladder from behind the throne up to the sealed room of the Ruins, walled off until Alanreyes falls. */
        void exit() {
            var throne = layout.throne().orElse(null);
            if (throne == null) return;
            int bottom = throneFloor(layout), top = layout.floor(0), wallX = throne.x() - throne.width() / 2;
            var ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
            for (int y = bottom; y <= top; y++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) { put(EXIT_X, y, EXIT_Z, y == bottom ? floor : ladder); continue; }
                if (y == top) continue;
                boolean doorway = dx == 1 && dz == 0 && y > bottom && y <= bottom + 3;
                put(EXIT_X + dx, y, EXIT_Z + dz, doorway ? air : stone);
            }
            for (int x = EXIT_X + 1; x <= wallX; x++) for (int z = EXIT_Z - 1; z <= EXIT_Z + 1; z++) for (int y = bottom; y <= bottom + 4; y++) {
                boolean wall = Math.abs(z - EXIT_Z) == 1;
                put(x, y, z, y == bottom ? floor : y == bottom + 4 ? stone : wall ? (x % 3 == 0 ? pillar : stone) : air);
            }
            put(EXIT_X + 1, bottom + 3, EXIT_Z - 1, Blocks.SOUL_LANTERN.defaultBlockState());
            // Ruins side: the doorway into the hall is a wall of ruined metal (AlanreyesThrone sinks it, like a piston
            // door, the first time Alanreyes is defeated in this complex).
            int f = layout.floor(0);
            put(EXIT_WALL_X, f + 1, EXIT_Z, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
            put(EXIT_WALL_X, f + 2, EXIT_Z, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
            put(EXIT_WALL_X, f + 3, EXIT_Z, stone);
        }

        // ---------------------------------------------------------------- decoration
        void decorate(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            if (room.x() + hx < minX || room.x() - hx > maxX || room.z() + hz < minZ || room.z() - hz > maxZ) return;
            switch (room.style()) {
                case THRONE -> { throne(room); return; }
                case EXIT -> { exitRoom(room); return; }
                case ARRIVAL -> arrival(room);
                case WELL -> wellRoom(room);
                case DRY_WELL -> dryWell(room);
                case GARDEN -> { if (room.level() == 0) ruinsGarden(room); else garden(room); }
                case GALLERY -> gallery(room);
                case LEVERS -> leversRoom(room);
                case BRIDGE -> bridge(room);
                case VAULT -> vault(room);
                case CRYSTALS -> crystals(room);
                case MACHINES -> machines(room);
                case FOUNTAIN -> fountain(room);
                case BANQUET -> banquet(room);
                case HALL -> ruinsHall(room);
                case LIBRARY -> library(room);
                case PRISON -> prison(room);
                default -> furnishing(room);
            }
            if (room.style() != LIBRARY && room.style() != PRISON && room.style() != GARDEN && room.style() != LEVERS
                    && room.style() != BRIDGE && room.style() != VAULT) dressedColumns(room);
            atmosphere(room);
            if (room.level() == 0) { softLight(room); overgrowth(room); }
        }
        boolean nearCut(Room room, int dx, int dz) {
            return cut(room, dx, dz) || cut(room, dx + 1, dz) || cut(room, dx - 1, dz) || cut(room, dx, dz + 1) || cut(room, dx, dz - 1);
        }
        /** The state this slice already planned at a position, or null for natural terrain / other chunks. */
        BlockState planned(int x, int y, int z) { return inside(x, z) ? blocks.get(site.world(new BlockPos(x, y, z))) : null; }
        BlockState vine(boolean tip) {
            return ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState().setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, tip);
        }
        /** Hangs a strand of crimson vines from the block above (x, y, z) downwards, only through planned air. */
        void strand(int x, int y, int z, int length) {
            int n = 0;
            while (n < length && air(x, y - n, z)) n++;
            for (int k = 0; k < n; k++) put(x, y - k, z, vine(k == n - 1));
        }
        /** Old but alive: vines hang from the vaults and crimson moss grows along the foot of the walls. */
        void overgrowth(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor(), top = f + room.height() - 1;
            var soil = ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState();
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -hz + 1; dz <= hz - 1; dz++) {
                if (cut(room, dx, dz)) continue;
                int x = room.x() + dx, z = room.z() + dz, v = roll(0, x, z, 107, 19);
                if (v < 2) { strand(x, top, z, 1 + roll(0, x, z, 109, 3)); continue; }
                if (v > 3 || room.style() == BRIDGE || reserved(room, x, z)) continue;
                boolean byWall = Math.abs(dx) == hx - 1 || Math.abs(dz) == hz - 1 || nearCut(room, dx, dz);
                var ground = planned(x, f, z);
                boolean paved = ground != null && (ground.is(floor.getBlock()) || ground.is(ModBlocks.SMART_ANCIENT_PAVEMENT.get())
                        || ground.is(ModBlocks.SMART_BROKEN_PAVEMENT.get()));
                if (!byWall || !paved || !air(x, f + 1, z)) continue;
                put(x, f, z, soil);
                put(x, f + 1, z, (v == 2 ? ModBlocks.SMART_CRIMSON_MOSS : ModBlocks.SMART_CRIMSON_SPROUTS).get().defaultBlockState());
            }
        }
        boolean reserved(Room room, int x, int z) { return SmartUndergroundDungeon.reserved(layout.corridors(), layout.doors(), layout.wells(), room, x, z, 0); }
        void detail(Room room, int dx, int dy, int dz, BlockState state) {
            int hx = room.width() / 2, hz = room.length() / 2, x = room.x() + dx, z = room.z() + dz;
            if (Math.abs(dx) >= hx || Math.abs(dz) >= hz) return;
            if (nearCut(room, dx, dz)) return;
            // The library keeps its own connected aisles; elsewhere, doors and wells stay clear up to head height.
            if (dy <= 4 && room.style() != LIBRARY && reserved(room, x, z)) return;
            for (var t : layout.treasures()) if (Math.abs(t.local().getX() - x) <= 1 && Math.abs(t.local().getZ() - z) <= 1
                    && Math.abs(t.local().getY() - room.floor()) < 3) return;
            for (var e : layout.encounters()) if (Math.abs(e.local().getX() - x) <= 2 && Math.abs(e.local().getZ() - z) <= 2
                    && Math.abs(e.local().getY() - room.floor()) < 3) return;
            put(x, room.floor() + dy, z, state);
        }
        void dressedColumns(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            var base = ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState();
            var cap = ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.HALF, Half.TOP);
            for (int dx : new int[] {-hx + 2, hx - 2}) for (int dz : new int[] {-hz + 2, hz - 2}) {
                int towardX = dx < 0 ? 1 : -1, towardZ = dz < 0 ? 1 : -1;
                detail(room, dx, 1, dz, floor);
                for (int y = 2; y < room.height() - 1; y++) for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) {
                    boolean brokenCap = y == room.height() - 2 && a + b == 2 && roll(room.level(), room.x() + dx, room.z() + dz, 41, 3) == 0;
                    if (!brokenCap) detail(room, dx + a * towardX, y, dz + b * towardZ, y == 3 && a + b == 0 ? rune : pillar);
                }
                detail(room, dx + towardX, 1, dz, base.setValue(StairBlock.FACING, dx < 0 ? Direction.WEST : Direction.EAST));
                detail(room, dx, 1, dz + towardZ, base.setValue(StairBlock.FACING, dz < 0 ? Direction.NORTH : Direction.SOUTH));
                detail(room, dx + towardX, room.height() - 2, dz, cap.setValue(StairBlock.FACING, dx < 0 ? Direction.WEST : Direction.EAST));
                detail(room, dx, room.height() - 2, dz + towardZ, cap.setValue(StairBlock.FACING, dz < 0 ? Direction.NORTH : Direction.SOUTH));
            }
            for (int dx = -hx + 2; dx <= hx - 2; dx++) for (int dz : new int[] {-hz + 1, hz - 1})
                detail(room, dx, room.height() - 1, dz, ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        }
        void atmosphere(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor(), top = f + room.height() - 1;
            boolean dark = room.level() >= 3;
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
                if (hx < 5 || hz < 5) continue;
                int lx = room.x() + sx * (hx - 3), lz = room.z() + sz * (hz - 3);
                // Dark floors keep only two of the four corner lamps.
                if ((!dark || sx == sz) && !nearCut(room, sx * (hx - 3), sz * (hz - 3))) {
                    put(lx, top, lz, Blocks.CHAIN.defaultBlockState());
                    put(lx, top - 1, lz, floor);
                    put(lx, top - 2, lz, lamp(room.level()));
                }
                int vx = room.x() + sx * (hx - 2), vz = room.z() + sz * (hz - 3);
                if (!dark) {
                    int length = 2 + roll(room.level(), vx, vz, 43, 3);
                    for (int n = 0; n < length; n++) putIfAir(vx, top - n, vz, ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState()
                            .setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, n == length - 1));
                }
                detail(room, sx * (hx - 3), room.height() - 2, sz * (hz - 4), Blocks.COBWEB.defaultBlockState());
            }
            if (room.style() > MONUMENT && room.style() != HALL) return;
            if (room.style() == LIBRARY || room.style() == PRISON) return;
            // Uneven groups of debris and abandoned furniture fill the bays between reserved paths.
            for (int dx = -hx + 4; dx <= hx - 4; dx += 4) for (int dz = -hz + 4; dz <= hz - 4; dz += 4) {
                int variant = roll(room.level(), room.x() + dx, room.z() + dz, 47, 6);
                if (variant == 5 || room.style() == MONUMENT && Math.abs(dx) <= 5 && Math.abs(dz) <= 5 || room.style() == HALL && Math.abs(dx) <= 2) continue;
                switch (variant) {
                    case 0 -> {
                        detail(room, dx, 1, dz, ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState());
                        detail(room, dx + 1, 1, dz, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                        detail(room, dx, 1, dz + 1, ModBlocks.SMART_FLOATING_STONE_SLAB.get().defaultBlockState());
                    }
                    case 1 -> {
                        detail(room, dx, 1, dz, Blocks.BARREL.defaultBlockState());
                        detail(room, dx + 1, 1, dz, ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                        detail(room, dx, 2, dz, Blocks.HAY_BLOCK.defaultBlockState());
                    }
                    case 2 -> {
                        int height = 1 + roll(room.level(), dx, dz, 53, 3);
                        for (int y = 1; y <= height; y++) detail(room, dx, y, dz, pillar);
                        detail(room, dx + 1, 1, dz, ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
                    }
                    case 3 -> {
                        detail(room, dx, 1, dz, ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                        detail(room, dx + 1, 1, dz, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
                        detail(room, dx - 1, 1, dz, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                    }
                    default -> {
                        detail(room, dx, 1, dz, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
                        detail(room, dx, 2, dz, Blocks.CHAIN.defaultBlockState());
                        detail(room, dx, 3, dz, Blocks.COBWEB.defaultBlockState());
                        detail(room, dx + 1, 1, dz, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                    }
                }
            }
        }
        /** Las Ruinas glow softly, as if daylight leaked in: invisible light, no visible lamps needed. */
        void softLight(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            var light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 9);
            for (int dx = -hx + 3; dx <= hx - 3; dx += 5) for (int dz = -hz + 3; dz <= hz - 3; dz += 5)
                putIfAir(room.x() + dx, room.floor() + 4, room.z() + dz, light);
        }
        void furnishing(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int side : new int[] {-1, 1}) {
                int x = side * (hx - 2);
                for (int z = -hz + 3; z <= hz - 3; z += 3) {
                    switch (room.style()) {
                        case BARRACKS -> { // Abandoned barracks: bunks with crimson frames.
                            detail(room, x, 1, z, Blocks.RED_WOOL.defaultBlockState());
                            detail(room, x, 1, z + 1, ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState());
                            detail(room, x - side, 1, z, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                            detail(room, x, 3, z, ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                        }
                        case STORES -> { // Stores, crates and a small workshop.
                            detail(room, x, 1, z, Blocks.BARREL.defaultBlockState());
                            if (Math.floorMod(z + room.id(), 2) == 0) detail(room, x, 2, z, Blocks.BARREL.defaultBlockState());
                            detail(room, x, 1, z + 1, ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
                            if (Math.floorMod(z, 6) == 0) detail(room, x - side, 1, z, Blocks.HAY_BLOCK.defaultBlockState());
                        }
                        case TOMBS -> { // Raised tombs and candle niches.
                            detail(room, x, 1, z, floor); detail(room, x, 2, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                            detail(room, x, 1, z + 1, floor);
                            detail(room, x, 2, z + 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
                        }
                        case MONUMENT -> { // Monumental side plinths; the centre stays free.
                            detail(room, x, 1, z, pillar);
                            detail(room, x, 2, z, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
                            detail(room, x - side, 1, z, Blocks.RED_CARPET.defaultBlockState());
                        }
                        default -> {}
                    }
                }
            }
            if (room.style() == MONUMENT) {
                for (int dx : new int[] {-7, 7}) for (int dz : new int[] {-7, 7}) for (int y = 1; y < room.height(); y++)
                    detail(room, dx, y, dz, y == 4 ? rune : pillar);
                detail(room, 0, 1, room.length() / 2 - 2, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
            }
            int back = hz - 2;
            detail(room, -2, 1, back, Blocks.CRAFTING_TABLE.defaultBlockState());
            detail(room, 2, 1, back, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.NORTH));
            detail(room, 0, 1, -back, rune);
        }
        void ruinsHall(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            // Two colonnades and a worn red runner from the stair to the patio.
            for (int side : new int[] {-1, 1}) for (int dz = -hz + 3; dz <= hz - 3; dz += 4) {
                for (int y = 1; y < room.height(); y++) detail(room, side * (hx - 4), y, dz, y == 3 ? rune : pillar);
                detail(room, side * (hx - 4), room.height() - 1, dz + 1, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                        .setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.NORTH));
            }
            for (int dz = -hz + 1; dz <= hz - 1; dz++) for (int dx = -1; dx <= 1; dx++)
                if (roll(0, dx, dz, 59, 7) != 0) putIfAir(room.x() + dx, room.floor() + 1, room.z() + dz, Blocks.RED_CARPET.defaultBlockState());
            // A lone crystal glows on its plinth: the first thing seen at the foot of the stair.
            detail(room, hx - 2, 1, -hz + 3, floor);
            detail(room, hx - 2, 2, -hz + 3, ModBlocks.SMART_CRYSTAL.get().defaultBlockState());
            for (int side : new int[] {-1, 1}) {
                detail(room, side * (hx - 1), 1, 0, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                detail(room, side * (hx - 1), 1, 2, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                // Torn green banners of the Sapogang on the side walls.
                for (int dz : new int[] {-4, 4})
                    put(room.x() + side * (hx - 1), room.floor() + 5, room.z() + dz, Blocks.GREEN_WALL_BANNER.defaultBlockState()
                            .setValue(WallBannerBlock.FACING, side < 0 ? Direction.EAST : Direction.WEST));
            }
        }
        /** Galería de la Historia: plaques on both long walls, banners, the beheaded statue of Mitrox and the wall of the banned. */
        void gallery(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z(), hx = room.width() / 2, hz = room.length() / 2;
            var candle = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true);
            for (int side : new int[] {-1, 1}) {
                int wall = cz + side * hz;
                for (int dx : new int[] {-7, -3, 1, 5}) {
                    put(cx + dx, f + 3, wall, rune);
                    put(cx + dx, f + 1, wall - side, candle);
                }
                for (int dx : new int[] {-5, -1, 3})
                    put(cx + dx, f + 5, wall - side, Blocks.GREEN_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, side < 0 ? Direction.SOUTH : Direction.NORTH));
            }
            // A green runner, worn through in places.
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -1; dz <= 1; dz++)
                if (roll(0, cx + dx, cz + dz, 113, 6) != 0)
                    putIfAir(cx + dx, f + 1, cz + dz, (dz == 0 ? Blocks.GREEN_CARPET : Blocks.LIME_CARPET).defaultBlockState());
            // The chronicle rests on a lectern at the entrance.
            for (var lectern : RUINS_LECTERNS) if (room.contains(lectern.getX(), lectern.getZ()))
                put(lectern, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.WEST).setValue(LecternBlock.HAS_BOOK, true));
            // The statue of the Dictator, its head knocked off and left on the floor.
            int sx = cx + 6;
            put(sx, f + 1, cz, floor);
            put(sx, f + 2, cz, pillar); put(sx, f + 3, cz, pillar);
            put(sx, f + 3, cz - 1, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.SOUTH));
            put(sx, f + 3, cz + 1, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.NORTH));
            put(sx - 2, f + 1, cz + 2, floor);
            put(sx - 2, f + 2, cz + 2, Blocks.COBWEB.defaultBlockState());
            // Muro de los Baneados: skulls of the fallen on the east wall.
            for (int dz = -3; dz <= 3; dz++) {
                if (dz == 0) continue;
                var skull = Blocks.SKELETON_WALL_SKULL.defaultBlockState().setValue(WallSkullBlock.FACING, Direction.WEST);
                put(cx + hx - 1, f + 3, cz + dz, skull);
                if (Math.abs(dz) != 3) put(cx + hx - 1, f + 2, cz + dz, skull);
                else put(cx + hx - 1, f + 1, cz + dz, candle);
            }
        }
        /** Patio del Árbol: an oval court round an old crimson tree lit from above, with flower beds, benches and paths. */
        void ruinsGarden(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z(), hx = room.width() / 2, hz = room.length() / 2;
            var soil = ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState();
            var moss = ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState();
            var sprouts = ModBlocks.SMART_CRIMSON_SPROUTS.get().defaultBlockState();
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -hz + 1; dz <= hz - 1; dz++) {
                if (cut(room, dx, dz)) continue;
                int x = cx + dx, z = cz + dz, r2 = dx * dx + dz * dz, v = roll(0, x, z, 127, 8);
                if (r2 <= 8) {
                    put(x, f, z, soil);
                    if (r2 > 0 && v < 5) put(x, f + 1, z, v < 3 ? moss : sprouts);
                } else if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) {
                    put(x, f, z, v == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState() : ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
                } else if (r2 >= 30 && v < 3 && !reserved(room, x, z)) {
                    put(x, f, z, soil);
                    put(x, f + 1, z, v == 0 ? sprouts : moss);
                }
            }
            // The tree: a tall trunk, four short boughs and a crown under the vault.
            var log = ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState();
            for (int y = 1; y <= 6; y++) put(cx, f + y, cz, log);
            for (var d : Direction.Plane.HORIZONTAL) for (int k = 1; k <= 2; k++)
                put(cx + d.getStepX() * k, f + 5, cz + d.getStepZ() * k, log.setValue(RotatedPillarBlock.AXIS, d.getAxis()));
            var leaves = ModBlocks.SMART_CRIMSON_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int y = 5; y <= 8; y++) for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                int r2 = dx * dx + dz * dz, max = y == 5 ? 10 : y == 6 ? 17 : y == 7 ? 10 : 4;
                if (r2 <= max && roll(0, cx + dx, cz + dz, 131 + y, 6) != 0) putIfAir(cx + dx, f + y, cz + dz, leaves);
            }
            for (int[] c : new int[][] {{3, 2}, {-2, 3}, {-3, -2}, {2, -3}, {4, 0}, {0, -4}})
                strand(cx + c[0], f + 5, cz + c[1], 2);
            // Light pours on the crown as if through a crack in the vault.
            var shaft = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);
            for (int dx = -3; dx <= 3; dx += 3) for (int dz = -3; dz <= 3; dz += 3) putIfAir(cx + dx, f + 8, cz + dz, shaft);
            // Benches facing the tree and lantern posts along the paths.
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
                detail(room, sx * 5, 1, sz * 3, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, sx < 0 ? Direction.WEST : Direction.EAST));
                detail(room, sx * 5, 1, sz * 4, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, sx < 0 ? Direction.WEST : Direction.EAST));
                detail(room, sx * 3, 1, sz * 6, ModBlocks.SMART_CRIMSON_FENCE.get().defaultBlockState());
                detail(room, sx * 3, 2, sz * 6, Blocks.LANTERN.defaultBlockState());
            }
        }
        /** Sala de las Palancas: a rune mosaic, four pillars, cornices that hide the wiring, the lever gate and the hidden vault lever. */
        void leversRoom(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z(), hx = room.width() / 2, hz = room.length() / 2;
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -hz + 1; dz <= hz - 1; dz++) {
                if (cut(room, dx, dz)) continue;
                int d = Math.abs(dx) + Math.abs(dz);
                if (d == 3 || d == 6 && (dx == 0 || dz == 0)) put(cx + dx, f, cz + dz, rune);
                else if (d < 6 && Math.floorMod(dx + dz, 2) == 0) put(cx + dx, f, cz + dz, ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
            }
            put(cx, f + 1, cz, floor);
            put(cx, f + 2, cz, ModBlocks.SMART_CRYSTAL.get().defaultBlockState());
            for (var d : Direction.Plane.HORIZONTAL) {
                put(cx + d.getStepX(), f, cz + d.getStepZ(), ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState());
                put(cx + d.getStepX(), f + 1, cz + d.getStepZ(), ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState());
            }
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
                for (int y = 1; y < room.height(); y++) put(cx + sx * 4, f + y, cz + sz * 4, y == 3 ? rune : pillar);
                strand(cx + sx * 4, f + room.height() - 1, cz + sz * 5, 3);
            }
            // Cornices along both side walls hide the redstone grooves above the lintels.
            for (int side : new int[] {-1, 1}) for (int dz = -4; dz <= 4; dz++)
                put(cx + side * (hx - 1), f + 4, cz + dz, ModBlocks.SMART_ANCIENT_STAIRS.get().defaultBlockState()
                        .setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
            for (Gate gate : RUINS_GATES) gate(gate);
            // A curtain of crimson leaves hides the vault lever; a second bush is only a decoy.
            var leaves = ModBlocks.SMART_CRIMSON_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            var hidden = RUINS_GATES.get(1).lever();
            for (int bush : new int[] {hidden.getZ(), cz + 3}) {
                int wallX = hidden.getX();
                put(wallX - 1, hidden.getY(), bush, leaves);
                put(wallX, hidden.getY(), bush - 1, leaves);
                put(wallX, hidden.getY(), bush + 1, leaves);
                put(wallX - 1, hidden.getY(), bush - 1, leaves);
                if (bush != hidden.getZ()) put(wallX, hidden.getY(), bush, leaves);
                strand(wallX - 1, hidden.getY() - 1, bush, 1);
            }
        }
        /** Iron door, lever, decoys and the redstone groove (inside the wall line, one block over the lintel). */
        void gate(Gate g) {
            var d = g.door();
            var iron = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, g.inward()).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            put(d, iron.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            put(d.above(), iron.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            put(d.above(2), stone);
            var wire = Blocks.REDSTONE_WIRE.defaultBlockState().setValue(RedStoneWireBlock.NORTH, RedstoneSide.SIDE).setValue(RedStoneWireBlock.SOUTH, RedstoneSide.SIDE);
            for (int z = Math.min(d.getZ(), g.lever().getZ()); z <= Math.max(d.getZ(), g.lever().getZ()); z++) put(d.getX(), d.getY() + 3, z, wire);
            var lever = Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, g.inward());
            put(g.lever(), lever);
            for (var decoy : g.decoys()) put(decoy, lever);
        }
        /** Main path tiles of the rune bridge (offsets from the room centre); they glow. */
        static final int[][] BRIDGE_PATH = {
                {5, 0}, {4, 0}, {3, 0}, {3, -1}, {3, -2}, {3, -3}, {3, -4}, {3, -5}, {2, -5}, {1, -5}, {0, -5}, {-1, -5},
                {-1, -4}, {-1, -3}, {-1, -2}, {-1, -1}, {-1, 0}, {-1, 1}, {-1, 2}, {-1, 3}, {-1, 4}, {-2, 4}, {-3, 4},
                {-3, 3}, {-3, 2}, {-3, 1}, {-3, 0}, {-3, -1}, {-3, -2}, {-4, -2}, {-5, -2}};
        /** Dead-end branches: plain stone, they lead nowhere. */
        static final int[][] BRIDGE_DECOYS = {
                {2, 0}, {1, 0}, {3, -6}, {3, -7}, {0, 2}, {1, 2}, {2, 2}, {2, 3}, {2, 4}, {2, 5}, {-1, 5}, {-1, 6},
                {-3, -3}, {-3, -4}, {-3, -5}, {-3, 5}, {-3, 6}};
        /**
         * Puente de las Runas: raised landings on both sides of a pool of Smart water, joined by stepping stones on
         * columns. Only the glowing tiles reach the far side; whoever falls climbs the ladders back to the start.
         */
        void bridge(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z(), hx = room.width() / 2, hz = room.length() / 2;
            var water = ModBlocks.SMART_WATER.get().defaultBlockState();
            var stairs = ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState();
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -hz + 1; dz <= hz - 1; dz++) {
                if (cut(room, dx, dz)) continue;
                int x = cx + dx, z = cz + dz, ax = Math.abs(dx);
                put(x, f - 1, z, stone);
                if (ax <= 5) { put(x, f, z, water); continue; }
                Direction up = dx > 0 ? Direction.WEST : Direction.EAST;
                if (Math.abs(dz) <= 1 && ax >= 7) {
                    // Three-wide stair from the doorway up to the landing.
                    if (ax == 8) put(x, f + 1, z, stairs.setValue(StairBlock.FACING, up));
                    else if (ax == 7) { put(x, f + 1, z, floor); put(x, f + 2, z, stairs.setValue(StairBlock.FACING, up)); }
                } else {
                    put(x, f + 1, z, floor);
                    put(x, f + 2, z, floorStone(0, x, z));
                }
            }
            for (int[] c : BRIDGE_PATH) stepping(cx + c[0], f, cz + c[1], rune);
            for (int[] c : BRIDGE_DECOYS) stepping(cx + c[0], f, cz + c[1], roll(0, c[0], c[1], 137, 3) == 0
                    ? ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState() : ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
            // Ladders out of the pool, only on the starting side.
            for (int dz : new int[] {-6, 6}) for (int y = f; y <= f + 2; y++)
                put(cx + 5, y, cz + dz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST)
                        .setValue(LadderBlock.WATERLOGGED, y == f));
            // Columns on the landings' corners.
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1})
                for (int y = 3; y < room.height(); y++) put(cx + sx * 8, f + y, cz + sz * 6, y == 5 ? rune : pillar);
        }
        void stepping(int x, int f, int z, BlockState top) {
            put(x, f, z, pillar);
            put(x, f + 1, z, pillar);
            put(x, f + 2, z, top);
        }
        /** Tesoro de Mitrox: his seat between gold, a green carpet and the stolen goods. */
        void vault(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z(), hx = room.width() / 2;
            put(cx + hx - 1, f + 1, cz, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
            for (int side : new int[] {-1, 1}) {
                put(cx + hx, f + 1, cz + side, Blocks.GOLD_BLOCK.defaultBlockState());
                put(cx + hx, f + 3, cz + side, rune);
                put(cx - hx + 1, f + 1, cz + side * 3, Blocks.BARREL.defaultBlockState());
            }
            put(cx + hx, f + 2, cz, Blocks.GOLD_BLOCK.defaultBlockState());
            for (int dx = -hx + 1; dx <= hx - 2; dx++) putIfAir(cx + dx, f + 1, cz, Blocks.GREEN_CARPET.defaultBlockState());
            put(cx, f + room.height() - 1, cz, Blocks.CHAIN.defaultBlockState());
            put(cx, f + room.height() - 2, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        void exitRoom(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
                detail(room, sx * (hx - 1), room.height() - 1, sz * (hz - 1), Blocks.COBWEB.defaultBlockState());
                detail(room, sx * (hx - 1), 1, sz * (hz - 1), ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState());
            }
            put(room.x(), room.floor() + room.height() - 1, room.z() + 2, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            detail(room, -hx + 1, 1, 0, Blocks.BONE_BLOCK.defaultBlockState());
        }
        Well wellIn(Room room, boolean arrival) {
            for (var w : layout.wells()) if ((arrival ? w.level() == room.level() - 1 : w.level() == room.level()) && room.contains(w.x(), w.z())) return w;
            return null;
        }
        void wellRoom(Room room) {
            var w = wellIn(room, false); if (w == null) return;
            winch(room, w.x(), w.z());
        }
        /** A decoy: the same rim and winch as the real well, but the shaft is choked with rubble and a broken rope. */
        void dryWell(Room room) {
            int f = room.floor(), wx = room.x(), wz = room.z();
            winch(room, wx, wz);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                put(wx + dx, f, wz + dz, (roll(room.level(), wx + dx, wz + dz, 139, 3) == 0 ? ModBlocks.SMART_BROKEN_PAVEMENT : ModBlocks.SMART_ASH).get().defaultBlockState());
            put(wx, f + 3, wz, Blocks.CHAIN.defaultBlockState());
            put(wx, f + 1, wz, Blocks.COBWEB.defaultBlockState());
            put(wx + 1, f + 1, wz - 1, Blocks.BONE_BLOCK.defaultBlockState());
        }
        void winch(Room room, int wx, int wz) {
            int f = room.floor();
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) put(wx + dx, f + 1, wz + dz, ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState());
            // Crimson winch: two posts, a beam, and a lantern standing on it.
            for (int side : new int[] {-3, 3}) for (int y = 1; y <= 3; y++)
                put(wx + side, f + y, wz, ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState());
            for (int dx = -3; dx <= 3; dx++) put(wx + dx, f + 4, wz, ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
            put(wx, f + 5, wz, (room.level() >= 3 ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState());
            put(wx - 3, f + 5, wz, Blocks.CHAIN.defaultBlockState());
            put(wx + 3, f + 1, wz + 1, Blocks.CAULDRON.defaultBlockState());
        }
        void arrival(Room room) {
            var w = wellIn(room, true); if (w == null) return;
            int f = room.floor(), wx = w.x(), wz = w.z(), top = f + room.height() - 1;
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
                for (int y = 1; y <= 2; y++) put(wx + sx * 4, f + y, wz + sz * 4, pillar);
                put(wx + sx * 4, f + 3, wz + sz * 4, (room.level() >= 3 ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState());
            }
            // Wet, overgrown ground around the pool; growth hangs around the hole in the ceiling.
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 4 || Math.abs(dx) == 4 && Math.abs(dz) == 4) continue;
                if (roll(room.level(), wx + dx, wz + dz, 61, 3) != 0) continue;
                put(wx + dx, f, wz + dz, ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState());
                put(wx + dx, f + 1, wz + dz, ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState());
            }
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2 || roll(room.level(), wx + dx, wz + dz, 67, 2) != 0) continue;
                if (room.level() >= 3) { put(wx + dx, top, wz + dz, Blocks.COBWEB.defaultBlockState()); continue; }
                int length = 1 + roll(room.level(), wx + dx, wz + dz, 71, 3);
                for (int n = 0; n < length; n++) put(wx + dx, top - n, wz + dz, ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState()
                        .setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, n == length - 1));
            }
        }
        void garden(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor();
            // A dead crimson tree in the middle, its canopy above head height.
            for (int y = 1; y <= 4; y++) put(room.x(), f + y, room.z(), ModBlocks.SMART_CRIMSON_LOG.get().defaultBlockState());
            var leaves = ModBlocks.SMART_CRIMSON_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 4; y <= 6; y++) {
                int d = Math.abs(dx) + Math.abs(dz);
                if (y < room.height() && d <= (y == 6 ? 1 : 3) && !(dx == 0 && dz == 0 && y == 4) && roll(room.level(), room.x() + dx, room.z() + dz, y, 7) != 0)
                    putIfAir(room.x() + dx, f + y, room.z() + dz, leaves);
            }
            for (int dx = -2; dx <= 2; dx += 4) for (int dz = -2; dz <= 2; dz += 4)
                for (int n = 0; n < 2; n++) putIfAir(room.x() + dx, f + 3 - n, room.z() + dz, ModBlocks.SMART_CRIMSON_VINES.get().defaultBlockState()
                        .setValue(net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock.TIP, n == 1));
            // Planters of fractured soil with moss and sprouts; low, so every path stays open.
            for (int dx = -hx + 2; dx <= hx - 2; dx++) for (int dz = -hz + 2; dz <= hz - 2; dz++) {
                if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2 || reserved(room, room.x() + dx, room.z() + dz)) continue;
                int v = roll(room.level(), room.x() + dx, room.z() + dz, 73, 9);
                if (v > 3) continue;
                put(room.x() + dx, f, room.z() + dz, ModBlocks.SMART_FRACTURED_SOIL.get().defaultBlockState());
                if (v == 0) put(room.x() + dx, f + 1, room.z() + dz, ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState());
                else if (v == 1) put(room.x() + dx, f + 1, room.z() + dz, ModBlocks.SMART_CRIMSON_SPROUTS.get().defaultBlockState());
            }
            for (int side : new int[] {-1, 1}) {
                detail(room, side * (hx - 2), 1, 0, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                detail(room, side * (hx - 2), 1, 1, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                detail(room, 0, 1, side * (hz - 2), ModBlocks.SMART_CRIMSON_FENCE.get().defaultBlockState());
                detail(room, 0, 2, side * (hz - 2), Blocks.LANTERN.defaultBlockState());
            }
        }
        void crystals(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor();
            var crystal = ModBlocks.SMART_CRYSTAL.get().defaultBlockState();
            var fractured = ModBlocks.SMART_FRACTURED_CRYSTAL.get().defaultBlockState();
            for (int dx = -hx + 2; dx <= hx - 2; dx++) for (int dz = -hz + 2; dz <= hz - 2; dz++) {
                int x = room.x() + dx, z = room.z() + dz, v = roll(room.level(), x, z, 79, 14);
                if (reserved(room, x, z)) continue;
                boolean edge = Math.abs(dx) >= hx - 3 || Math.abs(dz) >= hz - 3;
                if (v < 3) put(x, f, z, ModBlocks.SMART_CRUST.get().defaultBlockState());
                if (edge && v < 4 || !edge && v == 0 && (Math.abs(dx) + Math.abs(dz)) % 3 == 0) detail(room, dx, 1, dz, v % 2 == 0 ? crystal : fractured);
            }
            // Geode columns: fractured stone crowned with a crystal.
            for (int dx : new int[] {-hx / 2, hx / 2}) for (int dz : new int[] {-hz / 2, hz / 2}) {
                int height = 2 + roll(room.level(), dx, dz, 83, 2);
                for (int y = 1; y <= height; y++) detail(room, dx, y, dz, ModBlocks.SMART_CRUST.get().defaultBlockState());
                detail(room, dx, height + 1, dz, crystal);
            }
        }
        void machines(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            var pipe = ModBlocks.SMART_PIPE.get().defaultBlockState();
            // Conduits run along both long walls above head height, with risers to the floor.
            for (int side : new int[] {-1, 1}) {
                for (int dz = -hz + 2; dz <= hz - 2; dz++) detail(room, side * (hx - 1), 4, dz, pipe);
                for (int dz = -hz + 3; dz <= hz - 3; dz += 5) {
                    for (int y = 1; y <= 3; y++) detail(room, side * (hx - 1), y, dz, pipe);
                    detail(room, side * (hx - 2), 1, dz, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
                    detail(room, side * (hx - 2), 1, dz + 2, Blocks.IRON_BARS.defaultBlockState());
                }
            }
            // A resonator core on a plinth, fenced by iron, and scrap around it.
            detail(room, 0, 1, 0, floor); detail(room, 0, 2, 0, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0)
                detail(room, dx, 1, dz, ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState());
            for (int dz : new int[] {-hz / 2, hz / 2}) {
                detail(room, -2, 1, dz, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
                detail(room, -2, 2, dz, Blocks.CHAIN.defaultBlockState());
                detail(room, 2, 1, dz, Blocks.BARREL.defaultBlockState());
                detail(room, 3, 1, dz, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState());
            }
            for (int dz : new int[] {-hz / 2, 0, hz / 2}) for (int y = room.height() - 1; y >= room.height() - 3; y--)
                detail(room, 0, y, dz + 2, Blocks.CHAIN.defaultBlockState());
        }
        void fountain(Room room) {
            int f = room.floor(), cx = room.x(), cz = room.z();
            var water = ModBlocks.SMART_WATER.get().defaultBlockState();
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d <= 2) { put(cx + dx, f - 1, cz + dz, stone); put(cx + dx, f, cz + dz, water); }
                else put(cx + dx, f + 1, cz + dz, ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState());
            }
            // The spout is a Smart conduit that glows with the same water.
            put(cx, f, cz, floor);
            for (int y = 1; y <= 3; y++) put(cx, f + y, cz, ModBlocks.SMART_PIPE.get().defaultBlockState());
            put(cx, f + 4, cz, ModBlocks.SMART_CRYSTAL.get().defaultBlockState());
            for (int side : new int[] {-1, 1}) for (int k : new int[] {-1, 1}) {
                detail(room, side * 6, 1, k * 2, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                detail(room, k * 2, 1, side * 6, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.NORTH : Direction.SOUTH));
            }
            chandelier(room, 0, 0, 0);
        }
        void banquet(Room room) {
            int hz = room.length() / 2;
            var table = ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            for (int dz = -hz + 4; dz <= hz - 4; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    detail(room, dx, 1, dz, table);
                }
                int v = roll(room.level(), room.x(), room.z() + dz, 89, 6);
                if (v == 0) detail(room, 0, 2, dz, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, room.level() <= 2));
                else if (v == 1) detail(room, 0, 2, dz, Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 2 + roll(room.level(), 0, dz, 97, 4)));
                else if (v == 2) detail(room, -1, 2, dz, Blocks.FLOWER_POT.defaultBlockState());
                if (Math.floorMod(dz, 2) == 0) for (int side : new int[] {-1, 1})
                    detail(room, side * 2, 1, dz, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
            }
            // Head of the table: a high seat against the far wall.
            detail(room, 0, 1, hz - 2, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
            detail(room, 0, 2, hz - 1, rune);
            chandelier(room, 0, -hz / 2, room.level() >= 3 ? 1 : 0);
            chandelier(room, 0, hz / 2, room.level() >= 3 ? 1 : 0);
        }
        void library(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (var p : libraryWalls(layout, room)) {
                int dx = p.getX(), dz = p.getZ();
                for (int y = 1; y <= 4; y++) detail(room, dx, y, dz, Blocks.BOOKSHELF.defaultBlockState());
                if (roll(room.level(), room.x() + dx, room.z() + dz, 101, 7) != 0) detail(room, dx, 5, dz, ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState());
            }
            for (int side : new int[] {-1, 1}) {
                detail(room, side * (hx - 2), 1, 0, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, side < 0 ? Direction.EAST : Direction.WEST));
                detail(room, side * (hx - 3), 5, hz - 3, Blocks.COBWEB.defaultBlockState());
                detail(room, side * (hx - 3), 6, -hz + 3, Blocks.COBWEB.defaultBlockState());
            }
            chandelier(room, 0, 0, room.level() >= 3 ? 1 : 0);
            if (room.length() >= 25) { chandelier(room, 0, -7, 1); chandelier(room, 0, 7, 1); }
        }
        /** Hanging ring of lamps; {@code sparse} keeps only two of its four lamps. */
        void chandelier(Room room, int dx, int dz, int sparse) {
            int x = room.x() + dx, z = room.z() + dz, f = room.floor(), beam = f + room.height() - 2;
            put(x, beam + 1, z, Blocks.CHAIN.defaultBlockState());
            put(x, beam, z, floor);
            int k = 0;
            for (var direction : Direction.Plane.HORIZONTAL) {
                for (int length = 1; length <= 2; length++) {
                    var p = new BlockPos(x, beam, z).relative(direction, length);
                    put(p, floor);
                    put(p.above(), ModBlocks.SMART_POLISHED_STONE_SLAB.get().defaultBlockState());
                }
                if (sparse == 0 || k++ % 2 == 0) put(new BlockPos(x, beam - 1, z).relative(direction, 2), lamp(room.level()));
            }
        }
        void prison(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int side : new int[] {-1, 1}) {
                int front = side * (hx - 5), back = side * (hx - 1);
                for (int center = -hz + 4; center <= hz - 4; center += 6) {
                    // Five-wide cells flank the central gallery. Each has a walkable broken gate.
                    for (int z = center - 2; z <= center + 2; z++) for (int y = 1; y <= 4; y++) {
                        if (Math.abs(z - center) == 2) {
                            for (int x = Math.min(front, back); x <= Math.max(front, back); x++) detail(room, x, y, z, stone);
                        } else if (z != center || y >= 3) {
                            detail(room, front, y, z, Blocks.IRON_BARS.defaultBlockState()
                                    .setValue(IronBarsBlock.NORTH, y >= 3 || z == center - 1)
                                    .setValue(IronBarsBlock.SOUTH, y >= 3 || z == center + 1));
                        }
                    }
                    for (int z : new int[] {center - 2, center + 2}) {
                        for (int y = 1; y <= 4; y++) detail(room, front, y, z, pillar);
                        detail(room, front - side, 1, z, ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState()
                                .setValue(StairBlock.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                    }
                    for (int x = Math.min(front, back); x <= Math.max(front, back); x++) for (int z = center - 2; z <= center + 2; z++)
                        detail(room, x, 5, z, topSlab);
                    int bed = side * (hx - 2);
                    detail(room, bed, 1, center, Blocks.RED_WOOL.defaultBlockState());
                    detail(room, bed, 1, center + 1, ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState());
                    detail(room, bed - side, 1, center - 1, Blocks.CAULDRON.defaultBlockState());
                    detail(room, bed, 3, center - 1, Blocks.CHAIN.defaultBlockState());
                    if (roll(room.level(), bed, center, 103, 3) == 0) detail(room, bed, 1, center - 1, Blocks.BONE_BLOCK.defaultBlockState());
                    for (int z = center - 1; z <= center + 1; z++) detail(room, front - side, 0, z, floor);
                    // A guaranteed one-block cell doorway keeps every cell reachable.
                    for (int y = 1; y <= 2; y++) detail(room, front, y, center, air);
                }
            }
            chandelier(room, 0, 0, 1);
            for (int z = -hz + 2; z <= hz - 2; z++) for (int x = -2; x <= 2; x++)
                detail(room, x, 0, z, Math.abs(x) == 2 ? floor : ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
        }
        /** Sunken throne hall with a gallery all round, a grand stair, cocoons and the throne under the west gallery. */
        void throne(Room room) {
            int hx = room.width() / 2, hz = room.length() / 2, f = room.floor(), bottom = f - THRONE_SINK, cx = room.x(), cz = room.z();
            // Gallery ring at the door level, three blocks deep, with a parapet.
            for (int dx = -hx + 1; dx <= hx - 1; dx++) for (int dz = -hz + 1; dz <= hz - 1; dz++) {
                int edge = Math.max(Math.abs(dx) - (hx - 4), Math.abs(dz) - (hz - 4));
                if (edge < 1) continue;
                put(cx + dx, f, cz + dz, ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
                put(cx + dx, f - 1, cz + dz, topSlab);
                boolean stairGap = dx == hx - 3 && Math.abs(dz) <= 2;
                if (edge == 1 && !stairGap) put(cx + dx, f + 1, cz + dz, ModBlocks.SMART_ANCIENT_WALL.get().defaultBlockState());
            }
            // Grand stair from the east gallery down to the hall floor.
            for (int k = 1; k <= 5; k++) for (int dz = -2; dz <= 2; dz++) {
                int x = cx + hx - 3 - k;
                put(x, f - k, cz + dz, ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                for (int y = bottom; y < f - k; y++) put(x, y, cz + dz, floor);
                for (int y = f - k + 1; y <= f + 3; y++) put(x, y, cz + dz, air);
            }
            // Giant columns from the hall floor to the ceiling, with rune bands.
            for (int dx = -hx + 6; dx <= hx - 6; dx += 6) for (int side : new int[] {-1, 1}) {
                int z = cz + side * (hz - 4);
                for (int y = bottom + 1; y < f; y++) put(cx + dx, y, z, (y - bottom) % 4 == 2 ? rune : pillar);
            }
            // Royal runner from the foot of the stair to the dais.
            for (int dx = -hx + 12; dx <= hx - 9; dx++) for (int dz = -1; dz <= 1; dz++)
                put(cx + dx, bottom + 1, cz + dz, (Math.abs(dz) == 1 ? Blocks.LIME_CARPET : Blocks.GREEN_CARPET).defaultBlockState());
            // Stepped dais against the west wall, an aisle behind it to the exit.
            int back = cx - hx + 3;
            for (int tier = 0; tier < 3; tier++) {
                int depth = 7 - tier * 2, half = 5 - tier * 2;
                for (int x = back; x < back + depth; x++) for (int dz = -half; dz <= half; dz++) {
                    put(x, bottom + 1 + tier, cz + dz, tier == 2 ? ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState() : floor);
                    if (x == back + depth - 1 && Math.abs(dz) <= 1)
                        put(x + 1, bottom + 1 + tier, cz + dz, ModBlocks.SMART_POLISHED_STONE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
                }
            }
            int seat = bottom + 4;
            put(back + 1, seat, cz, ModBlocks.SMART_CRIMSON_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
            for (int side : new int[] {-1, 1}) put(back + 1, seat, cz + side, ModBlocks.SMART_CRIMSON_SLAB.get().defaultBlockState());
            put(back, seat, cz, pillar); put(back, seat + 1, cz, rune);
            for (int side : new int[] {-1, 1}) { put(back, seat, cz + side, pillar); put(back, seat + 1, cz + side, Blocks.GOLD_BLOCK.defaultBlockState()); }
            // Red resonators flank the dais like braziers; soul lamps under the gallery.
            for (int side : new int[] {-1, 1}) {
                put(back + 6, bottom + 1, cz + side * 6, floor);
                put(back + 6, bottom + 2, cz + side * 6, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
                for (int dz = -hz + 6; dz <= hz - 6; dz += 8) put(cx + side * (hx - 3), f - 2, cz + dz, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
            // Cocoons of silk hang from the vault, away from the centre left free for the fight.
            for (int[] c : new int[][] {{-8, -12}, {8, 12}, {12, -9}, {-4, 13}, {14, 4}}) {
                int x = cx + c[0], z = cz + c[1], top = f + room.height() - 1;
                put(x, top, z, Blocks.CHAIN.defaultBlockState());
                for (int y = top - 1; y >= top - 3; y--) put(x, y, z, Blocks.WHITE_WOOL.defaultBlockState());
                for (var d : Direction.Plane.HORIZONTAL) put(new BlockPos(x, top - 2, z).relative(d), Blocks.COBWEB.defaultBlockState());
            }
            for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1})
                put(cx + sx * (hx - 1), bottom + 1, cz + sz * (hz - 1), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
            if (layout.renewed()) royalHall(room, hx, hz, f, bottom, cx, cz, back);
            // The way out: an opening in the west wall behind the throne.
            for (int y = bottom + 1; y <= bottom + 3; y++) put(cx - hx, y, EXIT_Z, air);
        }
        /**
         * The renewed throne hall (entered only from the east): a guarded entrance at the head of the stair, a carpet
         * across the gallery, a glowing rune circle where the fight is, braziers down both sides, bones at the foot
         * of the dais and rune pilasters with a gold lintel framing the way out behind the throne.
         */
        void royalHall(Room room, int hx, int hz, int f, int bottom, int cx, int cz, int back) {
            var lantern = Blocks.SOUL_LANTERN.defaultBlockState();
            // Entrance: two posts with lanterns on the parapet either side of the stair, and a carpet to the door.
            for (int side : new int[] {-1, 1}) {
                put(cx + hx - 3, f + 1, cz + side * 3, pillar); put(cx + hx - 3, f + 2, cz + side * 3, rune);
                put(cx + hx - 3, f + 3, cz + side * 3, lantern);
            }
            for (int x = cx + hx - 2; x <= cx + hx - 1; x++) for (int dz = -1; dz <= 1; dz++)
                put(x, f + 1, cz + dz, (dz == 0 ? Blocks.GREEN_CARPET : Blocks.LIME_CARPET).defaultBlockState());
            // The rune circle in the floor where he grows and the fight begins.
            int rx = cx + 2;
            for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(d - 7) < 0.5) put(rx + dx, bottom, cz + dz, rune);
            }
            // Braziers down both long sides of the hall.
            for (int x = cx - hx + 15; x <= cx + hx - 9; x += 6) for (int side : new int[] {-1, 1}) {
                int z = cz + side * (hz - 8);
                put(x, bottom + 1, z, pillar); put(x, bottom + 2, z, ModBlocks.SMART_RESONATOR.get().defaultBlockState());
            }
            // Bones and skulls of those who came before, at the foot of the dais.
            int foot = back + 9;
            for (int side : new int[] {-1, 1}) {
                put(foot, bottom + 1, cz + side * 5, Blocks.BONE_BLOCK.defaultBlockState());
                put(foot + 1, bottom + 1, cz + side * 4, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, side < 0 ? 5 : 3));
                put(foot - 1, bottom + 1, cz + side * 6, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, 4));
            }
            // Rune pilasters and a gold lintel round the way out behind the throne.
            for (int y = bottom + 1; y <= bottom + 5; y++) for (int side : new int[] {-1, 1}) put(cx - hx, y, EXIT_Z + side * 2, rune);
            for (int dz = -1; dz <= 1; dz++) put(cx - hx, bottom + 5, EXIT_Z + dz, Blocks.GOLD_BLOCK.defaultBlockState());
        }
    }
}

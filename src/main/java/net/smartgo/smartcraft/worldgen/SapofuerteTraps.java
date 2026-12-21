package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.entity.ModEntities;

/**
 * Piso 3, Las Trampas: the floor that kills. The maze stays, but its corridors and halls hide traps and two hard
 * puzzles. Only the Sapofuertes with the new plan have them ({@link SmartUndergroundDungeon.Layout#deep}).
 *
 * <ul>
 *   <li><b>Fosas de Darkgocum</b>: one floor tile of a corridor, identical to the rest, drops the 3 x 3 floor of the
 *       cell into a pit with two blocks of Darkgocum (Wither II inside the Sapofuerte, and it drowns). The only way out
 *       is a ladder at the far end, under a trapdoor.</li>
 *   <li><b>Puente de los Pistones</b>: a 1-wide walkway over a Darkgocum gorge; pistons in the walls fire in a wave
 *       and throw whoever is beside them off the bridge. It guards a branch of the maze with a reward chest.</li>
 *   <li><b>Cofres mímico</b>: trapped chests in dead ends that blow up when opened (they hurt, they break nothing).
 *       The tell: a broken tile in front of them, explained by a sign on Piso 2.</li>
 *   <li><b>Pasillos de Flechas</b>: a tripwire at ankle height and dispensers in the walls that fire a volley.</li>
 *   <li><b>El Foso de la Sapogang</b>: a hall with a reward chest on a pedestal; the mosaic around it drops into a
 *       sealed arena under Piso 3 where three waves of Smart mobs come. When they are dead, a metal wall opens onto an
 *       improved chest and a ladder that climbs back to Piso 3 (never a shortcut down).</li>
 *   <li><b>Cerradura de las Cuatro Runas</b>: the well room of Piso 3 is sealed by metal walls. Four levers in four far
 *       halls open it, pulled in the order of the number of banners in each hall. A wrong lever resets them all and
 *       rains arrows on whoever pulled it.</li>
 *   <li><b>Sala del Eco</b>: four bells ring a sequence of five; repeat it on the pressure plates. A mistake drops the
 *       floor under the plates into a Darkgocum pit; getting it right opens a metal cage with an improved chest.</li>
 * </ul>
 *
 * <p>Everything is server-driven (no redstone wiring), indestructible like the rest of the Sapofuerte, and planned
 * from the layout's seed with its own random source, so it changes nothing else in the complex. Plan positions are
 * local, with y relative to the Piso 3 floor.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteTraps {
    private SapofuerteTraps() {}

    /** The maze floor (code level) of the traps: Piso 3. */
    public static final int LEVEL = 2;
    public static final int PITS = 6, VOLLEYS = 3;
    /** Ticks a dropped floor stays open. */
    public static final int DROP_OPEN = 60;
    /** Bridge pistons: a wave every PERIOD, one piston every STEP, each held out HOLD ticks. */
    public static final int PISTON_PERIOD = 72, PISTON_STEP = 8, PISTON_HOLD = 10;
    public static final double PISTON_PUSH = 0.8;
    public static final int VOLLEY_ARROWS = 3, VOLLEY_COOLDOWN = 80;
    public static final double ARROW_DAMAGE = 3.0;
    public static final float MIMIC_POWER = 3.0F;
    public static final int ARENA_DELAY = 40, WAVE_GAP = 60, ARENA_RESET = 200, WAVES = 3;
    public static final int ECHO_LENGTH = 5, ECHO_NOTE = 16, ECHO_TIMEOUT = 30 * 20, ECHO_COOLDOWN = 100, ECHO_RESET = 60 * 20;
    static final String MOB_TAG = "smartcraft_sapofuerte_foso", FIRED = "SmartcraftMimicFired";

    public enum Kind { PIT, BRIDGE, VOLLEY, MIMIC, ARENA, LOCK, ECHO }
    /** Where to stand to see a trap (for commands and tests). */
    public record Spot(Kind kind, BlockPos rel) {}

    public record Drop(List<BlockPos> tiles, Set<BlockPos> triggers) {}
    public record Pusher(BlockPos piston, BlockPos power, BlockPos head, Direction push, BlockPos tile, int order) {}
    public record Shooter(BlockPos pos, Direction facing) {}
    public record Volley(List<BlockPos> wire, List<Shooter> shooters) {}
    public record Arena(int drop, List<BlockPos> gate, BlockPos hatch, List<BlockPos> spawns, BlockPos min, BlockPos max) {}
    public record Lock(List<BlockPos> levers, List<BlockPos> gate) {}
    public record Echo(List<BlockPos> bells, List<BlockPos> plates, int drop, List<BlockPos> cage, BlockPos min, BlockPos max) {}
    public record Box(int x1, int y1, int z1, int x2, int y2, int z2) {
        public boolean contains(int x, int y, int z) { return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2; }
    }
    public record Plan(Map<BlockPos, BlockState> blocks, List<Drop> drops, List<Pusher> pushers, List<Volley> volleys,
                       Set<BlockPos> mimics, @Nullable Arena arena, @Nullable Lock lock, @Nullable Echo echo,
                       Map<BlockPos, ResourceLocation> loot, Map<BlockPos, List<String>> notes, List<Box> underground,
                       Set<BlockPos> mechanisms, List<Spot> spots) {}

    private static final com.google.common.cache.Cache<Long, Plan> PLANS = SmartWorldgenCache.bounded(32);
    /** The traps of a complex with the new plan (null for old ones). */
    @Nullable public static Plan plan(SmartUndergroundDungeon.Layout layout) {
        if (!layout.deep()) return null;
        return SmartWorldgenCache.get(PLANS, layout.seed(), () -> new Builder(layout).build());
    }

    // ================================================================== plan
    /** Every planned block, in local coordinates with unrotated states (called by the slice, after everything else). */
    static void plan(SmartUndergroundDungeon.Layout layout, BiConsumer<BlockPos, BlockState> put) {
        var plan = plan(layout);
        if (plan == null) return;
        int f = layout.floor(LEVEL);
        for (var e : plan.blocks().entrySet()) put.accept(e.getKey().above(f), e.getValue());
    }

    /** Whether a local position is in a pit, the gorge or the arena under Piso 3 (they count as Piso 3). */
    public static boolean containsLocal(SmartUndergroundDungeon.Layout layout, BlockPos p) {
        if (!layout.deep()) return false;
        int y = p.getY() - layout.floor(LEVEL);
        if (y >= 0 || y < -14) return false;
        var plan = plan(layout);
        for (var box : plan.underground()) if (box.contains(p.getX(), y, p.getZ())) return true;
        return false;
    }

    /** The moving parts (piston heads and the blocks that power them): protected whatever they look like now. */
    public static boolean mechanism(ServerLevel level, SmartUndergroundDungeon.Site site, BlockPos pos) {
        var plan = plan(site.layout());
        if (plan == null) return false;
        return plan.mechanisms().contains(site.local(pos).below(site.layout().floor(LEVEL)));
    }

    /** Loot of the chests the traps add, and the text of their signs. */
    public static void initialize(WorldGenLevel level, BlockPos pos, SmartUndergroundDungeon.Site site) {
        var plan = plan(site.layout());
        if (plan == null) return;
        var rel = site.local(pos).below(site.layout().floor(LEVEL));
        var table = plan.loot().get(rel);
        if (table != null && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) chest.setLootTable(table, site.layout().seed() ^ pos.asLong());
        var lines = plan.notes().get(rel);
        if (lines != null && level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            var text = new SignText().setColor(net.minecraft.world.item.DyeColor.LIME).setHasGlowingText(true);
            for (int i = 0; i < lines.size() && i < 4; i++) text = text.setMessage(i, Component.literal(lines.get(i)));
            var tag = new net.minecraft.nbt.CompoundTag();
            SignText.DIRECT_CODEC.encodeStart(NbtOps.INSTANCE, text).result().ifPresent(t -> tag.put("front_text", t));
            tag.putBoolean("is_waxed", true);
            sign.load(tag);
        }
    }

    private static BlockState metal() { return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState(); }
    private static BlockState bricks() { return ModBlocks.SMART_ANCIENT_BRICKS.get().defaultBlockState(); }
    private static BlockState polished() { return ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState(); }
    private static BlockState air() { return Blocks.AIR.defaultBlockState(); }
    private static BlockState gocum() { return ModBlocks.DARKGOCUM.get().defaultBlockState(); }

    private static final class Builder {
        final SmartUndergroundDungeon.Layout layout; final int f; final RandomSource random;
        final SmartUndergroundDungeon.Maze maze; final int p, n, x0, z0;
        final int[] roomOf; final boolean[] blocked;
        final List<SmartUndergroundDungeon.Room> rooms;
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        final List<Drop> drops = new ArrayList<>(); final List<Pusher> pushers = new ArrayList<>();
        final List<Volley> volleys = new ArrayList<>(); final Set<BlockPos> mimics = new LinkedHashSet<>();
        final Map<BlockPos, ResourceLocation> loot = new LinkedHashMap<>(); final Map<BlockPos, List<String>> notes = new LinkedHashMap<>();
        final List<Box> underground = new ArrayList<>(); final Set<BlockPos> mechanisms = new HashSet<>();
        final List<Spot> spots = new ArrayList<>();
        final Set<Long> treasureCells = new HashSet<>();
        Arena arena; Lock lock; Echo echo;

        Builder(SmartUndergroundDungeon.Layout layout) {
            this.layout = layout; this.f = layout.floor(LEVEL);
            this.random = RandomSource.create(layout.seed() ^ 0x5452415053334CL);
            this.maze = layout.mazes().stream().filter(m -> m.level() == LEVEL).findFirst().orElseThrow();
            this.p = maze.pitch(); this.n = maze.nx(); this.x0 = maze.x0(); this.z0 = maze.z0();
            this.rooms = layout.rooms().stream().filter(r -> r.level() == LEVEL).toList();
            roomOf = new int[n * n]; blocked = new boolean[n * n];
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                int c = j * n + i, x = cx(i), z = cz(j);
                roomOf[c] = -1;
                for (int r = 0; r < rooms.size(); r++) if (rooms.get(r).contains(x, z)) roomOf[c] = r;
                if (maze.solid().get(c) || roomOf[c] >= 0) blocked[c] = true;
            }
            // Keep the landing, the well and the way to the Capullera calm.
            for (int r = 0; r < rooms.size(); r++) {
                int style = rooms.get(r).style();
                if (style != SmartUndergroundDungeon.ARRIVAL && style != SmartUndergroundDungeon.WELL) continue;
                for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) if (roomOf[j * n + i] == r) block(i, j, 2);
            }
            block(n - 1, (SapofuerteCocoonChamber.TUNNEL_Z - z0) / p, 2);
            for (var t : layout.treasures()) treasureCells.add(net.minecraft.world.level.ChunkPos.asLong(t.local().getX(), t.local().getZ()));
        }
        int cx(int i) { return x0 + i * p + p / 2; }
        int cz(int j) { return z0 + j * p + p / 2; }
        boolean inside(int i, int j) { return i >= 0 && j >= 0 && i < n && j < n; }
        void block(int i, int j, int ring) {
            for (int a = i - ring; a <= i + ring; a++) for (int b = j - ring; b <= j + ring; b++) if (inside(a, b)) blocked[b * n + a] = true;
        }
        boolean free(int i, int j) { return inside(i, j) && !blocked[j * n + i]; }
        boolean corridor(int i, int j) { return inside(i, j) && roomOf[j * n + i] < 0 && !maze.solid().get(j * n + i); }
        /** A straight corridor cell running along (dx, dz). */
        boolean straight(int i, int j, int dx, int dz) {
            return corridor(i, j) && maze.exits(i, j) == 2 && maze.open(i, j, dx, dz) && maze.open(i, j, -dx, -dz);
        }
        void put(BlockPos rel, BlockState s) { blocks.put(rel.immutable(), s); }
        /** The maze's own floor tile at a position (same pattern as the slice), so trap tiles look like the rest. */
        BlockState floorTile(int x, int z) {
            int v = (int) Math.floorMod(SmartUndergroundDungeon.hash(layout.seed(), LEVEL, x, z, 3), 40L);
            if (v < 4) return ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState();
            if (v < 7) return ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState();
            return polished();
        }
        /** Local frame along a direction: origin, along unit and cross unit. */
        record Frame(int ox, int oz, int ax, int az) {
            BlockPos at(int a, int c, int y) { return new BlockPos(ox + ax * a - az * c, y, oz + az * a + ax * c); }
            Direction along() { return Direction.fromDelta(ax, 0, az); }
            Direction cross(int sign) { return Direction.fromDelta(-az * sign, 0, ax * sign); }
        }
        void boxOf(Frame fr, int a1, int a2, int c1, int c2, int y1, int y2) {
            var p1 = fr.at(a1, c1, 0); var p2 = fr.at(a2, c2, 0);
            underground.add(new Box(Math.min(p1.getX(), p2.getX()), y1, Math.min(p1.getZ(), p2.getZ()), Math.max(p1.getX(), p2.getX()), y2, Math.max(p1.getZ(), p2.getZ())));
        }
        /** Darkgocum pit under a strip of the frame: air, two blocks of Darkgocum, a floor and a brick shell. */
        void pit(Frame fr, int a1, int a2) {
            for (int a = a1 - 1; a <= a2 + 1; a++) for (int c = -2; c <= 2; c++) for (int y = -7; y <= -1; y++) {
                boolean shell = a < a1 || a > a2 || Math.abs(c) == 2 || y == -7;
                put(fr.at(a, c, y), shell ? bricks() : y <= -5 ? gocum() : air());
            }
            boxOf(fr, a1 - 1, a2 + 1, -2, 2, -7, -1);
        }
        BlockState ladder(Direction facing) { return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing); }
        BlockState trapdoor(net.minecraft.world.level.block.Block block, Direction facing) {
            return block.defaultBlockState().setValue(TrapDoorBlock.FACING, facing).setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.OPEN, false);
        }
        static int rotationTowards(int dx, int dz) {
            double theta = Math.atan2(-dx, dz);
            return (int) Math.floorMod(Math.round(theta / (Math.PI * 2) * 16), 16L);
        }
        void sign(BlockPos rel, int towardsX, int towardsZ, String... lines) {
            put(rel, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotationTowards(towardsX - rel.getX(), towardsZ - rel.getZ())));
            notes.put(rel.immutable(), List.of(lines));
        }

        Plan build() {
            arena();
            echo();
            lock();
            bridge();
            for (int k = 0; k < PITS; k++) pitTrap();
            for (int k = 0; k < VOLLEYS; k++) volley();
            mimics();
            return new Plan(Collections.unmodifiableMap(blocks), List.copyOf(drops), List.copyOf(pushers), List.copyOf(volleys),
                    Set.copyOf(mimics), arena, lock, echo, Map.copyOf(loot), Map.copyOf(notes), List.copyOf(underground),
                    Set.copyOf(mechanisms), List.copyOf(spots));
        }

        Frame roomFrame(SmartUndergroundDungeon.Room room) {
            boolean alongZ = room.length() >= room.width();
            int sign = random.nextBoolean() ? 1 : -1;
            return alongZ ? new Frame(room.x(), room.z(), 0, sign) : new Frame(room.x(), room.z(), sign, 0);
        }
        int halfAlong(SmartUndergroundDungeon.Room room, Frame fr) { return (fr.az() != 0 ? room.length() : room.width()) / 2; }
        int halfCross(SmartUndergroundDungeon.Room room, Frame fr) { return (fr.az() != 0 ? room.width() : room.length()) / 2; }
        boolean plain(SmartUndergroundDungeon.Room room) {
            return room.style() != SmartUndergroundDungeon.ARRIVAL && room.style() != SmartUndergroundDungeon.WELL;
        }
        final Set<Integer> usedRooms = new HashSet<>();

        // ------------------------------------------------------------ El Foso de la Sapogang
        void arena() {
            List<SmartUndergroundDungeon.Room> fit = new ArrayList<>();
            for (var room : rooms) if (plain(room) && Math.min(room.width(), room.length()) >= 17 && Math.max(room.width(), room.length()) >= 21) fit.add(room);
            if (fit.isEmpty()) return;
            // A library's shelves are a maze of their own: only if nothing else fits.
            var best = fit.stream().filter(r -> r.style() != SmartUndergroundDungeon.LIBRARY).toList();
            var room = (best.isEmpty() ? fit : best).get(random.nextInt((best.isEmpty() ? fit : best).size()));
            usedRooms.add(room.id());
            var fr = roomFrame(room);
            var away = fr.along().getOpposite();
            // The hall: everything around the pedestal is cleared, and the mosaic is the trap.
            for (int a = -5; a <= 5; a++) for (int c = -5; c <= 5; c++) for (int y = 1; y < room.height(); y++) put(fr.at(a, c, y), air());
            List<BlockPos> tiles = new ArrayList<>();
            for (int a = -4; a <= 4; a++) for (int c = -4; c <= 4; c++) {
                if (a == 0 && c == 0) continue;
                var pos = fr.at(a, c, 0);
                put(pos, Math.max(Math.abs(a), Math.abs(c)) == 4 ? ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState()
                        : (a + c) % 2 == 0 ? ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState() : polished());
                tiles.add(pos);
            }
            for (int y = -11; y <= 0; y++) put(fr.at(0, 0, y), ModBlocks.SMART_PILLAR.get().defaultBlockState());
            var lure = fr.at(0, 0, 1);
            put(lure, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, away));
            loot.put(lure, SapofuerteLoot.GRAND_PRIZE);
            // The arena: 13 x 13, 8 high, under the hall; open above the mosaic.
            for (int a = -7; a <= 7; a++) for (int c = -7; c <= 7; c++) for (int y = -12; y <= -1; y++) {
                if (a == 0 && c == 0) continue;
                BlockState s;
                if (Math.abs(a) == 7 || Math.abs(c) == 7 || y == -12) s = bricks();
                else if (y >= -3) s = Math.abs(a) <= 4 && Math.abs(c) <= 4 ? air() : bricks();
                else s = air();
                put(fr.at(a, c, y), s);
            }
            // Hay breaks the fall.
            for (int a = -3; a <= 3; a++) for (int c = -3; c <= 3; c++) if (a != 0 || c != 0) put(fr.at(a, c, -11), Blocks.HAY_BLOCK.defaultBlockState());
            for (int sa : new int[] {-5, 5}) for (int sc : new int[] {-5, 5})
                put(fr.at(sa, sc, -4), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            // The way out: metal wall, a nook with the improved chest and the ladder under an iron trapdoor.
            List<BlockPos> gate = new ArrayList<>();
            for (int y = -11; y <= -9; y++) for (int c = -1; c <= 1; c++) { var g = fr.at(7, c, y); put(g, metal()); gate.add(g); }
            for (int a = 8; a <= 10; a++) for (int c = -2; c <= 2; c++) for (int y = -12; y <= -1; y++) {
                boolean shell = a == 10 || Math.abs(c) == 2 || y == -12 || y >= -7;
                put(fr.at(a, c, y), shell ? bricks() : air());
            }
            for (int y = -11; y <= -1; y++) put(fr.at(9, 1, y), ladder(away));
            var hatch = fr.at(9, 1, 0);
            put(hatch, trapdoor(Blocks.IRON_TRAPDOOR, away));
            for (int y = 1; y <= 2; y++) put(fr.at(9, 1, y), air());
            var prize = fr.at(9, -1, -11);
            put(prize, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.fromDelta(-fr.az(), 0, fr.ax())));
            loot.put(prize, SapofuerteLoot.treasure(2));
            put(fr.at(8, 0, -8), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            boxOf(fr, -7, 10, -7, 7, -12, -1);
            List<BlockPos> spawns = List.of(fr.at(5, 5, -11), fr.at(-5, -5, -11), fr.at(5, -5, -11), fr.at(-5, 5, -11), fr.at(0, 5, -11), fr.at(0, -5, -11));
            drops.add(new Drop(List.copyOf(tiles), Set.copyOf(tiles)));
            var a1 = fr.at(-6, -6, -11); var a2 = fr.at(9, 6, -1);
            arena = new Arena(drops.size() - 1, List.copyOf(gate), hatch, spawns,
                    new BlockPos(Math.min(a1.getX(), a2.getX()), -11, Math.min(a1.getZ(), a2.getZ())),
                    new BlockPos(Math.max(a1.getX(), a2.getX()), -1, Math.max(a1.getZ(), a2.getZ())));
            spots.add(new Spot(Kind.ARENA, fr.at(-6, 0, 1)));
        }

        // ------------------------------------------------------------ Sala del Eco
        void echo() {
            List<SmartUndergroundDungeon.Room> fit = new ArrayList<>();
            for (var room : rooms) if (plain(room) && !usedRooms.contains(room.id()) && room.style() != SmartUndergroundDungeon.LIBRARY
                    && Math.min(room.width(), room.length()) >= 13) fit.add(room);
            if (fit.isEmpty()) return;
            var room = fit.get(random.nextInt(fit.size()));
            usedRooms.add(room.id());
            var fr = roomFrame(room);
            for (int a = -5; a <= 5; a++) for (int c = -4; c <= 3; c++) {
                for (int y = 1; y < room.height(); y++) put(fr.at(a, c, y), air());
                put(fr.at(a, c, 0), polished());
            }
            List<BlockPos> band = new ArrayList<>();
            for (int a = -3; a <= 3; a++) for (int c = -1; c <= 1; c++) {
                var pos = fr.at(a, c, 0);
                put(pos, ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState());
                band.add(pos);
            }
            List<BlockPos> plates = new ArrayList<>(), bells = new ArrayList<>();
            for (int a : new int[] {-3, -1, 1, 3}) {
                var plate = fr.at(a, 0, 1);
                put(plate, Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE.defaultBlockState());
                plates.add(plate);
                var bell = fr.at(a, 2, 1);
                put(bell, Blocks.BELL.defaultBlockState().setValue(BellBlock.FACING, fr.along()).setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
                bells.add(bell);
            }
            pit(fr, -3, 4);
            for (int y = -6; y <= -1; y++) put(fr.at(4, 0, y), ladder(fr.along().getOpposite()));
            put(fr.at(4, 0, 0), trapdoor(Blocks.SPRUCE_TRAPDOOR, fr.along().getOpposite()));
            // The prize, caged in metal until the sequence is right.
            List<BlockPos> cage = new ArrayList<>();
            var prize = fr.at(0, -3, 1);
            for (int y = 1; y <= 2; y++) for (int a = -1; a <= 1; a++) for (int c = -4; c <= -2; c++) {
                var pos = fr.at(a, c, y);
                if (pos.equals(prize)) continue;
                put(pos, metal()); cage.add(pos);
            }
            put(prize, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, fr.cross(1)));
            loot.put(prize, SapofuerteLoot.treasure(2));
            cage.sort(Comparator.comparingInt(BlockPos::getY));
            var signPos = fr.at(-5, -3, 1);
            var centre = fr.at(0, 0, 0);
            sign(signPos, centre.getX(), centre.getZ(), "Escucha las", "campanas y", "repítelas.", "No falles.");
            drops.add(new Drop(List.copyOf(band), Set.of()));
            var e1 = fr.at(-5, -4, 1); var e2 = fr.at(5, 3, 4);
            echo = new Echo(List.copyOf(bells), List.copyOf(plates), drops.size() - 1, List.copyOf(cage),
                    new BlockPos(Math.min(e1.getX(), e2.getX()), 1, Math.min(e1.getZ(), e2.getZ())),
                    new BlockPos(Math.max(e1.getX(), e2.getX()), 4, Math.max(e1.getZ(), e2.getZ())));
            spots.add(new Spot(Kind.ECHO, fr.at(-5, 0, 1)));
        }

        // ------------------------------------------------------------ Cerradura de las Cuatro Runas
        void lock() {
            var well = rooms.stream().filter(r -> r.style() == SmartUndergroundDungeon.WELL).findFirst().orElse(null);
            if (well == null) return;
            List<SmartUndergroundDungeon.Room> fit = new ArrayList<>();
            for (var room : rooms) if (plain(room) && !usedRooms.contains(room.id()) && Math.min(room.width(), room.length()) >= 13) fit.add(room);
            if (fit.size() < 4) return;
            // Four halls far from each other.
            List<SmartUndergroundDungeon.Room> chosen = new ArrayList<>();
            chosen.add(fit.remove(random.nextInt(fit.size())));
            while (chosen.size() < 4) {
                SmartUndergroundDungeon.Room far = null; long farD = -1;
                for (var r : fit) {
                    long d = Long.MAX_VALUE;
                    for (var c : chosen) d = Math.min(d, (long) (r.x() - c.x()) * (r.x() - c.x()) + (long) (r.z() - c.z()) * (r.z() - c.z()));
                    if (d > farD) { farD = d; far = r; }
                }
                chosen.add(far); fit.remove(far);
            }
            List<Integer> counts = new ArrayList<>(List.of(1, 2, 3, 4));
            for (int k = counts.size() - 1; k > 0; k--) { int s = random.nextInt(k + 1); var t = counts.get(k); counts.set(k, counts.get(s)); counts.set(s, t); }
            BlockPos[] levers = new BlockPos[4];
            for (int k = 0; k < 4; k++) {
                var lever = runeWall(chosen.get(k), counts.get(k));
                if (lever == null) return; // no free wall: no lock in this complex (the gate is never built)
                levers[counts.get(k) - 1] = lever;
            }
            for (var r : chosen) usedRooms.add(r.id());
            List<BlockPos> gate = new ArrayList<>();
            for (var d : layout.doors()) if (d.room() == well.id())
                for (int x = Math.min(d.x1(), d.x2()); x <= Math.max(d.x1(), d.x2()); x++)
                    for (int z = Math.min(d.z1(), d.z2()); z <= Math.max(d.z1(), d.z2()); z++)
                        for (int y = 1; y <= 3; y++) gate.add(new BlockPos(x, y, z));
            if (gate.isEmpty()) return;
            gate.sort(Comparator.comparingInt(BlockPos::getY));
            for (var g : gate) put(g, metal());
            for (var lever : levers) spots.add(new Spot(Kind.LOCK, lever));
            lock = new Lock(List.of(levers), List.copyOf(gate));
            // The hint, where everybody lands on Piso 3.
            rooms.stream().filter(r -> r.style() == SmartUndergroundDungeon.ARRIVAL).findFirst().ifPresent(arrival -> {
                var spot = corner(arrival, 0);
                if (spot != null) sign(spot, arrival.x(), arrival.z(), "El pozo duerme", "bajo 4 runas:", "de menos a más", "estandartes.");
            });
        }
        /** A free corner tile of a room (inside, one block from both walls), at height y relative to Piso 3. */
        @Nullable BlockPos corner(SmartUndergroundDungeon.Room room, int floorOffset) {
            int hx = room.width() / 2, hz = room.length() / 2;
            for (int[] s : new int[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                int x = room.x() + s[0] * (hx - 1), z = room.z() + s[1] * (hz - 1);
                if (SmartUndergroundDungeon.reserved(layout.corridors(), layout.doors(), layout.wells(), room, x, z, 0)) continue;
                return new BlockPos(x, floorOffset + 1, z);
            }
            return null;
        }
        /** A lever and {@code banners} green banners on one free wall of a room; the lever position, or null. */
        @Nullable BlockPos runeWall(SmartUndergroundDungeon.Room room, int banners) {
            int hx = room.width() / 2, hz = room.length() / 2;
            List<Direction> sides = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
            for (int k = sides.size() - 1; k > 0; k--) { int s = random.nextInt(k + 1); var t = sides.get(k); sides.set(k, sides.get(s)); sides.set(s, t); }
            for (var side : sides) {
                // The wall is on `side`; the tiles along it run on the other axis.
                boolean zWall = side.getAxis() == Direction.Axis.Z;
                int half = zWall ? hx : hz;
                int wx = room.x() + (zWall ? 0 : side.getStepX() * (hx - 1)), wz = room.z() + (zWall ? side.getStepZ() * (hz - 1) : 0);
                var face = side.getOpposite();
                java.util.function.IntFunction<BlockPos> tile = off -> zWall ? new BlockPos(wx + off, 0, wz) : new BlockPos(wx, 0, wz + off);
                int[] offs = {0, -2, 2, -4, 4, -6, 6};
                List<Integer> fine = new ArrayList<>();
                for (int off : offs) {
                    if (Math.abs(off) > half - 2) continue;
                    var t = tile.apply(off);
                    if (!SmartUndergroundDungeon.reserved(layout.corridors(), layout.doors(), layout.wells(), room, t.getX(), t.getZ(), 0)) fine.add(off);
                }
                if (fine.size() < banners + 1) continue;
                var lever = tile.apply(fine.get(0)).above(2);
                put(lever.below(), air()); put(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, face));
                put(lever.relative(side), ModBlocks.SMART_RUNE_BRICKS.get().defaultBlockState());
                for (int b = 1; b <= banners; b++) {
                    var banner = tile.apply(fine.get(b)).above(3);
                    put(banner, Blocks.GREEN_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, face));
                    put(banner.below(), air());
                }
                return lever.immutable();
            }
            return null;
        }

        // ------------------------------------------------------------ Puente de los Pistones
        void bridge() {
            record Run(int i, int j, int dx, int dz, int score) {}
            List<Run> runs = new ArrayList<>();
            int[] arrival = null, well = null;
            for (int i = 0; i < n && (arrival == null || well == null); i++) for (int j = 0; j < n; j++) {
                int r = roomOf[j * n + i]; if (r < 0) continue;
                if (rooms.get(r).style() == SmartUndergroundDungeon.ARRIVAL && arrival == null) arrival = new int[] {i, j};
                if (rooms.get(r).style() == SmartUndergroundDungeon.WELL && well == null) well = new int[] {i, j};
            }
            if (arrival == null) return;
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) for (int[] d : new int[][] {{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
                int dx = d[0], dz = d[1];
                if (!free(i, j) || !free(i + dx, j + dz) || !straight(i, j, dx, dz) || !straight(i + dx, j + dz, dx, dz)) continue;
                if (!corridor(i - dx, j - dz) || !corridor(i + 2 * dx, j + 2 * dz)) continue;
                var cut = reach(arrival, i, j);
                boolean wellOk = well == null || cut[well[1] * n + well[0]];
                int beyond = 0;
                if (wellOk && !cut[(j + 2 * dz) * n + i + 2 * dx]) for (int c = 0; c < n * n; c++) if (!cut[c] && corridor(c % n, c / n)) beyond++;
                runs.add(new Run(i, j, dx, dz, beyond));
            }
            if (runs.isEmpty()) return;
            int top = runs.stream().mapToInt(Run::score).max().orElse(0);
            var pool = runs.stream().filter(r -> r.score() == top).toList();
            var run = pool.get(random.nextInt(pool.size()));
            int i = run.i(), j = run.j(), dx = run.dx(), dz = run.dz();
            for (int k = -1; k <= 2; k++) block(i + k * dx, j + k * dz, 1);
            var fr = new Frame(cx(i) - 2 * dx, cz(j) - 2 * dz, dx, dz);
            pit(fr, 0, 8);
            for (int a = 0; a <= 8; a++) for (int c = -1; c <= 1; c++) put(fr.at(a, c, 0), c == 0 ? metal() : air());
            for (int y = -6; y <= 0; y++) { put(fr.at(0, 1, y), ladder(fr.along())); put(fr.at(8, -1, y), ladder(fr.along().getOpposite())); }
            int[][] layoutOf = {{1, -1}, {2, 1}, {3, -1}, {5, 1}, {6, -1}, {7, 1}};
            for (int k = 0; k < layoutOf.length; k++) {
                int a = layoutOf[k][0], s = layoutOf[k][1];
                var push = fr.cross(-s);
                var piston = fr.at(a, 2 * s, 1); var power = fr.at(a, 2 * s, 0); var head = fr.at(a, s, 1);
                put(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, push));
                put(power, metal());
                mechanisms.add(power); mechanisms.add(head); mechanisms.add(piston);
                pushers.add(new Pusher(piston, power, head, push, fr.at(a, 0, 0), k));
            }
            spots.add(new Spot(Kind.BRIDGE, fr.at(-2, 0, 1)));
            // The reward of the branch it guards.
            if (top > 0) {
                var cut = reach(arrival, i, j);
                int bi = i + 2 * dx, bj = j + 2 * dz;
                int[] dist = new int[n * n]; Arrays.fill(dist, -1);
                Deque<Integer> queue = new ArrayDeque<>(); queue.add(bj * n + bi); dist[bj * n + bi] = 0;
                int bestCell = -1;
                while (!queue.isEmpty()) {
                    int c = queue.poll(), ci = c % n, cj = c / n;
                    if (corridor(ci, cj) && maze.exits(ci, cj) == 1 && !treasureCells.contains(net.minecraft.world.level.ChunkPos.asLong(cx(ci), cz(cj)))
                            && (bestCell < 0 || dist[c] > dist[bestCell])) bestCell = c;
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int ni = ci + d[0], nj = cj + d[1];
                        if (!inside(ni, nj) || !connected(ci, cj, d[0], d[1])) continue;
                        int nc = nj * n + ni;
                        if (dist[nc] >= 0 || cut[nc] || nc == j * n + i) continue;
                        dist[nc] = dist[c] + 1; queue.add(nc);
                    }
                }
                if (bestCell >= 0) {
                    int ci = bestCell % n, cj = bestCell / n;
                    var open = openSide(ci, cj);
                    var chest = new BlockPos(cx(ci), 1, cz(cj));
                    put(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, open));
                    put(chest.relative(open).below(), polished());
                    loot.put(chest, SapofuerteLoot.GRAND_PRIZE);
                    treasureCells.add(net.minecraft.world.level.ChunkPos.asLong(cx(ci), cz(cj)));
                    blocked[bestCell] = true;
                }
            }
        }
        /** Cells reachable from a start cell without passing through (si, sj). Rooms count as open space. */
        boolean[] reach(int[] start, int si, int sj) {
            boolean[] seen = new boolean[n * n];
            Deque<Integer> queue = new ArrayDeque<>();
            seen[start[1] * n + start[0]] = true; queue.add(start[1] * n + start[0]);
            while (!queue.isEmpty()) {
                int c = queue.poll(), ci = c % n, cj = c / n;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int ni = ci + d[0], nj = cj + d[1];
                    if (!inside(ni, nj) || !connected(ci, cj, d[0], d[1])) continue;
                    int nc = nj * n + ni;
                    if (seen[nc] || ni == si && nj == sj) continue;
                    seen[nc] = true; queue.add(nc);
                }
            }
            return seen;
        }
        boolean connected(int i, int j, int dx, int dz) {
            int a = roomOf[j * n + i], b = inside(i + dx, j + dz) ? roomOf[(j + dz) * n + i + dx] : -2;
            return a >= 0 && a == b || maze.open(i, j, dx, dz);
        }
        Direction openSide(int i, int j) {
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (maze.open(i, j, d[0], d[1])) return Direction.fromDelta(d[0], 0, d[1]);
            return Direction.SOUTH;
        }

        // ------------------------------------------------------------ Fosas de Darkgocum
        void pitTrap() {
            for (int attempt = 0; attempt < 400; attempt++) {
                int i = 1 + random.nextInt(n - 2), j = 1 + random.nextInt(n - 2);
                boolean alongX = random.nextBoolean(); int sign = random.nextBoolean() ? 1 : -1;
                int dx = alongX ? sign : 0, dz = alongX ? 0 : sign;
                if (!free(i, j) || !free(i + dx, j + dz) || !straight(i, j, dx, dz) || !corridor(i + dx, j + dz)) continue;
                if (treasureCells.contains(net.minecraft.world.level.ChunkPos.asLong(cx(i + dx), cz(j + dz)))) continue;
                block(i, j, 1); block(i + dx, j + dz, 1);
                var fr = new Frame(cx(i) - dx, cz(j) - dz, dx, dz);
                pit(fr, 0, 6);
                List<BlockPos> tiles = new ArrayList<>();
                for (int a = 0; a <= 2; a++) for (int c = -1; c <= 1; c++) {
                    var t = fr.at(a, c, 0);
                    put(t, floorTile(t.getX(), t.getZ()));
                    tiles.add(t);
                }
                var trigger = tiles.get(random.nextInt(tiles.size()));
                for (int y = -6; y <= -1; y++) put(fr.at(6, 0, y), ladder(fr.along().getOpposite()));
                put(fr.at(6, 0, 0), trapdoor(Blocks.SPRUCE_TRAPDOOR, fr.along().getOpposite()));
                drops.add(new Drop(List.copyOf(tiles), Set.of(trigger)));
                spots.add(new Spot(Kind.PIT, fr.at(-2, 0, 1)));
                return;
            }
        }

        // ------------------------------------------------------------ Pasillos de Flechas
        void volley() {
            for (int attempt = 0; attempt < 400; attempt++) {
                int i = 1 + random.nextInt(n - 2), j = 1 + random.nextInt(n - 2);
                boolean alongX = random.nextBoolean();
                int dx = alongX ? 1 : 0, dz = alongX ? 0 : 1;
                if (!free(i, j) || !straight(i, j, dx, dz)) continue;
                block(i, j, 1);
                var fr = new Frame(cx(i), cz(j), dx, dz);
                // The string runs across the corridor (on the cross axis).
                var cross = fr.cross(1);
                var wire = Blocks.TRIPWIRE.defaultBlockState().setValue(TripWireBlock.ATTACHED, true)
                        .setValue(cross.getAxis() == Direction.Axis.X ? TripWireBlock.EAST : TripWireBlock.NORTH, true)
                        .setValue(cross.getAxis() == Direction.Axis.X ? TripWireBlock.WEST : TripWireBlock.SOUTH, true);
                List<BlockPos> wires = new ArrayList<>();
                for (int c = -1; c <= 1; c++) { var w = fr.at(0, c, 1); put(w, wire); wires.add(w); }
                List<Shooter> shooters = new ArrayList<>();
                for (int a : new int[] {-1, 1}) for (int s : new int[] {-1, 1}) {
                    var pos = fr.at(a, 2 * s, 2); var facing = fr.cross(-s);
                    put(pos, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, facing));
                    shooters.add(new Shooter(pos, facing));
                }
                volleys.add(new Volley(List.copyOf(wires), List.copyOf(shooters)));
                spots.add(new Spot(Kind.VOLLEY, fr.at(-3, 0, 1)));
                return;
            }
        }

        // ------------------------------------------------------------ Cofres mímico
        void mimics() {
            List<BlockPos> chests = new ArrayList<>();
            for (var t : layout.treasures()) {
                var rel = t.local().below(f);
                if (rel.getY() != 1) continue;
                int i = Math.floorDiv(rel.getX() - x0, p), j = Math.floorDiv(rel.getZ() - z0, p);
                if (!inside(i, j) || rel.getX() != cx(i) || rel.getZ() != cz(j) || !corridor(i, j) || maze.exits(i, j) != 1) continue;
                chests.add(rel);
            }
            int made = 0;
            for (var rel : chests) {
                int i = Math.floorDiv(rel.getX() - x0, p), j = Math.floorDiv(rel.getZ() - z0, p);
                var open = openSide(i, j);
                var front = rel.relative(open).below();
                boolean mimic = random.nextFloat() < 0.45F;
                if (mimic) {
                    put(rel, Blocks.TRAPPED_CHEST.defaultBlockState().setValue(ChestBlock.FACING, open));
                    put(front, ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState());
                    mimics.add(rel); made++;
                    spots.add(new Spot(Kind.MIMIC, rel.relative(open, 2)));
                } else if (floorTile(front.getX(), front.getZ()).is(ModBlocks.SMART_BROKEN_PAVEMENT.get())) put(front, polished());
            }
            // At least two per complex: other dead ends get a mimic of their own.
            for (int attempt = 0; made < 2 && attempt < 2000; attempt++) {
                int i = random.nextInt(n), j = random.nextInt(n);
                if (!free(i, j) || !corridor(i, j) || maze.exits(i, j) != 1) continue;
                if (treasureCells.contains(net.minecraft.world.level.ChunkPos.asLong(cx(i), cz(j)))) continue;
                var rel = new BlockPos(cx(i), 1, cz(j));
                var open = openSide(i, j);
                put(rel, Blocks.TRAPPED_CHEST.defaultBlockState().setValue(ChestBlock.FACING, open));
                put(rel.relative(open).below(), ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState());
                loot.put(rel, SapofuerteLoot.common(2));
                mimics.add(rel); made++; blocked[j * n + i] = true;
                spots.add(new Spot(Kind.MIMIC, rel.relative(open, 2)));
            }
            // The warning, on Piso 2 where everybody lands.
            int piso2 = layout.floor(LEVEL - 1) - f;
            layout.rooms().stream().filter(r -> r.level() == LEVEL - 1 && r.style() == SmartUndergroundDungeon.ARRIVAL).findFirst().ifPresent(arrival -> {
                var spot = corner(arrival, piso2);
                if (spot != null) sign(spot, arrival.x(), arrival.z(), "Abajo, un cofre", "con la baldosa", "rota delante", "no es un cofre.");
            });
        }
    }

    // ================================================================== runtime
    private static final Map<Long, State> STATES = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        if (event.getServer().getTickCount() % 20 == 0) for (var site : SapofuerteTracker.occupied(level).values()) {
            if (!site.layout().deep() || STATES.containsKey(site.key())) continue;
            if (SapofuerteTracker.onLevel(level, site.key(), LEVEL).isEmpty()) continue;
            STATES.put(site.key(), new State(site));
        }
        STATES.values().removeIf(s -> !s.tick(level));
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART)) {
            STATES.clear(); WATCHERS.clear();
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        STATES.clear(); WATCHERS.clear(); PLANS.invalidateAll();
    }

    /** Opens the floor of a trap now (for tests and commands): index into the plan's drops. */
    public static void openDrop(ServerLevel level, SmartUndergroundDungeon.Site site, int drop) {
        state(site).open(level, drop);
    }
    static State state(SmartUndergroundDungeon.Site site) { return STATES.computeIfAbsent(site.key(), k -> new State(site)); }

    // ---------------------------------------------------------------- test hooks
    /** Fake players do not tick and are not in the level's player list: tests register them here. */
    private static final Map<Long, List<ServerPlayer>> WATCHERS = new HashMap<>();
    public static void watch(SmartUndergroundDungeon.Site site, ServerPlayer player) {
        WATCHERS.computeIfAbsent(site.key(), k -> new ArrayList<>()).add(player);
        state(site);
    }
    public static void unwatch(SmartUndergroundDungeon.Site site) { WATCHERS.remove(site.key()); }
    /** Checks the floor under a player now, on the ground or not; true if a floor dropped. */
    public static boolean trigger(ServerLevel level, SmartUndergroundDungeon.Site site, ServerPlayer player) {
        var s = state(site);
        int before = Arrays.stream(s.dropTimer).sum();
        s.step(level, player, true);
        return Arrays.stream(s.dropTimer).sum() > before;
    }
    public static int arenaPhase(SmartUndergroundDungeon.Site site) { return state(site).arenaPhase; }
    /** Tests: every trap of the complex back as built (floors in, walls and cage shut, levers off, hatch closed), no state. */
    public static void reset(ServerLevel level, SmartUndergroundDungeon.Site site) {
        WATCHERS.remove(site.key());
        var s = state(site);
        var plan = s.plan;
        for (var drop : plan.drops()) for (var t : drop.tiles()) level.setBlock(s.w(t), s.planned(t), Block.UPDATE_ALL);
        if (plan.echo() != null) for (var p : plan.echo().plates()) level.setBlock(s.w(p), s.planned(p), Block.UPDATE_ALL);
        List<BlockPos> shut = new ArrayList<>();
        if (plan.arena() != null) shut.addAll(plan.arena().gate());
        if (plan.lock() != null) shut.addAll(plan.lock().gate());
        if (plan.echo() != null) shut.addAll(plan.echo().cage());
        for (var b : shut) level.setBlock(s.w(b), s.planned(b), Block.UPDATE_ALL);
        if (plan.lock() != null) for (var lever : plan.lock().levers()) level.setBlock(s.w(lever), s.planned(lever), Block.UPDATE_ALL);
        if (plan.arena() != null) {
            var hatch = plan.arena().hatch();
            level.setBlock(s.w(hatch), s.planned(hatch), Block.UPDATE_ALL);
            for (var mob : level.getEntitiesOfClass(Mob.class, s.box(plan.arena().min(), plan.arena().max()).inflate(3), m -> m.getTags().contains(MOB_TAG))) mob.discard();
        }
        for (var m : plan.mimics())
            { var chest = level.getBlockEntity(s.w(m)); if (chest != null) chest.getPersistentData().remove(FIRED); }
        s.retractPistons(level);
        STATES.remove(site.key());
    }
    public static int echoState(SmartUndergroundDungeon.Site site) { return state(site).echoState; }
    public static int[] echoSequence(SmartUndergroundDungeon.Site site) { return state(site).sequence.clone(); }

    private static final class Gate {
        final List<BlockPos> blocks; final BlockState material; int dir, row, wait;
        final List<List<BlockPos>> rows = new ArrayList<>();
        Gate(List<BlockPos> blocks, BlockState material) {
            this.blocks = blocks; this.material = material;
            Map<Integer, List<BlockPos>> byY = new TreeMap<>();
            for (var b : blocks) byY.computeIfAbsent(b.getY(), k -> new ArrayList<>()).add(b);
            rows.addAll(byY.values());
        }
        boolean closed(ServerLevel level) { for (var b : blocks) if (!level.getBlockState(b).is(material.getBlock())) return false; return true; }
        boolean open(ServerLevel level) { for (var b : blocks) if (!level.getBlockState(b).isAir()) return false; return true; }
        void start(int dir) { if (this.dir == 0) { this.dir = dir; row = 0; wait = 0; } }
        /** Sinks (top row first, dir -1) or rises (bottom row first, dir +1) one row every few ticks. */
        void step(ServerLevel level) {
            if (dir == 0 || --wait > 0) return;
            wait = 3;
            int index = dir < 0 ? rows.size() - 1 - row : row;
            var rowBlocks = rows.get(index);
            if (rowBlocks.stream().anyMatch(b -> !level.isLoaded(b))) { wait = 20; return; }
            if (dir > 0) for (var b : rowBlocks)
                if (!level.getEntitiesOfClass(Entity.class, new AABB(b).inflate(0.05), e -> e.isAlive() && !e.isSpectator()).isEmpty()) { wait = 20; return; }
            for (var b : rowBlocks) if (level.isLoaded(b)) level.setBlock(b, dir < 0 ? Blocks.AIR.defaultBlockState() : material, Block.UPDATE_ALL);
            var mid = rowBlocks.get(rowBlocks.size() / 2);
            if (row == 0) level.playSound(null, mid, dir < 0 ? SoundEvents.PISTON_CONTRACT : SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.0F, 0.6F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material), mid.getX() + 0.5, mid.getY() + 0.5, mid.getZ() + 0.5, 6, 0.5, 0.2, 0.5, 0.05);
            if (++row >= rows.size()) dir = 0;
        }
    }

    static final class State {
        final SmartUndergroundDungeon.Site site; final Plan plan; final int f;
        final int[] dropTimer; final Map<BlockPos, Integer> triggers = new HashMap<>();
        final int[] volleyCooldown, volleyShots; final boolean[] wireWas; final UUID[] volleyTarget;
        int pistonClock, idle;
        final Gate arenaGate, lockGate, cage;
        int arenaPhase, arenaTimer, arenaEmpty;
        boolean[] leverWas; boolean leversKnown;
        int echoState, echoStep, echoTimer, echoCooldown, echoEmpty; int[] sequence = new int[ECHO_LENGTH];
        final boolean[] platePressed = new boolean[4];

        State(SmartUndergroundDungeon.Site site) {
            this.site = site; this.plan = Objects.requireNonNull(plan(site.layout())); this.f = site.layout().floor(LEVEL);
            dropTimer = new int[plan.drops().size()];
            for (int d = 0; d < plan.drops().size(); d++) for (var t : plan.drops().get(d).triggers()) triggers.put(w(t), d);
            int v = plan.volleys().size();
            volleyCooldown = new int[v]; volleyShots = new int[v]; wireWas = new boolean[v]; volleyTarget = new UUID[v];
            arenaGate = plan.arena() == null ? null : new Gate(plan.arena().gate().stream().map(this::w).toList(), metal());
            lockGate = plan.lock() == null ? null : new Gate(plan.lock().gate().stream().map(this::w).toList(), metal());
            cage = plan.echo() == null ? null : new Gate(plan.echo().cage().stream().map(this::w).toList(), metal());
        }
        BlockPos w(BlockPos rel) { return site.world(rel.above(f)); }
        AABB box(BlockPos relMin, BlockPos relMax) {
            var a = w(relMin); var b = w(relMax);
            return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
        }
        BlockState planned(BlockPos rel) { return plan.blocks().getOrDefault(rel, air()).rotate(site.rotation()); }

        /** One tick; false once nothing is going on and the state can be dropped. */
        boolean tick(ServerLevel level) {
            List<ServerPlayer> players = new ArrayList<>(SapofuerteTracker.onLevel(level, site.key(), LEVEL));
            players.addAll(WATCHERS.getOrDefault(site.key(), List.of()));
            players.removeIf(p -> !p.isAlive() || p.isSpectator());
            boolean busy = false;
            for (int d = 0; d < dropTimer.length; d++) if (dropTimer[d] > 0) { busy = true; if (--dropTimer[d] == 0) close(level, d); }
            for (var g : new Gate[] {arenaGate, lockGate, cage}) if (g != null) { g.step(level); busy |= g.dir != 0; }
            if (players.isEmpty()) {
                if (++idle < ARENA_RESET && (arenaPhase != 0 || echoState != 0)) { arena(level, players); echo(level, players); return true; }
                if (arenaPhase != 0 || echoState != 0) { resetArena(level); resetEcho(level); }
                retractPistons(level);
                for (var g : new Gate[] {arenaGate, lockGate, cage}) if (g != null) busy |= g.dir != 0;
                return busy;
            }
            idle = 0;
            for (var player : players) step(level, player, false);
            pistons(level, players);
            volleys(level, players);
            arena(level, players);
            if (level.getGameTime() % 4 == 0) lock(level, players);
            echo(level, players);
            return true;
        }

        // ------------------------------------------------------------ floors that drop
        void step(ServerLevel level, ServerPlayer player, boolean force) {
            if (!force && !player.onGround()) return;
            var box = player.getBoundingBox();
            int y = Mth.floor(box.minY - 0.2);
            for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX - 1e-4); x++) for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ - 1e-4); z++) {
                var d = triggers.get(new BlockPos(x, y, z));
                if (d != null && dropTimer[d] == 0) { open(level, d); return; }
            }
        }
        void open(ServerLevel level, int d) {
            if (dropTimer[d] > 0) return;
            var drop = plan.drops().get(d);
            if (plan.echo() != null && plan.echo().drop() == d)
                for (var plate : plan.echo().plates()) {
                    var wp = w(plate);
                    if (level.isLoaded(wp)) level.setBlock(wp, air(), Block.UPDATE_ALL);
                }
            var first = w(drop.tiles().get(0));
            if (level.isLoaded(first)) {
                level.playSound(null, first, SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 0.6F);
                level.playSound(null, first, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0F, 0.5F);
            }
            for (var t : drop.tiles()) {
                var pos = w(t);
                if (!level.isLoaded(pos)) continue;
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos)), pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.05);
                level.setBlock(pos, air(), Block.UPDATE_ALL);
            }
            dropTimer[d] = DROP_OPEN;
        }
        void close(ServerLevel level, int d) {
            var drop = plan.drops().get(d);
            for (var t : drop.tiles()) {
                var pos = w(t);
                if (!level.isLoaded(pos) || !level.getEntitiesOfClass(Entity.class, new AABB(pos).expandTowards(0, 1, 0), e -> e.isAlive() && !e.isSpectator()).isEmpty()) { dropTimer[d] = 5; return; }
            }
            for (var t : drop.tiles()) {
                var pos = w(t);
                if (level.isLoaded(pos)) level.setBlock(pos, planned(t), Block.UPDATE_ALL);
            }
            if (plan.echo() != null && plan.echo().drop() == d)
                for (var plate : plan.echo().plates()) {
                    var wp = w(plate);
                    if (level.isLoaded(wp)) level.setBlock(wp, planned(plate), Block.UPDATE_ALL);
                }
            var first = w(drop.tiles().get(0));
            if (level.isLoaded(first)) level.playSound(null, first, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.0F, 0.5F);
        }

        // ------------------------------------------------------------ bridge pistons
        void pistons(ServerLevel level, List<ServerPlayer> players) {
            if (plan.pushers().isEmpty()) return;
            var centre = w(plan.pushers().get(2).tile());
            boolean near = players.stream().anyMatch(p -> p.distanceToSqr(Vec3.atCenterOf(centre)) < 24 * 24);
            if (!near) { retractPistons(level); return; }
            pistonClock++;
            for (var pusher : plan.pushers()) {
                int phase = Math.floorMod(pistonClock - pusher.order() * PISTON_STEP, PISTON_PERIOD);
                var power = w(pusher.power());
                if (phase == 0) {
                    if (!level.isLoaded(power)) continue;
                    level.setBlock(power, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    var push = site.rotation().rotate(pusher.push());
                    var tile = Vec3.atCenterOf(w(pusher.tile()));
                    for (var player : players) {
                        var rel = player.position().subtract(tile);
                        double along = Math.abs(push.getStepX() != 0 ? rel.z : rel.x), across = Math.abs(push.getStepX() != 0 ? rel.x : rel.z);
                        if (along > 0.9 || across > 1.6 || rel.y < 0 || rel.y > 3) continue;
                        player.setDeltaMovement(push.getStepX() * PISTON_PUSH, 0.32, push.getStepZ() * PISTON_PUSH);
                        player.hurtMarked = true;
                    }
                } else if (phase == PISTON_HOLD && level.isLoaded(power)) level.setBlock(power, metal(), Block.UPDATE_ALL);
            }
        }
        void retractPistons(ServerLevel level) {
            for (var pusher : plan.pushers()) {
                var power = w(pusher.power());
                if (level.isLoaded(power) && level.getBlockState(power).is(Blocks.REDSTONE_BLOCK)) level.setBlock(power, metal(), Block.UPDATE_ALL);
            }
        }

        // ------------------------------------------------------------ arrow corridors
        void volleys(ServerLevel level, List<ServerPlayer> players) {
            for (int v = 0; v < plan.volleys().size(); v++) {
                var volley = plan.volleys().get(v);
                if (volleyCooldown[v] > 0) volleyCooldown[v]--;
                boolean pulled = false;
                if (!level.isLoaded(w(volley.wire().get(1)))) continue;
                for (var wire : volley.wire()) {
                    var s = level.getBlockState(w(wire));
                    pulled |= s.is(Blocks.TRIPWIRE) && s.getValue(TripWireBlock.POWERED);
                }
                if (pulled && !wireWas[v] && volleyCooldown[v] == 0) {
                    var at = Vec3.atCenterOf(w(volley.wire().get(1)));
                    var target = players.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(at))).orElse(null);
                    if (target != null) {
                        volleyTarget[v] = target.getUUID();
                        volleyShots[v] = volley.shooters().size() * VOLLEY_ARROWS;
                        volleyCooldown[v] = VOLLEY_COOLDOWN;
                    }
                }
                wireWas[v] = pulled;
                if (volleyShots[v] > 0 && level.getGameTime() % 3 == 0) {
                    volleyShots[v]--;
                    UUID id = volleyTarget[v];
                    var target = players.stream().filter(p -> p.getUUID().equals(id)).findFirst().orElse(null);
                    var shooter = volley.shooters().get(volleyShots[v] % volley.shooters().size());
                    if (target != null && target.isAlive()) shoot(level, w(shooter.pos()), site.rotation().rotate(shooter.facing()), target);
                }
            }
        }
        void shoot(ServerLevel level, BlockPos from, Direction facing, Entity target) {
            var start = Vec3.atCenterOf(from).add(facing.getStepX() * 0.7, 0, facing.getStepZ() * 0.7);
            if (target.position().distanceTo(start) > 12) return;
            var arrow = new Arrow(level, start.x, start.y, start.z);
            var aim = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(start);
            arrow.shoot(aim.x, aim.y, aim.z, 1.6F, 5.0F);
            arrow.setBaseDamage(ARROW_DAMAGE);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            level.addFreshEntity(arrow);
            level.levelEvent(1002, from, 0);
            level.levelEvent(2000, from, facing.get3DDataValue());
        }
        void arrowRain(ServerLevel level, Entity target) {
            for (int k = 0; k < 6; k++) {
                double ang = Math.PI * 2 * k / 6;
                var start = target.position().add(Math.cos(ang) * 1.5, 2.8, Math.sin(ang) * 1.5);
                var arrow = new Arrow(level, start.x, start.y, start.z);
                var aim = target.position().add(0, 0.9, 0).subtract(start);
                arrow.shoot(aim.x, aim.y, aim.z, 1.4F, 3.0F);
                arrow.setBaseDamage(ARROW_DAMAGE);
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                level.addFreshEntity(arrow);
            }
            level.playSound(null, target.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1.0F, 0.7F);
        }

        // ------------------------------------------------------------ the horde arena
        void arena(ServerLevel level, List<ServerPlayer> players) {
            var a = plan.arena();
            if (a == null) return;
            var box = box(a.min(), a.max());
            var inside = players.stream().filter(p -> box.contains(p.position())).toList();
            var mobs = level.getEntitiesOfClass(Mob.class, box.inflate(3), m -> m.isAlive() && m.getTags().contains(MOB_TAG));
            switch (arenaPhase) {
                case 0 -> {
                    if (inside.isEmpty()) return;
                    arenaPhase = 1; arenaTimer = ARENA_DELAY; arenaEmpty = 0;
                    for (var p : inside) p.displayClientMessage(Component.literal("§4¡El Foso de la Sapogang! Sobrevive a las oleadas."), true);
                    level.playSound(null, BlockPos.containing(box.getCenter()), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.0F, 0.8F);
                }
                case 9 -> {
                    if (!inside.isEmpty() || !players.isEmpty() && players.stream().anyMatch(p -> box.inflate(2).contains(p.position()))) arenaEmpty = 0;
                    else if (++arenaEmpty >= ARENA_RESET) resetArena(level);
                }
                default -> {
                    if (inside.isEmpty()) { if (++arenaEmpty >= ARENA_RESET) resetArena(level); return; }
                    arenaEmpty = 0;
                    if (arenaPhase == 1 || mobs.isEmpty()) {
                        if (--arenaTimer > 0) return;
                        int wave = arenaPhase; // 1..WAVES: the next wave to send
                        if (wave > WAVES) { cleared(level, inside); return; }
                        spawnWave(level, wave, inside);
                        arenaPhase++; arenaTimer = WAVE_GAP;
                    }
                }
            }
        }
        void spawnWave(ServerLevel level, int wave, List<ServerPlayer> inside) {
            int extra = Math.max(0, inside.size() - 1);
            List<EntityType<? extends Mob>> list = new ArrayList<>();
            for (int k = 0; k < (wave == 1 ? 3 + extra : 2); k++) list.add(ModEntities.SMART_ZOMBIE.get());
            if (wave >= 2) for (int k = 0; k < (wave == 2 ? 2 + extra : 1 + extra); k++) list.add(ModEntities.SMART_SKELETON.get());
            if (wave == 3) for (int k = 0; k < 2; k++) list.add(ModEntities.SMART_CREEPER.get());
            var spawns = plan.arena().spawns();
            for (int k = 0; k < list.size(); k++) {
                var feet = w(spawns.get(k % spawns.size()));
                var mob = list.get(k).create(level);
                if (mob == null) continue;
                mob.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, level.random.nextFloat() * 360, 0);
                mob.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.EVENT, null, null);
                mob.addTag(MOB_TAG);
                mob.setPersistenceRequired();
                inside.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(mob))).ifPresent(mob::setTarget);
                level.addFreshEntity(mob);
                level.levelEvent(2004, feet, 0);
                mob.spawnAnim();
            }
            for (var p : inside) p.displayClientMessage(Component.literal("§cOleada " + wave + " de " + WAVES), true);
        }
        void cleared(ServerLevel level, List<ServerPlayer> inside) {
            arenaPhase = 9; arenaEmpty = 0;
            arenaGate.start(-1);
            var hatch = w(plan.arena().hatch());
            var s = level.getBlockState(hatch);
            if (s.getBlock() instanceof TrapDoorBlock) level.setBlock(hatch, s.setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_ALL);
            for (var p : inside) p.displayClientMessage(Component.literal("§a¡Sobreviviste al Foso! La salida se abre."), true);
            level.playSound(null, w(plan.arena().gate().get(4)), SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        void resetArena(ServerLevel level) {
            var a = plan.arena();
            if (a == null) return;
            var box = box(a.min(), a.max());
            for (var mob : level.getEntitiesOfClass(Mob.class, box.inflate(3), m -> m.getTags().contains(MOB_TAG))) mob.discard();
            if (!arenaGate.closed(level)) arenaGate.start(1);
            var hatch = w(a.hatch());
            var s = level.getBlockState(hatch);
            if (s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN)) level.setBlock(hatch, s.setValue(TrapDoorBlock.OPEN, false), Block.UPDATE_ALL);
            arenaPhase = 0; arenaEmpty = 0;
        }

        // ------------------------------------------------------------ the four runes
        void lock(ServerLevel level, List<ServerPlayer> players) {
            var lk = plan.lock();
            if (lk == null) return;
            boolean[] on = new boolean[4];
            for (var lever : lk.levers()) if (!level.isLoaded(w(lever))) return;
            for (int k = 0; k < 4; k++) {
                var s = level.getBlockState(w(lk.levers().get(k)));
                if (!s.is(Blocks.LEVER)) return;
                on[k] = s.getValue(LeverBlock.POWERED);
            }
            int count = 0; while (count < 4 && on[count]) count++;
            boolean valid = true;
            for (int k = count; k < 4; k++) valid &= !on[k];
            if (!valid) {
                if (leversKnown) for (int k = 0; k < 4; k++) if (on[k] && !leverWas[k]) {
                    var lever = Vec3.atCenterOf(w(lk.levers().get(k)));
                    players.stream().filter(p -> p.distanceToSqr(lever) < 36).min(Comparator.comparingDouble(p -> p.distanceToSqr(lever))).ifPresent(p -> {
                        p.displayClientMessage(Component.literal("§c¡Runa equivocada! Las cuatro vuelven a dormir."), true);
                        arrowRain(level, p);
                    });
                }
                for (int k = 0; k < 4; k++) if (on[k]) {
                    var pos = w(lk.levers().get(k));
                    level.setBlock(pos, level.getBlockState(pos).setValue(LeverBlock.POWERED, false), Block.UPDATE_ALL);
                    level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.4F);
                }
                leverWas = new boolean[4]; leversKnown = true;
                return;
            }
            if (leversKnown) for (int k = 0; k < 4; k++) if (on[k] && !leverWas[k]) {
                var pos = w(lk.levers().get(k));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 2.0F, 0.6F + 0.2F * k);
                level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.5);
                int lit = k + 1;
                players.stream().filter(p -> p.distanceToSqr(Vec3.atCenterOf(pos)) < 100).forEach(p ->
                        p.displayClientMessage(Component.literal("§aRuna " + lit + " de 4 despierta."), true));
            }
            leverWas = on; leversKnown = true;
            if (count == 4 && lockGate.dir == 0 && !lockGate.open(level)) {
                lockGate.start(-1);
                for (var p : players) p.displayClientMessage(Component.literal("§aLas cuatro runas despiertan: el pozo se abre."), true);
            } else if (count < 4 && lockGate.dir == 0 && !lockGate.closed(level)) lockGate.start(1);
        }

        // ------------------------------------------------------------ the echo hall
        void echo(ServerLevel level, List<ServerPlayer> players) {
            var e = plan.echo();
            if (e == null) return;
            var box = box(e.min(), e.max()).inflate(1, 1, 1);
            var present = players.stream().filter(p -> box.contains(p.position())).toList();
            if (echoCooldown > 0) echoCooldown--;
            switch (echoState) {
                case 0 -> {
                    if (present.isEmpty() || echoCooldown > 0 || dropTimer[e.drop()] > 0) return;
                    for (int k = 0; k < ECHO_LENGTH; k++) sequence[k] = level.random.nextInt(4);
                    echoState = 1; echoStep = 0; echoTimer = 30;
                    for (var p : present) p.displayClientMessage(Component.literal("§eEscucha..."), true);
                }
                case 1 -> {
                    if (--echoTimer > 0) return;
                    ring(level, sequence[echoStep]);
                    echoTimer = ECHO_NOTE;
                    if (++echoStep >= ECHO_LENGTH) {
                        echoState = 2; echoStep = 0; echoTimer = ECHO_TIMEOUT;
                        Arrays.fill(platePressed, true); // a plate already held down does not count
                        for (var p : present) p.displayClientMessage(Component.literal("§eAhora tú: pisa las placas en el mismo orden."), true);
                    }
                }
                case 2 -> {
                    if (--echoTimer <= 0 || present.isEmpty() && players.stream().noneMatch(p -> box.inflate(4).contains(p.position()))) {
                        echoState = 0; echoCooldown = 60; return;
                    }
                    for (int k = 0; k < 4; k++) {
                        var plate = w(e.plates().get(k));
                        boolean pressed = present.stream().anyMatch(p -> p.blockPosition().equals(plate));
                        boolean rising = pressed && !platePressed[k];
                        platePressed[k] = pressed;
                        if (!rising) continue;
                        if (k == sequence[echoStep]) {
                            ring(level, k);
                            if (++echoStep >= ECHO_LENGTH) {
                                echoState = 3; echoEmpty = 0;
                                cage.start(-1);
                                level.playSound(null, plate, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.2F);
                                for (var p : present) p.displayClientMessage(Component.literal("§a¡El eco responde! La jaula se abre."), true);
                                return;
                            }
                        } else {
                            level.playSound(null, plate, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 0.5F);
                            level.playSound(null, plate, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6F, 0.5F);
                            for (var p : present) p.displayClientMessage(Component.literal("§c¡Desafinaste!"), true);
                            open(level, e.drop());
                            echoState = 0; echoCooldown = ECHO_COOLDOWN;
                            return;
                        }
                    }
                }
                case 3 -> {
                    if (!present.isEmpty()) echoEmpty = 0;
                    else if (++echoEmpty >= ECHO_RESET) resetEcho(level);
                }
                default -> echoState = 0;
            }
        }
        static final float[] BELL_PITCH = {0.6F, 0.8F, 1.05F, 1.35F};
        void ring(ServerLevel level, int k) {
            var pos = w(plan.echo().bells().get(k));
            if (level.getBlockState(pos).getBlock() instanceof BellBlock bell) bell.attemptToRing(null, level, pos, null);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 2.0F, BELL_PITCH[k]);
            level.sendParticles(ParticleTypes.NOTE, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 1, 0, 0, 0, k / 4.0);
        }
        void resetEcho(ServerLevel level) {
            if (plan.echo() == null) return;
            if (!cage.closed(level)) cage.start(1);
            echoState = 0; echoEmpty = 0; echoCooldown = 0;
        }
    }

    // ================================================================== mimics
    /**
     * Opening a mimic chest: it blows up (once). It hurts, but it breaks nothing in the Sapofuerte. Known by its place
     * in the plan, not by its block: loot mods (Lootr) swap loot chests for their own, and the mimic must still go off.
     */
    @SubscribeEvent
    public static void openChest(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return;
        var pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof ChestBlock)) return;
        var chest = level.getBlockEntity(pos);
        if (chest == null || chest.getPersistentData().getBoolean(FIRED)) return;
        var site = SmartDungeonGeneration.siteNear(level, pos);
        if (site.isEmpty()) return;
        var plan = plan(site.get().layout());
        if (plan == null || !plan.mimics().contains(site.get().local(pos).below(site.get().layout().floor(LEVEL)))) return;
        chest.getPersistentData().putBoolean(FIRED, true);
        chest.setChanged();
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        level.playSound(null, pos, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.4F);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, MIMIC_POWER, Level.ExplosionInteraction.NONE);
    }

    /** Whether a mimic chest has gone off already (tests). */
    public static boolean fired(ServerLevel level, BlockPos pos) {
        var chest = level.getBlockEntity(pos);
        return chest != null && chest.getPersistentData().getBoolean(FIRED);
    }

    /** World position of a plan position (tests and commands). */
    public static BlockPos world(SmartUndergroundDungeon.Site site, BlockPos rel) { return site.world(rel.above(site.layout().floor(LEVEL))); }

    private static final class Mth { static int floor(double v) { return net.minecraft.util.Mth.floor(v); } }
}

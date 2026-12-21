package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.entity.AlanreyesBalance;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SilkCocoon;

/**
 * La Capullera (Piso 3): the sealed chamber where Alanreyes leaves whoever loses the struggle on Piso 3, wrapped in a
 * silk cocoon. Four spawners that cannot be broken keep sending Smart zombies and skeletons while somebody is inside.
 * The way out is a metal wall that opens only with a lever hidden in one of the six nooks of the walls, each behind a
 * cobweb. Once everybody has left (or died), the chamber resets: wall shut, lever down, cobwebs back, mobs gone.
 *
 * <p>It sits just outside the east edge of the Piso 3 maze (local x 75..87), joined to the last column of maze cells
 * by a short tunnel, so it never touches the maze plan. Older Sapofuertes, generated before the chamber existed, get it
 * built the first time it is needed ({@link #ensure}).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteCocoonChamber {
    private SapofuerteCocoonChamber() {}

    /** The maze floor (code level) of the chamber: Piso 3. */
    public static final int LEVEL = 2;
    /** Centre and half size of the chamber (walls on the half size), interior height. Local coordinates. */
    public static final int CX = 81, CZ = 22, HALF = 6, HEIGHT = 5;
    /** The maze's east border wall and the tunnel's z range (the middle of maze cell column 34, row 17). */
    static final int BORDER_X = SmartUndergroundDungeon.MAZE_MIN_X + 140, TUNNEL_Z = CZ;
    /** Spawners on the four diagonals; zombies on one diagonal, skeletons on the other. */
    static final int[][] SPAWNERS = {{4, 4}, {-4, -4}, {4, -4}, {-4, 4}};
    /** The six nooks (dx, dz of the nook itself, in the wall) where the lever may hide. */
    static final int[][] NOOKS = {{-2, -HALF}, {2, -HALF}, {-2, HALF}, {2, HALF}, {HALF, -2}, {HALF, 2}};
    /** Where cocoons are hung: the middle first. */
    static final int[][] COCOON_SPOTS = {{0, 0}, {0, -2}, {0, 2}, {2, 0}, {-2, 0}};

    static BlockState door() { return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState(); }

    // ================================================================== plan
    /** Local floor of the chamber (same as the Piso 3 maze). */
    static int floor(SmartUndergroundDungeon.Layout layout) { return layout.floor(LEVEL); }

    /** Whether a local position is inside the chamber or its tunnel (walls included): it counts as Piso 3. */
    public static boolean containsLocal(SmartUndergroundDungeon.Layout layout, BlockPos p) {
        int f = floor(layout);
        if (p.getY() < f - 1 || p.getY() > f + HEIGHT + 2) return false;
        boolean chamber = Math.abs(p.getX() - CX) <= HALF + 1 && Math.abs(p.getZ() - CZ) <= HALF + 1;
        boolean tunnel = p.getX() > BORDER_X && p.getX() < CX - HALF && Math.abs(p.getZ() - TUNNEL_Z) <= 2;
        return chamber || tunnel;
    }

    /** Which nook holds the lever in this complex (the others are decoys). */
    static int leverNook(long seed) { return (int) Math.floorMod(SmartUndergroundDungeon.hash(seed, LEVEL, CX, CZ, 0x4c45), (long) NOOKS.length); }

    /** Every block of the chamber and its tunnel, in local coordinates with unrotated states. */
    static void plan(SmartUndergroundDungeon.Layout layout, BiConsumer<BlockPos, BlockState> put) {
        int f = floor(layout), top = f + HEIGHT + 1;
        long seed = layout.seed();
        var bricks = ModBlocks.SMART_ANCIENT_BRICKS.get().defaultBlockState();
        var polished = ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        // The shell: walls one block thicker than the room, so every nook has stone behind it.
        for (int dx = -HALF - 1; dx <= HALF + 1; dx++) for (int dz = -HALF - 1; dz <= HALF + 1; dz++) {
            int x = CX + dx, z = CZ + dz;
            boolean wall = Math.abs(dx) >= HALF || Math.abs(dz) >= HALF;
            for (int y = f - 1; y <= top; y++) {
                BlockState s;
                if (y == f - 1 || y == top) s = bricks;
                else if (wall) s = wallStone(seed, x, y, z);
                else if (y == f) s = floorStone(seed, x, z);
                else s = air;
                put.accept(new BlockPos(x, y, z), s);
            }
        }
        // The tunnel from the maze's border wall to the chamber's west wall.
        for (int x = BORDER_X; x < CX - HALF - 1; x++) for (int dz = -2; dz <= 2; dz++) {
            int z = TUNNEL_Z + dz;
            for (int y = f; y <= f + 5; y++) {
                BlockState s;
                if (Math.abs(dz) == 2 || y == f + 5) s = bricks;
                else if (y == f) s = x == BORDER_X ? floorStone(seed, x, z) : polished;
                else if (y == f + 4) s = x == BORDER_X ? ModBlocks.SMART_ANCIENT_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP) : bricks;
                else s = air;
                put.accept(new BlockPos(x, y, z), s);
            }
        }
        // The way out: a metal wall in the chamber's west wall, the full thickness of the shell.
        for (int x = CX - HALF - 1; x <= CX - HALF; x++) for (int dz = -1; dz <= 1; dz++) for (int y = f + 1; y <= f + 3; y++)
            put.accept(new BlockPos(x, y, CZ + dz), door());
        // Spawners (they cannot be broken here; the chamber controls them).
        for (int[] s : SPAWNERS) {
            put.accept(new BlockPos(CX + s[0], f, CZ + s[1]), polished);
            put.accept(new BlockPos(CX + s[0], f + 1, CZ + s[1]), Blocks.SPAWNER.defaultBlockState());
        }
        // Nooks in the walls, each hidden behind a cobweb; one holds the lever.
        int lever = leverNook(seed);
        for (int k = 0; k < NOOKS.length; k++) {
            int[] n = NOOKS[k];
            var nook = new BlockPos(CX + n[0], f + 1, CZ + n[1]);
            var inward = inward(n);
            BlockState inside = k == lever
                    ? Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, inward)
                    : SmartUndergroundDungeon.hash(seed, LEVEL, nook.getX(), nook.getZ(), 0x534b) % 2 == 0
                    ? Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, inward.get2DDataValue() * 4) : air;
            put.accept(nook, inside);
            put.accept(nook.relative(inward), Blocks.COBWEB.defaultBlockState());
        }
        // Silk and bones: cobwebs up in the corners, bone piles along the walls, dim light.
        for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
            put.accept(new BlockPos(CX + sx * (HALF - 1), f + HEIGHT, CZ + sz * (HALF - 1)), Blocks.COBWEB.defaultBlockState());
            put.accept(new BlockPos(CX + sx * (HALF - 1), f + HEIGHT - 1, CZ + sz * (HALF - 1)), Blocks.COBWEB.defaultBlockState());
        }
        put.accept(new BlockPos(CX + 5, f + 1, CZ), Blocks.BONE_BLOCK.defaultBlockState());
        put.accept(new BlockPos(CX, f + 1, CZ - 5), Blocks.BONE_BLOCK.defaultBlockState());
        put.accept(new BlockPos(CX - 5, f + 1, CZ + 4), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        put.accept(new BlockPos(CX + 3, f + 1, CZ + 5), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        put.accept(new BlockPos(CX, f + HEIGHT, CZ), Blocks.CHAIN.defaultBlockState());
        put.accept(new BlockPos(CX, f + HEIGHT - 1, CZ), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
    /** From a nook in the wall towards the middle of the chamber. */
    private static Direction inward(int[] nook) {
        if (nook[1] == -HALF) return Direction.SOUTH;
        if (nook[1] == HALF) return Direction.NORTH;
        return nook[0] == HALF ? Direction.WEST : Direction.EAST;
    }
    private static BlockState wallStone(long seed, int x, int y, int z) {
        int v = (int) Math.floorMod(SmartUndergroundDungeon.hash(seed, LEVEL, x, z, y * 31 + 0x43), 20L);
        if (v == 0) return ModBlocks.SMART_RUINED_METAL.get().defaultBlockState();
        if (v < 3) return ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState();
        return ModBlocks.SMART_ANCIENT_BRICKS.get().defaultBlockState();
    }
    private static BlockState floorStone(long seed, int x, int z) {
        int v = (int) Math.floorMod(SmartUndergroundDungeon.hash(seed, LEVEL, x, z, 0x46), 40L);
        if (v < 6) return ModBlocks.SMART_BROKEN_PAVEMENT.get().defaultBlockState();
        if (v < 10) return ModBlocks.SMART_ANCIENT_PAVEMENT.get().defaultBlockState();
        return ModBlocks.SMART_POLISHED_STONE.get().defaultBlockState();
    }

    /** The planned blocks in world coordinates (states rotated with the complex). */
    static Map<BlockPos, BlockState> world(SmartUndergroundDungeon.Site site) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        plan(site.layout(), (p, s) -> out.put(site.world(p), s.rotate(site.rotation())));
        return out;
    }

    // ================================================================== queries
    public static BlockPos spawner(SmartUndergroundDungeon.Site site, int k) {
        return site.world(new BlockPos(CX + SPAWNERS[k][0], floor(site.layout()) + 1, CZ + SPAWNERS[k][1]));
    }
    /** The entity a chamber spawner shows (and sends). */
    public static EntityType<? extends Mob> spawnerType(int k) { return k < 2 ? ModEntities.SMART_ZOMBIE.get() : ModEntities.SMART_SKELETON.get(); }
    /** Index of the chamber spawner at this world position, or -1. */
    public static int spawnerIndex(SmartUndergroundDungeon.Site site, BlockPos pos) {
        for (int k = 0; k < SPAWNERS.length; k++) if (spawner(site, k).equals(pos)) return k;
        return -1;
    }
    public static BlockPos lever(SmartUndergroundDungeon.Site site) {
        int[] n = NOOKS[leverNook(site.layout().seed())];
        return site.world(new BlockPos(CX + n[0], floor(site.layout()) + 1, CZ + n[1]));
    }
    static List<BlockPos> doorBlocks(SmartUndergroundDungeon.Site site) {
        int f = floor(site.layout());
        List<BlockPos> rows = new ArrayList<>(); // bottom row first
        for (int y = f + 1; y <= f + 3; y++) for (int x = CX - HALF - 1; x <= CX - HALF; x++) for (int dz = -1; dz <= 1; dz++)
            rows.add(site.world(new BlockPos(x, y, CZ + dz)));
        return rows;
    }
    /** World box of the chamber's inside (where players are imprisoned). */
    public static AABB interior(SmartUndergroundDungeon.Site site) {
        int f = floor(site.layout());
        return box(site, new BlockPos(CX - HALF + 1, f + 1, CZ - HALF + 1), new BlockPos(CX + HALF - 1, f + HEIGHT, CZ + HALF - 1));
    }
    /** World box of the chamber, the doorway and the tunnel up to the maze. */
    static AABB whole(SmartUndergroundDungeon.Site site) {
        int f = floor(site.layout());
        return box(site, new BlockPos(BORDER_X, f + 1, CZ - HALF), new BlockPos(CX + HALF, f + HEIGHT, CZ + HALF));
    }
    private static AABB box(SmartUndergroundDungeon.Site site, BlockPos a, BlockPos b) {
        var wa = site.world(a); var wb = site.world(b);
        return new AABB(Math.min(wa.getX(), wb.getX()), Math.min(wa.getY(), wb.getY()), Math.min(wa.getZ(), wb.getZ()),
                Math.max(wa.getX(), wb.getX()) + 1, Math.max(wa.getY(), wb.getY()) + 1, Math.max(wa.getZ(), wb.getZ()) + 1);
    }
    /** Whether this player is locked in (or still inside) a Capullera. Alanreyes leaves them alone there. */
    public static boolean inside(Player player) {
        var where = SapofuerteTracker.of(player);
        return where.isPresent() && where.get().level() == LEVEL && interior(where.get().site()).inflate(0.5).contains(player.position());
    }

    // ================================================================== building
    /** Builds the chamber where it is missing (Sapofuertes generated before it existed). True when it is ready. */
    public static boolean ensure(ServerLevel level, SmartUndergroundDungeon.Site site) {
        var blocks = world(site);
        // Load every chunk it touches (a one-off, small area).
        Set<Long> chunks = new HashSet<>();
        for (var pos : blocks.keySet()) if (chunks.add(ChunkPos.asLong(pos))) level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        if (level.getBlockState(spawner(site, 0)).is(Blocks.SPAWNER) && level.getBlockState(lever(site)).is(Blocks.LEVER)) return true;
        for (var e : blocks.entrySet()) {
            if (level.getBlockState(e.getKey()).equals(e.getValue())) continue;
            level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
            SmartDungeonGeneration.initialize(level, e.getKey(), site);
        }
        return level.getBlockState(spawner(site, 0)).is(Blocks.SPAWNER);
    }

    /** Spawner settings: it shows its mob and spins, but never spawns by itself (the chamber spawns for it). */
    static void configure(SpawnerBlockEntity spawner, BlockPos pos, int k) {
        var tag = new CompoundTag();
        tag.putShort("Delay", (short) 20);
        tag.putShort("MinSpawnDelay", (short) 200); tag.putShort("MaxSpawnDelay", (short) 400);
        tag.putShort("SpawnCount", (short) 1);
        tag.putShort("MaxNearbyEntities", (short) 0);
        tag.putShort("RequiredPlayerRange", (short) 16);
        var entity = new CompoundTag();
        entity.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(spawnerType(k)).toString());
        var spawn = new CompoundTag(); spawn.put("entity", entity); tag.put("SpawnData", spawn);
        spawner.getSpawner().load(null, pos, tag);
    }

    /**
     * Alanreyes won on Piso 3: the player wakes up wrapped in a cocoon in the chamber. False if the chamber could not be
     * made ready (then he falls back to the faint of Piso 2).
     */
    public static boolean imprison(ServerLevel level, SmartUndergroundDungeon.Site site, ServerPlayer prey) {
        if (!ensure(level, site)) return false;
        Vec3 spot = null;
        int f = floor(site.layout());
        for (int[] c : COCOON_SPOTS) {
            var feet = site.world(new BlockPos(CX + c[0], f + 1, CZ + c[1]));
            var at = new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
            if (level.getEntitiesOfClass(SilkCocoon.class, new AABB(at, at).inflate(0.9)).isEmpty()) { spot = at; break; }
        }
        if (spot == null) return false;
        // Nobody else in there: whatever state it was left in (a restart halfway), it is shut and ready again.
        if (level.getEntitiesOfClass(Player.class, whole(site), p -> p != prey && p.isAlive() && !p.isSpectator()).isEmpty()) {
            var session = SESSIONS.get(site.key());
            if (session != null) session.doorDir = 0;
            reset(level, site);
            for (var pos : doorBlocks(site)) if (!level.getBlockState(pos).is(door().getBlock())) level.setBlock(pos, door(), Block.UPDATE_ALL);
        }
        prey.stopRiding();
        prey.teleportTo(level, spot.x, spot.y, spot.z, prey.getYRot(), 0);
        // Fake players (tests, other mods) ignore teleport packets.
        if (prey.distanceToSqr(spot) > 1) prey.moveTo(spot.x, spot.y, spot.z, prey.getYRot(), 0);
        prey.fallDistance = 0;
        prey.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, AlanreyesBalance.COCOON_WAKE, 0, false, false, false));
        var cocoon = ModEntities.SILK_COCOON.get().create(level);
        if (cocoon == null) return false;
        cocoon.moveTo(spot.x, spot.y, spot.z, prey.getYRot(), 0);
        cocoon.wrap(prey);
        level.addFreshEntity(cocoon);
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.WOOL_PLACE, SoundSource.HOSTILE, 1.2F, 0.6F);
        prey.displayClientMessage(Component.literal("Despiertas envuelto en seda...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        SapofuerteTracker.update(prey);
        var session = SESSIONS.computeIfAbsent(site.key(), k -> new Session(site));
        session.spawnTimer = Math.max(session.spawnTimer, AlanreyesBalance.CHAMBER_FIRST_SPAWN);
        session.empty = 0;
        return true;
    }

    // ================================================================== while somebody is inside
    private static final String MOB_TAG = "smartcraft_capullera";

    private static final class Session {
        final SmartUndergroundDungeon.Site site;
        int spawnTimer = AlanreyesBalance.CHAMBER_FIRST_SPAWN, empty, doorDir, doorRow, doorWait;
        Session(SmartUndergroundDungeon.Site site) { this.site = site; }
    }
    private static final Map<Long, Session> SESSIONS = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        // Complexes with players: a session for each one somebody is in the chamber of (after a restart too).
        if (event.getServer().getTickCount() % 10 == 0) for (var site : SapofuerteTracker.occupied(level).values()) {
            if (SESSIONS.containsKey(site.key())) continue;
            var box = whole(site);
            if (level.isLoaded(BlockPos.containing(box.getCenter())) && !level.getEntitiesOfClass(Player.class, box, p -> !p.isSpectator()).isEmpty())
                SESSIONS.put(site.key(), new Session(site));
        }
        SESSIONS.values().removeIf(s -> !step(level, s));
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART)) {
            SESSIONS.clear();
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); }

    /** One tick of a chamber; false once it has been reset and can be forgotten. */
    private static boolean step(ServerLevel level, Session s) {
        var site = s.site;
        if (!level.isLoaded(lever(site))) return false;
        moveDoor(level, s);
        var inside = level.getEntitiesOfClass(Player.class, interior(site), p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
        boolean anyone = !level.getEntitiesOfClass(Player.class, whole(site), p -> p.isAlive() && !p.isSpectator()).isEmpty();
        // The lever opens the way out.
        var lever = level.getBlockState(lever(site));
        if (lever.is(Blocks.LEVER) && lever.getValue(LeverBlock.POWERED) && doorClosed(level, site) && s.doorDir == 0) startDoor(s, -1);
        if (!inside.isEmpty()) {
            s.empty = 0;
            if (--s.spawnTimer <= 0) { s.spawnTimer = AlanreyesBalance.CHAMBER_SPAWN_EVERY; spawn(level, site, inside); }
            return true;
        }
        if (anyone) { s.empty = 0; return true; }
        // Nobody left (out, or dead): back to how Alanreyes keeps it.
        if (++s.empty < AlanreyesBalance.CHAMBER_RESET_AFTER) return true;
        leverDown(level, site); // first, or the lever would open the wall again as soon as it shuts
        if (!doorClosed(level, site)) { if (s.doorDir == 0) startDoor(s, 1); return true; }
        if (s.doorDir != 0) return true;
        reset(level, site);
        return false;
    }

    private static void spawn(ServerLevel level, SmartUndergroundDungeon.Site site, List<Player> inside) {
        var area = whole(site).inflate(2);
        int alive = level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && m.getTags().contains(MOB_TAG)).size();
        if (alive >= AlanreyesBalance.CHAMBER_MAX_MOBS) return;
        int k = level.random.nextInt(SPAWNERS.length);
        var spawner = spawner(site, k);
        if (!level.getBlockState(spawner).is(Blocks.SPAWNER)) return;
        // Next to the spawner, on the side facing the middle of the chamber.
        var centre = site.world(new BlockPos(CX, floor(site.layout()) + 1, CZ));
        var feet = spawner.offset(Integer.signum(centre.getX() - spawner.getX()), 0, Integer.signum(centre.getZ() - spawner.getZ()));
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return;
        var mob = spawnerType(k).create(level);
        if (mob == null) return;
        mob.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.SPAWNER, null, null);
        mob.addTag(MOB_TAG);
        var target = inside.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(mob))).orElse(null);
        if (target != null) mob.setTarget(target);
        level.addFreshEntity(mob);
        level.levelEvent(2004, spawner, 0); // spawner flames
        mob.spawnAnim();
    }

    // ---------------------------------------------------------------- the metal wall
    private static boolean doorClosed(ServerLevel level, SmartUndergroundDungeon.Site site) {
        for (var pos : doorBlocks(site)) if (!level.getBlockState(pos).is(door().getBlock())) return false;
        return true;
    }
    private static void startDoor(Session s, int dir) { s.doorDir = dir; s.doorRow = 0; s.doorWait = 0; }
    /** Sinks (top row first) or rises (bottom row first) one row every few ticks, like the piston doors. */
    private static void moveDoor(ServerLevel level, Session s) {
        if (s.doorDir == 0 || --s.doorWait > 0) return;
        s.doorWait = 3;
        var blocks = doorBlocks(s.site);
        int width = blocks.size() / 3, row = s.doorDir < 0 ? 2 - s.doorRow : s.doorRow;
        var rowBlocks = blocks.subList(row * width, row * width + width);
        if (s.doorDir > 0) {
            var a = rowBlocks.get(0); var b = rowBlocks.get(width - 1);
            var box = new AABB(a).minmax(new AABB(b)).inflate(0.05);
            if (!level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator()).isEmpty()) { s.doorWait = 20; return; }
        }
        for (var pos : rowBlocks) level.setBlock(pos, s.doorDir < 0 ? Blocks.AIR.defaultBlockState() : door(), Block.UPDATE_ALL);
        var mid = rowBlocks.get(width / 2);
        if (s.doorRow == 0) level.playSound(null, mid, s.doorDir < 0 ? SoundEvents.PISTON_CONTRACT : SoundEvents.PISTON_EXTEND,
                SoundSource.BLOCKS, 1.0F, 0.6F + level.random.nextFloat() * 0.15F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, door()), mid.getX() + 0.5, mid.getY() + 0.5, mid.getZ() + 0.5, 6, 0.5, 0.2, 0.5, 0.05);
        if (++s.doorRow >= 3) s.doorDir = 0;
    }

    /** Lever down, cobwebs back, leftover mobs gone. */
    private static void reset(ServerLevel level, SmartUndergroundDungeon.Site site) {
        leverDown(level, site);
        for (var e : world(site).entrySet())
            if (e.getValue().is(Blocks.COBWEB) && level.getBlockState(e.getKey()).isAir()) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
        for (var mob : level.getEntitiesOfClass(Mob.class, whole(site).inflate(2), m -> m.getTags().contains(MOB_TAG))) mob.discard();
    }

    /**
     * The Capullera's cobwebs are thin: one punch tears them, with or without a sword, so a prisoner without weapons can
     * still search the nooks. They grow back when the chamber resets.
     */
    @SubscribeEvent
    public static void tearWeb(net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return;
        if (event.getAction() != net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START) return;
        var pos = event.getPos();
        if (!level.getBlockState(pos).is(Blocks.COBWEB)) return;
        var site = SmartDungeonGeneration.siteNear(level, pos);
        if (site.isEmpty() || !containsLocal(site.get().layout(), site.get().local(pos))) return;
        level.destroyBlock(pos, false, event.getEntity());
        event.setCanceled(true);
    }

    private static void leverDown(ServerLevel level, SmartUndergroundDungeon.Site site) {
        var lever = lever(site);
        var state = level.getBlockState(lever);
        if (state.is(Blocks.LEVER) && state.getValue(LeverBlock.POWERED)) level.setBlock(lever, state.setValue(LeverBlock.POWERED, false), Block.UPDATE_ALL);
    }

    /** For tests and commands: the state of a chamber's way out. */
    public static boolean open(ServerLevel level, SmartUndergroundDungeon.Site site) { return !doorClosed(level, site); }
    @Nullable public static SmartUndergroundDungeon.Site siteOf(Player player) {
        return SapofuerteTracker.of(player).map(SapofuerteTracker.Location::site).orElse(null);
    }
}

package net.smartgo.smartcraft.entity;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SapofuerteTracker;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon;

/**
 * Decides when and where Alanreyes appears in each occupied Sapofuerte. He hunts every player of the complex, above
 * and below, and he can be on several floors at once: one of him for each maze floor (Pisos 2-4) with somebody to hunt.
 * On each he picks the most isolated player of that floor, wears the face of somebody who is NOT next to them
 * (preferably a player on another floor), and appears in a corridor of their floor, out of everybody's sight. While
 * the king (the throne boss) is up he is on no floor at all; once the king is gone he is back on all of them.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class AlanreyesDirector {
    private AlanreyesDirector() {}

    private static final class Slot {
        int cooldown = AlanreyesBalance.FIRST_DELAY;
        @Nullable UUID alan;
    }
    /** Per complex, per maze floor. */
    private static final class State {
        final Map<Integer, Slot> floors = new HashMap<>();
        boolean kingUp;
        Slot floor(int level) { return floors.computeIfAbsent(level, k -> new Slot()); }
        void vanishAll(ServerLevel level) {
            for (Slot s : floors.values()) {
                if (s.alan != null && level.getEntity(s.alan) instanceof Alanreyes alan) alan.vanish();
                s.alan = null;
            }
        }
    }
    private static final Map<Long, State> STATES = new HashMap<>();
    @Nullable private static Alanreyes alive(ServerLevel level, @Nullable Slot slot) {
        return slot != null && slot.alan != null && level.getEntity(slot.alan) instanceof Alanreyes a && a.isAlive() ? a : null;
    }
    private static final int PERIOD = 20;

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % PERIOD != 0) return;
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        var occupied = SapofuerteTracker.occupied(level);
        STATES.keySet().removeIf(key -> {
            if (occupied.containsKey(key)) return false;
            STATES.get(key).vanishAll(level);
            return true;
        });
        for (var entry : occupied.entrySet()) {
            var site = entry.getValue();
            var state = STATES.computeIfAbsent(entry.getKey(), k -> new State());
            // The king is up: no Alanreyes on any floor. Once he is gone (beaten, or left alone and vanished), back on all of them.
            if (AlanreyesThrone.kingAlive(level, site.key())) {
                if (!state.kingUp) state.vanishAll(level);
                state.kingUp = true;
                continue;
            }
            if (state.kingUp) {
                state.kingUp = false;
                for (Slot s : state.floors.values()) s.cooldown = AlanreyesBalance.RETRY;
            }
            var players = SapofuerteTracker.playersIn(level, site.key());
            runBys(level, site, players);
            for (int floor = AlanreyesBalance.FIRST_STALK_LEVEL; floor <= AlanreyesBalance.LAST_STALK_LEVEL; floor++) {
                final int f = floor;
                boolean prey = players.stream().anyMatch(p -> stalkable(p, false) && floorOf(p) == f);
                Slot slot = state.floors.get(floor);
                Alanreyes now = alive(level, slot);
                if (!prey) {
                    // Nobody left to hunt here: he slips away from this floor (the others keep theirs).
                    if (now != null && now.mode() != Alanreyes.Mode.GRAB) { now.vanish(); slot.alan = null; }
                    continue;
                }
                slot = state.floor(floor);
                if (now != null) continue;
                slot.alan = null;
                if ((slot.cooldown -= PERIOD) > 0) continue;
                var alan = appear(level, site, null, floor);
                slot.alan = alan == null ? null : alan.getUUID();
                // Piso 3 is his maze: he is back sooner there; on Piso 4, his hunting ground, sooner still.
                boolean fierce = floor == net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber.LEVEL, hunt = floor == P4;
                int min = hunt ? AlanreyesBalance.P4_APPEAR_MIN : fierce ? AlanreyesBalance.P3_APPEAR_MIN : AlanreyesBalance.APPEAR_MIN;
                int max = hunt ? AlanreyesBalance.P4_APPEAR_MAX : fierce ? AlanreyesBalance.P3_APPEAR_MAX : AlanreyesBalance.APPEAR_MAX;
                slot.cooldown = alan == null ? AlanreyesBalance.RETRY : min + level.random.nextInt(max - min + 1);
            }
        }
    }
    /** Code level of Piso 4. */
    static final int P4 = net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber.LEVEL + 1;

    // ------------------------------------------------------------------ Piso 4: seen running past
    private static final Map<UUID, Long> NEXT_RUN_BY = new HashMap<>();
    /** Players whose next check is a sure run-by (test command). */
    private static final Set<UUID> SURE_RUN_BY = new HashSet<>();
    public static void runByNow(ServerPlayer player) { SURE_RUN_BY.add(player.getUUID()); }
    private static void runBys(ServerLevel level, SmartUndergroundDungeon.Site site, List<ServerPlayer> players) {
        long now = level.getGameTime();
        for (var p : players) {
            if (floorOf(p) != P4 || !stalkable(p, false)) continue;
            boolean sure = SURE_RUN_BY.contains(p.getUUID());
            long next = NEXT_RUN_BY.computeIfAbsent(p.getUUID(), k -> now + wait(level));
            if (!sure && now < next) continue;
            // Not while he is busy with this player (on their face, or coming for them).
            var hunter = current(level, site.key(), P4);
            boolean busy = hunter != null && hunter.mode() != Alanreyes.Mode.HIDE && hunter.mode() != Alanreyes.Mode.ACT && hunter.distanceToSqr(p) < 30 * 30;
            var alan = busy ? null : runBy(level, site, p, players);
            if (alan == null && !sure) { NEXT_RUN_BY.put(p.getUUID(), now + 10 * 20); continue; }
            if (alan != null) SURE_RUN_BY.remove(p.getUUID());
            NEXT_RUN_BY.put(p.getUUID(), now + wait(level));
        }
    }
    private static int wait(ServerLevel level) {
        return AlanreyesBalance.P4_RUN_BY_MIN + level.random.nextInt(AlanreyesBalance.P4_RUN_BY_MAX_WAIT - AlanreyesBalance.P4_RUN_BY_MIN + 1);
    }
    /**
     * He starts from a corridor ahead of them, out of sight, on one side of where they look, and crawls to a spot on
     * the other side (one they can see if there is any), so he crosses in front of them. Null if no such pair exists.
     */
    @Nullable
    public static Alanreyes runBy(ServerLevel level, SmartUndergroundDungeon.Site site, ServerPlayer quarry, List<ServerPlayer> everyone) {
        var maze = site.layout().mazes().stream().filter(m -> m.level() == P4).findFirst().orElse(null);
        if (maze == null) return null;
        int floor = site.layout().floor(P4), p = maze.pitch();
        var look = quarry.getViewVector(1);
        var flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1.0E-4) flat = Vec3.directionFromRotation(0, quarry.getYRot());
        flat = flat.normalize();
        List<Vec3> left = new ArrayList<>(), right = new ArrayList<>(), seenLeft = new ArrayList<>(), seenRight = new ArrayList<>();
        for (int i = 0; i < maze.nx(); i++) for (int j = 0; j < maze.nz(); j++) {
            if (maze.solid().get(maze.index(i, j))) continue;
            var pos = site.world(new BlockPos(maze.x0() + i * p + p / 2, floor + 1, maze.z0() + j * p + p / 2));
            double dx = pos.getX() + 0.5 - quarry.getX(), dz = pos.getZ() + 0.5 - quarry.getZ(), d = Math.sqrt(dx * dx + dz * dz);
            if (d < AlanreyesBalance.P4_RUN_BY_NEAR || d > AlanreyesBalance.P4_RUN_BY_FAR) continue;
            if ((flat.x * dx + flat.z * dz) / d < 0.25) continue; // ahead of them
            if (!level.isLoaded(pos) || !free(level, pos)) continue;
            var feet = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            boolean side = flat.x * dz - flat.z * dx > 0;
            boolean hidden = everyone.stream().noneMatch(o -> o.distanceToSqr(feet) < 36 || Alanreyes.sees(o, feet, 1.0));
            if (hidden) (side ? left : right).add(feet);
            else if (Alanreyes.sees(quarry, feet, 1.0)) (side ? seenLeft : seenRight).add(feet);
        }
        boolean fromLeft = left.isEmpty() ? false : right.isEmpty() || level.random.nextBoolean();
        var from = fromLeft ? left : right;
        if (from.isEmpty()) return null;
        var start = from.get(level.random.nextInt(from.size()));
        var targets = fromLeft ? (seenRight.isEmpty() ? right : seenRight) : (seenLeft.isEmpty() ? left : seenLeft);
        targets = targets.stream().filter(t -> t.distanceTo(start) >= 6).toList();
        if (targets.isEmpty()) return null;
        var end = targets.get(level.random.nextInt(targets.size()));
        var alan = ModEntities.ALANREYES.get().create(level);
        if (alan == null) return null;
        alan.moveTo(start.x, start.y, start.z, level.random.nextFloat() * 360, 0);
        alan.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(start)), MobSpawnType.EVENT, null, null);
        alan.stalk(site.key(), P4, quarry.getUUID());
        alan.runBy(end);
        level.addFreshEntity(alan);
        return alan;
    }

    private static int floorOf(ServerPlayer p) { return SapofuerteTracker.of(p).map(SapofuerteTracker.Location::level).orElse(-1); }

    /** The Alanreyes now on this floor of this complex, if any. */
    @Nullable
    public static Alanreyes current(ServerLevel level, long site, int floor) {
        var state = STATES.get(site);
        return state == null ? null : alive(level, state.floors.get(floor));
    }
    /** Every Alanreyes now in this complex (one per floor at most). */
    public static List<Alanreyes> all(ServerLevel level, long site) {
        var state = STATES.get(site);
        if (state == null) return List.of();
        List<Alanreyes> out = new ArrayList<>();
        for (Slot s : state.floors.values()) { var a = alive(level, s); if (a != null) out.add(a); }
        return out;
    }

    // ------------------------------------------------------------------ the chest ambush
    private record Ambush(UUID player, long site, BlockPos chest, long at) {}
    private static final List<Ambush> AMBUSHES = new ArrayList<>();
    private static final Map<UUID, Long> LAST_AMBUSH = new HashMap<>();
    /** Players whose next chest is a sure ambush (test command). */
    private static final Set<UUID> SURE = new HashSet<>();
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        STATES.clear(); NEXT_RUN_BY.clear(); SURE_RUN_BY.clear(); AMBUSHES.clear(); LAST_AMBUSH.clear(); SURE.clear();
    }
    public static void ambushNextChest(ServerPlayer player) { SURE.add(player.getUUID()); }

    /**
     * A player alone on Pisos 2-3 opens a chest: sometimes, while they are looking inside, he takes his place in front
     * of them, the lid slams and they are caught face to face. Then the usual struggle (faint on Piso 2, cocoon on 3).
     */
    @SubscribeEvent
    public static void openChest(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) return;
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return; // one roll per click
        if (!(level.getBlockState(event.getPos()).getBlock() instanceof net.minecraft.world.level.block.ChestBlock)) return;
        if (player.isShiftKeyDown() && !player.getMainHandItem().isEmpty()) return; // placing, not opening
        if (!ambushable(level, player)) return;
        long now = level.getGameTime();
        boolean sure = SURE.remove(player.getUUID());
        if (!sure && now - LAST_AMBUSH.getOrDefault(player.getUUID(), -AlanreyesBalance.AMBUSH_COOLDOWN * 2L) < AlanreyesBalance.AMBUSH_COOLDOWN) return;
        if (AMBUSHES.stream().anyMatch(a -> a.player().equals(player.getUUID()))) return;
        float chance = SapofuerteTracker.of(player).map(SapofuerteTracker.Location::level).orElse(-1) == P4 ? AlanreyesBalance.P4_AMBUSH_CHANCE : AlanreyesBalance.AMBUSH_CHANCE;
        if (!sure && level.random.nextFloat() >= chance) return;
        LAST_AMBUSH.put(player.getUUID(), now);
        int delay = AlanreyesBalance.AMBUSH_DELAY_MIN + level.random.nextInt(AlanreyesBalance.AMBUSH_DELAY_MAX - AlanreyesBalance.AMBUSH_DELAY_MIN + 1);
        AMBUSHES.add(new Ambush(player.getUUID(), SapofuerteTracker.of(player).orElseThrow().key(), event.getPos().immutable(), now + delay));
    }

    /** On a floor where he grabs, in survival, not in the Capullera, nobody else of the complex close by. */
    private static boolean ambushable(ServerLevel level, ServerPlayer player) {
        var where = SapofuerteTracker.of(player);
        if (where.isEmpty() || player.isCreative() || player.isSpectator() || !player.isAlive()) return false;
        if (AlanreyesThrone.kingAlive(level, where.get().key())) return false;
        int floor = where.get().level();
        if ((floor < AlanreyesBalance.GRAB_FIRST_LEVEL || floor > AlanreyesBalance.GRAB_LAST_LEVEL) && floor != P4) return false;
        if (net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber.inside(player)) return false;
        double r = AlanreyesBalance.ALONE_RADIUS;
        return SapofuerteTracker.playersIn(level, where.get().key()).stream().noneMatch(p -> p != player && p.distanceToSqr(player) < r * r);
    }

    @SubscribeEvent
    public static void ambushTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || AMBUSHES.isEmpty()) return;
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) { AMBUSHES.clear(); return; }
        long now = level.getGameTime();
        AMBUSHES.removeIf(a -> {
            if (now < a.at()) return false;
            if (level.getPlayerByUUID(a.player()) instanceof ServerPlayer player) ambush(level, player, a);
            return true;
        });
    }

    /** Springs the ambush if it still makes sense: chest still open, still alone, nobody watching the spot. */
    private static void ambush(ServerLevel level, ServerPlayer player, Ambush a) {
        if (player.containerMenu == player.inventoryMenu || !ambushable(level, player)) return;
        var where = SapofuerteTracker.of(player).orElse(null);
        if (where == null || where.key() != a.site()) return;
        var site = where.site();
        var look = Vec3.directionFromRotation(0, player.getYRot());
        var feet = player.position().add(look.scale(0.6));
        var everyone = SapofuerteTracker.playersIn(level, site.key());
        // Nobody else may see him appear (the one at the chest is looking at its inventory).
        for (var other : everyone) if (other != player && Alanreyes.sees(other, feet, 1.8)) return;
        var current = current(level, site.key(), where.level());
        if (current != null) {
            if (current.mode() == Alanreyes.Mode.GRAB) return; // busy with somebody else
            for (var other : everyone) if (other != player && Alanreyes.sees(other, current.position(), current.getBbHeight())) return;
            current.vanish();
        }
        var alan = ModEntities.ALANREYES.get().create(level);
        if (alan == null) return;
        alan.moveTo(feet.x, player.getY(), feet.z, player.getYRot() + 180, 0);
        alan.finalizeSpawn(level, level.getCurrentDifficultyAt(player.blockPosition()), MobSpawnType.EVENT, null, null);
        alan.disguiseAs(face(player, everyone));
        alan.stalk(site.key(), where.level(), player.getUUID());
        level.addFreshEntity(alan);
        STATES.computeIfAbsent(site.key(), k -> new State()).floor(where.level()).alan = alan.getUUID();
        player.closeContainer();
        // Piso 4: the chest was a trap, he comes out of it as himself, straight onto their face.
        if (where.level() == P4) alan.jumpscare(player); else alan.ambush(player);
    }

    /** He slipped away: he is back on this floor of this complex after this many ticks (instead of the usual wait). */
    public static void comeBack(long site, int floor, int ticks) {
        var state = STATES.get(site);
        if (state != null) state.floor(floor).cooldown = ticks;
    }

    /**
     * Makes him appear now in this complex. With a forced quarry he hunts that player (any floor but the Ruins and
     * the throne); otherwise the director chooses. Returns null when nobody can be hunted or no hidden spot exists.
     */
    @Nullable
    public static Alanreyes appear(ServerLevel level, SmartUndergroundDungeon.Site site, @Nullable ServerPlayer forced) {
        return appear(level, site, forced, forced == null ? -1 : floorOf(forced));
    }
    /** The same, hunting only on this floor (-1: any). */
    @Nullable
    static Alanreyes appear(ServerLevel level, SmartUndergroundDungeon.Site site, @Nullable ServerPlayer forced, int floor) {
        var players = SapofuerteTracker.playersIn(level, site.key());
        List<ServerPlayer> huntable = forced != null
                ? (stalkable(forced, true) ? List.of(forced) : List.of())
                : players.stream().filter(p -> stalkable(p, false) && (floor < 0 || floorOf(p) == floor)).toList();
        if (huntable.isEmpty()) return null;
        var quarry = loneliest(huntable, players);
        int stalkLevel = SapofuerteTracker.of(quarry).orElseThrow().level();
        // Piso 4: often a thing, waiting closer and maybe in their way, rather than one more player.
        boolean thing = stalkLevel == net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber.LEVEL + 1
                && level.random.nextFloat() < AlanreyesBalance.P4_OBJECT_CHANCE;
        var spot = thing ? spot(level, site, stalkLevel, quarry, players, AlanreyesBalance.P4_OBJECT_MIN, AlanreyesBalance.P4_OBJECT_MAX, false) : null;
        if (spot == null) { thing = false; spot = spot(level, site, stalkLevel, quarry, players); }
        if (spot == null) return null;
        var previous = STATES.get(site.key());
        Slot old = previous == null ? null : previous.floors.get(stalkLevel);
        if (old != null && old.alan != null && level.getEntity(old.alan) instanceof Alanreyes was) was.vanish();
        var alan = ModEntities.ALANREYES.get().create(level);
        if (alan == null) return null;
        alan.moveTo(spot.x, spot.y, spot.z, level.random.nextFloat() * 360, 0);
        alan.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(spot)), MobSpawnType.EVENT, null, null);
        alan.disguiseAs(face(quarry, players));
        alan.stalk(site.key(), stalkLevel, quarry.getUUID());
        if (thing) alan.becomeThing(level.random.nextFloat() < AlanreyesBalance.P4_OBJECT_CHEST ? 0 : 1 + level.random.nextInt(Alanreyes.THINGS.length - 1));
        level.addFreshEntity(alan);
        STATES.computeIfAbsent(site.key(), k -> new State()).floor(stalkLevel).alan = alan.getUUID();
        return alan;
    }

    private static boolean stalkable(ServerPlayer player, boolean evenCreative) {
        int level = SapofuerteTracker.of(player).map(SapofuerteTracker.Location::level).orElse(-1);
        return level >= AlanreyesBalance.FIRST_STALK_LEVEL && level <= AlanreyesBalance.LAST_STALK_LEVEL
                && !net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber.inside(player)
                && (evenCreative || !player.isCreative() && !player.isSpectator());
    }

    /** The huntable player farthest from every other player of the complex (other floors count as far away). */
    static ServerPlayer loneliest(List<ServerPlayer> huntable, List<ServerPlayer> everyone) {
        ServerPlayer best = huntable.get(0); double bestDistance = -1;
        for (var candidate : huntable) {
            double nearest = Double.MAX_VALUE;
            for (var other : everyone) if (other != candidate) nearest = Math.min(nearest, other.distanceToSqr(candidate));
            if (nearest > bestDistance) { bestDistance = nearest; best = candidate; }
        }
        return best;
    }

    /**
     * Whose face he wears: a player on another floor if there is one (they cannot be standing next to the quarry),
     * otherwise the player of the same floor farthest from the quarry; alone, the quarry's own.
     */
    static ServerPlayer face(ServerPlayer quarry, List<ServerPlayer> everyone) {
        int floor = SapofuerteTracker.of(quarry).map(SapofuerteTracker.Location::level).orElse(-1);
        ServerPlayer best = null; double bestScore = -1;
        for (var other : everyone) {
            if (other == quarry) continue;
            boolean elsewhere = SapofuerteTracker.of(other).map(SapofuerteTracker.Location::level).orElse(-1) != floor;
            double score = (elsewhere ? 1e9 : 0) + other.distanceToSqr(quarry);
            if (score > bestScore) { bestScore = score; best = other; }
        }
        return best == null ? quarry : best;
    }

    /** A free corridor spot on the quarry's floor, in reach of them, that no player of the complex can see. */
    @Nullable
    public static Vec3 spot(ServerLevel level, SmartUndergroundDungeon.Site site, int stalkLevel, ServerPlayer quarry, List<ServerPlayer> everyone) {
        return spot(level, site, stalkLevel, quarry, everyone, AlanreyesBalance.SPOT_MIN, AlanreyesBalance.SPOT_MAX, false);
    }
    /** The same within min..max blocks of the quarry; with behindOnly, only spots at their back. */
    @Nullable
    public static Vec3 spot(ServerLevel level, SmartUndergroundDungeon.Site site, int stalkLevel, ServerPlayer quarry, List<ServerPlayer> everyone,
                            double min, double max, boolean behindOnly) {
        var maze = site.layout().mazes().stream().filter(m -> m.level() == stalkLevel).findFirst().orElse(null);
        if (maze == null) return null;
        int floor = site.layout().floor(stalkLevel), p = maze.pitch();
        List<Vec3> behind = new ArrayList<>(), aside = new ArrayList<>();
        for (int i = 0; i < maze.nx(); i++) for (int j = 0; j < maze.nz(); j++) {
            if (maze.solid().get(maze.index(i, j))) continue;
            var pos = site.world(new BlockPos(maze.x0() + i * p + p / 2, floor + 1, maze.z0() + j * p + p / 2));
            double dx = pos.getX() + 0.5 - quarry.getX(), dz = pos.getZ() + 0.5 - quarry.getZ(), d = Math.sqrt(dx * dx + dz * dz);
            if (d < min || d > max) continue;
            if (!level.isLoaded(pos) || !free(level, pos)) continue;
            var feet = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            boolean hidden = true;
            for (var player : everyone) {
                if (player.distanceToSqr(feet) < AlanreyesBalance.SPOT_CLEARANCE * AlanreyesBalance.SPOT_CLEARANCE
                        || Alanreyes.sees(player, feet, 1.8)) { hidden = false; break; }
            }
            if (!hidden) continue;
            var look = quarry.getViewVector(1);
            (look.x * dx + look.z * dz < 0 ? behind : aside).add(feet);
        }
        var pool = behind.isEmpty() && !behindOnly ? aside : behind;
        return pool.isEmpty() ? null : pool.get(level.random.nextInt(pool.size()));
    }

    private static boolean free(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getFluidState(feet).isEmpty()
                && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
    }
}

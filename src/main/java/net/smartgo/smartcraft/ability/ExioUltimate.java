package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Exio's vital points and ultimate, server side.
 * <ul>
 * <li>The HELMET alone (Visión de puntos vitales): every eligible enemy nearby gets one critical point on a side of its
 * body (front/back/left/right, bound to its body rotation). Hitting it (lunging melee strike aimed at it, or an arrow
 * whose path crosses it) deals the blow x1.5 plus true damage and gives speed; that enemy gets no new point for 7 s.</li>
 * <li>R (full set) -> the server picks a song and opens the osu! challenge on the client; the client reports its
 * result, the server checks it arrives in the right time window. Success -> the duel (45 s): every enemy has its four
 * points, each crit is the blow x2 + true damage + heal + speed. Exio's first kill in the duel: one point per enemy
 * again with only 1.5 s between them, and the blessing (Regeneration III for him and his allies around him) until the duel ends. 120 s
 * cooldown when the duel ends.</li>
 * </ul>
 * Everything that decides damage is validated here; the client only draws and asks.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class ExioUltimate {
    public static final ResourceKey<DamageType> TRUE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "exio_true"));
    public enum Phase { IDLE, CHALLENGE, ACTIVE }
    /** Zones of a critical point, relative to the enemy's body facing. */
    public static final int FRONT = 0, BACK = 1, LEFT = 2, RIGHT = 3;
    /** Why the state ended (sent to the client to choose the music fade). */
    public static final int END_NONE = 0, END_COMPLETED = 1, END_FAILED = 2, END_INTERRUPTED = 3;
    private static final String LAST_SONG = "smartcraft_exio_last_song";
    private static final DustParticleOptions EXIO = new DustParticleOptions(new Vector3f(.55F, .95F, 1F), 1.2F);

    private static final class Session {
        final ServerPlayer player; Phase phase = Phase.CHALLENGE; final int song; final long seed; final long start; long end;
        int hits;
        /** Exio killed an enemy in this duel: one point per enemy, short cooldowns, the blessing. */
        boolean blessed;
        Session(ServerPlayer player, int song, long seed, long start) { this.player = player; this.song = song; this.seed = seed; this.start = start; }
    }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** How the points work right now for a player. */
    public enum Mode { NONE, HELMET, FOUR, ONE }
    /** A player's vital points (helmet or ultimate). */
    private static final class Vision {
        final ServerPlayer player; Mode mode = Mode.NONE;
        /** Enemy -> zones it has (bit per zone FRONT..RIGHT). */
        final Map<UUID, Integer> points = new HashMap<>();
        final Map<UUID, LivingEntity> entities = new HashMap<>();
        /** Enemy -> game time it may get points again; enemy -> last single zone (so the next one differs). */
        final Map<UUID, Long> cooldowns = new HashMap<>();
        final Map<UUID, Integer> lastZone = new HashMap<>();
        boolean dirty; long lastSwing = Long.MIN_VALUE / 2, lastStrike = Long.MIN_VALUE / 2;
        Vision(ServerPlayer player) { this.player = player; }
    }
    private static final Map<UUID, Vision> VISIONS = new HashMap<>();
    /** Fewest ticks between two strikes of a player; leaves 1 tick of latency margin under the 6-tick client lunge gap. */
    private static final int STRIKE_MIN_GAP_TICKS = 5;
    /** Arrow crits run after the arrow's own damage this tick (otherwise its invulnerability window would eat one). */
    private static final List<Runnable> LATER = new ArrayList<>();
    private ExioUltimate() {}

    private static Session session(ServerPlayer player) { return SESSIONS.get(player.getUUID()); }
    public static Phase phase(ServerPlayer player) { Session s = session(player); return s == null ? Phase.IDLE : s.phase; }
    public static boolean active(ServerPlayer player) { return SESSIONS.containsKey(player.getUUID()); }
    public static int song(ServerPlayer player) { Session s = session(player); return s == null ? -1 : s.song; }
    public static long seed(ServerPlayer player) { Session s = session(player); return s == null ? 0 : s.seed; }
    public static int remaining(ServerPlayer player) {
        Session s = session(player);
        if (s == null) return 0;
        long now = CharacterAbilities.now(player);
        return (int)Math.max(0, s.phase == Phase.ACTIVE ? s.end - now : ExioBalance.CHALLENGE_TICKS - (now - s.start));
    }
    public static int hits(ServerPlayer player) { Session s = session(player); return s == null ? 0 : s.hits; }
    /** Enemy -> zone bits of its points. */
    public static Map<UUID, Integer> points(ServerPlayer player) { Vision v = VISIONS.get(player.getUUID()); return v == null ? Map.of() : Collections.unmodifiableMap(v.points); }
    public static boolean blessed(ServerPlayer player) { Session s = session(player); return s != null && s.phase == Phase.ACTIVE && s.blessed; }
    /** The points mode for this player now: the duel (four, or one after the first kill), the helmet alone, or none. */
    public static Mode mode(ServerPlayer player) {
        Session s = session(player);
        if (s != null && s.phase == Phase.ACTIVE) return s.blessed ? Mode.ONE : Mode.FOUR;
        return CharacterAbilities.wears(player, net.minecraft.world.entity.EquipmentSlot.HEAD, CharacterAbilities.EXIO) ? Mode.HELMET : Mode.NONE;
    }
    private static boolean ultimate(Mode mode) { return mode == Mode.FOUR || mode == Mode.ONE; }
    /** Tests: rescan the points now. */
    public static void scanNow(ServerPlayer player) { scan(player); }
    /** Tests: the duel starts now, without the challenge. */
    public static void duelNow(ServerPlayer player) { if (begin(player)) start(session(player)); }
    /** Tests: the duel ends now. */
    public static void endNow(ServerPlayer player) { end(player, END_INTERRUPTED); }

    // ================================================================ activation and the challenge
    /** R with the full set (gated by CharacterAbilities). Opens the challenge with a song different from the last one. */
    public static boolean begin(ServerPlayer player) {
        if (active(player)) return false;
        CompoundTag data = persisted(player);
        int last = data.contains(LAST_SONG) ? data.getInt(LAST_SONG) : -1;
        int count = ExioSongs.ALL.size();
        int song = player.getRandom().nextInt(last < 0 ? count : count - 1);
        if (last >= 0 && song >= last) song++;
        data.putInt(LAST_SONG, song);
        Session s = new Session(player, song, player.getRandom().nextLong(), CharacterAbilities.now(player));
        SESSIONS.put(player.getUUID(), s);
        AbilityNetwork.syncPlayer(player);
        return true;
    }
    /** The client's verdict. Accepted only for the running challenge and only once it could really have been played. */
    public static void challengeResult(ServerPlayer player, boolean success, int misses) {
        Session s = session(player);
        if (s == null || s.phase != Phase.CHALLENGE) return;
        long elapsed = CharacterAbilities.now(player) - s.start;
        boolean inTime = elapsed >= ExioBalance.CHALLENGE_TICKS - ExioBalance.CHALLENGE_EARLY_TOLERANCE
                && elapsed <= ExioBalance.CHALLENGE_TICKS + ExioBalance.CHALLENGE_GRACE_TICKS;
        if (success && inTime && misses <= ExioBalance.CHALLENGE_MAX_MISSES && player.isAlive()) start(s);
        else fail(s);
    }
    private static void start(Session s) {
        ServerPlayer player = s.player;
        s.phase = Phase.ACTIVE;
        s.end = CharacterAbilities.now(player) + ExioBalance.ULTIMATE_TICKS; // the duel's time starts now, not when the UI opened
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_2, SoundSource.PLAYERS, .9F, 1.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.4F, 1.2F);
        level.sendParticles(EXIO, player.getX(), player.getY() + 1, player.getZ(), 50, .5, .8, .5, .05);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 20, .4, .6, .4, .08);
        scan(player);
        AbilityNetwork.syncPlayer(player);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_START, player.position(), 0, 0);
    }
    private static void fail(Session s) {
        SESSIONS.remove(s.player.getUUID());
        if (ExioBalance.FAIL_COOLDOWN_TICKS > 0) CharacterAbilities.startCooldown(s.player, CharacterAbilities.EXIO, ExioBalance.FAIL_COOLDOWN_TICKS);
        s.player.serverLevel().playSound(null, s.player.getX(), s.player.getY(), s.player.getZ(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1, .5F);
        AbilityNetwork.exioEnd(s.player, END_FAILED);
        AbilityNetwork.syncPlayer(s.player);
    }
    /** Ends the ultimate (or a running challenge). The full cooldown starts when an ACTIVE state ends, however it ends. */
    public static void end(ServerPlayer player, int reason) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s == null) return;
        if (s.phase == Phase.ACTIVE) CharacterAbilities.startCooldown(player, CharacterAbilities.EXIO, ExioBalance.COOLDOWN_TICKS);
        if (!player.hasDisconnected()) {
            AbilityNetwork.exioEnd(player, s.phase == Phase.ACTIVE ? reason : END_FAILED);
            AbilityNetwork.syncPlayer(player);
            if (s.phase == Phase.ACTIVE) scan(player); // back to the helmet's points (or none)
        }
    }
    public static boolean forceCancel(ServerPlayer player) { boolean had = active(player); end(player, END_INTERRUPTED); return had; }

    // ================================================================ critical points
    /** World position of a point: on the side {@code zone} of the body, following the body rotation. Same math on both sides. */
    public static Vec3 point(LivingEntity e, int zone, Vec3 position, float bodyYaw) {
        float rad = bodyYaw * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad)), right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        Vec3 dir = switch (zone) { case FRONT -> forward; case BACK -> forward.reverse(); case LEFT -> right.reverse(); default -> right; };
        return position.add(0, e.getBbHeight() * ExioBalance.POINT_HEIGHT, 0).add(dir.scale(e.getBbWidth() * .5 + .06));
    }
    public static Vec3 point(LivingEntity e, int zone) { return point(e, zone, e.position(), e.yBodyRot); }
    private static boolean eligible(ServerPlayer player, LivingEntity e) {
        return e.isAlive() && AbilityTargeting.hostile(player, e) && e.distanceToSqr(player) <= ExioBalance.POINT_RANGE * ExioBalance.POINT_RANGE;
    }
    /**
     * Brings the player's points up to date for the current mode: drops points of enemies that left; gives every
     * eligible enemy without points (and off cooldown) its points: all four in the duel before the first kill, else
     * one, on a side different from its previous one. A change of mode starts the points over.
     */
    private static void scan(ServerPlayer player) {
        Mode mode = mode(player);
        Vision v = VISIONS.get(player.getUUID());
        if (mode == Mode.NONE) {
            if (v != null) { VISIONS.remove(player.getUUID()); if (!v.points.isEmpty() && !player.hasDisconnected()) AbilityNetwork.exioPoints(player, Map.of(), Map.of()); }
            return;
        }
        if (v == null) VISIONS.put(player.getUUID(), v = new Vision(player));
        long now = CharacterAbilities.now(player);
        if (v.mode != mode) {
            if (!v.points.isEmpty()) v.dirty = true;
            v.points.clear(); v.entities.clear();
            // After the first kill the short cooldown applies to every enemy at once.
            if (mode == Mode.ONE) v.cooldowns.replaceAll((id, t) -> Math.min(t, now + ExioBalance.ULT_POINT_COOLDOWN_TICKS));
            v.mode = mode;
        }
        v.cooldowns.values().removeIf(t -> t <= now);
        for (UUID id : new ArrayList<>(v.points.keySet())) {
            LivingEntity e = v.entities.get(id);
            if (e == null || e.isRemoved() || e.level() != player.level() || !eligible(player, e)) { v.points.remove(id); v.entities.remove(id); v.dirty = true; }
        }
        double r = ExioBalance.POINT_RANGE;
        for (LivingEntity e : player.serverLevel().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r), x -> eligible(player, x))) {
            UUID id = e.getUUID();
            if (v.points.containsKey(id) || v.cooldowns.containsKey(id)) continue;
            if (mode == Mode.FOUR) v.points.put(id, 15);
            else {
                int last = v.lastZone.getOrDefault(id, -1), zone = player.getRandom().nextInt(last < 0 ? 4 : 3);
                if (last >= 0 && zone >= last) zone++;
                v.points.put(id, 1 << zone); v.lastZone.put(id, zone);
            }
            v.entities.put(id, e);
            v.dirty = true;
        }
        if (v.lastZone.size() > 512) v.lastZone.keySet().retainAll(v.points.keySet());
        if (v.dirty) { v.dirty = false; AbilityNetwork.exioPoints(player, v.points, v.entities); }
    }
    /** Cooldown after an enemy's last point is used, in this mode. */
    private static int pointCooldown(Mode mode) { return mode == Mode.ONE ? ExioBalance.ULT_POINT_COOLDOWN_TICKS : ExioBalance.HELMET_POINT_COOLDOWN_TICKS; }
    /** Multiplier of the crit's normal blow in this mode. */
    private static float multiplier(Mode mode) { return ultimate(mode) ? ExioBalance.NORMAL_MULTIPLIER : ExioBalance.HELMET_MULTIPLIER; }
    /** Which of the zones in {@code mask} the shot from start to end crosses (profile entry into the given zone), or -1. */
    private static int zoneHit(int mask, Vec3 start, Vec3 end, LivingEntity target, double inflate, double margin, Vec3[] entry) {
        for (int zone = 0; zone < 4; zone++) {
            if ((mask & 1 << zone) == 0) continue;
            Vec3 at = profileHit(start, end, target, zone, target.position(), target.yBodyRot, inflate, margin);
            if (at != null) { entry[0] = at; return zone; }
        }
        return -1;
    }
    /** The zone in {@code mask} whose side faces {@code from} the most. */
    private static int facingZone(int mask, LivingEntity target, Vec3 from) {
        int best = -1; double bestDot = -2;
        Vec3 to = new Vec3(from.x - target.getX(), 0, from.z - target.getZ());
        if (to.lengthSqr() < 1.0E-6) to = new Vec3(0, 0, 1);
        to = to.normalize();
        for (int zone = 0; zone < 4; zone++) {
            if ((mask & 1 << zone) == 0) continue;
            double dot = normal(zone, target.yBodyRot).dot(to);
            if (dot > bestDot) { bestDot = dot; best = zone; }
        }
        return best;
    }
    /** Outward direction of a zone for a body yaw. */
    public static Vec3 normal(int zone, float bodyYaw) {
        float rad = bodyYaw * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad)), right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        return switch (zone) { case FRONT -> forward; case BACK -> forward.reverse(); case LEFT -> right.reverse(); default -> right; };
    }
    /**
     * True if {@code at} (a point on or near the body) lies on the profile {@code zone}: horizontally, within
     * 45° + {@code margin} degrees of that side's outward normal, seen from the body's centre.
     */
    public static boolean onProfile(Vec3 at, Vec3 position, float bodyYaw, int zone, double margin) {
        double dx = at.x - position.x, dz = at.z - position.z, len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4) return false;
        Vec3 n = normal(zone, bodyYaw);
        return (dx * n.x + dz * n.z) / len >= Math.cos(Math.toRadians(Math.min(90, 45 + margin)));
    }
    /**
     * Where the shot from {@code start} to {@code end} enters the enemy's body, if it enters it on the critical profile
     * {@code zone} (the hitbox grown by {@code inflate}); null otherwise. The shot must also come from that side: hitting
     * the body elsewhere, or through it from the other side, is a normal hit.
     */
    public static Vec3 profileHit(Vec3 start, Vec3 end, LivingEntity e, int zone, Vec3 position, float bodyYaw, double inflate, double margin) {
        var box = e.getBoundingBox().move(position.subtract(e.position())).inflate(inflate);
        if (box.contains(start)) return null;
        var entry = box.clip(start, end);
        if (entry.isEmpty()) return null;
        Vec3 n = normal(zone, bodyYaw);
        if ((start.x - position.x) * n.x + (start.z - position.z) * n.z <= 0) return null;
        return onProfile(entry.get(), position, bodyYaw, zone, margin) ? entry.get() : null;
    }
    public static boolean hits(Vec3 start, Vec3 end, LivingEntity e, int zone, Vec3 position, float bodyYaw, double inflate, double margin) {
        return profileHit(start, end, e, zone, position, bodyYaw, inflate, margin) != null;
    }
    /** True if the ray from {@code eye} along {@code look} passes within {@code radius} of {@code centre} (ahead of the eye). */
    public static boolean aims(Vec3 eye, Vec3 look, Vec3 centre, double radius, double maxDistance) {
        Vec3 to = centre.subtract(eye);
        double along = to.dot(look);
        if (along < 0 || along > maxDistance) return false;
        return to.subtract(look.scale(along)).lengthSqr() <= radius * radius;
    }
    /** True if the segment a-b passes within {@code radius} of {@code centre}. */
    public static boolean crosses(Vec3 a, Vec3 b, Vec3 centre, double radius) {
        Vec3 ab = b.subtract(a);
        double len = ab.lengthSqr();
        double t = len < 1.0E-9 ? 0 : Mth.clamp(centre.subtract(a).dot(ab) / len, 0, 1);
        return a.add(ab.scale(t)).distanceToSqr(centre) <= radius * radius;
    }
    /** Edge-to-edge distance from Exio to the enemy's hitbox, horizontally. */
    public static double gap(LivingEntity from, LivingEntity to) {
        return Math.max(0, Math.sqrt(from.distanceToSqr(to.getX(), from.getY(), to.getZ())) - to.getBbWidth() * .5);
    }

    /**
     * Melee strike requested by the client, which already checked its aim on the profile and started the lunge. Once
     * the lunge is committed the hit is consumed: the server does not re-check the exact profile (the enemy's position
     * and body rotation here differ from what the client saw by the latency, and the lunge itself moves Exio), only that
     * the enemy has a point on the side the player aims at or stands on, is in reach, is in front of the player and is
     * not behind a wall.
     */
    public static boolean strike(ServerPlayer player, int entityId) {
        Vision v = VISIONS.get(player.getUUID());
        Mode mode = mode(player);
        if (v == null || mode == Mode.NONE || v.mode != mode || !player.isAlive() || player.isSpectator()) return false;
        long now = CharacterAbilities.now(player);
        if (now - v.lastStrike < STRIKE_MIN_GAP_TICKS) return false;
        if (!(player.level().getEntity(entityId) instanceof LivingEntity target)) return false;
        Integer mask = v.points.get(target.getUUID());
        if (mask == null || mask == 0 || gap(player, target) > ExioBalance.LUNGE_RANGE + ExioBalance.STRIKE_REACH_MARGIN) return false;
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getViewVector(1).scale(ExioBalance.LUNGE_RANGE + 4));
        var box = target.getBoundingBox().inflate(ExioBalance.STRIKE_AIM_INFLATE);
        if (!box.contains(eye) && box.clip(eye, end).isEmpty()) return false;
        // Which point and where the FX go: the profile the aim still enters here, else the one Exio stands in front of.
        Vec3[] entry = new Vec3[1];
        int zone = zoneHit(mask, eye, end, target, .1, ExioBalance.SERVER_PROFILE_MARGIN, entry);
        if (zone < 0) {
            zone = facingZone(mask, target, player.position());
            if (!onProfile(player.position(), target.position(), target.yBodyRot, zone, ExioBalance.SERVER_PROFILE_MARGIN)) return false;
        }
        Vec3 centre = entry[0] != null ? entry[0] : point(target, zone);
        // No hitting through walls: the enemy must be visible from the eye (its profile or its centre).
        if (!visible(player, eye, centre) && !visible(player, eye, target.getBoundingBox().getCenter())) return false;
        v.lastStrike = now;
        // Hit 1: the player's own blow (hand or weapon + enchantments) times NORMAL_MULTIPLIER; armor applies.
        // Always as a fully charged blow: a crit is limited by the per-enemy cooldown, and any normal swing just before
        // it (e.g. one that missed the point) would otherwise leave the vanilla attack charge near 0 (20 % damage).
        float base = (float)player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        float enchant = net.minecraft.world.item.enchantment.EnchantmentHelper.getDamageBonus(player.getMainHandItem(), target.getMobType());
        float blow = (base + enchant) * multiplier(mode);
        player.resetAttackStrengthTicker();
        float before = target.getHealth() + target.getAbsorptionAmount();
        target.invulnerableTime = 0;
        boolean landed = target.hurt(player.damageSources().playerAttack(player), blow);
        if (landed) {
            player.getMainHandItem().hurtEnemy(target, player);
            player.setLastHurtMob(target);
        }
        float normal = Math.max(0, before - (target.isAlive() ? target.getHealth() + target.getAbsorptionAmount() : 0));
        if (!landed) return false; // blocked/immune: the point stays
        return crit(v, mode, target, zone, centre, normal);
    }
    private static boolean visible(ServerPlayer player, Vec3 eye, Vec3 at) {
        return player.level().clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
    /** A combo swing (cosmetic): relayed to the players watching Exio during the duel, rate limited. */
    public static void comboSwing(ServerPlayer player, int step) {
        Vision v = VISIONS.get(player.getUUID());
        if (v == null || step < 0 || step >= ExioBalance.COMBO_STEPS) return;
        long now = CharacterAbilities.now(player);
        if (now - v.lastSwing < ExioBalance.COMBO_MIN_GAP_TICKS) return;
        v.lastSwing = now;
        AbilityNetwork.exioSwing(player, step);
    }
    /** Arrows: a crit only if the arrow's path this tick crosses the point; otherwise a normal hit. Decided once per arrow. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void arrow(ProjectileImpactEvent event) {
        if (event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT || !(event.getProjectile() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof ServerPlayer player) || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return;
        Vision v = VISIONS.get(player.getUUID());
        Mode mode = mode(player);
        if (v == null || mode == Mode.NONE || v.mode != mode || arrow.getPersistentData().getBoolean("smartcraft_exio_checked")) return;
        arrow.getPersistentData().putBoolean("smartcraft_exio_checked", true);
        Integer mask = v.points.get(target.getUUID());
        if (mask == null || mask == 0) return;
        // The arrow has not moved yet this tick: its path is position -> position + motion (vanilla grows the box by 0.3 for arrows).
        Vec3 from = arrow.position();
        Vec3[] entry = new Vec3[1];
        int zone = zoneHit(mask, from, from.add(arrow.getDeltaMovement()), target, .3, ExioBalance.ARROW_PROFILE_MARGIN, entry);
        if (zone < 0) return;
        Vec3 centre = entry[0];
        // Hit 1: the arrow's own damage, times the mode's multiplier (vanilla applies it right after this event, armor included).
        arrow.setBaseDamage(arrow.getBaseDamage() * multiplier(mode));
        float before = target.getHealth() + target.getAbsorptionAmount();
        // Claim the point now (no second arrow can use it this tick); the true hit lands after the arrow's own.
        UUID id = target.getUUID();
        v.points.put(id, mask & ~(1 << zone));
        LATER.add(() -> {
            float normal = Math.max(0, before - (target.isAlive() ? target.getHealth() + target.getAbsorptionAmount() : 0));
            if (VISIONS.get(player.getUUID()) != v || v.mode != mode) return;
            v.points.merge(id, 1 << zone, (x, y) -> x | y);
            crit(v, mode, target, zone, centre, normal);
        });
    }
    /**
     * After the normal hit ({@code normal} = what it really took): consumes the point, then hit 2 (true damage), heal,
     * speed and FX. If the normal hit already killed the enemy there is no true hit, but the point is still used.
     */
    private static boolean crit(Vision v, Mode mode, LivingEntity target, int zone, Vec3 centre, float normal) {
        UUID id = target.getUUID();
        Integer mask = v.points.get(id);
        if (mask == null || (mask & 1 << zone) == 0) return false;
        ServerPlayer player = v.player;
        ServerLevel level = player.serverLevel();
        float dealt = 0;
        if (target.isAlive()) {
            DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TRUE_DAMAGE), player);
            float before = target.getHealth() + target.getAbsorptionAmount();
            target.invulnerableTime = 0; // a separate hit, right after the normal one
            if (target.hurt(source, ExioBalance.trueDamage(target)))
                dealt = Math.max(0, before - (target.isAlive() ? target.getHealth() + target.getAbsorptionAmount() : 0));
        }
        // That point is used; the enemy's last one starts its cooldown.
        int left = mask & ~(1 << zone);
        if (left != 0 && target.isAlive()) v.points.put(id, left);
        else {
            v.points.remove(id); v.entities.remove(id);
            v.cooldowns.put(id, CharacterAbilities.now(player) + pointCooldown(mode));
        }
        Session s = session(player);
        if (s != null && s.phase == Phase.ACTIVE) s.hits++;
        // Every crit gives speed; only the duel's heal.
        if (ultimate(mode)) player.heal(ExioBalance.heal(normal + dealt)); // both hits, as really dealt
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ExioBalance.SPEED_TICKS, ExioBalance.SPEED_AMPLIFIER, false, false, true));
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, centre.x, centre.y, centre.z, 24, .15, .15, .15, .6);
        level.sendParticles(EXIO, centre.x, centre.y, centre.z, 30, .2, .25, .2, .15);
        if (ultimate(mode)) level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 2, player.getZ(), 2, .3, .1, .3, 0);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2F, 1.2F);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.4F, 1.3F);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, .8F, 1.6F);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_CRIT, centre, dealt, normal);
        AbilityNetwork.exioPoints(player, v.points, v.entities);
        AbilityNetwork.syncPlayer(player);
        return true;
    }

    // ================================================================ ticking and cleanup
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!LATER.isEmpty()) { var todo = new ArrayList<>(LATER); LATER.clear(); todo.forEach(Runnable::run); }
        for (Session s : new ArrayList<>(SESSIONS.values())) {
            ServerPlayer player = s.player;
            long now = CharacterAbilities.now(player);
            if (player.isRemoved() || !player.isAlive()) { end(player, END_INTERRUPTED); continue; }
            if (!CharacterAbilities.fullSet(player, CharacterAbilities.EXIO)) { end(player, END_INTERRUPTED); continue; }
            if (s.phase == Phase.CHALLENGE) {
                if (now - s.start > ExioBalance.CHALLENGE_TICKS + ExioBalance.CHALLENGE_GRACE_TICKS) fail(s);
                continue;
            }
            if (now >= s.end) { end(player, END_COMPLETED); continue; }
            if (now % 4 == 0) player.serverLevel().sendParticles(EXIO, player.getX(), player.getY() + .1, player.getZ(), 2, .3, 0, .3, .01);
            if (s.blessed) blessing(player, now);
        }
        // Points: every helmet wearer, and everyone who had points (to clear them).
        var server = event.getServer();
        if (server.overworld().getGameTime() % ExioBalance.POINT_SCAN_TICKS == 0) {
            Set<ServerPlayer> todo = new HashSet<>();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p.isAlive() && CharacterAbilities.wears(p, net.minecraft.world.entity.EquipmentSlot.HEAD, CharacterAbilities.EXIO)) todo.add(p);
            for (Vision v : VISIONS.values()) todo.add(v.player);
            for (ServerPlayer p : todo) {
                if (p.isRemoved() || !p.isAlive()) { VISIONS.remove(p.getUUID()); continue; }
                scan(p);
            }
        }
    }
    /** The blessing: a green area around Exio that keeps him and his allies in it (team mates, his pets) on Regeneration III. */
    private static void blessing(ServerPlayer player, long now) {
        ServerLevel level = player.serverLevel();
        double r = ExioBalance.BLESSING_RADIUS;
        for (LivingEntity p : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                x -> x.isAlive() && !x.isSpectator() && x.distanceToSqr(player) <= r * r && AbilityTargeting.allied(player, x))) {
            var effect = p.getEffect(MobEffects.REGENERATION);
            if (effect == null || effect.getAmplifier() < ExioBalance.BLESSING_AMPLIFIER || effect.getDuration() <= 20)
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, ExioBalance.BLESSING_AMPLIFIER, false, false, true));
        }
        if (now % 3 == 0) for (int i = 0; i < 4; i++) {
            double a = (now * .15 + i * Math.PI / 2) % (Math.PI * 2);
            level.sendParticles(BLESS, player.getX() + Math.cos(a) * r, player.getY() + .15, player.getZ() + Math.sin(a) * r, 1, 0, .05, 0, 0);
        }
        if (now % 20 == 0) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + .5, player.getZ(), 6, r * .5, .3, r * .5, 0);
    }
    private static final DustParticleOptions BLESS = new DustParticleOptions(new Vector3f(.35F, 1F, .45F), 1.4F);
    /** Exio's first kill in the duel: the blessing, and one point per enemy from now on (short cooldowns). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void kill(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) return;
        Session s = session(player);
        LivingEntity dead = event.getEntity();
        // hostile() without its "alive" check (it is dying now).
        if (s == null || s.phase != Phase.ACTIVE || s.blessed || dead.isSpectator()
                || !(dead instanceof net.minecraft.world.entity.player.Player || dead instanceof net.minecraft.world.entity.monster.Enemy)
                || dead.getType().is(AdministrativeEffects.PROTECTED) || !AbilityTargeting.enemy(player, dead)) return;
        s.blessed = true;
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 1.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5F, 1.2F);
        level.sendParticles(BLESS, player.getX(), player.getY() + 1, player.getZ(), 40, ExioBalance.BLESSING_RADIUS * .5, .5, ExioBalance.BLESSING_RADIUS * .5, .02);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_BLESSING, player.position(), 0, 0);
        AbilityNetwork.syncPlayer(player);
        LATER.add(() -> { if (player.isAlive()) scan(player); });
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) { end(player, END_INTERRUPTED); VISIONS.remove(player.getUUID()); }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { end(player, END_INTERRUPTED); VISIONS.remove(player.getUUID()); }
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, END_INTERRUPTED);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); VISIONS.clear(); LATER.clear(); }
    private static CompoundTag persisted(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
}

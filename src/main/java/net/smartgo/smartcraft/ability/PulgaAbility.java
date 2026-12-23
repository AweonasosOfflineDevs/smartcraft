package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.PulgaBall;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Franco's special, "100 FPS: La Pulga". Server-authoritative state machine (nothing persisted except the cooldown):
 * <pre>
 * IDLE -R-> RUNNING (max 16 s: +60 % speed, world in slow motion, left-click dribbles)
 *        -R or timeout-> SHOOTING (rooted: wind-up, charge, ball set, kick, recovery) -> COOLDOWN (90 s) -> IDLE
 * </pre>
 * The client only asks ("shoot", "dribble opportunity N"); opportunities, the combo, aim and damage are decided here.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class PulgaAbility {
    public enum Phase { IDLE, RUNNING, SHOOTING, COOLDOWN }
    /** Visual events broadcast with {@link AbilityNetwork.PulgaVisual}. */
    public enum Event { STATE, DRIBBLE, KICK, DISCHARGE, BLAST }
    public enum EndReason { COMPLETED, DIED, LOGGED_OUT, DIMENSION_CHANGED, SET_BROKEN, FORCED, INVALID }
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "pulga"));
    private static final UUID SPEED_ID = UUID.fromString("1e3f9b70-2a6c-4d5e-8f17-c4b2a9d6e053");
    private static final DustParticleOptions SKY = new DustParticleOptions(new Vector3f(.45F, .78F, 1F), 1.3F);
    private static final DustParticleOptions WHITE = new DustParticleOptions(new Vector3f(1F, 1F, 1F), 1.1F);

    /** One dribble prompt, tied to one enemy. Consumed at most once. */
    private record Opportunity(int id, LivingEntity target, long expires) {}
    private static final class Session {
        final ServerPlayer player; final long start; final ResourceKey<Level> dimension;
        Phase phase = Phase.RUNNING; long shotStart; Vec3 anchor; boolean launched;
        int combo; Opportunity opportunity; int nextOpportunity = 1;
        /** Dribbled enemies, in order (they receive the discharge). */
        final Map<UUID, LivingEntity> dribbled = new LinkedHashMap<>();
        /** Missed enemies cannot offer a new prompt until this game time. */
        final Map<UUID, Long> retry = new HashMap<>();
        Session(ServerPlayer player, long start, ResourceKey<Level> dimension) { this.player = player; this.start = start; this.dimension = dimension; }
    }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private PulgaAbility() {}

    // ---------------------------------------------------------------- queries
    private static Session session(Entity entity) {
        if (SESSIONS.isEmpty() || entity.level().isClientSide) return null;
        Session s = SESSIONS.get(entity.getUUID());
        return s != null && s.player == entity ? s : null;
    }
    /** True during RUNNING or SHOOTING. */
    public static boolean active(Entity entity) { return session(entity) != null; }
    /** Franco is in the speed force (exempt from every slow-motion field). */
    public static boolean running(Entity entity) { return active(entity); }
    public static Phase phase(ServerPlayer player) {
        Session s = session(player);
        if (s != null) return s.phase;
        return CharacterAbilities.cooldown(player, CharacterAbilities.FRANCO) > 0 ? Phase.COOLDOWN : Phase.IDLE;
    }
    public static int phaseRemaining(ServerPlayer player) {
        Session s = session(player); long now = CharacterAbilities.now(player);
        if (s == null) return CharacterAbilities.cooldown(player, CharacterAbilities.FRANCO);
        return (int)Math.max(0, s.phase == Phase.RUNNING ? Math.min(PulgaBalance.RUN_TICKS, s.start + PulgaBalance.RUN_TICKS - now) : s.shotStart + PulgaBalance.SHOT_TICKS - now);
    }
    /** Franco is still posing in the activation intro (anchored, no dribbles, no shot yet). */
    public static boolean intro(ServerPlayer player) { Session s = session(player); return s != null && intro(s, CharacterAbilities.now(player)); }
    private static boolean intro(Session s, long now) { return s.phase == Phase.RUNNING && now < s.start; }
    public static int combo(ServerPlayer player) { Session s = session(player); return s == null ? 0 : s.combo; }
    public static int elapsed(ServerPlayer player) {
        Session s = session(player); if (s == null) return -1;
        long now = CharacterAbilities.now(player);
        return (int)(now - (s.phase == Phase.RUNNING ? s.start : s.shotStart));
    }
    /** Id of the open dribble prompt, or 0. */
    public static int opportunity(ServerPlayer player) { Session s = session(player); return s == null || s.opportunity == null ? 0 : s.opportunity.id; }
    public static LivingEntity opportunityTarget(ServerPlayer player) { Session s = session(player); return s == null || s.opportunity == null ? null : s.opportunity.target; }
    public static int opportunityRemaining(ServerPlayer player) {
        Session s = session(player); if (s == null || s.opportunity == null) return 0;
        return (int)Math.max(0, s.opportunity.expires - CharacterAbilities.now(player));
    }

    /** Hostile mobs and rival players only; never allies, pets, passive animals, armor stands or protected types. */
    public static boolean enemy(ServerPlayer caster, LivingEntity target) {
        return AbilityTargeting.hostile(caster, target);
    }

    // ---------------------------------------------------------------- activation and input
    public static boolean begin(ServerPlayer player) {
        if (!CharacterAbilities.canUse(player, CharacterAbilities.FRANCO) || SESSIONS.containsKey(player.getUUID())
                || player.isPassenger() || player.isSleeping()) return false;
        // The run clock starts after the intro; until then the session is RUNNING with a future start (see intro()).
        Session s = new Session(player, CharacterAbilities.now(player) + PulgaBalance.INTRO_TICKS, player.level().dimension());
        s.anchor = player.position();
        player.setSprinting(false); player.setDeltaMovement(Vec3.ZERO); player.hurtMarked = true;
        SESSIONS.put(player.getUUID(), s);
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, "La Pulga", PulgaBalance.SPEED_BONUS, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        WorldSlowdown.add(key(player), player, PulgaBalance.SLOW_RADIUS, PulgaBalance.SLOW_FACTOR);
        visual(player, s, Event.STATE, -1, 0, player.position());
        AbilityNetwork.syncPlayer(player);
        sound(player, PulgaSounds.activate(), 1F, 1.2F);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(SKY, player.getX(), player.getY() + 1, player.getZ(), 40, .5, .7, .5, .05);
            level.sendParticles(WHITE, player.getX(), player.getY() + 1, player.getZ(), 25, .5, .7, .5, .05);
        }
        return true;
    }
    private static Object key(ServerPlayer player) { return "pulga:" + player.getUUID(); }

    /** R during the run: stop and take the shot (with whatever power is stored, even 0 dribbles). */
    public static boolean shoot(ServerPlayer player) {
        Session s = session(player);
        if (s == null || s.phase != Phase.RUNNING || intro(s, CharacterAbilities.now(player))) return false;
        startShot(s);
        return true;
    }
    /** Left click on an open prompt. Validated here: right id, not expired, not consumed, target still valid and close. */
    public static boolean dribble(ServerPlayer player, int opportunityId) {
        Session s = session(player);
        if (s == null || s.phase != Phase.RUNNING || s.opportunity == null || s.opportunity.id != opportunityId) { AbilityNetwork.syncPlayer(player); return false; }
        Opportunity o = s.opportunity; long now = CharacterAbilities.now(player);
        LivingEntity target = o.target;
        boolean valid = now <= o.expires + 2 && target.level() == player.level() && enemy(player, target)
                && horizontal(player, target) <= PulgaBalance.DRIBBLE_RANGE + PulgaBalance.DRIBBLE_TOLERANCE;
        s.opportunity = null;
        if (!valid) { s.retry.put(target.getUUID(), now + PulgaBalance.DRIBBLE_RETRY); AbilityNetwork.syncPlayer(player); return false; }
        s.dribbled.put(target.getUUID(), target);
        s.combo++;
        // Which side to go around: away from the enemy's own facing, so Franco slips past its weak side.
        Vec3 toTarget = target.position().subtract(player.position());
        Vec3 look = Vec3.directionFromRotation(0, target.getYRot());
        float side = toTarget.x * look.z - toTarget.z * look.x >= 0 ? 1 : -1;
        visual(player, s, Event.DRIBBLE, target.getId(), side, target.position());
        AbilityNetwork.syncPlayer(player);
        sound(player, PulgaSounds.dribble(), 1F, 1.7F);
        if (player.level() instanceof ServerLevel level)
            level.sendParticles(SKY, target.getX(), target.getY() + target.getBbHeight() * .5, target.getZ(), 14, .35, .4, .35, .02);
        return true;
    }

    // ---------------------------------------------------------------- tick
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) return;
        for (Session s : new ArrayList<>(SESSIONS.values())) {
            ServerPlayer player = s.player;
            EndReason invalid = invalid(s);
            if (invalid != null) { end(player, invalid); continue; }
            long now = CharacterAbilities.now(player);
            if (s.phase == Phase.RUNNING) {
                if (now < s.start) { anchor(s); continue; }
                if (now == s.start) {
                    sound(player, PulgaSounds.activate(), .8F, 1.8F);
                    if (player.level() instanceof ServerLevel level)
                        level.sendParticles(SKY, player.getX(), player.getY() + .2, player.getZ(), 30, .6, .1, .6, .15);
                }
                if (now - s.start >= PulgaBalance.RUN_TICKS) { startShot(s); continue; }
                opportunities(s, now);
            } else {
                anchor(s);
                long t = now - s.shotStart;
                if (!s.launched && t >= PulgaBalance.SHOT_KICK_TICK) { s.launched = true; launch(s); }
                if (t == PulgaBalance.SHOT_KICK_TICK - 7) sound(player, PulgaSounds.charge(), .9F, 1.6F);
                if (t >= PulgaBalance.SHOT_TICKS) end(player, EndReason.COMPLETED);
            }
        }
    }
    private static EndReason invalid(Session s) {
        ServerPlayer p = s.player;
        if (p.hasDisconnected()) return EndReason.LOGGED_OUT;
        if (!p.isAlive()) return EndReason.DIED;
        if (!p.level().dimension().equals(s.dimension)) return EndReason.DIMENSION_CHANGED;
        if (p.isRemoved() || p.isSpectator()) return EndReason.INVALID;
        if (!CharacterAbilities.fullSet(p, CharacterAbilities.FRANCO)) return EndReason.SET_BROKEN;
        return null;
    }
    private static double horizontal(Entity a, Entity b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
    /** Opens at most one prompt at a time: the closest valid enemy, favouring the one in front of Franco. */
    private static void opportunities(Session s, long now) {
        ServerPlayer player = s.player;
        if (s.opportunity != null) {
            Opportunity o = s.opportunity;
            boolean gone = !o.target.isAlive() || o.target.level() != player.level()
                    || horizontal(player, o.target) > PulgaBalance.DRIBBLE_RANGE + PulgaBalance.DRIBBLE_TOLERANCE;
            if (now <= o.expires && !gone) return;
            s.retry.put(o.target.getUUID(), now + PulgaBalance.DRIBBLE_RETRY);
            s.opportunity = null;
            AbilityNetwork.syncPlayer(player);
        }
        double range = PulgaBalance.DRIBBLE_RANGE;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        LivingEntity best = null; double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(range, PulgaBalance.DRIBBLE_HEIGHT, range), e -> enemy(player, e))) {
            if (s.dribbled.containsKey(e.getUUID()) || s.retry.getOrDefault(e.getUUID(), 0L) > now) continue;
            double d = horizontal(player, e);
            if (d > range || Math.abs(e.getY() - player.getY()) > PulgaBalance.DRIBBLE_HEIGHT || !player.hasLineOfSight(e)) continue;
            Vec3 to = e.position().subtract(player.position()); to = new Vec3(to.x, 0, to.z);
            double facing = to.lengthSqr() < 1.0E-6 ? 1 : to.normalize().dot(forward);
            double score = d - 1.2 * facing;
            if (score < bestScore) { bestScore = score; best = e; }
        }
        if (best == null) return;
        s.opportunity = new Opportunity(s.nextOpportunity++, best, now + PulgaBalance.DRIBBLE_WINDOW);
        AbilityNetwork.syncPlayer(player);
    }

    // ---------------------------------------------------------------- the shot
    private static void startShot(Session s) {
        ServerPlayer player = s.player;
        s.phase = Phase.SHOOTING; s.shotStart = CharacterAbilities.now(player); s.anchor = player.position();
        s.opportunity = null;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED_ID);
        player.setSprinting(false); player.setDeltaMovement(Vec3.ZERO); player.hurtMarked = true;
        visual(player, s, Event.STATE, -1, 0, s.anchor);
        AbilityNetwork.syncPlayer(player);
    }
    private static void anchor(Session s) {
        ServerPlayer p = s.player;
        p.setDeltaMovement(new Vec3(0, Math.min(0, p.getDeltaMovement().y), 0)); p.setSprinting(false);
        if (p.isPassenger()) p.stopRiding();
        if (Math.abs(p.getX() - s.anchor.x) + Math.abs(p.getZ() - s.anchor.z) > 1.0E-3)
            p.connection.teleport(s.anchor.x, p.getY(), s.anchor.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
    }
    /** Where the ball is set before the kick (in front of the feet), never inside a wall. */
    public static Vec3 ballSpot(LivingEntity player) {
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 chest = player.position().add(0, .3, 0), spot = chest.add(forward.scale(.75));
        var clip = player.level().clip(new ClipContext(chest, spot, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return clip.getType() == HitResult.Type.MISS ? spot : chest;
    }
    /** Aim: the enemy under the crosshair, else the closest one inside a narrow cone around it; their head if any. */
    public static LivingEntity aimTarget(ServerPlayer player) {
        LivingEntity looked = AbilityTargeting.lookedAt(player, PulgaBalance.RANGE);
        if (looked != null && enemy(player, looked)) return looked;
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double cos = Math.cos(Math.toRadians(PulgaBalance.AIM_CONE)), bestCos = cos;
        LivingEntity best = null;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(PulgaBalance.RANGE), e -> enemy(player, e))) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double d = to.length();
            if (d < 1.0E-3 || d > PulgaBalance.RANGE) continue;
            double c = to.scale(1 / d).dot(look);
            if (c > bestCos && player.hasLineOfSight(e)) { bestCos = c; best = e; }
        }
        return best;
    }
    private static void launch(Session s) {
        ServerPlayer player = s.player;
        if (!(player.level() instanceof ServerLevel level)) return;
        float damage = PulgaBalance.damage(s.combo);
        LivingEntity target = aimTarget(player);
        Vec3 spot = ballSpot(player);
        Vec3 aim = target != null ? target.getEyePosition().subtract(spot) : player.getLookAngle();
        if (aim.lengthSqr() < 1.0E-6) aim = player.getLookAngle();
        PulgaBall ball = new PulgaBall(ModEntities.PULGA_BALL.get(), level);
        ball.setOwner(player);
        ball.setup(spot, aim.normalize().scale(PulgaBalance.PROJECTILE_SPEED), damage, target);
        level.addFreshEntity(ball);
        visual(player, s, Event.KICK, target == null ? -1 : target.getId(), 0, spot);
        sound(player, PulgaSounds.kick(), 1.2F, .7F);
        sound(player, PulgaSounds.launch(), 1F, 1.3F);
        level.sendParticles(ParticleTypes.FLASH, spot.x, spot.y, spot.z, 1, 0, 0, 0, 0);
        level.sendParticles(SKY, spot.x, spot.y, spot.z, 24, .3, .2, .3, .1);
        // Discharge: every dribbled enemy takes the stored power at once. The aimed target is left to the ball,
        // so nobody is hit twice by the same play.
        float discharge = damage * PulgaBalance.DISCHARGE_FRACTION;
        for (LivingEntity victim : s.dribbled.values()) {
            if (victim == target || victim.level() != level || !enemy(player, victim)) continue;
            if (hit(player, victim, discharge))
                visual(player, s, Event.DISCHARGE, victim.getId(), 0, victim.position().add(0, victim.getBbHeight() * .5, 0));
        }
        if (!s.dribbled.isEmpty()) sound(player, PulgaSounds.discharge(), .8F, 1.6F);
    }
    /** Single damage entry point (ball and discharge). i-frames are cleared so a stored hit is never swallowed. */
    public static boolean hit(ServerPlayer caster, LivingEntity target, float amount) {
        DamageSource source = new DamageSource(caster.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), caster);
        target.invulnerableTime = 0;
        boolean hit = target instanceof EnderDragon dragon ? dragon.hurt(dragon.head, source, amount) : target.hurt(source, amount);
        if (hit && caster.level() instanceof ServerLevel level) {
            double y = target.getY() + target.getBbHeight() * .5;
            level.sendParticles(SKY, target.getX(), y, target.getZ(), 18, .3, .4, .3, .05);
            level.sendParticles(ParticleTypes.CRIT, target.getX(), y, target.getZ(), 10, .3, .4, .3, .3);
        }
        return hit;
    }
    /** Impact blast (visual + sound only: no blocks broken, no area damage). Called by the ball. */
    public static void blast(ServerLevel level, LivingEntity owner, Vec3 at) {
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, .4, .4, .4, 0);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(SKY, at.x, at.y, at.z, 50, .8, .8, .8, .15);
        level.sendParticles(WHITE, at.x, at.y, at.z, 30, .7, .7, .7, .1);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 30, .2, .2, .2, .35);
        level.playSound(null, at.x, at.y, at.z, PulgaSounds.blast(), SoundSource.PLAYERS, 2F, 1F);
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1F, 1.4F);
        if (owner instanceof ServerPlayer player) AbilityNetwork.pulgaBlast(player, at);
    }

    // ---------------------------------------------------------------- end
    /** Ends the play at once. The cooldown starts in every case (shot fired or interrupted). */
    public static void end(ServerPlayer player, EndReason reason) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s == null) return;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED_ID);
        WorldSlowdown.remove(key(player));
        CharacterAbilities.startCooldown(player, CharacterAbilities.FRANCO, PulgaBalance.COOLDOWN_TICKS);
        if (reason == EndReason.LOGGED_OUT || player.hasDisconnected()) return;
        AbilityNetwork.pulga(player, Phase.IDLE, 0, s.combo, Event.STATE, -1, 0, player.position());
        AbilityNetwork.syncPlayer(player);
        if (player.isAlive()) sound(player, PulgaSounds.end(), .7F, 1.4F);
    }
    public static boolean forceCancel(ServerPlayer player) { boolean had = SESSIONS.containsKey(player.getUUID()); end(player, EndReason.FORCED); return had; }
    /** Ends every running play (tests, admin tools). */
    public static void cancelAll() { for (Session s : new ArrayList<>(SESSIONS.values())) end(s.player, EndReason.FORCED); }

    private static void visual(ServerPlayer player, Session s, Event event, int target, float side, Vec3 at) {
        AbilityNetwork.pulga(player, s.phase, elapsed(player), s.combo, event, target, side, at);
    }
    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    // ---------------------------------------------------------------- restrictions while shooting
    @SubscribeEvent public static void attackEntity(AttackEntityEvent event) { Session s = session(event.getEntity()); if (s != null && s.phase == Phase.SHOOTING) event.setCanceled(true); }
    @SubscribeEvent public static void useItem(PlayerInteractEvent.RightClickItem event) { Session s = session(event.getEntity()); if (s != null && s.phase == Phase.SHOOTING) event.setCanceled(true); }
    @SubscribeEvent public static void useBlock(PlayerInteractEvent.RightClickBlock event) { Session s = session(event.getEntity()); if (s != null && s.phase == Phase.SHOOTING) event.setCanceled(true); }
    @SubscribeEvent public static void pearl(EntityTeleportEvent.EnderPearl event) { if (active(event.getPlayer())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void travel(EntityTravelToDimensionEvent event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void command(EntityTeleportEvent.TeleportCommand event) { if (event.getEntity() instanceof ServerPlayer p && active(p)) end(p, EndReason.FORCED); }

    // ---------------------------------------------------------------- lifecycle
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) end(player, EndReason.DIED);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, EndReason.LOGGED_OUT);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) end(player, EndReason.DIMENSION_CHANGED);
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SESSIONS.containsKey(player.getUUID())
                && !CharacterAbilities.fullSet(player, CharacterAbilities.FRANCO)) end(player, EndReason.SET_BROKEN);
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer caster) {
            Session s = session(caster);
            if (s != null) AbilityNetwork.pulgaTo(watcher, caster, s.phase, elapsed(caster), s.combo);
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); }

    /** Exposed for tests: damage the next shot would deal. */
    public static float storedDamage(ServerPlayer player) { return PulgaBalance.damage(combo(player)); }
}

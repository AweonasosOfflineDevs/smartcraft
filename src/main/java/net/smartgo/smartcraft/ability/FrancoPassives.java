package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Franco's piece passives (fast assassin), all server-authoritative:
 * <ul>
 * <li>FEET, Aceleración cinética: running (straight, turning, jumping) builds momentum 0..1 in four levels; levels give
 *     speed and, from level 3, extra melee damage. Hits and jumps keep it; standing or walking too long drains it.</li>
 * <li>LEGS, Reflejos imposibles: chance to dodge a melee hit or a projectile completely (the projectile flies on).</li>
 * <li>HEAD, Visión de la Pulga: marks nearby enemies, also behind walls. Client-side only (FrancoPassivesClient):
 *     the client already knows the entities it tracks; nothing is revealed that the client did not have.</li>
 * <li>CHEST, Falta táctica: a melee hit from behind shoves the mob forward and knocks it down, stunned; bosses only get
 *     a short stun. Per-target cooldown.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class FrancoPassives {
    /** FX kinds sent to clients (AbilityNetwork.FrancoFx). */
    public static final int FX_MOMENTUM = 0, FX_DODGE = 1, FX_FOUL = 2, FX_STUN_END = 3;
    private static final UUID SPEED = UUID.fromString("3f0c1a6e-5b7d-4d2e-9a61-8c4f2b9e7d10"),
            STUN_SLOW = UUID.fromString("a2d94c3b-1e6f-4b8a-8d27-5f3e0c9b6a44");
    private static final DustParticleOptions SILVER = new DustParticleOptions(new Vector3f(.8F, .9F, 1F), 1.1F);
    private static final DustParticleOptions SKY = new DustParticleOptions(new Vector3f(.45F, .75F, 1F), .9F);

    private static final class Run { final ServerPlayer player; float momentum; int idle, level, sentLevel = -1; float sent = -1; Vec3 last;
        Run(ServerPlayer player) { this.player = player; this.last = player.position(); } }
    private record Stun(LivingEntity entity, long end, boolean boss) {}
    private static final Map<UUID, Run> RUNS = new HashMap<>();
    private static final Map<UUID, Stun> STUNS = new HashMap<>();
    /** Target -> game time a new foul is allowed. */
    private static final Map<UUID, Long> FOUL_READY = new HashMap<>();
    /** Shoves queued this tick, applied after vanilla knockback so they are not halved by it. */
    private static final List<Runnable> SHOVES = new ArrayList<>();
    private static final String DODGED = "smartcraft_franco_dodged", HIT = "smartcraft_franco_hit";
    private FrancoPassives() {}

    public static boolean wears(LivingEntity entity, EquipmentSlot slot) { return CharacterAbilities.wears(entity, slot, CharacterAbilities.FRANCO); }

    // ================================================================ FEET: Aceleración cinética
    public static float momentum(ServerPlayer player) { Run r = RUNS.get(player.getUUID()); return r == null ? 0 : r.momentum; }
    public static int level(ServerPlayer player) { return FrancoBalance.level(momentum(player)); }
    /** Test hook: sets the momentum as if he had been running. */
    public static void setMomentum(ServerPlayer player, float value) {
        Run r = RUNS.computeIfAbsent(player.getUUID(), id -> new Run(player));
        r.momentum = Mth.clamp(value, 0, 1); r.idle = 0; apply(r);
    }
    /** One server tick of the boots for one player. Running = sprinting and really covering ground (air included). */
    public static void tickMomentum(ServerPlayer player) {
        Run r = RUNS.get(player.getUUID());
        // Respawning or leaving the End makes a new player object: never keep the old one.
        if (r != null && r.player != player) { RUNS.remove(player.getUUID()); r = null; }
        if (!wears(player, EquipmentSlot.FEET) || !player.isAlive() || player.isSpectator()) {
            if (r != null) { r.momentum = 0; apply(r); RUNS.remove(player.getUUID()); }
            return;
        }
        if (r == null) RUNS.put(player.getUUID(), r = new Run(player));
        Vec3 now = player.position();
        double moved = now.subtract(r.last).horizontalDistance();
        r.last = now;
        boolean running = player.isSprinting() && moved >= FrancoBalance.RUN_SPEED * .6 && moved < 4
                && !player.isPassenger() && !player.isFallFlying();
        if (running) { r.idle = 0; r.momentum = r.momentum + FrancoBalance.MOMENTUM_GAIN > .999F ? 1 : r.momentum + FrancoBalance.MOMENTUM_GAIN; }
        else if (++r.idle > FrancoBalance.MOMENTUM_GRACE) r.momentum = Math.max(0, r.momentum - FrancoBalance.MOMENTUM_DECAY);
        apply(r);
        // Level 1: small sparks; 2+: the client draws the trail.
        if (r.level >= 1 && running && player.tickCount % (r.level >= 3 ? 1 : 3) == 0) {
            Vec3 back = player.getLookAngle().multiply(1, 0, 1).normalize().scale(-.4);
            player.serverLevel().sendParticles(r.level >= 4 ? SKY : ParticleTypes.CLOUD, player.getX() + back.x, player.getY() + .15, player.getZ() + back.z,
                    r.level >= 4 ? 3 : 1, .12, .05, .12, .01);
        }
    }
    /** Keeps the speed modifier and the clients in step with the momentum. */
    private static void apply(Run r) {
        int level = FrancoBalance.level(r.momentum);
        var speed = r.player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (level != r.level || speed != null && (FrancoBalance.LEVEL_SPEED[level] > 0) != (speed.getModifier(SPEED) != null)) {
            if (speed != null) {
                speed.removeModifier(SPEED);
                if (FrancoBalance.LEVEL_SPEED[level] > 0) speed.addTransientModifier(new AttributeModifier(SPEED, "Aceleración cinética",
                        FrancoBalance.LEVEL_SPEED[level], AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            if (level > r.level && level >= 2) r.player.serverLevel().playSound(null, r.player.getX(), r.player.getY(), r.player.getZ(),
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, .25F + .1F * level, 1.2F + .15F * level);
            r.level = level;
        }
        if (r.player.connection != null && (r.level != r.sentLevel || Math.abs(r.momentum - r.sent) >= .04F || r.momentum == 0 && r.sent != 0)) {
            r.sent = r.momentum; r.sentLevel = r.level;
            AbilityNetwork.francoFx(r.player, FX_MOMENTUM, r.momentum, 0);
        }
    }
    /** Bonus melee damage when accelerated (level 3 and 4). */
    public static float momentumDamage(ServerPlayer player) { return FrancoBalance.LEVEL_DAMAGE[level(player)]; }
    private static boolean melee(DamageSource source, LivingEntity attacker) {
        return source.getEntity() == attacker && source.getDirectEntity() == attacker && !source.isIndirect();
    }

    // ================================================================ LEGS: Reflejos imposibles
    /** Projectiles: decide once per projectile; a dodged one flies through him. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void projectile(ProjectileImpactEvent event) {
        if (event.isCanceled() || !(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer player)) return;
        if (!wears(player, EquipmentSlot.LEGS) || !player.isAlive()) return;
        Projectile projectile = event.getProjectile();
        if (projectile.getOwner() == player) return;
        var tag = projectile.getPersistentData();
        if (tag.getBoolean(HIT)) return;
        if (!tag.getBoolean(DODGED)) {
            if (player.getRandom().nextFloat() >= FrancoBalance.DODGE_PROJECTILE) { tag.putBoolean(HIT, true); return; }
            tag.putBoolean(DODGED, true);
            dodge(player, projectile.getDeltaMovement(), true);
        }
        event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY); // the projectile keeps flying through him
    }
    /** Melee: each real hit rolls. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !wears(player, EquipmentSlot.LEGS)) return;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || !melee(event.getSource(), attacker) || attacker == player) return;
        // Hits that the invulnerability window would swallow anyway do not roll.
        if (player.invulnerableTime > 10 || player.isInvulnerableTo(event.getSource())) return;
        if (player.getRandom().nextFloat() >= FrancoBalance.DODGE_MELEE) return;
        event.setCanceled(true);
        dodge(player, player.position().subtract(attacker.position()), false);
    }
    /** Sidestep perpendicular to the incoming direction (random side), silver afterimage for everybody. */
    static void dodge(ServerPlayer player, Vec3 incoming, boolean projectile) {
        Vec3 flat = new Vec3(incoming.x, 0, incoming.z);
        if (flat.lengthSqr() < 1.0E-4) flat = player.getLookAngle().multiply(1, 0, 1);
        flat = flat.normalize();
        float side = player.getRandom().nextBoolean() ? 1 : -1;
        Vec3 step = new Vec3(-flat.z * side, 0, flat.x * side).scale(FrancoBalance.DODGE_STEP);
        player.setDeltaMovement(player.getDeltaMovement().add(step.x, player.onGround() ? .12 : 0, step.z));
        player.hurtMarked = true;
        ServerLevel level = player.serverLevel();
        level.sendParticles(SILVER, player.getX(), player.getY() + 1, player.getZ(), 18, .25, .5, .25, .02);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, .8F, 1.6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2F, 1.4F);
        AbilityNetwork.francoFx(player, FX_DODGE, side, projectile ? 1 : 0);
    }

    // ================================================================ CHEST: Falta táctica  +  FEET: damage bonus
    @SubscribeEvent public static void hurt(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || !melee(event.getSource(), player)) return;
        LivingEntity target = event.getEntity();
        if (target == player) return;
        if (wears(player, EquipmentSlot.FEET)) {
            float bonus = momentumDamage(player);
            if (bonus > 0) {
                event.setAmount(event.getAmount() * (1 + bonus));
                player.serverLevel().sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() * .6, target.getZ(), 8, .2, .2, .2, .3);
            }
        }
        if (wears(player, EquipmentSlot.CHEST)) tryFoul(player, target);
    }
    /** True if the attacker is behind the target (within the configured cone). */
    public static boolean behind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = Vec3.directionFromRotation(0, target.getYRot());
        Vec3 toAttacker = attacker.position().subtract(target.position()).multiply(1, 0, 1);
        if (toAttacker.lengthSqr() < 1.0E-4) return false;
        return facing.dot(toAttacker.normalize()) <= -FrancoBalance.FOUL_BEHIND;
    }
    public static boolean boss(LivingEntity target) { return target.getType().is(Tags.EntityTypes.BOSSES); }
    public static boolean stunned(LivingEntity entity) { return STUNS.containsKey(entity.getUUID()); }
    static boolean tryFoul(ServerPlayer player, LivingEntity target) {
        if (!(target instanceof Mob) || !AbilityTargeting.hostile(player, target) || !behind(player, target) || stunned(target)) return false;
        long now = CharacterAbilities.now(player);
        Long ready = FOUL_READY.get(target.getUUID());
        if (ready != null && ready > now) return false;
        FOUL_READY.put(target.getUUID(), now + FrancoBalance.FOUL_TARGET_COOLDOWN);
        boolean boss = boss(target);
        int ticks = boss ? FrancoBalance.FOUL_BOSS_STUN_TICKS : FrancoBalance.FOUL_STUN_TICKS;
        STUNS.put(target.getUUID(), new Stun(target, now + ticks, boss));
        var speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) { speed.removeModifier(STUN_SLOW); speed.addTransientModifier(new AttributeModifier(STUN_SLOW, "Falta táctica", -1, AttributeModifier.Operation.MULTIPLY_TOTAL)); }
        Vec3 push = target.position().subtract(player.position()).multiply(1, 0, 1);
        if (push.lengthSqr() < 1.0E-4) push = player.getLookAngle().multiply(1, 0, 1);
        Vec3 dir = push.normalize();
        double strength = (boss ? FrancoBalance.FOUL_BOSS_PUSH : FrancoBalance.FOUL_PUSH) * (1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) * .5);
        SHOVES.add(() -> {
            if (!target.isAlive()) return;
            target.setDeltaMovement(dir.x * strength, boss ? target.getDeltaMovement().y : FrancoBalance.FOUL_LIFT, dir.z * strength);
            target.hurtMarked = true;
        });
        if (target instanceof Mob mob) mob.getNavigation().stop();
        ServerLevel level = player.serverLevel();
        // Referee whistle (two short high flute notes) and the thud of the tackle.
        level.playSound(null, target.getX(), target.getY(), target.getZ(), PulgaSounds.whistle(), SoundSource.PLAYERS, 1.6F, 2F);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), PulgaSounds.whistle(), SoundSource.PLAYERS, 1.2F, 1.89F);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1F, .8F);
        level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + .2, target.getZ(), 10, .3, .1, .3, .05);
        float yaw = (float)(Mth.atan2(dir.x, dir.z) * Mth.RAD_TO_DEG);
        AbilityNetwork.francoFxAt(target, FX_FOUL, yaw, ticks, boss);
        return true;
    }
    /** A stunned mob cannot hit anything (melee or projectiles it owns). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void stunnedAttack(LivingAttackEvent event) {
        if (!event.isCanceled() && event.getSource().getEntity() instanceof LivingEntity attacker && stunned(attacker)) event.setCanceled(true);
    }
    private static void endStun(Stun stun) {
        STUNS.remove(stun.entity.getUUID());
        var speed = stun.entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(STUN_SLOW);
        if (!stun.entity.isRemoved()) AbilityNetwork.francoFxAt(stun.entity, FX_STUN_END, 0, 0, stun.boss);
    }

    // ================================================================ ticking, lifecycle
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) tickMomentum(player);
    }
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!SHOVES.isEmpty()) { var todo = new ArrayList<>(SHOVES); SHOVES.clear(); todo.forEach(Runnable::run); }
        if (STUNS.isEmpty()) { if (FOUL_READY.size() > 256) FOUL_READY.clear(); return; }
        for (Stun stun : new ArrayList<>(STUNS.values())) {
            LivingEntity e = stun.entity;
            if (e.isRemoved() || !e.isAlive() || stun.end <= CharacterAbilities.now(e)) { endStun(stun); continue; }
            if (e instanceof Mob mob) { mob.getNavigation().stop(); mob.setJumping(false); }
            if (e instanceof Creeper creeper) creeper.setSwellDir(-1);
            if (e.tickCount % 6 == 0) ((ServerLevel)e.level()).sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + e.getBbHeight() + .2, e.getZ(), 2, .2, .05, .2, 0);
        }
        long now = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() == null ? 0
                : net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().overworld().getGameTime();
        FOUL_READY.values().removeIf(t -> t <= now);
    }
    @SubscribeEvent public static void died(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        Stun stun = STUNS.get(event.getEntity().getUUID());
        if (stun != null) endStun(stun);
        if (event.getEntity() instanceof ServerPlayer player) { Run r = RUNS.remove(player.getUUID()); if (r != null) { r.momentum = 0; apply(r); } }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity());
    }
    private static void forget(net.minecraft.world.entity.player.Player player) {
        RUNS.remove(player.getUUID());
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        forget(event.getEntity());
    }
    /** New watchers get Franco's momentum and the knocked-down state of mobs. */
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher)) return;
        Entity target = event.getTarget();
        if (target instanceof ServerPlayer franco) { float m = momentum(franco); if (m > 0) AbilityNetwork.francoFxTo(watcher, franco, FX_MOMENTUM, m, 0, false); }
        Stun stun = STUNS.get(target.getUUID());
        if (stun != null) AbilityNetwork.francoFxTo(watcher, stun.entity, FX_FOUL, stun.entity.getYRot(),
                (int)(stun.end - CharacterAbilities.now(stun.entity)), stun.boss);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { RUNS.clear(); STUNS.clear(); FOUL_READY.clear(); SHOVES.clear(); }
}

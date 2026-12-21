package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Controlled, local slow motion. The server tick rate and the world time are never touched: every source
 * (an active "La Pulga") slows only what is inside its radius, and only while it lasts.
 *
 * <ul>
 *   <li><b>Living mobs</b>: whole ticks are skipped ({@link LivingEvent.LivingTickEvent} is cancelable) with a
 *       per-entity accumulator, so at factor 0.4 they run 2 of every 5 ticks: movement, AI, attack timers, falling.</li>
 *   <li><b>Players</b> simulate their own movement on their client, so their ticks cannot be skipped. They get
 *       transient speed/attack-speed modifiers here, slower item use, and their client receives the factor
 *       (SlowVisual) to slow its own falling/jumping and mining.</li>
 *   <li><b>Projectiles</b> (no cancelable tick in Forge 1.20.1): velocity (and fireball acceleration) scaled on
 *       entry and restored on exit. Gravity is not scaled, so arrows drop a bit more while slowed.</li>
 * </ul>
 * One registry for every source: overlapping sources never stack (the strongest factor wins), and everything is
 * recomputed every {@link #REFRESH_TICKS} ticks (at once when a source starts or ends, or an entity leaves the level).
 * Exempt: the sources' own entities (an active Franco and his ball), spectators.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class WorldSlowdown {
    private static final UUID SPEED_ID = UUID.fromString("6f0d3a8e-5c1b-4f6e-9a54-2d0c1f7e8b11");
    private static final UUID ATTACK_ID = UUID.fromString("0b7e4c22-91d3-4a8f-b6e5-73f1a9c2d4e8");
    /** Persistent marker on slowed projectiles, so a chunk saved mid-slow restores their speed when it loads. */
    private static final String PROJECTILE_TAG = "smartcraft_slowed";

    private record Source(Entity center, double radius, float factor) {}
    private static final Map<Object, Source> SOURCES = new LinkedHashMap<>();
    /** Entities currently slowed (server side, identity keys) and their factor. */
    private static final Map<Entity, Float> AFFECTED = new HashMap<>();
    private static final Map<Entity, Float> TICK_BUDGET = new HashMap<>(), USE_BUDGET = new HashMap<>();
    /** Ticks between two scans of the area around each source. */
    private static final int REFRESH_TICKS = 3;
    private WorldSlowdown() {}

    // ---------------------------------------------------------------- sources
    /** Starts (or moves) a slow-motion field following {@code center}. {@code key} identifies the source. */
    public static void add(Object key, Entity center, double radius, float factor) {
        SOURCES.put(key, new Source(center, radius, Math.max(.05F, Math.min(1, factor))));
        refresh();
    }
    /** Removes a source and immediately restores everything it was slowing (unless another source still covers it). */
    public static void remove(Object key) {
        if (SOURCES.remove(key) != null) refresh();
    }
    public static boolean hasSources() { return !SOURCES.isEmpty(); }
    /** Current factor of an entity (1 = normal speed). Server side. */
    public static float factor(Entity entity) { return AFFECTED.getOrDefault(entity, 1F); }
    private static boolean exempt(Entity entity) {
        if (entity.isSpectator() || entity.isRemoved()) return true;
        for (Source s : SOURCES.values()) {
            if (entity == s.center) return true;
            if (entity instanceof Projectile projectile && projectile.getOwner() == s.center) return true;
        }
        return PulgaAbility.running(entity);
    }

    // ---------------------------------------------------------------- recompute
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        if (SOURCES.isEmpty() ? !AFFECTED.isEmpty() : event.getServer().getTickCount() % REFRESH_TICKS == 0) refresh();
    }
    /** Rebuilds the affected set from the sources and applies/restores the differences. */
    public static void refresh() {
        Map<Entity, Float> next = new HashMap<>();
        for (Source s : SOURCES.values()) {
            Entity center = s.center;
            if (center.isRemoved() || !(center.level() instanceof ServerLevel level)) continue;
            double r2 = s.radius * s.radius;
            AABB box = center.getBoundingBox().inflate(s.radius);
            for (Entity e : level.getEntities((Entity)null, box, e -> (e instanceof LivingEntity || e instanceof Projectile) && e.distanceToSqr(center) <= r2)) {
                if (exempt(e)) continue;
                next.merge(e, s.factor, Math::min);
            }
        }
        for (var it = AFFECTED.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Float now = next.get(entry.getKey());
            if (now == null || !now.equals(entry.getValue())) { restore(entry.getKey(), entry.getValue()); it.remove(); }
        }
        for (var entry : next.entrySet()) {
            if (AFFECTED.containsKey(entry.getKey())) continue;
            AFFECTED.put(entry.getKey(), entry.getValue());
            apply(entry.getKey(), entry.getValue());
        }
    }
    private static void apply(Entity entity, float factor) {
        if (entity instanceof Player player) {
            modifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, "La Pulga slow motion", factor);
            modifier(player.getAttribute(Attributes.ATTACK_SPEED), ATTACK_ID, "La Pulga slow motion", factor);
        } else if (entity instanceof Projectile projectile) {
            scaleProjectile(projectile, factor);
            projectile.getPersistentData().putFloat(PROJECTILE_TAG, factor);
        }
        if (entity instanceof LivingEntity) AbilityNetwork.slow(entity, factor);
    }
    private static void restore(Entity entity, float factor) {
        TICK_BUDGET.remove(entity); USE_BUDGET.remove(entity);
        if (entity instanceof Player player) {
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID);
            removeModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATTACK_ID);
        } else if (entity instanceof Projectile projectile && projectile.getPersistentData().contains(PROJECTILE_TAG)) {
            scaleProjectile(projectile, 1 / factor);
            projectile.getPersistentData().remove(PROJECTILE_TAG);
        }
        if (entity instanceof LivingEntity && !entity.isRemoved()) AbilityNetwork.slow(entity, 1F);
    }
    private static void modifier(AttributeInstance attribute, UUID id, String name, float factor) {
        if (attribute == null) return;
        attribute.removeModifier(id);
        // Transient: never written to the player's NBT, so a crash can not leave anyone slowed.
        attribute.addTransientModifier(new AttributeModifier(id, name, factor - 1, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
    private static void removeModifier(AttributeInstance attribute, UUID id) { if (attribute != null) attribute.removeModifier(id); }
    private static void scaleProjectile(Projectile projectile, double k) {
        projectile.setDeltaMovement(projectile.getDeltaMovement().scale(k));
        if (projectile instanceof AbstractHurtingProjectile fireball) {
            fireball.xPower *= k; fireball.yPower *= k; fireball.zPower *= k;
        }
        projectile.hasImpulse = true;
    }

    // ---------------------------------------------------------------- the slowing itself
    /** Mobs: run only {@code factor} of their ticks. Players are never skipped (their client owns movement). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (AFFECTED.isEmpty() || entity.level().isClientSide || entity instanceof Player) return;
        Float factor = AFFECTED.get(entity);
        if (factor == null) return;
        if (!runs(TICK_BUDGET, entity, factor)) event.setCanceled(true);
    }
    /** Eating, drinking, drawing a bow... progress at the slowed rate (players; mobs already skip whole ticks). */
    @SubscribeEvent public static void useTick(LivingEntityUseItemEvent.Tick event) {
        LivingEntity entity = event.getEntity();
        if (AFFECTED.isEmpty() || entity.level().isClientSide || !(entity instanceof Player)) return;
        Float factor = AFFECTED.get(entity);
        if (factor != null && !runs(USE_BUDGET, entity, factor)) event.setDuration(event.getDuration() + 1);
    }
    /** Mining is slowed on the server too (the client applies the same factor so the crack animation matches). */
    @SubscribeEvent public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        if (AFFECTED.isEmpty() || event.getEntity().level().isClientSide) return;
        Float factor = AFFECTED.get(event.getEntity());
        if (factor != null) event.setNewSpeed(event.getNewSpeed() * factor);
    }
    /** Shared accumulator: true when this tick should run. */
    public static boolean runs(Map<? super LivingEntity, Float> budget, LivingEntity entity, float factor) {
        float value = budget.getOrDefault(entity, 0F) + factor;
        boolean run = value >= 1;
        budget.put(entity, run ? value - 1 : value);
        return run;
    }

    // ---------------------------------------------------------------- lifecycle
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        Entity entity = event.getEntity();
        Float factor = AFFECTED.remove(entity);
        if (factor != null) restore(entity, factor);
        SOURCES.values().removeIf(s -> s.center == entity);
    }
    /** A projectile saved while slowed gets its speed back when its chunk loads again. */
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Projectile projectile)) return;
        var data = projectile.getPersistentData();
        if (data.contains(PROJECTILE_TAG) && !AFFECTED.containsKey(projectile)) {
            float factor = data.getFloat(PROJECTILE_TAG);
            if (factor > 0) scaleProjectile(projectile, 1 / factor);
            data.remove(PROJECTILE_TAG);
        }
    }
    /** Late watchers learn that an entity is slowed. */
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof LivingEntity living) {
            Float factor = AFFECTED.get(living);
            if (factor != null) AbilityNetwork.slowTo(watcher, living, factor);
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        SOURCES.clear(); AFFECTED.clear(); TICK_BUDGET.clear(); USE_BUDGET.clear();
    }
}

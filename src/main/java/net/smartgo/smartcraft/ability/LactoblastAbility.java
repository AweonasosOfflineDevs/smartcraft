package net.smartgo.smartcraft.ability;

import java.util.*;
import com.mojang.logging.LogUtils;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;
import org.slf4j.Logger;

/**
 * Kannodi's special, Lactoblast MK-IV. Server-authoritative state machine:
 * IDLE -> CHARGING (1.5 s) -> FIRING (6 s) -> COOLDOWN (60 s from activation) -> IDLE.
 * Only CHARGING/FIRING are stored here (in memory, never persisted): any session that is not
 * explicitly ticked forward expires by time, so a caster can never stay frozen or invulnerable.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class LactoblastAbility {
    private static final Logger LOGGER = LogUtils.getLogger();
    public enum Phase { IDLE, CHARGING, FIRING, COOLDOWN }
    /** What ended a session. The cooldown is kept in every case (it started on activation). */
    public enum EndReason { COMPLETED, DIED, LOGGED_OUT, DIMENSION_CHANGED, SET_BROKEN, FORCED, INVALID }
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "lactoblast"));
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1F, .82F, .3F), 1.1F);

    private static final class Session {
        final ServerPlayer player; final long start; final ResourceKey<Level> dimension; final Vec3 anchor;
        int pulses; boolean firing, chargeSound;
        Session(ServerPlayer player, long start, ResourceKey<Level> dimension, Vec3 anchor) {
            this.player = player; this.start = start; this.dimension = dimension; this.anchor = anchor;
        }
        long fireStart() { return start + LactoblastBalance.CHARGE_TICKS; }
        long end() { return start + LactoblastBalance.TOTAL_TICKS; }
    }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Target currently receiving a beam pulse: its vanilla knockback is suppressed. */
    private static LivingEntity applying;
    private LactoblastAbility() {}

    // ---------------------------------------------------------------- state queries
    /** True while CHARGING or FIRING. This is the only switch for immobility and invulnerability. */
    public static boolean active(LivingEntity entity) {
        if (SESSIONS.isEmpty() || entity.level().isClientSide) return false;
        Session s = SESSIONS.get(entity.getUUID());
        return s != null && s.player == entity && CharacterAbilities.now(entity) < s.end();
    }
    public static Phase phase(ServerPlayer player) {
        if (active(player)) return CharacterAbilities.now(player) < SESSIONS.get(player.getUUID()).fireStart() ? Phase.CHARGING : Phase.FIRING;
        return CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) > 0 ? Phase.COOLDOWN : Phase.IDLE;
    }
    /** Ticks left in the current phase (cooldown ticks in COOLDOWN, 0 in IDLE). */
    public static int phaseRemaining(ServerPlayer player) {
        long now = CharacterAbilities.now(player);
        return switch (phase(player)) {
            case CHARGING -> (int)(SESSIONS.get(player.getUUID()).fireStart() - now);
            case FIRING -> (int)(SESSIONS.get(player.getUUID()).end() - now);
            case COOLDOWN -> CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI);
            case IDLE -> 0;
        };
    }
    /** Ticks elapsed since activation, or -1 when no session exists. */
    public static int elapsed(ServerPlayer player) {
        Session s = SESSIONS.get(player.getUUID());
        return s == null || s.player != player ? -1 : (int)(CharacterAbilities.now(player) - s.start);
    }

    // ---------------------------------------------------------------- activation
    public static boolean begin(ServerPlayer player) {
        if (!CharacterAbilities.canUse(player, CharacterAbilities.KANNODI) || SESSIONS.containsKey(player.getUUID())
                || player.isPassenger() || player.isSleeping() || player.isFallFlying() || player.isSwimming()) return false;
        Session s = new Session(player, CharacterAbilities.now(player), player.level().dimension(), player.position());
        SESSIONS.put(player.getUUID(), s);
        CharacterAbilities.startCooldown(player, CharacterAbilities.KANNODI, LactoblastBalance.COOLDOWN_TICKS);
        player.stopUsingItem(); player.setSprinting(false); player.setShiftKeyDown(false);
        player.setDeltaMovement(Vec3.ZERO); player.hurtMarked = true;
        AbilityNetwork.lactoblast(player, Phase.CHARGING, 0, s.anchor);
        AbilityNetwork.syncPlayer(player);
        sound(player, LactoblastSounds.prepare(), 1F, 1.3F);
        return true;
    }

    /** Ends the session immediately. Safe to call repeatedly and for players without a session. */
    public static void end(ServerPlayer player, EndReason reason) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) return;
        SESSIONS.remove(player.getUUID());
        if (reason != EndReason.COMPLETED) LOGGER.debug("Lactoblast of {} ended early: {}", player.getGameProfile().getName(), reason);
        if (reason == EndReason.LOGGED_OUT || player.hasDisconnected()) return;
        AbilityNetwork.lactoblast(player, Phase.IDLE, 0, s.anchor);
        AbilityNetwork.syncPlayer(player);
        if (player.isAlive()) sound(player, LactoblastSounds.end(), 1F, 1.1F);
    }
    /** Administrative / test escape hatch. */
    public static boolean forceCancel(ServerPlayer player) {
        boolean had = SESSIONS.containsKey(player.getUUID());
        end(player, EndReason.FORCED); return had;
    }

    // ---------------------------------------------------------------- server tick
    public static void tick() {
        if (SESSIONS.isEmpty()) return;
        for (Session s : new ArrayList<>(SESSIONS.values())) {
            ServerPlayer player = s.player;
            EndReason invalid = invalid(s);
            if (invalid != null) { end(player, invalid); continue; }
            long now = CharacterAbilities.now(player);
            if (now >= s.end()) { end(player, EndReason.COMPLETED); continue; }
            anchor(s);
            if (!s.chargeSound && now >= s.start + LactoblastBalance.CHARGE_TICKS / 2) {
                s.chargeSound = true; sound(player, LactoblastSounds.charge(), .8F, 1.4F);
            }
            if (!s.firing && now >= s.fireStart()) {
                s.firing = true;
                AbilityNetwork.lactoblast(player, Phase.FIRING, (int)(now - s.start), s.anchor);
                AbilityNetwork.syncPlayer(player);
                sound(player, LactoblastSounds.fire(), 1.2F, 1.6F);
            }
            if (s.firing) {
                long due = Math.min(LactoblastBalance.PULSES, (now - s.fireStart()) / LactoblastBalance.DAMAGE_INTERVAL + 1);
                // At most one pulse per tick, so a hitch can never stack several hits into one moment.
                if (s.pulses < due) { pulse(player); s.pulses++; }
            }
        }
    }
    private static EndReason invalid(Session s) {
        ServerPlayer p = s.player;
        if (p.hasDisconnected()) return EndReason.LOGGED_OUT;
        if (!p.isAlive()) return EndReason.DIED;
        if (!p.level().dimension().equals(s.dimension)) return EndReason.DIMENSION_CHANGED;
        if (p.isRemoved() || p.isSpectator()) return EndReason.INVALID;
        if (!CharacterAbilities.fullSet(p, CharacterAbilities.KANNODI)) return EndReason.SET_BROKEN;
        return null;
    }
    /** Hard position lock. His own rotation, sent as relative (so 0): the aim is never touched. Passing 0 would turn him south. */
    private static void anchor(Session s) {
        ServerPlayer p = s.player;
        p.setDeltaMovement(Vec3.ZERO); p.fallDistance = 0;
        p.setSprinting(false); p.setShiftKeyDown(false);
        if (p.isPassenger()) p.stopRiding();
        if (p.isFallFlying()) p.stopFallFlying();
        if (p.position().distanceToSqr(s.anchor) > 1.0E-6)
            p.connection.teleport(s.anchor.x, s.anchor.y, s.anchor.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
    }

    // ---------------------------------------------------------------- damage
    /** One combined hit per target: all four lasers are summed first (avoids losing hits to hurtTime). */
    public static Map<LivingEntity, Integer> pulse(ServerPlayer player) {
        LactoblastGeometry.Beam[] beams = LactoblastGeometry.serverBeams(player);
        Map<LivingEntity, Integer> masks = new LinkedHashMap<>();
        for (Entity e : player.level().getEntities(player, LactoblastGeometry.bounds(beams), e -> !e.isSpectator())) {
            LivingEntity target = owner(e);
            if (target == null || target == player) continue;
            int mask = LactoblastGeometry.hitMask(e.getBoundingBox(), beams);
            if (mask != 0) masks.merge(target, mask, (a, b) -> a | b);
        }
        Map<LivingEntity, Integer> hits = new LinkedHashMap<>();
        for (var entry : masks.entrySet()) {
            LivingEntity target = entry.getKey();
            if (!eligible(player, target)) continue;
            int lasers = LactoblastGeometry.count(entry.getValue());
            if (apply(player, target, lasers)) hits.put(target, lasers);
        }
        return hits;
    }
    private static LivingEntity owner(Entity entity) {
        if (entity instanceof LivingEntity living) return living;
        if (entity instanceof net.minecraftforge.entity.PartEntity<?> part && part.getParent() instanceof LivingEntity living) return living;
        return null;
    }
    /** No allies, tamed pets of allies, PvP-disabled players, protected types, armor stands or non-mobs. */
    public static boolean eligible(ServerPlayer caster, LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || target instanceof ArmorStand
                || !(target instanceof Player || target instanceof Mob)) return false;
        if (target.getType().is(AdministrativeEffects.PROTECTED)) return false;
        return AbilityTargeting.enemy(caster, target);
    }
    public static float rawDamage(AbilityBalance.TargetKind kind, int lasers) {
        return LactoblastBalance.damagePerLaser(kind) * Math.max(0, Math.min(LactoblastBalance.LASERS, lasers));
    }
    /** Armor penetration = a fraction of the target's armor points is ignored; enchantments/Resistance still apply. */
    public static float finalDamage(LivingEntity target, int lasers) {
        var kind = AbilityTargeting.kind(target);
        float armor = (float)(target.getArmorValue() * (1 - LactoblastBalance.armorPenetration(kind)));
        float toughness = (float)target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        return CombatRules.getDamageAfterAbsorb(rawDamage(kind, lasers), armor, toughness);
    }
    private static boolean apply(ServerPlayer caster, LivingEntity target, int lasers) {
        DamageSource source = new DamageSource(caster.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DAMAGE), caster);
        float amount = finalDamage(target, lasers);
        boolean hit;
        applying = target;
        try {
            hit = target instanceof EnderDragon dragon ? dragon.hurt(dragon.head, source, amount) : target.hurt(source, amount);
        } finally { applying = null; }
        if (hit && caster.level() instanceof ServerLevel level) {
            double y = target.getY() + target.getBbHeight() * .5;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), y, target.getZ(), 4 + 2 * lasers, .25, .3, .25, .08);
            level.sendParticles(GOLD, target.getX(), y, target.getZ(), 3 * lasers, .3, .35, .3, 0);
        }
        return hit;
    }
    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    // ---------------------------------------------------------------- invulnerability: every damage entry point (but /kill and the void)
    private static boolean blocks(LivingEvent event, DamageSource source) { return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && active(event.getEntity()); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(LivingAttackEvent event) { if (blocks(event, event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hurt(LivingHurtEvent event) { if (blocks(event, event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void damage(LivingDamageEvent event) { if (blocks(event, event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void knockback(LivingKnockBackEvent event) {
        if (event.getEntity() == applying || active(event.getEntity())) event.setCanceled(true);
    }
    /** Removes the caster from the explosion: no damage and no push (also no ClientboundExplodePacket knockback). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void explosion(ExplosionEvent.Detonate event) {
        if (!SESSIONS.isEmpty()) event.getAffectedEntities().removeIf(e -> e instanceof LivingEntity living && active(living));
    }
    /** Harmful effects (slowness, levitation, stuns from other mods...) cannot be applied while channeling. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void effect(MobEffectEvent.Applicable event) {
        if (active(event.getEntity()) && event.getEffectInstance().getEffect().getCategory() == MobEffectCategory.HARMFUL)
            event.setResult(Event.Result.DENY);
    }

    // ---------------------------------------------------------------- immobility: displacement entry points
    @SubscribeEvent public static void pearl(EntityTeleportEvent.EnderPearl event) { if (active(event.getPlayer())) event.setCanceled(true); }
    @SubscribeEvent public static void chorus(EntityTeleportEvent.ChorusFruit event) { if (active(event.getEntityLiving())) event.setCanceled(true); }
    /** Operator teleports win: the session is cancelled (cooldown kept) and the teleport proceeds. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void command(EntityTeleportEvent.TeleportCommand event) { forced(event.getEntity()); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void spread(EntityTeleportEvent.SpreadPlayersCommand event) { forced(event.getEntity()); }
    private static void forced(Entity entity) { if (entity instanceof ServerPlayer player && SESSIONS.containsKey(player.getUUID())) end(player, EndReason.FORCED); }
    /** Portals cannot pull the caster away mid-ability. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void travel(EntityTravelToDimensionEvent event) {
        if (event.getEntity() instanceof LivingEntity living && active(living)) event.setCanceled(true);
    }
    @SubscribeEvent public static void mount(EntityMountEvent event) {
        if (event.isMounting() && (event.getEntityMounting() instanceof LivingEntity a && active(a)
                || event.getEntityBeingMounted() instanceof LivingEntity b && active(b))) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- no other actions while channeling
    @SubscribeEvent public static void attackEntity(AttackEntityEvent event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void useItem(PlayerInteractEvent.RightClickItem event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void useBlock(PlayerInteractEvent.RightClickBlock event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void hitBlock(PlayerInteractEvent.LeftClickBlock event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void interactAt(PlayerInteractEvent.EntityInteractSpecific event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void startUse(LivingEntityUseItemEvent.Start event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent event) { if (active(event.getPlayer())) event.setCanceled(true); }

    // ---------------------------------------------------------------- lifecycle
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) { if (event.phase == TickEvent.Phase.END) tick(); }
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
                && !CharacterAbilities.fullSet(player, CharacterAbilities.KANNODI)) end(player, EndReason.SET_BROKEN);
    }
    /** Late watchers see an ongoing cast at the right point of its animation. */
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer caster && active(caster)) {
            Session s = SESSIONS.get(caster.getUUID());
            AbilityNetwork.lactoblastTo(watcher, caster, phase(caster), elapsed(caster), s.anchor);
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); applying = null; }
}

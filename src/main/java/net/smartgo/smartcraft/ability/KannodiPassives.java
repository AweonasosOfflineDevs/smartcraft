package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Kannodi's piece passives, all server-authoritative:
 * <ul>
 * <li>HELMET, Euforia: a lethal hit leaves him at 1 HP and starts EUFORIA (more attack damage, less critical damage
 *     taken, cannot die from covered damage) for 8 s; 180 s persisted cooldown.</li>
 * <li>CHEST, Vitalidad: +20 max health (an item attribute modifier, see CharacterArmorProfile); this class only keeps
 *     the extra health across relogs and refills it on respawn.</li>
 * <li>LEGS, Clavos de la Venganza: damage actually taken from enemies fills a reserve; when full, the player releases
 *     it with its key and every enemy in range takes 60 % of it; 10 s cooldown from the release.</li>
 * <li>FEET, Caída nula: no fall damage from any height, the landing sounds still play.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class KannodiPassives {
    public static final ResourceKey<DamageType> NAILS_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "kannodi_nails"));
    /** Cooldown keys in the shared character data (CharacterAbilities). */
    public static final String EUFORIA = "kannodi.euforia", NAILS = "kannodi.nails";
    private static final String CHARGE = "smartcraft_kannodi_nails", HEALTH = "smartcraft_kannodi_health";
    private static final UUID EUFORIA_DAMAGE = UUID.fromString("6b1e2c55-90a4-4f0e-b7d3-3c1f6a0e8d21");
    private static final UUID EUFORIA_SPEED = UUID.fromString("a4d7e9b2-3f61-4c8a-9e05-71b2c6d48f13");
    private static final DustParticleOptions RAGE = new DustParticleOptions(new Vector3f(.85F, .05F, .05F), 1.4F);
    private static final DustParticleOptions IRON = new DustParticleOptions(new Vector3f(.62F, .64F, .68F), 1F);
    /** FX kinds sent to clients (AbilityNetwork.KannodiFx). */
    public static final int FX_EUFORIA = 0, FX_EUFORIA_END = 1, FX_NAILS = 2, FX_CHARGE = 3,
            /** Lactosil: he points at an enemy (value = its entity id, duration = pose ticks). */
            FX_POINT = 4;

    /** Running EUFORIA states (player and game time it ends). Memory only: a restart/relog never leaves a buff behind. */
    private record Rage(ServerPlayer player, long end) {}
    private static final Map<UUID, Rage> EUFORIA_END = new HashMap<>();
    /** Players whose saved extra health must be restored once equipment modifiers are back (login) / refilled (respawn). */
    private static final Set<UUID> RESTORE = new HashSet<>(), REFILL = new HashSet<>();
    private KannodiPassives() {}

    public static boolean wears(LivingEntity entity, EquipmentSlot slot) { return CharacterAbilities.wears(entity, slot, CharacterAbilities.KANNODI); }

    // ================================================================ HELMET: Euforia
    public static boolean euforia(LivingEntity entity) { return EUFORIA_END.containsKey(entity.getUUID()); }
    public static int euforiaRemaining(ServerPlayer player) {
        Rage rage = EUFORIA_END.get(player.getUUID());
        return rage == null ? 0 : (int)Math.max(0, rage.end - CharacterAbilities.now(player));
    }
    public static int euforiaCooldown(Player player) { return CharacterAbilities.cooldown(player, EUFORIA); }

    /**
     * Trigger: a hit that leaves him at 2 hearts or less (final damage, after armor). A hit that would have killed him
     * leaves him exactly at 2 hearts instead. /kill and the void are not covered.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void lowHealth(LivingDamageEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !wears(player, EquipmentSlot.HEAD)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || euforia(player) || euforiaCooldown(player) > 0) return;
        float after = player.getHealth() - event.getAmount();
        if (after > KannodiBalance.EUFORIA_TRIGGER_HEALTH) return;
        if (after < KannodiBalance.EUFORIA_SURVIVE_HEALTH) event.setAmount(Math.max(0, player.getHealth() - KannodiBalance.EUFORIA_SURVIVE_HEALTH));
        startEuforia(player);
    }
    /** Backup and protection during EUFORIA: lethal damage that the passive covers (everything but /kill and the void). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void lethal(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !wears(player, EquipmentSlot.HEAD)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (euforia(player)) { survive(player); event.setCanceled(true); return; }
        if (euforiaCooldown(player) > 0) return;
        survive(player); event.setCanceled(true);
        startEuforia(player);
    }
    private static void survive(ServerPlayer player) {
        player.setHealth(KannodiBalance.EUFORIA_SURVIVE_HEALTH);
        player.deathTime = 0;
    }
    static void startEuforia(ServerPlayer player) {
        long now = CharacterAbilities.now(player);
        EUFORIA_END.put(player.getUUID(), new Rage(player, now + KannodiBalance.EUFORIA_TICKS));
        CharacterAbilities.startCooldown(player, EUFORIA, KannodiBalance.EUFORIA_COOLDOWN_TICKS);
        var damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) {
            damage.removeModifier(EUFORIA_DAMAGE);
            damage.addTransientModifier(new AttributeModifier(EUFORIA_DAMAGE, "Euforia de Kannodi", KannodiBalance.EUFORIA_DAMAGE_BONUS,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        var speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed != null) {
            speed.removeModifier(EUFORIA_SPEED);
            speed.addTransientModifier(new AttributeModifier(EUFORIA_SPEED, "Euforia de Kannodi (velocidad)", KannodiBalance.EUFORIA_ATTACK_SPEED_BONUS,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        AbilityNetwork.kannodiFx(player, FX_EUFORIA, 0, KannodiBalance.EUFORIA_TICKS);
        AbilityNetwork.syncPlayer(player);
        var level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.4F, .8F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, .7F, .6F);
        level.sendParticles(RAGE, player.getX(), player.getY() + 1, player.getZ(), 60, .5, .8, .5, .08);
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, player.getX(), player.getY() + 2.1, player.getZ(), 6, .4, .2, .4, 0);
    }
    /** Ends EUFORIA and removes everything it added. Safe to call when it is not running. */
    public static void endEuforia(ServerPlayer player) {
        if (EUFORIA_END.remove(player.getUUID()) == null) return;
        var damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.removeModifier(EUFORIA_DAMAGE);
        var speed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (speed != null) speed.removeModifier(EUFORIA_SPEED);
        if (!player.hasDisconnected()) { AbilityNetwork.kannodiFx(player, FX_EUFORIA_END, 0, 0); AbilityNetwork.syncPlayer(player); }
    }
    /**
     * Life steal during EUFORIA: Kannodi heals a share of the damage he really deals (after armor, capped at the health
     * the target had left), from any of his hits: melee, projectiles, nails.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void lifeSteal(LivingDamageEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || !euforia(player)) return;
        LivingEntity target = event.getEntity();
        if (target == player || !player.isAlive()) return;
        float dealt = Math.min(event.getAmount(), target.getHealth() + target.getAbsorptionAmount());
        if (dealt <= 0) return;
        player.heal(dealt * KannodiBalance.EUFORIA_LIFE_STEAL);
        // A few red sparks so the heal reads.
        player.serverLevel().sendParticles(RAGE, player.getX(), player.getY() + 1.2, player.getZ(), 6, .3, .4, .3, .02);
    }
    /** Critical hits against Kannodi in EUFORIA only get part of their bonus. Only his own incoming crits change. */
    @SubscribeEvent public static void critical(CriticalHitEvent event) {
        if (!(event.getTarget() instanceof ServerPlayer target) || !euforia(target)) return;
        boolean crit = event.getResult() == Event.Result.ALLOW || event.getResult() == Event.Result.DEFAULT && event.isVanillaCritical();
        if (!crit) return;
        event.setDamageModifier(critModifier(event.getDamageModifier()));
    }
    public static float critModifier(float modifier) { return 1 + (modifier - 1) * (1 - KannodiBalance.EUFORIA_CRIT_REDUCTION); }

    // ================================================================ LEGS: Clavos de la Venganza
    private static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    public static float charge(Player player) { return data(player).getFloat(CHARGE); }
    static void setCharge(Player player, float value) { data(player).putFloat(CHARGE, Mth.clamp(value, 0, KannodiBalance.NAILS_MAX_CHARGE)); }
    public static boolean nailsReady(Player player) { return charge(player) >= KannodiBalance.NAILS_MAX_CHARGE; }
    public static int nailsCooldown(Player player) { return CharacterAbilities.cooldown(player, NAILS); }

    /**
     * Every real hit from an enemy charges the reserve with the hit's full damage, before armor and absorption: the
     * hit counts even if his armor soaks all of it. Once per hit (LivingHurtEvent runs after the invulnerability check).
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damaged(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !wears(player, EquipmentSlot.LEGS)) return;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player) return;
        if (event.getAmount() <= 0) return;
        addCharge(player, event.getAmount());
    }
    /** Adds really-taken damage to the reserve (capped). */
    public static void addCharge(ServerPlayer player, float amount) {
        boolean wasReady = nailsReady(player);
        float before = charge(player);
        setCharge(player, before + amount);
        if (charge(player) == before) return;
        AbilityNetwork.syncPlayer(player);
        AbilityNetwork.kannodiFx(player, FX_CHARGE, charge(player) / KannodiBalance.NAILS_MAX_CHARGE, 0);
        if (!wasReady && nailsReady(player)) {
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, .6F, 1.6F);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1F, .7F);
        }
    }
    /** The release, requested with the nails key. Every condition is checked here. */
    public static boolean releaseNails(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !wears(player, EquipmentSlot.LEGS) || !nailsReady(player)
                || nailsCooldown(player) > 0 || AdministrativeEffects.blocksSpecial(player) || LactoblastAbility.active(player) || net.smartgo.smartcraft.ability.matias.MatiasOpening.active(player)) return false;
        float stored = charge(player), damage = KannodiBalance.nailsDamage(stored);
        setCharge(player, 0);
        CharacterAbilities.startCooldown(player, NAILS, KannodiBalance.NAILS_COOLDOWN_TICKS);
        ServerLevel level = player.serverLevel();
        Vec3 chest = player.position().add(0, player.getBbHeight() * .55, 0);
        double r = KannodiBalance.NAILS_RADIUS;
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(NAILS_DAMAGE), player);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                e -> AbilityTargeting.hostile(player, e) && e.distanceToSqr(player) <= r * r)) {
            Vec3 aim = target.position().add(0, target.getBbHeight() * .5, 0);
            if (level.clip(new ClipContext(chest, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            target.invulnerableTime = 0;
            boolean hit = target instanceof EnderDragon dragon ? dragon.hurt(dragon.head, source, damage) : target.hurt(source, damage);
            if (hit) {
                Vec3 away = target.position().subtract(player.position());
                if (away.horizontalDistanceSqr() > 1.0E-4) target.knockback(KannodiBalance.NAILS_KNOCKBACK, -away.x, -away.z);
                level.sendParticles(ParticleTypes.CRIT, aim.x, aim.y, aim.z, 12, .25, .3, .25, .3);
            }
        }
        level.sendParticles(IRON, chest.x, chest.y, chest.z, 70, r * .35, .5, r * .35, .2);
        level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 50, .4, .4, .4, .9);
        level.sendParticles(ParticleTypes.EXPLOSION, chest.x, chest.y, chest.z, 1, 0, 0, 0, 0);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, .9F, .7F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1.2F, .6F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, .6F, 1.3F);
        AbilityNetwork.kannodiFx(player, FX_NAILS, (float)r, KannodiBalance.NAILS_RELEASE_TICKS);
        AbilityNetwork.kannodiFx(player, FX_CHARGE, 0, 0);
        AbilityNetwork.syncPlayer(player);
        return true;
    }

    // ================================================================ FEET: Caída nula
    /** No fall damage with the boots, whatever the height; the landing still sounds. Server side only. */
    @SubscribeEvent public static void fall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !wears(entity, EquipmentSlot.FEET)) return;
        SoundEvent sound = fallSound(entity, event.getDistance(), event.getDamageMultiplier());
        event.setDamageMultiplier(0);
        if (sound == null) return;
        // The player's own client plays these sounds itself (it does not know the damage was cancelled): exclude him.
        Player except = entity instanceof Player p ? p : null;
        entity.level().playSound(except, entity.getX(), entity.getY(), entity.getZ(), sound, entity.getSoundSource(), 1, 1);
        BlockState below = entity.level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() - .2, entity.getZ()));
        if (!below.isAir()) {
            var type = below.getSoundType(entity.level(), BlockPos.containing(entity.getX(), entity.getY() - .2, entity.getZ()), entity);
            entity.level().playSound(except, entity.getX(), entity.getY(), entity.getZ(), type.getFallSound(), entity.getSoundSource(),
                    type.getVolume() * .5F, type.getPitch() * .75F);
        }
    }
    /** The vanilla landing sound for this fall (small/big), or null if the fall would not have hurt at all. */
    public static SoundEvent fallSound(LivingEntity entity, float distance, float multiplier) {
        // Same formula as LivingEntity.calculateFallDamage.
        var jump = entity.getEffect(net.minecraft.world.effect.MobEffects.JUMP);
        int damage = Mth.ceil((distance - 3 - (jump == null ? 0 : jump.getAmplifier() + 1)) * multiplier);
        if (damage <= 0) return null;
        var sounds = entity.getFallSounds();
        return damage > 4 ? sounds.big() : sounds.small();
    }

    // ================================================================ CHEST: keep the extra health
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { RESTORE.add(event.getEntity().getUUID()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered()) REFILL.add(event.getEntity().getUUID()); else RESTORE.add(event.getEntity().getUUID());
    }

    // ================================================================ ticking, lifecycle
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        // Equipment modifiers are re-applied during the tick, so max health is final here.
        UUID id = player.getUUID();
        if (REFILL.remove(id)) { RESTORE.remove(id); player.setHealth(player.getMaxHealth()); }
        else if (RESTORE.remove(id)) {
            float saved = data(player).getFloat(HEALTH);
            if (saved > player.getHealth() && player.isAlive()) player.setHealth(Math.min(saved, player.getMaxHealth()));
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        if (player.isAlive() && data(player).getFloat(HEALTH) != player.getHealth()) data(player).putFloat(HEALTH, player.getHealth());
        // Rage aura for everybody around.
        if (euforia(player) && player.tickCount % 3 == 0)
            player.serverLevel().sendParticles(RAGE, player.getX(), player.getY() + .9, player.getZ(), 3, .4, .6, .4, .02);
    }
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || EUFORIA_END.isEmpty()) return;
        for (Rage rage : new ArrayList<>(EUFORIA_END.values())) {
            ServerPlayer player = rage.player;
            if (rage.end <= CharacterAbilities.now(player) || player.isRemoved() || !player.isAlive() || !wears(player, EquipmentSlot.HEAD)) endEuforia(player);
        }
    }
    /** Uncovered deaths (/kill, void, or no EUFORIA): clean everything; the reserve empties. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        endEuforia(player);
        if (charge(player) > 0) { setCharge(player, 0); AbilityNetwork.kannodiFx(player, FX_CHARGE, 0, 0); }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { endEuforia(player); RESTORE.remove(player.getUUID()); REFILL.remove(player.getUUID()); }
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) endEuforia(player);
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot() == EquipmentSlot.HEAD && !wears(player, EquipmentSlot.HEAD)) endEuforia(player);
    }
    /** Watchers that start seeing Kannodi get his aura and reserve. */
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer target) || !(event.getEntity() instanceof ServerPlayer watcher)) return;
        int left = euforiaRemaining(target);
        if (left > 0) AbilityNetwork.kannodiFxTo(watcher, target, FX_EUFORIA, 1, left);
        if (charge(target) > 0) AbilityNetwork.kannodiFxTo(watcher, target, FX_CHARGE, charge(target) / KannodiBalance.NAILS_MAX_CHARGE, 0);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { EUFORIA_END.clear(); RESTORE.clear(); REFILL.clear(); }
}

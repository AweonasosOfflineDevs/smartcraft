package net.smartgo.smartcraft.ability;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Exio's piece passives (the HELMET's vital points live in ExioUltimate), all server-authoritative:
 * <ul>
 * <li>CHEST, Parry: damage taken (before armor) fills a reserve; when full, V puts him on guard for 2 s; the first
 * blow from an enemy in that time is blocked and half of it goes back to the attacker. Used or not, the reserve
 * empties.</li>
 * <li>LEGS, Combo ascendente: each hit he lands (melee or projectile) adds +5 % damage to the next ones, up to +30 %;
 * 3 s without landing one and it is gone. Changing target keeps it.</li>
 * <li>FEET, Voltereta aérea: jumping again in the air makes a double front flip forward (about 4 blocks): untouchable
 * for a moment and no fall damage until he lands; once per jump, 3 s cooldown.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class ExioPassives {
    public static final String FLIP = "exio.flip";
    private static final String PARRY = "smartcraft_exio_parry";
    private static final DustParticleOptions STEEL = new DustParticleOptions(new Vector3f(.75F, .95F, 1F), 1.1F);
    private record Combo(int stacks, long last) {}
    private static final Map<UUID, Long> GUARD = new HashMap<>(), DODGE = new HashMap<>();
    private static final Map<UUID, Combo> COMBO = new HashMap<>();
    /** Flipped since he last stood on the ground (no fall damage until then; no second flip). */
    private static final Map<UUID, Boolean> AIRBORNE_FLIP = new HashMap<>();
    private ExioPassives() {}

    public static boolean wears(LivingEntity entity, EquipmentSlot slot) { return CharacterAbilities.wears(entity, slot, CharacterAbilities.EXIO); }
    private static long now(LivingEntity e) { return CharacterAbilities.now(e); }

    // ================================================================ CHEST: Parry
    private static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    public static float parryCharge(Player player) { return data(player).getFloat(PARRY); }
    static void setParryCharge(Player player, float value) { data(player).putFloat(PARRY, Mth.clamp(value, 0, ExioBalance.PARRY_CHARGE)); }
    public static boolean parryReady(Player player) { return parryCharge(player) >= ExioBalance.PARRY_CHARGE; }
    public static int guardRemaining(ServerPlayer player) { Long end = GUARD.get(player.getUUID()); return end == null ? 0 : (int)Math.max(0, end - now(player)); }

    /** Every real hit from an enemy fills the reserve with its full damage (before armor). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damaged(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !wears(player, EquipmentSlot.CHEST)) return;
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player || event.getAmount() <= 0) return;
        if (GUARD.containsKey(player.getUUID())) return;
        boolean was = parryReady(player);
        float before = parryCharge(player);
        setParryCharge(player, before + event.getAmount());
        if (parryCharge(player) == before) return;
        AbilityNetwork.syncPlayer(player);
        if (!was && parryReady(player))
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_NETHERITE, SoundSource.PLAYERS, 1, 1.4F);
    }
    /** V: on guard. Every condition is checked here. */
    public static boolean guard(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !wears(player, EquipmentSlot.CHEST) || !parryReady(player)
                || GUARD.containsKey(player.getUUID()) || AdministrativeEffects.blocksSpecial(player)) return false;
        setParryCharge(player, 0);
        GUARD.put(player.getUUID(), now(player) + ExioBalance.PARRY_TICKS);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2F, 1.5F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1, .8F);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_PARRY_STANCE, player.position(), 0, ExioBalance.PARRY_TICKS);
        AbilityNetwork.syncPlayer(player);
        return true;
    }
    /** On guard: the first blow from an enemy is blocked and half of it goes back. On the ground or mid-flip, both dodge. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        long now = now(player);
        // Mid-flip: the blow misses.
        Long dodge = DODGE.get(player.getUUID());
        if (dodge != null && now < dodge && event.getSource().getEntity() != null && event.getSource().getEntity() != player) {
            event.setCanceled(true);
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1, player.getZ(), 4, .3, .3, .3, .02);
            return;
        }
        Long guard = GUARD.get(player.getUUID());
        if (guard == null || now >= guard || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player) return;
        event.setCanceled(true);
        GUARD.remove(player.getUUID());
        float back = event.getAmount() * ExioBalance.PARRY_REFLECT;
        if (back > 0 && attacker.isAlive()) {
            attacker.invulnerableTime = 0;
            attacker.hurt(player.damageSources().playerAttack(player), back);
        }
        player.invulnerableTime = Math.max(player.invulnerableTime, 10); // the rest of a multi-hit blow
        ServerLevel level = player.serverLevel();
        Vec3 at = player.getEyePosition().add(attacker.getEyePosition().subtract(player.getEyePosition()).normalize().scale(.8));
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.2F, 1.4F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, .5F, 1.8F);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 20, .2, .2, .2, .5);
        level.sendParticles(STEEL, at.x, at.y, at.z, 20, .2, .2, .2, .1);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_PARRY, at, back, 0);
        AbilityNetwork.syncPlayer(player);
    }

    // ================================================================ LEGS: Combo ascendente
    public static int comboStacks(ServerPlayer player) {
        Combo c = COMBO.get(player.getUUID());
        return c == null || now(player) - c.last > ExioBalance.COMBO_RESET_TICKS ? 0 : c.stacks;
    }
    public static int comboLeft(ServerPlayer player) {
        Combo c = COMBO.get(player.getUUID());
        return c == null ? 0 : (int)Math.max(0, ExioBalance.COMBO_RESET_TICKS - (now(player) - c.last));
    }
    /** His hits (melee or projectile, not the crit's true damage) grow with the combo, and each one feeds it. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void combo(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) return;
        if (!wears(player, EquipmentSlot.LEGS) || event.getAmount() <= 0) return;
        var source = event.getSource();
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypeTags.IS_PROJECTILE)) return;
        int stacks = comboStacks(player);
        event.setAmount(event.getAmount() * (1 + ExioBalance.COMBO_BONUS * stacks));
        COMBO.put(player.getUUID(), new Combo(Math.min(ExioBalance.COMBO_MAX_STACKS, stacks + 1), now(player)));
        AbilityNetwork.syncPlayer(player);
    }

    // ================================================================ FEET: Voltereta aérea
    public static int flipCooldown(Player player) { return CharacterAbilities.cooldown(player, FLIP); }
    /** The second jump, in the air. */
    public static boolean flip(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !wears(player, EquipmentSlot.FEET) || player.onGround() || player.getAbilities().flying
                || player.isInWater() || player.onClimbable() || player.isPassenger() || player.isFallFlying()
                || AIRBORNE_FLIP.containsKey(player.getUUID()) || flipCooldown(player) > 0 || AdministrativeEffects.blocksSpecial(player)) return false;
        Vec3 look = player.getLookAngle(), dir = new Vec3(look.x, 0, look.z);
        if (dir.lengthSqr() < 1.0E-4) dir = Vec3.directionFromRotation(0, player.getYRot());
        dir = dir.normalize();
        player.setDeltaMovement(dir.x * ExioBalance.FLIP_SPEED, ExioBalance.FLIP_LIFT, dir.z * ExioBalance.FLIP_SPEED);
        player.hurtMarked = true;
        player.fallDistance = 0;
        AIRBORNE_FLIP.put(player.getUUID(), true);
        DODGE.put(player.getUUID(), now(player) + ExioBalance.FLIP_DODGE_TICKS);
        CharacterAbilities.startCooldown(player, FLIP, ExioBalance.FLIP_COOLDOWN_TICKS);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .8F, 1.7F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, .4F, 1.8F);
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + .2, player.getZ(), 8, .3, .05, .3, .02);
        AbilityNetwork.exioFx(player, AbilityNetwork.EXIO_FX_FLIP, player.position(), 0, ExioBalance.FLIP_ANIMATION_TICKS);
        AbilityNetwork.syncPlayer(player);
        return true;
    }
    /** No fall damage from a flip's jump; that fall is the landing. */
    @SubscribeEvent public static void fall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && AIRBORNE_FLIP.remove(player.getUUID()) != null) event.setDamageMultiplier(0);
    }

    // ================================================================ ticking, lifecycle
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        long now = now(player);
        if (AIRBORNE_FLIP.containsKey(id)) {
            player.fallDistance = 0;
            Long dodge = DODGE.get(id);
            if ((player.onGround() || player.isInWater()) && (dodge == null || now >= dodge)) AIRBORNE_FLIP.remove(id);
        }
        Long guard = GUARD.get(id);
        if (guard != null) {
            if (now >= guard || !wears(player, EquipmentSlot.CHEST)) { GUARD.remove(id); AbilityNetwork.syncPlayer(player); }
            else if (now % 3 == 0) player.serverLevel().sendParticles(STEEL, player.getX(), player.getY() + 1, player.getZ(), 2, .4, .5, .4, .01);
        }
        Combo c = COMBO.get(id);
        if (c != null && now - c.last > ExioBalance.COMBO_RESET_TICKS) { COMBO.remove(id); AbilityNetwork.syncPlayer(player); }
    }
    private static void clear(Player player) {
        UUID id = player.getUUID();
        GUARD.remove(id); DODGE.remove(id); COMBO.remove(id); AIRBORNE_FLIP.remove(id);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        clear(player);
        if (parryCharge(player) > 0) setParryCharge(player, 0);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { clear(event.getEntity()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { GUARD.clear(); DODGE.clear(); COMBO.clear(); AIRBORNE_FLIP.clear(); }
}

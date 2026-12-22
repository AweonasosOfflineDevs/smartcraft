package net.smartgo.smartcraft.ability;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class CheemsFrogerAbilities {
    private static final UUID SPEED = UUID.fromString("f8e1432f-e5d4-44fe-a0d8-26202587d793");
    private static final TagKey<DamageType> MAGIC = TagKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "magic_damage"));
    private CheemsFrogerAbilities() {}
    public static int adjustedDuration(LivingEntity entity, MobEffectInstance effect) {
        int duration = effect.getDuration();
        if (duration <= 0 || effect.getEffect().isInstantenous()) return duration;
        double factor = 1;
        if (effect.getEffect().getCategory() == MobEffectCategory.BENEFICIAL
                && CharacterAbilities.wears(entity, EquipmentSlot.HEAD, CharacterAbilities.CHEEMS)) factor = AbilityBalance.POSITIVE_DURATION;
        if (effect.getEffect().getCategory() == MobEffectCategory.HARMFUL
                && CharacterAbilities.wears(entity, EquipmentSlot.LEGS, CharacterAbilities.CHEEMS)) factor = AbilityBalance.NEGATIVE_DURATION;
        return (int)Math.min(Integer.MAX_VALUE, Math.max(1, Math.round(duration * factor)));
    }
    @SubscribeEvent public static void effect(MobEffectEvent.Added event) {
        if (event.getEntity().level().isClientSide) return;
        MobEffectInstance incoming = event.getEffectInstance();
        int duration = adjustedDuration(event.getEntity(), incoming);
        if (duration != incoming.getDuration()) {
            // Added fires before vanilla merges the incoming instance: adjust only this application.
            ObfuscationReflectionHelper.setPrivateValue(MobEffectInstance.class, incoming, duration, "f_19503_");
        }
    }
    @SubscribeEvent public static void hurt(LivingHurtEvent event) {
        if (!event.getEntity().level().isClientSide && event.getSource().is(MAGIC)
                && CharacterAbilities.wears(event.getEntity(), EquipmentSlot.CHEST, CharacterAbilities.CHEEMS))
            event.setAmount(event.getAmount() * (float)AbilityBalance.MAGIC_DAMAGE);
    }
    public static void updateSpeed(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean wears = CharacterAbilities.wears(entity, EquipmentSlot.FEET, CharacterAbilities.CHEEMS);
        if (wears && speed.getModifier(SPEED) == null) speed.addTransientModifier(new AttributeModifier(SPEED,
                "CheemsFroger movement privileges", AbilityBalance.SPEED_BONUS, AttributeModifier.Operation.MULTIPLY_TOTAL));
        else if (!wears && speed.getModifier(SPEED) != null) speed.removeModifier(SPEED);
    }
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        updateSpeed(player);
        if (player.tickCount % 10 == 0) AbilityNetwork.syncPlayer(player);
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent event) {
        if (!event.getEntity().level().isClientSide) updateSpeed(event.getEntity());
    }
    /** Only SmartCraft's own keys: the compound is shared, and other mods write theirs into the new player too. */
    @SubscribeEvent public static void clone(PlayerEvent.Clone event) {
        CompoundTag from = event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG), root = event.getEntity().getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        CompoundTag to = root.getCompound(Player.PERSISTED_NBT_TAG);
        // Every key of ours starts with "smartcraft_", except the older one of SmartDimensionTravel.
        for (String key : List.copyOf(from.getAllKeys()))
            if (key.startsWith("smartcraft_") || key.equals("SmartDimensionTravel")) to.put(key, from.get(key).copy());
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) AbilityNetwork.syncPlayer(player);
    }
    @SubscribeEvent public static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide && AdministrativeEffects.frozen(event.getEntity())) event.setCanceled(true);
    }
    @SubscribeEvent public static void breakBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getLevel().isClientSide && AdministrativeEffects.blocksOffense(event.getEntity())) event.setCanceled(true);
    }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide && AdministrativeEffects.frozen(event.getEntity())) event.setCanceled(true);
    }
    @SubscribeEvent public static void interactSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!event.getLevel().isClientSide && AdministrativeEffects.frozen(event.getEntity())) event.setCanceled(true);
    }
}

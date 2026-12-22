package net.smartgo.smartcraft.item.custom;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;

/**
 * Protection of SmartCraft's top armor (Aweonaso and character pieces) relative to Netherite. The vanilla armor
 * attribute stops counting at 20 points, so with all four slots holding such pieces (mixing is fine) the armor step
 * of a hit lets through what a full Netherite set (20 armor, 12 toughness) would let through, divided by
 * {@link #setFactor}: the four pieces' defense over Netherite's 20. Aweonaso 36 -> 1.8x, CheemsFroger 44 -> 2.2x,
 * Franco 47 -> 2.35x, Matiasmanco 49 -> 2.45x, Exio 52 -> 2.6x, Kannodi 61 -> 3.05x. Only the armor step is replaced: Protection enchantments, Resistance and
 * absorption still apply on top, and damage that ignores armor stays as is. Partial sets use vanilla armor math.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class CharacterArmorProtection {
    private CharacterArmorProtection() {}
    public static final float NETHERITE_ARMOR = 20, NETHERITE_TOUGHNESS = 12;
    /** Damage of the hit in progress before armor (LivingHurtEvent), read back in LivingDamageEvent of the same hit. */
    private static final Map<LivingEntity, Float> RAW = new WeakHashMap<>();

    public static CharacterArmorProfile fullSet(LivingEntity entity) {
        for (CharacterArmorProfile profile : CharacterArmorProfile.all())
            if (CharacterAbilities.fullSet(entity, profile.character())) return profile;
        return null;
    }
    /** Aweonaso or character armor: the pieces whose points count past the vanilla cap. */
    public static boolean isTopTier(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem() instanceof CharacterArmorItem
                || stack.getItem() instanceof net.minecraft.world.item.ArmorItem armor && armor.getMaterial() == AweonasoArmor.MATERIAL;
    }
    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
    /** Times better than full Netherite: the four pieces' defense / 20 when every armor slot is top tier, else 0. */
    public static double setFactor(LivingEntity entity) {
        int total = 0;
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
            var stack = entity.getItemBySlot(slot);
            if (!isTopTier(stack)) return 0;
            total += ((net.minecraft.world.item.ArmorItem)stack.getItem()).getDefense();
        }
        return total > NETHERITE_ARMOR ? total / NETHERITE_ARMOR : 0;
    }
    /** Damage left after the armor step for {@code raw} damage, with a set {@code factor} times better than Netherite. */
    public static float afterArmor(float raw, double factor) {
        return CombatRules.getDamageAfterAbsorb(raw, NETHERITE_ARMOR, NETHERITE_TOUGHNESS) / (float)factor;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeArmor(LivingHurtEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_ARMOR) || setFactor(event.getEntity()) <= 0) { RAW.remove(event.getEntity()); return; }
        RAW.put(event.getEntity(), event.getAmount());
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void afterArmor(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        Float raw = RAW.remove(entity);
        if (raw == null || event.isCanceled() || raw <= 0) return;
        double factor = setFactor(entity);
        if (factor <= 0) return;
        // What the set's own armor let through for this hit, and what it should let through instead.
        float own = CombatRules.getDamageAfterAbsorb(raw, entity.getArmorValue(), (float)entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        if (own <= 0) return;
        float wanted = afterArmor(raw, factor);
        event.setAmount(event.getAmount() * wanted / own);
    }
}

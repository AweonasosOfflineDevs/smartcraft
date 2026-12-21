package net.smartgo.smartcraft.item.custom;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.smartgo.smartcraft.item.ModItems;

/**
 * Armadura de Aweonaso: plain armor, no passives. Every piece is Netherite's +{@link #DEFENSE_BONUS} defense
 * (3/8/6/3 -> 7/12/10/7) and lasts a bit longer (durability multiplier 40 vs 37). Toughness, knockback resistance and
 * enchantability are Netherite's. Crafted from a Netherite piece (keeps its enchantments and wear, see
 * {@link net.smartgo.smartcraft.recipe.AweonasoUpgradeRecipe}); it is the base every character armor is forged from.
 * Points past the vanilla cap still count with a full set: {@link CharacterArmorProtection}.
 */
public final class AweonasoArmor {
    private AweonasoArmor() {}
    public static final int NETHERITE_HELMET = 3, NETHERITE_CHEST = 8, NETHERITE_LEGS = 6, NETHERITE_BOOTS = 3;
    public static final int DEFENSE_BONUS = 4;
    public static final int HELMET = NETHERITE_HELMET + DEFENSE_BONUS, CHEST = NETHERITE_CHEST + DEFENSE_BONUS,
            LEGS = NETHERITE_LEGS + DEFENSE_BONUS, BOOTS = NETHERITE_BOOTS + DEFENSE_BONUS;
    public static final int DURABILITY_MULTIPLIER = 40;
    private static final int[] DURABILITY = {11, 16, 15, 13}; // helmet, chest, legs, boots (vanilla per-slot base)

    public static int defense(ArmorItem.Type type) {
        return switch (type) { case HELMET -> HELMET; case CHESTPLATE -> CHEST; case LEGGINGS -> LEGS; case BOOTS -> BOOTS; };
    }

    public static final ArmorMaterial MATERIAL = new ArmorMaterial() {
        @Override public int getDurabilityForType(ArmorItem.Type type) { return DURABILITY[type.ordinal()] * DURABILITY_MULTIPLIER; }
        @Override public int getDefenseForType(ArmorItem.Type type) { return defense(type); }
        @Override public int getEnchantmentValue() { return 15; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_NETHERITE; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(ModItems.AWEONANIUM.get()); }
        // textures/models/armor/aweonaso_layer_1.png and _layer_2.png
        @Override public String getName() { return "smartcraft:aweonaso"; }
        @Override public float getToughness() { return 3F; }
        @Override public float getKnockbackResistance() { return .1F; }
    };

    public static ArmorItem piece(ArmorItem.Type type) {
        return new ArmorItem(MATERIAL, type, new Item.Properties().fireResistant());
    }
}

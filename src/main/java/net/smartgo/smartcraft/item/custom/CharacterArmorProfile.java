package net.smartgo.smartcraft.item.custom;

import java.util.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.smartgo.smartcraft.ability.KannodiBalance;

/**
 * Shared stat base for every SmartCraft character armor (one place, no per-item numbers).
 *
 * Character pieces are forged in the smithing table from Aweonaso pieces ({@link AweonasoArmor}: Netherite +4 per
 * piece), so the shared base is Aweonaso +{@link #BONUS_OVER_AWEONASO} defense per piece (9/14/12/9). Toughness,
 * knockback resistance and durability stay above Netherite too. Each character starts from the base and only states
 * what its class changes; extra attribute modifiers per piece (e.g. Kannodi's +20 max health) live here too, so
 * vanilla applies and removes them with the item (no duplication on re-equip, death, respawn or relog).
 *
 * {@link #protection()} is how many times better than a full Netherite set the full set protects: its total defense
 * over Netherite's 20. Applied by {@link CharacterArmorProtection}, because the vanilla armor attribute stops counting
 * at 20 points (cap 30).
 */
public record CharacterArmorProfile(String character, String role, EnumMap<ArmorItem.Type, Integer> defense,
        float toughness, float knockbackResistance, int durabilityMultiplier, int enchantability, SoundEvent equipSound,
        EnumMap<ArmorItem.Type, List<Extra>> extras) {

    /** An additional attribute modifier carried by one piece. */
    public record Extra(Attribute attribute, String name, double amount, AttributeModifier.Operation operation) {}

    // ------------------------------------------------------------------ shared base (configurable here)
    public static final int BONUS_OVER_AWEONASO = 2;
    public static final int BASE_HELMET = AweonasoArmor.HELMET + BONUS_OVER_AWEONASO, BASE_CHEST = AweonasoArmor.CHEST + BONUS_OVER_AWEONASO,
            BASE_LEGS = AweonasoArmor.LEGS + BONUS_OVER_AWEONASO, BASE_BOOTS = AweonasoArmor.BOOTS + BONUS_OVER_AWEONASO;
    public static final float BASE_TOUGHNESS = 3.5F, BASE_KNOCKBACK = .15F;
    public static final int BASE_DURABILITY = 40, BASE_ENCHANTABILITY = 18;

    private static CharacterArmorProfile base(String character, String role) {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        defense.put(ArmorItem.Type.HELMET, BASE_HELMET); defense.put(ArmorItem.Type.CHESTPLATE, BASE_CHEST);
        defense.put(ArmorItem.Type.LEGGINGS, BASE_LEGS); defense.put(ArmorItem.Type.BOOTS, BASE_BOOTS);
        return new CharacterArmorProfile(character, role, defense, BASE_TOUGHNESS, BASE_KNOCKBACK, BASE_DURABILITY,
                BASE_ENCHANTABILITY, SoundEvents.ARMOR_EQUIP_NETHERITE, new EnumMap<>(ArmorItem.Type.class));
    }
    private CharacterArmorProfile defense(int helmet, int chest, int legs, int boots) {
        defense.put(ArmorItem.Type.HELMET, helmet); defense.put(ArmorItem.Type.CHESTPLATE, chest);
        defense.put(ArmorItem.Type.LEGGINGS, legs); defense.put(ArmorItem.Type.BOOTS, boots);
        return this;
    }
    private CharacterArmorProfile with(float toughness, float knockback, int durability) {
        return new CharacterArmorProfile(character, role, defense, toughness, knockback, durability, enchantability, equipSound, extras);
    }
    private CharacterArmorProfile extra(ArmorItem.Type piece, Attribute attribute, String name, double amount, AttributeModifier.Operation op) {
        extras.computeIfAbsent(piece, k -> new ArrayList<>()).add(new Extra(attribute, name, amount, op));
        return this;
    }

    // ------------------------------------------------------------------ the characters
    /** Offensive support mage: the shared base (44 defense: 2.2x Netherite). */
    public static final CharacterArmorProfile CHEEMSFROGER = base("cheemsfroger", "Mago de soporte ofensivo");
    /** Fast assassin: the shared base. */
    public static final CharacterArmorProfile FRANCO = base("franco", "Asesino veloz");
    /** Tank bruiser: the strongest defensive set (+1 defense per piece over the base: 48, 2.4x Netherite; more toughness, full knockback immunity with 4 pieces). */
    public static final CharacterArmorProfile KANNODI = base("kannodi", "Tanque bruiser").defense(BASE_HELMET + 1, BASE_CHEST + 1, BASE_LEGS + 1, BASE_BOOTS + 1)
            .with(5F, .25F, 50)
            .extra(ArmorItem.Type.CHESTPLATE, Attributes.MAX_HEALTH, "Vitalidad de Kannodi", KannodiBalance.CHEST_BONUS_HEALTH, AttributeModifier.Operation.ADDITION);
    /** Duelist: the shared base. */
    public static final CharacterArmorProfile EXIO = base("exio", "Duelista");
    /** Ability thief: the shared base. */
    public static final CharacterArmorProfile MATIASMANCO = base("matiasmanco", "Ladrón de habilidades");

    private static final Map<String, CharacterArmorProfile> BY_CHARACTER = new HashMap<>();
    static { for (var p : List.of(CHEEMSFROGER, FRANCO, KANNODI, EXIO, MATIASMANCO)) BY_CHARACTER.put(p.character, p); }
    public static CharacterArmorProfile of(String character) {
        CharacterArmorProfile profile = BY_CHARACTER.get(character);
        if (profile == null) throw new IllegalArgumentException("No armor profile for character " + character);
        return profile;
    }
    public static List<CharacterArmorProfile> all() { return List.of(CHEEMSFROGER, FRANCO, KANNODI, EXIO, MATIASMANCO); }
    public int totalDefense() { return defense.values().stream().mapToInt(Integer::intValue).sum(); }
    /** How many times better than full Netherite (20 defense) the full set protects. */
    public double protection() { return totalDefense() / (double)CharacterArmorProtection.NETHERITE_ARMOR; }

    // ------------------------------------------------------------------ vanilla material view
    private static final int[] DURABILITY = {11, 16, 15, 13}; // helmet, chest, legs, boots (vanilla per-slot base)
    public ArmorMaterial material() {
        CharacterArmorProfile p = this;
        return new ArmorMaterial() {
            @Override public int getDurabilityForType(ArmorItem.Type type) { return DURABILITY[type.ordinal()] * p.durabilityMultiplier; }
            @Override public int getDefenseForType(ArmorItem.Type type) { return p.defense.get(type); }
            @Override public int getEnchantmentValue() { return p.enchantability; }
            @Override public SoundEvent getEquipSound() { return p.equipSound; }
            @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.NETHERITE_INGOT); }
            @Override public String getName() { return "smartcraft:" + p.character; }
            @Override public float getToughness() { return p.toughness; }
            @Override public float getKnockbackResistance() { return p.knockbackResistance; }
        };
    }
}

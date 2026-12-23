package net.smartgo.smartcraft.item.custom;

import java.util.function.Supplier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.common.ForgeTier;
import net.smartgo.smartcraft.item.ModItems;

/**
 * Darkgonita and Aweonanium tools and the Smartsword (docs/armas.md). Every number is here. The damages are what the
 * item's tooltip shows (the hand's 1 included); a Netherite sword does 8. None of them burns in fire or lava.
 */
public final class SmartWeapons {
    private SmartWeapons() {}
    public static final int DARKGONITA_SWORD = 11, AWEONANIUM_SWORD = 13, SMARTSWORD = 24;
    /** A vanilla sword adds 3 to its tier's bonus, and the hand 1. */
    private static final int SWORD = 3, HAND = 1;

    // Level 4 is Netherite's. Durability, mining speed (Netherite: 2031 and 9), damage bonus, enchantability.
    public static final Tier DARKGONITA = tier(2300, 10, DARKGONITA_SWORD - SWORD - HAND, 16, () -> ModItems.DARKGONITA_LINGOTE.get());
    public static final Tier AWEONANIUM = tier(2700, 12, AWEONANIUM_SWORD - SWORD - HAND, 20, () -> ModItems.AWEONANIUM.get());
    public static final Tier SMART = tier(4000, 12, SMARTSWORD - SWORD - HAND, 22, () -> ModItems.AWEONANIUM.get());

    private static Tier tier(int uses, float speed, float damage, int enchantability, Supplier<ItemLike> repair) {
        return new ForgeTier(4, uses, speed, damage, enchantability, BlockTags.NEEDS_DIAMOND_TOOL, () -> Ingredient.of(repair.get()));
    }
    private static Item.Properties properties() { return new Item.Properties().fireResistant(); }

    // Same extra damage and speed as the Netherite ones; the hoe always does 1.
    public static Item sword(Tier tier) { return new SwordItem(tier, SWORD, -2.4F, properties()); }
    public static Item pickaxe(Tier tier) { return new PickaxeItem(tier, 1, -2.8F, properties()); }
    public static Item axe(Tier tier) { return new AxeItem(tier, 5, -3, properties()); }
    public static Item shovel(Tier tier) { return new ShovelItem(tier, 1.5F, -3, properties()); }
    public static Item hoe(Tier tier) { return new HoeItem(tier, -(int) tier.getAttackDamageBonus(), 0, properties()); }
    public static Item smartsword() { return new SwordItem(SMART, SWORD, -2.4F, properties().rarity(Rarity.EPIC)); }
}

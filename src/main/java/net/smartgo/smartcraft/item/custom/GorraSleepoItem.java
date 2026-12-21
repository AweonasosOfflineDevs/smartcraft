package net.smartgo.smartcraft.item.custom;

import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * DavidSleepo's green plaid cap: a rare drop from DavidSleepo, worn as a helmet (leather-like, 1 point of armour).
 * Worn while giving a DavidSleepo a Hueso Sleepo, it tames him ({@link net.smartgo.smartcraft.entity.SmartSkeleton}).
 * Drawn with the cap cubes of his own model and texture ({@link net.smartgo.smartcraft.client.armor.GorraSleepoClient}).
 */
public class GorraSleepoItem extends ArmorItem {
    public static final ArmorMaterial MATERIAL = new ArmorMaterial() {
        @Override public int getDurabilityForType(ArmorItem.Type type) { return 11 * 10; }
        @Override public int getDefenseForType(ArmorItem.Type type) { return 1; }
        @Override public int getEnchantmentValue() { return 15; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.GREEN_WOOL); }
        @Override public String getName() { return "smartcraft:gorra_sleepo"; }
        @Override public float getToughness() { return 0; }
        @Override public float getKnockbackResistance() { return 0; }
    };

    public GorraSleepoItem() { super(MATERIAL, ArmorItem.Type.HELMET, new Properties()); }

    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new net.smartgo.smartcraft.client.armor.GorraSleepoClient());
    }
    @Override public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, @Nullable String type) {
        return "smartcraft:textures/mobs/david_sleepo.png";
    }
}

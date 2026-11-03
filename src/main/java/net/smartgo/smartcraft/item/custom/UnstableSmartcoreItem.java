package net.smartgo.smartcraft.item.custom;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

public class UnstableSmartcoreItem extends Item {
    public UnstableSmartcoreItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override public boolean isFoil(ItemStack stack) { return true; }
}

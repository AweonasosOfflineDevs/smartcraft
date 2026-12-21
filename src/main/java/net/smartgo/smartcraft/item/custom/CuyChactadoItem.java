package net.smartgo.smartcraft.item.custom;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;

/**
 * Cuy chactado: a plate of fried cuy with potatoes (crafted from cooked cuy + a potato). It is not eaten in one go:
 * each portion gives back half the hunger bar ({@link #NUTRITION} = 5 drumsticks) and uses one of its {@link #PORTIONS};
 * the plate is gone after the last one. The portions left are kept on the stack (tag "Porciones") and shown as a bar.
 */
public class CuyChactadoItem extends Item {
    public static final int PORTIONS = 6, NUTRITION = 10;
    public static final float SATURATION = .6F;
    private static final String TAG = "Porciones";

    public CuyChactadoItem() {
        super(new Item.Properties().stacksTo(1)
                .food(new FoodProperties.Builder().nutrition(NUTRITION).saturationMod(SATURATION).meat().build()));
    }

    public static int portions(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null && tag.contains(TAG) ? Mth.clamp(tag.getInt(TAG), 0, PORTIONS) : PORTIONS;
    }

    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
        // Eat a copy (food, sound, stats, triggers), then take one portion off the plate itself.
        super.finishUsingItem(stack.copy(), level, eater);
        if (eater instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild) return stack;
        int left = portions(stack) - 1;
        if (left <= 0) { stack.shrink(1); return stack; }
        stack.getOrCreateTag().putInt(TAG, left);
        return stack;
    }

    @Override public boolean isBarVisible(ItemStack stack) { return portions(stack) < PORTIONS; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13F * portions(stack) / PORTIONS); }
    @Override public int getBarColor(ItemStack stack) { return 0xE0A040; }
    @Override public boolean isEnchantable(ItemStack stack) { return false; }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) { return false; }
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) { return false; }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.smartcraft.cuy_chactado.portions", portions(stack), PORTIONS)
                .withStyle(net.minecraft.ChatFormatting.GOLD));
    }
}

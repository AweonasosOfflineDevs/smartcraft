package net.smartgo.smartcraft.recipe;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * A shaped crafting recipe whose result keeps the NBT of the armor piece in the grid: enchantments, wear (damage),
 * custom name and trims carry over unchanged, as in the smithing table. Used to turn Netherite armor into Aweonaso
 * armor (type {@code smartcraft:aweonaso_upgrade}, same JSON as {@code minecraft:crafting_shaped}), and the Aweonanium
 * sword into the Smartsword: with several pieces in the grid, the first one (reading order) is the one kept.
 */
public class AweonasoUpgradeRecipe extends ShapedRecipe {
    public AweonasoUpgradeRecipe(ShapedRecipe shaped) {
        super(shaped.getId(), shaped.getGroup(), shaped.category(), shaped.getWidth(), shaped.getHeight(),
                shaped.getIngredients(), shaped.getResultItem(RegistryAccess.EMPTY), shaped.showNotification());
    }

    @Override public ItemStack assemble(CraftingContainer grid, RegistryAccess access) {
        ItemStack result = super.assemble(grid, access);
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.getItem() instanceof ArmorItem || stack.getItem() instanceof SwordItem) {
                if (stack.getTag() != null) result.setTag(stack.getTag().copy());
                break;
            }
        }
        return result;
    }

    @Override public RecipeSerializer<?> getSerializer() { return ModRecipes.AWEONASO_UPGRADE_SERIALIZER.get(); }

    public static class Serializer implements RecipeSerializer<AweonasoUpgradeRecipe> {
        @Override public AweonasoUpgradeRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new AweonasoUpgradeRecipe(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
        }
        @Override public AweonasoUpgradeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new AweonasoUpgradeRecipe(RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buf));
        }
        @Override public void toNetwork(FriendlyByteBuf buf, AweonasoUpgradeRecipe recipe) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, recipe);
        }
    }
}

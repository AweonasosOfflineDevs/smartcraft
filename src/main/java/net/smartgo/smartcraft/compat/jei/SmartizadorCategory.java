package net.smartgo.smartcraft.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.recipe.SmartizadorRecipe;

/**
 * A Smartizador head: the Smart block on top, a Smartcore below as fuel (one charge per head), the head chosen in the
 * selector as the result. Laid out like the machine's own screen: inputs stacked on the left, result on the right.
 */
public class SmartizadorCategory implements IRecipeCategory<SmartizadorRecipe> {
    public static final RecipeType<SmartizadorRecipe> TYPE = RecipeType.create(SmartCraft.MOD_ID, "smartizador", SmartizadorRecipe.class);
    private final IDrawable icon;

    public SmartizadorCategory(IGuiHelper gui) { icon = gui.createDrawableItemLike(ModBlocks.SMARTIZADOR.get()); }

    @Override public RecipeType<SmartizadorRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.smartcraft.smartizador"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 96; }
    @Override public int getHeight() { return 42; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SmartizadorRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(1, 1).setStandardSlotBackground().addIngredients(recipe.getIngredients().get(0));
        builder.addInputSlot(1, 23).setStandardSlotBackground().addItemStack(new ItemStack(ModItems.SMARTCORE.get()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.smartizador.fuel")));
        builder.addOutputSlot(71, 12).setOutputSlotBackground()
                .addItemStack(recipe.getResultItem(Minecraft.getInstance().level.registryAccess()));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, SmartizadorRecipe recipe, IFocusGroup focuses) {
        builder.addRecipeArrowWidget().setPosition(32, 13);
    }

    @Override public ResourceLocation getRegistryName(SmartizadorRecipe recipe) { return recipe.getId(); }
}

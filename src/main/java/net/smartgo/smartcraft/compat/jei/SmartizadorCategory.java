package net.smartgo.smartcraft.compat.jei;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
    private static final ResourceLocation FURNACE_GUI = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/furnace.png");
    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableStatic slot;
    private final IDrawableStatic arrow;

    public SmartizadorCategory(IGuiHelper gui) {
        background = gui.createBlankDrawable(96, 42);
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ModBlocks.SMARTIZADOR.get()));
        slot = gui.getSlotDrawable();
        arrow = gui.createDrawable(FURNACE_GUI, 79, 34, 24, 17);
    }

    @Override public RecipeType<SmartizadorRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.smartcraft.smartizador"); }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SmartizadorRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 1, 1).setBackground(slot, -1, -1)
                .addIngredients(recipe.getIngredients().get(0));
        builder.addSlot(RecipeIngredientRole.INPUT, 1, 23).setBackground(slot, -1, -1)
                .addItemStack(new ItemStack(ModItems.SMARTCORE.get()))
                .addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.smartizador.fuel")));
        var output = builder.addSlot(RecipeIngredientRole.OUTPUT, 71, 12).setBackground(slot, -1, -1);
        var level = Minecraft.getInstance().level;
        if (level != null) {
            output.addItemStack(recipe.getResultItem(level.registryAccess()));
        }
    }

    @Override
    public void draw(SmartizadorRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        arrow.draw(guiGraphics, 32, 13);
    }

    @Override public ResourceLocation getRegistryName(SmartizadorRecipe recipe) { return recipe.getId(); }
}

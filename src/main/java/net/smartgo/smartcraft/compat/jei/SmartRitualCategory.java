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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartRitual;
import net.smartgo.smartcraft.item.ModItems;

import java.util.List;

/**
 * The ritual that opens the Anillo Smart (see SmartRitual and SmartizadorBlockEntity.startRitual): a 3x3 base with a
 * Smart head on each corner and smartgorita blocks on the cross, the Smartizador on top of the centre, and a right click
 * on it with an Unstable Smartcore. It has no item result: it builds the ring, the portal to the Smart dimension.
 */
public class SmartRitualCategory implements IRecipeCategory<SmartRitualCategory.Ritual> {
    /** The ritual is one fixed recipe, not data. */
    public enum Ritual { INSTANCE }

    public static final RecipeType<Ritual> TYPE = RecipeType.create(SmartCraft.MOD_ID, "anillo_smart", Ritual.class);
    private static final ResourceLocation FURNACE_GUI = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/furnace.png");
    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableStatic slot;
    private final IDrawableStatic arrow;

    public SmartRitualCategory(IGuiHelper gui) {
        background = gui.createBlankDrawable(170, 56);
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()));
        slot = gui.getSlotDrawable();
        arrow = gui.createDrawable(FURNACE_GUI, 79, 34, 24, 17);
    }

    @Override public RecipeType<Ritual> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.smartcraft.ritual.title"); }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Ritual recipe, IFocusGroup focuses) {
        List<ItemStack> heads = BuiltInRegistries.ITEM.stream()
                .filter(item -> item instanceof BlockItem block && block.getBlock().defaultBlockState().is(SmartRitual.HEADS))
                .map(ItemStack::new).toList();
        ItemStack smartgorita = new ItemStack(ModBlocks.SMARTGORITA_BLOCK.get());
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            var baseSlot = builder.addSlot(RecipeIngredientRole.INPUT, 1 + col * 18, 2 + row * 18).setBackground(slot, -1, -1);
            if (row != 1 && col != 1) {
                baseSlot.addItemStacks(heads).addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.corner")));
            } else {
                baseSlot.addItemStack(smartgorita);
            }
        }
        builder.addSlot(RecipeIngredientRole.INPUT, 64, 2).setBackground(slot, -1, -1)
                .addItemStack(new ItemStack(ModBlocks.SMARTIZADOR.get()))
                .addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.machine")));
        builder.addSlot(RecipeIngredientRole.INPUT, 64, 38).setBackground(slot, -1, -1)
                .addItemStack(new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()))
                .addTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.activate")));
    }

    @Override
    public void draw(Ritual recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        arrow.draw(guiGraphics, 86, 20);
        var font = Minecraft.getInstance().font;
        var lines = font.split(Component.translatable("jei.smartcraft.ritual.result"), 54);
        int y = 4 + (50 - lines.size() * font.lineHeight) / 2;
        for (var line : lines) {
            guiGraphics.drawString(font, line, 115, y, 0xFF404040, false);
            y += font.lineHeight;
        }
    }

    @Override public ResourceLocation getRegistryName(Ritual recipe) { return ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "anillo_smart"); }
}

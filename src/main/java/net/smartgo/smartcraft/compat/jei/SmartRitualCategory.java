package net.smartgo.smartcraft.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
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
    private final IDrawable icon;

    public SmartRitualCategory(IGuiHelper gui) { icon = gui.createDrawableItemLike(ModItems.UNSTABLE_SMARTCORE.get()); }

    @Override public RecipeType<Ritual> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.smartcraft.ritual.title"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 170; }
    @Override public int getHeight() { return 56; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Ritual recipe, IFocusGroup focuses) {
        List<ItemStack> heads = BuiltInRegistries.ITEM.stream()
                .filter(item -> item instanceof BlockItem block && block.getBlock().defaultBlockState().is(SmartRitual.HEADS))
                .map(ItemStack::new).toList();
        ItemStack smartgorita = new ItemStack(ModBlocks.SMARTGORITA_BLOCK.get());
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            var slot = builder.addInputSlot(1 + col * 18, 2 + row * 18).setStandardSlotBackground();
            if (row != 1 && col != 1) {
                slot.addItemStacks(heads).addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.corner")));
            } else {
                slot.addItemStack(smartgorita);
            }
        }
        builder.addInputSlot(64, 2).setStandardSlotBackground().addItemStack(new ItemStack(ModBlocks.SMARTIZADOR.get()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.machine")));
        builder.addInputSlot(64, 38).setStandardSlotBackground().addItemStack(new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.smartcraft.ritual.activate")));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, Ritual recipe, IFocusGroup focuses) {
        builder.addRecipeArrowWidget().setPosition(86, 20);
        builder.addText(Component.translatable("jei.smartcraft.ritual.result"), 54, 50).setPosition(115, 4)
                .setColor(0xFF404040).setTextAlignment(mezz.jei.api.gui.placement.VerticalAlignment.CENTER);
    }

    @Override public ResourceLocation getRegistryName(Ritual recipe) { return ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "anillo_smart"); }
}

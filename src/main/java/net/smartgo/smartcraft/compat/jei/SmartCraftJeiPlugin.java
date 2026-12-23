package net.smartgo.smartcraft.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.client.SmartizadorScreen;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.recipe.ModRecipes;
import net.smartgo.smartcraft.recipe.SmartizadorRecipe;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Just Enough Items integration. JEI finds this class by its annotation and is the only thing that loads it, so
 * SmartCraft keeps running without JEI. Vanilla recipes (crafting table, furnaces, stonecutter, campfire) already show
 * up by themselves; this adds what JEI cannot know: the Smartizador's heads, the ritual that opens the Anillo Smart, and
 * info pages for things that come from the world rather than from a recipe.
 */
@JeiPlugin
public class SmartCraftJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "jei_plugin"); }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new SmartizadorCategory(gui), new SmartRitualCategory(gui));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            List<SmartizadorRecipe> heads = level.getRecipeManager().getAllRecipesFor(ModRecipes.SMARTIZADOR.get()).stream()
                    .sorted(Comparator.comparing(recipe -> recipe.getId().toString())).toList();   // same order as the selector
            registration.addRecipes(SmartizadorCategory.TYPE, heads);
        }
        registration.addRecipes(SmartRitualCategory.TYPE, List.of(SmartRitualCategory.Ritual.INSTANCE));
        addInfo(registration);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.SMARTIZADOR.get()), SmartizadorCategory.TYPE, SmartRitualCategory.TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()), SmartRitualCategory.TYPE);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // the empty panel under the result slot: "Show recipes" for the Smartizador
        registration.addRecipeClickArea(SmartizadorScreen.class, 138, 54, 28, 16, SmartizadorCategory.TYPE);
    }

    private static void addInfo(IRecipeRegistration registration) {
        info(registration, "smartgorita", ModBlocks.SMARTGORITA_ORE.get(), ModItems.SMARTGORITA_BRUTO.get());
        info(registration, "darkgonita", ModBlocks.DARKGONITA_ORE.get(), ModItems.DARKGONITA_BRUTO.get());
        info(registration, "aweonanium", ModBlocks.AWEONANIUM_ORE.get(), ModItems.AWEONANIUM.get());
        info(registration, "smart_water", ModItems.SMART_WATER_BUCKET.get());
        info(registration, "darkgocum", ModItems.DARKGOCUM_BUCKET.get());
        info(registration, "cuy_meat", ModItems.CUY_MEAT.get(), ModItems.COOKED_CUY.get());
        info(registration, "cuy_chactado", ModItems.CUY_CHACTADO.get());
        info(registration, "david_sleepo_taming", ModItems.GORRA_SLEEPO.get(), ModItems.HUESO_SLEEPO.get());
        info(registration, "malla_frog", ModItems.MALLA_FROG.get());
        info(registration, "character_material", ModItems.MALLA_FROG.get(), ModItems.QUESO_BLINDADO.get(), ModItems.PELOTA_100FPS.get(), ModItems.NOTA_PERFECTA.get());
        info(registration, "aweonaso_armor", ModItems.AWEONASO_HELMET.get(), ModItems.AWEONASO_CHESTPLATE.get(), ModItems.AWEONASO_LEGGINGS.get(), ModItems.AWEONASO_BOOTS.get());
        info(registration, "smart_tools", ModItems.DARKGONITA_SWORD.get(), ModItems.DARKGONITA_PICKAXE.get(), ModItems.DARKGONITA_AXE.get(), ModItems.DARKGONITA_SHOVEL.get(), ModItems.DARKGONITA_HOE.get(),
                ModItems.AWEONANIUM_SWORD.get(), ModItems.AWEONANIUM_PICKAXE.get(), ModItems.AWEONANIUM_AXE.get(), ModItems.AWEONANIUM_SHOVEL.get(), ModItems.AWEONANIUM_HOE.get());
        info(registration, "smartsword", ModItems.SMARTSWORD.get());
        info(registration, "smartcore", ModItems.SMARTCORE.get());
        info(registration, "unstable_smartcore", ModItems.UNSTABLE_SMARTCORE.get());
        info(registration, "smartizador", ModBlocks.SMARTIZADOR.get());
        info(registration, "character_armor",
                ModItems.CHEEMSFROGER_HAT.get(), ModItems.CHEEMSFROGER_ROBE.get(), ModItems.CHEEMSFROGER_TROUSERS.get(), ModItems.CHEEMSFROGER_BOOTS.get(),
                ModItems.KANNODI_HEAD.get(), ModItems.KANNODI_SUIT.get(), ModItems.KANNODI_TROUSERS.get(), ModItems.KANNODI_SHOES.get(),
                ModItems.FRANCO_HEAD.get(), ModItems.FRANCO_JERSEY.get(), ModItems.FRANCO_SHORTS.get(), ModItems.FRANCO_CLEATS.get(),
                ModItems.EXIO_HEAD.get(), ModItems.EXIO_COAT.get(), ModItems.EXIO_PANTS.get(), ModItems.EXIO_BOOTS.get());
    }

    /** One info page, text from {@code jei.smartcraft.info.<key>}, shown on every item given. */
    private static void info(IRecipeRegistration registration, String key, ItemLike... items) {
        registration.addItemStackInfo(Stream.of(items).map(ItemStack::new).toList(),
                Component.translatable("jei.smartcraft.info." + key));
    }
}

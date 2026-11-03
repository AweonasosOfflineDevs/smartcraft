package net.smartgo.smartcraft.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

public class ModCreativeModeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SmartCraft.MOD_ID);

    public static final RegistryObject<CreativeModeTab> SMARTCRAFT_TAB =
            CREATIVE_MODE_TABS.register("smartcraft_tab", () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModBlocks.SMARTGO.get()))
                    .title(Component.translatable("creativetab.smartcraft_tab"))
                    .displayItems((parameters, output) -> {
                        output.accept(ModBlocks.SMARTGO.get());
                        output.accept(ModBlocks.DARKGO.get());
                        output.accept(ModBlocks.GLINK_SMART.get());
                        output.accept(ModBlocks.MR_SMART.get());
                        output.accept(ModBlocks.SMART.get());
                        output.accept(ModBlocks.SMART_18WN.get());
                        output.accept(ModBlocks.SMART_2807.get());
                        output.accept(ModBlocks.SMART_CASTILLO.get());
                        output.accept(ModBlocks.SMART_CD.get());
                        output.accept(ModBlocks.SMART_CPSITO.get());
                        output.accept(ModBlocks.SMART_DEL_OXXO.get());
                        output.accept(ModBlocks.SMART_ELPEPE.get());
                        output.accept(ModBlocks.SMART_FALOPA.get());
                        output.accept(ModBlocks.SMART_FIXION.get());
                        output.accept(ModBlocks.SMART_FLOYD.get());
                        output.accept(ModBlocks.SMART_KEK.get());
                        output.accept(ModBlocks.SMART_MASTER_7PRO.get());
                        output.accept(ModBlocks.SMART_MIZUNO.get());
                        output.accept(ModBlocks.SMART_MOMARDOPAPU.get());
                        output.accept(ModBlocks.SMART_NAVIDAD.get());
                        output.accept(ModBlocks.SMART_NONSITO.get());
                        output.accept(ModBlocks.SMART_SANS.get());
                        output.accept(ModBlocks.SMART_SUPER_IDOL.get());
                        output.accept(ModBlocks.SMART_ZAD.get());
                        output.accept(ModBlocks.SMART_ZAMN.get());
                        output.accept(ModBlocks.SMARTDEL_CALAMAR.get());
                        output.accept(ModBlocks.SMARTGHOST.get());
                        output.accept(ModBlocks.SMARTIZADOR.get());
                        output.accept(ModBlocks.SMARTLINKED.get());
                        output.accept(ModBlocks.SMARTROX.get());
                        output.accept(ModBlocks.SMARTSMILE.get());
                        output.accept(ModBlocks.SMARTTLER.get());
                        output.accept(ModBlocks.SMARTY.get());
                        output.accept(ModBlocks.SMARTGORITA_ORE.get());
                        output.accept(ModItems.SMARTGORITA_BRUTO.get());
                        output.accept(ModItems.SMARTGORITA_LINGOTE.get());
                        output.accept(ModItems.SMARTCORE.get());
                        output.accept(ModBlocks.SMARTGORITA_BLOCK.get());
                        output.accept(ModItems.UNSTABLE_SMARTCORE.get());
                        output.accept(ModBlocks.SMART_STONE.get());
                        output.accept(ModBlocks.SMART_FRACTURED_SOIL.get());
                          output.accept(ModBlocks.SMART_FLOATING_STONE.get());
                          output.accept(ModBlocks.SMART_ANCIENT_PAVEMENT.get());
                          output.accept(ModBlocks.SMART_BROKEN_PAVEMENT.get());
                        output.accept(ModBlocks.SMART_ANCIENT_BRICKS.get());
                          output.accept(ModBlocks.SMART_ANCIENT_STAIRS.get());
                          output.accept(ModBlocks.SMART_ANCIENT_SLAB.get());
                          output.accept(ModBlocks.SMART_ANCIENT_WALL.get());
                        output.accept(ModBlocks.SMART_RUNE_BRICKS.get());
                        output.accept(ModBlocks.SMART_POLISHED_STONE.get());
                        output.accept(ModBlocks.SMART_CRIMSON_SPROUTS.get());
                        output.accept(ModBlocks.SMART_ASH.get());
                        output.accept(ModBlocks.SMART_CRUST.get());
                        output.accept(ModBlocks.SMART_FRACTURED_STONE.get());
                        output.accept(ModBlocks.SMART_RESONATOR.get());
                         output.accept(ModBlocks.SMART_ENERGY_EMITTER.get());
                        output.accept(ModBlocks.SMART_PILLAR.get());
                        output.accept(ModBlocks.SMART_CRYSTAL.get());
                        output.accept(ModBlocks.SMART_CRIMSON_LOG.get());
                        output.accept(ModBlocks.SMART_CRIMSON_WOOD.get());
                        output.accept(ModBlocks.STRIPPED_SMART_CRIMSON_LOG.get());
                        output.accept(ModBlocks.STRIPPED_SMART_CRIMSON_WOOD.get());
                        output.accept(ModBlocks.SMART_CRIMSON_PLANKS.get());
                        output.accept(ModBlocks.SMART_CRIMSON_LEAVES.get());
                        output.accept(ModBlocks.SMART_CRIMSON_SAPLING.get());
                        output.accept(ModBlocks.SMART_CRIMSON_STAIRS.get());
                        output.accept(ModBlocks.SMART_CRIMSON_SLAB.get());
                        output.accept(ModBlocks.SMART_CRIMSON_FENCE.get());
                        output.accept(ModBlocks.SMART_CRIMSON_FENCE_GATE.get());
                        output.accept(ModBlocks.SMART_CRIMSON_DOOR.get());
                        output.accept(ModBlocks.SMART_CRIMSON_TRAPDOOR.get());
                        output.accept(ModBlocks.SMART_CRIMSON_BUTTON.get());
                        output.accept(ModBlocks.SMART_CRIMSON_PRESSURE_PLATE.get());
                        output.accept(ModItems.COWNNODI_SPAWN_EGG.get());
                        output.accept(ModItems.SMART_WATER_BUCKET.get());
                    })
                    .build());

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}

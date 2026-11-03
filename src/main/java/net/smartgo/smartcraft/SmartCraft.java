package net.smartgo.smartcraft;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.smartgo.smartcraft.client.SmartizadorScreen;
import net.smartgo.smartcraft.block.entity.ModBlockEntities;
import net.smartgo.smartcraft.menu.ModMenus;
import net.smartgo.smartcraft.recipe.ModRecipes;
import net.smartgo.smartcraft.item.ModCreativeModeTabs;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.item.ModItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(SmartCraft.MOD_ID)
public class SmartCraft
{
    // Define mod id in a common place for everything to reference
    public static final String MOD_ID = "smartcraft";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    public SmartCraft(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();
        net.smartgo.smartcraft.fluid.ModFluids.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModItems.register(modEventBus);
        net.smartgo.smartcraft.entity.ModEntities.TYPES.register(modEventBus);
        ModCreativeModeTabs.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        ModRecipes.register(modEventBus);
        net.smartgo.smartcraft.worldgen.ModWorldFeatures.register(modEventBus);


        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);


        // Register ourselves for server and other game events we are interested in
        MinecraftForge.EVENT_BUS.register(this);




    }

    private void commonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> net.minecraftforge.fluids.FluidInteractionRegistry.addInteraction(
                net.minecraftforge.common.ForgeMod.LAVA_TYPE.get(),
                new net.minecraftforge.fluids.FluidInteractionRegistry.InteractionInformation(
                        net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER_TYPE.get(),
                        state -> state.isSource() ? net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()
                                : net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState())));
    }



    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event)
    {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents
    {
        @SubscribeEvent
        public static void registerDimensionEffects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD_ID, "smart"),
                    new net.smartgo.smartcraft.client.SmartDimensionSky());
        }
        @SubscribeEvent
        public static void registerEntityLayers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(net.smartgo.smartcraft.client.CownnodiRenderer.LAYER,
                    net.smartgo.smartcraft.client.CownnodiRenderer::createBodyLayer);
        }
        @SubscribeEvent
        public static void reloadMonument(net.minecraftforge.client.event.RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) resources ->
                    Minecraft.getInstance().execute(() -> {
                        net.smartgo.smartcraft.client.SmartMonumentRenderer.clearMeshes();
                        net.smartgo.smartcraft.client.SmartMaterialGlow.clear();
                        net.smartgo.smartcraft.client.SmartIslandEnergyRenderer.clear();
                    }));
        }
        @SubscribeEvent
        public static void registerRenderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlockEntities.SMARTIZADOR.get(), net.smartgo.smartcraft.client.SmartizadorRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.SMART_ENERGY_EMITTER.get(), net.smartgo.smartcraft.client.SmartIslandEnergyRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.COWNNODI.get(), net.smartgo.smartcraft.client.CownnodiRenderer::new);
        }

        @SubscribeEvent
        public static void registerBlockColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
            event.register((state, level, pos, tint) -> 0xFF2020, ModBlocks.SMART_PORTAL.get());
            event.register((state, level, pos, tint) -> 0x9B3048, ModBlocks.SMART_CRIMSON_LEAVES.get());
        }

        @SubscribeEvent
        public static void registerItemColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
            event.register((stack, tint) -> tint == 0 ? 0x9B3048 : -1, ModBlocks.SMART_CRIMSON_LEAVES.get());
            // Tint the existing sprite each frame, preserving the replaceable texture.
            event.register((stack, tint) -> {
                double phase = (net.minecraft.Util.getMillis() % 1400L) * (Math.PI * 2 / 1400.0);
                int channel = (int) (110 + 145 * (0.5 + 0.5 * Math.sin(phase)));
                return 0xFF0000 | channel << 8 | channel;
            }, ModItems.UNSTABLE_SMARTCORE.get());
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event)
        {
            event.enqueueWork(() -> MenuScreens.register(ModMenus.SMARTIZADOR.get(), SmartizadorScreen::new));
            event.enqueueWork(() -> {
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                        net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER.get(), net.minecraft.client.renderer.RenderType.translucent());
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                        net.smartgo.smartcraft.fluid.ModFluids.FLOWING_SMART_WATER.get(), net.minecraft.client.renderer.RenderType.translucent());
            });
            // Some client setup code
            LOGGER.info("HELLO FROM CLIENT SETUP");
            LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());
        }
    }
}

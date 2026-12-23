package net.smartgo.smartcraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import net.smartgo.smartcraft.client.SmartizadorScreen;
import net.smartgo.smartcraft.block.entity.ModBlockEntities;
import net.smartgo.smartcraft.menu.ModMenus;
import net.smartgo.smartcraft.recipe.ModRecipes;
import net.smartgo.smartcraft.item.ModCreativeModeTabs;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.item.ModItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(SmartCraft.MOD_ID)
public class SmartCraft
{
    // Define mod id in a common place for everything to reference
    public static final String MOD_ID = "smartcraft";

    public SmartCraft(FMLJavaModLoadingContext context)
    {
        IEventBus modEventBus = context.getModEventBus();
        net.smartgo.smartcraft.fluid.ModFluids.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModItems.register(modEventBus);
        net.smartgo.smartcraft.sound.ModSounds.register(modEventBus);
        net.smartgo.smartcraft.ability.ModAbilityEffects.register(modEventBus);
        net.smartgo.smartcraft.entity.AlanreyesEggs.register(modEventBus);
        net.smartgo.smartcraft.network.AbilityNetwork.register();
        net.smartgo.smartcraft.ability.matias.MatiasNetwork.register();
        net.smartgo.smartcraft.network.DarkgoSummonNetwork.register();
        net.smartgo.smartcraft.network.SmartSectorNetwork.register();
        net.smartgo.smartcraft.network.AlanreyesKingNetwork.register();
        net.smartgo.smartcraft.entity.Darkgo.raiseHealthCap();
        net.smartgo.smartcraft.worldgen.SapofuerteTracker.register();
        net.smartgo.smartcraft.entity.ModEntities.TYPES.register(modEventBus);
        ModCreativeModeTabs.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        ModRecipes.register(modEventBus);
        net.smartgo.smartcraft.worldgen.ModWorldFeatures.register(modEventBus);


        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);


        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.PlayerTickEvent event) -> {
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && !event.player.level().isClientSide
                    && (event.player.isEyeInFluidType(net.smartgo.smartcraft.fluid.ModFluids.DARKGOCUM_TYPE.get())
                        || event.player.isInFluidType(net.smartgo.smartcraft.fluid.ModFluids.DARKGOCUM_TYPE.get()))) {
                // Inside the Sapofuerte (its trap pits) Darkgocum is stronger: Wither II.
                int amplifier = net.smartgo.smartcraft.worldgen.SapofuerteTracker.of(event.player).isPresent() ? 1 : 0;
                event.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WITHER, 80, amplifier, true, true));
            }
        });




    }

    private void commonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> net.minecraftforge.fluids.FluidInteractionRegistry.addInteraction(
                net.minecraftforge.common.ForgeMod.LAVA_TYPE.get(),
                new net.minecraftforge.fluids.FluidInteractionRegistry.InteractionInformation(
                        net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER_TYPE.get(),
                        state -> state.isSource() ? net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState()
                                : net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState())));
        event.enqueueWork(() -> {
            DispenserBlock.registerBehavior(ModItems.DARKGOCUM_BUCKET.get(), net.minecraftforge.fluids.DispenseFluidContainer.getInstance());
            // Forge gives subclasses of BucketItem no fluid handler, so DispenseFluidContainer would just drop this one.
            DispenserBlock.registerBehavior(ModItems.SMART_WATER_BUCKET.get(), new DefaultDispenseItemBehavior() {
                @Override protected ItemStack execute(BlockSource source, ItemStack stack) {
                    var pos = source.getPos().relative(source.getBlockState().getValue(DispenserBlock.FACING));
                    return ((BucketItem) stack.getItem()).emptyContents(null, source.getLevel(), pos, null, stack)
                            ? new ItemStack(Items.BUCKET) : super.execute(source, stack);
                }
            });
        });
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents
    {
        @SubscribeEvent
        public static void registerGeometryLoaders(net.minecraftforge.client.event.ModelEvent.RegisterGeometryLoaders event) {
            event.register("smart_pipe", net.smartgo.smartcraft.client.SmartPipeModel.Loader.INSTANCE);
        }
        @SubscribeEvent
        public static void registerDimensionEffects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD_ID, "smart"),
                    new net.smartgo.smartcraft.client.SmartDimensionSky());
        }
        @SubscribeEvent
        public static void registerEntityLayers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(net.smartgo.smartcraft.client.CownnodiRenderer.LAYER,
                    net.smartgo.smartcraft.client.CownnodiRenderer::createBodyLayer);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.EsocristianRenderer.LAYER,
                    net.smartgo.smartcraft.client.EsocristianRenderer::createBodyLayer);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.DarkgoRenderer.LAYER, net.smartgo.smartcraft.client.DarkgoGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.CuyRenderer.LAYER, net.smartgo.smartcraft.client.CuyGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.DavidSleepoRenderer.LAYER, net.smartgo.smartcraft.client.DavidSleepoGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.M16Model.LAYER, net.smartgo.smartcraft.client.M16Model::create);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.TenksitRenderer.LAYER, net.smartgo.smartcraft.client.TenksitGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.GuneitorRenderer.LAYER, net.smartgo.smartcraft.client.GuneitorGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.AngelwdRenderer.LAYER, net.smartgo.smartcraft.client.AngelwdGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.AlanreyesRenderer.LAYER, net.smartgo.smartcraft.client.AlanreyesGeometry::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.AlanreyesRenderer.STINGER, net.smartgo.smartcraft.client.AlanreyesRenderer::stinger);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.HeadCrawlerRenderer.LAYER, net.smartgo.smartcraft.client.HeadCrawlerRenderer::layer);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.RiftStalkerRenderer.LAYER, net.smartgo.smartcraft.client.RiftStalkerRenderer::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.SilentKeeperRenderer.LAYER, net.smartgo.smartcraft.client.SilentKeeperRenderer::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.SentinelDroneRenderer.LAYER, net.smartgo.smartcraft.client.SentinelDroneRenderer::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.SmartCommanderRenderer.LAYER, net.smartgo.smartcraft.client.SmartCommanderRenderer::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.SmartGuardianRenderer.LAYER, net.smartgo.smartcraft.client.SmartGuardianRenderer::body);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.HeadCrawlerRenderer.LEGS, net.smartgo.smartcraft.client.HeadCrawlerRenderer::legs);
            event.registerLayerDefinition(net.smartgo.smartcraft.client.EsocheemsRenderer.LAYER,
                    net.smartgo.smartcraft.client.EsocheemsRenderer::createBodyLayer);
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
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.ESOCRISTIAN.get(), net.smartgo.smartcraft.client.EsocristianRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.ESOCHEEMS.get(), net.smartgo.smartcraft.client.EsocheemsRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_ZOMBIE.get(), net.smartgo.smartcraft.client.GuneitorRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_SKELETON.get(), net.smartgo.smartcraft.client.DavidSleepoRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.TENKSIT.get(), net.smartgo.smartcraft.client.TenksitRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_CREEPER.get(), net.smartgo.smartcraft.client.AngelwdRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.ANGELWD_BOMB.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.DARKGO.get(), net.smartgo.smartcraft.client.DarkgoRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.DARKGO_GHOST.get(), net.smartgo.smartcraft.client.DarkgoGhostRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.CUY.get(), net.smartgo.smartcraft.client.CuyRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.ALANREYES.get(), net.smartgo.smartcraft.client.AlanreyesRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.ALANREYES_KING.get(), net.smartgo.smartcraft.client.AlanreyesKingRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.RIFT_STALKER.get(), net.smartgo.smartcraft.client.RiftStalkerRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SILENT_KEEPER.get(), net.smartgo.smartcraft.client.SilentKeeperRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SENTINEL_DRONE.get(), net.smartgo.smartcraft.client.SentinelDroneRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_COMMANDER.get(), net.smartgo.smartcraft.client.SmartCommanderRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SIEGE_WALKER.get(), net.smartgo.smartcraft.client.SiegeWalkerRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_MACHINE.get(), net.smartgo.smartcraft.client.SmartMachineRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SMART_GUARDIAN.get(), net.smartgo.smartcraft.client.SmartGuardianRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.HEAD_CRAWLER.get(), net.smartgo.smartcraft.client.HeadCrawlerRenderer::new);
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.SILK_COCOON.get(), net.smartgo.smartcraft.client.SilkCocoonRenderer::new);
        }

        @SubscribeEvent
        public static void registerBlockColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Block event) {
            event.register((state, level, pos, tint) -> 0xFF2020, ModBlocks.SMART_PORTAL.get());
            event.register((state, level, pos, tint) -> 0x9B3048, ModBlocks.SMART_CRIMSON_LEAVES.get());
            event.register((state, level, pos, tint) -> 0xFF2448, ModBlocks.SMART_CRIMSON_VINES.get());
        }

        @SubscribeEvent
        public static void registerItemColors(net.minecraftforge.client.event.RegisterColorHandlersEvent.Item event) {
            event.register((stack, tint) -> tint == 0 ? 0x9B3048 : -1, ModBlocks.SMART_CRIMSON_LEAVES.get());
            event.register((stack, tint) -> 0xFF2448, ModBlocks.SMART_CRIMSON_VINES.get());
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
                // Blend Darkgocum's surface alpha when viewed above or below the liquid.
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                        net.smartgo.smartcraft.fluid.ModFluids.DARKGOCUM.get(), net.minecraft.client.renderer.RenderType.translucent());
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(
                        net.smartgo.smartcraft.fluid.ModFluids.FLOWING_DARKGOCUM.get(), net.minecraft.client.renderer.RenderType.translucent());
            });
        }
    }
}

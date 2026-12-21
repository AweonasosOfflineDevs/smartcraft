package net.smartgo.smartcraft.fluid;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.item.ModItems;

public final class ModFluids {
    // Block light and the optional additive visual pass are independent.
    public static final boolean USE_ADDITIVE_WATER_GLOW = false;
    public static final boolean USE_SHORE_WATER_GRADIENT = false;
    public static int waterLightLevel() { return 15; }
    public static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, SmartCraft.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, SmartCraft.MOD_ID);
    public static final RegistryObject<FluidType> SMART_WATER_TYPE = TYPES.register("smart_water", () ->
            new SmartWaterType(FluidType.Properties.create().descriptionId("fluid.smartcraft.smart_water")
                    .lightLevel(waterLightLevel()).density(1000).viscosity(1000).temperature(300)
                    .canSwim(true).canDrown(true).canExtinguish(true).canHydrate(true)
                    .supportsBoating(true).fallDistanceModifier(0).canConvertToSource(false)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));
    public static final RegistryObject<FlowingFluid> SMART_WATER = FLUIDS.register("smart_water",
            () -> new ForgeFlowingFluid.Source(properties()));
    public static final RegistryObject<FlowingFluid> FLOWING_SMART_WATER = FLUIDS.register("flowing_smart_water",
            () -> new ForgeFlowingFluid.Flowing(properties()));

    public static final RegistryObject<FluidType> DARKGOCUM_TYPE = TYPES.register("darkgocum", () ->
            new DarkgocumType(FluidType.Properties.create().descriptionId("fluid.smartcraft.darkgocum")
                    .density(1200).viscosity(1400).temperature(300).canSwim(true).canDrown(true)
                    .canExtinguish(false).canHydrate(false).supportsBoating(false).fallDistanceModifier(0)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));
    public static final RegistryObject<FlowingFluid> DARKGOCUM = FLUIDS.register("darkgocum",
            () -> new ForgeFlowingFluid.Source(darkgocumProperties()));
    public static final RegistryObject<FlowingFluid> FLOWING_DARKGOCUM = FLUIDS.register("flowing_darkgocum",
            () -> new ForgeFlowingFluid.Flowing(darkgocumProperties()));

    private static ForgeFlowingFluid.Properties darkgocumProperties() {
        return new ForgeFlowingFluid.Properties(DARKGOCUM_TYPE, DARKGOCUM, FLOWING_DARKGOCUM)
                .block(ModBlocks.DARKGOCUM).bucket(ModItems.DARKGOCUM_BUCKET)
                .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(5).explosionResistance(100);
    }

    private static ForgeFlowingFluid.Properties properties() {
        return new ForgeFlowingFluid.Properties(SMART_WATER_TYPE, SMART_WATER, FLOWING_SMART_WATER)
                .block(ModBlocks.SMART_WATER).bucket(ModItems.SMART_WATER_BUCKET)
                .slopeFindDistance(4).levelDecreasePerBlock(1).tickRate(5).explosionResistance(100);
    }

    public static void register(IEventBus bus) { TYPES.register(bus); FLUIDS.register(bus); }
}

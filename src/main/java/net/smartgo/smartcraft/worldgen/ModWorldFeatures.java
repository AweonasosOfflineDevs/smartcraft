package net.smartgo.smartcraft.worldgen;

import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;

public final class ModWorldFeatures {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, SmartCraft.MOD_ID);
    public static final RegistryObject<SmartFracturedTerrain> FRACTURED_TERRAIN = FEATURES.register("smart_fractured_terrain", SmartFracturedTerrain::new);
    public static final RegistryObject<SmartFracturedDecoration> FRACTURED_DECORATION = FEATURES.register("smart_fractured_decoration", SmartFracturedDecoration::new);
    public static final RegistryObject<SmartIslandPondsFeature> ISLAND_PONDS = FEATURES.register("smart_island_ponds", SmartIslandPondsFeature::new);
    public static final RegistryObject<SmartForestWaterFeature> FOREST_WATER = FEATURES.register("smart_forest_water", SmartForestWaterFeature::new);
    public static final RegistryObject<SmartWaterwaysFeature> WATERWAYS = FEATURES.register("smart_waterways", SmartWaterwaysFeature::new);
    public static final RegistryObject<SmartWaterfallFeature> WATERFALL = FEATURES.register("smart_waterfall", SmartWaterfallFeature::new);
    public static final RegistryObject<SmartCrimsonTreeFeature> CRIMSON_TREE = FEATURES.register("smart_crimson_tree",
            SmartCrimsonTreeFeature::new);
    public static final RegistryObject<SmartLandscapeFeature> CRYSTALS = FEATURES.register("smart_crystal_patch",
            () -> new SmartLandscapeFeature(SmartLandscapeFeature.Kind.CRYSTALS));
    public static final RegistryObject<SmartLandscapeFeature> RUIN = FEATURES.register("smart_ruin",
            () -> new SmartLandscapeFeature(SmartLandscapeFeature.Kind.RUIN));
    public static final RegistryObject<SmartLandscapeFeature> ISLAND = FEATURES.register("smart_floating_island",
            () -> new SmartLandscapeFeature(SmartLandscapeFeature.Kind.ISLAND));
    public static void register(IEventBus bus) { FEATURES.register(bus); }
}

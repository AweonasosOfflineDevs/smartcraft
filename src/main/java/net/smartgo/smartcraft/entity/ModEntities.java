package net.smartgo.smartcraft.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, SmartCraft.MOD_ID);
    public static final RegistryObject<EntityType<Cownnodi>> COWNNODI = TYPES.register("cownnodi",
            () -> EntityType.Builder.of(Cownnodi::new, MobCategory.CREATURE).sized(0.9F, 1.4F)
                    .clientTrackingRange(10).build(SmartCraft.MOD_ID + ":cownnodi"));

    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(COWNNODI.get(), Cownnodi.createAttributes().build());
    }
    @SubscribeEvent public static void spawns(SpawnPlacementRegisterEvent event) {
        event.register(COWNNODI.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Cownnodi::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE);
    }
}

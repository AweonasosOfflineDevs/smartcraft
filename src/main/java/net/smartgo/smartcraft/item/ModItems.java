package net.smartgo.smartcraft.item;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.item.custom.SmartcoreItem;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SmartCraft.MOD_ID);
    public static final RegistryObject<Item> SMART_WATER_BUCKET = ITEMS.register("smart_water_bucket",
            net.smartgo.smartcraft.item.custom.SmartWaterBucketItem::new);

    public static final RegistryObject<Item> SMARTGORITA_BRUTO =
            ITEMS.register("smartgorita_bruto", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> SMARTGORITA_LINGOTE =
            ITEMS.register("smartgorita_lingote", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> SMARTCORE =
            ITEMS.register("smartcore", SmartcoreItem::new);
    public static final RegistryObject<Item> UNSTABLE_SMARTCORE =
            ITEMS.register("unstable_smartcore", net.smartgo.smartcraft.item.custom.UnstableSmartcoreItem::new);
    public static final RegistryObject<Item> COWNNODI_SPAWN_EGG = ITEMS.register("cownnodi_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.COWNNODI,
                    0x302C2A, 0xE8E3DA, new Item.Properties()));

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}

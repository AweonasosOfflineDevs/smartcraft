package net.smartgo.smartcraft.item;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.item.custom.SmartWeapons;
import net.smartgo.smartcraft.item.custom.SmartcoreItem;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SmartCraft.MOD_ID);
    public static final RegistryObject<Item> SMART_WATER_BUCKET = ITEMS.register("smart_water_bucket",
            net.smartgo.smartcraft.item.custom.SmartWaterBucketItem::new);
    public static final RegistryObject<Item> DARKGOCUM_BUCKET = ITEMS.register("darkgocum_bucket",
            () -> new net.minecraft.world.item.BucketItem(net.smartgo.smartcraft.fluid.ModFluids.DARKGOCUM,
                    new Item.Properties().craftRemainder(net.minecraft.world.item.Items.BUCKET).stacksTo(1)));

    // Armadura de Aweonaso: plain armor (no passives), Netherite +4 defense per piece; base of every character armor.
    public static final RegistryObject<Item> AWEONASO_HELMET = ITEMS.register("aweonaso_helmet",
            () -> net.smartgo.smartcraft.item.custom.AweonasoArmor.piece(net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> AWEONASO_CHESTPLATE = ITEMS.register("aweonaso_chestplate",
            () -> net.smartgo.smartcraft.item.custom.AweonasoArmor.piece(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> AWEONASO_LEGGINGS = ITEMS.register("aweonaso_leggings",
            () -> net.smartgo.smartcraft.item.custom.AweonasoArmor.piece(net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> AWEONASO_BOOTS = ITEMS.register("aweonaso_boots",
            () -> net.smartgo.smartcraft.item.custom.AweonasoArmor.piece(net.minecraft.world.item.ArmorItem.Type.BOOTS));

    public static final RegistryObject<Item> CHEEMSFROGER_HAT = ITEMS.register("cheemsfroger_hat",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("cheemsfroger", net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> CHEEMSFROGER_ROBE = ITEMS.register("cheemsfroger_robe",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("cheemsfroger", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> CHEEMSFROGER_TROUSERS = ITEMS.register("cheemsfroger_trousers",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("cheemsfroger", net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> CHEEMSFROGER_BOOTS = ITEMS.register("cheemsfroger_boots",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("cheemsfroger", net.minecraft.world.item.ArmorItem.Type.BOOTS));

    // Kannodi: hollow cow head, black suit (white shirt, yellow tie), black trousers, black shoes.
    public static final RegistryObject<Item> KANNODI_HEAD = ITEMS.register("kannodi_head",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("kannodi", net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> KANNODI_SUIT = ITEMS.register("kannodi_suit",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("kannodi", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> KANNODI_TROUSERS = ITEMS.register("kannodi_trousers",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("kannodi", net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> KANNODI_SHOES = ITEMS.register("kannodi_shoes",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("kannodi", net.minecraft.world.item.ArmorItem.Type.BOOTS));

    // Franco ("La Pulga"): Blockbench pieces (tools/convert-franco-armor.cjs): hair, River jersey, skirt, boots.
    public static final RegistryObject<Item> FRANCO_HEAD = ITEMS.register("franco_head",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("franco", net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> FRANCO_JERSEY = ITEMS.register("franco_jersey",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("franco", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> FRANCO_SHORTS = ITEMS.register("franco_shorts",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("franco", net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> FRANCO_CLEATS = ITEMS.register("franco_cleats",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("franco", net.minecraft.world.item.ArmorItem.Type.BOOTS));

    // Exio (duelist): placeholder pieces (vanilla leather look) until his models exist.
    public static final RegistryObject<Item> MATIAS_HEAD = ITEMS.register("matiasmanco_hood",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("matiasmanco", net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> MATIAS_COAT = ITEMS.register("matiasmanco_coat",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("matiasmanco", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> MATIAS_PANTS = ITEMS.register("matiasmanco_pants",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("matiasmanco", net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> MATIAS_BOOTS = ITEMS.register("matiasmanco_boots",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("matiasmanco", net.minecraft.world.item.ArmorItem.Type.BOOTS));
    public static final RegistryObject<Item> EXIO_HEAD = ITEMS.register("exio_hood",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("exio", net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<Item> EXIO_COAT = ITEMS.register("exio_coat",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("exio", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<Item> EXIO_PANTS = ITEMS.register("exio_pants",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("exio", net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<Item> EXIO_BOOTS = ITEMS.register("exio_boots",
            () -> new net.smartgo.smartcraft.item.custom.CharacterArmorItem("exio", net.minecraft.world.item.ArmorItem.Type.BOOTS));

    public static final RegistryObject<Item> SMARTGORITA_BRUTO =
            ITEMS.register("smartgorita_bruto", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> SMARTGORITA_LINGOTE =
            ITEMS.register("smartgorita_lingote", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> AWEONANIUM = ITEMS.register("aweonanium", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> DARKGONITA_BRUTO = ITEMS.register("darkgonita_bruto", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> DARKGONITA_LINGOTE = ITEMS.register("darkgonita_lingote", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SMARTCORE =
            ITEMS.register("smartcore", SmartcoreItem::new);
    public static final RegistryObject<Item> UNSTABLE_SMARTCORE =
            ITEMS.register("unstable_smartcore", net.smartgo.smartcraft.item.custom.UnstableSmartcoreItem::new);
    public static final RegistryObject<Item> COWNNODI_SPAWN_EGG = ITEMS.register("cownnodi_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.COWNNODI,
                    0x302C2A, 0xE8E3DA, new Item.Properties()));
    public static final RegistryObject<Item> ESOCRISTIAN_SPAWN_EGG = ITEMS.register("esocristian_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.ESOCRISTIAN,
                    0xEDE8DF, 0x1E1B1A, new Item.Properties()));
    public static final RegistryObject<Item> ESOCHEEMS_SPAWN_EGG = ITEMS.register("esocheems_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.ESOCHEEMS,
                    0xC98A4B, 0xF3E2C3, new Item.Properties()));
    public static final RegistryObject<Item> SMART_ZOMBIE_SPAWN_EGG = ITEMS.register("smart_zombie_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SMART_ZOMBIE,
                    0x00AFAF, 0x799C65, new Item.Properties()));
    public static final RegistryObject<Item> SMART_SKELETON_SPAWN_EGG = ITEMS.register("smart_skeleton_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SMART_SKELETON,
                    0xC1C1C1, 0x494949, new Item.Properties()));
    public static final RegistryObject<Item> SMART_CREEPER_SPAWN_EGG = ITEMS.register("smart_creeper_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SMART_CREEPER,
                    0x0DA70B, 0x000000, new Item.Properties()));
    public static final RegistryObject<Item> RIFT_STALKER_SPAWN_EGG = ITEMS.register("rift_stalker_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.RIFT_STALKER,
                    0x140A24, 0xB46CFF, new Item.Properties()));
    public static final RegistryObject<Item> SENTINEL_DRONE_SPAWN_EGG = ITEMS.register("sentinel_drone_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SENTINEL_DRONE,
                    0x2A2A30, 0xFF1C22, new Item.Properties()));
    public static final RegistryObject<Item> SMART_COMMANDER_SPAWN_EGG = ITEMS.register("smart_commander_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SMART_COMMANDER,
                    0x121216, 0xA8181F, new Item.Properties()));
    public static final RegistryObject<Item> SIEGE_WALKER_SPAWN_EGG = ITEMS.register("siege_walker_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SIEGE_WALKER,
                    0x36393D, 0xE06100, new Item.Properties()));
    public static final RegistryObject<Item> SILENT_KEEPER_SPAWN_EGG = ITEMS.register("silent_keeper_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SILENT_KEEPER,
                    0x15244E, 0xEEBB30, new Item.Properties()));
    public static final RegistryObject<Item> SMART_GUARDIAN_SPAWN_EGG = ITEMS.register("smart_guardian_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.SMART_GUARDIAN,
                    0x2D2836, 0xFF7A1A, new Item.Properties()));
    public static final RegistryObject<Item> DARKGO_SPAWN_EGG = ITEMS.register("darkgo_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.DARKGO,
                    0x1A0F24, 0xF4F4F4, new Item.Properties()));
    public static final RegistryObject<Item> CUY_SPAWN_EGG = ITEMS.register("cuy_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.CUY,
                    0x8A6A4F, 0xF1E4D2, new Item.Properties()));
    public static final RegistryObject<Item> TENKSIT_SPAWN_EGG = ITEMS.register("tenksit_spawn_egg",
            () -> new net.minecraftforge.common.ForgeSpawnEggItem(net.smartgo.smartcraft.entity.ModEntities.TENKSIT,
                    0x4E8F2C, 0xA8453A, new Item.Properties()));
    /** Malla de Frog: knitted frog cloth dropped by the TenkSit; material of CheemsFroger's armour (docs/tenksit.md). */
    public static final RegistryObject<Item> MALLA_FROG = ITEMS.register("malla_frog", () -> new Item(new Item.Properties()));
    /** Character armor materials (smithing table: Aweonaso piece + material). How they are obtained is still undecided. */
    public static final RegistryObject<Item> QUESO_BLINDADO = ITEMS.register("queso_blindado", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PELOTA_100FPS = ITEMS.register("pelota_100fps", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> NOTA_PERFECTA = ITEMS.register("nota_perfecta", () -> new Item(new Item.Properties()));
    /** AngelWD's bomb: dropped by AngelWD, thrown like a snowball, explodes where it lands. */
    public static final RegistryObject<Item> BOMBA_ANGELWD = ITEMS.register("bomba_angelwd",
            () -> new net.smartgo.smartcraft.item.custom.BombaAngelwdItem(new Item.Properties().stacksTo(16)));
    /** Cuy meat (dropped by the cuy) and roasted cuy. Placeholder textures: vanilla rabbit's. */
    public static final RegistryObject<Item> CUY_MEAT = ITEMS.register("cuy_meat", () -> new Item(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(3).saturationMod(.3F).meat().build())));
    public static final RegistryObject<Item> COOKED_CUY = ITEMS.register("cooked_cuy", () -> new Item(new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(7).saturationMod(.75F).meat().build())));
    /** Cuy chactado: a plate (cooked cuy + potato) eaten a portion at a time, see {@link net.smartgo.smartcraft.item.custom.CuyChactadoItem}. */
    public static final RegistryObject<Item> CUY_CHACTADO = ITEMS.register("cuy_chactado", net.smartgo.smartcraft.item.custom.CuyChactadoItem::new);
    /** DavidSleepo's cap (rare drop, wearable) and the Hueso Sleepo (rare drop): together they tame a DavidSleepo. */
    public static final RegistryObject<Item> GORRA_SLEEPO = ITEMS.register("gorra_sleepo", net.smartgo.smartcraft.item.custom.GorraSleepoItem::new);
    public static final RegistryObject<Item> HUESO_SLEEPO = ITEMS.register("hueso_sleepo", () -> new Item(new Item.Properties().stacksTo(16)));

    /** The keys of the Prison's jailers, one for each of its locks ({@link net.smartgo.smartcraft.dimension.SmartPrison}). */
    public static final RegistryObject<Item> YARD_KEY = ITEMS.register("yard_key", ModItems::prisonKey);
    public static final RegistryObject<Item> PIT_KEY = ITEMS.register("pit_key", ModItems::prisonKey);
    public static final RegistryObject<Item> ISOLATION_KEY = ITEMS.register("isolation_key", ModItems::prisonKey);
    /** The samples of the Laboratories, for the synthesizer ({@link net.smartgo.smartcraft.dimension.SmartLabs}). */
    public static final RegistryObject<Item> GOCUM_SAMPLE = ITEMS.register("gocum_sample", ModItems::prisonKey);
    public static final RegistryObject<Item> GAS_SAMPLE = ITEMS.register("gas_sample", ModItems::prisonKey);
    public static final RegistryObject<Item> MUTANT_SAMPLE = ITEMS.register("mutant_sample", ModItems::prisonKey);
    private static Item prisonKey() { return new Item(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)); }

    /** Darkgonita tools: {@link net.smartgo.smartcraft.item.custom.SmartWeapons}. */
    public static final RegistryObject<Item> DARKGONITA_SWORD = ITEMS.register("darkgonita_sword", () -> SmartWeapons.sword(SmartWeapons.DARKGONITA));
    public static final RegistryObject<Item> DARKGONITA_PICKAXE = ITEMS.register("darkgonita_pickaxe", () -> SmartWeapons.pickaxe(SmartWeapons.DARKGONITA));
    public static final RegistryObject<Item> DARKGONITA_AXE = ITEMS.register("darkgonita_axe", () -> SmartWeapons.axe(SmartWeapons.DARKGONITA));
    public static final RegistryObject<Item> DARKGONITA_SHOVEL = ITEMS.register("darkgonita_shovel", () -> SmartWeapons.shovel(SmartWeapons.DARKGONITA));
    public static final RegistryObject<Item> DARKGONITA_HOE = ITEMS.register("darkgonita_hoe", () -> SmartWeapons.hoe(SmartWeapons.DARKGONITA));
    /** Aweonanium tools: {@link net.smartgo.smartcraft.item.custom.SmartWeapons}. */
    public static final RegistryObject<Item> AWEONANIUM_SWORD = ITEMS.register("aweonanium_sword", () -> SmartWeapons.sword(SmartWeapons.AWEONANIUM));
    public static final RegistryObject<Item> AWEONANIUM_PICKAXE = ITEMS.register("aweonanium_pickaxe", () -> SmartWeapons.pickaxe(SmartWeapons.AWEONANIUM));
    public static final RegistryObject<Item> AWEONANIUM_AXE = ITEMS.register("aweonanium_axe", () -> SmartWeapons.axe(SmartWeapons.AWEONANIUM));
    public static final RegistryObject<Item> AWEONANIUM_SHOVEL = ITEMS.register("aweonanium_shovel", () -> SmartWeapons.shovel(SmartWeapons.AWEONANIUM));
    public static final RegistryObject<Item> AWEONANIUM_HOE = ITEMS.register("aweonanium_hoe", () -> SmartWeapons.hoe(SmartWeapons.AWEONANIUM));
    public static final RegistryObject<Item> SMARTSWORD = ITEMS.register("smartsword", SmartWeapons::smartsword);

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}

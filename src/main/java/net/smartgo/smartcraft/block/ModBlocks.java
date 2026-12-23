package net.smartgo.smartcraft.block;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.custom.RotateBlock;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;
import net.smartgo.smartcraft.block.custom.SmartPortalBlock;
import net.smartgo.smartcraft.item.ModItems;

import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SmartCraft.MOD_ID);
    public static final RegistryObject<LiquidBlock> SMART_WATER = BLOCKS.register("smart_water",
            () -> new LiquidBlock(net.smartgo.smartcraft.fluid.ModFluids.SMART_WATER,
                    BlockBehaviour.Properties.copy(Blocks.WATER)
                            .lightLevel(state -> net.smartgo.smartcraft.fluid.ModFluids.waterLightLevel()).noLootTable()));
    public static final RegistryObject<LiquidBlock> DARKGOCUM = BLOCKS.register("darkgocum",
            () -> new LiquidBlock(net.smartgo.smartcraft.fluid.ModFluids.DARKGOCUM,
                    BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));

    public static final RegistryObject<Block> DARKGO = registerBlock("darkgo", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> GLINK_SMART = registerBlock("glink_smart", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> MR_SMART = registerBlock("mr_smart", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART = registerBlock("smart", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTDEL_CALAMAR = registerBlock("smartdel_calamar", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTGHOST = registerBlock("smartghost", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTGO = registerBlock("smartgo", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTLINKED = registerBlock("smartlinked", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTROX = registerBlock("smartrox", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTSMILE = registerBlock("smartsmile", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTTLER = registerBlock("smarttler", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTY = registerBlock("smarty", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_18WN = registerBlock("smart_18wn", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_2807 = registerBlock("smart_2807", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_CASTILLO = registerBlock("smart_castillo", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_CD = registerBlock("smart_cd", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_CPSITO = registerBlock("smart_cpsito", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_DEL_OXXO = registerBlock("smart_del_oxxo", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_ELPEPE = registerBlock("smart_elpepe", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_FALOPA = registerBlock("smart_falopa", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_FIXION = registerBlock("smart_fixion", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_FLOYD = registerBlock("smart_floyd", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_KEK = registerBlock("smart_kek", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_MASTER_7PRO = registerBlock("smart_master_7pro", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_MIZUNO = registerBlock("smart_mizuno", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_MOMARDOPAPU = registerBlock("smart_momardopapu", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_NAVIDAD = registerBlock("smart_navidad", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_NONSITO = registerBlock("smart_nonsito", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_SANS = registerBlock("smart_sans", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_SUPER_IDOL = registerBlock("smart_super_idol", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_ZAD = registerBlock("smart_zad", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_ZAMN = registerBlock("smart_zamn", () -> new RotateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));

    public static final RegistryObject<Block> SMARTIZADOR = registerBlock("smartizador",
            () -> new SmartizadorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).noOcclusion()
                    .lightLevel(state -> state.getValue(SmartizadorBlock.RITUAL) ? 15 : 0)));

    public static final RegistryObject<Block> SMARTGORITA_ORE = registerBlock("smartgorita_ore",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_ORE)));
    public static final RegistryObject<Block> AWEONANIUM_ORE = registerBlock("aweonanium_ore",
            () -> new DropExperienceBlock(BlockBehaviour.Properties.copy(Blocks.DEEPSLATE_DIAMOND_ORE),
                    net.minecraft.util.valueproviders.UniformInt.of(3, 7)));
    public static final RegistryObject<Block> AWEONANIUM_BLOCK = registerBlock("aweonanium_block",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.DIAMOND_BLOCK)));
    public static final RegistryObject<Block> DARKGONITA_ORE = registerBlock("darkgonita_ore",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.DEEPSLATE_IRON_ORE)));
    public static final RegistryObject<Block> DARKGONITA_BLOCK = registerBlock("darkgonita_block",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMARTGORITA_BLOCK = registerBlock("smartgorita_block",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> SMART_PORTAL = BLOCKS.register("smart_portal",
            () -> new SmartPortalBlock(BlockBehaviour.Properties.copy(Blocks.NETHER_PORTAL)
                    .strength(-1.0F, 3600000.0F).lightLevel(state -> 11).noLootTable()));
    public static final RegistryObject<Block> SMART_STONE = registerBlock("smart_stone",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.BLACKSTONE).strength(2.2F, 6)));
    public static final RegistryObject<Block> SMART_FRACTURED_SOIL = registerBlock("smart_fractured_soil",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.BLACKSTONE).strength(1.8F, 6)));
    public static final RegistryObject<Block> SMART_FLOATING_STONE = registerBlock("smart_floating_stone",
            () -> new net.smartgo.smartcraft.block.custom.SmartReliefBlock(BlockBehaviour.Properties.copy(Blocks.BLACKSTONE).strength(2.2F, 6)));
    public static final RegistryObject<Block> SMART_FLOATING_STONE_SLAB = registerBlock("smart_floating_stone_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.BLACKSTONE_SLAB).strength(2.2F, 6)));
    public static final RegistryObject<Block> SMART_ANCIENT_PAVEMENT = registerBlock("smart_ancient_pavement",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE).strength(2.0F, 6)));
    public static final RegistryObject<Block> SMART_BROKEN_PAVEMENT = registerBlock("smart_broken_pavement",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS).strength(1.6F, 6)));
    public static final RegistryObject<Block> SMART_RUINED_METAL = registerBlock("smart_ruined_metal",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).strength(1.8F, 6)));
    public static final RegistryObject<Block> SMART_ANCIENT_BRICKS = registerBlock("smart_ancient_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)));
    public static final RegistryObject<Block> SMART_ANCIENT_STAIRS = registerBlock("smart_ancient_stairs",
            () -> new net.minecraft.world.level.block.StairBlock(() -> SMART_ANCIENT_BRICKS.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS)));
    public static final RegistryObject<Block> SMART_ANCIENT_SLAB = registerBlock("smart_ancient_slab",
            () -> new net.minecraft.world.level.block.SlabBlock(BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB)));
    public static final RegistryObject<Block> SMART_ANCIENT_WALL = registerBlock("smart_ancient_wall",
            () -> new net.minecraft.world.level.block.WallBlock(BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE_BRICK_WALL)));
    public static final RegistryObject<Block> SMART_RUNE_BRICKS = registerBlock("smart_rune_bricks",
            () -> new net.smartgo.smartcraft.block.custom.SmartReliefBlock(BlockBehaviour.Properties.copy(Blocks.CHISELED_POLISHED_BLACKSTONE).lightLevel(state -> 9)));
    public static final RegistryObject<Block> SMART_POLISHED_STONE = registerBlock("smart_polished_stone",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE)));
    public static final RegistryObject<Block> SMART_POLISHED_STONE_STAIRS = registerBlock("smart_polished_stone_stairs",
            () -> new StairBlock(() -> SMART_POLISHED_STONE.get().defaultBlockState(),
                    BlockBehaviour.Properties.copy(SMART_POLISHED_STONE.get())));
    public static final RegistryObject<Block> SMART_POLISHED_STONE_SLAB = registerBlock("smart_polished_stone_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(SMART_POLISHED_STONE.get())));
    public static final RegistryObject<Block> SMART_CRIMSON_SPROUTS = registerBlock("smart_crimson_sprouts",
            net.smartgo.smartcraft.block.custom.SmartCrimsonSproutsBlock::new);
    public static final RegistryObject<Block> SMART_CRIMSON_MOSS = registerBlock("smart_crimson_moss",
            net.smartgo.smartcraft.block.custom.SmartCrimsonMossBlock::new);
    public static final RegistryObject<Block> SMART_CRIMSON_VINES = registerBlock("smart_crimson_vines",
            net.smartgo.smartcraft.block.custom.SmartCrimsonVinesBlock::new);
    /** Piso 4 traps: flat silk that catches whoever steps on it, and the floor stone that burns them. */
    public static final RegistryObject<Block> SAPOFUERTE_SNARE = registerBlock("sapofuerte_snare",
            () -> new net.smartgo.smartcraft.block.custom.SapofuerteSnareBlock(BlockBehaviour.Properties.copy(Blocks.COBWEB).noCollission().noOcclusion().strength(0.3F).noLootTable()));
    public static final RegistryObject<Block> SAPOFUERTE_EMBER = registerBlock("sapofuerte_ember",
            () -> new net.smartgo.smartcraft.block.custom.SapofuerteEmberBlock(BlockBehaviour.Properties.copy(Blocks.POLISHED_BLACKSTONE).noLootTable()));
    public static final RegistryObject<Block> SMART_ASH = registerBlock("smart_ash",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.SOUL_SOIL).strength(0.8F).speedFactor(0.92F)));
    public static final RegistryObject<Block> SMART_CRUST = registerBlock("smart_crust",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.CRIMSON_NYLIUM).lightLevel(state -> 2)));
    public static final RegistryObject<Block> SMART_FRACTURED_STONE = registerBlock("smart_fractured_stone",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.DEEPSLATE).lightLevel(state -> 7)));
    public static final RegistryObject<Block> SMART_RESONATOR = registerBlock("smart_resonator",
            () -> new net.smartgo.smartcraft.block.custom.SmartReliefBlock(BlockBehaviour.Properties.copy(Blocks.REDSTONE_BLOCK).lightLevel(state -> 15)));
    // Ambient light 10 is what it casts around; the water inside is drawn full-bright by its model regardless.
    public static final RegistryObject<Block> SMART_PIPE = registerBlock("smart_pipe",
            () -> new net.smartgo.smartcraft.block.custom.SmartPipeBlock(BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK).strength(2.5F, 6.0F)
                    .sound(net.minecraft.world.level.block.SoundType.DEEPSLATE_BRICKS).requiresCorrectToolForDrops()
                    .noOcclusion().lightLevel(state -> 10)
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));
    /** A redstone lamp of the Smart masonry; the plant of Sector II is full of them, dark until its valves are opened. */
    public static final RegistryObject<Block> SMART_LAMP = registerBlock("smart_lamp",
            () -> new net.minecraft.world.level.block.RedstoneLampBlock(BlockBehaviour.Properties.copy(Blocks.DEEPSLATE_BRICKS)
                    .lightLevel(state -> state.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT) ? 15 : 0)));
    public static final RegistryObject<Block> SMART_VALVE = registerBlock("smart_valve",
            () -> new net.smartgo.smartcraft.block.custom.SmartValveBlock(BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED).strength(-1, 3600000).noLootTable().noOcclusion()
                    .sound(net.minecraft.world.level.block.SoundType.METAL).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartValveBlock.OPEN) ? 12 : 4)));
    /** The Prison (Sector III): bars, cell doors, and the sealed grates and locks that no tool can break. */
    public static final RegistryObject<Block> SMART_BARS = registerBlock("smart_bars", () -> new net.smartgo.smartcraft.block.custom.SmartBarsBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BARS)));
    public static final RegistryObject<Block> SMART_CELL_DOOR = registerBlock("smart_cell_door", () -> new net.smartgo.smartcraft.block.custom.SmartCellDoorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_DOOR)));
    public static final RegistryObject<Block> SMART_SEALED_BARS = registerBlock("smart_sealed_bars", () -> new net.smartgo.smartcraft.block.custom.SmartBarsBlock(sealed().noOcclusion()));
    public static final RegistryObject<Block> SMART_SEALED_METAL = registerBlock("smart_sealed_metal", () -> new Block(sealed()));
    public static final RegistryObject<Block> SMART_LOCK = registerBlock("smart_lock", () -> new net.smartgo.smartcraft.block.custom.SmartLockBlock(sealed()));
    /** The Laboratories (Sector IV): the racks of the three samples and the machine that takes them. */
    public static final RegistryObject<Block> SMART_SAMPLE_RACK = registerBlock("smart_sample_rack", () -> new net.smartgo.smartcraft.block.custom.SmartSampleBlock(sealed().noOcclusion().lightLevel(state -> 12)));
    public static final RegistryObject<Block> SMART_SYNTHESIZER = registerBlock("smart_synthesizer", () -> new net.smartgo.smartcraft.block.custom.SmartSynthesizerBlock(sealed().noOcclusion()
            .lightLevel(state -> 6 + 3 * state.getValue(net.smartgo.smartcraft.block.custom.SmartSynthesizerBlock.FILLED))));
    /** The Guardian Factory (Sector V): the breakers of its three lines and the belts. */
    public static final RegistryObject<Block> SMART_BREAKER = registerBlock("smart_breaker", () -> new net.smartgo.smartcraft.block.custom.SmartBreakerBlock(sealed().noOcclusion().lightLevel(state -> 9)));
    public static final RegistryObject<Block> SMART_CONVEYOR = registerBlock("smart_conveyor", () -> new net.smartgo.smartcraft.block.custom.SmartConveyorBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
            .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK)));
    /** The Fractured Containment (Sector VI): its four anchors, and what they hold back. */
    public static final RegistryObject<Block> SMART_ANCHOR = registerBlock("smart_anchor", () -> new net.smartgo.smartcraft.block.custom.SmartAnchorBlock(sealed().noOcclusion()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartAnchorBlock.LIT) ? 14 : 5)));
    public static final RegistryObject<Block> SMART_RIFT = registerBlock("smart_rift", () -> new net.smartgo.smartcraft.block.custom.SmartRiftBlock(sealed().noOcclusion().noCollission()
            .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE).sound(net.minecraft.world.level.block.SoundType.AMETHYST).lightLevel(state -> 11)));
    /** The Archive of the Offline (Sector VII): its shelves (the sealed and the secret ones are the maze's), its tomes and its stars. */
    public static final RegistryObject<Block> SMART_ARCHIVE_SHELF = registerBlock("smart_archive_shelf", () -> new Block(BlockBehaviour.Properties.copy(Blocks.BOOKSHELF).mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE)));
    public static final RegistryObject<Block> SMART_SEALED_SHELF = registerBlock("smart_sealed_shelf", () -> new Block(sealed().mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE).sound(net.minecraft.world.level.block.SoundType.WOOD).lightLevel(state -> 0)));
    public static final RegistryObject<Block> SMART_SECRET_SHELF = registerBlock("smart_secret_shelf", () -> new net.smartgo.smartcraft.block.custom.SmartSecretShelfBlock(sealed().noOcclusion()
            .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE).sound(net.minecraft.world.level.block.SoundType.WOOD).lightLevel(state -> 3)));
    public static final RegistryObject<Block> SMART_TOME = registerBlock("smart_tome", () -> new net.smartgo.smartcraft.block.custom.SmartTomeBlock(sealed().noOcclusion()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartTomeBlock.OPEN) ? 13 : 5)));
    public static final RegistryObject<Block> SMART_STAR = registerBlock("smart_star", () -> new net.smartgo.smartcraft.block.custom.SmartStarBlock(sealed().noOcclusion().sound(net.minecraft.world.level.block.SoundType.AMETHYST)
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartStarBlock.LIT) ? 14 : 4)));
    /** The Command Centre (Sector VIII): its terminals, the dials of its code, the relays of its board and the console's seven sockets. */
    public static final RegistryObject<Block> SMART_TERMINAL = registerBlock("smart_terminal", () -> new net.smartgo.smartcraft.block.custom.SmartTerminalBlock(sealed().noOcclusion()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartTerminalBlock.LIT) ? 13 : 7)));
    public static final RegistryObject<Block> SMART_DIAL = registerBlock("smart_dial", () -> new net.smartgo.smartcraft.block.custom.SmartDialBlock(sealed().lightLevel(state -> 9)));
    public static final RegistryObject<Block> SMART_RELAY = registerBlock("smart_relay", () -> new net.smartgo.smartcraft.block.custom.SmartRelayBlock(sealed()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartRelayBlock.LIT) ? 14 : 2)));
    public static final RegistryObject<Block> SMART_SOCKET = registerBlock("smart_socket", () -> new net.smartgo.smartcraft.block.custom.SmartSocketBlock(sealed().noOcclusion()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartSocketBlock.LIT) ? 14 : 3)));
    /** The last launch, in the hangar (Sector I): the marks of its pressure gauge and the pieces of its board of wires. */
    public static final RegistryObject<Block> SMART_GAUGE = registerBlock("smart_gauge", () -> new net.smartgo.smartcraft.block.custom.SmartGaugeBlock(sealed()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartGaugeBlock.LIT) ? 14 : 3)));
    public static final RegistryObject<Block> SMART_WIRE = registerBlock("smart_wire", () -> new net.smartgo.smartcraft.block.custom.SmartWireBlock(sealed()
            .lightLevel(state -> state.getValue(net.smartgo.smartcraft.block.custom.SmartWireBlock.LIT) ? 12 : 4)));
    /** The great window of the bridge: nearly nothing to be seen but what is behind. */
    public static final RegistryObject<Block> SMART_CLEAR_GLASS = registerBlock("smart_clear_glass", () -> new net.minecraft.world.level.block.GlassBlock(sealed().noOcclusion().lightLevel(state -> 0)
            .sound(net.minecraft.world.level.block.SoundType.GLASS).isViewBlocking((state, level, pos) -> false).isSuffocating((state, level, pos) -> false)));
    private static BlockBehaviour.Properties sealed() {
        return BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED).strength(-1, 3600000).noLootTable()
                .sound(net.minecraft.world.level.block.SoundType.METAL).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).lightLevel(state -> 5);
    }
    public static final RegistryObject<Block> SMART_ENERGY_EMITTER = registerBlock("smart_energy_emitter",
            () -> new net.smartgo.smartcraft.block.custom.SmartEnergyEmitterBlock(
                    BlockBehaviour.Properties.copy(Blocks.REDSTONE_BLOCK).lightLevel(state -> 12)));
    public static final RegistryObject<Block> SMART_PILLAR = registerBlock("smart_pillar",
            () -> new net.minecraft.world.level.block.RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.POLISHED_BASALT)));
    public static final RegistryObject<Block> SMART_CRYSTAL = registerBlock("smart_crystal",
            net.smartgo.smartcraft.block.custom.SmartCrystalBlock::new);
    public static final RegistryObject<Block> SMART_FRACTURED_CRYSTAL = registerBlock("smart_fractured_crystal",
            net.smartgo.smartcraft.block.custom.SmartCrystalBlock::new);

    public static final RegistryObject<Block> STRIPPED_SMART_CRIMSON_LOG = registerBlock("stripped_smart_crimson_log",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.STRIPPED_CRIMSON_STEM)));
    public static final RegistryObject<Block> STRIPPED_SMART_CRIMSON_WOOD = registerBlock("stripped_smart_crimson_wood",
            () -> new RotatedPillarBlock(BlockBehaviour.Properties.copy(Blocks.STRIPPED_CRIMSON_HYPHAE)));
    public static final RegistryObject<Block> SMART_CRIMSON_LOG = registerBlock("smart_crimson_log",
            () -> new net.smartgo.smartcraft.block.custom.SmartCrimsonLogBlock(STRIPPED_SMART_CRIMSON_LOG));
    public static final RegistryObject<Block> SMART_CRIMSON_WOOD = registerBlock("smart_crimson_wood",
            () -> new net.smartgo.smartcraft.block.custom.SmartCrimsonLogBlock(STRIPPED_SMART_CRIMSON_WOOD));
    public static final RegistryObject<Block> SMART_CRIMSON_PLANKS = registerBlock("smart_crimson_planks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.CRIMSON_PLANKS)));
    public static final RegistryObject<Block> SMART_CRIMSON_LEAVES = registerBlock("smart_crimson_leaves",
            () -> new LeavesBlock(BlockBehaviour.Properties.copy(Blocks.OAK_LEAVES)));
    public static final RegistryObject<Block> SMART_CRIMSON_SAPLING = registerBlock("smart_crimson_sapling",
            net.smartgo.smartcraft.block.custom.SmartCrimsonSaplingBlock::new);
    public static final RegistryObject<Block> SMART_CRIMSON_STAIRS = registerBlock("smart_crimson_stairs",
            () -> new StairBlock(() -> SMART_CRIMSON_PLANKS.get().defaultBlockState(), BlockBehaviour.Properties.copy(Blocks.CRIMSON_STAIRS)));
    public static final RegistryObject<Block> SMART_CRIMSON_SLAB = registerBlock("smart_crimson_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_SLAB)));
    public static final RegistryObject<Block> SMART_CRIMSON_FENCE = registerBlock("smart_crimson_fence",
            () -> new FenceBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_FENCE)));
    public static final RegistryObject<Block> SMART_CRIMSON_FENCE_GATE = registerBlock("smart_crimson_fence_gate",
            () -> new FenceGateBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_FENCE_GATE), WoodType.CRIMSON));
    public static final RegistryObject<Block> SMART_CRIMSON_DOOR = registerBlock("smart_crimson_door",
            () -> new DoorBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_DOOR), BlockSetType.CRIMSON));
    public static final RegistryObject<Block> SMART_CRIMSON_TRAPDOOR = registerBlock("smart_crimson_trapdoor",
            () -> new TrapDoorBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_TRAPDOOR), BlockSetType.CRIMSON));
    public static final RegistryObject<Block> SMART_CRIMSON_BUTTON = registerBlock("smart_crimson_button",
            () -> new ButtonBlock(BlockBehaviour.Properties.copy(Blocks.CRIMSON_BUTTON), BlockSetType.CRIMSON, 30, true));
    public static final RegistryObject<Block> SMART_CRIMSON_PRESSURE_PLATE = registerBlock("smart_crimson_pressure_plate",
            () -> new PressurePlateBlock(PressurePlateBlock.Sensitivity.EVERYTHING,
                    BlockBehaviour.Properties.copy(Blocks.CRIMSON_PRESSURE_PLATE), BlockSetType.CRIMSON));

    static { SectorColour.register(ModBlocks::registerBlock); }

    private static <T extends Block> RegistryObject<T> registerBlock(String name, Supplier<T> block) {
        RegistryObject<T> registeredBlock = BLOCKS.register(name, block);
        ModItems.ITEMS.register(name, () -> new BlockItem(registeredBlock.get(), new Item.Properties()));
        return registeredBlock;
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
    }
}

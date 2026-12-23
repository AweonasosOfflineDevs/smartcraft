package net.smartgo.smartcraft.block;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.block.custom.SmartReliefBlock;

/**
 * The colour of each sector of the Smart Monument: the Smart masonry and its resonator repainted, to line the inside of
 * the rooms (outside, the whole ring stays dark). Their textures, models, drops and recipes come from
 * tools/sector-palettes.cjs.
 */
public enum SectorColour {
    /** Sector I, the hangar. */ AMBER,
    /** Sector II, the plant. */ TURQUOISE,
    /** Sector III, the prison. */ FROST,
    /** Sector IV, the laboratories. */ TOXIC,
    /** Sector V, the factory. */ EMBER,
    /** Sector VI, the containment. */ VIOLET,
    /** Sector VII, the archive. */ NIGHT,
    /** Sector VIII, the command centre. */ SCARLET;

    private RegistryObject<Block> stone, bricks, pavement, light;

    public Block stone() { return stone.get(); }
    public Block bricks() { return bricks.get(); }
    public Block pavement() { return pavement.get(); }
    public Block light() { return light.get(); }
    public List<Block> all() { return List.of(stone(), bricks(), pavement(), light()); }

    static void register(BiFunction<String, Supplier<Block>, RegistryObject<Block>> blocks) {
        for (SectorColour colour : values()) {
            String name = "smart_" + colour.name().toLowerCase(java.util.Locale.ROOT);
            colour.stone = blocks.apply(name + "_stone", () -> new Block(BlockBehaviour.Properties.copy(ModBlocks.SMART_POLISHED_STONE.get())));
            colour.bricks = blocks.apply(name + "_bricks", () -> new Block(BlockBehaviour.Properties.copy(ModBlocks.SMART_ANCIENT_BRICKS.get())));
            colour.pavement = blocks.apply(name + "_pavement", () -> new Block(BlockBehaviour.Properties.copy(ModBlocks.SMART_ANCIENT_PAVEMENT.get())));
            colour.light = blocks.apply(name + "_resonator", () -> new SmartReliefBlock(BlockBehaviour.Properties.copy(ModBlocks.SMART_RESONATOR.get())));
        }
    }
}

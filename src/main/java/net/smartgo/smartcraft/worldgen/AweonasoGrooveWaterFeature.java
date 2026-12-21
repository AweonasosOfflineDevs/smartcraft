package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

/** Replace the generator's default lava only where the actual biome is the Aweonaso Groove. */
public final class AweonasoGrooveWaterFeature extends Feature<NoneFeatureConfiguration> {
    public static final ResourceKey<Biome> GROOVE = ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "aweonaso_groove"));

    public AweonasoGrooveWaterFeature() { super(NoneFeatureConfiguration.CODEC); }

    public static BlockState waterFor(BlockState state) {
        return ModBlocks.SMART_WATER.get().defaultBlockState().setValue(LiquidBlock.LEVEL, state.getValue(LiquidBlock.LEVEL));
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        var chunk = level.getChunk(context.origin());
        var sections = chunk.getSections();
        boolean changed = false;
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            var section = sections[sectionIndex];
            if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.LAVA))) { continue; }
            int bottom = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
            for (int index = 0; index < 4096; index++) {
                int x = index & 15, z = index >> 4 & 15, y = index >> 8;
                var state = section.getBlockState(x, y, z);
                if (!state.is(Blocks.LAVA)) { continue; }
                BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + x, bottom + y, chunk.getPos().getMinBlockZ() + z);
                if (level.getBiome(pos).is(GROOVE)) {
                    level.setBlock(pos, waterFor(state), 2);
                    changed = true;
                }
            }
        }
        return changed;
    }
}

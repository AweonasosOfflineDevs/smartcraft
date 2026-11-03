package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;

/** Optional upper-island ponds whose narrow falls always reach a receiving lagoon. */
public final class SmartIslandPondsFeature extends Feature<NoneFeatureConfiguration> {
    public SmartIslandPondsFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        // Search actual ledges instead of hoping a few random positions hit a usable island edge.
        for (int x = minX + 1; x < minX + 15; x++) {
          for (int z = minZ + 1; z < minZ + 15; z++) {
            int y = SmartWaterfallFeature.terrainHeight(level, new BlockPos(x, 0, z));
            if (y < 90 || y > 180) { continue; }
            BlockPos edge = new BlockPos(x, y, z);
            var ground = level.getBlockState(edge);
            if (!ground.is(ModBlocks.SMART_CRUST.get()) && !ground.is(ModBlocks.SMART_STONE.get())
                    && !ground.is(ModBlocks.SMART_FRACTURED_STONE.get())) { continue; }
            if (!SmartFloatingIslands.isNaturalSurface(level.getSeed(), edge)) { continue; }
            // An air gap beneath the upper land distinguishes an island from an ordinary mountain.
            if (!level.isEmptyBlock(edge.below(16)) || !level.isEmptyBlock(edge.below(20))) { continue; }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos outlet = edge.relative(direction);
                int landing = SmartWaterfallFeature.terrainHeight(level, outlet) + 1;
                if (y - landing < 8 || y - landing > 143) { continue; }
                if (SmartWaterfallFeature.islandSpring(level, edge, direction, landing)) { return true; }
            }
          }
        }
        return false;
    }
}

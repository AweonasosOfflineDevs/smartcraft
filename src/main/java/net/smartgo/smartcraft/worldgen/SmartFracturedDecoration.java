package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;

/** Sparse, clustered crystals and low red growth; the rocky biome never receives forest trees. */
public final class SmartFracturedDecoration extends Feature<NoneFeatureConfiguration> {
    public SmartFracturedDecoration() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        boolean placed = SmartFracturedRuins.place(level, context.origin());
        for (int gx = Math.floorDiv(minX - 8, 32); gx <= Math.floorDiv(minX + 23, 32); gx++) {
            for (int gz = Math.floorDiv(minZ - 8, 32); gz <= Math.floorDiv(minZ + 23, 32); gz++) {
                RandomSource random = RandomSource.create(level.getSeed() ^ gx * 918273647L ^ gz * 347873132L ^ 0x4352595354L);
                if (random.nextFloat() > 0.28F) { continue; }
                int cx = gx * 32 + 16 + random.nextInt(13) - 6, cz = gz * 32 + 16 + random.nextInt(13) - 6;
                int count = 6 + random.nextInt(5);
                for (int i = 0; i < count; i++) {
                    int x = cx + random.nextInt(9) - 4, z = cz + random.nextInt(9) - 4;
                    int rockHeight = i < 2 ? 2 + random.nextInt(2) : random.nextInt(2);
                    if (x < minX || x >= minX + 16 || z < minZ || z >= minZ + 16) { continue; }
                    BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
                    if (!level.getBiome(pos).is(SmartFracturedTerrain.BIOME)
                            || !SmartFracturedTerrain.natural(level.getBlockState(pos.below()))
                            || !level.isEmptyBlock(pos) || !SmartWaterwaysFeature.crystalSiteAllowed(level, pos)) { continue; }
                    boolean clear = true;
                    for (int y = 0; y <= rockHeight; y++) { clear &= level.isEmptyBlock(pos.above(y)); }
                    if (!clear) { continue; }
                    var pedestal = level.getBlockState(pos.below()).is(ModBlocks.SMART_FLOATING_STONE.get())
                            ? ModBlocks.SMART_FLOATING_STONE.get() : ModBlocks.SMART_BROKEN_PAVEMENT.get();
                    for (int y = 0; y < rockHeight; y++) { level.setBlock(pos.above(y), pedestal.defaultBlockState(), 2); }
                    BlockPos tip = pos.above(rockHeight);
                    BlockState crystal = ModBlocks.SMART_CRYSTAL.get().defaultBlockState();
                    if (crystal.canSurvive(level, tip)) { level.setBlock(tip, crystal, 2); placed = true; }
                }
            }
        }
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                if (SmartFracturedTerrain.noise(level.getSeed() + 43, x, z, 23) < 0.1
                        || SmartFracturedTerrain.unit(level.getSeed() + 44, x, z) > 0.035) { continue; }
                BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
                var plant = ModBlocks.SMART_CRIMSON_SPROUTS.get().defaultBlockState();
                if (level.getBiome(pos).is(SmartFracturedTerrain.BIOME) && level.isEmptyBlock(pos) && plant.canSurvive(level, pos)) {
                    level.setBlock(pos, plant, 2); placed = true;
                }
            }
        }
        return placed;
    }
}

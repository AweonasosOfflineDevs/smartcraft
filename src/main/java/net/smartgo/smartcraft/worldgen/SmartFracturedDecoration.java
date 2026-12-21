package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.block.ModBlocks;

/** Dry mountain surfaces carry crystals, crimson sprouts and low luminous moss patches. */
public final class SmartFracturedDecoration extends Feature<NoneFeatureConfiguration> {
    public SmartFracturedDecoration() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int minX = context.origin().getX() & ~15, minZ = context.origin().getZ() & ~15;
        boolean placed = SmartFracturedRuins.place(level, context.origin());
        placed |= SmartFracturedBridges.place(level, context.origin());
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                if (!level.getBiome(new BlockPos(x, 64, z)).is(SmartFracturedTerrain.BIOME)) { continue; }
                BlockPos pos = drySurface(level, x, z);
                if (pos != null) { placed |= decorateSurface(level, pos, level.getSeed()); }
            }
        }
        return placed;
    }

    /** Read shaped ground directly: an island above it must not hide the mountain's surface. */
    public static BlockPos drySurface(WorldGenLevel level, int x, int z) {
        var ground = new BlockPos.MutableBlockPos();
        for (int y = Math.min(125, level.getMaxBuildHeight() - 2); y > SmartFracturedTerrain.DARKGOCUM_LEVEL; y--) {
            ground.set(x, y, z);
            var state = level.getBlockState(ground);
            if (state.isAir()) { continue; }
            if (!SmartFracturedTerrain.natural(state) || !state.isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) { return null; }
            return level.isEmptyBlock(ground.above()) ? ground.above() : null;
        }
        return null;
    }

    public static boolean decorateSurface(WorldGenLevel level, BlockPos pos, long seed) {
        // The saved entrance contains natural Smart stone too; never grow surface plants inside it.
        if (SmartDungeonGeneration.conflictsWithEntrance(level, java.util.List.of(pos))) { return false; }
        if(SmartFracturedRuins.containsPlanned(level,pos)||SmartDesolateVillages.containsPlanned(level,pos))return false;
        if (!level.isEmptyBlock(pos) || !SmartFracturedTerrain.natural(level.getBlockState(pos.below()))
                || !level.getFluidState(pos.below()).isEmpty()) { return false; }
        double roll = SmartFracturedTerrain.unit(seed + 44, pos.getX(), pos.getZ());
        double patch = SmartFracturedTerrain.noise(seed + 43, pos.getX(), pos.getZ(), 13);
        BlockState growth;
        double crystalChance = patch > 0 ? 0.0384 : 0.0224;
        // Sparse crystals and sprouts leave most dry ground exposed between moss patches.
        if (roll < crystalChance) {
            growth = ModBlocks.SMART_FRACTURED_CRYSTAL.get().defaultBlockState();
        } else if (roll < crystalChance + 0.0288) {
            growth = ModBlocks.SMART_CRIMSON_SPROUTS.get().defaultBlockState();
        } else if (patch > -0.22 && roll < crystalChance + 0.0288 + 0.05376) {
            growth = ModBlocks.SMART_CRIMSON_MOSS.get().defaultBlockState();
        } else { return false; }
        if (!growth.canSurvive(level, pos)) { return false; }
        return level.setBlock(pos, growth, 2);
    }
}

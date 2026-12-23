package net.smartgo.smartcraft.worldgen;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.dimension.SmartMonumentGeneration;

/** Builds the sky ring as part of normal chunk generation, so every new chunk is complete on arrival. */
public final class SmartMonumentFeature extends Feature<NoneFeatureConfiguration> {
    public SmartMonumentFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        ChunkPos chunk = new ChunkPos(context.origin());
        var level = context.level();
        if (!SmartMonument.intersectsChunk(chunk.x, chunk.z)
                || !level.getLevel().dimension().equals(SmartDimensionTravel.SMART)) { return false; }
        boolean placed = false;
        for (var entry : SmartMonument.blueprint(chunk).entrySet()) {
            if (level.isOutsideBuildHeight(entry.getKey())) { continue; }
            level.setBlock(entry.getKey(), entry.getValue(), 2);
            SmartMonument.fill(level, entry.getKey(), entry.getValue());
            placed = true;
        }
        SmartMonumentGeneration.markFresh(level.getLevel(), chunk);
        return placed;
    }
}

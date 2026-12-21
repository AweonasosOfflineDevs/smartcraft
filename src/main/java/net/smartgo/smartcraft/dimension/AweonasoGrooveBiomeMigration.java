package net.smartgo.smartcraft.dimension;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.AweonasoGrooveWaterFeature;

/**
 * The forest biome was renamed from {@code smartcraft:smart_forest} to {@code smartcraft:aweonaso_groove} on 2026-12-20.
 * The old id stays registered (worldgen/biome/smart_forest.json, a copy that no generator uses) only so chunks saved
 * before the rename still load with their biome; this rewrites those biomes to the new one as each chunk loads (and
 * marks it to be saved), before it is sent to anyone. Data-only: no chunk requests, nothing else changes.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class AweonasoGrooveBiomeMigration {
    private AweonasoGrooveBiomeMigration() {}
    public static final ResourceKey<Biome> LEGACY = ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_forest"));

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return;
        migrate(level, event.getChunk());
    }

    /** Rewrites every legacy biome cell of {@code chunk}; returns whether anything changed. */
    public static boolean migrate(ServerLevel level, ChunkAccess chunk) {
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var groove = registry.getHolder(AweonasoGrooveWaterFeature.GROOVE).orElse(null);
        if (groove == null) return false;
        boolean changed = false;
        for (LevelChunkSection section : chunk.getSections()) {
            if (!section.getBiomes().maybeHas(h -> h.is(LEGACY))) continue;
            section.fillBiomesFromNoise((x, y, z, sampler) -> {
                Holder<Biome> old = section.getNoiseBiome(x & 3, y & 3, z & 3);
                return old.is(LEGACY) ? groove : old;
            }, null, 0, 0, 0);
            changed = true;
        }
        if (changed) chunk.setUnsaved(true);
        return changed;
    }
}

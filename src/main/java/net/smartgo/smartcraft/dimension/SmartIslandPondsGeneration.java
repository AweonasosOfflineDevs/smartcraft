package net.smartgo.smartcraft.dimension;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.worldgen.ModWorldFeatures;
import net.smartgo.smartcraft.worldgen.AweonasoGrooveWaterFeature;

/** Decorate complete natural islands once their neighboring chunks are already fully loaded. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartIslandPondsGeneration {
    private static final class Pending {
        final ConcurrentLinkedQueue<ChunkPos> queue = new ConcurrentLinkedQueue<>();
        final Set<Long> queued = ConcurrentHashMap.newKeySet();
    }
    private static final ConcurrentHashMap<ServerLevel, Pending> PENDING = new ConcurrentHashMap<>();
    private static final class Data extends SavedData {
        final Set<Long> attempted = new HashSet<>();
        static Data load(CompoundTag tag) {
            var data = new Data();
            for (long key : tag.getLongArray("Chunks")) { data.attempted.add(key); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("Chunks", attempted.stream().mapToLong(Long::longValue).toArray()); return tag;
        }
    }

    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        var pending = PENDING.computeIfAbsent(level, ignored -> new Pending());
        var loaded = event.getChunk().getPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var pos = new ChunkPos(loaded.x + x, loaded.z + z);
                if (pending.queued.add(pos.toLong())) { pending.queue.add(pos); }
            }
        }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 2 != 0) { return; }
        var pending = PENDING.get(level);
        if (pending == null) { return; }
        var data = level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_island_ponds_v1");
        for (int attempt = 0; attempt < 8; attempt++) {
            var pos = pending.queue.poll();
            if (pos == null) { return; }
            pending.queued.remove(pos.toLong());
            if (Math.floorMod(pos.x * 734287L + pos.z * 912931L + level.getSeed(), 4) != 0) { continue; }
            if (data.attempted.contains(pos.toLong())) { continue; }
            boolean ready = true;
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    ready &= level.getChunkSource().getChunkNow(pos.x + x, pos.z + z) != null;
                }
            }
            // A later neighboring load queues this location again; never request those chunks here.
            if (!ready) { continue; }
            if (!level.getBiome(pos.getMiddleBlockPosition(128)).is(AweonasoGrooveWaterFeature.GROOVE)) { continue; }
            if (hasUpperPond(level, pos)) { continue; }
            if (data.attempted.add(pos.toLong())) { data.setDirty(); }
            ModWorldFeatures.ISLAND_PONDS.get().place(
                    net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE,
                    level, level.getChunkSource().getGenerator(), RandomSource.create(level.getSeed() ^ pos.toLong()), pos.getWorldPosition());
            return; // At most one decoration attempt per tick slice.
        }
    }

    private static boolean hasUpperPond(ServerLevel level, ChunkPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        int sources = 0;
        for (int y = 90; y <= 180; y++) {
            var section = chunk.getSection(chunk.getSectionIndex(y));
            if (!section.maybeHas(state -> state.is(ModBlocks.SMART_WATER.get()))) { y = (y | 15); continue; }
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    var state = section.getBlockState(x, y & 15, z);
                    if (state.is(ModBlocks.SMART_WATER.get()) && state.getFluidState().isSource() && ++sources >= 8) { return true; }
                }
            }
        }
        return false;
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { PENDING.remove(level); }
    }
}

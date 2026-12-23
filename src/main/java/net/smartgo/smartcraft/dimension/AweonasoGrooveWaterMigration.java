package net.smartgo.smartcraft.dimension;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.AweonasoGrooveWaterFeature;

/** One-time, bounded conversion of existing Aweonaso Groove lava. No chunk requests inside load callbacks. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class AweonasoGrooveWaterMigration {
    private static final ConcurrentHashMap<ServerLevel, Work> PENDING = new ConcurrentHashMap<>();
    private static final class Work {
        final ConcurrentLinkedQueue<ChunkPos> queue = new ConcurrentLinkedQueue<>();
        final Set<Long> queued = ConcurrentHashMap.newKeySet();
        /** Looked through since the world was opened, with nothing to convert: not again when they load once more. */
        final Set<Long> clean = new HashSet<>();
        Job current;
    }
    private static final class Job {
        final ChunkPos pos;
        int section, cell;
        boolean modified;
        Job(ChunkPos pos) { this.pos = pos; }
    }
    private static final class Data extends SavedData {
        final Set<Long> done = new HashSet<>();
        static Data load(CompoundTag tag) {
            var data = new Data();
            for (long key : tag.getLongArray("Chunks")) { data.done.add(key); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("Chunks", done.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }

    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        var work = PENDING.computeIfAbsent(level, ignored -> new Work());
        var pos = event.getChunk().getPos();
        if (work.queued.add(pos.toLong())) { work.queue.add(pos); }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) { return; }
        var work = PENDING.get(level);
        if (work == null) { return; }
        var data = level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_forest_water_v10");
        long deadline = System.nanoTime() + 1_500_000L;
        int scanned = 0, changed = 0;
        while (scanned < 8192 && changed < 768 && System.nanoTime() < deadline) {
            if (work.current == null) {
                var pos = work.queue.poll();
                if (pos == null) { return; }
                if (data.done.contains(pos.toLong()) || work.clean.contains(pos.toLong())) { work.queued.remove(pos.toLong()); continue; }
                work.current = new Job(pos);
            }
            var job = work.current;
            var chunk = level.getChunkSource().getChunkNow(job.pos.x, job.pos.z);
            if (chunk == null) { work.queued.remove(job.pos.toLong()); work.current = null; continue; }
            if (job.section >= chunk.getSections().length) {
                if (!job.modified) { work.clean.add(job.pos.toLong()); }
                else if (data.done.add(job.pos.toLong())) { data.setDirty(); }
                work.queued.remove(job.pos.toLong()); work.current = null; continue;
            }
            var section = chunk.getSections()[job.section];
            if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.LAVA)
                    || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRYSTAL.get())
                    || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_WATER.get()))) {
                job.section++; job.cell = 0; continue;
            }
            int index = job.cell++, x = index & 15, z = index >> 4 & 15, y = index >> 8;
            var state = section.getBlockState(x, y, z);
            scanned++;
            if (state.is(Blocks.LAVA) || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRYSTAL.get())
                    || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_WATER.get())) {
                BlockPos pos = new BlockPos(job.pos.getMinBlockX() + x,
                        (chunk.getSectionYFromSectionIndex(job.section) << 4) + y, job.pos.getMinBlockZ() + z);
                if (state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_WATER.get())) {
                    level.getChunkSource().getLightEngine().checkBlock(pos);
                    job.modified = true;
                    changed++;
                } else if (state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRYSTAL.get())) {
                    // Recompute persisted lighting from older versions that emitted level 15.
                    level.getChunkSource().getLightEngine().checkBlock(pos);
                    job.modified = true;
                    changed++;
                    BlockPos support = pos.relative(state.getValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING).getOpposite());
                    if (level.getChunkSource().getChunkNow(support.getX() >> 4, support.getZ() >> 4) != null
                            && !state.canSurvive(level, pos)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                } else if (!net.smartgo.smartcraft.worldgen.SmartMonumentSectorFive.melts(pos) && level.getBiome(pos).is(AweonasoGrooveWaterFeature.GROOVE)) {
                    level.setBlock(pos, AweonasoGrooveWaterFeature.waterFor(state), 2);
                    job.modified = true;
                    changed++;
                }
            }
            if (job.cell >= 4096) { job.section++; job.cell = 0; }
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { PENDING.remove(level); }
    }
}

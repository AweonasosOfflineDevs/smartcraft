package net.smartgo.smartcraft.dimension;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/** Retrofit only loaded chunks, once each; never force-load the landmark's entire area. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartMonumentGeneration {
    private static final java.util.Map<ServerLevel, java.util.Queue<ChunkPos>> pending = new java.util.concurrent.ConcurrentHashMap<>();
    public static final class Data extends SavedData {
        private final Set<Long> generated = new HashSet<>();
        private final Set<Long> legacy = new HashSet<>();
        public static Data load(CompoundTag tag) {
            Data data = new Data();
            for (long key : tag.getLongArray("Chunks")) {
                if (tag.getInt("Version") >= 2) { data.generated.add(key); } else { data.legacy.add(key); }
            }
            for (long key : tag.getLongArray("Legacy")) { data.legacy.add(key); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("Chunks", generated.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Legacy", legacy.stream().mapToLong(Long::longValue).toArray());
            tag.putInt("Version", 2);
            return tag;
        }
    }
    public static boolean generateChunk(ServerLevel level, ChunkPos chunk) {
        if (!level.dimension().equals(SmartDimensionTravel.SMART) || !SmartMonument.intersectsChunk(chunk.x, chunk.z)) { return false; }
        Data data = level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_monument");
        if (data.generated.contains(chunk.toLong())) { return false; }
        var plan = SmartMonument.blueprint(chunk);
        for (var entry : plan.entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() >> 4 != chunk.x || pos.getZ() >> 4 != chunk.z) { continue; }
            // Preserve containers a player might have built in older worlds.
            if (level.getBlockEntity(pos) == null) { level.setBlock(pos, entry.getValue(), 2); }
            if (!plan.containsKey(pos.above()) && !plan.containsKey(pos.above(2))) {
                for (int height = 1; height <= 2; height++) {
                    BlockPos headroom = pos.above(height);
                    var state = level.getBlockState(headroom);
                    if (state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_STONE.get())
                            || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_CRUST.get())
                            || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_ASH.get())
                            || state.is(net.smartgo.smartcraft.block.ModBlocks.SMART_FRACTURED_STONE.get())) {
                        level.setBlock(headroom, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        data.generated.add(chunk.toLong());
        data.setDirty();
        return true;
    }
    @SubscribeEvent public static void loaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)
                || !(event.getChunk() instanceof LevelChunk)) { return; }
        ChunkPos chunk = event.getChunk().getPos();
        if (!SmartMonument.intersectsChunk(chunk.x, chunk.z)
                && !net.smartgo.smartcraft.worldgen.LegacySmartMonument.intersectsChunk(chunk.x, chunk.z)) { return; }
        // execute() can run inline during ChunkMap's incomplete FULL future and deadlock
        // when generation reads the same chunk. A level tick always occurs after that load returns.
        pending.computeIfAbsent(level, ignored -> new java.util.concurrent.ConcurrentLinkedQueue<>()).add(chunk);
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) { return; }
        var queue = pending.get(level);
        if (queue == null) { return; }
        for (int i = 0; i < 1; i++) {
            ChunkPos chunk = queue.poll();
            if (chunk == null) { break; }
            if (level.hasChunkAt(chunk.getWorldPosition())) {
                Data data = level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_monument");
                if (data.legacy.remove(chunk.toLong())) {
                    for (var entry : net.smartgo.smartcraft.worldgen.LegacySmartMonument.blueprint().entrySet()) {
                        BlockPos pos = entry.getKey();
                        if (pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z && level.getBlockEntity(pos) == null
                                && level.getBlockState(pos).is(entry.getValue().getBlock())) {
                            level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                    data.setDirty();
                }
                generateChunk(level, chunk);
            }
        }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { pending.remove(level); }
    }
}

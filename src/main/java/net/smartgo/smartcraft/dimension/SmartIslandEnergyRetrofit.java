package net.smartgo.smartcraft.dimension;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;
import net.smartgo.smartcraft.worldgen.SmartFracturedIslands;
import net.smartgo.smartcraft.worldgen.SmartFracturedTerrain;

/** Upgrade recognized existing compact islands after their chunks are FULL; never force chunk generation. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartIslandEnergyRetrofit {
    private static final Map<ServerLevel, Pending> PENDING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final class Pending {
        final Queue<ChunkPos> queue = new ConcurrentLinkedQueue<>();
        final Set<Long> queued = ConcurrentHashMap.newKeySet();
    }
    @SubscribeEvent public static void load(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) { return; }
        var pending = PENDING.computeIfAbsent(level, ignored -> new Pending());
        var pos = event.getChunk().getPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                var neighbor = new ChunkPos(pos.x + x, pos.z + z);
                if (pending.queued.size() < 2048 && pending.queued.add(neighbor.toLong())) { pending.queue.add(neighbor); }
            }
        }
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) { return; }
        var pending = PENDING.get(level);
        if (pending == null) { return; }
        for (int i = 0; i < 2; i++) {
            var chunk = pending.queue.poll();
            if (chunk == null) { return; }
            pending.queued.remove(chunk.toLong());
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) { continue; }
            int cellX = Math.floorDiv(chunk.getMinBlockX(), SmartFracturedIslands.SPACING);
            int cellZ = Math.floorDiv(chunk.getMinBlockZ(), SmartFracturedIslands.SPACING);
            for (var island : SmartFracturedIslands.islands(level.getSeed(), cellX, cellZ)) {
                if (new ChunkPos(island.center()).equals(chunk)) { restore(level, island); }
            }
        }
    }
    public static boolean restore(ServerLevel level, SmartFracturedIslands.Island island) {
        BlockPos center = island.center();
        if (!level.dimension().equals(SmartDimensionTravel.SMART)
                || level.getChunkSource().getChunkNow(center.getX() >> 4, center.getZ() >> 4) == null
                || !level.getBiome(center).is(SmartFracturedTerrain.BIOME)) { return false; }
        var middle = SmartFracturedIslands.column(island, 0, 0);
        BlockPos emitter = center.above((island.ruins() ? 3 : middle.top()) + 1);
        var old = level.getBlockState(emitter);
        if (!old.isAir() && !old.is(ModBlocks.SMART_RESONATOR.get())) { return false; }
        // Verify the seeded crown and underside before touching a saved island or its decorations.
        for (int[] sample : new int[][] {{0, 0}, {-2, 0}, {2, 0}, {0, -2}, {0, 2}}) {
            var column = SmartFracturedIslands.column(island, sample[0], sample[1]);
            BlockPos top = center.offset(sample[0], column.top(), sample[1]);
            BlockPos bottom = center.offset(sample[0], column.bottom(), sample[1]);
            if (level.getChunkSource().getChunkNow(top.getX() >> 4, top.getZ() >> 4) == null
                    || !(SmartFracturedTerrain.isSurface(level.getBlockState(top)) || level.getBlockState(top).is(ModBlocks.SMART_FLOATING_STONE.get())
                        || SmartFracturedIslands.isUpperSurface(level.getBlockState(top)))
                    || !(SmartFracturedTerrain.natural(level.getBlockState(bottom))
                        || level.getBlockState(bottom).is(ModBlocks.SMART_FLOATING_STONE_SLAB.get()))) { return false; }
        }
        level.setBlock(emitter, ModBlocks.SMART_ENERGY_EMITTER.get().defaultBlockState(), 3);
        if (level.getBlockEntity(emitter) instanceof SmartEnergyEmitterBlockEntity controller) {
            controller.configure(island, false);
            level.sendBlockUpdated(emitter, controller.getBlockState(), controller.getBlockState(), 3);
            return true;
        }
        return false;
    }
}

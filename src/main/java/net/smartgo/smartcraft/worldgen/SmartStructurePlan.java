package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** Chunk index preserves blueprint order without scanning blocks in other chunks. */
public final class SmartStructurePlan {
    private final Map<Long, List<Map.Entry<BlockPos, BlockState>>> chunks;
    public SmartStructurePlan(Map<BlockPos, BlockState> blueprint) {
        var grouped = new HashMap<Long, List<Map.Entry<BlockPos, BlockState>>>();
        for (var entry : blueprint.entrySet()) {
            BlockPos pos = entry.getKey();
            grouped.computeIfAbsent(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), ignored -> new ArrayList<>())
                    .add(Map.entry(pos.immutable(), entry.getValue()));
        }
        grouped.replaceAll((key, entries) -> List.copyOf(entries));
        chunks = Map.copyOf(grouped);
    }
    public List<Map.Entry<BlockPos, BlockState>> slice(int chunkX, int chunkZ) {
        return chunks.getOrDefault(ChunkPos.asLong(chunkX, chunkZ), List.of());
    }
}

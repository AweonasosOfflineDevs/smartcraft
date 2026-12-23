package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 22 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector VIII, which was still two empty halls over a gap in the ring.
 */
public final class LegacySmartMonumentV22 {
    private LegacySmartMonumentV22() {}

    /** Whether the current layout differs from version 22 in this chunk: only Sector VIII. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 22); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 22) : Map.of();
    }
}

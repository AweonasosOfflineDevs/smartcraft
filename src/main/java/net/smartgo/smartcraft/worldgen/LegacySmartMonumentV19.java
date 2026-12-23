package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 19 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector V, which was still two empty halls.
 */
public final class LegacySmartMonumentV19 {
    private LegacySmartMonumentV19() {}

    /** Whether the current layout differs from version 19 in this chunk: only Sector V changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 19); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 19) : Map.of();
    }
}

package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 21 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector VII, which was still two empty halls, and for the first step of the stairs of sectors IV, V and VI, which was missing.
 */
public final class LegacySmartMonumentV21 {
    private LegacySmartMonumentV21() {}

    /** Whether the current layout differs from version 21 in this chunk: Sector VII, and the stairs of the three before it. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 21); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 21) : Map.of();
    }
}

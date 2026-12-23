package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 16 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector III, whose halls were still empty.
 */
public final class LegacySmartMonumentV16 {
    private LegacySmartMonumentV16() {}

    /** Whether the current layout differs from version 16 in this chunk: only Sector III and its gates changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 16); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 16) : Map.of();
    }
}

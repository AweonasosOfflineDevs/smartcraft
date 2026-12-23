package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 15 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector II, whose halls were still empty.
 */
public final class LegacySmartMonumentV15 {
    private LegacySmartMonumentV15() {}

    /** Whether the current layout differs from version 15 in this chunk: only Sector II and its gates changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 15); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 15) : Map.of();
    }
}

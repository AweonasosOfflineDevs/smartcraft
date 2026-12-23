package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 17 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for the first three sectors, whose rooms had no colour of their own yet.
 */
public final class LegacySmartMonumentV17 {
    private LegacySmartMonumentV17() {}

    /** Whether the current layout differs from version 17 in this chunk: only the first three sectors changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 17); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 17) : Map.of();
    }
}

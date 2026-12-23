package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 18 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector IV, which was still two empty halls.
 */
public final class LegacySmartMonumentV18 {
    private LegacySmartMonumentV18() {}

    /** Whether the current layout differs from version 18 in this chunk: only Sector IV changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 18); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 18) : Map.of();
    }
}

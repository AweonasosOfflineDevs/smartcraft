package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 20 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for Sector VI, which was still two empty halls.
 */
public final class LegacySmartMonumentV20 {
    private LegacySmartMonumentV20() {}

    /** Whether the current layout differs from version 20 in this chunk: only Sector VI changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 20); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 20) : Map.of();
    }
}

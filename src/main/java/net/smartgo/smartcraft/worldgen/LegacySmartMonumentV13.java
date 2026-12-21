package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 13 sky ring (kept only to recognise and remove its untouched blocks when upgrading worlds): the current
 * ring before Sector I, the Great Deployment Hangar, was built inside the band in version 14.
 */
public final class LegacySmartMonumentV13 {
    private LegacySmartMonumentV13() {}

    /** Whether the current layout differs from version 13 in this chunk: only the hangar sector changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 13); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 13) : Map.of();
    }
}

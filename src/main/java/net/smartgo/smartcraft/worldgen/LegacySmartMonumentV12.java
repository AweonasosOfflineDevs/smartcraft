package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 12 sky ring (kept only to recognise and remove its untouched blocks when upgrading worlds): the combat
 * arena with 48-wide towers on the bridges and the old broken spans. Version 13 widened the towers, moved them onto
 * the sector boundaries with bulkheads, and moved the broken spans off them.
 */
public final class LegacySmartMonumentV12 {
    private LegacySmartMonumentV12() {}

    /** Whether the current layout differs from version 12 in this chunk: only the towers and the broken spans changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 12); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 12) : Map.of();
    }
}

package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 23 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): the same as now
 * but for the hangar, which had no mission yet: its launch gate was open and there was no ship.
 */
public final class LegacySmartMonumentV23 {
    private LegacySmartMonumentV23() {}

    /** Whether the current layout differs from version 23 in this chunk: only Sector I. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 23); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 23) : Map.of();
    }
}

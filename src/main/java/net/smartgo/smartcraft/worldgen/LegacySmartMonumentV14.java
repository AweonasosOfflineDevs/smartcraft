package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 14 sky ring (kept only to recognise and replace its untouched blocks when upgrading worlds): Sector I with
 * rooms that followed the ring's tilt, and towers that were empty shafts with a ladder.
 */
public final class LegacySmartMonumentV14 {
    private LegacySmartMonumentV14() {}

    /** Whether the current layout differs from version 14 in this chunk: only the hangar sector and the towers changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 14); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 14) : Map.of();
    }
}

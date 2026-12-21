package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Version 11 sky ring (kept only to recognise and remove its untouched blocks when upgrading worlds): the same
 * ring as today with the old plain central platform, the first towers on the bridges and the old broken spans.
 */
public final class LegacySmartMonumentV11 {
    private LegacySmartMonumentV11() {}

    /** Whether the current layout differs from version 11 in this chunk: the platform, the towers and the broken spans changed. */
    public static boolean differs(ChunkPos chunk) { return SmartMonumentShape.differs(chunk, 11); }

    public static Map<BlockPos, BlockState> chunk(ChunkPos chunk) {
        return differs(chunk) ? SmartMonumentShape.chunk(chunk, 11) : Map.of();
    }
}

package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class SmartMonument {
    public static final BlockPos CENTER = new BlockPos(1280, 1536, -1792);
    public static final BlockPos CORE_MARKER = CENTER.below(264);
    public static final int RADIUS = 768;
    public static final int LOD_STEP = 4;
    public static final float CORE_HALF_SIZE = 144;
    public static final int CLOUD_BOTTOM = 880, CLOUD_DENSE_BOTTOM = 980, CLOUD_DENSE_TOP = 1120, CLOUD_TOP = 1240;
    public static Map<BlockPos, BlockState> blueprint() { return SmartMonumentShape.preview(); }
    public static Map<BlockPos, BlockState> blueprint(ChunkPos chunk) { return SmartMonumentShape.chunk(chunk); }
    public static boolean intersectsChunk(int x, int z) {
        int margin = RADIUS + 8;
        return x >= Math.floorDiv(CENTER.getX()-margin,16) && x <= Math.floorDiv(CENTER.getX()+margin,16)
                && z >= Math.floorDiv(CENTER.getZ()-margin,16) && z <= Math.floorDiv(CENTER.getZ()+margin,16);
    }
    public static float approachDetail(Vec3 camera) {
        return smooth((float)((camera.y-1000)/100));
    }
    public static float cloudStrength(Vec3 camera) {
        float enter=smooth((float)((camera.y-CLOUD_BOTTOM)/(CLOUD_DENSE_BOTTOM-CLOUD_BOTTOM)));
        float exit=smooth((float)((CLOUD_TOP-camera.y)/(CLOUD_TOP-CLOUD_DENSE_TOP)));
        return enter*exit;
    }
    private static float smooth(float value) {
        value=Math.max(0,Math.min(1,value)); return value*value*(3-2*value);
    }
}

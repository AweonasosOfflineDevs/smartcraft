package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class SmartMonument {
    /** Back at Y 1536 in version 11 (versions 7-10 stood 400 blocks lower, at Y 1136); the clouds moved with it. */
    public static final BlockPos CENTER = new BlockPos(1280, 1536, -1792);
    public static final BlockPos CORE_MARKER = CENTER.below(264);
    public static final int RADIUS = 768;
    /** Floating debris and tower crowns reach slightly beyond the outer face. */
    public static final int MARGIN = 56;
    public static final int LOD_STEP = 4;
    public static final float CORE_HALF_SIZE = 144;
    public static final int CLOUD_BOTTOM = 880, CLOUD_DENSE_BOTTOM = 980, CLOUD_DENSE_TOP = 1120, CLOUD_TOP = 1240;
    public static Map<BlockPos, BlockState> blueprint() { return SmartMonumentShape.preview(); }
    /** Frees the coarse plan (it is rebuilt on demand); call once the distant mesh is uploaded. */
    public static void releaseBlueprint() { SmartMonumentShape.releasePreview(); }
    public static Map<BlockPos, BlockState> blueprint(ChunkPos chunk) { return SmartMonumentShape.chunk(chunk); }
    /** Loot for a container the ring has just placed: supplies in the barrels, the good things in the chests. */
    public static void fill(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        if (state.is(net.minecraft.world.level.block.Blocks.CRIMSON_WALL_SIGN)) { SmartPrisonerSigns.write(level, pos); return; }
        boolean chest = state.is(net.minecraft.world.level.block.Blocks.CHEST);
        if (!chest && !state.is(net.minecraft.world.level.block.Blocks.BARREL)) { return; }
        if (!chest && Math.floorMod(pos.asLong() * 0x9E3779B97F4A7C15L >> 40, 5) > 1) { return; }   // most barrels are just furniture
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity container) {
            container.setLootTable(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.smartgo.smartcraft.SmartCraft.MOD_ID,
                    chest ? "chests/monumento_tesoro" : "chests/monumento_suministros"), pos.asLong() * 31 + 15);
        }
    }
    public static boolean intersectsChunk(int x, int z) {
        int margin = RADIUS + MARGIN;
        return x >= Math.floorDiv(CENTER.getX()-margin,16) && x <= Math.floorDiv(CENTER.getX()+margin,16)
                && z >= Math.floorDiv(CENTER.getZ()-margin,16) && z <= Math.floorDiv(CENTER.getZ()+margin,16);
    }
    public static float cloudStrength(Vec3 camera) {
        float enter=smooth((float)((camera.y-CLOUD_BOTTOM)/(CLOUD_DENSE_BOTTOM-CLOUD_BOTTOM)));
        float exit=smooth((float)((CLOUD_TOP-camera.y)/(CLOUD_TOP-CLOUD_DENSE_TOP)));
        return enter*exit;
    }
    /** 0 below the dense clouds, 1 above them: the ground haze gives way to clear air. */
    public static float highAltitude(Vec3 camera) {
        return smooth((float)((camera.y-CLOUD_DENSE_BOTTOM)/(CLOUD_DENSE_TOP-CLOUD_DENSE_BOTTOM)));
    }
    private static float smooth(float value) {
        value=Math.max(0,Math.min(1,value)); return value*value*(3-2*value);
    }
}

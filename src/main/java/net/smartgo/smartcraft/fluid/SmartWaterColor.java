package net.smartgo.smartcraft.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;

/** Shore-relative color, shared by the regular fluid material and its concentrated glow. */
public final class SmartWaterColor {
    public static final int EDGE = 0xFFFF3558, PINK = 0xFFFF9BBD, CORE = 0xFFFFF3FA;
    private static final int[][] RAYS = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
    private SmartWaterColor() {}

    public static boolean isWater(FluidState state) {
        return state.is(ModFluids.SMART_WATER.get()) || state.is(ModFluids.FLOWING_SMART_WATER.get());
    }

    public static int color(BlockAndTintGetter level, BlockPos pos) {
        FluidState own = level.getFluidState(pos);
        if (own.is(ModFluids.FLOWING_SMART_WATER.get())
                && own.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING)) { return 0xFFFFD8E8; }
        // Hidden interior fluid does not need a shoreline search.
        if (isWater(level.getFluidState(pos.above()))) { return CORE; }
        double nearest = 3;
        for (int[] ray : RAYS) {
            for (int step = 1; step <= 2; step++) {
                double distance = step * (ray[0] != 0 && ray[1] != 0 ? 1.414213562 : 1);
                if (distance >= nearest) { break; }
                BlockPos sample = pos.offset(ray[0] * step, 0, ray[1] * step);
                boolean wet = isWater(level.getFluidState(sample)) || isWater(level.getFluidState(sample.below()));
                if (!wet) { nearest = distance; break; }
            }
        }
        return gradient((float) nearest);
    }

    public static int gradient(float distance) {
        if (distance <= 1.5F) { return blend(EDGE, PINK, smooth((distance - 1) / 0.5F)); }
        return blend(PINK, CORE, smooth((distance - 1.5F) / 0.5F));
    }

    /** Shared world-corner samples prevent the glow from drawing a separate border on every block. */
    public static int corner(BlockAndTintGetter level, int x, int y, int z) {
        int red = 0, green = 0, blue = 0, count = 0;
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                BlockPos pos = new BlockPos(x + dx, y, z + dz);
                if (!isWater(level.getFluidState(pos))) { continue; }
                int color = color(level, pos);
                red += color >> 16 & 255; green += color >> 8 & 255; blue += color & 255; count++;
            }
        }
        return count == 0 ? EDGE : 0xFF000000 | red / count << 16 | green / count << 8 | blue / count;
    }

    private static float smooth(float value) {
        value = Mth.clamp(value, 0, 1);
        return value * value * value * (value * (value * 6 - 15) + 10);
    }
    private static int blend(int from, int to, float t) {
        int r = Math.round(Mth.lerp(t, (from >> 16 & 255), (to >> 16 & 255)));
        int g = Math.round(Mth.lerp(t, (from >> 8 & 255), (to >> 8 & 255)));
        int b = Math.round(Mth.lerp(t, (from & 255), (to & 255)));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}

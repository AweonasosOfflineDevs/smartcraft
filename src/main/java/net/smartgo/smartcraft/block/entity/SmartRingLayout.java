package net.smartgo.smartcraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Coordinates are floor-relative; negative Z is the front for every rotation. */
public final class SmartRingLayout {
    public static final int MIN_X = -6;
    public static final int MAX_X = 6;
    public static final int TOP = 11;
    private SmartRingLayout() {}

    public static BlockPos at(BlockPos origin, Direction facing, int x, int y, int z) {
        if (!facing.getAxis().isHorizontal()) { throw new IllegalArgumentException("Anillo Smart requires a horizontal direction"); }
        return origin.relative(facing.getClockWise(), x).above(y).relative(facing, -z);
    }

    public static BlockPos originFromMachine(BlockPos machine, Direction facing) {
        return machine.below().relative(facing.getOpposite(), 2);
    }

    public static BlockPos machinePosition(BlockPos origin, Direction facing) {
        return at(origin, facing, 0, 1, -2);
    }

    /** Wider film behind the stair cutouts; the front/back frame masks its edges. */
    public static boolean portalInterior(int x, int y) {
        int radius = switch (y) {
            case 1 -> 1;
            case 2, 3, 7 -> 3;
            case 4, 5, 6 -> 4;
            case 8 -> 2;
            default -> -1;
        };
        return radius >= 0 && Math.abs(x) <= radius;
    }
}

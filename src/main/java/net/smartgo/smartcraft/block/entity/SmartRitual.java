package net.smartgo.smartcraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;

public final class SmartRitual {
    public static final int HEAD_LIFT_END = 32;
    public static final int MACHINE_LIFT_END = 80;
    public static final int IMPLOSION_START = 440;
    public static final int DURATION = 480;
    public static final int[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    public static final TagKey<Block> HEADS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart_heads"));
    private SmartRitual() {}

    private static double lift(float ticks, int start, int end) {
        double progress = Math.max(0, Math.min(1, (ticks - start) / (double) (end - start)));
        return progress * progress * (3 - 2 * progress);
    }

    public static double headHeight(float ticks) {
        double lift = lift(ticks, 0, HEAD_LIFT_END);
        return -0.5 + 4 * lift + Math.sin(ticks * 0.12) * 0.10 * lift;
    }

    public static double machineHeight(float ticks) {
        double lift = lift(ticks, HEAD_LIFT_END, MACHINE_LIFT_END);
        return 0.5 + 3 * lift + Math.sin(ticks * 0.12) * 0.10 * lift;
    }

    public static double orbitAngle(float ticks) {
        double span = DURATION - MACHINE_LIFT_END;
        double elapsed = Math.max(0, Math.min(span, ticks - MACHINE_LIFT_END));
        double progress = elapsed / span;
        // Integral of an accelerating angular speed: 0.1 -> 1.9 radians/tick.
        return 0.1 * elapsed + 0.45 * span * Math.pow(progress, 4);
    }

    public static BlockPos corner(BlockPos machine, int index) {
        return machine.offset(CORNERS[index][0], -1, CORNERS[index][1]);
    }

    public static boolean validBase(Level level, BlockPos machine, boolean active) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockState state = level.getBlockState(machine.offset(x, -1, z));
                if (Math.abs(x) == 1 && Math.abs(z) == 1) {
                    if (active ? !state.isAir() : !state.is(HEADS)) { return false; }
                } else if (!state.is(ModBlocks.SMARTGORITA_BLOCK.get())) { return false; }
            }
        }
        return true;
    }

    public static boolean hasRoom(Level level, BlockPos machine, Direction facing) {
        return SmartRingStructure.canReplaceRitual(level, machine, facing);
    }

    public static void build(Level level, BlockPos machine, Direction facing, BlockState[] heads) {
        new SmartRingStructure(level).replaceRitual(machine, facing, heads);
    }
}

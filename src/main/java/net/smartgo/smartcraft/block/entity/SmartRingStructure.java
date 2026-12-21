package net.smartgo.smartcraft.block.entity;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.RotateBlock;
import net.smartgo.smartcraft.block.custom.SmartPortalBlock;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;

public final class SmartRingStructure {
    private final Level level;
    public SmartRingStructure(Level level) { this.level = level; }

    public static Map<BlockPos, BlockState> blueprint(BlockPos origin, Direction facing, BlockState[] heads) {
        return SmartRingTemplate.blueprint(origin, facing, heads);
    }

    private static boolean naturalGround(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK);
    }

    public static boolean canReplaceRitual(Level level, BlockPos machine, Direction facing) {
        BlockPos origin = SmartRingLayout.originFromMachine(machine, facing);
        for (var entry : blueprint(origin, facing, new BlockState[]{ModBlocks.SMART.get().defaultBlockState()}).entrySet()) {
            BlockPos pos = entry.getKey();
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) { return false; }
            // Unbreakable blocks (bedrock, end portal frames, barriers) are never replaced by a ritual.
            if (!entry.getValue().isAir() && !pos.equals(machine) && level.getBlockState(pos).getDestroySpeed(level, pos) < 0) { return false; }
        }
        return true;
    }

    /** Builds an inactive ring; the aperture stays empty until activate is called. */
    public void generate(BlockPos origin, Direction facing) {
        generate(origin, facing, new BlockState[]{ModBlocks.SMART.get().defaultBlockState()});
    }

    public void generate(BlockPos origin, Direction facing, BlockState[] heads) {
        blueprint(origin, facing, heads).forEach((pos, state) -> level.setBlock(pos, state, 3));
    }

    public boolean isIntact(BlockPos origin, Direction facing) {
        for (var entry : blueprint(origin, facing, new BlockState[]{ModBlocks.SMART.get().defaultBlockState()}).entrySet()) {
            BlockState expected = entry.getValue();
            if (!level.hasChunkAt(entry.getKey())) { return true; } // never force-load a neighbour chunk for a periodic check
            BlockState actual = level.getBlockState(entry.getKey());
            if (expected.isAir()) {
                if (entry.getKey().getY() == origin.getY() && actual.is(ModBlocks.SMART_CRUST.get())) { continue; }
                boolean central = (entry.getKey().getX() - origin.getX()) * facing.getStepX()
                        + (entry.getKey().getZ() - origin.getZ()) * facing.getStepZ() == 0;
                if (!actual.isAir() && !(central && actual.is(ModBlocks.SMART_PORTAL.get()))) { return false; }
            } else if (expected.is(SmartRitual.HEADS)) {
                if (!actual.is(SmartRitual.HEADS) || actual.getValue(RotateBlock.FACING) != facing) { return false; }
            } else if (!actual.is(expected.getBlock())) { return false; }
        }
        return true;
    }

    public boolean hasAllPortal(BlockPos origin, Direction facing) {
        for (int y = 1; y <= SmartRingLayout.TOP; y++) {
            for (int x = SmartRingLayout.MIN_X; x <= SmartRingLayout.MAX_X; x++) {
                if (SmartRingLayout.portalInterior(x, y)
                        && !level.hasChunkAt(SmartRingLayout.at(origin, facing, x, y, 0))) { return true; }
                if (SmartRingLayout.portalInterior(x, y)
                        && !level.getBlockState(SmartRingLayout.at(origin, facing, x, y, 0)).is(ModBlocks.SMART_PORTAL.get())) { return false; }
            }
        }
        return true;
    }

    public void deactivate(BlockPos origin, Direction facing) {
        for (int y = 1; y <= SmartRingLayout.TOP; y++) {
            for (int x = SmartRingLayout.MIN_X; x <= SmartRingLayout.MAX_X; x++) {
                BlockPos pos = SmartRingLayout.at(origin, facing, x, y, 0);
                if (!level.hasChunkAt(pos)) { continue; }
                if (SmartRingLayout.portalInterior(x, y) && level.getBlockState(pos).is(ModBlocks.SMART_PORTAL.get())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    public boolean activate(BlockPos origin, Direction facing) {
        if (!isIntact(origin, facing)) { return false; }
        BlockState portal = ModBlocks.SMART_PORTAL.get().defaultBlockState().setValue(SmartPortalBlock.AXIS,
                facing.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z);
        for (int y = 1; y <= SmartRingLayout.TOP; y++) {
            for (int x = SmartRingLayout.MIN_X; x <= SmartRingLayout.MAX_X; x++) {
                if (SmartRingLayout.portalInterior(x, y)) {
                    level.setBlock(SmartRingLayout.at(origin, facing, x, y, 0), portal, 3);
                }
            }
        }
        if (level.getBlockEntity(SmartRingLayout.machinePosition(origin, facing)) instanceof SmartizadorBlockEntity machine) {
            machine.markRingFormed();
        }
        return true;
    }

    public void replaceRitual(BlockPos machine, Direction facing, BlockState[] heads) {
        BlockPos origin = SmartRingLayout.originFromMachine(machine, facing);
        Map<BlockPos, BlockState> blocks = blueprint(origin, facing, heads);
        // Clear exactly the structure footprint, preserving the functional machine and its inventory.
        for (var entry : blocks.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!pos.equals(machine) && !level.getBlockState(pos).isAir()
                    && !level.getBlockState(pos).equals(entry.getValue())) {
                level.destroyBlock(pos, true);
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = machine.offset(x, -1, z);
                if (blocks.containsKey(pos)) { continue; }
                // Restore the bit of ritual floor outside the new platform with its subsoil.
                BlockState below = level.getBlockState(pos.below());
                BlockState ground = naturalGround(below) ? below : Blocks.AIR.defaultBlockState();
                if (ground.is(Blocks.DIRT)) { ground = Blocks.GRASS_BLOCK.defaultBlockState(); }
                level.setBlock(pos, ground, 3);
            }
        }
        generate(origin, facing, heads);
        contaminateGround(origin, facing, blocks);
        activate(origin, facing);
    }

    private void contaminateGround(BlockPos origin, Direction facing, Map<BlockPos, BlockState> structure) {
        var random = level.random;
        double phase = random.nextDouble() * Math.PI * 2;
        for (int x = -11; x <= 11; x++) {
            for (int z = -8; z <= 8; z++) {
                double angle = Math.atan2(z / 7.0, x / 10.0);
                double distance = Math.sqrt(x * x / 100.0 + z * z / 49.0);
                double edge = 0.88 + 0.13 * Math.sin(angle * 3 + phase)
                        + 0.09 * Math.sin(angle * 7 - phase);
                if (distance > edge || distance > 0.55 && random.nextFloat() < 0.22F) { continue; }
                BlockPos column = SmartRingLayout.at(origin, facing, x, 0, z);
                // Follow nearby slopes without painting buildings, the frame, or empty air.
                for (int dy = 2; dy >= -6; dy--) {
                    BlockPos surface = column.above(dy);
                    if (!level.isInWorldBounds(surface) || !level.hasChunkAt(surface)) { break; }
                    BlockState state = level.getBlockState(surface);
                    if (structure.containsKey(surface)) { continue; }
                    if (!naturalGround(state)) {
                        if (!state.isAir() && !state.canBeReplaced()) { break; }
                        continue;
                    }
                    int depth = 1 + random.nextInt(3);
                    for (int d = 0; d < depth; d++) {
                        BlockPos target = surface.below(d);
                        if (structure.containsKey(target) || !naturalGround(level.getBlockState(target))) { break; }
                        level.setBlock(target, ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
                    }
                    break;
                }
            }
        }
    }
}

package net.smartgo.smartcraft.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartEnergyEmitterBlockEntity;

/** Central-beam preview. Does not overwrite existing blocks. */
public final class SmartEnergyTestIsland {
    public static boolean generate(ServerLevel level, BlockPos center) {
        var island = new SmartFracturedIslands.Island(center, 12, 10, 1, 7, true, true, 0x50524556494557L);
        var plan = new java.util.LinkedHashMap<>(SmartFracturedIslands.blueprint(island));
        BlockPos emitter = center.above(4);
        plan.put(emitter, ModBlocks.SMART_ENERGY_EMITTER.get().defaultBlockState());
        for (var pos : plan.keySet()) {
            if (level.isOutsideBuildHeight(pos) || !level.isEmptyBlock(pos)) { return false; }
        }
        for (var entry : plan.entrySet()) { level.setBlock(entry.getKey(), entry.getValue(), 2); }
        if (level.getBlockEntity(emitter) instanceof SmartEnergyEmitterBlockEntity controller) {
            controller.configure(island, true);
            level.sendBlockUpdated(emitter, controller.getBlockState(), controller.getBlockState(), 3);
            return true;
        }
        throw new IllegalStateException("Energy preview island did not create its controller");
    }
}

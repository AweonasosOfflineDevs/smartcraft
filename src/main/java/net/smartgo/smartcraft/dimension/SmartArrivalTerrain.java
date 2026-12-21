package net.smartgo.smartcraft.dimension;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.entity.SmartRingLayout;
import net.smartgo.smartcraft.block.entity.SmartRingStructure;
import net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity;
import org.slf4j.Logger;

/** Persisted meteor-like excavation, bounded to the four chunks touching X=0,Z=0. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartArrivalTerrain {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_FINISH_ATTEMPTS = 3;
    private static final long FINISH_RETRY_COOLDOWN_TICKS = 40L;
    private record RetryState(int attempts, long nextTick) {}
    private static final Map<ServerLevel, RetryState> FINISH_RETRIES = new ConcurrentHashMap<>();
    public static int batchSize(SmartArrivalData data) {
        // Aim for roughly three seconds of excavation, with a cap for steep terrain.
        return Math.max(96, Math.min(768, (data.totalWork() + 59) / 60));
    }

    public static boolean begin(ServerLevel level, BlockPos origin, BlockPos previous) {
        var removals = new ArrayList<BlockPos>();
        var surfaces = new ArrayList<BlockPos>();
        int floor = origin.getY();
        for (int x = -16; x < 16; x++) {
            for (int z = -16; z < 16; z++) {
                double angle = Math.atan2(z, x), distance = Math.sqrt(x * x + z * z);
                double radius = 14 + Math.sin(angle * 3 + 0.7) + 0.5 * Math.sin(angle * 7);
                if (distance > radius) { continue; }
                level.getChunkAt(new BlockPos(x, floor, z));
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                double rim = Math.max(0, (distance - 7) / (radius - 7));
                int surfaceY = floor + (int) Math.round(rim * rim * Math.max(0, top - floor));
                if (top < floor && (Math.abs(x) > 6 || Math.abs(z) > 3)) { surfaceY = top; }
                BlockPos surface = new BlockPos(x, surfaceY, z);
                if (!level.getWorldBorder().isWithinBounds(surface)) { return false; }
                for (int y = surfaceY; y <= top; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (y > surfaceY && !level.isEmptyBlock(pos)) { removals.add(pos); }
                }
                surfaces.add(surface);
            }
        }
        // A meteor expands outwards; heights are interleaved rather than deleting whole columns.
        removals.sort(Comparator.comparingDouble(pos -> Math.sqrt(pos.getX() * pos.getX() + pos.getZ() * pos.getZ())
                + Math.abs(pos.getY() - floor) * 0.06));
        CompoundTag inventory = new CompoundTag();
        if (previous != null && level.getBlockEntity(SmartRingLayout.machinePosition(previous, Direction.NORTH)) instanceof SmartizadorBlockEntity machine) {
            inventory = machine.inventory.serializeNBT();
            for (int slot = 0; slot < machine.inventory.getSlots(); slot++) { machine.inventory.setStackInSlot(slot, net.minecraft.world.item.ItemStack.EMPTY); }
        }
        SmartArrivalData.get(level).begin(origin, removals.stream().mapToLong(BlockPos::asLong).toArray(),
                surfaces.stream().mapToLong(BlockPos::asLong).toArray(), inventory);
        return true;
    }

    /** A bounded batch per tick keeps both animation and server load predictable. */
    public static void advance(ServerLevel level) {
        var data = SmartArrivalData.get(level);
        if (!data.preparing()) { return; }
        int batch = batchSize(data);
        long started = System.nanoTime();
        for (int i = 0; i < batch; i++) {
            if (i > 0 && i % 64 == 0 && System.nanoTime() - started > 8_000_000L) { break; }
            BlockPos pos = data.nextBlock();
            if (pos == null) {
                RetryState retry = FINISH_RETRIES.get(level);
                if (retry != null && level.getGameTime() < retry.nextTick()) { return; }
                finish(level, data);
                return;
            }
            var state = level.getBlockState(pos);
            if (!state.isAir()) {
                // No item storm: excavated terrain becomes the crater rather than thousands of drops.
                if (i % Math.max(1, batch / 4) == 0) { level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state)); }
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
        data.setDirty();
    }

    private static void finish(ServerLevel level, SmartArrivalData data) {
        BlockPos origin = data.origin();
        // Seal only liquids beside the excavated basin; leave the surrounding rock profile intact.
        java.util.Map<Long, Integer> heights = new java.util.HashMap<>();
        for (long packed : data.surfaces()) {
            BlockPos pos = BlockPos.of(packed);
            heights.put(new BlockPos(pos.getX(), 0, pos.getZ()).asLong(), pos.getY());
        }
        for (long packed : data.surfaces()) {
            BlockPos surface = BlockPos.of(packed);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos neighbor = surface.relative(direction);
                int neighborFloor = heights.getOrDefault(new BlockPos(neighbor.getX(), 0, neighbor.getZ()).asLong(), level.getMaxBuildHeight());
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, neighbor.getX(), neighbor.getZ()) - 1;
                for (int y = surface.getY() + 1; y <= Math.min(neighborFloor, top); y++) {
                    BlockPos pos = new BlockPos(neighbor.getX(), y, neighbor.getZ());
                    if (!level.getFluidState(pos).isEmpty() && level.getBlockEntity(pos) == null) {
                        level.setBlock(pos, ModBlocks.SMART_STONE.get().defaultBlockState(), 3);
                    }
                }
            }
            // The calculated bowl edge may be in air beneath a floating island.
            // Paint existing supported ground only; never manufacture suspended debris.
            var ground = level.getBlockState(surface);
            if (!ground.isAir() && ground.getFluidState().isEmpty()
                    && level.getBlockState(surface.below()).isFaceSturdy(level, surface.below(), Direction.UP)) {
                level.setBlock(surface, ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
            }
        }
        // Drain liquid that flowed into the carved basin while the animation was running.
        for (long packed : data.surfaces()) {
            BlockPos surface = BlockPos.of(packed);
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, surface.getX(), surface.getZ()) - 1; y > surface.getY(); y--) {
                BlockPos pos = new BlockPos(surface.getX(), y, surface.getZ());
                if (!level.getFluidState(pos).isEmpty()) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); }
            }
        }
        var structure = new SmartRingStructure(level);
        structure.generate(origin, Direction.NORTH);
        for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos pos = origin.offset(x, 0, z);
                if (level.isEmptyBlock(pos)) { level.setBlock(pos, ModBlocks.SMART_CRUST.get().defaultBlockState(), 3); }
            }
        }
        if (level.getBlockEntity(SmartRingLayout.machinePosition(origin, Direction.NORTH)) instanceof SmartizadorBlockEntity machine
                && !data.inventory().isEmpty()) { machine.inventory.deserializeNBT(data.inventory()); machine.setChanged(); }
        BlockPos landing = origin.offset(0, 1, 3);
        level.setBlock(landing.below(), ModBlocks.SMART_CRUST.get().defaultBlockState(), 3);
        level.setBlock(landing, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(landing.above(), Blocks.AIR.defaultBlockState(), 3);
        removeFloatingCrust(level, origin);
        if (structure.activate(origin, Direction.NORTH)) {
            FINISH_RETRIES.remove(level);
            data.setOrigin(origin);
        } else {
            RetryState prev = FINISH_RETRIES.get(level);
            int attempts = (prev == null ? 0 : prev.attempts()) + 1;
            if (attempts >= MAX_FINISH_ATTEMPTS) {
                FINISH_RETRIES.remove(level);
                LOGGER.error("Failed to activate Smart arrival portal at {} after {} attempts; aborting preparation", origin, attempts);
                data.abortPreparation();
            } else {
                FINISH_RETRIES.put(level, new RetryState(attempts, level.getGameTime() + FINISH_RETRY_COOLDOWN_TICKS));
                data.setDirty();
            }
        }
    }

    public static void removeFloatingCrust(ServerLevel level, BlockPos origin) {
        // Remove the unsupported crust markers left by earlier crater preparation.
        for (int x = -16; x < 16; x++) {
            for (int z = -16; z < 16; z++) {
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                for (int y = top; y > origin.getY(); y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.getBlockState(pos).is(ModBlocks.SMART_CRUST.get())
                            && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level
                && level.dimension().equals(SmartDimensionTravel.SMART)) { advance(level); }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) { FINISH_RETRIES.remove(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { FINISH_RETRIES.clear(); }
}

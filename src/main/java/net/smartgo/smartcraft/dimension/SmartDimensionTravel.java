package net.smartgo.smartcraft.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartPortalBlock;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;
import net.smartgo.smartcraft.block.entity.SmartRingLayout;
import net.smartgo.smartcraft.block.entity.SmartRingStructure;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartDimensionTravel {
    public static final ResourceKey<Level> SMART = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "smart"));
    private static final String DATA = "SmartDimensionTravel";
    private static final long COOLDOWN = 80;
    private SmartDimensionTravel() {}

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        CompoundTag tag = persisted.getCompound(DATA);
        persisted.put(DATA, tag);
        return tag;
    }

    private static void saveReturn(CompoundTag tag, ServerLevel from, BlockPos home, float yaw) {
        tag.putString("ReturnDimension", from.dimension().location().toString());
        tag.putLong("ReturnPosition", home.asLong());
        tag.putFloat("ReturnYaw", yaw);
    }

    /** Commands, /tpa and other mods bring players here without the portal: they too must find their way back. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void leavingForSmart(EntityTravelToDimensionEvent event) {
        if (event.getDimension().equals(SMART) && event.getEntity() instanceof ServerPlayer player
                && !player.serverLevel().dimension().equals(SMART)) {
            saveReturn(data(player), player.serverLevel(), player.blockPosition(), player.getYRot());
        }
    }

    /** Moves the player leaving their way back as it is, instead of taking the place they are leaving now. */
    public static void teleportKeepingReturn(ServerPlayer player, ServerLevel target, Vec3 to, float yaw) {
        CompoundTag kept = data(player).copy();
        player.teleportTo(target, to.x, to.y, to.z, yaw, 0);
        player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).put(DATA, kept);
    }

    /** Where somebody goes whose way back is unknown or gone: their bed, or the surface at the world's spawn. */
    private record Home(ServerLevel level, Vec3 landing) {}
    private static Home home(ServerPlayer player) {
        ServerLevel bedLevel = player.server.getLevel(player.getRespawnDimension());
        BlockPos bed = player.getRespawnPosition();
        if (bed != null && bedLevel != null && !bedLevel.dimension().equals(SMART)) {
            Vec3 landing = safeNear(bedLevel, bed, 4);
            if (landing != null) { return new Home(bedLevel, landing); }
        }
        ServerLevel overworld = player.server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        // The spawn itself first: the top of its column can be the roof of whatever stands over it (a server's spawn
        // hub). But with modded terrain the spawn's height can be in a cave, where no daylight reaches.
        Vec3 atSpawn = safeNear(overworld, spawn, 8);
        if (atSpawn != null && overworld.getBrightness(LightLayer.SKY, BlockPos.containing(atSpawn)) > 0) {
            return new Home(overworld, atSpawn);
        }
        Vec3 surface = surfaceLanding(overworld, spawn);
        return new Home(overworld, surface != null ? surface : atSpawn);
    }

    public static boolean tryTravel(ServerPlayer player, BlockPos portalPos) {
        ServerLevel source = player.serverLevel();
        if (!source.getBlockState(portalPos).is(ModBlocks.SMART_PORTAL.get()) || player.isPassenger()
                || player.isVehicle() || player.isSleeping() || !player.isAlive()) { return false; }
        CompoundTag tag = data(player);
        long now = source.getServer().overworld().getGameTime();
        if (tag.getLong("NextTravel") > now) { return false; }

        ServerLevel target;
        Vec3 landing;
        float yaw;
        if (source.dimension().equals(SMART)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("ReturnDimension"));
            target = id == null ? null : source.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
            landing = null;
            if (target != null && !target.dimension().equals(SMART)) {
                BlockPos requested = BlockPos.of(tag.getLong("ReturnPosition"));
                landing = safeNear(target, requested, 8);
                if (landing == null) { landing = surfaceLanding(target, requested); }
            }
            if (landing == null) {
                Home home = home(player);
                target = home.level();
                landing = home.landing();
            }
            yaw = tag.contains("ReturnYaw") ? tag.getFloat("ReturnYaw") : 0;
        } else {
            target = source.getServer().getLevel(SMART);
            if (target == null) {
                tag.putLong("NextTravel", now + 40);
                player.displayClientMessage(Component.translatable("dimension.smartcraft.unavailable"), true);
                return false;
            }
            BlockPos hub = arrival(target);
            if (hub == null) {
                tag.putLong("NextTravel", now + (SmartArrivalData.get(target).preparing() ? 10 : 40));
                player.displayClientMessage(Component.translatable(SmartArrivalData.get(target).preparing()
                        ? "dimension.smartcraft.preparing" : "dimension.smartcraft.no_landing"), true);
                return false;
            }
            landing = safeNear(target, SmartRingLayout.at(hub, Direction.NORTH, 0, 1, 3), 2);
            yaw = Direction.SOUTH.toYRot();
            Ring entry = findRing(source, portalPos);
            Vec3 home = entry == null ? safeNear(source, portalPos, 6)
                    : safeNear(source, SmartRingLayout.at(entry.origin(), entry.facing(), 0, 1, 1), 4);
            if (home == null) { home = surfaceLanding(source, portalPos); }
            if (home == null || landing == null) {
                tag.putLong("NextTravel", now + 40);
                player.displayClientMessage(Component.translatable("dimension.smartcraft.no_landing"), true);
                return false;
            }
            saveReturn(tag, source, BlockPos.containing(home), entry == null ? player.getYRot() : entry.facing().getOpposite().toYRot());
        }
        if (landing == null) {
            tag.putLong("NextTravel", now + 40);
            player.displayClientMessage(Component.translatable("dimension.smartcraft.no_landing"), true);
            return false;
        }
        tag.putLong("NextTravel", now + COOLDOWN);
        teleportKeepingReturn(player, target, landing, yaw);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        target.playSound(null, BlockPos.containing(landing), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 0.8F);
        player.displayClientMessage(Component.translatable(target.dimension().equals(SMART)
                ? "dimension.smartcraft.enter" : "dimension.smartcraft.return"), true);
        return true;
    }

    private record Ring(BlockPos origin, Direction facing) {}
    private static Ring findRing(ServerLevel level, BlockPos portal) {
        Direction.Axis axis = level.getBlockState(portal).getValue(SmartPortalBlock.AXIS);
        Direction[] directions = axis == Direction.Axis.X ? new Direction[]{Direction.NORTH, Direction.SOUTH}
                : new Direction[]{Direction.EAST, Direction.WEST};
        for (Direction facing : directions) {
            for (int y = 1; y <= 8; y++) {
                for (int x = -4; x <= 4; x++) {
                    if (!SmartRingLayout.portalInterior(x, y)) { continue; }
                    BlockPos origin = portal.relative(facing.getClockWise(), -x).below(y);
                    BlockState machine = level.getBlockState(SmartRingLayout.machinePosition(origin, facing));
                    if (machine.is(ModBlocks.SMARTIZADOR.get()) && machine.getValue(SmartizadorBlock.FACING) == facing) {
                        return new Ring(origin, facing);
                    }
                }
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level, BlockPos feet) {
        if (!level.isInWorldBounds(feet.below()) || !level.isInWorldBounds(feet.above())
                || !level.getWorldBorder().isWithinBounds(feet)) { return false; }
        BlockState floor = level.getBlockState(feet.below());
        BlockState body = level.getBlockState(feet);
        BlockState head = level.getBlockState(feet.above());
        return floor.isFaceSturdy(level, feet.below(), Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK)
                && !floor.is(Blocks.CACTUS) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
                && body.getCollisionShape(level, feet).isEmpty() && head.getCollisionShape(level, feet.above()).isEmpty()
                && body.getFluidState().isEmpty() && head.getFluidState().isEmpty()
                && !body.is(ModBlocks.SMART_PORTAL.get()) && !head.is(ModBlocks.SMART_PORTAL.get())
                && !body.is(Blocks.FIRE) && !head.is(Blocks.FIRE) && !body.is(Blocks.SOUL_FIRE) && !head.is(Blocks.SOUL_FIRE);
    }

    private static Vec3 safeNear(ServerLevel level, BlockPos requested, int radius) {
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) { continue; }
                    for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                        BlockPos pos = requested.offset(dx, dy, dz);
                        if (safe(level, pos)) { return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5); }
                    }
                }
            }
        }
        return null;
    }

    private static Vec3 surfaceLanding(ServerLevel level, BlockPos around) {
        boolean hasCeiling = level.dimensionType().hasCeiling();
        int top = Math.min(level.getLogicalHeight(), level.getMaxBuildHeight()) - 2;
        int bottom = level.getMinBuildHeight() + 2;
        for (int r = 0; r <= 16; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) { continue; }
                    int x = around.getX() + dx, z = around.getZ() + dz;
                    level.getChunk(x >> 4, z >> 4);   // an unloaded chunk says its surface is the bottom of the world
                    if (hasCeiling) {
                        for (int y = top; y >= bottom; y--) {
                            BlockPos pos = new BlockPos(x, y, z);
                            if (safe(level, pos)) { return new Vec3(x + 0.5, pos.getY(), z + 0.5); }
                        }
                    } else {
                        BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                        if (safe(level, pos)) { return new Vec3(x + 0.5, pos.getY(), z + 0.5); }
                    }
                }
            }
        }
        return null;
    }

    /** Read existing surface layers: old chunks can differ from the current generator. */
    private static int arrivalFloor(ServerLevel level, BlockPos previous) {
        int floor = level.getMaxBuildHeight() - SmartRingLayout.TOP - 1;
        int top = previous == null ? floor : Math.min(floor, previous.getY() - 1);
        for (int x = -6; x <= 6; x++) {
            for (int z = -3; z <= 3; z++) {
                level.getChunkAt(new BlockPos(x, 0, z));
                int ground = Integer.MIN_VALUE;
                // Start below the floating land layers, using the first real surface above bedrock.
                for (int y = level.getMinBuildHeight() + 4; y <= top; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    boolean surface = state.is(ModBlocks.SMART_CRUST.get()) || state.is(ModBlocks.SMART_ASH.get())
                            || net.smartgo.smartcraft.worldgen.SmartFracturedTerrain.isSurface(state)
                            || state.is(ModBlocks.SMART_FLOATING_STONE.get())
                            || state.is(BlockTags.DIRT);
                    if (surface && solidBelow(level, pos, 3)) {
                        ground = y;
                        while (ground < top) {
                            BlockState above = level.getBlockState(new BlockPos(x, ground + 1, z));
                            if (!above.is(ModBlocks.SMART_CRUST.get()) && !above.is(ModBlocks.SMART_ASH.get())
                                    && !net.smartgo.smartcraft.worldgen.SmartFracturedTerrain.isSurface(above)
                                    && !above.is(ModBlocks.SMART_FLOATING_STONE.get())
                                    && !above.is(ModBlocks.SMART_FRACTURED_STONE.get()) && !above.is(BlockTags.DIRT)) { break; }
                            ground++;
                        }
                        break;
                    }
                }
                if (ground != Integer.MIN_VALUE) { floor = Math.min(floor, ground); }
            }
        }
        // Lower the cut further if a cave would leave any part of the floor unsupported.
        while (floor >= level.getMinBuildHeight() + 1) {
            boolean supported = true;
            for (int x = -6; x <= 6 && supported; x++) {
                for (int z = -3; z <= 3; z++) {
                    BlockPos below = new BlockPos(x, floor - 1, z);
                    if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) { supported = false; break; }
                }
            }
            if (supported) { return floor; }
            floor--;
        }
        return Integer.MIN_VALUE;
    }

    private static boolean solidBelow(ServerLevel level, BlockPos surface, int depth) {
        for (int dy = 1; dy <= depth; dy++) {
            BlockPos pos = surface.below(dy);
            BlockState state = level.getBlockState(pos);
            if (!state.isFaceSturdy(level, pos, Direction.UP) || !state.getFluidState().isEmpty()) { return false; }
        }
        return true;
    }

    public static boolean prepareArrival(ServerLevel level) { return arrival(level) != null; }

    private static BlockPos arrival(ServerLevel level) {
        SmartArrivalData data = SmartArrivalData.get(level);
        if (data.preparing()) { return null; }
        SmartRingStructure structure = new SmartRingStructure(level);
        BlockPos previous = data.origin();
        boolean centered = previous != null && previous.getX() == 0 && previous.getZ() == 0;
        if (centered && data.needsDebrisCleanup()) {
            SmartArrivalTerrain.removeFloatingCrust(level, previous);
            data.debrisCleaned();
        }
        if (centered && data.groundPrepared() && structure.isIntact(previous, Direction.NORTH)) {
            if (!structure.hasAllPortal(previous, Direction.NORTH)) { structure.activate(previous, Direction.NORTH); }
            if (safeNear(level, SmartRingLayout.at(previous, Direction.NORTH, 0, 1, 3), 2) != null) { return previous; }
        }
        int floor = centered && data.groundPrepared() ? previous.getY() : arrivalFloor(level, centered ? previous : null);
        if (floor == Integer.MIN_VALUE) { return null; }
        BlockPos origin = new BlockPos(0, floor, 0);
        SmartArrivalTerrain.begin(level, origin, centered ? previous : null);
        return null;
    }
}

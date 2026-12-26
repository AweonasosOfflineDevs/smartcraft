package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

/**
 * Dying in the Sapofuerte below the Ruins (Pisos 2-5): the player comes back at the start of the floor they died on,
 * beside the pool of its arrival room, instead of at their bed or the world spawn. The Ruins (Piso 1) keep the normal
 * respawn.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteRespawn {
    private SapofuerteRespawn() {}

    private record Death(SmartUndergroundDungeon.Site site, int level) {}
    private static final Map<UUID, Death> DIED = new ConcurrentHashMap<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var where = SapofuerteTracker.of(player).orElse(null);
        if (where == null || where.level() < 1) { DIED.remove(player.getUUID()); return; }
        DIED.put(player.getUUID(), new Death(where.site(), where.level()));
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var death = DIED.remove(player.getUUID());
        if (death == null) return;
        var level = player.server.getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        var at = start(level, death.site(), death.level());
        if (at == null) return;
        var site = death.site();
        float yaw = site.rotation().rotate(net.minecraft.core.Direction.SOUTH).toYRot();
        // From the respawn point back to the dungeon: the way out is still the one they came in by.
        net.smartgo.smartcraft.dimension.SmartDimensionTravel.teleportKeepingReturn(player, level, at, yaw);
        player.fallDistance = 0;
        SapofuerteTracker.update(player);
        player.displayClientMessage(Component.literal("Despiertas al inicio del Piso " + SmartUndergroundDungeon.piso(death.level()))
                .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.ITALIC), true);
    }

    /**
     * Where a player starts this floor: beside the pool of its arrival room (the pool is under the well of the floor
     * above), on the side towards the middle of the room, on a free spot.
     */
    @Nullable
    public static Vec3 start(ServerLevel level, SmartUndergroundDungeon.Site site, int dungeonLevel) {
        var layout = site.layout();
        var room = layout.rooms().stream().filter(r -> r.level() == dungeonLevel && r.style() == SmartUndergroundDungeon.ARRIVAL).findFirst().orElse(null);
        if (room == null) return null;
        var well = layout.wells().stream().filter(w -> w.level() == dungeonLevel - 1).findFirst().orElse(null);
        int px = well != null && room.contains(well.x(), well.z()) ? well.x() : room.x();
        int pz = well != null && room.contains(well.x(), well.z()) ? well.z() : room.z();
        int y = room.floor() + 1;
        // Prefer the side of the pool facing the middle of the room, then the others.
        List<int[]> tries = new ArrayList<>();
        int sx = Integer.signum(room.x() - px), sz = Integer.signum(room.z() - pz);
        if (sx != 0 || sz != 0) tries.add(new int[] {sx * 4, sz * 4});
        for (int[] d : new int[][] {{4, 0}, {-4, 0}, {0, 4}, {0, -4}, {4, 4}, {-4, 4}, {4, -4}, {-4, -4}, {5, 0}, {-5, 0}, {0, 5}, {0, -5}})
            tries.add(d);
        for (int[] d : tries) {
            var feet = site.world(new BlockPos(px + d[0], y, pz + d[1]));
            if (!room.contains(px + d[0], pz + d[1])) continue;
            if (free(level, feet)) return Vec3.atBottomCenterOf(feet);
        }
        return Vec3.atBottomCenterOf(site.world(new BlockPos(px + 4, y, pz)));
    }
    private static boolean free(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty()
                && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
    }
    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART)) {
            DIED.clear();
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { DIED.clear(); }
}

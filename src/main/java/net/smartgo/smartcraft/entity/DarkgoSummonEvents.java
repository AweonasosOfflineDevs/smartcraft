package net.smartgo.smartcraft.entity;

import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Summons of Darkgo's Legión del Offline: they carry their cast's id ({@link Darkgo#SUMMON_CAST}). A summon whose
 * cast is no longer running (after a reload, or if Darkgo's chunk unloaded) is an orphan and goes away; only mobs
 * with that tag are ever touched. Summons do not hurt each other and drop no loot or experience (no farming). In the
 * Smart ring no other mob spawns at all: it is Darkgo's.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class DarkgoSummonEvents {
    private DarkgoSummonEvents() {}

    private static UUID cast(Entity entity) {
        var data = entity.getPersistentData();
        return data.hasUUID(Darkgo.SUMMON_CAST) ? data.getUUID(Darkgo.SUMMON_CAST) : null;
    }
    private static boolean orphan(Entity entity) {
        UUID cast = cast(entity);
        return cast != null && !Darkgo.ACTIVE_CASTS.containsKey(cast);
    }

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        // loadedFromDisk: a summon saved with its chunk whose cast is gone. Fresh spawns always have a running cast.
        if (event.loadedFromDisk() && (orphan(event.getEntity()) || guard(event.getEntity()))) { event.setCanceled(true); return; }
        // The Smart ring is Darkgo's: no mob appears there (natural spawns, spawners, eggs...) but him, his own and the Prison's.
        Entity entity = event.getEntity();
        if (!event.loadedFromDisk() && entity instanceof net.minecraft.world.entity.Mob && !(entity instanceof Darkgo) && cast(entity) == null && !guard(entity) && !net.smartgo.smartcraft.dimension.SmartPrison.belongs(entity)
                && event.getLevel().dimension() == net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART && inRing(entity)) event.setCanceled(true);
    }
    /** Within the monument's ring (its band, the hole and the central arena), up at its height. */
    static boolean inRing(Entity entity) {
        var centre = net.smartgo.smartcraft.worldgen.SmartMonument.CENTER;
        double dx = entity.getX() - centre.getX() - .5, dz = entity.getZ() - centre.getZ() - .5;
        double reach = net.smartgo.smartcraft.worldgen.SmartMonument.RADIUS + net.smartgo.smartcraft.worldgen.SmartMonument.MARGIN;
        return dx * dx + dz * dz <= reach * reach && entity.getY() >= RING_BOTTOM_Y;
    }
    /** The ring's keel and lowest spires stop above this height (the clouds and islands are below). */
    private static final int RING_BOTTOM_Y = 1100;
    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide || entity.tickCount % 20 != 0) return;
        if (orphan(entity)) entity.discard();
    }
    @SubscribeEvent public static void friendlyFire(LivingAttackEvent event) {
        UUID victim = cast(event.getEntity());
        if (victim == null || event.getSource().getEntity() == null) return;
        // Darkgo's own blows and his shadows' arrows never hit his summons.
        if (event.getSource().getEntity() instanceof Darkgo) { event.setCanceled(true); return; }
        if (victim.equals(cast(event.getSource().getEntity()))) event.setCanceled(true);
    }
    /** A shadow guard of the Tajo de la Realidad: never outlives the cast (not even a reload), drops nothing. */
    private static boolean guard(Entity entity) { return entity.getPersistentData().getBoolean(DarkgoPhaseTwo.GUARD_TAG); }
    @SubscribeEvent public static void drops(LivingDropsEvent event) { if (cast(event.getEntity()) != null || guard(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void experience(LivingExperienceDropEvent event) { if (cast(event.getEntity()) != null || guard(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { Darkgo.ACTIVE_CASTS.clear(); }
}

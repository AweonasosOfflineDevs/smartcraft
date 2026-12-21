package net.smartgo.smartcraft.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.entity.SmartRingLayout;
import net.smartgo.smartcraft.block.entity.SmartRingStructure;

/** The shared return gate must remain usable, including in creative mode. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartHubProtection {
    private static boolean inside(BlockPos origin, BlockPos pos, int margin) {
        return pos.getX() >= origin.getX() - 6 - margin && pos.getX() <= origin.getX() + 6 + margin
                && pos.getZ() >= origin.getZ() - 3 - margin && pos.getZ() <= origin.getZ() + 4 + margin
                && pos.getY() >= origin.getY() - 1 - margin && pos.getY() <= origin.getY() + SmartRingLayout.TOP + margin;
    }
    public static boolean protects(net.minecraft.world.level.LevelAccessor accessor, BlockPos pos) {
        if (!(accessor instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) { return false; }
        var data = SmartArrivalData.get(level);
        BlockPos origin = data.origin();
        return data.groundPrepared() && origin != null && inside(origin, pos, 0);
    }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent event) {
        if (protects(event.getLevel(), event.getPos())) { event.setCanceled(true); }
    }
    @SubscribeEvent public static void place(BlockEvent.EntityPlaceEvent event) {
        if (protects(event.getLevel(), event.getPos())) { event.setCanceled(true); }
    }
    @SubscribeEvent public static void explode(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> protects(event.getLevel(), pos));
    }
    @SubscribeEvent public static void fluid(BlockEvent.FluidPlaceBlockEvent event) {
        if (protects(event.getLevel(), event.getPos())) { event.setNewState(event.getOriginalState()); }
    }
    @SubscribeEvent public static void piston(net.minecraftforge.event.level.PistonEvent.Pre event) {
        var piston = event.getPos();
        // A piston can push a twelve-block line into the frame even from outside its bounds.
        for (int distance = 0; distance <= 13; distance++) {
            BlockPos pos = piston.relative(event.getDirection(), distance);
            if (protects(event.getLevel(), pos) || protects(event.getLevel(), pos.above()) || protects(event.getLevel(), pos.below())
                    || protects(event.getLevel(), pos.north()) || protects(event.getLevel(), pos.south())
                    || protects(event.getLevel(), pos.east()) || protects(event.getLevel(), pos.west())) { event.setCanceled(true); return; }
        }
    }
    @SubscribeEvent public static void mobGrief(EntityMobGriefingEvent event) {
        if (event.getEntity() != null && event.getEntity().level() instanceof ServerLevel level
                && level.dimension().equals(SmartDimensionTravel.SMART)) {
            var data = SmartArrivalData.get(level);
            BlockPos origin = data.origin();
            if (data.groundPrepared() && origin != null && inside(origin, event.getEntity().blockPosition(), 2)) {
                event.setResult(Event.Result.DENY);
            }
        }
    }
    @SubscribeEvent public static void mobDestroy(LivingDestroyBlockEvent event) {
        if (event.getEntity() != null && protects(event.getEntity().level(), event.getPos())) { event.setCanceled(true); }
    }
    @SubscribeEvent public static void bucket(FillBucketEvent event) {
        if (!(event.getTarget() instanceof BlockHitResult hit)) { return; }
        var level = event.getLevel();
        var pos = hit.getBlockPos();
        if (protects(level, pos) || protects(level, pos.relative(hit.getDirection()))) { event.setCanceled(true); }
    }
    @SubscribeEvent public static void repair(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || !level.dimension().equals(SmartDimensionTravel.SMART) || level.getGameTime() % 20 != 0) { return; }
        var data = SmartArrivalData.get(level);
        if (!data.groundPrepared() || data.origin() == null || !level.hasChunkAt(data.origin())) { return; }
        var ring = new SmartRingStructure(level);
        if (!ring.isIntact(data.origin(), Direction.NORTH)) { ring.generate(data.origin(), Direction.NORTH); }
        if (!ring.hasAllPortal(data.origin(), Direction.NORTH)) { ring.activate(data.origin(), Direction.NORTH); }
    }
}

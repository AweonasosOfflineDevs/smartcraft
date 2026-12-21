package net.smartgo.smartcraft.worldgen;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;

/**
 * La Sapofuerte cannot be dug, blown up or pushed: every block the dungeon generated (walls, floors, ceilings, shafts,
 * the tower, the puzzle wiring, the pools) is protected in survival. Only loose furnishings stay breakable: chests,
 * barrels, spawners, candles, cobwebs, vines, moss and similar. Blocks the players place are never protected.
 * Creative players can still edit everything.
 *
 * <p>The server decides with the exact plan ({@link SmartUndergroundDungeon#slice}); the client only zeroes the
 * mining speed of the shell materials while it is inside a floor, so the crack animation does not start.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteProtection {
    private SapofuerteProtection() {}

    private record SliceKey(long seed, long site, long chunk) {}
    private static final com.google.common.cache.Cache<SliceKey, Map<BlockPos, BlockState>> SLICES = SmartWorldgenCache.bounded(64);

    /** Loose furnishings players may take or clear. Everything else the dungeon planned is permanent. */
    public static boolean furnishing(BlockState state) {
        Block b = state.getBlock();
        return b == Blocks.CHEST || b == Blocks.BARREL || b == Blocks.SPAWNER || b == Blocks.COBWEB || b == Blocks.CAKE
                || b == Blocks.HAY_BLOCK || b == Blocks.FLOWER_POT || state.is(BlockTags.CANDLES) || state.is(BlockTags.CANDLE_CAKES)
                || state.is(BlockTags.FLOWER_POTS)
                || b == ModBlocks.SMART_CRIMSON_VINES.get() || b == ModBlocks.SMART_CRIMSON_SPROUTS.get()
                || b == ModBlocks.SMART_CRIMSON_MOSS.get() || b == ModBlocks.SAPOFUERTE_SNARE.get();
    }

    /** Shell materials whose mining the client cancels while inside a floor (see the class comment). */
    public static boolean shellMaterial(BlockState state) {
        Block b = state.getBlock();
        return b == ModBlocks.SMART_ANCIENT_BRICKS.get() || b == ModBlocks.SMART_POLISHED_STONE.get()
                || b == ModBlocks.SMART_POLISHED_STONE_STAIRS.get() || b == ModBlocks.SMART_POLISHED_STONE_SLAB.get()
                || b == ModBlocks.SMART_PILLAR.get() || b == ModBlocks.SMART_RUNE_BRICKS.get()
                || b == ModBlocks.SMART_ANCIENT_SLAB.get() || b == ModBlocks.SMART_ANCIENT_STAIRS.get()
                || b == ModBlocks.SMART_ANCIENT_WALL.get() || b == ModBlocks.SMART_ANCIENT_PAVEMENT.get()
                || b == ModBlocks.SMART_BROKEN_PAVEMENT.get() || b == ModBlocks.SMART_RUINED_METAL.get()
                || b == ModBlocks.SMART_ASH.get() || b == ModBlocks.SMART_FRACTURED_SOIL.get()
                || b == Blocks.IRON_DOOR || b == Blocks.BOOKSHELF;
    }

    /** True when the block at pos is one the Sapofuerte generated and must survive. */
    public static boolean isProtected(LevelAccessor accessor, BlockPos pos, BlockState current) {
        if (!(accessor instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return false;
        if (!current.isAir() && SapofuerteDoors.isDoor(level, pos)) return true;
        if (current.isAir() || furnishing(current) && !current.is(Blocks.SPAWNER)) return false;
        var site = SmartDungeonGeneration.siteNear(level, pos);
        if (site.isEmpty()) return false;
        // Spawners are loose furnishings, except the Capullera's: those cannot be broken.
        if (furnishing(current)) return SapofuerteCocoonChamber.spawnerIndex(site.get(), pos) >= 0;
        // The moving parts of Piso 3's traps (piston heads, the blocks that power them).
        if (SapofuerteTraps.mechanism(level, site.get(), pos)) return true;
        var planned = planned(site.get(), new ChunkPos(pos)).get(pos);
        if (planned == null || planned.isAir()) return false;
        // Fluids: the pools are protected as long as the source block is still the planned one.
        return planned.getBlock() == current.getBlock();
    }

    /**
     * True when a solid block stands where the Sapofuerte's plan says there is only air: something the players put
     * there (a wall to hold Alanreyes off). Never a piston door or anything the dungeon generated.
     */
    public static boolean placedByPlayer(Level level, BlockPos pos, BlockState current) {
        if (!(level instanceof ServerLevel server) || !server.dimension().equals(SmartDimensionTravel.SMART)) return false;
        if (current.isAir() || current.getDestroySpeed(server, pos) < 0 || current.getCollisionShape(server, pos).isEmpty()) return false;
        if (SapofuerteDoors.isDoor(server, pos)) return false;
        var site = SmartDungeonGeneration.siteNear(server, pos);
        if (site.isEmpty()) return false;
        var planned = planned(site.get(), new ChunkPos(pos)).get(pos);
        return planned != null && planned.isAir();
    }

    static Map<BlockPos, BlockState> planned(SmartUndergroundDungeon.Site site, ChunkPos chunk) {
        var key = new SliceKey(site.layout().seed(), site.key(), chunk.toLong());
        return SmartWorldgenCache.get(SLICES, key, () -> SmartUndergroundDungeon.slice(site, chunk));
    }

    /** The complex and level a position is in (all five floors), for players and entities. */
    public static Optional<SmartUndergroundDungeon.Site> siteAt(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || !server.dimension().equals(SmartDimensionTravel.SMART)) return Optional.empty();
        return SmartDungeonGeneration.siteAt(server, pos);
    }

    private static boolean survival(Player player) { return player == null || !player.getAbilities().instabuild; }

    // ------------------------------------------------------------------ events

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        var player = event.getEntity();
        if (!survival(player) || event.getPosition().isEmpty()) return;
        var pos = event.getPosition().get();
        boolean stop = player.level().isClientSide
                ? SapofuerteTracker.clientLevel() >= 0 && shellMaterial(event.getState())
                : isProtected(player.level(), pos, event.getState());
        if (stop) event.setNewSpeed(0);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (survival(event.getPlayer()) && isProtected(event.getLevel(), event.getPos(), event.getState())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate event) {
        var level = event.getLevel();
        if (level.isClientSide) return;
        event.getAffectedBlocks().removeIf(pos -> isProtected(level, pos, level.getBlockState(pos)));
    }

    @SubscribeEvent
    public static void piston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var structure = event.getStructureHelper();
        if (structure == null || !structure.resolve()) return;
        for (var pos : structure.getToPush()) if (isProtected(level, pos, level.getBlockState(pos))) { event.setCanceled(true); return; }
        for (var pos : structure.getToDestroy()) if (isProtected(level, pos, level.getBlockState(pos))) { event.setCanceled(true); return; }
    }

    /** Withers and other block-eating mobs. */
    @SubscribeEvent
    public static void mobDestroy(LivingDestroyBlockEvent event) {
        if (isProtected(event.getEntity().level(), event.getPos(), event.getState())) event.setCanceled(true);
    }

    /** Draining the Smart water pools would turn the wells into deadly drops. */
    @SubscribeEvent
    public static void bucket(FillBucketEvent event) {
        if (!survival(event.getEntity()) || !(event.getTarget() instanceof BlockHitResult hit)) return;
        var level = event.getLevel();
        if (isProtected(level, hit.getBlockPos(), level.getBlockState(hit.getBlockPos()))) event.setCanceled(true);
    }

    /** Stripping, tilling or flattening a generated block would change it just the same. */
    @SubscribeEvent
    public static void toolModification(BlockEvent.BlockToolModificationEvent event) {
        if (event.isSimulated() || !survival(event.getPlayer())) return;
        if (isProtected(event.getLevel(), event.getPos(), event.getState())) event.setCanceled(true);
    }

    /** Chorus fruit would hop over maze walls. */
    @SubscribeEvent
    public static void chorus(EntityTeleportEvent.ChorusFruit event) {
        var entity = event.getEntityLiving();
        if (siteAt(entity.level(), entity.blockPosition()).isPresent()) event.setCanceled(true);
    }
}

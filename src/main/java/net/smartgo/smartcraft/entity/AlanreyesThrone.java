package net.smartgo.smartcraft.entity;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SapofuerteTracker;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon;

/**
 * The throne of each Sapofuerte: raises Alanreyes, rey de la Sapofuerte (AlanreyesKing) at the centre of the hall when
 * a player comes in, brings him back KING_RESPAWN ticks after he dies, and keeps the way out sealed: the doorway from the
 * exit room to the Ruins vestibule is a wall of ruined metal until the first time he is defeated there; then it sinks
 * like a piston door and stays open for good. Saved per complex. Worlds made before the wall get it (the old iron door
 * and its button are replaced) the first time someone enters.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class AlanreyesThrone {
    private AlanreyesThrone() {}

    // ---------------------------------------------------------------- saved state
    private static final class Entry { boolean opened; long nextSpawn; }
    private static final class Saved extends SavedData {
        final Map<Long, Entry> entries = new HashMap<>();
        Entry get(long site) { return entries.computeIfAbsent(site, k -> new Entry()); }
        @Override public CompoundTag save(CompoundTag tag) {
            var list = new ListTag();
            entries.forEach((site, e) -> {
                var t = new CompoundTag();
                t.putLong("site", site); t.putBoolean("opened", e.opened); t.putLong("next", e.nextSpawn);
                list.add(t);
            });
            tag.put("thrones", list);
            return tag;
        }
        static Saved load(CompoundTag tag) {
            var s = new Saved();
            for (Tag e : tag.getList("thrones", Tag.TAG_COMPOUND)) {
                var t = (CompoundTag) e;
                var entry = s.get(t.getLong("site"));
                entry.opened = t.getBoolean("opened"); entry.nextSpawn = t.getLong("next");
            }
            return s;
        }
    }
    private static Saved saved(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Saved::load, Saved::new, "smartcraft_alanreyes_throne");
    }
    /** The live king of each complex. */
    private static final Map<Long, UUID> KINGS = new HashMap<>();
    private static final Map<Long, SmartUndergroundDungeon.Site> SITES = new HashMap<>();
    /** Walls sinking now: the blocks still to open, top first, and ticks to the next. */
    private static final class Opening {
        final ServerLevel level; final List<BlockPos> rows; int wait;
        Opening(ServerLevel level, List<BlockPos> rows) { this.level = level; this.rows = new ArrayList<>(rows); }
    }
    private static final List<Opening> OPENING = new ArrayList<>();
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { KINGS.clear(); SITES.clear(); OPENING.clear(); }

    public static boolean opened(ServerLevel level, long site) { return saved(level).get(site).opened; }
    public static long nextSpawn(ServerLevel level, long site) { return saved(level).get(site).nextSpawn; }

    // ---------------------------------------------------------------- geometry
    /** The doorway blocks of the wall, bottom first (world positions). */
    public static List<BlockPos> wall(SmartUndergroundDungeon.Site site) {
        int f = site.layout().floor(0);
        return List.of(site.world(new BlockPos(SmartUndergroundDungeon.EXIT_WALL_X, f + 1, SmartUndergroundDungeon.EXIT_Z)),
                site.world(new BlockPos(SmartUndergroundDungeon.EXIT_WALL_X, f + 2, SmartUndergroundDungeon.EXIT_Z)));
    }
    /** The old button on the inside of the iron door (worlds made before the wall). */
    private static BlockPos oldButton(SmartUndergroundDungeon.Site site) {
        return site.world(new BlockPos(SmartUndergroundDungeon.EXIT_WALL_X - 1, site.layout().floor(0) + 2, SmartUndergroundDungeon.EXIT_Z));
    }
    /** The hall: its centre on the floor (world, feet level) and half its width, or empty if the complex has no throne. */
    public static Optional<Vec3> centre(SmartUndergroundDungeon.Site site) {
        return site.layout().throne().map(r -> Vec3.atBottomCenterOf(site.world(new BlockPos(r.x(), SmartUndergroundDungeon.throneFloor(site.layout()) + 1, r.z()))));
    }
    public static double half(SmartUndergroundDungeon.Site site) {
        return site.layout().throne().map(r -> r.width() / 2 - 1.5).orElse(18.0);
    }
    /** Whether this player stands in the throne hall (floor or gallery). */
    public static boolean inHall(SmartUndergroundDungeon.Site site, ServerPlayer player) {
        var room = site.layout().throne().orElse(null);
        if (room == null) return false;
        var p = site.local(player.blockPosition());
        int bottom = SmartUndergroundDungeon.throneFloor(site.layout());
        return Math.abs(p.getX() - room.x()) <= room.width() / 2 - 1 && Math.abs(p.getZ() - room.z()) <= room.length() / 2 - 1
                && p.getY() >= bottom && p.getY() <= bottom + SmartUndergroundDungeon.THRONE_SINK + room.height();
    }

    // ---------------------------------------------------------------- the wall
    /** Puts the closed wall in (replacing the old iron door and its button), unless it was opened already. */
    public static void seal(ServerLevel level, SmartUndergroundDungeon.Site site) {
        if (saved(level).get(site.key()).opened) return;
        var metal = ModBlocks.SMART_RUINED_METAL.get().defaultBlockState();
        var rows = wall(site);
        for (int i = rows.size() - 1; i >= 0; i--) {
            BlockPos pos = rows.get(i);
            BlockState now = level.getBlockState(pos);
            if (now.is(metal.getBlock()) || !(now.isAir() || now.getBlock() instanceof DoorBlock)) continue;
            level.setBlock(pos, metal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        BlockPos button = oldButton(site);
        if (level.getBlockState(button).getBlock() instanceof ButtonBlock) level.setBlock(button, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }
    /** Opens the wall for good (sinks like a piston door, top first). */
    public static void open(ServerLevel level, SmartUndergroundDungeon.Site site) {
        var entry = saved(level).get(site.key());
        if (!entry.opened) { entry.opened = true; saved(level).setDirty(); }
        var rows = new ArrayList<>(wall(site));
        Collections.reverse(rows);
        OPENING.add(new Opening(level, rows));
    }
    /** Closes it again (commands and tests only). */
    public static void close(ServerLevel level, SmartUndergroundDungeon.Site site) {
        var entry = saved(level).get(site.key());
        entry.opened = false; saved(level).setDirty();
        seal(level, site);
    }

    // ---------------------------------------------------------------- the king
    /** Raises the king in this complex now (no check of the wait); null if there is no throne or one is alive. */
    public static AlanreyesKing raise(ServerLevel level, SmartUndergroundDungeon.Site site) {
        UUID alive = KINGS.get(site.key());
        if (alive != null && level.getEntity(alive) instanceof AlanreyesKing k && k.isAlive()) return null;
        var centre = centre(site).orElse(null);
        if (centre == null) return null;
        AlanreyesKing king = ModEntities.ALANREYES_KING.get().create(level);
        if (king == null) return null;
        // He waits at the foot of the dais (west), facing the east door; he grows when someone comes close.
        var room = site.layout().throne().orElseThrow();
        var foot = Vec3.atBottomCenterOf(site.world(new BlockPos(room.x() - room.width() / 2 + 12, SmartUndergroundDungeon.throneFloor(site.layout()) + 1, room.z())));
        king.moveTo(foot.x, foot.y, foot.z, site.rotation().rotate(net.minecraft.core.Direction.EAST).toYRot(), 0);
        king.setYHeadRot(king.getYRot()); king.yBodyRot = king.getYRot();
        king.setArena(centre, half(site), site.key());
        king.await();
        if (!level.addFreshEntity(king)) return null;
        KINGS.put(site.key(), king.getUUID());
        SITES.put(site.key(), site);
        return king;
    }
    /** Clears the wait in this complex (commands). */
    public static void ready(ServerLevel level, long site) { saved(level).get(site).nextSpawn = 0; saved(level).setDirty(); }

    /** He died: back in a Minecraft day; the first time, the wall of the Ruins opens. */
    static void defeated(ServerLevel level, AlanreyesKing king) {
        long site = king.site();
        KINGS.remove(site, king.getUUID());
        if (site == Long.MIN_VALUE) return;
        var entry = saved(level).get(site);
        entry.nextSpawn = level.getGameTime() + AlanreyesBalance.KING_RESPAWN;
        saved(level).setDirty();
        var where = SITES.get(site);
        for (var p : king.fighters()) p.displayClientMessage(Component.literal("¡Venciste a Alanreyes, rey de la Sapofuerte!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        if (!entry.opened && where != null) {
            open(level, where);
            for (var p : SapofuerteTracker.playersIn(level, site))
                p.displayClientMessage(Component.literal("Se oyen pistones a lo lejos: la muralla de las Ruinas se abrió.").withStyle(ChatFormatting.YELLOW), false);
        }
    }
    /** Whether the king of this complex is up (the stalkers keep away from the Sapofuerte meanwhile). */
    public static boolean kingAlive(ServerLevel level, long site) {
        UUID id = KINGS.get(site);
        return id != null && level.getEntity(id) instanceof AlanreyesKing k && k.isAlive();
    }
    /** He left the world (death, reset, unload). */
    static void gone(ServerLevel level, AlanreyesKing king) { KINGS.remove(king.site(), king.getUUID()); }

    // ---------------------------------------------------------------- tick
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        OPENING.removeIf(o -> step(o.level, o));
        if (event.getServer().getTickCount() % 20 == 0) AlanreyesKing.watchAll();
        var level = event.getServer().getLevel(SmartDimensionTravel.SMART);
        if (level == null) return;
        if (event.getServer().getTickCount() % 10 != 0) return;
        long now = level.getGameTime();
        for (var site : SapofuerteTracker.occupied(level).values()) {
            seal(level, site);
            var entry = saved(level).get(site.key());
            if (now < entry.nextSpawn) continue;
            boolean someone = SapofuerteTracker.onLevel(level, site.key(), SmartUndergroundDungeon.THRONE_LEVEL).stream()
                    .anyMatch(p -> !p.isCreative() && inHall(site, p));
            if (someone) raise(level, site);
        }
    }

    private static boolean step(ServerLevel level, Opening o) {
        if (--o.wait > 0) return false;
        o.wait = 6;
        if (o.rows.isEmpty()) return true;
        BlockPos pos = o.rows.remove(0);
        if (level.getBlockState(pos).is(ModBlocks.SMART_RUINED_METAL.get())) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SMART_RUINED_METAL.get().defaultBlockState()),
                    pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 20, .4, .4, .4, .1);
            level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.2F, .7F);
        }
        return o.rows.isEmpty();
    }
}

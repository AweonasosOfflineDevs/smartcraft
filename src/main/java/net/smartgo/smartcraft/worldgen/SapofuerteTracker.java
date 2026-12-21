package net.smartgo.smartcraft.worldgen;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Which Sapofuerte, and which floor of it, every player is on. Alanreyes reads this to hunt the players of a complex,
 * those above as much as those below. Updated every half second on the server; each player's own floor is also sent to
 * their client (it only uses it to stop the crack animation on protected walls).
 *
 * <p>Levels are the code's 0..4; {@link SmartUndergroundDungeon#piso} gives the players' numbering (Piso 1..5).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteTracker {
    private SapofuerteTracker() {}

    public record Location(SmartUndergroundDungeon.Site site, int level) {
        public long key() { return site.key(); }
        public int piso() { return SmartUndergroundDungeon.piso(level); }
    }

    private static final Map<UUID, Location> WHERE = new ConcurrentHashMap<>();
    private static final int INTERVAL = 10;
    private static final String DEEPEST = "smartcraft_sapofuerte_deepest", DEEPEST_SITE = "smartcraft_sapofuerte_site";
    private static volatile int clientLevel = -1;

    // ------------------------------------------------------------------ network
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "sapofuerte"), () -> VERSION, VERSION::equals, VERSION::equals);
    private record Floor(int level) {}
    public static void register() {
        CHANNEL.registerMessage(0, Floor.class, (m, b) -> b.writeVarInt(m.level()), b -> new Floor(b.readVarInt()), (m, c) -> {
            c.get().enqueueWork(() -> clientLevel = m.level());
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    /** The local player's level on the client, or -1 when not inside a Sapofuerte floor. */
    public static int clientLevel() { return clientLevel; }

    // ------------------------------------------------------------------ queries
    public static Optional<Location> of(Player player) { return Optional.ofNullable(WHERE.get(player.getUUID())); }

    /** Every player inside the complex, on any floor. */
    public static List<ServerPlayer> playersIn(ServerLevel level, long site) {
        List<ServerPlayer> result = new ArrayList<>();
        for (var player : level.players()) {
            var where = WHERE.get(player.getUUID());
            if (where != null && where.key() == site && player.isAlive() && !player.isSpectator()) result.add(player);
        }
        return result;
    }

    /** The players on one floor of a complex. */
    public static List<ServerPlayer> onLevel(ServerLevel level, long site, int dungeonLevel) {
        return playersIn(level, site).stream().filter(p -> WHERE.get(p.getUUID()).level() == dungeonLevel).toList();
    }

    /** The complexes of this level that have at least one player inside, each with one of its locations. */
    public static Map<Long, SmartUndergroundDungeon.Site> occupied(ServerLevel level) {
        Map<Long, SmartUndergroundDungeon.Site> result = new LinkedHashMap<>();
        for (var player : level.players()) {
            var where = WHERE.get(player.getUUID());
            if (where != null) result.putIfAbsent(where.key(), where.site());
        }
        return result;
    }

    /** The deepest level this player has reached in that complex (survives death), or -1. */
    public static int deepest(Player player, long site) {
        var tag = persisted(player);
        return tag.contains(DEEPEST) && tag.getLong(DEEPEST_SITE) == site ? tag.getInt(DEEPEST) : -1;
    }

    private static CompoundTag persisted(Player player) {
        var data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    // ------------------------------------------------------------------ updates
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % INTERVAL != 0) return;
        update(player);
    }

    /** Recomputes one player's location now (also used by tests and commands). */
    public static Optional<Location> update(ServerPlayer player) {
        Location now = null;
        var site = SapofuerteProtection.siteAt(player.level(), player.blockPosition());
        if (site.isPresent()) {
            int level = SmartUndergroundDungeon.levelAt(site.get(), player.blockPosition());
            if (level >= 0) now = new Location(site.get(), level);
        }
        var before = now == null ? WHERE.remove(player.getUUID()) : WHERE.put(player.getUUID(), now);
        int was = before == null ? -1 : before.level(), is = now == null ? -1 : now.level();
        if (was != is || before != null && now != null && before.key() != now.key()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Floor(is));
            if (now != null && now.level() > deepest(player, now.key())) {
                var tag = persisted(player);
                tag.putLong(DEEPEST_SITE, now.key());
                tag.putInt(DEEPEST, now.level());
            }
        }
        return Optional.ofNullable(now);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { WHERE.remove(event.getEntity().getUUID()); }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WHERE.remove(player.getUUID());
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Floor(-1));
        }
    }
    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level
                && level.dimension().equals(net.smartgo.smartcraft.dimension.SmartDimensionTravel.SMART)) {
            WHERE.clear();
        }
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { WHERE.clear(); }
}

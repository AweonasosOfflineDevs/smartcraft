package net.smartgo.smartcraft.block.entity;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** Keeps rituals rain-free while the client renders the darkened sky. */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public class SmartRitualWeather extends SavedData {
    private static final String ID = "smartcraft_ritual_weather";
    private final Map<Long, Long> leases = new HashMap<>();
    private boolean controlling;

    public static SmartRitualWeather load(CompoundTag tag) {
        SmartRitualWeather data = new SmartRitualWeather();
        long[] entries = tag.getLongArray("Rituals");
        for (int i = 0; i + 1 < entries.length; i += 2) { data.leases.put(entries[i], entries[i + 1]); }
        data.controlling = tag.getBoolean("Controlling");
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag) {
        long[] entries = new long[leases.size() * 2];
        int index = 0;
        for (var entry : leases.entrySet()) {
            entries[index++] = entry.getKey();
            entries[index++] = entry.getValue();
        }
        tag.putLongArray("Rituals", entries);
        tag.putBoolean("Controlling", controlling);
        return tag;
    }

    public static void maintain(ServerLevel level, BlockPos pos) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()) { return; }
        SmartRitualWeather data = level.getDataStorage().computeIfAbsent(SmartRitualWeather::load, SmartRitualWeather::new, ID);
        data.leases.put(pos.asLong(), level.getGameTime() + 40);
        data.controlling = true;
        data.setDirty();
        clearWeather(level);
    }

    public static void release(ServerLevel level, BlockPos pos) {
        SmartRitualWeather data = level.getDataStorage().get(SmartRitualWeather::load, ID);
        if (data == null) { return; }
        data.leases.remove(pos.asLong());
        data.setDirty();
        data.clearIfFinished(level);
    }

    private void clearIfFinished(ServerLevel level) {
        if (!controlling || !leases.isEmpty()) { return; }
        controlling = false;
        setDirty();
        clearWeather(level);
    }

    private static void clearWeather(ServerLevel level) {
        boolean wasWet = level.getLevelData().isRaining() || level.getLevelData().isThundering()
                || level.getRainLevel(1) > 0 || level.getThunderLevel(1) > 0;
        level.setWeatherParameters(12000, 0, false, false);
        level.setRainLevel(0);
        level.setThunderLevel(0);
        if (!wasWet) { return; }
        var players = level.getServer().getPlayerList();
        players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.STOP_RAINING, 0), level.dimension());
        players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, 0), level.dimension());
        players.broadcastAll(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 0), level.dimension());
    }

    @SubscribeEvent public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) { return; }
        SmartRitualWeather data = level.getDataStorage().get(SmartRitualWeather::load, ID);
        if (data == null || !data.controlling) { return; }
        if (data.leases.entrySet().removeIf(entry -> entry.getValue() < level.getGameTime())) { data.setDirty(); }
        data.clearIfFinished(level);
    }
}

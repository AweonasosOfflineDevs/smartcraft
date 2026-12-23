package net.smartgo.smartcraft.network;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;

/** Tells clients near the plant which valves are open: its air gains colour with each one (SmartSectorAmbience). */
public final class SmartSectorNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "sectors"), () -> VERSION, VERSION::equals, VERSION::equals);
    /** What each player was last told; a player who comes back is a new one. */
    private static final Map<ServerPlayer, Integer> TOLD = new WeakHashMap<>();
    private SmartSectorNetwork() {}

    /** @param open share of the plant's circuits that run, 0 to 1 */
    public record Plant(float open) {}

    public static void register() {
        CHANNEL.registerMessage(0, Plant.class, (m, b) -> b.writeFloat(m.open), b -> new Plant(b.readFloat()), (m, c) -> {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.SmartSectorAmbience.plant(m.open)));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    /** @param state one bit for each circuit that runs, of {@code count} */
    public static void plant(ServerPlayer player, int state, int count) {
        Integer told = TOLD.put(player, state);
        if (told == null || told != state) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Plant(Integer.bitCount(state) / (float) count)); }
    }
}

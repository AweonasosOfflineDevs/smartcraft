package net.smartgo.smartcraft.network;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.DarkgoSummoning;

/** Tells clients where Darkgo's arena summoning is (phase + the game time it started); they draw everything from it. */
public final class DarkgoSummonNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "darkgo_summon"), () -> VERSION, VERSION::equals, VERSION::equals);
    private DarkgoSummonNetwork() {}

    public record State(int phase, long start) {}

    public static void register() {
        CHANNEL.registerMessage(0, State.class, (m, b) -> { b.writeVarInt(m.phase); b.writeLong(m.start); },
                b -> new State(b.readVarInt(), b.readLong()),
                (m, c) -> {
                    var phases = DarkgoSummoning.Phase.values();
                    if (m.phase >= 0 && m.phase < phases.length) c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            net.smartgo.smartcraft.client.DarkgoSummonClient.receive(phases[m.phase], m.start)));
                    c.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void broadcast(ServerLevel level, DarkgoSummoning.Phase phase, long start) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new State(phase.ordinal(), start));
    }
    public static void send(ServerPlayer player, DarkgoSummoning.Phase phase, long start) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new State(phase.ordinal(), start));
    }
}

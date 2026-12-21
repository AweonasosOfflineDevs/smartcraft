package net.smartgo.smartcraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Visuals of Alanreyes' throne fight that particles cannot do: decals on the floor (his slime trail, the 3x3 marks
 * where his threads will land, the ring where he will land from his leap), his mouth beam, and camera shakes. The
 * server decides everything; clients only draw (client/AlanreyesKingClient).
 */
public final class AlanreyesKingNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "alanreyes_rey"), () -> VERSION, VERSION::equals, VERSION::equals);
    private AlanreyesKingNetwork() {}

    /** Most decals one packet may carry: the count is read before anything is allocated. */
    private static final int MAX_DECALS = 256;
    public static final byte SLIME = 0, THREAD = 1, SLAM = 2;
    /** Decals of one kind: centres on the floor, their size in blocks, from now until the game time end (fading out over fade ticks). */
    public record Decals(byte kind, float size, long end, int fade, List<Vec3> at) {}
    /** The mouth beam, drawn between two points until the game time end. */
    public record Beam(Vec3 from, Vec3 to, long end) {}
    /** Shakes this player's camera. */
    public record Shake(float amount, int ticks) {}

    public static void register() {
        CHANNEL.registerMessage(0, Decals.class, (m, b) -> {
            b.writeByte(m.kind); b.writeFloat(m.size); b.writeLong(m.end); b.writeVarInt(m.fade);
            b.writeVarInt(m.at.size());
            for (Vec3 v : m.at) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
        }, b -> {
            byte kind = b.readByte(); float size = b.readFloat(); long end = b.readLong(); int fade = b.readVarInt();
            int n = Mth.clamp(b.readVarInt(), 0, MAX_DECALS);
            List<Vec3> at = new ArrayList<>(n);
            for (int i = 0; i < n; i++) at.add(new Vec3(b.readDouble(), b.readDouble(), b.readDouble()));
            return new Decals(kind, size, end, fade, at);
        }, (m, c) -> {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.AlanreyesKingClient.decals(m)));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Beam.class, (m, b) -> { vec(b, m.from); vec(b, m.to); b.writeLong(m.end); },
                b -> new Beam(vec(b), vec(b), b.readLong()), (m, c) -> {
                    c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.AlanreyesKingClient.beam(m)));
                    c.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2, Shake.class, (m, b) -> { b.writeFloat(m.amount); b.writeVarInt(m.ticks); },
                b -> new Shake(b.readFloat(), b.readVarInt()), (m, c) -> {
                    c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.AlanreyesKingClient.shake(m)));
                    c.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    private static void vec(FriendlyByteBuf b, Vec3 v) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
    private static Vec3 vec(FriendlyByteBuf b) { return new Vec3(b.readDouble(), b.readDouble(), b.readDouble()); }

    /** To everyone who sees this entity. */
    public static void around(Entity entity, Object message) { CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), message); }
    public static void to(ServerPlayer player, Object message) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message); }
}

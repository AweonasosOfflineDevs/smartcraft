package net.smartgo.smartcraft.ability.matias;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.smartgo.smartcraft.SmartCraft;

/** Matiasmanco's own channel: the client asks, the server checks everything and answers with the whole state. */
public final class MatiasNetwork {
    private MatiasNetwork() {}
    private static final String VERSION = "4";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "matias"), () -> VERSION, VERSION::equals, VERSION::equals);

    /** THROW: tap J (book closed). USE: tap J (book open). HOLD: J held 2 s (open the book or close it). SELECT: choose a stolen ability. */
    public enum Kind { THROW, USE, HOLD, DASH, SELECT }
    /** Client to server. arg: an ability id. */
    public record Action(Kind kind, String arg, int entity) {}
    /** Server to the owner: his whole Matiasmanco tag. */
    public record Sync(CompoundTag data) {}
    /** Server to everyone near: a player did the Paso fantasma (for the animation). */
    public record Dash(int entity) {}
    /** Server to everyone near: Darkgo's miniature sword comes out behind a player (yaw = his facing at the cast). */
    public record Sword(int entity, float yaw) {}
    /** Server to everyone near: a player's Offlinepedia is open in his hands (or put away). */
    public record Book(int entity, boolean open) {}
    /** Server to everyone near: a player opened his ultimate (the opening pose and, for him, the film shot). */
    public record UltPose(int entity) {}
    /** Server to everyone near: what his body does as he uses an ability. */
    public record Gesture(int entity, MatiasGesture gesture) {}

    public static void register() {
        CHANNEL.messageBuilder(Gesture.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeEnum(m.gesture()); })
                .decoder(b -> new Gesture(b.readVarInt(), b.readEnum(MatiasGesture.class)))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.matias.MatiasGestures.start(m.entity(), m.gesture())); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(UltPose.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeVarInt(m.entity()))
                .decoder(b -> new UltPose(b.readVarInt()))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.ability.MatiasUltCinematic.start(m.entity())); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(Action.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { b.writeEnum(m.kind()); b.writeUtf(m.arg(), 256); b.writeVarInt(m.entity()); })
                .decoder(b -> new Action(b.readEnum(Kind.class), b.readUtf(256), b.readVarInt()))
                .consumerMainThread((m, c) -> { var p = c.get().getSender(); if (p != null) MatiasActions.handle(p, m); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(Sync.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeNbt(m.data()))
                .decoder(b -> new Sync(b.readAnySizeNbt()))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.matias.MatiasClient.sync(m.data())); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(Dash.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> b.writeVarInt(m.entity()))
                .decoder(b -> new Dash(b.readVarInt()))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.matias.MatiasClient.dashed(m.entity())); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(Sword.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeFloat(m.yaw()); })
                .decoder(b -> new Sword(b.readVarInt(), b.readFloat()))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.ability.MatiasSwordFx.start(m.entity(), m.yaw())); c.get().setPacketHandled(true); })
                .add();
        CHANNEL.messageBuilder(Book.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeVarInt(m.entity()); b.writeBoolean(m.open()); })
                .decoder(b -> new Book(b.readVarInt(), b.readBoolean()))
                .consumerMainThread((m, c) -> { DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.smartgo.smartcraft.client.matias.MatiasBookHeld.set(m.entity(), m.open())); c.get().setPacketHandled(true); })
                .add();
    }
    public static void sword(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new Sword(player.getId(), player.getYRot()));
    }
    public static void book(ServerPlayer player, boolean open) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new Book(player.getId(), open));
    }
    /** Someone starts seeing him: tell them if his book is open (or no longer is: they may have left with it open). */
    public static void bookTo(ServerPlayer watcher, ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> watcher), new Book(player.getId(), MatiasData.bookOpen(player)));
    }

    public static void sync(ServerPlayer player) {
        if (player.connection == null) return;
        var data = MatiasData.root(player).copy();
        data.putLong("now", net.smartgo.smartcraft.ability.CharacterAbilities.now(player));
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Sync(data));
    }
    public static void dash(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new Dash(player.getId()));
    }
    public static void ultPose(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new UltPose(player.getId()));
    }
    public static void gesture(ServerPlayer player, MatiasGesture gesture) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new Gesture(player.getId(), gesture));
    }
    public static void send(Action action) { CHANNEL.sendToServer(action); }
}

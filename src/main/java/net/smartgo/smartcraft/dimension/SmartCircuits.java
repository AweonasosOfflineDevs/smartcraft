package net.smartgo.smartcraft.dimension;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * What the switches of one sector of the Smart Monument (valves, locks) change in it. Each switch opens a circuit: chunk
 * by chunk, from the switch outwards, its cells go from how they were built to their other state. With all of them open a
 * last circuit follows a few seconds later. It is remembered for good: chunks that load afterwards catch up. Only cells
 * still as they were built are changed, so whatever players have broken or placed stays.
 */
public abstract class SmartCircuits {
    private static final long TICK_BUDGET_NANOS = 3_000_000L;
    private final String file, key;
    /** How many switches; the last circuit has this number. Ticks between the last switch and the last circuit. */
    public final int count, delay;
    private final int reach;
    private final Set<Long> pending = new LinkedHashSet<>();
    private int countdown = -1;
    /** @param key of the messages: message.smartcraft.(key).valve, .already, .running, .circuit.(n), .start, .vault */
    protected SmartCircuits(String file, String key, int count, int delay, int reach) { this.file = file; this.key = key; this.count = count; this.delay = delay; this.reach = reach; }

    protected abstract boolean near(ChunkPos chunk);
    protected abstract Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk);
    protected abstract BlockPos middle();
    /** Where a circuit spreads from. */
    protected abstract BlockPos origin(int circuit);
    /** Sound and light of a circuit that opens. */
    protected abstract void effects(ServerLevel level, int circuit, List<ServerPlayer> players);

    public final int all() { return (1 << count) - 1; }
    public final int running() { return 1 << count; }

    public static final class Data extends SavedData {
        /** One bit for each switch, and one more for the last circuit. */
        private int open;
        /** The circuits already applied to each chunk. */
        private final Map<Long, Integer> applied = new HashMap<>();
        public static Data load(CompoundTag tag) {
            Data data = new Data();
            data.open = tag.getInt("Open");
            long[] chunks = tag.getLongArray("Chunks");
            int[] circuits = tag.getIntArray("Circuits");
            for (int i = 0; i < Math.min(chunks.length, circuits.length); i++) { data.applied.put(chunks[i], circuits[i]); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putInt("Open", open);
            List<Map.Entry<Long, Integer>> entries = new ArrayList<>(applied.entrySet());
            tag.putLongArray("Chunks", entries.stream().mapToLong(Map.Entry::getKey).toArray());
            tag.putIntArray("Circuits", entries.stream().mapToInt(Map.Entry::getValue).toArray());
            return tag;
        }
    }
    private Data data(ServerLevel level) { return level.getDataStorage().computeIfAbsent(Data::load, Data::new, file); }
    public final int state(ServerLevel level) { return data(level).open; }
    /** The circuits this chunk already has on. */
    public final int applied(ServerLevel level, ChunkPos chunk) { return data(level).applied.getOrDefault(chunk.toLong(), 0); }
    private int opened(int open) { return Integer.bitCount(open & all()); }

    public final void tell(ServerLevel level, Player player) {
        int open = data(level).open;
        player.displayClientMessage((open & running()) != 0 ? Component.translatable("message.smartcraft." + key + ".running").withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.translatable("message.smartcraft." + key + ".already", opened(open), count).withStyle(ChatFormatting.GRAY), true);
    }
    public final void open(ServerLevel level, int index) {
        Data data = data(level);
        if ((data.open & 1 << index) != 0) { return; }
        data.open |= 1 << index;
        data.setDirty();
        effects(level, index, inside(level));
        announce(level, Component.translatable("message.smartcraft." + key + ".valve", opened(data.open), count).withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("message.smartcraft." + key + ".circuit." + index).withStyle(ChatFormatting.GRAY));
        spread(level, origin(index));
        if (opened(data.open) == count) { countdown = delay; }
    }
    private void start(ServerLevel level, Data data) {
        data.open |= running();
        data.setDirty();
        announce(level, Component.translatable("message.smartcraft." + key + ".start").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.translatable("message.smartcraft." + key + ".vault").withStyle(ChatFormatting.GOLD));
        effects(level, count, inside(level));
        spread(level, origin(count));
    }
    protected static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) { player.playNotifySound(sound, SoundSource.BLOCKS, volume, pitch); }

    public final List<ServerPlayer> inside(ServerLevel level) {
        BlockPos middle = middle();
        return level.getPlayers(player -> player.distanceToSqr(middle.getX(), middle.getY(), middle.getZ()) < (double) reach * reach);
    }
    private void announce(ServerLevel level, Component title, Component subtitle) {
        for (ServerPlayer player : inside(level)) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }

    /** Queues every loaded chunk of the sector, nearest first, so the change is seen to travel. */
    private void spread(ServerLevel level, BlockPos from) {
        ChunkPos low = new ChunkPos(middle().offset(-reach, 0, -reach)), high = new ChunkPos(middle().offset(reach, 0, reach)), origin = new ChunkPos(from);
        List<ChunkPos> chunks = new ArrayList<>();
        for (int x = low.x; x <= high.x; x++) {
            for (int z = low.z; z <= high.z; z++) { ChunkPos chunk = new ChunkPos(x, z); if (near(chunk) && level.hasChunk(x, z)) { chunks.add(chunk); } }
        }
        chunks.sort(Comparator.comparingInt(chunk -> (chunk.x - origin.x) * (chunk.x - origin.x) + (chunk.z - origin.z) * (chunk.z - origin.z)));
        Set<Long> order = new LinkedHashSet<>();
        for (ChunkPos chunk : chunks) { order.add(chunk.toLong()); }
        order.addAll(pending);
        pending.clear();
        pending.addAll(order);
    }

    /** Brings one loaded chunk up to date with the circuits that are on; returns how many cells it switched. */
    public final int refresh(ServerLevel level, ChunkPos chunk) {
        Data data = data(level);
        int done = data.applied.getOrDefault(chunk.toLong(), 0), fresh = data.open & ~done, changed = 0;
        if (fresh == 0) { return 0; }
        for (var cell : cells(chunk)) {
            if ((fresh & 1 << cell.circuit()) == 0) { continue; }
            var current = level.getBlockState(cell.pos());
            if (cell.off().isAir() ? current.isAir() : current.is(cell.off().getBlock())) { level.setBlock(cell.pos(), cell.on(), 2); changed++; }
        }
        data.applied.put(chunk.toLong(), data.open);
        data.setDirty();
        return changed;
    }

    protected static ServerLevel smart(TickEvent.LevelTickEvent event) {
        return event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART) ? level : null;
    }
    protected final void loaded(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART) && event.getChunk() instanceof LevelChunk
                && near(event.getChunk().getPos())) { pending.add(event.getChunk().getPos().toLong()); }
    }
    protected final void tick(ServerLevel level) {
        if (countdown < 0 && level.getGameTime() % 20 == 0 && data(level).open == all() && !inside(level).isEmpty()) { countdown = delay; }   // the server stopped in between
        if (countdown >= 0 && countdown-- == 0) { Data data = data(level); if (data.open == all()) { start(level, data); } }
        if (pending.isEmpty()) { return; }
        long begin = System.nanoTime();
        int turns = pending.size();
        while (turns-- > 0 && System.nanoTime() - begin < TICK_BUDGET_NANOS) {
            var first = pending.iterator();
            long next = first.next();
            first.remove();
            ChunkPos chunk = new ChunkPos(next);
            if (!level.hasChunk(chunk.x, chunk.z)) { continue; }
            if (!SmartMonumentGeneration.ready(level, chunk)) { pending.add(next); continue; }   // the ring is still being completed there
            refresh(level, chunk);
        }
    }
    /** Ticks left until the last circuit, or less than 0 while it is not coming. */
    protected final int remaining() { return countdown; }
    protected final void clear() { pending.clear(); countdown = -1; }
}

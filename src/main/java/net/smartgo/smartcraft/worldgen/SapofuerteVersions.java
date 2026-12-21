package net.smartgo.smartcraft.worldgen;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Which Sapofuertes have the new plan (Piso 3 with traps, Pisos 4-5 deeper) and which keep the old one.
 *
 * <p>A Sapofuerte is planned from the world seed alone, so changing its depth would cut the old floors apart where
 * their chunks already exist. The first time the server plans a Sapofuerte after this update, it looks in the region
 * files: if any chunk of its footprint was already saved, the complex keeps the old plan; otherwise it gets the new
 * one. The answer is saved with the world, so it never changes afterwards.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SapofuerteVersions {
    private SapofuerteVersions() {}

    private static final class Saved extends SavedData {
        final Map<Long, Boolean> deep = new ConcurrentHashMap<>();
        /** The second plan (2026-12-20): more halls on Piso 4 and the new throne hall. Only for Sapofuertes not yet begun. */
        final Map<Long, Boolean> renewed = new ConcurrentHashMap<>();
        @Override public CompoundTag save(CompoundTag tag) {
            List<Long> yes = new ArrayList<>(), no = new ArrayList<>();
            deep.forEach((k, v) -> (v ? yes : no).add(k));
            tag.putLongArray("deep", yes.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("old", no.stream().mapToLong(Long::longValue).toArray());
            List<Long> ry = new ArrayList<>(), rn = new ArrayList<>();
            renewed.forEach((k, v) -> (v ? ry : rn).add(k));
            tag.putLongArray("renewed", ry.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("not_renewed", rn.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
        static Saved load(CompoundTag tag) {
            var s = new Saved();
            for (long k : tag.getLongArray("deep")) s.deep.put(k, true);
            for (long k : tag.getLongArray("old")) s.deep.put(k, false);
            for (long k : tag.getLongArray("renewed")) s.renewed.put(k, true);
            for (long k : tag.getLongArray("not_renewed")) s.renewed.put(k, false);
            return s;
        }
    }
    private static final Map<ServerLevel, Saved> DATA = new ConcurrentHashMap<>();

    /** Loaded on the server thread as the level opens, before any chunk is generated. */
    @SubscribeEvent
    public static void load(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) DATA.put(level, read(level));
    }
    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) DATA.remove(level);
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { DATA.clear(); }
    private static Saved read(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Saved::load, Saved::new, "smartcraft_sapofuerte_versions");
    }
    private static Saved data(ServerLevel level) {
        var saved = DATA.get(level);
        if (saved != null) return saved;
        if (level.getServer() == null || Thread.currentThread() != level.getServer().getRunningThread()) return null;
        return DATA.computeIfAbsent(level, SapofuerteVersions::read);
    }

    /** Whether the Sapofuerte whose stair bottom is {@code key}, at (x, z), has the new plan. */
    public static boolean deep(ServerLevel level, long key, int x, int z) {
        var saved = data(level);
        if (saved == null) return false;
        var known = saved.deep.get(key);
        if (known != null) return known;
        synchronized (saved) {
            known = saved.deep.get(key);
            if (known != null) return known;
            boolean fresh = !anyChunkSaved(level, x, z);
            saved.deep.put(key, fresh);
            saved.setDirty();
            return fresh;
        }
    }

    /**
     * Whether the Sapofuerte at {@code key} has the second plan (more halls on Piso 4, the new throne hall): decided,
     * like {@link #deep}, the first time it is planned after the update: only if none of its chunks exists yet.
     */
    public static boolean renewed(ServerLevel level, long key, int x, int z) {
        var saved = data(level);
        if (saved == null) return false;
        var known = saved.renewed.get(key);
        if (known != null) return known;
        synchronized (saved) {
            known = saved.renewed.get(key);
            if (known != null) return known;
            boolean fresh = !anyChunkSaved(level, x, z);
            saved.renewed.put(key, fresh);
            saved.setDirty();
            return fresh;
        }
    }

    /** True if any chunk under the complex (its whole footprint) is already in the region files. */
    static boolean anyChunkSaved(ServerLevel level, int x, int z) {
        Path regions;
        try {
            regions = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
        } catch (RuntimeException e) { return false; }
        if (!Files.isDirectory(regions)) return false;
        int r = SmartUndergroundDungeon.RADIUS + 2;
        int cx1 = (x - r) >> 4, cx2 = (x + r) >> 4, cz1 = (z - r) >> 4, cz2 = (z + r) >> 4;
        for (int rx = cx1 >> 5; rx <= cx2 >> 5; rx++) for (int rz = cz1 >> 5; rz <= cz2 >> 5; rz++) {
            var file = regions.resolve("r." + rx + "." + rz + ".mca");
            if (!Files.isRegularFile(file)) continue;
            try (var in = new RandomAccessFile(file.toFile(), "r")) {
                if (in.length() < 4096) continue;
                byte[] header = new byte[4096];
                in.readFully(header);
                for (int cx = Math.max(cx1, rx << 5); cx <= Math.min(cx2, (rx << 5) + 31); cx++)
                    for (int cz = Math.max(cz1, rz << 5); cz <= Math.min(cz2, (rz << 5) + 31); cz++) {
                        int i = 4 * ((cx & 31) + (cz & 31) * 32);
                        if ((header[i] | header[i + 1] | header[i + 2] | header[i + 3]) != 0) return true;
                    }
            } catch (IOException e) {
                return true; // unreadable: keep the old plan, the safe choice
            }
        }
        return false;
    }
}

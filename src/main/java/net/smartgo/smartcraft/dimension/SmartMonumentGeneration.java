package net.smartgo.smartcraft.dimension;

import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.LegacySmartMonument;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV2;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV3;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV4;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV5;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV6;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV8;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV9;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV10;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV11;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV12;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV13;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV14;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV15;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV16;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV17;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV18;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV19;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV20;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV21;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV22;
import net.smartgo.smartcraft.worldgen.LegacySmartMonumentV23;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;

/**
 * New chunks receive the ring from the smart_monument worldgen feature. This retrofit completes
 * chunks generated before that feature existed, and upgrades chunks built by older ring versions.
 * Each chunk is processed once; afterwards player edits are preserved.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartMonumentGeneration {
    public static final int VERSION = 24;
    private static final long TICK_BUDGET_NANOS = 4_000_000L;
    private static final Map<ServerLevel, Queue<ChunkPos>> pending = new ConcurrentHashMap<>();
    private static final Map<ServerLevel, Set<Long>> queued = new ConcurrentHashMap<>();
    // Chunks placed by SmartMonumentFeature during worldgen already match VERSION.
    private static final Map<ResourceKey<Level>, Set<Long>> freshChunks = new ConcurrentHashMap<>();

    public static void markFresh(ServerLevel level, ChunkPos chunk) {
        freshChunks.computeIfAbsent(level.dimension(), ignored -> ConcurrentHashMap.newKeySet()).add(chunk.toLong());
    }

    public static final class Data extends SavedData {
        private final Set<Long> generated = new HashSet<>();
        private final Set<Long> quietHangar = new HashSet<>();   // version 23: the hangar without its mission
        private final Set<Long> emptyCommand = new HashSet<>();  // version 22: Sector VIII still empty
        private final Set<Long> emptyArchive = new HashSet<>();  // version 21: Sector VII still empty
        private final Set<Long> emptyContainment = new HashSet<>();  // version 20: Sector VI still empty
        private final Set<Long> emptyFactory = new HashSet<>();  // version 19: Sector V still empty
        private final Set<Long> emptyLabs = new HashSet<>();     // version 18: Sector IV still empty
        private final Set<Long> uncoloured = new HashSet<>();    // version 17: the sectors before they had colours of their own
        private final Set<Long> emptyPrison = new HashSet<>();   // version 16: Sector III still empty
        private final Set<Long> emptyPlant = new HashSet<>();   // version 15: the hangar and the towers as now, Sector II still empty
        private final Set<Long> tiltedHangar = new HashSet<>(); // version 14: the hangar on tilted floors, the towers empty shafts
        private final Set<Long> emptySectors = new HashSet<>();  // version 13: the current ring before the hangar's interior
        private final Set<Long> narrowTowers = new HashSet<>();  // version 12: the arena, 48-wide towers on the bridges, old broken spans
        private final Set<Long> plainPlatform = new HashSet<>(); // version 11: the same ring with the old plain central platform
        private final Set<Long> lowered = new HashSet<>();     // version 10: the current ring, 400 blocks lower (Y 1136)
        private final Set<Long> steppedFine = new HashSet<>(); // version 9: circle pixelated in 12-block steps, plain deck
        private final Set<Long> pixelArt = new HashSet<>();   // version 8: smooth circle, pixel-art giant-block faces
        private final Set<Long> speckled = new HashSet<>();   // version 7: smooth circle, speckled giant-block faces
        private final Set<Long> raised = new HashSet<>();     // version 6: the older two-level ring, at Y 1536
        private final Set<Long> twoLevel = new HashSet<>();   // version 5: deepslate two-level band
        private final Set<Long> singleHall = new HashSet<>(); // version 4: one hall
        private final Set<Long> solid = new HashSet<>();      // version 3: solid band
        private final Set<Long> previous = new HashSet<>();   // version 2: narrow band
        private final Set<Long> legacy = new HashSet<>();
        public static Data load(CompoundTag tag) {
            Data data = new Data();
            int version = tag.getInt("Version");
            for (long key : tag.getLongArray("Chunks")) {
                if (version >= VERSION) { data.generated.add(key); }
                else if (version == 23) { data.quietHangar.add(key); }
                else if (version == 22) { data.emptyCommand.add(key); }
                else if (version == 21) { data.emptyArchive.add(key); }
                else if (version == 20) { data.emptyContainment.add(key); }
                else if (version == 19) { data.emptyFactory.add(key); }
                else if (version == 18) { data.emptyLabs.add(key); }
                else if (version == 17) { data.uncoloured.add(key); }
                else if (version == 16) { data.emptyPrison.add(key); }
                else if (version == 15) { data.emptyPlant.add(key); }
                else if (version == 14) { data.tiltedHangar.add(key); }
                else if (version == 13) { data.emptySectors.add(key); }
                else if (version == 12) { data.narrowTowers.add(key); }
                else if (version == 11) { data.plainPlatform.add(key); }
                else if (version == 10) { data.lowered.add(key); }
                else if (version == 9) { data.steppedFine.add(key); }
                else if (version == 8) { data.pixelArt.add(key); }
                else if (version == 7) { data.speckled.add(key); }
                else if (version == 6) { data.raised.add(key); }
                else if (version == 5) { data.twoLevel.add(key); }
                else if (version == 4) { data.singleHall.add(key); }
                else if (version == 3) { data.solid.add(key); }
                else if (version == 2) { data.previous.add(key); }
                else { data.legacy.add(key); }
            }
            for (long key : tag.getLongArray("QuietHangar")) { data.quietHangar.add(key); }
            for (long key : tag.getLongArray("EmptyCommand")) { data.emptyCommand.add(key); }
            for (long key : tag.getLongArray("EmptyArchive")) { data.emptyArchive.add(key); }
            for (long key : tag.getLongArray("EmptyContainment")) { data.emptyContainment.add(key); }
            for (long key : tag.getLongArray("EmptyFactory")) { data.emptyFactory.add(key); }
            for (long key : tag.getLongArray("EmptyLabs")) { data.emptyLabs.add(key); }
            for (long key : tag.getLongArray("Uncoloured")) { data.uncoloured.add(key); }
            for (long key : tag.getLongArray("EmptyPrison")) { data.emptyPrison.add(key); }
            for (long key : tag.getLongArray("EmptyPlant")) { data.emptyPlant.add(key); }
            for (long key : tag.getLongArray("TiltedHangar")) { data.tiltedHangar.add(key); }
            for (long key : tag.getLongArray("EmptySectors")) { data.emptySectors.add(key); }
            for (long key : tag.getLongArray("NarrowTowers")) { data.narrowTowers.add(key); }
            for (long key : tag.getLongArray("PlainPlatform")) { data.plainPlatform.add(key); }
            for (long key : tag.getLongArray("Lowered")) { data.lowered.add(key); }
            for (long key : tag.getLongArray("SteppedFine")) { data.steppedFine.add(key); }
            for (long key : tag.getLongArray("PixelArt")) { data.pixelArt.add(key); }
            for (long key : tag.getLongArray("Speckled")) { data.speckled.add(key); }
            for (long key : tag.getLongArray("Raised")) { data.raised.add(key); }
            for (long key : tag.getLongArray("TwoLevel")) { data.twoLevel.add(key); }
            for (long key : tag.getLongArray("SingleHall")) { data.singleHall.add(key); }
            for (long key : tag.getLongArray("Solid")) { data.solid.add(key); }
            for (long key : tag.getLongArray("Previous")) { data.previous.add(key); }
            for (long key : tag.getLongArray("Legacy")) { data.legacy.add(key); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("Chunks", generated.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("QuietHangar", quietHangar.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyCommand", emptyCommand.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyArchive", emptyArchive.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyContainment", emptyContainment.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyFactory", emptyFactory.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyLabs", emptyLabs.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Uncoloured", uncoloured.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyPrison", emptyPrison.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptyPlant", emptyPlant.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("TiltedHangar", tiltedHangar.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("EmptySectors", emptySectors.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("NarrowTowers", narrowTowers.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("PlainPlatform", plainPlatform.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Lowered", lowered.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("SteppedFine", steppedFine.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("PixelArt", pixelArt.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Speckled", speckled.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Raised", raised.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("TwoLevel", twoLevel.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("SingleHall", singleHall.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Solid", solid.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Previous", previous.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Legacy", legacy.stream().mapToLong(Long::longValue).toArray());
            tag.putInt("Version", VERSION);
            return tag;
        }
    }

    /** Whether the ring's blocks in this chunk are in place and up to date. */
    static boolean ready(ServerLevel level, ChunkPos chunk) { return data(level).generated.contains(chunk.toLong()); }

    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_monument");
    }

    public static boolean generateChunk(ServerLevel level, ChunkPos chunk) {
        if (!level.dimension().equals(SmartDimensionTravel.SMART) || !SmartMonument.intersectsChunk(chunk.x, chunk.z)) { return false; }
        Data data = data(level);
        if (data.generated.contains(chunk.toLong())) { return false; }
        var fresh = freshChunks.get(level.dimension());
        if (fresh != null && fresh.remove(chunk.toLong())) {
            if (data.generated.add(chunk.toLong())) { data.setDirty(); }
            return false;
        }
        if (data.quietHangar.remove(chunk.toLong())) {
            // The hangar got its ship and its controls; the rest is left alone.
            if (LegacySmartMonumentV23.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV23.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyCommand.remove(chunk.toLong())) {
            // Sector VIII got its rooms and its bridge; the rest is left alone.
            if (LegacySmartMonumentV22.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV22.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyArchive.remove(chunk.toLong())) {
            // Sector VII got its rooms, and the stairs of sectors IV to VI their first step; the rest is left alone.
            if (LegacySmartMonumentV21.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV21.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyContainment.remove(chunk.toLong())) {
            // Sector VI got its rooms; the rest is left alone.
            if (LegacySmartMonumentV20.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV20.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyFactory.remove(chunk.toLong())) {
            // Sector V got its rooms; the rest is left alone.
            if (LegacySmartMonumentV19.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV19.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyLabs.remove(chunk.toLong())) {
            // Sector IV got its rooms; the rest is left alone.
            if (LegacySmartMonumentV18.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV18.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.uncoloured.remove(chunk.toLong())) {
            // The sectors got their colours; the rest is left alone.
            if (LegacySmartMonumentV17.differs(chunk)) { var old = LegacySmartMonumentV17.chunk(chunk); upgrade(level, chunk, old, SmartMonument.blueprint(chunk)); SmartMonumentPalette.relight(level, chunk, old, SmartPlant.CIRCUITS.applied(level, chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyPrison.remove(chunk.toLong())) {
            // Sector III got its rooms; the rest is left alone.
            if (LegacySmartMonumentV16.differs(chunk)) { var old = LegacySmartMonumentV16.chunk(chunk); upgrade(level, chunk, old, SmartMonument.blueprint(chunk)); SmartMonumentPalette.relight(level, chunk, old, SmartPlant.CIRCUITS.applied(level, chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptyPlant.remove(chunk.toLong())) {
            // Sector II got its rooms; the rest is left alone.
            if (LegacySmartMonumentV15.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV15.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.tiltedHangar.remove(chunk.toLong())) {
            // The hangar was rebuilt on level floors and the towers got their insides; the rest is left alone.
            if (LegacySmartMonumentV14.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV14.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.emptySectors.remove(chunk.toLong())) {
            // Only the hangar sector's interior and the towers' are new; the rest is left alone.
            if (LegacySmartMonumentV13.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV13.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.narrowTowers.remove(chunk.toLong())) {
            // The towers widened and moved onto the sector boundaries, and the broken spans moved; the rest is left alone.
            if (LegacySmartMonumentV12.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV12.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.plainPlatform.remove(chunk.toLong())) {
            // The central platform became the combat arena, the towers and the broken spans changed; the rest is left alone.
            if (LegacySmartMonumentV11.differs(chunk)) { upgrade(level, chunk, LegacySmartMonumentV11.chunk(chunk), SmartMonument.blueprint(chunk)); }
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        // Worked out only from here on: most chunks of a recent world are the same as they were.
        var plan = SmartMonument.blueprint(chunk);
        if (data.lowered.remove(chunk.toLong())) {
            // The same ring, 400 blocks lower: clear its untouched blocks there and build it back at Y 1536.
            upgrade(level, chunk, LegacySmartMonumentV10.chunk(chunk), plan);
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        if (data.steppedFine.remove(chunk.toLong())) {
            // 12-block steps and a plain deck at Y 1136 become the 24-block steps with the deck lattice, at Y 1536.
            upgrade(level, chunk, LegacySmartMonumentV9.chunk(chunk), plan);
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        boolean v7 = data.speckled.remove(chunk.toLong());
        if (v7 || data.pixelArt.remove(chunk.toLong())) {
            // The smooth circular ring (v7 speckled faces, v8 pixel-art faces) becomes the pixelated one.
            upgrade(level, chunk, LegacySmartMonumentV8.chunk(chunk, v7), plan);
            data.generated.add(chunk.toLong());
            data.setDirty();
            return true;
        }
        data.raised.remove(chunk.toLong());
        data.twoLevel.remove(chunk.toLong());
        data.solid.remove(chunk.toLong());
        data.singleHall.remove(chunk.toLong());
        // Remove what the raised ring (v6, 400 blocks higher), the deepslate two-level (v5), single-hall (v4) and solid (v3) bands left where the
        // current band has air (v5 towers were narrower but taller in places).
        // Also for unrecorded chunks: one may have been built by an older worldgen feature and
        // unloaded before its first retrofit pass.
        removeUnused(level, chunk, LegacySmartMonumentV18.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV17.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV16.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV15.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV14.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV13.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV12.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV11.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV10.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV9.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV8.chunk(chunk, false), plan);
        removeUnused(level, chunk, LegacySmartMonumentV8.chunk(chunk, true), plan);
        removeUnused(level, chunk, LegacySmartMonumentV6.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV5.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV4.chunk(chunk), plan);
        removeUnused(level, chunk, LegacySmartMonumentV3.chunk(chunk), plan);
        if (data.previous.remove(chunk.toLong())) { removeUnused(level, chunk, LegacySmartMonumentV2.chunk(chunk), plan); }
        for (var entry : plan.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!inside(pos, chunk) || level.isOutsideBuildHeight(pos)) { continue; }
            // Preserve containers; chunks already built by worldgen need no writes at all.
            BlockState current = level.getBlockState(pos);
            if (current != entry.getValue() && level.getBlockEntity(pos) == null) { level.setBlock(pos, entry.getValue(), 2); SmartMonument.fill(level, pos, entry.getValue()); }
        }
        data.generated.add(chunk.toLong());
        data.setDirty();
        return true;
    }

    /**
     * Turns an older layout into the current one without undoing the player's work: the old layout's
     * blocks are replaced or removed only while untouched, and new blocks go only where there is air.
     */
    private static void upgrade(ServerLevel level, ChunkPos chunk, Map<BlockPos, BlockState> old, Map<BlockPos, BlockState> plan) {
        removeUnused(level, chunk, old, plan);
        for (var entry : plan.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!inside(pos, chunk) || level.isOutsideBuildHeight(pos)) { continue; }
            BlockState current = level.getBlockState(pos), was = old.get(pos);
            // What did not change between the two layouts stays as it is now: a lit anchor, an open valve.
            if (current == entry.getValue() || was == entry.getValue() || used(level, pos, current, was)) { continue; }
            if (was == null ? current.isAir() : current.is(was.getBlock())) { level.setBlock(pos, entry.getValue(), 2); SmartMonument.fill(level, pos, entry.getValue()); }
        }
    }

    /** Removes an older layout's blocks that are untouched and that the current layout does not reuse. */
    private static void removeUnused(ServerLevel level, ChunkPos chunk, Map<BlockPos, BlockState> old, Map<BlockPos, BlockState> plan) {
        for (var entry : old.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!inside(pos, chunk) || plan.containsKey(pos)) { continue; }
            BlockState current = level.getBlockState(pos);
            if (!used(level, pos, current, entry.getValue()) && current.is(entry.getValue().getBlock())) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2); }
        }
    }

    /**
     * Whether a block entity must be left alone. Furniture the ring itself placed (furnaces, lecterns, banners) goes
     * with the room it belonged to, as long as nobody has put anything in it.
     */
    private static boolean used(ServerLevel level, BlockPos pos, BlockState current, BlockState was) {
        var entity = level.getBlockEntity(pos);
        if (entity == null) { return false; }
        if (was == null || !current.is(was.getBlock())) { return true; }
        if (entity instanceof net.minecraft.world.level.block.entity.LecternBlockEntity lectern) { return lectern.hasBook(); }
        if (entity instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) { return true; }
        return entity instanceof net.minecraft.world.Container container && !container.isEmpty();
    }

    private static boolean inside(BlockPos pos, ChunkPos chunk) {
        return pos.getX() >> 4 == chunk.x && pos.getZ() >> 4 == chunk.z;
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)
                || !(event.getChunk() instanceof LevelChunk)) { return; }
        ChunkPos chunk = event.getChunk().getPos();
        if (!SmartMonument.intersectsChunk(chunk.x, chunk.z) && !LegacySmartMonument.intersectsChunk(chunk.x, chunk.z)) { return; }
        var fresh = freshChunks.get(level.dimension());
        if (fresh != null && fresh.remove(chunk.toLong())) {
            Data data = data(level);
            if (data.generated.add(chunk.toLong())) { data.setDirty(); }
            return;
        }
        // execute() can run inline during ChunkMap's incomplete FULL future and deadlock
        // when generation reads the same chunk. A level tick always occurs after that load returns.
        if (queued.computeIfAbsent(level, ignored -> ConcurrentHashMap.newKeySet()).add(chunk.toLong())) {
            pending.computeIfAbsent(level, ignored -> new ConcurrentLinkedQueue<>()).add(chunk);
        }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) { return; }
        var queue = pending.get(level);
        if (queue == null || queue.isEmpty()) { return; }
        var keys = queued.get(level);
        long start = System.nanoTime();
        // Work through the backlog within a small time budget, so flying past the ring never
        // leaves chunks behind that unloaded before their turn.
        while (System.nanoTime() - start < TICK_BUDGET_NANOS) {
            ChunkPos chunk = queue.poll();
            if (chunk == null) { break; }
            if (keys != null) { keys.remove(chunk.toLong()); }
            if (!level.hasChunkAt(chunk.getWorldPosition())) { continue; }
            Data data = data(level);
            if (data.legacy.remove(chunk.toLong())) {
                for (var entry : LegacySmartMonument.blueprint().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (inside(pos, chunk) && level.getBlockEntity(pos) == null && level.getBlockState(pos).is(entry.getValue().getBlock())) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                data.setDirty();
            }
            generateChunk(level, chunk);
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            pending.remove(level); queued.remove(level); freshChunks.remove(level.dimension());
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        pending.clear(); queued.clear(); freshChunks.clear();
    }
}

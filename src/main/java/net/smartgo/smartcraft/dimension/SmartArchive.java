package net.smartgo.smartcraft.dimension;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartStarBlock;
import net.smartgo.smartcraft.block.custom.SmartTomeBlock;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SilentKeeper;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorSeven;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Archive of the Offline, Sector VII of the Smart Monument. Four tomes are missing from the Great Book: one opens when
 * the stars on the planetarium's floor are those of its sky, one when somebody gives a song back without a mistake, one
 * lies in a hall whose keepers hear everything, and one in the middle of a maze of shelves.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartArchive {
    private SmartArchive() {}
    /** The song's notes at first and at last, ticks from one note to the next and that each one shines, and ticks it waits for an answer. */
    public static final int FIRST = 3, LAST = 5, BEAT = 14, SHINES = 9, WAITS = 240;
    private static final float[] PITCH = {0.7F, 0.84F, 1, 1.26F, 1.5F};
    private static final String KEEPER = "SmartcraftKeeper";
    /** Ticks until a keeper that was killed is back, and how near somebody has to be for them to be there at all. */
    private static final int RETURNS = 12000, WAKE = 56;

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_archive", "archive", SmartMonumentSectorSeven.TOMES, 60, 300) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorSeven.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorSeven.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorSeven.middle(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? middle() : SmartMonumentSectorSeven.tome(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.ENCHANT, at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, 200, 0.6, 1, 0.6, 1);
            level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 30, 0.3, 0.6, 0.3, 0.06);
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.ENCHANTMENT_TABLE_USE, 1, circuit == count ? 0.8F : 0.7F);
                if (circuit != count) { sound(player, SoundEvents.BOOK_PAGE_TURN, 1, 0.6F); }
            }
            if (circuit == SmartMonumentSectorSeven.SILENCE) { for (SilentKeeper keeper : keepers(level)) { fade(level, keeper); } }
        }
    };

    private static boolean here(ServerLevel level) { return level.dimension().equals(SmartDimensionTravel.SMART); }
    public static boolean has(ServerLevel level, int tome) { return (CIRCUITS.state(level) & 1 << tome) != 0; }
    /** Which of the archive's tomes this block is, or -1. */
    public static int tome(ServerLevel level, BlockPos pos) { return here(level) ? SmartMonumentSectorSeven.tomeAt(pos) : -1; }
    public static void turn(ServerLevel level, BlockPos pos, boolean open) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_TOME.get())) { level.setBlock(pos, state.setValue(SmartTomeBlock.OPEN, open), 3); }
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1, open ? 0.8F : 0.5F);
    }
    private static void recover(ServerLevel level, int index) { turn(level, SmartMonumentSectorSeven.tome(index), true); CIRCUITS.open(level, index); }
    /** Somebody lays a hand on a tome that is still shut: two of them open there and then, the others have to be earned. */
    public static void touch(ServerLevel level, int index, Player player) {
        if (has(level, index)) { recover(level, index); return; }
        switch (index) {
            case SmartMonumentSectorSeven.STARS -> say(player, "stars", ChatFormatting.AQUA);
            case SmartMonumentSectorSeven.MEMORY -> { if (song.isEmpty()) { sing(level, player); } }
            default -> recover(level, index);
        }
    }
    private static void say(Player player, String what, ChatFormatting colour) { player.displayClientMessage(Component.translatable("message.smartcraft.archive." + what).withStyle(colour), true); }
    private static void shine(ServerLevel level, BlockPos pos, boolean on) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_STAR.get()) && state.getValue(SmartStarBlock.LIT) != on) { level.setBlock(pos, state.setValue(SmartStarBlock.LIT, on), 3); }
    }
    private static void note(ServerLevel level, BlockPos pos, float pitch) {
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.RECORDS, 1.6F, pitch);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 4, 0.15, 0.1, 0.15, 0.03);
    }

    /** Somebody touches a star: one of the sky's, one of the voices, or any other. */
    public static void star(ServerLevel level, BlockPos pos) {
        if (here(level)) {
            for (int i = 0; i < SmartMonumentSectorSeven.SKY; i++) { if (SmartMonumentSectorSeven.star(i).equals(pos)) { constellation(level, pos, i); return; } }
            for (int i = 0; i < SmartMonumentSectorSeven.VOICES; i++) { if (SmartMonumentSectorSeven.voice(i).equals(pos)) { answer(level, i); return; } }
        }
        boolean on = !level.getBlockState(pos).getValue(SmartStarBlock.LIT);
        shine(level, pos, on);
        note(level, pos, on ? 1.2F : 0.8F);
    }

    // ---------------------------------------------------------------- the stars

    private static void constellation(ServerLevel level, BlockPos pos, int index) {
        if (has(level, SmartMonumentSectorSeven.STARS)) { note(level, pos, 1); return; }
        boolean on = !level.getBlockState(pos).getValue(SmartStarBlock.LIT);
        shine(level, pos, on);
        note(level, pos, on ? 0.8F + index * 0.1F : 0.6F);
        for (int i = 0; i < SmartMonumentSectorSeven.SKY; i++) {
            var state = level.getBlockState(SmartMonumentSectorSeven.star(i));
            if (!state.is(ModBlocks.SMART_STAR.get()) || state.getValue(SmartStarBlock.LIT) != SmartMonumentSectorSeven.shines(i)) { return; }
        }
        recover(level, SmartMonumentSectorSeven.STARS);
    }

    // ---------------------------------------------------------------- the song

    /** The notes so far; empty when nobody is at it. While it sings, {@code at} is the note it is on; then it is -1 and {@code given} counts the answer. */
    private static final List<Integer> song = new ArrayList<>();
    private static int at = -1, given, clock;
    /** The note that shines and for how long still. */
    private static int lit = -1, glow;
    public static List<Integer> song() { return List.copyOf(song); }
    public static boolean listening() { return !song.isEmpty() && at < 0; }

    private static void sing(ServerLevel level, Player player) {
        for (int i = 0; i < FIRST; i++) { more(level); }
        begin(level);
        say(player, "listen", ChatFormatting.AQUA);
    }
    private static void more(ServerLevel level) {
        int next = level.random.nextInt(SmartMonumentSectorSeven.VOICES);
        if (!song.isEmpty() && song.get(song.size() - 1) == next) { next = (next + 1) % SmartMonumentSectorSeven.VOICES; }
        song.add(next);
    }
    private static void begin(ServerLevel level) { at = 0; given = 0; clock = -BEAT; dark(level); }
    private static void dark(ServerLevel level) { for (int i = 0; i < SmartMonumentSectorSeven.VOICES; i++) { shine(level, SmartMonumentSectorSeven.voice(i), false); } lit = -1; }
    private static void ring(ServerLevel level, int voice) {
        if (lit >= 0) { shine(level, SmartMonumentSectorSeven.voice(lit), false); }
        lit = voice; glow = SHINES;
        shine(level, SmartMonumentSectorSeven.voice(voice), true);
        note(level, SmartMonumentSectorSeven.voice(voice), PITCH[voice]);
    }
    private static void forget(ServerLevel level) { song.clear(); at = -1; given = 0; clock = 0; dark(level); }
    private static List<ServerPlayer> audience(ServerLevel level) { Vec3 stage = Vec3.atCenterOf(SmartMonumentSectorSeven.tome(SmartMonumentSectorSeven.MEMORY)); return level.getPlayers(player -> player.position().distanceTo(stage) < 28); }
    /** One tick of the song. */
    public static void perform(ServerLevel level) {
        if (lit >= 0 && --glow <= 0) { shine(level, SmartMonumentSectorSeven.voice(lit), false); lit = -1; }
        if (song.isEmpty()) { return; }
        if (at < 0) { if (++clock > WAITS) { forget(level); audience(level).forEach(player -> say(player, "forgotten", ChatFormatting.GRAY)); } return; }
        if (++clock < 0 || clock % BEAT != 0) { return; }
        if (at < song.size()) { ring(level, song.get(at++)); return; }
        at = -1; clock = 0;
        audience(level).forEach(player -> say(player, "answer", ChatFormatting.YELLOW));
    }
    private static void answer(ServerLevel level, int voice) {
        if (!song.isEmpty() && at >= 0) { return; }   // it is still singing
        ring(level, voice);
        if (song.isEmpty()) { return; }
        clock = 0;
        if (song.get(given) != voice) {
            forget(level);
            level.playSound(null, SmartMonumentSectorSeven.voice(voice), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.RECORDS, 1.6F, 0.5F);
            audience(level).forEach(player -> say(player, "wrong", ChatFormatting.RED));
            return;
        }
        if (++given < song.size()) { return; }
        if (song.size() >= LAST) { forget(level); recover(level, SmartMonumentSectorSeven.MEMORY); return; }
        more(level); at = 0; given = 0; clock = -BEAT * 2;
    }

    // ---------------------------------------------------------------- the silence

    private static final long[] back = new long[SmartMonumentSectorSeven.KEEPERS];
    private static int number(LivingEntity one) { return one instanceof SilentKeeper && one.getPersistentData().contains(KEEPER) ? one.getPersistentData().getInt(KEEPER) : -1; }
    private static List<SilentKeeper> keepers(ServerLevel level) { return level.getEntitiesOfClass(SilentKeeper.class, SmartMonumentSectorSeven.quiet().inflate(24, 12, 24), keeper -> keeper.isAlive() && number(keeper) >= 0); }
    private static void fade(ServerLevel level, SilentKeeper keeper) {
        level.sendParticles(ParticleTypes.ENCHANT, keeper.getX(), keeper.getY() + 2, keeper.getZ(), 60, 0.4, 1, 0.4, 0.6);
        keeper.discard();
    }
    /** Puts back the keepers that are missing, until their tome is recovered. */
    public static void watch(ServerLevel level) {
        // One that was asleep in an unloaded chunk when the tome was recovered goes too.
        if (has(level, SmartMonumentSectorSeven.SILENCE)) { keepers(level).forEach(keeper -> fade(level, keeper)); return; }
        if (level.getDifficulty() == Difficulty.PEACEFUL) { return; }
        AABB hall = SmartMonumentSectorSeven.quiet();
        if (level.getPlayers(player -> !player.isSpectator() && hall.inflate(WAKE - 32, 4, WAKE - 32).intersects(player.getBoundingBox())).isEmpty()) { return; }
        var there = keepers(level);
        for (int i = 0; i < SmartMonumentSectorSeven.KEEPERS; i++) {
            int index = i;
            BlockPos post = SmartMonumentSectorSeven.post(i);
            if (level.getGameTime() < back[i] || there.stream().anyMatch(keeper -> number(keeper) == index)) { continue; }
            // All of the hall has to be there: one of them could be asleep in a part of it that is not.
            if (!loaded(level, hall) || !level.getPlayers(player -> !player.isSpectator() && player.blockPosition().closerThan(post, 10)).isEmpty()) { continue; }
            post(level, i);
        }
    }
    private static boolean loaded(ServerLevel level, AABB hall) {
        ChunkPos low = new ChunkPos(BlockPos.containing(hall.minX, 0, hall.minZ)), high = new ChunkPos(BlockPos.containing(hall.maxX, 0, hall.maxZ));
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { if (!level.hasChunk(x, z) || !level.areEntitiesLoaded(ChunkPos.asLong(x, z)) || !SmartMonumentGeneration.ready(level, new ChunkPos(x, z))) { return false; } } }
        return true;
    }
    public static SilentKeeper post(ServerLevel level, int index) {
        return SmartPrison.release(level, ModEntities.SILENT_KEEPER.get(), SmartMonumentSectorSeven.post(index), keeper -> {
            keeper.getPersistentData().putInt(KEEPER, index);
            keeper.setPersistenceRequired();
            keeper.restrictTo(SmartMonumentSectorSeven.post(index), 26);
        });
    }
    /** How far away a noise can be heard, in blocks; 0 when it cannot. */
    public static int loudness(GameEvent event, GameEvent.Context context) {
        if (event == GameEvent.STEP || event == GameEvent.HIT_GROUND) {
            var one = context.sourceEntity();
            if (one == null || context.affectedState() != null && context.affectedState().is(BlockTags.DAMPENS_VIBRATIONS)) { return 0; }
            return one.isSteppingCarefully() ? 0 : event == GameEvent.HIT_GROUND ? 16 : one.isSprinting() ? 20 : 11;
        }
        return event == GameEvent.EXPLODE ? 32 : event == GameEvent.PROJECTILE_LAND || event == GameEvent.BLOCK_DESTROY || event == GameEvent.BLOCK_PLACE || event == GameEvent.EAT || event == GameEvent.DRINK
                || event == GameEvent.BLOCK_OPEN || event == GameEvent.CONTAINER_OPEN || event == GameEvent.PROJECTILE_SHOOT || event == GameEvent.ENTITY_DAMAGE || event == GameEvent.ENTITY_ROAR || event == GameEvent.INSTRUMENT_PLAY ? 18 : 0;
    }
    /** Whatever the keepers can hear: what players do, and what they throw. A thrown thing gives away where it lands, not who threw it. */
    @SubscribeEvent public static void noise(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getContext().sourceEntity() == null) { return; }
        var source = event.getContext().sourceEntity();
        boolean thrown = source instanceof Projectile;
        if (!(source instanceof Player player ? !player.isSpectator() && !player.isCreative() : thrown)) { return; }
        int far = loudness(event.getVanillaEvent(), event.getContext());
        if (far == 0) { return; }
        Vec3 place = event.getEventPosition();
        for (SilentKeeper keeper : level.getEntitiesOfClass(SilentKeeper.class, AABB.ofSize(place, far * 2, 10, far * 2), one -> one.position().distanceTo(place) <= far)) { keeper.hear(place, thrown ? null : (LivingEntity) source); }
    }
    @SubscribeEvent public static void died(LivingDeathEvent event) {
        int index = number(event.getEntity());
        if (index >= 0 && index < back.length && event.getEntity().level() instanceof ServerLevel level) { back[index] = level.getGameTime() + RETURNS; }
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        perform(level);
        if (level.getGameTime() % 40 == 0) { watch(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); song.clear(); at = -1; lit = -1; clock = 0; given = 0; java.util.Arrays.fill(back, 0); }
}

package net.smartgo.smartcraft.dimension;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SmartGuardian;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorFive;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Guardian Factory, Sector V of the Smart Monument. While somebody is in the room of one of its three production lines,
 * it turns out guardians, a few at a time, until its breaker is pulled; then those it made fall apart. The foundry's
 * breaker is past burners that come on by turns, the assembly's at the end of a belt that runs the other way, and the
 * armoury's will not move until the armoured guardian in front of it has fallen. With the three pulled, the Titan opens.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartFactory {
    private SmartFactory() {}
    /** Ticks between two guardians of a line, and how many of its own may be about at once. */
    public static final int EVERY = 160, MOST = 4;
    /** Burners: ticks of a whole turn, how long each half burns, and how long before it smokes. */
    public static final int TURN = 70, BURN = 26, WARN = 12;
    private static final int ARMOURY = 2;
    private static final String LINE = "SmartcraftLine";

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_factory", "factory", SmartMonumentSectorFive.LINES, 60, 300) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorFive.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorFive.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorFive.middle(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? middle() : SmartMonumentSectorFive.breaker(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 40, 1, 1, 1, 0.05);
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.WARDEN_EMERGE : SoundEvents.BEACON_DEACTIVATE, 1, 0.6F);
                sound(player, circuit == 0 ? SoundEvents.LAVA_EXTINGUISH : SoundEvents.PISTON_CONTRACT, 1, 0.5F);
            }
        }
    };

    /** Whether the armoured guardian has fallen: once is enough. */
    public static final class Guard extends SavedData {
        private boolean fallen;
        public static Guard load(CompoundTag tag) { Guard guard = new Guard(); guard.fallen = tag.getBoolean("Fallen"); return guard; }
        @Override public CompoundTag save(CompoundTag tag) { tag.putBoolean("Fallen", fallen); return tag; }
    }
    private static Guard guard(ServerLevel level) { return level.getDataStorage().computeIfAbsent(Guard::load, Guard::new, "smartcraft_factory_guard"); }

    /** Which of the factory's breakers this block is, or -1. */
    public static int breaker(ServerLevel level, BlockPos pos) { return level.dimension().equals(SmartDimensionTravel.SMART) ? SmartMonumentSectorFive.breakerAt(pos) : -1; }
    public static boolean stopped(ServerLevel level, int line) { return (CIRCUITS.state(level) & 1 << line) != 0; }
    /** Whether a breaker is still protected. In peaceful there is nobody to do it. */
    public static boolean guarded(ServerLevel level, int line) { return line == ARMOURY && level.getDifficulty() != Difficulty.PEACEFUL && !guard(level).fallen; }
    /** Which line made a mob, or -1. */
    public static int line(net.minecraft.world.entity.Entity entity) { return entity.getPersistentData().contains(LINE) ? entity.getPersistentData().getInt(LINE) : -1; }

    /** Stops a line for good; the guardians it made fall apart. */
    public static void stop(ServerLevel level, int line) {
        CIRCUITS.open(level, line);
        for (SmartGuardian guardian : made(level, line)) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, guardian.getX(), guardian.getY() + 1, guardian.getZ(), 15, 0.4, 0.6, 0.4, 0.02);
            level.playSound(null, guardian.blockPosition(), SoundEvents.IRON_GOLEM_DEATH, SoundSource.HOSTILE, 0.7F, 0.6F);
            guardian.discard();
        }
    }
    private static List<SmartGuardian> made(ServerLevel level, int line) { return level.getEntitiesOfClass(SmartGuardian.class, SmartMonumentSectorFive.room(line).inflate(40), guardian -> guardian.isAlive() && line(guardian) == line); }

    /** One more guardian from a line, unless it has enough about; returns it, or null. */
    public static SmartGuardian produce(ServerLevel level, int line) {
        if (stopped(level, line) || level.getDifficulty() == Difficulty.PEACEFUL || made(level, line).stream().filter(guardian -> !guardian.heavy()).count() >= MOST) { return null; }
        var hatches = SmartMonumentSectorFive.hatches(line);
        BlockPos at = hatches.get(level.random.nextInt(hatches.size()));
        if (!running(level, at)) { return null; }
        SmartGuardian guardian = SmartPrison.release(level, ModEntities.SMART_GUARDIAN.get(), at, mob -> mob.getPersistentData().putInt(LINE, line));
        level.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 20, 0.6, 0.8, 0.6, 0.03);
        level.playSound(null, at, SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 1.5F, 0.6F);
        return guardian;
    }
    private static boolean running(ServerLevel level, BlockPos at) { return level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)) && SmartMonumentGeneration.ready(level, new ChunkPos(at)); }
    /** The armoured guardian at its post, unless it is about or has fallen; returns it, or null. */
    public static SmartGuardian post(ServerLevel level) {
        BlockPos at = SmartMonumentSectorFive.post();
        if (!guarded(level, ARMOURY) || stopped(level, ARMOURY) || !running(level, at)) { return null; }
        for (SmartGuardian guardian : made(level, ARMOURY)) { if (guardian.heavy()) { return guardian; } }
        return SmartPrison.release(level, ModEntities.SMART_GUARDIAN.get(), at, mob -> { mob.getPersistentData().putInt(LINE, ARMOURY); mob.makeHeavy(); mob.setPersistenceRequired(); mob.restrictTo(at, 22); });
    }

    @SubscribeEvent public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof SmartGuardian guardian && guardian.heavy() && line(guardian) == ARMOURY && guardian.level() instanceof ServerLevel level && level.dimension().equals(SmartDimensionTravel.SMART)) {
            guard(level).fallen = true;
            guard(level).setDirty();
        }
    }

    /** Whether a burner of this phase is on at this time. */
    public static boolean burns(long time, int phase) { return Math.floorMod(time + (long) phase * TURN / 2, TURN) < BURN; }
    private static void burners(ServerLevel level, long time) {
        for (var jet : SmartMonumentSectorFive.jets()) {
            double x = jet.pos().getX() + 0.5, y = jet.pos().getY(), z = jet.pos().getZ() + 0.5;
            if (burns(time, jet.phase())) {
                level.sendParticles(ParticleTypes.FLAME, x, y + 0.1, z, 0, 0, 1, 0, 0.32);
                level.sendParticles(ParticleTypes.FLAME, x, y + 1.2, z, 3, 0.2, 0.8, 0.2, 0.02);
                for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(jet.pos()).expandTowards(0, 3, 0), other -> !(other instanceof SmartGuardian))) { scorch(near); }
                if (Math.floorMod(time, 8) == 0 && jet.pos().getX() == SmartMonumentSectorFive.breaker(0).getX()) { level.playSound(null, jet.pos(), SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.35F, 0.5F); }
            } else if (burns(time + WARN, jet.phase())) { level.sendParticles(ParticleTypes.SMOKE, x, y + 0.1, z, 2, 0.2, 0.1, 0.2, 0.02); }
        }
    }
    static void scorch(LivingEntity near) { if (near.hurt(near.damageSources().inFire(), 5)) { near.setSecondsOnFire(4); } }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        long time = level.getGameTime();
        if (time % 2 != 0) { return; }
        for (int line = 0; line < SmartMonumentSectorFive.LINES; line++) {
            if (line > 0 && time % 20 != 0 || stopped(level, line)) { continue; }
            AABB room = SmartMonumentSectorFive.room(line);
            var inside = level.getPlayers(player -> !player.isSpectator() && player.isAlive() && room.intersects(player.getBoundingBox()));
            if (inside.isEmpty()) { continue; }
            if (line == 0) { burners(level, time); }
            if (time % 20 != 0) { continue; }
            if (line == ARMOURY) { post(level); }
            if (time % 40 == 0) { for (ServerPlayer player : inside) { player.playNotifySound(time % 80 == 0 ? SoundEvents.PISTON_EXTEND : SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25F, 0.5F); } }
            // One line after another, so they do not all come at once.
            if ((time + line * 40L) % EVERY == 0) { produce(level, line); }
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); }
}

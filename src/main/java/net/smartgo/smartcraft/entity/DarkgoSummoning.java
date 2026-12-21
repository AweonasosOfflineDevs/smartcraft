package net.smartgo.smartcraft.entity;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.network.DarkgoSummonNetwork;
import net.smartgo.smartcraft.worldgen.SmartMonument;

/**
 * Darkgo's summoning in the monument arena (docs/darkgo.md, "Invocación en la arena"). A Darkgo head placed on the
 * resonator at the centre of the arena ({@link SmartMonument#CORE_MARKER}) fires a beam at the cube planet above; the
 * planet explodes and Darkgo descends from where it was, onto the arena, and the fight starts. The planet stays gone
 * for the whole fight and reassembles when Darkgo dies or is removed; then he can be summoned again. One summoning at
 * a time. The spawn egg still works anywhere, apart from this.
 *
 * State lives in the Smart level's saved data, so a restart mid-ritual resumes it; clients get every change through
 * {@link DarkgoSummonNetwork} and draw the beam, the shaking, the debris and the planet's absence from it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class DarkgoSummoning {
    private DarkgoSummoning() {}

    public enum Phase { IDLE, RITUAL, FIGHT, REFORM }

    // ---------------------------------------------------------------- timeline (ticks from the head being placed)
    /** The beam climbs from the head to the planet. */
    public static final int BEAM_TICKS = 80;
    /** The beam holds on the planet, which shakes harder and harder, until it explodes. */
    public static final int EXPLODE_TICK = 120;
    /** Debris flies out for this long after the explosion. */
    public static final int DEBRIS_TICKS = 100;
    /** Darkgo appears where the planet's centre was and descends at {@link #DESCENT_SPEED} blocks a tick. */
    public static final int APPEAR_TICK = 140;
    public static final double DESCENT_SPEED = 1.6;
    /** After the fight the planet grows back over this long. */
    public static final int REFORM_TICKS = 120;
    /** Darkgo gone from a loaded arena this long (without dying where we could see it) also ends the fight. */
    private static final int MISSING_TICKS = 30 * 20;

    public static final BlockPos HEAD = SmartMonument.CORE_MARKER.above();
    private static final String SUMMONED_TAG = "smartcraft_arena_darkgo";

    // ---------------------------------------------------------------- saved state
    private static final class Data extends SavedData {
        Phase phase = Phase.IDLE;
        long start;
        @Nullable UUID darkgo;
        boolean exploded;
        int missing;
        static Data load(CompoundTag tag) {
            Data d = new Data();
            try { d.phase = Phase.valueOf(tag.getString("Phase")); } catch (IllegalArgumentException e) { d.phase = Phase.IDLE; }
            d.start = tag.getLong("Start");
            if (tag.hasUUID("Darkgo")) d.darkgo = tag.getUUID("Darkgo");
            d.exploded = tag.getBoolean("Exploded");
            return d;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            tag.putString("Phase", phase.name());
            tag.putLong("Start", start);
            if (darkgo != null) tag.putUUID("Darkgo", darkgo);
            tag.putBoolean("Exploded", exploded);
            return tag;
        }
    }
    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Data::load, Data::new, "smartcraft_darkgo_summoning");
    }

    public static Phase phase(ServerLevel level) { return data(level).phase; }

    private static void set(ServerLevel level, Data d, Phase phase) {
        d.phase = phase; d.start = level.getGameTime(); d.missing = 0;
        if (phase == Phase.IDLE || phase == Phase.RITUAL) { d.darkgo = null; d.exploded = false; }
        d.setDirty();
        DarkgoSummonNetwork.broadcast(level, d.phase, d.start);
    }

    // ---------------------------------------------------------------- triggers
    @SubscribeEvent public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return;
        if (!event.getPlacedBlock().is(ModBlocks.DARKGO.get()) || !event.getPos().equals(HEAD)) return;
        if (!level.getBlockState(HEAD.below()).is(ModBlocks.SMART_RESONATOR.get())) return;
        Data d = data(level);
        if (d.phase != Phase.IDLE) {
            // Already summoned, or the planet is still reassembling: the head stays in the hand.
            event.setCanceled(true);
            if (event.getEntity() instanceof Player player)
                player.displayClientMessage(Component.literal(d.phase == Phase.REFORM ? "El planeta todavía se está rearmando." : "Darkgo ya fue invocado.")
                        .withStyle(ChatFormatting.DARK_RED), true);
            return;
        }
        start(level);
    }

    /** Starts the ritual as if a head had just been placed (the head is put there if missing). For /darkgo invocar. */
    public static boolean start(ServerLevel level) {
        Data d = data(level);
        if (d.phase != Phase.IDLE) return false;
        if (!level.getBlockState(HEAD).is(ModBlocks.DARKGO.get())) level.setBlock(HEAD, ModBlocks.DARKGO.get().defaultBlockState(), 3);
        set(level, d, Phase.RITUAL);
        level.playSound(null, HEAD, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 6F, .5F);
        level.playSound(null, HEAD, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 8F, .6F);
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(Vec3.atCenterOf(HEAD)) < 400 * 400)
                p.displayClientMessage(Component.literal("La cabeza de Darkgo despierta…").withStyle(ChatFormatting.DARK_RED), true);
        return true;
    }

    /** Puts everything back as it was: planet whole, no summoning (for /darkgo planeta). Darkgo himself is left alone. */
    public static void reset(ServerLevel level) {
        Data d = data(level);
        set(level, d, Phase.IDLE);
    }

    // ---------------------------------------------------------------- the sequence
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || !level.dimension().equals(SmartDimensionTravel.SMART)) return;
        Data d = data(level);
        if (d.phase == Phase.IDLE) return;
        long t = level.getGameTime() - d.start;
        switch (d.phase) {
            case RITUAL -> ritual(level, d, t);
            case FIGHT -> watchFight(level, d);
            case REFORM -> { if (t >= REFORM_TICKS) { set(level, d, Phase.IDLE); level.playSound(null, SmartMonument.CENTER, SoundEvents.BEACON_POWER_SELECT, SoundSource.AMBIENT, 30F, .5F); } }
            default -> {}
        }
    }

    private static void ritual(ServerLevel level, Data d, long t) {
        if (!level.isLoaded(HEAD)) return; // nobody near: wait
        Vec3 head = Vec3.atCenterOf(HEAD), planet = Vec3.atCenterOf(SmartMonument.CENTER);
        if (!d.exploded) {
            // Taking the head away before the planet blows stops the ritual.
            if (!level.getBlockState(HEAD).is(ModBlocks.DARKGO.get())) { set(level, d, Phase.IDLE); return; }
            if (t % 4 == 0) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, head.x, head.y, head.z, 6, .3, .3, .3, .02);
            if (t == BEAM_TICKS) level.playSound(null, BlockPos.containing(planet), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 40F, .5F);
            if (t > BEAM_TICKS && t % 10 == 0) level.playSound(null, HEAD, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.HOSTILE, 6F, .5F + (t - BEAM_TICKS) / 80F);
            if (t >= EXPLODE_TICK) explode(level, d, head, planet);
            return;
        }
        Darkgo darkgo = d.darkgo == null ? null : level.getEntity(d.darkgo) instanceof Darkgo g ? g : null;
        if (d.darkgo == null && t >= APPEAR_TICK) {
            darkgo = ModEntities.DARKGO.get().create(level);
            if (darkgo == null) { set(level, d, Phase.REFORM); return; }
            darkgo.moveTo(planet.x, planet.y, planet.z, 0, 0);
            darkgo.finalizeSpawn(level, level.getCurrentDifficultyAt(HEAD), MobSpawnType.MOB_SUMMONED, null, null);
            darkgo.getPersistentData().putBoolean(SUMMONED_TAG, true);
            darkgo.setNoAi(true); darkgo.setNoGravity(true); darkgo.setInvulnerable(true);
            if (!level.addFreshEntity(darkgo)) { set(level, d, Phase.REFORM); return; }
            d.darkgo = darkgo.getUUID(); d.setDirty();
            level.playSound(null, BlockPos.containing(planet), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 40F, .5F);
        }
        if (darkgo == null) return; // not loaded yet (e.g. right after a restart)
        double y = Math.max(head.y - .5, planet.y - (t - APPEAR_TICK) * DESCENT_SPEED);
        darkgo.setPos(head.x, y, head.z);
        darkgo.setDeltaMovement(0, -DESCENT_SPEED, 0);
        darkgo.setYRot(darkgo.getYRot() + 6); darkgo.yBodyRot = darkgo.getYRot(); darkgo.yHeadRot = darkgo.getYRot();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, head.x, y + 1, head.z, 8, .4, .8, .4, .01);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, head.x, y + 1, head.z, 3, .3, .6, .3, .01);
        if (y <= head.y - .5) land(level, d, darkgo, head);
    }

    private static void explode(ServerLevel level, Data d, Vec3 head, Vec3 planet) {
        d.exploded = true; d.setDirty();
        // The head is spent.
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.DARKGO.get().defaultBlockState()), head.x, head.y, head.z, 40, .3, .3, .3, .1);
        level.setBlock(HEAD, Blocks.AIR.defaultBlockState(), 3);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, planet.x, planet.y, planet.z, 30, 60, 60, 60, 0);
        level.sendParticles(ParticleTypes.FLASH, planet.x, planet.y, planet.z, 6, 20, 20, 20, 0);
        level.playSound(null, BlockPos.containing(planet), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 80F, .4F);
        level.playSound(null, HEAD, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 10F, .5F);
        level.playSound(null, HEAD, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 30F, .6F);
        for (int i = 0; i < 6; i++) visualBolt(level, head.add(level.random.nextGaussian() * 30, 0, level.random.nextGaussian() * 30));
        DarkgoSummonNetwork.broadcast(level, d.phase, d.start);
    }

    private static void land(ServerLevel level, Data d, Darkgo darkgo, Vec3 head) {
        darkgo.setNoAi(false); darkgo.setNoGravity(false); darkgo.setInvulnerable(false);
        darkgo.setDeltaMovement(Vec3.ZERO);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, head.x, head.y, head.z, 3, 2, 0, 2, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, head.x, head.y, head.z, 120, 6, .3, 6, .15);
        level.playSound(null, HEAD, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 8F, .6F);
        level.playSound(null, HEAD, SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 8F, .5F);
        visualBolt(level, head);
        // The landing shoves everyone back (no damage, no blocks broken).
        for (Player p : level.getEntitiesOfClass(Player.class, darkgo.getBoundingBox().inflate(10))) {
            Vec3 away = p.position().subtract(head).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
            p.push(away.normalize().x * 1.4, .5, away.normalize().z * 1.4);
            p.hurtMarked = true;
        }
        set(level, d, Phase.FIGHT);
        d.darkgo = darkgo.getUUID();
        d.setDirty();
    }

    private static void visualBolt(ServerLevel level, Vec3 at) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at.x, at.y, at.z);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    // ---------------------------------------------------------------- the fight's end
    private static void watchFight(ServerLevel level, Data d) {
        if (d.darkgo == null) { set(level, d, Phase.REFORM); return; }
        if (level.getEntity(d.darkgo) != null) { d.missing = 0; return; }
        // Not around: only counts while the arena is loaded (he would be saved with an unloaded chunk otherwise).
        if (level.isLoaded(HEAD) && ++d.missing >= MISSING_TICKS) set(level, d, Phase.REFORM);
    }

    @SubscribeEvent public static void removed(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Darkgo darkgo)) return;
        var reason = darkgo.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return; // unloaded with its chunk: the fight goes on later
        if (!level.dimension().equals(SmartDimensionTravel.SMART)) return;
        Data d = data(level);
        if (darkgo.getUUID().equals(d.darkgo) && (d.phase == Phase.FIGHT || d.phase == Phase.RITUAL)) {
            set(level, d, Phase.REFORM);
            level.playSound(null, SmartMonument.CENTER, SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 30F, .6F);
        }
    }

    // ---------------------------------------------------------------- client sync on arrival
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { sync(event.getEntity()); }
    @SubscribeEvent public static void changed(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event.getEntity()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { sync(event.getEntity()); }
    private static void sync(Player player) {
        if (!(player instanceof ServerPlayer sp)) return;
        ServerLevel smart = sp.server.getLevel(SmartDimensionTravel.SMART);
        if (smart == null) return;
        Data d = data(smart);
        DarkgoSummonNetwork.send(sp, d.phase, d.start);
    }
}

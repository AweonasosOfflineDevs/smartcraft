package net.smartgo.smartcraft.dimension;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.custom.SmartLockBlock;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorThree;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Prison, Sector III of the Smart Monument. Three jailers, stronger versions of Guneitor, DavidSleepo and AngelWD, each
 * guard one key: the yard's, the Pit's and isolation's. Each key opens a lock that takes away a part of the grates
 * ({@link SmartCircuits}); with the three open, so does the way down to the last cell.
 *
 * A jailer appears at their post when somebody comes near, and only while their lock is shut. If the key gets lost, they
 * are back after {@link #RETURN_TICKS}.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartPrison {
    private SmartPrison() {}
    public static final int RETURN_TICKS = 20 * 60 * 10;
    private static final int WAKE = 32, LEASH = 40;
    private static final String TAG = "SmartcraftJailer", INMATE = "SmartcraftInmate";

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_prison", "prison", SmartMonumentSectorThree.LOCKS, 40, 300) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorThree.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorThree.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorThree.middle(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? SmartMonumentSectorThree.lock(2) : SmartMonumentSectorThree.lock(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 40, 1, 1, 1, 0.05);
            for (ServerPlayer player : players) {
                sound(player, SoundEvents.CHAIN_BREAK, 1, 0.5F);
                sound(player, SoundEvents.PISTON_CONTRACT, 1, 0.5F);
                if (circuit == count) { sound(player, SoundEvents.WARDEN_EMERGE, 1, 0.6F); }
            }
        }
    };

    /** Which of the prison's locks this block is, or -1. */
    public static int lock(ServerLevel level, BlockPos pos) { return level.dimension().equals(SmartDimensionTravel.SMART) ? SmartMonumentSectorThree.lockAt(pos) : -1; }

    // ---------------------------------------------------------------- jailers

    public static final class Jailers extends SavedData {
        private final UUID[] alive = new UUID[SmartMonumentSectorThree.LOCKS];
        /** Game time at which each one may be back; 0 when they never fell. */
        private final long[] back = new long[SmartMonumentSectorThree.LOCKS];
        public static Jailers load(CompoundTag tag) {
            Jailers data = new Jailers();
            for (int i = 0; i < data.alive.length; i++) { if (tag.hasUUID("Alive" + i)) { data.alive[i] = tag.getUUID("Alive" + i); } data.back[i] = tag.getLong("Back" + i); }
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            for (int i = 0; i < alive.length; i++) { if (alive[i] != null) { tag.putUUID("Alive" + i, alive[i]); } tag.putLong("Back" + i, back[i]); }
            return tag;
        }
    }
    private static Jailers jailers(ServerLevel level) { return level.getDataStorage().computeIfAbsent(Jailers::load, Jailers::new, "smartcraft_jailers"); }
    /** Which jailer a mob is, or -1. */
    public static int jailer(net.minecraft.world.entity.Entity entity) { return entity.getPersistentData().contains(TAG) ? entity.getPersistentData().getInt(TAG) : -1; }

    /** Whether a mob is one of the Prison's: a jailer, or somebody let out of a cell. The ring lets no others in ({@link net.smartgo.smartcraft.entity.DarkgoSummonEvents}). */
    public static boolean belongs(net.minecraft.world.entity.Entity entity) { return jailer(entity) >= 0 || entity.getPersistentData().getBoolean(INMATE); }
    /** Counts somebody among the ring's own, before they join it: nobody else may appear there. */
    public static void admit(net.minecraft.world.entity.Entity entity) { entity.getPersistentData().putBoolean(INMATE, true); }
    /** Lets somebody out of a cell. */
    public static <T extends Mob> void release(ServerLevel level, EntityType<T> type, BlockPos pos) { release(level, type, pos, mob -> {}); }
    /** The same, with something done to them first; returns them, or null. Also how the other sectors let theirs into the ring. */
    public static <T extends Mob> T release(ServerLevel level, EntityType<T> type, BlockPos pos, java.util.function.Consumer<T> setup) {
        return type.spawn(level, null, mob -> { mob.getPersistentData().putBoolean(INMATE, true); setup.accept(mob); }, pos, MobSpawnType.TRIGGERED, false, false);
    }

    private static void watch(ServerLevel level) {
        for (int i = 0; i < SmartMonumentSectorThree.LOCKS; i++) {
            BlockPos post = SmartMonumentSectorThree.post(i);
            if (level.getDifficulty() == Difficulty.PEACEFUL || (CIRCUITS.state(level) & 1 << i) != 0) { continue; }
            if (level.getPlayers(player -> !player.isSpectator() && player.blockPosition().closerThan(post, WAKE)).isEmpty()) { continue; }
            if (!level.areEntitiesLoaded(ChunkPos.asLong(post)) || !SmartMonumentGeneration.ready(level, new ChunkPos(post))) { continue; }
            summon(level, i);
        }
    }
    /** Puts jailer {@code index} at their post unless they are already about or have fallen lately; returns them, or null. */
    public static Mob summon(ServerLevel level, int index) {
        Jailers data = jailers(level);
        BlockPos post = SmartMonumentSectorThree.post(index);
        if (data.alive[index] != null && level.getEntity(data.alive[index]) instanceof Mob mob && mob.isAlive()) {
            if (!mob.blockPosition().closerThan(post, LEASH)) { mob.teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5); }
            return mob;
        }
        if (level.getGameTime() < data.back[index]) { return null; }
        EntityType<? extends Mob> type = index == 0 ? ModEntities.SMART_ZOMBIE.get() : index == 1 ? ModEntities.SMART_SKELETON.get() : ModEntities.SMART_CREEPER.get();
        Mob mob = type.create(level);
        if (mob == null) { return null; }
        mob.moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(post), MobSpawnType.EVENT, null, null);
        if (mob.getVehicle() != null) { mob.stopRiding(); }
        if (mob instanceof Zombie zombie) { zombie.setBaby(false); }
        base(mob, Attributes.MAX_HEALTH, new double[]{120, 90, 110}[index]);
        base(mob, Attributes.ARMOR, 10); base(mob, Attributes.KNOCKBACK_RESISTANCE, 0.6); base(mob, Attributes.FOLLOW_RANGE, 32);
        if (index == 0) { base(mob, Attributes.ATTACK_DAMAGE, 6); base(mob, Attributes.MOVEMENT_SPEED, 0.27); }
        mob.setHealth(mob.getMaxHealth());
        mob.setCustomName(Component.translatable("message.smartcraft.prison.jailer." + index).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        mob.restrictTo(post, 24);
        mob.getPersistentData().putInt(TAG, index);
        data.alive[index] = mob.getUUID();
        data.setDirty();
        if (!level.addFreshEntity(mob)) { data.alive[index] = null; return null; }
        level.playSound(null, post, SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 3, 0.5F);
        return mob;
    }
    private static void base(Mob mob, Attribute attribute, double value) { var instance = mob.getAttribute(attribute); if (instance != null) { instance.setBaseValue(value); } }

    @SubscribeEvent public static void died(LivingDeathEvent event) {
        int index = jailer(event.getEntity());
        if (index < 0 || !(event.getEntity().level() instanceof ServerLevel level)) { return; }
        Jailers data = jailers(level);
        if (!event.getEntity().getUUID().equals(data.alive[index])) { return; }
        data.alive[index] = null;
        data.back[index] = level.getGameTime() + RETURN_TICKS;
        data.setDirty();
        ItemEntity key = new ItemEntity(level, event.getEntity().getX(), event.getEntity().getY() + 0.5, event.getEntity().getZ(), new ItemStack(SmartLockBlock.key(index)));
        key.setUnlimitedLifetime();
        key.setGlowingTag(true);
        level.addFreshEntity(key);
    }
    /** One that was given up for lost and replaced does not come back beside the new one. */
    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.loadedFromDisk()) { return; }
        int index = jailer(event.getEntity());
        if (index >= 0 && level.dimension().equals(SmartDimensionTravel.SMART)) {
            if (!event.getEntity().getUUID().equals(jailers(level).alive[index])) { event.setCanceled(true); }
            else if (event.getEntity() instanceof Mob mob) { mob.restrictTo(SmartMonumentSectorThree.post(index), 24); }
        }
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        if (level.getGameTime() % 20 == 0) { watch(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); }
}

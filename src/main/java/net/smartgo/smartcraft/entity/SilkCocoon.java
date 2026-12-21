package net.smartgo.smartcraft.entity;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Alanreyes' silk cocoon (Piso 3): it wraps a player in the Capullera. Inside, they cannot walk, jump or reach anything
 * but the silk: every blow they land on it tears it a little, and a friend outside tears it faster. Arrows stick in the
 * silk but still hurt whoever is inside, and everything hurts them less while it lasts. Not saved with the world.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public class SilkCocoon extends Entity {
    private static final EntityDataAccessor<Integer> OCCUPANT = SynchedEntityData.defineId(SilkCocoon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TORN = SynchedEntityData.defineId(SilkCocoon.class, EntityDataSerializers.FLOAT);
    /** Players wrapped right now (server), to soften the damage they take. */
    private static final Map<UUID, SilkCocoon> WRAPPED = new HashMap<>();
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { WRAPPED.clear(); }

    @Nullable private UUID occupant;
    private float torn;
    private long lastOwnHit = -100, lastTear = -100;
    /** Blows of the one inside it takes to burst; mending: the silk knits back while nobody tears it (the throne's). */
    private float hitsNeeded = AlanreyesBalance.COCOON_HITS;
    private boolean mends;
    /** Client: ticks of the shake after a hit. */
    public int shake;

    public SilkCocoon(EntityType<? extends SilkCocoon> type, Level level) { super(type, level); }

    @Override protected void defineSynchedData() {
        entityData.define(OCCUPANT, -1);
        entityData.define(TORN, 0F);
    }

    /** Wraps this player (already standing where the cocoon is). */
    public void wrap(ServerPlayer player) { wrap(player, AlanreyesBalance.COCOON_HITS, false); }
    /**
     * Wraps this player in a tougher silk: hitsNeeded of their own blows (a friend's counts COCOON_FRIEND_HIT), and if
     * mends, it knits back COCOON_MEND per tick once nobody has torn it for COCOON_MEND_AFTER ticks.
     */
    public void wrap(ServerPlayer player, float hitsNeeded, boolean mends) {
        this.hitsNeeded = hitsNeeded; this.mends = mends;
        occupant = player.getUUID();
        entityData.set(OCCUPANT, player.getId());
        WRAPPED.put(occupant, this);
        Darkgo.root(player, true);
    }

    /** Client and server: the entity id of the player inside, or -1. */
    public int occupantId() { return entityData.get(OCCUPANT); }
    /** 0 (whole) .. 1 (about to burst). */
    public float torn() { return entityData.get(TORN); }

    /** Whether this player is wrapped in a cocoon right now (server). */
    public static boolean wrapped(Player player) {
        var cocoon = WRAPPED.get(player.getUUID());
        return cocoon != null && !cocoon.isRemoved();
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) { if (shake > 0) shake--; return; }
        var player = occupant == null ? null : ((ServerLevel) level()).getPlayerByUUID(occupant);
        if (!(player instanceof ServerPlayer inside) || !inside.isAlive() || inside.isSpectator() || inside.level() != level()) { free(null, false); return; }
        // Held in place: if they slip (lag, knockback) they are put back in the middle.
        if (inside.distanceToSqr(getX(), inside.getY(), getZ()) > 0.3 * 0.3 || inside.getY() > getY() + 0.6)
            inside.connection.teleport(getX(), getY(), getZ(), inside.getYRot(), inside.getXRot());
        inside.fallDistance = 0;
        if (mends && torn > 0 && level().getGameTime() - lastTear > AlanreyesBalance.COCOON_MEND_AFTER) {
            torn = Math.max(0, torn - AlanreyesBalance.COCOON_MEND);
            entityData.set(TORN, torn);
        }
        if (tickCount % 10 == 0) inside.displayClientMessage(progress(), true);
    }

    private Component progress() {
        int bars = 10, done = Math.round(torn * bars);
        return Component.literal("¡Golpea el capullo para salir!  ").withStyle(ChatFormatting.WHITE)
                .append(Component.literal("█".repeat(done)).withStyle(ChatFormatting.GREEN))
                .append(Component.literal("█".repeat(bars - done)).withStyle(ChatFormatting.DARK_GRAY));
    }

    /**
     * Blows: from the player inside, one tear per blow (spamming does not help, a blow counts at most every few ticks);
     * from another player, a bigger tear. Arrows and other projectiles stick in the silk and hurt the one inside.
     */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || isInvulnerableTo(source)) return false;
        var by = source.getEntity();
        if (by instanceof Player player && source.getDirectEntity() == player) {
            boolean own = player.getUUID().equals(occupant);
            if (own) {
                long now = level().getGameTime();
                if (now - lastOwnHit < AlanreyesBalance.COCOON_HIT_EVERY) return false;
                lastOwnHit = now;
            }
            tear(own ? 1F / hitsNeeded : AlanreyesBalance.COCOON_FRIEND_HIT / hitsNeeded, player);
            return true;
        }
        if (source.getDirectEntity() instanceof Projectile && occupant != null
                && ((ServerLevel) level()).getPlayerByUUID(occupant) instanceof ServerPlayer inside) {
            inside.hurt(source, amount);
            return true;
        }
        return false;
    }

    private void tear(float amount, Player by) {
        torn = Math.min(1, torn + amount);
        lastTear = level().getGameTime();
        entityData.set(TORN, torn);
        level().broadcastEntityEvent(this, (byte) 4);
        level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.WOOL_HIT, SoundSource.PLAYERS, 1, 0.8F + random.nextFloat() * 0.3F);
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                getX(), getY() + 1.1, getZ(), 8, 0.3, 0.5, 0.3, 0.05);
        if (torn >= 1) free(by, true);
    }

    @Override public void handleEntityEvent(byte id) {
        if (id == 4) shake = 6; else super.handleEntityEvent(id);
    }

    /** The silk bursts (or the player is gone): they can move again. */
    private void free(@Nullable Player by, boolean burst) {
        if (occupant != null) {
            WRAPPED.remove(occupant, this);
            var player = ((ServerLevel) level()).getPlayerByUUID(occupant);
            if (player != null) {
                Darkgo.root(player, false);
                if (burst) player.displayClientMessage(Component.literal("¡Rompiste el capullo!").withStyle(ChatFormatting.GREEN), true);
            }
        }
        if (burst) {
            level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 1.4F, 0.7F);
            ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                    getX(), getY() + 1.1, getZ(), 50, 0.45, 0.8, 0.45, 0.1);
        }
        occupant = null;
        discard();
    }

    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide && occupant != null) {
            WRAPPED.remove(occupant, this);
            var player = ((ServerLevel) level()).getPlayerByUUID(occupant);
            if (player != null) Darkgo.root(player, false);
        }
        super.remove(reason);
    }

    /** Everything hurts less inside the silk. */
    @SubscribeEvent
    public static void softened(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && wrapped(player)) event.setAmount(event.getAmount() * AlanreyesBalance.COCOON_DAMAGE);
    }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isAttackable() { return true; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 64 * 64; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}

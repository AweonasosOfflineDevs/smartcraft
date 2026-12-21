package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A copy of Darkgo in phase 3 (client/DarkgoGhostRenderer draws his model): the Rollback's checkpoint (red, see-through,
 * frozen, with a countdown; CHECKPOINT_HITS player blows break it) or one of the Copias corruptas (looks just like him
 * but casts no shadow; one hit breaks it), or the black shadow that punches a player who fled the arena back into it
 * (DarkgoArena; untouchable, gone at its end time). Darkgo moves and times them; they are never saved and go with him.
 */
public class DarkgoGhost extends Entity {
    public static final byte CHECKPOINT = 0, COPY = 1, SHADOW = 2;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(DarkgoGhost.class, EntityDataSerializers.BYTE);
    /** Animation shown (DarkgoAnim ordinal + 1, 0 none) and the game time it started (low 31 bits). */
    private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(DarkgoGhost.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIM_START = SynchedEntityData.defineId(DarkgoGhost.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HITS = SynchedEntityData.defineId(DarkgoGhost.class, EntityDataSerializers.INT);
    @Nullable private Darkgo owner;
    private long end;

    public DarkgoGhost(EntityType<? extends DarkgoGhost> type, Level level) { super(type, level); noPhysics = true; }

    static DarkgoGhost spawn(ServerLevel level, Darkgo owner, byte kind, Vec3 at, float yaw, int hits, long end) {
        DarkgoGhost g = ModEntities.DARKGO_GHOST.get().create(level);
        if (g == null) return null;
        g.owner = owner; g.end = end;
        g.entityData.set(KIND, kind);
        g.entityData.set(HITS, hits);
        g.moveTo(at.x, at.y, at.z, yaw, 0);
        g.setYHeadRot(yaw);
        level.addFreshEntity(g);
        return g;
    }

    @Override protected void defineSynchedData() {
        entityData.define(KIND, CHECKPOINT);
        entityData.define(ANIM, 0);
        entityData.define(ANIM_START, 0);
        entityData.define(HITS, 1);
    }
    public byte kind() { return entityData.get(KIND); }
    public int hitsLeft() { return entityData.get(HITS); }
    @Nullable public DarkgoAnim anim() { int v = entityData.get(ANIM); return v <= 0 || v > DarkgoAnim.values().length ? null : DarkgoAnim.values()[v - 1]; }
    /** Seconds into the animation (client side, for the renderer). */
    public float animSeconds(float partial) { return (((int)(level().getGameTime() & 0x7FFFFFFF)) - entityData.get(ANIM_START) + partial) / 20F; }
    void setAnim(@Nullable DarkgoAnim anim) {
        entityData.set(ANIM, anim == null ? 0 : anim.ordinal() + 1);
        entityData.set(ANIM_START, (int)(level().getGameTime() & 0x7FFFFFFF));
    }
    void place(Vec3 at, float yaw) { moveTo(at.x, at.y, at.z, yaw, 0); setYHeadRot(yaw); }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (owner == null || owner.isRemoved() || !owner.isAlive()) { discard(); return; }
        if (kind() == SHADOW) {
            ServerLevel server = (ServerLevel) level();
            server.sendParticles(DarkgoPhaseTwo.BLACK, getX(), getY() + 1, getZ(), 3, .3, .8, .3, .01);
            if (level().getGameTime() >= end) {
                server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 16, .3, .7, .3, .02);
                server.sendParticles(DarkgoPhaseTwo.BLACK, getX(), getY() + 1, getZ(), 20, .35, .8, .35, .05);
                discard();
            }
            return;
        }
        if (kind() == CHECKPOINT && tickCount % 5 == 0) {
            int left = Math.max(0, Mth.ceil((end - level().getGameTime()) / 20F));
            setCustomName(Component.literal("⟲ " + left + " s   " + "■".repeat(hitsLeft())).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            setCustomNameVisible(true);
            ((ServerLevel) level()).sendParticles(Darkgo.DARK, getX(), getY() + 1, getZ(), 2, .3, .8, .3, .01);
        }
    }

    /** Any blow from a player: a copy breaks; the checkpoint loses one of its hits. */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) return false;
        if (kind() == SHADOW || !(source.getEntity() instanceof Player p) || p.isSpectator()) return false;
        if (kind() == COPY) { shatter(); return true; }
        int left = hitsLeft() - 1;
        entityData.set(HITS, left);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.5F, .6F + .1F * left);
        ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.2, getZ(), 12, .3, .5, .3, .3);
        if (left <= 0) {
            shatter();
            if (owner != null) owner.p3.checkpointBroken(this);
        }
        return true;
    }
    /** Bursts into red and black pixels. */
    void shatter() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RED_CONCRETE.defaultBlockState()), getX(), getY() + 1, getZ(), 40, .3, .7, .3, .2);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACK_CONCRETE.defaultBlockState()), getX(), getY() + 1, getZ(), 30, .3, .7, .3, .2);
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.2F, .5F);
        }
        discard();
    }

    @Override public boolean isPickable() { return !isRemoved() && kind() != SHADOW; }
    @Override public boolean isAttackable() { return kind() != SHADOW; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return new ClientboundAddEntityPacket(this); }
}

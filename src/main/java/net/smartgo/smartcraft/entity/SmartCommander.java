package net.smartgo.smartcraft.entity;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Smart commander, who defends the bridge of the ring (Sector VIII, {@link net.smartgo.smartcraft.dimension.SmartCommand}).
 * Besides its lance it has three orders, each with a warning: a beam along a line it draws first, a bombardment where
 * circles light up on the floor, and two drones. At half its health it shuts itself in a shield until its four guard
 * drones have fallen.
 */
public class SmartCommander extends Monster {
    public static final int NONE = 0, BEAM = 1, BOMBARD = 2, CALL = 3, SHIELD = 4;
    /** Ticks the beam aims for (it stops turning a little before), that it burns, and that the bombs take to fall. */
    public static final int BEAM_AIM = 34, BEAM_LOCK = 12, BEAM_BURN = 14, FALL = 32;
    public static final double BEAM_LONG = 34, BEAM_WIDE = 1.1, BLAST = 2.8;
    private static final float BEAM_HURT = 12, BLAST_HURT = 13;
    /** Drones it may have about, ticks its shield lasts at most, and ticks alone after which it recovers. */
    private static final int MOST = 2, GUARDS = 4, SHIELD_MOST = 1200, ALONE = 300;
    private static final EntityDataAccessor<Integer> ORDER = SynchedEntityData.defineId(SmartCommander.class, EntityDataSerializers.INT);
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private int clock, rest = 60, alone, last;
    private boolean guarded;
    private Vec3 heading = Vec3.ZERO;
    private final List<Vec3> marks = new ArrayList<>();
    private final List<SentinelDrone> drones = new ArrayList<>();
    private final java.util.Set<Integer> burnt = new java.util.HashSet<>();
    private float raised, raisedBefore;

    public SmartCommander(EntityType<? extends SmartCommander> type, Level level) { super(type, level); xpReward = 120; setMaxUpStep(1); }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 420).add(Attributes.ATTACK_DAMAGE, 14).add(Attributes.ARMOR, 12).add(Attributes.ARMOR_TOUGHNESS, 6)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1).add(Attributes.FOLLOW_RANGE, 48);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, SentinelDrone.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(ORDER, NONE); }
    /** What it is doing besides fighting with its lance. */
    public int order() { return entityData.get(ORDER); }
    public List<Vec3> marks() { return List.copyOf(marks); }
    public List<SentinelDrone> drones() { drones.removeIf(drone -> !drone.isAlive()); return List.copyOf(drones); }

    /** Starts one of its orders against somebody. */
    public void begin(int order, @Nullable LivingEntity prey) {
        entityData.set(ORDER, order);
        clock = 0;
        getNavigation().stop();
        Vec3 at = prey == null ? position().add(getLookAngle().scale(6)) : prey.position();
        switch (order) {
            case BEAM -> { heading = flat(at.subtract(position())); burnt.clear(); playSound(SoundEvents.BEACON_POWER_SELECT, 2, 0.6F); }
            case BOMBARD -> {
                marks.clear();
                marks.add(at);
                Vec3 ahead = prey == null ? Vec3.ZERO : prey.getDeltaMovement().multiply(14, 0, 14);
                for (int i = 0; i < 6; i++) { double turn = Math.PI * i / 3 + random.nextDouble() * 0.6, far = 4 + random.nextDouble() * 5; marks.add(at.add(ahead).add(Math.cos(turn) * far, 0, Math.sin(turn) * far)); }
                playSound(SoundEvents.RAID_HORN.value(), 40, 1.4F);
            }
            case CALL -> { call(MOST - drones().size()); playSound(SoundEvents.BELL_BLOCK, 2, 0.6F); }
            case SHIELD -> { guarded = true; call(GUARDS); playSound(SoundEvents.WARDEN_ROAR, 2, 1.2F); }
            default -> {}
        }
    }
    private static Vec3 flat(Vec3 way) { Vec3 flat = way.multiply(1, 0, 1); return flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize(); }
    private void call(int n) {
        if (!(level() instanceof ServerLevel level)) { return; }
        for (int i = 0; i < n; i++) {
            double turn = Math.PI * 2 * i / Math.max(1, n) + 0.4;
            BlockPos at = BlockPos.containing(getX() + Math.cos(turn) * 5, getY() + 5, getZ() + Math.sin(turn) * 5);
            if (!level.noCollision(ModEntities.SENTINEL_DRONE.get().getAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5))) { at = blockPosition().above(4); }
            SentinelDrone drone = ModEntities.SENTINEL_DRONE.get().create(level);
            if (drone == null) { continue; }
            drone.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, getYRot(), 0);
            drone.restrictTo(hasRestriction() ? getRestrictCenter().above(4) : at, 26);
            drone.setTarget(getTarget());
            net.smartgo.smartcraft.dimension.SmartPrison.admit(drone);
            if (!level.addFreshEntity(drone)) { continue; }
            drones.add(drone);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, drone.getX(), drone.getY() + 0.4, drone.getZ(), 20, 0.3, 0.3, 0.3, 0.1);
        }
    }
    private void end(int pause) { entityData.set(ORDER, NONE); rest = pause; clock = 0; marks.clear(); }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity prey = getTarget();
        if (prey != null && hasRestriction() && prey.distanceToSqr(Vec3.atCenterOf(getRestrictCenter())) > 44 * 44) { setTarget(null); prey = null; }
        if (prey == null || !prey.isAlive()) {
            // Left alone it recovers, and starts again from the beginning.
            if (++alone == ALONE) { setHealth(getMaxHealth()); guarded = false; dismiss(); if (order() != NONE) { end(60); } }
        } else { alone = 0; }
        if (order() == NONE) {
            if (rest > 0) { rest--; }
            if (prey == null) { return; }
            if (!guarded && getHealth() <= getMaxHealth() / 2) { begin(SHIELD, prey); return; }
            if (rest > 0) { return; }
            int next = last == BEAM ? BOMBARD : last == BOMBARD && drones().size() < MOST ? CALL : BEAM;
            last = next;
            begin(next, prey);
        }
    }
    private void dismiss() { for (SentinelDrone drone : drones()) { drone.discard(); } drones.clear(); }
    /** Its orders run here and not with the rest of its mind, which stops while it cannot move. */
    @Override public void aiStep() {
        super.aiStep();
        bar.setProgress(getHealth() / getMaxHealth());
        if (!(level() instanceof ServerLevel level) || !isAlive() || order() == NONE) { return; }
        clock++;
        switch (order()) {
            case BEAM -> beam(level);
            case BOMBARD -> bombard(level);
            case CALL -> { if (clock >= 20) { end(70); } }
            case SHIELD -> shield(level);
            default -> {}
        }
    }
    private void face(Vec3 way) { float turn = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90; setYRot(turn); yBodyRot = turn; setYHeadRot(turn); }
    private void beam(ServerLevel level) {
        LivingEntity prey = getTarget();
        if (clock < BEAM_AIM - BEAM_LOCK && prey != null) { heading = flat(prey.position().subtract(position())); }
        face(heading);
        Vec3 from = position().add(0, 1.3, 0), to = from.add(heading.scale(BEAM_LONG));
        if (clock < BEAM_AIM) { if (clock % 2 == 0) { SentinelDrone.line(level, from, to, SentinelDrone.THIN, 0.8); } return; }
        if (clock == BEAM_AIM) { playSound(SoundEvents.WARDEN_SONIC_BOOM, 2, 1.3F); }
        for (double height : new double[]{-0.4, 0.2, 0.8}) { SentinelDrone.line(level, from.add(0, height, 0), to.add(0, height, 0), SentinelDrone.THICK, 0.8); }
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(2), this::enemy)) {
            Vec3 way = near.position().subtract(position()).multiply(1, 0, 1);
            double along = way.dot(heading), aside = way.subtract(heading.scale(along)).length();
            if (along > 0 && along < BEAM_LONG && aside < BEAM_WIDE + near.getBbWidth() / 2 && near.getY() < getY() + 2.6 && near.getY() + near.getBbHeight() > getY() && burnt.add(near.getId())) { near.hurt(damageSources().mobAttack(this), BEAM_HURT); near.setSecondsOnFire(3); }
        }
        if (clock >= BEAM_AIM + BEAM_BURN) { end(70); }
    }
    private boolean enemy(LivingEntity other) { return other != this && other.isAlive() && !(other instanceof SentinelDrone) && !(other instanceof SmartCommander); }
    private void bombard(ServerLevel level) {
        for (Vec3 mark : marks) {
            if (clock % 3 == 0) { for (int i = 0; i < 14; i++) { double turn = Math.PI * i / 7; level.sendParticles(SentinelDrone.THICK, mark.x + Math.cos(turn) * BLAST, mark.y + 0.15, mark.z + Math.sin(turn) * BLAST, 1, 0, 0, 0, 0); } }
            if (clock > FALL - 10) { level.sendParticles(ParticleTypes.FLAME, mark.x, mark.y + (FALL - clock) * 1.2, mark.z, 6, 0.15, 0.4, 0.15, 0.01); }
        }
        if (clock < FALL) { return; }
        for (Vec3 mark : marks) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, mark.x, mark.y + 0.5, mark.z, 1, 0, 0, 0, 0);
            level.playSound(null, mark.x, mark.y, mark.z, SoundEvents.GENERIC_EXPLODE, getSoundSource(), 1.4F, 1.1F);
            for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(mark, BLAST * 2, 5, BLAST * 2), this::enemy)) {
                if (Math.hypot(near.getX() - mark.x, near.getZ() - mark.z) < BLAST && near.hurt(damageSources().mobAttack(this), BLAST_HURT)) { near.push(0, 0.4, 0); near.hurtMarked = true; }
            }
        }
        end(60);
    }
    private void shield(ServerLevel level) {
        if (clock % 4 == 0) { for (int i = 0; i < 20; i++) { double turn = Math.PI * i / 10 + clock * 0.05, high = random.nextDouble() * 3.4; level.sendParticles(SentinelDrone.THICK, getX() + Math.cos(turn) * 1.7, getY() + high, getZ() + Math.sin(turn) * 1.7, 1, 0, 0, 0, 0); } }
        for (SentinelDrone drone : drones()) { if (clock % 10 == 0) { SentinelDrone.line(level, position().add(0, 1.8, 0), drone.position().add(0, 0.4, 0), SentinelDrone.THIN, 1); } }
        if (!drones().isEmpty() && clock < SHIELD_MOST) { return; }
        playSound(SoundEvents.GLASS_BREAK, 2, 0.6F); playSound(SoundEvents.BEACON_DEACTIVATE, 2, 0.8F);
        end(40);
    }
    public boolean shielded() { return order() == SHIELD; }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (shielded() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!level().isClientSide) {
                playSound(SoundEvents.SHIELD_BLOCK, 1, 0.7F);
                if (source.getEntity() instanceof Player player) { player.displayClientMessage(Component.translatable("message.smartcraft.command.shield").withStyle(net.minecraft.ChatFormatting.RED), true); }
            }
            return false;
        }
        return super.hurt(source, amount);
    }
    @Override public boolean isImmobile() { return super.isImmobile() || order() != NONE; }
    @Override public boolean doHurtTarget(Entity target) { boolean hit = super.doHurtTarget(target); if (hit) { playSound(SoundEvents.TRIDENT_HIT, 1.2F, 0.6F); } return hit; }
    @Override public void die(DamageSource source) { super.die(source); if (!level().isClientSide) { dismiss(); } }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return true; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Guarded", guarded);
        if (hasRestriction()) { BlockPos at = getRestrictCenter(); tag.putIntArray("Post", new int[]{at.getX(), at.getY(), at.getZ(), (int) getRestrictRadius()}); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        guarded = tag.getBoolean("Guarded");
        int[] post = tag.getIntArray("Post");
        if (post.length == 4) { restrictTo(new BlockPos(post[0], post[1], post[2]), post[3]); }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) { raisedBefore = raised; raised = Mth.approach(raised, order() == NONE ? 0 : 1, 0.12F); }
    }
    /** Client: how far into the gesture of its order it is, 0 to 1. */
    public float raised(float partialTick) { return Mth.lerp(partialTick, raisedBefore, raised); }

    @Override public boolean isPushedByFluid() { return false; }
    @Override public float getVoicePitch() { return 0.6F; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.VINDICATOR_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.NETHERITE_BLOCK_HIT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.WITHER_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.ARMOR_EQUIP_NETHERITE, 0.7F, 0.6F); }
}

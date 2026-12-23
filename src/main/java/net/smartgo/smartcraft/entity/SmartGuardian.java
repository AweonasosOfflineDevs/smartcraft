package net.smartgo.smartcraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Smart guardian, made by the lines of the Guardian Factory ({@link net.smartgo.smartcraft.dimension.SmartFactory}):
 * slow, hard and fire-proof. The armoured one is half as big again and, every few seconds, lifts both arms for a second
 * and strikes the ground: that hurts everybody close who is standing on it.
 */
public class SmartGuardian extends Monster {
    public static final float HEAVY_SCALE = 1.55F;
    /** Ticks with the arms up before the blow: the time there is to get away or to jump. */
    public static final int WINDUP = 22;
    private static final int REST = 100;
    private static final double REACH = 5.5;
    private static final float SLAM_DAMAGE = 12;
    private static final EntityDataAccessor<Boolean> HEAVY = SynchedEntityData.defineId(SmartGuardian.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> RAISING = SynchedEntityData.defineId(SmartGuardian.class, EntityDataSerializers.BOOLEAN);
    private int windup, rest = REST / 2;
    /** Client: how far up the arms are, 0 to 1, now and a tick ago. */
    private float arms, armsBefore;

    public SmartGuardian(EntityType<? extends SmartGuardian> type, Level level) { super(type, level); xpReward = 8; }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 50).add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.ARMOR, 8)
                .add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.FOLLOW_RANGE, 28);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(HEAVY, false); entityData.define(RAISING, false); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) { super.onSyncedDataUpdated(key); if (HEAVY.equals(key)) { refreshDimensions(); } }
    @Override public EntityDimensions getDimensions(Pose pose) { return heavy() ? super.getDimensions(pose).scale(HEAVY_SCALE) : super.getDimensions(pose); }

    public boolean heavy() { return entityData.get(HEAVY); }
    /** Whether its arms are up, about to strike the ground. */
    public boolean raising() { return entityData.get(RAISING); }
    /** Makes this one armoured, with full health. */
    public void makeHeavy() {
        entityData.set(HEAVY, true);
        base(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 160); base(Attributes.ARMOR, 14); base(Attributes.ATTACK_DAMAGE, 13);
        base(Attributes.MOVEMENT_SPEED, 0.22); base(Attributes.KNOCKBACK_RESISTANCE, 1);
        setHealth(getMaxHealth());
        xpReward = 40;
    }
    private void base(net.minecraft.world.entity.ai.attributes.Attribute attribute, double value) { var instance = getAttribute(attribute); if (instance != null) { instance.setBaseValue(value); } }
    @Override protected Component getTypeName() { return heavy() ? Component.translatable("entity.smartcraft.smart_guardian.heavy") : super.getTypeName(); }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Heavy", heavy());
        if (hasRestriction()) { tag.put("Post", NbtUtils.writeBlockPos(getRestrictCenter())); tag.putInt("PostRange", (int) getRestrictRadius()); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.getBoolean("Heavy")) { float health = getHealth(); makeHeavy(); if (tag.contains("Health")) { setHealth(health); } }
        if (tag.contains("Post")) { restrictTo(NbtUtils.readBlockPos(tag.getCompound("Post")), tag.getInt("PostRange")); }
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (!heavy()) { return; }
        if (rest > 0) { rest--; }
        else if (getTarget() != null && getTarget().isAlive() && onGround() && distanceToSqr(getTarget()) < REACH * REACH) {
            windup = WINDUP;
            getNavigation().stop();
            entityData.set(RAISING, true);
            playSound(SoundEvents.PISTON_EXTEND, 1.5F, 0.5F);
        }
    }
    /** The warning runs here and not with the rest of its mind, which stops while it cannot move. */
    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && windup > 0 && isAlive() && --windup == 0) { entityData.set(RAISING, false); rest = REST; strike(); }
    }
    /** The blow: whoever is close and on the ground is hurt and thrown up. */
    private void strike() {
        playSound(SoundEvents.ANVIL_LAND, 1.5F, 0.5F); playSound(SoundEvents.GENERIC_EXPLODE, 0.8F, 0.7F);
        if (level() instanceof ServerLevel level) {
            for (int i = 0; i < 24; i++) { double a = Math.PI * i / 12; level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX() + Math.cos(a) * 3, getY() + 0.2, getZ() + Math.sin(a) * 3, 0, Math.cos(a), 0.05, Math.sin(a), 0.12); }
            level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.3, getZ(), 24, 2, 0.1, 2, 0);
        }
        for (LivingEntity near : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(REACH, 1, REACH), other -> other != this && other.isAlive() && !(other instanceof SmartGuardian))) {
            if (!near.onGround() || horizontal(near) > REACH + near.getBbWidth() / 2 || !near.hurt(damageSources().mobAttack(this), SLAM_DAMAGE)) { continue; }
            near.push((near.getX() - getX()) * 0.12, 0.55, (near.getZ() - getZ()) * 0.12);
            near.hurtMarked = true;
        }
    }
    private double horizontal(LivingEntity other) { return Math.hypot(other.getX() - getX(), other.getZ() - getZ()); }
    @Override public boolean isImmobile() { return super.isImmobile() || windup > 0; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) { armsBefore = arms; arms = net.minecraft.util.Mth.approach(arms, entityData.get(RAISING) ? 1 : 0, entityData.get(RAISING) ? 0.12F : 0.4F); }
    }
    /** Client: how far up both arms are, 0 to 1. */
    public float arms(float partialTick) { return net.minecraft.util.Mth.lerp(partialTick, armsBefore, arms); }

    @Override public boolean isPushedByFluid() { return false; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.PISTON_CONTRACT; }
    @Override public float getVoicePitch() { return heavy() ? 0.5F : 0.7F; }
    @Override protected float getSoundVolume() { return 0.6F; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.IRON_GOLEM_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.IRON_GOLEM_STEP, 0.6F, heavy() ? 0.6F : 0.9F); }
}

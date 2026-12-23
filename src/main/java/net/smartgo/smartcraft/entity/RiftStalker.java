package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What comes through the Rift of the Fractured Containment ({@link net.smartgo.smartcraft.dimension.SmartContainment}): it
 * folds up, and comes out behind whoever it hunts. Where it will come out is marked for most of a second. When hurt it may
 * step away.
 */
public class RiftStalker extends Monster {
    /** Ticks folded up before it comes out elsewhere, and between one step and the next. */
    public static final int FOLD = 16, REST = 90;
    private static final EntityDataAccessor<Boolean> FOLDED = SynchedEntityData.defineId(RiftStalker.class, EntityDataSerializers.BOOLEAN);
    private int fold, rest = REST / 2;
    private Vec3 goal;
    private float folded, foldedBefore;

    public RiftStalker(EntityType<? extends RiftStalker> type, Level level) { super(type, level); xpReward = 8; }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 34).add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.ARMOR, 2)
                .add(Attributes.MOVEMENT_SPEED, 0.29).add(Attributes.FOLLOW_RANGE, 32);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(FOLDED, false); }

    /** Coming out runs here and not with the rest of its mind, which stops while it cannot move. */
    @Override public void aiStep() {
        super.aiStep();
        if (fold <= 0 || !isAlive() || !(level() instanceof ServerLevel level)) { return; }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, goal.x, goal.y + 1, goal.z, 6, 0.3, 0.8, 0.3, 0.02);
        if (--fold == 0) { step(); }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (rest > 0) { rest--; return; }
        LivingEntity prey = getTarget();
        if (prey == null || !prey.isAlive() || distanceTo(prey) < 4 || distanceTo(prey) > 28) { return; }
        float yaw = prey.getYRot() * Mth.DEG_TO_RAD;
        for (float turn : new float[]{0, 0.6F, -0.6F, 1.3F, -1.3F, 2.2F, -2.2F}) {   // behind them, or as near to that as there is room
            Vec3 spot = ground(prey.position().add(Mth.sin(yaw + turn) * 2.2, 0, -Mth.cos(yaw + turn) * 2.2));
            if (spot != null) { fold(spot); return; }
        }
        rest = 20;
    }
    /** Folds up, to come out there. */
    public void fold(Vec3 spot) {
        goal = spot; fold = FOLD; rest = REST;
        getNavigation().stop();
        entityData.set(FOLDED, true);
        playSound(SoundEvents.ENDERMAN_STARE, 0.5F, 1.8F);
        level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.PORTAL_TRIGGER, getSoundSource(), 0.35F, 2);
    }
    private void step() {
        entityData.set(FOLDED, false);
        // Somebody may have built there in the meantime.
        Vec3 spot = ground(goal);
        if (spot == null) { return; }
        if (level() instanceof ServerLevel level) { level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.3); }
        teleportTo(spot.x, spot.y, spot.z);
        fallDistance = 0;
        if (getTarget() != null) { lookAt(getTarget(), 360, 360); }
        playSound(SoundEvents.ENDERMAN_TELEPORT, 1, 0.6F);
    }
    /** Room to stand at or near this place, up to three blocks higher or lower; null when there is none. */
    @Nullable private Vec3 ground(Vec3 near) {
        for (int dy : new int[]{0, -1, 1, -2, 2, -3, 3}) {
            BlockPos at = BlockPos.containing(near.x, near.y + dy, near.z);
            if (!level().isLoaded(at) || !level().getBlockState(at.below()).entityCanStandOn(level(), at.below(), this)) { continue; }
            Vec3 spot = new Vec3(near.x, at.getY(), near.z);
            if (level().noCollision(this, getDimensions(getPose()).makeBoundingBox(spot)) && !level().containsAnyLiquid(getDimensions(getPose()).makeBoundingBox(spot))) { return spot; }
        }
        return null;
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && !level().isClientSide && !isNoAi() && fold == 0 && rest < REST - 30 && source.getEntity() != null && random.nextInt(3) == 0) {
            for (int i = 0; i < 6; i++) {
                double turn = random.nextDouble() * Math.PI * 2;
                Vec3 spot = ground(position().add(Math.cos(turn) * 6, 0, Math.sin(turn) * 6));
                if (spot != null) { fold(spot); break; }
            }
        }
        return hurt;
    }
    @Override public boolean isImmobile() { return super.isImmobile() || fold > 0; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            foldedBefore = folded;
            folded = Mth.approach(folded, entityData.get(FOLDED) ? 1 : 0, entityData.get(FOLDED) ? 1F / FOLD : 0.25F);
            if (random.nextInt(4) == 0) { level().addParticle(ParticleTypes.PORTAL, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, -0.3, 0); }
        }
    }
    /** Client: how folded up it is, 0 to 1. */
    public float folded(float partialTick) { return Mth.lerp(partialTick, foldedBefore, folded); }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ENDERMAN_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_CLUSTER_BREAK; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.GLASS_BREAK; }
    @Override public float getVoicePitch() { return 0.5F; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.AMETHYST_BLOCK_STEP, 0.3F, 0.6F); }
}

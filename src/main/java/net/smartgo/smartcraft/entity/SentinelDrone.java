package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A sentinel drone of the Command Centre ({@link net.smartgo.smartcraft.dimension.SmartCommand}): it keeps its distance,
 * fixes its eye on somebody for a second, with a thin red line to them, and then fires. Getting out of sight spoils its aim.
 */
public class SentinelDrone extends Monster {
    /** Ticks it aims for, and between two shots. */
    public static final int AIM = 24, REST = 46;
    public static final float SHOT = 5;
    private static final double RANGE = 22;
    public static final DustParticleOptions THIN = new DustParticleOptions(new Vector3f(1, 0.1F, 0.12F), 0.5F), THICK = new DustParticleOptions(new Vector3f(1, 0.25F, 0.2F), 1.3F);
    private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(SentinelDrone.class, EntityDataSerializers.BOOLEAN);
    private int aim, rest = 20;

    public SentinelDrone(EntityType<? extends SentinelDrone> type, Level level) { super(type, level); xpReward = 6; moveControl = new FlyingMoveControl(this, 20, true); setNoGravity(true); }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.ATTACK_DAMAGE, SHOT).add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FLYING_SPEED, 0.6).add(Attributes.FOLLOW_RANGE, 32);
    }
    @Override protected PathNavigation createNavigation(Level level) { var fly = new FlyingPathNavigation(this, level); fly.setCanOpenDoors(false); fly.setCanFloat(true); return fly; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new Hover());
        targetSelector.addGoal(1, new HurtByTargetGoal(this, SentinelDrone.class, SmartCommander.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(AIMING, false); }
    public boolean aiming() { return entityData.get(AIMING); }

    /** Round whoever it is after, or about its post when there is nobody. */
    private final class Hover extends Goal {
        private int until;
        Hover() { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return true; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            LivingEntity prey = getTarget();
            if (prey != null) { getLookControl().setLookAt(prey, 40, 40); }
            if (aim > 0) { getNavigation().stop(); setDeltaMovement(getDeltaMovement().scale(0.8)); return; }
            if (--until > 0 && !getNavigation().isDone()) { return; }
            until = 30 + random.nextInt(30);
            double turn = random.nextDouble() * Math.PI * 2, far = prey == null ? 2 + random.nextDouble() * 6 : 5 + random.nextDouble() * 4;
            Vec3 middle = prey != null ? prey.position().add(0, 3 + random.nextDouble() * 2, 0) : hasRestriction() ? Vec3.atCenterOf(getRestrictCenter()) : position();
            BlockPos to = BlockPos.containing(middle.add(Math.cos(turn) * far, random.nextDouble() * 2 - 1, Math.sin(turn) * far));
            if (hasRestriction() && !isWithinRestriction(to)) { to = getRestrictCenter(); }
            getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1);
        }
    }
    private void aiming(boolean on) { aim = on ? AIM : 0; entityData.set(AIMING, on); }
    private Vec3 eye() { return position().add(0, getBbHeight() * 0.45, 0); }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity prey = getTarget();
        if (prey != null && hasRestriction() && prey.distanceToSqr(Vec3.atCenterOf(getRestrictCenter())) > Math.pow(getRestrictRadius() + 24, 2)) { setTarget(null); prey = null; }
        if (rest > 0) { rest--; }
        boolean sees = prey != null && prey.isAlive() && distanceTo(prey) < RANGE && getSensing().hasLineOfSight(prey);
        if (aim == 0) { if (sees && rest == 0) { aiming(true); playSound(SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.8F); } return; }
        if (!sees) { aiming(false); rest = REST / 2; return; }
        if (aim % 2 == 0) { line((ServerLevel) level(), eye(), prey.getEyePosition().subtract(0, 0.3, 0), THIN, 0.7); }
        if (--aim == 0) {
            aiming(false);
            rest = REST + random.nextInt(20);
            line((ServerLevel) level(), eye(), prey.getEyePosition().subtract(0, 0.3, 0), THICK, 0.3);
            playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.7F);
            prey.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
        }
    }
    static void line(ServerLevel level, Vec3 from, Vec3 to, DustParticleOptions dust, double step) {
        int n = (int) Math.ceil(from.distanceTo(to) / step);
        for (int i = 1; i < n; i++) { Vec3 at = from.lerp(to, i / (double) n); level.sendParticles(dust, at.x, at.y, at.z, 1, 0, 0, 0, 0); }
    }

    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override protected void checkFallDamage(double y, boolean ground, net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (hasRestriction()) { BlockPos at = getRestrictCenter(); tag.putIntArray("Post", new int[]{at.getX(), at.getY(), at.getZ(), (int) getRestrictRadius()}); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int[] post = tag.getIntArray("Post");
        if (post.length == 4) { restrictTo(new BlockPos(post[0], post[1], post[2]), post[3]); }
        setNoGravity(true);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide && random.nextInt(4) == 0) { level().addParticle(ParticleTypes.SMOKE, getRandomX(0.4), getY(), getRandomZ(0.4), 0, -0.04, 0); }
    }
    @Nullable @Override protected SoundEvent getAmbientSound() { return SoundEvents.BEE_LOOP; }
    @Override public int getAmbientSoundInterval() { return 60; }
    @Override public float getVoicePitch() { return 0.5F; }
    @Override protected float getSoundVolume() { return 0.35F; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SHULKER_BULLET_HURT; }
}

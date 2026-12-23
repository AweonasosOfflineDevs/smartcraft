package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A keeper of the Archive's silence ({@link net.smartgo.smartcraft.dimension.SmartArchive}). It is blindfolded and knows
 * only what it hears: at a first noise it goes to see, at a second one soon after it hunts whoever made it, until they
 * have been quiet for a while. Whoever brushes against it is noticed too.
 */
public class SilentKeeper extends Monster {
    /** Calm, on its way to a noise, or after somebody. */
    public static final int CALM = 0, ALERT = 1, HUNTING = 2;
    /** Ticks it remembers a noise for, and ticks of quiet after which it gives up on somebody. */
    public static final int MEMORY = 120, GIVES_UP = 100;
    private static final double BRUSH = 1.3;
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(SilentKeeper.class, EntityDataSerializers.INT);
    @Nullable private Vec3 noise;
    private int heard = -1000, since = -1000;
    private float raised, raisedBefore;

    public SilentKeeper(EntityType<? extends SilentKeeper> type, Level level) { super(type, level); xpReward = 15; }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 80).add(Attributes.ATTACK_DAMAGE, 11).add(Attributes.ARMOR, 6)
                .add(Attributes.MOVEMENT_SPEED, 0.24).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.45, true));
        goalSelector.addGoal(3, new Investigate());
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(MOOD, CALM); }
    public int mood() { return entityData.get(MOOD); }

    /** A noise that gets to its ears, and who made it. */
    public void hear(Vec3 at, @Nullable LivingEntity who) {
        if (!isAlive() || isNoAi()) { return; }
        boolean again = tickCount - heard < MEMORY && tickCount - since > 8;
        if (tickCount - heard >= MEMORY) { since = tickCount; }
        if (getTarget() != null && who != getTarget()) { return; }
        heard = tickCount; noise = at;
        if (getTarget() != null) { return; }
        if (again && who != null && canAttack(who)) { hunt(who); return; }
        if (mood() != ALERT) { entityData.set(MOOD, ALERT); playSound(SoundEvents.WARDEN_LISTENING, 1, 1.3F); }
    }
    private void hunt(LivingEntity who) {
        setTarget(who); heard = tickCount;
        entityData.set(MOOD, HUNTING);
        playSound(SoundEvents.WARDEN_LISTENING_ANGRY, 1.4F, 1.2F);
    }
    private void calm() { setTarget(null); noise = null; heard = -1000; getNavigation().stop(); entityData.set(MOOD, CALM); }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity prey = getTarget();
        if (prey != null) {
            if (mood() != HUNTING) { entityData.set(MOOD, HUNTING); heard = tickCount; }
            if (!prey.isAlive() || !canAttack(prey) || tickCount - heard > GIVES_UP && distanceTo(prey) > BRUSH + 1) { calm(); }
            return;
        }
        if (mood() == HUNTING || mood() == ALERT && noise == null) { calm(); return; }
        if (tickCount % 5 == 0) {
            for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(BRUSH - 0.5, 0, BRUSH - 0.5), this::canAttack)) { hunt(player); break; }
        }
    }
    /** Goes where the noise came from and listens there for a moment. */
    private final class Investigate extends Goal {
        private int wait;
        Investigate() { setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return noise != null && getTarget() == null; }
        @Override public void start() { wait = 0; }
        @Override public void tick() {
            if (noise == null) { return; }
            getLookControl().setLookAt(noise.x, noise.y + 1, noise.z);
            if (distanceToSqr(noise) < 4 || ++wait > 200) { if (tickCount - heard > 50) { calm(); } else { getNavigation().stop(); } }
            else if (tickCount - heard > 12 && getNavigation().isDone()) { if (!getNavigation().moveTo(noise.x, noise.y, noise.z, 1)) { wait += 20; } }
        }
        @Override public void stop() { getNavigation().stop(); }
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && !level().isClientSide && !isNoAi() && getTarget() == null && source.getEntity() instanceof LivingEntity who && canAttack(who)) { hunt(who); }
        return hurt;
    }
    @Override public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living) { living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0), this); playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 0.8F, 1.2F); }
        return hit;
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (hasRestriction()) { BlockPos at = getRestrictCenter(); tag.putIntArray("Post", new int[]{at.getX(), at.getY(), at.getZ(), (int) getRestrictRadius()}); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int[] post = tag.getIntArray("Post");
        if (post.length == 4) { restrictTo(new BlockPos(post[0], post[1], post[2]), post[3]); }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            raisedBefore = raised;
            raised = Mth.approach(raised, mood() == HUNTING ? 1 : mood() == ALERT ? 0.35F : 0, 0.08F);
            if (random.nextInt(10) == 0) { level().addParticle(mood() == CALM ? ParticleTypes.ENCHANT : ParticleTypes.SCULK_SOUL, getRandomX(0.7), getY() + 2.4, getRandomZ(0.7), 0, mood() == CALM ? -0.6 : 0.03, 0); }
        }
    }
    /** Client: how far up its arms are, 0 to 1. */
    public float raised(float partialTick) { return Mth.lerp(partialTick, raisedBefore, raised); }

    /** It says nothing, of course. */
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.BOOK_PAGE_TURN; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.WARDEN_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.WOOL_STEP, 0.25F, 0.6F); }
}

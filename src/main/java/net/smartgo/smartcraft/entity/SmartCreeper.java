package net.smartgo.smartcraft.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * AngelWD, the SmartCraft creeper (entity id smart_creeper): the user's model (textures/models/Angelwd.bbmodel, client
 * AngelwdRenderer). He walks up to his target carrying a bomb and, once within THROW_RANGE, stops and throws it
 * (AngelwdBomb, like a snowball that explodes on impact, weaker than a creeper). Killed, his bomb falls from his hands
 * and blows up DEATH_FUSE ticks later, hurting everyone around alike (players and mobs; no blocks broken). His loot
 * (bombs, rarely Franco's Pelota 100 FPS) drops after that blast so it survives it.
 */
public class SmartCreeper extends Monster {
    /** He stops and throws from this close (blocks); farther away he keeps walking. */
    public static final double THROW_RANGE = 10;
    /** The throw animation (angelwd_throw_bomb) lets go of the bomb RELEASE_TICK ticks in; it lasts THROW_TICKS. */
    public static final int RELEASE_TICK = 10, THROW_TICKS = 28, THROW_COOLDOWN = 40;
    /** Thrown bomb: explosion power (a creeper is 3) and launch speed. */
    public static final float THROWN_POWER = 2.0F, THROW_SPEED = 0.9F;
    /** Death (angelwd_death): the dropped bomb blows up at DEATH_FUSE ticks; the body is gone at DEATH_TICKS. */
    public static final int DEATH_FUSE = 28, DEATH_TICKS = 50;
    public static final float DEATH_POWER = 3.0F;
    private static final byte EVENT_THROW = 4;

    public final AnimationState throwAnim = new AnimationState(), deathAnim = new AnimationState();
    @Nullable private DamageSource pendingLoot;

    public SmartCreeper(EntityType<? extends SmartCreeper> type, Level level) { super(type, level); }

    /** A creeper's attributes (20 health, 0.25 speed). */
    public static AttributeSupplier.Builder createAttributes() { return Monster.createMonsterAttributes().add(Attributes.MOVEMENT_SPEED, 0.25); }

    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new BombGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    // ---------------------------------------------------------------- throwing
    /** Throws one bomb at the target in an arc, as a witch throws potions. */
    public void throwBomb(LivingEntity target) {
        AngelwdBomb bomb = new AngelwdBomb(level(), this);
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY(0.3) - bomb.getY();
        double flat = Math.sqrt(dx * dx + dz * dz);
        bomb.shoot(dx, dy + flat * 0.2, dz, THROW_SPEED + (float)flat * 0.03F, 4);
        level().addFreshEntity(bomb);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.HOSTILE, 1, 0.5F);
    }

    @Override public void handleEntityEvent(byte id) {
        if (id == EVENT_THROW) throwAnim.start(tickCount);
        else super.handleEntityEvent(id);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (throwAnim.isStarted() && throwAnim.getAccumulatedTime() > THROW_TICKS * 50L) throwAnim.stop();
            if (isDeadOrDying()) deathAnim.startIfStopped(tickCount);
        }
    }

    // ---------------------------------------------------------------- death: the bomb falls and blows up
    @Override protected void tickDeath() {
        ++deathTime;
        if (level().isClientSide) {
            if (deathTime < DEATH_FUSE && deathTime % 3 == 0)
                level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 0, 0.05, 0);
            return;
        }
        if (deathTime == 8) level().playSound(null, getX(), getY(), getZ(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1, 1.2F);
        if (deathTime == DEATH_FUSE) {
            level().explode(null, getX(), getY() + 0.4, getZ(), DEATH_POWER, Level.ExplosionInteraction.NONE);
            if (pendingLoot != null) { DamageSource source = pendingLoot; pendingLoot = null; super.dropAllDeathLoot(source); }
        }
        if (deathTime >= DEATH_TICKS && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte)60);
            remove(Entity.RemovalReason.KILLED);
        }
    }
    /** Held back until the death blast, which would otherwise destroy the dropped items and experience. */
    @Override protected void dropAllDeathLoot(DamageSource source) { pendingLoot = source; }

    /** Walks up to the target and, within range, stops and throws (the animation lets go RELEASE_TICK ticks in). */
    static final class BombGoal extends Goal {
        private final SmartCreeper mob;
        private int cooldown, throwing = -1, seen;
        BombGoal(SmartCreeper mob) { this.mob = mob; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { LivingEntity t = mob.getTarget(); return t != null && t.isAlive(); }
        @Override public boolean canContinueToUse() { return canUse() || throwing >= 0; }
        @Override public void start() { mob.setAggressive(true); }
        @Override public void stop() { mob.setAggressive(false); mob.getNavigation().stop(); throwing = -1; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            LivingEntity target = mob.getTarget();
            if (cooldown > 0) cooldown--;
            if (throwing >= 0) {
                if (target != null) mob.getLookControl().setLookAt(target, 30, 30);
                if (++throwing == RELEASE_TICK && target != null && target.isAlive()) mob.throwBomb(target);
                if (throwing >= THROW_TICKS) { throwing = -1; cooldown = THROW_COOLDOWN; }
                return;
            }
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30, 30);
            seen = mob.getSensing().hasLineOfSight(target) ? seen + 1 : 0;
            double distance = mob.distanceTo(target);
            if (distance > THROW_RANGE || seen < 5) { mob.getNavigation().moveTo(target, 1.1); return; }
            mob.getNavigation().stop();
            if (cooldown <= 0) {
                throwing = 0;
                mob.level().broadcastEntityEvent(mob, EVENT_THROW);
                if (mob.level() instanceof ServerLevel) mob.playSound(SoundEvents.CREEPER_PRIMED, 0.6F, 1.4F + Mth.nextFloat(mob.getRandom(), 0, .2F));
            }
        }
    }
}

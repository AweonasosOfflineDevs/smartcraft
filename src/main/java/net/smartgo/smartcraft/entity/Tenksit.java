package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * TenkSit: a peaceful, frog-like green blob of the Aweonaso Groove. It waddles, looks around and sighs sadly. Hit it
 * and it slaps back (weakly) before hopping away. Its loot is the Malla de Frog, the cloth of CheemsFroger's armour.
 * Animations come from textures/models/Tenksit.bbmodel (client/TenksitAnimations).
 */
public class Tenksit extends PathfinderMob {
    public static final byte EVENT_LOOK = 94, EVENT_SIGH = 95, EVENT_SLAP = 96;
    /** Slap: the hand lands this many ticks into the animation (0.5 s long). */
    private static final int SLAP_HIT = 5, SLAP_TICKS = 10;
    public final AnimationState idle = new AnimationState(), lookAround = new AnimationState(),
            sigh = new AnimationState(), slap = new AnimationState();
    private int busy, slapIn;
    @Nullable private LivingEntity slapTarget;

    public Tenksit(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 12).add(Attributes.MOVEMENT_SPEED, 0.22);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.7));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            // Idle breathing only while standing still and not playing another animation.
            boolean still = getDeltaMovement().horizontalDistanceSqr() < 1.0E-4 && busy <= 0;
            idle.animateWhen(still, tickCount);
            if (busy > 0 && --busy == 0) { lookAround.stop(); sigh.stop(); slap.stop(); }
            return;
        }
        if (busy > 0) { busy--; getNavigation().stop(); }
        if (slapIn > 0 && --slapIn == 0 && slapTarget != null && slapTarget.isAlive() && distanceToSqr(slapTarget) < 3.2 * 3.2) {
            // A slap, not an attack: half a heart and a push.
            slapTarget.hurt(damageSources().mobAttack(this), 1);
            slapTarget.knockback(0.6, getX() - slapTarget.getX(), getZ() - slapTarget.getZ());
            playSound(SoundEvents.SLIME_ATTACK, 0.9F, 1.3F);
            slapTarget = null;
        }
    }

    @Override public void handleEntityEvent(byte id) {
        switch (id) {
            case EVENT_LOOK -> { lookAround.start(tickCount); busy = 80; }
            case EVENT_SIGH -> { sigh.start(tickCount); busy = 56; }
            case EVENT_SLAP -> { lookAround.stop(); sigh.stop(); slap.start(tickCount); busy = SLAP_TICKS; }
            default -> super.handleEntityEvent(id);
        }
    }

    /** Now and then, when idle, it looks around or lets out a sad sigh. */
    @Override public void playAmbientSound() {
        super.playAmbientSound();
        if (busy > 0 || getDeltaMovement().horizontalDistanceSqr() > 1.0E-3) return;
        boolean sad = random.nextInt(3) == 0;
        busy = sad ? 56 : 80;
        level().broadcastEntityEvent(this, sad ? EVENT_SIGH : EVENT_LOOK);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity attacker
                && distanceToSqr(attacker) < 3 * 3 && slapIn <= 0) {
            lookAt(attacker, 180, 180);
            slapTarget = attacker; slapIn = SLAP_HIT; busy = SLAP_TICKS;
            level().broadcastEntityEvent(this, EVENT_SLAP);
        }
        return hurt;
    }




    @Override protected SoundEvent getAmbientSound() { return SoundEvents.FROG_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.FROG_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.FROG_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.FROG_STEP, 0.25F, 1.0F); }
    @Override public int getAmbientSoundInterval() { return 160; }
}

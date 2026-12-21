package net.smartgo.smartcraft.entity;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.block.ModBlocks;

public class Cownnodi extends Cow {
    public static final int DANCE_DURATION = 80;
    public static final int DANCE_CYCLE = 40;
    private static final EntityDataAccessor<Integer> DANCE = SynchedEntityData.defineId(Cownnodi.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RAM = SynchedEntityData.defineId(Cownnodi.class, EntityDataSerializers.INT);
    private int ramCooldown;

    public Cownnodi(EntityType<? extends Cow> type, Level level) { super(type, level); }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DANCE, 0);
        entityData.define(RAM, 0);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new RamGoal());
        goalSelector.addGoal(2, new Goal() {
            { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
            @Override public boolean canUse() { return isDancing(); }
            @Override public void tick() { getNavigation().stop(); }
        });
        goalSelector.addGoal(3, new BreedGoal(this, 1));
        goalSelector.addGoal(4, new TemptGoal(this, 1.25, Ingredient.of(Items.WHEAT), false));
        goalSelector.addGoal(5, new FollowParentGoal(this, 1.25));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    public boolean isDancing() { return entityData.get(DANCE) > 0; }
    public float danceTime(float partialTick) {
        return isDancing() ? Math.min(DANCE_DURATION, DANCE_DURATION - entityData.get(DANCE) + partialTick) : 0;
    }
    public int ramPhase() { return entityData.get(RAM); }

    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            if (isDancing()) { entityData.set(DANCE, entityData.get(DANCE) - 1); }
            if (ramCooldown > 0) { ramCooldown--; }
        }
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!stack.is(Items.WHEAT)) { return super.mobInteract(player, hand); }
        int before = stack.getCount();
        super.mobInteract(player, hand); // Retain love mode and baby growth.
        if (!level().isClientSide) {
            if (stack.getCount() == before && !player.getAbilities().instabuild) { stack.shrink(1); }
            setTarget(null);
            entityData.set(RAM, 0);
            entityData.set(DANCE, DANCE_DURATION);
            getNavigation().stop();
            playSound(SoundEvents.COW_AMBIENT, 0.7F, 1.3F);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && !isBaby() && source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker
                && attacker != this && isAlive()) {
            entityData.set(DANCE, 0);
            setTarget(attacker);
            ramCooldown = 0;
        }
        return hurt;
    }

    @Override public Cow getBreedOffspring(ServerLevel level, AgeableMob partner) { return ModEntities.COWNNODI.get().create(level); }

    public static <T extends net.minecraft.world.entity.Entity> boolean canSpawn(EntityType<T> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        var ground = level.getBlockState(pos.below());
        return (ground.is(ModBlocks.SMART_CRUST.get()) || ground.is(ModBlocks.SMART_ASH.get())
                || ground.is(ModBlocks.SMART_STONE.get()) || ground.is(ModBlocks.SMART_FRACTURED_STONE.get()))
                && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty();
    }

    private final class RamGoal extends Goal {
        private int time;
        private Vec3 direction = Vec3.ZERO;
        private boolean finished;
        RamGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            return !isBaby() && ramCooldown == 0 && getTarget() != null && getTarget().isAlive()
                    && distanceToSqr(getTarget()) < 24 * 24;
        }
        @Override public boolean canContinueToUse() { return !finished && getTarget() != null && getTarget().isAlive() && time < 50; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() {
            time = 0; finished = false;
            getNavigation().stop();
            entityData.set(RAM, 1);
            playSound(SoundEvents.GOAT_PREPARE_RAM, 1, 0.85F);
        }
        @Override public void tick() {
            var target = getTarget();
            if (target == null) { return; }
            time++;
            if (time < 20) {
                getLookControl().setLookAt(target, 30, 30);
                setDeltaMovement(0, getDeltaMovement().y, 0);
                return;
            }
            if (time == 20) {
                direction = target.position().subtract(position()).multiply(1, 0, 1).normalize();
                entityData.set(RAM, 2);
            }
            float yaw = (float) (Math.atan2(-direction.x, direction.z) * 180 / Math.PI);
            setYRot(yaw); yBodyRot = yaw; setYHeadRot(yaw);
            Vec3 velocity = direction.scale(0.85);
            setDeltaMovement(velocity.x, getDeltaMovement().y, velocity.z);
            if (getBoundingBox().expandTowards(velocity).inflate(0.25).intersects(target.getBoundingBox())) {
                target.hurt(damageSources().mobAttack(Cownnodi.this), 4);
                target.knockback(1.7, -direction.x, -direction.z);
                playSound(SoundEvents.GOAT_RAM_IMPACT, 1, 0.85F);
                finished = true;
            } else if (horizontalCollision && time > 21) { finished = true; }
        }
        @Override public void stop() {
            entityData.set(RAM, 0);
            setTarget(null);
            ramCooldown = 80;
            setDeltaMovement(0, getDeltaMovement().y, 0);
        }
    }
}

package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.ability.PulgaAbility;
import net.smartgo.smartcraft.ability.PulgaBalance;

/**
 * La Pulga's energy ball after the kick. No gravity, stops at the first solid block, flies through allies and
 * neutral creatures, bends slightly towards its target's head, and blows up (visually) on impact.
 * Never saved: a ball in an unloaded chunk simply ends.
 */
public class PulgaBall extends Projectile {
    private static final net.minecraft.core.particles.DustParticleOptions TRAIL =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.45F, .78F, 1F), 1.2F);
    private float damage;
    private int target = -1;
    private int age;
    private boolean done;

    public PulgaBall(EntityType<? extends PulgaBall> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }
    public void setup(Vec3 position, Vec3 velocity, float damage, @Nullable LivingEntity target) {
        moveTo(position.x, position.y, position.z);
        setDeltaMovement(velocity);
        ProjectileUtil.rotateTowardsMovement(this, 1);
        this.damage = damage; this.target = target == null ? -1 : target.getId();
    }
    public float damage() { return damage; }
    private int maxAge() { return (int)Math.ceil(PulgaBalance.RANGE / PulgaBalance.PROJECTILE_SPEED) + 2; }

    @Override protected void defineSynchedData() {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 128 * 128; }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (++age > maxAge() || getOwner() == null) { finish(position()); return; }
            homing();
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) { onHit(hit); if (done) return; }
        }
        Vec3 v = getDeltaMovement();
        if (level().isClientSide) {
            // Sky-blue and white sparks shed along the flight.
            for (int i = 0; i < 3; i++) {
                double k = random.nextDouble();
                level().addParticle(i == 0 ? net.minecraft.core.particles.ParticleTypes.END_ROD : TRAIL,
                        getX() - v.x * k, getY() + .25 - v.y * k, getZ() - v.z * k,
                        random.nextGaussian() * .02, random.nextGaussian() * .02, random.nextGaussian() * .02);
            }
        }
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        ProjectileUtil.rotateTowardsMovement(this, .5F);
    }
    /** Gentle correction towards the target's head (the slowed world makes it move, the ball keeps it in line). */
    private void homing() {
        if (target < 0 || PulgaBalance.HOMING <= 0) return;
        if (!(level().getEntity(target) instanceof LivingEntity living) || !living.isAlive()) { target = -1; return; }
        Vec3 v = getDeltaMovement(), want = living.getEyePosition().subtract(position());
        if (want.lengthSqr() < 1.0E-4) return;
        double speed = v.length();
        Vec3 bent = v.normalize().lerp(want.normalize(), PulgaBalance.HOMING);
        if (bent.lengthSqr() < 1.0E-6) return;
        setDeltaMovement(bent.normalize().scale(speed));
        hasImpulse = true;
    }
    @Override protected boolean canHitEntity(Entity entity) {
        if (!super.canHitEntity(entity) || !(entity instanceof LivingEntity living)) return false;
        return getOwner() instanceof ServerPlayer owner && PulgaAbility.enemy(owner, living);
    }
    @Override protected void onHitEntity(EntityHitResult result) {
        if (getOwner() instanceof ServerPlayer owner && result.getEntity() instanceof LivingEntity living) {
            PulgaAbility.hit(owner, living, damage);
            living.knockback(.8, -getDeltaMovement().x, -getDeltaMovement().z);
        }
        finish(result.getLocation());
    }
    @Override protected void onHitBlock(BlockHitResult result) {
        finish(result.getLocation().subtract(getDeltaMovement().normalize().scale(.2)));
    }
    private void finish(Vec3 at) {
        if (done) return;
        done = true;
        if (level() instanceof ServerLevel level) PulgaAbility.blast(level, getOwner() instanceof LivingEntity owner ? owner : null, at);
        discard();
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); }
    @Override protected void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); }
}

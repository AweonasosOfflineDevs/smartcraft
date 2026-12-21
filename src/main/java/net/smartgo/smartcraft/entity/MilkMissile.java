package net.smartgo.smartcraft.entity;

import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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
import net.smartgo.smartcraft.ability.LactoblastAbility;
import net.smartgo.smartcraft.ability.LactoblastBalance;
import net.smartgo.smartcraft.ability.LactosilAbility;
import org.joml.Vector3f;

/**
 * One of Kannodi's Lactosil milk jars. Launched in an arc, it speeds up and steers after its target with a limited
 * turn rate that grows as it flies, so it swings round instead of flying straight, and catches up wherever the target
 * goes. Bursts on the first enemy or block it touches in a little splash of milk that also hurts and slows the
 * enemies around. If its target dies before it gets there (the first jars already killed it), it rains down on the
 * ground beside where the target fell, so the rest of the volley becomes area damage. Never saved.
 */
public class MilkMissile extends Projectile {
    private static final DustParticleOptions MILK = new DustParticleOptions(new Vector3f(1F, .99F, .94F), 1.3F);
    private int target = -1, age;
    private boolean done;
    /** Where its target last stood, and the spot beside it it rains onto once the target is dead. */
    @Nullable private Vec3 lastSeen, spot;

    public MilkMissile(EntityType<? extends MilkMissile> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }
    public void setup(Vec3 position, Vec3 velocity, @Nullable LivingEntity target) {
        moveTo(position.x, position.y, position.z);
        setDeltaMovement(velocity);
        ProjectileUtil.rotateTowardsMovement(this, 1);
        this.target = target == null ? -1 : target.getId();
        if (target != null) lastSeen = target.position();
    }

    @Override protected void defineSynchedData() {}
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 128 * 128; }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (++age > LactoblastBalance.MISSILE_LIFE || !(getOwner() instanceof ServerPlayer)) { finish(position(), null); return; }
            steer();
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) { onHit(hit); if (done) return; }
            // Raining onto a spot in the air (the target died flying): burst when it gets there.
            if (spot != null && spot.distanceToSqr(position()) <= getDeltaMovement().lengthSqr()) { finish(spot, null); return; }
        }
        Vec3 v = getDeltaMovement();
        if (level().isClientSide) {
            // Milk sloshing out behind it.
            for (int i = 0; i < 3; i++) {
                double k = random.nextDouble();
                level().addParticle(i == 0 ? ParticleTypes.CLOUD : MILK, getX() - v.x * k, getY() + .2 - v.y * k, getZ() - v.z * k,
                        random.nextGaussian() * .015, random.nextGaussian() * .015, random.nextGaussian() * .015);
            }
        }
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        ProjectileUtil.rotateTowardsMovement(this, .6F);
    }
    /** Speeds up and turns towards the target (or its landing spot), never more than its turn rate allows. */
    private void steer() {
        LivingEntity aim = target();
        Vec3 goal = aim != null ? aim.getBoundingBox().getCenter() : spot;
        Vec3 v = getDeltaMovement();
        double speed = Math.min(LactoblastBalance.MISSILE_MAX_SPEED, v.length() + LactoblastBalance.MISSILE_ACCELERATION);
        Vec3 dir = v.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : v.normalize();
        if (goal != null) {
            Vec3 want = goal.subtract(position());
            double distance = want.length();
            if (distance > 1.0E-2) {
                want = want.scale(1 / distance);
                double turn = Math.min(LactoblastBalance.MISSILE_TURN_MAX, LactoblastBalance.MISSILE_TURN + age * LactoblastBalance.MISSILE_TURN_GROWTH);
                // Final approach: within a few ticks of flight it locks straight on, so it never circles round its goal.
                if (distance < speed * 4 || age > LactoblastBalance.MISSILE_LIFE / 2) turn = Math.PI;
                double angle = Math.acos(Math.max(-1, Math.min(1, dir.dot(want))));
                dir = angle <= turn ? want : dir.lerp(want, turn / angle).normalize();
            }
        }
        setDeltaMovement(dir.scale(speed));
        hasImpulse = true;
    }
    /**
     * Its target while alive. Once it is dead the jar picks a spot on the ground beside where it fell and stops
     * chasing; only a jar that never had a target looks for the nearest enemy around it.
     */
    @Nullable private LivingEntity target() {
        if (target >= 0 && level().getEntity(target) instanceof LivingEntity living && living.isAlive()) {
            lastSeen = living.position();
            return living;
        }
        target = -1;
        if (lastSeen != null) {
            if (spot == null) {
                double angle = random.nextDouble() * Math.PI * 2;
                double r = LactoblastBalance.JAR_RAIN_MIN + random.nextDouble() * (LactoblastBalance.JAR_RAIN_MAX - LactoblastBalance.JAR_RAIN_MIN);
                spot = lastSeen.add(Math.cos(angle) * r, .1, Math.sin(angle) * r);
            }
            return null;
        }
        if (!(getOwner() instanceof ServerPlayer owner) || age % 5 != 0) return null;
        double r = LactoblastBalance.MISSILE_RETARGET;
        LivingEntity next = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r),
                        e -> e.distanceToSqr(this) <= r * r && LactoblastAbility.eligible(owner, e) && e != owner)
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(this))).orElse(null);
        if (next != null) { target = next.getId(); lastSeen = next.position(); }
        return next;
    }
    @Override protected boolean canHitEntity(Entity entity) {
        if (!super.canHitEntity(entity) || !(entity instanceof LivingEntity living)) return false;
        return getOwner() instanceof ServerPlayer owner && living != owner && LactoblastAbility.eligible(owner, living);
    }
    @Override protected void onHitEntity(EntityHitResult result) {
        LivingEntity direct = null;
        if (getOwner() instanceof ServerPlayer owner && result.getEntity() instanceof LivingEntity living) {
            direct = living;
            living.invulnerableTime = 0;
            if (LactosilAbility.hit(owner, living)) living.knockback(.35, -getDeltaMovement().x, -getDeltaMovement().z);
        }
        finish(result.getLocation(), direct);
    }
    @Override protected void onHitBlock(BlockHitResult result) {
        finish(result.getLocation().subtract(getDeltaMovement().normalize().scale(.2)), null);
    }
    private void finish(Vec3 at, @Nullable LivingEntity direct) {
        if (done) return;
        done = true;
        if (level() instanceof ServerLevel level)
            LactosilAbility.splash(level, at, getOwner() instanceof ServerPlayer owner ? owner : null, direct);
        discard();
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); }
    @Override protected void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); }
}

package net.smartgo.smartcraft.entity;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.ability.matias.MatiasActions;
import net.smartgo.smartcraft.ability.matias.MatiasBalance;

/**
 * Matiasmanco's book, thrown like a boomerang: it flies out on an arc where he aimed (it never steers to anyone), and
 * turns back after its range, a block, or the first creature it touches; then it flies back to his hands. Touching
 * the owner of the chosen ability steals it (decided in MatiasActions). Never saved: an unloaded book is given back.
 */
public class MatiasBook extends Projectile {
    private static final EntityDataAccessor<Boolean> RETURNING = SynchedEntityData.defineId(MatiasBook.class, EntityDataSerializers.BOOLEAN);
    private int age;
    private Vec3 start = Vec3.ZERO;
    private final Set<Integer> touched = new HashSet<>();

    public MatiasBook(EntityType<? extends MatiasBook> type, Level level) { super(type, level); }
    public void launch(ServerPlayer owner) {
        setOwner(owner);
        Vec3 look = owner.getViewVector(1);
        start = owner.getEyePosition().add(look.scale(0.6)).subtract(0, 0.25, 0);
        moveTo(start.x, start.y, start.z, owner.getYRot(), 0);
        setDeltaMovement(look.scale(MatiasBalance.BOOK_SPEED).add(0, MatiasBalance.BOOK_LIFT, 0));
    }
    public boolean returning() { return entityData.get(RETURNING); }

    @Override protected void defineSynchedData() { entityData.define(RETURNING, false); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 96 * 96; }
    /** However it goes (back in his hands, lost, unloaded), he can throw again. */
    @Override public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!level().isClientSide && getOwner() instanceof ServerPlayer owner) net.smartgo.smartcraft.ability.matias.MatiasActions.bookBack(owner, this);
    }
    @Override protected boolean canHitEntity(Entity e) { return e != getOwner() && e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !touched.contains(e.getId()); }

    @Override public void tick() {
        super.tick();
        age++;
        Vec3 v = getDeltaMovement();
        if (!level().isClientSide) {
            if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.level() != level()) { discard(); return; }
            if (!returning()) {
                v = v.add(0, -MatiasBalance.BOOK_GRAVITY, 0).scale(0.99);
                HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
                if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity living) {
                    touched.add(living.getId());
                    MatiasActions.bookHit(owner, living);
                    turn();
                } else if (hit.getType() == HitResult.Type.BLOCK) { setPos(hit.getLocation()); turn(); v = Vec3.ZERO; }
                if (age > MatiasBalance.BOOK_OUT_MAX || position().distanceTo(start) > MatiasBalance.BOOK_RANGE) turn();
            } else {
                // Back to his hands, through anything (a boomerang that got stuck would never come back).
                Vec3 to = owner.getEyePosition().subtract(0, 0.4, 0).subtract(position());
                if (to.length() < 1.3 || age > MatiasBalance.BOOK_LOST_AFTER) { owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 0.7F); discard(); return; }
                v = v.scale(0.75).add(to.normalize().scale(MatiasBalance.BOOK_RETURN_SPEED * 0.25));
                if (v.length() > MatiasBalance.BOOK_RETURN_SPEED) v = v.normalize().scale(MatiasBalance.BOOK_RETURN_SPEED);
            }
            setDeltaMovement(v);
            if (age % 2 == 0) ((ServerLevel) level()).sendParticles(ParticleTypes.ENCHANT, getX(), getY(), getZ(), 3, .1, .1, .1, .4);
        }
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        noPhysics = returning();
    }
    private void turn() { if (!returning()) entityData.set(RETURNING, true); }
}

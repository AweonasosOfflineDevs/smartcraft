package net.smartgo.smartcraft.entity;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.item.ModItems;

/**
 * DavidSleepo, the SmartCraft skeleton (entity id smart_skeleton): vanilla skeleton combat. Its own loot table
 * (data/smartcraft/loot_tables/entities/smart_skeleton.json): the skeleton's drops plus, rarely, Exio's Nota Perfecta,
 * his cap (Gorra de DavidSleepo) and the Hueso Sleepo.
 * <p>
 * Tame: give him a Hueso Sleepo while wearing his cap (the cap goes: he keeps it). A tame DavidSleepo has an iron
 * golem's health ({@link SmartSkeletonBalance#TAME_HEALTH}) and can die; then he drops the cap. He never burns in the
 * sun, does not despawn, follows his owner (teleporting when far) and defends him: whoever hurts the owner, whatever
 * the owner attacks, and hostile mobs near the owner. His arrows never hurt the owner or the owner's pets. Owner, right
 * click: sit (calm: he drops every fight and picks none) / follow me.
 * <p>
 * A tame one puts the bow away for an M16 ({@link GunGoal}): slung on his back, he draws it when there is someone to
 * shoot, holds it with both arms out and fires bursts (hitscan bullets, tracer, muzzle flash, recoil); after a while
 * without targets he slings it again. The client animates it from {@link #gunState()}, {@link #gunDraw} and
 * {@link #gunRecoil} (DavidSleepoRenderer).
 */
public class SmartSkeleton extends Skeleton {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(SmartSkeleton.class, EntityDataSerializers.OPTIONAL_UUID);
    /** (shots fired << 2) | gun state: the shot counter tells the client when to kick. */
    private static final EntityDataAccessor<Integer> GUN = SynchedEntityData.defineId(SmartSkeleton.class, EntityDataSerializers.INT);
    public static final int GUN_SLUNG = 0, GUN_DRAWING = 1, GUN_AIMING = 2;
    private int holsterIn, clientDrawStart = -1000, clientShotAt = -1000, lastShots;
    @Nullable private GunGoal gunGoal;
    /** The owner once found (tests use players that are not in the level). */
    @Nullable private Player ownerRef;

    public SmartSkeleton(EntityType<? extends Skeleton> type, Level level) { super(type, level); }

    /** Sitting (synced: the client draws him seated). */
    private static final EntityDataAccessor<Boolean> SITTING = SynchedEntityData.defineId(SmartSkeleton.class, EntityDataSerializers.BOOLEAN);
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(OWNER, Optional.empty()); entityData.define(GUN, 0); entityData.define(SITTING, false); }

    @Override protected void registerGoals() {
        // Vanilla skeleton goals (AbstractSkeleton), the wild-only ones gated, plus the tame ones.
        goalSelector.addGoal(2, new RestrictSunGoal(this) { @Override public boolean canUse() { return !isTamed() && super.canUse(); } });
        goalSelector.addGoal(3, new FleeSunGoal(this, 1) { @Override public boolean canUse() { return !isTamed() && super.canUse(); } });
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Wolf.class, 6, 1, 1.2) { @Override public boolean canUse() { return !isTamed() && super.canUse(); } });
        goalSelector.addGoal(3, new FollowOwnerGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1) { @Override public boolean canUse() { return !isStaying() && super.canUse(); } });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendOwnerGoal(false));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new DefendOwnerGoal(true));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, e -> !isTamed()));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, 10, true, false, e -> !isTamed()));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Turtle.class, 10, true, false, e -> !isTamed() && Turtle.BABY_ON_LAND_SELECTOR.test(e)));
        targetSelector.addGoal(3, new GuardOwnerGoal());
    }

    // ---------------------------------------------------------------- owner
    public boolean isTamed() { return entityData.get(OWNER).isPresent(); }
    @Nullable public UUID getOwnerUUID() { return entityData.get(OWNER).orElse(null); }
    public boolean isOwnedBy(LivingEntity e) { return e.getUUID().equals(getOwnerUUID()); }
    public boolean isStaying() { return entityData.get(SITTING); }
    /** Sit (and calm down: no target, no grudge) or get up and follow. */
    public void setStaying(boolean sit) {
        entityData.set(SITTING, sit);
        getNavigation().stop();
        if (sit) { setTarget(null); setLastHurtByMob(null); setAggressive(false); setDeltaMovement(getDeltaMovement().multiply(0, 1, 0)); }
    }
    /** A tame one has an iron golem's health. */
    private void tameHealth() {
        var health = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(SmartSkeletonBalance.TAME_HEALTH);
    }
    /** The owner, if he is in this level. */
    @Nullable public Player getOwner() {
        UUID id = getOwnerUUID();
        if (id == null) return null;
        if (ownerRef != null && ownerRef.isAlive() && ownerRef.level() == level() && id.equals(ownerRef.getUUID())) return ownerRef;
        ownerRef = level().getPlayerByUUID(id);
        return ownerRef != null && ownerRef.isAlive() ? ownerRef : null;
    }

    public void tame(Player player) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        ownerRef = player;
        entityData.set(SITTING, false);
        tameHealth();
        setTarget(null);
        setLastHurtByMob(null);
        setAggressive(false);
        getNavigation().stop();
        setPersistenceRequired();
        setHealth(getMaxHealth());
        armWithGun();
        clearFire();
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HEART, getX(), getY() + 2.1, getZ(), 7, .4, .3, .4, 0);
            server.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1, getZ(), 12, .4, .6, .4, 0);
        }
        playSound(SoundEvents.SKELETON_AMBIENT, 1, 1.4F);
        playSound(SoundEvents.PLAYER_LEVELUP, .6F, 1.6F);
        player.displayClientMessage(Component.translatable("message.smartcraft.david_sleepo.tamed"), true);
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isTamed()) {
            if (!stack.is(ModItems.HUESO_SLEEPO.get())) return super.mobInteract(player, hand);
            if (!player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.GORRA_SLEEPO.get())) {
                if (!level().isClientSide) player.displayClientMessage(Component.translatable("message.smartcraft.david_sleepo.needs_cap"), true);
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (level().isClientSide) return InteractionResult.SUCCESS;
            if (!player.getAbilities().instabuild) stack.shrink(1);
            // The cap is his now: taken from the head (he gives it back when he dies).
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            tame(player);
            return InteractionResult.SUCCESS;
        }
        if (isOwnedBy(player) && hand == InteractionHand.MAIN_HAND) {
            if (level().isClientSide) return InteractionResult.SUCCESS;
            setStaying(!isStaying());
            player.displayClientMessage(Component.translatable(isStaying() ? "message.smartcraft.david_sleepo.stay" : "message.smartcraft.david_sleepo.follow"), true);
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    /** Whether a tame DavidSleepo may fight this (never his owner, the owner's pets or other tame DavidSleepos). */
    public boolean wantsToAttack(LivingEntity target, @Nullable LivingEntity owner) {
        if (target == this || !target.isAlive() || target instanceof ArmorStand) return false;
        if (owner != null && target == owner) return false;
        if (target instanceof SmartSkeleton s && s.isTamed()) return false;
        UUID id = getOwnerUUID();
        if (target instanceof Player p && id != null && id.equals(p.getUUID())) return false;
        if (target instanceof TamableAnimal a && a.isTame() && id != null && id.equals(a.getOwnerUUID())) return false;
        if (target instanceof AbstractHorse h && h.isTamed()) return false;
        if (target instanceof Player p && owner instanceof Player o && !o.canHarmPlayer(p)) return false;
        return true;
    }

    /** Target goals keep re-setting their old target unless this says no: a tame one never fights his own side. */
    @Override public boolean canAttack(LivingEntity target) {
        if (isTamed() && (isStaying() || !wantsToAttack(target, getOwner()))) return false;
        return super.canAttack(target);
    }

    // ---------------------------------------------------------------- death
    /** A tame one gives the cap back (and nothing else: no second cap from the loot table). */
    @Override protected void dropFromLootTable(DamageSource source, boolean hitByPlayer) {
        if (!isTamed()) super.dropFromLootTable(source, hitByPlayer);
    }
    @Override protected void dropCustomDeathLoot(DamageSource source, int looting, boolean hitByPlayer) {
        super.dropCustomDeathLoot(source, looting, hitByPlayer);
        if (!isTamed()) return;
        spawnAtLocation(new ItemStack(ModItems.GORRA_SLEEPO.get()));
        Player owner = getOwner();
        if (owner != null) owner.displayClientMessage(Component.translatable("message.smartcraft.david_sleepo.died"), false);
    }
    @Override public boolean isFreezeConverting() { return !isTamed() && super.isFreezeConverting(); } // no Stray
    @Override protected boolean isSunBurnTick() { return !isTamed() && super.isSunBurnTick(); }
    @Override public boolean removeWhenFarAway(double distance) { return !isTamed() && super.removeWhenFarAway(distance); }
    @Override protected boolean shouldDespawnInPeaceful() { return !isTamed(); }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (!isTamed()) return;
        Player owner = getOwner();
        if (isStaying()) { if (getTarget() != null) setTarget(null); setAggressive(false); return; }
        if (owner != null && !owner.isSpectator() && distanceToSqr(owner) > SmartSkeletonBalance.TELEPORT_DISTANCE * SmartSkeletonBalance.TELEPORT_DISTANCE
                && teleportNear(owner)) setTarget(null);
        if (getTarget() != null && !wantsToAttack(getTarget(), owner)) setTarget(null);
    }

    /** A free spot 2-3 blocks from the owner, on solid ground. */
    private boolean teleportNear(LivingEntity owner) {
        BlockPos o = owner.blockPosition();
        for (int i = 0; i < 16; i++) {
            int x = o.getX() + random.nextIntBetweenInclusive(-3, 3), z = o.getZ() + random.nextIntBetweenInclusive(-3, 3);
            if (Math.abs(x - o.getX()) < 2 && Math.abs(z - o.getZ()) < 2) continue;
            BlockPos p = new BlockPos(x, o.getY() + random.nextIntBetweenInclusive(-1, 1), z);
            if (!level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), Direction.UP)) continue;
            Vec3 at = Vec3.atBottomCenterOf(p);
            if (!level().noCollision(this, getBoundingBox().move(at.subtract(position())))) continue;
            moveTo(at.x, at.y, at.z, getYRot(), getXRot());
            getNavigation().stop();
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the M16 (tame ones only)
    public int gunState() { return entityData.get(GUN) & 3; }
    private void setGunState(int state) { entityData.set(GUN, entityData.get(GUN) & ~3 | state); }
    /** Client: 0..1 through the draw (reach back, bring it round, both arms out). */
    public float gunDraw(float age) {
        return gunState() == GUN_SLUNG ? 0 : gunState() == GUN_AIMING && age - clientDrawStart > SmartSkeletonBalance.GUN_DRAW_TICKS ? 1
                : Math.min(1, Math.max(0, (age - clientDrawStart) / SmartSkeletonBalance.GUN_DRAW_TICKS));
    }
    /** Client: 1 right after a shot, fading to 0 over a few ticks. */
    public float gunRecoil(float age) { return Math.max(0, 1 - (age - clientShotAt) / 4F); }
    /** Whether the gun is in his hands (otherwise on his back). */
    public boolean gunInHand(float age) { return isTamed() && gunState() != GUN_SLUNG && gunDraw(age) >= .45F; }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!GUN.equals(key) || !level().isClientSide) return;
        int v = entityData.get(GUN);
        if ((v & 3) == GUN_DRAWING) clientDrawStart = tickCount;
        if ((v >>> 2) != lastShots) { lastShots = v >>> 2; clientShotAt = tickCount; }
    }

    /** Tame: the bow goes, the M16 (drawn by the renderer, not an item) takes over. */
    private void armWithGun() {
        if (level().isClientSide) return;
        if (getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem) setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        setDropChance(EquipmentSlot.MAINHAND, 0);
        reassessWeaponGoal();
    }
    @Override public void reassessWeaponGoal() {
        if (level() == null || level().isClientSide) return;
        if (gunGoal == null) gunGoal = new GunGoal();
        goalSelector.removeGoal(gunGoal);
        if (!isTamed()) { super.reassessWeaponGoal(); return; }
        goalSelector.removeAllGoals(g -> g instanceof RangedBowAttackGoal || g instanceof MeleeAttackGoal);
        goalSelector.addGoal(4, gunGoal);
    }

    /** Draw, aim with both arms, fire bursts at the target; holster a while after the fight. */
    private final class GunGoal extends Goal {
        private int drawn, burst, cooldown, seeTime;
        GunGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return isTamed() && getTarget() != null && getTarget().isAlive(); }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() {
            setAggressive(true);
            if (gunState() == GUN_SLUNG) {
                setGunState(GUN_DRAWING); drawn = 0;
                playSound(SoundEvents.ARMOR_EQUIP_IRON, .8F, 1.3F);
            } else drawn = SmartSkeletonBalance.GUN_DRAW_TICKS;
            burst = 0; cooldown = 4;
        }
        @Override public void stop() {
            setAggressive(false);
            getNavigation().stop();
            holsterIn = SmartSkeletonBalance.GUN_HOLSTER_AFTER;
            if (gunState() == GUN_DRAWING) setGunState(GUN_AIMING);
        }
        @Override public void tick() {
            LivingEntity target = getTarget();
            if (target == null) return;
            holsterIn = SmartSkeletonBalance.GUN_HOLSTER_AFTER;
            getLookControl().setLookAt(target, 30, 30);
            setYBodyRot(getYHeadRot());
            boolean sees = getSensing().hasLineOfSight(target);
            seeTime = sees ? seeTime + 1 : 0;
            double d = distanceToSqr(target), range = SmartSkeletonBalance.GUN_RANGE * .7;
            if (!sees || d > range * range) getNavigation().moveTo(target, 1.15);
            else if (seeTime > 5) getNavigation().stop();
            if (drawn < SmartSkeletonBalance.GUN_DRAW_TICKS) {
                if (++drawn == SmartSkeletonBalance.GUN_DRAW_TICKS) {
                    setGunState(GUN_AIMING);
                    playSound(SoundEvents.CROSSBOW_LOADING_END, 1, .7F); // the charging handle
                }
                return;
            }
            if (--cooldown > 0 || !sees || d > SmartSkeletonBalance.GUN_RANGE * SmartSkeletonBalance.GUN_RANGE) return;
            fire(target);
            if (++burst < SmartSkeletonBalance.GUN_BURST) cooldown = SmartSkeletonBalance.GUN_BURST_GAP;
            else { burst = 0; cooldown = SmartSkeletonBalance.GUN_BURST_COOLDOWN; }
        }
    }

    /** Where the muzzle is, about: out in front of his right shoulder at the end of both arms. */
    public Vec3 muzzle() {
        float yaw = getYHeadRot() * Mth.DEG_TO_RAD, pitch = getXRot() * Mth.DEG_TO_RAD;
        Vec3 look = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return position().add(0, 1.12, 0).add(look.scale(1.3)).add(right.scale(.2)); // shoulders 1 block up, arm + barrel ~1.3 out
    }

    /** One hitscan bullet at the target (a little spread), stopped by blocks; friends are never hurt. */
    private void fire(LivingEntity target) {
        if (!(level() instanceof ServerLevel server)) return;
        Vec3 from = muzzle();
        Vec3 aim = target.getBoundingBox().getCenter().add(random.nextGaussian() * .15, random.nextGaussian() * .15, random.nextGaussian() * .15);
        Vec3 dir = aim.subtract(from).normalize();
        Vec3 to = from.add(dir.scale(SmartSkeletonBalance.GUN_RANGE));
        var block = level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS) to = block.getLocation();
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level(), this, from, to,
                new net.minecraft.world.phys.AABB(from, to).inflate(1), e -> e != this && e.isPickable() && !e.isSpectator() && e instanceof LivingEntity);
        Vec3 end = to;
        if (hit != null && hit.getEntity() instanceof LivingEntity victim) {
            end = hit.getLocation();
            if (wantsToAttack(victim, getOwner())) {
                victim.invulnerableTime = 0; // a burst is three hits, not one
                victim.hurt(damageSources().mobAttack(this), SmartSkeletonBalance.GUN_DAMAGE);
            }
            server.sendParticles(ParticleTypes.DAMAGE_INDICATOR, end.x, end.y, end.z, 2, .1, .1, .1, .1);
        } else if (block.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            var state = level().getBlockState(block.getBlockPos());
            if (!state.isAir()) server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state), end.x, end.y, end.z, 6, .05, .05, .05, .1);
            server.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 2, .03, .03, .03, .01);
        }
        // Muzzle flash, smoke and the tracer.
        server.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 3, .04, .04, .04, .02);
        server.sendParticles(ParticleTypes.SMALL_FLAME, from.x, from.y, from.z, 2, .02, .02, .02, .05);
        server.sendParticles(ParticleTypes.SMOKE, from.x, from.y, from.z, 2, .05, .05, .05, .01);
        double length = end.distanceTo(from);
        for (double t = .6; t < length; t += .7) {
            Vec3 p = from.add(dir.scale(t));
            server.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        // The shot: the M16 itself plus a sharp crack and, now and then, a casing on the ground.
        level().playSound(null, getX(), getY(), getZ(), net.smartgo.smartcraft.sound.ModSounds.M16_SHOT.get(), getSoundSource(), 3F, .95F + random.nextFloat() * .1F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, getSoundSource(), .25F, 2F);
        if (random.nextInt(3) == 0) level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_PLACE, getSoundSource(), .35F, 2F);
        entityData.set(GUN, entityData.get(GUN) + 4); // one more shot: the client kicks
    }

    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isTamed() || gunState() == GUN_SLUNG || getTarget() != null) return;
        if (--holsterIn <= 0) { setGunState(GUN_SLUNG); playSound(SoundEvents.ARMOR_EQUIP_LEATHER, .8F, 1.1F); }
    }

    // ---------------------------------------------------------------- save
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerUUID() != null) { tag.putUUID("Owner", getOwnerUUID()); tag.putBoolean("Staying", isStaying()); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) { entityData.set(OWNER, Optional.of(tag.getUUID("Owner"))); entityData.set(SITTING, tag.getBoolean("Staying")); tameHealth(); armWithGun(); }
    }

    // ---------------------------------------------------------------- tame goals
    /** Walks after the owner (unless told to stay); while fighting, only when the owner is getting far. */
    private final class FollowOwnerGoal extends Goal {
        private int recalc;
        FollowOwnerGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            Player o = getOwner();
            if (o == null || isStaying() || o.isSpectator()) return false;
            double far = getTarget() == null ? SmartSkeletonBalance.FOLLOW_START : SmartSkeletonBalance.FOLLOW_START_FIGHTING;
            return distanceToSqr(o) > far * far;
        }
        @Override public boolean canContinueToUse() {
            Player o = getOwner();
            return o != null && !isStaying() && !getNavigation().isDone() && distanceToSqr(o) > SmartSkeletonBalance.FOLLOW_STOP * SmartSkeletonBalance.FOLLOW_STOP;
        }
        @Override public void start() { recalc = 0; }
        @Override public void stop() { getNavigation().stop(); }
        @Override public void tick() {
            Player o = getOwner();
            if (o == null) return;
            getLookControl().setLookAt(o, 10, getMaxHeadXRot());
            if (--recalc > 0) return;
            recalc = 10;
            getNavigation().moveTo(o, SmartSkeletonBalance.FOLLOW_SPEED);
        }
    }

    /** helpAttack false: whoever hurt the owner; true: whatever the owner hit (like a tame wolf). */
    private final class DefendOwnerGoal extends TargetGoal {
        private final boolean helpAttack;
        private LivingEntity candidate;
        private int stamp = Integer.MIN_VALUE;
        DefendOwnerGoal(boolean helpAttack) { super(SmartSkeleton.this, false); this.helpAttack = helpAttack; setFlags(EnumSet.of(Flag.TARGET)); }
        @Override public boolean canUse() {
            Player o = getOwner();
            if (!isTamed() || o == null) return false;
            candidate = helpAttack ? o.getLastHurtMob() : o.getLastHurtByMob();
            int t = helpAttack ? o.getLastHurtMobTimestamp() : o.getLastHurtByMobTimestamp();
            return t != stamp && candidate != null && wantsToAttack(candidate, o) && canAttack(candidate, TargetingConditions.DEFAULT);
        }
        @Override public void start() {
            mob.setTarget(candidate);
            Player o = getOwner();
            if (o != null) stamp = helpAttack ? o.getLastHurtMobTimestamp() : o.getLastHurtByMobTimestamp();
            super.start();
        }
    }

    /** Hostile mobs near the owner (neutral ones only once they go for him). */
    private final class GuardOwnerGoal extends TargetGoal {
        private LivingEntity found;
        GuardOwnerGoal() { super(SmartSkeleton.this, true); setFlags(EnumSet.of(Flag.TARGET)); }
        @Override public boolean canUse() {
            if (!isTamed() || random.nextInt(10) != 0) return false;
            Player o = getOwner();
            if (o == null) return false;
            double r = SmartSkeletonBalance.GUARD_RANGE;
            found = level().getEntitiesOfClass(Mob.class, o.getBoundingBox().inflate(r, 6, r), m -> m instanceof Enemy
                            && (!(m instanceof NeutralMob) || m.getTarget() == o) && wantsToAttack(m, o) && canAttack(m, TargetingConditions.forCombat()))
                    .stream().min(Comparator.comparingDouble(SmartSkeleton.this::distanceToSqr)).orElse(null);
            return found != null;
        }
        @Override public void start() { mob.setTarget(found); super.start(); }
    }

    // ---------------------------------------------------------------- friendly fire, golems
    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
    public static final class DavidSleepoEvents {
        /** His arrows (and hits) never hurt his owner or the owner's side. */
        @SubscribeEvent public static void friendlyFire(LivingAttackEvent event) {
            if (event.getSource().getEntity() instanceof SmartSkeleton s && s.isTamed() && !s.wantsToAttack(event.getEntity(), s.getOwner()))
                event.setCanceled(true);
        }
        /** Village golems leave a tame DavidSleepo alone. */
        @SubscribeEvent public static void golems(LivingChangeTargetEvent event) {
            if (event.getEntity() instanceof AbstractGolem && event.getNewTarget() instanceof SmartSkeleton s && s.isTamed()) event.setCanceled(true);
        }
    }
}

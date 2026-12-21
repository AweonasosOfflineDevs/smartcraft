package net.smartgo.smartcraft.entity;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What is left of someone Alanreyes' eggs killed: their head, still alive, walking on spider legs. It leaps at players
 * and clings to their face, biting until they tear it off (mashing space; a friend can also hit it) or die. Thrown off
 * it is stunned for a moment: that is the time to kill it. It drops the head.
 */
public class HeadCrawler extends Monster {
    private static final EntityDataAccessor<Optional<UUID>> FACE = SynchedEntityData.defineId(HeadCrawler.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(HeadCrawler.class, EntityDataSerializers.STRING);
    /** 0 .. 1: how far the one it clings to has torn it off. */
    private static final EntityDataAccessor<Float> TEAR = SynchedEntityData.defineId(HeadCrawler.class, EntityDataSerializers.FLOAT);
    private int leapCooldown, stun, bite;
    private long lastPress = Long.MIN_VALUE / 2;

    public HeadCrawler(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 5;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, AlanreyesBalance.CRAWLER_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, AlanreyesBalance.CRAWLER_SPEED)
                .add(Attributes.ATTACK_DAMAGE, AlanreyesBalance.CRAWLER_BITE)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FACE, Optional.empty());
        entityData.define(NAME, "");
        entityData.define(TEAR, 0F);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Whose head it is: their skin. */
    public void wearFace(GameProfile profile) {
        entityData.set(FACE, Optional.ofNullable(profile.getId()));
        entityData.set(NAME, profile.getName() == null ? "" : profile.getName());
    }
    public Optional<UUID> face() { return entityData.get(FACE); }
    public String faceName() { return entityData.get(NAME); }
    public float tear() { return entityData.get(TEAR); }
    @Nullable public Player victim() { return getVehicle() instanceof Player p ? p : null; }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (leapCooldown > 0) leapCooldown--;
        if (stun > 0) { stun--; getNavigation().stop(); return; }
        var victim = victim();
        if (victim != null) { cling(victim); return; }
        var target = getTarget();
        if (!(target instanceof Player player) || !player.isAlive() || player.isCreative() || player.isSpectator()) return;
        double d = distanceTo(player);
        if (d <= 1.4 && player.getPassengers().isEmpty()) { latch(player); return; }
        if (onGround() && leapCooldown == 0 && d <= AlanreyesBalance.CRAWLER_LEAP_RANGE && clearLine(player)) {
            var to = player.getEyePosition().subtract(position());
            var flat = new Vec3(to.x, 0, to.z);
            if (flat.lengthSqr() > 1.0E-4) {
                setDeltaMovement(flat.normalize().scale(Math.min(0.9, 0.3 + flat.length() * 0.12)).add(0, 0.5, 0));
                hasImpulse = true;
                leapCooldown = AlanreyesBalance.CRAWLER_LEAP_COOLDOWN;
                playSound(SoundEvents.SPIDER_AMBIENT, 1.2F, 1.5F);
            }
        } else if (tickCount % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(player, 1.25);
    }
    private boolean clearLine(Player player) {
        return level().clip(new ClipContext(getEyePosition(), player.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }

    /** On their face. */
    private void latch(Player player) {
        if (!startRiding(player, true)) return;
        syncPassengers(player);
        entityData.set(TEAR, 0F);
        bite = 0;
        playSound(SoundEvents.SLIME_ATTACK, 1.5F, 0.6F);
        playSound(SoundEvents.SPIDER_HURT, 1.2F, 1.4F);
    }
    private void cling(Player victim) {
        if (!victim.isAlive() || victim.isSpectator()) { stopRiding(); syncPassengers(victim); return; }
        setYRot(victim.getYRot() + 180); yBodyRot = getYRot(); setYHeadRot(getYRot());
        entityData.set(TEAR, Math.max(0, tear() - AlanreyesBalance.CRAWLER_TEAR_DECAY));
        if (++bite >= AlanreyesBalance.CRAWLER_BITE_EVERY) {
            bite = 0;
            victim.hurt(damageSources().mobAttack(this), AlanreyesBalance.CRAWLER_BITE);
            playSound(SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1, 0.6F);
        }
    }
    /** A server-side ride change is not broadcast to the rider's own client by itself: without this it keeps the old passenger list. */
    private static void syncPassengers(Player player) {
        if (player instanceof ServerPlayer sp) sp.connection.send(new ClientboundSetPassengersPacket(sp));
    }
    /** Space presses of the one it clings to. */
    public void tearPress(ServerPlayer player, int count) {
        if (victim() != player || count <= 0) return;
        long now = level().getGameTime();
        if (now - lastPress < 2) return; // one press burst per two ticks: packet spam cannot tear it off at once
        lastPress = now;
        float tear = tear() + Math.min(count, AlanreyesBalance.GRIP_MAX_PRESSES) * AlanreyesBalance.CRAWLER_TEAR;
        entityData.set(TEAR, Math.min(1, tear));
        if (tear >= 1) throwOff(player);
    }
    /** Torn off: flung in front of them, stunned on its back for a moment. */
    private void throwOff(Player from) {
        stopRiding();
        syncPassengers(from);
        entityData.set(TEAR, 0F);
        var look = Vec3.directionFromRotation(0, from.getYRot());
        moveTo(from.getX() + look.x * 0.8, from.getEyeY() - 0.3, from.getZ() + look.z * 0.8, getYRot(), 0);
        setDeltaMovement(look.scale(0.5).add(0, 0.3, 0));
        hasImpulse = true;
        stun = AlanreyesBalance.CRAWLER_STUN;
        leapCooldown = AlanreyesBalance.CRAWLER_LEAP_COOLDOWN + AlanreyesBalance.CRAWLER_STUN;
        playSound(SoundEvents.SPIDER_HURT, 1.2F, 1.2F);
    }
    public boolean stunned() { return stun > 0; }

    /** Not on top of their head: right on their face. */
    @Override public void rideTick() {
        super.rideTick();
        if (getVehicle() instanceof Player p) {
            var look = Vec3.directionFromRotation(0, p.getYRot());
            setPos(p.getX() + look.x * 0.3, p.getEyeY() - getBbHeight() / 2, p.getZ() + look.z * 0.3);
        }
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        // The one it clings to cannot reach it with a weapon: they have to tear it off.
        if (source.getEntity() != null && source.getEntity() == getVehicle()) return false;
        return super.hurt(source, amount);
    }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        var head = new ItemStack(Items.PLAYER_HEAD);
        if (face().isPresent()) head.getOrCreateTag().put("SkullOwner", NbtUtils.writeGameProfile(new CompoundTag(), new GameProfile(face().get(), faceName())));
        spawnAtLocation(head);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        face().ifPresent(id -> tag.putUUID("Face", id));
        tag.putString("FaceName", faceName());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Face")) entityData.set(FACE, Optional.of(tag.getUUID("Face")));
        entityData.set(NAME, tag.getString("FaceName"));
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.SPIDER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SPIDER_DEATH; }
    @Override public float getVoicePitch() { return 1.4F + random.nextFloat() * 0.2F; }
}

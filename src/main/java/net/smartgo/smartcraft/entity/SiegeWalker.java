package net.smartgo.smartcraft.entity;

import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/**
 * The abandoned siege unit of the ring's hangar (docs/sector-1-hangar.md): the walker of blocks on the southern pad, that
 * gets up. Its armour hardly minds a blow; its legs do, and enough of them bring it to its knees, with the resonator
 * under its body at hand. It fires its cannon along a line it draws first, sends a row of blasts over the floor, and
 * stamps when somebody is under it: that wave has to be jumped.
 */
public class SiegeWalker extends Monster {
    public static final int NONE = 0, CANNON = 1, ROW = 2, STAMP = 3;
    /** Ticks it takes to get up; that the cannon aims, and holds still before firing; that a leg goes up before the wave. */
    public static final int WAKE = 70, AIM = 32, LOCK = 9, LIFT = 24, KNEEL = 150;
    /** Blasts of a row, blocks and ticks between them, and ticks before the first. */
    public static final int ROW_LONG = 9, ROW_STEP = 3, ROW_PACE = 4, ROW_WAIT = 22;
    public static final double BLAST = 2.8, WAVE = 17, WAVE_PACE = 0.55;
    /** What the legs take together before it kneels. */
    private static final float LEGS = 55, CANNON_HURT = 12, ROW_HURT = 10, WAVE_HURT = 9;
    private static final int ALONE = 300;
    private static final EntityDataAccessor<Integer> ORDER = SynchedEntityData.defineId(SiegeWalker.class, EntityDataSerializers.INT), WAKING = SynchedEntityData.defineId(SiegeWalker.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> KNEELING = SynchedEntityData.defineId(SiegeWalker.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> FACE = SynchedEntityData.defineId(SiegeWalker.class, EntityDataSerializers.FLOAT), TURRET = SynchedEntityData.defineId(SiegeWalker.class, EntityDataSerializers.FLOAT);

    /** One of the places it can be hit in. */
    public static final class Part extends PartEntity<SiegeWalker> {
        private final EntityDimensions size;
        Part(SiegeWalker walker, float wide, float high) { super(walker); size = EntityDimensions.scalable(wide, high); refreshDimensions(); }
        @Override protected void defineSynchedData() {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
        @Override public boolean isPickable() { return true; }
        @Override public boolean hurt(DamageSource source, float amount) { return !isInvulnerableTo(source) && getParent().hurtAt(this, source, amount); }
        @Override public boolean is(Entity other) { return this == other || getParent() == other; }
        @Override public EntityDimensions getDimensions(Pose pose) { return size; }
        @Override public boolean shouldBeSaved() { return false; }
    }
    private final Part[] legs = {new Part(this, 4.6F, 8), new Part(this, 4.6F, 8), new Part(this, 4.6F, 8), new Part(this, 4.6F, 8)};
    private final Part body = new Part(this, 12, 4), turret = new Part(this, 7, 4), core = new Part(this, 4, 2.4F);
    private final Part[] parts = {legs[0], legs[1], legs[2], legs[3], body, turret, core};

    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
    private int clock, rest = 40, alone, last, shot, kneel;
    private float strain;
    private Vec3 home, heading = new Vec3(1, 0, 0), aimed = Vec3.ZERO;
    /** Whether it may walk about its pad. */
    private boolean roams;
    private final Set<Integer> struck = new HashSet<>();
    private float faceBefore, faceNow, turretBefore, turretNow, low, lowBefore, lift, liftBefore, stride, strideBefore;
    private boolean placed;
    private int stamping;

    public SiegeWalker(EntityType<? extends SiegeWalker> type, Level level) {
        super(type, level);
        xpReward = 100; noPhysics = true; noCulling = true;
        setNoGravity(true);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);   // as the dragon: its parts are found by the numbers after its own
    }
    @Override public void setId(int id) { super.setId(id); if (parts != null) { for (int i = 0; i < parts.length; i++) { parts[i].setId(id + i + 1); } } }
    @Override public boolean isMultipartEntity() { return true; }
    @Override public PartEntity<?>[] getParts() { return parts; }
    public Part leg(int index) { return legs[index]; }
    public Part body() { return body; }
    public Part core() { return core; }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 320).add(Attributes.ATTACK_DAMAGE, 12).add(Attributes.ARMOR, 6).add(Attributes.MOVEMENT_SPEED, 0.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 56);
    }
    @Override protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(ORDER, NONE); entityData.define(WAKING, 0); entityData.define(KNEELING, false); entityData.define(FACE, -90F); entityData.define(TURRET, -90F); }
    public int order() { return entityData.get(ORDER); }
    public boolean kneeling() { return entityData.get(KNEELING); }
    public boolean waking() { return entityData.get(WAKING) > 0; }
    /** Puts it where the walker of blocks was, looking outwards as it did, about to get up. */
    public void awaken() { roams = true; home = position(); turn(-90, -90); entityData.set(WAKING, WAKE); playSound(SoundEvents.IRON_GOLEM_REPAIR, 6, 0.4F); }
    private void turn(float face, float aim) { entityData.set(FACE, face); entityData.set(TURRET, aim); setYRot(face); yBodyRot = yHeadRot = face; }
    private static float towards(Vec3 way) { return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90; }
    private static Vec3 way(float yaw) { return Vec3.directionFromRotation(0, yaw); }
    private static Vec3 flat(Vec3 way) { Vec3 flat = way.multiply(1, 0, 1); return flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize(); }
    /** The mouth of its cannon. */
    public Vec3 muzzle() { return position().add(way(entityData.get(TURRET)).scale(11)).add(0, 11.5 - (kneeling() ? 3 : 0), 0); }

    // ---------------------------------------------------------------- what hurts it

    boolean hurtAt(Part part, DamageSource source, float amount) {
        if (waking()) { return false; }
        boolean down = kneeling();
        if (part == core) { return super.hurt(source, amount * (down ? 2 : 1.25F)); }
        if (part == body || part == turret) {
            if (!level().isClientSide && !down && source.getEntity() instanceof Player player) { player.displayClientMessage(Component.translatable("message.smartcraft.launch.armour").withStyle(ChatFormatting.YELLOW), true); playSound(SoundEvents.SHIELD_BLOCK, 1, 0.6F); }
            return super.hurt(source, amount * (down ? 1 : 0.25F));
        }
        boolean hit = super.hurt(source, amount * 0.5F);
        if (hit && !level().isClientSide && !down && (strain += amount) >= LEGS) { fall(); }
        return hit;
    }
    /** Without saying where: blasts, spells and the like. */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return super.hurt(source, amount); }
        return !waking() && super.hurt(source, amount * (kneeling() ? 1 : 0.5F));
    }
    /** Its legs give way. */
    public void fall() {
        strain = 0; kneel = KNEEL;
        entityData.set(KNEELING, true);
        end(20);
        playSound(SoundEvents.ANVIL_LAND, 4, 0.5F); playSound(SoundEvents.IRON_GOLEM_DAMAGE, 4, 0.5F);
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 80, 5, 0.6, 5, 0.02);
            for (ServerPlayer player : bar.getPlayers()) { player.displayClientMessage(Component.translatable("message.smartcraft.launch.kneels").withStyle(ChatFormatting.GREEN), true); }
        }
    }

    // ---------------------------------------------------------------- what it does

    public void begin(int order, @Nullable LivingEntity prey) {
        entityData.set(ORDER, order);
        clock = 0;
        struck.clear();
        Vec3 at = prey == null ? position().add(way(entityData.get(FACE)).scale(14)) : prey.position();
        heading = flat(at.subtract(position())); aimed = at.add(0, 0.9, 0);
        if (order == CANNON) { playSound(SoundEvents.BEACON_POWER_SELECT, 3, 0.5F); }
        else if (order == ROW) { playSound(SoundEvents.RAID_HORN.value(), 30, 0.7F); }
        else if (order == STAMP) { playSound(SoundEvents.PISTON_EXTEND, 5, 0.4F); }
    }
    private void end(int pause) { entityData.set(ORDER, NONE); rest = getHealth() < getMaxHealth() / 2 ? pause / 2 : pause; clock = 0; }
    private boolean enemy(LivingEntity other) { return other != this && other.isAlive() && !(other instanceof SiegeWalker) && !(other instanceof SentinelDrone); }
    private double away(Entity other) { return Math.hypot(other.getX() - getX(), other.getZ() - getZ()); }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity prey = getTarget();
        if (prey != null && away(prey) > 80) { setTarget(null); prey = null; }
        if (waking() || isNoAi()) { return; }
        if (prey == null || !prey.isAlive()) { if (++alone == ALONE) { setHealth(getMaxHealth()); strain = 0; if (order() != NONE) { end(40); } } } else { alone = 0; }
        if (kneeling()) { if (--kneel <= 0) { entityData.set(KNEELING, false); playSound(SoundEvents.IRON_GOLEM_REPAIR, 4, 0.5F); rest = 20; } return; }
        if (order() != NONE || prey == null) { return; }
        stroll(prey);
        if (--rest > 0) { return; }
        int next = away(prey) < 11 && last != STAMP ? STAMP : shot == CANNON ? ROW : CANNON;
        last = next;
        if (next != STAMP) { shot = next; }
        begin(next, prey);
    }
    /** Turns to its prey, and moves a little about its pad. */
    private void stroll(LivingEntity prey) {
        Vec3 to = prey.position().subtract(position());
        float want = towards(to);
        entityData.set(FACE, Mth.approachDegrees(entityData.get(FACE), want, 1.4F));
        entityData.set(TURRET, Mth.approachDegrees(entityData.get(TURRET), want, 4));
        if (!roams || home == null || to.horizontalDistance() < 16) { return; }
        Vec3 next = position().add(flat(to).scale(0.09));
        setPos(Mth.clamp(next.x, home.x - 26, home.x), home.y, Mth.clamp(next.z, home.z - 3, home.z + 3));
        if (tickCount % 22 == 0) { playSound(SoundEvents.IRON_GOLEM_STEP, 3, 0.4F); }
    }
    /** Runs here and not with the rest of its mind, so that it goes on when that one stops. */
    @Override public void aiStep() {
        super.aiStep();
        setDeltaMovement(Vec3.ZERO);
        bar.setProgress(getHealth() / getMaxHealth());
        if (!(level() instanceof ServerLevel level) || !isAlive()) { return; }
        float face = entityData.get(FACE);
        setYRot(face); yBodyRot = yHeadRot = face;
        if (waking()) {
            int left = entityData.get(WAKING) - 1;
            entityData.set(WAKING, left);
            if (left % 10 == 0) { playSound(SoundEvents.PISTON_EXTEND, 3, 0.4F + (WAKE - left) * 0.01F); level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 30, 6, 0.3, 6, 0.02); }
            if (left == 0) { playSound(SoundEvents.RAVAGER_ROAR, 8, 0.5F); }
            return;
        }
        if (order() == NONE) { return; }
        clock++;
        switch (order()) { case CANNON -> cannon(level); case ROW -> row(level); default -> stamp(level); }
    }
    private void cannon(ServerLevel level) {
        LivingEntity prey = getTarget();
        if (clock < AIM - LOCK && prey != null) { aimed = prey.position().add(0, prey.getBbHeight() / 2, 0); }
        entityData.set(TURRET, Mth.approachDegrees(entityData.get(TURRET), towards(aimed.subtract(position())), 9));
        Vec3 from = muzzle(), beyond = from.add(aimed.subtract(from).normalize().scale(70));
        // It stops at the first wall: the machines of the hangar are good to hide behind.
        HitResult hit = level.clip(new ClipContext(from, beyond, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 to = hit.getType() == HitResult.Type.MISS ? beyond : hit.getLocation();
        if (clock < AIM) { if (clock % 2 == 0) { SentinelDrone.line(level, from, to, SentinelDrone.THIN, 1); } return; }
        SentinelDrone.line(level, from, to, SentinelDrone.THICK, 0.6);
        level.sendParticles(ParticleTypes.EXPLOSION, from.x, from.y, from.z, 4, 0.4, 0.4, 0.4, 0);
        playSound(SoundEvents.GENERIC_EXPLODE, 5, 0.7F);
        blast(level, to, CANNON_HURT, false);
        end(50);
    }
    private void blast(ServerLevel level, Vec3 at, float hurt, boolean once) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, getSoundSource(), 1.4F, 1);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, BLAST * 2, 6, BLAST * 2), this::enemy)) {
            if (Math.hypot(near.getX() - at.x, near.getZ() - at.z) > BLAST + near.getBbWidth() / 2 || once && !struck.add(near.getId())) { continue; }
            if (near.hurt(damageSources().mobAttack(this), hurt)) { near.push(0, 0.4, 0); near.hurtMarked = true; }
        }
    }
    /** The place of one of the blasts of the row it is sending. */
    public Vec3 mark(int index) { return position().add(heading.scale(6 + index * ROW_STEP)); }
    private void row(ServerLevel level) {
        for (int i = 0; i < ROW_LONG; i++) {
            Vec3 mark = mark(i);
            int left = ROW_WAIT + i * ROW_PACE - clock;
            if (left > 0 && clock % 3 == 0) { for (int j = 0; j < 10; j++) { double turn = Math.PI * j / 5; level.sendParticles(SentinelDrone.THICK, mark.x + Math.cos(turn) * BLAST * 0.8, mark.y + 0.15, mark.z + Math.sin(turn) * BLAST * 0.8, 1, 0, 0, 0, 0); } }
            if (left == 0) { blast(level, mark, ROW_HURT, true); }
        }
        if (clock >= ROW_WAIT + ROW_LONG * ROW_PACE) { end(50); }
    }
    private void stamp(ServerLevel level) {
        if (clock < LIFT) {
            if (clock % 4 == 0) { for (int i = 0; i < 40; i++) { double turn = Math.PI * i / 20; level.sendParticles(SentinelDrone.THICK, getX() + Math.cos(turn) * WAVE, getY() + 0.15, getZ() + Math.sin(turn) * WAVE, 1, 0, 0, 0, 0); } }
            return;
        }
        if (clock == LIFT) { playSound(SoundEvents.ANVIL_LAND, 5, 0.4F); playSound(SoundEvents.GENERIC_EXPLODE, 4, 0.5F); }
        double far = 1 + (clock - LIFT) * WAVE_PACE;
        for (int i = 0, n = (int) (far * 5); i < n; i++) { double turn = Math.PI * 2 * i / n; level.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.POOF, getX() + Math.cos(turn) * far, getY() + 0.25, getZ() + Math.sin(turn) * far, 1, 0, 0.05, 0, 0); }
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(far + 2, 1, far + 2), this::enemy)) {
            if (Math.abs(away(near) - far) > 0.8 || near.getY() > getY() + 0.55 || !struck.add(near.getId())) { continue; }
            if (near.hurt(damageSources().mobAttack(this), WAVE_HURT)) { near.push(0, 0.6, 0); near.hurtMarked = true; }
        }
        if (far >= WAVE) { end(45); }
    }

    // ---------------------------------------------------------------- the rest

    @Override public void tick() {
        super.tick();
        faceBefore = faceNow; turretBefore = turretNow; lowBefore = low; liftBefore = lift; strideBefore = stride;
        faceNow = entityData.get(FACE); turretNow = entityData.get(TURRET);
        if (!placed) { placed = true; faceBefore = faceNow; turretBefore = turretNow; }
        low = Mth.approach(low, kneeling() || isDeadOrDying() ? 1 : 0, 0.12F);
        stamping = order() == STAMP ? stamping + 1 : 0;
        lift = Mth.approach(lift, stamping > 0 && stamping < LIFT - 1 ? 1 : 0, stamping > 0 && stamping < LIFT - 1 ? 0.05F : 0.5F);
        stride += (float) Math.min(1, Math.hypot(getX() - xo, getZ() - zo) * 2.2 + Math.abs(Mth.wrapDegrees(faceNow - faceBefore)) * 0.12);
        Vec3 front = way(faceNow), side = new Vec3(-front.z, 0, front.x);
        for (int i = 0; i < 4; i++) { put(legs[i], position().add(front.scale(i < 2 ? 7 : -7)).add(side.scale(i % 2 == 0 ? 6.5 : -6.5))); }
        double down = low * 3;
        put(body, position().add(0, 6 - down, 0)); put(turret, position().add(0, 10 - down, 0)); put(core, position().add(0, 3.7 - down, 0));
    }
    private static void put(Part part, Vec3 at) { part.xo = part.xOld = part.getX(); part.yo = part.yOld = part.getY(); part.zo = part.zOld = part.getZ(); part.setPos(at); }
    /** Client: the way it and its turret look, how low it is, how high the leg it is about to stamp with, and how far it has walked. */
    public float face(float partialTick) { return Mth.rotLerp(partialTick, faceBefore, faceNow); }
    public float turret(float partialTick) { return Mth.rotLerp(partialTick, turretBefore, turretNow); }
    public float low(float partialTick) { return Mth.lerp(partialTick, lowBefore, low); }
    public float lift(float partialTick) { return Mth.lerp(partialTick, liftBefore, lift); }
    public float stride(float partialTick) { return Mth.lerp(partialTick, strideBefore, stride); }

    @Override protected void tickDeath() {
        if (++deathTime % 6 == 1 && level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX() + random.nextGaussian() * 4, getY() + 3 + random.nextDouble() * 6, getZ() + random.nextGaussian() * 4, 1, 0, 0, 0, 0);
            playSound(SoundEvents.GENERIC_EXPLODE, 3, 0.7F + random.nextFloat() * 0.3F);
        }
        if (deathTime >= 50 && !level().isClientSide && !isRemoved()) { level().broadcastEntityEvent(this, (byte) 60); remove(RemovalReason.KILLED); }
    }
    @Override public void travel(Vec3 way) {}
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity other) {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override public boolean startRiding(Entity other, boolean force) { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(12, 8, 12); }
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); bar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); bar.removePlayer(player); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Roams", roams); tag.putInt("Waking", entityData.get(WAKING)); tag.putFloat("Face", entityData.get(FACE));
        if (home != null) { tag.putDouble("HomeX", home.x); tag.putDouble("HomeY", home.y); tag.putDouble("HomeZ", home.z); }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        roams = tag.getBoolean("Roams"); entityData.set(WAKING, tag.getInt("Waking"));
        if (tag.contains("Face")) { turn(tag.getFloat("Face"), tag.getFloat("Face")); }
        if (tag.contains("HomeX")) { home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")); }
    }
    @Override public float getVoicePitch() { return 0.5F; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.IRON_GOLEM_REPAIR; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.IRON_GOLEM_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.RAVAGER_DEATH; }
}

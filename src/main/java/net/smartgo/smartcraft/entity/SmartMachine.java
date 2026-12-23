package net.smartgo.smartcraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A machine of the ring's hangar while it moves (docs/sector-1-hangar.md): the load of the crane, which
 * {@link net.smartgo.smartcraft.dimension.SmartLaunch} takes from one station to another, or the ship on its way out.
 * It is drawn with the blocks it is made of; it is never saved, and whoever needs it puts it back.
 */
public class SmartMachine extends Entity {
    /** Ticks the ship takes to rise from the floor, and after which it is gone. */
    public static final int RISE = 50, GONE = 260;
    private static final EntityDataAccessor<Boolean> SHIP = SynchedEntityData.defineId(SmartMachine.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DROP = SynchedEntityData.defineId(SmartMachine.class, EntityDataSerializers.FLOAT);
    private Vec3 home;
    private float dropBefore, dropNow;

    public SmartMachine(EntityType<? extends SmartMachine> type, Level level) { super(type, level); noPhysics = true; noCulling = true; setNoGravity(true); }
    @Override protected void defineSynchedData() { entityData.define(SHIP, false); entityData.define(DROP, 0F); }
    public boolean ship() { return entityData.get(SHIP); }
    public void makeShip() { entityData.set(SHIP, true); }
    /** How far the load hangs below the rail's own height. */
    public float drop() { return entityData.get(DROP); }
    public void lower(float blocks) { entityData.set(DROP, blocks); }
    public float drop(float partialTick) { return Mth.lerp(partialTick, dropBefore, dropNow); }

    /** Where the ship is, from where it stood, some ticks after leaving. */
    public static Vec3 flight(double ticks) {
        double hover = Mth.clamp(ticks / RISE, 0, 1), run = Math.max(0, ticks - RISE);
        double far = run < 80 ? run * run * 0.0165 : 105.6 + (run - 80) * 2.64, climb = Math.max(0, far - 55);
        return new Vec3(far, hover * hover * (3 - 2 * hover) + climb * climb / (climb + 60) * 0.55, 0);
    }
    @Override public void tick() {
        super.tick();
        dropBefore = dropNow; dropNow = drop();
        if (!ship()) { return; }
        if (level().isClientSide) { flames(); return; }
        if (home == null) { home = position(); }
        Vec3 next = home.add(flight(tickCount)), way = next.subtract(position());
        setPos(next);
        setXRot((float) (-Mth.atan2(way.y, Math.max(way.x, 0.4)) * Mth.RAD_TO_DEG));
        if (tickCount == 1) { playSound(SoundEvents.BLAZE_SHOOT, 6, 0.5F); }
        if (tickCount == RISE) { playSound(SoundEvents.GENERIC_EXPLODE, 8, 0.6F); playSound(SoundEvents.ENDER_DRAGON_FLAP, 8, 0.5F); }
        if (tickCount > RISE && tickCount % 6 == 0) { playSound(SoundEvents.FIRECHARGE_USE, 5, 0.5F); }
        if (tickCount >= GONE) { discard(); }
    }
    private void flames() {
        double push = tickCount < RISE ? 0.25 : 0.9;
        for (double side : new double[]{0, -6.5, 6.5}) {
            for (int i = 0; i < 3; i++) {
                level().addAlwaysVisibleParticle(ParticleTypes.FLAME, true, getX() - 12.2, getY() + 4 + random.nextGaussian() * 0.3, getZ() + side + random.nextGaussian() * 0.3, -push - random.nextDouble() * 0.3, random.nextGaussian() * 0.03, random.nextGaussian() * 0.03);
            }
            if (tickCount % 2 == 0) { level().addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, getX() - 13, getY() + 4, getZ() + side, -push * 0.6, 0.02, random.nextGaussian() * 0.05); }
        }
        if (tickCount < RISE + 10) {
            for (int i = 0; i < 6; i++) { double turn = random.nextDouble() * Math.PI * 2; level().addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, getX() + random.nextGaussian() * 6, getY() - 0.5, getZ() + random.nextGaussian() * 4, Math.cos(turn) * 0.35, 0.02, Math.sin(turn) * 0.35); }
        }
    }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(16, 32, 16); }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 260 * 260; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean ignoreExplosion() { return true; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}

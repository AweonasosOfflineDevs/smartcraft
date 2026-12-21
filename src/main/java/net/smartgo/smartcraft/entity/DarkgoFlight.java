package net.smartgo.smartcraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.State;

/**
 * Darkgo does not chase on foot: when his target gets more than FLY_TRIGGER blocks away he puts on an elytra, shoots
 * up (FLY_UP), glides over at cruise height (FLY) and dives down next to the target (FLY_LAND), then takes the elytra
 * off. The elytra is only worn while flying and never dropped.
 */
final class DarkgoFlight {
    private final Darkgo d;
    private LivingEntity target;
    private Vec3 diveFrom = Vec3.ZERO, landAt = Vec3.ZERO;

    DarkgoFlight(Darkgo d) { this.d = d; }

    boolean start(LivingEntity target) {
        if (d.busy() || target == null || !target.isAlive() || !d.onGround()) return false;
        this.target = target;
        d.getNavigation().stop();
        d.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        d.setNoGravity(true);
        d.setDeltaMovement(Vec3.ZERO);
        d.setState(State.FLY_UP);
        d.playSound(SoundEvents.ARMOR_EQUIP_ELYTRA, 1.5F, 1);
        d.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 2, .8F);
        return true;
    }

    private boolean targetOk() {
        double r = DarkgoBalance.ARENA_RANGE;
        return target != null && target.isAlive() && !target.isRemoved() && target.level() == d.level() && d.distanceToSqr(target) <= r * r * 4;
    }

    void upTick() {
        if (!targetOk()) { end(); return; }
        d.setDeltaMovement(Vec3.ZERO);
        d.move(MoverType.SELF, new Vec3(0, DarkgoBalance.FLY_RISE_SPEED, 0));
        d.face(target);
        if (d.stateTicks() == 3) d.setFlying(true);
        trail(true);
        if (d.stateTicks() >= DarkgoBalance.FLY_UP_TICKS) d.setState(State.FLY);
    }

    void flyTick() {
        if (!targetOk()) { end(); return; }
        d.setDeltaMovement(Vec3.ZERO);
        Vec3 land = landingSpot();
        double cruise = Math.max(target.getY(), d.getY() - 2) + DarkgoBalance.FLY_HEIGHT;
        Vec3 to = new Vec3(land.x - d.getX(), Mth.clamp(cruise - d.getY(), -.5, .5), land.z - d.getZ());
        double horizontal = Math.sqrt(to.x * to.x + to.z * to.z);
        Vec3 step = new Vec3(to.x, 0, to.z).normalize().scale(Math.min(horizontal, DarkgoBalance.FLY_SPEED)).add(0, to.y, 0);
        d.move(MoverType.SELF, step);
        if (d.horizontalCollision) d.move(MoverType.SELF, new Vec3(0, .6, 0)); // over walls and hills
        float yaw = (float)(Mth.atan2(to.z, to.x) * (180 / Math.PI)) - 90;
        d.setYRot(yaw); d.setYBodyRot(yaw); d.setYHeadRot(yaw);
        trail(false);
        if (horizontal <= DarkgoBalance.FLY_DIVE_DISTANCE || d.stateTicks() > DarkgoBalance.FLY_MAX_TICKS) {
            diveFrom = d.position(); landAt = land;
            d.setState(State.FLY_LAND);
            d.playSound(SoundEvents.PHANTOM_SWOOP, 2, .7F);
        }
    }

    void landTick() {
        int t = d.stateTicks();
        d.setDeltaMovement(Vec3.ZERO);
        if (t <= DarkgoBalance.FLY_DIVE_TICKS) {
            // A dive: fast down at the end, the elytra folding just before the feet touch.
            float k = t / (float)DarkgoBalance.FLY_DIVE_TICKS, down = k * k;
            Vec3 at = new Vec3(Mth.lerp(k, diveFrom.x, landAt.x), Mth.lerp(down, diveFrom.y, landAt.y), Mth.lerp(k, diveFrom.z, landAt.z));
            d.setPos(at.x, at.y, at.z);
            if (target != null && target.isAlive()) d.face(target);
            if (t == DarkgoBalance.FLY_DIVE_TICKS) touchDown();
            else trail(false);
        }
    }

    private void touchDown() {
        takeOff();
        target = null;
        d.playSound(SoundEvents.ARMOR_EQUIP_ELYTRA, 1.2F, .8F);
        d.superheroLanding();
    }

    /** Elytra off, gravity back (landing, cancel, death). */
    private void takeOff() {
        d.setFlying(false);
        if (d.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) d.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        d.setNoGravity(false);
    }

    /** Target lost mid-flight: he simply drops (he takes no fall damage). */
    private void end() {
        takeOff();
        target = null;
        d.setState(State.IDLE);
    }

    /** Ability cancelled (phase change, reset, death). */
    void cancel() { takeOff(); target = null; }

    /** FLY_LAND_OFFSET from the target, on his side; any free spot around it; the target's own spot otherwise. */
    private Vec3 landingSpot() {
        Vec3 t = target.position();
        double base = Math.atan2(d.getZ() - t.z, d.getX() - t.x);
        for (int i = 0; i < 8; i++) {
            double a = base + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Math.PI / 4;
            Vec3 p = new Vec3(t.x + Math.cos(a) * DarkgoBalance.FLY_LAND_OFFSET, t.y, t.z + Math.sin(a) * DarkgoBalance.FLY_LAND_OFFSET);
            if (d.level().noCollision(d, d.getDimensions(d.getPose()).makeBoundingBox(p))
                    && !d.level().noCollision(d, d.getDimensions(d.getPose()).makeBoundingBox(p.add(0, -.5, 0)))) return p;
        }
        return t;
    }

    private void trail(boolean rocket) {
        if (!(d.level() instanceof ServerLevel server)) return;
        server.sendParticles(rocket ? ParticleTypes.FIREWORK : ParticleTypes.CLOUD, d.getX(), d.getY() + .8, d.getZ(), rocket ? 3 : 1, .15, .1, .15, .02);
        server.sendParticles(Darkgo.DARK, d.getX(), d.getY() + 1, d.getZ(), 2, .3, .3, .3, .01);
    }

    /** Tests. */
    Vec3 landAt() { return landAt; }
}

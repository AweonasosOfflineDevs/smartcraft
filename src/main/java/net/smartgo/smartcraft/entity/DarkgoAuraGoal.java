package net.smartgo.smartcraft.entity;

import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Darkgo's normal fight between abilities. He just walks around on his own ("farming aura"): to a random spot nearby
 * with darkgo_aura_walk_left or _right (picked at random for each walk), then stops and looks around a while, then
 * walks somewhere else. He does not watch or follow anybody. A player who comes too close gets the combo (Darkgo's
 * idleTick); a target too far away sees him fly over with an elytra (DarkgoFlight).
 */
final class DarkgoAuraGoal extends Goal {
    private final Darkgo d;
    private boolean walking;
    private int ticks, pauseFor;
    private DarkgoAnim walk = DarkgoAnim.AURA_WALK_LEFT;

    DarkgoAuraGoal(Darkgo d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

    private LivingEntity target() {
        LivingEntity t = d.getTarget();
        if (t == null || !t.isAlive() || t instanceof Player p && (p.isSpectator() || p.isCreative())) return null;
        return t;
    }
    /** Phase 1 only: from phase 2 on he chases (DarkgoChaseGoal). */
    @Override public boolean canUse() { return !d.busy() && d.phase() < 2; }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    /** Every time an action ends (or he is summoned) he sets off straight ahead at once. */
    @Override public void start() { walkAhead(); }
    @Override public void stop() {
        d.getNavigation().stop();
        if (!d.busy()) d.playAnim(null); // an ability's setState already cleared it
    }

    private void pause() {
        walking = false; ticks = 0;
        pauseFor = d.agitated(DarkgoBalance.WANDER_PAUSE_MIN + d.getRandom().nextInt(DarkgoBalance.WANDER_PAUSE_MAX - DarkgoBalance.WANDER_PAUSE_MIN + 1),
                DarkgoBalance.AGITATED_PAUSE_SHARE);
        d.getNavigation().stop();
        if (d.anim() != null) d.playAnim(null);
    }
    /** Straight ahead, where he is facing (a bit to the side if that is blocked); anywhere if nothing works. */
    private void walkAhead() {
        Vec3 ahead = Vec3.directionFromRotation(0, d.getYRot());
        for (int turn : new int[]{0, 35, -35, 70, -70}) {
            Vec3 dir = ahead.yRot(turn * Mth.DEG_TO_RAD);
            Vec3 to = d.position().add(dir.scale(DarkgoBalance.WANDER_AHEAD));
            var path = d.getNavigation().createPath(net.minecraft.core.BlockPos.containing(to), 1);
            if (path != null && path.canReach() && d.getNavigation().moveTo(path, DarkgoBalance.WANDER_SPEED)) { startWalking(); return; }
        }
        walk();
    }
    private void startWalking() {
        walking = true; ticks = 0;
        walk = d.getRandom().nextBoolean() ? DarkgoAnim.AURA_WALK_LEFT : DarkgoAnim.AURA_WALK_RIGHT;
        d.playAnim(walk);
    }
    private void walk() {
        Vec3 to = DefaultRandomPos.getPos(d, DarkgoBalance.WANDER_RANGE, 4);
        if (to == null || !d.getNavigation().moveTo(to.x, to.y, to.z, DarkgoBalance.WANDER_SPEED)) {
            pause(); pauseFor = 10; // nowhere to go from here: look again soon
            return;
        }
        startWalking();
    }

    @Override public void tick() {
        ticks++;
        LivingEntity t = target();
        // Too far away: he flies over (elytra) instead of walking after it.
        if (t != null && Math.sqrt(Mth.square(t.getX() - d.getX()) + Mth.square(t.getZ() - d.getZ())) > DarkgoBalance.FLY_TRIGGER && d.startFlight(t)) return;
        if (walking) {
            if (d.anim() != walk) d.playAnim(walk);
            if (d.getNavigation().isDone() || ticks > DarkgoBalance.WANDER_MAX_TICKS) pause();
        } else {
            // Looking around while standing.
            if (ticks % 25 == 1) {
                double a = d.getRandom().nextDouble() * Math.PI * 2;
                d.getLookControl().setLookAt(d.getX() + Math.cos(a) * 4, d.getEyeY() + d.getRandom().nextGaussian() * .5, d.getZ() + Math.sin(a) * 4);
            }
            if (ticks >= pauseFor) walk();
        }
    }
}

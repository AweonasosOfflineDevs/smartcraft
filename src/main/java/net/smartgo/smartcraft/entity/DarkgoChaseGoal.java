package net.smartgo.smartcraft.entity;

import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * Phase 2's movement: he runs (darkgo_run) after the player he is hunting (Darkgo picks him at random; another only if
 * that one is gone), as fast as a sprinting player; the blows themselves start from Darkgo's idleTick (DarkgoPhaseTwo.engage). A target too
 * far away gets the elytra flight, as in phase 1.
 */
final class DarkgoChaseGoal extends Goal {
    private final Darkgo d;
    private int ticks;

    DarkgoChaseGoal(Darkgo d) { this.d = d; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

    @Override public boolean canUse() { return d.phase() >= 2 && !d.busy(); }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void start() { ticks = 0; }
    @Override public void stop() {
        d.getNavigation().stop();
        if (!d.busy() && d.anim() == DarkgoAnim.RUN) d.playAnim(null);
    }

    @Override public void tick() {
        if (ticks++ % DarkgoBalance.P2_RETARGET_TICKS == 0) d.p2.retarget();
        LivingEntity t = d.getTarget();
        if (!(t instanceof Player p) || !p.isAlive() || p.isCreative() || p.isSpectator()) {
            d.getNavigation().stop();
            if (d.anim() == DarkgoAnim.RUN) d.playAnim(null);
            return;
        }
        double flat = Math.sqrt(Mth.square(t.getX() - d.getX()) + Mth.square(t.getZ() - d.getZ()));
        if (flat > DarkgoBalance.FLY_TRIGGER && d.startFlight(t)) return;
        d.getLookControl().setLookAt(t, 30, 30);
        if (flat > DarkgoBalance.P2_ENGAGE - .5) {
            if (ticks % 5 == 1 || d.getNavigation().isDone()) d.getNavigation().moveTo(t, DarkgoBalance.P2_RUN_SPEED);
            if (d.anim() != DarkgoAnim.RUN && d.getDeltaMovement().horizontalDistanceSqr() > 1.0E-3) d.playAnim(DarkgoAnim.RUN);
        } else {
            d.getNavigation().stop();
            if (d.anim() == DarkgoAnim.RUN) d.playAnim(null);
        }
    }
}

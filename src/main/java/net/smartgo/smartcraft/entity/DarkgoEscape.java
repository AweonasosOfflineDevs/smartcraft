package net.smartgo.smartcraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.State;
import org.joml.Vector3f;

/**
 * Darkgo cannot be trapped. Every TRAP_CHECK_TICKS while walking around he checks he can still walk somewhere (a path
 * to TRAP_RADIUS blocks away in one of 8 directions, or to his target). Trapped twice in a row:
 * <ul>
 * <li>open sky above (a pit, a walled pen): he builds himself out like a player, jumping and placing stone under his
 *     feet (PILLAR) until he can walk away;</li>
 * <li>a roof over him (a box), or the pillar did not get him out: he gets angry like Kannodi's EUFORIA (RAGE: roars and
 *     swells) and explodes: everything within RAGE_RADIUS breaks, down to (not including) bedrock-like unbreakable blocks,
 *     without dropping anything, and everybody close is hurt and thrown back.</li>
 * </ul>
 * With mobGriefing off he places and breaks nothing: he blinks next to his target instead (or upwards out of the hole).
 */
final class DarkgoEscape {
    private static final DustParticleOptions RAGE = new DustParticleOptions(new Vector3f(.85F, .05F, .05F), 1.6F);
    private final Darkgo d;
    private int checkIn = DarkgoBalance.TRAP_CHECK_TICKS, trappedChecks, steps;
    private BlockPos placeAt;
    /** Jumping out over the rim: waiting to land. */
    private boolean leaping;

    DarkgoEscape(Darkgo d) { this.d = d; }

    /** From Darkgo's idleTick: true if he started an escape. */
    boolean idleTick() {
        if (--checkIn > 0) return false;
        checkIn = DarkgoBalance.TRAP_CHECK_TICKS;
        if (!d.onGround() || !trapped()) { trappedChecks = 0; return false; }
        if (++trappedChecks < 2) return false;
        trappedChecks = 0;
        start();
        return true;
    }

    /**
     * No way out: no path to his target, nor to any of TRAP_TRIES random walkable spots at least TRAP_MIN_DISTANCE away
     * (within TRAP_RADIUS). A tunnel or a cave still has such spots; a pit or a pen does not.
     */
    boolean trapped() {
        LivingEntity target = d.getTarget();
        if (target != null && reaches(d.getNavigation().createPath(target, 1))) return false;
        for (int i = 0; i < DarkgoBalance.TRAP_TRIES; i++) {
            Vec3 p = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(d, DarkgoBalance.TRAP_RADIUS, 6);
            if (p == null || p.distanceToSqr(d.position()) < DarkgoBalance.TRAP_MIN_DISTANCE * DarkgoBalance.TRAP_MIN_DISTANCE) continue;
            if (reaches(d.getNavigation().createPath(BlockPos.containing(p), 1))) return false;
        }
        return true;
    }
    private static boolean reaches(Path path) { return path != null && path.canReach() && path.getNodeCount() > 1; }

    private boolean griefing() { return d.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING); }

    /** Tests: start the escape now, as if trapped. */
    void start() {
        d.getNavigation().stop();
        // Phase 2 changes no block at all: out of anything in a blink.
        if (!griefing() || d.phase() >= 2) { blinkOut(); return; }
        steps = 0; placeAt = null; leaping = false;
        if (roofed()) rage();
        else d.setState(State.PILLAR);
    }
    /** Something solid over his head within PILLAR_MAX blocks: building up would not get him out. */
    private boolean roofed() {
        BlockPos head = d.blockPosition().above(3);
        for (int i = 0; i < DarkgoBalance.PILLAR_MAX; i++) if (!free(head.above(i))) return true;
        return false;
    }
    private boolean free(BlockPos pos) { return d.level().getBlockState(pos).getCollisionShape(d.level(), pos).isEmpty(); }

    // ---------------------------------------------------------------- PILLAR: jump, stone under the feet, again
    void pillarTick() {
        d.getNavigation().stop();
        d.xxa = d.zza = 0;
        if (leaping) {
            if (d.onGround() && d.stateTicks() > 4 || d.stateTicks() > 60) done();
            return;
        }
        d.setDeltaMovement(0, d.getDeltaMovement().y, 0);
        if (placeAt != null && d.getY() >= placeAt.getY() + 1.05) {
            // At the top of the jump: stone where his feet were.
            if (d.level().getBlockState(placeAt).canBeReplaced()) {
                d.level().setBlock(placeAt, Blocks.STONE.defaultBlockState(), 3);
                d.swing(InteractionHand.MAIN_HAND);
                d.playSound(SoundEvents.STONE_PLACE, 1, .9F);
                steps++;
            }
            placeAt = null;
        }
        if (d.onGround() && placeAt == null && d.stateTicks() > 2) {
            // High enough to clear the rim: jump out (towards his target if that way is open).
            Vec3 out = steps > 0 ? rimExit() : null;
            if (out != null) {
                d.setDeltaMovement(out.x * DarkgoBalance.PILLAR_LEAP_SPEED, DarkgoBalance.PILLAR_JUMP + .05, out.z * DarkgoBalance.PILLAR_LEAP_SPEED);
                d.hasImpulse = true;
                d.setYRot((float)(Mth.atan2(out.z, out.x) * Mth.RAD_TO_DEG) - 90); d.setYBodyRot(d.getYRot());
                leaping = true;
                d.resetStateTicks();
                return;
            }
            if (steps > 0 && !trapped()) { done(); return; }
            if (steps >= DarkgoBalance.PILLAR_MAX || !free(d.blockPosition().above(3)) || d.stateTicks() > DarkgoBalance.PILLAR_MAX * 12) { rage(); return; }
            placeAt = d.blockPosition();
            d.setDeltaMovement(0, DarkgoBalance.PILLAR_JUMP, 0);
            d.hasImpulse = true;
        }
    }
    private void done() {
        leaping = false;
        d.setState(State.IDLE);
    }
    /**
     * A direction he can jump out along: nothing in the way at his feet and the two blocks above, from 1 to 3 blocks
     * away, but blocked at the bottom of the pit (it is the rim he has just cleared). His target's direction first.
     */
    private Vec3 rimExit() {
        LivingEntity t = d.getTarget();
        double first = t != null ? Math.atan2(t.getZ() - d.getZ(), t.getX() - d.getX()) : d.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < 8; i++) {
            double a = first + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 4;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            boolean clear = true;
            for (int k = 1; k <= 3 && clear; k++) {
                BlockPos p = BlockPos.containing(d.getX() + dir.x * k, d.getY() + .1, d.getZ() + dir.z * k);
                clear = free(p) && free(p.above()) && free(p.above(2));
            }
            if (clear) return dir;
        }
        return null;
    }

    // ---------------------------------------------------------------- RAGE: Kannodi's EUFORIA roar, then the blast
    private void rage() {
        d.getNavigation().stop();
        d.setDeltaMovement(Vec3.ZERO);
        d.setState(State.RAGE);
        d.playSound(SoundEvents.RAVAGER_ROAR, 2, .7F);
        d.playSound(SoundEvents.TOTEM_USE, .8F, .5F);
        if (d.level() instanceof ServerLevel server) {
            server.sendParticles(RAGE, d.getX(), d.getY() + 1, d.getZ(), 60, .5, .9, .5, .08);
            server.sendParticles(ParticleTypes.ANGRY_VILLAGER, d.getX(), d.getY() + 2.4, d.getZ(), 6, .4, .2, .4, 0);
        }
    }
    void rageTick() {
        d.getNavigation().stop();
        d.setDeltaMovement(0, Math.min(0, d.getDeltaMovement().y), 0);
        if (d.level() instanceof ServerLevel server) {
            server.sendParticles(RAGE, d.getX(), d.getY() + 1, d.getZ(), 4, .5, .8, .5, .03);
            if (d.stateTicks() % 8 == 0) d.playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .8F);
        }
        if (d.stateTicks() >= DarkgoBalance.RAGE_TICKS) { explode(); d.setState(State.IDLE); }
    }
    private void explode() {
        if (!(d.level() instanceof ServerLevel server)) return;
        double r = DarkgoBalance.RAGE_RADIUS;
        Vec3 c = d.position().add(0, 1, 0);
        // Everything breaks except unbreakable blocks (bedrock, barriers...), and nothing drops.
        int ri = Mth.ceil(r);
        BlockPos center = BlockPos.containing(c);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-ri, -ri, -ri), center.offset(ri, ri, ri))) {
            if (pos.distToCenterSqr(c) > r * r) continue;
            var state = server.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(server, pos) < 0) continue;
            if (server.random.nextInt(8) == 0) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 3, .3, .3, .3, .1);
            server.setBlock(pos.immutable(), Blocks.AIR.defaultBlockState(), 3);
        }
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(r + 1), e -> e != d && e.isAlive())) {
            double dist = e.position().distanceTo(d.position());
            if (dist > r + 1) continue;
            float k = (float)(1 - dist / (r + 1));
            e.hurt(d.damageSources().explosion(d, d), DarkgoBalance.RAGE_DAMAGE * Math.max(.25F, k));
            Vec3 push = e.position().subtract(d.position()).multiply(1, 0, 1).normalize().scale(1.6 * k).add(0, .6 * k, 0);
            e.push(push.x, push.y, push.z);
            e.hurtMarked = true;
        }
        server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 2, .5, .5, .5, 0);
        server.sendParticles(RAGE, c.x, c.y, c.z, 120, r * .4, r * .4, r * .4, .2);
        d.playSound(SoundEvents.GENERIC_EXPLODE, 4, .6F);
        d.playSound(SoundEvents.WITHER_BREAK_BLOCK, 2, .6F);
    }

    /** mobGriefing off: no building or breaking. He blinks next to his target, or straight up out of the hole. */
    private void blinkOut() {
        LivingEntity t = d.getTarget();
        Vec3 from = d.position();
        BlockPos to;
        if (t != null) {
            double a = d.getRandom().nextDouble() * Math.PI * 2;
            to = d.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(t.getX() + Math.cos(a) * 3, t.getY(), t.getZ() + Math.sin(a) * 3));
        } else to = d.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, d.blockPosition());
        d.teleportTo(to.getX() + .5, to.getY(), to.getZ() + .5);
        if (d.level() instanceof ServerLevel server) {
            server.sendParticles(Darkgo.DARK, from.x, from.y + 1, from.z, 30, .4, .8, .4, .05);
            server.sendParticles(Darkgo.DARK, d.getX(), d.getY() + 1, d.getZ(), 30, .4, .8, .4, .05);
        }
        d.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5F, .6F);
    }

    void cancel() { placeAt = null; leaping = false; }
    int steps() { return steps; }
}

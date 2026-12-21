package net.smartgo.smartcraft.entity;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.Ability;
import net.smartgo.smartcraft.entity.Darkgo.State;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Phase 2's Forcejeo: Darkgo rushes a random player and swings at them with one arm, then the other; the player
 * catches both and they lock hands in a struggle of strength. The player mashes space (the client sends the presses,
 * the server keeps the grip): each press pushes him back, he pushes harder every tick. Both lean towards whoever is
 * winning. If the player wins, he is thrown off balance and the winner's first blow sends him flying back; if he
 * wins, he lets go and punches the player off their feet. Server side; the client reads the state, the synched grip
 * and target (poses, the bar, the space key) from Darkgo's synched data.
 */
final class DarkgoGrapple {
    private final Darkgo d;
    private Player target;
    /** -1 (he wins) .. +1 (the player wins). */
    private float grip;
    /** Presses received since the last tick. */
    private int pending;
    private Vec3 flingDir = Vec3.ZERO;
    private boolean landed;
    private int down;
    /** Tests: how the last struggle ended (1 the player won, -1 he won, 0 none yet). */
    private int lastResult;

    DarkgoGrapple(Darkgo d) { this.d = d; }

    private ServerLevel server() { return d.level() instanceof ServerLevel s ? s : null; }
    Player target() { return target; }
    float grip() { return grip; }
    int lastResult() { return lastResult; }

    static boolean grappling(State s) {
        return s == State.GRAPPLE_WINDUP || s == State.GRAPPLE_DASH || s == State.GRAPPLE_CATCH || s == State.GRAPPLE_LOCK
                || s == State.GRAPPLE_OPEN || s == State.GRAPPLE_FLUNG || s == State.GRAPPLE_SMASH;
    }
    private boolean valid(Player p) {
        double r = DarkgoBalance.ARENA_RANGE;
        return p != null && p.isAlive() && !p.isRemoved() && p.level() == d.level() && !p.isSpectator() && !p.isCreative() && d.distanceToSqr(p) <= r * r;
    }

    // ---------------------------------------------------------------- the rush
    /** The AI: a random player within GRAPPLE_RANGE. */
    boolean start() {
        List<Player> all = d.fighters(DarkgoBalance.GRAPPLE_RANGE);
        return !all.isEmpty() && start(all.get(d.getRandom().nextInt(all.size())));
    }
    boolean start(Player p) {
        if (d.busy() || !valid(p)) return false;
        target = p; grip = 0; pending = 0; landed = false;
        d.getNavigation().stop(); d.setDeltaMovement(Vec3.ZERO); d.setNoGravity(true);
        d.face(p);
        d.grappleSync(p.getId(), 0);
        d.setState(State.GRAPPLE_WINDUP);
        d.playAnim(DarkgoAnim.CHARGE_APPROACH);
        d.playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.6F, .5F);
        d.playSound(SoundEvents.RAVAGER_ROAR, .6F, 1.4F);
        return true;
    }
    void windupTick() {
        if (!valid(target)) { end(); return; }
        still();
        d.face(target);
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 2 == 0) server.sendParticles(DarkgoPhaseTwo.BLACK, d.getX(), d.getY() + 1, d.getZ(), 5, .6, .8, .6, .04);
        if (d.stateTicks() >= DarkgoBalance.GRAPPLE_WINDUP_TICKS) {
            d.setState(State.GRAPPLE_DASH);
            AbilityNetwork.darkgoLook(d, target, DarkgoBalance.DASH_FOCUS_TICKS);
            d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, .5F);
            d.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5F, 1.6F);
        }
    }
    /** The spot in front of the target, on his side, where he plants himself. */
    private Vec3 standPoint() {
        Vec3 away = new Vec3(d.getX() - target.getX(), 0, d.getZ() - target.getZ());
        if (away.lengthSqr() < 1.0E-4) away = Vec3.directionFromRotation(0, target.getYRot());
        return target.position().add(away.normalize().scale(DarkgoBalance.GRAPPLE_STAND));
    }
    void dashTick() {
        if (!valid(target)) { end(); return; }
        Vec3 stand = standPoint(), to = stand.subtract(d.position());
        double dist = to.length();
        if (dist <= DarkgoBalance.GRAPPLE_DASH_SPEED || d.stateTicks() > DarkgoBalance.GRAPPLE_DASH_MAX_TICKS) { arrive(stand); return; }
        Vec3 before = d.position();
        d.move(MoverType.SELF, to.scale(DarkgoBalance.GRAPPLE_DASH_SPEED / dist));
        d.setDeltaMovement(Vec3.ZERO);
        d.face(target);
        ServerLevel server = server();
        if (server != null) {
            server.sendParticles(DarkgoPhaseTwo.BLACK, before.x, before.y + 1, before.z, 6, .3, .6, .3, .01);
            server.sendParticles(ParticleTypes.CLOUD, before.x, before.y + .2, before.z, 2, .2, .05, .2, .02);
        }
        if (d.position().distanceToSqr(before) < .01) arrive(stand); // a wall: he blinks the rest of the way
    }
    /** Right in front of them: the swings start; the target is held in place and looks at him until it is over. */
    private void arrive(Vec3 stand) {
        if (d.position().distanceToSqr(stand) > .01) d.moveTo(stand.x, stand.y, stand.z, d.getYRot(), 0);
        d.setDeltaMovement(Vec3.ZERO);
        d.setNoGravity(false);
        d.face(target);
        d.playAnim(null); // the swings and the lock are procedural poses
        Darkgo.root(target, true);
        AbilityNetwork.darkgoLook(d, target, DarkgoBalance.GRAPPLE_CATCH_TICKS + DarkgoBalance.GRAPPLE_MAX_TICKS + 5);
        d.setState(State.GRAPPLE_CATCH);
        d.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.6F, .6F);
    }

    // ---------------------------------------------------------------- the catch and the lock
    /** Keeps both where they are: he re-plants himself if the target was pushed away. */
    private void hold() {
        still();
        if (d.distanceTo(target) > DarkgoBalance.GRAPPLE_STAND + .7) { Vec3 p = standPoint(); d.moveTo(p.x, p.y, p.z, d.getYRot(), 0); }
        d.face(target);
    }
    void catchTick() {
        if (!valid(target)) { end(); return; }
        hold();
        int t = d.stateTicks();
        if (t == 2 || t == DarkgoBalance.GRAPPLE_CATCH_FIRST + 2) d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, .7F);
        if (t == DarkgoBalance.GRAPPLE_CATCH_FIRST || t == DarkgoBalance.GRAPPLE_CATCH_SECOND) grab(t == DarkgoBalance.GRAPPLE_CATCH_SECOND);
        if (t >= DarkgoBalance.GRAPPLE_CATCH_TICKS) {
            pending = 0;
            d.setState(State.GRAPPLE_LOCK);
            d.playSound(SoundEvents.RAVAGER_ROAR, 1.2F, .8F);
        }
    }
    /** A fist caught in the player's hand: a slap, a jolt of dust. */
    private void grab(boolean second) {
        Vec3 at = hands();
        d.level().playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 1.5F, second ? .6F : .8F);
        d.level().playSound(null, at.x, at.y, at.z, SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.HOSTILE, 2, .6F);
        ServerLevel server = server();
        if (server != null) {
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 12, .15, .15, .15, .4);
            server.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 4, .1, .1, .1, .05);
        }
    }
    /** Where their hands meet. */
    private Vec3 hands() { return d.position().add(target.position()).scale(.5).add(0, 1.35, 0); }
    /** A space press from the target's client (only while locked). */
    void press(ServerPlayer player, int count) {
        if (d.state() != State.GRAPPLE_LOCK || player != target || count <= 0) return;
        pending = Math.min(pending + Math.min(count, DarkgoBalance.GRAPPLE_MAX_PRESSES), DarkgoBalance.GRAPPLE_MAX_PRESSES * 2);
    }
    void lockTick() {
        if (!valid(target)) { end(); return; }
        hold();
        int t = d.stateTicks();
        grip += pending * DarkgoBalance.GRAPPLE_PRESS - (DarkgoBalance.GRAPPLE_PULL + DarkgoBalance.GRAPPLE_PULL_GROWTH * t);
        pending = 0;
        grip = Mth.clamp(grip, -1, 1);
        d.grappleSync(target.getId(), grip);
        // Both straining: the ground gives under their feet, sparks where the hands meet.
        ServerLevel server = server();
        if (server != null && t % 4 == 0) {
            Vec3 at = hands();
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 3, .2, .15, .2, .2);
            server.sendParticles(DarkgoPhaseTwo.RED, at.x, at.y, at.z, 1, .2, .15, .2, .01);
            var below = d.level().getBlockState(BlockPos.containing(d.position()).below());
            if (!below.isAir()) {
                var dust = new BlockParticleOption(ParticleTypes.BLOCK, below);
                server.sendParticles(dust, d.getX(), d.getY() + .05, d.getZ(), 3, .3, 0, .3, .05);
                server.sendParticles(dust, target.getX(), target.getY() + .05, target.getZ(), 3, .3, 0, .3, .05);
            }
        }
        if (t % 10 == 0) {
            d.playSound(SoundEvents.WARDEN_HEARTBEAT, 1.2F, .7F + .15F * Math.abs(grip));
            d.playSound(SoundEvents.ARMOR_EQUIP_CHAIN, 1, .5F + .3F * (grip + 1));
        }
        if (grip >= 1) won();
        else if (grip <= -1) lost();
        else if (t >= DarkgoBalance.GRAPPLE_MAX_TICKS) { if (grip > 0) won(); else lost(); }
    }

    // ---------------------------------------------------------------- the player wins: off balance, then thrown back
    private void won() {
        lastResult = 1;
        Darkgo.root(target, false);
        AbilityNetwork.darkgoLook(d, target, 0);
        d.grappleSync(-1, 1);
        // He staggers a step back.
        Vec3 back = d.position().subtract(target.position()).multiply(1, 0, 1);
        if (back.lengthSqr() > 1.0E-4) d.move(MoverType.SELF, back.normalize().scale(.8));
        d.setState(State.GRAPPLE_OPEN);
        d.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2, .5F);
        d.playSound(SoundEvents.WITHER_HURT, 1, .6F);
        if (target instanceof ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(2, 40, 10));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Darkgo perdió el equilibrio").withStyle(ChatFormatting.YELLOW)));
            sp.connection.send(new ClientboundSetTitleTextPacket(Component.literal("¡GOLPÉALO!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        }
        ServerLevel server = server();
        if (server != null) server.sendParticles(ParticleTypes.CLOUD, d.getX(), d.getY() + .1, d.getZ(), 12, .5, .05, .5, .08);
    }
    void openTick() {
        still();
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 6 == 0)
            server.sendParticles(ParticleTypes.CRIT, d.getX(), d.getY() + d.getBbHeight() + .2, d.getZ(), 3, .25, .05, .25, .05);
        if (d.stateTicks() >= DarkgoBalance.GRAPPLE_OPEN_TICKS) end();
    }
    /**
     * Every blow on him while he grapples: the one holding him cannot hit him (-1: cancelled); the winner's first blow
     * while he is off balance lands harder and throws him back.
     */
    float hurt(DamageSource source, float amount) {
        State s = d.state();
        if ((s == State.GRAPPLE_CATCH || s == State.GRAPPLE_LOCK) && target != null && source.getEntity() == target) return -1;
        if (s == State.GRAPPLE_OPEN && target != null && source.getEntity() == target && source.getDirectEntity() == target) {
            fling();
            return amount + DarkgoBalance.GRAPPLE_WIN_BONUS_DAMAGE;
        }
        return amount;
    }
    private void fling() {
        Vec3 away = d.position().subtract(target.position()).multiply(1, 0, 1);
        flingDir = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, d.getYRot()).scale(-1) : away.normalize();
        landed = false;
        d.setState(State.GRAPPLE_FLUNG);
        d.setDeltaMovement(0, DarkgoBalance.GRAPPLE_FLING_LIFT, 0);
        d.hasImpulse = true;
        d.playSound(SoundEvents.GENERIC_EXPLODE, .9F, 1.2F);
        d.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 2, .6F);
        d.playSound(SoundEvents.ANVIL_LAND, .6F, .6F);
        ServerLevel server = server();
        if (server != null) {
            server.sendParticles(ParticleTypes.EXPLOSION, d.getX(), d.getY() + 1.2, d.getZ(), 1, 0, 0, 0, 0);
            server.sendParticles(ParticleTypes.CRIT, d.getX(), d.getY() + 1.2, d.getZ(), 30, .3, .4, .3, .6);
        }
    }
    void flungTick() {
        int t = d.stateTicks();
        d.getNavigation().stop(); d.xxa = d.zza = 0;
        Vec3 v = d.getDeltaMovement();
        d.setDeltaMovement(0, v.y, 0);
        if (landed) { if (++down >= DarkgoBalance.GRAPPLE_DOWN_TICKS) end(); return; }
        if (t <= DarkgoBalance.GRAPPLE_FLING_TICKS) {
            Vec3 before = d.position();
            d.move(MoverType.SELF, flingDir.scale(DarkgoBalance.GRAPPLE_FLING_SPEED * (1 - t / (DarkgoBalance.GRAPPLE_FLING_TICKS + 4F))));
            ServerLevel server = server();
            if (server != null) server.sendParticles(ParticleTypes.CLOUD, before.x, before.y + .8, before.z, 2, .2, .2, .2, .01);
            return;
        }
        if (d.onGround() || t > DarkgoBalance.GRAPPLE_FLING_TICKS + 40) {
            landed = true; down = 0;
            d.playSound(SoundEvents.GENERIC_BIG_FALL, 2, .6F);
            d.playSound(SoundEvents.ANVIL_LAND, .5F, .5F);
            ServerLevel server = server();
            var below = d.level().getBlockState(BlockPos.containing(d.position()).below());
            if (server != null && !below.isAir())
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), d.getX(), d.getY() + .1, d.getZ(), 30, .8, .1, .8, .15);
        }
    }
    /** Tests: on the ground after being thrown. */
    boolean landed() { return landed; }

    // ---------------------------------------------------------------- he wins: he lets go and punches them off their feet
    private void lost() {
        lastResult = -1;
        d.grappleSync(-1, -1);
        d.setState(State.GRAPPLE_SMASH);
        d.playAnim(DarkgoAnim.CROSS);
        d.playSound(SoundEvents.RAVAGER_ROAR, 1.5F, .9F);
        d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, .6F);
    }
    void smashTick() {
        if (!valid(target)) { end(); return; }
        still();
        int t = d.stateTicks(), impact = Math.max(1, DarkgoAnim.CROSS.ticks());
        if (t < impact) d.face(target);
        if (t == impact) {
            Darkgo.root(target, false);
            AbilityNetwork.darkgoLook(d, target, 0);
            target.invulnerableTime = 0;
            target.hurt(d.damageSources().mobAttack(d), DarkgoBalance.GRAPPLE_LOSE_DAMAGE);
            target.knockback(DarkgoBalance.GRAPPLE_LOSE_KNOCKBACK, d.getX() - target.getX(), d.getZ() - target.getZ());
            target.push(0, DarkgoBalance.GRAPPLE_LOSE_LIFT, 0);
            target.hurtMarked = true;
            Vec3 at = hands();
            d.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2, .5F);
            d.playSound(SoundEvents.GENERIC_EXPLODE, 1, 1.3F);
            ServerLevel server = server();
            if (server != null) {
                server.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                server.sendParticles(DarkgoPhaseTwo.RED, at.x, at.y, at.z, 16, .3, .3, .3, .2);
            }
        }
        if (t >= impact + DarkgoBalance.GRAPPLE_SMASH_RECOVER) end();
    }

    // ---------------------------------------------------------------- shared
    private void still() { d.getNavigation().stop(); d.xxa = d.zza = 0; d.setDeltaMovement(0, Math.min(0, d.getDeltaMovement().y), 0); }
    /** Over (or cancelled): the target is released, he goes back to the fight. */
    void end() {
        release();
        if (grappling(d.state())) d.setState(State.IDLE);
        d.abilityEnded(Ability.GRAPPLE);
    }
    private void release() {
        if (target != null) {
            Darkgo.root(target, false);
            if (target instanceof ServerPlayer sp && !sp.hasDisconnected()) AbilityNetwork.darkgoLook(d, target, 0);
        }
        target = null; pending = 0; grip = 0;
        d.grappleSync(-1, 0);
        d.playAnim(null);
        d.setNoGravity(false);
    }
    /** Death, phase change, reset: let go, nothing pending (the caller puts him back to IDLE). */
    void cancel() { if (target != null || grappling(d.state())) release(); }
}

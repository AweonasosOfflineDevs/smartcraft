package net.smartgo.smartcraft.entity;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.State;

import static net.smartgo.smartcraft.entity.DarkgoBalance.*;

/**
 * Darkgo's phase 3, «Desconexión total» (docs/darkgo.md, "Fase 3"), after El Cubo. On top of phase 2's moves:
 * Rollback (a checkpoint copy: break it and he hangs, «Sin respuesta», taking hits whole; leave it and he rolls back),
 * Lag (everyone snapped back to where they were 2 s before), Copias corruptas (two copies and him, the same combo),
 * Pantalla azul (blue screens, safe squares, the rest is hurt) and Kick (he holds a player up until the others hit him
 * free, or throws them). At 10 % health, the Apagado final. No block is ever changed.
 */
final class DarkgoPhaseThree {
    private final Darkgo d;
    DarkgoPhaseThree(Darkgo d) { this.d = d; }
    private DarkgoAttacks a() { return d.attacks; }
    @Nullable private ServerLevel server() { return d.level() instanceof ServerLevel s ? s : null; }
    private long now() { return d.level().getGameTime(); }

    /** Where each player stood over the last ticks (newest first), for the Lag. */
    private final Map<UUID, ArrayDeque<Vec3>> history = new HashMap<>();
    // Rollback
    @Nullable private DarkgoGhost checkpoint;
    private float savedHealth;
    private long checkpointEnd;
    // Lag
    private final Set<UUID> lagged = new HashSet<>();
    private long lagSnap = -1;
    // Copias corruptas
    @Nullable private Player splitTarget;
    private final List<DarkgoGhost> copies = new ArrayList<>();
    @Nullable private DarkgoAnim splitCombo;
    private int splitHit;
    // Pantalla azul
    private final List<Vec3> safe = new ArrayList<>();
    private double bsodY;
    // Kick
    @Nullable private Player kickTarget;
    private int kickHits;
    // Passive attacks: the arena's middle (where phase 3 began), warned bolts still to land, the mobs alive
    @Nullable private Vec3 centre;
    private final List<double[]> passiveBolts = new ArrayList<>();
    private final List<net.minecraft.world.entity.Mob> passiveMobs = new ArrayList<>();
    private int passiveClock;
    /** Tests switch them off to watch one move alone. */
    boolean passivesOn = true;
    // La Fuerza
    @Nullable private Player forceTarget;
    private static final int FORCE_PRESS_GAP = 2;
    private long forcePressAt = Long.MIN_VALUE / 2;
    private Vec3 forceFrom = Vec3.ZERO, forceFloor = Vec3.ZERO, forceDragEnd = Vec3.ZERO;
    private int forceRound, forceMisses, forceResult;

    // ================================================================ every tick in phase 3
    void tick() {
        ServerLevel server = server();
        if (server == null) return;
        for (Player p : d.fighters(P3_RANGE)) {
            ArrayDeque<Vec3> h = history.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
            h.addFirst(p.position());
            while (h.size() > LAG_BACK + 2) h.removeLast();
        }
        if (d.tickCount % 100 == 0) history.keySet().removeIf(id -> server.getPlayerByUUID(id) == null);
        // The checkpoint runs out: back he goes.
        if (checkpoint != null && now() >= checkpointEnd) rollback();
        if (lagSnap >= 0 && now() >= lagSnap) snapBack(server);
        passives(server);
        // Apagado final: at 10 %, whatever he is doing (not mid-cube).
        State s = d.state();
        if (s != State.SHUTDOWN && !d.cubeState() && s != State.TRANSITION && d.getHealth() <= d.getMaxHealth() * SHUTDOWN_AT && d.isAlive())
            startShutdown();
    }
    static void tell(Player p, Component title, Component subtitle) {
        if (!(p instanceof ServerPlayer sp)) return;
        sp.connection.send(new ClientboundSetTitlesAnimationPacket(4, 40, 10));
        sp.connection.send(new ClientboundSetTitleTextPacket(title));
        sp.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
    }
    private void bar(Component text) { for (Player p : d.fighters(P3_RANGE)) p.displayClientMessage(text, true); }
    private void pixels(Vec3 at, int n) {
        ServerLevel server = server();
        if (server == null) return;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RED_CONCRETE.defaultBlockState()), at.x, at.y + 1, at.z, n, .35, .8, .35, .2);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACK_CONCRETE.defaultBlockState()), at.x, at.y + 1, at.z, n, .35, .8, .35, .2);
    }

    // ================================================================ Rollback
    boolean rollbackReady() { return checkpoint == null; }
    boolean startRollback() {
        if (checkpoint != null) return false;
        a().still();
        d.setState(State.CHECKPOINT);
        d.playSound(SoundEvents.BEACON_POWER_SELECT, 2, 1.6F);
        return true;
    }
    void checkpointTick() {
        a().still();
        if (d.stateTicks() < CHECKPOINT_CAST) return;
        ServerLevel server = server();
        if (server != null) {
            checkpointEnd = now() + CHECKPOINT_LIFE;
            checkpoint = DarkgoGhost.spawn(server, d, DarkgoGhost.CHECKPOINT, d.position(), d.getYRot(), CHECKPOINT_HITS, checkpointEnd);
            if (checkpoint != null) checkpoint.setAnim(DarkgoAnim.SHADOW_STANCE);
            savedHealth = d.getHealth();
            bar(Component.literal("¡Darkgo guardó un punto de control! Rompe su copia (" + CHECKPOINT_HITS + " golpes) antes de " + CHECKPOINT_LIFE / 20 + " s")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            d.playSound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 2, .7F);
            // He blinks a few steps away from it so it stands on its own.
            Vec3 away = d.position().add(Vec3.directionFromRotation(0, d.getYRot() + 180).scale(3));
            Vec3 g = a().ground(away.x, away.z, d.getY());
            if (g != null && d.level().noCollision(d, d.getBoundingBox().move(g.subtract(d.position())))) d.teleportTo(g.x, g.y, g.z);
        }
        d.setState(State.IDLE);
        d.abilityEnded(Darkgo.Ability.ROLLBACK);
    }
    /** The players broke it: he hangs. */
    void checkpointBroken(DarkgoGhost ghost) {
        if (ghost != checkpoint) return;
        checkpoint = null;
        d.cancelLegion();
        d.setState(State.HUNG);
        d.hungBar(true);
        d.playSound(SoundEvents.BEACON_DEACTIVATE, 3, .5F);
        d.playSound(SoundEvents.GLASS_BREAK, 2, .4F);
        for (Player p : d.fighters(P3_RANGE))
            tell(p, Component.literal("DARKGO").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD),
                    Component.literal("(Sin respuesta) — ¡pégale ahora!").withStyle(ChatFormatting.GRAY));
    }
    void hungTick() {
        a().still();
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 8 == 0)
            server.sendParticles(ParticleTypes.WHITE_ASH, d.getX(), d.getY() + 1, d.getZ(), 12, .4, .9, .4, .01);
        if (d.stateTicks() >= HUNG_TICKS) {
            d.hungBar(false);
            d.setState(State.IDLE);
            d.playSound(SoundEvents.BEACON_ACTIVATE, 2, .6F);
            d.huntNow();
        }
    }
    /** Time ran out: back to the copy, with the health he had then. */
    private void rollback() {
        DarkgoGhost ghost = checkpoint;
        checkpoint = null;
        if (ghost == null) return;
        Vec3 from = d.position(), to = ghost.position();
        d.cancelLegion();
        d.teleportTo(to.x, to.y, to.z);
        d.setYRot(ghost.getYRot()); d.setYBodyRot(ghost.getYRot()); d.setYHeadRot(ghost.getYRot());
        if (savedHealth > d.getHealth()) d.setHealth(savedHealth);
        ghost.discard();
        pixels(from, 20); pixels(to, 20);
        d.playSound(SoundEvents.ENDERMAN_TELEPORT, 2, .5F);
        d.playSound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.get(), 2, .6F);
        bar(Component.literal("ROLLBACK").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
    }
    /** Tests. */
    @Nullable DarkgoGhost checkpoint() { return checkpoint; }
    void expireCheckpointNow() { checkpointEnd = now(); }

    // ================================================================ Lag
    boolean startLag() {
        List<Player> all = d.fighters(P3_RANGE);
        if (all.isEmpty()) return false;
        a().still();
        lagged.clear();
        for (Player p : all) {
            lagged.add(p.getUUID());
            a().fx(DarkgoAttacks.FX_LAG, p.position(), p.getId(), 0, 1, LAG_DELAY);
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, LAG_FATIGUE, 2), d);
            p.displayClientMessage(Component.literal("LAG  ▮▯▮▯  ping 9999 ms").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        }
        lagSnap = now() + LAG_DELAY;
        d.setState(State.LAG_CAST);
        d.playSound(SoundEvents.BEACON_AMBIENT, 3, .5F);
        return true;
    }
    void lagCastTick() {
        a().still();
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 3 == 0)
            server.sendParticles(DarkgoPhaseTwo.RED, d.getX(), d.getY() + 1.2, d.getZ(), 6, .6, .8, .6, .05);
        if (d.stateTicks() >= LAG_CAST) { d.setState(State.IDLE); d.abilityEnded(Darkgo.Ability.LAG); }
    }
    private void snapBack(ServerLevel server) {
        lagSnap = -1;
        for (UUID id : lagged) {
            Player p = server.getPlayerByUUID(id);
            ArrayDeque<Vec3> h = history.get(id);
            if (p == null || !p.isAlive() || h == null || h.isEmpty() || p.distanceToSqr(d) > P3_RANGE * P3_RANGE * 4) continue;
            Vec3 back = h.size() > LAG_BACK ? h.toArray(new Vec3[0])[LAG_BACK] : h.getLast();
            pixels(p.position(), 6);
            p.teleportTo(back.x, back.y, back.z);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            p.fallDistance = 0;
            server.playSound(null, back.x, back.y, back.z, SoundEvents.CHORUS_FRUIT_TELEPORT, net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, .5F);
        }
        lagged.clear();
    }

    // ================================================================ Copias corruptas
    boolean startSplit() {
        List<Player> all = d.fighters(SPLIT_RANGE);
        ServerLevel server = server();
        if (all.isEmpty() || server == null) return false;
        Player target = all.get(d.getRandom().nextInt(all.size()));
        // Three spots around the player; he takes one at random, the copies the others.
        List<Vec3> spots = new ArrayList<>();
        double off = d.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i <= SPLIT_COPIES; i++) {
            double ang = off + i * Math.PI * 2 / (SPLIT_COPIES + 1);
            Vec3 g = a().ground(target.getX() + Math.cos(ang) * SPLIT_RADIUS, target.getZ() + Math.sin(ang) * SPLIT_RADIUS, target.getY());
            spots.add(g != null ? g : target.position().add(Math.cos(ang) * SPLIT_RADIUS, 0, Math.sin(ang) * SPLIT_RADIUS));
        }
        Collections.shuffle(spots, new Random(d.getRandom().nextLong()));
        a().still();
        pixels(d.position(), 15);
        splitTarget = target;
        clearCopies(false);
        Vec3 mine = spots.get(0);
        d.teleportTo(mine.x, mine.y, mine.z);
        d.face(target);
        for (int i = 1; i < spots.size(); i++) {
            Vec3 s = spots.get(i);
            float yaw = yawTo(s, target.position());
            DarkgoGhost copy = DarkgoGhost.spawn(server, d, DarkgoGhost.COPY, s, yaw, 1, Long.MAX_VALUE);
            if (copy != null) { copy.setAnim(DarkgoAnim.SHADOW_STANCE); copies.add(copy); }
            pixels(s, 10);
        }
        pixels(mine, 10);
        d.setState(State.SPLIT);
        d.playAnim(DarkgoAnim.SHADOW_STANCE);
        d.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 3, .6F);
        return true;
    }
    private static float yawTo(Vec3 from, Vec3 to) { return (float)(Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90; }
    void splitTick() {
        int t = d.stateTicks();
        Player target = splitTarget;
        copies.removeIf(DarkgoGhost::isRemoved);
        if (target == null || !target.isAlive() || target.isRemoved()) { endSplit(); return; }
        a().still();
        d.face(target);
        int dashAt = SPLIT_GATHER, comboAt = SPLIT_GATHER + SPLIT_DASH;
        if (t == dashAt) {
            List<DarkgoAnim> combos = DarkgoAnim.COMBOS;
            splitCombo = combos.get(d.getRandom().nextInt(combos.size()));
            d.playAnim(DarkgoAnim.RUN);
            for (DarkgoGhost c : copies) c.setAnim(DarkgoAnim.RUN);
            d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, .5F);
        }
        if (t >= dashAt && t < comboAt) {
            // All dash in together, stopping at arm's length.
            double k = 1.0 / Math.max(1, comboAt - t);
            Vec3 goal = target.position();
            Vec3 step = stepTowards(d.position(), goal, k);
            d.setPos(step.x, d.getY(), step.z);
            for (DarkgoGhost c : copies) { Vec3 cs = stepTowards(c.position(), goal, k); c.place(new Vec3(cs.x, c.getY(), cs.z), yawTo(cs, goal)); }
        }
        if (t == comboAt && splitCombo != null) {
            d.playAnim(splitCombo);
            for (DarkgoGhost c : copies) { c.setAnim(splitCombo); c.place(c.position(), yawTo(c.position(), target.position())); }
            splitHit = 0;
        }
        if (t >= comboAt && splitCombo != null) {
            int[] hits = splitCombo.hitTicks();
            int since = t - comboAt;
            while (splitHit < hits.length && since >= hits[splitHit]) {
                splitHit++;
                if (target.distanceTo(d) <= SPLIT_REACH) {
                    target.hurt(d.damageSources().mobAttack(d), SPLIT_HIT);
                    target.knockback(.4, d.getX() - target.getX(), d.getZ() - target.getZ());
                }
                d.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, .7F);
            }
            if (since >= splitCombo.ticks()) endSplit();
        }
    }
    /** Up to 1.6 blocks short of the goal, moving {@code k} of the way. */
    private static Vec3 stepTowards(Vec3 from, Vec3 goal, double k) {
        Vec3 d = goal.subtract(from).multiply(1, 0, 1);
        double len = d.length(), go = Math.max(0, len - 1.6) * k;
        return len < 1e-4 ? from : from.add(d.scale(go / len));
    }
    private void endSplit() {
        clearCopies(true);
        splitTarget = null; splitCombo = null;
        d.playAnim(null);
        d.setState(State.IDLE);
        d.abilityEnded(Darkgo.Ability.SPLIT);
    }
    private void clearCopies(boolean shatter) {
        for (DarkgoGhost c : copies) if (!c.isRemoved()) { if (shatter) c.shatter(); else c.discard(); }
        copies.clear();
    }
    /** Tests. */
    List<DarkgoGhost> copies() { copies.removeIf(DarkgoGhost::isRemoved); return List.copyOf(copies); }

    // ================================================================ Pantalla azul
    boolean startBsod() {
        List<Player> all = d.fighters(P3_RANGE);
        if (all.isEmpty()) return false;
        a().still();
        safe.clear();
        int n = Mth.clamp(all.size() + 1, 2, 4);
        // Around him or around any of the players (he may be by the edge of the arena), always on solid ground.
        for (int tries = 0; safe.size() < n && tries < 200; tries++) {
            int pick = d.getRandom().nextInt(all.size() + 1);
            Vec3 o = pick == 0 ? d.position() : all.get(pick - 1).position();
            double ang = d.getRandom().nextDouble() * Math.PI * 2, r = 3 + d.getRandom().nextDouble() * (SAFE_SPREAD - 3);
            Vec3 g = a().ground(o.x + Math.cos(ang) * r, o.z + Math.sin(ang) * r, o.y);
            if (g == null) continue;
            Vec3 c = new Vec3(Mth.floor(g.x) + .5, g.y, Mth.floor(g.z) + .5);
            if (safe.stream().noneMatch(other -> other.distanceTo(c) < 5)) safe.add(c);
        }
        if (safe.isEmpty()) return false;
        for (Vec3 c : safe) a().fx(DarkgoAttacks.FX_SAFE, c, 0, 0, (float)SAFE_HALF, BSOD_TICKS);
        a().fx(DarkgoAttacks.FX_BSOD, d.position(), 0, 0, (float)P3_RANGE, BSOD_TICKS);
        bsodY = d.getY();
        d.setNoGravity(true);
        d.setState(State.BSOD);
        d.playSound(SoundEvents.BEACON_DEACTIVATE, 3, .4F);
        bar(Component.literal("¡PANTALLA AZUL! Métete en un cuadro azul").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        return true;
    }
    void bsodTick() {
        d.hover(bsodY + BSOD_LIFT);
        if (d.stateTicks() < BSOD_TICKS) return;
        ServerLevel server = server();
        for (Player p : d.fighters(P3_RANGE)) {
            if (inSafe(p)) continue;
            p.hurt(d.damageSources().mobAttack(d), BSOD_DAMAGE);
            if (server != null) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1, p.getZ(), 20, .3, .6, .3, .3);
        }
        d.playSound(SoundEvents.GENERIC_EXPLODE, 2.5F, .5F);
        safe.clear();
        d.setNoGravity(false);
        d.setState(State.IDLE);
        d.abilityEnded(Darkgo.Ability.BSOD);
    }
    boolean inSafe(Player p) {
        for (Vec3 c : safe)
            if (Math.abs(p.getX() - c.x) <= SAFE_HALF + .3 && Math.abs(p.getZ() - c.z) <= SAFE_HALF + .3 && Math.abs(p.getY() - c.y) < 3) return true;
        return false;
    }
    /** Tests. */
    List<Vec3> safeZones() { return List.copyOf(safe); }

    // ================================================================ Kick
    boolean startKick() {
        List<Player> all = d.fighters(KICK_RANGE);
        if (all.isEmpty()) return false;
        Player target = all.get(d.getRandom().nextInt(all.size()));
        a().still();
        pixels(d.position(), 12);
        // Right in front of them.
        Vec3 dir = d.position().subtract(target.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : dir.normalize();
        Vec3 spot = target.position().add(dir.scale(1.4));
        Vec3 g = a().ground(spot.x, spot.z, target.getY());
        if (g != null) d.teleportTo(g.x, g.y, g.z);
        d.face(target);
        kickTarget = target; kickHits = 0;
        d.setState(State.KICK_HOLD);
        d.playSound(SoundEvents.EVOKER_CAST_SPELL, 2, .5F);
        tell(target, Component.literal("EXPULSADO DEL SERVIDOR").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                Component.literal("Que tus amigos le peguen a Darkgo " + KICK_HITS + " veces").withStyle(ChatFormatting.RED));
        for (Player p : d.fighters(P3_RANGE)) if (p != target)
            p.displayClientMessage(Component.literal("¡Darkgo agarró a " + target.getName().getString() + "! Pégale " + KICK_HITS + " veces")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        return true;
    }
    private Vec3 holdSpot() {
        Vec3 fwd = Vec3.directionFromRotation(0, d.getYRot());
        return d.position().add(fwd.x * 1.1, 1.6, fwd.z * 1.1);
    }
    void kickHoldTick() {
        a().still();
        Player t = kickTarget;
        if (t == null || !t.isAlive() || t.isRemoved()) { kickTarget = null; d.setState(State.IDLE); d.abilityEnded(Darkgo.Ability.KICK); return; }
        Vec3 at = holdSpot();
        t.teleportTo(at.x, at.y, at.z);
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 3 == 0) server.sendParticles(DarkgoPhaseTwo.RED, at.x, at.y + 1, at.z, 4, .3, .5, .3, .02);
        if (kickHits >= KICK_HITS) {
            // Freed: he lets go, staggering.
            t.teleportTo(at.x, d.getY(), at.z);
            kickTarget = null;
            d.setState(State.KICK_STAGGER);
            d.playSound(SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 2, .5F);
            bar(Component.literal("¡Lo soltaron!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            return;
        }
        if (d.stateTicks() >= KICK_HOLD) {
            // Thrown up: the landing hurts (never the last heart).
            t.setDeltaMovement(0, KICK_LAUNCH, 0);
            t.hurtMarked = true;
            DarkgoPhaseThreeEvents.kicked(t);
            d.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2, .5F);
            d.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 2, .6F);
            kickTarget = null;
            d.setState(State.IDLE);
            d.abilityEnded(Darkgo.Ability.KICK);
        }
    }
    /** A blow on him while he holds someone (from anyone, the held player too). */
    void kickHit(Player by) {
        if (d.state() != State.KICK_HOLD) return;
        kickHits++;
        d.playSound(SoundEvents.ANVIL_PLACE, .8F, 1.2F + .2F * kickHits);
    }
    void kickStaggerTick() {
        a().still();
        if (d.stateTicks() >= KICK_STAGGER) { d.setState(State.IDLE); d.abilityEnded(Darkgo.Ability.KICK); }
    }
    /** Tests. */
    @Nullable Player kickTarget() { return kickTarget; }

    // ================================================================ Apagado final
    private void startShutdown() {
        if (checkpoint != null) { checkpoint.discard(); checkpoint = null; }
        d.cancelLegion();
        a().still();
        d.setState(State.SHUTDOWN);
        a().fx(DarkgoAttacks.FX_SHUTDOWN, d.position(), 0, 0, (float)P3_RANGE, SHUTDOWN_TICKS);
        d.playSound(SoundEvents.WARDEN_EMERGE, 3, .5F);
        d.playSound(SoundEvents.BEACON_DEACTIVATE, 3, .3F);
        for (Player p : d.fighters(P3_RANGE))
            tell(p, Component.literal("APAGADO FINAL").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                    Component.literal("¡Termínalo en " + SHUTDOWN_TICKS / 20 + " s!").withStyle(ChatFormatting.RED));
    }
    void shutdownTick() {
        a().still();
        int t = d.stateTicks();
        ServerLevel server = server();
        if (server != null && t % 2 == 0) {
            double r = 2.5 + Math.sin(t * .2) * .5;
            for (int i = 0; i < 6; i++) {
                double ang = (t * .15) + i * Math.PI / 3;
                server.sendParticles(i % 2 == 0 ? DarkgoPhaseTwo.RED : DarkgoPhaseTwo.BLACK, d.getX() + Math.cos(ang) * r, d.getY() + .2, d.getZ() + Math.sin(ang) * r, 1, 0, .4, 0, .05);
            }
        }
        if (t % 20 == 0) {
            int left = (SHUTDOWN_TICKS - t) / 20;
            bar(Component.literal("APAGADO FINAL: " + left + " s").withStyle(left <= 5 ? ChatFormatting.DARK_RED : ChatFormatting.RED, ChatFormatting.BOLD));
            d.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.get(), 3, .5F + .05F * (SHUTDOWN_TICKS - t) / 20);
        }
        if (t < SHUTDOWN_TICKS) return;
        // Not finished in time: everyone is left on almost nothing; he heals a little.
        for (Player p : d.fighters(P3_RANGE)) {
            float keep = Math.max(1, p.getMaxHealth() * SHUTDOWN_LEFT);
            if (p.getHealth() > keep) { p.invulnerableTime = 0; p.hurt(d.damageSources().magic(), p.getHealth() - keep); }
        }
        if (server != null) {
            server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, d.getX(), d.getY() + 1, d.getZ(), 3, 2, 1, 2, 0);
            pixels(d.position(), 60);
        }
        d.playSound(SoundEvents.GENERIC_EXPLODE, 4, .4F);
        d.heal(d.getMaxHealth() * SHUTDOWN_HEAL);
        d.setState(State.IDLE);
        d.huntNow();
    }

    // ================================================================ passive attacks
    /**
     * All through phase 3: warned bolts near every player, and mobs rising evenly along a ring around the arena, so
     * running far off is no way out and nobody is singled out. Paused during the Apagado final and his death.
     */
    private void passives(ServerLevel server) {
        if (centre == null) centre = d.position();
        long t = now();
        for (Iterator<double[]> it = passiveBolts.iterator(); it.hasNext(); ) {
            double[] b = it.next();
            if (t < b[3]) continue;
            it.remove();
            a().strike(new Vec3(b[0], b[1], b[2]), PASSIVE_BOLT_DAMAGE);
        }
        passiveMobs.removeIf(m -> !m.isAlive() || m.isRemoved());
        State s = d.state();
        if (!passivesOn || s == State.SHUTDOWN || !d.isAlive() || d.cubeState() || s == State.TRANSITION) return;
        passiveClock++;
        if (passiveClock % PASSIVE_BOLT_EVERY == 0) for (Player p : d.fighters(P3_RANGE)) {
            if (p.getId() == d.forceTarget()) continue; // floating in his grip: no bolt on top of it
            double ang = d.getRandom().nextDouble() * Math.PI * 2, r = d.getRandom().nextDouble() * PASSIVE_BOLT_SPREAD;
            Vec3 g = a().ground(Math.floor(p.getX() + Math.cos(ang) * r) + .5, Math.floor(p.getZ() + Math.sin(ang) * r) + .5, p.getY());
            if (g == null) continue;
            a().fx(DarkgoAttacks.FX_WARN_SQUARE, g, 0, 0, (float) STORM_BOLT_HALF, PASSIVE_BOLT_WARN);
            passiveBolts.add(new double[]{g.x, g.y, g.z, t + PASSIVE_BOLT_WARN});
            server.playSound(null, g.x, g.y, g.z, SoundEvents.BEACON_AMBIENT, net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, 1.8F);
        }
        if (passiveClock % PASSIVE_MOBS_EVERY == 0) ringMobs(server);
    }
    /** 2 + one per player, spread evenly along the ring (random turn), up to PASSIVE_MOBS_MAX alive. */
    private void ringMobs(ServerLevel server) {
        List<Player> all = d.fighters(P3_RANGE);
        if (all.isEmpty() || centre == null) return;
        int n = Math.min(2 + all.size(), PASSIVE_MOBS_MAX - passiveMobs.size());
        double turn = d.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double ang = turn + i * Math.PI * 2 / n;
            Vec3 g = a().ground(centre.x + Math.cos(ang) * PASSIVE_RING, centre.z + Math.sin(ang) * PASSIVE_RING, centre.y);
            if (g == null) continue;
            net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type = d.getRandom().nextInt(3) == 0 ? ModEntities.SMART_SKELETON.get() : ModEntities.SMART_ZOMBIE.get();
            var mob = type.create(server);
            if (mob == null) continue;
            mob.moveTo(g.x, g.y, g.z, d.getRandom().nextFloat() * 360, 0);
            if (!server.noCollision(mob)) continue;
            mob.finalizeSpawn(server, server.getCurrentDifficultyAt(mob.blockPosition()), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null, null);
            mob.setPersistenceRequired();
            mob.getPersistentData().putUUID(Darkgo.SUMMON_CAST, d.ensureCastId());
            mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0, false, false));
            all.stream().min(Comparator.comparingDouble(mob::distanceToSqr)).ifPresent(mob::setTarget);
            if (!server.addFreshEntity(mob)) continue;
            passiveMobs.add(mob);
            server.sendParticles(DarkgoPhaseTwo.BLACK, g.x, g.y + .5, g.z, 20, .4, .6, .4, .05);
            server.sendParticles(ParticleTypes.POOF, g.x, g.y + .5, g.z, 6, .3, .5, .3, .02);
        }
        if (n > 0) d.playSound(SoundEvents.ZOMBIE_VILLAGER_CURE, 1.2F, .6F);
    }
    /** Tests. */
    int passiveMobCount() { passiveMobs.removeIf(m -> !m.isAlive() || m.isRemoved()); return passiveMobs.size(); }
    int pendingPassiveBolts() { return passiveBolts.size(); }
    void passiveNow() { passiveClock = PASSIVE_MOBS_EVERY * PASSIVE_BOLT_EVERY - 1; }

    // ================================================================ La Fuerza
    boolean startForce() {
        List<Player> all = d.fighters(FORCE_RANGE);
        return !all.isEmpty() && startForce(all.get(d.getRandom().nextInt(all.size())));
    }
    boolean startForce(Player target) {
        if (target == null || !target.isAlive() || d.busy()) return false;
        a().still();
        d.face(target);
        forceTarget = target; forceFrom = target.position(); forceRound = 0; forceMisses = 0; forcePressAt = Long.MIN_VALUE / 2;
        // The floor under them (they may be caught mid-jump): where they fall when their legs are swept.
        Vec3 floor = a().ground(forceFrom.x, forceFrom.z, forceFrom.y);
        if (floor == null) floor = a().ground(forceFrom.x, forceFrom.z, d.getY());
        forceFloor = floor != null ? floor : forceFrom;
        forceDragEnd = forceFloor;
        d.grappleSync(target.getId(), 0);
        d.setState(State.FORCE_PULL);
        d.playSound(SoundEvents.EVOKER_CAST_SPELL, 2, .4F);
        d.playSound(SoundEvents.BEACON_POWER_SELECT, 2, .5F);
        tell(target, Component.literal("LA FUERZA").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                Component.literal("Pulsa ESPACIO cuando la línea esté en lo verde").withStyle(ChatFormatting.RED));
        return true;
    }
    private boolean forceValid() {
        Player t = forceTarget;
        return t != null && t.isAlive() && !t.isRemoved() && t.level() == d.level() && !t.isSpectator() && !t.isCreative()
                && d.distanceToSqr(t) < P3_RANGE * P3_RANGE;
    }
    private Vec3 forceSpot() {
        Vec3 fwd = Vec3.directionFromRotation(0, d.getYRot());
        return d.position().add(fwd.x * FORCE_HOLD, FORCE_LIFT, fwd.z * FORCE_HOLD);
    }
    private void holdAt(Player t, Vec3 at) {
        t.teleportTo(at.x, at.y, at.z);
        t.setDeltaMovement(Vec3.ZERO);
        t.hurtMarked = true;
        t.fallDistance = 0;
    }
    void forcePullTick() {
        if (!forceValid()) { endForce(0); return; }
        a().still();
        int t = d.stateTicks();
        int stage = forceStage(t);
        float k = forceStageProgress(t);
        Vec3 spot = forceSpot();
        ServerLevel server = server();
        Vec3 at;
        if (stage == 0) {
            // Legs swept out from under them: they drop onto their back where they stood.
            at = forceFrom.lerp(forceFloor, k * k);
            if (t == 1) {
                d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, .5F);
                if (server != null) server.sendParticles(DarkgoPhaseTwo.BLACK, at.x, at.y + .2, at.z, 14, .4, .1, .4, .05);
            }
        } else if (stage == 1) {
            // Dragged feet first along the ground by an invisible hand, faster and faster, up to his feet.
            if (t == FORCE_TRIP_TICKS) {
                d.playSound(SoundEvents.PLAYER_BIG_FALL, 1.5F, .7F);
                if (server != null) server.sendParticles(ParticleTypes.POOF, forceFloor.x, forceFloor.y + .1, forceFloor.z, 10, .5, .05, .5, .02);
            }
            float e = k * k * (3 - 2 * k);
            double x = Mth.lerp(e, forceFloor.x, spot.x), z = Mth.lerp(e, forceFloor.z, spot.z);
            Vec3 g = a().ground(x, z, forceDragEnd.y);
            at = g != null ? g : new Vec3(x, Mth.lerp(e, forceFloor.y, d.getY()), z);
            forceDragEnd = at;
            if (server != null) {
                var below = d.level().getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - .5, at.z));
                if (!below.isAir()) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below), at.x, at.y + .1, at.z, 4, .3, .05, .3, .1);
                if (t % 2 == 0) server.sendParticles(DarkgoPhaseTwo.BLACK, at.x, at.y + .4, at.z, 3, .5, .15, .5, .01);
            }
            if (t % 4 == 0) d.level().playSound(null, at.x, at.y, at.z, SoundEvents.GRAVEL_STEP, net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, .6F);
        } else {
            // Up off the floor, into the air in front of his hand.
            if (t == FORCE_TRIP_TICKS + FORCE_DRAG_TICKS) d.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, .5F);
            float e = k * k * (3 - 2 * k);
            at = forceDragEnd.lerp(spot, e);
            if (server != null && t % 2 == 0) server.sendParticles(DarkgoPhaseTwo.BLACK, at.x, at.y + 1, at.z, 4, .3, .5, .3, .02);
        }
        holdAt(forceTarget, at);
        if (t >= FORCE_PULL_TICKS) {
            d.setState(State.FORCE_CHOKE);
            d.grappleSync(forceTarget.getId(), 0);
            // The fist closing hard.
            d.playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .5F);
            d.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, .5F);
            d.playSound(SoundEvents.SKELETON_HURT, 1, .5F);
        }
    }
    void forceChokeTick() {
        if (!forceValid()) { endForce(0); return; }
        a().still();
        Player target = forceTarget;
        int t = d.stateTicks();
        holdAt(target, forceSpot().add(0, Math.sin(t * .4) * .04, 0));
        ServerLevel server = server();
        if (server != null && t % 4 == 0) server.sendParticles(DarkgoPhaseTwo.RED, target.getX(), target.getY() + 1.5, target.getZ(), 3, .25, .2, .25, .01);
        if (t % 20 == 0) {
            choke(target, FORCE_CHOKE_DAMAGE);
            d.playSound(SoundEvents.WARDEN_HEARTBEAT, 1.5F, .6F);
        }
        if (t >= FORCE_MAX_TICKS) slam();
    }
    /** Never the last heart while held. */
    private void choke(Player target, float amount) {
        float dmg = Math.min(amount, target.getHealth() - 1);
        if (dmg <= 0) return;
        target.invulnerableTime = 0;
        target.hurt(d.damageSources().magic(), dmg);
        target.setDeltaMovement(Vec3.ZERO);
    }
    void forcePress(ServerPlayer player, int round, boolean hit) {
        if (d.state() != State.FORCE_CHOKE || player != forceTarget || round != forceRound) return;
        long now = d.level().getGameTime();
        if (now - forcePressAt < FORCE_PRESS_GAP) return; // packet spam must not burn the six hits or the misses in one tick
        forcePressAt = now;
        if (hit) {
            forceRound++;
            d.grappleSync(player.getId(), forceRound);
            d.playSound(SoundEvents.ANVIL_PLACE, .7F, .8F + .15F * forceRound);
            player.displayClientMessage(Component.literal("¡Bien! " + forceRound + "/" + FORCE_HITS).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            if (forceRound >= FORCE_HITS) freed();
        } else {
            forceMisses++;
            choke(player, FORCE_MISS_DAMAGE);
            d.playSound(SoundEvents.PLAYER_HURT_DROWN, 1.5F, .7F);
            player.displayClientMessage(Component.literal("¡Fallaste! (" + forceMisses + "/" + FORCE_MISSES + ")").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            if (forceMisses >= FORCE_MISSES) slam();
        }
    }
    /** Six good presses: he loses his grip and staggers, open to every blow. */
    private void freed() {
        Player t = forceTarget;
        Vec3 g = a().ground(t.getX(), t.getZ(), d.getY());
        if (g != null) t.teleportTo(g.x, g.y, g.z);
        t.fallDistance = 0;
        forceResult = 1;
        forceTarget = null;
        d.grappleSync(-1, 0);
        d.setState(State.FORCE_BROKEN);
        d.playSound(SoundEvents.WITHER_HURT, 1.5F, .6F);
        d.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2, .5F);
        tell(t, Component.literal("¡TE SOLTASTE!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal("Darkgo perdió la concentración: ¡golpéalo!").withStyle(ChatFormatting.YELLOW));
        bar(Component.literal("¡Darkgo perdió la concentración! ¡Pégale!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }
    /** Too many misses or too slow: he slams them into the ground. */
    private void slam() {
        Player t = forceTarget;
        Vec3 g = a().ground(t.getX(), t.getZ(), d.getY());
        if (g != null) t.teleportTo(g.x, g.y, g.z);
        t.fallDistance = 0;
        t.invulnerableTime = 0;
        t.hurt(d.damageSources().mobAttack(d), FORCE_SLAM_DAMAGE);
        d.playSound(SoundEvents.GENERIC_EXPLODE, 1.5F, .8F);
        ServerLevel server = server();
        if (server != null) server.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + .3, t.getZ(), 1, 0, 0, 0, 0);
        endForce(-1);
    }
    void forceBrokenTick() {
        a().still();
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 6 == 0)
            server.sendParticles(ParticleTypes.CRIT, d.getX(), d.getY() + d.getBbHeight() + .2, d.getZ(), 3, .25, .05, .25, .05);
        if (d.stateTicks() >= FORCE_BROKEN_TICKS) endForce(1);
    }
    private void endForce(int result) {
        if (result != 0) forceResult = result;
        if (forceTarget != null) forceTarget.fallDistance = 0;
        forceTarget = null;
        d.grappleSync(-1, 0);
        d.setState(State.IDLE);
        d.abilityEnded(Darkgo.Ability.FORCE);
    }
    int forceResult() { return forceResult; }
    /** Whether one of phase 3's grips (the Kick, the Force) is moving this player right now. */
    boolean holds(Player p) { return p != null && (p == kickTarget || p == forceTarget); }

    // ================================================================ cleanup
    /** Interrupts phase 3's moves (not the checkpoint: it keeps running). */
    void cancel() {
        clearCopies(false);
        splitTarget = null; splitCombo = null;
        if (kickTarget != null) { kickTarget.fallDistance = 0; kickTarget = null; }
        if (forceTarget != null) { forceTarget.fallDistance = 0; forceTarget = null; d.grappleSync(-1, 0); }
        safe.clear();
        if (d.state() == State.HUNG) d.hungBar(false);
    }
    /** Fight over (death, reset, removal): everything goes, the checkpoint too. */
    void clear() {
        cancel();
        if (checkpoint != null) { checkpoint.discard(); checkpoint = null; }
        lagged.clear(); lagSnap = -1; history.clear();
        passiveBolts.clear(); centre = null;
        for (var m : passiveMobs) if (m.isAlive()) m.discard();
        passiveMobs.clear();
    }
}

package net.smartgo.smartcraft.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.State;

/**
 * The way into phase 3: El Cubo. Darkgo rises over the arena, raises a hand and, trembling, charges a cube of black
 * energy that grows on his palm (its edges red-white light). It has four cores, one on each side face, shielded. The
 * cube attacks the arena in rounds of three (energy orbs, aimed beams, shockwaves you jump); after each round one core
 * opens for a while: arrows (only arrows shot by players) wear it down. The charge never stops.
 * <ul>
 * <li>All four destroyed: the cube runs out of control; he grabs it with both hands, fails to hold it and it blows up
 * in his face; he falls to the arena, and phase 3 begins.</li>
 * <li>Charge complete: he throws it down at the arena like a meteor and everyone fighting him dies, whatever protects
 * them (the same kind of death as /kill: no armor, totem or Euforia saves it).</li>
 * </ul>
 * No entities and no blocks: the cube, its cores, the orbs and the beams are server data plus client drawing (state,
 * synched cube bits, DarkgoFx packets).
 */
public final class DarkgoCube {
    private final Darkgo d;
    DarkgoCube(Darkgo d) { this.d = d; }

    /** Where the arena floor is (he rose from it). */
    private Vec3 anchor = Vec3.ZERO;
    private int destroyed, exposed = -1, coreHits, attacksDone;
    private long nextAttack, windowEnd;
    private final Set<UUID> counted = new HashSet<>();
    private record Orb(Vec3 land, long at) {}
    private record Beam(Vec3 from, Vec3 to, long at) {}
    private record Wave(Vec3 centre, long start, Set<UUID> hit) {}
    private final List<Orb> orbs = new ArrayList<>();
    private final List<Beam> beams = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();

    private DarkgoAttacks a() { return d.attacks; }
    private ServerLevel server() { return d.level() instanceof ServerLevel s ? s : null; }

    // ---------------------------------------------------------------- geometry (shared with the client)
    /** Edge length of the cube after {@code ticks} of charge: it grows slowly at first, then faster. */
    public static float size(float ticks) {
        float k = Mth.clamp(ticks / DarkgoBalance.CUBE_CHARGE_TICKS, 0, 1);
        return Mth.lerp((float)Math.pow(k, DarkgoBalance.CUBE_GROWTH), DarkgoBalance.CUBE_MIN_SIZE, DarkgoBalance.CUBE_MAX_SIZE);
    }
    /** Edge length {@code ticks} into the throw: fully charged, it swells to CUBE_THROW_SIZE before he lets go. */
    public static float throwSize(float ticks) {
        float k = Mth.clamp(ticks / DarkgoBalance.CUBE_RELEASE_AT, 0, 1);
        return Mth.lerp(k * k * (3 - 2 * k), DarkgoBalance.CUBE_MAX_SIZE, DarkgoBalance.CUBE_THROW_SIZE);
    }
    /** Centre of the cube over his raised hand, relative to his feet. */
    public static double lift(float height, float size) { return height + .9 + size / 2; }
    /** Outward direction of side face i: 0 north, 1 south, 2 east, 3 west. */
    public static Vec3 face(int i) { return switch (i) { case 0 -> new Vec3(0, 0, -1); case 1 -> new Vec3(0, 0, 1); case 2 -> new Vec3(1, 0, 0); default -> new Vec3(-1, 0, 0); }; }

    /** The size it had when the cores broke (it keeps it while out of control); 0 = none. */
    private float lostSize;
    private float size() {
        return d.state() == State.CUBE_CHARGE ? size(d.stateTicks()) : d.state() == State.CUBE_RISE ? DarkgoBalance.CUBE_MIN_SIZE
                : d.state() == State.CUBE_THROW ? throwSize(d.stateTicks()) : lostSize > 0 ? lostSize : DarkgoBalance.CUBE_MAX_SIZE;
    }
    /** Size as synched in bits 8-15 of the cube bits (quarter blocks); MAX if none. */
    public static float lostSize(int bits) { int q = bits >> 8 & 255; return q == 0 ? DarkgoBalance.CUBE_MAX_SIZE : q / 4F; }
    Vec3 centre() { return d.position().add(0, lift(d.getBbHeight(), size()), 0); }
    Vec3 core(int i) { return centre().add(face(i).scale(size() / 2 + .2)); }

    /** Synched to the client: destroyed cores (bits 0-3) and the exposed one (bits 4-6, 7 = none). */
    private void sync() { d.cubeBits(Mth.clamp(Math.round(lostSize * 4), 0, 255) << 8 | (exposed < 0 ? 7 : exposed) << 4 | destroyed); }

    // ---------------------------------------------------------------- start
    boolean start() {
        if (d.fighters(DarkgoBalance.CUBE_RANGE).isEmpty()) return false;
        clear();
        anchor = d.position();
        d.playAnim(null);
        d.getNavigation().stop();
        d.setNoGravity(true);
        d.setState(State.CUBE_RISE);
        d.playSound(SoundEvents.WITHER_SPAWN, 2, .5F);
        d.playSound(SoundEvents.BEACON_ACTIVATE, 2, .5F);
        return true;
    }
    void riseTick() {
        d.hover(anchor.y + DarkgoBalance.CUBE_HEIGHT);
        if (d.stateTicks() < DarkgoBalance.CUBE_RISE_TICKS) return;
        d.setState(State.CUBE_CHARGE);
        long now = d.level().getGameTime();
        nextAttack = now + DarkgoBalance.CUBE_FIRST_ATTACK;
        sync();
        tell(Component.literal("¡DESTRUYE LOS 4 NÚCLEOS!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.literal("dispárales con flechas cuando se abran").withStyle(ChatFormatting.GRAY));
        d.playSound(SoundEvents.END_PORTAL_SPAWN, 2, .6F);
    }

    // ---------------------------------------------------------------- the charge
    void chargeTick() {
        d.hover(anchor.y + DarkgoBalance.CUBE_HEIGHT);
        long now = d.level().getGameTime();
        int t = d.stateTicks();
        ServerLevel server = server();
        // The hum grows with it.
        if (t % 40 == 0) d.playSound(SoundEvents.BEACON_AMBIENT, 3, .5F + .5F * t / DarkgoBalance.CUBE_CHARGE_TICKS);
        if (server != null && t % 3 == 0) {
            Vec3 c = centre();
            float s = size();
            server.sendParticles(DarkgoPhaseTwo.RED, c.x, c.y, c.z, 2, s * .6, s * .6, s * .6, .02);
        }
        if (exposed >= 0) windowTick(now);
        else if (now >= nextAttack) {
            if (attacksDone >= DarkgoBalance.CUBE_ATTACKS_PER_WINDOW) openWindow(now);
            else { attack(attacksDone % 3 == 0 ? d.getRandom().nextInt(3) : (lastKind + 1 + d.getRandom().nextInt(2)) % 3, now); attacksDone++; nextAttack = now + DarkgoBalance.CUBE_ATTACK_INTERVAL; }
        }
        orbsTick(now);
        beamsTick(now);
        wavesTick(now);
        if (t % 10 == 0) for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE)) p.displayClientMessage(Component.literal(
                "Núcleos: " + Integer.bitCount(destroyed) + "/4   ·   Carga " + Math.min(100, t * 100 / DarkgoBalance.CUBE_CHARGE_TICKS) + " %"
                        + (exposed >= 0 ? "   ·   ¡NÚCLEO EXPUESTO!" : "")).withStyle(exposed >= 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_RED), true);
        if (t >= DarkgoBalance.CUBE_CHARGE_TICKS) throwCube();
    }
    private int lastKind;
    /** One of the cube's attacks: 0 orbs, 1 beams, 2 shockwaves. */
    private void attack(int kind, long now) {
        lastKind = kind;
        List<Player> targets = d.fighters(DarkgoBalance.CUBE_RANGE);
        if (targets.isEmpty()) return;
        Vec3 c = centre();
        switch (kind) {
            case 0 -> {
                d.playSound(SoundEvents.BLAZE_SHOOT, 3, .5F);
                for (int i = 0; i < DarkgoBalance.CUBE_ORBS; i++) {
                    Player p = targets.get(d.getRandom().nextInt(targets.size()));
                    double a = d.getRandom().nextDouble() * Math.PI * 2, r = i < targets.size() ? 0 : 1 + d.getRandom().nextDouble() * 4;
                    Vec3 land = new Vec3(p.getX() + Math.cos(a) * r, p.getY(), p.getZ() + Math.sin(a) * r);
                    int travel = DarkgoBalance.CUBE_ORB_TICKS + i * 3;
                    orbs.add(new Orb(land, now + travel));
                    a().fx(DarkgoAttacks.FX_WARN_CIRCLE, land, 0, 0, (float)DarkgoBalance.CUBE_ORB_RADIUS, travel);
                    a().fx(DarkgoAttacks.FX_CUBE_ORB, c, land.x, land.z, (float)land.y, travel);
                }
            }
            case 1 -> {
                d.playSound(SoundEvents.GUARDIAN_ATTACK, 3, .5F);
                int n = Math.min(targets.size(), 2);
                for (int i = 0; i < n; i++) {
                    Player p = targets.get(i);
                    Vec3 from = new Vec3(c.x, p.getY(), c.z), dir = new Vec3(p.getX() - c.x, 0, p.getZ() - c.z);
                    if (dir.lengthSqr() < 1) dir = new Vec3(1, 0, 0);
                    Vec3 to = from.add(dir.normalize().scale(DarkgoBalance.CUBE_BEAM_LENGTH));
                    beams.add(new Beam(from, to, now + DarkgoBalance.CUBE_BEAM_WARN));
                    a().fx(DarkgoAttacks.FX_WARN_LINE, from, to.x, to.z, (float)(DarkgoBalance.CUBE_BEAM_WIDTH * 2), DarkgoBalance.CUBE_BEAM_WARN);
                }
            }
            default -> {
                d.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3, .6F);
                for (int i = 0; i < 2; i++) {
                    long start = now + i * DarkgoBalance.CUBE_WAVE_GAP;
                    waves.add(new Wave(anchor, start, new HashSet<>()));
                }
                int spread = Mth.ceil(DarkgoBalance.CUBE_WAVE_REACH / DarkgoBalance.CUBE_WAVE_SPEED);
                a().fx(DarkgoAttacks.FX_WAVE, anchor, 0, 0, (float)DarkgoBalance.CUBE_WAVE_REACH, spread);
                delayedWave = now + DarkgoBalance.CUBE_WAVE_GAP;
            }
        }
    }
    private long delayedWave = -1;
    private void orbsTick(long now) {
        for (var it = orbs.iterator(); it.hasNext(); ) {
            Orb o = it.next();
            if (now < o.at) continue;
            it.remove();
            ServerLevel server = server();
            if (server != null) {
                server.sendParticles(ParticleTypes.EXPLOSION, o.land.x, o.land.y + .5, o.land.z, 1, 0, 0, 0, 0);
                server.sendParticles(DarkgoPhaseTwo.BLACK, o.land.x, o.land.y + .5, o.land.z, 20, 1, .5, 1, .05);
            }
            d.level().playSound(null, o.land.x, o.land.y, o.land.z, SoundEvents.GENERIC_EXPLODE, d.getSoundSource(), 1.2F, .7F);
            double r = DarkgoBalance.CUBE_ORB_RADIUS;
            for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE))
                if (p.distanceToSqr(o.land) <= r * r + 1 && Math.abs(p.getY() - o.land.y) < 2.5) {
                    p.invulnerableTime = 0;
                    p.hurt(d.damageSources().indirectMagic(d, d), DarkgoBalance.CUBE_ORB_DAMAGE);
                }
        }
    }
    private void beamsTick(long now) {
        for (var it = beams.iterator(); it.hasNext(); ) {
            Beam b = it.next();
            if (now < b.at) continue;
            it.remove();
            a().fx(DarkgoAttacks.FX_CUBE_BEAM, centre(), b.to.x, b.to.z, (float)b.from.y, DarkgoBalance.CUBE_BEAM_TICKS);
            d.level().playSound(null, b.from.x, b.from.y, b.from.z, SoundEvents.LIGHTNING_BOLT_THUNDER, d.getSoundSource(), 1.5F, 1.4F);
            for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE)) {
                Vec3 at = new Vec3(p.getX(), b.from.y, p.getZ()), ab = b.to.subtract(b.from);
                double k = Mth.clamp(at.subtract(b.from).dot(ab) / ab.lengthSqr(), 0, 1);
                if (at.distanceTo(b.from.add(ab.scale(k))) > DarkgoBalance.CUBE_BEAM_WIDTH + p.getBbWidth() / 2 || Math.abs(p.getY() - b.from.y) > 3) continue;
                p.invulnerableTime = 0;
                p.hurt(d.damageSources().indirectMagic(d, d), DarkgoBalance.CUBE_BEAM_DAMAGE);
            }
        }
    }
    private void wavesTick(long now) {
        if (delayedWave >= 0 && now >= delayedWave) {
            delayedWave = -1;
            a().fx(DarkgoAttacks.FX_WAVE, anchor, 0, 0, (float)DarkgoBalance.CUBE_WAVE_REACH, Mth.ceil(DarkgoBalance.CUBE_WAVE_REACH / DarkgoBalance.CUBE_WAVE_SPEED));
        }
        waves.removeIf(w -> (now - w.start) * DarkgoBalance.CUBE_WAVE_SPEED > DarkgoBalance.CUBE_WAVE_REACH + 1);
        for (Wave w : waves) {
            if (now < w.start) continue;
            double r = (now - w.start) * DarkgoBalance.CUBE_WAVE_SPEED;
            for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE)) {
                double dist = Math.sqrt(Mth.square(p.getX() - w.centre.x) + Mth.square(p.getZ() - w.centre.z));
                if (Math.abs(dist - r) > DarkgoBalance.CUBE_WAVE_WIDTH + p.getBbWidth() / 2) continue;
                if (!p.onGround() || Math.abs(p.getY() - w.centre.y) > 2 || !w.hit.add(p.getUUID())) continue;
                p.invulnerableTime = 0;
                p.hurt(d.damageSources().indirectMagic(d, d), DarkgoBalance.CUBE_WAVE_DAMAGE);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1));
            }
        }
    }

    // ---------------------------------------------------------------- the cores
    /** Hits a core takes: more with more players. */
    private int coreHealth() {
        return Math.min(DarkgoBalance.CUBE_CORE_HITS_MAX, DarkgoBalance.CUBE_CORE_HITS + Math.max(0, d.fighters(DarkgoBalance.CUBE_RANGE).size() - 1));
    }
    private void openWindow(long now) {
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < 4; i++) if ((destroyed & 1 << i) == 0) left.add(i);
        if (left.isEmpty()) return;
        exposed = left.get(d.getRandom().nextInt(left.size()));
        coreHits = 0;
        windowEnd = now + DarkgoBalance.CUBE_WINDOW_TICKS;
        sync();
        d.playSound(SoundEvents.BEACON_POWER_SELECT, 3, .7F);
        d.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 3, .6F);
    }
    private void windowTick(long now) {
        Vec3 core = core(exposed), c = centre();
        float s = size();
        AABB box = new AABB(c, c).inflate(s / 2 + .3);
        for (AbstractArrow arrow : d.level().getEntitiesOfClass(AbstractArrow.class, box.inflate(4), x -> x.getOwner() instanceof Player)) {
            if (arrow.getDeltaMovement().lengthSqr() < .01 || counted.contains(arrow.getUUID())) continue;
            Vec3 p0 = arrow.position(), p1 = p0.add(arrow.getDeltaMovement());
            if (distanceToSegment(core, p0, p1) <= DarkgoBalance.CUBE_CORE_RADIUS) {
                counted.add(arrow.getUUID());
                arrow.discard();
                coreHit(core);
            } else if (box.contains(p0) || box.contains(p1)) {
                counted.add(arrow.getUUID());
                arrow.discard(); // the cube swallows it
            }
        }
        if (exposed >= 0 && now >= windowEnd) {
            // Too slow: it closes again, whole.
            exposed = -1;
            attacksDone = 0;
            nextAttack = now + DarkgoBalance.CUBE_ATTACK_INTERVAL;
            sync();
            d.playSound(SoundEvents.BEACON_DEACTIVATE, 3, .7F);
        }
    }
    private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double k = ab.lengthSqr() < 1.0E-6 ? 0 : Mth.clamp(p.subtract(a).dot(ab) / ab.lengthSqr(), 0, 1);
        return p.distanceTo(a.add(ab.scale(k)));
    }
    private void coreHit(Vec3 core) {
        ServerLevel server = server();
        if (server != null) server.sendParticles(ParticleTypes.CRIT, core.x, core.y, core.z, 15, .3, .3, .3, .5);
        d.level().playSound(null, core.x, core.y, core.z, SoundEvents.AMETHYST_BLOCK_HIT, d.getSoundSource(), 3, .6F);
        if (++coreHits < coreHealth()) return;
        // Broken.
        destroyed |= 1 << exposed;
        a().fx(DarkgoAttacks.FX_CORE_BREAK, core, 0, 0, 1, 0);
        d.level().playSound(null, core.x, core.y, core.z, SoundEvents.GLASS_BREAK, d.getSoundSource(), 4, .5F);
        d.level().playSound(null, core.x, core.y, core.z, SoundEvents.WITHER_HURT, d.getSoundSource(), 2, .6F);
        exposed = -1;
        attacksDone = 0;
        nextAttack = d.level().getGameTime() + DarkgoBalance.CUBE_ATTACK_INTERVAL;
        sync();
        if (destroyed == 15) loseControl();
    }
    /** Tests: the charge is over now. */
    void finishNow() { if (d.state() == State.CUBE_CHARGE) throwCube(); }
    /** Tests: open a core now; where it is; how many are broken. */
    void exposeNow() { openWindow(d.level().getGameTime()); }
    int exposedCore() { return exposed; }
    int destroyedCores() { return Integer.bitCount(destroyed); }

    // ---------------------------------------------------------------- the four broken: it blows up in his face
    private void loseControl() {
        lostSize = size(d.stateTicks());
        sync();
        orbs.clear(); beams.clear(); waves.clear(); delayedWave = -1;
        d.setState(State.CUBE_LOST);
        tell(Component.literal("¡EL CUBO SE DESCONTROLA!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.empty());
        d.playSound(SoundEvents.WARDEN_ROAR, 3, .5F);
    }
    void lostTick() {
        d.hover(anchor.y + DarkgoBalance.CUBE_HEIGHT);
        int t = d.stateTicks();
        ServerLevel server = server();
        Vec3 c = centre();
        if (server != null && t % 2 == 0) server.sendParticles(DarkgoPhaseTwo.RED, c.x, c.y, c.z, 6, 3, 3, 3, .3);
        if (t == DarkgoBalance.CUBE_BOTH_HANDS_AT) { d.playSound(SoundEvents.IRON_GOLEM_HURT, 2, .4F); d.playSound(SoundEvents.BEACON_DEACTIVATE, 3, .5F); }
        if (t % 8 == 0) d.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 2, .5F + t * .01F);
        if (t < DarkgoBalance.CUBE_LOST_TICKS) return;
        // BOOM, right in front of him.
        a().fx(DarkgoAttacks.FX_CUBE_BOOM, c, 0, 0, 16, 40);
        d.playSound(SoundEvents.GENERIC_EXPLODE, 4, .4F);
        d.playSound(SoundEvents.DRAGON_FIREBALL_EXPLODE, 4, .5F);
        if (server != null) server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 3, 2, 2, 2, 0);
        for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE)) {
            Vec3 push = new Vec3(p.getX() - anchor.x, 0, p.getZ() - anchor.z);
            if (push.lengthSqr() < .01) push = new Vec3(1, 0, 0);
            double k = Math.max(0, 1 - p.distanceTo(d) / 30);
            p.push(push.normalize().x * 1.5 * k, .5 * k, push.normalize().z * 1.5 * k);
            p.hurtMarked = true;
        }
        exposed = -1; sync();
        d.cubeDone();
        d.setState(State.CUBE_FALL);
    }
    /** Knocked out of the sky: he falls, out of control, and lands hard. */
    void fallTick() {
        d.getNavigation().stop();
        d.setNoGravity(false);
        d.setDeltaMovement(0, -Darkgo.fallSpeed(d.stateTicks()), 0);
        if (d.onGround() || d.stateTicks() > 120) {
            d.cubeBits(0);
            d.superheroLanding();
            d.playSound(SoundEvents.RAVAGER_ROAR, 3, .45F);
        }
    }

    // ---------------------------------------------------------------- too late: the meteor
    private void throwCube() {
        orbs.clear(); beams.clear(); waves.clear(); delayedWave = -1;
        exposed = -1; sync();
        d.setState(State.CUBE_THROW);
        tell(Component.literal("DEMASIADO TARDE").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), Component.empty());
        d.playSound(SoundEvents.WITHER_SHOOT, 3, .4F);
    }
    /** Everyone within range at the impact: the blast wave executes each as it reaches them. */
    private final Set<UUID> doomed = new HashSet<>();
    void throwTick() {
        d.hover(anchor.y + DarkgoBalance.CUBE_HEIGHT);
        int t = d.stateTicks();
        // Fully charged, it swells far past its size, humming lower and lower.
        if (t < DarkgoBalance.CUBE_RELEASE_AT && t % 6 == 0) {
            d.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 4, .5F);
            d.playSound(SoundEvents.BEACON_AMBIENT, 4, .5F);
        }
        if (t == DarkgoBalance.CUBE_RELEASE_AT) { d.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5, .5F); d.playSound(SoundEvents.WARDEN_ROAR, 5, .5F); }
        if (t < DarkgoBalance.CUBE_IMPACT_AT) return;
        ServerLevel server = server();
        if (t == DarkgoBalance.CUBE_IMPACT_AT) {
            a().fx(DarkgoAttacks.FX_CUBE_NUKE, anchor, 0, 0, (float)DarkgoBalance.CUBE_KILL_RANGE, DarkgoBalance.CUBE_NUKE_TICKS);
            d.level().playSound(null, anchor.x, anchor.y, anchor.z, SoundEvents.GENERIC_EXPLODE, d.getSoundSource(), 12, .3F);
            d.level().playSound(null, anchor.x, anchor.y, anchor.z, SoundEvents.DRAGON_FIREBALL_EXPLODE, d.getSoundSource(), 12, .4F);
            if (server != null) server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, anchor.x, anchor.y + 1, anchor.z, 24, 14, 2, 14, 0);
            doomed.clear();
            for (Player p : d.fighters(DarkgoBalance.CUBE_KILL_RANGE)) doomed.add(p.getUUID());
            d.cubeBits(0);
            d.cubeDone();
        }
        // The blast wave sweeps out over the arena; nobody who was in range at the impact outruns it.
        int since = t - DarkgoBalance.CUBE_IMPACT_AT;
        if (!doomed.isEmpty() && since <= DarkgoBalance.CUBE_KILL_WAVE_TICKS) {
            double reach = DarkgoBalance.CUBE_KILL_RANGE * since / DarkgoBalance.CUBE_KILL_WAVE_TICKS;
            doomed.removeIf(id -> {
                Player p = d.level().getPlayerByUUID(id);
                if (p == null || !p.isAlive()) return true;
                double dx = p.getX() - anchor.x, dz = p.getZ() - anchor.z;
                if (since < DarkgoBalance.CUBE_KILL_WAVE_TICKS && dx * dx + dz * dz > reach * reach) return false;
                // An execution, not a hit: the same kind of death as /kill (no armor, totem, Euforia or anything saves it).
                execute(p);
                return true;
            });
        }
        if (t >= DarkgoBalance.CUBE_THROW_TICKS) {
            d.setState(State.DESCEND);
        }
    }
    private void execute(Player p) {
        p.invulnerableTime = 0;
        p.hurt(d.damageSources().genericKill(), Float.MAX_VALUE);
        if (p.isAlive()) { p.setHealth(0); p.die(d.damageSources().genericKill()); }
    }

    // ---------------------------------------------------------------- misc
    private void tell(Component title, Component subtitle) {
        for (Player p : d.fighters(DarkgoBalance.CUBE_RANGE)) if (p instanceof ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            sp.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }
    private void clear() {
        destroyed = 0; exposed = -1; coreHits = 0; attacksDone = 0; lostSize = 0; delayedWave = -1;
        orbs.clear(); beams.clear(); waves.clear(); counted.clear(); doomed.clear();
    }
    /** Interrupted (reset, removal): everything goes. */
    void cancel() {
        clear();
        d.cubeBits(0);
    }
}

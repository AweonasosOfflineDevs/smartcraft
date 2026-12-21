package net.smartgo.smartcraft.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.Ability;
import net.smartgo.smartcraft.entity.Darkgo.State;
import org.joml.Vector3f;

/**
 * Darkgo's phase 2 (67 % of his health and below): the transition (kneel, roar, wave), the hand-to-hand pressure (he
 * engages whoever he is chasing), the Danza de las Sombras (phase 2's Tajo Fantasma: four shadows, five cuts, then
 * the shadows shoot dark arrows) and the Ruptura del Offline (columns of energy, then he blinks in and brings the
 * sword down). Server side only; the client gets the states, the animations and DarkgoFx packets. No block is ever
 * changed: cracks, columns and shadows are drawn by the client and expire on their own.
 */
final class DarkgoPhaseTwo {
    static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(.9F, .08F, .05F), 1.3F);
    static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(.04F, .02F, .05F), 1.8F);
    private final Darkgo d;

    DarkgoPhaseTwo(Darkgo d) { this.d = d; }

    private DarkgoAttacks a() { return d.attacks; }
    private ServerLevel server() { return d.level() instanceof ServerLevel s ? s : null; }

    // ================================================================ transition
    /** On the ground: one knee down, a hand on the floor (the superhero landing pose), cracks around him. */
    void transitionKneel() {
        d.playAnim(null);
        a().fx(DarkgoAttacks.FX_CRACK, d.position(), 0, 0, 5, DarkgoBalance.TRANSITION_TICKS);
        d.playSound(SoundEvents.GENERIC_BIG_FALL, 1.5F, .5F);
        d.playSound(SoundEvents.WARDEN_EMERGE, 1.2F, .9F);
    }
    void transitionTick(int t) {
        ServerLevel server = server();
        if (server != null && t % 2 == 0) {
            server.sendParticles(BLACK, d.getX(), d.getY() + .3, d.getZ(), 4, .6, .1, .6, .04);
            if (t % 6 == 0) server.sendParticles(RED, d.getX(), d.getY() + .1, d.getZ(), 6, 1.2, .05, 1.2, .02);
        }
        if (t == DarkgoBalance.TRANSITION_KNEEL_TICKS) {
            d.playAnim(DarkgoAnim.PHASE2_ROAR);
            d.playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .6F);
        }
        if (t == DarkgoBalance.TRANSITION_KNEEL_TICKS + DarkgoBalance.TRANSITION_ROAR_AT) roar();
    }
    /** The roar: a wave of dark energy throws everybody close back (no damage). */
    private void roar() {
        d.playSound(SoundEvents.RAVAGER_ROAR, 3, .55F);
        d.playSound(SoundEvents.WITHER_SPAWN, 1.5F, .9F);
        d.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1, 1.4F);
        double r = DarkgoBalance.TRANSITION_PUSH_RADIUS;
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(r, 3, r), a()::hittable)) {
            double dist = e.distanceTo(d);
            if (dist > r) continue;
            Vec3 away = e.position().subtract(d.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, d.getYRot()) : away.normalize();
            double k = DarkgoBalance.TRANSITION_PUSH * (1 - dist / (r + 1) * .5);
            e.push(away.x * k, .45, away.z * k);
            e.hurtMarked = true;
        }
        ServerLevel server = server();
        if (server != null) {
            for (int i = 0; i < 36; i++) {
                double ang = i * Math.PI * 2 / 36;
                server.sendParticles(BLACK, d.getX(), d.getY() + .4, d.getZ(), 0, Math.cos(ang), .05, Math.sin(ang), .9);
                server.sendParticles(RED, d.getX(), d.getY() + 1, d.getZ(), 0, Math.cos(ang), .1, Math.sin(ang), .6);
            }
            server.sendParticles(ParticleTypes.SONIC_BOOM, d.getX(), d.getY() + 1.2, d.getZ(), 1, 0, 0, 0, 0);
        }
    }

    // ================================================================ hand to hand: engage whoever he is hunting
    /** From IDLE: the hunted player within reach, a sequence (no dash: he has to run up to him); true if started. */
    boolean engage() {
        if (!(d.getTarget() instanceof Player t) || !t.isAlive() || t.isCreative() || t.isSpectator()) return false;
        return d.distanceTo(t) <= DarkgoBalance.P2_ENGAGE && d.startCombo(t);
    }
    /** He keeps the player he picked; only if that one is gone (dead, out of the arena) does he pick another. */
    void retarget() {
        LivingEntity now = d.getTarget();
        boolean nowOk = now instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator() && now.distanceTo(d) <= DarkgoBalance.ARENA_RANGE;
        if (nowOk) return;
        List<Player> all = d.fighters(DarkgoBalance.ARENA_RANGE);
        d.setTarget(all.isEmpty() ? null : all.get(d.getRandom().nextInt(all.size())));
    }

    // ================================================================ Tajo Fantasma — Danza de las Sombras
    /**
     * A shadow: each one is a Tajo Fantasma of its own. It appears beside Darkgo (one arm of the cross), its line warned
     * outwards (the strip and half circle), dashes along it at dashAt (game time) cutting whoever is on the strip, ends
     * with the big half circle, then stays where it stopped shooting arrows.
     */
    private static final class Shadow {
        final Vec3 from, to;
        final float yaw;
        final long dashAt;
        Vec3 pos;
        boolean done;
        long nextShot;
        Shadow(Vec3 from, Vec3 to, long dashAt) {
            this.from = from; this.to = to; this.dashAt = dashAt; pos = from;
            Vec3 dir = to.subtract(from);
            yaw = (float)(Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        }
        Vec3 dir() {
            Vec3 v = new Vec3(to.x - from.x, 0, to.z - from.z);
            return v.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, yaw) : v.normalize();
        }
    }
    private final List<Shadow> shadows = new ArrayList<>();
    private final List<AbstractArrow> arrows = new ArrayList<>();
    private long shadowsEnd, shootFrom, lastDashEnd;
    /** Hit by the dance already: once per target for the whole dance, however many shadows cross him. */
    private final java.util.Set<java.util.UUID> danceHit = new java.util.HashSet<>();

    /** Ticks a shadow's dash takes along a line this long. */
    private static int dashTicks(double length) { return Math.max(1, Mth.ceil(length / DarkgoBalance.SLASH_SPEED)); }

    boolean startDance() {
        List<Player> targets = d.fighters(DarkgoBalance.SLASH_RANGE);
        if (targets.isEmpty()) return false;
        targets.sort(Comparator.comparingDouble(d::distanceToSqr));
        a().still(); d.face(targets.get(0));
        clearShadows(false);
        danceHit.clear();
        d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        Vec3 at = d.position();
        long now = d.level().getGameTime();
        // He holds the stance while the shadows aim; they set off one after the other when his shadow_slash lands.
        long firstDash = now + DarkgoBalance.DANCE_STANCE_TICKS + DarkgoBalance.DANCE_SLASH_IMPACT;
        lastDashEnd = firstDash;
        // A cross: north, south, east, west of him, each dashing straight out. The corners between the arms are safe.
        float[] sides = {180, 0, -90, 90};
        for (int i = 0; i < sides.length; i++) {
            Vec3 dir = Vec3.directionFromRotation(0, sides[i]);
            Vec3 from = at;
            for (double dist : new double[]{DarkgoBalance.SHADOW_DISTANCE, 1.5, .8}) {
                Vec3 p = at.add(dir.scale(dist));
                if (a().roomAt(p)) { from = p; break; }
            }
            double reach = 0;
            for (double step = .5; step <= DarkgoBalance.DANCE_DASH_LENGTH; step += .5) { if (!a().roomAt(from.add(dir.scale(step)))) break; reach = step; }
            Vec3 to = from.add(dir.scale(reach));
            long dashAt = firstDash; // all four at once
            Shadow s = new Shadow(from, to, dashAt);
            shadows.add(s);
            int travel = dashTicks(reach);
            lastDashEnd = Math.max(lastDashEnd, dashAt + travel);
            int wait = (int)(dashAt - now);
            Vec3 floor = a().ground(from.x, from.z, from.y), floorEnd = a().ground(to.x, to.z, to.y);
            double fy = floor != null ? floor.y : from.y;
            a().fx(DarkgoAttacks.FX_WARN_LINE, new Vec3(from.x, fy, from.z), to.x, to.z, (float)(DarkgoBalance.DANCE_HIT_RADIUS * 2), wait);
            a().fx(DarkgoAttacks.FX_WARN_ARC, new Vec3(to.x, floorEnd != null ? floorEnd.y : fy, to.z), to.x + dir.x, to.z + dir.z,
                    (float)DarkgoBalance.DANCE_ARC_RADIUS, wait + travel + 3);
        }
        shootFrom = lastDashEnd + 6;
        shadowsEnd = lastDashEnd + DarkgoBalance.SHADOW_TICKS;
        for (int i = 0; i < shadows.size(); i++) shadows.get(i).nextShot = shootFrom + i * 5L;
        // The client draws them: x2/z2 = where the dash ends, size = ticks until the dash, ticks = the whole life.
        for (Shadow s : shadows) a().fx(DarkgoAttacks.FX_SHADOW, s.from, s.to.x, s.to.z, (int)(s.dashAt - now), (int)(shadowsEnd - now));
        d.setState(State.DANCE_STANCE);
        d.playAnim(DarkgoAnim.SHADOW_STANCE);
        d.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE, 1.5F, .7F);
        d.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2, .5F);
        d.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.2F, 1.4F);
        ServerLevel server = server();
        if (server != null) for (Shadow s : shadows) server.sendParticles(BLACK, s.from.x, s.from.y + 1, s.from.z, 20, .3, .8, .3, .03);
        return true;
    }
    void danceStanceTick() {
        a().still();
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 3 == 0) server.sendParticles(BLACK, d.getX(), d.getY() + 1, d.getZ(), 3, .4, .7, .4, .02);
        if (d.stateTicks() == DarkgoBalance.DANCE_STANCE_TICKS - 6) d.playSound(SoundEvents.ENDER_DRAGON_GROWL, .6F, 1.8F);
        if (d.stateTicks() >= DarkgoBalance.DANCE_STANCE_TICKS) {
            d.setState(State.DANCE_SLASH);
            d.playAnim(DarkgoAnim.SHADOW_SLASH);
        }
    }
    /** He swings with them; the shadows' dashes run in shadowsTick. He waits until the last one has cut. */
    void danceSlashTick() {
        a().still();
        if (d.stateTicks() >= DarkgoBalance.DANCE_SLASH_TICKS && d.level().getGameTime() >= lastDashEnd) d.setState(State.DANCE_RECOVER);
    }
    void danceRecoverTick() {
        a().still();
        int t = d.stateTicks();
        if (t == DarkgoBalance.DANCE_RECOVER_TICKS - 4) {
            d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            d.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1.2F, .7F);
        }
        if (t >= DarkgoBalance.DANCE_RECOVER_TICKS) { d.setState(State.IDLE); d.abilityEnded(Ability.SLASH); }
    }
    /** A shadow's dash, one tick: along its line at the phase 1 speed, cutting the strip; the big half circle at the end. */
    private void dashTick(Shadow s, long now) {
        if (s.done || now < s.dashAt) return;
        if (now == s.dashAt) {
            d.level().playSound(null, s.pos.x, s.pos.y, s.pos.z, SoundEvents.PLAYER_ATTACK_SWEEP, d.getSoundSource(), 2.5F, .6F);
            d.level().playSound(null, s.pos.x, s.pos.y, s.pos.z, SoundEvents.TRIDENT_RIPTIDE_1, d.getSoundSource(), 1.5F, 1.4F);
        }
        Vec3 before = s.pos, left = new Vec3(s.to.x - before.x, 0, s.to.z - before.z);
        double dist = left.length();
        Vec3 after = dist <= DarkgoBalance.SLASH_SPEED ? s.to : before.add(left.scale(DarkgoBalance.SLASH_SPEED / dist));
        s.pos = after;
        cutAlong(s, before, after);
        ServerLevel server = server();
        if (server != null) {
            Vec3 mid = before.add(after).scale(.5);
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, mid.x, mid.y + 1, mid.z, 2, .9, .2, .9, 0);
            server.sendParticles(BLACK, mid.x, mid.y + 1, mid.z, 12, 1.1, .5, 1.1, .02);
        }
        if (after.distanceToSqr(s.to) < 1.0E-4) { s.done = true; bigCut(s); }
    }
    private void cutAlong(Shadow s, Vec3 a, Vec3 b) {
        double r = DarkgoBalance.DANCE_HIT_RADIUS;
        AABB box = new AABB(a, b).inflate(r, 0, r).expandTowards(0, 2.2, 0);
        Vec3 ab = b.subtract(a);
        double len2 = Math.max(1.0E-6, ab.x * ab.x + ab.z * ab.z);
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, box, a()::hittable)) {
            double k = Mth.clamp(((e.getX() - a.x) * ab.x + (e.getZ() - a.z) * ab.z) / len2, 0, 1);
            double dx = e.getX() - (a.x + ab.x * k), dz = e.getZ() - (a.z + ab.z * k);
            if (Math.sqrt(dx * dx + dz * dz) > r + e.getBbWidth() / 2 || !danceHit.add(e.getUUID())) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.DANCE_DAMAGE);
            Vec3 side = new Vec3(-ab.z, 0, ab.x);
            side = side.lengthSqr() < 1.0E-6 ? s.dir() : side.normalize();
            if (side.dot(new Vec3(dx, 0, dz)) < 0) side = side.scale(-1);
            e.knockback(1.1, -side.x, -side.z);
            e.hurtMarked = true;
            ServerLevel server = server();
            if (server != null) server.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 20, .3, .4, .3, .5);
        }
    }
    /** The shadow's big cut where its dash ends: everything in the (wider than his) half circle in front of it. */
    private void bigCut(Shadow s) {
        Vec3 dir = s.dir(), c = s.pos;
        double r = DarkgoBalance.DANCE_ARC_RADIUS;
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r, 2, r).expandTowards(0, 1.5, 0), a()::hittable)) {
            Vec3 to = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            if (to.length() > r + e.getBbWidth() / 2 || to.dot(dir) < -e.getBbWidth() / 2 || !danceHit.add(e.getUUID())) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.DANCE_DAMAGE);
            Vec3 push = to.lengthSqr() < 1.0E-4 ? dir : to.normalize();
            e.knockback(1.3, -push.x, -push.z);
            e.hurtMarked = true;
            ServerLevel server = server();
            if (server != null) server.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 20, .3, .4, .3, .5);
        }
        a().fx(DarkgoAttacks.FX_SLASH, c.add(0, 1.1, 0), c.x + dir.x, c.z + dir.z, (float)r, 7);
        d.level().playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_SWEEP, d.getSoundSource(), 3, .45F);
        d.level().playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_STRONG, d.getSoundSource(), 2, .5F);
        ServerLevel server = server();
        if (server != null) for (int i = -4; i <= 4; i++) {
            double a = Math.atan2(dir.z, dir.x) + i * Math.PI / 8;
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x + Math.cos(a) * r * .6, c.y + 1, c.z + Math.sin(a) * r * .6, 1, 0, 0, 0, 0);
        }
    }
    /** Every tick, whatever Darkgo is doing: the shadows shoot, then fall apart; spent arrows go. */
    void shadowsTick() {
        arrows.removeIf(ar -> {
            if (ar.isRemoved()) return true;
            if (ar.tickCount > 100 || ar.tickCount > 20 && ar.getDeltaMovement().lengthSqr() < 1.0E-4) { ar.discard(); return true; }
            return false;
        });
        if (shadows.isEmpty()) return;
        long now = d.level().getGameTime();
        if (now >= shadowsEnd) { clearShadows(true); return; }
        for (Shadow s : shadows) dashTick(s, now);
        if (now < shootFrom) return;
        for (Shadow s : shadows) {
            if (!s.done || now < s.nextShot) continue;
            s.nextShot = now + DarkgoBalance.SHADOW_SHOT_INTERVAL;
            Vec3 eye = s.pos.add(0, 1.5, 0);
            Player target = d.fighters(DarkgoBalance.SHADOW_RANGE).stream()
                    .filter(p -> d.level().clip(new ClipContext(eye, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, d)).getType() == HitResult.Type.MISS)
                    .min(Comparator.comparingDouble(p -> p.distanceToSqr(s.pos))).orElse(null);
            if (target != null) shoot(eye, target);
        }
    }
    /** A dark arrow: SHADOW_ARROW_DAMAGE and Wither, no pickup, gone after a few seconds. */
    private void shoot(Vec3 from, Player target) {
        Arrow arrow = new Arrow(d.level(), from.x, from.y, from.z);
        arrow.setOwner(d);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        // Vanilla arrow damage is ceil(speed x base): this lands exactly SHADOW_ARROW_DAMAGE.
        arrow.setBaseDamage((DarkgoBalance.SHADOW_ARROW_DAMAGE - .05) / DarkgoBalance.SHADOW_ARROW_SPEED);
        arrow.addEffect(new MobEffectInstance(MobEffects.WITHER, DarkgoBalance.SHADOW_WITHER_TICKS, 0));
        Vec3 to = target.getEyePosition().subtract(0, .4, 0).subtract(from);
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        arrow.shoot(to.x, to.y + flat * .04, to.z, DarkgoBalance.SHADOW_ARROW_SPEED, 1);
        d.level().addFreshEntity(arrow);
        arrows.add(arrow);
        d.level().playSound(null, from.x, from.y, from.z, SoundEvents.SKELETON_SHOOT, d.getSoundSource(), 1, .5F);
        ServerLevel server = server();
        if (server != null) server.sendParticles(BLACK, from.x, from.y, from.z, 6, .15, .15, .15, .02);
    }
    private void clearShadows(boolean fx) {
        ServerLevel server = server();
        if (fx && server != null) for (Shadow s : shadows) {
            server.sendParticles(BLACK, s.pos.x, s.pos.y + 1, s.pos.z, 30, .35, .9, .35, .05);
            server.sendParticles(ParticleTypes.SMOKE, s.pos.x, s.pos.y + 1, s.pos.z, 12, .3, .8, .3, .02);
        }
        if (fx && !shadows.isEmpty()) d.level().playSound(null, shadows.get(0).pos.x, shadows.get(0).pos.y, shadows.get(0).pos.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, d.getSoundSource(), 1.5F, 1.4F);
        shadows.clear();
    }

    // ================================================================ Tajo de la Realidad (the one-shot)
    /** Persistent-data flag of the guards' hidden bodies (DarkgoSummonEvents: no drops, gone after a reload). */
    static final String GUARD_TAG = "smartcraft_darkgo_guard";
    /** A guard: its hidden body, where it stands, when its next ring goes out. */
    private record Guard(Husk body, Vec3 pos, long[] nextWave) {}
    /** A ring of dark electricity spreading from {@code center} since {@code start} (game time). */
    private record Wave(Vec3 center, long start, java.util.Set<java.util.UUID> hit) {}
    private final List<Guard> guards = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final List<Vec3> domes = new ArrayList<>();
    /** Players the cut reached, waiting for their glass to break; game time the blow lands. */
    private final List<Player> cutDown = new ArrayList<>();
    private long cutLandsAt = -1;
    private Vec3 riftAnchor = Vec3.ZERO;
    /** Guards that appeared this cast, and how many of them were killed. */
    private int guardsSpawned, guardsKilled;
    /** Drained: game time he landed (-1 while still falling). */
    private long stunLanded = -1;

    boolean startRift() {
        if (d.fighters(DarkgoBalance.RIFT_RANGE).isEmpty()) return false;
        clearRift();
        guardsSpawned = guardsKilled = 0;
        riftAnchor = d.position();
        a().still();
        d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        d.setNoGravity(true);
        d.hover(riftAnchor.y + DarkgoBalance.RIFT_HEIGHT);
        d.setState(State.RIFT_RISE);
        d.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, .4F);
        d.playSound(SoundEvents.WITHER_SPAWN, .8F, 1.6F);
        return true;
    }
    void riftRiseTick() {
        d.hover(riftAnchor.y + DarkgoBalance.RIFT_HEIGHT);
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 2 == 0) server.sendParticles(BLACK, d.getX(), d.getY() + .5, d.getZ(), 6, .4, .6, .4, .03);
        nightFalls(server);
        if (d.stateTicks() >= DarkgoBalance.RIFT_RISE_TICKS) beginChannel();
    }
    /**
     * In the Overworld, while he rises, night falls (like /time set midnight, but the sky sweeps on): it is night by the
     * time the rift opens, and it stays night. If it already is midnight, nothing changes.
     */
    private long nightFrom = -1, nightTo;
    private void nightFalls(ServerLevel server) {
        if (server == null || server.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        int t = d.stateTicks();
        if (t <= 1) {
            nightFrom = -1;
            long day = server.getDayTime(), inDay = Math.floorMod(day, 24000L);
            if (inDay == 18000) return;
            nightFrom = day;
            nightTo = day - inDay + 18000; // this day's midnight: forwards from day, a little back from late night (no whole day spinning by)
        }
        if (nightFrom < 0) return;
        float k = Math.min(1, t / (float)DarkgoBalance.RIFT_RISE_TICKS);
        k = k * k * (3 - 2 * k);
        server.setDayTime(nightFrom + Math.round((nightTo - nightFrom) * (double)k));
        // Sent every tick, so the sky sweeps smoothly instead of jumping once a second.
        server.getServer().getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                server.getGameTime(), server.getDayTime(), server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)), server.dimension());
        if (k >= 1) nightFrom = -1;
    }
    /** Up there: the guards appear in a cross on the ground, reality tears open behind him. */
    private void beginChannel() {
        long now = d.level().getGameTime();
        int life = DarkgoBalance.RIFT_CHANNEL_TICKS + 5;
        float[] sides = {180, 0, -90, 90};
        for (int i = 0; i < sides.length; i++) {
            Vec3 dir = Vec3.directionFromRotation(0, sides[i]);
            Vec3 spot = null;
            for (double dist = DarkgoBalance.RIFT_GUARD_DISTANCE; dist >= 4 && spot == null; dist -= 2) {
                Vec3 p = riftAnchor.add(dir.scale(dist));
                Vec3 floor = a().ground(p.x, p.z, riftAnchor.y);
                if (floor != null && a().roomAt(floor)) spot = floor;
            }
            if (spot == null) continue;
            Husk body = EntityType.HUSK.create(d.level());
            if (body == null) continue;
            float face = sides[i] + 180; // looking back at him
            body.moveTo(spot.x, spot.y, spot.z, face, 0);
            body.setYHeadRot(face); body.setYBodyRot(face);
            body.setNoAi(true); body.setSilent(true); body.setPersistenceRequired();
            // Invisible through the effect (a mob drops a bare invisible flag on its own), no particles.
            body.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, MobEffectInstance.INFINITE_DURATION, 0, false, false));
            body.getPersistentData().putBoolean(GUARD_TAG, true);
            var health = body.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) health.setBaseValue(DarkgoBalance.RIFT_GUARD_HEALTH);
            body.setHealth(DarkgoBalance.RIFT_GUARD_HEALTH);
            var knock = body.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (knock != null) knock.setBaseValue(1);
            d.level().addFreshEntity(body);
            guards.add(new Guard(body, spot, new long[]{now + DarkgoBalance.RIFT_WAVE_FIRST + i * 10L}));
            guardsSpawned++;
            // The client's shadow: it never dashes (its dash is later than its life), it faces him.
            Vec3 toward = dir.scale(-.01);
            a().fx(DarkgoAttacks.FX_SHADOW, spot, spot.x + toward.x, spot.z + toward.z, 1.0E6F, life);
            ServerLevel server = server();
            if (server != null) server.sendParticles(BLACK, spot.x, spot.y + 1, spot.z, 25, .3, .8, .3, .04);
        }
        // The tear: a huge one in the sky behind him, across the way he looks (the client draws it, the arm and the cut).
        Vec3 back = Vec3.directionFromRotation(0, d.getYRot()).scale(-14);
        a().fx(DarkgoAttacks.FX_RIFT, d.position().add(back.x, 16, back.z), d.getYRot(), 0, 1, DarkgoBalance.RIFT_CHANNEL_TICKS);
        d.setState(State.RIFT_CHANNEL);
        tell(net.minecraft.network.chat.Component.literal("¡ACABA CON LAS 4 SOMBRAS!").withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD),
                net.minecraft.network.chat.Component.literal("o refúgiate en una cúpula").withStyle(net.minecraft.ChatFormatting.GRAY));
        d.playAnim(DarkgoAnim.SHADOW_STANCE);
        d.playSound(SoundEvents.ILLUSIONER_MIRROR_MOVE, 2, .4F);
        d.playSound(SoundEvents.END_PORTAL_SPAWN, .7F, 1.8F);
    }
    void riftChannelTick() {
        d.hover(riftAnchor.y + DarkgoBalance.RIFT_HEIGHT);
        long now = d.level().getGameTime();
        int t = d.stateTicks();
        ServerLevel server = server();
        for (var it = guards.iterator(); it.hasNext(); ) {
            Guard g = it.next();
            if (g.body.isDeadOrDying()) {
                // Killed: its shadow breaks and a dome rises where it stood.
                it.remove();
                guardsKilled++;
                domes.add(g.pos);
                a().fx(DarkgoAttacks.FX_SHADOW_END, g.pos, 0, 0, 1, 0);
                a().fx(DarkgoAttacks.FX_DOME, g.pos, 0, 0, (float)DarkgoBalance.RIFT_DOME_RADIUS, DarkgoBalance.RIFT_CHANNEL_TICKS - t + DarkgoBalance.RIFT_AFTER_TICKS);
                d.level().playSound(null, g.pos.x, g.pos.y, g.pos.z, SoundEvents.BEACON_POWER_SELECT, d.getSoundSource(), 2, 1.4F);
                d.level().playSound(null, g.pos.x, g.pos.y, g.pos.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, d.getSoundSource(), 1.5F, 1.4F);
                if (server != null) server.sendParticles(BLACK, g.pos.x, g.pos.y + 1, g.pos.z, 30, .35, .9, .35, .05);
                continue;
            }
            if (g.body.isRemoved()) { it.remove(); a().fx(DarkgoAttacks.FX_SHADOW_END, g.pos, 0, 0, 1, 0); continue; }
            // Its ring of dark electricity: jump it.
            if (now >= g.nextWave[0] && t < DarkgoBalance.RIFT_CHANNEL_TICKS - 10) {
                g.nextWave[0] = now + DarkgoBalance.RIFT_WAVE_INTERVAL;
                waves.add(new Wave(g.pos, now, new java.util.HashSet<>()));
                int spread = Mth.ceil(DarkgoBalance.RIFT_WAVE_REACH / DarkgoBalance.RIFT_WAVE_SPEED);
                a().fx(DarkgoAttacks.FX_WAVE, g.pos, 0, 0, (float)DarkgoBalance.RIFT_WAVE_REACH, spread);
                d.level().playSound(null, g.pos.x, g.pos.y, g.pos.z, SoundEvents.LIGHTNING_BOLT_IMPACT, d.getSoundSource(), 1.2F, 1.6F);
            }
        }
        if (t % 10 == 0) for (Player p : d.fighters(DarkgoBalance.RIFT_RANGE)) if (!(p instanceof net.minecraft.server.level.ServerPlayer sp) || sp.connection != null) p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "Sombras: " + guardsKilled + "/" + guardsSpawned + "   ·   " + Math.max(0, (DarkgoBalance.RIFT_CHANNEL_TICKS - t) / 20) + " s")
                .withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
        // All of them killed: the portal collapses, no cut; he falls, drained.
        if (guardsSpawned > 0 && guardsKilled >= guardsSpawned) { breakRift(); return; }
        wavesTick(now);
        if (server != null && t % 3 == 0) server.sendParticles(BLACK, d.getX(), d.getY() + 1, d.getZ(), 4, .5, .7, .5, .03);
        if (t == DarkgoBalance.RIFT_CHANNEL_TICKS - 40) d.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3, .5F);
        if (t % 40 == 0) d.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 2, .5F);
        if (t >= DarkgoBalance.RIFT_CHANNEL_TICKS) strikeRift();
    }
    /** The rings spread; each hurts a player once, only one standing on the ground as it passes. */
    private void wavesTick(long now) {
        waves.removeIf(w -> (now - w.start) * DarkgoBalance.RIFT_WAVE_SPEED > DarkgoBalance.RIFT_WAVE_REACH + 1);
        for (Wave w : waves) {
            double r = (now - w.start) * DarkgoBalance.RIFT_WAVE_SPEED;
            for (Player p : d.fighters(DarkgoBalance.RIFT_RANGE)) {
                double dist = Math.sqrt(Mth.square(p.getX() - w.center.x) + Mth.square(p.getZ() - w.center.z));
                if (Math.abs(dist - r) > DarkgoBalance.RIFT_WAVE_WIDTH + p.getBbWidth() / 2) continue;
                if (!p.onGround() || p.getY() - w.center.y > 1 || w.center.y - p.getY() > 2 || !w.hit.add(p.getUUID())) continue;
                p.invulnerableTime = 0;
                p.hurt(d.damageSources().indirectMagic(d, d), DarkgoBalance.RIFT_WAVE_DAMAGE);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1));
                ServerLevel server = server();
                if (server != null) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + .5, p.getZ(), 12, .3, .3, .3, .2);
            }
        }
    }
    /** Under a dome: safe from the cut. */
    private boolean sheltered(Player p) {
        double r = DarkgoBalance.RIFT_DOME_RADIUS + p.getBbWidth() / 2;
        for (Vec3 dome : domes)
            if (Mth.square(p.getX() - dome.x) + Mth.square(p.getZ() - dome.z) <= r * r && p.getY() > dome.y - 1.5 && p.getY() < dome.y + r + 1) return true;
        return false;
    }
    /** The sword comes out: everyone in range not under a dome is cut down; every view freezes and shatters. */
    private void strikeRift() {
        // Chosen now; the blow lands once their view has shattered (cutTick).
        cutDown.clear();
        for (Player p : d.fighters(DarkgoBalance.RIFT_RANGE)) if (!sheltered(p)) cutDown.add(p);
        cutLandsAt = d.level().getGameTime() + DarkgoBalance.RIFT_KILL_DELAY_TICKS;
        a().fx(DarkgoAttacks.FX_SHATTER, d.position(), 0, 0, (float)DarkgoBalance.RIFT_RANGE, 0);
        for (Guard g : guards) { a().fx(DarkgoAttacks.FX_SHADOW_END, g.pos, 0, 0, 1, 0); g.body.discard(); }
        guards.clear(); waves.clear();
        d.playAnim(DarkgoAnim.SHADOW_SLASH);
        d.playSound(SoundEvents.ENDER_DRAGON_GROWL, 3, .5F);
        d.playSound(SoundEvents.GENERIC_EXPLODE, 2, .4F);
        d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, .3F);
        d.setState(State.RIFT_STRIKE);
    }
    /** Every server tick, whatever the state: the cut's blow, when the glass has broken. */
    void cutTick() {
        if (cutLandsAt < 0 || d.level().getGameTime() < cutLandsAt) return;
        cutLandsAt = -1;
        for (Player p : cutDown) {
            if (p.isRemoved() || !p.isAlive() || p.level() != d.level()) continue;
            p.invulnerableTime = 0;
            p.hurt(d.damageSources().indirectMagic(d, d), DarkgoBalance.RIFT_DAMAGE);
        }
        cutDown.clear();
    }
    void riftStrikeTick() {
        d.hover(riftAnchor.y + DarkgoBalance.RIFT_HEIGHT);
        if (d.stateTicks() >= DarkgoBalance.RIFT_AFTER_TICKS) { d.setNoGravity(false); d.setState(State.RIFT_FALL); }
    }
    void riftFallTick() {
        a().still();
        d.setDeltaMovement(0, -Darkgo.fallSpeed(d.stateTicks()), 0);
        if (d.onGround() || d.stateTicks() > 100) {
            domes.clear();
            d.abilityEnded(Ability.RIFT);
            d.superheroLanding();
        }
    }
    /** A title on the screen of every player in the fight. */
    private void tell(net.minecraft.network.chat.Component title, net.minecraft.network.chat.Component subtitle) {
        for (Player p : d.fighters(DarkgoBalance.RIFT_RANGE)) if (p instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 50, 15));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(subtitle));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
        }
    }
    /** The four guards fell: the portal collapses with no cut, he loses his hold on the sky and falls, drained. */
    private void breakRift() {
        waves.clear();
        a().fx(DarkgoAttacks.FX_RIFT_END, d.position(), 0, 0, 1, 0);
        d.playAnim(null);
        d.setNoGravity(false);
        d.defenseModifiers(true);
        stunLanded = -1;
        d.setState(State.RIFT_BROKEN);
        d.riftBroken();
        tell(net.minecraft.network.chat.Component.literal("¡DARKGO ESTÁ DEBILITADO!").withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD),
                net.minecraft.network.chat.Component.literal("¡ataca ahora!").withStyle(net.minecraft.ChatFormatting.YELLOW));
        d.playSound(SoundEvents.GLASS_BREAK, 3, .4F);
        d.playSound(SoundEvents.WITHER_HURT, 2, .5F);
        d.playSound(SoundEvents.BEACON_DEACTIVATE, 2, .5F);
        ServerLevel server = server();
        if (server != null) server.sendParticles(BLACK, d.getX(), d.getY() + 1, d.getZ(), 60, .8, 1, .8, .1);
    }
    /** Falling, then RIFT_STUN_TICKS on the ground doing nothing at all. */
    void riftBrokenTick() {
        // Still, but gravity keeps him on the ground.
        d.getNavigation().stop(); d.xxa = d.zza = 0;
        d.setDeltaMovement(0, Math.min(0, d.getDeltaMovement().y), 0);
        ServerLevel server = server();
        if (stunLanded < 0) {
            if (!d.onGround()) d.setDeltaMovement(0, -Darkgo.fallSpeed(d.stateTicks()), 0);
            if (d.onGround() || d.stateTicks() > 100) {
                stunLanded = d.level().getGameTime();
                d.playSound(SoundEvents.GENERIC_BIG_FALL, 2, .5F);
                d.playSound(SoundEvents.ANVIL_LAND, .7F, .4F);
                domes.clear();
            }
            return;
        }
        long stunned = d.level().getGameTime() - stunLanded;
        if (server != null && stunned % 4 == 0) {
            server.sendParticles(ParticleTypes.SMOKE, d.getX(), d.getY() + d.getBbHeight(), d.getZ(), 3, .3, .1, .3, .01);
            server.sendParticles(RED, d.getX(), d.getY() + 1, d.getZ(), 2, .4, .6, .4, .01);
        }
        if (stunned >= DarkgoBalance.RIFT_STUN_TICKS) {
            d.defenseModifiers(false);
            d.playSound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1, .5F);
            d.abilityEnded(Ability.RIFT);
            if (d.state() == State.RIFT_BROKEN) d.setState(State.IDLE);
        }
    }
    /** Tests: drained after losing his guards. */
    boolean riftLanded() { return stunLanded >= 0; }

    private void clearRift() {
        for (Guard g : guards) { a().fx(DarkgoAttacks.FX_SHADOW_END, g.pos, 0, 0, 1, 0); g.body.discard(); }
        guards.clear(); waves.clear(); domes.clear();
        cutDown.clear(); cutLandsAt = -1;
    }
    /** Tests: the guards' hidden bodies, the domes. */
    List<Husk> riftGuards() { return guards.stream().map(Guard::body).toList(); }
    int domeCount() { return domes.size(); }

    // ================================================================ Ruptura del Offline
    private Player breakTarget;
    private final List<Vec3> columns = new ArrayList<>();
    private Vec3 slamAt;

    boolean startBreak() {
        List<Player> targets = d.fighters(DarkgoBalance.BREAK_RANGE);
        if (targets.isEmpty()) return false;
        breakTarget = targets.get(d.getRandom().nextInt(targets.size()));
        a().still(); d.face(breakTarget);
        // Where the columns will rise: rings around him and one under each player; their cracks warn now.
        columns.clear();
        Vec3 c = d.position();
        for (int ring = 0; ring < DarkgoBalance.BREAK_RINGS; ring++) {
            double r = DarkgoBalance.BREAK_RING_RADIUS + ring * DarkgoBalance.BREAK_RING_STEP;
            int n = Math.max(5, (int)Math.round(Math.PI * 2 * r / DarkgoBalance.BREAK_COLUMN_SPACING));
            double off = d.getRandom().nextDouble() * Math.PI * 2;
            for (int i = 0; i < n; i++) {
                double ang = off + i * Math.PI * 2 / n;
                addColumn(c.x + Math.cos(ang) * r, c.z + Math.sin(ang) * r, c.y);
            }
        }
        for (Player p : targets) addColumn(p.getX(), p.getZ(), p.getY());
        a().fx(DarkgoAttacks.FX_CRACK, c, 0, 0, 3.5F, DarkgoBalance.BREAK_IMPACT + 10);
        d.setState(State.BREAK_CHARGE);
        d.playAnim(DarkgoAnim.OFFLINE_BREAK);
        d.playSound(SoundEvents.BEACON_POWER_SELECT, 2, .5F);
        d.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, .6F);
        return true;
    }
    private void addColumn(double x, double z, double y) {
        Vec3 g = a().ground(x, z, y);
        if (g == null) return;
        for (Vec3 o : columns) if (o.distanceToSqr(g) < 1) return;
        columns.add(g);
        a().fx(DarkgoAttacks.FX_WARN_CIRCLE, g, 0, 0, (float)DarkgoBalance.BREAK_COLUMN_RADIUS, DarkgoBalance.BREAK_IMPACT);
        a().fx(DarkgoAttacks.FX_CRACK, g, 0, 0, (float)DarkgoBalance.BREAK_COLUMN_RADIUS + .4F, DarkgoBalance.BREAK_IMPACT + 6);
    }
    void breakChargeTick() {
        a().still();
        if (breakTarget != null && breakTarget.isAlive()) d.face(breakTarget);
        int t = d.stateTicks();
        ServerLevel server = server();
        if (server != null && t % 2 == 0) {
            // Dark energy gathering in the raised fist.
            Vec3 fist = d.position().add(0, d.getBbHeight() + .7, 0);
            server.sendParticles(BLACK, fist.x, fist.y, fist.z, 3, .25, .25, .25, .02);
            server.sendParticles(RED, fist.x, fist.y, fist.z, 2, .2, .2, .2, .05);
            if (t % 8 == 0) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, fist.x, fist.y, fist.z, 4, .3, .3, .3, .2);
        }
        if (t % 10 == 0) d.playSound(SoundEvents.WARDEN_HEARTBEAT, 1.5F, .8F);
        if (t >= DarkgoBalance.BREAK_IMPACT) {
            erupt();
            d.setState(State.BREAK_STRIKE);
        }
    }
    /** The fist hits the ground: every column rises at once. */
    private void erupt() {
        d.playSound(SoundEvents.GENERIC_EXPLODE, 2.5F, .5F);
        d.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.5F, .7F);
        double r = DarkgoBalance.BREAK_COLUMN_RADIUS;
        List<LivingEntity> hit = new ArrayList<>();
        for (Vec3 c : columns) {
            a().fx(DarkgoAttacks.FX_COLUMN, c, 0, 0, (float)r, DarkgoBalance.BREAK_COLUMN_TICKS);
            AABB box = new AABB(c.x - r, c.y - .5, c.z - r, c.x + r, c.y + 4, c.z + r);
            for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, box, a()::hittable)) {
                if (hit.contains(e) || Math.hypot(e.getX() - c.x, e.getZ() - c.z) > r + e.getBbWidth() / 2) continue;
                hit.add(e);
                e.invulnerableTime = 0;
                e.hurt(d.damageSources().magic(), DarkgoBalance.BREAK_COLUMN_DAMAGE);
                e.push(0, .6, 0);
                e.hurtMarked = true;
            }
        }
        ServerLevel server = server();
        if (server != null) {
            server.sendParticles(ParticleTypes.EXPLOSION, d.getX(), d.getY() + .2, d.getZ(), 3, .6, 0, .6, 0);
            for (Vec3 c : columns) server.sendParticles(BLACK, c.x, c.y + 1, c.z, 6, .3, 1.2, .3, .05);
        }
        columns.clear();
    }
    void breakStrikeTick() {
        int t = d.stateTicks(), blink = DarkgoBalance.BREAK_BLINK_DELAY, impact = blink + DarkgoBalance.SWORD_SLAM_IMPACT;
        if (t < blink) { a().still(); return; }
        if (t == blink) {
            if (breakTarget == null || !breakTarget.isAlive() || breakTarget.isRemoved() || breakTarget.distanceTo(d) > DarkgoBalance.ARENA_RANGE || !blinkTo(breakTarget)) {
                endBreak(); return;
            }
        }
        if (t < impact) {
            a().still();
            if (breakTarget != null && breakTarget.isAlive() && t < impact - 4) d.face(breakTarget);
            return;
        }
        if (t == impact) slam();
        a().still();
        if (t >= impact + DarkgoBalance.BREAK_RECOVER_TICKS) endBreak();
    }
    /** Next to the target, on any free side, sword out; the spot of the blow is marked for the windup. */
    private boolean blinkTo(Player target) {
        Vec3 from = d.position(), t = target.position();
        double base = Math.atan2(from.z - t.z, from.x - t.x);
        Vec3 spot = null;
        for (int i = 0; i < 8 && spot == null; i++) {
            double ang = base + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 4;
            Vec3 p = new Vec3(t.x + Math.cos(ang) * DarkgoBalance.BREAK_SLAM_REACH * 1.6, t.y, t.z + Math.sin(ang) * DarkgoBalance.BREAK_SLAM_REACH * 1.6);
            if (a().roomAt(p)) spot = p;
        }
        if (spot == null) return false;
        d.moveTo(spot.x, spot.y, spot.z, d.getYRot(), 0);
        d.face(target);
        d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        d.playAnim(DarkgoAnim.SWORD_SLAM);
        Vec3 forward = Vec3.directionFromRotation(0, d.getYRot());
        slamAt = d.position().add(forward.scale(DarkgoBalance.BREAK_SLAM_REACH));
        Vec3 floor = a().ground(slamAt.x, slamAt.z, slamAt.y);
        a().fx(DarkgoAttacks.FX_WARN_CIRCLE, floor != null ? floor : slamAt, 0, 0, (float)DarkgoBalance.BREAK_SLAM_RADIUS, DarkgoBalance.SWORD_SLAM_IMPACT);
        d.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5F, .5F);
        d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, .5F);
        ServerLevel server = server();
        if (server != null) {
            server.sendParticles(BLACK, from.x, from.y + 1, from.z, 25, .4, .8, .4, .05);
            server.sendParticles(BLACK, spot.x, spot.y + 1, spot.z, 25, .4, .8, .4, .05);
        }
        return true;
    }
    private void slam() {
        if (slamAt == null) return;
        double r = DarkgoBalance.BREAK_SLAM_RADIUS;
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, new AABB(slamAt, slamAt).inflate(r, 2, r), a()::hittable)) {
            if (Math.hypot(e.getX() - slamAt.x, e.getZ() - slamAt.z) > r + e.getBbWidth() / 2) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.BREAK_SLAM_DAMAGE);
            e.knockback(1, d.getX() - e.getX(), d.getZ() - e.getZ());
            e.hurtMarked = true;
        }
        a().fx(DarkgoAttacks.FX_CRACK, slamAt, 0, 0, (float)r + .5F, 30);
        d.playSound(SoundEvents.GENERIC_EXPLODE, 2, .7F);
        d.playSound(SoundEvents.ANVIL_LAND, 1, .5F);
        ServerLevel server = server();
        if (server != null) {
            var below = d.level().getBlockState(net.minecraft.core.BlockPos.containing(slamAt).below());
            if (!below.isAir()) server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, below), slamAt.x, slamAt.y + .1, slamAt.z, 40, 1, .1, 1, .2);
            server.sendParticles(RED, slamAt.x, slamAt.y + .3, slamAt.z, 20, .8, .2, .8, .1);
        }
    }
    private void endBreak() {
        d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        breakTarget = null; slamAt = null; columns.clear();
        d.setState(State.IDLE);
        d.abilityEnded(Ability.BREAK);
    }

    // ================================================================ shared
    /** Cancelled (death, phase change, reset, removal): shadows, guards and arrows go, nothing pending. */
    void cancel() {
        clearRift();
        clearShadows(false);
        for (AbstractArrow ar : arrows) if (!ar.isRemoved()) ar.discard();
        arrows.clear();
        columns.clear(); breakTarget = null; slamAt = null;
    }
    /** Tests. */
    int shadowCount() { return shadows.size(); }
    List<AbstractArrow> shadowArrows() { return arrows; }
}

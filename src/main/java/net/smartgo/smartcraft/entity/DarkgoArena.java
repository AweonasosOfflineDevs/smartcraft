package net.smartgo.smartcraft.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import static net.smartgo.smartcraft.entity.DarkgoBalance.*;

/**
 * No running from Darkgo. A fighter who has been in the arena and stays out of it for ESCAPE_GRACE_TICKS gets a shadow
 * of him (a {@link DarkgoGhost} of kind SHADOW) right behind them, on the far side from the fight: it follows them while
 * it winds up, then punches them on a long arc back to the ground near the centre of the battle, where they land
 * without fall damage. The arena is the monument's platform when he fights there (also "under it": falling off counts);
 * anywhere else it is ARENA_RADIUS around Darkgo himself, so the centre of the battle is wherever he is.
 */
final class DarkgoArena {
    private final Darkgo d;
    /** Players who have been inside the arena during this fight: only they can "escape" it. */
    private final Set<UUID> joined = new HashSet<>();
    /** Ticks each player has spent outside moving away from the centre (standing still out there is not fleeing). */
    private final Map<UUID, Integer> outside = new HashMap<>();
    /** Game time until which each player is left alone (just brought back). */
    private final Map<UUID, Long> spared = new HashMap<>();
    private final Map<UUID, Chase> chases = new HashMap<>();
    /** Where each player was last tick. */
    private final Map<UUID, Vec3> last = new HashMap<>();

    DarkgoArena(Darkgo d) { this.d = d; }

    private boolean atMonument() {
        if (!d.level().dimension().equals(SmartDimensionTravel.SMART)) return false;
        double dx = d.getX() - (SmartMonument.CENTER.getX() + .5), dz = d.getZ() - (SmartMonument.CENTER.getZ() + .5);
        return dx * dx + dz * dz <= sq(ARENA_MONUMENT_RADIUS + 16) && d.getY() < DarkgoSummoning.HEAD.getY() + 60;
    }
    /** The centre of the battle: the platform's middle at the monument, Darkgo himself elsewhere. */
    Vec3 centre() {
        return atMonument() ? new Vec3(SmartMonument.CENTER.getX() + .5, DarkgoSummoning.HEAD.getY(), SmartMonument.CENTER.getZ() + .5) : d.position();
    }
    double radius() { return atMonument() ? ARENA_MONUMENT_RADIUS : ARENA_RADIUS; }
    /** Whether the player counts as inside the arena right now. */
    boolean inside(Player p) {
        Vec3 c = centre();
        double dx = p.getX() - c.x, dz = p.getZ() - c.z;
        if (dx * dx + dz * dz > sq(radius())) return false;
        return !atMonument() || p.getY() >= c.y - ESCAPE_BELOW;
    }
    private static double sq(double v) { return v * v; }
    /** Whether the player moved away from the centre since last tick (down too, under the monument's platform). */
    private boolean movingAway(Player p, Vec3 prev, Vec3 c) {
        Vec3 move = p.position().subtract(prev), out = p.position().subtract(c);
        boolean below = atMonument() && p.getY() < c.y - ESCAPE_BELOW;
        if (!below) { move = new Vec3(move.x, 0, move.z); out = new Vec3(out.x, 0, out.z); }
        return out.lengthSqr() > 1.0E-6 && move.dot(out.normalize()) > ESCAPE_MOVE;
    }

    void tick() {
        if (!(d.level() instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        for (Iterator<Chase> it = chases.values().iterator(); it.hasNext();) if (!it.next().tick(server, now)) it.remove();
        spared.values().removeIf(until -> until <= now);
        Vec3 c = centre();
        for (Player p : server.players()) {
            UUID id = p.getUUID();
            Vec3 prev = last.put(id, p.position());
            if (!p.isAlive() || p.isSpectator() || p.isCreative()) { outside.remove(id); continue; }
            if (inside(p)) { joined.add(id); outside.remove(id); continue; }
            boolean chase = joined.contains(id) && !chases.containsKey(id) && !spared.containsKey(id)
                    && p.distanceToSqr(c) <= sq(ESCAPE_GIVE_UP)
                    // moved by one of his own grips: that is not running away
                    && p.getId() != d.grappleTarget() && !d.p3.holds(p);
            if (!chase) { outside.remove(id); continue; }
            // Only their own going away counts: Darkgo leaping off, or a player standing just outside, is not fleeing.
            if (prev == null || !movingAway(p, prev, c)) continue;
            if (outside.merge(id, 1, Integer::sum) >= ESCAPE_GRACE_TICKS) {
                outside.remove(id);
                Chase started = Chase.start(this, server, p, now);
                if (started != null) chases.put(id, started);
            }
        }
    }

    /** Fight over (death, reset, removal): shadows go; anyone mid-flight is set down where they were headed. */
    void clear() {
        for (Chase c : chases.values()) c.abort();
        chases.clear(); joined.clear(); outside.clear(); spared.clear(); last.clear();
    }
    /** Tests. */
    boolean chasing(Player p) { return chases.containsKey(p.getUUID()); }

    /** A spot on the ground near the centre for a thrown player to land on. */
    private Vec3 landing(ServerLevel server, Vec3 from) {
        Vec3 c = centre();
        var random = d.getRandom();
        // Prefer the side they flew off from, so the flight does not cross over Darkgo's head.
        double base = Math.atan2(from.z - c.z, from.x - c.x);
        for (int i = 0; i < 12; i++) {
            double ang = base + (random.nextDouble() - .5) * Math.PI * (i < 6 ? .8 : 2);
            double r = 4 + random.nextDouble() * (SHADOW_LAND_SPREAD - 4);
            double x = c.x + Math.cos(ang) * r, z = c.z + Math.sin(ang) * r;
            Vec3 g = groundBelow(x, z, c.y);
            if (g != null) return g;
        }
        Vec3 g = groundBelow(c.x, c.z, c.y);
        return g != null ? g : c;
    }
    /**
     * The first floor at or below {@code y0} (a little above too), searching 48 blocks down: Darkgo may be up in
     * the air. Never the top of the map: in a cave that would be the surface above the fight.
     */
    Vec3 groundBelow(double x, double z, double y0) {
        for (double y = y0; y >= y0 - 48; y -= 9) {
            Vec3 g = d.attacks.ground(x, z, y);
            if (g != null) return g;
        }
        return null;
    }

    // ---------------------------------------------------------------- one chase
    private static final class Chase {
        private final DarkgoArena arena;
        private final Player player;
        @Nullable private final DarkgoGhost shadow;
        private int t;
        private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
        /** The landing spot relative to the centre of the battle: it follows Darkgo if he moves during the flight. */
        private Vec3 offset = Vec3.ZERO;
        private int flight;
        private double arc;

        private Chase(DarkgoArena arena, Player player, @Nullable DarkgoGhost shadow) { this.arena = arena; this.player = player; this.shadow = shadow; }

        @Nullable static Chase start(DarkgoArena arena, ServerLevel server, Player p, long now) {
            Placement at = place(arena, p);
            DarkgoGhost shadow = DarkgoGhost.spawn(server, arena.d, DarkgoGhost.SHADOW, at.pos(), at.yaw(), 1,
                    now + SHADOW_WINDUP_TICKS + SHADOW_FADE_TICKS);
            if (shadow != null) shadow.setAnim(DarkgoAnim.SHADOW_STANCE);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, at.pos().x, at.pos().y + 1, at.pos().z, 20, .3, .8, .3, .02);
            server.sendParticles(DarkgoPhaseTwo.BLACK, at.pos().x, at.pos().y + 1, at.pos().z, 24, .4, .9, .4, .05);
            server.playSound(null, at.pos().x, at.pos().y, at.pos().z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.5F, .4F);
            server.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.2F, 1.4F);
            if (p instanceof ServerPlayer sp) {
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(2, 20, 8));
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                        Component.literal("NO PUEDES ESCAPAR").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)));
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
                        Component.literal("Algo está detrás de ti...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
            }
            return new Chase(arena, p, shadow);
        }
        private record Placement(Vec3 pos, float yaw) {}
        /** Just behind the player on the far side from the centre, facing them (and the centre beyond). */
        private static Placement place(DarkgoArena arena, Player p) {
            Vec3 c = arena.centre();
            Vec3 away = new Vec3(p.getX() - c.x, 0, p.getZ() - c.z);
            away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, p.getYRot()).scale(-1) : away.normalize();
            Vec3 pos = p.position().add(away.scale(1.7));
            float yaw = (float) (Mth.atan2(-away.z, -away.x) * Mth.RAD_TO_DEG) - 90;
            return new Placement(pos, yaw);
        }

        /** One tick; false when the chase is over. */
        boolean tick(ServerLevel server, long now) {
            t++;
            if (!player.isAlive() || player.isRemoved() || player.level() != server || player.isSpectator() || player.isCreative()) {
                if (shadow != null) shadow.discard();
                return false;
            }
            if (t <= SHADOW_WINDUP_TICKS) {
                // It keeps right behind them however they run, winding up.
                Placement at = place(arena, player);
                if (shadow != null) {
                    shadow.place(at.pos(), at.yaw());
                    if (t == SHADOW_WINDUP_TICKS - 5) shadow.setAnim(DarkgoAnim.UPPERCUT);
                }
                if (t == SHADOW_WINDUP_TICKS) punch(server, now);
                return true;
            }
            int f = t - SHADOW_WINDUP_TICKS;
            float k = Math.min(1, f / (float) flight);
            Vec3 c = arena.centre(), aim = c.add(offset);
            Vec3 g = arena.groundBelow(aim.x, aim.z, Math.max(c.y, to.y));
            if (g != null) to = g;
            Vec3 at = from.lerp(to, k).add(0, 4 * arc * k * (1 - k), 0);
            hold(at);
            if (f % 2 == 0) server.sendParticles(DarkgoPhaseTwo.BLACK, at.x, at.y + 1, at.z, 3, .25, .4, .25, .01);
            if (f % 3 == 0) server.sendParticles(ParticleTypes.CLOUD, at.x, at.y + .5, at.z, 1, .1, .1, .1, 0);
            if (f >= flight) { land(server, now); return false; }
            return true;
        }
        private void punch(ServerLevel server, long now) {
            from = player.position();
            to = arena.landing(server, from);
            offset = to.subtract(arena.centre());
            double dist = from.distanceTo(to);
            flight = Mth.clamp((int) Math.round(dist / SHADOW_FLIGHT_SPEED), SHADOW_FLIGHT_MIN, SHADOW_FLIGHT_MAX);
            // High enough to clear the ground in between and to come down onto the arena from above.
            arc = Math.min(SHADOW_ARC_MAX, 4 + dist * SHADOW_ARC) + Math.max(0, from.y - to.y) * .25;
            float dmg = Math.min(SHADOW_DAMAGE, player.getHealth() - 1);
            if (dmg > 0) { player.invulnerableTime = 0; player.hurt(arena.d.damageSources().mobAttack(arena.d), dmg); }
            server.playSound(null, from.x, from.y, from.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 2, .5F);
            server.playSound(null, from.x, from.y, from.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, .8F, 1.4F);
            server.sendParticles(ParticleTypes.EXPLOSION, from.x, from.y + 1, from.z, 1, 0, 0, 0, 0);
            server.sendParticles(DarkgoPhaseTwo.RED, from.x, from.y + 1, from.z, 20, .3, .4, .3, .2);
            if (player instanceof ServerPlayer sp)
                sp.displayClientMessage(Component.literal("¡La sombra de Darkgo te devuelve a la pelea!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        }
        private void land(ServerLevel server, long now) {
            hold(to);
            player.setDeltaMovement(0, -.1, 0);
            server.playSound(null, to.x, to.y, to.z, SoundEvents.PLAYER_BIG_FALL, SoundSource.HOSTILE, 1.5F, .7F);
            server.sendParticles(ParticleTypes.POOF, to.x, to.y + .1, to.z, 14, .5, .05, .5, .03);
            arena.spared.put(player.getUUID(), now + ESCAPE_COOLDOWN_TICKS);
        }
        private void hold(Vec3 at) {
            player.teleportTo(at.x, at.y, at.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0;
        }
        void abort() {
            if (shadow != null) shadow.discard();
            if (t > SHADOW_WINDUP_TICKS && player.isAlive() && !player.isRemoved()) hold(to);
        }
    }
}

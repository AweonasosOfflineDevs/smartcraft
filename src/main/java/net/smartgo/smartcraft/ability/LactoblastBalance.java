package net.smartgo.smartcraft.ability;

/**
 * Single source of truth for Kannodi / Lactoblast MK-IV balance. Times are server ticks (20 = 1 s).
 * Damage values are the initial proposal, still pending approval: change them only here.
 */
public final class LactoblastBalance {
    private LactoblastBalance() {}

    /** 1.5 s preparation (pose, suit opening, emitter charge). */
    public static final int CHARGE_TICKS = 30;
    /** 6 s channel (requested change: 6 s instead of the original 4 s). */
    public static final int FIRE_TICKS = 120;
    /** Immobile + invulnerable window: preparation + channel = 7.5 s. */
    public static final int TOTAL_TICKS = CHARGE_TICKS + FIRE_TICKS;
    /** Shared cooldown, starts when the activation is accepted by the server. */
    public static final int COOLDOWN_TICKS = 60 * 20;
    public static final int LASERS = 4;
    /** Maximum beam length, measured from each emitter. */
    public static final double RANGE = 40;
    /** One combined hit per target every 0.5 s -> 12 pulses over the 6 s channel. */
    public static final int DAMAGE_INTERVAL = 10;
    public static final int PULSES = FIRE_TICKS / DAMAGE_INTERVAL;
    /** Beam thickness for entity hits (half width, blocks). Visual width is independent. */
    public static final double BEAM_RADIUS = .1;
    /** Cosmetic only: suit closing + posture recovery after the ability ended (player is already free). */
    public static final int RECOVER_TICKS = 12;

    /** Damage of ONE laser per pulse. Combined damage = this * lasers hitting the target. */
    public static float damagePerLaser(AbilityBalance.TargetKind kind) {
        return switch (kind) { case PLAYER -> 1.5F; case MOB -> 4F; case BOSS -> 5F; };
    }
    /** Fraction of the target's armor points ignored by the beams (0 = none, 1 = all). */
    public static double armorPenetration(AbilityBalance.TargetKind kind) {
        return switch (kind) { case PLAYER -> .25; case MOB, BOSS -> .5; };
    }

    /**
     * PLACEHOLDER emitter offsets {right, up, forward} in blocks, relative to the feet and the look yaw.
     * The server cannot read model bones: once the Blockbench model exists, copy the rest-pose world
     * offsets of emitter_1..emitter_4 here so damage and visuals start from the same points.
     */
    public static final double[][] EMITTER_OFFSETS = {
            {-.09, 1.02, .24}, {.09, 1.02, .24},
            {-.09, .92, .24}, {.09, .92, .24}};
    /** A point safely inside the caster's hitbox; emitters behind a wall from here are blocked. */
    public static final double SAFE_ORIGIN_HEIGHT = 1.0;

    // ================================================================ LACTOSIL (the ultimate before it evolves)
    /**
     * R without a full Clavos de la Venganza reserve: Kannodi points at an enemy he picked (like CheemsFroger's
     * target) and LACTOSIL_MISSILES milk missiles fly out of his fingertip, LACTOSIL_GAP ticks apart after
     * LACTOSIL_POINT_TICKS of pointing, and chase it wherever it goes. With the reserve full the ultimate evolves:
     * R fires Lactoblast MK-IV instead and spends the reserve.
     */
    public static final int LACTOSIL_COOLDOWN_TICKS = 15 * 20;
    public static final double LACTOSIL_RANGE = 40;
    public static final int LACTOSIL_MISSILES = 6, LACTOSIL_POINT_TICKS = 12, LACTOSIL_GAP = 3;
    /** How long he holds the pointing pose (pointing, the six launches and a beat after). */
    public static final int LACTOSIL_POSE_TICKS = LACTOSIL_POINT_TICKS + LACTOSIL_MISSILES * LACTOSIL_GAP + 14;
    /**
     * Missile flight: launched at LAUNCH_SPEED in a spread arc, accelerating by ACCELERATION to MAX_SPEED; it can only
     * turn TURN radians a tick at first, more the longer it flies (TURN_GROWTH), so it curves round like a missile and
     * always gets there. Gone after LIFE ticks. If its target is gone it looks for another enemy within RETARGET.
     */
    public static final double MISSILE_LAUNCH_SPEED = .55, MISSILE_ACCELERATION = .05, MISSILE_MAX_SPEED = 1.5,
            MISSILE_TURN = .07, MISSILE_TURN_GROWTH = .006, MISSILE_TURN_MAX = .45, MISSILE_RETARGET = 16;
    public static final int MISSILE_LIFE = 8 * 20;
    /** Damage of one missile (armor counts LACTOSIL_ARMOR_PENETRATION less). */
    public static float missileDamage(AbilityBalance.TargetKind kind) {
        return switch (kind) { case PLAYER -> 3F; case MOB -> 8F; case BOSS -> 10F; };
    }
    public static final double LACTOSIL_ARMOR_PENETRATION = .25;
    /**
     * The missiles are jars of milk. Each bursts in a little splash: enemies within JAR_SPLASH_RADIUS other than the
     * one it hit take JAR_SPLASH_DAMAGE of a jar's damage (half that at the edge) and Slowness I for
     * JAR_SPLASH_SLOW_TICKS. A target that survives a direct hit gets Slowness for JAR_SLOW_TICKS, one level more per
     * jar up to level JAR_SLOW_MAX + 1. Once the target is dead the jars still flying rain down JAR_RAIN_MIN to
     * JAR_RAIN_MAX blocks from where it fell.
     */
    public static final double JAR_SPLASH_RADIUS = 2.5, JAR_SPLASH_DAMAGE = .5, JAR_RAIN_MIN = 1.2, JAR_RAIN_MAX = 2.6;
    public static final int JAR_SLOW_TICKS = 3 * 20, JAR_SLOW_MAX = 2, JAR_SPLASH_SLOW_TICKS = 2 * 20;
}

package net.smartgo.smartcraft.ability;

/**
 * Franco's special, "100 FPS: La Pulga". Every tunable value in one place (shared by server and client).
 * Times are in ticks (20 per second) of real server time: the slowed world never stretches them.
 */
public final class PulgaBalance {
    private PulgaBalance() {}

    // ---------------------------------------------------------------- run phase
    /** Max length of the dribbling phase; when it runs out the shot fires on its own with the stored power. */
    public static final int RUN_TICKS = 10 * 20;
    /** Franco's movement speed bonus while running (+60 %, multiplies the total: sprint ~9 blocks/s). */
    public static final double SPEED_BONUS = .6;
    /** Ticks of the activation burst at the start of the run (animation only; Franco can already move). */
    public static final int ACTIVATION_TICKS = 8;
    /**
     * Itoshi Sae intro before the run (Franco anchored, the world already slowed). The 10 s run starts after it.
     * SPIN: the camera starts at his side and accelerates through two full turns while he gathers energy.
     * "Bum" at the end of the spin: he snaps into the pose, the camera brakes hard.
     * REVEAL: the last few degrees in slow motion, settling on his front. HOLD: a beat on his face, then go.
     * 30 + 20 + 6 = 56 ticks = 2.8 s.
     */
    public static final int INTRO_SPIN_TICKS = 30, INTRO_REVEAL_TICKS = 20, INTRO_HOLD_TICKS = 6;
    public static final int INTRO_TICKS = INTRO_SPIN_TICKS + INTRO_REVEAL_TICKS + INTRO_HOLD_TICKS;

    // ---------------------------------------------------------------- slowed world
    /** Everyone and everything inside this radius around Franco moves in slow motion (except Franco and his ball). */
    public static final double SLOW_RADIUS = 40;
    /** Speed of the slowed world: 0.15 = 15 % (living mobs run ~1 of every 7 ticks). */
    public static final float SLOW_FACTOR = .15F;

    // ---------------------------------------------------------------- dribbles (manual, left click)
    /** Horizontal distance at which an enemy offers a dribble. */
    public static final double DRIBBLE_RANGE = 3.2;
    /** Max height difference for a dribble opportunity. */
    public static final double DRIBBLE_HEIGHT = 1.8;
    /** Reaction window: ticks the "¡REGATE!" prompt stays open. */
    public static final int DRIBBLE_WINDOW = 16;
    /** After a missed opportunity, ticks before the same enemy can offer another one. */
    public static final int DRIBBLE_RETRY = 30;
    /** Extra distance tolerated when the click arrives (latency, both moving). */
    public static final double DRIBBLE_TOLERANCE = 1.5;
    /** Top speed (blocks/tick) of the client dash around the enemy; each move's path lives in client PulgaMoves. */
    public static final double DASH_MAX_SPEED = 1.5;

    // ---------------------------------------------------------------- shot
    /** Final shot sequence: wind-up + charge, the ball is set in front, the kick lands, then recovery. */
    public static final int SHOT_TICKS = 24, SHOT_PLACE_TICK = 12, SHOT_KICK_TICK = 15;
    /** Damage: base + per dribble, capped. */
    public static final float BASE_DAMAGE = 20, DAMAGE_PER_DRIBBLE = 8, MAX_DAMAGE = 100;
    /** Fraction of the shot damage the dribbled enemies receive in the discharge (1 = the same amount). */
    public static final float DISCHARGE_FRACTION = 1F;
    /** Projectile range in blocks and speed in blocks per tick. */
    public static final double RANGE = 50, PROJECTILE_SPEED = 2.6;
    /** How strongly the ball bends towards its target's head each tick (0 = straight line). */
    public static final double HOMING = .18;
    /** Half-angle (degrees) of the cone used to pick a target near the crosshair when the ray itself misses. */
    public static final double AIM_CONE = 7;
    /** Visual radius of the impact blast (no blocks are broken, no area damage). */
    public static final float BLAST_RADIUS = 2.5F;

    /** Cooldown, starting when the play ends (shot fired or the ability is interrupted). */
    public static final int COOLDOWN_TICKS = 90 * 20;

    public static float damage(int dribbles) {
        return Math.min(MAX_DAMAGE, BASE_DAMAGE + DAMAGE_PER_DRIBBLE * Math.max(0, dribbles));
    }
}

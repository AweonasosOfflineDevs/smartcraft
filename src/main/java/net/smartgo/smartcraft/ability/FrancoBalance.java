package net.smartgo.smartcraft.ability;

/**
 * Franco piece passives (fast assassin). Times in server ticks (20 = 1 s). Change values only here.
 * La Pulga (full set, R) keeps its own {@link PulgaBalance}; armor stats live in CharacterArmorProfile.FRANCO.
 */
public final class FrancoBalance {
    private FrancoBalance() {}

    // ---------------------------------------------------------------- BOOTS: Aceleración cinética
    /** Momentum gained per tick while sprinting (straight, turning or jumping all count): 0 -> 100 % in 5 s. */
    public static final float MOMENTUM_GAIN = 1 / 100F;
    /** Momentum lost per tick once he has been standing still or walking for longer than the grace time. */
    public static final float MOMENTUM_DECAY = 1 / 50F;
    /** Standing/walking ticks tolerated before losing momentum (hits, jumps and short stops keep it). */
    public static final int MOMENTUM_GRACE = 30;
    /** Horizontal distance per tick that counts as "running" (walking ~0.21, sprinting ~0.28). */
    public static final double RUN_SPEED = .24;
    /** Per level 0..4 (0 = none; 1 Calentamiento 0-25 %, 2 Aceleración 25-50 %, 3 Alta velocidad 50-75 %, 4 100 FPS 75-100 %). */
    public static final double[] LEVEL_SPEED = {0, 0, .10, .20, .30};
    public static final float[] LEVEL_DAMAGE = {0, 0, 0, .15F, .30F};
    public static int level(float momentum) {
        if (momentum <= 0) return 0;
        return momentum < .25F ? 1 : momentum < .5F ? 2 : momentum < .75F ? 3 : 4;
    }

    // ---------------------------------------------------------------- LEGS: Reflejos imposibles
    /** Chance to dodge a melee hit / a projectile completely. */
    public static final float DODGE_MELEE = .5F, DODGE_PROJECTILE = .5F;
    /** Sidestep impulse when dodging. */
    public static final double DODGE_STEP = .55;

    // ---------------------------------------------------------------- HELMET: Visión de la Pulga (client side)
    /** Enemies within this radius are marked, even behind walls. */
    public static final double VISION_RADIUS = 24;

    // ---------------------------------------------------------------- CHEST: Falta táctica
    /** "Behind": the attacker is within this cone behind the target (cos of the half angle from straight behind: 0.35 ~ 110°). */
    public static final double FOUL_BEHIND = .35;
    /** Knock-down stun of a normal mob, and the reduced stun of a boss (bosses never fall). */
    public static final int FOUL_STUN_TICKS = 30, FOUL_BOSS_STUN_TICKS = 10;
    /** The same target cannot be fouled again for this long. */
    public static final int FOUL_TARGET_COOLDOWN = 100;
    /** Forward shove (and lift) of a fouled mob; bosses get the reduced one. */
    public static final double FOUL_PUSH = 1.2, FOUL_LIFT = .3, FOUL_BOSS_PUSH = .35;
}

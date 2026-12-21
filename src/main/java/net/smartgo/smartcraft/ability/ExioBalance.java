package net.smartgo.smartcraft.ability;

import net.minecraft.world.entity.LivingEntity;

/** Exio's ultimate (duelist): every tunable value in one place. Times in server ticks (20 = 1 s). */
public final class ExioBalance {
    private ExioBalance() {}

    // ---------------------------------------------------------------- osu! challenge
    /** Length of the rhythm challenge (the first 3 s of the song). */
    public static final int CHALLENGE_TICKS = 60;
    /** Extra time the server waits for the client's result (lag, last note judgement) before calling it a failure. */
    public static final int CHALLENGE_GRACE_TICKS = 40;
    /** A result reported this much earlier than the challenge end is rejected. */
    public static final int CHALLENGE_EARLY_TOLERANCE = 10;
    /** Misses allowed to still pass. */
    public static final int CHALLENGE_MAX_MISSES = 1;
    /** Hit windows (seconds from the note time): perfect (300), good (100), anything later is a miss. */
    public static final double WINDOW_300 = .08, WINDOW_100 = .16, WINDOW_MISS = .2;
    /** How long the approach circle takes to close on its note (seconds). */
    public static final double APPROACH = .6;
    /** Notes start at this time; notes after the challenge end are not generated. */
    public static final double FIRST_NOTE = .55;
    /** Penalty for a failed challenge (not the full cooldown). 0 = none. */
    public static final int FAIL_COOLDOWN_TICKS = 60;

    // ---------------------------------------------------------------- ultimate state
    public static final int ULTIMATE_TICKS = 45 * 20;
    /** Full cooldown, started when the 45 s state ends (also when it is interrupted). */
    public static final int COOLDOWN_TICKS = 120 * 20;
    /** Music fade-out when the state ends (client). */
    public static final int FADE_TICKS = 40, FADE_INTERRUPTED_TICKS = 10;

    // ---------------------------------------------------------------- critical points
    /** Enemies within this range of Exio get a critical point. */
    public static final double POINT_RANGE = 24;
    /** Per-enemy cooldown after its point was hit. */
    public static final int POINT_COOLDOWN_TICKS = 5 * 20;
    /** Points are (re)assigned every this many ticks. */
    public static final int POINT_SCAN_TICKS = 5;
    /**
     * The critical "point" is a whole profile of the body (front, back, left or right side): a quarter of the turn
     * around the enemy, 45° to each side of that side's normal. A shot is a crit if it enters the hitbox on that
     * profile. Extra angle allowed (degrees): client check / server check (lag margin) / arrows.
     */
    public static final double PROFILE_MARGIN = 0, SERVER_PROFILE_MARGIN = 12, ARROW_PROFILE_MARGIN = 6;
    /** Height of the profile's centre on the body (fraction of the hitbox height): where the crit FX fall back to. */
    public static final double POINT_HEIGHT = .6;

    // ---------------------------------------------------------------- combo animations (cosmetic)
    /** Number of different combo moves a critical strike can play (ExioMoves), never the same twice in a row. */
    public static final int COMBO_STEPS = 5;
    /** Server rate limit (ticks) for relaying combo moves to the players watching. */
    public static final int COMBO_MIN_GAP_TICKS = 3;

    // ---------------------------------------------------------------- melee lunge
    /** Max distance to the enemy (edge of its hitbox) for a lunging strike. */
    public static final double LUNGE_RANGE = 7;
    /**
     * Dash speed cap (blocks/tick; it slows down at the end) and where it stops: 1 block from the enemy's hitbox edge.
     * The dash is driven every tick until it gets there, for at most LUNGE_MAX_TICKS (or until it hits a wall).
     */
    public static final double LUNGE_SPEED = 1.6, LUNGE_STOP = 1;
    public static final int LUNGE_MAX_TICKS = 10;
    /**
     * Server check of a lunging strike (the client already checked the profile; once it lunges the hit is consumed):
     * extra reach over LUNGE_RANGE for latency, and how much the enemy's hitbox grows for "the player is looking at it".
     */
    public static final double STRIKE_REACH_MARGIN = 1.5, STRIKE_AIM_INFLATE = .75;

    // ---------------------------------------------------------------- on hit
    /**
     * A critical point deals two hits, like League's on-hit + true damage:
     * 1. the normal hit (hand or weapon, enchantments and attack charge included; arrows: the arrow's own damage)
     *    multiplied by NORMAL_MULTIPLIER, reduced by armor as usual;
     * 2. true damage: a share of the enemy's max health (ignores armor, Protection and Resistance), capped.
     */
    public static final float NORMAL_MULTIPLIER = 2F;
    public static final float TRUE_DAMAGE_MAX_HEALTH = .06F, TRUE_DAMAGE_CAP = 24;
    /**
     * Bosses (nerf of 2026-12-20, "1 % less"): 5 % instead of 6 %. Both bosses (Darkgo 3000, the king 1200) are past the
     * cap anyway, so the cap shrinks in the same proportion (24 -> 20) or the nerf would change nothing.
     */
    public static final float BOSS_TRUE_DAMAGE_MAX_HEALTH = .05F, BOSS_TRUE_DAMAGE_CAP = TRUE_DAMAGE_CAP * BOSS_TRUE_DAMAGE_MAX_HEALTH / TRUE_DAMAGE_MAX_HEALTH;
    public static float trueDamage(LivingEntity target) {
        if (net.smartgo.smartcraft.ability.AdministrativeEffects.boss(target))
            return Math.min(BOSS_TRUE_DAMAGE_CAP, BOSS_TRUE_DAMAGE_MAX_HEALTH * target.getMaxHealth());
        return Math.min(TRUE_DAMAGE_CAP, TRUE_DAMAGE_MAX_HEALTH * target.getMaxHealth());
    }
    /** Heal: 20 % of the whole crit really dealt (normal hit + true damage, after armor), at least 1.5 hearts (3 HP). */
    public static final float HEAL_FRACTION = .2F, HEAL_MIN = 3;
    public static float heal(float dealt) { return Math.max(HEAL_MIN, dealt * HEAL_FRACTION); }
    /** Speed on hit: Speed II for 1 s. */
    public static final int SPEED_TICKS = 20, SPEED_AMPLIFIER = 1;

    // ================================================================ piece passives
    /**
     * HELMET, Visión de puntos vitales (no ultimate needed): every enemy in POINT_RANGE shows one vital point; hitting
     * it deals the blow times HELMET_MULTIPLIER plus the true damage and Speed II (no heal); that enemy gets no new point
     * for HELMET_POINT_COOLDOWN_TICKS. Each enemy has its own cooldown.
     */
    public static final float HELMET_MULTIPLIER = 1.5F;
    public static final int HELMET_POINT_COOLDOWN_TICKS = 7 * 20;
    /**
     * The ultimate changes it: at first every enemy has its FOUR points (each used on its own; once all four are used,
     * HELMET_POINT_COOLDOWN_TICKS before four new ones). After Exio's first kill in the duel: one point per enemy again,
     * but only ULT_POINT_COOLDOWN_TICKS between them, and the blessing until the duel ends.
     */
    public static final int ULT_POINT_COOLDOWN_TICKS = 30;
    /** Bendición: Regeneration III (amplifier 2) for Exio and his allies (team mates, pets) within BLESSING_RADIUS of him. */
    public static final double BLESSING_RADIUS = 4;
    public static final int BLESSING_AMPLIFIER = 2;
    /** CHEST, Parry: PARRY_CHARGE damage taken (before armor) unlocks it; the stance lasts PARRY_TICKS; the parried blow is blocked and PARRY_REFLECT of it goes back. */
    public static final float PARRY_CHARGE = 30, PARRY_REFLECT = .5F;
    public static final int PARRY_TICKS = 40;
    /** LEGS, Combo ascendente: +COMBO_BONUS damage per hit landed, up to COMBO_MAX_STACKS; lost after COMBO_RESET_TICKS without landing one. */
    public static final float COMBO_BONUS = .05F;
    public static final int COMBO_MAX_STACKS = 6, COMBO_RESET_TICKS = 60;
    /**
     * FEET, Voltereta aérea: jump again in the air = a double jump: FLIP_LIFT up (about 2 blocks higher, a normal jump
     * is .42) and FLIP_SPEED forward (with air drag, about 4 blocks), with a double front flip; untouchable for
     * FLIP_DODGE_TICKS, no fall damage until landing.
     */
    public static final double FLIP_SPEED = .55, FLIP_LIFT = .62;
    public static final int FLIP_DODGE_TICKS = 8, FLIP_COOLDOWN_TICKS = 3 * 20, FLIP_ANIMATION_TICKS = 12;
}

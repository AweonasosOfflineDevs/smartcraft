package net.smartgo.smartcraft.ability;

/**
 * Kannodi piece passives (tank bruiser). Times in server ticks (20 = 1 s). Change values only here.
 * Lactoblast MK-IV keeps its own {@link LactoblastBalance}; armor stats live in CharacterArmorProfile.KANNODI.
 */
public final class KannodiBalance {
    private KannodiBalance() {}

    // ---------------------------------------------------------------- CHEST: Vitalidad de Kannodi
    /** Extra max health from the suit: 20 points = 10 hearts = two more rows. */
    public static final double CHEST_BONUS_HEALTH = 20;

    // ---------------------------------------------------------------- HELMET: Euforia
    /** Duration of EUFORIA (13 s). */
    public static final int EUFORIA_TICKS = 13 * 20;
    /** EUFORIA triggers when a hit leaves Kannodi at this health or less (2 hearts). */
    public static final float EUFORIA_TRIGGER_HEALTH = 4;
    /** Cooldown, starts when EUFORIA triggers (180 s). Persisted with the player. */
    public static final int EUFORIA_COOLDOWN_TICKS = 180 * 20;
    /** Health Kannodi is left with when EUFORIA saves him (and on any lethal hit during EUFORIA). */
    public static final float EUFORIA_SURVIVE_HEALTH = 4;
    /** Attack damage bonus during EUFORIA (multiplies the total: +50 %). */
    public static final double EUFORIA_DAMAGE_BONUS = .5;
    /** Attack speed bonus during EUFORIA (multiplies the total: +30 %). */
    public static final double EUFORIA_ATTACK_SPEED_BONUS = .3;
    /** Life steal during EUFORIA: share of the damage Kannodi really deals that heals him (all of it). */
    public static final float EUFORIA_LIFE_STEAL = 1F;
    /** Visual size during EUFORIA (1.3 = 30 % bigger; rendering only, the hitbox stays vanilla). */
    public static final float EUFORIA_SCALE = 1.3F;
    /** Fraction of the critical-hit BONUS removed when Kannodi is crit during EUFORIA (0.5: x1.5 becomes x1.25). */
    public static final float EUFORIA_CRIT_REDUCTION = .5F;

    // ---------------------------------------------------------------- LEGS: Clavos de la Venganza
    /** Reserve size: damage Kannodi must actually take before the nails can be released. */
    public static final float NAILS_MAX_CHARGE = 100;
    /** Each enemy in the blast takes this fraction of the stored damage (60 %). */
    public static final float NAILS_DAMAGE_FRACTION = .6F;
    /** Blast radius around Kannodi (blocks). Enemies hidden behind solid blocks are not hit. */
    public static final double NAILS_RADIUS = 6;
    /** Cooldown after releasing (10 s). Charging continues meanwhile. */
    public static final int NAILS_COOLDOWN_TICKS = 10 * 20;
    /** Outward push of the nails on each enemy hit. */
    public static final double NAILS_KNOCKBACK = .6;

    // ---------------------------------------------------------------- animation lengths (shared with the client)
    public static final int EUFORIA_ROAR_TICKS = 18, NAILS_RELEASE_TICKS = 12;

    public static float nailsDamage(float charge) { return Math.max(0, charge) * NAILS_DAMAGE_FRACTION; }
}

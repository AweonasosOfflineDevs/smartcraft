package net.smartgo.smartcraft.ability.matias;

/** Every number of Matiasmanco in one place (see docs/matiasmanco-definitiva.md). */
public final class MatiasBalance {
    private MatiasBalance() {}
    public static final String CHARACTER = "matiasmanco";

    // ---------------------------------------------------------------- casco: Memoria del ladrón
    /** An observed ability stays stealable (and hurts half) for this long. */
    public static final int OBSERVE_TICKS = 60 * 20;
    /** He witnesses abilities used this close to him, with a line of sight to whoever used them. */
    public static final double OBSERVE_RADIUS = 24;
    /** Damage taken from an ability under observation is multiplied by this. */
    public static final float OBSERVED_DAMAGE = 0.5F;

    // ---------------------------------------------------------------- pechera: Integración
    /** Pechera: after absorbing someone, another one can take his place only after this (20 s). */
    public static final int INTEGRATION_GAP = 400;
    /** Darkgo's stolen sword: damage, radius, recharge (50 s), and when the sweep lands after the cast. */
    public static final float DARKGO_SWORD_DAMAGE = 20, DARKGO_SWORD_RADIUS = 10;
    public static final int DARKGO_SWORD_RECHARGE = 1000, DARKGO_SWORD_HIT = 34;
    public static final int INTEGRATION_TICKS = 60 * 20;

    // ---------------------------------------------------------------- pantalones: Archivo viviente
    /** Creatures this close, in sight, are catalogued; checked once a second. */
    public static final double CATALOG_RADIUS = 16;
    public static final int CATALOG_EVERY = 20;

    // ---------------------------------------------------------------- botas: Paso fantasma
    /** Initial backwards speed (about 4 blocks with the small hop) and the hop. */
    public static final double DASH_SPEED = 0.62, DASH_HOP = 0.28;
    /** Only an anti-spam gap (not a design cooldown): the next dash after this many ticks. */
    public static final int DASH_GAP = 12;
    public static final int DASH_ANIMATION = 10;

    // ---------------------------------------------------------------- set completo: el libro (tocar J)
    /** The thrown book hurts this much; it can be thrown again at once (no recharge). */
    public static final float BOOK_DAMAGE = 8;
    public static final double BOOK_RANGE = 22, BOOK_SPEED = 1.15, BOOK_RETURN_SPEED = 1.3, BOOK_GRAVITY = 0.035, BOOK_LIFT = 0.28;
    public static final int BOOK_OUT_MAX = 26;
    /** Safety: a book still flying after this long is dropped. */
    public static final int BOOK_LOST_AFTER = 15 * 20;

    // ---------------------------------------------------------------- definitiva (mantener J)
    /** Holding J this long opens the book with the chosen stolen ability (or closes it early). */
    public static final int ULT_HOLD = 40;
    /** The open book lasts this long: tapping J uses the ability (its own recharge); no tools meanwhile. */
    public static final int ULT_TICKS = 3 * 60 * 20;
    /** The opening film (6.5 s, part of those 3 minutes): he cannot move or act, and nothing hurts him. */
    public static final int ULT_FILM_TICKS = 130;
    /** After it ends (or is cancelled), before it can be opened again. */
    public static final int ULT_COOLDOWN = 30 * 20;

    /**
     * Abilities of the modpack's creatures hit according to the creature's real attack: a hit of BOOST_REFERENCE
     * becomes that attack and the others grow in proportion, up to BOOST_HIT_CAP per hit (before armor), never less
     * than the ability's own damage.
     */
    public static final float BOOST_REFERENCE = 10, BOOST_HIT_CAP = 30;

    /**
     * Stats copied from a creature without armor: this share of what it has over Matiasmanco's own base, with a
     * cap per attribute (health, armor, toughness, attack, knockback resistance).
     */
    public static final double STAT_SHARE = 0.5;
    public static final double CAP_HEALTH = 20, CAP_ARMOR = 10, CAP_TOUGHNESS = 6, CAP_ATTACK = 8, CAP_KNOCKBACK = 0.5;
}

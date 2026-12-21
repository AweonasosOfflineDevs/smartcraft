package net.smartgo.smartcraft.entity;

/** Tunables of Alanreyes, rey de la Sapofuerte (see docs/alanreyes.md). Times are in ticks. */
public final class AlanreyesBalance {
    private AlanreyesBalance() {}

    public static final double HEALTH = 300, SPEED = 0.30, ATTACK = 1, ATTACK_SPEED = 4, FOLLOW_RANGE = 48, ARMOR = 0;

    /** Code levels (0..4) where the impostor stalks. Piso 1 (the Ruins) is calm and Piso 5 is his throne. */
    public static final int FIRST_STALK_LEVEL = 1, LAST_STALK_LEVEL = 3;
    /** Wait after the first player enters a complex, then between two appearances. */
    public static final int FIRST_DELAY = 30 * 20, APPEAR_MIN = 20 * 20, APPEAR_MAX = 40 * 20, RETRY = 5 * 20;
    /** He appears this far (horizontal blocks) from his quarry, out of every player's sight. */
    public static final double SPOT_MIN = 10, SPOT_MAX = 26, SPOT_CLEARANCE = 6;
    /** Never seen after this long: he leaves and the director tries elsewhere. */
    public static final int UNSEEN_LIFETIME = 45 * 20;
    /** How long a visit lasts (seen or not) before he walks off and vanishes out of sight. */
    public static final int STAY_MIN = 90 * 20, STAY_MAX = 150 * 20;
    /**
     * A player sees him when he is in front of them (cosine of the angle to their view direction above this) and no
     * block is in between, up to this distance.
     */
    public static final double SIGHT_COSINE = 0.2, SIGHT_DISTANCE = 64;
    /** Leaving or fleeing, he vanishes once nobody has looked at him for this many ticks (one blink is not enough). */
    public static final int VANISH_GRACE = 10;
    /** ...and nobody closer than this (they could turn around any moment). */
    public static final double VANISH_CLEARANCE = 6;
    /** Chest scene: how far he looks for one, and how long he keeps it open. */
    public static final int CHEST_RADIUS = 16, CHEST_OPEN_TICKS = 40;

    // ---------------------------------------------------------------- like a real player
    /** Fleeing after a hit: sprint speed (multiplier) and how long before he vanishes even if somebody still watches. */
    public static final double FLEE_SPEED = 1.5;
    public static final int FLEE_MAX = 60 * 20;
    /** He never dies in the maze: a blow can leave him at this much health at the least. */
    public static final float MIN_HEALTH = 1;

    // ---------------------------------------------------------------- the grab and the faint (Piso 2)
    /** Code levels where he grabs a player who is alone (Pisos 2 and 3). Piso 4 gets its own punishment later. */
    public static final int GRAB_FIRST_LEVEL = 1, GRAB_LAST_LEVEL = 2;
    /** He waits this long into a visit before sneaking up, and this long after being spotted while sneaking. */
    public static final int GRAB_AFTER = 10 * 20, GRAB_RETRY = 10 * 20, SNEAK_MAX = 30 * 20;
    /** Alone = no other player of the complex this close to the quarry. */
    public static final double ALONE_RADIUS = 12;
    /** Sneaking speed (multiplier) and how close he must get behind them. */
    public static final double SNEAK_SPEED = 0.8, GRAB_REACH = 1.7;
    /** Piso 2: walking up behind them (upright, at a normal walk). */
    public static final double P2_WALK_SPEED = 1.0;
    /**
     * The struggle: grip goes -1 (he wins) .. +1 (the player escapes). Each space press pushes it up, he pulls it down
     * a little harder every tick. About 3 presses a second is enough to win.
     */
    public static final float GRIP_PRESS = 0.1F, GRIP_PULL = 0.009F, GRIP_PULL_GROWTH = 0.00008F;
    public static final int GRIP_MAX_PRESSES = 6, GRAB_MAX = 8 * 20;
    /** How much harder he pulls on each floor (by level: Ruins, Piso 2, Piso 3, Piso 4): Piso 3 a bit, Piso 4 a lot. */
    public static final float[] GRIP_PULL_SCALE = {1F, 1F, 1.3F, 1.6F};
    public static float gripScale(int level) { return GRIP_PULL_SCALE[Math.max(0, Math.min(level, GRIP_PULL_SCALE.length - 1))]; }
    /** Fainted: blind, dizzy and nearly unable to move for this long. */
    public static final int FAINT_TICKS = 6 * 20;
    /** What he steals ends up in a chest this close to where he vanishes (gone if every chest is full). */
    public static final int HIDE_RADIUS = 24;

    // ---------------------------------------------------------------- the cocoon and the Capullera (Piso 3)
    /** Blinded this long on waking up in the cocoon (hides the move to the chamber). */
    public static final int COCOON_WAKE = 30;
    /**
     * Blows from inside needed to tear the cocoon, and at most one counted every this many ticks (so about 6 s of
     * steady hitting). A friend's blow from outside counts as this many.
     */
    public static final int COCOON_HITS = 20, COCOON_HIT_EVERY = 6;
    public static final float COCOON_FRIEND_HIT = 3;
    /** Mending silk (the throne's cocoons): knits back this much per tick after this many ticks untouched (~1 blow a second). */
    public static final int COCOON_MEND_AFTER = 40;
    public static final float COCOON_MEND = 1F / 30 / 20;
    /** Damage the player inside takes, as a fraction. */
    public static final float COCOON_DAMAGE = 0.5F;
    /** The chamber's spawners: first mob this soon after someone arrives, then one every so often, up to this many alive. */
    public static final int CHAMBER_FIRST_SPAWN = 60, CHAMBER_SPAWN_EVERY = 70, CHAMBER_MAX_MOBS = 5;
    /** Empty this long (everybody out or dead): the chamber shuts and resets. */
    public static final int CHAMBER_RESET_AFTER = 100;

    // ---------------------------------------------------------------- the chest ambush (Pisos 2 and 3)
    /**
     * Opening a chest alone: the chance that he is there when the lid goes down, grabbing face to face; how long the
     * chest stays open first (ticks, at random in between), and how long before the same player can be ambushed again.
     */
    public static final float AMBUSH_CHANCE = 0.2F;
    public static final int AMBUSH_DELAY_MIN = 15, AMBUSH_DELAY_MAX = 40, AMBUSH_COOLDOWN = 120 * 20;

    // ---------------------------------------------------------------- Piso 3: fiercer and smarter
    /** Between two appearances on Piso 3 (instead of APPEAR_MIN..MAX). */
    public static final int P3_APPEAR_MIN = 10 * 20, P3_APPEAR_MAX = 20 * 20;
    /** He starts creeping up this soon, retries this soon, and is back this soon after slipping away. */
    public static final int P3_GRAB_AFTER = 5 * 20, P3_GRAB_RETRY = 5 * 20, P3_RETURN_MIN = 3 * 20, P3_RETURN_MAX = 7 * 20;
    /** A group that never splits gets the unfair grab this soon; meanwhile he has the maze split them every so often. */
    public static final int P3_UNFAIR_AFTER = 45 * 20, P3_SPLIT_EVERY = 6 * 20;
    public static final double P3_SNEAK_SPEED = 0.95;
    /**
     * Piso 3, caught creeping up: within this distance he rushes them (for at most CHARGE_MAX ticks) and grabs them by
     * the throat; farther, he plays dumb, and creeps up again once they have not looked at him for DUMB_RESUME ticks.
     * Someone who walks right up to him while he plays dumb (DUMB_CLOSE) is grabbed; after DUMB_MAX he walks off.
     */
    public static final double P3_CHARGE_RANGE = 12, P3_DUMB_CLOSE = 3.5;
    public static final int P3_CHARGE_MAX = 5 * 20, P3_DUMB_RESUME = 20, P3_DUMB_MAX = 25 * 20;
    // ---------------------------------------------------------------- Piso 4: his true form
    /**
     * Piso 4, found out (caught creeping up, close enough, or hit): he drops the disguise and shows his true form, the caterpillar.
     * REVEAL ticks rearing up, then he rushes them (POUNCE_SPEED, at most POUNCE_MAX ticks) and leaps from LEAP_RANGE
     * onto their face. Pinned, he tries to sting them in the mouth: the usual space-mash struggle, where a friend's
     * blow on him gives the pinned one FRIEND_HELP of the bar. Losing, he lays his eggs in them (see EGG_*)
     * and runs; breaking free, he runs and is gone. In his true form he resists knockback (TRUE_KNOCKBACK).
     */
    public static final int P4_REVEAL = 14, P4_POUNCE_MAX = 8 * 20, P4_LEAP_COOLDOWN = 25;
    public static final double P4_POUNCE_SPEED = 1.55, P4_LEAP_RANGE = 5, P4_STING_REACH = 1.9, P4_TRUE_KNOCKBACK = 0.8;
    public static final float P4_FRIEND_HELP = 0.2F;
    /** Piso 4: unseen, he still drops the act once this close (behind them or not, it does not matter). */
    public static final double P4_ATTACK_RANGE = 4;
    /**
     * Piso 4: a block the players put between him and his prey (never one of the dungeon's own) is broken, like a
     * player mining it: DIG_TICKS disguised, DIG_TRUE in his true form, after DIG_AFTER ticks without getting closer.
     */
    public static final int P4_DIG_TICKS = 30, P4_DIG_TRUE = 12, P4_DIG_AFTER = 15;
    /**
     * Piso 4, the total shapeshifter: this often he comes as a thing (a chest, a barrel, a pot, a cauldron) instead of
     * a player, OBJECT_MIN..MAX blocks from the quarry where nobody sees it. Anyone who comes within OBJECT_TRIGGER (or
     * opens or hits it) gets him on the face at once, with a scream. Left alone for OBJECT_MOVE ticks and unseen, he
     * turns up somewhere else.
     */
    public static final float P4_OBJECT_CHANCE = 0.85F;
    /** Of the things he becomes, this share is a chest (the rest: barrel, pot, cauldron, bone block). */
    public static final float P4_OBJECT_CHEST = 0.55F;
    /** Between two appearances on Piso 4 (he hunts more often there than anywhere). */
    public static final int P4_APPEAR_MIN = 6 * 20, P4_APPEAR_MAX = 12 * 20;
    /**
     * Piso 4, a real chest opened alone: the chance that he bursts out of it onto their face (the jumpscare), after
     * the same delay as the chest ambush of Pisos 2-3.
     */
    public static final float P4_AMBUSH_CHANCE = 0.3F;
    /**
     * Piso 4, just to scare: every so often (RUN_BY_MIN..MAX ticks, per player) he crawls fast across the corridors
     * ahead of them, as himself, from a hidden spot RUN_BY_NEAR..FAR blocks away to another one, and is gone.
     */
    public static final int P4_RUN_BY_MIN = 35 * 20, P4_RUN_BY_MAX_WAIT = 75 * 20, P4_RUN_BY_MAX = 8 * 20;
    public static final double P4_RUN_BY_NEAR = 9, P4_RUN_BY_FAR = 22, P4_RUN_BY_SPEED = 1.9;
    public static final double P4_OBJECT_TRIGGER = 2.6;
    public static final int P4_OBJECT_MIN = 6, P4_OBJECT_MAX = 16, P4_OBJECT_MOVE = 30 * 20;
    /**
     * Piso 4, losing the struggle: he lays eggs in them. The eggs (an effect milk does not cure) take EGG_DAMAGE every
     * EGG_EVERY ticks until they die; then their head crawls off on spider legs (see {@link HeadCrawler}).
     */
    public static final int P4_EGG_EVERY = 30, P4_EGG_TICKS = 20 * 60 * 20;
    public static final float P4_EGG_DAMAGE = 1F;
    /**
     * The head crawlers: HEALTH, leap from LEAP_RANGE (every LEAP_COOLDOWN), on someone's face they bite BITE every
     * BITE_EVERY ticks. Each space press of the victim tears TEAR of the way off (it grips back TEAR_DECAY a tick);
     * thrown off, it is stunned for STUN ticks.
     */
    public static final float CRAWLER_HEALTH = 10, CRAWLER_BITE = 1.5F, CRAWLER_TEAR = 0.09F, CRAWLER_TEAR_DECAY = 0.006F;
    public static final double CRAWLER_SPEED = 0.32, CRAWLER_LEAP_RANGE = 4.5;
    public static final int CRAWLER_BITE_EVERY = 20, CRAWLER_LEAP_COOLDOWN = 30, CRAWLER_STUN = 40;
    /**
     * Creeping up (every floor): if he gets no closer for this long and nobody sees him, he cuts in, reappearing in a
     * hidden corridor this far behind the quarry.
     */
    public static final int STALL_TICKS = 50;
    public static final double CUT_IN_MIN = 6, CUT_IN_MAX = 12;

    // ---------------------------------------------------------------- out of sight, back behind you
    /** Once seen, losing every player's sight this long makes him disappear and come back behind the quarry. */
    public static final int LOST_SIGHT = 40;
    /** Never seen for this long after being placed: he moves behind the quarry again. */
    public static final int REPOSITION = 30 * 20;

    // ---------------------------------------------------------------- fighting like a player
    /** Player reach, and how far he backs off between blows (while the weapon's cooldown recovers). */
    public static final double REACH = 3.0, BACK_OFF = 4;
    /** Chance to jump for a critical hit when the blow is ready. */
    public static final float CRIT_CHANCE = 0.75F;

    // ---------------------------------------------------------------- eating
    /** He eats (the copied player's food) after losing this much health, then waits before eating again. */
    public static final float EAT_BELOW_MISSING = 4;
    public static final int EAT_COOLDOWN = 5 * 20;
    /** Health back per point of the food's nutrition. */
    public static final float HEAL_PER_NUTRITION = 2;

    // ---------------------------------------------------------------- coming back
    /** After slipping away (lost from sight, or spotted creeping up) he is back this soon, behind the quarry. */
    public static final int RETURN_MIN = 5 * 20, RETURN_MAX = 12 * 20;
    /** How often he checks for someone to catch, and how long a group may stay together before he plays unfair. */
    public static final int CHECK = 1, UNFAIR_AFTER = 90 * 20;
    /** Unfair grab: the others nearby are blinded this long. */
    public static final int BLACKOUT_TICKS = 4 * 20;

    // ================================================================ THE THRONE (Piso 5): Alanreyes, rey de la Sapofuerte
    /** Four times his size: a 2.4 x 7.2 block caterpillar. */
    public static final float KING_SCALE = 4;
    public static final double KING_HEALTH = 1200, KING_ARMOR = 10, KING_TOUGHNESS = 4, KING_SPEED = 0.24, KING_FOLLOW = 64;
    /** Comes back this long after he dies (one Minecraft day); the first death opens the wall of the Ruins for good. */
    public static final int KING_RESPAWN = 24000;
    /** Nobody in the hall this long: he goes back into hiding, whole again (no wait to fight him again). */
    public static final int KING_LEASH = 30 * 20;
    /** Rises at the centre of the hall: untouchable for these ticks, roaring. */
    public static final int KING_INTRO = 60;
    /**
     * He waits before the throne at the size of the maze Alanreyes until somebody comes this close (blocks, flat), then
     * grows to full size over KING_GROW ticks (the first part of the intro).
     */
    public static final double KING_WAKE = 14;
    public static final int KING_GROW = 40;
    /** Between two attacks (random), and his bite when someone is close (damage, reach past his body, cooldown). */
    public static final int KING_PAUSE_MIN = 50, KING_PAUSE_MAX = 90;
    public static final float KING_BITE = 22;
    /** Share of every hit he shrugs off, except while he lies knocked out (his beam interrupted by an arrow). */
    public static final float KING_DAMAGE_REDUCTION = .6F;
    public static final double KING_BITE_REACH = 2.6;
    public static final int KING_BITE_EVERY = 30;

    /** Charge: rears up PREP ticks facing his prey, then runs straight up to RUN ticks at SPEED blocks/tick. Hit: DAMAGE. */
    public static final int CHARGE_PREP = 25, CHARGE_RUN = 45;
    public static final double CHARGE_SPEED = 0.8;
    public static final float CHARGE_DAMAGE = 28;
    /** He hits a wall at full speed: stunned this long (no attacks, the window to hit him). */
    public static final int CHARGE_WALL_STUN = 50;
    /** Slime trail: lasts this long; standing in it, slowness and poison (amplifiers) refreshed for these ticks. */
    public static final int SLIME_TICKS = 15 * 20, SLIME_EFFECT_TICKS = 60, SLIME_SLOW_AMP = 1, SLIME_POISON_AMP = 0;
    /** Ticks the slime decal takes to fade away at the end of its life. */
    public static final int SLIME_FADE = 60;

    /**
     * Threads: THREADS 3x3 marks on the floor (one on each player first, the rest at random around them) for
     * THREAD_AIM ticks, then silk falls on them: whoever stands inside a mark is wrapped.
     */
    public static final int THREADS = 5, THREAD_AIM = 35;
    public static final double THREAD_HALF = 1.5;
    /** Caught: a cocoon harder than the Capullera one (more blows, and it knits back if you stop). */
    public static final float THREAD_COCOON_HITS = 30;

    /** Eggs: spits EGGS (+1 per extra player, at most EGGS_MAX) that land around the players and hatch Guneitors. */
    public static final int EGGS = 3, EGGS_MAX = 5, EGG_FLIGHT = 20, EGG_HATCH = 50, BROOD_MAX = 6;

    /** Mimic: copies one of the four characters (never the same twice running). */
    public static final int MIMIC_CAST = 25;
    /** Kannodi: milk missiles that home in, each MILK_DAMAGE and a moment of slowness. */
    public static final int MILK_MISSILES = 6, MILK_LIFE = 80;
    public static final float MILK_DAMAGE = 9;
    /** Franco: a ball that blows up on whoever it reaches (or the ground): BALL_DAMAGE at the centre within BALL_RADIUS. */
    public static final float BALL_DAMAGE = 24;
    public static final double BALL_RADIUS = 4, BALL_SPEED = 0.9;
    public static final int BALL_LIFE = 60;
    /** CheemsFroger: two random curses on every player in the hall for CURSE_TICKS. */
    public static final int CURSE_TICKS = 8 * 20;
    /** Exio: everyone gets their four vital points for VITAL_TICKS: any mob hit also deals VITAL_TRUE_SHARE of it as true damage. */
    public static final int VITAL_TICKS = 15 * 20;
    public static final float VITAL_TRUE_SHARE = .5F;

    /**
     * Beam (his weak moment): he charges a beam in his mouth for BEAM_CHARGE ticks, aiming at his prey (locked the last
     * BEAM_LOCK ticks), then fires it BEAM_RANGE blocks: BEAM_DAMAGE to everyone within BEAM_WIDTH of it. A player's
     * arrow while he charges: KNOCKOUT_HIT damage (whole), and he falls knocked out for KNOCKOUT_TICKS (no damage
     * reduction then), getting up over RISE_TICKS.
     */
    public static final int BEAM_CHARGE = 70, BEAM_LOCK = 12, BEAM_SHOW = 10;
    public static final double BEAM_RANGE = 32, BEAM_WIDTH = 1.4;
    public static final float BEAM_DAMAGE = 30, KNOCKOUT_HIT = 60;
    public static final int KNOCKOUT_TICKS = 6 * 20, RISE_TICKS = 20;

    /**
     * Leap: crouches SLAM_PREP ticks, leaps onto where his prey stood (SLAM_FLIGHT ticks in the air, a ring on the floor
     * shows where) and lands: SLAM_DAMAGE to everyone within his body + SLAM_EXTRA blocks; every camera within
     * SLAM_SHAKE_RANGE shakes. No spikes.
     */
    public static final int SLAM_PREP = 20, SLAM_FLIGHT = 22;
    public static final double SLAM_EXTRA = 3, SLAM_HEIGHT = 7, SLAM_SHAKE_RANGE = 24;
    public static final float SLAM_DAMAGE = 26;
}

package net.smartgo.smartcraft.entity;

/** Darkgo, the boss: every tunable value in one place. Times in server ticks (20 = 1 s). */
public final class DarkgoBalance {
    private DarkgoBalance() {}

    // ---------------------------------------------------------------- stats
    /**
     * Three phases of a third of this each (phase 1: 100-67 %, phase 2: 67-33 %, phase 3: 33-0 %). Above vanilla's cap
     * of 1024 for the max health attribute: Darkgo.raiseHealthCap() lifts that cap to this.
     */
    public static final double MAX_HEALTH = 3000;
    /**
     * Share of every hit he shrugs off, after his dodges and blocks: 80 % since 2026-12-20 (before, 70 %). Weakened (shield broken, VULNERABLE; guards killed,
     * RIFT_BROKEN; thrown back after losing the Forcejeo, GRAPPLE_FLUNG; HUNG, FORCE_BROKEN, SHUTDOWN) it does not drop
     * to nothing any more: he still shrugs off WEAKENED_DAMAGE_REDUCTION (and his armor drops as before).
     */
    public static final float DAMAGE_REDUCTION = .8F, WEAKENED_DAMAGE_REDUCTION = .2F;
    /** Every weakened window lasts this much longer than it was designed (2 s, asked on 2026-12-20). */
    public static final int WEAKENED_EXTRA_TICKS = 2 * 20;
    public static final double ARMOR = 12, ARMOR_TOUGHNESS = 6;
    /**
     * Melee hit. Against full Netherite (20 armor, 12 toughness) it lets through about 7.2 (3.5 hearts); against
     * CheemsFroger's set (1.5x Netherite's protection) about 4.8, against Kannodi's (2.25x) about 3.2.
     */
    public static final double ATTACK_DAMAGE = 20;
    public static final double MOVEMENT_SPEED = .3, FOLLOW_RANGE = 90, KNOCKBACK_RESISTANCE = 1;
    /** Players farther than this do not count for the fight (abilities, combat reset). */
    public static final double ARENA_RANGE = 90;
    /** With no player in ARENA_RANGE for this long, the fight resets (abilities stop, summons go). */
    public static final int RESET_TICKS = 10 * 20;
    /**
     * Escaping the arena: a fighter who has been inside it and stays outside for ESCAPE_GRACE_TICKS (farther than the
     * radius from its centre on the flat, or more than ESCAPE_BELOW under it) gets a shadow of Darkgo behind them. It
     * winds up (SHADOW_WINDUP_TICKS) and punches them (SHADOW_DAMAGE, never the last heart) on a flight back to the
     * ground near the centre (SHADOW_LAND_SPREAD around it), with no fall damage. The arena is the monument's platform
     * (ARENA_MONUMENT_RADIUS) when he fights there; anywhere else, ARENA_RADIUS around where he first stood. Beyond
     * ESCAPE_GIVE_UP from the centre (a teleport away), nothing follows them.
     */
    public static final double ARENA_RADIUS = 48, ARENA_MONUMENT_RADIUS = 72, ESCAPE_BELOW = 14, ESCAPE_GIVE_UP = 220,
            SHADOW_LAND_SPREAD = 9;
    /** Blocks per tick away from the centre that count as running off. */
    public static final double ESCAPE_MOVE = .05;
    public static final int ESCAPE_GRACE_TICKS = 30, SHADOW_WINDUP_TICKS = 12, SHADOW_FADE_TICKS = 14, ESCAPE_COOLDOWN_TICKS = 60;
    public static final float SHADOW_DAMAGE = 6;
    /** Flight back: about this many blocks per tick, between these limits (ticks), and how high the arc goes. */
    public static final double SHADOW_FLIGHT_SPEED = 2.4, SHADOW_ARC = .3, SHADOW_ARC_MAX = 28;
    public static final int SHADOW_FLIGHT_MIN = 18, SHADOW_FLIGHT_MAX = 55;

    // ---------------------------------------------------------------- abilities: when
    /**
     * With a player target within LEGION_TRIGGER_RANGE, the first ability comes this long into the fight and the next
     * one this long after each ends (melee in between). He picks one at random among those off cooldown, never the
     * same one twice in a row; in phase 1 the Legión goes first whenever it is ready.
     */
    public static final int ABILITY_FIRST_DELAY = 5 * 20, ABILITY_INTERVAL = 4 * 20;
    /**
     * He gets worked up as he loses health in phase 1 (Darkgo.agitation(): 0 at full health, 1 at the phase 2 threshold
     * and below): the waits between decisions shrink linearly, down to these shares when fully agitated. ABILITY: the
     * wait before the next ability (4 s -> 1.2 s). PAUSE: his stops while walking, and the waits before another combo
     * (after a combo, after an ability).
     */
    public static final float AGITATED_ABILITY_SHARE = .3F, AGITATED_PAUSE_SHARE = .4F;

    // ---------------------------------------------------------------- phase 1: Legión del Offline
    /** Cooldown from the end of one cast. */
    public static final int LEGION_COOLDOWN = 25 * 20;
    /** Only cast with a target this close (horizontal blocks). */
    public static final double LEGION_TRIGGER_RANGE = 24;
    /** Ascension: height above the ground, and how long the rise takes. */
    public static final double LEGION_HEIGHT = 5;
    public static final int LEGION_ASCEND_TICKS = 20;
    /** Channel time (the shield is up and the cracks open), after the ascension. */
    public static final int LEGION_CHANNEL_TICKS = 30 * 20;
    /**
     * Summons: never more than MAX alive at once (counting those left from earlier casts: they stay until killed or the
     * fight ends); a new wave starts when REFILL or fewer remain, back up to MAX.
     */
    public static final int LEGION_MAX_ALIVE = 30, LEGION_REFILL_AT = 15;
    /**
     * Shield not broken by the end of the channel: RAIN_TICKS of lightning with no warning. Every RAIN_INTERVAL ticks
     * 1 to RAIN_MAX_PER_STRIKE bolts, at random on the arena floor or (RAIN_AIMED_SHARE) within RAIN_AIM_SPREAD of a
     * player. Each hits a 3x3 square for RAIN_DAMAGE (the Tormenta's bolts: STORM_DAMAGE). The shield can still be broken.
     */
    public static final int RAIN_TICKS = 8 * 20, RAIN_INTERVAL = 2, RAIN_MAX_PER_STRIKE = 2;
    public static final float RAIN_DAMAGE = 16, RAIN_AIMED_SHARE = .4F;
    public static final double RAIN_AIM_SPREAD = 3;
    /** One crack opens every this many ticks during a wave; each mob climbs out this long after its crack opens. */
    public static final int LEGION_CRACK_INTERVAL = 2, LEGION_CRACK_TICKS = 16;
    /** Cracks open on the arena floor between these distances from where Darkgo rose. */
    public static final double LEGION_MIN_RADIUS = 5, LEGION_MAX_RADIUS = 23;
    /** Share of skeletons among the summons (the rest are zombies). */
    public static final float LEGION_SKELETON_SHARE = .35F;
    /** White channel shield: its own resistance, only player arrows hurt it (the arrow's damage, before armor). */
    public static final float SHIELD_HEALTH = 40;
    /** Shield broken: Darkgo falls and is vulnerable (no attacks, no abilities, -20 % armor and toughness). */
    public static final int VULNERABLE_TICKS = 5 * 20 + WEAKENED_EXTRA_TICKS;
    public static final double VULNERABLE_DEFENSE_REDUCTION = .2;
    /** Channel completed: Darkgo floats back down at this speed (blocks/tick). */
    public static final double DESCEND_SPEED = .2;

    // ---------------------------------------------------------------- every phase: Duelo de Teclas
    /** Cooldown from the end of one duel. */
    public static final int DUEL_COOLDOWN = 15 * 20;
    /** The duel picks a random player (survival/adventure, alive) this close to Darkgo. */
    public static final double DUEL_RANGE = 24;
    /** Wind-up before the dash (whole body coils), then the dash: blocks per tick, and the most ticks before he blinks. */
    public static final int DUEL_WINDUP_TICKS = 12, DUEL_DASH_MAX_TICKS = 10;
    public static final double DUEL_DASH_SPEED = 2.2;
    /** Where he stands while the player types, and how close each blow is thrown from. */
    public static final double DUEL_STAND_DISTANCE = 1, DUEL_STRIKE_DISTANCE = 1.4;
    /** Words to type, the time for all of them, and the extra time the server waits for the last answer (latency). */
    public static final int DUEL_WORDS = 4, DUEL_TYPE_TICKS = 4 * 20, DUEL_GRACE_TICKS = 10;
    /**
     * Exchange: one blow per word, each a single strike from the model (never a combo). A blow lands at the end of its
     * animation, holds DUEL_BLOW_HOLD_TICKS and lasts at least DUEL_STRIKE_TICKS; a pause after the last.
     */
    public static final int DUEL_STRIKE_TICKS = 8, DUEL_BLOW_HOLD_TICKS = 5, DUEL_RECOVER_TICKS = 12;
    /**
     * The slow punch (darkgo_slow_punch, 4.6 s) while the player types: its first DUEL_SLOW_HOLD seconds (fist drawn back,
     * then creeping in) are stretched over DUEL_TYPE_TICKS, and it holds there through the grace. If time runs out, the
     * rest plays DUEL_SLOW_FAST_RATE times faster and lands at DUEL_SLOW_IMPACT seconds (the fist reaches its end).
     */
    public static final float DUEL_SLOW_HOLD = 3.9F, DUEL_SLOW_IMPACT = 4.3F, DUEL_SLOW_FAST_RATE = 3;
    /** Damage of a blow that is not blocked (before armor; difficulty scales it like any mob hit); the last is a finisher. */
    public static final float DUEL_HIT_DAMAGE = 9, DUEL_FINISHER_DAMAGE = 14;
    public static final double DUEL_FINISHER_KNOCKBACK = 1.6;
    /** Words: lowercase a-z only (any keyboard layout types them), 2-5 letters so four fit in four seconds. */
    public static final java.util.List<String> DUEL_WORD_POOL = java.util.List.of(
            "lag", "ping", "ban", "kick", "spam", "bot", "noob", "afk", "host", "mute", "raid", "mod", "rol", "chat",
            "link", "wifi", "crash", "admin", "reset", "boss", "warn", "nerf", "buff", "loot", "pvp", "gg", "ez", "troll");

    // ---------------------------------------------------------------- normal fight: wandering and the close-range combo
    /**
     * Between abilities he just walks around on his own (darkgo_aura_walk_left/right at random), not watching anybody:
     * to a random spot up to WANDER_RANGE blocks away at WANDER_SPEED (times his movement speed), then he stops and looks
     * around for WANDER_PAUSE_MIN..MAX ticks.
     */
    public static final int WANDER_RANGE = 10, WANDER_PAUSE_MIN = 15, WANDER_PAUSE_MAX = 40, WANDER_MAX_TICKS = 200;
    /** When an action ends he walks straight ahead (where he is facing) this far, without stopping to think first. */
    public static final int WANDER_AHEAD = 8;
    public static final double WANDER_SPEED = .55;
    /**
     * A player (survival/adventure) within COMBO_TRIGGER blocks: he dashes in (COMBO_DASH_SPEED blocks per tick, up to
     * COMBO_DASH_MAX ticks) to COMBO_STAND blocks and throws one of the model's combos (combo_dbz, combo_ground,
     * combo_breaker, combo_air, finisher) at random. Each blow lands when the animation's limbs strike (DarkgoAnim.hitTicks)
     * if the target is within COMBO_REACH: COMBO_HIT_DAMAGE, the last one COMBO_LAST_DAMAGE with knockback. A raised
     * shield blocks them like any mob hit. Then he stands CALM_TICKS (no dodge, no shield) and walks on; no other combo
     * for COMBO_COOLDOWN more ticks.
     */
    public static final double COMBO_TRIGGER = 3, COMBO_STAND = 1, COMBO_REACH = 3.2, COMBO_DASH_SPEED = 1.2, COMBO_KNOCKBACK = 1.2;
    public static final int COMBO_DASH_MAX = 8, COMBO_END_HOLD = 4, CALM_TICKS = 14, COMBO_COOLDOWN = 30;
    /** Only while he dashes at somebody (duel, combo) does that player's camera turn to him, for this long. */
    /** Rooted for the duel (speed x0), vanilla narrows the view (FOV) a lot; this share of that zoom is taken away. */
    public static final float DUEL_ROOT_ZOOM_CUT = .7F;
    public static final int DASH_FOCUS_TICKS = 10;
    /** No combo this long after any ability ends. */
    public static final int COMBO_AFTER_ABILITY = 40;
    public static final float COMBO_HIT_DAMAGE = 7, COMBO_LAST_DAMAGE = 11;

    // ---------------------------------------------------------------- coming down from the sky (Legión, Tormenta, elytra)
    /** He falls faster and faster (from DESCEND_SPEED, up to FALL_MAX_SPEED blocks per tick) and lands like a superhero. */
    public static final double FALL_ACCELERATION = .12, FALL_MAX_SPEED = 1.6;
    /** Superhero landing: one knee and a fist on the ground, then up. */
    public static final int LANDING_TICKS = 14;

    // ---------------------------------------------------------------- never trapped
    /**
     * Every TRAP_CHECK_TICKS while walking around he checks he can still go somewhere: a path to his target or to one of
     * TRAP_TRIES random walkable spots at least TRAP_MIN_DISTANCE away (within TRAP_RADIUS). Trapped twice in a row:
     * open sky above, he jumps and places stone under his feet (PILLAR_JUMP up, at most PILLAR_MAX blocks) until he can
     * walk away; a roof over him (or still trapped), RAGE: he roars for RAGE_TICKS and explodes, breaking every block within
     * RAGE_RADIUS except unbreakable ones (no drops) and hurting everybody close (RAGE_DAMAGE at the centre).
     */
    public static final int TRAP_CHECK_TICKS = 30, TRAP_TRIES = 8, TRAP_RADIUS = 12, PILLAR_MAX = 24, RAGE_TICKS = 30;
    public static final double TRAP_MIN_DISTANCE = 4, PILLAR_JUMP = .45, PILLAR_LEAP_SPEED = .55, RAGE_RADIUS = 5;
    public static final float RAGE_DAMAGE = 24;

    // ---------------------------------------------------------------- elytra flight to a target too far away
    /** Target farther than this (horizontal blocks): he flies over instead of walking. */
    public static final double FLY_TRIGGER = 16;
    /** Take-off: blocks per tick up, for this long. Glide: height over the target, blocks per tick, give up after. */
    public static final double FLY_RISE_SPEED = .55, FLY_HEIGHT = 6, FLY_SPEED = 1.1;
    public static final int FLY_UP_TICKS = 14, FLY_MAX_TICKS = 200;
    /** The dive starts this far (horizontal) from the landing spot and lasts this long; then the superhero landing. */
    public static final double FLY_DIVE_DISTANCE = 6, FLY_LAND_OFFSET = 3;
    public static final int FLY_DIVE_TICKS = 6;
    /** Client: ticks a new animation takes to fade in over the previous pose. */
    public static final float ANIM_BLEND_TICKS = 3;

    // ---------------------------------------------------------------- every phase: Tajo Fantasma (sword dash)
    public static final int SLASH_COOLDOWN = 8 * 20;
    /** Targets a random player this close. */
    public static final double SLASH_RANGE = 20;
    /** Draws the sword (it appears in his hand this many ticks in), then aims: the red strip on the ground is the warning. */
    public static final int SLASH_DRAW_TICKS = 14, SLASH_DRAW_ITEM_TICK = 7, SLASH_AIM_TICKS = 26;
    /** The cut: length of the dash, how far from its line it hits, speed (blocks/tick), damage, pause after. */
    public static final double SLASH_LENGTH = 15, SLASH_HIT_RADIUS = 1.4, SLASH_SPEED = 3;
    public static final float SLASH_DAMAGE = 16;
    /** At the end of the dash, the big cut: a half circle of this radius in front of him (warned on the ground too). */
    public static final double SLASH_ARC_RADIUS = 5.5;
    public static final int SLASH_RECOVER_TICKS = 18;

    // ---------------------------------------------------------------- every phase: Caída del Servidor (leap + spikes)
    public static final int LEAP_COOLDOWN = 10 * 20;
    /** Lands next to a random player this close (within LAND_OFFSET of them); the red circle is the warning. */
    public static final double LEAP_RANGE = 24, LEAP_LAND_OFFSET = 2.5, LEAP_HEIGHT = 9;
    public static final int LEAP_CROUCH_TICKS = 16, LEAP_AIR_TICKS = 22, LEAP_LAND_TICKS = 30;
    /** The sword comes out this many ticks into the crouch; after landing it stays stuck in the ground until this many ticks before the end. */
    public static final int LEAP_SWORD_TICK = 4, LEAP_PULL_BEFORE_END = 6;
    /** The sword is stuck this far in front of him; the spikes spread from it. */
    public static final double LEAP_SWORD_REACH = .95;
    /** The landing blow. */
    public static final double LEAP_IMPACT_RADIUS = 3.5;
    public static final float LEAP_DAMAGE = 14;
    /** Spikes: rings around the landing, each this much wider and this many ticks later; each cracks the ground first. */
    public static final int SPIKE_RINGS = 4, SPIKE_RING_DELAY = 4, SPIKE_WARMUP = 8;
    public static final double SPIKE_FIRST_RADIUS = 2.5, SPIKE_RING_STEP = 2.2, SPIKE_SPACING = 1.5, SPIKE_HIT_RADIUS = .6, SPIKE_HEIGHT = 1.8;
    public static final float SPIKE_DAMAGE = 8;

    // ---------------------------------------------------------------- every phase: Tormenta del Servidor (lightning)
    public static final int STORM_COOLDOWN = 18 * 20;
    /** Rises like the Legión (no shield), then waves of bolts with a warning on the ground first. */
    public static final double STORM_HEIGHT = 6, STORM_RADIUS = 20;
    public static final int STORM_RISE_TICKS = 20, STORM_WAVES = 5, STORM_WAVE_INTERVAL = 24, STORM_WARNING_TICKS = 22;
    /** Each bolt hits a square of blocks around its mark (1.5 = 3x3 blocks), snapped to the block grid. */
    public static final double STORM_BOLT_HALF = 1.5;
    public static final float STORM_DAMAGE = 10;
    /** Patterns: scattered bolts, the ring's spacing, the cross arms' spacing, the grid's spacing. */
    public static final int STORM_SCATTER = 14;
    public static final double STORM_RING_SPACING = 2.6, STORM_CROSS_SPACING = 2.4, STORM_GRID_SPACING = 6;

    // ---------------------------------------------------------------- defense against melee
    /** Chance that a melee hit misses: he dodges aside or pulls out a shield and blocks (half and half). */
    public static final float DEFENSE_CHANCE = .7F;
    public static final int DODGE_TICKS = 8, SHIELD_TICKS = 16;
    public static final double DODGE_DISTANCE = 2.6;

    // ================================================================ PHASE 2 (67 % of his health and below): berserker + duelist
    /** Phase 2 stats (transient modifiers over the base attributes; his health does not change). */
    public static final double P2_ATTACK_DAMAGE = 24, P2_MOVEMENT_SPEED = .36;
    /**
     * Transition into phase 2: he lands if he is in the air, kneels with a hand on the ground while red and black cracks
     * open (TRANSITION_KNEEL_TICKS), then roars (phase2_roar: the roar comes TRANSITION_ROAR_AT ticks into it, with a wave
     * that throws back everybody within TRANSITION_PUSH_RADIUS) and stands up. Untouchable all along.
     */
    public static final int TRANSITION_TICKS = 90, TRANSITION_KNEEL_TICKS = 30, TRANSITION_ROAR_AT = 20, TRANSITION_MAX_FALL_TICKS = 60;
    public static final double TRANSITION_PUSH_RADIUS = 9, TRANSITION_PUSH = 1.8;
    /**
     * The phase 2 round: he picks a player and hunts him for at most P2_HUNT_TICKS. One sequence of blows (landed or not)
     * ends the hunt at once; so does the time running out. Then one ability, and a new hunt. No Legión.
     */
    public static final int P2_HUNT_TICKS = 5 * 20;
    /** Only if the ability clock was never started (a boss loaded already in phase 2). */
    public static final int P2_ABILITY_FIRST_DELAY = 4 * 20;
    public static final int P2_DUEL_COOLDOWN = 14 * 20, P2_SLASH_COOLDOWN = 7 * 20, P2_LEAP_COOLDOWN = 9 * 20, P2_STORM_COOLDOWN = 16 * 20,
            BREAK_COOLDOWN = 20 * 20;
    /** Only half of the melee hits miss in phase 2 (half dodge, half shield). */
    public static final float P2_DEFENSE_CHANCE = .5F;

    // ---------------------------------------------------------------- phase 2: the chase and the blows
    /**
     * He runs (darkgo_run) after the player he picked, no dash: with P2_MOVEMENT_SPEED .36 and P2_RUN_SPEED 1 he goes as
     * fast as a sprinting player (a mob's ground speed grows with the square of its speed, a player's sprint is .13), so
     * a player who keeps running is not caught. Within P2_ENGAGE he throws a sequence; after it he recovers
     * P2_RECOVER_TICKS (he can dodge then).
     */
    public static final double P2_ENGAGE = 3, P2_RUN_SPEED = 1;
    public static final int P2_RECOVER_TICKS = 8, P2_RETARGET_TICKS = 10;
    /** Every blow of a phase 2 sequence, and the last one (which also throws back). */
    public static final float P2_BLOW_DAMAGE = 9, P2_LAST_DAMAGE = 14;
    /** A dodge in phase 2 is followed straight away by a counter: no wait before the next sequence. */
    public static final boolean P2_COUNTER_AFTER_DODGE = true;

    // ---------------------------------------------------------------- phase 2: Duelo de Teclas — Sobrecarga
    public static final int P2_DUEL_WORDS = 5, P2_DUEL_TYPE_TICKS = 70;
    public static final float P2_DUEL_HIT_DAMAGE = 11, P2_DUEL_FINISHER_DAMAGE = 17;

    // ---------------------------------------------------------------- phase 2: Tajo Fantasma — Danza de las Sombras
    /**
     * Sword in both hands, point down (shadow_stance) for DANCE_STANCE_TICKS while four shadows appear around him in a
     * cross (north, south, east, west), each with its Tajo Fantasma warned outwards (strip and half circle). When his
     * shadow_slash lands (DANCE_SLASH_IMPACT ticks in) all four dash out at the phase 1 speed, DANCE_DASH_LENGTH long: a
     * very wide strip, DANCE_HIT_RADIUS to each side, so only the corners between the arms of the cross are safe; where
     * each stops, a half circle of DANCE_ARC_RADIUS. DANCE_DAMAGE, once per target for the whole dance. Then the shadows stay SHADOW_TICKS where
     * they stopped, shooting dark arrows (SHADOW_ARROW_DAMAGE, Wither for SHADOW_WITHER_TICKS) at the players, one every
     * SHADOW_SHOT_INTERVAL each, and fall apart.
     */
    public static final int DANCE_STANCE_TICKS = 26, DANCE_SLASH_TICKS = 18, DANCE_SLASH_IMPACT = 9, DANCE_RECOVER_TICKS = 10;
    public static final double DANCE_DASH_LENGTH = 16, DANCE_HIT_RADIUS = 3.5, DANCE_ARC_RADIUS = 8;
    public static final double SHADOW_DISTANCE = 2.5, SHADOW_RANGE = 24;
    public static final float DANCE_DAMAGE = 16;
    public static final int SHADOW_TICKS = 3 * 20, SHADOW_SHOT_INTERVAL = 20, SHADOW_WITHER_TICKS = 2 * 20;
    public static final float SHADOW_ARROW_DAMAGE = 6;
    public static final float SHADOW_ARROW_SPEED = 1.8F;

    // ---------------------------------------------------------------- phase 2: Caída del Servidor — Colapso
    /** Same leap; then 6 rings of energy out to 12 blocks. sword_slam plays so that it lands with him. */
    public static final double P2_LEAP_IMPACT_RADIUS = 4, P2_SPIKE_REACH = 12;
    public static final float P2_LEAP_DAMAGE = 18;
    public static final int P2_SPIKE_RINGS = 6, SWORD_SLAM_IMPACT = 14;

    // ---------------------------------------------------------------- phase 2: Tormenta del Servidor — Apagón
    /** Higher, six waves (the five patterns in random order, then a concentration in the centre), shorter warnings. */
    public static final double P2_STORM_HEIGHT = 8, STORM_CENTER_RADIUS = 7, STORM_CENTER_SPACING = 3;
    public static final int P2_STORM_WAVES = 6, P2_STORM_WARNING_TICKS = 18, P2_STORM_WAVE_INTERVAL = 22;
    public static final float P2_STORM_DAMAGE = 12, P2_STORM_LAST_DAMAGE = 16;

    // ---------------------------------------------------------------- phase 2: Tajo de la Realidad (the one-shot)
    /**
     * He rises RIFT_HEIGHT into the sky (RIFT_RISE_TICKS) and four shadow guards appear on the ground in a cross around
     * him, RIFT_GUARD_DISTANCE away: real, invisible bodies (a hidden husk under the shadow) with RIFT_GUARD_HEALTH, so
     * any hit counts, arrows too. Behind him reality tears open for RIFT_CHANNEL_TICKS while a giant sword pushes out.
     * Each guard sends a ring of dark electricity along the ground every RIFT_WAVE_INTERVAL (staggered): it spreads
     * RIFT_WAVE_SPEED blocks a tick out to RIFT_WAVE_REACH and hurts RIFT_WAVE_DAMAGE whoever is on the ground when it
     * passes (jump it). A guard killed leaves a dome of RIFT_DOME_RADIUS. Then the sword comes out in one cut: every
     * player within RIFT_RANGE not under a dome takes RIFT_DAMAGE (a one-shot; only a totem saves), and every player's
     * view freezes and shatters like glass. He hangs there RIFT_AFTER_TICKS and comes down.
     */
    public static final int RIFT_COOLDOWN = 40 * 20, RIFT_FIRST_DELAY = 30 * 20;
    /**
     * Until the players kill all four guards he keeps coming back to the Tajo de la Realidad, but never twice in a row:
     * at least this many other abilities in between (and its cooldown). Once broken, he never casts it again.
     */
    public static final int RIFT_ABILITIES_BETWEEN = 3;
    public static final int RIFT_RISE_TICKS = 30, RIFT_CHANNEL_TICKS = 10 * 20, RIFT_AFTER_TICKS = 25;
    public static final double RIFT_HEIGHT = 12, RIFT_GUARD_DISTANCE = 20, RIFT_DOME_RADIUS = 4, RIFT_RANGE = 90;
    public static final float RIFT_GUARD_HEALTH = 30, RIFT_DAMAGE = 1000;
    /**
     * The cut: the arm sweeps the sword across in RIFT_SWING_TICKS (fast: PUM); every view freezes
     * RIFT_FREEZE_DELAY_TICKS after the cut starts (the frozen picture already shows the red streak) and then shatters.
     * Who the cut reaches is decided at the cut, but the blow lands RIFT_KILL_DELAY_TICKS after it: right after their
     * glass breaks (DarkgoShatterClient.BREAK = 1.95 s, plus the packet), so the death screen comes after it.
     */
    public static final int RIFT_SWING_TICKS = 3, RIFT_FREEZE_DELAY_TICKS = 6, RIFT_KILL_DELAY_TICKS = RIFT_FREEZE_DELAY_TICKS + 42;
    public static final int RIFT_WAVE_INTERVAL = 40, RIFT_WAVE_FIRST = 20;
    public static final double RIFT_WAVE_SPEED = .45, RIFT_WAVE_REACH = 22, RIFT_WAVE_WIDTH = .7;
    public static final float RIFT_WAVE_DAMAGE = 6;
    /**
     * All the guards killed: the portal collapses, there is no cut, and he falls to the ground drained: RIFT_STUN_TICKS
     * from the moment he lands he does nothing at all (no defense either), his armor and toughness drop by
     * VULNERABLE_DEFENSE_REDUCTION and he takes RIFT_STUN_DAMAGE_TAKEN times the damage.
     */
    public static final int RIFT_STUN_TICKS = 7 * 20 + WEAKENED_EXTRA_TICKS;
    public static final float RIFT_STUN_DAMAGE_TAKEN = 1.5F;

    // ---------------------------------------------------------------- phase 2: Ruptura del Offline
    /**
     * offline_break: an arm up, charging (red and black cracks open where the columns will rise: rings around him and one
     * under each player), then the fist into the ground BREAK_IMPACT ticks in: dark columns burst (BREAK_COLUMN_DAMAGE in
     * BREAK_COLUMN_RADIUS). BREAK_BLINK_DELAY later he appears next to his target and brings the sword down (sword_slam,
     * landing SWORD_SLAM_IMPACT ticks in): BREAK_SLAM_DAMAGE within BREAK_SLAM_RADIUS in front of him.
     */
    public static final int BREAK_IMPACT = 42, BREAK_BLINK_DELAY = 6, BREAK_RECOVER_TICKS = 12, BREAK_COLUMN_TICKS = 14;
    public static final double BREAK_RING_RADIUS = 3.5, BREAK_RING_STEP = 3.5, BREAK_COLUMN_SPACING = 3.2, BREAK_COLUMN_RADIUS = 1.3,
            BREAK_SLAM_RADIUS = 2.6, BREAK_SLAM_REACH = 1.4, BREAK_RANGE = 24;
    public static final int BREAK_RINGS = 3;
    public static final float BREAK_COLUMN_DAMAGE = 16, BREAK_SLAM_DAMAGE = 20;

    // ================================================================ EL CUBO (the way into phase 3)
    /**
     * He rises CUBE_HEIGHT over the arena floor (CUBE_RISE_TICKS) and charges CUBE_CHARGE_TICKS; the cube grows MIN to
     * MAX faster and faster (CUBE_GROWTH > 1): small for a long time, huge right before it blows.
     */
    public static final float CUBE_GROWTH = 1.8F;
    public static final double CUBE_HEIGHT = 26, CUBE_RANGE = 64, CUBE_KILL_RANGE = 80;
    public static final int CUBE_RISE_TICKS = 40, CUBE_CHARGE_TICKS = 75 * 20;
    public static final float CUBE_MIN_SIZE = 1, CUBE_MAX_SIZE = 40;
    /**
     * Rounds: CUBE_ATTACKS_PER_WINDOW attacks CUBE_ATTACK_INTERVAL apart, then one core opens for CUBE_WINDOW_TICKS.
     * A core takes CUBE_CORE_HITS arrow hits (+1 per extra player, up to CUBE_CORE_HITS_MAX); an arrow counts within
     * CUBE_CORE_RADIUS of it. Perfect play: about 54 s for the four; the charge is 75 s.
     */
    public static final int CUBE_FIRST_ATTACK = 40, CUBE_ATTACK_INTERVAL = 50, CUBE_ATTACKS_PER_WINDOW = 3, CUBE_WINDOW_TICKS = 120,
            CUBE_CORE_HITS = 3, CUBE_CORE_HITS_MAX = 6;
    public static final double CUBE_CORE_RADIUS = 1.8;
    /** Orbs: CUBE_ORBS at once, landing in CUBE_ORB_TICKS (+3 each), radius and damage. */
    public static final int CUBE_ORBS = 6, CUBE_ORB_TICKS = 30;
    public static final double CUBE_ORB_RADIUS = 3;
    public static final float CUBE_ORB_DAMAGE = 10;
    /** Beams: a warned strip from under the cube through the player, then it fires. */
    public static final int CUBE_BEAM_WARN = 22, CUBE_BEAM_TICKS = 10;
    public static final double CUBE_BEAM_WIDTH = 1.6, CUBE_BEAM_LENGTH = 34;
    public static final float CUBE_BEAM_DAMAGE = 14;
    /** Shockwaves: two rings from under him, CUBE_WAVE_GAP apart; jump them. */
    public static final int CUBE_WAVE_GAP = 16;
    public static final double CUBE_WAVE_SPEED = .5, CUBE_WAVE_REACH = 30, CUBE_WAVE_WIDTH = .8;
    public static final float CUBE_WAVE_DAMAGE = 8;
    /** All four broken: he holds it with both hands from CUBE_BOTH_HANDS_AT; it blows up at CUBE_LOST_TICKS. */
    public static final int CUBE_LOST_TICKS = 70, CUBE_BOTH_HANDS_AT = 15;
    /**
     * Too late: the full cube swells from CUBE_MAX_SIZE to CUBE_THROW_SIZE until CUBE_RELEASE_AT, when he lets go; it
     * hits the arena at CUBE_IMPACT_AT and goes off like a nuclear bomb. Its blast wave sweeps out to CUBE_KILL_RANGE in
     * CUBE_KILL_WAVE_TICKS, executing everyone who was within range at the impact as it reaches them. The cloud lasts
     * CUBE_NUKE_TICKS (client only); he comes back down from CUBE_THROW_TICKS.
     */
    public static final float CUBE_THROW_SIZE = 90;
    public static final int CUBE_RELEASE_AT = 30, CUBE_IMPACT_AT = 55, CUBE_KILL_WAVE_TICKS = 25, CUBE_NUKE_TICKS = 240, CUBE_THROW_TICKS = 160;

    // ================================================================ PHASE 2: Forcejeo (a struggle of strength, mashing space)
    /**
     * He rushes a random player within GRAPPLE_RANGE (windup and dash like the duel's), swings his right arm (caught at
     * GRAPPLE_CATCH_FIRST) and his left (caught at GRAPPLE_CATCH_SECOND); locked at GRAPPLE_CATCH_TICKS. Then the push:
     * the grip goes from 0 to +1 (the player wins) or -1 (he wins). Each space press adds GRAPPLE_PRESS, he takes
     * GRAPPLE_PULL every tick, GRAPPLE_PULL_GROWTH more each tick (about 7 presses a second wins at the deadline; 10, in
     * about 3 s). After GRAPPLE_MAX_TICKS whoever is ahead wins.
     */
    public static final int GRAPPLE_COOLDOWN = 18 * 20;
    public static final double GRAPPLE_RANGE = 24, GRAPPLE_STAND = 1.35, GRAPPLE_DASH_SPEED = 1.8;
    public static final int GRAPPLE_WINDUP_TICKS = DUEL_WINDUP_TICKS, GRAPPLE_DASH_MAX_TICKS = 16;
    public static final int GRAPPLE_CATCH_FIRST = 6, GRAPPLE_CATCH_SECOND = 13, GRAPPLE_CATCH_TICKS = 22;
    public static final int GRAPPLE_MAX_TICKS = 8 * 20;
    public static final float GRAPPLE_PRESS = .07F, GRAPPLE_PULL = .013F, GRAPPLE_PULL_GROWTH = .00008F;
    /** Presses counted per packet (the client sends one a tick): no more than a human can mash. */
    public static final int GRAPPLE_MAX_PRESSES = 3;
    /** Player won: he is off balance for GRAPPLE_OPEN_TICKS; the winner's first blow adds this and throws him back. */
    public static final int GRAPPLE_OPEN_TICKS = 60;
    public static final float GRAPPLE_WIN_BONUS_DAMAGE = 16;
    public static final double GRAPPLE_FLING_SPEED = 1.1, GRAPPLE_FLING_LIFT = .5;
    public static final int GRAPPLE_FLING_TICKS = 14, GRAPPLE_DOWN_TICKS = 18 + WEAKENED_EXTRA_TICKS;
    /** He won: he lets go and punches; the player flies back and crashes down. */
    public static final float GRAPPLE_LOSE_DAMAGE = 16;
    public static final double GRAPPLE_LOSE_KNOCKBACK = 2.4, GRAPPLE_LOSE_LIFT = .65;
    public static final int GRAPPLE_SMASH_RECOVER = 14;

    // =========================================================== PHASE 3: Desconexión total (after El Cubo)
    /** Range of phase 3's arena-wide moves (Pantalla azul, Lag, Apagado final). */
    public static final double P3_RANGE = 40;
    /**
     * Rollback: he raises a hand (CHECKPOINT_CAST ticks) and leaves a red copy of himself where he stands. Players must
     * land CHECKPOINT_HITS blows on it (arrows or melee, any damage) within CHECKPOINT_LIFE ticks: then he hangs, "Sin
     * respuesta", for HUNG_TICKS taking every hit whole. Otherwise he rolls back: back to the copy, with the health he had.
     */
    public static final int ROLLBACK_COOLDOWN = 26 * 20, CHECKPOINT_CAST = 16, CHECKPOINT_LIFE = 10 * 20, CHECKPOINT_HITS = 5, HUNG_TICKS = 6 * 20 + WEAKENED_EXTRA_TICKS;
    /** Lag: everyone in range is marked; LAG_DELAY ticks later each is snapped back to where they were LAG_BACK ticks before. */
    public static final int LAG_COOLDOWN = 18 * 20, LAG_CAST = 20, LAG_DELAY = 40, LAG_BACK = 40, LAG_FATIGUE = 100;
    /**
     * Copias corruptas: he and SPLIT_COPIES copies blink to a ring SPLIT_RADIUS around a player, hold the stance
     * SPLIT_GATHER ticks, dash in over SPLIT_DASH ticks and all throw the same combo; only his blows hurt (SPLIT_HIT each).
     * A copy breaks with one hit. Only the real one casts a shadow (and the aura goes quiet so they look alike).
     */
    public static final int SPLIT_COOLDOWN = 16 * 20, SPLIT_COPIES = 2, SPLIT_GATHER = 24, SPLIT_DASH = 8;
    public static final double SPLIT_RADIUS = 6, SPLIT_REACH = 3.2, SPLIT_RANGE = 20;
    public static final float SPLIT_HIT = 14;
    /**
     * Pantalla azul: he rises BSOD_LIFT, every screen in range goes blue, and safe 3x3 squares appear (one more than the
     * players, 2..4). After BSOD_TICKS whoever is outside them takes BSOD_DAMAGE.
     */
    public static final int BSOD_COOLDOWN = 24 * 20, BSOD_TICKS = 80;
    public static final double BSOD_LIFT = 4, SAFE_HALF = 1.5, SAFE_SPREAD = 13;
    public static final float BSOD_DAMAGE = 40;
    /**
     * Kick: he blinks to a player within KICK_RANGE and holds them up for KICK_HOLD ticks. KICK_HITS blows on him from
     * anyone set them free (he staggers KICK_STAGGER); otherwise he throws them up (KICK_LAUNCH) and the landing takes
     * KICK_DAMAGE, never their last heart.
     */
    public static final int KICK_COOLDOWN = 22 * 20, KICK_HOLD = 60, KICK_HITS = 3, KICK_STAGGER = 30;
    public static final double KICK_RANGE = 16, KICK_LAUNCH = 1.8;
    public static final float KICK_DAMAGE = 30;
    /**
     * Apagado final: at SHUTDOWN_AT of his health he stops everything for SHUTDOWN_TICKS, taking every hit whole. If
     * they finish him, he dies. If not: everyone in range is left with SHUTDOWN_LEFT of their health (never killed) and
     * he heals SHUTDOWN_HEAL of his. It comes back each time he falls under SHUTDOWN_AT again.
     */
    public static final float SHUTDOWN_AT = .1F, SHUTDOWN_LEFT = .1F, SHUTDOWN_HEAL = .1F;
    public static final int SHUTDOWN_TICKS = 15 * 20 + WEAKENED_EXTRA_TICKS;
    /** His death: he glitches apart for DEATH_TICKS before he is gone. */
    public static final int DEATH_TICKS = 60;

    /**
     * Phase 3's passive attacks (all through the fight, not only during his abilities): every PASSIVE_BOLT_EVERY a
     * warned bolt lands near each player (PASSIVE_BOLT_SPREAD around them, PASSIVE_BOLT_WARN of warning); every
     * PASSIVE_MOBS_EVERY Smart mobs rise spread evenly along a ring PASSIVE_RING blocks around the arena (where phase 3
     * began), 2 + one per player, never more than PASSIVE_MOBS_MAX of them alive. Paused during the Apagado final.
     */
    public static final int PASSIVE_BOLT_EVERY = 6 * 20, PASSIVE_BOLT_WARN = 24, PASSIVE_MOBS_EVERY = 25 * 20, PASSIVE_MOBS_MAX = 8;
    public static final double PASSIVE_BOLT_SPREAD = 3, PASSIVE_RING = 20;
    public static final float PASSIVE_BOLT_DAMAGE = 10;

    /**
     * La Fuerza: he raises a hand at a player (FORCE_RANGE). An invisible force sweeps their legs out (FORCE_TRIP_TICKS:
     * they fall on their back), drags them feet first along the ground up to him, turning them to face him
     * (FORCE_DRAG_TICKS), and lifts them to float FORCE_HOLD in front of him, FORCE_LIFT up (FORCE_RISE_TICKS; the three
     * make FORCE_PULL_TICKS), then clenches his fist: the player chokes (FORCE_CHOKE_DAMAGE every
     * second, never the last heart). A bar with a green zone and a moving line: space while the line is in the zone,
     * FORCE_HITS times; each time the zone is narrower and the line faster. FORCE_MISSES misses, or FORCE_MAX_TICKS, and
     * he slams them down (FORCE_SLAM_DAMAGE). Free: he staggers FORCE_BROKEN_TICKS, taking hits whole.
     */
    public static final int FORCE_TRIP_TICKS = 10, FORCE_DRAG_TICKS = 30, FORCE_RISE_TICKS = 20;
    public static final int FORCE_COOLDOWN = 26 * 20, FORCE_PULL_TICKS = FORCE_TRIP_TICKS + FORCE_DRAG_TICKS + FORCE_RISE_TICKS,
            FORCE_HITS = 6, FORCE_MISSES = 3,
            FORCE_MAX_TICKS = 20 * 20, FORCE_BROKEN_TICKS = 70 + WEAKENED_EXTRA_TICKS, FORCE_PRESS_GAP = 6;
    public static final double FORCE_RANGE = 18, FORCE_HOLD = 3.2, FORCE_LIFT = 1.6;
    public static final float FORCE_CHOKE_DAMAGE = 2, FORCE_MISS_DAMAGE = 4, FORCE_SLAM_DAMAGE = 22;
    /** Width of the green zone (fraction of the bar) and speed of the line (bar per tick) in round r (0-based). */
    public static double forceZone(int round) { return Math.max(.08, .30 - .04 * round); }
    public static double forceSpeed(int round) { return .025 + .008 * round; }
    /** Middle of the green zone in round r: the same on the server and the client. */
    public static double forceZoneCentre(int darkgo, int round) {
        long h = darkgo * 0x9E3779B97F4A7C15L ^ (round + 1) * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31; h *= 0x94D049BB133111EBL; h ^= h >>> 29;
        double half = forceZone(round) / 2, u = (h >>> 11) / (double) (1L << 53);
        return half + .05 + u * (1 - 2 * half - .1);
    }
    /** Stage of the Force's pull at this many ticks into it: 0 legs swept, 1 dragged, 2 lifted. */
    public static int forceStage(float ticks) { return ticks < FORCE_TRIP_TICKS ? 0 : ticks < FORCE_TRIP_TICKS + FORCE_DRAG_TICKS ? 1 : 2; }
    /** Progress 0..1 through the stage forceStage gives. */
    public static float forceStageProgress(float ticks) {
        return switch (forceStage(ticks)) {
            case 0 -> Math.max(0, ticks) / FORCE_TRIP_TICKS;
            case 1 -> (ticks - FORCE_TRIP_TICKS) / FORCE_DRAG_TICKS;
            default -> Math.min(1, (ticks - FORCE_TRIP_TICKS - FORCE_DRAG_TICKS) / FORCE_RISE_TICKS);
        };
    }
    /** Where the line is (0..1) this many ticks into a round: it sweeps back and forth. */
    public static double forceLine(int round, double ticks) {
        double t = ticks * forceSpeed(round) % 2;
        return t < 1 ? t : 2 - t;
    }
}

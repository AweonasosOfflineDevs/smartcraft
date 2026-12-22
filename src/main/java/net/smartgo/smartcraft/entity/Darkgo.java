package net.smartgo.smartcraft.entity;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Darkgo, the boss. Three phases by health (thirds of {@link DarkgoBalance#MAX_HEALTH}); for now only phase 1 has its
 * ability, Legión del Offline: Darkgo rises ~5 blocks, raises a white shield that only player arrows can hurt, and
 * channels for 7 s while Smart zombies and skeletons climb out of cracks in the arena floor (at most 20 alive, a new
 * wave when 7 or fewer remain). Breaking the shield stops everything, removes this cast's summons and drops him,
 * vulnerable (no attacks, -20 % armor) for 5 s; if the channel completes, the summons go and he floats back down.
 * In every phase he also fights the Duelo de Teclas: he coils, dashes at a random player and makes them type four
 * words in four seconds; then a fast exchange, one blow per word: a typed word is blocked, a missed one lands
 * (varied blows, the last a finisher).
 * Everything runs on the server; the client gets the state, the current blow and the shield fraction (synched data),
 * the boss bars, and the duel packets (words, end, blocks).
 */
public class Darkgo extends Monster {
    public enum State {
        IDLE, ASCEND, CHANNEL, VULNERABLE, DESCEND, WINDUP, DASH, GUARD, CLASH,
        SLASH_DRAW, SLASH_AIM, SLASH_DASH, SLASH_RECOVER, LEAP_CROUCH, LEAP_AIR, LEAP_LAND, STORM_RISE, STORM_CAST, STORM_FALL,
        DODGE, SHIELD, FLY_UP, FLY, FLY_LAND, COMBO_DASH, COMBO, CALM, PILLAR, RAGE, LANDING, RAIN,
        TRANSITION, DANCE_STANCE, DANCE_SLASH, DANCE_RECOVER, BREAK_CHARGE, BREAK_STRIKE,
        RIFT_RISE, RIFT_CHANNEL, RIFT_STRIKE, RIFT_FALL, RIFT_BROKEN,
        CUBE_RISE, CUBE_CHARGE, CUBE_LOST, CUBE_FALL, CUBE_THROW,
        GRAPPLE_WINDUP, GRAPPLE_DASH, GRAPPLE_CATCH, GRAPPLE_LOCK, GRAPPLE_OPEN, GRAPPLE_FLUNG, GRAPPLE_SMASH,
        CHECKPOINT, HUNG, LAG_CAST, SPLIT, BSOD, KICK_HOLD, KICK_STAGGER, SHUTDOWN, FORCE_PULL, FORCE_CHOKE, FORCE_BROKEN
    }
    /** LEGION only in phase 1; BREAK (Ruptura del Offline), RIFT (Tajo de la Realidad) and GRAPPLE (Forcejeo) only from phase 2. */
    public enum Ability { LEGION, DUEL, SLASH, LEAP, STORM, BREAK, RIFT, GRAPPLE, ROLLBACK, LAG, SPLIT, BSOD, KICK, FORCE }
    /** Phase 3's own (after El Cubo). */
    static boolean phaseThreeOnly(Ability a) { return a.ordinal() >= Ability.ROLLBACK.ordinal(); }
    private final int[] cooldowns = new int[Ability.values().length];
    private int nextAbility = -1;
    /** Phase 2's round: ticks left hunting the player he picked; then (or after one sequence) an ability is due. */
    private int huntTicks;
    private boolean abilityDue;
    /** The players killed all four guards once: no more Tajo de la Realidad. Other abilities since the last one. */
    private boolean riftBroken;
    private int sinceRift;
    private Ability lastAbility;
    final DarkgoAttacks attacks = new DarkgoAttacks(this);
    final DarkgoFlight flight = new DarkgoFlight(this);
    final DarkgoEscape escape = new DarkgoEscape(this);
    final DarkgoPhaseTwo p2 = new DarkgoPhaseTwo(this);
    final DarkgoCube cube = new DarkgoCube(this);
    final DarkgoGrapple grapple = new DarkgoGrapple(this);
    final DarkgoPhaseThree p3 = new DarkgoPhaseThree(this);
    final DarkgoArena arena = new DarkgoArena(this);
    /** Forcejeo: the player held (entity id, -1 none) and the grip (-1 he wins .. +1 the player wins), for the poses and the bar. */
    private static final EntityDataAccessor<Integer> GRAPPLE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GRIP = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.FLOAT);
    /** El Cubo is over (won or lost): phase 3 proper. */
    private boolean cubeDone;
    /** The blows of the current close-range sequence (phase 1: one combo; phase 2: combos and chained strikes). */
    private List<DarkgoAnim> comboSeq = List.of();
    private int comboStep, stepStart, lastSequence = -1;
    /** Transition: still falling to the ground before kneeling. */
    private boolean transitionLanded;
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    /** El Cubo: destroyed cores (bits 0-3), the exposed one (bits 4-6, 7 = none). */
    private static final EntityDataAccessor<Integer> CUBE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    private static final UUID P2_DAMAGE = UUID.fromString("3e9a51c7-2b84-4d0f-a6e3-71c5d8b20f4a");
    private static final UUID P2_SPEED = UUID.fromString("b14f6d02-9c3a-47e8-8d5b-0a2e6f93c7d1");
    /** Close-range combo: who it is on, which combo, the next blow to land; and the wait before he can start another. */
    private Player comboTarget;
    private DarkgoAnim combo;
    private int comboHit, comboCooldown;
    /** Synched value for the current step of an ability (storm wave, dodge side, blow of the duel exchange); -1 for none. */
    private static final EntityDataAccessor<Integer> MOVE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    /**
     * Synched Blockbench animation playing (see DarkgoAnim): (play counter << 5) | (ordinal + 1); 0 for none. The counter
     * makes the same animation played twice in a row start again on the client.
     */
    private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    private int animCounter;
    public static final UUID DUEL_ROOT = UUID.fromString("5b0e7d2a-93c4-4f1e-8a67-c2d14f9e0b38");
    private static int nextDuelSession;
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SHIELD = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.FLOAT);
    /**
     * Server ticks the current state has run (only reset by setState), sent when a player starts seeing him: without it a
     * client that joins mid-state (relog, coming into range) would start the state's clock at 0, so El Cubo would be
     * drawn tiny again while the charge goes on.
     */
    private static final EntityDataAccessor<Integer> STATE_AGE = SynchedEntityData.defineId(Darkgo.class, EntityDataSerializers.INT);
    /** Persistent-data keys on summoned mobs: the cast that summoned them. */
    public static final String SUMMON_CAST = "smartcraft_darkgo_cast";
    private static final UUID VULNERABLE_ARMOR = UUID.fromString("0d6f3c1e-58a2-4b7e-9c41-2e8d7a5b6f90");
    private static final UUID VULNERABLE_TOUGHNESS = UUID.fromString("7c2b9e44-1f3d-4a86-b5e0-93c6d1a2e7f5");
    static final DustParticleOptions WHITE = new DustParticleOptions(new Vector3f(1, 1, 1), 1.6F);
    static final DustParticleOptions DARK = new DustParticleOptions(new Vector3f(.25F, .05F, .3F), 1.4F);
    /** Running casts: cast id -> its Darkgo. A summon whose cast is not here is an orphan (see DarkgoSummonEvents). */
    static final Map<UUID, Darkgo> ACTIVE_CASTS = new HashMap<>();

    private final ServerBossEvent healthBar = new ServerBossEvent(Component.literal("Darkgo"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private final ServerBossEvent shieldBar = new ServerBossEvent(Component.literal("Escudo de canalización"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10);
    private int phase = 1, stateTicks, stateAge, noPlayerTicks;
    private double hoverY;
    private Vec3 anchor = Vec3.ZERO;
    private float shield;
    private UUID castId;
    /** This cast's summons (alive or not yet pruned), the cracks about to release one, and slots left in the wave. */
    private final Map<UUID, Mob> summons = new LinkedHashMap<>();
    private final List<Crack> cracks = new ArrayList<>();
    private int pendingWave;
    /** Arrows already counted against the shield (an arrow that "hits" twice is only counted once). */
    private final Set<UUID> countedArrows = new HashSet<>();
    /** Client: tickCount when the synched state last changed (for animations). */
    private int clientStateStart;

    /** Duel: target, words, which ones were typed right, blows. */
    private Player duelTarget;
    private int duelSession, duelAnswered, lastBlocked, lastHits;
    private String[] duelWords = new String[0];
    private boolean[] duelResults = new boolean[0];
    /** The exchange, blow by blow: its animation, the word it answers, the tick it starts at. */
    private DarkgoAnim[] duelMoves = new DarkgoAnim[0];
    private int[] duelOrder = new int[0], blowStart = new int[0];
    /** Time ran out with words left: the slow punch lands first. */
    private boolean duelTimedOut;
    private double strikeAngle;
    /** Client: tickCount when the synched blow last changed, and the afterimage trail ({x, y, z, bodyYaw}). */
    private int clientMoveStart;
    /** Client: when the current animation started; the one before it and how far it had played (for the crossfade). */
    private int clientAnimStart, clientAnimSwitch = -100;
    private DarkgoAnim lastAnim;
    private DarkgoAnim clientPrevAnim;
    private float clientPrevSeconds;
    /** Client: how far the current animation is (the renderer writes it every frame; frozen into the crossfade on a switch). */
    public float renderedSeconds;
    public final ArrayDeque<double[]> trail = new ArrayDeque<>();

    private record Crack(BlockPos pos, boolean skeleton, BlockState ground, int[] age) {}

    public Darkgo(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 1000;
        shieldBar.setVisible(false);
        // The sword and shield come out only for an attack: never dropped.
        setDropChance(EquipmentSlot.MAINHAND, 0); setDropChance(EquipmentSlot.OFFHAND, 0); setDropChance(EquipmentSlot.CHEST, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, DarkgoBalance.MAX_HEALTH)
                .add(Attributes.ARMOR, DarkgoBalance.ARMOR).add(Attributes.ARMOR_TOUGHNESS, DarkgoBalance.ARMOR_TOUGHNESS)
                .add(Attributes.ATTACK_DAMAGE, DarkgoBalance.ATTACK_DAMAGE).add(Attributes.MOVEMENT_SPEED, DarkgoBalance.MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE, DarkgoBalance.FOLLOW_RANGE).add(Attributes.KNOCKBACK_RESISTANCE, DarkgoBalance.KNOCKBACK_RESISTANCE);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STATE, State.IDLE.ordinal());
        entityData.define(SHIELD, 0F);
        entityData.define(STATE_AGE, 0);
        entityData.define(MOVE, -1);
        entityData.define(ANIM, 0);
        entityData.define(PHASE, 1);
        entityData.define(CUBE, 7 << 4);
        entityData.define(GRAPPLE, -1);
        entityData.define(GRIP, 0F);
    }

    // ================================================================ AI: normal combat, paused while an ability runs
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        // Phase 1: he walks around on his own (no chasing, no staring); too close gets a combo, too far an elytra flight.
        goalSelector.addGoal(2, new DarkgoAuraGoal(this));
        // Phase 2: he runs after the nearest player (the blows start from idleTick).
        goalSelector.addGoal(2, new DarkgoChaseGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
    /** No normal attacks or moving around while an ability runs or while vulnerable. */
    public boolean busy() { return state() != State.IDLE; }
    @Override public boolean doHurtTarget(Entity target) { return !busy() && super.doHurtTarget(target); }

    // ================================================================ state
    public State state() { return State.values()[Mth.clamp(entityData.get(STATE), 0, State.values().length - 1)]; }
    /** Restart the current state's clock (a new phase within it). */
    void resetStateTicks() { stateTicks = 0; }
    void setState(State state) {
        // The circling walk and its blows belong to the normal fight: an ability takes over the body.
        DarkgoAnim a = anim();
        boolean moving = a == DarkgoAnim.AURA_WALK_LEFT || a == DarkgoAnim.AURA_WALK_RIGHT || a == DarkgoAnim.RUN;
        if (state != State.IDLE && state != State.COMBO && a != null && (a.strike || a.combo || moving)) playAnim(null);
        // Back to the normal fight: whatever an ability played is over (the walk and the run are the goals' business).
        if (state == State.IDLE && a != null && !moving) playAnim(null);
        entityData.set(STATE, state.ordinal()); entityData.set(STATE_AGE, 0); stateTicks = 0; stateAge = 0;
    }
    /** Plays a Blockbench animation on every client (null: back to the procedural poses). */
    void playAnim(DarkgoAnim anim) { entityData.set(ANIM, anim == null ? 0 : (++animCounter & 0x3FFFFFF) << 5 | anim.ordinal() + 1); }
    public DarkgoAnim anim() { int v = entityData.get(ANIM) & 31; return v == 0 ? null : DarkgoAnim.values()[Mth.clamp(v - 1, 0, DarkgoAnim.values().length - 1)]; }
    /** Client: ticks since the current animation started. */
    public float animTime(float partial) { return tickCount - clientAnimStart + partial; }
    /** Client: the animation before the current one, how far it had played, and 0..1 of the fade into the current one. */
    public DarkgoAnim prevAnim() { return clientPrevAnim; }
    public float prevAnimSeconds() { return clientPrevSeconds; }
    public float animBlend(float partial) { return Mth.clamp((tickCount - clientAnimSwitch + partial) / DarkgoBalance.ANIM_BLEND_TICKS, 0, 1); }
    public int stateTicks() { return stateTicks; }
    void setMove(int value) { entityData.set(MOVE, value); }
    /** Synched move value as is (-1 none): the storm wave, the dodge side... */
    public int moveValue() { return entityData.get(MOVE); }
    /** 0..1: shield resistance left (synched for the renderer). */
    public float shieldFraction() { return entityData.get(SHIELD); }
    public boolean shieldUp() { State s = state(); return s == State.ASCEND || s == State.CHANNEL || s == State.RAIN; }
    /** 1, 2 or 3 (synched: the client draws the phase 2 aura). */
    public int phase() { return level().isClientSide ? entityData.get(PHASE) : phase; }
    /** Ticks since the state last changed, client side (animations). */
    public float stateTime(float partial) { return tickCount - clientStateStart + partial; }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key) || STATE_AGE.equals(key)) clientStateStart = tickCount - entityData.get(STATE_AGE);
        if (MOVE.equals(key)) clientMoveStart = tickCount;
        if (ANIM.equals(key)) {
            // The pose the previous animation (or none) had reached fades into the new one.
            clientPrevAnim = clientAnimSwitch == -100 ? null : lastAnim;
            clientPrevSeconds = renderedSeconds;
            clientAnimSwitch = clientAnimStart = tickCount;
            lastAnim = anim();
        }
    }
    /** Tests and commands: the cast's summons still tracked as alive. */
    public int aliveSummons() { pruneSummons(); return summons.size(); }
    public Collection<Mob> summons() { return Collections.unmodifiableCollection(summons.values()); }
    public UUID castId() { return castId; }
    /** The cast id, created and registered on first use so passive summons are never orphaned by the cast sweep. */
    public UUID ensureCastId() {
        if (castId == null) { castId = UUID.randomUUID(); ACTIVE_CASTS.put(castId, this); }
        return castId;
    }
    public float shield() { return shield; }
    /** Client: the blow being thrown (null if none) and ticks since it started. */
    public float moveTime(float partial) { return tickCount - clientMoveStart + partial; }
    public boolean dueling() { State s = state(); return s == State.WINDUP || s == State.DASH || s == State.GUARD || s == State.CLASH; }
    /** Tests: the duel in progress and the last exchange's outcome. */
    /** Elytra flight to a target too far away (the normal fight starts it; tests too). */
    public boolean startFlight(LivingEntity target) { return flight.start(target); }
    /** Wings spread (vanilla's fall-flying flag: the elytra layer opens them). */
    void setFlying(boolean on) { setSharedFlag(7, on); }
    public net.minecraft.world.phys.Vec3 flightLandAt() { return flight.landAt(); }
    /** Tests: no ability for this many ticks. */
    public void holdAbilities(int ticks) { nextAbility = ticks; }
    public int duelSession() { return duelSession; }
    public List<String> duelWords() { return List.of(duelWords); }
    public List<DarkgoAnim> duelMoves() { return List.of(duelMoves); }
    public Player duelTarget() { return duelTarget; }
    public int lastBlocked() { return lastBlocked; }
    public int lastHits() { return lastHits; }
    public int pendingSpikes() { return attacks.pendingSpikes(); }
    public int pendingBolts() { return attacks.pendingBolts(); }
    // ---------------------------------------------------------------- Forcejeo
    void grappleSync(int target, float grip) {
        if (entityData.get(GRAPPLE) != target) entityData.set(GRAPPLE, target);
        if (entityData.get(GRIP) != grip) entityData.set(GRIP, grip);
    }
    /** Entity id of the player he is grappling (-1 none). */
    public int grappleTarget() { return entityData.get(GRAPPLE); }
    /** -1 (he is winning) .. +1 (the player is winning). */
    public float grip() { return entityData.get(GRIP); }
    public boolean grappling() { return DarkgoGrapple.grappling(state()); }
    /** Client: the grip eased between ticks (the lean and the bar). */
    private float gripS, gripO;
    public float smoothGrip(float partial) { return Mth.lerp(partial, gripO, gripS); }
    /** Space presses from the grappled player's client. */
    public void grapplePress(ServerPlayer player, int count) { grapple.press(player, count); }
    /** Tests: starts the Forcejeo on this player; how the last one ended (1 player won, -1 he won); thrown and down. */
    public boolean startGrapple(Player target) { return phase >= 2 && grapple.start(target); }
    public int grappleResult() { return grapple.lastResult(); }
    public boolean grappleLanded() { return grapple.landed(); }
    // ---------------------------------------------------------------- La Fuerza (phase 3); it reuses the Forcejeo's synched target, the grip carries the round
    /** Entity id of the player he holds with the Force (-1 none), and the round of the bar (0..FORCE_HITS-1). */
    public int forceTarget() { State s = state(); return s == State.FORCE_PULL || s == State.FORCE_CHOKE ? grappleTarget() : -1; }
    public int forceRound() { return Math.round(grip()); }
    /** Tests: whether a shadow is bringing this player back into the arena right now. */
    public boolean arenaChasing(Player p) { return arena.chasing(p); }
    /** A space press from the held player's client: in the green zone or not. */
    public void forcePress(ServerPlayer player, int round, boolean hit) { p3.forcePress(player, round, hit); }
    /** Tests: the Force on this player now; how the last one ended (1 freed, -1 slammed). */
    public boolean startForce(Player target) { return p3.startForce(target); }
    public int forceResult() { return p3.forceResult(); }

    // ================================================================ ticking
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) serverTick();
        else {
            gripO = gripS; gripS += (grip() - gripS) * .45F;
            // Afterimages while he dashes and blinks around his target.
            State s = state();
            if (s == State.DASH || s == State.CLASH || s == State.SLASH_DASH || s == State.LEAP_AIR || s == State.DODGE || s == State.COMBO_DASH || s == State.BREAK_STRIKE
                    || s == State.GRAPPLE_DASH || s == State.GRAPPLE_FLUNG) {
                trail.addFirst(new double[]{getX(), getY(), getZ(), yBodyRot});
                while (trail.size() > 6) trail.removeLast();
            } else if (!trail.isEmpty()) trail.removeLast();
            // Phase 2 aura: black embers rising, now and then a red spark (client only, a few a tick).
            // The Forcejeo: the aura and its embers go quiet so the struggle reads clearly.
            if (phase() >= 2 && state() != State.GRAPPLE_CATCH && state() != State.GRAPPLE_LOCK && state() != State.SPLIT && state() != State.HUNG) {
                if (random.nextInt(2) == 0)
                    level().addParticle(DarkgoPhaseTwo.BLACK, getX() + random.nextGaussian() * .4, getY() + random.nextDouble() * getBbHeight(), getZ() + random.nextGaussian() * .4, 0, .08, 0);
                // El Cubo charging: energy drawn in from all around.
                if (state() == State.CUBE_CHARGE && random.nextInt(2) == 0) {
                    float cs = DarkgoCube.size(stateTime(0));
                    double cy = getY() + DarkgoCube.lift(getBbHeight(), cs), r = cs + 4 + random.nextDouble() * 6;
                    Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * .6, random.nextGaussian()).normalize();
                    level().addAlwaysVisibleParticle(random.nextBoolean() ? DarkgoPhaseTwo.RED : DarkgoPhaseTwo.BLACK, true,
                            getX() + dir.x * r, cy + dir.y * r, getZ() + dir.z * r, -dir.x * r * .08, -dir.y * r * .08, -dir.z * r * .08);
                }
                if (random.nextInt(7) == 0)
                    level().addParticle(DarkgoPhaseTwo.RED, getX() + random.nextGaussian() * .35, getY() + random.nextDouble() * getBbHeight(), getZ() + random.nextGaussian() * .35, 0, .02, 0);
            }
        }
    }
    private void serverTick() {
        updatePhase();
        healthBar.setProgress(getHealth() / getMaxHealth());
        if (playersNear()) noPlayerTicks = 0;
        else if (++noPlayerTicks >= DarkgoBalance.RESET_TICKS) { resetFight(); return; }
        stateTicks++; stateAge++;
        p2.shadowsTick(); // the shadows outlive the dance
        p2.cutTick();     // the Tajo de la Realidad lands after the glass breaks
        arena.tick();     // nobody runs from the arena: a shadow brings them back
        // Phase 3 (after El Cubo): the Lag's memory, the checkpoint's clock, the Apagado final.
        if (phase >= 3 && cubeDone) p3.tick();
        if (isRemoved() || !isAlive()) return;
        // Phase 2 keeps his ability clock running while he fights hand to hand.
        if (phase >= 2 && p2Clock(state())) tickAbilityClock();
        switch (state()) {
            case IDLE -> idleTick();
            case ASCEND -> ascendTick();
            case CHANNEL -> channelTick();
            case RAIN -> rainTick();
            case VULNERABLE -> vulnerableTick();
            case DESCEND -> descendTick();
            case WINDUP -> windupTick();
            case DASH -> dashTick();
            case GUARD -> guardTick();
            case CLASH -> clashTick();
            case SLASH_DRAW -> attacks.slashDrawTick();
            case SLASH_AIM -> attacks.slashAimTick();
            case SLASH_DASH -> attacks.slashDashTick();
            case SLASH_RECOVER -> attacks.slashRecoverTick();
            case LEAP_CROUCH -> attacks.leapCrouchTick();
            case LEAP_AIR -> attacks.leapAirTick();
            case LEAP_LAND -> attacks.leapLandTick();
            case STORM_RISE -> attacks.stormRiseTick();
            case STORM_CAST -> attacks.stormCastTick();
            case STORM_FALL -> attacks.stormFallTick();
            case DODGE -> attacks.dodgeTick();
            case SHIELD -> attacks.shieldTick();
            case FLY_UP -> flight.upTick();
            case FLY -> flight.flyTick();
            case FLY_LAND -> flight.landTick();
            case COMBO_DASH -> comboDashTick();
            case COMBO -> comboTick();
            case CALM -> { if (stateTicks >= (phase >= 2 ? DarkgoBalance.P2_RECOVER_TICKS : DarkgoBalance.CALM_TICKS)) setState(State.IDLE); }
            case TRANSITION -> transitionTick();
            case DANCE_STANCE -> p2.danceStanceTick();
            case DANCE_SLASH -> p2.danceSlashTick();
            case DANCE_RECOVER -> p2.danceRecoverTick();
            case BREAK_CHARGE -> p2.breakChargeTick();
            case BREAK_STRIKE -> p2.breakStrikeTick();
            case RIFT_RISE -> p2.riftRiseTick();
            case RIFT_CHANNEL -> p2.riftChannelTick();
            case RIFT_STRIKE -> p2.riftStrikeTick();
            case RIFT_FALL -> p2.riftFallTick();
            case RIFT_BROKEN -> p2.riftBrokenTick();
            case CUBE_RISE -> cube.riseTick();
            case CUBE_CHARGE -> cube.chargeTick();
            case CUBE_LOST -> cube.lostTick();
            case CUBE_FALL -> cube.fallTick();
            case CUBE_THROW -> cube.throwTick();
            case GRAPPLE_WINDUP -> grapple.windupTick();
            case GRAPPLE_DASH -> grapple.dashTick();
            case GRAPPLE_CATCH -> grapple.catchTick();
            case GRAPPLE_LOCK -> grapple.lockTick();
            case GRAPPLE_OPEN -> grapple.openTick();
            case GRAPPLE_FLUNG -> grapple.flungTick();
            case GRAPPLE_SMASH -> grapple.smashTick();
            case PILLAR -> escape.pillarTick();
            case RAGE -> escape.rageTick();
            case LANDING -> { getNavigation().stop(); if (stateTicks >= DarkgoBalance.LANDING_TICKS) setState(State.IDLE); }
            case CHECKPOINT -> p3.checkpointTick();
            case HUNG -> p3.hungTick();
            case LAG_CAST -> p3.lagCastTick();
            case SPLIT -> p3.splitTick();
            case BSOD -> p3.bsodTick();
            case KICK_HOLD -> p3.kickHoldTick();
            case KICK_STAGGER -> p3.kickStaggerTick();
            case SHUTDOWN -> p3.shutdownTick();
            case FORCE_PULL -> p3.forcePullTick();
            case FORCE_CHOKE -> p3.forceChokeTick();
            case FORCE_BROKEN -> p3.forceBrokenTick();
        }
    }
    private void updatePhase() {
        float k = getHealth() / getMaxHealth();
        int now = k > 2 / 3F ? 1 : k > 1 / 3F ? 2 : 3;
        if (now == phase) return;
        int was = phase;
        setPhase(now);
        if (was == 1 && now >= 2) { startTransition(); return; }
        // Any other change (phase 3, or back to 1 after a reset) cancels a running ability (not the transition).
        if (busy() && state() != State.VULNERABLE && state() != State.TRANSITION) cancelLegion();
        if (now > was) playSound(SoundEvents.WITHER_SPAWN, 1.2F, 1.4F);
    }
    private void setPhase(int now) {
        phase = now;
        entityData.set(PHASE, now);
        // The bar keeps his name; it turns red once he gets serious.
        healthBar.setColor(now >= 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
        applyPhaseStats();
    }
    /** Phase 2 and on: more damage and speed (transient modifiers, re-applied from the saved phase). */
    private void applyPhaseStats() {
        var damage = getAttribute(Attributes.ATTACK_DAMAGE);
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (damage != null) damage.removeModifier(P2_DAMAGE);
        if (speed != null) speed.removeModifier(P2_SPEED);
        if (phase < 2) return;
        if (damage != null) damage.addTransientModifier(new AttributeModifier(P2_DAMAGE, "Darkgo phase 2", DarkgoBalance.P2_ATTACK_DAMAGE - DarkgoBalance.ATTACK_DAMAGE, AttributeModifier.Operation.ADDITION));
        if (speed != null) speed.addTransientModifier(new AttributeModifier(P2_SPEED, "Darkgo phase 2", DarkgoBalance.P2_MOVEMENT_SPEED - DarkgoBalance.MOVEMENT_SPEED, AttributeModifier.Operation.ADDITION));
    }

    // ---------------------------------------------------------------- transition into phase 2
    /** Everything stops (his summons stay); he comes down if he is up, kneels, roars and gets up in phase 2. */
    private void startTransition() {
        cancelLegion();
        transitionLanded = onGround();
        setState(State.TRANSITION);
        playSound(SoundEvents.WARDEN_HEARTBEAT, 2, .5F);
        if (transitionLanded) p2.transitionKneel();
    }
    private void transitionTick() {
        getNavigation().stop(); xxa = zza = 0;
        if (!transitionLanded) {
            // In the air (an elytra flight, a jump...): straight down first, the clock waits.
            setDeltaMovement(0, -fallSpeed(stateTicks), 0);
            if (onGround() || stateTicks > DarkgoBalance.TRANSITION_MAX_FALL_TICKS) { transitionLanded = true; stateTicks = 0; p2.transitionKneel(); }
            return;
        }
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        p2.transitionTick(stateTicks);
        if (stateTicks >= DarkgoBalance.TRANSITION_TICKS) {
            setState(State.IDLE);
            Arrays.fill(cooldowns, 0); lastAbility = null; comboCooldown = 0;
            nextAbility = 0;
            cooldowns[Ability.RIFT.ordinal()] = DarkgoBalance.RIFT_FIRST_DELAY; // never the one-shot right away
            sinceRift = DarkgoBalance.RIFT_ABILITIES_BETWEEN;
            startHunt(); // he gets up and goes for someone
        }
    }
    /** Tests: the whole transition, landing included, takes at most this long. */
    public static int maxTransitionTicks() { return DarkgoBalance.TRANSITION_MAX_FALL_TICKS + DarkgoBalance.TRANSITION_TICKS + 2; }
    /** States in which phase 2's ability clock keeps running: the hand-to-hand fight. */
    private static boolean p2Clock(State s) {
        return s == State.IDLE || s == State.COMBO_DASH || s == State.COMBO || s == State.CALM || s == State.DODGE || s == State.SHIELD;
    }
    private void tickAbilityClock() {
        for (int i = 0; i < cooldowns.length; i++) if (cooldowns[i] > 0) cooldowns[i]--;
        if (nextAbility < 0) nextAbility = phase >= 2 ? DarkgoBalance.P2_ABILITY_FIRST_DELAY : DarkgoBalance.ABILITY_FIRST_DELAY;
        if (nextAbility > 0) nextAbility--;
    }
    private boolean playersNear() {
        double r = DarkgoBalance.ARENA_RANGE;
        return !level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(r), p -> p.isAlive() && !p.isSpectator() && distanceToSqr(p) <= r * r).isEmpty();
    }
    /** Players in the fight within {@code range}: alive, survival or adventure. */
    List<Player> fighters(double range) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(range),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && distanceToSqr(p) <= range * range);
    }
    Player nearestPlayer() {
        return level().getNearestPlayer(getX(), getY(), getZ(), DarkgoBalance.ARENA_RANGE, p -> p.isAlive() && !((Player)p).isSpectator() && !((Player)p).isCreative());
    }

    // ---------------------------------------------------------------- IDLE: normal fight, counts down to the next cast
    private void idleTick() {
        // Into phase 3: El Cubo first (as soon as someone is there to face it).
        if (phase >= 3 && !cubeDone && cube.start()) return;
        if (phase >= 2) {
            // Phase 2's round: hunt the chosen player; after one sequence, or when the hunt runs out, an ability.
            if (abilityDue && onGround()) {
                if (nextAbility <= 0 && startNextAbility()) return;
                startHunt(); // none could start (held, nobody in reach): hunt again
            }
            if (!abilityDue) { if (huntTicks <= 0) startHunt(); else if (--huntTicks <= 0) abilityDue = true; }
            if (comboCooldown > 0) comboCooldown--;
            else if (p2.engage()) return;
            escape.idleTick();
            return;
        }
        // Too close: a dash and a combo, whoever it is.
        if (comboCooldown > 0) comboCooldown--;
        else {
            Player close = fighters(DarkgoBalance.COMBO_TRIGGER).stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (close != null) { startCombo(close); return; }
        }
        // Trapped (a pit, a pen, a box): he builds his way out, or blows it up.
        if (escape.idleTick()) return;
        LivingEntity target = getTarget();
        if (!(target instanceof Player) || !target.isAlive() || horizontalDistance(target) > DarkgoBalance.LEGION_TRIGGER_RANGE) return;
        tickAbilityClock();
        if (nextAbility > 0 || !onGround()) return;
        if (phase == 1 && cooldowns[Ability.LEGION.ordinal()] <= 0) { startLegion(); lastAbility = Ability.LEGION; return; }
        if (!startNextAbility()) nextAbility = 20; // nothing could start (no player in reach): try again in a second
    }
    /** Phase 2: picks a player at random and hunts him. */
    private void startHunt() {
        List<Player> all = fighters(DarkgoBalance.ARENA_RANGE);
        if (!all.isEmpty()) setTarget(all.get(random.nextInt(all.size())));
        huntTicks = DarkgoBalance.P2_HUNT_TICKS;
        abilityDue = false;
    }
    /** Tests: phase 2's round; a fresh hunt now. */
    public boolean abilityDue() { return abilityDue; }
    public void huntNow() { startHunt(); }
    /** Tests: the Tajo de la Realidad's guards (their hidden bodies) and domes. */
    public List<net.minecraft.world.entity.monster.Husk> riftGuards() { return p2.riftGuards(); }
    public int domeCount() { return p2.domeCount(); }
    public boolean riftLanded() { return p2.riftLanded(); }

    // ---------------------------------------------------------------- El Cubo
    public boolean cubeState() {
        State s = state();
        return s == State.CUBE_RISE || s == State.CUBE_CHARGE || s == State.CUBE_LOST || s == State.CUBE_FALL || s == State.CUBE_THROW;
    }
    void cubeBits(int bits) { entityData.set(CUBE, bits); }
    /** Destroyed cores (bits 0-3) and the exposed one (bits 4-6, 7 = none), for the client. */
    public int cubeBits() { return entityData.get(CUBE); }
    void cubeDone() { cubeDone = true; }
    public boolean cubeIsDone() { return cubeDone; }
    /** Tests: open a core now; the exposed core's index (-1 none) and where it is; how many are broken. */
    public void cubeExposeNow() { cube.exposeNow(); }
    public void cubeFinishNow() { cube.finishNow(); }
    /** /darkgo cubo: straight into phase 3's El Cubo (health down to the phase 3 threshold if needed). */
    public boolean forceCube() {
        if (state() == State.TRANSITION) return false;
        cancelLegion();
        cubeDone = false;
        if (getHealth() > getMaxHealth() / 3) setHealth(getMaxHealth() / 3 - 1);
        setPhase(3);
        return cube.start();
    }
    public int cubeExposed() { return cube.exposedCore(); }
    // ---------------------------------------------------------------- phase 3 (tests and commands)
    /** Straight into phase 3 proper, El Cubo already over (health down to the phase 3 threshold if needed). */
    public void enterPhaseThree() {
        if (state() == State.TRANSITION) return;
        cancelLegion();
        if (getHealth() > getMaxHealth() / 3) setHealth(getMaxHealth() / 3 - 1);
        setPhase(3);
        cubeDone = true;
    }
    public DarkgoGhost checkpointGhost() { return p3.checkpoint(); }
    public void expireCheckpointNow() { p3.expireCheckpointNow(); }
    public List<DarkgoGhost> splitCopies() { return p3.copies(); }
    public List<Vec3> safeZones() { return p3.safeZones(); }
    public Player kickTarget() { return p3.kickTarget(); }
    /** Tests: phase 3's passive bolts and ring mobs on the next tick; how many are pending / alive. */
    public void passiveNow() { p3.passivesOn = true; p3.passiveNow(); }
    public void passives(boolean on) { p3.passivesOn = on; }
    public int passiveMobCount() { return p3.passiveMobCount(); }
    public int pendingPassiveBolts() { return p3.pendingPassiveBolts(); }
    public Vec3 cubeCore(int i) { return cube.core(i); }
    public int cubeDestroyed() { return cube.destroyedCores(); }
    /** The cube and its meteor are far bigger than him: draw him (and it) whenever any of it may be on screen. */
    @Override public AABB getBoundingBoxForCulling() {
        if (!cubeState()) return super.getBoundingBoxForCulling();
        return super.getBoundingBoxForCulling().inflate(DarkgoBalance.CUBE_THROW_SIZE, DarkgoBalance.CUBE_THROW_SIZE * 1.5, DarkgoBalance.CUBE_THROW_SIZE)
                .expandTowards(0, -DarkgoBalance.CUBE_HEIGHT - 4, 0);
    }
    /** The abilities of the current phase (never the Legión after phase 1, never the Ruptura before phase 2). */
    private List<Ability> phaseAbilities() {
        if (phase >= 3 && cubeDone) return List.of(Ability.DUEL, Ability.SLASH, Ability.LEAP, Ability.STORM, Ability.BREAK, Ability.RIFT, Ability.GRAPPLE,
                Ability.ROLLBACK, Ability.LAG, Ability.SPLIT, Ability.BSOD, Ability.KICK, Ability.FORCE);
        return phase >= 2 ? List.of(Ability.DUEL, Ability.SLASH, Ability.LEAP, Ability.STORM, Ability.BREAK, Ability.RIFT, Ability.GRAPPLE)
                : List.of(Ability.DUEL, Ability.SLASH, Ability.LEAP, Ability.STORM);
    }
    /** A random ability off cooldown, never the same twice in a row (unless it is the only one ready). */
    private boolean startNextAbility() {
        LivingEntity target = getTarget();
        if (phase >= 2 && fighters(DarkgoBalance.LEGION_TRIGGER_RANGE).isEmpty()) return false;
        List<Ability> ready = new ArrayList<>();
        for (Ability a : phaseAbilities())
            if (cooldowns[a.ordinal()] <= 0 && a != lastAbility && a != Ability.RIFT) ready.add(a);
        if (ready.isEmpty() && lastAbility != null && lastAbility != Ability.RIFT && phaseAbilities().contains(lastAbility) && cooldowns[lastAbility.ordinal()] <= 0) ready.add(lastAbility);
        Collections.shuffle(ready, new Random(random.nextLong()));
        // The Tajo comes back, unbroken, as soon as it may: first in line.
        if (riftReady()) ready.add(0, Ability.RIFT);
        // Phase 3: the Rollback (his weak moment, if they break the copy) as soon as it may.
        if (phase >= 3 && cubeDone && cooldowns[Ability.ROLLBACK.ordinal()] <= 0 && p3.rollbackReady() && lastAbility != Ability.ROLLBACK) {
            ready.remove(Ability.ROLLBACK); ready.add(0, Ability.ROLLBACK);
        }
        for (Ability a : ready) if (start(a)) {
            lastAbility = a;
            sinceRift = a == Ability.RIFT ? 0 : sinceRift + 1;
            return true;
        }
        if (phase >= 2) nextAbility = 20;
        return false;
    }
    /** May he cast the Tajo de la Realidad now: not broken, off cooldown, enough other abilities since the last one. */
    private boolean riftReady() {
        return phase >= 2 && !riftBroken && cooldowns[Ability.RIFT.ordinal()] <= 0 && sinceRift >= DarkgoBalance.RIFT_ABILITIES_BETWEEN;
    }
    /** All four guards killed: he will not cast it again. */
    void riftBroken() { riftBroken = true; }
    public boolean riftIsBroken() { return riftBroken; }
    /** Tests: the last ability he chose. */
    public Ability lastAbility() { return lastAbility; }
    /** Starts {@code ability} now (tests use it too); false if it cannot (busy, nobody in reach). */
    public boolean start(Ability ability) {
        boolean phaseTwoOnly = ability == Ability.BREAK || ability == Ability.RIFT || ability == Ability.GRAPPLE;
        if (busy() || !(ability == Ability.LEGION ? phase == 1 : !phaseTwoOnly || phase >= 2)) return false;
        if (phaseThreeOnly(ability) && !(phase >= 3 && cubeDone)) return false;
        return launch(ability);
    }
    /** Commands (/darkgo ulti): this ability now, whatever he is doing (not mid-transformation) and whatever his phase. */
    public boolean forceStart(Ability ability) {
        if (state() == State.TRANSITION) return false;
        if (busy()) cancelLegion();
        boolean started = launch(ability);
        if (started) lastAbility = ability;
        return started;
    }
    private boolean launch(Ability ability) {
        return switch (ability) {
            case LEGION -> { startLegion(); yield shieldUp(); }
            case DUEL -> { List<Player> c = duelCandidates(); yield !c.isEmpty() && startDuel(c.get(random.nextInt(c.size()))); }
            case SLASH -> phase >= 2 ? p2.startDance() : attacks.startSlash();
            case LEAP -> attacks.startLeap();
            case STORM -> attacks.startStorm();
            case BREAK -> p2.startBreak();
            case RIFT -> p2.startRift();
            case GRAPPLE -> grapple.start();
            case ROLLBACK -> p3.startRollback();
            case LAG -> p3.startLag();
            case SPLIT -> p3.startSplit();
            case BSOD -> p3.startBsod();
            case KICK -> p3.startKick();
            case FORCE -> p3.startForce();
        };
    }
    /** An ability finished (or was cut short): its cooldown starts, and the next one waits ABILITY_INTERVAL. */
    void abilityEnded(Ability ability) {
        boolean two = phase >= 2;
        cooldowns[ability.ordinal()] = switch (ability) {
            case LEGION -> DarkgoBalance.LEGION_COOLDOWN;
            case DUEL -> two ? DarkgoBalance.P2_DUEL_COOLDOWN : DarkgoBalance.DUEL_COOLDOWN;
            case SLASH -> two ? DarkgoBalance.P2_SLASH_COOLDOWN : DarkgoBalance.SLASH_COOLDOWN;
            case LEAP -> two ? DarkgoBalance.P2_LEAP_COOLDOWN : DarkgoBalance.LEAP_COOLDOWN;
            case STORM -> two ? DarkgoBalance.P2_STORM_COOLDOWN : DarkgoBalance.STORM_COOLDOWN;
            case BREAK -> DarkgoBalance.BREAK_COOLDOWN;
            case RIFT -> DarkgoBalance.RIFT_COOLDOWN;
            case GRAPPLE -> DarkgoBalance.GRAPPLE_COOLDOWN;
            case ROLLBACK -> DarkgoBalance.ROLLBACK_COOLDOWN;
            case LAG -> DarkgoBalance.LAG_COOLDOWN;
            case SPLIT -> DarkgoBalance.SPLIT_COOLDOWN;
            case BSOD -> DarkgoBalance.BSOD_COOLDOWN;
            case KICK -> DarkgoBalance.KICK_COOLDOWN;
            case FORCE -> DarkgoBalance.FORCE_COOLDOWN;
        };
        if (two) { nextAbility = 0; startHunt(); return; } // straight into the next hunt
        nextAbility = agitated(DarkgoBalance.ABILITY_INTERVAL, DarkgoBalance.AGITATED_ABILITY_SHARE);
        // Whoever is next to him after an ability (the duel's target, the leap's landing) gets a moment to step away.
        comboCooldown = Math.max(comboCooldown, agitated(DarkgoBalance.COMBO_AFTER_ABILITY, DarkgoBalance.AGITATED_PAUSE_SHARE));
    }
    private double horizontalDistance(Entity e) { return Math.sqrt(Mth.square(e.getX() - getX()) + Mth.square(e.getZ() - getZ())); }

    // ---------------------------------------------------------------- Legión del Offline
    /** Starts the cast (also used by tests). */
    public void startLegion() {
        if (busy()) return;
        anchor = position(); hoverY = getY() + DarkgoBalance.LEGION_HEIGHT;
        // One id for the whole fight: summons from earlier casts stay (and count towards the cap).
        ensureCastId();
        pruneSummons(); cracks.clear(); pendingWave = 0; countedArrows.clear();
        shield = DarkgoBalance.SHIELD_HEALTH; entityData.set(SHIELD, 1F);
        shieldBar.setProgress(1); shieldBar.setVisible(true);
        getNavigation().stop(); setNoGravity(true);
        setState(State.ASCEND);
        playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2, .6F);
        playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, 1.6F);
        if (level() instanceof ServerLevel server) server.sendParticles(WHITE, getX(), getY() + 1, getZ(), 60, .6, 1, .6, .05);
    }
    void hover(double y) { hoverY = y; hover(); }
    private void hover() {
        getNavigation().stop(); xxa = zza = 0;
        double dy = Mth.clamp(hoverY - getY(), -.35, .35);
        setDeltaMovement(0, dy, 0);
        Player p = nearestPlayer();
        if (p != null) { getLookControl().setLookAt(p, 30, 30); setYBodyRot(getYHeadRot()); }
    }
    private void ascendTick() {
        hover();
        if (level() instanceof ServerLevel server && stateTicks % 2 == 0)
            server.sendParticles(WHITE, getX(), getY() + .2, getZ(), 6, .4, .1, .4, .02);
        if (stateTicks >= DarkgoBalance.LEGION_ASCEND_TICKS) {
            setState(State.CHANNEL);
            playSound(SoundEvents.WITHER_AMBIENT, 1.5F, .5F);
        }
    }
    private void channelTick() {
        hover();
        if (!playersNear()) { completeLegion(); return; }
        if (stateTicks >= DarkgoBalance.LEGION_CHANNEL_TICKS) { startRain(); return; }
        if (level() instanceof ServerLevel server && stateTicks % 3 == 0)
            server.sendParticles(WHITE, getX(), getY() + getBbHeight() * .5, getZ(), 3, .9, 1.1, .9, .01);
        pruneSummons();
        // One wave at a time: it starts only when no crack is open and none is pending, so alive + cracks + pending
        // never exceeds the limit (the wave is sized to fill exactly up to it).
        if (pendingWave == 0 && cracks.isEmpty() && summons.size() <= DarkgoBalance.LEGION_REFILL_AT)
            pendingWave = DarkgoBalance.LEGION_MAX_ALIVE - summons.size();
        if (pendingWave > 0 && stateTicks % DarkgoBalance.LEGION_CRACK_INTERVAL == 0) {
            pendingWave--;
            Crack crack = openCrack();
            if (crack != null) cracks.add(crack);
        }
        cracksTick();
    }
    private void cracksTick() {
        for (Iterator<Crack> it = cracks.iterator(); it.hasNext(); ) {
            Crack crack = it.next();
            crackFx(crack);
            if (++crack.age[0] >= DarkgoBalance.LEGION_CRACK_TICKS) { it.remove(); emerge(crack); }
        }
    }
    /** Nobody broke the shield in time: it rains lightning, no warning, at random, fast. */
    private void startRain() {
        pendingWave = 0;
        setState(State.RAIN);
        playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3, .6F);
        playSound(SoundEvents.WITHER_SPAWN, 1.2F, 1.8F);
    }
    private void rainTick() {
        hover();
        if (!playersNear() || stateTicks >= DarkgoBalance.RAIN_TICKS) { completeLegion(); return; }
        pruneSummons();
        cracksTick();
        if (level() instanceof ServerLevel server && stateTicks % 2 == 0)
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + getBbHeight() * .5, getZ(), 6, 1, 1.2, 1, .2);
        if (stateTicks % DarkgoBalance.RAIN_INTERVAL == 0) {
            int n = 1 + random.nextInt(DarkgoBalance.RAIN_MAX_PER_STRIKE);
            for (int i = 0; i < n; i++) attacks.rainBolt(anchor);
        }
    }
    /** A spot on the arena floor (solid ground, room for a mob) around where Darkgo rose; null if none is found. */
    private Crack openCrack() {
        var level = level();
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = Mth.lerp(random.nextDouble(), DarkgoBalance.LEGION_MIN_RADIUS, DarkgoBalance.LEGION_MAX_RADIUS);
            int x = Mth.floor(anchor.x + Math.cos(angle) * r), z = Mth.floor(anchor.z + Math.sin(angle) * r);
            for (int y = Mth.floor(anchor.y) + 3; y >= Mth.floor(anchor.y) - 6; y--) {
                BlockPos pos = new BlockPos(x, y, z), below = pos.below();
                BlockState ground = level.getBlockState(below);
                if (!ground.isFaceSturdy(level, below, net.minecraft.core.Direction.UP)) continue;
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                        || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) continue;
                if (!level.noCollision(EntityType.ZOMBIE.getAABB(x + .5, y, z + .5))) continue;
                playSoundAt(pos, SoundEvents.ROOTED_DIRT_BREAK, 1, .5F);
                return new Crack(pos, random.nextFloat() < DarkgoBalance.LEGION_SKELETON_SHARE, ground, new int[]{0});
            }
        }
        return null;
    }
    private void crackFx(Crack crack) {
        if (!(level() instanceof ServerLevel server)) return;
        double x = crack.pos.getX() + .5, y = crack.pos.getY() + .05, z = crack.pos.getZ() + .5;
        float k = crack.age[0] / (float)DarkgoBalance.LEGION_CRACK_TICKS;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, crack.ground), x, y, z, 3, .25 + .4 * k, 0, .25 + .4 * k, .1);
        server.sendParticles(DARK, x, y + .1, z, 2, .2 + .3 * k, .05, .2 + .3 * k, .01);
        if (crack.age[0] % 4 == 0) server.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 1, .2, 0, .2, .01);
    }
    private void emerge(Crack crack) {
        if (!(level() instanceof ServerLevel server) || summons.size() >= DarkgoBalance.LEGION_MAX_ALIVE) return;
        EntityType<? extends Mob> type = crack.skeleton ? ModEntities.SMART_SKELETON.get() : ModEntities.SMART_ZOMBIE.get();
        Mob mob = type.create(server);
        if (mob == null) return;
        BlockPos pos = crack.pos;
        mob.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, random.nextFloat() * 360, 0);
        mob.finalizeSpawn(server, server.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        mob.setPersistenceRequired();
        mob.getPersistentData().putUUID(SUMMON_CAST, castId);
        // The arena is in the open: summons must not burn in daylight while the cast lasts.
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0, false, false));
        Player target = level().getNearestPlayer(mob, DarkgoBalance.ARENA_RANGE);
        if (target != null && !target.isCreative() && !target.isSpectator()) mob.setTarget(target);
        if (!server.addFreshEntity(mob)) return;
        summons.put(mob.getUUID(), mob);
        double x = pos.getX() + .5, y = pos.getY() + .1, z = pos.getZ() + .5;
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, crack.ground), x, y, z, 24, .4, .1, .4, .2);
        server.sendParticles(ParticleTypes.POOF, x, y + .5, z, 6, .3, .5, .3, .02);
        playSoundAt(pos, SoundEvents.ZOMBIE_VILLAGER_CURE, .35F, 1.8F);
    }
    private void pruneSummons() { summons.values().removeIf(m -> m == null || !m.isAlive() || m.isRemoved()); }
    /** Fight over (death, reset, removal): his summons go, and only they (never any other mob). */
    private void dismissArmy() {
        dismissSummons();
        if (castId != null) ACTIVE_CASTS.remove(castId);
        castId = null;
    }
    private void dismissSummons() {
        for (Mob mob : summons.values()) {
            if (mob == null || !mob.isAlive() || mob.isRemoved()) continue;
            if (level() instanceof ServerLevel server) server.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + .8, mob.getZ(), 8, .3, .5, .3, .02);
            mob.discard();
        }
        summons.clear(); cracks.clear(); pendingWave = 0;
    }
    /** Closes the cast (shield, cracks). The summons stay and keep fighting until killed or the fight ends. */
    private void closeCast() {
        cracks.clear(); pendingWave = 0; countedArrows.clear();
        shield = 0; entityData.set(SHIELD, 0F); shieldBar.setVisible(false);
    }
    /** Channel completed without the shield breaking: summons go, he floats down and fights normally. No penalty. */
    private void completeLegion() {
        closeCast();
        setState(State.DESCEND);
        abilityEnded(Ability.LEGION);
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.5F, 1.2F);
    }
    private void descendTick() {
        getNavigation().stop(); xxa = zza = 0;
        setDeltaMovement(0, -fallSpeed(stateTicks), 0);
        if (onGround() || stateTicks > 100) superheroLanding();
    }
    /** Coming down from the sky: faster and faster. */
    static double fallSpeed(int ticks) { return Math.min(DarkgoBalance.DESCEND_SPEED + ticks * DarkgoBalance.FALL_ACCELERATION, DarkgoBalance.FALL_MAX_SPEED); }
    /** Lands like a superhero: one knee and a fist on the ground, a shockwave of dust; back up in LANDING_TICKS. */
    void superheroLanding() {
        setNoGravity(false);
        setDeltaMovement(Vec3.ZERO);
        setState(State.LANDING);
        playSound(SoundEvents.GENERIC_BIG_FALL, 2, .6F);
        playSound(SoundEvents.ANVIL_LAND, .6F, .5F);
        if (level() instanceof ServerLevel server) {
            BlockState ground = level().getBlockState(blockPosition().below());
            if (!ground.isAir()) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + .1, getZ(), 40, 1, .1, 1, .2);
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24;
                server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + .1, getZ(), 0, Math.cos(a), .02, Math.sin(a), .4);
            }
            server.sendParticles(DARK, getX(), getY() + .5, getZ(), 20, .6, .3, .6, .05);
        }
    }
    /**
     * How worked up he is: 0 at full health, rising as he loses health through phase 1, 1 from the phase 2 threshold
     * (2/3 of his health) down. The waits between his decisions shrink with it.
     */
    public float agitation() { return Mth.clamp((1 - getHealth() / getMaxHealth()) * 3, 0, 1); }
    /** {@code ticks} shortened by agitation, down to {@code minShare} of it when fully agitated. */
    int agitated(int ticks, float minShare) { return Math.max(1, Math.round(ticks * Mth.lerp(agitation(), 1, minShare))); }
    /** Tests. */
    public boolean trappedNow() { return escape.trapped(); }
    public void escapeNow() { escape.start(); }
    public void rainBoltNow(Vec3 at) { attacks.rainBoltAt(at); }
    /** Tests: no close-range sequence for this many ticks; the Danza's shadows and their arrows. */
    public void holdCombos(int ticks) { comboCooldown = ticks; }
    public int shadowCount() { return p2.shadowCount(); }
    public List<net.minecraft.world.entity.projectile.AbstractArrow> shadowArrows() { return List.copyOf(p2.shadowArrows()); }
    public int pillarSteps() { return escape.steps(); }
    /** Shield broken: summons go, he falls and is vulnerable. */
    private void breakShield(Vec3 at) {
        closeCast();
        setNoGravity(false);
        setDeltaMovement(0, -.3, 0);
        setState(State.VULNERABLE);
        abilityEnded(Ability.LEGION);
        defenseModifiers(true);
        playSound(SoundEvents.GLASS_BREAK, 2.5F, .6F);
        playSound(SoundEvents.TOTEM_USE, 1.2F, 1.5F);
        playSound(SoundEvents.WITHER_HURT, 1.4F, .6F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(WHITE, getX(), getY() + 1.2, getZ(), 120, 1.2, 1.4, 1.2, .25);
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1.2, getZ(), 40, .6, .8, .6, .3);
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 30, .3, .3, .3, .6);
        }
    }
    private void vulnerableTick() {
        getNavigation().stop(); xxa = zza = 0;
        if (level() instanceof ServerLevel server && stateTicks % 5 == 0)
            server.sendParticles(ParticleTypes.SMOKE, getX(), getY() + getBbHeight(), getZ(), 3, .3, .1, .3, .01);
        if (stateTicks >= DarkgoBalance.VULNERABLE_TICKS) {
            defenseModifiers(false);
            setState(State.IDLE);
            playSound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED, 1, .5F);
        }
    }
    /** -20 % armor and toughness while vulnerable: transient modifiers, the base stats never change. */
    void defenseModifiers(boolean on) {
        for (var entry : List.of(Map.entry(Attributes.ARMOR, VULNERABLE_ARMOR), Map.entry(Attributes.ARMOR_TOUGHNESS, VULNERABLE_TOUGHNESS))) {
            var attribute = getAttribute(entry.getKey());
            if (attribute == null) continue;
            attribute.removeModifier(entry.getValue());
            if (on) attribute.addTransientModifier(new AttributeModifier(entry.getValue(), "Darkgo vulnerable",
                    -DarkgoBalance.VULNERABLE_DEFENSE_REDUCTION, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }
    /** Interrupts whatever ability is running and leaves him grounded and normal (death, phase change, reset, removal). */
    public void cancelLegion() {
        closeCast();
        if (dueling() || duelTarget != null) endDuel();
        attacks.cancel();
        flight.cancel();
        escape.cancel();
        p2.cancel();
        cube.cancel();
        grapple.cancel();
        p3.cancel();
        comboTarget = null;
        if (anim() != null) playAnim(null);
        defenseModifiers(false);
        setNoGravity(false);
        if (state() != State.IDLE) setState(State.IDLE);
    }
    private void resetFight() {
        cancelLegion();
        dismissArmy();
        Arrays.fill(cooldowns, 0); nextAbility = -1; lastAbility = null; noPlayerTicks = 0;
        cubeDone = false; riftBroken = false;
        p3.clear();
        arena.clear();
        hungBar(false);
        setTarget(null);
        setHealth(getMaxHealth());
    }

    // ================================================================ Duelo de Teclas
    /** Players the duel can pick: alive, in survival or adventure, within DUEL_RANGE. */
    public List<Player> duelCandidates() {
        double r = DarkgoBalance.DUEL_RANGE;
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(r),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && distanceToSqr(p) <= r * r);
    }
    private boolean validDuelTarget(Player p) {
        double r = DarkgoBalance.ARENA_RANGE;
        return p != null && p.isAlive() && !p.isRemoved() && p.level() == level() && !p.isSpectator() && !p.isCreative() && distanceToSqr(p) <= r * r;
    }
    /** Starts a duel against {@code target} (the AI picks one at random from duelCandidates; tests pass one). */
    public boolean startDuel(Player target) {
        if (busy() || !validDuelTarget(target)) return false;
        duelTarget = target; duelSession = ++nextDuelSession;
        duelWords = new String[0]; duelResults = new boolean[0]; duelMoves = new DarkgoAnim[0]; duelAnswered = 0; duelTimedOut = false;
        getNavigation().stop(); setDeltaMovement(Vec3.ZERO); setNoGravity(true);
        face(target);
        setState(State.WINDUP);
        playAnim(DarkgoAnim.CHARGE_APPROACH); // fist drawn back for the rush (fitted to the windup)
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.6F, .6F);
        playSound(SoundEvents.WARDEN_SONIC_CHARGE, .6F, 1.6F);
        return true;
    }
    void face(Entity e) {
        float yaw = (float)(Mth.atan2(e.getZ() - getZ(), e.getX() - getX()) * (180 / Math.PI)) - 90;
        setYRot(yaw); setYHeadRot(yaw); setYBodyRot(yaw);
        getLookControl().setLookAt(e, 90, 90);
    }
    /** The spot in front of the target, on Darkgo's side, where he stands for the duel. */
    private Vec3 standPoint(Player target) {
        Vec3 away = new Vec3(getX() - target.getX(), 0, getZ() - target.getZ());
        if (away.lengthSqr() < 1.0E-4) away = Vec3.directionFromRotation(0, target.getYRot());
        return target.position().add(away.normalize().scale(DarkgoBalance.DUEL_STAND_DISTANCE));
    }
    private void windupTick() {
        if (!validDuelTarget(duelTarget)) { endDuel(); return; }
        getNavigation().stop(); xxa = zza = 0; setDeltaMovement(Vec3.ZERO);
        face(duelTarget);
        if (level() instanceof ServerLevel server && stateTicks % 2 == 0)
            server.sendParticles(DARK, getX(), getY() + 1, getZ(), 6, .7, .9, .7, .04);
        if (stateTicks >= DarkgoBalance.DUEL_WINDUP_TICKS) {
            setState(State.DASH);
            net.smartgo.smartcraft.network.AbilityNetwork.darkgoLook(this, duelTarget, DarkgoBalance.DASH_FOCUS_TICKS); // the target sees him coming
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, .5F);
            playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5F, 1.6F);
        }
    }
    private void dashTick() {
        if (!validDuelTarget(duelTarget)) { endDuel(); return; }
        Vec3 stand = standPoint(duelTarget), to = stand.subtract(position());
        double dist = to.length();
        if (dist <= DarkgoBalance.DUEL_DASH_SPEED || stateTicks > DarkgoBalance.DUEL_DASH_MAX_TICKS) { arrive(stand); return; }
        Vec3 before = position();
        move(MoverType.SELF, to.scale(DarkgoBalance.DUEL_DASH_SPEED / dist));
        setDeltaMovement(Vec3.ZERO);
        face(duelTarget);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(DARK, before.x, before.y + 1, before.z, 8, .3, .6, .3, .01);
            server.sendParticles(ParticleTypes.CLOUD, before.x, before.y + .2, before.z, 2, .2, .05, .2, .02);
        }
        if (position().distanceToSqr(before) < .01) arrive(stand); // a wall: he blinks the rest of the way
    }
    private void arrive(Vec3 stand) {
        Vec3 from = position();
        if (from.distanceToSqr(stand) > .01) moveTo(stand.x, stand.y, stand.z, getYRot(), 0);
        setDeltaMovement(Vec3.ZERO);
        face(duelTarget);
        // Four distinct words.
        List<String> pool = new ArrayList<>(DarkgoBalance.DUEL_WORD_POOL);
        Collections.shuffle(pool, new Random(random.nextLong()));
        duelWords = pool.subList(0, Math.min(phase >= 2 ? DarkgoBalance.P2_DUEL_WORDS : DarkgoBalance.DUEL_WORDS, pool.size())).toArray(new String[0]);
        duelResults = new boolean[duelWords.length]; duelAnswered = 0;
        root(duelTarget, true);
        setState(State.GUARD);
        playAnim(DarkgoAnim.SLOW_PUNCH); // the slow punch, fitted to the typing time
        if (duelTarget instanceof ServerPlayer player)
            net.smartgo.smartcraft.network.AbilityNetwork.darkgoDuel(player, getId(), duelSession, String.join(" ", duelWords), duelTypeTicks());
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2, .5F);
        playSound(SoundEvents.GENERIC_EXPLODE, .5F, 1.6F);
        if (level() instanceof ServerLevel server) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24;
                server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + .1, getZ(), 0, Math.cos(a), 0, Math.sin(a), .35);
            }
            server.sendParticles(DARK, getX(), getY() + 1, getZ(), 20, .4, .8, .4, .05);
        }
    }
    /** Typing time of the duel in this phase (the client fits the slow punch to it). */
    public int duelTypeTicks() { return phase() >= 2 ? DarkgoBalance.P2_DUEL_TYPE_TICKS : DarkgoBalance.DUEL_TYPE_TICKS; }
    /** The duel target cannot walk away while typing or during the exchange (transient: never saved). */
    static void root(Player player, boolean on) {
        if (player == null) return;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(DUEL_ROOT);
        if (on) speed.addTransientModifier(new AttributeModifier(DUEL_ROOT, "Darkgo duel", -1, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
    private void guardTick() {
        if (!validDuelTarget(duelTarget)) { endDuel(); return; }
        getNavigation().stop(); xxa = zza = 0; setDeltaMovement(Vec3.ZERO);
        if (distanceTo(duelTarget) > DarkgoBalance.DUEL_STAND_DISTANCE + 1.5) { Vec3 p = standPoint(duelTarget); moveTo(p.x, p.y, p.z, getYRot(), 0); }
        face(duelTarget);
        if (duelAnswered >= duelWords.length || stateTicks > duelTypeTicks() + DarkgoBalance.DUEL_GRACE_TICKS) startClash();
    }
    /** An answer from the target's client: the typed text for word {@code index}, in order, in time; the server judges it. */
    public void submitWord(ServerPlayer player, int session, int index, String typed) {
        if (state() != State.GUARD || player != duelTarget || session != duelSession || index != duelAnswered || index >= duelWords.length) return;
        if (stateTicks > duelTypeTicks() + DarkgoBalance.DUEL_GRACE_TICKS) return;
        duelResults[index] = duelWords[index].equals(typed.toLowerCase(Locale.ROOT));
        duelAnswered++;
    }
    private void startClash() {
        // One blow per word, each a single strike from the model's animations (never the combos), without repeats.
        // If time ran out with words left, the slow punch lands first (it answers the first word left unanswered).
        int n = duelWords.length;
        duelTimedOut = duelAnswered < n;
        duelOrder = new int[n];
        int k = 0;
        if (duelTimedOut) duelOrder[k++] = duelAnswered;
        for (int w = 0; w < n; w++) if (!(duelTimedOut && w == duelAnswered)) duelOrder[k++] = w;
        List<DarkgoAnim> strikes = new ArrayList<>(DarkgoAnim.STRIKES);
        Collections.shuffle(strikes, new Random(random.nextLong()));
        duelMoves = new DarkgoAnim[n];
        blowStart = new int[n + 1];
        for (int i = 0; i < n; i++) {
            duelMoves[i] = duelTimedOut && i == 0 ? DarkgoAnim.SLOW_PUNCH : strikes.get(i % strikes.size());
            blowStart[i + 1] = blowStart[i] + blowTicks(duelMoves[i]);
        }
        lastBlocked = lastHits = 0;
        strikeAngle = Math.atan2(getZ() - duelTarget.getZ(), getX() - duelTarget.getX());
        if (duelTarget instanceof ServerPlayer player) net.smartgo.smartcraft.network.AbilityNetwork.darkgoDuelEnd(player, duelSession);
        setState(State.CLASH);
    }
    /** Tick of the blow (from its start) when it lands: the end of a strike's animation; the slow punch at normal speed. */
    public static int blowImpact(DarkgoAnim anim) {
        if (anim == DarkgoAnim.SLOW_PUNCH)
            return Math.max(1, (int)Math.ceil((DarkgoBalance.DUEL_SLOW_IMPACT - DarkgoBalance.DUEL_SLOW_HOLD) / DarkgoBalance.DUEL_SLOW_FAST_RATE * 20 - 1.0E-4));
        return Math.max(1, anim.ticks());
    }
    /** Whole blow: lands, then holds a moment before the next one. */
    public static int blowTicks(DarkgoAnim anim) { return Math.max(DarkgoBalance.DUEL_STRIKE_TICKS, blowImpact(anim) + DarkgoBalance.DUEL_BLOW_HOLD_TICKS); }
    /** The longest a duel exchange of {@code words} blows can take, recovery included (tests wait this long). */
    public static int maxClashTicks(int words) {
        int longest = blowTicks(DarkgoAnim.SLOW_PUNCH);
        for (DarkgoAnim a : DarkgoAnim.STRIKES) longest = Math.max(longest, blowTicks(a));
        return words * longest + DarkgoBalance.DUEL_RECOVER_TICKS;
    }
    private void clashTick() {
        if (!validDuelTarget(duelTarget)) { endDuel(); return; }
        setDeltaMovement(Vec3.ZERO);
        int c = stateTicks - 1, n = duelMoves.length, i = 0;
        while (i < n && c >= blowStart[i + 1]) i++;
        if (i < n) {
            int at = c - blowStart[i];
            if (at == 0) {
                if (duelTimedOut && i == 0) { face(duelTarget); playAnim(DarkgoAnim.SLOW_PUNCH); setMove(i << 4); } // already in front, fist out
                else blink(i);
            } else face(duelTarget);
            if (at == blowImpact(duelMoves[i])) impact(i);
        } else {
            face(duelTarget);
            if (c >= blowStart[n] + DarkgoBalance.DUEL_RECOVER_TICKS) endDuel();
        }
    }
    /** Dragon Ball style: he vanishes and reappears on another side of the target for each blow. */
    private void blink(int i) {
        Vec3 from = position(), t = duelTarget.position();
        double dist = DarkgoBalance.DUEL_STRIKE_DISTANCE, lift = 0;
        Vec3 spot = null;
        for (int attempt = 0; attempt < 8 && spot == null; attempt++) {
            double a = i == 0 && attempt == 0 ? strikeAngle
                    : strikeAngle + (random.nextBoolean() ? 1 : -1) * Math.toRadians(60 + random.nextInt(90));
            Vec3 p = new Vec3(t.x + Math.cos(a) * dist, t.y + lift, t.z + Math.sin(a) * dist);
            if (level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p))) { spot = p; strikeAngle = a; }
        }
        if (spot == null) spot = from;
        moveTo(spot.x, spot.y, spot.z, getYRot(), 0);
        face(duelTarget);
        setMove(i << 4);
        playAnim(duelMoves[i]);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 1.5F + random.nextFloat() * .3F);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(DARK, from.x, from.y + 1, from.z, 12, .3, .7, .3, .02);
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, spot.x, spot.y + 1, spot.z, 1, 0, 0, 0, 0);
        }
    }
    private void impact(int i) {
        DarkgoAnim move = duelMoves[i];
        boolean last = i == duelMoves.length - 1, blocked = duelResults[duelOrder[i]];
        Player target = duelTarget;
        Vec3 at = position().add(target.position()).scale(.5).add(0, 1.2, 0);
        ServerLevel server = level() instanceof ServerLevel l ? l : null;
        if (blocked) {
            // Typed right: the player blocks with their forearms.
            lastBlocked++;
            net.smartgo.smartcraft.network.AbilityNetwork.darkgoBlock(target, last ? 10 : 7);
            level().playSound(null, target.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.4F, last ? .7F : 1.1F);
            level().playSound(null, target.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, .25F, 1.9F);
            if (server != null) {
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, .15, .15, .15, .4);
                server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 8, .1, .1, .1, .5);
            }
            if (last) root(target, false);
            return;
        }
        lastHits++;
        if (last) root(target, false);
        target.invulnerableTime = 0; // one blow every few ticks: vanilla's hurt cooldown would swallow them
        boolean two = phase >= 2;
        target.hurt(damageSources().mobAttack(this), last ? (two ? DarkgoBalance.P2_DUEL_FINISHER_DAMAGE : DarkgoBalance.DUEL_FINISHER_DAMAGE)
                : (two ? DarkgoBalance.P2_DUEL_HIT_DAMAGE : DarkgoBalance.DUEL_HIT_DAMAGE));
        if (last) {
            double dx = getX() - target.getX(), dz = getZ() - target.getZ();
            switch (move) {
                case UPPERCUT -> { target.knockback(.5, dx, dz); target.push(0, .9, 0); }
                default -> target.knockback(DarkgoBalance.DUEL_FINISHER_KNOCKBACK, dx, dz);
            }
            target.hurtMarked = true;
            playSound(SoundEvents.GENERIC_EXPLODE, .8F, 1.3F);
        }
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.6F, .7F);
        if (server != null) {
            server.sendParticles(last ? ParticleTypes.EXPLOSION : ParticleTypes.CRIT, at.x, at.y, at.z, last ? 1 : 16, .15, .15, .15, .5);
            server.sendParticles(DARK, at.x, at.y, at.z, 10, .2, .2, .2, .1);
        }
    }
    /** Ends (or cancels) the duel: the target is released, the client screen closed, Darkgo back to normal. */
    private void endDuel() {
        if (duelTarget != null) {
            root(duelTarget, false);
            if (duelTarget instanceof ServerPlayer player && !player.hasDisconnected())
                net.smartgo.smartcraft.network.AbilityNetwork.darkgoDuelEnd(player, duelSession);
        }
        duelTarget = null;
        entityData.set(MOVE, -1);
        playAnim(null);
        setNoGravity(false);
        if (dueling()) setState(State.IDLE);
        abilityEnded(Ability.DUEL);
    }

    // ================================================================ close-range combo
    /** Somebody came within COMBO_TRIGGER: he dashes at them and throws one of his combos; then he calms down (CALM). */
    public boolean startCombo(Player target) {
        if (busy() || target == null || !target.isAlive()) return false;
        comboTarget = target;
        getNavigation().stop(); setDeltaMovement(Vec3.ZERO);
        face(target);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, .6F);
        // The target sees him coming (in phase 2 only for a real dash, not for every sequence up close).
        if (phase < 2 || distanceTo(target) > DarkgoBalance.P2_ENGAGE)
            net.smartgo.smartcraft.network.AbilityNetwork.darkgoLook(this, target, DarkgoBalance.DASH_FOCUS_TICKS);
        if (distanceTo(target) <= DarkgoBalance.COMBO_STAND + .2) beginCombo();
        else setState(State.COMBO_DASH);
        return true;
    }
    private boolean comboTargetOk() {
        double r = DarkgoBalance.ARENA_RANGE;
        return comboTarget != null && comboTarget.isAlive() && !comboTarget.isRemoved() && comboTarget.level() == level() && distanceToSqr(comboTarget) <= r * r;
    }
    private void comboDashTick() {
        if (!comboTargetOk()) { endSequence(); return; }
        Vec3 to = comboTarget.position().subtract(position()).multiply(1, 0, 1);
        double dist = to.length() - DarkgoBalance.COMBO_STAND;
        if (dist <= DarkgoBalance.COMBO_DASH_SPEED || stateTicks > DarkgoBalance.COMBO_DASH_MAX) { arriveForCombo(); return; }
        Vec3 before = position();
        move(MoverType.SELF, to.normalize().scale(DarkgoBalance.COMBO_DASH_SPEED));
        setDeltaMovement(Vec3.ZERO);
        face(comboTarget);
        if (level() instanceof ServerLevel server) server.sendParticles(DARK, before.x, before.y + 1, before.z, 6, .3, .6, .3, .01);
        if (position().distanceToSqr(before) < .25) arriveForCombo(); // a step or a wall slowed him: he blinks the rest
    }
    /** Right in front of the target, COMBO_STAND away on his side (or any free side): the dash always gets there. */
    private void arriveForCombo() {
        Vec3 t = comboTarget.position();
        double base = Math.atan2(getZ() - t.z, getX() - t.x);
        for (int i = 0; i < 8; i++) {
            double a = base + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 4;
            Vec3 p = new Vec3(t.x + Math.cos(a) * DarkgoBalance.COMBO_STAND, t.y, t.z + Math.sin(a) * DarkgoBalance.COMBO_STAND);
            if (level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p))) { moveTo(p.x, p.y, p.z, getYRot(), 0); break; }
        }
        beginCombo();
    }
    private void beginCombo() {
        comboSeq = phase >= 2 ? pickSequence() : List.of(DarkgoAnim.COMBOS.get(random.nextInt(DarkgoAnim.COMBOS.size())));
        comboStep = 0; stepStart = 0; comboHit = 0;
        combo = comboSeq.get(0);
        setDeltaMovement(Vec3.ZERO);
        face(comboTarget);
        setState(State.COMBO);
        playAnim(combo);
    }
    /**
     * Phase 2: one of seven sequences, never the same kind twice in a row: each of the five combo animations, three
     * chained single blows (punches and kicks mixed), or two quick punches flowing into a combo. A strike ends with the
     * limb out; the next one starts from there (the 3-tick crossfade), never back to guard in between.
     */
    private List<DarkgoAnim> pickSequence() {
        var combos = DarkgoAnim.COMBOS;
        int kinds = combos.size() + 2, kind;
        do kind = random.nextInt(kinds); while (kind == lastSequence && kinds > 1);
        lastSequence = kind;
        if (kind < combos.size()) return List.of(combos.get(kind));
        List<DarkgoAnim> punches = new ArrayList<>(List.of(DarkgoAnim.JAB, DarkgoAnim.CROSS, DarkgoAnim.HOOK, DarkgoAnim.UPPERCUT, DarkgoAnim.LIVER_PUNCH));
        List<DarkgoAnim> kicks = new ArrayList<>(List.of(DarkgoAnim.FRONT_KICK, DarkgoAnim.ROUNDHOUSE, DarkgoAnim.KNEE_STRIKE));
        Collections.shuffle(punches, new Random(random.nextLong()));
        Collections.shuffle(kicks, new Random(random.nextLong()));
        if (kind == combos.size()) {
            List<DarkgoAnim> chain = new ArrayList<>(List.of(punches.get(0), punches.get(1), kicks.get(0)));
            if (random.nextBoolean()) Collections.swap(chain, 1, 2);
            return chain;
        }
        List<DarkgoAnim> grounded = combos.stream().filter(c -> c != DarkgoAnim.COMBO_AIR).toList();
        return List.of(DarkgoAnim.JAB, DarkgoAnim.CROSS, grounded.get(random.nextInt(grounded.size())));
    }
    /** Ticks (from the start of {@code a}) at which its blows land: a combo's computed hits, a strike at its end. */
    private static int[] blowsOf(DarkgoAnim a) { return a.combo ? a.hitTicks() : new int[]{Math.max(1, a.ticks())}; }
    private void comboTick() {
        if (!comboTargetOk()) { endSequence(); return; }
        face(comboTarget);
        // He keeps up with a target that steps back (not with one that runs: the blows then miss).
        double gap = distanceTo(comboTarget) - DarkgoBalance.COMBO_STAND;
        if (gap > .3 && gap < 3) move(MoverType.SELF, comboTarget.position().subtract(position()).multiply(1, 0, 1).normalize().scale(Math.min(gap, .3)));
        int t = stateTicks - stepStart;
        int[] hits = blowsOf(combo);
        boolean lastStep = comboStep == comboSeq.size() - 1;
        if (comboHit < hits.length && t >= hits[comboHit]) {
            boolean last = lastStep && comboHit == hits.length - 1;
            comboBlow(last, combo, comboHit++);
        }
        int hold = lastStep ? DarkgoBalance.COMBO_END_HOLD : combo.combo ? 0 : 2;
        if (comboHit >= hits.length && t >= combo.ticks() + hold) {
            if (lastStep) { endSequence(); return; }
            combo = comboSeq.get(++comboStep);
            stepStart = stateTicks; comboHit = 0;
            playAnim(combo);
        }
    }
    /** Tests: the whole sequence being thrown. */
    public List<DarkgoAnim> sequence() { return comboSeq; }
    /** Sequence over: phase 1 stands a moment (CALM); phase 2 recovers a few ticks and is back at it. */
    private void endSequence() {
        if (phase >= 2) {
            comboTarget = null;
            comboCooldown = 0;
            abilityDue = true; // hit or missed, the hunt is over: an ability next
            setState(State.CALM);
            return;
        }
        calm();
    }
    private void comboBlow(boolean last, DarkgoAnim from, int index) {
        Player target = comboTarget;
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.4F, last ? .6F : .8F + random.nextFloat() * .2F);
        if (distanceTo(target) > DarkgoBalance.COMBO_REACH) { playSound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 1, 1); return; }
        target.invulnerableTime = 0; // several blows in a second: vanilla's hurt cooldown would swallow them
        boolean two = phase >= 2;
        float damage = last ? (two ? DarkgoBalance.P2_LAST_DAMAGE : DarkgoBalance.COMBO_LAST_DAMAGE) : (two ? DarkgoBalance.P2_BLOW_DAMAGE : DarkgoBalance.COMBO_HIT_DAMAGE);
        // A normal mob hit: a shield raised in time blocks it.
        boolean hurt = target.hurt(damageSources().mobAttack(this), damage);
        // combo_air opens with an uppercut that sends the target up (phase 2).
        if (hurt && two && from == DarkgoAnim.COMBO_AIR && index == 0) { target.push(0, .75, 0); target.hurtMarked = true; }
        if (hurt && last) {
            target.knockback(DarkgoBalance.COMBO_KNOCKBACK, getX() - target.getX(), getZ() - target.getZ());
            target.hurtMarked = true;
        }
        if (level() instanceof ServerLevel server) {
            Vec3 at = position().add(target.position()).scale(.5).add(0, 1.2, 0);
            server.sendParticles(hurt ? ParticleTypes.CRIT : ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 10, .15, .15, .15, .4);
            if (last && hurt) server.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }
    /** After the combo he calms down for CALM_TICKS: no dodging, no shield, nothing; the time to hit him. */
    private void calm() {
        comboTarget = null;
        playAnim(null);
        comboCooldown = agitated(DarkgoBalance.COMBO_COOLDOWN, DarkgoBalance.AGITATED_PAUSE_SHARE);
        setState(State.CALM);
        playSound(SoundEvents.PLAYER_BREATH, 1, .6F);
    }
    /** Tests. */
    public DarkgoAnim combo() { return combo; }

    // ================================================================ damage
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // Nothing touches him while he changes phase; his own shadows' arrows never hurt him.
        if (state() == State.TRANSITION || cubeState() || source.getEntity() == this) return false;
        // Drained after losing his four guards: every hit hurts more.
        if (state() == State.RIFT_BROKEN) amount *= DarkgoBalance.RIFT_STUN_DAMAGE_TAKEN;
        // His own summons never hurt him (skeleton arrows that miss their target).
        if (source.getEntity() != null && source.getEntity().getPersistentData().hasUUID(SUMMON_CAST)) return false;
        // Kick: every blow on him while he holds someone counts towards setting them free.
        if (state() == State.KICK_HOLD && source.getEntity() instanceof Player by) p3.kickHit(by);
        if (shieldUp()) {
            // Only arrows shot by players wear the shield; everything else (melee, magic, explosions...) does nothing.
            if (source.getDirectEntity() instanceof AbstractArrow arrow && !(arrow instanceof ThrownTrident)
                    && arrow.getOwner() instanceof Player && amount > 0) {
                if (countedArrows.add(arrow.getUUID())) damageShield(amount, arrow.position());
                arrow.discard(); // spent on the shield: it cannot bounce back and hit again
            } else if (level() instanceof ServerLevel server && random.nextInt(3) == 0) {
                server.sendParticles(WHITE, getX(), getY() + 1.2, getZ(), 6, .8, .9, .8, .02);
                playSound(SoundEvents.SHIELD_BLOCK, .8F, 1.5F);
            }
            return false;
        }
        // Forcejeo: the one holding him cannot hit him; the winner's blow throws him back.
        amount = grapple.hurt(source, amount);
        if (amount < 0) return false;
        // Melee: 70 % of hits miss (he dodges or blocks with a shield).
        if (attacks.defend(source)) return false;
        // He shrugs off most of the hit; weakened, still a little (DarkgoBalance.WEAKENED_DAMAGE_REDUCTION).
        amount *= 1 - (weakened() ? DarkgoBalance.WEAKENED_DAMAGE_REDUCTION : DarkgoBalance.DAMAGE_REDUCTION);
        return super.hurt(source, amount);
    }
    /**
     * Weakened: fallen with the shield broken (VULNERABLE), drained after losing his guards (RIFT_BROKEN), or thrown
     * back by the player who won the Forcejeo (GRAPPLE_FLUNG: the winning blow lands whole).
     */
    public boolean weakened() {
        State s = state();
        return s == State.VULNERABLE || s == State.RIFT_BROKEN || s == State.GRAPPLE_FLUNG || s == State.HUNG || s == State.SHUTDOWN || s == State.FORCE_BROKEN;
    }
    /** Phase 3's «Sin respuesta»: the bar says so, in white. */
    void hungBar(boolean on) {
        healthBar.setName(on ? Component.literal("Darkgo (Sin respuesta)") : hasCustomName() ? getDisplayName() : Component.literal("Darkgo"));
        healthBar.setColor(on ? BossEvent.BossBarColor.WHITE : phase >= 2 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE);
    }
    /**
     * Vanilla caps the max health attribute at 1024; Darkgo has DarkgoBalance.MAX_HEALTH, so the cap is raised to that
     * (only an entity that asks for more than 1024 notices). Called once from the mod constructor.
     */
    public static void raiseHealthCap() {
        if (net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH instanceof net.minecraft.world.entity.ai.attributes.RangedAttribute ranged
                && ranged.getMaxValue() < DarkgoBalance.MAX_HEALTH)
            net.minecraftforge.fml.util.ObfuscationReflectionHelper.setPrivateValue(
                    net.minecraft.world.entity.ai.attributes.RangedAttribute.class, ranged, DarkgoBalance.MAX_HEALTH, "f_22308_"); // maxValue
    }
    /** The shield takes the arrow's own damage (vanilla's arrow damage, before any armor). */
    public void damageShield(float amount, Vec3 at) {
        if (!shieldUp() || shield <= 0) return;
        shield = Math.max(0, shield - amount);
        float k = shield / DarkgoBalance.SHIELD_HEALTH;
        entityData.set(SHIELD, k); shieldBar.setProgress(k);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(WHITE, at.x, at.y, at.z, 14, .2, .2, .2, .15);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 8, .2, .2, .2, .3);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_HIT, 2, .7F + .6F * k);
        if (shield <= 0) breakShield(at);
    }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public void die(DamageSource source) { cancelLegion(); p3.clear(); arena.clear(); dismissArmy(); super.die(source); }
    /** His death: he glitches apart, trembling, in red and black pixels, for DEATH_TICKS (vanilla: 20 ticks lying down). */
    @Override protected void tickDeath() {
        ++deathTime;
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        if (level() instanceof ServerLevel server) {
            if (deathTime % 3 == 0) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.RED_CONCRETE.defaultBlockState()),
                        getX(), getY() + 1, getZ(), 6 + deathTime / 4, .35, .9, .35, .15);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.BLACK_CONCRETE.defaultBlockState()),
                        getX(), getY() + 1, getZ(), 6 + deathTime / 4, .35, .9, .35, .15);
            }
            if (deathTime % 10 == 0) playSound(SoundEvents.GLASS_BREAK, 1.5F, .4F + deathTime / 100F);
            if (deathTime >= DarkgoBalance.DEATH_TICKS && !isRemoved()) {
                server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.RED_CONCRETE.defaultBlockState()),
                        getX(), getY() + 1, getZ(), 120, .6, 1, .6, .4);
                playSound(SoundEvents.BEACON_DEACTIVATE, 3, .4F);
                level().broadcastEntityEvent(this, (byte)60);
                remove(RemovalReason.KILLED);
            }
        }
    }
    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide) { cancelLegion(); p3.clear(); arena.clear(); dismissArmy(); healthBar.removeAllPlayers(); shieldBar.removeAllPlayers(); }
        super.remove(reason);
    }

    // ================================================================ boss bars, saving, misc
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); entityData.set(STATE_AGE, stateAge); healthBar.addPlayer(player); shieldBar.addPlayer(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player); healthBar.removePlayer(player); shieldBar.removePlayer(player); }
    @Override public void setCustomName(Component name) { super.setCustomName(name); if (name != null) healthBar.setName(name); }
    /** Ability states are not saved: a reload always finds him grounded and idle (his old summons are orphans and go). */
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase);
        tag.putBoolean("RiftBroken", riftBroken);
        tag.putBoolean("CubeDone", cubeDone);
        tag.putInt("SinceRift", sinceRift);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // A saved phase 2 comes back as phase 2 (no second transition), with its stats.
        if (tag.contains("Phase")) setPhase(Mth.clamp(tag.getInt("Phase"), 1, 3));
        riftBroken = tag.getBoolean("RiftBroken");
        cubeDone = tag.getBoolean("CubeDone");
        sinceRift = tag.contains("SinceRift") ? tag.getInt("SinceRift") : DarkgoBalance.RIFT_ABILITIES_BETWEEN;
        setNoGravity(false);
        setItemSlot(EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.CHEST, net.minecraft.world.item.ItemStack.EMPTY);
        if (hasCustomName()) healthBar.setName(getDisplayName());
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                                  SpawnGroupData data, CompoundTag tag) {
        setPersistenceRequired();
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    private void playSoundAt(BlockPos pos, SoundEvent sound, float volume, float pitch) {
        level().playSound(null, pos, sound, SoundSource.HOSTILE, volume, pitch);
    }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.WITHER_SKELETON_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.WITHER_SKELETON_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.WITHER_DEATH; }
    @Override public float getVoicePitch() { return .6F; }
}

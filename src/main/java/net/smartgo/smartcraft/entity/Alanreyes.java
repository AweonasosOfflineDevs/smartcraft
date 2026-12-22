package net.smartgo.smartcraft.entity;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.smartgo.smartcraft.worldgen.SapofuerteCocoonChamber;
import net.smartgo.smartcraft.worldgen.SapofuerteProtection;
import net.smartgo.smartcraft.worldgen.SapofuerteTracker;

/**
 * Alanreyes, rey de la Sapofuerte: a grumpy caterpillar who smokes. In the maze floors he is a shapeshifter that
 * wears a player's face: their skin, name tag, armour and held items. He behaves like one more player: he wanders,
 * sprints, hops, crouches at people, opens chests and fights mobs with the copied weapon, and leaves no tell. Being
 * seen changes nothing. Hit him and he takes it like a player, runs, and is gone the moment nobody is looking.
 * On Piso 2 he sneaks up behind a player who is alone and grabs them: they mash space to break free; if they fail
 * they faint (blind, dizzy) and he steals an item, which he leaves in a chest of the floor. On Piso 3 the loser wakes
 * up wrapped in a silk cocoon in the Capullera instead ({@link SapofuerteCocoonChamber}). On Piso 4 he does not run: found
 * out, close enough or hit, he shows his true form (the caterpillar), leaps onto their face and tries to sting them in the mouth; he
 * breaks the blocks players put in his way. He is not saved with the world: {@link AlanreyesDirector} brings him back.
 */
public class Alanreyes extends Monster {
    private static final EntityDataAccessor<Optional<UUID>> DISGUISE = SynchedEntityData.defineId(Alanreyes.class, EntityDataSerializers.OPTIONAL_UUID);
    /** Entity id of the player he is holding (-1 none) and the struggle, -1 (he wins) .. 1 (they break free). */
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(Alanreyes.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GRIP = SynchedEntityData.defineId(Alanreyes.class, EntityDataSerializers.FLOAT);
    /** Piso 4, his true form attacking: NONE, REARING (found out), LUNGING (in the air), STINGING (on their face). */
    private static final EntityDataAccessor<Byte> ATTACK = SynchedEntityData.defineId(Alanreyes.class, EntityDataSerializers.BYTE);
    public static final byte NONE = 0, REARING = 1, LUNGING = 2, STINGING = 3;
    /** Piso 4: the thing he pretends to be (index into THINGS + 1), 0 when he is not one. */
    private static final EntityDataAccessor<Integer> THING = SynchedEntityData.defineId(Alanreyes.class, EntityDataSerializers.INT);

    /** What he is doing on a maze floor. */
    public enum Mode { ACT, SNEAK, GRAB, FLEE, LEAVE, DUMB, CHARGE, REVEAL, POUNCE, HIDE, RUN_BY }

    /** Server-only bookkeeping. */
    private long site;
    private int stalkLevel = -1;
    @Nullable private UUID quarry;
    private Mode mode = Mode.ACT;
    private boolean seen, watched, grabbed;
    private int unseen, lifetime, modeTicks, stay = AlanreyesBalance.STAY_MIN, sneakCooldown, greet, pending;
    private Vec3 threat = Vec3.ZERO;
    /** Piso 4, running past: where he is heading. */
    private Vec3 runTo = Vec3.ZERO;
    @Nullable private ServerPlayer held;
    private ItemStack loot = ItemStack.EMPTY;
    /** A copy of the disguised player's food, and the weapon put away while he eats. */
    private ItemStack food = ItemStack.EMPTY, putAway = ItemStack.EMPTY;
    private int placed, eatCooldown;
    private boolean eating, unfair;
    /** Whom he is creeping up on; ticks everyone has stayed grouped; return delay after vanishing (-1 default). */
    @Nullable private UUID hunted;
    private int together, comeBack = -1;
    /** Creeping up: the closest he got and for how long he has not got closer; when he next has the maze split a group. */
    private double closest = Double.MAX_VALUE;
    private int stall, splitCooldown;
    /** This grab came from a chest ambush: he holds them from the front. */
    private boolean frontal;
    /** His looting, to start it on cue (Piso 2: caught walking up, he goes to open a chest). */
    private ChestGoal chests;
    /** Piso 4: he showed his true form; he is pinning someone to sting them (facing this way); breaking a block. */
    private boolean revealed, stinging;
    private float pinYaw;
    @Nullable private BlockPos digging;
    private int digProgress, leapCooldown;

    public Alanreyes(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, AlanreyesBalance.HEALTH)
                .add(Attributes.MOVEMENT_SPEED, AlanreyesBalance.SPEED)
                .add(Attributes.ATTACK_DAMAGE, AlanreyesBalance.ATTACK)
                .add(Attributes.ATTACK_SPEED, AlanreyesBalance.ATTACK_SPEED)
                .add(Attributes.FOLLOW_RANGE, AlanreyesBalance.FOLLOW_RANGE)
                .add(Attributes.ARMOR, AlanreyesBalance.ARMOR);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DISGUISE, Optional.empty());
        entityData.define(HELD, -1);
        entityData.define(GRIP, 0F);
        entityData.define(ATTACK, NONE);
        entityData.define(THING, 0);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new FightGoal(this));
        goalSelector.addGoal(4, chests = new ChestGoal(this));
        goalSelector.addGoal(5, new TagAlongGoal(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9, 0.02F));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        // He plays a player: he fights the dungeon's mobs, never the players.
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
                mob -> !(mob instanceof Alanreyes) && !(mob instanceof Creeper)));
    }

    // ------------------------------------------------------------------ disguise
    /** The player whose skin he wears, if any. */
    public Optional<UUID> disguise() { return entityData.get(DISGUISE); }

    /** Copies the player's face, name tag, armour and held items (copies: nothing is taken from them). */
    public void disguiseAs(Player source) {
        entityData.set(DISGUISE, Optional.of(source.getUUID()));
        for (var slot : EquipmentSlot.values()) {
            setItemSlot(slot, source.getItemBySlot(slot).copy());
            setDropChance(slot, 0);
        }
        for (var stack : source.getInventory().items) if (stack.isEdible()) { food = stack.copyWithCount(Math.min(stack.getCount(), 8)); break; }
        setCustomName(source.getName().copy());
        setCustomNameVisible(true);
    }

    /** Binds him to a complex and floor, hunting one player. */
    public void stalk(long site, int level, @Nullable UUID quarry) {
        this.site = site; this.stalkLevel = level; this.quarry = quarry;
        stay = AlanreyesBalance.STAY_MIN + random.nextInt(AlanreyesBalance.STAY_MAX - AlanreyesBalance.STAY_MIN + 1);
    }
    public long site() { return site; }
    public int stalkLevel() { return stalkLevel; }
    @Nullable public UUID quarry() { return quarry; }
    public Mode mode() { return mode; }
    /** Client and server: the id of the player he is holding, or -1. */
    public int heldId() { return entityData.get(HELD); }
    public float grip() { return entityData.get(GRIP); }
    /** Client and server: what his true form is doing (NONE, REARING, LUNGING, STINGING). */
    public byte attack() { return entityData.get(ATTACK); }

    private void setMode(Mode next) {
        mode = next; modeTicks = 0; unseen = 0;
        stopEating();
        crouch(false);
        setSprinting(false);
        getNavigation().stop();
        setTarget(null);
        stopDigging();
        entityData.set(ATTACK, NONE);
        boolean free = next == Mode.ACT || next == Mode.DUMB; // playing dumb, he is just one more player again
        for (var flag : new Goal.Flag[] {Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP}) {
            if (free) goalSelector.enableControlFlag(flag); else goalSelector.disableControlFlag(flag);
        }
        if (free) targetSelector.enableControlFlag(Goal.Flag.TARGET); else targetSelector.disableControlFlag(Goal.Flag.TARGET);
    }
    private void crouch(boolean on) {
        if (isShiftKeyDown() == on) return;
        setShiftKeyDown(on);
        setPose(on ? Pose.CROUCHING : Pose.STANDING);
    }

    // ------------------------------------------------------------------ the visit
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || stalkLevel < 0) return;
        lifetime++; modeTicks++;
        var players = SapofuerteTracker.playersIn(server, site);
        if (players.isEmpty() || quarry != null && players.stream().noneMatch(p -> p.getUUID().equals(quarry))) { vanish(); return; }
        watched = players.stream().anyMatch(p -> !p.hasEffect(MobEffects.BLINDNESS) && sees(p, position(), getBbHeight()));
        if (watched) { seen = true; unseen = 0; } else unseen++;
        switch (mode) {
            case ACT -> actTick(players);
            case SNEAK -> sneakTick(players);
            case GRAB -> grabTick();
            case DUMB -> dumbTick(players);
            case CHARGE -> chargeTick(players);
            case REVEAL -> revealTick(players);
            case POUNCE -> pounceTick(players);
            case HIDE -> hideTick(players);
            case RUN_BY -> runByTick(players);
            case FLEE, LEAVE -> {
                // Never in front of anyone: out of every player's sight for a moment, and not right next to one.
                if (unseen >= AlanreyesBalance.VANISH_GRACE && (modeTicks >= AlanreyesBalance.FLEE_MAX
                        || players.stream().allMatch(p -> p.distanceToSqr(this) > AlanreyesBalance.VANISH_CLEARANCE * AlanreyesBalance.VANISH_CLEARANCE))) {
                    vanish(); return;
                }
                runTick(mode == Mode.FLEE);
            }
        }
    }

    /**
     * Walks off down a corridor and disappears only once nobody can see him; the director brings him back after
     * {@code returnTicks} (-1: the usual wait).
     */
    private void slipAway(Vec3 from, int returnTicks) {
        threat = from;
        comeBack = returnTicks;
        setMode(Mode.LEAVE);
    }

    /**
     * Piso 2, caught walking up behind them: he stops dead and covers it up like a player would. He walks off, greets
     * them with a crouch, goes to open a chest, or just carries on exploring. He tries again later.
     */
    private void coverUp(ServerPlayer prey) {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        switch (random.nextInt(4)) {
            case 0 -> slipAway(prey.position(), returnDelay());
            case 1 -> { setMode(Mode.ACT); greet = 14; getLookControl().setLookAt(prey, 40, 40); }
            case 2 -> { setMode(Mode.ACT); chests.now(); }
            default -> setMode(Mode.ACT);
        }
        sneakCooldown = AlanreyesBalance.GRAB_RETRY;
    }

    /** One more player: walks around exploring, greets, eats when hurt; meanwhile he watches for someone to catch. */
    private void actTick(List<ServerPlayer> players) {
        if (lifetime >= stay) { slipAway(nearest(players).position(), -1); return; }
        placed++;
        // Seen and then lost behind a wall: he walks on and is gone; a few seconds later he is back, behind the quarry.
        // Never seen in a long while: the same, to come back closer.
        if (!isUsingItem() && getTarget() == null && (seen && unseen >= AlanreyesBalance.LOST_SIGHT
                || !seen && placed >= AlanreyesBalance.REPOSITION)) {
            slipAway(nearest(players).position(), returnDelay());
            return;
        }
        boolean moving = getNavigation().isInProgress();
        setSprinting(false); // he walks while exploring
        if (isUsingItem()) getNavigation().stop();
        else if (eatCooldown > 0) eatCooldown--;
        else if (getTarget() == null && !food.isEmpty() && getHealth() <= getMaxHealth() - AlanreyesBalance.EAT_BELOW_MISSING) eat();
        // A crouch greeting (crouch-uncrouch-crouch), looking at the player close by who is looking at him.
        var close = nearest(players);
        if (greet > 0) {
            getNavigation().stop();
            getLookControl().setLookAt(close, 40, 40);
            greet--;
            crouch(greet > 0 && (greet / 3) % 2 == 0);
        } else if (watched && !moving && getTarget() == null && random.nextInt(300) == 0 && close.distanceToSqr(this) < 7 * 7
                && sees(close, position(), getBbHeight())) greet = 14;
        if (!grabsHere() || grabbed || lifetime < (deep() ? AlanreyesBalance.P3_GRAB_AFTER : AlanreyesBalance.GRAB_AFTER)) return;
        if (sneakCooldown > 0) { sneakCooldown--; return; }
        var prey = choosePrey(players);
        if (prey != null && !sees(prey, position(), getBbHeight())) { hunted = prey.getUUID(); setMode(Mode.SNEAK); closest = Double.MAX_VALUE; stall = 0; }
    }
    private boolean grabsHere() { return savage() || stalkLevel >= AlanreyesBalance.GRAB_FIRST_LEVEL && stalkLevel <= AlanreyesBalance.GRAB_LAST_LEVEL; }

    /**
     * Whom he can go for: a player on his floor, near enough, alone (nobody else within ALONE_RADIUS), who is not the
     * one whose face he wears. If they always stay together, after a while he takes the one farthest from the group
     * anyway (unfair).
     */
    @Nullable private ServerPlayer choosePrey(List<ServerPlayer> players) {
        var face = disguise().orElse(null);
        List<ServerPlayer> floor = players.stream().filter(p -> valid(p) && !p.isCreative() && !SapofuerteCocoonChamber.inside(p)
                && SapofuerteTracker.of(p).map(SapofuerteTracker.Location::level).orElse(-1) == stalkLevel
                && p.distanceToSqr(this) < 40 * 40).toList();
        List<ServerPlayer> targets = floor.stream().filter(p -> !p.getUUID().equals(face) || players.size() == 1).toList();
        if (targets.isEmpty()) { together = 0; return null; }
        var lone = targets.stream().filter(p -> alone(p, players)).min(Comparator.comparingDouble(this::distanceToSqr));
        if (lone.isPresent()) { together = 0; unfair = false; return lone.get(); }
        // Everyone is in a group: wait for them to split up... for so long.
        if ((together += AlanreyesBalance.CHECK) < (deep() ? AlanreyesBalance.P3_UNFAIR_AFTER : AlanreyesBalance.UNFAIR_AFTER)) { splitUp(floor, players); return null; }
        unfair = true;
        double cx = floor.stream().mapToDouble(Entity::getX).average().orElse(0), cz = floor.stream().mapToDouble(Entity::getZ).average().orElse(0);
        return targets.stream().max(Comparator.comparingDouble(p -> (p.getX() - cx) * (p.getX() - cx) + (p.getZ() - cz) * (p.getZ() - cz))).orElse(null);
    }

    /**
     * Crouching, behind their back. If they notice him creeping up (they see him while he is still a few blocks off)
     * that is too suspicious: he walks away, disappears, and comes back a few seconds later behind them. If someone
     * joins them (and he is not playing unfair) he goes back to acting normal and waits.
     */
    private void sneakTick(List<ServerPlayer> players) {
        var prey = players.stream().filter(p -> p.getUUID().equals(hunted)).findFirst().orElse(null);
        if (prey == null || !valid(prey) || modeTicks > AlanreyesBalance.SNEAK_MAX || !unfair && !alone(prey, players)) {
            setMode(Mode.ACT); sneakCooldown = deep() ? AlanreyesBalance.P3_GRAB_RETRY : AlanreyesBalance.GRAB_RETRY; return;
        }
        // Piso 4: seen, or just close enough (behind them or not), he shows what he really is and jumps at them.
        if (savage() && (distanceTo(prey) <= AlanreyesBalance.P4_ATTACK_RANGE || sees(prey, position(), getBbHeight()))) { reveal(prey); return; }
        if (distanceToSqr(prey) > 3 * 3 && sees(prey, position(), getBbHeight())) {
            // Piso 3 is his: spotted close, he rushes them and goes for the throat; spotted from afar, he plays dumb.
            if (fierce()) setMode(distanceTo(prey) <= AlanreyesBalance.P3_CHARGE_RANGE ? Mode.CHARGE : Mode.DUMB);
            else coverUp(prey);
            return;
        }
        // Piso 2: he just walks up behind them, like anybody would; deeper he crouches.
        crouch(stalkLevel != AlanreyesBalance.GRAB_FIRST_LEVEL);
        getLookControl().setLookAt(prey, 30, 30);
        double d = distanceTo(prey);
        if (d <= AlanreyesBalance.GRAB_REACH) { grab(prey); return; }
        // Not getting any closer (a wall, a shut door, a dead end): blocks they put up he breaks; otherwise, out of
        // sight, he cuts in behind them.
        if (d < closest - 0.5) { closest = d; stall = 0; } else stall++;
        if (dig(prey)) return;
        if (stall >= AlanreyesBalance.STALL_TICKS && !watched) { cutIn(prey, players); return; }
        if (modeTicks % 10 == 1 || getNavigation().isDone()) {
            // Piso 4: straight at them; elsewhere, round to their back.
            var behind = savage() ? prey.position() : prey.position().subtract(flatLook(prey).scale(1.2));
            getNavigation().moveTo(behind.x, prey.getY(), behind.z, deep() ? AlanreyesBalance.P3_SNEAK_SPEED
                    : stalkLevel == AlanreyesBalance.GRAB_FIRST_LEVEL ? AlanreyesBalance.P2_WALK_SPEED : AlanreyesBalance.SNEAK_SPEED);
        }
    }

    /**
     * Piso 3, spotted from afar: he stands up and is just a player again (wanders, looks around, greets, opens chests)
     * as long as they keep an eye on him. Once they look away he creeps up again; if they come right up to him to have
     * a look, he drops the act and grabs them.
     */
    private void dumbTick(List<ServerPlayer> players) {
        var prey = players.stream().filter(p -> p.getUUID().equals(hunted)).findFirst().orElse(null);
        if (prey == null || !valid(prey) || SapofuerteCocoonChamber.inside(prey)) { setMode(Mode.ACT); return; }
        if (modeTicks == 1 && random.nextBoolean()) greet = 14;
        if (greet > 0) {
            getNavigation().stop();
            getLookControl().setLookAt(prey, 40, 40);
            greet--;
            crouch(greet > 0 && (greet / 3) % 2 == 0);
        }
        if (distanceTo(prey) <= AlanreyesBalance.P3_DUMB_CLOSE) { choke(prey); return; }
        if (sees(prey, position(), getBbHeight())) unseen = 0;
        if (unseen >= AlanreyesBalance.P3_DUMB_RESUME && (unfair || alone(prey, players))) {
            setMode(Mode.SNEAK); closest = Double.MAX_VALUE; stall = 0; return;
        }
        if (modeTicks >= AlanreyesBalance.P3_DUMB_MAX) slipAway(prey.position(), returnDelay());
    }

    /** Piso 3, spotted close: he sprints straight at them and, face to face, takes them by the neck. */
    private void chargeTick(List<ServerPlayer> players) {
        var prey = players.stream().filter(p -> p.getUUID().equals(hunted)).findFirst().orElse(null);
        if (prey == null || !valid(prey) || SapofuerteCocoonChamber.inside(prey)) { setMode(Mode.ACT); return; }
        setSprinting(true);
        getLookControl().setLookAt(prey, 60, 60);
        if (distanceTo(prey) <= AlanreyesBalance.GRAB_REACH + 0.3) { choke(prey); return; }
        if (modeTicks % 5 == 1 || getNavigation().isDone()) getNavigation().moveTo(prey, AlanreyesBalance.FLEE_SPEED);
        if (onGround() && getNavigation().isInProgress() && random.nextInt(25) == 0) getJumpControl().jump();
        // They got away: back to acting normal while they look, creeping up again once they do not.
        if (modeTicks >= AlanreyesBalance.P3_CHARGE_MAX) setMode(Mode.DUMB);
    }

    /** The grab face to face, his hands at their throat. */
    private void choke(ServerPlayer prey) {
        grab(prey);
        frontal = true;
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.7F);
    }

    // ------------------------------------------------------------------ Piso 4: his true form
    /**
     * Piso 4, found out: off comes the face. He rears up as himself, the caterpillar, and then goes for them. He stays
     * like this until he is gone.
     */
    private void reveal(ServerPlayer prey) {
        hunted = prey.getUUID();
        setMode(Mode.REVEAL);
        transform();
        entityData.set(ATTACK, REARING);
    }
    /** Drops the disguise: no face, no name tag, nothing in his hands; hard to push around. */
    private void transform() {
        if (revealed) return;
        revealed = true;
        entityData.set(DISGUISE, Optional.empty());
        setCustomName(null);
        setCustomNameVisible(false);
        for (var slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        food = ItemStack.EMPTY; putAway = ItemStack.EMPTY;
        var knock = getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knock != null) knock.setBaseValue(AlanreyesBalance.P4_TRUE_KNOCKBACK);
        playSound(SoundEvents.SILVERFISH_AMBIENT, 2, 0.45F);
        playSound(SoundEvents.SLIME_SQUISH, 1.5F, 0.5F);
    }
    /** Whether he would go for this player in his true form. */
    private boolean prey(@Nullable ServerPlayer p) { return p != null && valid(p) && !p.isCreative() && !SapofuerteCocoonChamber.inside(p); }
    @Nullable private ServerPlayer huntedIn(List<ServerPlayer> players) {
        var prey = players.stream().filter(p -> p.getUUID().equals(hunted)).findFirst().orElse(null);
        return prey(prey) ? prey : null;
    }
    /** Nothing left to go for: he runs, as himself, and is gone. */
    private void runOff(@Nullable ServerPlayer from) {
        threat = from == null ? position() : from.position();
        comeBack = -1;
        setMode(Mode.FLEE);
    }

    /** Rearing up, eyes on them, for a moment. */
    private void revealTick(List<ServerPlayer> players) {
        var prey = huntedIn(players);
        if (prey == null) { runOff(null); return; }
        getNavigation().stop();
        getLookControl().setLookAt(prey, 90, 90);
        if (modeTicks >= AlanreyesBalance.P4_REVEAL) {
            setMode(Mode.POUNCE);
            closest = Double.MAX_VALUE; stall = 0; leapCooldown = 0;
        }
    }

    /** He rushes them, breaking through whatever they put in his way, and leaps onto their face. */
    private void pounceTick(List<ServerPlayer> players) {
        var prey = huntedIn(players);
        if (prey == null || modeTicks >= AlanreyesBalance.P4_POUNCE_MAX) { runOff(prey); return; }
        setSprinting(true);
        getLookControl().setLookAt(prey, 90, 90);
        if (leapCooldown > 0) leapCooldown--;
        if (onGround() && attack() == LUNGING && leapCooldown < AlanreyesBalance.P4_LEAP_COOLDOWN - 3) entityData.set(ATTACK, NONE);
        double d = distanceTo(prey);
        if (d <= AlanreyesBalance.P4_STING_REACH && Math.abs(prey.getY() - getY()) < 1.5) { sting(prey); return; }
        if (d < closest - 0.5) { closest = d; stall = 0; } else stall++;
        if (dig(prey)) return;
        // A caterpillar does not jump: he crawls at them, fast, low to the ground (the user asked: never a leap before the throne).
        if (modeTicks % 5 == 1 || getNavigation().isDone()) getNavigation().moveTo(prey, AlanreyesBalance.P4_POUNCE_SPEED);
    }
    private boolean clearLine(ServerPlayer prey) {
        return level().clip(new ClipContext(getEyePosition(), prey.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }
    /** On their face: he holds on and brings his stinger to their mouth. They mash space to throw him off. */
    private void sting(ServerPlayer prey) {
        grab(prey);
        pin(prey);
    }
    private void pin(ServerPlayer prey) {
        transform();
        frontal = true; stinging = true;
        pinYaw = prey.getYRot();
        setNoGravity(true);
        entityData.set(ATTACK, STINGING);
        level().playSound(null, prey.getX(), prey.getEyeY(), prey.getZ(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 2.5F, 0.6F);
        level().playSound(null, prey.getX(), prey.getEyeY(), prey.getZ(), SoundEvents.SILVERFISH_HURT, SoundSource.HOSTILE, 2F, 0.4F);
    }
    /** He wins: he lays his eggs in them through the stinger, lets go and runs. See {@link AlanreyesEggs}. */
    private void inject(ServerPlayer prey) {
        release();
        AlanreyesEggs.lay(prey);
        prey.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 8 * 20, 0, false, false, false));
        level().playSound(null, prey.getX(), prey.getEyeY(), prey.getZ(), SoundEvents.BEE_STING, SoundSource.HOSTILE, 2F, 0.5F);
        level().playSound(null, prey.getX(), prey.getEyeY(), prey.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2F, 0.5F);
        prey.displayClientMessage(Component.literal("Te puso huevos... algo se mueve dentro de ti").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.ITALIC), true);
        runOff(prey);
    }

    // ------------------------------------------------------------------ Piso 4: the total shapeshifter
    /** The things he can be on Piso 4 (synched index + 1; 0 = not a thing). */
    public static final net.minecraft.world.level.block.Block[] THINGS = {
            Blocks.CHEST, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.CAULDRON, Blocks.BONE_BLOCK};
    /** Client and server: the thing he is pretending to be, or null. */
    @Nullable public net.minecraft.world.level.block.Block thing() {
        int k = entityData.get(THING);
        return k <= 0 || k > THINGS.length ? null : THINGS[k - 1];
    }
    /** Becomes a thing standing in the corridor: square to the walls, in the middle of its block, silent. */
    public void becomeThing(int k) {
        entityData.set(THING, Mth.clamp(k, 0, THINGS.length - 1) + 1);
        setMode(Mode.HIDE);
        setCustomName(null);
        setCustomNameVisible(false);
        for (var slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        settle();
        refreshDimensions();
    }
    private void settle() {
        var at = blockPosition();
        float yaw = Math.round(getYRot() / 90F) * 90F;
        moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        setYHeadRot(yaw); yBodyRot = yaw; yBodyRotO = yaw; yHeadRotO = yaw;
    }
    /** Waiting as a thing. Whoever comes close enough gets him on their face; left alone too long, he moves on. */
    private void hideTick(List<ServerPlayer> players) {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        float yaw = Math.round(getYRot() / 90F) * 90F;
        setYRot(yaw); setYHeadRot(yaw); yBodyRot = yaw;
        for (var p : players) {
            if (prey(p) && distanceTo(p) <= AlanreyesBalance.P4_OBJECT_TRIGGER && clearLine(p)) { spring(p); return; }
        }
        if (modeTicks >= AlanreyesBalance.P4_OBJECT_MOVE && !watched && level() instanceof ServerLevel server) {
            var quarry = quarryPlayer(players);
            var where = quarry == null ? Optional.<SapofuerteTracker.Location>empty() : SapofuerteTracker.of(quarry);
            if (quarry == null || where.isEmpty()) { vanish(); return; }
            var spot = AlanreyesDirector.spot(server, where.get().site(), stalkLevel, quarry, players,
                    AlanreyesBalance.P4_OBJECT_MIN, AlanreyesBalance.P4_OBJECT_MAX, false);
            modeTicks = 0;
            if (spot == null) return;
            moveTo(spot.x, spot.y, spot.z, random.nextInt(4) * 90F, 0);
            settle();
        }
    }
    /** The screamer: the thing bursts into him, he shrieks and is on their face before they know it. */
    private void spring(ServerPlayer prey) {
        hunted = prey.getUUID();
        entityData.set(THING, 0);
        refreshDimensions();
        setMode(Mode.POUNCE);
        transform();
        closest = Double.MAX_VALUE; stall = 0; leapCooldown = 0;
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 3F, 0.55F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 2F, 0.8F);
        // Out of the thing he scuttles at them along the floor (no jump).
        var to = prey.position().subtract(position());
        var flat = new Vec3(to.x, 0, to.z);
        if (flat.lengthSqr() > 1.0E-4) setDeltaMovement(flat.normalize().scale(0.5).add(0, getDeltaMovement().y, 0));
        hasImpulse = true;
    }

    /**
     * The trap chest: whoever opens (or hits) the thing he pretends to be has him on their face at once, shrieking:
     * the jumpscare. Also the real chests of Piso 4 when he ambushes from inside one.
     */
    public void jumpscare(ServerPlayer prey) {
        hunted = prey.getUUID();
        entityData.set(THING, 0);
        refreshDimensions();
        transform();
        var look = Vec3.directionFromRotation(0, prey.getYRot());
        moveTo(prey.getX() + look.x * 0.85, prey.getY(), prey.getZ() + look.z * 0.85, prey.getYRot() + 180, 0);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 3F, 0.55F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 2F, 0.8F);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.CHEST_OPEN, SoundSource.HOSTILE, 1.5F, 0.5F);
        sting(prey);
    }

    // ------------------------------------------------------------------ Piso 4: running past
    /** Seen for a moment: as himself, crawling fast from one side to the other, and then he is gone. */
    public void runBy(Vec3 to) {
        transform();
        runTo = to;
        setMode(Mode.RUN_BY);
        comeBack = -1;
    }
    private void runByTick(List<ServerPlayer> players) {
        setSprinting(true);
        if (position().distanceToSqr(runTo) < 2.5 * 2.5) {
            // Where he was going: on, away from whoever is closest, until nobody sees him.
            var near = players.stream().min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(this))).orElse(null);
            var away = near == null ? null : DefaultRandomPos.getPosAway(this, 16, 6, near.position());
            runTo = away != null ? away : position();
            getNavigation().stop();
        }
        if (modeTicks % 10 == 1 || getNavigation().isDone()) getNavigation().moveTo(runTo.x, runTo.y, runTo.z, AlanreyesBalance.P4_RUN_BY_SPEED);
        boolean clear = players.stream().allMatch(p -> p.distanceToSqr(this) > AlanreyesBalance.VANISH_CLEARANCE * AlanreyesBalance.VANISH_CLEARANCE);
        if (clear && (seen && unseen >= AlanreyesBalance.VANISH_GRACE || !watched && modeTicks >= AlanreyesBalance.P4_RUN_BY_MAX)
                || modeTicks >= AlanreyesBalance.P4_RUN_BY_MAX * 2) vanish();
    }
    /** Opening the "chest" is a bad idea. */
    @Override protected net.minecraft.world.InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (mode == Mode.HIDE && player instanceof ServerPlayer sp && prey(sp)) { jumpscare(sp); return net.minecraft.world.InteractionResult.SUCCESS; }
        return super.mobInteract(player, hand);
    }
    @Override public EntityDimensions getDimensions(Pose pose) {
        return entityData.get(THING) > 0 ? EntityDimensions.fixed(0.9F, 0.9F) : super.getDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (THING.equals(key)) refreshDimensions();
    }
    // ------------------------------------------------------------------ Piso 4: breaking what they put up
    /**
     * When he cannot get closer, a block the players put between him and his prey is broken like a player mines it
     * (cracks, swings, the block's sound, and it drops). Never one of the dungeon's own. True while busy with one.
     */
    private boolean dig(ServerPlayer prey) {
        if (!savage() || !(level() instanceof ServerLevel server)) return false;
        if (digging != null && !SapofuerteProtection.placedByPlayer(server, digging, server.getBlockState(digging))) stopDigging();
        if (digging == null) {
            if (stall < AlanreyesBalance.P4_DIG_AFTER || (digging = obstacle(server, prey)) == null) return false;
            digProgress = 0;
        }
        var state = server.getBlockState(digging);
        getNavigation().stop();
        getLookControl().setLookAt(Vec3.atCenterOf(digging));
        int needed = revealed ? AlanreyesBalance.P4_DIG_TRUE : AlanreyesBalance.P4_DIG_TICKS;
        if (digProgress++ % 4 == 0) {
            swing(InteractionHand.MAIN_HAND);
            var sound = state.getSoundType(server, digging, this);
            server.playSound(null, digging, sound.getHitSound(), SoundSource.HOSTILE, (sound.getVolume() + 1) / 4, sound.getPitch() * 0.6F);
        }
        server.destroyBlockProgress(getId(), digging, Math.min(9, digProgress * 10 / needed));
        if (digProgress >= needed) {
            server.destroyBlock(digging, true, this);
            stopDigging();
            stall = 0; closest = Double.MAX_VALUE;
        }
        return true;
    }
    /** The player-placed block within his reach that stands most in the way towards the prey. */
    @Nullable private BlockPos obstacle(ServerLevel server, ServerPlayer prey) {
        double mine = distanceToSqr(prey);
        var eye = getEyePosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(blockPosition().offset(-2, -1, -2), blockPosition().offset(2, 2, 2))) {
            var c = Vec3.atCenterOf(pos);
            if (c.distanceToSqr(eye) > 3.2 * 3.2 || c.distanceToSqr(prey.position()) >= mine) continue;
            if (!SapofuerteProtection.placedByPlayer(server, pos, server.getBlockState(pos))) continue;
            double score = c.distanceToSqr(position()) + 0.3 * c.distanceToSqr(prey.position());
            if (score < bestScore) { bestScore = score; best = pos.immutable(); }
        }
        return best;
    }
    private void stopDigging() {
        if (digging != null && level() instanceof ServerLevel server) server.destroyBlockProgress(getId(), digging, -1);
        digging = null; digProgress = 0;
    }

    /** Reappears in a corridor a few blocks behind the quarry that nobody can see (the shapeshifter's shortcut). */
    private void cutIn(ServerPlayer prey, List<ServerPlayer> players) {
        stall = 0;
        var where = SapofuerteTracker.of(prey);
        if (where.isEmpty() || !(level() instanceof ServerLevel server)) return;
        var spot = AlanreyesDirector.spot(server, where.get().site(), stalkLevel, prey, players,
                AlanreyesBalance.CUT_IN_MIN, AlanreyesBalance.CUT_IN_MAX, true);
        if (spot == null) return;
        getNavigation().stop();
        moveTo(spot.x, spot.y, spot.z, getYRot(), getXRot());
        closest = Double.MAX_VALUE;
    }

    /**
     * Piso 3: the group will not split, so the maze splits it. Every few seconds a piston door shuts between the
     * one he wants (the farthest from the others) and the rest.
     */
    private void splitUp(List<ServerPlayer> floor, List<ServerPlayer> players) {
        if (!fierce() || --splitCooldown > 0 || floor.size() < 2 || !(level() instanceof ServerLevel server)) return;
        splitCooldown = AlanreyesBalance.P3_SPLIT_EVERY;
        var where = SapofuerteTracker.of(floor.get(0));
        if (where.isEmpty()) return;
        net.smartgo.smartcraft.worldgen.SapofuerteDoors.close(server, where.get().site(), floor);
    }

    /** Piso 3, his maze: fiercer and quicker. */
    private boolean fierce() { return stalkLevel == SapofuerteCocoonChamber.LEVEL; }
    /** Piso 4: there he shows his true form. */
    private boolean savage() { return stalkLevel == SapofuerteCocoonChamber.LEVEL + 1; }
    /** Piso 3 and deeper: Piso 3's quicker timings, and a wall between friends counts. */
    private boolean deep() { return stalkLevel >= SapofuerteCocoonChamber.LEVEL; }
    private int returnDelay() {
        int min = deep() ? AlanreyesBalance.P3_RETURN_MIN : AlanreyesBalance.RETURN_MIN, max = deep() ? AlanreyesBalance.P3_RETURN_MAX : AlanreyesBalance.RETURN_MAX;
        return min + random.nextInt(max - min + 1);
    }
    /** The one he is creeping up on (server), while sneaking. */
    @Nullable public UUID hunted() { return mode == Mode.SNEAK || mode == Mode.DUMB || mode == Mode.CHARGE || mode == Mode.REVEAL || mode == Mode.POUNCE ? hunted : null; }

    /** The chest ambush: the same grab, but face to face, in front of them. */
    public void ambush(ServerPlayer prey) {
        grab(prey);
        frontal = true;
        playSound(SoundEvents.CHEST_CLOSE, 1, 0.6F);
    }

    /** Grabs them from behind: they cannot move; they mash space to break free. */
    public void grab(ServerPlayer prey) {
        setMode(Mode.GRAB);
        held = prey; grabbed = true; pending = 0;
        entityData.set(HELD, prey.getId());
        entityData.set(GRIP, 0F);
        Darkgo.root(prey, true);
        if (unfair && level() instanceof ServerLevel server) blackout(server, prey);
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.8F);
        playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1, 0.6F);
    }
    /** Unfair: the others close by suddenly see nothing for a few seconds, just as he takes their friend. */
    private void blackout(ServerLevel server, ServerPlayer prey) {
        for (var other : SapofuerteTracker.playersIn(server, site)) {
            if (other == prey || other.distanceToSqr(prey) > 16 * 16) continue;
            other.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, AlanreyesBalance.BLACKOUT_TICKS, 0, false, false, false));
            other.addEffect(new MobEffectInstance(MobEffects.DARKNESS, AlanreyesBalance.BLACKOUT_TICKS + 40, 0, false, false, false));
        }
    }
    /** A space press from the held player's client. */
    public void grabPress(ServerPlayer player, int count) {
        if (mode != Mode.GRAB || player != held || count <= 0) return;
        pending = Math.min(pending + Math.min(count, AlanreyesBalance.GRIP_MAX_PRESSES), AlanreyesBalance.GRIP_MAX_PRESSES * 2);
    }
    private void grabTick() {
        if (held == null || !valid(held)) { release(); threat = position(); setMode(Mode.FLEE); return; }
        // Right behind them, facing where they face; or, after a chest ambush, right in front of them, face to face; or,
        // in his true form, clinging to their face, his mouth at theirs (fixed where he landed: their camera is turned to him).
        var look = stinging ? Vec3.directionFromRotation(0, pinYaw) : flatLook(held);
        var at = stinging ? held.position().add(look.scale(0.85)) : frontal ? held.position().add(look.scale(0.6)) : held.position().subtract(look.scale(0.55));
        float yaw = stinging ? pinYaw + 180 : frontal ? held.getYRot() + 180 : held.getYRot();
        moveTo(at.x, held.getY() + (stinging ? 0.45 : 0), at.z, yaw, 0);
        setYHeadRot(yaw); yBodyRot = yaw;
        setDeltaMovement(Vec3.ZERO);
        held.setDeltaMovement(0, Math.min(0, held.getDeltaMovement().y), 0);
        float grip = entityData.get(GRIP) + pending * AlanreyesBalance.GRIP_PRESS
                - (AlanreyesBalance.GRIP_PULL + AlanreyesBalance.GRIP_PULL_GROWTH * modeTicks) * AlanreyesBalance.gripScale(stalkLevel);
        pending = 0;
        grip = Mth.clamp(grip, -1, 1);
        entityData.set(GRIP, grip);
        if (modeTicks % 10 == 0) playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.6F, 0.7F + 0.2F * (grip + 1));
        if (grip >= 1) escaped();
        else if (grip <= -1 || modeTicks >= AlanreyesBalance.GRAB_MAX) {
            if (stinging) inject(held); else if (stalkLevel == SapofuerteCocoonChamber.LEVEL) cocoon(held); else faint(held);
        }
    }
    /** They broke free: he stumbles back (thrown off their face) and runs. */
    private void escaped() {
        var from = held;
        boolean thrown = stinging;
        release();
        if (thrown) playSound(SoundEvents.SILVERFISH_HURT, 1.5F, 0.6F);
        var back = position().subtract(from.position()).multiply(1, 0, 1);
        if (back.lengthSqr() > 1.0E-4) setDeltaMovement(back.normalize().scale(0.5).add(0, 0.25, 0));
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 1.2F);
        threat = from.position();
        setMode(Mode.FLEE);
    }
    /** They lost: everything goes black and blurry, and when they come to, something is missing. */
    public void faint(ServerPlayer prey) { faint(prey, true); }
    private void faint(ServerPlayer prey, boolean rob) {
        release();
        prey.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, AlanreyesBalance.FAINT_TICKS + 20, 0, false, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.CONFUSION, AlanreyesBalance.FAINT_TICKS + 80, 0, false, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, AlanreyesBalance.FAINT_TICKS, 6, false, false, false));
        prey.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, AlanreyesBalance.FAINT_TICKS, 4, false, false, false));
        prey.displayClientMessage(Component.literal("Todo se vuelve negro...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        prey.level().playSound(null, prey.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.7F, 0.6F);
        if (rob) loot = steal(prey, random);
        threat = prey.position();
        setMode(Mode.FLEE);
    }
    /**
     * Piso 3: they lose and wake up wrapped in silk in the Capullera, with its spawners already working. Nothing is
     * stolen. If the chamber cannot be readied, the Piso 2 faint instead.
     */
    public void cocoon(ServerPlayer prey) {
        release();
        var site = SapofuerteCocoonChamber.siteOf(prey);
        prey.level().playSound(null, prey.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.7F, 0.6F);
        if (site == null || !SapofuerteCocoonChamber.imprison((ServerLevel) level(), site, prey)) { faint(prey); return; }
        threat = position();
        setMode(Mode.FLEE);
    }
    private void release() {
        if (held != null) Darkgo.root(held, false);
        held = null; pending = 0; frontal = false;
        if (stinging) { stinging = false; setNoGravity(false); }
        entityData.set(ATTACK, NONE);
        entityData.set(HELD, -1);
        entityData.set(GRIP, 0F);
    }

    /** Running (sprinting, hopping) or walking away from the threat, until nobody looks and he is gone. */
    private void runTick(boolean fleeing) {
        setSprinting(fleeing);
        if (getNavigation().isDone() || modeTicks % 20 == 1) {
            var away = DefaultRandomPos.getPosAway(this, 16, 6, threat);
            if (away != null) getNavigation().moveTo(away.x, away.y, away.z, fleeing ? AlanreyesBalance.FLEE_SPEED : 1.0);
        }
        if (fleeing && !revealed && onGround() && getNavigation().isInProgress() && random.nextInt(40) == 0) getJumpControl().jump();
    }

    // ------------------------------------------------------------------ eating like a player
    /** Takes the food in hand (the weapon goes away) and eats it: sounds, crumbs, then a burp and health back. */
    private void eat() {
        putAway = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, food.split(1));
        eating = true;
        getNavigation().stop();
        startUsingItem(InteractionHand.MAIN_HAND);
    }
    private void stopEating() {
        if (!eating) return;
        if (isUsingItem()) stopUsingItem();
        setItemSlot(EquipmentSlot.MAINHAND, putAway);
        putAway = ItemStack.EMPTY; eating = false;
    }
    @Override protected void completeUsingItem() {
        var eaten = getUseItem().copy();
        super.completeUsingItem();
        var properties = eaten.getFoodProperties(this);
        if (properties != null) {
            heal(properties.getNutrition() * AlanreyesBalance.HEAL_PER_NUTRITION);
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, random.nextFloat() * 0.1F + 0.9F);
        }
        setItemSlot(EquipmentSlot.MAINHAND, putAway);
        putAway = ItemStack.EMPTY; eating = false;
        eatCooldown = AlanreyesBalance.EAT_COOLDOWN;
    }

    // ------------------------------------------------------------------ fighting like a player
    /** Ticks between two full-strength blows with what he holds (20 / attack speed, like a player). */
    public int attackCooldown() { return Mth.ceil(20 / Math.max(0.5, getAttributeValue(Attributes.ATTACK_SPEED))); }

    /** A blow like a player's: weapon damage and enchantments, half again when falling (a critical hit). */
    public void strike(LivingEntity foe, boolean crit) {
        swing(InteractionHand.MAIN_HAND);
        var weapon = getMainHandItem();
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE)
                + net.minecraft.world.item.enchantment.EnchantmentHelper.getDamageBonus(weapon, foe.getMobType());
        if (crit) damage *= 1.5F;
        if (!foe.hurt(damageSources().mobAttack(this), damage)) return;
        float knock = 0.4F + net.minecraft.world.item.enchantment.EnchantmentHelper.getKnockbackBonus(this) * 0.5F;
        foe.knockback(knock, Mth.sin(getYRot() * Mth.DEG_TO_RAD), -Mth.cos(getYRot() * Mth.DEG_TO_RAD));
        int fire = net.minecraft.world.item.enchantment.EnchantmentHelper.getFireAspect(this);
        if (fire > 0) foe.setSecondsOnFire(fire * 4);
        if (level() instanceof ServerLevel server && crit)
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, foe.getX(), foe.getY(0.5), foe.getZ(), 12, 0.3, 0.3, 0.3, 0.3);
        level().playSound(null, getX(), getY(), getZ(), crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS, 1, 1);
    }

    // ------------------------------------------------------------------ helpers
    @Nullable private ServerPlayer quarryPlayer(List<ServerPlayer> players) {
        return quarry == null ? null : players.stream().filter(p -> p.getUUID().equals(quarry)).findFirst().orElse(null);
    }
    private ServerPlayer nearest(List<ServerPlayer> players) { return Collections.min(players, Comparator.comparingDouble(this::distanceToSqr)); }
    private boolean valid(ServerPlayer p) { return p.isAlive() && !p.isRemoved() && !p.hasDisconnected() && p.level() == level() && !p.isSpectator(); }
    /**
     * Nobody else within ALONE_RADIUS. On Piso 3 a wall counts: a friend close by but behind a wall or a shut door
     * cannot help, so the quarry is alone.
     */
    private boolean alone(ServerPlayer prey, List<ServerPlayer> players) {
        double r = AlanreyesBalance.ALONE_RADIUS;
        return players.stream().noneMatch(p -> p != prey && p.distanceToSqr(prey) < r * r && (!deep() || inSight(p, prey)));
    }
    private static boolean inSight(ServerPlayer a, ServerPlayer b) {
        return a.level().clip(new ClipContext(a.getEyePosition(), b.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a))
                .getType() == HitResult.Type.MISS;
    }
    private static Vec3 flatLook(Player p) { return Vec3.directionFromRotation(0, p.getYRot()); }

    /** A whole stack from the player's inventory (main inventory and hotbar), taken at random. */
    public static ItemStack steal(Player player, net.minecraft.util.RandomSource random) {
        var items = player.getInventory().items;
        List<Integer> full = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) if (!items.get(i).isEmpty()) full.add(i);
        if (full.isEmpty()) return ItemStack.EMPTY;
        int slot = full.get(random.nextInt(full.size()));
        var stack = items.get(slot);
        items.set(slot, ItemStack.EMPTY);
        player.getInventory().setChanged();
        return stack;
    }
    /** Puts the stolen stack in the nearest chest with a free slot; false if there is none (then it is lost). */
    public static boolean hide(ServerLevel level, BlockPos around, ItemStack stack) {
        if (stack.isEmpty()) return true;
        int r = AlanreyesBalance.HIDE_RADIUS;
        List<BlockPos> chests = new ArrayList<>();
        for (var pos : BlockPos.betweenClosed(around.offset(-r, -4, -r), around.offset(r, 4, r)))
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ChestBlockEntity) chests.add(pos.immutable());
        chests.sort(Comparator.comparingDouble(p -> p.distSqr(around)));
        for (var pos : chests) {
            var chest = (ChestBlockEntity) level.getBlockEntity(pos);
            for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).isEmpty()) {
                chest.setItem(i, stack);
                chest.setChanged();
                return true;
            }
        }
        return false;
    }

    /** Gone without a trace: no particles, no sound, no drops. What he stole goes into a chest nearby. */
    public void vanish() {
        release();
        if (!loot.isEmpty() && level() instanceof ServerLevel server) { hide(server, blockPosition(), loot); loot = ItemStack.EMPTY; }
        if (comeBack >= 0 && stalkLevel >= 0) AlanreyesDirector.comeBack(site, stalkLevel, comeBack);
        discard();
    }

    /**
     * Whether the player can see any part of a body of this height standing at feet: nine points (head, chest, feet;
     * left, middle, right) checked against a wide field of view and the blocks in between. Strict on purpose: he must
     * never be seen appearing or vanishing.
     */
    public static boolean sees(ServerPlayer player, Vec3 feet, double height) {
        Vec3 eye = player.getEyePosition(), view = player.getViewVector(1);
        Vec3 flat = new Vec3(feet.x - eye.x, 0, feet.z - eye.z);
        if (flat.lengthSqr() < 1.0E-4) return true;
        Vec3 side = new Vec3(-flat.z, 0, flat.x).normalize().scale(0.35);
        for (double h : new double[] {height * 0.95, height * 0.55, 0.15}) for (int k = -1; k <= 1; k++) {
            Vec3 target = feet.add(side.scale(k)).add(0, h, 0), to = target.subtract(eye);
            double distance = to.length();
            if (distance > AlanreyesBalance.SIGHT_DISTANCE) continue;
            if (distance < 2) return true;
            if (view.dot(to.scale(1 / distance)) < AlanreyesBalance.SIGHT_COSINE) continue;
            var hit = player.level().clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /**
     * In the maze he takes a blow like a player (he flinches, it hurts) but never dies; then he runs (Piso 4: see
     * {@link #standGround}). The player he is
     * holding cannot hit him; anyone else breaks the hold.
     */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || stalkLevel < 0) return super.hurt(source, amount);
        var by = source.getEntity();
        if (mode == Mode.GRAB && by != null && by == held) return false;
        boolean hit = super.hurt(source, Math.max(0, Math.min(amount, getHealth() - AlanreyesBalance.MIN_HEALTH)));
        if (savage() && by instanceof ServerPlayer player) { standGround(player); return hit; }
        if (by instanceof Player player && mode != Mode.FLEE) {
            release();
            threat = player.position();
            comeBack = -1;
            setMode(Mode.FLEE);
        } else if (by instanceof Player player) threat = player.position();
        return hit;
    }

    /**
     * Piso 4: he takes the blows and does not run. Hitting him gives him away: he shows his true form and goes for
     * whoever hit him. A friend hitting him while he is on someone's face helps them throw him off (and, if he was
     * still disguised, holding them from behind, he turns on their face right there). Once running, he keeps running.
     */
    private void standGround(ServerPlayer by) {
        switch (mode) {
            case GRAB -> {
                if (held == null) return;
                entityData.set(GRIP, Math.min(1, grip() + AlanreyesBalance.P4_FRIEND_HELP));
                if (!stinging) pin(held);
            }
            case HIDE -> { if (prey(by)) jumpscare(by); }
            case ACT, SNEAK, LEAVE -> { if (prey(by)) reveal(by); }
            case FLEE -> { if (!revealed && prey(by)) reveal(by); }
            default -> {} // rearing up or rushing: he shrugs it off
        }
    }

    @Override public void remove(RemovalReason reason) { release(); stopDigging(); super.remove(reason); }
    /** Holding someone he does not shove them around. */
    @Override public boolean isPushable() { return entityData.get(HELD) < 0 && entityData.get(THING) == 0 && super.isPushable(); }
    @Override protected void doPush(Entity entity) { if (entityData.get(HELD) < 0) super.doPush(entity); }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean shouldBeSaved() { return stalkLevel < 0 && super.shouldBeSaved(); }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canBeLeashed(Player player) { return false; }
    @Override protected boolean shouldDropLoot() { return false; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }
    @Override protected SoundEvent getAmbientSound() { return null; }

    // ------------------------------------------------------------------ fighting
    /**
     * Not toe to toe: he walks in, and when his weapon is ready he jumps and hits on the way down (a critical hit), then
     * backs off facing the mob until the weapon has recovered, and goes in again.
     */
    static final class FightGoal extends Goal {
        private final Alanreyes alan;
        @Nullable private LivingEntity foe;
        private enum Step { CLOSE_IN, JUMPED, BACK_OFF }
        private Step step = Step.CLOSE_IN;
        private int ready, ticks, recover;
        private float strafe;
        FightGoal(Alanreyes alan) { this.alan = alan; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP)); }
        @Override public boolean canUse() {
            foe = alan.getTarget();
            return foe != null && foe.isAlive() && !alan.isUsingItem();
        }
        @Override public boolean canContinueToUse() {
            return foe != null && foe.isAlive() && foe == alan.getTarget() && alan.distanceToSqr(foe) < 24 * 24;
        }
        @Override public void start() { step = Step.CLOSE_IN; ticks = 0; }
        @Override public void stop() { foe = null; alan.getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            if (foe == null) return;
            alan.getLookControl().setLookAt(foe, 30, 30);
            ticks++; if (ready > 0) ready--;
            double d = alan.distanceTo(foe);
            switch (step) {
                case CLOSE_IN -> {
                    if (d > AlanreyesBalance.REACH - 0.5) { if (ticks % 5 == 1 || alan.getNavigation().isDone()) alan.getNavigation().moveTo(foe, 1.1); }
                    else alan.getNavigation().stop();
                    if (ready > 0 || d > AlanreyesBalance.REACH + 0.3) return;
                    if (alan.onGround() && alan.random.nextFloat() < AlanreyesBalance.CRIT_CHANCE) { alan.getJumpControl().jump(); go(Step.JUMPED); }
                    else hit(false);
                }
                case JUMPED -> {
                    alan.getNavigation().moveTo(foe, 1.1);
                    if (!alan.onGround() && alan.getDeltaMovement().y < 0 && d <= AlanreyesBalance.REACH + 0.3) hit(true);
                    else if (ticks > 14) { if (d <= AlanreyesBalance.REACH + 0.3) hit(false); else go(Step.CLOSE_IN); }
                }
                case BACK_OFF -> {
                    // Backpedalling, eyes on the mob the whole time (not turning his back), drifting a little sideways.
                    alan.getNavigation().stop();
                    float yaw = (float) (Mth.atan2(foe.getZ() - alan.getZ(), foe.getX() - alan.getX()) * Mth.RAD_TO_DEG) - 90;
                    alan.setYRot(yaw); alan.yBodyRot = yaw; alan.setYHeadRot(yaw);
                    if (d < AlanreyesBalance.REACH + AlanreyesBalance.BACK_OFF) alan.getMoveControl().strafe(-0.7F, strafe);
                    else alan.getMoveControl().strafe(0, strafe * 0.5F);
                    if (ticks >= recover) go(Step.CLOSE_IN);
                }
            }
        }
        private void hit(boolean crit) {
            alan.strike(foe, crit);
            ready = alan.attackCooldown();
            recover = ready + alan.random.nextInt(10);
            strafe = (alan.random.nextBoolean() ? 1 : -1) * (0.15F + alan.random.nextFloat() * 0.25F);
            go(Step.BACK_OFF);
        }
        private void go(Step next) { step = next; ticks = 0; }
    }

    // ------------------------------------------------------------------ tagging along
    /** Like a teammate: once he has been seen, he sometimes walks along with the nearest player, a few blocks away. */
    static final class TagAlongGoal extends Goal {
        private final Alanreyes alan;
        @Nullable private Player buddy;
        private int time;
        TagAlongGoal(Alanreyes alan) { this.alan = alan; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            if (!alan.seen || alan.getTarget() != null || alan.random.nextInt(200) != 0) return false;
            buddy = alan.level().getNearestPlayer(alan, 20);
            return buddy != null && !buddy.isSpectator();
        }
        @Override public void start() { time = 200 + alan.random.nextInt(200); }
        @Override public boolean canContinueToUse() { return buddy != null && buddy.isAlive() && time > 0 && alan.getTarget() == null && alan.distanceToSqr(buddy) < 24 * 24; }
        @Override public void stop() { buddy = null; alan.getNavigation().stop(); }
        @Override public void tick() {
            if (buddy == null) return;
            time--;
            alan.getLookControl().setLookAt(buddy, 20, 20);
            double d = alan.distanceToSqr(buddy);
            if (d > 5 * 5 && (alan.getNavigation().isDone() || time % 10 == 0)) alan.getNavigation().moveTo(buddy, d > 10 * 10 ? 1.3 : 1.0);
            else if (d < 3 * 3) alan.getNavigation().stop();
        }
    }

    // ------------------------------------------------------------------ chest scene
    /** Walks to a chest nearby, opens it, rummages (arm swings) and closes it, like a player looting. */
    static final class ChestGoal extends Goal {
        private final Alanreyes alan;
        private final Set<BlockPos> visited = new HashSet<>();
        @Nullable private BlockPos chest;
        private int open, cooldown;
        /** Look for a chest right away, even one already opened. */
        void now() { cooldown = 0; visited.clear(); }
        ChestGoal(Alanreyes alan) { this.alan = alan; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() {
            if (alan.getTarget() != null || --cooldown > 0) return false;
            cooldown = 40;
            chest = find();
            return chest != null;
        }
        @Override public boolean canContinueToUse() { return chest != null && alan.getTarget() == null && alan.level().getBlockState(chest).is(Blocks.CHEST); }
        @Override public void start() { open = 0; alan.getNavigation().moveTo(chest.getX() + 0.5, chest.getY(), chest.getZ() + 0.5, 1.0); }
        @Override public void tick() {
            // The selector can tick a goal once more in the same tick after it finished (chest already cleared).
            if (chest == null) return;
            alan.getLookControl().setLookAt(Vec3.atCenterOf(chest));
            if (open == 0 && alan.distanceToSqr(Vec3.atCenterOf(chest)) > 2.6 * 2.6) {
                if (alan.getNavigation().isDone()) alan.getNavigation().moveTo(chest.getX() + 0.5, chest.getY(), chest.getZ() + 0.5, 1.0);
                return;
            }
            alan.getNavigation().stop();
            if (open == 0) toggle(true);
            open++;
            if (open % 10 == 5) alan.swing(InteractionHand.MAIN_HAND);
            if (open >= AlanreyesBalance.CHEST_OPEN_TICKS) { toggle(false); visited.add(chest); chest = null; }
        }
        @Override public void stop() { if (chest != null && open > 0) toggle(false); chest = null; open = 0; }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        private void toggle(boolean opening) {
            var level = alan.level();
            level.blockEvent(chest, Blocks.CHEST, 1, opening ? 1 : 0);
            level.playSound(null, chest, opening ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F,
                    level.random.nextFloat() * 0.1F + 0.9F);
        }

        @Nullable private BlockPos find() {
            var origin = alan.blockPosition(); int r = AlanreyesBalance.CHEST_RADIUS;
            BlockPos best = null; double bestDistance = Double.MAX_VALUE;
            for (var pos : BlockPos.betweenClosed(origin.offset(-r, -2, -r), origin.offset(r, 2, r))) {
                if (!alan.level().isLoaded(pos) || visited.contains(pos) || !(alan.level().getBlockState(pos).getBlock() instanceof ChestBlock)) continue;
                double d = pos.distSqr(origin);
                if (d < bestDistance) { bestDistance = d; best = pos.immutable(); }
            }
            return best;
        }
    }
}

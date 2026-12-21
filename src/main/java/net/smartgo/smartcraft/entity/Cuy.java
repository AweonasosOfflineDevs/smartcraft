package net.smartgo.smartcraft.entity;

import java.util.EnumSet;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

/**
 * The cuy (guinea pig): a small Overworld animal in six coats (only the texture changes, see textures/models/cuy_variantes).
 * Wild ones are shy: they keep away from players unless the player holds seeds. Seeds tame it (one in three), heal it
 * and breed it. A tame cuy follows its owner and sits on command (use with an empty hand); sneak-use with an empty hand
 * pets it. Cuy things, now and then (more often near its owner): popcorn (happy little jumps), rolling over, zoomies
 * (a mad dash around) and nibbling. Drops cuy meat.
 */
public class Cuy extends TamableAnimal {
    public enum Variant {
        GRIS(5), CHOCOLATE(5), NEGRO(4), ALBINO(3), TRICOLOR(2), DORADO(1);
        /** Spawn weight: the golden coat is the rarest. */
        public final int weight;
        Variant(int weight) { this.weight = weight; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
        static Variant random(RandomSource random) {
            int total = 0;
            for (Variant v : values()) total += v.weight;
            int pick = random.nextInt(total);
            for (Variant v : values()) if ((pick -= v.weight) < 0) return v;
            return GRIS;
        }
    }
    /** What it is doing, for the renderer (and the duration, in ticks). */
    public enum Action {
        NONE(0), POPCORN(14), ROLL(22), ZOOMIES(70), NIBBLE(34);
        public final int ticks;
        Action(int ticks) { this.ticks = ticks; }
    }
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(Cuy.class, EntityDataSerializers.INT);
    /** (play counter << 4) | Action ordinal: the counter makes the same action twice in a row start again. */
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Cuy.class, EntityDataSerializers.INT);
    private static final Ingredient SEEDS = Ingredient.of(Tags.Items.SEEDS);
    private int actionCounter, actionTicks, clientActionStart;

    public Cuy(EntityType<? extends TamableAnimal> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, CuyBalance.MOVEMENT_SPEED).add(Attributes.FOLLOW_RANGE, 16);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(VARIANT, 0);
        entityData.define(ACTION, 0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.6));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new ActionGoal());
        goalSelector.addGoal(4, new BreedGoal(this, 1));
        goalSelector.addGoal(5, new TemptGoal(this, 1.1, SEEDS, false));
        // Wild ones are shy (unless you bring seeds).
        goalSelector.addGoal(6, new AvoidEntityGoal<>(this, Player.class, 6, 1.1, 1.45,
                e -> !isTame() && e instanceof Player p && !p.isSpectator() && !p.isCreative() && !SEEDS.test(p.getMainHandItem()) && !SEEDS.test(p.getOffhandItem())));
        goalSelector.addGoal(7, new FollowOwnerGoal(this, 1.2, 6, 2, false));
        goalSelector.addGoal(8, new FollowParentGoal(this, 1.2));
        goalSelector.addGoal(9, new WaterAvoidingRandomStrollGoal(this, 1));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(11, new RandomLookAroundGoal(this));
    }

    // ---------------------------------------------------------------- variant
    public Variant variant() { return Variant.values()[Mth.clamp(entityData.get(VARIANT), 0, Variant.values().length - 1)]; }
    public void setVariant(Variant v) { entityData.set(VARIANT, v.ordinal()); }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data, CompoundTag tag) {
        setVariant(Variant.random(random));
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); tag.putString("Variant", variant().id()); }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Variant v : Variant.values()) if (v.id().equals(tag.getString("Variant"))) setVariant(v);
    }

    // ---------------------------------------------------------------- actions (popcorn, roll, zoomies, nibble)
    public Action action() { return Action.values()[Mth.clamp(entityData.get(ACTION) & 15, 0, Action.values().length - 1)]; }
    /** Client: ticks since the current action started. */
    public float actionTime(float partial) { return tickCount - clientActionStart + partial; }
    public void startAction(Action action) {
        actionTicks = action.ticks;
        entityData.set(ACTION, action == Action.NONE ? 0 : (++actionCounter & 0xFFFFFF) << 4 | action.ordinal());
        switch (action) {
            case POPCORN -> { if (onGround()) setDeltaMovement(getDeltaMovement().add(0, .42, 0)); squeak(1.3F); }
            case ZOOMIES -> squeak(1.1F);
            case ROLL -> getNavigation().stop();
            default -> {}
        }
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key)) clientActionStart = tickCount;
    }
    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide || action() == Action.NONE) return;
        // Popcorn: a few hops in a row.
        if (action() == Action.POPCORN && actionTicks == 7 && onGround()) setDeltaMovement(getDeltaMovement().add(0, .32, 0));
        if (--actionTicks <= 0) startAction(Action.NONE);
    }
    private void squeak(float volume) { playSound(SoundEvents.BAT_AMBIENT, .35F * volume, 1.35F + random.nextFloat() * .3F); }

    /** Picks a cuy thing to do now and then: more often when its owner is near, never while sitting or scared. */
    private final class ActionGoal extends Goal {
        private Vec3 dash;
        ActionGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP)); }
        @Override public boolean canUse() {
            if (isOrderedToSit() || !onGround() || isInWater() || getLastHurtByMob() != null || isInLove()) return false;
            LivingEntity owner = getOwner();
            boolean happy = owner != null && distanceToSqr(owner) < 64;
            return random.nextInt(happy ? CuyBalance.ACTION_CHANCE_HAPPY : CuyBalance.ACTION_CHANCE) == 0;
        }
        @Override public boolean canContinueToUse() { return action() != Action.NONE && !isOrderedToSit(); }
        @Override public void start() {
            int pick = random.nextInt(10);
            Action a = pick < 4 ? Action.POPCORN : pick < 6 ? Action.NIBBLE : pick < 8 ? Action.ROLL : Action.ZOOMIES;
            startAction(a);
            dash = null;
        }
        @Override public void stop() { if (action() != Action.NONE) startAction(Action.NONE); getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            switch (action()) {
                case ZOOMIES -> {
                    // A mad dash from spot to spot, squeaking.
                    if (dash == null || getNavigation().isDone() || actionTicks % 18 == 0) {
                        dash = DefaultRandomPos.getPos(Cuy.this, 7, 2);
                        if (dash != null) getNavigation().moveTo(dash.x, dash.y, dash.z, CuyBalance.ZOOMIES_SPEED);
                    }
                    if (actionTicks % 20 == 0) squeak(.8F);
                }
                case ROLL, NIBBLE, POPCORN -> getNavigation().stop();
                default -> {}
            }
        }
    }

    // ---------------------------------------------------------------- taming, feeding, petting, sitting
    @Override public boolean isFood(ItemStack stack) { return SEEDS.test(stack); }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean seeds = SEEDS.test(stack);
        if (!isTame()) {
            if (!seeds) return super.mobInteract(player, hand);
            if (level().isClientSide) return InteractionResult.CONSUME;
            if (!player.getAbilities().instabuild) stack.shrink(1);
            playSound(SoundEvents.GENERIC_EAT, .6F, 1.6F);
            if (random.nextInt(CuyBalance.TAME_CHANCE) == 0 && !net.minecraftforge.event.ForgeEventFactory.onAnimalTame(this, player)) {
                tame(player);
                getNavigation().stop();
                setTarget(null);
                setOrderedToSit(false);
                level().broadcastEntityEvent(this, (byte)7); // hearts
                startAction(Action.POPCORN);
            } else level().broadcastEntityEvent(this, (byte)6); // smoke
            return InteractionResult.SUCCESS;
        }
        if (seeds) {
            if (getHealth() < getMaxHealth()) {
                if (level().isClientSide) return InteractionResult.CONSUME;
                if (!player.getAbilities().instabuild) stack.shrink(1);
                heal(CuyBalance.SEED_HEAL);
                playSound(SoundEvents.GENERIC_EAT, .6F, 1.6F);
                startAction(Action.NIBBLE);
                return InteractionResult.SUCCESS;
            }
            return super.mobInteract(player, hand); // breeding / growing up
        }
        if (!player.getUUID().equals(getOwnerUUID()) || !stack.isEmpty()) return super.mobInteract(player, hand);
        if (level().isClientSide) return InteractionResult.CONSUME;
        if (player.isSecondaryUseActive()) {
            // Petted: hearts, a happy squeak and popcorn.
            level().broadcastEntityEvent(this, (byte)7);
            playSound(SoundEvents.CAT_PURR, .8F, 1.7F);
            if (!isOrderedToSit()) startAction(Action.POPCORN);
            return InteractionResult.SUCCESS;
        }
        setOrderedToSit(!isOrderedToSit());
        setInSittingPose(isOrderedToSit());
        jumping = false;
        getNavigation().stop();
        if (action() != Action.NONE) startAction(Action.NONE);
        return InteractionResult.SUCCESS;
    }

    @Override public Cuy getBreedOffspring(ServerLevel level, AgeableMob partner) {
        Cuy baby = ModEntities.CUY.get().create(level);
        if (baby == null) return null;
        baby.setVariant(partner instanceof Cuy other && random.nextBoolean() ? other.variant() : variant());
        if (isTame() && getOwnerUUID() != null) { baby.setOwnerUUID(getOwnerUUID()); baby.setTame(true); }
        return baby;
    }

    // ---------------------------------------------------------------- spawning, size, sounds
    @Override protected float getStandingEyeHeight(Pose pose, EntityDimensions size) { return size.height * .7F; }
    @Override protected SoundEvent getAmbientSound() { return isOrderedToSit() && random.nextInt(3) > 0 ? null : SoundEvents.BAT_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.RABBIT_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.RABBIT_DEATH; }
    @Override protected float getSoundVolume() { return .35F; }
    @Override public float getVoicePitch() { return (isBaby() ? 1.9F : 1.5F) + (random.nextFloat() - .5F) * .2F; }
    @Override public int getAmbientSoundInterval() { return 160; }
}

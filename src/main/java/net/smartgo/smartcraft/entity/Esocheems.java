package net.smartgo.smartcraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A one-block-tall hamster that scurries, nibbles and stuffs its cheeks. Throw it anything (an item a player dropped) and
 * it runs over, grabs it with both paws, brings it to its mouth and eats it: the item is gone.
 */
public class Esocheems extends PathfinderMob {
    public static final byte EVENT_NIBBLE = 91, EVENT_STUFF = 93;
    public static final int NIBBLE_TICKS = 30, STUFF_TICKS = 80;
    private int nibble, stuff, eating;
    /** What it is holding in its paws while eating (synced so every viewer sees it). */
    private static final net.minecraft.network.syncher.EntityDataAccessor<net.minecraft.world.item.ItemStack> HELD =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Esocheems.class, net.minecraft.network.syncher.EntityDataSerializers.ITEM_STACK);
    /** The paws reach the mouth this many ticks into the feast; the item is gone then. */
    public static final int SWALLOW_TICK = 52;

    public Esocheems(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(HELD, net.minecraft.world.item.ItemStack.EMPTY); }
    public net.minecraft.world.item.ItemStack held() { return entityData.get(HELD); }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 2.1));
        goalSelector.addGoal(2, new EatThrownGoal(this));
        goalSelector.addGoal(3, new TemptGoal(this, 1.2, Ingredient.of(Items.WHEAT_SEEDS, Items.CARROT, Items.BEETROOT_SEEDS), false));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override public void tick() {
        super.tick();
        if (nibble > 0) { nibble--; }
        if (stuff > 0) { stuff--; if (!level().isClientSide) { getNavigation().stop(); } }
        if (eating > 0 && !level().isClientSide && --eating == 0) swallow();
    }

    /** 0..1 through a short nibble, or 0. */
    public float nibbleProgress(float partialTick) { return nibble > 0 ? 1 - (nibble - partialTick) / NIBBLE_TICKS : 0; }
    /** 0..1 through a long cheek-stuffing feast, or 0. */
    public float stuffProgress(float partialTick) { return stuff > 0 ? 1 - (stuff - partialTick) / STUFF_TICKS : 0; }

    @Override public void handleEntityEvent(byte id) {
        if (id == EVENT_NIBBLE) { nibble = NIBBLE_TICKS; }
        else if (id == EVENT_STUFF) { stuff = STUFF_TICKS; }
        else { super.handleEntityEvent(id); }
    }

    @Override public void playAmbientSound() {
        super.playAmbientSound();
        level().broadcastEntityEvent(this, EVENT_NIBBLE);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!stack.is(Items.WHEAT_SEEDS) && !stack.is(Items.CARROT) && !stack.is(Items.BEETROOT_SEEDS)) { return super.mobInteract(player, hand); }
        if (!level().isClientSide) {
            if (!player.getAbilities().instabuild) { stack.shrink(1); }
            heal(2);
            stuff = STUFF_TICKS;
            level().broadcastEntityEvent(this, EVENT_STUFF);
            playSound(SoundEvents.RABBIT_AMBIENT, 0.8F, 1.6F);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt) {
            stuff = 0; nibble = 0;
            // Startled, it drops what it was eating.
            if (!level().isClientSide && !held().isEmpty()) { spawnAtLocation(held().copy()); entityData.set(HELD, net.minecraft.world.item.ItemStack.EMPTY); eating = 0; }
        }
        return hurt;
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.RABBIT_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.RABBIT_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.RABBIT_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.RABBIT_JUMP, 0.12F, 1.6F); }
    /** Tiny animal, tiny squeaky voice. */
    @Override public float getVoicePitch() { return 1.35F + random.nextFloat() * 0.25F; }

    /** Takes the item into its paws and starts the feast (cheek stuffing animation). */
    void grab(net.minecraft.world.entity.item.ItemEntity item) {
        var stack = item.getItem();
        entityData.set(HELD, stack.split(1));
        if (stack.isEmpty()) item.discard(); else item.setItem(stack);
        stuff = STUFF_TICKS; eating = SWALLOW_TICK;
        level().broadcastEntityEvent(this, EVENT_STUFF);
        playSound(SoundEvents.ITEM_PICKUP, 0.4F, 1.6F);
    }
    /** Down it goes: crumbs of the item, a munch, and the item no longer exists. */
    private void swallow() {
        var stack = held();
        if (stack.isEmpty()) return;
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            var look = getLookAngle();
            server.sendParticles(new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM, stack),
                    getX() + look.x * 0.35, getY() + getBbHeight() * 0.55, getZ() + look.z * 0.35, 8, 0.1, 0.1, 0.1, 0.05);
        }
        playSound(SoundEvents.GENERIC_EAT, 0.8F, 1.5F);
        heal(1);
        entityData.set(HELD, net.minecraft.world.item.ItemStack.EMPTY);
    }

    /** Runs to an item a player threw nearby and eats it. */
    static final class EatThrownGoal extends Goal {
        private final Esocheems cheems;
        private net.minecraft.world.entity.item.ItemEntity target;
        private int cooldown;
        EatThrownGoal(Esocheems cheems) { this.cheems = cheems; setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            if (cheems.stuff > 0 || !cheems.held().isEmpty() || --cooldown > 0) return false;
            cooldown = 10;
            target = null; double best = Double.MAX_VALUE;
            for (var item : cheems.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, cheems.getBoundingBox().inflate(10, 4, 10))) {
                if (!item.isAlive() || !thrown(item) || item.isInWater()) continue;
                double d = cheems.distanceToSqr(item);
                if (d < best) { best = d; target = item; }
            }
            return target != null;
        }
        /** Thrown by someone (players set themselves as the thrower); loot from mobs and blocks has none. */
        private static boolean thrown(net.minecraft.world.entity.item.ItemEntity item) {
            return item.saveWithoutId(new net.minecraft.nbt.CompoundTag()).hasUUID("Thrower");
        }
        @Override public boolean canContinueToUse() { return target != null && target.isAlive() && cheems.held().isEmpty() && cheems.stuff == 0; }
        @Override public void start() { cheems.getNavigation().moveTo(target, 1.25); }
        @Override public void stop() { target = null; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            // The goal can tick once more in the same tick after grabbing (target already cleared).
            if (target == null || !target.isAlive()) return;
            cheems.getLookControl().setLookAt(target);
            if (cheems.distanceToSqr(target) < 1.1 * 1.1) { cheems.getNavigation().stop(); cheems.grab(target); target = null; return; }
            if (cheems.getNavigation().isDone()) cheems.getNavigation().moveTo(target, 1.25);
        }
    }
}

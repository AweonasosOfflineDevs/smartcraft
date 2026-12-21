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

/** A sheep that walks on two legs like a person, about as tall as Steve. */
public class Esocristian extends PathfinderMob {
    /** Client-side reaction timers, started by entity events so every viewer sees them. */
    public static final byte EVENT_BLEAT = 90, EVENT_DANCE = 92;
    public static final int BLEAT_TICKS = 20, DANCE_TICKS = 70;
    private int bleat, dance;

    public Esocristian(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.8));
        goalSelector.addGoal(2, new TemptGoal(this, 1.1, Ingredient.of(Items.WHEAT), false));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override public void tick() {
        super.tick();
        if (bleat > 0) { bleat--; }
        if (dance > 0) { dance--; if (!level().isClientSide) { getNavigation().stop(); } }
    }

    /** 0..1 through the current bleat, or 0. */
    public float bleatProgress(float partialTick) { return bleat > 0 ? 1 - (bleat - partialTick) / BLEAT_TICKS : 0; }
    /** Ticks into the happy dance, or -1 when not dancing. */
    public float danceTime(float partialTick) { return dance > 0 ? DANCE_TICKS - dance + partialTick : -1; }

    @Override public void handleEntityEvent(byte id) {
        if (id == EVENT_BLEAT) { bleat = BLEAT_TICKS; }
        else if (id == EVENT_DANCE) { dance = DANCE_TICKS; }
        else { super.handleEntityEvent(id); }
    }

    @Override public void playAmbientSound() {
        super.playAmbientSound();
        level().broadcastEntityEvent(this, EVENT_BLEAT);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!stack.is(Items.WHEAT)) { return super.mobInteract(player, hand); }
        if (!level().isClientSide) {
            if (!player.getAbilities().instabuild) { stack.shrink(1); }
            heal(2);
            dance = DANCE_TICKS;
            level().broadcastEntityEvent(this, EVENT_DANCE);
            playSound(SoundEvents.SHEEP_AMBIENT, 1, 1.35F);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt) { dance = 0; }
        return hurt;
    }

    @Override protected SoundEvent getAmbientSound() { return SoundEvents.SHEEP_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SHEEP_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.SHEEP_DEATH; }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.SHEEP_STEP, 0.15F, 1); }
    /** A deeper, more "human" bleat than a regular sheep. */
    @Override public float getVoicePitch() { return 0.82F + random.nextFloat() * 0.12F; }
}

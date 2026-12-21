package net.smartgo.smartcraft.ability;

import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import net.smartgo.smartcraft.SmartCraft;

public final class ModAbilityEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS,SmartCraft.MOD_ID);
    public static final RegistryObject<MobEffect> ADMINISTRATOR = EFFECTS.register("administrator",Administrator::new);
    private ModAbilityEffects() {}
    public static void register(IEventBus bus) { EFFECTS.register(bus); }

    private static final class Administrator extends MobEffect {
        Administrator() {
            super(MobEffectCategory.BENEFICIAL,0xF8D86C);
            addAttributeModifier(Attributes.ATTACK_DAMAGE,"81be2c94-0110-4c83-bdad-dfe000a00001",AbilityBalance.ADMIN_ATTACK,AttributeModifier.Operation.MULTIPLY_TOTAL);
            addAttributeModifier(Attributes.MOVEMENT_SPEED,"81be2c94-0110-4c83-bdad-dfe000a00002",AbilityBalance.ADMIN_SPEED,AttributeModifier.Operation.MULTIPLY_TOTAL);
            addAttributeModifier(Attributes.ATTACK_SPEED,"81be2c94-0110-4c83-bdad-dfe000a00003",AbilityBalance.ADMIN_ATTACK_SPEED,AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        @Override public double getAttributeModifierValue(int amplifier,AttributeModifier modifier) { return modifier.getAmount(); }
        @Override public void addAttributeModifiers(LivingEntity entity,AttributeMap attributes,int amplifier) {
            super.addAttributeModifiers(entity,attributes,amplifier);
            if (!entity.level().isClientSide) AdministratorShield.grant(entity);
        }
        @Override public void removeAttributeModifiers(LivingEntity entity,AttributeMap attributes,int amplifier) {
            super.removeAttributeModifiers(entity,attributes,amplifier);
            if (!entity.level().isClientSide) AdministratorShield.release(entity);
        }
    }
}

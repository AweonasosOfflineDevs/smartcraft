package net.smartgo.smartcraft.ability;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/** Consume the temporary contribution first; never subtract spent hearts from another shield. */
public final class AdministratorShield {
    private static final String KEY = "smartcraft_administrator_shield";
    private AdministratorShield() {}
    public static void grant(LivingEntity entity) {
        if (entity.getPersistentData().contains(KEY)) { update(entity); return; }
        CompoundTag state = new CompoundTag();
        state.putFloat("remaining",AbilityBalance.ADMIN_ABSORPTION);
        entity.setAbsorptionAmount(entity.getAbsorptionAmount()+AbilityBalance.ADMIN_ABSORPTION);
        state.putFloat("observed",entity.getAbsorptionAmount()); entity.getPersistentData().put(KEY,state);
    }
    public static void update(LivingEntity entity) {
        if (!entity.getPersistentData().contains(KEY)) return;
        CompoundTag state = entity.getPersistentData().getCompound(KEY);
        float current = entity.getAbsorptionAmount();
        state.putFloat("remaining",Math.max(0,state.getFloat("remaining")-Math.max(0,state.getFloat("observed")-current)));
        state.putFloat("observed",current);
    }
    public static void release(LivingEntity entity) {
        if (!entity.getPersistentData().contains(KEY)) return;
        update(entity);
        entity.setAbsorptionAmount(Math.max(0,entity.getAbsorptionAmount()-entity.getPersistentData().getCompound(KEY).getFloat("remaining")));
        entity.getPersistentData().remove(KEY);
    }
    public static void otherShieldRemoved(LivingEntity entity,float amount) {
        if(!entity.getPersistentData().contains(KEY))return;
        update(entity);
        // Vanilla removes its own absorption contribution after the effect removal event.
        entity.getPersistentData().getCompound(KEY).putFloat("observed",Math.max(0,entity.getAbsorptionAmount()-amount));
    }
}

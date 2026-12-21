package net.smartgo.smartcraft.ability;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** Release previous temporary BAN/alliance states instead of interpreting them as the new lethal BAN. */
final class LegacyAdministrativeMigration {
    private LegacyAdministrativeMigration() {}
    static void restore(LivingEntity entity,CompoundTag state) {
        if (state.getBoolean("ban_saved")) {
            entity.setInvisible(state.getBoolean("old_invisible")); entity.setSilent(state.getBoolean("old_silent"));
            entity.setInvulnerable(state.getBoolean("old_invulnerable")); entity.setNoGravity(state.getBoolean("old_gravity"));
            entity.noPhysics=state.getBoolean("old_physics"); entity.setRemainingFireTicks(state.getInt("old_fire"));
            entity.refreshDimensions();
            if(entity instanceof Mob mob) persistence(mob,state.getBoolean("ban_persistence"));
        }
        if(state.getBoolean("frozen")) entity.canUpdate(state.getBoolean("old_update"));
        if(state.hasUUID("owner") && entity instanceof Mob mob) {
            var old=state.hasUUID("old_target") ? ((ServerLevel)entity.level()).getEntity(state.getUUID("old_target")) : null;
            mob.setTarget(old instanceof LivingEntity living && living.isAlive() ? living : null);
            persistence(mob,state.getBoolean("old_persistence"));
        }
        var armor=entity.getAttribute(Attributes.ARMOR);
        if(armor!=null) armor.removeModifier(UUID.fromString("843766ca-1018-491a-9fb7-45cf17bfb52a"));
        var speed=entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed!=null) speed.removeModifier(UUID.fromString("847967ca-1018-491a-9fb7-45cf17bfb52b"));
        if(state.contains("MUTE") && entity instanceof AdministrativeTarget adapter) adapter.onAdministrativeMute(false);
        entity.getPersistentData().remove("smartcraft_administration");
    }
    private static void persistence(Mob mob,boolean value) {
        ObfuscationReflectionHelper.setPrivateValue(Mob.class,mob,value,"f_21353_");
    }
}

package net.smartgo.smartcraft.ability;

import net.minecraft.server.level.ServerPlayer;

/** Optional adapter for custom entities with their own special attacks or restrictions. */
public interface AdministrativeTarget {
    default boolean acceptsPermission(AdministrativePermission permission, ServerPlayer caster) { return true; }
    default void onAdministrativeMute(boolean muted) {}
}

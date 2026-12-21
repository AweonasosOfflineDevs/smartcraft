package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.smartgo.smartcraft.network.AbilityNetwork;

/** Pending casts cannot stack and spend cooldown only on a valid release. */
public final class AbilityCasting {
    private record Cast(ServerPlayer caster, UUID target, ResourceKey<Level> dimension,
            AdministrativePermission permission, long charges, long ends, boolean charging) {}
    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private AbilityCasting() {}
    public static boolean isCasting(LivingEntity e) { return CASTS.containsKey(e.getUUID()); }
    public static int remaining(LivingEntity e) {
        Cast cast = CASTS.get(e.getUUID()); return cast == null ? 0 : (int)Math.max(0, cast.ends - CharacterAbilities.now(e));
    }
    public static int permission(LivingEntity e) {
        Cast cast = CASTS.get(e.getUUID()); return cast == null ? -1 : cast.permission.ordinal();
    }
    public static LivingEntity target(ServerPlayer player) {
        Cast cast=CASTS.get(player.getUUID());if(cast==null)return null;
        var entity=player.getUUID().equals(cast.target)?player:player.serverLevel().getEntity(cast.target);
        return entity instanceof LivingEntity living?living:null;
    }
    public static boolean begin(ServerPlayer player, AdministrativePermission permission, boolean self) {
        if (!CharacterAbilities.canUse(player, CharacterAbilities.CHEEMS) || self && permission != AdministrativePermission.ADMIN) return false;
        if (permission == AdministrativePermission.ADMIN && AdministrativeEffects.empowered(player)) {
            player.displayClientMessage(Component.literal("ADMINISTRADOR bloqueado mientras dure tu propio admin")
                    .withStyle(net.minecraft.ChatFormatting.GOLD), true);
            return false;
        }
        LivingEntity target = self ? player : AbilityTargeting.lookedAt(player);
        if (target == null || !AbilityTargeting.valid(player,target,permission) || !AbilityTargeting.inReach(player,target)) {
            return false;
        }
        // Pose first (stage 3 = cinematic), then the normal charge (stage 0) so its visuals play with the normal camera.
        long charges=CharacterAbilities.now(player)+AbilityBalance.CAST_POSE;
        CASTS.put(player.getUUID(), new Cast(player,target.getUUID(),player.level().dimension(),permission,
                charges,charges+permission.castTicks,false));
        AbilityNetwork.pose(player,target,permission,AbilityBalance.CAST_POSE);
        AbilityNetwork.syncPlayer(player); return true;
    }
    public static void tick() {
        for (Cast cast : new ArrayList<>(CASTS.values())) {
            ServerPlayer player = cast.caster;
            if (!player.isAlive() || player.isRemoved() || !player.level().dimension().equals(cast.dimension)
                    || !CharacterAbilities.fullSet(player,CharacterAbilities.CHEEMS)
                    || CharacterAbilities.cooldown(player,CharacterAbilities.CHEEMS)>0 || AdministrativeEffects.blocksSpecial(player)) {
                cancel(player); continue;
            }
            if (!cast.charging && CharacterAbilities.now(player)>=cast.charges) {
                var entity = player.getUUID().equals(cast.target) ? player : player.serverLevel().getEntity(cast.target);
                if (!(entity instanceof LivingEntity target)) { cancel(player); continue; }
                cast = new Cast(cast.caster,cast.target,cast.dimension,cast.permission,cast.charges,cast.ends,true);
                CASTS.put(player.getUUID(),cast);
                AbilityNetwork.cast(player,target,cast.permission,0);
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            }
            if (CharacterAbilities.now(player)<cast.ends) continue;
            CASTS.remove(player.getUUID());
            var entity = player.getUUID().equals(cast.target) ? player : player.serverLevel().getEntity(cast.target);
            if (!(entity instanceof LivingEntity target) || !AbilityTargeting.valid(player,target,cast.permission)
                    || !AbilityTargeting.inReach(player,target) || !AdministrativeEffects.resolve(player,target,cast.permission)) {
                AbilityPresentation.cancelled(player);
                AbilityNetwork.cancelCast(player,cast.permission);
            } else {
                // Self-administrator (including the cast that just made him one): a short cooldown; when his admin
                // ends it becomes the long one (AdministrativeEffects.selfAdminEnded).
                CharacterAbilities.startCooldown(player,CharacterAbilities.CHEEMS,
                        AdministrativeEffects.empowered(player) ? AbilityBalance.EMPOWERED_COOLDOWN : AbilityBalance.COOLDOWN);
            }
            AbilityNetwork.syncPlayer(player);
        }
    }
    public static void cancel(ServerPlayer player) {
        Cast cast=CASTS.remove(player.getUUID());
        if (cast != null) {
            AbilityNetwork.cancelCast(player,cast.permission);
            AbilityPresentation.cancelled(player);
            AbilityNetwork.syncPlayer(player);
        }
    }
    public static void clear() { CASTS.clear(); }
}

package net.smartgo.smartcraft.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Single authority for allies, PvP and server ray targeting. */
public final class AbilityTargeting {
    private AbilityTargeting() {}
    public static AbilityBalance.TargetKind kind(LivingEntity e) {
        return e instanceof Player ? AbilityBalance.TargetKind.PLAYER : AdministrativeEffects.boss(e)
                ? AbilityBalance.TargetKind.BOSS : AbilityBalance.TargetKind.MOB;
    }
    public static boolean allied(LivingEntity caster, LivingEntity target) {
        if (caster == target || caster.isAlliedTo(target)) return true;
        if (target instanceof TamableAnimal tame && tame.isTame()) {
            if (caster.getUUID().equals(tame.getOwnerUUID())) return true;
            LivingEntity owner = tame.getOwner();
            return owner != null && (owner == caster || caster.isAlliedTo(owner));
        }
        if (target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse && horse.isTamed()) {
            if (caster.getUUID().equals(horse.getOwnerUUID())) return true;
            var owner=horse.getOwnerUUID()==null?null:target.level().getPlayerByUUID(horse.getOwnerUUID());
            if(owner!=null && caster.isAlliedTo(owner))return true;
        }
        return false;
    }
    public static boolean enemy(ServerPlayer caster, LivingEntity target) {
        if (allied(caster, target)) return false;
        return !(target instanceof Player other) || caster.getServer().isPvpAllowed() && caster.canHarmPlayer(other);
    }
    /**
     * Combat abilities (La Pulga, Clavos de la Venganza): hostile mobs and rival players only; never the caster,
     * allies, pets, passive animals, armor stands or protected types.
     */
    public static boolean hostile(ServerPlayer caster, LivingEntity target) {
        if (target == caster || !target.isAlive() || target.isSpectator() || target instanceof net.minecraft.world.entity.decoration.ArmorStand) return false;
        if (!(target instanceof Player || target instanceof net.minecraft.world.entity.monster.Enemy)) return false;
        if (target.getType().is(AdministrativeEffects.PROTECTED)) return false;
        return enemy(caster, target);
    }
    public static boolean valid(ServerPlayer caster, LivingEntity target, AdministrativePermission permission) {
        if (!target.isAlive() || target.isSpectator() || target instanceof net.minecraft.world.entity.decoration.ArmorStand
                || !(target instanceof Player || target instanceof Mob)) return false;
        if (target instanceof AdministrativeTarget adapter && !adapter.acceptsPermission(permission, caster)) return false;
        // Lactoblast MK-IV: a channeling Kannodi cannot be stunned, frozen or debuffed.
        if (permission != AdministrativePermission.ADMIN && (LactoblastAbility.active(target) || net.smartgo.smartcraft.ability.matias.MatiasOpening.active(target))) return false;
        // A self-administrator's ADMIN is locked until his own runs out, and nobody can refresh it for him.
        if (permission == AdministrativePermission.ADMIN) return !AdministrativeEffects.boss(target) && allied(caster, target)
                && !AdministrativeEffects.empowered(caster) && !AdministrativeEffects.empowered(target);
        if (target.getType().is(AdministrativeEffects.PROTECTED) || !enemy(caster, target)) return false;
        return permission != AdministrativePermission.BAN || AdministrativeEffects.boss(target) || target instanceof Player || !target.hasCustomName();
    }
    public static LivingEntity lookedAt(ServerPlayer player) {
        return lookedAt(player,AbilityBalance.RANGE);
    }
    /** The longer ray is presentation only, so out-of-range targets can be shown in red. */
    public static LivingEntity lookedAt(ServerPlayer player,double range) {
        Vec3 start = player.getEyePosition(), end = start.add(player.getLookAngle().scale(range));
        HitResult wall = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, start, end,
                player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1),
                e -> parent(e) != null && parent(e).isAlive() && !parent(e).isSpectator() && e.isPickable(), start.distanceToSqr(end));
        return hit == null ? null : parent(hit.getEntity());
    }
    private static LivingEntity parent(Entity entity) {
        if(entity instanceof LivingEntity living)return living;
        if(entity instanceof net.minecraftforge.entity.PartEntity<?> part && part.getParent() instanceof LivingEntity living)return living;
        return null;
    }
    public static boolean inReach(ServerPlayer caster, LivingEntity target) {
        if (caster == target) return true;
        if (target.level() != caster.level()) return false;
        Vec3 eye = caster.getEyePosition(); AABB box = target.getBoundingBox();
        double x = net.minecraft.util.Mth.clamp(eye.x, box.minX, box.maxX),
                y = net.minecraft.util.Mth.clamp(eye.y, box.minY, box.maxY),
                z = net.minecraft.util.Mth.clamp(eye.z, box.minZ, box.maxZ);
        return eye.distanceToSqr(new Vec3(x,y,z)) <= AbilityBalance.RANGE * AbilityBalance.RANGE && caster.hasLineOfSight(target);
    }
}

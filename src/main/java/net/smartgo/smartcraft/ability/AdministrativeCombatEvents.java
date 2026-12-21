package net.smartgo.smartcraft.ability;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/** Damage is modified on the server, including attributed projectiles and compatible custom attacks. */
@Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID)
public final class AdministrativeCombatEvents {
    private AdministrativeCombatEvents() {}
    @SubscribeEvent public static void removeEffect(MobEffectEvent.Remove event) {
        otherShieldRemoved(event);
    }
    @SubscribeEvent public static void expireEffect(MobEffectEvent.Expired event) {
        otherShieldRemoved(event);
    }
    private static void otherShieldRemoved(MobEffectEvent event) {
        var effect=event.getEffectInstance();
        if(!event.getEntity().level().isClientSide && effect!=null && effect.getEffect()==ModAbilityEffects.ADMINISTRATOR.get())
            AdministrativeEffects.selfAdminEnded(event.getEntity());
        if(!event.getEntity().level().isClientSide && effect!=null && effect.getEffect()==net.minecraft.world.effect.MobEffects.ABSORPTION)
            AdministratorShield.otherShieldRemoved(event.getEntity(),4*(effect.getAmplifier()+1));
    }
    public static boolean offensiveItem(ItemStack stack) {
        Item item=stack.getItem();UseAnim animation=stack.getUseAnimation();
        return animation==UseAnim.BOW || animation==UseAnim.CROSSBOW || animation==UseAnim.SPEAR
                || item instanceof ProjectileWeaponItem || item instanceof ThrowablePotionItem
                || item instanceof SnowballItem || item instanceof EggItem || item instanceof EnderpearlItem
                || item instanceof FireworkRocketItem || item instanceof FishingRodItem;
    }
    @SubscribeEvent public static void attack(LivingAttackEvent event) {
        if(event.getEntity().level().isClientSide)return;
        if(event.getSource().getEntity() instanceof LivingEntity actor && (AdministrativeEffects.blocksOffense(actor)
                || AdministrativeEffects.brawling(actor) && !AdministrativeEffects.brawling(event.getEntity())))event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOW) public static void outgoing(LivingHurtEvent event) {
        if(event.getEntity().level().isClientSide)return;
        if(event.getSource().getEntity() instanceof LivingEntity actor) {
            double factor=1;
            if(AdministrativeEffects.active(actor,AdministrativePermission.STRIP))factor*=1-AbilityBalance.attackReduction(AbilityTargeting.kind(actor));
            if(AdministrativeEffects.boss(actor) && AdministrativeEffects.active(actor,AdministrativePermission.MUTE))factor*=1-AbilityBalance.MUTE_BOSS_DAMAGE_REDUCTION;
            event.setAmount((float)Math.min(Float.MAX_VALUE,event.getAmount()*factor));
        }
    }
    @SubscribeEvent(priority=EventPriority.LOW) public static void incoming(LivingDamageEvent event) {
        LivingEntity target=event.getEntity();if(target.level().isClientSide)return;
        AdministratorShield.update(target);
        double factor=1;
        // Effective defense = effective health against final damage, rather than raw armor points.
        if(AdministrativeEffects.active(target,AdministrativePermission.STRIP))factor/=1-AbilityBalance.defenseReduction(AbilityTargeting.kind(target));
        if(target.hasEffect(ModAbilityEffects.ADMINISTRATOR.get()))factor*=1-AbilityBalance.ADMIN_RESISTANCE;
        event.setAmount((float)Math.min(Float.MAX_VALUE,event.getAmount()*factor));
    }
    @SubscribeEvent public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity=event.getEntity();if(entity.level().isClientSide)return;
        if(entity.hasEffect(ModAbilityEffects.ADMINISTRATOR.get()))AdministratorShield.update(entity);
        else AdministratorShield.release(entity);
        if(AdministrativeEffects.frozen(entity) || AdministrativeEffects.blocksOffense(entity) && offensiveItem(entity.getUseItem()))entity.stopUsingItem();
    }
    @SubscribeEvent public static void playerAttack(AttackEntityEvent event) {
        if(!event.getEntity().level().isClientSide && AdministrativeEffects.blocksOffense(event.getEntity()))event.setCanceled(true);
    }
    @SubscribeEvent public static void use(PlayerInteractEvent.RightClickItem event) {
        if(!event.getLevel().isClientSide && (AdministrativeEffects.frozen(event.getEntity())
                || AdministrativeEffects.blocksOffense(event.getEntity()) && offensiveItem(event.getItemStack())))event.setCanceled(true);
    }
    @SubscribeEvent public static void useStart(LivingEntityUseItemEvent.Start event) {
        if(!event.getEntity().level().isClientSide && (AdministrativeEffects.frozen(event.getEntity())
                || AdministrativeEffects.blocksOffense(event.getEntity()) && offensiveItem(event.getItem())))event.setCanceled(true);
    }
    @SubscribeEvent public static void loose(ArrowLooseEvent event) {
        if(!event.getEntity().level().isClientSide && AdministrativeEffects.blocksOffense(event.getEntity()))event.setCanceled(true);
    }
    @SubscribeEvent public static void projectileJoin(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide)return;
        LivingEntity owner=event.getEntity() instanceof Projectile projectile && projectile.getOwner() instanceof LivingEntity living?living
                : event.getEntity() instanceof net.minecraft.world.entity.projectile.EvokerFangs fangs?fangs.getOwner()
                : event.getEntity() instanceof net.minecraft.world.entity.AreaEffectCloud cloud?cloud.getOwner():null;
        if(owner!=null && AdministrativeEffects.blocksOffense(owner))event.setCanceled(true);
    }
    @SubscribeEvent public static void projectileImpact(ProjectileImpactEvent event) {
        if(!event.getEntity().level().isClientSide && event.getProjectile().getOwner() instanceof LivingEntity owner
                && AdministrativeEffects.blocksOffense(owner)) {
            event.getProjectile().discard();
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Start event) {
        LivingEntity owner=event.getExplosion().getIndirectSourceEntity();
        if(!event.getLevel().isClientSide && owner!=null && AdministrativeEffects.blocksOffense(owner))event.setCanceled(true);
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent event) {
        if(event.getEntity().level().isClientSide)return;
        if(AdministrativeEffects.frozen(event.getEntity()))event.setCanceled(true);
        // Brawling mobs only go for each other.
        else if(AdministrativeEffects.brawling(event.getEntity()) && event.getNewTarget()!=null && !AdministrativeEffects.brawling(event.getNewTarget()))event.setCanceled(true);
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) {
        LivingEntity entity=event.getEntity();if(entity.level().isClientSide)return;
        var state=entity.getPersistentData().getCompound("smartcraft_administration");
        if(state.getBoolean("frozen")) {
            entity.canUpdate(state.getBoolean("old_update"));state.remove("frozen");state.remove("TIMEOUT");
        }
        if(entity instanceof net.minecraft.server.level.ServerPlayer player)AbilityCasting.cancel(player);
    }
}

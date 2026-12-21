package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;

/** Read-only previews and visual lifetimes. Areas never perform combat queries or reapply effects. */
@Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID)
public final class AbilityPresentation {
    private record Area(ServerLevel level,UUID id,AdministrativePermission permission,Vec3 origin,Map<UUID,Long> expires,float radius) {}
    private static final Map<UUID,Area> AREAS=new HashMap<>();
    private static final Map<UUID,Long> PREVIEWS=new HashMap<>();
    private AbilityPresentation() {}
    public static void preview(ServerPlayer player,int choice,boolean self) {
        if(choice<0 || choice>=AdministrativePermission.values().length)return;
        long now=CharacterAbilities.now(player);
        if(now-PREVIEWS.getOrDefault(player.getUUID(),Long.MIN_VALUE/2)<4)return;
        PREVIEWS.put(player.getUUID(),now);
        if(!CharacterAbilities.canUse(player,CharacterAbilities.CHEEMS))return;
        var permission=AdministrativePermission.values()[choice];
        LivingEntity target=self && permission==AdministrativePermission.ADMIN?player:AbilityTargeting.lookedAt(player,48);
        AbilityNetwork.target(player,describe(player,target,permission,false));
    }
    public static AbilityNetwork.TargetInfo describe(ServerPlayer player,LivingEntity target,AdministrativePermission permission,boolean locked) {
        if(target==null)return new AbilityNetwork.TargetInfo(-1,permission.ordinal(),false,locked,"none","",0,0,0,0,0,0);
        String reason="ready";
        boolean valid=AbilityTargeting.valid(player,target,permission) && AbilityTargeting.inReach(player,target);
        if(!valid) {
            if(!AbilityTargeting.inReach(player,target))reason="range";
            else if(permission==AdministrativePermission.ADMIN && !AbilityTargeting.allied(player,target))reason="enemy";
            else if(permission!=AdministrativePermission.ADMIN && AbilityTargeting.allied(player,target))reason="ally";
            else if(target instanceof Player && !player.getServer().isPvpAllowed() && permission!=AdministrativePermission.ADMIN)reason="pvp";
            else reason="protected";
        }
        boolean empowered=AdministrativeEffects.empowered(player);double radius=AbilityBalance.radius(permission,empowered);
        int duration=permission==AdministrativePermission.ADMIN && target==player?AbilityBalance.SELF_ADMIN_DURATION
                :AbilityBalance.duration(permission,AbilityTargeting.kind(target),empowered);
        if(permission==AdministrativePermission.ADMIN && CharacterAbilities.wears(target,net.minecraft.world.entity.EquipmentSlot.HEAD,CharacterAbilities.CHEEMS))
            duration=(int)Math.round(duration*AbilityBalance.POSITIVE_DURATION);
        int count=valid?1:0;
        if(valid && radius>0)for(var entity:player.level().getEntitiesOfClass(LivingEntity.class,target.getBoundingBox().inflate(radius),
                e->e!=target && e.position().distanceToSqr(target.position())<=radius*radius))
            if(AbilityTargeting.valid(player,entity,permission))count++;
        String name=target.getDisplayName().getString();if(name.length()>96)name=name.substring(0,96);
        return new AbilityNetwork.TargetInfo(target.getId(),permission.ordinal(),valid,locked,reason,name,AbilityTargeting.kind(target).ordinal(),
                target.getHealth(),target.getMaxHealth(),(float)player.getEyePosition().distanceTo(target.getBoundingBox().getCenter()),duration,count);
    }
    /** Notice results: 0 applied, 1 rejected, 2 cancelled; BAN on a player or boss that survived: no roles, then warned. */
    public static final int NOTICE_NO_ROLES=3,NOTICE_WARNED=4;
    public static void resolved(ServerPlayer caster,LivingEntity target,AdministrativePermission permission,Vec3 origin,List<LivingEntity> affected) {
        String name=target.getDisplayName().getString();
        if(permission==AdministrativePermission.BAN && target.isAlive() && AbilityTargeting.kind(target)!=AbilityBalance.TargetKind.MOB) {
            // Players and bosses cannot be banned, only hurt: the log says so, then that they were warned instead.
            AbilityNetwork.notice(caster,new AbilityNetwork.Notice(permission.ordinal(),1,name,true,NOTICE_NO_ROLES));
            AbilityNetwork.notice(caster,new AbilityNetwork.Notice(permission.ordinal(),1,name,true,NOTICE_WARNED));
        } else AbilityNetwork.notice(caster,new AbilityNetwork.Notice(permission.ordinal(),affected.size(),name,
                permission==AdministrativePermission.BAN && target.isAlive(),0));
        AbilityNetwork.cast(caster,target,permission,1);
        // Areas that linger (their effects last): not BAN, which is over at once even when it hits an area.
        double radius=AbilityBalance.radius(permission,AdministrativeEffects.empowered(caster));
        if(radius<=0 || permission==AdministrativePermission.BAN)return;
        Map<UUID,Long> expiry=new HashMap<>();long now=CharacterAbilities.now(caster);
        for(var entity:affected)expiry.put(entity.getUUID(),now+AdministrativeEffects.remaining(entity,permission));
        Area area=new Area(caster.serverLevel(),UUID.randomUUID(),permission,origin,expiry,(float)radius);AREAS.put(area.id,area);
        send(area,null,now);
    }
    private static void send(Area area,ServerPlayer recipient,long now) {
        int remaining=(int)Math.max(0,area.expires.values().stream().mapToLong(Long::longValue).max().orElse(now)-now);
        var packet=new AbilityNetwork.AreaVisual(area.id,area.permission.ordinal(),area.origin.x,area.origin.y,area.origin.z,remaining,area.radius);
        if(recipient==null)AbilityNetwork.area(area.level,packet);else AbilityNetwork.areaTo(recipient,packet);
    }
    public static void tick() {
        Iterator<Area> iterator=AREAS.values().iterator();
        while(iterator.hasNext()) {
            Area area=iterator.next();long now=area.level.getServer().overworld().getGameTime();
            if(now%5!=0)continue;
            area.expires.entrySet().removeIf(entry->{
                if(entry.getValue()<=now)return true;
                var entity=area.level.getEntity(entry.getKey());
                return entity instanceof LivingEntity living && (!living.isAlive() || AdministrativeEffects.remaining(living,area.permission)<=0);
            });
            if(area.expires.isEmpty()){send(area,null,now);iterator.remove();}
        }
    }
    public static void clear(){AREAS.clear();PREVIEWS.clear();}
    public static void rejected(ServerPlayer player){AbilityNetwork.notice(player,new AbilityNetwork.Notice(-1,0,"",false,1));}
    public static void cancelled(ServerPlayer player){AbilityNetwork.notice(player,new AbilityNetwork.Notice(-1,0,"",false,2));}
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer player)sync(player);}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){if(event.getEntity() instanceof ServerPlayer player)sync(player);}
    private static void sync(ServerPlayer player){for(Area area:AREAS.values())if(area.level==player.level())send(area,player,CharacterAbilities.now(player));}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){PREVIEWS.remove(event.getEntity().getUUID());}
}

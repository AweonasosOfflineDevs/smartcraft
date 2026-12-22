package net.smartgo.smartcraft.ability;

import java.util.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/** Server-owned combat states. Each target stores its own category-specific expiry. */
@Mod.EventBusSubscriber(modid=SmartCraft.MOD_ID)
public final class AdministrativeEffects {
    private static final String DATA="smartcraft_administration";
    private static final Map<UUID,LivingEntity> ACTIVE=new HashMap<>();
    private static final UUID SLOW_ID=UUID.fromString("847967ca-1018-491a-9fb7-45cf17bfb52b");
    private static final ResourceKey<DamageType> BAN_DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"administrative_ban"));
    public static final TagKey<EntityType<?>> BOSSES=TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"ability_bosses"));
    public static final TagKey<EntityType<?>> PROTECTED=TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID,"ability_protected"));
    private AdministrativeEffects() {}
    private static CompoundTag state(LivingEntity e) { return e.getPersistentData().getCompound(DATA); }
    private static CompoundTag touch(LivingEntity e) {
        CompoundTag s=state(e);
        if(!s.isEmpty() && s.getInt("version")<2) { LegacyAdministrativeMigration.restore(e,s); s=new CompoundTag(); }
        s.putInt("version",2);e.getPersistentData().put(DATA,s);ACTIVE.put(e.getUUID(),e);return s;
    }
    public static boolean boss(LivingEntity e) { return e.getType().is(BOSSES) || !(e instanceof Player) && !e.canChangeDimensions(); }
    public static boolean active(LivingEntity e,AdministrativePermission permission) {
        if(e.level().isClientSide)return false;
        if(permission==AdministrativePermission.ADMIN)return e.hasEffect(ModAbilityEffects.ADMINISTRATOR.get());
        return permission!=AdministrativePermission.BAN && state(e).getInt("version")==2
                && state(e).getLong(permission.name())>CharacterAbilities.now(e);
    }
    /** CheemsFroger with the ADMINISTRATOR he gave himself: his permissions hit harder (see AbilityBalance). */
    public static boolean empowered(LivingEntity e) { return active(e,AdministrativePermission.ADMIN) && state(e).getBoolean("self_admin"); }
    public static boolean frozen(LivingEntity e) { return active(e,AdministrativePermission.TIMEOUT) && !boss(e); }
    public static boolean blocksSpecial(LivingEntity e) {
        return frozen(e) || active(e,AdministrativePermission.MUTE);
    }
    public static boolean blocksOffense(LivingEntity e) {
        return frozen(e) || active(e,AdministrativePermission.MUTE) && !boss(e) && !brawling(e);
    }
    /** Muted by a self-administrator: a mob that fights the other brawling mobs (and only them). */
    public static boolean brawling(LivingEntity e) {
        return e instanceof Mob && !boss(e) && active(e,AdministrativePermission.MUTE) && state(e).getBoolean("mute_brawl");
    }
    /** Kept distinct from offense: MUTE permits movement, inventory and harmless item use. */
    public static boolean blocksActions(LivingEntity e) { return frozen(e); }
    public static int remaining(LivingEntity e,AdministrativePermission permission) {
        if(permission==AdministrativePermission.ADMIN) {
            var effect=e.getEffect(ModAbilityEffects.ADMINISTRATOR.get());return effect==null?0:Math.max(0,effect.getDuration());
        }
        return active(e,permission)?(int)Math.max(0,state(e).getLong(permission.name())-CharacterAbilities.now(e)):0;
    }
    public static String label(LivingEntity e) { return state(e).getString("label"); }
    public static int labelColor(LivingEntity e) { return state(e).getInt("label_color"); }
    public static int labelRemaining(LivingEntity e) { return (int)Math.max(0,state(e).getLong("label_until")-CharacterAbilities.now(e)); }
    public static boolean execute(ServerPlayer caster,AdministrativePermission permission) { return AbilityCasting.begin(caster,permission,false); }
    public static boolean validTarget(ServerPlayer caster,LivingEntity target,AdministrativePermission permission) { return AbilityTargeting.valid(caster,target,permission); }
    public static LivingEntity lookedAt(ServerPlayer caster) { return AbilityTargeting.lookedAt(caster); }

    /** One instantaneous wave centered on the selected entity's position at release time. */
    public static boolean resolve(ServerPlayer caster,LivingEntity center,AdministrativePermission permission) {
        if(!AbilityTargeting.valid(caster,center,permission))return false;
        Vec3 origin=center.position();List<LivingEntity> affected=new ArrayList<>();
        // Decided before applying: giving himself ADMIN must not empower that same cast.
        boolean empowered=empowered(caster);double radius=AbilityBalance.radius(permission,empowered);
        if(applyOne(caster,center,permission,empowered))affected.add(center);
        if(radius>0)for(LivingEntity target:caster.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(origin,origin).inflate(radius),e->e!=center && e.position().distanceToSqr(origin)<=radius*radius)) {
            if(AbilityTargeting.valid(caster,target,permission) && applyOne(caster,target,permission,empowered))affected.add(target);
        }
        if(affected.isEmpty())return false;
        AbilityPresentation.resolved(caster,center,permission,origin,affected);
        particles(caster,permission.color);wave(caster.serverLevel(),origin,permission,radius);
        caster.level().playSound(null,center.blockPosition(),switch(permission){case BAN->SoundEvents.ANVIL_LAND;case ADMIN->SoundEvents.BEACON_POWER_SELECT;case STRIP->SoundEvents.SHIELD_BREAK;case MUTE->SoundEvents.AMETHYST_BLOCK_CHIME;case TIMEOUT->SoundEvents.RESPAWN_ANCHOR_CHARGE;},SoundSource.PLAYERS,.6F,permission==AdministrativePermission.MUTE?.6F:1.2F);
        return true;
    }
    /** Direct application is also filtered, so adapters/tests cannot accidentally bypass ally/PvP rules. */
    public static boolean apply(ServerPlayer caster,LivingEntity target,AdministrativePermission permission) {
        return AbilityTargeting.valid(caster,target,permission) && applyOne(caster,target,permission,empowered(caster));
    }
    private static boolean applyOne(ServerPlayer caster,LivingEntity target,AdministrativePermission permission,boolean empowered) {
        if(permission==AdministrativePermission.BAN) {
            var kind=AbilityTargeting.kind(target);
            // Mobs are executed; players and bosses only lose part of their health (more when empowered).
            float damage=kind==AbilityBalance.TargetKind.MOB?AbilityBalance.BAN_EXECUTION_DAMAGE
                    :target.getMaxHealth()*(float)(kind==AbilityBalance.TargetKind.PLAYER
                    ?empowered?AbilityBalance.EMPOWERED_BAN_PLAYER_HEALTH:AbilityBalance.BAN_PLAYER_HEALTH
                    :empowered?AbilityBalance.EMPOWERED_BAN_BOSS_HEALTH:AbilityBalance.BAN_BOSS_HEALTH);
            DamageSource source=new DamageSource(target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BAN_DAMAGE),caster);
            boolean hit=target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon
                    ? dragon.hurt(dragon.head,source,damage) : target.hurt(source,damage);
            if(!hit)return false;
            // Players and bosses only take damage: if they survive they are "warned" instead of banned.
            mark(target,!target.isAlive()?"BANNED":kind==AbilityBalance.TargetKind.MOB?"BAN RESISTED":"WARN",permission.color);
        } else if(permission==AdministrativePermission.ADMIN) {
            // The custom beneficial effect owns its attributes and temporary absorption contribution.
            boolean self=target==caster;int duration=self?AbilityBalance.SELF_ADMIN_DURATION:AbilityBalance.ADMIN_DURATION;
            if(!target.addEffect(new MobEffectInstance(ModAbilityEffects.ADMINISTRATOR.get(),duration,0,false,true,true),caster))return false;
            if(self) {
                // On himself, a normal golden apple: Regeneration II for 5 s, Absorption I as long as ADMIN.
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION,AbilityBalance.ADMIN_REGENERATION,1),caster);
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION,duration,0),caster);
            } else {
                // On an ally, the enchanted golden apple, as long as ADMIN (the hat passive extends each one equally).
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION,duration,1),caster);
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION,duration,3),caster);
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE,duration,0),caster);
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE,duration,0),caster);
            }
            AdministratorShield.update(target);
            mark(target,permission.label,permission.color);
            touch(target).putBoolean("self_admin",target==caster);
        } else {
            CompoundTag s=touch(target);boolean already=active(target,permission);
            int duration=AbilityBalance.duration(permission,AbilityTargeting.kind(target),empowered);
            s.putLong(permission.name(),CharacterAbilities.now(target)+duration);
            if(permission==AdministrativePermission.MUTE)s.putBoolean("mute_brawl",empowered && AbilityTargeting.kind(target)==AbilityBalance.TargetKind.MOB && target instanceof Mob);
            if(permission==AdministrativePermission.STRIP && empowered)
                target.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER,duration,AbilityBalance.STRIP_WITHER_AMPLIFIER),caster);
            if(permission==AdministrativePermission.TIMEOUT) {
                if(boss(target))slow(target);
                else {
                    if(!already){s.putDouble("anchor_x",target.getX());s.putDouble("anchor_y",target.getY());s.putDouble("anchor_z",target.getZ());s.putString("anchor_dim",dimension(target));}
                    freeze(target,s);
                }
            }
            if(permission==AdministrativePermission.MUTE && !already && target instanceof AdministrativeTarget adapter)adapter.onAdministrativeMute(true);
            mark(target,permission.label,permission.color);
        }
        particles(target,permission.color);AbilityNetwork.syncEntity(target);return true;
    }
    private static void mark(LivingEntity target,String label,int color) {
        CompoundTag s=touch(target);s.putString("label",label);s.putInt("label_color",color);
        s.putLong("label_until",CharacterAbilities.now(target)+AbilityBalance.LABEL_DURATION);
    }
    private static void particles(LivingEntity e,int color) {
        ((ServerLevel)e.level()).sendParticles(dust(color),e.getX(),e.getY()+e.getBbHeight()/2,e.getZ(),20,.5,.7,.5,.02);
    }
    private static DustParticleOptions dust(int color) {
        return new DustParticleOptions(new Vector3f((color>>16&255)/255F,(color>>8&255)/255F,(color&255)/255F),1.2F);
    }
    private static void wave(ServerLevel level,Vec3 origin,AdministrativePermission permission,double radius) {
        if(radius<=0)radius=1.5;
        for(int i=0;i<64;i++) {
            double angle=i*Math.PI/32;
            level.sendParticles(dust(permission.color),origin.x+Math.cos(angle)*radius,origin.y+.3,
                    origin.z+Math.sin(angle)*radius,1,0,0,0,0);
        }
    }
    private static void slow(LivingEntity e) {
        var speed=e.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed!=null){speed.removeModifier(SLOW_ID);speed.addTransientModifier(new AttributeModifier(SLOW_ID,
                "Administrative boss slow",-AbilityBalance.BOSS_SLOW,AttributeModifier.Operation.MULTIPLY_TOTAL));}
    }
    private static String dimension(LivingEntity e) { return e.level().dimension().location().toString(); }
    private static void freeze(LivingEntity e,CompoundTag s) {
        if(!(e instanceof Player) && !s.getBoolean("frozen")) {
            s.putBoolean("frozen",true);s.putBoolean("old_update",e.canUpdate());e.canUpdate(false);
        }
        e.setDeltaMovement(Vec3.ZERO);
        if(e instanceof Mob mob)mob.getNavigation().stop();
    }
    /** A brawling mob keeps on the nearest other brawler (never a player or anyone else). */
    private static void brawl(Mob mob) {
        LivingEntity current=mob.getTarget();
        if(current!=null && current.isAlive() && brawling(current))return;
        double r=AbilityBalance.MUTE_BRAWL_RANGE;
        LivingEntity next=mob.level().getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(r),
                        other->other!=mob && other.isAlive() && brawling(other))
                .stream().min(Comparator.comparingDouble(other->other.distanceToSqr(mob))).orElse(null);
        mob.setTarget(next);
    }
    /** His own ADMINISTRATOR ran out (or was taken away): the R cooldown becomes the long one. */
    public static void selfAdminEnded(LivingEntity e) {
        if(e.level().isClientSide || !state(e).getBoolean("self_admin"))return;
        state(e).remove("self_admin");
        if(e instanceof ServerPlayer player) {
            CharacterAbilities.startCooldown(player,CharacterAbilities.CHEEMS,AbilityBalance.SELF_ADMIN_END_COOLDOWN);
            AbilityNetwork.syncPlayer(player);
        }
    }
    public static void tickState(LivingEntity e) {
        CompoundTag s=state(e);
        if(s.getInt("version")<2){LegacyAdministrativeMigration.restore(e,s);return;}
        for(var permission:new AdministrativePermission[]{AdministrativePermission.TIMEOUT,AdministrativePermission.MUTE,AdministrativePermission.STRIP}) {
            if(!s.contains(permission.name()) || active(e,permission))continue;
            s.remove(permission.name());
            if(permission==AdministrativePermission.MUTE && e instanceof AdministrativeTarget adapter)adapter.onAdministrativeMute(false);
            if(permission==AdministrativePermission.MUTE && s.getBoolean("mute_brawl")){s.remove("mute_brawl");if(e instanceof Mob mob)mob.setTarget(null);}
            if(permission==AdministrativePermission.TIMEOUT){var speed=e.getAttribute(Attributes.MOVEMENT_SPEED);if(speed!=null)speed.removeModifier(SLOW_ID);}
        }
        if(e instanceof Mob mob && CharacterAbilities.now(e)%10==0 && brawling(e))brawl(mob);
        // The anchor means nothing in another dimension: moved there (portal, command), he is free.
        if(frozen(e) && !s.getString("anchor_dim").equals(dimension(e))){s.remove(AdministrativePermission.TIMEOUT.name());AbilityNetwork.syncEntity(e);}
        if(frozen(e)) {
            Vec3 anchor=new Vec3(s.getDouble("anchor_x"),s.getDouble("anchor_y"),s.getDouble("anchor_z"));
            e.setDeltaMovement(Vec3.ZERO);
            if(e.position().distanceToSqr(anchor)>.0001) {
                if(e instanceof ServerPlayer player)player.connection.teleport(anchor.x,anchor.y,anchor.z,player.getYRot(),player.getXRot());
                else e.setPos(anchor.x,anchor.y,anchor.z);
            }
        } else if(s.getBoolean("frozen")){e.canUpdate(s.getBoolean("old_update"));s.remove("frozen");}
        if(CharacterAbilities.now(e)%10==0)AbilityNetwork.syncEntity(e);
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity e))return;
        if(e.getPersistentData().contains(DATA)) {
            CompoundTag s=state(e);
            if(s.getInt("version")<2){LegacyAdministrativeMigration.restore(e,s);return;}
            ACTIVE.put(e.getUUID(),e);
            if(s.getBoolean("frozen"))e.canUpdate(false);
            if(s.contains("TIMEOUT") && boss(e))slow(e);
            if(s.contains("MUTE") && e instanceof AdministrativeTarget adapter)adapter.onAdministrativeMute(true);
        }
        if(e.hasEffect(ModAbilityEffects.ADMINISTRATOR.get()))touch(e);
        else AdministratorShield.release(e);
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        AbilityCasting.tick();AbilityPresentation.tick();
        Iterator<LivingEntity> iterator=ACTIVE.values().iterator();
        while(iterator.hasNext()) {
            LivingEntity e=iterator.next();
            if(e.isRemoved()){iterator.remove();continue;}
            tickState(e);
            boolean any=active(e,AdministrativePermission.ADMIN) || labelRemaining(e)>0;
            for(var p:new AdministrativePermission[]{AdministrativePermission.TIMEOUT,AdministrativePermission.MUTE,AdministrativePermission.STRIP})any|=state(e).contains(p.name());
            if(!any){AbilityNetwork.syncEntity(e);e.getPersistentData().remove(DATA);iterator.remove();}
        }
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event){ACTIVE.clear();AbilityCasting.clear();AbilityPresentation.clear();}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){if(event.getEntity() instanceof ServerPlayer player)AbilityCasting.cancel(player);}
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if(event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity target)AbilityNetwork.syncEntityTo(target,player);
    }
}

package net.smartgo.smartcraft.ability;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.MilkMissile;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Kannodi's ultimate (J). Before it evolves it is LACTOSIL: he points at the enemy he picked and six milk missiles
 * leave his fingertip and chase it. With the Clavos de la Venganza reserve full it has evolved: R fires Lactoblast
 * MK-IV and spends the reserve. Lactoblast keeps its 60 s cooldown; Lactosil has its own, shorter one.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class LactosilAbility {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "lactosil"));
    private static final DustParticleOptions MILK = new DustParticleOptions(new Vector3f(1F, .99F, .94F), 1.8F);
    private static final ItemParticleOption GLASS = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.GLASS_PANE));
    private record Pointing(ServerPlayer player, UUID target, long start) {}
    private static final Map<UUID, Pointing> POINTING = new HashMap<>();
    private LactosilAbility() {}

    /** Evolved: the reserve of the Clavos de la Venganza is full, R is Lactoblast. */
    public static boolean evolved(ServerPlayer player) { return KannodiPassives.nailsReady(player); }
    public static boolean pointing(LivingEntity entity) { return POINTING.containsKey(entity.getUUID()); }

    /** R: {@code targetId} is the entity the client aimed at (ignored once evolved). */
    public static boolean begin(ServerPlayer player, int targetId) {
        if (evolved(player)) {
            if (pointing(player) || !LactoblastAbility.begin(player)) return false;
            // The reserve is what powered it.
            KannodiPassives.setCharge(player, 0);
            AbilityNetwork.kannodiFx(player, KannodiPassives.FX_CHARGE, 0, 0);
            AbilityNetwork.syncPlayer(player);
            return true;
        }
        if (!CharacterAbilities.canUse(player, CharacterAbilities.KANNODI) || pointing(player)) return false;
        if (!(player.level().getEntity(targetId) instanceof LivingEntity target) || !valid(player, target)) return false;
        POINTING.put(player.getUUID(), new Pointing(player, target.getUUID(), CharacterAbilities.now(player)));
        CharacterAbilities.startCooldown(player, CharacterAbilities.KANNODI, LactoblastBalance.LACTOSIL_COOLDOWN_TICKS);
        AbilityNetwork.kannodiFx(player, KannodiPassives.FX_POINT, target.getId(), LactoblastBalance.LACTOSIL_POSE_TICKS);
        AbilityNetwork.syncPlayer(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, .8F, 1.7F);
        return true;
    }
    /** An enemy within reach that he can see. */
    public static boolean valid(ServerPlayer player, LivingEntity target) {
        if (target == player || !LactoblastAbility.eligible(player, target) || target.level() != player.level()) return false;
        double reach = LactoblastBalance.LACTOSIL_RANGE + 2;
        return player.distanceToSqr(target) <= reach * reach && player.hasLineOfSight(target);
    }

    // ---------------------------------------------------------------- the launches
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || POINTING.isEmpty()) return;
        for (Pointing p : new ArrayList<>(POINTING.values())) {
            ServerPlayer player = p.player;
            long t = CharacterAbilities.now(player) - p.start;
            if (!player.isAlive() || player.hasDisconnected() || !CharacterAbilities.fullSet(player, CharacterAbilities.KANNODI)
                    || t > LactoblastBalance.LACTOSIL_POSE_TICKS) { POINTING.remove(player.getUUID()); continue; }
            long since = t - LactoblastBalance.LACTOSIL_POINT_TICKS;
            if (since < 0 || since % LactoblastBalance.LACTOSIL_GAP != 0) continue;
            int index = (int)(since / LactoblastBalance.LACTOSIL_GAP);
            if (index >= LactoblastBalance.LACTOSIL_MISSILES) continue;
            LivingEntity target = player.serverLevel().getEntity(p.target) instanceof LivingEntity living && living.isAlive() ? living : null;
            launch(player, target, index);
        }
    }
    /** The tip of his pointing finger: right hand stretched out at the target. */
    public static Vec3 fingertip(LivingEntity caster, Vec3 aim) {
        Vec3 shoulder = caster.position().add(0, caster.getBbHeight() * .76, 0);
        float yaw = caster.yBodyRot * ((float)Math.PI / 180F);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        shoulder = shoulder.add(right.scale(.36));
        Vec3 dir = aim.subtract(shoulder);
        return shoulder.add(dir.lengthSqr() < 1.0E-4 ? caster.getLookAngle() : dir.normalize().scale(.85));
    }
    private static void launch(ServerPlayer player, LivingEntity target, int index) {
        Vec3 aim = target != null ? target.getBoundingBox().getCenter() : player.getEyePosition().add(player.getLookAngle().scale(20));
        Vec3 from = fingertip(player, aim);
        Vec3 forward = aim.subtract(from).normalize(), up = new Vec3(0, 1, 0);
        Vec3 side = forward.cross(up);
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        // Fanned out: alternating left and right, rising, so the six curve in on the target from different sides.
        double spread = ((index % 2 == 0) ? 1 : -1) * (.5 + .25 * (index / 2)), rise = .45 + .2 * player.getRandom().nextDouble();
        Vec3 dir = forward.scale(.75).add(side.scale(spread)).add(up.scale(rise)).normalize();
        MilkMissile missile = new MilkMissile(ModEntities.MILK_MISSILE.get(), player.level());
        missile.setOwner(player);
        missile.setup(from, dir.scale(LactoblastBalance.MISSILE_LAUNCH_SPEED), target);
        player.level().addFreshEntity(missile);
        player.level().playSound(null, from.x, from.y, from.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1F, .8F + index * .06F);
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, from.x, from.y, from.z, 3, .05, .05, .05, .02);
    }

    // ---------------------------------------------------------------- the hit
    /** A jar straight on the target: full damage, and if it is strong enough to take it, it is slowed (stacking). */
    public static boolean hit(ServerPlayer owner, LivingEntity target) {
        boolean hurt = damage(owner, target, LactoblastBalance.missileDamage(AbilityTargeting.kind(target)));
        if (target.isAlive()) slow(target, LactoblastBalance.JAR_SLOW_TICKS, LactoblastBalance.JAR_SLOW_MAX);
        return hurt;
    }
    private static boolean damage(ServerPlayer owner, LivingEntity target, float raw) {
        float armor = (float)(target.getArmorValue() * (1 - LactoblastBalance.LACTOSIL_ARMOR_PENETRATION));
        float amount = CombatRules.getDamageAfterAbsorb(raw, armor, (float)target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        DamageSource source = new DamageSource(owner.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), owner);
        return target instanceof EnderDragon dragon ? dragon.hurt(dragon.head, source, amount) : target.hurt(source, amount);
    }
    /** Slowness that grows one level per jar up to {@code maxLevel} (0 = Slowness I), never weakening a stronger one. */
    private static void slow(LivingEntity target, int ticks, int maxLevel) {
        MobEffectInstance current = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        int level = current == null ? 0 : Math.max(current.getAmplifier(), Math.min(maxLevel, current.getAmplifier() + 1));
        int duration = current == null ? ticks : Math.max(ticks, current.getDuration());
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, level, false, true, true));
    }
    /**
     * A jar bursting at {@code at}: a little splash of milk and glass. Enemies of the owner within JAR_SPLASH_RADIUS,
     * other than the one it hit straight on, take a share of a jar's damage (less towards the edge) and are slowed.
     */
    public static void splash(ServerLevel level, Vec3 at, @Nullable ServerPlayer owner, @Nullable LivingEntity direct) {
        double radius = LactoblastBalance.JAR_SPLASH_RADIUS;
        level.sendParticles(MILK, at.x, at.y, at.z, 22, .3, .25, .3, .02);
        for (int i = 0; i < 14; i++) {
            // A ring of milk thrown out along the ground.
            double a = Math.PI * 2 * i / 14, r = radius * .7;
            level.sendParticles(MILK, at.x + Math.cos(a) * r, at.y + .1, at.z + Math.sin(a) * r, 2, .15, .05, .15, 0);
        }
        level.sendParticles(GLASS, at.x, at.y, at.z, 10, .15, .15, .15, .15);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + .2, at.z, 30, .4, .2, .4, .1);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 6, .2, .2, .2, .05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1F, 1.1F + level.random.nextFloat() * .2F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, .7F, 1.3F);
        if (owner == null || owner.level() != level) return;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius),
                e -> e != direct && e != owner && LactoblastAbility.eligible(owner, e))) {
            double d = e.getBoundingBox().distanceToSqr(at);
            if (d > radius * radius) continue;
            float falloff = (float)(1 - .5 * Math.sqrt(d) / radius);
            e.invulnerableTime = 0;
            damage(owner, e, LactoblastBalance.missileDamage(AbilityTargeting.kind(e)) * (float)LactoblastBalance.JAR_SPLASH_DAMAGE * falloff);
            if (e.isAlive()) slow(e, LactoblastBalance.JAR_SPLASH_SLOW_TICKS, 0);
        }
    }

    /** Stops the launches still to come (tests, admin). Missiles already flying are the caller's business. */
    public static void cancel(LivingEntity caster) { POINTING.remove(caster.getUUID()); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { POINTING.remove(event.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { POINTING.clear(); }
}

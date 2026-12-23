package net.smartgo.smartcraft.ability.matias;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import org.joml.Vector3f;

/**
 * The modpack bosses' real attacks in Matiasmanco's hands: their own projectiles, beams, runes and spells, with their
 * models, particles and sounds. Each use of a boss's ability throws the next attack of its list.
 *
 * <p>SmartCraft does not depend on those mods: everything here goes through reflection, and a mod that is missing (or
 * changed in an update) only means that attack is skipped. With none left, {@link MatiasAbilities} uses the imitation
 * it had. The rules of every other ability still hold: no block is broken or burnt, he and his friends are spared, and
 * no hit goes over {@link MatiasBalance#BOOST_HIT_CAP}.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasForeign {
    private MatiasForeign() {}
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private interface Cast { boolean run(ServerPlayer p) throws ReflectiveOperationException; }
    /** One real attack. mod: whose it is (it may be another mod than the boss's: Necromancer's spells...). */
    private static final class Move {
        final String name, mod; final MatiasGesture gesture; final Cast cast;
        boolean broken;
        Move(String name, String mod, MatiasGesture gesture, Cast cast) { this.name = name; this.mod = mod; this.gesture = gesture; this.cast = cast; }
        boolean works() { return !broken && ModList.get().isLoaded(mod); }
    }
    private static final Map<String, List<Move>> MOVES = new HashMap<>();
    /** Which attack comes next, by player and boss. */
    private static final Map<String, Integer> NEXT = new HashMap<>();
    /** What he is casting: whose attack, until when its hits are recognized as his, and what a hit without a damage of its own does. */
    private record Casting(String mod, long start, long until, float hit) {}
    private static final Map<UUID, Casting> CASTING = new HashMap<>();
    private static final Map<UUID, MatiasGesture> GESTURES = new HashMap<>();
    private static final int CAST_TICKS = 400, NEAR = 10;
    /** Tags of a projectile: what a hit does; the fire it leaves is put out; its hit is dealt here. */
    private static final String HIT = "smartcraft_matias_hit", CLEAN = "smartcraft_matias_clean", STRIKE = "smartcraft_matias_strike";

    // ================================================================== use
    /** The names of the real attacks this boss has here, in order; empty: its mod is not installed or none works. */
    public static List<String> names(String id) {
        return MOVES.getOrDefault(id, List.of()).stream().filter(Move::works).map(m -> m.name).toList();
    }
    /** Every boss with real attacks written here (whether or not its mod is installed). */
    public static Set<String> bosses() { return Collections.unmodifiableSet(MOVES.keySet()); }
    /** Throws the boss's next real attack. False: there is none that works now. */
    static boolean cast(ServerPlayer p, String id) {
        var all = MOVES.get(id);
        if (all == null) return false;
        String key = p.getUUID() + id;
        int from = NEXT.getOrDefault(key, 0);
        for (int i = 0; i < all.size(); i++) {
            int at = (from + i) % all.size();
            if (!run(p, all.get(at))) continue;
            NEXT.put(key, (at + 1) % all.size());
            return true;
        }
        return false;
    }
    /** Throws one attack by its name (the tests try them one by one). */
    public static boolean cast(ServerPlayer p, String id, String name) {
        for (var m : MOVES.getOrDefault(id, List.of())) if (m.name.equals(name)) return run(p, m);
        return false;
    }
    private static boolean run(ServerPlayer p, Move move) {
        if (!move.works()) return false;
        long now = CharacterAbilities.now(p);
        var before = CASTING.put(p.getUUID(), new Casting(move.mod, now, now + CAST_TICKS, MatiasAbilities.scaled(8)));
        if (!guarded(p, move, move.cast)) {
            if (before == null) CASTING.remove(p.getUUID()); else CASTING.put(p.getUUID(), before);
            return false;
        }
        GESTURES.put(p.getUUID(), move.gesture);
        p.displayClientMessage(Component.literal(move.name).withStyle(ChatFormatting.GOLD), true);
        return true;
    }
    /** The gesture of the attack just thrown, once. */
    @Nullable static MatiasGesture gesture(ServerPlayer p) { return GESTURES.remove(p.getUUID()); }
    private static boolean guarded(ServerPlayer p, Move move, Cast cast) {
        try { return cast.run(p); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Throwable why = e instanceof InvocationTargetException i && i.getCause() != null ? i.getCause() : e;
            move.broken = true;
            LOGGER.warn("Matiasmanco: el ataque real «{}» de {} no funciona con esta versión; se usa la imitación", move.name, move.mod, why);
            return false;
        }
    }
    /** A later part of an attack. */
    private static void after(ServerPlayer p, int ticks, Cast part) {
        MatiasAbilities.later(p, ticks, q -> {
            try { part.run(q); }
            catch (ReflectiveOperationException | RuntimeException | LinkageError e) { LOGGER.warn("Matiasmanco: un ataque real quedó a medias", e); }
        });
    }

    // ================================================================== reflection
    /** A new object of the mod, by the constructor that takes these arguments (give the exact number types). */
    private static Object make(String type, Object... args) throws ReflectiveOperationException {
        next:
        for (Constructor<?> c : Class.forName(type).getConstructors()) {
            var takes = c.getParameterTypes();
            if (takes.length != args.length) continue;
            for (int i = 0; i < takes.length; i++) if (!fits(takes[i], args[i])) continue next;
            return c.newInstance(args);
        }
        throw new NoSuchMethodException(type);
    }
    private static boolean fits(Class<?> type, @Nullable Object value) {
        if (value == null) return !type.isPrimitive();
        if (type.isPrimitive()) type = java.lang.invoke.MethodType.methodType(type).wrap().returnType();
        return type.isInstance(value);
    }
    private static Object call(Object on, String name, Object... args) throws ReflectiveOperationException {
        boolean fixed = on instanceof Class<?>;
        next:
        for (var m : (fixed ? (Class<?>) on : on.getClass()).getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
            var takes = m.getParameterTypes();
            for (int i = 0; i < takes.length; i++) if (!fits(takes[i], args[i])) continue next;
            return m.invoke(fixed ? null : on, args);
        }
        throw new NoSuchMethodException(name);
    }
    private static EntityType<?> type(String id) throws ReflectiveOperationException {
        var key = ResourceLocation.tryParse(id);
        if (key == null || !ForgeRegistries.ENTITY_TYPES.containsKey(key)) throw new ClassNotFoundException(id);
        return ForgeRegistries.ENTITY_TYPES.getValue(key);
    }
    /** A sound of a mod by its id; silent if it is not there. */
    private static void sound(ServerPlayer p, String id, float volume, float pitch) { sound(p, p.position(), id, volume, pitch); }
    private static void sound(ServerPlayer p, Vec3 at, String id, float volume, float pitch) {
        var key = ResourceLocation.tryParse(id);
        SoundEvent s = key == null ? null : ForgeRegistries.SOUND_EVENTS.getValue(key);
        if (s != null && ForgeRegistries.SOUND_EVENTS.containsKey(key)) p.level().playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }
    /** A particle of a mod that needs no settings, or the given one. */
    private static ParticleOptions particle(String id, ParticleOptions otherwise) {
        var key = ResourceLocation.tryParse(id);
        return key != null && ForgeRegistries.PARTICLE_TYPES.containsKey(key) && ForgeRegistries.PARTICLE_TYPES.getValue(key) instanceof ParticleOptions o ? o : otherwise;
    }

    // ================================================================== aiming
    private static Vec3 flat(ServerPlayer p) { var d = Vec3.directionFromRotation(0, p.getYRot()); return new Vec3(d.x, 0, d.z).normalize(); }
    private static float dmg(float base) { return MatiasAbilities.scaled(base); }
    /** The floor near his own height at x, z (he may aim over a slope). */
    private static double floor(ServerPlayer p, double x, double y, double z) {
        var pos = BlockPos.containing(x, y + 3, z).mutable();
        for (int i = 0; i < 9; i++, pos.move(0, -1, 0)) {
            var shape = p.level().getBlockState(pos).getCollisionShape(p.level(), pos);
            if (!shape.isEmpty()) return pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return y;
    }
    /** The roof over a place, at most {@code most} blocks up. */
    private static double roof(ServerPlayer p, double x, double y, double z, int most) {
        for (int i = 3; i < most; i++) if (!p.level().getBlockState(BlockPos.containing(x, y + i, z)).getCollisionShape(p.level(), BlockPos.containing(x, y + i, z)).isEmpty()) return Math.floor(y + i);
        return y + most;
    }
    private static Optional<LivingEntity> target(ServerPlayer p, double range) {
        var seen = MatiasAbilities.lookTarget(p, range);
        return seen.isPresent() ? seen : MatiasAbilities.foes(p, range).stream().filter(e -> e instanceof net.minecraft.world.entity.monster.Enemy && p.hasLineOfSight(e))
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
    }
    /** Puts an attack in the world: marked as his, breaks nothing. hit > 0: what it does when its own mod would decide. */
    private static <T> T add(ServerPlayer p, T made, float hit) {
        var e = MatiasAbilities.safe((Entity) made);
        if (hit > 0) e.getPersistentData().putFloat(HIT, dmg(hit));
        if (e instanceof AbstractArrow a) a.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        p.level().addFreshEntity(e);
        return made;
    }
    /** Puts it in front of his face, a little to a side, and sends it where he looks (turned by {@code angle} degrees). */
    private static Object shoot(ServerPlayer p, Object made, double aside, float angle, float speed, float hit) {
        var e = (Entity) made;
        Vec3 d = aim(p, angle), side = new Vec3(-flat(p).z, 0, flat(p).x);
        e.setPos(p.getEyePosition().add(d.scale(1.2)).add(side.scale(aside)).subtract(0, .25, 0));
        // From beside him, still at what he looks at.
        if (aside != 0 && angle == 0) d = MatiasAbilities.aimPoint(p, 32).subtract(e.position()).normalize();
        push(e, d, speed);
        return add(p, made, hit);
    }
    private static Vec3 aim(ServerPlayer p, float angle) { return MatiasAbilities.spread(p, angle); }
    private static void push(Entity e, Vec3 d, float speed) {
        if (e instanceof AbstractHurtingProjectile ball) {
            ball.setDeltaMovement(d.scale(speed * .5));
            ball.xPower = d.x * .1 * speed; ball.yPower = d.y * .1 * speed; ball.zPower = d.z * .1 * speed;
        } else if (e instanceof Projectile ball) ball.shoot(d.x, d.y, d.z, speed, 0);
        else e.setDeltaMovement(d.scale(speed));
    }
    private interface Spot { void at(double x, double y, double z, float yaw, int i) throws ReflectiveOperationException; }
    /** Points on the floor in a line ahead of him. */
    private static void line(ServerPlayer p, int n, double first, double step, double aside, Spot spot) throws ReflectiveOperationException {
        Vec3 d = flat(p);
        float yaw = (float) Mth.atan2(d.z, d.x);
        for (int i = 0; i < n; i++) {
            double far = first + i * step, x = p.getX() + d.x * far - d.z * aside, z = p.getZ() + d.z * far + d.x * aside;
            spot.at(x, floor(p, x, p.getY(), z), z, yaw, i);
        }
    }
    /** Points on the floor around a place. */
    private static void ring(ServerPlayer p, Vec3 center, int n, double r, Spot spot) throws ReflectiveOperationException {
        for (int i = 0; i < n; i++) {
            float yaw = Mth.TWO_PI * i / n;
            double x = center.x + Mth.cos(yaw) * r, z = center.z + Mth.sin(yaw) * r;
            spot.at(x, floor(p, x, center.y, z), z, yaw, i);
        }
    }
    private static Vec3 ground(ServerPlayer p, double range) {
        var t = target(p, range);
        Vec3 at = t.map(Entity::position).orElseGet(() -> MatiasAbilities.aimPoint(p, range));
        return new Vec3(at.x, floor(p, at.x, at.y, at.z), at.z);
    }
    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double r, double up) {
        return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at.x - r, at.y - 1, at.z - r, at.x + r, at.y + up, at.z + r), e -> e.isAlive() && !e.isSpectator() && !MatiasAbilities.friend(p, e));
    }
    private static ServerLevel level(ServerPlayer p) { return (ServerLevel) p.level(); }

    // ================================================================== the list
    private static void move(String boss, String mod, String name, MatiasGesture gesture, Cast cast) {
        for (String id : boss.split(",")) MOVES.computeIfAbsent(id, k -> new ArrayList<>()).add(new Move(name, mod, gesture, cast));
    }
    private static final String CATA = "com.github.L_Ender.cataclysm.entity.", SHOTS = CATA + "projectile.", EFFECTS = CATA + "effect.",
            LEVIATHAN = CATA + "AnimationMonster.BossMonsters.The_Leviathan.", MOWZ = "com.bobmowzie.mowziesmobs.server.entity.effects.",
            BOMD = "com.cerbon.bosses_of_mass_destruction.projectile.";
    private static void cataclysm(String boss, String name, MatiasGesture gesture, Cast cast) { move("cataclysm:" + boss, "cataclysm", name, gesture, cast); }
    private static void shake(ServerPlayer p, float strength) throws ReflectiveOperationException {
        call(Class.forName(EFFECTS + "ScreenShake_Entity"), "ScreenShake", p.level(), p.position(), 16F, strength, 0, 20);
    }
    private static void rune(ServerPlayer p, double x, double y, double z, float yaw, int delay) throws ReflectiveOperationException {
        add(p, make(SHOTS + "Void_Rune_Entity", p.level(), x, y, z, yaw, delay, dmg(8), p), 0);
    }
    private static void jet(ServerPlayer p, double x, double y, double z, float yaw, int delay) throws ReflectiveOperationException {
        add(p, make(SHOTS + "Flame_Jet_Entity", p.level(), x, y, z, yaw, delay, dmg(7), p), 0);
    }
    private static boolean quake(ServerPlayer p, int n, float arc) throws ReflectiveOperationException {
        for (int i = 0; i < n; i++) {
            var wave = make(SHOTS + "EarthQuake_Entity", p.level(), p);
            call(wave, "setDamage", dmg(8));
            var d = Vec3.directionFromRotation(0, p.getYRot() + (i - (n - 1) / 2F) * arc / n);
            ((Entity) wave).setPos(p.getX(), p.getY() + .2, p.getZ());
            ((Projectile) wave).shoot(d.x, 0, d.z, .35F, 0);
            add(p, wave, 0);
        }
        shake(p, .1F);
        return true;
    }
    static {
        // ---------------------------------------------------------------- L_Ender's Cataclysm
        cataclysm("ignis", "Fuego del alma", MatiasGesture.SLAM, p -> {
            var at = ground(p, 24);
            add(p, make(EFFECTS + "Flame_Strike_Entity", p.level(), at.x, at.y, at.z, 0F, 60, 20, 20, 3F, dmg(6), 0F, true, p), 0);
            ring(p, at, 5, 4.5, (x, y, z, yaw, i) -> add(p, make(EFFECTS + "Flame_Strike_Entity", p.level(), x, y, z, yaw, 60, 26 + i * 3, 20, 2F, dmg(6), 0F, true, p), 0));
            sound(p, "cataclysm:sword_stomp", 1.5F, 1); shake(p, .15F);
            return true;
        });
        cataclysm("ignis", "Bolas de Ignis", MatiasGesture.SHOT, p -> {
            for (int i = 0; i < 4; i++) {
                final int n = i;
                after(p, i * 5, q -> {
                    var ball = make(SHOTS + "Ignis_Fireball_Entity", q.level(), q);
                    call(ball, "setSoul", n == 3); call(ball, "setFired", true);
                    shoot(q, ball, n % 2 == 0 ? .7 : -.7, 0, 2, 9);
                    sound(q, "cataclysm:flame_burst", 1, 1);
                    return true;
                });
            }
            return true;
        });
        cataclysm("netherite_monstrosity", "Bombas de magma", MatiasGesture.SHOT, p -> {
            for (int i = -1; i <= 1; i++) shoot(p, make(SHOTS + "Flare_Bomb_Entity", type("cataclysm:flare_bomb"), p.level(), p), 0, i * 12, 1.1F, 9);
            sound(p, "cataclysm:monstrosityshoot", 1.5F, 1);
            return true;
        });
        cataclysm("netherite_monstrosity", "Géiseres de fuego", MatiasGesture.SLAM, p -> {
            for (int k = 1; k <= 5; k++) { final int r = k; ring(p, p.position(), 3 + 4 * k, .6 + 1.4 * k, (x, y, z, yaw, i) -> jet(p, x, y, z, yaw, r * 4)); }
            sound(p, "cataclysm:monstrosityland", 1.5F, 1); shake(p, .2F);
            return true;
        });
        cataclysm("ender_guardian", "Runas del vacío", MatiasGesture.SLAM, p -> {
            for (int side = -1; side <= 1; side++) line(p, 11, 2, 1.5, side * 1.6, (x, y, z, yaw, i) -> rune(p, x, y, z, yaw, i));
            sound(p, "cataclysm:guardianfistattack", 1.5F, 1); shake(p, .15F);
            return true;
        });
        cataclysm("ender_guardian", "Vórtice del vacío", MatiasGesture.RAISE, p -> {
            var at = ground(p, 20);
            add(p, make(EFFECTS + "Void_Vortex_Entity", p.level(), at.x, at.y, at.z, 0F, p, 120), 0);
            sound(p, at, "cataclysm:black_hole_opening", 1.5F, 1);
            return true;
        });
        cataclysm("ender_golem", "Runas del golem", MatiasGesture.SLAM, p -> {
            line(p, 10, 1.5, 1.5, -.8, (x, y, z, yaw, i) -> rune(p, x, y, z, yaw, i));
            line(p, 10, 1.5, 1.5, .8, (x, y, z, yaw, i) -> rune(p, x, y, z, yaw, i));
            ring(p, p.position(), 6, 2.5, (x, y, z, yaw, i) -> rune(p, x, y, z, yaw, 5));
            sound(p, "cataclysm:golemattack", 1.5F, 1);
            return true;
        });
        cataclysm("the_harbinger", "Láser de la muerte", MatiasGesture.SHOT, p -> {
            sound(p, "cataclysm:harbinger_deathlaser_prepare", 1.5F, 1);
            after(p, 12, q -> {
                var beam = make(SHOTS + "Death_Laser_Beam_Entity", type("cataclysm:death_laser_beam"), q.level(), q, q.getX(), q.getEyeY() - .3, q.getZ(),
                        (q.yHeadRot + 90) * Mth.DEG_TO_RAD, -q.getXRot() * Mth.DEG_TO_RAD, 45, dmg(5), 0F);
                call(beam, "setFire", false);
                add(q, beam, 0);
                sound(q, "cataclysm:death_laser", 1.5F, 1);
                return true;
            });
            return true;
        });
        cataclysm("the_harbinger", "Misiles teledirigidos", MatiasGesture.RAISE, p -> {
            var t = target(p, 40);
            if (t.isEmpty()) return false;
            for (int i = 0; i < 5; i++) {
                final int n = i;
                after(p, i * 3, q -> {
                    var d = aim(q, (n - 2) * 22).add(0, .35, 0).normalize();
                    var missile = (Entity) make(SHOTS + "Wither_Homing_Missile_Entity", q, d, q.level(), dmg(7), t.get());
                    missile.setPos(q.getX() + d.x, q.getEyeY() + .4, q.getZ() + d.z);
                    add(q, missile, 0);
                    sound(q, "cataclysm:rocket_launch", 1, 1);
                    return true;
                });
            }
            return true;
        });
        Cast lasers = p -> {
            for (int i = 0; i < 6; i++) after(p, i * 3, q -> {
                var d = MatiasAbilities.look(q);
                var bolt = (Entity) make(SHOTS + "Laser_Beam_Entity", q, d, q.level(), dmg(6));
                bolt.setPos(q.getEyePosition().add(d).subtract(0, .25, 0));
                bolt.getPersistentData().putBoolean(CLEAN, true);
                add(q, bolt, 0);
                sound(q, "cataclysm:harbinger_laser", 1, 1);
                return true;
            });
            return true;
        };
        cataclysm("the_harbinger", "Ráfaga láser", MatiasGesture.SHOT, lasers);
        cataclysm("the_watcher", "Láser del vigilante", MatiasGesture.SHOT, lasers);
        cataclysm("the_leviathan", "Rayo abisal", MatiasGesture.SHOT, p -> {
            sound(p, "cataclysm:abyss_blast_only_charge", 1.5F, 1);
            after(p, 20, q -> {
                add(q, make(LEVIATHAN + "Abyss_Blast_Entity", type("cataclysm:abyss_blast"), q.level(), q, q.getX(), q.getEyeY() - .3, q.getZ(),
                        (q.yHeadRot + 90) * Mth.DEG_TO_RAD, -q.getXRot() * Mth.DEG_TO_RAD, 50, 90F, dmg(6), 0F), 0);
                sound(q, "cataclysm:abyss_blast_only_shoot", 1.5F, 1); shake(q, .1F);
                return true;
            });
            return true;
        });
        cataclysm("the_leviathan", "Orbes del abismo", MatiasGesture.RAISE, p -> {
            var t = target(p, 32);
            if (t.isEmpty()) return false;
            for (int i = 0; i < 5; i++) {
                var d = aim(p, (i - 2) * 25).add(0, .3, 0).normalize();
                var orb = (Entity) make(LEVIATHAN + "Abyss_Orb_Entity", p, d.x, d.y, d.z, p.level(), dmg(6), t.get());
                orb.setPos(p.getX() + d.x * 1.5, p.getEyeY() + .3, p.getZ() + d.z * 1.5);
                add(p, orb, 0);
            }
            sound(p, "cataclysm:leviathan_roar", 1, 1.1F);
            return true;
        });
        cataclysm("ancient_remnant,cataclysm:modern_remnant", "Estelas del desierto", MatiasGesture.SLAM, p -> {
            // They hang over the enemies (from the roof, if there is one) and fall.
            for (int side = -1; side <= 1; side++) line(p, 12, 2.5, 1.25, side * 1.6, (x, y, z, yaw, i) ->
                    add(p, make(SHOTS + "Ancient_Desert_Stele_Entity", p.level(), x, roof(p, x, y, z, 9) - 3, z, yaw, 5 + i * 2, dmg(8), p), 0));
            sound(p, "cataclysm:remnant_stomp", 1.5F, 1); shake(p, .15F);
            return true;
        });
        cataclysm("ancient_remnant,cataclysm:modern_remnant", "Tormentas de arena", MatiasGesture.RAISE, p -> {
            for (int i = 0; i < 3; i++) {
                float a = Mth.TWO_PI * i / 3;
                add(p, make(EFFECTS + "Sandstorm_Entity", p.level(), p.getX() + Mth.cos(a) * 6, p.getY(), p.getZ() + Mth.sin(a) * 6, 160, a, p), 6);
            }
            sound(p, "cataclysm:remnant_roar", 1.2F, 1);
            return true;
        });
        cataclysm("ancient_remnant,cataclysm:modern_remnant", "Pisotón sísmico", MatiasGesture.SLAM, p -> { sound(p, "cataclysm:remnant_shockwave", 1.5F, 1); return quake(p, 12, 360); });
        cataclysm("maledictus", "Alabardas fantasma", MatiasGesture.SLAM, p -> {
            for (int k = 1; k <= 2; k++) { final int r = k; ring(p, ground(p, 20), 4 + 4 * (k - 1), 1.5 * k, (x, y, z, yaw, i) -> halberd(p, x, y, z, yaw, r * 6)); }
            line(p, 8, 2, 1.7, 0, (x, y, z, yaw, i) -> halberd(p, x, y, z, yaw, i * 2));
            sound(p, "cataclysm:maledictus_battle_cry", 1, 1);
            return true;
        });
        cataclysm("maledictus", "Flechas espectrales", MatiasGesture.SHOT, p -> {
            sound(p, "cataclysm:maledictus_bow_pull", 1, 1);
            var t = target(p, 32);
            after(p, 10, q -> {
                for (int i = -2; i <= 2; i++) {
                    var arrow = (AbstractArrow) (t.isPresent() ? make(SHOTS + "Phantom_Arrow_Entity", q.level(), q, t.get()) : make(SHOTS + "Phantom_Arrow_Entity", q.level(), q));
                    arrow.setBaseDamage(dmg(7));
                    shoot(q, arrow, 0, i * 8, 1.8F, 0);
                }
                q.level().playSound(null, q.getX(), q.getY(), q.getZ(), net.minecraft.sounds.SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1, .8F);
                return true;
            });
            return true;
        });
        cataclysm("scylla", "Lanzas del rayo", MatiasGesture.SHOT, p -> {
            for (int i = -1; i <= 1; i++) spear(p, "Lightning_Spear_Entity", i * 10);
            sound(p, "cataclysm:scylla_roar", 1, 1);
            return true;
        });
        cataclysm("scylla", "Serpientes de la tormenta", MatiasGesture.RAISE, p -> {
            var t = target(p, 28);
            if (t.isEmpty()) return false;
            // Each one rises eight blocks from the enemy, on either side: that is as far as it bites.
            Vec3 d = flat(p), foe = t.get().position();
            for (int i = 0; i < 2; i++) {
                double side = i == 0 ? -7.2 : 7.2, x = foe.x - d.z * side - d.x * 3.5, z = foe.z + d.x * side - d.z * 3.5;
                var to = foe.subtract(x, p.getY(), z);
                add(p, make(SHOTS + "Storm_Serpent_Entity", p.level(), x, floor(p, x, p.getY(), z), z, (float) Mth.atan2(to.z, to.x), i * 8, p, dmg(9), t.get(), i == 0), 0);
            }
            return true;
        });
        cataclysm("scylla", "Tormenta eléctrica", MatiasGesture.RAISE, p -> {
            var at = ground(p, 28);
            add(p, storm(p, at), 0);
            ring(p, at, 6, 4, (x, y, z, yaw, i) -> after(p, 4 + i * 3, q -> { add(q, storm(q, new Vec3(x, y, z)), 0); return true; }));
            sound(p, at, "cataclysm:super_lightning_strike", 1, 1);
            return true;
        });
        cataclysm("scylla", "Lanzas de agua", MatiasGesture.SHOT, p -> { for (int i = -2; i <= 2; i++) spear(p, "Water_Spear_Entity", i * 9); return true; });
        cataclysm("ignited_revenant", "Huesos ardientes", MatiasGesture.RAISE, p -> {
            for (int k = 0; k < 3; k++) after(p, k * 6, q -> {
                for (int i = 0; i < 8; i++) {
                    var d = Vec3.directionFromRotation(0, q.getYRot() + i * 45);
                    var bone = (Projectile) make(SHOTS + "Blazing_Bone_Entity", q.level(), dmg(6), q);
                    bone.setPos(q.getX() + d.x, q.getY() + 1.1, q.getZ() + d.z);
                    bone.shoot(d.x, .12, d.z, .6F, 1);
                    add(q, bone, 0);
                }
                return true;
            });
            return true;
        });
        cataclysm("ignited_revenant", "Aliento de ceniza", MatiasGesture.SHOT, p -> {
            sound(p, "cataclysm:revenant_breath", 1.5F, 1);
            for (int i = 0; i < 8; i++) after(p, i * 4, q -> {
                var d = MatiasAbilities.look(q);
                var breath = (Entity) make(SHOTS + "Ashen_Breath_Entity", type("cataclysm:ashen_breath"), q.level(), dmg(4), q);
                breath.absMoveTo(q.getX() + d.x, q.getEyeY() - .3, q.getZ() + d.z, q.getYRot(), q.getXRot());
                add(q, breath, 0);
                return true;
            });
            return true;
        });
        cataclysm("ignited_berserker", "Tajo ardiente", MatiasGesture.SLAM, p -> {
            MatiasAbilities.strike(p, 4, 14, .4);
            line(p, 7, 2, 1.4, 0, (x, y, z, yaw, i) -> jet(p, x, y, z, yaw, i * 2));
            sound(p, "cataclysm:axe_swing", 1.5F, 1);
            return true;
        });

        // ---------------------------------------------------------------- Bosses of Mass Destruction
        String b = "bosses_of_mass_destruction";
        move(b + ":lich", b, "Misiles de alma", MatiasGesture.SHOT, p -> {
            sound(p, b + ":missile_prepare", 1.5F, 1);
            for (int i = 0; i < 5; i++) {
                final int n = i;
                after(p, 10 + i * 2, q -> {
                    Consumer<LivingEntity> slow = e -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
                    shoot(q, make(BOMD + "MagicMissileProjectile", q, q.level(), slow, List.of()), (n - 2) * .6, 0, 1.6F, 9);
                    sound(q, b + ":missile_shoot", 1, 1);
                    return true;
                });
            }
            return true;
        });
        move(b + ":lich", b, "Cometa", MatiasGesture.RAISE, p -> {
            sound(p, b + ":comet_prepare", 1.5F, 1);
            after(p, 18, q -> {
                Consumer<Vec3> boom = at -> MatiasAbilities.blast(q, at, 4, 16);
                shoot(q, make(BOMD + "comet.CometProjectile", q, q.level(), boom, List.of()), 0, 0, 1.6F, 0);
                sound(q, b + ":comet_shoot", 1.5F, 1);
                return true;
            });
            return true;
        });
        move(b + ":obsidilith", b, "Erupción de obsidiana", MatiasGesture.SLAM, p -> {
            sound(p, b + ":obsidilith_prepare_attack", 1.5F, 1);
            var at = ground(p, 20);
            columns(p, at, 3, 22, "obsidilith_burst_indicator", "obsidilith_burst", "obsidilith_burst", 13, e -> {});
            return true;
        });
        move(b + ":obsidilith", b, "Oleada de fuego negro", MatiasGesture.SLAM, p -> {
            sound(p, b + ":obsidilith_prepare_attack", 1.5F, .8F);
            line(p, 7, 2.5, 2, 0, (x, y, z, yaw, i) -> columns(p, new Vec3(x, y, z), 1.5, 12 + i * 4, "obsidilith_wave_indicator", "obsidilith_wave", "obsidilith_wave", 10, e -> e.setSecondsOnFire(5)));
            return true;
        });
        move(b + ":void_blossom", b, "Bola de esporas", MatiasGesture.SHOT, p -> {
            sound(p, b + ":spore_prepare", 1.5F, 1);
            java.util.function.Predicate<EntityHitResult> any = hit -> hit.getEntity() != p;
            after(p, 12, q -> { shoot(q, make(BOMD + "SporeBallProjectile", q, q.level(), any), 0, 0, 1.1F, 0); return true; });
            return true;
        });
        move(b + ":void_blossom", b, "Pétalos cortantes", MatiasGesture.SHOT, p -> {
            Consumer<LivingEntity> none = e -> {};
            for (int k = 0; k < 3; k++) after(p, k * 6, q -> {
                for (int i = -2; i <= 2; i++) shoot(q, make(BOMD + "PetalBladeProjectile", q, q.level(), none, List.of(), i * 30F), 0, i * 9, 1.3F, 7);
                sound(q, b + ":petal_blade", 1.2F, 1);
                return true;
            });
            return true;
        });
        move(b + ":void_blossom", b, "Espinas del vacío", MatiasGesture.SLAM, p -> {
            sound(p, b + ":spike_indicator", 1.5F, 1);
            columns(p, p.position(), 5, 20, "void_blossom_spike_indicator", "petal", "void_blossom_spike", 12, e -> e.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1)));
            return true;
        });
        move(b + ":gauntlet", b, "Láser del guantelete", MatiasGesture.SHOT, p -> {
            sound(p, b + ":gauntlet_laser_charge", 1.5F, 1);
            for (int i = 0; i < 14; i++) after(p, 24 + i * 3, q -> { ray(q, 24, 5, new DustParticleOptions(new Vector3f(1, .15F, .2F), 1.6F)); return true; });
            return true;
        });
        move(b + ":gauntlet", b, "Puñetazo giratorio", MatiasGesture.LEAN, p -> { sound(p, b + ":gauntlet_spin_punch", 1.5F, 1); return MatiasAbilities.dash(p, 1.8, true, 16, .5); });

        // ---------------------------------------------------------------- Mowzie's Mobs
        String m = "mowziesmobs";
        move(m + ":ferrous_wroughtnaut", m, "Hachazo que parte el suelo", MatiasGesture.SLAM, p -> {
            var axe = (Entity) make(MOWZ + "EntityAxeAttack", type(m + ":axe_attack"), p.level(), p, true);
            axe.absMoveTo(p.getX(), p.getEyeY(), p.getZ(), p.getYRot(), p.getXRot());
            add(p, axe, 0);
            after(p, 12, q -> MatiasAbilities.strike(q, 4.5, 14, .3));
            return true;
        });
        move(m + ":ferrous_wroughtnaut", m, "Barrido de hacha", MatiasGesture.SHOT, p -> {
            var axe = (Entity) make(MOWZ + "EntityAxeAttack", type(m + ":axe_attack"), p.level(), p, false);
            axe.absMoveTo(p.getX(), p.getEyeY(), p.getZ(), p.getYRot(), p.getXRot());
            add(p, axe, 0);
            after(p, 10, q -> { for (var e : near(q, q.position(), 4.5, 3)) MatiasAbilities.hurt(q, e, 11); return true; });
            return true;
        });
        move(m + ":umvuthi", m, "Rayo solar", MatiasGesture.SHOT, p -> {
            var beam = make(MOWZ + "EntitySolarBeam", type(m + ":solar_beam"), p.level(), p, p.getX(), p.getY() + 1.2, p.getZ(),
                    (p.yHeadRot + 90) * Mth.DEG_TO_RAD, -p.getXRot() * Mth.DEG_TO_RAD, 55);
            call(beam, "setHasPlayer", true);
            add(p, beam, 4);
            sound(p, m + ":laser", 2, 1);
            return true;
        });
        move(m + ":umvuthi", m, "Golpes de sol", MatiasGesture.RAISE, p -> {
            var at = ground(p, 28);
            for (int i = 0; i < 5; i++) {
                double a = p.getRandom().nextDouble() * Math.PI * 2, r = i == 0 ? 0 : 1.5 + p.getRandom().nextDouble() * 2.5;
                double x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r;
                after(p, i * 5, q -> { add(q, make(MOWZ + "EntitySunstrike", type(m + ":sunstrike"), q.level(), q, Mth.floor(x), Mth.floor(floor(q, x, at.y, z) - .1), Mth.floor(z)), 10); return true; });
            }
            return true;
        });
        move(m + ":frostmaw", m, "Bolas de hielo", MatiasGesture.SHOT, p -> {
            sound(p, m + ":frostmaw.iceballcharge", 1.5F, 1);
            for (int i = 0; i < 3; i++) after(p, 12 + i * 6, q -> { magic(q, "EntityIceBall", "ice_ball", 0, 1.6F, 9); sound(q, m + ":frostmaw.iceballshoot", 1.5F, 1); return true; });
            return true;
        });
        move(m + ":frostmaw", m, "Aliento helado", MatiasGesture.SHOT, p -> {
            sound(p, m + ":frostmaw.icebreathstart", 1.5F, 1); sound(p, m + ":frostmaw.icebreath", 1.5F, 1);
            for (int i = 0; i < 10; i++) after(p, 6 + i * 4, q -> {
                cone(q, 9, 4, ParticleTypes.SNOWFLAKE, e -> { e.setTicksFrozen(e.getTicksRequiredToFreeze() + 80); e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2)); });
                return true;
            });
            return true;
        });
        move(m + ":naga", m, "Escupitajo de ácido", MatiasGesture.SHOT, p -> {
            sound(p, m + ":naga.acidcharge", 1.5F, 1);
            after(p, 10, q -> { for (int i = -1; i <= 1; i++) magic(q, "EntityPoisonBall", "poison_ball", i * 10, 1.4F, 8); sound(q, m + ":naga.acidspit", 1.5F, 1); return true; });
            return true;
        });
        move(m + ":naga", m, "Vuelo rasante", MatiasGesture.LEAN, p -> { sound(p, m + ":naga.swoop", 1.5F, 1); return MatiasAbilities.dash(p, 1.8, true, 12, .3); });
        move(m + ":sculptor", m, "Columnas de piedra", MatiasGesture.SLAM, p -> { sound(p, m + ":sculptor.clap", 1.5F, 1); sound(p, m + ":geomancy.breaklarge", 1.5F, 1); return MatiasAbilities.slam(p, false); });

        // ---------------------------------------------------------------- Iron's Spells 'n Spellbooks: what /cast does, with their casting animation
        spell("dead_king", "Cráneo marchito", "wither_skull", 5); spell("dead_king", "Tajo de sangre", "blood_slash", 5);
        spell("dead_king", "Rayo que drena", "ray_of_siphoning", 5); spell("dead_king", "Tormenta de llamas", "blaze_storm", 5); spell("dead_king", "Levantar muertos", "raise_dead", 4);
        spell("archevoker", "Colmillos", "fang_strike", 6); spell("archevoker", "Petardo", "firecracker", 5); spell("archevoker", "Invocar vex", "summon_vex", 3);
        spell("cultist", "Agujas de sangre", "blood_needles", 5); spell("cultist", "Tajo de sangre", "blood_slash", 5); spell("cultist", "Rayo que drena", "ray_of_siphoning", 5);
        spell("cryomancer", "Cono de frío", "cone_of_cold", 6); spell("cryomancer", "Carámbano", "icicle", 8); spell("cryomancer", "Bloque de hielo", "ice_block", 4); spell("cryomancer", "Oso polar", "summon_polar_bear", 4);
        spell("pyromancer", "Tormenta de llamas", "blaze_storm", 6); spell("pyromancer", "Bomba de magma", "magma_bomb", 5); spell("pyromancer", "Aliento de fuego", "fire_breath", 6); spell("pyromancer", "Embestida ardiente", "burning_dash", 5);
        spell("necromancer", "Levantar muertos", "raise_dead", 4); spell("necromancer", "Misil mágico", "magic_missile", 8); spell("necromancer", "Carámbano", "icicle", 8);
        spell("priest", "Rayo guía", "guiding_bolt", 6); spell("priest", "Fuego fatuo", "wisp", 5); spell("priest", "Círculo de curación", "healing_circle", 5); spell("priest", "Ráfaga de viento", "gust", 5);
        spell("apothecarist", "Orbe de ácido", "acid_orb", 5); spell("apothecarist", "Flecha venenosa", "poison_arrow", 5); spell("apothecarist", "Aliento venenoso", "poison_breath", 6); spell("apothecarist", "Enjambre de luciérnagas", "firefly_swarm", 5);

        // ---------------------------------------------------------------- the smaller mods
        String il = "illagerinvasion", fuzs = "fuzs.illagerinvasion.world.entity.";
        move(il + ":necromancer", il, "Cráneos malditos", MatiasGesture.SHOT, p -> {
            for (int i = 0; i < 4; i++) after(p, i * 5, q -> { var d = MatiasAbilities.look(q); strikes(shoot(q, make(fuzs + "projectile.SkullBolt", q.level(), q, d.x, d.y, d.z), 0, 0, 1.6F, 9)); sound(q, il + ":entity.necromancer.shoot", 1, 1); return true; });
            return true;
        });
        move(il + ":invoker", il, "Colmillos del invocador", MatiasGesture.SLAM, p -> {
            for (int side = -1; side <= 1; side++) line(p, 12, 1.5, 1.25, side * 1.5, (x, y, z, yaw, i) -> add(p, make(fuzs + "monster.InvokerFangs", p.level(), x, y, z, yaw, i, p), 9));
            sound(p, il + ":entity.invoker.fangs", 1.2F, 1);
            return true;
        });
        move(il + ":firecaller", il, "Magma volador", MatiasGesture.SHOT, p -> {
            for (int i = -1; i <= 1; i++) { var d = aim(p, i * 12); shoot(p, make(fuzs + "projectile.FlyingMagma", p.level(), p, d.x, d.y, d.z), 0, i * 12, 1.6F, 11); }
            sound(p, il + ":entity.firecaller.cast", 1.2F, 1);
            return true;
        });
        String ff = "friendsandfoes", faf = "com.faboslav.friendsandfoes.common.entity.";
        move(ff + ":iceologer", ff, "Témpano gigante", MatiasGesture.RAISE, p -> {
            var t = target(p, 28);
            if (t.isEmpty()) return false;
            add(p, call(Class.forName(faf + "IceologerIceChunkEntity"), "createWithOwnerAndTarget", p.level(), p, t.get()), 14);
            sound(p, ff + ":entity.iceologer.cast_spell", 1.2F, 1);
            return true;
        });
        move(ff + ":wildfire", ff, "Escudos rotos", MatiasGesture.RAISE, p -> {
            for (int i = 0; i < 12; i++) {
                var d = Vec3.directionFromRotation(0, p.getYRot() + i * 30);
                var shard = (Entity) make(faf + "WildfireShieldDebrisEntity", p.level(), p, d);
                shard.setPos(p.getX() + d.x, p.getY() + 1, p.getZ() + d.z);
                shard.getPersistentData().putBoolean(CLEAN, true);
                add(p, shard, 8);
            }
            sound(p, ff + ":entity.wildfire.shield_break", 1.2F, 1);
            return true;
        });
        move("aether:sun_spirit", "aether", "Cristales de fuego", MatiasGesture.RAISE, p -> {
            for (int i = -1; i <= 1; i++) {
                var crystal = (Entity) make("com.aetherteam.aether.entity.projectile.crystal.FireCrystal", p.level(), p);
                fade(p, shoot(p, crystal, 0, i * 15, 1, 12), 120);
            }
            sound(p, "aether:entity.sun_spirit.shoot", 1.2F, 1);
            return true;
        });
        move("aether:valkyrie_queen", "aether", "Cristales de trueno", MatiasGesture.RAISE, p -> {
            var t = target(p, 32);
            if (t.isEmpty()) return false;
            for (int i = 0; i < 3; i++) {
                var crystal = (Entity) make("com.aetherteam.aether.entity.projectile.crystal.ThunderCrystal", type("aether:thunder_crystal"), p.level(), p, t.get());
                crystal.setPos(p.getEyePosition().add(aim(p, (i - 1) * 40)));
                crystal.setDeltaMovement(aim(p, (i - 1) * 40).scale(.5));
                // Before its time runs out: then it calls a real bolt, which burns.
                fade(p, add(p, crystal, 9), 200);
            }
            return true;
        });
        move("raided:electromancer", "raided", "Descargas", MatiasGesture.SHOT, p -> {
            for (int i = -1; i <= 1; i++) { var d = aim(p, i * 10); strikes(shoot(p, make("com.mrbysco.raided.entity.projectiles.LightningProjectile", p.level(), p, d.x, d.y, d.z), 0, i * 10, 1.6F, 9)); }
            return true;
        });
        move("hadean_breathe:hadean_ghast", "hadean_breathe", "Bola hadeana", MatiasGesture.SHOT, p -> {
            for (int i = 0; i < 2; i++) after(p, i * 10, q -> {
                var ball = (Entity) make("vzling.hadean.breathe.entity.projectile.EmpoweredHadeanFireballEntity", q, q.level(), false);
                ball.getPersistentData().putBoolean(CLEAN, true);
                shoot(q, ball, 0, 0, 1.4F, 12);
                q.level().playSound(null, q.getX(), q.getY(), q.getZ(), net.minecraft.sounds.SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1, .7F);
                return true;
            });
            return true;
        });
        move("dog:devourer_head,dog:devourer_tail", "dog", "Bolas de fuego cósmico", MatiasGesture.SHOT, p -> {
            for (int i = -2; i <= 2; i++) {
                var ball = (Projectile) make("it.yuruni.dog.entity.projectile.DogFireballEntity", type("dog:fireball"), p.level());
                ball.setOwner(p);
                shoot(p, ball, i * 2.5, i * 5, 1.2F, 10);
            }
            return true;
        });
        move("netherman:azazel,netherman:azazel_human", "netherman", "Almas de Azazel", MatiasGesture.SHOT, p -> {
            EntityType<?> soul = null;
            for (var e : ForgeRegistries.ENTITY_TYPES.getEntries()) if (e.getKey().location().getNamespace().equals("netherman") && e.getKey().location().getPath().contains("splash")) soul = e.getValue();
            if (soul == null) throw new ClassNotFoundException("netherman splash");
            for (int i = -1; i <= 1; i++) if (soul.create(p.level()) instanceof Projectile ball) { ball.setOwner(p); shoot(p, ball, 0, i * 12, 1.2F, 10); }
            sound(p, "netherman:roar", 1, 1);
            return true;
        });
    }
    private static void halberd(ServerPlayer p, double x, double y, double z, float yaw, int delay) throws ReflectiveOperationException {
        add(p, make(SHOTS + "Phantom_Halberd_Entity", p.level(), x, y, z, yaw, delay, p, dmg(8)), 0);
    }
    private static Object storm(ServerPlayer p, Vec3 at) throws ReflectiveOperationException {
        return make(EFFECTS + "Lightning_Storm_Entity", p.level(), at.x, at.y, at.z, 0F, -9, dmg(8), 0F, p, 2F);
    }
    private static void spear(ServerPlayer p, String kind, float angle) throws ReflectiveOperationException {
        var d = aim(p, angle);
        var spear = (Entity) make(SHOTS + kind, p, d, p.level(), dmg(9), .15);
        spear.setPos(p.getEyePosition().add(d.scale(1.5)));
        spear.setDeltaMovement(d);
        if (kind.startsWith("Lightning")) { call(spear, "setAreaDamage", dmg(5)); call(spear, "setAreaRadius", 1.5F); call(spear, "setHpDamage", 0F); }
        add(p, spear, 0);
    }
    private static void magic(ServerPlayer p, String kind, String id, float angle, float speed, float hit) throws ReflectiveOperationException {
        var ball = (Entity) make(MOWZ + kind, type("mowziesmobs:" + id), p.level(), p);
        var d = aim(p, angle);
        ball.absMoveTo(p.getX() + d.x, p.getEyeY() - .3 + d.y, p.getZ() + d.z, p.getYRot(), p.getXRot());
        ball.setDeltaMovement(d.scale(speed));
        add(p, ball, hit);
    }
    /** A projectile whose own hit is of nobody (or heals the undead): the hit is his instead. */
    private static void strikes(Object made) { ((Entity) made).getPersistentData().putBoolean(STRIKE, true); }
    private static void fade(ServerPlayer p, Object made, int ticks) { MatiasAbilities.later(p, ticks, q -> ((Entity) made).discard()); }
    private static void spell(String boss, String name, String id, int level) {
        // Its own player animation: no gesture of ours over it.
        move("irons_spellbooks:" + boss, "irons_spellbooks", name, MatiasGesture.NONE, p -> {
            var spell = call(Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry"), "getSpell", "irons_spellbooks:" + id);
            if (!spell.getClass().getName().toLowerCase(Locale.ROOT).contains(id.replace("_", ""))) throw new ClassNotFoundException("spell " + id);
            @SuppressWarnings({"unchecked", "rawtypes"}) Object source = Enum.valueOf((Class) Class.forName("io.redspace.ironsspellbooks.api.spells.CastSource"), "COMMAND");
            return (boolean) call(spell, "attemptInitiateCast", ItemStack.EMPTY, level, p.level(), p, source, false, "command");
        });
    }
    /** Bosses of Mass Destruction's rising columns: the floor warns, then each one bursts. */
    private static void columns(ServerPlayer p, Vec3 at, double r, int delay, String warn, String burst, String noise, float hit, Consumer<LivingEntity> extra) {
        String mod = "bosses_of_mass_destruction:";
        var spots = new ArrayList<Vec3>();
        for (double x = -r; x <= r; x += 1.25) for (double z = -r; z <= r; z += 1.25)
            if (x * x + z * z <= r * r) spots.add(new Vec3(at.x + x, floor(p, at.x + x, at.y, at.z + z), at.z + z));
        var warning = particle(mod + warn, ParticleTypes.SMOKE);
        for (var s : spots) level(p).sendParticles(warning, s.x, s.y + .1, s.z, 1, 0, 0, 0, 0);
        after(p, delay, q -> {
            var rising = particle(mod + burst, ParticleTypes.SOUL_FIRE_FLAME);
            for (var s : spots) level(q).sendParticles(rising, s.x, s.y + 1.2, s.z, 4, .15, 1, .15, .05);
            sound(q, at, mod + noise, 1.5F, 1);
            for (var e : near(q, at, r + .5, 4)) { MatiasAbilities.hurt(q, e, hit); e.push(0, .5, 0); e.hurtMarked = true; extra.accept(e); }
            return true;
        });
    }
    /** One pulse of a beam that follows his eyes. */
    private static void ray(ServerPlayer p, double range, float hit, ParticleOptions look) {
        Vec3 from = p.getEyePosition().subtract(0, .25, 0), to = MatiasAbilities.aimPoint(p, range), d = to.subtract(from);
        int n = Math.max(1, (int) (d.length() * 3));
        for (int i = 2; i <= n; i++) { var at = from.add(d.scale(i / (double) n)); level(p).sendParticles(look, at.x, at.y, at.z, 1, .03, .03, .03, 0); }
        for (var e : level(p).getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1), e -> e.isAlive() && !MatiasAbilities.friend(p, e)))
            if (e.getBoundingBox().inflate(.4).clip(from, from.add(d.scale(1.05))).isPresent()) MatiasAbilities.hurt(p, e, hit);
    }
    private static void cone(ServerPlayer p, double range, float hit, ParticleOptions look, Consumer<LivingEntity> extra) {
        Vec3 from = p.getEyePosition().subtract(0, .3, 0), d = MatiasAbilities.look(p);
        var r = p.getRandom();
        for (int i = 0; i < 40; i++) {
            var v = d.add((r.nextDouble() - .5) * .6, (r.nextDouble() - .5) * .5, (r.nextDouble() - .5) * .6).scale(.8);
            level(p).sendParticles(look, from.x + d.x, from.y + d.y, from.z + d.z, 0, v.x, v.y, v.z, 1);
        }
        for (var e : near(p, p.position(), range, range)) {
            var to = e.getBoundingBox().getCenter().subtract(from);
            if (to.length() > range || to.normalize().dot(d) < .8 || !p.hasLineOfSight(e)) continue;
            MatiasAbilities.hurt(p, e, hit); extra.accept(e);
        }
    }

    // ================================================================== the creature's own voice, for every imitation
    private static final Map<String, Optional<SoundEvent>> VOICES = new HashMap<>();
    /** The sound of a modpack creature that goes best with an attack, if its mod has one. */
    static Optional<SoundEvent> voice(String id) {
        return VOICES.computeIfAbsent(id, k -> {
            var key = ResourceLocation.tryParse(k);
            if (key == null) return Optional.empty();
            String path = key.getPath(), first = path.contains("_") ? path.substring(path.lastIndexOf('_') + 1) : path;
            SoundEvent best = null;
            int most = 0;
            for (var e : ForgeRegistries.SOUND_EVENTS.getEntries()) {
                var at = e.getKey().location();
                String s = at.getPath();
                if (!at.getNamespace().equals(key.getNamespace())) continue;
                int score = s.contains(path) ? 20 : first.length() > 3 && s.contains(first) ? 10 : 0;
                if (score == 0 || s.matches(".*(death|dead|die|hurt|step|music|theme|disc|damage).*")) continue;
                String[] words = {"idle", "ambient", "charge", "scream", "roar", "shoot", "cast", "attack"};
                for (int i = 0; i < words.length; i++) if (s.contains(words[i])) score += i + 1;
                if (score > most || score == most && best != null && s.compareTo(best.getLocation().getPath()) < 0) { most = score; best = e.getValue(); }
            }
            return Optional.ofNullable(best);
        });
    }

    // ================================================================== the rules
    private static boolean marked(@Nullable Entity e) { return e != null && MatiasAbilities.isSafe(e); }
    @Nullable private static Casting casting(@Nullable Entity e) {
        if (!(e instanceof ServerPlayer p)) return null;
        var c = CASTING.get(p.getUUID());
        if (c == null) return null;
        if (CharacterAbilities.now(p) <= c.until && CharacterAbilities.now(p) >= c.start) return c;
        CASTING.remove(p.getUUID());
        return null;
    }
    /** A hit of the attack he is casting: from something marked, or of a kind of damage its mod made. */
    private static boolean his(DamageSource source, Casting c) {
        return marked(source.getDirectEntity()) || source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals(c.mod)).orElse(false);
    }
    /** What an attack spawns by itself later (the jets of a bomb, the parts of a spell) is his too. */
    @SubscribeEvent
    public static void joins(EntityJoinLevelEvent event) {
        var e = event.getEntity();
        if (CASTING.isEmpty() || event.getLevel().isClientSide || event.loadedFromDisk() || e instanceof LivingEntity || marked(e)) return;
        var key = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        if (key == null) return;
        if (e instanceof Projectile ball) {
            var c = casting(ball.getOwner());
            if (c != null && c.mod.equals(key.getNamespace())) MatiasAbilities.safe(e);
            return;
        }
        for (var player : event.getLevel().players()) {
            var c = casting(player);
            if (c != null && c.mod.equals(key.getNamespace()) && player.distanceToSqr(e) < NEAR * NEAR) { MatiasAbilities.safe(e); return; }
        }
    }
    @SubscribeEvent
    public static void griefing(EntityMobGriefingEvent event) {
        if (marked(event.getEntity()) || casting(event.getEntity()) != null) event.setResult(Event.Result.DENY);
    }
    /** An explosion of his attacks, also those that name no one: the caster behind it, or null if it is not his. */
    @Nullable static ServerPlayer caster(net.minecraft.world.level.Explosion boom, Level level) {
        var direct = boom.getDirectSourceEntity();
        if (direct instanceof ServerPlayer p) return casting(p) != null ? p : null;
        if (direct != null || CASTING.isEmpty()) return null;
        for (var ball : level.getEntitiesOfClass(Projectile.class, new AABB(boom.getPosition(), boom.getPosition()).inflate(1.5), MatiasForeign::marked))
            if (ball.getOwner() instanceof ServerPlayer p) return p;
        return null;
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void spares(LivingAttackEvent event) {
        if (event.getSource().getEntity() == null) { if (!CASTING.isEmpty() && orphan(event.getSource()) && pet(event.getEntity())) event.setCanceled(true); return; }
        var c = casting(event.getSource().getEntity());
        if (c == null || !(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        if (!MatiasAbilities.friend(p, event.getEntity())) {
            // Every shot of a volley counts, also those that land together.
            if (event.getSource().getDirectEntity() instanceof Projectile ball && marked(ball) && !c.mod.equals("irons_spellbooks")) event.getEntity().invulnerableTime = 0;
            return;
        }
        if (his(event.getSource(), c) || CharacterAbilities.now(p) - c.start < 40) event.setCanceled(true);
    }
    /** Poison, frost and burns name no one: the ones his attacks leave behind. */
    private static boolean orphan(DamageSource source) {
        return source.getDirectEntity() == null && (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LIGHTNING_BOLT));
    }
    /** A friend of someone casting nearby. */
    private static boolean pet(LivingEntity e) {
        for (var player : e.level().players()) if (casting(player) != null && player != e && player.distanceToSqr(e) < 48 * 48 && MatiasAbilities.friend((ServerPlayer) player, e)) return true;
        return false;
    }
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hits(LivingHurtEvent event) {
        if (event.getSource().getEntity() == null && !CASTING.isEmpty() && event.getSource().is(DamageTypes.FREEZE)) {
            // Frostmaw's ice balls: the frost around one of his is as strong as his hit, and the kill is his.
            for (var ball : event.getEntity().level().getEntities(event.getEntity(), event.getEntity().getBoundingBox().inflate(3), MatiasForeign::marked)) {
                float own = ball.getPersistentData().getFloat(HIT);
                if (own <= 0) continue;
                event.setAmount(Math.min(own, MatiasBalance.BOOST_HIT_CAP));
                for (var player : event.getEntity().level().players()) if (casting(player) != null && player.distanceToSqr(event.getEntity()) < 48 * 48) { event.getEntity().setLastHurtByPlayer(player); break; }
                return;
            }
        }
        var c = casting(event.getSource().getEntity());
        if (c == null || !his(event.getSource(), c)) return;
        var direct = event.getSource().getDirectEntity();
        float own = direct == null ? 0 : direct.getPersistentData().getFloat(HIT);
        float amount = own > 0 ? own : direct instanceof LivingEntity || direct == null ? Math.max(event.getAmount(), c.mod.equals("bosses_of_mass_destruction") ? c.hit : 0) : event.getAmount();
        event.setAmount(Math.min(amount, MatiasBalance.BOOST_HIT_CAP));
    }
    /** The fire some of them leave where they land goes out at once (only the one they lit). */
    @SubscribeEvent
    public static void lands(ProjectileImpactEvent event) {
        var ball = event.getProjectile();
        if (!(ball.level() instanceof ServerLevel level) || !marked(ball) || !(ball.getOwner() instanceof ServerPlayer p)) return;
        if (ball.getPersistentData().getBoolean(STRIKE) && event.getRayTraceResult() instanceof EntityHitResult hit) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            if (!(hit.getEntity() instanceof LivingEntity e) || MatiasAbilities.friend(p, e)) return;
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().indirectMagic(ball, p), ball.getPersistentData().getFloat(HIT));
            level.sendParticles(ParticleTypes.SMOKE, ball.getX(), ball.getY(), ball.getZ(), 15, .25, .25, .25, .03);
            ball.discard();
        } else if (ball.getPersistentData().getBoolean(CLEAN)) clean(p, level, event.getRayTraceResult().getLocation());
    }
    static void clean(ServerPlayer p, ServerLevel level, Vec3 where) {
        var at = BlockPos.containing(where);
        var empty = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(at.offset(-3, -3, -3), at.offset(3, 3, 3))) if (level.isEmptyBlock(pos)) empty.add(pos.immutable());
        MatiasAbilities.later(p, 1, q -> { for (var pos : empty) if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock) level.removeBlock(pos, false); });
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { CASTING.clear(); NEXT.clear(); GESTURES.clear(); }
}

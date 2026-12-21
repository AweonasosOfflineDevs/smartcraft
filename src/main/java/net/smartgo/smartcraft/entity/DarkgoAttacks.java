package net.smartgo.smartcraft.entity;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.smartgo.smartcraft.entity.Darkgo.Ability;
import net.smartgo.smartcraft.entity.Darkgo.State;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Darkgo's attacks for every phase (server side) and his melee defense:
 * <ul>
 * <li><b>Tajo Fantasma</b>: still, he draws a sword and takes aim; a red strip on the ground shows the cut's path.
 * Then he dashes along it, cutting everything on the line.</li>
 * <li><b>Caída del Servidor</b>: crouches, leaps high (a flip in the air) and crashes next to a player, shown by a
 * red circle; rings of spikes burst out of the ground around him, each cracking the floor first.</li>
 * <li><b>Tormenta del Servidor</b>: rises like the Legión and throws waves of bolts within 20 blocks, every mark
 * shown on the ground before it strikes; each wave is a pattern (scattered, aimed at players, a ring, a cross,
 * a grid).</li>
 * <li><b>Defense</b>: 70 % of melee hits miss: he slips aside, or pulls a shield out and blocks.</li>
 * </ul>
 */
final class DarkgoAttacks {
    private final Darkgo d;
    DarkgoAttacks(Darkgo d) { this.d = d; }

    /** FX packet kinds, see client DarkgoFxClient. */
    static final int FX_WARN_CIRCLE = 0, FX_WARN_LINE = 1, FX_BOLT = 2, FX_SPIKE = 3, FX_WARN_SQUARE = 4, FX_WARN_ARC = 5, FX_SLASH = 6, FX_RIFT = 10, FX_DOME = 11, FX_SHATTER = 12, FX_SHADOW_END = 13, FX_WAVE = 14, FX_RIFT_END = 15,
            FX_CUBE_ORB = 16, FX_CUBE_BEAM = 17, FX_CUBE_BOOM = 18, FX_CORE_BREAK = 19, FX_CUBE_NUKE = 20,
            FX_COLUMN = 7, FX_SHADOW = 8, FX_CRACK = 9,
            // Phase 3: blue screen (size = range), a safe square (size = half side), lag glitch (x2 = the player's id), the shutdown.
            FX_BSOD = 21, FX_SAFE = 22, FX_LAG = 23, FX_SHUTDOWN = 24;

    ServerLevel server() { return d.level() instanceof ServerLevel s ? s : null; }
    void fx(int kind, Vec3 a, double x2, double z2, float size, int ticks) {
        AbilityNetwork.darkgoFx(d, kind, a.x, a.y, a.z, x2, z2, size, ticks);
    }
    /** Living things an attack may hit: not Darkgo, not his summons, not creative or spectator players. */
    boolean hittable(LivingEntity e) {
        if (e == d || !e.isAlive() || e.getPersistentData().hasUUID(Darkgo.SUMMON_CAST)) return false;
        return !(e instanceof Player p) || (!p.isCreative() && !p.isSpectator());
    }
    /**
     * Standing spot on solid ground at (x, z) near height y0, or null. Thin things on the floor (snow layers, carpets,
     * pressure plates) count as floor: the spot is on top of them, so warnings drawn there are not hidden under them.
     */
    Vec3 ground(double x, double z, double y0) {
        var level = d.level();
        int bx = Mth.floor(x), bz = Mth.floor(z);
        for (int y = Mth.floor(y0) + 3; y >= Mth.floor(y0) - 6; y--) {
            BlockPos pos = new BlockPos(bx, y, bz), below = pos.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
            var state = level.getBlockState(pos);
            var collision = state.getCollisionShape(level, pos);
            if (!collision.isEmpty() && collision.max(Direction.Axis.Y) > .5) continue;
            var shape = state.getShape(level, pos);
            double top = shape.isEmpty() ? 0 : Math.min(.5, shape.max(Direction.Axis.Y));
            if (!level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) continue;
            return new Vec3(x, y + top, z);
        }
        return null;
    }
    boolean roomAt(Vec3 p) { return d.level().noCollision(d, d.getDimensions(d.getPose()).makeBoundingBox(p)); }
    void faceDir(Vec3 dir) {
        float yaw = (float)(Mth.atan2(dir.z, dir.x) * (180 / Math.PI)) - 90;
        d.setYRot(yaw); d.setYHeadRot(yaw); d.setYBodyRot(yaw);
    }
    void still() { d.getNavigation().stop(); d.xxa = d.zza = 0; d.setDeltaMovement(Vec3.ZERO); }
    private <T> T pick(List<T> list) { return list.get(d.getRandom().nextInt(list.size())); }

    // ================================================================ Tajo Fantasma
    private Player slashTarget;
    private Vec3 slashFrom = Vec3.ZERO, slashTo = Vec3.ZERO;
    private final Set<UUID> slashHit = new HashSet<>();

    boolean startSlash() {
        List<Player> targets = d.fighters(DarkgoBalance.SLASH_RANGE);
        if (targets.isEmpty()) return false;
        slashTarget = pick(targets);
        still(); d.face(slashTarget);
        d.setState(State.SLASH_DRAW);
        d.playSound(SoundEvents.WITHER_SKELETON_AMBIENT, 1.5F, .5F);
        return true;
    }
    void slashDrawTick() {
        still();
        if (slashTarget != null && slashTarget.isAlive()) d.face(slashTarget);
        int t = d.stateTicks();
        if (t == DarkgoBalance.SLASH_DRAW_ITEM_TICK) {
            d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
            d.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE, 1.5F, .8F);
            d.playSound(SoundEvents.TRIDENT_RETURN, 1, .6F);
        }
        if (t < DarkgoBalance.SLASH_DRAW_TICKS) return;
        // The cut is aimed now and does not follow anyone any more: the strip shows exactly where it will go.
        Vec3 aim = slashTarget != null && slashTarget.isAlive() ? slashTarget.position() : d.position().add(d.getLookAngle());
        Vec3 dir = new Vec3(aim.x - d.getX(), 0, aim.z - d.getZ());
        if (dir.lengthSqr() < 1.0E-4) dir = Vec3.directionFromRotation(0, d.getYRot());
        dir = dir.normalize();
        slashFrom = d.position();
        double reach = 0;
        for (double s = .5; s <= DarkgoBalance.SLASH_LENGTH; s += .5) { if (!roomAt(slashFrom.add(dir.scale(s)))) break; reach = s; }
        slashTo = slashFrom.add(dir.scale(reach));
        faceDir(dir);
        Vec3 floor = ground(slashFrom.x, slashFrom.z, slashFrom.y), floorEnd = ground(slashTo.x, slashTo.z, slashTo.y);
        double fy = floor != null ? floor.y : slashFrom.y;
        fx(FX_WARN_LINE, new Vec3(slashFrom.x, fy, slashFrom.z), slashTo.x, slashTo.z, (float)(DarkgoBalance.SLASH_HIT_RADIUS * 2), DarkgoBalance.SLASH_AIM_TICKS);
        // The big cut at the end of the dash: a half circle in front of where he stops.
        fx(FX_WARN_ARC, new Vec3(slashTo.x, floorEnd != null ? floorEnd.y : fy, slashTo.z), slashTo.x + dir.x, slashTo.z + dir.z,
                (float)DarkgoBalance.SLASH_ARC_RADIUS, DarkgoBalance.SLASH_AIM_TICKS + 3);
        d.setState(State.SLASH_AIM);
        d.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.2F, 1.4F);
    }
    void slashAimTick() {
        still();
        faceDir(slashTo.subtract(slashFrom));
        int t = d.stateTicks();
        ServerLevel server = server();
        if (server != null && t % 2 == 0) {
            Vec3 hand = d.position().add(0, 1, 0);
            server.sendParticles(Darkgo.DARK, hand.x, hand.y, hand.z, 4, .5, .4, .5, .02);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 1, .4, .3, .4, .05);
        }
        if (t == DarkgoBalance.SLASH_AIM_TICKS - 6) d.playSound(SoundEvents.ENDER_DRAGON_GROWL, .6F, 1.8F);
        if (t >= DarkgoBalance.SLASH_AIM_TICKS) {
            slashHit.clear();
            d.setState(State.SLASH_DASH);
            d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.5F, .6F);
            d.playSound(SoundEvents.TRIDENT_RIPTIDE_1, 1.5F, 1.4F);
        }
    }
    void slashDashTick() {
        Vec3 before = d.position(), left = slashTo.subtract(before);
        left = new Vec3(left.x, 0, left.z);
        double dist = left.length();
        if (dist > .05) d.move(MoverType.SELF, left.scale(Math.min(DarkgoBalance.SLASH_SPEED, dist) / dist));
        d.setDeltaMovement(Vec3.ZERO);
        Vec3 after = d.position();
        cutAlong(before, after);
        ServerLevel server = server();
        if (server != null) {
            Vec3 mid = before.add(after).scale(.5);
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, mid.x, mid.y + 1, mid.z, 2, .6, .2, .6, 0);
            server.sendParticles(Darkgo.DARK, mid.x, mid.y + 1, mid.z, 10, .8, .5, .8, .02);
        }
        boolean stuck = after.distanceToSqr(before) < .01 && dist > .05;
        if (dist <= DarkgoBalance.SLASH_SPEED || stuck || d.stateTicks() > 12) {
            bigCut();
            d.setState(State.SLASH_RECOVER);
        }
    }
    private void cutAlong(Vec3 a, Vec3 b) {
        double r = DarkgoBalance.SLASH_HIT_RADIUS;
        AABB box = new AABB(a, b).inflate(r, 0, r).expandTowards(0, 2.2, 0);
        Vec3 ab = b.subtract(a);
        double len2 = Math.max(1.0E-6, ab.x * ab.x + ab.z * ab.z);
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, box, this::hittable)) {
            double k = Mth.clamp(((e.getX() - a.x) * ab.x + (e.getZ() - a.z) * ab.z) / len2, 0, 1);
            double dx = e.getX() - (a.x + ab.x * k), dz = e.getZ() - (a.z + ab.z * k);
            if (Math.sqrt(dx * dx + dz * dz) > r + e.getBbWidth() / 2 || !slashHit.add(e.getUUID())) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.SLASH_DAMAGE);
            // Thrown out of the cut's line.
            Vec3 side = new Vec3(-ab.z, 0, ab.x).normalize();
            if (side.dot(new Vec3(dx, 0, dz)) < 0) side = side.scale(-1);
            e.knockback(1.1, -side.x, -side.z);
            e.hurtMarked = true;
            ServerLevel server = server();
            if (server != null) server.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 20, .3, .4, .3, .5);
        }
    }
    /** The big horizontal cut where the dash ends: everything in the half circle in front of him. */
    private void bigCut() {
        Vec3 dir = slashTo.subtract(slashFrom);
        dir = new Vec3(dir.x, 0, dir.z);
        dir = dir.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, d.getYRot()) : dir.normalize();
        Vec3 c = d.position();
        double r = DarkgoBalance.SLASH_ARC_RADIUS;
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(r, 1.5, r), this::hittable)) {
            Vec3 to = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            if (to.length() > r + e.getBbWidth() / 2 || to.dot(dir) < -e.getBbWidth() / 2 || !slashHit.add(e.getUUID())) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.SLASH_DAMAGE);
            Vec3 push = to.lengthSqr() < 1.0E-4 ? dir : to.normalize();
            e.knockback(1.3, -push.x, -push.z);
            e.hurtMarked = true;
            ServerLevel server = server();
            if (server != null) server.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 20, .3, .4, .3, .5);
        }
        fx(FX_SLASH, c.add(0, 1.1, 0), c.x + dir.x, c.z + dir.z, (float)r, 7);
        d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, .45F);
        d.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2, .5F);
        ServerLevel server = server();
        if (server != null) for (int i = -4; i <= 4; i++) {
            double a = Math.atan2(dir.z, dir.x) + i * Math.PI / 8;
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x + Math.cos(a) * r * .6, c.y + 1, c.z + Math.sin(a) * r * .6, 1, 0, 0, 0, 0);
        }
    }
    void slashRecoverTick() {
        still();
        int t = d.stateTicks();
        if (t == DarkgoBalance.SLASH_RECOVER_TICKS - 5) {
            d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            d.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1.2F, .7F);
        }
        if (t >= DarkgoBalance.SLASH_RECOVER_TICKS) { slashTarget = null; d.setState(State.IDLE); d.abilityEnded(Ability.SLASH); }
    }

    // ================================================================ Caída del Servidor
    private Vec3 leapFrom = Vec3.ZERO, leapTo = Vec3.ZERO;
    /** Pending spikes: {x, y, z, tick of LEAP_LAND they burst at, ring}. */
    private final List<double[]> spikes = new ArrayList<>();
    private final Set<String> spikeHit = new HashSet<>();
    private int leapEnd;

    boolean startLeap() {
        List<Player> targets = d.fighters(DarkgoBalance.LEAP_RANGE);
        if (targets.isEmpty()) return false;
        Player target = pick(targets);
        Vec3 land = null;
        for (int attempt = 0; attempt < 10 && land == null; attempt++) {
            double a = d.getRandom().nextDouble() * Math.PI * 2, r = d.getRandom().nextDouble() * DarkgoBalance.LEAP_LAND_OFFSET;
            Vec3 g = ground(target.getX() + Math.cos(a) * r, target.getZ() + Math.sin(a) * r, target.getY());
            if (g != null && roomAt(g)) land = g;
        }
        if (land == null) return false;
        leapTo = land;
        still(); d.face(target);
        fx(FX_WARN_CIRCLE, leapTo, 0, 0, (float)leapRadius(), DarkgoBalance.LEAP_CROUCH_TICKS + DarkgoBalance.LEAP_AIR_TICKS);
        d.setState(State.LEAP_CROUCH);
        d.playSound(SoundEvents.RAVAGER_ROAR, 1.3F, 1.3F);
        return true;
    }
    void leapCrouchTick() {
        still();
        faceDir(leapTo.subtract(d.position()));
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 2 == 0)
            server.sendParticles(Darkgo.DARK, d.getX(), d.getY() + .2, d.getZ(), 6, .5, .1, .5, .03);
        if (d.stateTicks() == DarkgoBalance.LEAP_SWORD_TICK) {
            d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
            d.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE, 1.5F, .8F);
        }
        if (d.stateTicks() < DarkgoBalance.LEAP_CROUCH_TICKS) return;
        leapFrom = d.position();
        d.setNoGravity(true);
        d.setState(State.LEAP_AIR);
        d.playSound(SoundEvents.GENERIC_EXPLODE, .7F, 1.5F);
        d.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5F, .8F);
        if (server != null) {
            server.sendParticles(ParticleTypes.EXPLOSION, d.getX(), d.getY() + .2, d.getZ(), 2, .4, 0, .4, 0);
            ring(server, d.position(), 1.5, ParticleTypes.CLOUD, .3);
        }
    }
    private boolean two() { return d.phase() >= 2; }
    /** Caída del Servidor / Colapso (phase 2): bigger impact, more rings reaching farther. */
    private double leapRadius() { return two() ? DarkgoBalance.P2_LEAP_IMPACT_RADIUS : DarkgoBalance.LEAP_IMPACT_RADIUS; }
    void leapAirTick() {
        // Phase 2: sword_slam plays on the way down, so that its blow lands with him.
        if (two() && d.stateTicks() == Math.max(1, DarkgoBalance.LEAP_AIR_TICKS - DarkgoBalance.SWORD_SLAM_IMPACT)) d.playAnim(DarkgoAnim.SWORD_SLAM);
        float k = Math.min(1, d.stateTicks() / (float)DarkgoBalance.LEAP_AIR_TICKS);
        Vec3 p = leapFrom.lerp(leapTo, k).add(0, 4 * DarkgoBalance.LEAP_HEIGHT * k * (1 - k), 0);
        d.setPos(p.x, p.y, p.z);
        d.setDeltaMovement(Vec3.ZERO);
        faceDir(leapTo.subtract(leapFrom));
        if (k < 1) return;
        d.setNoGravity(false);
        land();
        d.setState(State.LEAP_LAND);
    }
    private void land() {
        ServerLevel server = server();
        // The sword goes into the ground in front of him (drawn there by the client while it is stuck).
        d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        Vec3 forward = Vec3.directionFromRotation(0, d.getYRot());
        Vec3 sword = d.position().add(forward.scale(DarkgoBalance.LEAP_SWORD_REACH));
        double r = leapRadius();
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, d.getBoundingBox().inflate(r, 1.5, r), this::hittable)) {
            if (e.distanceToSqr(d) > (r + .5) * (r + .5)) continue;
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().mobAttack(d), two() ? DarkgoBalance.P2_LEAP_DAMAGE : DarkgoBalance.LEAP_DAMAGE);
            e.knockback(1.2, d.getX() - e.getX(), d.getZ() - e.getZ());
            e.push(0, .45, 0);
            e.hurtMarked = true;
        }
        d.playSound(SoundEvents.GENERIC_EXPLODE, 2, .6F);
        d.playSound(SoundEvents.ANVIL_LAND, 1.2F, .5F);
        d.playSound(SoundEvents.TRIDENT_HIT_GROUND, 2, .5F);
        if (server != null) {
            var below = d.level().getBlockState(d.blockPosition().below());
            server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, below), sword.x, d.getY() + .1, sword.z, 80, 1.6, .1, 1.6, .3);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, sword.x, d.getY() + .3, sword.z, 20, .2, .2, .2, .4);
            server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, d.getX(), d.getY() + .3, d.getZ(), 1, 0, 0, 0, 0);
            ring(server, d.position(), 2, ParticleTypes.CLOUD, .5);
        }
        // Rings of spikes, outwards.
        spikes.clear(); spikeHit.clear(); leapEnd = DarkgoBalance.LEAP_LAND_TICKS;
        int rings = two() ? DarkgoBalance.P2_SPIKE_RINGS : DarkgoBalance.SPIKE_RINGS;
        double step = two() ? (DarkgoBalance.P2_SPIKE_REACH - DarkgoBalance.SPIKE_FIRST_RADIUS) / (rings - 1) : DarkgoBalance.SPIKE_RING_STEP;
        for (int ring = 0; ring < rings; ring++) {
            double radius = DarkgoBalance.SPIKE_FIRST_RADIUS + ring * step;
            int n = Math.max(6, (int)Math.round(Math.PI * 2 * radius / DarkgoBalance.SPIKE_SPACING));
            double offset = d.getRandom().nextDouble() * Math.PI * 2;
            int at = ring * DarkgoBalance.SPIKE_RING_DELAY + DarkgoBalance.SPIKE_WARMUP;
            for (int i = 0; i < n; i++) {
                double a = offset + i * Math.PI * 2 / n;
                Vec3 g = ground(sword.x + Math.cos(a) * radius, sword.z + Math.sin(a) * radius, d.getY());
                if (g == null) continue;
                spikes.add(new double[]{g.x, g.y, g.z, at, ring});
                fx(FX_SPIKE, g, 0, 0, .85F + d.getRandom().nextFloat() * .35F, at);
            }
            leapEnd = Math.max(leapEnd, at + 6);
        }
    }
    void leapLandTick() {
        still();
        int t = d.stateTicks();
        for (Iterator<double[]> it = spikes.iterator(); it.hasNext(); ) {
            double[] s = it.next();
            if (t < s[3]) continue;
            it.remove();
            double r = DarkgoBalance.SPIKE_HIT_RADIUS;
            AABB box = new AABB(s[0] - r, s[1], s[2] - r, s[0] + r, s[1] + DarkgoBalance.SPIKE_HEIGHT, s[2] + r);
            for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, box, this::hittable)) {
                if (!spikeHit.add((int)s[4] + ":" + e.getUUID())) continue;
                e.invulnerableTime = 0;
                e.hurt(d.damageSources().mobAttack(d), DarkgoBalance.SPIKE_DAMAGE);
                e.push(0, .55, 0);
                e.hurtMarked = true;
            }
        }
        if (t == leapEnd - DarkgoBalance.LEAP_PULL_BEFORE_END) {
            // Pulls the sword out of the ground...
            d.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
            d.playSound(SoundEvents.TRIDENT_RETURN, 1.2F, .6F);
        }
        if (t >= leapEnd) {
            // ...and puts it away.
            d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            d.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1, .7F);
            d.setState(State.IDLE); d.abilityEnded(Ability.LEAP);
        }
    }

    // ================================================================ Tormenta del Servidor
    /** CENTER (phase 2 only, always the last wave): the middle of the arena packed with bolts. */
    private enum Pattern { SCATTER, AIMED, RING, CROSS, GRID, CENTER }
    private Vec3 stormAnchor = Vec3.ZERO;
    private final List<Pattern> stormOrder = new ArrayList<>();
    /** Pending bolts: {x, y, z, CAST tick they strike at}. */
    private final List<double[]> bolts = new ArrayList<>();
    private int wave;

    boolean startStorm() {
        if (d.fighters(DarkgoBalance.STORM_RADIUS).isEmpty()) return false;
        stormAnchor = d.position();
        stormOrder.clear(); stormOrder.addAll(List.of(Pattern.SCATTER, Pattern.AIMED, Pattern.RING, Pattern.CROSS, Pattern.GRID));
        Collections.shuffle(stormOrder, new Random(d.getRandom().nextLong()));
        if (two()) stormOrder.add(Pattern.CENTER);
        bolts.clear(); wave = 0;
        still(); d.setNoGravity(true);
        d.hover(d.getY() + stormHeight());
        d.setState(State.STORM_RISE);
        d.playSound(SoundEvents.BEACON_ACTIVATE, 1.5F, .6F);
        d.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, .6F, 1.6F);
        return true;
    }
    /** Tormenta del Servidor / Apagón (phase 2): higher, one more wave, shorter warnings, harder bolts. */
    private double stormHeight() { return two() ? DarkgoBalance.P2_STORM_HEIGHT : DarkgoBalance.STORM_HEIGHT; }
    private int stormWaves() { return two() ? DarkgoBalance.P2_STORM_WAVES : DarkgoBalance.STORM_WAVES; }
    void stormRiseTick() {
        d.hover(stormAnchor.y + stormHeight());
        crackle();
        if (d.stateTicks() >= DarkgoBalance.STORM_RISE_TICKS) d.setState(State.STORM_CAST);
    }
    void stormCastTick() {
        d.hover(stormAnchor.y + stormHeight());
        crackle();
        int t = d.stateTicks();
        int interval = two() ? DarkgoBalance.P2_STORM_WAVE_INTERVAL : DarkgoBalance.STORM_WAVE_INTERVAL;
        if ((t - 1) % interval == 0 && wave < stormWaves()) {
            float damage = !two() ? DarkgoBalance.STORM_DAMAGE : wave == stormWaves() - 1 ? DarkgoBalance.P2_STORM_LAST_DAMAGE : DarkgoBalance.P2_STORM_DAMAGE;
            launch(stormOrder.get(wave % stormOrder.size()), t + (two() ? DarkgoBalance.P2_STORM_WARNING_TICKS : DarkgoBalance.STORM_WARNING_TICKS), damage);
            d.setMove(wave);
            wave++;
            d.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.5F, .7F);
        }
        for (Iterator<double[]> it = bolts.iterator(); it.hasNext(); ) {
            double[] b = it.next();
            if (t < b[3]) continue;
            it.remove();
            bolt(new Vec3(b[0], b[1], b[2]), (float)b[4]);
        }
        if (wave >= stormWaves() && bolts.isEmpty()) { d.setMove(-1); d.setState(State.STORM_FALL); }
    }
    void stormFallTick() {
        still();
        d.setDeltaMovement(0, -Darkgo.fallSpeed(d.stateTicks()), 0);
        if (d.onGround() || d.stateTicks() > 100) {
            d.abilityEnded(Ability.STORM);
            d.superheroLanding();
        }
    }
    private void crackle() {
        ServerLevel server = server();
        if (server != null && d.stateTicks() % 3 == 0)
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, d.getX(), d.getY() + d.getBbHeight() + .3, d.getZ(), 4, .5, .3, .5, .1);
    }
    /** One wave: its marks get a warning now and strike at CAST tick {@code at}. */
    private void launch(Pattern pattern, int at, float damage) {
        List<Vec3> marks = new ArrayList<>();
        double R = DarkgoBalance.STORM_RADIUS, cx = stormAnchor.x, cz = stormAnchor.z;
        var random = d.getRandom();
        switch (pattern) {
            case SCATTER -> {
                for (int i = 0; i < DarkgoBalance.STORM_SCATTER; i++) {
                    double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * R;
                    marks.add(new Vec3(cx + Math.cos(a) * r, 0, cz + Math.sin(a) * r));
                }
            }
            case AIMED -> {
                for (Player p : d.fighters(R + 8)) {
                    marks.add(new Vec3(p.getX(), 0, p.getZ()));
                    for (int i = 0; i < 2; i++) {
                        double a = random.nextDouble() * Math.PI * 2, r = 2 + random.nextDouble() * 2;
                        marks.add(new Vec3(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r));
                    }
                }
            }
            case RING -> {
                double r = 5 + random.nextDouble() * (R - 8);
                int n = (int)Math.round(Math.PI * 2 * r / DarkgoBalance.STORM_RING_SPACING);
                for (int i = 0; i < n; i++) marks.add(new Vec3(cx + Math.cos(i * Math.PI * 2 / n) * r, 0, cz + Math.sin(i * Math.PI * 2 / n) * r));
            }
            case CROSS -> {
                double a0 = random.nextDouble() * Math.PI / 2;
                for (int arm = 0; arm < 4; arm++) {
                    double a = a0 + arm * Math.PI / 2;
                    for (double r = 1.5; r <= R; r += DarkgoBalance.STORM_CROSS_SPACING) marks.add(new Vec3(cx + Math.cos(a) * r, 0, cz + Math.sin(a) * r));
                }
            }
            case GRID -> {
                double s = DarkgoBalance.STORM_GRID_SPACING, ox = random.nextDouble() * s, oz = random.nextDouble() * s;
                for (double x = -R + ox; x <= R; x += s) for (double z = -R + oz; z <= R; z += s)
                    if (x * x + z * z <= R * R) marks.add(new Vec3(cx + x, 0, cz + z));
            }
            case CENTER -> {
                // Squares edge to edge: the whole middle is struck; the way out is to be far from it.
                double s = DarkgoBalance.STORM_CENTER_SPACING, c = DarkgoBalance.STORM_CENTER_RADIUS;
                for (double x = -c; x <= c; x += s) for (double z = -c; z <= c; z += s)
                    if (x * x + z * z <= c * c) marks.add(new Vec3(cx + x, 0, cz + z));
            }
        }
        Set<Long> used = new HashSet<>();
        for (Vec3 m : marks) {
            // On the block grid: the warning is a square of whole blocks.
            double x = Math.floor(m.x) + .5, z = Math.floor(m.z) + .5;
            if (!used.add(BlockPos.asLong((int)Math.floor(x), 0, (int)Math.floor(z)))) continue;
            Vec3 g = ground(x, z, stormAnchor.y);
            if (g == null) continue;
            bolts.add(new double[]{g.x, g.y, g.z, at, damage});
            fx(FX_WARN_SQUARE, g, 0, 0, (float)DarkgoBalance.STORM_BOLT_HALF, at - d.stateTicks());
        }
    }
    /**
     * Legión punishment: one bolt with no warning, at random on the arena floor around {@code anchor}, or (RAIN_AIMED_SHARE
     * of the time) close to a random player in the fight.
     */
    void rainBolt(Vec3 anchor) {
        var rnd = d.getRandom();
        double x, z;
        var players = d.level().getEntitiesOfClass(Player.class, new AABB(anchor, anchor).inflate(DarkgoBalance.LEGION_MAX_RADIUS), e -> hittable(e) && e.distanceToSqr(anchor) <= DarkgoBalance.LEGION_MAX_RADIUS * DarkgoBalance.LEGION_MAX_RADIUS);
        if (!players.isEmpty() && rnd.nextFloat() < DarkgoBalance.RAIN_AIMED_SHARE) {
            Player p = players.get(rnd.nextInt(players.size()));
            x = p.getX() + (rnd.nextDouble() * 2 - 1) * DarkgoBalance.RAIN_AIM_SPREAD;
            z = p.getZ() + (rnd.nextDouble() * 2 - 1) * DarkgoBalance.RAIN_AIM_SPREAD;
        } else {
            double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * DarkgoBalance.LEGION_MAX_RADIUS;
            x = anchor.x + Math.cos(a) * r; z = anchor.z + Math.sin(a) * r;
        }
        Vec3 g = ground(Math.floor(x) + .5, Math.floor(z) + .5, anchor.y);
        if (g != null) bolt(g, DarkgoBalance.RAIN_DAMAGE);
    }
    /** Phase 3's passive bolts: one on a warned square. */
    void strike(Vec3 at, float damage) { bolt(at, damage); }
    /** Tests: one punishment bolt right here. */
    void rainBoltAt(Vec3 at) { bolt(at, DarkgoBalance.RAIN_DAMAGE); }
    private void bolt(Vec3 at, float damage) {
        fx(FX_BOLT, at, 0, 0, 1, 8);
        double r = DarkgoBalance.STORM_BOLT_HALF;
        // The whole warned square: anything whose feet overlap it.
        for (LivingEntity e : d.level().getEntitiesOfClass(LivingEntity.class, new AABB(at.x - r, at.y - 1, at.z - r, at.x + r, at.y + 3, at.z + r), this::hittable)) {
            e.invulnerableTime = 0;
            e.hurt(d.damageSources().lightningBolt(), damage);
        }
    }

    // ================================================================ defense against melee
    private LivingEntity defender;
    private Vec3 dodgeStep = Vec3.ZERO;

    private static boolean melee(DamageSource source) {
        return (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))
                && source.getEntity() instanceof LivingEntity && source.getDirectEntity() == source.getEntity();
    }
    /** True if the hit misses: dodged, blocked by the shield, or a new dodge/shield (70 % of melee hits while he fights normally). */
    boolean defend(DamageSource source) {
        State s = d.state();
        boolean melee = melee(source);
        if (s == State.SHIELD && (melee || source.is(DamageTypeTags.IS_PROJECTILE))) {
            d.playSound(SoundEvents.SHIELD_BLOCK, 1.2F, .9F + d.getRandom().nextFloat() * .2F);
            if (melee && source.getEntity() instanceof LivingEntity attacker) attacker.knockback(.5, d.getX() - attacker.getX(), d.getZ() - attacker.getZ());
            return true;
        }
        if (s == State.DODGE) return d.stateTicks() <= 5 && (melee || source.is(DamageTypeTags.IS_PROJECTILE));
        // Phase 2 also defends while recovering between sequences (CALM).
        if (!(s == State.IDLE || two() && s == State.CALM) || !melee) return false;
        LivingEntity attacker = (LivingEntity)source.getEntity();
        if (d.distanceTo(attacker) > 6 || d.getRandom().nextFloat() >= (two() ? DarkgoBalance.P2_DEFENSE_CHANCE : DarkgoBalance.DEFENSE_CHANCE)) return false;
        if (d.getRandom().nextBoolean() && dodge(attacker)) return true;
        shield(attacker);
        return true;
    }
    private boolean dodge(LivingEntity attacker) {
        Vec3 away = new Vec3(d.getX() - attacker.getX(), 0, d.getZ() - attacker.getZ());
        away = away.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, d.getYRot()).scale(-1) : away.normalize();
        int side = d.getRandom().nextBoolean() ? 1 : -1;
        for (int attempt = 0; attempt < 2; attempt++, side = -side) {
            Vec3 dir = new Vec3(-away.z * side, 0, away.x * side).scale(.85).add(away.scale(.5)).normalize();
            if (!roomAt(d.position().add(dir.scale(DarkgoBalance.DODGE_DISTANCE)))) continue;
            defender = attacker;
            dodgeStep = dir.scale(DarkgoBalance.DODGE_DISTANCE / 3);
            still(); d.face(attacker);
            d.setMove(side > 0 ? 1 : 0);
            d.setState(State.DODGE);
            d.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 1.9F);
            d.playSound(SoundEvents.PHANTOM_FLAP, 1, 1.6F);
            ServerLevel server = server();
            if (server != null) server.sendParticles(Darkgo.DARK, d.getX(), d.getY() + 1, d.getZ(), 14, .3, .7, .3, .02);
            return true;
        }
        return false;
    }
    void dodgeTick() {
        int t = d.stateTicks();
        if (t <= 3) d.move(MoverType.SELF, dodgeStep);
        d.setDeltaMovement(Vec3.ZERO);
        if (defender != null && defender.isAlive()) d.face(defender);
        if (t >= DarkgoBalance.DODGE_TICKS) {
            // Phase 2: out of the dodge straight into a counter on whoever swung at him.
            if (two() && DarkgoBalance.P2_COUNTER_AFTER_DODGE && defender instanceof Player p && p.isAlive()) d.setTarget(p);
            defender = null; d.setMove(-1); d.setState(State.IDLE);
        }
    }
    private void shield(LivingEntity attacker) {
        defender = attacker;
        still(); d.face(attacker);
        d.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        d.setState(State.SHIELD);
        attacker.knockback(.6, d.getX() - attacker.getX(), d.getZ() - attacker.getZ());
        d.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1.2F, 1.3F);
        d.playSound(SoundEvents.SHIELD_BLOCK, 1.5F, .8F);
        ServerLevel server = server();
        if (server != null) {
            Vec3 at = d.position().add(attacker.position()).scale(.5).add(0, 1.2, 0);
            server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, .2, .2, .2, .4);
        }
    }
    void shieldTick() {
        still();
        if (defender != null && defender.isAlive()) d.face(defender);
        if (d.stateTicks() >= DarkgoBalance.SHIELD_TICKS) {
            d.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            d.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 1, .8F);
            defender = null;
            d.setState(State.IDLE);
        }
    }

    // ================================================================ shared
    private static void ring(ServerLevel server, Vec3 at, double y, net.minecraft.core.particles.ParticleOptions particle, double speed) {
        for (int i = 0; i < 28; i++) {
            double a = i * Math.PI * 2 / 28;
            server.sendParticles(particle, at.x, at.y + y * .1, at.z, 0, Math.cos(a), 0, Math.sin(a), speed);
        }
    }
    /** Interrupted (death, phase change, reset): put the sword and shield away, forget pending spikes and bolts. */
    void cancel() {
        d.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        d.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        spikes.clear(); bolts.clear(); spikeHit.clear(); slashHit.clear();
        slashTarget = null; defender = null;
        d.setMove(-1);
    }
    /** Tests. */
    int pendingSpikes() { return spikes.size(); }
    int pendingBolts() { return bolts.size(); }
    Vec3 slashEnd() { return slashTo; }
    Vec3 leapTarget() { return leapTo; }
}

package net.smartgo.smartcraft.entity;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.smartgo.smartcraft.network.AlanreyesKingNetwork;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.ExioUltimate;
import org.joml.Vector3f;

import static net.smartgo.smartcraft.entity.AlanreyesBalance.*;

/**
 * Alanreyes, rey de la Sapofuerte: the throne boss of Piso 5, four times the size of the caterpillar (entity
 * smartcraft:alanreyes_rey). AlanreyesThrone raises him at the centre of the hall when someone comes in, and brings him
 * back a Minecraft day after he dies. He walks after his prey and bites whoever is close; between bites, one of:
 * <ul>
 * <li><b>Charge:</b> rears up, then runs straight at full speed, trampling whoever is in the way, and leaves a trail
 *     of slime (slowness and poison to whoever stands in it). If he runs into a wall he is stunned for a while.</li>
 * <li><b>Threads:</b> aims at spots where players stand (rings on the floor) and shoots silk: whoever is still there
 *     is wrapped in a cocoon harder than the Capullera's (more blows, and it knits back if they stop hitting).</li>
 * <li><b>Eggs:</b> spits eggs that land around the players and hatch Guneitors.</li>
 * <li><b>Mimic:</b> copies a character: Kannodi's milk missiles, Franco's exploding ball, CheemsFroger's curses or
 *     Exio's vital points (on the players: every mob hit also deals true damage while they last).</li>
 * </ul>
 * Everything is server data drawn with particles; no block is ever changed. Not saved with the world: an unloaded fight
 * simply starts over.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public class AlanreyesKing extends Monster {
    /** Poses (synced): what the client model shows. */
    public static final byte IDLE = 0, INTRO = 1, REARING = 2, CHARGING = 3, STUNNED = 4, AIMING = 5, SPITTING = 6, CASTING = 7,
            BEAMING = 8, FIRING = 9, KNOCKED = 10, RISING = 11, CROUCHING = 12, LEAPING = 13, WAITING = 14;
    public enum Mimic { KANNODI, FRANCO, CHEEMS, EXIO }
    private enum Move { CHARGE, THREADS, EGGS, MIMIC, BEAM, SLAM }
    public static final String BROOD = "smartcraft_alan_brood";
    private static final EntityDataAccessor<Byte> POSE = SynchedEntityData.defineId(AlanreyesKing.class, EntityDataSerializers.BYTE);

    private static final DustParticleOptions SLIME = new DustParticleOptions(new Vector3f(.45F, .85F, .2F), 1.6F);
    private static final DustParticleOptions SILK = new DustParticleOptions(new Vector3f(1F, 1F, 1F), 1.0F);
    private static final DustParticleOptions MILK = new DustParticleOptions(new Vector3f(1F, .99F, .94F), 1.4F);
    private static final DustParticleOptions BALL = new DustParticleOptions(new Vector3f(.45F, .78F, 1F), 1.6F);
    private static final DustParticleOptions CURSE = new DustParticleOptions(new Vector3f(.35F, .7F, .25F), 1.2F);
    private static final DustParticleOptions GLOW = new DustParticleOptions(new Vector3f(.6F, 1F, .35F), 2.2F);
    private static final DustParticleOptions VITAL = new DustParticleOptions(new Vector3f(.55F, .95F, 1F), 1.3F);
    private static final ParticleOptions EGG = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.EGG));

    /** Players whose four vital points are exposed (Exio's copy), until this game time. */
    private static final Map<UUID, Long> VITALS = new HashMap<>();
    /** Raw (before armor) damage of the hit an exposed player is taking now, from a mob. */
    private static final Map<UUID, Float> VITAL_RAW = new HashMap<>();

    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Alanreyes, rey de la Sapofuerte").withStyle(ChatFormatting.GREEN),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    /** The hall: centre (on the floor), half its width, and the complex it belongs to (-1 in tests). */
    private Vec3 centre;
    private double half = 18;
    private long site = Long.MIN_VALUE;

    private int timer, pause = KING_PAUSE_MIN, biteCooldown, empty;
    private boolean held;
    @Nullable private Move last;
    @Nullable private Mimic lastMimic;
    @Nullable private Vec3 chargeDir;
    private double charged;
    private final Set<UUID> trampled = new HashSet<>();
    private final List<Vec3> aims = new ArrayList<>();
    /** Beam: where it points (locked shortly before firing). Leap: where from and where to. */
    @Nullable private Vec3 beamDir, leapFrom, leapTo;
    /** Slime trail: feet block -> game time it dries. */
    private final Map<BlockPos, Long> slime = new HashMap<>();
    private final List<Egg> eggs = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final Set<UUID> brood = new HashSet<>();

    private static final class Egg { final Vec3 from, to; int age; Egg(Vec3 from, Vec3 to) { this.from = from; this.to = to; } }
    private static final class Shot {
        final boolean ball; Vec3 pos, vel; final int target; int age;
        Shot(boolean ball, Vec3 pos, Vec3 vel, int target) { this.ball = ball; this.pos = pos; this.vel = vel; this.target = target; }
    }

    public AlanreyesKing(EntityType<? extends AlanreyesKing> type, Level level) {
        super(type, level);
        xpReward = 600;
        setPersistenceRequired();
        bar.setDarkenScreen(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, KING_HEALTH).add(Attributes.ARMOR, KING_ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, KING_TOUGHNESS).add(Attributes.MOVEMENT_SPEED, KING_SPEED)
                .add(Attributes.FOLLOW_RANGE, KING_FOLLOW).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_DAMAGE, KING_BITE);
    }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(POSE, IDLE); }
    public byte pose() { return entityData.get(POSE); }
    /** Client: ticks since the pose last changed (for the renderer's knockout roll and crouch). */
    private byte seenPose = -1;
    private int poseSince;
    public int poseTime() { return tickCount - poseSince; }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (POSE.equals(key) && pose() != seenPose) { seenPose = pose(); poseSince = tickCount; refreshDimensions(); }
    }
    private void pose(byte pose) { entityData.set(POSE, pose); }

    /** Where he fights: the hall centre (feet level), its half width, and the complex (Long.MIN_VALUE for none). */
    public void setArena(Vec3 centre, double half, long site) { this.centre = centre; this.half = half; this.site = site; }
    public long site() { return site; }
    /** Starts with the rising roar (tests and commands; tests can skip it). */
    public void intro() { pose(INTRO); timer = 0; refreshDimensions(); }
    /**
     * The throne calls this: he waits before the throne, the size of the Alanreyes of the maze, watching the door.
     * Whoever comes close enough (or hits him) wakes him: he grows to his true size and the fight begins.
     */
    public void await() { pose(WAITING); timer = 0; refreshDimensions(); }
    public boolean waiting() { return pose() == WAITING; }
    /** His size now, as a share of his full size: small while waiting, growing in the intro (client: with partialTick). */
    public float growth(float partialTick) {
        float small = 1F / KING_SCALE;
        return switch (pose()) {
            case WAITING -> small;
            case INTRO -> { float k = Mth.clamp((poseTime() + partialTick) / KING_GROW, 0, 1); k = k * k * (3 - 2 * k); yield small + (1 - small) * k; }
            default -> 1;
        };
    }
    @Override public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) { return super.getDimensions(pose).scale(growth(0)); }

    // ---------------------------------------------------------------- tests and commands
    public void forceCharge() { begin(Move.CHARGE); }
    public void forceThreads() { begin(Move.THREADS); }
    public void forceEggs() { begin(Move.EGGS); }
    public void forceBeam() { begin(Move.BEAM); }
    public void forceSlam() { begin(Move.SLAM); }
    /** The 3x3 marks his threads will fall on (empty when he is not aiming). */
    public List<Vec3> threadMarks() { return List.copyOf(aims); }
    public boolean knockedOut() { return pose() == KNOCKED || pose() == RISING; }
    public void forceMimic(Mimic mimic) { lastMimic = null; mimic(mimic); }
    /** Freezes his own choices (tests): only forced moves. */
    public void holdMoves() { held = true; pause = Integer.MAX_VALUE / 2; }
    public boolean slimed(BlockPos feet) { Long t = slime.get(feet); return t != null && t > level().getGameTime(); }
    public int slimeSize() { return slime.size(); }
    public int broodAlive() { pruneBrood(); return brood.size(); }
    public static boolean exposed(Player player) { Long t = VITALS.get(player.getUUID()); return t != null && t > player.level().getGameTime(); }

    // ---------------------------------------------------------------- the fight
    /** The players in the hall he can fight (survival or adventure). */
    public List<Player> fighters() {
        return level().getEntitiesOfClass(Player.class, hall(), p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
    }
    private AABB hall() {
        if (centre == null) centre = position();
        return new AABB(centre.x - half - 1, centre.y - 3, centre.z - half - 1, centre.x + half + 1, centre.y + 16, centre.z + half + 1);
    }

    /**
     * Every live king, checked each second from the server tick even when his own chunk no longer ticks (a player
     * who left the hall, the Sapofuerte or the dimension): his bar is taken from whoever is not in the hall, and if
     * nobody has been in it for KING_LEASH he goes (and comes back when somebody enters again).
     */
    private static final Set<AlanreyesKing> LIVE = Collections.newSetFromMap(new WeakHashMap<>());
    private long lastFighter = -1;
    static void watchAll() {
        for (AlanreyesKing k : List.copyOf(LIVE)) {
            if (k.isRemoved()) { k.bar.removeAllPlayers(); LIVE.remove(k); continue; }
            AABB hall = k.hall();
            for (ServerPlayer p : List.copyOf(k.bar.getPlayers()))
                if (p.isRemoved() || p.hasDisconnected() || !p.isAlive() || p.level() != k.level() || !hall.contains(p.position())) k.bar.removePlayer(p);
            if (k.lastFighter >= 0 && k.level().getGameTime() - k.lastFighter > KING_LEASH + 20) k.discard();
        }
    }

    @Override public void tick() {
        super.tick();
        if (pose() == INTRO && poseTime() <= KING_GROW + 1) refreshDimensions();
        if (level().isClientSide) return;
        ServerLevel server = (ServerLevel) level();
        if (centre == null) centre = position();
        List<Player> fighters = fighters();
        LIVE.add(this);
        if (!fighters.isEmpty() || lastFighter < 0) lastFighter = server.getGameTime();
        if (pose() == WAITING) bar.removeAllPlayers(); else syncBar(fighters);
        bar.setProgress(getHealth() / getMaxHealth());
        if (fighters.isEmpty()) {
            if (++empty >= KING_LEASH) { discard(); return; }
        } else empty = 0;
        // Kept inside his hall.
        if (Math.abs(getX() - centre.x) > half + 2 || Math.abs(getZ() - centre.z) > half + 2 || getY() < centre.y - 4)
            teleportTo(centre.x, centre.y, centre.z);
        tickSlime(server, fighters);
        tickEggs(server);
        tickShots(server);
        tickVitals(server);
        if (biteCooldown > 0) biteCooldown--;
        timer++;
        switch (pose()) {
            case WAITING -> waitTick(fighters);
            case INTRO -> introTick(server, fighters);
            case REARING -> rearTick(server, fighters);
            case CHARGING -> chargeTick(server);
            case STUNNED -> { if (tickCount % 6 == 0) server.sendParticles(ParticleTypes.CRIT, getX(), getY() + getBbHeight(), getZ(), 4, .6, .2, .6, .1);
                              if (timer >= CHARGE_WALL_STUN) idle(); }
            case AIMING -> aimTick(server);
            case SPITTING -> spitTick(server, fighters);
            case CASTING -> { if (timer >= MIMIC_CAST) idle(); }
            case BEAMING -> beamTick(server, fighters);
            case FIRING -> { if (timer >= BEAM_SHOW) idle(); }
            case KNOCKED -> knockedTick(server);
            case RISING -> { if (timer >= RISE_TICKS) idle(); }
            case CROUCHING -> crouchTick(server, fighters);
            case LEAPING -> leapTick(server);
            default -> walkTick(fighters);
        }
    }

    /** Stops walking (the move control keeps its last goal otherwise). */
    private void halt() { getNavigation().stop(); getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0); }
    private void idle() { pose(IDLE); timer = 0; if (!held) pause = KING_PAUSE_MIN + random.nextInt(KING_PAUSE_MAX - KING_PAUSE_MIN + 1); }

    /** Before the throne, still, eyes on whoever comes in, until somebody is close enough. */
    private void waitTick(List<Player> fighters) {
        halt();
        Player near = null; double best = Double.MAX_VALUE;
        for (Player p : fighters) { double d = distanceToSqr(p); if (d < best) { best = d; near = p; } }
        if (near != null) getLookControl().setLookAt(near, 30, 30);
        if (tickCount % 60 == 0) playSound(SoundEvents.SILVERFISH_AMBIENT, 1.2F, 0.5F);
        for (Player p : fighters) {
            double dx = p.getX() - getX(), dz = p.getZ() - getZ();
            if (dx * dx + dz * dz <= KING_WAKE * KING_WAKE) { wake(); return; }
        }
    }
    private void wake() {
        pose(INTRO); timer = 0;
        playSound(SoundEvents.SLIME_SQUISH, 3, .4F);
        playSound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1.5F, .5F);
    }

    private void introTick(ServerLevel server, List<Player> fighters) {
        if (timer < KING_GROW && timer % 8 == 4) playSound(SoundEvents.SLIME_SQUISH, 2.5F, .3F + timer * .005F);
        if (timer == 1) {
            playSound(SoundEvents.RAVAGER_ROAR, 3, .6F);
            for (Player p : fighters) if (p instanceof ServerPlayer sp) {
                sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
                sp.connection.send(new ClientboundSetTitleTextPacket(Component.literal("ALANREYES").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD)));
                sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Rey de la Sapofuerte").withStyle(ChatFormatting.GREEN)));
            }
        }
        if (timer % 3 == 0) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SLIME_BLOCK.defaultBlockState()), getX(), getY() + 0.2, getZ(), 20, 1.5, 0.2, 1.5, 0.2);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 6, 1.2, 1, 1.2, 0.02);
        }
        if (timer >= KING_INTRO) idle();
    }

    @Nullable private Player prey(List<Player> fighters) {
        Player best = null; double bestD = Double.MAX_VALUE;
        for (Player p : fighters) { double d = distanceToSqr(p); if (d < bestD && !SilkCocoon.wrapped(p)) { best = p; bestD = d; } }
        if (best == null && !fighters.isEmpty()) best = fighters.get(0);
        return best;
    }

    private void walkTick(List<Player> fighters) {
        Player target = prey(fighters);
        setTarget(target);
        if (target == null) { getNavigation().stop(); return; }
        getLookControl().setLookAt(target, 20, 20);
        double reach = getBbWidth() / 2 + KING_BITE_REACH;
        double flat = Math.sqrt(Mth.square(target.getX() - getX()) + Mth.square(target.getZ() - getZ()));
        if (flat > reach - 0.5) getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1);
        if (flat <= reach && biteCooldown <= 0 && Math.abs(target.getY() - getY()) < 4) {
            swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            target.hurt(damageSources().mobAttack(this), KING_BITE);
            playSound(SoundEvents.EVOKER_FANGS_ATTACK, 1.5F, .6F);
            biteCooldown = KING_BITE_EVERY;
        }
        if (timer >= pause) {
            List<Move> moves = new ArrayList<>(List.of(Move.values()));
            moves.remove(last);
            if (broodAlive() >= BROOD_MAX) moves.remove(Move.EGGS);
            begin(moves.get(random.nextInt(moves.size())));
        }
    }

    private void begin(Move move) {
        last = move; timer = 0; halt();
        switch (move) {
            case CHARGE -> { pose(REARING); playSound(SoundEvents.RAVAGER_ROAR, 2, .9F); }
            case THREADS -> {
                aims.clear();
                List<Player> fighters = new ArrayList<>(fighters());
                fighters.removeIf(SilkCocoon::wrapped);
                if (fighters.isEmpty()) { idle(); return; }
                Collections.shuffle(fighters, new Random(random.nextLong()));
                // One mark on each player first, the rest at random around them; all inside the hall.
                for (Player p : fighters) if (aims.size() < THREADS) aims.add(mark(p.getX(), p.getZ()));
                for (int tries = 0; aims.size() < THREADS && tries < 100; tries++) {
                    Player p = fighters.get(random.nextInt(fighters.size()));
                    Vec3 m = mark(p.getX() + (random.nextDouble() - .5) * 14, p.getZ() + (random.nextDouble() - .5) * 14);
                    if (aims.stream().noneMatch(a -> Math.abs(a.x - m.x) < 3 && Math.abs(a.z - m.z) < 3)) aims.add(m);
                }
                pose(AIMING);
                playSound(SoundEvents.SPIDER_AMBIENT, 2, .5F);
                AlanreyesKingNetwork.around(this, new AlanreyesKingNetwork.Decals(AlanreyesKingNetwork.THREAD, (float)(THREAD_HALF * 2),
                        level().getGameTime() + THREAD_AIM + 4, 4, List.copyOf(aims)));
            }
            case BEAM -> {
                Player t = prey(fighters());
                if (t == null) { idle(); return; }
                beamDir = null;
                pose(BEAMING);
                playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3, .7F);
                for (Player p : fighters()) p.displayClientMessage(Component.literal("¡Alanreyes carga un rayo! Dispárale una flecha.")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), true);
            }
            case SLAM -> {
                if (prey(fighters()) == null) { idle(); return; }
                pose(CROUCHING);
                playSound(SoundEvents.RAVAGER_ATTACK, 2, .6F);
            }
            case EGGS -> { pose(SPITTING); playSound(SoundEvents.SNIFFER_EGG_CRACK, 2, .6F); }
            case MIMIC -> {
                List<Mimic> options = new ArrayList<>(List.of(Mimic.values()));
                options.remove(lastMimic);
                mimic(options.get(random.nextInt(options.size())));
            }
        }
    }

    // ---------------------------------------------------------------- charge and slime
    private void rearTick(ServerLevel server, List<Player> fighters) {
        Player target = prey(fighters);
        if (target != null) {
            getLookControl().setLookAt(target, 30, 30);
            Vec3 d = target.position().subtract(position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 1.0E-4) chargeDir = d.normalize();
            if (chargeDir != null) { setYRot((float)(Mth.atan2(chargeDir.z, chargeDir.x) * Mth.RAD_TO_DEG) - 90); setYBodyRot(getYRot()); }
        }
        if (timer % 4 == 0) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SLIME_BLOCK.defaultBlockState()), getX(), getY() + 0.1, getZ(), 10, 1, 0, 1, 0.1);
        if (timer >= CHARGE_PREP) {
            if (chargeDir == null) { idle(); return; }
            pose(CHARGING); timer = 0; charged = 0; trampled.clear();
            playSound(SoundEvents.RAVAGER_STEP, 2, .5F);
        }
    }

    private void chargeTick(ServerLevel server) {
        Vec3 before = position();
        move(MoverType.SELF, new Vec3(chargeDir.x * CHARGE_SPEED, -0.1, chargeDir.z * CHARGE_SPEED));
        setYRot((float)(Mth.atan2(chargeDir.z, chargeDir.x) * Mth.RAD_TO_DEG) - 90); setYBodyRot(getYRot());
        charged += position().subtract(before).horizontalDistance();
        // Slime under his whole body.
        long dry = level().getGameTime() + SLIME_TICKS;
        int r = Mth.ceil(getBbWidth() / 2);
        List<Vec3> fresh = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            BlockPos cell = BlockPos.containing(getX() + dx, getY() + .1, getZ() + dz);
            if (!level().getBlockState(cell).getCollisionShape(level(), cell).isEmpty() || level().getBlockState(cell.below()).isAir()) continue;
            if (slime.put(cell, dry) == null) fresh.add(new Vec3(cell.getX() + .5, cell.getY(), cell.getZ() + .5));
        }
        // The goo on the floor (drawn by the clients, fading out at the end).
        if (!fresh.isEmpty()) AlanreyesKingNetwork.around(this, new AlanreyesKingNetwork.Decals(AlanreyesKingNetwork.SLIME, 1.2F, dry, SLIME_FADE, fresh));
        if (timer % 2 == 0) playSound(SoundEvents.SLIME_SQUISH, 1.5F, .5F);
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(.6), p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
            if (!trampled.add(p.getUUID())) continue;
            p.hurt(damageSources().mobAttack(this), CHARGE_DAMAGE);
            p.knockback(2.0, -chargeDir.x, -chargeDir.z);
            p.hurtMarked = true;
        }
        boolean wall = horizontalCollision && charged > 2;
        boolean out = Math.abs(getX() - centre.x) > half - 1 || Math.abs(getZ() - centre.z) > half - 1;
        if (wall) {
            pose(STUNNED); timer = 0;
            playSound(SoundEvents.ANVIL_LAND, 2, .5F);
            server.sendParticles(ParticleTypes.EXPLOSION, getX() + chargeDir.x * 1.5, getY() + 2, getZ() + chargeDir.z * 1.5, 2, .5, .5, .5, 0);
        } else if (out || timer >= CHARGE_RUN) idle();
    }

    private void tickSlime(ServerLevel server, List<Player> fighters) {
        long now = level().getGameTime();
        slime.values().removeIf(t -> t <= now);
        if (slime.isEmpty()) return;
        if (tickCount % 10 == 0) {
            int i = 0;
            for (BlockPos p : slime.keySet()) if ((i++ + tickCount) % 7 == 0)
                server.sendParticles(random.nextBoolean() ? ParticleTypes.ITEM_SLIME : SLIME, p.getX() + .5, p.getY() + .05, p.getZ() + .5, 1, .3, 0, .3, 0);
        }
        if (tickCount % 10 != 0) return;
        for (Player p : fighters) {
            if (!slimed(p.blockPosition()) && !slimed(BlockPos.containing(p.getX(), p.getY() + .1, p.getZ()))) continue;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLIME_EFFECT_TICKS, SLIME_SLOW_AMP), this);
            p.addEffect(new MobEffectInstance(MobEffects.POISON, SLIME_EFFECT_TICKS, SLIME_POISON_AMP), this);
        }
    }

    // ---------------------------------------------------------------- threads
    private Vec3 mouth() {
        Vec3 look = Vec3.directionFromRotation(0, getYHeadRot());
        return new Vec3(getX() + look.x * getBbWidth() * .6, getY() + getBbHeight() * .82, getZ() + look.z * getBbWidth() * .6);
    }

    /** A 3x3 mark centred on a block, inside the hall. */
    private Vec3 mark(double x, double z) {
        double lim = half - THREAD_HALF;
        x = Mth.clamp(x, centre.x - lim, centre.x + lim); z = Mth.clamp(z, centre.z - lim, centre.z + lim);
        return new Vec3(Mth.floor(x) + .5, centre.y, Mth.floor(z) + .5);
    }
    /** Whether a player stands inside a 3x3 mark. */
    static boolean inMark(Vec3 mark, Player p) {
        return Math.abs(p.getX() - mark.x) <= THREAD_HALF + .3 && Math.abs(p.getZ() - mark.z) <= THREAD_HALF + .3 && Math.abs(p.getY() - mark.y) < 2.5;
    }

    private void aimTick(ServerLevel server) {
        if (!aims.isEmpty()) getLookControl().setLookAt(aims.get(0).x, aims.get(0).y + 1, aims.get(0).z);
        if (timer % 6 == 0) for (Vec3 a : aims) server.sendParticles(SILK, a.x, a.y + .2, a.z, 3, THREAD_HALF * .6, .05, THREAD_HALF * .6, 0);
        if (timer < THREAD_AIM) return;
        Vec3 from = mouth();
        playSound(SoundEvents.SPIDER_HURT, 2, .4F);
        for (Vec3 a : aims) {
            Vec3 path = a.add(0, .3, 0).subtract(from);
            int steps = (int)(path.length() * 3);
            for (int s = 0; s <= steps; s++) { Vec3 p = from.add(path.scale(s / (double)steps)); server.sendParticles(SILK, p.x, p.y, p.z, 1, 0, 0, 0, 0); }
            server.sendParticles(SILK, a.x, a.y + .4, a.z, 30, THREAD_HALF * .5, .2, THREAD_HALF * .5, 0);
            for (Player p : level().getEntitiesOfClass(Player.class, new AABB(a, a).inflate(THREAD_HALF + 1, 3, THREAD_HALF + 1),
                    p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && !SilkCocoon.wrapped(p) && inMark(a, p))) {
                if (p instanceof ServerPlayer sp) wrap(sp);
            }
        }
        aims.clear();
        idle();
    }

    // ---------------------------------------------------------------- beam (his weak moment) and knockout
    private void beamTick(ServerLevel server, List<Player> fighters) {
        Vec3 from = mouth();
        if (timer < BEAM_CHARGE - BEAM_LOCK || beamDir == null) {
            Player t = prey(fighters);
            if (t != null) {
                getLookControl().setLookAt(t, 30, 30);
                Vec3 d = t.getBoundingBox().getCenter().subtract(from);
                if (d.lengthSqr() > 1e-4) beamDir = d.normalize();
                float yaw = (float)(Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
                setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw);
            }
        }
        // The light gathering in his mouth, brighter and faster as it charges.
        float k = timer / (float)BEAM_CHARGE;
        if (timer % Math.max(1, 4 - (int)(k * 3)) == 0) {
            server.sendParticles(GLOW, from.x, from.y, from.z, 2 + (int)(k * 6), .15 + k * .3, .15 + k * .3, .15 + k * .3, 0);
            for (int i = 0; i < 3; i++) {
                Vec3 o = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(2.5);
                server.sendParticles(ParticleTypes.END_ROD, from.x + o.x, from.y + o.y, from.z + o.z, 0, -o.x, -o.y, -o.z, .08);
            }
        }
        if (timer < BEAM_CHARGE) return;
        if (beamDir == null) { idle(); return; }
        // Fire: straight until a wall or BEAM_RANGE.
        Vec3 end = from.add(beamDir.scale(BEAM_RANGE));
        var hit = level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() != HitResult.Type.MISS) end = hit.getLocation();
        playSound(SoundEvents.WARDEN_SONIC_BOOM, 3, .8F);
        AlanreyesKingNetwork.around(this, new AlanreyesKingNetwork.Beam(from, end, level().getGameTime() + BEAM_SHOW));
        server.sendParticles(ParticleTypes.EXPLOSION, end.x, end.y, end.z, 2, .4, .4, .4, 0);
        server.sendParticles(GLOW, end.x, end.y, end.z, 20, .6, .6, .6, .05);
        Vec3 seg = end.subtract(from);
        double len2 = Math.max(1e-6, seg.lengthSqr());
        for (Player p : fighters) {
            Vec3 c = p.getBoundingBox().getCenter();
            double t = Mth.clamp(c.subtract(from).dot(seg) / len2, 0, 1);
            if (c.distanceTo(from.add(seg.scale(t))) > BEAM_WIDTH + p.getBbWidth() / 2) continue;
            p.hurt(damageSources().mobAttack(this), BEAM_DAMAGE);
            p.knockback(1.2, -beamDir.x, -beamDir.z);
            p.hurtMarked = true;
        }
        pose(FIRING); timer = 0;
    }

    /** An arrow in the mouth while he charges his beam: down he goes. */
    private void knockOut(ServerLevel server) {
        pose(KNOCKED); timer = 0; beamDir = null; halt();
        playSound(SoundEvents.RAVAGER_STUNNED, 3, .5F);
        playSound(SoundEvents.GENERIC_EXPLODE, 1.5F, 1.6F);
        Vec3 m = mouth();
        server.sendParticles(ParticleTypes.EXPLOSION, m.x, m.y, m.z, 1, 0, 0, 0, 0);
        server.sendParticles(GLOW, m.x, m.y, m.z, 30, .8, .8, .8, .1);
        for (Player p : fighters()) p.displayClientMessage(Component.literal("¡Alanreyes cayó inconsciente! ¡Ahora!")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
    }
    private void knockedTick(ServerLevel server) {
        if (timer % 10 == 0) server.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2.5, getZ(), 6, 1.2, .3, 1.2, .1);
        if (timer % 30 == 0) playSound(SoundEvents.SLIME_SQUISH, 1.5F, .4F);
        if (timer >= KNOCKOUT_TICKS) { pose(RISING); timer = 0; playSound(SoundEvents.RAVAGER_ROAR, 2.5F, .8F); }
    }

    // ---------------------------------------------------------------- leap
    private void crouchTick(ServerLevel server, List<Player> fighters) {
        Player t = prey(fighters);
        if (t != null) getLookControl().setLookAt(t, 30, 30);
        if (timer % 4 == 0) server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SLIME_BLOCK.defaultBlockState()), getX(), getY() + .1, getZ(), 8, 1, 0, 1, .1);
        if (timer < SLAM_PREP) return;
        if (t == null) { idle(); return; }
        double lim = half - getBbWidth() / 2 - .5;
        leapFrom = position();
        leapTo = new Vec3(Mth.clamp(t.getX(), centre.x - lim, centre.x + lim), centre.y, Mth.clamp(t.getZ(), centre.z - lim, centre.z + lim));
        double ring = getBbWidth() / 2 + SLAM_EXTRA;
        AlanreyesKingNetwork.around(this, new AlanreyesKingNetwork.Decals(AlanreyesKingNetwork.SLAM, (float)(ring * 2),
                level().getGameTime() + SLAM_FLIGHT + 2, 3, List.of(leapTo)));
        playSound(SoundEvents.RAVAGER_ROAR, 2.5F, 1.1F);
        pose(LEAPING); timer = 0;
    }
    private void leapTick(ServerLevel server) {
        double k = Math.min(1, timer / (double)SLAM_FLIGHT);
        Vec3 at = leapFrom.lerp(leapTo, k).add(0, Math.sin(k * Math.PI) * SLAM_HEIGHT, 0);
        Vec3 d = leapTo.subtract(leapFrom);
        if (d.horizontalDistanceSqr() > 1e-4) { float yaw = (float)(Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90; setYRot(yaw); setYBodyRot(yaw); }
        setDeltaMovement(Vec3.ZERO);
        moveTo(at.x, at.y, at.z, getYRot(), 0);
        fallDistance = 0;
        if (timer < SLAM_FLIGHT) return;
        land(server);
        idle();
    }
    /** He lands: everyone within his body + SLAM_EXTRA blocks is hurt and thrown; every camera around shakes. */
    private void land(ServerLevel server) {
        double ring = getBbWidth() / 2 + SLAM_EXTRA;
        playSound(SoundEvents.GENERIC_EXPLODE, 3, .6F);
        playSound(SoundEvents.ANVIL_LAND, 2, .4F);
        server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + .5, getZ(), 1, 0, 0, 0, 0);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level().getBlockState(blockPosition().below())),
                    getX() + Math.cos(a) * ring, getY() + .2, getZ() + Math.sin(a) * ring, 6, .3, .1, .3, .2);
            server.sendParticles(ParticleTypes.CLOUD, getX() + Math.cos(a) * ring * .6, getY() + .3, getZ() + Math.sin(a) * ring * .6, 1, 0, 0, 0, .05);
        }
        for (Player p : fighters()) {
            double flat = p.position().subtract(position()).horizontalDistance();
            if (flat <= ring && Math.abs(p.getY() - getY()) < 3) {
                p.hurt(damageSources().mobAttack(this), SLAM_DAMAGE);
                Vec3 out = p.position().subtract(position()).multiply(1, 0, 1);
                if (out.lengthSqr() < 1e-4) out = new Vec3(1, 0, 0);
                out = out.normalize();
                p.knockback(1.6, -out.x, -out.z);
                p.setDeltaMovement(p.getDeltaMovement().add(0, .6, 0));
                p.hurtMarked = true;
            }
        }
        for (ServerPlayer p : server.getPlayers(p -> p.distanceToSqr(this) < SLAM_SHAKE_RANGE * SLAM_SHAKE_RANGE))
            AlanreyesKingNetwork.to(p, new AlanreyesKingNetwork.Shake(p.distanceTo(this) < ring + 2 ? 3.5F : 2F, 18));
    }

    /** Wraps a player in a throne cocoon (harder than the Capullera's, and it knits back). */
    public void wrap(ServerPlayer player) {
        SilkCocoon cocoon = ModEntities.SILK_COCOON.get().create(level());
        if (cocoon == null) return;
        cocoon.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        level().addFreshEntity(cocoon);
        cocoon.wrap(player, THREAD_COCOON_HITS, true);
        player.displayClientMessage(Component.literal("¡Alanreyes te atrapó en sus hilos! Golpea el capullo sin parar.").withStyle(ChatFormatting.WHITE), true);
        level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WOOL_PLACE, SoundSource.HOSTILE, 1.5F, .6F);
    }

    // ---------------------------------------------------------------- eggs
    private void spitTick(ServerLevel server, List<Player> fighters) {
        if (timer < 15) return;
        if (fighters.isEmpty()) { idle(); return; }
        int n = Math.min(EGGS_MAX, EGGS + fighters.size() - 1);
        Vec3 from = mouth();
        for (int i = 0; i < n; i++) {
            Player p = fighters.get(random.nextInt(fighters.size()));
            double x = Mth.clamp(p.getX() + (random.nextDouble() - .5) * 8, centre.x - half + 1, centre.x + half - 1);
            double z = Mth.clamp(p.getZ() + (random.nextDouble() - .5) * 8, centre.z - half + 1, centre.z + half - 1);
            eggs.add(new Egg(from, new Vec3(x, centre.y, z)));
        }
        playSound(SoundEvents.LLAMA_SPIT, 2, .5F);
        idle();
    }

    private void tickEggs(ServerLevel server) {
        for (Iterator<Egg> it = eggs.iterator(); it.hasNext(); ) {
            Egg egg = it.next();
            egg.age++;
            if (egg.age <= EGG_FLIGHT) {
                double t = egg.age / (double)EGG_FLIGHT;
                Vec3 p = egg.from.lerp(egg.to, t).add(0, Math.sin(t * Math.PI) * 4, 0);
                server.sendParticles(EGG, p.x, p.y, p.z, 2, .05, .05, .05, 0);
                if (egg.age == EGG_FLIGHT) level().playSound(null, p.x, p.y, p.z, SoundEvents.TURTLE_EGG_CRACK, SoundSource.HOSTILE, 1, .8F);
                continue;
            }
            if (egg.age % 4 == 0) server.sendParticles(EGG, egg.to.x, egg.to.y + .2, egg.to.z, 3, .15, .1, .15, .02);
            if (egg.age == EGG_FLIGHT + EGG_HATCH - 15) level().playSound(null, egg.to.x, egg.to.y, egg.to.z, SoundEvents.TURTLE_EGG_BREAK, SoundSource.HOSTILE, 1, .7F);
            if (egg.age >= EGG_FLIGHT + EGG_HATCH) { hatch(server, egg.to); it.remove(); }
        }
    }

    private void hatch(ServerLevel server, Vec3 at) {
        pruneBrood();
        if (brood.size() >= BROOD_MAX) return;
        Mob guneitor = ModEntities.SMART_ZOMBIE.get().create(server);
        if (guneitor == null) return;
        guneitor.moveTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
        guneitor.finalizeSpawn(server, server.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.MOB_SUMMONED, null, null);
        guneitor.setPersistenceRequired();
        guneitor.getPersistentData().putUUID(BROOD, getUUID());
        guneitor.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0, false, false));
        Player near = level().getNearestPlayer(guneitor, half * 2);
        if (near != null && !near.isCreative() && !near.isSpectator()) guneitor.setTarget(near);
        if (!server.addFreshEntity(guneitor)) return;
        brood.add(guneitor.getUUID());
        server.sendParticles(ParticleTypes.POOF, at.x, at.y + .5, at.z, 10, .3, .4, .3, .02);
    }

    private void pruneBrood() {
        if (!(level() instanceof ServerLevel server)) return;
        brood.removeIf(id -> { Entity e = server.getEntity(id); return e == null || !e.isAlive(); });
    }
    private void dismissBrood() {
        if (!(level() instanceof ServerLevel server)) return;
        for (UUID id : brood) { Entity e = server.getEntity(id); if (e != null) e.discard(); }
        brood.clear();
    }

    // ---------------------------------------------------------------- mimic
    private void mimic(Mimic mimic) {
        lastMimic = mimic; last = Move.MIMIC; timer = 0; halt();
        pose(CASTING);
        String who = switch (mimic) { case KANNODI -> "KANNODI"; case FRANCO -> "FRANCO"; case CHEEMS -> "CHEEMSFROGER"; case EXIO -> "EXIO"; };
        List<Player> fighters = fighters();
        for (Player p : fighters) p.displayClientMessage(Component.literal("¡Alanreyes imita a " + who + "!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 2, .7F);
        Vec3 from = mouth();
        switch (mimic) {
            case KANNODI -> {
                if (fighters.isEmpty()) return;
                for (int i = 0; i < MILK_MISSILES; i++) {
                    Player t = fighters.get(i % fighters.size());
                    double a = i * Math.PI * 2 / MILK_MISSILES;
                    shots.add(new Shot(false, from, new Vec3(Math.cos(a) * .35, .45, Math.sin(a) * .35), t.getId()));
                }
                playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 2, .7F);
            }
            case FRANCO -> {
                Player t = prey(fighters);
                if (t == null) return;
                Vec3 v = t.getBoundingBox().getCenter().subtract(from).normalize().scale(BALL_SPEED);
                shots.add(new Shot(true, from, v, t.getId()));
                playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2, .6F);
            }
            case CHEEMS -> {
                List<MobEffect> curses = List.of(MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.DIG_SLOWDOWN,
                        MobEffects.CONFUSION, MobEffects.HUNGER, MobEffects.BLINDNESS);
                for (Player p : fighters) {
                    List<MobEffect> pick = new ArrayList<>(curses);
                    Collections.shuffle(pick, new Random(random.nextLong()));
                    for (MobEffect e : pick.subList(0, 2)) {
                        int ticks = e == MobEffects.BLINDNESS ? 60 : CURSE_TICKS;
                        p.addEffect(new MobEffectInstance(e, ticks, e == MobEffects.CONFUSION || e == MobEffects.BLINDNESS ? 0 : 1), this);
                    }
                    ((ServerLevel) level()).sendParticles(CURSE, p.getX(), p.getY() + 1, p.getZ(), 30, .5, .8, .5, .02);
                }
                playSound(SoundEvents.FROG_AMBIENT, 3, .5F);
            }
            case EXIO -> {
                long until = level().getGameTime() + VITAL_TICKS;
                for (Player p : fighters) {
                    VITALS.put(p.getUUID(), until);
                    p.displayClientMessage(Component.literal("¡Tus 4 puntos vitales están expuestos! Los golpes de los mobs hacen daño verdadero.")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3, .6F);
            }
        }
    }

    private void tickShots(ServerLevel server) {
        for (Iterator<Shot> it = shots.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            s.age++;
            Entity target = level().getEntity(s.target);
            boolean alive = target instanceof LivingEntity l && l.isAlive();
            if (!s.ball && alive && s.age > 6) {
                // Milk: steers after its target, turning harder as it flies.
                Vec3 want = target.getBoundingBox().getCenter().subtract(s.pos).normalize().scale(Math.min(1.0, .5 + s.age * .02));
                s.vel = s.vel.add(want.subtract(s.vel).scale(Math.min(.35, .08 + s.age * .006)));
            } else if (s.ball && alive) {
                Vec3 want = target.getBoundingBox().getCenter().subtract(s.pos).normalize().scale(BALL_SPEED);
                s.vel = s.vel.add(want.subtract(s.vel).scale(.05));
            } else if (!s.ball) s.vel = s.vel.add(0, -.04, 0);
            Vec3 next = s.pos.add(s.vel);
            server.sendParticles(s.ball ? BALL : MILK, next.x, next.y, next.z, s.ball ? 3 : 2, .05, .05, .05, 0);
            if (s.ball && s.age % 2 == 0) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, next.x, next.y, next.z, 2, .1, .1, .1, .05);
            boolean hitTarget = alive && target.getBoundingBox().inflate(.4).contains(next);
            boolean hitBlock = !level().getBlockState(BlockPos.containing(next)).getCollisionShape(level(), BlockPos.containing(next)).isEmpty();
            int life = s.ball ? BALL_LIFE : MILK_LIFE;
            if (hitTarget || hitBlock || s.age >= life) {
                if (s.ball) blast(server, next);
                else {
                    if (hitTarget) {
                        LivingEntity l = (LivingEntity) target;
                        l.hurt(damageSources().mobAttack(this), MILK_DAMAGE);
                        l.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0), this);
                    }
                    server.sendParticles(MILK, next.x, next.y, next.z, 14, .3, .3, .3, .05);
                    level().playSound(null, next.x, next.y, next.z, SoundEvents.SPLASH_POTION_BREAK, SoundSource.HOSTILE, .8F, 1.2F);
                }
                it.remove();
                continue;
            }
            s.pos = next;
        }
    }

    /** Franco's ball blows up: hurts everyone around (not him or his brood), more at the centre. */
    private void blast(ServerLevel server, Vec3 at) {
        server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        server.sendParticles(BALL, at.x, at.y, at.z, 40, 1.5, 1, 1.5, .1);
        level().playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2, 1.1F);
        for (LivingEntity l : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(BALL_RADIUS),
                l -> l != this && l.isAlive() && !l.getPersistentData().hasUUID(BROOD))) {
            double d = l.getBoundingBox().getCenter().distanceTo(at);
            if (d > BALL_RADIUS + 1) continue;
            l.hurt(damageSources().mobAttack(this), BALL_DAMAGE * (float)Mth.clamp(1 - d / (BALL_RADIUS + 1), .3, 1));
        }
    }

    // ---------------------------------------------------------------- Exio's vital points
    private void tickVitals(ServerLevel server) {
        if (tickCount % 4 != 0) return;
        long now = level().getGameTime();
        for (Player p : fighters()) {
            Long until = VITALS.get(p.getUUID());
            if (until == null || until <= now) continue;
            for (int zone = 0; zone < 4; zone++) {
                Vec3 v = ExioUltimate.point(p, zone);
                server.sendParticles(VITAL, v.x, v.y, v.z, 2, .03, .03, .03, 0);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void vitalRaw(LivingHurtEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || !exposed(player)) return;
        if (event.getSource().getEntity() instanceof Mob) VITAL_RAW.put(player.getUUID(), event.getAmount());
    }
    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) { VITALS.clear(); VITAL_RAW.clear(); LIVE.clear(); }
    @SubscribeEvent
    public static void vitalLogout(PlayerEvent.PlayerLoggedOutEvent event) { VITALS.remove(event.getEntity().getUUID()); VITAL_RAW.remove(event.getEntity().getUUID()); }
    /** An exposed player hit by a mob: on top of what gets through, a share of the raw hit as true damage. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void vitalTrue(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        Float raw = VITAL_RAW.remove(player.getUUID());
        if (raw == null || !exposed(player)) return;
        event.setAmount(event.getAmount() + raw * VITAL_TRUE_SHARE);
        if (player.level() instanceof ServerLevel server)
            server.sendParticles(VITAL, player.getX(), player.getY() + 1.2, player.getZ(), 12, .3, .4, .3, .1);
    }

    // ---------------------------------------------------------------- damage, death, bookkeeping
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return super.hurt(source, amount);
        if (pose() == WAITING && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) { if (source.getEntity() instanceof Player) wake(); return false; }
        if (pose() == INTRO && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Entity by = source.getEntity();
        if (by != null && (by == this || by.getPersistentData().hasUUID(BROOD))) return false;
        // His weak moment: a player's arrow while he charges the beam knocks him out, and that hit lands whole.
        if (pose() == BEAMING && by instanceof Player && source.getDirectEntity() instanceof AbstractArrow && level() instanceof ServerLevel server) {
            knockOut(server);
            invulnerableTime = 0;
            return super.hurt(source, amount + KNOCKOUT_HIT);
        }
        if (pose() != KNOCKED) amount *= 1 - KING_DAMAGE_REDUCTION;
        return super.hurt(source, amount);
    }
    @Override public void die(DamageSource source) {
        if (!level().isClientSide) {
            dismissBrood();
            if (level() instanceof ServerLevel server) AlanreyesThrone.defeated(server, this);
        }
        super.die(source);
    }
    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            bar.removeAllPlayers();
            LIVE.remove(this);
            if (reason != RemovalReason.KILLED) dismissBrood();
            if (level() instanceof ServerLevel server) AlanreyesThrone.gone(server, this);
        }
        super.remove(reason);
    }
    private void syncBar(List<Player> fighters) {
        if (tickCount % 10 != 0) return;
        Set<ServerPlayer> now = new HashSet<>();
        for (Player p : fighters) if (p instanceof ServerPlayer sp) now.add(sp);
        for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!now.contains(p)) bar.removePlayer(p);
        for (ServerPlayer p : now) bar.addPlayer(p);
    }

    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) { return SoundEvents.SLIME_HURT; }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return SoundEvents.RAVAGER_DEATH; }
    @Override protected float getSoundVolume() { return 2; }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); }
}

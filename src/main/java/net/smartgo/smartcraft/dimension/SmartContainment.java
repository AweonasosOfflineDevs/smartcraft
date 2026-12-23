package net.smartgo.smartcraft.dimension;

import java.util.Collection;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartAnchorBlock;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.RiftStalker;
import net.smartgo.smartcraft.worldgen.SmartMonumentPalette;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorSix;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Fractured Containment, Sector VI of the Smart Monument. Four anchors close the Rift: one on the island at its foot,
 * across floating pieces; one at the top of a room whose gravity comes and goes; one behind a set of portals; and one that
 * has to charge for a while with somebody by it, while the Rift tries to stop it. Until it is closed, stalkers come out of
 * the cracks. Whoever falls between the halves is given back.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartContainment {
    private SmartContainment() {}
    /** The gravity's turn, in ticks: half of it up, half of it down. */
    public static final int TURN = 200;
    /** Ticks the last anchor charges, how long it waits for somebody to come back, and how many come for it at once. */
    public static final int CHARGE = 900, PATIENCE = 60, MOST = 6;
    private static final int EVERY = 200, ABOUT = 3;
    private static final String BREACH = "SmartcraftBreach";
    private static int charge = -1, alone;
    private static final ServerBossEvent BAR = new ServerBossEvent(Component.translatable("message.smartcraft.containment.charging"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_containment", "containment", SmartMonumentSectorSix.ANCHORS, 60, 300) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorSix.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorSix.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorSix.middle(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? middle() : SmartMonumentSectorSix.anchor(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 120, 0.4, 0.8, 0.4, 0.3);
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.END_PORTAL_SPAWN : SoundEvents.RESPAWN_ANCHOR_CHARGE, 1, circuit == count ? 0.7F : 0.6F);
                if (circuit != count) { sound(player, SoundEvents.BEACON_POWER_SELECT, 0.8F, 0.5F); }
            }
            if (circuit == count) { for (RiftStalker stalker : stalkers(level, new AABB(at).inflate(320, 140, 320))) { fade(level, stalker); } }
        }
    };

    private static boolean here(ServerLevel level) { return level.dimension().equals(SmartDimensionTravel.SMART); }
    /** Which of the containment's anchors this block is, or -1. */
    public static int anchor(ServerLevel level, BlockPos pos) { return here(level) ? SmartMonumentSectorSix.anchorAt(pos) : -1; }
    public static boolean holds(ServerLevel level, int anchor) { return (CIRCUITS.state(level) & 1 << anchor) != 0; }
    public static boolean closed(ServerLevel level) { return (CIRCUITS.state(level) & CIRCUITS.running()) != 0; }
    private static List<RiftStalker> stalkers(ServerLevel level, AABB box) { return level.getEntitiesOfClass(RiftStalker.class, box, stalker -> stalker.isAlive() && SmartPrison.belongs(stalker)); }
    private static void fade(ServerLevel level, RiftStalker stalker) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, stalker.getX(), stalker.getY() + 1, stalker.getZ(), 30, 0.3, 0.8, 0.3, 0.1);
        stalker.discard();
    }

    public static void shine(ServerLevel level, BlockPos pos, boolean on) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_ANCHOR.get())) { level.setBlock(pos, state.setValue(SmartAnchorBlock.LIT, on), 3); }
        level.playSound(null, pos, on ? SoundEvents.RESPAWN_ANCHOR_CHARGE : SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1, 0.7F);
    }
    /** Somebody turns an anchor on: at once, except for the one that has to charge. */
    public static void light(ServerLevel level, int index) {
        if (holds(level, index)) { return; }
        if (index != SmartMonumentSectorSix.WAVE) { hold(level, index); return; }
        if (charge >= 0) { return; }
        charge = 0; alone = 0;
        for (ServerPlayer player : defenders(level)) { player.displayClientMessage(Component.translatable("message.smartcraft.containment.defend").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true); }
        level.playSound(null, SmartMonumentSectorSix.anchor(index), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.5F, 1.4F);
    }
    private static void hold(ServerLevel level, int index) { shine(level, SmartMonumentSectorSix.anchor(index), true); CIRCUITS.open(level, index); }

    // ---------------------------------------------------------------- the anchor that has to be defended

    /** Ticks it has charged, or -1 when it is not charging. */
    public static int charge() { return charge; }
    private static List<ServerPlayer> defenders(ServerLevel level) { AABB room = SmartMonumentSectorSix.defence(); return level.getPlayers(player -> player.isAlive() && !player.isSpectator() && room.intersects(player.getBoundingBox())); }
    private static List<RiftStalker> attackers(ServerLevel level) { return stalkers(level, SmartMonumentSectorSix.defence().inflate(30)).stream().filter(stalker -> stalker.getPersistentData().getBoolean(BREACH)).toList(); }
    private static void endCharge(ServerLevel level) { charge = -1; BAR.removeAllPlayers(); attackers(level).forEach(stalker -> fade(level, stalker)); }
    private static void charging(ServerLevel level) {
        var defenders = defenders(level);
        for (ServerPlayer player : List.copyOf(BAR.getPlayers())) { if (!defenders.contains(player)) { BAR.removePlayer(player); } }
        defenders.forEach(BAR::addPlayer);
        advance(level, !defenders.isEmpty(), defenders.isEmpty() ? null : defenders.get(level.random.nextInt(defenders.size())));
    }
    /** One tick of its charge, with or without somebody by it. */
    public static void advance(ServerLevel level, boolean defended, LivingEntity prey) {
        if (charge < 0) { return; }
        if (!defended) {
            if (++alone > PATIENCE) {
                endCharge(level);
                for (ServerPlayer player : CIRCUITS.inside(level)) { player.displayClientMessage(Component.translatable("message.smartcraft.containment.lost").withStyle(ChatFormatting.RED), true); }
            }
            return;
        }
        alone = 0;
        charge++;
        BAR.setProgress(Math.min(1, charge / (float) CHARGE));
        BlockPos at = SmartMonumentSectorSix.anchor(SmartMonumentSectorSix.WAVE);
        if (charge % 5 == 0) { level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 6, 0.2, 0.3, 0.2, 0.1); }
        if (charge % 40 == 0) { level.playSound(null, at, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 1.2F, 0.6F + charge / (float) CHARGE); }
        if (charge >= CHARGE) { endCharge(level); hold(level, SmartMonumentSectorSix.WAVE); return; }
        // Three at first, and then two more every seven seconds.
        if (level.getDifficulty() == Difficulty.PEACEFUL || charge != 20 && charge % 140 != 0 || charge > CHARGE - 60) { return; }
        var breaches = SmartMonumentSectorSix.breaches();
        int first = level.random.nextInt(breaches.size());
        for (int i = 0, more = Math.min(charge == 20 ? 3 : 2, MOST - attackers(level).size()); i < more; i++) { come(level, breaches.get((first + i * 2 + i / 3) % breaches.size()), true, prey); }
    }
    private static RiftStalker come(ServerLevel level, BlockPos at, boolean breach, LivingEntity prey) {
        level.sendParticles(ParticleTypes.PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 40, 0.3, 0.8, 0.3, 0.4);
        level.playSound(null, at, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1, 0.5F);
        return SmartPrison.release(level, ModEntities.RIFT_STALKER.get(), at, stalker -> { if (breach) { stalker.getPersistentData().putBoolean(BREACH, true); } if (prey != null) { stalker.setTarget(prey); } });
    }

    // ---------------------------------------------------------------- the rest

    /** Something comes out of a crack near this player, unless there are enough about; returns it, or null. */
    public static RiftStalker intrude(ServerLevel level, Player player) {
        if (closed(level) || level.getDifficulty() == Difficulty.PEACEFUL || stalkers(level, player.getBoundingBox().inflate(48, 16, 48)).size() >= ABOUT) { return null; }
        var near = SmartMonumentSectorSix.cracks().stream().filter(at -> {
            double away = Math.sqrt(at.distToCenterSqr(player.position()));
            return away > 9 && away < 40 && Math.abs(at.getY() - player.getY()) < 8 && level.isPositionEntityTicking(at) && SmartMonumentGeneration.ready(level, new ChunkPos(at))
                    && level.getBlockState(at.below()).isSolid() && level.noCollision(ModEntities.RIFT_STALKER.get().getAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5));
        }).toList();
        return near.isEmpty() ? null : come(level, near.get(level.random.nextInt(near.size())), false, null);
    }

    public static boolean rises(long time) { return Math.floorMod(time, TURN) < TURN / 2; }
    /** The room without gravity: up for five seconds, slowly down for another five. Once its anchor holds, only down. */
    private static void gravity(ServerLevel level, long time) {
        AABB room = SmartMonumentSectorSix.weightless(), lift = SmartMonumentSectorSix.lift();
        boolean on = !holds(level, SmartMonumentSectorSix.GRAVITY), up = on && rises(time);
        for (ServerPlayer player : level.getPlayers(player -> !player.isSpectator() && room.intersects(player.getBoundingBox()))) {
            weigh(player, up && lift.intersects(player.getBoundingBox()));
            if (on && Math.floorMod(time, TURN / 2) < 5) { player.playNotifySound(SoundEvents.CONDUIT_AMBIENT_SHORT, SoundSource.BLOCKS, 1, up ? 1.8F : 0.6F); }
            if (up) { level.sendParticles(player, ParticleTypes.REVERSE_PORTAL, false, player.getX(), player.getY(), player.getZ(), 12, 3, 0.2, 3, 0.05); }
        }
    }
    /** Goes up, or falls slowly. Both last a moment longer than until the next time. */
    public static void weigh(LivingEntity one, boolean up) {
        if (up) { one.removeEffect(MobEffects.SLOW_FALLING); one.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 8, 3, true, false)); }
        else { one.removeEffect(MobEffects.LEVITATION); one.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, true, false)); }
        one.fallDistance = 0;
    }

    /** Somebody touched the Rift: a portal takes them on; the Rift itself throws them back to the island's edge. */
    public static void touched(ServerLevel level, BlockPos pos, LivingEntity one) {
        if (!here(level) || one.isPassenger() || one.isOnPortalCooldown() || one.isSpectator()) { return; }
        int cell = SmartMonumentSectorSix.through(pos);
        if (cell >= 0) {
            one.setPortalCooldown();
            move(level, one, SmartMonumentSectorSix.arrival(cell));
        } else if (one instanceof Player && !closed(level) && Math.max(Math.abs(SmartMonumentSectorSix.middle().getX() - pos.getX()), Math.abs(SmartMonumentSectorSix.middle().getZ() - pos.getZ())) < 14) {
            one.setPortalCooldown();
            move(level, one, SmartMonumentSectorSix.middle().offset(11, 0, 0));
            one.hurt(level.damageSources().magic(), 3);
        }
    }
    private static void move(ServerLevel level, LivingEntity one, BlockPos to) {
        level.sendParticles(ParticleTypes.PORTAL, one.getX(), one.getY() + 1, one.getZ(), 30, 0.3, 0.8, 0.3, 0.3);
        one.setDeltaMovement(0, 0, 0);
        one.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        one.fallDistance = 0;
        level.playSound(null, to, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1, 0.7F);
    }
    /** Whoever fell between the halves goes back to the nearest pier, a little hurt; it never kills. */
    private static void giveBack(ServerLevel level) {
        for (ServerPlayer player : level.getPlayers(player -> player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !player.isFallFlying() && SmartMonumentSectorSix.falls(player.getX(), player.getY(), player.getZ()))) {
            move(level, player, SmartMonumentSectorSix.pier(player.getX(), player.getZ()));
            if (player.getHealth() > 5) { player.hurt(level.damageSources().magic(), 4); }
            player.displayClientMessage(Component.translatable("message.smartcraft.containment.returned").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        long time = level.getGameTime();
        if (charge >= 0) { charging(level); }
        if (time % 5 != 0) { return; }
        gravity(level, time);
        giveBack(level);
        if (time % EVERY == 0 && charge < 0 && !closed(level)) {
            for (ServerPlayer player : level.getPlayers(player -> player.isAlive() && !player.isSpectator() && !player.isCreative() && SmartMonumentPalette.sectorAt(player.getX(), player.getY(), player.getZ()) == 6)) { intrude(level, player); }
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); charge = -1; BAR.removeAllPlayers(); }
}

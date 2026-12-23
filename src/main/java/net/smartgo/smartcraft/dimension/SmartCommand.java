package net.smartgo.smartcraft.dimension;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartDialBlock;
import net.smartgo.smartcraft.block.custom.SmartRelayBlock;
import net.smartgo.smartcraft.block.custom.SmartSocketBlock;
import net.smartgo.smartcraft.block.custom.SmartTerminalBlock;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SentinelDrone;
import net.smartgo.smartcraft.entity.SmartCommander;
import net.smartgo.smartcraft.worldgen.SmartLaserFences;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorEight;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Command Centre, Sector VIII of the Smart Monument. Three barriers shut the way to its bridge, one for each terminal:
 * the first asks for a code that has to be found around the sector, the second for the nine relays of its board, and the
 * third is at the end of a corridor of lasers. On the bridge waits the commander; when it falls, the armour over the
 * great window opens upon the Smart Cube.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartCommand {
    private SmartCommand() {}
    private static final int CODE = SmartMonumentSectorEight.CODE, RELAYS = SmartMonumentSectorEight.RELAYS, LASERS = SmartMonumentSectorEight.LASERS, COMMANDER = SmartMonumentSectorEight.COMMANDER;
    /** The three terminals that have to be unlocked before the commander shows up. */
    private static final int KEYS = 0b111;
    private static final String POST = "SmartcraftDronePost";
    /** Ticks until a drone of the docks is back, and between two alarms. */
    private static final int RETURNS = 12000, ALARM_REST = 200;
    /** What a beam does to whoever it touches, apart from sending them back. */
    public static final float BURN = 4;

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_command", "command", SmartMonumentSectorEight.TERMINALS, 60, 330) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorEight.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorEight.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorEight.middle(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? middle() : SmartMonumentSectorEight.terminal(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 60, 0.5, 0.5, 0.5, 0.3);
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BEACON_ACTIVATE, 1, circuit == count ? 0.7F : 1.2F);
                sound(player, circuit == count ? SoundEvents.WARDEN_EMERGE : SoundEvents.IRON_DOOR_OPEN, 1, 0.5F);
            }
        }
    };

    private static boolean here(ServerLevel level) { return level.dimension().equals(SmartDimensionTravel.SMART); }
    public static boolean open(ServerLevel level, int terminal) { return (CIRCUITS.state(level) & 1 << terminal) != 0; }
    /** Which of the centre's terminals this block is, or -1. */
    public static int terminal(ServerLevel level, BlockPos pos) { return here(level) ? SmartMonumentSectorEight.terminalAt(pos) : -1; }
    public static void light(ServerLevel level, BlockPos pos, boolean on) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_TERMINAL.get())) { level.setBlock(pos, state.setValue(SmartTerminalBlock.LIT, on), 3); }
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6F, on ? 1.4F : 0.8F);
    }
    private static void unlock(ServerLevel level, int index) { light(level, SmartMonumentSectorEight.terminal(index), true); CIRCUITS.open(level, index); }
    private static void say(Player player, String what, ChatFormatting colour) { player.displayClientMessage(Component.translatable("message.smartcraft.command." + what).withStyle(colour), true); }

    /** Somebody uses a terminal that is still locked. */
    public static void touch(ServerLevel level, int index, Player player) {
        if (open(level, index)) { unlock(level, index); return; }
        if (index == CODE) {
            for (int i = 0; i < SmartMonumentSectorEight.DIALS; i++) {
                var dial = level.getBlockState(SmartMonumentSectorEight.dial(i));
                if (dial.is(ModBlocks.SMART_DIAL.get()) && dial.getValue(SmartDialBlock.PIPS) == SmartMonumentSectorEight.figure(i)) { continue; }
                say(player, "wrong", ChatFormatting.RED);
                level.playSound(null, SmartMonumentSectorEight.terminal(CODE), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1.6F, 0.5F);
                alarm(level, CODE);
                return;
            }
            unlock(level, CODE);
        } else if (index == RELAYS) {
            if (whole(level)) { unlock(level, RELAYS); } else { say(player, "relays", ChatFormatting.YELLOW); }
        } else if (index == LASERS) { unlock(level, LASERS); }
        else if ((CIRCUITS.state(level) & KEYS) != KEYS) { say(player, "barriers", ChatFormatting.YELLOW); }
        else if (level.getDifficulty() == Difficulty.PEACEFUL) { unlock(level, COMMANDER); }   // nobody defends it
        else { say(player, "commander", ChatFormatting.RED); }
    }

    // ---------------------------------------------------------------- the board

    private static boolean whole(ServerLevel level) {
        for (int i = 0; i < SmartMonumentSectorEight.SIDE * SmartMonumentSectorEight.SIDE; i++) {
            var state = level.getBlockState(SmartMonumentSectorEight.relay(i));
            if (!state.is(ModBlocks.SMART_RELAY.get()) || !state.getValue(SmartRelayBlock.LIT)) { return false; }
        }
        return true;
    }
    private static void flip(ServerLevel level, BlockPos pos) { var state = level.getBlockState(pos); if (state.is(ModBlocks.SMART_RELAY.get())) { level.setBlock(pos, state.cycle(SmartRelayBlock.LIT), 3); } }
    /** Somebody touches a relay: on the board, those beside it change with it. */
    public static void relay(ServerLevel level, BlockPos pos, Player player) {
        int index = -1, all = SmartMonumentSectorEight.SIDE * SmartMonumentSectorEight.SIDE;
        for (int i = 0; here(level) && i < all; i++) { if (SmartMonumentSectorEight.relay(i).equals(pos)) { index = i; } }
        if (index >= 0 && open(level, RELAYS)) { CIRCUITS.tell(level, player); return; }
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, 0.8F);
        if (index < 0) { flip(level, pos); return; }
        for (int i = 0; i < all; i++) { if (SmartMonumentSectorEight.beside(index, i)) { flip(level, SmartMonumentSectorEight.relay(i)); } }
        if (whole(level)) { unlock(level, RELAYS); }
    }

    // ---------------------------------------------------------------- the sockets

    /** Whether the mission of one of the first seven sectors is done; the hangar has none yet. */
    public static boolean done(ServerLevel level, int sector) {
        SmartCircuits circuits = switch (sector) { case 2 -> SmartPlant.CIRCUITS; case 3 -> SmartPrison.CIRCUITS; case 4 -> SmartLabs.CIRCUITS; case 5 -> SmartFactory.CIRCUITS; case 6 -> SmartContainment.CIRCUITS; case 7 -> SmartArchive.CIRCUITS; default -> null; };
        return circuits != null && (circuits.state(level) & circuits.running()) != 0;
    }
    public static void socket(ServerLevel level, int sector, Player player) {
        boolean done = here(level) && done(level, sector);
        player.displayClientMessage(Component.translatable("message.smartcraft.command.socket." + (done ? "done" : sector == 1 ? "none" : "waits"), Component.translatable("message.smartcraft.command.sector." + sector)).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.7F, done ? 1.5F : 0.7F);
    }
    /** Lights the sockets of the sectors that are done. */
    public static void sockets(ServerLevel level) {
        for (int sector = 1; sector <= SmartMonumentSectorEight.SOCKETS; sector++) {
            BlockPos pos = SmartMonumentSectorEight.socket(sector);
            var state = level.getBlockState(pos);
            if (state.is(ModBlocks.SMART_SOCKET.get()) && state.getValue(SmartSocketBlock.LIT) != done(level, sector)) { level.setBlock(pos, state.cycle(SmartSocketBlock.LIT), 3); }
        }
    }

    // ---------------------------------------------------------------- the lasers and the drones

    /** Sends back to the way in whoever is touching a beam; returns whether it did. */
    public static boolean burn(ServerLevel level, Player player, long time) {
        if (!SmartMonumentSectorEight.corridor().intersects(player.getBoundingBox()) || !SmartLaserFences.touches(player.getBoundingBox(), time)) { return false; }
        Vec3 start = SmartMonumentSectorEight.start();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1, player.getZ(), 40, 0.3, 0.6, 0.3, 0.2);
        level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.2F, 0.6F);
        player.hurt(level.damageSources().magic(), BURN);
        if (!player.isAlive()) { return true; }
        player.stopRiding();
        player.teleportTo(start.x, start.y, start.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1, 0.8F);
        say(player, "laser", ChatFormatting.RED);
        alarm(level, LASERS);
        return true;
    }
    private static long rests = Long.MIN_VALUE;
    /** Two drones come to see what happens, unless there are some about already. */
    public static void alarm(ServerLevel level, int terminal) {
        BlockPos middle = SmartMonumentSectorEight.terminal(terminal);
        if (level.getDifficulty() == Difficulty.PEACEFUL || level.getGameTime() < rests || !level.getEntitiesOfClass(SentinelDrone.class, new AABB(middle).inflate(70, 24, 70), Entity::isAlive).isEmpty()) { return; }
        rests = level.getGameTime() + ALARM_REST;
        level.playSound(null, middle, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3, 0.6F);
        for (int i = 0; i < 2; i++) { if (running(level, SmartMonumentSectorEight.alarm(terminal, i))) { drone(level, SmartMonumentSectorEight.alarm(terminal, i), 24); } }
    }
    private static boolean running(ServerLevel level, BlockPos at) { return level.isPositionEntityTicking(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)) && SmartMonumentGeneration.ready(level, new ChunkPos(at)); }
    private static SentinelDrone drone(ServerLevel level, BlockPos at, int range) { return SmartPrison.release(level, ModEntities.SENTINEL_DRONE.get(), at, drone -> drone.restrictTo(at, range)); }

    private static final long[] back = new long[SmartMonumentSectorEight.DRONE_POSTS];
    private static int number(Entity one) { return one instanceof SentinelDrone && one.getPersistentData().contains(POST) ? one.getPersistentData().getInt(POST) : -1; }
    /** The drones that are awake in their docks. */
    public static void watch(ServerLevel level) {
        AABB docks = SmartMonumentSectorEight.docks();
        if (level.getDifficulty() == Difficulty.PEACEFUL || level.getPlayers(player -> !player.isSpectator() && docks.inflate(20, 4, 20).intersects(player.getBoundingBox())).isEmpty() || !loaded(level, docks)) { return; }
        var there = level.getEntitiesOfClass(SentinelDrone.class, docks.inflate(30, 16, 30), drone -> drone.isAlive() && number(drone) >= 0);
        for (int i = 0; i < SmartMonumentSectorEight.DRONE_POSTS; i++) {
            int index = i;
            if (level.getGameTime() < back[i] || there.stream().anyMatch(drone -> number(drone) == index)) { continue; }
            SentinelDrone drone = drone(level, SmartMonumentSectorEight.drone(i), 28);
            if (drone != null) { drone.getPersistentData().putInt(POST, index); drone.setPersistenceRequired(); }
        }
    }
    private static boolean loaded(ServerLevel level, AABB area) {
        ChunkPos low = new ChunkPos(BlockPos.containing(area.minX, 0, area.minZ)), high = new ChunkPos(BlockPos.containing(area.maxX, 0, area.maxZ));
        for (int x = low.x; x <= high.x; x++) { for (int z = low.z; z <= high.z; z++) { if (!level.hasChunk(x, z) || !level.areEntitiesLoaded(ChunkPos.asLong(x, z)) || !SmartMonumentGeneration.ready(level, new ChunkPos(x, z))) { return false; } } }
        return true;
    }

    // ---------------------------------------------------------------- the commander

    /** The commander at its post, once the barriers are gone and until it has fallen; returns it, or null. */
    public static SmartCommander post(ServerLevel level) {
        if ((CIRCUITS.state(level) & KEYS) != KEYS || open(level, COMMANDER) || level.getDifficulty() == Difficulty.PEACEFUL) { return null; }
        // All of the bridge has to be there: it could be asleep in a part that is not.
        if (!loaded(level, SmartMonumentSectorEight.hall())) { return null; }
        for (SmartCommander one : level.getEntitiesOfClass(SmartCommander.class, SmartMonumentSectorEight.hall().inflate(30, 20, 30), one -> one.isAlive() && SmartPrison.belongs(one))) { return one; }
        BlockPos at = SmartMonumentSectorEight.post();
        return SmartPrison.release(level, ModEntities.SMART_COMMANDER.get(), at, one -> { one.restrictTo(at, 30); one.setPersistenceRequired(); });
    }
    @SubscribeEvent public static void died(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !here(level)) { return; }
        int index = number(event.getEntity());
        if (index >= 0 && index < back.length) { back[index] = level.getGameTime() + RETURNS; }
        if (event.getEntity() instanceof SmartCommander one && SmartPrison.belongs(one) && (CIRCUITS.state(level) & KEYS) == KEYS && !open(level, COMMANDER)) { unlock(level, COMMANDER); }
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        long time = level.getGameTime();
        if (!open(level, LASERS)) {
            for (ServerPlayer player : level.getPlayers(player -> player.isAlive() && !player.isSpectator() && !player.isCreative() && SmartMonumentSectorEight.corridor().intersects(player.getBoundingBox()))) { burn(level, player, time); }
        }
        if (time % 40 == 0) { watch(level); }
        if (time % 20 == 0 && !level.getPlayers(player -> !player.isSpectator() && SmartMonumentSectorEight.aboard(player.getX(), player.getY(), player.getZ())).isEmpty()) { post(level); sockets(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); rests = Long.MIN_VALUE; Arrays.fill(back, 0); }
}

package net.smartgo.smartcraft.dimension;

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
import net.minecraft.world.entity.LivingEntity;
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
import net.smartgo.smartcraft.block.custom.SmartGaugeBlock;
import net.smartgo.smartcraft.block.custom.SmartWireBlock;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SiegeWalker;
import net.smartgo.smartcraft.entity.SmartMachine;
import net.smartgo.smartcraft.worldgen.SmartMonumentLaunch;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;
import static net.smartgo.smartcraft.worldgen.SmartMonumentLaunch.*;

/**
 * The last launch, the mission of the ring's hangar (Sector I, docs/sector-1-hangar.md). Its ship needs fuel (the needle
 * of a gauge has to be stopped three times), a shield behind it (the crane takes so many steps forwards and so many back)
 * and current (a board of wires to turn). Then the siege walker that seemed an ornament gets up; once it has fallen the
 * launch can be given: the gate opens, ten seconds are counted and the ship flies out, leaving open the pit it stood on.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartLaunch {
    private SmartLaunch() {}
    /** What has to be ready before the walker wakes. */
    private static final int READY = 1 << FUEL | 1 << CRANE | 1 << WIRES;
    private static final float STEAM = 2;

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_launch", "launch", STEPS, 200, 330) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentLaunch.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentLaunch.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentLaunch.middle(); }
        @Override protected BlockPos origin(int circuit) { return SmartMonumentLaunch.origin(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BEACON_ACTIVATE, 1, circuit == count ? 0.9F : 1.2F);
                if (circuit == LAUNCH) { sound(player, SoundEvents.RAID_HORN.value(), 60, 1); sound(player, SoundEvents.IRON_DOOR_OPEN, 1, 0.4F); }
            }
            if (circuit == count) { depart(level); }
        }
    };

    private static boolean here(ServerLevel level) { return level.dimension().equals(SmartDimensionTravel.SMART); }
    public static boolean open(ServerLevel level, int circuit) { return (CIRCUITS.state(level) & 1 << circuit) != 0; }
    /** Which of the hangar's terminals this block is, or -1. */
    public static int terminal(ServerLevel level, BlockPos pos) { return here(level) ? SmartMonumentLaunch.terminalAt(pos) : -1; }
    private static void say(Player player, ChatFormatting colour, String what, Object... with) { player.displayClientMessage(Component.translatable("message.smartcraft.launch." + what, with).withStyle(colour), true); }

    /** Somebody uses one of the terminals. */
    public static void touch(ServerLevel level, int index, Player player) {
        if (index == FUEL) { if (open(level, FUEL)) { SmartCommand.light(level, SmartMonumentLaunch.terminal(FUEL), true); CIRCUITS.tell(level, player); } else { stop(level, player); } }
        else if (index == LAUNCH) { launch(level, player); }
        else if (open(level, CRANE)) { SmartCommand.light(level, SmartMonumentLaunch.terminal(index), true); CIRCUITS.tell(level, player); }
        else { pull(level, index == FORTH ? FORWARDS : -BACKWARDS, player); }
    }
    private static void launch(ServerLevel level, Player player) {
        if (open(level, LAUNCH)) { CIRCUITS.tell(level, player); return; }
        int open = CIRCUITS.state(level), before = READY | 1 << SIEGE;
        if ((open & before) == before) { SmartCommand.light(level, SmartMonumentLaunch.terminal(LAUNCH), true); CIRCUITS.open(level, LAUNCH); return; }
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1, 0.6F);
        player.sendSystemMessage(Component.translatable("message.smartcraft.launch.list").withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < LAUNCH; i++) {
            boolean done = (open & 1 << i) != 0;
            player.sendSystemMessage(Component.literal(done ? " ✔ " : " ✘ ").append(Component.translatable("message.smartcraft.launch.step." + i)).withStyle(done ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
    }

    // ---------------------------------------------------------------- the gauge

    private static int round;
    /** How many times the needle has been stopped well in a row. */
    public static int round() { return round; }
    private static void mark(ServerLevel level, BlockPos pos, boolean lit) {
        var state = level.getBlockState(pos);
        if (state.is(ModBlocks.SMART_GAUGE.get()) && state.getValue(SmartGaugeBlock.LIT) != lit) { level.setBlock(pos, state.setValue(SmartGaugeBlock.LIT, lit), 2); }
    }
    /** Moves the needle, while there is somebody to see it. */
    private static void needle(ServerLevel level, long time) {
        BlockPos middle = gauge(GAUGE / 2);
        if (!level.isLoaded(middle) || level.getNearestPlayer(middle.getX(), middle.getY(), middle.getZ(), 40, false) == null) { return; }
        boolean done = open(level, FUEL);
        int needle = SmartMonumentLaunch.needle(time, round);
        for (int i = 0; i < GAUGE; i++) { mark(level, gauge(i), done ? good(i) : i == needle); }
        for (int i = 0; i < ROUNDS; i++) { mark(level, SmartMonumentLaunch.stopped(i), done || i < round); }
    }
    private static void stop(ServerLevel level, Player player) {
        long time = level.getGameTime();
        BlockPos at = SmartMonumentLaunch.terminal(FUEL);
        // What counts is what was seen, and that is always a little late.
        if (good(SmartMonumentLaunch.needle(time, round)) || good(SmartMonumentLaunch.needle(time - 3, round))) {
            level.playSound(null, at, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.5F, 0.9F + round * 0.3F);
            if (++round < ROUNDS) { say(player, ChatFormatting.GREEN, "pressure", round, ROUNDS); return; }
            round = 0;
            SmartCommand.light(level, at, true);
            CIRCUITS.open(level, FUEL);
            return;
        }
        round = 0;
        say(player, ChatFormatting.RED, "steam");
        level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.5F, 0.6F);
        level.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 1, 40, 0.4, 0.4, 0.6, 0.12);
        player.hurt(level.damageSources().hotFloor(), STEAM);
    }

    // ---------------------------------------------------------------- the crane

    private static SmartMachine crane;
    private static int station = FIRST;
    private static double place = FIRST;
    private static float drop;
    public static SmartMachine crane() { return crane != null && crane.isAlive() ? crane : null; }
    public static int station() { return station; }
    private static SmartMachine machine(ServerLevel level, Vec3 at, boolean ship) {
        BlockPos pos = BlockPos.containing(at);
        if (!level.isPositionEntityTicking(pos) || !SmartMonumentGeneration.ready(level, new ChunkPos(pos))) { return null; }
        SmartMachine machine = ModEntities.SMART_MACHINE.get().create(level);
        if (machine == null) { return null; }
        if (ship) { machine.makeShip(); }
        machine.moveTo(at.x, at.y, at.z, 0, 0);
        return level.addFreshEntity(machine) ? machine : null;
    }
    /** Puts the crane's load where it was left, unless it is there. */
    public static void hang(ServerLevel level) { if (crane() == null && !open(level, CRANE)) { crane = machine(level, load(place), false); if (crane != null) { crane.lower(drop); } } }
    private static void pull(ServerLevel level, int steps, Player player) {
        hang(level);
        if (crane() == null) { say(player, ChatFormatting.GRAY, "far"); return; }
        if (place != station || drop > 0) { say(player, ChatFormatting.GRAY, "moving"); return; }
        int next = station + steps;
        if (next < 0 || next >= STATIONS) {
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 1, 0.6F);
            say(player, ChatFormatting.RED, "limit", station, DOCK, STATIONS - 1);
            return;
        }
        station = next;
        level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, steps > 0 ? 1.2F : 0.8F);
        say(player, ChatFormatting.YELLOW, "crane", station, DOCK);
    }
    /** One tick of the crane's run, and of its load going down when it is where it has to be. */
    private static void haul(ServerLevel level) {
        SmartMachine load = crane();
        if (load == null) { return; }
        if (open(level, CRANE)) { load.discard(); crane = null; return; }
        if (place != station) {
            double step = 1.0 / STATION;
            place = Math.abs(station - place) <= step ? station : place + Math.signum(station - place) * step;
            Vec3 at = load(place);
            load.setPos(at);
            if (level.getGameTime() % 8 == 0) { level.playSound(null, at.x, at.y + 10, at.z, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 5, 0.6F); }
            return;
        }
        if (station != DOCK) { return; }
        if (drop == 0) { level.playSound(null, load.getX(), load.getY(), load.getZ(), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 5, 0.5F); }
        drop = Math.min(DROP, drop + 0.5F);
        load.lower(drop);
        AABB under = new AABB(load.getX() - 4, load.getY() - drop - 1, load.getZ() - 4.5, load.getX() + 4, load.getY() - drop + 6, load.getZ() + 4.5);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, under)) { near.teleportTo(load.getX() - 5.5, load.getY() - DROP, near.getZ()); }   // nobody is left inside it
        if (drop < DROP) { return; }
        level.playSound(null, load.getX(), load.getY() - drop, load.getZ(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 5, 0.5F);
        level.sendParticles(ParticleTypes.CLOUD, load.getX(), load.getY() - drop, load.getZ(), 80, 4, 0.2, 4, 0.05);
        CIRCUITS.open(level, CRANE);
        for (int x = -4; x < 4; x += 7) { for (int z = -4; z <= 4; z += 8) { catchUp(level, BlockPos.containing(load.getX() + x, load.getY(), load.getZ() + z)); } }
        for (int index : new int[]{BACK, FORTH}) { SmartCommand.light(level, SmartMonumentLaunch.terminal(index), true); }
        load.discard();
        crane = null; drop = 0;
    }
    /** Changes a chunk at once, for what takes the place of an entity or leaves it to one. */
    private static void catchUp(ServerLevel level, BlockPos at) { ChunkPos chunk = new ChunkPos(at); if (level.hasChunk(chunk.x, chunk.z) && SmartMonumentGeneration.ready(level, chunk)) { CIRCUITS.refresh(level, chunk); } }

    // ---------------------------------------------------------------- the wires

    private static boolean onBoard(BlockPos pos) { for (int c = 0; c < COLUMNS; c++) { for (int r = 0; r < ROWS; r++) { if (wire(c, r).equals(pos)) { return true; } } } return false; }
    /** Whether a piece of wire can be turned: on the board, not any more once the current gets through. */
    public static boolean mayTurn(ServerLevel level, BlockPos pos, Player player) {
        if (!here(level) || !onBoard(pos) || !open(level, WIRES)) { return true; }
        CIRCUITS.tell(level, player);
        return false;
    }
    public static void turned(ServerLevel level, BlockPos pos) { if (here(level) && onBoard(pos) && flow(level)) { CIRCUITS.open(level, WIRES); } }
    /** Lights the pieces the current reaches; returns whether it gets out. */
    private static boolean flow(ServerLevel level) {
        int[][] turns = new int[ROWS][COLUMNS];
        for (int r = 0; r < ROWS; r++) { for (int c = 0; c < COLUMNS; c++) { var state = level.getBlockState(wire(c, r)); if (!state.is(ModBlocks.SMART_WIRE.get())) { return false; } turns[r][c] = state.getValue(SmartWireBlock.TURN); } }
        boolean[] live = current(turns);
        for (int r = 0; r < ROWS; r++) { for (int c = 0; c < COLUMNS; c++) { var state = level.getBlockState(wire(c, r)); if (state.getValue(SmartWireBlock.LIT) != live[r * COLUMNS + c]) { level.setBlock(wire(c, r), state.cycle(SmartWireBlock.LIT), 2); } } }
        return live[COLUMNS * ROWS];
    }

    // ---------------------------------------------------------------- the walker and the ship

    private static void clear(ServerLevel level) {
        AABB pad = AABB.ofSize(walkerHome(), 26, 4, 22);
        ChunkPos low = new ChunkPos(BlockPos.containing(pad.minX, 0, pad.minZ)), high = new ChunkPos(BlockPos.containing(pad.maxX, 0, pad.maxZ));
        for (int x = low.x; x <= high.x; x++) {
            for (int z = low.z; z <= high.z; z++) {
                for (var cell : SmartMonumentLaunch.circuits(new ChunkPos(x, z))) { if (cell.circuit() == SIEGE && level.getBlockState(cell.pos()).is(cell.off().getBlock())) { level.setBlock(cell.pos(), cell.on(), 2); } }
            }
        }
    }
    /** The walker, once all is ready and until it has fallen; returns it, or null. */
    public static SiegeWalker wake(ServerLevel level) {
        if ((CIRCUITS.state(level) & READY) != READY || open(level, SIEGE)) { return null; }
        if (level.getDifficulty() == Difficulty.PEACEFUL) { CIRCUITS.open(level, SIEGE); return null; }   // it falls apart by itself
        if (!SmartCommand.loaded(level, hangar())) { return null; }
        for (SiegeWalker one : level.getEntitiesOfClass(SiegeWalker.class, hangar().inflate(20), one -> one.isAlive() && SmartPrison.belongs(one))) { return one; }
        SiegeWalker walker = ModEntities.SIEGE_WALKER.get().create(level);
        if (walker == null) { return null; }
        Vec3 at = walkerHome();
        walker.moveTo(at.x, at.y, at.z, -90, 0);
        walker.setPersistenceRequired();
        SmartPrison.admit(walker);
        walker.awaken();
        if (!level.addFreshEntity(walker)) { return null; }
        clear(level);
        for (ServerPlayer player : CIRCUITS.inside(level)) { say(player, ChatFormatting.RED, "wakes"); player.playNotifySound(SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1, 0.6F); }
        return walker;
    }
    private static void depart(ServerLevel level) {
        Vec3 at = shipHome();
        if (machine(level, at, true) == null) { return; }
        for (int x = -12; x <= 12; x += 12) { for (int z = -10; z <= 9; z += 19) { catchUp(level, BlockPos.containing(at.x + x, at.y, at.z + z)); } }
    }

    @SubscribeEvent public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof SiegeWalker one && one.level() instanceof ServerLevel level && here(level) && SmartPrison.belongs(one) && (CIRCUITS.state(level) & READY) == READY && !open(level, SIEGE)) { CIRCUITS.open(level, SIEGE); }
    }
    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        long time = level.getGameTime();
        needle(level, time);
        haul(level);
        int left = CIRCUITS.remaining();
        if (left > 0 && left % 20 == 0) {
            for (ServerPlayer player : CIRCUITS.inside(level)) { say(player, ChatFormatting.GOLD, "count", left / 20); player.playNotifySound(SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 1, left <= 60 ? 1.6F : 1); }
        }
        if (time % 20 == 0 && !level.getPlayers(player -> !player.isSpectator() && hangar().inflate(12, 0, 30).contains(player.position())).isEmpty()) { hang(level); wake(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); reset(); }
    /** Forgets the round of the gauge and where the crane was. */
    public static void reset() { round = 0; if (crane != null) { crane.discard(); } crane = null; station = FIRST; place = FIRST; drop = 0; }
}

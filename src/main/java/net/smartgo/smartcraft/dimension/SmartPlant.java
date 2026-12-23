package net.smartgo.smartcraft.dimension;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.network.SmartSectorNetwork;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The energy of the Distribution Plant, Sector II of the Smart Monument: each of its four valves lights the lamps of its
 * circuit and brings water back to its channels, and with the four open the reactor starts ({@link SmartCircuits}).
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartPlant {
    private SmartPlant() {}
    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_plant", "plant", 4, 60, 450) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorTwo.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorTwo.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorTwo.reactor(); }
        @Override protected BlockPos origin(int circuit) { return circuit == count ? middle() : SmartMonumentSectorTwo.valve(circuit); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            if (circuit < count) {
                level.playSound(null, at, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3, 0.7F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 60, 0.8, 0.8, 0.8, 0.3);
                return;
            }
            for (ServerPlayer player : players) { sound(player, SoundEvents.END_PORTAL_SPAWN, 0.7F, 0.8F); sound(player, SoundEvents.BEACON_ACTIVATE, 1, 0.5F); }
            level.sendParticles(ParticleTypes.END_ROD, at.getX(), at.getY(), at.getZ(), 200, 6, 8, 6, 0.15);
        }
    };

    /** Which of the plant's valves this block is, or -1. */
    public static int valve(ServerLevel level, BlockPos pos) { return level.dimension().equals(SmartDimensionTravel.SMART) ? SmartMonumentSectorTwo.valveAt(pos) : -1; }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        if (level.getGameTime() % 80 == 0) { hum(level); }
        if (level.getGameTime() % 10 == 0) { for (ServerPlayer player : CIRCUITS.inside(level)) { SmartSectorNetwork.plant(player, CIRCUITS.state(level), CIRCUITS.count + 1); } }
    }
    /** The running reactor is heard, and throws sparks. */
    private static void hum(ServerLevel level) {
        BlockPos at = SmartMonumentSectorTwo.reactor();
        if (!level.hasChunk(at.getX() >> 4, at.getZ() >> 4) || level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), 48, false) == null || (CIRCUITS.state(level) & CIRCUITS.running()) == 0) { return; }
        level.playSound(null, at, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 3, 0.5F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX(), at.getY() - 6, at.getZ(), 30, 8, 3, 8, 0.05);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); }
}

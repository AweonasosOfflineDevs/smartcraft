package net.smartgo.smartcraft.dimension;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.smartgo.smartcraft.block.custom.SmartSampleBlock;
import net.smartgo.smartcraft.entity.HeadCrawler;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorFour;
import net.smartgo.smartcraft.worldgen.SmartMonumentSectorTwo;

/**
 * The Laboratories, Sector IV of the Smart Monument. Three samples have to be taken to the synthesizer in the sphere: that
 * of Darkgocum waits in the middle of a pool of it, that of gas in a room full of it, and those who guard the mutant one
 * get out when it is taken. Each one delivered puts an end to its danger; the three together open the sphere's core.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartLabs {
    private SmartLabs() {}
    private static final int GAS = 1, MUTANT = 2;

    public static final SmartCircuits CIRCUITS = new SmartCircuits("smartcraft_labs", "labs", SmartMonumentSectorFour.SAMPLES, 60, 300) {
        @Override protected boolean near(ChunkPos chunk) { return SmartMonumentSectorFour.near(chunk); }
        @Override protected Collection<SmartMonumentSectorTwo.Powered> cells(ChunkPos chunk) { return SmartMonumentSectorFour.circuits(chunk); }
        @Override protected BlockPos middle() { return SmartMonumentSectorFour.middle(); }
        @Override protected BlockPos origin(int circuit) { return SmartMonumentSectorFour.synthesizer(); }
        @Override protected void effects(ServerLevel level, int circuit, List<ServerPlayer> players) {
            BlockPos at = origin(circuit);
            level.sendParticles(ParticleTypes.ENTITY_EFFECT, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 60, 0.6, 0.6, 0.6, 1);
            for (ServerPlayer player : players) {
                sound(player, circuit == count ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BREWING_STAND_BREW, 1, 0.6F);
                if (circuit == count) { sound(player, SoundEvents.GLASS_BREAK, 1, 0.5F); }
            }
        }
    };

    private static boolean here(ServerLevel level) { return level.dimension().equals(SmartDimensionTravel.SMART); }
    /** Which of the sector's racks this block is, or -1. */
    public static int rack(ServerLevel level, BlockPos pos) { return here(level) ? SmartMonumentSectorFour.rackAt(pos) : -1; }
    public static boolean synthesizer(ServerLevel level, BlockPos pos) { return here(level) && SmartMonumentSectorFour.synthesizer().equals(pos); }
    public static boolean delivered(ServerLevel level, int sample) { return (CIRCUITS.state(level) & 1 << sample) != 0; }
    public static int count(ServerLevel level) { return Integer.bitCount(CIRCUITS.state(level) & CIRCUITS.all()); }
    /** The names of the samples still to be delivered. */
    public static Component missing(ServerLevel level) {
        MutableComponent names = Component.empty();
        for (int i = 0; i < CIRCUITS.count; i++) { if (!delivered(level, i)) { if (!names.getSiblings().isEmpty()) { names.append(", "); } names.append(SmartSampleBlock.flask(i).getDescription()); } }
        return names;
    }

    /** Somebody took a sample: with the mutant one, its keepers come out of their capsules, unless they are already about. */
    public static void taken(ServerLevel level, int sample, Player player) {
        if (sample != MUTANT || level.getDifficulty() == Difficulty.PEACEFUL) { return; }
        BlockPos rack = SmartMonumentSectorFour.rack(MUTANT);
        if (!level.getEntitiesOfClass(HeadCrawler.class, new AABB(rack).inflate(32), LivingEntity::isAlive).isEmpty()) { return; }
        for (BlockPos at : SmartMonumentSectorFour.specimens()) {
            SmartPrison.release(level, ModEntities.HEAD_CRAWLER.get(), at);
            level.sendParticles(ParticleTypes.SNEEZE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0.05);
        }
        level.playSound(null, rack, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2, 0.6F);
    }

    /** The gas: poison for as long as one breathes it. It never kills by itself. */
    private static void gas(ServerLevel level) {
        if (delivered(level, GAS)) { return; }
        AABB room = SmartMonumentSectorFour.gas();
        for (ServerPlayer player : level.getPlayers(player -> !player.isSpectator() && room.intersects(player.getBoundingBox()))) {
            level.sendParticles(player, ParticleTypes.SNEEZE, false, player.getX(), player.getY() + 1.5, player.getZ(), 40, 6, 2, 6, 0.01);
            poison(player);
        }
    }
    static void poison(LivingEntity breather) {
        MobEffectInstance now = breather.getEffect(MobEffects.POISON);
        // Only renewed when about to end: renewing it all the time would start its count over and it would never hurt.
        if (now == null || now.endsWithin(20)) { breather.addEffect(new MobEffectInstance(MobEffects.POISON, 100)); }
    }

    @SubscribeEvent public static void loaded(ChunkEvent.Load event) { CIRCUITS.loaded(event); }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        ServerLevel level = SmartCircuits.smart(event);
        if (level == null) { return; }
        CIRCUITS.tick(level);
        if (level.getGameTime() % 10 == 0) { gas(level); }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { CIRCUITS.clear(); }
}

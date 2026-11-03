package net.smartgo.smartcraft.client;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.entity.SmartRitual;
import net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity;

@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class SmartRitualAudio {
    private static final Map<SmartizadorBlockEntity, ChargingSound[]> SOUNDS = new IdentityHashMap<>();
    private static volatile boolean suppressMusic;
    private static int discoveryTicks;

    public static float skyOmenStrength() {
        float strength = 0;
        for (var machine : SOUNDS.keySet()) {
            if (!audible(machine)) { continue; }
            double distance = Minecraft.getInstance().player.position().distanceTo(Vec3.atCenterOf(machine.getBlockPos()));
            strength = Math.max(strength, Mth.clamp((64 - (float) distance) / 24, 0, 1));
        }
        return strength;
    }

    private static boolean audible(SmartizadorBlockEntity machine) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.level == machine.getLevel() && minecraft.player != null
                && minecraft.level.getBlockEntity(machine.getBlockPos()) == machine && machine.isRitualActive()
                && machine.ritualTime(0) < SmartRitual.DURATION
                && minecraft.player.distanceToSqr(Vec3.atCenterOf(machine.getBlockPos())) < 64 * 64;
    }

    public static void observe(SmartizadorBlockEntity machine) {
        if (!audible(machine) || SOUNDS.containsKey(machine)) { return; }
        if (!suppressMusic) { Minecraft.getInstance().getMusicManager().stopPlaying(); }
        suppressMusic = true;
        silenceMusic();
        ChargingSound[] layers = {new ChargingSound(machine, false), new ChargingSound(machine, true)};
        SOUNDS.put(machine, layers);
        for (ChargingSound layer : layers) { Minecraft.getInstance().getSoundManager().play(layer); }
    }

    private static void silenceMusic() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getSoundManager().stop(null, SoundSource.MUSIC);
        minecraft.getSoundManager().stop(null, SoundSource.RECORDS);
    }

    @SubscribeEvent public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { return; }
        Minecraft minecraft = Minecraft.getInstance();
        // Discover loaded rituals even when the player is looking away from them.
        if (minecraft.level != null && minecraft.player != null && ++discoveryTicks % 10 == 0) {
            var center = minecraft.player.chunkPosition();
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    var chunk = minecraft.level.getChunkSource().getChunk(center.x + dx, center.z + dz,
                            net.minecraft.world.level.chunk.ChunkStatus.FULL, false);
                    if (chunk == null) { continue; }
                    for (var blockEntity : chunk.getBlockEntities().values()) {
                        if (blockEntity instanceof SmartizadorBlockEntity machine) { observe(machine); }
                    }
                }
            }
        }
        SOUNDS.entrySet().removeIf(entry -> {
            if (audible(entry.getKey())) { return false; }
            for (ChargingSound layer : entry.getValue()) {
                layer.finish();
                Minecraft.getInstance().getSoundManager().stop(layer);
            }
            return true;
        });
        suppressMusic = !SOUNDS.isEmpty();
        if (suppressMusic) { silenceMusic(); }
    }

    @SubscribeEvent public static void playSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (suppressMusic && sound != null && (sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS)) {
            event.setSound(null);
        }
    }

    private static final class ChargingSound extends AbstractTickableSoundInstance {
        private final SmartizadorBlockEntity machine;
        private final boolean tone;

        ChargingSound(SmartizadorBlockEntity machine, boolean tone) {
            super(tone ? SoundEvents.BEACON_AMBIENT : SoundEvents.ELYTRA_FLYING, SoundSource.BLOCKS, RandomSource.create());
            this.machine = machine;
            this.tone = tone;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            tick();
        }

        void finish() { stop(); }

        @Override public void tick() {
            if (!audible(machine)) { stop(); return; }
            float ticks = machine.ritualTime(0);
            float progress = Mth.clamp(ticks / SmartRitual.DURATION, 0, 1);
            float spin = Mth.clamp((ticks - SmartRitual.MACHINE_LIFT_END)
                    / (SmartRitual.DURATION - SmartRitual.MACHINE_LIFT_END), 0, 1);
            double angle = SmartRitual.orbitAngle(ticks);
            float distance = (float) Minecraft.getInstance().player.position().distanceTo(Vec3.atCenterOf(machine.getBlockPos()));
            float falloff = Mth.clamp((64 - distance) / 48, 0, 1);
            float flutter = 0.88F + 0.12F * (float) Math.cos(angle * 4);
            float gain = tone ? 3.0F : 2.4F;
            volume = (0.08F + (float) Math.pow(progress, 1.1) * (tone ? 0.6F : 1.0F)) * gain * falloff * flutter;
            pitch = tone ? 0.5F + 1.5F * spin * spin : 0.55F + 1.4F * spin;
            // Listener-relative motion makes the rush circle around the player.
            x = Math.cos(angle + (tone ? Math.PI : 0)) * 0.8;
            y = 0;
            z = Math.sin(angle + (tone ? Math.PI : 0)) * 0.8;
        }
    }
}

package net.smartgo.smartcraft.client.matias;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.client.ability.ExioClient;
import net.smartgo.smartcraft.client.ability.MatiasUltCinematic;
import net.smartgo.smartcraft.client.ability.PulgaMusic;
import net.smartgo.smartcraft.sound.ModSounds;

/**
 * The ultimate's song: from the opening pose until the book closes, then it fades. He hears it whole; the others, louder
 * the closer they are to him. Full volume during the opening film, lower after it. It goes quiet under the song of a borrowed Exio duel, and the game's own music waits.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasMusic extends AbstractTickableSoundInstance {
    /** Full volume within NEAR blocks of him, silence past FAR. */
    private static final float NEAR = 10, FAR = 48;
    /** Volume once the opening film is over (1 during it). */
    private static final float AFTER = 0.6F;
    /** Ticks: the fade when the book closes, and how long it waits, silent, for someone who went out of sight. */
    private static final int FADE = 40, LOST = 600;
    private static final Map<Integer, MatiasMusic> PLAYING = new HashMap<>();
    private final int entity;
    private int lost;
    private boolean closing;

    private MatiasMusic(int entity) {
        super(ModSounds.OFFLINERS_SECRET.get(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.entity = entity;
        // A stereo song has no position in the game: its volume follows the distance here instead.
        relative = true; attenuation = Attenuation.NONE; looping = false; delay = 0;
        volume = target();
    }
    /** The book opened (nothing happens if his song already plays). */
    static void start(int entity) {
        var mc = Minecraft.getInstance();
        PLAYING.values().removeIf(m -> m.isStopped() || !mc.getSoundManager().isActive(m));
        if (PLAYING.containsKey(entity)) return;
        var music = new MatiasMusic(entity);
        PLAYING.put(entity, music);
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(music);
    }
    static void close(int entity) {
        var music = PLAYING.remove(entity);
        if (music != null) music.closing = true;
    }

    /** How loud it should be now: only the nearest one's song sounds. */
    private float target() {
        if (ExioClient.musicPlaying() || PulgaMusic.playing()) return 0;
        float mine = distance(entity);
        for (int other : PLAYING.keySet()) if (other != entity && distance(other) < mine) return 0;
        return Mth.clamp((FAR - mine) / (FAR - NEAR), 0, 1);
    }
    private static float distance(int entity) {
        var mc = Minecraft.getInstance();
        var e = mc.level == null || mc.player == null ? null : mc.level.getEntity(entity);
        return e == null ? Float.MAX_VALUE : e.distanceTo(mc.player);
    }
    @Override public boolean canStartSilent() { return true; }
    @Override public void tick() {
        var mc = Minecraft.getInstance();
        lost = mc.level != null && mc.level.getEntity(entity) != null ? 0 : lost + 1;
        if (closing) { volume -= 1F / FADE; if (volume <= 0) stop(); return; }
        if (lost > LOST) { PLAYING.remove(entity, this); stop(); return; }
        // Down gently once the film ends, so it stays under the fight.
        volume = Mth.approach(volume, target() * (MatiasUltCinematic.posing(entity) ? 1 : AFTER), PulgaMusic.playing() ? .1F : .02F);
    }

    /** The game's background music does not start over the song. */
    @SubscribeEvent
    public static void quiet(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound != null && sound.getSource() == SoundSource.MUSIC && PLAYING.values().stream().anyMatch(m -> !m.isStopped() && m.volume > 0)) event.setSound(null);
    }
    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PLAYING.values().forEach(MatiasMusic::stop);
        PLAYING.clear();
    }
}

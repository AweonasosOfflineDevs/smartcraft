package net.smartgo.smartcraft.client.ability;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.sound.ModSounds;

/**
 * La Pulga's song: from the first instant of the intro until the play ends, whatever ends it (the shot, a broken set, his
 * death), then a quick fade. He hears it whole; the others, louder the closer they are. Only the nearest Franco's sounds.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class PulgaMusic extends AbstractTickableSoundInstance {
    /** Full volume within NEAR blocks of him, silence past FAR (a little beyond the slowed world). */
    private static final float NEAR = 10, FAR = 48;
    /** The recording is loud: this leaves room for the kick and the blast. */
    private static final float LOUD = .8F;
    /** Ticks of the fade once the play is over. */
    private static final int FADE = 12;
    private static PulgaMusic current;
    private final PulgaClient.Cast cast;

    private PulgaMusic(PulgaClient.Cast cast) {
        super(ModSounds.RIN.get(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.cast = cast;
        // A stereo song has no position in the game: its volume follows the distance here instead.
        relative = true; attenuation = Attenuation.NONE; looping = false; delay = 0;
        volume = target();
    }
    /** The intro begins. With another Franco's song already on, the nearest of the two keeps it. */
    static void start(PulgaClient.Cast cast) {
        var mc = Minecraft.getInstance();
        if (playing()) {
            if (distance(current.cast) <= distance(cast)) return;
            current.stop();
        }
        current = new PulgaMusic(cast);
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(current);
    }
    /** His song is on: the ultimate book's waits under it. */
    public static boolean playing() {
        return current != null && !current.isStopped() && !current.over() && Minecraft.getInstance().getSoundManager().isActive(current);
    }
    private boolean over() { return cast.endedAt >= 0 || PulgaClient.CASTS.get(cast.entity) != cast; }
    private float target() { return ExioClient.musicPlaying() ? 0 : LOUD * Mth.clamp((FAR - distance(cast)) / (FAR - NEAR), 0, 1); }
    private static float distance(PulgaClient.Cast cast) {
        var mc = Minecraft.getInstance();
        var franco = mc.level == null || mc.player == null ? null : mc.level.getEntity(cast.entity);
        return franco == null ? Float.MAX_VALUE : franco.distanceTo(mc.player);
    }
    @Override public boolean canStartSilent() { return true; }
    @Override public void tick() {
        if (Minecraft.getInstance().level == null) { stop(); return; }
        if (over()) { volume = Math.max(0, volume - LOUD / FADE); if (volume <= 0) stop(); return; }
        volume = Mth.approach(volume, target(), .05F);
    }

    /** The game's background music does not start over the song. */
    @SubscribeEvent
    public static void hushGameMusic(PlaySoundEvent event) {
        var sound = event.getSound();
        if (sound != null && sound.getSource() == SoundSource.MUSIC && playing()) event.setSound(null);
    }
}

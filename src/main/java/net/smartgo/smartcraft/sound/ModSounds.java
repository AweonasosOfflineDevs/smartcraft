package net.smartgo.smartcraft.sound;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.smartgo.smartcraft.SmartCraft;

/** The mod's own sounds. Files: assets/smartcraft/sounds/..., declared in assets/smartcraft/sounds.json. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SmartCraft.MOD_ID);
    /** Exio's five challenge songs (exio_song_1..5), cut and converted by tools/convert-exio-songs.cjs. */
    public static final List<RegistryObject<SoundEvent>> EXIO_SONGS = IntStream.rangeClosed(1, 5).mapToObj(i -> SOUNDS.register("exio_song_" + i,
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "exio_song_" + i)))).toList();
    /** The tame DavidSleepo's M16 shot. Until a real recording is added (sounds/m16_shot.ogg), sounds.json points at vanilla firework blasts, pitched up. */
    public static final RegistryObject<SoundEvent> M16_SHOT = SOUNDS.register("m16_shot",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "m16_shot")));
    /** Matiasmanco's ultimate, the whole time the book is open (sounds/matias/offliners_secret.ogg, 3:19, stereo, starts on the first note). */
    public static final RegistryObject<SoundEvent> OFFLINERS_SECRET = SOUNDS.register("offliners_secret",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "offliners_secret")));
    /** Franco's "La Pulga", from the intro to the shot (sounds/franco/rin.ogg: the song's first 20 s, cut by tools/cut-song.cjs). */
    public static final RegistryObject<SoundEvent> RIN = SOUNDS.register("rin",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "rin")));
    private ModSounds() {}
    public static void register(IEventBus bus) { SOUNDS.register(bus); }
}

package net.smartgo.smartcraft.ability;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** One place to swap La Pulga's placeholder vanilla sounds for custom ones later. */
public final class PulgaSounds {
    private PulgaSounds() {}
    /** Activation: Franco enters 100 FPS and the world slows down. */
    public static SoundEvent activate() { return SoundEvents.TRIDENT_RIPTIDE_3; }
    /** A successful dribble. */
    public static SoundEvent dribble() { return SoundEvents.PLAYER_ATTACK_SWEEP; }
    /** Energy charging before the kick. */
    public static SoundEvent charge() { return SoundEvents.BEACON_POWER_SELECT; }
    /** The kick itself. */
    public static SoundEvent kick() { return SoundEvents.PLAYER_ATTACK_KNOCKBACK; }
    /** The ball leaving at full speed. */
    public static SoundEvent launch() { return SoundEvents.FIREWORK_ROCKET_LAUNCH; }
    /** Impact blast. */
    public static SoundEvent blast() { return SoundEvents.FIREWORK_ROCKET_LARGE_BLAST; }
    /** Discharge on every dribbled enemy. */
    public static SoundEvent discharge() { return SoundEvents.TRIDENT_THUNDER; }
    /** The play ends and the world speeds back up. */
    public static SoundEvent end() { return SoundEvents.BEACON_DEACTIVATE; }
    /** Referee whistle of Franco's Falta táctica (placeholder: a high flute note, played twice). */
    public static SoundEvent whistle() { return SoundEvents.NOTE_BLOCK_FLUTE.value(); }
}

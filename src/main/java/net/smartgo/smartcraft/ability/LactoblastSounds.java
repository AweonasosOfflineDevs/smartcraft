package net.smartgo.smartcraft.ability;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Sound integration points. SmartCraft has no custom sound assets yet (no sounds.json), so every slot
 * temporarily points to a VANILLA sound. Replace each one with a registered SoundEvent once the real
 * Lactoblast sounds exist; no other class references concrete sounds.
 */
public final class LactoblastSounds {
    private LactoblastSounds() {}
    /** Preparation start (pose, suit opening). Placeholder. */
    public static SoundEvent prepare() { return SoundEvents.BEACON_POWER_SELECT; }
    /** Emitters accumulating energy (played mid-preparation). Placeholder. */
    public static SoundEvent charge() { return SoundEvents.RESPAWN_ANCHOR_CHARGE; }
    /** The four milk jets burst out. Placeholder. */
    public static SoundEvent fire() { return SoundEvents.PLAYER_SPLASH_HIGH_SPEED; }
    /** Continuous gushing loop, played client-side while the caster is firing. Placeholder. */
    public static SoundEvent loop() { return SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT; }
    /** Ability finished (suit closes). Placeholder. */
    public static SoundEvent end() { return SoundEvents.BEACON_DEACTIVATE; }
}

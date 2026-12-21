package net.smartgo.smartcraft.entity;

/** The cuy: every tunable value in one place. Times in ticks (20 = 1 s). */
public final class CuyBalance {
    private CuyBalance() {}
    /** One seed in this many tames a wild cuy. */
    public static final int TAME_CHANCE = 3;
    /** Health a seed gives back to a tame cuy. */
    public static final float SEED_HEAL = 2;
    /** Each tick, one chance in this many to do a cuy thing (popcorn, roll, zoomies, nibble); HAPPY: its owner is near. */
    public static final int ACTION_CHANCE = 500, ACTION_CHANCE_HAPPY = 160;
    /** Zoomies: running speed (times its walking speed). */
    public static final double ZOOMIES_SPEED = 2.1;
    /** Walking speed (vanilla rabbits: .3, chickens: .25). */
    public static final double MOVEMENT_SPEED = .28;
    /** Render size of the model (the hitbox is 0.4 x 0.4 to match). */
    public static final float MODEL_SCALE = .7F;
    // Overworld spawns (biomes, weight, group size): data/smartcraft/forge/biome_modifier/add_cuy.json.
}

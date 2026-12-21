package net.smartgo.smartcraft.entity;

/** Tame DavidSleepo: every tunable value in one place (distances in blocks). Drop chances: loot_tables/entities/smart_skeleton.json. */
public final class SmartSkeletonBalance {
    private SmartSkeletonBalance() {}
    /** Starts walking after the owner past this distance (past FIGHTING while he has a target) and stops within STOP. */
    public static final double FOLLOW_START = 6, FOLLOW_START_FIGHTING = 14, FOLLOW_STOP = 3;
    public static final double FOLLOW_SPEED = 1.25;
    /** A tame one's health: an iron golem's. */
    public static final double TAME_HEALTH = 100;
    /** Farther than this from his owner, he appears next to him. */
    public static final double TELEPORT_DISTANCE = 24;
    /** Hostile mobs this close to the owner are shot on sight. */
    public static final double GUARD_RANGE = 14;
    /** The M16: ticks to draw it, bullets per burst, ticks between them and between bursts, damage per bullet, range. */
    public static final int GUN_DRAW_TICKS = 14, GUN_BURST = 3, GUN_BURST_GAP = 3, GUN_BURST_COOLDOWN = 16;
    public static final float GUN_DAMAGE = 5;
    public static final double GUN_RANGE = 32;
    /** Ticks without a target before he slings it on his back again. */
    public static final int GUN_HOLSTER_AFTER = 80;
}

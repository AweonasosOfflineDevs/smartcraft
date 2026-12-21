package net.smartgo.smartcraft.ability;

/** Combat balance. Durations and casts are server ticks (20 = one second). */
public final class AbilityBalance {
    private AbilityBalance() {}
    public static final double RANGE = 25;
    public static final int COOLDOWN = 60 * 20, LABEL_DURATION = 40;
    public static final double POSITIVE_DURATION = 1.25, NEGATIVE_DURATION = .75, MAGIC_DAMAGE = .8, SPEED_BONUS = .1;
    /** Cinematic mage pose (1.45 s) played after confirming and before the cast actually charges. */
    public static final int CAST_POSE = 29;
    public static final int BAN_CAST = 30, ADMIN_CAST = 16, STRIP_CAST = 20, MUTE_CAST = 20, TIMEOUT_CAST = 24;
    public static final double BAN_PLAYER_HEALTH = .5, BAN_BOSS_HEALTH = .1;
    public static final float BAN_EXECUTION_DAMAGE = Float.MAX_VALUE / 16;
    public static final int ADMIN_DURATION = 400, ADMIN_REGENERATION = 100;
    public static final double ADMIN_ATTACK = .3, ADMIN_RESISTANCE = .25, ADMIN_SPEED = .2, ADMIN_ATTACK_SPEED = .2;
    public static final float ADMIN_ABSORPTION = 8;
    public static final double STRIP_RADIUS = 8, MUTE_RADIUS = 8, TIMEOUT_RADIUS = 6, BOSS_SLOW = .6;
    public static final double MUTE_BOSS_DAMAGE_REDUCTION = .4;
    /**
     * Self-administrator: CheemsFroger gives himself ADMINISTRATOR for SELF_ADMIN_DURATION (x1.25 from his hat = 64 s)
     * with only a golden apple's effects. While it lasts ADMIN is locked, the R cooldown drops to EMPOWERED_COOLDOWN,
     * BAN hits an area and takes EMPOWERED_BAN_PLAYER/BOSS_HEALTH of players and bosses (mobs are executed anyway),
     * TIMEOUT reaches further and lasts EMPOWERED_TIMEOUT_DURATION times as long, QUITAR PERMISOS reaches further and
     * withers (Wither STRIP_WITHER_AMPLIFIER+1 for its whole duration), MUTE makes mobs fight each other and lasts
     * EMPOWERED_MUTE_BOSS_DURATION times as long on bosses. When it ends the R cooldown is SELF_ADMIN_END_COOLDOWN.
     */
    public static final int EMPOWERED_COOLDOWN = 8 * 20, SELF_ADMIN_END_COOLDOWN = 90 * 20, SELF_ADMIN_DURATION = 1024,
            STRIP_WITHER_AMPLIFIER = 1;
    public static final double EMPOWERED_BAN_RADIUS = 6, EMPOWERED_TIMEOUT_RADIUS = 12, EMPOWERED_STRIP_RADIUS = 14,
            EMPOWERED_TIMEOUT_DURATION = 2, EMPOWERED_BAN_PLAYER_HEALTH = .75, EMPOWERED_BAN_BOSS_HEALTH = .25,
            EMPOWERED_MUTE_BOSS_DURATION = 2, MUTE_BRAWL_RANGE = 24;
    public static double radius(AdministrativePermission permission, boolean empowered) {
        if (!empowered) return permission.radius;
        return switch (permission) {
            case BAN -> EMPOWERED_BAN_RADIUS;
            case TIMEOUT -> EMPOWERED_TIMEOUT_RADIUS;
            case STRIP -> EMPOWERED_STRIP_RADIUS;
            default -> permission.radius;
        };
    }
    public enum TargetKind { PLAYER, MOB, BOSS }
    public static int duration(AdministrativePermission permission, TargetKind kind, boolean empowered) {
        int base = duration(permission, kind);
        if (!empowered) return base;
        if (permission == AdministrativePermission.TIMEOUT) return (int)Math.round(base * EMPOWERED_TIMEOUT_DURATION);
        if (permission == AdministrativePermission.MUTE && kind == TargetKind.BOSS) return (int)Math.round(base * EMPOWERED_MUTE_BOSS_DURATION);
        return base;
    }
    public static int duration(AdministrativePermission permission, TargetKind kind) {
        return switch (permission) {
            case ADMIN -> ADMIN_DURATION;
            case STRIP -> kind == TargetKind.MOB ? 240 : 160;
            case MUTE -> switch(kind) { case PLAYER -> 80; case MOB -> 160; case BOSS -> 120; };
            case TIMEOUT -> switch(kind) { case PLAYER -> 60; case MOB -> 120; case BOSS -> 100; };
            case BAN -> 0;
        };
    }
    public static double attackReduction(TargetKind kind) { return switch(kind) { case PLAYER -> .3; case MOB -> .5; case BOSS -> .2; }; }
    public static double defenseReduction(TargetKind kind) { return switch(kind) { case PLAYER -> .25; case MOB -> .4; case BOSS -> .15; }; }
}

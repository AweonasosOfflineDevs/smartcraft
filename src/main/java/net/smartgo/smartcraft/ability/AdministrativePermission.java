package net.smartgo.smartcraft.ability;

public enum AdministrativePermission {
    TIMEOUT(AbilityBalance.TIMEOUT_CAST, AbilityBalance.TIMEOUT_RADIUS, "TIMEOUT", 0x69DFFF),
    MUTE(AbilityBalance.MUTE_CAST, AbilityBalance.MUTE_RADIUS, "MUTED", 0xBE73FF),
    STRIP(AbilityBalance.STRIP_CAST, AbilityBalance.STRIP_RADIUS, "SIN PERMISOS", 0xFFA54C),
    ADMIN(AbilityBalance.ADMIN_CAST, 0, "ADMINISTRATOR", 0xF8D86C),
    BAN(AbilityBalance.BAN_CAST, 0, "BANNED", 0xFF5050);
    public final int castTicks;
    public final double radius;
    public final String label;
    public final int color;
    AdministrativePermission(int castTicks,double radius,String label,int color) {
        this.castTicks=castTicks; this.radius=radius; this.label=label; this.color=color;
    }
}

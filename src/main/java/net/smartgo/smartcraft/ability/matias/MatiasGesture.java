package net.smartgo.smartcraft.ability.matias;

/** What Matiasmanco's free arm (the other one holds the book) and body do as he uses an ability; everyone near sees it. */
public enum MatiasGesture {
    NONE, /** Hand thrown forward. */ SHOT, /** Hand raised, then slammed down. */ SLAM, /** Hand raised to the sky. */ RAISE,
    /** Hand to the chest. */ CHEST, /** Body leaning into the movement. */ LEAN;

    /** How long each one lasts, in ticks. */
    public static final int TICKS = 18;

    public static MatiasGesture of(String type) {
        return switch (type) {
            case MatiasAbilities.AREA, MatiasAbilities.CONTROL -> SLAM;
            case MatiasAbilities.SUMMON -> RAISE;
            case MatiasAbilities.BUFF, MatiasAbilities.DEFENSE, MatiasAbilities.HEAL -> CHEST;
            case MatiasAbilities.MOVE -> LEAN;
            default -> SHOT;
        };
    }
}

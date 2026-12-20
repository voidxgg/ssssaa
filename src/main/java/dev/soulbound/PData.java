package dev.soulbound;

/** Persistent per-player data. */
public final class PData {
    public static final int KEY_SHIFT_F = 1, KEY_SHIFT_RIGHT = 2, KEY_SHIFT_R = 3;

    public char letter = 0;       // 0 = no power
    public boolean bound = false; // blade forged (unlocks the ultimate)
    public boolean nocd = false;  // admin: no cooldowns
    public String name = "";
    public int keyNormal = KEY_SHIFT_RIGHT;
    public int keyUltimate = KEY_SHIFT_F;
    /** Players this player trusts: this player's abilities never affect them (/sb trust, /sb untrust). */
    public final java.util.Set<java.util.UUID> trusted = new java.util.LinkedHashSet<>();

    public static String keyName(int k) {
        return switch (k) {
            case KEY_SHIFT_F -> "Shift + F";
            case KEY_SHIFT_RIGHT -> "Shift + Right-Click";
            case KEY_SHIFT_R -> "Shift + R";
            default -> "?";
        };
    }
}

package dev.soulbound;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

/**
 * Burst ledger for ultimate users. A melee swing starts a new "burst"; every bonus hit, volley or minion strike that
 * follows within {@link #BURST_TICKS} is added to the same burst, and the whole burst may never deal more than the
 * configured cap ({@code balance.ultimate-hit-cap}) to a well-armoured player. Two bursts therefore always stay under
 * 20 HP, so nobody in full iron-or-better armour can be two-hit killed by an ultimate. It only ever limits damage the
 * ultimate adds on top of normal combat to heavily armoured players; it never touches lighter targets or mobs.
 */
public final class Guard {
    /** Armour points (full iron = 15, full diamond / netherite = 20). */
    public static final double GUARDED_ARMOR = 15.0;
    public static final int BURST_TICKS = 20;

    private static final class Burst { int start; double spent; }

    private final Map<UUID, Map<UUID, Burst>> ledger = new HashMap<>();
    private final IntSupplier ticks;
    private final DoubleSupplier cap;

    public Guard(IntSupplier ticks, DoubleSupplier cap) { this.ticks = ticks; this.cap = cap; }

    public double cap() { return cap.getAsDouble(); }
    public boolean enabled() { return cap() > 0; }
    public static boolean guarded(double armorPoints) { return armorPoints >= GUARDED_ARMOR; }

    private Burst burst(UUID owner, UUID victim, boolean fresh) {
        int now = ticks.getAsInt();
        Map<UUID, Burst> m = ledger.computeIfAbsent(owner, k -> new HashMap<>());
        Burst b = m.get(victim);
        if (b == null) { b = new Burst(); b.start = now; m.put(victim, b); }
        else if (fresh || now - b.start > BURST_TICKS) { b.start = now; b.spent = 0; }
        if (m.size() > 32) m.values().removeIf(x -> now - x.start > 200);
        if (ledger.size() > 64) ledger.values().removeIf(x -> x.isEmpty());
        return b;
    }

    /** A new melee swing: starts a fresh burst. */
    public void swing(UUID owner, UUID victim) { burst(owner, victim, true); }

    /** Final damage the owner may still deal to this victim in the current burst. */
    public double room(UUID owner, UUID victim) { return Math.max(0.0, cap() - burst(owner, victim, false).spent); }

    public void spend(UUID owner, UUID victim, double amount) { if (amount > 0) burst(owner, victim, false).spent += amount; }

    /** Armour-piercing drain: returns how much of {@code hp} is allowed and books it into the burst. */
    public double clampDrain(UUID owner, UUID victim, double armorPoints, double hp) {
        if (!enabled() || !guarded(armorPoints)) return hp;
        double use = Math.min(hp, room(owner, victim));
        spend(owner, victim, use);
        return use;
    }

    public void forget(UUID id) {
        ledger.remove(id);
        for (Map<UUID, Burst> m : ledger.values()) m.remove(id);
    }

    public void clear() { ledger.clear(); }
}

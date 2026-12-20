package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Cooldown handling + casting of ability 1 (normal) and 2 (ultimate). */
public final class Abilities {
    private final Soulbound pl;
    private final Map<UUID, long[]> cd = new HashMap<>();
    private final Map<UUID, Long> debounce = new HashMap<>();
    private final Map<UUID, Long> lastNormal = new HashMap<>();

    /** true for 4 seconds after a normal ability was used (the HUD frame turns green meanwhile). */
    public boolean normalActive(UUID id) {
        Long t = lastNormal.get(id);
        return t != null && System.currentTimeMillis() - t < 4000;
    }

    public Abilities(Soulbound pl) { this.pl = pl; }

    /** milliseconds remaining for slot 1 or 2 */
    public long remaining(UUID id, int slot) {
        long[] a = cd.get(id);
        if (a == null) return 0;
        return Math.max(0, a[slot - 1] - System.currentTimeMillis());
    }

    public void clear(UUID id) { cd.remove(id); }

    /** Give the cooldown of slot 1 / 2 back (an ability that was cancelled before it did anything). */
    public void refund(UUID id, int slot) {
        long[] a = cd.get(id);
        if (a != null) a[slot - 1] = 0;
    }

    public boolean cast(Player p, int slot) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = debounce.get(id);
        if (last != null && now - last < 250) return false;
        debounce.put(id, now);

        if (pl.status.has(id, "silence")) { pl.err(p, "You are silenced - the Seal of Silence blocks your abilities!"); return false; }
        PData d = pl.data(p);
        if (d.letter == 0 || pl.roll.isRolling(id)) return false;
        Power pw = Powers.get(d.letter);
        if (pw == null) return false;

        if (slot == 2 && !d.bound) {
            pl.err(p, "Ability II is locked — forge your blade (/powers forge).");
            return false;
        }
        if (slot == 2 && pl.ults.isActive(id)) { pl.err(p, "Your ultimate is already active!"); return false; }
        if (slot == 2 && pl.paragon.choosing(id)) return false;

        long rem = remaining(id, slot);
        if (!d.nocd && rem > 0) {
            pl.err(p, "Your ability is on cooldown! (" + (rem / 1000 + 1) + "s)");
            return false;
        }

        Ctx c = new Ctx(pl, p, pw);
        if (!d.nocd) {
            double global = pl.getConfig().getDouble(slot == 1 ? "cooldown-multiplier" : "ultimate-cooldown-multiplier", 1.0);
            long base = (slot == 1 ? pw.cd1 : pw.cd2) * 1000L;
            long ms = (long) (base * global);
            long[] a = cd.computeIfAbsent(id, k -> new long[2]);
            a[slot - 1] = now + ms;
        }
        try {
            if (slot == 1) {
                pw.a1.cast(c);
                if (c.failed) {
                    long[] arr = cd.get(id);
                    if (arr != null) arr[0] = 0;
                } else {
                    lastNormal.put(id, System.currentTimeMillis());
                    pl.sfx(p.getLocation(), "ability", "minecraft:entity.player.attack.sweep", 1f, 0.8f);
                }
            } else if (pw.letter == 'P') {
                pl.paragon.chooseThenBegin(c);      // The Paragon: the ultimate starts once a Forge option has been picked
            } else {
                pl.ults.begin(c);
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Ability error (" + pw.name + " slot " + slot + "): " + t);
            t.printStackTrace();
        }
        return true;
    }
}

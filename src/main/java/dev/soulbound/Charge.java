package dev.soulbound;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

/**
 * "Hold right-click" charge bar (the cyan XP-bar strip of the Oblivion ultimate), shared by every ultimate that
 * charges: call use() from the ult's onUse (it fires for every right-click packet while the button is held) and
 * step(i) once per tick.
 */
final class Charge {
    static final int IDLE = 0, HOLD = 1, FULL = 2, RELEASED = 3;

    private final Ctx c;
    final int full;
    int charge = 0;
    private int lastUse = -100;
    private int tick = 0;
    private boolean shown = false;

    Charge(Ctx c, int fullTicks) {
        this.c = c;
        this.full = Math.max(4, fullTicks);
    }

    void use() { lastUse = tick; }

    boolean holding() { return tick - lastUse <= 7; }

    double pct() { return Math.min(1.0, charge / (double) full); }

    /** IDLE nothing / HOLD charging / FULL bar full and still held / RELEASED the button was let go while full. */
    int step(int i) {
        tick = i;
        if (holding()) {
            boolean wasFull = charge >= full;
            charge = Math.min(full, charge + 1);
            c.selfStatus("xpcharge", 6, 1);
            int st = Math.min(25, charge * 25 / full);
            c.p.sendActionBar(Component.text(String.valueOf((char) (0xE500 + st)) + "\uE5FF").font(Key.key("soulbound", "xp")));
            shown = true;
            if (charge >= full) {
                if (!wasFull) c.sfx(c.loc(), "minecraft:block.note_block.chime", 1.2f, 1.8f);
                return FULL;
            }
            return HOLD;
        }
        if (charge > 0 || shown) {
            boolean was = charge >= full;
            charge = 0;
            c.pl.status.remove(c.id(), "xpcharge");
            if (shown) { c.p.sendActionBar(Component.empty()); shown = false; }
            return was ? RELEASED : IDLE;
        }
        return IDLE;
    }

    void reset() {
        charge = 0;
        c.pl.status.remove(c.id(), "xpcharge");
        if (shown) { c.p.sendActionBar(Component.empty()); shown = false; }
    }
}

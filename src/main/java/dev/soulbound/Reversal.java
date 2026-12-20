package dev.soulbound;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * THE REVERSAL (R) - silver / white / pale blue.
 *
 * <p>Normal - RIPOSTE: a 1.5 s counter stance. The next valid direct melee hit from a non-trusted enemy is negated
 * completely and answered with 5 HP of damage plus moderate knockback. One counter per activation.
 *
 * <p>Ultimate - RECKONING: for the whole ultimate, 40% of the combat damage you actually take (after armour and
 * every other reduction) from non-trusted enemies is stored, up to 8 HP. Right-click with the forged blade while
 * aiming at an enemy within 24 blocks (line of sight) to release it all as one attack. The bar is shown with the
 * existing XP-bar charge visuals; real experience is never touched.
 */
public final class Reversal implements Listener {
    static final double STORE_RATE = 0.40, STORE_MAX = 8.0, COUNTER_DAMAGE = 5.0, RANGE = 24.0;
    private static final int SILVER = 0xE4ECF5, PALE = 0xB3E5FC;

    private final Soulbound pl;
    private final Random rnd = new Random();
    private final Map<UUID, Stance> stances = new HashMap<>();
    private final Map<UUID, Reck> recks = new HashMap<>();

    public Reversal(Soulbound pl) { this.pl = pl; }

    // ===================================================================================== state
    private static final class Stance {
        final Ctx c;
        final int until;                       // game tick the stance ends
        List<BlockDisplay> floor, ringA, ringB;
        Stance(Ctx c, int until) { this.c = c; this.until = until; }
        void clearRings() {
            V.removeRing(floor);
            V.removeRing(ringA);
            V.removeRing(ringB);
        }
    }

    private static final class Reck {
        final Ctx c;
        double stored = 0;
        int lastTry = -100;
        boolean shown = false;
        Reck(Ctx c) { this.c = c; }
    }

    private void clearStance(UUID id) {
        Stance st = stances.remove(id);
        if (st != null) st.clearRings();
    }

    /** Player left: drop everything of theirs. */
    public void forget(UUID id) {
        clearStance(id);
        recks.remove(id);
    }

    public void shutdown() {
        for (Stance st : stances.values()) st.clearRings();
        stances.clear();
        recks.clear();
    }

    // ===================================================================================== RIPOSTE (normal)
    public void riposte(Ctx c) {
        final UUID id = c.id();
        clearStance(id);                                  // a new stance replaces an old one; a running Reckoning is untouched
        final int ticks = c.tk(1.5);
        final Stance st = new Stance(c, Bukkit.getCurrentTick() + ticks);
        stances.put(id, st);

        Location g = c.loc();
        g.setY(Ctx.groundY(g) + 0.1);
        c.sfx(g, "minecraft:item.shield.block", 1.4f, 1.5f);
        c.sfx(g, "minecraft:block.amethyst_block.chime", 1.2f, 1.9f);
        V.sigil(c, g, 2.5, ticks + 4, SILVER);                                        // silver circular rune under your feet
        st.floor = V.ringStatic(c, g, new Vector(0, 1, 0), 2.0, 1, 0.1f, Material.WHITE_CONCRETE, ticks + 8);
        st.ringA = V.ringStatic(c, c.loc().add(0, 1, 0), new Vector(1, 0, 0), 1.5, 1, 0.1f, Material.WHITE_CONCRETE, ticks + 8);
        st.ringB = V.ringStatic(c, c.loc().add(0, 1, 0), new Vector(0, 0, 1), 1.8, 1, 0.1f, Material.WHITE_CONCRETE, ticks + 8);

        final BukkitTask[] task = {null};
        task[0] = c.repeat(2, ticks / 2 + 2, i -> {
            if (stances.get(id) != st) { task[0].cancel(); return; }                   // the counter already happened
            if (Bukkit.getCurrentTick() > st.until) {
                stances.remove(id, st);
                st.clearRings();
                task[0].cancel();
                return;
            }
            Location me = c.loc();
            Location gr = me.clone();
            gr.setY(Ctx.groundY(gr) + 0.1);
            Location mid = me.clone().add(0, 1, 0);
            double a = i * 0.45;
            V.placeRing(st.floor, gr, new Vector(0, 1, 0), 2.0, 0.1f);
            V.placeRing(st.ringA, mid, new Vector(Math.cos(a), 0.8, Math.sin(a)), 1.5, 0.1f);          // rotating reflective rings
            V.placeRing(st.ringB, mid, new Vector(-Math.sin(a * 1.2), 0.6, Math.cos(a * 1.2)), 1.8, 0.1f);
            shimmer(me, i);
        });
    }

    /** A brief shield shimmer: bright specks flicker on an invisible sphere around the player. */
    private void shimmer(Location me, int i) {
        for (int k = 0; k < 7; k++) {
            double th = rnd.nextDouble() * Math.PI * 2, ph = Math.acos(rnd.nextDouble() * 2 - 1);
            Location p = me.clone().add(Math.sin(ph) * Math.cos(th) * 1.15, 1 + Math.cos(ph) * 1.0, Math.sin(ph) * Math.sin(th) * 1.15);
            me.getWorld().spawnParticle(k % 2 == 0 ? Particle.END_ROD : Particle.ELECTRIC_SPARK, p, 1, 0, 0, 0, 0);
        }
        if (i % 2 == 0) Fx.dust(me.clone().add(0, 1, 0), Color.fromRGB(PALE), 1.4f, 4, 0.9);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRiposte(EntityDamageByEntityEvent e) {
        if (stances.isEmpty() || !(e.getEntity() instanceof Player v)) return;
        Stance st = stances.get(v.getUniqueId());
        if (st == null) return;
        if (Bukkit.getCurrentTick() > st.until) { stances.remove(v.getUniqueId(), st); st.clearRings(); return; }
        if (pl.abilityDmg) return;                                                // plugin ability damage never triggers it
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;  // direct melee only (no sweeps, nothing environmental)
        if (!(e.getDamager() instanceof LivingEntity att)) return;                // projectiles are not living entities
        if (att.equals(v) || !st.c.isFoe(att)) return;                            // trusted players, own minions, pets ... never
        e.setCancelled(true);                                                     // the hit is negated completely
        stances.remove(v.getUniqueId(), st);                                      // one counter per activation
        counter(st, att);
    }

    private void counter(Stance st, LivingEntity att) {
        Ctx c = st.c;
        Player me = c.p;
        st.clearRings();
        Location at = att.getLocation();
        Location chest = at.clone().add(0, att.getHeight() * 0.55, 0);
        Vector dir = Fx.away(me.getLocation(), at);

        V.crescent(c, chest, dir, 2.8, 35, 0xFFFFFF, 0xB0BEC5, 5);                   // fast silver-white counter-slash
        V.crescent(c, chest, dir, 2.4, -35, 0xE3F2FD, 0x90A4AE, 6);
        V.ringRgb(c, at, 0.6, 4.4, 8, 0xFFFFFF);                                    // mirrored impact: expands from the attacker ...
        V.ringRgb(c, me.getLocation(), 4.4, 0.6, 8, PALE);                          // ... and collapses onto you
        Mark.icon(c, att, Fx.ICON_REVERSAL, 30, 1.4f);                              // Reversal icon above the attacker
        Fx.p(chest, Particle.END_ROD, 30, 0.5, 0.15);
        Fx.p(chest, Particle.ELECTRIC_SPARK, 20, 0.5, 0.2);
        c.sfx(chest, "minecraft:item.shield.block", 1.6f, 1.1f);
        c.sfx(chest, "minecraft:block.chain.break", 1.4f, 1.6f);
        c.sfx(chest, "minecraft:item.trident.hit", 1.2f, 1.5f);

        c.hurt(att, c.dmg(COUNTER_DAMAGE));
        c.push(att, dir.clone().multiply(0.9).setY(0.35));                           // moderate knockback
    }

    // ===================================================================================== RECKONING (ultimate)
    public void reckoning(Ctx c) {
        final UUID id = c.id();
        final Reck r = new Reck(c);
        recks.put(id, r);
        c.onEnd(() -> {
            recks.remove(id, r);
            if (r.shown && c.p.isOnline()) c.p.sendActionBar(Component.empty());
        });
        c.ult.onUse = () -> release(r);

        Location g = c.loc();
        g.setY(Ctx.groundY(g) + 0.1);
        c.sfx(g, "minecraft:block.beacon.activate", 2f, 1.6f);
        c.sfx(g, "minecraft:item.shield.block", 1.6f, 1.3f);
        c.sfx(g, "minecraft:block.amethyst_block.resonate", 2f, 1.5f);
        V.sigil(c, g, 5.4, 100, SILVER);                                            // large silver rune beneath you
        V.shock(c, g, c.r(14), 14, Material.WHITE_CONCRETE, 0.4f);
        V.ringRgb(c, g, 7.7, 1.0, 16, PALE);                                        // mirrored: a ring collapsing inwards
        Location mid = c.loc().add(0, 1, 0);
        Vector f = c.flat();
        V.crescent(c, mid, f, 3.0, 20, 0xFFFFFF, 0xB0BEC5, 9);                      // mirrored pair of slashes
        V.crescent(c, mid, f.clone().multiply(-1), 3.0, 20, 0xFFFFFF, 0xB0BEC5, 9);

        final List<BlockDisplay> floor = V.ringStatic(c, g, new Vector(0, 1, 0), 4.25, 1, 0.1f, Material.WHITE_CONCRETE, 0);

        c.during(2, i -> {
            Location me = c.loc();
            Location gr = me.clone();
            gr.setY(Ctx.groundY(gr) + 0.1);
            Location m = me.clone().add(0, 1, 0);
            V.placeRing(floor, gr, new Vector(0, 1, 0), 4.25 + Math.sin(i * 0.08) * 0.1, 0.1f);
            if (i % 50 == 0 && i > 0) V.sigil(c, gr, 5.4, 100, SILVER);                                  // the rune keeps following you
            if (i % 4 == 0) Fx.dust(m, Color.fromRGB(i % 8 == 0 ? SILVER : PALE), 1.5f, 4, 1.6);

            tickBar(r, m, i);
        });
    }

    /** Energy meter: the XP-bar strip of the charge visuals (action bar font glyphs) - real experience is never changed. */
    private void tickBar(Reck r, Location m, int i) {
        Ctx c = r.c;
        if (r.stored > 0.01) {
            int st = Math.max(1, Math.min(25, (int) Math.round(r.stored / STORE_MAX * 25)));
            c.selfStatus("xpcharge", 6, 1);                                           // keeps the READY icons off the action bar meanwhile
            c.p.sendActionBar(Component.text(String.valueOf((char) (0xE500 + st)) + "\uE5FF").font(Key.key("soulbound", "xp")));
            r.shown = true;
            if (i % 3 == 0) {                                                         // energy keeps streaming into you
                int n = 1 + (int) (r.stored / 2);
                for (int k = 0; k < n; k++) {
                    double ang = rnd.nextDouble() * Math.PI * 2, h = rnd.nextDouble() * 1.6;
                    Vector out = new Vector(Math.cos(ang) * 2.2, h - 0.6, Math.sin(ang) * 2.2);
                    m.getWorld().spawnParticle(Particle.END_ROD, m.clone().add(out), 0, -out.getX() * 0.18, -out.getY() * 0.18, -out.getZ() * 0.18, 1.0);
                }
            }
        } else if (r.shown) {
            c.pl.status.remove(c.id(), "xpcharge");
            c.p.sendActionBar(Component.empty());
            r.shown = false;
        }
    }

    private static LivingEntity attackerOf(Entity dmg) {
        if (dmg instanceof LivingEntity le) return le;
        if (dmg instanceof Projectile pr && pr.getShooter() instanceof LivingEntity sh) return sh;
        return null;
    }

    /** Store 40% of the damage that really landed (after armour, absorption and every reduction), cap 8 HP. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStore(EntityDamageByEntityEvent e) {
        if (recks.isEmpty() || !(e.getEntity() instanceof Player v)) return;
        Reck r = recks.get(v.getUniqueId());
        if (r == null || r.c.ult == null || r.c.ult.ended) return;
        if (pl.abilityDmg) return;                                                // plugin-generated ability damage is excluded
        LivingEntity att = attackerOf(e.getDamager());
        if (att == null || att.equals(v) || !r.c.isFoe(att)) return;             // self-damage, trusted players, own minions: excluded
        double dmg = e.getFinalDamage();
        if (dmg <= 0.0) return;
        boolean was = r.stored >= STORE_MAX;
        r.stored = Math.min(STORE_MAX, r.stored + dmg * STORE_RATE);
        Mark.path(r.c, att.getLocation().add(0, att.getHeight() * 0.6, 0), v, SILVER, PALE, 6);   // the damage flows into you as light
        if (!was && r.stored >= STORE_MAX) v.playSound(v.getLocation(), "minecraft:block.note_block.chime", 1.2f, 1.9f);
    }

    /** Right-click with the forged blade: all stored energy leaves as one attack at the enemy under the crosshair. */
    private void release(Reck r) {
        Ctx c = r.c;
        Player p = c.p;
        int now = Bukkit.getCurrentTick();
        if (now - r.lastTry < 8) return;                                          // one try per click
        r.lastTry = now;
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!"blade".equals(pl.items.type(held))) { pl.err(p, "You need to hold your SoulBound blade!"); return; }
        if (r.stored < 0.05) { pl.err(p, "No stored energy to release yet!"); return; }
        LivingEntity t = c.aim(RANGE);                                            // enemy only, within 24 blocks, with line of sight
        if (t == null) { pl.err(p, "No valid target found! Aim at an enemy within 24 blocks."); return; }   // energy is kept

        double hp = Math.min(STORE_MAX, r.stored);
        r.stored = 0;                                                             // the meter resets only now, on a real release
        Location tl = t.getLocation();
        Vector dir = Fx.away(p.getLocation(), tl);
        Mark.apply(c, t, Fx.ICON_REVERSAL, 50, 0xDCEBFF);                          // curved silver-white trail + Reversal icon over the target
        V.crescent(c, p.getEyeLocation().add(c.dir().multiply(1.2)), dir, 2.6, 25, 0xFFFFFF, 0xB0BEC5, 6);
        V.ringRgb(c, tl, 0.6, 5.0, 9, 0xFFFFFF);                                  // mirrored impact shockwave
        V.ringRgb(c, tl, 5.0, 0.6, 9, PALE);
        c.sfx(p.getLocation(), "minecraft:item.trident.return", 1.3f, 1.6f);
        c.sfx(tl, "minecraft:item.shield.break", 1.4f, 1.5f);
        c.sfx(tl, "minecraft:block.anvil.land", 1.0f, 1.7f);
        c.sfx(tl, "minecraft:block.chain.break", 1.4f, 1.4f);
        Fx.p(tl.clone().add(0, t.getHeight() * 0.6, 0), Particle.END_ROD, 40, 0.5, 0.2);

        c.hurt(t, c.dmg(hp));                                                     // stored energy, with the usual balance multiplier
        c.push(t, dir.clone().multiply(0.7).setY(0.3));
    }
}

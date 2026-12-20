package dev.soulbound;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Power G - The Gravity.
 * Normal  : "Singularity"  - a black hole is fired along your crosshair; everything it touches is flung up and smashed down.
 * Ultimate: "Event Horizon" - a dark-purple domain, blocks float up out of the ground, foes inside cannot jump, and
 *           HOLD right-click (cyan charge bar, like Oblivion) + RELEASE on a foe launches and smashes that foe.
 */
final class Gravity {
    private Gravity() {}

    static final int PURPLE = 0x8E24AA;
    private static final int DEEP = 0x2A1B3D;
    private static final Random R = new Random();

    /** the domain floor (client side only) */
    private static final Material[] FLOOR = {
            Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.BLACKSTONE, Material.BLACK_CONCRETE,
            Material.POLISHED_BLACKSTONE, Material.OBSIDIAN, Material.PURPLE_CONCRETE, Material.CRYING_OBSIDIAN};
    /** blocks that tear loose and float upward */
    private static final Material[] ROCKS = {
            Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.BLACKSTONE, Material.BLACK_CONCRETE,
            Material.PURPLE_CONCRETE, Material.OBSIDIAN, Material.AMETHYST_BLOCK, Material.POLISHED_BLACKSTONE};
    private static final Material[] CHUNKS = {Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.BLACKSTONE};

    /** everything that is being launched / smashed right now (nothing is launched twice at once) */
    private static final Set<UUID> BUSY = new HashSet<>();
    /** original jump strength of everything whose jumping is locked inside a domain */
    private static final Map<UUID, Double> JUMP = new HashMap<>();

    // ====================================================================== launch + smash
    /**
     * Fling {@code t} high into the air and then drive them back into the ground.
     * {@code dmg} is dealt on impact (natural fall damage is cancelled so the number is predictable);
     * {@code aoeR} / {@code aoeDmg} hurt and shove other foes around the impact point (0 = none).
     */
    static void launchSmash(final Ctx c, final LivingEntity t, double up, final double dmg, final double aoeR, final double aoeDmg) {
        if (t == null || !t.isValid() || t.isDead()) return;
        final UUID id = t.getUniqueId();
        if (!BUSY.add(id)) return;
        final Location l0 = t.getLocation();
        c.sfx(l0, "minecraft:entity.wither.shoot", 1.2f, 0.5f);
        c.sfx(l0, "minecraft:entity.evoker.cast_spell", 1.2f, 0.6f);
        Fx.p(l0.clone().add(0, 0.3, 0), Particle.PORTAL, 40, 0.5, 0.6);
        Fx.p(l0.clone().add(0, 0.3, 0), Particle.SQUID_INK, 10, 0.4, 0.1);
        V.ringRgb(c, l0, 0.4, 2.8, 6, PURPLE);
        t.setFallDistance(0f);
        c.push(t, new Vector(0, up, 0));

        new BukkitRunnable() {
            int tick = 0, slam = 0;
            boolean slamming = false;
            double prevY = l0.getY();

            @Override public void run() {
                tick++;
                if (!t.isValid() || t.isDead() || (t instanceof Player pp && !pp.isOnline())) { stop(); return; }
                t.setFallDistance(0f);
                Location at = t.getLocation();
                double y = at.getY();
                if (!slamming) {
                    Fx.p(at.clone().add(0, 1, 0), Particle.PORTAL, 8, 0.3, 0.3);
                    if (tick % 2 == 0) V.dot(at.clone().add(0, 1, 0), PURPLE, 1.6f);
                    // top of the arc (or a ceiling): the height stopped growing
                    boolean apex = tick >= 8 && y <= prevY + 0.01;
                    if (apex || tick >= 34) {
                        slamming = true;
                        c.sfx(at, "minecraft:entity.warden.sonic_charge", 1.2f, 1.4f);
                        V.ringRgb(c, at, 0.3, 2.6, 5, PURPLE);
                        Fx.p(at.clone().add(0, 1, 0), Particle.END_ROD, 20, 0.5, 0.15);
                    }
                } else {
                    slam++;
                    t.setVelocity(new Vector(0, -2.4, 0));
                    Fx.p(at.clone().add(0, 1, 0), Particle.SQUID_INK, 4, 0.25, 0.02);
                    V.dot(at.clone().add(0, 1, 0), 0xE1BEE7, 1.4f);
                    boolean grounded = t.isOnGround() || !at.clone().subtract(0, 0.3, 0).getBlock().isPassable();
                    if ((grounded && slam >= 2) || slam > 45) {
                        smash(at);
                        stop();
                        return;
                    }
                }
                prevY = y;
            }

            void smash(Location at) {
                Location g = at.clone();
                c.sfx(g, "minecraft:entity.generic.explode", 1.6f, 0.5f);
                c.sfx(g, "minecraft:block.anvil.land", 1.4f, 0.5f);
                V.impact(c, g, 5.5, Material.PURPLE_CONCRETE, CHUNKS);
                V.crack(c, g, 4.5, 6, 50);
                Fx.p(g.clone().add(0, 0.5, 0), Particle.PORTAL, 60, 1.0, 0.8);
                c.hurt(t, dmg);
                c.eff(t, PotionEffectType.SLOWNESS, 30, 3);
                if (aoeR > 0) {
                    for (LivingEntity e : c.foes(g, aoeR)) {
                        if (e.equals(t)) continue;
                        c.hurt(e, aoeDmg);
                        c.push(e, Fx.away(g, e.getLocation()).multiply(0.9).setY(0.5));
                    }
                }
            }

            void stop() {
                cancel();
                BUSY.remove(id);
            }
        }.runTaskTimer(c.pl, 1L, 1L);
    }

    // ====================================================================== jump lock (domain)
    /** true if this call locked the entity's jumping (it has to be given back with {@link #unlockJump}) */
    static boolean lockJump(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attribute.JUMP_STRENGTH);
        if (a == null) return false;
        UUID id = e.getUniqueId();
        if (JUMP.containsKey(id)) return false;
        JUMP.put(id, a.getBaseValue());
        a.setBaseValue(0.0);
        return true;
    }

    static void unlockJump(UUID id) {
        Double orig = JUMP.remove(id);
        if (orig == null) return;
        Entity e = Bukkit.getEntity(id);
        if (e instanceof LivingEntity le) {
            AttributeInstance a = le.getAttribute(Attribute.JUMP_STRENGTH);
            if (a != null) a.setBaseValue(orig);
        }
    }

    /** Safety net (called on join): a crash in the middle of a domain must never leave someone unable to jump. */
    static void fixJump(Player p) {
        if (JUMP.containsKey(p.getUniqueId())) return;
        AttributeInstance a = p.getAttribute(Attribute.JUMP_STRENGTH);
        if (a != null && a.getBaseValue() <= 0.0) a.setBaseValue(a.getDefaultValue());
    }

    // ====================================================================== normal: Singularity
    static void singularity(final Ctx c) {
        final Vector dir = c.dir();
        final Location start = c.eye().add(dir.clone().multiply(1.5)).add(0, -0.3, 0);
        final double speed = 1.1;
        final int maxT = (int) Math.max(14, Math.round(c.r(36) / speed));
        c.sfx(start, "minecraft:block.portal.trigger", 1.2f, 0.5f);
        c.sfx(start, "minecraft:entity.wither.shoot", 1.4f, 0.6f);
        final TextDisplay core = c.keep(Fx.icon(start, Fx.DISC_GRAVITY, 2.6f, 6f), maxT + 30);
        V.smooth(core, 1, 1);
        final Set<UUID> hit = new HashSet<>();

        new BukkitRunnable() {
            int i = 0;
            Location pos = start.clone();

            @Override public void run() {
                i++;
                Location next = pos.clone().add(dir.clone().multiply(speed));
                boolean blocked = !next.getBlock().isPassable();
                if (blocked || i > maxT || !c.p.isOnline()) { finish(blocked ? pos : next); return; }
                pos = next;
                Fx.mv(core, pos);
                double a = i * 0.45;
                // two spinning void rings (particles, so nothing is left behind when the black hole ends)
                Fx.disc(pos, new Vector(Math.cos(a), Math.sin(a), 0.2), 2.3, 26, Color.fromRGB(0x8E, 0x24, 0xAA), 1.4f);
                Fx.disc(pos, new Vector(0.2, Math.cos(a * 1.2), Math.sin(a * 1.2)), 1.7, 20, Color.fromRGB(0xE0, 0x40, 0xFB), 1.1f);
                Fx.p(pos, Particle.PORTAL, 25, 1.4, 0.5);
                Fx.p(pos, Particle.SQUID_INK, 3, 0.5, 0.04);
                if (i % 3 == 0) Fx.pixels(c.pl, pos, 4, Material.BLACK_CONCRETE, 0.22f);
                for (LivingEntity e : c.foes(pos, 2.4)) {
                    if (!hit.add(e.getUniqueId())) continue;
                    launchSmash(c, e, 1.5, c.dmg(9), 0, 0);
                }
            }

            void finish(Location at) {
                cancel();
                Fx.rm(core);
                Fx.pixels(c.pl, at, 20, Material.BLACK_CONCRETE, 0.3f);
                Fx.p(at, Particle.PORTAL, 80, 1.5, 1.0);
                V.shock(c, at, 6, 8, Material.PURPLE_CONCRETE, 0.3f);
                c.sfx(at, "minecraft:entity.generic.explode", 1f, 0.5f);
            }
        }.runTaskTimer(c.pl, 1L, 1L);
    }

    // ====================================================================== ultimate: Event Horizon
    private static final class Rock {
        BlockDisplay d;
        double x, z, gy, h, vel, maxH, spin, yaw;
        float size;
    }

    private static void resetRock(Rock r, Location center, double radius, boolean first) {
        double ang = R.nextDouble() * Math.PI * 2;
        double rad = 2 + Math.sqrt(R.nextDouble()) * (radius - 3);
        r.x = center.getX() + Math.cos(ang) * rad;
        r.z = center.getZ() + Math.sin(ang) * rad;
        r.gy = Ctx.groundY(new Location(center.getWorld(), r.x, center.getY(), r.z));
        r.vel = 0.04 + R.nextDouble() * 0.09;
        r.maxH = 8 + R.nextDouble() * 12;
        // first spawn: staggered, so the blocks tear loose one after another over the first seconds
        r.h = first ? -R.nextDouble() * 6.0 : 0;
        r.size = (float) (0.7 + R.nextDouble() * 1.5);
        r.spin = (R.nextDouble() - 0.5) * 0.12;
        r.yaw = R.nextDouble() * Math.PI * 2;
    }

    static void eventHorizon(final Ctx c) {
        final Location center = c.loc();
        final World w = center.getWorld();
        final double radius = c.r(24);
        final int tot = c.ult.total;

        // you: quick and sturdy (no slow falling / feather falling)
        c.self(PotionEffectType.SPEED, tot, 1);
        c.self(PotionEffectType.RESISTANCE, tot, 0);
        c.selfStatus("dmgout", tot, 1.1);
        c.sfx(center, "minecraft:entity.wither.spawn", 1.5f, 0.5f);
        c.sfx(center, "minecraft:block.end_portal.spawn", 1.2f, 0.6f);
        V.shock(c, center, radius, 16, Material.PURPLE_CONCRETE, 0.45f);

        // a black hole hangs high above the domain, ringed by two slowly turning void rings
        final Location top = center.clone().add(0, 20, 0);
        final TextDisplay core = c.keep(Fx.icon(top, Fx.DISC_GRAVITY, 4.6f, 8f), 0);
        V.smooth(core, 4, 4);
        final List<BlockDisplay> g1 = V.ringStatic(c, top, new Vector(1, 0, 0), 5.6, 20, 0.25f, Material.PURPLE_CONCRETE, 0);
        final List<BlockDisplay> g2 = V.ringStatic(c, top, new Vector(0, 0, 1), 5.6, 20, 0.25f, Material.MAGENTA_CONCRETE, 0);
        PowersAM.smoothAll(g1, 4);
        PowersAM.smoothAll(g2, 4);
        // the edge of the domain
        V.ringStatic(c, center.clone().add(0, 0.1, 0), PowersAM.UP, radius, 56, 0.3f, Material.PURPLE_CONCRETE, 0);
        V.ringStatic(c, center.clone().add(0, 0.1, 0), PowersAM.UP, radius * 0.97, 56, 0.12f, Material.MAGENTA_CONCRETE, 0);
        // the ground inside turns dark purple (client side only, restored when the ultimate ends)
        PowersAM.fakeFloor(c, center, radius, FLOOR);

        // blocks tear loose and float upward
        final int n = 64;
        final List<Rock> rocks = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            Rock r = new Rock();
            resetRock(r, center, radius, true);
            Location sp = new Location(w, r.x, r.gy + 0.5, r.z);
            r.d = c.keep(Fx.block(sp, ROCKS[R.nextInt(ROCKS.length)], 0.1f, 0.1f, 0.1f), 0);
            V.smooth(r.d, 2, 2);
            rocks.add(r);
        }
        c.during(2, i -> {
            for (Rock r : rocks) {
                if (r.d == null || !r.d.isValid()) continue;
                r.h += r.vel * 2;
                if (r.h > r.maxH) resetRock(r, center, radius, false);
                double grow = Math.min(1.0, r.h / 2.0);
                double fade = Math.min(1.0, (r.maxH - r.h) / 3.0);
                float s = (float) (r.size * Math.max(0.05, Math.min(grow, fade)));
                r.yaw += r.spin * 2;
                Fx.mv(r.d, new Location(w, r.x, r.gy + 0.5 + Math.max(0, r.h), r.z));
                Fx.setYawBlock(r.d, s, s, s, r.yaw);
            }
            // the sky ring turns
            double a = i * 0.08;
            V.placeRing(g1, top, new Vector(Math.cos(a), Math.sin(a), 0.1), 5.6, 0.25f);
            V.placeRing(g2, top, new Vector(0.1, Math.cos(a * 1.2), Math.sin(a * 1.2)), 5.6, 0.25f);
            if (i % 2 == 0) {
                for (int k = 0; k < 4; k++) {
                    double ang = R.nextDouble() * Math.PI * 2, rad = R.nextDouble() * radius;
                    Location pt = new Location(w, center.getX() + Math.cos(ang) * rad, center.getY() + 0.3, center.getZ() + Math.sin(ang) * rad);
                    Fx.p(pt, Particle.REVERSE_PORTAL, 4, 0.5, 0.15);
                }
            }
        });

        // foes inside cannot jump (and are weighed down a little)
        final Set<UUID> locked = new HashSet<>();
        c.onEnd(() -> {
            for (UUID id : new ArrayList<>(locked)) unlockJump(id);
            locked.clear();
        });
        c.during(4, i -> {
            Set<UUID> now = new HashSet<>();
            for (LivingEntity e : c.foes(center, radius + 6)) {
                if (!PowersNZ.inRing(e.getLocation(), center, radius)) continue;
                now.add(e.getUniqueId());
                if (lockJump(e)) locked.add(e.getUniqueId());
                c.eff(e, PotionEffectType.SLOWNESS, 24, 0);
            }
            for (UUID id : new ArrayList<>(locked)) {
                if (!now.contains(id)) { unlockJump(id); locked.remove(id); }
            }
        });

        // HOLD right-click: the cyan charge bar fills (same bar as Oblivion). RELEASE it while a foe is under your
        // crosshair and they are launched into the sky and smashed into the ground.
        final Charge ch = new Charge(c, 36);
        c.onEnd(ch::reset);
        c.ult.onUse = ch::use;
        final LivingEntity[] aimed = {null};
        final int[] aimedAt = {-1000};
        final int[] nextOk = {0};
        final TextDisplay[] lock = {null};
        c.during(1, i -> {
            int st = ch.step(i);
            LivingEntity cur = null;
            if (st == Charge.HOLD || st == Charge.FULL) {
                cur = c.aim(60);
                if (cur != null) { aimed[0] = cur; aimedAt[0] = i; }
            }
            // lock-on marker over the foe under the crosshair while you charge
            if (cur != null) {
                Location hp = Mark.head(cur, 0.7);
                if (lock[0] == null || !lock[0].isValid()) {
                    lock[0] = c.keep(Fx.icon(hp, Fx.ICON_GRAV, 1.6f), 0);
                    V.smooth(lock[0], 1, 1);
                } else {
                    Fx.mv(lock[0], hp);
                }
                if (i % 5 == 0) V.ringRgb(c, cur.getLocation(), 0.4, 1.7, 4, PURPLE);
            } else if (lock[0] != null) {
                Fx.rm(lock[0]);
                lock[0] = null;
            }
            if (st != Charge.RELEASED) return;
            LivingEntity t = aimed[0];
            aimed[0] = null;
            if (t == null || !t.isValid() || t.isDead() || i - aimedAt[0] > 14 || !c.isFoe(t)) {
                c.msg("No target under your crosshair.");
                return;
            }
            if (i < nextOk[0]) {
                c.msg("Gravity is still recovering.");
                return;
            }
            nextOk[0] = i + 80;
            final LivingEntity target = t;
            c.sfx(c.loc(), "minecraft:entity.warden.sonic_boom", 1.2f, 0.7f);
            Mark.path(c, c.eye().add(0, -0.3, 0), target, PURPLE, DEEP, 3);
            c.later(3, () -> launchSmash(c, target, 1.7, c.dmg(10), 6.0, c.dmg(4)));
        });
    }
}

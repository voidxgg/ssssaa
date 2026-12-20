package dev.soulbound;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * THE WARDEN (W) - spectral silk.
 *
 * <p>Normal - WEB SHOT: a web ball flies to the crosshair. On an enemy it wraps them in a cocoon, immobilises them and
 * hauls them to your feet (the same 20-block reach as the Kraken's Tidal Lash); on a block it becomes a tether that
 * reels YOU in like a grappling hook.
 *
 * <p>Ultimate - SILK DOMINION: a large spectral web is spun around you. Sword hits tie glowing threads to foes inside it,
 * four hits wrap a foe in an immobilising cocoon, and RIGHT-CLICK pulls every connected foe to you at once.
 */
public final class Warden implements Listener {
    static final int SPECTRAL = 0xE040FB;
    private static final Color SILK = Color.fromRGB(0xF3E5F5);
    private static final Attribute[] NO_MOVE = {Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH};
    private static final Attribute[] NO_KNOCKBACK = {Attribute.KNOCKBACK_RESISTANCE, Attribute.EXPLOSION_KNOCKBACK_RESISTANCE};
    private static final int FORM = 6;                 // ticks a cocoon takes to close
    private static final int SEG = 14;                 // rods per cocoon winding
    private static final int HITS_TO_COCOON = 4;
    private static final double PULL_STEP = 1.15;      // blocks per tick a pulled foe travels
    private static final double REACH = 20.0;          // Tidal Lash's aim distance

    private final Soulbound pl;
    private final NamespacedKey key;
    private final Map<UUID, Bound> bound = new HashMap<>();
    private final Map<UUID, Shot> shots = new HashMap<>();
    private final Map<UUID, Dominion> doms = new HashMap<>();
    private boolean selfMove = false;                  // true while this class itself teleports someone

    public Warden(Soulbound pl) {
        this.pl = pl;
        this.key = new NamespacedKey(pl, "warden_bind");
    }

    // ===================================================================================== shared helpers
    private static Location hand(Player p) {
        Location e = p.getEyeLocation();
        Vector d = e.getDirection().normalize();
        Vector side = new Vector(-d.getZ(), 0, d.getX());
        if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
        side.normalize().multiply(0.3);
        return e.clone().add(d.multiply(0.6)).add(side).add(0, -0.3, 0);
    }

    private static Location frontOf(Player p, double dist) {
        Vector f = p.getLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        return p.getLocation().add(f.normalize().multiply(dist));
    }

    private static Vector falling(Vector v) { return new Vector(0, Math.min(0, v.getY()), 0); }

    private static Location chest(LivingEntity e) { return e.getLocation().add(0, e.getHeight() * 0.55, 0); }

    private <T extends Entity> T own(Shot s, T e) {
        s.ents.add(e);
        return e;
    }

    private BlockDisplay rod(Ctx c, Location a, Location b, float t, Material m) {
        BlockDisplay d = c.keep(V.rod(a, b, t, m), 0);
        V.smooth(d, 2, 2);
        return d;
    }

    /** One safe step of a forced move (stairs are climbed, walls stop it). */
    private boolean pullStep(LivingEntity e, Vector toward, double max) {
        double len = toward.length();
        if (len < 1e-3) return true;
        Location nx = e.getLocation().add(toward.clone().multiply(Math.min(max, len) / len));
        if (!Ctx.safe(nx)) {
            nx = nx.clone().add(0, 1, 0);
            if (!Ctx.safe(nx)) return false;
        }
        selfMove = true;
        try { e.teleport(nx); } finally { selfMove = false; }
        return true;
    }

    // ===================================================================================== state
    /** A running Web Shot: everything it spawned, so death / logout / a new cast can clean it up at once. */
    private static final class Shot {
        final List<BukkitTask> tasks = new ArrayList<>();
        final List<Entity> ents = new ArrayList<>();
        Consumer<Boolean> onEnd;                    // argument: true = it ended on its own (play the snap)
    }

    /** An immobilised entity, optionally inside a web cocoon. */
    private final class Bound {
        final LivingEntity e;
        final UUID id;
        final List<BlockDisplay> web = new ArrayList<>();
        BlockDisplay shell;
        Location at;
        BukkitTask task;
        int left, age;
        double r, h;

        Bound(LivingEntity e, int left) {
            this.e = e;
            this.id = e.getUniqueId();
            this.left = left;
            this.at = e.getLocation();
            this.r = e.getWidth() / 2 + 0.2;
            this.h = e.getHeight();
        }
    }

    /** One foe tied to a Silk Dominion. */
    private final class Web {
        final LivingEntity foe;
        final UUID id;
        final List<BlockDisplay> threads = new ArrayList<>();
        int hits, lastHit, immuneUntil, pullAge, stuck;
        boolean cocoon, pulling;

        Web(LivingEntity foe) {
            this.foe = foe;
            this.id = foe.getUniqueId();
        }
    }

    private final class Dominion {
        final Ctx c;
        final Location center;
        final double radius;
        final Map<UUID, Web> webs = new LinkedHashMap<>();
        int lastPull = -100;

        Dominion(Ctx c, Location center, double radius) {
            this.c = c;
            this.center = center;
            this.radius = radius;
        }
    }

    // ===================================================================================== immobilise / cocoon
    private void bind(Ctx c, LivingEntity e, int ticks, boolean cocoon) {
        if (e == null || !e.isValid() || e.isDead()) return;
        final UUID id = e.getUniqueId();
        Bound old = bound.get(id);
        if (old != null) {
            if (!cocoon || old.shell != null) {                      // already held: just hold longer
                old.left = Math.max(old.left, ticks);
                pl.status.set(id, "rooted", old.left + 2, 1);
                pl.status.set(id, "frozen", old.left + 2, 1);
                return;
            }
            release(id, false);                                       // held without a cocoon: wrap it now
        }
        e.leaveVehicle();
        if (e instanceof Player p) p.setGliding(false);
        e.setVelocity(new Vector());
        for (Attribute a : NO_MOVE) modify(e, a, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        for (Attribute a : NO_KNOCKBACK) modify(e, a, 1, AttributeModifier.Operation.ADD_NUMBER);
        pl.status.set(id, "rooted", ticks + 2, 1);                    // Listeners#onMove: no stepping or rising
        pl.status.set(id, "frozen", ticks + 2, 1);                    // no attacking

        final Bound b = new Bound(e, ticks);
        bound.put(id, b);
        if (cocoon) wrap(c, b);
        b.task = new BukkitRunnable() {
            @Override public void run() {
                if (!e.isValid() || e.isDead() || --b.left <= 0) { release(id, true); return; }
                if (!(e instanceof Player)) e.setVelocity(falling(e.getVelocity()));
                b.age++;
                if (b.shell == null) return;
                if (b.age <= FORM) layout(b, 2.4 - 1.4 * PowersNZ.ease(b.age / (double) FORM));   // the wrap closes in
                else follow(b);
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    private void release(UUID id, boolean snap) {
        Bound b = bound.remove(id);
        if (b == null) return;
        if (b.task != null) b.task.cancel();
        for (Attribute a : NO_MOVE) unmodify(b.e, a);
        for (Attribute a : NO_KNOCKBACK) unmodify(b.e, a);
        pl.status.remove(id, "rooted");
        pl.status.remove(id, "frozen");
        if (snap && b.e.isValid() && b.shell != null) {                // the cocoon bursts
            Location at = b.e.getLocation().add(0, b.h / 2, 0);
            V.debris(at, 10, new Material[]{Material.COBWEB, Material.WHITE_STAINED_GLASS}, 0.9, 0.22f);
            at.getWorld().playSound(at, "minecraft:block.cobweb.break", 1.3f, 1.1f);
            Fx.p(at, Particle.CLOUD, 12, 0.4, 0.05);
        }
        for (BlockDisplay d : b.web) Fx.rm(d);
        Fx.rm(b.shell);
    }

    private void modify(LivingEntity e, Attribute a, double amount, AttributeModifier.Operation op) {
        AttributeInstance i = e.getAttribute(a);
        if (i == null) return;
        i.removeModifier(key);
        i.addTransientModifier(new AttributeModifier(key, amount, op));
    }

    private void unmodify(LivingEntity e, Attribute a) {
        AttributeInstance i = e.getAttribute(a);
        if (i != null) i.removeModifier(key);
    }

    /** Two silk windings plus a cobweb shell that close around the body. */
    private void wrap(Ctx c, Bound b) {
        Location base = b.e.getLocation();
        b.shell = c.keep(Fx.block(base.clone().add(0, b.h / 2, 0), Material.COBWEB, 0.1f, 0.1f, 0.1f), 0);
        b.shell.setTeleportDuration(1);
        Fx.resize(b.shell, (float) (b.r * 2), (float) (b.h + 0.2), (float) (b.r * 2), FORM);
        for (int i = 0; i < 2 * SEG; i++) {
            BlockDisplay d = c.keep(V.rod(base, base.clone().add(0, 1, 0), 0.07f, Material.WHITE_STAINED_GLASS), 0);
            d.setTeleportDuration(1);
            b.web.add(d);
        }
        layout(b, 2.4);
        Location mid = base.clone().add(0, b.h / 2, 0);
        mid.getWorld().playSound(mid, "minecraft:block.cobweb.place", 1.4f, 0.8f);
        mid.getWorld().playSound(mid, "minecraft:entity.spider.ambient", 1.0f, 1.5f);
        Fx.p(mid, Particle.CLOUD, 10, 0.35, 0.04);
    }

    /** Lay the two windings around the entity; k scales their radius (2.4 = loose, 1.0 = tight). */
    private void layout(Bound b, double k) {
        Location base = b.e.getLocation();
        b.at = base;
        for (int s = 0; s < 2; s++) {
            double dir = s == 0 ? 1 : -1, phase = s * Math.PI;
            Location prev = null;
            for (int i = 0; i <= SEG; i++) {
                double u = i / (double) SEG;
                double a = phase + dir * u * 2.6 * Math.PI * 2;
                double rad = b.r * k * (0.95 + 0.12 * Math.sin(u * Math.PI));
                Location pt = base.clone().add(Math.cos(a) * rad, b.h * (0.04 + 0.92 * u), Math.sin(a) * rad);
                if (prev != null) V.setRod(b.web.get(s * SEG + i - 1), prev, pt, 0.07f);
                prev = pt;
            }
        }
        if (b.shell != null) Fx.mv(b.shell, base.clone().add(0, b.h / 2, 0));
    }

    /** After the wrap closed it simply travels with the body. */
    private void follow(Bound b) {
        Location now = b.e.getLocation();
        Vector mv = now.toVector().subtract(b.at.toVector());
        if (mv.lengthSquared() < 1e-4) return;
        for (BlockDisplay d : b.web) if (d.isValid()) d.teleport(d.getLocation().add(mv));
        if (b.shell != null && b.shell.isValid()) b.shell.teleport(b.shell.getLocation().add(mv));
        b.at = now;
    }

    // ===================================================================================== WEB SHOT (normal)
    private void endShot(UUID id, boolean natural) {
        Shot s = shots.remove(id);
        if (s == null) return;
        for (BukkitTask t : s.tasks) t.cancel();
        if (s.onEnd != null) {
            try { s.onEnd.accept(natural); } catch (Throwable ex) { pl.getLogger().warning("Web Shot cleanup error: " + ex); }
        }
        for (Entity e : s.ents) Fx.rm(e);
    }

    public void webShot(final Ctx c) {
        final Player p = c.p;
        final UUID id = c.id();
        endShot(id, false);                                           // a new cast replaces a still-running one
        final double range = c.r(REACH);
        final LivingEntity target = c.aim(range);
        final Location anchor;
        if (target == null) {
            RayTraceResult br = c.w().rayTraceBlocks(c.eye(), c.dir(), range, FluidCollisionMode.NEVER, true);
            if (br == null || br.getHitPosition() == null) { c.fail("No target found! Aim at an enemy or a block within " + (int) range + " blocks."); return; }
            anchor = br.getHitPosition().toLocation(c.w());
            BlockFace f = br.getHitBlockFace();
            if (f != null) anchor.add(f.getDirection().multiply(0.1));
        } else {
            anchor = null;
        }

        final Shot sh = new Shot();
        shots.put(id, sh);
        final Location from = hand(p);
        final BlockDisplay ball = own(sh, c.keep(Fx.block(from, Material.COBWEB, 0.5f, 0.5f, 0.5f), 0));
        ball.setTeleportDuration(1);
        final BlockDisplay tether = own(sh, c.keep(V.rod(from, from.clone().add(0, 0.2, 0), 0.05f, Material.WHITE_STAINED_GLASS), 0));
        tether.setTeleportDuration(1);
        c.sfx(from, "minecraft:entity.spider.ambient", 1.2f, 1.7f);
        c.sfx(from, "minecraft:block.cobweb.place", 1.0f, 1.5f);

        sh.tasks.add(new BukkitRunnable() {
            final Location pos = from.clone();
            int n = 0;
            @Override public void run() {
                if (!p.isOnline() || p.isDead() || ++n > 24 || (target != null && (!target.isValid() || target.isDead()))) { endShot(id, false); return; }
                Location goal = target != null ? chest(target) : anchor;
                Vector to = goal.toVector().subtract(pos.toVector());
                double d = to.length();
                Location h = hand(p);
                if (d <= 2.6) {                                       // the web lands
                    this.cancel();
                    Fx.mv(ball, goal);
                    V.setRod(tether, h, goal, 0.05f);
                    sh.tasks.add(target != null ? wrapAndPull(c, sh, id, target, ball, tether) : grapple(c, sh, id, anchor, ball, tether));
                    return;
                }
                pos.add(to.normalize().multiply(2.6));
                Fx.mv(ball, pos);
                V.setRod(tether, h, pos, 0.05f);
                Fx.dust(pos, SILK, 1.0f, 3, 0.12);
            }
        }.runTaskTimer(pl, 1L, 1L));
    }

    /** The web hit an enemy: wrap, immobilise, haul to the caster, hold a moment, snap. */
    private BukkitTask wrapAndPull(final Ctx c, final Shot sh, final UUID id, final LivingEntity t, final BlockDisplay ball, final BlockDisplay tether) {
        final Player p = c.p;
        Fx.rm(ball);
        final double dist = t.getLocation().distance(p.getLocation());
        final int pullTicks = (int) Math.min(26, Math.ceil(Math.max(0, dist - 2.0) / PULL_STEP)) + 1;
        final int hold = c.tk(1.0);
        final UUID tid = t.getUniqueId();
        bind(c, t, FORM + pullTicks + hold + 6, true);
        c.sfx(t.getLocation(), "minecraft:entity.spider.hurt", 1.1f, 1.3f);
        sh.onEnd = natural -> {
            release(tid, natural);                                    // natural end: the cocoon bursts; a cancel just drops it
            if (natural) { sh.ents.remove(tether); V.shrinkRod(tether, 4); }
        };
        return new BukkitRunnable() {
            int n = 0, stuck = 0, held = 0, phase = 0;
            @Override public void run() {
                if (!p.isOnline() || p.isDead() || !t.isValid() || t.isDead()) { endShot(id, false); return; }
                n++;
                Location h = hand(p), ch = chest(t);
                V.setRod(tether, h, ch, (float) Math.min(0.15, 0.05 + 0.004 * n));         // the thread tightens
                if (n <= FORM) return;                                                       // the cocoon is still closing
                if (phase == 0) {
                    Vector v = frontOf(p, 1.7).toVector().subtract(t.getLocation().toVector());
                    if (v.length() > 0.8 && stuck < 4) {
                        if (pullStep(t, v, PULL_STEP)) { stuck = 0; if (n % 2 == 0) Fx.dust(ch, SILK, 1.1f, 2, 0.15); } else stuck++;
                        return;
                    }
                    phase = 1;
                }
                if (held++ < hold) return;                                                   // held at your feet for a moment
                c.sfx(t.getLocation(), "minecraft:block.cobweb.break", 1.2f, 1.3f);
                endShot(id, true);
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    /** The web stuck to a surface: reel the caster in like a grappling hook. */
    private BukkitTask grapple(final Ctx c, final Shot sh, final UUID id, final Location anchor, final BlockDisplay ball, final BlockDisplay tether) {
        final Player p = c.p;
        Fx.resize(ball, 0.9f, 0.9f, 0.9f, 2);
        Fx.mv(ball, anchor);
        c.sfx(anchor, "minecraft:block.cobweb.place", 1.4f, 0.8f);
        c.sfx(anchor, "minecraft:entity.fishing_bobber.retrieve", 1.0f, 1.2f);
        Fx.p(anchor, Particle.CLOUD, 12, 0.3, 0.05);
        sh.onEnd = natural -> {
            if (natural) { sh.ents.remove(tether); V.shrinkRod(tether, 4); }
            if (!p.isOnline()) return;
            p.setFallDistance(0f);
            p.setVelocity(p.getVelocity().multiply(0.6));
            new BukkitRunnable() {                                    // no fall damage from the swing itself
                int k = 0;
                @Override public void run() {
                    if (!p.isOnline() || ++k > 12) { cancel(); return; }
                    p.setFallDistance(0f);
                }
            }.runTaskTimer(pl, 1L, 1L);
        };
        return new BukkitRunnable() {
            int n = 0, stuck = 0;
            Location last = p.getLocation();
            @Override public void run() {
                if (!p.isOnline() || p.isDead()) { endShot(id, false); return; }
                n++;
                Vector to = anchor.toVector().subtract(p.getEyeLocation().toVector());
                double d = to.length();
                Location h = hand(p);
                V.setRod(tether, h, anchor, (float) Math.min(0.14, 0.05 + 0.003 * n));      // the tether tightens
                Location cur = p.getLocation();
                if (n > 4 && cur.distanceSquared(last) < 0.02) stuck++; else stuck = 0;
                last = cur;
                if (d < 1.9 || n > 50 || stuck >= 4 || p.isSneaking()) { endShot(id, true); return; }   // sneak = let go
                Vector vel = to.normalize().multiply(Math.min(1.15, 0.55 + d * 0.04));
                vel.setY(vel.getY() + 0.08);
                p.setVelocity(vel);
                p.setFallDistance(0f);
                if (n % 2 == 0) Fx.dust(h, SILK, 1.0f, 2, 0.1);
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    // ===================================================================================== SILK DOMINION (ultimate)
    public void silkDominion(final Ctx c) {
        final UUID id = c.id();
        final double R = c.r(16);
        final Location g = c.loc();
        g.setY(Ctx.groundY(g) + 0.1);
        final Dominion d = new Dominion(c, g, R);
        doms.put(id, d);

        c.ult.onHit = v -> hit(d, v);
        c.ult.onUse = () -> pullAll(d);
        c.ult.onGone = gone -> {
            Web w = d.webs.get(gone);
            if (w != null) disconnect(d, w, false);
        };
        c.onEnd(() -> {
            doms.remove(id, d);
            for (Web w : new ArrayList<>(d.webs.values())) disconnect(d, w, false);
        });

        c.sfx(g, "minecraft:entity.spider.ambient", 2f, 0.6f);
        c.sfx(g, "minecraft:block.cobweb.place", 2f, 0.7f);
        c.sfx(g, "minecraft:block.amethyst_block.resonate", 2f, 0.8f);
        V.sigil(c, g, R * 0.55, 110, SPECTRAL);
        V.shock(c, g, R, 18, Material.PURPLE_CONCRETE, 0.4f);

        // the web spreads outwards: twelve spokes grow to the rim, then four rings close between them
        final int SPOKES = 12;
        final BlockDisplay[] spoke = new BlockDisplay[SPOKES];
        for (int k = 0; k < SPOKES; k++) spoke[k] = rod(c, g, g.clone().add(0, 0.05, 0), 0.09f, Material.WHITE_STAINED_GLASS);
        c.repeat(1, 16, i -> {
            double u = PowersNZ.ease((i + 1) / 16.0);
            for (int k = 0; k < SPOKES; k++) {
                double a = k * Math.PI * 2 / SPOKES;
                V.setRod(spoke[k], g, g.clone().add(Math.cos(a) * R * u, 0, Math.sin(a) * R * u), 0.09f);
            }
        });
        c.later(16, () -> {
            for (double f : new double[]{0.25, 0.5, 0.75, 1.0}) V.ringStatic(c, g, new Vector(0, 1, 0), R * f, 1, 0.1f, Material.WHITE_CONCRETE, 0);
        });

        c.during(2, i -> tickVisual(d, i));
        c.during(1, i -> tickPull(d));
    }

    private boolean inside(Dominion d, LivingEntity v) {
        Location l = v.getLocation();
        if (l.getWorld() != d.center.getWorld()) return false;
        double dx = l.getX() - d.center.getX(), dz = l.getZ() - d.center.getZ();
        return dx * dx + dz * dz <= (d.radius + 1.5) * (d.radius + 1.5);
    }

    /** A sword hit: one more thread; the fourth hit closes the cocoon. */
    private void hit(Dominion d, LivingEntity v) {
        Ctx c = d.c;
        if (!c.isFoe(v)) return;
        if (!inside(d, v)) { c.msg("That enemy is outside your Silk Dominion."); return; }
        int now = Bukkit.getCurrentTick();
        Web w = d.webs.get(v.getUniqueId());
        if (w == null) { w = new Web(v); d.webs.put(w.id, w); }
        if (w.cocoon || w.pulling) return;
        w.lastHit = now;
        int cap = now < w.immuneUntil ? HITS_TO_COCOON - 1 : HITS_TO_COCOON;     // a freshly freed foe cannot be cocooned at once
        w.hits = Math.min(cap, w.hits + 1);
        setThreads(d, w, Math.min(3, w.hits));
        Location ch = chest(v);
        Fx.line(c.p.getLocation().add(0, 1.1, 0), ch, 0.35, SILK, 1.0f);
        Fx.p(ch, Particle.CLOUD, 6, 0.25, 0.03);
        c.sfx(ch, "minecraft:block.cobweb.place", 1.0f, 0.9f + 0.18f * w.hits);
        if (w.hits >= HITS_TO_COCOON) {
            w.cocoon = true;
            bind(c, v, c.tk(3.5), true);
            c.sfx(ch, "minecraft:entity.spider.hurt", 1.3f, 1.2f);
        }
    }

    /** Keep exactly n visible strands tied to the foe. */
    private void setThreads(Dominion d, Web w, int n) {
        while (w.threads.size() < n) {
            Location a = d.c.p.getLocation().add(0, 1.1, 0);
            w.threads.add(rod(d.c, a, chest(w.foe), 0.03f, Material.WHITE_STAINED_GLASS));
        }
        while (w.threads.size() > n) V.shrinkRod(w.threads.remove(w.threads.size() - 1), 3);
    }

    private void updateThreads(Dominion d, Web w) {
        Player p = d.c.p;
        Location from = p.getLocation().add(0, 1.1, 0);
        Location foot = w.foe.getLocation();
        Vector line = foot.toVector().subtract(from.toVector());
        Vector side = new Vector(-line.getZ(), 0, line.getX());
        if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
        side.normalize();
        double[] hs = {0.55, 0.25, 0.85, 0.4};
        int n = w.threads.size();
        float thick = w.pulling ? (float) Math.min(0.16, 0.05 + 0.004 * w.pullAge) : 0.03f + 0.012f * w.hits;
        for (int k = 0; k < n; k++) {
            Location a = from.clone().add(side.clone().multiply((k - (n - 1) / 2.0) * 0.3));
            Location b = foot.clone().add(0, w.foe.getHeight() * hs[k % 4], 0);
            V.setRod(w.threads.get(k), a, b, thick);
        }
    }

    private void disconnect(Dominion d, Web w, boolean snap) {
        d.webs.remove(w.id);
        for (BlockDisplay r : w.threads) { if (snap) V.shrinkRod(r, 3); else Fx.rm(r); }
        w.threads.clear();
        if (w.cocoon || w.pulling) release(w.id, snap);
    }

    private void tickVisual(Dominion d, int i) {
        Ctx c = d.c;
        Location g = d.center;
        if (i % 5 == 0) {                                              // spectral motes drift over the web
            for (int k = 0; k < 6; k++) {
                double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * d.radius;
                Fx.p(g.clone().add(Math.cos(a) * r, 0.2 + Math.random() * 1.4, Math.sin(a) * r), Particle.END_ROD, 1, 0.05, 0.01);
            }
            Location me = c.loc();
            if (inside(d, c.p)) Fx.dust(me.add(0, 1, 0), SILK, 1.2f, 3, 0.6);
        }
        if (i % 50 == 25) V.ringRgb(c, g, 1.0, d.radius, 24, SPECTRAL);                    // a pulse runs out along the web
        if (i % 50 == 0 && i > 0) V.sigil(c, g, d.radius * 0.55, 110, SPECTRAL);

        int now = Bukkit.getCurrentTick();
        for (Web w : new ArrayList<>(d.webs.values())) {
            if (!w.foe.isValid() || w.foe.isDead()) { disconnect(d, w, false); continue; }
            if (w.cocoon && !bound.containsKey(w.id)) {                // the cocoon burst: one strand stays, short immunity
                w.cocoon = false;
                w.hits = 1;
                w.immuneUntil = now + 80;
                setThreads(d, w, 1);
            }
            if (!w.cocoon && !w.pulling && now - w.lastHit > 400) {   // old threads fade away one by one
                w.lastHit = now - 300;
                if (w.hits <= 1) { disconnect(d, w, true); continue; }
                w.hits--;
                setThreads(d, w, Math.min(3, w.hits));
            }
            updateThreads(d, w);
        }
    }

    /** RIGHT-CLICK: every strand pulls taut and drags its foe to the caster. */
    private void pullAll(Dominion d) {
        Ctx c = d.c;
        int now = Bukkit.getCurrentTick();
        if (now - d.lastPull < 10) return;
        d.lastPull = now;
        int n = 0;
        for (Web w : new ArrayList<>(d.webs.values())) {
            if (w.pulling || w.threads.isEmpty() || !w.foe.isValid() || w.foe.isDead()) continue;
            w.pulling = true;
            w.pullAge = 0;
            w.stuck = 0;
            double dist = w.foe.getLocation().distance(c.loc());
            bind(c, w.foe, (int) Math.min(34, Math.ceil(dist / PULL_STEP)) + 14, false);   // extends an existing cocoon
            n++;
        }
        if (n == 0) { c.msg("No webbed enemies - hit foes with your sword to tie threads to them."); return; }
        c.sfx(c.loc(), "minecraft:entity.fishing_bobber.retrieve", 1.6f, 0.7f);
        c.sfx(c.loc(), "minecraft:entity.spider.ambient", 1.6f, 0.8f);
    }

    private void tickPull(Dominion d) {
        for (Web w : new ArrayList<>(d.webs.values())) {
            if (!w.pulling) continue;
            if (!w.foe.isValid() || w.foe.isDead()) { disconnect(d, w, false); continue; }
            w.pullAge++;
            Vector v = frontOf(d.c.p, 1.8).toVector().subtract(w.foe.getLocation().toVector());
            if (v.length() <= 1.0 || w.stuck >= 4 || w.pullAge > 34) {   // arrived: the threads snap
                Location ch = chest(w.foe);
                d.c.sfx(ch, "minecraft:block.cobweb.break", 1.4f, 1.3f);
                d.c.sfx(ch, "minecraft:entity.arrow.hit", 0.8f, 1.8f);
                Fx.p(ch, Particle.CLOUD, 14, 0.4, 0.06);
                disconnect(d, w, true);
                continue;
            }
            if (pullStep(w.foe, v, PULL_STEP)) w.stuck = 0; else w.stuck++;
            updateThreads(d, w);
            if (w.pullAge % 3 == 0) Fx.dust(chest(w.foe), SILK, 1.1f, 2, 0.2);
        }
    }

    // ===================================================================================== no escaping the cocoon
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!bound.containsKey(e.getPlayer().getUniqueId())) return;
        switch (e.getCause()) {
            case ENDER_PEARL, CONSUMABLE_EFFECT -> e.setCancelled(true);
            default -> { }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent e) {
        if (!selfMove && bound.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent e) {
        if (e.isGliding() && bound.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent e) {
        if (bound.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) { release(e.getEntity().getUniqueId(), true); }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) { forget(e.getEntity().getUniqueId()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { forget(e.getPlayer().getUniqueId()); }

    // ===================================================================================== cleanup
    /** A player died or left: their running Web Shot, anything holding them, and their ultimate's webs go away. */
    public void forget(UUID id) {
        endShot(id, false);
        release(id, false);
        Dominion d = doms.remove(id);
        if (d != null) for (Web w : new ArrayList<>(d.webs.values())) disconnect(d, w, false);
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(shots.keySet())) endShot(id, false);
        for (UUID id : new ArrayList<>(bound.keySet())) release(id, false);
        doms.clear();
    }
}

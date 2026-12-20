package dev.soulbound;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Yggdrasil's hold. While held, a foe cannot walk, jump, be knocked back or pushed, teleport away or attack,
 * and branches stay tangled around them until the hold ends.
 */
public final class Snare implements Listener {
    private static final Attribute[] NO_MOVE = {Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH};
    private static final Attribute[] NO_KNOCKBACK = {Attribute.KNOCKBACK_RESISTANCE, Attribute.EXPLOSION_KNOCKBACK_RESISTANCE};

    private final Soulbound pl;
    private final NamespacedKey key;
    private final Map<UUID, Hold> held = new HashMap<>();

    private static final class Hold {
        final LivingEntity target;
        final List<BlockDisplay> branches;
        Location at;
        BukkitTask task;

        Hold(LivingEntity target, List<BlockDisplay> branches) {
            this.target = target;
            this.branches = branches;
            this.at = target.getLocation();
        }

        /** The branches stay on the body (a foe caught mid-jump still drops to the ground). */
        void follow() {
            Location now = target.getLocation();
            Vector move = now.toVector().subtract(at.toVector());
            if (move.lengthSquared() < 1e-4) return;
            for (BlockDisplay d : branches) if (d.isValid()) d.teleport(d.getLocation().add(move));
            at = now;
        }
    }

    public Snare(Soulbound pl) {
        this.pl = pl;
        this.key = new NamespacedKey(pl, "snare");
    }

    public void hold(LivingEntity e, int ticks) {
        if (e == null || !e.isValid() || e.isDead() || ticks <= 0) return;
        final UUID id = e.getUniqueId();
        release(id, false);
        e.leaveVehicle();
        if (e instanceof Player p) p.setGliding(false);
        e.setVelocity(new Vector());
        // transient modifiers are never written to the player's saved data
        for (Attribute a : NO_MOVE) modify(e, a, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        for (Attribute a : NO_KNOCKBACK) modify(e, a, 1, AttributeModifier.Operation.ADD_NUMBER);
        pl.status.set(id, "rooted", ticks, 1);      // Listeners#onMove: no stepping or rising
        pl.status.set(id, "frozen", ticks, 1);      // no attacking

        final Hold h = new Hold(e, tangle(e));
        held.put(id, h);
        h.task = new BukkitRunnable() {
            int t;
            @Override public void run() {
                if (!e.isValid() || e.isDead() || ++t >= ticks || !e.getWorld().equals(h.at.getWorld())) {
                    release(id, true);
                    return;
                }
                if (!(e instanceof Player)) e.setVelocity(falling(e.getVelocity()));
                h.follow();
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    public void releaseAll() {
        for (UUID id : new ArrayList<>(held.keySet())) release(id, false);
    }

    private void release(UUID id, boolean animate) {
        Hold h = held.remove(id);
        if (h == null) return;
        h.task.cancel();
        for (Attribute a : NO_MOVE) unmodify(h.target, a);
        for (Attribute a : NO_KNOCKBACK) unmodify(h.target, a);
        for (BlockDisplay d : h.branches) {
            if (animate) V.shrinkRod(d, 4);
            else Fx.rm(d);
        }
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

    private static Vector falling(Vector v) { return new Vector(0, Math.min(0, v.getY()), 0); }

    // ------------------------------------------------------------------ branches
    /** Two vines wound tightly round the body, plus four branches that rise from the ground and grip it. */
    private static List<BlockDisplay> tangle(LivingEntity e) {
        List<BlockDisplay> out = new ArrayList<>();
        Location base = e.getLocation();
        double r = e.getWidth() / 2 + 0.14, h = e.getHeight();
        wind(out, base, r, h * 0.05, h * 0.80, 2.0, 18, 0.0, Material.MANGROVE_ROOTS, 0.16f);
        wind(out, base, r + 0.03, h * 0.15, h * 0.70, -1.5, 14, Math.PI, Material.OAK_WOOD, 0.09f);
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 4 + k * Math.PI / 2;
            double top = h * (k % 2 == 0 ? 0.68 : 0.48);
            Location foot = around(base, a, r + 0.85, 0);
            Location knee = around(base, a + 0.25, r + 0.40, h * 0.22);
            Location grip = around(base, a + 0.75, r, top);
            Location tip = around(base, a + 1.90, r - 0.04, top + 0.12);
            out.add(V.rod(foot, knee, 0.20f, Material.OAK_WOOD));
            out.add(V.rod(knee, grip, 0.15f, Material.OAK_WOOD));
            out.add(V.rod(grip, tip, 0.10f, Material.MANGROVE_ROOTS));
        }
        for (BlockDisplay d : out) d.setTeleportDuration(1);
        return out;
    }

    private static void wind(List<BlockDisplay> out, Location base, double r, double y0, double y1, double turns,
                             int segments, double phase, Material m, float thickness) {
        Location prev = around(base, phase, r, y0);
        for (int i = 1; i <= segments; i++) {
            double u = i / (double) segments;
            Location next = around(base, phase + u * turns * Math.PI * 2, r, y0 + (y1 - y0) * u);
            out.add(V.rod(prev, next, thickness, m));
            prev = next;
        }
    }

    private static Location around(Location base, double angle, double r, double y) {
        return base.clone().add(Math.cos(angle) * r, y, Math.sin(angle) * r);
    }

    // ------------------------------------------------------------------ no escaping
    @EventHandler
    public void onVelocity(PlayerVelocityEvent e) {
        if (held.containsKey(e.getPlayer().getUniqueId())) e.setVelocity(falling(e.getVelocity()));
    }

    /** Pearls, chorus fruit and the foe's own dashes. Small corrections by the movement lock must still pass. */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!held.containsKey(e.getPlayer().getUniqueId())) return;
        switch (e.getCause()) {
            case ENDER_PEARL, CONSUMABLE_EFFECT -> e.setCancelled(true);
            case PLUGIN -> {
                Location f = e.getFrom(), t = e.getTo();
                if (t.getWorld() != f.getWorld() || Math.hypot(t.getX() - f.getX(), t.getZ() - f.getZ()) > 1.0) e.setCancelled(true);
            }
            default -> { }      // commands, portals, respawn: left alone
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent e) {
        if (held.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent e) {
        if (e.isGliding() && held.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent e) {
        if (held.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) { release(e.getEntity().getUniqueId(), true); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { release(e.getPlayer().getUniqueId(), false); }
}

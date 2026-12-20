package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Blade forging.
 *
 * Crafting Table (3x3), under the OPEN SKY:
 *      [Player Head]  [Netherite Sword]    [Player Head]
 *      [   empty   ]  [Netherite Upgrade]  [   empty   ]
 *      [Player Head]  [Your Soul Relic]    [Player Head]
 *
 * The blade shows up in the result slot; clicking it starts the ritual: the relic and the sword spin around the
 * table (faster and higher every tick), merge, a beam from the sky strikes them, the blade appears and then
 * flies into the player's inventory like a trident with Loyalty.
 */
public final class Forge implements Listener {
    private static final int SPIN = 100, BEAM = 32, HOVER = 22;
    private static final int[] CORNERS = {0, 2, 6, 8};

    private final Soulbound pl;
    private final Map<UUID, Run> forging = new HashMap<>();
    private final Map<UUID, Location> lastTable = new HashMap<>();

    public Forge(Soulbound pl) { this.pl = pl; }

    // ------------------------------------------------------------------ queries used by the rest of the plugin
    public boolean isForging(UUID id) { return forging.containsKey(id); }

    /** true when the player has their soul relic sitting in an open crafting grid (so it is not "missing"). */
    public boolean relicInGrid(Player p) {
        if (!(p.getOpenInventory().getTopInventory() instanceof CraftingInventory ci)) return false;
        for (ItemStack it : ci.getMatrix()) if ("relic".equals(pl.items.type(it))) return true;
        return false;
    }

    public void abort(Player p) {
        Run r = forging.get(p.getUniqueId());
        if (r != null) r.finish();
    }

    public void abortAll() {
        for (Run r : new ArrayList<>(forging.values())) r.finish();
    }

    // ------------------------------------------------------------------ recipe
    private boolean matches(Player p, ItemStack[] m) {
        if (m == null || m.length != 9) return false;
        PData d = pl.data(p);
        if (d.letter == 0 || d.bound || forging.containsKey(p.getUniqueId())) return false;
        for (int i : CORNERS) {
            if (m[i] == null || m[i].getType() != Material.PLAYER_HEAD) return false;   // PLAYER heads only
        }
        ItemStack sword = m[1], tpl = m[4], relic = m[7];
        if (sword == null || sword.getType() != Material.NETHERITE_SWORD || pl.items.type(sword) != null) return false;
        if (tpl == null || tpl.getType() != Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE) return false;
        if (relic == null || !"relic".equals(pl.items.type(relic)) || pl.items.letter(relic) != d.letter) return false;
        for (int i : new int[]{3, 5}) if (m[i] != null && m[i].getType() != Material.AIR) return false;
        return true;
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        CraftingInventory inv = e.getInventory();
        ItemStack[] m = inv.getMatrix();
        if (m.length != 9 || e.getViewers().isEmpty()) return;
        if (!(e.getViewers().get(0) instanceof Player p)) return;
        if (matches(p, m)) inv.setResult(pl.items.blade(pl.data(p).letter));   // preview of the blade
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUseTable(PlayerInteractEvent e) {
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType() == Material.CRAFTING_TABLE) {
            lastTable.put(e.getPlayer().getUniqueId(), e.getClickedBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onResultClick(InventoryClickEvent e) {
        if (e.getSlotType() != InventoryType.SlotType.RESULT) return;
        if (!(e.getInventory() instanceof CraftingInventory ci)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!matches(p, ci.getMatrix())) return;           // not our recipe: leave vanilla crafting alone
        e.setCancelled(true);

        Location table = tableOf(p, e.getView());
        if (table == null) {
            p.sendMessage(Component.text("Use a Crafting Table block to forge your blade.", NamedTextColor.RED));
            return;
        }
        if (!openSky(table)) {
            p.sendMessage(Component.text("✖ ", NamedTextColor.RED)
                    .append(Component.text("The relic rejects the earth above you. ", NamedTextColor.RED, TextDecoration.BOLD))
                    .append(Component.text("Forge the blade under the open sky - no roof, ceiling, cave or blocks overhead.", NamedTextColor.GRAY)));
            p.playSound(p.getLocation(), "minecraft:entity.villager.no", 1f, 0.9f);
            return;
        }
        start(p, ci, table);
    }

    /** Nothing above the table: not a single block (leaves, glass, slabs... all count) up to the build limit. */
    private boolean openSky(Location table) {
        World w = table.getWorld();
        return w.getHighestBlockYAt(table.getBlockX(), table.getBlockZ(), HeightMap.MOTION_BLOCKING) <= table.getBlockY();
    }

    private Location tableOf(Player p, InventoryView view) {
        Location l = view.getTopInventory().getLocation();
        if (l != null && l.getBlock().getType() == Material.CRAFTING_TABLE) return l.getBlock().getLocation();
        Location last = lastTable.get(p.getUniqueId());
        if (last != null && last.getWorld() == p.getWorld() && last.getBlock().getType() == Material.CRAFTING_TABLE
                && last.distanceSquared(p.getLocation()) < 100) return last;
        Location pc = p.getLocation(), best = null;
        double bd = Double.MAX_VALUE;
        for (int x = -6; x <= 6; x++) for (int y = -4; y <= 4; y++) for (int z = -6; z <= 6; z++) {
            Location c = pc.clone().add(x, y, z).getBlock().getLocation();
            if (c.getBlock().getType() != Material.CRAFTING_TABLE) continue;
            double dd = c.distanceSquared(pc);
            if (dd < bd) { bd = dd; best = c; }
        }
        return best;
    }

    // ------------------------------------------------------------------ ritual
    private void start(Player p, CraftingInventory ci, Location table) {
        PData d = pl.data(p);
        ItemStack[] m = ci.getMatrix();
        for (int i : new int[]{0, 1, 2, 4, 6, 7, 8}) {          // consume one of each ingredient
            if (m[i] == null) continue;
            if (m[i].getAmount() > 1) m[i].setAmount(m[i].getAmount() - 1); else m[i] = null;
        }
        ci.setMatrix(m);
        ci.setResult(null);

        d.bound = true;                      // persisted now: if the server dies mid-ritual the blade is given on next join
        pl.save();
        Run r = new Run(p, d.letter, table);
        forging.put(p.getUniqueId(), r);
        r.runTaskTimer(pl, 1L, 1L);
        Bukkit.getScheduler().runTask(pl, () -> p.closeInventory());
    }

    private final class Run extends BukkitRunnable {
        final Player p;
        final UUID id;
        final Power pw;
        final World w;
        final double cx, cz, baseY;
        final char letter;
        final Particle.DustOptions dust;
        ItemDisplay relicD, swordD, bladeD;
        Vector pos;
        double speed = 0.28;
        int tick = 0;
        boolean done = false, arrived = false, launched = false;

        Run(Player p, char letter, Location table) {
            this.p = p; this.id = p.getUniqueId(); this.letter = letter;
            this.pw = Powers.get(letter);
            this.w = table.getWorld();
            this.cx = table.getBlockX() + 0.5; this.cz = table.getBlockZ() + 0.5;
            this.baseY = table.getBlockY() + 1.0;
            this.dust = new Particle.DustOptions(Color.fromRGB(pw.rgb()), 1.4f);
            relicD = spawn(pl.items.relicModel(letter), 0.9f, cx + 1.4, baseY + 0.9, cz);
            swordD = spawn(new ItemStack(Material.NETHERITE_SWORD), 1.0f, cx - 1.4, baseY + 0.9, cz);
            w.playSound(new Location(w, cx, baseY, cz), "minecraft:block.respawn_anchor.charge", 1.2f, 0.7f);
        }

        ItemDisplay spawn(ItemStack it, float scale, double x, double y, double z) {
            ItemDisplay d = Fx.item(new Location(w, x, y, z), it, scale);
            V.smooth(d, 1, 1);
            return d;
        }

        @Override
        public void run() {
            if (done) return;
            if (!p.isOnline() || p.isDead() || p.getWorld() != w) { finish(); return; }
            try {
                if (tick < SPIN) spinPhase(tick);
                else if (tick == SPIN) strike();
                else if (tick <= SPIN + BEAM) beamPhase(tick - SPIN);
                else if (tick == SPIN + BEAM + 1) reveal();
                else if (tick <= SPIN + BEAM + HOVER) hover(tick - SPIN - BEAM);
                else flight(tick - SPIN - BEAM - HOVER);
            } catch (Throwable t) {
                pl.getLogger().warning("Forge animation error: " + t);
                finish();
                return;
            }
            tick++;
        }

        // 1) relic + sword orbit the table, speeding up and climbing until they overlap
        void spinPhase(int t) {
            double u = t / (double) SPIN;
            double ang = 0.10 * t + 0.0045 * t * t;
            double rad = 1.45 * (1.0 - Math.pow(u, 2.2));
            double y = baseY + 0.9 + 1.7 * Math.pow(u, 1.6);
            for (int k = 0; k < 2; k++) {
                double a = ang + k * Math.PI;
                ItemDisplay d = k == 0 ? relicD : swordD;
                Location at = new Location(w, cx + Math.cos(a) * rad, y, cz + Math.sin(a) * rad);
                Fx.mv(d, at);
                Fx.setItemYaw(d, k == 0 ? 0.9f : 1.0f, -a * 1.5);
                w.spawnParticle(Particle.END_ROD, at, 1, 0.05, 0.05, 0.05, 0.0);
                w.spawnParticle(Particle.DUST, at, 2, 0.12, 0.12, 0.12, 0.0, dust);
            }
            Location c = new Location(w, cx, y, cz);
            w.spawnParticle(Particle.ENCHANT, c, 6 + (int) (14 * u), 0.9, 0.5, 0.9, 0.6);
            if (t % 6 == 0) w.playSound(c, "minecraft:block.beacon.ambient", 1.4f, (float) (0.5 + 1.5 * u));
            if (t % 12 == 0) w.playSound(c, "minecraft:item.trident.riptide_1", 0.5f, (float) (0.6 + 1.2 * u));
        }

        // 2) a beam from the sky strikes the merged relic + sword
        void strike() {
            Fx.rm(relicD); Fx.rm(swordD);
            relicD = null; swordD = null;
            Location c = new Location(w, cx, baseY + 2.6, cz);
            w.strikeLightningEffect(new Location(w, cx, baseY, cz));     // visual + thunder only, no damage / fire
            w.playSound(c, "minecraft:entity.generic.explode", 1.6f, 0.7f);
            w.playSound(c, "minecraft:block.beacon.activate", 1.6f, 1.6f);
            w.playSound(c, "minecraft:item.trident.thunder", 1.6f, 0.8f);
            w.playSound(c, "minecraft:entity.warden.sonic_boom", 1.2f, 1.1f);
            w.playSound(c, "minecraft:entity.lightning_bolt.impact", 1.6f, 0.6f);
            w.spawnParticle(Particle.SONIC_BOOM, c, 1);
            w.spawnParticle(Particle.FIREWORK, c, 90, 0.25, 0.25, 0.25, 0.5);
            w.spawnParticle(Particle.ELECTRIC_SPARK, c, 80, 0.6, 0.6, 0.6, 0.8);
            w.spawnParticle(Particle.END_ROD, c, 60, 0.3, 0.3, 0.3, 0.6);
        }

        void beamPhase(int bt) {
            double top = baseY + 2.6 + 45;
            double front = bt < 4 ? top - (top - baseY) * (bt / 3.0) : baseY;     // the bolt slams down in 3 ticks
            double fade = bt > BEAM - 6 ? Math.max(0.0, (BEAM - bt) / 6.0) : 1.0;   // thins out at the end
            for (double y = Math.max(front, baseY); y <= top; y += 1.2) {
                Location l = new Location(w, cx, y, cz);
                w.spawnParticle(Particle.END_ROD, l, 1, 0.05, 0.4, 0.05, 0.0);
                int n = Math.max(1, (int) Math.round(3 * fade));
                w.spawnParticle(Particle.DUST, l, n, 0.35 * fade + 0.05, 0.5, 0.35 * fade + 0.05, 0.0, dust);
            }
            if (bt % 4 == 0) w.spawnParticle(Particle.ELECTRIC_SPARK, new Location(w, cx, baseY + 2.6, cz), 20, 0.8, 0.8, 0.8, 0.5);
            if (bt % 8 == 0) w.playSound(new Location(w, cx, baseY + 2.6, cz), "minecraft:entity.lightning_bolt.thunder", 1.2f, 1.4f);
        }

        // 3) the beam is gone: the finished blade hangs above the table
        void reveal() {
            Location c = new Location(w, cx, baseY + 2.0, cz);
            bladeD = spawn(pl.items.blade(letter), 1.7f, c.getX(), c.getY(), c.getZ());
            pos = c.toVector();
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, c, 50, 0.4, 0.5, 0.4, 0.3);
            w.playSound(c, "minecraft:entity.player.levelup", 1.4f, 1.5f);
            w.playSound(c, "minecraft:block.amethyst_cluster.break", 1.4f, 0.8f);
        }

        void hover(int ht) {
            if (bladeD == null) { reveal(); }
            Location at = new Location(w, pos.getX(), pos.getY() + Math.sin(ht * 0.25) * 0.08, pos.getZ());
            Fx.mv(bladeD, at);
            Fx.setItemYaw(bladeD, 1.7f, ht * 0.25);
            w.spawnParticle(Particle.END_ROD, at, 1, 0.3, 0.3, 0.3, 0.01);
        }

        // 4) Loyalty-style return: the blade shoots to the player, faster and faster, and lands in the inventory
        void flight(int ft) {
            if (bladeD == null) { finish(); return; }
            if (!launched) { launched = true; w.playSound(bladeD.getLocation(), "minecraft:item.trident.return", 1.5f, 1.0f); }
            Location tgt = p.getLocation().add(0, 1.0, 0);
            Vector to = tgt.toVector().subtract(pos);
            double dist = to.length();
            if (dist < 1.1 || ft > 120) { arrived = true; finish(); return; }
            speed = Math.min(2.0, speed * 1.07 + 0.01);
            pos.add(to.normalize().multiply(Math.min(speed, dist)));
            Location at = pos.toLocation(w);
            Fx.mv(bladeD, at);
            Fx.setItemYaw(bladeD, 1.7f, ft * 0.9);
            w.spawnParticle(Particle.END_ROD, at, 2, 0.08, 0.08, 0.08, 0.0);
            w.spawnParticle(Particle.DUST, at, 2, 0.1, 0.1, 0.1, 0.0, dust);
        }

        void finish() {
            if (done) return;
            done = true;
            try { cancel(); } catch (IllegalStateException ignored) { }
            Fx.rm(relicD); Fx.rm(swordD); Fx.rm(bladeD);
            forging.remove(id);
            if (!p.isOnline()) return;
            PData d = pl.data(p);
            d.bound = true;
            pl.save();
            pl.ensureItems(p);                  // the blade enters the inventory (also covers an interrupted ritual)
            if (arrived) {
                Location l = p.getLocation().add(0, 1, 0);
                p.playSound(l, "minecraft:entity.item.pickup", 1f, 1.1f);
                p.playSound(l, "minecraft:item.trident.hit_ground", 0.8f, 1.2f);
                w.spawnParticle(Particle.TOTEM_OF_UNDYING, l, 40, 0.5, 0.7, 0.5, 0.25);
                p.sendMessage(Component.text("Your blade is forged — ", NamedTextColor.GRAY)
                        .append(Component.text(pw.n2, net.kyori.adventure.text.format.TextColor.color(pw.rgb()), TextDecoration.BOLD))
                        .append(Component.text(" is unlocked!", NamedTextColor.GRAY)));
            }
        }
    }
}

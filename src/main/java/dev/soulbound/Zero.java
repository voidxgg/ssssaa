package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * THE ZERO (Z) - six armour-trim seals.
 *
 * <p>Normal - UNRAVEL: mark the enemy under the crosshair; the enchantments of ONE randomly chosen category (worn armour OR
 * weapons / tools, never both) drop by two levels until the effect ends. The original enchantments are written into the
 * items themselves, so they come back on expiry, death, logout, a restart - wherever the item ended up.
 *
 * <p>Ultimate - SIX SEALS: six trims (Spire, Vex, Ward, Silence, Tide, Eye) orbit you. Right-click one to select it (it
 * floats above your head), right-click another to switch, right-click an enemy to fire the selected one. A fired seal
 * explodes without damage, pushes the foe a little, applies its effect and shows its trim above their head.
 */
public final class Zero implements Listener {
    enum Seal {
        SPIRE("Spire", Material.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE, 0xD1A3FF, 15, "the enchantments on their armour or weapons weaken"),
        VEX("Vex", Material.VEX_ARMOR_TRIM_SMITHING_TEMPLATE, 0x90CAF9, 12, "they take more damage"),
        WARD("Ward", Material.WARD_ARMOR_TRIM_SMITHING_TEMPLATE, 0x26A69A, 6, "they cannot switch hotbar slots"),
        SILENCE("Silence", Material.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE, 0x90A4AE, 8, "their SoulBound abilities are sealed"),
        TIDE("Tide", Material.TIDE_ARMOR_TRIM_SMITHING_TEMPLATE, 0x4FC3F7, 10, "they are slowed and cannot jump high"),
        EYE("Eye", Material.EYE_ARMOR_TRIM_SMITHING_TEMPLATE, 0xFFB74D, 12, "they cannot land critical hits");

        final String label;
        final Material item;
        final int rgb, seconds;
        final String blurb;

        Seal(String label, Material item, int rgb, int seconds, String blurb) {
            this.label = label; this.item = item; this.rgb = rgb; this.seconds = seconds; this.blurb = blurb;
        }
    }

    private static final int UNRAVEL = 2;               // enchantment levels removed
    private static final double VEX_MULT = 1.35;        // incoming damage while Vex lasts
    private static final double TIDE_SPEED = -0.40, TIDE_JUMP = -0.50;
    private static final double ORBIT = 2.0, FIRE_RANGE = 40.0, SPEED = 2.0;
    private static final int ZERO_RGB = 0xE0F7FA;

    private final Soulbound pl;
    private final Random rnd = new Random();
    private final NamespacedKey kOrig, kTide;
    private final Map<UUID, Map<Seal, Hex>> hexes = new HashMap<>();
    private final Map<UUID, Rite> rites = new HashMap<>();
    private final Map<UUID, List<Flight>> flights = new HashMap<>();

    public Zero(Soulbound pl) {
        this.pl = pl;
        this.kOrig = new NamespacedKey(pl, "zero_original");
        this.kTide = new NamespacedKey(pl, "zero_tide");
    }

    // ===================================================================================== state
    /** One seal effect running on one victim. */
    private final class Hex {
        final LivingEntity victim;
        final Seal seal;
        final UUID caster;
        final int until;
        ItemDisplay mark;
        BukkitTask task;

        Hex(LivingEntity victim, Seal seal, UUID caster, int until) {
            this.victim = victim; this.seal = seal; this.caster = caster; this.until = until;
        }
    }

    /** The running Six Seals ultimate of one player. */
    private final class Rite {
        final Ctx c;
        final Player p;
        final ItemDisplay[] disp = new ItemDisplay[6];
        final Vector[] cur = new Vector[6];
        final boolean[] gone = new boolean[6];
        int selected = -1, hover = -1, fired = 0, lastClick = -100;
        double spin = 0;

        Rite(Ctx c) { this.c = c; this.p = c.p; }
    }

    /** A fired seal in flight. */
    private final class Flight {
        final Seal seal;
        final LivingEntity foe;
        final ItemDisplay d;
        final Ctx c;
        Location pos;
        Vector dir;
        BukkitTask task;

        Flight(Ctx c, Seal seal, LivingEntity foe, ItemDisplay d, Location pos, Vector dir) {
            this.c = c; this.seal = seal; this.foe = foe; this.d = d; this.pos = pos; this.dir = dir;
        }
    }

    private static void tell(LivingEntity who, String text, NamedTextColor col) {
        if (who instanceof Player p && p.isOnline()) p.sendMessage(Component.text(text, col));
    }

    // ===================================================================================== UNRAVEL (normal)
    public void unravel(final Ctx c) {
        final LivingEntity t = c.aim(c.r(24));
        if (t == null) { c.fail("No valid target found! Aim your crosshair at an enemy."); return; }
        if (!hasGear(t, true) && !hasGear(t, false)) { c.fail("That enemy has no enchanted armour, weapons or tools to unravel."); return; }
        c.sfx(c.loc(), "minecraft:block.enchantment_table.use", 1.2f, 0.6f);
        c.sfx(c.loc(), "minecraft:block.amethyst_cluster.break", 1.2f, 0.7f);
        Mark.path(c, c.eye().add(0, -0.3, 0), t, Seal.SPIRE.rgb, V.darken(Seal.SPIRE.rgb, 0.45), 3);
        c.later(3, () -> apply(c, t, Seal.SPIRE));
    }

    // ===================================================================================== SIX SEALS (ultimate)
    public void sixSeals(final Ctx c) {
        final Player p = c.p;
        final UUID id = c.id();
        final Rite r = new Rite(c);
        rites.put(id, r);
        c.ult.onUse = () -> click(r);
        c.onEnd(() -> {
            rites.remove(id, r);
            World w = p.getWorld();
            for (int k = 0; k < 6; k++) {                                // seals that were never fired fade away
                if (!r.gone[k] && r.disp[k] != null) Fx.p(r.cur[k].toLocation(w), Particle.END_ROD, 8, 0.2, 0.04);
            }
        });

        Location base = c.loc();
        Location g = base.clone();
        g.setY(Ctx.groundY(g) + 0.1);
        c.sfx(base, "minecraft:block.end_portal.frame.fill", 1.6f, 0.6f);
        c.sfx(base, "minecraft:block.amethyst_block.resonate", 2f, 0.8f);
        V.sigil(c, g, 3.4, 90, ZERO_RGB);
        V.shock(c, g, c.r(8), 12, Material.WHITE_CONCRETE, 0.3f);
        for (int k = 0; k < 6; k++) {
            r.cur[k] = new Vector(base.getX(), base.getY() + 1.0, base.getZ());
            ItemDisplay d = c.keep(Fx.item(base.clone().add(0, 1.0, 0), new ItemStack(Seal.values()[k].item), 0.1f), 0);
            d.setBillboard(Display.Billboard.CENTER);
            V.smooth(d, 2, 2);
            r.disp[k] = d;
        }
        c.during(2, i -> tickRite(r, i));
    }

    /** Index of the seal under the crosshair (or -1); tOut[0] = distance along the ray. */
    private int hovered(Rite r, double[] tOut) {
        Vector eye = r.p.getEyeLocation().toVector();
        Vector dir = r.p.getEyeLocation().getDirection().normalize();
        int hv = -1;
        double best = Double.MAX_VALUE;
        for (int k = 0; k < 6; k++) {
            if (r.gone[k] || r.cur[k] == null) continue;
            Vector v = r.cur[k].clone().subtract(eye);
            double t = v.dot(dir);
            if (t < 0.3) continue;
            double perp2 = v.lengthSquared() - t * t;
            double rad = k == r.selected ? 0.55 : 0.62;
            if (perp2 <= rad * rad && t < best) { best = t; hv = k; }
        }
        if (tOut != null) tOut[0] = best;
        return hv;
    }

    /**
     * The five free seals circle you at hip height, below the eye line, so they never block what is straight ahead (look
     * down to aim at one). The selected seal floats above your head instead. The seal under the crosshair grows.
     */
    private void tickRite(Rite r, int i) {
        Player p = r.p;
        r.spin += 0.1;
        Location base = p.getLocation();
        World w = base.getWorld();
        int hv = hovered(r, null);
        if (hv != r.hover) {
            r.hover = hv;
            if (hv >= 0) p.playSound(p.getLocation(), "minecraft:block.amethyst_block.chime", 0.5f, 1.6f);
        }
        for (int k = 0; k < 6; k++) {
            if (r.gone[k] || r.disp[k] == null) continue;
            Vector goal;
            if (k == r.selected) {
                goal = new Vector(base.getX(), base.getY() + 2.5 + Math.sin(r.spin * 2) * 0.08, base.getZ());
            } else {
                double a = r.spin + k * Math.PI / 3;
                goal = new Vector(base.getX() + Math.cos(a) * ORBIT,
                        base.getY() + 0.55 + 0.3 * (k % 2) + Math.sin(r.spin * 1.5 + k) * 0.08,
                        base.getZ() + Math.sin(a) * ORBIT);
            }
            r.cur[k].add(goal.subtract(r.cur[k]).multiply(0.45));        // glide there: picking / dropping a seal is smooth
            Location at = r.cur[k].toLocation(w);
            Fx.mv(r.disp[k], at);
            Fx.setItemYaw(r.disp[k], k == r.selected ? 0.85f : k == hv ? 1.1f : 0.6f, 0);
            if (i % 4 == 0) Fx.dust(at, V.col(Seal.values()[k].rgb), 1.0f, 1, 0.1);
        }
    }

    /** RIGHT-CLICK: a seal under the crosshair is (de)selected, otherwise the selected seal is fired at the enemy under it. */
    private void click(Rite r) {
        Ctx c = r.c;
        Player p = r.p;
        int now = Bukkit.getCurrentTick();
        if (now - r.lastClick < 4) return;                                 // one click = one action
        r.lastClick = now;

        double[] tt = new double[1];
        int hv = hovered(r, tt);
        LivingEntity foe = c.aim(FIRE_RANGE);
        double foeT = Double.MAX_VALUE;
        if (foe != null) {
            Vector eye = p.getEyeLocation().toVector();
            foeT = foe.getLocation().add(0, foe.getHeight() * 0.5, 0).toVector().subtract(eye).dot(p.getEyeLocation().getDirection());
        }
        // a seal hangs within a few blocks of you: it wins whenever it is nearer along the ray than the enemy
        if (hv >= 0 && (foe == null || tt[0] <= foeT)) { select(r, hv); return; }
        if (foe == null) { c.msg("Right-click a seal to select it, then right-click an enemy to fire it."); return; }
        if (r.selected < 0) { c.msg("Select a seal first: right-click one of the orbiting seals."); return; }
        fire(r, r.selected, foe);
    }

    private void select(Rite r, int k) {
        Player p = r.p;
        if (k == r.selected) return;                                       // already chosen: nothing is consumed
        boolean swap = r.selected >= 0;
        r.selected = k;                                                    // the previous one simply rejoins the orbit
        Seal s = Seal.values()[k];
        p.playSound(p.getLocation(), "minecraft:block.beacon.power_select", 0.8f, swap ? 1.6f : 1.3f);
        p.sendMessage(Component.text("✦ Seal of " + s.label + " ready - right-click an enemy to fire it.", NamedTextColor.AQUA));
    }

    private void fire(Rite r, int k, LivingEntity foe) {
        Ctx c = r.c;
        Player p = r.p;
        final UUID id = c.id();
        Seal s = Seal.values()[k];
        Location start = r.cur[k].toLocation(p.getWorld());
        r.selected = -1;
        r.gone[k] = true;                                                  // fired seals never come back
        r.fired++;
        Fx.rm(r.disp[k]);
        r.disp[k] = null;

        ItemDisplay d = Fx.item(start, new ItemStack(s.item), 0.9f);       // not tracked by the ultimate: it may end mid-flight
        V.smooth(d, 1, 1);
        Vector dir = foe.getLocation().add(0, foe.getHeight() * 0.55, 0).toVector().subtract(start.toVector());
        if (dir.lengthSquared() < 1e-4) dir = p.getEyeLocation().getDirection();
        final Flight f = new Flight(c, s, foe, d, start, dir.normalize());
        flights.computeIfAbsent(id, x -> new ArrayList<>()).add(f);
        c.sfx(start, "minecraft:entity.evoker.cast_spell", 1.2f, 1.6f);
        c.sfx(start, "minecraft:entity.firework_rocket.launch", 1.0f, 1.4f);

        f.task = new BukkitRunnable() {
            int n = 0;
            @Override public void run() {
                n++;
                if (n > 40 || !p.isOnline() || !f.d.isValid()) { burst(f, false); return; }
                boolean alive = f.foe.isValid() && !f.foe.isDead() && f.foe.getWorld() == f.pos.getWorld();
                if (alive) {
                    Vector want = f.foe.getLocation().add(0, f.foe.getHeight() * 0.55, 0).toVector().subtract(f.pos.toVector());
                    if (want.lengthSquared() > 1e-4) f.dir = f.dir.clone().multiply(0.65).add(want.normalize().multiply(0.35)).normalize();   // light homing
                }
                RayTraceResult br = f.pos.getWorld().rayTraceBlocks(f.pos, f.dir, SPEED, FluidCollisionMode.NEVER, true);
                if (br != null && br.getHitPosition() != null) {            // a wall stops it: it pops, nothing is applied
                    f.pos = br.getHitPosition().toLocation(f.pos.getWorld());
                    burst(f, false);
                    return;
                }
                f.pos.add(f.dir.clone().multiply(SPEED));
                Fx.mv(f.d, f.pos);
                Fx.setItemYaw(f.d, 0.9f, n * 1.1);                        // fast spin
                Fx.dust(f.pos, V.col(f.seal.rgb), 1.2f, 3, 0.08);
                if (n % 2 == 0) Fx.p(f.pos, Particle.END_ROD, 1, 0.05, 0.01);
                if (alive) {
                    Location ch = f.foe.getLocation().add(0, f.foe.getHeight() * 0.5, 0);
                    double reach = f.foe.getWidth() / 2 + 0.7;
                    if (ch.distanceSquared(f.pos) <= reach * reach + f.foe.getHeight() * f.foe.getHeight() * 0.1) burst(f, true);
                }
            }
        }.runTaskTimer(pl, 1L, 1L);

        if (r.fired >= 6) Bukkit.getScheduler().runTask(pl, () -> pl.ults.end(id));       // all six fired: the ultimate ends
    }

    /** The small, damage-free explosion; on a hit it also pushes the foe a little and applies the effect. */
    private void burst(Flight f, boolean hit) {
        if (f.task != null) f.task.cancel();
        Fx.rm(f.d);
        for (List<Flight> l : flights.values()) l.remove(f);
        Location at = f.pos;
        World w = at.getWorld();
        w.spawnParticle(Particle.EXPLOSION, at, 1, 0, 0, 0, 0);
        Fx.burst(at, V.col(f.seal.rgb), 30, 0.4);
        w.playSound(at, "minecraft:entity.generic.explode", 0.7f, 1.6f);
        w.playSound(at, "minecraft:block.amethyst_block.break", 1.2f, 0.9f);
        V.ringRgb(f.c, at, 0.3, 1.8, 6, f.seal.rgb);
        if (!hit || !f.foe.isValid() || f.foe.isDead()) return;
        f.c.push(f.foe, Fx.away(at, f.foe.getLocation()).multiply(0.45).setY(0.28));     // slight knockback, no damage at all
        apply(f.c, f.foe, f.seal);
    }

    // ===================================================================================== effects
    /** Put one seal's effect on a victim and show its trim over their head. Re-applying the same seal replaces it. */
    private void apply(Ctx c, LivingEntity v, Seal s) {
        if (v == null || !v.isValid() || v.isDead()) return;
        final UUID vid = v.getUniqueId();
        clearHex(vid, s, false);
        final int ticks = c.tk(s.seconds);
        final Hex h = new Hex(v, s, c.id(), Bukkit.getCurrentTick() + ticks);
        hexes.computeIfAbsent(vid, x -> new EnumMap<>(Seal.class)).put(s, h);
        String what = s.blurb;
        switch (s) {
            case SPIRE -> {
                int n = unravelGear(v);
                what = n > 0 ? "the enchantments on their " + lastCategory + " weaken" : "they have no enchanted gear left to unravel";
            }
            case VEX -> pl.status.set(vid, "vex", ticks, VEX_MULT);
            case WARD -> pl.status.set(vid, "ward", ticks, 1);
            case SILENCE -> pl.status.set(vid, "silence", ticks, 1);
            case TIDE -> {
                modify(v, Attribute.MOVEMENT_SPEED, TIDE_SPEED);
                modify(v, Attribute.JUMP_STRENGTH, TIDE_JUMP);
            }
            case EYE -> pl.status.set(vid, "nocrit", ticks, 1);
        }
        tell(v, "✦ Seal of " + s.label + ": " + s.blurb.replace("they", "you").replace("their", "your") + " for " + (ticks / 20) + "s.", NamedTextColor.LIGHT_PURPLE);
        if (c.p.isOnline()) c.p.sendMessage(Component.text("✦ Seal of " + s.label + " hit " + v.getName() + ": " + what + ".", NamedTextColor.AQUA));

        h.mark = Fx.item(Mark.head(v, 0.7), new ItemStack(s.item), 0.75f);           // the trim above their head
        h.mark.setBillboard(Display.Billboard.CENTER);
        V.smooth(h.mark, 2, 2);
        Location at = Mark.head(v, 0.3);
        V.ringRgb(c, v.getLocation(), 0.4, 1.9, 6, s.rgb);
        Fx.burst(at, V.col(s.rgb), 14, 0.4);
        h.task = new BukkitRunnable() {
            int i = 0;
            @Override public void run() {
                i++;
                if (!v.isValid() || v.isDead() || Bukkit.getCurrentTick() >= h.until) { clearHex(vid, s, true); return; }
                Fx.mv(h.mark, Mark.head(v, 0.7 + Math.sin(i * 0.4) * 0.06));
                if (i % 6 == 0) Fx.dust(Mark.head(v, 0.45), V.col(s.rgb), 1.0f, 2, 0.15);
            }
        }.runTaskTimer(pl, 2L, 2L);
    }

    private void clearHex(UUID vid, Seal s, boolean natural) {
        Map<Seal, Hex> m = hexes.get(vid);
        if (m == null) return;
        Hex h = m.remove(s);
        if (m.isEmpty()) hexes.remove(vid);
        if (h == null) return;
        if (h.task != null) h.task.cancel();
        Fx.rm(h.mark);
        switch (s) {
            case SPIRE -> restoreEntity(h.victim);
            case VEX -> pl.status.remove(vid, "vex");
            case WARD -> pl.status.remove(vid, "ward");
            case SILENCE -> pl.status.remove(vid, "silence");
            case TIDE -> {
                unmodify(h.victim, Attribute.MOVEMENT_SPEED);
                unmodify(h.victim, Attribute.JUMP_STRENGTH);
            }
            case EYE -> pl.status.remove(vid, "nocrit");
        }
        if (natural) tell(h.victim, "✦ The Seal of " + s.label + " fades.", NamedTextColor.GRAY);
    }

    private void clearAll(UUID vid) {
        Map<Seal, Hex> m = hexes.get(vid);
        if (m == null) return;
        for (Seal s : new ArrayList<>(m.keySet())) clearHex(vid, s, false);
    }

    /** The caster died / left: their effects on others and their seals in flight are cancelled. */
    private void casterGone(UUID caster) {
        for (UUID vid : new ArrayList<>(hexes.keySet())) {
            Map<Seal, Hex> m = hexes.get(vid);
            if (m == null) continue;
            for (Seal s : new ArrayList<>(m.keySet())) {
                Hex h = m.get(s);
                if (h != null && h.caster.equals(caster)) clearHex(vid, s, false);
            }
        }
        List<Flight> fl = flights.remove(caster);
        if (fl != null) for (Flight f : new ArrayList<>(fl)) { if (f.task != null) f.task.cancel(); Fx.rm(f.d); }
    }

    private void modify(LivingEntity e, Attribute a, double amount) {
        AttributeInstance i = e.getAttribute(a);
        if (i == null) return;
        i.removeModifier(kTide);
        i.addTransientModifier(new AttributeModifier(kTide, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private void unmodify(LivingEntity e, Attribute a) {
        AttributeInstance i = e.getAttribute(a);
        if (i != null) i.removeModifier(kTide);
    }

    // ===================================================================================== enchantment unravelling
    private String lastCategory = "armour";

    private record Slot(Supplier<ItemStack> get, Consumer<ItemStack> set) { }

    static boolean isArmour(Material m) {
        String n = m.name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS") || m == Material.ELYTRA;
    }

    static boolean isWeaponOrTool(Material m) {
        String n = m.name();
        return n.endsWith("_SWORD") || n.endsWith("_AXE") || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
                || n.endsWith("_SPEAR") || m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT || m == Material.MACE
                || m == Material.FISHING_ROD || m == Material.SHEARS || m == Material.FLINT_AND_STEEL;
    }

    /** Armour = the four worn pieces; weapons / tools = everything of that kind in the inventory (so a spare cannot dodge it). */
    private List<Slot> slots(LivingEntity v, boolean armour) {
        List<Slot> out = new ArrayList<>();
        if (v instanceof Player p) {
            final PlayerInventory inv = p.getInventory();
            int from = armour ? 36 : 0, to = armour ? 39 : 40;
            for (int i = from; i <= to; i++) {
                if (!armour && i >= 36 && i <= 39) continue;
                final int k = i;
                out.add(new Slot(() -> inv.getItem(k), it -> inv.setItem(k, it)));
            }
        } else {
            final EntityEquipment eq = v.getEquipment();
            if (eq == null) return out;
            EquipmentSlot[] ss = armour
                    ? new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}
                    : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};
            for (EquipmentSlot es : ss) out.add(new Slot(() -> eq.getItem(es), it -> eq.setItem(es, it)));
        }
        return out;
    }

    private boolean eligible(ItemStack it, boolean armour) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return false;
        if (armour ? !isArmour(it.getType()) : !isWeaponOrTool(it.getType())) return false;
        if (stamped(it) || pl.paragon.stamped(it)) return false;          // never fight another temporary enchantment system
        for (Enchantment e : it.getEnchantments().keySet()) if (!e.isCursed()) return true;
        return false;
    }

    private boolean hasGear(LivingEntity v, boolean armour) {
        for (Slot s : slots(v, armour)) if (eligible(s.get().get(), armour)) return true;
        return false;
    }

    /** Pick ARMOUR or WEAPONS/TOOLS at random (never both) among the categories that have something to unravel. */
    private int unravelGear(LivingEntity v) {
        List<Boolean> cats = new ArrayList<>();
        if (hasGear(v, true)) cats.add(true);
        if (hasGear(v, false)) cats.add(false);
        if (cats.isEmpty()) return 0;
        boolean armour = cats.get(rnd.nextInt(cats.size()));
        lastCategory = armour ? "armour" : "weapons and tools";
        int n = 0;
        for (Slot s : slots(v, armour)) {
            ItemStack it = s.get().get();
            if (eligible(it, armour) && reduce(it)) { s.set().accept(it); n++; }
        }
        return n;
    }

    private static String enc(Enchantment e, int from, int to) { return e.getKey().asString() + "=" + from + ">" + to + ";"; }

    /** Take {@link #UNRAVEL} levels off every (non-curse) enchantment and write the original levels into the item. */
    private boolean reduce(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Enchantment, Integer> e : it.getEnchantments().entrySet()) {
            if (e.getKey().isCursed()) continue;
            int from = e.getValue(), to = Math.max(0, from - UNRAVEL);
            if (to == from) continue;
            if (to <= 0) m.removeEnchant(e.getKey()); else m.addEnchant(e.getKey(), to, true);
            sb.append(enc(e.getKey(), from, to));
        }
        if (sb.length() == 0) return false;
        m.getPersistentDataContainer().set(kOrig, PersistentDataType.STRING, sb.toString());
        it.setItemMeta(m);
        return true;
    }

    boolean stamped(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(kOrig, PersistentDataType.STRING);
    }

    /**
     * Put one item's enchantments back. An enchantment that is still at its reduced level goes back to the original; one that
     * was raised meanwhile (an Imbue, an anvil) keeps the raise on top of the original; one that was removed stays removed.
     */
    boolean restore(ItemStack it) {
        if (!stamped(it)) return false;
        ItemMeta m = it.getItemMeta();
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        String data = pdc.get(kOrig, PersistentDataType.STRING);
        if (data != null) {
            for (String part : data.split(";")) {
                int eq = part.lastIndexOf('='), gt = part.lastIndexOf('>');
                if (eq < 1 || gt < eq) continue;
                try {
                    NamespacedKey k = NamespacedKey.fromString(part.substring(0, eq));
                    Enchantment e = k == null ? null : Registry.ENCHANTMENT.get(k);
                    if (e == null) continue;
                    int from = Integer.parseInt(part.substring(eq + 1, gt)), to = Integer.parseInt(part.substring(gt + 1));
                    int cur = m.getEnchantLevel(e);
                    if (cur == to) m.addEnchant(e, from, true);
                    else if (to == 0) m.addEnchant(e, Math.max(cur, from), true);
                    else if (cur > to) m.addEnchant(e, cur + (from - to), true);
                } catch (NumberFormatException ignored) { }
            }
        }
        pdc.remove(kOrig);
        it.setItemMeta(m);
        return true;
    }

    private int restoreInv(Inventory inv) {
        int n = 0;
        ItemStack[] all = inv.getContents();
        for (int i = 0; i < all.length; i++) {
            if (restore(all[i])) { inv.setItem(i, all[i]); n++; }
        }
        return n;
    }

    /** Restore everything of this entity that is still unravelled (inventory, cursor, open grid, ender chest, equipment). */
    int restoreEntity(LivingEntity v) {
        int n = 0;
        if (v instanceof Player p) {
            n += restoreInv(p.getInventory());
            ItemStack cur = p.getItemOnCursor();
            if (restore(cur)) { p.setItemOnCursor(cur); n++; }
            Inventory top = p.getOpenInventory().getTopInventory();
            if (top.getType() != InventoryType.CRAFTING) n += restoreInv(top);
            n += restoreInv(p.getEnderChest());
        } else {
            EntityEquipment eq = v.getEquipment();
            if (eq != null) {
                for (EquipmentSlot es : EquipmentSlot.values()) {
                    try {
                        ItemStack it = eq.getItem(es);
                        if (restore(it)) { eq.setItem(es, it); n++; }
                    } catch (Throwable ignored) { }
                }
            }
        }
        return n;
    }

    /** Safety net (called on join): a crash in the middle of an Unravel must never leave weakened gear behind. */
    public void sweep(Player p) { restoreEntity(p); }

    // ===================================================================================== effect enforcement
    /** Ward: the hotbar cannot be switched. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        if (!pl.status.has(e.getPlayer().getUniqueId(), "ward")) return;
        e.setCancelled(true);
        pl.err(e.getPlayer(), "The Seal of Ward locks your hotbar!");
    }

    /** Eye: critical hits are turned back into normal hits. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player att) || !pl.status.has(att.getUniqueId(), "nocrit")) return;
        if (e.isCritical()) e.setDamage(e.getDamage() / 1.5);
    }

    // ===================================================================================== protecting unravelled items
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!stamped(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        pl.err(e.getPlayer(), "Unravelled items cannot be dropped until the seal fades.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        ItemStack st = e.getItem().getItemStack();
        if (restore(st)) e.getItem().setItemStack(st);                    // a stray unravelled item is whole again the moment it is picked up
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (hexes.isEmpty() || !(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTopInventory().getType() == InventoryType.CRAFTING) return;
        boolean hit = stamped(e.getCurrentItem()) || stamped(e.getCursor());
        if (!hit && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) hit = stamped(p.getInventory().getItem(e.getHotbarButton()));
        if (!hit && e.getClick() == ClickType.SWAP_OFFHAND) hit = stamped(p.getInventory().getItemInOffHand());
        if (hit) {
            e.setCancelled(true);
            pl.err(p, "Unravelled items cannot be moved while a container is open.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        if (hexes.isEmpty() || e.getView().getTopInventory().getType() == InventoryType.CRAFTING || !stamped(e.getOldCursor())) return;
        int size = e.getView().getTopInventory().getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < size) { e.setCancelled(true); return; }
        }
    }

    // ===================================================================================== cleanup
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        UUID id = v.getUniqueId();
        clearAll(id);
        restoreEntity(v);
        for (ItemStack it : e.getDrops()) restore(it);                    // the dropped copies are whole too
        casterGone(id);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMobDeath(EntityDeathEvent e) {
        clearAll(e.getEntity().getUniqueId());
        restoreEntity(e.getEntity());
        for (ItemStack it : e.getDrops()) restore(it);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        clearAll(id);
        restoreEntity(p);
        casterGone(id);
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(flights.keySet())) casterGone(id);
        for (UUID vid : new ArrayList<>(hexes.keySet())) clearAll(vid);
        rites.clear();
    }
}

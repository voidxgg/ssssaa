package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * THE PARAGON (P) - purple / amethyst.
 *
 * <p>Normal - IMBUE: pick an item, then pick a vanilla enchantment; each click raises it by ONE level for 2/3/4/5/6
 * experience levels and never past the vanilla maximum.
 *
 * <p>Ultimate - GRANDMASTER'S FORGE: choose Armour Ascension or Arsenal Ascension. Every enchantment on the chosen
 * gear goes up one level (past the vanilla maximum) for the ultimate's duration. The original enchantments are
 * written into the item itself (persistent data), so the exact original state is restored when the forge ends,
 * the owner dies or disconnects, the ultimate is interrupted, the server restarts - and wherever the item was moved.
 */
public final class Paragon implements Listener {
    static final int AMETHYST = 0xAA00FF;
    private static final TextColor LILAC = TextColor.color(0xD1A3FF);
    private static final TextColor VIOLET = TextColor.color(0xB388FF);
    private static final int STAGE_ITEMS = 0, STAGE_ENCH = 1, STAGE_CHOICE = 2;
    private static final int SLOT_BACK = 45, SLOT_INFO = 49, SLOT_CLOSE = 53;

    private final Soulbound pl;
    private final NamespacedKey kOrig, kUntil, kOwner;
    private final Random rnd = new Random();

    /** open menus, one per player */
    private final Map<UUID, Session> sessions = new HashMap<>();
    /** owner -> when (ms) the running Grandmaster's Forge ends */
    private final Map<UUID, Long> forged = new HashMap<>();
    /** the option chosen in the forge menu, handed to the ultimate that starts right after */
    private final Map<UUID, Integer> pendingMode = new HashMap<>();
    /** forged tridents that were thrown (they are not in an inventory when the forge ends) */
    private final Map<UUID, Set<UUID>> thrown = new HashMap<>();
    private final Map<UUID, Long> clickGate = new HashMap<>();

    public Paragon(Soulbound pl) {
        this.pl = pl;
        kOrig = new NamespacedKey(pl, "paragon_original");
        kUntil = new NamespacedKey(pl, "paragon_until");
        kOwner = new NamespacedKey(pl, "paragon_owner");
    }

    // ===================================================================================== menu state
    private static final class Session {
        final UUID owner;
        final Ctx ctx;
        final boolean ultimate;
        boolean done;        // Imbue: at least one upgrade was bought / Forge: an option was chosen
        boolean switching;   // true while the next menu is being opened (the close of the old one is not a cancel)
        int slot = -1;       // Imbue: inventory slot of the chosen item
        Session(Ctx c, boolean ultimate) { this.owner = c.id(); this.ctx = c; this.ultimate = ultimate; }
    }

    private static final class Gui implements InventoryHolder {
        final Session s;
        final int stage;
        Inventory inv;
        final Map<Integer, Integer> map = new HashMap<>();   // menu slot -> inventory slot (items) / list index (enchantments)
        List<Enchantment> enchs = new ArrayList<>();
        Gui(Session s, int stage) { this.s = s; this.stage = stage; }
        @Override public Inventory getInventory() { return inv; }
    }

    public boolean choosing(UUID id) {
        Session s = sessions.get(id);
        return s != null && s.ultimate;
    }

    // ===================================================================================== costs and rules
    /** Experience levels for raising an enchantment TO {@code nextLevel}: I = 2, II = 3, III = 4, IV = 5, V and up = 6. */
    static int cost(int nextLevel) {
        return nextLevel <= 1 ? 2 : nextLevel == 2 ? 3 : nextLevel == 3 ? 4 : nextLevel == 4 ? 5 : 6;
    }

    static boolean isArmor(Material m) {
        String n = m.name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
                || m == Material.ELYTRA;
    }

    static boolean isWeaponOrTool(Material m) {
        String n = m.name();
        return n.endsWith("_SWORD") || n.endsWith("_AXE") || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL")
                || n.endsWith("_HOE") || n.endsWith("_SPEAR")
                || m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT || m == Material.MACE
                || m == Material.FISHING_ROD || m == Material.SHEARS || m == Material.FLINT_AND_STEEL
                || m == Material.BRUSH;
    }

    private static boolean isBundleOrBox(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("BUNDLE") || n.endsWith("SHULKER_BOX");
    }

    private static boolean blank(ItemStack it) { return it == null || it.getType().isAir(); }

    /** Every non-cursed vanilla enchantment that can go on this item, sorted by name. */
    private static List<Enchantment> applicable(ItemStack it) {
        List<Enchantment> out = new ArrayList<>();
        for (Enchantment e : Registry.ENCHANTMENT) {
            if (!"minecraft".equals(e.getKey().getNamespace())) continue;
            if (e.isCursed()) continue;
            if (!e.canEnchantItem(it)) continue;
            out.add(e);
        }
        out.sort(Comparator.comparing(e -> e.getKey().getKey()));
        return out;
    }

    private static boolean eligible(ItemStack it) {
        if (blank(it)) return false;
        Material m = it.getType();
        if (!isArmor(m) && !isWeaponOrTool(m)) return false;
        return !applicable(it).isEmpty();
    }

    /** Vanilla enchantment name, translated by the client ("enchantment.minecraft.sharpness"). */
    private static Component nameOf(Enchantment e) {
        return Component.translatable("enchantment." + e.getKey().getNamespace() + "." + e.getKey().getKey());
    }

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    // ===================================================================================== item stamps (forge state)
    boolean stamped(ItemStack it) {
        if (blank(it) || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(kOwner, PersistentDataType.STRING);
    }

    private static String encode(Map<Enchantment, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Enchantment, Integer> e : m.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey().getKey().asString()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    private static Map<Enchantment, Integer> decode(String s) {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        if (s == null || s.isEmpty()) return out;
        for (String part : s.split(";")) {
            int eq = part.lastIndexOf('=');
            if (eq < 1) continue;
            try {
                NamespacedKey k = NamespacedKey.fromString(part.substring(0, eq));
                Enchantment e = k == null ? null : Registry.ENCHANTMENT.get(k);
                if (e != null) out.put(e, Integer.parseInt(part.substring(eq + 1)));
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** Raise every (non-curse) enchantment of the item in this slot by one level and remember the original state. */
    private boolean forge(Player p, int slot, long until) {
        PlayerInventory inv = p.getInventory();
        ItemStack it = inv.getItem(slot);
        if (blank(it) || stamped(it) || pl.zero.stamped(it)) return false;     // an unravelled item is left alone
        Map<Enchantment, Integer> en = it.getEnchantments();
        if (en.isEmpty()) return false;
        ItemMeta m = it.getItemMeta();
        boolean any = false;
        for (Map.Entry<Enchantment, Integer> e : en.entrySet()) {
            if (e.getKey().isCursed()) continue;
            m.addEnchant(e.getKey(), Math.min(255, e.getValue() + 1), true);
            any = true;
        }
        if (!any) return false;
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(kOrig, PersistentDataType.STRING, encode(en));
        pdc.set(kUntil, PersistentDataType.LONG, until);
        pdc.set(kOwner, PersistentDataType.STRING, p.getUniqueId().toString());
        it.setItemMeta(m);
        inv.setItem(slot, it);
        return true;
    }

    /** Put one item back to its exact original enchantments. Returns true if it was a forged item. */
    boolean restore(ItemStack it) {
        if (!stamped(it)) return false;
        ItemMeta m = it.getItemMeta();
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        Map<Enchantment, Integer> orig = decode(pdc.get(kOrig, PersistentDataType.STRING));
        for (Enchantment e : new ArrayList<>(m.getEnchants().keySet())) m.removeEnchant(e);
        for (Map.Entry<Enchantment, Integer> e : orig.entrySet()) m.addEnchant(e.getKey(), e.getValue(), true);
        pdc.remove(kOrig);
        pdc.remove(kUntil);
        pdc.remove(kOwner);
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

    /** Restore everything of this player that is still forged (inventory, cursor, open grid, ender chest, thrown tridents). */
    public int restoreAll(Player p) {
        int n = restoreInv(p.getInventory());
        ItemStack cur = p.getItemOnCursor();
        if (restore(cur)) { p.setItemOnCursor(cur); n++; }
        Inventory top = p.getOpenInventory().getTopInventory();
        if (!(top.getHolder() instanceof Gui)) n += restoreInv(top);
        n += restoreInv(p.getEnderChest());
        UUID id = p.getUniqueId();
        forged.remove(id);
        Set<UUID> ts = thrown.remove(id);
        if (ts != null) {
            for (UUID tid : ts) {
                if (Bukkit.getEntity(tid) instanceof Trident t) {
                    ItemStack is = t.getItemStack();
                    if (restore(is)) { t.setItemStack(is); n++; }
                }
            }
        }
        return n;
    }

    /** Restore forged items that no running forge owns any more (after a crash / restart, or picked up by somebody else). */
    public void sweep(Player p) {
        long now = System.currentTimeMillis();
        UUID me = p.getUniqueId();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!stamped(it)) continue;
            UUID owner = null;
            try { owner = UUID.fromString(it.getItemMeta().getPersistentDataContainer().get(kOwner, PersistentDataType.STRING)); }
            catch (Exception ignored) { }
            Long until = owner == null ? null : forged.get(owner);
            if (owner != null && owner.equals(me) && until != null && until > now) continue;      // still a live forge
            if (restore(it)) inv.setItem(i, it);
        }
        ItemStack cur = p.getItemOnCursor();
        if (stamped(cur) && restore(cur)) p.setItemOnCursor(cur);
        restoreInv(p.getEnderChest());
    }

    /** Server stop / plugin reload: nothing may stay forged. */
    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
            restoreAll(p);
        }
        sessions.clear();
        forged.clear();
        pendingMode.clear();
        thrown.clear();
    }

    public void forget(UUID id) {
        sessions.remove(id);
        pendingMode.remove(id);
        clickGate.remove(id);
    }

    // ===================================================================================== menu helpers
    private ItemStack icon(Material m, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            if (lore != null) {
                List<Component> l = new ArrayList<>();
                for (Component c : lore) l.add(c.decoration(TextDecoration.ITALIC, false));
                meta.lore(l);
            }
            meta.getPersistentDataContainer().set(pl.items.kType, PersistentDataType.STRING, "display");
        });
        return it;
    }

    private ItemStack pane(Material m) { return icon(m, Component.text(" "), null); }

    /** A copy of a real item for display only: no plugin data, marked "display", extra lore at the end. */
    private ItemStack shown(ItemStack real, List<Component> add) {
        ItemStack d = real.clone();
        d.setAmount(1);
        d.editMeta(m -> {
            PersistentDataContainer pdc = m.getPersistentDataContainer();
            for (NamespacedKey k : new ArrayList<>(pdc.getKeys())) pdc.remove(k);
            pdc.set(pl.items.kType, PersistentDataType.STRING, "display");
            List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
            for (Component c : add) lore.add(c.decoration(TextDecoration.ITALIC, false));
            m.lore(lore);
        });
        return d;
    }

    private static Component line(String text, TextColor col) { return Component.text(text, col); }

    private void frame(Inventory inv, int from, int to) {
        ItemStack a = pane(Material.PURPLE_STAINED_GLASS_PANE), b = pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = from; i < to; i++) inv.setItem(i, i % 2 == 0 ? a : b);
    }

    private Component title(String main, String sub) {
        return Component.text(main, VIOLET, TextDecoration.BOLD).append(Component.text(sub, NamedTextColor.GRAY));
    }

    private void open(Player p, Session s, Inventory inv) {
        s.switching = true;
        try { p.openInventory(inv); } finally { s.switching = false; }
        sessions.put(s.owner, s);
    }

    // ===================================================================================== IMBUE (normal ability)
    public void imbue(Ctx c) {
        Player p = c.p;
        if (sessions.containsKey(p.getUniqueId())) { c.failed = true; return; }
        Session s = new Session(c, false);
        if (!openItems(p, s)) { c.fail("You have no enchantable weapon, tool or armour piece!"); return; }
        p.playSound(p.getLocation(), "minecraft:block.enchantment_table.use", 1f, 1.1f);
    }

    private boolean openItems(Player p, Session s) {
        Gui g = new Gui(s, STAGE_ITEMS);
        Inventory inv = Bukkit.createInventory(g, 54, title("Imbue", " - choose an item"));
        g.inv = inv;
        PlayerInventory pi = p.getInventory();
        int n = 0;
        for (int i = 0; i < 41 && n < 45; i++) {          // storage, hotbar, armour, off hand
            ItemStack it = pi.getItem(i);
            if (!eligible(it)) continue;
            List<Component> add = new ArrayList<>();
            add.add(Component.empty());
            if (stamped(it)) {
                add.add(line("Forged by the Grandmaster's Forge", NamedTextColor.RED));
                add.add(line("It cannot be imbued until the forge ends.", NamedTextColor.GRAY));
            } else {
                add.add(line("Click to choose this item", LILAC));
            }
            g.map.put(n, i);
            inv.setItem(n, shown(it, add));
            n++;
        }
        if (n == 0) return false;
        frame(inv, 45, 54);
        inv.setItem(SLOT_INFO, icon(Material.EXPERIENCE_BOTTLE, Component.text("Your experience", LILAC, TextDecoration.BOLD),
                List.of(line("Levels: " + p.getLevel(), NamedTextColor.GREEN),
                        line("Costs: I = 2, II = 3, III = 4, IV = 5, V+ = 6 levels", NamedTextColor.GRAY))));
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, Component.text("Close", NamedTextColor.RED, TextDecoration.BOLD), null));
        open(p, s, inv);
        return true;
    }

    private void pickItem(Player p, Session s, int invSlot) {
        ItemStack it = p.getInventory().getItem(invSlot);
        if (!eligible(it)) { pl.err(p, "That item can no longer be imbued."); later(() -> { if (!openItems(p, s)) p.closeInventory(); }); return; }
        if (stamped(it)) { pl.err(p, "That item is forged by the Grandmaster's Forge - wait until it fades."); return; }
        s.slot = invSlot;
        later(() -> openEnchants(p, s));
    }

    private void openEnchants(Player p, Session s) {
        ItemStack real = p.getInventory().getItem(s.slot);
        if (!eligible(real) || stamped(real)) { pl.err(p, "That item can no longer be imbued."); if (!openItems(p, s)) p.closeInventory(); return; }
        Gui g = new Gui(s, STAGE_ENCH);
        g.enchs = applicable(real);
        g.inv = Bukkit.createInventory(g, 54, title("Imbue", " - choose an enchantment"));
        render(p, g, real);
        open(p, s, g.inv);
    }

    /** Fill (or refresh in place) the enchantment menu from the item as it is right now. */
    private void render(Player p, Gui g, ItemStack real) {
        Inventory inv = g.inv;
        inv.clear();
        g.map.clear();
        frame(inv, 0, 9);
        frame(inv, 45, 54);
        inv.setItem(4, shown(real, List.of()));
        boolean free = p.getGameMode() == GameMode.CREATIVE;
        for (int idx = 0; idx < g.enchs.size() && idx < 36; idx++) {
            Enchantment e = g.enchs.get(idx);
            int cur = real.getEnchantmentLevel(e), max = e.getMaxLevel(), next = cur + 1;
            Component name = nameOf(e);
            List<Component> lore = new ArrayList<>();
            Material mat;
            if (cur >= max) {
                mat = Material.BOOK;
                name = name.color(NamedTextColor.GREEN);
                lore.add(line("Level " + roman(cur) + "  (maximum)", NamedTextColor.GREEN));
            } else {
                Enchantment clash = null;
                if (cur == 0) {
                    for (Enchantment ex : real.getEnchantments().keySet()) {
                        if (!ex.equals(e) && (e.conflictsWith(ex) || ex.conflictsWith(e))) { clash = ex; break; }
                    }
                }
                if (clash != null) {
                    mat = Material.BARRIER;
                    name = name.color(NamedTextColor.RED);
                    lore.add(line("Level " + roman(cur) + " -> " + roman(next), NamedTextColor.DARK_GRAY));
                    lore.add(Component.text("Conflicts with ", NamedTextColor.RED).append(nameOf(clash)));
                } else {
                    mat = Material.ENCHANTED_BOOK;
                    int cost = cost(next);
                    boolean can = free || p.getLevel() >= cost;
                    name = name.color(LILAC);
                    lore.add(Component.text("Current level: ", NamedTextColor.GRAY).append(Component.text(cur == 0 ? "-" : roman(cur), NamedTextColor.WHITE)));
                    lore.add(Component.text("Next level: ", NamedTextColor.GRAY).append(Component.text(roman(next), NamedTextColor.WHITE)));
                    lore.add(Component.text("XP cost: ", NamedTextColor.GRAY)
                            .append(Component.text(free ? "free" : cost + " levels", can ? NamedTextColor.GREEN : NamedTextColor.RED)));
                    lore.add(Component.empty());
                    lore.add(can ? line("Click to upgrade", LILAC) : line("Not enough experience levels", NamedTextColor.RED));
                }
            }
            g.map.put(9 + idx, idx);
            inv.setItem(9 + idx, icon(mat, name.decoration(TextDecoration.BOLD, true), lore));
        }
        inv.setItem(SLOT_BACK, icon(Material.ARROW, Component.text("Back", LILAC, TextDecoration.BOLD), null));
        inv.setItem(SLOT_INFO, icon(Material.EXPERIENCE_BOTTLE, Component.text("Your experience", LILAC, TextDecoration.BOLD),
                List.of(line("Levels: " + p.getLevel(), NamedTextColor.GREEN))));
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, Component.text("Close", NamedTextColor.RED, TextDecoration.BOLD), null));
    }

    private void upgrade(Player p, Gui g, int idx) {
        Session s = g.s;
        PlayerInventory pi = p.getInventory();
        ItemStack cur = s.slot >= 0 ? pi.getItem(s.slot) : null;
        if (!eligible(cur) || stamped(cur)) { pl.err(p, "Your item changed - choose it again."); later(() -> { if (!openItems(p, s)) p.closeInventory(); }); return; }
        if (idx < 0 || idx >= g.enchs.size()) return;
        Enchantment e = g.enchs.get(idx);
        if (!e.canEnchantItem(cur)) { pl.err(p, "That enchantment no longer fits this item."); return; }
        int have = cur.getEnchantmentLevel(e), max = e.getMaxLevel();
        if (have >= max) { pl.err(p, "Already at the maximum level!"); return; }
        if (have == 0) {
            for (Enchantment ex : cur.getEnchantments().keySet()) {
                if (!ex.equals(e) && (e.conflictsWith(ex) || ex.conflictsWith(e))) { pl.err(p, "That enchantment conflicts with an existing one."); return; }
            }
        }
        int next = have + 1, cost = cost(next);
        boolean free = p.getGameMode() == GameMode.CREATIVE;
        if (!free && p.getLevel() < cost) { pl.err(p, "You need " + cost + " experience levels (you have " + p.getLevel() + ")."); return; }

        ItemStack upd = cur.clone();
        upd.addUnsafeEnchantment(e, next);                           // touches only the enchantments - lore, model, name, data stay exactly as they were
        pi.setItem(s.slot, upd);
        if (!free) p.giveExpLevels(-cost);
        s.done = true;

        Location l = p.getLocation().add(0, 1.2, 0);
        p.getWorld().spawnParticle(Particle.ENCHANT, l, 40, 0.5, 0.6, 0.5, 0.6);
        Fx.dust(l, org.bukkit.Color.fromRGB(AMETHYST), 1.6f, 14, 0.5);
        p.playSound(p.getLocation(), "minecraft:block.enchantment_table.use", 1f, 1.4f);
        p.playSound(p.getLocation(), "minecraft:entity.player.levelup", 0.6f, 1.5f);
        p.sendMessage(Component.text("✦ ", VIOLET).append(nameOf(e).color(LILAC))
                .append(Component.text(" " + roman(next), LILAC))
                .append(Component.text(free ? "" : "  (-" + cost + " levels)", NamedTextColor.GRAY)));
        render(p, g, upd);                                           // refresh the same menu in place
    }

    // ===================================================================================== GRANDMASTER'S FORGE (ultimate)
    private List<Integer> armourSlots(Player p) {
        List<Integer> out = new ArrayList<>();
        PlayerInventory pi = p.getInventory();
        for (int i = 36; i <= 39; i++) {
            ItemStack it = pi.getItem(i);
            if (!blank(it) && !it.getEnchantments().isEmpty()) out.add(i);
        }
        return out;
    }

    private List<Integer> arsenalSlots(Player p) {
        List<Integer> out = new ArrayList<>();
        PlayerInventory pi = p.getInventory();
        for (int i = 0; i <= 40; i++) {
            if (i >= 36 && i <= 39) continue;                         // equipped armour belongs to the other option
            ItemStack it = pi.getItem(i);
            if (!blank(it) && isWeaponOrTool(it.getType()) && !it.getEnchantments().isEmpty()) out.add(i);
        }
        return out;
    }

    /** The Paragon's ultimate is only started by a choice in this menu (closing it cancels everything, cooldown refunded). */
    public void chooseThenBegin(Ctx c) {
        Player p = c.p;
        UUID id = p.getUniqueId();
        if (sessions.containsKey(id)) return;
        int na = armourSlots(p).size(), nw = arsenalSlots(p).size();
        if (na == 0 && nw == 0) {
            pl.err(p, "You have no enchanted armour, weapons or tools to ascend!");
            pl.abilities.refund(id, 2);
            return;
        }
        Session s = new Session(c, true);
        Gui g = new Gui(s, STAGE_CHOICE);
        g.inv = Bukkit.createInventory(g, 27, title("Grandmaster's Forge", " - choose one"));
        frame(g.inv, 0, 27);
        g.inv.setItem(11, icon(Material.NETHERITE_CHESTPLATE, Component.text("ARMOUR ASCENSION", LILAC, TextDecoration.BOLD), List.of(
                line("Every enchantment on your four equipped", NamedTextColor.GRAY),
                line("armour pieces rises by ONE level.", NamedTextColor.GRAY),
                Component.empty(),
                na > 0 ? line("Enchanted pieces equipped: " + na, NamedTextColor.GREEN) : line("No enchanted armour equipped", NamedTextColor.RED),
                line("Lasts " + (pl.ults.totalFor(c) / 20) + " seconds, then everything is restored.", NamedTextColor.DARK_GRAY))));
        g.inv.setItem(15, icon(Material.NETHERITE_SWORD, Component.text("ARSENAL ASCENSION", LILAC, TextDecoration.BOLD), List.of(
                line("Every enchantment on every weapon and tool", NamedTextColor.GRAY),
                line("in your inventory rises by ONE level.", NamedTextColor.GRAY),
                Component.empty(),
                nw > 0 ? line("Enchanted weapons / tools: " + nw, NamedTextColor.GREEN) : line("No enchanted weapons or tools", NamedTextColor.RED),
                line("Lasts " + (pl.ults.totalFor(c) / 20) + " seconds, then everything is restored.", NamedTextColor.DARK_GRAY))));
        open(p, s, g.inv);
        p.playSound(p.getLocation(), "minecraft:block.smithing_table.use", 1f, 0.7f);
    }

    private void choose(Player p, Gui g, int mode) {
        Session s = g.s;
        if (s.done) return;
        if ((mode == 0 ? armourSlots(p) : arsenalSlots(p)).isEmpty()) {
            pl.err(p, mode == 0 ? "No enchanted armour is equipped!" : "You carry no enchanted weapons or tools!");
            return;
        }
        s.done = true;
        pendingMode.put(s.owner, mode);
        later(() -> {
            sessions.remove(s.owner);
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
            if (!p.isOnline() || p.isDead()) { pendingMode.remove(s.owner); pl.abilities.refund(s.owner, 2); return; }
            pl.ults.begin(s.ctx);
        });
    }

    /** Runs inside Ultimates.begin: apply the chosen ascension and set up the effects. */
    public void ultimate(Ctx c) {
        Player p = c.p;
        UUID id = p.getUniqueId();
        Integer mode = pendingMode.remove(id);
        if (mode == null) {                                           // only reachable through the menu; never start without a choice
            pl.err(p, "Choose Armour Ascension or Arsenal Ascension in the forge menu.");
            pl.abilities.refund(id, 2);
            pl.ults.end(id);
            return;
        }
        restoreAll(p);                                                // never stack on a forge that is somehow still running
        c.onEnd(() -> end(c));                                        // registered first: whatever happens next, the gear gets restored
        final int tot = c.ult.total;
        final long until = System.currentTimeMillis() + tot * 50L;
        List<Integer> slots = mode == 0 ? armourSlots(p) : arsenalSlots(p);
        int n = 0;
        for (int sl : slots) if (forge(p, sl, until)) n++;
        forged.put(id, until);
        p.sendMessage(Component.text("⚒ ", VIOLET)
                .append(Component.text(mode == 0 ? "Armour Ascension" : "Arsenal Ascension", LILAC, TextDecoration.BOLD))
                .append(Component.text(": " + n + " item" + (n == 1 ? "" : "s") + " forged one level higher for " + (tot / 20) + " seconds.", NamedTextColor.GRAY)));
        effects(c, mode, slots);
    }

    private void end(Ctx c) {
        Player p = c.p;
        int n = restoreAll(p);
        if (p.isOnline() && n > 0) {
            p.playSound(p.getLocation(), "minecraft:block.anvil.destroy", 0.8f, 1.4f);
            p.sendMessage(Component.text("⚒ The forge fades - your gear is back to normal.", NamedTextColor.GRAY));
        }
    }

    // ------------------------------------------------------------------------------------- visuals
    private void converge(Location at, int n, double reach) {
        for (int k = 0; k < n; k++) {
            double a = rnd.nextDouble() * Math.PI * 2, h = (rnd.nextDouble() - 0.3) * reach;
            at.getWorld().spawnParticle(Particle.ENCHANT, at, 0, Math.cos(a) * reach, h, Math.sin(a) * reach, 1.0);
        }
    }

    private void effects(Ctx c, int mode, List<Integer> slots) {
        Location l0 = c.loc();
        l0.setY(Ctx.groundY(l0) + 0.1);
        c.sfx(l0, "minecraft:block.anvil.use", 1.8f, 0.6f);
        c.later(4, () -> c.sfx(c.loc(), "minecraft:block.smithing_table.use", 1.6f, 0.6f));
        c.later(7, () -> {
            c.sfx(c.loc(), "minecraft:block.anvil.land", 1.4f, 0.7f);
            c.sfx(c.loc(), "minecraft:block.amethyst_block.resonate", 2f, 0.7f);
            Fx.burst(c.loc().add(0, 1, 0), c.col, 50, 0.7);
        });
        V.sigil(c, l0, 3.8, 70, AMETHYST);                                    // the forging circle pops open under you
        V.shock(c, l0, c.r(9), 12, Material.PURPLE_CONCRETE, 0.4f);           // forging impact
        V.ringRgb(c, l0, 4.0, 1.0, 14, 0xD1A3FF);                             // ... and a second ring collapsing inwards

        final List<BlockDisplay> floor = V.ringStatic(c, l0, new Vector(0, 1, 0), 2.7, 1, 0.1f, Material.PURPLE_CONCRETE, 0);
        final TextDisplay crown = c.keep(Fx.icon(c.loc().add(0, 2.6, 0), Fx.ICON_PARAGON, 1.7f), 0);   // Paragon crown over your head
        V.smooth(crown, 2, 2);
        c.repeat(2, 12, i -> {                                                // enchanting glyphs rush in on the forged gear
            for (int k = 0; k < 4; k++) gearGlow(c, mode, k, 1.8);
        });
        c.during(2, i -> {
            Location me = c.loc();
            Fx.mv(crown, me.clone().add(0, 2.6 + Math.sin(i * 0.15) * 0.08, 0));
            Location g = me.clone();
            g.setY(Ctx.groundY(g) + 0.1);
            V.placeRing(floor, g, new Vector(0, 1, 0), 2.7 + Math.sin(i * 0.1) * 0.12, 0.1f);
            Location mid = me.clone().add(0, 1, 0);
            if (i % 5 == 0) {
                for (int k = 0; k < 3; k++) gearGlow(c, mode, rnd.nextInt(4), 1.3);
                Fx.dust(mid, c.col, 1.6f, 6, 0.9);
            }
        });
    }

    /** Enchant glyphs converging on the equipment that was forged (armour: head..feet, arsenal: hands and the weapon belt). */
    private void gearGlow(Ctx c, int mode, int part, double reach) {
        Location me = c.loc();
        double[] y = mode == 0 ? new double[]{1.8, 1.25, 0.7, 0.15} : new double[]{1.1, 1.0, 0.8, 1.4};
        double[] side = mode == 0 ? new double[]{0, 0, 0, 0} : new double[]{0.45, -0.45, 0.0, 0.0};
        Vector f = me.getDirection().setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        f.normalize();
        Vector sideV = new Vector(-f.getZ(), 0, f.getX()).multiply(side[part % 4]);
        converge(me.clone().add(0, y[part % 4], 0).add(sideV), 2, reach);
    }

    // ===================================================================================== menu clicks
    private void later(Runnable r) { Bukkit.getScheduler().runTask(pl, r); }

    private void guiClick(InventoryClickEvent e, Gui g) {
        e.setCancelled(true);                                         // nothing can ever be taken out of, or put into, these menus
        if (!(e.getWhoClicked() instanceof Player p) || !p.getUniqueId().equals(g.s.owner)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
        long now = System.currentTimeMillis();
        Long last = clickGate.get(g.s.owner);
        if (last != null && now - last < 150) return;                 // one click = one action
        clickGate.put(g.s.owner, now);
        int slot = e.getSlot();
        if (g.stage == STAGE_CHOICE) {
            if (slot == 11) choose(p, g, 0);
            else if (slot == 15) choose(p, g, 1);
            return;
        }
        if (slot == SLOT_CLOSE) { later(p::closeInventory); return; }
        if (g.stage == STAGE_ENCH && slot == SLOT_BACK) { later(() -> { if (!openItems(p, g.s)) p.closeInventory(); }); return; }
        Integer v = g.map.get(slot);
        if (v == null) return;
        if (g.stage == STAGE_ITEMS) pickItem(p, g.s, v);
        else upgrade(p, g, v);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof Gui g) { guiClick(e, g); return; }
        if (e.isCancelled() || !(e.getWhoClicked() instanceof Player p)) return;
        ItemStack cur = e.getCurrentItem(), cursor = e.getCursor();
        // a forged item may not be tucked into a bundle / shulker box (it could not be restored there)
        if ((isBundleOrBox(cursor) && stamped(cur)) || (isBundleOrBox(cur) && stamped(cursor))) {
            e.setCancelled(true);
            return;
        }
        if (forged.isEmpty() || top.getType() == InventoryType.CRAFTING) return;
        // any chest / anvil / grindstone / ... is open: forged items stay in the player's own inventory
        boolean hit = stamped(cur) || stamped(cursor);
        if (!hit && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) hit = stamped(p.getInventory().getItem(e.getHotbarButton()));
        if (!hit && e.getClick() == ClickType.SWAP_OFFHAND) hit = stamped(p.getInventory().getItemInOffHand());
        if (hit) {
            e.setCancelled(true);
            pl.err(p, "Forged items cannot be moved while a container is open.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof Gui) { e.setCancelled(true); return; }
        if (forged.isEmpty() || top.getType() == InventoryType.CRAFTING || !stamped(e.getOldCursor())) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) { e.setCancelled(true); return; }
        }
    }

    /** Creative mode can copy items out of any menu: not out of ours. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCreative(InventoryCreativeEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui g)) return;
        Session s = g.s;
        if (s.switching) return;                                      // just moving on to the next menu
        sessions.remove(s.owner, s);
        if (s.done) return;
        pl.abilities.refund(s.owner, s.ultimate ? 2 : 1);             // closed without doing anything: nothing is spent
        if (s.ultimate && e.getPlayer() instanceof Player p) {
            p.sendMessage(Component.text("⚒ Grandmaster's Forge cancelled - nothing was spent.", NamedTextColor.GRAY));
        }
    }

    // ===================================================================================== keeping forged gear safe
    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent e) {
        for (ItemStack it : e.getDrops()) restore(it);                // dropped gear is never left upgraded
        for (ItemStack it : e.getItemsToKeep()) restore(it);
        restoreAll(e.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!stamped(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        pl.err(e.getPlayer(), "Forged items cannot be dropped until the forge ends.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        if (forged.isEmpty()) return;
        Entity en = e.getRightClicked();
        if (!(en instanceof ItemFrame || en instanceof ArmorStand || en instanceof Allay)) return;
        if (stamped(e.getPlayer().getInventory().getItem(e.getHand()))) {
            e.setCancelled(true);
            pl.err(e.getPlayer(), "Forged items cannot be given away until the forge ends.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onStand(PlayerArmorStandManipulateEvent e) {
        if (stamped(e.getPlayerItem())) e.setCancelled(true);
    }

    @EventHandler
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof Trident t) || !(t.getShooter() instanceof Player p)) return;
        if (stamped(t.getItemStack())) thrown.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(t.getUniqueId());
    }

    @EventHandler
    public void onPickupArrow(PlayerPickupArrowEvent e) {
        if (e.getArrow() instanceof Trident t && stamped(t.getItemStack())) sweepLater(e.getPlayer());
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && stamped(e.getItem().getItemStack())) sweepLater(p);
    }

    private void sweepLater(Player p) {
        Bukkit.getScheduler().runTask(pl, () -> { if (p.isOnline()) sweep(p); });
    }
}

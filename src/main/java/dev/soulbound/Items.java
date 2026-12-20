package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Builds and identifies every custom item (soul relic, blade, GUI items). */
public final class Items {
    private final MiniMessage mm = MiniMessage.miniMessage();
    public final NamespacedKey kType;
    public final NamespacedKey kLetter;

    public Items(Soulbound pl) {
        this.kType = new NamespacedKey(pl, "stype");
        this.kLetter = new NamespacedKey(pl, "sletter");
    }

    private Component t(String s) {
        return mm.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    private void model(ItemMeta m, String id) {
        NamespacedKey k = NamespacedKey.fromString("soulbound:" + id);
        if (k != null) m.setItemModel(k);
    }

    private ItemStack finish(ItemStack it, ItemMeta m, String type, char letter) {
        m.getPersistentDataContainer().set(kType, PersistentDataType.STRING, type);
        if (letter != 0) m.getPersistentDataContainer().set(kLetter, PersistentDataType.STRING, String.valueOf(letter));
        it.setItemMeta(m);
        return it;
    }

    public static String time(int sec) {
        if (sec >= 60) return (sec / 60) + ":" + String.format("%02d", sec % 60) + " min";
        return sec + " s";
    }

    // ------------------------------------------------------------ identification
    public String type(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(kType, PersistentDataType.STRING);
    }

    public char letter(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        String s = it.getItemMeta().getPersistentDataContainer().get(kLetter, PersistentDataType.STRING);
        return (s == null || s.isEmpty()) ? 0 : s.charAt(0);
    }

    public boolean soulbound(ItemStack it) {
        String ty = type(it);
        return "relic".equals(ty) || "blade".equals(ty);
    }

    // ------------------------------------------------------------ items
    public ItemStack relic(char l) {
        Power pw = Powers.get(l);
        ItemStack it = new ItemStack(Material.NETHER_STAR);
        ItemMeta m = it.getItemMeta();
        String c = "<color:" + pw.hex + ">";
        m.displayName(t(c + "<bold>◈ Soul Relic</bold></color> <dark_gray>—</dark_gray> " + c + "[" + pw.letter + "] " + pw.name + "</color>"));
        List<Component> lore = new ArrayList<>();
        lore.add(t("<gray>The awakened power sleeping in your soul.</gray>"));
        lore.add(t(""));
        lore.add(t(c + "◆ Ability I — <bold>" + pw.n1 + "</bold></color>"));
        lore.add(t("<gray>" + pw.d1 + "</gray>"));
        lore.add(t(""));
        lore.add(t("<dark_gray>✖ Ability II — " + pw.n2 + " <dark_red>[LOCKED]</dark_red></dark_gray>"));
        lore.add(t("<dark_gray>Forge it on a Crafting Table under the open sky:</dark_gray>"));
        lore.add(t("<dark_gray>4 player heads + Netherite Sword + Upgrade Template (/powers forge)</dark_gray>"));
        lore.add(t(""));
        lore.add(t("<dark_purple>Soulbound — cannot be dropped, stored or lost.</dark_purple>"));
        m.lore(lore);
        m.setEnchantmentGlintOverride(true);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        model(m, "relic_" + pw.key());
        return finish(it, m, "relic", l);
    }

    private List<Component> bladeLore(Power pw, boolean real) {
        String c = "<color:" + pw.hex + ">";
        List<Component> lore = new ArrayList<>();
        lore.add(t(c + "[" + pw.letter + "] " + pw.name + "</color> <gray>— Soulbound Blade</gray>"));
        lore.add(t(""));
        lore.add(t(c + "◆ Ability I — <bold>" + pw.n1 + "</bold></color> <gray>(" + time(pw.cd1) + " cooldown)</gray>"));
        lore.add(t("<gray>" + pw.d1 + "</gray>"));
        lore.add(t(""));
        lore.add(t(c + "★ Ability II — <bold>" + pw.n2 + "</bold></color>"));
        lore.add(t("<gray>" + pw.d2 + "</gray>"));
        lore.add(t("<dark_gray>" + time(pw.cd2) + " cooldown · lasts about " + time(pw.ultSec) + "</dark_gray>"));
        lore.add(t(""));
        if (real) {
            lore.add(t("<dark_purple>Soulbound — cannot be dropped, stored or lost.</dark_purple>"));
        } else {
            lore.add(t("<dark_gray>Display only — you cannot take this item.</dark_gray>"));
        }
        return lore;
    }

    public ItemStack blade(char l) {
        Power pw = Powers.get(l);
        ItemStack it = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = it.getItemMeta();
        String c = "<color:" + pw.hex + ">";
        m.displayName(t(c + "<bold>" + pw.shortName() + " Blade</bold></color>"));
        m.lore(bladeLore(pw, true));
        m.setUnbreakable(true);
        m.setEnchantmentGlintOverride(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
        model(m, "blade_" + pw.key());
        return finish(it, m, "blade", l);
    }

    /** Non-soulbound copy of a blade used only inside the "/soulbound list blades" GUI. */
    public ItemStack bladeDisplay(char l) {
        Power pw = Powers.get(l);
        ItemStack it = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta m = it.getItemMeta();
        String c = "<color:" + pw.hex + ">";
        m.displayName(t(c + "<bold>" + pw.shortName() + " Blade</bold></color>"));
        m.lore(bladeLore(pw, false));
        m.setEnchantmentGlintOverride(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
        model(m, "blade_" + pw.key());
        return finish(it, m, "display", (char) 0);
    }

    /** A dropped player head carrying the victim's own skin. */
    public ItemStack playerHead(Player victim) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        org.bukkit.inventory.meta.SkullMeta m = (org.bukkit.inventory.meta.SkullMeta) it.getItemMeta();
        m.setPlayerProfile(victim.getPlayerProfile());
        m.displayName(t("<white>" + victim.getName() + "'s Head</white>"));
        it.setItemMeta(m);
        return it;
    }

    public ItemStack question() {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        m.displayName(t("<gradient:#b388ff:#00e5ff><bold>? ? ?</bold></gradient>"));
        List<Component> lore = new ArrayList<>();
        lore.add(t("<gray>Awaken your powers...</gray>"));
        lore.add(t("<dark_gray>Click to let your soul choose.</dark_gray>"));
        m.lore(lore);
        model(m, "question");
        return finish(it, m, "question", (char) 0);
    }

    public ItemStack fist() {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        model(m, "fx_fist");
        return finish(it, m, "fx", (char) 0);
    }

    /** Floating crown shown above the head of an ultimate user. variant: "r" (golden) or "u" (spirit). */
    public ItemStack crown(String variant) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        model(m, "fx_crown_" + variant);
        return finish(it, m, "fx", (char) 0);
    }

    /** Flat glowing VFX sprite (crescent / ring / sigil in a colour), rendered on one textured quad. */
    public ItemStack sprite(String id) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        model(m, "fx_sp_" + id);
        return finish(it, m, "fx", (char) 0);
    }

    public ItemStack pane(Material mat) {
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text(" "));
        it.setItemMeta(m);
        return it;
    }

    /** Cheap relic item (model only, no lore) for display entities. */
    public ItemStack relicModel(char l) {
        ItemStack it = new ItemStack(Material.NETHER_STAR);
        ItemMeta m = it.getItemMeta();
        model(m, "relic_" + Character.toLowerCase(l));
        it.setItemMeta(m);
        return it;
    }
}

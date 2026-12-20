package dev.soulbound;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Listeners implements Listener {
    private final Soulbound pl;
    private boolean reflecting = false;

    public Listeners(Soulbound pl) { this.pl = pl; }

    // ====================================================================== join / quit
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> { if (p.isOnline()) pl.onJoin(p); }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        pl.ults.targetGone(id);          // marks / rings that pointed at this player go away at once
        pl.guard.forget(id);
        pl.slash.forget(id);
        lastProc.remove(id);
        pl.onQuit(e.getPlayer());
    }

    // ====================================================================== freeze while rolling / rooted
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        boolean rolling = pl.roll.isRolling(id);
        boolean rooted = !rolling && pl.status.has(id, "rooted");
        if (!rolling && !rooted) return;
        Location f = e.getFrom(), t = e.getTo();
        if (t == null) return;
        if (rolling) {
            if (f.getX() != t.getX() || f.getY() != t.getY() || f.getZ() != t.getZ()) {
                Location n = f.clone();
                n.setYaw(t.getYaw());
                n.setPitch(t.getPitch());
                e.setTo(n);
            }
        } else if (f.getX() != t.getX() || f.getZ() != t.getZ() || t.getY() > f.getY()) {
            Location n = t.clone();
            n.setX(f.getX());
            n.setZ(f.getZ());
            if (t.getY() > f.getY()) n.setY(f.getY());
            e.setTo(n);
        }
    }

    // ====================================================================== ability input
    /** A keybind was pressed while holding one of the player's own soulbound items. */
    private void trigger(Player p, int key, ItemStack held) {
        PData d = pl.data(p);
        if (d.letter == 0 || pl.items.letter(held) != d.letter) return;
        if (key == d.keyNormal) pl.abilities.cast(p, 1);
        else if (key == d.keyUltimate) pl.abilities.cast(p, 2);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        ItemStack it = e.getItem();
        if (it == null) return;
        String type = pl.items.type(it);
        if (type == null) return;
        Player p = e.getPlayer();
        Action a = e.getAction();
        boolean right = a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK;

        if (type.equals("question") || type.equals("fx") || type.equals("display")) { e.setCancelled(true); return; }
        if (!type.equals("relic") && !type.equals("blade")) return;

        PData d = pl.data(p);
        if (pl.items.letter(it) != d.letter) {
            if (right) pl.err(p, "This item does not belong to your soul.");
            return;
        }
        if (!right) return;
        if (p.isSneaking()) {
            e.setCancelled(true);
            trigger(p, PData.KEY_SHIFT_RIGHT, it);
        } else {
            Ultimates.Active act = pl.ults.get(p.getUniqueId());
            if (act != null && act.onUse != null) {
                e.setCancelled(true);
                if (pl.status.has(p.getUniqueId(), "silence")) { pl.err(p, "You are silenced - the Seal of Silence blocks your abilities!"); return; }
                act.onUse.run();
            }
        }
    }

    /** Left-click (arm swing) while holding a soulbound item - used by ultimates with a "throw" / "release" action. */
    @EventHandler
    public void onSwing(PlayerArmSwingEvent e) {
        Player p = e.getPlayer();
        Ultimates.Active act = pl.ults.get(p.getUniqueId());
        if (act == null || act.onLeft == null || pl.status.has(p.getUniqueId(), "silence")) return;
        if (!pl.items.soulbound(p.getInventory().getItemInMainHand())) return;
        try { act.onLeft.run(); } catch (Throwable t) { pl.getLogger().warning("Ultimate left-click error: " + t); }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        ItemStack held = e.getOffHandItem(); // item that was in the main hand
        ItemStack coming = e.getMainHandItem();
        boolean heldBound = pl.items.soulbound(held);
        if (!heldBound && !pl.items.soulbound(coming)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (heldBound && p.isSneaking()) trigger(p, PData.KEY_SHIFT_F, held);
    }

    // ====================================================================== soulbound protection
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        ItemStack st = e.getItemDrop().getItemStack();
        if (!pl.items.soulbound(st)) return;
        e.setCancelled(true);
        // "Shift + R": Shift + the Drop key (Q by default - rebind it to R in Minecraft's controls)
        if (e.getPlayer().isSneaking()) trigger(e.getPlayer(), PData.KEY_SHIFT_R, st);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        ItemStack it = e.getPlayer().getInventory().getItem(e.getHand());
        if (pl.items.soulbound(it)) {
            EntityType t = e.getRightClicked().getType();
            if (t == EntityType.ITEM_FRAME || t == EntityType.GLOW_ITEM_FRAME || t == EntityType.ARMOR_STAND) e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        // read-only blade catalogue: nothing can ever be picked up, not even for a moment
        if (top.getHolder() instanceof BladesGui.Holder) { e.setCancelled(true); return; }
        // Awakening GUI
        if (top.getHolder() instanceof Roll.Holder) {
            e.setCancelled(true);
            if (e.getClickedInventory() != null && e.getClickedInventory().equals(top)
                    && pl.roll.isPickSlot(e.getRawSlot()) && e.getWhoClicked() instanceof Player p) {
                pl.roll.choose(p);
            }
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack cur = e.getCurrentItem();
        ItemStack cursor = e.getCursor();
        Inventory clicked = e.getClickedInventory();

        // keep soulbound items inside the player's own inventory
        boolean curBound = pl.items.soulbound(cur);
        boolean cursorBound = pl.items.soulbound(cursor);
        boolean hotbarBound = false;
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            hotbarBound = pl.items.soulbound(p.getInventory().getItem(e.getHotbarButton()));
        }
        boolean offhandBound = e.getClick() == ClickType.SWAP_OFFHAND && pl.items.soulbound(p.getInventory().getItemInOffHand());

        if (e.getSlotType() == InventoryType.SlotType.OUTSIDE && cursorBound) { e.setCancelled(true); return; }
        if ((e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP) && curBound) { e.setCancelled(true); return; }
        if (clicked != null && clicked.equals(top) && top.getType() != InventoryType.PLAYER && top.getType() != InventoryType.WORKBENCH) {
            if (cursorBound || hotbarBound || offhandBound) { e.setCancelled(true); return; }
        }
        if (e.isShiftClick() && curBound && top.getType() != InventoryType.CRAFTING && top.getType() != InventoryType.WORKBENCH) { e.setCancelled(true); }
    }

    @EventHandler
    public void onCreative(InventoryCreativeEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof BladesGui.Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onGriefByMinion(EntityChangeBlockEvent e) {
        if (pl.minionOwner(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof BladesGui.Holder) { e.setCancelled(true); return; }
        if (e.getView().getTopInventory().getHolder() instanceof Roll.Holder) { e.setCancelled(true); return; }
        if (!pl.items.soulbound(e.getOldCursor())) return;
        int topSize = e.getView().getTopInventory().getSize();
        boolean bench = e.getView().getTopInventory().getType() == InventoryType.WORKBENCH;
        for (int raw : e.getRawSlots()) {
            if (raw < topSize && !(bench && raw != 0)) { e.setCancelled(true); return; }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Roll.Holder)) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        UUID id = p.getUniqueId();
        if (!pl.roll.isPending(id)) return;
        if (!pl.getConfig().getBoolean("force-reopen-gui", true)) { pl.roll.clearPending(id); return; }
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (p.isOnline() && pl.roll.isPending(id) && !pl.roll.isRolling(id)) pl.roll.openGui(p);
        }, 5L);
    }

    // ====================================================================== death / souls
    private Player killerOf(Player victim) {
        EntityDamageEvent last = victim.getLastDamageCause();
        if (!(last instanceof EntityDamageByEntityEvent ev)) return null;
        Entity d = ev.getDamager();
        if (d instanceof Player pk) return pk;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player ps) return ps;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        UUID vid = v.getUniqueId();
        pl.ults.targetGone(vid);
        pl.guard.forget(vid);

        // soulbound items always come back
        List<ItemStack> drops = new ArrayList<>(e.getDrops());
        for (ItemStack it : drops) {
            if (pl.items.soulbound(it)) {
                e.getDrops().remove(it);
                if (!e.getKeepInventory()) e.getItemsToKeep().add(it);
            }
        }

        pl.ults.end(vid);
        pl.status.clear(vid);

        // every (non-natural) death drops the victim's own player head - no limit, no cooldown
        Player k = killerOf(v);
        boolean pvpOnly = pl.getConfig().getBoolean("heads.pvp-only", true);
        if (!pvpOnly || (k != null && !k.equals(v))) {
            v.getWorld().dropItemNaturally(v.getLocation(), pl.items.playerHead(v));
        }
        Bukkit.getScheduler().runTaskLater(pl, () -> { if (v.isOnline()) pl.ensureItems(v); }, 40L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(pl, () -> { if (p.isOnline()) pl.ensureItems(p); }, 5L);
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        pl.ults.targetGone(e.getEntity().getUniqueId());
        if (pl.minionOwner(e.getEntity()) != null) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    // ====================================================================== combat modifiers
    /** Minimum ticks between two on-hit ultimate procs of one attacker (a full-charge sword swing is ~12 ticks). */
    private static final int PROC_GAP = 10;
    private final Map<UUID, Integer> lastProc = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        UUID id = e.getEntity().getUniqueId();
        if (pl.status.has(id, "nodmg") || pl.roll.isRolling(id)) { e.setCancelled(true); return; }
        double in = pl.status.get(id, "dmgin", 1.0);
        if (in != 1.0) e.setDamage(e.getDamage() * in);
        double vex = pl.status.get(id, "vex", 1.0);          // Seal of Vex (The Zero): more incoming damage
        if (vex != 1.0) e.setDamage(e.getDamage() * vex);
        double ab = pl.status.get(id, "armorbreak", 1.0);   // one armour piece turned to leather (The Balance)
        if (ab != 1.0) e.setDamage(e.getDamage() * ab);
        capUltimateBurst(e);                                // last word on how hard an ultimate user may hit
        if (e.getEntity() instanceof Player p) {
            if (pl.status.has(id, "undying") && p.getHealth() - e.getFinalDamage() <= 0) {
                e.setCancelled(true);
                pl.status.remove(id, "undying");
                AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
                double max = a != null ? a.getValue() : 20.0;
                p.setHealth(Math.max(1.0, max * 0.4));
                p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, 1));
                Fx.totemPop(p);
            }
        }
    }

    private static LivingEntity attackerOf(Entity dmg) {
        if (dmg instanceof LivingEntity le) return le;
        if (dmg instanceof Projectile pr && pr.getShooter() instanceof LivingEntity sh) return sh;
        return null;
    }

    /**
     * While an ultimate runs, one swing plus every bonus hit / volley / minion strike it triggers (one "burst") may not
     * deal more than balance.ultimate-hit-cap HP to a player in full iron-or-better armour. Normal damage is untouched
     * for everybody else, so this only ever bites when boosts stack (potions, axes, maces, volleys ...).
     */
    private void capUltimateBurst(EntityDamageEvent e) {
        if (!(e instanceof EntityDamageByEntityEvent be) || !(e.getEntity() instanceof Player victim)) return;
        if (!pl.guard.enabled()) return;
        LivingEntity att = attackerOf(be.getDamager());
        if (att == null) return;
        UUID owner = pl.minionOwner(att);
        if (owner == null && att instanceof Player) owner = att.getUniqueId();
        if (owner == null || owner.equals(victim.getUniqueId()) || pl.ults.get(owner) == null) return;
        AttributeInstance ar = victim.getAttribute(Attribute.ARMOR);
        if (ar == null || !Guard.guarded(ar.getValue())) return;
        UUID vid = victim.getUniqueId();
        if (be.getDamager() instanceof Player && !pl.abilityDmg) pl.guard.swing(owner, vid);   // a fresh swing = a fresh burst
        double room = pl.guard.room(owner, vid);
        double fin = e.getFinalDamage();
        if (fin > room) {
            // final damage never shrinks slower than the raw damage, so scaling the raw value down is always enough
            e.setDamage(room <= 0.05 ? 0.0 : e.getDamage() * (room / fin));
        }
        pl.guard.spend(owner, vid, Math.min(room, Math.max(0.0, e.getFinalDamage())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageBy(EntityDamageByEntityEvent e) {
        Entity dmg = e.getDamager();
        LivingEntity att = attackerOf(dmg);
        if (att == null) return;

        UUID aid = att.getUniqueId();
        UUID vid = e.getEntity().getUniqueId();

        UUID own = pl.minionOwner(att);
        if (own != null && (own.equals(vid) || own.equals(pl.minionOwner(e.getEntity())) || pl.trusts(own, vid))) { e.setCancelled(true); return; }

        // /sb trust: the attacker's ability boosts and on-hit ultimate effects never apply to a trusted player
        final boolean trusted = pl.trusts(aid, vid);

        if (pl.status.has(aid, "frozen")) { e.setCancelled(true); return; }
        // The ultimate's damage multiplier boosts the owner's own melee / bow hits only. Ability damage (bonus hits,
        // volleys, explosions) has its own tuned numbers and must not be multiplied a second time.
        double out = pl.status.get(aid, "dmgout", 1.0);
        if (out != 1.0 && !trusted && !pl.abilityDmg) e.setDamage(e.getDamage() * out);

        double dodge = pl.status.get(vid, "dodge", 0.0);
        if (dodge > 0 && Math.random() < dodge) {
            e.setCancelled(true);
            Location l = e.getEntity().getLocation().add(0, 1, 0);
            l.getWorld().spawnParticle(Particle.CLOUD, l, 12, 0.3, 0.5, 0.3, 0.05);
            l.getWorld().playSound(l, "minecraft:entity.enderman.teleport", 0.6f, 1.6f);
            return;
        }

        // On-hit ultimate effects: direct melee hits only (no sweep splash), at most one proc per PROC_GAP ticks, so
        // neither a spam-click nor a sweeping swing through a crowd multiplies the bonus hits.
        if (!trusted && !pl.abilityDmg && att instanceof Player ap2 && dmg instanceof Player && !pl.status.has(aid, "silence")
                && e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && e.getEntity() instanceof LivingEntity victim) {
            Ultimates.Active act = pl.ults.get(ap2.getUniqueId());
            if (act != null && act.onHit != null) {
                int now = Bukkit.getCurrentTick();
                Integer last = lastProc.get(aid);
                if (last == null || now - last >= PROC_GAP || now < last) {
                    lastProc.put(aid, now);
                    act.onHit.accept(victim);
                }
            }
        }

        double rf = pl.status.get(vid, "reflect", 0.0);
        if (rf > 0 && !reflecting && !att.getUniqueId().equals(vid)) {
            reflecting = true;
            try { att.damage(Math.max(0.5, e.getFinalDamage() * rf)); } finally { reflecting = false; }
        }
    }

    /** Lifesteal heals from the damage that really landed (after armour, caps and damage reduction). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLifesteal(EntityDamageByEntityEvent e) {
        LivingEntity att = attackerOf(e.getDamager());
        if (!(att instanceof Player ap)) return;
        double ls = pl.status.get(att.getUniqueId(), "lifesteal", 0.0);
        if (ls > 0) pl.heal(ap, e.getFinalDamage() * ls);
    }

    /** Blade slash on a landed melee hit (ability damage and fully blocked hits excluded). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlashHit(EntityDamageByEntityEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || pl.abilityDmg) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity)) return;
        if (e.getFinalDamage() <= 0.0) return;          // blocked / fully absorbed: nothing was hit
        pl.slash.show(p);
    }

    /** Blade slash on an attack that hits nothing (digging never reaches this). */
    @EventHandler
    public void onSlashSwing(PlayerInteractEvent e) {
        if (e.getAction() == Action.LEFT_CLICK_AIR && e.getHand() == EquipmentSlot.HAND) pl.slash.show(e.getPlayer());
    }

    /** Milk, totems, commands ... can never strip the effects of a running ultimate: they are put back at once. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPotion(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        EntityPotionEffectEvent.Action ac = e.getAction();
        if (ac != EntityPotionEffectEvent.Action.REMOVED && ac != EntityPotionEffectEvent.Action.CLEARED) return;
        EntityPotionEffectEvent.Cause cs = e.getCause();
        if (cs == EntityPotionEffectEvent.Cause.EXPIRATION) return;
        pl.ults.restoreSoon(p.getUniqueId());
    }

    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent e) {
        UUID own = pl.minionOwner(e.getEntity());
        if (own == null || e.getTarget() == null) return;
        UUID t = e.getTarget().getUniqueId();
        if (t.equals(own) || own.equals(pl.minionOwner(e.getTarget())) || pl.trusts(own, t)) e.setCancelled(true);
    }
}

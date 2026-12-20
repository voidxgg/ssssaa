package dev.soulbound;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The blade slash: a small vanilla sword-sweep, shown ONLY to the wielder and ONLY while their ultimate is running,
 * when they swing at the air or land a melee hit (see Listeners#onSlashSwing and #onSlashHit).
 */
public final class SwordSlash {
    private static final int MIN_GAP = 8;        // ticks between two slashes of one player (about one swing)
    private static final double SIZE = 0.45;     // fraction of the normal vanilla sweep

    private final Soulbound pl;
    private final Map<UUID, Integer> last = new HashMap<>();

    public SwordSlash(Soulbound pl) { this.pl = pl; }

    public void forget(UUID id) { last.remove(id); }

    public void show(Player p) {
        if (!pl.getConfig().getBoolean("slash.enabled", true) || !pl.ults.isActive(p.getUniqueId())) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        boolean blade = "blade".equals(pl.items.type(held));
        boolean sword = Tag.ITEMS_SWORDS.isTagged(held.getType());
        if (!blade && !(sword && pl.getConfig().getBoolean("slash.all-swords", false))) return;

        int now = Bukkit.getCurrentTick();
        Integer prev = last.get(p.getUniqueId());
        if (prev != null && now >= prev && now - prev < MIN_GAP) return;
        last.put(p.getUniqueId(), now);

        double size = Math.max(0.1, Math.min(1.0, SIZE * pl.getConfig().getDouble("slash.size", 1.0)));
        Location eye = p.getEyeLocation();
        Location at = eye.clone().add(eye.getDirection().multiply(1.6)).subtract(0, 0.35, 0);
        // count 0 = the offset is sent as a velocity, which the client reads as the sweep's scale (1 - v / 2)
        p.spawnParticle(Particle.SWEEP_ATTACK, at, 0, 2 * (1 - size), 0, 0, 1);
    }
}

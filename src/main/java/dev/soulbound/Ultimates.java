package dev.soulbound;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.WeatherType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tracks active ultimates: announcement, boss bars, sky/fog tint (mixed when several are active), cleanup. */
public final class Ultimates {

    public static final class Active {
        public final UUID owner;
        public final Player p;
        public final Power pw;
        public final int total;           // duration in ticks
        public int color;                 // rgb, may be changed by the power (X-Factor cycles it)
        public boolean ended = false;
        public int elapsed = 0;
        public final List<BukkitTask> tasks = new ArrayList<>();
        public final List<Runnable> ends = new ArrayList<>();
        public final List<Entity> ents = new ArrayList<>();
        /** Long potion effects given by the cast: kept alive for the whole ultimate (milk / totems cannot wipe them). */
        public final List<PotionEffect> keep = new ArrayList<>();
        /** Optional: runs when the owner right-clicks (not sneaking) while holding a soulbound item. */
        public Runnable onUse;
        /** Optional: runs when the owner swings (left-click) while holding a soulbound item. */
        public Runnable onLeft;
        /** Optional: runs when the owner lands a melee hit on a living entity. */
        public java.util.function.Consumer<org.bukkit.entity.LivingEntity> onHit;
        /** Optional: runs when some other entity died, logged out or otherwise vanished (drop marks / rings that point at it). */
        public java.util.function.Consumer<UUID> onGone;
        /** Status keys this ultimate set on its owner (dmgout, dmgin, lifesteal ...): removed again when it ends. */
        public final java.util.Set<String> statusKeys = new java.util.HashSet<>();
        BossBar bar;
        BukkitTask timer;

        Active(Player p, Power pw, int total) {
            this.owner = p.getUniqueId(); this.p = p; this.pw = pw; this.total = total; this.color = pw.rgb();
        }
    }

    private final Soulbound pl;
    private final Map<UUID, Active> act = new HashMap<>();
    private final Set<UUID> skyOn = new HashSet<>();
    private BukkitTask skyTask;
    private long announceUntil = 0;

    public Ultimates(Soulbound pl) { this.pl = pl; }

    public boolean isActive(UUID id) { return act.containsKey(id); }

    public Active get(UUID id) { return act.get(id); }

    public boolean anyActive() { return !act.isEmpty(); }

    /** Length in ticks this power's ultimate will run (its own seconds x balance.duration, inside the config limits). */
    public int totalFor(Ctx c) {
        int minT = pl.getConfig().getInt("ultimate-min-seconds", 60) * 20;
        int maxT = Math.max(minT, pl.getConfig().getInt("ultimate-max-seconds", 300) * 20);
        return (int) Math.max(minT, Math.min(maxT, Math.round(c.pw.ultSec * 20 * c.dur)));
    }

    // ------------------------------------------------------------------ begin
    public void begin(Ctx c) {
        Player p = c.p;
        Power pw = c.pw;
        end(p.getUniqueId());
        int total = totalFor(c);
        final Active a = new Active(p, pw, total);
        c.ult = a;
        act.put(p.getUniqueId(), a);

        TextColor tc = TextColor.color(pw.rgb());
        Component name = Component.empty()
                .append(glitchName(p.getName(), tc, false))
                .append(Component.text(" » ", NamedTextColor.GRAY))
                .append(Component.text(pw.n2.toUpperCase(), tc, TextDecoration.BOLD));
        a.bar = BossBar.bossBar(name, 1f, pw.barColor, BossBar.Overlay.PROGRESS);
        for (Player o : Bukkit.getOnlinePlayers()) o.showBossBar(a.bar);

        announce(a);

        a.timer = new BukkitRunnable() {
            @Override public void run() {
                a.elapsed += 5;
                if (a.elapsed % 40 == 0) a.ents.removeIf(e -> !e.isValid());
                if (!p.isOnline() || p.isDead() || a.elapsed >= a.total) { end(a.owner); return; }
                a.bar.progress(Math.max(0f, 1f - a.elapsed / (float) a.total));
            }
        }.runTaskTimer(pl, 5L, 5L);

        // no rain, no dark overlay, no time change any more - the ultimate never touches the sky

        try {
            pw.a2.cast(c);
            capture(a);
            a.tasks.add(new BukkitRunnable() {
                @Override public void run() { restore(a); }
            }.runTaskTimer(pl, 10L, 10L));
        } catch (Throwable t) {
            pl.getLogger().warning("Ultimate error (" + pw.name + "): " + t);
            t.printStackTrace();
            end(a.owner);
        }
    }

    /** Remember every long effect the cast gave the owner. */
    private void capture(Active a) {
        for (PotionEffect e : a.p.getActivePotionEffects()) {
            if (e.getType() == PotionEffectType.JUMP_BOOST) continue;      // ultimates never keep (or re-apply) Jump Boost
            if (e.getDuration() > 200 && e.getDuration() >= a.total - 100) a.keep.add(e);
        }
    }

    /** Re-apply the ultimate's effects whenever they are missing (milk, totem, commands ...), with the time that is left. */
    public void restore(Active a) {
        if (a == null || a.ended || !a.p.isOnline() || a.p.isDead()) return;
        int left = Math.max(40, a.total - a.elapsed + 20);
        for (PotionEffect t : a.keep) {
            PotionEffect cur = a.p.getPotionEffect(t.getType());
            if (cur == null || cur.getAmplifier() < t.getAmplifier() || cur.getDuration() < 60) {
                a.p.addPotionEffect(new PotionEffect(t.getType(), left, t.getAmplifier(), false, false, true));
            }
        }
    }

    public void restoreSoon(UUID id) {
        final Active a = act.get(id);
        if (a == null || a.keep.isEmpty()) return;
        Bukkit.getScheduler().runTaskLater(pl, () -> restore(a), 1L);
    }

    /** The player's name in the enchanting-table alphabet (font minecraft:alt) - it is never shown in plain letters.
     *  {@code scramble} also obfuscates it, which makes the glyphs flicker (used for the glitch frames). */
    private static Component glitchName(String name, TextColor col, boolean scramble) {
        Component t = Component.text(name, col, TextDecoration.BOLD).font(Key.key("minecraft", "alt"));
        return scramble ? t.decoration(TextDecoration.OBFUSCATED, true) : t;
    }

    /**
     * "{glitched name} unleashed {ultimate name}": the big title line is the name in enchanting-table glyphs, the subtitle
     * line below reads "unleashed {ultimate}", so the whole sentence always fits the screen. For the first second the
     * title glitches (flickering scrambled glyphs + creepy clicks), then it settles for a few seconds.
     */
    private void announce(Active a) {
        final TextColor tc = TextColor.color(a.pw.rgb());
        final String name = a.p.getName();
        final String ult = a.pw.n2;
        final int[] glitch = {1, 0, 1, 1, 0, 1, 0, 1, 1, 0, 1, 0};   // 1 = scrambled frame
        final java.util.Random rnd = new java.util.Random();
        announceUntil = System.currentTimeMillis() + 5200;

        Component chat = Component.text("⚡ ", NamedTextColor.GOLD)
                .append(glitchName(name, tc, false))
                .append(Component.text(" unleashed ", NamedTextColor.DARK_RED))
                .append(Component.text(ult, tc, TextDecoration.BOLD))
                .append(Component.text(" [" + a.pw.letter + "] " + a.pw.name, NamedTextColor.DARK_GRAY));
        for (Player o : Bukkit.getOnlinePlayers()) {
            o.sendMessage(chat);
            // everyone hears the END portal opening, and something stirring far below
            o.playSound(o.getLocation(), "minecraft:block.end_portal.spawn", 1.0f, 1.0f);
            o.playSound(o.getLocation(), "minecraft:entity.lightning_bolt.thunder", 1.0f, 0.5f);
            o.playSound(o.getLocation(), "minecraft:entity.warden.heartbeat", 1.5f, 0.6f);
            o.playSound(o.getLocation(), "minecraft:ambient.cave", 1.0f, 0.5f);
        }
        pl.sfx(a.p.getLocation(), "ultimate", "minecraft:entity.ender_dragon.growl", 2f, 0.8f);

        new BukkitRunnable() {
            int f = 0;
            @Override public void run() {
                if (f < glitch.length) {
                    boolean g = glitch[f] == 1;
                    Component main = g ? glitchName(name, f % 2 == 0 ? NamedTextColor.RED : NamedTextColor.WHITE, true)
                                       : glitchName(name, tc, false);
                    Component sub = Component.text("unleashed ", NamedTextColor.DARK_RED)
                            .append(g ? Component.text(ult, NamedTextColor.DARK_PURPLE).decoration(TextDecoration.OBFUSCATED, true)
                                      : Component.text(ult, tc, TextDecoration.BOLD));
                    Title t = Title.title(main, sub,
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(120), Duration.ZERO));
                    for (Player o : Bukkit.getOnlinePlayers()) {
                        o.showTitle(t);
                        if (g) o.playSound(o.getLocation(), "minecraft:block.sculk_sensor.clicking", 0.8f, 0.5f + rnd.nextFloat() * 1.3f);
                    }
                    f++;
                    return;
                }
                // settled: the glitched name, and under it what was unleashed
                Title fin = Title.title(
                        glitchName(name, tc, false),
                        Component.text("unleashed ", NamedTextColor.DARK_RED)
                                .append(Component.text(ult, tc, TextDecoration.BOLD)),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(3000), Duration.ofMillis(900)));
                for (Player o : Bukkit.getOnlinePlayers()) o.showTitle(fin);
                cancel();
            }
        }.runTaskTimer(pl, 0L, 2L);
    }

    // ------------------------------------------------------------------ end
    public void end(UUID id) {
        Active a = act.remove(id);
        if (a == null || a.ended) return;
        a.ended = true;
        if (a.timer != null) a.timer.cancel();
        for (BukkitTask t : a.tasks) t.cancel();
        for (Runnable r : a.ends) {
            try { r.run(); } catch (Throwable ex) { pl.getLogger().warning("Ultimate cleanup error: " + ex); }
        }
        for (Entity e : a.ents) Fx.rm(e);
        for (String k : a.statusKeys) pl.status.remove(a.owner, k);   // an early stop must not leave its boosts behind
        a.statusKeys.clear();
        a.onHit = null;
        a.onGone = null;
        if (a.bar != null) for (Player o : Bukkit.getOnlinePlayers()) o.hideBossBar(a.bar);
        if (a.p.isOnline()) a.p.getWorld().playSound(a.p.getLocation(), "minecraft:block.beacon.deactivate", 1.5f, 0.6f);
        if (act.isEmpty()) stopSky();
    }

    /** Something died / logged out / vanished: running ultimates drop whatever pointed at it. */
    public void targetGone(UUID id) {
        if (act.isEmpty()) return;
        for (Active a : new ArrayList<>(act.values())) {
            if (a.ended || a.onGone == null) continue;
            try { a.onGone.accept(id); } catch (Throwable ex) { pl.getLogger().warning("Ultimate cleanup error: " + ex); }
        }
    }

    public void endAll() {
        for (UUID id : new ArrayList<>(act.keySet())) end(id);
        stopSky();
    }

    /** Show the boss bars of ultimates already running to a player who just joined. */
    public void showTo(Player p) {
        for (Active a : act.values()) if (a.bar != null) p.showBossBar(a.bar);
    }

    // ------------------------------------------------------------------ sky / fog tint
    private void startSky() {
        if (skyTask != null) return;
        skyTask = new BukkitRunnable() {
            @Override public void run() { skyTick(); }
        }.runTaskTimer(pl, 0L, 10L);
    }

    private void stopSky() {
        if (skyTask != null) { skyTask.cancel(); skyTask = null; }
        for (UUID id : new ArrayList<>(skyOn)) {
            Player o = Bukkit.getPlayer(id);
            if (o != null) {
                o.resetPlayerTime();
                o.resetPlayerWeather();
                o.clearTitle();
            }
        }
        skyOn.clear();
    }

    /** Average of all active ultimate colours: two ultimates at once = mixed sky. */
    public int mixedColor() {
        if (act.isEmpty()) return 0x000000;
        long r = 0, g = 0, b = 0;
        for (Active a : act.values()) {
            r += (a.color >> 16) & 255; g += (a.color >> 8) & 255; b += a.color & 255;
        }
        int n = act.size();
        return (int) (((r / n) << 16) | ((g / n) << 8) | (b / n));
    }

    private void skyTick() {
        if (act.isEmpty()) { stopSky(); return; }
        boolean skyOnCfg = pl.getConfig().getBoolean("sky.enabled", true);
        boolean rain = pl.getConfig().getBoolean("sky.rain", true);
        String strength = pl.getConfig().getString("sky.overlay-strength", "light").toLowerCase();
        boolean overlay = pl.getConfig().getBoolean("sky.overlay", true) && !strength.equals("off")
                && System.currentTimeMillis() > announceUntil;
        String glyph = strength.equals("strong") ? "\uE000" : strength.equals("medium") ? "\uE001" : "\uE002";
        int mix = mixedColor();
        Title tint = Title.title(
                Component.text(glyph).font(Key.key("soulbound", "overlay")).color(TextColor.color(mix)),
                Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(300)));
        for (Player o : Bukkit.getOnlinePlayers()) {
            // the time of day is never changed any more - only the optional rain below
            if (skyOnCfg && skyOn.add(o.getUniqueId())) {
                if (rain) o.setPlayerWeather(WeatherType.DOWNFALL);
            }
            if (overlay) o.showTitle(tint);
        }
    }
}

package dev.soulbound;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Display;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.entity.Bat;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.World;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Powers A - M. Header lines are kept on one line each so tools/make_docs.py can parse them. */
final class PowersAM {
    private PowersAM() {}

    static final Vector UP = new Vector(0, 1, 0);
    static final Material[] ROCK = {Material.COBBLED_DEEPSLATE, Material.STONE, Material.DEEPSLATE, Material.TUFF};
    static final Material[] FIRE_DEBRIS = {Material.MAGMA_BLOCK, Material.ORANGE_CONCRETE, Material.BLACKSTONE};

    static void r(char l, String name, String hex, BossBar.Color bc,
                  String n1, String d1, int cd1, Power.Ability a1,
                  String n2, String d2, int cd2, int sec, Power.Ability a2) {
        Powers.reg(new Power(l, name, hex, bc, n1, d1, cd1, a1, n2, d2, cd2, sec, a2));
    }

    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    static boolean inBox(Location l, Location cc, double half, double yMin, double yMax) {
        return Math.abs(l.getX() - cc.getX()) < half && Math.abs(l.getZ() - cc.getZ()) < half
                && l.getY() > yMin && l.getY() < yMax;
    }

    static void smoothAll(List<BlockDisplay> l, int t) {
        for (BlockDisplay d : l) V.smooth(d, t, t);
    }


    static ItemStack prot3(Material m) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 3);
        return it;
    }

    /** Client-side ice floor (nothing in the world changes): sends fake ice blocks over the ground, restores them on end. */
    static void iceFloor(Ctx c, Location center, double R) {
        fakeFloor(c, center, R, new Material[]{Material.PACKED_ICE, Material.BLUE_ICE, Material.PACKED_ICE, Material.ICE});
    }

    /** Client-side retexture of the ground around {@code center} (nothing in the world changes). */
    static void fakeFloor(Ctx c, Location center, double R, Material[] mats) {
        final World w = center.getWorld();
        final List<Location> spots = new ArrayList<>();
        final List<BlockData> fake = new ArrayList<>();
        final Material[] ice = mats;
        final Random rnd = new Random();
        int cx = center.getBlockX(), cz = center.getBlockZ(), cy = center.getBlockY();
        int ri = (int) Math.ceil(R);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                if (dx * dx + dz * dz > R * R) continue;
                int x = cx + dx, z = cz + dz;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = cy + 3; y >= cy - 6; y--) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.isPassable() || b.isLiquid()) continue;
                    if (b.getType().isInteractable()) break;
                    spots.add(b.getLocation());
                    fake.add(ice[rnd.nextInt(ice.length)].createBlockData());
                    break;
                }
            }
        }
        final Integer[] order = new Integer[spots.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        final Location cc = center.clone();
        Arrays_sort(order, spots, cc);
        final Set<UUID> sent = new HashSet<>();
        final int[] revealed = {0};
        final int ticks = 24;
        c.repeat(1, ticks, t -> {
            int upto = (int) Math.min(order.length, Math.ceil(order.length * (t + 1) / (double) ticks));
            for (Player v : w.getPlayers()) {
                if (v.getLocation().distanceSquared(cc) > (R + 96) * (R + 96)) continue;
                for (int k = revealed[0]; k < upto; k++) v.sendBlockChange(spots.get(order[k]), fake.get(order[k]));
            }
            revealed[0] = upto;
        });
        // players who arrive later (or come back into range) get the floor too
        c.during(40, i -> {
            if (revealed[0] < order.length) return;
            for (Player v : w.getPlayers()) {
                if (v.getLocation().distanceSquared(cc) > (R + 64) * (R + 64)) { sent.remove(v.getUniqueId()); continue; }
                if (!sent.add(v.getUniqueId())) continue;
                for (int k = 0; k < order.length; k++) v.sendBlockChange(spots.get(order[k]), fake.get(order[k]));
            }
        });
        c.onEnd(() -> {
            for (Player v : w.getPlayers()) {
                if (v.getLocation().distanceSquared(cc) > (R + 130) * (R + 130)) continue;
                for (Location l : spots) v.sendBlockChange(l, l.getBlock().getBlockData());
            }
        });
    }

    private static void Arrays_sort(Integer[] order, List<Location> spots, Location cc) {
        Arrays.sort(order, Comparator.comparingDouble(i -> spots.get(i).distanceSquared(cc)));
    }

    /** Hide armour + hands of {@code who} from everyone else (the potion alone leaves armour visible). */
    static void hideGear(Ctx c) {
        Location me = c.loc();
        for (Player o : c.w().getPlayers()) {
            if (o.equals(c.p) || o.getLocation().distanceSquared(me) > 96 * 96) continue;
            for (EquipmentSlot sl : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                    EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
                o.sendEquipmentChange(c.p, sl, new ItemStack(Material.AIR));
            }
        }
    }

    static void showGear(Ctx c) {
        EntityEquipment eq = c.p.getEquipment();
        if (eq == null) return;
        for (Player o : c.w().getPlayers()) {
            if (o.equals(c.p)) continue;
            for (EquipmentSlot sl : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                    EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
                ItemStack real = eq.getItem(sl);
                o.sendEquipmentChange(c.p, sl, real == null ? new ItemStack(Material.AIR) : real);
            }
        }
    }


    /** Keep armour + held items hidden from everyone else for {@code ticks}. Re-sent every 2 ticks so the server's own
     *  equipment re-syncs (armour durability, hotbar swaps, new viewers) can never show them for more than a blink. */
    static void vanishGear(Ctx c, int ticks) {
        hideGear(c);
        final int n = Math.max(1, ticks / 2);
        c.repeat(2, n, i -> {
            hideGear(c);
            if (i == n - 1) showGear(c);
        });
    }

    /** Armour-piercing prick: removes exactly {@code hp} health (kills are still credited to the caster, no knockback). */
    /** Sets a summoned mob's base melee damage (vanilla values are far too high for a minion that attacks players). */
    static void atk(LivingEntity m, double value) {
        AttributeInstance a = m.getAttribute(Attribute.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(value);
    }

    /** One foe marked by Tempest Sovereign: its own rings, icon, 3-hit stage and expiry. */
    static final class WindMark {
        final LivingEntity target;
        final org.bukkit.World world;
        int stage = 1;                 // 1 = next hit slashes, 2 = next hit bursts (the marking hit already happened)
        int expireAt;
        TextDisplay icon;
        final List<BlockDisplay> ringA = new ArrayList<>();
        final List<BlockDisplay> ringB = new ArrayList<>();

        WindMark(LivingEntity target) { this.target = target; this.world = target.getWorld(); }

        /** False once the target died, logged out, changed world or stopped existing. */
        boolean alive() {
            if (!target.isValid() || target.isDead()) return false;
            if (!target.getWorld().equals(world)) return false;
            return !(target instanceof Player pl) || (pl.isOnline() && pl.getGameMode() != org.bukkit.GameMode.SPECTATOR);
        }

        /** Removes every entity of this mark (rings WITH their sprites, icon). Safe to call twice. */
        void dispose() {
            Fx.rm(icon);
            icon = null;
            V.removeRing(ringA);
            V.removeRing(ringB);
        }
    }

    static void spikeDrain(Ctx c, LivingEntity e, double hp) {
        if (e == null || e.isDead() || !e.isValid()) return;
        if (c.pl.status.has(e.getUniqueId(), "nodmg")) return;
        c.hurtStill(e, 0.01);
        if (!e.isValid() || e.isDead()) return;
        double left = e.getHealth() - hp;
        if (left <= 0.5) c.hurtStill(e, e.getHealth() + 1000);
        else e.setHealth(left);
    }

    static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Rough armour points of one worn piece (used for the armour-break damage bonus). */
    static int armorPts(Material m, EquipmentSlot sl) {
        String n = m.name();
        int i = sl == EquipmentSlot.HEAD ? 0 : sl == EquipmentSlot.CHEST ? 1 : sl == EquipmentSlot.LEGS ? 2 : 3;
        int[] pts;
        if (n.startsWith("NETHERITE_") || n.startsWith("DIAMOND_")) pts = new int[]{3, 8, 6, 3};
        else if (n.startsWith("IRON_")) pts = new int[]{2, 6, 5, 2};
        else if (n.startsWith("CHAINMAIL_")) pts = new int[]{2, 5, 4, 1};
        else if (n.startsWith("GOLDEN_")) pts = new int[]{2, 5, 3, 1};
        else if (n.startsWith("LEATHER_")) pts = new int[]{1, 3, 2, 1};
        else if (n.equals("TURTLE_HELMET")) pts = new int[]{2, 0, 0, 0};
        else return 0;
        return pts[i];
    }

    /** One random worn armour piece of {@code e} turns into leather for {@code ticks}: everyone else SEES leather and the foe
     *  takes a little extra damage while it lasts (nothing is ever taken out of their inventory). */
    static boolean leatherSwap(Ctx c, LivingEntity e, int ticks) {
        final EntityEquipment eq = e.getEquipment();
        if (eq == null) return false;
        List<EquipmentSlot> worn = new ArrayList<>();
        for (EquipmentSlot sl : ARMOR_SLOTS) {
            ItemStack it = eq.getItem(sl);
            if (it == null || it.getType().isAir()) continue;
            if (armorPts(it.getType(), sl) > 0 && !it.getType().name().startsWith("LEATHER_")) worn.add(sl);
        }
        if (worn.isEmpty()) return false;
        final EquipmentSlot slot = worn.get(new Random().nextInt(worn.size()));
        final Material orig = eq.getItem(slot).getType();
        final Material leather = slot == EquipmentSlot.HEAD ? Material.LEATHER_HELMET
                : slot == EquipmentSlot.CHEST ? Material.LEATHER_CHESTPLATE
                : slot == EquipmentSlot.LEGS ? Material.LEATHER_LEGGINGS : Material.LEATHER_BOOTS;
        int loss = Math.max(1, armorPts(orig, slot) - armorPts(leather, slot));
        c.status(e, "armorbreak", ticks, 1.0 + Math.min(0.2, loss * 0.03));
        final ItemStack fake = new ItemStack(leather);
        final int n = Math.max(1, ticks / 4);
        Fx.p(e.getLocation().add(0, 1.2, 0), Particle.CLOUD, 10, 0.3, 0.02);
        c.sfx(e.getLocation(), "minecraft:item.armor.equip_leather", 1f, 0.8f);
        c.repeat(4, n, i -> {
            if (!e.isValid()) return;
            for (Player o : e.getWorld().getPlayers()) if (!o.equals(e)) o.sendEquipmentChange(e, slot, fake);
        });
        V.later(ticks + 2, () -> {
            if (!e.isValid() || e.getEquipment() == null) return;
            ItemStack real = e.getEquipment().getItem(slot);
            for (Player o : e.getWorld().getPlayers()) {
                if (!o.equals(e)) o.sendEquipmentChange(e, slot, real == null ? new ItemStack(Material.AIR) : real);
            }
        });
        return true;
    }

    // ------------------------------------------------------------------ shared VFX blocks
    /** Flaming meteor streaking from start to target, then explosion. */
    static void meteor(Ctx c, Location start, Location target, Material core, Material shell, double rad, double dmg, Material[] debris) {
        final Location tgt = target.clone();
        final Vector d = tgt.toVector().subtract(start.toVector());
        final double len = d.length();
        if (len < 1) return;
        final Vector dir = d.clone().multiply(1.0 / len);
        final int ticks = 8;
        final BlockDisplay sh = c.keep(V.rod(start, start.clone().add(dir), 1.5f, shell), ticks + 12);
        final BlockDisplay co = c.keep(V.rod(start, start.clone().add(dir), 0.7f, core), ticks + 12);
        start.getWorld().playSound(start, "minecraft:entity.blaze.shoot", 1f, 0.5f);
        c.repeat(1, ticks, i -> {
            double u = (i + 1) / (double) ticks;
            Location head = start.clone().add(dir.clone().multiply(len * u));
            Location tail = start.clone().add(dir.clone().multiply(Math.max(0, len * u - 7)));
            V.setRod(sh, tail, head, 1.5f);
            V.setRod(co, tail, head, 0.7f);
            head.getWorld().spawnParticle(Particle.FLAME, head, 6, 0.4, 0.4, 0.4, 0.02);
            if (i == ticks - 1) {
                V.shrinkRod(sh, 2);
                V.shrinkRod(co, 2);
                c.boom(tgt, rad, dmg);
                V.impact(c, tgt, rad, core, debris);
            }
        });
    }

    static void strikeFrom(Ctx c, Location from, Location at, double dmg, double rad) {
        at.getWorld().strikeLightningEffect(at);
        V.bolt(c, from, at, Material.WHITE_CONCRETE, Material.YELLOW_STAINED_GLASS, 6);
        V.shock(c, at, rad + 1.5, 6, Material.YELLOW_CONCRETE, 0.25f);
        Fx.p(at, Particle.ELECTRIC_SPARK, 40, 0.6, 0.4);
        for (LivingEntity e : c.foes(at, rad)) {
            c.hurt(e, dmg);
            c.eff(e, PotionEffectType.SLOWNESS, 30, 1);
            c.push(e, new Vector(0, 0.5, 0));
        }
    }

    static void strike(Ctx c, Location at, double dmg, double rad) {
        strikeFrom(c, at.clone().add((Math.random() - 0.5) * 5, 24, (Math.random() - 0.5) * 5), at, dmg, rad);
    }

    /** A vertical clock face (ring, tick marks, two hands). */
    static void clock(Ctx c, Location center, Vector fwd, double r, int times, double spin, int life) {
        Vector f = fwd.clone();
        f.setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        f.normalize();
        final Vector side = new Vector(-f.getZ(), 0, f.getX());
        final Location cc = center.clone();
        V.ringStatic(c, cc, f, r, 24, 0.16f, Material.GOLD_BLOCK, life);
        V.ringStatic(c, cc, f, r * 0.9, 24, 0.08f, Material.WHITE_CONCRETE, life);
        for (int k = 0; k < 12; k++) {
            double a = Math.PI * 2 * k / 12;
            Location p0 = cc.clone().add(side.clone().multiply(Math.cos(a) * r * 0.78)).add(0, Math.sin(a) * r * 0.78, 0);
            Location p1 = cc.clone().add(side.clone().multiply(Math.cos(a) * r * 0.92)).add(0, Math.sin(a) * r * 0.92, 0);
            c.keep(V.rod(p0, p1, k % 3 == 0 ? 0.2f : 0.1f, Material.WHITE_CONCRETE), life);
        }
        final BlockDisplay h1 = c.keep(V.rod(cc, cc.clone().add(0, 1, 0), 0.22f, Material.WHITE_CONCRETE), life);
        final BlockDisplay h2 = c.keep(V.rod(cc, cc.clone().add(0, 1, 0), 0.14f, Material.GOLD_BLOCK), life);
        c.repeat(2, times, i -> {
            double a1 = spin * i, a2 = spin * i * 12;
            V.setRod(h1, cc, cc.clone().add(side.clone().multiply(Math.cos(a1) * r * 0.5)).add(0, Math.sin(a1) * r * 0.5, 0), 0.22f);
            V.setRod(h2, cc, cc.clone().add(side.clone().multiply(Math.cos(a2) * r * 0.8)).add(0, Math.sin(a2) * r * 0.8, 0), 0.14f);
        });
    }

    /** Vertical swirling portal ring. */
    static void portal(Ctx c, Location at, Vector fwd, double r, int life, Material m) {
        Vector f = fwd.clone();
        f.setY(0);
        if (f.lengthSquared() < 1e-4) f = new Vector(0, 0, 1);
        f.normalize();
        final Vector fv = f;
        final Location cc = at.clone().add(0, r + 0.1, 0);
        final List<BlockDisplay> a = V.ringStatic(c, cc, fv, r, 20, 0.16f, m, life + 8);
        final List<BlockDisplay> b = V.ringStatic(c, cc, fv, r * 0.72, 16, 0.1f, Material.WHITE_CONCRETE, life + 8);
        c.repeat(2, Math.max(1, life / 2), i ->
                V.placeRing(b, cc, new Vector(fv.getX(), Math.sin(i * 0.5), fv.getZ()), r * 0.72, 0.1f));
        Fx.p(cc, Particle.REVERSE_PORTAL, 30, r * 0.5, 0.1);
        V.later(life, () -> {
            for (BlockDisplay d : a) V.shrinkRod(d, 3);
            for (BlockDisplay d : b) V.shrinkRod(d, 3);
        });
    }

    /** Static helix made of rods (roots, vines, ice). */
    static void helixRods(Ctx c, Location base, double r, double h, double turns, int segs, Material m, float t, int life) {
        Location prev = null;
        for (int i = 0; i <= segs; i++) {
            double u = i / (double) segs;
            double a = u * turns * Math.PI * 2;
            Location p = base.clone().add(Math.cos(a) * r, u * h, Math.sin(a) * r);
            if (prev != null) V.line(c, prev, p, t, m, life);
            prev = p;
        }
    }

    // ================================================================== powers
    static void register() {
        // ================================================================= A
        r('A', "The Aerial", "#1DE9B6", BossBar.Color.GREEN,
          "Gale Slash", "Dash in the direction you are LOOKING - forward, up or down - in a burst of wind that launches everything you pass through.", 60, c -> {
              final Vector d = c.dir();
              Vector v = d.clone().multiply(2.0);
              v.setY(Math.max(0.1, Math.min(1.0, v.getY())));   // can dash upward too (capped so it is not a rocket)
              c.sfx(c.loc(), "minecraft:entity.player.attack.sweep", 1.2f, 0.7f);
              c.p.setVelocity(v);
              V.shock(c, c.loc(), 4, 7, c.conc(), 0.25f);
              final Vector flatPush = d.clone().setY(0).multiply(0.5);
              Set<UUID> hit = new HashSet<>();
              c.repeat(1, 10, i -> {
                  c.p.setFallDistance(0f);
                  Location here = c.loc().add(0, 1, 0);
                  Fx.p(here, Particle.CLOUD, 6, 0.35, 0.02);
                  // blue ring of wind opening around you as you glide
                  if (i % 2 == 0) {
                      Fx.disc(here.clone().add(d.clone().multiply(0.6 + i * 0.05)), d, 1.2 + i * 0.12, 28, Color.fromRGB(40, 140, 255), 1.5f);
                      Fx.disc(here, d, 0.9 + i * 0.1, 20, Color.fromRGB(190, 235, 255), 0.9f);
                  }
                  for (LivingEntity e : c.foes(here, 2.6)) {
                      if (!hit.add(e.getUniqueId())) continue;
                      c.hurt(e, c.dmg(4));
                      c.push(e, new Vector(0, 0.7, 0).add(flatPush));
                      c.eff(e, PotionEffectType.SLOWNESS, 30, 1);
                  }
              });
          },
          "Tempest Sovereign", "Become the wind itself: fast and tougher. Your sword hits run in a 3-hit cycle: the 1st hit marks the foe with a spinning cyan wind sigil, a glowing outline and a wind icon over their head; the 2nd adds a sharp wind slash that keeps them in your reach (slightly less knockback); the 3rd bursts a crescent wind slash for bonus damage with no extra knockback. Every foe has its own mark that fades after 6 seconds.", 1020, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.SPEED, tot, 2);
              c.selfStatus("dmgin", tot, 0.75);
              c.selfStatus("dmgout", tot, 1.15);  // melee hits only; bonus hits below have their own numbers
              c.sfx(c.loc(), "minecraft:entity.ender_dragon.flap", 2f, 0.6f);
              V.shock(c, c.loc(), c.r(10), 14, c.conc(), 0.4f);
              // Every foe you hit gets its OWN mark (rings, outline, icon) with its own 6 s timer and its own 3-hit cycle.
              final int life = Math.max(40, c.tk(6));
              final int[] now = {0};
              final java.util.Map<UUID, WindMark> marks = new java.util.LinkedHashMap<>();
              c.onEnd(() -> {                                   // the ultimate is over: no ring survives it
                  for (WindMark m : marks.values()) m.dispose();
                  marks.clear();
              });
              c.ult.onGone = id -> {                            // target died / logged out / vanished
                  WindMark m = marks.remove(id);
                  if (m != null) m.dispose();
              };
              c.ult.onHit = victim -> {
                  final UUID vid = victim.getUniqueId();
                  Vector face = victim.getLocation().toVector().subtract(c.loc().toVector()).setY(0);
                  if (face.lengthSquared() < 0.01) face = c.flat(); else face.normalize();
                  final Vector fv = face;
                  final Location vl = victim.getLocation();
                  WindMark m = marks.get(vid);
                  if (m != null && (now[0] >= m.expireAt || !m.alive())) { m.dispose(); marks.remove(vid); m = null; }
                  if (m == null) {
                      // 1st hit: mark the foe
                      while (marks.size() >= 8) {                // hard cap: never an unbounded number of rings
                          java.util.Iterator<WindMark> oldest = marks.values().iterator();
                          oldest.next().dispose();
                          oldest.remove();
                      }
                      m = new WindMark(victim);
                      marks.put(vid, m);
                      c.eff(victim, PotionEffectType.GLOWING, life, 0);   // outlined, like the Hunt mark
                      m.icon = c.keep(Fx.icon(vl.clone().add(0, victim.getHeight() + 0.65, 0), Fx.ICON_WIND, 1.5f), 0);
                      V.smooth(m.icon, 2, 2);
                      m.ringA.addAll(V.ringStatic(c, vl.clone().add(0, 1, 0), new Vector(0.2, 1, 0.1), 1.0, 18, 0.09f, Material.CYAN_CONCRETE, 0));
                      m.ringB.addAll(V.ringStatic(c, vl.clone().add(0, 1, 0), new Vector(1, 0.2, 0.3), 0.8, 16, 0.07f, Material.WHITE_CONCRETE, 0));
                      PowersAM.smoothAll(m.ringA, 2);
                      PowersAM.smoothAll(m.ringB, 2);
                      c.sfx(vl, "minecraft:entity.phantom.flap", 1.2f, 1.6f);
                      Fx.p(vl.clone().add(0, 1, 0), Particle.CLOUD, 20, 0.5, 0.05);
                      m.stage = 1;
                      m.expireAt = now[0] + life;
                      return;
                  }
                  if (m.stage == 1) {
                      // 2nd hit: slightly less knockback, so the foe stays inside the fight
                      AttributeInstance kb = victim.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
                      if (kb != null) {
                          final double old = kb.getBaseValue();
                          kb.setBaseValue(Math.min(1.0, old + 0.4));
                          Bukkit.getScheduler().runTaskLater(c.pl, () -> kb.setBaseValue(old), 3L);
                      }
                      c.later(1, () -> {
                          V.crescent(c, victim.getLocation().add(0, 1.0, 0), fv, 2.8, 25, 0x18FFFF, 0x05080C, 7);
                          c.sfx(vl, "minecraft:entity.player.attack.sweep", 1f, 1.5f);
                          c.hurtStill(victim, c.dmg(2.5));
                      });
                      m.stage = 2;
                      m.expireAt = now[0] + life;                // every landed hit refreshes this foe's timer
                      return;
                  }
                  // 3rd hit: crescent burst; the mark is spent and its rings go with it
                  c.later(1, () -> {
                      Location from = c.loc().add(0, 1.2, 0).add(fv.clone().multiply(1.0));
                      V.crescent(c, from, fv, 3.8, -15, 0x18FFFF, 0x05080C, 9);
                      V.crescent(c, from.clone().add(0, 0.3, 0), fv, 3.2, 35, 0x18FFFF, 0x05080C, 9);
                      c.sfx(vl, "minecraft:entity.player.attack.sweep", 1.5f, 0.6f);
                      Fx.p(victim.getLocation().add(0, 1, 0), Particle.CLOUD, 25, 0.5, 0.08);
                      c.hurtStill(victim, c.dmg(5));             // bonus damage, no extra knockback
                  });
                  m.dispose();
                  marks.remove(vid);
              };
              c.during(2, i -> {
                  now[0] = i * 2;
                  java.util.Iterator<WindMark> it = marks.values().iterator();
                  while (it.hasNext()) {
                      WindMark m = it.next();
                      if (now[0] >= m.expireAt || !m.alive()) { m.dispose(); it.remove(); continue; }   // own expiry / target gone
                      LivingEntity t = m.target;
                      Location mid = t.getLocation().add(0, t.getHeight() * 0.55, 0);
                      if (m.icon != null) Fx.mv(m.icon, t.getLocation().add(0, t.getHeight() + 0.65, 0));
                      double a = i * 0.35;
                      V.placeRing(m.ringA, mid, new Vector(Math.cos(a) * 0.4, 1, Math.sin(a) * 0.4), 1.0, 0.09f);
                      V.placeRing(m.ringB, mid, new Vector(Math.sin(a * 1.3), 0.3, Math.cos(a * 1.3)), 0.8, 0.07f);
                  }
              });
          });

        // ================================================================= B
        r('B', "The Beast", "#FF7043", BossBar.Color.YELLOW,
          "Savage Leap", "Pounce in the direction you are looking in a streak of fire-orange light; where you land, three anime claw slashes rip out in front of you, hurting foes and leaving them bleeding (claw mark over their head, armour-piercing bleed for a few seconds).", 45, c -> {
              Vector d = c.dir();
              Vector v = d.clone().multiply(1.5);
              v.setY(Math.max(0.45, Math.min(0.9, v.getY() + 0.3)));
              c.p.setVelocity(v);
              c.sfx(c.loc(), "minecraft:entity.ravager.roar", 1f, 1.4f);
              final Location[] prev = {c.loc().add(0, 1, 0)};
              c.repeat(1, 10, i -> {
                  Location now = c.loc().add(0, 1, 0);
                  V.line(c, prev[0], now, 0.2f, Material.ORANGE_CONCRETE, 4);
                  Fx.p(now, Particle.FLAME, 3, 0.2, 0.01);
                  prev[0] = now;
                  c.p.setFallDistance(0f);
              });
              c.later(10, () -> {
                  Location at = c.loc().add(0, 1.1, 0);
                  Vector f = c.flat();
                  c.sfx(at, "minecraft:entity.player.attack.sweep", 1.4f, 0.6f);
                  for (int k = -1; k <= 1; k++) V.crescent(c, at.clone().add(0, k * 0.25, 0), f, 3.0, k * 38, 0xFF7043, 0x1A0F0A, 7);
                  Location hitC = c.loc().add(f.clone().multiply(2.0));
                  for (LivingEntity e : c.foes(hitC, c.r(4.0))) {
                      c.hurt(e, c.dmg(4));
                      Mark.icon(c, e, Fx.ICON_CLAW, 80, 1.3f);
                      c.repeat(10, 8, q -> { if (e.isValid()) PowersAM.spikeDrain(c, e, 0.5 * c.dm); });
                  }
              });
          },
          "Primal Rampage", "Awaken the beast: you are fast, strong and tougher. Every sword hit rips three anime claw slashes through the foe and leaves them bleeding (claw mark over their head); every 4th hit is a roar that shakes everyone around you.", 1020, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I (was II); no damage multiplier on top, no lifesteal
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              c.sfx(c.loc(), "minecraft:entity.ravager.roar", 2f, 0.6f);
              V.shock(c, c.loc(), c.r(12), 12, Material.ORANGE_CONCRETE, 0.4f);
              V.sigil(c, c.loc(), 4.0, 24, 0xFF7043);
              final int[] hits = {0};
              c.ult.onHit = victim -> {
                  hits[0]++;
                  final Vector fv = victim.getLocation().toVector().subtract(c.loc().toVector()).setY(0);
                  final Vector face = fv.lengthSquared() < 0.01 ? c.flat() : fv.normalize();
                  c.later(1, () -> {
                      Location at = victim.getLocation().add(0, 1.0, 0);
                      for (int k = -1; k <= 1; k++) V.crescent(c, at.clone().add(0, k * 0.2, 0), face, 2.6, k * 40, 0xFF7043, 0x1A0F0A, 6);
                      c.sfx(at, "minecraft:entity.player.attack.sweep", 1.2f, 0.7f);
                      c.hurtStill(victim, c.dmg(1.5));
                      Mark.icon(c, victim, Fx.ICON_CLAW, 60, 1.3f);
                  });
                  if (hits[0] % 4 == 0) {
                      c.sfx(c.loc(), "minecraft:entity.ravager.roar", 1.5f, 0.8f);
                      V.shock(c, c.loc(), c.r(7), 8, Material.ORANGE_CONCRETE, 0.3f);
                      for (LivingEntity e : c.foes(c.loc(), c.r(7))) {
                          c.eff(e, PotionEffectType.SLOWNESS, 30, 1);
                          c.hurtStill(e, c.dmg(1.5));
                      }
                  }
              };
              c.during(4, i -> {
                  Location me = c.loc().add(0, 1, 0);
                  Fx.dust(me, c.col, 1.6f, 6, 0.6);
                  Fx.p(me, Particle.FLAME, 2, 0.5, 0.01);
              });
          });

        // ================================================================= C
        r('C', "The Chrono", "#5CE1E6", BossBar.Color.BLUE,
          "Rewind", "Spin a clock backwards and snap back to where you stood a few seconds ago, recovering the health you had then.", 60, c -> {
              Deque<Soulbound.Snap> h = c.pl.history.get(c.id());
              if (h == null || h.isEmpty()) { c.fail("Not enough time has passed to rewind."); return; }
              Soulbound.Snap s = h.peekFirst();
              Location from = c.loc();
              V.shock(c, from, 3.5, 8, c.conc(), 0.2f);
              clock(c, from.clone().add(0, 1.6, 0), c.flat(), 1.3, 10, -0.5, 24);
              c.p.teleport(s.loc);
              c.p.setFallDistance(0f);
              c.heal(Math.max(0, s.health - c.p.getHealth()));
              V.shock(c, c.loc(), 3.5, 8, c.conc(), 0.2f);
              V.line(c, from.clone().add(0, 1, 0), c.loc().add(0, 1, 0), 0.12f, c.glass(), 10);
              Fx.p(c.loc().add(0, 1, 0), Particle.REVERSE_PORTAL, 40, 0.5, 0.2);
              c.sfx(c.loc(), "minecraft:block.respawn_anchor.charge", 1f, 1.5f);
          },
          "Za Warudo", "Time slows to a crawl. A giant golden clock appears and every foe nearby is dragged into slow motion while you move and strike freely.", 1200, 75, c -> {
              Location center = c.loc();
              double R = c.r(32);
              int tot = c.ult.total;
              Set<UUID> seen = new HashSet<>();
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(center, "minecraft:entity.warden.sonic_boom", 2f, 0.7f);
              V.shock(c, center, R, 20, Material.GOLD_BLOCK, 0.5f);
              V.shock(c, center, R * 0.6, 14, Material.WHITE_CONCRETE, 0.3f);
              clock(c, center.clone().add(0, 11, 0), c.flat(), 6.0, Math.max(1, tot / 2), 0.1, 0);
              Runnable scan = () -> {
                  for (LivingEntity e : c.foes(center, R)) {
                      // slow, NOT frozen: they can still move and fight, just in slow motion
                      c.eff(e, PotionEffectType.SLOWNESS, 50, 3);
                      if (seen.add(e.getUniqueId())) V.shock(c, e.getLocation(), 1.6, 6, Material.GOLD_BLOCK, 0.12f);
                  }
              };
              scan.run();
              c.during(10, i -> {
                  scan.run();
                  if (i % 4 == 0) V.shock(c, c.loc(), 6, 10, c.conc(), 0.12f);
              });
          });

        // ================================================================= D
        r('D', "The Decay", "#6B8E23", BossBar.Color.GREEN,
          "Withering Touch", "Hurl a green thorn spike at the foe under your crosshair. It sticks into their body for 3-4 seconds, withering them and hurting them every half second. No target under the crosshair = no throw.", 45, c -> {
              final LivingEntity t = c.aim(24);
              if (t == null) { c.fail("No valid target found!"); return; }
              c.sfx(c.loc(), "minecraft:entity.arrow.shoot", 1f, 0.7f);
              c.sfx(c.loc(), "minecraft:entity.wither.shoot", 0.6f, 1.6f);
              final int stick = c.tk(3.5);
              // anime thorn streak: a spiky green light flies in a curve and sticks into the foe
              Mark.path(c, c.eye().add(c.dir().multiply(0.6)).add(0, -0.35, 0), t, 0x76FF03, 0x1B5E20, 3);
              c.later(3, () -> {
                  if (!t.isValid()) return;
                  Location chest = t.getLocation().add(0, t.getHeight() * 0.62, 0);
                  c.sfx(chest, "minecraft:entity.arrow.hit", 1.2f, 0.6f);
                  Fx.burst(chest, c.col, 20, 0.4);
                  V.ringRgb(c, t.getLocation(), 0.4, 1.8, 6, 0x76FF03);
                  c.hurt(t, c.dmg(2));
                  c.eff(t, PotionEffectType.WITHER, stick, 0);
                  Mark.icon(c, t, Fx.ICON_THORN, stick, 1.4f);
                  c.repeat(10, Math.max(1, stick / 10), i -> {
                      if (!t.isValid()) return;
                      spikeDrain(c, t, 0.8 * c.dm);
                      Location ch = t.getLocation().add(0, t.getHeight() * 0.62, 0);
                      Fx.dust(ch, c.col, 1.6f, 6, 0.3);
                      for (int k = 0; k < 4; k++) {
                          double ang = Math.random() * Math.PI * 2;
                          V.beamNow(ch, ch.clone().add(Math.cos(ang) * 0.6, 0.2, Math.sin(ang) * 0.6), 0x76FF03, 0.8f, 0.2);
                      }
                  });
              });
          },
          "Rot Dominion", "Your domain of decay (as wide as the Shadow's) turns the ground green with rot and fills it with thorn spikes. Foes wither, starve and weaken inside it, bone spikes erupt under them every few seconds, and anyone who WALKS on the thorns gets pricked (about 1 heart per 2 seconds of walking, even through armour).", 1020, 90, c -> {
              final Location center = c.loc();
              final double R = c.r(26);
              int tot = c.ult.total;
              final Random rnd = new Random();
              c.sfx(center, "minecraft:entity.wither.spawn", 1f, 0.6f);
              c.selfStatus("dmgin", tot, 0.8);
              c.self(PotionEffectType.REGENERATION, tot, 0);
              c.self(PotionEffectType.STRENGTH, tot, 0);
              V.shock(c, center, R, 16, c.conc(), 0.4f);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, R, 56, 0.25f, Material.MOSS_BLOCK, 0);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, R * 0.55, 32, 0.2f, c.conc(), 0);
              // the domain floor turns green (client-side only, restored when the ultimate ends)
              fakeFloor(c, center, R, new Material[]{Material.MOSS_BLOCK, Material.GREEN_TERRACOTTA, Material.GREEN_CONCRETE, Material.MOSS_BLOCK, Material.LIME_TERRACOTTA});
              // a field of thorn spikes sticking out of the ground
              final World w0 = center.getWorld();
              for (int k = 0; k < 90; k++) {
                  double a = rnd.nextDouble() * Math.PI * 2;
                  double rr = Math.sqrt(rnd.nextDouble()) * (R - 1);
                  Location g = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                  if (!w0.isChunkLoaded(g.getBlockX() >> 4, g.getBlockZ() >> 4)) continue;
                  g.setY(Ctx.groundY(g) - 0.05);
                  double h = 0.55 + rnd.nextDouble() * 0.6;
                  Location tip = g.clone().add((rnd.nextDouble() - 0.5) * 0.25, h, (rnd.nextDouble() - 0.5) * 0.25);
                  c.keep(V.rod(g, tip, 0.13f, k % 2 == 0 ? Material.GREEN_CONCRETE : Material.LIME_CONCRETE), 0);
              }
              c.during(10, i -> {
                  List<LivingEntity> fs = c.foes(center, R);
                  for (LivingEntity e : fs) {
                      c.eff(e, PotionEffectType.HUNGER, 40, 3);
                      c.eff(e, PotionEffectType.WEAKNESS, 40, 1);
                      c.eff(e, PotionEffectType.SLOWNESS, 40, 0);
                      if (i % 30 == 0) c.eff(e, PotionEffectType.WITHER, 60, 0);
                  }
                  // bone spikes: a couple of foes every 4 seconds, with a short warning before they hit
                  if (i % 20 == 0 && !fs.isEmpty()) {
                      for (int k = 0; k < Math.min(2, fs.size()); k++) {
                          final Location at = fs.get(rnd.nextInt(fs.size())).getLocation();
                          V.ring(c, at, 1.8, 0.7, 12, Material.WHITE_CONCRETE, 0.1f);
                          c.later(12, () -> {
                              V.earthPillar(c, at, 0.9f, 4.5f, Material.BONE_BLOCK, Material.WHITE_CONCRETE, 3, 8, 8);
                              at.getWorld().playSound(at, "minecraft:entity.skeleton.hurt", 1f, 0.6f);
                              for (LivingEntity e : c.foes(at, 1.8)) {
                                  c.hurt(e, c.dmg(3));
                                  c.push(e, new Vector(0, 0.6, 0));
                              }
                          });
                      }
                  }
                  for (int k = 0; k < 20; k++) {
                      double a = rnd.nextDouble() * Math.PI * 2;
                      double rr = Math.sqrt(rnd.nextDouble()) * R;
                      Location pt = center.clone().add(Math.cos(a) * rr, 0.3 + rnd.nextDouble() * 0.6, Math.sin(a) * rr);
                      Fx.dust(pt, c.col, 1.8f, 1, 0);
                      Fx.p(pt, Particle.SOUL, 1, 0.1, 0.02);
                  }
              });
              // thorns in the ground: walking foes are pricked. 10 ticks of walking = 0.5 hp, so 2 s of walking = 1 heart
              final Map<UUID, Location> last = new HashMap<>();
              final Map<UUID, Integer> walked = new HashMap<>();
              c.during(5, i -> {
                  Set<UUID> seen = new HashSet<>();
                  for (LivingEntity e : c.foes(center, R)) {
                      UUID id = e.getUniqueId();
                      seen.add(id);
                      Location now = e.getLocation();
                      Location was = last.put(id, now);
                      if (was == null || was.getWorld() != now.getWorld()) continue;
                      double dx = now.getX() - was.getX(), dz = now.getZ() - was.getZ();
                      if (dx * dx + dz * dz < 0.0144 || !e.isOnGround()) continue;   // standing still or in the air
                      int acc = walked.merge(id, 5, Integer::sum);
                      if (acc >= 10) {
                          walked.put(id, 0);
                          spikeDrain(c, e, 0.5);
                          V.earthPillar(c, now, 0.35f, 1.3f, Material.GREEN_CONCRETE, Material.LIME_CONCRETE, 2, 4, 5);
                          Fx.p(now.clone().add(0, 0.2, 0), Particle.HAPPY_VILLAGER, 6, 0.3, 0.02);
                          e.getWorld().playSound(now, "minecraft:block.sweet_berry_bush.pick_berries", 0.8f, 0.8f);
                      }
                  }
                  last.keySet().retainAll(seen);
                  walked.keySet().retainAll(seen);
              });
          });

        // ================================================================= E
        r('E', "The Explosion", "#FF9100", BossBar.Color.YELLOW,
          "Detonate", "Mark the foe under your crosshair with a collapsing rune; after a heartbeat it detonates (no block damage) with heavy damage and knockback. Only the foe you aim at - no target = 'No target detected'.", 90, c -> {
              final LivingEntity t = c.aim(22);
              if (t == null) { c.fail("No valid target found!"); return; }
              Location at = t.getLocation();
              c.sfx(c.loc(), "minecraft:entity.blaze.shoot", 1f, 0.8f);
              Mark.apply(c, t, Fx.ICON_BOMB, 26, 0xFF9100);
              V.sigil(c, at, 2.6, 24, 0xFF9100);
              c.repeat(1, 24, i -> {
                  Location pos = t.isValid() ? t.getLocation() : at;
                  Fx.p(pos.clone().add(0, 1, 0), Particle.FLAME, 3, 0.4, 0.02);
                  if (i == 23) {
                      c.boom(pos, c.r(4), c.dmg(7));
                      V.impact(c, pos, c.r(4.5), Material.ORANGE_CONCRETE, FIRE_DEBRIS);
                  }
              });
          },
          "Mass Detonation", "Meteors fall from the sky at random. Every impact is marked by a red warning ring a moment before it lands, so you can run. You are fire-proof and resistant.", 1080, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.FIRE_RESISTANCE, tot, 0);
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              Random rnd = new Random();
              final int[] wait = {6};
              c.sfx(c.loc(), "minecraft:entity.ender_dragon.growl", 2f, 1.2f);
              c.during(5, i -> {
                  if (--wait[0] > 0) return;
                  wait[0] = 6 + rnd.nextInt(6);   // a meteor every 1.5 - 2.75 seconds
                  Location base = c.loc();
                  List<LivingEntity> fs = c.foes(base, c.r(24));
                  Location at;
                  if (!fs.isEmpty() && rnd.nextInt(3) != 0) {
                      Location fl = fs.get(rnd.nextInt(fs.size())).getLocation();
                      at = fl.clone().add((rnd.nextDouble() - 0.5) * 5, 0, (rnd.nextDouble() - 0.5) * 5);
                  } else {
                      double a = rnd.nextDouble() * Math.PI * 2;
                      double rr = 4 + rnd.nextDouble() * c.r(18);
                      at = base.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                  }
                  final Location tgt = at.clone();
                  tgt.setY(Ctx.groundY(at));
                  V.sigil(c, tgt, c.r(4.5), 24, 0xFF1744);
                  tgt.getWorld().playSound(tgt, "minecraft:block.note_block.bell", 1.2f, 0.6f);
                  c.later(24, () -> meteor(c, tgt.clone().add(8, 26, 5), tgt, Material.MAGMA_BLOCK, Material.ORANGE_STAINED_GLASS, c.r(4.5), c.dmg(5), FIRE_DEBRIS));
              });
          });

        // ================================================================= F
        r('F', "The Flame", "#DD2C00", BossBar.Color.RED,
          "Flame Burst", "Erupt in a ring of fire with pillars of flame: you gain fire resistance, nearby foes burn and are thrown back.", 60, c -> {
              Location l = c.loc();
              c.self(PotionEffectType.FIRE_RESISTANCE, c.tk(10), 0);
              c.sfx(l, "minecraft:entity.blaze.shoot", 1.2f, 0.7f);
              V.shock(c, l, c.r(7), 9, Material.ORANGE_CONCRETE, 0.4f);
              V.shock(c, l, c.r(5), 7, Material.YELLOW_CONCRETE, 0.25f);
              for (int k = 0; k < 10; k++) {
                  double a = Math.PI * 2 * k / 10;
                  Location p = l.clone().add(Math.cos(a) * c.r(5.5), 0, Math.sin(a) * c.r(5.5));
                  V.pillar(c, p, 0.8f, 3.5f + (k % 3), Material.YELLOW_CONCRETE, Material.ORANGE_STAINED_GLASS, 3, 7);
              }
              for (LivingEntity e : c.foes(l, c.r(6.5))) {
                  e.setFireTicks(c.tk(4));
                  c.hurt(e, c.dmg(3));
                  c.push(e, Fx.away(l, e.getLocation()).multiply(0.8).setY(0.35));
              }
          },
          "Sun Sovereign", "A burning sun with spinning rings and flares rises above you. Every few seconds it charges and fires a solar beam at one foe. You are the god of flame.", 1200, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.FIRE_RESISTANCE, tot, 0);
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(c.loc(), "minecraft:entity.ender_dragon.growl", 2f, 0.7f);
              V.shock(c, c.loc(), c.r(22), 16, Material.ORANGE_CONCRETE, 0.45f);
              Location topBase = c.loc().add(0, 15, 0);
              final BlockDisplay core = c.keep(Fx.block(topBase, Material.MAGMA_BLOCK, 4.5f, 4.5f, 4.5f), 0);
              final BlockDisplay shell = c.keep(Fx.block(topBase, Material.ORANGE_STAINED_GLASS, 6.4f, 6.4f, 6.4f), 0);
              V.smooth(core, 4, 4);
              V.smooth(shell, 4, 4);
              final List<BlockDisplay> g1 = V.ringStatic(c, topBase, new Vector(1, 0, 0), 5.5, 16, 0.22f, Material.YELLOW_CONCRETE, 0);
              final List<BlockDisplay> g2 = V.ringStatic(c, topBase, new Vector(0, 0, 1), 5.5, 16, 0.22f, Material.ORANGE_CONCRETE, 0);
              final List<BlockDisplay> g3 = V.ringStatic(c, topBase, new Vector(0, 1, 0), 5.5, 16, 0.22f, Material.RED_CONCRETE, 0);
              final List<BlockDisplay> flares = V.rays(c, topBase, 14, Material.ORANGE_CONCRETE, 0.3f, 0);
              smoothAll(g1, 4);
              smoothAll(g2, 4);
              smoothAll(g3, 4);
              smoothAll(flares, 4);
              final Random rnd = new Random();
              final int[] wait = {10};
              final Map<UUID, Integer> last = new HashMap<>();
              c.during(4, i -> {
                  final Location top = c.loc().add(0, 15, 0);
                  Fx.mv(core, top);
                  Fx.mv(shell, top);
                  double a = i * 0.09;
                  V.placeRing(g1, top, new Vector(Math.cos(a), Math.sin(a), 0.1), 5.6, 0.22f);
                  V.placeRing(g2, top, new Vector(0.1, Math.cos(a * 1.3), Math.sin(a * 1.3)), 5.6, 0.22f);
                  V.placeRing(g3, top, new Vector(Math.sin(a), 0.4, Math.cos(a)), 5.6, 0.22f);
                  for (int k = 0; k < flares.size(); k++) {
                      double aa = k * Math.PI * 2 / flares.size() + i * 0.05;
                      double el = Math.sin(k * 1.7 + i * 0.2) * 0.9;
                      double len = 6.5 + Math.sin(i * 0.4 + k) * 1.8;
                      Vector dir = new Vector(Math.cos(aa) * Math.cos(el), Math.sin(el), Math.sin(aa) * Math.cos(el));
                      V.setRod(flares.get(k), top.clone().add(dir.clone().multiply(3.3)), top.clone().add(dir.clone().multiply(3.3 + len * 0.5)), 0.3f);
                  }
                  // one solar beam every 2-3 seconds, one foe at a time, nobody twice within 8 seconds
                  if (--wait[0] > 0) return;
                  LivingEntity pick = null;
                  int best = Integer.MAX_VALUE;
                  for (LivingEntity e : c.foes(c.loc(), c.r(22))) {
                      int l = last.getOrDefault(e.getUniqueId(), -9999);
                      if (i - l >= 40 && l < best) { best = l; pick = e; }
                  }
                  if (pick == null) { wait[0] = 5; return; }
                  wait[0] = 10 + rnd.nextInt(6);
                  last.put(pick.getUniqueId(), i);
                  final LivingEntity tgt = pick;
                  V.ring(c, tgt.getLocation(), 3.4, 0.8, 20, Material.ORANGE_CONCRETE, 0.16f);
                  c.sfx(top, "minecraft:block.respawn_anchor.charge", 1.5f, 0.8f);
                  c.repeat(2, 10, q -> {
                      if (!tgt.isValid()) return;
                      V.line(c, top, tgt.getLocation().add(0, 1, 0), 0.05f + 0.01f * q, Material.YELLOW_CONCRETE, 2);
                  });
                  c.later(22, () -> {
                      if (!tgt.isValid()) return;
                      Location at = tgt.getLocation();
                      V.line(c, top, at.clone().add(0, 1, 0), 0.9f, Material.ORANGE_STAINED_GLASS, 6);
                      V.line(c, top, at.clone().add(0, 1, 0), 0.35f, Material.WHITE_CONCRETE, 6);
                      V.impact(c, at, 3.5, Material.ORANGE_CONCRETE, FIRE_DEBRIS);
                      c.sfx(at, "minecraft:entity.generic.explode", 1.2f, 0.8f);
                      for (LivingEntity e : c.foes(at, 2.5)) {
                          c.hurt(e, c.dmg(4.5));
                          e.setFireTicks(80);
                      }
                  });
              });
          });

        // ================================================================= G
        r('G', "The Gravity", "#8E24AA", BossBar.Color.PURPLE,
          "Singularity", "Fire a black hole in the direction you are looking. It flies through the air on spinning void rings, and every foe it touches is flung high into the sky and then smashed back into the ground.", 70, c -> {
              Gravity.singularity(c);
          },
          "Event Horizon", "Open a huge domain: the ground turns to dark purple obsidian and blocks tear loose and float upward. Foes inside cannot jump. HOLD right-click to fill your charge bar (the cyan XP bar, like Oblivion), aim at one foe and RELEASE: they are launched into the sky and smashed into the ground.", 1080, 90, c -> {
              Gravity.eventHorizon(c);
          });

        // ================================================================= H
        r('H', "The Hunt", "#B71C1C", BossBar.Color.RED,
          "Mark the Prey", "Aim at a foe: a beam of crimson particles curves from you to them and brands them with a red skull above their head. They glow and slow, and you strike harder and faster against them. No target under your crosshair = no mark.", 60, c -> {
              final LivingEntity t = c.aim(30);
              if (t == null) { c.fail("No valid target found! Aim your crosshair at an enemy."); return; }
              c.sfx(c.loc(), "minecraft:entity.wolf.growl", 1.2f, 0.7f);
              // the crimson path reaches the prey almost instantly (3 ticks) but is still clearly visible
              Mark.path(c, c.eye().add(0, -0.3, 0), t, 0xFF1744, 0x5A0000, 3);
              c.later(3, () -> {
                  if (!t.isValid()) return;
                  c.eff(t, PotionEffectType.GLOWING, c.tk(8), 0);
                  c.eff(t, PotionEffectType.SLOWNESS, c.tk(4), 0);
                  c.self(PotionEffectType.SPEED, c.tk(8), 1);
                  c.selfStatus("dmgout", c.tk(8), 1.3);
                  c.sfx(t.getLocation(), "minecraft:entity.wither.ambient", 1f, 0.6f);
                  V.ringRgb(c, t.getLocation(), 0.5, 3.0, 8, 0xFF1744);
                  V.sigil(c, t.getLocation(), 1.5, Math.min(50, c.tk(8)), 0xFF1744);
                  Mark.icon(c, t, Fx.ICON_SKULL, c.tk(8), 1.4f);
              });
          },
          "Wild Hunt", "Draw a blood pentagram and summon 5 wither skeletons in diamond armour (Protection III) that hunt every foe down; you gain speed and strength.", 1080, 120, c -> {
              int n = 5;
              int tot = c.ult.total;
              Location center = c.loc();
              Random rnd = new Random();
              double rr = c.r(6);
              V.shock(c, center, rr * 1.8, 12, Material.RED_CONCRETE, 0.4f);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, rr, 36, 0.2f, Material.RED_CONCRETE, 0);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, rr * 1.1, 40, 0.1f, Material.WHITE_CONCRETE, 0);
              Location[] star = new Location[5];
              for (int k = 0; k < 5; k++) {
                  double a = Math.PI * 2 * k / 5 - Math.PI / 2;
                  star[k] = center.clone().add(Math.cos(a) * rr, 0.12, Math.sin(a) * rr);
              }
              for (int k = 0; k < 5; k++) c.keep(V.rod(star[k], star[(k + 2) % 5], 0.16f, Material.RED_CONCRETE), 0);
              List<WitherSkeleton> pack = new ArrayList<>();
              for (int i = 0; i < n; i++) {
                  double a = Math.PI * 2 * i / n;
                  Location sp = center.clone().add(Math.cos(a) * 2.5, 0, Math.sin(a) * 2.5);
                  WitherSkeleton ws = c.minion(WitherSkeleton.class, sp, "Hunter of the Hunt", tot, m -> {
                      EntityEquipment eq = m.getEquipment();
                      if (eq != null) {
                          eq.setHelmet(prot3(Material.DIAMOND_HELMET));
                          eq.setChestplate(prot3(Material.DIAMOND_CHESTPLATE));
                          eq.setLeggings(prot3(Material.DIAMOND_LEGGINGS));
                          eq.setBoots(prot3(Material.DIAMOND_BOOTS));
                          eq.setItemInMainHand(new ItemStack(Material.STONE_SWORD));
                          eq.setHelmetDropChance(0f);
                          eq.setChestplateDropChance(0f);
                          eq.setLeggingsDropChance(0f);
                          eq.setBootsDropChance(0f);
                          eq.setItemInMainHandDropChance(0f);
                      }
                      m.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, tot, 0));
                      atk(m, 2.0);          // vanilla 4 + stone sword = 8 per hit; now 6
                  });
                  pack.add(ws);
                  V.pillar(c, sp, 0.7f, 7f, Material.WHITE_CONCRETE, Material.RED_STAINED_GLASS, 5, 18);
                  Fx.p(sp.clone().add(0, 1, 0), Particle.SOUL_FIRE_FLAME, 20, 0.3, 0.05);
              }
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.STRENGTH, tot, 0);
              c.sfx(center, "minecraft:entity.wolf.growl", 2f, 0.6f);
              c.during(20, i -> {
                  c.hunt(pack, 32);
                  List<LivingEntity> fs = c.foes(c.loc(), c.r(30));
                  for (LivingEntity e : fs) c.eff(e, PotionEffectType.GLOWING, 40, 0);
                  if (i % 3 == 0 && !fs.isEmpty()) {
                      LivingEntity e = fs.get(rnd.nextInt(fs.size()));
                      V.slash(c, e.getLocation().add(0, 1, 0), e.getLocation().getDirection(), 2.5, rnd.nextInt(90) - 45, Material.RED_CONCRETE, 0.4f, 6);
                  }
              });
          });

        // ================================================================= I
        r('I', "The Ice", "#4FC3F7", BossBar.Color.BLUE,
          "Frost Nova", "Flash-freeze everything around you: a shockwave of frost and a ring of ice crystals erupt, and foes struck by the ice are rooted in place and cannot be knocked back.", 60, c -> {
              Location l = c.loc();
              double R = c.r(6.5);
              c.sfx(l, "minecraft:block.glass.break", 1f, 0.6f);
              c.sfx(l, "minecraft:entity.player.hurt_freeze", 1f, 0.8f);
              V.shock(c, l, R, 9, c.conc(), 0.35f);
              V.shock(c, l, R * 0.7, 7, Material.WHITE_CONCRETE, 0.2f);
              for (int k = 0; k < 10; k++) {
                  double a = Math.PI * 2 * k / 10;
                  Location b = l.clone().add(Math.cos(a) * R * 0.7, 0, Math.sin(a) * R * 0.7);
                  Location tip = b.clone().add(Math.cos(a) * 0.8, 3.2 + (k % 3) * 0.6, Math.sin(a) * 0.8);
                  V.line(c, b, tip, 0.55f, Material.BLUE_ICE, 28);
                  V.line(c, b.clone().add(0.3, 0, 0.3), tip.clone().add(-0.4, -0.9, 0), 0.3f, Material.PACKED_ICE, 28);
              }
              for (LivingEntity e : c.foes(l, R)) {
                  e.setFreezeTicks(e.getMaxFreezeTicks() + 20);
                  c.root(e, c.tk(3));
                  Mark.apply(c, e, Fx.ICON_FROST, c.tk(3), 0x80D8FF);
                  c.hurtStill(e, c.dmg(2.5));
                  Location g = e.getLocation();
                  V.line(c, g, g.clone().add(0.5, 2.4, 0.3), 0.45f, Material.BLUE_ICE, 36);
                  V.line(c, g, g.clone().add(-0.5, 2.0, -0.3), 0.4f, Material.BLUE_ICE, 36);
                  V.line(c, g, g.clone().add(0.1, 2.8, -0.5), 0.4f, Material.PACKED_ICE, 36);
              }
          },
          "Glacial Era", "Bring down an ice age: the ground turns to ice, a ring of colossal ice spikes erupts along the EDGE of the domain (the inside stays open), and every 5 seconds foes are frozen solid in place for 2 seconds.", 1080, 90, c -> {
              Location center = c.loc();
              double R = c.r(22);
              int tot = c.ult.total;
              Random rnd = new Random();
              c.self(PotionEffectType.SPEED, tot, 1);
              c.selfStatus("dmgin", tot, 0.8);
              c.sfx(center, "minecraft:entity.player.hurt_freeze", 2f, 0.5f);
              V.shock(c, center, R, 16, c.conc(), 0.45f);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, R, 56, 0.3f, Material.LIGHT_BLUE_CONCRETE, 0);
              iceFloor(c, center, R);
              final int ns = 44;
              final BlockDisplay[] sp = new BlockDisplay[ns];
              final Location[] bs = new Location[ns];
              final double[] lx = new double[ns], lz = new double[ns], hs = new double[ns];
              final float[] th = new float[ns];
              for (int k = 0; k < ns; k++) {
                  double a = Math.PI * 2 * k / ns + (rnd.nextDouble() - 0.5) * 0.12;   // evenly around the rim
                  double rr = R - 0.8 + rnd.nextDouble() * 1.2;                         // right on the edge of the domain
                  bs[k] = center.clone().add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
                  bs[k].setY(Ctx.groundY(bs[k]));
                  lx[k] = -Math.cos(a) * 1.5;
                  lz[k] = -Math.sin(a) * 1.5;
                  hs[k] = 6 + rnd.nextInt(10);
                  th[k] = 0.9f + rnd.nextFloat() * 1.0f;
                  sp[k] = c.keep(V.rod(bs[k], bs[k].clone().add(0, 0.3, 0), th[k], k % 3 == 0 ? Material.PACKED_ICE : Material.BLUE_ICE), 0);
              }
              c.repeat(1, 22, t -> {
                  double u = (t + 1) / 22.0;
                  double e = 1 - (1 - u) * (1 - u);
                  for (int k = 0; k < ns; k++) {
                      Location tip = bs[k].clone().add(lx[k] * e, hs[k] * e, lz[k] * e);
                      V.setRod(sp[k], bs[k], tip, th[k] * (float) (0.4 + 0.6 * e));
                  }
              });
              c.during(10, i -> {
                  for (int k = 0; k < 30; k++) {
                      double a = rnd.nextDouble() * Math.PI * 2;
                      double rr = Math.sqrt(rnd.nextDouble()) * R;
                      Fx.p(center.clone().add(Math.cos(a) * rr, 4 + rnd.nextDouble() * 6, Math.sin(a) * rr), Particle.SNOWFLAKE, 1, 0.2, 0.01);
                  }
                  for (LivingEntity e : c.foes(center, R)) {
                      e.setFreezeTicks(e.getMaxFreezeTicks() + 40);
                      c.eff(e, PotionEffectType.SLOWNESS, 40, 1);
                      if (i % 4 == 0) c.hurtStill(e, c.dmg(1.0));
                      if (i % 10 == 9) {   // every 5 seconds: frozen solid for 2 seconds
                          c.freeze(e, 40);
                          Mark.icon(c, e, Fx.ICON_FROST, 40, 1.4f);
                          c.keep(Fx.block(e.getLocation().add(0, 1, 0), Material.LIGHT_BLUE_STAINED_GLASS, 1.5f, 2.4f, 1.5f), 40);
                          V.shock(c, e.getLocation(), 1.8, 6, Material.WHITE_CONCRETE, 0.12f);
                          e.getWorld().playSound(e.getLocation(), "minecraft:block.glass.place", 1f, 0.6f);
                      }
                  }
              });
          });

        // ================================================================= J
        r('J', "The Jail", "#1E88E5", BossBar.Color.BLUE,
          "Cage", "Lock the foe under your crosshair inside a glowing blue prison cube; they cannot move or attack until it shatters.", 75, c -> {
              LivingEntity t = c.aim(22);
              if (t == null) { c.fail("No valid target found!"); return; }
              int ticks = c.tk(3);
              Location at = t.getLocation().add(0, 1, 0);
              for (Entity en : Fx.cage(at, 1.7f, 2.6f, 0.12f, true)) c.keep(en, ticks);
              V.shock(c, t.getLocation(), 3, 8, Material.BLUE_CONCRETE, 0.25f);
              c.eff(t, PotionEffectType.SLOWNESS, ticks, 7);
              c.eff(t, PotionEffectType.JUMP_BOOST, ticks, 128);
              c.status(t, "frozen", ticks, 1);
              c.sfx(at, "minecraft:block.beacon.activate", 1f, 1.8f);
              Mark.icon(c, t, Fx.ICON_LOCK, ticks, 1.4f);
              Location lock = t.getLocation();
              c.repeat(2, Math.max(1, ticks / 2), i -> {
                  if (!t.isValid()) return;
                  Location tl = t.getLocation();
                  if (tl.distanceSquared(lock) > 1.2) {
                      lock.setYaw(tl.getYaw());
                      lock.setPitch(tl.getPitch());
                      t.teleport(lock);
                  }
              });
              c.later(ticks, () -> {
                  c.sfx(at, "minecraft:block.glass.break", 1.2f, 0.8f);
                  Fx.burst(at, c.col, 60, 0.8);
                  V.debris(at, 14, new Material[]{Material.LIGHT_BLUE_STAINED_GLASS, Material.BLUE_CONCRETE, Material.WHITE_CONCRETE}, 0.9, 0.35f);
                  if (t.isValid()) c.hurt(t, c.dmg(3));
              });
          },
          "Judgement Prison", "Slam a gigantic prison cube down around you. Anyone can walk IN, but nobody inside can leave. To let a prisoner out, HOLD right-click on them: your charge bar (the cyan XP bar, like Oblivion) fills, and when it is full RELEASE right-click to fire a harmless ray that frees them (a 'free' icon floats over their head until they walk out). No projectile can cross the walls.", 1140, 90, c -> {
              Location cp = c.loc();
              int tot = c.ult.total;
              float W = (float) (c.r(13) * 2);
              double half = W / 2.0;
              double yMin = cp.getY() - 2;
              double yMax = cp.getY() - 2 + W;
              Location cc = new Location(cp.getWorld(), cp.getX(), cp.getY() - 2 + W / 2.0, cp.getZ());
              for (Entity en : Fx.cage(cc, W, W, 0.5f, true)) c.keep(en, 0);
              c.keep(Fx.insideOut(cc, Material.LIGHT_BLUE_STAINED_GLASS, W - 0.1f, W - 0.1f, W - 0.1f), 0);
              V.shock(c, cp, half * 1.4, 14, Material.BLUE_CONCRETE, 0.45f);
              final Set<UUID> inside = new HashSet<>();
              final Set<UUID> freed = new HashSet<>();
              final Map<UUID, TextDisplay> icons = new HashMap<>();
              for (LivingEntity e : c.foes(cc, half * 1.5)) {
                  if (inBox(e.getLocation(), cc, half, yMin, yMax)) inside.add(e.getUniqueId());
              }
              c.self(PotionEffectType.STRENGTH, tot, 0);
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              c.sfx(cp, "minecraft:block.anvil.land", 2f, 0.5f);
              c.sfx(cp, "minecraft:block.beacon.power_select", 2f, 0.7f);
              final Map<UUID, Boolean> side = new HashMap<>();
              c.during(1, i -> {
                  Set<UUID> seen = new HashSet<>();
                  for (Entity en : cc.getWorld().getNearbyEntities(cc, half + 24, half + 24, half + 24)) {
                      if (!(en instanceof Projectile pr)) continue;
                      boolean in = inBox(pr.getLocation(), cc, half, yMin, yMax);
                      seen.add(pr.getUniqueId());
                      Boolean was = side.put(pr.getUniqueId(), in);
                      if (was != null && was != in) {
                          Fx.p(pr.getLocation(), Particle.END_ROD, 10, 0.2, 0.05);
                          pr.remove();
                      }
                  }
                  side.keySet().retainAll(seen);
              });
              // hold right-click -> bar fills -> release at full: a harmless ray frees the foe under the crosshair
              final Charge ch = new Charge(c, 40);
              c.ult.onUse = ch::use;
              final LivingEntity[] pick = {null};
              c.during(1, i -> {
                  int st = ch.step(i);
                  if (st == Charge.HOLD || st == Charge.FULL) {
                      LivingEntity t = c.aim(40);
                      if (t != null) pick[0] = t;
                      if (pick[0] != null && pick[0].isValid() && i % 3 == 0) {
                          V.beamNow(c.eye().add(0, -0.3, 0), pick[0].getLocation().add(0, 1, 0), 0x40C4FF, 0.8f, 0.6);
                      }
                  } else if (st == Charge.RELEASED) {
                      LivingEntity t = c.aim(40);
                      if (t == null) t = pick[0];
                      pick[0] = null;
                      if (t != null && t.isValid() && inBox(t.getLocation(), cc, half, yMin, yMax)) {
                          Location from = c.eye().add(0, -0.3, 0);
                          Location to = t.getLocation().add(0, 1, 0);
                          V.line(c, from, to, 0.35f, Material.LIGHT_BLUE_CONCRETE, 8);
                          V.line(c, from, to, 0.15f, Material.WHITE_CONCRETE, 8);
                          V.ringRgb(c, t.getLocation(), 0.4, 2.2, 7, 0x40C4FF);
                          c.sfx(t.getLocation(), "minecraft:block.beacon.deactivate", 1.2f, 1.6f);
                          UUID id = t.getUniqueId();
                          freed.add(id);
                          inside.remove(id);
                          Fx.rm(icons.remove(id));
                          icons.put(id, Mark.icon(c, t, Fx.ICON_FREE, tot, 1.4f));
                      }
                  }
              });
              // people: anyone may enter, nobody leaves unless freed
              c.during(2, i -> {
                  if (!inBox(c.loc(), cc, half, yMin, yMax)) return;
                  for (LivingEntity e : c.foes(cc, half * 1.8 + 6)) {
                      Location l = e.getLocation();
                      UUID id = e.getUniqueId();
                      boolean in = inBox(l, cc, half, yMin, yMax);
                      if (freed.contains(id)) {
                          if (!in) { freed.remove(id); Fx.rm(icons.remove(id)); }
                          continue;
                      }
                      if (in) inside.add(id);
                      if (!inside.contains(id)) continue;
                      if (!in) {
                          double mx = half - 0.8;
                          double nx = clamp(l.getX(), cc.getX() - mx, cc.getX() + mx);
                          double nz = clamp(l.getZ(), cc.getZ() - mx, cc.getZ() + mx);
                          double ny = clamp(l.getY(), yMin, yMax - 3);
                          Location to = new Location(l.getWorld(), nx, ny, nz, l.getYaw(), l.getPitch());
                          e.teleport(to);
                          e.setVelocity(new Vector(0, 0, 0));
                          Fx.burst(to.clone().add(0, 1, 0), c.col, 12, 0.3);
                      }
                      if (i % 25 == 0) {
                          c.eff(e, PotionEffectType.WEAKNESS, 60, 0);
                          c.eff(e, PotionEffectType.GLOWING, 60, 0);
                      }
                  }
              });
              c.onEnd(() -> {
                  c.sfx(cc, "minecraft:block.glass.break", 2f, 0.5f);
                  Fx.burst(cc, c.col, 150, half * 0.5);
                  V.debris(cp.clone().add(0, 2, 0), 24, new Material[]{Material.LIGHT_BLUE_STAINED_GLASS, Material.BLUE_CONCRETE, Material.WHITE_CONCRETE}, 1.6, 0.6f);
              });
          });

        // ================================================================= K
        r('K', "The Kraken", "#00838F", BossBar.Color.BLUE,
          "Tidal Lash", "Crack a whip of living water at the foe under your crosshair: it yanks them to your feet and smashes them.", 60, c -> {
              final LivingEntity t = c.aim(20);
              if (t == null) { c.fail("No valid target found! Aim your crosshair at an enemy."); return; }
              c.sfx(c.loc(), "minecraft:entity.dolphin.splash", 1.2f, 0.7f);
              c.hurt(t, c.dmg(3.5));
              Vector pull = c.loc().toVector().subtract(t.getLocation().toVector());
              if (pull.lengthSquared() > 0.04) c.push(t, pull.normalize().multiply(1.3).setY(0.35));
              c.eff(t, PotionEffectType.SLOWNESS, c.tk(2), 1);
              V.shock(c, t.getLocation(), 3.5, 8, c.conc(), 0.3f);
              final int J = 10;
              final BlockDisplay[] seg = new BlockDisplay[J - 1];
              for (int k = 0; k < J - 1; k++) {
                  seg[k] = c.keep(V.rod(c.loc(), c.loc().add(0, 1, 0), 0.3f, k % 2 == 0 ? Material.PRISMARINE : Material.DARK_PRISMARINE), 30);
                  V.smooth(seg[k], 1, 1);
              }
              c.repeat(1, 14, i -> {
                  Location a = c.eye().add(0, -0.4, 0);
                  Location b = t.isValid() ? t.getEyeLocation() : a.clone().add(c.dir().multiply(6));
                  Vector dv = b.toVector().subtract(a.toVector());
                  Vector perp = new Vector(-dv.getZ(), 0, dv.getX());
                  if (perp.lengthSquared() < 1e-4) perp = new Vector(1, 0, 0);
                  perp.normalize();
                  Location[] pts = new Location[J];
                  for (int k = 0; k < J; k++) {
                      double u = k / (double) (J - 1);
                      double env = Math.sin(u * Math.PI);
                      pts[k] = a.clone().add(dv.clone().multiply(u))
                              .add(perp.clone().multiply(Math.sin(u * Math.PI * 2 + i * 0.9) * 0.8 * env))
                              .add(0, Math.sin(u * Math.PI * 3 + i) * 0.35 * env, 0);
                  }
                  for (int k = 0; k < J - 1; k++) V.setRod(seg[k], pts[k], pts[k + 1], (float) (0.36 * (1 - 0.5 * k / (double) J)));
                  Fx.p(pts[J - 1], Particle.SPLASH, 6, 0.3, 0.1);
              });
          },
          "Kraken's Wrath", "Four giant tentacles grow from your back and follow you. RIGHT-CLICK the foe under your crosshair to grab and lift them; LEFT-CLICK to hurl them away (they smash into whatever they hit). Whenever you hit someone with your sword, the tentacles lash them too. No target under the crosshair = no grab.", 1080, 90, c -> {
              int tot = c.ult.total;
              final int n = 4, J = 8;
              final BlockDisplay[][] tr = new BlockDisplay[n][J - 1];
              for (int k = 0; k < n; k++) {
                  for (int j = 0; j < J - 1; j++) {
                      tr[k][j] = c.keep(V.rod(c.loc(), c.loc().add(0, 1, 0), 0.4f, j % 2 == 0 ? Material.DARK_PRISMARINE : Material.PRISMARINE_BRICKS), 0);
                      V.smooth(tr[k][j], 2, 2);
                  }
              }
              c.self(PotionEffectType.DOLPHINS_GRACE, tot, 2);
              c.self(PotionEffectType.WATER_BREATHING, tot, 0);
              c.self(PotionEffectType.STRENGTH, tot, 0);
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              c.sfx(c.loc(), "minecraft:entity.elder_guardian.curse", 1.5f, 0.6f);
              V.shock(c, c.loc(), c.r(14), 14, c.conc(), 0.45f);

              final double[] side = {-0.36, -0.13, 0.13, 0.36};      // where the tentacles sprout on the back
              final double[] rootH = {1.0, 1.35, 1.35, 1.0};
              final Material[] wet = {Material.PRISMARINE, Material.DARK_PRISMARINE, Material.PRISMARINE_BRICKS};
              final LivingEntity[] lash = new LivingEntity[n];
              final int[] lashUntil = new int[n];
              final int[] now = {0};
              final LivingEntity[] held = {null};
              final int[] heldAt = {0};
              final int[] nextUse = {0};
              final int[] nextLash = {0};
              final LivingEntity[] flying = {null};
              final int[] flyAt = {0};
              final Location[] flyPrev = {null};
              final double[] flySpeed = {0};
              final Set<UUID> flyHit = new HashSet<>();
              final Map<UUID, int[]> landed = new HashMap<>();    // foe -> {sword hits landed, time of last hit}

              final Runnable drop = () -> {
                  LivingEntity h = held[0];
                  if (h == null) return;
                  c.pl.status.remove(h.getUniqueId(), "frozen");
                  held[0] = null;
              };
              c.onEnd(() -> {
                  drop.run();
                  if (flying[0] != null) c.pl.status.remove(flying[0].getUniqueId(), "frozen");
              });

              // RIGHT-CLICK: grab the foe under the crosshair (right-click again lets go)
              c.ult.onUse = () -> {
                  if (now[0] < nextUse[0]) return;
                  nextUse[0] = now[0] + 8;
                  if (held[0] != null) { drop.run(); return; }
                  LivingEntity t = c.aim(14);
                  if (t == null) { c.msg("No valid target found!"); return; }
                  int[] lh = landed.get(t.getUniqueId());
                  if (lh == null || now[0] - lh[1] > 200 || lh[0] < 2) {
                      c.msg("Hit twice to activate this ability! (" + (lh == null || now[0] - lh[1] > 200 ? 0 : lh[0]) + "/2).");
                      return;
                  }
                  lh[0] = 0;                                  // the grab uses up the two hits
                  Mark.icon(c, t, Fx.ICON_TENTACLE, 100, 1.4f);
                  held[0] = t;
                  heldAt[0] = now[0];
                  c.status(t, "frozen", 110, 1);          // a grabbed foe cannot hit back
                  c.sfx(t.getLocation(), "minecraft:entity.guardian.attack", 1.2f, 0.6f);
                  Fx.p(t.getLocation().add(0, 1, 0), Particle.SPLASH, 40, 0.6, 0.2);
              };
              // LEFT-CLICK: throw the grabbed foe where you are looking
              c.ult.onLeft = () -> {
                  LivingEntity h = held[0];
                  if (h == null || !h.isValid()) return;
                  held[0] = null;
                  flying[0] = h;
                  flyAt[0] = now[0];
                  flyPrev[0] = h.getLocation();
                  flySpeed[0] = 0;
                  flyHit.clear();
                  Vector v = c.dir().multiply(2.1);
                  v.setY(v.getY() + 0.25);
                  h.setVelocity(v);
                  c.status(h, "frozen", 50, 1);
                  lash[0] = h; lash[3] = h;
                  lashUntil[0] = lashUntil[3] = now[0] + 6;
                  c.sfx(h.getLocation(), "minecraft:entity.generic.splash", 1.4f, 0.5f);
                  c.sfx(h.getLocation(), "minecraft:entity.player.attack.sweep", 1.2f, 0.5f);
              };
              // sword hits: the tentacles lash the same foe
              c.ult.onHit = victim -> {
                  int[] lh = landed.computeIfAbsent(victim.getUniqueId(), k -> new int[]{0, 0});
                  if (now[0] - lh[1] > 200) lh[0] = 0;
                  lh[0]++;
                  lh[1] = now[0];
                  if (victim.equals(held[0]) || victim.equals(flying[0]) || now[0] < nextLash[0]) return;
                  nextLash[0] = now[0] + 8;
                  int k1 = (now[0] / 8) % n, k2 = (k1 + 2) % n;
                  lash[k1] = victim; lash[k2] = victim;
                  lashUntil[k1] = lashUntil[k2] = now[0] + 8;
                  c.sfx(victim.getLocation(), "minecraft:entity.generic.splash", 1f, 0.7f);
                  c.later(3, () -> {
                      if (!victim.isValid()) return;
                      Fx.p(victim.getLocation().add(0, 1, 0), Particle.SPLASH, 30, 0.5, 0.2);
                      c.hurtStill(victim, c.dmg(2.0));
                  });
              };
              // holding / flying physics
              c.during(1, i -> {
                  LivingEntity h = held[0];
                  if (h != null) {
                      if (!h.isValid() || now[0] - heldAt[0] > 100) drop.run();
                      else {
                          Location hp = c.eye().add(c.dir().multiply(3.2)).add(0, 0.5, 0);
                          Location hc = h.getLocation().add(0, h.getHeight() * 0.5, 0);
                          Vector v = hp.toVector().subtract(hc.toVector()).multiply(0.5);
                          if (v.length() > 1.3) v.normalize().multiply(1.3);
                          h.setVelocity(v);
                          h.setFallDistance(0f);
                      }
                  }
                  LivingEntity f = flying[0];
                  if (f != null) {
                      if (!f.isValid()) { flying[0] = null; return; }
                      int age = now[0] - flyAt[0];
                      Location cur = f.getLocation();
                      double sp = flyPrev[0] != null && flyPrev[0].getWorld() == cur.getWorld() ? cur.distance(flyPrev[0]) : 0;
                      Vector dirNow = cur.toVector().subtract(flyPrev[0].toVector());
                      for (LivingEntity e : c.foes(cur.clone().add(0, 1, 0), 1.6)) {     // bowling into other foes
                          if (e.equals(f) || !flyHit.add(e.getUniqueId())) continue;
                          c.hurt(e, c.dmg(3));
                          c.push(e, dirNow.clone().multiply(0.8).setY(0.4));
                      }
                      boolean crash = age >= 3 && (f.isOnGround() || (flySpeed[0] > 0.8 && sp < flySpeed[0] * 0.4) || age > 40);
                      if (crash) {
                          flying[0] = null;
                          c.pl.status.remove(f.getUniqueId(), "frozen");
                          c.hurt(f, c.dmg(6));
                          c.sfx(cur, "minecraft:entity.generic.explode", 1f, 0.8f);
                          V.impact(c, cur, 3.5, Material.PRISMARINE, wet);
                          for (LivingEntity e : c.foes(cur, 3.5)) {
                              if (e.equals(f)) continue;
                              c.hurt(e, c.dmg(3));
                              c.push(e, Fx.away(cur, e.getLocation()).multiply(0.9).setY(0.5));
                          }
                      }
                      flySpeed[0] = sp;
                      flyPrev[0] = cur;
                  }
              });
              // the tentacles themselves
              c.during(2, i -> {
                  now[0] = i * 2;
                  Location base = c.loc();
                  Vector f = c.flat();
                  Vector sd = new Vector(-f.getZ(), 0, f.getX());
                  for (int k = 0; k < n; k++) {
                      Location root = base.clone().add(f.clone().multiply(-0.3)).add(sd.clone().multiply(side[k])).add(0, rootH[k], 0);
                      LivingEntity tg = (k == 0 || k == 3) ? held[0] : null;
                      if (tg == null && lash[k] != null && now[0] <= lashUntil[k]) tg = lash[k];
                      Location[] pts = new Location[J];
                      if (tg != null && tg.isValid()) {
                          Location end = tg.getLocation().add(0, tg.getHeight() * 0.6, 0);
                          Vector dv = end.toVector().subtract(root.toVector());
                          Vector perp = new Vector(-dv.getZ(), 0, dv.getX());
                          if (perp.lengthSquared() < 1e-4) perp = new Vector(1, 0, 0);
                          perp.normalize();
                          for (int j = 0; j < J; j++) {
                              double u = j / (double) (J - 1);
                              double env = Math.sin(u * Math.PI);
                              pts[j] = root.clone().add(dv.clone().multiply(u))
                                      .add(perp.clone().multiply(Math.sin(u * Math.PI * 2 + i * 0.8 + k) * 0.45 * env))
                                      .add(0, Math.sin(u * Math.PI) * 0.7, 0);
                          }
                      } else {
                          // resting pose: the tentacle rises from the back and curls up and away over the shoulders
                          for (int j = 0; j < J; j++) {
                              double u = j / (double) (J - 1);
                              // each tentacle drifts on its own slow, random-looking rhythm
                              double ph = k * 2.399 + j * 0.55;
                              double rise = Math.sin(u * Math.PI * 0.85) * (2.0 + 0.7 * Math.sin(i * 0.07 + k * 1.3)) + Math.sin(i * 0.19 + ph) * 0.35 * u;
                              double back = 0.35 + u * (1.1 + 0.5 * Math.sin(i * 0.05 + k));
                              double wob = (Math.sin(i * 0.22 + ph) + 0.6 * Math.sin(i * 0.37 + ph * 1.7)) * 0.5 * u;
                              pts[j] = root.clone().add(f.clone().multiply(-back))
                                      .add(sd.clone().multiply(side[k] * (1 + u * 2.6) + wob))
                                      .add(0, rise, 0);
                          }
                      }
                      for (int j = 0; j < J - 1; j++) V.setRod(tr[k][j], pts[j], pts[j + 1], (float) (0.34 - j * 0.03));
                  }
              });
          });

        // ================================================================= L
        r('L', "The Lightning", "#FFEB3B", BossBar.Color.YELLOW,
          "Thunderbolt", "Call a thick bolt of lightning (no fire) on the foe under your crosshair. No target under the crosshair = no bolt.", 75, c -> {
              LivingEntity t = c.aim(26);
              if (t == null) { c.fail("No valid target found!"); return; }
              strike(c, t.getLocation(), c.dmg(6.5), c.r(3));
          },
          "Raijin Descent", "Summon a thundercloud above you and become a living storm: you are fast and strong (a little slower than before) while bolts strike every foe.", 960, 90, c -> {
              int tot = c.ult.total;
              Random rnd = new Random();
              c.self(PotionEffectType.SPEED, tot, 1);     // a little slower than before (was Speed III)
              c.self(PotionEffectType.HASTE, tot, 0);     // slower attack speed (was Haste II)
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(c.loc(), "minecraft:item.trident.thunder", 2f, 0.7f);
              V.shock(c, c.loc(), c.r(20), 14, Material.YELLOW_CONCRETE, 0.4f);
              final Material[] cm = {Material.GRAY_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.BLACK_CONCRETE, Material.GRAY_CONCRETE};
              final int np = 8;
              final BlockDisplay[] puffs = new BlockDisplay[np];
              final Vector[] po = new Vector[np];
              Location cb0 = c.loc().add(0, 24, 0);
              for (int k = 0; k < np; k++) {
                  po[k] = new Vector(rnd.nextGaussian() * 5, rnd.nextGaussian() * 1.0, rnd.nextGaussian() * 5);
                  float s = 7f + rnd.nextFloat() * 4f;
                  puffs[k] = c.keep(Fx.block(cb0.clone().add(po[k]), cm[k % 4], s, 2.6f, s), 0);
                  V.smooth(puffs[k], 2, 2);
              }
              c.during(2, i -> {
                  Location cb = c.loc().add(0, 24, 0);
                  for (int k = 0; k < np; k++) Fx.mv(puffs[k], cb.clone().add(po[k]));
                  Location me = c.loc();
                  if (i % 3 == 0) {
                      Location from = me.clone().add(0, 1, 0);
                      Location to = from.clone().add((rnd.nextDouble() - 0.5) * 6, (rnd.nextDouble() - 0.5) * 3, (rnd.nextDouble() - 0.5) * 6);
                      V.bolt(c, from, to, Material.WHITE_CONCRETE, Material.YELLOW_STAINED_GLASS, 3);
                  }
                  if (i % 13 == 0) {
                      List<LivingEntity> fs = c.foes(me, c.r(24));
                      if (!fs.isEmpty()) {
                          Location at = fs.get(rnd.nextInt(fs.size())).getLocation();
                          strikeFrom(c, cb.clone().add(po[rnd.nextInt(np)]), at, c.dmg(4.5), c.r(2.5));
                      }
                  }
                  if (i % 6 == 0) Fx.p(cb, Particle.ELECTRIC_SPARK, 20, 5, 0.1);
              });
          });

        // ================================================================= M
        r('M', "The Mischievous", "#E040FB", BossBar.Color.PINK,
          "Jester's Mark", "Flick a cursed joker at the foe under your crosshair: a curved trail lands on them, a jester icon floats over their head and their slotbar is shuffled into a mess.", 90, c -> {
              final LivingEntity t = c.aim(30);
              if (t == null) { c.fail("No valid target found! Aim your crosshair at an enemy."); return; }
              c.sfx(c.loc(), "minecraft:entity.evoker.celebrate", 1.2f, 1.5f);
              Mark.apply(c, t, Fx.ICON_JESTER, c.tk(5), 0xE040FB);
              c.later(3, () -> {
                  if (!t.isValid() || t.isDead()) return;
                  c.sfx(t.getLocation(), "minecraft:entity.illusioner.cast_spell", 1.2f, 1.7f);
                  if (t instanceof Player tp) shuffleSlots(tp, 9);      // the slotbar (hotbar)
              });
          },
          "Trickster's Deck", "Five playing cards orbit you. HOLD right-click: the player under your crosshair is marked with the jester icon; RELEASE and a card flies at them and shuffles their whole inventory. Only 5 cards per ultimate - every throw leaves one fewer circling you. When the deck is gone you keep your speed until the ultimate ends.", 1080, 120, c -> {
              final int tot = c.ult.total;
              c.self(PotionEffectType.SPEED, tot, 1);
              c.selfStatus("dmgout", tot, 1.15);
              c.sfx(c.loc(), "minecraft:entity.evoker.prepare_summon", 1.5f, 1.3f);
              V.shock(c, c.loc(), c.r(8), 10, c.conc(), 0.3f);
              V.sigil(c, c.loc(), 3.5, 24, c.pw.rgb());

              // the deck: 5 cards circling you horizontally
              final List<ItemDisplay> deck = new ArrayList<>();
              for (int k = 0; k < 5; k++) deck.add(c.keep(V.card(c.loc().add(0, 1.1, 0), k, 0.8f), 0));
              final double[] spin = {0};
              c.during(1, i -> {
                  spin[0] += 0.16;
                  Location base = c.loc().add(0, 1.1, 0);
                  int n = deck.size();
                  for (int k = 0; k < n; k++) {
                      ItemDisplay d = deck.get(k);
                      if (!d.isValid()) continue;
                      double ang = spin[0] + k * Math.PI * 2 / n;
                      Fx.mv(d, base.clone().add(Math.cos(ang) * 1.7, Math.sin(spin[0] * 2 + k) * 0.06, Math.sin(ang) * 1.7));
                      V.cardPose(d, Math.PI / 2 - ang, 0.8f);
                  }
              });

              // HOLD right-click -> the player under the crosshair gets the jester mark; RELEASE -> a card flies at them
              final Charge ch = new Charge(c, 5);
              c.onEnd(ch::reset);
              c.ult.onUse = ch::use;
              final Player[] pick = {null};
              final int[] pickAt = {-1000};
              final int[] nextOk = {0};
              final TextDisplay[] lock = {null};
              c.during(1, i -> {
                  int st = ch.step(i);
                  Player cur = null;
                  if (!deck.isEmpty() && (st == Charge.HOLD || st == Charge.FULL)) {
                      LivingEntity aimed = c.aim(60);
                      if (aimed instanceof Player ap) { cur = ap; pick[0] = ap; pickAt[0] = i; }
                  }
                  if (cur != null) {
                      Location hp = Mark.head(cur, 0.7);
                      if (lock[0] == null || !lock[0].isValid()) {
                          lock[0] = c.keep(Fx.icon(hp, Fx.ICON_JESTER, 1.6f), 0);
                          V.smooth(lock[0], 1, 1);
                      } else {
                          Fx.mv(lock[0], hp);
                      }
                      if (i % 5 == 0) V.ringRgb(c, cur.getLocation(), 0.4, 1.7, 4, 0xE040FB);
                  } else if (lock[0] != null) {
                      Fx.rm(lock[0]);
                      lock[0] = null;
                  }
                  if (st != Charge.RELEASED) return;
                  Player target = pick[0];
                  pick[0] = null;
                  if (deck.isEmpty()) return;
                  if (target == null || !target.isValid() || target.isDead() || i - pickAt[0] > 14 || !c.isFoe(target)) {
                      c.msg("No players detected! Aim your crosshair at a player.");
                      return;
                  }
                  if (i < nextOk[0]) return;
                  nextOk[0] = i + 6;
                  throwCard(c, deck.remove(deck.size() - 1), target);
              });
          });
    }

    /** Randomly reorder the first {@code n} inventory slots of a player (9 = the slotbar, 36 = the whole inventory). */
    static void shuffleSlots(Player t, int n) {
        org.bukkit.inventory.PlayerInventory inv = t.getInventory();
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(inv.getItem(i));
        Collections.shuffle(l);
        for (int i = 0; i < n; i++) inv.setItem(i, l.get(i));
        t.updateInventory();
    }

    /** M ultimate: one playing card leaves the ring, homes in on the player and shuffles their whole inventory on impact. */
    static void throwCard(Ctx c, ItemDisplay card, Player t) {
        final boolean[] done = {false};
        c.sfx(c.loc(), "minecraft:entity.snowball.throw", 1.2f, 1.5f);
        c.repeat(1, 40, i -> {
            if (done[0]) return;
            if (!card.isValid() || !t.isOnline() || t.isDead() || !t.getWorld().equals(card.getWorld())) {
                done[0] = true;
                Fx.rm(card);
                return;
            }
            Location cur = card.getLocation();
            Location goal = t.getLocation().add(0, t.getHeight() * 0.6, 0);
            Vector to = goal.toVector().subtract(cur.toVector());
            double dist = to.length();
            if (dist <= 1.3) {
                done[0] = true;
                Fx.rm(card);
                Fx.burst(goal, c.col, 30, 0.5);
                V.ringRgb(c, t.getLocation(), 0.4, 1.9, 6, 0xE040FB);
                c.sfx(goal, "minecraft:entity.illusioner.cast_spell", 1.2f, 1.7f);
                shuffleSlots(t, 36);                                  // hotbar + the whole inventory
                Mark.icon(c, t, Fx.ICON_JESTER, 50, 1.4f);
                return;
            }
            double step = Math.min(dist, 1.6 + i * 0.12);
            Location next = cur.clone().add(to.normalize().multiply(step));
            Fx.mv(card, next);
            V.cardPose(card, i * 0.9, 0.9f);
            V.dot(next, 0xE040FB, 1.3f);
        });
        c.later(42, () -> {
            if (!done[0]) { done[0] = true; Fx.rm(card); }
        });
    }
}

package dev.soulbound;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Bat;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Vex;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.World;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Powers N - Z. Header lines are kept on one line each so tools/make_docs.py can parse them. */
final class PowersNZ {
    private PowersNZ() {}

    static final Vector UP = PowersAM.UP;
    static final Material[] VOID_DEBRIS = {Material.BLACK_CONCRETE, Material.OBSIDIAN, Material.CRYING_OBSIDIAN};

    static void r(char l, String name, String hex, BossBar.Color bc,
                  String n1, String d1, int cd1, Power.Ability a1,
                  String n2, String d2, int cd2, int sec, Power.Ability a2) {
        Powers.reg(new Power(l, name, hex, bc, n1, d1, cd1, a1, n2, d2, cd2, sec, a2));
    }

    static double ease(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }

    static LivingEntity nearest(Ctx c, Location from, double range) {
        LivingEntity best = null;
        double bd = range * range;
        for (LivingEntity e : c.foes(from, range)) {
            double d = e.getLocation().distanceSquared(from);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    /** A spot in front of the caster whose centre AND neighbours are air, so the rift never sits inside a block. */
    static Location airSpot(Ctx c, double dist) {
        Location eye = c.eye();
        Vector d = c.dir();
        RayTraceResult rt = c.w().rayTraceBlocks(eye, d, dist, FluidCollisionMode.NEVER, true);
        double max = rt != null && rt.getHitPosition() != null ? Math.max(0, rt.getHitPosition().distance(eye.toVector()) - 1.6) : dist;
        for (double t = max; t >= 2.0; t -= 0.5) {
            Location l = eye.clone().add(d.clone().multiply(t));
            if (airAround(l)) return l;
        }
        return null;
    }

    private static boolean airAround(Location l) {
        org.bukkit.block.Block b = l.getBlock();
        if (!b.getType().isAir()) return false;
        int[][] off = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] o : off) {
            if (!b.getRelative(o[0], o[1], o[2]).isPassable()) return false;
        }
        return true;
    }

    /** standing inside a domain ring: within its radius horizontally and close to its floor */
    static boolean inRing(Location l, Location center, double R) {
        if (l.getWorld() != center.getWorld()) return false;
        double dx = l.getX() - center.getX(), dz = l.getZ() - center.getZ();
        return dx * dx + dz * dz <= R * R && Math.abs(l.getY() - center.getY()) <= 10;
    }

    static double k0(float sz) { return (sz % 5) * 0.05; }

    /** animated turned block (centred): grows to sx x sy x sx while rotated about Y */
    static void growYaw(BlockDisplay d, float sx, float sy, double yaw, int ticks) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(ticks);
        Fx.setYawBlock(d, sx, sy, sx, yaw);
    }

    /** Black-sun domain ultimate: the Shadow's old ultimate, now the Null's ("Void Eclipse"). */
    static void eclipse(Ctx c) {
      final Location center = c.loc();
      final double R = c.r(26);
      Random rnd = new Random();
      c.sfx(center, "minecraft:entity.wither.spawn", 1.5f, 0.5f);
      V.shock(c, center, R, 16, Material.PURPLE_CONCRETE, 0.45f);
      Location tb = center.clone().add(0, 20, 0);
      final TextDisplay core = c.keep(Fx.icon(tb, Fx.DISC_BLACKSUN, 4.2f, 8f), 0);
      V.smooth(core, 4, 4);
      final List<BlockDisplay> g1 = V.ringStatic(c, tb, new Vector(1, 0, 0), 5.4, 20, 0.25f, Material.PURPLE_CONCRETE, 0);
      final List<BlockDisplay> g2 = V.ringStatic(c, tb, new Vector(0, 0, 1), 5.4, 20, 0.25f, Material.MAGENTA_CONCRETE, 0);
      final List<BlockDisplay> rays = V.rays(c, tb, 18, Material.PURPLE_CONCRETE, 0.3f, 0);
      PowersAM.smoothAll(g1, 4);
      PowersAM.smoothAll(g2, 4);
      PowersAM.smoothAll(rays, 4);
      V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, R, 56, 0.3f, Material.PURPLE_CONCRETE, 0);
      V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, R * 0.97, 56, 0.12f, Material.MAGENTA_CONCRETE, 0);
      // the domain floor turns black (client-side only, restored when the ultimate ends)
      PowersAM.fakeFloor(c, center, R, new Material[]{Material.BLACKSTONE, Material.BLACK_CONCRETE, Material.POLISHED_BLACKSTONE, Material.OBSIDIAN, Material.BLACKSTONE});
      final Map<UUID, Integer> bolted = new HashMap<>();
      c.onEnd(() -> PowersAM.showGear(c));
      c.during(4, i -> {
          Location base = c.loc();
          Location top = center.clone().add(0, 20, 0);
          double a = i * 0.08;
          V.placeRing(g1, top, new Vector(Math.cos(a), Math.sin(a), 0.1), 5.5, 0.25f);
          V.placeRing(g2, top, new Vector(0.1, Math.cos(a * 1.2), Math.sin(a * 1.2)), 5.5, 0.25f);
          for (int k = 0; k < rays.size(); k++) {
              double aa = k * Math.PI * 2 / rays.size() + i * 0.04;
              double el = Math.sin(k * 2.3 + i * 0.15) * 0.8;
              double len = 6.0 + Math.sin(i * 0.3 + k) * 2.0;
              Vector dir = new Vector(Math.cos(aa) * Math.cos(el), Math.sin(el), Math.sin(aa) * Math.cos(el));
              V.setRod(rays.get(k), top.clone().add(dir.clone().multiply(3.4)), top.clone().add(dir.clone().multiply(3.4 + len * 0.5)), 0.3f);
          }
          // the user's powers only work while standing inside the ring
          boolean inside = inRing(base, center, R);
          if (inside) {
              c.self(PotionEffectType.INVISIBILITY, 30, 0);
              c.self(PotionEffectType.SPEED, 30, 1);
              c.self(PotionEffectType.STRENGTH, 30, 0);
              c.self(PotionEffectType.NIGHT_VISION, 260, 0);
              if (i % 2 == 0) PowersAM.hideGear(c);
          } else if (i % 2 == 0) {
              PowersAM.showGear(c);
          }
          if (!inside) return;
          // foes only suffer while they are standing inside the ring
          for (LivingEntity e : c.foes(center, R + 8)) {
              if (!inRing(e.getLocation(), center, R)) continue;
              c.eff(e, PotionEffectType.DARKNESS, 50, 0);
              c.eff(e, PotionEffectType.SLOWNESS, 30, 0);
          }
          // one shadow bolt every 2 seconds, one foe at a time, nobody twice within 6 seconds
          if (i % 10 == 0) {
              LivingEntity pick = null;
              int best = Integer.MAX_VALUE;
              for (LivingEntity e : c.foes(center, R + 8)) {
                  if (!inRing(e.getLocation(), center, R)) continue;
                  int l = bolted.getOrDefault(e.getUniqueId(), -9999);
                  if (i - l >= 30 && l < best) { best = l; pick = e; }
              }
              if (pick != null) {
                  bolted.put(pick.getUniqueId(), i);
                  V.bolt(c, top, pick.getLocation().add(0, 1, 0), Material.BLACK_CONCRETE, Material.PURPLE_STAINED_GLASS, 5);
                  V.shock(c, pick.getLocation(), 2.0, 6, Material.PURPLE_CONCRETE, 0.12f);
                  c.hurt(pick, c.dmg(2.2));
                  c.sfx(pick.getLocation(), "minecraft:entity.lightning_bolt.thunder", 0.8f, 1.6f);
              }
          }
      });
    }

    /** Walkable floor near a location (searches a few blocks down from just above it, never jumps up through a ceiling). */
    static double groundNear(Location l) {
        org.bukkit.World w = l.getWorld();
        int x = l.getBlockX(), z = l.getBlockZ();
        int top = l.getBlockY() + 1;
        for (int y = top; y >= top - 6 && y >= w.getMinHeight(); y--) {
            org.bukkit.block.Block b = w.getBlockAt(x, y, z);
            if (!b.isPassable() && !b.isLiquid() && w.getBlockAt(x, y + 1, z).isPassable()) return y + 1.0;
        }
        return l.getY();
    }

    /** true if {@code e} has enough open air above it to grow without suffocating in a ceiling */
    static boolean hasRoom(LivingEntity e, double scale) {
        Location l = e.getLocation();
        int need = (int) Math.ceil(e.getHeight() * scale) + 1;
        for (int dy = 0; dy <= need; dy++) {
            if (!l.clone().add(0, dy, 0).getBlock().isPassable()) return false;
        }
        return true;
    }

    /** A spectral sword built from two rods: thin blade + crossguard. {@code base} = pommel, the tip points along {@code dir}. */
    static void placeSword(BlockDisplay blade, BlockDisplay guard, Location base, Vector dir) {
        Vector d = dir.clone();
        if (d.lengthSquared() < 1e-6) d = new Vector(0, 1, 0);
        d.normalize();
        Location g = base.clone().add(d.clone().multiply(0.35));
        V.setRod(blade, g, base.clone().add(d.clone().multiply(2.1)), 0.16f);
        Vector perp = d.clone().crossProduct(new Vector(0, 1, 0));
        if (perp.lengthSquared() < 1e-4) perp = new Vector(1, 0, 0);
        perp.normalize().multiply(0.38);
        V.setRod(guard, g.clone().subtract(perp), g.clone().add(perp), 0.1f);
    }

    /** A spectral sword that hovers at {@code from} for {@code delay} ticks, then streaks into {@code t} and cuts it. */
    static void fireSword(Ctx c, Location from, LivingEntity t, int delay, double dmg) {
        final BlockDisplay blade = c.keep(V.rod(from, from.clone().add(0, 1, 0), 0.1f, Material.WHITE_CONCRETE), 90);
        final BlockDisplay guard = c.keep(V.rod(from, from.clone().add(0, 1, 0), 0.1f, Material.PINK_CONCRETE), 90);
        blade.setGlowing(true);
        blade.setGlowColorOverride(c.col);
        V.smooth(blade, 1, 1);
        V.smooth(guard, 1, 1);
        final int flight = 7;
        c.repeat(1, delay + flight + 2, i -> {
            if (!blade.isValid()) return;
            if (!t.isValid()) { Fx.rm(blade); Fx.rm(guard); return; }
            Location chest = t.getLocation().add(0, t.getHeight() * 0.6, 0);
            if (i < delay) {                         // hovering, tip toward the foe
                placeSword(blade, guard, from.clone().add(0, Math.sin(i * 0.8) * 0.06, 0), chest.toVector().subtract(from.toVector()));
                return;
            }
            int k = i - delay;
            if (k < flight) {                        // streaking in, accelerating
                double u = (k + 1) / (double) flight;
                Location pos = from.clone().add(chest.toVector().subtract(from.toVector()).multiply(u * u));
                placeSword(blade, guard, pos, chest.toVector().subtract(pos.toVector()));
                Fx.p(pos, Particle.END_ROD, 2, 0.04, 0);
            } else if (k == flight) {                // the cut
                c.hurt(t, dmg);
                Fx.burst(chest, c.col, 14, 0.3);
                c.sfx(chest, "minecraft:entity.player.attack.crit", 1f, 1.4f);
                V.shrinkRod(blade, 3);
                V.shrinkRod(guard, 3);
            }
        });
    }

    static void register() {
        // ================================================================= N
        r('N', "The Null", "#2A1B3D", BossBar.Color.PURPLE,
          "Void Rift", "Tear open a black hole in front of you (always in open air, never inside blocks), ringed by spinning void rings, that drags foes in and erases them bit by bit.", 75, c -> {
              final Location at = airSpot(c, 7);
              if (at == null) { c.fail("No open air to tear a rift."); return; }
              final int life = c.tk(4);
              c.sfx(at, "minecraft:block.portal.ambient", 1.5f, 0.5f);
              final BlockDisplay core = c.keep(Fx.block(at, Material.BLACK_CONCRETE, 1.4f, 1.4f, 1.4f), life + 10);
              core.setGlowing(true);
              core.setGlowColorOverride(Color.fromRGB(150, 60, 255));
              final List<BlockDisplay> r1 = V.ringStatic(c, at, new Vector(1, 0, 0), 2.4, 16, 0.12f, Material.PURPLE_STAINED_GLASS, life + 10);
              final List<BlockDisplay> r2 = V.ringStatic(c, at, new Vector(0, 0, 1), 2.4, 16, 0.12f, Material.PURPLE_STAINED_GLASS, life + 10);
              final List<BlockDisplay> disc = V.ringStatic(c, at, new Vector(0.1, 1, 0.1), 3.4, 22, 0.2f, Material.PURPLE_CONCRETE, life + 10);
              PowersAM.smoothAll(r1, 2);
              PowersAM.smoothAll(r2, 2);
              PowersAM.smoothAll(disc, 2);
              V.shock(c, at, c.r(8), 10, Material.PURPLE_CONCRETE, 0.3f);
              c.repeat(2, Math.max(1, life / 2), i -> {
                  double a = i * 0.3;
                  V.placeRing(r1, at, new Vector(Math.cos(a), Math.sin(a), 0.1), 2.4, 0.12f);
                  V.placeRing(r2, at, new Vector(0.1, Math.cos(a * 1.2), Math.sin(a * 1.2)), 2.4, 0.12f);
                  V.placeRing(disc, at, new Vector(0.15, 1, 0.1), 3.4 + Math.sin(a) * 0.3, 0.2f);
                  Fx.p(at, Particle.PORTAL, 30, 1.8, 0.5);
                  Fx.p(at, Particle.SQUID_INK, 4, 0.5, 0.05);
                  if (i % 3 == 0) Fx.pixels(c.pl, at, 5, Material.BLACK_CONCRETE, 0.22f);
                  for (LivingEntity e : c.foes(at, c.r(8))) {
                      Vector pull = at.toVector().subtract(e.getLocation().toVector());
                      if (pull.lengthSquared() > 0.25) c.push(e, pull.normalize().multiply(0.45));
                      if (i % 5 == 0) c.hurt(e, c.dmg(1.6));
                  }
              });
              c.later(life, () -> {
                  Fx.pixels(c.pl, at, 20, Material.BLACK_CONCRETE, 0.3f);
                  V.shock(c, at, 7, 8, Material.PURPLE_CONCRETE, 0.3f);
                  c.sfx(at, "minecraft:entity.generic.explode", 1f, 0.5f);
              });
          },
          "Void Eclipse", "A black sun with a violet corona swallows the sky and the ground inside the ring turns black. While you stand inside the ring you are invisible and lethal; foes standing inside it are plunged into darkness and speared by shadow bolts.", 1140, 90, c -> {
              eclipse(c);
          });

        // ================================================================= O
        r('O', "The Oblivion", "#26C6DA", BossBar.Color.BLUE,
          "Warden's Gaze", "Fix your gaze on the foe under your crosshair: a dark cyan pulse races out and drowns them in the Warden's Darkness. No target under the crosshair = no pulse.", 60, c -> {
              final LivingEntity t = c.aim(30);
              if (t == null) { c.fail("No valid target found!"); return; }
              c.sfx(c.loc(), "minecraft:entity.warden.heartbeat", 1.5f, 0.8f);
              c.sfx(c.loc(), "minecraft:entity.warden.sonic_charge", 1f, 1.2f);
              // a dark aura follows a curved path to the foe and marks them with the warden's eye
              Mark.path(c, c.eye().add(0, -0.3, 0), t, 0x18FFFF, 0x06141A, 3);
              c.later(3, () -> {
                  if (!t.isValid()) return;
                  Fx.p(t.getEyeLocation(), Particle.SQUID_INK, 20, 0.4, 0.05);
                  V.ringRgb(c, t.getLocation(), 0.4, 2.4, 7, 0x18FFFF);
                  c.eff(t, PotionEffectType.DARKNESS, c.tk(8), 0);        // the Warden's darkness
                  c.sfx(t.getLocation(), "minecraft:entity.warden.nearby_closest", 1f, 0.8f);
                  Mark.icon(c, t, Fx.ICON_EYE, c.tk(8), 1.4f);
                  c.repeat(6, 4, i -> {
                      if (!t.isValid()) return;
                      V.ringRgb(c, t.getLocation(), 0.5, 1.8 + i * 0.3, 6, 0x0B7A8A);
                      Fx.p(t.getEyeLocation(), Particle.SQUID_INK, 6, 0.3, 0.02);
                  });
              });
          },
          "Abyssal Warden", "Summon one giant Warden at your side. It never attacks you and never casts Darkness, so the fight stays fair; it only smashes foes that get close to it. HOLD right-click: your XP bar turns cyan and fills from 0 - when it is completely full the Warden unleashes its sonic boom along your crosshair.", 1020, 90, c -> {
              final int tot = c.ult.total;
              final Location sp = c.groundAhead(7);
              sp.setY(groundNear(sp));
              final Warden w = c.minion(Warden.class, sp, "Warden of Oblivion", tot, m -> {
                  m.setAI(false);                 // no AI = no attacks on you, no darkness pulses; the ultimate drives it
                  m.setInvulnerable(true);
                  m.setCollidable(false);
                  AttributeInstance sc = m.getAttribute(Attribute.SCALE);
                  if (sc != null) sc.setBaseValue(2.2);
              });
              c.sfx(sp, "minecraft:entity.warden.emerge", 2.5f, 0.7f);
              c.sfx(sp, "minecraft:entity.warden.roar", 2f, 0.6f);
              V.shock(c, sp, c.r(12), 14, Material.CYAN_CONCRETE, 0.45f);
              V.impact(c, sp, 6, Material.CYAN_CONCRETE, new Material[]{Material.SCULK, Material.DEEPSLATE, Material.CYAN_CONCRETE});

              final int[] tick = {0};
              final int[] lastUse = {-100};
              final int[] charge = {0};
              final int full = 56;                // 56 ticks of holding = 2.8 seconds
              final Set<UUID> hit = new HashSet<>();

              c.onEnd(() -> {
                  c.pl.status.remove(c.id(), "xpcharge");
                  c.p.sendActionBar(Component.empty());
              });
              c.ult.onUse = () -> lastUse[0] = tick[0];     // every right-click packet while you hold the button

              // the sonic boom: from the Warden's chest to wherever your crosshair points
              final Runnable fire = () -> {
                  Location from = w.getLocation().add(0, w.getHeight() * 0.62, 0);
                  Vector dir = c.dir();
                  RayTraceResult rt = c.w().rayTrace(c.eye(), dir, 40, FluidCollisionMode.NEVER, true, 0.5,
                          e -> e instanceof LivingEntity le && c.isFoe(le));
                  Location aim = rt != null && rt.getHitPosition() != null
                          ? rt.getHitPosition().toLocation(c.w()) : c.eye().add(dir.clone().multiply(40));
                  Vector bd = aim.toVector().subtract(from.toVector());
                  double len = bd.length();
                  if (len < 1) return;
                  bd.normalize();
                  c.sfx(from, "minecraft:entity.warden.sonic_boom", 3f, 1f);
                  hit.clear();
                  for (double d = 1; d <= len; d += 1.0) {
                      Location pt = from.clone().add(bd.clone().multiply(d));
                      Fx.p(pt, Particle.SONIC_BOOM, 1, 0, 0);
                      Fx.dust(pt, c.col, 1.6f, 3, 0.15);
                  }
                  for (double d = 1; d <= len; d += 1.5) {
                      Location pt = from.clone().add(bd.clone().multiply(d));
                      for (LivingEntity e : c.foes(pt, 1.7)) {
                          if (!hit.add(e.getUniqueId())) continue;
                          c.hurt(e, c.dmg(6.5));
                          c.push(e, bd.clone().multiply(1.1).setY(0.4));
                      }
                  }
                  V.shock(c, aim, 3, 6, Material.CYAN_CONCRETE, 0.2f);
                  Fx.p(aim, Particle.EXPLOSION, 1, 0, 0);
              };

              // charging (hold right-click) + the Warden following you / smashing close foes
              c.during(1, i -> {
                  tick[0] = i;
                  boolean holding = i - lastUse[0] <= 7;
                  if (holding) {
                      if (charge[0] == 0) c.sfx(w.getLocation(), "minecraft:entity.warden.sonic_charge", 1.5f, 1f);
                      charge[0]++;
                      c.selfStatus("xpcharge", 6, 1);
                      int step = Math.min(25, charge[0] * 25 / full);
                      c.p.sendActionBar(Component.text(String.valueOf((char) (0xE500 + step)) + "\uE5FF")
                              .font(Key.key("soulbound", "xp")));
                      if (charge[0] >= full) {
                          charge[0] = 0;
                          lastUse[0] = -100;               // hold again (new right-click) to charge the next one
                          fire.run();
                      }
                  } else if (charge[0] > 0) {
                      charge[0] = 0;
                      c.p.sendActionBar(Component.empty());
                  }
                  if (i % 10 == 0 && w.isValid()) {
                      // belt and braces: a vanilla Warden pulse (invisible-icon Darkness) near our Warden is wiped at once
                      for (Player pp : w.getWorld().getPlayers()) {
                          PotionEffect pe = pp.getPotionEffect(PotionEffectType.DARKNESS);
                          if (pe != null && !pe.hasIcon() && pp.getLocation().distanceSquared(w.getLocation()) < 26 * 26)
                              pp.removePotionEffect(PotionEffectType.DARKNESS);
                      }
                  }
                  if (i % 2 != 0 || !w.isValid()) return;
                  Location me = c.loc();
                  Vector f = c.flat();
                  Vector sd = new Vector(-f.getZ(), 0, f.getX());
                  Location want = me.clone().subtract(f.clone().multiply(4.5)).add(sd.clone().multiply(3.5));
                  Location cur = w.getLocation();
                  LivingEntity foe = null;
                  double bd2 = 14 * 14;
                  for (LivingEntity e : c.foes(me, 24)) {
                      double d = e.getLocation().distanceSquared(cur);
                      if (d < bd2) { bd2 = d; foe = e; }
                  }
                  Vector look = f.clone();
                  if (foe != null) {
                      Vector toF = foe.getLocation().toVector().subtract(cur.toVector()).setY(0);
                      if (toF.lengthSquared() > 0.01) {
                          toF.normalize();
                          look = toF;
                          want = foe.getLocation().clone().subtract(toF.clone().multiply(3.6));
                      }
                  }
                  Vector mv = want.toVector().subtract(cur.toVector()).setY(0);
                  double dist = mv.length();
                  Location next = cur.clone();
                  if (dist > 40) next = want.clone();
                  else if (dist > 0.4) next.add(mv.normalize().multiply(Math.min(0.7, dist)));
                  next.setY(groundNear(next));
                  next.setDirection(look);
                  w.teleport(next);
                  // a heavy slam on foes that come close to the Warden (about every 2 seconds)
                  if (i % 40 == 0) {
                      List<LivingEntity> near = c.foes(next, 5.5);
                      if (!near.isEmpty()) {
                          c.sfx(next, "minecraft:entity.warden.attack_impact", 2f, 0.8f);
                          V.shock(c, next, 6, 7, Material.CYAN_CONCRETE, 0.3f);
                          for (LivingEntity e : near) {
                              c.hurt(e, c.dmg(4));
                              c.push(e, Fx.away(next, e.getLocation()).multiply(1.0).setY(0.5));
                          }
                      }
                  }
              });
          });

        // ================================================================= P
        r('P', "The Paragon", "#A855F7", BossBar.Color.PURPLE,
          "Imbue", "Open the forge menu: pick a weapon, tool or armour piece, then raise one of its vanilla enchantments by ONE level for experience levels (I = 2, II = 3, III = 4, IV = 5, V and up = 6). Never above the vanilla maximum.", 30, c -> {
              c.pl.paragon.imbue(c);
          },
          "Grandmaster's Forge", "Choose ARMOUR ASCENSION (your four equipped armour pieces) or ARSENAL ASCENSION (every sword, axe, bow, crossbow, trident and tool you carry): every enchantment on them rises one level, past the vanilla maximum, for 90 seconds - then everything is restored exactly. A purple forging circle, rotating amethyst rings and a Paragon crown surround you.", 1020, 90, c -> {
              c.pl.paragon.ultimate(c);
          });

        // ================================================================= Q
        r('Q', "The Quake", "#A1887F", BossBar.Color.WHITE,
          "Fissure", "Split the earth in a glowing jagged crack: stone spikes burst up along it, everything on it is thrown skyward, and the spikes sink back into the ground.", 90, c -> {
              Location start = c.loc();
              Vector d = c.flat();
              Vector perp = new Vector(-d.getZ(), 0, d.getX());
              double len = c.r(14);
              Set<UUID> hit = new HashSet<>();
              final Location[] last = {start.clone().add(0, 0.1, 0)};
              c.sfx(start, "minecraft:entity.iron_golem.damage", 1.5f, 0.5f);
              c.repeat(1, (int) len, i -> {
                  Location pt = start.clone().add(d.clone().multiply(1 + i));
                  Location zz = pt.clone().add(perp.clone().multiply(Math.sin(i * 1.7) * 0.8));
                  zz.setY(Ctx.groundY(zz) + 0.1);
                  V.lineSink(c, last[0], zz, 0.5f, Material.MAGMA_BLOCK, 40);
                  V.lineSink(c, last[0].clone().add(0, 0.03, 0), zz.clone().add(0, 0.03, 0), 0.22f, Material.BLACK_CONCRETE, 40);
                  last[0] = zz;
                  pt.getWorld().spawnParticle(Particle.BLOCK, pt, 20, 0.5, 0.2, 0.5, 0.1, Material.DIRT.createBlockData());
                  pt.getWorld().playSound(pt, "minecraft:block.gravel.break", 1f, 0.6f);
                  if (i % 2 == 0) V.earthPillar(c, pt, 1.0f, 2.2f + (i % 3) * 0.7f, PowersAM.ROCK[i % 4], PowersAM.ROCK[(i + 1) % 4], 3, 8, 8);
                  if (i % 3 == 0) V.debris(pt.clone().add(0, 0.3, 0), 5, PowersAM.ROCK, 0.5, 0.35f);
                  for (LivingEntity e : c.foes(pt, 2.2)) {
                      if (!hit.add(e.getUniqueId())) continue;
                      c.hurt(e, c.dmg(3.5));
                      c.push(e, new Vector(0, 0.95, 0));
                      c.eff(e, PotionEffectType.SLOWNESS, 40, 1);
                  }
              });
          },
          "Cataclysm", "Two rings of boulders (16 in all) orbit you. HOLD right-click: your charge bar (cyan XP bar, like Oblivion) fills, and when you RELEASE right-click with a full bar a boulder is hurled at whatever your crosshair is on (2+ hearts of damage). Every thrown boulder grows back into the ring a couple of seconds later. Slow earthquake waves roll out of you every few seconds.", 1080, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              // two turning rings of 8 boulders (16 in all) circle you; a thrown boulder grows back into its slot
              final int per = 8, nr = per * 2;
              final double[] orbR = {3.2, 4.5};
              final double[] orbH = {2.4, 3.6};
              final BlockDisplay[] rocks = new BlockDisplay[nr];
              final float[] size = new float[nr];
              final boolean[] have = new boolean[nr];
              final int[] regen = new int[nr];
              for (int k = 0; k < nr; k++) {
                  size[k] = 0.8f + (k % 3) * 0.15f;
                  rocks[k] = c.keep(Fx.block(c.loc().add(0, 3, 0), PowersAM.ROCK[k % 4], size[k], size[k], size[k]), 0);
                  V.smooth(rocks[k], 2, 2);
                  have[k] = true;
              }
              final Charge ch = new Charge(c, 24);
              c.ult.onUse = ch::use;
              final Runnable hurl = () -> {
                  // take the ready boulder that is most in front of you
                  int k = -1;
                  double bestDot = -2;
                  Vector look = c.dir();
                  for (int j = 0; j < nr; j++) {
                      if (!have[j] || !rocks[j].isValid()) continue;
                      Vector to = rocks[j].getLocation().toVector().subtract(c.eye().toVector());
                      double dot = to.lengthSquared() < 1e-6 ? 0 : to.normalize().dot(look);
                      if (dot > bestDot) { bestDot = dot; k = j; }
                  }
                  if (k < 0) { c.msg("No boulders ready - they are growing back..."); return; }
                  have[k] = false;
                  regen[k] = 20;                               // back in the ring in about 2 seconds
                  final Location from = rocks[k].getLocation().clone();
                  Fx.resize(rocks[k], 0.05f, 0.05f, 0.05f, 2);
                  final float sz = size[k] * 1.3f;
                  final Material mat = PowersAM.ROCK[k % 4];
                  final org.bukkit.block.data.BlockData bd = mat.createBlockData();
                  final BlockDisplay proj = c.keep(Fx.block(from, mat, sz, sz, sz), 140);
                  V.smooth(proj, 1, 1);
                  final LivingEntity tgt = c.aim(60);
                  Location aimAt;
                  if (tgt != null) aimAt = tgt.getLocation().add(0, tgt.getHeight() * 0.5, 0);
                  else {
                      RayTraceResult br = c.w().rayTraceBlocks(c.eye(), c.dir(), 60, FluidCollisionMode.NEVER, true);
                      aimAt = br != null && br.getHitPosition() != null ? br.getHitPosition().toLocation(c.w()) : c.eye().add(c.dir().multiply(60));
                  }
                  Vector dv0 = aimAt.toVector().subtract(from.toVector());
                  final Vector dir = dv0.lengthSquared() < 0.01 ? c.dir() : dv0.normalize();
                  final Location pos = from.clone();           // the flight is tracked here, never read back from the entity
                  final double speed = 1.8;
                  final boolean[] done = {false};
                  c.sfx(from, "minecraft:entity.snowball.throw", 1.2f, 0.5f);
                  c.sfx(from, "minecraft:block.stone.break", 1.2f, 0.6f);
                  c.repeat(1, 50, q -> {
                      if (done[0]) return;
                      boolean hit = false;
                      try {
                          if (tgt != null && tgt.isValid()) {
                              Vector want = tgt.getLocation().add(0, tgt.getHeight() * 0.5, 0).toVector().subtract(pos.toVector());
                              if (want.lengthSquared() > 0.01) dir.add(want.normalize().multiply(0.25)).normalize();
                          }
                          RayTraceResult bl = c.w().rayTraceBlocks(pos, dir, speed, FluidCollisionMode.NEVER, true);
                          if (bl != null && bl.getHitPosition() != null) { pos.setX(bl.getHitPosition().getX()); pos.setY(bl.getHitPosition().getY()); pos.setZ(bl.getHitPosition().getZ()); hit = true; }
                          else pos.add(dir.clone().multiply(speed));
                          if (!hit && !c.foes(pos, 1.6).isEmpty()) hit = true;
                          Fx.mv(proj, pos);
                          Fx.setYawBlock(proj, sz, sz, sz, q * 0.5);
                          // (Particle.BLOCK needs block data - without it the server throws and the boulder froze mid-air)
                          c.w().spawnParticle(Particle.BLOCK, pos, 4, 0.25, 0.25, 0.25, 0.05, bd);
                      } catch (Throwable t) {
                          c.pl.getLogger().warning("Cataclysm boulder error: " + t);
                          hit = true;                          // never leave a boulder hanging in the air
                      }
                      if (hit || q == 49) {
                          done[0] = true;
                          c.sfx(pos, "minecraft:entity.generic.explode", 1.2f, 1.1f);
                          V.debris(pos, 10, PowersAM.ROCK, 0.7, 0.4f);
                          V.shock(c, pos, 3.2, 6, Material.LIGHT_GRAY_CONCRETE, 0.15f);
                          for (LivingEntity e : c.foes(pos, 2.6)) {
                              c.hurt(e, c.dmg(4.5));
                              c.push(e, Fx.away(pos, e.getLocation()).multiply(0.5).setY(0.35));
                          }
                          Fx.rm(proj);
                      }
                  });
              };
              c.during(1, i -> {
                  try {
                      int st = ch.step(i);
                      if (st == Charge.RELEASED) {
                          try { hurl.run(); }
                          catch (Throwable t) { c.pl.getLogger().warning("Cataclysm throw error: " + t); }
                      }
                      if (i % 2 != 0) return;
                      Location base = c.loc();
                      for (int k = 0; k < nr; k++) {
                          int tier = k / per;
                          double a = (tier == 0 ? 1 : -1) * i * 0.1 + (k % per) * Math.PI * 2 / per + tier * Math.PI / per;
                          double h = orbH[tier] + Math.sin(i * 0.1 + k) * 0.25;
                          Fx.mv(rocks[k], base.clone().add(Math.cos(a) * orbR[tier], h, Math.sin(a) * orbR[tier]));
                          if (!have[k] && --regen[k] <= 0) {
                              have[k] = true;
                              Fx.resize(rocks[k], size[k], size[k], size[k], 8);   // grows back into its slot in the ring
                              c.sfx(base, "minecraft:block.stone.place", 0.8f, 0.8f);
                          }
                      }
                      if (i % 60 == 30) {   // an earthquake wave every 6 seconds (the first after 3 s)
                          c.sfx(base, "minecraft:entity.generic.explode", 1.2f, 0.5f);
                          final Location wc = base.clone();
                          final Set<UUID> hit = new HashSet<>();
                          final double maxR = c.r(20);
                          V.shock(c, wc, maxR, 24, Material.MAGMA_BLOCK, 0.4f);
                          V.shock(c, wc, maxR * 0.6, 18, Material.BLACK_CONCRETE, 0.25f);
                          V.crack(c, wc, maxR * 0.55, 8, 50);
                          c.repeat(1, 24, q -> {
                              double rad = 2 + q * (maxR / 24.0);
                              for (LivingEntity e : c.foes(wc, rad + 1.2)) {
                                  if (e.getLocation().distance(wc) < rad - 1.2) continue;
                                  if (!hit.add(e.getUniqueId())) continue;
                                  c.hurt(e, c.dmg(3.5));
                                  c.push(e, new Vector(0, 0.8, 0));
                              }
                          });
                      }
                  } catch (Throwable t) {
                      // one bad tick must never freeze the whole ring of boulders
                      c.pl.getLogger().warning("Cataclysm error: " + t);
                  }
              });
          });

        // ================================================================= R
        r('R', "The Reversal", "#DCEBF7", BossBar.Color.WHITE,
          "Riposte", "Raise a counter stance for 1.5 seconds: the next direct melee hit from a non-trusted enemy is negated completely and answered with 5 damage and moderate knockback. Projectiles, environmental damage and trusted players cannot trigger it. One counter per use.", 60, c -> {
              c.pl.reversal.riposte(c);
          },
          "Reckoning", "For 90 seconds, 40% of the combat damage you take from enemies is stored (up to 4 hearts). Hold your forged blade and right-click an enemy within 24 blocks in line of sight to release it all as one attack - as often as you can charge it.", 1200, 90, c -> {
              c.pl.reversal.reckoning(c);
          });

        // ================================================================= S
        r('S', "The Shadow", "#4A148C", BossBar.Color.PURPLE,
          "Shadow Step", "Dissolve into shadow and slash out of it behind the foe under your crosshair, blinding and striking them. With no target under the crosshair you just step forward through the shadows.", 60, c -> {
              LivingEntity t = c.aim(25);
              Location from = c.loc();
              Fx.pixels(c.pl, from.clone().add(0, 1, 0), 12, Material.BLACK_CONCRETE, 0.3f);
              V.crescent(c, from.clone().add(0, 1, 0), from.getDirection(), 3.2, 20, 0xB388FF, 0x0A0414, 7);
              Fx.p(from.clone().add(0, 1, 0), Particle.LARGE_SMOKE, 12, 0.4, 0.02);
              if (t == null) {
                  Location to = c.groundAhead(8);
                  to.setYaw(from.getYaw());
                  to.setPitch(from.getPitch());
                  if (Ctx.safe(to)) c.p.teleport(to);
              } else {
                  Vector f = t.getLocation().getDirection().setY(0);
                  if (f.lengthSquared() < 0.01) f = new Vector(0, 0, 1);
                  f.normalize();
                  Location to = t.getLocation().clone().subtract(f.multiply(1.6));
                  to.setDirection(t.getLocation().toVector().subtract(to.toVector()));
                  if (!Ctx.safe(to)) to = t.getLocation().clone();
                  c.p.teleport(to);
                  c.eff(t, PotionEffectType.BLINDNESS, c.tk(2), 0);
                  c.hurt(t, c.dmg(2.5));
                  V.crescent(c, t.getLocation().add(0, 1, 0), c.p.getLocation().getDirection(), 3.2, -25, 0xB388FF, 0x0A0414, 7);
              }
              V.line(c, from.clone().add(0, 1, 0), c.loc().add(0, 1, 0), 0.22f, Material.BLACK_CONCRETE, 8);
              Fx.pixels(c.pl, c.loc().add(0, 1, 0), 12, Material.BLACK_CONCRETE, 0.3f);
              c.sfx(c.loc(), "minecraft:entity.enderman.teleport", 1f, 0.7f);
          },
          "Umbral Pursuit", "Wrap yourself in living shadow (a little speed and strength). Your sword hits are counted: after a random 2-3 hits you vanish and reappear BEHIND the foe you hit, with your crosshair already on them.", 1140, 90, c -> {
              int tot = c.ult.total;
              final Random rnd = new Random();
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(c.loc(), "minecraft:entity.wither.spawn", 1.5f, 0.5f);
              V.shock(c, c.loc(), c.r(12), 14, Material.PURPLE_CONCRETE, 0.4f);
              Fx.pixels(c.pl, c.loc().add(0, 1, 0), 30, Material.BLACK_CONCRETE, 0.4f);
              final int[] hits = {0};
              final int[] need = {2 + rnd.nextInt(2)};          // 2 or 3 hits until the next shadow step
              c.ult.onHit = victim -> {
                  hits[0]++;
                  if (hits[0] < need[0]) return;
                  hits[0] = 0;
                  need[0] = 2 + rnd.nextInt(2);
                  c.later(1, () -> {                            // once the hit has landed
                      if (!victim.isValid() || victim.isDead()) return;
                      Location vl = victim.getLocation();
                      Vector f = vl.getDirection().setY(0);     // the way the foe is facing
                      if (f.lengthSquared() < 0.01) f = c.flat(); else f.normalize();
                      Location to = null;
                      for (double d : new double[]{1.7, 1.3, 1.0}) {
                          Location t = vl.clone().subtract(f.clone().multiply(d));
                          t.setY(vl.getY());
                          if (Ctx.safe(t)) { to = t; break; }
                      }
                      if (to == null) return;                   // no room behind them
                      Location from = c.loc();
                      Fx.pixels(c.pl, from.clone().add(0, 1, 0), 12, Material.BLACK_CONCRETE, 0.3f);
                      Fx.p(from.clone().add(0, 1, 0), Particle.LARGE_SMOKE, 14, 0.4, 0.02);
                      // crosshair right on the foe's body
                      Vector look = victim.getLocation().add(0, victim.getHeight() * 0.6, 0).toVector()
                              .subtract(to.clone().add(0, 1.62, 0).toVector());
                      to.setDirection(look);
                      c.p.teleport(to);
                      V.line(c, from.clone().add(0, 1, 0), c.loc().add(0, 1, 0), 0.22f, Material.BLACK_CONCRETE, 8);
                      Vector sv = c.p.getLocation().getDirection();
                      Location sc = victim.getLocation().add(0, 1, 0);
                      V.crescent(c, sc, sv, 3.6, -25, 0xB388FF, 0x0A0414, 8);
                      V.crescent(c, sc.clone().add(0, 0.2, 0), sv, 3.0, 30, 0xE040FB, 0x0A0414, 8);
                      c.later(3, () -> V.crescent(c, sc.clone().add(0, -0.1, 0), sv, 3.4, -70, 0x7C4DFF, 0x0A0414, 8));
                      Fx.pixels(c.pl, c.loc().add(0, 1, 0), 12, Material.BLACK_CONCRETE, 0.3f);
                      c.sfx(c.loc(), "minecraft:entity.enderman.teleport", 1f, 0.7f);
                  });
              };
              c.during(10, i -> {
                  Fx.p(c.loc().add(0, 1, 0), Particle.LARGE_SMOKE, 3, 0.4, 0.01);
                  Fx.dust(c.loc().add(0, 1, 0), c.col, 1.6f, 4, 0.5);
              });
          });

        // ================================================================= T
        r('T', "The Titan", "#B0BEC5", BossBar.Color.WHITE,
          "Gauntlet Slam", "A giant silver gauntlet falls from the sky onto the foe under your crosshair, smashing a cracked, glowing fissure into the earth and launching everything beneath it. No target under the crosshair = no slam.", 90, c -> {
              LivingEntity t = c.aim(22);
              if (t == null) { c.fail("No valid target found!"); return; }
              final Location target = t.getLocation();
              target.setY(Ctx.groundY(target));
              final float fs = 6.5f;
              final double endOff = fs * 0.5 - 0.3;
              final Location start = target.clone().add(0, 16, 0);
              final ItemDisplay f = c.keep(Fx.item(start, c.pl.items.fist(), fs), 40);
              V.smooth(f, 1, 1);
              c.sfx(start, "minecraft:entity.iron_golem.attack", 1.5f, 0.5f);
              c.sfx(start, "minecraft:entity.wither.shoot", 1f, 0.6f);
              V.sigil(c, target, c.r(4.5), 14, 0xFF1744);
              c.repeat(1, 12, i -> {
                  double u = (i + 1) / 12.0;
                  double y = start.getY() - (16 - endOff) * u * u;
                  Location p = new Location(start.getWorld(), start.getX(), y, start.getZ());
                  Fx.mv(f, p);
                  V.line(c, p.clone().add(0, 4, 0), p.clone().add(0, 9, 0), 0.6f, Material.WHITE_STAINED_GLASS, 2);
                  if (i == 11) {
                      c.sfx(target, "minecraft:entity.generic.explode", 1.8f, 0.5f);
                      c.sfx(target, "minecraft:block.anvil.land", 1.5f, 0.5f);
                      V.impact(c, target, c.r(5), Material.LIGHT_GRAY_CONCRETE, PowersAM.ROCK);
                      V.crack(c, target, c.r(9), 10, 80);
                      for (LivingEntity e : c.foes(target, c.r(4.5))) {
                          c.hurt(e, c.dmg(7));
                          c.push(e, Fx.away(target, e.getLocation()).multiply(0.7).setY(0.9));
                      }
                  }
              });
          },
          "Colossus", "Two floating silver gauntlets follow you (you stay your normal size). Whenever YOU hit a foe, a gauntlet smashes down on that foe with a ground-cracking punch, and now and then the foe you hit swells to a bigger size for 2 seconds. They never punch on their own.", 1140, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.RESISTANCE, tot, 0);
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(c.loc(), "minecraft:entity.ravager.roar", 2f, 0.5f);
              V.shock(c, c.loc(), c.r(12), 12, Material.LIGHT_GRAY_CONCRETE, 0.4f);
              V.debris(c.loc().add(0, 0.5, 0), 16, PowersAM.ROCK, 1.2, 0.6f);
              final float fsz = 3.6f;
              final ItemDisplay[] fists = new ItemDisplay[2];
              for (int s = 0; s < 2; s++) {
                  fists[s] = c.keep(Fx.item(c.loc(), c.pl.items.fist(), fsz), 0);
                  V.smooth(fists[s], 2, 2);
              }
              final int[] startF = {-100, -100};
              final Location[] hitAt = new Location[2];
              final LivingEntity[] tg = new LivingEntity[2];
              final int[] now = {0};
              final int[] nextHand = {0};
              final int[] lastPunch = {-100};
              // a punch is ordered ONLY by the owner landing a melee hit
              final Random grow = new Random();
              c.ult.onHit = victim -> {
                  // now and then the foe you hit swells up for 2 seconds (their size is always restored)
                  if (grow.nextInt(100) < 45 && hasRoom(victim, 1.6)) {
                      c.pl.enlarge(victim, 1.6, 40);
                      c.sfx(victim.getLocation(), "minecraft:entity.puffer_fish.blow_up", 1.2f, 0.7f);
                      Fx.p(victim.getLocation().add(0, 1, 0), Particle.CLOUD, 20, 0.5, 0.05);
                  }
                  if (now[0] - lastPunch[0] < 6) return;
                  int h = nextHand[0];
                  if (now[0] - startF[h] < 14) h = 1 - h;
                  if (now[0] - startF[h] < 14) return;
                  nextHand[0] = 1 - h;
                  lastPunch[0] = now[0];
                  startF[h] = now[0];
                  tg[h] = victim;
                  hitAt[h] = victim.getLocation();
              };
              c.during(2, i -> {
                  now[0] = i;
                  Location b = c.loc();
                  double yaw = Math.toRadians(b.getYaw());
                  double lx = Math.cos(yaw), lz = Math.sin(yaw);
                  double bob = Math.sin(i * 0.2) * 0.4;
                  for (int s = 0; s < 2; s++) {
                      double side = s == 0 ? 1 : -1;
                      Location rest = b.clone().add(lx * 3.2 * side, 3.2 + bob, lz * 3.2 * side);
                      Location pos = rest;
                      int dt = i - startF[s];
                      if (dt >= 0 && dt < 14 && hitAt[s] != null) {
                          if (tg[s] != null && tg[s].isValid() && dt < 5) hitAt[s] = tg[s].getLocation();
                          Location gt = hitAt[s];
                          Location above = gt.clone().add(0, 8, 0);
                          Location hit = gt.clone().add(0, fsz * 0.5 - 0.1, 0);
                          if (dt < 4) {
                              double u = ease(dt / 4.0);
                              pos = rest.clone().add(above.clone().subtract(rest).toVector().multiply(u));
                              V.line(c, rest, pos, 0.5f, Material.WHITE_STAINED_GLASS, 2);
                          } else if (dt < 6) {
                              double u = (dt - 3) / 2.0;
                              pos = above.clone().add(hit.clone().subtract(above).toVector().multiply(u));
                          } else {
                              double u = ease((dt - 5) / 8.0);
                              pos = hit.clone().add(rest.clone().subtract(hit).toVector().multiply(u));
                          }
                          if (dt == 5) {
                              c.sfx(gt, "minecraft:entity.generic.explode", 1.3f, 0.6f);
                              V.impact(c, gt, c.r(4.5), Material.LIGHT_GRAY_CONCRETE, PowersAM.ROCK);
                              V.crack(c, gt, c.r(7), 8, 60);
                              for (LivingEntity e : c.foes(gt, c.r(3.5))) {
                                  c.hurtStill(e, c.dmg(3.5));   // the hands hit hard but never knock anyone back
                              }
                          }
                      }
                      Fx.mv(fists[s], pos);
                  }
              });
          });

        // ================================================================= U
        r('U', "The Undying", "#00695C", BossBar.Color.GREEN,
          "Last Stand", "Five spirit pillars rise around you: for a short time a killing blow cannot kill you, you rise with a surge of health instead (once).", 90, c -> {
              c.selfStatus("undying", c.tk(10), 1);
              c.self(PotionEffectType.RESISTANCE, c.tk(10), 0);
              Location l = c.loc();
              V.shock(c, l, 4, 8, Material.CYAN_CONCRETE, 0.25f);
              V.ringStatic(c, l.clone().add(0, 0.1, 0), UP, 2.4, 20, 0.15f, Material.CYAN_CONCRETE, 80);
              for (int k = 0; k < 5; k++) {
                  double a = Math.PI * 2 * k / 5;
                  V.pillar(c, l.clone().add(Math.cos(a) * 2.4, 0, Math.sin(a) * 2.4), 0.6f, 6f, Material.WHITE_CONCRETE, Material.CYAN_STAINED_GLASS, 6, 40);
              }
              Fx.p(l.clone().add(0, 1, 0), Particle.SOUL, 30, 0.5, 0.05);
              Fx.totemPop(c.p);                                   // the full totem-of-undying pop: screen, particles, sound
              V.sigil(c, l, 2.6, 30, 0x00E5C8);
              c.sfx(l, "minecraft:entity.wither.ambient", 1f, 0.8f);
          },
          "Legion of the Fallen", "Draw a hexagram of souls and raise an undead horde: 3 ravagers and 5 vexes tear into your foes. A spirit crown floats above your head so everyone knows who is using the ultimate. You regenerate and your first fatal blow is cheated.", 1200, 120, c -> {
              int tot = c.ult.total;
              Location center = c.loc();
              V.shock(c, center, 9, 14, Material.CYAN_CONCRETE, 0.4f);
              V.ringStatic(c, center.clone().add(0, 0.1, 0), UP, 5, 32, 0.2f, Material.CYAN_CONCRETE, 0);
              Location[] hx = new Location[6];
              for (int k = 0; k < 6; k++) {
                  double a = Math.PI * 2 * k / 6;
                  hx[k] = center.clone().add(Math.cos(a) * 5, 0.12, Math.sin(a) * 5);
              }
              for (int k = 0; k < 6; k++) c.keep(V.rod(hx[k], hx[(k + 2) % 6], 0.16f, Material.CYAN_CONCRETE), 0);
              List<Mob> legion = new ArrayList<>();
              for (int i = 0; i < 3; i++) {
                  double a = Math.PI * 2 * i / 3 + Math.PI / 6;
                  Location sp = center.clone().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
                  Ravager rv = c.minion(Ravager.class, sp, "Fallen Ravager", tot, r0 -> PowersAM.atk(r0, 8.0));   // vanilla 12 per hit
                  legion.add(rv);
                  V.pillar(c, sp, 1.0f, 9f, Material.WHITE_CONCRETE, Material.CYAN_STAINED_GLASS, 5, 14);
                  Fx.p(sp.clone().add(0, 1, 0), Particle.SOUL_FIRE_FLAME, 25, 0.4, 0.05);
              }
              for (int i = 0; i < 5; i++) {
                  double a = Math.PI * 2 * i / 5;
                  Location sp = center.clone().add(Math.cos(a) * 2.5, 2, Math.sin(a) * 2.5);
                  Vex vx = c.minion(Vex.class, sp, "Fallen Vex", tot, v -> {
                      if (v.getEquipment() != null) v.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
                      PowersAM.atk(v, 1.0);     // vanilla 4 + iron sword = 9 per hit; now 6
                  });
                  legion.add(vx);
                  Fx.p(sp.clone().add(0, 0.5, 0), Particle.SOUL_FIRE_FLAME, 15, 0.3, 0.05);
              }
              c.self(PotionEffectType.REGENERATION, tot, 1);
              c.selfStatus("undying", tot, 1);
              c.selfStatus("dmgin", tot, 0.85);
              c.sfx(center, "minecraft:entity.wither.spawn", 1.5f, 1.4f);
              c.sfx(center, "minecraft:entity.ravager.roar", 2f, 0.8f);
              // spirit crown over the user's head
              final TextDisplay crown = c.keep(Fx.icon(c.loc().add(0, 2.6, 0), Fx.ICON_CROWN_U, 1.7f), 0);
              V.smooth(crown, 2, 2);
              c.during(2, i -> {
                  Location me = c.loc();
                  Fx.mv(crown, me.clone().add(0, 2.6 + Math.sin(i * 0.15) * 0.08, 0));
                  if (i % 10 == 0) c.hunt(legion, 40);   // every second: all of them go after the nearest foe
                  if (i % 6 == 0) Fx.p(me.clone().add(0, 2.5, 0), Particle.SOUL_FIRE_FLAME, 2, 0.3, 0.01);
              });
          });

        // ================================================================= V
        r('V', "The Vampire", "#E91E63", BossBar.Color.RED,
          "Blood Drain", "Rip the blood out of the foe under your crosshair with jagged crimson lightning: repeated pulses damage them and heal you. No target under the crosshair = no drain.", 45, c -> {
              LivingEntity t = c.aim(14);
              if (t == null) { c.fail("No valid target found!"); return; }
              c.sfx(c.loc(), "minecraft:entity.vex.charge", 1f, 0.7f);
              Mark.apply(c, t, Fx.ICON_FANG, 30, 0xFF1744);
              c.repeat(5, 5, i -> {
                  if (!t.isValid()) return;
                  V.bolt(c, t.getEyeLocation(), c.eye().add(0, -0.3, 0), Material.RED_CONCRETE, Material.RED_STAINED_GLASS, 4);
                  Fx.pixels(c.pl, t.getLocation().add(0, 1, 0), 5, Material.RED_CONCRETE, 0.2f);
                  c.hurt(t, c.dmg(2));
                  c.heal(c.dmg(2) * 0.8);
              });
          },
          "Crimson Moon", "A blood moon rises and a swarm of bats circles you. Every 10 seconds the moon drains 1.5 hearts from EVERY foe in your domain and gives you 1 heart per foe (at least 2, at most 5 hearts).", 1080, 90, c -> {
              int tot = c.ult.total;
              Random rnd = new Random();
              c.self(PotionEffectType.SPEED, tot, 0);
              c.selfStatus("dmgout", tot, 1.1);
              c.sfx(c.loc(), "minecraft:entity.wither.spawn", 1.5f, 0.6f);
              V.shock(c, c.loc(), c.r(24), 16, Material.RED_CONCRETE, 0.45f);
              Location sky0 = c.loc().add(0, 40, 0);
              final BlockDisplay m1 = c.keep(Fx.block(sky0, Material.RED_CONCRETE, 9f, 9f, 9f), 0);
              final BlockDisplay m2 = c.keep(Fx.block(sky0, Material.RED_CONCRETE, 9f, 9f, 9f), 0);
              final BlockDisplay glow = c.keep(Fx.block(sky0, Material.RED_STAINED_GLASS, 12.5f, 12.5f, 12.5f), 0);
              Fx.setYawBlock(m2, 9f, 9f, 9f, Math.PI / 4);
              Fx.setYawBlock(glow, 12.5f, 12.5f, 12.5f, Math.PI / 8);
              V.smooth(m1, 4, 4);
              V.smooth(m2, 4, 4);
              V.smooth(glow, 4, 4);
              List<Bat> bats = new ArrayList<>();
              for (int k = 0; k < 10; k++) {
                  Bat b = c.minion(Bat.class, c.loc().add(rnd.nextGaussian() * 2, 2, rnd.nextGaussian() * 2), "Blood Bat", tot, null);
                  bats.add(b);
              }
              c.during(4, i -> {
                  Location base = c.loc();
                  Location sky = base.clone().add(0, 40, 0);
                  Fx.mv(m1, sky);
                  Fx.mv(m2, sky);
                  Fx.mv(glow, sky);
                  for (LivingEntity b : bats) {
                      if (b.isValid() && b.getLocation().distanceSquared(base) > 400) b.teleport(base.clone().add(0, 3, 0));
                  }
                  for (int k = 0; k < 20; k++) {
                      double a = rnd.nextDouble() * Math.PI * 2;
                      double rr = Math.sqrt(rnd.nextDouble()) * 10;
                      Fx.dust(base.clone().add(Math.cos(a) * rr, 3 + rnd.nextDouble() * 6, Math.sin(a) * rr), Color.fromRGB(150, 0, 20), 1.6f, 1, 0);
                  }
                  List<LivingEntity> fs = c.foes(base, c.r(24));
                  for (LivingEntity e : fs) {
                      c.eff(e, PotionEffectType.GLOWING, 40, 0);
                      Fx.dust(e.getLocation().add(0, 1, 0), Color.fromRGB(150, 0, 20), 1.6f, 6, 0.4);
                  }
                  // blood moon pulse every 10 s: every foe in the domain loses 2 hearts, you gain 1 heart per foe (min 2, max 5)
                  if (i % 50 == 25 && !fs.isEmpty()) {
                      int n = fs.size();
                      double hearts = Math.max(2, Math.min(5, n));
                      V.shock(c, base, c.r(24), 14, Material.RED_CONCRETE, 0.35f);
                      for (LivingEntity e : fs) {
                          V.bolt(c, e.getEyeLocation(), c.eye().add(0, -0.3, 0), Material.RED_CONCRETE, Material.RED_STAINED_GLASS, 8);
                          Mark.icon(c, e, Fx.ICON_FANG, 60, 1.3f);
                          V.shock(c, e.getLocation(), 2.0, 6, Material.RED_CONCRETE, 0.12f);
                          Fx.pixels(c.pl, e.getLocation().add(0, 1, 0), 8, Material.RED_CONCRETE, 0.25f);
                          c.drain(e, 3.0);
                      }
                      c.heal(hearts * 2.0);
                      c.sfx(base, "minecraft:entity.wither.ambient", 1.5f, 0.6f);
                      c.sfx(base, "minecraft:entity.vex.charge", 1.5f, 0.6f);
                      c.p.sendActionBar(Component.text("Blood Moon: -2 hearts for " + n + " foe" + (n == 1 ? "" : "s") + ", +" + (int) hearts + " hearts for you"));
                  }
                  if (i % 5 == 0 && !fs.isEmpty()) {
                      LivingEntity e = fs.get(rnd.nextInt(fs.size()));
                      V.slash(c, e.getLocation().add(0, 1, 0), e.getLocation().getDirection(), 2.8, rnd.nextInt(120) - 60, Material.RED_CONCRETE, 0.45f, 6);
                  }
              });
          });

        // ================================================================= W
        r('W', "The Warden", "#E040FB", BossBar.Color.PURPLE,
          "Web Shot", "Shoot a web at your crosshair. An enemy is wrapped in a cocoon, immobilised and hauled to your feet (20 blocks, like the Kraken's lash); a block or surface becomes a tether that reels YOU in like a grappling hook. Sneak to let go.", 60, c -> {
              c.pl.warden.webShot(c);
          },
          "Silk Dominion", "Spin a large spectral web around you. Your sword hits inside it tie glowing threads to foes (up to three strands); the fourth hit wraps them in an immobilising cocoon. RIGHT-CLICK to pull every connected foe to you at once - the threads tighten, drag, and snap.", 1020, 90, c -> {
              c.pl.warden.silkDominion(c);
          });

        // ================================================================= X
        r('X', "The Xiphos", "#FF4081", BossBar.Color.PINK,
          "Phantom Volley", "Summon three spectral swords above you that streak, one after another, into the foe under your crosshair. No target under the crosshair = no volley.", 60, c -> {
              final LivingEntity t = c.aim(30);
              if (t == null) { c.fail("No valid target found!"); return; }
              Vector fw = c.flat();
              Vector sd = new Vector(-fw.getZ(), 0, fw.getX());
              c.sfx(c.loc(), "minecraft:item.trident.return", 1.2f, 1.4f);
              for (int k = 0; k < 3; k++) {
                  Location from = c.eye().add(sd.clone().multiply((k - 1) * 0.9)).add(0, 0.7 + (k == 1 ? 0.3 : 0), 0);
                  fireSword(c, from, t, k * 4, c.dmg(2.8));
              }
              Fx.burst(c.eye().add(0, 0.7, 0), c.col, 20, 0.5);
          },
          "Xiphos Legion", "Eight spectral swords circle you. RIGHT-CLICK at the foe under your crosshair to loose every ready sword at them, and every sword hit you land sends two more swords after the same foe. Swords return after 2 seconds. No target under the crosshair = no volley.", 1020, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.STRENGTH, tot, 0);      // Strength I is the boost; no second multiplier on top
              c.sfx(c.loc(), "minecraft:block.beacon.activate", 2f, 1.6f);
              V.shock(c, c.loc(), c.r(12), 12, Material.PINK_CONCRETE, 0.4f);
              final int n = 8;
              final BlockDisplay[][] sw = new BlockDisplay[n][2];
              final boolean[] ready = new boolean[n];
              final int[] back = new int[n];
              for (int k = 0; k < n; k++) {
                  sw[k][0] = c.keep(V.rod(c.loc(), c.loc().add(0, 1, 0), 0.1f, Material.WHITE_CONCRETE), 0);
                  sw[k][1] = c.keep(V.rod(c.loc(), c.loc().add(0, 1, 0), 0.1f, Material.PINK_CONCRETE), 0);
                  sw[k][0].setGlowing(true);
                  sw[k][0].setGlowColorOverride(c.col);
                  V.smooth(sw[k][0], 2, 2);
                  V.smooth(sw[k][1], 2, 2);
                  ready[k] = true;
              }
              final int[] now = {0};
              final int[] nextUse = {0};
              final double[] spin = {0};
              final Map<UUID, int[]> landed = new HashMap<>();   // foe -> {sword hits landed, time of last hit}
              // send up to `count` ready swords at foe t (their circling copies vanish until they return)
              final java.util.function.BiConsumer<LivingEntity, Integer> loose = (t, count) -> {
                  int sent = 0;
                  Location base = c.loc();
                  for (int k = 0; k < n && sent < count; k++) {
                      if (!ready[k]) continue;
                      double a = spin[0] + k * Math.PI * 2 / n;
                      Location from = base.clone().add(Math.cos(a) * 2.4, 1.6, Math.sin(a) * 2.4);
                      ready[k] = false;
                      back[k] = now[0] + 40;                 // back in 2 seconds
                      V.hide(sw[k][0], true);
                      V.hide(sw[k][1], true);
                      fireSword(c, from, t, sent * 2, c.dmg(1.6));
                      sent++;
                  }
                  if (sent > 0) c.sfx(base, "minecraft:item.trident.return", 1.2f, 1.5f);
              };
              c.ult.onUse = () -> {
                  if (now[0] < nextUse[0]) return;
                  nextUse[0] = now[0] + 10;
                  LivingEntity t = c.aim(30);
                  if (t == null) { c.msg("No valid target found!"); return; }
                  int[] lh = landed.get(t.getUniqueId());
                  if (lh == null || now[0] - lh[1] > 160 || lh[0] < 2) {
                      c.msg("Hit twice to activate this ability! (" + (lh == null || now[0] - lh[1] > 160 ? 0 : lh[0]) + "/2).");
                      return;
                  }
                  lh[0] = 0;
                  loose.accept(t, n);
              };
              c.ult.onHit = victim -> {
                  int[] lh = landed.computeIfAbsent(victim.getUniqueId(), k -> new int[]{0, 0});
                  if (now[0] - lh[1] > 160) lh[0] = 0;
                  lh[0]++;
                  lh[1] = now[0];
                  loose.accept(victim, 2);
              };
              c.during(2, i -> {
                  now[0] = i * 2;
                  spin[0] = i * 0.12;
                  Location base = c.loc();
                  for (int k = 0; k < n; k++) {
                      if (!ready[k]) {
                          if (now[0] >= back[k]) {
                              ready[k] = true;
                              V.hide(sw[k][0], false);
                              V.hide(sw[k][1], false);
                          } else continue;
                      }
                      double a = spin[0] + k * Math.PI * 2 / n;
                      Location pos = base.clone().add(Math.cos(a) * 2.4, 1.6 + Math.sin(i * 0.1 + k) * 0.15, Math.sin(a) * 2.4);
                      placeSword(sw[k][0], sw[k][1], pos, new Vector(-Math.sin(a), 0.15, Math.cos(a)));
                  }
                  if (i % 6 == 0) Fx.p(base.clone().add(0, 1.6, 0), Particle.END_ROD, 3, 1.6, 0.01);
              });
          });

        // ================================================================= Y
        r('Y', "The Yggdrasil", "#43A047", BossBar.Color.GREEN,
          "Root Snare", "Thorned roots spiral up around the foe under your crosshair and freeze them solid in place until the roots release them, while the thorns tear at them. No target under the crosshair = no snare.", 60, c -> {
              final LivingEntity target = c.aim(18);
              if (target == null) { c.fail("No valid target found!"); return; }
              Location l = c.loc();
              double R = c.r(8);
              c.sfx(l, "minecraft:block.roots.break", 1.5f, 0.6f);
              V.shock(c, target.getLocation(), 3.5, 9, Material.GREEN_CONCRETE, 0.3f);
              for (LivingEntity e : java.util.Collections.singletonList(target)) {
                  int ticks = c.tk(3.5);
                  c.pl.snare.hold(e, ticks);   // no movement, knockback or attacks until the branches let go
                  c.hurtStill(e, c.dmg(2));
                  Location f = e.getLocation();
                  Mark.icon(c, e, Fx.ICON_THORN, ticks, 1.4f);
                  V.line(c, f, l, 0.28f, Material.MANGROVE_ROOTS, Math.min(ticks, 40));
                  Fx.p(f.clone().add(0, 0.5, 0), Particle.HAPPY_VILLAGER, 12, 0.5, 0.1);
              }
          },
          "Thornheart", "Become the thorned heart of the wild: fast, regenerating, tougher, and your hits steal a little life. Every sword hit plants a thorn in the foe that pricks them twice a second for 5 seconds, even through armour. Thorns stack up to 5 - the 5th thorn blooms: roots burst out, hold the foe in place for 2 seconds and tear into them.", 1020, 90, c -> {
              int tot = c.ult.total;
              c.self(PotionEffectType.SPEED, tot, 1);
              c.self(PotionEffectType.REGENERATION, tot, 0);
              c.self(PotionEffectType.STRENGTH, tot, 0);
              c.selfStatus("lifesteal", tot, 0.15);
              c.selfStatus("dmgin", tot, 0.85);
              c.sfx(c.loc(), "minecraft:entity.evoker.cast_spell", 2f, 0.6f);
              c.sfx(c.loc(), "minecraft:block.roots.break", 2f, 0.5f);
              V.shock(c, c.loc(), c.r(12), 14, Material.GREEN_CONCRETE, 0.4f);
              V.shock(c, c.loc(), c.r(7), 10, Material.MOSS_BLOCK, 0.25f);
              PowersAM.helixRods(c, c.loc(), 0.9, 3.0, 2.0, 18, Material.MANGROVE_ROOTS, 0.22f, 40);
              final Map<UUID, int[]> thorns = new HashMap<>();      // foe -> {stacks, expires at (ticks)}
              final int[] now = {0};
              c.ult.onHit = victim -> {
                  UUID id = victim.getUniqueId();
                  int[] st = thorns.computeIfAbsent(id, k -> new int[]{0, 0});
                  if (now[0] > st[1]) st[0] = 0;                    // the old thorns have fallen out
                  st[0]++;
                  st[1] = now[0] + 100;                             // each new thorn refreshes the 5 seconds
                  Location vl = victim.getLocation().add(0, victim.getHeight() * 0.6, 0);
                  Fx.burst(vl, c.col, 8, 0.3);
                  c.sfx(vl, "minecraft:entity.player.hurt_sweet_berry_bush", 1f, 0.8f);
                  if (st[0] >= 5) {                                 // the 5th thorn blooms
                      st[0] = 0;
                      final int hold = c.tk(2);
                      c.pl.snare.hold(victim, hold);   // at once, so this very hit cannot knock them back
                      c.later(1, () -> {
                          if (!victim.isValid()) return;
                          c.hurtStill(victim, c.dmg(3));
                          V.shock(c, victim.getLocation(), 3, 8, Material.GREEN_CONCRETE, 0.25f);
                          c.sfx(victim.getLocation(), "minecraft:block.roots.break", 1.5f, 0.6f);
                      });
                  }
              };
              // the thorns prick every half second (armour-piercing)
              c.during(10, i -> {
                  now[0] = i * 10;
                  for (Map.Entry<UUID, int[]> en : new ArrayList<>(thorns.entrySet())) {
                      int[] st = en.getValue();
                      Entity ent = Bukkit.getEntity(en.getKey());
                      if (!(ent instanceof LivingEntity victim) || !victim.isValid() || now[0] > st[1] || st[0] <= 0) {
                          if (now[0] > st[1]) thorns.remove(en.getKey());
                          continue;
                      }
                      PowersAM.spikeDrain(c, victim, 0.08 * st[0] * c.dm);
                      Fx.dust(victim.getLocation().add(0, 1, 0), c.col, 1.4f, 3 + st[0], 0.4);
                  }
              });
          });

        // ================================================================= Z
        r('Z', "The Zero", "#E0F7FA", BossBar.Color.WHITE,
          "Unravel", "Mark the enemy under your crosshair: the enchantments of ONE randomly chosen category - worn armour OR weapons and tools, never both - drop by 2 levels (Protection IV becomes II) for 15 seconds, then return exactly as they were.", 60, c -> {
              c.pl.zero.unravel(c);
          },
          "Six Seals", "Six armour trims (Spire, Vex, Ward, Silence, Tide, Eye) orbit you. RIGHT-CLICK one to select it, click another to switch, click an enemy to fire it: a damage-free blast that knocks back slightly, applies its effect and shows its trim over the foe. Fired seals are gone; the ultimate ends when all six are fired.", 1200, 90, c -> {
              c.pl.zero.sixSeals(c);
          });
    }
}

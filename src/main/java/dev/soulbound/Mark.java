package dev.soulbound;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;

import java.util.Random;

/**
 * Every "marking" ability: a curved path of particles races from the caster to the foe (almost instantly, but still
 * visible), a burst ring lands on the foe, and a flat 2D icon floats above their head for as long as the effect lasts.
 */
final class Mark {
    private static final Random R = new Random();

    private Mark() {}

    static Location head(LivingEntity t, double lift) {
        return t.getLocation().add(0, t.getHeight() + lift, 0);
    }

    /** Curved particle path from {@code from} to the foe. {@code flight} = ticks it takes (3 = nearly instant). */
    static void path(Ctx c, Location from, LivingEntity t, int rgb, int aura, int flight) {
        final Location a = from.clone();
        final double sgn = R.nextBoolean() ? -1 : 1;
        final int fl = Math.max(2, flight);
        c.repeat(1, fl, i -> {
            Vector p0 = a.toVector();
            Vector p2 = (t.isValid() ? t.getLocation().add(0, t.getHeight() * 0.6, 0) : a.clone().add(c.dir().multiply(10))).toVector();
            Vector dv = p2.clone().subtract(p0);
            Vector perp = new Vector(-dv.getZ(), 0, dv.getX());
            if (perp.lengthSquared() < 1e-4) perp = new Vector(1, 0, 0);
            perp.normalize();
            double len = dv.length();
            Vector p1 = p0.clone().add(p2).multiply(0.5).add(perp.multiply(len * 0.28 * sgn)).add(new Vector(0, len * 0.16, 0));
            World w = c.w();
            double uEnd = (i + 1) / (double) fl;
            int steps = 12;
            Particle.DustOptions auraOpt = new Particle.DustOptions(V.col(aura), 2.0f);
            for (int s = 0; s <= steps; s++) {
                double u = uEnd * s / steps;
                double iu = 1 - u;
                double x = p0.getX() * iu * iu + p1.getX() * 2 * iu * u + p2.getX() * u * u;
                double y = p0.getY() * iu * iu + p1.getY() * 2 * iu * u + p2.getY() * u * u;
                double z = p0.getZ() * iu * iu + p1.getZ() * 2 * iu * u + p2.getZ() * u * u;
                boolean headPart = u > uEnd - 0.34;
                V.dot(w, x, y, z, rgb, headPart ? 1.7f : 1.1f);
                if (headPart || s % 2 == 0) w.spawnParticle(Particle.DUST, x, y, z, 1, 0.12, 0.12, 0.12, 0, auraOpt);
                
            }
        });
    }

    /** Flat 2D icon above the foe's head that follows them for {@code ticks}. */
    static TextDisplay icon(Ctx c, LivingEntity t, String glyph, int ticks, float scale) {
        final TextDisplay td = c.keep(Fx.icon(head(t, 0.6), glyph, scale), ticks + 10);
        V.smooth(td, 2, 2);
        c.repeat(2, Math.max(1, ticks / 2), i -> {
            if (!t.isValid() || t.isDead()) { Fx.rm(td); return; }
            Fx.mv(td, head(t, 0.6 + Math.sin(i * 0.4) * 0.05));
        });
        c.later(ticks, () -> Fx.rm(td));
        return td;
    }

    /** The full mark: curved path -> burst on the foe -> icon over their head. */
    static void apply(Ctx c, LivingEntity t, String glyph, int ticks, int rgb) {
        path(c, c.eye().add(0, -0.3, 0), t, rgb, V.darken(rgb, 0.45), 3);
        c.later(3, () -> {
            if (!t.isValid() || t.isDead()) return;
            V.ringRgb(c, t.getLocation(), 0.4, 1.9, 6, rgb);
            icon(c, t, glyph, ticks, 1.4f);
        });
    }

    /** Same, but the path comes from an arbitrary point (e.g. the sky, a tree, a minion). */
    static void applyFrom(Ctx c, Location from, LivingEntity t, String glyph, int ticks, int rgb) {
        path(c, from, t, rgb, V.darken(rgb, 0.45), 3);
        c.later(3, () -> {
            if (!t.isValid() || t.isDead()) return;
            V.ringRgb(c, t.getLocation(), 0.4, 1.9, 6, rgb);
            icon(c, t, glyph, ticks, 1.4f);
        });
    }
}

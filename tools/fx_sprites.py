"""Flat anime VFX sprites (crescent slash, shock ring, magic circle) in a palette of glowing colours.
Each is rendered on ONE flat textured quad in game: no particles, no boxes, one entity per effect."""
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

N = 128
PALETTE = {  # name -> rgb  (must match V.java PAL_*)
    "cyan": (24, 255, 255), "red": (255, 23, 68), "orange": (255, 145, 0), "yellow": (255, 234, 0),
    "green": (0, 230, 118), "lime": (178, 255, 89), "blue": (41, 121, 255), "purple": (170, 0, 255),
    "pink": (255, 64, 129), "white": (255, 255, 255), "gold": (255, 215, 64), "teal": (29, 233, 182),
    "magenta": (224, 64, 251),
}


def _mix(a, b, t):
    return tuple(a[i] * (1 - t) + b[i] * t for i in range(3))


def crescent(col, dark=False):
    """Moon-shaped slash: bright white cutting edge, coloured glowing body, darker inner edge, soft outer glow."""
    ys, xs = np.mgrid[0:N, 0:N].astype(np.float32)
    co, ro = (64.0, 74.0), 54.0           # outer circle
    ci, ri = (64.0, 106.0), 52.0          # inner circle (shifted down) -> crescent opening downwards
    d_out = ro - np.hypot(xs - co[0], ys - co[1])      # >0 inside outer circle
    d_in = np.hypot(xs - ci[0], ys - ci[1]) - ri       # >0 outside inner circle
    inside = (d_out > 0) & (d_in > 0)
    rgba = np.zeros((N, N, 4), np.float32)
    white = np.array([255, 255, 255], np.float32)
    c = np.array(col, np.float32)
    edge_w = np.exp(-np.clip(d_out, 0, None) / 3.0)[..., None]
    inner_s = np.exp(-np.clip(d_in, 0, None) / 6.0)[..., None]
    if not dark:
        body = c[None, None, :] * np.ones((N, N, 1), np.float32)
        body = body * (1 - 0.55 * inner_s) + c * 0.35 * inner_s
        body = body * (1 - edge_w) + white * edge_w
        a = np.where(inside, 255.0, 0.0)
    else:   # black blade with a glowing coloured rim (cyan + black look)
        body = np.array([8, 10, 14], np.float32)[None, None, :] * np.ones((N, N, 1), np.float32)
        rim = np.exp(-np.clip(d_out, 0, None) / 4.0)[..., None]
        body = body * (1 - rim) + c * rim
        body = body * (1 - edge_w * 0.8) + white * edge_w * 0.8
        a = np.where(inside, 255.0, 0.0)
    rgba[..., :3] = body
    rgba[..., 3] = a
    glow_zone = (~inside) & (d_out > -16) & (d_in > -2)
    ga = np.where(glow_zone, 170 * np.exp(np.clip(d_out, -16, 0) / 5.0), 0)
    rgba[..., :3] = np.where(inside[..., None], rgba[..., :3], c[None, None, :])
    rgba[..., 3] = np.maximum(rgba[..., 3], ga)
    return Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), "RGBA")


def _glowify(shape, col, blur=7, boost=1.6):
    glow = shape.filter(ImageFilter.GaussianBlur(blur))
    a = glow.split()[3].point(lambda v: min(255, int(v * boost)))
    glow = Image.merge("RGBA", (*Image.new("RGB", glow.size, col).split(), a))
    out = Image.new("RGBA", shape.size, (0, 0, 0, 0))
    out.alpha_composite(glow)
    out.alpha_composite(shape)
    return out


def slash(col):
    """Sword-slash crescent: slender, tapered tips, white-hot leading edge, coloured body fading into a soft trail.
    The bulge (leading edge) points to the TOP of the texture; a faint echo arc trails behind it."""
    S = 4
    n = N * S
    ys, xs = np.mgrid[0:n, 0:n].astype(np.float32)
    c = np.array(col, np.float32)
    white = np.array([255, 255, 255], np.float32)

    def crescent_mask(cx, cy, r, shift, scale=1.0):
        d_out = r * S * scale - np.hypot(xs - cx * S, ys - cy * S)
        d_in = np.hypot(xs - cx * S, ys - (cy + shift) * S) - r * S * scale
        return d_out, d_in

    out = np.zeros((n, n, 4), np.float32)

    def paint(d_out, d_in, strength, whiten):
        inside = (d_out > 0) & (d_in > 0)
        t = np.where(inside, d_in / np.maximum(d_in + d_out, 1e-3), 0.0)      # 0 trailing edge .. 1 leading edge
        lead = np.clip((t - 0.62) / 0.38, 0, 1) ** 1.4 * whiten                # white-hot leading edge
        body = c[None, None, :] * (0.55 + 0.45 * t[..., None])                  # coloured body, darker trailing side
        rgb = body * (1 - lead[..., None]) + white * lead[..., None]
        a = np.clip(t * 1.9, 0, 1) ** 0.8 * 255.0 * strength
        a = np.where(inside, a, 0.0)
        # soft anti-aliased rim
        a *= np.clip(np.minimum(d_out, d_in) / 1.5, 0, 1)
        return rgb, a

    # main crescent: two equal circles, offset vertically -> long tapered tips reaching the sides of the texture
    d_out, d_in = crescent_mask(64, 80, 59, 24)
    rgb, a = paint(d_out, d_in, 1.0, 1.0)
    out[..., :3] = rgb
    out[..., 3] = a
    # faint echo arc further behind (the "after-image" of the swing)
    d_out2, d_in2 = crescent_mask(64, 92, 55, 15)
    rgb2, a2 = paint(d_out2, d_in2, 0.38, 0.0)
    m = a2 > out[..., 3]
    out[..., :3] = np.where(m[..., None], rgb2, out[..., :3])
    out[..., 3] = np.maximum(out[..., 3], a2)
    img = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")
    # a few tiny sparks trailing off the tips
    d = ImageDraw.Draw(img)
    for (px, py, r) in ((14, 92, 2.2), (9, 99, 1.4), (114, 92, 2.2), (119, 99, 1.4), (30, 100, 1.2), (98, 100, 1.2)):
        d.ellipse([(px - r) * S, (py - r) * S, (px + r) * S, (py + r) * S], fill=tuple(int(v) for v in (c * 0.4 + white * 0.6)) + (235,))
    glowed = _glowify(img, tuple(int(v) for v in col), blur=5 * S, boost=1.25)
    return glowed.resize((N, N), Image.LANCZOS)


def ring(col):
    S = 4
    big = N * S
    sh = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(sh)
    c = big / 2
    def circ(r, w, color):
        d.ellipse([c - r, c - r, c + r, c + r], outline=color, width=int(w))
    circ(big * 0.43, 7 * S / 2, col + (255,))
    circ(big * 0.43, 2 * S / 2, (255, 255, 255, 255))
    circ(big * 0.36, 3 * S / 2, col + (170,))
    for k in range(24):
        a = math.pi * 2 * k / 24
        r0, r1 = big * 0.445, big * 0.475
        d.line([(c + math.cos(a) * r0, c + math.sin(a) * r0), (c + math.cos(a) * r1, c + math.sin(a) * r1)], fill=col + (230,), width=int(2.2 * S / 2))
    out = _glowify(sh, col, blur=5 * S / 2)
    return out.resize((N, N), Image.LANCZOS)


def sigil(col):
    S = 4
    big = N * S
    sh = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(sh)
    c = big / 2
    def circ(r, w, color):
        d.ellipse([c - r, c - r, c + r, c + r], outline=color, width=int(w))
    circ(big * 0.45, 3 * S / 2, col + (255,)); circ(big * 0.45, 1 * S / 2, (255, 255, 255, 255))
    circ(big * 0.41, 2 * S / 2, col + (220,))
    circ(big * 0.30, 2 * S / 2, col + (230,))
    for tri in range(2):
        pts = [(c + math.cos(math.pi * tri / 3 + k * math.pi * 2 / 3 - math.pi / 2) * big * 0.30,
                c + math.sin(math.pi * tri / 3 + k * math.pi * 2 / 3 - math.pi / 2) * big * 0.30) for k in range(3)]
        d.line(pts + [pts[0]], fill=col + (255,), width=int(2.5 * S / 2))
        d.line(pts + [pts[0]], fill=(255, 255, 255, 255), width=int(1 * S / 2))
    for k in range(36):
        a = math.pi * 2 * k / 36
        r0, r1 = big * 0.41, big * (0.45 if k % 3 else 0.435)
        d.line([(c + math.cos(a) * r0, c + math.sin(a) * r0), (c + math.cos(a) * r1, c + math.sin(a) * r1)], fill=col + (230,), width=int(1.6 * S / 2))
    for k in range(6):
        a = math.pi * 2 * k / 6 - math.pi / 2
        px, py = c + math.cos(a) * big * 0.30, c + math.sin(a) * big * 0.30
        d.ellipse([px - 6 * S / 2, py - 6 * S / 2, px + 6 * S / 2, py + 6 * S / 2], outline=col + (255,), width=int(1.5 * S / 2))
    d.ellipse([c - 5 * S / 2, c - 5 * S / 2, c + 5 * S / 2, c + 5 * S / 2], fill=(255, 255, 255, 255))
    out = _glowify(sh, col, blur=4 * S / 2, boost=1.4)
    return out.resize((N, N), Image.LANCZOS)


def all_sprites():
    for name, col in PALETTE.items():
        yield "crescent_" + name, crescent(col)
        yield "crescentd_" + name, crescent(col, dark=True)
        yield "slash_" + name, slash(col)
        yield "ring_" + name, ring(col)
        yield "sigil_" + name, sigil(col)
    import mischief_art
    for cname, cimg in mischief_art.cards():
        yield cname, cimg


QUAD = {"gui_light": "front", "textures": {"0": "", "particle": ""},
        "elements": [{"from": [0, 0, 8], "to": [16, 16, 8],
                      "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#0"},
                                "south": {"uv": [0, 0, 16, 16], "texture": "#0"}}}],
        "display": {"fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}}

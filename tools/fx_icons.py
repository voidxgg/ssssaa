"""New flat 2D VFX art: enemy-mark icons, crowns, sun/moon discs and framed HUD icon strips."""
import math
from PIL import Image, ImageDraw

import mischief_art

OUT = (14, 8, 20, 255)


def _canvas(n=16):
    return Image.new("RGBA", (n, n), (0, 0, 0, 0))


def _outline(im, col=OUT):
    src = im.copy()
    n = im.size[0]
    for y in range(n):
        for x in range(n):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < n and 0 <= ny < n and src.getpixel((nx, ny))[3] > 0:
                        im.putpixel((x, y), col)
                        break
    return im


def fang():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.rectangle([1, 3, 14, 5], fill=(150, 10, 30, 255))            # gum line
    d.rectangle([1, 3, 14, 3], fill=(220, 40, 60, 255))
    for x in (2, 5, 10, 13):                                        # small teeth
        d.rectangle([x, 6, x + 1, 7], fill=(250, 245, 235, 255))
    for x0 in (3, 10):                                              # two evil fangs
        d.polygon([(x0, 6), (x0 + 3, 6), (x0 + 1.5, 13)], fill=(255, 250, 240, 255))
        d.line([(x0 + 1, 8), (x0 + 1, 11)], fill=(230, 40, 50, 255))
    return _outline(im)


def frost():
    im = _canvas(); d = ImageDraw.Draw(im)
    c, l = (110, 210, 255, 255), (225, 250, 255, 255)
    for a in range(0, 180, 60):
        r = math.radians(a)
        d.line([(7.5 - 7 * math.cos(r), 7.5 - 7 * math.sin(r)), (7.5 + 7 * math.cos(r), 7.5 + 7 * math.sin(r))], fill=c, width=1)
    for a in range(0, 360, 60):
        r = math.radians(a)
        px, py = 7.5 + 4.5 * math.cos(r), 7.5 + 4.5 * math.sin(r)
        for s in (-35, 35):
            q = math.radians(a + 180 + s)
            d.line([(px, py), (px + 2.4 * math.cos(q), py + 2.4 * math.sin(q))], fill=l, width=1)
    d.ellipse([6, 6, 9, 9], fill=l)
    return _outline(im)


def poison():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.polygon([(8, 1), (13, 8), (13, 11), (11, 14), (5, 14), (3, 11), (3, 8)], fill=(120, 220, 40, 255))
    d.polygon([(8, 3), (11, 8), (11, 11), (10, 13), (6, 13)], fill=(60, 160, 20, 255))
    d.rectangle([5, 8, 7, 10], fill=(15, 40, 10, 255)); d.rectangle([9, 8, 11, 10], fill=(15, 40, 10, 255))
    d.rectangle([7, 12, 9, 12], fill=(15, 40, 10, 255))
    d.line([(5, 5), (6, 6)], fill=(220, 255, 140, 255)); d.point((5, 7), fill=(220, 255, 140, 255))
    return _outline(im)


def eye():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.polygon([(0, 8), (4, 4), (8, 3), (12, 4), (15, 8), (12, 12), (8, 13), (4, 12)], fill=(8, 60, 70, 255))
    d.polygon([(2, 8), (5, 5), (8, 4), (11, 5), (14, 8), (11, 11), (8, 12), (5, 11)], fill=(24, 255, 255, 255))
    d.ellipse([5, 5, 10, 11], fill=(4, 20, 30, 255))
    d.ellipse([6, 6, 9, 9], fill=(120, 255, 255, 255))
    d.point((7, 7), fill=(255, 255, 255, 255))
    return _outline(im)


def bomb():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.ellipse([2, 5, 12, 15], fill=(40, 40, 52, 255))
    d.ellipse([3, 6, 8, 10], fill=(90, 90, 110, 255))
    d.line([(10, 5), (12, 2)], fill=(150, 110, 60, 255), width=1)
    d.point((13, 1), fill=(255, 220, 60, 255)); d.point((12, 1), fill=(255, 120, 20, 255)); d.point((14, 2), fill=(255, 120, 20, 255))
    d.point((13, 2), fill=(255, 255, 200, 255))
    return _outline(im)


def thorn():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.line([(2, 14), (8, 8), (13, 3)], fill=(60, 150, 40, 255), width=2)
    for (x, y, tx, ty) in ((4, 12, 1, 9), (7, 9, 4, 6), (9, 7, 12, 8), (11, 5, 8, 1), (6, 10, 8, 13)):
        d.polygon([(x - 1, y), (x + 1, y), (tx, ty)], fill=(150, 240, 80, 255))
    d.point((13, 3), fill=(230, 255, 170, 255))
    return _outline(im)


def lock():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.arc([4, 1, 11, 9], 180, 360, fill=(190, 200, 215, 255), width=2)
    d.line([(4, 5), (4, 8)], fill=(190, 200, 215, 255), width=2); d.line([(11, 5), (11, 8)], fill=(190, 200, 215, 255), width=2)
    d.rectangle([2, 7, 13, 14], fill=(30, 136, 229, 255))
    d.rectangle([3, 8, 12, 9], fill=(120, 190, 255, 255))
    d.rectangle([7, 10, 8, 12], fill=(10, 30, 70, 255))
    return _outline(im)


def free():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.arc([4, 1, 11, 9], 200, 360, fill=(190, 200, 215, 255), width=2)
    d.line([(11, 5), (11, 8)], fill=(190, 200, 215, 255), width=2)
    d.rectangle([2, 7, 13, 14], fill=(60, 200, 110, 255))
    d.rectangle([3, 8, 12, 9], fill=(170, 255, 190, 255))
    d.rectangle([7, 10, 8, 12], fill=(8, 50, 20, 255))
    return _outline(im)


def tentacle():
    im = _canvas(); d = ImageDraw.Draw(im)
    pts = [(3, 15), (3, 11), (6, 8), (10, 8), (12, 5), (10, 2), (7, 3)]
    d.line(pts, fill=(0, 150, 160, 255), width=3)
    d.line(pts, fill=(60, 220, 215, 255), width=1)
    for (x, y) in ((5, 9), (8, 9), (11, 6), (4, 12)):
        d.point((x, y), fill=(220, 255, 250, 255))
    return _outline(im)


def bolt():
    im = _canvas(); d = ImageDraw.Draw(im)
    d.polygon([(9, 0), (3, 9), (7, 9), (5, 15), (13, 6), (8, 6), (11, 0)], fill=(255, 235, 60, 255))
    d.polygon([(9, 2), (6, 8), (9, 8), (7, 12), (11, 7), (8, 7), (10, 2)], fill=(255, 255, 200, 255))
    return _outline(im)


def claw():
    im = _canvas(); d = ImageDraw.Draw(im)
    for dx in (0, 4, 8):
        d.polygon([(2 + dx, 1), (4 + dx, 1), (5 + dx, 8), (4 + dx, 14), (3 + dx, 8)], fill=(255, 112, 67, 255))
        d.line([(3 + dx, 2), (4 + dx, 8)], fill=(255, 230, 200, 255))
    return _outline(im)


def crown(gold=True):
    im = _canvas(); d = ImageDraw.Draw(im)
    base, hi, dk, gem = ((255, 205, 70, 255), (255, 240, 160, 255), (190, 130, 30, 255), (230, 50, 70, 255)) if gold else \
        ((0, 229, 200, 255), (190, 255, 245, 255), (0, 130, 120, 255), (200, 150, 255, 255))
    d.polygon([(1, 12), (1, 5), (4, 8), (8, 2), (12, 8), (15, 5), (15, 12)], fill=base)
    d.polygon([(2, 12), (2, 7), (4, 9), (8, 4), (8, 12)], fill=hi)
    d.rectangle([1, 11, 14, 13], fill=dk)
    d.rectangle([1, 11, 14, 11], fill=hi)
    for x in (4, 8, 12):
        d.rectangle([x, 11, x + 1, 12], fill=gem)
    for (x, y) in ((1, 4), (8, 1), (14, 4)):
        d.point((x, y), fill=(255, 255, 255, 255))
    return _outline(im)


def grav():
    """gravity lock-on marker: a violet orb pulling three big chevrons straight down"""
    im = _canvas(); d = ImageDraw.Draw(im)
    d.ellipse([5, 0, 10, 5], fill=(20, 8, 36, 255), outline=(190, 90, 255, 255))
    for k, col in enumerate(((230, 160, 255, 255), (190, 90, 255, 255), (142, 36, 170, 255))):
        y = 6 + k * 3
        d.polygon([(2, y), (8, y + 3), (14, y), (14, y + 1), (8, y + 4), (2, y + 1)], fill=col)
    return _outline(im)


def paragon():
    """paragon: an amethyst crown over a forge rune (mark above the player's head)"""
    im = _canvas(); d = ImageDraw.Draw(im)
    base, hi, dk = (170, 85, 247, 255), (225, 190, 255, 255), (96, 36, 160, 255)
    d.polygon([(1, 11), (1, 4), (4, 7), (8, 1), (12, 7), (15, 4), (15, 11)], fill=base)
    d.polygon([(2, 11), (2, 6), (4, 8), (8, 3), (8, 11)], fill=hi)
    d.rectangle([1, 10, 14, 12], fill=dk)
    d.rectangle([1, 10, 14, 10], fill=hi)
    for x in (3, 7, 11):
        d.rectangle([x, 10, x + 1, 11], fill=(255, 255, 255, 255))
    for (x, y) in ((1, 3), (8, 0), (14, 3)):
        d.point((x, y), fill=(255, 255, 255, 255))
    d.polygon([(8, 13), (10, 14), (8, 15), (6, 14)], fill=hi)
    return _outline(im)


def reversal():
    """reversal: two silver arrows pointing opposite ways (mark above the attacker / target)"""
    im = _canvas(); d = ImageDraw.Draw(im)
    silver, white, steel, pale = (214, 226, 238, 255), (255, 255, 255, 255), (120, 144, 156, 255), (179, 229, 252, 255)
    d.rectangle([2, 4, 10, 5], fill=white)                       # upper arrow -> right
    d.polygon([(9, 1), (15, 5), (9, 8)], fill=white)
    d.rectangle([5, 10, 13, 11], fill=pale)                      # lower arrow <- left
    d.polygon([(6, 7), (0, 11), (6, 14)], fill=pale)
    d.line([(2, 6), (10, 6)], fill=silver)
    d.line([(5, 12), (13, 12)], fill=steel)
    return _outline(im)


ICONS = {"fx_fang": (fang, "\ue402"), "fx_frost": (frost, "\ue403"), "fx_poison": (poison, "\ue404"),
         "fx_eye": (eye, "\ue405"), "fx_bomb": (bomb, "\ue406"), "fx_thorn": (thorn, "\ue407"),
         "fx_lock": (lock, "\ue408"), "fx_tentacle": (tentacle, "\ue409"), "fx_bolt": (bolt, "\ue40a"),
         "fx_crown_r": (lambda: crown(True), "\ue40b"), "fx_crown_u": (lambda: crown(False), "\ue40c"),
         "fx_free": (free, "\ue40d"), "fx_claw": (claw, "\ue40e"),
         "fx_grav": (grav, "\ue40f"),
         "fx_jester": (mischief_art.jester, "\ue415"),
         "fx_paragon": (paragon, "\ue416"), "fx_reversal": (reversal, "\ue417")}


# ------------------------------------------------------------------ big flat discs (sun / moons), 64x64
def _disc(core, mid, edge, rays=None, corona=None, crescent=False):
    n = 64
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    cx = cy = 31.5
    for y in range(n):
        for x in range(n):
            r = math.hypot(x - cx, y - cy)
            ang = math.atan2(y - cy, x - cx)
            col = None
            if r <= 15:
                t = r / 15.0
                col = tuple(int(core[i] * (1 - t) + mid[i] * t) for i in range(3)) + (255,)
                if t > 0.86:
                    col = edge + (255,)
                if crescent and math.hypot(x - cx - 6, y - cy + 3) < 13:
                    col = tuple(int(mid[i] * 0.45) for i in range(3)) + (255,)
            elif rays and r <= 31:
                k = 0.5 + 0.5 * math.cos(ang * rays)
                reach = 17 + 14 * (k ** 3)
                if r <= reach:
                    a = int(255 * (1 - (r - 15) / 17.0) ** 0.8)
                    col = mid + (max(60, a),)
            elif corona and r <= 26:
                a = int(200 * (1 - (r - 15) / 11.0))
                col = corona + (max(0, a),)
            if col:
                im.putpixel((x, y), col)
    return im


def disc_sun():       return _disc((255, 250, 200), (255, 150, 20), (190, 60, 0), rays=12)
def disc_moon():      return _disc((255, 120, 120), (200, 0, 30), (110, 0, 15), corona=(255, 40, 60), crescent=True)
def disc_blacksun():  return _disc((30, 20, 50), (8, 4, 16), (170, 70, 255), corona=(170, 70, 255))
def disc_radiance():  return _disc((255, 255, 255), (255, 235, 100), (255, 200, 40), rays=16)


def disc_gravity():
    """black hole: pitch-black core, a thin white-violet photon ring and a swirling magenta/violet accretion spiral"""
    n = 64
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    cx = cy = 31.5
    for y in range(n):
        for x in range(n):
            r = math.hypot(x - cx, y - cy)
            ang = math.atan2(y - cy, x - cx)
            col = None
            if r <= 11.5:
                col = (4, 2, 10, 255)
            elif r <= 13.5:
                t = (r - 11.5) / 2.0
                col = (int(235 - 60 * t), int(200 - 120 * t), 255, 255)
            elif r <= 31:
                arm = 0.5 + 0.5 * math.cos(3 * ang - r * 0.42)
                fade = max(0.0, 1.0 - (r - 13.5) / 17.5)
                a = int(255 * fade ** 0.9 * (0.25 + 0.75 * arm))
                if a > 18:
                    mixv = min(1.0, (r - 13.5) / 17.5)
                    c0 = (224, 64, 251)
                    c1 = (96, 20, 170)
                    col = (int(c0[0] + (c1[0] - c0[0]) * mixv), int(c0[1] + (c1[1] - c0[1]) * mixv), int(c0[2] + (c1[2] - c0[2]) * mixv), a)
            if col:
                im.putpixel((x, y), col)
    return im


DISCS = {"fx_disc_sun": (disc_sun, "\ue410"), "fx_disc_moon": (disc_moon, "\ue411"),
         "fx_disc_blacksun": (disc_blacksun, "\ue412"), "fx_disc_radiance": (disc_radiance, "\ue413"),
         "fx_disc_gravity": (disc_gravity, "\ue414")}


# ------------------------------------------------------------------ framed HUD icons (18x18 cells)
def framed_strip(strip, frame, glow):
    """strip = 26 icons of 16x16 in a row -> 26 cells of 18x18 with a coloured slot frame around each icon."""
    cells = strip.size[0] // 16
    out = Image.new("RGBA", (18 * cells, 18), (0, 0, 0, 0))
    for i in range(cells):
        cell = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
        d = ImageDraw.Draw(cell)
        d.rectangle([0, 0, 17, 17], fill=(10, 8, 16, 150))
        d.rectangle([0, 0, 17, 17], outline=frame + (255,), width=1)
        d.rectangle([1, 1, 16, 16], outline=glow + (200,), width=1)
        for (x, y) in ((0, 0), (17, 0), (0, 17), (17, 17)):
            cell.putpixel((x, y), (0, 0, 0, 0))
        ico = strip.crop((i * 16, 0, i * 16 + 16, 16))
        cell.alpha_composite(ico, (1, 1))
        out.paste(cell, (i * 18, 0))
    return out

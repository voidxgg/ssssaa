"""Art for the M power (The Mischievous): the jester mark icon and five flat playing-card sprites."""
from PIL import Image, ImageDraw

OUT = (14, 8, 20, 255)


def _outline(im, col=OUT):
    src = im.copy()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            if src.getpixel((x, y))[3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and src.getpixel((nx, ny))[3] > 0:
                        im.putpixel((x, y), col)
                        break
    return im


def jester():
    """16x16 jester head: purple + gold bent hat with bells, pale face, diamond eyes, wide red grin."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    pur, pur2 = (170, 60, 230, 255), (120, 30, 180, 255)
    gold, gold2 = (255, 205, 50, 255), (210, 150, 20, 255)
    # left horn (purple) bending down-left, right horn (gold) bending down-right
    d.polygon([(7, 7), (2, 6), (1, 3), (3, 4), (6, 5)], fill=pur)
    d.polygon([(8, 7), (13, 6), (14, 3), (12, 4), (9, 5)], fill=gold)
    d.polygon([(6, 5), (8, 1), (10, 5)], fill=pur2)      # centre peak
    d.rectangle([3, 6, 12, 7], fill=gold2)                # hat band
    for x in (4, 7, 10):
        d.point((x, 6), fill=(255, 245, 160, 255))
    # bells
    for (x, y) in ((1, 2), (14, 2), (8, 0)):
        d.rectangle([x, y, x + 1, y + 1], fill=(255, 230, 90, 255))
    # face
    d.rectangle([4, 8, 11, 13], fill=(250, 240, 235, 255))
    d.rectangle([5, 14, 10, 14], fill=(250, 240, 235, 255))
    d.point((5, 10), fill=(60, 20, 90, 255)); d.point((6, 9), fill=(60, 20, 90, 255)); d.point((6, 11), fill=(60, 20, 90, 255))
    d.point((10, 10), fill=(60, 20, 90, 255)); d.point((9, 9), fill=(60, 20, 90, 255)); d.point((9, 11), fill=(60, 20, 90, 255))
    d.point((5, 10), fill=(60, 20, 90, 255))
    d.line([(5, 12), (6, 13), (9, 13), (10, 12)], fill=(220, 30, 60, 255))   # grin
    d.point((7, 14), fill=(220, 30, 60, 255)); d.point((8, 14), fill=(220, 30, 60, 255))
    d.point((4, 11), fill=(255, 130, 150, 255)); d.point((11, 11), fill=(255, 130, 150, 255))   # cheeks
    return _outline(im)


# ------------------------------------------------------------------ playing cards (32x32 canvas, 22x30 card)
RED, BLK = (205, 25, 45, 255), (28, 22, 40, 255)
PAPER, EDGE = (252, 246, 232, 255), (30, 20, 50, 255)

# 3x5 pixel glyphs for the corner index
_GLYPH = {"A": ["010", "101", "111", "101", "101"], "K": ["101", "101", "110", "101", "101"],
          "Q": ["010", "101", "101", "110", "011"], "J": ["001", "001", "001", "101", "010"],
          "10": None}


def _suit(d, cx, cy, s, col, k):
    """suit shape centred on (cx, cy); s = half size"""
    if k == 1:      # heart
        d.ellipse([cx - s, cy - s, cx, cy], fill=col); d.ellipse([cx, cy - s, cx + s, cy], fill=col)
        d.polygon([(cx - s, cy - s // 2), (cx + s, cy - s // 2), (cx, cy + s)], fill=col)
    elif k == 0:    # spade
        d.ellipse([cx - s, cy - s // 3, cx, cy + s // 2 + 1], fill=col); d.ellipse([cx, cy - s // 3, cx + s, cy + s // 2 + 1], fill=col)
        d.polygon([(cx - s, cy), (cx + s, cy), (cx, cy - s)], fill=col)
        d.polygon([(cx, cy), (cx - s // 2, cy + s), (cx + s // 2, cy + s)], fill=col)
    elif k == 2:    # diamond
        d.polygon([(cx, cy - s), (cx + s * 2 // 3 + 1, cy), (cx, cy + s), (cx - s * 2 // 3 - 1, cy)], fill=col)
    elif k == 3:    # club
        r = max(2, s // 2 + 1)
        d.ellipse([cx - r, cy - s, cx + r, cy - s + 2 * r], fill=col)
        d.ellipse([cx - s, cy - s + r + 1, cx - s + 2 * r, cy - s + 3 * r + 1], fill=col)
        d.ellipse([cx + s - 2 * r, cy - s + r + 1, cx + s, cy - s + 3 * r + 1], fill=col)
        d.polygon([(cx, cy), (cx - s // 2, cy + s), (cx + s // 2, cy + s)], fill=col)


def _index(im, rank, k, col):
    """corner index (rank letter + small pip) in the top-left; the caller rotates a copy for the bottom-right"""
    d = ImageDraw.Draw(im)
    g = _GLYPH[rank]
    for y, row in enumerate(g):
        for x, ch in enumerate(row):
            if ch == "1":
                im.putpixel((7 + x, 4 + y), col)
    _suit(d, 8, 12, 2, col, k)


def card(k):
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.rounded_rectangle([5, 1, 26, 30], radius=3, fill=PAPER, outline=EDGE, width=1)
    d.rounded_rectangle([7, 3, 24, 28], radius=2, outline=(225, 215, 195, 255), width=1)
    idx = Image.new("RGBA", (32, 32), (0, 0, 0, 0))     # corner index on its own layer, copied rotated 180 deg
    if k == 4:      # joker: gold star over a purple jester hat, J index
        col = (140, 40, 200, 255)
        _index(idx, "J", 2, col)
        d.polygon([(16, 7), (18, 13), (24, 13), (19, 17), (21, 23), (16, 19), (11, 23), (13, 17), (8, 13), (14, 13)], fill=(255, 200, 40, 255), outline=(190, 120, 10, 255))
        d.polygon([(11, 27), (13, 21), (16, 25), (19, 21), (21, 27)], fill=col)
    else:
        col = RED if k in (1, 2) else BLK
        _index(idx, "A", k, col)
        _suit(d, 16, 16, 7, col, k)
    im.alpha_composite(idx)
    im.alpha_composite(idx.transpose(Image.ROTATE_180))
    return im


def cards():
    for k in range(5):
        yield "card_%d" % k, card(k)

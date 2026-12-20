"""52 hand-built 16x16 pixel-art HUD icons (26 normal + 26 ultimate), drawn from primitives.
Every icon gets an automatic dark outline; ultimate icons get golden corner brackets."""
import math
from PIL import Image, ImageDraw

OUTLINE = (18, 12, 26, 255)
GOLD = (255, 214, 90, 255)
GOLD_D = (190, 140, 40, 255)
WHITE = (255, 255, 255, 255)
BLACK = (10, 8, 14, 255)


def mixc(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def palette(hexs):
    b = tuple(int(hexs[i:i + 2], 16) for i in (1, 3, 5))
    return {
        "b": b + (255,),
        "l": mixc(b, (255, 255, 255), 0.45),
        "ll": mixc(b, (255, 255, 255), 0.8),
        "d": mixc(b, (0, 0, 0), 0.45),
        "dd": mixc(b, (0, 0, 0), 0.7),
    }


class Ico:
    def __init__(self):
        self.im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def px(self, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16:
            self.im.putpixel((int(x), int(y)), c)

    def rect(self, x0, y0, x1, y1, c):
        self.d.rectangle([x0, y0, x1, y1], fill=c)

    def line(self, x0, y0, x1, y1, c, w=1):
        self.d.line([(x0, y0), (x1, y1)], fill=c, width=w)

    def poly(self, pts, c):
        self.d.polygon(pts, fill=c)

    def circ(self, cx, cy, r, c, fill=True, thick=1):
        for y in range(16):
            for x in range(16):
                dd = math.hypot(x - cx, y - cy)
                if fill and dd <= r:
                    self.px(x, y, c)
                elif not fill and r - thick < dd <= r:
                    self.px(x, y, c)

    def ell(self, cx, cy, rx, ry, c, fill=True, thick=0.22):
        for y in range(16):
            for x in range(16):
                v = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
                if fill and v <= 1:
                    self.px(x, y, c)
                elif not fill and 1 - thick <= v <= 1:
                    self.px(x, y, c)

    def erase_circ(self, cx, cy, r):
        for y in range(16):
            for x in range(16):
                if math.hypot(x - cx, y - cy) <= r:
                    self.im.putpixel((x, y), (0, 0, 0, 0))

    def finish(self, ultimate=False):
        src = self.im
        out = src.copy()
        for y in range(16):
            for x in range(16):
                if src.getpixel((x, y))[3] == 0:
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < 16 and 0 <= ny < 16 and src.getpixel((nx, ny))[3] > 0:
                            out.putpixel((x, y), OUTLINE)
                            break
        if ultimate:
            for (x, y, sx, sy) in ((0, 0, 1, 1), (15, 0, -1, 1), (0, 15, 1, -1), (15, 15, -1, -1)):
                for (ox, oy) in ((0, 0), (sx, 0), (0, sy)):
                    if out.getpixel((x + ox, y + oy))[3] == 0:
                        out.putpixel((x + ox, y + oy), GOLD)
        return out


# ====================================================================================== normal icons
def A1(i, P):  # aerial: crescent slash + wind (was the Gale)
    i.circ(9, 8, 7, P["l"])
    i.erase_circ(11.5, 6.5, 6)
    i.circ(9, 8, 7, P["b"], fill=False, thick=1.3)
    i.erase_circ(11.5, 6.5, 6)
    i.line(0, 11, 5, 11, WHITE)
    i.line(1, 13, 4, 13, P["ll"])
    i.line(0, 8, 3, 8, P["ll"])


def A2(i, P):  # aerial: tornado (was the Gale)
    widths = [12, 10, 9, 7, 6, 5, 4, 3]
    shift = [0, 1, 0, 1, 0, 1, 0, 0]
    y = 1
    for k, w in enumerate(widths):
        x0 = 8 - w // 2 + shift[k]
        i.rect(x0, y, x0 + w - 1, y + 1, P["l"] if k % 2 == 0 else P["b"])
        i.px(x0, y + 1, P["d"])
        y += 2 if k < 7 else 1
    i.px(1, 12, P["ll"])
    i.px(14, 11, P["ll"])
    i.px(2, 6, P["ll"])


def B1(i, P):  # beast: three claw slashes
    for dx in (0, 4, 8):
        i.poly([(2 + dx, 1), (4 + dx, 1), (5 + dx, 8), (4 + dx, 14), (3 + dx, 8)], P["b"])
        i.line(3 + dx, 2, 4 + dx, 8, P["ll"])
    i.px(1, 14, P["l"]); i.px(14, 1, WHITE)


def B2(i, P):  # primal beast: roaring fanged head
    i.poly([(2, 2), (5, 5), (11, 5), (14, 2), (14, 9), (11, 14), (5, 14), (2, 9)], P["b"])
    i.poly([(4, 6), (11, 6), (12, 9), (10, 12), (6, 12), (4, 9)], P["l"])
    i.rect(5, 7, 6, 8, BLACK); i.rect(9, 7, 10, 8, BLACK)
    i.px(5, 7, GOLD); i.px(10, 7, GOLD)
    i.poly([(6, 10), (7, 10), (6.5, 13)], WHITE); i.poly([(9, 10), (10, 10), (9.5, 13)], WHITE)
    i.rect(2, 1, 3, 3, P["d"]); i.rect(13, 1, 14, 3, P["d"])


def C1(i, P):  # rewind clock
    i.circ(8, 8, 6.5, GOLD)
    i.circ(8, 8, 5, (236, 232, 220, 255))
    i.line(8, 8, 8, 4, BLACK)
    i.line(8, 8, 5, 9, BLACK)
    i.px(8, 8, P["b"])
    i.line(2, 4, 3, 2, P["b"])
    i.line(2, 4, 5, 4, P["b"])
    i.rect(1, 3, 2, 5, P["b"])
    i.px(3, 2, P["l"])


def C2(i, P):  # time stop clock (golden, cracked)
    i.circ(8, 8, 7, GOLD)
    i.circ(8, 8, 5.5, (250, 246, 232, 255))
    for (x, y) in ((8, 3), (8, 13), (3, 8), (13, 8)):
        i.rect(x, y, x, y, BLACK)
    i.line(8, 8, 8, 4, BLACK)
    i.line(8, 8, 8, 5, P["d"], 2)
    i.line(8, 8, 11, 8, BLACK)
    i.line(5, 3, 7, 7, P["b"])
    i.line(7, 7, 10, 9, P["b"])
    i.line(10, 9, 11, 12, P["b"])
    i.px(8, 8, GOLD_D)


def D1(i, P):  # green thorn spike
    g, gl, gd = (70, 170, 60, 255), (150, 235, 110, 255), (30, 96, 34, 255)
    i.poly([(14, 1), (11, 3), (3, 11), (2, 14), (5, 13), (13, 5)], g)
    i.line(13, 2, 3, 12, gl)
    i.line(12, 4, 4, 12, gd)
    for (x0, y0, x1, y1) in ((9, 5, 6, 3), (7, 7, 4, 5), (7, 8, 10, 11), (5, 10, 8, 13)):
        i.line(x0, y0, x1, y1, g)
        i.px(x1, y1, gl)
    i.px(14, 1, WHITE)


def D2(i, P):  # skull
    i.circ(8, 6.5, 5.5, (236, 232, 220, 255))
    i.rect(5, 10, 10, 13, (226, 222, 210, 255))
    i.rect(5, 6, 6, 8, BLACK)
    i.rect(9, 6, 10, 8, BLACK)
    i.px(5, 6, P["l"])
    i.px(9, 6, P["l"])
    i.px(7, 9, P["d"])
    i.px(8, 9, P["d"])
    for x in (6, 8, 10):
        i.line(x - 1, 11, x - 1, 13, P["d"])
    i.line(2, 4, 3, 2, P["b"])
    i.line(13, 4, 12, 2, P["b"])
    i.px(2, 2, P["l"])
    i.px(13, 2, P["l"])


def E1(i, P):  # bomb
    i.circ(7, 9, 5, (50, 50, 62, 255))
    i.circ(7, 9, 5, (30, 30, 40, 255), fill=False)
    i.px(5, 7, (140, 140, 160, 255))
    i.px(5, 8, (110, 110, 130, 255))
    i.rect(6, 3, 8, 4, (80, 80, 90, 255))
    i.line(8, 3, 11, 2, (190, 150, 90, 255))
    i.px(12, 1, (255, 240, 120, 255))
    i.px(11, 0, (255, 150, 40, 255))
    i.px(13, 2, (255, 150, 40, 255))
    i.px(12, 2, WHITE)
    i.px(13, 0, (255, 150, 40, 255))


def E2(i, P):  # meteor
    i.poly([(1, 1), (6, 3), (12, 8), (8, 12), (3, 6)], P["d"])
    i.poly([(2, 2), (6, 4), (11, 8), (8, 11), (4, 6)], P["b"])
    i.circ(10.5, 10.5, 4, (255, 150, 40, 255))
    i.circ(10.5, 10.5, 2.6, (255, 220, 90, 255))
    i.circ(10.5, 10.5, 1.2, WHITE)
    i.px(3, 9, (255, 120, 30, 255))
    i.px(1, 7, (255, 200, 60, 255))
    i.px(8, 1, (255, 200, 60, 255))
    i.px(5, 12, (255, 120, 30, 255))


def F1(i, P):  # flame
    i.poly([(8, 1), (11, 6), (12, 10), (10, 14), (6, 14), (4, 10), (5, 6)], (230, 70, 25, 255))
    i.poly([(8, 4), (10, 8), (10, 11), (9, 13), (7, 13), (6, 11), (6, 8)], (255, 150, 30, 255))
    i.poly([(8, 8), (9, 10), (9, 12), (7, 12), (7, 10)], (255, 235, 120, 255))
    i.px(8, 11, WHITE)


def F2(i, P):  # sun
    for k in range(8):
        a = k * math.pi / 4
        x0, y0 = 8 + math.cos(a) * 5.2, 8 + math.sin(a) * 5.2
        x1, y1 = 8 + math.cos(a) * 7.6, 8 + math.sin(a) * 7.6
        i.line(round(x0), round(y0), round(x1), round(y1), (255, 160, 40, 255), 1)
    i.circ(8, 8, 4.5, (255, 200, 60, 255))
    i.circ(8, 8, 3.2, (255, 238, 130, 255))
    i.circ(7.3, 7.3, 1.2, WHITE)


def G1(i, P):  # gravity: a black hole with the foe's launch arrow smashing into the ground
    i.circ(8, 4.5, 3.6, P["d"], fill=False, thick=1.3)
    i.circ(8, 4.5, 2.6, (4, 2, 8, 255))
    i.px(5, 2, P["ll"]); i.px(11, 7, P["l"]); i.px(4, 5, P["l"])
    i.rect(7, 9, 8, 11, P["l"])                     # arrow shaft
    i.poly([(4.5, 11), (11.5, 11), (8, 14.5)], P["b"])
    i.line(5, 12, 10, 12, P["ll"])
    i.line(1, 15, 14, 15, P["d"])                   # ground
    i.px(2, 14, P["l"]); i.px(13, 14, P["l"])       # flying chunks
    i.px(1, 13, P["ll"]); i.px(14, 13, P["ll"])


def G2(i, P):  # event horizon: a dome over the ground with blocks floating up inside it
    i.circ(8, 12, 7.2, P["b"], fill=False, thick=1.3)
    i.rect(0, 12, 15, 15, (0, 0, 0, 0))
    i.rect(1, 13, 14, 14, P["d"])                    # dark floor
    for (x, y, c) in ((3, 9, P["l"]), (7, 6, P["ll"]), (10, 9, P["l"]), (6, 11, P["b"]), (11, 5, P["l"]), (4, 5, P["b"])):
        i.rect(x, y, x + 1, y + 1, c)
        i.px(x, y, WHITE if c == P["ll"] else P["ll"])
    i.px(8, 2, P["ll"]); i.px(7, 3, P["l"]); i.px(9, 3, P["l"])   # an up arrow at the top: things rise
    i.rect(8, 3, 8, 4, P["l"])


def H1(i, P):  # crosshair
    i.circ(7.5, 7.5, 5.5, P["b"], fill=False, thick=1.4)
    i.line(7, 0, 7, 4, P["l"])
    i.line(8, 11, 8, 15, P["l"])
    i.line(0, 8, 4, 8, P["l"])
    i.line(11, 7, 15, 7, P["l"])
    i.rect(7, 7, 8, 8, WHITE)


def H2(i, P):  # paw
    i.ell(8, 11, 4.2, 3.2, P["b"])
    for (x, y) in ((2.5, 7.2), (5.7, 3.6), (10.3, 3.6), (13.5, 7.2)):
        i.circ(x, y, 1.45, P["b"])
    i.px(7, 9, P["l"])
    i.px(8, 9, P["l"])
    i.px(6, 10, P["l"])
    i.px(5, 3, P["l"])
    i.px(10, 3, P["l"])
    i.px(2, 7, P["l"])
    i.px(13, 6, P["l"])


def I1(i, P):  # snowflake
    c = (190, 240, 255, 255)
    for a in (0, 60, 120):
        r = math.radians(a)
        i.line(round(8 + math.cos(r) * 7), round(7.5 + math.sin(r) * 7), round(8 - math.cos(r) * 7), round(7.5 - math.sin(r) * 7), c)
    for a in range(0, 360, 60):
        r = math.radians(a)
        bx, by = 8 + math.cos(r) * 4.6, 7.5 + math.sin(r) * 4.6
        for da in (-35, 35):
            r2 = math.radians(a + da)
            i.line(round(bx), round(by), round(bx + math.cos(r2) * 2.2), round(by + math.sin(r2) * 2.2), c)
    i.rect(7, 7, 8, 8, WHITE)


def I2(i, P):  # ice spikes
    i.poly([(2, 14), (5, 4), (8, 14)], (150, 220, 250, 255))
    i.poly([(6, 14), (9, 1), (12, 14)], (190, 240, 255, 255))
    i.poly([(10, 14), (13, 6), (15, 14)], (130, 200, 240, 255))
    i.poly([(9, 1), (12, 14), (9, 14)], (120, 190, 235, 255))
    i.px(9, 4, WHITE)
    i.px(9, 5, WHITE)
    i.px(5, 8, WHITE)
    i.rect(1, 14, 15, 14, (230, 250, 255, 255))


def J1(i, P):  # bars
    i.rect(1, 2, 14, 3, P["l"])
    i.rect(1, 12, 14, 13, P["l"])
    for x in (2, 5, 8, 11):
        i.rect(x, 3, x + 1, 12, P["b"])
        i.px(x, 4, P["ll"])
    i.rect(13, 3, 14, 12, P["d"])


def J2(i, P):  # cube with padlock
    i.poly([(2, 5), (8, 2), (14, 5), (8, 8)], P["l"])
    i.poly([(2, 5), (8, 8), (8, 15), (2, 12)], P["b"])
    i.poly([(14, 5), (8, 8), (8, 15), (14, 12)], P["d"])
    i.rect(6, 9, 10, 12, GOLD)
    i.rect(6, 12, 10, 12, GOLD_D)
    i.line(7, 9, 7, 7, GOLD_D)
    i.line(9, 9, 9, 7, GOLD_D)
    i.px(8, 6, GOLD_D)
    i.px(8, 10, BLACK)


def K1(i, P):  # water lash
    pts = [(0, 11), (2, 9), (4, 8), (6, 9), (8, 11), (10, 12), (12, 10), (13, 7)]
    for a, b in zip(pts, pts[1:]):
        i.line(a[0], a[1], b[0], b[1], P["b"], 3)
    for a, b in zip(pts, pts[1:]):
        i.line(a[0], a[1] - 1, b[0], b[1] - 1, P["l"])
    i.circ(13.5, 5, 1.6, WHITE)
    i.px(12, 2, P["l"])
    i.px(14, 2, P["l"])
    i.px(15, 5, P["ll"])
    i.px(3, 13, P["ll"])
    i.px(8, 14, P["ll"])


def K2(i, P):  # tentacle
    pts = [(4, 15), (5, 12), (8, 10), (11, 8), (11, 5), (9, 3), (8, 4)]
    for a, b in zip(pts, pts[1:]):
        i.line(a[0], a[1], b[0], b[1], P["b"], 3)
    for (x, y) in ((5, 12), (8, 10), (11, 7), (10, 4)):
        i.px(x, y, P["ll"])
    i.rect(0, 14, 15, 15, P["d"])
    i.px(2, 13, P["l"])
    i.px(13, 13, P["l"])
    i.px(8, 5, P["ll"])


def L1(i, P):  # bolt
    i.poly([(10, 0), (3, 9), (7, 9), (5, 15), (13, 5), (8, 5), (11, 0)], (255, 226, 70, 255))
    i.poly([(9, 3), (6, 8), (9, 8), (7, 12), (11, 6), (8, 6)], WHITE)


def L2(i, P):  # storm cloud + bolt
    i.circ(5, 5, 3, (120, 126, 150, 255))
    i.circ(9, 4, 3.5, (140, 146, 170, 255))
    i.circ(12, 6, 2.5, (120, 126, 150, 255))
    i.rect(3, 6, 13, 8, (120, 126, 150, 255))
    i.rect(3, 8, 13, 8, (90, 96, 120, 255))
    i.poly([(9, 8), (5, 12), (8, 12), (7, 15), (12, 10), (9, 10), (11, 8)], (255, 226, 70, 255))
    i.px(3, 11, P["l"])
    i.px(2, 13, P["l"])


def M1(i, P):  # mischievous: jester hat with bells
    i.poly([(2, 11), (1, 4), (5, 7), (7, 10)], P["b"])
    i.poly([(14, 11), (15, 4), (11, 7), (9, 10)], GOLD)
    i.poly([(5, 10), (8, 2), (11, 10)], P["d"])
    i.rect(3, 10, 13, 12, GOLD)
    i.line(4, 11, 12, 11, GOLD_D)
    i.rect(1, 2, 2, 3, GOLD)
    i.rect(14, 2, 15, 3, GOLD)
    i.rect(7, 0, 8, 1, GOLD)
    i.px(8, 5, P["ll"])
    i.rect(4, 13, 12, 14, (250, 240, 235, 255))
    i.px(6, 14, (220, 30, 60, 255))
    i.px(9, 14, (220, 30, 60, 255))


def M2(i, P):  # mischievous: fan of three playing cards
    i.poly([(1, 6), (5, 3), (9, 12), (5, 15)], (215, 205, 235, 255))
    i.poly([(15, 6), (11, 3), (7, 12), (11, 15)], (240, 225, 200, 255))
    i.rect(5, 1, 11, 13, (252, 246, 232, 255))
    i.line(5, 1, 5, 13, P["d"])
    i.line(11, 1, 11, 13, P["d"])
    i.poly([(8, 3), (10, 7), (8, 11), (6, 7)], (205, 25, 45, 255))
    i.px(6, 2, P["b"])
    i.px(10, 12, P["b"])


def N1(i, P):  # black hole
    i.circ(8, 8, 7, P["d"], fill=False, thick=1.6)
    i.circ(8, 8, 5, P["b"], fill=False, thick=1.1)
    i.circ(8, 8, 3.2, (4, 2, 8, 255))
    for (x, y) in ((2, 5), (3, 3), (5, 2), (12, 3), (13, 5), (14, 10), (11, 13), (5, 13), (2, 11)):
        i.px(x, y, P["l"])
    i.px(13, 12, P["ll"])
    i.px(3, 12, P["ll"])


def N2(i, P):  # eclipse (was the Shadow's)
    i.circ(8, 8, 7, P["d"], fill=False, thick=1.6)
    i.circ(8, 8, 5.6, P["b"], fill=False, thick=1)
    i.circ(8, 8, 4.6, (4, 2, 8, 255))
    for a in range(0, 360, 45):
        r = math.radians(a)
        i.px(round(8 + math.cos(r) * 7.4), round(8 + math.sin(r) * 7.4), P["ll"])
    i.px(12, 5, P["ll"])
    i.px(12, 6, P["l"])
    i.px(11, 4, P["l"])


def O1(i, P):  # warden's gaze: sonic rings around a dark eye
    i.circ(8, 8, 7, P["d"], fill=False, thick=1)
    i.circ(8, 8, 5, P["b"], fill=False, thick=1)
    i.circ(8, 8, 3.2, (8, 28, 34, 255))
    i.circ(8, 8, 1.4, P["ll"])
    i.px(7, 7, WHITE)
    for (x, y) in ((1, 3), (14, 3), (1, 12), (14, 12)):
        i.px(x, y, P["l"])


def O2(i, P):  # abyssal warden: dark head, glowing cyan chest
    sk, skl = (22, 44, 52, 255), (40, 74, 84, 255)
    i.rect(4, 1, 11, 6, sk)
    i.rect(5, 1, 10, 1, skl)
    i.rect(1, 3, 3, 5, skl)
    i.rect(12, 3, 14, 5, skl)
    i.line(5, 4, 6, 5, (6, 14, 18, 255))
    i.line(9, 5, 10, 4, (6, 14, 18, 255))
    i.rect(6, 5, 9, 5, (6, 14, 18, 255))
    i.rect(3, 7, 12, 14, sk)
    i.rect(3, 7, 12, 7, skl)
    i.circ(7.5, 10.5, 2.6, P["b"])
    i.circ(7.5, 10.5, 1.4, WHITE)
    i.line(4, 12, 11, 12, P["d"])
    i.px(2, 9, P["l"])
    i.px(13, 9, P["l"])


def P1(i, P):  # paragon: imbue - a faceted amethyst with an upward sparkle
    i.poly([(5, 4), (10, 4), (13, 8), (8, 15), (3, 8)], P["b"])
    i.poly([(5, 4), (8, 8), (3, 8)], P["l"])
    i.poly([(5, 4), (10, 4), (8, 8)], P["ll"])
    i.poly([(10, 4), (13, 8), (8, 8)], P["b"])
    i.poly([(3, 8), (8, 8), (8, 15)], P["d"])
    i.poly([(8, 8), (13, 8), (8, 15)], P["dd"])
    i.px(6, 5, WHITE)
    i.px(7, 5, WHITE)
    i.line(13, 0, 13, 3, WHITE)
    i.line(11, 1, 15, 1, WHITE)
    i.px(2, 2, P["ll"])
    i.px(1, 13, P["l"])


def P2(i, P):  # paragon: grandmaster's forge - an anvil glowing amethyst under a crown of sparks
    i.rect(2, 7, 12, 9, P["l"])
    i.poly([(12, 7), (15, 8), (12, 9)], P["l"])
    i.line(2, 7, 12, 7, P["ll"])
    i.rect(5, 10, 9, 11, P["d"])
    i.rect(3, 12, 11, 14, P["dd"])
    i.line(3, 12, 11, 12, P["b"])
    for (x, y, c) in ((3, 4, WHITE), (7, 2, WHITE), (11, 4, WHITE), (5, 5, P["ll"]), (9, 5, P["ll"]), (7, 5, P["l"])):
        i.px(x, y, c)
    i.px(7, 1, P["ll"])
    i.px(6, 3, P["l"])
    i.px(8, 3, P["l"])


def Q1(i, P):  # fissure
    i.rect(0, 9, 15, 15, (120, 96, 80, 255))
    i.rect(0, 9, 15, 10, (150, 124, 104, 255))
    pts = [(8, 9), (7, 11), (9, 12), (7, 14), (8, 15)]
    for a, b in zip(pts, pts[1:]):
        i.line(a[0], a[1], b[0], b[1], (255, 150, 40, 255), 2)
    i.poly([(2, 9), (4, 3), (6, 9)], (150, 124, 104, 255))
    i.poly([(10, 9), (12, 4), (14, 9)], (130, 106, 90, 255))
    i.px(4, 5, (190, 164, 144, 255))
    i.px(12, 6, (170, 144, 124, 255))


def Q2(i, P):  # boulder + cracks
    i.circ(8, 8, 6.5, (130, 126, 124, 255))
    i.circ(7, 7, 4.8, (160, 156, 152, 255))
    i.line(8, 2, 6, 7, BLACK)
    i.line(6, 7, 9, 9, BLACK)
    i.line(9, 9, 8, 13, BLACK)
    i.line(9, 9, 12, 8, (60, 56, 56, 255))
    i.px(4, 5, (200, 196, 190, 255))
    i.px(5, 4, (200, 196, 190, 255))
    i.px(14, 14, (130, 126, 124, 255))
    i.px(1, 14, (130, 126, 124, 255))
    i.px(14, 1, (255, 150, 40, 255))


def R1(i, P):  # reversal: riposte - a silver shield with a counter-slash through it
    i.poly([(2, 2), (13, 2), (13, 8), (7, 14), (2, 8)], P["b"])
    i.poly([(4, 4), (11, 4), (11, 8), (7, 12), (4, 8)], P["d"])
    i.line(2, 2, 13, 2, P["ll"])
    i.line(2, 2, 2, 8, P["l"])
    i.line(3, 13, 14, 1, WHITE)
    i.line(4, 13, 14, 2, P["ll"])
    i.px(14, 0, WHITE)
    i.px(1, 14, P["ll"])


def R2(i, P):  # reversal: reckoning - a mirror disc, one half dark, one half bright, with a flash through the middle
    i.circ(7.5, 7.5, 6.6, P["dd"])
    for y in range(16):
        for x in range(16):
            dd = math.hypot(x - 7.5, y - 7.5)
            if dd <= 5.4:
                i.px(x, y, P["d"] if x < 8 else P["ll"])
    i.circ(7.5, 7.5, 6.6, P["l"], fill=False, thick=1.2)
    i.line(8, 1, 8, 14, WHITE)
    i.line(5, 11, 10, 4, P["ll"])
    i.px(10, 5, WHITE)
    i.px(5, 6, P["l"])
    i.px(11, 10, P["b"])


def S1(i, P):  # shadow dash
    for k, a in enumerate((60, 110, 170)):
        c = (P["b"][0], P["b"][1], P["b"][2], a)
        x = 2 + k * 2
        i.circ(x + 3, 4, 2, c)
        i.poly([(x + 1, 7), (x + 6, 7), (x + 7, 13), (x, 13)], c)
    i.circ(11, 4, 2.4, P["dd"])
    i.poly([(8, 7), (14, 7), (15, 14), (8, 14)], P["dd"])
    i.px(11, 4, WHITE)
    i.px(12, 4, WHITE)
    i.line(0, 6, 3, 6, WHITE)
    i.line(0, 10, 2, 10, P["l"])


def S2(i, P):  # umbral pursuit: a blade appears BEHIND the foe
    i.ell(11, 8, 3.2, 6, P["d"], fill=False, thick=0.5)
    i.ell(11, 8, 2, 4.5, (4, 2, 8, 255))
    i.circ(6, 4, 2.4, (34, 26, 52, 255))
    i.poly([(3, 7), (9, 7), (10, 14), (2, 14)], (34, 26, 52, 255))
    i.px(5, 4, P["l"])
    i.px(7, 4, P["l"])
    i.line(15, 1, 10, 7, WHITE)
    i.line(14, 1, 9, 7, P["ll"])
    i.rect(8, 7, 11, 8, P["b"])
    i.px(13, 12, P["l"])
    i.px(14, 10, P["ll"])


def T1(i, P):  # fist
    m, ml, md = (176, 190, 197, 255), (226, 236, 242, 255), (96, 110, 122, 255)
    i.rect(3, 7, 12, 13, m)
    for k in range(4):
        x = 3 + k * 2
        i.rect(x, 3, x + 1, 8, ml if k % 2 == 0 else m)
        i.px(x, 3, WHITE)
        if k:
            i.line(x, 5, x, 8, md)
    i.rect(1, 8, 2, 11, m)
    i.px(1, 8, ml)
    i.rect(3, 12, 12, 13, md)
    i.rect(11, 4, 12, 11, md)
    i.line(4, 9, 10, 9, md)
    for k in range(4):
        i.px(3 + k * 2, 4, GOLD)
    i.px(14, 14, (150, 120, 90, 255))
    i.px(1, 14, (150, 120, 90, 255))
    i.px(7, 15, (150, 120, 90, 255))


def T2(i, P):  # giant
    i.circ(8, 3, 2.2, (150, 164, 172, 255))
    i.rect(3, 5, 12, 6, (176, 190, 197, 255))
    i.rect(5, 6, 10, 11, (150, 164, 172, 255))
    i.rect(1, 5, 3, 12, (176, 190, 197, 255))
    i.rect(12, 5, 14, 12, (176, 190, 197, 255))
    i.rect(0, 12, 4, 14, (222, 232, 238, 255))
    i.rect(11, 12, 15, 14, (222, 232, 238, 255))
    i.rect(5, 12, 7, 15, (110, 124, 134, 255))
    i.rect(8, 12, 10, 15, (110, 124, 134, 255))
    i.px(7, 3, P["l"])
    i.px(9, 3, P["l"])


def U1(i, P):  # ankh
    c = P["l"]
    i.circ(8, 4.5, 3.6, c, fill=False, thick=1.8)
    i.rect(7, 8, 8, 15, c)
    i.rect(3, 10, 12, 11, c)
    i.px(7, 2, WHITE)
    i.px(6, 3, WHITE)
    i.line(7, 8, 7, 14, P["b"])
    i.line(3, 11, 12, 11, P["b"])


def U2(i, P):  # hexagram with skull dot
    c = P["l"]
    i.poly([(8, 0), (15, 12), (1, 12)], c)
    i.poly([(8, 15), (1, 3), (15, 3)], c)
    i.poly([(8, 3), (12, 10), (4, 10)], P["dd"])
    i.poly([(8, 12), (4, 6), (12, 6)], P["dd"])
    i.circ(8, 8, 2.2, (236, 232, 220, 255))
    i.px(7, 8, BLACK)
    i.px(9, 8, BLACK)


def V1(i, P):  # blood drop
    i.poly([(8, 0), (12, 7), (12, 11), (10, 14), (6, 14), (4, 11), (4, 7)], (200, 20, 50, 255))
    i.poly([(8, 3), (10, 8), (10, 12), (8, 13), (6, 12), (6, 8)], (240, 50, 80, 255))
    i.px(6, 8, WHITE)
    i.px(6, 9, (255, 190, 200, 255))
    i.px(8, 15, (150, 10, 30, 255))
    i.px(13, 13, (200, 20, 50, 255))
    i.px(2, 12, (200, 20, 50, 255))


def V2(i, P):  # blood moon + bat
    i.circ(7, 7, 6, (225, 30, 60, 255))
    i.erase_circ(10.5, 5, 5)
    i.circ(7, 7, 6, (255, 90, 110, 255), fill=False, thick=1.2)
    i.erase_circ(10.5, 5, 5)
    i.poly([(10, 11), (12, 10), (13, 11), (14, 10), (15, 12), (13, 12), (12, 14), (11, 12)], BLACK)
    i.px(12, 12, (225, 30, 60, 255))
    i.px(12, 1, WHITE)
    i.px(14, 5, (255, 190, 200, 255))


def W1(i, P):  # portal + arrow
    i.ell(10, 8, 3.2, 7, P["b"], fill=False, thick=0.45)
    i.ell(10, 8, 1.8, 5, (6, 2, 14, 255))
    i.line(0, 8, 9, 8, WHITE)
    i.poly([(8, 5), (13, 8), (8, 11)], WHITE)
    i.px(1, 5, P["l"])
    i.px(0, 11, P["l"])
    i.px(14, 1, P["ll"])
    i.px(14, 15, P["ll"])


def W2(i, P):  # spiral
    cx, cy = 7.5, 7.5
    prev = None
    for k in range(0, 140):
        t = k / 140.0
        a = t * math.pi * 5
        r = 0.8 + t * 6.4
        x, y = round(cx + math.cos(a) * r), round(cy + math.sin(a) * r)
        c = P["ll"] if t > 0.7 else (P["l"] if t > 0.4 else P["b"])
        i.px(x, y, c)
        i.px(x + 1, y, c) if t > 0.55 else None
    i.px(7, 7, WHITE)


def X1(i, P):  # a spectral sword
    i.poly([(14, 0), (15, 1), (6, 10), (5, 9)], (244, 246, 252, 255))
    i.line(14, 1, 6, 9, P["ll"])
    i.line(3, 8, 8, 13, P["b"], 2)
    i.line(4, 12, 1, 15, P["d"], 2)
    i.px(2, 14, P["l"])
    i.px(11, 2, WHITE)
    i.px(2, 4, P["l"])
    i.px(5, 2, P["ll"])


def X2(i, P):  # legion: a ring of swords
    for k in range(6):
        a = math.radians(k * 60 - 90)
        x0, y0 = 8 + math.cos(a) * 3, 8 + math.sin(a) * 3
        x1, y1 = 8 + math.cos(a) * 7.2, 8 + math.sin(a) * 7.2
        i.line(x0, y0, x1, y1, (244, 246, 252, 255), 2)
        i.px(round(x1), round(y1), WHITE)
    i.circ(8, 8, 2.4, P["b"])
    i.circ(8, 8, 1.2, WHITE)


def Y1(i, P):  # roots
    for k, x0 in enumerate((3, 8, 12)):
        pts = [(x0, 15), (x0 + (1 if k % 2 else -1), 11), (x0 + (2 if k % 2 else -2), 7), (x0 + (0 if k % 2 else 1), 3)]
        for a, b in zip(pts, pts[1:]):
            i.line(a[0], a[1], b[0], b[1], (130, 90, 50, 255), 2)
        i.px(pts[-1][0], pts[-1][1] - 1, (90, 200, 90, 255))
    i.px(5, 8, (90, 200, 90, 255))
    i.px(10, 6, (90, 200, 90, 255))
    i.rect(0, 14, 15, 15, (70, 50, 34, 255))


def Y2(i, P):  # thornheart: a green heart bristling with thorns
    g, gl, gd = (60, 160, 70, 255), (150, 230, 120, 255), (28, 88, 36, 255)
    i.circ(5.5, 6, 3.6, g)
    i.circ(10.5, 6, 3.6, g)
    i.poly([(2, 7), (14, 7), (8, 14)], g)
    i.px(4, 4, gl)
    i.px(5, 3, gl)
    i.px(10, 3, gl)
    i.line(8, 8, 8, 13, gd)
    for (x0, y0, x1, y1) in ((2, 3, 0, 1), (13, 3, 15, 1), (1, 8, 0, 9), (15, 8, 14, 9), (5, 12, 3, 14), (11, 12, 13, 14), (8, 1, 8, 0)):
        i.line(x0, y0, x1, y1, (200, 80, 70, 255))
    i.px(0, 1, (255, 150, 120, 255))
    i.px(15, 1, (255, 150, 120, 255))


def Z1(i, P):  # sword strike
    i.rect(7, 1, 8, 10, (236, 248, 252, 255))
    i.rect(8, 1, 8, 10, (190, 220, 232, 255))
    i.poly([(7, 11), (9, 11), (8, 14)], (236, 248, 252, 255))
    i.rect(4, 10, 11, 11, GOLD)
    i.px(2, 4, P["l"])
    i.px(13, 5, P["l"])
    i.px(3, 8, WHITE)
    i.px(12, 2, WHITE)
    i.line(5, 0, 5, 4, P["ll"])
    i.line(11, 0, 11, 3, P["ll"])


def Z2(i, P):  # wings + halo
    w = (245, 250, 255, 255)
    ws = (190, 220, 235, 255)
    i.poly([(7, 8), (1, 3), (2, 8), (1, 11), (4, 12), (7, 12)], w)
    i.poly([(8, 8), (14, 3), (13, 8), (14, 11), (11, 12), (8, 12)], w)
    i.line(7, 9, 2, 7, ws)
    i.line(7, 11, 3, 10, ws)
    i.line(8, 9, 13, 7, ws)
    i.line(8, 11, 12, 10, ws)
    i.ell(7.5, 3, 3.2, 1.4, GOLD, fill=False, thick=0.5)
    i.rect(7, 8, 8, 13, P["l"])


NORMAL = {c: globals()[c + "1"] for c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ"}
ULT = {c: globals()[c + "2"] for c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ"}


def render(letter, ultimate, hexcol):
    ic = Ico()
    P = palette(hexcol)
    (ULT if ultimate else NORMAL)[letter](ic, P)
    return ic.finish(ultimate)



# ====================================================================================== flat in-world icons
def _grid(rows, pal):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                im.putpixel((x, y), pal[ch])
    return im


def skull_icon():
    """red 2D skull floating above a marked foe (not a 3D model)"""
    pal = {"o": (46, 4, 8, 255), "r": (214, 28, 32, 255), "h": (255, 112, 104, 255),
           "k": (20, 0, 2, 255), "d": (150, 12, 18, 255)}
    rows = [
        "................",
        "....oooooooo....",
        "...orrrrrrrro...",
        "..orhhrrrrrrro..",
        "..orhrrrrrrrrro.",
        "..orrrrrrrrrrdo.",
        "..orkkkrrkkkrdo.",
        "..orkkkrrkkkrdo.",
        "..orrkkrrkkrrdo.",
        "...orrrkkrrrdo..",
        "....orrrrrrdo...",
        "....orrrrrrdo...",
        "....orkrkrkdo...",
        ".....oooooo.....",
        "................",
        "................",
    ]
    # tidy to 16 wide
    rows = [(r + "." * 16)[:16] for r in rows]
    return _grid(rows, pal)


def wind_icon():
    """cyan 2D wind symbol floating above a marked foe (slim, not thick)"""
    c, l, d = (60, 230, 235, 255), (190, 255, 255, 255), (20, 150, 170, 255)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    def put(x, y, col):
        if 0 <= x < 16 and 0 <= y < 16:
            im.putpixel((x, y), col)
    # top swoosh with a curl
    for x in range(1, 11): put(x, 4, c)
    for (x, y) in ((11, 4), (12, 3), (12, 2), (11, 1), (10, 1), (9, 2)): put(x, y, c)
    # middle swoosh (longest)
    for x in range(0, 13): put(x, 8, l if x % 5 == 0 else c)
    for (x, y) in ((13, 8), (14, 7), (14, 6), (13, 5), (12, 5)): put(x, y, c)
    # bottom swoosh with a curl
    for x in range(3, 10): put(x, 12, c)
    for (x, y) in ((10, 12), (11, 13), (11, 14), (10, 14), (9, 13)): put(x, y, c)
    # shading
    for x in range(2, 10): put(x, 5, d)
    for x in range(1, 12): put(x, 9, d)
    for x in range(4, 9): put(x, 13, d)
    return im


def xp_bar(step, steps=25):
    """182x5 cyan XP-style charge bar (opaque, exactly the size of the vanilla XP bar so it covers it)"""
    W, H = 182, 5
    im = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    inner = W - 2
    fill = round(inner * step / steps)
    for y in range(1, H - 1):
        for x in range(1, W - 1):
            base = (44, 48, 54, 255) if y == 2 else (30, 33, 38, 255)
            if (x - 1) < fill:
                base = {1: (170, 255, 255, 255), 2: (40, 226, 232, 255), 3: (14, 150, 168, 255)}[y]
            im.putpixel((x, y), base)
    if step >= steps:   # fully charged: bright sheen on the whole bar
        for x in range(1, W - 1):
            im.putpixel((x, 1), (235, 255, 255, 255))
    return im

"""Draws the 16x16 status effect icons of the weapon passives, in the manner of RPG Series: each has its own outline, light and scene."""
import math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template', 'textures', 'mob_effect')
R = {  # ramps, dark to light: 1..6
 'red': '2a0509 5c0a12 9c141c d8282c f86048 ffc8a0', 'sand': '3a2410 6e4820 a87838 d8a85c f4d490 fff6d0', 'violet': '150a28 32185c 5a30a0 8c54dc c08cff f0dcff',
 'bone': '2c2418 5c4c34 948460 c8b88c ece0bc fffcec', 'orange': '321004 702408 b84a10 f08420 ffbc50 fff0b0', 'teal': '04201e 0a4844 107c74 20bcac 68f0dc dcfff8',
 'cream': '2e2818 60543a 988a64 ccc09c f0e8c8 ffffff', 'night': '081a2c 103a58 1c6486 3c9cb8 84d8dc e0fffa', 'acid': '10240a 24500c 4a8810 80c81c bcf44c f4ffb8',
 'rot': '14200c 34441c 5c742c 8ca840 c0d070 eef0b0', 'gold': '3a1c04 7c480a b87c14 f0b828 ffe26c fffcd0', 'sky': '081838 10387c 1c64c0 3c9cf4 8cd4ff eefcff',
 'cyan': '04203c 08487c 0c80b8 28c0ec 88f0ff f4ffff', 'fire': '340804 841404 d03808 fc7c10 ffc83c fffcc0', 'stone': '1c1a18 3c3a36 646058 94907f c4c0ac f0ecdc',
 'blood': '1c0408 480810 840c18 c81824 f04838 ff9c80', 'jungle': '1c1004 4c2c08 904c10 d87c1c f8b440 fff0a0', 'green': '04240c 0a5420 128c38 28c858 7cf49c e8ffe8',
 'steel': '14181e 303a46 5a6a7a 90a4b4 c8d8e4 ffffff', 'wood': '20100a 442414 704024 98603a c08850 e8c08c'}
def ramp(n): return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in R[n].split()]
K = 16  # painted 16 times larger, then brought down to pixels
class Art:
    """A small painting: lit shapes and a glow that follows their outline, brought down to 16x16 with few colours."""
    def __init__(self, seed=1):
        self.rgb = np.zeros((16 * K, 16 * K, 3)); self.a = np.zeros((16 * K, 16 * K)); self.rnd = np.random.default_rng(seed)
        self.y, self.x = np.mgrid[0:16 * K, 0:16 * K] / K
    def noise(self, n=16, seed=0):
        g = np.random.default_rng(seed).random((16, 16)) * 90 + np.repeat(np.repeat(np.random.default_rng(seed + 50).random((8, 8)), 2, 0), 2, 1) * 120 + 22
        return np.asarray(Image.fromarray(g.astype('uint8')).resize((16 * K, 16 * K), Image.NEAREST), float) / 255 - .5
    def poly(self, *pts, soft=0):
        im = Image.new('L', (16 * K, 16 * K)); ImageDraw.Draw(im).polygon([(x * K, y * K) for x, y in pts], fill=255); return np.asarray(im, float) / 255
    def oval(self, x, y, rx, ry=None, turn=0):
        t = math.radians(turn); dx, dy = self.x - x, self.y - y; u, v = dx * math.cos(t) + dy * math.sin(t), -dx * math.sin(t) + dy * math.cos(t)
        return ((u / rx) ** 2 + (v / (ry or rx)) ** 2 <= 1).astype(float)
    def line(self, pts, w0, w1=None):
        """a stroke that goes from width w0 to w1"""
        w1 = w0 if w1 is None else w1; m = np.zeros_like(self.a); n = len(pts) - 1
        for i in range(n):
            (x0, y0), (x1, y1) = pts[i:i + 2]; dx, dy = x1 - x0, y1 - y0; L = dx * dx + dy * dy or 1
            t = np.clip(((self.x - x0) * dx + (self.y - y0) * dy) / L, 0, 1); d = np.hypot(self.x - x0 - t * dx, self.y - y0 - t * dy)
            m = np.maximum(m, d <= (w0 + (w1 - w0) * (i + t) / n) / 2)
        return m.astype(float)
    def tone(self, name, v):
        p = np.array([c[:3] for c in ramp(name)], float); v = np.clip(v, 0, 1) * 5; i = np.minimum(v.astype(int), 4); f = (v - i)[..., None]
        return p[i] * (1 - f) + p[i + 1] * f
    def paint(self, m, name, v): self.rgb = np.where(m[..., None] > .5, self.tone(name, np.broadcast_to(v, m.shape)), self.rgb); self.a = np.maximum(self.a, m > .5)
    def solid(self, m, name, lo=.15, hi=.95, bevel=1.2, grain=.12, seed=3):
        """a lit body: bright towards the upper left, dark on the far edge"""
        b = np.asarray(Image.fromarray((m * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(bevel * K)), float) / 255
        gy, gx = np.gradient(b); lit = np.clip((gx + gy) * K * bevel * 1.1, -1, 1)
        self.paint(m, name, (lo + hi) / 2 + (hi - lo) / 2 * lit + self.noise(16, seed) * grain)
    def aura(self, name, w=2.2, seed=5, hi=.95, rough=1.2, inner=.05):
        """a jagged glow hugging everything painted so far, dark next to it and bright at the outer edge"""
        im = Image.fromarray((self.a * 255).astype('uint8')); d = np.full(self.a.shape, 99.)
        for i in range(1, int((w + rough) * 4) + 1):
            g = np.asarray(im.filter(ImageFilter.MaxFilter(3)).resize(im.size)); im = Image.fromarray(g)
            for _ in range(1): im = im.filter(ImageFilter.MaxFilter(5))
            d = np.where((np.asarray(im) > 127) & (d > 90), i / 4 * .75, d)
        lim = w + self.noise(16, seed) * rough; ring = (self.a < .5) & (d <= lim)
        old = self.a.copy(); self.paint(ring.astype(float), name, inner + (hi - inner) * np.clip(d / np.maximum(lim, .3), 0, 1) ** 1.3 + self.noise(16, seed + 1) * .3)
    def field(self, name, v, m=None): self.paint(np.ones_like(self.a) if m is None else m, name, v)
    def done(self, colours=30):
        a = self.a.reshape(16, K, 16, K).mean((1, 3)); w = self.a[..., None]
        c = (self.rgb * w).reshape(16, K, 16, K, 3).sum((1, 3)) / np.maximum(w.reshape(16, K, 16, K, 1).sum((1, 3)), 1)
        q = np.pad(c * (a > .45)[..., None], ((1, 1), (1, 1), (0, 0))); n = np.pad((a > .45).astype(float), 1)
        near = lambda k: sum(np.roll(k, (i, j), (0, 1)) for i in (-1, 0, 1) for j in (-1, 0, 1))[1:-1, 1:-1]
        c = c + .6 * (c - near(q) / np.maximum(near(n), 1)[..., None])  # crisp pixels instead of soft ones
        grey = c.mean(-1, keepdims=True); c = np.clip((grey + (c - grey) * 1.15 - 112) * 1.38 + 118, 0, 255); im = Image.fromarray(c.astype('uint8')).quantize(colours, Image.MEDIANCUT, dither=Image.NONE).convert('RGBA')
        im.putalpha(Image.fromarray(((a > .45) * 255).astype('uint8'))); return im
def icon(f): I[f.__name__] = f; return f
I = {}
@icon
def infested():  # a leech with an open maw, facing you
    A = Art(); A.solid(A.line([(15, 15), (13, 11), (9.5, 9)], 4.4, 8), 'red', -.1, .6, 1.4, .08)
    for x, y in ((14.4, 13), (12.6, 10.4)): A.paint(A.line([(x - 3.4, y + 2.6), (x, y - .4), (x + .6, y - 3)], .8), 'blood', .05)
    A.solid(A.oval(6.8, 6.8, 6.2), 'red', .1, 1.05, 1.5, .08); A.paint(A.oval(6.9, 6.9, 4.1), 'blood', .22); A.paint(A.oval(7.1, 7.1, 2.1), 'blood', .0)
    for i in range(7):
        t = math.tau * i / 7 + .3; c, n = math.cos(t), math.sin(t); A.paint(A.poly((6.9 + 4.5 * c - n * 1.1, 6.9 + 4.5 * n + c * 1.1), (6.9 + 4.5 * c + n * 1.1, 6.9 + 4.5 * n - c * 1.1), (6.9 + 1.7 * c, 6.9 + 1.7 * n)), 'cream', .98)
    return A.done()
@icon
def dusted():  # a sand devil
    A = Art(2)
    for y, w, x in ((1.6, 14, 8), (4.2, 12.4, 8.6), (6.8, 9.6, 7.4), (9.2, 7, 8.4), (11.4, 4.8, 7.6), (13.4, 3.2, 8.2), (15, 1.8, 7.8)):
        r = 1.75 if y < 8 else 1.35; A.paint(A.oval(x, y, w / 2, r, -6), 'sand', .95 - (A.x - x + w / 2) / w * .85 + (A.y < y - r * .1) * .12); A.paint(A.oval(x + .3, y - r * .35, w / 2 * .72, r * .4, -6), 'sand', .14)
    for x, y, r in ((1.4, 8.6, .8), (14.4, 9.6, .9), (12.6, 13.4, .7), (3, 12.6, .8)): A.paint(A.oval(x, y, r), 'sand', .75)
    return A.done()
@icon
def eclipsed():  # the black sun over a violet sky
    A = Art(3); d = np.hypot(A.x - 9, A.y - 7); t = np.arctan2(A.y - 7, A.x - 9)
    A.field('violet', .62 - d * .055 + .28 * np.maximum(0, np.cos(t * 4 + .5)) ** 3 + A.noise(16, 6) * .22)
    A.paint(A.oval(9, 7, 5.6), 'violet', .72 + .28 * np.cos(t - 2.3)); A.paint(A.oval(9.5, 6.5, 4.6), 'violet', .02 + A.noise(16, 9) * .08)
    A.paint(A.poly((0, 16), (0, 12.5), (3, 11.4), (5, 13), (8, 12.6), (11, 14), (16, 13), (16, 16)), 'violet', .06); return A.done()
@icon
def crushed():  # a shield bursting under a blow
    A = Art(4); P = [[(1, 2), (6.6, .8), (6, 5), (7.2, 7.4), (1.4, 8)], [(9.6, .6), (15, 2), (14.6, 7), (9.6, 7.6), (8.4, 4.6)], [(1.6, 9.8), (6.8, 9.2), (6.2, 15.2), (3, 13)], [(9.4, 9.4), (14.2, 8.8), (12.6, 13), (8.8, 15.8)]]
    for i, q in enumerate(P): A.solid(A.poly(*q), 'steel', -.05, 1.05, .8, .12, i)
    for a, b in (((2.6, 3), (5.6, 2.4)), ((10.6, 2.4), (13.6, 3.2))): A.paint(A.line([a, b], .8), 'steel', 1.)
    A.aura('blood', 1.6, hi=.9, rough=1.2); A.paint(A.poly((8, 3.4), (9, 6.8), (13, 7.8), (9.4, 9.2), (8.4, 13.6), (7, 9.6), (2.8, 8.6), (6.8, 7)), 'fire', 1.1 - np.hypot(A.x - 8, A.y - 8.2) * .14); return A.done()
@icon
def prey_mark():  # the eye of the hunter
    A = Art(5); m = A.oval(8, 12.2, 9.6, 8.4) * A.oval(8, 3.8, 9.6, 8.4); d = np.hypot(A.x - 8, (A.y - 8))
    A.field('orange', .08 + A.noise(16, 3) * .12, A.poly((0, 8), (4, 2.4), (8, .6), (12, 2.4), (16, 8), (12, 13.6), (8, 15.4), (4, 13.6)))
    A.paint(m, 'gold', 1.0 - d * .1 + A.noise(16, 5) * .15); A.paint(A.oval(8, 8, 3.7), 'orange', .75 - d * .1 + .2 * (A.y < 8)); A.paint(A.oval(8, 8, 1.1, 3.7), 'jungle', .0)
    A.paint(A.oval(6.6, 6.4, .8), 'cream', 1.)
    A.paint(A.line([(0.4, 7.6), (4, 3.6), (8, 2.2), (12, 3.6), (15.6, 7.6)], 1.0), 'orange', .62); A.paint(A.line([(.4, 8.4), (4, 12.4), (8, 13.8), (12, 12.4), (15.6, 8.4)], 1.0), 'orange', .35)
    A.aura('blood', 1.2, hi=.7, rough=1.4); return A.done()
@icon
def blood_hex():  # a skull burning with cold fire
    A = Art(6); fl = A.poly((1.4, 11), (.8, 6), (2.6, 7), (2.4, 2.2), (5, 4.6), (6.8, .2), (8.8, 3.6), (11.4, .8), (11.8, 4.6), (14.4, 3), (13.8, 7), (15.4, 7.4), (14, 12), (11, 15.6), (5, 15.6))
    A.paint(fl, 'teal', .9 - np.hypot(A.x - 8, A.y - 10) * .085 + A.noise(16, 7) * .4 + (A.y < 5) * .18)
    sk = np.maximum(A.oval(8, 8.2, 5.1, 4.5), A.poly((4.8, 10.6), (11.2, 10.6), (10.6, 15), (5.4, 15))); A.solid(sk, 'cream', .28, 1.1, 1.1, .04)
    A.paint(A.oval(6, 8.8, 1.45, 1.3), 'blood', .0); A.paint(A.oval(10.1, 8.8, 1.45, 1.3), 'blood', .0); A.paint(A.oval(6.2, 9, .6), 'teal', .95); A.paint(A.oval(9.9, 9, .6), 'teal', .95)
    A.paint(A.poly((8, 10.2), (7.3, 11.8), (8.7, 11.8)), 'blood', .1)
    for x in (6.5, 8, 9.5): A.paint(A.line([(x, 13), (x, 15)], .4), 'wood', .1)
    return A.done()
@icon
def frozen_moment():  # an hourglass caught in shards of time
    A = Art(7)
    for x, y, x1, y1, w in ((8, 8, .4, 3, 2.6), (8, 8, 15.6, 13, 2.8), (8, 8, 15, 5, 2), (8, 8, 1.4, 12, 2)): A.paint(A.line([(x, y), (x1, y1)], w, .3), 'night', .55 + A.noise(16, 8) * .5)
    r = lambda x, y: (8 + (x * .87 - y * .5), 8 + (x * .5 + y * .87))
    A.solid(A.poly(r(-3.4, -5.4), r(3.4, -5.4), r(2.8, -2.6), r(.7, 0), r(2.8, 2.6), r(3.4, 5.4), r(-3.4, 5.4), r(-2.8, 2.6), r(-.7, 0), r(-2.8, -2.6)), 'night', .35, 1., 1.)
    A.paint(A.poly(r(-2, -3), r(2, -3), r(.3, -.2), r(-.3, -.2)), 'sand', .85); A.paint(A.poly(r(0, 1.4), r(2.4, 4.8), r(-2.4, 4.8)), 'sand', .7)
    for k in (-1, 1): A.solid(A.line([r(-4.3, 5.9 * k), r(4.3, 5.9 * k)], 2.), 'gold', .2, .98, .6)
    return A.done()
@icon
def slumber():  # the moon with a sleeping face
    A = Art(8); m = A.oval(7.2, 8.4, 7) * (1 - A.oval(11.8, 5.6, 5.9)); A.solid(m, 'cream', .3, 1.1, 1.3, .04); A.aura('night', 1.5, hi=.7)
    A.paint(A.line([(3.2, 8.4), (4.2, 9.2), (5.4, 8.8)], .75), 'night', .1); A.paint(A.line([(5.2, 11.8), (6.4, 12.2)], .7), 'sand', .25)
    for x, y, k in ((11.6, 4.4, 2.5), (14, 9.4, 1.6)):
        A.paint(A.poly((x, y - k), (x + k * .25, y - k * .25), (x + k, y), (x + k * .25, y + k * .25), (x, y + k), (x - k * .25, y + k * .25), (x - k, y), (x - k * .25, y - k * .25)), 'teal', .95)
    return A.done()
@icon
def corroded():  # acid eats a breastplate
    A = Art(9); b = A.poly((1.8, 1.6), (5.2, 1), (8, 3), (10.8, 1), (14.2, 1.6), (15, 6), (12.8, 7.4), (12.6, 14), (8, 15.4), (3.4, 14), (3.2, 7.4), (1, 6)); A.solid(b, 'steel', .0, .9, 1.1, .1); A.paint(A.line([(8, 4.6), (8, 15)], .6), 'steel', .05)
    A.solid(A.poly((1.8, 1.4), (5.2, .8), (8, 2.8), (10.8, .8), (14.4, 1.4), (15, 5), (13, 5.4), (12.4, 10), (10.8, 10), (10.4, 5.4), (8.8, 5.6), (8.4, 8), (7, 8), (6.6, 5), (5.6, 5.6), (5.4, 12.6), (3.8, 12.6), (3.4, 5.6), (1.2, 5)), 'acid', .32, 1.05, .7, .08)
    for x, y, r in ((9.6, 11.6, 1.3), (6.8, 13.4, .8)): A.paint(A.oval(x, y, r + .6), 'acid', .8); A.paint(A.oval(x, y, r), 'acid', .02)
    A.aura('acid', 1.3, hi=.6, rough=1); return A.done()
@icon
def festering():  # a rotting heart
    A = Art(10); h = np.maximum(np.maximum(A.oval(4.8, 5.4, 4, 3.8), A.oval(11.2, 5.4, 4, 3.8)), A.poly((1.2, 7), (14.8, 7), (8, 15))); A.solid(h, 'acid', .06, .95, 1.6, .1)
    w = A.poly((8.6, 2.4), (10.6, 4.8), (9, 7), (11.2, 8.4), (8, 14), (8.4, 9.8), (6.2, 8), (7.8, 5.4)); A.paint(np.maximum(w, A.line([(8.6, 2.4), (6.6, 7.8), (8, 13), (11, 8.4), (9.4, 6.8), (10.6, 4.8)], 1)), 'blood', .12); A.paint(w, 'red', .68 + (A.x - 8) * .06)
    for x, y in ((3.6, 7.6), (12.8, 6.2)): A.paint(A.oval(x, y, 1.1), 'rot', .08); A.paint(A.oval(x - .3, y - .3, .5), 'rot', .5)
    A.aura('violet', 1.5, hi=.72, rough=1.3); return A.done()
@icon
def royal_decree():  # a crown before rays of light
    A = Art(11); t = np.arctan2(A.y - 10, A.x - 8); d = np.hypot(A.x - 8, A.y - 10); A.paint(((np.cos(t * 9) > -.1) & (d < 10.4) & (A.y < 13) | (d < 6) & (A.y < 13)).astype(float), 'red', .72 - d * .05 + .2 * np.cos(t * 9) + A.noise(16, 3) * .15)
    A.solid(A.poly((1.2, 5.2), (4.4, 8.6), (8, 2.4), (11.6, 8.6), (14.8, 5.2), (13.4, 14.8), (2.6, 14.8)), 'gold', .22, 1., 1.2, .15); A.paint(A.line([(2.6, 12), (13.4, 12)], .8), 'gold', .12)
    for x, y in ((1.4, 4.8), (8, 2), (14.6, 4.8)): A.paint(A.oval(x, y, 1.2), 'cream', .92)
    for x, n in ((5, 'sky'), (8, 'red'), (11, 'sky')): A.paint(A.oval(x, 13.4, .9), n, .75)
    return A.done()
@icon
def wanderlust():  # a compass needle flying down the road
    A = Art(12); A.paint(A.poly((16, 0), (16, 7), (6, 16), (0, 16), (0, 10), (9, 0)), 'sky', .18 + .5 * (np.cos((A.x + A.y - 16) * .9) > .2) + A.noise(16, 3) * .3)
    A.solid(A.poly((15.4, .6), (10, 10), (6, 6)), 'cream', .3, 1.1, .8, .05); A.solid(A.poly((.8, 15.2), (10, 10), (6, 6)), 'red', .05, .95, .8, .05); A.paint(A.poly((15.4, .6), (10, 10), (8, 8)), 'cream', .5); A.paint(A.poly((.8, 15.2), (10, 10), (8, 8)), 'red', .2)
    A.paint(A.oval(8, 8, 1.9), 'gold', .8 - (A.x + A.y - 16) * .12); A.paint(A.oval(8, 8, .7), 'wood', .1); return A.done()
@icon
def superconductor():  # a bolt that splits
    A = Art(13); A.paint(A.poly((3, 0), (16, 0), (16, 8), (13, 13), (6, 16), (0, 16), (0, 7)), 'cyan', .2 + .28 * np.cos((A.x + A.y) * .9) * .5 + A.noise(16, 4) * .28)
    b = np.maximum(A.poly((13.6, .4), (6.4, 6.8), (8.6, 7.6), (1.6, 15.4), (11.6, 7.6), (8.8, 6.8), (15.4, .4)), A.line([(9, 7.4), (12.2, 10), (11.4, 11.6), (14.6, 14.4)], 1.5, .5)); g = np.asarray(Image.fromarray((b * 255).astype('uint8')).filter(ImageFilter.GaussianBlur(K * .9)), float) / 255
    b2 = np.maximum(b, A.line([(8, 7.4), (4, 5), (3.8, 3), (1, 1.4)], 1.3, .5)); A.paint((g > .16).astype(float), 'cyan', .55 + g * .5); A.paint(b2, 'cyan', .97); return A.done()
@icon
def kindling():  # a blade on fire
    A = Art(14); f = A.poly((0, 12), (1.6, 6.8), (3.6, 8), (4, 2.6), (7, 5), (8.4, .2), (11, 3), (15.6, .2), (14.4, 5.6), (16, 8.4), (12.6, 9.4), (12.4, 13), (8.6, 12), (6, 16), (1, 16))
    A.paint(f, 'fire', .72 - np.abs(A.x - 16 + A.y) * .055 + A.noise(16, 3) * .42)
    A.solid(A.poly((14.8, 1.2), (14.2, 4), (6.4, 11.8), (4.2, 9.6), (12, 1.8)), 'steel', .3, 1.1, .7, .06); A.paint(A.line([(13.4, 2.6), (5.6, 10.4)], .8), 'fire', .85)
    A.paint(A.line([(3, 8.8), (7.2, 13)], 1.5), 'gold', .7); A.paint(A.line([(4.6, 11.4), (1.2, 14.8)], 1.6), 'wood', .3); return A.done()
@icon
def stoneskin():  # a fist of stone
    A = Art(15); A.solid(A.poly((3.6, 9), (13.4, 9), (12.4, 12.6), (12, 16), (5, 16), (4.6, 12.8)), 'stone', .0, .7, 1.2, .16)
    for i, (y, h) in enumerate(((2.4, 7), (1.4, 8), (1.8, 7.8), (3.2, 6.4))):
        x = 1.8 + i * 3.2; A.solid(A.poly((x + .3, y), (x + 2.7, y), (x + 2.95, y + 1), (x + 2.9, y + h), (x + .1, y + h), (x, y + 1)), 'stone', .02, 1.05, .8, .12, i); A.paint(A.line([(x + .2, y + 3.6), (x + 2.8, y + 3.6)], .7), 'stone', .06)
    A.solid(A.poly((1.4, 8.2), (8.6, 8), (10.6, 9.4), (9.8, 11.6), (3.4, 12), (1.4, 10.6)), 'stone', .1, 1.05, .8, .12, 9); A.paint(A.line([(3.2, 12.4), (10, 12), (11.4, 9.8)], .7), 'stone', .0)
    A.paint(A.line([(11.8, 10.6), (10.6, 13), (11.2, 14.6)], .6), 'fire', .72); A.aura('wood', 1.5, hi=1., rough=1.2); return A.done()
@icon
def retribution():  # two edges meet and burst
    A = Art(16); d = np.hypot(A.x - 8, A.y - 8); t = np.arctan2(A.y - 8, A.x - 8); A.paint((d < 5 + 2.8 * np.abs(np.cos(t * 4)) ** 6 + 1).astype(float), 'teal', .5 - d * .05 + A.noise(16, 6) * .35)
    for s in (0, 1):
        q = lambda x, y: (16 - x, y) if s else (x, y)
        A.solid(A.poly(q(.4, .6), q(3.4, 1.2), q(12.4, 10.6), q(10.6, 12.4), q(1.2, 3.4)), 'steel', .25, 1.05, .7, .08); A.paint(A.line([q(9, 13.4), q(13.4, 9)], 1.4), 'gold', .7); A.paint(A.line([q(12, 12), q(15, 15)], 1.7), 'wood', .25)
    A.paint(A.poly((8, 2.6), (9, 6), (12.4, 6.8), (9.2, 8), (8, 11.6), (6.8, 8), (3.6, 6.8), (7, 6)), 'cyan', 1.05 - np.hypot(A.x - 8, A.y - 6.8) * .13); return A.done()
@icon
def blood_scent():  # three claw marks
    A = Art(17); m = []
    for x, y, L in ((5.2, 1.2, 1), (9.8, .4, 1.1), (14.4, 1.4, .95)):
        c = [(x + 1.2, y), (x - .4, y + 4 * L), (x - 2.6, y + 9 * L), (x - 5, y + 13.4 * L)]; m.append(A.poly((x + 1.4, y - .3), (x + 1, y + 4.4 * L), (x - 1.1, y + 9.6 * L), (x - 5.2, y + 14 * L), (x - 3.2, y + 8.4 * L), (x - 1.5, y + 3.8 * L)))
    for k in m: A.paint(k, 'red', .78 + (A.noise(16, 3)) * .2)
    A.aura('blood', 1.0, hi=.62, inner=.05, rough=1.4)
    for (x, y, L) in ((5.2, 1.2, 1), (9.8, .4, 1.1), (14.4, 1.4, .95)): A.paint(A.line([(x + .4, y + 1.6), (x - .5, y + 4.6 * L), (x - 2, y + 8.6 * L)], .8, .4), 'red', 1.05)
    A.paint(A.poly((12.4, 10.8), (13.8, 13.4), (12.4, 15.2), (11, 13.4)), 'red', .6); return A.done()
@icon
def jungle_fury():  # the roaring cat
    A = Art(18); h = A.poly((.8, .8), (4.4, 2), (8, 1.4), (11.6, 2), (15.2, .8), (15, 7), (13.4, 11.4), (11.4, 15.4), (4.6, 15.4), (2.6, 11.4), (1, 7)); A.solid(h, 'jungle', .28, .9, 1.4, .22)
    for x, y in ((3.6, 5), (8, 3), (12.4, 5), (5.6, 3.6), (10.4, 3.6), (2.6, 8.6), (13.4, 8.6)): A.paint(A.oval(x, y, .7), 'jungle', .03)
    for k in (-1, 1): A.paint(A.poly((8 + 1.4 * k, 7.4), (8 + 4.8 * k, 5.4), (8 + 4.4 * k, 7.6), (8 + 2.4 * k, 8.2)), 'acid', .92); A.paint(A.oval(8 + 3.2 * k, 7, .4, .9), 'jungle', 0.)
    A.solid(A.poly((6, 7.8), (10, 7.8), (11.4, 10), (8, 10.4), (4.6, 10)), 'cream', .4, .95, .6); A.paint(A.poly((7, 7.8), (9, 7.8), (8, 9.2)), 'blood', .15)
    A.paint(A.poly((4.6, 10.2), (11.4, 10.2), (10.6, 14.6), (5.4, 14.6)), 'blood', .12); A.paint(A.oval(8, 13.9, 1.7, 1.1), 'red', .65)
    for x in (5.5, 10.5): A.paint(A.poly((x - .9, 10), (x + .9, 10), (x, 13.4)), 'cream', 1.)
    A.aura('blood', 1.1, hi=.85, rough=1.1); return A.done()
@icon
def emerald_guard():  # a cut emerald
    A = Art(19); P = [(5, .6), (11, .6), (15, 5), (14.2, 10.4), (8, 15.8), (1.8, 10.4), (1, 5)]; q = [(6, 4), (10, 4), (12, 6.4), (11.4, 9.4), (8, 12), (4.6, 9.4), (4, 6.4)]
    for i, v in enumerate((.86, .55, .3, .12, .28, .66, 1.)): j = (i + 1) % 7; A.paint(A.poly(P[i], P[j], q[j], q[i]), 'green', v + A.noise(16, 3) * .1)
    A.paint(A.poly(*q), 'green', .78 - (A.x + A.y - 12) * .07); A.paint(A.poly((5.4, 6), (8.4, 4.8), (5.6, 9)), 'green', 1.); A.paint(A.line(P + P[:1], .55), 'green', .92); return A.done()
@icon
def rebellion():  # the banner of the uprising
    A = Art(20); c = A.poly((3.6, 2), (7, 3), (10, 1.6), (13, 2.6), (16, 1.4), (16, 8.4), (14.2, 9.6), (15.8, 12.4), (12, 11.4), (9.4, 13.8), (7.6, 11.6), (3.6, 13)); fold = np.sin((A.x + A.y * .18) * 1.12 + 1.2)
    A.paint(c, 'red', .5 + .36 * fold - (A.y - 7) * .022); A.paint(A.line([(3.6, 2.4), (7, 3.4), (10, 2), (13, 3), (16, 1.8)], .8), 'red', .95)
    for t in range(8): a = math.tau * t / 8; A.paint(A.line([(9.9 + 1.6 * math.cos(a), 7.4 + 1.6 * math.sin(a)), (9.9 + 3.5 * math.cos(a), 7.4 + 3.5 * math.sin(a))], .9, .5), 'gold', .85)
    A.paint(A.oval(9.9, 7.4, 1.9), 'gold', 1. - np.hypot(A.x - 9.2, A.y - 6.8) * .16)
    A.solid(A.line([(2.6, 1), (2.6, 16)], 1.9), 'wood', .1, 1., .6, .05); A.paint(A.poly((2.6, -.6), (4.2, 1.6), (2.6, 3), (1, 1.6)), 'gold', .95); return A.done()
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True); ims = []
    for n, f in I.items(): im = f(); im.save(os.path.join(OUT, n + '.png')); ims.append(im)
    import sys
    if len(sys.argv) > 1:
        s = Image.new('RGB', (10 * 136, 2 * 136), (60, 60, 66))
        for i, im in enumerate(ims): b = im.resize((128, 128), 0); s.paste(b, (i % 10 * 136 + 4, i // 10 * 136 + 4), b)
        s.save(sys.argv[1])
    print(len(ims))

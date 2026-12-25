"""The 16x16 icons of the third pack's effects. python tools/weapons/icons3.py [SHEET.png]"""
import math, os, sys
import numpy as np
from PIL import Image
import fx_models3  # the colours
from icons import Art, OUT
I = {}
def icon(f): I[f.__name__] = f; return f
def star(A, x, y, k, tex, v=1.0): A.paint(A.poly((x, y - k), (x + k * .28, y - k * .28), (x + k, y), (x + k * .28, y + k * .28), (x, y + k), (x - k * .28, y + k * .28), (x - k, y), (x - k * .28, y - k * .28)), tex, v)
def shield(A, tex, x=8, y=8, k=1.0, **kw): m = A.poly(*[(x + a * k, y + b * k) for a, b in ((0, -7), (5.8, -5.2), (5.6, 1), (3.4, 4.8), (0, 7.2), (-3.4, 4.8), (-5.6, 1), (-5.8, -5.2))]); A.solid(m, tex, **kw); return m
@icon
def steady_step():  # a boot leaving a streak
    A = Art(1); A.solid(A.poly((5.4, 1.2), (10.4, 1), (10.4, 8.6), (15, 11), (15.2, 14), (5, 14)), 'leather', .15, 1, 1.1, .1); A.paint(A.poly((5, 13), (15.2, 13), (15.2, 15.2), (5, 15.2)), 'wood', .1); A.paint(A.line([(5.2, 3.6), (10.6, 3.4)], 1.6), 'gold', .7)
    for y, x in ((4.6, 1), (8, .4), (11.4, 1.6)): A.paint(A.line([(x, y), (4, y)], 1.2), 'cream', .75)
    return A.done()
@icon
def crest_honor():  # a crowned shield
    A = Art(2); shield(A, 'sky', 8, 9, .92, lo=.1, hi=.9); A.paint(A.poly((3.4, 10), (4, 4.2), (6.4, 6.8), (8, 3), (9.6, 6.8), (12, 4.2), (12.6, 10)), 'gold', .95 - (A.y - 4) * .08); A.paint(A.line([(3.4, 10.6), (12.6, 10.6)], 1.4), 'gold', .5); star(A, 8, 13, 1.6, 'gold', .9); A.aura('gold', 1.2, hi=.75, rough=1); return A.done()
@icon
def riposte():  # a blade springing out from behind a shield
    A = Art(3); A.solid(A.line([(3, 13.6), (14.6, 1.6)], 2.6, 1.4), 'steel', .3, 1.1, .7, .05); shield(A, 'steel', 6, 9.6, .72, lo=.05, hi=.8); A.paint(A.line([(6, 5.6), (6, 13.6)], 1), 'gold', .7); star(A, 12.6, 3.6, 3, 'moon'); A.aura('sky', 1.1, hi=.7, rough=1.1); return A.done()
@icon
def duel_answer():  # crossed rapiers
    A = Art(4)
    for s in (1, -1): f = lambda x: 8 + s * (x - 8); A.solid(A.line([(f(2.4), 13.6), (f(14.4), 1.4)], 1.7, .9), 'steel', .35, 1.15, .6, .05); A.solid(A.line([(f(2.4), 9.6), (f(6.2), 13.6)], 1.6), 'gold', .3, 1, .6); A.paint(A.line([(f(1.2), 14.8), (f(3), 13)], 1.8), 'red', .45)
    star(A, 8, 7.4, 3, 'gold'); A.aura('gold', .9, hi=.6, rough=1); return A.done()
@icon
def soul_sun():  # a black sun with pale tongues
    A = Art(5); d = np.hypot(A.x - 8, A.y - 8); t = np.arctan2(A.y - 8, A.x - 8); A.paint((d < 5 + 3 * np.abs(np.sin(t * 4)) ** 2.4).astype(float), 'nightly', 1.15 - d * .085 + A.noise(16, 3) * .2); A.paint(A.oval(8, 8, 4.4), 'nightly', .02 + A.noise(16, 4) * .1); A.paint(((d > 3.7) & (d < 4.7)).astype(float), 'nightly', .97); return A.done()
@icon
def turtle_shell():
    A = Art(6); A.solid(A.oval(13.4, 11.4, 2.2, 1.8), 'turtle', .3, .9, .7); A.solid(A.poly((.8, 12.6), (2, 7), (5.4, 3), (9.4, 3), (12.4, 7), (13.4, 12.6)), 'turtle', .05, 1.05, 1.6, .1)
    for p in (((7.3, 4.2), (9.8, 6.2), (9, 9), (5.6, 9), (4.8, 6.2)),): A.paint(A.line([*p, p[0]], .8), 'turtle', .05)
    for a, b in (((5.6, 9), (3.4, 12.4)), ((9, 9), (11.2, 12.4)), ((4.8, 6.2), (2, 8)), ((9.8, 6.2), (12.6, 8))): A.paint(A.line([a, b], .8), 'turtle', .05)
    A.paint(A.line([(.6, 12.8), (13.8, 12.8)], 1.6), 'horn', .7); return A.done()
@icon
def stone_breath():  # a stone face breathing out
    A = Art(7); A.solid(A.poly((1, 2), (7, .8), (10, 3.6), (10.4, 7), (8.4, 8.4), (9, 10), (6, 14.8), (1, 14)), 'stone', .05, .95, 1.2, .18); A.paint(A.oval(6.4, 5.4, 1.3, .9), 'acid', .95); A.paint(A.poly((9.2, 9), (6, 9.6), (8, 11.4)), 'stone', .0)
    for y, x, w in ((8.4, 15.4, 1.5), (10.4, 14.4, 2), (12.8, 15.6, 1.5)): A.paint(A.line([(9.6, 10), ((9.6 + x) / 2, y + .6), (x, y)], .7, w), 'rot', .85)
    return A.done()
@icon
def snow_crystals():
    A = Art(8)
    for i in range(3): c, s = 6.8 * math.cos(math.pi * i / 3 + .52), 6.8 * math.sin(math.pi * i / 3 + .52); A.paint(A.line([(8 - c, 8 - s), (8 + c, 8 + s)], 1.6), 'frostw', .85)
    for i in range(6):
        a = math.pi * i / 3 + .52
        for q in (-.7, .7): x, y = 8 + 4 * math.cos(a), 8 + 4 * math.sin(a); A.paint(A.line([(x, y), (x + 2.6 * math.cos(a + q), y + 2.6 * math.sin(a + q))], 1.2), 'frostw', .6)
    A.paint(A.oval(8, 8, 1.8), 'frostw', 1.); A.aura('ice', 1, hi=.45, rough=.8); return A.done()
@icon
def deep_freeze():  # a figure inside a block of ice
    A = Art(9); A.solid(A.poly((2.4, 2.4), (11, .8), (14, 3.6), (14, 13.2), (5.4, 15.2), (2, 12.6)), 'ice', .3, 1.05, 1.1, .2); A.paint(A.oval(8, 5.6, 2, 2.1), 'night', .2); A.paint(A.poly((5, 8.4), (11, 8.2), (10.2, 13.2), (6, 13.6)), 'night', .2); A.paint(A.line([(3.6, 4.4), (6.4, 2.8)], 1), 'cream', 1); A.paint(A.line([(12.4, 6), (12.4, 10)], .8), 'cream', 1); return A.done()
@icon
def aurora():  # curtains of light over dark hills
    A = Art(10); A.field('night', .08 + A.noise(16, 2) * .08)
    for i, (c, x) in enumerate((('sea', 3.4), ('gale', 7.4), ('star', 11.6))): w = 2.7; X = x + 1.1 * np.sin(A.y * .8 + i); m = ((np.abs(A.x - X) < w) & (A.y > 1 + i % 2) & (A.y < 12.4 - i)).astype(float); A.paint(m, c, .15 + (A.y - 1) * .075 + (np.floor(A.x) % 2) * .14)
    A.paint(A.poly((0, 16), (0, 12.6), (3.6, 10.8), (7, 13), (11, 11.6), (16, 13.4), (16, 16)), 'night', .0); star(A, 14, 2.4, 1.4, 'cream'); return A.done()
@icon
def ether_runes():
    A = Art(11); d = np.hypot(A.x - 8, A.y - 8); A.paint(((d > 5.6) & (d < 7.4)).astype(float), 'amethyst', .55 + .3 * np.cos(np.arctan2(A.y - 8, A.x - 8) - 4)); A.paint(A.oval(8, 8, 5.6), 'amethyst', .08)
    for p in (((8, 3.4), (8, 12.6)), ((8, 4), (11.4, 7.4)), ((8, 8.6), (4.6, 5.2)), ((8, 8.6), (11.4, 12)),): A.paint(A.line(p, 1.4), 'amethyst', .95)
    return A.done()
@icon
def end_mark():  # an eye with a slit, ringed with violet fire
    A = Art(12); A.paint(A.poly((.4, 8), (3, 3.6), (4, 5), (6, 1), (8, 3), (10.4, .6), (11.6, 4.6), (13.6, 3.6), (15.6, 8), (13, 12.6), (11.4, 11.4), (9.6, 15.2), (7.6, 13), (5.4, 15), (4.4, 11.6), (2.4, 12.4)), 'void', .55 + A.noise(16, 4) * .4); A.paint(A.oval(8, 8, 5.4, 3.7), 'void', .0); A.paint(A.oval(8, 8, 4.2, 2.9), 'emerald', .75 - np.hypot(A.x - 8, A.y - 8) * .08); A.paint(A.oval(8, 8, .8, 2.7), 'void', .0); A.paint(A.oval(6.6, 6.8, .7), 'cream', 1); return A.done()
@icon
def halo():
    A = Art(13); m = A.oval(8, 6, 7, 3.6) * (1 - A.oval(8, 6, 4.6, 1.7)); A.solid(m, 'holy', .3, 1.1, .8, .06)
    for x, h in ((3, 12), (5.6, 14.6), (8, 15.6), (10.4, 14.6), (13, 12)): A.paint(A.line([(x, 10), (x, h)], 1), 'holy', .8)
    A.aura('gild', .9, hi=.5, rough=.8); return A.done()
@icon
def pearl_bubble():
    A = Art(14); d = np.hypot(A.x - 8, A.y - 8); A.paint(A.oval(8, 8, 7.4), 'pearl', .3 + .09 * d - (A.x + A.y - 16) * .02); A.paint(A.oval(8, 8, 6.2), 'pearl', .16 + (A.y - 2) * .03 + A.noise(16, 3) * .07); A.solid(A.oval(8.4, 9, 3), 'pearl', .4, 1.1, 1); A.paint(A.line([(3.6, 7), (4.6, 4.6), (7, 3.2)], 1.3), 'cream', 1); A.paint(A.oval(12.4, 11.4, .8), 'cream', .9); return A.done()
@icon
def tailwind():
    A = Art(15)
    for y, x1, r, k in ((4.6, 9.8, 2.4, -1), (8.4, 12.4, 2, -1), (12, 8.6, 2, 1)):
        pts = [(.6, y), (x1, y)] + [(x1 + r * math.sin(t), y + k * r * (1 - math.cos(t))) for t in np.linspace(.3, 4.2, 9)]; A.paint(A.line(pts, 1.2, 1.9), 'gale', .55 + A.x * .03)
    A.aura('gale', .8, hi=.3, rough=.5); return A.done()
@icon
def amber_trap():  # a fly in amber
    A = Art(16); A.solid(A.poly((8, .6), (12.6, 4), (14.6, 9.4), (12, 14.4), (5, 15), (1.6, 11), (2.6, 5)), 'amber', .2, 1, 1.6, .12); A.paint(A.oval(8, 9.4, 1.3, 2.6), 'char', .1); A.paint(A.oval(8, 6.2, 1.2), 'char', .1); A.paint(A.oval(5, 10, 2.4, .9, -30), 'cream', .55); A.paint(A.oval(11, 10, 2.4, .9, 30), 'cream', .55)
    for s in (-1, 1): A.paint(A.line([(8, 10), (8 + s * 3, 12.4)], .7), 'char', .1)
    A.paint(A.line([(4, 5.6), (6.8, 2.6)], 1), 'cream', 1); return A.done()
@icon
def scarlet_bloom():
    A = Art(17)
    for n, r, k, v in ((6, 4.6, 3, .5), (6, 2.8, 2.4, .8)):
        for i in range(n): a = math.tau * i / n + (.5 if n == 6 and r < 4 else 0); A.solid(A.oval(8 + r * math.cos(a), 8 + r * math.sin(a), k, k * .72, math.degrees(a)), 'scarlet', v - .45, v + .25, .8, .1, i)
    A.paint(A.oval(8, 8, 1.7), 'holy', .8); A.paint(A.oval(8, 8, .7), 'scarlet', .1); return A.done()
@icon
def rune_break():
    A = Art(18); A.solid(A.oval(8, 8, 7), 'gild', .05, .85, 1.4, .1); A.paint(A.oval(8, 8, 5.2), 'gild', .06)
    for p in (((8, 3.4), (8, 7)), ((5, 5.4), (8, 7.6), (11, 5.4)), ((8, 9.6), (8, 13)), ((5.4, 11), (8, 9.4), (10.8, 11))): A.paint(A.line(p, 1.2), 'gild', .95)
    A.paint(A.line([(1, 6.4), (5, 8.8), (8.4, 7.4), (11, 9.4), (15.4, 8)], 1.6, 1.2), 'red', .0); star(A, 8.4, 8.2, 2.2, 'holy'); return A.done()
@icon
def bone_grip():  # bony fingers closing from below
    A = Art(19)
    for x, y, b in ((2.4, 5, 1.4), (5.6, 2.2, .6), (9.2, 2, -.4), (12.6, 4.4, -1.4)): A.solid(A.line([(8 + (x - 8) * .6, 11), (x, y + 3), (x + b, y)], 2.2, 1.3), 'bone', .2, 1.1, .7, .08, int(x)); A.paint(A.oval(8 + (x - 8) * .85, y + 4.2, .8), 'bone', .1)
    A.solid(A.oval(8, 12.2, 4.4, 3), 'bone', .1, .95, 1); A.solid(A.line([(4.6, 13), (1.4, 10)], 1.8), 'bone', .2, .9, .6); A.aura('dusk', .9, hi=.45, rough=.9); return A.done()
@icon
def leaf_flow():
    A = Art(20)
    for x, y, a, c, k in ((5, 5, -40, 'autumn', 1), (11, 7.4, 25, 'scarlet', .86), (6.4, 12, 200, 'gild', .8)):
        t = math.radians(a); p = lambda u, v: (x + (u * math.cos(t) - v * math.sin(t)) * k, y + (u * math.sin(t) + v * math.cos(t)) * k); A.solid(A.poly(p(-4.6, 0), p(-2, -2.3), p(1.6, -2.2), p(5, 0), p(1.6, 2.2), p(-2, 2.3)), c, .15, .95, .8, .12); A.paint(A.line([p(-4.8, 0), p(4, 0)], .7), c, .05)
    A.aura('autumn', .6, hi=.15, rough=.5); return A.done()
if __name__ == '__main__':
    ims = []
    for n, f in I.items(): im = f(); im.save(os.path.join(OUT, n + '.png')); ims.append(im)
    if len(sys.argv) > 1:
        s = Image.new('RGB', (10 * 136, -(-len(ims) // 10) * 136), (60, 60, 66))
        for i, im in enumerate(ims): b = im.resize((128, 128), 0); s.paste(b, (i % 10 * 136 + 4, i // 10 * 136 + 4), b)
        s.save(sys.argv[1])
    print(len(ims))

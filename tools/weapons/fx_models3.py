"""The 3D models of the third pack's passives: what flies, what rises, what circles its wearer. Same rules as in fx_models.py; a projectile looks to -z."""
import math, sys
from fx_models import *
from fx_models import B, R, E_, P_, C8, SIDES, FLAT
R.update(brim='1c0408 4c0a10 8c1a14 d84818 ff9c30 ffe890', amethyst='200838 4c1078 8c28c0 cc58f0 f0a0ff ffffff', star='30205c 6c48a8 a880e8 dcb4ff ffe4ff ffffff', void='0a0414 1e0c38 401a78 7c38d0 b878ff f0d8ff',
         holy='6c4808 b88420 f0c040 ffe07c fff4c0 ffffff', wing='4a6c94 88b0d4 b8d8f0 dceefc f4fcff ffffff', sea='063038 0c5c64 189890 40d0b8 98f4dc f0fffa', pearl='1c4c94 3c80cc 70b4f0 a8dcff dcf4ff ffffff',
         gale='30585c 5c8c90 90bcbc bce0dc e4fcf8 ffffff', feather='40685c 78a090 a8ccb8 d4ecdc f4fff8 ffffff', cloudy='1c1a28 34303f 504c60 747088 a09cb4 d4d0e4', bolt='c07c10 f0b020 ffdc50 fff0a0 fffcd8 ffffff',
         emerald='04280c 0c5420 148c38 38cc60 90f8a8 f0fff0', amber='4c1c02 8c3c04 cc7010 f8a428 ffd46c fff8cc', soul='042c2c 0c6460 18a89c 44e8d8 a8fff4 ffffff', mono='0c0810 1c1622 302838 483e52 685c74 9c90a8',
         spirit='7c4c10 b88030 e8b858 ffdc90 fff4d0 ffffff', scarlet='34060a 741010 b82c1c ec5c30 ffa468 ffe4bc', autumn='4c1c08 84380c c06818 e8a038 ffcc68 fff0b8', nightly='08061a 181038 342470 5c44b0 9880e8 e0d4ff',
         frostw='3c7cb0 6cb0dc a0d8f4 ccf0ff ecfcff ffffff', turtle='10280c 24481c 407430 68a448 98cc70 d8f0b0', mane='5c0c04 a42008 dc4c10 ff8420 ffbc50 fff0b0')
def grain(k=0, lo=1.6, hi=4.2, edge=.8): return lambda u, v, w, h, f: hi - (hi - lo) * v / max(1, h) + B(u // 2, v // 2, k) * 1.5 + (edge if v == 0 or u == 0 else 0) - (edge if u == w - 1 else 0)
def hot(k=0, base=3.2, core=.3): return lambda u, v, w, h, f: (5.4 if math.hypot((u + .5) / w - .5, (v + .5) / h - .5) < core else base) + B(u // 2, v // 2, k) * 2
def crust(k=0, holes=.12, base=2.2): return lambda u, v, w, h, f: -1 if B(u // 2, v // 2, k) > holes and 0 < u < w - 1 else base + B(u, v // 2, k + 9) * 1.8 + (v == 0)
def frame(step=5, inner=-1, w_=1): return lambda u, v, w, h, f: step if u < w_ or v < w_ or u >= w - w_ or v >= h - w_ else inner
def tail(k=0, top=5): return lambda u, v, w, h, f: -1 if (v if f in SIDES else 0) < 0 or u / max(1, w) > .95 - .5 * abs(B(v // 1, 3, k) * 2) else top - u / max(1, w) * 4.4 + B(u // 2, v, k)
def orb(m, r, tex, k=0, alpha=255, base=3.2, c=C8, turns=(None, 'x', 'z')):
    for i, ax in enumerate(turns):
        q = r if ax is None else r * .9; m.box([c[0] - q, c[1] - q, c[2] - q], [c[0] + q, c[1] + q, c[2] + q], tex, (ax, 45, c) if ax else None, alpha, hot(k + i, base))
def octa(m, r, tex, paint, alpha=255, c=C8, z=None):  # a rounded block out of three boxes
    a, b = r, r * .66; z = z or r
    for f in ((a, b, b), (b, a, b), (b, b, a)): m.box([c[0] - f[0], c[1] - f[1], c[2] - f[2] * z / r], [c[0] + f[0], c[1] + f[1], c[2] + f[2] * z / r], tex, None, alpha, paint)
def rows(m, art, tex, x0, y0, z, thick, s=1.0, alpha=255, steps=None, rot=None, dim=0.0):
    """A picture out of letters built of blocks: rows from the top; a digit is a shade 0..5, a letter another ramp from steps {letter: (ramp, step, how far it stands out)}"""
    for j, row in enumerate(art):
        i = 0
        while i < len(row):
            ch = row[i]; n = i
            while n < len(row) and row[n] == ch: n += 1
            if ch not in ' .':
                t, st, out = (steps or {}).get(ch, (tex, int(ch) if ch.isdigit() else 3, 0)); y = y0 + (len(art) - j) * s
                m.box([x0 + i * s, y - s, z - thick / 2 - out], [x0 + n * s, y, z + thick / 2 + out], t, rot, alpha, lambda u, v, w, h, f, st=st, j=j: st - dim + (.7 if f == 'up' else -.8 if f == 'down' else 0) + B(u, v, j) * .7)
            i = n
    return m
def spike(m, x, z, w, h, tex, rot=None, alpha=255, paint=None, y=8, tip=.5):  # stands on the ground, narrows twice
    p = paint or grain(int(x * 3 + z))
    for a, b, k in ((-3, h * .5, 1), (h * .5, h * .8, .68), (h * .8, h, .36)): m.box([x - w / 2 * k, y + a, z - w / 2 * k], [x + w / 2 * k, y + b, z + w / 2 * k], tex, rot, alpha, p)
def lean(x, z, a=22.5):  # the tilt that points away from the middle, for things standing at x, z
    dx, dz = x - 8, z - 8
    if max(abs(dx), abs(dz)) < 1: return None
    return ('z', -a if dx > 0 else a, (x, 8, z)) if abs(dx) >= abs(dz) else ('x', a if dz > 0 else -a, (x, 8, z))
def around(n, r, a0=0.0): return [(8 + r * math.cos(a0 + math.tau * i / n), 8 + r * math.sin(a0 + math.tau * i / n), a0 + math.tau * i / n) for i in range(n)]
def ground_sign(m, tex, f, half=16, y=8.05, alpha=240): decal(m, half, tex, disc(f), y, alpha)
def step45(a): return (0, -45, 0, 45)[round(a / (math.pi / 4)) % 4], round(a / (math.pi / 4)) % 4 == 0
def hoop(m, r, y, w, h, tex, paint, alpha=255, n=8, out=0.0, turn=None):  # a ring of eight straight pieces lying flat
    L = r * math.tan(math.pi / n) + .25
    for i in range(n):
        a = math.tau * i / n; x, z = 8 + r * math.cos(a), 8 + r * math.sin(a); k = i % 4
        f, t = ([x - w / 2, y, z - L], [x + w / 2, y + h, z + L]) if k in (0, 1, 3) else ([x - L, y, z - w / 2], [x + L, y + h, z + w / 2])
        m.box(f, t, tex, ('y', {1: -45, 3: 45}[k], (x, y, z)) if k in (1, 3) else None, alpha, paint)
F = {}
def fx3(f): F[f.__name__] = f; return f
def E(m, n): return m.save(E_, n)
def Pj(m, n): return m.save(P_, n)
# ================================================================ what flies
@fx3
def brimstone():
    m = Model(); orb(m, 3.6, 'fire', 1); a = Pj(m, 'brimstone_core'); m = Model()
    octa(m, 5.2, 'brim', crust(3, .05, 1.6))
    for s in (-1, 1):  # two horns swept back
        m.box([8 + s * 4 - 1, 10, 6], [8 + s * 4 + 1, 12, 11], 'brim', ('x', 22.5, (8, 10, 8)), 255, grain(4)); m.box([8 + s * 4.6 - .6, 13, 10], [8 + s * 4.6 + .6, 14.4, 15.4], 'brim', ('x', 22.5, (8, 11, 9)), 255, grain(5, 3, 5))
    for i, (x, y) in enumerate(((5, 6), (10.6, 5.4), (8, 9.6))): m.box([x - .8, y - .8, 12], [x + .8, y + .8, 18 + i], 'fire', None, 230, tail(i))
    return a, Pj(m, 'brimstone_crust')
@fx3
def magma():
    m = Model(); octa(m, 5.4, 'rock', crust(7, .14, 2.2)); m.box([3.4, 9, 5], [7, 13.4, 9], 'rock', ('z', 22.5, C8), 255, crust(8, .3, 3)); m.box([9.6, 3, 7], [13.6, 7, 11], 'rock', ('y', 22.5, C8), 255, crust(9, .3, 2.4)); a = Pj(m, 'magma_rock')
    m = Model(); octa(m, 5.0, 'fire', hot(4, 3.6, .2))
    for i, (x, z) in enumerate(((5, 9), (9, 11), (8, 5))): m.box([x - 1, 11, z - 1], [x + 1, 17 + i, z + 1], 'fire', None, 220, lambda u, v, w, h, f: 1.6 + v * .5)
    return a, Pj(m, 'magma_glow')
@fx3
def comet():
    m = Model(); r = ('z', 45, C8); ice = glass(2.2, 4.2); octa(m, 4.2, 'frostw', ice, 250); m.box([5, 5, 2], [11, 11, 14], 'ice', r, 235, ice); m.box([6.2, 6.2, -1], [9.8, 9.8, 2], 'frostw', r, 255, lambda u, v, w, h, f: 5); a = Pj(m, 'comet_core')
    m = Model()
    for i, (x, y, L) in enumerate(((8, 11.4, 14), (4.6, 6, 11), (11.4, 6, 12), (8, 8, 18))): m.box([x - .9, y - .9, 10], [x + .9, y + .9, 10 + L], 'frostw', None, 200, lambda u, v, w, h, f, i=i: 5 - (u if f in ('east', 'west') else v) * .28 + B(u, v, i))
    m.box([3, 7.9, 3], [13, 8, 20], 'ice', None, 150, lambda u, v, w, h, f: -1 if abs(u - w / 2) > (1 - v / h) * w / 2 + B(v, 2) else 4.4 - v * .2, FLAT); return a, Pj(m, 'comet_tail')
RUNES = (['..5..', '.5.5.', '5.5.5', '..5..', '5.5.5', '.5.5.', '..5..'], ['55555', '5...5', '.555.', '..5..', '.555.', '5...5', '55555'], ['5...5', '55.55', '5.5.5', '..5..', '5.5.5', '55.55', '5...5'])
@fx3
def ether():
    m = Model(); rows(m, RUNES[0], 'amethyst', 4.5, 3.7, 8, 1.8, 1.4, dim=.9); m.box([6.2, 5.8, 7.4], [9.8, 10.4, 8.6], 'star', ('z', 45, C8), 200, hot(2)); a = Pj(m, 'ether_rune')
    m = Model(); q = arc(0, math.tau * .999, .95, .14)
    wall(m, [0, 0, 8], [16, 16, 8.05], 'amethyst', disc(lambda d, t, x, y: 4 if .86 < d < .98 else 3 if .72 < d < .8 and math.sin(t * 8) > -.2 else 4 if .8 <= d <= .86 and math.sin(t * 8) > .8 else -1), 0, 235)
    m.box([8, 0, 0], [8.05, 16, 16], 'amethyst', None, 170, disc(lambda d, t, x, y: 4.4 if .7 < d < .78 else -1), ('east', 'west')); return a, Pj(m, 'ether_ring')
@fx3
def woven():
    m = Model(); orb(m, 2.2, 'star', 3)
    for ax in range(3):
        f, t = [7.2] * 3, [8.8] * 3; f[ax], t[ax] = 1.4, 14.6; m.box(f, t, 'star', None, 255, hot(ax, 4, .4))
    for ax in 'xyz': m.box([7.4, 3.4, 7.4] if ax != 'y' else [3.4, 7.4, 7.4], [8.6, 12.6, 8.6] if ax != 'y' else [12.6, 8.6, 8.6], 'amethyst', (ax, 45, C8), 255, hot(5, 3.6, .3))
    a = Pj(m, 'woven_star'); m = Model(); thread = disc(lambda d, t, x, y: 5 if .88 < d < .98 and math.sin(t * 5) > -.75 else 3.6 if .6 < d < .66 and math.sin(t * 5 + 1) > -.3 else 4.6 if abs(math.sin(t * 2.5)) > .985 and .3 < d < .95 else -1)
    m.box([0, 8, 0], [16, 8.05, 16], 'star', ('x', 22.5, C8), 210, thread, FLAT); wall(m, [0, 0, 8], [16, 16, 8.05], 'amethyst', thread, 45, 190); return a, Pj(m, 'star_halo')
@fx3
def moon_blade():
    m = Model()
    for i in range(-6, 7):  # a crescent lying in the direction of flight
        k = abs(i) / 6.5; z = 2.6 + k * k * 9; d = 5.2 * (1 - k ** 2) ** .6 + .8; m.box([8 + i - .5, 7.3 + k * .3, z], [8 + i + .5, 8.7 - k * .3, z + d], 'moon', None, 250, lambda u, v, w, h, f: 5 if f == 'north' or v == 0 else 4.4 - v * .75 + B(u + v, i))
    m.box([7.2, 7.2, 4], [8.8, 8.8, 9], 'astral', ('z', 45, C8), 255, hot(2, 3.6)); return Pj(m, 'moon_blade')
@fx3
def lion():
    m = Model(); face = ['..3333..', '.344443.', '34044043', '34455443', '.344443.', '.225522.', '..2002..', '...22...']
    rows(m, face, 'spirit', 2, 2, 7, 5, 1.5, steps={'0': ('brim', 0, .1), '5': ('spirit', 5, 1.0), '2': ('spirit', 3, .8)}); a = Pj(m, 'lion_head'); m = Model()
    for i, (x, y, t) in enumerate((8 + 6.6 * math.cos(q), 8 + 6.6 * math.sin(q), q) for q in (math.tau * i / 12 for i in range(12))):
        m.box([x - 1.5, y - 1.5, 6 + i % 3], [x + 1.5, y + 1.5, 15 + i % 4 * 1.6], 'mane', ('z', 45 if i % 3 else 22.5, (x, y, 8)), 245, lambda u, v, w, h, f, i=i: 5 - (u if f in ('east', 'west') else v) * .42 + B(u // 2, v, i) * 1.2)
    return a, Pj(m, 'lion_mane')
@fx3
def mirror_shard():
    m = Model(); r = ('z', 45, C8); m.box([5.6, 7.2, 1], [10.4, 8.8, 13], 'steel', r, 255, lambda u, v, w, h, f: 5 if (u + v) % 7 in (0, 1) or u == 0 else 3.8 + B(u // 3, v // 3)); m.box([6.6, 7.4, -3], [9.4, 8.6, 1], 'steel', r, 255, lambda u, v, w, h, f: 5)
    m.box([5, 6.8, 12], [11, 9.2, 14], 'gold', r, 255, grain(1)); m.box([7.2, 5.6, 4], [8.8, 10.4, 12], 'frostw', r, 190, hot(3, 4)); return Pj(m, 'mirror_shard')
@fx3
def spear_of_light():
    m = Model(); m.box([7.3, 7.3, 2], [8.7, 8.7, 22], 'holy', None, 255, lambda u, v, w, h, f: 4.4 - (u + v) % 5 * .3); r = ('z', 45, C8)
    m.box([6, 6, -2], [10, 10, 3], 'wing', r, 255, lambda u, v, w, h, f: 5 if u in (0, w - 1) else 4); m.box([7, 7, -6], [9, 9, -2], 'wing', r, 255, lambda u, v, w, h, f: 5)
    for s in (-1, 1):
        for i, (L, y) in enumerate(((9, 9.4), (7, 8), (5, 6.8))): m.box(sorted_box(8 + s * 1, y - .5, 6 + i * 2.4, 8 + s * L, y + .4, 8.6 + i * 2.4)[0], sorted_box(8 + s * 1, y - .5, 6 + i * 2.4, 8 + s * L, y + .4, 8.6 + i * 2.4)[1], 'wing', ('y', -22.5 * s, (8, 8, 7)), 245, lambda u, v, w, h, f: 5 - v * .5 + B(u // 2, v))
    return Pj(m, 'valkyrie_spear')
def sorted_box(x0, y0, z0, x1, y1, z1): return [min(x0, x1), min(y0, y1), min(z0, z1)], [max(x0, x1), max(y0, y1), max(z0, z1)]
@fx3
def water():
    m = Model(); octa(m, 4.0, 'sea', lambda u, v, w, h, f: 5 if B(u // 2, v // 2, 4) > .36 else 3.2 + B(u // 2, v, 2) * 1.6); a = Pj(m, 'water_core'); m = Model()
    octa(m, 5.6, 'sea', lambda u, v, w, h, f: 5 if (u in (0, w - 1)) != (v in (0, h - 1)) or (u, v) in ((2, 2), (3, 2), (2, 3)) else 3.4, 105)
    for i, (x, y, L) in enumerate(((8, 9.6, 7), (5.6, 6.4, 5), (10.6, 7, 6))): m.box([x - 1, y - 1, 13], [x + 1, y + 1, 13 + L], 'sea', None, 190, tail(i))
    return a, Pj(m, 'water_shell')
@fx3
def sea_wave():
    m = Model()
    for i in range(-7, 8):  # a breaking crest: high in the middle, foam on top, curling forward
        k = abs(i) / 7.5; h = 9.5 * (1 - k * k) + 1 + B(i, 1) * 1.2; z = 6 + k * k * 6; x = 8 + i * 1.6
        body = lambda u, v, w, h_, f, i=i: 5 if v < 2 and B(u + i, v) > -.3 else 3.8 - v / max(1, h_) * 2.6 + B(i, v // 2, 5) * 1.3
        m.box([x - .8, 5, z], [x + .8, 5 + h, z + 2.6], 'sea', None, 215, body); m.box([x - .8, 4 + h, z - 1.8], [x + .8, 5.4 + h, z + 1], 'pearl', None, 245, lambda u, v, w, h_, f, i=i: 5 if B(u + i, v, 7) > -.2 else 3.8)
        m.box([x - .8, 5, z + 2.6], [x + .8, 5 + h * .45, z + 6], 'sea', None, 165, lambda u, v, w, h_, f, i=i: 3 - v * .25 + B(i, v))
    return Pj(m, 'sea_wave')
def plume(m, x, y, z, L, tex, rot=None, w=2.6, alpha=250):  # a feather along z, its tip at z
    vane = lambda u, v, w_, h, f: (lambda a, b: -1 if a > .5 * min(1, (b + .06) * 3.4) * min(1, (1.02 - b) * 5) or B(int(b * L), 3) > .42 and a > .3 else 5 if a < .1 else 4.6 - b * 1.8 - (int(b * L * 1.3 + a * 5) % 2) * .8)(abs((u + .5) / w_ - .5), (v + .5) / h)
    m.box([x - w, y, z], [x + w, y + .05, z + L], tex, rot, alpha, vane, FLAT); m.box([x - .25, y - .2, z + 1], [x + .25, y + .3, z + L * 1.15], tex, rot, 255, lambda u, v, w_, h, f: 5)
@fx3
def zephyr_feather():
    m = Model(); plume(m, 8, 8, -1, 17, 'feather', None, 3.4); plume(m, 8, 8, 0, 15, 'feather', ('z', 45, C8), 2.4, 220); m.box([7, 7.2, 13], [9, 8.8, 15], 'gale', None, 255, hot(1)); return Pj(m, 'zephyr_feather')
def gem(tex, name):
    m = Model(); r = ('z', 45, C8); g = lambda u, v, w, h, f: 5 if u in (0, w - 1) or (u + v) % 6 == 0 else 2.6 + B(u // 2, v // 2, 1) * 1.8
    m.box([5.6, 5.6, 4], [10.4, 10.4, 11], tex, r, 250, g); m.box([6.6, 6.6, .6], [9.4, 9.4, 4], tex, r, 255, g); m.box([7.3, 7.3, -2], [8.7, 8.7, .6], tex, r, 255, lambda u, v, w, h, f: 5); m.box([6.8, 6.8, 11], [9.2, 9.2, 14.5], tex, r, 235, g); return Pj(m, name)
@fx3
def emerald_shard(): return gem('emerald', 'emerald_shard')
def skull(bone, eye, flame_, a, b):
    m = Model(); art = ['..444444..', '.44444444.', '4445444444', '4400440044', '4400440044', '4444004444', '.34400443.', '..333333..', '..303303..', '..202202..']
    rows(m, art, bone, 1.5, 1.8, 8, 7.6, 1.3, steps={'0': (eye, 5, -.6)}); m.box([3.6, 5, 4.8], [12.4, 11, 11.4], eye, None, 255, hot(4, 3)); one = Pj(m, a); m = Model()
    for i, (x, y, q) in enumerate((8 + 5.4 * math.cos(q), 9 + 5.4 * math.sin(q), q) for q in (math.tau * i / 8 for i in range(8))): m.box([x - 1.3, y - 1.3, 7], [x + 1.3, y + 1.3, 15 + i % 3 * 2.4], flame_, ('z', 45, (x, y, 8)) if i % 2 else None, 215, lambda u, v, w, h, f, i=i: 4.8 - (u if f in ('east', 'west') else v) * .42 + B(u // 2, v, i) * 1.6)
    return one, Pj(m, b)
@fx3
def skulls(): return *skull('bone', 'soul', 'soul', 'soul_skull', 'soul_flame'), *skull('bone', 'fire', 'fire', 'burning_skull', 'skull_flame')
@fx3
def spirit_horn():
    m = Model(); ribs = lambda k: (lambda u, v, w, h, f: (3.6 if (v if f in FLAT else u if f in ('east', 'west') else 0) % 3 else 1.8) - k * .2 + (u == 0) * .4)
    for i, (r, z0, z1, y) in enumerate(((2.8, 9, 14, 6.4), (2.2, 5, 9.4, 7), (1.6, 1, 5.4, 7.8), (.9, -3, 1.4, 8.8))): m.box([8 - r, y - r, z0], [8 + r, y + r, z1], 'spirit', ('z', 45, (8, y, 8)), 255, ribs(i))
    a = Pj(m, 'spirit_horn'); m = Model(); m.box([1, 1, 9], [15, 15, 9.05], 'spirit', None, 220, disc(lambda d, t, x, y: 5 if .82 < d < .95 and math.sin(t * 3) > -.4 else 3.4 if .62 < d < .7 and math.sin(t * 3 + 2) > 0 else -1), ('north', 'south'))
    m.box([3, 3, 13], [13, 13, 13.05], 'spirit', None, 170, disc(lambda d, t, x, y: 4 if .75 < d < .95 and math.sin(t * 3 + 1) > -.2 else -1), ('north', 'south')); return a, Pj(m, 'spirit_antler')
# ================================================================ what rises from the ground
@fx3
def splinters():
    m = Model()
    for i, (x, y, z, ax, a) in enumerate(((8, 8, 8, 'z', 22.5), (4, 10, 6, 'z', -45), (12, 11, 9, 'x', 45), (6, 4, 11, 'x', -22.5), (12, 5, 5, 'z', 45), (3, 6, 10, 'x', 22.5), (9, 13, 5, 'z', -22.5))): m.box([x - .5, y - 3 - i % 3, z - .4], [x + .5, y + 3, z + .4], 'wood', (ax, a, (x, y, z)), 255, lambda u, v, w, h, f, i=i: 5 if v == 0 else 2.6 + (u + i) % 2 * 1.2 + B(u, v // 2, i))
    return E(m, 'splinters')
@fx3
def riposte_cut():
    m = Model(); cut = lambda u, v, w, h, f: (lambda x, y: (lambda e: -1 if e > 1 else 5.4 - e * 3.4)(abs(x - .5 - .22 * (1 - (2 * y - 1) ** 2) + .1) / max(.001, .13 * (1 - (2 * y - 1) ** 2) ** .8)))((u + .5) / w, (v + .5) / h)
    m.box([-6, -6, 8], [22, 22, 8.05], 'steel', ('z', 45, C8), 245, cut, ('north', 'south')); m.box([8, -4, -4], [8.05, 20, 20], 'moon', ('x', 22.5, C8), 215, cut, ('east', 'west'))
    for x, y in ((3, 13), (13, 4), (12, 12)): spark(m, x, y, 8, 2, 'steel')
    return E(m, 'riposte_cut')
@fx3
def venom_coil():
    m = Model(); sc = lambda k: (lambda u, v, w, h, f: 3.8 if (u + v * 2 + k) % 5 == 0 else 2.2 + B(u // 2, v, k) * 1.4 + (f == 'up') * .8)
    for j, (r, y) in enumerate(((6.8, 8), (6.2, 12.4), (5.4, 16.8))): hoop(m, r, y, 2.6 - j * .3, 2.4, 'venom', sc(j), 240)
    m.box([6, 19, -1], [10, 22, 5], 'venom', ('x', -22.5, (8, 20, 4)), 255, sc(5)); m.box([6.4, 17.6, .4], [9.6, 18.8, 4.6], 'venom', ('x', 22.5, (8, 19, 4)), 255, sc(6))
    for x in (6.5, 9.5): m.box([x - .4, 17.6, -.8], [x + .4, 19.8, .1], 'cream', ('x', -22.5, (8, 20, 4)), 255, lambda *a: 5); m.box([x - .6, 21, 1.4], [x + .6, 22.4, 2.8], 'acid', ('x', -22.5, (8, 20, 4)), 255, lambda *a: 5)
    return E(m, 'venom_coil')
@fx3
def iron_briar():
    m = Model()
    for i, (x, z, a) in enumerate(around(9, 8.4, .2)):
        h = (13, 9, 15, 10, 12, 16, 9, 14, 11)[i]; spike(m, x, z, 2.2, h, 'steel', lean(x, z), paint=grain(i, 1, 4.6))
        o = lean(x, z)
        for y, s in ((h * .35, 1), (h * .55, -1)): m.box([x - 2.2 if s < 0 else x, 8 + y, z - .4], [x if s < 0 else x + 2.2, 8.9 + y, z + .4], 'steel', o, 255, lambda *a: 4.4)
    hoop(m, 8.4, 8, 1.2, 1.6, 'steel', grain(4, 1, 3.4)); return E(m, 'iron_briar')
@fx3
def horn_toss():
    m = Model(); rib = lambda k: (lambda u, v, w, h, f: (4.4 if v % 4 else 2.0) + B(u, v // 4, k) + (u == 0) * .6)
    for s in (-1, 1):
        for i, (dx, y0, y1, r, a) in enumerate(((5, 5, 13, 2.2, 22.5), (7.2, 11, 18, 1.7, 0), (6.6, 17, 23, 1.2, -22.5), (4.4, 21.6, 26, .7, -45))): x = 8 + s * dx; m.box([x - r, y0, 8 - r], [x + r, y1, 8 + r], 'horn', ('z', -a * s, (x, y0, 8)) if a else None, 255, rib(i))
    return E(m, 'horn_toss')
@fx3
def soul_sun():
    m = Model(); orb(m, 3.6, 'nightly', 2, base=.6)
    wall(m, [-6, -6, 8], [22, 22, 8.05], 'nightly', disc(lambda d, t, x, y: 5 if .4 < d < .5 else 3.6 if .5 <= d < .62 else 4.4 if d < .62 + .34 * abs(math.sin(t * 5)) ** 3 and d > .5 else -1), 0, 235); wall(m, [-6, -6, 8], [22, 22, 8.05], 'nightly', disc(lambda d, t, x, y: 4 if .4 < d < .48 else 3 if d < .5 + .3 * abs(math.sin(t * 5)) ** 3 and d > .48 else -1), 45, 180)
    m.box([-6, 8, -6], [22, 8.05, 22], 'soul', None, 200, disc(lambda d, t, x, y: 4.6 if .84 < d < .92 and math.sin(t * 6) > -.6 else -1), FLAT); return E(m, 'soul_sun')
@fx3
def night_maw():
    m = Model(); ground_sign(m, 'nightly', lambda d, t, x, y: -1 if d > .92 + .06 * math.sin(t * 9) else 4.8 if d > .8 + .06 * math.sin(t * 9) else (2.6 if math.sin(t * 3 + d * 11) > .35 else .4) + B(int(x * 9), int(y * 9)))
    for i, (x, z, a) in enumerate(around(10, 10.6)): spike(m, x, z, 2, 4.6 + i % 2 * 2.6, 'cream', lean(x, z, -22.5), paint=grain(i, 2.4, 5))
    m.box([6.6, 8.6, 6.6], [9.4, 11.4, 9.4], 'nightly', ('y', 45, C8), 255, hot(1, 4)); return E(m, 'night_maw')
@fx3
def spiral_horn():
    m = Model(); n = 26
    for i in range(n):  # a helix that widens upwards
        a = i * math.tau / 9; r = 2.4 + i * .36; y = 8 + i * .62; x, z = 8 + r * math.cos(a), 8 + r * math.sin(a); k = 1.0 + i * .04; m.box([x - k, y, z - k], [x + k, y + 1.7, z + k], 'horn', ('y', 45 if i % 2 else 22.5, (x, y, z)), 235, lambda u, v, w, h, f, i=i: 5 if v == 0 else 3.6 - v * .8 + i % 3 * .4)
    ground_sign(m, 'horn', lambda d, t, x, y: 4.6 if abs(((t / math.tau + d * 2) % .5) - .25) < .05 and .15 < d < .95 else -1, 14, alpha=190); return E(m, 'spiral_horn')
def sunny(name, tex, eye):
    m = Model(); m.box([4, 4, 7.2], [12, 12, 8.8], tex, None, 255, hot(2, 3.4, .2)); m.box([4, 4, 7.2], [12, 12, 8.8], tex, ('z', 45, C8), 255, hot(3, 3.4, .2)); m.box([5.6, 5.6, 6.6], [10.4, 10.4, 9.4], eye, None, 255, hot(1, 4))
    for i in range(8):
        a = math.tau * i / 8; L = 5.4 if i % 2 else 7.6; r = ('z', 45, C8) if i % 2 else None; q = (i // 2) * math.pi / 2; dx, dy = round(math.cos(q)), round(math.sin(q)); f, t = [8 + dx * 6.2 - 1.2, 8 + dy * 6.2 - 1.2, 7.4], [8 + dx * 6.2 + 1.2, 8 + dy * 6.2 + 1.2, 8.6]
        for k, (p, w) in enumerate(((6.6, 1.5), (8.8, .9), (10.4, .45))): m.box([8 + dx * p - (w if not dx else 1.4), 8 + dy * p - (w if not dy else 1.4), 7.5], [8 + dx * p + (w if not dx else 1.4), 8 + dy * p + (w if not dy else 1.4), 8.5], tex, r, 255, lambda u, v, w_, h, f, k=k: 2.6 + k * .8)
    return E(m, name)
@fx3
def sun_crest(): return sunny('sun_crest', 'gild', 'holy')
@fx3
def amethyst():
    m = Model(); ground_sign(m, 'amethyst', lambda d, t, x, y: 5 if .9 < d < .98 or .64 < d < .69 else 4 if .69 < d < .9 and abs(math.sin(t * 6)) > .6 and B(int((t + 4) * 8), int(d * 13)) > -.1 else 5 if d < .64 and min(abs((x * math.cos(q) + y * math.sin(q)) - .32) for q in (math.tau * i / 6 for i in range(6))) < .035 else 1.4 if d < .64 and B(int(x * 9), int(y * 9)) > .2 else -1); a = E(m, 'amethyst_sigil')
    m = Model(); g = lambda k: glass(1.6, 4.0)
    for i, (x, z, w, h) in enumerate(((8, 8, 5, 17), (4, 7, 3.4, 11), (12, 9, 3.6, 12), (8.6, 3.6, 3, 9), (7, 12.6, 3.2, 10), (3, 11.6, 2.4, 7), (13, 4.4, 2.4, 7))): spike(m, x, z, w, h, 'amethyst', lean(x, z), 240, g(i))
    return a, E(m, 'amethyst_cluster')
@fx3
def aurora_veil():
    m = Model(); veil = lambda c, k: (lambda u, v, w, h, f: (lambda y, t: -1 if y < .12 * t + .12 * math.sin(u * .5 + k) or y > .8 + .18 * math.sin(u * .9 + k) else 5.2 - y * 4.4 + (u % 3 == 0) * .8)(v / h, 1))
    for i, (x, z, a) in enumerate(around(8, 13.0)):
        L = 5.6; k = i % 4; tex = ('gale', 'sea', 'star', 'sea')[i % 4]
        f, t, on = ([x, 8, z - L], [x + .05, 28 + i % 3, z + L], ('east', 'west')) if k in (0, 1, 3) else ([x - L, 8, z], [x + L, 28 + i % 3, z + .05], ('north', 'south')); m.box(f, t, tex, ('y', {1: -45, 3: 45}[k], (x, 8, z)) if k in (1, 3) else None, 165, veil(tex, i), on)
    return E(m, 'aurora_veil')
@fx3
def end_eclipse():
    m = Model(); orb(m, 3, 'void', 1, base=.4); wall(m, [-4, -4, 8], [20, 20, 8.05], 'void', disc(lambda d, t, x, y: 5 if .38 < d < .47 else 4 if .47 <= d < .47 + .4 * max(0, math.sin(t * 2 + 1)) ** 2 else -1), 0, 235); wall(m, [-4, -4, 8], [20, 20, 8.05], 'void', disc(lambda d, t, x, y: 5 if .38 < d < .46 else 3 if .46 <= d < .46 + .3 * max(0, math.sin(t * 2)) ** 2 else -1), 45, 200)
    for i, (x, z, a) in enumerate(around(4, 9.5, .4)): m.box([x - .9, 6.6 + i, z - .9], [x + .9, 9 + i, z + .9], 'void', ('y', 45, (x, 8, z)), 255, grain(i, 2, 5))
    return E(m, 'end_eclipse')
def pillar(m, x, z, w, h, stone, vein, rot=None, k=0):
    glow = lambda u, v, w_, h_, f: vein if (u == w_ // 2 and v % 9 not in (0, 1)) or (v % 9 == 4 and abs(u - w_ // 2) < 2) else (3.8 if v == 0 or u == 0 else 1.0 if u == w_ - 1 else 2.4 + B(u // 2, v // 2, k) * 1.6)
    m.box([x - w / 2, 4, z - w / 2], [x + w / 2, 8 + h, z + w / 2], stone, rot, 255, glow); m.box([x - w * .32, 8 + h, z - w * .32], [x + w * .32, 8 + h + w * .4, z + w * .32], stone, rot, 255, grain(k, 2, 4.4)); m.box([x - w * .66, 7, z - w * .66], [x + w * .66, 9.2, z + w * .66], stone, rot, 255, grain(k + 3, 1, 3.6))
@fx3
def void_obelisk():
    m = Model(); pillar(m, 8, 8, 5.4, 19, 'mono', 'void'); m.box([6.4, 28.6, 6.4], [9.6, 31.8, 9.6], 'void', ('y', 45, C8), 250, hot(2, 4))
    for i, (x, z, a) in enumerate(around(4, 6.4, .8)): m.box([x - .9, 15 + i * 2.2, z - .9], [x + .9, 18.4 + i * 2.2, z + .9], 'void', ('y', 45, (x, 8, z)), 245, grain(i, 3, 5))
    ground_sign(m, 'void', lambda d, t, x, y: 5 if .88 < d < .97 else 3.4 if .5 < d < .56 or .56 < d < .88 and abs(math.sin(t * 4)) > .97 else -1, 14, alpha=220); return E(m, 'void_obelisk')
@fx3
def dawn_censer():
    m = Model(); gold = grain(2, 1.8, 4.6)
    m.box([4.6, 5, 4.6], [11.4, 11, 11.4], 'gild', None, 255, lambda u, v, w, h, f: 'holy' if f in SIDES and 1 < u < w - 2 and 1 < v < h - 1 and u % 2 else gold(u, v, w, h, f)); m.box([5.6, 3.4, 5.6], [10.4, 5, 10.4], 'gild', None, 255, gold); m.box([5.4, 11, 5.4], [10.6, 13, 10.6], 'gild', None, 255, gold); m.box([6.8, 13, 6.8], [9.2, 15.4, 9.2], 'gild', None, 255, gold); m.box([5.4, 5.8, 5.4], [10.6, 10.4, 10.6], 'holy', None, 255, hot(1, 4))
    for x, z in ((5, 5), (11, 5), (5, 11), (11, 11)): m.box([x - .3, 11, z - .3], [x + .3, 20, z + .3], 'gild', None, 255, lambda u, v, w, h, f: 4.6 if v % 2 else 2)
    m.box([4.4, 19.4, 4.4], [11.6, 20.4, 11.6], 'gild', None, 255, frame(4)); return E(m, 'dawn_censer')
@fx3
def life_ankh():
    m = Model(); art = ['..444..', '.45554.', '45...54', '45...54', '.45.54.', '..454..', '4555554', '4555554', '..454..', '..454..', '..454..', '..454..', '..444..']; rows(m, art, 'gild', 1, -1, 8, 2.4, 2.0, dim=1.3)
    for s in (-1, 1):
        for i, (L, y) in enumerate(((9, 15), (7.6, 12.6), (6, 10.4))): a, b = sorted_box(8 + s * 5.4, y, 7.4, 8 + s * (5.4 + L), y + 2, 8.6); m.box(a, b, 'wing', ('z', 22.5 * s, (8 + s * 5.4, y, 8)), 250, lambda u, v, w, h, f: 5 - v * .7 + B(u // 2, v))
    return E(m, 'life_ankh')
@fx3
def sea_geyser():
    m = Model(); jet = lambda k: (lambda u, v, w, h, f: 5 if v < 2 and B(u, v, k) > -.2 or B(u, v // 3, k) > .3 else 4 - v / h * 2.4 + B(u, v // 3, k + 3))
    m.box([5.6, 4, 5.6], [10.4, 26, 10.4], 'sea', None, 215, jet(1)); m.box([5.8, 4, 5.8], [10.2, 21, 10.2], 'sea', ('y', 45, C8), 200, jet(2)); m.box([6.8, 24, 6.8], [9.2, 31, 9.2], 'pearl', None, 235, jet(3))
    for i, (x, z, a) in enumerate(around(7, 5.4)): m.box([x - 1, 4, z - 1], [x + 1, 14 + i % 3 * 3, z + 1], 'sea', lean(x, z), 205, jet(i)); m.box([x - .6, 18 + i % 3 * 2, z - .6], [x + .6, 19.4 + i % 3 * 2, z + .6], 'pearl', None, 245, lambda *q: 5)
    ground_sign(m, 'sea', lambda d, t, x, y: -1 if d > .9 + .07 * math.sin(t * 8) else 5 if d > .78 + .07 * math.sin(t * 8) else 3 + B(int(x * 8), int(y * 8)) * 2, 12, alpha=205); return E(m, 'sea_geyser')
@fx3
def cyclone():
    m = Model()
    for i in range(7):
        r = 3 + i * 1.75; y = 8 + i * 3; m.box([8 - r, y, 8 - r], [8 + r, y + .05, 8 + r], 'gale', ('y', (0, 45, 22.5, -22.5)[i % 4], (8, y, 8)), 215, disc(both(arc(i, i + 2.6, .98, .3), arc(i + math.pi, i + math.pi + 2.2, .98, .3), arc(i + 1.4, i + 3.2, .62, .16, 3.6))), FLAT)
        hoop(m, r * .9, y, .5, 1.5, 'gale', lambda u, v, w, h, f, i=i: -1 if B(u // 3, i, f == 'east') > .1 else 4.8 - v, 170)
    return E(m, 'cyclone')
@fx3
def thunder():
    m = Model(); puff = lambda k: (lambda u, v, w, h, f: (4.4 if f == 'up' else 3.6 - v / max(1, h) * 2.6) + B(u // 2, v // 2, k) * 1.4)
    for i, (x, y, z, r, q) in enumerate(((8, 8, 8, 5, 3.4), (3, 7.4, 7, 3.8, 2.6), (13, 7.6, 9, 4, 2.8), (6.4, 10.6, 9.6, 3.6, 2.6), (10.4, 10.4, 6, 3.2, 2.4), (8, 7, 3.4, 3.2, 2.2), (7.4, 7, 13, 3.4, 2.2))): m.box([x - r, y - q, z - r], [x + r, y + q, z + r], 'cloudy', None, 250, puff(i))
    m.box([5.4, 4, 5.4], [10.6, 4.8, 10.6], 'bolt', None, 235, hot(1, 3)); a = E(m, 'thundercloud'); m = Model(); bolt(m, 'bolt', 8, 8, 3, 1.1, 255, 28); return a, E(m, 'sky_bolt')
@fx3
def emerald_geode():
    m = Model(); hoop(m, 5.4, 6, 3.4, 4.4, 'rock', grain(1, 1.4, 4)); g = glass(1.6, 4.2)
    for i, (x, z, w, h) in enumerate(((8, 8, 4, 14), (5.4, 7, 2.6, 9), (10.6, 9, 2.8, 10), (8.4, 5, 2.4, 8), (7.4, 11, 2.4, 9))): spike(m, x, z, w, h, 'emerald', lean(x, z), 245, glass(1.4, 3.6, 4))
    return E(m, 'emerald_geode')
@fx3
def blood_moon():
    m = Model(); face = lambda u, v, w, h, f: 1.4 if B(u // 2, v // 2, 6) > .3 else 3.8 + B(u, v, 2) - (u / w) * 1.2; octa(m, 5.6, 'blood', face)
    wall(m, [-5, -5, 8], [21, 21, 8.05], 'red', disc(lambda d, t, x, y: 5 if .5 < d < .56 else 3 if .56 <= d < .7 and math.sin(t * 7) > -.3 else 2 if .7 <= d < .88 and math.sin(t * 7) > .5 else -1), 0, 190)
    for i, (x, z, a) in enumerate(around(5, 4)): m.box([x - .5, -2 - i % 3 * 2, z - .5], [x + .5, 3.4, z + .5], 'blood', None, 230, lambda u, v, w, h, f: 1.6 + v * .5)
    return E(m, 'blood_moon')
@fx3
def monoliths():
    m = Model(); pillar(m, 8, 8, 5.4, 16, 'mono', 'red', None, 1); pillar(m, 1.6, 10, 4, 10, 'mono', 'red', ('z', 22.5, (1.6, 8, 10)), 2); pillar(m, 14.2, 6.6, 4.2, 12, 'mono', 'red', ('z', -22.5, (14.2, 8, 6.6)), 3)
    for x, z in ((4, 2), (12.6, 13.4), (6, 14)): m.box([x - 1.2, 7, z - 1.2], [x + 1.2, 10, z + 1.2], 'mono', ('y', 22.5, (x, 8, z)), 255, grain(int(x)))
    return E(m, 'monoliths')
@fx3
def steel_spikes():
    m = Model()
    for i, (x, z, w, h) in enumerate(((8, 8, 4, 15), (4.4, 6, 2.8, 10), (11.8, 9.6, 3, 11), (9, 3.6, 2.4, 8), (6.4, 12.6, 2.6, 9))): spike(m, x, z, w, h, 'dark', lean(x, z), paint=lambda u, v, w_, h_, f, i=i: 5 if u == 0 else 2.2 + B(u // 2, v // 3, i) * 1.6 + (v < 2))
    for x, z in ((2, 10), (13.4, 4), (11, 14)): m.box([x - 1.4, 7, z - 1.4], [x + 1.4, 9.2, z + 1.4], 'rock', ('y', 45, (x, 8, z)), 255, grain(int(z)))
    return E(m, 'steel_spikes')
@fx3
def scarlet_bloom():
    m = Model(); petal = lambda k: (lambda u, v, w, h, f: 4 if v == 0 else 3.4 if u in (0, w - 1) else 2.8 - v * .2 + ((u - w // 2) == 0) * -1.2 + B(u, v // 2, k))
    for ring_, (n, r, L, a, y) in enumerate(((8, 5.2, 7, 45, 9), (8, 3.4, 6, 22.5, 11), (4, 1.8, 5, 0, 12))):
        for i, (x, z, q) in enumerate(around(n, r, ring_ * .4)):
            o = lean(x, z, -a) if a else None; m.box([x - 1.6 + ring_ * .2, y, z - .5] if o and o[0] == 'x' or not o else [x - .5, y, z - 1.6 + ring_ * .2], [x + 1.6 - ring_ * .2, y + L, z + .5] if o and o[0] == 'x' or not o else [x + .5, y + L, z + 1.6 - ring_ * .2], 'scarlet', (o[0], -o[1], (x, y, z)) if o else None, 250, petal(i))
    m.box([6.8, 10, 6.8], [9.2, 15.4, 9.2], 'holy', ('y', 45, C8), 255, hot(2, 3.6)); m.box([7, 4, 7], [9, 10, 9], 'thorn', None, 255, grain(1))
    ground_sign(m, 'scarlet', lambda d, t, x, y: -1 if d > .55 + .4 * abs(math.cos(t * 3)) ** .7 else 1.2 + 3 * d + B(int(x * 9), int(y * 9)), 13, alpha=225); return E(m, 'scarlet_bloom')
@fx3
def fire_sigil():
    m = Model(); ground_sign(m, 'fire', lambda d, t, x, y: 5 if .92 < d < .99 or .72 < d < .76 or .3 < d < .35 else 4.4 if .76 < d < .92 and abs(math.sin(t * 8)) > .55 and B(int((t + 4) * 9), int(d * 14)) > -.15 else 5 if .35 < d < .72 and min(abs(x), abs(y), abs(x - y) * .7, abs(x + y) * .7) < .035 else 1.6 if d < .3 and B(int(x * 10), int(y * 10)) > 0 else -1)
    for i, (x, z, a) in enumerate(around(8, 13.4)): wall_at(m, x, z, 3, 7 + i % 2 * 3, 'fire', flame(i, 2), a)
    return E(m, 'fire_sigil')
def wall_at(m, x, z, half, h, tex, paint, a, alpha=235):
    k = round(a / (math.pi / 4)) % 4; f, t, on = ([x, 8, z - half], [x + .05, 8 + h, z + half], ('east', 'west')) if k in (0, 1, 3) else ([x - half, 8, z], [x + half, 8 + h, z + .05], ('north', 'south')); m.box(f, t, tex, ('y', {1: -45, 3: 45}[k], (x, 8, z)) if k in (1, 3) else None, alpha, paint, on)
@fx3
def blood_star():
    m = Model(); octa(m, 4, 'blood', grain(2, 1.4, 4.4))
    for ax in range(3):
        for s in (-1, 1):
            for p, w in ((5, 1.5), (7.2, 1), (9.2, .5)): c = [8.0] * 3; c[ax] += s * p; h = [w] * 3; h[ax] = 1.2; m.box([c[i] - h[i] for i in range(3)], [c[i] + h[i] for i in range(3)], 'steel', None, 255, lambda *a, p=p: 2 + (p - 5) * .8)
    for ax in 'xz': m.box([7, -.6, 7], [9, 16.6, 9], 'red', (ax, 45, C8), 255, lambda u, v, w, h, f: 5 - abs(v / h - .5) * -1.2 if v in (0, 1, h - 1, h - 2) else 3)
    return E(m, 'blood_star')
@fx3
def broken_rune():
    m = Model(); art = ['5555.5555', '5.......5', '5..5.5..5', '...5.5...', '5...5...5', '5..5.5..5', '...5.5...', '5.......5', '5555.5555']
    rows(m, [r[:4] for r in art], 'gild', -2.4, -1, 8, 1.6, 1.9, rot=('z', 22.5, (4, 8, 8)), dim=1.4); rows(m, [r[5:] for r in art], 'gild', 10.4, -1, 8, 1.6, 1.9, rot=('z', -22.5, (12, 8, 8)), dim=1.4)
    m.box([7.2, -2, 7.6], [8.8, 18, 8.4], 'holy', None, 235, lambda u, v, w, h, f: 5 if B(v // 2, 1) > -.2 else -1); return E(m, 'broken_rune')
@fx3
def night_scratch(): return slashes('night_scratch', 'nightly', ((.3, .06, .045), (.5, .28, .055), (.7, .5, .055), (.88, .7, .045)))
@fx3
def bone_hand():
    m = Model(); bone = lambda k: (lambda u, v, w, h, f: 4.6 if u == 0 or v == 0 else 2 if u == w - 1 or v == h - 1 else 3.4 + B(u, v // 2, k))
    m.box([5, 4, 6], [11, 11, 10], 'bone', None, 255, bone(1)); m.box([6.4, 2, 6.6], [9.6, 5, 9.4], 'bone', None, 255, bone(2))
    for i, (x, L) in enumerate(((5.4, 6), (7.2, 7.4), (9, 7.2), (10.8, 5.6))):
        m.box([x - .8, 11, 7.2], [x + .8, 11 + L * .6, 8.8], 'bone', ('x', -22.5, (8, 11, 8)), 255, bone(i)); y, z = 11 + L * .56, 8 - L * .24; m.box([x - .65, y, z - .7], [x + .65, y + L * .55, z + .7], 'bone', ('x', -45, (8, y, z)), 255, bone(i + 5)); y2, z2 = y + L * .36, z - L * .38; m.box([x - .5, y2 - L * .3, z2 - 1.4], [x + .5, y2 + .4, z2 - .3], 'bone', ('x', 22.5, (8, y2, z2)), 255, bone(i + 9))
    m.box([2.4, 7, 6.6], [5.4, 8.8, 8.4], 'bone', ('z', -22.5, (5, 8, 8)), 255, bone(3)); m.box([1.4, 9, 5], [3, 12.4, 6.8], 'bone', ('x', -22.5, (2, 9, 6)), 255, bone(4))
    for x, z in ((3, 11), (13, 5), (12, 12)): m.box([x - 1.3, 7, z - 1.3], [x + 1.3, 9, z + 1.3], 'rock', ('y', 22.5, (x, 8, z)), 255, grain(int(x)))
    return E(m, 'bone_hand')
@fx3
def leaf_storm():
    m = Model()
    for i in range(22):
        a = i * 2.4; r = 5 + i % 5 * 2; y = 9 + i % 7 * 1.9; x, z = 8 + r * math.cos(a), 8 + r * math.sin(a); m.box([x - 1.5, y, z - 1], [x + 1.5, y + .5, z + 1], ('autumn', 'scarlet', 'gild')[i % 3], ('xyz'[i % 3], (22.5, 45, -22.5)[i % 3], (x, y, z)), 255, lambda u, v, w, h, f: 4.8 if v == h // 2 else 3.2 + B(u, v))
    m.box([-7, 9, -7], [23, 9.05, 23], 'autumn', None, 190, disc(both(arc(0, 2.4, .98, .16), arc(math.pi, math.pi + 2.4, .98, .16), arc(1.2, 3, .7, .1))), FLAT); m.box([-3, 14, -3], [19, 14.05, 19], 'gild', None, 165, disc(both(arc(1, 3, .98, .16), arc(1 + math.pi, 3 + math.pi, .98, .16))), FLAT); return E(m, 'leaf_storm')
# ================================================================ what circles or covers whoever carries the effect
def small(name, art, tex, s=1.6, thick=1.6, **k): return E(rows(Model(), art, tex, 8 - max(map(len, art)) * s / 2, 8 - len(art) * s / 2, 8, thick, s, **k), name)
@fx3
def orbits():
    out = [small('orbit_rune', RUNES[1], 'amethyst', dim=1.2), small('orbit_snow', ['..5..5..5..', '...5.4.5...', '5...444...5', '.5..4.4..5.', '..444.444..', '.5..4.4..5.', '5...444...5', '...5.4.5...', '..5..5..5..'], 'frostw', 1.1, 1.1),
           small('orbit_leaf', ['....5.', '..445.', '.4454.', '44543.', '4543..', '.53...', '5.....'], 'autumn', 1.3, .9), small('orbit_shell', ['.4444.', '455554', '453354', '453354', '455554', '.4444.'], 'turtle', 1.7, 1.8),
           small('orbit_ember', ['..5..', '.454.', '45554', '34543', '.333.'], 'fire', 1.6, 2.2), small('orbit_blade', ['..5..', '..5..', '.454.', '.454.', '.454.', '.454.', '33333', '..2..', '..2..'], 'holy', 1.2, 1.0),
           small('orbit_shard', ['..5..', '.455.', '.454.', '34543', '.343.', '..3..'], 'soul', 1.4, 1.6, dim=.8), small('orbit_volt', ['..55.', '.55..', '5555.', '..55.', '.55..', '.5...'], 'cyan', 1.5, 1.2, dim=1.4), small('orbit_fang', ['55555', '.555.', '.554.', '..5..', '..5..'], 'blood', 1.4, 1.3, dim=1.2),
           small('orbit_stone', ['.444.', '45443', '44433', '34332', '.322.'], 'stone', 1.6, 2.6), small('orbit_mirror', ['..5..', '.545.', '54345', '54345', '.545.', '..5..'], 'gold', 1.4, 1.0), small('orbit_thorn', ['5....', '.54..', '..44.', '...43', '....3'], 'thorn', 1.5, 1.4), small('orbit_sun', ['5.5.5', '.555.', '55055', '.555.', '5.5.5'], 'dusk', 1.6, 1.4)]
    m = Model(); octa(m, 2, 'nightly', hot(1, 3.4)); m.box([7, 9, 7], [9, 13.6, 9], 'nightly', ('y', 45, C8), 210, lambda u, v, w, h, f: 1.6 + v * .8); out.append(E(m, 'orbit_soul')); return out
@fx3
def covers():  # drawn around the body: 16 pixels are as wide as the body, y 0..32 its height and more
    m = Model(); shell = lambda u, v, w, h, f: 5 if (u in (1, w - 2) or v in (1, h - 2)) and B(u // 3, v // 3) > -.2 or (2 <= u <= 5 and 2 <= v <= 4) or (2 <= u <= 3 and v == 5) else 2.8 if u in (0, w - 1) or v in (0, h - 1) else 3.6
    for f in ((13, 9, 9), (9, 13, 9), (9, 9, 13)): m.box([8 - f[0], 8 - f[1], 8 - f[2]], [8 + f[0], 8 + f[1], 8 + f[2]], 'pearl', None, 80, shell)
    out = [E(m, 'bubble')]; m = Model(); g = lambda k: (lambda u, v, w, h, f: 5 if u in (0, w - 1) or v in (0, h - 1) or (u + v * 2 + k) % 11 == 0 else 3 + B(u // 2, v // 2, k) * 2)
    m.box([1, 0, 1], [15, 25, 15], 'amber', None, 170, g(1)); m.box([-1, 0, 3], [17, 14, 13], 'amber', ('y', 22.5, C8), 175, g(2)); m.box([3, 23, 3], [13, 30, 13], 'amber', ('y', 45, C8), 170, g(3)); out.append(E(m, 'amber_block'))
    m = Model(); m.box([1.6, 0, 1.6], [14.4, 22, 14.4], 'frostw', None, 150, g(4)); m.box([2.4, 0, 2.4], [13.6, 30, 13.6], 'ice', ('y', 45, C8), 150, g(5))
    for i, (x, z, a) in enumerate(around(6, 9)): spike(m, x, z, 4, 8 + i % 3 * 4, 'frostw', lean(x, z), 215, glass(1.6, 4), y=0)
    out.append(E(m, 'ice_block')); m = Model(); hoop(m, 6.4, 7.2, 1.4, 1.5, 'holy', lambda u, v, w, h, f: 5 if (u // 2) % 2 else 4); hoop(m, 7.8, 7.6, .8, .7, 'gild', lambda *a: 4.4)
    for i, (x, z, a) in enumerate(around(4, 7.2)): m.box([x - .7, 7, z - .7], [x + .7, 10.4, z + .7], 'holy', ('y', 45, (x, 8, z)), 255, lambda *a: 5)
    out.append(E(m, 'halo')); m = Model(); m.box([-4, 8, -4], [20, 8.05, 20], 'scarlet', None, 220, disc(lambda d, t, x, y: 5 if .9 < d < .97 else 4 if d < .85 * abs(math.cos(t * 2.5)) and d > .2 else -1), FLAT); out.append(E(m, 'scarlet_mark')); return out
@fx3
def trails():  # what flies behind the projectiles of the first two packs: tongues in three lengths, and a rune ring
    out = []
    for n, tex in (('shadow', 'nightly'), ('blood', 'blood'), ('holy', 'holy'), ('autumn', 'autumn'), ('bone', 'soul'), ('ember', 'fire'), ('frost', 'ice')):
        m = Model()
        for i, (x, y, L) in enumerate(((8, 10.6, 11), (5, 7, 8), (11, 7, 9), (8, 5.4, 6))): m.box([x - 1, y - 1, 9], [x + 1, y + 1, 9 + L], tex, ('z', 45, (x, y, 8)), 225, lambda u, v, w, h, f, i=i: 5 - (u if f in ('east', 'west') else v) * .42 + B(u, v, i))
        out.append(Pj(m, n + '_tail'))
    for n, tex in (('ember', 'fire'), ('holy', 'holy')):
        m = Model(); wall(m, [1, 1, 8], [15, 15, 8.05], tex, disc(lambda d, t, x, y: 4.6 if .86 < d < .98 else 3.4 if .68 < d < .8 and math.sin(t * 8) > 0 else -1), 0, 225); out.append(Pj(m, n + '_ring'))
    return out
if __name__ == '__main__':
    pick = [a for a in sys.argv[1:] if a in F]
    for n, f in F.items():
        if not pick or n in pick:
            r = f(); print(n, r)

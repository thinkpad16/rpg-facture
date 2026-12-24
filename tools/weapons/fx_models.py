"""Builds the small 3D models the weapon passives show (models/spell_effect, models/spell_projectile) with painted textures.
Units are model pixels, the middle is (8, 8, 8); for things that stand on the ground, y = 8 is the ground."""
import json, math, os, random, sys
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from icons import ramp, R
ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template')
R.update(ice='1c5c9c 3c8cd0 6cb8ec 9cdcfc d0f4ff ffffff', bark='1c1410 342820 50402e 6e5a40 8e7858 b09a74', beam='ffc850 ffd870 ffe898 fff4c0 fffce0 ffffff',
         shadow='0c0618 241040 402070 6838a8 9860dc d0a8ff', crystal='20487c 3878b8 58a8e0 8cd8fc c4f4ff ffffff', rock='16100e 2a201c 443630 5e4c42 7a6656 988470', cloth='3c060a 6c0c12 a0161c cc2a2a ec5040 ff9478')

class Model:
    def __init__(self): self.els = []
    def box(self, f, t, tex, rot=None, alpha=255, paint=None, only=None):
        """only: the faces to keep; rot: (axis, angle, origin); paint(u, v, face) -> ramp step or None for the usual shading"""
        self.els.append((f, t, tex, rot, alpha, paint, only)); return self
    @staticmethod
    def patch(a, b, n=0): return random.Random(a * 7919 + b * 104729 + n * 31).random() - .5
    def save(self, kind, name, display=None):
        cells, W = {}, 64; x = y = shelf = 0; faces = []
        order = []
        for i, (f, t, tex, rot, alpha, paint, only) in enumerate(self.els):
            d = [max(1, math.ceil(b - a)) for a, b in zip(f, t)]
            for face, (w, h) in {'north': (d[0], d[1]), 'south': (d[0], d[1]), 'east': (d[2], d[1]), 'west': (d[2], d[1]), 'up': (d[0], d[2]), 'down': (d[0], d[2])}.items():
                if only and face not in only: continue
                key = (w, h, tex, alpha, face if paint else {'up': 'u', 'down': 'd'}.get(face, 's'), i if paint else (i % 3))
                order.append((i, face, key, paint))
        for i, face, key, paint in sorted(order, key=lambda o: -o[2][1]):
            if key in cells: continue
            w, h = key[:2]
            if x + w > W: x, y, shelf = 0, y + shelf, 0
            cells[key] = (x, y, paint, face); x += w; shelf = max(shelf, h)
        H = y + shelf; size = next(s for s in (64, 128) if H <= s); im = Image.new('RGBA', (size, size)); px = im.load()
        for (w, h, tex, alpha, sort, i), (cx, cy, paint, face) in cells.items():
            p = ramp(tex)
            for v in range(h):
                for u in range(w):
                    step = paint(u, v, w, h, face) if paint else None
                    blob = self.patch(u // 2, v // 2, cx * 7 + cy)
                    if step is None:
                        base = {'u': 4.1, 'd': 1.0}.get(sort, 3.4 - 2.0 * v / max(1, h - 1) if h > 2 else 2.6)
                        step = base + blob * 1.7
                    if isinstance(step, str): px[cx + u, cy + v] = ramp(step)[4][:3] + (alpha,)
                    elif step < 0: px[cx + u, cy + v] = (0, 0, 0, 0)
                    else: px[cx + u, cy + v] = p[max(0, min(5, round(step)))][:3] + (alpha,)
        k = 16 / size; els = {}
        for i, face, key, paint in order:
            cx, cy, *_ = cells[key]; w, h = key[:2]
            els.setdefault(i, {})[face] = {'uv': [round(c * k, 4) for c in (cx, cy, cx + w, cy + h)], 'texture': '#0'}
        ref = f'mod_template:{kind}/{name}'; out = []
        for i, (f, t, tex, rot, alpha, paint, only) in enumerate(self.els):
            e = {'from': [round(c, 3) for c in f], 'to': [round(c, 3) for c in t]}
            assert all(-16 <= c <= 32 for c in f + t), (name, f, t)
            if rot: e['rotation'] = {'angle': rot[1], 'axis': rot[0], 'origin': list(rot[2])}
            e['faces'] = els[i]; out.append(e)
        for d, ext in (('models', '.json'), ('textures', '.png')): os.makedirs(f'{ASSETS}/{d}/{kind}', exist_ok=True)
        open(f'{ASSETS}/models/{kind}/{name}.json', 'w', encoding='utf8', newline='\n').write(
            json.dumps({'texture_size': [size, size], 'textures': {'0': ref, 'particle': ref}, 'elements': out, **({'display': display} if display else {})}, indent=1) + '\n')
        im.save(f'{ASSETS}/textures/{kind}/{name}.png'); return name, len(out), size

E_ = 'spell_effect'; P_ = 'spell_projectile'; C8 = (8, 8, 8); SIDES = ('north', 'south', 'east', 'west')
B = Model.patch
def glass(lo, hi, edge=5):  # translucent crystal: light ribs, colour fading upwards
    return lambda u, v, w, h, f: edge if u in (0, w - 1) or v in (0, h - 1) else hi + (lo - hi) * v / max(1, h - 1) + B(u // 2, v // 3, w) * 1.4
def lava(k=0):  # dark crust with glowing patches
    return lambda u, v, w, h, f: 1.6 + B(u // 2, v // 2, k) * 1.6
def decal(m, half, name, paint, y=8.05, alpha=255):  # a picture on the ground
    m.box([8 - half, y, 8 - half], [8 + half, y + .05, 8 + half], name, None, alpha, paint, ('up',))
def light_beam():
    m = Model()
    def core(u, v, w, h, f): return 5 if u in (1, w - 2) or B(0, v // 3, 4) > .1 else 3.6
    def streak(u, v, w, h, f): return -1 if v < h * (.15 + .7 * abs(B(u, 1, 9) * 2)) else 1.2 + 3 * v / h + B(u, v // 4, 2)
    m.box([6, 8, 6], [10, 32, 10], 'beam', None, 245, core, SIDES); m.box([4.5, 8, 4.5], [11.5, 32, 11.5], 'beam', ('y', 45, C8), 150, streak, SIDES); m.box([2.5, 8, 2.5], [13.5, 28, 13.5], 'beam', None, 95, streak, SIDES)
    ring = lambda u, v, w, h, f: (lambda d: 5 if .8 < d < .98 else 3 if d < .5 and B(u // 2, v // 2) > -.1 else 1.5 if .62 < d < .72 else -1)(math.hypot((u + .5) / w - .5, (v + .5) / h - .5) * 2)
    decal(m, 12, 'beam', ring, alpha=210); return m.save(E_, 'light_beam')
def fissure():  # the ground breaks open: tilted slabs on both banks of a molten crack
    m = Model(); mid = lambda z: 8 + 2.2 * math.sin(z * .55) + .8 * math.sin(z * 1.4 + 1)
    def crack(u, v, w, h, f):
        d = abs(u + .5 - 8 - mid(v - 8)); r = max(.6, 3.5 * (1 - (abs(v - 15.5) / 16.5) ** 2.4)) + B(v // 2, 3) * 1.1
        if d < r * .42: return 5
        if d < r * .75: return 4
        if d < r: return 2.6
        return .5 if d < r + 1.2 else 1.6 if B(v // 2, u // 7, 5) > .36 and d < r + 5 and (u // 2 + v // 2) % 2 else -1
    decal(m, 16, 'fire', crack)
    slab = lambda k: (lambda u, v, w, h, f: 5 if f == 'up' and (u == 0 or v == 0) else (3.8 if f == 'up' else 2.0) + B(u // 2, v // 2, k) * 2)
    glow = lambda u, v, w, h, f: 5 - v * 1.1 + B(u // 2, 0)
    for i, z in enumerate((-5, -1, 3, 7, 11, 15, 19)):
        for s in (-1, 1):
            if (i, s) in ((0, 1), (6, -1)): continue
            x = mid(z) + s * (4.6 - abs(z - 7) * .1); k = 1.5 + (i * 3 + s) % 3 * .45; o = (x, 8, z); r = ('z', 22.5 * s * (1 if i % 2 else -1) * -1, o)
            m.box([x - k, 7, z - k * 1.1], [x + k, 8.8 + k * .6, z + k * 1.1], 'rock', r, 255, slab(i * 2 + s)); m.box([x - k + .1, 6.4, z - k], [x + k - .1, 7.2, z + k], 'fire', r, 255, glow)
        m.box([mid(z) - 1.6, 8, z - .1], [mid(z) + 1.6, 10.4 + i % 3 * 1.1, z + .1], 'fire', ('y', (22.5, -22.5)[i % 2], (mid(z), 8, z)), 190, lambda u, v, w, h, f: -1 if v < 2 and (u + v) % 2 else 3 + v * .6, ('north', 'south'))
    return m.save(E_, 'fissure')
def dead_root():
    m = Model(); bark = lambda k: (lambda u, v, w, h, f: 2.5 + B(u // 1, v // 3, k) * 2.2 + (u == 0) * .8 - (u == w - 1) * .8)
    for i in range(6):  # each root climbs out leaning away, then curls in over the captive
        a = math.tau * i / 6 + .3; c, n = math.cos(a), math.sin(a); ax, s = ('z', 1 if c < 0 else -1) if abs(c) > abs(n) else ('x', -1 if n < 0 else 1)
        x, z = 8 + 7 * c, 8 + 7 * n; h = 9 + i % 3 * 2; o = [x, 8, z]; k = 1.5
        m.box([x - k, 6, z - k], [x + k, 8 + h * .55, z + k], 'bark', (ax, 22.5 * s, o), 255, bark(i))
        t = math.sin(math.radians(22.5)) * h * .5; d = (-s if ax == 'z' else 0, s if ax == 'x' else 0); x1, z1, y1 = x + d[0] * t, z + d[1] * t, 8 + h * .46
        m.box([x1 - 1.1, y1, z1 - 1.1], [x1 + 1.1, y1 + h * .5, z1 + 1.1], 'bark', None, 255, bark(i + 7)); o2 = [x1, y1 + h * .5, z1]
        m.box([x1 - .8, y1 + h * .42, z1 - .8], [x1 + .8, y1 + h, z1 + .8], 'bark', (ax, -45 * s, o2), 255, bark(i + 11)); m.box([x1 - .4, y1 + h, z1 - .4], [x1 + .4, y1 + h * 1.35, z1 + .4], 'bark', (ax, -45 * s, o2), 255, bark(3))
    return m.save(E_, 'dead_root')
def ice_peak():
    m = Model()
    def prism(x, z, w, h, rot=None):
        r = w / 2; m.box([x - r, 5, z - r], [x + r, 5 + h, z + r], 'ice', rot, 205, glass(1.0, 3.8)); m.box([x - r * .5, 5 + h, z - r * .5], [x + r * .5, 5 + h + r, z + r * .5], 'ice', rot, 235, lambda u, v, w, h, f: 5)
    prism(8, 8, 6, 19)
    for x, z, w, h, r in ((5, 8.6, 4.4, 15, ('z', 22.5, (6, 8, 8))), (11.2, 7.4, 4.6, 13, ('z', -22.5, (10, 8, 8))), (8.8, 5, 4, 12, ('x', -22.5, (8, 8, 6))), (7, 11, 4.2, 13, ('x', 22.5, (8, 8, 10))), (4, 7.6, 3, 9, ('z', 45, (6, 8, 8))), (12.4, 8.6, 3, 9, ('z', -45, (10, 8, 8)))): prism(x, z, w, h, r)
    return m.save(E_, 'ice_peak')
def molten_rock():
    m = Model()
    def chunk(f, t, rot=None, k=0):
        crust = lambda u, v, w, h, f_: -1 if f_ == 'down' or B(u // 2, v // 2, k + 40) > .5 - .75 * max(0, v / max(1, h - 1) - .25) else 2.6 + B(u // 3, v // 2, k) * 2.4 + (f_ == 'up') * .6
        m.box([c + .12 for c in f], [c - .12 for c in t], 'fire', rot, 255, lambda u, v, w, h, f_: 4.7 - abs(v / max(1, h - 1) - .75) * 2 + B(u // 2, v // 2, k) * 1.6); m.box(f, t, 'rock', rot, 255, crust)
    chunk([4, 5, 4], [12, 17, 12], None, 1); chunk([5, 14, 5.4], [10, 22, 10.4], ('z', 22.5, (8, 15, 8)), 2); chunk([0, 5, 6], [6, 14, 12], ('z', 22.5, (5, 8, 8)), 3); chunk([10.4, 5, 3], [16, 15, 9], ('z', -22.5, (11, 8, 8)), 4); chunk([5, 5, 10.6], [10.4, 12, 16], ('x', 22.5, (8, 8, 11)), 5)
    return m.save(E_, 'molten_rock')
def rebellion_banner():
    m = Model(); band = lambda u, v, w, h, f: 1.2 if v % 6 == 5 else 4.6 if u == 0 else 3.4 + B(u, v // 3) * .8
    m.box([7, 8.8, 7], [9, 32, 9], 'wood', None, 255, band); m.box([.4, 28.4, 6.8], [15.6, 30.2, 9.2], 'wood', None, 255, lambda u, v, w, h, f: 1.2 if u % 5 == 4 else 3.8 + (v == 0) * .8)
    m.box([4, 8, 4], [12, 9.2, 12], 'stone', None, 255, lambda u, v, w, h, f: 4.4 if u in (0, w - 1) or v in (0, h - 1) else 2.6 + B(u // 2, v // 2))
    sun = ['....1....', '.1..1..1.', '..11111..', '..1...1..', '111.1.111', '..1...1..', '..11111..', '.1..1..1.', '....1....']
    def cloth(u, v, w, h, f):
        if v >= h - 1 - (5, 3, 1, 0, 2, 4)[(u * 6 // w)] * .9: return -1
        a, b = u - (w - 9) // 2, v - 3
        if 0 <= a < 9 and 0 <= b < 9 and sun[b][a] == '1': return 'gold'
        return (.9 if u in (0, w - 1) else 3.2 - (u * 5 // w % 2) * .9 + B(u // 3, v // 3, 6) * 1.1)
    for z in (6.7, 9.3): m.box([1.4, 10, z - .15], [14.6, 28.6, z + .15], 'cloth', None, 255, cloth, ('north', 'south'))
    return m.save(E_, 'rebellion_banner')
def star_orb(name='star_orb', tex='cyan'):
    m = Model(); hot = lambda k: (lambda u, v, w, h, f: (5.4 if math.hypot((u + .5) / w - .5, (v + .5) / h - .5) < .26 else 3.2) + B(u // 2, v // 2, k) * 2.2)
    m.box([4, 4, 4], [12, 12, 12], tex, None, 255, hot(1)); m.box([4.4, 4.4, 4.4], [11.6, 11.6, 11.6], tex, ('x', 45, C8), 255, hot(2)); m.box([4.4, 4.4, 4.4], [11.6, 11.6, 11.6], tex, ('z', 45, C8), 255, hot(3))
    m.box([1.5, 1.5, 1.5], [14.5, 14.5, 14.5], tex, ('y', 45, C8), 130, lambda u, v, w, h, f: 5 if (u in (0, w - 1)) != (v in (0, h - 1)) and B(u // 2, v // 2, 5) > -.25 else 4 if u in (1, w - 2) and v in (1, h - 2) else -1); return m.save(E_, name)
def stone_shell():  # a ring of hexagonal columns closes around the body
    m = Model()
    st = lambda k: (lambda u, v, w, h, f: 5 if f == 'up' and (u in (0, w - 1) or v in (0, h - 1)) else 4 + B(u // 2, v // 2, k) if f == 'up' else 4.7 if v == 0 or (u == 0 and v < h * .7) else .5 if u == w - 1 or v == h - 1 or (v + k * 3 + u // 2) % 8 == 0 else 3.3 - 1.5 * v / h + B(u // 2, v // 3, k) * 1.2)
    for i in range(8):
        a = math.tau * i / 8; x, z = 8 + 6.2 * math.cos(a), 8 + 6.2 * math.sin(a); h = (13, 19, 11, 16, 21, 12, 17, 10)[i]; o = [x, 8, z]; k = 2.3
        ax, s = ('z', 1 if x < 8 else -1) if abs(math.cos(a)) > .75 else ('x', -1 if z < 8 else 1) if abs(math.sin(a)) > .75 else ('y', 1)
        m.box([x - k, 6, z - k], [x + k, 8 + h, z + k], 'stone', (ax, 45 if ax == 'y' else -22.5 * s, o), 255, st(i))
    for i, (x, z, r) in enumerate(((1, 5, 1.2), (14, 1.4, 1.4), (15.4, 11.6, 1), (3.6, 15, 1.4))): m.box([x - r, 7.4, z - r], [x + r, 8 + r * 1.4, z + r], 'stone', ('y', 22.5, (x, 8, z)), 255, st(i + 9))
    return m.save(E_, 'stone_shell')
def acid_pool():
    m = Model(); drops = [(3, 6, 1.6), (28, 9, 1.9), (6, 27, 1.8), (26, 26, 1.3), (16, 1.5, 1.2), (30, 18, .9), (1.6, 17, 1.1)]
    def pool(u, v, w, h, f):
        x, y = u + .5, v + .5; t = math.atan2(y - 16, x - 16); d = math.hypot(x - 16, y - 16); r = 10.4 + 1.7 * math.sin(t * 5 + .6) + 1.3 * math.sin(t * 3 + 2) + .8 * math.sin(t * 9)
        for a, b, q in drops:
            e = math.hypot(x - a, y - b)
            if e < q + .4: return 5 if e < q * .5 else 2.4
        if d > r: return -1
        if d > r - 1.2: return 1.4
        if d > r - 2.4: return 4.6
        for a, b, q in ((12, 12, 2.4), (20, 18, 3), (13, 20, 1.6), (20, 10.4, 1.4)):
            e = math.hypot(x - a, y - b)
            if q - 1 < e < q: return 5
            if e <= q - 1: return 2
        return 3.1 + B(u // 3, v // 3, 2) * 1.2
    decal(m, 16, 'acid', pool, alpha=235)
    jet = lambda u, v, w, h, f: 5 if v == 0 else 3.8 - v * .5 + B(u, v // 2)
    for i in range(7):  # the splash crown: thrown-up tongues with a drop above
        a = math.tau * i / 7; x, z = 8 + 8.6 * math.cos(a), 8 + 8.6 * math.sin(a); h = 2.6 + i % 3 * 1.5; m.box([x - .9, 8, z - .9], [x + .9, 8 + h, z + .9], 'acid', None, 225, jet)
        if i % 2: m.box([x - .5, 9.4 + h, z - .5], [x + .5, 10.4 + h, z + .5], 'acid', None, 240, lambda u, v, w, h, f: 5)
    return m.save(E_, 'acid_pool')
def crescent(name, tex):
    """one thin unbroken blade of a wave: narrow steps along the arc, white-hot in front, ragged behind"""
    m = Model(); N = 15; front = lambda i: 1.2 + (i / N) ** 2 * 7.2 + (abs(i) / N) ** 5 * 3.4
    for i in range(-N, N + 1):
        k = abs(i) / N; x = 8 + i; z = front(i); deep = max(front(abs(i) + 1) - z + .5, 5.4 * (1 - k ** 2.2) + (1.4 if i in (-2, 1, 5, -7) else .7 if i % 3 == 0 else 0)); hi = .5 * (1 - k * .5)
        def paint(u, v, w, h, f, i=i, k=k): return 5 if f == 'north' or v == 0 else 1.0 if f == 'south' else max(.6, 4.7 - v * (.85 + k * .5) + B(i // 2, v // 2, 3) * 1.1)
        m.box([x - .5, 8 - hi, z], [x + .5, 8 + hi, min(z + deep, 16)], tex, None, 245, paint)
    return m.save(P_, name)
def crystal_shard():
    m = Model(); r = ('z', 45, C8); g = lambda u, v, w, h, f: 5 if u in (0, w - 1) else 2.4 + B(u // 2, v // 2, 1) * 1.8
    m.box([5.8, 5.8, 3.4], [10.2, 10.2, 11], 'crystal', r, 235, g); m.box([6.6, 6.6, .4], [9.4, 9.4, 3.4], 'crystal', r, 245, lambda u, v, w, h, f: 4.2 + B(u, v) * 1.4); m.box([7.3, 7.3, -1.6], [8.7, 8.7, .4], 'crystal', r, 255, lambda u, v, w, h, f: 5)
    m.box([6.8, 6.8, 11], [9.2, 9.2, 14], 'crystal', r, 215, g); m.box([9.4, 7.2, 7], [11.2, 9, 13], 'crystal', ('y', 22.5, C8), 215, g); m.box([4.8, 7, 7.6], [6.4, 8.6, 12.4], 'crystal', ('y', -22.5, C8), 215, g); return m.save(P_, 'crystal_shard')
HAND = {'thirdperson_righthand': {'rotation': [90, -180, 0], 'translation': [.5, -2, 8.75], 'scale': [1.1] * 3}, 'thirdperson_lefthand': {'rotation': [90, 0, 0], 'translation': [.5, -2, 8.75], 'scale': [1.1] * 3},
        'firstperson_righthand': {'rotation': [100, -180, 0], 'translation': [0, -4, 0]}, 'firstperson_lefthand': {'rotation': [100, 0, 0], 'translation': [0, -4, 0]}}
def claw(name, plate, band, blade):
    """a gauntlet around the fist (the arm runs along y) with four blades past the knuckles"""
    m = Model(); pl = lambda u, v, w, h, f: band if (u, v) in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)) and w > 3 and h > 3 else .4 if u in (0, w - 1) or v in (0, h - 1) else 3.4 - (u + v) * .25 + B(u // 2, v // 2) * .8
    bd = lambda u, v, w, h, f: 4.6 if v == 0 else 1.2 if v == h - 1 else 3.2 + B(u // 2, v)
    m.box([4, 6, 4], [5.4, 13, 12], plate, None, 255, pl); m.box([10.6, 6, 4], [12, 13, 12], plate, None, 255, pl); m.box([5.4, 6, 4], [10.6, 13, 5.2], plate, None, 255, pl); m.box([5.4, 6, 10.8], [10.6, 13, 12], plate, None, 255, pl)
    m.box([3.6, 11, 3.6], [12.4, 13, 12.4], band, None, 255, bd); m.box([3.7, 3.2, 3.7], [12.3, 6, 12.3], band, None, 255, bd)
    edge = lambda u, v, w, h, f: (4.4 if blade == 'red' else 5) if u == 0 else 1.2 if u == w - 1 else (2.8 if blade == 'red' else 3.6) + B(u, v // 2) * 1.2
    for i in range(4):
        x = 4.9 + i * 2.07; L = (5.5, 7, 6.6, 5)[i]; o = [x, 3.2, 10]
        m.box([x - .45, 3.2 - L * .55, 9.6], [x + .45, 3.6, 12.2], blade, None, 255, edge); m.box([x - .35, 3.2 - L, 9.2], [x + .35, 3.4 - L * .5, 11], blade, ('x', 22.5, [x, 3.3 - L * .5, 10.6]), 255, edge)
    k = lambda q: [8 + (q[0] - 8) * .74, (q[1] - 3.2) * .78 + .2, 8 + (q[2] - 8) * .74]  # drawn large, worn tight around the fist
    m.els = [(k(f), k(t), tex, (r[0], r[1], k(r[2])) if r else None, al, pa, on) for f, t, tex, r, al, pa, on in m.els]
    return m.save('item', name, HAND)
if __name__ == '__main__':
    print(*claw('feral_judgement_worn', 'violet', 'red', 'red')); print(*claw('scar_of_the_jungle_god_worn', 'wood', 'gold', 'cream'))
    for r in (light_beam(), fissure(), dead_root(), ice_peak(), molten_rock(), rebellion_banner(), star_orb(), star_orb('void_star', 'shadow'), stone_shell(), acid_pool(),
              crescent('fire_crescent', 'fire'), crescent('shadow_crescent', 'shadow'), crystal_shard()): print(*r)

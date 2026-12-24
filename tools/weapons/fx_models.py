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
        for W in (64, 128):  # a wider sheet only when the narrow one would grow too tall
            cells.clear(); x = y = shelf = 0
            for i, face, key, paint in sorted(order, key=lambda o: -o[2][1]):
                if key in cells: continue
                w, h = key[:2]
                if x + w > W: x, y, shelf = 0, y + shelf, 0
                cells[key] = (x, y, paint, face); x += w; shelf = max(shelf, h)
            H = y + shelf
            if H <= 128: break
        size = next(s for s in (64, 128) if max(H, W) <= s); im = Image.new('RGBA', (size, size)); px = im.load()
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
# ================================================================ the second pack
R.update(rust='1c0e08 3c2014 643820 8c5430 b87c4c e4b07c', ember='1a0410 480a24 8c1430 d83030 ff7a3c ffe0a0', ghost='1c4458 34708c 58a0bc 8cccdc c4f0f4 ffffff', venom='06281c 0c5038 1c8858 40c884 90f4b4 eafff0',
         thorn='1a1408 343010 54541c 7c8030 a8a850 dcd488', dusk='0a0810 1c1826 342c46 54486c 8c7cac d0c4e8', astral='100c34 28207c 4848cc 6c90f4 b0d0ff ffffff', gild='4c2c04 8c5c10 cc9820 f8d048 fff09c ffffff',
         moon='24346c 4468a8 78a0dc a8ccf8 d8ecff ffffff', wind='6c6440 948c5c bcb480 dcd4a4 f4f0cc ffffff', glass='08060e 1c1428 342848 54427c 8c74bc d8c8f8', leaf='30060a 640c14 a41c20 dc3c34 ff7c64 ffd0bc',
         fur='1c120c 34241a 4c3828 6c5440 8c745c b8a084', redfur='2c0608 540c10 84181c b42828 dc4840 f88c78', char='0c0a0a 1e1a1a 342c2c 504442 74625c a08c80', pale='4c1420 885858 b49890 d4c4b8 ece4dc ffffff',
         leather='2c140a 50260f 7c4020 a05a30 c07c4c e4ac80', scale='0c2c28 1c4c44 347868 50a088 80ccac c4f4d8', horn='4c3c24 80683c b09458 d8c080 f4e8b4 fffce8', madfire='7c2c04 c85808 f89010 ffc428 ffec70 ffffe0', dark='08080a 16161a 28282e 404048 686872 a0a0ac')
def disc(f):  # paint by angle and distance from the middle: f(d 0..1, t, x, y) -> step
    return lambda u, v, w, h, face: (lambda x, y: f(math.hypot(x, y), math.atan2(y, x), x, y))((u + .5) / w * 2 - 1, (v + .5) / h * 2 - 1)
def wall(m, f, t, tex, paint, turn=0, alpha=255, axis='y'):  # an upright picture seen from both sides
    m.box(f, t, tex, (axis, turn, C8) if turn else None, alpha, paint, ('north', 'south'))
def arc(a0, a1, r, thick, hot=5):  # a smooth crescent stroke from angle a0 to a1: thick in the middle, thin at its ends, bright outside
    def f(d, t, x, y):
        k = ((t - a0) % math.tau) / (a1 - a0)
        if not 0 <= k <= 1: return -1
        w = thick * math.sin(math.pi * k) ** .7; e = (r - d) / max(w, .001)
        return -1 if e < 0 or e > 1 else hot - e * 3.6
    return f
def both(*fs): return lambda *a: max(f(*a) for f in fs)
FLAT = ('up', 'down')
def anchor():
    m = Model(); r = lambda k: (lambda u, v, w, h, f: 4.8 if u == 0 or v == 0 and f == 'up' else 2.7 + B(u // 2, v // 2, k) * 2.6 - (u == w - 1) * 1.2)
    m.box([6.8, 6, 6.8], [9.2, 27, 9.2], 'rust', None, 255, r(1)); m.box([1.5, 21.4, 7], [14.5, 23.4, 9], 'rust', None, 255, r(2))
    for x in (1, 14): m.box([x - .6, 20.8, 6.4], [x + 1.6, 24, 9.6], 'rust', None, 255, r(5))
    for f, t in (([5.6, 27, 7.2], [10.4, 28.2, 8.8]), ([5.6, 30.4, 7.2], [10.4, 31.6, 8.8]), ([5, 27.6, 7.2], [6.4, 31, 8.8]), ([9.6, 27.6, 7.2], [11, 31, 8.8])): m.box(f, t, 'rust', None, 255, r(3))
    for s in (-1, 1):
        o = [8, 7, 8]; m.box([8, 5.6, 6.8] if s > 0 else [0, 5.6, 6.8], [16, 8.2, 9.2] if s > 0 else [8, 8.2, 9.2], 'rust', ('z', 22.5 * s, o), 255, r(4))
        x = 8 + s * 7.6; m.box([x - 1, 9, 6.4], [x + 1, 15, 9.6], 'rust', ('z', -22.5 * s, [x, 9, 8]), 255, r(6)); m.box([x - 2.1, 12, 7], [x + 2.1, 14.2, 9], 'rust', ('z', 22.5 * s, [x, 12, 8]), 255, r(7))
    return m.save(E_, 'anchor')
def bite():  # two jaws of fangs that snap shut
    m = Model(); tooth = lambda u, v, w, h, f: 5 if u == 0 else 4.2 - v * .2 if u < w - 1 else 2.2
    for up in (1, -1):
        gum = lambda u, v, w, h, f: 3.6 + B(u // 2, v, 3) * 1.6 - (v == h - 1) * 1.4
        y = 8 + 7.5 * up; m.box([.5, y - 1.2, 3], [15.5, y + 1.2, 4.6], 'blood', None, 230, gum)
        for s in (0, 1): x = .5 + s * 13.4; m.box([x, y - 1.2, 4.6], [x + 1.6, y + 1.2, 13], 'blood', None, 230, gum)
        for i, (x, z, L) in enumerate(((1.4, 3.6, 5.6), (4.4, 3.2, 3), (6.8, 3, 2.4), (9.2, 3, 2.4), (11.6, 3.2, 3), (14.6, 3.6, 5.6), (1.2, 7, 2.8), (14.8, 7, 2.8), (1.2, 10, 2.2), (14.8, 10, 2.2))):
            a, b = sorted((y - up * 1.2, y - up * (1.2 + L * .6))); m.box([x - .8, a, z - .8], [x + .8, b, z + .8], 'cream', None, 245, tooth); a, b = sorted((y - up * (1.2 + L * .6), y - up * (1.2 + L))); m.box([x - .4, a, z - .4], [x + .4, b, z + .4], 'cream', None, 245, tooth)
    return m.save(E_, 'bite')
def flame(k, tips=4, lean=.6):  # tongues of flame, hot at the foot and dark at the rim
    def f(u, v, w, h, face):
        x = (u + .5) / w; y = 1 - (v + .5) / h; top = (.55 + .42 * math.sin(x * tips * math.pi + k) * math.sin(x * math.pi)) * math.sin(x * math.pi) ** .55 + B(u // 2, 0, k) * .16
        if y > top: return -1
        return 5.2 - 4.6 * (y / top) ** 1.3 - abs(x - .5) * 1.5 + B(u // 2, v // 3, k) * .9
    return f
def black_fire():
    m = Model()
    for i, t in enumerate((0, 45)): wall(m, [0, 8, 8], [16, 30 - i * 3, 8.05], 'dusk', flame(i * 1.7), t, 225)
    for i, t in enumerate((0, 45)): m.box([8, 8, 0], [8.05, 28 - i * 4, 16], 'dusk', ('y', t, C8) if t else None, 225, flame(3 + i * 2.1, 3), ('east', 'west'))
    dec = disc(lambda d, t, x, y: -1 if d > .85 + .12 * math.sin(t * 7) else 4.6 if d > .72 + .12 * math.sin(t * 7) else .6 + B(int(x * 6), int(y * 6)) * 1.2); decal(m, 10, 'dusk', dec, alpha=220); return m.save(E_, 'black_fire')
def blade_whirl():  # two thin cuts chasing each other in a circle
    m = Model()
    for i, (r, y) in enumerate(((.98, 8), (.8, 9.4))): m.box([-8, y, -8], [24, y + .05, 24], 'red' if i else 'blood', None, 235, disc(both(arc(0 + i, 2.5 + i, r, .2), arc(math.pi + i, math.pi + 2.5 + i, r, .2))), FLAT)
    return m.save(E_, 'blade_whirl')
def blood_sigil():
    m = Model()
    def f(d, t, x, y):
        if .9 < d < .99 or .62 < d < .67: return 4.6
        if .69 < d < .87: return 5 if abs(math.sin(t * 6)) > .55 and B(int((t + 4) * 9), int(d * 14)) > -.12 else -1
        if d < .6 and (abs(x) < .05 + .1 * max(0, -y) or abs(y + .14) < .06 and abs(x) < .3 or abs(abs(x) - .28) < .05 and -.44 < y < -.1): return 5
        return 1.2 if d < .58 and B(int(x * 9), int(y * 9)) > .1 else -1
    decal(m, 16, 'blood', disc(f), alpha=235); drop = lambda u, v, w, h, f: 5 if v == 0 else 3.6 - v * .3
    for i in range(6): a = math.tau * i / 6; x, z = 8 + 12.6 * math.cos(a), 8 + 12.6 * math.sin(a); h = 2 + i % 2 * 2; m.box([x - .6, 8, z - .6], [x + .6, 8 + h, z + .6], 'blood', None, 215, drop); m.box([x - .4, 9 + h, z - .4], [x + .4, 10 + h, z + .4], 'blood', None, 235, drop)
    return m.save(E_, 'blood_sigil')
def bramble_coil():
    m = Model(); vine = lambda k: (lambda u, v, w, h, f: 3.4 - v * .9 + B(u // 2, v, k) * 1.8 + (f == 'up') * .8)
    for r in range(3):
        y = 10.5 + r * 6
        for i in range(8):
            a = math.tau * i / 8; q = 6.8 - r * .5; x, z = 8 + q * math.cos(a), 8 + q * math.sin(a); L = 3.1; hy = y + i * .72; turn = (0, -45, 0, 45)[i % 4]
            f, t = ([x - L, hy, z - .8], [x + L, hy + 1.6, z + .8]) if i % 4 == 2 else ([x - .8, hy, z - L], [x + .8, hy + 1.6, z + L]); m.box(f, t, 'thorn', ('y', turn, [x, hy, z]) if turn else None, 255, vine(i + r))
            if i % 2 == 0: ox, oz = x + math.cos(a) * 1.5, z + math.sin(a) * 1.5; m.box([ox - .4, hy + .3, oz - .4], [ox + .4, hy + 2.6, oz + .4], 'cream', None, 255, lambda u, v, w, h, f: 4 - v)
    return m.save(E_, 'bramble_coil')
def slashes(name, tex, marks, alpha=240):  # tapering cuts on two crossed upright planes; marks: (x top, x bottom, width)
    m = Model()
    def f(u, v, w, h, face):
        x, y = (u + .5) / w, (v + .5) / h; best = -1
        for a, b, k in marks:
            e = abs(x - (a + (b - a) * y + .05 * math.sin(y * math.pi))) / max(.001, k * math.sin(math.pi * min(1, max(0, y))) ** .6)
            if e < 1: best = max(best, 5.4 - e * 4)
        return best
    wall(m, [-6, -4, 8], [22, 20, 8.05], tex, f, 0, alpha); wall(m, [-6, -4, 8], [22, 20, 8.05], tex, f, 45, alpha); return m.save(E_, name)
def claw_mark(): return slashes('claw_mark', 'steel', ((.42, .12, .05), (.62, .34, .06), (.82, .56, .05)))
def cross_slash():  # two burning crescents, one over the other
    m = Model()
    def p(u, v, w, h, face):
        x, y = (u + .5) / w, (v + .5) / h * 2 - 1; e = (x - (.6 - .16 * y * y)) / (.17 * max(.001, 1 - y * y) ** .8); return 5.2 - (1 - e) * 2.4 if -1 < e < 1 else -1
    for z, t in ((7.4, 45), (8.6, -45)):
        m.box([-6, -6, z], [22, 22, z + .05], 'ember', ('z', t, C8), 240, p, ('north', 'south'))
    m.box([-4, 7, -4], [20, 7.05, 20], 'ember', None, 150, disc(lambda d, t, x, y: 3 - d * 2 if (abs(x - y) < .07 or abs(x + y) < .07) and d < .95 else -1), FLAT); return m.save(E_, 'cross_slash')
def cursed_slash():  # a glowing gash in the ground
    m = Model()
    def f(u, v, w, h, face):
        x, y = (u + .5) / w * 2 - 1, (v + .5) / h * 2 - 1; c = .35 * math.sin(y * 2.2); k = .2 * (1 - abs(y) ** 2.2) + B(v // 2, 1) * .05; e = abs(x - c) / max(.001, k)
        if abs(y) > .97 or e > 2: return -1
        return 5 if e < .4 else 4 if e < .7 else 2.8 if e < 1 else 1 if e < 1.4 else .4 if B(u // 2, v // 2) > .05 else -1
    decal(m, 16, 'violet', f)
    for i, z in enumerate((-4, 0, 4, 8, 12, 16, 20)):
        x = 8 + 5.6 * math.sin((z - 8) / 16 * 2.2); wall(m, [x - 3, 8, z], [x + 3, 13 + i % 3 * 2.5, z + .05], 'ember', flame(i, 2), 0, 215)
    return m.save(E_, 'cursed_slash')
def bolt(m, tex, x, z, seed, w, alpha, top=30):
    rnd = random.Random(seed); y = 8; hot = lambda u, v, w_, h, f: 5 if u < max(1, w_ / 2) else 3
    while y < top - 2:
        h = min(rnd.choice((3, 4, 5)), top - y); nx, nz = 8 + rnd.uniform(-3, 3), 8 + rnd.uniform(-3, 3)
        m.box([x - w, y, z - w], [x + w, y + h, z + w], tex, None, alpha, hot); a, b = sorted((x, nx)); m.box([a - w, y + h - w, z - w], [b + w, y + h + w, z + w], tex, None, alpha, hot); a, b = sorted((z, nz)); m.box([nx - w, y + h - w, a - w], [nx + w, y + h + w, b + w], tex, None, alpha, hot)
        y += h; x, z = nx, nz
def dead_lightning():
    m = Model(); bolt(m, 'gild', 8, 8, 5, .8, 255); bolt(m, 'dark', 7, 9, 12, .7, 255); bolt(m, 'gild', 5, 10, 9, .4, 235, 24)
    decal(m, 12, 'gild', disc(lambda d, t, x, y: -1 if d > .55 + .4 * abs(math.sin(t * 3.5 + 1)) ** 3 else 5 - d * 3 if abs(math.sin(t * 3.5 + 1)) > .8 or d < .3 else -1)); return m.save(E_, 'dead_lightning')
def dead_sun():
    m = Model(); dark = lambda k: (lambda u, v, w, h, f: .7 + B(u // 2, v // 2, k) * 1.6 + (B(u, v // 2, k + 3) > .4) * 2.4)
    m.box([4, 4, 4], [12, 12, 12], 'dusk', None, 255, dark(1)); m.box([4.5, 4.5, 4.5], [11.5, 11.5, 11.5], 'dusk', ('x', 45, C8), 255, dark(2)); m.box([4.5, 4.5, 4.5], [11.5, 11.5, 11.5], 'dusk', ('z', 45, C8), 255, dark(3))
    ray = disc(lambda d, t, x, y: -1 if d < .42 or d > .6 + .38 * abs(math.cos(t * 4)) ** 5 else 5.4 - (d - .42) * 5)
    m.box([-8, -8, 8], [24, 24, 8.05], 'gild', None, 225, ray, ('north', 'south')); m.box([-6, 8, -6], [22, 8.05, 22], 'gild', None, 205, ray, FLAT); return m.save(E_, 'dead_sun')
def ghost():  # a hooded shade with a blade
    m = Model(); robe = lambda k: (lambda u, v, w, h, f: -1 if v > h - 1 - (u * 5 + k) % 4 else 4.4 - v / h * 3 + (u % 3 == 0) * .7 + B(u // 2, v // 3, k)); face = lambda u, v, w, h, f: 5 if f == 'north' and v in (3, 4) and u in (1, 2, w - 3, w - 2) else .4 if f == 'north' and 0 < u < w - 1 and v > 1 else 4.2 - v * .25 + B(u, v // 2) * .8
    m.box([4.6, 23, 4.6], [11.4, 30, 11.4], 'ghost', None, 215, face); m.box([5.6, 29, 6.4], [10.4, 31, 12.4], 'ghost', None, 205, robe(1)); m.box([3.4, 13, 5.4], [12.6, 23, 10.6], 'ghost', None, 200, lambda u, v, w, h, f: 4.4 - v * .16 + (u % 4 == 1) * .7)
    m.box([2.8, 8.4, 4.6], [13.2, 15, 11.4], 'ghost', None, 165, robe(2)); m.box([12.6, 17, 2], [15, 22, 8.6], 'ghost', ('x', -22.5, [13, 21, 8]), 195, robe(3)); m.box([1, 13, 6], [3.4, 22.6, 9.6], 'ghost', ('z', -22.5, [3, 22, 8]), 195, robe(4))
    m.box([13.4, 17.4, -13], [14.2, 19.4, 2.6], 'ghost', None, 235, lambda u, v, w, h, f: 5 if v == 0 else 3.6); m.box([12.8, 16.4, 1.6], [14.8, 20.4, 2.8], 'ghost', None, 235); return m.save(E_, 'ghost')
def snake_head(m, z0, tex, alpha, jaw=22.5, s=1.0, cy=8):  # a head with open jaws looking to -z, its neck at z0
    sc = lambda k: (lambda u, v, w, h, f: 5 if f == 'up' and (u + v) % 3 == 0 else 3.5 - v * .22 + ((u + v * 2 + k) % 4 == 0) * 1.0 if f != 'down' else 4.6); q = lambda x, y, z: [8 + x * s, cy + y * s, z0 + z * s]
    m.box(q(-3.6, -.6, -6), q(3.6, 4, 1), tex, None, alpha, sc(1)); m.box(q(-3, .4, -11.4), q(3, 3, -5.6), tex, ('x', 22.5, q(0, 1, -5.6)), alpha, sc(2)); m.box(q(-2.8, -2.8, -10.6), q(2.8, -.6, -1), tex, ('x', -jaw, q(0, -1, -1)), alpha, sc(3))
    for x in (-2.2, 2.2): m.box(q(x - .45, -.6, -9.6), q(x + .45, 2.8, -8.7), 'cream', ('x', 22.5, q(0, 1, -5.6)), 250, lambda u, v, w, h, f: 5 - v * .4)
    for x in (-3.7, 3.7): m.box(q(x - .3, 1.6, -5), q(x + .3, 3, -3.4), 'fire', None, 255, lambda u, v, w, h, f: 4.4)
def ghost_snake():
    m = Model(); snake_head(m, 3, 'venom', 225, s=1.0, cy=9); body = lambda k: (lambda u, v, w, h, f: 4.8 if f == 'down' else 3.4 + ((u + v + k) % 3 == 0) * 1.1 - v * .15)
    m.box([5.2, 7.6, 3.4], [10.8, 12.6, 10], 'venom', None, 215, body(1)); m.box([5.6, 7.9, 9], [10.4, 12.3, 16], 'venom', ('x', 22.5, [8, 10, 9.6]), 205, body(2)); m.box([6, 2.2, 14], [10, 6.4, 22], 'venom', None, 185, body(3)); m.box([6.6, 2.6, 21], [9.4, 5.6, 28], 'venom', ('y', 22.5, [8, 4, 21.4]), 160, body(4)); return m.save(E_, 'ghost_snake')
def gravity_ring():
    m = Model(); f = lambda n, k: both(*[arc(math.tau * i / n + k, math.tau * (i + .72) / n + k, r, .1) for i in range(n) for r in ((.98,) if k == 0 else (.7,) if k == 1 else (.44,))])
    decal(m, 16, 'violet', disc(both(f(3, 0), f(3, 1), f(2, 2), lambda d, t, x, y: 5 if d < .1 else -1)), alpha=240)
    for i in range(9): a = math.tau * i / 9; r = 5 + i % 3 * 4; x, z = 8 + r * math.cos(a), 8 + r * math.sin(a); y = 10 + i * 5 % 14; k = .5 + i % 2 * .4; m.box([x - k, y, z - k], [x + k, y + 2.4 + i % 3, z + k], 'violet', None, 225, lambda u, v, w, h, f: 5 - v * .8)
    return m.save(E_, 'gravity_ring')
def headsman():
    m = Model(); m.box([7.2, 4, 7.2], [8.8, 32, 8.8], 'wood', None, 245, lambda u, v, w, h, f: 1.4 if v % 5 == 4 else 3.4 - u * .6)
    def blade(u, v, w, h, f):
        x, y = (u + .5) / w, (v + .5) / h * 2 - 1; lim = .3 + .7 * abs(y) ** 1.2 if x < .5 else 1; r = math.hypot(x * 1.0, y)
        if abs(y) > .42 + .58 * x or r > 1.12: return -1
        return 5 if r > 1.0 else 4.4 if r > .9 else 2.4 + B(u // 2, v // 2) * 1.2 + (abs(y) < .1) * .8
    m.box([8.6, 5, 7.6], [21, 21, 8.4], 'steel', None, 250, blade, ('south',)); m.box([8.6, 5, 7.5], [21, 21, 7.6], 'steel', None, 250, lambda u, v, w, h, f: blade(w - 1 - u, v, w, h, f), ('north',))
    m.box([2.4, 11.6, 7.4], [7.4, 14.4, 8.6], 'steel', None, 250, lambda u, v, w, h, f: 4.4 if v == 0 else 2.4); m.box([6.6, 9.6, 6.8], [9.6, 16.4, 9.2], 'gold', None, 250, lambda u, v, w, h, f: 4 if v in (0, h - 1) else 2.4); return m.save(E_, 'headsman')
def lava_splash():
    m = Model(); drops = [(2.6, 9, 1.5), (27, 5, 1.7), (29.4, 21, 1.4), (9, 29.6, 1.6), (19, 2, 1.1), (3, 23, 1)]
    def pool(u, v, w, h, f):
        x, y = u + .5, v + .5; t = math.atan2(y - 16, x - 16); d = math.hypot(x - 16, y - 16); r = 10.6 + 2.2 * math.sin(t * 6 + 1) + 1.2 * math.sin(t * 4 + 2.4)
        for a, b, q in drops:
            if math.hypot(x - a, y - b) < q + .4: return 5 if math.hypot(x - a, y - b) < q * .6 else 2.4
        if d > r: return -1
        if d > r - 1.2: return 1.2
        crust = B(u // 3, v // 3, 7); return .8 if crust > .24 and d > 4 else 1.8 if crust > .14 and d > 4 else 4.9 - d / r * 1.6 + B(u // 2, v // 2, 3)
    decal(m, 16, 'fire', pool); jet = lambda u, v, w, h, f: 5 if v == 0 else 4.2 - v * .5
    for i in range(8): a = math.tau * i / 8 + .2; q = 9 + i % 2 * 2; x, z = 8 + q * math.cos(a), 8 + q * math.sin(a); h = 2 + i % 3 * 1.8; m.box([x - .9, 8, z - .9], [x + .9, 8 + h, z + .9], 'fire', None, 245, jet)
    for x, z in ((6, 7), (11, 9.6), (7.4, 12)): m.box([x - 1, 7.6, z - 1], [x + 1, 8.9, z + 1], 'fire', ('y', 22.5, [x, 8, z]), 255, lambda u, v, w, h, f: 5 if f == 'up' else 3)
    return m.save(E_, 'lava_splash')
def mad_eye():  # a yellow eye inside a flame
    m = Model()
    def ball(u, v, w, h, f):
        d = math.hypot((u + .5) / w * 2 - 1, (v + .5) / h * 2 - 1)
        if f in ('up', 'down'): return 3
        return .2 if d < .3 else 5 if d < .44 else 3.6 if d < .72 else 2 + B(u // 2, v // 2) * 1.4
    m.box([3.6, 3.6, 3.6], [12.4, 12.4, 12.4], 'madfire', None, 255, ball); m.box([4.6, 2.8, 4.6], [11.4, 13.2, 11.4], 'madfire', ('y', 45, C8), 255, lambda u, v, w, h, f: 2.4 + B(u // 2, v // 2) * 1.6)
    for i, t in enumerate((22.5, -22.5)): wall(m, [-1, 1, 8], [17, 27, 8.05], 'madfire', flame(i * 2.2), t, 195); m.box([8, 1, -1], [8.05, 24, 17], 'madfire', ('y', t, C8), 195, flame(i * 2.2 + 1), ('east', 'west'))
    return m.save(E_, 'mad_eye')
def meteor_rocks():
    m = Model()
    for i in range(7):
        a = math.tau * i / 7; r = 9 if i % 2 else 6.4; x, z = (8 + r * math.cos(a), 8 + r * math.sin(a)) if i else (8, 8); y = 9 + i * 3 % 7; k = (2.6, 2.2, 1.7, 2.4, 1.4, 2, 1.6)[i]; o = [x, y, z]; rot = (('x', 'z', 'y')[i % 3], (22.5, -22.5, 45)[i % 3], o)
        cr = lambda u, v, w, h, f, i=i: 5 if (u * 3 + v * 2 + i) % 9 == 0 else 3.2 if (u * 3 + v * 2 + i) % 9 == 1 else -1; st = lambda u, v, w, h, f, i=i: 4.6 if v == 0 and f != 'down' else 2.4 + B(u // 2, v // 2, i) * 2.4 + (f == 'up') * 1.2
        m.box([x - k, y - k * .8, z - k], [x + k, y + k * .9, z + k], 'rock', rot, 255, st); m.box([x - k - .06, y - k * .8 - .06, z - k - .06], [x + k + .06, y + k * .9 + .06, z + k + .06], 'violet', rot, 255, cr); m.box([x - k * .55, y + k * .9, z - k * .6], [x + k * .5, y + k * 1.5, z + k * .45], 'rock', rot, 255, st)
    return m.save(E_, 'meteor_rocks')
def mirror_cut():
    m = Model()
    for z, tex, r, al in ((7.8, 'gild', .98, 245), (8.2, 'steel', .82, 200)): m.box([-7, -7, z], [23, 23, z + .05], tex, None, al, disc(arc(-1.45, 1.45, r, .3)), ('north', 'south'))
    return m.save(E_, 'mirror_cut')
def moon_ring():
    m = Model(); m.box([-8, 8, -8], [24, 8.05, 24], 'moon', None, 205, disc(lambda d, t, x, y: 5 if .93 < d < .985 else 3.4 - (.93 - d) * 14 if .74 < d <= .93 and B(int((t + 4) * 7), 0) > (.93 - d) * 3 - .5 else -1), FLAT)
    rim = lambda u, v, w, h, f: 5 if v == h - 1 else -1 if B(u // 2, 0, 5) * 2 + .7 < 1 - v / h else 2.6 + v * .9
    m.box([2.4, 8, -8.2], [13.6, 11.4, -8.15], 'moon', None, 215, rim, ('north', 'south')); m.box([2.4, 8, 24.15], [13.6, 11.4, 24.2], 'moon', None, 215, rim, ('north', 'south')); m.box([-8.2, 8, 2.4], [-8.15, 11.4, 13.6], 'moon', None, 215, rim, ('east', 'west')); m.box([24.15, 8, 2.4], [24.2, 11.4, 13.6], 'moon', None, 215, rim, ('east', 'west'))
    for t in (45, -45): m.box([2.4, 8, -8.2], [13.6, 11.4, -8.15], 'moon', ('y', t, C8), 215, rim, ('north', 'south')); m.box([2.4, 8, 24.15], [13.6, 11.4, 24.2], 'moon', ('y', t, C8), 215, rim, ('north', 'south'))
    return m.save(E_, 'moon_ring')
def palisade():
    m = Model(); shaft = lambda u, v, w, h, f: 1.4 if v % 7 == 5 else 3.6 - u * .9 + B(u, v // 3) * .8; tip = lambda u, v, w, h, f: 5 if u == 0 else 3.4 - v * .1
    for i, (x, z, h, r) in enumerate(((8, 8, 19, None), (3.6, 6.4, 15, ('z', 22.5)), (12.4, 9.4, 14, ('z', -22.5)), (9.6, 3.6, 13, ('x', -22.5)), (6.4, 12.6, 15, ('x', 22.5)), (13, 4, 10, ('z', -22.5)), (3, 11.6, 10, ('z', 22.5)))):
        rot = (r[0], r[1], [x, 8, z]) if r else None; k = .9; m.box([x - k, 4, z - k], [x + k, 8 + h * .72, z + k], 'wood', rot, 255, shaft); m.box([x - 1.5, 8 + h * .7, z - 1.5], [x + 1.5, 8 + h * .82, z + 1.5], 'red', rot, 255, lambda u, v, w, h, f: 3.4 - v); m.box([x - 1.2, 8 + h * .82, z - .7], [x + 1.2, 8 + h, z + .7], 'steel', rot, 255, tip); m.box([x - .5, 8 + h, z - .5], [x + .5, 10.4 + h, z + .5], 'steel', rot, 255, tip)
    return m.save(E_, 'palisade')
def spark(m, x, y, z, k, tex):  # a four-pointed star
    p = lambda u, v, w, h, f: (lambda a, b: 5 if a + b < .3 else 4 - (a + b) if a * b < .02 and a + b < 1 else -1)(abs((u + .5) / w * 2 - 1), abs((v + .5) / h * 2 - 1))
    m.box([x - k, y - k, z], [x + k, y + k, z + .05], tex, None, 245, p, ('north', 'south')); m.box([x, y - k, z - k], [x + .05, y + k, z + k], tex, None, 245, p, ('east', 'west')); c = k * .22; m.box([x - c, y - c, z - c], [x + c, y + c, z + c], tex, ('y', 45, [x, y, z]), 255, lambda u, v, w, h, f: 5)
def stardust():
    m = Model()
    for i in range(12): a = i * 2.4; y = 1 - 2 * (i + .5) / 12; r = 12 * math.sqrt(1 - y * y); spark(m, 8 + r * math.cos(a), 8 + 9 * y, 8 + r * math.sin(a), (3.5, 2.5, 3)[i % 3], ('astral', 'violet', 'astral')[i % 3])
    m.box([-8, 8, -8], [24, 8.05, 24], 'astral', None, 170, disc(both(arc(.3, 2.9, .9, .1), arc(.3 + math.pi, 2.9 + math.pi, .9, .1), arc(1.6, 4, .6, .1))), FLAT); return m.save(E_, 'stardust')
def storm():  # a funnel of wind
    m = Model()
    for i in range(6):
        y = 8.6 + i * 3.6; k = 6 + i * 1.9; a = i * 1.1
        m.box([8 - k, y, 8 - k], [8 + k, y + .05, 8 + k], 'wind', None, 205, disc(both(arc(a, a + 2.4, .98, .26), arc(a + math.pi, a + math.pi + 2.2, .98, .26))), FLAT)
        band = lambda u, v, w, h, f, i=i: -1 if (u + v * 2 + i * 5) % 11 > 5 else 4.8 - v * .8
        q = k * .72; m.box([8 - q, y, 8 - q], [8 + q, y + 2.6, 8 + q], 'wind', ('y', (0, 22.5, 45, -22.5)[i % 4], C8), 130, band, SIDES)
    return m.save(E_, 'storm')
def tombstone():
    m = Model(); st = lambda k: (lambda u, v, w, h, f: 4.8 if v == 0 or f == 'up' else .8 if u == w - 1 else 3 + B(u // 2, v // 2, k) * 1.9 - v * .05)
    def front(u, v, w, h, f):
        if f in ('north', 'south') and (abs(u - w // 2) <= 0 and 2 < v < 10 or v == 5 and abs(u - w // 2) < 3): return .6
        if f in ('north', 'south') and v > 11 and v % 2 == 0 and 2 < u < w - 3 and B(u, v) > -.3: return 1.4
        return st(1)(u, v, w, h, f)
    m.box([2.6, 7, 6.6], [13.4, 22, 9.4], 'stone', None, 255, front); m.box([4, 22, 6.6], [12, 24, 9.4], 'stone', None, 255, st(2)); m.box([5.6, 24, 6.6], [10.4, 25.2, 9.4], 'stone', None, 255, st(3)); m.box([1.4, 7, 5.4], [14.6, 9.6, 10.6], 'stone', None, 255, st(4))
    m.box([2, 7, -4], [14, 9, 5.4], 'bark', None, 255, lambda u, v, w, h, f: 2.4 + B(u // 2, v // 2, 5) * 2); m.box([3.4, 9, -2.4], [12.6, 9.9, 5], 'bark', None, 255, lambda u, v, w, h, f: 3 + B(u // 2, v // 2, 6) * 2)
    for x, z in ((1, 11.6), (14.6, 3)): m.box([x - 1.2, 7.6, z - 1.2], [x + 1.2, 9.4, z + 1.2], 'stone', ('y', 22.5, [x, 8, z]), 255, st(6))
    return m.save(E_, 'tombstone')
def union_seal():
    m = Model()
    def f(d, t, x, y):
        if .92 < d < .985: return 4.8
        if .84 < d < .88: return 3
        l, r = math.hypot(x + .2, y), math.hypot(x - .2, y); inl, inr = .36 < l < .47, .36 < r < .47
        if inl and inr: return 5 if (y > 0) else 2
        if inl or inr: return 4.6 if inl else 3.6
        if .7 < d < .82 and abs(math.cos(t * 4)) > .93: return 5
        return -1
    decal(m, 16, 'gild', disc(f), alpha=235); lift = lambda u, v, w, h, f: -1 if v < h * .45 and B(u, 0) > 0 else 1.6 + 3 * v / h
    for i in range(8): a = math.tau * i / 8; x, z = 8 + 15 * math.cos(a), 8 + 15 * math.sin(a); m.box([x - .8, 8, z - .8], [x + .8, 12.4, z + .8], 'gild', None, 130, lift, SIDES)
    return m.save(E_, 'union_seal')
# ---- thrown things fly towards -z
def bone_shard():
    m = Model(); b = lambda u, v, w, h, f: 4.8 if v == 0 or u == 0 else 3.4 + B(u // 2, v // 2) * 1.2; m.box([7, 7, 1], [9, 9, 12], 'bone', None, 255, b); m.box([7.4, 7.2, -3], [8.6, 8.6, 1], 'bone', None, 255, b)
    m.box([7.7, 7.6, -5.4], [8.3, 8.2, -3], 'bone', None, 255, b); m.box([5.8, 6.8, 11.4], [8.1, 9.2, 14.2], 'bone', None, 255, b); m.box([7.9, 6.8, 11.4], [10.2, 9.2, 14.2], 'bone', None, 255, b); m.box([8.4, 7.4, 4], [10, 8.4, 6.4], 'bone', ('y', 45, [9, 8, 5]), 255, b); return m.save(P_, 'bone_shard')
def blade(name, tex, guard, wide, rune=None, alpha=245):
    m = Model(); p = lambda u, v, w, h, f: 'ember' if rune and f in FLAT and u == w // 2 and v % 3 else 5 if u in (0, w - 1) else 3.4 - abs(u - w / 2) * .3
    m.box([8 - wide, 7.6, -4], [8 + wide, 8.4, 9], tex, None, alpha, p); m.box([8 - wide * .6, 7.65, -7], [8 + wide * .6, 8.35, -4], tex, None, alpha, p); m.box([7.5, 7.7, -9], [8.5, 8.3, -7], tex, None, alpha, lambda u, v, w, h, f: 5)
    m.box([8 - wide * 2, 7.3, 9], [8 + wide * 2, 8.7, 10.4], guard, None, 255, lambda u, v, w, h, f: 4.6 if v == 0 else 2.8); m.box([7.3, 7.3, 10.4], [8.7, 8.7, 15], guard, None, 255, lambda u, v, w, h, f: 3 if v % 2 else 1.6); return m.save(P_, name)
def rune_blade(): return blade('rune_blade', 'steel', 'orange', 1.6, True)
def light_blade(): return blade('light_blade', 'gild', 'cream', 1.1)
def claw_wave():  # three furrows tearing along the ground
    m = Model()
    for x, L in ((3.6, 9), (8, 12), (12.4, 9)):
        for j in range(9):
            k = j / 8; h = 4.6 * math.sin(math.pi * min(1, .12 + k * .88)) ** .8 * (1 - k * .35); z = 12 - L * k * 1.2
            m.box([x - .45, 5.4, z - 1.5], [x + .45, 5.4 + h, z], 'horn', None, 235, lambda u, v, w, hh, f, k=k: 5 if v == 0 else 4.2 - v * .7)
        m.box([x - 1, 5, 2], [x + 1, 5.4, 13], 'sand', None, 200, lambda u, v, w, h, f: 1.6 + B(u, v // 2) * 1.4)
    return m.save(P_, 'claw_wave')
def golden_bough():
    m = Model(); g = lambda u, v, w, h, f: 5 if v == 0 or u == 0 else 3.6 + B(u, v // 2); m.box([7.5, 7.5, -6], [8.5, 8.5, 14], 'gild', None, 255, g); m.box([7, 7, -9], [9, 9, -6], 'gild', ('z', 45, C8), 255, lambda u, v, w, h, f: 5); m.box([7.6, 7.6, -11.4], [8.4, 8.4, -9], 'gild', None, 255, lambda u, v, w, h, f: 5)
    leaf = lambda u, v, w, h, f: (lambda x, y: -1 if abs(x) > math.sin(math.pi * y) * .95 else 5 if abs(x) < .2 else 3.8 - abs(x))((u + .5) / w * 2 - 1, (v + .5) / h)
    for i in range(5):
        z = -4 + i * 3.6
        for s in (-1, 1):
            o = [8, 8, z]; m.box([8 - (4.6 if s < 0 else 0), 8, z - 1.4], [8 + (4.6 if s > 0 else 0), 8.05, z + 1.4], 'gild', ('y', 45 * s, o), 235, lambda u, v, w, h, f: leaf(v, u, h, w, f), FLAT)
        o = [8, 8, z + 1.6]; m.box([8, 8, z + .2], [8.05, 12, z + 3], 'gild', ('x', -45, o), 235, leaf, ('east', 'west')); m.box([8, 4, z + .2], [8.05, 8, z + 3], 'gild', ('x', 45, o), 235, leaf, ('east', 'west'))
    return m.save(P_, 'golden_bough')
def obsidian_shard():
    m = Model(); g = lambda u, v, w, h, f: 5 if u == 0 else 3.8 if (u + v) % 5 == 0 else 1.2 + B(u // 2, v // 3, 2) * 1.6; m.box([6, 7.1, 1], [10, 8.9, 10], 'glass', ('z', 22.5, C8), 245, g); m.box([6.6, 7.3, -3], [9.2, 8.7, 1.4], 'glass', ('z', 22.5, C8), 245, g); m.box([7.3, 7.6, -6.4], [8.5, 8.4, -2.8], 'glass', ('z', 22.5, C8), 250, lambda u, v, w, h, f: 4)
    m.box([5, 7.4, 3], [7, 8.6, 8.4], 'glass', ('y', 22.5, [6, 8, 6]), 245, g); m.box([7, 7.2, 9], [9.4, 8.8, 13], 'glass', ('y', -22.5, [8, 8, 10]), 240, g); return m.save(P_, 'obsidian_shard')
def leaf_arrow():
    m = Model(); m.box([7.6, 7.6, -2], [8.4, 8.4, 14], 'leaf', None, 255, lambda u, v, w, h, f: 2.6 + (v % 4 == 0) * .8)
    leaf = lambda u, v, w, h, f: (lambda x, y: -1 if abs(x) > math.sin(math.pi * min(1, y * .9 + .05)) * (.95 - .15 * (v % 3 == 0)) else 5 if abs(x) < .16 else 3.4 - abs(x) * .8)((u + .5) / w * 2 - 1, (v + .5) / h)
    m.box([4.4, 8, -9], [11.6, 8.05, 1], 'leaf', None, 255, leaf, FLAT); m.box([8, 5.4, -8], [8.05, 10.6, 0], 'leaf', None, 255, lambda u, v, w, h, f: leaf(v, u, h, w, f), ('east', 'west'))
    for t in (45, -45): m.box([5.6, 8, 10], [10.4, 8.05, 15], 'leaf', ('z', t, C8), 255, lambda u, v, w, h, f: -1 if v < abs(u + .5 - w / 2) * .8 else 4 - v * .3, FLAT)
    return m.save(P_, 'leaf_arrow')
# ---- worn on the fist: the arm runs along y, the knuckles are at y = 3
def tight(m, name, k=.74):
    q = lambda p: [8 + (p[0] - 8) * k, (p[1] - 3.2) * (k + .04) + .2, 8 + (p[2] - 8) * k]
    m.els = [(q(f), q(t), tex, (r[0], r[1], q(r[2])) if r else None, al, pa, on) for f, t, tex, r, al, pa, on in m.els]; return m.save('item', name, HAND)
def glove(m, tex, cuff, rough=2.0, cuff_h=(11, 13.6), wide=0.4):
    s = lambda k: (lambda u, v, w, h, f: 3.6 - v * .16 + B(u // 1, v // 2, k) * rough + (v == 0) * .5 - (v == h - 1) * .8)
    m.box([4 - wide, 3.2, 4 - wide], [12 + wide, 11.4, 12 + wide], tex, None, 255, s(1)); m.box([3.4 - wide, cuff_h[0], 3.4 - wide], [12.6 + wide, cuff_h[1], 12.6 + wide], cuff, None, 255, s(2)); m.box([1.8, 5, 6], [4, 9.4, 9.6], tex, ('z', 22.5, [4, 9, 8]), 255, s(3))  # thumb
def fingers(m, tex, tip, L, tipL, w=1.0, bend=22.5, n=4):
    for i in range(n):
        x = 8 + (i - (n - 1) / 2) * 8.2 / n; l = L * (1, 1.14, 1.06, .86)[i % 4]; t = tipL * (1, 1.1, 1.05, .9)[i % 4]
        if l > 0: m.box([x - w, 3.4 - l, 7.8], [x + w, 3.8, 11.4], tex, None, 255, lambda u, v, w_, h, f, i=i: 3.4 + B(u, v // 2, i) * 1.8)
        e = lambda u, v, w_, h, f: 4.2 if u == 0 else 1.4 if u == w_ - 1 and w_ > 1 else 3.2 - v * .08
        m.box([x - w * .62, 3.4 - l - t * .55, 8.4], [x + w * .62, 3.6 - l, 10.8], tip, None, 255, e); m.box([x - w * .38, 3.4 - l - t, 8.2], [x + w * .38, 3.6 - l - t * .5, 9.8], tip, ('x', bend, [x, 3.4 - l - t * .5, 9.6]), 255, e)
def hands():
    out = []; go = lambda m, n, **k: out.append(tight(m, n + '_worn', **k))
    m = Model(); glove(m, 'leather', 'leather', 1.4); wrap = lambda u, v, w, h, f: 4.6 if v == 0 else 2 if v == h - 1 else 3.4 + B(u // 3, v)
    for y in (4.4, 7.2, 10): m.box([3.3, y, 3.3], [12.7, y + 1.5, 12.7], 'leather', None, 255, wrap)
    for i, (x, z) in enumerate(((5, 6), (8, 5.6), (11, 6), (5, 10), (8, 10.4), (11, 10))): m.box([x - .9, 2.4, z - .9], [x + .9, 3.4, z + .9], 'steel'); m.box([x - .5, .2, z - .5], [x + .5, 2.4, z + .5], 'steel', None, 255, lambda u, v, w, h, f: 5 - v)
    for y in (5, 8): 
        for x in (5.6, 10.4): m.box([x - .7, y, 12.4], [x + .7, y + 1.4, 14.6], 'steel', None, 255, lambda u, v, w, h, f: 5 - v)
    go(m, 'arena_caestus')
    m = Model(); iron = lambda k: (lambda u, v, w, h, f: 4.4 if v == 0 or u == 0 else 1.2 if u == w - 1 or v == h - 1 else 2.8 + B(u // 2, v // 2, k) * 1.6)
    m.box([3, 0, 3], [13, 10, 13], 'dark', None, 255, iron(1)); m.box([4, -1, 4], [12, 11, 12], 'dark', ('y', 45, C8), 255, iron(2)); m.box([3.4, 11, 3.4], [12.6, 13, 12.6], 'steel', None, 255, iron(3))
    for f, t in (([7.4, -6, 7.4], [8.6, 0, 8.6]), ([-2.4, 4.4, 7.4], [3, 5.6, 8.6]), ([13, 4.4, 7.4], [18.4, 5.6, 8.6]), ([7.4, 4.4, 13], [8.6, 5.6, 18.4]), ([7.4, 4.4, -2.4], [8.6, 5.6, 3])): m.box(f, t, 'steel', None, 255, lambda u, v, w, h, f_: 4.6 - B(u, v) * 1)
    for ax, sg, p in (('z', 45, (3.6, .6)), ('z', -45, (12.4, .6))): m.box([p[0] - .5, p[1] - 4, 7.5], [p[0] + .5, p[1] + 1, 8.5], 'steel', (ax, -sg, [p[0], p[1], 8]), 255)
    for p, sg in ((3.6, -45), (12.4, 45)): m.box([7.5, -3.4, p - .5], [8.5, 1.6, p + .5], 'steel', ('x', -sg, [8, .6, p]), 255)
    go(m, 'arena_star')
    m = Model(); glove(m, 'fur', 'fur', 2.8, (10.6, 14), .7); fingers(m, 'fur', 'horn', 2.2, 4.4, 1.0); go(m, 'beast_paw')
    m = Model(); glove(m, 'steel', 'dark', 1.0); m.box([4.6, 4.4, 12.2], [11.4, 10.4, 13.4], 'steel', None, 255, iron(4)); fingers(m, 'dark', 'steel', .8, 11, .9, 22.5, 3); go(m, 'hound_talons')
    m = Model(); glove(m, 'dark', 'dark', 1.6); m.box([5, 4, 12.2], [11, 11, 13.2], 'dark', None, 255, iron(5)); fingers(m, 'dark', 'steel', 2.6, 8.4, .62, 22.5, 3); go(m, 'hawk_talons')
    m = Model(); glove(m, 'redfur', 'redfur', 2.6, (10, 14.4), 1.0); fingers(m, 'redfur', 'cream', 2.4, 3.8, 1.1); go(m, 'red_bear_paw')
    m = Model(); glove(m, 'pale', 'leaf', 1.0, wide=0.1); fingers(m, 'leaf', 'leaf', 3.6, 4, .75); go(m, 'venom_hand')
    m = Model(); glove(m, 'char', 'char', 2.2, wide=0.1); fingers(m, 'char', 'madfire', 2.8, 3.6, .95); vein = lambda u, v, w, h, f: 4.6 - abs(v - h / 2) * .2 if (u * 2 + v + v // 3) % 7 == 0 else -1; m.box([3.8, 3.1, 3.8], [12.2, 11.5, 12.2], 'madfire', None, 255, vein); go(m, 'hand_of_madness')
    m = Model(); sc = lambda k: (lambda u, v, w, h, f: 3.9 if (u + v * 2 + k) % 5 == 0 else 2.7 + B(u // 2, v // 2, k) * 1.4 - (u == w - 1) * .9)
    def maw(m, skin, jaw, tooth, eye, L):  # the fist is the skull, the jaws open past the knuckles
        m.box([3.6, 2, 4], [12.4, 12, 13], skin, None, 255, sc(1)); m.box([4.2, 2 - L, 9.4], [11.8, 2.8, 12.8], skin, ('x', 22.5, [8, 2.4, 11]), 255, sc(2)); m.box([4.6, 2.6 - L * .86, 4.2], [11.4, 3, 6.2], jaw, ('x', -22.5, [8, 2.8, 5]), 255, sc(3))
        for x in (4.9, 11.1):
            m.box([x - .45, 2.4 - L * .95, 7], [x + .45, 3.4 - L * .95, 9.6], tooth, ('x', 22.5, [8, 2.4, 11]), 255, lambda u, v, w, h, f: 5 - u * .4); m.box([x - .35, 3 - L * .8, 6], [x + .35, 3.8 - L * .8, 7.8], tooth, ('x', -22.5, [8, 2.8, 5]), 255)
        for x in (3.5, 12.5): m.box([x - .4, 2.6, 9.6], [x + .4, 4.6, 11.8], eye, None, 255, lambda u, v, w, h, f: 5 if u else 3.6)
        m.box([5, 1.6, 5.8], [11, 2.2, 10.6], 'blood', None, 255, lambda u, v, w, h, f: 1.4)
    maw(m, 'scale', 'scale', 'cream', 'acid', 7.4); m.box([3.2, 11.6, 3.6], [12.8, 13.8, 13.2], 'scale', None, 255, sc(7)); m.box([7.7, -7, 7], [8.3, 2, 7.6], 'red', None, 255); go(m, 'snake_maw')
    m = Model(); maw(m, 'leather', 'leather', 'horn', 'fire', 8.4); horn = lambda u, v, w, h, f: 5 if u == 0 else 3.4 - v * .1
    for x in (4.4, 11.6): m.box([x - .9, 6, 12.4], [x + .9, 13, 14.4], 'horn', ('x', -22.5, [x, 6, 13]), 255, horn); m.box([x - .5, 12.6, 13], [x + .5, 17.4, 14.2], 'horn', ('x', -22.5, [x, 6, 13]), 255, horn)
    for y in (-3, .4, 3.8): m.box([7.6, y, 12.6], [8.4, y + 2, 14.8], 'horn', ('x', 22.5, [8, 2.4, 11]) if y < 1 else None, 255, horn)
    m.box([6.4, 0, 6.6], [9.6, 1.8, 9.6], 'fire', None, 255, lambda u, v, w, h, f: 4.6 + B(u, v)); go(m, 'joined_dragon'); return out
SECOND = [anchor, bite, black_fire, blade_whirl, blood_sigil, bramble_coil, claw_mark, cross_slash, cursed_slash, dead_lightning, dead_sun, ghost, ghost_snake, gravity_ring, headsman, lava_splash, mad_eye, meteor_rocks, mirror_cut, moon_ring,
          palisade, stardust, storm, tombstone, union_seal, bone_shard, rune_blade, light_blade, claw_wave, golden_bough, obsidian_shard, leaf_arrow]
if __name__ == '__main__':
    if '--second' in sys.argv:
        for r in [f() for f in SECOND] + [crescent('blood_crescent', 'blood')] + hands(): print(*r)
        sys.exit()
    print(*claw('feral_judgement_worn', 'violet', 'red', 'red')); print(*claw('scar_of_the_jungle_god_worn', 'wood', 'gold', 'cream'))
    for r in (light_beam(), fissure(), dead_root(), ice_peak(), molten_rock(), rebellion_banner(), star_orb(), stone_shell(), acid_pool(),
              crescent('fire_crescent', 'fire'), crescent('shadow_crescent', 'shadow'), crystal_shard()): print(*r)

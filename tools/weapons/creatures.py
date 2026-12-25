"""The six creatures the third pack's passives call: writes their textures (with a glowing layer) and CreatureShapes.java.
Model space of the game: x to the left hand, y down (24 is the ground), the creature looks to -z. python tools/weapons/creatures.py [SHEET.png]"""
import math, os, sys
import numpy as np
from PIL import Image
import fx_models3
from fx_models import B
from icons import ramp, R
HERE = os.path.dirname(os.path.abspath(__file__)); TOP = os.path.join(HERE, '..', '..', 'src')
R.update(robe='060c12 101c28 1c3040 30505c 4c7880 88b8b4', valk='3c5478 6484ac 94b4d4 c4dcf0 ecf6ff ffffff', skin='8c5c44 b88064 dcaa88 f0c8a8 ffe4cc fff6ec', hair='7c5414 b08428 dcb448 f8dc78 fff4b8 ffffff', moss='16240c 2c4414 48702 0'.replace('48702 0', '487020') + ' 70a030 a4d058 dcf498',
         lionfur='6c3c0c a06818 d09430 f0c050 ffe48c fff8d0')
def fur(tex, k=0, lo=1.4, hi=4.0): return lambda u, v, w, h, f: (tex, (hi + .5 if f == 'top' else lo if f == 'bottom' else hi - (hi - lo) * v / max(1, h - 1)) + B(u // 2, v // 2, k) * 1.5 + B(u, v, k + 5) * .6)
def lit(tex, step=4.4, k=0): return lambda u, v, w, h, f: (tex, step + B(u // 2, v // 2, k) * 1.6, 1)
def cracks(tex, glow, k=0, much=.3, base=None):
    b = base or fur(tex, k, .8, 3.4)
    def p(u, v, w, h, f):
        c = B(u // 1, v // 2, k + 21) + .5 * math.sin(u * 1.3 + v * .9 + k); return (glow, 3.4 + B(u, v, 4) * 2.4, 1) if c > .82 - much else b(u, v, w, h, f)
    return p
class Creature:
    def __init__(self, id, size=128): self.id, self.size, self.parts = id, size, []
    def part(self, name, parent, pivot, rot=(0, 0, 0)): self.parts.append((name, parent, pivot, rot, [])); return self
    def box(self, x, y, z, w, h, d, paint, front=None, grow=0.0): self.parts[-1][4].append([x, y, z, w, h, d, paint, front, grow, None]); return self
    def art(self):
        cubes = [c for p in self.parts for c in p[4]]; x = y = shelf = 0; n = self.size
        for c in sorted(cubes, key=lambda c: -(c[4] + c[5])):
            W, H = 2 * (c[3] + c[5]), c[4] + c[5]
            if x + W > n: x, y, shelf = 0, y + shelf, 0
            assert y + H <= n, (self.id, 'sheet is full'); c[9] = (x, y); x += W; shelf = max(shelf, H)
        im, gl = Image.new('RGBA', (n, n)), Image.new('RGBA', (n, n))
        for x0, y0, z0, w, h, d, paint, front, grow, (u, v) in cubes:
            for face, (a, b, fw, fh) in self.faces(u, v, w, h, d).items():
                for i in range(fw):
                    for j in range(fh):
                        r = (front(i, j) if front and face == 'front' else None) or paint(i, j, fw, fh, face)
                        if r is None: continue
                        c = ramp(r[0])[max(0, min(5, round(r[1])))]; im.putpixel((a + i, b + j), c)
                        if len(r) > 2: gl.putpixel((a + i, b + j), c)
        self.im, self.gl = im, gl; out = f'{TOP}/main/resources/assets/mod_template/textures/entity/summon'; os.makedirs(out, exist_ok=True); im.save(f'{out}/{self.id}.png'); gl.save(f'{out}/{self.id}_glow.png')
    @staticmethod
    def faces(u, v, w, h, d): return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}
    def java(self):
        f = lambda n: f'{n:g}f' if n != int(n) else f'{int(n)}'; out = [f'    static LayerDefinition {self.id}() {{', '        MeshDefinition mesh = new MeshDefinition();']
        for name, parent, pv, rot, cubes in self.parts:
            c = 'CubeListBuilder.create()' + ''.join(f"\n            .texOffs({t[0]}, {t[1]}).addBox({f(x)}, {f(y)}, {f(z)}, {w}, {h}, {d}" + (f', new CubeDeformation({g}f))' if g else ')') for x, y, z, w, h, d, _, _, g, t in cubes)
            r = [math.radians(a) for a in rot]; pose = f'PartPose.offsetAndRotation({f(pv[0])}, {f(pv[1])}, {f(pv[2])}, {r[0]:.4f}f, {r[1]:.4f}f, {r[2]:.4f}f)' if any(rot) else f'PartPose.offset({f(pv[0])}, {f(pv[1])}, {f(pv[2])})'
            out.append(f"        PartDefinition {name} = {parent or 'mesh.getRoot()'}.addOrReplaceChild(\"{name}\", {c}, {pose});")
        return '\n'.join(out + [f'        return LayerDefinition.create(mesh, {self.size}, {self.size});', '    }'])
    def picture(self, yaw=35, pitch=14, size=300, k=None):
        rot = lambda a, m: {'x': [[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]], 'y': [[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]], 'z': [[math.cos(a), -math.sin(a), 0], [math.sin(a), math.cos(a), 0], [0, 0, 1]]}[m]
        rot = (lambda q: lambda a, m: np.array(q(a, m)))(rot); at = {None: (np.eye(3), np.zeros(3))}; V = rot(math.radians(pitch), 'x') @ rot(math.radians(yaw), 'y') @ np.diag([-1.0, -1.0, 1.0]) @ np.eye(3); quads = []
        for name, parent, pv, r, cubes in self.parts:
            M0, o0 = at[parent]; M = M0 @ rot(math.radians(r[2]), 'z') @ rot(math.radians(r[1]), 'y') @ rot(math.radians(r[0]), 'x'); o = o0 + M0 @ np.array(pv, float); at[name] = (M, o)
            for x, y, z, w, h, d, _, _, g, (u, v) in cubes:
                a, b = np.array([x - g, y - g, z - g], float), np.array([x + w + g, y + h + g, z + d + g], float); F = self.faces(u, v, w, h, d)
                P = {'front': [(a[0], a[1], a[2]), (b[0], a[1], a[2]), (a[0], b[1], a[2])], 'back': [(b[0], a[1], b[2]), (a[0], a[1], b[2]), (b[0], b[1], b[2])], 'right': [(a[0], a[1], b[2]), (a[0], a[1], a[2]), (a[0], b[1], b[2])],
                     'left': [(b[0], a[1], a[2]), (b[0], a[1], b[2]), (b[0], b[1], a[2])], 'top': [(a[0], a[1], b[2]), (b[0], a[1], b[2]), (a[0], a[1], a[2])], 'bottom': [(a[0], b[1], a[2]), (b[0], b[1], a[2]), (a[0], b[1], b[2])]}
                for f, p in P.items(): quads.append((np.array([V @ (M @ np.array(q) + o) for q in p]), F[f], {'top': 1, 'bottom': .55, 'front': .92, 'back': .8}.get(f, .7)))
        A = np.concatenate([q[0] for q in quads]); lo, hi = A.min(0), A.max(0); k = k or (size - 16) / max(hi[0] - lo[0], hi[1] - lo[1]); c = (lo + hi) / 2; img = np.zeros((size, size, 4)); Z = np.full((size, size), 1e9); t = np.array(self.im, float); g_ = np.array(self.gl)
        for P, (u, v, fw, fh), sh in quads:
            X, Y, z = (P[:, 0] - c[0]) * k + size / 2, size / 2 - (P[:, 1] - c[1]) * k, P[:, 2]; eu, ev = (X[1] - X[0], Y[1] - Y[0]), (X[2] - X[0], Y[2] - Y[0]); D = eu[0] * ev[1] - eu[1] * ev[0]
            if abs(D) < .01: continue
            xs, ys = [X[0], X[1], X[2], X[1] + X[2] - X[0]], [Y[0], Y[1], Y[2], Y[1] + Y[2] - Y[0]]; x0, x1, y0, y1 = max(0, int(min(xs))), min(size, int(max(xs)) + 2), max(0, int(min(ys))), min(size, int(max(ys)) + 2)
            if x0 >= x1 or y0 >= y1: continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5); dx, dy = gx - X[0], gy - Y[0]; a, b = (dx * ev[1] - dy * ev[0]) / D, (eu[0] * dy - eu[1] * dx) / D; zz = z[0] + a * (z[1] - z[0]) + b * (z[2] - z[0]); ok = (a >= 0) & (a < 1) & (b >= 0) & (b < 1)
            tx, ty = np.clip((u + a * fw).astype(int), 0, self.size - 1), np.clip((v + b * fh).astype(int), 0, self.size - 1); px = t[ty, tx]; ok &= (px[..., 3] > 20) & (zz < Z[y0:y1, x0:x1]); s = np.where(g_[ty, tx][..., 3] > 0, 1.0, sh)[..., None]
            w_ = img[y0:y1, x0:x1]; w_[ok] = np.concatenate([(px[..., :3] * s)[ok], np.full((ok.sum(), 1), 255.)], 1); Z[y0:y1, x0:x1][ok] = zz[ok]
        return Image.fromarray(img.clip(0, 255).astype('uint8'), 'RGBA')
def face(rows, key):  # a painted front: letters from the key, dots leave the usual paint
    return lambda i, j: key.get(rows[j][i]) if j < len(rows) and i < len(rows[j]) else None
A = []
def lion():
    c = Creature('spirit_lion'); f = fur('lionfur', 1); mane = lambda k: (lambda u, v, w, h, fc: ('mane', 4.4 - v * .28 + B(u, v // 3, k) * 2 + (fc == 'top') * .6))
    c.part('root', None, (0, 0, 0)).part('body', 'root', (0, 12, 2)).box(-4, -4, -9, 8, 9, 18, f).box(-4.5, -4.5, -9.5, 9, 10, 7, fur('lionfur', 2, 1.8, 4.4)).box(-1, -5.4, -2, 2, 2, 11, lit('spirit', 4))
    c.part('head', 'root', (0, 9, -7)).box(-3.5, -4, -7, 7, 7, 7, fur('lionfur', 3, 2.4, 4.6), face(['.......', '.......', '.e...e.', '.w...w.', '...n...', '..www..'], {'e': ('holy', 5, 1), 'w': ('spirit', 4.6), 'n': ('brim', 0)})).box(-2, -.5, -10, 4, 2, 4, fur('lionfur', 4, 3, 5), face(['.nn.', 'wwww'], {'n': ('brim', 0), 'w': ('spirit', 5)})).box(-3.5, -6, -4, 2, 2, 1, fur('lionfur', 5)).box(1.5, -6, -4, 2, 2, 1, fur('lionfur', 5)).box(-6, -6.6, -2.4, 12, 13, 4, mane(1)).box(-5, -5.6, 1, 10, 11, 4, mane(2)).box(-7, -4.4, -1.4, 14, 9, 3, mane(3))
    c.part('jaw', 'head', (0, 1.5, -5)).box(-1.5, 0, -4.4, 3, 1, 4, fur('lionfur', 6, 2, 4), face(['wnw'], {'w': ('holy', 5), 'n': ('brim', 1)}))
    for n, x, z in (('right_front_leg', -2.8, -5), ('left_front_leg', 2.8, -5), ('right_hind_leg', -2.8, 9), ('left_hind_leg', 2.8, 9)): c.part(n, 'root', (x, 14, z)).box(-1.5, 0, -1.5, 3, 8, 3, fur('lionfur', 7)).box(-2, 8, -2.6, 4, 2, 5, fur('lionfur', 8, 2.4, 4.6), face(['....', 'wnwn'], {'w': ('holy', 5), 'n': ('lionfur', 0)}))
    c.part('tail', 'root', (0, 9, 10), (38, 0, 0)).box(-.5, 0, -.5, 1, 9, 1, f).box(-1.5, 8, -1.5, 3, 4, 3, mane(4)); return c
def golem():
    c = Creature('ember_golem'); s = cracks('char', 'fire', 1, .16); s2 = cracks('rock', 'fire', 5, .1)
    c.part('root', None, (0, 0, 0)).part('body', 'root', (0, 12, 0)).box(-6, -11, -3.5, 12, 8, 7, s).box(-4.5, -3, -3, 9, 5, 6, s2).box(-2, -9, -4.2, 4, 4, 1, lit('fire', 4.6)).box(-8, -13, -3, 5, 4, 6, fur('rock', 3, 1.4, 4)).box(3, -13, -3, 5, 4, 6, fur('rock', 4, 1.4, 4))
    for i, (x, z) in enumerate(((-6, 1), (4, 1.4), (-1, 3))): c.box(x, -16 + i, z, 2, 5, 2, lambda u, v, w, h, f: ('fire', 1.6 + v * .8, 1))
    c.part('head', 'body', (0, -11, -1)).box(-3, -6, -4, 6, 6, 6, cracks('char', 'fire', 8, .06), face(['......', '.nnnn.', 'neenee'[:6], '......', '.fnnf.'], {'n': ('char', 0), 'e': ('holy', 4.6, 1), 'f': ('fire', 4.4, 1)})).box(-3.5, -7, -4.5, 7, 2, 4, fur('rock', 6, 2, 4)).box(-2, -9.4, -2.4, 4, 3, 3, lambda u, v, w, h, f: ('fire', 2 + v, 1))
    for n, x in (('right_arm', -1), ('left_arm', 1)): c.part(n, 'body', (7.4 * x, -10, 0)).box(-2 if x > 0 else -2, -1, -2, 4, 8, 4, s2).box(-3, 7, -3, 6, 7, 6, cracks('char', 'fire', 9 + x, .2)).box(-2, 13.2, -2, 4, 1, 4, lit('fire', 4))
    for n, x in (('right_leg', -3), ('left_leg', 3)): c.part(n, 'root', (x, 14, 0)).box(-2, 0, -2, 4, 6, 4, s2).box(-2.5, 6, -3, 5, 4, 6, cracks('char', 'fire', 12, .1))
    return c
def guardian():
    c = Creature('root_guardian'); b = lambda k: (lambda u, v, w, h, f: ('bark', 2.6 + B(u, v // 4, k) * 2.6 + (u % 3 == 0) * .8 + (f == 'top') * .8)); mo = fur('moss', 2, 1.4, 4.2); leaf = lambda k: (lambda u, v, w, h, f: None if B(u, v, k) > .28 else ('moss', 3.2 + B(u // 2, v // 2, k + 2) * 3))
    c.part('root', None, (0, 0, 0)).part('body', 'root', (0, 13, 0)).box(-5, -14, -3.5, 10, 15, 7, b(1), face(['..........'] * 5 + ['....gg....', '...gggg...', '...gggg...', '....gg....'], {'g': ('amber', 4.6, 1)})).box(-6, -15, -4.4, 12, 4, 9, mo).box(-5.6, -11, -4, 3, 5, 1, leaf(3)).box(3, -11, 3.2, 3, 6, 1, leaf(4))
    c.part('head', 'body', (0, -14, -2)).box(-3.5, -7, -4, 7, 7, 7, b(5), face(['.......', '.......', '.ee.ee.', '.e...e.', '...n...', '..nnn..'], {'e': ('amber', 5, 1), 'n': ('bark', 0)})).box(-4, -8, -4.4, 8, 3, 8, mo).box(-1, -3.4, -5.4, 2, 2, 2, b(6))
    for i, (x, r) in enumerate(((-3, -28), (3, 28))): c.part(f'antler_{i}', 'head', (x, -7, 0), (0, 0, r)).box(-.5, -8, -.5, 1, 8, 1, b(7)).box(-3 if x < 0 else .5, -6, -.5, 3, 1, 1, b(8)).box(-2.5, -10, -1.5, 5, 4, 3, leaf(9))
    for n, x in (('right_arm', -1), ('left_arm', 1)): c.part(n, 'body', (6.6 * x, -12, 0)).box(-1.5, -1, -1.5, 3, 11, 3, b(10)).box(-2.5, 9, -2.5, 5, 7, 5, b(11 + x)).box(-2.9, 8.4, -2.9, 6, 3, 6, leaf(12)).box(-2, 16, -2, 1, 2, 1, b(3)).box(1, 16, -2, 1, 2, 1, b(3)).box(-.5, 16, 1, 1, 2, 1, b(3))
    for n, x in (('right_leg', -3), ('left_leg', 3)): c.part(n, 'root', (x, 14, 0)).box(-2, 0, -2, 4, 10, 4, b(13)).box(-3, 8, -4, 6, 2, 7, b(14))
    return c
def shade():
    c = Creature('soul_shade'); robe = lambda k: (lambda u, v, w, h, f: None if h > 8 and v > h - 5 and B(u // 2, 0, k) * 6 + (v - h + 5) > 2.4 else ('robe', 3.4 - v * 2.2 / h + B(u, v // 5, k) * 1.8 + (f == 'top')))
    c.part('root', None, (0, 0, 0)).part('body', 'root', (0, 10, 0)).box(-4, -6, -2.5, 8, 9, 5, robe(1), face(['...bb...', '..b..b..', '...bb...', '..b..b..', '...bb...'], {'b': ('bone', 4)})).box(-5, -7, -3, 10, 3, 6, robe(2)).box(-1.5, -5.4, -3, 3, 3, 1, lit('soul', 4))
    c.part('robe', 'body', (0, 2, 0)).box(-4.5, 0, -3, 9, 11, 6, robe(3)).box(-3.5, 1, -2, 7, 12, 4, lambda u, v, w, h, f: None if v > h - 6 and B(u, 1, 4) * 8 + (v - h + 6) > 2 else ('soul', 1.4 + v * .16 + B(u, v // 3, 6), 1))
    c.part('head', 'body', (0, -7, 0)).box(-3, -7, -3.4, 6, 7, 6, fur('bone', 3, 2.4, 4.4), face(['......', '......', 'nnnnnn', 'nennen', 'nn..nn', '..nn..', '.b.b.b'], {'n': ('robe', 0), 'e': ('soul', 5, 1), 'b': ('robe', .4)})).box(-4, -8, -4, 8, 8, 8, lambda u, v, w, h, f: None if f == 'front' and 1 <= u <= 6 and v >= 2 or f == 'bottom' else robe(5)(u, v, w, h, f), grow=.1)
    for i, x in enumerate((-3, 0, 3)): c.box(x - .5, -11 + abs(x) * .4, -1, 1, 4, 2, lambda u, v, w, h, f: ('soul', 2 + v, 1))
    for n, x in (('right_arm', -1), ('left_arm', 1)): c.part(n, 'body', (5 * x, -5, 0), (-35, 0, 0)).box(-1.5, -1, -1.5, 3, 8, 3, robe(6)).box(-2, 4, -2, 4, 5, 4, robe(7)).box(-1, 8, -1, 2, 3, 2, fur('bone', 4, 2.6, 4.4))
    c.part('staff', 'right_arm', (0, 10, 0), (35, 0, 0)).box(-.5, -9, -.5, 1, 20, 1, fur('bark', 3, 2, 4)).box(-2, -13, -2, 4, 4, 4, fur('bone', 6, 2.4, 4.6), face(['....', 'e..e', '.nn.'], {'e': ('soul', 5, 1), 'n': ('robe', 0)})).box(-1, -16, -1, 2, 3, 2, lit('soul', 4)); return c
def valkyrie():
    c = Creature('valkyrie_spirit'); ar = lambda k: (lambda u, v, w, h, f: ('hair', 3.6) if v == h - 1 and h > 3 else ('valk', 4 - v * 2 / h + B(u // 2, v // 2, k) * 1.2 + (u == 0) * .6)); cloth_ = lambda k: (lambda u, v, w, h, f: None if v > h - 4 and B(u // 2, 0, k) * 5 + (v - h + 4) > 1.8 else ('wing', 4 - v * 1.8 / h - (u % 3 == 0) * .7 + B(u, v // 4, k)))
    c.part('root', None, (0, 0, 0)).part('body', 'root', (0, 8, 0)).box(-3.5, -4, -2, 7, 8, 4, ar(1), face(['...hh..', '.......', '..hgh..', '..ggg..', '..hgh..'], {'h': ('hair', 4), 'g': ('pearl', 4.4, 1)})).box(-4, 3, -2.5, 8, 2, 5, fur('hair', 2, 2, 4))
    c.part('robe', 'body', (0, 5, 0)).box(-4, 0, -2.5, 8, 11, 5, cloth_(3)).box(-3, 0, -1.5, 6, 13, 3, lambda u, v, w, h, f: None if v > h - 5 and B(u, 3, 8) * 6 + (v - h + 5) > 2 else ('pearl', 4 - v * .12, 1))
    c.part('head', 'body', (0, -4, 0)).box(-3, -7, -3, 6, 7, 6, fur('skin', 3, 3, 4), face(['......', '......', 'hhhhhh', '.e..e.', '......', '..nn..'], {'h': ('valk', 4.4), 'e': ('pearl', 4, 1), 'n': ('skin', 1.4)})).box(-3.4, -7.4, -3.4, 7, 4, 7, ar(4), face(['..hhh..', 'hhhghhh'], {'h': ('hair', 3.6), 'g': ('pearl', 4, 1)})).box(-3, -4, 1.4, 6, 9, 2, lambda u, v, w, h, f: ('hair', 4 - v * .25 + B(u, v // 3) * 1.4))
    for x in (-1, 1): c.box(3.2 if x > 0 else -4.2, -10, -1, 1, 5, 3, lambda u, v, w, h, f: ('wing', 5 - v * .4))
    for n, x in (('right_arm', -1), ('left_arm', 1)): c.part(n, 'body', (4.6 * x, -3, 0)).box(-1.5, -1, -1.5, 3, 4, 3, ar(5)).box(-1, 3, -1, 2, 6, 2, fur('skin', 5, 3, 4)).box(-1.5, 5, -1.5, 3, 3, 3, fur('hair', 6, 2, 4))
    c.part('staff', 'right_arm', (0, 8, 0), (80, 0, 0)).box(-.5, -9, -.5, 1, 24, 1, fur('hair', 3, 2, 4)).box(-1.5, -14, -.5, 3, 5, 1, lit('pearl', 4.6)).box(-.5, -16, -.5, 1, 2, 1, lit('pearl', 5))
    for n, x in (('right_wing', -1), ('left_wing', 1)):
        c.part(n, 'body', (1.6 * x, -2, 2), (0, -22 * x, 0)); s = lambda a, b: a if x > 0 else -a - b
        for i, (L, y, h) in enumerate(((12, -8, 4), (16, -4, 4), (13, 0, 4), (9, 4, 3))): c.box(s(0, L), y, i * .3, L, h, 1, lambda u, v, w, h_, f, i=i, x=x: None if f in ('front', 'back') and v == h_ - 1 and (u + i) % 3 == 0 else ('wing', 4.8 - v * .6 - (u % 3 == 0) * .8 + B(u, i)) if v else ('wing', 5, 1))
    return c
def serpent():
    c = Creature('tide_serpent'); belly = lambda k: (lambda u, v, w, h, f: ('pearl', 3.6 - (v % 3 == 2) * 1.4 + B(u, v, k)) if f == 'front' and 1 < u < w - 2 else ('sea', (4.2 if (u + v * 2) % 5 == 0 else 2.2 + (u == 0) + B(u // 2, v // 2, k) * 1.4) + (f == 'top'))); fin = lambda k: (lambda u, v, w, h, f: None if (v if f in ('left', 'right') else 0) % 3 == 0 and (u < 2) else ('sea', 4.6 - u * .3 + B(u, v, k), 1))
    c.part('root', None, (0, 24, 0)).box(-7, -2, -7, 14, 2, 14, lambda u, v, w, h, f: None if f == 'top' and math.hypot(u - 6.5, v - 6.5) > 7 + B(u, v) else ('pearl', 3.6 + B(u, v) * 3) if B(u // 2, v, 3) > -.1 else ('sea', 3.4))
    c.part('body', 'root', (0, 0, 1), (-14, 0, 0)).box(-4.5, -13, -4, 9, 13, 8, belly(1)).box(-.5, -12, 4, 1, 10, 3, fin(1))
    c.part('neck', 'body', (0, -12, 0), (22, 0, 0)).box(-4, -12, -3.5, 8, 13, 7, belly(2)).box(-.5, -11, 3.5, 1, 10, 3, fin(2))
    c.part('throat', 'neck', (0, -11, 0), (12, 0, 0)).box(-3, -9, -3, 6, 10, 6, belly(3)).box(-.5, -8, 3, 1, 8, 3, fin(3))
    c.part('head', 'throat', (0, -8, 0), (-14, 0, 0)).box(-4, -6, -8, 8, 5, 11, lambda u, v, w, h, f: ('sea', 4 - v * .4 + B(u // 2, v // 2, 7) * 1.6), face(['........', '.ee..ee.', '........', '..n..n..', 'w.w..w.w'], {'e': ('bolt', 4, 1), 'n': ('sea', 0), 'w': ('pearl', 5)})).box(-3, -7, -2, 6, 1, 6, fur('sea', 6, 1, 3)).box(-.5, -11, -2, 1, 5, 7, fin(4))
    for x in (-1, 1): c.box(4 if x > 0 else -5, -7, -4.6, 1, 3, 3, lit('bolt', 3.4)).box(4 if x > 0 else -10, -6, 0, 6, 6, 1, lambda u, v, w, h, f: None if f in ('front', 'back') and (u + v) > 9 else ('sea', 4.6 - (u % 2) * 1.6 + B(u, v), 1))
    c.part('jaw', 'head', (0, -1.4, 1), (16, 0, 0)).box(-3.5, 0, -8, 7, 2, 9, belly(5), face(['w.w.w.w'], {'w': ('pearl', 5)})); return c
MAKE = [lion, golem, guardian, shade, valkyrie, serpent]
if __name__ == '__main__':
    A = [f() for f in MAKE]
    for c in A: c.art()
    code = '''package com.example.mod_template.client.weapon;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The bodies of the summoned creatures. Written by tools/weapons/creatures.py together with their textures. */
@SuppressWarnings("unused")
final class CreatureShapes {
    private CreatureShapes() {
    }

''' + '\n\n'.join(c.java() for c in A) + '\n}\n'
    open(f'{TOP}/client/java/com/example/mod_template/client/weapon/CreatureShapes.java', 'w', encoding='utf8', newline='\n').write(code)
    if len(sys.argv) > 1:
        s = Image.new('RGB', (6 * 300, 600), (66, 66, 76))
        for i, c in enumerate(A):
            for j, y in enumerate((35, 180 + 35)): p = c.picture(y); s.paste(p, (i * 300, j * 300), p)
        s.save(sys.argv[1])
    print([c.id for c in A])

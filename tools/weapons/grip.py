"""Where the hand holds each flat weapon: finds the handle on the picture and writes it into the model's display."""
import json, math, os, sys
sys.dont_write_bytecode = True
import catalog as C
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template')
THIRD, FIRST = 'thirdperson_righthand', 'firstperson_righthand'
# The fist, in the pixels of the display: where a vanilla sword (and every RPG Series weapon) has its handle.
FIST = {THIRD: (0.0, -1.33, 1.44), FIRST: (1.13, -0.87, -0.35)}
VANILLA = {THIRD: {'rotation': [0, -90, 55], 'translation': [0, 4, 0.5], 'scale': [0.85] * 3},
           FIRST: {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68] * 3}}
# How far above the pommel the hand sits, along the diagonal, in pixels of a 32x32 picture.
ABOVE = {'claymore': 4.5, 'sword': 4.5, 'dagger': 3.5, 'sickle': 4.0, 'spear': 7.5, 'glaive': 7.5, 'scythe': 7.5, 'battlestaff': 8.5,
         'staff': 8.5, 'heal_staff': 8.5, 'double_axe': 10.0}
# In first person the RPG Series shows every big weapon from the same height, only the small ones by the handle.
SMALL, HEIGHT = ('dagger', 'sickle'), 11.6
# Handles the search cannot tell from a guard, a loop or a blade: x and y from the lower left corner.
BY_HAND = {'black_steel_twins': (16, 16), 'rusty_anchor': (11.5, 11.5), 'lava_candlestick': (5.5, 5.5), 'thorn_vine': (7, 7), 'duelist_dirk': (6, 7.5),
           'rune_sickle': (6.5, 9.5), 'arena_butcher': (6.5, 7.5), 'ornate_blade': (8, 5.5)}

def load(id):
    return json.load(open(f'{ROOT}/models/item/{id}.json', encoding='utf8'))

def base(id):
    """The display of the whole line of parents, the nearest first; the weapon's own is what this file writes."""
    shown, m = {}, load(id)
    while str(m.get('parent', '')).startswith('mod_template:'):
        m = load(m['parent'].split('item/', 1)[1]); shown = {**m.get('display', {}), **shown}
    return shown

def matrix(d):
    a, b, c = (math.radians(v) for v in d['rotation'])
    mul = lambda p, q: [[sum(p[i][k] * q[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    x = [[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]]
    y = [[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]]
    z = [[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]]
    m = mul(mul(x, y), z); return [[m[i][j] * d['scale'][j] for j in range(3)] for i in range(3)]

def grip(id, typ):
    """The middle of the handle, x and y from the lower left corner, 0..32."""
    if id in BY_HAND: return BY_HAND[id]
    im = Image.open(f'{ROOT}/textures/item/weapon/{id}.png').convert('RGBA'); w, h = im.size; k = 32 / w
    dots = [((x + .5) * k, (h - y - .5) * k) for x in range(w) for y in range(h) if im.getpixel((x, y))[3] > 100]
    low = min((x + y) / 2 for x, y in dots); at = low + ABOVE[typ]
    near = sorted(((x, y) for x, y in dots if abs((x + y) / 2 - at) <= 1.1), key=lambda p: p[0] - p[1])
    foot = [x - y for x, y in dots if (x + y) / 2 <= low + 1]; foot = sum(foot) / len(foot); parts = [[near[0]]]
    for d in near[1:]:  # a scythe's blade or the far side of a loop can lie on the same line: keep the part above the pommel
        if (d[0] - d[1]) - (parts[-1][-1][0] - parts[-1][-1][1]) > 2.5: parts.append([])
        parts[-1].append(d)
    near = min(parts, key=lambda q: min(abs(x - y - foot) for x, y in q))
    return sum(x for x, y in near) / len(near), sum(y for x, y in near) / len(near)

def display(id, typ):
    x, y = grip(id, typ); shown = {**VANILLA, **{k: v for k, v in base(id).items() if k in VANILLA}}; out = {}
    for view in (THIRD, FIRST):
        d = shown[view]; up = 0 if view == THIRD or typ in SMALL else HEIGHT - (x + y) / 2; m = matrix(d)
        p = ((x + up) / 32 - .5, (y + up) / 32 - .5, 0)
        t = [round(FIST[view][i] - 16 * sum(m[i][j] * p[j] for j in range(3)), 2) + 0.0 for i in range(3)]
        t[0] = d['translation'][0]
        out[view] = {'rotation': d['rotation'], 'translation': t, 'scale': d['scale']}
        r = d['rotation']; out[view.replace('right', 'left')] = {'rotation': [r[0], -r[1], -r[2]], 'translation': t, 'scale': d['scale']}
    return out

# A bow lies across the hand: how far its handle is from where a vanilla bow has it, x and y in pixels of the picture.
BOWS = {'outlaw_bow': (11.2, 19.6), 'bone_bow': (9.5, 18.0), 'red_bough_bow': (11.0, 19.5)}; VANILLA_BOW = (15.0, 18.1)

def bow(id):
    shown, out = base(id), {}
    for view, side in ((THIRD, 1), (THIRD.replace('right', 'left'), -1)):
        d = shown[view]; r, t = d['rotation'], d['translation']; m = matrix({**d, 'rotation': [r[0], side * r[1], side * r[2]]})
        p = [(VANILLA_BOW[i] - BOWS[id][i]) / 2 for i in (0, 1)]; by = [m[i][0] * p[0] + m[i][1] * p[1] for i in range(3)]
        out[view] = {'rotation': r, 'translation': [round(t[0] + side * by[0], 2), round(t[1] + by[1], 2), round(t[2] + by[2], 2)], 'scale': d['scale']}
    return out

def held():
    import weapon_gen as G
    for id, pic, typ, *_ in [*G.rows(), *G.rows2(), *G.rows3()]:
        if typ in ABOVE and str(load(id).get('parent', '')).startswith('mod_template:item/weapon_base/'): yield id, typ

def write():
    n = 0
    for id, typ in [*held(), *((b, 'short_bow') for b in BOWS)]:
        m = load(id); m['display'] = bow(id) if id in BOWS else display(id, typ); n += 1
        with open(f'{ROOT}/models/item/{id}.json', 'w', encoding='utf8', newline='\n') as f: json.dump(m, f, indent=2, ensure_ascii=False); f.write('\n')
    print('weapons with their own grip', n)

if __name__ == '__main__': write()

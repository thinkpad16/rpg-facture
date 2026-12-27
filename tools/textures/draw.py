"""Draws 16x16 pictures from rows of letters. A letter is a material: the light falls from the top left, every shape gets
a dark outline of its own colour. Upper case is a glint, 'x' a dark line, '.' nothing. A row of 8 is mirrored."""
from PIL import Image

RAMP = {  # outline, shadow, middle, light, glint
    'gold': '4a2a08 a8690f e0a22a fcd75f fff7c4', 'wood': '2b190c 6b431f 96632f bf8b4a e2b878', 'iron': '22262f 5c6470 8c95a3 bcc4cf eef2f6',
    'dark': '121219 2e2f3a 474955 6a6d7b a3a7b5', 'stone': '2a2724 5d5852 837c73 aaa398 d6d0c4', 'paper': '4c3517 b28f5a dcc08a f3e2b4 fffbe6',
    'glass': '2f4456 8fb2c6 c1dce8 e6f5fa ffffff', 'red': '3f0a10 8f1c24 cf3338 f2685c ffc9b8', 'green': '12300f 2f6a24 4f9a37 86cc55 d6f59a',
    'blue': '0f1e4a 2448a8 3f7be0 7db8fb dcf0ff', 'violet': '260e42 5b2a9c 8a4bd8 bd8af7 f0dcff', 'cyan': '0b3a4a 1b7f98 35b8cc 86ecec e8ffff',
    'orange': '451405 a8390c ea6d1a ffab3d ffeaa0', 'rose': '431026 a83868 e0669a f8a3c4 ffe4ef', 'white': '3a4050 a9b3c6 d5dce8 f2f6fb ffffff',
    'brown': '24140a 4e2f18 73492a 9c6b42 c99a6c', 'bronze': '33200c 7d5424 ae7c38 d6a75a f7dda0', 'teal': '08332f 14806f 2cc0a2 7df0cf e2fff4',
    'star': '14183e 34489c 5f86e6 a3cdfd ffffff', 'coal': '0f0a0c 2a1a1e 45292e 6b3d40 a86a5c', 'lime': '1f3a08 5a8a14 90c42a c8ec5c f6ffc0',
    'soil': '1f120a 3f2616 5f3b22 805434 aa7a50', 'sand': '4e3a1a a88748 d3b56e efd99c fff6d4', 'flame': '5a1a04 d8560c ff9420 ffd046 fffbd0',
}
RAMP = {k: [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in v.split()] for k, v in RAMP.items()}


def ramp_of(name):
    return RAMP[name] if name in RAMP else [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in name.split('/')]


def parse(rows):
    rows = rows.split() if isinstance(rows, str) else rows
    out = {}
    top = (16 - len(rows)) // 2
    for y, r in enumerate(rows):
        r = r + r[::-1] if len(r) == 8 else r
        left = 0 if len(r) == 16 else (16 - len(r)) // 2
        for x, c in enumerate(r):
            if c != '.':
                out[x + left, y + top] = c
    return out


def draw(rows, mats, outline=None):
    """mats: 'a=gold b=wood+1' (+1 a tone lighter, -1 darker, ! flat, * without its own shadow, ~ flat and without an outline)."""
    cells = parse(rows)
    m = {}
    for part in mats.split():
        k, v = part.split('=')
        flat = v[-1] if v[-1] in '!*~' else ''
        v = v.rstrip('!*~')
        shift = int(v[-2:]) if v[-2] in '+-' else 0
        m[k] = (ramp_of(v[:-2] if shift else v), shift, flat)
    img = Image.new('RGBA', (16, 16))
    box = {}
    for (x, y), c in cells.items():
        b = box.setdefault(c.lower(), [x, y, x, y])
        b[:] = [min(b[0], x), min(b[1], y), max(b[2], x), max(b[3], y)]
    same = lambda x, y, c: cells.get((x, y), '.').lower() == c
    for (x, y), c in cells.items():
        k = c.lower()
        if c == 'x':
            near = [cells[p].lower() for p in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)) if cells.get(p, 'x') != 'x']
            img.putpixel((x, y), (m[near[0]] if near else next(iter(m.values())))[0][0])
            continue
        ramp, shift, flat = m[k]
        if c.isupper():
            tone = 4
        elif flat in ('!', '~'):
            tone = 2 + shift
        else:
            light = (not same(x, y - 1, k)) + (not same(x - 1, y, k))
            shade = (not same(x, y + 1, k)) + (not same(x + 1, y, k))
            b = box[k]
            s = (x - (b[0] + b[2]) / 2) / max(b[2] - b[0], 1) + (y - (b[1] + b[3]) / 2) / max(b[3] - b[1], 1)
            tone = 3 if light > shade else 1 if shade > light else 3 if s < -.14 else 1 if s > .14 else 2
            if flat == '*' and tone == 1:
                tone = 2
            tone = max(1, min(4, tone + shift))
        img.putpixel((x, y), ramp[tone])
    for (x, y), c in cells.items():
        if c == 'x' or m[c.lower()][2] == '~':
            continue
        for p in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= p[0] < 16 and 0 <= p[1] < 16 and p not in cells:
                img.putpixel(p, RAMP[outline][0] if outline else m[c.lower()][0][0])
    return img


def tones(rows, ramp, accent=None):
    """Rows of ready tones: 0-4 of the ramp, a-e of the accent."""
    first, second = ([tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in r.split()] for r in (ramp, accent or ramp))
    img = Image.new('RGBA', (16, 16))
    for (x, y), c in parse(rows).items():
        img.putpixel((x, y), first[int(c)] if c.isdigit() else second['abcde'.index(c)])
    return img

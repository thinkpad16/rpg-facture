"""The quest things' 16x16 pictures: a few shapes, shaded from the top left and outlined, in many colours."""
import json
import os
from PIL import Image

RAMP = {  # dark outline, shadow, middle, light, glint
    'iron': '23262e 5b6270 8d96a6 c3cad4 f3f7fb', 'copper': '3a1a10 8c4526 c76f3f eb9f66 ffd9ac', 'ember': '3d0f0a a52f12 ea6a1c ffb03a fff0a0',
    'old': '3b2a17 a58457 d3b780 ecd9a8 fff7dc', 'dark': '14141c 34343f 54545f 7f808c b9bcc8', 'star': '1d1840 4c4aa6 7f8ff0 b8d8ff ffffff',
    'violet': '25103a 6b349c a05fd6 d09bf5 f8e4ff', 'silver': '2b3040 78849c aebbd0 dce6f2 ffffff', 'green': '10260f 2f6b2a 57a344 97d36b e2f8b8',
    'gold': '40250a a4691a e0a62e fbd768 fff8c8', 'grey': '222428 565a60 81868c acb1b6 dfe3e6', 'rose': '3d1020 a8446a de7d9a f9b6c4 fff0f2',
    'brown': '24140a 5f3a1f 8f5f36 bd8d5a e8c898', 'bronze': '2f1b0a 7c5120 b18036 dcb163 fbe6ab', 'brass': '38270a 94701d cfa638 f1d571 fffbd0',
    'crystal': '0f2c3d 2f86a8 63c3dd aeeaf5 f6ffff', 'stone': '25231f 645f56 8f897d b8b2a5 e2ddd2', 'straw': '3e2c0c a27c25 d6b144 f2d97c fff6c4',
    'red': '360a0c 93222a d2434a f38579 ffd9c9', 'wood': '2a180c 704824 a06f3b cc9d63 f2d3a0',
}
RAMP = {k: [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in v.split()] for k, v in RAMP.items()}


class Shape:
    """Cells of a tone: 1 shadow … 4 glint; letters a–d the same in the second colour."""

    def __init__(self):
        self.c = {}

    def dot(self, x, y, t=2):
        if 0 <= x < 16 and 0 <= y < 16:
            self.c[x, y] = t
        return self

    def rect(self, x0, y0, x1, y1, t=2):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                self.dot(x, y, t)
        return self

    def line(self, x0, y0, x1, y1, t=2, w=1):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)
            for d in range(w):
                self.dot(x + d, y, t)
        return self

    def ball(self, cx, cy, rx, ry, t=None, hole=0):
        for x in range(16):
            for y in range(16):
                dx, dy = (x - cx) / rx, (y - cy) / ry
                r = dx * dx + dy * dy
                if r <= 1 and (not hole or ((x - cx) / (rx - hole)) ** 2 + ((y - cy) / (ry - hole)) ** 2 > 1):
                    s = dx + dy
                    self.dot(x, y, t if t is not None else 1 if s > .55 else 3 if s < -.55 else 2)
        return self

    def rub(self, *cells):
        for p in cells:
            self.c.pop(p, None)
        return self


def poly(rows, x0=0, y0=0):
    """A shape drawn by hand: '.' nothing, 1-4 and a-d tones."""
    s = Shape()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '.':
                s.dot(x0 + x, y0 + y, int(ch) if ch.isdigit() else ch)
    return s


S = Shape
SHAPES = {
    'poker': lambda: S().line(3, 13, 11, 5, 2, 2).line(3, 13, 11, 5, 3).line(11, 5, 13, 3, 3, 2).line(13, 6, 14, 7, 2).ball(3, 12.5, 1.9, 1.9, 'b').dot(2, 12, 'c'),
    'horn': lambda: poly(['..........333', '.......333224', '....33322.224', '..3332222.214', '.33222222.211', '.3222.....111', '.322.........', '..32.........', '..211........'], 1, 4),
    'jar': lambda: S().rect(6, 2, 10, 3, 'b').rect(6, 2, 7, 2, 'c').ball(8, 9.5, 4.6, 5).ball(8, 10, 2, 2.6, 4).dot(8, 6, 3).dot(5, 7, 4).dot(5, 8, 4),
    'letter': lambda: poly(['..333333333..', '..322222223..', '..3a2aaa223..', '..322222221..', '..3aaa2a221..', '..322222221..', '..3a2aa2211..', '..32222221...', '...2221.111..', '....1....1...'], 1, 3),
    'hammer': lambda: S().line(4, 14, 10, 6, 'b', 2).line(4, 14, 10, 6, 'c').line(6, 3, 12, 8, 2, 3).line(6, 2, 13, 7, 3, 2).line(6, 5, 11, 9, 1, 2).dot(7, 2, 4),
    'nail': lambda: S().line(5, 4, 9, 8, 2, 2).line(9, 8, 10, 12, 2, 2).dot(10, 13, 1).line(5, 4, 9, 8, 3).line(3, 5, 7, 2, 3, 2).line(4, 6, 8, 3, 1).dot(5, 3, 4),
    'gem': lambda: poly(['....33333...', '...3344332..', '..334433222.', '.33333222221', '.23332222211', '..233222211.', '...2322211..', '....22211...', '.....211....', '......1.....'], 2, 3),
    'blade': lambda: S().line(13, 2, 6, 9, 2, 2).line(12, 2, 5, 9, 3).line(4, 8, 8, 12, 'b', 1).line(4, 9, 7, 12, 'c', 1).line(4, 11, 2, 13, 'a', 2).dot(13, 2, 4).dot(10, 4, 4).dot(8, 7, 4),
    'ring': lambda: S().ball(8, 9.5, 4.9, 4.9, None, 2).ball(8, 3.5, 1.9, 1.9, 'c').dot(7, 3, 'd'),
    'flask': lambda: S().rect(7, 2, 9, 6, 3).rect(6, 1, 10, 2, 'b').ball(8, 10.5, 4.7, 4.2, 2).rect(4, 8, 12, 8, 3).ball(8, 11, 3.9, 3, None).dot(6, 10, 4).dot(5, 11, 4).dot(9, 12, 4),
    'flower': lambda: S().line(8, 9, 7, 14, 'b', 1).dot(9, 12, 'c').dot(10, 11, 'c').ball(8, 3.5, 1.9, 1.9, 3).ball(4.6, 6, 1.9, 1.9, 2).ball(11.4, 6, 1.9, 1.9, 2).ball(6, 9, 1.9, 1.9, 1).ball(10, 9, 1.9, 1.9, 1).ball(8, 6.5, 1.8, 1.8, 'd').dot(7, 3, 4),
    'crown': lambda: poly(['3....33....3', '33..3443..32', '323.3322.321', '322332223221', '322222222221', '3a22dd22a221', '322222222211', '111111111111'], 2, 4),
    'whistle': lambda: S().line(3, 12, 12, 3, 2, 2).line(3, 11, 11, 3, 3).line(4, 13, 13, 4, 1).dot(6, 9, 'a').dot(8, 7, 'a').dot(10, 5, 'a').line(4, 9, 7, 12, 'c').dot(12, 3, 4),
    'cloth': lambda: poly(['..333....333', '.3322333322.', '.322222222..', '.32222a221..', '..3222a221..', '..322a2221..', '..32222221..', '...3222211..', '...3211121..', '....11..11..'], 2, 3),
    'bell': lambda: poly(['.....33.....', '.....32.....', '....3322....', '...334222...', '...334221...', '...334221...', '..33422221..', '..33422221..', '.3332222211.', '.1111111111.', '.....bb.....'], 2, 2),
    'feather': lambda: S().line(3, 14, 12, 4, 'c').line(6, 9, 12, 2, 3, 2).line(7, 10, 13, 3, 2, 2).line(6, 7, 11, 2, 2).line(8, 11, 13, 6, 1).dot(5, 10, 3).dot(5, 9, 2).dot(12, 2, 4).dot(9, 7, 'c').dot(10, 6, 'c'),
    'seed': lambda: S().ball(8, 9.5, 3.6, 4.4).rect(5, 5, 11, 6, 'b').rect(6, 4, 10, 4, 'c').dot(8, 3, 'b').dot(9, 2, 'b').dot(6, 8, 4).dot(6, 9, 4),
    'book': lambda: poly(['.3333333333.', '.32222222231', '.322dddd2221', '.322d22d2221', '.322dddd2221', '.32222222221', '.32222222221', '.32222222221', '.33333333331', '.1cccccccc1.', '.1111111111.'], 1, 2),
    'lantern': lambda: poly(['....33....', '...3..2...', '..333322..', '..322221..', '..3dccd1..', '..3cddc1..', '..3cddc1..', '..3dccd1..', '..322221..', '.33222211.', '.11111111.'], 3, 2),
    'pawn': lambda: S().ball(8, 4.5, 2.6, 2.6).rect(6, 7, 10, 7, 3).rect(7, 8, 9, 11, 2).dot(7, 9, 3).dot(7, 10, 3).rect(5, 12, 11, 12, 3).rect(4, 13, 12, 13, 1).dot(7, 3, 4),
    'pick': lambda: S().line(4, 13, 10, 6, 'b', 2).line(4, 13, 10, 6, 'c').line(4, 4, 8, 3, 3, 2).line(8, 3, 12, 7, 2, 2).line(12, 7, 12, 11, 1, 2).dot(3, 5, 3).dot(6, 3, 4),
    'key': lambda: S().ball(5.5, 5.5, 3.4, 3.4, None, 1.5).line(8, 8, 13, 13, 2, 1).line(8, 7, 13, 12, 3).line(10, 12, 11, 11, 1).line(12, 14, 13, 13, 1).dot(4, 3, 4),
    'spoon': lambda: S().line(3, 14, 9, 7, 2, 1).line(4, 14, 10, 7, 1).ball(11, 4.8, 2.9, 3.4).ball(11.3, 5, 1.4, 1.9, 1).dot(9, 3, 4),
    'bag': lambda: S().ball(8, 10, 5, 4.4).rect(6, 4, 10, 5, 2).rect(5, 3, 6, 3, 3).rect(9, 3, 11, 3, 2).rect(5, 6, 11, 6, 'd').dot(5, 9, 4).dot(6, 8, 3),
    'hat': lambda: S().ball(8, 11, 6.9, 2.2).rect(5, 5, 11, 10, 2).rect(5, 5, 6, 8, 3).rect(6, 4, 10, 4, 3).rect(5, 9, 11, 9, 'a').rect(10, 6, 11, 8, 1).dot(6, 5, 4),
    'coin': lambda: S().ball(8, 8, 5.3, 5.3).ball(8, 8, 3.4, 3.4, 1).ball(8, 8, 2.7, 2.7, 2).dot(7, 7, 1).dot(9, 7, 1).dot(7, 9, 1).dot(9, 9, 1).dot(5, 5, 4).dot(6, 4, 4),
    'bowl': lambda: S().ball(8, 7, 6, 2, 1).rect(2, 8, 14, 8, 3).rect(3, 9, 13, 10, 2).rect(4, 11, 12, 12, 1).rect(6, 13, 10, 13, 1).dot(4, 9, 4).dot(6, 3, 'c').dot(7, 2, 'c').dot(10, 4, 'c').dot(10, 3, 'c'),
    'half': lambda: S().ball(8, 9, 5.4, 5.4, None, 2.2).rub(*[(x, y) for x in range(9, 16) for y in range(16)]).dot(9, 4, 4).dot(9, 13, 4),
    'rock': lambda: poly(['....3333....', '..33322222..', '.3332222221.', '.3322212221.', '332222122211', '322212222211', '322122221111', '.2222221111.', '..11111111..'], 2, 4),
    'heart': lambda: poly(['..33...33..', '.3442.3322.', '33422322221', '33222222221', '32222222211', '.222222211.', '..2222211..', '...22211...', '....211....', '.....1.....'], 2, 3),
}
SECOND = {'poker': 'wood', 'jar': 'brown', 'letter': 'brown', 'hammer': 'wood', 'blade': 'gold', 'ring': 'crystal', 'flask': 'brown', 'flower': 'gold', 'crown': 'rose',
          'whistle': 'brown', 'cloth': 'red', 'bell': 'brown', 'feather': 'old', 'seed': 'brown', 'book': 'gold', 'lantern': 'gold', 'pick': 'wood', 'bag': 'red',
          'hat': 'red', 'bowl': 'silver'}
KEEPSAKES = {'blacksmith': 'hammer:star', 'alchemist': 'flask:star', 'jeweler': 'gem:gold', 'gatherer': 'crown:green', 'miner': 'spoon:gold', 'farmer': 'seed:gold',
             'cook': 'bowl:gold'}


def picture(look, framed=False):
    shape, colour = look.split(':')
    cells = SHAPES[shape]().c
    first, second = RAMP[colour], RAMP[SECOND.get(shape, colour)]
    img = Image.new('RGBA', (16, 16))
    for (x, y) in cells:
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < 16 and 0 <= ny < 16 and (nx, ny) not in cells:
                img.putpixel((nx, ny), first[0])
    for (x, y), t in cells.items():
        img.putpixel((x, y), first[t] if isinstance(t, int) else second['abcd'.index(t) + 1])
    if framed:  # a keepsake twinkles
        for x, y in ((13, 1), (12, 2), (13, 2), (14, 2), (13, 3), (2, 2), (1, 13)):
            if img.getpixel((x, y))[3] == 0:
                img.putpixel((x, y), (255, 250, 214, 255))
    return img


def build(assets, items, look):
    tex, models = os.path.join(assets, 'textures', 'item'), os.path.join(assets, 'models', 'item')

    def put(name, img):
        path = os.path.join(tex, name + '.png')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)
        model = os.path.join(models, name + '.json')
        os.makedirs(os.path.dirname(model), exist_ok=True)
        with open(model, 'w', newline='\n') as f:
            f.write(json.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mod_template:item/' + name}}, indent=2) + '\n')

    for i in items:
        put('quest/' + i['id'], picture(i['look']))
    for p, l in KEEPSAKES.items():
        put('keepsake_' + p, picture(l, True))
    with open(os.path.join(models, 'quest_item.json'), 'w', newline='\n') as f:
        f.write(json.dumps({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mod_template:item/quest/' + items[0]['id']},
                            'overrides': [{'predicate': {'custom_model_data': look[i['id']]}, 'model': 'mod_template:item/quest/' + i['id']} for i in items]},
                           indent=2) + '\n')

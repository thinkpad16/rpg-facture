"""The alchemist's circle: rings and star in chalk, a scorched seat for every rune and the five signs.

The circle is worked with three, four or five runes, so its star is drawn for each number. Chalk is drawn in greys and
gets its colour in the game; everything is on one grid of half pixels of a block, 32 to a side. The far side is up.
"""
import math
import random

from PIL import Image

N = 32
RING = 10       # from the middle to a seat, in pixels of these pictures: StationParts.RUNE_RING * 2
SEAT = 6        # a seat's radius
VIOLET = (190, 160, 250)
CHALK = (236, 228, 255)

SIGNS = {
    'fire': '...##... ..#..#.. ..#..#.. .#....#. .#....#. #......# ########',
    'water': '######## #......# .#....#. .#....#. ..#..#.. ..#..#.. ...##...',
    'air': '...##... ..#..#.. ..#..#.. .######. .#....#. #......# ########',
    'earth': '######## #......# .#....#. .######. ..#..#.. ..#..#.. ...##...',
    'aether': '..####.. .#....#. #......# #..##..# #..##..# #......# .#....#. ..####..',
}


def seats(n):
    """The middles of the seats, on the lines between pixels; the first is the far one, then clockwise."""
    return [(N / 2 + round(RING * math.sin(i * 2 * math.pi / n)), N / 2 - round(RING * math.cos(i * 2 * math.pi / n))) for i in range(n)]


def grain(rnd, strong=1.0):
    """Chalk is never even."""
    return 1 - strong * rnd.choice((0, 0, 0.05, 0.10, 0.18))


def chalk(rgb, alpha, rnd):
    g = grain(rnd)
    return tuple(int(c * g) for c in rgb) + (int(alpha * (1 if rnd.random() > 0.12 else 0.72)),)


def round_line(img, cx, cy, radius, rgb, alpha, rnd, free=lambda x, y: True):
    for y in range(img.height):
        for x in range(img.width):
            if abs(math.hypot(x + 0.5 - cx, y + 0.5 - cy) - radius) < 0.5 and free(x, y):
                img.putpixel((x, y), chalk(rgb, alpha, rnd))


def line(img, a, b, rgb, alpha, rnd, free):
    steps = int(max(abs(a[0] - b[0]), abs(a[1] - b[1])) * 2)
    for i in range(steps + 1):
        x = int(a[0] + (b[0] - a[0]) * i / steps - 1e-6)
        y = int(a[1] + (b[1] - a[1]) * i / steps - 1e-6)
        if 0 <= x < N and 0 <= y < N and free(x, y) and img.getpixel((x, y))[3] == 0:
            img.putpixel((x, y), chalk(rgb, alpha, rnd))


def star(n):
    """Two rings and the lines between the seats; nothing is drawn where a seat lies."""
    rnd = random.Random(n)
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    at = seats(n)
    free = lambda x, y: all(math.hypot(x + 0.5 - sx, y + 0.5 - sy) >= SEAT - 0.5 for sx, sy in at)
    round_line(img, 16, 16, 15.4, CHALK, 235, rnd, free)
    round_line(img, 16, 16, 12.6, VIOLET, 215, rnd, free)
    for k in range(48):  # short strokes between the rings, as on an old dial
        a = (k + 0.5) * 2 * math.pi / 48
        x, y = int(16 + 14.1 * math.cos(a)), int(16 + 14.1 * math.sin(a))
        if k % 3 == 0 and free(x, y) and img.getpixel((x, y))[3] == 0:
            img.putpixel((x, y), chalk(VIOLET, 150, rnd))
    step = 2 if n == 5 else 1
    for i in range(n):
        line(img, at[i], at[(i + step) % n], VIOLET, 200, rnd, free)
    if n == 4:
        line(img, at[0], at[2], VIOLET, 200, rnd, free)
        line(img, at[1], at[3], VIOLET, 200, rnd, free)
    return img


def middle():
    """What always lies in the block itself: the small ring in the middle."""
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    round_line(img, 16, 16, 2.6, CHALK, 235, random.Random(3))
    for x, y in ((15, 15), (16, 15), (15, 16), (16, 16)):
        img.putpixel((x, y), VIOLET + (230,))
    return img


def burn():
    """The scorched floor of a seat: a sign is seen on it whatever the circle lies on."""
    rnd = random.Random(11)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y in range(12):
        for x in range(12):
            d = math.hypot(x - 5.5, y - 5.5)
            if d < 5.1 or d < 5.9 and rnd.random() < 0.5:  # its edge is ragged
                img.putpixel((x, y), (255, 255, 255, int(rnd.choice((160, 168, 178)) - (6 * d if d < 5.1 else 90))))
    return img


def seat():
    """The chalk round a seat: it is only seen when the rune burns or is looked at."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    round_line(img, 6, 6, 5.5, (255, 255, 255), 245, random.Random(5), lambda x, y: x < 12 and y < 12)
    return img


def sign(name):
    rows = SIGNS[name].split(' ')
    rnd = random.Random(name)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    down = 2 if len(rows) == 8 else {'fire': 2, 'air': 2}.get(name, 3)
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == '#':
                g = int(255 * grain(rnd))
                img.putpixel((x + 2, y + down), (g, g, g, 255))
    return img


def tinted(img, rgb):
    out = img.copy()
    for y in range(img.height):
        for x in range(img.width):
            p = img.getpixel((x, y))
            out.putpixel((x, y), tuple(a * b // 255 for a, b in zip(p[:3], rgb)) + (p[3],))
    return out


def whole():
    """The circle as it lies in the hand: everything at once."""
    img = star(5)
    img.alpha_composite(middle())
    for (x, y), name in zip(seats(5), SIGNS):
        for part, rgb in ((burn(), (26, 18, 40)), (sign(name), CHALK)):
            img.alpha_composite(tinted(part, rgb).crop((0, 0, 12, 12)), (int(x) - 6, int(y) - 6))
    return img


def pictures():
    out = {'block/transmutation_circle': middle(), 'block/transmutation_circle_whole': whole(), 'block/brew_rune_burn': burn(),
           'block/brew_rune_seat': seat()}
    for n in (3, 4, 5):
        out[f'block/brew_star_{n}'] = star(n)
    for i, name in enumerate(SIGNS):
        out[f'block/brew_rune_{i}'] = sign(name)
    return out

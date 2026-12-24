"""Draws the three drawing frames of the second pack's bows from their icons: the string goes back to the hand, the limbs bend a little, an arrow lies on."""
import math, os
from PIL import Image
T = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template', 'textures', 'item', 'weapon')
# id: string ends (upper right, lower left), string colours light and dark, arrow: head light and dark, shaft light and dark, feather
BOWS = {'outlaw_bow': ((25, 6), (7, 25), 'b48c50', '8c6838', ('ffffff', 'a8a8b0', '98703c', '5c4020', 'd8d0c0')),
        'bone_bow': ((25, 7), (7, 25), '9c8470', '6c5848', ('fffce8', 'c0b088', '948460', '5c4c34', 'ece0bc')),
        'red_bough_bow': ((26, 6), (6, 26), 'c8b8a4', '9c8878', ('ffb0a0', 'd84038', '8c5038', '54281c', 'e8483c'))}
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
def line(a, b):
    n = max(abs(b[0] - a[0]), abs(b[1] - a[1])); return [(round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n)) for i in range(n + 1)]
def rest(im, a, b):
    """the bow without its string: thin pixels along the line between the two ends go"""
    im = im.copy(); px = im.load(); L = math.dist(a, b); nx, ny = (b[1] - a[1]) / L, -(b[0] - a[0]) / L
    for y in range(32):
        for x in range(32):
            d = (x - a[0]) * nx + (y - a[1]) * ny; t = ((x - a[0]) * (b[0] - a[0]) + (y - a[1]) * (b[1] - a[1])) / L / L
            if -2.0 <= d <= 2.0 and .03 < t < .97: px[x, y] = (0, 0, 0, 0)
    return im
def frame(id, i):
    a, b, lo, hi, (h1, h2, s1, s2, f1) = BOWS[id]; src = Image.open(f'{T}/{id}.png').convert('RGBA'); bow = rest(src, a, b)
    out = Image.new('RGBA', (32, 32)); px = out.load(); q = bow.load(); bend = (0, 0, 1)[i]; half = math.dist(a, b) / 2; mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
    for y in range(32):  # at full draw the tips come a pixel towards the hand
        for x in range(32):
            along = abs((x - mx) * (a[0] - b[0]) + (y - my) * (a[1] - b[1])) / (2 * half); s = bend if along > half * .72 else 0
            if x >= s and y >= s and q[x - s, y - s][3]: px[x, y] = q[x - s, y - s]
    e = lambda p: (p[0] + bend, p[1] + bend); nock = (20 + i * 2, 20 + i * 2)
    for p0 in (e(a), e(b)):
        for j, (x, y) in enumerate(line(p0, nock)):
            if 0 <= x < 32 and 0 <= y < 32: px[x, y] = rgb(lo if j % 4 else hi)
    tip = 2 + i * 2
    for k in range(tip, nock[0] + 1):  # the shaft, two pixels thick like the icon's own lines
        for dx, c in ((0, s1), (1, s2)):
            if k + dx < 32: px[k + dx, k] = rgb(c)
    for dx, dy, c in ((0, 0, h1), (1, 0, h1), (0, 1, h1), (1, 1, h1), (2, 0, h2), (0, 2, h2), (2, 1, h2), (1, 2, h2), (2, 2, h1), (3, 1, h2), (1, 3, h2)): px[tip - 2 + dx + 1, tip - 2 + dy + 1] = rgb(c)
    for k in (nock[0] - 4, nock[0] - 3, nock[0] - 2):
        for dx, dy in ((2, -1), (-1, 1)): px[k + dx, k + dy] = rgb(f1)
    return out
if __name__ == '__main__':
    for id in BOWS:
        for i in range(3): frame(id, i).save(f'{T}/{id}_pulling_{i}.png')
    print('frames', len(BOWS) * 3)

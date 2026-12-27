"""Ores, ingots, hearts and cut stones: one drawing for each kind, its own colours for each metal."""
from PIL import Image
from draw import draw, tones, parse, ramp_of

METAL = {  # base ramp, veins and glow
    'astralite': ('1d0f33 46237d 7440c4 a875f0 e6d0ff', '2b7fae 63d3f0 a8f4ff e6fdff ffffff'),
    'draconite': ('17090c 34171d 57262d 8a3a3a c9685a', '8f1414 d8301c ff6a1e ffb032 fff0a0'),
    'glacite': ('0c2740 1f6499 3b98cc 78cbee c8f0ff', '78cbee c8f0ff ffffff ffffff ffffff'),
    'sunbrass': ('3d2008 94591a cf8a28 f0b848 ffe08a', 'e09a20 ffd23c ffee8a fffbd8 ffffff'),
    'verdantite': ('0a2418 175038 24805a 48b482 9ce8ba', '2f9e5c 62dc88 b0ffc0 eafff0 ffffff'),
}
RAW = '''
.....0000.......
...003332000....
..0334432bb20...
.03344322cb2200.
.0332233222d2210
0332bb2233222110
033bcc2232222110
0322cd2222bb2110
.0222222bbcc2110
.01222222cd21110
..0112222221110.
...00111111100..
.....0000000....
'''
INGOT = '''
...........00...
.........00430..
.......0044330..
.....004433b320.
...004433bb3220.
.0044333bc32210.
03433332c322110.
013332233221100.
01222322221100..
012222221100....
.01221100.......
..0110..........
...00...........
'''
HEART = '''
......0000......
....00433200....
...0443333220...
..044333333220..
..0433ccbb3220..
.0433cddccb3210.
.0333cddddb2210.
.0332cddddb2210.
.0332bccddb2110.
..033bbccb2110..
..032233222110..
...0222221110...
....00111100....
......0000......
'''
GEM = {
    'cut_citrine': '4a2a06/a8690c/e8a616/ffd63c/fff2a0',
    'cut_draconite': '3a0812/7a0f18/bf1c22/f04a2a/ffc44c',
    'cut_glacite': '0f2f55/1f7cb8/3ab4ee/86deff/e4faff',
    'cut_jade': '0c3424/1a7048/2ea36c/5cd092/c4f5dc',
    'cut_ruby': '3c0814/8a1024/cc1f38/f55066/ffc0c4',
    'cut_sapphire': '0a1444/15349a/2560dc/5a9cff/d4e8ff',
    'cut_sunbrass': '4a2408/a05a12/dc9224/ffc64a/fff0a8',
    'cut_tanzanite': '240f52/4d2a9e/7746d8/a880ff/e4d4ff',
    'cut_topaz': '4a1a08/a43e0c/e87018/ffa03c/ffe0a0',
    'cut_verdantite': '06301a/10743a/1ea856/5ce48a/d4ffdc',
    'cut_astralite': '230a45/5c1fa0/9a3de8/cc86ff/f4e0ff',
}
RAWS = {'astralite': 'astralite_fragment', 'draconite': 'draconite_clump', 'glacite': 'glacite_shard', 'sunbrass': 'raw_sunbrass', 'verdantite': 'verdantite_chunk'}
HEARTS = {'draconite': 'draconite_ruby', 'glacite': 'glacite_heart', 'sunbrass': 'sunbrass_core', 'verdantite': 'verdantite_gem'}


def octagon(ramp):
    """An even eight-sided stone: a dark edge, eight facets lit from the top left, a flat table with one glint."""
    img = Image.new('RGBA', (16, 16))
    for y in range(1, 15):
        for x in range(1, 15):
            dx, dy = x - 7.5, y - 7.5
            depth = min(6.5 - abs(dx), 6.5 - abs(dy), (9 - abs(dx) - abs(dy)))
            if depth < 0:
                continue
            if depth < 1:
                tone = 0
            elif depth < 3:
                slant = 9 - abs(dx) - abs(dy) <= min(6.5 - abs(dx), 6.5 - abs(dy))
                if slant:
                    tone = 4 if dx < 0 and dy < 0 else 1 if dx > 0 and dy > 0 else 2
                else:
                    tone = 3 if (dy < 0 and abs(dy) >= abs(dx)) or (dx < 0 and abs(dx) > abs(dy)) else 1
            else:
                tone = 2
            img.putpixel((x, y), ramp[tone])
    for x, y in ((5, 5), (6, 5), (5, 6), (9, 10), (10, 9)):
        img.putpixel((x, y), ramp[4 if x < 8 else 3])
    return img


def pictures():
    out = {}
    for m, (base, vein) in METAL.items():
        out[RAWS[m]] = tones(RAW, base, vein)
        out[m + '_ingot'] = tones(INGOT, base, vein)
        if m in HEARTS:
            glow = {'draconite': '3a060c 8a1018 cc2020 f4523a ffb08a', 'glacite': base, 'sunbrass': base, 'verdantite': base}[m]
            out[HEARTS[m]] = tones(HEART, glow, vein)
    # cut stones: a the girdle, b the table, c its lit corner
    cut = {
        'cut_astralite': ('.......a .......a ......ab ......ab ....aabb .aaabbbB .aaabbbB ....aabb ......ab ......ab .......a .......a', 'cyan'),
        'cut_citrine': ('....aaaa ...aaaaa ..aabbbb ..aabbbb ..aabbbb ..aabbbb ..aabbbb ..aabbbb ..aabbbb ..aabbbb ...aaaaa ....aaaa', None),
        'cut_draconite': ('...aa... ..aaaa.. .aaabaa. .aabbbba .aabbbbb .aaabbbb ..aaabbb ...aaabb ....aaab .....aaa ......aa .......a', None),
        'cut_glacite': ('.......a ......aa .....aab .....aab ....aabb ....aabb ....aabb ....aabb ....aabb .....aab .....aab ......aa .......a', None),
        'cut_jade': ('.....aaa ...aaaaa ..aaabbb ..aabbbb .aabbbbb .aabbbbb .aabbbbb .aabbbbb ..aabbbb ..aaabbb ...aaaaa .....aaa', None),
        'cut_sapphire': ('.......a .......a ......aa .....aab .....aab ....aabb ...aabbb ...aabbb ...aabbb ...aabbb ....aabb .....aaa', None),
        'cut_sunbrass': ('....aaaa ...aabbb ..aabbbb ..aabbbb ..aabbbb ...aabbb ...aabbb ....aabb ....aabb .....aab ......aa .......a', None),
        'cut_tanzanite': ('.aaaaaaa .aabbbbb .aaabbbb ..aaabbb ..aaabbb ...aaabb ...aaabb ....aaab .....aab ......aa .......a', None),
        'cut_topaz': ('.......a ......aa .....aab ....aabb ...aabbb ..aabbbb ..aabbbb ...aabbb ....aabb .....aab ......aa .......a', None),
        'cut_verdantite': ('......aa .....aab ....aabb ...aabbb ...aabbb ...aabbb ...aabbb ...aabbb ...aabbb ....aabb .....aab ......aa', None),
    }
    for name, (rows, table) in cut.items():
        img = draw(rows, f'a={GEM[name]} b={table or GEM[name]}*')
        x, y = min((p for p, c in parse(rows).items() if c == 'b'), key=lambda p: (p[0] + p[1], p[1]))
        img.putpixel((x, y), ramp_of(table or GEM[name])[4])  # the glint sits on the table's lit corner
        out[name] = img
    out['cut_ruby'] = octagon(ramp_of(GEM['cut_ruby']))
    # the dragon's heart still burns inside
    for x, y, c in ((7, 6, 'ffe08a'), (8, 6, 'ffe08a'), (7, 7, 'ffe08a'), (8, 7, 'ffb347'), (6, 6, 'ff9a3a'), (6, 7, 'ff9a3a'), (9, 6, 'ff9a3a'), (9, 7, 'f4702a'), (7, 5, 'ff9a3a'), (8, 5, 'ff9a3a'), (7, 8, 'ff9a3a'), (8, 8, 'f4702a')):
        out['cut_draconite'].putpixel((x, y), tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,))
    out['gem_socket'] = draw('......aa ....aaaa ...aaaxx ..aaxbbb ..axabbb .aaxbbbb aaxbbbbb aaxbbbbb .aaxbbbb ..axabbb ..aaxbbb ...aaaxx ....aaaa ......aa', 'a=gold b=dark-1')
    out['mountain_eye'] = draw('................ ....aaaaaaaa.... ..aaaaaaaaaaaa.. .aaaaxxxxxxaaaa. .aaxxbbbbbbxxaa. aaxbbbBxxbbbbxaa aaxbbbbxxbbbbxaa aaxbbbbxxbbbbxaa .aaxxbbxxbbxxaa. .aaaaxxxxxxaaaa. ..aaaaaaaaaaaa.. ....aaaaaaaa....', 'a=stone b=flame')
    return out

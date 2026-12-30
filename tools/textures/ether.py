"""The ethers of the alchemist: flasks, the lamp, the elixir, the oils on them, and the icons of the elixirs' effects."""
import os

from PIL import Image

from draw import draw

HERE = os.path.dirname(os.path.abspath(__file__))
ITEMS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template', 'textures', 'item')

# a row of 8 letters is the left half, mirrored
GLYPH = {
# --- ethers
'ether_fire': ('a=flame b=red', '''
.......a ......aa .....aaa .....aaa ....aaaa ...aaaaa ..aaaaaa ..aaaaaa ..aaabaa ..aaabbb ...aabbb ....aabb
'''),
'ether_frost': ('a=cyan', '''
.......a ...a..aa ...a...a ....a..a .aa..a.a ...aa.aa .....aaa ...aa.aa .aa..a.a ....a..a ...a...a ...a..aa .......a
'''),
'ether_arcane': ('a=violet b=rose+1', '''
.......a .......a ......aa ......aa .....aaa ..aaaabb aaaabbbb ..aaaabb .....aaa ......aa ......aa .......a .......a
'''),
'ether_life': ('a=green b=lime c=brown+1', '''
................ .....bb......... ...bbbbb........ ..bbbbbbb..aa... ..bbbbbbbaaaaaa. ..bbbbbb.aaaaaa. ...bbbbc.aaaaaa. .....bbc.aaaaa.. .......ccaaa.... .......cc....... .......cc....... ......ccc....... ......cc........
'''),
'ether_air': ('a=white', '''
.......aaaa..... ......a....a.... ...........a.... .aaaaaaaaaa..... ................ .aaaaaaaaaaaa... .............a.. ..........a..a.. ...........aa... ..aaaaaaaa...... ..........a..... ........aa......
'''),
'ether_earth': ('a=sand b=soil+1 c=white', '''
.......c ......cc ......cc .....acc .....aaa ....aaaa ....aaab ...aaaab ...aaabb ..aaaabb .aaaabbb .aaabbbb
'''),
'ether_water': ('a=blue b=cyan', '''
.......a .......a ......aa ......aa .....aaa ....aaaa ....aaaa ...aabaa ...abbaa ...abbaa ....aaaa .....aaa
'''),
'ether_storm': ('a=gold+1', '''
........aaaa.... .......aaaa..... ......aaaa...... .....aaaa....... ....aaaaaaaa.... .......aaaa..... ......aaaa...... .....aaaa....... .....aaa........ ....aaa......... ....aa.......... ....a...........
'''),
'ether_soul': ('a=teal b=dark', '''
......aa ....aaaa ...aaaaa ...aaaaa ...abbaa ...abbaa ...aaaaa ...aaaab ...aaaab ...aaaaa ...aaaaa ...aa.aa ...a...a
'''),
# --- stats
'catalyst_sugar': ('a=brown+1 b=white c=gold', '''
................ ......aaaa...... bb....aaaa...... .bbb..aaaa...... ..bbb.aaaa...... bbbb..aaaa...... ..bbb.aaaaa..... ......aaaaaaaa.. ......aaaaaaaaa. ......aaaaaaaaa. ......ccccccccc. ................
'''),
'catalyst_iron': ('a=iron b=blue', '''
.......a ..aaaaaa ..abbbbb ..abbbbb ..abbbbb ..abbbbb ..abbbbb ...abbbb ...abbbb ....abbb .....abb ......aa
'''),
'catalyst_flint': ('a=stone b=wood c=white', '''
.......a ......aa .....aaa ....aaaa ....a.bb .......b .......b .......b .......b .....c.b ....cc.b ....cccb .....ccb
'''),
'catalyst_glowstone': ('a=gold b=wood c=white', '''
.......a ......aa ......aa ......aa ..cc..aa ......aa ccc...aa ......aa ..cc..aa ....bbbb .......b .......b ......bb
'''),
'catalyst_blaze': ('a=red+1 b=gold c=wood', '''
.......a ......aa ......aa .....aaa .....aaa .....aaa .....aaa .....aaa ...bbbbb ....bbbb .......c .......c ......bb
'''),
'catalyst_redstone': ('a=gold b=red c=glass', '''
...aaaaa ....cccc ....cbbb .....cbb ......cb .......b ......cb .....ccb ....ccbb ....cbbb ...aaaaa
'''),
'catalyst_rabbit': ('a=red+1 b=white', '''
.......a .....aaa ...aa..a ..a....a ..a..... .a...bbb aaaa.bbb .a...bbb ..a..... ..a....a ...aa..a .....aaa .......a
'''),
'catalyst_feather': ('a=wood+1 b=white c=iron', '''
.......c ......cc .....ccc ...aaacb ..aa...b .aa....b .a.....b .b.....b ..bb...b ....bbbb .......b ......bb
'''),
'catalyst_quartz': ('a=orange b=flame+1', '''
.......a .a.....a .aa...aa ..aa..ab ...aaabb ....abbb aaaabbbb ....abbb ...aaabb ..aa..ab .aa...aa .a.....a .......a
'''),
'catalyst_carrot': ('a=red+1', '''
................ ...aaa.. ..aaaaa. .aaaaaaa .aaaaaaa .aaaaaaa ..aaaaaa ...aaaaa ....aaaa .....aaa ......aa .......a
'''),
'catalyst_cactus': ('a=green b=white', '''
b......b .b.....b ..aaaaaa ..aaaaaa bbaaaaaa ..aaaaaa ..aaaaaa bbaaaaaa ...aaaaa ...aaaaa .b..aaaa b....aaa ......aa
'''),
'catalyst_lapis': ('a=blue+1 b=white c=dark', '''
.......b ......bb .......b .....aaa ...aabbb ..aabbcc .aabbccc .aabbccc ..aabbcc ...aabbb .....aaa
'''),
'catalyst_amethyst': ('a=violet b=rose', '''
.......a ......aa ......aa .a....ab .aa..aab .aba.aab ..abaabb ..abbabb ...abbbb ...aabbb ....aabb .....aaa
'''),
'catalyst_magma': ('a=orange b=flame c=coal', '''
.......a ......aa .a....ab .aa..aab .aaa.abb ..aaaabb ..aabbbb ..aabbbb ...aabbb ....aaab ..cccccc .ccccccc
'''),
'catalyst_spider': ('a=green b=dark', '''
.......a ......aa .....aaa ....aaaa ...aaaaa ...aaaaa ...abbaa ...abbaa ...aaaaa ....aaab .....aaa .....a.a
'''),
'catalyst_membrane': ('a=cyan b=white', '''
..aa.....bb..... ...aa.....bb.... ....aa.....bb... .....aa.....bb.. ......aa.....bb. ......aa.....bb. .....aa.....bb.. ....aa.....bb... ...aa.....bb.... ..aa.....bb.....
'''),
'catalyst_tear': ('a=lime b=white', '''
.....aaa .....abb .....abb .....abb .aaaaabb .abbbbbb .abbbbbb .aaaaabb .....abb .....abb .....abb .....aaa
'''),
'catalyst_prismarine': ('a=iron b=teal c=red+1', '''
.............cc. ..aaaaaaaaaccc.. ..abbbbbbbccca.. ..abbbbbbcccba.. ..abbbbb.cc.ba.. ..abbbb.cc.bba.. ..abbb.cc.bbba.. ...ab.cc.bbba... ...a.cc.bbbba... .....c.bbbba.... ......bbbba..... .......aaa......
'''),
'catalyst_fermented': ('a=red', '''
.......a ......aa ......aa .....aaa .....aaa ..a..aaa ..a...aa .aa..... .aaa.... aaaa...a aaaa..aa .aa...aa
'''),
'catalyst_ice': ('a=cyan b=blue+1 c=white', '''
......cc ....cccc ..cccccc .acccccc .aaacccc .aaaaacc .aaaaaaa .aaaaaaa .aaaaaaa ..aaaaaa ....aaaa ......aa
'''),
'catalyst_pearl': ('a=teal+1', '''
.....aaaaa...... ...aaaaaaaa.a... ..aaa....aaaaa.. ..aa......aaaa.. .aa......aaaaa.. .aa............. .aa..........aa. ..aa........aa.. ..aaa......aaa.. ...aaaaaaaaaa... .....aaaaaa.....
'''),
'catalyst_nautilus': ('a=bronze+1 b=iron', '''
......bb .....b.. ......bb .......b ....aaaa .......b .......b .b.....b .bb....b bbbb...b ..bbb..b ...bbbbb .....bbb
'''),
'catalyst_crimson': ('a=red b=white c=gold', '''
c....... cc...... .cc.aaaa ..caaaaa ..aaaaaa ..ab.aaa ..abbaaa ..aaaaaa ...aaaaa ...abbbb ...ab.b. ....aaaa
'''),
'catalyst_scute': ('a=green-1 b=lime', '''
.....aaa ...aaabb ..aabbbb ..abbbba .aabbbaa .abbbaaa .abbbaaa .aabbbaa ..abbbba ..aabbbb ...aaabb .....aaa
'''),
'catalyst_bone': ('a=stone b=wood', '''
................ ..aaaaaaaaaa.... ..aaaaaaaaaaa... ..aaaaaaaaaaa... ..aaaaaaaaaaa... ..aaaaaaaaaa.... ......bb........ ......bb........ ......bb........ ......bb........ ......bb........ ......bb........
'''),
'catalyst_gunpowder': ('a=gold+1 b=white', '''
.......a........ ......aaa....... ......aaa....b.. .aaaaaaaaaaabbb. ..aaaaaaaaa..b.. ...aaaaaaa...... ...aaaaaaa...... ..aaaa.aaaa..... ..aa.....aa..... ....b........... ...bbb.......b.. ....b.......bbb. .............b..
'''),
'catalyst_echo': ('a=violet-1 b=red+1', '''
................ ......a. aa....aa aaaa..aa aaaaaaba aaaaaaaa aaaaaaaa a.aaaaaa ...a.aaa .....aaa ......aa .......a
'''),
'catalyst_breath': ('a=red b=white c=dark', '''
................ .aaaaa.a aaaaaaaa abbbbbbb acbbcbcb accbcccc accbcccc accccccc acccbccc aacbbccb .aabbbbb ..aaaaaa
'''),
}

FLASK = '''
................
......kkkk......
......kkkk......
......gggg......
......gwwg......
.....gwwwwg.....
....gwwiiwwg....
...gwwiiiiwwg...
...gwiicciiwg...
...gwiicciiwg...
...gwwiiiiwwg...
....gwwiiwwg....
.....gwwwwg.....
......gggg......
................
................
'''
RAMPS = {  # liquid, its light, its heart
    'fire': ('orange', 'flame', 'flame+1'), 'frost': ('cyan-1', 'cyan', 'white'), 'arcane': ('violet-1', 'violet', 'rose+1'),
    'life': ('green', 'lime', 'lime+1'), 'air': ('teal+1', 'white-1', 'white'), 'earth': ('bronze', 'sand', 'sand+1'),
    'water': ('blue-1', 'blue', 'cyan+1'), 'storm': ('gold-1', 'gold', 'gold+1'), 'soul': ('teal-1', 'teal', 'white'),
}

ELIXIR_GLASS = ('k=gold g=glass', '''
......kkkk......
.....kkkkkk.....
......gggg......
......g..g......
......g..g......
.....kkkkkk.....
....gg....gg....
...gg......gg...
...g........g...
...g........g...
...g........g...
...g........g...
...gg......gg...
....gg....gg....
.....kkkkkk.....
................
''')
ELIXIR_LIQUID = '''
................
................
................
.......33.......
.......23.......
................
......2332......
.....223332.....
....22233332....
....22223333....
....12222332....
....11222222....
.....112222.....
......1122......
................
................
'''
LAMP = ('g=bronze+1 d=bronze w=wood', '''
.......gg.......
......g..g......
......g..g......
.....gggggg.....
....gggggggg....
....d......d....
....g......g....
....g......g....
....g......g....
....g......g....
....d......d....
....gggggggg....
.....gggggg.....
....dddddddd....
................
................
''')
LAMP_LIGHT = '''
................
................
................
................
................
.....122221.....
.....233332.....
.....234432.....
.....234432.....
.....233332.....
.....122221.....
................
................
................
................
................
'''

SHEET = ('p=paper w=wood g=gold f=cyan! c=white! k=brown~', '''
................
.gwwwwwwwwwwwwg.
.gwwwwwwwwwwwwg.
...pppppppppp...
...ppppccpppp...
...ppppffpppp...
...pppfccfppp...
...ppffffffpp...
...ppffffffpp...
...pppffffppp...
...pppppppppp...
...ppkkkkkkpp...
...pppppppppp...
.gwwwwwwwwwwwwg.
.gwwwwwwwwwwwwg.
................
''')

OIL = {  # the emblem over the oil's bottle, and its liquid
    'arcane': ('violet', '.v. vwv .v.', 'v=violet w=white'), 'wind': ('teal+1', 'ww. ..w ww.', 'w=white'),
    'stone': ('bronze', '.s. sss sss', 's=sand'), 'tide': ('blue', '.b. bcb bbb', 'b=blue c=cyan'),
    'hunter': ('green', 'g.g .g. g.g', 'g=lime'), 'blood': ('red', '.r. rrr .r.', 'r=red'),
    'acid': ('lime', 'l.. .l. l.l', 'l=lime'), 'thunder': ('gold', '.gg gg. .g.', 'g=gold+1'),
    'leech': ('rose', 'r.r rrr .r.', 'r=rose'),
}


def mask(rows, tones):
    """A picture of greys to be tinted in the game."""
    img = Image.new('RGBA', (16, 16))
    for y, r in enumerate(rows.split()):
        for x, c in enumerate(r):
            if c != '.':
                t = tones[int(c)]
                img.putpixel((x, y), (t, t, t, 255))
    return img


def icon(name, spark=False):
    mats, rows = GLYPH[name]
    img = Image.new('RGBA', (18, 18))
    img.alpha_composite(draw(rows, mats), (1, 1))
    if spark:  # a small star in the corner: a secret formula's own thing
        for x, y, c in ((14, 0, 'fff7c4'), (14, 1, 'fff7c4'), (12, 2, 'fcd75f'), (13, 2, 'fff7c4'), (14, 2, 'ffffff'), (15, 2, 'fff7c4'),
                        (16, 2, 'fcd75f'), (14, 3, 'fff7c4'), (14, 4, 'fcd75f'), (13, 1, 'a8690f'), (15, 1, 'a8690f'), (13, 3, 'a8690f'), (15, 3, 'a8690f')):
            img.putpixel((x, y), tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,))
    return img


def oil(name):
    """The bottle of the fire oil with another oil in it and another sign over it."""
    from draw import ramp_of
    liquid, sign, mats = OIL[name]
    src = Image.open(os.path.join(ITEMS, 'fire_oil.png')).convert('RGBA')
    shift = 1 if '+1' in liquid else 0
    ramp = ramp_of(liquid.split('+')[0])
    swap = {'ffb757': 4, 'ff7a1a': 2 + shift, 'd74000': 1 + shift, '941b00': 0 + shift}
    out = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            p = src.getpixel((x, y))
            h = '%02x%02x%02x' % p[:3]
            if p[3] and h not in ('ff9a2a', 'e0401c', 'ffe46a'):
                out.putpixel((x, y), ramp[swap[h]] if h in swap else p)
    ink = {k: ramp_of(v.split('+')[0])[3 + (1 if '+1' in v else 0)] for k, v in (m.split('=') for m in mats.split())}
    for y, r in enumerate(sign.split()):
        for x, c in enumerate(r):
            if c != '.':
                at = (10 + x, 1 + y)
                out.putpixel(at, ink[c])
    return out


def glow(size, power, rays=False):
    """White light that takes any colour: steps of brightness, so that it stays a picture of pixels."""
    img = Image.new('RGBA', (size, size))
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            dx, dy = abs(x - c) / (size / 2), abs(y - c) / (size / 2)
            d = (dx * dx + dy * dy) ** 0.5
            v = max(0.0, 1 - d) ** power
            if rays:
                v = max(v ** 2, max(0.0, 1 - max(dx, dy)) * max(0.0, 1 - min(dx, dy) * 9))
            t = int(round(v * 12) / 12 * 255)
            img.putpixel((x, y), (255, 255, 255, t))
    return img


def pictures():
    light = Image.new('RGBA', (64, 32))  # the glow, and the star beside it
    light.paste(glow(32, 1.7), (0, 0))
    light.paste(glow(17, 2, True), (32, 0))
    out = {'block/ether/light': light}
    for name in GLYPH:
        out['mob_effect/' + name] = icon(name)
        if name.startswith('ether_'):
            out['mob_effect/spark_' + name[6:]] = icon(name, True)
    for name, (w, i, c) in RAMPS.items():
        out['ether_' + name] = draw(FLASK, f'k=wood g=glass w={w}~ i={i}~ c={c}~')
    out['elixir'] = draw(ELIXIR_GLASS[1], ELIXIR_GLASS[0])
    out['elixir_liquid'] = mask(ELIXIR_LIQUID, [0, 150, 205, 255])
    out['ether_lamp'] = draw(LAMP[1], LAMP[0])
    out['ether_lamp_light'] = mask(LAMP_LIGHT, [0, 140, 190, 230, 255])
    for name in OIL:
        out[name + '_oil'] = oil(name)
    out['written_recipe'] = draw(SHEET[1], SHEET[0])
    return out


if __name__ == '__main__':
    pics = pictures()
    cols = 14
    size = 72
    sheet = Image.new('RGBA', (cols * size, (len(pics) + cols - 1) // cols * size), (58, 60, 70, 255))
    for n, img in enumerate(pics.values()):
        img = img.resize((16, 16)) if img.width > 18 else img
        big = img.resize((img.width * 4, img.height * 4), Image.NEAREST)
        sheet.alpha_composite(big, (n % cols * size + (size - big.width) // 2, n // cols * size + (size - big.height) // 2))
    import sys
    sheet.save(sys.argv[1])

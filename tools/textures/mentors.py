"""The mentors of the quests: 14 player skins (64x64), drawn from their stories.

A figure is a list of strips as the skin unrolls them: the character's right side, the front, the left side, the back.
Letters are colours of the figure's palette ('.' nothing); a capital ramp is shaded by light from above and a little grain.
"""
import hashlib

from PIL import Image

RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG = (40, 16), (32, 48), (0, 16), (16, 48)


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, k):
    return tuple(round(x + (y - x) * k) for x, y in zip(a, b))


def shade(c, k):
    """Lighter colours lean to warm, darker ones to cold, as pixel art does."""
    return mix(c, (255, 244, 214), k) if k > 0 else mix(c, (22, 14, 38), -k)


class Skin:
    def __init__(self, name, palette):
        self.name = name
        self.pal = {k: rgb(v) for k, v in palette.items()}
        self.img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))

    def grain(self, x, y):
        return (hashlib.md5(f'{self.name}{x},{y}'.encode()).digest()[0] / 255 - 0.5) * 0.11

    def put(self, x, y, c, k=0.0, flat=False):
        if c == '.' or c == ' ':
            return
        self.img.putpixel((x, y), shade(self.pal[c], k if flat else k + self.grain(x, y)) + (255,))

    def strip(self, x, y, rows, widths, light=0.10, over=False):
        """Rows of the unrolled part; the light falls from above, the sides and the edges of each side are darker."""
        ends, at = [], 0
        for w in widths:
            ends.append((at, at + w))
            at += w
        for j, row in enumerate(rows):
            assert len(row) == at, (self.name, j, row, len(row), at)
            for i, c in enumerate(row):
                side = next(n for n, (a, b) in enumerate(ends) if a <= i < b)
                a, b = ends[side]
                k = light - 2 * light * j / max(1, len(rows) - 1)
                k -= 0.10 if side in (0, 2) else 0.06 if side == 3 else 0.0
                k -= 0.07 if i in (a, b - 1) and not over else 0.0
                self.put(x + i, y + j, c, k, flat=c in 'xyzwEQ')

    def cap(self, x, y, rows, k=0.10):
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                edge = i in (0, len(row) - 1) or j in (0, len(rows) - 1)
                self.put(x + i, y + j, c, k - (0.07 if edge else 0), flat=False)

    # ---- the parts

    def head(self, rows, top, under='s'):
        self.strip(0, 8, rows, (8, 8, 8, 8), 0.07)
        self.cap(8, 0, top)
        self.cap(16, 0, [under * 8] * 8, -0.22)

    def hat(self, rows, top=None):
        self.strip(32, 8, rows, (8, 8, 8, 8), 0.10, over=True)
        if top:
            self.cap(40, 0, top, 0.14)

    def body(self, rows, top, under):
        self.strip(16, 20, rows, (4, 8, 4, 8))
        self.cap(20, 16, [top * 8] * 4)
        self.cap(28, 16, [under * 8] * 4, -0.2)

    def jacket(self, rows, top=None):
        self.strip(16, 36, rows, (4, 8, 4, 8), over=True)
        if top:
            self.cap(20, 32, top)

    def limb(self, where, rows, top, under, mirror=False):
        x, y = where
        if mirror:  # the left limb is the right one seen in a glass: its outer side is on the other hand
            rows = [r[8:12][::-1] + r[4:8][::-1] + r[0:4][::-1] + r[12:16][::-1] for r in rows]
        self.strip(x, y + 4, rows, (4, 4, 4, 4))
        self.cap(x + 4, y, [top * 4] * 4)
        self.cap(x + 8, y, [under * 4] * 4, -0.2)

    def arms(self, rows, top, hand, left=None):
        self.limb(RIGHT_ARM, rows, top, hand)
        self.limb(LEFT_ARM, left or rows, top, hand, mirror=left is None)

    def sleeves(self, rows, left=None):
        for (x, y), r in ((40, 32), rows), ((48, 48), left if left is not None else [q[8:12][::-1] + q[4:8][::-1] + q[0:4][::-1] + q[12:16][::-1] for q in rows]):
            self.strip(x, y + 4, r, (4, 4, 4, 4), over=True)

    def legs(self, rows, top, sole, left=None):
        self.limb(RIGHT_LEG, rows, top, sole)
        self.limb(LEFT_LEG, left or rows, top, sole, mirror=left is None)

    def skirt(self, rows, left=None):
        for (x, y), r in ((0, 32), rows), ((0, 48), left if left is not None else [q[8:12][::-1] + q[4:8][::-1] + q[0:4][::-1] + q[12:16][::-1] for q in rows]):
            self.strip(x, y + 4, r, (4, 4, 4, 4), over=True)


def same(row, n):
    return [row] * n


# ------------------------------------------------------------------ the fourteen
# In a palette: s skin, S its shadow, p cheeks/lips, w white of the eye, E the eye, Q the brow; the rest is each one's own.

def hordii():
    """The smith: bald, a ginger beard singed at the ends, a leather apron, bare forearms, soot."""
    k = Skin('hordii', dict(s='C98A62', S='A86C49', p='B2634A', w='F2E8DC', E='4A2E1C', Q='7A3414', h='A8481C', H='D06A26',
                            l='6B4326', L='4A2C18', b='3A3F4A', B='2A2E38', m='B8BCC4', g='5B3A22', o='33241C', t='2E2A2C'))
    k.head(['sssssssssssssssssssssssssssssssss'[:32],
            'ssssssssssssssssssssssssssssssss',
            'sssssshhssssssssshhssssssssssssss'[:32],
            'ssssshhhsQQssQQsshhhssssssssssss',
            'ssSSshhhswEssEwshhhsSSssssssssss',
            'ssSSshhhshSSSShshhhsSSssssssssss',
            'sssshhhhhhhHHhhhhhhhssssssssssss',
            'sssshhhhhHhpphHhhhhhssssssssssss'],
           ['ssssssss'] * 8)
    k.hat(['.' * 32] * 4 + ['......hh........hh..............',
                            '.....hhhhh....hhhhh.............',
                            '.....hhhhHhhhhHhhhh.............',
                            '......hhHhHHHHhHhh..............'])
    k.body(['bbbbbbllllbbbbbbbbbbbbbb',
            'bbbbbblLLlbbbbbbbbblllbb'[:24],
            'bbbblllllllbbbbbbblbbblb'[:24],
            'bbblllllllllbbbbblbbbbbl'[:24],
            'bbbllllLLllllbbbbbbbbbbb'[:24],
            'bbbllltllllllbbbbbbbbbbb'[:24],
            'LLLLLLLLLLLLLLLLLLLLLLLL',
            'gggggggmmgggggggggggggggg'[:24],
            'bbbllllllllllbbbbbbbbbbb'[:24],
            'bbbllLlllLlllbbbbbbbbbbb'[:24],
            'bbblltllllLllbbbbbbbbbbb'[:24],
            'bbbllllllltllbbbbbbbbbbb'[:24]], 'b', 'B')
    k.jacket(same('.' * 24, 7) + ['....LLLLLLLL............'] + same('....llllllll............', 4))
    k.arms(same('bbbbbbbbbbbbbbbb', 3) + ['BBBBBBBBBBBBBBBB'] + same('ssssssssssssssss', 3) + ['sSssstssssssssSs'] +
           ['LLLLLLLLLLLLLLLL', 'gggggggggggggggg', 'llllllllllllllll', 'LlLLLLlLLlLLLLlL'], 'b', 'L')
    k.legs(same('BBBBBBBBBBBBBBBB', 6) + ['BBBBBtBBBBBBBBBB', 'BBBBBBBBBBBBBBBB'] +
           ['LLLLLLLLLLLLLLLL', 'llllllllllllllll', 'oooooooooooooooo', 'oooooooooooooooo'], 'B', 'o')
    k.skirt(same('..llllll..  ....'.replace(' ', '.'), 4) + ['...lllLl........', '...LlLLL........'] + same('.' * 16, 6))
    return k


def zorian():
    """The smith of stars: an ageless face, white-blue hair, a robe of the night sky, light in the eyes."""
    k = Skin('zorian', dict(s='D9BFB0', S='B59A92', p='C08F8A', w='E8FBFF', E='4FD8FF', Q='A8C0DC', h='C4D6EC', H='EAF4FF',
                            n='232A52', N='171C3A', y='FFE9A0', x='9FE8FF', m='8FA2C8', M='5E6E98', g='D8B45A', o='11142A'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhHhhhhHhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhsshhsshhhhhhhhhhhhhhhhh',
            'hhhhhhsshsQssQshsshhhhhhhhhhhhhh',
            'hhhhhSsswEssssEwssShhhhhhhhhhhhh'[:32],
            'hhhhhssssssSSssssssshhhhhhhhhhhh',
            'hhhhhhsssssppssssshhhhhhhhhhhhhh',
            'hhhhhhSssssssssssShhhhhhhhhhhhhh'],
           ['hhhHHhhh', 'hhHhhHhh'] * 4)
    k.hat(['mmmmmmmmmmmyymmmmmmmmmmmmmmmmmmm',
           'h......hh......hh......hhhhhhhhh',
           'h......h........h......hhhhhhhhh',
           'hh.....h........h.....hhhhhhhhhh',
           'hh....................hhhhhhhhhh',
           'hhh..................hhhhhhhhhhh',
           'hhh..................hhhhhhhhhhh',
           'hHh..................hHhhhHhhhHh'])
    k.body(['nnnnnggssggnnnnnnnnnnnnn',
            'nnnnnnggggnnnnnnnnnnynnn',
            'nynnnnnxxnnnnnnynnnnnnnn',
            'nnnnnnxyyxnnnnnnnnnnnnyn',
            'nnnnnnnxxnnnynnnnynnnnnn',
            'nnnynnnnnnynnnnnnnnnnnnn',
            'ggggggggggggggggggggggggg'[:24],
            'NNNNNNNxxNNNNNNNNNNNNNNN',
            'nnnnnnngnnnnnnnnnnnnnynn'[:24],
            'nynnnnnggnnnnnnynnynnnnn',
            'nnnnynnggnnnnnnnnnnnnnnn',
            'nnnnnnnggnnynnnnnnnnnnnn'], 'n', 'N')
    k.jacket(['MmmmmmM..MmmmmmMmmmmmmmm'[:24], 'mmMMmM....MmMMmmMMmmmmMM'[:24]] + same('.' * 24, 10))
    k.arms(['mmmmmmmmmmmmmmmm', 'MmMMMMmMMmMMMMmM', 'nnnnnnnnnnnnnnnn', 'nnynnnnnnnnnnynn', 'nnnnnnnnnnnnnnnn', 'nnnnnnynnnnnnnnn',
            'nnnnnnnnnynnnnnn', 'gggggggggggggggg', 'mmmxmmmmxmmmmmmm', 'gggggggggggggggg', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'm', 's')
    robe = ['nnnnnnnnnnnnnnnn', 'nnnnnynnnnnnnynn', 'nnnnnnnnnnnnnnnn', 'nynnnnnnnnynnnnn', 'nnnnnnnnnnnnnnnn', 'nnnnnnnynnnnnnnn', 'nnnnnnnnnnnnnnnn',
            'nnynnnnnnnnnynnn', 'nnnnnnnnnnnnnnnn', 'gggggggggggggggg', 'oooooooooooooooo', 'oooooooooooooooo']
    k.legs(robe, 'n', 'o')
    return k


def ostap():
    """The cook with a troll for a guest: a white kerchief, a great moustache, a spotted apron over a red shirt."""
    k = Skin('ostap', dict(s='E0AC86', S='BE8765', p='D07C66', w='F6EFE4', E='54402C', Q='6E4A2C', h='7A5232', H='9A6E46',
                           r='A8382E', R='7E2822', a='F1E9D8', A='CFC4AE', d='4A3A30', D='352820', g='C99B3E', o='2A2020', v='B5542E'))
    k.head(['aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
            'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
            'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA',
            'hhhhssssQQssssQQsssshhhhhhhhhhhh'[:32],
            'hhhSsssswEssssEwsssShhhhhhhhhhhh'[:32],
            'hhsSsssspsSSSSspsssSshhhhhhhhhhh'[:32],
            'sssssssshhhHHhhhssssssssssssssss'[:32],
            'ssssssssHsppppsHssssssssssssssss'[:32]],
           ['aaaaaaaa', 'aAaaaaAa'] * 4)
    k.hat(['aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
           'AaaaaAaaaAaaaaAaaaAaaaaAaaaaaaaa'] + ['.' * 32] * 1 + ['...........................AA...', '...........................aA...',
          '........h......h...........Aa...', '........hhhhhhhh...........a....', '........h......h................'])
    k.body(['rrrrrrAssArrrrrrrrrrrrrr',
            'rrrrraAAAAarrrrrrrrAArrr'[:24],
            'rrrraaaaaaaarrrrrrrrrrrr'[:24],
            'rrrraaaaaaaarrrrrrrrrrrr',
            'rrrraaavaaaarrrrrrrrrrrr',
            'rrrraaaaaavarrrrrrrrrrrr',
            'AAAAAAAAAAAAAAAAAAAAAAAA',
            'rrrraaaaaaaarrrrrrrAArrr'[:24],
            'rrrraAAAAAAarrrrrrrAArrr'[:24],
            'rrrraAaaaaAarrrrrrrArrrr'[:24],
            'rrrraAavaaAarrrrrrrrrrrr',
            'ddddaaaaaaaadddddddddddd'], 'r', 'd')
    k.jacket(same('.' * 24, 6) + ['....AAAAAAAA............'] + same('....aaaaaaaa............', 5))
    k.arms(['rrrrrrrrrrrrrrrr'] * 5 + ['RRRRRRRRRRRRRRRR', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss',
                                        'sSssssSssSssssSs'], 'r', 's')
    k.legs(['dddddddddddddddd'] * 8 + ['DDDDDDDDDDDDDDDD', 'oooooooooooooooo', 'oooooooooooooooo', 'oooooooooooooooo'], 'd', 'o')
    k.skirt(['....aaaa........'] * 4 + ['....avaa........', '....AAAA........'] + ['.' * 16] * 6)
    return k


def kasian():
    """Two hundred years without sleep: pale, dark round the eyes, grey hair, a tavern keeper's green waistcoat."""
    k = Skin('kasian', dict(s='CDBFB2', S='8E7C80', p='A98A86', w='EFE9E0', E='7C93A8', Q='7C7A7C', h='8A8788', H='B4B0AE',
                            v='2F4A3C', V='21352B', a='E6DFD0', A='B9B09E', d='38323A', D='28232B', g='D8A83E', o='1E1A20', y='FFD777'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhhHhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhsshhhsshhhhhhhhhhhhhhhh'[:32],
            'hhhhhhssQQSssSQQsshhhhhhhhhhhhhh',
            'hhhhhSsswEssssEwssShhhhhhhhhhhhh',
            'hhhhssssSSsSSsSSsssshhhhhhhhhhhh',
            'shhsssssssssssssssssshhhhhhhhhhs'[:32],
            'ssssssssSsspppsSssssssssssssssss'[:32]],
           ['hhhhhhhh', 'hHhhhHhh'] * 4)
    k.hat(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
           'hhhh....hhh..hhh....hhhhhhhhhhhh',
           'hhh.....h......h.....hhhhhhhhhhh'] + ['hh....................hhhhhhhhhh', 'h......................hhhhhhhhh'] + ['.' * 32] * 3)
    k.body(['aaaavvAssAvvaaaavvvvvvvv',
            'aaaavvvAAvvvaaaavvvvvvvv',
            'aaaavVvaavVvaaaavvvvvvvv',
            'aaaavVvgavVvaaaavvVVVVvv',
            'aaaavvVaavvvaaaavvvvvvvv',
            'aaaavvVgavvvaaaavvvvvvvv',
            'aaaavvVavvgvaaaavvvvvvvv',
            'aaaavvVgvgvvaaaavvvvvvvv',
            'aaaavVVvvVVvaaaavvvvvvvv',
            'AAAAvvvvvvvvAAAAvvvvvvvv',
            'oooooooggooooooooooooooo',
            'dddddddddddddddddddddddd'], 'v', 'd')
    k.arms(['aaaaaaaaaaaaaaaa'] * 4 + ['AAAAAAAAAAAAAAAA', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'VVVVVVVVVVVVVVVV', 'vvvvvvvvvvvvvvvv',
                                        'ssssssssssssssss', 'sSssssSssSssssSs'], 'a', 's')
    k.legs(['dddddddddddddddd'] * 8 + ['DDDDDDDDDDDDDDDD', 'oooooooooooooooo', 'oooooooooooooooo', 'oooooooooooooooo'], 'd', 'o')
    k.skirt(['....aaaa........'] * 5 + ['....AAAA........'] + ['.' * 16] * 6)
    return k


def paraska():
    """The farmer who waits for Stepan: a red kerchief with flowers, an embroidered shirt, a green skirt and an apron."""
    k = Skin('paraska', dict(s='E4B48E', S='C08C68', p='D9806C', w='F7F0E6', E='4C6B3C', Q='8E7C6C', h='B8A890', H='D4C6B0',
                             r='B8302C', R='8C2222', y='F6D860', w2='FFFFFF', a='F6F0E2', A='D3C9B4', g='4E7038', G='3A5429', o='4A2F20', x='F6F0E2'
                             ) | {'t': 'B8302C'})
    del k.pal['w2']
    k.head(['rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr',
            'rrxrrrrrrrrxrrrrrrrrxrrrrrxrrrrr',
            'rrrrrrRrhhhHHhhhrRrrrrrrrrrrrrrr'[:32],
            'rrrrrrRrsQQssQQsrRrrrxrrrrrrrxrr',
            'rxrrrrRrswEssEwsrRrrrrrrrrrrrrrr',
            'rrrrrrRspssSSsspsRrrrrrrrrxrrrrr'[:32],
            'rrrrrrRssssppsssRrrrrrrxrrrrrrrr'[:32] ,
            'rrrrrrrRsSssssSsRrrrrrrrrrrrrrrr'],
           ['rrrrrrrr', 'rxrrrxrr', 'rrryrrrr', 'rrrrrrrx', 'xrrrrrrr', 'rrrxrrrr', 'rrrrryrr', 'rrrrrrrr'])
    k.hat(['rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr',
           'rrrrrryrr..rr..rryrrrrrrrrrrrrrr'] + ['rrrr....................rrrrrrrr'] * 1 + ['......................rrrrrrrrrr'[:32]] * 1 + ['.' * 32] * 2 +
          ['.' * 32, '.' * 32])
    k.body(['aaaaaarssraaaaaaaaaaaaaa',
            'aaaaatarrataaaaaaaaaaaaa',
            'aaaaatattataaaaaaaaaaaaa',
            'aaaaaatttttaaaaaaaaaaaaa'[:24],
            'aaaaatattataaaaaaaaaaaaa',
            'aaaaataaaataaaaaaaaaaaaa',
            'tttttttttttttttttttttttt',
            'gggggaaaaaaggggggggttggg'[:24],
            'ggggaaaaaaaaggggggggtggg'[:24],
            'ggggaaaaaaaagggggggggggg',
            'ggggaataataagggggggggggg'[:24],
            'ggggaaaaaaaagggggggggggg'], 'a', 'g')
    k.arms(['aaaaaaaaaaaaaaaa', 'ttttttttttttt'.ljust(16, 't'), 'taattaattaattaat', 'attaattaattaatta', 'taattaattaattaat', 'tttttttttttttttt',
            'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'tAttAttAttAttAtt', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'a', 's')
    k.legs(['gggggggggggggggg'] * 7 + ['tttttttttttttttt', 'GGGGGGGGGGGGGGGG', 'gggggggggggggggg', 'oooooooooooooooo', 'oooooooooooooooo'], 'g', 'o')
    k.skirt(['....aaaa........'] * 5 + ['....taat........', '....aaaa........', '....AAAA........'] + ['.' * 16] * 4)
    return k


def zhyva():
    """The moment a grain decides to try: hair of ripe wheat, a wreath with poppies, a dress of young green, bare feet."""
    k = Skin('zhyva', dict(s='EBC49C', S='CB9A72', p='E08E78', w='FFFBEF', E='4FB43A', Q='B98A34', h='DCA838', H='F6D26A',
                           g='6EA23C', G='4C7A2A', l='93C456', r='D8362C', b='3E6FD0', y='FFE27A', u='F3E6B8', U='D8C588'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhHhhhhhhHhhhhHhhhhhhHhhhhHhhhhh',
            'hhhhhhhhhshhhhshhhhhhhhhhhhhhhhh',
            'hhhhhhshsQQssQQshshhhhhhhhhhhhhh',
            'hhHhhhSsswEssEwssShhhhHhhhHhhhhh'[:32],
            'hhhhhhsspssSSsspsshhhhhhhhhhhhhh',
            'hhhhhhsssssppssssshhhhhhhhhhhhhh',
            'hhHhhhhSsssssssSshhhhhHhhhhhhHhh'],
           ['hhhHhhhh', 'hHhhhhHh'] * 4)
    k.hat(['glgrglglglrglglgglgblglglgglrglg',
           'lgGlgGlgGlgGgyGlGlgGlgrGgGlGlgGl',
           'hh....h..........h....hhhhhhhhhh',
           'hh....h..........h....hhhhHhhhhh',
           'hhh..................hhhhhhhhhhh',
           'hHh..................hHhhhhhHhhh',
           'hhhh................hhhhhhhhhhhh',
           'hhhh................hhhHhhhhhhHh'],
          ['glgglglg', 'g......l', 'l......g', 'g......r', 'r......g', 'g......l', 'l......g', 'glglgglg'])
    k.body(['ggggglssslgggggghhhhhhhh'[:24],
            'gggggglslgggggggghhhhhhh'[:24],
            'gGggglggglggggGgghhhhhhg'[:24],
            'ggggggglgggggggggghhhhgg'[:24],
            'glggGgglggGggglggghHhhgg'[:24],
            'ggggggglggggggggggghhggg'[:24],
            'yyyyyyyyyyyyyyyyyyyyyyyy',
            'uyuyyuyuyuyyuyuyyuyuyyuy'[:24],
            'ggggGggggGgggggggGgggGgg',
            'glgggggggggglggggggggggg'[:24],
            'gggglggGggglgggggglggggg',
            'gGgggggggggggGgggggggggG'], 'g', 'G')
    k.arms(['gggggggggggggggg', 'glgggglgglggggls'[:16].replace('s', 'g'), 'GGGGGGGGGGGGGGGG', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss',
            'yuyyuyyuyyuyyuyy', 'ssssssssssssssss', 'ssssssssssssssss', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'g', 's')
    k.legs(['gggggggggggggggg', 'gglggggggglggggg', 'gggggGgggggggGgg', 'gggggggggggggggg', 'glgggggglggggggg', 'gggggggggggggggg', 'gggGggglggggGggg', 'gggggggggggggggg',
            'yuyuyuyuyuyuyuyu', 'ssssssssssssssss', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'g', 'S')
    k.skirt(['.' * 16] * 6 + ['gggggggggggggggg', 'glggggglglgggglg', 'yuyuyuyuyuyuyuyu', '.y.y.u.y.y.u.y.u'] + ['.' * 16] * 2)
    return k


def luka():
    """Lost at cards to the Leshy: a green hood with a feather, a short beard, a strap over the shoulder."""
    k = Skin('luka', dict(s='D9A47C', S='B57F5A', p='BE7258', w='F4EDE0', E='3E5A34', Q='5C3E24', h='6A4628', H='86603A',
                          g='44602E', G='32481F', l='6E8E42', v='7A5632', V='5A3E22', a='CDBE9A', A='A99A76', r='C8452E', o='38281A', m='C9A24A', d='5C5240', D='463E30'))
    k.head(['gggggggggggggggggggggggggggggggg',
            'gggggggGggggggggGggggggggggggggg',
            'ggggggGhhhhhhhhhhGgggggggggggggg'[:32],
            'ggggggGssQQssQQssGgggggggggggggg'[:32],
            'ggggggGsswEssEwssGgggggggggggggg'[:32],
            'ggggggGhsssSSssshGgggggggggggggg'[:32],
            'ggggggGhhhHHHHhhhGgggggggggggggg'[:32],
            'gggggggGhhsppshhGggggggggggggggg'],
           ['gggggggg', 'ggggGggg', 'gggGgggg', 'ggggGggg'] * 2)
    k.hat(['gggggggggggggggggggggggggggggggg',
           'gglggggggGggggGggggglggggggggggg',
           'lggggggg........gggggggggglggggg',
           'gggggggg........gggggrrggggggggg',
           'ggggggg..........ggggrgggggggggg',
           'ggglggg..........gggrggggggglggg',
           'gggggggg........gggggggggggggggg',
           'gggggggggg....gggggggggggggggggg'],
          ['gggggggg', 'glgggggg', 'gggggglg', 'gggggggg', 'gggglggg', 'gglggggg', 'gggggggg', 'gggggggg'])
    k.body(['gggggggssgggggggggggggGG'[:24].replace('GG', 'gg'),
            'gggggggGGgggggggggggggVV'[:24],
            'aaaavvvaavVVaaaavvvvvVVv'[:24],
            'aaaavvvaaVVvaaaavvvvVVvv'[:24],
            'aaaavvvaVVvvaaaavvvVVvvv'[:24],
            'aaaavvvVVavvaaaavvVVvvvv'[:24],
            'aaaavvVVaavvaaaavVVvvvvv'[:24],
            'aaaavVVmaavvaaaaVVvvvvvv'[:24],
            'VVVVVVvaaVvvVVVVVvvvvvvv'[:24],
            'oooooooommoooooooooooooo',
            'aaaavvvaavvvaaaavvvvvvvv',
            'ddddvvvddvvvddddvvvvvvvv'], 'g', 'd')
    k.jacket(['gggggggggggggggggggggggg', 'GgGgG......GgGgGgGgGgGgG'[:24]] + ['.' * 24] * 4 + ['V' * 0 + 'llVV....................'[:24], 'VVVV....................', 'vvvv....................', 'vmvv....................',
                                                                                 'vvvv....................', '.' * 24])
    k.arms(['gggggggggggggggg', 'GgGgGgGgGgGgGgGg', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'AAAAAAAAAAAAAAAA',
            'vvvvvvvvvvvvvvvv', 'vVvVvVvVvVvVvVvV', 'vvvvvvvvvvvvvvvv', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'g', 's')
    k.legs(['dddddddddddddddd'] * 6 + ['DDDDDDDDDDDDDDDD', 'vvvvvvvvvvvvvvvv', 'vVvvvVvvvVvvvVvv', 'vvvvvvvvvvvvvvvv', 'oooooooooooooooo', 'oooooooooooooooo'], 'd', 'o')
    return k


def mavka():
    """Once a human, now the glade: skin like birch in shade, green hair with flowers, a dress of moss."""
    k = Skin('mavka', dict(s='B4CBA4', S='88A684', p='9CB08C', w='F4FFE8', E='E8B83A', Q='3E6A40', h='2F6B46', H='4E9460',
                           m='55793A', M='3D5A2A', l='88B04C', f='F2F2FA', y='F8D858', v='B88AE0', b='6E5236', B='523C28'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hHhhhhhhhhHhhhhhhhhhhhHhhhhhhHhh',
            'hhhhhhhhhshhhhhshhhhhhhhhhhhhhhh'[:32],
            'hhhhhhhssQQssQQsshhhhhhhhhhhhhhh',
            'hhhhhhSsswEssEwssShhhhhhhhhhhhhh',
            'hhhHhhssssSSssssssshhhHhhhhhhhhh'[:32],
            'hhhhhhsssssppsssshhhhhhhhhhhhhhh'[:32],
            'hhhhhhhSssssssssShhhhhhhhHhhhhhh'[:32]],
           ['hhhhHhhh', 'hHhhhhhh'] * 4)
    k.hat(['hhhfyfhhlhvhhhhhhhlhhhvhhhhfhhhh'[:32],
           'hlhhfhhhhh.....hhhhhfhhhlhhhhhhh'[:32],
           'hhh....h........h....hhhhhhhhlhh',
           'hhh..................hhhhhhhhhhh',
           'hhh..................hhlhhhhhhhh',
           'hhhh................hhhhhhhvhhhh',
           'hlhh................hhhhhhhhhhlh',
           'hhhh................hlhhhhhhhhhh'],
          ['hfhhhlhh', 'fyfhhhhh', 'hfhhhhvh', 'hhhhhhhh', 'hlhhhhhh', 'hhhhhflh', 'hhvhhhhh', 'hhhhhhhh'])
    k.body(['mmmmmlssslmmmmmmhhhhhhhh'[:24],
            'mlmmmmlslmmmmlmmhhhhHhhh'[:24],
            'mmmMmmmlmmMmmmmmmhhhhhhm'[:24],
            'mmmmmlmmmmmmmMmmmhlhhhhm'[:24],
            'mMmmmmmMmmlmmmmmmhhhhhmm'[:24],
            'mmmlmmmmmmmmmmlmmmhhhhmm'[:24],
            'bbbbbbbbbbbbbbbbbbbbbbbb',
            'mmlmmmfmmmlmmmmmmmmlmmmm'[:24],
            'mmmmmfyfmmmmMmmmmMmmmmmm'[:24],
            'MmmmmmfmmmMmmmlmmmmmmmMm'[:24],
            'mmmlmmmmmmmmmmmmlmmmlmmm'[:24],
            'mmmmmMmmlmmmmmMmmmmmmmmm'], 'm', 'M')
    k.arms(['mmmmmmmmmmmmmmmm', 'mlmmmMmlmmmMmmlm', 'MmmMmMmmMmmMmMmm', 'ssssssssssssssss', 'ssssssssssssssss', 'sSssssssssssssSs', 'ssssssssssssssss', 'lmlmlmlmlmlmlmlm', 'ssssssssssssssss',
            'ssssssssssssssss', 'ssssssssssssssss', 'sSssssSssSssssSs'], 'm', 's')
    k.legs(['mmmmmmmmmmmmmmmm', 'mmlmmmmmmMmmmmmm', 'mmmmmMmmmmmmmlmm', 'mlmmmmmmmmmMmmmm', 'mmmMmmlmmmmmmmmm', 'mmmmmmmmlmmmmMmm', 'lmMmlMmmmlMmMmlm', 'm.lmmsmMlmsmmsMm'.replace('.', 's'),
            'ssmssslsssmsslss', 'ssssssssssssssss', 'bsbbsbbsbbsbbsbb', 'sSssssSssSssssSs'], 'm', 'S')
    k.skirt(['.' * 16] * 5 + ['mmmmmmmmmmmmmmmm', 'mlmmmmMmmlmmmmmm', 'm.mlm.mmM.mmlm.m', '..m...l...m...m.'] + ['.' * 16] * 3)
    return k


def solomiia():
    """She sees badly and hears stones: pale eyes, dark hair in a crown of plaits, violet and gold, a ruby at the throat."""
    k = Skin('solomiia', dict(s='E9C2A4', S='C79A7E', p='CC6E6E', w='F4F2F2', E='9DB8D6', Q='8A6258', h='3E2630', H='5E3C48',
                              v='6A3E86', V='4C2B64', g='DDB04A', G='A87C2A', r='E0344A', a='EFE4F2', A='C6B4CE', o='2E1E34', x='FFF3C0'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhhhHhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhsshhsshhhhhhhhhhhhhhhhh',
            'hhhhhhhsQQssssQQshhhhhhhhhhhhhhh',
            'hhhhhhSsswEssEwssShhhhhhhhhhhhhh',
            'hhhhhssspssSSsspssshhhhhhhhhhhhh',
            'hhhhhsgsssspppssssgshhhhhhhhhhhh'[:32],
            'shhhssssSssssssSsssshhhhhhhhhhhs'],
           ['hhhhHhhh', 'hHhhhhhh'] * 4)
    k.hat(['hHhhHhhHhHhhxhHhhHhhHhhHhhHhhHhh',
           'HhhHhhHh........hHhhHhhHhhHhhHhh',
           'hh.....h........h.....hhhhhhhhhh',
           'h......................hhhhhhhhh'] + ['............................hh..', '...........................hHh..', '...........................Hhh..', '...........................hhH..'],
          ['hHhhHhhH', 'H......h', 'h......h', 'h......H', 'H......h', 'h......h', 'h......H', 'HhhHhhHh'])
    k.body(['vvvvvggssggvvvvvvvvhhvvv'[:24],
            'vvvvvvgrrgvvvvvvvvvhHvvv'[:24],
            'vvvvvvvrrvvvvvvvvvvHhvvv'[:24],
            'vvvvVvvggvvVvvvvvvvhhvvv'[:24],
            'vvvvvVvvvvVvvvvvvvvgvvvv'[:24],
            'vvvvvVvvvvVvvvvvvvvvvvvv',
            'gGgGgGgggGgGgGgGgGgGgGgG',
            'vvvvvvvaavvvvvvvvvvvvvvv',
            'vvvvvvaaaavvvvvvvvvvvvvv',
            'vVvvvvaaaavvvvVvvvVvvVvv',
            'vvvvvaaaaaavvvvvvvvvvvvv',
            'vvvvvaaaaaavvvvvvvvvvvvv'], 'v', 'V')
    k.arms(['vvvvvvvvvvvvvvvv', 'vVvvvvVvvVvvvvVv', 'vvvvvvvvvvvvvvvv', 'gGgGgGgGgGgGgGgG', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aAaaaaAaaAaaaaAa', 'aaaaaaaaaaaaaaaa', 'gGgGgGgGgGgGgGgG',
            'ssssssssssssssss', 'ssssssssssssssss', 'sSsgssSssSssssSs'], 'v', 's')
    left = ['vvvaavvvvvvvvvvv'.replace('vvvaa', 'vvvva')] + ['vvvvvaavvvvvvvvv'] * 0
    k.legs(['vvvvvvaavvvvvvvv'] * 3 + ['vvvvvaaavvvvvvvv'] * 4 + ['vVvvvaaavVvvvvVv', 'gGgGgGgGgGgGgGgG', 'VVVVVVVVVVVVVVVV', 'oooooooooooooooo', 'oooooooooooooooo'], 'v', 'o')
    return k


def feofan():
    """He cut crowns for three kings: a white beard, a golden circlet, a robe of noon."""
    k = Skin('feofan', dict(s='D8A078', S='B47C58', p='B86E58', w='FFF8E8', E='C8861E', Q='E8E2D4', h='EFEADF', H='FFFFFF',
                            g='F0C044', G='BE8A24', a='FBF3DE', A='DCCDA6', r='E8542E', b='3E9CD8', y='FFF2A8', o='7A4E22'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhsssssssssssshhhhhhhhhhhhhh',
            'hhhhhssssQQssQQsssshhhhhhhhhhhhh',
            'hhhhsSsssEwsswEsssSshhhhhhhhhhhh'.replace('EwsswE', 'wEssEw'),
            'hhhhhssspssSSsspssshhhhhhhhhhhhh'[:32],
            'hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhhhpphhhhhhhhhhhhhhhhhhh'],
           ['hhhhhhhh', 'hhHhhhhh'] * 4)
    k.hat(['g..g..g.g..gg..g.g..g..gg..g..g.',
           'gGgGbGgGgGgrrgGgGgGbGgGgGgGgGgGg',
           '.' * 32, 'h......................hhhhhhhhh', 'hh....................hhhhhhhhhh', 'hhhh................hhhhhhhhhhhh',
           'hhhhhhhhhhh..hhhhhhhhhhhhhhhhhhh', '.....hhhhHhhhhHhhhh..hhhhhhhhhh.'])
    k.body(['aaaaaahhhhaaaaaaaaaaaaaa',
            'aaaaaghhhhgaaaaaaaaggaaa'[:24],
            'aaaaaghHhhgaaaaaaaagyyga'[:24],
            'aaaaaaghhgaaaaaaaaagyyga'[:24],
            'aaaaaaghhgaaaaaaaaaaggaa'[:24],
            'aAaaaaagyaaaaaAaaAaaaaAa'[:24],
            'GgGgGgGgrgGgGgGgGgGgGgGg',
            'aaaaaaagGaaaaaaaaaaaaaaa',
            'aaaaaaagyaaaaaaaaaaaaaaa',
            'aAaaaaagGaaaaaAaaAaaaaAa',
            'aaaaaaagyaaaaaaaaaaaaaaa',
            'aaaaaaagGaaaaaaaaaaaaaaa'], 'a', 'A')
    k.jacket(['gGgGgG....GgGgGgGgGgGgGg'[:24], 'Gg......................'[:24], '......hhhh..............', '......hhHh..............', '......hhhh..............', '.......hh...............'] + ['.' * 24] * 6)
    k.arms(['gGgGgGgGgGgGgGgG', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aAaaaaAaaAaaaaAa', 'aaaaaaaaaaaaaaaa', 'aaaaaaaaaaaaaaaa', 'aAaaaaAaaAaaaaAa', 'aaaaaaaaaaaaaaaa', 'gyggyggyggyggygg', 'GGGGGGGGGGGGGGGG',
            'ssssssssssssssss', 'sSssssSssSssssSs'], 'g', 's')
    k.legs(['aaaaaaagaaaaaaaa', 'aaaaaaaGaaaaaaaa'] * 4 + ['gyggyggyggyggygg', 'GGGGGGGGGGGGGGGG', 'oooooooooooooooo', 'oooooooooooooooo'], 'a', 'o')
    return k


def hnat():
    """Three days in the dark behind a fall: a miner's helmet with a lamp, a huge grey beard, braces and dust."""
    k = Skin('hnat', dict(s='CF9C7A', S='A87656', p='B0695A', w='F2EBDE', E='4E6478', Q='9A948C', h='A29C94', H='C8C2B8',
                          c='C8962E', C='94681E', y='FFF4B0', x='FFFFFF', m='8A8E96', b='5C7086', B='46566A', d='4C4038', D='3A302A', v='7A4E2C', o='2A2420', t='6E6458'))
    k.head(['cccccccccccccccccccccccccccccccc',
            'cccccccccccccccccccccccccccccccc',
            'CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC',
            'hhhhssssQQQssQQQsssshhhhhhhhhhhh'[:32],
            'hhhSssssswEssEwsssssShhhhhhhhhhh'[:32],
            'hhssshhhpssSSssphhhssshhhhhhhhhh'[:32],
            'ssshhhhhhhhHHhhhhhhhhsssssssssss'[:32],
            'sshhhhhhhHhpphHhhhhhhhssssssssss'[:32]],
           ['cccccccc', 'ccCccCcc'] * 4)
    k.hat(['cccccccccccmmccccccccccccccccccc',
           'ccccccccccmyxmcccccccccccccccccc',
           'CCCCCCCCCCmyymCCCCCCCCCCCCCCCCCC',
           '...........mm...................',
           '.' * 32,
           '.....hhh........hhh.............',
           '.....hhhhhhhhhhhhhh.............',
           '......hhHhhhhhhHhh..............'],
          ['cccccccc', 'cccCCccc', 'cccCCccc', 'cccCCccc', 'cccCCccc', 'cccCCccc', 'cccCCccc', 'cccccccc'])
    k.body(['bbbbbvhhhhvbbbbbbbbbbbbb'[:24],
            'bbbbbvhhHhvbbbbbbvbbbbvb'[:24],
            'bbbbbvhhhhvbbbbbbbvbbvbb'[:24],
            'bbbbbvhHhhvbbbbbbbbvvbbb'[:24],
            'bbbbbvbhhbvbbbbbbbbvvbbb'[:24],
            'bbBbbvbbbbvbbtbbbbbvvbbb'[:24],
            'bbbbbvbBbbvbbbbbbbvbbvbb'[:24],
            'bbbbbmbbbbmbbbbbbbmbbmbb'[:24],
            'vvvvvvvmmvvvvvvvvvvvvvvv',
            'dddddddddddddddddddddddd',
            'ddtddddddddtdddddddddtdd'[:24],
            'dddddddddddddddddddddddd'], 'b', 'd')
    k.jacket(['......hhhh..............', '.....hhhHhh.............', '.....hHhhhh.............', '......hhhh..............', '......hhHh..............', '.......hh...............'] + ['.' * 24] * 6)
    k.arms(['bbbbbbbbbbbbbbbb', 'bbbbbbbbbbbbbbbb', 'bBbbbbbbbbbtbbbb', 'bbbbbbbbbbbbbbbb', 'BBBBBBBBBBBBBBBB', 'ssssssssssssssss', 'ssstssssssssssss', 'ssssssssssssssss', 'vvvvvvvvvvvvvvvv', 'dddddddddddddddd',
            'dddddddddddddddd', 'dDddddDddDddddDd'], 'b', 'd')
    k.legs(['dddddddddddddddd', 'dddddtdddddddddd', 'dddddddddddddddd', 'dddddddddddddddd', 'dttdttttdttddttd', 'dddddddddddddddd', 'dddddddddddddddd', 'DDDDDDDDDDDDDDDD', 'vvvvvvvvvvvvvvvv', 'oooooooooooooooo',
            'otoooootoootoooo', 'oooooooooooooooo'], 'd', 'o')
    return k


def dubyn():
    """He asks what lies under the bottom: skin like deepslate, amber eyes, a plaited black beard with beads of ore, mail."""
    k = Skin('dubyn', dict(s='8C8890', S='65626E', p='74626A', w='FFE9B0', E='FFA226', Q='26222C', h='2C2732', H='463E50',
                           m='5A6070', M='3E4352', g='D89A32', G='A06C1E', t='46D0B4', r='D8443A', d='332F3C', D='242030', l='54402E', L='3C2C20', o='18151E'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhhhhhhhhhssssshhhhhhhhhhhhhhhhh'[:32],
            'hhhhhhssssssssssssshhhhhhhhhhhhh'[:32],
            'hhhhssssQQQssQQQsssshhhhhhhhhhhh'[:32],
            'hhhSsssswEssssEwssssShhhhhhhhhhh'[:32].replace('wEssssEw', 'swEssEws'),
            'hhsshhhhsssSSssshhhhsshhhhhhhhhh'[:32],
            'sshhhhhhhhhHHhhhhhhhhhssssssssss'[:32],
            'sshhhhhhhhHpphHhhhhhhhssssssssss'[:32]],
           ['hhhhhhhh', 'hhHhhHhh'] * 4)
    k.hat(['gGgGgGgGgGgttgGgGgGgGgGgGgGgGgGg',
           '.' * 32, '.' * 32, '........QQQ..QQQ................', '.' * 32,
           '....hhhh........hhhh............',
           '....hhhhhhhhhhhhhhhh............',
           '.....hhhHhhhhhhHhhh.............'])
    k.body(['mMmMmhhhhhhmMmMmmMmMmMmM'[:24],
            'MmMmMhHhhHhMmMmMMmMmMmMm'[:24],
            'mMmMmhghhghmMmMmmMmMmMmM'[:24],
            'MmMmMhhhhhhMmMmMMmMmMmMm'[:24],
            'mMmMmMhHHhMmMmMmmMmMmMmM'[:24],
            'MmMmMmhtthmMmMmMMmMmMmMm'[:24],
            'mMmMmMmhhmMmMmMmmMmMmMmM'[:24],
            'llllllllllllllllllllllll',
            'LLLLLLLggLLLLLLLLLLLLLLL',
            'dddddddggddddddddddddddd',
            'dDddddddddddddDddDddddDd'[:24],
            'dddddddddddddddddddddddd'], 'm', 'd')
    k.jacket(['GgGgG......GgGgGgGgGgGgG'[:24], '.....hhhhhh.............', '.....hghhgh.............', '.....hhHHhh.............', '......hhhh..............', '......httH..............'.replace('H', 'h'), '.......hh...............'] + ['.' * 24] * 5)
    k.arms(['gGgGgGgGgGgGgGgG', 'mmmmmmmmmmmmmmmm', 'MmMmMmMmMmMmMmMm', 'mMmMmMmMmMmMmMmM', 'MmMmMmMmMmMmMmMm', 'ssssssssssssssss', 'ssSssssssssssSss', 'llllllllllllllll', 'lgllllglllgllllg'[:16], 'LLLLLLLLLLLLLLLL',
            'ssssssssssssssss', 'sSssssSssSssssSs'], 'g', 's')
    k.legs(['dddddddddddddddd'] * 5 + ['DDDDDDDDDDDDDDDD', 'mmmmmmmmmmmmmmmm', 'mgmmmmgmmmgmmmmg'[:16], 'MMMMMMMMMMMMMMMM', 'llllllllllllllll', 'oooooooooooooooo', 'oooooooooooooooo'], 'd', 'o')
    return k


def melaniia():
    """She drank forgetting of her own making: goggles pushed up on ruffled auburn hair, a stained teal coat, notes in the pocket."""
    k = Skin('melaniia', dict(s='EFC6A6', S='CB987A', p='DC7E74', w='F8F4EE', E='3E8A78', Q='7A3E22', h='A4502A', H='CC7440',
                              c='2F7A74', C='215854', a='EFE8D8', A='C6BCA6', l='6A4630', L='4A3022', g='D0A040', x='BFF4FF', b='7CD8E8',
                              v='B45AD0', y='9CE05A', n='FFF6D8', d='3C3444', o='2A2230'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhHhhhhhhhHhhhhhhhhhhHhhhhHhhhhh',
            'hhhhhhhhhhshhshhhhhhhhhhhhhhhhhh',
            'hhhhhhhssQQssQQsshhhhhhhhhhhhhhh',
            'hhhHhhSsswEssEwssShhhhHhhhhhhhhh',
            'hhhhhhsspssSSsspsshhhhhhhhHhhhhh',
            'hhhhhhsssssppssssshhhhhhhhhhhhhh',
            'hhhhhhhSsssssssSshhhhhHhhhhhhhhh'],
           ['hhhHhhhh', 'hHhhhhHh'] * 4)
    k.hat(['llllllllgxbggxbglllllllllllllllh'[:32],
           'LLLLLLLLgbbggbbgLLLLLLLLLLLLLLLL',
           'h.....h..gg..gg..h.....hhhhhhhhh'[:32],
           'hh....h..........h....hhhhhhHhhh',
           'hh....................hhhhhhhhhh',
           'hhh..................hhhhHhhhhhh',
           'hHh..................hHhhhhhhhhh',
           '.h.h................h.h.hhhh.hh.'],
          ['hhhhhhhh', 'hHh..hhh', 'hh....hh', 'h......h', 'h......h', 'hh....hh', 'hhhHhhhh', 'hhhhhhhh'])
    k.body(['ccccccassacccccccccccccc'[:24],
            'cccccaAaaAaccccccccccccc'[:24],
            'cCcccaaaaaacccCccCccccCc'[:24],
            'ccccccaaaacccccccccccccc',
            'cyccccaaaaccccccccccvccc'[:24],
            'cccccCaaaaCccccccccccccc',
            'llllllllgglllllllllllllll'[:24],
            'bLvLLbLLLLvLLyLLLLLLLLLL'[:24],
            'cccccCaaaaCccccccccccccc',
            'cCcnnnaaaacccvCccCccccCc'[:24],
            'cccnnnaaaacccccccccccccc'[:24],
            'cccccCaaaaCccccccccycccc'[:24]], 'c', 'd')
    k.jacket(['CcCcC......CcCcCcCcCcCcC'[:24], '....CC....CC............'] + ['.' * 24] * 6 + ['ccccc......ccccccccccccc'[:24]] * 4)
    k.arms(['cccccccccccccccc', 'cccccccccccccccc', 'cCccccCccCccccCc', 'cccccccccccccccc', 'cccvcccccccccccc', 'cccccccccyyccccc', 'cccccccccccccccc', 'CCCCCCCCCCCCCCCC', 'llllllllllllllll', 'LLLLLLLLLLLLLLLL',
            'llllllllllllllll', 'lLllllLllLllllLl'], 'c', 'l')
    k.legs(['dddddddddddddddd'] * 7 + ['llllllllllllllll', 'LLLLLLLLLLLLLLLL', 'llllllllllllllll', 'oooooooooooooooo', 'oooooooooooooooo'], 'd', 'o')
    k.skirt(['cccc...ccccccccc', 'cccc...ccccccccc', 'cccy...ccccccccc', 'cCcc...ccCccccCc', 'cccc...ccccvcccc', 'CCCC...CCCCCCCCC'] + ['.' * 16] * 6)
    return k


def izolda():
    """The brew that cures all asks you to forgive: hair of silver to the waist, a wine-dark robe, a moon at the brow."""
    k = Skin('izolda', dict(s='EAD6CE', S='C4A9A6', p='B8788A', w='FAFAFF', E='9A8CE0', Q='A6A6BC', h='C2C6D8', H='F0F2FF',
                            v='4A2440', V='341830', m='AEB6CC', M='7E88A4', x='E6F6FF', b='8CC8F0', o='201222', r='7C3A66'))
    k.head(['hhhhhhhhhhhhhhhhhhhhhhhhhhhhhhhh',
            'hhHhhhhhhhhHHhhhhhhhhHhhhhHhhhhh',
            'hhhhhhhhhsshhsshhhhhhhhhhhhhhhhh',
            'hhHhhhhssQsssQQsshhhhhhhhhHhhhhh'[:32].replace('sQsssQQs', 'sQQssQQs'),
            'hhhhhhSsswEssEwssShhhhhhhhhhhhhh',
            'hhhhhhsssssSSsssssshhhhhhhHhhhhh'[:32].replace('sssssssh', 'ssssshhh'),
            'hhHhhhssssspppsssshhhHhhhhhhhhhh'[:32],
            'hhhhhhhSsssssssSshhhhhhhhhHhhhhh'],
           ['hhhHHhhh', 'hHhhhhHh'] * 4)
    k.hat(['mmmmmmmmmmmbxmmmmmmmmmmmmmmmmmmm',
           'h......h....m...h......hhhhhhhhh',
           'hh.....h........h.....hhhhHhhhhh',
           'hh.....h........h.....hhhhhhhhhh',
           'hhh..................hhhhhhhhhhh',
           'hHh..................hHhhHhhhHhh',
           'hhhh................hhhhhhhhhhhh',
           'hhhh................hhhhhhHhhhhh'])
    k.body(['vvvvvmmssmmvvvvvhhhhhhhh'[:24],
            'vvvvvvmxbmvvvvvvhhHhhhhh'[:24],
            'vvvvhvvmmvvhvvvvhhhhhHhh'[:24],
            'vVvvhvvrrvvhvvVvhhhhhhhh'[:24],
            'vvvvhvvrrvvhvvvvhHhhhhhh'[:24],
            'vvvvvvrrrrvvvvvvvhhhhHhv'[:24],
            'mMmMmMmxmMmMmMmMmhhhhhhM'[:24],
            'vvvvvvrmmrvvvvvvvvhhhhvv'[:24],
            'vvvvvvrmmrvvvvvvvvhhhhvv'[:24],
            'vVvvvvrrrrvvvvVvvvvhhvvv'[:24],
            'vvvvvrrrrrrvvvvvvvvvvvvv',
            'vvvvvrrrrrrvvvvvvvvvvvvv'], 'v', 'V')
    k.jacket(['mMmM........MmMmMmMmMmMm'[:24], '.' * 24, '....h......h............', '....h......h............', '....H......h............', '....h......H............', '....h......h............'] + ['.' * 24] * 5)
    k.arms(['mMmMmMmMmMmMmMmM', 'vvvvvvvvvvvvvvvv', 'vVvvvvVvvVvvvvVv', 'vvvvvvvvvvvvvvvv', 'vvvvvvvvvvvvvvvv', 'vvvvvvvvvvvvvvvv', 'vVvvvvVvvVvvvvVv', 'vvvvvvvvvvvvvvvv', 'mMmMmMmMmMmMmMmM', 'rrrrrrrrrrrrrrrr',
            'ssssssssssssssss', 'sSssssSssSssssSs'], 'm', 's')
    k.sleeves(['.' * 16] * 5 + ['vvvv.....vvvvvvv'[:16], 'vvvvvvvvvvvvvvvv', 'vVvvvvVvvVvvvvVv', 'mMmMmMmMmMmMmMmM'] + ['.' * 16] * 3)
    k.legs(['vvvvvvrrvvvvvvvv'] * 3 + ['vVvvvrrrvVvvvvVv'] + ['vvvvvrrrvvvvvvvv'] * 4 + ['mMmMmMmMmMmMmMmM', 'VVVVVVVVVVVVVVVV', 'oooooooooooooooo', 'oooooooooooooooo'], 'v', 'o')
    return k


ALL = (hordii, zorian, ostap, kasian, paraska, zhyva, luka, mavka, solomiia, feofan, hnat, dubyn, melaniia, izolda)


def pictures():
    return {'entity/mentor/' + f.__name__: f().img for f in ALL}


def front(img, scale=8, back=False):
    """A figure as it stands, for looking at: python tools/textures/mentors.py OUT.png"""
    out = Image.new('RGBA', (18, 34), (0, 0, 0, 0))

    def lay(box, over, at):
        for b in (box, over):
            part = img.crop((b[0], b[1], b[0] + box[2], b[1] + box[3]))
            out.alpha_composite(part, at)
    if back:
        lay((24, 8, 8, 8), (56, 8), (5, 1)); lay((32, 20, 8, 12), (32, 36), (5, 9))
        lay((44, 52, 4, 12), (60, 52), (1, 9)); lay((52, 20, 4, 12), (52, 36), (13, 9))
        lay((28, 52, 4, 12), (12, 52), (5, 21)); lay((12, 20, 4, 12), (12, 36), (9, 21))
    else:
        lay((8, 8, 8, 8), (40, 8), (5, 1)); lay((20, 20, 8, 12), (20, 36), (5, 9))
        lay((44, 20, 4, 12), (44, 36), (1, 9)); lay((36, 52, 4, 12), (52, 52), (13, 9))
        lay((4, 20, 4, 12), (4, 36), (5, 21)); lay((20, 52, 4, 12), (4, 52), (9, 21))
    return out.resize((18 * scale, 34 * scale), Image.NEAREST)


if __name__ == '__main__':
    import sys
    sheet = Image.new('RGBA', (7 * 2 * 110 + 20, 2 * 215 + 20), (74, 84, 74, 255))
    for n, f in enumerate(ALL):
        i = f().img
        for b in (0, 1):
            pic = front(i, 6, bool(b))
            sheet.alpha_composite(pic, (10 + (n % 7) * 220 + b * 108, 10 + n // 7 * 215))
    sheet.save(sys.argv[1])

"""Potion sickness: the old scene (a worn-out head, red potions around it, pink curls above) drawn cleanly on 32x32."""
from PIL import Image

C = {'k': '0c0a10', 'H': '4a3220', 'h': '2c1c10', 'I': '5e4229', 's': 'c39074', 'S': 'dcab8c', 'd': '9a6a50', 'D': '7a503c',
     'e': '1c1420', 'W': 'f0ecf4', 'v': '6a4a9c', 'p': '8a6490', 'n': 'a8705a', 'b': '5a341c', 'm': '2a0f10', 't': 'e0707c',
     'c': 'a8743c', 'C': '7c5226', 'g': 'a9c0cc', 'G': 'e6f2f6', 'q': '71889a', 'r': 'd8302c', 'R': 'ff7466', 'o': '98181e',
     'P': 'f09c9c', 'Q': 'c85456'}
HEAD = '''
.kkkkkkkkkkkkkkk.
khhhIIHHHHHHHHHHk
khhhIHHHHHHHHHHHk
khhhHHHHHHHHHHHHk
khhhHHhhhhhhhhHHk
khhhHhSSSSSSsshHk
khhhhSSSSSSSssshk
khhdsssbssssbsssk
khhdsbbssssssbbsk
khDdseeessssee esk
kdDdsWveSsssWvesk
kdDdspppsnnspppsk
kDDdssssnnnnssssk
kDDdsssbbbbbbssdk
kDDddsbmmmmmmbsdk
kDDdddbbmttmbbddk
.kkkkkkkkttkkkkk.
.........kk......'''.replace(' ', '')
UP = '''
..kkk..
..kcCk.
.kGggk.
..kGk..
..kgk..
.kGgqk.
kGgggqk
krRrrok
kRrrrok
krrrook
.kkkkk.'''
LYING = '''
..kkkkk....
.kGgggqkkk.
kGgggggggck
krRrrrqqkCk
krrrrookkk.
.kkkkkk....'''
CURL = '''
.PPPP..
PP..PP.
P.PP.P.
P.QP.P.
.PP..PP
....PP.
...PP..
...P...
...QP..'''
STEAM = '''
..QQ
.QQ.
.Q..
.QQ.
..QQ
..Q.
.QQ.'''


def picture():
    img = Image.new('RGBA', (32, 32))

    def put(rows, x0, y0, flip=False):
        for y, row in enumerate(rows.strip('\n').split('\n')):
            for x, c in enumerate(row[::-1] if flip else row):
                if c != '.':
                    h = C[c]
                    img.putpixel((x0 + x, y0 + y), tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,))
    put(CURL, 5, 0)
    put(STEAM, 14, 1)
    put(CURL, 20, 0, True)
    put(HEAD, 7, 9)
    put(UP, 0, 15)
    put(UP, 25, 13)
    put(LYING, 2, 26)
    put(LYING, 19, 26, True)
    return img

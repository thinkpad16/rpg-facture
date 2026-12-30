"""Draws every picture of these scripts and puts it into the mod: python tools/textures/install.py [--check]"""
import importlib
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
ASSETS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets')


def place(name):
    if name == 'mob_effect/potion_sickness':
        return os.path.join(ASSETS, 'potions_ld', 'textures', name + '.png')
    return os.path.join(ASSETS, 'mod_template', 'textures', name + '.png' if name.startswith(('mob_effect/', 'gui/', 'block/', 'entity/')) else os.path.join('item', name + '.png'))


def main():
    n = 0
    for module in ('ores', 'royal', 'quest', 'single', 'brew', 'circle', 'ether', 'mentors'):
        for name, img in importlib.import_module(module).pictures().items():
            path = os.path.normpath(place(name))
            print('new ' if not os.path.exists(path) else 'over', os.path.relpath(path, ASSETS)) if '--check' in sys.argv else img.save(path, optimize=True)
            n += 1
    print(n, 'pictures')


if __name__ == '__main__':
    main()

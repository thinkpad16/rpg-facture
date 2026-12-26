"""Writes the RPG weapons' spells, tags, combat presets, item models, forging recipes and names from the tables next to it.

  python tools/weapons/weapon_gen.py [--art FOLDER] [--art2 FOLDER] [--art3 MODELS STAVES]   (FOLDER: the owner's art, only to copy it again: the icons in the mod were cleaned by hand since.
  --art has remnant_rpg_addon, --art2 the flat pictures of the second pack, --art3 the assets/elden_rpg folder and the folder of staves)
"""
import json, os, re, shutil, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import catalog as C, catalog3 as T, passives as S, names as N, passives3, names3, upgrade, cooldowns
cooldowns.apply(S.P)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources')
MOD = 'mod_template'
PRESET = {'claw': 'claw', 'heal_staff': 'staff', 'fist': 'fist'}
TAG = {'claw': 'dagger', 'fist': 'dagger', 'scythe': 'glaive', 'battlestaff': 'glaive', 'staff': 'damage_staff', 'heal_staff': 'healing_staff'}
BASE = {'claymore': 'claymore', 'sword': 'handheld', 'dagger': 'dagger', 'double_axe': 'double_axe', 'spear': 'spear', 'scythe': 'scythe',
        'battlestaff': 'staff', 'staff': 'staff', 'heal_staff': 'staff', 'sickle': 'dagger', 'glaive': 'scythe'}
FISTS = ('claw', 'fist')
V, M = 'minecraft:', 'mod_template:'
# forged series: metal and the parts every piece of the series shares, then what each type adds
METAL = {'scrap': V + 'iron_ingot', 'ward': V + 'iron_ingot', 'grove': M + 'verdantite_ingot', 'sunlord': V + 'netherite_ingot', 'root': M + 'verdantite_ingot', 'waste': V + 'netherite_ingot'}
THEME = {'scrap': {V + 'flint': 2}, 'ward': {V + 'diamond': 3, V + 'iron_nugget': 2}, 'grove': {V + 'bone': 2, V + 'amethyst_shard': 2},
         'sunlord': {V + 'gold_ingot': 1, V + 'blaze_powder': 2}, 'root': {V + 'nether_wart': 3, V + 'fermented_spider_eye': 1}, 'waste': {V + 'rabbit_hide': 1, V + 'quartz': 2}}
SHAPE = {'claymore': (5, {V + 'stick': 1, V + 'leather': 2}), 'double_axe': (5, {V + 'stick': 2, V + 'leather': 1}), 'scythe': (4, {V + 'stick': 2, V + 'string': 1}),
         'battlestaff': (3, {V + 'stick': 3, V + 'leather': 1}), 'hammer': (5, {V + 'stick': 2, V + 'chain': 1}), 'mace': (4, {V + 'stick': 1, V + 'chain': 2}),
         'spear': (3, {V + 'stick': 2, V + 'leather': 1})}

def rows():
    for key, tier, st, lvl, strikes, pas, rs in C.SERIES:
        for id, pic, typ, uk, en in rs: yield id, pic, typ, uk, en, (key, st, lvl, strikes)
    for id, typ, pas, uk, en in C.NAMED: yield id, id, typ, uk, en, None
def rows2():
    for key, tier, pas, rs in C.SERIES2: yield from rs
    for id, pic, typ, pas, uk, en in C.NAMED2: yield id, pic, typ, uk, en
def shields():  # id, picture, uk, en
    for key, tier, pas, rs in T.SHIELDS: yield from rs
    for id, pic, pas, uk, en in T.NAMED_SHIELDS: yield id, pic, uk, en
def rows3():  # the third pack without its shields
    for id, pool, pas, uk, en in T.STAVES: yield id, id, 'heal_staff' if pool == 'healing' else 'staff', uk, en
    for id, pic, typ, pas, uk, en in T.HEAVY: yield id, pic, typ, uk, en
def out(path, data):
    p = os.path.join(ROOT, path); os.makedirs(os.path.dirname(p), exist_ok=True)
    s = json.dumps(data, ensure_ascii=False, indent=2) + '\n'
    if os.path.exists(p) and open(p, encoding='utf8').read() == s: return
    open(p, 'w', encoding='utf8', newline='\n').write(s)

def art(top):
    src = top + '/remnant_rpg_addon'; more = top + '/rpg_series_addon_40'
    tex = os.path.join(ROOT, 'assets', MOD, 'textures', 'item', 'weapon'); os.makedirs(tex, exist_ok=True)
    fix = lambda s, pic, id: s.replace('remnant_rpg:item/base/', MOD + ':item/weapon_base/').replace('remnant_rpg:item/' + pic, MOD + ':item/weapon/' + id)
    for f in os.listdir(src + '/2d_display_jsons/base'):
        s = open(src + '/2d_display_jsons/base/' + f, encoding='utf8').read()
        out(f'assets/{MOD}/models/item/weapon_base/{f}', json.loads(fix(s, '\0', '')))
    for id, pic, typ, *_ in rows():
        if not os.path.exists(f'{src}/2d_textures/{pic}.png') and not os.path.exists(f'{src}/assets/remnant_rpg/models/item/{pic}.json'):
            fix2 = lambda s: json.loads(s.replace('rpg_addon:item/' + pic, MOD + ':item/weapon/' + id))
            m = fix2(open(f'{more}/assets/rpg_addon/models/item/{pic}.json', encoding='utf8').read()); m.pop('groups', None); m.pop('credit', None)
            shutil.copyfile(f'{more}/assets/rpg_addon/textures/item/{pic}.png', f'{tex}/{id}.png')
            assert 'rpg_addon' not in json.dumps(m), id
            out(f'assets/{MOD}/models/item/{id}.json', m); continue
        solid = f'{src}/assets/remnant_rpg/models/item/{pic}.json'; flat = f'{src}/2d_display_jsons/{pic}.json'
        if os.path.exists(solid):
            m = json.loads(fix(open(solid, encoding='utf8').read(), pic, id)); m.pop('groups', None); m.pop('credit', None)
            shutil.copyfile(f'{src}/assets/remnant_rpg/textures/item/{pic}.png', f'{tex}/{id}.png')
        else:
            m = json.loads(fix(open(flat, encoding='utf8').read(), pic, id)) if os.path.exists(flat) else \
                {'parent': f'{MOD}:item/weapon_base/{BASE[typ]}_32', 'textures': {'layer0': f'{MOD}:item/weapon/{id}'}}
            shutil.copyfile(f'{src}/2d_textures/{pic}.png', f'{tex}/{id}.png')
        assert 'remnant' not in json.dumps(m), id
        out(f'assets/{MOD}/models/item/{id}.json', m)

def art2(top):
    tex = os.path.join(ROOT, 'assets', MOD, 'textures', 'item', 'weapon')
    for id, pic, typ, *_ in rows2():
        shutil.copyfile(f'{top}/{pic}.png', f'{tex}/{id}.png'); layer = {'layer0': f'{MOD}:item/weapon/{id}'}
        if typ == 'short_bow':
            out(f'assets/{MOD}/models/item/{id}.json', {'parent': f'{MOD}:item/weapon_base/bow_32', 'textures': layer, 'overrides':
                [{'predicate': {'pulling': 1, **({'pull': k} if k else {})}, 'model': f'{MOD}:item/{id}_pulling_{i}'} for i, k in enumerate((0, 0.65, 0.9))]})
            for i in range(3): out(f'assets/{MOD}/models/item/{id}_pulling_{i}.json', {'parent': f'{MOD}:item/{id}', 'textures': {'layer0': f'{MOD}:item/weapon/{id}_pulling_{i}'}})
        else: out(f'assets/{MOD}/models/item/{id}.json', {'parent': 'minecraft:item/generated' if typ in FISTS else f"{MOD}:item/weapon_base/{'staff' if id == 'black_steel_twins' else BASE[typ]}_32", 'textures': layer})
    hand = lambda r, t, s: {'rotation': r, 'translation': t, 'scale': [s] * 3}
    out(f'assets/{MOD}/models/item/weapon_base/bow_32.json', {'parent': 'minecraft:item/generated', 'display': {
        'thirdperson_righthand': hand([-80, 260, -40], [-1, -2, 2.5], 1.05), 'thirdperson_lefthand': hand([-80, -280, 40], [-1, -2, 2.5], 1.05),
        'firstperson_righthand': hand([0, -90, 25], [1.13, 3.2, 1.13], 0.72), 'firstperson_lefthand': hand([0, 90, -25], [1.13, 3.2, 1.13], 0.72)}})

def art3(top, staves):
    tex = os.path.join(ROOT, 'assets', MOD, 'textures', 'item', 'weapon'); hand = lambda r, t: {'rotation': r, 'translation': t, 'scale': [1, 1, 1]}
    def solid(pic, id):
        m = json.load(open(f'{top}/models/item/{pic}.json', encoding='utf8')); ref, = {v for v in m['textures'].values()}
        shutil.copyfile(f"{top}/textures/item/{ref.split('item/')[1]}.png", f'{tex}/{id}.png')
        for k in ('credit', 'groups', 'format_version'): m.pop(k, None)
        m['textures'] = {k: f'{MOD}:item/weapon/{id}' for k in m['textures']}; assert 'elden' not in json.dumps(m), id
        return m
    for id, pic, uk, en in shields():
        m = solid(pic, id); m['overrides'] = [{'predicate': {'blocking': 1}, 'model': f'{MOD}:item/{id}_blocking'}]; out(f'assets/{MOD}/models/item/{id}.json', m)
        d = m['display']; size = lambda v: d.get(v, {}).get('scale', [1, 1, 1])
        out(f'assets/{MOD}/models/item/{id}_blocking.json', {'parent': f'{MOD}:item/{id}', 'display': {k: {**hand(*v), 'scale': size(k)} for k, v in {
            # the raised pose of Paladins and Arsenal: their shields have the same handle in the same place
            'thirdperson_righthand': ([-135, -45, -180], [0, -1.5, 1.5]), 'thirdperson_lefthand': ([45, 45, 0], [0, -1.5, 1.5]),
            'firstperson_righthand': ([0, -90, 0], [0, -1, -1]), 'firstperson_lefthand': ([0, 90, 0], [0, -1, -1])}.items()}})
    for id, pic, *_ in T.HEAVY: out(f'assets/{MOD}/models/item/{id}.json', solid(pic, id))
    for id, pic in T.WORN.items():  # the old worn model stays next to it for comparison
        out(f'assets/{MOD}/models/item/{id}_worn.json', solid(pic, id + '_worn'))
    for id, *_ in T.STAVES:
        shutil.copyfile(f'{staves}/{id}.png', f'{tex}/{id}.png')
        out(f'assets/{MOD}/models/item/{id}.json', {'parent': f'{MOD}:item/weapon_base/staff_32', 'textures': {'layer0': f'{MOD}:item/weapon/{id}'}})

def data():
    tags = {'shield': [id for id, *_ in shields()]}
    out('data/c/tags/item/shields.json', {'values': [{'id': M + i, 'required': False} for i in tags['shield']]})
    for id, pic, typ, uk, en in rows3():
        tags.setdefault(TAG.get(typ, typ), []).append(id); out(f'data/{MOD}/weapon_attributes/{id}.json', {'parent': 'bettercombat:' + PRESET.get(typ, typ)})
    for id, pool, *_ in T.STAVES: out(f'data/{MOD}/tags/spell/weapon/{id}.json', {'values': [{'id': '#' + p, 'required': False} for p in T.POOLS[pool]]})
    for id, pic, typ, uk, en in rows2():
        tags.setdefault(TAG.get(typ, typ), []).append(id)
        if typ != 'short_bow': out(f'data/{MOD}/weapon_attributes/{id}.json', {'parent': 'bettercombat:' + C.SWING.get(id, PRESET.get(typ, typ))})
    for id, pic, typ, uk, en, forged in rows():
        tags.setdefault(TAG.get(typ, typ), []).append(id)
        out(f'data/{MOD}/weapon_attributes/{id}.json', {'parent': 'bettercombat:' + PRESET.get(typ, typ)})
        if id in C.STAFFS:
            out(f'data/{MOD}/tags/spell/weapon/{id}.json', {'values': [{'id': '#paladins:weapon/' + p if p == 'holy_staff' else '#wizards:weapon/' + p, 'required': False} for p in C.STAFFS[id]]})
        if forged:
            key, st, lvl, strikes = forged; n, shape = SHAPE[typ]; parts = dict(shape)
            for k, v in THEME[key].items(): parts[k] = parts.get(k, 0) + v
            if id == 'ward_pike': parts[V + 'stick'] += 1
            n -= METAL[key].endswith('netherite_ingot') or METAL[key].startswith(M)
            out(f'data/{MOD}/recipe/forging/{MOD}__{id}.json', {'type': M + 'forging',
                'fabric:load_conditions': [{'condition': 'fabric:registry_contains', 'registry': 'minecraft:item', 'values': [M + id]}],
                'result': M + id, 'kind': 'weapon', 'tier': st, 'level': lvl, 'strikes': strikes, 'metal': {'item': METAL[key], 'count': n},
                'parts': [{'item': k, 'count': v} for k, v in parts.items()]})
    for t, ids in tags.items():
        out(f'data/rpg_series/tags/item/weapon_type/{t}.json', {'values': [{'id': M + i, 'required': False} for i in ids]})
    for id, sp in S.P.items(): out(f'data/{MOD}/spell/{id}.json', sp)

def lang():
    keys = {}
    for t, v in N.TABS.items(): keys[f'itemGroup.{MOD}.{t}'] = v
    for id, pic, typ, uk, en, _ in rows(): keys[f'item.{MOD}.{id}'] = (uk, en)
    for id, pic, typ, uk, en in rows2(): keys[f'item.{MOD}.{id}'] = (uk, en)
    for id, pic, typ, uk, en in rows3(): keys[f'item.{MOD}.{id}'] = (uk, en)
    for id, pic, uk, en in shields(): keys[f'item.{MOD}.{id}'] = (uk, en)
    for id, pair in N.CREATURES.items(): keys[f'entity.{MOD}.{id}'] = pair
    for id, (uk, en, duk, den) in N.EFFECTS.items():
        keys[f'effect.{MOD}.{id}'] = (uk, en); keys[f'effect.{MOD}.{id}.description'] = (duk, den)
    partner = {v: k for k, v in {**C.PARTNERS, **T.PARTNERS}.items()} | T.CALLED; partner['blood_hex_burst'] = 'blood_hex'; partner['hound_dash_cut'] = 'hound_dash'
    for id in S.P:
        uk, en, duk, den = N.PASSIVES[partner.get(id, id)]
        keys[f'spell.{MOD}.{id}.name'] = (uk, en)
        if id not in partner: keys[f'spell.{MOD}.{id}.description'] = (duk, den)
    for i, f in enumerate(('uk_ua', 'en_us')):
        p = os.path.join(ROOT, 'assets', MOD, 'lang', f + '.json'); s = open(p, encoding='utf8', newline='').read(); nl = '\r\n' if '\r\n' in s else '\n'
        new = []
        for k, v in keys.items():
            line = '  ' + json.dumps(k) + ': ' + json.dumps(v[i], ensure_ascii=False)
            s, n = re.subn(r'^  ' + re.escape(json.dumps(k)) + r': .*?(,?)(?=\r?$)', lambda m: line + m.group(1), s, count=1, flags=re.M)
            if not n: new.append(line)
        if new:
            end = s.rstrip().rindex('}'); body = s[:end].rstrip()
            s = body + ',' + nl + (',' + nl).join(new) + nl + '}' + nl
        json.loads(s); open(p, 'w', encoding='utf8', newline='').write(s)

if __name__ == '__main__':
    used = {s[5] for s in C.SERIES} | {r[2] for r in C.NAMED} | {s[2] for s in C.SERIES2} | {r[3] for r in C.NAMED2}
    used |= {s[2] for s in T.SHIELDS} | {r[2] for r in T.NAMED_SHIELDS} | {r[2] for r in T.STAVES} | {r[3] for r in T.HEAVY}
    assert len(used) == 46 + 48 + 59 and used == set(N.PASSIVES), used ^ set(N.PASSIVES)
    assert set(S.P) == used | set(C.PARTNERS.values()) | set(T.PARTNERS.values()) | set(T.CALLED) | {'blood_hex_burst', 'hound_dash_cut'}, set(S.P) ^ used
    if '--art' in sys.argv: art(sys.argv[sys.argv.index('--art') + 1])
    if '--art2' in sys.argv: art2(sys.argv[sys.argv.index('--art2') + 1])
    if '--art3' in sys.argv: art3(*sys.argv[sys.argv.index('--art3') + 1:][:2])
    if {'--art', '--art2', '--art3'} & set(sys.argv):
        import grip; grip.write()
    data(); lang()
    print('weapons', len(list(rows())) + len(list(rows2())) + len(list(rows3())) + len(list(shields())), 'spells', len(S.P), 'effects', len(N.EFFECTS))

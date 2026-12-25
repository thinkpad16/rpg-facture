"""Writes docs/WEAPONS_UK.md, the owner's list of the RPG weapons: python -X utf8 -B tools/weapons/guide.py"""
import json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import catalog as C, catalog3 as T, names as N, names3
TOP = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'); SP = TOP + '/src/main/resources/data/mod_template/spell/'
TYPE = {'claymore': 'дворучний меч', 'sword': 'меч', 'dagger': 'кинджал', 'claw': 'кігті', 'double_axe': 'дворучна сокира', 'spear': 'спис', 'scythe': 'коса', 'battlestaff': 'бойовий посох',
        'staff': 'посох шкоди', 'heal_staff': 'посох зцілення', 'hammer': 'молот', 'mace': 'булава', 'sickle': 'серп', 'glaive': 'глефа', 'fist': 'кулак', 'short_bow': 'короткий лук'}
JAVA = open(TOP + '/src/main/java/com/example/mod_template/weapon/WeaponEffects.java', encoding='utf8').read()
def strength(id):  # the first attribute of the effect, as a share
    m = re.search(r'"' + id + r'"[^;]*?(?:times\([^,]+,\s*|force\()(-?[\d.]+)f?\)', JAVA, re.S); return num(abs(float(m[1])) * 100) + '%' if m else 'частину'
num = lambda x: ('%.2f' % x).rstrip('0').rstrip('.').replace('.', ',')
def words(p):
    d = json.load(open(SP + p + '.json', encoding='utf8')); acts = [i['action'] for i in d.get('impacts', [])]; eff = [a['status_effect'] for a in acts if a.get('status_effect')]
    trig = d['passive']['triggers'][0]; dl = d.get('deliver', {})
    pct = lambda kind: next((num(a[kind].get('spell_power_coefficient', 0) * 100) + '% сили' for a in acts if a.get(kind)), '?')
    cloud = (dl.get('clouds') or [dl.get('cloud') or {}])[0]
    val = {'damage': pct('damage'), 'heal': pct('heal'), 'trigger_chance': num(trig.get('chance', 1) * 100) + '%', 'cloud_duration': num(cloud.get('time_to_live_seconds', 0)), 'impact_range': num(d.get('area_impact', {}).get('radius', 0)),
           'effect_duration': num(eff[0].get('duration', 0)) if eff else '?', 'effect_duration_1': num(eff[1].get('duration', 0)) if len(eff) > 1 else '?', 'effect_amplifier_cap': str(int(eff[0].get('amplifier_cap', 0)) + 1) if eff else '?',
           'summon_duration': num(next((a['summon']['behaviour']['lifespan']['active_seconds'] for a in acts if a.get('summon')), 0)),
           'stash_duration': num(dl.get('stash_effect', {}).get('duration', 0))}
    text = re.sub(r'\{([^}|]+)(\|[^}]*)?\}', lambda m: val.get(m[1], '…') if m[1] != 'effect' else strength(m[2].split(':')[1].split('|')[0]), N.PASSIVES[p][2]).replace('%%', '%')
    cd = d.get('cost', {}).get('cooldown', {}).get('duration'); return f'**{N.PASSIVES[p][0]}.** {text}' + (f' Відновлення {num(cd)} с.' if cd and not text.startswith('Раз на') else '')
L = ['# Зброя в стилі RPG Series', '', 'Сім вкладок творчого режиму: серії (кує коваль), іменна зброя, нові серії, нова іменна, щити, посохи магів, молоти й рукавиці (усі, крім перших серій, без рецептів). Усе підключено як аддон: навички зброї, пасивки Spell Engine, комбо й дальність Better Combat, типи зброї RPG Series.', '',
     '- Потрібен Spell Engine (і Better Combat для комбо). Без Spell Engine мод запускається, а цієї зброї просто немає.',
     '- Числа зброї: `config/mod_template/weapons.json`, луків: `config/mod_template/weapon_bows.json`, ефектів: `config/mod_template/weapon_effects.json`.',
     '- «Остання атака в комбо» рахується за комбо Better Combat. У списа й молота в комбо одна атака, тому там частоту тримає відновлення.', '',
     '## Серії: кує коваль', '', '| Рівень коваля | Зброя | ID | Пасивка |', '|---|---|---|---|']
for key, tier, st, lvl, strikes, pas, rs in C.SERIES:
    for id, pic, typ, uk, en in rs: L.append(f'| {lvl} | {uk} ({TYPE[typ]}) | `mod_template:{id}` | {N.PASSIVES[pas][0]} |')
L += ['', '**Пасивки серій**', ''] + ['- ' + words(p) for p in dict.fromkeys(s[5] for s in C.SERIES)]
L += ['', '## Іменна зброя: без рецептів і без луту', '', 'Видай її босам або зроби рецепт у редакторі. Команда: `/give @p mod_template:<id>`.', '', '| Зброя | ID | Пасивка |', '|---|---|---|']
L += [f'| {uk} ({TYPE[typ]}) | `mod_template:{id}` | {words(pas)} |' for id, typ, pas, uk, en in C.NAMED]
L += ['', '## Нові серії: без рецептів і без луту', '', '| Серія | Зброя | ID | Пасивка |', '|---|---|---|---|']
SER = {'outlaw': 'Вольниця', 'arena': 'Арена', 'duelist': 'Фехтувальники', 'bone': 'Кістяна', 'rune': 'Рунописна', 'ghost': 'Духи'}
for key, tier, pas, rs in C.SERIES2:
    for id, pic, typ, uk, en in rs: L.append(f'| {SER[key]} | {uk} ({TYPE[typ]}) | `mod_template:{id}` | {N.PASSIVES[pas][0]} |')
L += ['', '**Пасивки нових серій**', ''] + ['- ' + words(s[2]) for s in C.SERIES2]
L += ['', '## Нова іменна зброя: без рецептів і без луту', '', '| Зброя | ID | Пасивка |', '|---|---|---|']
L += [f'| {uk} ({TYPE[typ]}) | `mod_template:{id}` | {words(pas)} |' for id, pic, typ, pas, uk, en in C.NAMED2]
L += ['', '## Щити: без рецептів і без луту', '', 'Потрібен Shield API (він є в Paladins and Priests). Пасивка щита спрацьовує, коли блокуєш удар.', '', '| Щит | ID | Пасивка |', '|---|---|---|']
L += [f'| {uk} | `mod_template:{id}` | {words(pas) if n == 0 else N.PASSIVES[pas][0]} |' for key, tier, pas, rs in T.SHIELDS for n, (id, pic, uk, en) in enumerate(rs)]
L += [f'| {uk} | `mod_template:{id}` | {words(pas)} |' for id, pic, pas, uk, en in T.NAMED_SHIELDS]
POWER = {'fire': 'вогонь', 'frost': 'мороз', 'arcane': 'тайна магія', 'healing': 'зцілення', 'water': 'вода', 'wind': 'вітер', 'earth': 'земля', 'blood': 'усі бойові школи й душі'}
L += ['', '## Посохи магів: без рецептів і без луту', '', '| Посох | Школа | ID | Пасивка |', '|---|---|---|---|']
L += [f'| {uk} | {POWER[pool]} | `mod_template:{id}` | {words(pas)} |' for id, pool, pas, uk, en in T.STAVES]
L += ['', '## Молоти й рукавиці: без рецептів і без луту', '', '| Зброя | ID | Пасивка |', '|---|---|---|']
L += [f'| {uk} ({TYPE[typ]}) | `mod_template:{id}` | {words(pas)} |' for id, pic, typ, pas, uk, en in T.HEAVY]
L += ['', '## Прикликані істоти', '', "Здоров'я, швидкість і сила: `config/mod_template/summoned_entities.json`.", ''] + [f'- {uk}: `mod_template:{id}`' for id, (uk, en) in N.CREATURES.items()]
open(TOP + '/docs/WEAPONS_UK.md', 'w', encoding='utf8', newline='\n').write('\n'.join(L) + '\n'); print(len(L))

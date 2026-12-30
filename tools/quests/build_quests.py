"""Builds the mentors' quests from tools/quests/stories/*.txt: quest data, NPCs_LD dialogs, presets and dialog words,
the mod's own lang keys and the quest items' models. Run: python tools/quests/build_quests.py (add --check to only check).

A story file:
  ~ id | uk | en | skin          a mentor (the first holds entry/gate quests, the second rank/master ones)
  hi0/hi/hi9/full/me/idle uk || en   greetings: stranger, own, everything done, no free slot; about oneself; idle bubbles
  item id | template:palette | uk | en | uk desc | en desc
  = gate_1 | uk | en | coins | item*count, ...
  . offer page      + the player's yes      part [by=mentor]      # task | uk | en
  ? reminder        ! page when handed in   @ value | uk | en | uk reply | en reply   (a choice)
  [value] or [quest=value] before a page's text: only for whoever chose that before
Tasks: deed <deed> <n> | bring <n> <ids> [*stars] | find <item> | visit | kill <n> <mobs|any>, then b=<places> y<n y>n t=<time> w=<weather>
"""
import glob
import json
import os
import re
import shutil
import sys

sys.path.insert(0, os.path.dirname(__file__))
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources')
DATA = os.path.join(ROOT, 'data', 'mod_template')
ASSETS = os.path.join(ROOT, 'assets', 'mod_template')
CHECK = '--check' in sys.argv

BIOMES = {
    'forest': ['#minecraft:is_forest', '#c:is_forest'], 'taiga': ['#minecraft:is_taiga', '#c:is_taiga'],
    'jungle': ['#minecraft:is_jungle', '#c:is_jungle'], 'savanna': ['#minecraft:is_savanna', '#c:is_savanna'],
    'hills': ['#minecraft:is_hill', '#c:is_hill', '#minecraft:is_mountain', '#c:is_mountain'],
    'mountain': ['#minecraft:is_mountain', '#c:is_mountain'], 'river': ['#minecraft:is_river', '#c:is_river'],
    'ocean': ['#minecraft:is_ocean', '#c:is_ocean'], 'beach': ['#minecraft:is_beach', '#c:is_beach'],
    'badlands': ['#minecraft:is_badlands', '#c:is_badlands'], 'swamp': ['#c:is_swamp', 'minecraft:swamp', 'minecraft:mangrove_swamp'],
    'desert': ['#c:is_desert', 'minecraft:desert'], 'snowy': ['#c:is_snowy', '#c:is_icy'],
    'plains': ['#c:is_plains', 'minecraft:plains', 'minecraft:sunflower_plains'],
    'flower': ['#c:is_floral', 'minecraft:flower_forest', 'minecraft:meadow', 'minecraft:sunflower_plains', 'minecraft:cherry_grove'],
}
KINDS = {'deed', 'bring', 'find', 'visit', 'kill'}
COMMON = {
    'yes_not': ('Ще не час.', 'Not yet.'), 'bye': ('Бувай.', 'Bye.'), 'about': ('Розкажи про себе.', 'Tell me about yourself.'),
    'how': ('Як тут усе влаштовано?', 'How does it all work here?'), 'thanks': ('Дякую.', 'Thank you.'), 'go': ('Уже йду.', 'On my way.'),
    'lost': ('Я не маю знайденої речі...', "I don't have the thing I found..."),
    'lost_reply': ('Буває. Така річ не зникає назавжди: пошукай іще раз там само, вона знову чекає лише на тебе.',
                   "It happens. A thing like that never vanishes for good: look in the same place again, it's waiting only for you."),
    'how_low': ('Інколи ремесло впирається в поріг, і рівень не росте, доки не виконаєш моє прохання. Досвід тим часом не '
                'пропадає, а збирається в запас. Усе потрібне записано в журналі завдань і в меню професій.',
                'Sometimes the craft meets a gate, and your level will not grow until you do what I ask. Meanwhile your experience '
                "isn't lost: it gathers in reserve. Everything you need is written in the quest journal and in the profession menu."),
    'how_high': ('Перед кожним рангом майстерності я даю випробування, а ціна рангу та сама, що й була: її платять за королівським '
                 'столом. А ще є моя власна історія, її можна пройти будь-коли.',
                 'Before every rank of mastery I set a trial; the price of the rank is the same as ever and is paid at the royal '
                 'table. And there is my own story too, whenever you wish.'),
    'call': ('{player}! Маю для тебе справу.', '{player}! I have something for you.'),
    'call_ready': ('{player}! Ну що, вийшло?', '{player}! Well, did it work out?'),
}
faults = []


def fault(where, what):
    faults.append(f'{where}: {what}')


def pair(s, where):
    p = [x.strip() for x in s.split('||')]
    if len(p) != 2 or not all(p):
        fault(where, 'needs «uk || en»: ' + s[:60])
        return (s, s)
    if p[0].count('{player}') != p[1].count('{player}'):
        fault(where, 'one language says the name, the other does not')
    return tuple(p)


def ns(i):
    return i if ':' in i else 'minecraft:' + i


def task(s, where):
    parts = [x.strip() for x in s.split('|')]
    if len(parts) != 3:
        fault(where, 'a task needs «spec | uk | en»: ' + s[:60])
        return None
    w = parts[0].split()
    kind = w.pop(0)
    t = {'type': kind}
    if kind not in KINDS:
        fault(where, 'unknown task ' + kind)
    if kind == 'deed':
        t['deed'], t['count'] = w.pop(0), int(w.pop(0))
    elif kind == 'bring':
        t['count'] = int(w.pop(0))
        t['items'] = ['#' + ns(i[1:]) if i[0] == '#' else ns(i) for i in w.pop(0).split(',')]
        if w and w[0].startswith('*'):
            t['stars'] = int(w.pop(0)[1:])
    elif kind == 'find':
        t['find'] = w.pop(0)
    elif kind == 'kill':
        t['count'] = int(w.pop(0))
        mobs = w.pop(0)
        if mobs != 'any':
            t['mobs'] = mobs.split(',')
    place = {}
    for x in w:
        if x.startswith('b='):
            place['biomes'] = list(dict.fromkeys(b for k in x[2:].split(',') for b in BIOMES[k]))
        elif x.startswith('y<'):
            place['max_y'] = int(x[2:]) - 1
        elif x.startswith('y>'):
            place['min_y'] = int(x[2:]) + 1
        elif x.startswith('t='):
            place['time'] = x[2:]
        elif x.startswith('w='):
            place['weather'] = x[2:]
        else:
            fault(where, 'cannot read ' + x)
    if place:
        t['where'] = place
    if kind == 'visit' and not place:
        fault(where, 'a visit to nowhere')
    return {'json': t, 'uk': parts[1], 'en': parts[2]}


def read(path):
    prof = os.path.basename(path)[:-4]
    mentors, items, quests = [], [], []
    m = q = part = None
    last = None
    for no, line in enumerate(open(path, encoding='utf8'), 1):
        line = line.strip()
        if not line:
            continue
        at = f'{prof}.txt:{no}'
        head, _, rest = line.partition(' ')
        if line.startswith('['):
            head, rest = last, line
        if head == '~':
            i, uk, en, skin = [x.strip() for x in rest.split('|')]
            m = {'id': i, 'uk': uk, 'en': en, 'skin': skin, 'idle': [], 'prof': prof, 'high': bool(mentors)}
            mentors.append(m)
        elif head in ('hi0', 'hi', 'hi9', 'full', 'me'):
            m[head] = pair(rest, at)
        elif head == 'idle':
            m['idle'].append(pair(rest, at))
        elif head == 'item':
            i, look, uk, en, duk, den = [x.strip() for x in rest.split('|')]
            items.append({'id': i, 'look': look, 'uk': uk, 'en': en, 'duk': duk, 'den': den})
        elif head == '=':
            name, uk, en, coins, gifts = [x.strip() for x in rest.split('|')]
            q = {'name': name, 'uk': uk, 'en': en, 'coins': int(coins), 'mentor': m['id'], 'prof': prof, 'offer': [], 'parts': [], 'choices': [],
                 'gifts': [(g.split('*')[0].strip(), int(g.split('*')[1])) for g in gifts.split(',') if g.strip()]}
            quests.append(q)
            part = None
        elif head == '+':
            q['yes'] = pair(rest, at)
        elif head == 'part':
            part = {'by': rest[3:] if rest.startswith('by=') else m['id'], 'tasks': [], 'done': [], 'at': at}
            q['parts'].append(part)
        elif head == '#':
            if part is None:
                part = {'by': m['id'], 'tasks': [], 'done': [], 'at': at}
                q['parts'].append(part)
            t = task(rest, at)
            if t:
                part['tasks'].append(t)
        elif head == '?':
            part['remind'] = pair(rest, at)
        elif head in ('.', '!'):
            cond = None
            c = re.match(r'\[([a-z_0-9]+)(?:=([a-z]+))?\]\s*(.*)', rest)
            if c:
                cond, rest = (c[1], c[2]) if c[2] else (None, c[1]), c[3]
                if cond[0] is None:
                    owner = [x for x in quests if any(v[0] == cond[1] for v in x['choices'])]
                    if not owner:
                        fault(at, 'nobody chose ' + cond[1])
                        continue
                    cond = (owner[-1]['name'], cond[1])
            (q['offer'] if head == '.' else part['done']).append((pair(rest, at), cond))
            last = head
        elif head == '@':
            v = [x.strip() for x in rest.split('|')]
            if len(v) != 5:
                fault(at, 'a choice needs 5 fields')
            q['choices'].append(v)
        else:
            fault(at, 'cannot read: ' + line[:60])
    for x in quests:
        for need in ('yes',):
            if need not in x:
                x['yes'] = ('Приймаю.', 'I accept.')
        for i, p in enumerate(x['parts']):
            if not p['tasks'] or not p['done'] or 'remind' not in p:
                fault(p['at'], f'{x["name"]} part {i + 1} is not whole')
    return prof, mentors, items, quests


# inks that are read on the parchment of the talk and of the bubbles
CALL, READY = '9A3A00', '2C6414'


class Dialog:
    """One mentor's NPCs_LD dialog graph."""

    def __init__(self, mentor, lang):
        self.m, self.lang = mentor, lang
        self.nodes, self.edges, self.y, self.n = [], [], 0, 0
        self.quest, self.groups = None, {}  # which quest's group the node goes to

    def text(self, key, words, color=None):
        k = f'mod_template.{key}'
        self.lang['uk'][k], self.lang['en'][k] = words
        t = '{t:' + k + '}'
        return f'{{#{color}}}{t}{{/}}' if color else t

    def node(self, kind, x, y=None, **more):
        self.n += 1
        i = more.pop('id', None) or f'{kind}_{self.n}'
        self.nodes.append({'type': 'npcs_ld:' + kind, 'id': i, 'pos': {'x': x, 'y': self.y if y is None else y}, **more})
        if self.quest:
            self.groups.setdefault(self.quest, set()).add(i)
        return i

    def edge(self, a, b, port=None, to_port=None):
        e = {'from': a, 'to': b}
        if port:
            e['from_port'] = port
        if to_port:
            e['to_port'] = to_port
        self.edges.append(e)

    def cond(self, x, **c):
        return self.node('condition', x, condition=c)

    def bye(self, x, y=None):
        """The talk ends here; one such node for each group."""
        i = 'end' + ('_' + self.quest.replace('/', '_') if self.quest else '')
        if all(n['id'] != i for n in self.nodes):
            self.node('action', x, y, id=i, actions=[{'title': 'попрощатися', 'action': {'type': 'npcs_ld:close_dialog'}}])
        return i

    def action(self, x, quest, do, value=None, part=0, then=()):
        a = {'type': 'mod_template:quest', 'quest': quest, 'do': do}
        if part:
            a['part'] = part
        if value:
            a['value'] = value
        return self.node('action', x, actions=[{'title': f'{DOES[do]}: {quest}', 'action': a}, *then])

    def pages(self, x, key, pages, start):
        """Pages one after another from [(node, port)]; a page with a condition is skipped by whoever chose otherwise."""
        froms = start
        for i, (words, cond) in enumerate(pages):
            skip = None
            if cond:
                c = self.cond(x, type='mod_template:quest_choice', quest=f'{self.m["prof"]}/{cond[0]}', value=cond[1])
                for f, p in froms:
                    self.edge(f, c, p)
                froms, skip = [(c, 'true')], (c, 'false')
                x += 240
            d = self.node('dialog', x, text=self.text(f'{key}.{i + 1}', words))
            for f, p in froms:
                self.edge(f, d, p)
            froms = [(d, None)] + ([skip] if skip else [])
            x += 260
        return froms, x


    def fold(self, titles):
        """Every quest becomes one group of the editor, named after it: its lines, numbers and reward stand inside."""
        for quest, ids in self.groups.items():
            box = quest.replace('/', '_')
            inside = [n for n in self.nodes if n['id'] in ids]
            top, left = min(n['pos']['y'] for n in inside), min(n['pos']['x'] for n in inside)
            for n in inside:
                n['pos'] = {'x': n['pos']['x'] - left + 260, 'y': n['pos']['y'] - top}
            wires, outer, pins = [], [], {}
            for e in self.edges:
                a, b = e['from'] in ids, e['to'] in ids
                if a and b:
                    wires.append(e)
                elif b:
                    if e['to'] not in pins:  # named after the answer that leads here: offer, ready, active
                        said = next(n['text'] for n in self.nodes if n['id'] == e['from']).split('}{/}')[0].strip('}').rsplit('.', 1)[1]
                        pins[e['to']] = said if said not in pins.values() else f'{said}_{len(pins) + 1}'
                    pin = pins[e['to']]
                    outer.append({**e, 'to': box, 'to_port': pin})
                elif a:
                    fault(quest, f'a wire leaves the group: {e}')
                else:
                    outer.append(e)
            at = {n['id']: n['pos'] for n in inside}
            for to, pin in pins.items():
                inside.append({'type': 'npcs_ld:input', 'id': pin, 'pos': {'x': 0, 'y': at[to]['y']}})
                wires.append({'from': pin, 'from_port': 'out', 'to': to})
            first = next(e['from'] for e in outer if e['to'] == box)
            y = next(n['pos']['y'] for n in self.nodes if n['id'] == first)
            self.nodes = [n for n in self.nodes if n['id'] not in ids]
            self.nodes.append({'type': 'npcs_ld:group', 'id': box, 'pos': {'x': 1080, 'y': y}, 'title': f'{titles[quest]} · {quest}',
                               'graph': {'nodes': inside, 'edges': wires, 'entries': []}})
            self.edges = outer
        rows = {y: i for i, y in enumerate(sorted({n['pos']['y'] for n in self.nodes if n['pos']['y'] > 0}))}
        for n in self.nodes:
            if n['pos']['y'] > 0:
                n['pos'] = {'x': n['pos']['x'], 'y': 90 * rows[n['pos']['y']]}


# the names of the actions in the editor's list
DOES = {'accept': 'узяти квест', 'hand_in': 'здати', 'choose': 'запам’ятати вибір', 'find_again': 'сховати знову'}


def numbers(q, part):
    """The tasks of a part as actions of the dialog: their numbers are changed there."""
    out = []
    for n, t in enumerate(q['parts'][part]['tasks']):
        change = {k: t['json'][k] for k in ('count', 'stars', 'items', 'mobs') if k in t['json']}
        if change:
            out.append({'title': f'завдання {n + 1}', 'action': {'type': 'mod_template:quest_task', 'quest': f'{q["prof"]}/{q["name"]}',
                                                                'task': n + 1, 'change': change}})
    return out


def reward(q):
    """The reward as actions of the dialog: NPCs_LD's own «give item», and coins."""
    out = [{'title': 'нагорода: монети', 'action': {'type': 'mod_template:coins', 'amount': q['coins']}}] if q['coins'] else []
    return out + [{'title': f'нагорода: {i}', 'action': {'type': 'npcs_ld:give_item', 'item': ns(i), 'count': n}} for i, n in q['gifts']]


def dialog(m, quests, lang):
    d = Dialog(m, lang)
    base = m['id']
    own = [q for q in quests if q['mentor'] == m['id']]
    # whom they greet
    d.y = -600
    greet = {}
    for g in ('full', 'hi9', 'hi', 'hi0'):
        if g in m:
            greet[g] = d.node('dialog', 0, y=-600 + 160 * len(greet), id='greet_' + g, text=d.text(f'{base}.{g}', m[g]))
    chain = []
    if 'full' in m:
        chain.append(('full', dict(type='mod_template:quest', quest=f'{m["prof"]}/entry', state='full')))
    chain.append(('hi9', dict(type='mod_template:quest', quest=f'{m["prof"]}/{own[-1]["name"]}', state='done')))
    chain.append(('hi', dict(type='mod_template:profession', profession=m['prof'], level=100 if m['high'] else 0)))
    entry = prev = None
    for i, (g, c) in enumerate(chain):
        n = d.node('condition', -700 + 220 * i, y=-600, id='who_' + g, condition=c)
        entry = entry or n
        if prev:
            d.edge(prev, n, 'false')
        d.edge(n, greet[g], 'true')
        prev = n
    d.edge(prev, greet['hi0'], 'false')
    d.y = 0

    def option(key, words, cond=None, color=None):
        d.y += 90
        d.quest = None
        o = d.node('option', 780, text=d.text(key, words, color))
        if cond:
            c = d.cond(520, **cond)
            d.edge(c, o, 'true')
        for g in greet.values():
            d.edge(g, c if cond else o, 'options')
        return o

    calls, readies = [], []
    for q in quests:
        qid = f'{q["prof"]}/{q["name"]}'
        key = f'{q["prof"]}.{q["name"]}'
        for i, p in enumerate(q['parts']):
            if p['by'] != m['id']:
                continue
            state = dict(type='mod_template:quest', quest=qid, part=i + 1)
            readies.append({**state, 'state': 'ready'})
            o = option(f'{key}.ready', (f'✔ {q["uk"]}: готово', f'✔ {q["en"]}: done'), {**state, 'state': 'ready'}, READY)
            d.quest = qid
            final = i == len(q['parts']) - 1
            a = d.action(780, qid, 'hand_in', part=i + 1, then=() if final else numbers(q, i + 1))
            d.edge(o, a)
            c = d.cond(1000, type='mod_template:quest', quest=qid, state='handed_in')
            d.edge(a, c)
            d.edge(c, d.bye(1220, d.y - 110), 'false')
            told, x = [(c, 'true')], 1220
            if final:
                g = d.node('action', x, actions=reward(q))
                d.edge(c, g, 'true')
                told, x = [(g, None)], x + 260
            last, x = d.pages(x, f'{key}.{i + 1}.done', p['done'], told)
            if i == len(q['parts']) - 1 and q['choices']:
                y = d.y
                for v, uk, en, ruk, ren in q['choices']:
                    c = d.node('option', x, text=d.text(f'{key}.choice.{v}', (uk, en)))
                    for f, port in last:
                        d.edge(f, c, 'options')
                    ca = d.action(x + 260, qid, 'choose', v)
                    r = d.node('dialog', x + 520, text=d.text(f'{key}.choice.{v}.reply', (ruk, ren)))
                    d.edge(c, ca)
                    d.edge(ca, r)
                    d.y += 90
        if q['mentor'] == m['id']:
            offer = dict(type='mod_template:quest', quest=qid, state='offer')
            calls.append(offer)
            o = option(f'{key}.offer', (f'❗ {q["uk"]}', f'❗ {q["en"]}'), offer, CALL)
            d.quest = qid
            last, x = d.pages(780, f'{key}.offer', q['offer'], [(o, None)])
            yes = d.node('option', x, text=d.text(f'{key}.yes', q['yes']))
            d.y += 90
            no = d.node('option', x, text=d.text('common.yes_not', COMMON['yes_not']))
            for f, port in last:
                if port:
                    fault(key, 'the last offer page must not be conditional')
                d.edge(f, yes, 'options')
                d.edge(f, no, 'options')
            d.edge(yes, d.action(x + 260, qid, 'accept', then=numbers(q, 0)))
        for i, p in enumerate(q['parts']):
            if p['by'] != m['id']:
                continue
            state = dict(type='mod_template:quest', quest=qid, state='active', part=i + 1)
            o = option(f'{key}.active', (f'… {q["uk"]}', f'… {q["en"]}'), state)
            d.quest = qid
            r = d.node('dialog', 780, text=d.text(f'{key}.{i + 1}.remind', p['remind']))
            d.edge(o, r)
            go = d.node('option', 1300, text=d.text('common.go', COMMON['go']))
            d.edge(r, go, 'options')
            if any(t['json']['type'] == 'find' for t in p['tasks']):
                d.y += 90
                c = d.cond(1040, type='mod_template:quest', quest=qid, state='lost')
                lost = d.node('option', 1300, text=d.text('common.lost', COMMON['lost']))
                d.edge(r, c, 'options')
                d.edge(c, lost, 'true')
                a = d.action(1560, qid, 'find_again')
                d.edge(lost, a)
                d.edge(a, d.node('dialog', 1820, text=d.text('common.lost_reply', COMMON['lost_reply'])))
    for k, words, reply in (('about', COMMON['about'], (f'{base}.me', m['me'])),
                            ('how', COMMON['how'], ('common.how_high', COMMON['how_high']) if m['high'] else ('common.how_low', COMMON['how_low']))):
        o = option('common.' + k, words)
        r = d.node('dialog', 780, text=d.text(*reply))
        d.edge(o, r)
        d.edge(r, d.node('option', 1040, text=d.text('common.thanks', COMMON['thanks'])), 'options')
    option('common.bye', COMMON['bye'])
    d.quest = None
    # by themselves: a word now and then, and a call to whoever has business here
    d.y += 260
    first = d.node('passive_entry', -300, id='passive', restart_delay=200)
    wait = d.node('wait', -60, id='idle_wait', ticks=500)
    pick = d.node('random', 180, id='idle_pick', weights=[1.0] * len(m['idle']))
    d.edge(first, wait)
    d.edge(wait, pick)
    pause = d.node('wait', 760, id='idle_pause', ticks=300)
    for i, words in enumerate(m['idle']):
        b = d.node('bubble', 460, text=d.text(f'{base}.idle.{i + 1}', words), duration=100, range=14.0)
        d.y += 90
        d.edge(pick, b, f'out{i + 1}')
        d.edge(b, pause)
    prev = pause
    for name, conds, words in (('call_ready', readies, COMMON['call_ready']), ('call', calls, COMMON['call'])):
        b = d.node('bubble', 1300, id='bubble_' + name, text=d.text('common.' + name, words, CALL), duration=80, range=20.0)
        d.edge(prev, b)
        gate = d.node('gate', 1040, y=d.y + 90, id='gate_' + name, mode='or')
        d.edge(gate, b, 'value', 'visible')
        d.y += 180
        for c in conds:
            d.edge(d.cond(780, **c), gate, 'value', 'inputs')
            d.y += 60
        prev = b
    d.edge(prev, wait)
    going = {e['from'] for e in d.edges}
    of = {i: q for q, ids in d.groups.items() for i in ids}
    for n in [n for n in d.nodes if n['type'] == 'npcs_ld:option' and n['id'] not in going]:
        d.quest = of.get(n['id'])
        d.edge(n['id'], d.bye(n['pos']['x'] + 260, n['pos']['y']))
    d.quest = None
    ids = {n['id'] for n in d.nodes}
    for e in d.edges:
        if e['from'] not in ids or e['to'] not in ids:
            fault(base, f'a loose wire {e}')
    d.fold({f'{q["prof"]}/{q["name"]}': q['uk'] for q in quests})
    return {'title': m['en'], 'comment': 'Кожен квест — окрема група: двічі клацни по ній, щоб відкрити. Нагорода стоїть після «здати». / '
                                         'Built by tools/quests/build_quests.py.',
            'nodes': d.nodes, 'edges': d.edges, 'entries': [{'target': entry}]}


def write(path, obj):
    if CHECK:
        return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        f.write(json.dumps(obj, ensure_ascii=False, indent=2) + '\n')


def main():
    stories = [read(p) for p in sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'stories', '*.txt')))]
    mentors = [m for s in stories for m in s[1]]
    quests = [q for s in stories for q in s[3]]
    items = [i for s in stories for i in s[2]]
    known = {m['id'] for m in mentors}
    look = {i['id']: n + 1 for n, i in enumerate(items)}
    if len(look) != len(items):
        fault('items', 'two with one id')
    used = set()
    lang = {'uk': {}, 'en': {}}
    own = {'uk': {}, 'en': {}}

    def say(key, uk, en):
        own['uk'][key], own['en'][key] = uk, en

    if not CHECK:
        for folder in ('profession_quest', 'npc_dialogs', 'npc_presets', 'npc_lang'):
            shutil.rmtree(os.path.join(DATA, folder), ignore_errors=True)
    for q in quests:
        kind, _, number = q['name'].partition('_')
        parts = []
        key = f'quest.mod_template.{q["prof"]}.{q["name"]}'
        say(key, q['uk'], q['en'])
        for i, p in enumerate(q['parts']):
            if p['by'] not in known:
                fault(p['at'], 'unknown mentor ' + p['by'])
            tasks = []
            for n, t in enumerate(p['tasks']):
                j = dict(t['json'])
                if j['type'] == 'find':
                    if j['find'] not in look:
                        fault(p['at'], 'unknown item ' + j['find'])
                    used.add(j['find'])
                    j['look'] = look.get(j['find'], 0)
                tasks.append(j)
                say(f'{key}.{i + 1}.{n + 1}', t['uk'], t['en'])
            parts.append({'tasks': tasks, **({'mentor': p['by']} if p['by'] != q['mentor'] else {})})
        obj = {'profession': q['prof'], 'kind': kind, **({'number': int(number)} if number else {}), 'mentor': q['mentor'], 'parts': parts}
        write(os.path.join(DATA, 'profession_quest', q['prof'], q['name'] + '.json'), obj)
    for i in items:
        if i['id'] not in used:
            fault(i['id'], 'nobody looks for it')
        say(f'item.mod_template.quest.{i["id"]}', i['uk'], i['en'])
        say(f'item.mod_template.quest.{i["id"]}.desc', i['duk'], i['den'])
    for m in mentors:
        say(f'npc.mod_template.{m["id"]}', m['uk'], m['en'])
        write(os.path.join(DATA, 'npc_dialogs', m['id'] + '.json'), dialog(m, quests, lang))
        write(os.path.join(DATA, 'npc_presets', m['id'] + '.json'), {
            'npc': {'name': {'translate': f'npc.mod_template.{m["id"]}'}, 'name_visible': True,
                    'skin': {'type': 'default', 'name': 'mod_template:entity/mentor/' + m['id']}, 'dialog': f'mod_template:{m["id"]}', 'style': 'mod_template:mentor',
                    'invulnerable': True, 'silent': True},
            'comment': f'{m["uk"]} — {m["prof"]}' + (' (100+)' if m['high'] else '')})
    for l, name in (('uk', 'uk_ua'), ('en', 'en_us')):
        write(os.path.join(DATA, 'npc_lang', name + '.json'), lang[l])
        path = os.path.join(ASSETS, 'lang', name + '.json')
        words = json.load(open(path, encoding='utf8'))
        mine = ('quest.mod_template.', 'npc.mod_template.', 'item.mod_template.quest.')
        words = {k: v for k, v in words.items() if not k.startswith(mine)}
        write(path, {**words, **own[l]})
    import icons
    if not CHECK:
        icons.build(ASSETS, items, look)
    longest = max(((len(v), k) for k, v in lang['uk'].items()))
    print(f'{len(mentors)} mentors, {len(quests)} quests, {len(items)} things, {len(lang["uk"])} lines; the longest {longest}')
    for f in faults:
        print('FAULT', f)
    sys.exit(1 if faults else 0)


main()

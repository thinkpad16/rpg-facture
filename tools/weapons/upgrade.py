"""The first two packs' effects brought to the level of the third: what flies gets a second part, a richer trail, light and a burst where it lands;
passives that had only particles get a solid model. Numbers of the passives are not touched. Changes passives.P in place."""
from passives import *
import passives as _S
from passives3 import low, part, swell, rising
P = _S.P

def flier(id, parts, trail, light=12, hit=(), spin=0.0):
    c = P[id]['deliver']['projectile']['projectile']['client_data']
    main = c['composite_model']['models'][0]; main['fx']['light_emission'] = 'GLOW'
    if spin: main['rotate_degrees_per_tick'] = spin
    c['composite_model']['models'] += parts; c['light_level'] = light; c['travel_particles'] = list(trail)
    if hit: P[id]['impacts'][0].setdefault('visuals', {}).setdefault('particles', []).extend(hit)
glow = lambda color, n=2, id='magic_spell', m='ASCEND', r=0.05: fx(id, n, 'CIRCLE', 0.01, r, color=color, motion=m)
pop = lambda color, id='magic_spell', n=26, hi=0.6: fx(id, n, 'SPHERE', 0.2, hi, color=color, motion='BURST')
flier('kindling_wave', [part('ember_tail', 2.0, 6.0)], [fx('flame', 3, 'CIRCLE', 0.02, 0.08), fx('flame_medium_b', 2, 'CIRCLE', 0.01, 0.05), fx('smoke_medium', 1, 'CIRCLE', 0.0, 0.03, color='5A3A2A')], 14, [fx('fire_explosion', 1, hi=0.1)])
flier('shadow_crescent', [part('shadow_tail', 1.8, 5.0)], [glow('7A4AB0', 3), glow('C8A8FF', 1, 'magic_spark', 'FLOAT'), fx('smoke_medium', 1, 'CIRCLE', 0.0, 0.03, color='2A2036')], 8, [pop('7A4AB0')])
flier('resonance', [part('frost_tail', 0.8, -8.0)], [fx('snowflake', 2, 'CIRCLE', 0.0, 0.04), glow('8FD8FF', 2, 'magic_frost', 'BURST', 0.08)], 12, [fx('frost_shard', 8, hi=0.35)], 8.0)
flier('bone_call', [part('bone_tail', 1.0, 4.0)], [glow('9CF0E0', 2), glow('E8DCB0', 1, 'magic_spark', 'FLOAT')], 10, [pop('9CF0E0', n=18, hi=0.45)])
flier('smith_script', [part('ember_ring', 1.0, 9.0)], [glow('FF9A5A', 2, 'magic_arcane'), fx('flame_spark', 1, 'CIRCLE', 0.0, 0.04)], 12, [pop('FFB070', 'magic_arcane', 22)])
flier('calling_blades', [part('holy_ring', 0.8, 9.0)], [glow('FFF2B0', 2, 'magic_holy'), glow('FFFFFF', 0.5, 'magic_star', 'FLOAT')], 12, [fx('magic_star', 6, hi=0.3, color='FFFFFF', motion='DECELERATE')])
flier('blood_thread', [part('blood_tail', 1.3, 6.0)], [fx('dripping_blood', 2, 'CIRCLE', 0.0, 0.03), glow('D01830', 3), glow('FF7080', 1, 'magic_spark', 'FLOAT')], 8, [pop('D01830', n=22, hi=0.5)])
flier('claw_tracks', [part('autumn_tail', 1.1, 5.0)], [glow('E8CC98', 2, 'magic_star', 'FLOAT'), fx('smoke_medium', 1, 'CIRCLE', 0.0, 0.04, color='B89868')], 8)
flier('golden_boughs', [part('holy_tail', 1.6, 5.0), part('holy_ring', 1.6, -8.0)], [glow('FFE68A', 3, 'magic_holy'), glow('FFF6C8', 1, 'magic_star', 'FLOAT')], 14, [pop('FFE68A', 'magic_holy', 26)])
flier('obsidian_shards', [part('shadow_tail', 0.9, 6.0)], [glow('6A48A0', 2), fx('smoke_medium', 0.7, 'CIRCLE', 0.0, 0.03, color='241A30')], 6, [pop('6A48A0', n=18, hi=0.45)], 10.0)
flier('red_leaves', [part('blood_tail', 0.9, 6.0)], [glow('E8483C', 1, 'magic_spark', 'FLOAT'), fx('minecraft:cherry_leaves', 0.4, 'CIRCLE', 0.0, 0.02), glow('FFB060', 1)], 10, [pop('F07848', 'magic_spark', 18, 0.45)])

def vis(id, *models, at='impact', particles=()):  # at: impact, area, release, cloud, end
    s = P[id]
    where = {'impact': lambda: s['impacts'][0].setdefault('visuals', {}), 'area': lambda: s['area_impact'].setdefault('visuals', {}), 'release': lambda: s.setdefault('release', {}).setdefault('visuals', {}),
             'cloud': lambda: cloud_of(s).setdefault('spawn', {}).setdefault('visuals', {})}[at]()
    if models: where['models'] = where.get('models', []) + list(models)
    if particles: where['particles'] = where.get('particles', []) + list(particles)
def cloud_of(s): return next(v for k, v in s['deliver'].items() if k in ('clouds', 'cloud') for v in (v if isinstance(v, list) else [v]))
vis('fine_temper', swell('riposte_cut', 9, 1.0))
vis('sunflare', swell('sun_crest', 16, 1.0, turn=60.0, y=0.6), at='area')
vis('parasite_burst', swell('blood_star', 14, 1.1, turn=60.0), at='area')
vis('dust_veil', swell('cyclone', 40, 1.5, turn=540.0, vertical=0.0), at='cloud')
vis('royal_decree', swell('sun_crest', 22, 0.6, turn=120.0, y=2.4, vertical=0.0), at='release')
vis('sand_vortex', low(swell('cyclone', 20, 2.2, turn=-540.0, vertical=0.0), 0.35, 1.2), at='release')
vis('superconductor_arc', swell('sky_bolt', 9, 1.4, y=0.5))
vis('retribution_release', swell('riposte_cut', 11, 1.4))
vis('first_lunge', swell('riposte_cut', 10, 1.3))
vis('phase_cut', swell('night_scratch', 11, 1.3))
vis('tide', rising('sea_geyser', dur=18, deep=-1.5, scale=0.9))
vis('abyss_pull', swell('end_eclipse', 18, 1.5, turn=-180.0, y=0.4), at='area')
vis('crossing', flat('amethyst_sigil', 22, 1.7, turn=70.0), at='area')
vis('bloom_path', flat('leaf_storm', 40, 1.5, turn=200.0), at='cloud')
vis('furnace_heat', flat('fire_sigil', 20, 1.4, turn=60.0), at='area')
vis('reaping', swell('soul_sun', 16, 0.8, turn=90.0))
vis('from_above', swell('riposte_cut', 10, 1.5))
vis('thorns', rising('steel_spikes', dur=18, deep=-1.4, scale=0.8, light='NONE'))

# the engine's plain glow draws the empty pixels of a texture black: a model with holes has to glow through its translucent layer
import json as _j, os as _o
import numpy as _n
from PIL import Image as _I
_A = _o.path.join(_o.path.dirname(_o.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mod_template'); _SEEN = {}
def holed(id):
    if id not in _SEEN:
        m = _j.load(open(f'{_A}/models/{id}.json', encoding='utf8')); hole = False
        tex = {k: _n.array(_I.open(f"{_A}/textures/{v.split(':')[1]}.png").convert('RGBA')) for k, v in m.get('textures', {}).items() if v.startswith(NS)}
        for e in m.get('elements', []):
            for f in e['faces'].values():
                t = tex.get(f['texture'][1:])
                if t is None or 'uv' not in f: continue
                h, w = t.shape[:2]; x = sorted(round(f['uv'][i] * w / 16) for i in (0, 2)); y = sorted(round(f['uv'][i] * h / 16) for i in (1, 3))
                hole |= bool((t[y[0]:max(y[1], y[0] + 1), x[0]:max(x[1], x[0] + 1), 3] < 255).any())
        _SEEN[id] = hole
    return _SEEN[id]
def lit(o):
    if isinstance(o, dict):
        if str(o.get('model_id', '')).startswith(NS + 'spell_') and o.get('light_emission', 'GLOW') == 'GLOW': o['light_emission'] = 'GLOW_TRANSLUCENT' if holed(o['model_id'][len(NS):]) else 'GLOW'
        for v in o.values(): lit(v)
    elif isinstance(o, (list, tuple)):
        for v in o: lit(v)
for _p in P.values(): lit(_p)

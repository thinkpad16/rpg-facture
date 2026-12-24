"""The passives of the RPG weapons as Spell Engine spells (data/mod_template/spell). Own design, own effects."""
NS = 'mod_template:'
PHYS, FIRE, FROST, ARCANE, LIGHT, HOLY, SOUL = ('spell_power:' + s for s in
    ('physical_melee', 'fire', 'frost', 'arcane', 'lightning', 'healing', 'soul'))
ATTACK = 'minecraft:generic.attack_damage'

def rgb(h, a=0xFF): return (int(h, 16) << 8) | a

# ---- looks
def fx(id, count, shape='SPHERE', lo=0.1, hi=0.2, at='ENTITY', y=None, color=None, **a):
    b = {'count': float(count), 'shape': shape, 'anchor': at, 'min_speed': lo, 'max_speed': hi}
    for k in ('width_factor', 'pre_travel', 'invert', 'extent', 'angle', 'alignment'):
        if k in a: b[k] = a.pop(k)
    if y is not None: b['vertical_origin'] = y
    if color is not None: a['color'] = rgb(color) if isinstance(color, str) else color
    return {'id': id if ':' in id else 'spell_engine:' + id, 'appearance': a, 'batch': b}
def burst(color, n=20, id='magic_spark', hi=0.35): return fx(id, n, 'SPHERE', 0.15, hi, color=color, motion='DECELERATE')
def rise(color, n=15, id='magic_spark'): return fx(id, n, 'PIPE', 0.05, 0.14, y=0.1, color=color, motion='FLOAT', width_factor=2.0)
def ground(id, color, ranged=True, scale=None, a=0xB0):
    ap = {'color': rgb(color, a), 'facing': 'GROUND'}
    if ranged: ap['scale_with'] = 'RANGE'
    if scale: ap['scale'] = scale
    return {'id': 'spell_engine:' + id, 'appearance': ap, 'batch': {'count': 1.0, 'shape': 'NONE', 'anchor': 'GROUND'}}
def sign(id, color): return fx(id, 1, 'LINE_VERTICAL', 0.75, 0.75, color=color, scale=0.8, attachment='POSITION')
def ring(color): return fx('area_circle_1', 1, 'LINE_VERTICAL', 0.2, 0.2, y=0.1, color=color, scale=0.8, playback_speed=2.0, attachment='POSITION')
def model(id, dur, light='GLOW_TRANSLUCENT', scale=1.0, initial=(), anim=(), **k):
    return {'model_id': id if ':' in id else NS + 'spell_effect/' + id, 'light_emission': light, 'scale': scale, 'duration': dur,
            'initial': [dict(operation=o, x=x, y=y, z=z) for o, x, y, z in initial],
            'animations': [dict(start=s, end=e, easing=ea, operation=o, x=x, y=y, z=z) for s, e, ea, o, x, y, z in anim], **k}
def look(*particles, models=()):
    v = {}
    if particles: v['particles'] = list(particles)
    if models: v['models'] = list(models)
    return v
def snd(id, volume=None, pitch=None):
    s = {'id': id if ':' in id else 'spell_engine:' + id}
    if volume: s['volume'] = volume
    if pitch: s['pitch'] = pitch
    return s

# ---- when
def trig(type='MELEE_IMPACT', chance=None, batch=False, combo=None, target=None, caster=None, self_=False, aoe=False, **k):
    t = {}
    if self_: t['target_override'] = 'CASTER'
    if aoe: t['aoe_source_override'] = 'CASTER'
    t['type'] = type
    if chance: t['chance'] = chance
    if batch: t['chance_batching'] = True
    t['equipment_condition'] = 'MAINHAND'
    if combo: t['melee'] = {'is_combo': True}
    if target: t['target_conditions'] = [target]
    if caster: t['caster_conditions'] = [caster]
    t.update(k)
    return t
def is_(pred, param=None):
    c = {'entity_predicate_id': pred if ':' in pred else NS + pred}
    if param: c['entity_predicate_param'] = param
    return c
DEAD = {'health_percent_below': 0.0}
def kill(self_=False, aoe=False):
    return [trig(target=DEAD, self_=self_, aoe=aoe),
            trig('SPELL_IMPACT_SPECIFIC', target=DEAD, self_=self_, aoe=aoe, spell={'archetype': 'MELEE', 'type': 'ACTIVE'})]

# ---- what
def dmg(k, knock=0.3, school=None, vis=None, sound=None, mods=None, **k2):
    i = {}
    if school: i['school'] = school; i['attribute'] = ATTACK
    if mods: i['target_modifiers'] = mods
    i['action'] = {'type': 'DAMAGE', 'damage': {'spell_power_coefficient': k, 'knockback': knock}}
    i['action'].update(k2)
    return deco(i, vis, sound)
def heal(k, vis=None, sound=None, me=False, attribute=ATTACK, target=False):
    i = {}
    if target: i['attribute_from_target'] = True
    if attribute: i['attribute'] = attribute
    i['action'] = {'type': 'HEAL', 'heal': {'spell_power_coefficient': k}}
    if me: i['action']['apply_to_caster'] = True
    return deco(i, vis, sound)
def eff(id, sec, vis=None, sound=None, me=False, add=None, amp=None, chance=None):
    s = {'effect_id': id if ':' in id else NS + id, 'duration': float(sec)}
    if amp: s['amplifier'] = amp
    if add: s.update(apply_mode='ADD', amplifier=1, amplifier_cap=add - 1)
    a = {'type': 'STATUS_EFFECT', 'status_effect': s}
    if me: a['apply_to_caster'] = True
    i = {'action': a}
    if chance: i['chance'] = chance
    return deco(i, vis, sound)
def spend(id, good=True, me=True):
    a = {'type': 'STATUS_EFFECT', 'status_effect': {'effect_id': NS + id, 'apply_mode': 'REMOVE',
        'remove': {'id': NS + id, 'selector': 'ALL', 'select_beneficial': good}}}
    if me: a['apply_to_caster'] = True
    return {'action': a}
def fire(sec, vis=None): return deco({'action': {'type': 'FIRE', 'fire': {'duration': float(sec)}}}, vis)
def push(x=0.0, y=0.0, z=0.0, frame='ORIGIN', vis=None, sound=None, **k):
    a = {'type': 'VELOCITY', 'velocity': {'frame': frame, 'push': {'x': x, 'y': y, 'z': z}, 'intent': 'HARMFUL'}}
    a.update(k)
    return deco({'action': a}, vis, sound)
def deco(i, vis=None, sound=None):
    if vis: i['visuals'] = vis
    if sound: i['sound'] = sound
    return i

# ---- how
def area(radius, vis=None, sound=None, **k):
    a = {'radius': radius, 'area': {'distance_dropoff': 'NONE', 'vertical_range_multiplier': 0.8}}
    if vis: a['visuals'] = vis
    if sound: a['sound'] = sound
    a.update(k)
    return a
def cloud(radius, sec, every, particles=(), light=0, h=0.4, spawn=None, spawn_sound=None, hit_sound=None, place=None, more=None, model_fx=None, despawn=None, despawn_sound=None):
    h = max(h, round(2.2 / radius, 2))  # low clouds miss: a body counts by its middle
    c = {'volume': {'radius': radius, 'area': {'vertical_range_multiplier': h}}, 'time_to_live_seconds': sec, 'impact_tick_interval': every,
         'client_data': {'light_level': light, 'particles': list(particles)}}
    if hit_sound: c['volume']['sound'] = hit_sound
    if place: c['placement'] = place
    if more: c['additional_placements'] = more; c['placement_delay_stacks'] = False
    if model_fx: c['client_data']['model_fx'] = model_fx
    if spawn or spawn_sound: c['spawn'] = {**({'sound': spawn_sound} if spawn_sound else {}), **({'visuals': spawn} if spawn else {})}
    if despawn or despawn_sound: c['despawn'] = {**({'sound': despawn_sound} if despawn_sound else {}), **({'visuals': despawn} if despawn else {})}
    return {'type': 'CLOUD', 'clouds': [c]}
def shot(model_id, speed, scale=1.0, width=1.0, height=0.5, pierce=0, homing=0.0, angles=None, offsets=None, to_target=False, trail=(), sound=None, spin=0.0):
    p = {'homing_angle': homing, 'perks': {'pierce': pierce}, 'hitbox': {'width': width, 'height': height, 'length': 1.0},
         'client_data': {'light_level': 10, 'travel_particles': list(trail), 'composite_model': {'models': [
             {'rotate_degrees_per_tick': spin, 'fx': {'model_id': NS + 'spell_projectile/' + model_id, 'scale': scale}}]}}}
    if angles: p['homing_angles'] = angles
    d = {'launch_properties': {'velocity': speed}, 'projectile': p}
    if sound: d['launch_properties']['sound'] = sound
    if to_target: d['direct_towards_target'] = True
    if offsets: d['direction_offsets'] = offsets; d['launch_properties'].update(extra_launch_count=len(offsets) - 1, extra_launch_delay=0)  # one launch per direction
    return {'type': 'PROJECTILE', 'projectile': d}
def spell(triggers, impacts, school=PHYS, rng=0.0, target='FROM_TRIGGER', aim=None, deliver=None, area_impact=None, cd=0, batching=False,
          release=None, release_sound=None, melee_range=False, cap=0):
    s = {'school': school, 'range': rng, 'tier': 8, 'type': 'PASSIVE', 'passive': {'triggers': triggers if isinstance(triggers, list) else [triggers]}}
    if melee_range: s['range_mechanic'] = 'MELEE'
    if release or release_sound: s['release'] = {**({'visuals': release} if release else {}), **({'sound': release_sound} if release_sound else {})}
    s['target'] = {'type': target}
    if cap: s['target']['cap'] = cap
    if aim: s['target']['area'] = aim
    if deliver: s['deliver'] = deliver
    s['impacts'] = impacts
    if area_impact: s['area_impact'] = area_impact
    cost = {}
    if batching: cost['batching'] = True
    if cd: cost['cooldown'] = {'duration': float(cd), 'hosting_item': False}
    if cost: s['cost'] = cost
    return s
def silent(s):
    off = {'show_in_compact': False, 'show_in_details': False}
    s['tooltip'] = {'show_header': False, 'show_activation': False, 'show_range': False, 'name': off, 'description': off}
    return s
US = {'include_caster': True}
CAST = {'type': 'ACTIVE'}
def ahead(step, n, first, delay):  # a row of places in front of the wielder
    return ({'location_offset_by_look': first, 'apply_yaw': True},
            [{'delay_ticks': delay * (i + 1), 'location_offset_by_look': first + step * (i + 1), 'apply_yaw': True} for i in range(n - 1)])
def pop_up(id, dur, deep, up, scale=1.0, light='GLOW_TRANSLUCENT', turn=0.0):  # a model that jumps out of the ground and sinks back
    return model(id, dur, light, scale, [('translate', 0.0, deep, 0.0), ('rotate', 0.0, turn, 0.0)],
                 [(0, 6, 'EASE_OUT_QUAD', 'translate', 0.0, up, 0.0), (dur - 8, dur, 'EASE_IN_QUAD', 'translate', 0.0, -up, 0.0)])

P = {}
# ---------------------------------------------------------------- series
P['rusty_edge'] = spell(trig(chance=0.10), [eff('spell_engine:bleed', 3, look(fx('dripping_blood', 14, 'PIPE', 0.02, 0.1, y=0.6), burst('B4602E', 8)), snd('weapon_sickle_impact_small'))])
P['fine_temper'] = spell(trig(combo=True), [dmg(0.2, 0.2, vis=look(burst('E8F2FF', 12, 'magic_star', 0.3), fx('minecraft:crit', 10, hi=0.4)), sound=snd('weapon_shing_a', 0.5))], cd=2)
P['grove_light'] = spell(trig(chance=0.15, batch=True, self_=True, aoe=True),
    [heal(0.25, look(rise('7CE0B0', 14), rise('EAFBD8', 8, 'magic_heal'), ring('7CE0B0')), snd('generic_healing_impact_1', 0.6))],
    HOLY, 6.0, 'AREA', US, cap=2, cd=3)
P['sunflare'] = spell(trig(chance=0.15), [dmg(0.25, 0.3, FIRE), fire(3)], area_impact=area(2.5,
    look(ground('area_effect_658', 'FFC23A', False, 2.4), burst('FFE27A', 26, 'magic_holy', 0.45), fx('flame_spark', 18, hi=0.35)), snd('generic_fire_impact_1', 0.8)), cd=2, batching=True)
P['parasite'] = spell(trig(), [eff('infested', 8, look(fx('magic_spell', 5, 'PIPE', 0.02, 0.08, color='D0242E', motion='ASCEND')), add=5)])
P['parasite_burst'] = silent(spell(trig(target=is_('stacks', NS + 'infested|5')), [dmg(0.8, 0.4, vis=look(fx('dripping_blood', 20, hi=0.3))), spend('infested', False, False)],
    area_impact=area(2.5, look(burst('E0303A', 34, 'magic_spell', 0.5), fx('roots', 6, 'PILLAR', 0.0, 0.05, y=0.1), ground('area_effect_293', 'C01824', False, 2.4)), snd('generic_poison_impact', 0.9), execute_action_type='DAMAGE')))
P['dust_veil'] = spell(trig(chance=0.15, batch=True), [eff('dusted', 2)],
    deliver=cloud(2.5, 4.0, 10, [fx('smoke_medium', 2, 'PILLAR', 0.02, 0.08, y=0.2, color='D8AE74'), fx('smoke_large', 0.6, 'PILLAR', 0.01, 0.04, y=0.1, color='C89A5E')], h=0.7, spawn_sound=snd('generic_wind_gust', 0.7)), cd=5, batching=True)
# ---------------------------------------------------------------- claymores
P['eclipse'] = spell(trig(combo=True), [eff('eclipsed', 4, look(burst('5A3C8C', 18, 'magic_spell'), fx('smoke_medium', 8, hi=0.12, color='2A2236'), sign('sign_fist', '8A6AC8')), snd('generic_soul_release', 0.6, 0.8))])
P['royal_decree'] = spell(kill(True, True), [eff('royal_decree', 6, look(rise('FFD968', 16), sign('sign_crit', 'FFD968')), snd('speed_boost', 0.7))],
    rng=6.0, target='AREA', aim=US, release=look(ground('area_effect_714', 'FFD968')), release_sound=snd('generic_healing_release_2', 0.6), cd=10)
P['wanderlust'] = spell(trig('ROLL'), [dmg(0.5, 0.6, vis=look(burst('8FD0FF', 18, 'magic_star'), fx('minecraft:sweep_attack', 1, 'NONE', 0, 0)), sound=snd('weapon_claymore_impact', 0.8))],
    deliver={'type': 'STASH_EFFECT', 'stash_effect': {'id': NS + 'wanderlust', 'duration': 5.0, 'consume': 1, 'triggers': [trig()]}}, release_sound=snd('speed_boost', 0.5, 1.2))
P['sand_vortex'] = spell(trig(combo=True), [push(y=0.12, z=-0.75, vis=look(fx('smoke_medium', 8, hi=0.15, color='E0BC80'))), eff('minecraft:slowness', 2, amp=1)],
    rng=4.5, target='AREA', aim={'vertical_range_multiplier': 0.5}, release=look(fx('area_swirl', 1, 'NONE', 0, 0, color='E8C68A', scale_with='RANGE', attachment='POSITION'),
        fx('smoke_medium', 24, 'CIRCLE', 0.15, 0.3, y=0.1, color='D8AE74', pre_travel=8.0, invert=True)), release_sound=snd('generic_wind_gust'), cd=3)
P['heavens_wrath'] = spell(trig(target=is_('health_before', '0.8')), [dmg(0.6, 0.2, HOLY, look(burst('FFF2B0', 30, 'magic_holy', 0.5), ground('area_effect_658', 'FFE68A', False, 1.6),
    models=[model('light_beam', 16, 'GLOW_TRANSLUCENT', 1.0, [('scale', -0.9, 0.0, -0.9), ('translate', 0.0, -0.5, 0.0)], [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.9, 0.0, 0.9), (9, 16, 'EASE_IN_QUAD', 'scale', -0.95, 0.0, -0.95)])]), snd('radiance_impact', 0.8))], cd=5)
P['superconductor'] = spell(trig(), [eff('superconductor', 8, look(fx('lightning_arc_a', 1, 'PILLAR', 0.01, 0.03, color='7FE4FF', scale=0.5)), me=True, add=5)])
P['superconductor_arc'] = silent(spell(trig(caster=is_('stacks', NS + 'superconductor|5')), [dmg(0.5, 0.2, LIGHT, look(burst('9FF0FF', 16), fx('lightning_arc_a', 5, 'PILLAR', 0.01, 0.05, y=0.1, color='7FE4FF', scale=0.9), fx('lightning_arc_b', 5, 'PILLAR', 0.01, 0.05, y=0.1, color='C8F8FF', scale=0.9)), snd('generic_lightning_release', 0.7)), spend('superconductor')],
    rng=6.0, target='AREA', aim={'vertical_range_multiplier': 0.6}, cap=3))
P['kindling'] = spell(trig(), [eff('kindling', 8, me=True, add=5)])
P['kindling_wave'] = silent(spell(trig(caster=is_('stacks', NS + 'kindling|5')), [dmg(0.6, 0.6, FIRE, look(burst('FF9A3A', 14), fx('flame', 14, 'PILLAR', 0.05, 0.15, y=0.1)), snd('generic_fire_impact_2', 0.7)), fire(3), spend('kindling')],
    rng=9.0, deliver=shot('fire_crescent', 0.8, 2.0, 2.2, 0.6, pierce=999, trail=[fx('flame_spark', 3, 'CIRCLE', 0.02, 0.08), fx('flame_medium_a', 2, 'CIRCLE', 0.01, 0.04)], sound=snd('generic_fire_release', 0.9))))
_a, _b = ahead(1.7, 3, 1.8, 3)
# up to a radius of 1 the engine measures to the body's edge, beyond it to its middle: rows of small clouds also reach tall bosses
P['rift'] = spell(trig(combo=True), [dmg(0.2, 0.0, FIRE, look(fx('flame', 8, 'PILLAR', 0.05, 0.12, y=0.1))), fire(2)], target='CASTER',
    deliver=cloud(1.0, 3.0, 10, [fx('flame_ground', 1.5, 'PILLAR', 0, 0.02, y=0.1), fx('flame_medium_b', 0.8, 'PILLAR', 0.02, 0.08, y=0.1), fx('flame_spark', 1, 'PILLAR', 0.03, 0.15, y=0.1)], 12, 0.8,
        look(fx('minecraft:lava', 6, 'PILLAR', 0.05, 0.2, y=0.1), models=[model('fissure', 60, 'GLOW_TRANSLUCENT', 1.3, [('scale', -0.8, 0.0, -0.8)], [(0, 6, 'EASE_OUT_QUAD', 'scale', 0.8, 0.0, 0.8), (48, 60, 'EASE_IN_QUAD', 'scale', -0.9, -0.5, -0.9)], positioning={'vertical': 0.0})]),
        snd('weapon_ground_slam', 0.6), place=_a, more=_b), cd=4)
P['stoneskin'] = spell(trig('DAMAGE_TAKEN', chance=0.25, self_=True, aoe=True), [eff('stoneskin', 5, look(ring('C8C0A8'), sign('sign_shield', 'D8D0B8'), fx('smoke_medium', 10, hi=0.1, color='B8B09A')), snd('minecraft:block.stone.place', 1.0, 0.7))], cd=8)
P['retribution'] = spell(trig('DAMAGE_TAKEN', self_=True, aoe=True), [eff('retribution', 10, look(rise('66D8F0', 10)), snd('generic_arcane_casting_2', 0.4), add=3)])
_s = lambda n: {'conditions': [is_('caster_stacks', NS + 'retribution|%d' % n)], 'modifier': {'power_multiplier': 1.0}}
P['retribution_release'] = silent(spell(trig(caster=is_('stacks', NS + 'retribution|1')), [dmg(0.3, 0.5, mods=[_s(2), _s(3)], vis=look(burst('66D8F0', 26, 'magic_rage', 0.45), burst('FFE0A0', 12)), sound=snd('weapon_mace_smash_impact', 0.7)), spend('retribution')]))
# ---------------------------------------------------------------- swords, daggers, claws
P['first_lunge'] = spell(trig(target=is_('health_before', '1.0')), [dmg(0.6, 0.4, vis=look(burst('FFE9A8', 16, 'magic_star'), fx('minecraft:crit', 14, hi=0.5)), sound=snd('weapon_sword_swing', 0.9, 1.3))])
P['phase_cut'] = spell(trig(chance=0.10, batch=True), [{'action': {'type': 'TELEPORT', 'teleport': {'mode': 'BEHIND_TARGET', 'intent': 'HARMFUL', 'behind_target': {'distance': 1.5},
        'depart': look(fx('magic_spell', 20, 'PIPE', 0.02, 0.1, y=0.1, color='9FF6FF', motion='ASCEND')), 'arrive': look(burst('9FF6FF', 20))}}},
    dmg(0.5, 0.2, ARCANE, look(burst('D8FFFF', 18, 'magic_arcane')), snd('generic_arcane_release', 0.7, 1.3))], cd=6, batching=True)
P['chainsaw'] = spell(trig(), [eff('spell_engine:bleed', 4, look(fx('dripping_blood', 6, 'PIPE', 0.02, 0.1, y=0.6), fx('minecraft:electric_spark', 4, hi=0.3)), snd('weapon_sickle_impact_small', 0.5, 1.4), add=5)])
P['council_verdict'] = spell(trig(target=is_('spell_engine:has_bad_effect')), [dmg(0.3, 0.1, ARCANE, look(burst('F4EBC0', 12, 'magic_star'), burst('E8B84A', 8)), snd('weapon_dagger_impact', 0.6))])
P['blood_scent'] = spell(trig(target={'health_percent_below': 0.35}), [heal(0.12, look(fx('magic_spark', 10, 'PIPE', 0.02, 0.1, color='F0303C', motion='FLOAT', width_factor=2.0)), snd('leeching_impact', 0.4), True), eff('blood_scent', 4, me=True)])
P['jungle_fury'] = spell(trig(), [eff('jungle_fury', 5, look(fx('magic_rage', 2, 'PIPE', 0.03, 0.08, y=0.2, color='E07A30', motion='FLOAT')), me=True, add=6)])
# ---------------------------------------------------------------- double axes
P['bone_crush'] = spell(trig(chance=0.20, batch=True), [eff('crushed', 6, look(burst('EFE4C8', 20), fx('magic_skull', 1, 'LINE_VERTICAL', 0.1, 0.1, color='EFE4C8', motion='ASCEND')), snd('weapon_mace_smash_impact', 0.6, 0.8))])
P['dead_roots'] = spell(trig(chance=0.15, batch=True), [eff('spell_engine:immobilize', 1.5, look(fx('roots', 8, 'PILLAR', 0.0, 0.05, y=0.1), fx('smoke_medium', 6, hi=0.08, color='6A5C46'),
    models=[pop_up('dead_root', 34, -1.0, 1.0, 1.1, 'NONE')]), snd('minecraft:block.roots.break', 1.0, 0.7))], cd=8, batching=True)
P['emerald_guard'] = spell(trig(combo=True, self_=True, aoe=True), [eff('emerald_guard', 5, look(ring('5CE08A'), sign('sign_shield', '7CF0A8'), rise('5CE08A', 10)), snd('generic_healing_impact_3', 0.5))],
    rng=5.0, target='AREA', aim=US, release=look(ground('area_effect_714', '5CE08A')), cd=6)
_a, _b = ahead(1.5, 4, 1.6, 2)
P['frost_peak'] = spell(trig(combo=True), [dmg(0.35, 0.2, FROST, look(burst('BFEFFF', 16, 'magic_frost', 0.4)), snd('generic_frost_impact', 0.7)), eff('minecraft:slowness', 2, amp=1)], target='CASTER',
    deliver=cloud(0.9, 0.45, 8, [fx('snowflake', 2, 'PILLAR', 0.02, 0.2, y=0.1)], 6, 2.0, look(fx('snowflake', 14, 'PILLAR', 0.1, 0.4, y=0.1), fx('frost_shard', 8, 'PILLAR', 0.1, 0.3, y=0.1), models=[pop_up('ice_peak', 26, -1.6, 1.6)]),
        snd('generic_frost_release', 0.5), place=_a, more=_b), cd=3)
# ---------------------------------------------------------------- spears
P['tide'] = spell(trig(chance=0.20, batch=True), [dmg(0.25, 0.5, vis=look(fx('minecraft:splash', 24, hi=0.3), burst('7FC8E8', 14))), push(y=0.28, z=0.85, frame='LOOK')], rng=0.5, melee_range=True, target='AREA',
    aim={'angle_degrees': 120.0, 'vertical_range_multiplier': 0.6}, release=look(fx('minecraft:splash', 40, 'CONE', 0.4, 0.8, angle=50.0, alignment='LOOK'), fx('magic_spark', 26, 'CONE', 0.4, 0.7, color='7FC8E8', angle=50.0, alignment='LOOK', motion='DECELERATE')),
    release_sound=snd('minecraft:entity.player.splash.high_speed', 0.6), cd=4, batching=True)
P['prey_mark'] = spell(trig(), [eff('prey_mark', 6, look(sign('sign_aggro', 'FF8A3A')))])
P['rebellion_banner'] = spell(kill(), [eff('rebellion', 2)], target='CASTER', deliver=cloud(5.0, 8.0, 10, [fx('magic_stripe', 1.5, 'PIPE', 0.05, 0.1, y=0.1, color='E0403A', motion='FLOAT'), fx('magic_spark', 2, 'PILLAR', 0.05, 0.1, y=0.1, color='FFB46A', motion='FLOAT')], 8, 0.4,
        look(ground('area_effect_714', 'E0403A', False, 5.0), models=[model('rebellion_banner', 160, 'NONE', 1.0, [('translate', 0.0, -2.2, 0.0)], [(0, 8, 'EASE_OUT_QUAD', 'translate', 0.0, 2.2, 0.0), (150, 160, 'EASE_IN_QUAD', 'translate', 0.0, -2.4, 0.0)], positioning={'vertical': 0.0})]),
        snd('minecraft:item.goat_horn.sound.2', 0.35, 1.2), place={'location_offset_by_look': 1.2, 'location_yaw_offset': 35.0, 'apply_yaw': True}), cd=20)
P['towline'] = spell(trig(chance=0.20, batch=True), [push(y=0.25, z=-1.05, vis=look(fx('minecraft:bubble_pop', 14, hi=0.2), burst('B8C8D0', 10)), sound=snd('minecraft:entity.fishing_bobber.retrieve', 1.0, 0.7))], cd=3, batching=True)
# ---------------------------------------------------------------- scythes
P['reaping'] = spell(kill(), [heal(0.4, look(fx('magic_spark', 25, 'SPHERE', 0.08, 0.12, color='E8D8A0', motion='DECELERATE', attachment='POSITION', pre_travel=5.0, invert=True), rise('E8D8A0', 10, 'magic_spell')), snd('generic_soul_release', 0.5), True),
    {'action': {'type': 'COOLDOWN', 'apply_to_caster': True, 'cooldown': {'actives': {'duration_add': -2.0}}}, 'visuals': look(sign('sign_hourglass', 'E8D8A0'))}])
P['blood_hex'] = spell(trig(), [eff('blood_hex', 8, look(fx('magic_spell', 5, 'PIPE', 0.02, 0.08, color='3CE8D8', motion='ASCEND'))), {'action': {'type': 'CUSTOM', 'custom': {'handler': NS + 'hex_owner', 'intent': 'HARMFUL'}}}])
P['blood_hex_burst'] = silent(spell([], [dmg(0.6, 0.4, SOUL, look(burst('3CE8D8', 14, 'magic_spell'))), eff('blood_hex', 8), {'action': {'type': 'CUSTOM', 'custom': {'handler': NS + 'hex_owner', 'intent': 'HARMFUL'}}}],
    area_impact=area(3.5, look(burst('3CE8D8', 40, 'magic_spell', 0.55), fx('dripping_blood', 20, hi=0.4), ground('area_effect_293', '28B8AC', False, 3.4)), snd('generic_soul_release', 0.9, 0.7))))
P['shadow_crescent'] = spell(trig(combo=True), [dmg(0.4, 0.3, vis=look(burst('8A5AC0', 14, 'magic_spell'), fx('smoke_medium', 4, hi=0.1, color='3A2A4A')), sound=snd('weapon_sickle_impact_large', 0.5))], rng=9.0,
    deliver=shot('shadow_crescent', 0.9, 2.0, 2.2, 0.6, pierce=999, trail=[fx('magic_spell', 3, 'CIRCLE', 0.01, 0.05, color='7A4AB0', motion='FLOAT')], sound=snd('weapon_swipe_launch', 0.8, 0.8)))
P['frozen_moment'] = spell(trig(chance=0.12, batch=True), [eff('frozen_moment', 2, look(sign('sign_hourglass', 'E8E4C8'), ring('E8E4C8'), burst('E8E4C8', 16)), snd('minecraft:block.bell.use', 0.5, 0.6))], cd=8, batching=True)
P['abyss_pull'] = spell(trig(combo=True), [push(y=0.14, z=-0.8, allow_on_center_target=False)], area_impact=area(5.0,
    look(fx('magic_spell', 40, 'SPHERE', 0.25, 0.4, color='4A5A8A', motion='DECELERATE', pre_travel=9.0, invert=True), ground('area_effect_293', '36406A', False, 2.6), fx('smoke_medium', 14, hi=0.05, color='20242E')), snd('generic_soul_casting', 0.8, 0.7)), cd=3)
# ---------------------------------------------------------------- staffs
P['resonance'] = spell(trig('SPELL_IMPACT_SPECIFIC', spell=CAST, impact={'impact_type': 'DAMAGE', 'critical': True}), [dict(dmg(0.3, 0.1, vis=look(burst('8FD8FF', 14, 'magic_frost', 0.5)), sound=snd('minecraft:block.amethyst_cluster.break', 0.8, 1.2), min_power=7.0))], FROST, 20.0,
    deliver=shot('crystal_shard', 0.7, 0.9, 0.5, 0.5, homing=4.0, angles=[12.0, 25.0, 40.0, 60.0], offsets=[{'pitch': -80.0}, {'yaw': 70.0, 'pitch': -50.0}, {'yaw': -70.0, 'pitch': -50.0}], to_target=True, trail=[fx('snowflake', 1, 'CIRCLE', 0.0, 0.03)], sound=snd('minecraft:block.amethyst_block.chime', 1.0, 1.4)), cd=1)
P['lullaby'] = spell(trig('SPELL_IMPACT_SPECIFIC', chance=0.15, batch=True, spell=CAST, impact={'impact_type': 'DAMAGE'}), [eff('slumber', 2, look(ring('A8E0DC'), burst('C8F0EC', 18, 'magic_star', 0.2)), snd('minecraft:block.amethyst_block.resonate', 1.0, 0.8))], ARCANE, cd=10, batching=True)
P['crossing'] = spell(trig('DAMAGE_TAKEN', chance=0.20, self_=True, aoe=True), [dict(dmg(0.8, 1.0, vis=look(burst('C070FF', 18, 'magic_arcane', 0.5)), min_power=7.0)), {'action': {'type': 'CUSTOM', 'apply_to_caster': True, 'custom': {'handler': NS + 'step_back', 'intent': 'HELPFUL'}}}], ARCANE,
    area_impact=area(3.0, look(burst('A050F0', 40, 'magic_arcane', 0.6), ground('area_effect_293', '9A4AE8', False, 3.0)), snd('generic_arcane_release', 0.9), execute_action_type='DAMAGE'), cd=12)
P['bloom_path'] = spell(trig('SPELL_IMPACT_SPECIFIC', spell=CAST, impact={'impact_type': 'HEAL'}), [heal(0.15, look(rise('9CE070', 6, 'magic_heal')), attribute=None)], HOLY,
    deliver=cloud(2.5, 5.0, 20, [fx('minecraft:cherry_leaves', 0.6, 'PILLAR', 0.0, 0.05, y=1.0), fx('magic_heal', 1, 'PILLAR', 0.02, 0.08, y=0.1, color='9CE070', motion='FLOAT'), fx('ground_glow', 0.1, 'NONE', 0, 0, 'GROUND', color='9CE070')], 8, 0.5,
        look(ground('area_effect_658', '9CE070', False, 2.5)), snd('generic_healing_release', 0.6)), cd=8, batching=True)
# ---------------------------------------------------------------- hammers, maces
P['critical_mass'] = spell(trig(combo=True), [dmg(0.8, 0.9, ARCANE, look(burst('7FD8FF', 16, 'magic_arcane', 0.5)))], target='FROM_TRIGGER',
    deliver=cloud(3.0, 1.6, 30, [fx('magic_spark', 3, 'SPHERE', 0.1, 0.16, color='7FD8FF', motion='DECELERATE', pre_travel=5.0, invert=True)], 12, 0.8,
        look(models=[model('star_orb', 32, 'GLOW_TRANSLUCENT', 0.4, [('translate', 0.0, 1.2, 0.0)], [(0, 30, 'EASE_IN_QUAD', 'scale', 1.6, 1.6, 1.6), (0, 32, 'LINEAR', 'rotate', 0.0, 720.0, 0.0)], positioning={'vertical': 0.0})]), snd('generic_arcane_casting', 0.6),
        despawn=look(burst('BFF0FF', 60, 'magic_star', 0.7), ground('area_effect_293', '5AC8FF', False, 3.0)), despawn_sound=snd('generic_arcane_release', 1.0, 0.7)), cd=3)
P['petrify'] = spell(trig(chance=0.12, batch=True), [eff('spell_engine:stun', 1.5, look(fx('minecraft:ash', 30, 'PIPE', 0.02, 0.08), burst('B0A89C', 16), fx('smoke_medium', 8, hi=0.06, color='8A8278'), models=[model('stone_shell', 30, 'NONE', 1.4, [('scale', -0.6, -0.6, -0.6)], [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.6, 0.6, 0.6), (26, 30, 'EASE_IN_QUAD', 'scale', -0.9, -0.9, -0.9)], positioning={'vertical': 0.0}, follow_entity=True)]), snd('minecraft:block.deepslate.place', 1.0, 0.6))], cd=10, batching=True)
P['acid'] = spell(trig(chance=0.20, batch=True), [dmg(0.12, 0.0, vis=look(burst('9CF03C', 6))), eff('corroded', 3)],
    deliver=cloud(2.0, 4.0, 10, [fx('magic_spell', 1.5, 'PILLAR', 0.01, 0.06, y=0.1, color='8CE82C', motion='ASCEND'), fx('minecraft:item_slime', 1, 'PILLAR', 0.02, 0.1, y=0.1)], 6, 0.3, look(ground('area_effect_293', '78D820', False, 2.0), models=[model('acid_pool', 80, 'GLOW_TRANSLUCENT', 1.0, [('scale', -0.9, 0.0, -0.9)], [(0, 6, 'EASE_OUT_QUAD', 'scale', 0.9, 0.0, 0.9), (70, 80, 'EASE_IN_QUAD', 'scale', -0.95, 0.0, -0.95)], positioning={'vertical': 0.0})]), snd('poison_cloud_spawn', 0.8)), cd=5, batching=True)
P['eruption'] = spell(trig(combo=True), [dmg(0.35, 0.0, FIRE, look(fx('flame', 12, 'PILLAR', 0.05, 0.2, y=0.1), models=[pop_up('molten_rock', 26, -1.3, 1.3)])), fire(2), push(y=0.4)],
    area_impact=area(2.5, look(fx('minecraft:lava', 14, 'PILLAR', 0.1, 0.4, y=0.1), fx('flame_spark', 24, hi=0.4), fx('smoke_large', 6, 'PILLAR', 0.02, 0.08, y=0.1)), snd('weapon_ground_slam', 0.8)), cd=3)
P['rotten_wounds'] = spell(trig(chance=0.15, batch=True), [eff('minecraft:poison', 5, look(burst('8CD040', 16, 'magic_spell', 0.2)), snd('generic_poison_impact', 0.6), amp=1), eff('festering', 5)])
P['furnace_heat'] = spell(trig(target=is_('spell_engine:is_on_fire')), [dmg(0.4, 0.5, FIRE), fire(4)], area_impact=area(2.5, look(fx('fire_explosion', 1, hi=0.1), fx('flame_spark', 24, hi=0.45)), snd('generic_fire_impact_1', 0.8)), cd=2, batching=True)
P['furnace_ignite'] = silent(spell(trig(chance=0.25), [fire(4, look(fx('flame', 10, 'PILLAR', 0.05, 0.12, y=0.1)))]))
P['mirage'] = spell(trig(chance=0.15, batch=True), [dmg(0.6, 0.3, ARCANE, look(burst('5CE8D8', 14), burst('F0C860', 8), models=[model(NS + 'mirage_flail', 12, 'GLOW_TRANSLUCENT', 1.6, [('translate', 0.0, 0.9, 0.0), ('rotate', 0.0, 0.0, 70.0)], [(0, 8, 'EASE_IN_QUAD', 'rotate', 0.0, 0.0, -140.0), (8, 12, 'LINEAR', 'scale', -0.95, -0.95, -0.95)])]), snd('generic_arcane_release', 0.5, 1.5))],
    deliver={'delay': 8})

# ================================================================ the second pack
RANGED = 'ranged_weapon:damage'
def from_attr(i, attribute): i['attribute'] = attribute; return i
def flat(id, dur, scale=1.0, light='GLOW_TRANSLUCENT', turn=0.0, grow=0.8, start=4, out=8):  # a picture on the ground that opens and closes
    return model(id, dur, light, scale, [('scale', -grow, 0.0, -grow)], [(0, start, 'EASE_OUT_QUAD', 'scale', grow, 0.0, grow), (dur - out, dur, 'EASE_IN_QUAD', 'scale', -0.95, 0.0, -0.95)]
                 + ([(0, dur, 'LINEAR', 'rotate', 0.0, turn, 0.0)] if turn else []), positioning={'vertical': 0.0})
# ---------------------------------------------------------------- series
P['drill'] = spell([trig(chance=0.10, batch=True, self_=True, aoe=True), trig('ARROW_IMPACT', chance=0.10, batch=True, self_=True, aoe=True)],
    [eff('drilled', 5, look(sign('sign_fist', 'F0D8A8'), rise('E8C07A', 10)), snd('speed_boost', 0.5, 1.1))], cd=3, batching=True)
P['thorns'] = spell(trig('DAMAGE_TAKEN', chance=0.30, target=is_('near', '4.5')), [dmg(0.2, 0.3, vis=look(burst('D8DCE4', 14, 'magic_star', 0.3), fx('minecraft:crit', 10, hi=0.4)), sound=snd('weapon_dagger_impact', 0.7)),
    eff('spell_engine:bleed', 3, look(fx('dripping_blood', 12, 'PIPE', 0.02, 0.1, y=0.6)))], cd=2)
P['feint'] = spell(trig(combo=True, self_=True, aoe=True), [eff('feint', 3, look(sign('sign_speed', 'BFE8FF'), fx('smoke_medium', 6, 'CIRCLE', 0.05, 0.12, y=0.1, color='E8F0F8')), snd('dodge', 0.5, 1.2))])
P['bone_call'] = spell(kill(False, True) + [trig('ARROW_IMPACT', target=DEAD, aoe=True)], [dmg(0.5, 0.3, vis=look(burst('F0E8C8', 16, 'magic_star', 0.35), fx('smoke_medium', 4, hi=0.08, color='C8BC98')), sound=snd('minecraft:entity.skeleton.hurt', 0.8, 0.8))],
    rng=9.0, target='AREA', aim={'vertical_range_multiplier': 0.6}, cap=1, deliver=shot('bone_shard', 0.8, 1.0, 0.6, 0.6, homing=12.0, to_target=True, trail=[fx('magic_spell', 1, 'CIRCLE', 0.0, 0.03, color='E8DCB0', motion='FLOAT')], sound=snd('minecraft:entity.skeleton.ambient', 0.8, 1.3), spin=24.0), cd=1)
P['smith_script'] = spell(trig(chance=0.12, batch=True), [dmg(0.5, 0.3, ARCANE, look(burst('FF9A5A', 18, 'magic_arcane', 0.4), burst('FFE0A8', 8, 'magic_star')), snd('weapon_spear_stab', 0.7, 1.2))],
    rng=12.0, deliver=shot('rune_blade', 0.9, 1.2, 0.7, 0.7, homing=8.0, angles=[10.0, 30.0, 50.0], offsets=[{'pitch': -45.0}], to_target=True, trail=[fx('magic_arcane', 1, 'CIRCLE', 0.0, 0.03, color='FF9A5A', motion='FLOAT')], sound=snd('weapon_spear_throw', 0.8, 1.2)), cd=2, batching=True)
P['ghost_trace'] = spell(trig('ROLL'), [dmg(0.4, 0.3, SOUL, look(burst('9FD8F0', 14, 'magic_spell')), snd('generic_soul_release', 0.5, 1.2))], target='CASTER',
    deliver=cloud(2.5, 1.0, 16, [fx('magic_spell', 2, 'PIPE', 0.02, 0.08, y=0.1, color='8FC8E8', motion='FLOAT')], 6, 0.9, look(ground('area_effect_293', '6FB0D8', False, 2.5), models=[model('ghost', 20, 'GLOW_TRANSLUCENT', 1.15, [('scale', -0.4, -0.4, -0.4)],
        [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.4, 0.4, 0.4), (8, 16, 'EASE_IN_QUAD', 'rotate', 0.0, 360.0, 0.0), (14, 20, 'EASE_IN_QUAD', 'scale', -0.5, 0.2, -0.5)], positioning={'vertical': 0.0})]), snd('generic_soul_casting', 0.5, 1.3),
        despawn=look(burst('BFE8F8', 24, 'magic_spell', 0.4))), cd=4)
# ---------------------------------------------------------------- claymores
P['heavy_stone'] = spell(trig(combo=True), [dmg(0.6, 0.2, ARCANE, look(burst('B088F0', 14, 'magic_arcane', 0.4), fx('smoke_medium', 6, hi=0.1, color='5A5264')), snd('weapon_ground_slam', 0.8, 0.8))],
    deliver=cloud(2.5, 1.0, 17, [fx('magic_spell', 3, 'PILLAR', 0.05, 0.2, y=0.1, color='8A60D0', motion='ASCEND')], 6, 0.9, look(ground('area_effect_293', '6A48B0', False, 2.5), models=[model('meteor_rocks', 20, 'NONE', 1.5,
        [('translate', 0.0, -1.0, 0.0)], [(0, 9, 'EASE_OUT_QUAD', 'translate', 0.0, 3.2, 0.0), (0, 14, 'LINEAR', 'rotate', 0.0, 50.0, 0.0), (13, 17, 'EASE_IN_QUAD', 'translate', 0.0, -3.0, 0.0), (18, 20, 'LINEAR', 'scale', -0.8, -0.8, -0.8)], positioning={'vertical': 0.0})]),
        snd('minecraft:block.deepslate.break', 1.0, 0.6), despawn=look(fx('smoke_large', 8, 'CIRCLE', 0.1, 0.2, y=0.1, color='6A6272'), burst('B088F0', 24, 'magic_arcane', 0.5))), cd=3)
P['deep_bite'] = spell(trig(), [eff('hound_bite', 8, me=True, add=4)])
P['deep_bite_tear'] = silent(spell(trig(caster=is_('stacks', NS + 'hound_bite|4')), [dmg(0.3, 0.2, vis=look(fx('dripping_blood', 26, hi=0.35), burst('E03038', 18), models=[model('bite', 14, 'GLOW_TRANSLUCENT', 1.2, [('scale', 0.5, 0.5, 0.5)], [(0, 4, 'EASE_IN_QUAD', 'scale', -0.5, -0.5, -0.5), (9, 14, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]),
    sound=snd('weapon_sickle_impact_large', 0.8, 0.8)), eff('spell_engine:bleed', 6, amp=3), spend('hound_bite')]))
P['dread'] = spell(kill(False, True), [eff('dread', 5, look(fx('magic_skull', 1, 'LINE_VERTICAL', 0.1, 0.1, color='C89A70', motion='ASCEND'), burst('8A5A3A', 10, 'magic_spell', 0.2)))], rng=7.0, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(ground('area_effect_293', 'A06A40'), fx('smoke_large', 14, 'CIRCLE', 0.15, 0.3, y=0.1, color='5A4030')), release_sound=snd('minecraft:entity.ravager.roar', 0.45, 0.8), cd=6)
P['united'] = spell(trig(combo=True), [eff('united', 1.5)], target='CASTER', deliver=cloud(3.0, 4.0, 10, [fx('magic_holy', 1.5, 'PILLAR', 0.03, 0.08, y=0.1, color='FFE9A8', motion='FLOAT')], 8, 0.8,
    look(models=[flat('union_seal', 80, 3.0, turn=90.0)]), snd('generic_healing_release', 0.5, 1.2)), cd=8)
P['weightless'] = spell(trig(combo=True), [dmg(0.2, 0.0, ARCANE, look(burst('B48CFF', 16, 'magic_arcane', 0.3))), eff('minecraft:levitation', 1.2, look(fx('magic_spell', 16, 'PIPE', 0.05, 0.15, y=0.1, color='9A70E8', motion='ASCEND', width_factor=1.6), ring('B48CFF'),
    models=[dict(flat('gravity_ring', 26, 1.2, turn=180.0))]), snd('generic_arcane_release', 0.7, 0.6), amp=2)], cd=5)
# ---------------------------------------------------------------- swords, sickles
P['radiant_edge'] = spell(trig('SPELL_CAST', spell=CAST, self_=True, aoe=True), [dmg(0.6, 0.4, ARCANE, look(burst('A8D0FF', 22, 'magic_star', 0.45), fx('minecraft:sweep_attack', 1, 'NONE', 0, 0)), snd('generic_arcane_release', 0.7, 1.4))],
    deliver={'type': 'STASH_EFFECT', 'stash_effect': {'id': NS + 'radiant_edge', 'duration': 6.0, 'consume': 1, 'triggers': [trig()]}}, release_sound=snd('weapon_shing_a', 0.6, 1.3))
P['blade_dance'] = spell(trig(combo=True), [dmg(0.22, 0.1, vis=look(burst('FF5A5A', 8, 'magic_star', 0.3)), sound=snd('weapon_sword_swing', 0.6, 1.3))], target='CASTER',
    deliver=cloud(2.8, 0.8, 7, [fx('magic_stripe', 2, 'PIPE', 0.02, 0.06, y=0.5, color='FF8A6A', motion='FLOAT')], 6, 0.9, look(models=[model('blade_whirl', 16, 'GLOW_TRANSLUCENT', 2.4, [('translate', 0.0, 0.9, 0.0)], [(0, 16, 'LINEAR', 'rotate', 0.0, -720.0, 0.0), (11, 16, 'EASE_IN_QUAD', 'scale', -0.95, 0.0, -0.95)], positioning={'vertical': 0.0})]),
        snd('whirlwind', 0.6, 1.3)), cd=2)
P['faded_sun'] = spell(trig(), [eff('faded_sun', 8, look(fx('magic_spell', 4, 'PIPE', 0.02, 0.08, color='4A4458', motion='ASCEND')), add=6)])
P['faded_sun_burst'] = silent(spell(trig(target=is_('stacks', NS + 'faded_sun|6')), [dmg(0.9, 0.3, SOUL), eff('minecraft:blindness', 3), spend('faded_sun', False, False)],
    area_impact=area(2.0, look(burst('3A3448', 36, 'magic_spell', 0.5), burst('FFE8B0', 10, 'magic_star', 0.5), ground('area_effect_293', '58506E', False, 2.2), models=[model('dead_sun', 20, 'GLOW_TRANSLUCENT', 0.5, [('translate', 0.0, 1.0, 0.0)],
        [(0, 6, 'EASE_OUT_QUAD', 'scale', 1.0, 1.0, 1.0), (0, 20, 'LINEAR', 'rotate', 0.0, 120.0, 60.0), (12, 20, 'EASE_IN_QUAD', 'scale', -1.45, -1.45, -1.45)])]), snd('generic_soul_release', 0.9, 0.6), execute_action_type='DAMAGE')))
P['cursed_blood'] = spell(trig(combo=True), [dmg(0.5, 0.4, FIRE, look(fx('flame', 12, 'PILLAR', 0.05, 0.2, y=0.1), fx('dripping_blood', 12, hi=0.3)), snd('generic_fire_impact_2', 0.7, 0.9)), fire(3)],
    deliver=cloud(2.2, 0.9, 15, [fx('magic_spell', 3, 'PILLAR', 0.02, 0.08, y=0.1, color='A03AC0', motion='ASCEND')], 8, 1.0, look(models=[flat('cursed_slash', 18, 2.0)]), snd('weapon_sickle_impact_large', 0.6, 0.7),
        despawn=look(fx('fire_explosion', 1, hi=0.1), burst('C050E0', 26, 'magic_spell', 0.5), fx('flame_spark', 20, hi=0.4)), despawn_sound=snd('generic_fire_impact_1', 0.8)), cd=3)
P['cold_venom'] = spell(trig(chance=0.20, batch=True), [eff('minecraft:poison', 5, look(burst('A8D060', 16, 'magic_spell', 0.2), sign('magic_skull', 'B8E070')), snd('generic_poison_impact', 0.6))])
P['cold_venom_strike'] = silent(spell(trig(target=is_('stacks', 'minecraft:poison|1')), [dmg(0.4, 0.1, vis=look(burst('C8E878', 12, 'magic_spell', 0.35), fx('snowflake', 6, hi=0.2)), sound=snd('weapon_dagger_impact', 0.7, 0.8))], cd=1))
P['brambles'] = spell(trig(), [eff('brambles', 4, look(fx('roots', 4, 'PILLAR', 0.0, 0.05, y=0.1), models=[model('bramble_coil', 24, 'NONE', 1.2, [('scale', 0.4, -0.7, 0.4)], [(0, 5, 'EASE_OUT_QUAD', 'scale', -0.4, 0.7, -0.4), (18, 24, 'EASE_IN_QUAD', 'scale', -0.9, -0.9, -0.9)], positioning={'vertical': 0.0}, follow_entity=True)]), snd('minecraft:block.sweet_berry_bush.place', 0.8, 0.8)),
    eff('spell_engine:bleed', 4)])
P['stardust'] = spell(trig(combo=True), [dmg(0.55, 0.3, ARCANE, look(burst('8AB4FF', 14, 'magic_star', 0.45)))],
    deliver=cloud(3.0, 1.0, 17, [fx('magic_star', 3, 'SPHERE', 0.02, 0.08, color='B8A0FF', motion='FLOAT')], 10, 0.8, look(models=[model('stardust', 20, 'GLOW_TRANSLUCENT', 0.4, [('translate', 0.0, 1.0, 0.0)],
        [(0, 8, 'EASE_OUT_QUAD', 'scale', 1.5, 1.5, 1.5), (0, 18, 'LINEAR', 'rotate', 0.0, 110.0, 0.0), (15, 18, 'EASE_IN_QUAD', 'scale', 0.6, 0.6, 0.6)], positioning={'vertical': 0.0})]), snd('minecraft:block.amethyst_block.chime', 1.0, 0.8),
        despawn=look(burst('D8E8FF', 50, 'magic_star', 0.7), burst('8A5AF0', 30, 'magic_arcane', 0.6), ground('area_effect_658', '6A7AF0', False, 3.0)), despawn_sound=snd('generic_arcane_release', 0.9, 1.1)), cd=3)
# ---------------------------------------------------------------- daggers
P['black_flame'] = spell(trig(chance=0.15, batch=True), [eff('black_flame', 4, look(burst('2A2430', 22, 'magic_spell', 0.3), fx('minecraft:soul_fire_flame', 12, 'PILLAR', 0.02, 0.08, y=0.1), models=[model('black_fire', 22, 'GLOW_TRANSLUCENT', 1.1, [('scale', -0.2, -0.9, -0.2)],
    [(0, 5, 'EASE_OUT_QUAD', 'scale', 0.2, 0.9, 0.2), (14, 22, 'EASE_IN_QUAD', 'scale', -0.5, -0.95, -0.5)], positioning={'vertical': 0.0}, follow_entity=True)]), snd('generic_fire_ignite', 0.7, 0.6)), fire(4)], cd=4, batching=True)
P['calling'] = spell(trig('ROLL', self_=True), [eff('calling', 5, look(rise('FFF0B8', 10, 'magic_holy')), snd('generic_healing_casting', 0.4, 1.4))])
P['calling_blades'] = silent(spell(trig(caster=is_('stacks', NS + 'calling|1')), [dmg(0.3, 0.1, HOLY, look(burst('FFF2B0', 14, 'magic_holy', 0.4)), snd('weapon_dagger_impact', 0.6, 1.3)), spend('calling')], rng=12.0,
    deliver=shot('light_blade', 0.8, 1.0, 0.6, 0.6, homing=10.0, angles=[14.0, 30.0, 50.0], offsets=[{'yaw': 75.0, 'pitch': -40.0}, {'yaw': -75.0, 'pitch': -40.0}], to_target=True, trail=[fx('magic_holy', 1, 'CIRCLE', 0.0, 0.03, color='FFF2B0', motion='FLOAT')], sound=snd('weapon_dagger_throw', 0.7, 1.3)), cd=1))
P['blood_thread'] = spell(trig(chance=0.25, batch=True), [dmg(0.3, 0.2, vis=look(burst('E8203C', 12), fx('dripping_blood', 10, hi=0.2)), sound=snd('weapon_sickle_impact_small', 0.6)), eff('spell_engine:bleed', 4)], rng=9.0,
    deliver=shot('blood_crescent', 1.0, 1.3, 1.5, 0.6, pierce=999, trail=[fx('dripping_blood', 2, 'CIRCLE', 0.0, 0.03), fx('magic_spell', 1, 'CIRCLE', 0.0, 0.04, color='D01830', motion='FLOAT')], sound=snd('weapon_swipe_launch', 0.7, 1.3)), cd=2, batching=True)
P['crimson_rot'] = spell(trig(), [eff('crimson_rot', 6, look(fx('magic_spell', 5, 'PIPE', 0.02, 0.08, color='E04A2A', motion='ASCEND'), fx('minecraft:crimson_spore', 6, hi=0.05)), add=5)])
# ---------------------------------------------------------------- claws, fists
P['claw_tracks'] = spell(trig(combo=True), [dmg(0.35, 0.3, vis=look(burst('F0D8A0', 12, 'magic_star', 0.3), fx('minecraft:crit', 5, hi=0.3)), sound=snd('weapon_sickle_impact_small', 0.6, 0.8))], rng=7.0,
    deliver=shot('claw_wave', 0.8, 1.3, 1.0, 0.7, pierce=999, offsets=[{'yaw': 0.0}, {'yaw': 28.0}, {'yaw': -28.0}], trail=[fx('magic_star', 1, 'CIRCLE', 0.0, 0.03, color='E8CC98', motion='FLOAT')], sound=snd('weapon_swipe_launch', 0.8, 0.7)), cd=2)
P['hound_dash'] = spell(trig('ROLL', self_=True), [{'action': {'type': 'CUSTOM', 'apply_to_caster': True, 'custom': {'handler': NS + 'dash', 'intent': 'HELPFUL'}}, 'visuals': look(fx('magic_stripe', 8, 'PIPE', 0.05, 0.12, y=0.1, color='C8D4E0', motion='FLOAT')), 'sound': snd('weapon_cleave', 0.5, 1.4)}])
P['hound_dash_cut'] = silent(spell([], [dmg(0.45, 0.2, vis=look(burst('E8F0F8', 14, 'magic_star', 0.35), models=[model('claw_mark', 12, 'GLOW_TRANSLUCENT', 1.2, [('scale', -0.5, -0.5, -0.5)], [(0, 3, 'EASE_OUT_QUAD', 'scale', 0.5, 0.5, 0.5), (7, 12, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]),
    sound=snd('weapon_sickle_impact_small', 0.8, 1.1))]))
P['from_above'] = spell(trig(caster=is_('airborne')), [dmg(0.5, 0.4, vis=look(burst('DCE4F0', 16, 'magic_star', 0.4), fx('minecraft:crit', 16, hi=0.5), fx('smoke_medium', 8, 'CIRCLE', 0.1, 0.2, y=0.1, color='6A7280')), sound=snd('weapon_claymore_impact', 0.6, 1.3))])
P['bear_roar'] = spell(trig('DAMAGE_TAKEN', chance=0.20, self_=True, aoe=True), [push(y=0.25, z=0.6, vis=look(burst('E85040', 8, 'magic_rage', 0.3))), eff('bear_rage', 5, me=True)], rng=4.5, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(ground('area_effect_293', 'D83A2C'), fx('magic_rage', 24, 'CIRCLE', 0.3, 0.5, y=0.5, color='E84A38', motion='DECELERATE'), sign('sign_aggro', 'FF6A50')), release_sound=snd('minecraft:entity.polar_bear.warning', 1.0, 0.7), cd=10)
P['plague_touch'] = spell(trig(), [eff('minecraft:poison', 4, look(fx('magic_spell', 6, 'PIPE', 0.02, 0.08, color='B83848', motion='ASCEND')), snd('generic_poison_impact', 0.35))])
P['plague_spread'] = silent(spell(kill(), [eff('minecraft:poison', 5, look(burst('C04858', 8, 'magic_spell', 0.15)), amp=1)], deliver=cloud(3.0, 2.0, 10, [fx('smoke_large', 1.2, 'PILLAR', 0.01, 0.04, y=0.1, color='8A3040'), fx('magic_skull', 0.3, 'PILLAR', 0.02, 0.05, y=0.2, color='D88088', motion='FLOAT')], 0, 0.8,
    look(burst('B83848', 34, 'magic_spell', 0.45), ground('area_effect_293', 'A02838', False, 3.0)), snd('poison_cloud_spawn', 0.8, 0.9))))
P['mad_flame'] = spell(trig(chance=0.12, batch=True), [eff('mad_flame', 4, look(burst('FFD028', 24, 'magic_spell', 0.4), fx('flame', 14, 'PILLAR', 0.05, 0.15, y=0.1), models=[model('mad_eye', 24, 'GLOW_TRANSLUCENT', 0.9, [('translate', 0.0, 1.5, 0.0), ('scale', -0.7, -0.9, -0.7)],
    [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.7, 0.9, 0.7), (0, 24, 'LINEAR', 'rotate', 0.0, 200.0, 0.0), (18, 24, 'EASE_IN_QUAD', 'scale', -0.7, -0.95, -0.7)], follow_entity=True)]), snd('generic_fire_release', 0.6, 1.4)), fire(4)], cd=5, batching=True)
P['snake_bite'] = spell(trig(chance=0.15, batch=True), [dmg(0.35, 0.1, vis=look(burst('60E090', 14, 'magic_spell', 0.35), models=[model('ghost_snake', 18, 'GLOW_TRANSLUCENT', 1.2, [('translate', 0.0, 1.6, -0.6), ('rotate', -50.0, 0.0, 0.0), ('scale', -0.4, -0.4, -0.4)],
    [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.4, 0.4, 0.4), (4, 9, 'EASE_IN_QUAD', 'rotate', 80.0, 0.0, 0.0), (4, 9, 'EASE_IN_QUAD', 'translate', 0.0, -0.8, 0.6), (12, 18, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]), sound=snd('minecraft:entity.evoker_fangs.attack', 0.7, 1.4)),
    eff('minecraft:poison', 4, amp=2)], cd=4, batching=True)
P['dragon_breath'] = spell(trig(chance=0.20, batch=True, aoe=True), [dmg(0.35, 0.4, FIRE, look(fx('flame', 10, 'PILLAR', 0.05, 0.15, y=0.1)), snd('generic_fire_impact_2', 0.6)), fire(3)], rng=5.0, target='AREA', aim={'angle_degrees': 70.0, 'vertical_range_multiplier': 0.6},
    release=look(fx('flame', 50, 'CONE', 0.35, 0.8, angle=28.0, alignment='LOOK'), fx('flame_medium_a', 24, 'CONE', 0.3, 0.6, angle=22.0, alignment='LOOK'), fx('flame_spark', 30, 'CONE', 0.4, 0.9, angle=32.0, alignment='LOOK'), fx('smoke_large', 8, 'CONE', 0.2, 0.4, angle=25.0, alignment='LOOK', color='4A3A34')),
    release_sound=snd('minecraft:entity.ender_dragon.shoot', 0.7, 1.1), cd=4, batching=True)
# ---------------------------------------------------------------- double axes
P['ruler_storm'] = spell(trig(combo=True, aoe=True), [dmg(0.3, 0.0, vis=look(burst('F0DC90', 10, 'magic_star', 0.3))), push(y=0.3, z=0.7)], rng=4.0, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(fx('area_swirl', 1, 'NONE', 0, 0, color='F0E0A8', scale_with='RANGE', attachment='POSITION'), fx('smoke_medium', 30, 'CIRCLE', 0.2, 0.45, y=0.2, color='E8E0C8'), models=[model('storm', 20, 'GLOW_TRANSLUCENT', 2.0, [('scale', -0.7, -0.5, -0.7)],
        [(0, 6, 'EASE_OUT_QUAD', 'scale', 0.7, 0.5, 0.7), (0, 20, 'LINEAR', 'rotate', 0.0, -900.0, 0.0), (13, 20, 'EASE_IN_QUAD', 'scale', 0.3, -0.95, 0.3)], positioning={'vertical': 0.0})]), release_sound=snd('generic_wind_gust', 0.9, 0.9), cd=4)
P['dead_lightning'] = spell(trig(chance=0.15, batch=True), [dmg(0.45, 0.2, LIGHT, look(burst('E8C040', 18, 'magic_star', 0.45), burst('2A2430', 14, 'magic_spell', 0.4), models=[model('dead_lightning', 14, 'GLOW_TRANSLUCENT', 1.2, [('scale', -0.6, 0.0, -0.6)],
    [(0, 2, 'EASE_OUT_QUAD', 'scale', 0.6, 0.0, 0.6), (4, 6, 'LINEAR', 'scale', -0.4, 0.0, -0.4), (6, 8, 'LINEAR', 'scale', 0.4, 0.0, 0.4), (9, 14, 'EASE_IN_QUAD', 'scale', -0.95, 0.0, -0.95)], positioning={'vertical': 0.0})]), snd('generic_lightning_release', 0.7, 0.7)), eff('death_touch', 5)], cd=3, batching=True)
P['execution'] = spell(trig(target={'health_percent_below': 0.20}), [dmg(0.6, 0.2, vis=look(fx('dripping_blood', 24, hi=0.35), burst('F05048', 16, 'magic_star', 0.4), models=[model('headsman', 14, 'GLOW_TRANSLUCENT', 1.3, [('translate', 0.0, 2.6, 0.0)],
    [(0, 5, 'EASE_IN_QUAD', 'translate', 0.0, -2.2, 0.0), (9, 14, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]), sound=snd('weapon_claymore_impact', 0.9, 0.7))], cd=1)
P['anchor_drop'] = spell(trig(combo=True), [dmg(0.25, 0.1), eff('spell_engine:stun', 0.7, look(burst('E89858', 10, 'magic_star', 0.2)))], area_impact=area(3.0, look(ground('area_effect_293', 'D07838', False, 3.0), fx('smoke_large', 12, 'CIRCLE', 0.12, 0.25, y=0.1, color='8A6A50'), fx('minecraft:splash', 24, 'CIRCLE', 0.2, 0.4, y=0.1),
    models=[model('anchor', 26, 'NONE', 1.3, [('translate', 0.0, 3.2, 0.0)], [(0, 5, 'EASE_IN_QUAD', 'translate', 0.0, -3.0, 0.0), (18, 26, 'EASE_IN_QUAD', 'translate', 0.0, -2.0, 0.0)], positioning={'vertical': 0.0})]), snd('minecraft:block.anvil.land', 0.5, 0.6)), cd=6)
# ---------------------------------------------------------------- spears
P['blood_thirst'] = spell(trig(target=is_('stacks', 'spell_engine:bleed|1')), [heal(0.15, look(fx('magic_spark', 12, 'SPHERE', 0.08, 0.12, color='F0304A', motion='DECELERATE', attachment='POSITION', pre_travel=5.0, invert=True)), snd('leeching_impact', 0.4), True)], cd=1)
P['blood_thirst_cut'] = silent(spell(trig(chance=0.25, batch=True), [eff('spell_engine:bleed', 5, look(fx('dripping_blood', 14, 'PIPE', 0.02, 0.1, y=0.6)), snd('weapon_spear_stab', 0.5, 0.8))]))
P['blood_communion'] = spell(trig(combo=True), [dmg(0.3, 0.2, vis=look(fx('dripping_blood', 12, hi=0.25))), eff('spell_engine:bleed', 4)], area_impact=area(2.5, look(burst('E02038', 36, 'magic_spell', 0.5), fx('dripping_blood', 30, hi=0.45),
    models=[flat('blood_sigil', 30, 1.6, turn=60.0)]), snd('generic_soul_release', 0.8, 0.8)), cd=3)
P['lava_drops'] = spell(trig(chance=0.20, batch=True), [dmg(0.15, 0.0, FIRE, look(fx('flame', 6, 'PILLAR', 0.05, 0.12, y=0.1))), fire(3)], deliver=cloud(2.3, 3.0, 10, [fx('minecraft:lava', 0.4, 'PILLAR', 0.05, 0.15, y=0.1), fx('flame_ground', 1.2, 'PILLAR', 0, 0.02, y=0.1), fx('flame_spark', 1, 'PILLAR', 0.03, 0.12, y=0.1)], 12, 0.8,
    look(fx('minecraft:lava', 12, 'PILLAR', 0.1, 0.4, y=0.1), models=[flat('lava_splash', 60, 2.2, out=12)]), snd('minecraft:item.bucket.empty_lava', 0.8, 1.2)), cd=5, batching=True)
P['golden_boughs'] = spell(trig(combo=True), [dmg(0.4, 0.3, HOLY, look(burst('FFE68A', 16, 'magic_holy', 0.4)), snd('radiance_impact', 0.6))], rng=12.0,
    deliver=shot('golden_bough', 1.3, 1.6, 1.4, 0.8, pierce=999, trail=[fx('magic_holy', 3, 'CIRCLE', 0.01, 0.05, color='FFE68A', motion='FLOAT'), fx('magic_star', 1, 'CIRCLE', 0.01, 0.05, color='FFF6C8', motion='FLOAT')], sound=snd('weapon_thrust_launch', 0.8, 1.2)), cd=2)
P['palisade'] = spell(trig(chance=0.15, batch=True), [dmg(0.45, 0.0, vis=look(burst('E84838', 12, 'magic_star', 0.3), fx('smoke_medium', 8, 'PILLAR', 0.02, 0.1, y=0.1, color='7A5A4A'), models=[pop_up('palisade', 28, -2.0, 2.0, 1.1, 'NONE')]), sound=snd('weapon_spear_stab', 0.9, 0.8)),
    eff('spell_engine:bleed', 3), push(y=0.3)], cd=4, batching=True)
# ---------------------------------------------------------------- glaives
P['mirror_strike'] = spell(trig(), [eff('mirror_strike', 8, me=True, add=3)])
P['mirror_strike_echo'] = silent(spell(trig(caster=is_('stacks', NS + 'mirror_strike|3')), [dmg(0.6, 0.2, vis=look(burst('F0C050', 12, 'magic_star', 0.35), models=[model('mirror_cut', 12, 'GLOW_TRANSLUCENT', 1.4, [('rotate', 0.0, 0.0, 60.0)], [(0, 6, 'EASE_OUT_QUAD', 'rotate', 0.0, 0.0, -150.0), (7, 12, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]),
    sound=snd('weapon_shing_a', 0.7, 1.1)), spend('mirror_strike')], deliver={'delay': 4}))
P['rally'] = spell(trig(combo=True, self_=True, aoe=True), [eff('rally', 6, look(sign('sign_fist', 'FF7058'), rise('FF9A6A', 12)))], rng=6.0, target='AREA', aim=US, release=look(ground('area_effect_714', 'E8483C')), release_sound=snd('minecraft:item.goat_horn.sound.0', 0.3, 1.3), cd=8)
P['blood_flame'] = spell(trig(combo=True), [dmg(0.22, 0.1, FIRE, look(fx('flame', 8, 'PILLAR', 0.05, 0.15, y=0.1), fx('dripping_blood', 8, hi=0.25)), snd('generic_fire_impact_3', 0.6)), fire(3)],
    deliver=cloud(2.2, 0.8, 7, [fx('flame_spark', 2, 'SPHERE', 0.03, 0.1)], 10, 1.0, look(models=[model('cross_slash', 16, 'GLOW_TRANSLUCENT', 1.9, [('translate', 0.0, 1.0, 0.0), ('scale', -0.6, -0.6, -0.6)], [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.6, 0.6, 0.6), (10, 16, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)], positioning={'vertical': 0.0})]),
        snd('weapon_cleave', 0.8, 1.1), place={'apply_yaw': True}), cd=3)
P['stone_heart'] = spell(trig('DAMAGE_TAKEN', caster={'health_percent_below': 0.40}, self_=True, aoe=True), [eff('stone_heart', 5, look(ring('B8A080'), sign('sign_shield', 'D0B890'), fx('smoke_medium', 10, hi=0.1, color='6A5C4E')), snd('minecraft:block.deepslate.place', 1.0, 0.7))], cd=5)
P['night_watch'] = spell(trig(target=is_('night')), [dmg(0.25, 0.1, SOUL, look(burst('4A4A70', 12, 'magic_spell', 0.3), burst('A8B0E0', 5, 'magic_star', 0.3)), snd('generic_soul_release', 0.4, 0.8))])
P['moon_ripple'] = spell(trig(combo=True, aoe=True), [dmg(0.35, 0.3, FROST, look(burst('D8E4FF', 14, 'magic_frost', 0.35)), snd('generic_frost_impact', 0.5, 1.2)), eff('minecraft:slowness', 1.5, amp=1)], rng=4.0, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(fx('snowflake', 30, 'CIRCLE', 0.25, 0.45, y=0.2), models=[model('moon_ring', 14, 'GLOW_TRANSLUCENT', 0.8, [('translate', 0.0, 0.6, 0.0)], [(0, 12, 'EASE_OUT_QUAD', 'scale', 3.2, 0.0, 3.2), (10, 14, 'EASE_IN_QUAD', 'scale', 0.0, -0.95, 0.0)], positioning={'vertical': 0.0})]),
    release_sound=snd('generic_frost_release', 0.7, 1.3), cd=3)
# ---------------------------------------------------------------- scythes, the bow
P['grave_mist'] = spell(kill(), [dmg(0.08, 0.0, SOUL), eff('grave_chill', 2, look(fx('magic_spell', 3, 'PIPE', 0.02, 0.06, color='8AA898', motion='ASCEND')))], deliver=cloud(3.0, 5.0, 10, [fx('smoke_large', 1.6, 'PILLAR', 0.01, 0.03, y=0.1, color='8FA89A'), fx('smoke_medium', 2, 'PILLAR', 0.01, 0.05, y=0.1, color='B8C8BC'), fx('magic_skull', 0.15, 'PILLAR', 0.02, 0.05, y=0.2, color='C8E0D0', motion='FLOAT')], 0, 0.8,
    look(models=[pop_up('tombstone', 96, -1.4, 1.4, 1.0, 'NONE')]), snd('generic_soul_casting', 0.7, 0.7)), cd=6)
P['obsidian_shards'] = spell(trig(chance=0.15, batch=True), [dmg(0.35, 0.2, vis=look(burst('6A5088', 12, 'magic_star', 0.35)), sound=snd('minecraft:block.glass.break', 0.6, 0.8))], rng=8.0,
    deliver=shot('obsidian_shard', 0.9, 1.1, 0.8, 0.8, pierce=2, offsets=[{'yaw': 0.0}, {'yaw': 90.0}, {'yaw': 180.0}, {'yaw': -90.0}], trail=[fx('magic_spell', 1, 'CIRCLE', 0.0, 0.03, color='4A3468', motion='FLOAT')], sound=snd('minecraft:block.glass.break', 0.9, 0.6)), cd=2, batching=True)
P['red_leaves'] = spell(trig('ARROW_IMPACT', chance=0.20, batch=True), [from_attr(dmg(0.35, 0.1, vis=look(burst('E8483C', 14, 'magic_star', 0.3), fx('minecraft:cherry_leaves', 6, hi=0.1)), sound=snd('weapon_dagger_impact', 0.6, 1.3)), RANGED)], 'spell_power:physical_ranged', 32.0,
    deliver=shot('leaf_arrow', 1.1, 1.0, 0.6, 0.6, homing=8.0, angles=[10.0, 20.0, 35.0], offsets=[{'yaw': 30.0, 'pitch': -15.0}, {'yaw': -30.0, 'pitch': -15.0}], to_target=True, trail=[fx('magic_spark', 1, 'CIRCLE', 0.0, 0.03, color='E8483C', motion='FLOAT')], sound=snd('minecraft:entity.arrow.shoot', 0.8, 1.3)), cd=1, batching=True)

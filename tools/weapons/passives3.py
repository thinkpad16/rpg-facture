"""The passives of the third pack: shields answer a block, staves follow the wielder's spells, hammers and gloves their blows.
Everything that flies is built the way RPG Series builds it: a solid model in parts, a trail, light around it, a burst and a sound where it lands."""
from passives import *
import passives as _S
P = {}
R_ = 'spell_power:'
# ---- how things fly
def part(id, scale=1.0, spin=2.0, light='GLOW', **k):
    fx_ = {'model_id': NS + 'spell_projectile/' + id, 'light_emission': light, 'scale': scale}; fx_.update(k)
    return {'rotate_degrees_per_tick': spin, 'fx': fx_}
def missile(parts, trail, light=12, homing=1.0, angles=None, pierce=0, chain=0, width=None, height=0.5, travel=None):
    perks = {k: v for k, v in (('pierce', pierce), ('chain_reaction_size', chain)) if v}
    p = {'homing_angle': homing, 'client_data': {'light_level': light, 'travel_particles': list(trail), 'composite_model': {'models': list(parts)}}}
    if perks: p['perks'] = perks
    if angles: p['homing_angles'] = angles
    if width: p['hitbox'] = {'width': width, 'height': height, 'length': 1.0}
    if travel: p['travel_sound'] = travel; p['travel_sound_interval'] = 12
    return p
def fly(parts, trail, speed=1.0, sound=None, offsets=None, to_target=False, delay=0, **k):
    d = {'launch_properties': {'velocity': speed}, 'projectile': missile(parts, trail, **k)}
    if sound: d['launch_properties']['sound'] = sound
    if to_target: d['direct_towards_target'] = True
    if offsets: d['direction_offsets'] = offsets; d['launch_properties'].update(extra_launch_count=len(offsets) - 1, extra_launch_delay=delay)
    return {'type': 'PROJECTILE', 'projectile': d}
def fall(parts, trail, speed=0.9, height=8.0, radius=2.0, extra=0, delay=4, sound=None, **k):
    d = {'launch_height': height, 'launch_radius': radius, 'launch_properties': {'velocity': speed}, 'projectile': missile(parts, trail, **k)}
    if extra: d['launch_properties'].update(extra_launch_count=extra, extra_launch_delay=delay)
    if sound: d['launch_properties']['sound'] = sound
    return {'type': 'METEOR', 'meteor': d}
FAN2 = [{'yaw': 70.0, 'pitch': -40.0}, {'yaw': -70.0, 'pitch': -40.0}]
FAN3 = [{'pitch': -80.0}, *FAN2]
SEEK = [12.0, 25.0, 40.0, 60.0]
# ---- when
def block(self_=False, aoe=False, caster=None):
    t = {'type': 'SHIELD_BLOCK'}
    if self_: t['target_override'] = 'CASTER'
    if aoe: t['aoe_source_override'] = 'CASTER'
    if caster: t['caster_conditions'] = [caster]
    return t
def struck(crit=None, kind='DAMAGE', **k):  # one of the wielder's own spells has hit
    i = {'impact_type': kind}
    if crit: i['critical'] = True
    return trig('SPELL_IMPACT_SPECIFIC', spell=CAST, impact=i, **k)
def slain(**k): return trig('SPELL_IMPACT_SPECIFIC', spell=CAST, impact={'impact_type': 'DAMAGE'}, target=DEAD, **k)
def cast(**k): return trig('SPELL_CAST', spell=CAST, **k)
# ---- what
def mag(k, school, vis=None, sound=None, knock=0.2, attr=None):  # magic of a staff: never weaker than a spell of a beginner
    i = {'school': school, 'attribute': attr or school, 'action': {'type': 'DAMAGE', 'min_power': 7.0, 'damage': {'spell_power_coefficient': k, 'knockback': knock}}}
    return deco(i, vis, sound)
def soothe(k, vis=None, sound=None, me=False): return heal(k, vis, sound, me, attribute=None)
WATER, WIND, EARTH, BLOOD = (dict(attr=a) for a in (FROST, ARCANE, FIRE, ARCANE))
def up(dur=24, deep=-1.6, scale=1.0, light='GLOW', turn=0.0): return dict(dur=dur, deep=deep, up=-deep, scale=scale, light=light, turn=turn)
def rising(id, **k): d = up(**k); return pop_up(id, d['dur'], d['deep'], d['up'], d['scale'], d['light'], d['turn'])
def swell(id, dur, scale=1.0, light='GLOW_TRANSLUCENT', turn=0.0, y=0.0, vertical=None, grow=0.7):  # opens, may turn, folds
    return model(id, dur, light, scale, [('scale', -grow, -grow, -grow)] + ([('translate', 0.0, y, 0.0)] if y else []),
                 [(0, 6, 'EASE_OUT_QUAD', 'scale', grow, grow, grow), (dur - 6, dur, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)] + ([(0, dur, 'LINEAR', 'rotate', 0.0, turn, 0.0)] if turn else []),
                 **({'positioning': {'vertical': vertical}} if vertical is not None else {}))
def low(m, y, wide=1.0):  # flattens a model that opens around the wielder: it must not hide what the wielder sees
    k = {'x': wide, 'y': y, 'z': wide}
    for t in m['initial'] + m['animations']:
        if t['operation'] == 'scale': t.update({a: round(t[a] * k[a], 4) for a in k})
    m['initial'].append({'operation': 'scale', **{a: round(k[a] - 1, 4) for a in k}}); return m
def summon(kind, color, seconds, acts, sounds, attr, light=True, rooted=False, offset=1.6, spark='magic_spark', tough=2.0, alive=()):
    behave = {'spawn_fx': look(fx(spark, 22, 'PIPE', 0.15, 0.35, y=0.1, color=color, motion='DECELERATE', extent=0.5, width_factor=2.0), fx(spark, 20, 'SPHERE', 0.15, 0.35, color=color, motion='DECELERATE', extent=0.5), ground('area_effect_714', color, False, 1.6)),
              'despawn_fx': look(fx(spark, 24, 'PILLAR', 0.15, 0.35, y=0.1, color=color, motion='ASCEND', extent=0.5)),
              'existence_particles': [{'particles': list(alive), 'interval_ticks': 5}] if alive else [],
              'targeting': {'automatic_targeting': 'HOSTILE', **({'detection_range': {'mode': 'MAXIMUM_ACTION_RANGE'}} if rooted else {})},
              'lifespan': {'spawn_ticks': 20, 'active_seconds': seconds, 'despawn_ticks': 20}, 'sounds': sounds, 'actions': acts}
    behave['movement'] = {'can_move': False, 'affected_by_gravity': False, 'is_pushable': False, 'collision': 'NONE'} if rooted else {'follow': {'teleport_after_distance': 24.0}}
    if not behave['existence_particles']: del behave['existence_particles']
    scale = lambda id, base, k: {'attribute_id': 'minecraft:generic.' + id, 'modifiers': [{'attribute_id': attr, 'operation': 'ADD_VALUE', 'base': base, 'coefficient': k}]}
    entries = [scale('max_health', 0.0, tough), scale('armor', 10.0, 0.1), scale('attack_damage', 0.0, 0.5), scale('attack_knockback', 0.0, 0.1), scale('knockback_resistance', 5.0, 0.05)]
    if attr != ATTACK: entries.append({'attribute_id': attr, 'modifiers': [{'attribute_id': attr, 'operation': 'ADD_VALUE', 'base': 1.5, 'coefficient': 0.35}]})
    places = [{'location_offset_by_look': offset, 'location_yaw_offset': y, 'apply_yaw': True, **({'delay_ticks': 5 * i} if i else {})} for i, y in enumerate((40.0, -40.0, 90.0, 180.0))]
    return {'action': {'type': 'SUMMON', 'apply_to_caster': True, 'summon': {'entity_type_id': NS + kind, 'behaviour': behave, 'attribute_scaling': {'entries': entries}, 'placements': places, 'spawn_count': 1}}}
def bite_(speed=1.2, move=1.1, ticks=16, swing=None, hit=None, **k): return {'type': 'MELEE_ATTACK', 'melee_attack': {'max_range': 0.0, 'speed': speed, 'movement_speed': move, 'duration': ticks, 'swing_sound': swing, 'impact_sound': hit, **k}}
def says(**k): return {n: snd(v, 0.75) if isinstance(v, str) else snd(*v) for n, v in k.items()}
def active(school, rng, deliver, impacts, area_impact=None, cd=1.0):  # a spell of a summoned creature
    s = {'school': school, 'range': rng, 'tier': 1, 'type': 'ACTIVE', 'active': {}, 'target': {'type': 'AIM', 'aim': {}}, 'deliver': deliver, 'impacts': impacts, 'cost': {'cooldown': {'duration': cd}}}
    if area_impact: s['area_impact'] = area_impact
    return silent(s)

# ================================================================ shields: families
P['splinters'] = spell(block(), [dmg(0.25, 0.2, vis=look(burst('D8B078', 10, 'magic_star', 0.3), fx('minecraft:crit', 14, hi=0.45), models=[swell('splinters', 12, 1.1, 'NONE')]), sound=snd('minecraft:entity.zombie.attack_wooden_door', 0.35, 1.5))], cd=2)
P['steady_step'] = spell(block(True), [eff('steady_step', 3, look(sign('sign_speed', 'E8C89A'), ring('E8C89A'), rise('E8C89A', 8)), snd('speed_boost', 0.5, 1.1))], cd=6)
P['crest_honor'] = spell(block(True, True), [eff('crest_honor', 5, look(sign('sign_shield', 'FFE08A'), ring('FFE08A'), rise('FFE08A', 10, 'magic_stripe')))], HOLY, 6.0, 'AREA', US,
    release=look(ground('area_effect_714', 'FFD25A')), release_sound=snd('generic_healing_release', 0.6, 1.2), cap=5, cd=10)
P['riposte'] = spell(block(), [dmg(0.45, 0.4, vis=look(burst('CFE4FF', 16, 'magic_star', 0.4), fx('minecraft:sweep_attack', 1, 'NONE', 0, 0), models=[swell('riposte_cut', 10, 1.2)]), sound=snd('weapon_shing_a', 0.6, 1.2))],
    deliver={'type': 'STASH_EFFECT', 'stash_effect': {'id': NS + 'riposte', 'duration': 5.0, 'consume': 1, 'triggers': [trig()]}}, release=look(sign('sign_crit', 'CFE4FF')), release_sound=snd('weapon_shing_a', 0.35, 1.5), cd=2)
P['gilded_flash'] = spell(block(), [dmg(0.2, 0.3, HOLY, look(burst('FFE68A', 12, 'magic_holy', 0.4))), eff('minecraft:slowness', 2, amp=1)], area_impact=area(3.0,
    look(ground('area_effect_658', 'FFD24A', False, 3.0), burst('FFF0B0', 34, 'magic_holy', 0.55), fx('magic_star', 14, 'SPHERE', 0.2, 0.5, color='FFFFFF', motion='DECELERATE')), snd('radiance_impact', 0.7, 1.2)), cd=6)
P['coiled_venom'] = spell(block(), [eff('minecraft:poison', 4, look(burst('7CE06A', 16, 'magic_spell', 0.3), fx('smoke_medium', 8, hi=0.1, color='6AB84A'), models=[model('venom_coil', 20, 'GLOW_TRANSLUCENT', 1.1, [('scale', -0.5, -0.8, -0.5)],
    [(0, 6, 'EASE_OUT_QUAD', 'scale', 0.5, 0.8, 0.5), (0, 20, 'LINEAR', 'rotate', 0.0, 160.0, 0.0), (15, 20, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)], positioning={'vertical': 0.0})]), snd('generic_poison_impact', 0.7, 1.1))], cd=3)
# ================================================================ shields: named
P['iron_briar'] = spell(block(True, True), [dmg(0.4, 0.3, vis=look(burst('C8D0DC', 10, 'magic_star', 0.3), fx('dripping_blood', 8, hi=0.2)), sound=snd('weapon_dagger_impact', 0.7, 0.8)), eff('spell_engine:bleed', 3)],
    rng=3.0, target='AREA', aim={'vertical_range_multiplier': 0.8}, release=look(ground('area_effect_293', '8A94A4', False, 2.8), fx('smoke_medium', 12, 'CIRCLE', 0.1, 0.2, y=0.1, color='8A8478'), models=[low(rising('iron_briar', dur=26, deep=-1.8, scale=1.5, light='NONE', turn=20.0), 0.6, 1.35)]), release_sound=snd('minecraft:block.iron_door.open', 0.6, 0.7), cd=5)
P['moon_blades'] = spell(block(), [dmg(0.3, 0.2, ARCANE, look(burst('A8C8FF', 22, 'magic_arcane', 0.6), fx('magic_star', 6, hi=0.3, color='FFFFFF')), snd('generic_arcane_release', 0.5, 1.5))], rng=16.0,
    deliver=fly([part('moon_blade', 0.9, 0.0)], [fx('magic_spell', 2, 'CIRCLE', 0.02, 0.06, color='8CB4FF', motion='ASCEND'), fx('magic_star', 0.5, 'CIRCLE', 0.0, 0.03, color='E8F2FF', motion='FLOAT')], 0.75, snd('weapon_dagger_throw', 0.7, 1.4), FAN3, True, 2, homing=4.0, angles=SEEK), cd=4)
P['horn_charge'] = spell(block(), [dmg(0.5, 0.0, vis=look(burst('E8C890', 18, 'magic_star', 0.4), fx('minecraft:crit', 14, hi=0.5), fx('smoke_large', 6, 'CIRCLE', 0.1, 0.2, y=0.1, color='A08A6A'), models=[rising('horn_toss', dur=18, deep=-1.5, scale=1.1, light='GLOW')]), sound=snd('weapon_mace_smash_impact', 0.8, 0.8)), push(y=0.55, z=0.6)], cd=5)
P['duel_answer'] = spell(block(), [dmg(0.35, 0.0, vis=look(burst('FFE08A', 14, 'magic_star', 0.4), models=[swell('riposte_cut', 10, 1.4)]), sound=snd('weapon_shing_a', 0.7, 1.0)), eff('duel_answer', 4, look(sign('sign_fist', 'FFE08A')), me=True)], cd=4)
P['soul_sun'] = spell(block(self_=True), [eff('soul_sun', 12, look(fx('magic_spell', 8, 'PIPE', 0.03, 0.1, color='A088E8', motion='ASCEND')), snd('generic_soul_casting', 0.35, 1.2), add=4)], SOUL)
P['soul_sun_burst'] = silent(spell(block(self_=True, caster=is_('stacks', NS + 'soul_sun|4')), [dmg(0.8, 0.8, SOUL, look(burst('A088E8', 16, 'magic_spell', 0.5), fx('magic_skull', 2, 'SPHERE', 0.1, 0.2, color='D8CCFF', motion='FLOAT')), allow_on_center_target=False), spend('soul_sun')], SOUL,
    area_impact=area(4.5, look(ground('area_effect_293', '6A50C0', False, 4.5), burst('C8B8FF', 40, 'magic_spell', 0.7), fx('minecraft:soul_fire_flame', 26, 'CIRCLE', 0.15, 0.35, y=0.2), models=[swell('soul_sun', 26, 1.5, turn=90.0, y=2.6)]), snd('generic_soul_release', 1.0, 0.7))))
GROWL = says(spawn=('minecraft:entity.ravager.roar', 0.5, 1.4), despawn='generic_dispel_1', hurt='minecraft:entity.wolf.hurt', death='minecraft:entity.wolf.death', ambient=('minecraft:entity.wolf.growl', 0.5, 0.7), step='minecraft:entity.wolf.step')
P['lion_roar'] = spell(block(), [summon('spirit_lion', 'FFD060', 14, [bite_(1.6, 1.3, 14, snd('minecraft:entity.wolf.growl', 0.5, 0.7), snd('minecraft:entity.player.attack.strong', 0.75))], GROWL, ATTACK, tough=4.0, alive=[fx('magic_spark', 1.0, 'SPHERE', 0.02, 0.06, color='FFE08A', motion='FLOAT', extent=0.4)])], cd=40)
P['turtle_shell'] = spell(block(self_=True), [eff('turtle_shell', 6, look(ring('7CC87A'), sign('sign_shield', 'A8E89A')), snd('minecraft:entity.turtle.shamble', 0.8, 0.8), add=5)], cd=1)
P['frost_answer'] = spell(block(), [dmg(0.35, 0.1, FROST, look(burst('CCFFFF', 26, 'magic_frost', 0.5), fx('frost_shard', 14, hi=0.35), fx('snowflake', 14, hi=0.2), models=[rising('ice_peak', dur=26, deep=-1.6, scale=1.0)]), snd('generic_frost_impact', 0.8)), eff('minecraft:slowness', 3, amp=2)],
    area_impact=area(2.5, look(ground('area_effect_474', 'CCFFFF', False, 2.4))), cd=4)
P['lion_charge'] = spell(block(), [dmg(0.55, 0.7, FIRE, look(fx('flame_medium_b', 14, 'CIRCLE', 0.1, 0.2), fx('minecraft:lava', 8, 'CIRCLE', 0.5, 2.0), burst('FF9A4A', 12, 'magic_spell', 0.4)), snd('generic_fire_impact_2', 0.8)), fire(3)], rng=12.0,
    deliver=fly([part('lion_head', 1.5, 0.0), part('lion_mane', 1.5, 6.0)], [fx('flame_spark', 4, 'CIRCLE', 0.02, 0.1), fx('flame_medium_b', 3, 'CIRCLE', 0.02, 0.1), fx('smoke_medium', 2, 'CIRCLE', 0.02, 0.08, color='5A3A30')], 0.8, snd('minecraft:entity.ravager.roar', 0.5, 1.5), light=14, homing=2.0, pierce=999, width=1.6, height=1.2), cd=6)
P['night_maw'] = spell(block(), [dmg(0.12, 0.0, SOUL), push(y=0.1, z=-0.45)], deliver=cloud(3.5, 2.5, 8, [fx('magic_spell', 5, 'SPHERE', 0.12, 0.2, color='7A50D8', motion='DECELERATE', pre_travel=7.0, invert=True), fx('smoke_medium', 2, 'CIRCLE', 0.02, 0.05, y=0.1, color='1C1430')], 0, 0.8,
    look(ground('area_effect_293', '4A2A90', False, 3.2), models=[swell('night_maw', 52, 1.5, 'GLOW_TRANSLUCENT', 260.0, vertical=0.0)]), snd('generic_soul_casting', 0.9, 0.6), despawn=look(burst('8A60F0', 30, 'magic_spell', 0.5)), despawn_sound=snd('generic_soul_release', 0.6, 0.7)), cd=8)
P['mirror_light'] = spell(block(), [dmg(0.45, 0.2, HOLY, look(burst('FFFFFF', 18, 'magic_holy', 0.5), fx('magic_star', 8, hi=0.35, color='D8F0FF')), snd('minecraft:block.glass.break', 0.5, 1.5))], rng=24.0,
    deliver=fly([part('mirror_shard', 1.0, 14.0)], [fx('magic_stripe', 1, 'PIPE', 0.0, 0.05, color='E8F8FF', motion='FLOAT'), fx('magic_star', 1, 'CIRCLE', 0.0, 0.04, color='FFFFFF', motion='FLOAT')], 1.3, snd('minecraft:block.amethyst_cluster.hit', 1.0, 1.5), to_target=True, light=14, homing=3.0), cd=2)
P['ember_crust'] = spell(block(), [summon('ember_golem', 'FF7A2A', 15, [bite_(1.0, 1.0, 22, snd('weapon_hammer_swing', 0.7, 0.8), snd('weapon_mace_smash_impact', 0.7, 0.8), windup=0.55, radius=1.5)], says(spawn=('minecraft:entity.blaze.shoot', 0.6, 0.6), despawn=('minecraft:block.fire.extinguish', 0.6, 0.8), hurt='minecraft:entity.magma_cube.hurt', death='minecraft:entity.magma_cube.death', ambient=('minecraft:block.fire.ambient', 1.0, 0.7), step=('minecraft:entity.iron_golem.step', 0.6, 1.2)), ATTACK,
    spark='flame_spark', tough=6.0, alive=[fx('flame_medium_a', 1, 'SPHERE', 0.01, 0.05, y=0.3, extent=0.4), fx('flame_spark', 1, 'SPHERE', 0.02, 0.08, y=0.3, extent=0.4)])], cd=45)
P['spiral_wind'] = spell(block(True, True), [dmg(0.2, 0.0, vis=look(fx('minecraft:small_gust', 2, hi=0.1), burst('F4E8C8', 10))), push(y=0.35, z=0.9)],
    rng=4.0, target='AREA', aim={'vertical_range_multiplier': 0.8}, release=look(fx('smoke_large', 12, 'CIRCLE', 0.2, 0.35, y=0.1, color='F4E8C8'), fx('smoke_medium', 24, 'CIRCLE', 0.25, 0.45, y=0.1, color='F4E8C8'), models=[low(swell('spiral_horn', 20, 1.6, turn=420.0, vertical=0.0), 0.45, 1.3)]), release_sound=snd('generic_wind_gust', 0.9, 0.9), cd=6)
P['sun_blessing'] = spell(block(True, True), [heal(0.3, look(rise('FFD25A', 14, 'magic_heal'), rise('FFF0B0', 10, 'magic_stripe'), ring('FFD25A')), snd('generic_healing_impact_2', 0.6))], HOLY, 6.0, 'AREA', US,
    release=look(ground('area_effect_714', 'FFC23A'), models=[swell('sun_crest', 30, 1.3, turn=70.0, y=2.6)]), release_sound=snd('generic_healing_release', 0.7), cap=5, cd=8)
P['stone_breath'] = spell(block(), [dmg(0.25, 0.0, vis=look(fx('smoke_medium', 10, hi=0.1, color='A8B8A0')), sound=snd('minecraft:block.stone.break', 0.8, 0.7)), eff('stone_breath', 3)], rng=5.0, target='AREA', aim={'angle_degrees': 80.0, 'vertical_range_multiplier': 0.6},
    release=look(fx('smoke_large', 26, 'CONE', 0.35, 0.75, angle=40.0, alignment='LOOK', color='A8B8A0'), fx('magic_spell', 26, 'CONE', 0.4, 0.8, angle=40.0, alignment='LOOK', color='B8F0A8', motion='DECELERATE')), release_sound=snd('minecraft:entity.ender_dragon.growl', 0.25, 1.4), cd=8)
# ================================================================ staves: fire, frost
P['brimstone'] = spell(struck(crit=True), [mag(0.45, FIRE, look(fx('minecraft:lava', 6, 'CIRCLE', 0.5, 2.0), fx('flame_medium_b', 12, 'CIRCLE', 0.1, 0.2), fx('smoke_medium', 10, hi=0.1, color='4A2A28')), snd('generic_fire_impact_3', 0.8)), fire(3)], FIRE, 20.0,
    deliver=fly([part('brimstone_core', 0.8, 4.0), part('brimstone_crust', 0.8, -5.0)], [fx('flame_spark', 4, 'CIRCLE', 0.0, 0.1), fx('flame_medium_b', 3, 'CIRCLE', 0.0, 0.1), fx('smoke_medium', 2, 'CIRCLE', 0.0, 0.1, color='4A2A28')], 0.7, snd('generic_fire_release', 0.8), [{'pitch': -80.0}], True, homing=4.0, angles=SEEK),
    area_impact=area(2.5, look(fx('fire_explosion', 1, 'NONE', 0, 0))), cd=2)
P['magma_melt'] = spell(struck(), [mag(0.5, FIRE, look(fx('minecraft:lava', 8, 'CIRCLE', 0.5, 3.0)), snd('generic_fire_impact_1', 0.9, 0.8)), fire(3)], FIRE, 32.0,
    deliver=fall([part('magma_rock', 1.1, 6.0), part('magma_glow', 1.1, 6.0)], [fx('flame', 3, 'CIRCLE', 0.0, 0.1), fx('smoke_medium', 4, 'CIRCLE', 0.05, 0.2, color='3A2C2A'), fx('minecraft:campfire_cosy_smoke', 2, 'CIRCLE', 0.0, 0.05)], 0.8, 8.0, 3.0),
    area_impact=area(3.0, look(ground('area_effect_473', 'FF3300', False, 2.4), fx('minecraft:lava', 24, 'CIRCLE', 1.0, 4.0), fx('flame', 36, hi=0.35), fx('smoke_medium', 24, hi=0.25, color='3A2C2A'), models=[flat('lava_splash', 40, 1.8, out=10)])), cd=5, batching=True)
P['snow_crystals'] = spell(struck(), [eff('snow_crystals', 8, look(burst('CCFFFF', 6, 'magic_frost', 0.25), fx('snowflake', 6, hi=0.12)), add=4)], FROST)
P['snow_crystals_freeze'] = silent(spell(struck(target=is_('stacks', NS + 'snow_crystals|4')), [eff('deep_freeze', 2.5, look(burst('CCFFFF', 40, 'magic_frost', 0.6), fx('frost_shard', 20, hi=0.4), ground('area_effect_474', 'CCFFFF', False, 1.8)), snd('generic_frost_impact', 1.0, 0.8)), spend('snow_crystals', False, False)], FROST))
P['ice_comet'] = spell(struck(crit=True), [mag(0.5, FROST, look(burst('CCFFFF', 24, 'magic_frost', 0.6), fx('frost_shard', 14, hi=0.4)), snd('generic_frost_impact', 0.9)), eff('minecraft:slowness', 3, amp=1)], FROST, 32.0,
    deliver=fall([part('comet_core', 1.0, 5.0), part('comet_tail', 1.0, -3.0, 'GLOW_TRANSLUCENT')], [fx('snowflake', 5, 'CIRCLE', 0.0, 0.1), fx('magic_frost', 3, 'CIRCLE', 0.1, 0.2, color='CCFFFF', motion='BURST'), fx('magic_star', 1, 'CIRCLE', 0.0, 0.05, color='FFFFFF', motion='FLOAT')], 1.1, 9.0, 4.0, sound=snd('generic_frost_release', 0.7, 0.8)),
    area_impact=area(3.0, look(ground('area_effect_474', 'CCFFFF', False, 2.6), burst('E8FFFF', 40, 'magic_frost', 0.7), fx('snowflake', 40, hi=0.35))), cd=4)
P['aurora'] = spell(cast(self_=True, aoe=True), [eff('aurora', 6, look(rise('7CF0C8', 10, 'magic_stripe'), rise('B088FF', 8, 'magic_stripe'), sign('sign_cast', '9CF4E0')))], FROST, 8.0, 'AREA', US,
    release=look(ground('area_effect_714', '7CF0C8'), models=[low(swell('aurora_veil', 44, 1.8, turn=60.0, vertical=0.0), 0.4, 1.3)]), release_sound=snd('minecraft:block.amethyst_block.resonate', 1.0, 1.2), cap=5, cd=15)
# ================================================================ staves: arcane
P['amethyst_sigil'] = spell(struck(), [mag(0.55, ARCANE, look(burst('E070FF', 22, 'magic_arcane', 0.6)), snd('minecraft:block.amethyst_cluster.break', 1.0, 0.8))], ARCANE,
    deliver=cloud(2.5, 1.1, 19, [fx('magic_spell', 3, 'PILLAR', 0.03, 0.12, y=0.1, color='D060FF', motion='ASCEND')], 10, 0.9, look(models=[flat('amethyst_sigil', 24, 1.7, turn=80.0)]), snd('generic_arcane_casting', 0.6, 1.3),
        despawn=look(burst('F0A8FF', 36, 'magic_arcane', 0.7), ground('area_effect_658', 'C050F0', False, 2.5), models=[rising('amethyst_cluster', dur=20, deep=-1.6, scale=1.3)]), despawn_sound=snd('generic_arcane_release', 0.8, 1.2)), cd=5, batching=True)
P['ether_runes'] = spell(cast(self_=True), [eff('ether_runes', 20, look(fx('magic_spell', 8, 'PIPE', 0.03, 0.1, color='E08CFF', motion='ASCEND')), snd('bind_spell', 0.3, 1.5), add=3)], ARCANE)
P['ether_runes_release'] = silent(spell(struck(caster=is_('stacks', NS + 'ether_runes|3')), [mag(0.28, ARCANE, look(burst('FF66FF', 22, 'magic_arcane', 0.6)), snd('generic_arcane_release', 0.4, 1.5)), spend('ether_runes')], ARCANE, 20.0,
    deliver=fly([part('ether_rune', 0.8, 0.0), part('ether_ring', 0.8, 9.0)], [fx('magic_spell', 2, 'CIRCLE', 0.04, 0.1, color='FF8CFF', motion='ASCEND')], 0.7, snd('minecraft:block.enchantment_table.use', 0.7, 1.4), FAN3, True, 2, homing=4.0, angles=SEEK), cd=1))
P['star_weaving'] = spell(struck(), [mag(0.22, ARCANE, look(burst('FFB8FF', 18, 'magic_star', 0.5), burst('A070FF', 12, 'magic_arcane', 0.5)), snd('minecraft:block.amethyst_block.chime', 1.0, 1.3))], ARCANE, 32.0,
    deliver=fall([part('woven_star', 0.9, 8.0), part('star_halo', 0.9, -5.0, 'GLOW_TRANSLUCENT')], [fx('magic_star', 2, 'CIRCLE', 0.0, 0.05, color='FFE8FF', motion='FLOAT'), fx('magic_spell', 3, 'CIRCLE', 0.0, 0.1, color='B080FF', motion='ASCEND')], 1.2, 8.0, 3.0, 2, 4),
    area_impact=area(1.8, look(ground('area_effect_293', 'B080FF', False, 1.6))), cd=4, batching=True)
P['end_mark'] = spell(struck(), [eff('end_mark', 5, look(burst('D84AF0', 20, 'magic_arcane', 0.4), fx('minecraft:portal', 24, hi=0.5), models=[swell('end_eclipse', 20, 1.2, turn=120.0)]), snd('minecraft:entity.enderman.teleport', 0.4, 0.7))], ARCANE, cd=6, batching=True)
P['void_obelisk'] = spell(slain(), [mag(0.14, ARCANE, look(burst('B050FF', 6, 'magic_arcane', 0.4)))], ARCANE, deliver=cloud(4.0, 5.0, 10, [fx('magic_spell', 3, 'CIRCLE', 0.02, 0.08, y=0.1, color='9A4AF0', motion='ASCEND'), fx('magic_spark', 2, 'SPHERE', 0.08, 0.12, color='C880FF', motion='DECELERATE', pre_travel=6.0, invert=True)], 10, 0.6,
    look(ground('area_effect_293', '7A30D0', False, 3.6), models=[rising('void_obelisk', dur=104, deep=-2.4, scale=1.3)]), snd('generic_arcane_casting_2', 0.8, 0.7), despawn=look(burst('B050FF', 30, 'magic_arcane', 0.5)), despawn_sound=snd('generic_dispel_1', 0.6, 0.8)), cd=10)
# ================================================================ staves: light
P['halo'] = spell(struck(kind='HEAL'), [eff('halo', 5, look(ring('FFE8A0'), sign('sign_shield', 'FFE8A0'), rise('FFE8A0', 8, 'magic_holy')), snd('generic_healing_impact_4', 0.5, 1.2))], HOLY, cd=2, batching=True)
P['dawn_incense'] = spell(struck(kind='HEAL'), [soothe(0.12, look(rise('FFD890', 5, 'magic_heal')))], HOLY, deliver=cloud(3.0, 5.0, 20, [fx('smoke_medium', 1.4, 'PILLAR', 0.01, 0.05, y=0.1, color='FFE8C0'), fx('magic_holy', 1.2, 'PILLAR', 0.02, 0.08, y=0.1, color='FFD070', motion='FLOAT')], 10, 0.6,
    look(ground('area_effect_658', 'FFC860', False, 3.0), models=[model('dawn_censer', 100, 'GLOW', 1.0, [('translate', 0.0, 2.7, 0.0), ('scale', -0.9, -0.9, -0.9)], [(0, 8, 'EASE_OUT_QUAD', 'scale', 0.9, 0.9, 0.9), (0, 100, 'LINEAR', 'rotate', 0.0, 300.0, 0.0), (92, 100, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)], positioning={'vertical': 0.0})]), snd('generic_healing_release', 0.6, 0.9)), cd=8, batching=True)
P['life_ankh'] = spell(struck(kind='HEAL', target={'health_percent_below': 0.5}), [soothe(0.5, look(rise('FFE070', 16, 'magic_heal'), burst('FFF4C0', 18, 'magic_holy', 0.4), models=[swell('life_ankh', 26, 1.1, turn=180.0, y=1.5)]), snd('generic_healing_impact_1', 0.8))], HOLY, cd=8, batching=True)
P['valkyrie_call'] = spell(struck(kind='HEAL'), [summon('valkyrie_spirit', 'BFE4FF', 14, [{'type': 'SPELL_CAST', 'spell_cast': {'spell_id': NS + 'valkyrie_light'}}], says(spawn=('generic_healing_release', 0.8, 1.3), despawn='generic_dispel_1', hurt=('minecraft:block.amethyst_block.hit', 0.8), death='generic_dispel_1', ambient=('minecraft:block.amethyst_block.chime', 0.5, 1.2)), HOLY, spark='magic_holy',
    alive=[fx('magic_holy', 0.8, 'SPHERE', 0.01, 0.05, color='E8F8FF', motion='FLOAT', extent=0.4)])], HOLY, cd=45, batching=True)
P['valkyrie_light'] = active(HOLY, 16.0, fly([part('valkyrie_spear', 0.9, 8.0)], [fx('magic_holy', 2, 'CIRCLE', 0.0, 0.05, color='E8F8FF', motion='FLOAT'), fx('magic_spark', 2, 'LINE', 0.08, 0.12, color='9CD4FF', motion='FLOAT')], 1.1, snd('radiance_impact', 0.4, 1.5), light=12, homing=3.0),
    [mag(0.6, HOLY, look(burst('E8F8FF', 18, 'magic_holy', 0.5)), snd('radiance_impact', 0.5, 1.2))], cd=1.5)
# ================================================================ staves: water
P['abyss_tide'] = spell(struck(), [mag(0.4, FROST, look(fx('minecraft:splash', 30, 'PILLAR', 0.2, 0.6, y=0.1), burst('40D8C0', 16, 'magic_spell', 0.4), models=[rising('sea_geyser', dur=24, deep=-2.0, scale=1.2, light='GLOW_TRANSLUCENT', turn=30.0)]), snd('minecraft:entity.player.splash.high_speed', 0.7, 0.9), 0.0), push(y=0.45)], FROST, release=None, cd=4, batching=True)
P['conch_call'] = spell(struck(), [summon('tide_serpent', '4AD8D0', 14, [{'type': 'SPELL_CAST', 'spell_cast': {'spell_id': NS + 'tide_spit'}}], says(spawn=('minecraft:entity.elder_guardian.ambient', 0.6, 1.2), despawn=('minecraft:entity.player.splash.high_speed', 0.7, 0.8), hurt='minecraft:entity.guardian.hurt', death='minecraft:entity.guardian.death', ambient=('minecraft:block.bubble_column.whirlpool_ambient', 0.8, 0.8)), FROST, rooted=True, offset=2.2,
    alive=[fx('minecraft:splash', 3, 'CIRCLE', 0.05, 0.15, y=0.05, extent=0.6), fx('magic_spark', 0.8, 'CIRCLE', 0.02, 0.06, y=0.1, color='8CF0E8', motion='FLOAT', extent=0.6)])], FROST, cd=45, batching=True)
P['tide_spit'] = active(FROST, 16.0, fly([part('water_core', 0.8, 6.0), part('water_shell', 0.8, -4.0, 'GLOW_TRANSLUCENT')], [fx('minecraft:splash', 3, 'CIRCLE', 0.0, 0.08), fx('magic_spark', 2, 'CIRCLE', 0.02, 0.08, color='7CE8E0', motion='FLOAT'), fx('minecraft:bubble_pop', 1, 'CIRCLE', 0.0, 0.05)], 0.9, snd('minecraft:entity.llama.spit', 0.7, 0.7), light=8, homing=2.0),
    [mag(0.7, FROST, look(fx('minecraft:splash', 26, hi=0.4), burst('7CE8E0', 16)), snd('minecraft:entity.generic.splash', 0.5, 1.2))], cd=1.5)
P['prismarine_wave'] = spell(cast(), [mag(0.4, FROST, look(fx('minecraft:splash', 26, hi=0.4), burst('6CE0C8', 16, 'magic_spell', 0.4)), snd('minecraft:entity.generic.splash', 0.6, 0.9), 0.0), push(y=0.2, z=0.5)], FROST, 14.0, 'CASTER',
    deliver=fly([part('sea_wave', 2.2, 0.0, 'GLOW_TRANSLUCENT', initial=[dict(operation='scale', x=-0.6, y=-0.6, z=-0.6)], animations=[dict(start=0, end=10, easing='EASE_OUT_CUBIC', operation='scale', x=0.6, y=0.6, z=0.6)])], [fx('minecraft:splash', 8, 'CIRCLE', 0.05, 0.2), fx('minecraft:bubble_pop', 2, 'CIRCLE', 0.02, 0.1), fx('magic_spark', 3, 'CIRCLE', 0.05, 0.12, color='6CE0C8', motion='FLOAT')], 0.6, snd('minecraft:item.trident.riptide_1', 0.5, 1.0), light=8, homing=0.0, pierce=999, width=2.8, height=1.0), cd=5)
P['pearl_bubble'] = spell(struck(crit=True, self_=True), [eff('pearl_bubble', 8, look(ring('8CD0FF'), fx('minecraft:bubble_pop', 16, hi=0.1), sign('sign_shield', 'A8E0FF')), snd('minecraft:block.bubble_column.upwards_inside', 0.7, 1.3), amp=1)], FROST, cd=12)
# ================================================================ staves: wind, storm
P['cyclone'] = spell(struck(), [mag(0.12, ARCANE, look(burst('C8F0F0', 5), fx('minecraft:small_gust', 1, hi=0.05)), None, 0.0), push(y=0.12, z=-0.35)], ARCANE, deliver=cloud(3.0, 3.0, 8, [fx('smoke_medium', 3, 'CIRCLE', 0.1, 0.2, y=0.1, color='C8E0E0'), fx('magic_stripe', 2, 'PIPE', 0.1, 0.2, y=0.1, color='D8FFFF', motion='FLOAT')], 4, 0.9,
    look(ground('area_effect_293', '7CB0B8', False, 2.8), models=[swell('cyclone', 60, 1.5, turn=1500.0, vertical=0.0)]), snd('whirlwind', 0.7, 1.1), despawn=look(fx('smoke_medium', 16, 'CIRCLE', 0.2, 0.35, y=0.2, color='DCF0F0'))), cd=8, batching=True)
P['tailwind'] = spell(cast(self_=True), [eff('tailwind', 4, look(sign('sign_speed', 'A8F0FF'), ring('A8F0FF'), fx('minecraft:small_gust', 4, hi=0.1)), snd('generic_wind_gust', 0.5, 1.3))], ARCANE, cd=6)
P['feather_dance'] = spell(struck(crit=True), [mag(0.18, ARCANE, look(burst('E8FFF0', 14, 'magic_star', 0.35), fx('minecraft:small_gust', 1, hi=0.05)), snd('weapon_dagger_impact', 0.4, 1.7))], ARCANE, 20.0,
    deliver=fly([part('zephyr_feather', 0.9, 10.0)], [fx('magic_stripe', 1, 'PIPE', 0.0, 0.05, color='D8FFE8', motion='FLOAT'), fx('magic_spark', 1, 'CIRCLE', 0.0, 0.05, color='F0FFF8', motion='FLOAT')], 0.9, snd('minecraft:entity.ender_dragon.flap', 0.3, 1.8), FAN3, True, 2, light=8, homing=4.0, angles=SEEK), cd=1)
P['thundercloud'] = spell(struck(), [mag(0.45, LIGHT, look(fx('lightning_arc_a', 5, 'PILLAR', 0.01, 0.05, y=0.1, color='FFF0A0', scale=1.0), burst('FFF4B0', 14, 'magic_spark', 0.4)), snd('generic_lightning_release', 0.8), 0.1, ARCANE)], LIGHT,
    deliver=cloud(2.6, 1.3, 23, [fx('smoke_large', 1.2, 'CIRCLE', 0.0, 0.03, y=1.6, color='4A4858')], 6, 1.2, look(models=[model('thundercloud', 28, 'GLOW', 1.5, [('translate', 0.0, 2.8, 0.0), ('scale', -0.8, -0.8, -0.8)], [(0, 8, 'EASE_OUT_QUAD', 'scale', 0.8, 0.8, 0.8), (22, 28, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)], positioning={'vertical': 0.0})]), snd('generic_lightning_casting', 0.6, 0.8),
        despawn=look(ground('area_effect_293', 'FFE880', False, 2.5), models=[model('sky_bolt', 8, 'GLOW', 1.6, [], [(4, 8, 'EASE_IN_QUAD', 'scale', -0.9, 0.0, -0.9)], positioning={'vertical': 0.0})]), despawn_sound=snd('minecraft:entity.lightning_bolt.impact', 0.5, 1.4)), cd=4, batching=True)
# ================================================================ staves: earth
P['emerald_geode'] = spell(struck(), [mag(0.3, FIRE, look(burst('6CF090', 18, 'magic_spell', 0.45), fx('magic_star', 6, hi=0.3, color='D8FFE0')), snd('minecraft:block.amethyst_cluster.break', 0.8, 0.9))], EARTH['attr'], 8.0, release=look(models=[rising('emerald_geode', dur=22, deep=-1.2, scale=1.1)]), release_sound=snd('minecraft:block.deepslate.break', 0.9, 0.8),
    deliver=fly([part('emerald_shard', 0.9, 12.0)], [fx('magic_spell', 2, 'CIRCLE', 0.0, 0.05, color='5CE080', motion='FLOAT'), fx('magic_star', 0.6, 'CIRCLE', 0.0, 0.03, color='E8FFE8', motion='FLOAT')], 0.9, snd('minecraft:block.amethyst_cluster.hit', 0.9, 0.9), [{'yaw': float(y)} for y in range(30, 390, 60)], homing=0.0, pierce=2, width=0.8), cd=4, batching=True)
P['amber_trap'] = spell(struck(), [eff('amber_trap', 2.5, look(burst('FFB040', 24, 'magic_spell', 0.3), fx('minecraft:falling_honey', 8, hi=0.05)), snd('minecraft:block.honey_block.place', 1.0, 0.7))], FIRE, cd=10, batching=True)
P['root_guardian'] = spell(slain(), [summon('root_guardian', '9CD060', 15, [bite_(1.0, 1.0, 20, snd('weapon_hammer_swing', 0.6, 0.9), snd('minecraft:block.wood.break', 1.0, 0.7), windup=0.5, radius=1.2)], says(spawn=('minecraft:block.roots.break', 1.0, 0.6), despawn=('minecraft:block.wood.break', 0.8, 0.6), hurt='minecraft:block.wood.hit', death=('minecraft:block.wood.break', 1.0, 0.5), ambient=('minecraft:block.azalea_leaves.step', 0.8, 0.6), step=('minecraft:block.wood.step', 0.8, 0.7)), FIRE,
    spark='magic_spell', tough=3.0, alive=[fx('minecraft:spore_blossom_air', 0.6, 'SPHERE', 0.0, 0.03, extent=0.5)])], FIRE, cd=40)
# ================================================================ staves: blood, souls
P['blood_moon'] = spell(struck(crit=True), [mag(0.25, SOUL, look(fx('dripping_blood', 16, hi=0.3), burst('F0304A', 20, 'magic_spell', 0.5), models=[swell('blood_moon', 24, 1.0, turn=50.0, y=2.2)]), snd('leeching_impact', 0.6), 0.1, ARCANE), {**heal(0.2, look(fx('magic_spark', 16, 'SPHERE', 0.08, 0.12, color='F0304A', motion='DECELERATE', attachment='POSITION', pre_travel=5.0, invert=True)), None, True, ARCANE)}], SOUL, cd=2)
P['soul_shade'] = spell(slain(), [summon('soul_shade', '3CE8D8', 14, [{'type': 'SPELL_CAST', 'spell_cast': {'spell_id': NS + 'shade_bolt'}}], says(spawn=('generic_soul_release', 0.8, 0.8), despawn=('generic_dispel_1', 0.6, 0.8), hurt='minecraft:entity.skeleton.hurt', death='minecraft:entity.skeleton.death', ambient=('minecraft:particle.soul_escape', 1.0, 0.8)), ARCANE, spark='magic_spell',
    alive=[fx('minecraft:soul_fire_flame', 0.5, 'SPHERE', 0.0, 0.03, y=0.3, extent=0.3), fx('magic_spell', 1, 'PILLAR', 0.01, 0.05, y=0.1, color='3CE8D8', motion='ASCEND', extent=0.3)])], SOUL, cd=30)
P['shade_bolt'] = active(SOUL, 16.0, fly([part('soul_skull', 0.7, 0.0), part('soul_flame', 0.7, 8.0, 'GLOW_TRANSLUCENT')], [fx('minecraft:soul_fire_flame', 1, 'CIRCLE', 0.0, 0.04), fx('magic_spell', 3, 'CIRCLE', 0.0, 0.08, color='3CE8D8', motion='ASCEND')], 0.8, snd('generic_soul_release', 0.5, 1.4), light=10, homing=3.0),
    [mag(0.8, SOUL, look(burst('3CE8D8', 20, 'magic_spell', 0.5), fx('magic_skull', 1, 'LINE_VERTICAL', 0.1, 0.1, color='C8FFF8', motion='ASCEND')), snd('generic_soul_release', 0.4, 1.6), 0.2, ARCANE)], cd=1.5)
P['monoliths'] = spell(struck(), [mag(0.4, SOUL, look(burst('E03048', 14, 'magic_spell', 0.4), fx('smoke_medium', 8, 'PILLAR', 0.05, 0.2, y=0.1, color='2A2030')), snd('weapon_ground_slam', 0.8, 0.8), 0.1, ARCANE), eff('minecraft:slowness', 2, amp=1)], SOUL,
    deliver=cloud(2.2, 0.6, 10, [fx('magic_spell', 3, 'PILLAR', 0.05, 0.2, y=0.1, color='C82840', motion='ASCEND')], 4, 1.0, look(ground('area_effect_293', 'A01830', False, 2.4), models=[rising('monoliths', dur=30, deep=-2.4, scale=1.2, light='GLOW')]), snd('minecraft:block.deepslate.break', 1.0, 0.5)), cd=5, batching=True)
# ================================================================ hammers
_a, _b = ahead(1.7, 4, 1.8, 2)
P['dark_quake'] = spell(trig(combo=True), [dmg(0.35, 0.3, vis=look(burst('A8A8C0', 10, 'magic_star', 0.3), fx('smoke_medium', 8, hi=0.12, color='2A2A32'))), eff('minecraft:slowness', 2)], target='CASTER',
    deliver=cloud(1.0, 0.45, 8, [], 0, 2.2, look(fx('smoke_large', 4, 'CIRCLE', 0.05, 0.12, y=0.1, color='3A3A44'), models=[rising('steel_spikes', dur=22, deep=-1.7, scale=1.1, light='NONE')]), snd('weapon_ground_slam', 0.45, 0.9), place=_a, more=_b), cd=3)
P['horn_hunt'] = spell(trig(combo=True), [dmg(0.3, 0.3, vis=look(burst('FFE0A0', 16, 'magic_spell', 0.45), fx('minecraft:crit', 8, hi=0.4)), sound=snd('weapon_spear_stab', 0.6, 0.9))], rng=16.0,
    deliver=fly([part('spirit_horn', 1.0, 0.0), part('spirit_antler', 1.0, 14.0, 'GLOW_TRANSLUCENT')], [fx('magic_spell', 2, 'CIRCLE', 0.0, 0.05, color='FFD080', motion='FLOAT'), fx('magic_spark', 2, 'LINE', 0.06, 0.1, color='FFF0C8', motion='FLOAT')], 0.8, snd('weapon_spear_throw', 0.7, 0.9), FAN2, True, light=10, homing=6.0, angles=SEEK), cd=3)
P['scarlet_bloom'] = spell(trig(), [dmg(0.08, 0.0), eff('scarlet_bloom', 3, look(fx('magic_spell', 3, 'PIPE', 0.02, 0.08, color='F0583A', motion='ASCEND')))], deliver=cloud(3.0, 4.0, 10, [fx('minecraft:crimson_spore', 4, 'PILLAR', 0.0, 0.05, y=0.2), fx('magic_spell', 2, 'PILLAR', 0.02, 0.1, y=0.1, color='F0583A', motion='ASCEND'), fx('minecraft:cherry_leaves', 0.4, 'PILLAR', 0.0, 0.05, y=1.2)], 4, 0.7,
    look(ground('area_effect_293', 'C83020', False, 2.8), models=[swell('scarlet_bloom', 80, 1.5, 'GLOW', 60.0, vertical=0.0)]), snd('minecraft:block.big_dripleaf.tilt_down', 1.0, 0.6)), cd=6, batching=True)
P['fire_sermon'] = spell(trig(combo=True, aoe=True), [dmg(0.35, 0.3, FIRE, look(fx('flame', 10, 'PILLAR', 0.05, 0.15, y=0.1), burst('FFB03A', 10)), snd('generic_fire_impact_1', 0.6)), fire(3)], rng=4.0, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(fx('flame_medium_b', 26, 'CIRCLE', 0.2, 0.35, y=0.1), fx('flame_spark', 24, 'CIRCLE', 0.2, 0.4, y=0.2), models=[flat('fire_sigil', 26, 2.0, turn=90.0)]), release_sound=snd('generic_fire_release', 0.8, 0.8), cd=3)
P['burning_skulls'] = spell(trig(), [dmg(0.22, 0.1, FIRE, look(burst('FFC83C', 12, 'magic_spell', 0.4), fx('flame_medium_b', 6, 'CIRCLE', 0.05, 0.12)), snd('generic_fire_impact_2', 0.5, 1.2)), fire(2)], rng=16.0,
    deliver=fly([part('burning_skull', 0.7, 0.0), part('skull_flame', 0.7, 8.0, 'GLOW_TRANSLUCENT')], [fx('flame', 2, 'CIRCLE', 0.0, 0.06), fx('flame_spark', 2, 'CIRCLE', 0.0, 0.08), fx('smoke_medium', 1, 'CIRCLE', 0.0, 0.05, color='4A4038')], 0.75, snd('minecraft:entity.blaze.shoot', 0.4, 1.3), FAN3, True, 2, homing=5.0, angles=SEEK), cd=3, batching=True)
P['blood_stars'] = spell(trig(), [dmg(0.35, 0.2, vis=look(fx('dripping_blood', 16, hi=0.3), burst('E82840', 10, 'magic_star', 0.4))), eff('spell_engine:bleed', 4), heal(0.08, None, None, True)],
    area_impact=area(2.6, look(ground('area_effect_293', 'C01830', False, 2.5), burst('F04050', 24, 'magic_spell', 0.5), fx('dripping_blood', 24, hi=0.4), models=[swell('blood_star', 14, 1.3, 'GLOW', 200.0)]), snd('weapon_mace_smash_impact', 0.7, 1.1)), cd=3, batching=True)
P['rune_break'] = spell(trig(combo=True), [dmg(0.3, 0.3, HOLY, look(burst('FFE27A', 18, 'magic_holy', 0.5), models=[swell('broken_rune', 18, 1.3, turn=40.0)]), snd('weapon_mace_smash_impact', 0.7, 1.2)), eff('rune_break', 5, look(sign('sign_crit', 'FFE27A')))], cd=3)
# ================================================================ gloves
P['night_scratches'] = spell(trig(), [dmg(0.3, 0.0, SOUL, look(burst('8A6AE0', 14, 'magic_spell', 0.4), fx('smoke_medium', 6, hi=0.1, color='1C1630'), models=[model('night_scratch', 12, 'GLOW_TRANSLUCENT', 1.3, [('rotate', 0.0, 0.0, 30.0), ('scale', -0.4, -0.4, -0.4)], [(0, 4, 'EASE_OUT_QUAD', 'scale', 0.4, 0.4, 0.4), (7, 12, 'EASE_IN_QUAD', 'scale', -0.95, -0.95, -0.95)])]), snd('weapon_dagger_impact', 0.6, 0.8))], deliver={'delay': 4}, cd=1, batching=True)
P['bone_grip'] = spell(trig(), [eff('bone_grip', 1.5, look(burst('F0E8D0', 14, 'magic_star', 0.25), fx('smoke_medium', 8, 'PILLAR', 0.02, 0.1, y=0.1, color='9A9080'), models=[rising('bone_hand', dur=32, deep=-1.8, scale=1.1, light='NONE')]), snd('minecraft:entity.skeleton.hurt', 0.8, 0.6))], cd=6, batching=True)
P['leaf_flow'] = spell(trig(), [eff('leaf_flow', 6, me=True, add=5)])
P['leaf_flow_storm'] = silent(spell(trig(caster=is_('stacks', NS + 'leaf_flow|5'), aoe=True), [dmg(0.45, 0.2, vis=look(burst('E8A850', 12, 'magic_star', 0.35), fx('minecraft:cherry_leaves', 4, hi=0.1)), sound=snd('weapon_swipe_launch', 0.5, 1.3)), spend('leaf_flow')], rng=3.5, target='AREA', aim={'vertical_range_multiplier': 0.6},
    release=look(fx('smoke_medium', 14, 'CIRCLE', 0.15, 0.25, y=0.2, color='D8B078'), models=[swell('leaf_storm', 18, 1.4, 'NONE', 420.0, vertical=0.0)]), release_sound=snd('whirlwind', 0.7, 1.3)))
_S.P.update(P)

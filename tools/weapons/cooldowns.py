"""How often a passive works, in seconds. The owner's rule: a passive never works by chance, only by its cooldown.
weapon_gen.py puts these into the spells; cd() and cd_() put the same number into the descriptions."""
CD = {
 # melee and arrow hits
 'rusty_edge': 10, 'grove_light': 9, 'sunflare': 8, 'dust_veil': 11, 'phase_cut': 15, 'bone_crush': 8, 'dead_roots': 14, 'tide': 8, 'towline': 7,
 'frozen_moment': 15, 'petrify': 17, 'acid': 9, 'rotten_wounds': 9, 'furnace_ignite': 6, 'mirage': 6, 'drill': 12, 'smith_script': 9, 'cold_venom': 7,
 'black_flame': 10, 'blood_thread': 5, 'mad_flame': 12, 'snake_bite': 10, 'dragon_breath': 8, 'dead_lightning': 9, 'blood_thirst_cut': 7, 'lava_drops': 9,
 'palisade': 10, 'obsidian_shards': 8, 'red_leaves': 6, 'scarlet_bloom': 10, 'burning_skulls': 6, 'blood_stars': 6, 'night_scratches': 4, 'bone_grip': 12,
 # wounds
 'stoneskin': 12, 'crossing': 18, 'thorns': 6, 'bear_roar': 16,
 # shield blocks
 'splinters': 4, 'steady_step': 8, 'crest_honor': 15, 'gilded_flash': 9, 'coiled_venom': 5, 'iron_briar': 7, 'moon_blades': 6, 'horn_charge': 8, 'duel_answer': 6,
 'lion_roar': 45, 'frost_answer': 6, 'lion_charge': 9, 'night_maw': 12, 'ember_crust': 55, 'spiral_wind': 9, 'sun_blessing': 12, 'stone_breath': 13,
 # spells
 'magma_melt': 14, 'aurora': 20, 'amethyst_sigil': 11, 'star_weaving': 10, 'end_mark': 12, 'lullaby': 18, 'halo': 7, 'valkyrie_call': 55, 'abyss_tide': 10,
 'conch_call': 55, 'prismarine_wave': 10, 'cyclone': 16, 'tailwind': 10, 'thundercloud': 10, 'emerald_geode': 10, 'amber_trap': 20, 'monoliths': 14,
}
def cd(id): return f'Раз на {CD[id]} с '
def cd_(id): return f'Once every {CD[id]} seconds '
def apply(P):  # the number in the text is exact, so haste does not shorten it
    for id, sec in CD.items():
        cost = P[id].setdefault('cost', {})
        if 'cooldown' not in cost: cost['batching'] = True  # these had no cooldown and reached every enemy of a sweep
        cost['cooldown'] = {'duration': float(sec), 'haste_affected': False, 'hosting_item': False}
    for id, p in P.items():
        for t in p.get('passive', {}).get('triggers', []): assert 'chance' not in t, id + ' works by chance'

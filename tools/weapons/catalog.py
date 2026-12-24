"""The RPG weapons of the mod: one row per weapon. weapon_gen.py turns this into data, assets and names.

row: id, picture in the owner's folder, type, uk name, en name[, second passive]
types: claymore sword dagger claw double_axe spear scythe battlestaff staff heal_staff hammer mace shield
"""
# series: key, rpg tier, smith tier, smith level, strikes, passive, rows
SERIES = [
    ('scrap', 1, 2, 10, 8, 'rusty_edge', [
        ('scrap_axe', 'scrap_hatchet', 'double_axe', 'Сокира вцілілого', "Remnant's Axe"),
        ('scrap_scythe', 'scrap_scythe', 'scythe', 'Коса вцілілого', "Remnant's Scythe"),
        ('scrap_battlestaff', 'scrap_staff', 'battlestaff', 'Бойовий посох вцілілого', "Remnant's Battle Staff"),
        ('scrap_hammer', 'scrap_hammer', 'hammer', 'Молот вцілілого', "Remnant's Hammer")]),
    ('ward', 2, 3, 25, 9, 'fine_temper', [
        ('ward_greatsword', 'iron_greatsword', 'claymore', 'Дворучник Тринадцятої варти', 'Thirteenth Ward Greatsword'),
        ('ward_spear', 'spear', 'spear', 'Спис Тринадцятої варти', 'Thirteenth Ward Spear'),
        ('ward_pike', 'steel_spear', 'spear', 'Рогатина Тринадцятої варти', 'Thirteenth Ward Pike'),
        ('ward_scythe', 'scythe', 'scythe', 'Коса Тринадцятої варти', 'Thirteenth Ward Scythe'),
        ('ward_flail', 'steel_flail', 'mace', 'Ціп Тринадцятої варти', 'Thirteenth Ward Flail')]),
    ('grove', 3, 4, 45, 10, 'grove_light', [
        ('grove_axe', 'scrap_hatchet_elf', 'double_axe', 'Сокира фейського гаю', 'Fae Grove Axe'),
        ('grove_scythe', 'scythe_elf', 'scythe', 'Коса фейського гаю', 'Fae Grove Scythe'),
        ('grove_spear', 'spear_elf', 'spear', 'Спис фейського гаю', 'Fae Grove Spear'),
        ('grove_flail', 'flail_elf', 'mace', 'Ціп фейського гаю', 'Fae Grove Flail'),
        ('grove_hammer', 'scrap_hammer_elf', 'hammer', 'Молот фейського гаю', 'Fae Grove Hammer')]),
    ('sunlord', 3, 4, 45, 10, 'sunflare', [
        ('sunlord_axe', 'scrap_hatchet_pan', 'double_axe', 'Сокира сонячних панів', 'Sun Lords\' Axe'),
        ('sunlord_scythe', 'scythe_pan', 'scythe', 'Коса сонячних панів', 'Sun Lords\' Scythe'),
        ('sunlord_spear', 'spear_pan', 'spear', 'Спис сонячних панів', 'Sun Lords\' Spear'),
        ('sunlord_flail', 'flail_pan', 'mace', 'Ціп сонячних панів', 'Sun Lords\' Flail'),
        ('sunlord_hammer', 'scrap_hammer_pan', 'hammer', 'Молот сонячних панів', 'Sun Lords\' Hammer')]),
    ('root', 3, 4, 50, 10, 'parasite', [
        ('root_axe', 'scrap_hatchet_root', 'double_axe', 'Сокира Кореня', 'Axe of the Root'),
        ('root_greatsword', 'scrap_sword_root', 'claymore', 'Дворучник Кореня', 'Greatsword of the Root'),
        ('root_flail', 'flail_root', 'mace', 'Ціп Кореня', 'Flail of the Root'),
        ('root_hammer', 'scrap_hammer_root', 'hammer', 'Молот Кореня', 'Hammer of the Root')]),
    ('waste', 3, 4, 50, 10, 'dust_veil', [
        ('waste_axe', 'scrap_hatchet_wasteland', 'double_axe', 'Сокира випалених пустищ', 'Scorched Wastes Axe'),
        ('waste_scythe', 'scythe_wasteland', 'scythe', 'Коса випалених пустищ', 'Scorched Wastes Scythe'),
        ('waste_flail', 'wastelander_flail', 'mace', 'Ціп випалених пустищ', 'Scorched Wastes Flail')]),
]
# named: id (= picture), type, passive, uk, en
NAMED = [
    ('black_greatsword', 'claymore', 'eclipse', 'Чорний дворучник', 'Black Greatsword'),
    ('royal_greatsword', 'claymore', 'royal_decree', 'Клинок Єдиного Короля', "One King's Blade"),
    ('blade_of_adventure', 'claymore', 'wanderlust', 'Клинок мандрівника', "Wanderer's Blade"),
    ('blade_of_gul', 'claymore', 'sand_vortex', 'Тесак Ґула', "Gul's Cleaver"),
    ('godsplitter', 'claymore', 'heavens_wrath', 'Розсікач богів', 'Cleaver of Gods'),
    ('nerud_greatsword', 'claymore', 'superconductor', 'Клинок зоряного ерудита', "Star Erudite's Blade"),
    ('smolder', 'claymore', 'kindling', 'Тління', 'Smouldering Blade'),
    ('worlds_edge', 'claymore', 'rift', 'Край світу', 'Edge of the World'),
    ('stonebreaker', 'claymore', 'stoneskin', 'Каменелом', 'Stonecleaver'),
    ('wrathbringer', 'claymore', 'retribution', 'Вісник гніву', 'Herald of Wrath'),
    ('ornate_blade', 'sword', 'first_lunge', 'Придворна шабля', 'Courtly Sabre'),
    ('spectral_blade', 'sword', 'phase_cut', 'Примарний клинок', 'Phantom Blade'),
    ('chain_blade', 'sword', 'chainsaw', 'Ланцюговий клинок', 'Chain-Toothed Blade'),
    ('fae_council_dagger', 'dagger', 'council_verdict', 'Кинджал Ради фей', "Fae Council's Dagger"),
    ('feral_judgement', 'claw', 'blood_scent', 'Дикий суд', 'Feral Verdict'),
    ('scar_of_the_jungle_god', 'claw', 'jungle_fury', 'Шрам бога джунглів', "Jungle God's Scar"),
    ('bone_chopper', 'double_axe', 'bone_crush', 'Кістяний сікач', 'Bone Cleaver'),
    ('deadwood_axe', 'double_axe', 'dead_roots', 'Сокира мертволісу', 'Deadwood Axe'),
    ('guardian_axe', 'double_axe', 'emerald_guard', 'Сокира вартового', "Sentinel's Axe"),
    ('krell_axe', 'double_axe', 'frost_peak', 'Сокира крижаного крела', "Ice Krell's Axe"),
    ('clawboss_spear', 'spear', 'tide', 'Клішня володаря', "Overlord's Claw"),
    ('huntress_spear', 'spear', 'prey_mark', 'Спис мисливиці', "Huntress's Spear"),
    ('rebellion_spear', 'spear', 'rebellion_banner', 'Спис повстання', 'Spear of the Uprising'),
    ('the_lost_harpoon', 'spear', 'towline', 'Загублений гарпун', 'Lost Harpoon'),
    ('harvester_scythe', 'scythe', 'reaping', 'Жнець', 'The Reaper'),
    ('ritualist_scythe', 'scythe', 'blood_hex', 'Коса ритуаліста', "Ritualist's Scythe"),
    ('riven', 'scythe', 'shadow_crescent', 'Розколота коса', 'Riven Scythe'),
    ('scythe_chronos', 'scythe', 'frozen_moment', 'Коса Хроноса', 'Scythe of Chronos'),
    ('abyssal_hook', 'scythe', 'abyss_pull', 'Гак безодні', 'Hook of the Abyss'),
    ('crystal_staff', 'staff', 'resonance', 'Кришталевий посох', 'Crystal Staff'),
    ('dreamcatcher', 'staff', 'lullaby', 'Ловець снів', 'Catcher of Dreams'),
    ('labyrinth_staff', 'staff', 'crossing', 'Посох лабіринту', 'Labyrinth Staff'),
    ('red_doe_staff', 'heal_staff', 'bloom_path', 'Посох рудої лані', 'Red Doe Staff'),
    ('atom_smasher', 'hammer', 'critical_mass', 'Розколювач зірок', 'Starsplitter'),
    ('petrified_maul', 'hammer', 'petrify', "Скам'янілий бияк", 'Petrified Maul'),
    ('talratha_hammer', 'hammer', 'acid', "Молот Тал'Рати", "Tal'Ratha's Hammer"),
    ('world_breaker', 'hammer', 'eruption', 'Руйнівник світів', 'Ruin of Worlds'),
    ('abyssal_maul', 'hammer', 'deep_pressure', 'Бияк глибин', 'Maul of the Deep'),
    ('frostpeak_warhammer', 'hammer', 'avalanche', 'Молот снігової вершини', "Snowpeak's Hammer"),
    ('sunbreaker_great_hammer', 'hammer', 'solstice', 'Молот сонцелому', 'Hammer of the Broken Sun'),
    ('verdant_titan_maul', 'hammer', 'titan_sap', 'Бияк зеленого титана', "Green Titan's Maul"),
    ('butchers_flail', 'mace', 'rotten_wounds', "Ціп м'ясника", "Butcher's Flail"),
    ('fire_mace', 'mace', 'furnace_heat', 'Жаровня', 'The Brazier'),
    ('mirage_flail', 'mace', 'mirage', 'Ціп міражу', 'Mirage Flail'),
    ('cinder_censer_mace', 'mace', 'censer_smoke', 'Кадило попелу', 'Censer of Ashes'),
    ('seraph_flanged_mace', 'mace', 'seraph_grace', 'Пернач серафима', "Seraph's Mace"),
    ('voidstar_morningstar', 'mace', 'falling_star', 'Зоря порожнечі', 'Star of the Void'),
    ('bloodforged_tower_shield', 'shield', 'blood_oath', 'Щит кривавої клятви', 'Shield of the Blood Oath'),
    ('glacier_bulwark_shield', 'shield', 'glacier_echo', 'Щит вічного льоду', 'Shield of Eternal Ice'),
]
# passives that need a silent partner: it fires the stored charge (never shown in the tooltip)
PARTNERS = {'parasite': 'parasite_burst', 'superconductor': 'superconductor_arc', 'kindling': 'kindling_wave',
            'retribution': 'retribution_release', 'furnace_heat': 'furnace_ignite'}
# staff: schools and the pool of spells it may be bound to
STAFFS = {'crystal_staff': ('arcane_staff', 'frost_staff'), 'dreamcatcher': ('wizard_staff',),
          'labyrinth_staff': ('arcane_staff', 'fire_staff'), 'red_doe_staff': ('holy_staff',)}

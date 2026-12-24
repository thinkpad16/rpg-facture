"""The RPG weapons of the mod: one row per weapon. weapon_gen.py turns this into data, assets and names.

row: id, picture in the owner's folder, type, uk name, en name[, second passive]
types: claymore sword dagger claw double_axe spear scythe battlestaff staff heal_staff hammer mace
       second pack also: sickle glaive fist short_bow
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
    ('butchers_flail', 'mace', 'rotten_wounds', "Ціп м'ясника", "Butcher's Flail"),
    ('fire_mace', 'mace', 'furnace_heat', 'Жаровня', 'The Brazier'),
    ('mirage_flail', 'mace', 'mirage', 'Ціп міражу', 'Mirage Flail'),
]
# passives that need a silent partner: it fires the stored charge (never shown in the tooltip)
PARTNERS = {'parasite': 'parasite_burst', 'superconductor': 'superconductor_arc', 'kindling': 'kindling_wave',
            'retribution': 'retribution_release', 'furnace_heat': 'furnace_ignite'}
# staff: schools and the pool of spells it may be bound to
STAFFS = {'crystal_staff': ('arcane_staff', 'frost_staff'), 'dreamcatcher': ('wizard_staff',),
          'labyrinth_staff': ('arcane_staff', 'fire_staff'), 'red_doe_staff': ('holy_staff',)}

# ---------------------------------------------------------------- the second pack (owner's folder Desktop/s/s): no recipes at all, he hands everything out
# series: key, rpg tier, passive, rows (id, picture, type, uk, en)
SERIES2 = [
    ('outlaw', 1, 'drill', [
        ('outlaw_bow', 'shortbow', 'short_bow', 'Лук вольниці', 'Outlaw Bow'),
        ('outlaw_spear', 'spear', 'spear', 'Спис вольниці', 'Outlaw Spear'),
        ('outlaw_shamshir', 'shamshir', 'sword', 'Шамшир вольниці', 'Outlaw Shamshir'),
        ('outlaw_shotel', 'shotel', 'sickle', 'Шотел вольниці', 'Outlaw Shotel'),
        ('outlaw_knife', 'great_knife', 'dagger', 'Ніж вольниці', 'Outlaw Knife'),
        ('outlaw_cleaver', 'iron_cleaver', 'claymore', 'Тесак вольниці', 'Outlaw Cleaver')]),
    ('arena', 2, 'thorns', [
        ('arena_caestus', 'spiked_caestus', 'fist', 'Шипований цест', 'Spiked Cestus'),
        ('arena_star', 'star_fist', 'fist', 'Зірка арени', 'Star of the Arena'),
        ('arena_spear', 'spiked_spear', 'spear', 'Шипований спис', 'Barbed Spear'),
        ('arena_butcher', 'butchering_knife', 'double_axe', 'Різак арени', 'Arena Butcher')]),
    ('duelist', 2, 'feint', [
        ('duelist_dirk', 'main_gauche', 'dagger', 'Дага дуелянта', "Duelist's Dirk"),
        ('duelist_parrier', 'parrying_dagger', 'dagger', 'Кинджал для відбиву', "Duelist's Parrier"),
        ('duelist_gilded_dagger', 'erdsteel_dagger', 'dagger', 'Золочений кинджал', 'Gilded Dagger'),
        ('duelist_flexible_sword', 'urumi', 'sword', 'Гнучкий меч', 'Flexible Sword')]),
    ('bone', 3, 'bone_call', [
        ('bone_bow', 'misbegotten_shortbow', 'short_bow', 'Кістяний лук', 'Bone Bow'),
        ('bone_flowing_blade', 'flowing_curved_sword', 'sword', 'Плинний клинок', 'Flowing Blade'),
        ('bone_festive_sickle', 'celebrants_sickle', 'sickle', 'Серп святкувальниці', "Reveller's Sickle"),
        ('bone_ivory_sickle', 'ivory_sickle', 'sickle', 'Серп зі слонової кістки', 'Tusk Sickle'),
        ('bone_forked_axe', 'forked_hatchet', 'sickle', 'Роздвоєна сокирка', 'Split Hatchet')]),
    ('rune', 3, 'smith_script', [
        ('rune_spear', 'smithscript_spear', 'spear', 'Рунописний спис', 'Runewritten Spear'),
        ('rune_sickle', 'smithscript_cirque', 'sickle', 'Рунописний серп', 'Runewritten Sickle')]),
    ('ghost', 3, 'ghost_trace', [
        ('ghost_sword', 'spirit_sword', 'sword', 'Меч духів', 'Sword of Spirits'),
        ('ghost_glaive', 'spirit_glaive', 'glaive', 'Глефа духів', 'Glaive of Spirits')]),
]
# named: id, picture, type, passive, uk, en
NAMED2 = [
    ('meteor_shard', 'ancient_meteoric_ore_greatsword', 'claymore', 'heavy_stone', 'Уламок метеора', 'Meteor Shard'),
    ('hound_fang', 'bloodhounds_fang', 'claymore', 'deep_bite', 'Ікло гончака', "Hound's Fang"),
    ('horned_hunter_cleaver', 'great_omenkiller_cleaver', 'claymore', 'dread', 'Тесак ловця рогатих', "Horned Hunter's Cleaver"),
    ('twin_vow', 'inseparable_sword', 'claymore', 'united', 'Нерозлучні клинки', 'Twin Vow'),
    ('onyx_blade', 'onyx_lords_greatsword', 'claymore', 'weightless', 'Меч володаря оніксу', "Onyx Ruler's Blade"),
    ('moon_school_sword', 'carian_sorcery_sword', 'sword', 'radiant_edge', 'Меч місячної школи', 'Sword of the Moon School'),
    ('dancer_blade', 'dancing_blade_of_ranah', 'sword', 'blade_dance', 'Клинок танцівниці', "Dancer's Blade"),
    ('faded_sun_shotel', 'eclipse_shotel', 'sickle', 'faded_sun', 'Шотел згаслого сонця', 'Shotel of the Faded Sun'),
    ('cursed_blood_blade', 'morgotts_cursed_sword', 'sword', 'cursed_blood', 'Клинок проклятої крові', 'Blade of Cursed Blood'),
    ('serpent_spine', 'serpentbone_blade', 'sword', 'cold_venom', 'Зміїний хребет', "Serpent's Spine"),
    ('thorn_vine', 'thorned_whip', 'sword', 'brambles', 'Тернова лоза', 'Thorn Vine'),
    ('star_mother_wing', 'wing_of_astel', 'sword', 'stardust', 'Крило зоряної матері', 'Wing of the Star Mother'),
    ('nightblack_knife', 'black_knife', 'dagger', 'black_flame', 'Чорний ніж', 'Nightblack Knife'),
    ('beckoning_blade', 'blade_of_calling', 'dagger', 'calling', 'Клинок поклику', 'Beckoning Blade'),
    ('blood_sting', 'reduvia', 'dagger', 'blood_thread', 'Криваве жало', 'Blood Sting'),
    ('scorpion_sting', 'scorpions_stinger', 'dagger', 'crimson_rot', 'Жало скорпіона', "Scorpion's Sting"),
    ('beast_paw', 'beast_claw', 'claw', 'claw_tracks', 'Лапа звіра', "Beast's Paw"),
    ('hound_talons', 'bloodhound_claws', 'claw', 'hound_dash', 'Пазурі гончака', "Hound's Talons"),
    ('hawk_talons', 'raptor_talons', 'claw', 'from_above', 'Пазурі яструба', "Hawk's Talons"),
    ('red_bear_paw', 'red_bears_claw', 'claw', 'bear_roar', 'Лапа рудого ведмедя', "Red Bear's Paw"),
    ('venom_hand', 'poisoned_hand', 'claw', 'plague_touch', 'Отруйна рука', 'Venom Hand'),
    ('hand_of_madness', 'madding_hand', 'claw', 'mad_flame', 'Рука безуму', 'Hand of Madness'),
    ('snake_maw', 'venomous_fang', 'claw', 'snake_bite', 'Зміїна паща', "Snake's Maw"),
    ('joined_dragon', 'grafted_dragon', 'fist', 'dragon_breath', 'Прищеплений дракон', 'Joined Dragon'),
    ('old_ruler_axe', 'axe_of_godrick', 'double_axe', 'ruler_storm', 'Сокира старого володаря', "Old Ruler's Axe"),
    ('dead_knight_axe', 'death_knights_longhaft_axe', 'double_axe', 'dead_lightning', 'Сокира лицаря смерті', "Dead Knight's Axe"),
    ('headsman_axe', 'executioners_greataxe', 'double_axe', 'execution', 'Сокира ката', "Headsman's Axe"),
    ('rusty_anchor', 'rusted_anchor', 'double_axe', 'anchor_drop', 'Іржавий якір', 'Rusty Anchor'),
    ('blood_imp_fork', 'bloodfiends_fork', 'spear', 'blood_thirst', 'Вила кривавого біса', "Blood Imp's Fork"),
    ('blood_trident', 'bloodfiends_sacred_spear', 'spear', 'blood_communion', 'Кривавий тризуб', 'Blood Trident'),
    ('lava_candlestick', 'magma_whip_candlestick', 'spear', 'lava_drops', 'Лавовий свічник', 'Lava Candlestick'),
    ('golden_tree_spear', 'silurias_tree', 'spear', 'golden_boughs', 'Спис золотого древа', 'Spear of the Golden Tree'),
    ('piercer_spear', 'spear_of_the_impaler', 'spear', 'palisade', 'Спис пронизувача', "Piercer's Spear"),
    ('black_steel_twins', 'black_steel_twinblade', 'glaive', 'mirror_strike', 'Близнюк чорної сталі', 'Black Steel Twins'),
    ('captain_standard', 'commanders_standard', 'glaive', 'rally', 'Штандарт командира', "Captain's Standard"),
    ('crimson_pole', 'eleonoras_poleblade', 'glaive', 'blood_flame', 'Багряне древко', 'Crimson Pole'),
    ('gargoyle_halberd', 'gargoyles_black_halberd', 'glaive', 'stone_heart', 'Алебарда ґаргульї', 'Gargoyle Halberd'),
    ('night_rider_glaive', 'nightrider_glaive', 'glaive', 'night_watch', 'Глефа нічного вершника', "Night Rider's Glaive"),
    ('moon_halberd', 'ripple_crescent_halberd', 'glaive', 'moon_ripple', 'Місячна алебарда', 'Moon Halberd'),
    ('burial_scythe', 'grave_scythe', 'scythe', 'grave_mist', 'Могильна коса', 'Burial Scythe'),
    ('obsidian_edge', 'obsidian_lamina', 'scythe', 'obsidian_shards', 'Обсидіанова ламіна', 'Obsidian Edge'),
    ('red_bough_bow', 'red_branch_shortbow', 'short_bow', 'red_leaves', 'Лук червоної гілки', 'Red Bough Bow'),
]
PARTNERS.update(deep_bite='deep_bite_tear', faded_sun='faded_sun_burst', cold_venom='cold_venom_strike', calling='calling_blades', plague_touch='plague_spread',
                blood_thirst='blood_thirst_cut', mirror_strike='mirror_strike_echo')
# a combat preset of its own instead of the type's (Better Combat): how the wielder swings it
SWING = {'faded_sun_shotel': 'sickle', 'serpent_spine': 'katana', 'duelist_flexible_sword': 'rapier', 'outlaw_shamshir': 'cutlass', 'bone_flowing_blade': 'cutlass', 'dancer_blade': 'cutlass',
         'cursed_blood_blade': 'cutlass', 'ghost_sword': 'cutlass', 'star_mother_wing': 'cutlass', 'rusty_anchor': 'anchor', 'black_steel_twins': 'twin_blade', 'captain_standard': 'halberd',
         'gargoyle_halberd': 'halberd', 'moon_halberd': 'halberd'}

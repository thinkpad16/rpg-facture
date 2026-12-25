"""The third pack: shields in families and named, mages' staves, hammers and gloves. No recipes. id, picture, ..., uk, en."""
# key, tier, passive, shields: id, picture, uk, en
SHIELDS = [
    ('militia', 1, 'splinters', [
        ('militia_round_shield', 'rickety_shield', 'Круглий щит ополченця', "Militiaman's Round Shield"),
        ('militia_scarred_shield', 'marred_wooden_shield', 'Посічений щит ополченця', "Militiaman's Scarred Shield"),
        ('militia_scripture_shield', 'scripture_wooden_shield', 'Щит ополченця з письменами', "Militiaman's Written Shield"),
        ('militia_palisade', 'spiked_palisade_shield', 'Щит-частокіл', 'Palisade Shield'),
        ('militia_tower_shield', 'wooden_greatshield', 'Високий щит ополченця', "Militiaman's Tall Shield")]),
    ('mercenary', 2, 'steady_step', [
        ('mercenary_black_shield', 'black_leather_shield', 'Чорний щит найманця', "Mercenary's Black Shield"),
        ('mercenary_leather_shield', 'large_leather_shield', 'Шкіряний щит найманця', "Mercenary's Leather Shield"),
        ('mercenary_iron_rim_shield', 'messmer_soldier_shield', 'Окутий щит найманця', "Mercenary's Iron-Rimmed Shield"),
        ('mercenary_meander_shield', 'blue_white_wooden_shield', 'Щит із меандром', 'Meander Shield'),
        ('mercenary_thorn_shield', 'red_thorn_roundshield', 'Щит червоної лози', 'Red Vine Shield')]),
    ('crest', 2, 'crest_honor', [
        ('crest_candle_shield', 'candletree_wooden_shield', 'Щит із гербом свічника', 'Candelabrum Crest Shield'),
        ('crest_flame_shield', 'flame_crest_wooden_shield', "Щит із гербом полум'я", 'Flame Crest Shield'),
        ('crest_hawk_shield', 'hawk_crest_wooden_shield', 'Щит із гербом яструба', 'Hawk Crest Shield'),
        ('crest_horse_shield', 'horse_crest_wooden_shield', 'Щит із гербом коня', 'Horse Crest Shield')]),
    ('knight', 3, 'riposte', [
        ('knight_beast_shield', 'beast_crest_heater_shield', 'Лицарський щит звіра', "Knight's Beast Shield"),
        ('knight_azure_shield', 'blue_crest_heater_shield', 'Лазуровий лицарський щит', "Knight's Azure Shield"),
        ('knight_eclipse_shield', 'eclipse_crest_heater_shield', 'Лицарський щит затемнення', "Knight's Eclipse Shield"),
        ('knight_hawk_shield', 'inverted_hawk_heater_shield', 'Лицарський щит чорного яструба', "Knight's Black Hawk Shield"),
        ('knight_cross_kite', 'blue_gold_kite_shield', 'Лицарський щит із хрестом', "Knight's Cross Shield"),
        ('knight_twinbird_kite', 'twinbird_kite_shield', 'Лицарський щит двох птахів', "Knight's Twin Bird Shield")]),
    ('gilded', 3, 'gilded_flash', [
        ('gilded_brass_shield', 'brass_shield', 'Латунний щит', 'Brass Shield'),
        ('gilded_iron_shield', 'gilded_iron_shield', 'Золочений залізний щит', 'Gilded Iron Shield'),
        ('gilded_beast_shield', 'golden_beast_crest_shield', 'Золотий щит звіра', 'Golden Beast Shield')]),
    ('venom', 3, 'coiled_venom', [
        ('venom_coil_shield', 'coil_shield', 'Щит згорнутого змія', 'Coiled Serpent Shield'),
        ('venom_serpent_folk_shield', 'man_serpents_shield', 'Щит зміїного люду', 'Serpent Folk Shield'),
        ('venom_serpent_shield', 'serpent_crest_shield', 'Щит із гербом змія', 'Serpent Crest Shield'),
        ('venom_scorpion_shield', 'scorpion_kite_shield', 'Щит скорпіона', 'Scorpion Shield')]),
]
# named: id, picture, passive, uk, en
NAMED_SHIELDS = [
    ('briar_greatshield', 'briar_greatshield', 'iron_briar', 'Великий щит залізного терну', 'Greatshield of Iron Briar'),
    ('moon_knight_shield', 'carian_knights_shield', 'moon_blades', 'Щит місячного лицаря', "Moon Knight's Shield"),
    ('horned_bulwark', 'crucible_hornshield', 'horn_charge', 'Рогатий оплот', 'Horned Bulwark'),
    ('duel_shield', 'dueling_shield', 'duel_answer', 'Дуельний щит', "Duelist's Shield"),
    ('dead_sun_greatshield', 'eclipse_crest_greatshield', 'soul_sun', 'Великий щит мертвого сонця', 'Greatshield of the Dead Sun'),
    ('golden_lion_shield', 'golden_lion_shield', 'lion_roar', 'Щит золотого лева', 'Golden Lion Shield'),
    ('great_turtle_shell', 'great_turtle_shell', 'turtle_shell', 'Великий черепаховий панцир', 'Great Turtle Shell'),
    ('ice_crest_shield', 'ice_crest_shield', 'frost_answer', 'Щит крижаного герба', 'Ice Crest Shield'),
    ('red_lion_greatshield', 'redmane_greatshield', 'lion_charge', 'Великий щит рудого лева', 'Red Lion Greatshield'),
    ('night_maw_shield', 'shield_of_night', 'night_maw', 'Щит нічної пащі', 'Shield of the Night Maw'),
    ('silver_mirror_shield', 'silver_mirrorshield', 'mirror_light', 'Срібний щит-дзеркало', 'Silver Mirror Shield'),
    ('smoldering_shield', 'smoldering_shield', 'ember_crust', 'Тліючий щит', 'Smouldering Shield'),
    ('spiral_horn_shield', 'spiralhorn_shield', 'spiral_wind', 'Щит спірального рогу', 'Spiral Horn Shield'),
    ('sun_realm_shield', 'sun_realm_shield', 'sun_blessing', 'Щит сонячного краю', 'Shield of the Sunlit Land'),
    ('stone_visage_shield', 'visage_shield', 'stone_breath', "Щит кам'яного лику", 'Shield of the Stone Face'),
]
# id (the picture has the same name), spell pools, power, passive, uk, en. Power: a school of the base game first, then those of Elemental Wizards
STAVES = [
    ('brimstone_inferno_staff', 'fire', 'brimstone', 'Посох сірчаного пекла', 'Brimstone Inferno Staff'),
    ('magma_crucible_staff', 'fire', 'magma_melt', 'Посох магмового тигля', 'Magma Crucible Staff'),
    ('frostbite_snowflake_staff', 'frost', 'snow_crystals', 'Посох колючої сніжинки', 'Frostbite Snowflake Staff'),
    ('winter_comet_staff', 'frost', 'ice_comet', 'Посох зимової комети', 'Winter Comet Staff'),
    ('aurora_icicle_staff', 'frost', 'aurora', 'Посох полярного сяйва', 'Aurora Icicle Staff'),
    ('amethyst_sigil_staff', 'arcane', 'amethyst_sigil', 'Посох аметистової печаті', 'Amethyst Sigil Staff'),
    ('runebound_ether_staff', 'arcane', 'ether_runes', 'Посох рунного ефіру', 'Runebound Ether Staff'),
    ('starweaver_crescent_staff', 'arcane', 'star_weaving', 'Посох зоряної ткалі', "Starweaver's Crescent Staff"),
    ('ender_eclipse_archstaff', 'arcane', 'end_mark', 'Архіпосох затемнення Краю', 'Ender Eclipse Archstaff'),
    ('voidcrystal_obelisk_staff', 'arcane', 'void_obelisk', 'Посох обеліска порожнечі', 'Voidcrystal Obelisk Staff'),
    ('cathedral_halo_staff', 'healing', 'halo', 'Посох соборного німба', 'Cathedral Halo Staff'),
    ('dawnlight_censer_staff', 'healing', 'dawn_incense', 'Посох світанкового кадила', 'Dawnlight Censer Staff'),
    ('seraphim_ankh_staff', 'healing', 'life_ankh', 'Посох серафимового анха', 'Seraphim Ankh Staff'),
    ('valkyrie_wing_staff', 'healing', 'valkyrie_call', 'Посох крила валькірії', 'Valkyrie Wing Staff'),
    ('abyssal_trident_staff', 'water', 'abyss_tide', 'Посох-тризуб безодні', 'Abyssal Trident Staff'),
    ('maelstrom_conch_staff', 'water', 'conch_call', 'Посох мушлі виру', 'Maelstrom Conch Staff'),
    ('prismarine_wave_staff', 'water', 'prismarine_wave', 'Посох призмаринової хвилі', 'Prismarine Wave Staff'),
    ('tidal_pearl_staff', 'water', 'pearl_bubble', 'Посох припливної перлини', 'Tidal Pearl Staff'),
    ('aeternium_cyclone_staff', 'wind', 'cyclone', 'Посох вічного циклону', 'Aeternium Cyclone Staff'),
    ('tempest_gale_staff', 'wind', 'tailwind', 'Посох буремного вітру', 'Tempest Gale Staff'),
    ('zephyr_feather_staff', 'wind', 'feather_dance', 'Посох пера зефіру', 'Zephyr Feather Staff'),
    ('thundercloud_spire_staff', 'wind', 'thundercloud', 'Посох грозового шпиля', 'Thundercloud Spire Staff'),
    ('emerald_geode_staff', 'earth', 'emerald_geode', 'Посох смарагдової жеоди', 'Emerald Geode Staff'),
    ('amber_resin_druid_staff', 'earth', 'amber_trap', 'Бурштиновий посох друїда', "Druid's Amber Staff"),
    ('ancient_worldroot_staff', 'earth', 'root_guardian', 'Посох кореня світу', 'Ancient Worldroot Staff'),
    ('crimson_bloodmoon_staff', 'blood', 'blood_moon', 'Посох кривавого місяця', 'Crimson Bloodmoon Staff'),
    ('soulfire_necromancer_staff', 'blood', 'soul_shade', 'Посох некроманта', "Soulfire Necromancer's Staff"),
    ('obsidian_monolith_staff', 'blood', 'monoliths', 'Посох обсидіанового моноліту', 'Obsidian Monolith Staff'),
]
W, E, P = 'wizards:weapon/', 'elemental_wizards_rpg:weapon/', 'paladins:weapon/'
POOLS = {'fire': [W + 'fire_staff'], 'frost': [W + 'frost_staff'], 'arcane': [W + 'arcane_staff'], 'healing': [P + 'holy_staff'], 'water': [E + 'aqua_staff', W + 'frost_staff'],
         'wind': [E + 'wind_staff', W + 'arcane_staff'], 'earth': [E + 'terra_staff', W + 'fire_staff'], 'blood': [W + 'wizard_staff']}
# id, picture, type, passive, uk, en
HEAVY = [
    ('black_steel_hammer', 'black_steel_greathammer', 'hammer', 'dark_quake', 'Молот чорної сталі', 'Black Steel Hammer'),
    ('horned_knight_hammer', 'devonias_hammer', 'hammer', 'horn_hunt', 'Молот рогатого лицаря', "Horned Knight's Hammer"),
    ('rotten_war_hammer', 'rotten_battle_hammer', 'hammer', 'scarlet_bloom', 'Гнилий бойовий молот', 'Rotten War Hammer'),
    ('inferno_crozier', 'prelates_inferno_crozier', 'hammer', 'fire_sermon', "Полум'яна патериця", 'Inferno Crozier'),
    ('skull_candlestand', 'cranial_vessel_candlestand', 'hammer', 'burning_skulls', 'Свічник із черепів', 'Skull Candlestand'),
    ('blood_star_mace', 'great_stars', 'hammer', 'blood_stars', 'Булава кривавих зірок', 'Blood Star Mace'),
    ('rune_breaker_hammer', 'marikas_hammer', 'mace', 'rune_break', 'Молот руйнівника рун', "Rune Breaker's Hammer"),
    ('night_claws', 'claws_of_night_model', 'claw', 'night_scratches', 'Кігті ночі', 'Claws of the Night'),
    ('clinging_bone_fist', 'clinging_bone_model', 'claw', 'bone_grip', 'Чіпка кістяна рука', 'Clinging Bone Fist'),
    ('dry_leaf_wraps', 'dryleaf_arts_model', 'fist', 'leaf_flow', 'Обмотки сухого листя', 'Dry Leaf Wraps'),
]
GLOVES = ('night_claws', 'clinging_bone_fist', 'dry_leaf_wraps')
# gloves of the second pack that wear the new models of the same art now
WORN = {'beast_paw': 'beast_claw_model', 'venom_hand': 'poisoned_hand_model', 'arena_star': 'star_fist_model'}
PARTNERS = {'soul_sun': 'soul_sun_burst', 'snow_crystals': 'snow_crystals_freeze', 'ether_runes': 'ether_runes_release', 'leaf_flow': 'leaf_flow_storm'}
CALLED = {'tide_spit': 'conch_call', 'shade_bolt': 'soul_shade', 'valkyrie_light': 'valkyrie_call'}  # cast by the summoned creatures -> the passive that calls them

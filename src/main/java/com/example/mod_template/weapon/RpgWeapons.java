package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.rpg_series.config.ConfigFile;
import net.spell_engine.rpg_series.datagen.WeaponSkills;
import net.spell_engine.rpg_series.item.Equipment;
import net.spell_engine.rpg_series.item.Weapon;
import net.spell_engine.rpg_series.item.Weapons;
import net.spell_power.api.SpellSchools;
import net.tiny_config.ConfigManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The RPG weapons, made the way the RPG Series mods make theirs: Spell Engine weapon entries with the usual tier values, a
 * weapon skill by type and one passive of our own. Six forged series share a passive each; the named weapons have
 * their own and no recipe (the owner hands them out). The second pack has no recipes at all; its bows are in
 * {@link WeaponBows}. The third pack - shields ({@link RpgShields}), mages' staves, hammers and gloves - has no recipes either. Names, spells, tags and models come from tools/weapons/weapon_gen.py.
 *
 * <p>Loaded only when Spell Engine is installed - see {@link com.example.mod_template.ModTemplate}.
 */
public final class RpgWeapons {
    /** The forged series, by tier and type. */
    public static final List<Weapon.Entry> SERIES = new ArrayList<>();
    /** The named weapons, by type. */
    public static final List<Weapon.Entry> NAMED = new ArrayList<>();
    /** The second pack: series and named weapons, none of them forged. */
    public static final List<Weapon.Entry> NEW_SERIES = new ArrayList<>();
    public static final List<Weapon.Entry> NEW_NAMED = new ArrayList<>();
    /** The third pack: mages' staves by school, then hammers and gloves. Its shields are in {@link RpgShields}. */
    public static final List<Weapon.Entry> STAVES = new ArrayList<>();
    public static final List<Weapon.Entry> HEAVY = new ArrayList<>();

    // Creative tabs by type, as in the RPG Series: a type stands together, from its lowest tier to the named weapons.
    // The game puts tabs in the order of their ids, hence the numbers.
    public static final ResourceKey<CreativeModeTab> SWORDS_TAB = tabKey("rpg_weapon_1_swords");
    public static final ResourceKey<CreativeModeTab> DAGGERS_TAB = tabKey("rpg_weapon_2_daggers");
    public static final ResourceKey<CreativeModeTab> AXES_TAB = tabKey("rpg_weapon_3_axes");
    public static final ResourceKey<CreativeModeTab> POLEARMS_TAB = tabKey("rpg_weapon_4_polearms");
    public static final ResourceKey<CreativeModeTab> STAVES_TAB = tabKey("rpg_weapon_5_staves");
    /** Bows first, then shields; filled by {@link WeaponBows} and {@link RpgShields}. */
    public static final ResourceKey<CreativeModeTab> SHIELDS_TAB = tabKey("rpg_weapon_6_shields");
    public static final List<ResourceKey<CreativeModeTab>> TABS = List.of(SWORDS_TAB, DAGGERS_TAB, AXES_TAB, POLEARMS_TAB, STAVES_TAB, SHIELDS_TAB);

    /** What a weapon is sorted by. */
    private record Kind(String type, Equipment.Tier tier) {
    }

    private static final Map<Weapon.Entry, Kind> KINDS = new IdentityHashMap<>();

    private static final ConfigManager<ConfigFile.Equipment> ITEM_CONFIG =
        new ConfigManager<>("weapons", new ConfigFile.Equipment()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();
    private static final ConfigManager<ConfigFile.Effects> EFFECT_CONFIG =
        new ConfigManager<>("weapon_effects", new ConfigFile.Effects()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();

    static final Supplier<Ingredient> NAMED_REPAIR = () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.DRACONITE));

    private RpgWeapons() {
    }

    public static void init() {
        ITEM_CONFIG.refresh();
        EFFECT_CONFIG.refresh();
        WeaponEffects.register(EFFECT_CONFIG.value);
        EFFECT_CONFIG.save();
        WeaponMechanics.init();
        SummonedCreatures.init();
        list();
        secondPack();
        thirdPack();
        weapons(SWORDS_TAB, "godsplitter", "claymore", "sword");
        weapons(DAGGERS_TAB, "fae_council_dagger", "dagger", "sickle", "claw", "fist");
        weapons(AXES_TAB, "guardian_axe", "double_axe", "hammer", "mace");
        weapons(POLEARMS_TAB, "ghost_glaive", "spear", "glaive", "scythe", "battlestaff");
        weapons(STAVES_TAB, "winter_comet_staff", "staff", "heal_staff");
        if (!KINDS.isEmpty()) {
            throw new IllegalStateException("Weapons of a type no tab lists: " + KINDS.values());
        }
        ITEM_CONFIG.save();
        boolean bows = FabricLoader.getInstance().isModLoaded("ranged_weapon_api");
        boolean shields = FabricLoader.getInstance().isModLoaded("shield_api");
        if (bows || shields) {
            tab(SHIELDS_TAB, shields ? "golden_lion_shield" : "bone_bow");
        }
        if (bows) {
            WeaponBows.init();
        }
        if (shields) {
            RpgShields.init();
        }
    }

    /** Registers the weapons of these types from every pack into one tab: by type in this order, then by tier. */
    private static void weapons(ResourceKey<CreativeModeTab> key, String icon, String... types) {
        List<String> order = List.of(types);
        List<Weapon.Entry> sorted = Stream.of(SERIES, NEW_SERIES, NAMED, NEW_NAMED, STAVES, HEAVY).flatMap(List::stream)
            .filter(e -> KINDS.containsKey(e) && order.contains(KINDS.get(e).type()))
            .sorted(Comparator.comparingInt((Weapon.Entry e) -> order.indexOf(KINDS.get(e).type())).thenComparing(e -> KINDS.get(e).tier()))
            .toList();
        sorted.forEach(KINDS::remove);
        tab(key, icon);
        Weapon.register(ITEM_CONFIG.value.weapons, sorted, key);
        sorted.forEach(e -> ModArms.ALL.add(e.item()));
    }

    private static void list() {
        series(1, "double_axe", "scrap_axe", "rusty_edge");
        series(1, "scythe", "scrap_scythe", "rusty_edge");
        series(1, "battlestaff", "scrap_battlestaff", "rusty_edge");
        series(1, "hammer", "scrap_hammer", "rusty_edge");

        series(2, "claymore", "ward_greatsword", "fine_temper");
        series(2, "spear", "ward_spear", "fine_temper");
        series(2, "spear", "ward_pike", "fine_temper");
        series(2, "scythe", "ward_scythe", "fine_temper");
        series(2, "mace", "ward_flail", "fine_temper");

        series(3, "double_axe", "grove_axe", "grove_light");
        series(3, "scythe", "grove_scythe", "grove_light");
        series(3, "spear", "grove_spear", "grove_light");
        series(3, "mace", "grove_flail", "grove_light");
        series(3, "hammer", "grove_hammer", "grove_light");

        series(3, "double_axe", "sunlord_axe", "sunflare");
        series(3, "scythe", "sunlord_scythe", "sunflare");
        series(3, "spear", "sunlord_spear", "sunflare");
        series(3, "mace", "sunlord_flail", "sunflare");
        series(3, "hammer", "sunlord_hammer", "sunflare");

        series(3, "double_axe", "root_axe", "parasite", "parasite_burst");
        series(3, "claymore", "root_greatsword", "parasite", "parasite_burst");
        series(3, "mace", "root_flail", "parasite", "parasite_burst");
        series(3, "hammer", "root_hammer", "parasite", "parasite_burst");

        series(3, "double_axe", "waste_axe", "dust_veil");
        series(3, "scythe", "waste_scythe", "dust_veil");
        series(3, "mace", "waste_flail", "dust_veil");

        named("claymore", "black_greatsword", "eclipse");
        named("claymore", "royal_greatsword", "royal_decree");
        named("claymore", "blade_of_adventure", "wanderlust");
        named("claymore", "blade_of_gul", "sand_vortex");
        named("claymore", "godsplitter", "heavens_wrath");
        named("claymore", "nerud_greatsword", "superconductor", "superconductor_arc");
        named("claymore", "smolder", "kindling", "kindling_wave");
        named("claymore", "worlds_edge", "rift");
        named("claymore", "stonebreaker", "stoneskin");
        named("claymore", "wrathbringer", "retribution", "retribution_release");
        named("sword", "ornate_blade", "first_lunge");
        named("sword", "spectral_blade", "phase_cut");
        named("sword", "chain_blade", "chainsaw");
        named("dagger", "fae_council_dagger", "council_verdict");
        named("claw", "feral_judgement", "blood_scent");
        named("claw", "scar_of_the_jungle_god", "jungle_fury");
        named("double_axe", "bone_chopper", "bone_crush");
        named("double_axe", "deadwood_axe", "dead_roots");
        named("double_axe", "guardian_axe", "emerald_guard");
        named("double_axe", "krell_axe", "frost_peak");
        named("spear", "clawboss_spear", "tide");
        named("spear", "huntress_spear", "prey_mark");
        named("spear", "rebellion_spear", "rebellion_banner");
        named("spear", "the_lost_harpoon", "towline");
        named("scythe", "harvester_scythe", "reaping");
        named("scythe", "ritualist_scythe", "blood_hex");
        named("scythe", "riven", "shadow_crescent");
        named("scythe", "scythe_chronos", "frozen_moment");
        named("scythe", "abyssal_hook", "abyss_pull");
        named("staff", "crystal_staff", "resonance");
        named("staff", "dreamcatcher", "lullaby");
        named("staff", "labyrinth_staff", "crossing");
        named("heal_staff", "red_doe_staff", "bloom_path");
        named("hammer", "atom_smasher", "critical_mass");
        named("hammer", "petrified_maul", "petrify");
        named("hammer", "talratha_hammer", "acid");
        named("hammer", "world_breaker", "eruption");
        named("mace", "butchers_flail", "rotten_wounds");
        named("mace", "fire_mace", "furnace_heat", "furnace_ignite");
        named("mace", "mirage_flail", "mirage");
    }

    private static void secondPack() {
        series2(1, "spear", "outlaw_spear", "drill");
        series2(1, "sword", "outlaw_shamshir", "drill");
        series2(1, "sickle", "outlaw_shotel", "drill");
        series2(1, "dagger", "outlaw_knife", "drill");
        series2(1, "claymore", "outlaw_cleaver", "drill");

        series2(2, "fist", "arena_caestus", "thorns");
        series2(2, "fist", "arena_star", "thorns");
        series2(2, "spear", "arena_spear", "thorns");
        series2(2, "double_axe", "arena_butcher", "thorns");

        series2(2, "dagger", "duelist_dirk", "feint");
        series2(2, "dagger", "duelist_parrier", "feint");
        series2(2, "dagger", "duelist_gilded_dagger", "feint");
        series2(2, "sword", "duelist_flexible_sword", "feint");

        series2(3, "sword", "bone_flowing_blade", "bone_call");
        series2(3, "sickle", "bone_festive_sickle", "bone_call");
        series2(3, "sickle", "bone_ivory_sickle", "bone_call");
        series2(3, "sickle", "bone_forked_axe", "bone_call");

        series2(3, "spear", "rune_spear", "smith_script");
        series2(3, "sickle", "rune_sickle", "smith_script");

        series2(3, "sword", "ghost_sword", "ghost_trace");
        series2(3, "glaive", "ghost_glaive", "ghost_trace");

        named2("claymore", "meteor_shard", "heavy_stone");
        named2("claymore", "hound_fang", "deep_bite", "deep_bite_tear");
        named2("claymore", "horned_hunter_cleaver", "dread");
        named2("claymore", "twin_vow", "united");
        named2("claymore", "onyx_blade", "weightless");
        named2("sword", "moon_school_sword", "radiant_edge");
        named2("sword", "dancer_blade", "blade_dance");
        named2("sickle", "faded_sun_shotel", "faded_sun", "faded_sun_burst");
        named2("sword", "cursed_blood_blade", "cursed_blood");
        named2("sword", "serpent_spine", "cold_venom", "cold_venom_strike");
        named2("sword", "thorn_vine", "brambles");
        named2("sword", "star_mother_wing", "stardust");
        named2("dagger", "nightblack_knife", "black_flame");
        named2("dagger", "beckoning_blade", "calling", "calling_blades");
        named2("dagger", "blood_sting", "blood_thread");
        named2("dagger", "scorpion_sting", "crimson_rot");
        named2("claw", "beast_paw", "claw_tracks");
        named2("claw", "hound_talons", "hound_dash");
        named2("claw", "hawk_talons", "from_above");
        named2("claw", "red_bear_paw", "bear_roar");
        named2("claw", "venom_hand", "plague_touch", "plague_spread");
        named2("claw", "hand_of_madness", "mad_flame");
        named2("claw", "snake_maw", "snake_bite");
        named2("fist", "joined_dragon", "dragon_breath");
        named2("double_axe", "old_ruler_axe", "ruler_storm");
        named2("double_axe", "dead_knight_axe", "dead_lightning");
        named2("double_axe", "headsman_axe", "execution");
        named2("double_axe", "rusty_anchor", "anchor_drop");
        named2("spear", "blood_imp_fork", "blood_thirst", "blood_thirst_cut");
        named2("spear", "blood_trident", "blood_communion");
        named2("spear", "lava_candlestick", "lava_drops");
        named2("spear", "golden_tree_spear", "golden_boughs");
        named2("spear", "piercer_spear", "palisade");
        named2("glaive", "black_steel_twins", "mirror_strike", "mirror_strike_echo");
        named2("glaive", "captain_standard", "rally");
        named2("glaive", "crimson_pole", "blood_flame");
        named2("glaive", "gargoyle_halberd", "stone_heart");
        named2("glaive", "night_rider_glaive", "night_watch");
        named2("glaive", "moon_halberd", "moon_ripple");
        named2("scythe", "burial_scythe", "grave_mist");
        named2("scythe", "obsidian_edge", "obsidian_shards");
    }

    private static void thirdPack() {
        stave("fire", "brimstone_inferno_staff", "brimstone");
        stave("fire", "magma_crucible_staff", "magma_melt");

        stave("frost", "frostbite_snowflake_staff", "snow_crystals", "snow_crystals_freeze");
        stave("frost", "winter_comet_staff", "ice_comet");
        stave("frost", "aurora_icicle_staff", "aurora");

        stave("arcane", "amethyst_sigil_staff", "amethyst_sigil");
        stave("arcane", "runebound_ether_staff", "ether_runes", "ether_runes_release");
        stave("arcane", "starweaver_crescent_staff", "star_weaving");
        stave("arcane", "ender_eclipse_archstaff", "end_mark");
        stave("arcane", "voidcrystal_obelisk_staff", "void_obelisk");

        stave("healing", "cathedral_halo_staff", "halo");
        stave("healing", "dawnlight_censer_staff", "dawn_incense");
        stave("healing", "seraphim_ankh_staff", "life_ankh");
        stave("healing", "valkyrie_wing_staff", "valkyrie_call");

        stave("water", "abyssal_trident_staff", "abyss_tide");
        stave("water", "maelstrom_conch_staff", "conch_call");
        stave("water", "prismarine_wave_staff", "prismarine_wave");
        stave("water", "tidal_pearl_staff", "pearl_bubble");

        stave("wind", "aeternium_cyclone_staff", "cyclone");
        stave("wind", "tempest_gale_staff", "tailwind");
        stave("wind", "zephyr_feather_staff", "feather_dance");
        stave("wind", "thundercloud_spire_staff", "thundercloud");

        stave("earth", "emerald_geode_staff", "emerald_geode");
        stave("earth", "amber_resin_druid_staff", "amber_trap");
        stave("earth", "ancient_worldroot_staff", "root_guardian");

        stave("blood", "crimson_bloodmoon_staff", "blood_moon");
        stave("blood", "soulfire_necromancer_staff", "soul_shade");
        stave("blood", "obsidian_monolith_staff", "monoliths");

        heavy("hammer", "black_steel_hammer", "dark_quake");
        heavy("hammer", "horned_knight_hammer", "horn_hunt");
        heavy("hammer", "rotten_war_hammer", "scarlet_bloom");
        heavy("hammer", "inferno_crozier", "fire_sermon");
        heavy("hammer", "skull_candlestand", "burning_skulls");
        heavy("hammer", "blood_star_mace", "blood_stars");
        heavy("mace", "rune_breaker_hammer", "rune_break");
        heavy("claw", "night_claws", "night_scratches");
        heavy("claw", "clinging_bone_fist", "bone_grip");
        heavy("fist", "dry_leaf_wraps", "leaf_flow", "leaf_flow_storm");
    }

    private static void stave(String power, String id, String... passives) {
        Weapon.Entry entry = power.equals("healing") ? Weapons.healingStaff(ModTemplate.MOD_ID, id, Equipment.Tier.TIER_5, NAMED_REPAIR)
            : Weapons.damageStaff(ModTemplate.MOD_ID, id, Equipment.Tier.TIER_5, NAMED_REPAIR, powers(power, id));
        entry.spellContainer(SpellContainers.forMagicWeapon());
        for (String passive : passives) {
            entry.withAdditionalSpell(ModTemplate.id(passive).toString());
        }
        entry.withSpellChoices(ModTemplate.MOD_ID + ":weapon/" + id);
        entry.rarity = Rarity.RARE;
        KINDS.put(entry, new Kind(power.equals("healing") ? "heal_staff" : "staff", Equipment.Tier.TIER_5));
        STAVES.add(entry);
    }

    /** What a staff strengthens. Water, wind and earth are schools of More RPG Library: without it only the nearest school of the base game counts. */
    private static List<ResourceLocation> powers(String power, String id) {
        List<ResourceLocation> powers = new ArrayList<>(switch (power) {
            case "fire", "earth" -> List.of(SpellSchools.FIRE.id);
            case "frost", "water" -> List.of(SpellSchools.FROST.id);
            case "blood" -> List.of(SpellSchools.ARCANE.id, SpellSchools.FIRE.id, SpellSchools.FROST.id, SpellSchools.SOUL.id);
            default -> List.of(SpellSchools.ARCANE.id);
        });
        if (id.startsWith("thundercloud")) {
            powers.add(SpellSchools.LIGHTNING.id);
        }
        if (FabricLoader.getInstance().isModLoaded("mrpg_lib")) {
            switch (power) {
                case "water" -> powers.add(ResourceLocation.fromNamespaceAndPath("spell_power", "water"));
                case "wind" -> powers.add(ResourceLocation.fromNamespaceAndPath("spell_power", "air"));
                case "earth" -> powers.add(ResourceLocation.fromNamespaceAndPath("spell_power", "earth"));
                default -> {
                }
            }
        }
        return powers;
    }

    private static void heavy(String type, String id, String... passives) {
        Weapon.Entry entry = entry(type, id, Equipment.Tier.TIER_5, NAMED_REPAIR, passives);
        entry.rarity = Rarity.RARE;
        HEAVY.add(entry);
    }

    private static void series2(int tier, String type, String id, String... passives) {
        NEW_SERIES.add(entry(type, id, tier(tier), repair2(tier), passives));
    }

    private static void named2(String type, String id, String... passives) {
        Weapon.Entry entry = entry(type, id, Equipment.Tier.TIER_5, NAMED_REPAIR, passives);
        entry.rarity = Rarity.RARE;
        NEW_NAMED.add(entry);
    }

    static Supplier<Ingredient> repair2(int tier) {
        return tier < 3 ? () -> Ingredient.of(Items.IRON_INGOT) : () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.VERDANTITE));
    }

    static Equipment.Tier tier(int tier) {
        return switch (tier) {
            case 1 -> Equipment.Tier.TIER_1;
            case 2 -> Equipment.Tier.TIER_2;
            default -> Equipment.Tier.TIER_3;
        };
    }

    private static void series(int tier, String type, String id, String... passives) {
        Supplier<Ingredient> repair = switch (id.substring(0, id.indexOf('_'))) {
            case "grove", "root" -> () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.VERDANTITE));
            case "sunlord" -> () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.SUNBRASS));
            case "waste" -> () -> Ingredient.of(Items.NETHERITE_INGOT);
            default -> () -> Ingredient.of(Items.IRON_INGOT);
        };
        SERIES.add(entry(type, id, tier(tier), repair, passives));
    }

    private static void named(String type, String id, String... passives) {
        Weapon.Entry entry = entry(type, id, Equipment.Tier.TIER_5, NAMED_REPAIR, passives);
        entry.rarity = Rarity.RARE;
        NAMED.add(entry);
    }

    private static Weapon.Entry entry(String type, String id, Equipment.Tier tier, Supplier<Ingredient> repair, String... passives) {
        String mod = ModTemplate.MOD_ID;
        Weapon.Entry entry = switch (type) {
            case "claymore" -> Weapons.claymoreWithSkill(mod, id, tier, repair);
            case "sword" -> Weapons.swordWithSkill(mod, id, tier, repair);
            case "dagger" -> Weapons.daggerWithSkill(mod, id, tier, repair);
            case "claw", "fist" -> Weapons.dagger(mod, id, tier, repair).spellContainer(skill(WeaponSkills.SWIPE));
            case "double_axe" -> Weapons.doubleAxeWithSkill(mod, id, tier, repair);
            case "spear" -> Weapons.spearWithSkill(mod, id, tier, repair);
            case "scythe", "battlestaff" -> Weapons.glaive(mod, id, tier, repair).spellContainer(skill(WeaponSkills.WHIRLWIND));
            case "sickle" -> Weapons.sickleWithSkill(mod, id, tier, repair);
            case "glaive" -> Weapons.glaiveWithSkill(mod, id, tier, repair);
            case "hammer" -> Weapons.hammerWithSkill(mod, id, tier, repair);
            case "mace" -> Weapons.maceWithSkill(mod, id, tier, repair);
            case "staff" -> Weapons.damageStaff(mod, id, tier, repair, schools(id)).spellContainer(SpellContainers.forMagicWeapon());
            case "heal_staff" -> Weapons.healingStaff(mod, id, tier, repair).spellContainer(SpellContainers.forMagicWeapon());
            default -> throw new IllegalArgumentException(type);
        };
        for (String passive : passives) {
            entry.withAdditionalSpell(ModTemplate.id(passive).toString());
        }
        if (type.endsWith("staff") && !type.equals("battlestaff")) {
            entry.withSpellChoices(ModTemplate.MOD_ID + ":weapon/" + id);
        }
        KINDS.put(entry, new Kind(type, tier));
        return entry;
    }

    private static SpellContainer skill(WeaponSkills.Entry skill) {
        return SpellContainers.forMeleeWeapon().withSpellId(skill.id());
    }

    private static List<ResourceLocation> schools(String staff) {
        return switch (staff) {
            case "crystal_staff" -> List.of(SpellSchools.ARCANE.id, SpellSchools.FROST.id);
            case "labyrinth_staff" -> List.of(SpellSchools.ARCANE.id, SpellSchools.FIRE.id);
            default -> List.of(SpellSchools.ARCANE.id, SpellSchools.FIRE.id, SpellSchools.FROST.id);
        };
    }

    private static ResourceKey<CreativeModeTab> tabKey(String id) {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModTemplate.id(id));
    }

    private static void tab(ResourceKey<CreativeModeTab> key, String icon) {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, key, FabricItemGroup.builder()
            .title(Component.translatable("itemGroup.mod_template." + key.location().getPath()))
            .icon(() -> new ItemStack(BuiltInRegistries.ITEM.get(ModTemplate.id(icon))))
            .build());
    }
}

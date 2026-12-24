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
import java.util.List;
import java.util.function.Supplier;

/**
 * The RPG weapons, made the way the RPG Series mods make theirs: Spell Engine weapon entries with the usual tier values, a
 * weapon skill by type and one passive of our own. Six forged series share a passive each; the named weapons have
 * their own and no recipe (the owner hands them out). Names, spells, tags and models come from tools/weapons/weapon_gen.py.
 *
 * <p>Loaded only when Spell Engine is installed - see {@link com.example.mod_template.ModTemplate}.
 */
public final class RpgWeapons {
    /** The forged series, by tier and type. */
    public static final List<Weapon.Entry> SERIES = new ArrayList<>();
    /** The named weapons, by type. */
    public static final List<Weapon.Entry> NAMED = new ArrayList<>();

    public static final ResourceKey<CreativeModeTab> SERIES_TAB = tabKey("rpg_weapon_series");
    public static final ResourceKey<CreativeModeTab> NAMED_TAB = tabKey("rpg_weapon_named");

    private static final ConfigManager<ConfigFile.Equipment> ITEM_CONFIG =
        new ConfigManager<>("weapons", new ConfigFile.Equipment()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();
    private static final ConfigManager<ConfigFile.Effects> EFFECT_CONFIG =
        new ConfigManager<>("weapon_effects", new ConfigFile.Effects()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();

    private RpgWeapons() {
    }

    public static void init() {
        ITEM_CONFIG.refresh();
        EFFECT_CONFIG.refresh();
        WeaponEffects.register(EFFECT_CONFIG.value);
        EFFECT_CONFIG.save();
        WeaponMechanics.init();
        list();
        tab(SERIES_TAB, "ward_greatsword");
        tab(NAMED_TAB, "godsplitter");
        Weapon.register(ITEM_CONFIG.value.weapons, SERIES, SERIES_TAB);
        Weapon.register(ITEM_CONFIG.value.weapons, NAMED, NAMED_TAB);
        ITEM_CONFIG.save();
        if (FabricLoader.getInstance().isModLoaded("shield_api")) {
            RpgShields.init(NAMED_TAB);
        }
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
        named("hammer", "abyssal_maul", "deep_pressure");
        named("hammer", "frostpeak_warhammer", "avalanche");
        named("hammer", "sunbreaker_great_hammer", "solstice");
        named("hammer", "verdant_titan_maul", "titan_sap");
        named("mace", "butchers_flail", "rotten_wounds");
        named("mace", "fire_mace", "furnace_heat", "furnace_ignite");
        named("mace", "mirage_flail", "mirage");
        named("mace", "cinder_censer_mace", "censer_smoke");
        named("mace", "seraph_flanged_mace", "seraph_grace");
        named("mace", "voidstar_morningstar", "falling_star");
    }

    private static void series(int tier, String type, String id, String... passives) {
        Supplier<Ingredient> repair = switch (id.substring(0, id.indexOf('_'))) {
            case "grove", "root" -> () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.VERDANTITE));
            case "sunlord" -> () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.SUNBRASS));
            case "waste" -> () -> Ingredient.of(Items.NETHERITE_INGOT);
            default -> () -> Ingredient.of(Items.IRON_INGOT);
        };
        SERIES.add(entry(type, id, switch (tier) {
            case 1 -> Equipment.Tier.TIER_1;
            case 2 -> Equipment.Tier.TIER_2;
            default -> Equipment.Tier.TIER_3;
        }, repair, passives));
    }

    private static void named(String type, String id, String... passives) {
        Weapon.Entry entry = entry(type, id, Equipment.Tier.TIER_5, () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.DRACONITE)), passives);
        entry.rarity = Rarity.RARE;
        NAMED.add(entry);
    }

    private static Weapon.Entry entry(String type, String id, Equipment.Tier tier, Supplier<Ingredient> repair, String... passives) {
        String mod = ModTemplate.MOD_ID;
        Weapon.Entry entry = switch (type) {
            case "claymore" -> Weapons.claymoreWithSkill(mod, id, tier, repair);
            case "sword" -> Weapons.swordWithSkill(mod, id, tier, repair);
            case "dagger" -> Weapons.daggerWithSkill(mod, id, tier, repair);
            case "claw" -> Weapons.dagger(mod, id, tier, repair).spellContainer(skill(WeaponSkills.SWIPE));
            case "double_axe" -> Weapons.doubleAxeWithSkill(mod, id, tier, repair);
            case "spear" -> Weapons.spearWithSkill(mod, id, tier, repair);
            case "scythe", "battlestaff" -> Weapons.glaive(mod, id, tier, repair).spellContainer(skill(WeaponSkills.WHIRLWIND));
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

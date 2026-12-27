package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.fabric_extras.shield_api.item.CustomShieldItem;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Rarity;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.rpg_series.config.ConfigFile;
import net.spell_engine.rpg_series.item.Equipment;
import net.spell_engine.rpg_series.item.Shield;
import net.spell_engine.rpg_series.item.Shields;
import net.minecraft.core.registries.BuiltInRegistries;
import net.tiny_config.ConfigManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The shields of the third pack: Spell Engine shield entries whose passive answers a block. Six families share a passive each, the
 * named shields have their own. Needs Shield API (inside Paladins and Arsenal). No recipes.
 */
public final class RpgShields {
    public static final List<Shield.Entry> ALL = new ArrayList<>();

    private static final ConfigManager<ConfigFile.Shields> CONFIG =
        new ConfigManager<>("shields", new ConfigFile.Shields()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();

    private RpgShields() {
    }

    static void init() {
        CONFIG.refresh();
        list();
        Shield.register(CONFIG.value.shields, ALL, RpgWeapons.SHIELDS_TAB, CustomShieldItem::new);
        ALL.forEach(e -> ModArms.ALL.add(BuiltInRegistries.ITEM.get(e.id())));
        CONFIG.save();
    }

    private static void list() {
        family(1, "militia_round_shield", "splinters");
        family(1, "militia_scarred_shield", "splinters");
        family(1, "militia_scripture_shield", "splinters");
        family(1, "militia_palisade", "splinters");
        family(1, "militia_tower_shield", "splinters");
        family(2, "mercenary_black_shield", "steady_step");
        family(2, "mercenary_leather_shield", "steady_step");
        family(2, "mercenary_iron_rim_shield", "steady_step");
        family(2, "mercenary_meander_shield", "steady_step");
        family(2, "mercenary_thorn_shield", "steady_step");
        family(2, "crest_candle_shield", "crest_honor");
        family(2, "crest_flame_shield", "crest_honor");
        family(2, "crest_hawk_shield", "crest_honor");
        family(2, "crest_horse_shield", "crest_honor");
        family(3, "knight_beast_shield", "riposte");
        family(3, "knight_azure_shield", "riposte");
        family(3, "knight_eclipse_shield", "riposte");
        family(3, "knight_hawk_shield", "riposte");
        family(3, "knight_cross_kite", "riposte");
        family(3, "knight_twinbird_kite", "riposte");
        family(3, "gilded_brass_shield", "gilded_flash");
        family(3, "gilded_iron_shield", "gilded_flash");
        family(3, "gilded_beast_shield", "gilded_flash");
        family(3, "venom_coil_shield", "coiled_venom");
        family(3, "venom_serpent_folk_shield", "coiled_venom");
        family(3, "venom_serpent_shield", "coiled_venom");
        family(3, "venom_scorpion_shield", "coiled_venom");

        named("briar_greatshield", "iron_briar");
        named("moon_knight_shield", "moon_blades");
        named("horned_bulwark", "horn_charge");
        named("duel_shield", "duel_answer");
        named("dead_sun_greatshield", "soul_sun", "soul_sun_burst");
        named("golden_lion_shield", "lion_roar");
        named("great_turtle_shell", "turtle_shell");
        named("ice_crest_shield", "frost_answer");
        named("red_lion_greatshield", "lion_charge");
        named("night_maw_shield", "night_maw");
        named("silver_mirror_shield", "mirror_light");
        named("smoldering_shield", "ember_crust");
        named("spiral_horn_shield", "spiral_wind");
        named("sun_realm_shield", "sun_blessing");
        named("stone_visage_shield", "stone_breath");
    }

    private static void family(int tier, String id, String passive) {
        Holder<SoundEvent> sound = tier == 1 ? SoundEvents.ARMOR_EQUIP_LEATHER : tier == 2 ? SoundEvents.ARMOR_EQUIP_CHAIN : SoundEvents.ARMOR_EQUIP_IRON;
        ALL.add(Shields.create(ModTemplate.MOD_ID, id, RpgWeapons.tier(tier), RpgWeapons.repair2(tier), List.of(Shields.health(tier + 1f)), sound)
            .spellContainer(container(passive)));
    }

    private static void named(String id, String... passives) {
        ALL.add(Shields.create(ModTemplate.MOD_ID, id, Equipment.Tier.TIER_5, RpgWeapons.NAMED_REPAIR, List.of(Shields.toughness(1f), Shields.health(6f)), SoundEvents.ARMOR_EQUIP_NETHERITE)
            .rarity(Rarity.RARE).spellContainer(container(passives)));
    }

    private static SpellContainer container(String... passives) {
        SpellContainer container = SpellContainers.forRelic(ModTemplate.id(passives[0]));
        for (int i = 1; i < passives.length; i++) {
            container = container.withAdditionalSpell(List.of(ModTemplate.id(passives[i]).toString()));
        }
        return container;
    }
}

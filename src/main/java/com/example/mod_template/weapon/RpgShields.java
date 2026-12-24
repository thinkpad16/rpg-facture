package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import net.fabric_extras.shield_api.item.CustomShieldItem;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.rpg_series.config.ConfigFile;
import net.spell_engine.rpg_series.item.Equipment;
import net.spell_engine.rpg_series.item.Shield;
import net.spell_engine.rpg_series.item.Shields;
import net.tiny_config.ConfigManager;

import java.util.List;

/** The named shields: Spell Engine shield entries with a passive that answers a block. Needs Shield API (inside Paladins and Arsenal). */
public final class RpgShields {
    private static final ConfigManager<ConfigFile.Shields> CONFIG =
        new ConfigManager<>("shields", new ConfigFile.Shields()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();

    public static final List<Shield.Entry> ALL = List.of(
        entry("bloodforged_tower_shield", "blood_oath"),
        entry("glacier_bulwark_shield", "glacier_echo"));

    private RpgShields() {
    }

    static void init(ResourceKey<CreativeModeTab> tab) {
        CONFIG.refresh();
        Shield.register(CONFIG.value.shields, ALL, tab, CustomShieldItem::new);
        CONFIG.save();
    }

    private static Shield.Entry entry(String id, String passive) {
        return Shields.create(ModTemplate.MOD_ID, id, Equipment.Tier.TIER_5, () -> Ingredient.of(ModItems.ingotFor(RpgOreTier.DRACONITE)),
                List.of(Shields.toughness(1f), Shields.health(6f)), SoundEvents.ARMOR_EQUIP_NETHERITE)
            .rarity(Rarity.RARE)
            .spellContainer(SpellContainers.forRelic(ModTemplate.id(passive)));
    }
}

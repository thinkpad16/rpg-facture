package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.fabric_extras.ranged_weapon.api.RangedConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.rpg_series.item.Equipment;
import net.spell_engine.rpg_series.item.RangedWeapon;
import net.spell_engine.rpg_series.item.RangedWeapons;
import net.tiny_config.ConfigManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

/** The short bows of the second pack, made as Archers makes its own. Loaded only when Ranged Weapon API is installed. */
public final class WeaponBows {
    public static final List<RangedWeapon.Entry> SERIES = new ArrayList<>();
    public static final List<RangedWeapon.Entry> NAMED = new ArrayList<>();

    /** config/mod_template/weapon_bows.json */
    public static final class Config {
        public LinkedHashMap<String, RangedConfig> bows = new LinkedHashMap<>();
    }

    private static final ConfigManager<Config> CONFIG =
        new ConfigManager<>("weapon_bows", new Config()).builder().setDirectory(ModTemplate.MOD_ID).sanitize(true).build();

    private WeaponBows() {
    }

    static void init() {
        CONFIG.refresh();
        bow(SERIES, "outlaw_bow", RpgWeapons.tier(1), RpgWeapons.repair2(1), "drill");
        bow(SERIES, "bone_bow", RpgWeapons.tier(3), RpgWeapons.repair2(3), "bone_call");
        bow(NAMED, "red_bough_bow", Equipment.Tier.TIER_5, RpgWeapons.NAMED_REPAIR, "red_leaves");
        RangedWeapon.register(CONFIG.value.bows, SERIES, RpgWeapons.SHIELDS_TAB);
        RangedWeapon.register(CONFIG.value.bows, NAMED, RpgWeapons.SHIELDS_TAB);
        SERIES.forEach(e -> ModArms.ALL.add(BuiltInRegistries.ITEM.get(e.id())));
        NAMED.forEach(e -> ModArms.ALL.add(BuiltInRegistries.ITEM.get(e.id())));
        CONFIG.save();
    }

    private static void bow(List<RangedWeapon.Entry> list, String id, Equipment.Tier tier, Supplier<Ingredient> repair, String passive) {
        RangedWeapon.Entry entry = RangedWeapons.shortBow(ModTemplate.MOD_ID, id, tier, repair)
            .spellContainer(SpellContainers.forRangedWeapon().withSpellId(ModTemplate.id(passive)));
        if (list == NAMED) {
            entry.rarity = Rarity.RARE;
        }
        list.add(entry);
    }
}

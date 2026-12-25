package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.spell_engine.api.spell.summon.SummonedEntities;
import net.spell_engine.api.spell.summon.SummonedEntityConfig;
import net.spell_engine.entity.SummonedEntity;
import net.spell_power.api.SpellSchools;
import net.tiny_config.ConfigManager;

import java.util.LinkedHashMap;
import java.util.Map;

/** The six helpers the third pack's passives call for a few seconds. How each behaves is written in the passive that calls it; their own numbers are in config/mod_template/summoned_entities.json. */
public final class SummonedCreatures {
    public static final class Creature extends SummonedEntity {
        public Creature(EntityType<? extends SummonedEntity> type, Level level) {
            super(type, level);
        }
    }

    public static final Map<String, EntityType<Creature>> ALL = new LinkedHashMap<>();
    private static final SummonedEntityConfig DEFAULTS = new SummonedEntityConfig();

    public static final EntityType<Creature> SPIRIT_LION = creature("spirit_lion", 1.0f, 1.2f, 24, 0.34, 4);
    public static final EntityType<Creature> EMBER_GOLEM = creature("ember_golem", 1.0f, 2.0f, 40, 0.22, 5);
    public static final EntityType<Creature> ROOT_GUARDIAN = creature("root_guardian", 0.9f, 2.1f, 34, 0.24, 5);
    public static final EntityType<Creature> SOUL_SHADE = creature("soul_shade", 0.7f, 1.9f, 20, 0.26, 3);
    public static final EntityType<Creature> VALKYRIE_SPIRIT = creature("valkyrie_spirit", 0.7f, 1.9f, 24, 0.3, 3);
    public static final EntityType<Creature> TIDE_SERPENT = creature("tide_serpent", 1.0f, 2.7f, 30, 0.0, 3);

    private SummonedCreatures() {
    }

    static void init() {
        ConfigManager<SummonedEntityConfig> config = new ConfigManager<>("summoned_entities", DEFAULTS).builder()
            .setDirectory(ModTemplate.MOD_ID).schemaVersion(1).sanitize(true).build();
        config.refresh();
        ALL.forEach((name, type) -> {
            Registry.register(BuiltInRegistries.ENTITY_TYPE, ModTemplate.id(name), type);
            SummonedEntities.registerAttributes(ModTemplate.id(name), type, config.value::entryFor);
        });
    }

    private static EntityType<Creature> creature(String name, float width, float height, double health, double speed, double damage) {
        EntityType<Creature> type = EntityType.Builder.<Creature>of(Creature::new, MobCategory.MISC).sized(width, height).clientTrackingRange(64).updateInterval(3).build(name);
        SummonedEntityConfig.Entry entry = new SummonedEntityConfig.Entry();
        entry.common = new SummonedEntityConfig.CommonAttributes(health, speed, damage);
        for (var school : new net.spell_power.api.SpellSchool[] {SpellSchools.ARCANE, SpellSchools.FIRE, SpellSchools.FROST, SpellSchools.HEALING, SpellSchools.SOUL}) {
            entry.custom.add(new SummonedEntityConfig.CustomAttribute(school.id.toString(), 1));
        }
        DEFAULTS.entries.put(ModTemplate.id(name).toString(), entry);
        ALL.put(name, type);
        return type;
    }
}

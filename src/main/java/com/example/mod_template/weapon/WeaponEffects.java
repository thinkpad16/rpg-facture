package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.spell_engine.api.effect.ActionImpairing;
import net.spell_engine.api.effect.CustomStatusEffect;
import net.spell_engine.api.effect.Effects;
import net.spell_engine.api.effect.EntityActionsAllowed;
import net.spell_engine.api.effect.RemoveOnHit;
import net.spell_engine.api.effect.Synchronized;
import net.spell_engine.api.entity.SpellEngineAttributes;
import net.spell_engine.rpg_series.config.AttributeModifier;
import net.spell_engine.rpg_series.config.ConfigFile;
import net.spell_engine.rpg_series.config.EffectConfig;

import java.util.ArrayList;
import java.util.List;

/** The status effects of the weapon passives. Their numbers are in config/mod_template/weapon_effects.json. */
public final class WeaponEffects {
    public static final List<Effects.Entry> ALL = new ArrayList<>();

    // on enemies
    public static final Effects.Entry INFESTED = bad("infested", 0xC01824);
    public static final Effects.Entry DUSTED = bad("dusted", 0xD8AE74, times(Attributes.MOVEMENT_SPEED, -0.3f), times(Attributes.ATTACK_SPEED, -0.25f));
    public static final Effects.Entry ECLIPSED = bad("eclipsed", 0x5A3C8C, times(Attributes.ATTACK_DAMAGE, -0.2f));
    public static final Effects.Entry CRUSHED = bad("crushed", 0xEFE4C8, times(Attributes.ARMOR, -0.25f));
    public static final Effects.Entry PREY_MARK = bad("prey_mark", 0xFF8A3A, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), 0.15f));
    public static final Effects.Entry BLOOD_HEX = bad("blood_hex", 0x3CE8D8);
    public static final Effects.Entry FROZEN_MOMENT = bad("frozen_moment", 0xE8E4C8, times(Attributes.MOVEMENT_SPEED, -0.9f), times(Attributes.ATTACK_SPEED, -0.7f));
    public static final Effects.Entry SLUMBER = bad("slumber", 0xA8E0DC);
    public static final Effects.Entry CORRODED = bad("corroded", 0x8CE82C, times(Attributes.ARMOR, -0.3f));
    public static final Effects.Entry FESTERING = bad("festering", 0x8CD040, times(SpellEngineAttributes.HEALING_TAKEN.id.toString(), -0.5f));
    // on the wielder and allies
    public static final Effects.Entry ROYAL_DECREE = good("royal_decree", 0xFFD968, times(Attributes.ATTACK_DAMAGE, 0.1f), times(Attributes.MOVEMENT_SPEED, 0.1f));
    public static final Effects.Entry WANDERLUST = good("wanderlust", 0x8FD0FF);
    public static final Effects.Entry SUPERCONDUCTOR = good("superconductor", 0x7FE4FF);
    public static final Effects.Entry KINDLING = good("kindling", 0xFF9A3A);
    public static final Effects.Entry STONESKIN = good("stoneskin", 0xC8C0A8, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.2f));
    public static final Effects.Entry RETRIBUTION = good("retribution", 0x66D8F0);
    public static final Effects.Entry BLOOD_SCENT = good("blood_scent", 0xF0303C, times(Attributes.ATTACK_SPEED, 0.2f));
    public static final Effects.Entry JUNGLE_FURY = good("jungle_fury", 0xE07A30, times(Attributes.ATTACK_SPEED, 0.04f));
    public static final Effects.Entry EMERALD_GUARD = add(new Effects.Entry(ModTemplate.id("emerald_guard"), "", "", new Shield(0x5CE08A),
        new EffectConfig(List.of(new AttributeModifier(name(Attributes.MAX_ABSORPTION), Shield.HEALTH, Operation.ADD_VALUE)))));
    public static final Effects.Entry REBELLION = good("rebellion", 0xE0403A, times(Attributes.ATTACK_SPEED, 0.15f));

    private WeaponEffects() {
    }

    static void register(ConfigFile.Effects config) {
        ActionImpairing.configure(SLUMBER.effect, EntityActionsAllowed.STUN);
        RemoveOnHit.configure(SLUMBER.effect, RemoveOnHit.Trigger.ANY_HIT);
        for (Effects.Entry entry : ALL) {
            Synchronized.configure(entry.effect, true);
        }
        Effects.register(ALL, config.effects);
    }

    private static Effects.Entry bad(String id, int color, AttributeModifier... attributes) {
        return add(new Effects.Entry(ModTemplate.id(id), "", "", new CustomStatusEffect(MobEffectCategory.HARMFUL, color), new EffectConfig(List.of(attributes))));
    }

    private static Effects.Entry good(String id, int color, AttributeModifier... attributes) {
        return add(new Effects.Entry(ModTemplate.id(id), "", "", new CustomStatusEffect(MobEffectCategory.BENEFICIAL, color), new EffectConfig(List.of(attributes))));
    }

    private static Effects.Entry add(Effects.Entry entry) {
        ALL.add(entry);
        return entry;
    }

    private static AttributeModifier times(Holder<Attribute> attribute, float value) {
        return times(name(attribute), value);
    }

    private static AttributeModifier times(String attribute, float value) {
        return new AttributeModifier(attribute, value, Operation.ADD_MULTIPLIED_BASE);
    }

    private static String name(Holder<Attribute> attribute) {
        return attribute.getRegisteredName();
    }

    /** Extra hearts that go away with the effect; the room for them is the effect's own attribute. */
    private static final class Shield extends MobEffect {
        static final float HEALTH = 4f;

        Shield(int color) {
            super(MobEffectCategory.BENEFICIAL, color);
        }

        @Override
        public boolean applyEffectTick(LivingEntity entity, int amplifier) {
            return entity.getAbsorptionAmount() > 0f || entity.level().isClientSide;
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return true;
        }

        @Override
        public void onEffectStarted(LivingEntity entity, int amplifier) {
            super.onEffectStarted(entity, amplifier);
            entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), HEALTH * (1 + amplifier)));
        }
    }
}

package com.example.mod_template.weapon;

import com.example.mod_template.ModTemplate;
import net.fabricmc.loader.api.FabricLoader;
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

    // the second pack: on enemies
    public static final Effects.Entry DREAD = bad("dread", 0xC89A70, times(Attributes.ATTACK_DAMAGE, -0.25f));
    public static final Effects.Entry FADED_SUN = bad("faded_sun", 0x8A80A8);
    public static final Effects.Entry BRAMBLES = bad("brambles", 0x6A8A3A, times(Attributes.MOVEMENT_SPEED, -0.2f));
    public static final Effects.Entry BLACK_FLAME = bad("black_flame", 0x4A3A5A, times(SpellEngineAttributes.HEALING_TAKEN.id.toString(), -1f));
    public static final Effects.Entry MAD_FLAME = bad("mad_flame", 0xFFD028, times(Attributes.ATTACK_DAMAGE, -0.2f));
    public static final Effects.Entry DEATH_TOUCH = bad("death_touch", 0xE8C040, times(Attributes.ATTACK_DAMAGE, -0.15f));
    public static final Effects.Entry GRAVE_CHILL = bad("grave_chill", 0x8AA898, times(Attributes.ATTACK_DAMAGE, -0.2f), times(Attributes.MOVEMENT_SPEED, -0.2f));
    public static final Effects.Entry CRIMSON_ROT = add(new Effects.Entry(ModTemplate.id("crimson_rot"), "", "", new Rot(0xE04A2A), new EffectConfig(List.of())));
    // on the wielder and allies
    public static final Effects.Entry DRILLED = good("drilled", 0xE8C07A, force(0.1f));
    public static final Effects.Entry FEINT = good("feint", 0xBFE8FF, times(Attributes.MOVEMENT_SPEED, 0.2f));
    public static final Effects.Entry HOUND_BITE = good("hound_bite", 0xE03038);
    public static final Effects.Entry UNITED = good("united", 0xFFE9A8, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.15f));
    public static final Effects.Entry RADIANT_EDGE = good("radiant_edge", 0xA8D0FF);
    public static final Effects.Entry CALLING = good("calling", 0xFFF0B0);
    public static final Effects.Entry BEAR_RAGE = good("bear_rage", 0xE84A38, force(0.15f));
    public static final Effects.Entry MIRROR_STRIKE = good("mirror_strike", 0xF0C050);
    public static final Effects.Entry RALLY = good("rally", 0xFF7058, force(0.12f));
    public static final Effects.Entry STONE_HEART = good("stone_heart", 0xB8A080, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.2f));

    // the third pack: on enemies
    public static final Effects.Entry STONE_BREATH = bad("stone_breath", 0xA8B8A0, times(Attributes.MOVEMENT_SPEED, -0.3f), times(Attributes.ATTACK_DAMAGE, -0.3f));
    public static final Effects.Entry SNOW_CRYSTALS = bad("snow_crystals", 0xBCE8FF, times(Attributes.MOVEMENT_SPEED, -0.04f));
    public static final Effects.Entry DEEP_FREEZE = bad("deep_freeze", 0x9CDCFC);
    public static final Effects.Entry END_MARK = bad("end_mark", 0x9A40D8, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), 0.12f));
    public static final Effects.Entry AMBER_TRAP = bad("amber_trap", 0xF8A428);
    public static final Effects.Entry SCARLET_BLOOM = bad("scarlet_bloom", 0xEC5C30, times(SpellEngineAttributes.HEALING_TAKEN.id.toString(), -0.5f));
    public static final Effects.Entry RUNE_BREAK = bad("rune_break", 0xF8D048, times(Attributes.ARMOR, -0.2f));
    public static final Effects.Entry BONE_GRIP = bad("bone_grip", 0xE8DCC0, times(Attributes.MOVEMENT_SPEED, -0.9f));
    // on the wielder and allies
    public static final Effects.Entry STEADY_STEP = good("steady_step", 0xE8C89A, times(Attributes.MOVEMENT_SPEED, 0.15f));
    public static final Effects.Entry CREST_HONOR = good("crest_honor", 0xFFE08A, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.1f));
    public static final Effects.Entry RIPOSTE = good("riposte", 0xCFE4FF);
    public static final Effects.Entry DUEL_ANSWER = good("duel_answer", 0xFFE08A, times(Attributes.ATTACK_SPEED, 0.2f));
    public static final Effects.Entry SOUL_SUN = good("soul_sun", 0xA088E8);
    public static final Effects.Entry TURTLE_SHELL = good("turtle_shell", 0x7CC87A, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.05f));
    public static final Effects.Entry AURORA = good("aurora", 0x7CF0C8, times("spell_power:haste", 0.1f));
    public static final Effects.Entry ETHER_RUNES = good("ether_runes", 0xE08CFF);
    public static final Effects.Entry HALO = good("halo", 0xFFE8A0, times(SpellEngineAttributes.DAMAGE_TAKEN.id.toString(), -0.1f));
    public static final Effects.Entry PEARL_BUBBLE = add(new Effects.Entry(ModTemplate.id("pearl_bubble"), "", "", new Shield(0x8CD0FF),
        new EffectConfig(List.of(new AttributeModifier(name(Attributes.MAX_ABSORPTION), Shield.HEALTH, Operation.ADD_VALUE)))));
    public static final Effects.Entry TAILWIND = good("tailwind", 0xA8F0FF, times(Attributes.MOVEMENT_SPEED, 0.2f));
    public static final Effects.Entry LEAF_FLOW = good("leaf_flow", 0xE8A038, times(Attributes.MOVEMENT_SPEED, 0.03f), times(Attributes.ATTACK_SPEED, 0.03f));

    private WeaponEffects() {
    }

    static void register(ConfigFile.Effects config) {
        ActionImpairing.configure(SLUMBER.effect, EntityActionsAllowed.STUN);
        RemoveOnHit.configure(SLUMBER.effect, RemoveOnHit.Trigger.ANY_HIT);
        ActionImpairing.configure(DEEP_FREEZE.effect, EntityActionsAllowed.STUN);
        ActionImpairing.configure(AMBER_TRAP.effect, EntityActionsAllowed.STUN);
        RemoveOnHit.configure(AMBER_TRAP.effect, RemoveOnHit.Trigger.ANY_HIT);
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

    /** More damage in melee and, where bows have an attribute of their own, with them too. */
    private static AttributeModifier[] force(float value) {
        AttributeModifier melee = times(Attributes.ATTACK_DAMAGE, value);
        return FabricLoader.getInstance().isModLoaded("ranged_weapon_api")
            ? new AttributeModifier[] {melee, times("ranged_weapon:damage", value)} : new AttributeModifier[] {melee};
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

    /** Eats health every second, faster with every stack; leaves the pause between two blows as it was. */
    private static final class Rot extends MobEffect {
        static final float PER_STACK = 0.6f;

        Rot(int color) {
            super(MobEffectCategory.HARMFUL, color);
        }

        @Override
        public boolean applyEffectTick(LivingEntity entity, int amplifier) {
            if (!entity.level().isClientSide) {
                int pause = entity.invulnerableTime;
                entity.invulnerableTime = 0;
                entity.hurt(entity.damageSources().magic(), PER_STACK * (amplifier + 1));
                entity.invulnerableTime = pause;
            }
            return true;
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return duration % 20 == 0;
        }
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

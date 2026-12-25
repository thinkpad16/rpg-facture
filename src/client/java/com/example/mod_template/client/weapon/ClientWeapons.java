package com.example.mod_template.client.weapon;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.weapon.WeaponEffects;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.spell_engine.api.effect.CustomModelStatusEffect;
import net.spell_engine.api.effect.CustomParticleStatusEffect;
import net.spell_engine.api.effect.Effects;
import net.spell_engine.api.effect.EntityTints;
import net.spell_engine.api.effect.GlowingItemStatusEffect;
import net.spell_engine.api.render.BuffParticleSpawner;
import net.spell_engine.api.render.CustomLayers;
import net.spell_engine.api.render.LightEmission;
import net.spell_engine.api.render.ModelFxEffectRenderer;
import net.spell_engine.api.render.OrbitingEffectRenderer;
import net.spell_engine.api.render.StunParticleSpawner;
import net.spell_engine.api.spell.fx.Easing;
import net.spell_engine.api.spell.fx.ModelEffect;
import net.spell_engine.api.spell.fx.ParticleGroup;
import net.spell_engine.api.spell.fx.ParticleGroupBuilder;
import net.spell_engine.client.util.Color;
import net.spell_engine.fx.SpellEngineParticles;

import java.util.List;

/** What the RPG weapons show on the client: particles of their effects and the claws worn on the fist. Only with Spell Engine. */
public final class ClientWeapons {
    /** Claws: a flat icon in slots, a gauntlet in the hand. */
    private static final List<String> CLAWS = List.of("feral_judgement", "scar_of_the_jungle_god", "arena_caestus", "arena_star", "beast_paw", "hound_talons", "hawk_talons",
        "red_bear_paw", "venom_hand", "hand_of_madness", "snake_maw", "joined_dragon");

    private ClientWeapons() {
    }

    public static void init() {
        CreatureRenderer.init();

        // on enemies
        floating(WeaponEffects.SUPERCONDUCTOR, 0x7FE4FF, 0.6f);
        orbiting(WeaponEffects.SUPERCONDUCTOR, "volt", 0.7f, 0.6f);
        floating(WeaponEffects.KINDLING, 0xFF9A3A, 0.6f);
        orbiting(WeaponEffects.KINDLING, "ember", 0.7f, 0.6f);
        floating(WeaponEffects.INFESTED, 0xD0242E, 0.6f);
        tint(WeaponEffects.INFESTED, 0xFFFF9C9C);
        floating(WeaponEffects.DUSTED, 0xD8AE74, 1f);
        tint(WeaponEffects.DUSTED, 0xFFE8CFA0);
        floating(WeaponEffects.ECLIPSED, 0x8A5AC8, 1f);
        tint(WeaponEffects.ECLIPSED, 0xFFA890D0);
        floating(WeaponEffects.BLOOD_HEX, 0x3CE8D8, 0.8f);
        orbiting(WeaponEffects.BLOOD_HEX, "rune", 0.7f, 0.65f);
        floating(WeaponEffects.CORRODED, 0x8CE82C, 1f);
        tint(WeaponEffects.CORRODED, 0xFFC8F090);
        floating(WeaponEffects.FESTERING, 0x8CD040, 0.8f);
        tint(WeaponEffects.FESTERING, 0xFFCCE0A0);
        bursting(WeaponEffects.CRUSHED, 0xEFE4C8);
        bursting(WeaponEffects.PREY_MARK, 0xFF8A3A);
        CustomParticleStatusEffect.register(WeaponEffects.FROZEN_MOMENT.effect, new StunParticleSpawner(SpellEngineParticles.magic_star.id()));
        tint(WeaponEffects.FROZEN_MOMENT, 0xFFC8D4FF);
        CustomParticleStatusEffect.register(WeaponEffects.SLUMBER.effect, new StunParticleSpawner(SpellEngineParticles.magic_star.id()));
        floating(WeaponEffects.HOUND_BITE, 0xE03038, 0.5f);
        orbiting(WeaponEffects.HOUND_BITE, "fang", 0.6f, 0.6f);
        floating(WeaponEffects.DREAD, 0xC89A70, 0.8f);
        tint(WeaponEffects.DREAD, 0xFFC0B0A8);
        floating(WeaponEffects.FADED_SUN, 0x8A80A8, 0.6f);
        orbiting(WeaponEffects.FADED_SUN, "sun", 0.6f, 0.65f);
        floating(WeaponEffects.BRAMBLES, 0x6A8A3A, 0.6f);
        orbiting(WeaponEffects.BRAMBLES, "thorn", 0.7f, 0.55f);
        floating(WeaponEffects.BLACK_FLAME, 0x5A4A78, 1.2f);
        tint(WeaponEffects.BLACK_FLAME, 0xFF9C90B8);
        floating(WeaponEffects.MAD_FLAME, 0xFFD028, 1f);
        tint(WeaponEffects.MAD_FLAME, 0xFFFFE890);
        floating(WeaponEffects.DEATH_TOUCH, 0xE8C040, 0.7f);
        floating(WeaponEffects.GRAVE_CHILL, 0x8AA898, 0.8f);
        tint(WeaponEffects.GRAVE_CHILL, 0xFFB8D8D0);
        floating(WeaponEffects.CRIMSON_ROT, 0xE04A2A, 0.8f);
        tint(WeaponEffects.CRIMSON_ROT, 0xFFFFB098);
        floating(WeaponEffects.STONE_BREATH, 0xA8B8A0, 1f);
        tint(WeaponEffects.STONE_BREATH, 0xFFB8B8AC);
        floating(WeaponEffects.SNOW_CRYSTALS, 0xBCE8FF, 0.4f);
        orbiting(WeaponEffects.SNOW_CRYSTALS, "snow", 0.7f, 0.65f);
        around(WeaponEffects.DEEP_FREEZE, "ice_block", LightEmission.GLOW_TRANSLUCENT, 1.0f, 0.5f);
        floating(WeaponEffects.DEEP_FREEZE, 0xBCE8FF, 0.8f);
        floating(WeaponEffects.END_MARK, 0x9A40D8, 0.8f);
        turning(WeaponEffects.END_MARK, "end_eclipse", LightEmission.GLOW_TRANSLUCENT, 0.5f, 2.5f);
        around(WeaponEffects.AMBER_TRAP, "amber_block", LightEmission.GLOW_TRANSLUCENT, 1.0f, 0.5f);
        floating(WeaponEffects.SCARLET_BLOOM, 0xEC5C30, 0.8f);
        turning(WeaponEffects.SCARLET_BLOOM, "scarlet_mark", LightEmission.GLOW_TRANSLUCENT, 0.8f, 0.05f);
        bursting(WeaponEffects.RUNE_BREAK, 0xF8D048);
        around(WeaponEffects.BONE_GRIP, "bone_hand", LightEmission.NONE, 0.9f, 0.45f);

        // on the wielder and allies
        rising(WeaponEffects.ROYAL_DECREE, 0xFFD968);
        blade(WeaponEffects.ROYAL_DECREE, 0xFFD968, 0.5f);
        rising(WeaponEffects.REBELLION, 0xE0403A);
        rising(WeaponEffects.BLOOD_SCENT, 0xF0303C);
        blade(WeaponEffects.BLOOD_SCENT, 0xF0303C, 0.25f);
        rising(WeaponEffects.JUNGLE_FURY, 0xE07A30);
        blade(WeaponEffects.JUNGLE_FURY, 0xE07A30, 0.12f);
        floating(WeaponEffects.WANDERLUST, 0x8FD0FF, 1f);
        blade(WeaponEffects.WANDERLUST, 0x8FD0FF, 0.6f);
        floating(WeaponEffects.STONESKIN, 0xC8C0A8, 1f);
        orbiting(WeaponEffects.STONESKIN, "stone", 0.7f, 0.75f);
        floating(WeaponEffects.EMERALD_GUARD, 0x5CE08A, 1f);
        around(WeaponEffects.EMERALD_GUARD, "bubble", LightEmission.GLOW_TRANSLUCENT, 1.25f, 0.95f);
        floating(WeaponEffects.RETRIBUTION, 0x66D8F0, 0.6f);
        orbiting(WeaponEffects.RETRIBUTION, "soul", 0.7f, 0.7f);
        rising(WeaponEffects.FEINT, 0xBFE8FF);
        rising(WeaponEffects.DRILLED, 0xE8C07A);
        rising(WeaponEffects.RALLY, 0xFF7058);
        rising(WeaponEffects.BEAR_RAGE, 0xE84A38);
        floating(WeaponEffects.UNITED, 0xFFE9A8, 0.8f);
        floating(WeaponEffects.STONE_HEART, 0xB8A080, 1f);
        orbiting(WeaponEffects.STONE_HEART, "stone", 0.7f, 0.75f);
        floating(WeaponEffects.RADIANT_EDGE, 0xA8D0FF, 1f);
        blade(WeaponEffects.RADIANT_EDGE, 0xA8D0FF, 0.7f);
        floating(WeaponEffects.CALLING, 0xFFF0B0, 1f);
        orbiting(WeaponEffects.CALLING, "blade", 0.7f, 0.75f);
        floating(WeaponEffects.MIRROR_STRIKE, 0xF0C050, 0.5f);
        orbiting(WeaponEffects.MIRROR_STRIKE, "mirror", 0.7f, 0.7f);
        rising(WeaponEffects.STEADY_STEP, 0xE8C89A);
        rising(WeaponEffects.CREST_HONOR, 0xFFE08A);
        rising(WeaponEffects.RIPOSTE, 0xCFE4FF);
        blade(WeaponEffects.RIPOSTE, 0xCFE4FF, 0.7f);
        rising(WeaponEffects.DUEL_ANSWER, 0xFFE08A);
        blade(WeaponEffects.DUEL_ANSWER, 0xFFE08A, 0.5f);
        floating(WeaponEffects.SOUL_SUN, 0xA088E8, 0.4f);
        orbiting(WeaponEffects.SOUL_SUN, "soul", 0.7f, 0.75f);
        floating(WeaponEffects.TURTLE_SHELL, 0x7CC87A, 0.3f);
        orbiting(WeaponEffects.TURTLE_SHELL, "shell", 0.8f, 0.8f);
        floating(WeaponEffects.AURORA, 0x7CF0C8, 0.8f);
        turning(WeaponEffects.AURORA, "aurora_veil", LightEmission.GLOW_TRANSLUCENT, 0.7f, 0.1f);
        floating(WeaponEffects.ETHER_RUNES, 0xE08CFF, 0.4f);
        orbiting(WeaponEffects.ETHER_RUNES, "rune", 0.7f, 0.75f);
        floating(WeaponEffects.HALO, 0xFFE8A0, 0.6f);
        turning(WeaponEffects.HALO, "halo", LightEmission.GLOW, 0.45f, 2.1f);
        floating(WeaponEffects.PEARL_BUBBLE, 0xBCE4FF, 0.5f);
        around(WeaponEffects.PEARL_BUBBLE, "bubble", LightEmission.GLOW_TRANSLUCENT, 1.25f, 0.95f);
        rising(WeaponEffects.TAILWIND, 0xA8F0FF);
        floating(WeaponEffects.LEAF_FLOW, 0xE8A038, 0.3f);
        orbiting(WeaponEffects.LEAF_FLOW, "leaf", 0.7f, 0.7f);

        ModelLoadingPlugin.register(context -> {
            for (String claw : CLAWS) {
                context.addModels(worn(claw));
            }
            context.modifyModelAfterBake().register((model, info) -> {
                ModelResourceLocation id = info.topLevelId();
                if (model == null || id == null || !id.id().getNamespace().equals(ModTemplate.MOD_ID) || !CLAWS.contains(id.id().getPath())
                    || !id.getVariant().equals(ModelResourceLocation.INVENTORY_VARIANT)) {
                    return model;
                }
                return new WornClawModel(model, worn(id.id().getPath()));
            });
        });
    }

    private static ResourceLocation worn(String claw) {
        return ModTemplate.id("item/" + claw + "_worn");
    }

    private static void rising(Effects.Entry effect, int color) {
        particles(effect, ParticleGroupBuilder.magic(SpellEngineParticles.magic_stripe, ParticleGroup.Motion.FLOAT, Color.from(color))
            .batch(b -> b.shape(ParticleGroup.Shape.PIPE).count(0.4f).speed(0.1f, 0.15f).verticalOrigin(0.1f)));
    }

    private static void floating(Effects.Entry effect, int color, float count) {
        particles(effect, ParticleGroupBuilder.magic(SpellEngineParticles.magic_spark, ParticleGroup.Motion.FLOAT, Color.from(color))
            .batch(b -> b.shape(ParticleGroup.Shape.PIPE).count(count).speed(0.08f, 0.14f).verticalOrigin(0.1f)));
    }

    private static void bursting(Effects.Entry effect, int color) {
        particles(effect, ParticleGroupBuilder.magic(SpellEngineParticles.magic_spark, ParticleGroup.Motion.BURST, Color.from(color))
            .batch(b -> b.shape(ParticleGroup.Shape.SPHERE).count(1f).speed(0.4f, 0.5f)));
    }

    /** One small model per stack circles the wearer. */
    private static void orbiting(Effects.Entry effect, String model, float scale, float distance) {
        CustomModelStatusEffect.register(effect.effect, new OrbitingEffectRenderer(
            List.of(new OrbitingEffectRenderer.Model(CustomLayers.spellEffect(LightEmission.GLOW_TRANSLUCENT, true), ModTemplate.id("spell_effect/orbit_" + model))), scale, distance));
    }

    /** A model that swells up around the wearer and stays until the effect ends. */
    private static void around(Effects.Entry effect, String model, LightEmission light, float scale, float height) {
        ModelEffect fx = fx(model, light, scale, 0);
        fx.initial = List.of(lift(height), move(new ModelEffect.Transform(), "scale", -0.7f, -0.7f, -0.7f));
        fx.animations = List.of(animation(5, Easing.EASE_OUT_QUAD, "scale", 0.7f, 0.7f, 0.7f));
        CustomModelStatusEffect.register(effect.effect, new ModelFxEffectRenderer(List.of(fx), ModelFxEffectRenderer.Playback.ONCE).entityScaling(ModelFxEffectRenderer.SizeAxis.HEIGHT, 1.8f));
    }

    /** A model that turns above or below the wearer all the time. */
    private static void turning(Effects.Entry effect, String model, LightEmission light, float scale, float height) {
        ModelEffect fx = fx(model, light, scale, 120);
        fx.initial = List.of(lift(height));
        fx.animations = List.of(animation(120, Easing.LINEAR, "rotate", 0, 360, 0));
        CustomModelStatusEffect.register(effect.effect, new ModelFxEffectRenderer(List.of(fx), ModelFxEffectRenderer.Playback.LOOP).entityScaling(ModelFxEffectRenderer.SizeAxis.HEIGHT, 1.8f));
    }

    private static ModelEffect fx(String model, LightEmission light, float scale, int duration) {
        ModelEffect fx = new ModelEffect();
        fx.model_id = ModTemplate.id("spell_effect/" + model).toString();
        fx.light_emission = light;
        fx.scale = scale;
        fx.duration = duration;
        return fx;
    }

    /** The height of a model's middle over the feet. */
    private static ModelEffect.Transform lift(float height) {
        return move(new ModelEffect.Transform(), "translate", 0, height, 0);
    }

    private static ModelEffect.Animation animation(int end, Easing easing, String operation, float x, float y, float z) {
        ModelEffect.Animation animation = move(new ModelEffect.Animation(), operation, x, y, z);
        animation.end = end;
        animation.easing = easing;
        return animation;
    }

    private static <T extends ModelEffect.Transform> T move(T transform, String operation, float x, float y, float z) {
        transform.operation = operation;
        transform.x = x;
        transform.y = y;
        transform.z = z;
        return transform;
    }

    /** The weapon in the hand shines while the effect lasts. */
    private static void blade(Effects.Entry effect, int color, float opacityPerStack) {
        GlowingItemStatusEffect.register(effect.effect, Color.from(color), opacityPerStack);
    }

    /** The body takes on the colour. */
    private static void tint(Effects.Entry effect, int argb) {
        EntityTints.register(effect.effect, argb);
    }

    private static void particles(Effects.Entry effect, ParticleGroup group) {
        CustomParticleStatusEffect.register(effect.effect, new BuffParticleSpawner(new ParticleGroup[] {group}));
    }
}

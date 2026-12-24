package com.example.mod_template.client.weapon;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.weapon.WeaponEffects;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.spell_engine.api.effect.CustomParticleStatusEffect;
import net.spell_engine.api.effect.Effects;
import net.spell_engine.api.render.BuffParticleSpawner;
import net.spell_engine.api.render.StunParticleSpawner;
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
        rising(WeaponEffects.ROYAL_DECREE, 0xFFD968);
        rising(WeaponEffects.REBELLION, 0xE0403A);
        rising(WeaponEffects.BLOOD_SCENT, 0xF0303C);
        rising(WeaponEffects.JUNGLE_FURY, 0xE07A30);
        floating(WeaponEffects.WANDERLUST, 0x8FD0FF, 1f);
        floating(WeaponEffects.STONESKIN, 0xC8C0A8, 1f);
        floating(WeaponEffects.EMERALD_GUARD, 0x5CE08A, 1f);
        floating(WeaponEffects.SUPERCONDUCTOR, 0x7FE4FF, 0.6f);
        floating(WeaponEffects.KINDLING, 0xFF9A3A, 0.6f);
        floating(WeaponEffects.RETRIBUTION, 0x66D8F0, 0.6f);

        floating(WeaponEffects.INFESTED, 0xD0242E, 0.6f);
        floating(WeaponEffects.DUSTED, 0xD8AE74, 1f);
        floating(WeaponEffects.ECLIPSED, 0x8A5AC8, 1f);
        floating(WeaponEffects.BLOOD_HEX, 0x3CE8D8, 0.8f);
        floating(WeaponEffects.CORRODED, 0x8CE82C, 1f);
        floating(WeaponEffects.FESTERING, 0x8CD040, 0.8f);
        bursting(WeaponEffects.CRUSHED, 0xEFE4C8);
        bursting(WeaponEffects.PREY_MARK, 0xFF8A3A);
        CustomParticleStatusEffect.register(WeaponEffects.FROZEN_MOMENT.effect, new StunParticleSpawner(SpellEngineParticles.magic_star.id()));
        CustomParticleStatusEffect.register(WeaponEffects.SLUMBER.effect, new StunParticleSpawner(SpellEngineParticles.magic_star.id()));

        rising(WeaponEffects.FEINT, 0xBFE8FF);
        rising(WeaponEffects.DRILLED, 0xE8C07A);
        rising(WeaponEffects.RALLY, 0xFF7058);
        rising(WeaponEffects.BEAR_RAGE, 0xE84A38);
        floating(WeaponEffects.UNITED, 0xFFE9A8, 0.8f);
        floating(WeaponEffects.STONE_HEART, 0xB8A080, 1f);
        floating(WeaponEffects.RADIANT_EDGE, 0xA8D0FF, 1f);
        floating(WeaponEffects.CALLING, 0xFFF0B0, 1f);
        floating(WeaponEffects.HOUND_BITE, 0xE03038, 0.5f);
        floating(WeaponEffects.MIRROR_STRIKE, 0xF0C050, 0.5f);
        floating(WeaponEffects.DREAD, 0xC89A70, 0.8f);
        floating(WeaponEffects.FADED_SUN, 0x8A80A8, 0.6f);
        floating(WeaponEffects.BRAMBLES, 0x6A8A3A, 0.6f);
        floating(WeaponEffects.BLACK_FLAME, 0x5A4A78, 1.2f);
        floating(WeaponEffects.MAD_FLAME, 0xFFD028, 1f);
        floating(WeaponEffects.DEATH_TOUCH, 0xE8C040, 0.7f);
        floating(WeaponEffects.GRAVE_CHILL, 0x8AA898, 0.8f);
        floating(WeaponEffects.CRIMSON_ROT, 0xE04A2A, 0.8f);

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

    private static void particles(Effects.Entry effect, ParticleGroup group) {
        CustomParticleStatusEffect.register(effect.effect, new BuffParticleSpawner(new ParticleGroup[] {group}));
    }
}

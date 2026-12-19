package com.example.mod_template.client.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.ProfessionEffects;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

/**
 * The alchemist's own potions (the profession potions and the Grand Elixirs) each drawn as a flask of its own instead of
 * the vanilla bottle. The vanilla potion model is wrapped after it is baked, never replaced: other mods of the pack ship
 * their own {@code potion.json} (Soulslike Weaponry's tonic), and theirs keeps working. A brewed potion has its potion
 * written out as its effects ({@code Alchemy.rewrite}), so it is known by them as well.
 */
final class BrewLooks {

    private static final ModelResourceLocation POTION =
        ModelResourceLocation.inventory(ResourceLocation.withDefaultNamespace("potion"));

    /** The looks, by the potion's path: each has its model {@code mod_template:item/brew/<look>}. */
    static final List<String> LOOKS = List.of("smiths_precision", "thermal_hold", "scorch_ward", "craftsmen_insight",
        "miners_focus", "miners_greed", "herbalists_sight", "harvest_blessing", "jewelers_eye", "chefs_palate",
        "alchemists_clarity", "grand_blacksmith_elixir", "grand_gatherer_elixir", "grand_artisan_elixir");

    private BrewLooks() {
    }

    static void register() {
        ModelLoadingPlugin.register(context -> {
            context.addModels(LOOKS.stream().map(BrewLooks::model).toList());
            context.modifyModelAfterBake().register((model, c) -> {
                if (!POTION.equals(c.topLevelId())) {
                    return model;
                }
                Map<String, BakedModel> looks = new HashMap<>();
                for (String look : LOOKS) {
                    BakedModel baked = c.baker().bake(model(look), c.settings());
                    if (baked != null) {
                        looks.put(look, baked);
                    }
                }
                return looks.isEmpty() ? model : new Wrapped(model, looks);
            });
        });
    }

    static ResourceLocation model(String look) {
        return ModTemplate.id("item/brew/" + look);
    }

    /** Which of our looks a potion has: by its potion, or (brewed at the table) by the effects it was written out as. */
    @Nullable
    static String lookOf(ItemStack stack) {
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc == null) {
            return null;
        }
        if (pc.potion().isPresent()) {
            String own = ours(pc.potion().get());
            if (own != null || pc.customEffects().isEmpty()) {
                return own;
            }
        }
        if (pc.customEffects().isEmpty()) {
            return null;
        }
        Set<ResourceLocation> have = new HashSet<>();
        for (MobEffectInstance e : pc.customEffects()) {
            have.add(id(e.getEffect()));
        }
        for (Holder<Potion> potion : ProfessionEffects.allPotions()) {
            Set<ResourceLocation> want = new HashSet<>();
            for (MobEffectInstance e : potion.value().getEffects()) {
                want.add(id(e.getEffect()));
            }
            if (want.equals(have)) {
                return ours(potion);
            }
        }
        return null;
    }

    @Nullable
    private static String ours(Holder<Potion> potion) {
        ResourceLocation id = potion.unwrapKey().map(ResourceKey::location).orElse(null);
        return id != null && id.getNamespace().equals(ModTemplate.MOD_ID) && LOOKS.contains(id.getPath()) ? id.getPath() : null;
    }

    @Nullable
    private static ResourceLocation id(Holder<MobEffect> effect) {
        return effect.unwrapKey().map(ResourceKey::location).orElse(null);
    }

    /** The vanilla potion model, as it was, but resolving to our flask for one of ours. */
    private static final class Wrapped extends ForwardingBakedModel {
        private final ItemOverrides overrides;

        Wrapped(BakedModel base, Map<String, BakedModel> looks) {
            this.wrapped = base;
            this.overrides = new Overrides(base.getOverrides(), looks);
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private static final class Overrides extends ItemOverrides {
        private final ItemOverrides base;
        private final Map<String, BakedModel> looks;

        Overrides(ItemOverrides base, Map<String, BakedModel> looks) {
            // no overrides of its own: with an empty list the baker and the model are never read
            super(null, null, List.of());
            this.base = base;
            this.looks = looks;
        }

        @Nullable
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity,
                                  int seed) {
            String look = lookOf(stack);
            BakedModel own = look == null ? null : looks.get(look);
            return own != null ? own : base.resolve(model, stack, level, entity, seed);
        }
    }
}

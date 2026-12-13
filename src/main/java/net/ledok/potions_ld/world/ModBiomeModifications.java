package net.ledok.potions_ld.world;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.util.ModTags;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Registers the 3D RPG Vitality Bush worldgen feature and biome-stratified spawns for all 5 wild tiers
 * (preserving {@code potions_ld:vitality_bush_placed} for Tier 1).
 */
public class ModBiomeModifications {
    public static Feature<RpgVitalityConfig> RPG_VITALITY_PATCH;

    private static final ResourceKey<PlacedFeature> VITALITY_BUSH_1_PLACED = placedKey("vitality_bush_placed");
    private static final ResourceKey<PlacedFeature> VITALITY_BUSH_2_PLACED = placedKey("vitality_bush_2_placed");
    private static final ResourceKey<PlacedFeature> VITALITY_BUSH_3_PLACED = placedKey("vitality_bush_3_placed");
    private static final ResourceKey<PlacedFeature> VITALITY_BUSH_4_PLACED = placedKey("vitality_bush_4_placed");
    private static final ResourceKey<PlacedFeature> VITALITY_BUSH_5_PLACED = placedKey("vitality_bush_5_placed");

    public static void initialize() {
        RPG_VITALITY_PATCH = Registry.register(
            BuiltInRegistries.FEATURE,
            ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, "rpg_vitality_patch"),
            new RpgVitalityFeature()
        );

        // Tier I: Dark Forest tag + lush forests & meadows
        BiomeModifications.addFeature(
            BiomeSelectors.tag(ModTags.Biomes.HAS_VITALITY_BUSH).or(
                BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.BIRCH_FOREST, Biomes.MEADOW)
            ),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            VITALITY_BUSH_1_PLACED
        );

        // Tier II: Old-growth taiga, birch forests, swamps & dark forests
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(
                Biomes.DARK_FOREST, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA,
                Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.SWAMP, Biomes.TAIGA
            ),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            VITALITY_BUSH_2_PLACED
        );

        // Tier III: Mystic highlands, cherry groves, old-growth forests & lush caves
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(
                Biomes.DARK_FOREST, Biomes.CHERRY_GROVE, Biomes.MEADOW,
                Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.LUSH_CAVES
            ),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            VITALITY_BUSH_3_PLACED
        );

        // Tier IV: Deep dark woods, mangrove swamps, mushroom fields & lush caves
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(
                Biomes.DARK_FOREST, Biomes.MANGROVE_SWAMP, Biomes.MUSHROOM_FIELDS,
                Biomes.LUSH_CAVES, Biomes.OLD_GROWTH_PINE_TAIGA
            ),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            VITALITY_BUSH_4_PLACED
        );

        // Tier V: Rare deep Overworld caverns (starlight-berry vitality groves)
        BiomeModifications.addFeature(
            BiomeSelectors.foundInOverworld(),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            VITALITY_BUSH_5_PLACED
        );
    }

    private static ResourceKey<PlacedFeature> placedKey(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, name));
    }
}

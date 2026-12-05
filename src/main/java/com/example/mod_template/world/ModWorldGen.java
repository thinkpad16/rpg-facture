package com.example.mod_template.world;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Registers the surface-attached RPG ore cluster feature across all 5 tiers in the Overworld,
 * stratified cleanly by cave depth from upper caverns down to the bedrock layer.
 */
public final class ModWorldGen {

    public static Feature<RpgOreClusterConfig> RPG_ORE_CLUSTER;

    private static final ResourceKey<PlacedFeature> SUNBRASS_OVERWORLD = placedKey("sunbrass_overworld");
    private static final ResourceKey<PlacedFeature> GLACITE_OVERWORLD = placedKey("glacite_overworld");
    private static final ResourceKey<PlacedFeature> VERDANTITE_OVERWORLD = placedKey("verdantite_overworld");
    private static final ResourceKey<PlacedFeature> ASTRALITE_OVERWORLD = placedKey("astralite_overworld");
    private static final ResourceKey<PlacedFeature> DRACONITE_OVERWORLD = placedKey("draconite_overworld");

    private ModWorldGen() { }

    public static void init() {
        RPG_ORE_CLUSTER = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_ore_cluster"),
            new RpgOreClusterFeature()
        );

        // Run in TOP_LAYER_MODIFICATION (the final decoration step) so ALL structures (Trial Chambers,
        // Dungeons, Mineshafts, Strongholds), FLUID_SPRINGS, and VEGETAL_DECORATION (Lush Cave clay/water pools)
        // have already placed before our surface-attached veins validate solid dry cave walls!
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, SUNBRASS_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, GLACITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, VERDANTITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, ASTRALITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, DRACONITE_OVERWORLD);
    }

    private static ResourceKey<PlacedFeature> placedKey(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, ModTemplate.id(name));
    }
}

package com.example.mod_template.world;

import com.example.mod_template.ModTemplate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Registers the 5 surface-attached RPG ore cluster features and the 4 biome-stratified
 * 3D voxel mushroom cluster features in the Overworld, scaled strictly by rarity.
 */
public final class ModWorldGen {

    public static Feature<RpgOreClusterConfig> RPG_ORE_CLUSTER;
    public static Feature<RpgOreClusterConfig> RPG_ORE_NODE;
    public static Feature<RpgOreClusterConfig> RPG_CRYSTAL_CLUSTER;
    public static Feature<RpgHerbConfig> RPG_HERB_PATCH;
    public static Feature<RpgMossConfig> RPG_MOSS_CARPET;
    public static Feature<RpgBambooConfig> RPG_BAMBOO_GROVE;
    public static Feature<RpgResinConfig> RPG_RESIN_SEEP;
    public static Feature<RpgReedConfig> RPG_REED_PATCH;
    public static Feature<RpgLilyConfig> RPG_LILY_PATCH;

    private static final ResourceKey<PlacedFeature> SUNBRASS_OVERWORLD = placedKey("sunbrass_overworld");
    private static final ResourceKey<PlacedFeature> GLACITE_OVERWORLD = placedKey("glacite_overworld");
    private static final ResourceKey<PlacedFeature> VERDANTITE_OVERWORLD = placedKey("verdantite_overworld");
    private static final ResourceKey<PlacedFeature> ASTRALITE_OVERWORLD = placedKey("astralite_overworld");
    private static final ResourceKey<PlacedFeature> DRACONITE_OVERWORLD = placedKey("draconite_overworld");

    private static final ResourceKey<PlacedFeature> SUNBRASS_NODE_OVERWORLD = placedKey("sunbrass_node_overworld");
    private static final ResourceKey<PlacedFeature> GLACITE_NODE_OVERWORLD = placedKey("glacite_node_overworld");
    private static final ResourceKey<PlacedFeature> VERDANTITE_NODE_OVERWORLD = placedKey("verdantite_node_overworld");
    private static final ResourceKey<PlacedFeature> ASTRALITE_NODE_OVERWORLD = placedKey("astralite_node_overworld");
    private static final ResourceKey<PlacedFeature> DRACONITE_NODE_OVERWORLD = placedKey("draconite_node_overworld");

    private static final ResourceKey<PlacedFeature> SUNBRASS_CRYSTAL_OVERWORLD = placedKey("sunbrass_crystal_overworld");
    private static final ResourceKey<PlacedFeature> GLACITE_CRYSTAL_OVERWORLD = placedKey("glacite_crystal_overworld");
    private static final ResourceKey<PlacedFeature> VERDANTITE_CRYSTAL_OVERWORLD = placedKey("verdantite_crystal_overworld");
    private static final ResourceKey<PlacedFeature> ASTRALITE_CRYSTAL_OVERWORLD = placedKey("astralite_crystal_overworld");
    private static final ResourceKey<PlacedFeature> DRACONITE_CRYSTAL_OVERWORLD = placedKey("draconite_crystal_overworld");

    private static final ResourceKey<PlacedFeature> BROWNCAP_HERB = placedKey("browncap_herb");
    private static final ResourceKey<PlacedFeature> SCARLETCAP_HERB = placedKey("scarletcap_herb");
    private static final ResourceKey<PlacedFeature> AMBERMOREL_HERB = placedKey("ambermorel_herb");
    private static final ResourceKey<PlacedFeature> GLOOMSHROOM_HERB = placedKey("gloomshroom_herb");

    private static final ResourceKey<PlacedFeature> SYLVAN_MOSS = placedKey("sylvan_moss");
    private static final ResourceKey<PlacedFeature> MIST_MOSS = placedKey("mist_moss");
    private static final ResourceKey<PlacedFeature> AMBER_MOSS = placedKey("amber_moss");
    private static final ResourceKey<PlacedFeature> STARLIGHT_MOSS = placedKey("starlight_moss");

    private static final ResourceKey<PlacedFeature> JADE_REED = placedKey("jade_reed");
    private static final ResourceKey<PlacedFeature> MIST_BAMBOO = placedKey("mist_bamboo");
    private static final ResourceKey<PlacedFeature> AMBER_CANE = placedKey("amber_cane");
    private static final ResourceKey<PlacedFeature> MOON_BAMBOO = placedKey("moon_bamboo");

    private static final ResourceKey<PlacedFeature> RAW_OAK_SAP = placedKey("raw_oak_sap");
    private static final ResourceKey<PlacedFeature> AMBER_OAK_RESIN = placedKey("amber_oak_resin");
    private static final ResourceKey<PlacedFeature> BLOOD_OAK_RESIN = placedKey("blood_oak_resin");
    private static final ResourceKey<PlacedFeature> ANCIENT_OAK_RESIN = placedKey("ancient_oak_resin");

    private static final ResourceKey<PlacedFeature> RIVER_CATTAIL = placedKey("river_cattail");
    private static final ResourceKey<PlacedFeature> GOLDEN_SEDGE = placedKey("golden_sedge");
    private static final ResourceKey<PlacedFeature> RUSSET_BULRUSH = placedKey("russet_bulrush");
    private static final ResourceKey<PlacedFeature> LANTERN_REED = placedKey("lantern_reed");

    private static final ResourceKey<PlacedFeature> MEADOW_LILY = placedKey("meadow_lily");
    private static final ResourceKey<PlacedFeature> POND_LOTUS = placedKey("pond_lotus");
    private static final ResourceKey<PlacedFeature> GOLDEN_SPATTERDOCK = placedKey("golden_spatterdock");
    private static final ResourceKey<PlacedFeature> MOONDEW_LILY = placedKey("moondew_lily");

    private ModWorldGen() { }

    public static void init() {
        RPG_ORE_CLUSTER = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_ore_cluster"),
            new RpgOreClusterFeature()
        );
        RPG_ORE_NODE = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_ore_node"),
            new RpgOreNodeFeature()
        );
        RPG_CRYSTAL_CLUSTER = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_crystal_cluster"),
            new RpgCrystalClusterFeature()
        );
        RPG_HERB_PATCH = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_herb_patch"),
            new RpgHerbFeature()
        );
        RPG_MOSS_CARPET = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_moss_carpet"),
            new RpgMossFeature()
        );
        RPG_BAMBOO_GROVE = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_bamboo_grove"),
            new RpgBambooFeature()
        );
        RPG_RESIN_SEEP = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_resin_seep"),
            new RpgResinFeature()
        );
        RPG_REED_PATCH = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_reed_patch"),
            new RpgReedFeature()
        );
        RPG_LILY_PATCH = Registry.register(
            BuiltInRegistries.FEATURE,
            ModTemplate.id("rpg_lily_patch"),
            new RpgLilyFeature()
        );

        // 5 RPG Ore Veins + 5 Single-Block Protruding Ore Boulders (run in TOP_LAYER_MODIFICATION after structures & fluids)
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, SUNBRASS_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, GLACITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, VERDANTITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, ASTRALITE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, DRACONITE_OVERWORLD);

        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, SUNBRASS_NODE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, GLACITE_NODE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, VERDANTITE_NODE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, ASTRALITE_NODE_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, DRACONITE_NODE_OVERWORLD);

        // 5 Wild Cave Crystal Clusters + Disguised Crystal Spiders (solo or grouped 1-4)
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, SUNBRASS_CRYSTAL_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, GLACITE_CRYSTAL_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, VERDANTITE_CRYSTAL_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, ASTRALITE_CRYSTAL_OVERWORLD);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.TOP_LAYER_MODIFICATION, DRACONITE_CRYSTAL_OVERWORLD);

        // Natural cave spawns for all 3 crystalline monsters across all 5 ore-depth strata (Y <= 56..-60)
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), net.minecraft.world.entity.MobCategory.MONSTER,
            com.example.mod_template.registry.ModEntities.CRYSTAL_SPIDER, 14, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), net.minecraft.world.entity.MobCategory.MONSTER,
            com.example.mod_template.registry.ModEntities.CRYSTAL_ZOMBIE, 26, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), net.minecraft.world.entity.MobCategory.MONSTER,
            com.example.mod_template.registry.ModEntities.CRYSTAL_SKELETON, 22, 1, 2);

        // 4 3D Voxel Mushroom Clusters stratified by forest/swamp/mycelium/cave biomes & rarity
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.DARK_FOREST, Biomes.MUSHROOM_FIELDS),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            BROWNCAP_HERB
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.DARK_FOREST, Biomes.MUSHROOM_FIELDS, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.SWAMP, Biomes.TAIGA),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            SCARLETCAP_HERB
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.DARK_FOREST, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.WINDSWEPT_FOREST),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            AMBERMOREL_HERB
        );
        BiomeModifications.addFeature(
            BiomeSelectors.foundInOverworld(),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            GLOOMSHROOM_HERB
        );

        // 4 Seamless 3D Moss Tiers stratified by biome & rarity (4 -> 9 -> 18 -> 34)
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.DARK_FOREST, Biomes.MEADOW),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            SYLVAN_MOSS
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.RIVER, Biomes.GROVE),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            MIST_MOSS
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.DARK_FOREST, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.WINDSWEPT_FOREST, Biomes.LUSH_CAVES),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            AMBER_MOSS
        );
        BiomeModifications.addFeature(
            BiomeSelectors.foundInOverworld(),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            STARLIGHT_MOSS
        );

        // 4 Segmented 3D RPG Bamboo / Spirit Cane Groves stratified by biome & rarity (4 -> 9 -> 18 -> 34)
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.BAMBOO_JUNGLE, Biomes.JUNGLE, Biomes.SPARSE_JUNGLE, Biomes.RIVER, Biomes.FOREST),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            JADE_REED
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.RIVER, Biomes.MEADOW),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            MIST_BAMBOO
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.JUNGLE, Biomes.DARK_FOREST, Biomes.SAVANNA_PLATEAU, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            AMBER_CANE
        );
        BiomeModifications.addFeature(
            BiomeSelectors.foundInOverworld(),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            MOON_BAMBOO
        );

        // 4 Dripping Oak Tree Resin Tiers attached to real Oak trunks across Oak-bearing biomes (rarity 4 -> 9 -> 18 -> 34)
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.SWAMP, Biomes.DARK_FOREST, Biomes.WINDSWEPT_FOREST),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            RAW_OAK_SAP
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.SWAMP, Biomes.DARK_FOREST, Biomes.WINDSWEPT_FOREST, Biomes.MEADOW),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            AMBER_OAK_RESIN
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.DARK_FOREST, Biomes.SWAMP, Biomes.FOREST, Biomes.WINDSWEPT_FOREST),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            BLOOD_OAK_RESIN
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.DARK_FOREST, Biomes.FLOWER_FOREST, Biomes.FOREST, Biomes.MEADOW),
            GenerationStep.Decoration.TOP_LAYER_MODIFICATION,
            ANCIENT_OAK_RESIN
        );

        // 4 Wetland Cattail & Reed Tiers along rivers, swamps, shores & shallow water margins (rarity 5 -> 11 -> 20 -> 36)
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.RIVER, Biomes.SWAMP, Biomes.PLAINS, Biomes.FOREST, Biomes.BEACH, Biomes.BIRCH_FOREST),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            RIVER_CATTAIL
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.RIVER, Biomes.SAVANNA, Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.SWAMP),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            GOLDEN_SEDGE
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.DARK_FOREST, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.RIVER),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            RUSSET_BULRUSH
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.LUSH_CAVES, Biomes.DARK_FOREST, Biomes.RIVER),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            LANTERN_REED
        );

        // 4 Floating Water Lily (Кувшинки) Tiers across still ponds, swamps, rivers & lush caves (rarity 5 -> 11 -> 20 -> 36)
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.RIVER, Biomes.PLAINS, Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            MEADOW_LILY
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.RIVER, Biomes.SWAMP, Biomes.JUNGLE, Biomes.SPARSE_JUNGLE, Biomes.FLOWER_FOREST, Biomes.LUSH_CAVES),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            POND_LOTUS
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.DARK_FOREST, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.RIVER),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            GOLDEN_SPATTERDOCK
        );
        BiomeModifications.addFeature(
            BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.LUSH_CAVES, Biomes.DARK_FOREST, Biomes.RIVER),
            GenerationStep.Decoration.VEGETAL_DECORATION,
            MOONDEW_LILY
        );
    }

    private static ResourceKey<PlacedFeature> placedKey(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, ModTemplate.id(name));
    }
}

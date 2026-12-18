package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.RpgBambooBlock;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.forge.ForgeAnvilBlock;
import com.example.mod_template.forge.ForgeHearthBlock;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeToolRackBlock;
import com.example.mod_template.forge.IngotPileBlock;
import com.example.mod_template.forge.QuenchBarrelBlock;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlock;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.jeweler.JewelerTableBlock;
import com.example.mod_template.jeweler.JewelerUpgradeBlock;
import com.example.mod_template.jeweler.JewelerUpgradeKind;
import com.example.mod_template.herb.RpgHerbBlock;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.lily.RpgLilyBlock;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.moss.RpgMossBlock;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.ore.RpgOreBlock;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.reed.RpgReedBlock;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.resin.RpgResinBlock;
import com.example.mod_template.resin.RpgResinTier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ModBlocks {

    private static final Map<RpgOreTier, RpgOreBlock> ORE_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, RpgOreBlock> REGENERATING_ORE_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, RpgOreBlock> NODE_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, RpgOreBlock> REGENERATING_NODE_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, RpgCrystalBlock> CRYSTAL_BLOCKS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgHerbTier, RpgHerbBlock> HERB_BLOCKS = new EnumMap<>(RpgHerbTier.class);
    private static final Map<RpgHerbTier, RpgHerbBlock> REGENERATING_HERB_BLOCKS = new EnumMap<>(RpgHerbTier.class);
    private static final Map<RpgMossTier, RpgMossBlock> MOSS_BLOCKS = new EnumMap<>(RpgMossTier.class);
    private static final Map<RpgMossTier, RpgMossBlock> REGENERATING_MOSS_BLOCKS = new EnumMap<>(RpgMossTier.class);
    private static final Map<RpgBambooTier, RpgBambooBlock> BAMBOO_BLOCKS = new EnumMap<>(RpgBambooTier.class);
    private static final Map<RpgBambooTier, RpgBambooBlock> REGENERATING_BAMBOO_BLOCKS = new EnumMap<>(RpgBambooTier.class);
    private static final Map<RpgResinTier, RpgResinBlock> RESIN_BLOCKS = new EnumMap<>(RpgResinTier.class);
    private static final Map<RpgResinTier, RpgResinBlock> REGENERATING_RESIN_BLOCKS = new EnumMap<>(RpgResinTier.class);
    private static final Map<RpgReedTier, RpgReedBlock> REED_BLOCKS = new EnumMap<>(RpgReedTier.class);
    private static final Map<RpgReedTier, RpgReedBlock> REGENERATING_REED_BLOCKS = new EnumMap<>(RpgReedTier.class);
    private static final Map<RpgLilyTier, RpgLilyBlock> LILY_BLOCKS = new EnumMap<>(RpgLilyTier.class);
    private static final Map<RpgLilyTier, RpgLilyBlock> REGENERATING_LILY_BLOCKS = new EnumMap<>(RpgLilyTier.class);

    public static final RpgOreBlock SUNBRASS_DEPOSIT = registerOre(RpgOreTier.SUNBRASS, false, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock GLACITE_DEPOSIT = registerOre(RpgOreTier.GLACITE, false, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock VERDANTITE_DEPOSIT = registerOre(RpgOreTier.VERDANTITE, false, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock ASTRALITE_DEPOSIT = registerOre(RpgOreTier.ASTRALITE, false, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock DRACONITE_DEPOSIT = registerOre(RpgOreTier.DRACONITE, false, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    // Creative-only regenerating ore nodes (do NOT generate in worldgen; enter cooldown instead of breaking!)
    public static final RpgOreBlock REGENERATING_SUNBRASS_DEPOSIT = registerOre(RpgOreTier.SUNBRASS, true, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock REGENERATING_GLACITE_DEPOSIT = registerOre(RpgOreTier.GLACITE, true, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock REGENERATING_VERDANTITE_DEPOSIT = registerOre(RpgOreTier.VERDANTITE, true, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock REGENERATING_ASTRALITE_DEPOSIT = registerOre(RpgOreTier.ASTRALITE, true, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock REGENERATING_DRACONITE_DEPOSIT = registerOre(RpgOreTier.DRACONITE, true, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    // Single-block 3D protruding boulder/geode ore veins (full cluster + hollowed depleted crater!)
    public static final RpgOreBlock SUNBRASS_NODE = registerOreNode(RpgOreTier.SUNBRASS, false, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock GLACITE_NODE = registerOreNode(RpgOreTier.GLACITE, false, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock VERDANTITE_NODE = registerOreNode(RpgOreTier.VERDANTITE, false, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock ASTRALITE_NODE = registerOreNode(RpgOreTier.ASTRALITE, false, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock DRACONITE_NODE = registerOreNode(RpgOreTier.DRACONITE, false, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    public static final RpgOreBlock REGENERATING_SUNBRASS_NODE = registerOreNode(RpgOreTier.SUNBRASS, true, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final RpgOreBlock REGENERATING_GLACITE_NODE = registerOreNode(RpgOreTier.GLACITE, true, MapColor.COLOR_CYAN, SoundType.AMETHYST_CLUSTER);
    public static final RpgOreBlock REGENERATING_VERDANTITE_NODE = registerOreNode(RpgOreTier.VERDANTITE, true, MapColor.EMERALD, SoundType.DEEPSLATE);
    public static final RpgOreBlock REGENERATING_ASTRALITE_NODE = registerOreNode(RpgOreTier.ASTRALITE, true, MapColor.COLOR_PURPLE, SoundType.AMETHYST);
    public static final RpgOreBlock REGENERATING_DRACONITE_NODE = registerOreNode(RpgOreTier.DRACONITE, true, MapColor.CRIMSON_STEM, SoundType.NETHERITE_BLOCK);

    // 5 Tiered 3D Blockbench Wild Cave Crystal Clusters (solo spire, twin cluster, grand geode)
    public static final RpgCrystalBlock SUNBRASS_CRYSTAL = registerCrystal(RpgOreTier.SUNBRASS, MapColor.COLOR_ORANGE);
    public static final RpgCrystalBlock GLACITE_CRYSTAL = registerCrystal(RpgOreTier.GLACITE, MapColor.COLOR_CYAN);
    public static final RpgCrystalBlock VERDANTITE_CRYSTAL = registerCrystal(RpgOreTier.VERDANTITE, MapColor.EMERALD);
    public static final RpgCrystalBlock ASTRALITE_CRYSTAL = registerCrystal(RpgOreTier.ASTRALITE, MapColor.COLOR_PURPLE);
    public static final RpgCrystalBlock DRACONITE_CRYSTAL = registerCrystal(RpgOreTier.DRACONITE, MapColor.CRIMSON_STEM);

    // 4 Vanilla-Style 3D Voxel Mushroom Clusters (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgHerbBlock BROWNCAP_BUSH = registerHerb(RpgHerbTier.BROWNCAP, false, MapColor.DIRT, SoundType.FUNGUS);
    public static final RpgHerbBlock SCARLETCAP_BUSH = registerHerb(RpgHerbTier.SCARLETCAP, false, MapColor.COLOR_RED, SoundType.FUNGUS);
    public static final RpgHerbBlock AMBERMOREL_BUSH = registerHerb(RpgHerbTier.AMBERMOREL, false, MapColor.GOLD, SoundType.SHROOMLIGHT);
    public static final RpgHerbBlock GLOOMSHROOM_BUSH = registerHerb(RpgHerbTier.GLOOMSHROOM, false, MapColor.COLOR_PURPLE, SoundType.FUNGUS);

    public static final RpgHerbBlock REGENERATING_BROWNCAP_BUSH = registerHerb(RpgHerbTier.BROWNCAP, true, MapColor.DIRT, SoundType.FUNGUS);
    public static final RpgHerbBlock REGENERATING_SCARLETCAP_BUSH = registerHerb(RpgHerbTier.SCARLETCAP, true, MapColor.COLOR_RED, SoundType.FUNGUS);
    public static final RpgHerbBlock REGENERATING_AMBERMOREL_BUSH = registerHerb(RpgHerbTier.AMBERMOREL, true, MapColor.GOLD, SoundType.SHROOMLIGHT);
    public static final RpgHerbBlock REGENERATING_GLOOMSHROOM_BUSH = registerHerb(RpgHerbTier.GLOOMSHROOM, true, MapColor.COLOR_PURPLE, SoundType.FUNGUS);

    // 4 Seamless Multi-Face 3D Moss Tiers (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgMossBlock SYLVAN_MOSS = registerMoss(RpgMossTier.SYLVAN, false, MapColor.PLANT, SoundType.MOSS_CARPET);
    public static final RpgMossBlock MIST_MOSS = registerMoss(RpgMossTier.MIST, false, MapColor.COLOR_LIGHT_GRAY, SoundType.MOSS_CARPET);
    public static final RpgMossBlock AMBER_MOSS = registerMoss(RpgMossTier.AMBER, false, MapColor.COLOR_YELLOW, SoundType.MOSS);
    public static final RpgMossBlock STARLIGHT_MOSS = registerMoss(RpgMossTier.STARLIGHT, false, MapColor.COLOR_CYAN, SoundType.MOSS);

    public static final RpgMossBlock REGENERATING_SYLVAN_MOSS = registerMoss(RpgMossTier.SYLVAN, true, MapColor.PLANT, SoundType.MOSS_CARPET);
    public static final RpgMossBlock REGENERATING_MIST_MOSS = registerMoss(RpgMossTier.MIST, true, MapColor.COLOR_LIGHT_GRAY, SoundType.MOSS_CARPET);
    public static final RpgMossBlock REGENERATING_AMBER_MOSS = registerMoss(RpgMossTier.AMBER, true, MapColor.COLOR_YELLOW, SoundType.MOSS);
    public static final RpgMossBlock REGENERATING_STARLIGHT_MOSS = registerMoss(RpgMossTier.STARLIGHT, true, MapColor.COLOR_CYAN, SoundType.MOSS);

    // 4 Segmented Multi-Block 3D Bamboo / Spirit Cane Tiers (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgBambooBlock JADE_REED = registerBamboo(RpgBambooTier.JADE, false, MapColor.PLANT, SoundType.BAMBOO);
    public static final RpgBambooBlock MIST_BAMBOO = registerBamboo(RpgBambooTier.MIST, false, MapColor.COLOR_LIGHT_GRAY, SoundType.BAMBOO);
    public static final RpgBambooBlock AMBER_CANE = registerBamboo(RpgBambooTier.AMBER, false, MapColor.GOLD, SoundType.BAMBOO_WOOD);
    public static final RpgBambooBlock MOON_BAMBOO = registerBamboo(RpgBambooTier.MOON, false, MapColor.COLOR_BLUE, SoundType.BAMBOO);

    public static final RpgBambooBlock REGENERATING_JADE_REED = registerBamboo(RpgBambooTier.JADE, true, MapColor.PLANT, SoundType.BAMBOO);
    public static final RpgBambooBlock REGENERATING_MIST_BAMBOO = registerBamboo(RpgBambooTier.MIST, true, MapColor.COLOR_LIGHT_GRAY, SoundType.BAMBOO);
    public static final RpgBambooBlock REGENERATING_AMBER_CANE = registerBamboo(RpgBambooTier.AMBER, true, MapColor.GOLD, SoundType.BAMBOO_WOOD);
    public static final RpgBambooBlock REGENERATING_MOON_BAMBOO = registerBamboo(RpgBambooTier.MOON, true, MapColor.COLOR_BLUE, SoundType.BAMBOO);

    // 4 Dripping Oak Tree Resin Tiers (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgResinBlock RAW_OAK_SAP = registerResin(RpgResinTier.RAW_SAP, false, MapColor.WOOD, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock AMBER_OAK_RESIN = registerResin(RpgResinTier.AMBER, false, MapColor.COLOR_ORANGE, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock BLOOD_OAK_RESIN = registerResin(RpgResinTier.BLOOD, false, MapColor.CRIMSON_STEM, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock ANCIENT_OAK_RESIN = registerResin(RpgResinTier.ANCIENT, false, MapColor.GOLD, SoundType.AMETHYST);

    public static final RpgResinBlock REGENERATING_RAW_OAK_SAP = registerResin(RpgResinTier.RAW_SAP, true, MapColor.WOOD, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock REGENERATING_AMBER_OAK_RESIN = registerResin(RpgResinTier.AMBER, true, MapColor.COLOR_ORANGE, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock REGENERATING_BLOOD_OAK_RESIN = registerResin(RpgResinTier.BLOOD, true, MapColor.CRIMSON_STEM, SoundType.HONEY_BLOCK);
    public static final RpgResinBlock REGENERATING_ANCIENT_OAK_RESIN = registerResin(RpgResinTier.ANCIENT, true, MapColor.GOLD, SoundType.AMETHYST);

    // 4 Wetland Cattail & Reed Tiers (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgReedBlock RIVER_CATTAIL = registerReed(RpgReedTier.RIVER_CATTAIL, false, MapColor.PLANT, SoundType.GRASS);
    public static final RpgReedBlock GOLDEN_SEDGE = registerReed(RpgReedTier.GOLDEN_SEDGE, false, MapColor.COLOR_YELLOW, SoundType.GRASS);
    public static final RpgReedBlock RUSSET_BULRUSH = registerReed(RpgReedTier.RUSSET_BULRUSH, false, MapColor.TERRACOTTA_RED, SoundType.MANGROVE_ROOTS);
    public static final RpgReedBlock LANTERN_REED = registerReed(RpgReedTier.LANTERN_REED, false, MapColor.COLOR_GREEN, SoundType.HANGING_ROOTS);

    public static final RpgReedBlock REGENERATING_RIVER_CATTAIL = registerReed(RpgReedTier.RIVER_CATTAIL, true, MapColor.PLANT, SoundType.GRASS);
    public static final RpgReedBlock REGENERATING_GOLDEN_SEDGE = registerReed(RpgReedTier.GOLDEN_SEDGE, true, MapColor.COLOR_YELLOW, SoundType.GRASS);
    public static final RpgReedBlock REGENERATING_RUSSET_BULRUSH = registerReed(RpgReedTier.RUSSET_BULRUSH, true, MapColor.TERRACOTTA_RED, SoundType.MANGROVE_ROOTS);
    public static final RpgReedBlock REGENERATING_LANTERN_REED = registerReed(RpgReedTier.LANTERN_REED, true, MapColor.COLOR_GREEN, SoundType.HANGING_ROOTS);

    // 4 Floating Water Lily (Кувшинки) Tiers (Tier I - Tier IV) + Creative Regenerating Variants
    public static final RpgLilyBlock MEADOW_LILY = registerLily(RpgLilyTier.MEADOW, false, MapColor.PLANT, SoundType.LILY_PAD);
    public static final RpgLilyBlock POND_LOTUS = registerLily(RpgLilyTier.LOTUS, false, MapColor.COLOR_PINK, SoundType.LILY_PAD);
    public static final RpgLilyBlock GOLDEN_SPATTERDOCK = registerLily(RpgLilyTier.SPATTERDOCK, false, MapColor.GOLD, SoundType.LILY_PAD);
    public static final RpgLilyBlock MOONDEW_LILY = registerLily(RpgLilyTier.MOONDEW, false, MapColor.COLOR_CYAN, SoundType.LILY_PAD);

    public static final RpgLilyBlock REGENERATING_MEADOW_LILY = registerLily(RpgLilyTier.MEADOW, true, MapColor.PLANT, SoundType.LILY_PAD);
    public static final RpgLilyBlock REGENERATING_POND_LOTUS = registerLily(RpgLilyTier.LOTUS, true, MapColor.COLOR_PINK, SoundType.LILY_PAD);
    public static final RpgLilyBlock REGENERATING_GOLDEN_SPATTERDOCK = registerLily(RpgLilyTier.SPATTERDOCK, true, MapColor.GOLD, SoundType.LILY_PAD);
    public static final RpgLilyBlock REGENERATING_MOONDEW_LILY = registerLily(RpgLilyTier.MOONDEW, true, MapColor.COLOR_CYAN, SoundType.LILY_PAD);

    // Blacksmith's Forge Anvil workstation (prepared for future forging mechanics)
    public static final ForgeAnvilBlock FORGE_ANVIL = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("forge_anvil"),
        new ForgeAnvilBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .sound(SoundType.ANVIL)
            .strength(5.0f, 1200.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK))
    );

    // Full-fledged 2x2x1 Medieval Blacksmith's Forge Hearth with working bellows & metal heating
    public static final ForgeHearthBlock FORGE_HEARTH = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("forge_hearth"),
        new ForgeHearthBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .sound(SoundType.DEEPSLATE_BRICKS)
            .strength(4.0f, 12.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK)
            .lightLevel(state -> ForgeMetalLogic.lightLevelForStage(state.getValue(ForgeHearthBlock.HEAT_STAGE))))
    );

    // Medieval Blacksmith's Quenching Barrel / Slack Tub for rapid cooling & hardening of red-hot metal
    public static final QuenchBarrelBlock QUENCH_BARREL = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("quench_barrel"),
        new QuenchBarrelBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .sound(SoundType.WOOD)
            .strength(2.5f, 6.0f)
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK))
    );

    // Standing Wrought-Iron Blacksmith's Tool Rack for hanging Forge Hammer & Forge Tongs
    public static final ForgeToolRackBlock FORGE_TOOL_RACK = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("forge_tool_rack"),
        new ForgeToolRackBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .sound(SoundType.ANVIL)
            .strength(3.0f, 8.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK))
    );

    // Placeable 3D floor ingot stack (Shift+RMB with any ingot on a flat solid surface)
    public static final IngotPileBlock INGOT_PILE = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("ingot_pile"),
        new IngotPileBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .sound(SoundType.METAL)
            .strength(0.6f, 4.0f)
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY))
    );

    // Miner's 3D In-World Crucible Smelter (batch-melts 1-8 ores preserving ★★★-★★★★ star quality)
    public static final CrucibleSmelterBlock CRUCIBLE_SMELTER = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("crucible_smelter"),
        new CrucibleSmelterBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.DEEPSLATE)
            .sound(SoundType.DEEPSLATE_BRICKS)
            .strength(4.0f, 12.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK)
            .lightLevel(state -> state.getValue(CrucibleSmelterBlock.LIT) ? 13
                : state.getValue(CrucibleSmelterBlock.MOLTEN) ? 9 : 0))
    );

    // 2-block Medieval Jeweler's Workbench + 3 Floor/Table Upgrades
    public static final JewelerTableBlock JEWELER_TABLE = Registry.register(
        BuiltInRegistries.BLOCK,
        ModTemplate.id("jeweler_table"),
        new JewelerTableBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .sound(SoundType.WOOD)
            .strength(2.5f, 6.0f)
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK))
    );

    public static final JewelerUpgradeBlock JEWELER_MAGNIFIER_UPGRADE = registerJewelerUpgrade(JewelerUpgradeKind.MAGNIFIER);
    public static final JewelerUpgradeBlock JEWELER_SCALE_UPGRADE = registerJewelerUpgrade(JewelerUpgradeKind.SCALE);
    public static final JewelerUpgradeBlock JEWELER_VISE_UPGRADE = registerJewelerUpgrade(JewelerUpgradeKind.VISE);

    private static JewelerUpgradeBlock registerJewelerUpgrade(JewelerUpgradeKind kind) {
        return Registry.register(
            BuiltInRegistries.BLOCK,
            ModTemplate.id(kind.blockId()),
            new JewelerUpgradeBlock(kind, BlockBehaviour.Properties.of()
                .mapColor(MapColor.GOLD)
                .sound(SoundType.METAL)
                .strength(1.5f, 4.0f)
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY))
        );
    }

    private ModBlocks() { }

    private static RpgOreBlock registerOre(RpgOreTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(tier.bruteForceHardness(), 6.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgOreBlock.DEPLETED) ? 4 : tier.lightLevel());
        RpgOreBlock block = new RpgOreBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingDepositBlockId() : tier.depositBlockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_ORE_BLOCKS.put(tier, block);
        } else {
            ORE_BLOCKS.put(tier, block);
        }
        return block;
    }

    private static RpgOreBlock registerOreNode(RpgOreTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(tier.bruteForceHardness(), 6.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgOreBlock.DEPLETED) ? 3 : tier.lightLevel());
        RpgOreBlock block = new RpgOreBlock(tier, regenerating, true, props);
        String id = regenerating ? tier.regeneratingNodeBlockId() : tier.nodeBlockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_NODE_BLOCKS.put(tier, block);
        } else {
            NODE_BLOCKS.put(tier, block);
        }
        return block;
    }

    private static RpgCrystalBlock registerCrystal(RpgOreTier tier, MapColor mapColor) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(SoundType.AMETHYST_CLUSTER)
            .strength(2.4f + tier.ordinal() * 0.45f, 6.0f)
            .requiresCorrectToolForDrops()
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> 4 + state.getValue(RpgCrystalBlock.SIZE) * 2);
        RpgCrystalBlock block = new RpgCrystalBlock(tier, props);
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(tier.id() + "_crystal"), block);
        CRYSTAL_BLOCKS.put(tier, block);
        return block;
    }

    public static RpgCrystalBlock crystalFor(RpgOreTier tier) {
        return CRYSTAL_BLOCKS.get(tier);
    }

    public static Collection<RpgCrystalBlock> allCrystalBlocks() {
        return CRYSTAL_BLOCKS.values();
    }

    public static RpgCrystalBlock[] allCrystalBlockArray() {
        return CRYSTAL_BLOCKS.values().toArray(new RpgCrystalBlock[0]);
    }

    public static RpgOreBlock oreFor(RpgOreTier tier) {
        return ORE_BLOCKS.get(tier);
    }

    public static RpgOreBlock regeneratingOreFor(RpgOreTier tier) {
        return REGENERATING_ORE_BLOCKS.get(tier);
    }

    public static RpgOreBlock oreNodeFor(RpgOreTier tier) {
        return NODE_BLOCKS.get(tier);
    }

    public static RpgOreBlock regeneratingOreNodeFor(RpgOreTier tier) {
        return REGENERATING_NODE_BLOCKS.get(tier);
    }

    public static Collection<RpgOreBlock> allOreBlocks() {
        List<RpgOreBlock> all = new ArrayList<>(
            ORE_BLOCKS.size() + REGENERATING_ORE_BLOCKS.size() + NODE_BLOCKS.size() + REGENERATING_NODE_BLOCKS.size()
        );
        all.addAll(ORE_BLOCKS.values());
        all.addAll(REGENERATING_ORE_BLOCKS.values());
        all.addAll(NODE_BLOCKS.values());
        all.addAll(REGENERATING_NODE_BLOCKS.values());
        return all;
    }

    public static Block[] allOreBlockArray() {
        return allOreBlocks().toArray(Block[]::new);
    }

    private static RpgHerbBlock registerHerb(RpgHerbTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.6f, 0.5f)
            .noCollission()
            .noOcclusion()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgHerbBlock.STAGE) == 2 ? tier.lightLevel() : Math.min(3, tier.lightLevel() / 2));
        RpgHerbBlock block = new RpgHerbBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBushBlockId() : tier.bushBlockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_HERB_BLOCKS.put(tier, block);
        } else {
            HERB_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgHerbBlock herbFor(RpgHerbTier tier) {
        return HERB_BLOCKS.get(tier);
    }

    public static RpgHerbBlock regeneratingHerbFor(RpgHerbTier tier) {
        return REGENERATING_HERB_BLOCKS.get(tier);
    }

    public static Collection<RpgHerbBlock> allHerbBlocks() {
        List<RpgHerbBlock> all = new ArrayList<>(HERB_BLOCKS.size() + REGENERATING_HERB_BLOCKS.size());
        all.addAll(HERB_BLOCKS.values());
        all.addAll(REGENERATING_HERB_BLOCKS.values());
        return all;
    }

    public static Block[] allHerbBlockArray() {
        return allHerbBlocks().toArray(Block[]::new);
    }

    private static RpgMossBlock registerMoss(RpgMossTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.55f, 0.5f)
            .noCollission()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgMossBlock.DEPLETED) ? Math.min(2, tier.lightLevel()) : tier.lightLevel());
        RpgMossBlock block = new RpgMossBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBlockId() : tier.blockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_MOSS_BLOCKS.put(tier, block);
        } else {
            MOSS_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgMossBlock mossFor(RpgMossTier tier) {
        return MOSS_BLOCKS.get(tier);
    }

    public static RpgMossBlock regeneratingMossFor(RpgMossTier tier) {
        return REGENERATING_MOSS_BLOCKS.get(tier);
    }

    public static Collection<RpgMossBlock> allMossBlocks() {
        List<RpgMossBlock> all = new ArrayList<>(MOSS_BLOCKS.size() + REGENERATING_MOSS_BLOCKS.size());
        all.addAll(MOSS_BLOCKS.values());
        all.addAll(REGENERATING_MOSS_BLOCKS.values());
        return all;
    }

    public static Block[] allMossBlockArray() {
        return allMossBlocks().toArray(Block[]::new);
    }

    private static RpgBambooBlock registerBamboo(RpgBambooTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.85f, 1.0f)
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgBambooBlock.DEPLETED) ? Math.min(2, tier.lightLevel()) : tier.lightLevel());
        RpgBambooBlock block = new RpgBambooBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBlockId() : tier.blockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_BAMBOO_BLOCKS.put(tier, block);
        } else {
            BAMBOO_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgBambooBlock bambooFor(RpgBambooTier tier) {
        return BAMBOO_BLOCKS.get(tier);
    }

    public static RpgBambooBlock regeneratingBambooFor(RpgBambooTier tier) {
        return REGENERATING_BAMBOO_BLOCKS.get(tier);
    }

    public static Collection<RpgBambooBlock> allBambooBlocks() {
        List<RpgBambooBlock> all = new ArrayList<>(BAMBOO_BLOCKS.size() + REGENERATING_BAMBOO_BLOCKS.size());
        all.addAll(BAMBOO_BLOCKS.values());
        all.addAll(REGENERATING_BAMBOO_BLOCKS.values());
        return all;
    }

    public static Block[] allBambooBlockArray() {
        return allBambooBlocks().toArray(Block[]::new);
    }

    private static RpgResinBlock registerResin(RpgResinTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.55f, 0.5f)
            .noCollission()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgResinBlock.DEPLETED) ? Math.min(2, tier.lightLevel()) : tier.lightLevel());
        RpgResinBlock block = new RpgResinBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBlockId() : tier.blockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_RESIN_BLOCKS.put(tier, block);
        } else {
            RESIN_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgResinBlock resinFor(RpgResinTier tier) {
        return RESIN_BLOCKS.get(tier);
    }

    public static RpgResinBlock regeneratingResinFor(RpgResinTier tier) {
        return REGENERATING_RESIN_BLOCKS.get(tier);
    }

    public static Collection<RpgResinBlock> allResinBlocks() {
        List<RpgResinBlock> all = new ArrayList<>(RESIN_BLOCKS.size() + REGENERATING_RESIN_BLOCKS.size());
        all.addAll(RESIN_BLOCKS.values());
        all.addAll(REGENERATING_RESIN_BLOCKS.values());
        return all;
    }

    public static Block[] allResinBlockArray() {
        return allResinBlocks().toArray(Block[]::new);
    }

    private static RpgReedBlock registerReed(RpgReedTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.35f, 0.3f)
            .noCollission()
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgReedBlock.DEPLETED) ? Math.min(1, tier.lightLevel()) : tier.lightLevel());
        RpgReedBlock block = new RpgReedBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBlockId() : tier.blockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_REED_BLOCKS.put(tier, block);
        } else {
            REED_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgReedBlock reedFor(RpgReedTier tier) {
        return REED_BLOCKS.get(tier);
    }

    public static RpgReedBlock regeneratingReedFor(RpgReedTier tier) {
        return REGENERATING_REED_BLOCKS.get(tier);
    }

    public static Collection<RpgReedBlock> allReedBlocks() {
        List<RpgReedBlock> all = new ArrayList<>(REED_BLOCKS.size() + REGENERATING_REED_BLOCKS.size());
        all.addAll(REED_BLOCKS.values());
        all.addAll(REGENERATING_REED_BLOCKS.values());
        return all;
    }

    public static Block[] allReedBlockArray() {
        return allReedBlocks().toArray(Block[]::new);
    }

    private static RpgLilyBlock registerLily(RpgLilyTier tier, boolean regenerating, MapColor mapColor, SoundType soundType) {
        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
            .mapColor(mapColor)
            .sound(soundType)
            .strength(0.25f, 0.25f)
            .noOcclusion()
            .dynamicShape()
            .pushReaction(PushReaction.DESTROY)
            .lightLevel(state -> state.getValue(RpgLilyBlock.DEPLETED) ? Math.min(1, tier.lightLevel()) : tier.lightLevel());
        RpgLilyBlock block = new RpgLilyBlock(tier, regenerating, props);
        String id = regenerating ? tier.regeneratingBlockId() : tier.blockId();
        Registry.register(BuiltInRegistries.BLOCK, ModTemplate.id(id), block);
        if (regenerating) {
            REGENERATING_LILY_BLOCKS.put(tier, block);
        } else {
            LILY_BLOCKS.put(tier, block);
        }
        return block;
    }

    public static RpgLilyBlock lilyFor(RpgLilyTier tier) {
        return LILY_BLOCKS.get(tier);
    }

    public static RpgLilyBlock regeneratingLilyFor(RpgLilyTier tier) {
        return REGENERATING_LILY_BLOCKS.get(tier);
    }

    public static Collection<RpgLilyBlock> allLilyBlocks() {
        List<RpgLilyBlock> all = new ArrayList<>(LILY_BLOCKS.size() + REGENERATING_LILY_BLOCKS.size());
        all.addAll(LILY_BLOCKS.values());
        all.addAll(REGENERATING_LILY_BLOCKS.values());
        return all;
    }

    public static Block[] allLilyBlockArray() {
        return allLilyBlocks().toArray(Block[]::new);
    }

    public static void init() {
        ModDecorBlocks.initBlocks();
    }
}

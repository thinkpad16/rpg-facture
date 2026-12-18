package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.bamboo.BambooItem;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.forge.ForgeHammerItem;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.jeweler.JewelerUpgradeItem;
import com.example.mod_template.jeweler.JewelerUpgradeKind;
import com.example.mod_template.herb.HerbItem;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.lily.LilyItem;
import com.example.mod_template.lily.RpgLilyTier;
import com.example.mod_template.moss.MossItem;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.reed.ReedItem;
import com.example.mod_template.reed.RpgReedTier;
import com.example.mod_template.resin.ResinItem;
import com.example.mod_template.resin.RpgResinTier;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ModItems {

    private static final Map<RpgOreTier, BlockItem> DEPOSIT_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, BlockItem> REGENERATING_DEPOSIT_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, BlockItem> NODE_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, BlockItem> REGENERATING_NODE_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, Item> RAW_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, Item> INGOT_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, Item> CORE_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, BlockItem> CRYSTAL_ITEMS = new EnumMap<>(RpgOreTier.class);

    private static final Map<RpgHerbTier, BlockItem> HERB_BUSH_ITEMS = new EnumMap<>(RpgHerbTier.class);
    private static final Map<RpgHerbTier, BlockItem> REGENERATING_HERB_BUSH_ITEMS = new EnumMap<>(RpgHerbTier.class);
    private static final Map<RpgHerbTier, Item> HARVESTED_HERB_ITEMS = new EnumMap<>(RpgHerbTier.class);
    private static final Map<RpgHerbTier, Item> HERB_ESSENCE_ITEMS = new EnumMap<>(RpgHerbTier.class);

    private static final Map<RpgMossTier, BlockItem> MOSS_BLOCK_ITEMS = new EnumMap<>(RpgMossTier.class);
    private static final Map<RpgMossTier, BlockItem> REGENERATING_MOSS_BLOCK_ITEMS = new EnumMap<>(RpgMossTier.class);
    private static final Map<RpgMossTier, Item> MOSS_CLUMP_ITEMS = new EnumMap<>(RpgMossTier.class);
    private static final Map<RpgMossTier, Item> MOSS_ESSENCE_ITEMS = new EnumMap<>(RpgMossTier.class);

    private static final Map<RpgBambooTier, BlockItem> BAMBOO_BLOCK_ITEMS = new EnumMap<>(RpgBambooTier.class);
    private static final Map<RpgBambooTier, BlockItem> REGENERATING_BAMBOO_BLOCK_ITEMS = new EnumMap<>(RpgBambooTier.class);
    private static final Map<RpgBambooTier, Item> BAMBOO_STALK_ITEMS = new EnumMap<>(RpgBambooTier.class);
    private static final Map<RpgBambooTier, Item> BAMBOO_ESSENCE_ITEMS = new EnumMap<>(RpgBambooTier.class);

    private static final Map<RpgResinTier, BlockItem> RESIN_BLOCK_ITEMS = new EnumMap<>(RpgResinTier.class);
    private static final Map<RpgResinTier, BlockItem> REGENERATING_RESIN_BLOCK_ITEMS = new EnumMap<>(RpgResinTier.class);
    private static final Map<RpgResinTier, Item> RESIN_DROP_ITEMS = new EnumMap<>(RpgResinTier.class);
    private static final Map<RpgResinTier, Item> RESIN_ESSENCE_ITEMS = new EnumMap<>(RpgResinTier.class);

    private static final Map<RpgReedTier, BlockItem> REED_BLOCK_ITEMS = new EnumMap<>(RpgReedTier.class);
    private static final Map<RpgReedTier, BlockItem> REGENERATING_REED_BLOCK_ITEMS = new EnumMap<>(RpgReedTier.class);
    private static final Map<RpgReedTier, Item> REED_DROP_ITEMS = new EnumMap<>(RpgReedTier.class);
    private static final Map<RpgReedTier, Item> REED_ESSENCE_ITEMS = new EnumMap<>(RpgReedTier.class);

    private static final Map<RpgLilyTier, BlockItem> LILY_BLOCK_ITEMS = new EnumMap<>(RpgLilyTier.class);
    private static final Map<RpgLilyTier, BlockItem> REGENERATING_LILY_BLOCK_ITEMS = new EnumMap<>(RpgLilyTier.class);
    private static final Map<RpgLilyTier, Item> LILY_DROP_ITEMS = new EnumMap<>(RpgLilyTier.class);
    private static final Map<RpgLilyTier, Item> LILY_ESSENCE_ITEMS = new EnumMap<>(RpgLilyTier.class);

    public static BlockItem FORGE_ANVIL;
    public static BlockItem FORGE_HEARTH;
    public static BlockItem QUENCH_BARREL;
    public static BlockItem FORGE_TOOL_RACK;
    public static BlockItem CRUCIBLE_SMELTER;
    public static Item CRYSTAL_SPIDER_SPAWN_EGG;
    public static Item CRYSTAL_ZOMBIE_SPAWN_EGG;
    public static Item CRYSTAL_SKELETON_SPAWN_EGG;
    public static Item FORGE_TONGS;
    public static Item FORGE_HAMMER;
    public static Item HEAVY_FORGE_HAMMER;
    public static Item FORGE_OIL;
    public static Item FIELD_REPAIR_KIT_1;
    public static Item FIELD_REPAIR_KIT_2;
    public static Item FIELD_REPAIR_KIT_3;
    public static Item FORGE_BLANK;
    public static BlockItem JEWELER_TABLE;
    public static Item JEWELER_MAGNIFIER_UPGRADE;
    public static Item JEWELER_SCALE_UPGRADE;
    public static Item JEWELER_VISE_UPGRADE;
    public static CreativeModeTab RPG_ORES_TAB;
    public static CreativeModeTab RPG_HERBS_TAB;
    public static CreativeModeTab RPG_FORGE_TAB;
    public static CreativeModeTab RPG_JEWELER_TAB;

    private ModItems() { }

    public static void init() {
        for (RpgOreTier tier : RpgOreTier.values()) {
            Rarity rawRarity = rarityFor(tier.tierLevel(), false);
            Rarity coreRarity = rarityFor(tier.tierLevel(), true);

            BlockItem depositItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.depositBlockId()),
                new BlockItem(ModBlocks.oreFor(tier), new Item.Properties().rarity(rawRarity))
            );
            DEPOSIT_ITEMS.put(tier, depositItem);

            BlockItem regenDepositItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingDepositBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingOreFor(tier), new Item.Properties().rarity(coreRarity))
            );
            REGENERATING_DEPOSIT_ITEMS.put(tier, regenDepositItem);

            BlockItem nodeItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.nodeBlockId()),
                new BlockItem(ModBlocks.oreNodeFor(tier), new Item.Properties().rarity(rawRarity))
            );
            NODE_ITEMS.put(tier, nodeItem);

            BlockItem regenNodeItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingNodeBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingOreNodeFor(tier), new Item.Properties().rarity(coreRarity))
            );
            REGENERATING_NODE_ITEMS.put(tier, regenNodeItem);

            Item rawItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.rawItemId()),
                new RpgMineralItem(tier, false, new Item.Properties().rarity(rawRarity))
            );
            RAW_ITEMS.put(tier, rawItem);

            Item coreItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.coreItemId()),
                new RpgMineralItem(tier, true, new Item.Properties().rarity(coreRarity).fireResistant())
            );
            CORE_ITEMS.put(tier, coreItem);

            // the miner's ore smelted into a bar the blacksmith forges (furnace, blast furnace or the forge hearth)
            Item ingot = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.id() + "_ingot"),
                new Item(new Item.Properties().rarity(rawRarity))
            );
            INGOT_ITEMS.put(tier, ingot);

            BlockItem crystalItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.id() + "_crystal"),
                new BlockItem(ModBlocks.crystalFor(tier), new Item.Properties().rarity(coreRarity))
            );
            CRYSTAL_ITEMS.put(tier, crystalItem);
        }

        for (RpgHerbTier tier : RpgHerbTier.values()) {
            Rarity herbRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem bushItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.bushBlockId()),
                new BlockItem(ModBlocks.herbFor(tier), new Item.Properties().rarity(herbRarity))
            );
            HERB_BUSH_ITEMS.put(tier, bushItem);

            BlockItem regenBushItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBushBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingHerbFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_HERB_BUSH_ITEMS.put(tier, regenBushItem);

            Item herbItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.herbItemId()),
                new HerbItem(tier, false, new Item.Properties().rarity(herbRarity))
            );
            HARVESTED_HERB_ITEMS.put(tier, herbItem);

            Item essenceItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.essenceItemId()),
                new HerbItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
            );
            HERB_ESSENCE_ITEMS.put(tier, essenceItem);
        }

        for (RpgMossTier tier : RpgMossTier.values()) {
            Rarity mossRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem mossItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.blockId()),
                new BlockItem(ModBlocks.mossFor(tier), new Item.Properties().rarity(mossRarity))
            );
            MOSS_BLOCK_ITEMS.put(tier, mossItem);

            BlockItem regenMossItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingMossFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_MOSS_BLOCK_ITEMS.put(tier, regenMossItem);

            Item clumpItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.clumpItemId()),
                new MossItem(tier, false, new Item.Properties().rarity(mossRarity))
            );
            MOSS_CLUMP_ITEMS.put(tier, clumpItem);

            if (tier.hasEssenceItem()) {
                Item essenceItem = Registry.register(
                    BuiltInRegistries.ITEM,
                    ModTemplate.id(tier.essenceItemId()),
                    new MossItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
                );
                MOSS_ESSENCE_ITEMS.put(tier, essenceItem);
            }
        }

        for (RpgBambooTier tier : RpgBambooTier.values()) {
            Rarity caneRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem bambooItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.blockId()),
                new BlockItem(ModBlocks.bambooFor(tier), new Item.Properties().rarity(caneRarity))
            );
            BAMBOO_BLOCK_ITEMS.put(tier, bambooItem);

            BlockItem regenBambooItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingBambooFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_BAMBOO_BLOCK_ITEMS.put(tier, regenBambooItem);

            Item stalkItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.stalkItemId()),
                new BambooItem(tier, false, new Item.Properties().rarity(caneRarity))
            );
            BAMBOO_STALK_ITEMS.put(tier, stalkItem);

            if (tier.hasEssenceItem()) {
                Item essenceItem = Registry.register(
                    BuiltInRegistries.ITEM,
                    ModTemplate.id(tier.essenceItemId()),
                    new BambooItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
                );
                BAMBOO_ESSENCE_ITEMS.put(tier, essenceItem);
            }
        }

        for (RpgResinTier tier : RpgResinTier.values()) {
            Rarity dropRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem resinItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.blockId()),
                new BlockItem(ModBlocks.resinFor(tier), new Item.Properties().rarity(dropRarity))
            );
            RESIN_BLOCK_ITEMS.put(tier, resinItem);

            BlockItem regenResinItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingResinFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_RESIN_BLOCK_ITEMS.put(tier, regenResinItem);

            Item dropItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.dropItemId()),
                new ResinItem(tier, false, new Item.Properties().rarity(dropRarity))
            );
            RESIN_DROP_ITEMS.put(tier, dropItem);

            if (tier.hasEssenceItem()) {
                Item essenceItem = Registry.register(
                    BuiltInRegistries.ITEM,
                    ModTemplate.id(tier.essenceItemId()),
                    new ResinItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
                );
                RESIN_ESSENCE_ITEMS.put(tier, essenceItem);
            }
        }

        for (RpgReedTier tier : RpgReedTier.values()) {
            Rarity dropRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem reedItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.blockId()),
                new BlockItem(ModBlocks.reedFor(tier), new Item.Properties().rarity(dropRarity))
            );
            REED_BLOCK_ITEMS.put(tier, reedItem);

            BlockItem regenReedItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBlockId()),
                new RegeneratingDepositItem(ModBlocks.regeneratingReedFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_REED_BLOCK_ITEMS.put(tier, regenReedItem);

            Item dropItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.dropItemId()),
                new ReedItem(tier, false, new Item.Properties().rarity(dropRarity))
            );
            REED_DROP_ITEMS.put(tier, dropItem);

            if (tier.hasEssenceItem()) {
                Item essenceItem = Registry.register(
                    BuiltInRegistries.ITEM,
                    ModTemplate.id(tier.essenceItemId()),
                    new ReedItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
                );
                REED_ESSENCE_ITEMS.put(tier, essenceItem);
            }
        }

        for (RpgLilyTier tier : RpgLilyTier.values()) {
            Rarity dropRarity = rarityFor(tier.tierLevel(), false);
            Rarity essenceRarity = rarityFor(tier.tierLevel(), true);

            BlockItem lilyItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.blockId()),
                new PlaceOnWaterBlockItem(ModBlocks.lilyFor(tier), new Item.Properties().rarity(dropRarity))
            );
            LILY_BLOCK_ITEMS.put(tier, lilyItem);

            BlockItem regenLilyItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.regeneratingBlockId()),
                new RegeneratingWaterlilyItem(ModBlocks.regeneratingLilyFor(tier), new Item.Properties().rarity(essenceRarity))
            );
            REGENERATING_LILY_BLOCK_ITEMS.put(tier, regenLilyItem);

            Item dropItem = Registry.register(
                BuiltInRegistries.ITEM,
                ModTemplate.id(tier.dropItemId()),
                new LilyItem(tier, false, new Item.Properties().rarity(dropRarity))
            );
            LILY_DROP_ITEMS.put(tier, dropItem);

            if (tier.hasEssenceItem()) {
                Item essenceItem = Registry.register(
                    BuiltInRegistries.ITEM,
                    ModTemplate.id(tier.essenceItemId()),
                    new LilyItem(tier, true, new Item.Properties().rarity(essenceRarity).fireResistant())
                );
                LILY_ESSENCE_ITEMS.put(tier, essenceItem);
            }
        }

        FORGE_ANVIL = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_anvil"),
            new BlockItem(ModBlocks.FORGE_ANVIL, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        FORGE_HEARTH = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_hearth"),
            new BlockItem(ModBlocks.FORGE_HEARTH, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        QUENCH_BARREL = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("quench_barrel"),
            new BlockItem(ModBlocks.QUENCH_BARREL, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        FORGE_TOOL_RACK = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_tool_rack"),
            new BlockItem(ModBlocks.FORGE_TOOL_RACK, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        FORGE_TONGS = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_tongs"),
            new ForgeTongsItem(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON))
        );

        FORGE_HAMMER = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_hammer"),
            new ForgeHammerItem(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON), false)
        );

        HEAVY_FORGE_HAMMER = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("heavy_forge_hammer"),
            new ForgeHammerItem(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON), true)
        );

        FORGE_OIL = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_oil"),
            new com.example.mod_template.smith.ForgeOilItem(new Item.Properties().stacksTo(16))
        );

        FIELD_REPAIR_KIT_1 = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("field_repair_kit_1"),
            new com.example.mod_template.smith.FieldRepairKitItem(1, 30, new Item.Properties().stacksTo(16).rarity(Rarity.COMMON))
        );

        FIELD_REPAIR_KIT_2 = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("field_repair_kit_2"),
            new com.example.mod_template.smith.FieldRepairKitItem(2, 50, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
        );

        FIELD_REPAIR_KIT_3 = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("field_repair_kit_3"),
            new com.example.mod_template.smith.FieldRepairKitItem(3, 70, new Item.Properties().stacksTo(16).rarity(Rarity.RARE))
        );

        FORGE_BLANK = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("forge_blank"),
            new com.example.mod_template.smith.ForgeBlankItem(new Item.Properties().stacksTo(1).fireResistant())
        );

        JEWELER_TABLE = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("jeweler_table"),
            new BlockItem(ModBlocks.JEWELER_TABLE, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        JEWELER_MAGNIFIER_UPGRADE = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id(JewelerUpgradeKind.MAGNIFIER.blockId()),
            new JewelerUpgradeItem(JewelerUpgradeKind.MAGNIFIER, ModBlocks.JEWELER_MAGNIFIER_UPGRADE, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
        );

        JEWELER_SCALE_UPGRADE = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id(JewelerUpgradeKind.SCALE.blockId()),
            new JewelerUpgradeItem(JewelerUpgradeKind.SCALE, ModBlocks.JEWELER_SCALE_UPGRADE, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
        );

        JEWELER_VISE_UPGRADE = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id(JewelerUpgradeKind.VISE.blockId()),
            new JewelerUpgradeItem(JewelerUpgradeKind.VISE, ModBlocks.JEWELER_VISE_UPGRADE, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
        );

        CRUCIBLE_SMELTER = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("crucible_smelter"),
            new BlockItem(ModBlocks.CRUCIBLE_SMELTER, new Item.Properties().rarity(Rarity.UNCOMMON))
        );

        CRYSTAL_SPIDER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("crystal_spider_spawn_egg"),
            new net.minecraft.world.item.SpawnEggItem(ModEntities.CRYSTAL_SPIDER, 0xFFFFFF, 0xFFFFFF, new Item.Properties().rarity(Rarity.RARE))
        );

        CRYSTAL_ZOMBIE_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("crystal_zombie_spawn_egg"),
            new net.minecraft.world.item.SpawnEggItem(ModEntities.CRYSTAL_ZOMBIE, 0xFFFFFF, 0xFFFFFF, new Item.Properties().rarity(Rarity.RARE))
        );

        CRYSTAL_SKELETON_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ModTemplate.id("crystal_skeleton_spawn_egg"),
            new net.minecraft.world.item.SpawnEggItem(ModEntities.CRYSTAL_SKELETON, 0xFFFFFF, 0xFFFFFF, new Item.Properties().rarity(Rarity.RARE))
        );

        RPG_ORES_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_ores"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_ores"))
                .icon(() -> new ItemStack(DEPOSIT_ITEMS.get(RpgOreTier.DRACONITE)))
                .displayItems((params, output) -> {
                    output.accept(CRUCIBLE_SMELTER);
                    output.accept(CRYSTAL_SPIDER_SPAWN_EGG);
                    output.accept(CRYSTAL_ZOMBIE_SPAWN_EGG);
                    output.accept(CRYSTAL_SKELETON_SPAWN_EGG);
                    for (RpgOreTier tier : RpgOreTier.values()) {
                        output.accept(DEPOSIT_ITEMS.get(tier));
                        output.accept(REGENERATING_DEPOSIT_ITEMS.get(tier));
                        output.accept(NODE_ITEMS.get(tier));
                        output.accept(REGENERATING_NODE_ITEMS.get(tier));
                        output.accept(RAW_ITEMS.get(tier));
                        output.accept(INGOT_ITEMS.get(tier));
                        output.accept(CORE_ITEMS.get(tier));
                        output.accept(CRYSTAL_ITEMS.get(tier));
                    }
                })
                .build()
        );

        RPG_HERBS_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_herbs"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_herbs"))
                .icon(() -> new ItemStack(HERB_BUSH_ITEMS.get(RpgHerbTier.SCARLETCAP)))
                .displayItems((params, output) -> {
                    for (RpgHerbTier tier : RpgHerbTier.values()) {
                        output.accept(HERB_BUSH_ITEMS.get(tier));
                        output.accept(REGENERATING_HERB_BUSH_ITEMS.get(tier));
                        output.accept(HARVESTED_HERB_ITEMS.get(tier));
                        output.accept(HERB_ESSENCE_ITEMS.get(tier));
                    }
                    for (RpgMossTier tier : RpgMossTier.values()) {
                        output.accept(MOSS_BLOCK_ITEMS.get(tier));
                        output.accept(REGENERATING_MOSS_BLOCK_ITEMS.get(tier));
                        output.accept(MOSS_CLUMP_ITEMS.get(tier));
                        Item mossEssence = MOSS_ESSENCE_ITEMS.get(tier);
                        if (mossEssence != null) {
                            output.accept(mossEssence);
                        }
                    }
                    for (RpgBambooTier tier : RpgBambooTier.values()) {
                        output.accept(BAMBOO_BLOCK_ITEMS.get(tier));
                        output.accept(REGENERATING_BAMBOO_BLOCK_ITEMS.get(tier));
                        output.accept(BAMBOO_STALK_ITEMS.get(tier));
                        Item bambooEssence = BAMBOO_ESSENCE_ITEMS.get(tier);
                        if (bambooEssence != null) {
                            output.accept(bambooEssence);
                        }
                    }
                    for (RpgResinTier tier : RpgResinTier.values()) {
                        output.accept(RESIN_BLOCK_ITEMS.get(tier));
                        output.accept(REGENERATING_RESIN_BLOCK_ITEMS.get(tier));
                        output.accept(RESIN_DROP_ITEMS.get(tier));
                        Item resinEssence = RESIN_ESSENCE_ITEMS.get(tier);
                        if (resinEssence != null) {
                            output.accept(resinEssence);
                        }
                    }
                    for (RpgReedTier tier : RpgReedTier.values()) {
                        output.accept(REED_BLOCK_ITEMS.get(tier));
                        output.accept(REGENERATING_REED_BLOCK_ITEMS.get(tier));
                        output.accept(REED_DROP_ITEMS.get(tier));
                        Item reedEssence = REED_ESSENCE_ITEMS.get(tier);
                        if (reedEssence != null) {
                            output.accept(reedEssence);
                        }
                    }
                    for (RpgLilyTier tier : RpgLilyTier.values()) {
                        output.accept(LILY_BLOCK_ITEMS.get(tier));
                        output.accept(REGENERATING_LILY_BLOCK_ITEMS.get(tier));
                        output.accept(LILY_DROP_ITEMS.get(tier));
                        Item lilyEssence = LILY_ESSENCE_ITEMS.get(tier);
                        if (lilyEssence != null) {
                            output.accept(lilyEssence);
                        }
                    }
                    for (RpgVitalityTier tier : RpgVitalityTier.values()) {
                        output.accept(ItemRegistry.bushFor(tier));
                        output.accept(ItemRegistry.regeneratingBushFor(tier));
                        output.accept(ItemRegistry.herbFor(tier));
                        output.accept(ItemRegistry.seedFor(tier));
                    }
                })
                .build()
        );

        RPG_FORGE_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_forge"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_forge"))
                .icon(() -> new ItemStack(FORGE_ANVIL))
                .displayItems((params, output) -> {
                    output.accept(FORGE_ANVIL);
                    output.accept(FORGE_HEARTH);
                    output.accept(QUENCH_BARREL);
                    output.accept(FORGE_TOOL_RACK);
                    output.accept(FORGE_HAMMER);
                    output.accept(HEAVY_FORGE_HAMMER);
                    output.accept(FORGE_TONGS);
                    output.accept(FORGE_OIL);
                    output.accept(FIELD_REPAIR_KIT_1);
                    output.accept(FIELD_REPAIR_KIT_2);
                    output.accept(FIELD_REPAIR_KIT_3);
                })
                .build()
        );

        RPG_JEWELER_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_jeweler"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_jeweler"))
                .icon(() -> new ItemStack(JEWELER_TABLE))
                .displayItems((params, output) -> {
                    output.accept(JEWELER_TABLE);
                    output.accept(JEWELER_MAGNIFIER_UPGRADE);
                    output.accept(JEWELER_SCALE_UPGRADE);
                    output.accept(JEWELER_VISE_UPGRADE);
                })
                .build()
        );

        ModDecorBlocks.initItems();
    }

    public static BlockItem lilyBlockFor(RpgLilyTier tier) {
        return LILY_BLOCK_ITEMS.get(tier);
    }

    public static BlockItem regeneratingLilyBlockFor(RpgLilyTier tier) {
        return REGENERATING_LILY_BLOCK_ITEMS.get(tier);
    }

    public static Item lilyDropFor(RpgLilyTier tier) {
        return LILY_DROP_ITEMS.get(tier);
    }

    public static Item lilyEssenceFor(RpgLilyTier tier) {
        return LILY_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem reedBlockFor(RpgReedTier tier) {
        return REED_BLOCK_ITEMS.get(tier);
    }

    public static BlockItem regeneratingReedBlockFor(RpgReedTier tier) {
        return REGENERATING_REED_BLOCK_ITEMS.get(tier);
    }

    public static Item reedDropFor(RpgReedTier tier) {
        return REED_DROP_ITEMS.get(tier);
    }

    public static Item reedEssenceFor(RpgReedTier tier) {
        return REED_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem resinBlockFor(RpgResinTier tier) {
        return RESIN_BLOCK_ITEMS.get(tier);
    }

    public static BlockItem regeneratingResinBlockFor(RpgResinTier tier) {
        return REGENERATING_RESIN_BLOCK_ITEMS.get(tier);
    }

    public static Item resinDropFor(RpgResinTier tier) {
        return RESIN_DROP_ITEMS.get(tier);
    }

    public static Item resinEssenceFor(RpgResinTier tier) {
        return RESIN_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem bambooBlockFor(RpgBambooTier tier) {
        return BAMBOO_BLOCK_ITEMS.get(tier);
    }

    public static BlockItem regeneratingBambooBlockFor(RpgBambooTier tier) {
        return REGENERATING_BAMBOO_BLOCK_ITEMS.get(tier);
    }

    public static Item bambooStalkFor(RpgBambooTier tier) {
        return BAMBOO_STALK_ITEMS.get(tier);
    }

    public static Item bambooEssenceFor(RpgBambooTier tier) {
        return BAMBOO_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem mossBlockFor(RpgMossTier tier) {
        return MOSS_BLOCK_ITEMS.get(tier);
    }

    public static BlockItem regeneratingMossBlockFor(RpgMossTier tier) {
        return REGENERATING_MOSS_BLOCK_ITEMS.get(tier);
    }

    public static Item mossClumpFor(RpgMossTier tier) {
        return MOSS_CLUMP_ITEMS.get(tier);
    }

    public static Item mossEssenceFor(RpgMossTier tier) {
        return MOSS_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem herbBushFor(RpgHerbTier tier) {
        return HERB_BUSH_ITEMS.get(tier);
    }

    public static BlockItem regeneratingHerbBushFor(RpgHerbTier tier) {
        return REGENERATING_HERB_BUSH_ITEMS.get(tier);
    }

    public static Item herbFor(RpgHerbTier tier) {
        return HARVESTED_HERB_ITEMS.get(tier);
    }

    public static Item essenceFor(RpgHerbTier tier) {
        return HERB_ESSENCE_ITEMS.get(tier);
    }

    public static BlockItem depositFor(RpgOreTier tier) {
        return DEPOSIT_ITEMS.get(tier);
    }

    public static BlockItem regeneratingDepositFor(RpgOreTier tier) {
        return REGENERATING_DEPOSIT_ITEMS.get(tier);
    }

    public static Item rawFor(RpgOreTier tier) {
        return RAW_ITEMS.get(tier);
    }

    public static Item ingotFor(RpgOreTier tier) {
        return INGOT_ITEMS.get(tier);
    }

    public static Item coreFor(RpgOreTier tier) {
        return CORE_ITEMS.get(tier);
    }

    public static BlockItem crystalFor(RpgOreTier tier) {
        return CRYSTAL_ITEMS.get(tier);
    }

    private static Rarity rarityFor(int tierLevel, boolean isCore) {
        // vanilla look: every item name is plain white, whatever its tier
        return Rarity.COMMON;
    }

    /** Creative-only regenerating water lily item with water-surface placement & enchantment shimmer. */
    private static final class RegeneratingWaterlilyItem extends PlaceOnWaterBlockItem {
        RegeneratingWaterlilyItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }

    /** Creative-only regenerating ore node item with subtle enchantment shimmer. */
    private static final class RegeneratingDepositItem extends BlockItem {
        RegeneratingDepositItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }

    /** Mineral / mastery artifact item with styled RPG tier tooltip. */
    private static final class RpgMineralItem extends Item {
        private final RpgOreTier tier;
        private final boolean isCore;

        RpgMineralItem(RpgOreTier tier, boolean isCore, Properties properties) {
            super(properties);
            this.tier = tier;
            this.isCore = isCore;
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return isCore || super.isFoil(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable(
                isCore ? "tooltip.mod_template.core_tier" : "tooltip.mod_template.raw_tier",
                tier.romanNumeral()
            ).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable(
                isCore ? "tooltip.mod_template.core." + tier.id() : "tooltip.mod_template.raw." + tier.id()
            ).withStyle(ChatFormatting.GRAY));
        }
    }
}

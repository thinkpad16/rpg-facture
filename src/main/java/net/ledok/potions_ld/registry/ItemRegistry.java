package net.ledok.potions_ld.registry;

import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.ledok.potions_ld.items.StationUpgradeItem;
import net.ledok.potions_ld.items.VitalityHerbItem;
import net.ledok.potions_ld.items.VitalitySeedItem;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.Map;

@SuppressWarnings("unused")
public class ItemRegistry {
    private static final Map<RpgVitalityTier, BlockItem> VITALITY_BUSH_ITEMS = new EnumMap<>(RpgVitalityTier.class);
    private static final Map<RpgVitalityTier, BlockItem> REGENERATING_VITALITY_BUSH_ITEMS = new EnumMap<>(RpgVitalityTier.class);
    private static final Map<RpgVitalityTier, Item> VITALITY_HERB_ITEMS = new EnumMap<>(RpgVitalityTier.class);
    private static final Map<RpgVitalityTier, Item> VITALITY_SEED_ITEMS = new EnumMap<>(RpgVitalityTier.class);

    // HEALING POTIONS (Potion Sickness 30 / 37.5 / 45 / 52.5 / 60 s from tier 1 to 5; each drink while sick adds the last
    // number and a level; the stars of the potion never make the sickness longer or stronger)
    public static final Item HEALING_POTION_1 = ItemInit.register(
            new PercentageHealItem(new Item.Properties().stacksTo(8), 0.1f, 10, 600, 50, true),
            "healing_potion_1"
    );
    public static final Item HEALING_POTION_2 = ItemInit.register(
            new PercentageHealItem(new Item.Properties().stacksTo(16), 0.25f, 10, 750, 50, true),
            "healing_potion_2"
    );
    public static final Item HEALING_POTION_3 = ItemInit.register(
            new PercentageHealItem(new Item.Properties().stacksTo(16), 0.35f, 10, 900, 100, true),
            "healing_potion_3"
    );
    public static final Item HEALING_POTION_4 = ItemInit.register(
            new PercentageHealItem(new Item.Properties().stacksTo(16), 0.5f, 9, 1050, 150, true),
            "healing_potion_4"
    );
    public static final Item HEALING_POTION_5 = ItemInit.register(
            new PercentageHealItem(new Item.Properties().stacksTo(16), 0.6f, 13, 1200, 200, true),
            "healing_potion_5"
    );
    public static final Item HEALING_POTION_6 = ItemInit.register(
            // healPercentage: 100%, useTimeTicks: 0.15s, sicknessTicks: 10m (potion sickness like V; all healing potions share a 30 s cooldown)
            new PercentageHealItem(new Item.Properties().stacksTo(1), 1f, 3, 12000, 600, true),
            "healing_potion_6"
    );

    // 3D Wild Vitality Bush BlockItems
    public static final BlockItem VITALITY_BUSH_1 = registerBushItem(RpgVitalityTier.TIER_1, false);
    public static final BlockItem VITALITY_BUSH_2 = registerBushItem(RpgVitalityTier.TIER_2, false);
    public static final BlockItem VITALITY_BUSH_3 = registerBushItem(RpgVitalityTier.TIER_3, false);
    public static final BlockItem VITALITY_BUSH_4 = registerBushItem(RpgVitalityTier.TIER_4, false);
    public static final BlockItem VITALITY_BUSH_5 = registerBushItem(RpgVitalityTier.TIER_5, false);

    // 3D Creative-Only Infinite Regenerating Vitality Bush BlockItems
    public static final BlockItem REGENERATING_VITALITY_BUSH_1 = registerBushItem(RpgVitalityTier.TIER_1, true);
    public static final BlockItem REGENERATING_VITALITY_BUSH_2 = registerBushItem(RpgVitalityTier.TIER_2, true);
    public static final BlockItem REGENERATING_VITALITY_BUSH_3 = registerBushItem(RpgVitalityTier.TIER_3, true);
    public static final BlockItem REGENERATING_VITALITY_BUSH_4 = registerBushItem(RpgVitalityTier.TIER_4, true);
    public static final BlockItem REGENERATING_VITALITY_BUSH_5 = registerBushItem(RpgVitalityTier.TIER_5, true);

    // Tier 1 - 5 Harvested Vitality Fruits/Herbs & Rare Vitality Seeds
    public static final Item VITALITY_SEED_1 = registerSeedItem(RpgVitalityTier.TIER_1);
    public static final Item VITALITY_HERB_1 = registerHerbItem(RpgVitalityTier.TIER_1);

    public static final Item VITALITY_SEED_2 = registerSeedItem(RpgVitalityTier.TIER_2);
    public static final Item VITALITY_HERB_2 = registerHerbItem(RpgVitalityTier.TIER_2);

    public static final Item VITALITY_SEED_3 = registerSeedItem(RpgVitalityTier.TIER_3);
    public static final Item VITALITY_HERB_3 = registerHerbItem(RpgVitalityTier.TIER_3);

    public static final Item VITALITY_SEED_4 = registerSeedItem(RpgVitalityTier.TIER_4);
    public static final Item VITALITY_HERB_4 = registerHerbItem(RpgVitalityTier.TIER_4);

    public static final Item VITALITY_SEED_5 = registerSeedItem(RpgVitalityTier.TIER_5);
    public static final Item VITALITY_HERB_5 = registerHerbItem(RpgVitalityTier.TIER_5);

    // Upgrades (placeable on floor & slottable into Alchemy Table!)
    public static final Item SPEED_UPGRADE = ItemInit.register(
            new StationUpgradeItem(BlockRegistry.SPEED_UPGRADE, new Item.Properties().stacksTo(1)),
            "speed_upgrade"
    );
    public static final Item EFFICIENCY_UPGRADE = ItemInit.register(
            new StationUpgradeItem(BlockRegistry.EFFICIENCY_UPGRADE, new Item.Properties().stacksTo(1)),
            "efficiency_upgrade"
    );
    public static final Item FORTUNE_UPGRADE = ItemInit.register(
            new StationUpgradeItem(BlockRegistry.FORTUNE_UPGRADE, new Item.Properties().stacksTo(1)),
            "fortune_upgrade"
    );

    private static BlockItem registerBushItem(RpgVitalityTier tier, boolean regenerating) {
        Rarity rarity = rarityFor(tier.tierLevel(), regenerating);
        Block block = regenerating ? BlockRegistry.regeneratingBushFor(tier) : BlockRegistry.bushFor(tier);
        String id = regenerating ? tier.regeneratingBushBlockId() : tier.bushBlockId();
        BlockItem item = regenerating
            ? new RegeneratingVitalityBushItem(block, new Item.Properties().rarity(rarity))
            : new BlockItem(block, new Item.Properties().rarity(rarity));
        BlockItem registered = (BlockItem) ItemInit.register(item, id);
        if (regenerating) {
            REGENERATING_VITALITY_BUSH_ITEMS.put(tier, registered);
        } else {
            VITALITY_BUSH_ITEMS.put(tier, registered);
        }
        return registered;
    }

    private static Item registerHerbItem(RpgVitalityTier tier) {
        Rarity rarity = rarityFor(tier.tierLevel(), false);
        Item registered = ItemInit.register(
            new VitalityHerbItem(tier, new Item.Properties().rarity(rarity)),
            tier.herbItemId()
        );
        VITALITY_HERB_ITEMS.put(tier, registered);
        return registered;
    }

    private static Item registerSeedItem(RpgVitalityTier tier) {
        Rarity rarity = rarityFor(tier.tierLevel(), true);
        Item registered = ItemInit.register(
            new VitalitySeedItem(tier, BlockRegistry.bushFor(tier), new Item.Properties().rarity(rarity)),
            tier.seedItemId()
        );
        VITALITY_SEED_ITEMS.put(tier, registered);
        return registered;
    }

    private static Rarity rarityFor(int tierLevel, boolean rare) {
        // vanilla look: every item name is plain white, whatever its tier
        return Rarity.COMMON;
    }

    public static BlockItem bushFor(RpgVitalityTier tier) {
        return VITALITY_BUSH_ITEMS.get(tier);
    }

    public static BlockItem regeneratingBushFor(RpgVitalityTier tier) {
        return REGENERATING_VITALITY_BUSH_ITEMS.get(tier);
    }

    public static Item herbFor(RpgVitalityTier tier) {
        return VITALITY_HERB_ITEMS.get(tier);
    }

    public static Item seedFor(RpgVitalityTier tier) {
        return VITALITY_SEED_ITEMS.get(tier);
    }

    private static final class RegeneratingVitalityBushItem extends BlockItem {
        RegeneratingVitalityBushItem(Block block, Properties properties) {
            super(block, properties);
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return true;
        }
    }

    public static class ItemInit {
        public static Item register(Item item, String id) {
            ResourceLocation itemID = ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, id);
            return Registry.register(BuiltInRegistries.ITEM, itemID, item);
        }
    }

    public static void initialize() {
    }
}

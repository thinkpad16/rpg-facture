package com.example.mod_template.registry;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.ore.RpgOreTier;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ModItems {

    private static final Map<RpgOreTier, BlockItem> DEPOSIT_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, BlockItem> REGENERATING_DEPOSIT_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, Item> RAW_ITEMS = new EnumMap<>(RpgOreTier.class);
    private static final Map<RpgOreTier, Item> CORE_ITEMS = new EnumMap<>(RpgOreTier.class);

    public static CreativeModeTab RPG_ORES_TAB;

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
        }

        RPG_ORES_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            ModTemplate.id("rpg_ores"),
            FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.mod_template.rpg_ores"))
                .icon(() -> new ItemStack(DEPOSIT_ITEMS.get(RpgOreTier.DRACONITE)))
                .displayItems((params, output) -> {
                    for (RpgOreTier tier : RpgOreTier.values()) {
                        output.accept(DEPOSIT_ITEMS.get(tier));
                        output.accept(REGENERATING_DEPOSIT_ITEMS.get(tier));
                        output.accept(RAW_ITEMS.get(tier));
                        output.accept(CORE_ITEMS.get(tier));
                    }
                })
                .build()
        );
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

    public static Item coreFor(RpgOreTier tier) {
        return CORE_ITEMS.get(tier);
    }

    private static Rarity rarityFor(int tierLevel, boolean isCore) {
        if (isCore) {
            return switch (tierLevel) {
                case 1, 2 -> Rarity.UNCOMMON;
                case 3, 4 -> Rarity.RARE;
                default -> Rarity.EPIC;
            };
        }
        return switch (tierLevel) {
            case 1, 2 -> Rarity.COMMON;
            case 3, 4 -> Rarity.UNCOMMON;
            default -> Rarity.RARE;
        };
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
            ).withStyle(tier.chatColor()));
            tooltip.add(Component.translatable(
                isCore ? "tooltip.mod_template.core." + tier.id() : "tooltip.mod_template.raw." + tier.id()
            ).withStyle(ChatFormatting.GRAY));
        }
    }
}

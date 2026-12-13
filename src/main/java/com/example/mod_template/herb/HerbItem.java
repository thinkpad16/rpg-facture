package com.example.mod_template.herb;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Harvested RPG herb or rare botanical essence item.
 * Harvested herbs display their {@link HerbQuality} grade directly in their tooltip
 * (with a subtle pristine shimmer at {@link HerbQuality#PRISTINE}).
 */
public class HerbItem extends Item {

    private final RpgHerbTier tier;
    private final boolean essence;

    public HerbItem(RpgHerbTier tier, boolean essence, Properties properties) {
        super(properties);
        this.tier = tier;
        this.essence = essence;
    }

    public RpgHerbTier getTier() {
        return tier;
    }

    public boolean isEssence() {
        return essence;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        if (essence) {
            return true;
        }
        return HerbQuality.readFromStack(stack) == HerbQuality.PRISTINE || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (essence) {
            tooltip.add(Component.translatable("tooltip.mod_template.herb_essence_tier", tier.romanNumeral())
                .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.herb_essence." + tier.id())
                .withStyle(ChatFormatting.GRAY));
        } else {
            HerbQuality quality = HerbQuality.readFromStack(stack);
            tooltip.add(Component.translatable("tooltip.mod_template.herb_quality_line",
                Component.translatable(quality.translationKey()).withStyle(ChatFormatting.GRAY)
            ).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.herb_item_tier", tier.romanNumeral())
                .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.herb_item." + tier.id())
                .withStyle(ChatFormatting.GRAY));
        }
    }
}

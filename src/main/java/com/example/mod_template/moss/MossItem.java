package com.example.mod_template.moss;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Quality-graded harvested RPG moss clumps and rare botanical moss essences.
 * Reuses {@link HerbQuality} so botanical items share one unified RPG quality grade system.
 */
public final class MossItem extends Item {

    private final RpgMossTier tier;
    private final boolean essence;

    public MossItem(RpgMossTier tier, boolean essence, Properties properties) {
        super(properties);
        this.tier = tier;
        this.essence = essence;
    }

    public RpgMossTier getTier() { return tier; }
    public boolean isEssence() { return essence; }

    @Override
    public boolean isFoil(ItemStack stack) {
        if (essence) {
            return true;
        }
        return HerbQuality.readFromStack(stack) == HerbQuality.PRISTINE || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(
            essence ? "tooltip.mod_template.moss_essence_tier" : "tooltip.mod_template.moss_item_tier",
            tier.romanNumeral()
        ).withStyle(ChatFormatting.GRAY));
        if (!essence) {
            HerbQuality quality = HerbQuality.readFromStack(stack);
            tooltip.add(Component.translatable(
                "tooltip.mod_template.herb_quality_line",
                Component.translatable(quality.translationKey()).withStyle(ChatFormatting.GRAY)
            ).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(
            (essence ? "tooltip.mod_template.moss_essence." : "tooltip.mod_template.moss_item.") + tier.id()
        ).withStyle(ChatFormatting.GRAY));
    }
}

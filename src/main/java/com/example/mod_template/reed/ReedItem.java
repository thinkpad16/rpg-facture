package com.example.mod_template.reed;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Quality-graded harvested RPG wetland cattails, golden sedge plumes, russet bulrushes,
 * lantern reed husks, and their rare wetland essences.
 */
public final class ReedItem extends Item {

    private final RpgReedTier tier;
    private final boolean essence;

    public ReedItem(RpgReedTier tier, boolean essence, Properties properties) {
        super(properties);
        this.tier = tier;
        this.essence = essence;
    }

    public RpgReedTier getTier() { return tier; }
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
            essence ? "tooltip.mod_template.reed_essence_tier" : "tooltip.mod_template.reed_item_tier",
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
            (essence ? "tooltip.mod_template.reed_essence." : "tooltip.mod_template.reed_item.") + tier.id()
        ).withStyle(ChatFormatting.GRAY));
    }
}

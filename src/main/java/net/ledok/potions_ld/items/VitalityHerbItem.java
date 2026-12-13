package net.ledok.potions_ld.items;

import com.example.mod_template.herb.HerbQuality;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Harvested RPG Vitality Berry / Herb item carrying {@link HerbQuality} grade,
 * subtle Pristine shimmer, and full compatibility with all {@code potions_ld} Alchemy Table recipes.
 */
public class VitalityHerbItem extends Item {

    private final RpgVitalityTier tier;

    public VitalityHerbItem(RpgVitalityTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public RpgVitalityTier getTier() {
        return tier;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return HerbQuality.readFromStack(stack) == HerbQuality.PRISTINE || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        HerbQuality quality = HerbQuality.readFromStack(stack);
        tooltip.add(Component.translatable("tooltip.mod_template.herb_quality_line",
            Component.translatable(quality.translationKey()).withStyle(ChatFormatting.GRAY)
        ).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_item_tier", tier.romanNumeral())
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.potions_ld.vitality_item." + tier.id())
            .withStyle(ChatFormatting.GRAY));
    }
}

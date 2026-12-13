package com.example.mod_template.smith;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A blank on its way to becoming a weapon or an armour piece ({@code mod_template:forge_blank}): the materials fused on
 * the anvil, carried with the tongs between the hearth and the anvil until the last strike. See {@link ForgeWork}.
 */
public final class ForgeBlankItem extends Item {

    public ForgeBlankItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        ForgeWork.Work w = ForgeWork.read(stack);
        if (w == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.mod_template.forge_blank.of", BuiltInRegistries.ITEM.get(w.recipe()).getDescription());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ForgeWork.Work w = ForgeWork.read(stack);
        if (w == null) {
            return;
        }
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.strikes", w.done(), w.strikes()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.metal", w.metal().getDescription()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(w.done() >= w.strikes() ? "tooltip.mod_template.forge_blank.forged"
            : "tooltip.mod_template.forge_blank.how").withStyle(ChatFormatting.DARK_GRAY));
    }
}

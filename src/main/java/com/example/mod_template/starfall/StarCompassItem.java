package com.example.mod_template.starfall;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Held in a hand, it tells the way to the fallen star and how long is left, or when the next one falls (the client draws it). */
public final class StarCompassItem extends Item {

    public StarCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.star_compass").withStyle(ChatFormatting.GRAY));
    }
}

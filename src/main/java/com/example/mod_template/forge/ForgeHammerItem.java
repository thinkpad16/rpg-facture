package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 3D handheld Blacksmith's Forging Hammer ({@code mod_template:forge_hammer}) crafted with a heavy
 * satin-steel forging head, charred-oak haft, and dark wrought-iron pommel cap. Hangs cleanly on
 * the left hooks of {@link ForgeToolRackBlock} and prepares for future anvil forging mechanics.
 */
public final class ForgeHammerItem extends Item {

    public ForgeHammerItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_hammer").withStyle(ChatFormatting.GRAY));
    }
}

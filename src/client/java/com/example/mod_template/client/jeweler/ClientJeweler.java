package com.example.mod_template.client.jeweler;

import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.jeweler.GemLink;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * The jeweler on the client: the extra lines under one of our cut gems (Jewelry itself draws the name, the bonus and the
 * sockets of a piece): its stars, and the second face of a legendary one.
 */
public final class ClientJeweler {

    private static final ChatFormatting[] GRADE_COLOR = {
        ChatFormatting.GRAY, ChatFormatting.GREEN, ChatFormatting.AQUA, ChatFormatting.GOLD};

    private ClientJeweler() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register(ClientJeweler::tooltip);
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines) {
        GemCatalog.Entry e = GemLink.entryOf(stack);
        if (e == null || lines.isEmpty()) {
            return;
        }
        int at = Math.min(1, lines.size());
        if (e.legendary()) {
            lines.add(at++, Component.translatable("tooltip.mod_template.gem.legendary").withStyle(ChatFormatting.LIGHT_PURPLE));
            GemCatalog.Cut pair = GemCatalog.pair(e.cut());
            double v = pair.value(GemCatalog.LEGENDARY_SECOND_GRADE);
            lines.add(at, Component.translatable("tooltip.mod_template.gem.legendary_also", CutChoiceScreen.amount(pair, v),
                CutChoiceScreen.attributeName(pair)).withStyle(ChatFormatting.BLUE));
        } else {
            lines.add(at, Component.translatable("tooltip.mod_template.gem.quality", "\u2605".repeat(e.grade() + 1))
                .withStyle(GRADE_COLOR[Math.max(0, Math.min(3, e.grade()))]));
        }
    }
}

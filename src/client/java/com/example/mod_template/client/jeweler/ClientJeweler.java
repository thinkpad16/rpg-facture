package com.example.mod_template.client.jeweler;

import com.example.mod_template.jeweler.Gems;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.jeweler.JewelerContent;
import com.example.mod_template.jeweler.RoyalCrownItem;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The jeweler on the client: what a cut gem gives, and the gems set in a piece. */
public final class ClientJeweler {

    private ClientJeweler() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register(ClientJeweler::tooltip);
    }

    static MutableComponent bonusLine(RpgOreTier tier, double v) {
        Gems.Bonus b = Gems.bonus(tier);
        String amount = b.operation() == AttributeModifier.Operation.ADD_VALUE
            ? String.format(java.util.Locale.ROOT, "+%.1f", v).replace(".0", "")
            : String.format(java.util.Locale.ROOT, "+%.0f%%", v * 100);
        return Component.literal(amount + " ").append(Component.translatable(b.attribute().value().getDescriptionId()));
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines) {
        RpgOreTier cut = Gems.cutTier(stack);
        int at = Math.min(1, lines.size());
        if (cut != null) {
            Gems.Cut c = Gems.cut(stack);
            lines.add(at++, Component.translatable("tooltip.mod_template.gem.cut." + c.id()).withStyle(ChatFormatting.GRAY));
            if (Gems.star(stack)) {
                lines.add(at++, Component.translatable("tooltip.mod_template.gem.star").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            lines.add(at++, Component.translatable("tooltip.mod_template.gem.gives", bonusLine(cut, Gems.strength(stack))
                .withStyle(ChatFormatting.BLUE)).withStyle(ChatFormatting.GRAY));
            lines.add(at, Component.translatable("tooltip.mod_template.gem.how").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (Gems.rawTier(stack) != null) {
            lines.add(Component.translatable("tooltip.mod_template.gem.raw").withStyle(ChatFormatting.DARK_GRAY));
        }
        boolean crown = stack.getItem() instanceof RoyalCrownItem;
        List<Jewel.Setting> gems = Jewel.gems(stack);
        if (!crown && gems.isEmpty() && !Jewel.has(stack, Jewel.SOCKETS)) {
            return;
        }
        lines.add(at++, Component.translatable("tooltip.mod_template.jewel.sockets", gems.size(), Jewel.sockets(stack))
            .withStyle(ChatFormatting.GOLD));
        for (Jewel.Setting s : gems) {
            OreQuality q = s.quality();
            lines.add(at++, Component.literal(" ◆ ").withStyle(ChatFormatting.DARK_AQUA)
                .append(JewelerContent.CUT_GEMS.get(s.tier()).getDescription().copy().withStyle(q.color()))
                .append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                .append(bonusLine(s.tier(), s.strength()).withStyle(ChatFormatting.BLUE)));
        }
        if (Jewel.flag(stack, Jewel.REGALIA) > 0) {
            lines.add(at++, Component.translatable("tooltip.mod_template.jewel.regalia").withStyle(ChatFormatting.GOLD));
        }
        if (Jewel.bound(stack) > 0) {
            lines.add(at, Component.translatable("tooltip.mod_template.jewel.bound").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }
}

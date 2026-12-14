package com.example.mod_template.client.jeweler;

import com.example.mod_template.jeweler.GemKind;
import com.example.mod_template.jeweler.GemSocketItem;
import com.example.mod_template.jeweler.Gems;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.jeweler.JewelerContent;
import com.example.mod_template.jeweler.RoyalCrownItem;
import com.example.mod_template.mining.OreQuality;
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

    /** What a gem of this kind and strength gives: every bonus of its kind, scaled as its first one. */
    static MutableComponent bonusLine(GemKind kind, OreQuality q, double v) {
        MutableComponent line = Component.empty();
        double base = kind.bonuses().get(0).byGrade()[q.level()];
        double ratio = base == 0 ? 1 : v / base;
        boolean first = true;
        for (GemKind.Bonus b : kind.bonuses()) {
            double value = first ? v : b.byGrade()[q.level()] * ratio;
            String amount = b.operation() == AttributeModifier.Operation.ADD_VALUE
                ? String.format(java.util.Locale.ROOT, "+%.1f", value).replace(".0", "")
                : String.format(java.util.Locale.ROOT, "+%.1f%%", value * 100).replace(".0%", "%");
            Component name = b.holder().<Component>map(h -> Component.translatable(h.value().getDescriptionId()))
                .orElse(Component.literal(b.attribute().toString()));
            if (!first) {
                line.append(Component.literal(", "));
            }
            line.append(Component.literal(amount + " ")).append(name);
            first = false;
        }
        return line;
    }

    private static void tooltip(ItemStack stack, Item.TooltipContext context, TooltipFlag flag, List<Component> lines) {
        GemKind cut = Gems.cutKind(stack);
        int at = Math.min(1, lines.size());
        if (stack.getItem() instanceof GemSocketItem) {
            OreQuality q = OreQuality.read(stack);
            lines.add(at++, Component.translatable("tooltip.mod_template.socket.grade", Component.translatable(q.translationKey())
                .withStyle(q.color()), Math.round(Jewel.socketWeight(q.level()) * 100)).withStyle(ChatFormatting.GRAY));
            lines.add(at, Component.translatable("tooltip.mod_template.socket.how").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (cut != null) {
            Gems.Cut c = Gems.cut(stack);
            lines.add(at++, Component.translatable("tooltip.mod_template.gem.cut." + c.id()).withStyle(ChatFormatting.GRAY));
            if (Gems.star(stack)) {
                lines.add(at++, Component.translatable("tooltip.mod_template.gem.star").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            lines.add(at++, Component.translatable("tooltip.mod_template.gem.gives", bonusLine(cut, OreQuality.read(stack), Gems.strength(stack))
                .withStyle(ChatFormatting.BLUE)).withStyle(ChatFormatting.GRAY));
            lines.add(at, Component.translatable("tooltip.mod_template.gem.how").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        GemKind raw = Gems.rawKind(stack);
        if (raw != null) {
            lines.add(Component.translatable(raw.jewelry() ? "tooltip.mod_template.gem.raw_jewelry" : "tooltip.mod_template.gem.raw", raw.level())
                .withStyle(ChatFormatting.DARK_GRAY));
        }
        boolean crown = stack.getItem() instanceof RoyalCrownItem;
        List<Jewel.Setting> gems = Jewel.gems(stack);
        if (!crown && gems.isEmpty() && !Jewel.has(stack, Jewel.SOCKETS)) {
            return;
        }
        if (Jewel.sockets(stack) == 0 && gems.isEmpty()) {
            return;
        }
        lines.add(at++, Component.translatable("tooltip.mod_template.jewel.sockets", gems.size(), Jewel.sockets(stack))
            .withStyle(ChatFormatting.GOLD));
        for (Jewel.Setting s : gems) {
            OreQuality q = s.quality();
            lines.add(at++, Component.literal(" ◆ ").withStyle(ChatFormatting.DARK_AQUA)
                .append(JewelerContent.CUT_GEMS.get(s.kind().id()).getDescription().copy().withStyle(q.color()))
                .append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                .append(bonusLine(s.kind(), q, s.strength()).withStyle(ChatFormatting.BLUE)));
        }
        // empty sockets, with the grade of those the jeweler fitted
        int[] grades = Jewel.socketGrades(stack);
        int own = Jewel.sockets(stack) - grades.length;
        for (int i = gems.size(); i < Jewel.sockets(stack); i++) {
            int g = i - own;
            MutableComponent line = Component.literal(" ◇ ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.translatable("tooltip.mod_template.socket.empty").withStyle(ChatFormatting.GRAY));
            if (g >= 0 && g < grades.length) {
                OreQuality q = OreQuality.of(grades[g]);
                line.append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(q.translationKey()).withStyle(q.color()))
                    .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
            }
            lines.add(at++, line);
        }
        if (Jewel.flag(stack, Jewel.REGALIA) > 0) {
            lines.add(at++, Component.translatable("tooltip.mod_template.jewel.regalia").withStyle(ChatFormatting.GOLD));
        }
        if (Jewel.bound(stack) > 0) {
            lines.add(at, Component.translatable("tooltip.mod_template.jewel.bound").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }
}

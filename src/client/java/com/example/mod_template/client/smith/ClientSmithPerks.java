package com.example.mod_template.client.smith;

import com.example.mod_template.smith.SmithCombat;
import com.example.mod_template.smith.SmithPerks;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Tooltips of the smith's work: a sharpened edge, and what the maker's mark gives in a fight. */
public final class ClientSmithPerks {

    /** Perks shown on a piece, with the per-rank number their line takes. */
    private static final String[] SHOWN = {"keen_edge", "blood_on_steel", "poison_groove", "unbreakable"};

    private ClientSmithPerks() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> tooltip(stack, lines));
    }

    /** One stage: done whole (green), in part (yellow) or not yet (grey). */
    private static Component step(String name, float done) {
        ChatFormatting c = done >= 0.99f ? ChatFormatting.GREEN : done > 0.01f ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;
        String mark = done >= 0.99f ? "✔ " : done > 0.01f ? "◐ " : "✘ ";
        return Component.literal(mark).append(Component.translatable("tooltip.mod_template.smith.stage." + name)).withStyle(c);
    }

    private static void tooltip(ItemStack stack, List<Component> lines) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) {
            return;
        }
        int at = Math.min(1, lines.size());
        float sharp = SmithCombat.sharpBonus(stack);
        if (sharp > 0) {
            lines.add(at++, Component.translatable("tooltip.mod_template.smith.sharp", Math.round(sharp * 100), SmithCombat.sharpHits(stack))
                .withStyle(ChatFormatting.GOLD));
        }
        int oil = com.example.mod_template.smith.SmithOil.grade(stack);
        if (oil > 0) {
            lines.add(at++, Component.translatable("tooltip.mod_template.smith.oil",
                Math.round(com.example.mod_template.smith.SmithOil.spare(oil) * 100), com.example.mod_template.smith.SmithOil.left(stack))
                .withStyle(ChatFormatting.YELLOW));
        }
        var stage = com.example.mod_template.smith.ForgeWork.stage(stack);
        if (stage != null) {
            // the stages the piece has been through, and how much of its stars' strength they have given it
            float seat = stage.getFloat("seat");
            float fin = stage.getFloat("finish");
            int full = Math.round(com.example.mod_template.smith.ForgeWork.share(seat, fin) * 100);
            boolean byStone = com.example.mod_template.smith.ForgeWork.finishedBySharpening(stack);
            lines.add(at++, Component.translatable("tooltip.mod_template.smith.stages", full)
                .withStyle(full >= 100 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            // armour is never oiled: quenched it is finished
            boolean armor = stack.getItem() instanceof net.minecraft.world.item.ArmorItem;
            var steps = Component.literal("  ")
                .append(step("forge", 1f)).append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(step(byStone ? "sharpen" : "quench", byStone ? fin : seat));
            if (!armor) {
                steps.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(step("oil", oil > 0 ? 1f : fin));
            }
            lines.add(at++, steps);
            if (fin < 0.99f && !armor) {
                lines.add(at++, Component.translatable(byStone ? "tooltip.mod_template.smith.next_sharpen"
                    : "tooltip.mod_template.smith.next_oil").withStyle(ChatFormatting.GOLD));
            }
        }
        var data = stack.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(SmithPerks.MARK);
        if (data.getBoolean("damascus")) {
            lines.add(at++, Component.translatable("tooltip.mod_template.smith.damascus").withStyle(ChatFormatting.DARK_AQUA));
        }
        for (String perk : SHOWN) {
            int r = data.getInt(perk);
            if (r > 0) {
                lines.add(at++, Component.translatable("tooltip.mod_template.smith.mark." + perk, r).withStyle(ChatFormatting.BLUE));
            }
        }
    }
}

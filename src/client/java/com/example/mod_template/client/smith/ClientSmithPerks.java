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
    private static final String[] SHOWN = {"keen_edge", "blood_on_steel", "poison_groove", "heavy_plate", "scale_armor", "spikes",
        "fireproof", "unbreakable"};

    private ClientSmithPerks() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> tooltip(stack, lines));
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
        float seat = com.example.mod_template.smith.ForgeWork.seated(stack);
        if (seat > 0) {
            lines.add(at++, Component.translatable("tooltip.mod_template.smith.seat", Math.round(seat * 100))
                .withStyle(ChatFormatting.DARK_GREEN));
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

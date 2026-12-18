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
 * the anvil, carried with the tongs between the hearth and the anvil until the last strike, then quenched; a piece with
 * a grip, straps or stones stays a bare blade until they are put on, cold, at the anvil. See {@link ForgeWork}.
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
        Component piece = BuiltInRegistries.ITEM.get(w.recipe()).getDescription();
        if (ForgeWork.needsSharpen(stack)) {
            return Component.translatable("item.mod_template.forge_blank.sharpen", piece);
        }
        if (ForgeWork.needsOil(stack)) {
            return Component.translatable("item.mod_template.forge_blank.oil", piece);
        }
        if (ForgeWork.isBare(stack)) {
            return Component.translatable("item.mod_template.forge_blank.bare", piece);
        }
        int stage = ForgeWork.scorchStage(ForgeWork.scorch(stack));
        String key = switch (stage) {
            case 3 -> "item.mod_template.forge_blank.ruined";
            case 2 -> "item.mod_template.forge_blank.burnt";
            case 1 -> "item.mod_template.forge_blank.singed";
            default -> "item.mod_template.forge_blank.of";
        };
        return Component.translatable(key, piece);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ForgeWork.Work w = ForgeWork.read(stack);
        if (w == null) {
            return;
        }
        if (ForgeWork.needsSharpen(stack)) {
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.sharpen").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.sharpen_how").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.emi_hint").withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (ForgeWork.needsOil(stack)) {
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.oil").withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.oil_how").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.emi_hint").withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (ForgeWork.isBare(stack)) {
            // what the cold blade still needs, put on at the anvil
            ForgingRecipes.Book book = net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType()
                == net.fabricmc.api.EnvType.CLIENT ? ForgingRecipes.CLIENT : ForgingRecipes.SERVER;
            net.minecraft.network.chat.MutableComponent list = Component.empty();
            boolean first = true;
            for (ForgingRecipe.Part p : ForgeWork.missingFittings(stack, book)) {
                ItemStack pic = p.picture();
                list.append(first ? "" : ", ").append(p.count() + "× ").append(pic.isEmpty() ? Component.literal(p.key()) : pic.getHoverName());
                first = false;
            }
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.fit", list).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.fit_how").withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.emi_hint").withStyle(ChatFormatting.YELLOW));
            return;
        }
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.strikes", w.done(), w.strikes()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.metal", w.metal().getDescription()).withStyle(ChatFormatting.GRAY));
        int cap = ForgeWork.starCap(w);
        int peak = ForgeWork.maxMaterialStar(stack);
        String capStars = "★".repeat(cap) + "☆".repeat(Math.max(0, 4 - cap));
        ChatFormatting capCol = cap >= 4 ? ChatFormatting.GOLD : cap == 3 ? ChatFormatting.AQUA : cap == 2 ? ChatFormatting.GREEN : ChatFormatting.GRAY;
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.alloy_stars",
            String.format(java.util.Locale.ROOT, "%.1f", w.material()), capStars).withStyle(capCol));
        if (ForgeWork.materialDifficulty(w.material(), peak) >= 0.45f) {
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.legend_challenge")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (w.done() < w.strikes()) {
            if (ForgeWork.needsMidQuench(stack)) {
                tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.mid_quench")
                    .withStyle(ChatFormatting.AQUA));
            }
            com.example.mod_template.forge.ForgeFlame req = ForgeWork.requiredFlame(stack);
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.cycle_flame",
                ForgeWork.currentCycle(stack) + 1, ForgeWork.totalCycles(stack),
                Component.translatable(req.nameKey()).withStyle(req.chatColor()),
                Component.translatable(req.sourceKey()).withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.YELLOW));
            boolean heavy = ForgeWork.requiresHeavyHammer(stack);
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.req_hammer",
                ForgeWork.requiredHammerItem(stack).getDescription().copy()
                    .withStyle(heavy ? ChatFormatting.GOLD : ChatFormatting.AQUA))
                .withStyle(ChatFormatting.GRAY));
        }
        float scorch = ForgeWork.scorch(stack);
        int stage = ForgeWork.scorchStage(scorch);
        if (stage > 0) {
            ChatFormatting color = stage >= 3 ? ChatFormatting.DARK_RED : stage == 2 ? ChatFormatting.RED : ChatFormatting.YELLOW;
            tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.scorch." + stage, Math.round(scorch * 100))
                .withStyle(color));
        }
        String howKey = stage >= 3 ? "tooltip.mod_template.forge_blank.ruined_how"
            : w.done() >= w.strikes() ? "tooltip.mod_template.forge_blank.forged" : "tooltip.mod_template.forge_blank.how";
        tooltip.add(Component.translatable(howKey).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.emi_hint").withStyle(ChatFormatting.YELLOW));
    }
}

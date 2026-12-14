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
        return Component.translatable(ForgeWork.isBare(stack) ? "item.mod_template.forge_blank.bare"
            : "item.mod_template.forge_blank.of", piece);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ForgeWork.Work w = ForgeWork.read(stack);
        if (w == null) {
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
            return;
        }
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.strikes", w.done(), w.strikes()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.mod_template.forge_blank.metal", w.metal().getDescription()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(w.done() >= w.strikes() ? "tooltip.mod_template.forge_blank.forged"
            : "tooltip.mod_template.forge_blank.how").withStyle(ChatFormatting.DARK_GRAY));
    }
}

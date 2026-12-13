package com.example.mod_template.jeweler;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Item for a Jeweler's Table upgrade: right-clicking a {@link JewelerTableBlock} mounts it onto
 * the bench, while right-clicking any normal block places it decoratively on the floor or tabletop.
 */
public final class JewelerUpgradeItem extends BlockItem {

    private final JewelerUpgradeKind kind;

    public JewelerUpgradeItem(JewelerUpgradeKind kind, Block block, Properties properties) {
        super(block, properties);
        this.kind = kind;
    }

    public JewelerUpgradeKind getKind() {
        return kind;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockState clicked = context.getLevel().getBlockState(context.getClickedPos());
        if (clicked.getBlock() instanceof JewelerTableBlock) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template." + kind.blockId()).withStyle(ChatFormatting.GRAY));
    }
}

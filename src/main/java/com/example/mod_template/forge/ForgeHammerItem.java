package com.example.mod_template.forge;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 3D handheld Blacksmith's Forging Hammer ({@code mod_template:forge_hammer}) crafted with a heavy
 * satin-steel forging head, charred-oak haft, and dark wrought-iron pommel cap. Hangs cleanly on
 * the left hooks of {@link ForgeToolRackBlock} and drives anvil forging without breaking the anvil.
 */
public final class ForgeHammerItem extends Item {

    public ForgeHammerItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        // Holding LMB to charge a KCD2 hammer swing must never crack or break the forge anvil (Creative or Survival).
        return !(state.getBlock() instanceof ForgeAnvilBlock);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_hammer").withStyle(ChatFormatting.GRAY));
    }
}

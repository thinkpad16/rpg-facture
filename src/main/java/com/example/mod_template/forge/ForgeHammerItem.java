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
 * 3D handheld Blacksmith's Forging Hammer ({@code mod_template:forge_hammer} — Light Forging Hammer;
 * {@code mod_template:heavy_forge_hammer} — Heavy Sledgehammer). Hangs cleanly on the left hooks of
 * {@link ForgeToolRackBlock} and drives anvil forging without breaking the anvil.
 */
public final class ForgeHammerItem extends Item {

    private final boolean heavy;

    public ForgeHammerItem(Properties properties, boolean heavy) {
        super(properties);
        this.heavy = heavy;
    }

    /** True for the Heavy Blacksmith Sledgehammer (used for heavy two-handed weapons, shields, and heavy armor). */
    public boolean isHeavy() {
        return heavy;
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        // Holding LMB to charge a KCD2 hammer swing must never crack or break the forge anvil (Creative or Survival).
        return !(state.getBlock() instanceof ForgeAnvilBlock);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(heavy ? "tooltip.mod_template.heavy_forge_hammer" : "tooltip.mod_template.forge_hammer")
            .withStyle(heavy ? ChatFormatting.GOLD : ChatFormatting.GRAY));
    }
}

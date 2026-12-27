package com.example.mod_template.smith;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** «Ковальська олива»: right click with the piece in the other hand (or on the anvil's finished piece) to oil it. */
public class ForgeOilItem extends Item {

    public ForgeOilItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack oil = player.getItemInHand(hand);
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (!SmithOil.oilable(player.getItemInHand(other))) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(SmithOil.refusal(player.getItemInHand(other))), true);
            }
            return InteractionResultHolder.fail(oil);
        }
        if (player instanceof ServerPlayer sp) {
            if (com.example.mod_template.craft.CraftGame.playingAny(sp)) {
                return InteractionResultHolder.success(oil);
            }
            SmithOil.start(sp, sp.blockPosition(), hand, () -> sp.getItemInHand(other), s -> sp.setItemInHand(other, s));
        }
        return InteractionResultHolder.sidedSuccess(oil, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mod_template.forge_oil").withStyle(ChatFormatting.GRAY));
    }
}

package com.example.mod_template.craft;

import com.example.mod_template.alchemy.AlchemyStationBlock;
import com.example.mod_template.gather.DryingRackBlock;
import com.example.mod_template.jeweler.JewelerTableBlock;
import com.example.mod_template.jeweler.JewelerUpgradeItem;
import com.example.mod_template.mining.crucible.CrucibleSmelterBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Shift + right click on a craft station. Vanilla never asks the block while a sneaking player holds anything in either
 * hand, so every «Shift+ПКМ» a station promises has to be passed on here. The forge has its own
 * ({@code ForgeAnvilBlock.handleSneakUse} and the like).
 */
public final class SneakUse {

    private SneakUse() {
    }

    public static void init() {
        UseBlockCallback.EVENT.register(SneakUse::use);
    }

    static InteractionResult use(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        BlockState state = level.getBlockState(hit.getBlockPos());
        Block block = state.getBlock();
        boolean works = block instanceof JewelerTableBlock || block instanceof CrucibleSmelterBlock;
        if (!works && !(block instanceof AlchemyStationBlock) && !(block instanceof DryingRackBlock)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            // «Shift+ПКМ порожньою рукою»: the main hand decides, whatever the other one carries
            return hand == InteractionHand.MAIN_HAND ? state.useWithoutItem(level, player, hit) : InteractionResult.PASS;
        }
        // a block in a sneaking hand is there to be placed, and an upgrade to be stood next to the table
        if (!works || held.getItem() instanceof BlockItem || held.getItem() instanceof JewelerUpgradeItem
            || hand == InteractionHand.OFF_HAND && player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        return state.useItemOn(held, level, player, hand, hit).consumesAction()
            ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }
}

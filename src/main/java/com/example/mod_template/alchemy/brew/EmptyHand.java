package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.AlchemyStationBlock;
import com.example.mod_template.compat.Claims;
import com.example.mod_template.gather.DryingRackBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Sneaking, an empty hand takes things back from the alchemist's blocks. The game itself passes such a click by when the
 * other hand holds anything, and in this pack it nearly always holds a shield.
 */
final class EmptyHand {

    private EmptyHand() {
    }

    static void init() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator() || !player.getMainHandItem().isEmpty()
                || player.getOffhandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            BlockState state = level.getBlockState(hit.getBlockPos());
            Block block = state.getBlock();
            if (!(block instanceof AlchemyTableBlock || block instanceof AlchemyStationBlock || block instanceof DryingRackBlock
                || block instanceof com.example.mod_template.alchemy.ShelfBlock)) {
                return InteractionResult.PASS;
            }
            if (player instanceof ServerPlayer sp) {
                return Claims.mayUse(sp, hit.getBlockPos()) ? state.useWithoutItem(level, player, hit) : InteractionResult.FAIL;
            }
            return InteractionResult.SUCCESS;
        });
    }
}

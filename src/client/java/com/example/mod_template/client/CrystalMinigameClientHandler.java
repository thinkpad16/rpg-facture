package com.example.mod_template.client;

import com.example.mod_template.client.mining.MinerWorldSession;
import com.example.mod_template.mining.crystal.RpgCrystalBlock;
import com.example.mod_template.mining.crystal.RpgCrystalBlockEntity;
import com.example.mod_template.net.CrystalStrikePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Intercepts pickaxe LMB and RMB strikes on {@link RpgCrystalBlock}s and dispatches {@link CrystalStrikePayload}
 * for the embedded 3D in-crystal harmonic ring minigame. Shift+LMB cleanly bypasses to brute-force break.
 */
public final class CrystalMinigameClientHandler {

    private CrystalMinigameClientHandler() {
    }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            tryStrike(player, world, hand, pos)
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
            tryStrike(player, world, hand, hitResult.getBlockPos())
        );
    }

    private static InteractionResult tryStrike(Player player, Level world, InteractionHand hand, BlockPos pos) {
        if (!world.isClientSide || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown() || MinerWorldSession.isActive()) {
            return InteractionResult.PASS;
        }
        if (!player.getMainHandItem().is(ItemTags.PICKAXES) && !player.getOffhandItem().is(ItemTags.PICKAXES)) {
            return InteractionResult.PASS;
        }
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof RpgCrystalBlock)) {
            return InteractionResult.PASS;
        }
        if (!(world.getBlockEntity(pos) instanceof RpgCrystalBlockEntity)) {
            return InteractionResult.PASS;
        }

        ClientPlayNetworking.send(new CrystalStrikePayload(pos, 0.5f, 0.5f, 0.5f));
        player.swing(InteractionHand.MAIN_HAND);
        player.resetAttackStrengthTicker();
        return InteractionResult.SUCCESS;
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.orders.OrderBoard;
import com.example.mod_template.royal.RoyalContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The order board belongs to everybody: it stands at the spawn, where the spawn protection and the claims (Open Parties
 * and Claims) refuse a right click before the block hears of it. Opening its window changes nothing in the world, so the
 * click is answered here, before they are asked. Breaking the board, or placing something against it while crouching, is
 * still theirs to refuse.
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class PublicBoardMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleUseItemOn", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void mod_template$openBoard(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        BlockPos pos = packet.getHitResult().getBlockPos();
        if (player.isSpectator() || !player.isAlive() || !player.serverLevel().isLoaded(pos)
            || !player.serverLevel().getBlockState(pos).is(RoyalContent.ORDER_BOARD) || !player.canInteractWithBlock(pos, 1.0)
            || player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
            return;
        }
        player.connection.ackBlockChangesUpTo(packet.getSequence());
        player.resetLastActionTime();
        if (packet.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
            OrderBoard.open(player, pos);
        }
        ci.cancel();
    }
}

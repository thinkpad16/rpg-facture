package com.example.mod_template.mixin.client;

import com.example.mod_template.client.mining.MinerWorldSession;
import com.example.mod_template.client.smith.ForgeSession;
import com.example.mod_template.client.smith.SmithWorldSession;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents holding LMB during in-world blacksmithing or mining minigames from cracking or breaking blocks
 * in both Survival and Creative mode.
 */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void mod_template$guardStartDestroy(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (SmithWorldSession.isActive() || MinerWorldSession.isActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void mod_template$guardContinueDestroy(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (SmithWorldSession.isActive() || MinerWorldSession.isActive() || ForgeSession.isHammerCharging()) {
            cir.setReturnValue(false);
        }
    }
}

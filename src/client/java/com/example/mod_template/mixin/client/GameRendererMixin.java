package com.example.mod_template.mixin.client;

import com.example.mod_template.client.alchemy.BrewClient;
import com.example.mod_template.client.profession.WorldBackdrop;
import com.example.mod_template.client.smith.ForgeSession;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    /** While the profession chart covers the screen, show a still of the world instead of rendering it again. */
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true)
    private void mod_template$frozenWorld(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (WorldBackdrop.drawFrozen()) {
            ci.cancel();
        }
    }

    /** The pot, the hourglass and the book stand higher than the alchemy table's block; they can be aimed at all the same. */
    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void mod_template$aimAtTheTable(float partial, CallbackInfo ci) {
        BrewClient.refine(Minecraft.getInstance(), partial);
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void mod_template$captureWorld(DeltaTracker deltaTracker, CallbackInfo ci) {
        WorldBackdrop.capture();
    }

    /** At the anvil the smith leans over the work, and every hammer blow jolts the view. */
    @Inject(method = "bobHurt", at = @At("TAIL"))
    private void mod_template$forgeLean(PoseStack pose, float partial, CallbackInfo ci) {
        ForgeSession.camera(pose, partial);
    }
}

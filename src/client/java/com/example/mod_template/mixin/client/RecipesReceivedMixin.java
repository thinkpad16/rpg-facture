package com.example.mod_template.mixin.client;

import com.example.mod_template.station.StationRecipes;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The stations' recipes as the server sent them, before anything (EMI too) looks them up. */
@Mixin(ClientPacketListener.class)
abstract class RecipesReceivedMixin {

    @Shadow
    @Final
    private RecipeManager recipeManager;

    @Inject(method = "handleUpdateRecipes", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/RecipeManager;replaceRecipes(Ljava/lang/Iterable;)V", shift = At.Shift.AFTER))
    private void mod_template$stationRecipes(ClientboundUpdateRecipesPacket packet, CallbackInfo ci) {
        StationRecipes.refresh(recipeManager);
    }
}

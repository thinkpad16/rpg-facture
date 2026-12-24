package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropQuality;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shift-click empties the oven's result slot before the slot hears of it, and then tells it with a copy: a star given
 * there would be lost. «Ideal sear» is therefore rolled here, on the stack that is about to move. Only with a free slot,
 * so that a refused move cannot be tried again and again.
 */
@Mixin(AbstractFurnaceMenu.class)
abstract class FurnaceQuickMoveMixin {

    @Inject(method = "quickMoveStack", at = @At("HEAD"))
    private void mod_template$sear(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
        if (index != AbstractFurnaceMenu.RESULT_SLOT || !(player instanceof ServerPlayer cook) || !CookRules.isCook(cook)
            || cook.getInventory().getFreeSlot() < 0) {
            return;
        }
        ItemStack result = ((AbstractFurnaceMenu) (Object) this).getSlot(index).getItem();
        if (CropQuality.isGraded(result)) {
            CookRules.sear(cook, result);
        }
    }
}

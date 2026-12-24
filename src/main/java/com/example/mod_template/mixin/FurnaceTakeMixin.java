package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropQuality;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cook takes starred food out of an oven by hand: experience, and «Ідеальне обсмаження» for meat and fish. */
@Mixin(FurnaceResultSlot.class)
abstract class FurnaceTakeMixin {

    @Shadow
    @Final
    private Player player;

    @Unique
    private boolean mod_template$quick;

    @Inject(method = "onQuickCraft(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("HEAD"))
    private void mod_template$quickStarts(ItemStack stack, int amount, CallbackInfo ci) {
        mod_template$quick = true;
    }

    @Inject(method = "onQuickCraft(Lnet/minecraft/world/item/ItemStack;I)V", at = @At("RETURN"))
    private void mod_template$quickEnds(ItemStack stack, int amount, CallbackInfo ci) {
        mod_template$quick = false;
    }

    @Inject(method = "checkTakeAchievements", at = @At("HEAD"))
    private void mod_template$cookTakes(ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayer cook && CookRules.isCook(cook) && CropQuality.isGraded(stack)) {
            if (!mod_template$quick) {
                CookRules.sear(cook, stack); // a shift-clicked stack had its chance in FurnaceQuickMoveMixin
            }
            CookRules.ovenTaken(cook, stack);
        }
    }
}

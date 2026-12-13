package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookBonus;
import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HarvestDiary;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cook takes a dish out of the crafting grid: experience for it (before the products are used up). */
@Mixin(ResultSlot.class)
abstract class CraftingTakeMixin {

    @Shadow
    @Final
    private CraftingContainer craftSlots;

    @Inject(method = "onTake", at = @At("HEAD"))
    private void mod_template$payCook(Player player, ItemStack stack, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer cook) || stack.isEmpty() || !CookRules.isCook(cook)) {
            return;
        }
        CookRules.Mix mix = CookRules.mix(craftSlots.getItems());
        if (mix.rated() < 2 || !CookRules.isRatedResult(stack)) {
            return; // nothing was cooked: one product turned into another, or not food at all
        }
        if (CookBonus.read(stack).masterpiece()) {
            HarvestDiary.of(cook).record(HarvestDiary.gameDay(cook.server), CookRules.MASTERPIECE_KEY);
        }
        CookRules.pay(cook, CookRules.key(stack), mix.rated(), CropQuality.readFromStack(stack));
    }
}

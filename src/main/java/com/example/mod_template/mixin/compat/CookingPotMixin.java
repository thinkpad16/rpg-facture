package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.PotCooking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Farmer's Delight cooking pot: the meal gets the stars of its ingredients when a cook cooks it ({@link PotCooking}). */
@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity", remap = false)
abstract class CookingPotMixin {

    @Shadow(remap = false)
    private int cookTime;

    @ModifyExpressionValue(method = {"canCook", "processCooking"}, at = @At(value = "INVOKE",
        target = "Lvectorwing/farmersdelight/common/crafting/CookingPotRecipe;assemble", remap = false), remap = false)
    private ItemStack mod_template$starredMeal(ItemStack meal) {
        return PotCooking.meal((BlockEntity) (Object) this, meal);
    }

    @ModifyExpressionValue(method = "canCook", at = @At(value = "INVOKE",
        target = "Lvectorwing/farmersdelight/common/crafting/CookingPotRecipe;assemble", remap = false), remap = false)
    private ItemStack mod_template$lockedMeal(ItemStack meal) {
        return com.example.mod_template.cook.StationHand.mayCook((BlockEntity) (Object) this, meal) ? meal : ItemStack.EMPTY;
    }

    @Inject(method = "processCooking", at = @At("HEAD"), remap = false)
    private void mod_template$cleanCauldron(CallbackInfoReturnable<Boolean> cir) {
        cookTime += PotCooking.extraCookTicks((BlockEntity) (Object) this);
    }

    @ModifyReturnValue(method = "processCooking", at = @At("RETURN"), remap = false)
    private boolean mod_template$cooked(boolean done) {
        if (done) {
            PotCooking.cooked((BlockEntity) (Object) this);
        }
        return done;
    }
}

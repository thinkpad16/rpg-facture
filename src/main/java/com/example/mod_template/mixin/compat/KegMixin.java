package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.KegCooking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import umpaz.brewinandchewin.common.block.entity.KegBlockEntity;
import umpaz.brewinandchewin.common.crafting.KegFermentingRecipe;
import umpaz.brewinandchewin.common.utility.AbstractedFluidStack;

/** Brewin' and Chewin' keg: brews keep the stars of what fermented ({@link KegCooking}). */
@Pseudo
@Mixin(targets = "umpaz.brewinandchewin.common.block.entity.KegBlockEntity", remap = false)
abstract class KegMixin {

    @Inject(method = "processFermenting", at = @At(value = "INVOKE",
        target = "Lumpaz/brewinandchewin/common/container/AbstractedFluidTank;setAbstractedFluid", remap = false), remap = false)
    private void mod_template$brewed(KegFermentingRecipe recipe, KegBlockEntity keg, CallbackInfoReturnable<Boolean> cir) {
        KegCooking.brewed((BlockEntity) (Object) this, recipe.getResult().left().orElseThrow());
    }

    @ModifyArg(method = "processFermenting", at = @At(value = "INVOKE",
        target = "Lumpaz/brewinandchewin/common/container/AbstractedItemHandler;insertItem", remap = false), index = 1, remap = false)
    private ItemStack mod_template$brewedItem(ItemStack item) {
        return KegCooking.brewedItem((BlockEntity) (Object) this, item);
    }

    @Inject(method = "processFermenting", at = @At("HEAD"), remap = false)
    private void mod_template$fieldKitchen(KegFermentingRecipe recipe, KegBlockEntity keg, CallbackInfoReturnable<Boolean> cir) {
        com.example.mod_template.cook.StationCooking.speedUp((BlockEntity) (Object) this, "fermentTime");
    }

    @ModifyReturnValue(method = "canFerment", at = @At("RETURN"), remap = false)
    private boolean mod_template$keepStarsApart(boolean can, KegFermentingRecipe recipe, KegBlockEntity keg) {
        if (can && !KegCooking.mayBrew((BlockEntity) (Object) this, recipe)) {
            return false; // not open to the cook who filled the keg
        }
        if (!can || recipe.getResult().right().isEmpty()) {
            return can;
        }
        return KegCooking.itemJoins((BlockEntity) (Object) this, recipe.getResult().right().get(),
            keg.getInventory().getStackInSlot(KegBlockEntity.OUTPUT_SLOT));
    }

    @ModifyExpressionValue(method = "fluidExtract", at = @At(value = "INVOKE",
        target = "Lumpaz/brewinandchewin/common/crafting/KegPouringRecipe;assemble", remap = false), remap = false)
    private ItemStack mod_template$poured(ItemStack drink) {
        return KegCooking.poured((BlockEntity) (Object) this, drink);
    }

    @ModifyReturnValue(method = "fluidExtract", at = @At("RETURN"), remap = false)
    private java.util.List<ItemStack> mod_template$settle(java.util.List<ItemStack> out) {
        KegCooking.settle((BlockEntity) (Object) this);
        return out;
    }
}

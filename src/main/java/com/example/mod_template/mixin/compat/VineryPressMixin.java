package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.ExtraStations;
import com.example.mod_template.cook.StationCooking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.satisfy.vinery.core.block.entity.ApplePressBlockEntity;
import net.satisfy.vinery.core.recipe.ApplePressFermentingRecipe;
import net.satisfy.vinery.core.recipe.ApplePressMashingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vinery apple press (slot 0 apples, 1 mash, 2 bottle, 3 the drink): mash and drink keep the stars of what went in
 * ({@link ExtraStations}), never pile up with other stars, and the press works faster for the owner's «Похідна кухня».
 */
@Pseudo
@Mixin(targets = "net.satisfy.vinery.core.block.entity.ApplePressBlockEntity")
abstract class VineryPressMixin {

    @ModifyReturnValue(method = "canProcessMashing", at = @At("RETURN"))
    private static boolean mod_template$mashApart(boolean can, ApplePressBlockEntity press, ApplePressMashingRecipe recipe) {
        if (can) {
            StationCooking.speedUp((BlockEntity) (Object) press, "progress1");
        }
        return can && allowed(press, 0, 1, ((Recipe<?>) recipe));
    }

    @ModifyReturnValue(method = "canProcessFermenting", at = @At("RETURN"))
    private static boolean mod_template$drinkApart(boolean can, ApplePressBlockEntity press, ApplePressFermentingRecipe recipe) {
        if (can) {
            StationCooking.speedUp((BlockEntity) (Object) press, "progress2");
        }
        return can && allowed(press, 1, 3, ((Recipe<?>) recipe));
    }

    private static boolean allowed(ApplePressBlockEntity press, int in, int out, Recipe<?> recipe) {
        BlockEntity be = (BlockEntity) (Object) press;
        Container c = (Container) (Object) press;
        if (be.getLevel() == null) {
            return true;
        }
        return ExtraStations.wineAllowed(be, List.of(c.getItem(in).copyWithCount(1)), recipe.getResultItem(be.getLevel().registryAccess()),
            c.getItem(out));
    }

    @Inject(method = "processMashing", at = @At("HEAD"))
    private static void mod_template$takeApples(ApplePressBlockEntity press, ApplePressMashingRecipe recipe, CallbackInfo ci) {
        ExtraStations.pressTake((BlockEntity) (Object) press, 0);
    }

    @Inject(method = "processFermenting", at = @At("HEAD"))
    private static void mod_template$takeMash(ApplePressBlockEntity press, ApplePressFermentingRecipe recipe, CallbackInfo ci) {
        ExtraStations.pressTake((BlockEntity) (Object) press, 1);
    }

    @ModifyExpressionValue(method = {"processMashing", "processFermenting"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack mod_template$starredDrink(ItemStack made) {
        return ExtraStations.pressMade(made);
    }
}

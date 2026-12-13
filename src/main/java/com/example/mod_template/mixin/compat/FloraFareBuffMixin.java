package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.FloraFareStars;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.tend1tnuy.florafare.food.FoodBuffData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** FloraFare's buff of a stack, made better by its stars and the cook's bonus ({@link FloraFareStars}). */
@Pseudo
@Mixin(targets = "net.tend1tnuy.florafare.food.FoodBuffManager", remap = false)
abstract class FloraFareBuffMixin {

    @ModifyReturnValue(method = "getConfig",
        at = @At("RETURN"), remap = false)
    private static FoodBuffData mod_template$starredBuff(FoodBuffData base, ItemStack stack) {
        return FloraFareStars.forStack(base, stack);
    }
}

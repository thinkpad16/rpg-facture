package com.example.mod_template.mixin;

import com.example.mod_template.cook.StationHand;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Furnace, smoker and blast furnace: a dish above the cook level of whoever last opened the furnace is not cooked —
 * the furnace stays cold, as if it had no recipe for it. Anything that is no dish (ores, raw harvests) burns as ever.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class FurnaceLockMixin {

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;canBurn(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/item/crafting/RecipeHolder;Lnet/minecraft/core/NonNullList;I)Z"))
    private static boolean mod_template$lockedDish(RegistryAccess access, RecipeHolder<?> recipe, NonNullList<ItemStack> items,
                                                   int max, Operation<Boolean> original,
                                                   @Local(argsOnly = true) AbstractFurnaceBlockEntity furnace) {
        if (recipe != null && !StationHand.mayCook(furnace, recipe.value().getResultItem(access))) {
            return false;
        }
        return original.call(access, recipe, items, max);
    }
}

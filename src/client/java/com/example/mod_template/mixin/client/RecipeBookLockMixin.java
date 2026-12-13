package com.example.mod_template.mixin.client;

import com.example.mod_template.client.unlock.ClientUnlocks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.stats.RecipeBook;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The recipe book does not know a recipe for a dish that is not open to the player yet. */
@Mixin(RecipeCollection.class)
abstract class RecipeBookLockMixin {

    @WrapOperation(method = {"updateKnownRecipes", "canCraft"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/stats/RecipeBook;contains(Lnet/minecraft/world/item/crafting/RecipeHolder;)Z"))
    private boolean mod_template$lockedDish(RecipeBook book, RecipeHolder<?> recipe, Operation<Boolean> original) {
        return original.call(book, recipe) && ClientUnlocks.open(recipe);
    }
}

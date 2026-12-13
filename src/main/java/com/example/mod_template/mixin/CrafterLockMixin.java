package com.example.mod_template.mixin;

import com.example.mod_template.unlock.Unlocks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CrafterBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The crafter has no cook behind it: it makes only dishes open to everyone. */
@Mixin(CrafterBlock.class)
abstract class CrafterLockMixin {

    @ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack mod_template$onlyOpenDishes(ItemStack result) {
        return Unlocks.canCook(null, result) ? result : ItemStack.EMPTY;
    }
}

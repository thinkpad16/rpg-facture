package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The crafting result already shows the stars the dish will have ({@link CookRules#dish}); works for the 2×2 grid too. */
@Mixin(CraftingMenu.class)
abstract class CraftingStarsMixin {

    @ModifyExpressionValue(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble(Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack mod_template$starredDish(ItemStack result, @Local(argsOnly = true) Player player,
                                                      @Local(argsOnly = true) CraftingContainer grid) {
        if (!com.example.mod_template.unlock.Unlocks.canCook(player, result)) {
            return ItemStack.EMPTY; // the dish is not open to this player yet: the recipe does not exist for them
        }
        if (!(player instanceof ServerPlayer sp) || result.isEmpty()) {
            return result;
        }
        String key = CookRules.key(result);
        return CookRules.dish(sp, grid.getItems(), result, CookRules.Station.GRID, CookRules.seed(sp, key, 0)).applyTo(result);
    }
}

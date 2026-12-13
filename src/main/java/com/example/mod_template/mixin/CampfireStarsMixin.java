package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A campfire keeps the stars of what is roasted on it; «Вогнище мандрівника» may add one when a cook puts food on. */
@Mixin(CampfireBlockEntity.class)
abstract class CampfireStarsMixin {

    @Shadow
    @Final
    private NonNullList<ItemStack> items;

    @Shadow
    @Final
    private int[] cookingProgress;

    @ModifyExpressionValue(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/CampfireCookingRecipe;assemble(Lnet/minecraft/world/item/crafting/SingleRecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack mod_template$keepStars(ItemStack result, @Local(argsOnly = true) SingleRecipeInput input) {
        return CookRules.carry(input.item(), result);
    }

    @WrapMethod(method = "placeFood")
    private boolean mod_template$travelersFire(LivingEntity entity, ItemStack stack, int cookTime, Operation<Boolean> original) {
        net.minecraft.world.level.Level level = ((CampfireBlockEntity) (Object) this).getLevel();
        if (level != null && !level.isClientSide()) {
            ItemStack result = level.getRecipeManager()
                .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING,
                    new SingleRecipeInput(stack), level)
                .map(h -> h.value().getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
            if (!com.example.mod_template.unlock.Unlocks.canCook(
                    entity instanceof net.minecraft.world.entity.player.Player p ? p : null, result)) {
                return false; // not open to this cook yet
            }
        }
        boolean placed = original.call(entity, stack, cookTime);
        if (placed && entity instanceof ServerPlayer cook && CookRules.isCook(cook)) {
            for (int i = 0; i < items.size(); i++) {
                if (!items.get(i).isEmpty() && cookingProgress[i] == 0) {
                    CookRules.campfirePlaced(cook, items.get(i));
                    break;
                }
            }
        }
        return placed;
    }
}

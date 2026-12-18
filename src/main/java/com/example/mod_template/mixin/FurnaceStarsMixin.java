package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Furnace, smoker, blast furnace: what comes out keeps the stars of what went in (and stalls on different stars). */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class FurnaceStarsMixin {

    @ModifyExpressionValue(method = {"canBurn", "burn"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/crafting/Recipe;getResultItem(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack mod_template$keepStars(ItemStack result, @Local(argsOnly = true) NonNullList<ItemStack> items) {
        return com.example.mod_template.mining.OreQuality.carryVanillaFurnace(items.get(0), CookRules.carry(items.get(0), result));
    }
}

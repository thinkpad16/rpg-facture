package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.ExtraStations;
import com.example.mod_template.cook.StationCooking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.satisfy.vinery.core.recipe.FermentationBarrelRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vinery fermentation barrel (slot 0 juice, 1–3 ingredients, 4 bottle, 5 the wine): the wine gets the stars of what
 * went in ({@link ExtraStations#wine}); wines of different stars never pile up, and the barrel works faster for the
 * owner's «Похідна кухня».
 */
@Pseudo
@Mixin(targets = "net.satisfy.vinery.core.block.entity.FermentationBarrelBlockEntity")
abstract class VineryBarrelMixin {

    @ModifyReturnValue(method = "canCraft", at = @At("RETURN"))
    private boolean mod_template$keepStarsApart(boolean can, FermentationBarrelRecipe recipe, RegistryAccess access) {
        if (!can) {
            return false;
        }
        BlockEntity be = (BlockEntity) (Object) this;
        Container c = (Container) this;
        return ExtraStations.wineAllowed(be, ExtraStations.slots(c, 0, 3), recipe.getResultItem(access), c.getItem(5));
    }

    @ModifyExpressionValue(method = "craft", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack mod_template$starredWine(ItemStack wine) {
        return ExtraStations.wine((BlockEntity) (Object) this, ExtraStations.slots((Container) this, 0, 3), wine);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private static void mod_template$fieldKitchen(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                                  net.satisfy.vinery.core.block.entity.FermentationBarrelBlockEntity barrel,
                                                  CallbackInfo ci) {
        StationCooking.speedUp((BlockEntity) (Object) barrel, "fermentationTime");
    }
}

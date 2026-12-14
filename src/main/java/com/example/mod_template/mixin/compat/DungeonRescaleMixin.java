package com.example.mod_template.mixin.compat;

import com.example.mod_template.compat.ItemLevels;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dungeon Difficulty's {@code rescale} (its {@code /power_level} command, smithing upgrades) wipes a piece's stats back
 * to the item's own and scales them anew: our stars, the smith's perks and set gems would be lost. They are carried over
 * onto the new level ({@link ItemLevels#beforeRescale}, {@link ItemLevels#afterRescale}).
 */
@Pseudo
@Mixin(targets = "net.dungeon_difficulty.logic.ItemScaling", remap = false)
abstract class DungeonRescaleMixin {

    @Inject(method = "rescale", at = @At("HEAD"), remap = false)
    private static void mod_template$keepBonuses(ItemStack stack, int level, CallbackInfo ci) {
        ItemLevels.beforeRescale(stack);
    }

    @Inject(method = "rescale", at = @At("TAIL"), remap = false)
    private static void mod_template$restoreBonuses(ItemStack stack, int level, CallbackInfo ci) {
        ItemLevels.afterRescale(stack);
    }
}

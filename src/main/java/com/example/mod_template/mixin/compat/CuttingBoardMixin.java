package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.PotCooking;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Farmer's Delight cutting board: the cut pieces keep the stars of what was cut; «Гострий ніж» adds a portion. */
@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity", remap = false)
abstract class CuttingBoardMixin {

    @WrapMethod(method = "processStoredItemUsingTool", remap = false)
    private boolean mod_template$cut(ItemStack tool, Player player, Operation<Boolean> original) {
        vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity board =
            (vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity) (Object) this;
        return PotCooking.cut(board.getStoredItem().copy(), player, () -> original.call(tool, player));
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.gather.Satchel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntity.class)
abstract class HarvestPickupMixin {
    // Preserve vanilla pickup delay, ownership, statistics and leftover handling.
    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean modTemplate$storeHarvest(Inventory inventory, ItemStack stack, Operation<Boolean> original) {
        if (inventory.player instanceof ServerPlayer player && !player.isShiftKeyDown()) {
            Satchel.collectSeeds(player, stack);
            if (!stack.isEmpty()) Satchel.collect(player, stack, true);
            if (stack.isEmpty()) return true;
        }
        return original.call(inventory, stack);
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.farmer.PickHarvest;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Some mods put the picked fruit straight into the picker's inventory: grade it on the way in ({@link PickHarvest}). */
@Mixin(Inventory.class)
abstract class PickedIntoInventoryMixin {

    @Shadow
    @Final
    public Player player;

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"))
    private void mod_template$gradePickedItem(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (PickHarvest.active() && PickHarvest.isPicker(player)) {
            PickHarvest.produced(stack, null);
        } else if (com.example.mod_template.farmer.RanchWork.isWorker(player)) {
            com.example.mod_template.farmer.RanchWork.produced(stack);
        } else if (com.example.mod_template.cook.CarryWork.isWorker(player)) {
            com.example.mod_template.cook.CarryWork.produced(stack);
        }
    }
}

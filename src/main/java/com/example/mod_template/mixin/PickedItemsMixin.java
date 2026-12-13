package com.example.mod_template.mixin;

import com.example.mod_template.farmer.PickHarvest;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Items dropped into the world while a farmer picks a crop or tends an animal are the product: grade them. */
@Mixin(ServerLevel.class)
abstract class PickedItemsMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void mod_template$gradePickedDrop(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ItemEntity item && PickHarvest.active()) {
            PickHarvest.produced(item.getItem(), null);
        } else if (entity instanceof ItemEntity item && com.example.mod_template.farmer.RanchWork.active()) {
            com.example.mod_template.farmer.RanchWork.produced(item.getItem());
        } else if (entity instanceof ItemEntity item && com.example.mod_template.cook.CarryWork.active()) {
            com.example.mod_template.cook.CarryWork.produced(item.getItem());
        }
    }
}

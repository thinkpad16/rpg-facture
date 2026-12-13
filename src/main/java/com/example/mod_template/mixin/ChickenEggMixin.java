package com.example.mod_template.mixin;

import com.example.mod_template.farmer.RanchWork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An egg laid by a chicken a farmer raised gets stars by its pedigree ({@link RanchWork#laid}). */
@Mixin(Chicken.class)
abstract class ChickenEggMixin {

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/animal/Chicken;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity mod_template$layEgg(Chicken chicken, ItemLike item, Operation<ItemEntity> original) {
        ItemEntity egg = original.call(chicken, item);
        if (egg != null && !chicken.level().isClientSide()) {
            ItemStack stack = egg.getItem().copy();
            RanchWork.laid(chicken, stack);
            egg.setItem(stack);
        }
        return egg;
    }
}

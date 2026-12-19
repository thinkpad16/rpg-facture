package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.ExtraStations;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Eternal Starlight drying rack: what dries keeps its stars ({@link ExtraStations#dried}). */
@Pseudo
@Mixin(targets = "cn.leolezury.eternalstarlight.common.block.entity.DryingRackBlockEntity", remap = false)
abstract class DryingRackMixin {

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lcn/leolezury/eternalstarlight/common/block/entity/DryingRackBlockEntity;setItem", remap = false), remap = false)
    private static void mod_template$driedKeepsStars(cn.leolezury.eternalstarlight.common.block.entity.DryingRackBlockEntity rack, ItemStack dried, Operation<Void> original) {
        original.call(rack, ExtraStations.dried((BlockEntity) (Object) rack, dried));
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** «Опудало»: near a farmer with it, or near a golden scarecrow, nobody tramples the farmland. */
@Mixin(FarmBlock.class)
abstract class FarmTrampleMixin {

    @WrapOperation(method = "fallOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/FarmBlock;turnToDirt(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void mod_template$scarecrow(Entity entity, BlockState state, Level level, BlockPos pos, Operation<Void> original) {
        if (!level.isClientSide() && (FarmerPerks.scarecrowNear(level, pos)
            || com.example.mod_template.royal.RoyalContent.scarecrowNear(level, pos))) {
            return;
        }
        original.call(entity, state, level, pos);
    }
}

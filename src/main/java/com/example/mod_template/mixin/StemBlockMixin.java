package com.example.mod_template.mixin;

import com.example.mod_template.farmer.TendedFarmlandBlock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Melon and pumpkin stems can be planted on tended farmland. */
@Mixin(StemBlock.class)
abstract class StemBlockMixin {

    @WrapOperation(method = "mayPlaceOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean mod_template$plantOnTendedFarmland(BlockState state, Block block, Operation<Boolean> original) {
        return original.call(state, block) || (block == Blocks.FARMLAND && state.getBlock() instanceof TendedFarmlandBlock);
    }
}

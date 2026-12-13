package com.example.mod_template.mixin;

import com.example.mod_template.farmer.TendedFarmlandBlock;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Crops grow on tended farmland as on farmland, and faster the richer it is. */
@Mixin(CropBlock.class)
abstract class CropBlockMixin {

    @WrapOperation(method = "mayPlaceOn", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean mod_template$plantOnTendedFarmland(BlockState state, Block block, Operation<Boolean> original) {
        return original.call(state, block) || (block == Blocks.FARMLAND && state.getBlock() instanceof TendedFarmlandBlock);
    }

    @WrapOperation(method = "getGrowthSpeed", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private static boolean mod_template$tendedFarmlandIsFarmland(BlockState state, Block block, Operation<Boolean> original) {
        return original.call(state, block) || (block == Blocks.FARMLAND && state.getBlock() instanceof TendedFarmlandBlock);
    }

    @ModifyReturnValue(method = "getGrowthSpeed", at = @At("RETURN"))
    private static float mod_template$fertileSoilGrowsFaster(float speed, Block block, BlockGetter level, BlockPos pos) {
        BlockState soil = level.getBlockState(pos.below());
        return soil.getBlock() instanceof TendedFarmlandBlock ? speed * TendedFarmlandBlock.growthMultiplier(soil) : speed;
    }
}

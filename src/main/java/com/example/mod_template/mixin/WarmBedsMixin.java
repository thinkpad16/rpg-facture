package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** «Теплі грядки»: a crop set in the dark near the farmer lives there, though vanilla wants light 8 or the sky. */
@Mixin(CropBlock.class)
abstract class WarmBedsMixin {

    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean mod_template$warmBeds(boolean survives, BlockState state, LevelReader reader, BlockPos pos) {
        if (survives || !(reader instanceof Level level) || !(level.getBlockState(pos.below()).getBlock() instanceof FarmBlock)) {
            return survives;
        }
        return FarmerPerks.warmSpot(level, pos);
    }
}

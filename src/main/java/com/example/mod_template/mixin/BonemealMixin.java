package com.example.mod_template.mixin;

import com.example.mod_template.farmer.BonemealMarks;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.FarmerRules;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bone meal (by hand or from a dispenser) marks the crop or melon/pumpkin stem it made grow; see {@link BonemealMarks}. */
@Mixin(BoneMealItem.class)
abstract class BonemealMixin {

    @ModifyReturnValue(method = "growCrop", at = @At("RETURN"))
    private static boolean mod_template$markCrop(boolean grew, ItemStack stack, Level level, BlockPos pos) {
        if (grew && level instanceof ServerLevel server
            && (CropCatalog.identify(server.getBlockState(pos)) != null || FarmerRules.isStem(server.getBlockState(pos)))) {
            BonemealMarks.mark(server, pos);
        }
        return grew;
    }
}

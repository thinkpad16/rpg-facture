package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;

/** «Глибока оранка»: the farmer's hoe tills an area. */
@Mixin(HoeItem.class)
abstract class FarmToolsMixin {

    @WrapMethod(method = "useOn")
    private InteractionResult mod_template$deepTilling(UseOnContext context, Operation<InteractionResult> original) {
        Block before = context.getLevel().getBlockState(context.getClickedPos()).getBlock();
        InteractionResult result = original.call(context);
        if (result.consumesAction() && context.getPlayer() instanceof ServerPlayer farmer
            && context.getLevel() instanceof ServerLevel level) {
            FarmerPerks.deepTilling(farmer, level, context.getClickedPos(), before, context.getHorizontalDirection());
        }
        return result;
    }
}

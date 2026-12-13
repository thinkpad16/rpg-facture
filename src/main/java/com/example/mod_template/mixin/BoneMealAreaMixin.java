package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;

/** «Щедра земля»: the farmer's bone meal feeds the crops around too. */
@Mixin(BoneMealItem.class)
abstract class BoneMealAreaMixin {

    @WrapMethod(method = "useOn")
    private InteractionResult mod_template$generousEarth(UseOnContext context, Operation<InteractionResult> original) {
        InteractionResult result = original.call(context);
        if (result.consumesAction() && context.getPlayer() instanceof ServerPlayer farmer
            && context.getLevel() instanceof ServerLevel level) {
            FarmerPerks.generousEarth(farmer, level, context.getClickedPos());
        }
        return result;
    }
}

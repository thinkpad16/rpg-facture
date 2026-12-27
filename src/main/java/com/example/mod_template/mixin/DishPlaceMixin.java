package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.cook.DishMarks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;

/** A starred cake, pie or feast put on the table keeps its stars ({@link DishMarks}); a wild plant placed by hand is marked. */
@Mixin(BlockItem.class)
abstract class DishPlaceMixin {

    @WrapMethod(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;")
    private InteractionResult mod_template$placeDish(BlockPlaceContext context, Operation<InteractionResult> original) {
        if (com.example.mod_template.cook.CookSeal.isPending(context.getItemInHand())) {
            // on the table the dish would lose the seal it waits for
            if (context.getPlayer() != null && !context.getLevel().isClientSide) {
                context.getPlayer().displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("message.mod_template.cook.legend.place"), true);
            }
            return InteractionResult.FAIL;
        }
        ItemStack dish = context.getItemInHand().copy();
        BlockPos pos = context.getClickedPos();
        InteractionResult result = original.call(context);
        if (result.consumesAction() && context.getLevel() instanceof ServerLevel level && CookRules.isDishBlock(dish)) {
            DishMarks.placed(level, pos, dish, context.getPlayer());
        }
        if (result.consumesAction() && context.getLevel() instanceof ServerLevel level && context.getPlayer() != null) {
            // a wild plant put down by hand is no longer wild (gather/WildForage)
            com.example.mod_template.gather.WildForage.placed(level, pos);
        }
        return result;
    }
}

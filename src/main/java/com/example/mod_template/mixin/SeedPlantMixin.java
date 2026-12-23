package com.example.mod_template.mixin;

import com.example.mod_template.farmer.SeedSelection;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockItem.class)
abstract class SeedPlantMixin {
    @WrapMethod(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;")
    private InteractionResult mod_template$plantSeed(BlockPlaceContext context, Operation<InteractionResult> original) {
        ItemStack held = context.getItemInHand();
        if (!(context.getLevel() instanceof ServerLevel level) || !SeedSelection.plantable(held)) {
            return original.call(context);
        }
        BlockPos pos = context.getClickedPos().immutable();
        ItemStack seed = held.copyWithCount(1);
        var genome = com.example.mod_template.farmer.SeedBreeding.read(seed);
        boolean singleUse = genome != null && (!(context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer farmer)
            || !com.example.mod_template.farmer.SeedBreeding.canKeep(farmer,seed));
        if (singleUse && !genome.stable()) {
            if (context.getPlayer() != null) context.getPlayer().displayClientMessage(
                com.example.mod_template.farmer.SeedBreeding.text("locked"),true);
            return InteractionResult.FAIL;
        }
        InteractionResult result = original.call(context);
        if (result.consumesAction() && level.getBlockState(pos).is(((BlockItem) seed.getItem()).getBlock())) {
            SeedSelection.planted(level, pos, seed, singleUse);
            if (singleUse && context.getPlayer() != null) context.getPlayer().displayClientMessage(
                com.example.mod_template.farmer.SeedBreeding.text("single"),true);
        }
        return result;
    }
}

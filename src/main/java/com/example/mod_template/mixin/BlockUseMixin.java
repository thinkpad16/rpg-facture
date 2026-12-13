package com.example.mod_template.mixin;

import com.example.mod_template.farmer.PickHarvest;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Every right click on a block — with an item or with an empty hand, from any mod — passes through these two methods,
 * so this is where a farmer's pick of a bush, vine or fruit tree starts and ends ({@link PickHarvest}).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockUseMixin {

    @WrapMethod(method = "useItemOn")
    private ItemInteractionResult mod_template$pickWithItem(ItemStack stack, Level level, Player player, InteractionHand hand,
                                                           BlockHitResult hit, Operation<ItemInteractionResult> original) {
        com.example.mod_template.cook.StationHand.used(level.getBlockEntity(hit.getBlockPos()), player);
        boolean dish = com.example.mod_template.cook.DishMarks.beginServing(level, hit.getBlockPos(), player);
        boolean hive = !level.isClientSide() && ((BlockState) (Object) this).getBlock() instanceof net.minecraft.world.level.block.BeehiveBlock
            && com.example.mod_template.farmer.RanchWork.beginHive(player);
        ItemStack before = hive ? player.getItemInHand(hand).copy() : ItemStack.EMPTY;
        PickHarvest.begin(level, player, hit.getBlockPos(), (BlockState) (Object) this);
        try {
            ItemInteractionResult result = original.call(stack, level, player, hand, hit);
            ItemStack after = player.getItemInHand(hand);
            if (hive && !after.isEmpty() && after.getItem() != before.getItem()) {
                com.example.mod_template.farmer.RanchWork.produced(after);
            }
            return result;
        } finally {
            PickHarvest.end();
            if (hive) {
                com.example.mod_template.farmer.RanchWork.end();
            }
            if (dish) {
                com.example.mod_template.cook.DishMarks.endServing(level, hit.getBlockPos());
            }
        }
    }

    @WrapMethod(method = "useWithoutItem")
    private InteractionResult mod_template$pickByHand(Level level, Player player, BlockHitResult hit,
                                                     Operation<InteractionResult> original) {
        com.example.mod_template.cook.StationHand.used(level.getBlockEntity(hit.getBlockPos()), player);
        boolean dish = com.example.mod_template.cook.DishMarks.beginServing(level, hit.getBlockPos(), player);
        PickHarvest.begin(level, player, hit.getBlockPos(), (BlockState) (Object) this);
        try {
            return original.call(level, player, hit);
        } finally {
            PickHarvest.end();
            if (dish) {
                com.example.mod_template.cook.DishMarks.endServing(level, hit.getBlockPos());
            }
        }
    }
}

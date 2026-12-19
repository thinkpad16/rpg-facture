package com.example.mod_template.mixin.compat;

import com.chefmooon.frightsdelight.common.block.AbstractMoldBlock;
import com.example.mod_template.cook.CarryWork;
import com.example.mod_template.cook.ExtraStations;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Frights Delight candy molds (lollipops, ring candy): the syrup poured in gives its stars to the candy taken out
 * once it hardens ({@link ExtraStations}). The candy is made in code, so the take is carried like a served dish.
 */
@Pseudo
@Mixin(targets = {"com.chefmooon.frightsdelight.common.block.LollipopMoldBlock",
    "com.chefmooon.frightsdelight.common.block.RingCandyMoldBlock"})
abstract class CandyMoldMixin {

    @WrapMethod(method = "useItemOn")
    private ItemInteractionResult mod_template$starredCandy(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                            Player player, InteractionHand hand, BlockHitResult hit,
                                                            Operation<ItemInteractionResult> original) {
        if (level.isClientSide()) {
            return original.call(stack, state, level, pos, player, hand, hit);
        }
        ItemStack held = stack.copy();
        boolean hardened = state.getValue(AbstractMoldBlock.HARDENED);
        boolean carry = hardened && ExtraStations.moldCollect(level.getBlockEntity(pos), player);
        ItemInteractionResult result;
        try {
            result = original.call(stack, state, level, pos, player, hand, hit);
        } finally {
            if (carry) {
                CarryWork.end();
            }
        }
        BlockState after = level.getBlockState(pos);
        if (after.hasProperty(AbstractMoldBlock.SYRUP_TYPE) && after.getValue(AbstractMoldBlock.SYRUP_TYPE) != state.getValue(AbstractMoldBlock.SYRUP_TYPE)
            && level.getBlockEntity(pos) != null) {
            boolean filled = after.getValue(AbstractMoldBlock.SYRUP_TYPE) != com.chefmooon.frightsdelight.common.data.types.Syrups.EMPTY;
            ExtraStations.moldFilled(level.getBlockEntity(pos), held, filled);
        }
        return result;
    }
}

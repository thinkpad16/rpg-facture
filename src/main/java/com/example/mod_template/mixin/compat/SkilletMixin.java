package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.CarryWork;
import com.example.mod_template.cook.CookBonus;
import com.example.mod_template.farmer.CropQuality;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Farmer's Delight skillet: what is fried keeps its stars. */
@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.entity.SkilletBlockEntity", remap = false)
abstract class SkilletMixin {

    @WrapMethod(method = "addItemToCook", remap = false)
    private ItemStack mod_template$lockedFry(ItemStack stack, net.minecraft.world.entity.player.Player player,
                                            Operation<ItemStack> original) {
        Level level = ((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).getLevel();
        if (level != null && !level.isClientSide()) {
            ItemStack result = level.getRecipeManager()
                .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING,
                    new net.minecraft.world.item.crafting.SingleRecipeInput(stack), level)
                .map(h -> h.value().getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
            if (!com.example.mod_template.unlock.Unlocks.canCook(player, result)) {
                return stack; // not open to this cook yet: the pan takes nothing
            }
        }
        return original.call(stack, player);
    }

    @WrapMethod(method = "cookAndOutputItems", remap = false)
    private void mod_template$fry(ItemStack cooking, Level level, Operation<Void> original) {
        boolean carry = !level.isClientSide() && CropQuality.isGraded(cooking)
            && CarryWork.begin(CropQuality.readFromStack(cooking), CookBonus.read(cooking), null, 0, 0);
        try {
            original.call(cooking, level);
        } finally {
            if (carry) {
                CarryWork.end();
            }
        }
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.smith.SmithCombat;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** «Незламний»: armour made by the smith with it never breaks, it stops at its last point. */
@Mixin(ItemStack.class)
public abstract class SmithUnbreakableMixin {

    @ModifyVariable(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int modTemplate$unbreakable(int amount) {
        return SmithCombat.spareBreak((ItemStack) (Object) this, amount);
    }
}

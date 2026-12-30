package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.brew.BrewBase;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whatever was brewed on honey is drunk quicker, whichever mod the drink comes from. */
@Mixin(ItemStack.class)
public abstract class DrinkSpeedMixin {

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void modTemplate$onHoney(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        int ticks = cir.getReturnValueI();
        int now = ticks <= 4 ? ticks : BrewBase.quicker((ItemStack) (Object) this, ticks);
        if (now != ticks) {
            cir.setReturnValue(now);
        }
    }
}

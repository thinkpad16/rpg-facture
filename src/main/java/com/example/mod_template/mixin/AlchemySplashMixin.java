package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.Alchemy;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** «Розпилювач»: the alchemist's splash potions reach half as far again. */
@Mixin(ThrownPotion.class)
public abstract class AlchemySplashMixin {

    @ModifyConstant(method = "applySplash", constant = @Constant(doubleValue = 4.0))
    private double modTemplate$reach(double value) {
        return value * Alchemy.sprayReach(((ThrownPotion) (Object) this).getOwner());
    }

    @ModifyConstant(method = "applySplash", constant = @Constant(doubleValue = 16.0))
    private double modTemplate$reachSqr(double value) {
        double m = Alchemy.sprayReach(((ThrownPotion) (Object) this).getOwner());
        return value * m * m;
    }
}

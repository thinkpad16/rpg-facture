package com.example.mod_template.mixin;

import com.example.mod_template.smith.SmithCombat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Forged pieces in a fight (see {@link SmithCombat}). */
@Mixin(LivingEntity.class)
public abstract class SmithCombatMixin {

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float modTemplate$smithWork(float amount, DamageSource source) {
        return SmithCombat.hurt((LivingEntity) (Object) this, source, amount);
    }
}

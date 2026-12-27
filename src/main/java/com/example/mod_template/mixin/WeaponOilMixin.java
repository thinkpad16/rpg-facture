package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.WeaponOil;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Weapon oils in a fight (see {@link WeaponOil}): hooked on the damage itself, not on the attack key, so a blow counts
 * however it is dealt, by vanilla or by Better Combat (which never fires Fabric's attack callback).
 */
@Mixin(LivingEntity.class)
public abstract class WeaponOilMixin {

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float modTemplate$blessedOil(float amount, DamageSource source) {
        return WeaponOil.bane((LivingEntity) (Object) this, source, amount);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void modTemplate$oiledBlow(LivingEntity victim, DamageSource source, float amount, Operation<Void> original) {
        original.call(victim, source, amount);
        WeaponOil.struck(victim, source);
        com.example.mod_template.smith.Tempering.struck(victim, source);
    }
}

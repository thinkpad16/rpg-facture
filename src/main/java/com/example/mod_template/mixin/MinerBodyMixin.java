package com.example.mod_template.mixin;

import com.example.mod_template.mining.Mining;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The miner's body: «Пробивач Глибин» (no choking inside blocks), «Залізна витримка» (less harm below Y=0). */
@Mixin(LivingEntity.class)
public abstract class MinerBodyMixin {

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void modTemplate$noChoking(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (self instanceof Player p && source.is(DamageTypes.IN_WALL) && Mining.rank(p, "depth_breaker") > 0) {
            cir.setReturnValue(false);
        }
    }

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float modTemplate$ironEndurance(float amount, DamageSource source) {
        Object self = this;
        if (self instanceof Player p && p.getY() < 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            int r = Mining.rank(p, "iron_endurance");
            if (r > 0) {
                return amount * (1f - 0.05f * r);
            }
        }
        return amount;
    }
}

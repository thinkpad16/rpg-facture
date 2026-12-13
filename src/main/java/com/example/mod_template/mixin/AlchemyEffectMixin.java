package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.Alchemy;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The alchemist's body: «Імунітет» (their own splash potions and poisons do not touch them) and «Стійкий організм»
 * (harmful effects last 10/20/30% shorter on them).
 */
@Mixin(LivingEntity.class)
public abstract class AlchemyEffectMixin {

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"), cancellable = true)
    private void modTemplate$immunity(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (source == self && self instanceof Player p && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL
            && Alchemy.rank(p, "immunity") > 0) {
            cir.setReturnValue(false);
        }
    }

    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance modTemplate$hardyBody(MobEffectInstance effect) {
        Object self = this;
        if (!(self instanceof Player p) || effect.isInfiniteDuration()
            || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL || effect.getEffect().value().isInstantenous()) {
            return effect;
        }
        int r = Alchemy.rank(p, "hardy_body");
        if (r <= 0) {
            return effect;
        }
        int d = Math.max(1, Math.round(effect.getDuration() * (1f - 0.1f * r)));
        return new MobEffectInstance(effect.getEffect(), d, effect.getAmplifier(), effect.isAmbient(), effect.isVisible(),
            effect.showIcon());
    }
}

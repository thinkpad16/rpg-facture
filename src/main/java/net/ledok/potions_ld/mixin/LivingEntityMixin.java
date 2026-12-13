package net.ledok.potions_ld.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.ledok.potions_ld.registry.EffectRegistry;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

/**
 * Milk (and anything else that clears every effect) does not wash off potion sickness.
 * <p>
 * The method is wrapped, not cancelled at its head and rewritten: a head cancel takes the
 * method away from every other mod that hooks it, so only one such mod could ever win - the
 * class effects of Yggdrasil Origins keep themselves through milk the same way. Wrapped, the
 * sickness is set aside, the rest of the chain and vanilla run as usual, and it is put back.
 * It is taken out of the map directly rather than removed, so nothing is told it left: no
 * flicker on the client, no "effect removed" hooks firing for it.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Shadow
    @Final
    private Map<Holder<MobEffect>, MobEffectInstance> activeEffects;

    @WrapMethod(method = "removeAllEffects")
    private boolean potions_ld$keepPotionSickness(Operation<Boolean> original) {
        MobEffectInstance sickness = activeEffects.remove(EffectRegistry.POTION_SICKNESS);
        if (sickness == null) return original.call();
        try {
            return original.call();
        } finally {
            activeEffects.putIfAbsent(EffectRegistry.POTION_SICKNESS, sickness);
        }
    }
}

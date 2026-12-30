package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.BrewedDrinks;
import com.example.mod_template.alchemy.brew.BaseDrink;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Brewed drinks of other mods: see {@link BrewedDrinks}. */
@Mixin(LivingEntity.class)
public abstract class BrewedDrinkMixin {

    @Shadow
    protected ItemStack useItem;

    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void modTemplate$startDrink(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide) {
            BaseDrink.begin(self, useItem);
        }
        BrewedDrinks.begin(useItem);
    }

    @Inject(method = "completeUsingItem", at = @At("RETURN"))
    private void modTemplate$endDrink(CallbackInfo ci) {
        BrewedDrinks.end();
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide) {
            BaseDrink.end(self);
        }
    }

    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private MobEffectInstance modTemplate$brewedEffect(MobEffectInstance e) {
        return BrewedDrinks.scale(e);
    }
}

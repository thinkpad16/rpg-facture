package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.example.mod_template.farmer.Pedigree;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Raised animals near a farmer: «Вівчарський пес» halves what monsters do to them; «Володар Стада» — monsters never
 * kill them.
 */
@Mixin(LivingEntity.class)
abstract class AnimalGuardMixin {

    @WrapMethod(method = "hurt")
    private boolean mod_template$guardHerd(DamageSource source, float amount, Operation<Boolean> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Animal animal && !self.level().isClientSide() && source.getEntity() instanceof Enemy
            && Pedigree.of(animal) > Pedigree.NONE) {
            if (FarmerPerks.farmerNear(self.level(), self.blockPosition(), "sheepdog", 32) != null) {
                amount *= 0.5f;
            }
            if (FarmerPerks.farmerNear(self.level(), self.blockPosition(), "herd_master", 32) != null) {
                amount = Math.min(amount, Math.max(0, self.getHealth() - 1));
            }
        }
        return original.call(source, amount);
    }
}

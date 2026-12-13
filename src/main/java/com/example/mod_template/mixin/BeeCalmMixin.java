package com.example.mod_template.mixin;

import com.example.mod_template.farmer.FarmerPerks;
import com.example.mod_template.farmer.FarmerRules;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Bee;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** «Пасічник»: bees never go after the farmer. */
@Mixin(Mob.class)
abstract class BeeCalmMixin {

    @WrapMethod(method = "setTarget")
    private void mod_template$calmBees(@Nullable LivingEntity target, Operation<Void> original) {
        if ((Object) this instanceof Bee && target instanceof ServerPlayer farmer && FarmerRules.isFarmer(farmer)
            && FarmerPerks.rank(farmer, "beekeeper") > 0) {
            return;
        }
        original.call(target);
    }
}

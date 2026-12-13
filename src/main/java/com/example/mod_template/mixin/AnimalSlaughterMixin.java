package com.example.mod_template.mixin;

import com.example.mod_template.farmer.RanchWork;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/** Meat and hides from the loot table of an animal a farmer killed get stars ({@link RanchWork}); equipment does not. */
@Mixin(LivingEntity.class)
abstract class AnimalSlaughterMixin {

    @WrapMethod(method = "dropFromLootTable")
    private void mod_template$slaughter(DamageSource source, boolean hitByPlayer, Operation<Void> original) {
        if (!((Object) this instanceof Animal animal) || !(source.getEntity() instanceof Player killer)
            || !RanchWork.begin(killer, animal, RanchWork.Kind.SLAUGHTER)) {
            original.call(source, hitByPlayer);
            return;
        }
        try {
            original.call(source, hitByPlayer);
        } finally {
            RanchWork.end();
        }
    }
}

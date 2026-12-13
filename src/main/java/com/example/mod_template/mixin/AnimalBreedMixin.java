package com.example.mod_template.mixin;

import com.example.mod_template.farmer.RanchWork;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** A calf bred by a farmer is raised by them ({@link RanchWork#bred}). */
@Mixin(Animal.class)
abstract class AnimalBreedMixin {

    @WrapMethod(method = "finalizeSpawnChildFromBreeding")
    private void mod_template$raised(ServerLevel level, Animal mate, @Nullable AgeableMob baby, Operation<Void> original) {
        Animal self = (Animal) (Object) this;
        ServerPlayer farmer = self.getLoveCause() != null ? self.getLoveCause() : mate.getLoveCause();
        original.call(level, mate, baby);
        if (farmer != null) {
            RanchWork.bred(level, self, mate, baby, farmer);
        }
    }
}

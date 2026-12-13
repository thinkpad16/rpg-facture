package com.example.mod_template.mixin;

import com.example.mod_template.gather.Gathering;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What a gatherer's finished harvest drops passes {@link Gathering#drop}: the perks, then the satchel. */
@Mixin(ServerLevel.class)
abstract class GatherDropMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void mod_template$gatherDrop(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Gathering.active() && entity instanceof ItemEntity item) {
            ItemStack left = Gathering.drop(item.getItem());
            if (left.isEmpty()) {
                cir.setReturnValue(true);
            } else {
                item.setItem(left);
            }
        }
    }
}

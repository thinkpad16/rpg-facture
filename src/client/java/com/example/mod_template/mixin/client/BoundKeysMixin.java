package com.example.mod_template.mixin.client;

import com.example.mod_template.client.BoundKeys;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The mod's texts name the keys the player really uses ({@link BoundKeys}). */
@Mixin(ClientLanguage.class)
abstract class BoundKeysMixin {

    @Inject(method = "getOrDefault", at = @At("RETURN"), cancellable = true)
    private void mod_template$boundKeys(String key, String fallback, CallbackInfoReturnable<String> cir) {
        String text = cir.getReturnValue();
        String named = BoundKeys.apply(key, text);
        if (named != text) {
            cir.setReturnValue(named);
        }
    }
}

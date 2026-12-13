package com.example.mod_template.mixin;

import com.example.mod_template.smith.SmithPerks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** «Щитоносець»: a blocking shield is not worn with 10/20%. */
@Mixin(Player.class)
public abstract class SmithShieldMixin {

    @Inject(method = "hurtCurrentlyUsedShield", at = @At("HEAD"), cancellable = true)
    private void modTemplate$shieldbearer(float damage, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        int r = SmithPerks.rank(self, "shieldbearer");
        if (r > 0 && self.getRandom().nextInt(100) < 10 * r) {
            ci.cancel();
        }
    }
}

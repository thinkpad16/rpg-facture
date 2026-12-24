package com.example.mod_template.mixin.compat;

import com.example.mod_template.starfall.Starfall;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eden_LD leaves a tenth of the damage between players; in the star's zone it is the zone's own share instead. */
@Pseudo
@Mixin(targets = "net.ledok.eden_ld.combat.PvpDamage", remap = false)
abstract class EdenPvpDamageMixin {

    @Inject(method = "apply", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void mod_template$starZone(Player player, DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (source.getEntity() instanceof Player other && Starfall.fight(player, other)) {
            cir.setReturnValue(Starfall.damage(amount));
        }
    }
}

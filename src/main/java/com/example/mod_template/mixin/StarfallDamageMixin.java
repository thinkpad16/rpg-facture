package com.example.mod_template.mixin;

import com.example.mod_template.starfall.Starfall;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Half the damage between players in the star's zone. Where Eden_LD keeps its own share, that share is changed instead. */
@Mixin(Player.class)
abstract class StarfallDamageMixin {

    @Unique
    private static final boolean MOD_TEMPLATE$EDEN = FabricLoader.getInstance().isModLoaded("eden_ld");

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float mod_template$starZone(float amount, DamageSource source) {
        return !MOD_TEMPLATE$EDEN && source.getEntity() instanceof Player other && Starfall.fight((Player) (Object) this, other)
            ? Starfall.damage(amount) : amount;
    }
}

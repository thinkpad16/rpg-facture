package com.example.mod_template.mixin;

import com.example.mod_template.starfall.Starfall;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Team;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In the star's zone players may fight whatever the server's rule says; a team without friendly fire stays safe. */
@Mixin(value = ServerPlayer.class, priority = 1500)
abstract class StarfallPvpMixin {

    @Inject(method = "canHarmPlayer", at = @At("HEAD"), cancellable = true)
    private void mod_template$starZone(Player other, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (Starfall.fight(self, other)) {
            Team team = self.getTeam();
            cir.setReturnValue(team == null || !team.isAlliedTo(other.getTeam()) || team.isAllowFriendlyFire());
        }
    }
}

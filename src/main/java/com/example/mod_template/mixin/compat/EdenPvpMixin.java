package com.example.mod_template.mixin.compat;

import com.example.mod_template.starfall.Starfall;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eden_LD asks every player whether they want to fight. Inside the star's zone the answer is yes for both, and the switch
 * does nothing; its duels and its safety of party mates are asked as always, before this.
 */
@Pseudo
@Mixin(targets = "net.ledok.eden_ld.combat.PlayerPvp", remap = false)
abstract class EdenPvpMixin {

    /** Set while Eden weighs two players against each other: both must be inside, not only the one it asks about. */
    @Unique
    private static Boolean mod_template$both;
    @Unique
    private static Object mod_template$on;

    @Inject(method = "relation", at = @At("HEAD"), remap = false, require = 0)
    private static void mod_template$look(MinecraftServer server, Entity where, UUID one, UUID other, boolean flag, CallbackInfoReturnable<Object> cir) {
        mod_template$both = Starfall.fight(server, one, other);
    }

    @Inject(method = "relation", at = @At("RETURN"), remap = false, require = 0)
    private static void mod_template$looked(MinecraftServer server, Entity where, UUID one, UUID other, boolean flag, CallbackInfoReturnable<Object> cir) {
        mod_template$both = null;
    }

    @Inject(method = "mode", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void mod_template$starZone(MinecraftServer server, Entity where, CallbackInfoReturnable<Object> cir) {
        if (mod_template$both != null ? mod_template$both : Starfall.inside(where)) {
            if (mod_template$on == null) {
                mod_template$on = mod_template$modeOn();
            }
            if (mod_template$on != null) {
                cir.setReturnValue(mod_template$on);
            }
        }
    }

    @Unique
    private static Object mod_template$modeOn() {
        try {
            return Class.forName("net.ledok.eden_ld.combat.PvpMode").getField("ON").get(null);
        } catch (ReflectiveOperationException e) {
            com.example.mod_template.ModTemplate.LOGGER.error("Eden_LD's PvP modes are not the ones we know: the star's zone keeps its rules", e);
            return null;
        }
    }
}

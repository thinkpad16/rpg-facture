package com.example.mod_template.mixin;

import com.example.mod_template.mining.Mining;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The miner's hands: «Пробивач Глибин» (ordinary ores break at a touch), «Міцна спина» (digging tires less). */
@Mixin(Player.class)
public abstract class MinerHandMixin {

    @Inject(method = "getDestroySpeed", at = @At("RETURN"), cancellable = true)
    private void modTemplate$depthBreaker(BlockState state, CallbackInfoReturnable<Float> cir) {
        Player self = (Player) (Object) this;
        if (state.is(ConventionalBlockTags.ORES) && self.getMainHandItem().is(ItemTags.PICKAXES)
            && Mining.rank(self, "depth_breaker") > 0) {
            cir.setReturnValue(Math.max(cir.getReturnValue(), 1000f));
        }
    }

    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float modTemplate$strongBack(float exhaustion) {
        Player self = (Player) (Object) this;
        // Only reduce block-mining exhaustion (0.005f per break), not sprinting/jumping/combat hunger!
        if (exhaustion <= 0.006f && self.getMainHandItem().is(ItemTags.PICKAXES)) {
            int r = Mining.rank(self, "strong_back");
            if (r > 0) {
                return exhaustion * (1f - 0.1f * r);
            }
        }
        return exhaustion;
    }
}

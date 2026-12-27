package com.example.mod_template.mixin;

import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.Refuse;
import com.example.mod_template.unlock.Unlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A crop is planted only by a farmer who has opened it (seeds, saplings, berries — anything that places a crop). The
 * client checks too, so the plant does not flash into place and vanish. Field crops are open to everyone.
 */
@Mixin(BlockItem.class)
abstract class PlantLockMixin {

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void mod_template$lockedCrop(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = context.getPlayer();
        BlockItem self = (BlockItem) (Object) this;
        if (player == null || Unlocks.canPlant(player, self)) {
            return;
        }
        var genome = com.example.mod_template.farmer.SeedBreeding.read(context.getItemInHand());
        if (genome != null && genome.stable() && com.example.mod_template.farmer.GraftCrops.matchesSeed(
                genome.crops().getFirst(),context.getItemInHand())) return;
        int level = Unlocks.table(player).plantLevel(self);
        if (player instanceof ServerPlayer sp) {
            Refuse.level(sp, "message.mod_template.unlock.plant", Profession.FARMER, level);
        }
        cir.setReturnValue(InteractionResult.FAIL);
    }
}

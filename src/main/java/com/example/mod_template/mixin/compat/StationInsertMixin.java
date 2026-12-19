package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.StationHand;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A station (pot, keg, kettle, barrel…) belongs to the player who last put ingredients into it: every click in an open
 * menu passes here, and if it filled a slot of the station the player has open, they become its owner
 * ({@link StationHand#clicked}).
 */
@Mixin(AbstractContainerMenu.class)
abstract class StationInsertMixin {

    @WrapMethod(method = "clicked")
    private void mod_template$stationOwner(int slotId, int button, ClickType type, Player player, Operation<Void> original) {
        if (!(player instanceof ServerPlayer sp) || !StationHand.watching(sp)) {
            original.call(slotId, button, type, player);
            return;
        }
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        List<ItemStack> before = StationHand.snapshot(menu, player);
        original.call(slotId, button, type, player);
        StationHand.clicked(sp, menu, before);
    }
}

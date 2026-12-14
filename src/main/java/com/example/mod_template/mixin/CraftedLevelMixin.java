package com.example.mod_template.mixin;

import com.example.mod_template.compat.ItemLevels;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gear a player makes in a crafting grid, a smithing table or a furnace comes out at their level ({@link ItemLevels}).
 * Every way of taking a made item calls this before the item moves, shift-click included.
 */
@Mixin(Item.class)
abstract class CraftedLevelMixin {

    @Inject(method = "onCraftedBy", at = @At("HEAD"))
    private void mod_template$makersLevel(ItemStack stack, Level level, Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer maker && ItemLevels.canHaveLevel(stack)) {
            ItemLevels.stamp(maker, stack);
            com.example.mod_template.craft.Maker.sign(stack, maker);
        }
    }
}

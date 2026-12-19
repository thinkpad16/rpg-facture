package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.ExtraStations;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * UbesDelight baking mat: what a player makes on it with a tool is a dish of the ingredients that lay on it
 * ({@link ExtraStations}). The mat remembers the ingredients when work begins, because the stages replace them.
 */
@Pseudo
@Mixin(targets = "com.chefmooon.ubesdelight.common.block.entity.fabric.BakingMatBlockEntityImpl", remap = false)
abstract class BakingMatMixin {

    @Shadow(remap = false)
    public abstract NonNullList<ItemStack> getItems();

    @Inject(method = "processItemUsingTool", at = @At("HEAD"), remap = false)
    private void mod_template$begin(ItemStack tool, Player player, CallbackInfoReturnable<Boolean> cir) {
        ExtraStations.matBegin((BlockEntity) (Object) this, player, getItems());
    }

    @Inject(method = "processItemUsingTool", at = @At("RETURN"), remap = false)
    private void mod_template$end(ItemStack tool, Player player, CallbackInfoReturnable<Boolean> cir) {
        ExtraStations.matEnd();
    }

    @Inject(method = {"addItem", "removeItem"}, at = @At("HEAD"), remap = false)
    private void mod_template$changed(CallbackInfoReturnable<?> cir) {
        ExtraStations.matChanged((BlockEntity) (Object) this);
    }

    @ModifyArg(method = "spawnRolledResults", at = @At(value = "INVOKE",
        target = "Lcom/chefmooon/ubesdelight/common/block/entity/fabric/BakingMatBlockEntityImpl;spawnResults", remap = false),
        index = 0, remap = false)
    private List<ItemStack> mod_template$starred(List<ItemStack> results) {
        return ExtraStations.matResults((BlockEntity) (Object) this, results, getItems());
    }
}

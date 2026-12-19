package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.cook.StationCooking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Herbal Brews tea kettle (slot 0 — the tea, 1–5 — what goes in): the tea gets the stars of what went in
 * ({@link StationCooking}); teas of different stars never pile up in the output slot.
 */
@Pseudo
@Mixin(targets = "net.satisfy.herbalbrews.core.blocks.entity.TeaKettleBlockEntity", remap = false)
abstract class TeaKettleMixin {

    @Unique
    private static final int OUTPUT = 0;

    @Unique
    private List<ItemStack> mod_template$inputs = List.of();

    @Unique
    private List<ItemStack> mod_template$snapshot() {
        Container c = (Container) this;
        List<ItemStack> list = new ArrayList<>(5);
        for (int i = 1; i <= 5; i++) {
            list.add(c.getItem(i).copyWithCount(1));
        }
        return list;
    }

    @ModifyReturnValue(method = "canCraft", at = @At("RETURN"), remap = false)
    private boolean mod_template$keepStarsApart(boolean can, net.satisfy.herbalbrews.core.recipe.TeaKettleRecipe recipe) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (can && self.getLevel() != null && !com.example.mod_template.cook.StationHand.mayCook(self,
                ((net.minecraft.world.item.crafting.Recipe<?>) recipe).getResultItem(self.getLevel().registryAccess()))) {
            return false; // not open to the cook who set the kettle up
        }
        ItemStack waiting = ((Container) this).getItem(OUTPUT);
        if (!can || waiting.isEmpty()) {
            return can;
        }
        CookRules.Outcome next = StationCooking.outcome((BlockEntity) (Object) this, mod_template$snapshot(), waiting.copyWithCount(1));
        return StationCooking.joins(waiting, next);
    }

    @Inject(method = "tick", at = @At("HEAD"), remap = false)
    private void mod_template$fieldKitchen(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                           net.minecraft.world.level.block.state.BlockState state, CallbackInfo ci) {
        StationCooking.speedUp((BlockEntity) (Object) this, "cookingTime");
    }

    @Inject(method = "craft", at = @At("HEAD"), remap = false)
    private void mod_template$rememberInputs(CallbackInfo ci) {
        mod_template$inputs = mod_template$snapshot();
    }

    @ModifyExpressionValue(method = "craft", at = @At(value = "INVOKE",
        target = "Lnet/satisfy/herbalbrews/core/recipe/TeaKettleRecipe;assemble", remap = false), remap = false)
    private ItemStack mod_template$starredTea(ItemStack tea) {
        BlockEntity be = (BlockEntity) (Object) this;
        CookRules.Outcome outcome = StationCooking.outcome(be, mod_template$inputs, tea);
        mod_template$inputs = List.of();
        StationCooking.done(be, outcome, tea);
        return outcome.applyTo(tea);
    }
}

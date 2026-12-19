package com.example.mod_template.mixin.compat;

import com.example.mod_template.cook.MealSynergy;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import net.minecraft.world.entity.player.Player;
import net.tend1tnuy.florafare.component.ActiveFoodBuff;
import net.tend1tnuy.florafare.food.FoodBuffData;
import net.tend1tnuy.florafare.food.FoodSynergyData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The cook's table perks on FloraFare's synergies ({@link MealSynergy}): «Лицарський бенкет» makes the attributes of a
 * synergy stronger when its buffs are applied, «Застільна пісня» makes its duration longer.
 */
@Pseudo
@Mixin(targets = "net.tend1tnuy.florafare.component.PlayerFoodComponent", remap = false)
abstract class FloraFareSynergyMixin {

    @Shadow(remap = false)
    private Player player;

    @WrapMethod(method = "applyBuffEffects", remap = false)
    private void mod_template$banquet(ActiveFoodBuff buff, FoodBuffData data, boolean flag, Operation<Void> original) {
        FoodBuffData use = data;
        if (buff.isSynergy()) {
            use = MealSynergy.scaleAttributes(data, MealSynergy.attributePercent(this.player, buff));
        }
        original.call(buff, use, flag);
    }

    @WrapOperation(method = "updateSynergies",
        at = @At(value = "INVOKE", target = "Lnet/tend1tnuy/florafare/food/FoodSynergyData;duration()I", remap = false),
        remap = false)
    private int mod_template$song(FoodSynergyData data, Operation<Integer> original) {
        int base = original.call(data);
        int percent = MealSynergy.durationPercent(this.player, data);
        return percent <= 0 ? base : (int) Math.round(base * (1 + percent / 100.0));
    }
}

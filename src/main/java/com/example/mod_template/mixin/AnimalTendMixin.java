package com.example.mod_template.mixin;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HerdCare;
import com.example.mod_template.farmer.RanchWork;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A farmer's hand on an animal (shears, a bucket, a bowl…): what the animal gives gets stars ({@link RanchWork}).
 * Dropped items and items put into the inventory are caught by {@link PickedItemsMixin} and
 * {@link PickedIntoInventoryMixin}; a bucket turned into milk right in the hand is caught here.
 */
@Mixin(Mob.class)
abstract class AnimalTendMixin {

    @WrapMethod(method = "interact")
    private InteractionResult mod_template$tendAnimal(Player player, InteractionHand hand, Operation<InteractionResult> original) {
        if (!((Object) this instanceof Animal animal) || !(player instanceof ServerPlayer farmer)) {
            return original.call(player, hand);
        }
        if (HerdCare.interact(farmer, animal, hand)) {
            return InteractionResult.CONSUME;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!held.isEmpty() && animal.isFood(held)) {
            ItemStack food = held.copy();
            InteractionResult result = original.call(player, hand);
            if (result.consumesAction() && (held.getCount() < food.getCount() || farmer.getAbilities().instabuild)) {
                HerdCare.fed(farmer, animal, food);
            }
            return result;
        }
        if (!RanchWork.begin(player, animal, RanchWork.Kind.TEND)) {
            return original.call(player, hand);
        }
        ItemStack before = player.getItemInHand(hand).copy();
        try {
            InteractionResult result = original.call(player, hand);
            ItemStack after = player.getItemInHand(hand);
            if (result.consumesAction() && !after.isEmpty() && after.getItem() != before.getItem()
                && !CropQuality.isGraded(after)) {
                RanchWork.produced(after);
            }
            return result;
        } finally {
            RanchWork.end();
        }
    }
}

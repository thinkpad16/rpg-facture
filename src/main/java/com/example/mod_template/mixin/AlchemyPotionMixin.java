package com.example.mod_template.mixin;

import com.example.mod_template.alchemy.Alchemy;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drinking: «Пояс алхіміка» (faster) and «Чиста колба» (a chance the potion is not used up). */
@Mixin(PotionItem.class)
public abstract class AlchemyPotionMixin {

    @Unique
    private static final ThreadLocal<ItemStack> modTemplate$kept = new ThreadLocal<>();

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void modTemplate$quickBelt(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Alchemy.quickUse(entity, cir.getReturnValue()));
    }

    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void modTemplate$flaskHead(ItemStack stack, Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        modTemplate$kept.set(!level.isClientSide && Alchemy.cleanFlask(entity) ? stack.copyWithCount(1) : null);
    }

    @Inject(method = "finishUsingItem", at = @At("RETURN"), cancellable = true)
    private void modTemplate$flaskReturn(ItemStack stack, Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack kept = modTemplate$kept.get();
        modTemplate$kept.remove();
        if (kept == null || !(entity instanceof Player p) || p.getAbilities().instabuild) {
            return;
        }
        if (stack.isEmpty()) {
            cir.setReturnValue(kept);
            return;
        }
        stack.grow(1);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Items.GLASS_BOTTLE)) {
                inv.getItem(i).shrink(1);
                break;
            }
        }
    }
}

package com.example.mod_template.mixin;

import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.FarmerPerks;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** «Ярмарковий торг»: villagers want fewer farm products from a farmer for the same emeralds. */
@Mixin(Villager.class)
abstract class VillagerFairTradeMixin {

    @Inject(method = "updateSpecialPrices", at = @At("TAIL"))
    private void mod_template$fairTrade(Player player, CallbackInfo ci) {
        int percent = FarmerPerks.fairTradePercent(player);
        if (percent <= 0) {
            return;
        }
        for (MerchantOffer offer : ((Villager) (Object) this).getOffers()) {
            ItemStack cost = offer.getBaseCostA();
            if (CookRules.isRated(cost) && cost.getCount() > 1) {
                offer.addToSpecialPriceDiff(-Math.max(1, Math.round(cost.getCount() * percent / 100f)));
            }
        }
    }
}

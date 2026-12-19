package com.example.mod_template.alchemy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Drinks of other mods the alchemist brewed (Loot n Explore's, of the RPG Series): they give their effects in their own
 * code, so while one is being drunk ({@link #begin}..{@link #end}) every effect given lasts and grows as the brew made it.
 */
public final class BrewedDrinks {

    private static final ThreadLocal<ItemStack> DRINKING = new ThreadLocal<>();

    private BrewedDrinks() {
    }

    public static boolean brewed(ItemStack s) {
        return s != null && !s.isEmpty() && !s.has(DataComponents.POTION_CONTENTS)
            && (PotionGrade.drinkTime(s) != 1f || PotionGrade.drinkAmp(s) > 0);
    }

    public static void begin(ItemStack s) {
        if (brewed(s)) {
            DRINKING.set(s.copy());
        }
    }

    public static void end() {
        DRINKING.remove();
    }

    @Nullable
    public static MobEffectInstance scale(@Nullable MobEffectInstance e) {
        ItemStack drink = DRINKING.get();
        if (drink == null || e == null || e.getEffect().value().isInstantenous() || e.isInfiniteDuration()) {
            return e;
        }
        if (e.getEffect().is(net.ledok.potions_ld.registry.EffectRegistry.POTION_SICKNESS)) {
            return e; // the drawback of a healing potion: stars and concentrates never make it longer or stronger
        }
        int d = Math.max(20, Math.round(e.getDuration() * PotionGrade.drinkTime(drink)));
        int a = Math.min(4, e.getAmplifier() + PotionGrade.drinkAmp(drink));
        return new MobEffectInstance(e.getEffect(), d, a, e.isAmbient(), e.isVisible(), e.showIcon());
    }
}

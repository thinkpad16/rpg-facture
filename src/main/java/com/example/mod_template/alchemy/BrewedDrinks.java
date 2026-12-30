package com.example.mod_template.alchemy;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Drinks of other mods the alchemist brewed (Loot n Explore's, of the RPG Series): they give their effects in their own
 * code, so while one is being drunk ({@link #begin}..{@link #end}) every effect given lasts and grows as the brew made it.
 *
 * <p>What such a drink gives is also known here ({@link #drinkEffects}, {@link #brewedEffects}), so its tooltip can show
 * the time the effect really lasts: Loot n Explore draws its own line with ticks read as seconds (its 4 minutes show as
 * 1:20:00) and knows nothing of the brew.
 */
public final class BrewedDrinks {

    private static final ThreadLocal<ItemStack> DRINKING = new ThreadLocal<>();

    /** Loot n Explore's drinks, dishes and bowls: their effect lasts one minute per quality step (quality 0..3: 1..4 min). */
    public static final int LNE_MINUTE = 1200;
    /** Its best ones (quality 3) also heal to full and give Absorption IV for two minutes. */
    public static final int LNE_ABSORPTION_TICKS = 2400;
    public static final int LNE_ABSORPTION_AMPLIFIER = 3;

    private record LneDrink(Method quality, Field effect) {
    }

    private static final Map<Class<?>, Optional<LneDrink>> LNE = new ConcurrentHashMap<>();

    private BrewedDrinks() {
    }

    public static boolean brewed(ItemStack s) {
        if (s == null || s.isEmpty() || s.has(DataComponents.POTION_CONTENTS) || s.getItem() instanceof WeaponOil) {
            return false;
        }
        if (lneEffects(s.getItem()) != null) {
            return true;
        }
        return PotionGrade.drinkTime(s) != 1f || PotionGrade.drinkAmp(s) > 0;
    }

    /** Whether it is a thing to be drunk (or eaten) for its effects. */
    public static boolean isDrink(ItemStack s) {
        return s.has(DataComponents.POTION_CONTENTS) || s.getItem() instanceof net.ledok.potions_ld.items.PercentageHealItem
            || !drinkEffects(s).isEmpty();
    }

    public static void begin(ItemStack s) {
        if (brewed(s)) {
            DRINKING.set(s.copy());
        }
    }

    public static void end() {
        DRINKING.remove();
    }

    /** An effect given while a brewed drink is being drunk, as its brew makes it. */
    @Nullable
    public static MobEffectInstance scale(@Nullable MobEffectInstance e) {
        ItemStack drink = DRINKING.get();
        return drink == null ? e : scale(e, drink);
    }

    /**
     * One effect of a brewed drink as the brew makes it: longer by its time, a level stronger with its level (at most V).
     * Instant and endless effects stay as they are, and so does potion sickness (the drawback of a healing potion: stars
     * and concentrates never make it longer or stronger).
     */
    @Nullable
    public static MobEffectInstance scale(@Nullable MobEffectInstance e, ItemStack drink) {
        if (e == null || e.getEffect().value().isInstantenous() || e.isInfiniteDuration()) {
            return e;
        }
        if (e.getEffect().is(net.ledok.potions_ld.registry.EffectRegistry.POTION_SICKNESS)) {
            return e;
        }
        float time = PotionGrade.drinkTime(drink);
        int amp = PotionGrade.drinkAmp(drink);
        // Scale unbrewed / graded LNE drinks cleanly by quality (unstarred 0.20, ★ 0.40, ★★ 0.65, ★★★ 0.85, ★★★★ 1.00+)
        if (lneEffects(drink.getItem()) != null) {
            if (!PotionGrade.brewed(drink)) {
                time = 0.20f;
            } else if (time == 1.0f) {
                int s = PotionGrade.read(drink).stars();
                time = (float) com.example.mod_template.cook.FloraFareStars.durationFactor(s, false);
            }
        }
        if (time == 1f && amp <= 0) {
            return e;
        }
        return new MobEffectInstance(e.getEffect(), scaledTicks(e.getDuration(), time), scaledAmplifier(e.getAmplifier(), amp),
            e.isAmbient(), e.isVisible(), e.showIcon());
    }

    /** A drink's effect time under its brew: {@code ticks × time}, at least a second. */
    public static int scaledTicks(int ticks, float time) {
        return Math.max(20, Math.round(ticks * time));
    }

    /** A drink's effect level under its brew: {@code amplifier + amp}, at most V. */
    public static int scaledAmplifier(int amplifier, int amp) {
        return Math.min(4, amplifier + Math.max(0, amp));
    }

    /**
     * What another mod's drink gives when drunk, before any brew: Loot n Explore's drinks, dishes and bowls (their one
     * effect, and Absorption IV with the best), or the effects of any food or drink that lists them. Empty when not known
     * (a potion's effects are its own: see {@link Alchemy#rewrite}).
     */
    public static List<MobEffectInstance> drinkEffects(ItemStack stack) {
        if (stack.isEmpty() || stack.has(DataComponents.POTION_CONTENTS)) {
            return List.of();
        }
        List<MobEffectInstance> lne = lneEffects(stack.getItem());
        if (lne != null) {
            return lne;
        }
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null || food.effects().isEmpty()) {
            return List.of();
        }
        List<MobEffectInstance> out = new ArrayList<>();
        for (FoodProperties.PossibleEffect p : food.effects()) {
            out.add(p.effect());
        }
        return out;
    }

    /** What the drink really gives, its brew included: {@link #drinkEffects} each {@link #scale scaled}, in the same order. */
    public static List<MobEffectInstance> brewedEffects(ItemStack stack) {
        List<MobEffectInstance> out = new ArrayList<>();
        for (MobEffectInstance e : drinkEffects(stack)) {
            out.add(scale(e, stack));
        }
        return out;
    }

    /** The effects of a Loot n Explore drink, dish or bowl, or null when the item is none of them. */
    @Nullable
    public static List<MobEffectInstance> lneEffects(Item item) {
        Optional<LneDrink> drink = LNE.computeIfAbsent(item.getClass(), BrewedDrinks::lneOf);
        if (drink.isEmpty()) {
            return null;
        }
        try {
            int quality = (int) drink.get().quality().invoke(item);
            @SuppressWarnings("unchecked")
            Holder<MobEffect> effect = (Holder<MobEffect>) drink.get().effect().get(item);
            return effect == null ? null : lneEffects(effect, quality);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** As Loot n Explore gives them: its effect for {@link #lneTicks} (no particles), Absorption IV for two minutes at quality 3. */
    public static List<MobEffectInstance> lneEffects(Holder<MobEffect> effect, int quality) {
        List<MobEffectInstance> out = new ArrayList<>();
        out.add(new MobEffectInstance(effect, lneTicks(quality), 0, false, false, true));
        if (quality == 3) {
            out.add(new MobEffectInstance(MobEffects.ABSORPTION, LNE_ABSORPTION_TICKS, LNE_ABSORPTION_AMPLIFIER, false, false, true));
        }
        return out;
    }

    /** How long a Loot n Explore drink of this quality gives its effect: one minute per step. */
    public static int lneTicks(int quality) {
        return LNE_MINUTE * (Math.max(0, quality) + 1);
    }

    /** Loot n Explore's own classes ({@code lne.item.consumables.InnkeeperDrinkItem}, ...Food..., ...Bowl...), found by name. */
    private static Optional<LneDrink> lneOf(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("lne.item.consumables.Innkeeper")) {
                try {
                    Method quality = c.getMethod("getQuality");
                    Field effect = c.getDeclaredField("boost_effect_0");
                    effect.setAccessible(true);
                    return Optional.of(new LneDrink(quality, effect));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return Optional.empty();
                }
            }
        }
        return Optional.empty();
    }
}

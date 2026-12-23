package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;
import net.tend1tnuy.florafare.food.FoodBuffData;
import org.jetbrains.annotations.Nullable;

/**
 * Stars make FloraFare's food buff better. FloraFare looks up the buff of every stack it is asked about (eating, the
 * tooltip, AppleSkin) through one method; a mixin hands its answer here, so a starred dish shows and gives the stronger
 * buff everywhere, and synergies still see the same food.
 *
 * <p>Plain food (no stars) gives no effects at all, only its food points: effects start at ★, whoever cooked it and
 * whatever it was made of ({@link #forStack}).
 *
 * <p>Per star: the buff lasts 25% longer and its attributes and extra health are 25% stronger. Legendary food (★★★★)
 * lasts twice as long, every buff of it is +100% stronger and its effects one level higher. Food points and saturation
 * +10% per star. The cook's {@link CookBonus} power is added to the star bonus, not multiplied with it (★★★★ with all
 * perks +60% is ×2.6). A one-ingredient transformation ({@link #TRANSFORMED_KEY}) keeps its stars but counts ★★★★ as ★★★
 * for power and effect level: the legendary buff needs a real dish or the Cook's Seal.
 */
public final class FloraFareStars {

    public static final int DURATION_PERCENT_PER_STAR = 25;
    public static final int POWER_PERCENT_PER_STAR = 25;
    public static final int FOOD_PERCENT_PER_STAR = 10;
    /** Legendary food (★★★★): every buff this much stronger. */
    public static final int LEGENDARY_POWER_PERCENT = 100;

    /** Custom data flag of a product made from one ingredient (a transformation): it keeps its stars, but never the ★★★★ buff. */
    public static final String TRANSFORMED_KEY = "mod_template_transformed";

    /** How much stronger the buffs of food with these stars are: +25 % a star, legendary +100 %. */
    public static double powerFor(int stars) {
        return 1 + starBonus(stars, false);
    }

    /** The star part of the buff power, as a fraction: +25 % a star, ★★★★ +100 %; a transformation counts ★★★★ as ★★★. */
    public static double starBonus(int stars, boolean transformed) {
        if (stars >= CropQuality.MAX_STARS) {
            return (transformed ? 3 * POWER_PERCENT_PER_STAR : LEGENDARY_POWER_PERCENT) / 100.0;
        }
        return stars * POWER_PERCENT_PER_STAR / 100.0;
    }

    /**
     * The whole buff multiplier: the star bonus and the cook's power perks ({@code powerPercent}) added, not multiplied
     * (★★★★ +100 % with 30 + 10 + 20 % of perks is ×2.6, not ×3.2).
     */
    public static double power(int stars, int powerPercent, boolean transformed) {
        return 1 + starBonus(stars, transformed) + powerPercent / 100.0;
    }

    public static boolean isTransformed(ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().getBoolean(TRANSFORMED_KEY);
    }

    public static void markTransformed(ItemStack stack) {
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack,
            t -> t.putBoolean(TRANSFORMED_KEY, true));
    }

    private record Key(FoodBuffData base, int stars, CookBonus bonus, String item, boolean transformed) {
    }

    private static final Map<Key, FoodBuffData> CACHE = new ConcurrentHashMap<>();
    /** FloraFare's buff → the same food with no buff at all (only its food points), for a plain stack. */
    private static final Map<FoodBuffData, FoodBuffData> PLAIN = new ConcurrentHashMap<>();
    /** Every buff-less copy {@link #PLAIN} made, so FloraFare still treats it as configured food, not auto-generated. */
    private static final java.util.Set<FoodBuffData> PLAIN_COPIES = ConcurrentHashMap.newKeySet();
    /** Set while {@link #unscaled} asks FloraFare: the mixin then hands back FloraFare's own buff, untouched. */
    private static final ThreadLocal<Boolean> UNSCALED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private FloraFareStars() {
    }

    /** Whether FloraFare has a food buff for this item (from its own data or the pack's). */
    public static boolean hasBuff(ItemStack stack) {
        return net.tend1tnuy.florafare.food.FoodBuffManager.getConfig(stack) != null;
    }

    /** FloraFare's own buff of this item, as its data defines it: not scaled by stars, not taken away from plain food. */
    @Nullable
    public static FoodBuffData unscaled(ItemStack stack) {
        UNSCALED.set(Boolean.TRUE);
        try {
            return net.tend1tnuy.florafare.food.FoodBuffManager.getConfig(stack);
        } finally {
            UNSCALED.set(Boolean.FALSE);
        }
    }

    /**
     * Plain food (no stars) gives no effects at all, only its food points; effects start at ★. True for a plain stack
     * whose food has a timed buff in FloraFare's data, i.e. one the player would get with a star (for the tooltip).
     */
    public static boolean buffWithheld(ItemStack stack) {
        if (stack.isEmpty() || CropQuality.isGraded(stack)) {
            return false;
        }
        FoodBuffData base = unscaled(stack);
        return base != null && withholds(0, base.duration());
    }

    /** Whether this buff is one {@link #forStack} made for plain food (FloraFare must not count it auto-generated). */
    public static boolean isWithheld(@Nullable FoodBuffData data) {
        return data != null && PLAIN_COPIES.contains(data);
    }

    /** A timed buff (attributes, effects, health), not just food points: FloraFare calls duration 0 "hunger only". */
    public static boolean givesBuff(FoodBuffData data) {
        return data.duration() > 0;
    }

    /**
     * Whether food with these stars loses its buff of this duration (ticks): plain food with a timed buff does, from ★
     * it is given (and grows with the stars). Food that is only food points (duration 0) keeps what it has.
     */
    public static boolean withholds(int stars, int buffDuration) {
        return stars <= 0 && buffDuration > 0;
    }

    /**
     * The same food with no effects at all: no buff, no attributes, no health, no aftermath; food points, saturation,
     * priority and "always edible" stay as FloraFare's data has them. Duration 0 is FloraFare's "hunger only".
     */
    static FoodBuffData plain(FoodBuffData base) {
        return new FoodBuffData(base.target(), 0, base.nutrition(), base.saturation(), 0.0, java.util.List.of(),
            java.util.List.of(), base.priority(), base.alwaysEdible());
    }

    /**
     * The buff for this stack. Plain food (no stars) gives no effects at all, only its food points, even when cooked by a
     * cook: effects start at ★ and grow with the stars. Food that is only food points in FloraFare's data (raw crops,
     * rotten flesh and its hunger) stays as it is.
     */
    @Nullable
    public static FoodBuffData forStack(@Nullable FoodBuffData base, ItemStack stack) {
        if (base == null || stack.isEmpty() || UNSCALED.get()) {
            return base;
        }
        int stars = CropQuality.readFromStack(stack).level();
        if (stars == 0) {
            if (!withholds(stars, base.duration())) {
                return base;
            }
            if (PLAIN.size() > 4096) {
                PLAIN.clear();
                PLAIN_COPIES.clear();
            }
            return PLAIN.computeIfAbsent(base, b -> {
                FoodBuffData copy = plain(b);
                PLAIN_COPIES.add(copy);
                return copy;
            });
        }
        CookBonus bonus = CookBonus.read(stack);
        if (CACHE.size() > 4096) {
            CACHE.clear();
        }
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        boolean transformed = stars >= CropQuality.MAX_STARS && isTransformed(stack);
        return CACHE.computeIfAbsent(new Key(base, stars, bonus, item, transformed), k -> scale(base, stack, stars, bonus, item, transformed));
    }

    static FoodBuffData scale(FoodBuffData base, ItemStack stack, int stars, CookBonus bonus, String item, boolean transformed) {
        double time = (1 + stars * DURATION_PERCENT_PER_STAR / 100.0) * (1 + bonus.durationPercent() / 100.0);
        double power = power(stars, bonus.powerPercent(), transformed);
        double food = 1 + stars * FOOD_PERCENT_PER_STAR / 100.0;
        int duration = (int) Math.round(base.duration() * time);
        int ampUp = (stars >= CropQuality.MAX_STARS && !transformed ? 1 : 0) + bonus.amplifier();

        FoodBuffData.Builder b = FoodBuffData.builder(base.target())
            .duration(duration)
            .priority(base.priority())
            .alwaysEdible(base.alwaysEdible())
            .healthBonus(base.healthBonus() * power);
        if (stars > 0) {
            int nutrition = base.effectiveNutrition(stack);
            b.nutrition(Math.max(nutrition + 1, (int) Math.round(nutrition * food)));
            b.saturation((float) (base.effectiveSaturation(stack) * food));
        } else {
            b.nutrition(base.nutrition());
            b.saturation(base.saturation());
        }
        boolean noAftermath = bonus.clean();
        if (!noAftermath && base.aftermath() != null) {
            b.aftermath(base.aftermath());
        }
        for (FoodBuffData.EffectData effect : base.effects()) {
            if (bonus.clean() && harmful(effect.id())) {
                continue;
            }
            boolean good = !harmful(effect.id());
            b.addEffect(effect.id(), (int) Math.round(effect.duration() * (good ? time : 1)), effect.amplifier() + (good ? ampUp : 0));
        }
        for (FoodBuffData.AttributeData attr : base.attributes()) {
            b.addAttribute(attr.attributeId(), attr.amount() * (attr.amount() > 0 ? power : 1), attr.operation());
        }
        // the cook adds no effects of his own: spices, Absorption, the masterpiece's effects, luck, speed, healing and
        // «Натхнення» of older dishes are no longer given (only FloraFare's buff, made stronger)
        return b.build();
    }

    private static boolean harmful(ResourceLocation id) {
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
        return effect != null && effect.getCategory() == MobEffectCategory.HARMFUL;
    }
}

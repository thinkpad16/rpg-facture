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

    /** Unified Stage 4.4 food buff scaling by stars (0★..4★): strength & duration fractions of recipe base. */
    public static final double[] STAR_STRENGTH = {0.10, 0.25, 0.50, 0.75, 1.00};
    public static final double[] STAR_DURATION = {0.20, 0.40, 0.65, 0.85, 1.00};
    public static final int DURATION_PERCENT_PER_STAR = 25;
    public static final int POWER_PERCENT_PER_STAR = 25;
    public static final int FOOD_PERCENT_PER_STAR = 10;
    /** Legendary food (★★★★): every buff this much stronger. */
    public static final int LEGENDARY_POWER_PERCENT = 100;

    /** Custom data flag of a product made from one ingredient (a transformation): it keeps its stars, but never the ★★★★ buff. */
    public static final String TRANSFORMED_KEY = "mod_template_transformed";

    /** Base strength fraction for 0..4 stars (10%, 25%, 50%, 75%, 100%; transformed ★★★★ counts as ★★★). */
    public static double strengthFactor(int stars, boolean transformed) {
        int s = Math.max(0, Math.min(CropQuality.MAX_STARS, stars));
        if (s >= CropQuality.MAX_STARS && transformed) {
            s = 3;
        }
        return STAR_STRENGTH[s];
    }

    /** Base duration fraction for 0..4 stars (20%, 40%, 65%, 85%, 100%; transformed ★★★★ counts as ★★★). */
    public static double durationFactor(int stars, boolean transformed) {
        int s = Math.max(0, Math.min(CropQuality.MAX_STARS, stars));
        if (s >= CropQuality.MAX_STARS && transformed) {
            s = 3;
        }
        return STAR_DURATION[s];
    }

    /** How much stronger the buffs of food with these stars are (for backwards-compat tests/display). */
    public static double powerFor(int stars) {
        return strengthFactor(stars, false);
    }

    /** The star part of the buff power, as a fraction. */
    public static double starBonus(int stars, boolean transformed) {
        return strengthFactor(stars, transformed);
    }

    /**
     * The whole buff multiplier: base star strength (10%..100%) plus the cook's power perks ({@code powerPercent}).
     */
    public static double power(int stars, int powerPercent, boolean transformed) {
        return strengthFactor(stars, transformed) * (1.0 + Math.max(0, powerPercent) / 100.0);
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

    /** Unstarred food now gives small default buffs (10% strength, 20% duration) instead of 0 effects. */
    public static boolean buffWithheld(ItemStack stack) {
        return false;
    }

    /** Whether this buff is one {@link #forStack} made for plain food (FloraFare must not count it auto-generated). */
    public static boolean isWithheld(@Nullable FoodBuffData data) {
        return data != null && PLAIN_COPIES.contains(data);
    }

    /** A timed buff (attributes, effects, health), not just food points: FloraFare calls duration 0 "hunger only". */
    public static boolean givesBuff(FoodBuffData data) {
        return data.duration() > 0;
    }

    /** Plain food is no longer stripped to 0 effects; it receives small 10% power / 20% duration buffs. */
    public static boolean withholds(int stars, int buffDuration) {
        return false;
    }

    static FoodBuffData plain(FoodBuffData base) {
        return new FoodBuffData(base.target(), 0, base.nutrition(), base.saturation(), 0.0, java.util.List.of(),
            java.util.List.of(), base.priority(), base.alwaysEdible());
    }

    /**
     * The buff for this stack across all 5 ranks (0★..4★):
     * unstarred food gives small default buffs (10% power, 20% duration), scaling up to 100% at ★★★★ + CookBonus.
     */
    @Nullable
    public static FoodBuffData forStack(@Nullable FoodBuffData base, ItemStack stack) {
        if (base == null || stack.isEmpty() || UNSCALED.get()) {
            return base;
        }
        if (base.duration() <= 0) {
            return base;
        }
        int stars = CropQuality.readFromStack(stack).level();
        CookBonus bonus = stars > 0 ? CookBonus.read(stack) : CookBonus.NONE;
        if (CACHE.size() > 4096) {
            CACHE.clear();
        }
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        boolean transformed = stars >= CropQuality.MAX_STARS && isTransformed(stack);
        return CACHE.computeIfAbsent(new Key(base, stars, bonus, item, transformed), k -> scale(base, stack, stars, bonus, item, transformed));
    }

    static FoodBuffData scale(FoodBuffData base, ItemStack stack, int stars, CookBonus bonus, String item, boolean transformed) {
        double time = durationFactor(stars, transformed) * (1.0 + Math.max(0, bonus.durationPercent()) / 100.0);
        double power = power(stars, bonus.powerPercent(), transformed);
        double food = 1.0 + stars * FOOD_PERCENT_PER_STAR / 100.0;
        int duration = Math.max(20, (int) Math.round(base.duration() * time));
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

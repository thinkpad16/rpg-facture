package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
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
 * <p>Per star: the buff lasts 25% longer and its attributes and extra health are 25% stronger. Legendary food (★★★★)
 * lasts twice as long, every buff of it is +150% stronger and its effects one level higher. Food points and saturation
 * +10% per star. Then the cook's
 * {@link CookBonus} is added on top.
 */
public final class FloraFareStars {

    public static final int DURATION_PERCENT_PER_STAR = 25;
    public static final int POWER_PERCENT_PER_STAR = 25;
    public static final int FOOD_PERCENT_PER_STAR = 10;
    /** Legendary food (★★★★): every buff this much stronger. */
    public static final int LEGENDARY_POWER_PERCENT = 150;

    /** How much stronger the buffs of food with these stars are: +25 % a star, legendary +150 %. */
    public static double powerFor(int stars) {
        return 1 + (stars >= CropQuality.MAX_STARS ? LEGENDARY_POWER_PERCENT : stars * POWER_PERCENT_PER_STAR) / 100.0;
    }

    /** Spices: one more effect per spice, picked by the dish, so the same dish always has the same spices. */
    private static final String[] SPICES = {
        "minecraft:speed", "minecraft:haste", "minecraft:jump_boost", "minecraft:night_vision", "minecraft:resistance",
        "minecraft:fire_resistance", "minecraft:water_breathing", "minecraft:luck", "minecraft:strength", "minecraft:regeneration"};

    private record Key(FoodBuffData base, int stars, CookBonus bonus, String item) {
    }

    private static final Map<Key, FoodBuffData> CACHE = new ConcurrentHashMap<>();

    private FloraFareStars() {
    }

    /** The buff for this stack: FloraFare's own for a plain one, a better one for a starred or cooked one. */
    @Nullable
    /** Whether FloraFare has a food buff for this item (from its own data or the pack's). */
    public static boolean hasBuff(ItemStack stack) {
        return net.tend1tnuy.florafare.food.FoodBuffManager.getConfig(stack) != null;
    }

    public static FoodBuffData forStack(@Nullable FoodBuffData base, ItemStack stack) {
        if (base == null || stack.isEmpty()) {
            return base;
        }
        int stars = CropQuality.readFromStack(stack).level();
        CookBonus bonus = CookBonus.read(stack);
        if (stars == 0 && bonus.isEmpty()) {
            return base;
        }
        if (CACHE.size() > 4096) {
            CACHE.clear();
        }
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return CACHE.computeIfAbsent(new Key(base, stars, bonus, item), k -> scale(base, stack, stars, bonus, item));
    }

    static FoodBuffData scale(FoodBuffData base, ItemStack stack, int stars, CookBonus bonus, String item) {
        double time = (1 + stars * DURATION_PERCENT_PER_STAR / 100.0) * (1 + bonus.durationPercent() / 100.0);
        double power = powerFor(stars) * (1 + bonus.powerPercent() / 100.0);
        double food = 1 + stars * FOOD_PERCENT_PER_STAR / 100.0;
        int duration = (int) Math.round(base.duration() * time);
        int ampUp = (stars >= CropQuality.MAX_STARS ? 1 : 0) + bonus.amplifier();

        FoodBuffData.Builder b = FoodBuffData.builder(base.target())
            .duration(duration)
            .priority(base.priority())
            .alwaysEdible(base.alwaysEdible())
            .healthBonus(base.healthBonus() * power + bonus.health());
        if (stars > 0) {
            int nutrition = base.effectiveNutrition(stack);
            b.nutrition(Math.max(nutrition + 1, (int) Math.round(nutrition * food)));
            b.saturation((float) (base.effectiveSaturation(stack) * food));
        } else {
            b.nutrition(base.nutrition());
            b.saturation(base.saturation());
        }
        boolean noAftermath = bonus.clean() || bonus.legendary();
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
        int effectTime = Math.max(200, duration);
        for (int i = 0; i < bonus.spices(); i++) {
            b.addEffect(ResourceLocation.parse(SPICES[Math.floorMod(item.hashCode() + i * 7, SPICES.length)]), effectTime, 0);
        }
        if (bonus.legendary()) {
            b.addEffect(ResourceLocation.parse("minecraft:absorption"), 1200, 0);
        }
        if (bonus.speedPercent() > 0) {
            b.addAttribute(ResourceLocation.parse("minecraft:generic.movement_speed"), bonus.speedPercent() / 100.0, "add_multiplied_base");
        }
        if (bonus.heal() > 0) {
            b.addEffect(ResourceLocation.parse("minecraft:instant_health"), 1, bonus.heal() - 1);
        }
        if (bonus.regen() > 0) {
            b.addEffect(ResourceLocation.parse("minecraft:regeneration"), 200, bonus.regen() - 1);
        }
        if (bonus.luck()) {
            b.addEffect(ResourceLocation.parse("minecraft:luck"), effectTime, 0);
        }
        if (bonus.inspired()) {
            b.addEffect(ModTemplate.id("inspired"), effectTime, 0);
        }
        if (bonus.masterpiece()) {
            for (String id : new String[] {"minecraft:strength", "minecraft:resistance", "minecraft:regeneration"}) {
                b.addEffect(ResourceLocation.parse(id), 24000, 0);
            }
        }
        return b.build();
    }

    private static boolean harmful(ResourceLocation id) {
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
        return effect != null && effect.getCategory() == MobEffectCategory.HARMFUL;
    }
}

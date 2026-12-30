package com.example.mod_template.alchemy;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The four grades of a brew (as every craft has four), shown as stars like every profession's: murky ★, plain ★★,
 * clear ★★★, perfect ★★★★, in the same colours (white, green, blue, gold). Whatever the alchemy table brews carries its
 * grade, plain included; a potion from anywhere else carries none and shows no stars.
 */
public enum PotionGrade {
    MURKY(0, "murky", ChatFormatting.WHITE, 0.75f, 0.8f),
    PLAIN(1, "plain", ChatFormatting.GREEN, 1f, 1f),
    CLEAR(2, "clear", ChatFormatting.AQUA, 1.3f, 1.2f),
    PERFECT(3, "perfect", ChatFormatting.GOLD, 1.6f, 1.4f);

    public static final String KEY = "PotionQuality";
    public static final String CONCENTRATE = "mod_template_concentrate";
    /** Two different potions in one bottle: neither blended nor concentrated any further. */
    public static final String BLEND = "mod_template_blend";
    public static final String POTENCY = "mod_template_potency";
    public static final String CLEANSE = "mod_template_cleanse";
    /** A brewed drink that is not a potion (the RPG Series' drinks): how much longer its effects last, and how much stronger. */
    public static final String DRINK_TIME = "mod_template_drink_time";
    public static final String ESSENCE = "mod_template_essence";
    public static final String DRINK_AMP = "mod_template_drink_amp";
    /** Set once a potion's effects were raised a level (strong brew or concentrate): never more than one level over the recipe. */
    public static final String AMP_BOOST = "mod_template_amp_boost";

    private final int level;
    private final String id;
    private final ChatFormatting color;
    private final float duration;
    private final float heal;

    PotionGrade(int level, String id, ChatFormatting color, float duration, float heal) {
        this.level = level;
        this.id = id;
        this.color = color;
        this.duration = duration;
        this.heal = heal;
    }

    public int level() {
        return level;
    }

    public ChatFormatting color() {
        return color;
    }

    /** How much longer its effects last. */
    public float duration() {
        return duration;
    }

    /** How much more a healing potion heals. */
    public float heal() {
        return heal;
    }

    public String translationKey() {
        return "quality.mod_template.potion." + id;
    }

    /** Number of stars, 1..4. */
    public int stars() {
        return level + 1;
    }

    /** "★★☆☆": the stars earned, the rest hollow. */
    public String starText() {
        return "★".repeat(stars()) + "☆".repeat(4 - stars());
    }

    public static PotionGrade of(int level) {
        return values()[Math.max(0, Math.min(3, level))];
    }

    public static PotionGrade read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty() || !data.copyTag().contains(KEY)) {
            return PLAIN;
        }
        return of(data.copyTag().getInt(KEY));
    }

    public static void write(ItemStack stack, PotionGrade grade) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, grade.level));
    }

    /** Whether the stack carries a grade (it came from the alchemy table). */
    public static boolean graded(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.contains(KEY);
    }

    /**
     * Whether an alchemist brewed it: it carries a grade, or (brewed before plain brews carried theirs) a brew's marks.
     * Such a stack shows its stars; one without a grade is plain, ★★.
     */
    public static boolean brewed(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return false;
        }
        return data.contains(KEY) || data.contains(DRINK_TIME) || data.contains(DRINK_AMP) || data.contains(POTENCY)
            || data.contains(ESSENCE) || data.contains(CONCENTRATE);
    }

    public static boolean has(ItemStack stack, String flag) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().getBoolean(flag);
    }

    public static void flag(ItemStack stack, String flag) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(flag, true));
    }

    /** The most all production multipliers of a healing potion (grade, «Цілюще джерело», «Польовий лікар», essence) may give together. */
    public static final float MAX_POTENCY = 1.4f;

    /** The heal multiplier a healing potion carries (its grade, «Цілюще джерело», «Польовий лікар», essence), at most {@link #MAX_POTENCY}; 1 when none. */
    public static float potency(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty() || !data.copyTag().contains(POTENCY)) {
            return 1f;
        }
        return Math.min(MAX_POTENCY, data.copyTag().getFloat(POTENCY));
    }

    /** The potency a brew starts with: the grade's heal times «Цілюще джерело» and «Польовий лікар», capped at {@link #MAX_POTENCY}. */
    public static float brewPotency(float gradeHeal, int spring, int medic) {
        return Math.min(MAX_POTENCY, gradeHeal * (1f + 0.2f * spring + 0.1f * medic));
    }

    /** The share of max HP a healing potion heals (before potion sickness): its base share x potency (capped), at most 100%. */
    public static float healShare(float base, float potency) {
        return Math.min(1f, base * Math.min(MAX_POTENCY, potency));
    }

    public static void setPotency(ItemStack stack, float potency) {
        float capped = Math.min(MAX_POTENCY, potency);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putFloat(POTENCY, capped));
    }

    /** The duration multiplier a brewed drink carries; 1 when none. */
    public static float drinkTime(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.copyTag().contains(DRINK_TIME) ? 1f : data.copyTag().getFloat(DRINK_TIME);
    }

    /** The duration bonus (percent) of the essence a potion was brewed with; 0 when none. */
    public static int essence(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(ESSENCE);
    }

    public static boolean ampBoosted(ItemStack stack) {
        return has(stack, AMP_BOOST);
    }

    public static int drinkAmp(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(DRINK_AMP);
    }
}

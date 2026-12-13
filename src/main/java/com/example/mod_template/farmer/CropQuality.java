package com.example.mod_template.farmer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The stars of a harvest. Anyone's harvest is plain ({@link #NONE}); a farmer's own hands can bring a better one, with
 * one to four stars — four quality levels, like every resource of every profession.
 *
 * <p>{@link #NONE} is never written to a stack, so plain harvests from anywhere keep stacking together; only starred
 * harvests carry a tag in {@link DataComponents#CUSTOM_DATA}, like {@code HerbQuality}.
 */
public enum CropQuality {
    NONE(0, "none", ChatFormatting.WHITE, 0xE8E0D0),
    ONE_STAR(1, "star1", ChatFormatting.WHITE, 0xE8E0D0),
    TWO_STARS(2, "star2", ChatFormatting.GREEN, 0x8ED46A),
    THREE_STARS(3, "star3", ChatFormatting.AQUA, 0x6EC8F0),
    FOUR_STARS(4, "star4", ChatFormatting.GOLD, 0xF0C850);

    public static final String NBT_KEY = "CropQuality";
    public static final int MAX_STARS = 4;

    private final int level;
    private final String id;
    private final ChatFormatting formatting;
    private final int color;

    CropQuality(int level, String id, ChatFormatting formatting, int color) {
        this.level = level;
        this.id = id;
        this.formatting = formatting;
        this.color = color;
    }

    /** Number of stars, 0..4. */
    public int level() {
        return level;
    }

    public String id() {
        return id;
    }

    public ChatFormatting formatting() {
        return formatting;
    }

    /** Tooltip colour, 0xRRGGBB. */
    public int color() {
        return color;
    }

    /** "★★☆☆": the stars earned, the rest hollow. Empty for a plain harvest. */
    public String stars() {
        return level == 0 ? "" : "★".repeat(level) + "☆".repeat(MAX_STARS - level);
    }

    public String translationKey() {
        return "quality.mod_template.crop." + id;
    }

    /** One more star (a plain harvest becomes one star), at most four. */
    public CropQuality plusOne() {
        return byLevel(Math.min(MAX_STARS, level + 1));
    }

    public static CropQuality byLevel(int level) {
        for (CropQuality q : values()) {
            if (q.level == level) {
                return q;
            }
        }
        return NONE;
    }

    public static void writeToStack(ItemStack stack, CropQuality quality) {
        if (quality == NONE) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(NBT_KEY));
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(NBT_KEY, quality.level));
    }

    /** The stars on this stack; a plain stack is {@link #NONE}. */
    public static CropQuality readFromStack(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return NONE;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(NBT_KEY) ? byLevel(tag.getInt(NBT_KEY)) : NONE;
    }

    /** True if the stack carries at least one star. */
    public static boolean isGraded(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.contains(NBT_KEY);
    }
}

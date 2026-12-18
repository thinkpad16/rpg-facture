package com.example.mod_template.mining;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The four grades of ore, gems and the ingots smelted from them: fractured, ordinary, select, pure. How cleanly the
 * vein was split decides it; an ordinary grade is not written, so ordinary ore stacks with any other.
 */
public enum OreQuality {
    FRACTURED(0, "fractured", ChatFormatting.GRAY),
    STANDARD(1, "standard", ChatFormatting.WHITE),
    SELECT(2, "select", ChatFormatting.AQUA),
    PURE(3, "pure", ChatFormatting.GOLD);

    public static final String KEY = "OreQuality";

    private final int level;
    private final String id;
    private final ChatFormatting color;

    OreQuality(int level, String id, ChatFormatting color) {
        this.level = level;
        this.id = id;
        this.color = color;
    }

    public int level() {
        return level;
    }

    public String id() {
        return id;
    }

    public ChatFormatting color() {
        return color;
    }

    public String translationKey() {
        return "quality.mod_template.ore." + id;
    }

    public static OreQuality of(int level) {
        return values()[Math.max(0, Math.min(3, level))];
    }

    public static boolean has(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty() && data.copyTag().contains(KEY);
    }

    public static OreQuality read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty() || !data.copyTag().contains(KEY)) {
            return STANDARD;
        }
        return of(data.copyTag().getInt(KEY));
    }

    public static void write(ItemStack stack, OreQuality q) {
        if (stack.isEmpty() || q == null) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, q.level));
    }

    /**
     * The grade of a vein from how it was split: no miss and most strikes perfect → pure, at most one miss → select,
     * up to three → ordinary, more → fractured.
     */
    public static OreQuality fromSplit(int misses, int perfect, int strikes) {
        if (misses == 0 && perfect * 2 >= Math.max(1, strikes)) {
            return PURE;
        }
        if (misses <= 1) {
            return SELECT;
        }
        return misses <= 3 ? STANDARD : FRACTURED;
    }

    /** Preserves full ore quality (★..★★★★) across Crucible Smelting and Alchemical transmutation. */
    public static ItemStack carry(ItemStack from, ItemStack result) {
        if (from.isEmpty() || result.isEmpty() || !has(from) || has(result)) {
            return result;
        }
        ItemStack out = result.copy();
        write(out, read(from));
        return out;
    }

    /**
     * Vanilla Furnace / Blast Furnace fallback: preserves {@code FRACTURED (★)} and {@code STANDARD (★★)},
     * capping higher {@code SELECT (★★★)} / {@code PURE (★★★★)} ores at {@code STANDARD (★★)} so true high-grade
     * ingots require the Miner's Crucible Smelter.
     */
    public static ItemStack carryVanillaFurnace(ItemStack from, ItemStack result) {
        if (from.isEmpty() || result.isEmpty() || !has(from) || has(result)) {
            return result;
        }
        OreQuality q = read(from);
        OreQuality capped = q.level() > STANDARD.level() ? STANDARD : q;
        ItemStack out = result.copy();
        write(out, capped);
        return out;
    }
}

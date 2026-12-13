package com.example.mod_template.herb;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Four botanical harvest quality tiers stored cleanly inside {@link DataComponents#CUSTOM_DATA}
 * so identically graded herbs stack naturally and can empower future Alchemy / Cooking professions.
 */
public enum HerbQuality {
    CRUSHED(0, "crushed", ChatFormatting.GRAY),
    STANDARD(1, "standard", ChatFormatting.WHITE),
    CHOICE(2, "choice", ChatFormatting.GREEN),
    PRISTINE(3, "pristine", ChatFormatting.GOLD);

    public static final String NBT_KEY = "HerbQuality";

    private final int level;
    private final String id;
    private final ChatFormatting color;

    HerbQuality(int level, String id, ChatFormatting color) {
        this.level = level;
        this.id = id;
        this.color = color;
    }

    public int level() { return level; }
    public String id() { return id; }
    public ChatFormatting color() { return color; }

    public String translationKey() {
        return "quality.mod_template.herb." + id;
    }

    public static HerbQuality byLevel(int level) {
        for (HerbQuality q : values()) {
            if (q.level == level) {
                return q;
            }
        }
        return STANDARD;
    }

    public static void writeToStack(ItemStack stack, HerbQuality quality) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(NBT_KEY, quality.level));
    }

    public static HerbQuality readFromStack(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return STANDARD;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(NBT_KEY)) {
            return STANDARD;
        }
        return byLevel(tag.getInt(NBT_KEY));
    }
}

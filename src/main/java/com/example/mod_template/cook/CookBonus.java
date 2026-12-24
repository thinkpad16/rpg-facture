package com.example.mod_template.cook;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * What a cook's perks put into a dish, on top of its stars. Stored on the stack as {@code CookBonus} in
 * {@link DataComponents#CUSTOM_DATA}; read by {@link FloraFareStars} to make the dish's FloraFare buff stronger.
 * Every field is fixed when the dish is made, so the same cook's same dish stacks together.
 *
 * @param durationPercent  buff lasts this much longer (%)
 * @param powerPercent     attribute buffs are this much stronger (%)
 * @param amplifier        every effect one level higher (0/1)
 * @param spices           seasoned with a dried plant of this many stars (0 = not seasoned, see {@link Seasoning})
 * @param clean            no aftermath and no harmful effects
 * @param legendary        Absorption for a minute, no aftermath
 * @param health           extra max health of the buff (half-hearts)
 * @param speedPercent     extra movement speed for the buff (%)
 * @param heal             instant heal level (0..2)
 * @param regen            Regeneration level for 10 s (0..2)
 * @param luck             Luck for the buff
 * @param inspired         «Натхнення»: +10% profession experience for the buff
 * @param masterpiece      «Шедевр шефа» lifted this dish to the Seal of Legend: the day's one is spent when it is taken
 */
public record CookBonus(int durationPercent, int powerPercent, int amplifier, int spices, boolean clean, boolean legendary,
                        int health, int speedPercent, int heal, int regen, boolean luck, boolean inspired,
                        boolean masterpiece) {

    public static final String NBT_KEY = "CookBonus";
    public static final CookBonus NONE = new CookBonus(0, 0, 0, 0, false, false, 0, 0, 0, 0, false, false, false);

    public boolean isEmpty() {
        return equals(NONE);
    }

    public CompoundTag toTag() {
        CompoundTag t = new CompoundTag();
        putIf(t, "dur", durationPercent);
        putIf(t, "pow", powerPercent);
        putIf(t, "amp", amplifier);
        putIf(t, "spice", spices);
        putIf(t, "clean", clean ? 1 : 0);
        putIf(t, "legend", legendary ? 1 : 0);
        putIf(t, "health", health);
        putIf(t, "speed", speedPercent);
        putIf(t, "heal", heal);
        putIf(t, "regen", regen);
        putIf(t, "luck", luck ? 1 : 0);
        putIf(t, "inspired", inspired ? 1 : 0);
        putIf(t, "master", masterpiece ? 1 : 0);
        return t;
    }

    private static void putIf(CompoundTag t, String key, int value) {
        if (value != 0) {
            t.putInt(key, value);
        }
    }

    public static CookBonus fromTag(CompoundTag t) {
        return new CookBonus(t.getInt("dur"), t.getInt("pow"), t.getInt("amp"), t.getInt("spice"), t.getInt("clean") != 0,
            t.getInt("legend") != 0, t.getInt("health"), t.getInt("speed"), t.getInt("heal"), t.getInt("regen"),
            t.getInt("luck") != 0, t.getInt("inspired") != 0, t.getInt("master") != 0);
    }

    public static CookBonus read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty() || !data.contains(NBT_KEY)) {
            return NONE;
        }
        return fromTag(data.copyTag().getCompound(NBT_KEY));
    }

    public static void write(ItemStack stack, CookBonus bonus) {
        if (bonus.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(NBT_KEY));
        } else {
            CompoundTag t = bonus.toTag();
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(NBT_KEY, t));
        }
    }

    public CookBonus withSpices(int stars) {
        return new CookBonus(durationPercent, powerPercent, amplifier, stars, clean, legendary, health, speedPercent, heal,
            regen, luck, inspired, masterpiece);
    }

    public CookBonus withMasterpiece() {
        return new CookBonus(durationPercent, powerPercent, amplifier, spices, clean, legendary, health, speedPercent, heal,
            regen, luck, inspired, true);
    }
}

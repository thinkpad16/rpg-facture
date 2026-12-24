package com.example.mod_template.craft;

import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.mining.OreQuality;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The stars of anything a profession makes or gathers, whichever of the four scales it carries. */
public final class Stars {

    private Stars() {
    }

    /** 1..4, or 0 for a thing that has none. */
    public static int of(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return 0;
        }
        if (data.contains(CropQuality.NBT_KEY)) {
            return CropQuality.readFromStack(stack).level();
        }
        if (data.contains(OreQuality.KEY)) {
            return OreQuality.read(stack).level() + 1;
        }
        if (data.contains(HerbQuality.NBT_KEY)) {
            return HerbQuality.readFromStack(stack).level() + 1;
        }
        return data.contains(PotionGrade.KEY) ? PotionGrade.read(stack).level() + 1 : 0;
    }

    /** «★★★☆» for 1..4, empty for 0. */
    public static String text(int stars) {
        return stars <= 0 ? "" : "★".repeat(Math.min(4, stars)) + "☆".repeat(Math.max(0, 4 - stars));
    }
}

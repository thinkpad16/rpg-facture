package com.example.mod_template.client.quality;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.herb.HerbQuality;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The quality of an item, seen in its slot (after the EdenProfessions one): a small pixel star in the upper left
 * corner, in the colour of its stars — ★ white, ★★ green, ★★★ blue, ★★★★ gold — with a dark outline.
 */
public final class SlotQuality {

    private SlotQuality() {
    }

    /** The star, 5×5. */
    private static final String[] STAR = {
        "..#..",
        "#####",
        ".###.",
        ".#.#.",
        "#...#"};

    private static final int[] COLOURS = {0, 0xE8E0D0, 0x8ED46A, 0x6EC8F0, 0xF0C850};

    public static void draw(GuiGraphics g, ItemStack stack, int x, int y) {
        int stars = stars(stack);
        if (stars <= 0) {
            return;
        }
        int colour = 0xFF000000 | COLOURS[Math.min(4, stars)];
        int outline = 0xFF1A1208;
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        for (int row = 0; row < STAR.length; row++) {
            for (int c = 0; c < STAR[row].length(); c++) {
                if (STAR[row].charAt(c) == '#') {
                    g.fill(x + c, y + row, x + c + 3, y + row + 3, outline);
                }
            }
        }
        for (int row = 0; row < STAR.length; row++) {
            for (int c = 0; c < STAR[row].length(); c++) {
                if (STAR[row].charAt(c) == '#') {
                    g.fill(x + c + 1, y + row + 1, x + c + 2, y + row + 2, colour);
                }
            }
        }
        g.pose().popPose();
    }

    /** The item's stars, 1..4, from any profession's quality; 0 for a plain item. */
    public static int stars(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) {
            return 0;
        }
        int crop = CropQuality.readFromStack(stack).level();
        if (crop > 0) {
            return crop;
        }
        if (data.contains(HerbQuality.NBT_KEY)) {
            return HerbQuality.readFromStack(stack).level() + 1;
        }
        if (data.contains(com.example.mod_template.mining.OreQuality.KEY)) {
            return com.example.mod_template.mining.OreQuality.read(stack).level() + 1;
        }
        if (com.example.mod_template.alchemy.PotionGrade.brewed(stack)) {
            return com.example.mod_template.alchemy.PotionGrade.read(stack).stars();
        }
        return 0;
    }
}

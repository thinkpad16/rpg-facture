package com.example.mod_template.craft;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Who made a piece of gear: their name stays on it and shows in its tooltip («Виготовив: …»). */
public final class Maker {

    public static final String KEY = "mod_template_maker";

    private Maker() {
    }

    /** Signs the piece with the player's name, unless someone already made it (an upgrade keeps its first maker). */
    public static void sign(ItemStack stack, ServerPlayer player) {
        sign(stack, player.getGameProfile().getName());
    }

    public static void sign(ItemStack stack, String name) {
        if (stack.isEmpty() || name == null || name.isEmpty() || !nameOf(stack).isEmpty()) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, name));
    }

    /** The maker's name, empty when the piece has none. */
    public static String nameOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(KEY);
    }
}

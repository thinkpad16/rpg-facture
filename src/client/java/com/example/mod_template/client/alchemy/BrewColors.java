package com.example.mod_template.client.alchemy;

import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.client.smith.ForgePixels;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;

/** The colour a thing gives to the liquid: a potion its own, a powder its plant's, anything else that of its picture. */
public final class BrewColors {

    public static final int WATER = 0x3F76E4;
    private static final Map<Item, Integer> KNOWN = new HashMap<>();

    private BrewColors() {
    }

    public static int of(ItemStack stack) {
        if (stack.isEmpty()) {
            return WATER;
        }
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc != null && stack.getItem() instanceof PotionItem) {
            return pc.getColor() & 0xFFFFFF;
        }
        if (stack.getItem() instanceof WeaponOil oil) {
            return com.example.mod_template.alchemy.OilKind.of(oil.kind()).color();
        }
        var ether = com.example.mod_template.alchemy.ether.EtherContent.etherOf(stack);
        if (ether != null) {
            return ether.color();
        }
        var base = com.example.mod_template.alchemy.brew.BrewBase.of(stack);
        if (base != null) {
            return base.color;
        }
        var powder = AlchemyContent.powderKind(stack.getItem());
        if (powder != null) {
            return AlchemyContent.powderColor(powder);
        }
        return KNOWN.computeIfAbsent(stack.getItem(), BrewColors::average);
    }

    /** The picture's colour, the vivid pixels counting most: a flask's drink, not its glass. */
    private static int average(Item item) {
        ForgePixels.Picture pic = ForgePixels.picture(item);
        if (pic == null || pic.argb().length == 0) {
            return 0x9A8F7E;
        }
        double r = 0;
        double g = 0;
        double b = 0;
        double all = 0;
        for (int c : pic.argb()) {
            if (c >>> 24 < 128) {
                continue;
            }
            int cr = c >> 16 & 255;
            int cg = c >> 8 & 255;
            int cb = c & 255;
            int most = Math.max(cr, Math.max(cg, cb));
            int least = Math.min(cr, Math.min(cg, cb));
            double weight = 0.02 + (most - least) / 255.0 * (most / 255.0);
            weight *= weight;
            r += cr * weight;
            g += cg * weight;
            b += cb * weight;
            all += weight;
        }
        return all == 0 ? 0x9A8F7E : (int) (r / all) << 16 | (int) (g / all) << 8 | (int) (b / all);
    }
}

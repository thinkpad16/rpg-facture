package com.example.mod_template.jeweler;

import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A gem cut by the jeweler from a vein's core. Its grade, cut and bonus live in the stack's data (see {@link Gems}). */
public final class CutGemItem extends Item {

    private final RpgOreTier tier;

    public CutGemItem(RpgOreTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public RpgOreTier tier() {
        return tier;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return Gems.star(stack) || super.isFoil(stack);
    }
}

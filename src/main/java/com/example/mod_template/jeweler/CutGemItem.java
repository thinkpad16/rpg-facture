package com.example.mod_template.jeweler;

import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * A gem cut by the jeweler: from a vein's core, or from a gem of the Jewelry mod. Its grade, cut and bonus live in the
 * stack's data (see {@link Gems}).
 */
public final class CutGemItem extends Item {

    private final GemKind kind;

    public CutGemItem(GemKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public GemKind kind() {
        return kind;
    }

    /** The ore it was cut from, or null for a Jewelry gem. */
    @Nullable
    public RpgOreTier tier() {
        return kind.tier();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return Gems.star(stack) || super.isFoil(stack);
    }
}

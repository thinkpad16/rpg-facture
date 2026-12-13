package com.example.mod_template.jeweler;

import dev.emi.trinkets.api.TrinketEnums;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsAttributeModifiersComponent;
import dev.emi.trinkets.api.event.TrinketDropCallback;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

/** Everything that touches Trinkets (rings and necklaces of the Jewelry mod); only used when Trinkets is loaded. */
final class TrinketBridge {

    private TrinketBridge() {
    }

    static boolean isTrinket(ItemStack stack) {
        return stack.getItem() instanceof TrinketItem;
    }

    /** Replaces the gem modifiers of a trinket (ours: id path starting with «gem_»), keeping any others. */
    static void apply(ItemStack stack, List<Jewel.Mod> mods) {
        TrinketsAttributeModifiersComponent had = stack.getOrDefault(TrinketsAttributeModifiersComponent.TYPE,
            TrinketsAttributeModifiersComponent.DEFAULT);
        TrinketsAttributeModifiersComponent.Builder b = TrinketsAttributeModifiersComponent.builder();
        for (TrinketsAttributeModifiersComponent.Entry e : had.modifiers()) {
            if (!Jewel.ours(e.modifier().id())) {
                b.add(e.attribute(), e.modifier(), e.slot());
            }
        }
        for (Jewel.Mod m : mods) {
            b.add(m.attribute(), m.modifier(), Optional.empty());
        }
        stack.set(TrinketsAttributeModifiersComponent.TYPE, b.build());
    }

    /** «Прив'язка душі»: a bound piece stays with its owner on death, by the chance its maker gave it. */
    static void init() {
        TrinketDropCallback.EVENT.register((rule, stack, ref, entity) -> {
            int bound = Jewel.bound(stack);
            if (bound > 0 && entity.getRandom().nextFloat() < 0.25f * bound) {
                return TrinketEnums.DropRule.KEEP;
            }
            return rule;
        });
    }
}

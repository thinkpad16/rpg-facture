package com.example.mod_template.jeweler;

import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketEnums;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import dev.emi.trinkets.api.TrinketsAttributeModifiersComponent;
import dev.emi.trinkets.api.event.TrinketDropCallback;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Everything that touches Trinkets (rings and necklaces of the Jewelry mod); only used when Trinkets is loaded. */
final class TrinketBridge {

    private TrinketBridge() {
    }

    static boolean isTrinket(ItemStack stack) {
        return stack.getItem() instanceof TrinketItem;
    }

    /** Drops the old gem modifiers of a trinket (ours: id path starting with «gem_»), keeping any others. */
    static void apply(ItemStack stack, List<?> unused) {
        TrinketsAttributeModifiersComponent had = stack.get(TrinketsAttributeModifiersComponent.TYPE);
        if (had == null) {
            return;
        }
        TrinketsAttributeModifiersComponent.Builder b = TrinketsAttributeModifiersComponent.builder();
        boolean changed = false;
        for (TrinketsAttributeModifiersComponent.Entry e : had.modifiers()) {
            if (Jewel.ours(e.modifier().id())) {
                changed = true;
            } else {
                b.add(e.attribute(), e.modifier(), e.slot());
            }
        }
        if (changed) {
            stack.set(TrinketsAttributeModifiersComponent.TYPE, b.build());
        }
    }

    /** The trinkets an entity wears (the live stacks). */
    static List<ItemStack> worn(LivingEntity entity) {
        List<ItemStack> out = new ArrayList<>();
        Optional<TrinketComponent> c = TrinketsApi.getTrinketComponent(entity);
        c.ifPresent(tc -> tc.getAllEquipped().forEach(p -> out.add(p.getB())));
        return out;
    }

    /** «Прив'язка душі»: a piece the jeweler made with it stays with its owner on death, by the chance it was given. */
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

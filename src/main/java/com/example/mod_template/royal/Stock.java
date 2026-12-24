package com.example.mod_template.royal;

import com.example.mod_template.craft.Stars;
import com.example.mod_template.station.StationRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Taking what a recipe or an order asks for out of a player's bag: all of it or nothing. */
public final class Stock {

    private Stock() {
    }

    /** Whether a stack may be handed over: whole, not renamed, and (where the thing has stars) with enough of them. */
    public static boolean fit(ItemStack stack, int leastStars) {
        if (stack.isEmpty() || stack.isDamaged() || stack.has(DataComponents.CUSTOM_NAME)) {
            return false;
        }
        return leastStars <= 0 || Stars.of(stack) >= leastStars;
    }

    /** How many of each slot go to which part; null when something is missing. The poorest stars go first. */
    private static int[] plan(List<ItemStack> bag, List<StationRecipe.Part> parts, int leastStars) {
        int[] taken = new int[bag.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < bag.size(); i++) {
            if (fit(bag.get(i), leastStars)) {
                order.add(i);
            }
        }
        order.sort(java.util.Comparator.comparingInt(i -> Stars.of(bag.get(i))));
        for (StationRecipe.Part part : parts) {
            int need = part.count();
            for (int i : order) {
                ItemStack s = bag.get(i);
                int free = s.getCount() - taken[i];
                if (need > 0 && free > 0 && part.ingredient().test(s)) {
                    int n = Math.min(need, free);
                    taken[i] += n;
                    need -= n;
                }
            }
            if (need > 0) {
                return null;
            }
        }
        return taken;
    }

    /** How many of a part the bag holds. */
    public static int count(Inventory bag, StationRecipe.Part part, int leastStars) {
        int n = 0;
        for (ItemStack s : bag.items) {
            if (fit(s, leastStars) && part.ingredient().test(s)) {
                n += s.getCount();
            }
        }
        return n;
    }

    public static boolean has(Inventory bag, List<StationRecipe.Part> parts, int leastStars) {
        return plan(bag.items, parts, leastStars) != null;
    }

    /** Takes everything and returns the taken stacks, or null and takes nothing. */
    public static List<ItemStack> take(Inventory bag, List<StationRecipe.Part> parts, int leastStars) {
        int[] taken = plan(bag.items, parts, leastStars);
        if (taken == null) {
            return null;
        }
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < taken.length; i++) {
            if (taken[i] > 0) {
                out.add(bag.items.get(i).split(taken[i]));
            }
        }
        bag.setChanged();
        return out;
    }
}

package com.example.mod_template.farmer;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * Pure, registry-registration-free vault helpers for {@link SeedStorage.Drawers} (Stage 8),
 * enabling unlimited storage, component-exact stacking, and deterministic sorting/testing.
 */
public final class SeedVaultLogic {
    private SeedVaultLogic() {}

    /** Inserts {@code stack} into an unbounded seed vault, merging identical variants first. Returns leftover (empty if accepted). */
    public static ItemStack insert(List<ItemStack> vault, ItemStack stack, boolean accepted) {
        if (!accepted || stack.isEmpty()) {
            return stack;
        }
        ItemStack rem = stack.copy();
        for (ItemStack existing : vault) {
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, rem)
                && existing.getCount() < existing.getMaxStackSize()) {
                int move = Math.min(rem.getCount(), existing.getMaxStackSize() - existing.getCount());
                existing.grow(move);
                rem.shrink(move);
                if (rem.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        while (!rem.isEmpty()) {
            int take = Math.min(rem.getCount(), rem.getMaxStackSize());
            vault.add(rem.split(take));
        }
        return ItemStack.EMPTY;
    }

    /** Sorts an unbounded vault either by star quality descending or by item ID ascending. */
    public static void sort(List<ItemStack> vault, boolean byStars) {
        vault.removeIf(ItemStack::isEmpty);
        if (byStars) {
            vault.sort(Comparator.comparingInt((ItemStack s) -> -CropQuality.readFromStack(s).level())
                .thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        } else {
            vault.sort(Comparator.comparing((ItemStack s) -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
                .thenComparingInt(s -> -CropQuality.readFromStack(s).level()));
        }
    }
}

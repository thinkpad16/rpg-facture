package com.example.mod_template.orders;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * One player's order: what they want, how good, and what lies on the board for whoever brings it.
 *
 * @param want  one of the wanted thing: its item, and for a potion the potion; nothing else is compared
 * @param stars the least stars, 0 for any
 * @param pay   what the master gets on delivery (payment and materials alike)
 * @param only  the one player who may take it, empty for anybody
 * @param until when it goes back to its owner, in real milliseconds
 */
public record Order(int id, UUID owner, String ownerName, ItemStack want, int count, int stars, List<ItemStack> pay, long coins,
                    String only, long until) {

    /** The thing without anything a client could have written on it. */
    public static ItemStack plain(ItemStack asked) {
        ItemStack out = new ItemStack(asked.getItem());
        if (asked.has(DataComponents.POTION_CONTENTS)) {
            asked.get(DataComponents.POTION_CONTENTS).potion().ifPresent(p -> out.set(DataComponents.POTION_CONTENTS,
                new net.minecraft.world.item.alchemy.PotionContents(p)));
        }
        return out;
    }

    /** The same thing, whatever its stars, maker or level are. */
    public static boolean same(ItemStack want, ItemStack got) {
        if (!got.is(want.getItem())) {
            return false;
        }
        var asked = want.get(DataComponents.POTION_CONTENTS);
        if (asked == null || asked.potion().isEmpty()) {
            return true;
        }
        var has = got.get(DataComponents.POTION_CONTENTS);
        return has != null && Objects.equals(asked.potion(), has.potion());
    }

    public boolean mayTake(String player) {
        return only.isEmpty() || only.equalsIgnoreCase(player);
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        t.putInt("id", id);
        t.putUUID("owner", owner);
        t.putString("name", ownerName);
        t.put("want", want.save(registries));
        t.putInt("count", count);
        t.putInt("stars", stars);
        ListTag list = new ListTag();
        pay.stream().filter(s -> !s.isEmpty()).forEach(s -> list.add(s.save(registries)));
        t.put("pay", list);
        t.putLong("coins", coins);
        t.putString("only", only);
        t.putLong("until", until);
        return t;
    }

    /** Null when the wanted thing no longer exists (its mod is gone); {@link #payOf} still finds the payment. */
    @Nullable
    static Order load(CompoundTag t, HolderLookup.Provider registries) {
        ItemStack want = ItemStack.parse(registries, t.getCompound("want")).orElse(ItemStack.EMPTY);
        return want.isEmpty() ? null : new Order(t.getInt("id"), t.getUUID("owner"), t.getString("name"), want, t.getInt("count"),
            t.getInt("stars"), payOf(t, registries), t.getLong("coins"), t.getString("only"), t.getLong("until"));
    }

    static List<ItemStack> payOf(CompoundTag t, HolderLookup.Provider registries) {
        List<ItemStack> pay = new ArrayList<>();
        for (Tag s : t.getList("pay", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, s).ifPresent(pay::add);
        }
        return pay;
    }
}

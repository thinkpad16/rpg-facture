package com.example.mod_template.client.masters;

import com.example.mod_template.client.profession.ProfessionProgress;
import com.example.mod_template.client.profession.ProfessionUnlocks;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Everything the professions make or gather, with whose work it is and from which level: what an order may ask for. */
final class OrderCatalog {

    record Entry(ItemStack stack, Profession profession, int level) {
    }

    private final List<Entry> all = new ArrayList<>();
    private final Map<Item, List<Entry>> byItem = new HashMap<>();
    private final Set<String> seen = new HashSet<>();

    /** Built from what the client knows right now; made anew each time the board opens. */
    OrderCatalog() {
        for (Profession p : Profession.values()) {
            ProfessionUnlocks.of(p).forEach((level, list) -> list.forEach(e -> {
                // plaques like «second socket» stand on an ordinary ingot, and a vein is not a thing to bring
                boolean words = e.icon().is(Items.GOLD_INGOT) || e.icon().is(Items.GLOWSTONE_DUST)
                    || e.icon().is(Items.SPLASH_POTION) || e.icon().is(Items.LINGERING_POTION);
                if (!words && !(p == Profession.MINER && e.icon().getItem() instanceof BlockItem)) {
                    add(e.icon(), p, level);
                }
            }));
        }
        station(StationRecipe.Kind.CRUCIBLE, Profession.MINER);
        station(StationRecipe.Kind.PANNING, Profession.MINER);
        station(StationRecipe.Kind.MORTAR, Profession.ALCHEMIST);
        station(StationRecipe.Kind.TRANSMUTATION, Profession.ALCHEMIST);
        BuiltInRegistries.POTION.holders().filter(h -> !h.value().getEffects().isEmpty())
            .forEach(h -> add(PotionContents.createItemStack(Items.POTION, h), Profession.ALCHEMIST, 0));
    }

    private void station(StationRecipe.Kind kind, Profession p) {
        for (RecipeHolder<StationRecipe> h : StationRecipes.of(kind)) {
            add(h.value().result(), p, h.value().numbers().level());
            if (kind == StationRecipe.Kind.CRUCIBLE) {
                for (ItemStack raw : h.value().input().ingredient().getItems()) {
                    if (!(raw.getItem() instanceof BlockItem)) {
                        add(raw, p, h.value().numbers().level());
                    }
                }
            }
        }
    }

    private void add(ItemStack icon, Profession p, int level) {
        ItemStack one = com.example.mod_template.orders.Order.plain(icon);
        PotionContents potion = one.get(DataComponents.POTION_CONTENTS);
        String key = p.id() + "/" + BuiltInRegistries.ITEM.getKey(one.getItem()) + "/" + (potion == null ? "" : potion.potion());
        if (!one.isEmpty() && seen.add(key)) {
            Entry e = new Entry(one, p, level);
            all.add(e);
            byItem.computeIfAbsent(one.getItem(), i -> new ArrayList<>()).add(e);
        }
    }

    /** What matches the words and the profession (null for any), the lowest levels first. */
    List<Entry> find(String words, Profession only) {
        String w = words.toLowerCase(java.util.Locale.ROOT).trim();
        return all.stream().filter(e -> (only == null || e.profession == only)
            && (w.isEmpty() || e.stack.getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains(w)))
            .sorted(java.util.Comparator.comparingInt(Entry::level)).toList();
    }

    /** Whose work this is; empty for a thing no profession makes. */
    List<Entry> makers(ItemStack stack) {
        return byItem.getOrDefault(stack.getItem(), List.of());
    }

    /** Whether this player's professions can make it now. */
    boolean canMake(ItemStack stack) {
        for (Entry e : makers(stack)) {
            if (ProfessionProgress.chosenProfessions().contains(e.profession) && ProfessionProgress.levelIn(e.profession) >= e.level) {
                return true;
            }
        }
        return false;
    }
}

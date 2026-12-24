package com.example.mod_template.station;

import com.example.mod_template.compat.RecipeRewrites;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * The stations' recipes ({@link StationRecipe}) at hand, sorted by id, for code that has no level near. The server reads
 * them after every load of the data packs, a client when the server sends its recipes; both read the same ones.
 */
public final class StationRecipes {

    private static volatile Map<StationRecipe.Kind, List<RecipeHolder<StationRecipe>>> byKind = Map.of();
    private static volatile int version;

    private StationRecipes() {
    }

    public static void init() {
        StationRecipe.init();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> refresh(server.getRecipeManager()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                refresh(server.getRecipeManager());
            }
        });
    }

    public static void refresh(RecipeManager manager) {
        Map<StationRecipe.Kind, List<RecipeHolder<StationRecipe>>> all = new EnumMap<>(StationRecipe.Kind.class);
        for (StationRecipe.Kind kind : StationRecipe.Kind.values()) {
            List<RecipeHolder<StationRecipe>> list = new ArrayList<>(manager.getAllRecipesFor(kind.type()));
            // a thing the editor took out of the game is not made any more
            list.removeIf(h -> RecipeRewrites.disabled(h.value().result().getItem()));
            list.sort(Comparator.comparing(RecipeHolder::id));
            all.put(kind, List.copyOf(list));
        }
        byKind = all;
        version++;
    }

    /** Grows with every load, so a list made from the recipes knows when it is old. */
    public static int version() {
        return version;
    }

    public static List<RecipeHolder<StationRecipe>> of(StationRecipe.Kind kind) {
        return byKind.getOrDefault(kind, List.of());
    }

    /** The first recipe of the kind that takes this stack. */
    @Nullable
    public static StationRecipe taking(StationRecipe.Kind kind, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (RecipeHolder<StationRecipe> h : of(kind)) {
            if (h.value().takes(stack)) {
                return h.value();
            }
        }
        return null;
    }
}

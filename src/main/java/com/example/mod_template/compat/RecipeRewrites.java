package com.example.mod_template.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/**
 * What a recipe-rewriting mod (DataRewriter) has done to the game, as far as the professions care: items it took out
 * of the game, and recipes it added. It knows nothing until such a mod installs its {@link Hooks}
 * ({@code compat.datarewriter.DataRewriterCompat}, loaded only through DataRewriter's own entrypoint), so without it
 * every answer is "nothing changed".
 */
public final class RecipeRewrites {

    public interface Hooks {
        boolean disabled(Item item);

        @Nullable
        Item replacement(Item item);

        /** Whether the rewriter added (or replaced) this recipe: the professions then leave it in the game. */
        boolean added(ResourceLocation recipe);
    }

    private static volatile Hooks hooks;

    private RecipeRewrites() {
    }

    public static void install(Hooks h) {
        hooks = h;
    }

    public static boolean active() {
        return hooks != null;
    }

    public static boolean disabled(Item item) {
        Hooks h = hooks;
        return h != null && h.disabled(item);
    }

    @Nullable
    public static Item replacement(Item item) {
        Hooks h = hooks;
        return h == null ? null : h.replacement(item);
    }

    public static boolean added(ResourceLocation recipe) {
        Hooks h = hooks;
        return h != null && h.added(recipe);
    }
}

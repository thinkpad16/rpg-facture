package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * Fills the blacksmith's and the jeweler's books from the game's recipes ({@link BookRecipe}) after every load of the
 * data packs, before anything else reads them (the unlocks, the old recipes taken out, the books sent to players).
 * A recipe's id in the book is its recipe id with {@code .json}, the same id it had in the old folders, so what
 * players keep by it (a smith's mastery of a piece) stays theirs.
 */
public final class RecipeBooks {

    private RecipeBooks() {
    }

    /** Registers the recipe types and, first of all the professions' handlers, the refresh of the books. */
    public static void init() {
        BookRecipe.init();
        ServerLifecycleEvents.SERVER_STARTING.register(RecipeBooks::refresh);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                refresh(server);
            }
        });
    }

    public static void refresh(MinecraftServer server) {
        ForgingRecipes.SERVER.loadRecipes(sources(server, BookRecipe.FORGING));
        ForgingRecipes.JEWEL_SERVER.loadRecipes(sources(server, BookRecipe.JEWELCRAFT));
    }

    /**
     * The recipes were changed while the game runs (DataRewriter's editor): the books again, the crafting recipes of
     * forged pieces taken out again, and everything sent to the players.
     */
    public static void changedLive(MinecraftServer server) {
        refresh(server);
        com.example.mod_template.station.StationRecipes.refresh(server.getRecipeManager());
        SmithService.afterRecipesChanged(server);
        server.getPlayerList().getPlayers().forEach(com.example.mod_template.jeweler.Jewelcraft::sendBook);
        ModTemplate.LOGGER.info("Recipes changed live: forging and jewelcraft books rebuilt");
    }

    private static Map<ResourceLocation, String> sources(MinecraftServer server, RecipeType<BookRecipe> type) {
        Map<ResourceLocation, String> out = new LinkedHashMap<>();
        for (RecipeHolder<BookRecipe> h : server.getRecipeManager().getAllRecipesFor(type)) {
            ResourceLocation id = h.id();
            out.put(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath() + ".json"), h.value().json().toString());
        }
        return out;
    }
}

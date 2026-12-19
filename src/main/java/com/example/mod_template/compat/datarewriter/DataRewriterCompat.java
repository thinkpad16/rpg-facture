package com.example.mod_template.compat.datarewriter;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.compat.RecipeRewrites;
import com.example.mod_template.smith.RecipeBooks;
import java.lang.reflect.Field;
import java.util.Set;
import net.ledok.datarewriter.DisabledItems;
import net.ledok.datarewriter.RewriteState;
import net.ledok.datarewriter.api.DataRewriterAddon;
import net.ledok.datarewriter.api.DataRewriterEvents;
import net.ledok.datarewriter.config.RewriteConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * DataRewriter's side of the professions, loaded only through its "datarewriter" entrypoint, so only when it is
 * installed. The blacksmith's and jeweler's recipes are recipes of the game ({@code mod_template:forging},
 * {@code mod_template:jewelcraft}), so DataRewriter removes, replaces, adds and edits them like any other; here:
 * <ul>
 *   <li>after every change of the recipes (a load, a reload, a save in its editor) the books are rebuilt from them and
 *       sent to the players, so the anvil and the jeweler's table show the change at once;</li>
 *   <li>the items it took out of the game are left out of the books (or swapped for their replacement);</li>
 *   <li>a crafting recipe it added for a piece the smith or the jeweler makes stays in the game (by default the
 *       professions take those out: the piece is made at their stations).</li>
 * </ul>
 */
public final class DataRewriterCompat implements DataRewriterAddon {

    private static Field addedIds;
    private static boolean reflectionFailed;

    @Override
    public void register() {
        RecipeRewrites.install(new RecipeRewrites.Hooks() {
            @Override
            public boolean disabled(Item item) {
                return DisabledItems.active() && DisabledItems.isDisabled(item);
            }

            @Override
            public Item replacement(Item item) {
                return DisabledItems.replacement(item);
            }

            @Override
            public boolean added(ResourceLocation recipe) {
                return isAdded(recipe);
            }
        });
        DataRewriterEvents.RECIPES_CHANGED.add(RecipeBooks::changedLive);
        ModTemplate.LOGGER.info("DataRewriter found: forging and jewelcraft recipes follow its rules and its editor");
    }

    private static boolean isAdded(ResourceLocation id) {
        Set<?> ids = addedIds();
        if (ids != null) {
            return ids.contains(id);
        }
        RewriteConfig config = RewriteState.config();
        if (config == null) {
            return false;
        }
        for (RewriteConfig.AddedRecipe r : config.additions()) {
            if (id.equals(r.id())) {
                return true;
            }
        }
        return false;
    }

    /** The ids of the recipes it added, live edits included; null when this version keeps them elsewhere. */
    private static Set<?> addedIds() {
        if (reflectionFailed) {
            return null;
        }
        try {
            if (addedIds == null) {
                Field f = net.ledok.datarewriter.RecipeRewriter.class.getDeclaredField("addedIds");
                f.setAccessible(true);
                addedIds = f;
            }
            return addedIds.get(null) instanceof Set<?> s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            ModTemplate.LOGGER.debug("DataRewriter's added recipe ids not readable, using its config instead", e);
            return null;
        }
    }
}

package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Asks Truly Enough Items to list its recipes again. EMI's own way to do so is not in the API it carries, so its index is reached
 * by name; another version of it without these methods only leaves the list as it was at joining. The new list is built in the
 * background from small steps, and the old one stays until it is ready.
 */
final class TeiIndex {
    private static final MethodHandle MARK, BUILDING, DIRTY;
    /** Counts the changes a list should show, and which of them the last list was made with. */
    private static volatile int wanted, listed;

    static {
        MethodHandle mark = null, building = null, dirty = null;
        try {
            Class<?> index = Class.forName("dev.lorp.tei.core.IndexManager");
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            mark = lookup.findStatic(index, "markDirty", MethodType.methodType(void.class));
            building = lookup.findStatic(index, "isBuilding", MethodType.methodType(boolean.class));
            dirty = lookup.findStatic(index, "isDirty", MethodType.methodType(boolean.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            ModTemplate.LOGGER.warn("Truly Enough Items changed: recipes opened by a new level show after rejoining ({})", e.toString());
        }
        MARK = mark;
        BUILDING = building;
        DIRTY = dirty;
    }

    private TeiIndex() {
    }

    static void changed() {
        wanted++;
    }

    /** The mod's plugin is being asked for its recipes: this list will show everything known by now. */
    static void listing() {
        listed = wanted;
    }

    /** Called twice a second: a change the current list was made without starts a new one, once no other is being made. */
    static void settle() {
        if (MARK == null || BUILDING == null || DIRTY == null || listed == wanted) {
            return;
        }
        try {
            if (!(boolean) BUILDING.invokeExact() && !(boolean) DIRTY.invokeExact()) {
                listed = wanted; // even if the player turned EMI plugins off there: ask once, not for ever
                MARK.invokeExact();
            }
        } catch (Throwable t) {
            listed = wanted;
            ModTemplate.LOGGER.warn("Truly Enough Items did not list the recipes again: {}", t.toString());
        }
    }
}

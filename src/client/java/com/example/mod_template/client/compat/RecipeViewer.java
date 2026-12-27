package com.example.mod_template.client.compat;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Whether the classes of {@code compat.emi} may be used: EMI itself, or Truly Enough Items, which carries EMI's API and runs its
 * plugins without EMI (the Fallen Eden pack has the latter).
 */
public final class RecipeViewer {
    public static final boolean TEI = FabricLoader.getInstance().isModLoaded("tei");
    public static final boolean PRESENT = TEI || FabricLoader.getInstance().isModLoaded("emi");

    private RecipeViewer() {
    }
}

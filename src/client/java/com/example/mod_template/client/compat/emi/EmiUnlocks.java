package com.example.mod_template.client.compat.emi;

import com.example.mod_template.client.unlock.ClientUnlocks;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiStack;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * EMI: a recipe that makes a dish not open to the player yet is gone from EMI; the dish itself stays in the list, and
 * its tooltip tells from which cook level it opens. Information pages (FloraFare's buffs, loot, tags) stay.
 */
public final class EmiUnlocks implements EmiPlugin {

    /** Categories that only describe an item, not a way to make it. */
    private static final Set<String> KEEP_MODS = Set.of("florafare", "emi_loot", "emi_ores");
    private static final Set<String> KEEP = Set.of("emi:info", "emi:tag", "emi:world_interaction", "emi:fuel",
        "emi:composting", "mod_template:forging_stages", "mod_template:forge_heating", "mod_template:forge_inlay",
        "mod_template:profession_guides", "mod_template:crucible_smelting", "mod_template:mining_veins",
        "mod_template:mining_tools");

    @Override
    public void register(EmiRegistry registry) {
        EmiForging.register(registry);
        EmiMining.register(registry);
        EmiMortar.register(registry);
        EmiProfessions.register(registry);
        EmiHowTo.register(registry);
        EmiMasters.register(registry);
        registry.removeRecipes(EmiUnlocks::locked);
    }

    private static boolean locked(EmiRecipe recipe) {
        // A drink can also be food. Its brewing level is independent of the cook's unlocks.
        if (recipe instanceof PotionBrewingEmiRecipe || recipe instanceof EmiJewelcraft || recipe instanceof EmiMortar
            || recipe instanceof EmiHowTo || recipe instanceof EmiMasters) {
            return false;
        }
        ResourceLocation category;
        try {
            category = recipe.getCategory().getId();
        } catch (RuntimeException e) {
            return false;
        }
        if (category == null || KEEP_MODS.contains(category.getNamespace()) || KEEP.contains(category.toString())) {
            return false;
        }
        for (EmiStack out : recipe.getOutputs()) {
            ItemStack stack = out.getItemStack();
            if (!stack.isEmpty() && !ClientUnlocks.open(stack)) {
                return true;
            }
        }
        return false;
    }

    /** Builds EMI's recipe list again (the player reached a new step). */
    public static boolean needsGraftRefresh() {
        return dev.emi.emi.runtime.EmiReloadManager.isLoaded() && EmiGrafting.stale();
    }

    public static void reload() {
        try {
            dev.emi.emi.runtime.EmiReloadManager.reload();
        } catch (Throwable t) {
            com.example.mod_template.ModTemplate.LOGGER.debug("EMI reload failed: {}", t.toString());
        }
    }
}

package net.ledok.potions_ld.compat.jei;

import com.example.mod_template.client.compat.RecipeViewer;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.List;

/**
 * The brewing page of JEI itself. Truly Enough Items runs this plugin and EMI's one, and shows only the first of two pages with one
 * id; there the plugin says nothing, so its players get the newer page, which names the alchemist's level.
 */
@JeiPlugin
public class PotionsLdJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        if (RecipeViewer.TEI) {
            return;
        }
        registration.addRecipeCategories(new PotionBrewingCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (RecipeViewer.TEI) {
            return;
        }
        RecipeManager recipeManager = Minecraft.getInstance().level.getRecipeManager();
        
        List<PotionBrewingRecipe> recipes = recipeManager.getAllRecipesFor(PotionBrewingRecipeType.INSTANCE)
                .stream()
                .map(RecipeHolder::value)
                .toList();

        registration.addRecipes(PotionBrewingCategory.RECIPE_TYPE, recipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (RecipeViewer.TEI) {
            return;
        }
        registration.addRecipeCatalyst(new ItemStack(BlockRegistry.ALCHEMY_TABLE), PotionBrewingCategory.RECIPE_TYPE);
    }
}

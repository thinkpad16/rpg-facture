package com.example.mod_template.alchemy;

import com.example.mod_template.ModTemplate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Every mix of the brewing stand (vanilla and what other mods add to it), as recipes of the alchemy table: three of the
 * same potion and one ingredient give three of the brewed potion, as the stand does. Built once from the world's
 * brewing rules and kept until they change.
 */
public final class VanillaBrews {

    public static final int TIME = 400;

    private static PotionBrewing builtFor;
    private static List<RecipeHolder<PotionBrewingRecipe>> recipes = List.of();
    private static Map<ResourceLocation, RecipeHolder<PotionBrewingRecipe>> byId = Map.of();

    private VanillaBrews() {
    }

    public static synchronized List<RecipeHolder<PotionBrewingRecipe>> all(Level level) {
        PotionBrewing brewing = level.potionBrewing();
        if (brewing != builtFor) {
            build(brewing);
            builtFor = brewing;
        }
        return recipes;
    }

    @Nullable
    public static RecipeHolder<PotionBrewingRecipe> byId(Level level, ResourceLocation id) {
        all(level);
        return byId.get(id);
    }

    /** Whether this is a mix of the brewing stand, not a recipe of the table's own. */
    public static boolean is(ResourceLocation id) {
        return id.getNamespace().equals(ModTemplate.MOD_ID) && id.getPath().startsWith("brewing/");
    }

    private static void build(PotionBrewing brewing) {
        List<Item> ingredients = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR && brewing.isIngredient(new ItemStack(item))) {
                ingredients.add(item);
            }
        }
        List<RecipeHolder<PotionBrewingRecipe>> out = new ArrayList<>();
        Map<ResourceLocation, RecipeHolder<PotionBrewingRecipe>> ids = new HashMap<>();
        Item[] containers = {Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION};
        for (Holder.Reference<Potion> potion : BuiltInRegistries.POTION.holders().toList()) {
            for (Item container : containers) {
                ItemStack input = PotionContents.createItemStack(container, potion);
                for (Item ing : ingredients) {
                    ItemStack ingStack = new ItemStack(ing);
                    if (!brewing.hasMix(input, ingStack)) {
                        continue;
                    }
                    ItemStack result = brewing.mix(ingStack, input.copy());
                    if (result.isEmpty() || ItemStack.isSameItemSameComponents(result, input)) {
                        continue;
                    }
                    Ingredient potions = DefaultCustomIngredients.components(Ingredient.of(container),
                        DataComponentPatch.builder().set(DataComponents.POTION_CONTENTS, new PotionContents(potion)).build());
                    PotionBrewingRecipe recipe = new PotionBrewingRecipe(
                        List.of(new CountedIngredient(potions, 3), new CountedIngredient(Ingredient.of(ing), 1)),
                        result.copyWithCount(3), TIME);
                    ResourceLocation id = ModTemplate.id("brewing/" + path(BuiltInRegistries.ITEM.getKey(container)) + "/"
                        + path(potion.key().location()) + "/" + path(BuiltInRegistries.ITEM.getKey(ing)));
                    if (!ids.containsKey(id)) {
                        RecipeHolder<PotionBrewingRecipe> holder = new RecipeHolder<>(id, recipe);
                        ids.put(id, holder);
                        out.add(holder);
                    }
                }
            }
        }
        recipes = List.copyOf(out);
        byId = Map.copyOf(ids);
        ModTemplate.LOGGER.info("Alchemy table: {} brewing stand mixes", recipes.size());
    }

    private static String path(ResourceLocation id) {
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.getNamespace() + "_" + id.getPath();
    }
}

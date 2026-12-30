package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.VanillaBrews;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.herb.HerbQuality;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.ledok.potions_ld.items.PercentageHealItem;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.ledok.potions_ld.recipe.PotionBrewingRecipeType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

/** Reads a recipe of the alchemy table for the hands: what is poured in, what is thrown, what is filled. */
public final class BrewSteps {

    /** What an ingredient is to the brew: a bottle to fill, the liquid it starts from, or something to throw in. */
    public enum Role { BOTTLE, BASE, STUFF }

    private BrewSteps() {
    }

    public static Role role(CountedIngredient c) {
        ItemStack[] items = c.ingredient().getItems();
        if (items.length == 0) {
            return Role.STUFF;
        }
        return items[0].is(Items.GLASS_BOTTLE) ? Role.BOTTLE : items[0].getItem() instanceof PotionItem ? Role.BASE : Role.STUFF;
    }

    /** What is thrown into the pot, in the order of the recipe. */
    public static List<CountedIngredient> stuffs(PotionBrewingRecipe recipe) {
        return recipe.ingredients().stream().filter(c -> role(c) == Role.STUFF).toList();
    }

    /** The potion the brew starts from; empty when it starts from water. */
    public static ItemStack base(PotionBrewingRecipe recipe) {
        for (CountedIngredient c : recipe.ingredients()) {
            if (role(c) == Role.BASE) {
                return c.ingredient().getItems()[0];
            }
        }
        return ItemStack.EMPTY;
    }

    /** Whether the result is poured into bottles (a seed grown in the pot is not). */
    public static boolean drink(PotionBrewingRecipe recipe) {
        return recipe.output().getItem() instanceof PotionItem || recipe.output().getItem() instanceof PercentageHealItem
            || recipe.output().getItem() instanceof WeaponOil || recipe.ingredients().stream().anyMatch(c -> role(c) == Role.BOTTLE);
    }

    public static BrewPlan plan(Level level, RecipeHolder<PotionBrewingRecipe> recipe, int time, boolean allIn) {
        PotionBrewingRecipe r = recipe.value();
        return BrewPlan.of(recipe.id().toString(), Alchemy.recipeLevel(recipe.id()), time,
            allIn ? 1 : stuffs(r).size(), drink(r) ? Math.min(4, r.output().getCount()) : 0, strong(r));
    }

    /** An oil and a potion a level up need a rolling boil from the start. */
    private static boolean strong(PotionBrewingRecipe recipe) {
        if (recipe.output().getItem() instanceof WeaponOil) {
            return true;
        }
        PotionContents pc = recipe.output().get(DataComponents.POTION_CONTENTS);
        if (pc != null) {
            for (MobEffectInstance e : pc.getAllEffects()) {
                if (e.getAmplifier() > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Every recipe of the table: its own, and the mixes of the brewing stand. */
    public static List<RecipeHolder<PotionBrewingRecipe>> all(Level level) {
        List<RecipeHolder<PotionBrewingRecipe>> all = new ArrayList<>(level.getRecipeManager().getAllRecipesFor(PotionBrewingRecipeType.INSTANCE));
        all.addAll(VanillaBrews.all(level));
        return all;
    }

    /** Whether some brew open at this level needs the thing, or it is an essence that goes into any. */
    public static boolean ingredient(Level level, ItemStack stack, int alchemist) {
        if (stack.isEmpty()) {
            return false;
        }
        if (Alchemy.essenceTier(stack) >= 0) {
            return true;
        }
        for (RecipeHolder<PotionBrewingRecipe> r : all(level)) {
            if (Alchemy.recipeLevel(r.id()) <= alchemist) {
                for (CountedIngredient c : r.value().ingredients()) {
                    if (c.ingredient().test(stack)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Everything that some brew open at this level takes. */
    public static List<CountedIngredient> wanted(Level level, int alchemist) {
        List<CountedIngredient> out = new ArrayList<>();
        for (RecipeHolder<PotionBrewingRecipe> r : all(level)) {
            if (Alchemy.recipeLevel(r.id()) <= alchemist) {
                out.addAll(r.value().ingredients());
            }
        }
        return out;
    }

    /** The stacks of these pockets that fit, the best quality first: the brew is never better than what goes into it. */
    public static List<ItemStack> best(Inventory pockets, Ingredient ingredient) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : pockets.items) {
            if (ingredient.test(s)) {
                out.add(s);
            }
        }
        if (ingredient.test(pockets.offhand.get(0))) {
            out.add(pockets.offhand.get(0));
        }
        out.sort(Comparator.comparingInt((ItemStack s) -> Alchemy.qualityIngredient(s) ? -HerbQuality.readFromStack(s).level() : 0));
        return out;
    }

    public static Component name(Ingredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        return items.length == 0 ? Component.literal("?") : items[0].getHoverName();
    }
}

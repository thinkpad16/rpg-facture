package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.VanillaBrews;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.herb.HerbQuality;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.example.mod_template.alchemy.AlchemyContent;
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
        return items[0].is(Items.GLASS_BOTTLE) ? Role.BOTTLE : items[0].getItem() instanceof PotionItem
            || com.example.mod_template.alchemy.ether.EtherContent.etherOf(items[0]) != null && c.count() > 1 ? Role.BASE : Role.STUFF;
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
            allIn ? 1 : stuffs(r).size(), drink(r) ? Math.min(4, r.output().getCount()) : 0, strong(r)).with(temper(r));
    }

    /** The ether a recipe is brewed on gives the brew its temper; the rarest one when there are several. */
    public static Temper temper(PotionBrewingRecipe recipe) {
        com.example.mod_template.alchemy.ether.Ether best = null;
        for (CountedIngredient c : recipe.ingredients()) {
            ItemStack[] items = c.ingredient().getItems();
            var ether = items.length == 0 ? null : com.example.mod_template.alchemy.ether.EtherContent.etherOf(items[0]);
            if (ether != null && (best == null || ether.level() > best.level())) {
                best = ether;
            }
        }
        return best == null ? Temper.CALM : Temper.of(best);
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
        if (formula(stack, alchemist)) {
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

    /** Whether an elixir open at this level takes the thing: an ether, a catalyst, a powder. */
    private static boolean formula(ItemStack stack, int alchemist) {
        var ether = com.example.mod_template.alchemy.ether.EtherContent.etherOf(stack);
        var catalyst = com.example.mod_template.alchemy.formula.Catalyst.of(stack);
        return ether != null && com.example.mod_template.alchemy.ether.EtherContent.level(ether) <= alchemist
            || catalyst != null && catalyst.level() <= alchemist
            || AlchemyContent.isPowder(stack.getItem()) && alchemist >= com.example.mod_template.alchemy.formula.Formula.LEVEL;
    }

    /** Everything that some brew open at this level takes. */
    public static List<CountedIngredient> wanted(Level level, int alchemist) {
        List<CountedIngredient> out = new ArrayList<>();
        for (RecipeHolder<PotionBrewingRecipe> r : all(level)) {
            if (Alchemy.recipeLevel(r.id()) <= alchemist) {
                out.addAll(r.value().ingredients());
            }
        }
        for (var ether : com.example.mod_template.alchemy.ether.Ether.values()) {
            if (com.example.mod_template.alchemy.ether.EtherContent.level(ether) <= alchemist) {
                out.add(new CountedIngredient(Ingredient.of(com.example.mod_template.alchemy.ether.EtherContent.flask(ether)), 1));
            }
        }
        for (var catalyst : com.example.mod_template.alchemy.formula.Catalyst.present()) {
            if (catalyst.level() <= alchemist) {
                out.add(new CountedIngredient(Ingredient.of(catalyst.item()), 1));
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

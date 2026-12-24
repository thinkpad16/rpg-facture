package com.example.mod_template.client.compat.emi;

import com.example.mod_template.alchemy.Alchemy;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.client.Minecraft;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;

public class PotionBrewingEmiRecipe implements EmiRecipe {

    // 2x2 input grid positions (matches the alchemy table layout).
    private static final int[][] INPUT_SLOTS = {{6, 20}, {25, 20}, {6, 39}, {25, 39}};

    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final RecipeHolder<PotionBrewingRecipe> backing;
    private final List<EmiIngredient> inputs;
    private final EmiStack output;
    private final int cookingTime;
    /** The plant whose powder (or itself) goes in, for the ribbon; null when none does. */
    private final net.minecraft.world.item.Item plant;

    public PotionBrewingEmiRecipe(EmiRecipeCategory category, RecipeHolder<PotionBrewingRecipe> holder) {
        this.category = category;
        this.backing = holder;
        this.id = holder.id().withPrefix("/potion_brewing/");
        PotionBrewingRecipe recipe = holder.value();
        this.cookingTime = recipe.cookingTime();
        this.inputs = new ArrayList<>();
        for (CountedIngredient ci : recipe.ingredients()) {
            this.inputs.add(EmiIngredient.of(ci.ingredient(), ci.count()));
        }
        this.output = EmiStack.of(recipe.output());
        net.minecraft.world.item.Item from = null;
        for (EmiIngredient in : inputs) {
            if (from == null && !in.getEmiStacks().isEmpty()) {
                from = EmiChain.plantOf(in.getEmiStacks().get(0).getItemStack().getItem());
            }
        }
        this.plant = from;
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeHolder<PotionBrewingRecipe> getBackingRecipe() {
        return backing;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return List.of(output);
    }

    @Override
    public int getDisplayWidth() {
        return 176;
    }

    @Override
    public int getDisplayHeight() {
        return plant == null ? 106 : 128;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        int level = Alchemy.recipeLevel(backing.id());
        EmiForgeWidgets.addCardBackdrop(widgets, getDisplayWidth(), getDisplayHeight());
        EmiForgeWidgets.addActions(widgets, getDisplayWidth(), 61, "brew", 3);
        EmiForgeWidgets.addBanner(widgets, getDisplayWidth(),
            Component.translatable("emi.mod_template.alchemy.level", level),
            Component.translatable("emi.mod_template.alchemy.time", cookingTime / 20f), 0xFF97E4FF);
        widgets.addDrawable(0, 13, getDisplayWidth(), 2, (g, mx, my, delta) ->
            g.fill(0, 0, getDisplayWidth(), 2, Alchemy.level(Minecraft.getInstance().player) >= level
                ? 0xFF77C39A : 0xFFE57468));
        for (int i = 0; i < inputs.size() && i < INPUT_SLOTS.length; i++) {
            widgets.addSlot(inputs.get(i), INPUT_SLOTS[i][0], INPUT_SLOTS[i][1]);
        }

        // cookingTime is in ticks; EMI's filling arrow wants milliseconds (20 ticks = 1000 ms).
        widgets.addSlot(EmiStack.of(BlockRegistry.ALCHEMY_TABLE), 65, 29).catalyst(true)
            .appendTooltip(Component.translatable("message.mod_template.table.boiling"));
        widgets.addFillingArrow(98, 30, Math.max(1, cookingTime) * 50);
        widgets.addSlot(output, 141, 25).large(true).recipeContext(this);
        if (plant != null) {
            widgets.add(new EmiChain(105, getDisplayWidth(), plant, EmiChain.BREW));
        }
    }
}

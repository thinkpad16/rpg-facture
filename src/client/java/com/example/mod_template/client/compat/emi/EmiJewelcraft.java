package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Server-synced engraving recipes. Keep locked pieces discoverable for commissions. */
final class EmiJewelcraft implements EmiRecipe {
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("jewelcraft"), EmiStack.of(ModBlocks.JEWELER_TABLE));
    private static final int WIDTH = 206;
    private static final int COLUMNS = 6;
    private final ForgingRecipe recipe;
    private final List<EmiIngredient> inputs;

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.JEWELER_TABLE));
        for (ForgingRecipe recipe : ForgingRecipes.JEWEL_CLIENT.all()) {
            registry.addRecipe(new EmiJewelcraft(recipe));
        }
    }

    private EmiJewelcraft(ForgingRecipe recipe) {
        this.recipe = recipe;
        inputs = recipe.needs().stream().map(p -> EmiIngredient.of(p.ingredient(), p.count())).toList();
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() {
        return ModTemplate.id("/jewelcraft/" + recipe.id().getNamespace() + "/" + recipe.id().getPath());
    }
    @Override public List<EmiIngredient> getInputs() { return inputs; }
    @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(recipe.result())); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(ModBlocks.JEWELER_TABLE)); }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return 97 + 20 * ((inputs.size() - 1) / COLUMNS); }

    @Override
    public void addWidgets(WidgetHolder w) {
        int height = getDisplayHeight();
        int center = (height - 44 + 15) / 2;
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, height);
        EmiForgeWidgets.addActions(w, getDisplayWidth(), height - 44, "jewel", 3);
        EmiForgeWidgets.addBanner(w, WIDTH, Component.translatable("screen.mod_template.jewelcraft.make"),
            Component.literal(recipe.strikes() + "×"), 0xFFE2B8FF);
        Component level = Component.translatable("screen.mod_template.jewelcraft.needs_level", recipe.level());
        w.addDrawable(0, 0, WIDTH, 14, (g, mx, my, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            boolean open = Unlocks.effectiveLevel(mc.player, Profession.JEWELER) >= recipe.level();
            g.drawString(mc.font, level, WIDTH - 37 - mc.font.width(level), 3, open ? 0xFF94EBAC : 0xFFFF998D, true);
        });
        w.addSlot(EmiStack.of(ModBlocks.JEWELER_TABLE), 5, center - 9).catalyst(true);
        for (int i = 0; i < inputs.size(); i++) {
            int row = i / COLUMNS;
            int count = Math.min(COLUMNS, inputs.size() - row * COLUMNS);
            int x = 86 - count * 10 + (i % COLUMNS) * 20;
            var slot = w.addSlot(inputs.get(i), x, 25 + row * 20);
            if (i == 0 && recipe.base() != null) {
                slot.appendTooltip(Component.translatable("emi.mod_template.jewel.base"));
            }
        }
        w.addFillingArrow(148, center - 8, 2200);
        w.addSlot(EmiStack.of(recipe.result()), 175, center - 13).large(true).recipeContext(this);
    }
}

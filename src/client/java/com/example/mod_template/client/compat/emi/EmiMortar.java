package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.MortarBlockEntity;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Show fresh plants in pairs so even the half-powder tier has an exact yield. */
record EmiMortar(ResourceLocation id, EmiStack input, EmiStack output) implements EmiRecipe {
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("mortar"), EmiStack.of(AlchemyContent.MORTAR));

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(AlchemyContent.MORTAR));
        AlchemyContent.powders().forEach((kind, powder) -> {
            for (int tier = 0; tier < kind.tiers(); tier++) {
                var drop = kind.drop(tier);
                if (drop == null) {
                    continue;
                }
                ItemStack plants = new ItemStack(drop, 2);
                ResourceLocation item = BuiltInRegistries.ITEM.getKey(plants.getItem());
                int amount = Math.round(MortarBlockEntity.powderFor(plants, 3));
                registry.addRecipe(new EmiMortar(ModTemplate.id("/mortar/" + item.getNamespace() + "/" + item.getPath()),
                    EmiStack.of(plants), EmiStack.of(powder, amount)));
            }
        });
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return List.of(input); }
    @Override public List<EmiStack> getOutputs() { return List.of(output); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(AlchemyContent.MORTAR)); }
    @Override public int getDisplayWidth() { return 162; }
    @Override public int getDisplayHeight() { return 82; }

    @Override
    public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, getDisplayWidth(), getDisplayHeight());
        EmiForgeWidgets.addActions(w, getDisplayWidth(), 51, "mortar", 2);
        EmiForgeWidgets.addBanner(w, getDisplayWidth(), Component.translatable("emi.mod_template.mortar.fresh"),
            Component.literal("×" + output.getAmount()), 0xFFAADC97);
        w.addSlot(input, 10, 25);
        w.addSlot(EmiStack.of(AlchemyContent.MORTAR), 54, 25).catalyst(true);
        w.addFillingArrow(86, 26, 1800);
        w.addSlot(output, 126, 21).large(true).recipeContext(this)
            .appendTooltip(Component.translatable("emi.mod_template.mortar.yield"));
    }
}

package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.DryingRackBlockEntity;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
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
import net.minecraft.world.item.ItemStack;

/** Drying changes stack data, so show the dried stack without offering a recursive recipe tree. */
final class EmiDrying implements EmiRecipe {
    private static final EmiStack RACK = EmiStack.of(GatherContent.DRYING_RACK_ITEM);
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("herb_drying"), RACK);
    private static final int WIDTH = 250, HEIGHT = 130;
    private final EmiStack fresh, dried;
    private final ResourceLocation id;
    private final int seconds;

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, RACK);
        for (var holder : StationRecipes.of(StationRecipe.Kind.DRYING)) {
            for (ItemStack plant : holder.value().input().ingredient().getItems()) {
                registry.addRecipe(new EmiDrying(holder.id(), plant, holder.value()));
                break; // one card a recipe
            }
        }
    }

    private EmiDrying(ResourceLocation id, ItemStack plant, StationRecipe recipe) {
        this.id = id;
        this.seconds = DryingRackBlockEntity.dryTicks(recipe) / 20;
        fresh = EmiStack.of(plant.copyWithCount(1));
        dried = EmiStack.of(DryingRackBlockEntity.driedForm(plant, recipe));
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return List.of(fresh); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(RACK); }
    @Override public List<EmiStack> getOutputs() { return List.of(dried); }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return HEIGHT; }

    @Override public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, HEIGHT);
        EmiForgeWidgets.addBanner(w, WIDTH, Component.translatable("block.mod_template.drying_rack"),
            Component.translatable("emi.mod_template.drying.time", seconds), 0xFFA6E99C);
        w.addDrawable(6, 18, WIDTH - 12, 41, (g, x, y, d) -> {
            EmiForgeWidgets.drawDioramaFrame(g, 0, 0, WIDTH - 12, 41, 0x89C893);
            float phase = (System.currentTimeMillis() % 1800L) / 1800f;
            EmiForgeWidgets.drawArrowAnim(g, 43, 20, 98, phase, 0xFF9FDD83);
            EmiForgeWidgets.drawArrowAnim(g, 140, 20, 195, phase, 0xFFEAC064);
        });
        w.addSlot(fresh, 22, 29);
        w.addSlot(RACK, 116, 29).catalyst(true);
        w.addSlot(dried, 210, 29).recipeContext(this);
        var turns = Component.translatable("emi.mod_template.drying.turns", DryingRackBlockEntity.TURNS,
            DryingRackBlockEntity.CURL_WINDOW / 20);
        var bonus = Component.translatable("emi.mod_template.drying.powder");
        w.addDrawable(6, 62, WIDTH - 12, 44, (g, x, y, d) -> {
            var font = Minecraft.getInstance().font;
            EmiForgeWidgets.drawFitCentered(g, font, turns, 119, 1, WIDTH - 20, 0xFF3A2A18, false);
            g.fill(12, 18, 226, 21, 0xFF483E30);
            int progress = (int) (214 * (System.currentTimeMillis() % 6000L) / 6000L);
            g.fill(12, 18, 12 + progress, 21, 0xFF93D988);
            for (int i = 1; i <= DryingRackBlockEntity.TURNS; i++) {
                int at = 214 * i / (DryingRackBlockEntity.TURNS + 1);
                g.fill(10 + at, 15, 15 + at, 24, progress >= at ? 0xFFFFCF57 : 0xFFAC8B53);
            }
            EmiForgeWidgets.drawFitCentered(g, font, bonus, 119, 31, WIDTH - 20, 0xFF7A4A08, false);
        }).tooltipText(List.of(Component.translatable("emi.mod_template.drying.skill"),
            Component.translatable("tooltip.mod_template.mortar")));
        w.add(new EmiChain(107, WIDTH, fresh.getItemStack().getItem(), EmiChain.DRY));
    }
}

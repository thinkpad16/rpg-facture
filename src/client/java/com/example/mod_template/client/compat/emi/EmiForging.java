package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** EMI pages «Кування»: what goes on the anvil for each forged piece, the way from metal to piece step by step, the heat and the blacksmith level. */
final class EmiForging {

    static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("forging"),
        EmiStack.of(ModItems.FORGE_HAMMER)) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forging");
        }
    };

    private EmiForging() {
    }

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(com.example.mod_template.registry.ModBlocks.FORGE_ANVIL));
        registry.addWorkstation(CATEGORY, EmiStack.of(com.example.mod_template.registry.ModBlocks.FORGE_HEARTH));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModItems.FORGE_HAMMER));
        for (ForgingRecipe r : ForgingRecipes.CLIENT.all()) {
            registry.addRecipe(new Page(r));
        }
    }

    private static final class Page implements EmiRecipe {
        private final ForgingRecipe recipe;
        private final List<EmiIngredient> inputs = new ArrayList<>();
        /** How many of the inputs go into the blank; the rest are fittings, put on after the quench. */
        private final int forged;
        /** Fittings an upgrade needs anew (the old grip burns in the fire). */
        private final java.util.Set<String> again = new java.util.HashSet<>();

        Page(ForgingRecipe recipe) {
            this.recipe = recipe;
            List<ForgingRecipe.Part> forgedParts = recipe.forgedNeeds();
            for (ForgingRecipe.Part p : forgedParts) {
                inputs.add(EmiIngredient.of(p.ingredient(), p.count()));
            }
            forged = forgedParts.size();
            for (ForgingRecipe.Part p : ForgingRecipes.CLIENT.fittings(recipe)) {
                inputs.add(EmiIngredient.of(p.ingredient(), p.count()));
                if (recipe.ownFittings().stream().noneMatch(o -> o.key().equals(p.key()))) {
                    again.add(String.valueOf(inputs.size() - 1));
                }
            }
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return CATEGORY;
        }

        @Override
        public @Nullable ResourceLocation getId() {
            return ModTemplate.id("/forging/" + recipe.id().getNamespace() + "/" + recipe.id().getPath());
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(recipe.result()));
        }

        @Override
        public int getDisplayWidth() {
            return Math.max(176, stepCount() * 20 + 22);
        }

        /** The steps on the way: anvil, hammer, hearth, tongs, forging, quench, fitting, finish. */
        private int stepCount() {
            return 7 + (inputs.size() > forged ? 1 : 0);
        }

        private int rows() {
            return Math.max(1, (inputs.size() + 3) / 4);
        }

        @Override
        public int getDisplayHeight() {
            return 18 * rows() + 4 + 18 + 24;
        }

        /**
         * The materials and what they make, then the way there step by step, each step an item with its tooltip: lay
         * it on the anvil, the hammer makes the blank, heat it in the hearth, the tongs bring it to the anvil, forge it,
         * quench it in water. Last, the blacksmith level and the heat the metal needs.
         */
        @Override
        public void addWidgets(WidgetHolder w) {
            for (int i = 0; i < inputs.size(); i++) {
                var slot = w.addSlot(inputs.get(i), (i % 4) * 18, (i / 4) * 18);
                if (i >= forged) {
                    slot.appendTooltip(Component.translatable(again.contains(String.valueOf(i))
                        ? "emi.mod_template.forging.fitting_again" : "emi.mod_template.forging.fitting")
                        .withStyle(net.minecraft.ChatFormatting.GOLD));
                }
            }
            int rows = rows();
            w.addTexture(EmiTexture.EMPTY_ARROW, 80, Math.max(0, rows * 9 - 8));
            w.addSlot(getOutputs().get(0), 116, Math.max(0, rows * 9 - 9)).large(false).recipeContext(this);

            com.example.mod_template.forge.ForgeMetalLogic.MetalProfile profile =
                com.example.mod_template.forge.ForgeMetalLogic.profileFor(new net.minecraft.world.item.ItemStack(recipe.metal()));
            int heat = profile == null ? 850 : profile.minForgeTempC();
            int y = rows * 18 + 4;
            List<Object[]> stepList = new ArrayList<>(List.of(
                new Object[] {com.example.mod_template.registry.ModBlocks.FORGE_ANVIL, "lay", null},
                new Object[] {ModItems.FORGE_HAMMER, "blank", null},
                new Object[] {com.example.mod_template.registry.ModBlocks.FORGE_HEARTH, "heat", heat},
                new Object[] {ModItems.FORGE_TONGS, "carry", null},
                new Object[] {ModItems.FORGE_BLANK, "forge", recipe.strikes()},
                new Object[] {com.example.mod_template.registry.ModBlocks.QUENCH_BARREL, "quench",
                    (int) com.example.mod_template.smith.ForgeWork.QUENCH_MIN_C}));
            if (inputs.size() > forged) {
                stepList.add(new Object[] {com.example.mod_template.registry.ModBlocks.FORGE_ANVIL, "fit", null});
            }
            // the last third of the stars: the first sharpening of a weapon, the first oiling of the rest
            boolean weapon = recipe.kind().equals("weapon");
            stepList.add(new Object[] {weapon ? net.minecraft.world.item.Items.GRINDSTONE : ModItems.FORGE_OIL, weapon ? "sharpen" : "oil", null});
            Object[][] steps = stepList.toArray(new Object[0][]);
            for (int i = 0; i < steps.length; i++) {
                net.minecraft.world.level.ItemLike item = (net.minecraft.world.level.ItemLike) steps[i][0];
                String key = "emi.mod_template.forging.step." + steps[i][1];
                Component tip = steps[i][2] == null
                    ? Component.translatable(key, i + 1)
                    : Component.translatable(key, i + 1, steps[i][2]);
                w.addSlot(EmiStack.of(item), i * 20, y).appendTooltip(tip);
                if (i < steps.length - 1) {
                    w.addText(Component.literal("›"), i * 20 + 17, y + 5, 0xFF707070, false);
                }
            }
            w.addText(Component.literal("›"), steps.length * 20 - 3, y + 5, 0xFF707070, false);
            w.addSlot(getOutputs().get(0), steps.length * 20 + 2, y).recipeContext(this)
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stages"))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.level"))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stars"))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.legend"));
            Component info = recipe.level() > 0
                ? Component.translatable("emi.mod_template.forging.info", recipe.strikes(), recipe.level())
                : Component.translatable("emi.mod_template.forging.info_any", recipe.strikes());
            w.addText(info, 0, y + 22, 0xFF404040, false);
            w.addText(Component.translatable("emi.mod_template.forging.heat", heat), 0, y + 32, 0xFF8A4A20, false);
        }
    }
}

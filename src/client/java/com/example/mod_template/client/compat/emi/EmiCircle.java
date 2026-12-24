package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.CircleBlockEntity;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * EMI category for the Alchemist's Transmutation Circle (<= 158px tall):
 * shows powder swaps (4 -> 3), pristine mushroom powder -> essences (16/12 -> 1), and Magnum Opus (Nether Star -> Philosopher's Stone).
 */
final class EmiCircle implements EmiRecipe {

    private static final EmiStack CIRCLE = EmiStack.of(AlchemyContent.CIRCLE.asItem());
    static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("transmutation_circle"), CIRCLE);
    private static final int WIDTH = 250;
    private static final int HEIGHT = 114;

    private final ResourceLocation id;
    private final EmiIngredient input;
    private final EmiStack catalyst;
    private final EmiStack output;
    private final Component subtitle;
    private final Component note;

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, CIRCLE);

        for (var holder : StationRecipes.of(StationRecipe.Kind.TRANSMUTATION)) {
            StationRecipe r = holder.value();
            List<EmiStack> in = new ArrayList<>();
            for (ItemStack s : r.input().ingredient().getItems()) {
                ItemStack one = s.copyWithCount(Math.min(s.getMaxStackSize(), r.input().count()));
                if (r.numbers().quality() > 0) {
                    HerbQuality.writeToStack(one, HerbQuality.byLevel(r.numbers().quality()));
                }
                in.add(EmiStack.of(one));
            }
            // one of the circle's own works, or a recipe a pack added
            String own = switch (r.numbers().talent()) {
                case "ore_to_metal" -> "swap";
                case "metal_to_gem" -> "essence";
                case "magnum_opus" -> "opus";
                default -> "other";
            };
            boolean sample = r.numbers().sample() || own.equals("essence");
            registry.addRecipe(new EmiCircle(holder.id(), EmiIngredient.of(in),
                sample ? EmiStack.of(r.result().copyWithCount(1)) : CIRCLE, EmiStack.of(r.result()),
                Component.translatable("emi.mod_template.circle." + own + "_sub"),
                Component.translatable("emi.mod_template.circle." + own + "_note",
                    r.input().count(), CircleBlockEntity.cost(r, true))));
        }
    }

    private EmiCircle(ResourceLocation id, EmiIngredient input, EmiStack catalyst, EmiStack output, Component subtitle, Component note) {
        this.id = id;
        this.input = input;
        this.catalyst = catalyst;
        this.output = output;
        this.subtitle = subtitle;
        this.note = note;
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return List.of(input); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(CIRCLE, catalyst); }
    @Override public List<EmiStack> getOutputs() { return List.of(output); }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return HEIGHT; }

    @Override
    public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, HEIGHT);
        EmiForgeWidgets.addBanner(w, WIDTH,
            Component.translatable("block.mod_template.transmutation_circle"),
            subtitle, 0xFFC59BFF);
        w.addDrawable(6, 18, WIDTH - 12, 42, (g, x, y, d) -> {
            EmiForgeWidgets.drawDioramaFrame(g, 0, 0, WIDTH - 12, 42, 0x9B6BFF);
            float phase = (System.currentTimeMillis() % 1800L) / 1800f;
            EmiForgeWidgets.drawArrowAnim(g, 46, 20, 96, phase, 0xFFC59BFF);
            EmiForgeWidgets.drawArrowAnim(g, 142, 20, 192, phase, 0xFFEAC064);
        });
        w.addSlot(input, 22, 29);
        w.addSlot(catalyst, 114, 29).catalyst(true);
        w.addSlot(output, 208, 29).recipeContext(this);
        w.addDrawable(6, 64, WIDTH - 12, 44, (g, x, y, d) -> {
            var font = Minecraft.getInstance().font;
            EmiForgeWidgets.drawFitCentered(g, font, note, 119, 6, WIDTH - 20, 0xFF3A2A18, false);
            EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.circle.how"), 119, 24, WIDTH - 20, 0xFF6A35A8, false);
        });
    }
}

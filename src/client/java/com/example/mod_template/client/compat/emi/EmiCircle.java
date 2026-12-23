package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.CircleBlockEntity;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.registry.ModItems;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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

        // 1. Powder swaps: 4x any powder -> 3x target powder (holding target in offhand)
        List<Item> powders = new ArrayList<>();
        for (GatherKind kind : GatherKind.values()) {
            Item p = AlchemyContent.powder(kind);
            if (p != null && !powders.contains(p)) {
                powders.add(p);
            }
        }
        List<EmiStack> anyPowder4 = new ArrayList<>();
        for (Item p : powders) {
            anyPowder4.add(EmiStack.of(new ItemStack(p, CircleBlockEntity.REAGENT_IN)));
        }
        EmiIngredient anyPowderIn = EmiIngredient.of(anyPowder4);
        for (Item target : powders) {
            var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target);
            registry.addRecipe(new EmiCircle(
                ModTemplate.id("/circle/swap/" + key.getPath()),
                anyPowderIn,
                EmiStack.of(target),
                EmiStack.of(new ItemStack(target, CircleBlockEntity.REAGENT_OUT)),
                Component.translatable("emi.mod_template.circle.swap_sub"),
                Component.translatable("emi.mod_template.circle.swap_note")
            ));
        }

        // 2. Mushroom Essences: 16 (12 with Great Transmuter) Pristine Mushroom Powder -> Golden Mycelium / Abyssal Spores
        Item mushPowder = AlchemyContent.powder(GatherKind.HERB);
        if (mushPowder != null) {
            ItemStack pristineIn = new ItemStack(mushPowder, CircleBlockEntity.ESSENCE_COST);
            HerbQuality.writeToStack(pristineIn, HerbQuality.PRISTINE);
            for (RpgHerbTier t : new RpgHerbTier[] { RpgHerbTier.AMBERMOREL, RpgHerbTier.GLOOMSHROOM }) {
                Item ess = ModItems.essenceFor(t);
                if (ess != null) {
                    registry.addRecipe(new EmiCircle(
                        ModTemplate.id("/circle/essence/" + t.id()),
                        EmiStack.of(pristineIn),
                        EmiStack.of(ess),
                        EmiStack.of(ess),
                        Component.translatable("emi.mod_template.circle.essence_sub"),
                        Component.translatable("emi.mod_template.circle.essence_note",
                            CircleBlockEntity.ESSENCE_COST, CircleBlockEntity.ESSENCE_COST_GREAT)
                    ));
                }
            }
        }

        // 3. Magnum Opus: Nether Star -> Philosopher's Stone
        registry.addRecipe(new EmiCircle(
            ModTemplate.id("/circle/magnum_opus"),
            EmiStack.of(Items.NETHER_STAR),
            EmiStack.of(AlchemyContent.CIRCLE.asItem()),
            EmiStack.of(AlchemyContent.PHILOSOPHERS_STONE),
            Component.translatable("emi.mod_template.circle.opus_sub"),
            Component.translatable("emi.mod_template.circle.opus_note")
        ));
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
            g.drawCenteredString(font, note, 119, 6, 0xFFECE4C9);
            g.drawCenteredString(font, Component.translatable("emi.mod_template.circle.how"), 119, 24, 0xFFC59BFF);
        });
    }
}

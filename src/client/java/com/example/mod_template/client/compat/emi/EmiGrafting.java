package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.GraftCrops;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.profession.Profession;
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

/** Each pair is symmetric. Harvest icons are previews, never a crafting or transfer recipe. */
final class EmiGrafting implements EmiRecipe {
    private static final EmiStack TABLE = EmiStack.of(SeedSelection.TABLE);
    static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("grafting"), TABLE);
    static volatile boolean hasPairs;
    static volatile int registeredLevel = -1;
    private static volatile Object registeredTable;

    static boolean stale() {
        int now = Unlocks.effectiveLevel(Minecraft.getInstance().player, Profession.FARMER);
        return registeredTable != Unlocks.CLIENT.cropBlocks || registeredLevel != Unlocks.stepOf(now);
    }
    private static final int WIDTH = 254;
    private static final String KEY = "emi.mod_template.graft.";
    private final ResourceLocation id;
    private final int level;
    private final EmiStack base, donor, fruitA, fruitB;

    static void register(EmiRegistry registry) {
        hasPairs = false;
        int level = Unlocks.effectiveLevel(Minecraft.getInstance().player, Profession.FARMER);
        registeredLevel = Unlocks.stepOf(level);
        registeredTable = Unlocks.CLIENT.cropBlocks;
        if (level < 25) return;
        var crops = GraftCrops.registered().stream()
            .filter(c -> GraftCrops.unlockLevel(c, Unlocks.CLIENT) <= level
                && GraftCrops.unlockLevel(c, Unlocks.CLIENT) != Integer.MAX_VALUE).toList();
        for (int i = 0; i < crops.size(); i++) {
            for (int j = i + 1; j < crops.size(); j++) {
                String a = crops.get(i), b = crops.get(j);
                if (!GraftCrops.compatible(a, b)) continue;
                if (!hasPairs) {
                    registry.addCategory(CATEGORY);
                    registry.addWorkstation(CATEGORY, TABLE);
                    hasPairs = true;
                }
                registry.addRecipe(new EmiGrafting(a, b));
            }
        }
    }

    private EmiGrafting(String a, String b) {
        id = ModTemplate.id("/grafting/" + a.replace(':', '/') + "/" + b.replace(':', '/'));
        level = Math.max(25, Math.max(GraftCrops.unlockLevel(a, Unlocks.CLIENT), GraftCrops.unlockLevel(b, Unlocks.CLIENT)));
        base = EmiStack.of(GraftCrops.seed(a));
        donor = EmiStack.of(GraftCrops.seed(b));
        fruitA = EmiStack.of(GraftCrops.fruit(a));
        fruitB = EmiStack.of(GraftCrops.fruit(b));
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return List.of(base, donor); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(TABLE); }
    @Override public List<EmiStack> getOutputs() { return List.of(); }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return 141; }

    @Override public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, getDisplayHeight());
        EmiForgeWidgets.addBanner(w, WIDTH, Component.translatable(KEY + "title"), Component.literal(level + "+"), 0xFFA3E98A);
        w.addDrawable(0, 15, WIDTH, 36, (g, mx, my, delta) -> {
            var font = Minecraft.getInstance().font;
            for (int i = 0; i < 3; i++) {
                var label = Component.translatable(KEY + "label." + i);
                int x = i == 0 ? 37 : i == 1 ? 109 : 212;
                EmiForgeWidgets.drawTinyCentered(g, font, label, x, 1, 0xFF53381C,
                    Math.min(1f, 68f / Math.max(1, font.width(label))), false);
            }
            g.drawString(font, "+", 70, 18, 0xFF53381C, false);
        });
        w.addSlot(base, 28, 28).appendTooltip(Component.translatable(KEY + "how.1"));
        w.addSlot(donor, 100, 28).appendTooltip(Component.translatable(KEY + "how.2"));
        w.addSlot(TABLE, 139, 28).catalyst(true);
        w.addFillingArrow(162, 29, 2400);
        w.addSlot(fruitA, 192, 28).appendTooltip(Component.translatable(KEY + "preview"));
        w.addSlot(fruitB, 214, 28).appendTooltip(Component.translatable(KEY + "preview"));
        EmiForgeWidgets.addActions(w, WIDTH, 50, "graft", 5);
        w.add(new EmiForgeWidgets.NavButtonWidget(5, 121, WIDTH - 10, 16, Component.translatable(KEY + "back"),
            () -> EmiFarmer.start(true), null));
    }
}

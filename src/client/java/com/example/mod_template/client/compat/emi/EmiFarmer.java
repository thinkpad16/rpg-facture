package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.FarmerContent;
import com.example.mod_template.farmer.FarmerSupplies;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.farmer.SeedStorage;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** How-to pages are indexed by use, never as sources of free crops or animals. */
final class EmiFarmer implements EmiRecipe {
    private static final String KEY = "emi.mod_template.farmbook.";
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("farmbook"),
        EmiStack.of(FarmerSupplies.SICKLE));
    private static final int WIDTH = 296;
    private static final int SELECTION = 3;
    private static final List<EmiFarmer> PAGES = List.of(
        new EmiFarmer("soil", Items.IRON_HOE, FarmerContent.HUMUS, Items.WHEAT_SEEDS, Items.WHEAT, FarmerSupplies.SICKLE),
        new EmiFarmer("care", FarmerContent.TENDED_FARMLAND, FarmerSupplies.MINERAL, FarmerSupplies.ALCHEMICAL, Items.BONE_MEAL, FarmerSupplies.SATCHEL),
        new EmiFarmer("storage", SeedStorage.BAG, SeedStorage.CABINET_ITEM, Items.WHEAT_SEEDS, Items.DIRT, Items.COMPOSTER),
        new EmiFarmer("selection", SeedSelection.TABLE_ITEM, Items.CARROT, FarmerContent.HUMUS, Items.WHEAT, SeedStorage.BAG),
        new EmiFarmer("quality", Items.CARROT, SeedSelection.TABLE_ITEM, Items.WHEAT_SEEDS, FarmerContent.TENDED_FARMLAND, Items.WHEAT),
        new EmiFarmer("cross", Items.CARROT, Items.BEETROOT_SEEDS, SeedSelection.TABLE_ITEM, Items.BEETROOT, SeedStorage.BAG),
        new EmiFarmer("traits", SeedSelection.TABLE_ITEM, Items.FLOWERING_AZALEA, FarmerContent.HUMUS, Items.WHEAT, SeedSelection.TABLE_ITEM),
        new EmiFarmer("herd", Items.WHEAT, Items.CARROT, Items.BUCKET, Items.SHEARS, Items.MILK_BUCKET)
    );

    static EmiRecipe page(int index) { return PAGES.get(index); }

    static EmiRecipe start(boolean selection) { return PAGES.get(selection ? SELECTION : 0); }

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(SeedSelection.TABLE_ITEM));
        registry.addWorkstation(CATEGORY, EmiStack.of(SeedStorage.CABINET_ITEM));
        for (EmiFarmer page : PAGES) registry.addRecipe(page);
    }

    private final String key;
    private final List<EmiIngredient> icons = new ArrayList<>();
    private final ResourceLocation id;

    private EmiFarmer(String key, ItemLike... items) {
        this.key = KEY + key + ".";
        id = ModTemplate.id("/farmbook/" + key);
        for (ItemLike item : items) icons.add(EmiStack.of(item.asItem()));
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return icons; }
    @Override public List<EmiStack> getOutputs() { return List.of(); }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return 141; }

    @Override public void addWidgets(WidgetHolder w) {
        int page = PAGES.indexOf(this);
        int size = PAGES.size();
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, getDisplayHeight());
        EmiForgeWidgets.addBanner(w, WIDTH, Component.translatable(key + "title"),
            Component.literal((page + 1) + "/" + size), 0xFFA3E98A);
        for (int i = 0; i < icons.size(); i++) {
            int row = i;
            int y = 16 + i * 21;
            var heading = Component.translatable(key + i);
            var detail = Component.translatable(key + i + ".hint");
            w.addDrawable(3, y, WIDTH - 6, 20, (g, mx, my, delta) -> {
                var font = Minecraft.getInstance().font;
                g.fill(0, 0, WIDTH - 6, 20, row % 2 == 0 ? 0x60FFFFFF : 0x20A37A52);
                g.fill(0, 0, 13, 20, 0xFF345940);
                g.drawCenteredString(font, Integer.toString(row + 1), 6, 6, 0xFFFFFFFF);
                g.pose().pushPose();
                g.pose().translate(38, 1, 0);
                float scale = Math.min(1f, 247f / Math.max(1, Math.max(font.width(heading), font.width(detail))));
                g.pose().scale(scale, scale, 1);
                g.drawString(font, heading, 0, 0, 0xFF17432C, false);
                g.drawString(font, detail, 0, 10, 0xFF503727, false);
                g.pose().popPose();
            });
            w.addSlot(icons.get(i), 19, y + 1);
        }
        w.add(new EmiForgeWidgets.NavButtonWidget(4, 123, 60, 15, Component.translatable(KEY + "prev"),
            () -> PAGES.get((page + size - 1) % size), null));
        w.add(new EmiForgeWidgets.NavButtonWidget(232, 123, 60, 15, Component.translatable(KEY + "next"),
            () -> PAGES.get((page + 1) % size), null));
        if (page >= SELECTION && page <= 6 && EmiGrafting.hasPairs) {
            w.add(new EmiForgeWidgets.NavButtonWidget(68, 123, 160, 15,
                Component.translatable("emi.mod_template.graft.pairs"), null, EmiGrafting.CATEGORY));
        } else {
            w.add(new EmiForgeWidgets.NavButtonWidget(68, 123, 160, 15, Component.translatable(KEY + "back"),
                () -> EmiProfessions.guideRecipe(EmiProfessions.Guide.FARM), null));
        }
    }
}

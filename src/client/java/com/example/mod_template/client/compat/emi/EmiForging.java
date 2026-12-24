package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgeStagePlan;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Full Blacksmithing EMI integration:
 * <ul>
 *   <li>{@link #CATEGORY} («Кування»): every forged piece with separated hot metal vs cold fittings, temperature &amp;
 *       overheat specs, flip count, and a <b>clickable stage pipeline</b> that jumps directly into that exact item's
 *       heating / hammering / quenching / seating / sharpening / oiling pages;</li>
 *   <li>{@link #SEATING_CATEGORY} («Оздоблення і Насадка»): cold fitting &amp; multi-blow seating recipe per piece;</li>
 *   <li>{@link #FINISHING_CATEGORY} («Заточка, Олива і Ремонт»): grindstone sharpening, forge-oil coating, 3-tier
 *       field repair kits, and grindstone resmelting;</li>
 *   <li>{@link #INLAY_CATEGORY} («Інкрустація самоцвітами»): all 11 cut gems (5 miner cores + 6 RPG Jewelry gems)
 *       with exact Blacksmith level requirements and per-grade attribute bonuses;</li>
 *   <li>Delegates step-by-step handbook &amp; metal temperature charts to {@link EmiForgeStages}.</li>
 * </ul>
 */
final class EmiForging {

    static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("forging"),
        EmiStack.of(ModItems.FORGE_HAMMER)) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forging");
        }
    };

    static final EmiRecipeCategory FINISHING_CATEGORY = new EmiRecipeCategory(ModTemplate.id("forge_finishing"),
        EmiStack.of(Items.GRINDSTONE)) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forge_finishing");
        }
    };

    static final EmiRecipeCategory INLAY_CATEGORY = new EmiRecipeCategory(ModTemplate.id("forge_inlay"),
        EmiStack.of(Items.AMETHYST_SHARD)) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forge_inlay");
        }
    };

    private static final Map<Item, EmiRecipe> FORGING_BY_RESULT = new HashMap<>();
    private static final Map<Item, EmiRecipe> FINISHING_BY_RESULT = new HashMap<>();
    private static final Map<Item, EmiRecipe> INLAY_BY_GEM = new HashMap<>();

    private EmiForging() {
    }

    @Nullable
    static EmiRecipe forgingRecipe(Item result) {
        return FORGING_BY_RESULT.get(result);
    }

    @Nullable
    static EmiRecipe finishingRecipe(Item result) {
        return FINISHING_BY_RESULT.get(result);
    }

    @Nullable
    static EmiRecipe inlayRecipe(Item cutGem) {
        return INLAY_BY_GEM.get(cutGem);
    }

    static void register(EmiRegistry registry) {
        FORGING_BY_RESULT.clear();
        FINISHING_BY_RESULT.clear();
        INLAY_BY_GEM.clear();

        // A live blank is told apart by the item it becomes: R / U on it opens that item's step-by-step path card
        registry.setDefaultComparison(ModItems.FORGE_BLANK, EmiForgePath.blankComparison());

        // Register handbook stages + heating table first so stage lookups are ready immediately
        EmiForgeStages.register(registry);
        EmiForgePath.register(registry);

        // 1. Main Forging category
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.FORGE_ANVIL));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.FORGE_HEARTH));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.QUENCH_BARREL));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModItems.FORGE_HAMMER));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModItems.HEAVY_FORGE_HAMMER));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModItems.FORGE_TONGS));

        // 2. Finishing: Sharpening, Oiling, Repair Kits, Resmelting
        registry.addCategory(FINISHING_CATEGORY);
        registry.addWorkstation(FINISHING_CATEGORY, EmiStack.of(Items.GRINDSTONE));
        registry.addWorkstation(FINISHING_CATEGORY, EmiStack.of(ModBlocks.FORGE_ANVIL));
        registry.addWorkstation(FINISHING_CATEGORY, EmiStack.of(ModItems.FORGE_OIL));

        // 4. Gem Inlay
        registry.addCategory(INLAY_CATEGORY);
        registry.addWorkstation(INLAY_CATEGORY, EmiStack.of(ModBlocks.FORGE_ANVIL));

        for (ForgingRecipe r : ForgingRecipes.CLIENT.all()) {
            ForgingPage page = new ForgingPage(r);
            FORGING_BY_RESULT.put(r.result(), page);
            registry.addRecipe(page);

            if (ForgeWork.requiresSharpen(r) || ForgeWork.requiresOil(r)) {
                FinishingPage finPage = new FinishingPage(r);
                FINISHING_BY_RESULT.put(r.result(), finPage);
                registry.addRecipe(finPage);
            }
        }

        // Field Repair Kits I / II / III & Resmelting
        registry.addRecipe(new RepairKitPage("kit_1", ModItems.FIELD_REPAIR_KIT_1, 30, 1));
        registry.addRecipe(new RepairKitPage("kit_2", ModItems.FIELD_REPAIR_KIT_2, 50, 2));
        registry.addRecipe(new RepairKitPage("kit_3", ModItems.FIELD_REPAIR_KIT_3, 70, 3));
        registry.addRecipe(new ResmeltPage());

        // Cutting cards: one per stone, its cuts as text (the cut gems themselves need a world's registry)
        List<String> stones = new ArrayList<>();
        for (GemCatalog.Cut c : GemCatalog.ALL) {
            if (!stones.contains(c.stone())) {
                stones.add(c.stone());
            }
        }
        for (String stone : stones) {
            // a cut whose attribute comes from an absent mod cannot be made: do not promise it
            List<GemCatalog.Cut> known = GemCatalog.of(stone).stream()
                .filter(c -> BuiltInRegistries.ATTRIBUTE.containsKey(ResourceLocation.parse(c.attribute()))).toList();
            List<GemCatalog.Cut> cuts = known.isEmpty() ? GemCatalog.of(stone) : known;
            Item gemItem = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(cuts.get(0).gem())).orElse(null);
            if (gemItem != null && gemItem != Items.AIR) {
                InlayPage inlay = new InlayPage(stone, cuts, gemItem);
                INLAY_BY_GEM.put(gemItem, inlay);
                registry.addRecipe(inlay);
            }
        }
    }

    private static Component tierComponent(int tier) {
        String key = "hud.mod_template.tier." + Math.max(2, Math.min(5, tier));
        ChatFormatting fmt = tier >= 5 ? ChatFormatting.GOLD : tier == 4 ? ChatFormatting.LIGHT_PURPLE
            : tier == 3 ? ChatFormatting.AQUA : ChatFormatting.WHITE;
        return Component.translatable(key).withStyle(fmt);
    }

    private static int tierColor(int tier) {
        return tier >= 5 ? 0xFFFFC83C : tier == 4 ? 0xFFD084FF : tier == 3 ? 0xFF7AD8F0 : 0xFFE8DCC0;
    }

    // ------------------------------------------------------------------ Category 1: Main Forging Page

    private static final class ForgingPage implements EmiRecipe {
        private static final int CARD_W = 304;
        /** A star on the slots whose own stars go into the blank: smelted ingots and a farmer's leather and hides. */
        private static boolean graded(EmiIngredient part) {
            Item item = part.getEmiStacks().getFirst().getItemStack().getItem();
            return item == Items.LEATHER || item == Items.RABBIT_HIDE
                || com.example.mod_template.mining.crucible.CrucibleRecipes.all().stream().anyMatch(e -> e.result().is(item));
        }

        private static void star(WidgetHolder w, int x, int y, EmiIngredient part) {
            if (graded(part)) {
                w.addDrawable(x, y, 7, 7, (g, mx, my, d) -> {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 250);
                    g.drawString(Minecraft.getInstance().font, "★", 0, 0, 0xFFFFD24A, true);
                    g.pose().popPose();
                });
            }
        }

        private static final int CARD_H = 142;
        private final ForgingRecipe recipe;
        private final List<EmiIngredient> inputs = new ArrayList<>();
        private final List<EmiIngredient> hotInputs = new ArrayList<>();
        private final List<EmiIngredient> coldInputs = new ArrayList<>();

        ForgingPage(ForgingRecipe recipe) {
            this.recipe = recipe;
            for (ForgingRecipe.Part p : recipe.forgedNeeds()) {
                EmiIngredient ing = EmiIngredient.of(p.ingredient(), p.count());
                inputs.add(ing);
                if (ForgeWork.requiresWeldHeat(p.picture())) {
                    hotInputs.add(ing);
                } else {
                    coldInputs.add(ing);
                }
            }
        }

        @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/forging/" + recipe.id().getNamespace() + "/" + recipe.id().getPath()); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(recipe.result())); }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(
                EmiStack.of(ModBlocks.FORGE_ANVIL),
                EmiStack.of(ModBlocks.FORGE_HEARTH),
                EmiStack.of(ModBlocks.QUENCH_BARREL),
                EmiStack.of(ForgeWork.requiredHammerItem(recipe)),
                EmiStack.of(ModItems.FORGE_TONGS)
            );
        }

        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return CARD_H; }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, CARD_H);

            Component level = recipe.level() > 0
                ? Component.translatable("emi.mod_template.forging.lvl_badge", recipe.level())
                : Component.translatable("emi.mod_template.forging.lvl_any");
            EmiForgeWidgets.addBanner(w, CARD_W, level.copy().append("  ·  ").append(tierComponent(recipe.tier())),
                Component.empty(), tierColor(recipe.tier()));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 4, 1, 96, 13,
                Component.translatable("emi.mod_template.forging.open_guide"),
                () -> EmiForgePath.pathFor(recipe.result()), null));

            if (inputs.stream().anyMatch(ForgingPage::graded)) {
                int left = 8 + Minecraft.getInstance().font.width(level.copy().append("  ·  ").append(tierComponent(recipe.tier())));
                int right = CARD_W - 8 - Math.max(96, 12 + Minecraft.getInstance().font.width(Component.translatable("emi.mod_template.forging.open_guide")));
                Component legend = Component.translatable("emi.mod_template.forging.star_parts");
                w.addDrawable(left, 1, Math.max(1, right - left), 13, (g, mx, my, d) -> EmiForgeWidgets.drawFitCentered(g,
                    Minecraft.getInstance().font, legend, (right - left) / 2, 3, right - left - 6, 0xFFFFD24A, true))
                    .tooltipText(List.of(Component.translatable("emi.mod_template.forging.star_parts.tip")));
            }

            int matY = 17;
            int matH = 36;
            int hotW = Math.min(232 - coldInputs.size() * 19 - 8, Math.max(112, hotInputs.size() * 19 + 10));
            int coldX = 5 + hotW + 4;
            int coldW = 232 - hotW;

            w.addDrawable(5, matY, hotW, matH, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fillGradient(0, 0, hotW, matH, 0xFFF7E5C8, 0xFFEBD2AB);
                g.fill(0, 0, hotW, 2, 0xFFE86A18);
                g.fill(0, matH - 1, hotW, matH, 0xFF9C5420);
                g.fill(0, 2, 1, matH - 1, 0xFF9C5420);
                g.fill(hotW - 1, 2, hotW, matH - 1, 0xFF9C5420);
                Component lbl = Component.translatable("emi.mod_template.forging.box_hot");
                float sc = Math.min(0.94f, (hotW - 8f) / Math.max(1, font.width(lbl)));
                g.pose().pushPose();
                g.pose().translate(4f, 3.5f, 0f);
                g.pose().scale(sc, sc, 1f);
                g.drawString(font, lbl, 0, 0, 0xFF9C3408, false);
                g.pose().popPose();
            });
            for (int i = 0; i < hotInputs.size(); i++) {
                ItemStack sample = hotInputs.get(i).getEmiStacks().getFirst().getItemStack();
                int minimum = ForgeWork.minWeldTempC(ForgeMetalLogic.profileFor(sample));
                w.addSlot(hotInputs.get(i), 5 + (hotW - hotInputs.size() * 19) / 2 + i * 19, matY + 14)
                    .appendTooltip(Component.translatable("emi.mod_template.forging.hot_part", minimum).withStyle(ChatFormatting.GOLD));
            }

            w.addDrawable(coldX, matY, coldW, matH, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fillGradient(0, 0, coldW, matH, 0xFFEDE6D8, 0xFFDFD5C4);
                g.fill(0, 0, coldW, 2, 0xFF5A7898);
                g.fill(0, matH - 1, coldW, matH, 0xFF6A6E78);
                g.fill(0, 2, 1, matH - 1, 0xFF6A6E78);
                g.fill(coldW - 1, 2, coldW, matH - 1, 0xFF6A6E78);
                Component lbl = Component.translatable("emi.mod_template.forging.box_cold");
                float sc = Math.min(0.94f, (coldW - 8f) / Math.max(1, font.width(lbl)));
                g.pose().pushPose();
                g.pose().translate(4f, 3.5f, 0f);
                g.pose().scale(sc, sc, 1f);
                g.drawString(font, lbl, 0, 0, 0xFF3A526A, false);
                g.pose().popPose();
                if (coldInputs.isEmpty()) {
                    g.drawCenteredString(font, "—", coldW / 2, 18, EmiForgeWidgets.COL_MUTED);
                }
            });
            for (int i = 0; i < coldInputs.size(); i++) {
                w.addSlot(coldInputs.get(i), coldX + (coldW - coldInputs.size() * 19) / 2 + i * 19, matY + 14)
                    .appendTooltip(Component.translatable("emi.mod_template.forging.cold_part").withStyle(ChatFormatting.GRAY));
            }

            for (int i = 0; i < hotInputs.size(); i++) {
                star(w, 5 + (hotW - hotInputs.size() * 19) / 2 + i * 19, matY + 13, hotInputs.get(i));
            }
            for (int i = 0; i < coldInputs.size(); i++) {
                star(w, coldX + (coldW - coldInputs.size() * 19) / 2 + i * 19, matY + 13, coldInputs.get(i));
            }
            w.addFillingArrow(245, matY + 10, 2600);
            w.addSlot(EmiStack.of(recipe.result()), 273, matY + 5).large(true).recipeContext(this)
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stages").withStyle(ChatFormatting.GOLD))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.level").withStyle(ChatFormatting.GRAY))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stars").withStyle(ChatFormatting.YELLOW));

            var steps = ForgeStagePlan.stepsFor(recipe, ForgingRecipes.CLIENT);
            int row = Math.min(20, (CARD_H - 56) / steps.size());
            for (int i = 0; i < steps.size(); i++) {
                w.add(new ForgeInstruction(recipe, steps.get(i), i + 1, 5, 55 + i * row, CARD_W - 10, row));
            }
        }
    }

    // ------------------------------------------------------------------ Category 3: Sharpening / Oiling / Repair / Resmelt

    private static final class FinishingPage implements EmiRecipe {
        private final ForgingRecipe recipe;
        private final boolean sharpen;
        private final boolean oil;
        private final List<EmiIngredient> inputs;
        private final List<EmiIngredient> catalysts;

        FinishingPage(ForgingRecipe recipe) {
            this.recipe = recipe;
            this.sharpen = ForgeWork.requiresSharpen(recipe);
            this.oil = ForgeWork.requiresOil(recipe);
            this.inputs = oil ? List.of(EmiStack.of(recipe.result()), EmiStack.of(ModItems.FORGE_OIL))
                : List.of(EmiStack.of(recipe.result()));
            this.catalysts = sharpen && oil ? List.of(EmiStack.of(Items.GRINDSTONE), EmiStack.of(ModBlocks.FORGE_ANVIL))
                : List.of(EmiStack.of(sharpen ? Items.GRINDSTONE : ModBlocks.FORGE_ANVIL.asItem()));
        }

        private Component instruction() {
            if (!sharpen) {
                return Component.translatable("emi.mod_template.finish.oil.desc1");
            }
            return Component.translatable(oil ? "emi.mod_template.finish.sharpen.desc1"
                : "emi.mod_template.finish.sharpen_only.desc1");
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return FINISHING_CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forge_finishing/" + recipe.id().getNamespace() + "/" + recipe.id().getPath());
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return catalysts;
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(recipe.result()));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public int getDisplayWidth() {
            return 244;
        }

        @Override
        public int getDisplayHeight() {
            int maxW = getDisplayWidth() - 10;
            int h = 46;
            h += EmiForgeWidgets.wrappedHeight(instruction(), maxW, 10) + 2;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable(sharpen ? "emi.mod_template.finish.sharpen.desc2" : "emi.mod_template.finish.oil.desc2"), maxW, 10) + 7;
            return Math.max(110, h + 17);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable(sharpen ? "emi.mod_template.finish.sharpen.banner" : "emi.mod_template.finish.oil.banner"),
                tierComponent(recipe.tier()), tierColor(recipe.tier()));

            int rowY = 18;
            w.addSlot(EmiStack.of(recipe.result()), 5, rowY);
            w.addText(Component.literal("+"), 26, rowY + 5, EmiForgeWidgets.COL_MUTED, false);
            if (sharpen) {
                w.addSlot(EmiStack.of(Items.GRINDSTONE), 37, rowY).catalyst(true);
            }
            if (oil) {
                int oilX = sharpen ? 57 : 37;
                w.addSlot(EmiStack.of(ModItems.FORGE_OIL), oilX, rowY);
                w.addSlot(EmiStack.of(ModBlocks.FORGE_ANVIL), oilX + 20, rowY).catalyst(true);
            }
            w.addFillingArrow(103, rowY + 1, 2400);
            w.addSlot(EmiStack.of(recipe.result()), width - 31, rowY - 3).large(true).recipeContext(this)
                .appendTooltip(Component.translatable(sharpen ? "emi.mod_template.finish.sharpen.tip" : "emi.mod_template.finish.oil.tip")
                    .withStyle(ChatFormatting.GOLD));

            EmiForgeWidgets.addSectionRule(w, 42, width);

            int ty = 46;
            ty = EmiForgeWidgets.addWrappedText(w,
                instruction(),
                5, ty, width - 10, EmiForgeWidgets.COL_TEXT, 10) + 2;
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable(sharpen ? "emi.mod_template.finish.sharpen.desc2" : "emi.mod_template.finish.oil.desc2"),
                5, ty, width - 10, EmiForgeWidgets.COL_ACCENT, 10);

            int navY = height - 16;
            var leftBtn = new EmiForgeWidgets.NavButtonWidget(
                4, navY, 58, 13,
                Component.translatable("emi.mod_template.nav.to_forging"),
                () -> forgingRecipe(recipe.result()), null);
            var rightBtn = EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, navY, 68, 13,
                Component.translatable("emi.mod_template.nav.to_inlay"),
                null, INLAY_CATEGORY);
            w.add(leftBtn);
            w.add(rightBtn);
            Component guideLbl = Component.translatable("emi.mod_template.nav.stage_guide");
            int gw = Math.max(66, Minecraft.getInstance().font.width(guideLbl) + 10);
            int midX = (4 + leftBtn.width()) + Math.max(2, ((width - 4 - rightBtn.width()) - (4 + leftBtn.width()) - gw) / 2);
            w.add(new EmiForgeWidgets.NavButtonWidget(
                midX, navY, gw, 13, guideLbl,
                () -> EmiForgeStages.stageRecipe(sharpen ? EmiForgeStages.Stage.SHARPEN : EmiForgeStages.Stage.OIL), null));
        }
    }

    private static final class RepairKitPage implements EmiRecipe {
        private final String id;
        private final Item kit;
        private final int capPercent;
        private final int tierNum;

        RepairKitPage(String id, Item kit, int capPercent, int tierNum) {
            this.id = id;
            this.kit = kit;
            this.capPercent = capPercent;
            this.tierNum = tierNum;
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return FINISHING_CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forge_repair/" + id);
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return List.of(EmiStack.of(kit), EmiIngredient.of(List.of(
                EmiStack.of(Items.IRON_SWORD), EmiStack.of(Items.IRON_CHESTPLATE), EmiStack.of(Items.DIAMOND_SWORD))));
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(kit));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public int getDisplayWidth() {
            return 244;
        }

        @Override
        public int getDisplayHeight() {
            int descH = EmiForgeWidgets.wrappedHeight(
                Component.translatable("emi.mod_template.repair.desc", capPercent),
                getDisplayWidth() - 10, 10);
            return Math.max(86, 44 + descH + 6);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                kit.getDescription().copy(),
                Component.translatable("emi.mod_template.repair.cap_badge", capPercent),
                tierNum == 3 ? 0xFFFFC83C : tierNum == 2 ? 0xFF7AD8F0 : 0xFFE8DCC0);
            w.addSlot(EmiStack.of(kit), 5, 18);
            w.addText(Component.literal("+"), 26, 23, EmiForgeWidgets.COL_MUTED, false);
            w.addSlot(getInputs().get(1), 37, 18);
            w.addFillingArrow(69, 19, 2200);
            w.addSlot(EmiStack.of(Items.DIAMOND_SWORD), 105, 18);

            EmiForgeWidgets.addSectionRule(w, 40, width);
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.repair.desc", capPercent),
                5, 44, width - 10, EmiForgeWidgets.COL_TEXT, 10);
        }
    }

    private static final class ResmeltPage implements EmiRecipe {
        @Override
        public EmiRecipeCategory getCategory() {
            return FINISHING_CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forge_finishing/resmelt");
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return List.of(EmiIngredient.of(List.of(
                EmiStack.of(Items.IRON_SWORD), EmiStack.of(Items.IRON_CHESTPLATE), EmiStack.of(Items.NETHERITE_SWORD))));
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(EmiStack.of(Items.GRINDSTONE));
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(Items.IRON_INGOT));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public int getDisplayWidth() {
            return 244;
        }

        @Override
        public int getDisplayHeight() {
            int descH = EmiForgeWidgets.wrappedHeight(
                Component.translatable("emi.mod_template.resmelt.desc"),
                getDisplayWidth() - 10, 10);
            return Math.max(86, 44 + descH + 6);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable("emi.mod_template.resmelt.banner"),
                Component.translatable("emi.mod_template.resmelt.key"), 0xFFFFB84C);
            w.addSlot(getInputs().get(0), 5, 18);
            w.addText(Component.literal("+"), 26, 23, EmiForgeWidgets.COL_MUTED, false);
            w.addSlot(EmiStack.of(Items.GRINDSTONE), 37, 18).catalyst(true);
            w.addFillingArrow(69, 19, 2200);
            w.addSlot(EmiStack.of(Items.IRON_INGOT), 105, 18);
            EmiForgeWidgets.addSectionRule(w, 40, width);
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.resmelt.desc"),
                5, 44, width - 10, EmiForgeWidgets.COL_TEXT, 10);
        }
    }

    // ------------------------------------------------------------------ Category 6: Cut Gem Inlay

    private static final class InlayPage implements EmiRecipe {
        private final String stone;
        private final List<GemCatalog.Cut> cuts;
        private final Item gemItem;
        private final List<EmiIngredient> inputs;

        InlayPage(String stone, List<GemCatalog.Cut> cuts, Item gemItem) {
            this.stone = stone;
            this.cuts = cuts;
            this.gemItem = gemItem;
            this.inputs = List.of(EmiStack.of(gemItem));
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return INLAY_CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forge_inlay/" + stone);
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(EmiStack.of(ModBlocks.JEWELER_TABLE));
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(gemItem));
        }

        @Override
        public boolean supportsRecipeTree() {
            return false;
        }

        @Override
        public int getDisplayWidth() {
            return 244;
        }

        @Override
        public int getDisplayHeight() {
            int maxW = getDisplayWidth() - 10;
            int h = 44;
            for (GemCatalog.Cut c : cuts) {
                h += EmiForgeWidgets.wrappedHeight(cutLine(c), maxW, 10);
            }
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.cutting.desc"), maxW, 10) + 6;
            return Math.min(142, Math.max(90, h));
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width, gemItem.getDescription().copy(),
                Component.translatable("emi.mod_template.forging.lvl_any"), 0xFF7AD8F0);

            w.addSlot(inputs.get(0), 5, 18);
            w.addSlot(EmiStack.of(ModBlocks.JEWELER_TABLE), 37, 18).catalyst(true);
            w.addFillingArrow(71, 19, 2200);
            w.addText(Component.translatable("emi.mod_template.cutting.cuts", cuts.size()), 103, 23,
                EmiForgeWidgets.COL_ACCENT, false);

            EmiForgeWidgets.addSectionRule(w, 40, width);

            int ty = 44;
            for (GemCatalog.Cut c : cuts) {
                ty = EmiForgeWidgets.addWrappedText(w, cutLine(c), 5, ty, width - 10, EmiForgeWidgets.COL_ACCENT, 10);
            }
            EmiForgeWidgets.addWrappedText(w, Component.translatable("emi.mod_template.cutting.desc"),
                5, ty + 2, width - 10, EmiForgeWidgets.COL_TEXT, 10);

            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, 21, 60, 13,
                Component.translatable("emi.mod_template.nav.to_socket"),
                () -> EmiHowTo.byPath(EmiHowTo.SOCKET), null));
        }

        /** «+1–2.5% Attack Damage» for one cut, from its ★ to its ★★★★ value. */
        private static Component cutLine(GemCatalog.Cut c) {
            double lo = c.value(0);
            double hi = c.value(3);
            boolean pct = !c.operation().equals("add_value");
            String sign = lo < 0 ? "\u2212" : "+";
            String range = pct
                ? sign + trimNum(Math.abs(lo) * 100) + "\u2013" + trimNum(Math.abs(hi) * 100) + "%"
                : sign + trimNum(Math.abs(lo)) + "\u2013" + trimNum(Math.abs(hi));
            return Component.literal(range + " ").append(BuiltInRegistries.ATTRIBUTE.getOptional(ResourceLocation.parse(c.attribute())).<Component>map(a -> Component.translatable(a.getDescriptionId())).orElse(Component.literal(c.attribute())));
        }

        private static String trimNum(double v) {
            return Math.abs(v - Math.rint(v)) < 1e-4
                ? String.valueOf((long) Math.rint(v))
                : String.format(Locale.ROOT, "%.1f", v);
        }
    }
}

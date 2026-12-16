package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.compat.emi.EmiForgeScenes.CalloutStripWidget;
import com.example.mod_template.client.compat.emi.EmiForgeScenes.SceneController;
import com.example.mod_template.client.compat.emi.EmiForgeScenes.SceneViewportWidget;
import com.example.mod_template.client.compat.emi.EmiForgeScenes.StepRowWidget;
import com.example.mod_template.client.compat.emi.EmiForgeScenes.StepSpec;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.ForgeWork;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Interactive EMI handbook categories for Blacksmithing:
 * <ol>
 *   <li>{@link #STAGES_CATEGORY} («Етапи кування»): 8 linked visual guide cards with a 1–8 chapter jump bar,
 *       animated multi-frame blueprint workshop dioramas, synchronized clickable step callouts with keycaps and
 *       mini mouse icons, warning/tip strips, and full input/catalyst/output bindings;</li>
 *   <li>{@link #HEATING_CATEGORY} («Нагрів металів»): the interactive 5-flame chart ({@link FlamesCard}) plus one
 *       card per forgeable metal featuring a live blackbody spectrum bar and an interactive 5-flame shifted
 *       forging-window table.</li>
 * </ol>
 */
final class EmiForgeStages {

    enum Stage {
        BLANK(1, "blank"),
        HEAT(2, "heat"),
        FORGE(3, "forge"),
        QUENCH(4, "quench"),
        SHARPEN(5, "sharpen"),
        OIL(6, "oil"),
        INLAY(7, "inlay"),
        UTILITY(8, "utility");

        final int num;
        final String key;

        Stage(int num, String key) {
            this.num = num;
            this.key = key;
        }
    }

    private enum MidBtn {
        NONE, TEMPS, FLAMES
    }

    static final EmiRecipeCategory STAGES_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("forging_stages"),
        EmiStack.of(ModItems.FORGE_BLANK)
    ) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forging_stages");
        }
    };

    static final EmiRecipeCategory HEATING_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("forge_heating"),
        EmiStack.of(ModBlocks.FORGE_HEARTH)
    ) {
        @Override
        public Component getName() {
            return Component.translatable("emi.category.mod_template.forge_heating");
        }
    };

    private static final int STAGE_W = 304;
    private static final int CARD_W = 248;
    private static final int VIEW_H = 54;

    private static final Map<Stage, EmiRecipe> STAGE_MAP = new EnumMap<>(Stage.class);
    private static final Map<Item, EmiRecipe> HEAT_BY_METAL = new HashMap<>();
    private static @Nullable EmiRecipe flamesCard;

    private EmiForgeStages() {
    }

    @Nullable
    static EmiRecipe stageRecipe(Stage stage) {
        return STAGE_MAP.get(stage);
    }

    @Nullable
    static EmiRecipe heatingRecipe(Item metal) {
        return HEAT_BY_METAL.get(metal);
    }

    @Nullable
    static EmiRecipe flamesRecipe() {
        return flamesCard;
    }

    static void register(EmiRegistry registry) {
        STAGE_MAP.clear();
        HEAT_BY_METAL.clear();
        flamesCard = null;

        registry.addCategory(STAGES_CATEGORY);
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModBlocks.FORGE_ANVIL));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModBlocks.FORGE_HEARTH));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModBlocks.QUENCH_BARREL));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModBlocks.FORGE_TOOL_RACK));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(Items.GRINDSTONE));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModItems.FORGE_HAMMER));
        registry.addWorkstation(STAGES_CATEGORY, EmiStack.of(ModItems.FORGE_TONGS));

        registry.addCategory(HEATING_CATEGORY);
        registry.addWorkstation(HEATING_CATEGORY, EmiStack.of(ModBlocks.FORGE_HEARTH));
        registry.addWorkstation(HEATING_CATEGORY, EmiStack.of(ModItems.FORGE_TONGS));

        EmiIngredient ingots = EmiIngredient.of(List.of(
            EmiStack.of(Items.IRON_INGOT),
            EmiStack.of(Items.GOLD_INGOT),
            EmiStack.of(Items.NETHERITE_INGOT),
            EmiStack.of(ModItems.ingotFor(RpgOreTier.SUNBRASS)),
            EmiStack.of(ModItems.ingotFor(RpgOreTier.GLACITE)),
            EmiStack.of(ModItems.ingotFor(RpgOreTier.VERDANTITE)),
            EmiStack.of(ModItems.ingotFor(RpgOreTier.ASTRALITE)),
            EmiStack.of(ModItems.ingotFor(RpgOreTier.DRACONITE))
        ));
        EmiIngredient flameBeds = EmiIngredient.of(List.of(
            EmiStack.of(Items.COAL),
            EmiStack.of(Items.SOUL_SAND),
            EmiStack.of(Items.AMETHYST_BLOCK),
            EmiStack.of(Items.MAGMA_BLOCK),
            EmiStack.of(Items.CRYING_OBSIDIAN)
        ));
        EmiIngredient weapons = EmiIngredient.of(List.of(
            EmiStack.of(Items.IRON_SWORD),
            EmiStack.of(Items.DIAMOND_SWORD),
            EmiStack.of(Items.NETHERITE_SWORD),
            EmiStack.of(Items.IRON_AXE)
        ));
        EmiIngredient armors = EmiIngredient.of(List.of(
            EmiStack.of(Items.IRON_CHESTPLATE),
            EmiStack.of(Items.DIAMOND_CHESTPLATE),
            EmiStack.of(Items.NETHERITE_CHESTPLATE),
            EmiStack.of(Items.SHIELD)
        ));
        EmiIngredient fuels = EmiIngredient.of(List.of(
            EmiStack.of(Items.COAL),
            EmiStack.of(Items.CHARCOAL),
            EmiStack.of(Items.COAL_BLOCK),
            EmiStack.of(Items.BLAZE_ROD)
        ));
        EmiIngredient kits = EmiIngredient.of(List.of(
            EmiStack.of(ModItems.FIELD_REPAIR_KIT_1),
            EmiStack.of(ModItems.FIELD_REPAIR_KIT_2),
            EmiStack.of(ModItems.FIELD_REPAIR_KIT_3)
        ));
        List<EmiStack> cutGems = new ArrayList<>();
        for (var g : com.example.mod_template.jeweler.JewelerContent.CUT_GEMS.values()) {
            cutGems.add(EmiStack.of(g));
        }
        EmiIngredient gemPool = cutGems.isEmpty() ? EmiStack.of(Items.AMETHYST_SHARD) : EmiIngredient.of(cutGems);

        addStage(registry, new StageCard(
            Stage.BLANK, null, Stage.HEAT, MidBtn.TEMPS,
            List.of(ingots),
            List.of(EmiStack.of(ModBlocks.FORGE_HEARTH), EmiStack.of(ModItems.FORGE_TONGS), EmiStack.of(ModBlocks.FORGE_ANVIL), EmiStack.of(ModItems.FORGE_HAMMER)),
            List.of(EmiStack.of(ModItems.FORGE_BLANK)),
            "1/8", true, true, 0xFF8828,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_GOLD, "blank", 0, false, true),
                step("rmb", EmiForgeWidgets.KEY_CYAN, "blank", 1, false, true),
                step("lmb_rmb", EmiForgeWidgets.KEY_GREEN, "blank", 2, true, true)
            )
        ));
        addStage(registry, new StageCard(
            Stage.HEAT, Stage.BLANK, Stage.FORGE, MidBtn.FLAMES,
            List.of(EmiStack.of(ModItems.FORGE_BLANK), flameBeds),
            List.of(EmiStack.of(ModBlocks.FORGE_HEARTH), EmiStack.of(ModItems.FORGE_TONGS), fuels),
            List.of(EmiStack.of(ModItems.FORGE_BLANK)),
            "2/8", true, true, 0x38D4FF,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_CYAN, "heat", 0, false, true),
                step("rmb", EmiForgeWidgets.KEY_GOLD, "heat", 1, false, true),
                step("rmb", EmiForgeWidgets.KEY_GREEN, "heat", 2, false, true),
                step("shift_rmb", EmiForgeWidgets.KEY_GOLD, "heat", 3, false, true)
            )
        ));
        addStage(registry, new StageCard(
            Stage.FORGE, Stage.HEAT, Stage.QUENCH, MidBtn.FLAMES,
            List.of(EmiStack.of(ModItems.FORGE_BLANK)),
            List.of(EmiStack.of(ModBlocks.FORGE_ANVIL), EmiStack.of(ModItems.FORGE_HAMMER), EmiStack.of(ModItems.FORGE_TONGS)),
            List.of(EmiStack.of(ModItems.FORGE_BLANK)),
            "3/8", false, true, 0xFFD048,
            List.of(
                step("shift_rmb", EmiForgeWidgets.KEY_GOLD, "forge", 0, false, true),
                step("hold_lmb", EmiForgeWidgets.KEY_GREEN, "forge", 1, true, false),
                step("rmb", EmiForgeWidgets.KEY_PURPLE, "forge", 2, false, true),
                step("lmb", EmiForgeWidgets.KEY_CYAN, "forge", 3, true, false)
            )
        ));
        addStage(registry, new StageCard(
            Stage.QUENCH, Stage.FORGE, Stage.SHARPEN, MidBtn.NONE,
            List.of(EmiStack.of(ModItems.FORGE_BLANK), EmiStack.of(Items.WATER_BUCKET)),
            List.of(EmiStack.of(ModBlocks.QUENCH_BARREL), EmiStack.of(ModItems.FORGE_TONGS)),
            List.of(EmiStack.of(ModItems.FORGE_BLANK)),
            "4/8", true, true, 0x4EC8EC,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_CYAN, "quench", 0, false, true),
                step("rmb", EmiForgeWidgets.KEY_GOLD, "quench", 1, false, true),
                step("rmb", EmiForgeWidgets.KEY_GREEN, "quench", 2, false, true)
            )
        ));
        addStage(registry, new StageCard(
            Stage.SHARPEN, Stage.QUENCH, Stage.OIL, MidBtn.NONE,
            List.of(weapons),
            List.of(EmiStack.of(Items.GRINDSTONE)),
            List.of(EmiStack.of(Items.IRON_SWORD)),
            "5/8", false, true, 0xFFD048,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_GOLD, "sharpen", 0, false, true),
                step("hold_lmb", EmiForgeWidgets.KEY_GREEN, "sharpen", 1, true, false),
                step("release", EmiForgeWidgets.KEY_RED, "sharpen", 2, true, false)
            )
        ));
        addStage(registry, new StageCard(
            Stage.OIL, Stage.SHARPEN, Stage.INLAY, MidBtn.NONE,
            List.of(armors, EmiStack.of(ModItems.FORGE_OIL)),
            List.of(EmiStack.of(ModBlocks.FORGE_ANVIL)),
            List.of(EmiStack.of(Items.IRON_CHESTPLATE)),
            "6/8", false, true, 0x4EC8EC,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_CYAN, "oil", 0, false, true),
                step("hold_lmb", EmiForgeWidgets.KEY_GOLD, "oil", 1, true, false),
                step("rmb", EmiForgeWidgets.KEY_GREEN, "oil", 2, false, true)
            )
        ));
        addStage(registry, new StageCard(
            Stage.INLAY, Stage.OIL, Stage.UTILITY, MidBtn.NONE,
            List.of(weapons, gemPool),
            List.of(EmiStack.of(ModBlocks.FORGE_ANVIL)),
            List.of(EmiStack.of(Items.DIAMOND_SWORD)),
            "7/8", false, true, 0xC272F4,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_PURPLE, "inlay", 0, false, true),
                step("lmb", EmiForgeWidgets.KEY_GOLD, "inlay", 1, true, false),
                step("done", EmiForgeWidgets.KEY_GREEN, "inlay", 2, false, false)
            )
        ));
        addStage(registry, new StageCard(
            Stage.UTILITY, Stage.INLAY, null, MidBtn.NONE,
            List.of(kits, ingots),
            List.of(EmiStack.of(Items.GRINDSTONE), EmiStack.of(ModBlocks.FORGE_TOOL_RACK), EmiStack.of(ModItems.FORGE_TONGS)),
            List.of(EmiStack.of(Items.IRON_INGOT)),
            "8/8", false, false, 0x62C86A,
            List.of(
                step("rmb", EmiForgeWidgets.KEY_GREEN, "utility", 0, false, true),
                step("shift_rmb", EmiForgeWidgets.KEY_GOLD, "utility", 1, false, true),
                step("shift_rmb", EmiForgeWidgets.KEY_CYAN, "utility", 2, false, true)
            )
        ));

        // Elemental Hearth Flames overview card (first card inside «Нагрів металів»!)
        flamesCard = new FlamesCard();
        registry.addRecipe(flamesCard);

        // Heating cards for every forgeable metal (ordered by forging heat)
        addHeat(registry, Items.GOLD_INGOT, Items.RAW_GOLD, "gold");
        addHeat(registry, Items.COPPER_INGOT, Items.RAW_COPPER, "copper");
        addHeat(registry, ModItems.ingotFor(RpgOreTier.GLACITE), ModItems.rawFor(RpgOreTier.GLACITE), "glacite");
        addHeat(registry, ModItems.ingotFor(RpgOreTier.SUNBRASS), ModItems.rawFor(RpgOreTier.SUNBRASS), "sunbrass");
        addHeat(registry, ModItems.ingotFor(RpgOreTier.VERDANTITE), ModItems.rawFor(RpgOreTier.VERDANTITE), "verdantite");
        addHeat(registry, Items.IRON_INGOT, Items.RAW_IRON, "iron");
        addHeat(registry, ModItems.ingotFor(RpgOreTier.ASTRALITE), ModItems.rawFor(RpgOreTier.ASTRALITE), "astralite");
        addHeat(registry, Items.NETHERITE_INGOT, Items.NETHERITE_SCRAP, "netherite");
        addHeat(registry, ModItems.ingotFor(RpgOreTier.DRACONITE), ModItems.rawFor(RpgOreTier.DRACONITE), "draconite");
    }

    private static StepSpec step(String key, int accent, String stageKey, int idx, boolean leftMouse, boolean rightMouse) {
        return new StepSpec(
            "emi.mod_template.key." + key,
            accent,
            "emi.mod_template.step." + stageKey + "." + idx,
            leftMouse,
            rightMouse
        );
    }

    private static void addStage(EmiRegistry registry, StageCard card) {
        STAGE_MAP.put(card.stage, card);
        registry.addRecipe(card);
    }

    private static void addHeat(EmiRegistry registry, Item ingot, @Nullable Item raw, String id) {
        ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(new ItemStack(ingot));
        if (prof == null) {
            return;
        }
        HeatCard card = new HeatCard(id, ingot, raw, prof);
        HEAT_BY_METAL.put(ingot, card);
        if (raw != null) {
            HEAT_BY_METAL.put(raw, card);
        }
        registry.addRecipe(card);
    }

    /** Computes shifted {@code {minForge, maxForge, overheat}} °C for {@code profile} on a given {@link ForgeFlame}. */
    private static int[] shiftedWindow(ForgeMetalLogic.MetalProfile profile, ForgeFlame flame) {
        int off = ForgeWork.flameTempOffset(flame);
        int ceil = Math.round(flame.maxBlastTempC()) - 15;
        int over = Math.min(ceil, profile.overheatTempC() + off);
        int max = Math.min(over - 45, profile.maxForgeTempC() + off);
        int min = Math.min(max - 140, Math.max(450, profile.minForgeTempC() + off));
        return new int[]{min, max, over};
    }

    // ------------------------------------------------------------------ StageCard

    private static final class StageCard implements EmiRecipe {
        final Stage stage;
        final @Nullable Stage prev;
        final @Nullable Stage next;
        final MidBtn midBtn;
        final List<EmiIngredient> inputs;
        final List<EmiIngredient> catalysts;
        final List<EmiStack> outputs;
        final String badge;
        final boolean noteWarning;
        final boolean showReach;
        final int tintRgb;
        final List<StepSpec> steps;

        StageCard(Stage stage, @Nullable Stage prev, @Nullable Stage next, MidBtn midBtn,
                  List<EmiIngredient> inputs, List<EmiIngredient> catalysts, List<EmiStack> outputs,
                  String badge, boolean noteWarning, boolean showReach, int tintRgb, List<StepSpec> steps) {
            this.stage = stage;
            this.prev = prev;
            this.next = next;
            this.midBtn = midBtn;
            this.inputs = inputs;
            this.catalysts = catalysts;
            this.outputs = outputs;
            this.badge = badge;
            this.noteWarning = noteWarning;
            this.showReach = showReach;
            this.tintRgb = tintRgb;
            this.steps = steps;
        }

        @Override public EmiRecipeCategory getCategory() { return STAGES_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/forge_stage/" + stage.key); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return catalysts; }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return STAGE_W; }

        @Override
        public int getDisplayHeight() {
            int innerW = STAGE_W - 8;
            SceneController dummy = new SceneController(steps.size());
            int y = 29 + VIEW_H + 2; // banner (14) + chapter bar (11) + viewport (VIEW_H)
            for (int i = 0; i < steps.size(); i++) {
                y += new StepRowWidget(4, y, innerW, i, steps.get(i), dummy).height() + 1;
            }
            CalloutStripWidget note = new CalloutStripWidget(4, y + 1, innerW,
                Component.translatable("emi.mod_template.note." + stage.key), noteWarning);
            return y + 1 + note.height() + 2 + 18 + 2;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int innerW = width - 8;
            SceneController ctrl = new SceneController(steps.size());

            int y = 29 + VIEW_H + 2;
            List<StepRowWidget> rows = new ArrayList<>(steps.size());
            for (int i = 0; i < steps.size(); i++) {
                StepRowWidget row = new StepRowWidget(4, y, innerW, i, steps.get(i), ctrl);
                rows.add(row);
                y += row.height() + 1;
            }
            CalloutStripWidget note = new CalloutStripWidget(4, y + 1, innerW,
                Component.translatable("emi.mod_template.note." + stage.key), noteWarning);
            int barY = y + 1 + note.height() + 2;
            int navY = barY + 2;
            int height = barY + 18 + 2;

            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable("emi.mod_template.stage." + stage.key + ".title"),
                Component.literal(badge), 0xFFE8DCC0);

            // 1. Clickable 1..8 chapter jump strip
            w.add(new EmiForgeWidgets.MiniChapterBarWidget(4, 16, innerW, stage));

            // 2. Animated blueprint workshop diorama synced with step callouts
            w.add(new SceneViewportWidget(4, 29, innerW, VIEW_H, stage, ctrl, showReach, tintRgb));

            // 3. Clickable numbered step rows (keycap + mini mouse icon + crisp copy)
            for (StepRowWidget row : rows) {
                w.add(row);
            }

            // 4. Warning / troubleshooting tip callout strip
            w.add(note);

            // 5. Unified compact bottom bar: Prev | [inputs › output] + [optional shortcut] | Next
            int leftEdge = 4;
            if (prev != null) {
                Stage p = prev;
                var prevBtn = new EmiForgeWidgets.NavButtonWidget(
                    4, navY, 48, 14,
                    Component.translatable("emi.mod_template.nav.prev"),
                    () -> stageRecipe(p), null);
                w.add(prevBtn);
                leftEdge = 4 + prevBtn.width();
            }
            int rightEdge = width - 4;
            if (next != null) {
                Stage n = next;
                var nextBtn = EmiForgeWidgets.NavButtonWidget.rightAligned(
                    width - 4, navY, 48, 14,
                    Component.translatable("emi.mod_template.nav.next"),
                    () -> stageRecipe(n), null);
                w.add(nextBtn);
                rightEdge = width - 4 - nextBtn.width();
            }

            // Compute compact center cluster (input slots -> output slot + optional mid button)
            int inW = inputs.size() * 19;
            int outW = outputs.isEmpty() ? 0 : (10 + 18);
            int slotsW = inW + outW;
            EmiForgeWidgets.NavButtonWidget midWidget = null;
            int midW = 0;
            if (midBtn != MidBtn.NONE) {
                Component lbl = Component.translatable(
                    midBtn == MidBtn.FLAMES ? "emi.mod_template.flames.btn" : "emi.mod_template.nav.temps");
                midW = Math.max(64, Minecraft.getInstance().font.width(lbl) + 12);
                midWidget = midBtn == MidBtn.FLAMES
                    ? new EmiForgeWidgets.NavButtonWidget(0, navY, midW, 14, lbl, EmiForgeStages::flamesRecipe, HEATING_CATEGORY)
                    : new EmiForgeWidgets.NavButtonWidget(0, navY, midW, 14, lbl, null, HEATING_CATEGORY);
            }
            int clusterGap = (midWidget != null && slotsW > 0) ? 10 : 0;
            int clusterW = slotsW + clusterGap + midW;
            int cx = leftEdge + Math.max(4, (rightEdge - leftEdge - clusterW) / 2);
            for (EmiIngredient in : inputs) {
                w.addSlot(in, cx, barY);
                cx += 19;
            }
            if (!outputs.isEmpty()) {
                w.addText(Component.literal("›"), cx + 2, barY + 5, EmiForgeWidgets.COL_MUTED, false);
                w.addSlot(outputs.get(0), cx + 10, barY).recipeContext(this);
                cx += 28;
            }
            if (midWidget != null) {
                int mx = cx + clusterGap;
                Component lbl = Component.translatable(
                    midBtn == MidBtn.FLAMES ? "emi.mod_template.flames.btn" : "emi.mod_template.nav.temps");
                w.add(midBtn == MidBtn.FLAMES
                    ? new EmiForgeWidgets.NavButtonWidget(mx, navY, midW, 14, lbl, EmiForgeStages::flamesRecipe, HEATING_CATEGORY)
                    : new EmiForgeWidgets.NavButtonWidget(mx, navY, midW, 14, lbl, null, HEATING_CATEGORY));
            }
        }
    }

    // ------------------------------------------------------------------ FlamesCard

    private static final class FlamesCard implements EmiRecipe {
        private final List<EmiIngredient> inputs = List.of(
            EmiStack.of(Items.COAL),
            EmiStack.of(Items.SOUL_SAND),
            EmiStack.of(Items.AMETHYST_BLOCK),
            EmiStack.of(Items.MAGMA_BLOCK),
            EmiStack.of(Items.CRYING_OBSIDIAN)
        );

        @Override public EmiRecipeCategory getCategory() { return HEATING_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/forge_heating/_flames"); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(ModBlocks.FORGE_HEARTH), EmiStack.of(Items.FLINT_AND_STEEL)); }
        @Override public List<EmiStack> getOutputs() { return List.of(); }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }

        @Override
        public int getDisplayHeight() {
            int afterRows = 17 + ForgeFlame.values().length * 24;
            int noteH = new CalloutStripWidget(4, afterRows, CARD_W - 8,
                Component.translatable("emi.mod_template.flames.footer"), false).height();
            return afterRows + noteH + 3 + 13 + 3;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int innerW = width - 8;
            int afterRows = 17 + ForgeFlame.values().length * 24;
            CalloutStripWidget note = new CalloutStripWidget(4, afterRows, innerW,
                Component.translatable("emi.mod_template.flames.footer"), false);
            int navY = afterRows + note.height() + 3;
            int height = navY + 13 + 3;

            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable("emi.mod_template.flames.title"),
                Component.literal("5 · °C"), 0xFF66D8FF);

            int y = 17;
            for (ForgeFlame fl : ForgeFlame.values()) {
                final int accent = fl.primaryRgb() | 0xFF000000;
                final int deep = fl.deepRgb() | 0xFF000000;
                final int maxC = Math.round(fl.maxBlastTempC());
                final int shift = ForgeWork.flameTempOffset(fl);
                final int rowH = 22;
                final int idx = fl.id();
                w.addDrawable(4, y, innerW, rowH, (g, mx, my, d) -> {
                    Font font = Minecraft.getInstance().font;
                    g.fillGradient(0, 0, innerW, rowH, 0xFF281E17, 0xFF1A130F);
                    g.fill(0, 0, innerW, 1, 0xFF4A3624);
                    g.fill(0, rowH - 1, innerW, rowH, 0xFF120C08);
                    g.fill(innerW - 1, 1, innerW, rowH - 1, 0xFF3A2A1C);
                    g.fill(0, 0, 3, rowH, accent);

                    // Soft glow behind the block slot
                    EmiForgeWidgets.drawGlowDisc(g, 13, 11, 10, fl.primaryRgb(), 0.65f);

                    // Flame name + source block
                    g.drawString(font, Component.translatable(fl.nameKey()), 25, 2, accent, true);
                    g.drawString(font, Component.translatable(fl.sourceKey()), 25, 12, 0xFFCFC2AE, false);

                    // Right column: tier pill + temp shift on top, proportional blast bar + °C below
                    int rx = 132;
                    int rw = innerW - rx - 4;
                    Component tierLbl = Component.translatable("emi.mod_template.flames.tier." + idx);
                    int tw = font.width(tierLbl) + 6;
                    g.fill(rx, 2, rx + tw, 11, 0xAA100B08);
                    g.fill(rx, 2, rx + tw, 3, accent);
                    g.drawString(font, tierLbl, rx + 3, 3, 0xFFFFF0C8, false);

                    Component shiftLbl = Component.translatable("emi.mod_template.flames.shift", shift);
                    g.drawString(font, shiftLbl, rx + rw - font.width(shiftLbl), 3, 0xFFFFD878, false);

                    int barW = rw - 38;
                    int by = 14;
                    g.fill(rx, by, rx + barW, by + 5, 0xFF100B08);
                    float frac = Mth.clamp((maxC - 700f) / (1900f - 700f), 0.15f, 1.0f);
                    int fillW = Math.max(4, Math.round(barW * frac));
                    g.fillGradient(rx, by, rx + fillW, by + 5, accent, deep);
                    g.fill(rx, by, rx + fillW, by + 1, 0x55FFFFFF);

                    String cStr = maxC + "°C";
                    g.drawString(font, cStr, rx + rw - font.width(cStr), 12, 0xFFF2E6D2, false);
                });
                w.addSlot(EmiStack.of(fl.iconItem()), 8, y + 2).drawBack(false);
                y += 24;
            }

            w.add(note);
            w.add(new EmiForgeWidgets.NavButtonWidget(
                4, navY, 64, 13,
                Component.translatable("emi.mod_template.nav.prev"),
                () -> stageRecipe(Stage.HEAT), null));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, navY, 76, 13,
                Component.translatable("emi.mod_template.nav.to_forge"),
                () -> stageRecipe(Stage.FORGE), null));
        }
    }

    // ------------------------------------------------------------------ HeatCard

    private static final class HeatCard implements EmiRecipe {
        final String id;
        final Item ingot;
        final @Nullable Item raw;
        final ForgeMetalLogic.MetalProfile profile;
        final List<EmiIngredient> inputs;
        final List<EmiStack> outputs;

        HeatCard(String id, Item ingot, @Nullable Item raw, ForgeMetalLogic.MetalProfile profile) {
            this.id = id;
            this.ingot = ingot;
            this.raw = raw;
            this.profile = profile;
            List<EmiIngredient> ins = new ArrayList<>();
            ins.add(EmiStack.of(ingot));
            if (raw != null) {
                ins.add(EmiStack.of(raw));
            }
            ins.add(EmiStack.of(ModItems.FORGE_BLANK));
            this.inputs = List.copyOf(ins);
            this.outputs = List.of(EmiStack.of(ingot));
        }

        @Override public EmiRecipeCategory getCategory() { return HEATING_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/forge_heating/" + id); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(ModBlocks.FORGE_HEARTH), EmiStack.of(ModItems.FORGE_TONGS), EmiStack.of(Items.COAL)); }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }

        @Override
        public int getDisplayHeight() {
            int maxW = CARD_W - 10;
            int h = 55;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.heat.weld_line",
                ForgeWork.minWeldTempC(profile)), maxW, 10) + 1;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.heat.window_line",
                profile.minForgeTempC(), profile.maxForgeTempC()), maxW, 10) + 1;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.heat.overheat_line",
                profile.overheatTempC()), maxW, 10) + 1;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.heat.burn_line"), maxW, 10) + 4;
            h += 28 + 5; // 5-flame shifted window strip
            return Math.max(138, h + 16);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                ingot.getDescription().copy(),
                Component.literal(profile.minForgeTempC() + "–" + profile.maxForgeTempC() + "°C"),
                0xFFFFC85C);

            w.addSlot(EmiStack.of(ingot), 5, 18);
            if (raw != null) {
                w.addSlot(EmiStack.of(raw), 25, 18);
            }
            w.addSlot(EmiStack.of(ModBlocks.FORGE_HEARTH), 56, 18).catalyst(true);
            w.addSlot(EmiStack.of(ModItems.FORGE_TONGS), 76, 18).catalyst(true);
            w.addTexture(EmiTexture.FULL_FLAME, 102, 20);
            w.addSlot(EmiStack.of(ModItems.FORGE_BLANK), 124, 18)
                .appendTooltip(Component.translatable("emi.mod_template.heat.blank_tip").withStyle(ChatFormatting.GOLD));

            // Real smooth blackbody temperature spectrum bar with interactive cursor readout
            w.add(new EmiForgeWidgets.TempBarWidget(5, 41, width - 10, 9,
                profile.minForgeTempC(), profile.maxForgeTempC(), profile.overheatTempC()));

            int ty = 55;
            ty = EmiForgeWidgets.addWrappedText(w, Component.translatable("emi.mod_template.heat.weld_line",
                ForgeWork.minWeldTempC(profile)), 5, ty, width - 10, EmiForgeWidgets.COL_ACCENT, 10) + 1;
            ty = EmiForgeWidgets.addWrappedText(w, Component.translatable("emi.mod_template.heat.window_line",
                profile.minForgeTempC(), profile.maxForgeTempC()), 5, ty, width - 10, EmiForgeWidgets.COL_TEXT, 10) + 1;
            ty = EmiForgeWidgets.addWrappedText(w, Component.translatable("emi.mod_template.heat.overheat_line",
                profile.overheatTempC()), 5, ty, width - 10, 0xFFB02418, 10) + 1;
            ty = EmiForgeWidgets.addWrappedText(w, Component.translatable("emi.mod_template.heat.burn_line"),
                5, ty, width - 10, EmiForgeWidgets.COL_MUTED, 10) + 4;

            // Interactive 5-flame shifted forging-window strip (click any column -> FlamesCard)
            w.add(new FlameShiftStripWidget(5, ty, width - 10, 28, profile));

            int navY = height - 16;
            var prevBtn = new EmiForgeWidgets.NavButtonWidget(
                4, navY, 50, 13,
                Component.translatable("emi.mod_template.nav.prev"),
                () -> stageRecipe(Stage.HEAT), null);
            var nextBtn = EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, navY, 76, 13,
                Component.translatable("emi.mod_template.nav.to_forge"),
                () -> stageRecipe(Stage.FORGE), null);
            w.add(prevBtn);
            w.add(nextBtn);
            Component midLbl = Component.translatable("emi.mod_template.flames.btn");
            int midW = Math.max(62, Minecraft.getInstance().font.width(midLbl) + 12);
            int leftEnd = 4 + prevBtn.width();
            int rightStart = width - 4 - nextBtn.width();
            int midX = leftEnd + Math.max(2, (rightStart - leftEnd - midW) / 2);
            w.add(new EmiForgeWidgets.NavButtonWidget(
                midX, navY, midW, 13, midLbl, EmiForgeStages::flamesRecipe, null));
        }
    }

    /** 5-column interactive strip on {@link HeatCard} showing exact min–max°C per elemental hearth flame. */
    private static final class FlameShiftStripWidget extends Widget {
        private final Bounds bounds;
        private final ForgeMetalLogic.MetalProfile profile;

        FlameShiftStripWidget(int x, int y, int width, int height, ForgeMetalLogic.MetalProfile profile) {
            this.bounds = new Bounds(x, y, width, height);
            this.profile = profile;
        }

        @Override public Bounds getBounds() { return bounds; }

        private int cellW() {
            return (bounds.width() - 4 * 2) / 5;
        }

        private int indexAt(int mouseX) {
            int cw = cellW();
            int rel = mouseX - bounds.x();
            if (rel < 0) return -1;
            int idx = rel / (cw + 2);
            if (idx >= ForgeFlame.values().length || rel - idx * (cw + 2) >= cw) return -1;
            return idx;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            ForgeFlame[] all = ForgeFlame.values();
            int cw = cellW();
            int h = bounds.height();
            int hov = bounds.contains(mouseX, mouseY) ? indexAt(mouseX) : -1;
            for (int i = 0; i < all.length; i++) {
                ForgeFlame fl = all[i];
                int cx = bounds.x() + i * (cw + 2);
                int cy = bounds.y();
                int accent = fl.primaryRgb() | 0xFF000000;
                int bgTop = i == hov ? 0xFF3A2B1F : 0xFF271D16;
                int bgBot = i == hov ? 0xFF261B13 : 0xFF19120E;
                g.fillGradient(cx, cy, cx + cw, cy + h, bgTop, bgBot);
                g.fill(cx, cy, cx + cw, cy + 2, accent);
                g.fill(cx, cy + h - 1, cx + cw, cy + h, i == hov ? EmiForgeWidgets.BORDER_BRIGHT : 0xFF3C2C1E);
                g.fill(cx, cy + 2, cx + 1, cy + h - 1, 0xFF3C2C1E);
                g.fill(cx + cw - 1, cy + 2, cx + cw, cy + h - 1, 0xFF3C2C1E);

                Component shortName = Component.translatable("emi.mod_template.flames.short." + fl.id());
                g.drawCenteredString(font, shortName, cx + cw / 2, cy + 4, accent);

                int[] win = shiftedWindow(profile, fl);
                String range = win[0] + "–" + win[1];
                int rw = font.width(range);
                float sc = rw > cw - 4 ? (cw - 4f) / rw : 1f;
                g.pose().pushPose();
                g.pose().translate(cx + cw / 2f, cy + 16f, 0f);
                g.pose().scale(sc, sc, 1f);
                g.drawString(font, range, -rw / 2, 0, 0xFFF2E6D2, false);
                g.pose().popPose();
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            int idx = indexAt(mouseX);
            if (idx < 0) return List.of();
            ForgeFlame fl = ForgeFlame.values()[idx];
            int[] win = shiftedWindow(profile, fl);
            return List.of(
                ClientTooltipComponent.create(Component.translatable(fl.nameKey()).withStyle(fl.chatColor())
                    .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(fl.sourceKey()).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY)).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.heat.bar.window", win[0], win[1])
                    .withStyle(ChatFormatting.GOLD).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.heat.bar.overheat", win[2])
                    .withStyle(ChatFormatting.RED).getVisualOrderText()),
                ClientTooltipComponent.create(Component.translatable("emi.mod_template.forging.flames_click")
                    .withStyle(ChatFormatting.YELLOW).getVisualOrderText())
            );
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY) && flamesCard != null) {
                EmiForgeWidgets.clickSound();
                EmiApi.displayRecipe(flamesCard);
                return true;
            }
            return false;
        }
    }
}

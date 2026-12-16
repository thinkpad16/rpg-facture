package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.forge.ForgeFlame;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.jeweler.GemKind;
import com.example.mod_template.jeweler.JewelerContent;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.Comparison;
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
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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

        // Ignore NBT on live Forge Blanks so pressing U/R on any blank mid-forging matches all stage & assembly recipes!
        registry.setDefaultComparison(ModItems.FORGE_BLANK, Comparison.DEFAULT_COMPARISON);

        // Register handbook stages + heating table first so stage lookups are ready immediately
        EmiForgeStages.register(registry);

        // 1. Main Forging category
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.FORGE_ANVIL));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.FORGE_HEARTH));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModBlocks.QUENCH_BARREL));
        registry.addWorkstation(CATEGORY, EmiStack.of(ModItems.FORGE_HAMMER));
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

            FinishingPage finPage = new FinishingPage(r);
            FINISHING_BY_RESULT.put(r.result(), finPage);
            registry.addRecipe(finPage);
        }

        // Field Repair Kits I / II / III & Resmelting
        registry.addRecipe(new RepairKitPage("kit_1", ModItems.FIELD_REPAIR_KIT_1, 30, 1));
        registry.addRecipe(new RepairKitPage("kit_2", ModItems.FIELD_REPAIR_KIT_2, 50, 2));
        registry.addRecipe(new RepairKitPage("kit_3", ModItems.FIELD_REPAIR_KIT_3, 70, 3));
        registry.addRecipe(new ResmeltPage());

        // Cut Gem Inlay cards (all 11 GemKinds)
        for (GemKind kind : GemKind.ALL) {
            Item gemItem = JewelerContent.CUT_GEMS.get(kind.id());
            if (gemItem != null) {
                InlayPage inlay = new InlayPage(kind, gemItem);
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
        private final ForgingRecipe recipe;
        private final List<EmiIngredient> inputs = new ArrayList<>();
        private final int forgedCount;
        private final Set<Integer> againIdx = new HashSet<>();

        ForgingPage(ForgingRecipe recipe) {
            this.recipe = recipe;
            List<ForgingRecipe.Part> forgedParts = recipe.forgedNeeds();
            for (ForgingRecipe.Part p : forgedParts) {
                inputs.add(EmiIngredient.of(p.ingredient(), p.count()));
            }
            this.forgedCount = forgedParts.size();
            for (ForgingRecipe.Part p : ForgingRecipes.CLIENT.fittings(recipe)) {
                inputs.add(EmiIngredient.of(p.ingredient(), p.count()));
                if (recipe.ownFittings().stream().noneMatch(o -> o.key().equals(p.key()))) {
                    againIdx.add(inputs.size() - 1);
                }
            }
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forging/" + recipe.id().getNamespace() + "/" + recipe.id().getPath());
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(
                EmiStack.of(ModBlocks.FORGE_ANVIL),
                EmiStack.of(ModBlocks.FORGE_HEARTH),
                EmiStack.of(ModBlocks.QUENCH_BARREL),
                EmiStack.of(ModItems.FORGE_HAMMER),
                EmiStack.of(ModItems.FORGE_TONGS)
            );
        }

        @Override
        public List<EmiStack> getOutputs() {
            return List.of(EmiStack.of(recipe.result()));
        }

        private int rows() {
            return Math.max(1, (inputs.size() + 3) / 4);
        }

        private boolean hasFittings() {
            return inputs.size() > forgedCount;
        }

        @Override
        public int getDisplayWidth() {
            return 252;
        }

        @Override
        public int getDisplayHeight() {
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(new ItemStack(recipe.metal()));
            int minT = prof == null ? 850 : prof.minForgeTempC();
            int maxT = prof == null ? 1130 : prof.maxForgeTempC();
            int overT = prof == null ? 1210 : prof.overheatTempC();
            int flips = ForgeWork.flipPoints(recipe.strikes(), recipe.tier()).length;
            var comp = ForgeWork.complexityOf(recipe);
            int temperStages = ForgeWork.temperingStagesFor(recipe.tier(), comp.level());
            int quenchDips = ForgeWork.quenchDipsFor(recipe.tier(), comp.level());
            int maxW = getDisplayWidth() - 10;
            int topY = 26;
            int ruleY = topY + rows() * 19 + 2;
            int specY = ruleY + 3;
            int flameY = specY + 25;
            int pipeY = flameY + 23;
            int chipY = pipeY + 9;
            int infoY = chipY + 29;
            int h = infoY;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.forging.summary_temp", minT, maxT, overT), maxW, 9) + 1;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.forging.summary_flips_v2",
                flips, temperStages, quenchDips), maxW, 9) + 4;
            return h;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            int innerW = width - 10;
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            Component lvlBadge = recipe.level() > 0
                ? Component.translatable("emi.mod_template.forging.lvl_badge", recipe.level())
                : Component.translatable("emi.mod_template.forging.lvl_any");
            var comp = ForgeWork.complexityOf(recipe);
            ChatFormatting compFmt = comp == ForgeWork.ItemComplexity.HEAVY ? ChatFormatting.RED
                : comp == ForgeWork.ItemComplexity.LIGHT ? ChatFormatting.AQUA : ChatFormatting.GOLD;
            EmiForgeWidgets.addBanner(w, width,
                tierComponent(recipe.tier()).copy()
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("hud.mod_template.complexity." + comp.key()).withStyle(compFmt))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(lvlBadge.copy().withStyle(ChatFormatting.GRAY)),
                Component.translatable("emi.mod_template.forging.strikes_badge", recipe.strikes()),
                tierColor(recipe.tier()));

            // Crisp micro-legend for hot-weld vs cold material slots
            w.addDrawable(5, 16, innerW, 9, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 2, 4, 6, 0xFFFF8828);
                g.fill(0, 2, 4, 3, 0xFFFFD088);
                Component legend = Component.translatable("emi.mod_template.forging.mats_legend");
                g.pose().pushPose();
                g.pose().translate(6f, 1f, 0f);
                g.pose().scale(0.86f, 0.86f, 1f);
                g.drawString(font, legend, 0, 0, EmiForgeWidgets.COL_MUTED, false);
                g.pose().popPose();
            });

            // Input slots (hot metal vs cold parts marked with crisp corner indicator dots)
            int topY = 26;
            for (int i = 0; i < inputs.size(); i++) {
                int sx = 5 + (i % 4) * 19;
                int sy = topY + (i / 4) * 19;
                boolean isFit = i >= forgedCount;
                if (isFit) {
                    w.addDrawable(sx - 1, sy - 1, 20, 20, (g, mx, my, d) -> {
                        g.fill(0, 0, 20, 20, 0x35F2B838);
                        g.fill(0, 0, 20, 1, 0xFFF2C85B);
                        g.fill(0, 19, 20, 20, 0xFFB88424);
                        g.fill(0, 1, 1, 19, 0xFFE5B442);
                        g.fill(19, 1, 20, 19, 0xFFB88424);
                    });
                }
                var slot = w.addSlot(inputs.get(i), sx, sy);
                if (isFit) {
                    slot.appendTooltip(Component.translatable(againIdx.contains(i)
                        ? "emi.mod_template.forging.fitting_again" : "emi.mod_template.forging.fitting")
                        .withStyle(ChatFormatting.GOLD));
                } else {
                    final boolean hot = i < recipe.forgedNeeds().size()
                        && ForgeWork.requiresWeldHeat(recipe.forgedNeeds().get(i).picture());
                    slot.appendTooltip(Component.translatable(hot ? "emi.mod_template.forging.hot_part" : "emi.mod_template.forging.cold_part")
                        .withStyle(hot ? ChatFormatting.RED : ChatFormatting.GRAY));
                    w.addDrawable(sx + 1, sy + 1, 5, 5, (g, mx, my, d) -> {
                        g.pose().pushPose();
                        g.pose().translate(0f, 0f, 260f);
                        g.fill(0, 0, 5, 5, 0xDD140E0A);
                        g.fill(1, 1, 4, 4, hot ? 0xFFFF8828 : 0xFF7C8894);
                        if (hot) {
                            g.fill(1, 1, 2, 2, 0xFFFFE498);
                        }
                        g.pose().popPose();
                    });
                }
            }

            int midY = topY + Math.max(0, (rows() * 19 - 18) / 2);
            w.addFillingArrow(108, midY + 1, 2800);
            w.addSlot(EmiStack.of(ModItems.FORGE_BLANK), 150, midY)
                .appendTooltip(Component.translatable("emi.mod_template.forging.blank_slot_tip").withStyle(ChatFormatting.GOLD));
            w.addText(Component.literal("›"), 179, midY + 5, EmiForgeWidgets.COL_MUTED, false);
            w.addSlot(EmiStack.of(recipe.result()), 198, midY - 4).large(true).recipeContext(this)
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stages").withStyle(ChatFormatting.GOLD))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.level").withStyle(ChatFormatting.GRAY))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stars").withStyle(ChatFormatting.YELLOW))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.legend").withStyle(ChatFormatting.LIGHT_PURPLE));

            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(new ItemStack(recipe.metal()));
            int minT = prof == null ? 850 : prof.minForgeTempC();
            int maxT = prof == null ? 1130 : prof.maxForgeTempC();
            int overT = prof == null ? 1210 : prof.overheatTempC();
            int flips = ForgeWork.flipPoints(recipe.strikes(), recipe.tier()).length;
            int temperStages = ForgeWork.temperingStagesFor(recipe.tier(), comp.level());
            int quenchDips = ForgeWork.quenchDipsFor(recipe.tier(), comp.level());
            boolean weapon = "weapon".equals(recipe.kind());
            int cycles = ForgeWork.heatCyclesFor(recipe.tier(), comp.level());
            ForgeFlame[] flameSeq = ForgeWork.flameSequence(recipe);

            int ruleY = topY + rows() * 19 + 2;
            EmiForgeWidgets.addSectionRule(w, ruleY, width);

            // 3 side-by-side anvil specification mini-cards (Force / Style / Heat Cycles)
            int specY = ruleY + 3;
            int cardGap = 3;
            int cardW = (innerW - cardGap * 2) / 3;
            w.add(new SpecMiniCardWidget(5, specY, cardW, 22, 0xFFFFB038,
                Component.translatable("emi.mod_template.forging.spec_force_lbl"),
                Component.translatable(ForgeWork.forceKey(ForgeWork.requiredForce(recipe))),
                Component.translatable("emi.mod_template.forging.spec_force_tip")));
            w.add(new SpecMiniCardWidget(5 + cardW + cardGap, specY, cardW, 22, 0xFF4EC8EC,
                Component.translatable("emi.mod_template.forging.spec_bal_lbl"),
                Component.translatable(ForgeWork.balanceKey(ForgeWork.requiredBalance(recipe))),
                Component.translatable("emi.mod_template.forging.spec_bal_tip")));
            w.add(new SpecMiniCardWidget(5 + (cardW + cardGap) * 2, specY, cardW, 22, 0xFFD078FF,
                Component.translatable("emi.mod_template.forging.spec_cycles_lbl"),
                Component.literal(cycles + " ×"),
                Component.translatable("emi.mod_template.forging.spec_cycles_tip")));

            // Visual clickable elemental flame chain strip -> jumps straight to FlamesCard
            int flameY = specY + 25;
            w.add(new FlameChainWidget(5, flameY, innerW, 20, flameSeq));

            // Clickable Stage Pipeline Row with tiny crisp captions underneath each chip
            int pipeY = flameY + 23;
            w.addText(Component.translatable("emi.mod_template.forging.pipeline_label"), 5, pipeY, EmiForgeWidgets.COL_MUTED, false);
            int chipY = pipeY + 9;

            record ChipSpec(EmiStack icon, String labelKey, List<Component> tip, java.util.function.Supplier<EmiRecipe> target) { }
            List<ChipSpec> chips = new ArrayList<>();
            chips.add(new ChipSpec(
                EmiStack.of(ModItems.FORGE_HAMMER), "blank",
                List.of(
                    Component.translatable("emi.mod_template.chip.blank.title").withStyle(ChatFormatting.GOLD),
                    Component.translatable("emi.mod_template.chip.blank.desc", AnvilWork.WELD_HITS).withStyle(ChatFormatting.GRAY)
                ),
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.BLANK)
            ));
            chips.add(new ChipSpec(
                EmiStack.of(ModBlocks.FORGE_HEARTH), "heat",
                List.of(
                    Component.translatable("emi.mod_template.chip.heat.title").withStyle(ChatFormatting.GOLD),
                    Component.translatable("emi.mod_template.chip.heat.desc", minT, maxT, overT).withStyle(ChatFormatting.GRAY)
                ),
                () -> {
                    EmiRecipe h = EmiForgeStages.heatingRecipe(recipe.metal());
                    return h != null ? h : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                }
            ));
            chips.add(new ChipSpec(
                EmiStack.of(ModItems.FORGE_BLANK), "forge",
                List.of(
                    Component.translatable("emi.mod_template.chip.forge.title").withStyle(ChatFormatting.GOLD),
                    Component.translatable("emi.mod_template.chip.forge.desc", recipe.strikes(), flips, temperStages).withStyle(ChatFormatting.GRAY)
                ),
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE)
            ));
            chips.add(new ChipSpec(
                EmiStack.of(ModBlocks.QUENCH_BARREL), "quench",
                List.of(
                    Component.translatable("emi.mod_template.chip.quench.title").withStyle(ChatFormatting.AQUA),
                    Component.translatable("emi.mod_template.chip.quench.desc", (int) ForgeWork.QUENCH_MIN_C, quenchDips).withStyle(ChatFormatting.GRAY)
                ),
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.QUENCH)
            ));
            chips.add(new ChipSpec(
                EmiStack.of(weapon ? Items.GRINDSTONE : ModItems.FORGE_OIL), weapon ? "sharpen" : "oil",
                List.of(
                    Component.translatable(weapon ? "emi.mod_template.chip.sharpen.title" : "emi.mod_template.chip.oil.title")
                        .withStyle(ChatFormatting.GREEN),
                    Component.translatable(weapon ? "emi.mod_template.chip.sharpen.desc" : "emi.mod_template.chip.oil.desc")
                        .withStyle(ChatFormatting.GRAY)
                ),
                () -> {
                    EmiRecipe f = finishingRecipe(recipe.result());
                    return f != null ? f : EmiForgeStages.stageRecipe(weapon ? EmiForgeStages.Stage.SHARPEN : EmiForgeStages.Stage.OIL);
                }
            ));
            if (weapon) {
                chips.add(new ChipSpec(
                    EmiStack.of(ModItems.FORGE_OIL), "oil",
                    List.of(
                        Component.translatable("emi.mod_template.chip.oil.title").withStyle(ChatFormatting.AQUA),
                        Component.translatable("emi.mod_template.chip.oil.desc").withStyle(ChatFormatting.GRAY)
                    ),
                    () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.OIL)
                ));
            }

            int stepSpacing = chips.size() >= 6 ? 38 : 45;
            int totalSpan = (chips.size() - 1) * stepSpacing + 18;
            int cx = (width - totalSpan) / 2;
            for (int i = 0; i < chips.size(); i++) {
                ChipSpec c = chips.get(i);
                w.add(new EmiForgeWidgets.StageChipWidget(cx, chipY, c.icon(), i + 1, c.tip(), c.target(), null, false));
                final Component shortLbl = Component.translatable("emi.mod_template.chip_lbl." + c.labelKey());
                w.addDrawable(cx - 8, chipY + 19, 34, 8, (g, mx, my, d) -> {
                    Font font = Minecraft.getInstance().font;
                    int lw = font.width(shortLbl);
                    g.pose().pushPose();
                    g.pose().translate(17f, 1f, 0f);
                    g.pose().scale(0.76f, 0.76f, 1f);
                    g.drawString(font, shortLbl, -lw / 2, 0, EmiForgeWidgets.COL_TEXT, false);
                    g.pose().popPose();
                });
                if (i < chips.size() - 1) {
                    int ax = cx + 18 + (stepSpacing - 18) / 2 - 2;
                    w.addText(Component.literal("›"), ax, chipY + 5, EmiForgeWidgets.COL_MUTED, false);
                }
                cx += stepSpacing;
            }

            // Bottom concise wrapped technical summary
            int infoY = chipY + 29;
            infoY = EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.forging.summary_temp", minT, maxT, overT),
                5, infoY, innerW, EmiForgeWidgets.COL_ACCENT, 9) + 1;
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.forging.summary_flips_v2", flips, temperStages, quenchDips),
                5, infoY, innerW, EmiForgeWidgets.COL_MUTED, 9);
        }
    }

    /** Dark-rimmed mini spec card on {@link ForgingPage} (Force / Style / Heat Cycles) with hover tooltip. */
    private static final class SpecMiniCardWidget extends Widget {
        private final Bounds bounds;
        private final int accent;
        private final Component label;
        private final Component value;
        private final Component tooltip;

        SpecMiniCardWidget(int x, int y, int width, int height, int accent,
                           Component label, Component value, Component tooltip) {
            this.bounds = new Bounds(x, y, width, height);
            this.accent = accent | 0xFF000000;
            this.label = label;
            this.value = value;
            this.tooltip = tooltip;
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, hov ? 0xFFFBF3E0 : 0xFFEFE2C6, hov ? 0xFFF0E2C0 : 0xFFE3D2AF);
            g.fill(x, y, x + w, y + 2, accent);
            g.fill(x, y + h - 1, x + w, y + h, hov ? EmiForgeWidgets.BORDER_BRASS : EmiForgeWidgets.BORDER_DARK);
            g.fill(x, y + 2, x + 1, y + h - 1, EmiForgeWidgets.BORDER_DARK);
            g.fill(x + w - 1, y + 2, x + w, y + h - 1, EmiForgeWidgets.BORDER_DARK);

            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 4f, 0f);
            g.pose().scale(0.78f, 0.78f, 1f);
            g.drawString(font, label, -font.width(label) / 2, 0, EmiForgeWidgets.COL_MUTED, false);
            g.pose().popPose();

            int vw = font.width(value);
            float sc = vw > w - 6 ? (w - 6f) / vw : 1f;
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 12f, 0f);
            g.pose().scale(sc, sc, 1f);
            g.drawString(font, value, -vw / 2, 0, EmiForgeWidgets.COL_TEXT, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            Font font = Minecraft.getInstance().font;
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (FormattedCharSequence line : font.split(tooltip.copy().withStyle(ChatFormatting.GOLD), 210)) {
                out.add(ClientTooltipComponent.create(line));
            }
            return out;
        }
    }

    /** Clickable visual elemental flame-block chain on {@link ForgingPage} opening {@link EmiForgeStages#flamesRecipe()}. */
    private static final class FlameChainWidget extends Widget {
        private final Bounds bounds;
        private final ForgeFlame[] seq;

        FlameChainWidget(int x, int y, int width, int height, ForgeFlame[] seq) {
            this.bounds = new Bounds(x, y, width, height);
            this.seq = seq;
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, hov ? 0xFF33251B : 0xFF261C15, hov ? 0xFF221811 : 0xFF18110D);
            int rim = hov ? EmiForgeWidgets.BORDER_BRIGHT : EmiForgeWidgets.BORDER_BRASS;
            g.fill(x, y, x + w, y + 1, rim);
            g.fill(x, y + h - 1, x + w, y + h, EmiForgeWidgets.BORDER_DARK);
            g.fill(x, y + 1, x + 1, y + h - 1, rim);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, EmiForgeWidgets.BORDER_DARK);

            Component lbl = Component.translatable("emi.mod_template.forging.flames_lbl");
            g.drawString(font, lbl, x + 5, y + (h - 7) / 2, 0xFFFFE29A, true);

            int startX = x + font.width(lbl) + 15;
            int avail = Math.max(40, (x + w - 10) - startX);
            int step = seq.length <= 1 ? 28 : Math.min(30, avail / seq.length);
            int cy = y + h / 2;
            for (int i = 0; i < seq.length; i++) {
                ForgeFlame fl = seq[i];
                int ix = startX + i * step + 4;
                EmiForgeWidgets.drawGlowDisc(g, ix, cy, 8, fl.primaryRgb(), hov ? 0.85f : 0.6f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(fl.iconItem()), ix, cy, 0.82f);
                g.pose().pushPose();
                g.pose().translate(ix - 7.5f, cy - 7.0f, 220f);
                g.fill(-1, -1, 5, 6, 0xCC120B08);
                g.pose().scale(0.62f, 0.62f, 1f);
                g.drawString(font, String.valueOf(i + 1), 0, 0, fl.primaryRgb() | 0xFF000000, true);
                g.pose().popPose();
                if (i < seq.length - 1) {
                    g.drawCenteredString(font, "›", ix + step / 2, cy - 4, 0xFFC8B494);
                }
            }
            if (hov) {
                g.drawString(font, "?", x + w - 9, y + (h - 7) / 2, EmiForgeWidgets.COL_TITLE, true);
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            List<ClientTooltipComponent> out = new ArrayList<>();
            out.add(ClientTooltipComponent.create(Component.translatable("emi.mod_template.flames.title")
                .withStyle(ChatFormatting.GOLD).getVisualOrderText()));
            for (int i = 0; i < seq.length; i++) {
                ForgeFlame fl = seq[i];
                Component row = Component.literal((i + 1) + ". ").withStyle(ChatFormatting.GRAY)
                    .append(Component.translatable(fl.nameKey()).withStyle(fl.chatColor()))
                    .append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(fl.sourceKey()).withStyle(ChatFormatting.WHITE));
                out.add(ClientTooltipComponent.create(row.getVisualOrderText()));
            }
            out.add(ClientTooltipComponent.create(Component.translatable("emi.mod_template.forging.flames_click")
                .withStyle(ChatFormatting.YELLOW).getVisualOrderText()));
            return out;
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY)) {
                EmiRecipe target = EmiForgeStages.flamesRecipe();
                if (target != null) {
                    EmiForgeWidgets.clickSound();
                    EmiApi.displayRecipe(target);
                    return true;
                }
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ Category 3: Sharpening / Oiling / Repair / Resmelt

    private static final class FinishingPage implements EmiRecipe {
        private final ForgingRecipe recipe;
        private final boolean weapon;
        private final List<EmiIngredient> inputs;
        private final List<EmiIngredient> catalysts;

        FinishingPage(ForgingRecipe recipe) {
            this.recipe = recipe;
            this.weapon = "weapon".equals(recipe.kind());
            if (weapon) {
                this.inputs = List.of(EmiStack.of(recipe.result()));
                this.catalysts = List.of(EmiStack.of(Items.GRINDSTONE));
            } else {
                this.inputs = List.of(EmiStack.of(recipe.result()), EmiStack.of(ModItems.FORGE_OIL));
                this.catalysts = List.of(EmiStack.of(ModBlocks.FORGE_ANVIL));
            }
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
            return 212;
        }

        @Override
        public int getDisplayHeight() {
            int maxW = getDisplayWidth() - 10;
            int h = 46;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable(weapon ? "emi.mod_template.finish.sharpen.desc1" : "emi.mod_template.finish.oil.desc1"), maxW, 10) + 2;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable(weapon ? "emi.mod_template.finish.sharpen.desc2" : "emi.mod_template.finish.oil.desc2"), maxW, 10) + 7;
            return Math.max(110, h + 17);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable(weapon ? "emi.mod_template.finish.sharpen.banner" : "emi.mod_template.finish.oil.banner"),
                tierComponent(recipe.tier()), tierColor(recipe.tier()));

            int rowY = 18;
            w.addSlot(EmiStack.of(recipe.result()), 5, rowY);
            if (weapon) {
                w.addText(Component.literal("+"), 26, rowY + 5, EmiForgeWidgets.COL_MUTED, false);
                w.addSlot(EmiStack.of(Items.GRINDSTONE), 37, rowY).catalyst(true);
            } else {
                w.addText(Component.literal("+"), 26, rowY + 5, EmiForgeWidgets.COL_MUTED, false);
                w.addSlot(EmiStack.of(ModItems.FORGE_OIL), 37, rowY);
                w.addSlot(EmiStack.of(ModBlocks.FORGE_ANVIL), 57, rowY).catalyst(true);
            }
            w.addFillingArrow(103, rowY + 1, 2400);
            w.addSlot(EmiStack.of(recipe.result()), width - 31, rowY - 3).large(true).recipeContext(this)
                .appendTooltip(Component.translatable(weapon ? "emi.mod_template.finish.sharpen.tip" : "emi.mod_template.finish.oil.tip")
                    .withStyle(ChatFormatting.GOLD));

            EmiForgeWidgets.addSectionRule(w, 42, width);

            int ty = 46;
            ty = EmiForgeWidgets.addWrappedText(w,
                Component.translatable(weapon ? "emi.mod_template.finish.sharpen.desc1" : "emi.mod_template.finish.oil.desc1"),
                5, ty, width - 10, EmiForgeWidgets.COL_TEXT, 10) + 2;
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable(weapon ? "emi.mod_template.finish.sharpen.desc2" : "emi.mod_template.finish.oil.desc2"),
                5, ty, width - 10, EmiForgeWidgets.COL_ACCENT, 10);

            int navY = height - 16;
            w.add(new EmiForgeWidgets.NavButtonWidget(
                4, navY, 64, 13,
                Component.translatable("emi.mod_template.nav.to_forging"),
                () -> forgingRecipe(recipe.result()), null));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, navY, 74, 13,
                Component.translatable("emi.mod_template.nav.to_inlay"),
                null, INLAY_CATEGORY));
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
            return 212;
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
            return 212;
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
                Component.literal("Shift+ПКМ"), 0xFFFFB84C);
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
        private final GemKind kind;
        private final Item gemItem;
        private final List<EmiIngredient> inputs;

        InlayPage(GemKind kind, Item gemItem) {
            this.kind = kind;
            this.gemItem = gemItem;
            EmiIngredient gear = EmiIngredient.of(List.of(
                EmiStack.of(Items.IRON_SWORD), EmiStack.of(Items.DIAMOND_SWORD), EmiStack.of(Items.IRON_CHESTPLATE)));
            this.inputs = List.of(gear, EmiStack.of(gemItem));
        }

        @Override
        public EmiRecipeCategory getCategory() {
            return INLAY_CATEGORY;
        }

        @Override
        public ResourceLocation getId() {
            return ModTemplate.id("/forge_inlay/" + kind.id());
        }

        @Override
        public List<EmiIngredient> getInputs() {
            return inputs;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(EmiStack.of(ModBlocks.FORGE_ANVIL));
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
            return 212;
        }

        @Override
        public int getDisplayHeight() {
            int maxW = getDisplayWidth() - 10;
            String bonusSummary = formatBonusSummary(kind);
            int h = 44;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.inlay.bonus_line", bonusSummary), maxW, 10) + 2;
            h += EmiForgeWidgets.wrappedHeight(Component.translatable("emi.mod_template.inlay.desc"), maxW, 10) + 7;
            return Math.max(104, h + 17);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int height = getDisplayHeight();
            EmiForgeWidgets.addCardBackdrop(w, width, height);
            Component lvl = kind.level() > 0
                ? Component.translatable("emi.mod_template.forging.lvl_badge", kind.level())
                : Component.translatable("emi.mod_template.forging.lvl_any");
            EmiForgeWidgets.addBanner(w, width,
                gemItem.getDescription().copy(), lvl, 0xFF7AD8F0);

            w.addSlot(inputs.get(0), 5, 18);
            w.addText(Component.literal("+"), 26, 23, EmiForgeWidgets.COL_MUTED, false);
            w.addSlot(EmiStack.of(gemItem), 37, 18);
            w.addSlot(EmiStack.of(ModBlocks.FORGE_ANVIL), 57, 18).catalyst(true);
            w.addFillingArrow(91, 19, 2200);
            w.addSlot(EmiStack.of(Items.DIAMOND_SWORD), 127, 18);

            EmiForgeWidgets.addSectionRule(w, 40, width);

            String bonusSummary = formatBonusSummary(kind);
            int ty = 44;
            ty = EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.inlay.bonus_line", bonusSummary),
                5, ty, width - 10, EmiForgeWidgets.COL_ACCENT, 10) + 2;
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.inlay.desc"),
                5, ty, width - 10, EmiForgeWidgets.COL_TEXT, 10);

            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(
                width - 4, height - 16, 76, 13,
                Component.translatable("emi.mod_template.nav.stage_guide"),
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.INLAY), null));
        }

        private static String formatBonusSummary(GemKind kind) {
            if (kind.bonuses().isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < kind.bonuses().size(); i++) {
                GemKind.Bonus b = kind.bonuses().get(i);
                if (i > 0) {
                    sb.append(", ");
                }
                double lo = b.byGrade()[0];
                double hi = b.byGrade()[b.byGrade().length - 1];
                boolean pct = b.operation() != AttributeModifier.Operation.ADD_VALUE;
                String attrName = BuiltInRegistries.ATTRIBUTE.getOptional(b.attribute())
                    .map(a -> Component.translatable(a.getDescriptionId()).getString())
                    .orElse(b.attribute().getPath());
                if (pct) {
                    sb.append("+").append(Math.round(lo * 100)).append("–").append(Math.round(hi * 100)).append("% ").append(attrName);
                } else {
                    sb.append("+").append(trimNum(lo)).append("–").append(trimNum(hi)).append(" ").append(attrName);
                }
            }
            return sb.toString();
        }

        private static String trimNum(double v) {
            return Math.abs(v - Math.rint(v)) < 1e-4
                ? String.valueOf((long) Math.rint(v))
                : String.format(Locale.ROOT, "%.1f", v);
        }
    }
}

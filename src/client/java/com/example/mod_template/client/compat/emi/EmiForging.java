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
        private static final int CARD_W = 284;
        private static final int CARD_H = 134;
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

            // Top dark bronze banner
            Component lvlBadge = recipe.level() > 0
                ? Component.translatable("emi.mod_template.forging.lvl_badge", recipe.level())
                : Component.translatable("emi.mod_template.forging.lvl_any");
            var comp = ForgeWork.complexityOf(recipe);
            ChatFormatting compFmt = comp == ForgeWork.ItemComplexity.HEAVY ? ChatFormatting.RED
                : comp == ForgeWork.ItemComplexity.LIGHT ? ChatFormatting.AQUA : ChatFormatting.GOLD;
            EmiForgeWidgets.addBanner(w, CARD_W,
                tierComponent(recipe.tier()).copy()
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("hud.mod_template.complexity." + comp.key()).withStyle(compFmt))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(lvlBadge.copy().withStyle(ChatFormatting.GRAY)),
                Component.translatable("emi.mod_template.forging.strikes_badge", recipe.strikes()),
                tierColor(recipe.tier()));

            // ROW 1 (y = 17..53): Two clear visual ingredient boxes (Heat vs Cold) -> Big Result item
            int matY = 17;
            int matH = 36;
            int hotW = Math.max(66, Math.min(104, hotInputs.size() * 19 + 10));
            int coldX = 5 + hotW + 4;
            int coldW = Math.max(70, 214 - coldX);

            w.addDrawable(5, matY, hotW, matH, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fillGradient(0, 0, hotW, matH, 0xFFF7E5C8, 0xFFEBD2AB);
                g.fill(0, 0, hotW, 2, 0xFFE86A18);
                g.fill(0, matH - 1, hotW, matH, 0xFF9C5420);
                g.fill(0, 2, 1, matH - 1, 0xFF9C5420);
                g.fill(hotW - 1, 2, hotW, matH - 1, 0xFF9C5420);
                Component lbl = Component.translatable("emi.mod_template.forging.box_hot");
                float sc = Math.min(0.76f, (hotW - 8f) / Math.max(1, font.width(lbl)));
                g.pose().pushPose();
                g.pose().translate(4f, 3.5f, 0f);
                g.pose().scale(sc, sc, 1f);
                g.drawString(font, lbl, 0, 0, 0xFF9C3408, false);
                g.pose().popPose();
            });
            for (int i = 0; i < hotInputs.size(); i++) {
                w.addSlot(hotInputs.get(i), 9 + i * 19, matY + 14)
                    .appendTooltip(Component.translatable("emi.mod_template.forging.hot_part").withStyle(ChatFormatting.GOLD));
            }

            w.addDrawable(coldX, matY, coldW, matH, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fillGradient(0, 0, coldW, matH, 0xFFEDE6D8, 0xFFDFD5C4);
                g.fill(0, 0, coldW, 2, 0xFF5A7898);
                g.fill(0, matH - 1, coldW, matH, 0xFF6A6E78);
                g.fill(0, 2, 1, matH - 1, 0xFF6A6E78);
                g.fill(coldW - 1, 2, coldW, matH - 1, 0xFF6A6E78);
                Component lbl = Component.translatable("emi.mod_template.forging.box_cold");
                float sc = Math.min(0.76f, (coldW - 8f) / Math.max(1, font.width(lbl)));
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
                w.addSlot(coldInputs.get(i), coldX + 4 + i * 19, matY + 14)
                    .appendTooltip(Component.translatable("emi.mod_template.forging.cold_part").withStyle(ChatFormatting.GRAY));
            }

            w.addFillingArrow(219, matY + 10, 2600);
            w.addSlot(EmiStack.of(recipe.result()), 251, matY + 5).large(true).recipeContext(this)
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stages").withStyle(ChatFormatting.GOLD))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.level").withStyle(ChatFormatting.GRAY))
                .appendTooltip(Component.translatable("emi.mod_template.forging.step.stars").withStyle(ChatFormatting.YELLOW));

            // ROW 2 (y = 57..109): 4 Visual Station Tiles (NO paragraphs — pure icons + tiny scannable stats!)
            ForgeMetalLogic.MetalProfile prof = ForgeMetalLogic.profileFor(new ItemStack(recipe.metal()));
            int minT = prof == null ? 850 : prof.minForgeTempC();
            int maxT = prof == null ? 1130 : prof.maxForgeTempC();
            int overT = prof == null ? 1210 : prof.overheatTempC();
            int flips = ForgeWork.flipPoints(recipe.strikes(), recipe.tier()).length;
            int temperStages = ForgeWork.temperingStagesFor(recipe, 2.0f);
            boolean doMidQuench = ForgeWork.requiresMidQuench(recipe);
            boolean doFinalQuench = ForgeWork.requiresFinalQuench(recipe);
            boolean doSharpen = ForgeWork.requiresSharpen(recipe);
            boolean doOil = ForgeWork.requiresOil(recipe);
            boolean heavy = ForgeWork.requiresHeavyHammer(recipe);
            Item reqHammer = ForgeWork.requiredHammerItem(recipe);
            ForgeFlame[] flameSeq = ForgeWork.flameSequence(recipe);

            int tileY = 57;
            int tileH = 52;
            int tileGap = 7;
            // 4 tiles spanning x = 5 .. 279 (total 274px): 78 + 7 + 68 + 7 + 52 + 7 + 55 = 274px!
            int w1 = 78, w2 = 68, w3 = 52, w4 = 55;
            int x1 = 5;
            int x2 = x1 + w1 + tileGap;
            int x3 = x2 + w2 + tileGap;
            int x4 = x3 + w3 + tileGap;

            // Tile 1: Hearth & Exact Flame blocks + Temperature window
            List<Component> tip1 = new ArrayList<>();
            tip1.add(Component.translatable("emi.mod_template.vis.t1_tip_title").withStyle(ChatFormatting.GOLD));
            for (int i = 0; i < flameSeq.length; i++) {
                ForgeFlame fl = flameSeq[i];
                tip1.add(Component.literal((i + 1) + ". ").withStyle(ChatFormatting.GRAY)
                    .append(Component.translatable(fl.nameKey()).withStyle(fl.chatColor()))
                    .append(Component.literal(" (" ).withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(fl.sourceKey()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY)));
            }
            tip1.add(Component.translatable("emi.mod_template.forging.summary_temp", minT, maxT, overT).withStyle(ChatFormatting.YELLOW));
            tip1.add(Component.translatable("emi.mod_template.click_stage").withStyle(ChatFormatting.DARK_GRAY));
            w.add(new VisualFlameTile(x1, tileY, w1, tileH, flameSeq, minT + "–" + maxT + "°C", tip1));

            // Tile 2: Anvil & Clickable Required Hammer + strikes/cycles
            int cycles = flameSeq.length;
            int midQuenches = doMidQuench ? Math.max(0, cycles - 1) : 0;
            int totalQuenches = midQuenches + (doFinalQuench ? 1 : 0);
            List<Component> tip2 = new ArrayList<>();
            tip2.add(Component.translatable("emi.mod_template.vis.t2_tip_title").withStyle(ChatFormatting.GOLD));
            tip2.add(reqHammer.getDescription().copy().withStyle(heavy ? ChatFormatting.GOLD : ChatFormatting.AQUA));
            if (midQuenches > 0) {
                tip2.add(Component.translatable("emi.mod_template.vis.cycles_tip", cycles, midQuenches).withStyle(ChatFormatting.AQUA));
            }
            tip2.add(Component.translatable("emi.mod_template.forging.summary_flips_v2", flips, temperStages, totalQuenches).withStyle(ChatFormatting.GRAY));
            tip2.add(Component.translatable("emi.mod_template.click_stage").withStyle(ChatFormatting.DARK_GRAY));
            w.add(new VisualStationTile(x2, tileY, w2, tileH, 2, heavy ? 0xFFFFB038 : 0xFF4EC8EC,
                Component.translatable("emi.mod_template.vis.t2_hdr"),
                Component.translatable(heavy ? "emi.mod_template.vis.heavy" : "emi.mod_template.vis.light"),
                cycles >= 2
                    ? Component.translatable("emi.mod_template.vis.strikes_cycles", recipe.strikes(), cycles)
                    : Component.translatable("emi.mod_template.vis.strikes_flips", recipe.strikes(), flips),
                null, null, tip2, () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.FORGE)));
            // Live clickable hammer slot centered inside Tile 2!
            w.addSlot(EmiStack.of(reqHammer), x2 + (w2 - 18) / 2, tileY + 13).drawBack(false).catalyst(true);

            // Tile 3: Quench Barrel (respects datapack mid_quench & quench flags!)
            List<Component> tip3 = new ArrayList<>();
            tip3.add(Component.translatable("emi.mod_template.chip.quench.title").withStyle(ChatFormatting.AQUA));
            if (totalQuenches <= 0) {
                tip3.add(Component.translatable("emi.mod_template.vis.stage_optional").withStyle(ChatFormatting.GRAY));
            } else {
                if (midQuenches > 0) {
                    tip3.add(Component.translatable("emi.mod_template.vis.mid_quench_tip", midQuenches).withStyle(ChatFormatting.YELLOW));
                }
                tip3.add(Component.translatable("emi.mod_template.chip.quench.desc", (int) ForgeWork.QUENCH_MIN_C, totalQuenches).withStyle(ChatFormatting.GRAY));
            }
            tip3.add(Component.translatable("emi.mod_template.click_stage").withStyle(ChatFormatting.DARK_GRAY));
            w.add(new VisualStationTile(x3, tileY, w3, tileH, 3, totalQuenches > 0 ? 0xFF4EC8EC : 0xFF7A7A7A,
                Component.translatable("emi.mod_template.vis.t3_hdr"),
                totalQuenches > 0 ? Component.literal(totalQuenches + "×") : Component.literal("—"),
                totalQuenches > 0 ? Component.literal("≥" + (int) ForgeWork.QUENCH_MIN_C + "°C")
                    : Component.translatable("emi.mod_template.vis.skipped"),
                new ItemStack(ModBlocks.QUENCH_BARREL), null, tip3,
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.QUENCH)));

            // Tile 4: Grindstone + Oil / Grindstone only / Oil only / Direct finish (100% datapack-aware!)
            Component t4Line1 = (doSharpen && doOil) ? Component.translatable("emi.mod_template.vis.grind_oil")
                : doSharpen ? Component.translatable("emi.mod_template.vis.grind_only")
                : doOil ? Component.translatable("emi.mod_template.vis.oil_only")
                : Component.translatable("emi.mod_template.vis.direct_done");
            Component t4Line2 = (doSharpen || doOil)
                ? Component.translatable("emi.mod_template.vis.rmb")
                : Component.translatable("emi.mod_template.vis.skipped");
            ItemStack t4Icon1 = doSharpen ? new ItemStack(Items.GRINDSTONE)
                : doOil ? new ItemStack(ModItems.FORGE_OIL) : new ItemStack(recipe.result());
            ItemStack t4Icon2 = (doSharpen && doOil) ? new ItemStack(ModItems.FORGE_OIL) : null;
            List<Component> tip4 = new ArrayList<>();
            if (doSharpen && doOil) {
                tip4.add(Component.translatable("emi.mod_template.vis.t4_tip_weapon").withStyle(ChatFormatting.GREEN));
                tip4.add(Component.translatable("emi.mod_template.chip.sharpen.desc").withStyle(ChatFormatting.GRAY));
            } else if (doSharpen) {
                tip4.add(Component.translatable("emi.mod_template.vis.t4_tip_sharpen_only").withStyle(ChatFormatting.GREEN));
                tip4.add(Component.translatable("emi.mod_template.chip.sharpen.desc").withStyle(ChatFormatting.GRAY));
            } else if (doOil) {
                tip4.add(Component.translatable("emi.mod_template.vis.t4_tip_armor").withStyle(ChatFormatting.GREEN));
                tip4.add(Component.translatable("emi.mod_template.chip.oil.desc").withStyle(ChatFormatting.GRAY));
            } else {
                tip4.add(Component.translatable("emi.mod_template.vis.stage_optional").withStyle(ChatFormatting.GREEN));
            }
            tip4.add(Component.translatable("emi.mod_template.click_stage").withStyle(ChatFormatting.DARK_GRAY));
            w.add(new VisualStationTile(x4, tileY, w4, tileH, 4, (doSharpen || doOil) ? 0xFF62C86A : 0xFF9A9A9A,
                Component.translatable("emi.mod_template.vis.t4_hdr"),
                t4Line1, t4Line2, t4Icon1, t4Icon2, tip4,
                () -> EmiForgeStages.stageRecipe(doSharpen ? EmiForgeStages.Stage.SHARPEN : EmiForgeStages.Stage.OIL)));

            // Crisp chevron connectors between the 4 visual station tiles
            w.addDrawable(0, tileY, CARD_W, tileH, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                int cy = tileH / 2 - 4;
                g.drawCenteredString(font, "›", x1 + w1 + 4, cy, EmiForgeWidgets.COL_ACCENT);
                g.drawCenteredString(font, "›", x2 + w2 + 4, cy, EmiForgeWidgets.COL_ACCENT);
                g.drawCenteredString(font, "›", x3 + w3 + 4, cy, EmiForgeWidgets.COL_ACCENT);
            });

            // ROW 3 (y = 114..129): Ultra-clean compact footer: Quality Badge (left) + Animated Guide Button (right)
            w.add(new CompactQualityBadge(5, 115, 152, 14));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 5, 115, 96, 14,
                Component.translatable("emi.mod_template.forging.open_guide"),
                () -> EmiForgeStages.stageRecipe(EmiForgeStages.Stage.BLANK), null));
        }
    }

    /** Visual Tile 1: Hearth flames + working temperature range (zero prose!). */
    private static final class VisualFlameTile extends Widget {
        private final Bounds bounds;
        private final ForgeFlame[] seq;
        private final String tempText;
        private final List<Component> tooltip;

        VisualFlameTile(int x, int y, int width, int height, ForgeFlame[] seq, String tempText, List<Component> tooltip) {
            this.bounds = new Bounds(x, y, width, height);
            this.seq = seq;
            this.tempText = tempText;
            this.tooltip = tooltip;
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, hov ? 0xFF342419 : 0xFF261B14, hov ? 0xFF21160F : 0xFF17100C);
            int rim = hov ? EmiForgeWidgets.BORDER_BRIGHT : 0xFFE67E22;
            g.fill(x, y, x + w, y + 2, rim);
            g.fill(x, y + h - 1, x + w, y + h, EmiForgeWidgets.BORDER_DARK);
            g.fill(x, y + 2, x + 1, y + h - 1, EmiForgeWidgets.BORDER_DARK);
            g.fill(x + w - 1, y + 2, x + w, y + h - 1, EmiForgeWidgets.BORDER_DARK);

            // Step number + short header
            String hdrStr = "1. " + Component.translatable("emi.mod_template.vis.t1_hdr").getString();
            float hsc = Math.min(0.76f, (w - 6f) / Math.max(1, font.width(hdrStr)));
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 4f, 0f);
            g.pose().scale(hsc, hsc, 1f);
            g.drawString(font, hdrStr, -font.width(hdrStr) / 2, 0, 0xFFFFD888, false);
            g.pose().popPose();

            // Flame icons row (1..5 exact icons with soft elemental glow!)
            int cy = y + 23;
            int step = seq.length <= 1 ? 0 : Math.min(18, (w - 16) / (seq.length - 1));
            int sx = x + w / 2 - (seq.length - 1) * step / 2;
            float itemScale = seq.length >= 5 ? 0.66f : seq.length == 4 ? 0.72f : seq.length == 3 ? 0.80f : 0.90f;
            for (int i = 0; i < seq.length; i++) {
                ForgeFlame fl = seq[i];
                int ix = sx + i * step;
                EmiForgeWidgets.drawGlowDisc(g, ix, cy, 7, fl.primaryRgb(), hov ? 0.85f : 0.55f);
                EmiForgeWidgets.drawMiniItem(g, new ItemStack(fl.iconItem()), ix, cy, itemScale);
            }

            // Crisp temperature window + flame count underneath
            float tsc = Math.min(0.76f, (w - 6f) / Math.max(1, font.width(tempText)));
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 34f, 0f);
            g.pose().scale(tsc, tsc, 1f);
            g.drawString(font, tempText, -font.width(tempText) / 2, 0, 0xFFFFEECC, false);
            g.pose().popPose();

            Component sub = seq.length == 1
                ? Component.translatable(seq[0].nameKey())
                : Component.translatable("emi.mod_template.vis.flames_n", seq.length);
            int sw = Math.max(1, font.width(sub));
            float ssc = Math.min(0.72f, (w - 6f) / sw);
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 42.5f, 0f);
            g.pose().scale(ssc, ssc, 1f);
            g.drawString(font, sub, -sw / 2, 0, seq[seq.length - 1].primaryRgb() | 0xFF000000, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return tooltip.stream().map(c -> ClientTooltipComponent.create(c.getVisualOrderText())).toList();
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY)) {
                EmiRecipe target = seq.length > 1 ? EmiForgeStages.flamesRecipe() : EmiForgeStages.stageRecipe(EmiForgeStages.Stage.HEAT);
                if (target != null) {
                    EmiForgeWidgets.clickSound();
                    EmiApi.displayRecipe(target);
                    return true;
                }
            }
            return false;
        }
    }

    /** Visual Station Tile (2=Anvil/Hammer, 3=Quench, 4=Grind/Oil) — pure icon + 2 ultra-short labels. */
    private static final class VisualStationTile extends Widget {
        private final Bounds bounds;
        private final int num;
        private final int accent;
        private final Component header;
        private final Component line1;
        private final Component line2;
        @Nullable private final ItemStack icon1;
        @Nullable private final ItemStack icon2;
        private final List<Component> tooltip;
        private final java.util.function.Supplier<EmiRecipe> target;

        VisualStationTile(int x, int y, int width, int height, int num, int accent,
                          Component header, Component line1, Component line2,
                          @Nullable ItemStack icon1, @Nullable ItemStack icon2,
                          List<Component> tooltip, java.util.function.Supplier<EmiRecipe> target) {
            this.bounds = new Bounds(x, y, width, height);
            this.num = num;
            this.accent = accent | 0xFF000000;
            this.header = header;
            this.line1 = line1;
            this.line2 = line2;
            this.icon1 = icon1;
            this.icon2 = icon2;
            this.tooltip = tooltip;
            this.target = target;
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, hov ? 0xFFFCF4E2 : 0xFFF0E4CA, hov ? 0xFFF0E2C0 : 0xFFE3D3B0);
            g.fill(x, y, x + w, y + 2, hov ? EmiForgeWidgets.BORDER_BRIGHT : accent);
            g.fill(x, y + h - 1, x + w, y + h, EmiForgeWidgets.BORDER_DARK);
            g.fill(x, y + 2, x + 1, y + h - 1, EmiForgeWidgets.BORDER_DARK);
            g.fill(x + w - 1, y + 2, x + w, y + h - 1, EmiForgeWidgets.BORDER_DARK);

            String topStr = num + ". " + header.getString();
            float hsc = Math.min(0.76f, (w - 6f) / Math.max(1, font.width(topStr)));
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 4f, 0f);
            g.pose().scale(hsc, hsc, 1f);
            g.drawString(font, topStr, -font.width(topStr) / 2, 0, EmiForgeWidgets.COL_MUTED, false);
            g.pose().popPose();

            // Dark recessed socket behind the icon(s)
            int cy = y + 22;
            if (icon1 != null && icon2 != null) {
                g.fill(x + w / 2 - 19, cy - 9, x + w / 2 + 19, cy + 9, 0xFF281D15);
                EmiForgeWidgets.drawMiniItem(g, icon1, x + w / 2 - 10, cy, 0.88f);
                g.drawCenteredString(font, "›", x + w / 2, cy - 4, 0xFFD0B888);
                EmiForgeWidgets.drawMiniItem(g, icon2, x + w / 2 + 10, cy, 0.88f);
            } else {
                g.fill(x + w / 2 - 10, cy - 9, x + w / 2 + 10, cy + 9, 0xFF281D15);
                if (icon1 != null) {
                    EmiForgeWidgets.drawMiniItem(g, icon1, x + w / 2, cy, 0.94f);
                }
            }

            int l1w = Math.max(1, font.width(line1));
            float s1 = Math.min(0.78f, (w - 6f) / l1w);
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 34f, 0f);
            g.pose().scale(s1, s1, 1f);
            g.drawString(font, line1, -l1w / 2, 0, EmiForgeWidgets.COL_TEXT, false);
            g.pose().popPose();

            int l2w = Math.max(1, font.width(line2));
            float s2 = Math.min(0.72f, (w - 6f) / l2w);
            g.pose().pushPose();
            g.pose().translate(x + w / 2f, y + 42.5f, 0f);
            g.pose().scale(s2, s2, 1f);
            g.drawString(font, line2, -l2w / 2, 0, EmiForgeWidgets.COL_ACCENT, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return tooltip.stream().map(c -> ClientTooltipComponent.create(c.getVisualOrderText())).toList();
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button == 0 && bounds.contains(mouseX, mouseY)) {
                EmiRecipe t = target.get();
                if (t != null) {
                    EmiForgeWidgets.clickSound();
                    EmiApi.displayRecipe(t);
                    return true;
                }
            }
            return false;
        }
    }

    /** Sleek 1-line quality pill at bottom-left of {@link ForgingPage} with rich hover explanation. */
    private static final class CompactQualityBadge extends Widget {
        private final Bounds bounds;

        CompactQualityBadge(int x, int y, int width, int height) {
            this.bounds = new Bounds(x, y, width, height);
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            boolean hov = bounds.contains(mouseX, mouseY);
            int x = bounds.x(), y = bounds.y(), w = bounds.width(), h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, hov ? 0xFF35281E : 0xFF281E17, 0xFF1A130F);
            g.fill(x, y, x + w, y + 1, hov ? 0xFFFFE070 : 0xFF8A6830);
            g.fill(x, y + h - 1, x + w, y + h, 0xFF100A06);
            g.fill(x, y, x + 2, y + h, 0xFFFFD04E);
            Component txt = Component.translatable("emi.mod_template.vis.quality_pill");
            float sc = Math.min(0.80f, (w - 8f) / Math.max(1, font.width(txt)));
            g.pose().pushPose();
            g.pose().translate(x + 5f, y + (h - 7f * sc) * 0.5f, 0f);
            g.pose().scale(sc, sc, 1f);
            g.drawString(font, txt, 0, 0, 0xFFFFEAA8, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            Font font = Minecraft.getInstance().font;
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (FormattedCharSequence line : font.split(
                Component.translatable("emi.mod_template.forging.quality_rule").withStyle(ChatFormatting.GOLD), 210)) {
                out.add(ClientTooltipComponent.create(line));
            }
            for (FormattedCharSequence line : font.split(
                Component.translatable("emi.mod_template.forging.variety_rule").withStyle(ChatFormatting.AQUA), 210)) {
                out.add(ClientTooltipComponent.create(line));
            }
            return out;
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
            return 244;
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

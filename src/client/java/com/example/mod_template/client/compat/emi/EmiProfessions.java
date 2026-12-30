package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.FarmerSupplies;
import com.example.mod_template.farmer.SeedSelection;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.jeweler.GemCatalog;
import com.example.mod_template.mining.MiningContent;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Illustrated EMI handbook covering every non-Blacksmith profession &amp; station in the mod:
 * Jeweler, Alchemist, Gatherer, Miner, and Farmer &amp; Cook — with clear keycaps, clickable stations/items,
 * Prev/Next navigation, and live context-jump via {@code [H]} from {@link EmiForgeJump}.
 */
public final class EmiProfessions {

    public enum Guide {
        JEWELER("jeweler", 0xC272F4),
        ALCHEMY("alchemy", 0x4EC8EC),
        GATHER("gather", 0x62C86A),
        MINING("mining", 0xF0A838),
        FARM("farm", 0x8ACE53),
        SELECTION("selection", 0x65DFAD),
        FARM_COOK("farm_cook", 0xE8B848);

        final String key;
        final int accentRgb;

        Guide(String key, int accentRgb) {
            this.key = key;
            this.accentRgb = accentRgb;
        }
    }

    public static final EmiRecipeCategory GUIDES_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("profession_guides"),
        EmiStack.of(GatherContent.SATCHEL)
    );

    private static final int CARD_W = 296;
    private static final int CARD_H = 138;
    private static final Map<Guide, GuideCard> CARDS = new EnumMap<>(Guide.class);

    private EmiProfessions() {
    }

    @Nullable
    public static EmiRecipe guideRecipe(Guide g) {
        return CARDS.get(g);
    }

    public static void register(EmiRegistry registry) {
        EmiJewelcraft.register(registry);
        EmiGrafting.register(registry);
        EmiFarmer.register(registry);
        CARDS.clear();
        registry.addCategory(GUIDES_CATEGORY);
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(SeedSelection.TABLE));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(ModBlocks.JEWELER_TABLE));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(AlchemyContent.MORTAR));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(AlchemyContent.ALEMBIC));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(AlchemyContent.CIRCLE));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(AlchemyContent.SHELF));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(GatherContent.DRYING_RACK_ITEM));
        registry.addWorkstation(GUIDES_CATEGORY, EmiStack.of(ModBlocks.CRUCIBLE_SMELTER));

        List<EmiStack> rawCores = new ArrayList<>();
        List<EmiStack> rawOres = new ArrayList<>();
        for (RpgOreTier t : RpgOreTier.values()) {
            rawCores.add(EmiStack.of(ModItems.coreFor(t)));
            rawOres.add(EmiStack.of(ModItems.rawFor(t)));
        }
        List<EmiStack> cutGems = new ArrayList<>();
        for (var c : GemCatalog.ALL) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getOptional(net.minecraft.resources.ResourceLocation.parse(c.gem())).orElse(null);
            if (item != null && item != Items.AIR && cutGems.stream().noneMatch(e -> e.getItemStack().is(item))) {
                cutGems.add(EmiStack.of(item));
            }
        }

        // 1. Jeweler
        add(registry, new GuideCard(
            Guide.JEWELER, null, Guide.ALCHEMY, "1/7",
            List.of(
                EmiIngredient.of(rawCores),
                EmiStack.of(Items.GOLD_INGOT),
                EmiStack.of(ModItems.JEWELER_MAGNIFIER_UPGRADE),
                EmiStack.of(ModItems.JEWELER_SCALE_UPGRADE),
                EmiStack.of(ModItems.JEWELER_VISE_UPGRADE)
            ),
            List.of(EmiStack.of(ModBlocks.JEWELER_TABLE)),
            List.of(
                cutGems.isEmpty() ? EmiStack.of(Items.AMETHYST_SHARD) : cutGems.get(0)
            ),
            List.of(
                new Step("rmb", EmiForgeWidgets.KEY_PURPLE, "jeweler", 0),
                new Step("shift_rmb", EmiForgeWidgets.KEY_GOLD, "jeweler", 1),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "jeweler", 2),
                new Step("rmb", EmiForgeWidgets.KEY_GREEN, "jeweler", 3)
            )
        ));

        // 2. Alchemist
        add(registry, new GuideCard(
            Guide.ALCHEMY, Guide.JEWELER, Guide.GATHER, "2/7",
            List.of(
                EmiStack.of(AlchemyContent.MORTAR),
                EmiStack.of(AlchemyContent.ALEMBIC),
                EmiStack.of(AlchemyContent.CIRCLE),
                EmiStack.of(AlchemyContent.PHILOSOPHERS_STONE),
                EmiStack.of(AlchemyContent.POISON_OIL),
                EmiStack.of(AlchemyContent.FIRE_OIL)
            ),
            List.of(EmiStack.of(AlchemyContent.MORTAR), EmiStack.of(AlchemyContent.ALEMBIC), EmiStack.of(AlchemyContent.CIRCLE)),
            List.of(EmiStack.of(AlchemyContent.PHILOSOPHERS_STONE)),
            List.of(
                new Step("rmb", EmiForgeWidgets.KEY_GREEN, "alchemy", 0),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "alchemy", 1),
                new Step("rmb", EmiForgeWidgets.KEY_PURPLE, "alchemy", 2),
                new Step("rmb", EmiForgeWidgets.KEY_GOLD, "alchemy", 3)
            )
        ));

        // 3. Gatherer
        add(registry, new GuideCard(
            Guide.GATHER, Guide.ALCHEMY, Guide.MINING, "3/7",
            List.of(
                EmiStack.of(Items.SHEARS),
                EmiStack.of(Items.IRON_HOE),
                EmiStack.of(Items.IRON_AXE),
                EmiStack.of(Items.IRON_SWORD),
                EmiStack.of(GatherContent.DRYING_RACK_ITEM),
                EmiStack.of(GatherContent.SATCHEL)
            ),
            List.of(EmiStack.of(GatherContent.DRYING_RACK_ITEM), EmiStack.of(GatherContent.SATCHEL)),
            List.of(EmiStack.of(GatherContent.SATCHEL)),
            List.of(
                new Step("lmb_rmb", EmiForgeWidgets.KEY_GREEN, "gather", 0),
                new Step("lmb_rmb", EmiForgeWidgets.KEY_GOLD, "gather", 1),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "gather", 2),
                new Step("rmb", EmiForgeWidgets.KEY_PURPLE, "gather", 3)
            )
        ));

        // 4. Miner
        List<EmiStack> rpgIngots = new ArrayList<>();
        for (RpgOreTier t : RpgOreTier.values()) {
            rpgIngots.add(EmiStack.of(ModItems.ingotFor(t)));
        }
        add(registry, new GuideCard(
            Guide.MINING, Guide.GATHER, Guide.FARM, "4/7",
            List.of(
                EmiIngredient.of(rawOres),
                EmiStack.of(ModBlocks.CRUCIBLE_SMELTER),
                EmiStack.of(Items.IRON_PICKAXE),
                EmiStack.of(MiningContent.GOLD_PAN),
                EmiStack.of(Items.GRAVEL)
            ),
            List.of(EmiStack.of(ModBlocks.CRUCIBLE_SMELTER), EmiStack.of(MiningContent.GOLD_PAN)),
            rpgIngots,
            List.of(
                new Step("lmb", EmiForgeWidgets.KEY_GOLD, "mining", 0),
                new Step("rmb", EmiForgeWidgets.KEY_PURPLE, "mining", 1),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "mining", 2),
                new Step("rmb", EmiForgeWidgets.KEY_GREEN, "mining", 3)
            )
        ));

        // 5-7. Field work, seed selection and cooking.
        add(registry, new GuideCard(
            Guide.FARM, Guide.MINING, Guide.SELECTION, "5/7",
            List.of(EmiStack.of(com.example.mod_template.farmer.FarmerContent.HUMUS), EmiStack.of(Items.WHEAT_SEEDS),
                EmiStack.of(FarmerSupplies.MINERAL), EmiStack.of(FarmerSupplies.ALCHEMICAL),
                EmiStack.of(FarmerSupplies.SICKLE), EmiStack.of(FarmerSupplies.SATCHEL)),
            List.of(EmiStack.of(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND)),
            List.of(EmiStack.of(Items.WHEAT)),
            List.of(new Step("rmb", EmiForgeWidgets.KEY_GREEN, "farm", 0),
                new Step("shift_rmb", EmiForgeWidgets.KEY_GOLD, "farm", 1),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "farm", 2),
                new Step("rmb", EmiForgeWidgets.KEY_GREEN, "farm", 3))
        ));
        add(registry, new GuideCard(
            Guide.SELECTION, Guide.FARM, Guide.FARM_COOK, "6/7",
            List.of(EmiStack.of(SeedSelection.TABLE), EmiStack.of(Items.WHEAT_SEEDS, 3)),
            List.of(EmiStack.of(SeedSelection.TABLE)), List.of(EmiStack.of(Items.WHEAT_SEEDS)),
            List.of(new Step("rmb", EmiForgeWidgets.KEY_GREEN, "selection", 0),
                new Step("rmb", EmiForgeWidgets.KEY_GOLD, "selection", 1),
                new Step("rmb", EmiForgeWidgets.KEY_CYAN, "selection", 2),
                new Step("done", EmiForgeWidgets.KEY_PURPLE, "selection", 3))
        ));
        add(registry, new GuideCard(
            Guide.FARM_COOK, Guide.SELECTION, null, "7/7",
            List.of(
                EmiStack.of(com.example.mod_template.farmer.FarmerContent.HUMUS),
                EmiStack.of(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND),
                EmiStack.of(Items.DIAMOND_HOE),
                EmiStack.of(Items.GOLDEN_APPLE)
            ),
            List.of(EmiStack.of(com.example.mod_template.farmer.FarmerContent.TENDED_FARMLAND)),
            List.of(EmiStack.of(com.example.mod_template.farmer.FarmerContent.HUMUS)),
            List.of(
                new Step("rmb", EmiForgeWidgets.KEY_GREEN, "farm_cook", 0),
                new Step("rmb", EmiForgeWidgets.KEY_GOLD, "farm_cook", 1),
                new Step("done", EmiForgeWidgets.KEY_CYAN, "farm_cook", 2),
                new Step("lmb", EmiForgeWidgets.KEY_PURPLE, "farm_cook", 3)
            )
        ));
    }

    private static void add(EmiRegistry registry, GuideCard card) {
        CARDS.put(card.guide, card);
        registry.addRecipe(card);
    }

    private record Step(String keyId, int keyCol, String guideKey, int idx) { }

    private static final class GuideCard implements EmiRecipe {
        final Guide guide;
        final @Nullable Guide prev;
        final @Nullable Guide next;
        final String badge;
        final List<EmiIngredient> inputs;
        final List<EmiIngredient> catalysts;
        final List<EmiStack> outputs;
        final List<Step> steps;

        GuideCard(Guide guide, @Nullable Guide prev, @Nullable Guide next, String badge,
                  List<EmiIngredient> inputs, List<EmiIngredient> catalysts, List<EmiStack> outputs, List<Step> steps) {
            this.guide = guide;
            this.prev = prev;
            this.next = next;
            this.badge = badge;
            this.inputs = inputs;
            this.catalysts = catalysts;
            this.outputs = outputs;
            this.steps = steps;
        }

        @Override public EmiRecipeCategory getCategory() { return GUIDES_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/profession_guide/" + guide.key); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return catalysts; }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }

        @Override
        public int getDisplayHeight() {
            return CARD_H;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            int width = getDisplayWidth();
            int innerW = width - 8;
            int y = 17;
            List<StepRow> rows = new ArrayList<>(steps.size());
            for (int i = 0; i < steps.size(); i++) {
                StepRow row = new StepRow(4, y, innerW, i + 1, steps.get(i));
                rows.add(row);
                y += StepRow.ROW_H + 1;
            }
            TipStrip tip = new TipStrip(4, y + 2, innerW, guide);
            int barY = 117;
            int navY = barY + 2;

            EmiForgeWidgets.addCardBackdrop(w, width, CARD_H);
            EmiForgeWidgets.addBanner(w, width,
                Component.translatable("emi.mod_template.prof." + guide.key + ".title"),
                Component.literal(badge), 0xFF000000 | guide.accentRgb);

            for (StepRow r : rows) {
                w.add(r);
            }
            w.add(tip);

            int leftEdge = 4;
            if (prev != null) {
                Guide p = prev;
                var btn = new EmiForgeWidgets.NavButtonWidget(4, navY, 48, 14,
                    Component.literal("← ").append(Component.translatable("emi.mod_template.prof." + p.key + ".nav.short")),
                    () -> guideRecipe(p), null);
                w.add(btn);
                leftEdge = 4 + btn.width();
            }
            int rightEdge = width - 4;
            if (next != null) {
                Guide n = next;
                var btn = EmiForgeWidgets.NavButtonWidget.rightAligned(width - 4, navY, 48, 14,
                    Component.translatable("emi.mod_template.prof." + n.key + ".nav.short").append(" →"),
                    () -> guideRecipe(n), null);
                w.add(btn);
                rightEdge = width - 4 - btn.width();
            }

            if (guide == Guide.FARM_COOK) {
                w.add(new EmiForgeWidgets.NavButtonWidget(leftEdge + 4, navY, rightEdge - leftEdge - 8, 14,
                    Component.translatable("emi.mod_template.howto.dish.open"), () -> EmiHowTo.byPath(EmiHowTo.DISH), null));
                return;
            }
            if (guide == Guide.FARM || guide == Guide.SELECTION) {
                w.add(new EmiForgeWidgets.NavButtonWidget(leftEdge + 4, navY, rightEdge - leftEdge - 8, 14,
                    Component.translatable("emi.mod_template.farmbook.open"),
                    () -> EmiFarmer.start(guide == Guide.SELECTION), null));
                return;
            }

            // Center key items / station slots
            int maxSlots = Math.max(1, (rightEdge - leftEdge - 8) / 19);
            int shownSlots = Math.min(inputs.size(), maxSlots);
            int slotsW = shownSlots * 19;
            int sx = leftEdge + Math.max(4, (rightEdge - leftEdge - slotsW) / 2);
            for (int i = 0; i < shownSlots; i++) {
                w.addSlot(inputs.get(i), sx + i * 19, barY);
            }
        }
    }

    private static final class StepRow extends Widget {
        static final int ROW_H = 18;
        private final Bounds bounds;
        private final int num;
        private final Step step;
        private final Component keyText;
        private final Component rawText;
        private final Component action;
        private final int keyW;

        StepRow(int x, int y, int width, int num, Step step) {
            Font font = Minecraft.getInstance().font;
            this.num = num;
            this.step = step;
            this.keyText = Component.translatable("emi.mod_template.key." + step.keyId());
            String key = "emi.mod_template.prof." + step.guideKey() + ".s" + step.idx();
            this.rawText = Component.translatable(key);
            this.action = Component.translatable(key + ".short");
            this.keyW = EmiForgeWidgets.keycapWidth(font, keyText);
            this.bounds = new Bounds(x, y, width, ROW_H);
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            boolean hov = bounds.contains(mouseX, mouseY);
            EmiForgeWidgets.drawCalloutBox(g, x, y, w, h, step.keyCol(), false, hov);

            int ny = y + (h - 10) / 2;
            g.fill(x + 5, ny, x + 15, ny + 10, 0xFF3E2A1A);
            g.drawString(font, String.valueOf(num), x + 8, ny + 1, 0xFFFFEEAA, false);

            int kx = x + 18;
            EmiForgeWidgets.drawKeycap(g, font, kx, ny, keyText, step.keyCol());

            int tx = kx + keyW + 5;
            int availW = Math.max(70, w - (tx - x) - 5);
            int rw = Math.max(1, font.width(action));
            float sc = Math.min(1.0f, availW / (float) rw);
            if (sc >= 0.995f) {
                g.drawString(font, action, tx, y + (h - 7) / 2, EmiForgeWidgets.COL_TEXT, false);
            } else {
                g.pose().pushPose();
                g.pose().translate(tx, y + (h - 7f * sc) / 2f, 0f);
                g.pose().scale(sc, sc, 1f);
                g.drawString(font, action, 0, 0, EmiForgeWidgets.COL_TEXT, false);
                g.pose().popPose();
            }
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            Font font = Minecraft.getInstance().font;
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (FormattedCharSequence ln : font.split(rawText.copy().withStyle(ChatFormatting.WHITE), 220)) {
                out.add(ClientTooltipComponent.create(ln));
            }
            return out;
        }
    }

    private static final class TipStrip extends Widget {
        static final int HEIGHT = 18;
        private final Bounds bounds;
        private final int accentRgb;
        private final Component rawText;

        private final Component hint;

        TipStrip(int x, int y, int width, Guide guide) {
            this.accentRgb = guide.accentRgb;
            String key = "emi.mod_template.prof." + guide.key + ".tip";
            this.rawText = Component.translatable(key);
            this.hint = Component.translatable(key + ".short");
            this.bounds = new Bounds(x, y, width, HEIGHT);
        }

        @Override public Bounds getBounds() { return bounds; }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            int x = bounds.x();
            int y = bounds.y();
            int w = bounds.width();
            int h = bounds.height();
            g.fillGradient(x, y, x + w, y + h, 0xFF282019, 0xFF1A1410);
            g.fill(x, y, x + w, y + 1, 0xFF5A422A);
            g.fill(x, y + h - 1, x + w, y + h, 0xFF100A06);
            g.fill(x, y, x + 3, y + h, 0xFF000000 | accentRgb);
            int availW = Math.max(70, w - 12);
            int rw = Math.max(1, font.width(hint));
            float sc = Math.min(1f, availW / (float) rw);
            g.pose().pushPose();
            g.pose().translate(x + 7f, y + (h - 7f * sc) / 2f, 0f);
            g.pose().scale(sc, sc, 1f);
            g.drawString(font, hint, 0, 0, 0xFFF2E6D0, false);
            g.pose().popPose();
        }

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            Font font = Minecraft.getInstance().font;
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (FormattedCharSequence ln : font.split(rawText.copy().withStyle(ChatFormatting.GOLD), 220)) {
                out.add(ClientTooltipComponent.create(ln));
            }
            return out;
        }
    }
}

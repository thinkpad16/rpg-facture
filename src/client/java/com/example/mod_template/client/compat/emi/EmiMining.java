package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.MiningContent;
import com.example.mod_template.mining.crucible.CrucibleRecipes;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.registry.ModItems;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jetbrains.annotations.Nullable;

/**
 * Compact, visual EMI handbook for the Miner profession (strictly {@code <= 144px} card height):
 * <ul>
 *   <li><b>Crucible Smelting</b> ({@code mod_template:crucible_smelting}): 1–8× ore batch melting preserving {@code ★★★–★★★★} stars + bonus ingot;</li>
 *   <li><b>Ore Veins Atlas</b> ({@code mod_template:mining_veins}): 5 RPG ore tiers with Miner Lv, pickaxe tier, Y-depth, drops &amp; {@code ★★★★} Seal of Legend;</li>
 *   <li><b>Panning &amp; Faceting</b> ({@code mod_template:mining_tools}): Gold Pan river loot &amp; Grindstone gem polishing ({@code +1 ★}).</li>
 * </ul>
 */
public final class EmiMining {

    public static final EmiRecipeCategory CRUCIBLE_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("crucible_smelting"),
        EmiStack.of(ModBlocks.CRUCIBLE_SMELTER)
    );

    public static final EmiRecipeCategory VEINS_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("mining_veins"),
        EmiStack.of(Items.DIAMOND_PICKAXE)
    );

    public static final EmiRecipeCategory TOOLS_CATEGORY = new EmiRecipeCategory(
        ModTemplate.id("mining_tools"),
        EmiStack.of(MiningContent.GOLD_PAN)
    );

    private static final int CARD_W = 284;
    private static final int CRUCIBLE_H = 136;
    private static final int VEIN_H = 142;
    private static final int TOOLS_H = 144;

    private static final Map<Item, EmiRecipe> CRUCIBLE_BY_ITEM = new HashMap<>();
    private static final Map<RpgOreTier, EmiRecipe> VEIN_BY_TIER = new EnumMap<>(RpgOreTier.class);
    @Nullable
    private static EmiRecipe firstCrucible;
    @Nullable
    private static EmiRecipe panCard;
    @Nullable
    private static EmiRecipe polishCard;
    @Nullable
    private static EmiRecipe crystalAmbushCard;

    private EmiMining() {
    }

    @Nullable
    public static EmiRecipe crucibleRecipe(@Nullable Item item) {
        if (item != null) {
            EmiRecipe r = CRUCIBLE_BY_ITEM.get(item);
            if (r != null) {
                return r;
            }
        }
        return firstCrucible;
    }

    @Nullable
    public static EmiRecipe veinRecipe(RpgOreTier tier) {
        return VEIN_BY_TIER.get(tier);
    }

    @Nullable
    public static EmiRecipe panRecipe() {
        return panCard;
    }

    @Nullable
    public static EmiRecipe polishRecipe() {
        return polishCard;
    }

    @Nullable
    public static EmiRecipe crystalAmbushRecipe() {
        return crystalAmbushCard;
    }

    public static void register(EmiRegistry registry) {
        EmiDrying.register(registry);
        EmiGatherWhere.register(registry);
        EmiCircle.register(registry);
        CRUCIBLE_BY_ITEM.clear();
        VEIN_BY_TIER.clear();
        firstCrucible = null;
        panCard = null;
        polishCard = null;

        registry.addCategory(CRUCIBLE_CATEGORY);
        registry.addCategory(VEINS_CATEGORY);
        registry.addCategory(TOOLS_CATEGORY);

        registry.addWorkstation(CRUCIBLE_CATEGORY, EmiStack.of(ModBlocks.CRUCIBLE_SMELTER));
        registry.addWorkstation(VEINS_CATEGORY, EmiStack.of(Items.IRON_PICKAXE));
        registry.addWorkstation(VEINS_CATEGORY, EmiStack.of(Items.DIAMOND_PICKAXE));
        registry.addWorkstation(VEINS_CATEGORY, EmiStack.of(Items.NETHERITE_PICKAXE));
        registry.addWorkstation(TOOLS_CATEGORY, EmiStack.of(MiningContent.GOLD_PAN));
        registry.addWorkstation(TOOLS_CATEGORY, EmiStack.of(Items.GRINDSTONE));

        // 1. Crucible Smelting cards (5 RPG ores + 3 vanilla raw metals)
        EmiIngredient fuels = EmiIngredient.of(List.of(
            EmiStack.of(Items.COAL),
            EmiStack.of(Items.CHARCOAL),
            EmiStack.of(Items.BLAZE_ROD),
            EmiStack.of(Items.COAL_BLOCK),
            EmiStack.of(Items.LAVA_BUCKET)
        ));
        for (var holder : StationRecipes.of(StationRecipe.Kind.CRUCIBLE)) {
            StationRecipe entry = holder.value();
            CrucibleCard card = new CrucibleCard(holder.id(), entry, fuels);
            registry.addRecipe(card);
            for (var ore : entry.input().ingredient().getItems()) {
                CRUCIBLE_BY_ITEM.put(ore.getItem(), card);
            }
            CRUCIBLE_BY_ITEM.putIfAbsent(entry.result().getItem(), card);
            if (firstCrucible == null) {
                firstCrucible = card;
            }
        }

        // 2. Ore Veins Atlas cards (all 5 RPG ore tiers)
        for (RpgOreTier tier : RpgOreTier.values()) {
            VeinCard card = new VeinCard(tier);
            registry.addRecipe(card);
            VEIN_BY_TIER.put(tier, card);
        }

        // 3. Gold Pan, Gem Polishing & Wild Crystals / Crystal Spiders cards
        panCard = new PanCard();
        polishCard = new PolishCard();
        crystalAmbushCard = new CrystalAmbushCard();
        registry.addRecipe(panCard);
        registry.addRecipe(polishCard);
        registry.addRecipe(crystalAmbushCard);
    }

    // ------------------------------------------------------------------ Crucible Smelting Card (136px)

    private static final class CrucibleCard implements EmiRecipe {
        private final StationRecipe entry;
        private final EmiIngredient ore;
        private final EmiStack ingot;
        private final EmiIngredient fuels;
        private final List<EmiIngredient> inputs;
        private final List<EmiStack> outputs;
        private final ResourceLocation id;

        CrucibleCard(ResourceLocation recipe, StationRecipe entry, EmiIngredient fuels) {
            this.entry = entry;
            this.fuels = fuels;
            this.ore = EmiIngredient.of(entry.input().ingredient());
            this.ingot = EmiStack.of(entry.result());
            this.inputs = List.of(ore, fuels);
            this.outputs = List.of(ingot);
            this.id = recipe; // the recipe's own id: the editor finds it from the card
        }

        @Override public EmiRecipeCategory getCategory() { return CRUCIBLE_CATEGORY; }
        @Override public ResourceLocation getId() { return id; }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(ModBlocks.CRUCIBLE_SMELTER)); }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return CRUCIBLE_H; }

        /** The vein this ore comes from, null for the game's own ores. */
        private static RpgOreTier oreTier(StationRecipe entry) {
            for (RpgOreTier t : RpgOreTier.values()) {
                if (entry.takes(new net.minecraft.world.item.ItemStack(ModItems.rawFor(t)))) {
                    return t;
                }
            }
            return null;
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, CRUCIBLE_H);
            int sec = Math.max(1, Math.round(CrucibleRecipes.meltTicks(entry, 1) / 20f));
            EmiForgeWidgets.addBanner(w, CARD_W,
                Component.translatable("emi.mod_template.mining.crucible.title"),
                Component.translatable("emi.mod_template.mining.crucible.batch_badge", sec),
                0xFFFFD86A);

            // Recessed visual foundry flow panel (y = 18..64)
            int molten = entry.numbers().rgb(0xFF8A28);
            w.addDrawable(6, 18, CARD_W - 12, 46, (g, mx, my, d) -> {
                EmiForgeWidgets.drawDioramaFrame(g, 0, 0, CARD_W - 12, 46, molten);
                float phase = ((System.currentTimeMillis() % 1800L) / 1800f);
                EmiForgeWidgets.drawGlowDisc(g, 134, 24, 15, molten, 0.75f);
                EmiForgeWidgets.drawArrowAnim(g, 66, 23, 114, phase, 0xFFFFB844);
                EmiForgeWidgets.drawArrowAnim(g, 154, 23, 202, phase, 0xFF000000 | molten);
                Font font = Minecraft.getInstance().font;
                g.drawString(font, "+", 32, 19, 0xFFE8D8B8, true);
                g.drawCenteredString(font, Component.translatable("emi.mod_template.mining.crucible.flow_pour"),
                    178, 32, 0xFFFFE290);
            });

            // Input ore + fuel slots -> Crucible station -> Output ingot
            w.addSlot(ore, 16, 32);
            w.addSlot(fuels, 46, 32);
            w.addSlot(EmiStack.of(ModBlocks.CRUCIBLE_SMELTER), 131, 32).catalyst(true);
            w.addSlot(ingot, 214, 32).recipeContext(this);

            // Bonus ingot chip indicator
            w.addDrawable(238, 30, 34, 22, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, 34, 22, 0xCC1E150F);
                g.fill(0, 0, 34, 1, 0xFFE8B442);
                g.fill(0, 21, 34, 22, 0xFF5A4022);
                g.drawCenteredString(font, "+1", 17, 3, 0xFFFFD858);
                g.drawCenteredString(font, "10-30%", 17, 12, 0xFF8CE884);
            }).tooltipText(List.of(Component.translatable("emi.mod_template.mining.crucible.bonus_tip")
                .withStyle(ChatFormatting.GOLD)));

            // 4 crisp star-preservation badges (y = 68..86)
            w.addDrawable(6, 68, CARD_W - 12, 18, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                int[] cols = {0xFFAAAAAA, 0xFF66DD66, 0xFF55DDFF, 0xFFFFD044};
                String[] stars = {"★ → ★★", "★★", "★★★", "★★★★"};
                int cellW = 65;
                for (int i = 0; i < 4; i++) {
                    int cx = i * (cellW + 4);
                    g.fill(cx, 0, cx + cellW, 18, 0xFF281E17);
                    g.fill(cx, 0, cx + cellW, 1, cols[i]);
                    g.fill(cx, 17, cx + cellW, 18, 0xFF140E0A);
                    g.drawCenteredString(font, stars[i], cx + cellW / 2, 5, cols[i]);
                }
            }).tooltipText(List.of(
                Component.translatable("emi.mod_template.mining.crucible.stars_tip_1").withStyle(ChatFormatting.GOLD),
                Component.translatable("emi.mod_template.mining.crucible.stars_tip_2").withStyle(ChatFormatting.GRAY)
            ));

            // Compact mechanics note (y = 90..114)
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.mining.crucible.note"),
                8, 90, CARD_W - 16, EmiForgeWidgets.COL_TEXT, 9);

            // Bottom quick-jump bar (y = 117..131)
            EmiForgeWidgets.addSectionRule(w, 114, CARD_W);
            var level = Component.translatable("emi.mod_template.mining.crucible.level", Math.max(1, entry.numbers().level()));
            w.addDrawable(101, 117, 72, 14, (g, mx, my, d) ->
                g.drawCenteredString(Minecraft.getInstance().font, level, 36, 3, 0xFFFFDC86));
            RpgOreTier t = oreTier(entry);
            if (t != null) {
                w.add(new EmiForgeWidgets.NavButtonWidget(6, 117, 94, 14,
                    Component.translatable("emi.mod_template.mining.btn.vein"),
                    () -> veinRecipe(t), VEINS_CATEGORY));
            } else {
                w.add(new EmiForgeWidgets.NavButtonWidget(6, 117, 94, 14,
                    Component.translatable("emi.mod_template.mining.btn.veins_all"),
                    null, VEINS_CATEGORY));
            }
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 6, 117, 104, 14,
                Component.translatable("emi.mod_template.mining.btn.tools"),
                () -> panCard, TOOLS_CATEGORY));
        }
    }

    // ------------------------------------------------------------------ Ore Veins Atlas Card (142px)

    private static final class VeinCard implements EmiRecipe {
        private final RpgOreTier tier;
        private final Item pickaxe;
        private final List<EmiIngredient> inputs;
        private final List<EmiStack> outputs;

        VeinCard(RpgOreTier tier) {
            this.tier = tier;
            this.pickaxe = pickaxeFor(tier.requiredPickaxeLevel());
            this.inputs = List.of(
                EmiStack.of(ModItems.depositFor(tier)),
                EmiStack.of(ModBlocks.oreNodeFor(tier)),
                EmiStack.of(ModItems.crystalFor(tier)),
                EmiStack.of(pickaxe)
            );
            this.outputs = List.of(
                EmiStack.of(ModItems.rawFor(tier)),
                EmiStack.of(ModItems.coreFor(tier))
            );
        }

        private static Item pickaxeFor(int lvl) {
            return switch (lvl) {
                case 0 -> Items.WOODEN_PICKAXE;
                case 1 -> Items.STONE_PICKAXE;
                case 2 -> Items.IRON_PICKAXE;
                case 3 -> Items.DIAMOND_PICKAXE;
                default -> Items.NETHERITE_PICKAXE;
            };
        }

        private static String depthRange(RpgOreTier tier) {
            return switch (tier) {
                case SUNBRASS -> "Y 0..96";
                case GLACITE -> "Y 16..140";
                case VERDANTITE -> "Y -48..24";
                case ASTRALITE -> "Y -58..-10";
                case DRACONITE -> "Y -62..-28";
            };
        }

        @Override public EmiRecipeCategory getCategory() { return VEINS_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/mining_vein/" + tier.id()); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(pickaxe)); }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return VEIN_H; }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, VEIN_H);
            int reqLvl = Mining.level(tier, false);
            int rgb = tier.chatColor().getColor() != null ? tier.chatColor().getColor() : 0xFFD86A;
            Component badge = reqLvl <= 0
                ? Component.translatable("emi.mod_template.mining.vein.any_lvl")
                : Component.translatable("emi.mod_template.mining.vein.req_lvl", reqLvl);
            EmiForgeWidgets.addBanner(w, CARD_W,
                Component.translatable("block.mod_template." + tier.depositBlockId()),
                badge, 0xFF000000 | rgb);

            // Recessed ore vein diorama row (y = 18..64)
            String depth = depthRange(tier);
            w.addDrawable(6, 18, CARD_W - 12, 46, (g, mx, my, d) -> {
                EmiForgeWidgets.drawDioramaFrame(g, 0, 0, CARD_W - 12, 46, rgb);
                float phase = ((System.currentTimeMillis() % 1800L) / 1800f);
                EmiForgeWidgets.drawGlowDisc(g, 198, 23, 18, rgb, 0.55f);
                EmiForgeWidgets.drawArrowAnim(g, 118, 23, 162, phase, 0xFF000000 | rgb);
                Font font = Minecraft.getInstance().font;
                EmiForgeWidgets.drawKeycap(g, font, 120, 6, Component.literal(depth), 0xFF000000 | rgb);
            });

            // Left: Deposit + Boulder Node + Wild Crystal + Required Pickaxe
            w.addSlot(EmiStack.of(ModItems.depositFor(tier)), 14, 32);
            w.addSlot(EmiStack.of(ModBlocks.oreNodeFor(tier)), 36, 32);
            w.addSlot(EmiStack.of(ModItems.crystalFor(tier)), 58, 32);
            w.addSlot(EmiStack.of(pickaxe), 84, 32).catalyst(true);

            // Right: Raw Ore + Rare Core/Gem + Smelted Ingot preview
            w.addSlot(EmiStack.of(ModItems.rawFor(tier)), 176, 32).recipeContext(this);
            w.addSlot(EmiStack.of(ModItems.coreFor(tier)), 200, 32).recipeContext(this);
            w.addSlot(EmiStack.of(ModItems.ingotFor(tier)), 244, 32);

            // Seal of Legend highlight strip (y = 68..88)
            w.addDrawable(6, 68, CARD_W - 12, 20, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, CARD_W - 12, 20, 0xFF281A10);
                g.fill(0, 0, CARD_W - 12, 1, 0xFFFFD848);
                g.fill(0, 19, CARD_W - 12, 20, 0xFF5A4022);
                EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.mining.vein.seal"),
                    (CARD_W - 12) / 2, 6, CARD_W - 20, 0xFFFFDF58, true);
            });

            // Compact mining & quality note (y = 92..116)
            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.mining.vein.note"),
                8, 92, CARD_W - 16, EmiForgeWidgets.COL_TEXT, 9);

            // Bottom jump buttons (y = 122..136)
            EmiForgeWidgets.addSectionRule(w, 119, CARD_W);
            w.add(new EmiForgeWidgets.NavButtonWidget(6, 122, 110, 14,
                Component.translatable("emi.mod_template.mining.btn.smelt_this"),
                () -> crucibleRecipe(ModItems.rawFor(tier)), CRUCIBLE_CATEGORY));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 6, 122, 106, 14,
                Component.translatable("emi.mod_template.mining.btn.polish"),
                () -> polishCard, TOOLS_CATEGORY));
        }
    }

    // ------------------------------------------------------------------ Gold Pan Card (144px)

    private static final class PanCard implements EmiRecipe {
        private final List<StationRecipe> finds = StationRecipes.of(StationRecipe.Kind.PANNING).stream().map(h -> h.value())
            .sorted(java.util.Comparator.comparing((StationRecipe f) -> -f.numbers().chance())).toList();
        private final List<EmiIngredient> inputs = List.of(washed(), EmiStack.of(Items.WATER_BUCKET));
        private final List<EmiStack> outputs = finds.stream().map(f -> EmiStack.of(f.result())).toList();

        private EmiIngredient washed() {
            List<EmiStack> all = new ArrayList<>();
            for (StationRecipe f : finds) {
                for (var s : f.input().ingredient().getItems()) {
                    if (all.stream().noneMatch(e -> e.getKey() == s.getItem())) {
                        all.add(EmiStack.of(s));
                    }
                }
            }
            return EmiIngredient.of(all);
        }

        @Override public EmiRecipeCategory getCategory() { return TOOLS_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/mining_tools/gold_pan"); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(MiningContent.GOLD_PAN)); }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return TOOLS_H; }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, TOOLS_H);
            EmiForgeWidgets.addBanner(w, CARD_W,
                Component.translatable("emi.mod_template.mining.pan.title"),
                Component.translatable("emi.mod_template.mining.pan.badge"),
                0xFFFFD86A);

            // Visual flow diorama (y = 18..66)
            w.addDrawable(6, 18, CARD_W - 12, 48, (g, mx, my, d) -> {
                EmiForgeWidgets.drawDioramaFrame(g, 0, 0, CARD_W - 12, 48, 0x38A8E0);
                float phase = ((System.currentTimeMillis() % 1800L) / 1800f);
                EmiForgeWidgets.drawArrowAnim(g, 74, 24, 110, phase, 0xFF68D8FF);
                Font font = Minecraft.getInstance().font;
                EmiForgeWidgets.drawKeycap(g, font, 12, 5, Component.translatable("emi.mod_template.key.rmb"), EmiForgeWidgets.KEY_CYAN);
            });
            w.addSlot(EmiStack.of(MiningContent.GOLD_PAN), 14, 34).catalyst(true);
            w.addSlot(inputs.get(0), 36, 34);
            w.addSlot(EmiStack.of(Items.WATER_BUCKET), 58, 34);

            // the river's loot: two rows of eight, the most common first
            int rows = outputs.size() > 8 ? 2 : 1;
            for (int i = 0; i < Math.min(16, outputs.size()); i++) {
                StationRecipe.Numbers n = finds.get(i).numbers();
                w.addSlot(outputs.get(i), 124 + i % 8 * 18, rows == 1 ? 34 : 24 + i / 8 * 19).recipeContext(this)
                    .appendTooltip(Component.translatable("emi.mod_template.mining.pan.chance",
                        String.format(java.util.Locale.ROOT, "%.2f", n.chance() * 100), n.level()).withStyle(ChatFormatting.GRAY));
            }

            // Tier unlock milestones strip (y = 70..88)
            w.addDrawable(6, 70, CARD_W - 12, 18, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, CARD_W - 12, 18, 0xFF261E16);
                g.fill(0, 0, CARD_W - 12, 1, 0xFF4EC8EC);
                g.fill(0, 17, CARD_W - 12, 18, 0xFF140E0A);
                EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.mining.pan.tiers"),
                    (CARD_W - 12) / 2, 5, CARD_W - 20, 0xFFAEEBFF, true);
            });

            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.mining.pan.note"),
                8, 92, CARD_W - 16, EmiForgeWidgets.COL_TEXT, 9);

            EmiForgeWidgets.addSectionRule(w, 121, CARD_W);
            w.add(new EmiForgeWidgets.NavButtonWidget(6, 124, 110, 14,
                Component.translatable("emi.mod_template.mining.btn.polish"),
                () -> polishCard, TOOLS_CATEGORY));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 6, 124, 108, 14,
                Component.translatable("emi.mod_template.mining.btn.crucible"),
                () -> firstCrucible, CRUCIBLE_CATEGORY));
        }
    }

    // ------------------------------------------------------------------ Gem Polishing Card (144px)

    private static final class PolishCard implements EmiRecipe {
        private final List<EmiStack> cores;
        private final List<EmiIngredient> inputs;

        PolishCard() {
            List<EmiStack> list = new ArrayList<>();
            for (RpgOreTier t : RpgOreTier.values()) {
                list.add(EmiStack.of(ModItems.coreFor(t)));
            }
            this.cores = list;
            this.inputs = List.of(EmiIngredient.of(list));
        }

        @Override public EmiRecipeCategory getCategory() { return TOOLS_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/mining_tools/gem_polishing"); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(Items.GRINDSTONE)); }
        @Override public List<EmiStack> getOutputs() { return cores; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return TOOLS_H; }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, TOOLS_H);
            EmiForgeWidgets.addBanner(w, CARD_W,
                Component.translatable("emi.mod_template.mining.polish.title"),
                Component.translatable("emi.mod_template.mining.polish.badge"),
                0xFF68E8FF);

            w.addDrawable(6, 18, CARD_W - 12, 48, (g, mx, my, d) -> {
                EmiForgeWidgets.drawDioramaFrame(g, 0, 0, CARD_W - 12, 48, 0xA85CE8);
                float phase = ((System.currentTimeMillis() % 1800L) / 1800f);
                EmiForgeWidgets.drawGlowDisc(g, 134, 24, 16, 0x68E8FF, 0.70f);
                EmiForgeWidgets.drawArrowAnim(g, 62, 24, 114, phase, 0xFFC272F4);
                EmiForgeWidgets.drawArrowAnim(g, 154, 24, 206, phase, 0xFF68E8FF);
                Font font = Minecraft.getInstance().font;
                EmiForgeWidgets.drawKeycap(g, font, 16, 5, Component.translatable("emi.mod_template.key.rmb"), EmiForgeWidgets.KEY_PURPLE);
                g.drawCenteredString(font, "+1 ★", 180, 10, 0xFFFFD848);
            });

            w.addSlot(inputs.get(0), 28, 34);
            w.addSlot(EmiStack.of(Items.GRINDSTONE), 131, 34).catalyst(true);
            w.addSlot(inputs.get(0), 220, 34).recipeContext(this);

            w.addDrawable(6, 70, CARD_W - 12, 18, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, CARD_W - 12, 18, 0xFF22162A);
                g.fill(0, 0, CARD_W - 12, 1, 0xFFC272F4);
                g.fill(0, 17, CARD_W - 12, 18, 0xFF140E0A);
                EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.mining.polish.rule"),
                    (CARD_W - 12) / 2, 5, CARD_W - 20, 0xFFE8D0FF, true);
            });

            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.mining.polish.note"),
                8, 92, CARD_W - 16, EmiForgeWidgets.COL_TEXT, 9);

            EmiForgeWidgets.addSectionRule(w, 121, CARD_W);
            w.add(new EmiForgeWidgets.NavButtonWidget(6, 124, 110, 14,
                Component.translatable("emi.mod_template.mining.btn.pan"),
                () -> panCard, TOOLS_CATEGORY));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 6, 124, 108, 14,
                Component.translatable("emi.mod_template.mining.btn.crystals"),
                () -> crystalAmbushCard, TOOLS_CATEGORY));
        }
    }

    // ------------------------------------------------------------------ Wild Crystals & Crystal Spiders Card (144px)

    private static final class CrystalAmbushCard implements EmiRecipe {
        private final List<EmiStack> crystals;
        private final List<EmiStack> cores;
        private final List<EmiIngredient> inputs;

        CrystalAmbushCard() {
            List<EmiStack> cl = new ArrayList<>();
            List<EmiStack> gl = new ArrayList<>();
            for (RpgOreTier t : RpgOreTier.values()) {
                cl.add(EmiStack.of(ModItems.crystalFor(t)));
                gl.add(EmiStack.of(ModItems.coreFor(t)));
            }
            this.crystals = cl;
            this.cores = gl;
            this.inputs = List.of(
                EmiIngredient.of(cl),
                EmiStack.of(Items.DIAMOND_PICKAXE)
            );
        }

        @Override public EmiRecipeCategory getCategory() { return TOOLS_CATEGORY; }
        @Override public ResourceLocation getId() { return ModTemplate.id("/mining_tools/crystals_and_spiders"); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiIngredient> getCatalysts() { return List.of(EmiStack.of(Items.DIAMOND_PICKAXE)); }
        @Override public List<EmiStack> getOutputs() { return cores; }
        @Override public boolean supportsRecipeTree() { return false; }
        @Override public int getDisplayWidth() { return CARD_W; }
        @Override public int getDisplayHeight() { return TOOLS_H; }

        @Override
        public void addWidgets(WidgetHolder w) {
            EmiForgeWidgets.addCardBackdrop(w, CARD_W, TOOLS_H);
            EmiForgeWidgets.addBanner(w, CARD_W,
                Component.translatable("emi.mod_template.mining.crystals.title"),
                Component.translatable("emi.mod_template.mining.crystals.badge"),
                0xFFD492FF);

            w.addDrawable(6, 18, CARD_W - 12, 48, (g, mx, my, d) -> {
                EmiForgeWidgets.drawDioramaFrame(g, 0, 0, CARD_W - 12, 48, 0xA85CE8);
                float phase = ((System.currentTimeMillis() % 1800L) / 1800f);
                EmiForgeWidgets.drawGlowDisc(g, 224, 24, 16, 0xFFD048, 0.60f);
                EmiForgeWidgets.drawArrowAnim(g, 114, 24, 186, phase, 0xFFD492FF);
                Font font = Minecraft.getInstance().font;
                EmiForgeWidgets.drawKeycap(g, font, 126, 6, Component.literal("×1.45 ⛏"), EmiForgeWidgets.KEY_GOLD);
            });

            w.addSlot(EmiIngredient.of(crystals), 14, 34);
            // a picture, not a slot: the eggs are hidden from the item list, and Truly Enough Items drops a card whose slot has
            // nothing but hidden items
            List<ItemStack> mobs = List.of(new ItemStack(ModItems.CRYSTAL_SPIDER_SPAWN_EGG),
                new ItemStack(ModItems.CRYSTAL_ZOMBIE_SPAWN_EGG), new ItemStack(ModItems.CRYSTAL_SKELETON_SPAWN_EGG));
            w.addDrawable(38, 34, 18, 18, (g, mx, my, d) -> {
                EmiTexture.SLOT.render(g, 0, 0, d);
                g.renderItem(mobs.get((int) (System.currentTimeMillis() / 1000L % mobs.size())), 1, 1);
            }).tooltipText(mobs.stream()
                .map(egg -> ((SpawnEggItem) egg.getItem()).getType(egg).getDescription()).toList());
            w.addSlot(EmiStack.of(Items.DIAMOND_PICKAXE), 64, 34).catalyst(true);
            w.addSlot(EmiIngredient.of(cores), 210, 34).recipeContext(this);
            w.addSlot(EmiStack.of(ModItems.rawFor(RpgOreTier.ASTRALITE)), 234, 34);

            w.addDrawable(6, 70, CARD_W - 12, 18, (g, mx, my, d) -> {
                Font font = Minecraft.getInstance().font;
                g.fill(0, 0, CARD_W - 12, 18, 0xFF2B1318);
                g.fill(0, 0, CARD_W - 12, 1, 0xFFFF5A68);
                g.fill(0, 17, CARD_W - 12, 18, 0xFF140A0C);
                EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.mining.crystals.warn"),
                    (CARD_W - 12) / 2, 5, CARD_W - 20, 0xFFFFB2B8, true);
            });

            EmiForgeWidgets.addWrappedText(w,
                Component.translatable("emi.mod_template.mining.crystals.note"),
                8, 92, CARD_W - 16, EmiForgeWidgets.COL_TEXT, 9);

            EmiForgeWidgets.addSectionRule(w, 121, CARD_W);
            w.add(new EmiForgeWidgets.NavButtonWidget(6, 124, 108, 14,
                Component.translatable("emi.mod_template.mining.btn.polish"),
                () -> polishCard, TOOLS_CATEGORY));
            w.add(EmiForgeWidgets.NavButtonWidget.rightAligned(CARD_W - 6, 124, 108, 14,
                Component.translatable("emi.mod_template.mining.btn.veins_all"),
                null, VEINS_CATEGORY));
        }
    }
}

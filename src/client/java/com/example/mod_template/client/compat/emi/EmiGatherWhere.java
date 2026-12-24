package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.gather.GatherBalance;
import com.example.mod_template.gather.GatherContent;
import com.example.mod_template.gather.GatherKind;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import net.ledok.potions_ld.registry.ItemRegistry;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * EMI "Where to Find" category replacing the removed Herbarium book:
 * shows every Gatherer plant species across all 7 families (plus Vitality seeds) with
 * habitat/biomes, surface/water/light conditions, required tool, level, actions, and rare roll odds.
 * Compact height (126px <= 158px ceiling).
 */
final class EmiGatherWhere implements EmiRecipe {

    private static final EmiStack ICON = EmiStack.of(GatherContent.SATCHEL);
    static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(ModTemplate.id("gather_where"), ICON);
    private static final int WIDTH = 264;
    private static final int HEIGHT = 129;

    private final ResourceLocation id;
    private final GatherKind kind;
    private final int tier;
    private final EmiStack toolStack;
    private final EmiStack plantStack;
    private final List<EmiStack> outputs;

    static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(Items.SHEARS));
        registry.addWorkstation(CATEGORY, EmiStack.of(Items.IRON_HOE));
        registry.addWorkstation(CATEGORY, EmiStack.of(Items.IRON_AXE));
        registry.addWorkstation(CATEGORY, EmiStack.of(Items.IRON_SWORD));
        for (GatherKind kind : GatherKind.values()) {
            for (int tier = 0; tier < kind.tiers(); tier++) {
                Item drop = kind.drop(tier);
                if (drop != null) {
                    registry.addRecipe(new EmiGatherWhere(kind, tier, drop));
                }
            }
        }
    }

    private EmiGatherWhere(GatherKind kind, int tier, Item drop) {
        this.kind = kind;
        this.tier = tier;
        var key = BuiltInRegistries.ITEM.getKey(drop);
        this.id = ModTemplate.id("/gather_where/" + kind.id() + "/" + key.getPath());
        this.toolStack = EmiStack.of(switch (kind.tool()) {
            case SHEARS -> Items.SHEARS;
            case HOE -> Items.IRON_HOE;
            case AXE -> Items.IRON_AXE;
            case SWORD -> Items.IRON_SWORD;
        });
        List<Item> blocks = kind.blocks(tier);
        this.plantStack = EmiStack.of(blocks.isEmpty() ? drop : blocks.getFirst());
        List<EmiStack> outs = new ArrayList<>();
        outs.add(EmiStack.of(drop));
        if (kind == GatherKind.VITALITY && tier < RpgVitalityTier.values().length) {
            Item seed = ItemRegistry.seedFor(RpgVitalityTier.values()[tier]);
            if (seed != null) {
                outs.add(EmiStack.of(seed));
            }
        }
        this.outputs = List.copyOf(outs);
    }

    @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
    @Override public ResourceLocation getId() { return id; }
    @Override public List<EmiIngredient> getInputs() { return List.of(plantStack); }
    @Override public List<EmiIngredient> getCatalysts() { return List.of(toolStack); }
    @Override public List<EmiStack> getOutputs() { return outputs; }
    @Override public boolean supportsRecipeTree() { return false; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public int getDisplayHeight() { return HEIGHT; }

    @Override
    public void addWidgets(WidgetHolder w) {
        int reqLvl = kind.level(tier);
        int actions = GatherBalance.actionsForTier(tier);
        int minScore = GatherBalance.exceptionalMinScore(tier);
        int chancePct = (int) Math.round(GatherBalance.exceptionalPristineChance(tier) * 100.0);

        EmiForgeWidgets.addCardBackdrop(w, WIDTH, HEIGHT);
        EmiForgeWidgets.addBanner(
            w, WIDTH,
            outputs.getFirst().getItemStack().getHoverName(),
            Component.translatable(reqLvl <= 0
                ? "emi.mod_template.gather_where.lvl_any"
                : "emi.mod_template.gather_where.lvl", reqLvl),
            kind.nightPlant(tier) ? 0xFFA4D4FF : 0xFFA6E99C
        );

        // Top visual row: plant -> tool -> drop (+ 1% seed for Vitality)
        w.addDrawable(6, 18, WIDTH - 12, 34, (g, x, y, d) -> {
            EmiForgeWidgets.drawDioramaFrame(g, 0, 0, WIDTH - 12, 34, 0x89C893);
            float phase = (System.currentTimeMillis() % 1800L) / 1800f;
            EmiForgeWidgets.drawArrowAnim(g, 42, 16, 86, phase, 0xFF9FDD83);
            EmiForgeWidgets.drawArrowAnim(g, 118, 16, 162, phase, 0xFFEAC064);
        });
        w.addSlot(plantStack, 18, 26);
        w.addSlot(toolStack, 94, 26).catalyst(true);
        w.addSlot(outputs.getFirst(), 174, 26).recipeContext(this);
        if (outputs.size() > 1) {
            w.addSlot(outputs.get(1), 202, 26).recipeContext(this)
                .appendTooltip(Component.translatable("emi.mod_template.gather_where.seed_chance"));
        }

        // Habitat & rules lines
        Component habitat = Component.translatable("emi.mod_template.gather_where.habitat." + kind.id());
        Component surface = Component.translatable(kind.nightPlant(tier)
            ? "emi.mod_template.gather_where.night_bonus"
            : "emi.mod_template.gather_where.surface." + kind.id());
        Component stats = Component.translatable("emi.mod_template.gather_where.stats",
            actions, minScore, chancePct);

        w.add(new EmiChain(106, WIDTH, outputs.getFirst().getItemStack().getItem(), EmiChain.WHERE));
        w.addDrawable(6, 53, WIDTH - 12, 52, (g, x, y, d) -> {
            var font = Minecraft.getInstance().font;
            EmiForgeWidgets.drawFitCentered(g, font, habitat, (WIDTH - 12) / 2, 2, WIDTH - 20, 0xFF3A2A18, false);
            EmiForgeWidgets.drawFitCentered(g, font, surface, (WIDTH - 12) / 2, 15, WIDTH - 20, 0xFF1F5480, false);
            EmiForgeWidgets.drawFitCentered(g, font, stats, (WIDTH - 12) / 2, 28, WIDTH - 20, 0xFF7A4A08, false);
            if (kind == GatherKind.VITALITY) {
                EmiForgeWidgets.drawFitCentered(g, font, Component.translatable("emi.mod_template.gather_where.seed_line"), (WIDTH - 12) / 2, 41, WIDTH - 20, 0xFF2F6A22, false);
            }
        });
    }
}

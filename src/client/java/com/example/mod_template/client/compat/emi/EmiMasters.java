package com.example.mod_template.client.compat.emi;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.craft.Stars;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.royal.Mastery;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipe.Kind;
import com.example.mod_template.station.StationRecipes;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * Cards of the masters' stations, read from the recipes themselves: the royal table's works, the ranks of mastery, the
 * king's orders, the discoveries of the research stand (never the answer: it is each alchemist's own), and one that tells
 * what a falling star leaves.
 */
final class EmiMasters implements EmiRecipe {

    private static final int WIDTH = 176;
    private static final Map<Kind, EmiRecipeCategory> CATEGORIES = new EnumMap<>(Kind.class);
    private static final Kind[] KINDS = {Kind.MASTERWORK, Kind.MASTERY, Kind.ROYAL_ORDER, Kind.RESEARCH};
    private static EmiRecipeCategory starfall;

    private final EmiRecipeCategory category;
    private final ResourceLocation id;
    private final Component title;
    private final Component badge;
    private final int color;
    private final List<EmiIngredient> in;
    private final EmiStack station;
    private final List<EmiStack> out;
    private final List<Component> lines;

    private EmiMasters(EmiRecipeCategory category, ResourceLocation id, Component title, Component badge, int color,
                       List<EmiIngredient> in, EmiStack station, List<EmiStack> out, List<Component> lines) {
        this.category = category;
        this.id = id;
        this.title = title;
        this.badge = badge;
        this.color = color;
        this.in = in;
        this.station = station;
        this.out = out;
        this.lines = lines;
    }

    private static Item station(Kind kind) {
        return switch (kind) {
            case ROYAL_ORDER -> RoyalContent.ORDER_BOARD.asItem();
            case RESEARCH -> RoyalContent.RESEARCH_STAND.asItem();
            default -> RoyalContent.MASTERWORK_TABLE.asItem();
        };
    }

    static void register(EmiRegistry registry) {
        for (Kind kind : KINDS) {
            Item icon = kind == Kind.MASTERY ? RoyalContent.STAR_FRAGMENT : station(kind);
            EmiRecipeCategory category = new EmiRecipeCategory(ModTemplate.id(kind.id()), EmiStack.of(icon));
            CATEGORIES.put(kind, category);
            registry.addCategory(category);
            registry.addWorkstation(category, EmiStack.of(station(kind)));
            List<RecipeHolder<StationRecipe>> all = new ArrayList<>(StationRecipes.of(kind));
            all.sort(java.util.Comparator.<RecipeHolder<StationRecipe>, String>comparing(h -> h.value().numbers().profession())
                .thenComparingInt(h -> h.value().numbers().level()).thenComparing(h -> h.id().toString()));
            for (RecipeHolder<StationRecipe> h : all) {
                registry.addRecipe(of(kind, category, h.id(), h.value()));
            }
        }
        // the falling star is no recipe, but where star steel comes from must be found somewhere
        starfall = new EmiRecipeCategory(ModTemplate.id("starfall"), EmiStack.of(RoyalContent.METEOR_STAR_ORE));
        registry.addCategory(starfall);
        registry.addRecipe(new EmiMasters(starfall, ModTemplate.id("/starfall"), Component.translatable("emi.mod_template.starfall.title"),
            Component.empty(), 0xFF9AD8FF, List.of(EmiStack.of(RoyalContent.METEOR_STAR_ORE), EmiStack.of(Items.IRON_PICKAXE)), EmiStack.EMPTY,
            List.of(EmiStack.of(RoyalContent.STAR_FRAGMENT), EmiStack.of(RoyalContent.STAR_DUST), EmiStack.of(RoyalContent.METEOR_HEART)),
            List.of(Component.translatable("emi.mod_template.starfall.1"), Component.translatable("emi.mod_template.starfall.2"),
                Component.translatable("emi.mod_template.starfall.3"))));
    }

    private static EmiMasters of(Kind kind, EmiRecipeCategory category, ResourceLocation id, StationRecipe r) {
        StationRecipe.Numbers n = r.numbers();
        Profession p = kind == Kind.RESEARCH ? Profession.ALCHEMIST : Profession.byId(n.profession());
        Component who = p == null ? Component.translatable("screen.mod_template.masters.any") : Component.translatable(p.translationKey());
        List<EmiIngredient> in = new ArrayList<>();
        List<Component> lines = new ArrayList<>();
        Component badge = Component.translatable("emi.mod_template.masters.level", n.level());
        switch (kind) {
            case RESEARCH -> {
                List<EmiIngredient> powders = new ArrayList<>();
                r.parts().forEach(part -> powders.add(EmiIngredient.of(part.ingredient(), part.count())));
                for (int i = 0; i < 3; i++) {
                    in.add(EmiIngredient.of(powders));
                }
                in.add(EmiStack.of(Items.GLASS_BOTTLE));
                lines.add(Component.translatable("emi.mod_template.research.1"));
                lines.add(Component.translatable("emi.mod_template.research.2"));
            }
            case ROYAL_ORDER -> {
                lines.add(n.quality() > 0 ? Component.translatable("emi.mod_template.royal_order.stars", Stars.text(n.quality()))
                    : Component.translatable("emi.mod_template.royal_order.any"));
                lines.add(Component.translatable("emi.mod_template.royal_order.daily"));
            }
            case MASTERY -> {
                badge = Component.translatable("screen.mod_template.masters.rank", Mastery.roman(n.level()));
                lines.add(Component.translatable("emi.mod_template.mastery.price", Profession.MAX_LEVEL, String.valueOf(Mastery.price(r))));
                lines.add(Component.translatable("screen.mod_template.masters.rank_gives"));
            }
            default -> {
            }
        }
        if (kind != Kind.RESEARCH) {
            r.parts().forEach(part -> in.add(EmiIngredient.of(part.ingredient(), part.count())));
        }
        if (n.coins() > 0 && FabricLoader.getInstance().isModLoaded("economy_ld")) {
            lines.add(0, Component.translatable("emi.mod_template.masters.coins", n.coins()));
        }
        return new EmiMasters(category, id, who, badge, p == null ? 0xFFFFD86A : 0xFF000000 | p.color(), in,
            EmiStack.of(station(kind)), List.of(EmiStack.of(r.result())), lines);
    }

    /** The two sides' heights: two rows of slots once there are more than three things. */
    private int rows() {
        return in.size() > 3 ? 2 : 1;
    }

    private int textTop() {
        return 21 + rows() * 20;
    }

    @Override
    @Nullable
    public ResourceLocation getId() {
        return id;
    }

    @Override public EmiRecipeCategory getCategory() { return category; }
    @Override public List<EmiIngredient> getInputs() { return in; }
    @Override public List<EmiIngredient> getCatalysts() { return station.isEmpty() ? List.of() : List.of(station); }
    @Override public List<EmiStack> getOutputs() { return out; }
    @Override public int getDisplayWidth() { return WIDTH; }
    @Override public boolean supportsRecipeTree() { return category == CATEGORIES.get(Kind.MASTERWORK); }

    @Override
    public int getDisplayHeight() {
        int h = textTop() + 3;
        for (Component line : lines) {
            h += EmiForgeWidgets.wrappedHeight(line, WIDTH - 12, 10) + 1;
        }
        return lines.isEmpty() ? h : h + 2;
    }

    @Override
    public void addWidgets(WidgetHolder w) {
        EmiForgeWidgets.addCardBackdrop(w, WIDTH, getDisplayHeight());
        EmiForgeWidgets.addBanner(w, WIDTH, title, badge, color);
        int mid = 19 + (rows() - 1) * 10;
        int right = WIDTH - 6 - out.size() * 20;
        w.addDrawable(0, 0, WIDTH, textTop(), (g, mx, my, d) -> {
            float phase = (System.currentTimeMillis() % 1800L) / 1800f;
            int from = 8 + Math.min(3, in.size()) * 20;
            if (station.isEmpty()) {
                EmiForgeWidgets.drawArrowAnim(g, from, mid + 9, right - 4, phase, color);
            } else {
                EmiForgeWidgets.drawArrowAnim(g, from, mid + 9, 88, phase, color);
                EmiForgeWidgets.drawArrowAnim(g, 113, mid + 9, right - 4, phase, 0xFFEAC064);
            }
        });
        for (int i = 0; i < in.size(); i++) {
            w.addSlot(in.get(i), 6 + i % 3 * 20, 19 + i / 3 * 20);
        }
        if (!station.isEmpty()) {
            w.addSlot(station, 92, mid).catalyst(true);
        }
        for (int i = 0; i < out.size(); i++) {
            w.addSlot(out.get(i), right + i * 20, mid).recipeContext(this);
        }
        int y = textTop() + 2;
        for (Component line : lines) {
            y = EmiForgeWidgets.addWrappedText(w, line, 6, y, WIDTH - 12, EmiForgeWidgets.COL_TEXT, 10) + 1;
        }
    }
}

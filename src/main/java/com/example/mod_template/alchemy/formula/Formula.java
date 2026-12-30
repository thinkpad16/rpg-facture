package com.example.mod_template.alchemy.formula;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.ether.Ether;
import com.example.mod_template.alchemy.ether.EtherContent;
import com.example.mod_template.gather.GatherKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.recipe.PotionBrewingRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * An elixir's formula: an ether, a powder and one or two catalysts. Nobody writes these recipes down: whatever is laid
 * on the table by this rule brews, nine ethers by six powders by every catalyst and every pair of them, some twenty
 * thousand of them. The strength is shared out, never summed up: a single catalyst counts one part more than each of a
 * pair, and a part is about a percent, so the best elixir is no stronger than the pack's own drinks.
 */
public record Formula(Ether ether, GatherKind powder, Catalyst first, @Nullable Catalyst second) {

    /** The level that opens elixirs at all, and those of two catalysts. */
    public static final int LEVEL = 10;
    public static final int PAIR_LEVEL = 35;
    public static final int FLASKS = 3;
    public static final int POWDERS = 2;
    public static final int TIME = 500;
    /** How long an elixir of plain quality works where the server does not say otherwise ({@link ElixirRules}). */
    public static final int TICKS = 8 * 60 * 20;
    private static final String PATH = "formula/";

    /** The powders an elixir is made on. */
    public static final List<GatherKind> POWDER_KINDS = List.of(GatherKind.HERB, GatherKind.MOSS, GatherKind.LILY, GatherKind.REED,
        GatherKind.RESIN, GatherKind.BAMBOO);

    private static final Map<Formula, RecipeHolder<PotionBrewingRecipe>> RECIPES = new ConcurrentHashMap<>();

    /** Two catalysts have one order, whichever was laid first. */
    public Formula {
        if (second != null && second.ordinal() < first.ordinal()) {
            Catalyst swap = first;
            first = second;
            second = swap;
        }
    }

    /** What a powder adds to the elixir made on it. */
    public enum Twist {
        LONGER, HEALS, QUICK, CLEANS, SHIELDS, DASH;

        public static Twist of(GatherKind powder) {
            return switch (powder) {
                case HERB -> LONGER;
                case MOSS -> HEALS;
                case LILY -> QUICK;
                case REED -> CLEANS;
                case RESIN -> SHIELDS;
                default -> DASH;
            };
        }

        public Component line() {
            return Component.translatable("tooltip.mod_template.twist." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static boolean is(ResourceLocation id) {
        return id.getNamespace().equals(ModTemplate.MOD_ID) && id.getPath().startsWith(PATH);
    }

    public ResourceLocation id() {
        return ModTemplate.id(PATH + ether.id() + "/" + powder.id() + "/" + first.id() + (second == null ? "" : "/" + second.id()));
    }

    /** The formula behind an id; null when it is none, or a catalyst of it does nothing here. */
    @Nullable
    public static Formula of(ResourceLocation id) {
        if (!is(id)) {
            return null;
        }
        String[] part = id.getPath().substring(PATH.length()).split("/");
        if (part.length < 3 || part.length > 4) {
            return null;
        }
        Ether ether = Ether.byId(part[0]);
        GatherKind powder = null;
        for (GatherKind k : POWDER_KINDS) {
            powder = k.id().equals(part[1]) ? k : powder;
        }
        Catalyst a = Catalyst.byId(part[2]);
        Catalyst b = part.length == 4 ? Catalyst.byId(part[3]) : null;
        if (ether == null || powder == null || a == null || !a.here() || part.length == 4 && (b == null || !b.here() || b == a)) {
            return null;
        }
        return new Formula(ether, powder, a, b);
    }

    /** What lies on the table, read as a formula: an ether, a powder, one or two catalysts, and nothing else (an essence aside). */
    @Nullable
    public static Formula read(List<ItemStack> laid) {
        Ether ether = null;
        GatherKind powder = null;
        List<Catalyst> stuff = new ArrayList<>();
        for (ItemStack s : laid) {
            if (s.isEmpty() || com.example.mod_template.alchemy.Alchemy.essenceTier(s) >= 0) {
                continue;
            }
            Ether e = EtherContent.etherOf(s);
            GatherKind p = AlchemyContent.powderKind(s.getItem());
            Catalyst c = Catalyst.of(s);
            if (e != null && (ether == null || ether == e)) {
                ether = e;
            } else if (p != null && (powder == null || powder == p)) {
                powder = p;
            } else if (c != null && stuff.size() < 2) {
                if (!stuff.contains(c)) {
                    stuff.add(c);
                }
            } else {
                return null;
            }
        }
        return ether == null || powder == null || stuff.isEmpty() ? null
            : new Formula(ether, powder, stuff.get(0), stuff.size() > 1 ? stuff.get(1) : null);
    }

    public Twist twist() {
        return Twist.of(powder);
    }

    /** The alchemist's level it takes: the highest of what goes into it. */
    public int level() {
        int level = Math.max(LEVEL, Math.max(ether.level(), first.level()));
        return second == null ? level : Math.max(PAIR_LEVEL, Math.max(level, second.level()));
    }

    /** The name it goes under in the journal: the powder makes no other elixir of it. */
    public String note() {
        return ModTemplate.MOD_ID + ":" + PATH + ether.id() + "/" + first.id() + (second == null ? "" : "/" + second.id());
    }

    /** What an alchemist's journal calls this recipe of the table. */
    public static String note(ResourceLocation id) {
        Formula f = of(id);
        return f == null ? id.toString() : f.note();
    }

    /** How many parts of a catalyst a brew of this quality (0..3) holds, less one: the effect's level. */
    public int parts(int grade) {
        return grade + (second == null ? 1 : 0);
    }

    public RecipeHolder<PotionBrewingRecipe> recipe() {
        return RECIPES.computeIfAbsent(this, f -> {
            if (RECIPES.size() > 512) {
                RECIPES.clear(); // looked through in the book: they are made anew when wanted
            }
            return f.make();
        });
    }

    /** The bottles of the recipes are filled anew by the rules as they are now. */
    static void forget() {
        RECIPES.clear();
    }

    private RecipeHolder<PotionBrewingRecipe> make() {
        List<CountedIngredient> in = new ArrayList<>();
        in.add(new CountedIngredient(Ingredient.of(EtherContent.flask(ether)), FLASKS));
        in.add(new CountedIngredient(Ingredient.of(AlchemyContent.powder(powder)), POWDERS));
        in.add(new CountedIngredient(Ingredient.of(first.item()), 1));
        if (second != null) {
            in.add(new CountedIngredient(Ingredient.of(second.item()), 1));
        }
        ItemStack out = ElixirItem.make(this, 1, 1f);
        out.setCount(FLASKS);
        return new RecipeHolder<>(id(), new PotionBrewingRecipe(List.copyOf(in), out, TIME));
    }

    /** «Вогняний еліксир гостроти та крові». */
    public Component title() {
        Component e = Component.translatable("elixir.mod_template." + ether.id());
        return second == null ? Component.translatable("item.mod_template.elixir.one", e, first.of())
            : Component.translatable("item.mod_template.elixir.two", e, first.of(), second.of());
    }
}

package com.example.mod_template.station;

import com.example.mod_template.ModTemplate;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * What a station of the professions turns into what, as a real recipe of the game ({@code data/<ns>/recipe/...}), so a
 * pack or a recipe editor (DataRewriter) removes, replaces, adds and edits it like any other. Every kind has the same
 * shape: {@code ingredients} (each {@code {"ingredient": ..., "count": n}}), {@code result} ({@code {"id", "count"}}) and
 * the numbers its station reads ({@link Numbers}); the rest are left out. The station itself decides about quality and
 * the player's skill.
 */
public final class StationRecipe implements Recipe<RecipeInput> {

    public enum Kind {
        /** The miner's smelter: one ore, one ingot. Reads level, ticks, xp, color. */
        CRUCIBLE,
        /** The mortar: one plant, {@code amount} powders. Reads xp. */
        MORTAR,
        /** The drying rack: one plant; a result of the same item is that plant marked dried. Reads ticks, xp. */
        DRYING,
        /** The transmutation circle: a stack of one thing. Reads talent, quality, sample, xp. */
        TRANSMUTATION,
        /** The gold pan: a find in one scoop of the ingredient. Reads chance, level. */
        PANNING,
        /** The royal table: up to six things and coins. Reads profession, level, coins, xp. */
        MASTERWORK,
        /** The royal table: a rank of mastery after level 100. Reads profession, level (the rank, 1-5), coins, xp (its price). */
        MASTERY,
        /** The order board: what the king asks for and gives. Reads profession, level, quality (least stars, 0-4). */
        ROYAL_ORDER,
        /** The research stand: a discovery's drink; the three powders are the player's to find. Reads level, xp, amount (powder of each). */
        RESEARCH;

        private RecipeType<StationRecipe> type;
        private RecipeSerializer<StationRecipe> serializer;

        /** Whether its station takes several different things at once. */
        boolean manyParts() {
            return ordinal() >= MASTERWORK.ordinal();
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public RecipeType<StationRecipe> type() {
            return type;
        }
    }

    /** One thing a recipe takes. */
    public record Part(Ingredient ingredient, int count) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Part::ingredient),
            Codec.intRange(1, 999).optionalFieldOf("count", 1).forGetter(Part::count)
        ).apply(i, Part::new));
    }

    /**
     * The numbers of a recipe.
     *
     * @param level      the profession level it opens at
     * @param ticks      how long it takes
     * @param xp         experience for one of the ingredient (smelter, mortar) or for the whole work
     * @param amount     mortar: powders from one plant, may be a fraction
     * @param chance     gold pan: the chance in one scoop at a good wash
     * @param coins      royal table: coins of Economy_LD (nothing is asked where the pack has no coins)
     * @param color      RRGGBB of the melt or the powder in the game, empty for the station's own
     * @param talent     circle: the talent it needs, empty for the circle's own
     * @param quality    circle: the least quality of the ingredient, 0-3
     * @param sample     circle: made only while the result (or a thing like it) is held in the other hand
     * @param profession royal table: whose work it is
     */
    public record Numbers(int level, int ticks, float xp, float amount, float chance, int coins, String color, String talent,
                          int quality, boolean sample, String profession) {
        public static final Numbers NONE = new Numbers(0, 0, 0, 1, 1, 0, "", "", 0, false, "");
        static final MapCodec<Numbers> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.optionalFieldOf("level", 0).forGetter(Numbers::level),
            Codec.INT.optionalFieldOf("ticks", 0).forGetter(Numbers::ticks),
            Codec.FLOAT.optionalFieldOf("xp", 0f).forGetter(Numbers::xp),
            Codec.FLOAT.optionalFieldOf("amount", 1f).forGetter(Numbers::amount),
            Codec.FLOAT.optionalFieldOf("chance", 1f).forGetter(Numbers::chance),
            Codec.INT.optionalFieldOf("coins", 0).forGetter(Numbers::coins),
            Codec.STRING.optionalFieldOf("color", "").forGetter(Numbers::color),
            Codec.STRING.optionalFieldOf("talent", "").forGetter(Numbers::talent),
            Codec.INT.optionalFieldOf("quality", 0).forGetter(Numbers::quality),
            Codec.BOOL.optionalFieldOf("sample", false).forGetter(Numbers::sample),
            Codec.STRING.optionalFieldOf("profession", "").forGetter(Numbers::profession)
        ).apply(i, Numbers::new));

        /** The colour as a number, or {@code fallback} when none (or no colour) is written. */
        public int rgb(int fallback) {
            try {
                return color.isBlank() ? fallback : Integer.parseInt(color.replace("#", "").trim(), 16) & 0xFFFFFF;
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
    }

    private final Kind kind;
    private final List<Part> parts;
    private final ItemStack result;
    private final Numbers numbers;

    public StationRecipe(Kind kind, List<Part> parts, ItemStack result, Numbers numbers) {
        this.kind = kind;
        this.parts = List.copyOf(parts);
        this.result = result;
        this.numbers = numbers;
    }

    /** Registers the types and serializers. */
    public static void init() {
        for (Kind kind : Kind.values()) {
            ResourceLocation id = ModTemplate.id(kind.id());
            kind.type = Registry.register(BuiltInRegistries.RECIPE_TYPE, id, new RecipeType<StationRecipe>() {
                @Override
                public String toString() {
                    return id.toString();
                }
            });
            MapCodec<StationRecipe> codec = RecordCodecBuilder.mapCodec(i -> i.group(
                Part.CODEC.listOf(1, 6).fieldOf("ingredients").forGetter(StationRecipe::parts),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(StationRecipe::result),
                Numbers.CODEC.forGetter(StationRecipe::numbers)
            ).apply(i, (parts, result, numbers) -> new StationRecipe(kind, parts, result, numbers)));
            // a station that reads only one part, or takes things one by one, says so instead of quietly ignoring the rest
            codec = codec.validate(r -> !r.kind.manyParts() && r.parts.size() > 1
                ? DataResult.error(() -> id + " takes one ingredient, not " + r.parts.size())
                : !r.kind.manyParts() && r.kind != Kind.TRANSMUTATION && r.input().count() > 1
                ? DataResult.error(() -> id + " takes its ingredient one by one: change the result instead of the count")
                : DataResult.success(r));
            MapCodec<StationRecipe> checked = codec;
            StreamCodec<RegistryFriendlyByteBuf, StationRecipe> stream = ByteBufCodecs.fromCodecWithRegistries(checked.codec());
            kind.serializer = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id, new RecipeSerializer<StationRecipe>() {
                @Override
                public MapCodec<StationRecipe> codec() {
                    return checked;
                }

                @Override
                public StreamCodec<RegistryFriendlyByteBuf, StationRecipe> streamCodec() {
                    return stream;
                }
            });
        }
    }

    public Kind kind() {
        return kind;
    }

    public List<Part> parts() {
        return parts;
    }

    /** The first (for most stations the only) thing it takes. */
    public Part input() {
        return parts.get(0);
    }

    /** What it makes; do not change this stack. */
    public ItemStack result() {
        return result;
    }

    public Numbers numbers() {
        return numbers;
    }

    public boolean takes(ItemStack stack) {
        return !stack.isEmpty() && input().ingredient().test(stack);
    }

    // ---- the game's side: nothing makes it in a crafting grid

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> out = NonNullList.create();
        parts.forEach(p -> out.add(p.ingredient()));
        return out;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public ItemStack getToastSymbol() {
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return kind.serializer;
    }

    @Override
    public RecipeType<?> getType() {
        return kind.type;
    }
}

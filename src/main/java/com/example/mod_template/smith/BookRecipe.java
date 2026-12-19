package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * A blacksmith's or jeweler's recipe as a real recipe of the game: {@code data/<ns>/recipe/...} with
 * {@code "type": "mod_template:forging"} or {@code "mod_template:jewelcraft"}, and the same fields as the old
 * {@code forging/} and {@code jewelcraft/} files ({@link ForgingRecipe}). It keeps its JSON as it is, and the books
 * ({@link RecipeBooks}) read it from there. Being a recipe, a tool that rewrites recipes (DataRewriter) removes,
 * replaces, adds and edits it like any other. Nothing makes it in a crafting grid: it is only made at the anvil or
 * the jeweler's table.
 */
public final class BookRecipe implements Recipe<RecipeInput> {

    public static final RecipeType<BookRecipe> FORGING = type("forging");
    public static final RecipeType<BookRecipe> JEWELCRAFT = type("jewelcraft");
    public static final RecipeSerializer<BookRecipe> FORGING_SERIALIZER = serializer("forging", false);
    public static final RecipeSerializer<BookRecipe> JEWELCRAFT_SERIALIZER = serializer("jewelcraft", true);

    private static final StreamCodec<io.netty.buffer.ByteBuf, String> JSON_TEXT = ByteBufCodecs.stringUtf8(1 << 18);

    private final boolean jewel;
    private final JsonObject json;

    public BookRecipe(boolean jewel, JsonObject json) {
        this.jewel = jewel;
        this.json = json;
    }

    /** Loads the class: the types and serializers above are registered on the way. */
    public static void init() {
    }

    public boolean jewel() {
        return jewel;
    }

    /** The recipe as it is written, without its {@code "type"}. */
    public JsonObject json() {
        return json;
    }

    private static RecipeType<BookRecipe> type(String name) {
        ResourceLocation id = ModTemplate.id(name);
        return Registry.register(BuiltInRegistries.RECIPE_TYPE, id, new RecipeType<BookRecipe>() {
            @Override
            public String toString() {
                return id.toString();
            }
        });
    }

    private static RecipeSerializer<BookRecipe> serializer(String name, boolean jewel) {
        MapCodec<BookRecipe> codec = new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }

            @Override
            public <T> DataResult<BookRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
                JsonObject out = new JsonObject();
                input.entries().forEach(pair -> {
                    String key = ops.getStringValue(pair.getFirst()).result().orElse(null);
                    if (key != null && !key.equals("type") && !key.startsWith("fabric:") && !key.startsWith("neoforge:")) {
                        out.add(key, ops.convertTo(JsonOps.INSTANCE, pair.getSecond()));
                    }
                });
                if (!out.has("result") || !out.has("metal")) {
                    return DataResult.error(() -> "A " + name + " recipe needs a result and a metal");
                }
                return DataResult.success(new BookRecipe(jewel, out));
            }

            @Override
            public <T> RecordBuilder<T> encode(BookRecipe recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                for (var e : recipe.json.entrySet()) {
                    prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                }
                return prefix;
            }
        };
        StreamCodec<RegistryFriendlyByteBuf, BookRecipe> stream = StreamCodec.of(
            (buf, recipe) -> JSON_TEXT.encode(buf, recipe.json.toString()),
            buf -> new BookRecipe(jewel, JsonParser.parseString(JSON_TEXT.decode(buf)).getAsJsonObject()));
        return Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, ModTemplate.id(name), new RecipeSerializer<BookRecipe>() {
            @Override
            public MapCodec<BookRecipe> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, BookRecipe> streamCodec() {
                return stream;
            }
        });
    }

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

    /** What it makes (empty when the item's mod is not installed). */
    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        Item item = item(string(json.get("result")));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** The metal, the base piece and the parts, so "every recipe using X" finds it. */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> out = NonNullList.create();
        if (json.get("metal") instanceof JsonObject metal) {
            add(out, string(metal.get("item")));
        }
        if (json.has("base")) {
            add(out, string(json.get("base")));
        }
        if (json.get("parts") instanceof com.google.gson.JsonArray parts) {
            for (JsonElement e : parts) {
                if (e instanceof JsonObject p) {
                    add(out, p.has("tag") ? "#" + string(p.get("tag")) : string(p.get("item")));
                }
            }
        }
        return out;
    }

    private static void add(NonNullList<Ingredient> out, String key) {
        if (key.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(key.substring(1));
            if (tag != null) {
                out.add(Ingredient.of(TagKey.create(Registries.ITEM, tag)));
            }
            return;
        }
        Item item = item(key);
        if (item != null) {
            out.add(Ingredient.of(item));
        }
    }

    private static String string(JsonElement e) {
        if (e == null) {
            return "";
        }
        if (e instanceof JsonObject o) {
            // a result written the way the crafting recipes write it: {"id": "..."} or {"item": "..."}
            return o.has("id") ? string(o.get("id")) : string(o.get("item"));
        }
        return e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static Item item(String key) {
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? null : item;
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
        return getResultItem(null);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return jewel ? JEWELCRAFT_SERIALIZER : FORGING_SERIALIZER;
    }

    @Override
    public RecipeType<?> getType() {
        return jewel ? JEWELCRAFT : FORGING;
    }
}

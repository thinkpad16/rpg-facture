package com.example.mod_template.smith;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * One thing the blacksmith forges on the anvil ({@code data/<ns>/forging/*.json}): the hot metal it is beaten from,
 * the earlier piece it is forged up from (the previous tier), the cold parts laid with it (a haft, gems, an upgrade
 * template, a boss trophy), how many hammer strikes it takes and the blacksmith level that opens it.
 *
 * <pre>
 * { "result": "paladins:iron_claymore", "kind": "weapon", "tier": 2, "level": 5, "strikes": 6,
 *   "metal": {"item": "minecraft:iron_ingot", "count": 4},
 *   "base": "paladins:...",                          (optional)
 *   "parts": [{"item": "minecraft:stick", "count": 1}, {"item": "#c:leathers", "count": 2}] }
 * </pre>
 */
public record ForgingRecipe(ResourceLocation id, Item result, String kind, int tier, int level, int strikes, Item metal,
                            int metalCount, @Nullable Item base, List<Part> parts) {

    /** A cold part: an item or a tag, so many of it. */
    public record Part(Ingredient ingredient, int count, String key) {
        public boolean test(ItemStack stack) {
            return ingredient.test(stack);
        }

        /** An item to show for it (the tag's first item). */
        public ItemStack picture() {
            ItemStack[] items = ingredient.getItems();
            return items.length == 0 ? ItemStack.EMPTY : items[0].copyWithCount(count);
        }
    }

    /** Everything that has to lie on the anvil, base and metal included, as parts. */
    public List<Part> needs() {
        List<Part> all = new ArrayList<>();
        if (base != null) {
            all.add(new Part(Ingredient.of(base), 1, BuiltInRegistries.ITEM.getKey(base).toString()));
        }
        all.add(new Part(Ingredient.of(metal), metalCount, BuiltInRegistries.ITEM.getKey(metal).toString()));
        all.addAll(parts);
        return all;
    }

    /** Reads a recipe; null when an item of it is not in the game (its mod is not installed). */
    @Nullable
    public static ForgingRecipe parse(ResourceLocation id, JsonObject json) {
        Item result = item(json.get("result").getAsString());
        JsonObject metal = json.getAsJsonObject("metal");
        Item metalItem = item(metal.get("item").getAsString());
        Item base = json.has("base") ? item(json.get("base").getAsString()) : null;
        if (result == null || metalItem == null || (json.has("base") && base == null)) {
            return null;
        }
        List<Part> parts = new ArrayList<>();
        JsonArray array = json.has("parts") ? json.getAsJsonArray("parts") : new JsonArray();
        for (JsonElement e : array) {
            JsonObject p = e.getAsJsonObject();
            String key = p.get("item").getAsString();
            int count = p.has("count") ? p.get("count").getAsInt() : 1;
            Ingredient ing;
            if (key.startsWith("#")) {
                ing = Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(key.substring(1))));
            } else {
                Item it = item(key);
                if (it == null) {
                    return null;
                }
                ing = Ingredient.of(it);
            }
            parts.add(new Part(ing, count, key));
        }
        return new ForgingRecipe(id, result, json.has("kind") ? json.get("kind").getAsString() : "weapon",
            json.has("tier") ? json.get("tier").getAsInt() : 2, json.has("level") ? json.get("level").getAsInt() : 0,
            Math.max(1, json.has("strikes") ? json.get("strikes").getAsInt() : 5), metalItem,
            metal.has("count") ? metal.get("count").getAsInt() : 1, base, List.copyOf(parts));
    }

    @Nullable
    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.get(key) : null;
    }
}

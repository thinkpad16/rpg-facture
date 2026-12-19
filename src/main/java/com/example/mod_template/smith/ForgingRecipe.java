package com.example.mod_template.smith;

import com.example.mod_template.forge.ForgeFlame;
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
 * the other parts (a haft, gems, a boss trophy), how many hammer strikes it takes, the blacksmith level that opens it,
 * and optional datapack stage overrides ({@link StageSpec}).
 *
 * <pre>
 * { "result": "paladins:iron_claymore", "kind": "weapon", "tier": 2, "level": 5, "strikes": 8,
 *   "metal": {"item": "minecraft:iron_ingot", "count": 4},
 *   "parts": [{"item": "minecraft:stick", "count": 1}, {"item": "#c:leathers", "count": 2}],
 *   "stages": { "flames": ["coal", "soul"], "mid_quench": true, "quench": true,
 *               "tempering": 4, "heavy_hammer": true, "sharpen": true, "oil": true } }
 * </pre>
 */
public record ForgingRecipe(ResourceLocation id, Item result, String kind, int tier, int level, int strikes, Item metal,
                            int metalCount, @Nullable Item base, List<Part> parts, @Nullable Item alloy,
                            StageSpec stages) {

    public ForgingRecipe(ResourceLocation id, Item result, String kind, int tier, int level, int strikes, Item metal,
                         int metalCount, @Nullable Item base, List<Part> parts, @Nullable Item alloy) {
        this(id, result, kind, tier, level, strikes, metal, metalCount, base, parts, alloy, StageSpec.DEFAULT);
    }

    /**
     * Optional per-recipe stage overrides configurable in datapack JSON (either top-level or nested under {@code "stages"}).
     * Any {@code null} / {@code -1} field falls back cleanly to automatic tier/complexity/weapon rules.
     */
    public record StageSpec(int customStrikes, @Nullable List<ForgeFlame> flames, @Nullable Boolean midQuench,
                            @Nullable Boolean quench, int tempering, @Nullable Boolean heavyHammer,
                            @Nullable Boolean sharpen, @Nullable Boolean oil) {
        public static final StageSpec DEFAULT = new StageSpec(-1, null, null, null, -1, null, null, null);
    }

    /** Metal that is forged with the blank: ingots, nuggets, scrap, chain. */
    public static final TagKey<Item> METAL = tag("forge_metal");
    /** Smithing templates: the design, used up when the blank is made. */
    public static final TagKey<Item> PATTERNS = tag("forge_patterns");
    /** Fittings of the grip and the straps (wood, leather, string, bone, fur): an upgraded piece needs them anew. */
    public static final TagKey<Item> GRIPS = tag("forge_grips");

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("mod_template", path));
    }

    /**
     * A part: an item or a tag, so many of it. The miner's ore a piece wants with its metal is a part of its own,
     * matching strictly that tier's ingot ({@code minOre}).
     */
    public record Part(Ingredient ingredient, int count, String key, @Nullable Item minOre) {
        public Part(Ingredient ingredient, int count, String key) {
            this(ingredient, count, key, null);
        }

        public boolean test(ItemStack stack) {
            if (minOre != null) {
                return stack.is(minOre);
            }
            // a staff's focus: any cut gem (Jewelry's stones with a cut); a plain part never takes a cut gem by mistake
            boolean cut = com.example.mod_template.jeweler.GemLink.isCut(stack);
            if (key.equals("#mod_template:cut_gems")) {
                return cut;
            }
            return !cut && ingredient.test(stack);
        }

        private boolean allIn(TagKey<Item> tag) {
            ItemStack[] items = ingredient.getItems();
            if (items.length == 0) {
                return false;
            }
            for (ItemStack it : items) {
                if (!it.is(tag)) {
                    return false;
                }
            }
            return true;
        }

        /** Goes into the blank with the metal (metal, a template); else it is a fitting, put on after the quench. */
        public boolean forged() {
            return minOre != null || allIn(METAL) || allIn(PATTERNS);
        }

        /** A fitting of the grip or straps (wood, leather, fur...), not a stone or a trophy set in the piece. */
        public boolean grip() {
            return allIn(GRIPS);
        }

        /** An item to show for it (the tag's first item). */
        public ItemStack picture() {
            if (minOre != null) {
                return new ItemStack(minOre, count);
            }
            ItemStack[] items = ingredient.getItems();
            return items.length == 0 ? ItemStack.EMPTY : items[0].copyWithCount(count);
        }
    }

    /** The metal as it lies on the anvil. */
    public Part metalPart() {
        return new Part(Ingredient.of(metal), metalCount, BuiltInRegistries.ITEM.getKey(metal).toString());
    }

    /** The miner's ore smelted in the furnace that goes into the fire with the metal, or null when the piece wants none. */
    @Nullable
    public Part orePart() {
        if (alloy == null) {
            return null;
        }
        return new Part(Alloys.exact(alloy), Alloys.orePer(metalCount), "ore:" + BuiltInRegistries.ITEM.getKey(alloy), alloy);
    }

    /** Everything that has to lie on the anvil, base and metal included, as parts. */
    public List<Part> needs() {
        List<Part> all = new ArrayList<>();
        if (base != null) {
            all.add(new Part(Ingredient.of(base), 1, BuiltInRegistries.ITEM.getKey(base).toString()));
        }
        all.add(metalPart());
        if (orePart() != null) {
            all.add(orePart());
        }
        all.addAll(parts);
        return all;
    }

    /** Everything that has to lie on the anvil (metal, alloy, and all parts — standalone forging, no upgrade base). */
    public List<Part> forgedNeeds() {
        return needs();
    }

    /** Returns a standalone copy of this recipe forged from scratch ({@code base = null}) with updated metal, parts &amp; strikes. */
    public ForgingRecipe withStandalone(int newMetalCount, List<Part> newParts, int newStrikes) {
        return new ForgingRecipe(id, result, kind, tier, level, Math.max(1, newStrikes), metal,
            Math.max(1, newMetalCount), null, List.copyOf(newParts), alloy, stages);
    }

    /** This recipe's own fittings (an upgrade also needs its earlier grip anew: {@link ForgingRecipes.Book#fittings}). */
    public List<Part> ownFittings() {
        List<Part> out = new ArrayList<>();
        for (Part p : parts) {
            if (!p.forged()) {
                out.add(p);
            }
        }
        return out;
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
        String kind = json.has("kind") ? json.get("kind").getAsString() : "weapon";
        int level = json.has("level") ? json.get("level").getAsInt() : 0;
        // the alloy its level wants (or as the recipe says: an ore's id, or "none")
        Item alloy;
        if (json.has("alloy")) {
            String a = json.get("alloy").getAsString();
            alloy = a.equals("none") ? null : item(a);
        } else {
            alloy = Alloys.required(kind, level, metalItem);
        }
        StageSpec stages = parseStages(json);
        int strikes = stages.customStrikes() > 0 ? stages.customStrikes()
            : Math.max(1, json.has("strikes") ? json.get("strikes").getAsInt() : 5);
        return new ForgingRecipe(id, result, kind,
            json.has("tier") ? json.get("tier").getAsInt() : 2, level,
            strikes, metalItem,
            metal.has("count") ? metal.get("count").getAsInt() : 1, base, List.copyOf(parts), alloy, stages);
    }

    private static StageSpec parseStages(JsonObject json) {
        JsonObject nested = json.has("stages") && json.get("stages").isJsonObject() ? json.getAsJsonObject("stages") : null;
        int customStrikes = -1;
        JsonElement strikesEl = opt(json, nested, "strikes");
        if (strikesEl != null && strikesEl.isJsonPrimitive() && strikesEl.getAsJsonPrimitive().isNumber()) {
            customStrikes = Math.max(1, Math.min(24, strikesEl.getAsInt()));
        }
        List<ForgeFlame> flames = null;
        JsonElement flamesEl = opt(json, nested, "flames");
        if (flamesEl != null && flamesEl.isJsonArray()) {
            List<ForgeFlame> parsed = new ArrayList<>();
            for (JsonElement fe : flamesEl.getAsJsonArray()) {
                if (fe.isJsonPrimitive()) {
                    ForgeFlame f = ForgeFlame.tryParse(fe.getAsString());
                    if (f != null && parsed.size() < 6) {
                        parsed.add(f);
                    }
                }
            }
            if (!parsed.isEmpty()) {
                flames = List.copyOf(parsed);
            }
        }
        Boolean midQuench = optBool(json, nested, "mid_quench");
        Boolean quench = optBool(json, nested, "quench");
        int tempering = -1;
        JsonElement temperEl = opt(json, nested, "tempering");
        if (temperEl != null && temperEl.isJsonPrimitive() && temperEl.getAsJsonPrimitive().isNumber()) {
            tempering = Math.max(0, Math.min(10, temperEl.getAsInt()));
        }
        Boolean heavyHammer = optBool(json, nested, "heavy_hammer");
        if (heavyHammer == null) {
            JsonElement hammerEl = opt(json, nested, "hammer");
            if (hammerEl != null && hammerEl.isJsonPrimitive()) {
                String h = hammerEl.getAsString().trim().toLowerCase(java.util.Locale.ROOT);
                if ("heavy".equals(h)) {
                    heavyHammer = Boolean.TRUE;
                } else if ("light".equals(h)) {
                    heavyHammer = Boolean.FALSE;
                }
            }
        }
        Boolean sharpen = optBool(json, nested, "sharpen");
        Boolean oil = optBool(json, nested, "oil");
        if (customStrikes < 0 && flames == null && midQuench == null && quench == null
            && tempering < 0 && heavyHammer == null && sharpen == null && oil == null) {
            return StageSpec.DEFAULT;
        }
        return new StageSpec(customStrikes, flames, midQuench, quench, tempering, heavyHammer, sharpen, oil);
    }

    @Nullable
    private static JsonElement opt(JsonObject root, @Nullable JsonObject nested, String key) {
        if (nested != null && nested.has(key) && !nested.get(key).isJsonNull()) {
            return nested.get(key);
        }
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key) : null;
    }

    @Nullable
    private static Boolean optBool(JsonObject root, @Nullable JsonObject nested, String key) {
        JsonElement el = opt(root, nested, key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean() ? el.getAsBoolean() : null;
    }

    @Nullable
    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.get(key) : null;
    }
}

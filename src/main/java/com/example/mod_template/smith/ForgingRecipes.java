package com.example.mod_template.smith;

import com.example.mod_template.ModTemplate;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Every forging recipe of the game ({@code data/<ns>/forging/*.json}). The server reads them from the data packs; the
 * client gets the same JSON from the server ({@link SmithService}) for EMI, the tooltips and the anvil's hints.
 */
public final class ForgingRecipes {

    /** A side's set of recipes. */
    public static final class Book {
        private final String name;
        /** When true (Blacksmith), every recipe is forged standalone from scratch with no {@code base} upgrade chain or «Насадка». */
        private final boolean standalone;
        private volatile Map<Item, ForgingRecipe> byResult = Map.of();
        private volatile List<ForgingRecipe> all = List.of();
        private volatile List<String> json = List.of();
        /**
         * From the old folders ({@code data/<ns>/forging/}, {@code jewelcraft/}), which data packs may still use: a file
         * there with a built-in recipe's path ({@code forging/x.json}) still replaces it, as it always did.
         */
        private volatile Map<ResourceLocation, String> folder = Map.of();
        /** From the game's recipes ({@link BookRecipe}): the built-in ones and what data packs and DataRewriter add. */
        private volatile Map<ResourceLocation, String> recipes = Map.of();

        public Book(String name) {
            this.name = name;
            this.standalone = !"Jewelcraft".equals(name);
        }

        public Book() {
            this("Forging");
        }

        public List<ForgingRecipe> all() {
            return all;
        }

        /** The raw JSON, to send to clients. */
        public List<String> json() {
            return json;
        }

        @Nullable
        public ForgingRecipe forResult(Item item) {
            return byResult.get(item);
        }

        /** Whether some forging recipe takes this stack (as its metal, a part or the piece it upgrades). */
        public boolean usesAsMaterial(ItemStack stack) {
            if (stack.isEmpty()) {
                return false;
            }
            for (ForgingRecipe r : all()) {
                for (ForgingRecipe.Part p : r.needs()) {
                    if (p.test(stack)) {
                        return true;
                    }
                }
            }
            return false;
        }

        public boolean isForged(Item item) {
            return byResult.containsKey(item);
        }

        /** Result item → blacksmith level. */
        public Map<ResourceLocation, Integer> levels() {
            Map<ResourceLocation, Integer> out = new HashMap<>();
            for (ForgingRecipe r : all) {
                out.put(BuiltInRegistries.ITEM.getKey(r.result()), r.level());
            }
            return out;
        }

        /** The recipes of the old folder, read by its reload listener. */
        public void loadFolder(Map<ResourceLocation, String> sources) {
            folder = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(sources));
            load(merged());
        }

        /** The recipes of the game's recipe manager, after every load and every live change of recipes. */
        public void loadRecipes(Map<ResourceLocation, String> sources) {
            recipes = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(sources));
            load(merged());
        }

        private Map<ResourceLocation, String> merged() {
            Map<ResourceLocation, String> out = new LinkedHashMap<>(recipes);
            out.putAll(folder);
            return out;
        }

        public void load(Map<ResourceLocation, String> sources) {
            Map<Item, ForgingRecipe> map = new LinkedHashMap<>();
            List<String> raw = new ArrayList<>();
            int skipped = 0;
            int disabled = 0;
            for (Map.Entry<ResourceLocation, String> e : sources.entrySet()) {
                try {
                    JsonObject obj = JsonParser.parseString(e.getValue()).getAsJsonObject();
                    if (!normalize(obj)) {
                        disabled++;
                        continue;
                    }
                    obj.addProperty("_id", e.getKey().toString());
                    ForgingRecipe r = ForgingRecipe.parse(e.getKey(), obj);
                    if (r == null) {
                        skipped++;
                        continue;
                    }
                    if (com.example.mod_template.compat.RecipeRewrites.disabled(r.result())) {
                        disabled++;
                        continue;
                    }
                    map.put(r.result(), r);
                    raw.add(obj.toString());
                } catch (RuntimeException ex) {
                    ModTemplate.LOGGER.warn("Forging recipe {} is broken: {}", e.getKey(), ex.toString());
                }
            }
            if (standalone) {
                Map<Item, ForgingRecipe> flat = new LinkedHashMap<>();
                for (ForgingRecipe r : map.values()) {
                    ForgingRecipe cur = r;
                    for (int guard = 0; guard < 8 && cur.base() != null; guard++) {
                        ForgingRecipe parent = map.get(cur.base());
                        if (parent == null) {
                            break;
                        }
                        cur = parent;
                    }
                    int newMetal = r.metalCount();
                    List<ForgingRecipe.Part> merged = new ArrayList<>(r.parts());
                    if (r.base() != null) {
                        int rootMetal = cur != r ? cur.metalCount() : Math.max(2, r.metalCount() + 2);
                        boolean isNetherite = r.metal() == net.minecraft.world.item.Items.NETHERITE_INGOT;
                        newMetal = isNetherite
                            ? Math.max(2, Math.min(4, Math.max(r.metalCount(), rootMetal - 1)))
                            : Math.max(r.metalCount(), Math.min(6, rootMetal));
                        if (cur != r) {
                            for (ForgingRecipe.Part gp : cur.ownFittings()) {
                                if (gp.grip() && merged.size() < 4 && merged.stream().noneMatch(o -> o.key().equals(gp.key()))) {
                                    merged.add(gp);
                                }
                            }
                        }
                    }
                    ForgingRecipe temp = r.withStandalone(newMetal, merged, r.strikes());
                    int comp = ForgeWork.complexityOf(temp).level();
                    int strikes = r.stages().customStrikes() > 0 ? r.stages().customStrikes() : ForgeWork.strikesFor(temp.tier(), comp);
                    flat.put(r.result(), temp.withStandalone(newMetal, merged, strikes));
                }
                map = flat;
            }
            List<ForgingRecipe> list = new ArrayList<>(map.values());
            list.sort(Comparator.comparingInt(ForgingRecipe::tier).thenComparing(r -> r.result().getDescriptionId()));
            byResult = map;
            all = List.copyOf(list);
            json = List.copyOf(raw);
            if (disabled > 0) {
                ModTemplate.LOGGER.info("{}: {} recipes ({} for mods not installed, {} of disabled items)", name, list.size(),
                    skipped, disabled);
            } else {
                ModTemplate.LOGGER.info("{}: {} recipes ({} for mods not installed)", name, list.size(), skipped);
            }
        }

        /** Loads what the server sent. */
        public void loadJson(List<String> sources) {
            Map<ResourceLocation, String> map = new LinkedHashMap<>();
            for (String s : sources) {
                JsonObject obj = JsonParser.parseString(s).getAsJsonObject();
                map.put(ResourceLocation.parse(obj.get("_id").getAsString()), s);
            }
            load(map);
        }

        /**
         * All the fittings the piece needs after the quench: its own, and for a piece forged up from an earlier one
         * the grip and straps of that one anew (they would burn in the fire; its stones and trophies stay in the metal).
         */
        public List<ForgingRecipe.Part> fittings(ForgingRecipe recipe) {
            if (standalone) {
                return List.of();
            }
            List<ForgingRecipe.Part> out = new ArrayList<>(recipe.ownFittings());
            ForgingRecipe at = recipe;
            for (int guard = 0; guard < 8 && at.base() != null; guard++) {
                ForgingRecipe earlier = forResult(at.base());
                if (earlier == null) {
                    break;
                }
                for (ForgingRecipe.Part p : earlier.ownFittings()) {
                    if (p.grip() && out.stream().noneMatch(o -> o.key().equals(p.key()))) {
                        out.add(p);
                    }
                }
                at = earlier;
            }
            return out;
        }

        /** Everything a piece takes, the fire's and the fittings, for the recipe pages. */
        public List<ForgingRecipe.Part> everything(ForgingRecipe recipe) {
            List<ForgingRecipe.Part> out = new ArrayList<>(recipe.forgedNeeds());
            out.addAll(fittings(recipe));
            return out;
        }

        /**
         * Recipes whose blank can be made of these materials. Whenever the laid materials are an <b>exact match</b>
         * (zero unused item types AND zero leftover item counts) for a recipe, only exact matches are returned so
         * crafting a specific recipe from EMI can never silently pick a different item!
         */
        public List<ForgingRecipe> readyToForge(List<ItemStack> materials) {
            int laidTotal = 0;
            for (ItemStack m : materials) {
                laidTotal += m.getCount();
            }
            List<ForgingRecipe> exact = new ArrayList<>();
            List<ForgingRecipe> out = new ArrayList<>();
            for (ForgingRecipe r : all) {
                // Skip building ingredient lists for unrelated metals on every HUD frame.
                int metalLeft = r.metalCount();
                for (ItemStack stack : materials) {
                    if (stack.is(r.metal())) {
                        metalLeft -= stack.getCount();
                    }
                }
                if (metalLeft > 0) {
                    continue;
                }
                List<ForgingRecipe.Part> needs = r.forgedNeeds();
                if (missingFrom(needs, materials).isEmpty()) {
                    int needTotal = needs.stream().mapToInt(ForgingRecipe.Part::count).sum();
                    if (unused(everything(r), materials) == 0 && laidTotal == needTotal) {
                        exact.add(r);
                    }
                    out.add(r);
                }
            }
            if (!exact.isEmpty()) {
                return exact;
            }
            out.sort(Comparator.comparingInt((ForgingRecipe r) -> unused(everything(r), materials))
                .thenComparingInt(r -> -r.forgedNeeds().stream().mapToInt(ForgingRecipe.Part::count).sum()));
            return out;
        }

        /**
         * Recipes whose blank uses every kind of material lying here (a fitting laid beside the metal counts) but still
         * misses something of the blank, fewest missing first.
         */
        public List<ForgingRecipe> startedToForge(List<ItemStack> materials) {
            List<ForgingRecipe> out = new ArrayList<>();
            if (materials.isEmpty()) {
                return out;
            }
            for (ForgingRecipe r : all) {
                if (unused(everything(r), materials) == 0) {
                    out.add(r);
                }
            }
            out.sort(Comparator.comparingInt(r -> missingToForge(r, materials).stream().mapToInt(ForgingRecipe.Part::count).sum()));
            return out;
        }

        /** Recipes everything of which lies among these materials. */
        public List<ForgingRecipe> ready(List<ItemStack> materials) {
            List<ForgingRecipe> out = new ArrayList<>();
            for (ForgingRecipe r : all) {
                if (missing(r, materials).isEmpty()) {
                    out.add(r);
                }
            }
            return out;
        }

        /**
         * Recipes that use every kind of material lying here but still miss something, fewest missing first: what the
         * smith is likely making.
         */
        public List<ForgingRecipe> started(List<ItemStack> materials) {
            List<ForgingRecipe> out = new ArrayList<>();
            if (materials.isEmpty()) {
                return out;
            }
            outer:
            for (ForgingRecipe r : all) {
                for (ItemStack m : materials) {
                    if (r.needs().stream().noneMatch(p -> p.test(m))) {
                        continue outer;
                    }
                }
                out.add(r);
            }
            out.sort(Comparator.comparingInt(r -> missing(r, materials).stream().mapToInt(ForgingRecipe.Part::count).sum()));
            return out;
        }
    }

    public static final Book SERVER = new Book();
    public static final Book CLIENT = new Book();
    /** The jeweler's work at the table ({@code data/<ns>/jewelcraft/*.json}): wands, staves, instruments, rings, necklaces. */
    public static final Book JEWEL_SERVER = new Book("Jewelcraft");
    public static final Book JEWEL_CLIENT = new Book("Jewelcraft");

    private ForgingRecipes() {
    }

    /** What still has to be laid on the anvil for this recipe: parts with the missing count. */
    public static List<ForgingRecipe.Part> missing(ForgingRecipe recipe, List<ItemStack> materials) {
        return missingFrom(recipe.needs(), materials);
    }

    /** What is still missing for the blank: the base, metal and metal parts. */
    public static List<ForgingRecipe.Part> missingToForge(ForgingRecipe recipe, List<ItemStack> materials) {
        return missingFrom(recipe.forgedNeeds(), materials);
    }

    /** How many of the laid stacks no part of {@code parts} takes. */
    static int unused(List<ForgingRecipe.Part> parts, List<ItemStack> materials) {
        int n = 0;
        for (ItemStack m : materials) {
            if (parts.stream().noneMatch(p -> p.test(m))) {
                n++;
            }
        }
        return n;
    }

    public static List<ForgingRecipe.Part> missingFrom(List<ForgingRecipe.Part> needs, List<ItemStack> materials) {
        int[] left = new int[materials.size()];
        for (int i = 0; i < left.length; i++) {
            left[i] = materials.get(i).getCount();
        }
        List<ForgingRecipe.Part> miss = new ArrayList<>();
        for (ForgingRecipe.Part p : needs) {
            int need = p.count();
            for (int i = 0; i < left.length && need > 0; i++) {
                if (left[i] > 0 && p.test(materials.get(i))) {
                    int take = Math.min(need, left[i]);
                    left[i] -= take;
                    need -= take;
                }
            }
            if (need > 0) {
                miss.add(new ForgingRecipe.Part(p.ingredient(), need, p.key()));
            }
        }
        return miss;
    }

    /** Takes the recipe's materials out of the list (which must hold them); returns what was taken. */
    public static List<ItemStack> take(ForgingRecipe recipe, List<ItemStack> materials) {
        return takeFrom(recipe.needs(), materials);
    }

    /** Takes what the blank is made of off the anvil; the fittings laid beside it stay for after the quench. */
    public static List<ItemStack> takeToForge(ForgingRecipe recipe, List<ItemStack> materials) {
        return takeToForge(recipe, materials, -1L);
    }

    /**
     * Takes what the blank is made of off the anvil, selecting the hottest (and highest-star on tie) matching stacks
     * first so weld-heat validation and mixed-star ingot stacks are always consumed consistently.
     */
    public static List<ItemStack> takeToForge(ForgingRecipe recipe, List<ItemStack> materials, long now) {
        return takeFrom(recipe.forgedNeeds(), materials, now);
    }

    private static List<ItemStack> takeFrom(List<ForgingRecipe.Part> needs, List<ItemStack> materials) {
        return takeFrom(needs, materials, -1L);
    }

    private static List<ItemStack> takeFrom(List<ForgingRecipe.Part> needs, List<ItemStack> materials, long now) {
        List<ItemStack> taken = new ArrayList<>();
        for (ForgingRecipe.Part p : needs) {
            int need = p.count();
            while (need > 0) {
                int bestIdx = -1;
                boolean bestHotEnough = false;
                float bestTemp = -Float.MAX_VALUE;
                float bestStars = -Float.MAX_VALUE;
                for (int i = 0; i < materials.size(); i++) {
                    ItemStack m = materials.get(i);
                    if (m.isEmpty() || !p.test(m)) {
                        continue;
                    }
                    float temp = 0f;
                    boolean hotEnough = true;
                    if (now >= 0L && ForgeWork.requiresWeldHeat(m)) {
                        temp = ForgeWork.weldTempOf(m, now);
                        hotEnough = temp >= ForgeWork.minWeldTempC(com.example.mod_template.forge.ForgeMetalLogic.profileFor(m));
                    }
                    float stars = Alloys.starsOf(m);
                    boolean better = bestIdx < 0
                        || (hotEnough && !bestHotEnough)
                        || (hotEnough == bestHotEnough && now >= 0L && Math.abs(temp - bestTemp) > 15f && temp > bestTemp)
                        || (hotEnough == bestHotEnough && (now < 0L || Math.abs(temp - bestTemp) <= 15f) && stars > bestStars);
                    if (better) {
                        bestIdx = i;
                        bestHotEnough = hotEnough;
                        bestTemp = temp;
                        bestStars = stars;
                    }
                }
                if (bestIdx < 0) {
                    break;
                }
                ItemStack m = materials.get(bestIdx);
                int n = Math.min(need, m.getCount());
                taken.add(m.split(n));
                need -= n;
            }
        }
        materials.removeIf(ItemStack::isEmpty);
        return taken;
    }

    /**
     * Puts a recipe written another way into the book's own shape: a result or base as {@code {"id": ...}}, a metal as a
     * plain id, parts as plain ids, {@code {"tag": ...}} or {@code {"ingredient": {...}, "count": n}} (as recipe
     * editors write them). Items DataRewriter took out of the game are swapped for their replacement; false when one
     * has none, so the recipe is dropped as DataRewriter drops such recipes.
     */
    static boolean normalize(JsonObject obj) {
        obj.remove("type");
        for (String key : List.copyOf(obj.keySet())) {
            if (key.startsWith("fabric:") || key.startsWith("neoforge:")) {
                obj.remove(key);
            }
        }
        if (obj.get("result") instanceof JsonObject res) {
            obj.addProperty("result", idOf(res));
        }
        if (obj.get("base") instanceof JsonObject base) {
            obj.addProperty("base", idOf(base));
        }
        com.google.gson.JsonElement metalEl = obj.get("metal");
        if (metalEl != null && metalEl.isJsonPrimitive()) {
            JsonObject metal = new JsonObject();
            metal.addProperty("item", metalEl.getAsString());
            metal.addProperty("count", 1);
            obj.add("metal", metal);
        } else if (metalEl instanceof JsonObject metal && !metal.has("item")) {
            metal.addProperty("item", idOf(metal));
        }
        if (obj.get("parts") instanceof com.google.gson.JsonArray parts) {
            com.google.gson.JsonArray out = new com.google.gson.JsonArray();
            for (com.google.gson.JsonElement e : parts) {
                JsonObject p = new JsonObject();
                if (e.isJsonPrimitive()) {
                    p.addProperty("item", e.getAsString());
                    p.addProperty("count", 1);
                } else if (e instanceof JsonObject o) {
                    JsonObject ing = o.get("ingredient") instanceof JsonObject i ? i : o;
                    String key = ing.has("tag") ? "#" + ing.get("tag").getAsString() : idOf(ing);
                    if (key.isEmpty()) {
                        continue;
                    }
                    p.addProperty("item", key);
                    p.addProperty("count", o.has("count") ? o.get("count").getAsInt() : 1);
                } else {
                    continue;
                }
                out.add(p);
            }
            obj.add("parts", out);
        }
        // DataRewriter's disabled items
        if (!com.example.mod_template.compat.RecipeRewrites.active()) {
            return true;
        }
        if (obj.get("metal") instanceof JsonObject metal && !swap(metal, "item")) {
            return false;
        }
        if (obj.has("base") && !swap(obj, "base")) {
            return false;
        }
        if (obj.get("parts") instanceof com.google.gson.JsonArray parts) {
            for (com.google.gson.JsonElement e : parts) {
                if (e instanceof JsonObject p && !swap(p, "item")) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String idOf(JsonObject o) {
        com.google.gson.JsonElement id = o.has("id") ? o.get("id") : o.get("item");
        return id != null && id.isJsonPrimitive() ? id.getAsString() : "";
    }

    /** Swaps a disabled item for its replacement; false when it has none. */
    private static boolean swap(JsonObject o, String key) {
        String id = o.has(key) ? o.get(key).getAsString() : "";
        if (id.isEmpty() || id.startsWith("#")) {
            return true;
        }
        ResourceLocation loc = ResourceLocation.tryParse(id);
        if (loc == null || !BuiltInRegistries.ITEM.containsKey(loc)) {
            return true;
        }
        Item item = BuiltInRegistries.ITEM.get(loc);
        if (!com.example.mod_template.compat.RecipeRewrites.disabled(item)) {
            return true;
        }
        Item to = com.example.mod_template.compat.RecipeRewrites.replacement(item);
        if (to == null) {
            return false;
        }
        o.addProperty(key, BuiltInRegistries.ITEM.getKey(to).toString());
        return true;
    }

    /** The reload listener for {@code data/<ns>/forging/*.json}. */
    public static SimpleSynchronousResourceReloadListener listener() {
        return listener("forging", SERVER);
    }

    public static SimpleSynchronousResourceReloadListener listener(String folder, Book book) {
        return new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ModTemplate.id(folder);
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                Map<ResourceLocation, String> sources = new LinkedHashMap<>();
                for (Map.Entry<ResourceLocation, Resource> e : manager.listResources(folder,
                    id -> id.getPath().endsWith(".json")).entrySet()) {
                    try (Reader reader = e.getValue().openAsReader()) {
                        StringBuilder b = new StringBuilder();
                        char[] buf = new char[4096];
                        int n;
                        while ((n = reader.read(buf)) > 0) {
                            b.append(buf, 0, n);
                        }
                        sources.put(e.getKey(), b.toString());
                    } catch (Exception ex) {
                        ModTemplate.LOGGER.warn("Could not read forging recipe {}", e.getKey(), ex);
                    }
                }
                book.loadFolder(sources);
            }
        };
    }
}

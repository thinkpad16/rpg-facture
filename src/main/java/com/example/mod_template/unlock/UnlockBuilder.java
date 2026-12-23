package com.example.mod_template.unlock;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.cook.CookRules;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.FarmerRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;

/**
 * Works out the levels of {@link Unlocks} from what the server has loaded: its recipes, its crops and FloraFare's
 * buffs.
 *
 * <ul>
 *   <li><b>Dishes</b> — every food or drink some recipe makes (not a raw harvest, not unpacking a crate). They are
 *   sorted by how strong their buff is ({@link BuffStrength}) and spread evenly over the {@link Unlocks#STEPS}: the
 *   weakest are open to everyone, the strongest open at cook level 95. A dish without any buff is open to everyone.</li>
 *   <li><b>Crops</b> — every crop of the {@link CropCatalog}. Vanilla crops are open to everyone. A modded crop is
 *   worth what the dishes made of its harvest are worth (the middle of their buff strengths, following the harvest up
 *   to three recipes on: wheat → flour → dough → bread), with a bit of its rank (orchard and rare crops come later);
 *   crops are sorted by that and spread evenly over farmer levels 1…95.</li>
 * </ul>
 * Then the datapack's hand-set levels are laid on top ({@link UnlockOverrides}).
 */
final class UnlockBuilder {

    private static final Set<String> PACKED = Set.of("crate", "bag", "sack", "basket", "block", "bundle", "barrel");
    /** Namespaces whose consumables belong to Alchemist / RPG loot, never Cook. */
    private static final Set<String> NON_COOK_NAMESPACES = Set.of(
        "loot_n_explore", "potions_ld", "mod_template", "minecells", "soulsweapons");
    /** Path word tokens that mark alchemy potions, elixirs, vials, or cauldron flasks rather than Cook dishes. */
    private static final Set<String> POTION_WORDS = Set.of(
        "potion", "elixir", "flask", "tonic", "vial", "tincture", "draught");
    /** Raw vanilla animal drops / milk bucket that can appear as cutting-board byproducts, never Cook dishes. */
    private static final Set<Item> RAW_NON_DISHES = Set.of(
        Items.PORKCHOP, Items.BEEF, Items.CHICKEN, Items.MUTTON, Items.RABBIT,
        Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH, Items.MILK_BUCKET);

    private UnlockBuilder() {
    }

    static void rebuild(MinecraftServer server) {
        long t0 = System.currentTimeMillis();
        RegistryAccess access = server.registryAccess();

        // 1. what each recipe makes and from what (ignoring alchemy brewing & blacksmith/jeweler books)
        Map<Item, Set<Item>> madeFrom = new HashMap<>();
        Set<Item> dishes = new LinkedHashSet<>();
        Map<Item, List<Set<Item>>> singleInputRecipes = new HashMap<>();
        Set<Item> multiInputItems = new HashSet<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (isNonCookRecipeType(recipe)) {
                continue;
            }
            ItemStack out;
            Set<Item> inputs;
            try {
                out = recipe.getResultItem(access);
                inputs = inputsOf(recipe);
            } catch (RuntimeException e) {
                continue;
            }
            if (out == null || out.isEmpty()) {
                continue;
            }
            for (Item in : inputs) {
                madeFrom.computeIfAbsent(in, k -> new HashSet<>()).add(out.getItem());
            }
            if (isUnpacking(inputs)) {
                continue;
            }
            List<Set<Item>> realGroups = nonNeutralGroups(recipe);
            if (realGroups.size() <= 1) {
                singleInputRecipes.computeIfAbsent(out.getItem(), k -> new ArrayList<>())
                    .add(realGroups.isEmpty() ? Set.of() : realGroups.get(0));
            } else {
                multiInputItems.add(out.getItem());
            }
            if (isDish(out, inputs)) {
                dishes.add(out.getItem());
            }
        }

        // Basic everyday food (all vanilla foods + any simple 1-ingredient roasting/smelting/cutting/prep chain
        // whose source is not itself a complex multi-ingredient dish) stays open to everyone at level 0.
        Set<Item> basic = new HashSet<>();
        for (Item dish : dishes) {
            if (key(dish).getNamespace().equals("minecraft")) {
                basic.add(dish);
            }
        }
        for (int pass = 0; pass < 4; pass++) {
            boolean grew = false;
            for (Item dish : dishes) {
                if (basic.contains(dish)) {
                    continue;
                }
                List<Set<Item>> singles = singleInputRecipes.get(dish);
                if (singles == null) {
                    continue;
                }
                for (Set<Item> alts : singles) {
                    boolean simpleSource = alts.isEmpty();
                    if (!simpleSource) {
                        for (Item in : alts) {
                            if (basic.contains(in) || (!dishes.contains(in) && !multiInputItems.contains(in))) {
                                simpleSource = true;
                                break;
                            }
                        }
                    }
                    if (simpleSource) {
                        basic.add(dish);
                        grew = true;
                        break;
                    }
                }
            }
            if (!grew) {
                break;
            }
        }

        // 2. dishes by buff strength (measured together with the raw harvests, for crops eaten as they are, and with
        //    the servings of dishes put on the table: the pack gives its buff to the pizza slice, not to the pizza)
        Map<Block, List<Item>> harvests = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (CropCatalog.identify(block.defaultBlockState()) != null) {
                harvests.put(block, harvestOf(block));
            }
        }
        Map<Item, List<Item>> servings = new HashMap<>();
        for (Item dish : dishes) {
            if (CookRules.isDishBlock(new ItemStack(dish))) {
                servings.put(dish, servingsOf(dish));
            }
        }
        Set<Item> measured = new LinkedHashSet<>(dishes);
        harvests.values().forEach(measured::addAll);
        servings.values().forEach(measured::addAll);
        Map<Item, Double> strength = new HashMap<>(strengthOf(measured));
        servings.forEach((dish, parts) -> {
            double best = strength.getOrDefault(dish, 0.0);
            for (Item part : parts) {
                best = Math.max(best, strength.getOrDefault(part, 0.0));
            }
            strength.put(dish, best); // a whole pizza opens with its slices
        });
        List<Item> rated = new ArrayList<>();
        Map<ResourceLocation, Integer> dishLevels = new LinkedHashMap<>();
        for (Item dish : dishes) {
            if (!basic.contains(dish) && strength.getOrDefault(dish, 0.0) > 0) {
                rated.add(dish);
            } else {
                dishLevels.put(key(dish), 0);
            }
        }
        rated.sort(Comparator.<Item>comparingDouble(strength::get).thenComparing(i -> key(i).toString()));
        int cookSteps = Unlocks.STEPS.length - 1; // level 0 holds all basic/simple food; crafted buffed dishes span 1..95
        for (int i = 0; i < rated.size(); i++) {
            int step = 1 + Math.min(cookSteps - 1, i * cookSteps / rated.size());
            dishLevels.put(key(rated.get(i)), Unlocks.STEPS[step]);
        }
        applyItemOverrides(UnlockOverrides.cook, dishLevels);

        // 3. crops: a crop opens about when the first dish made of it does (its weakest dish), so the farmer grows
        //    it by the time cooks can use it. Crops with the same harvest (grapes on every kind of lattice) share it.
        record Crop(Block block, CropCatalog.CropInfo info, List<Item> harvest, Item picture, double worth) {
        }
        List<Crop> crops = new ArrayList<>();
        Map<Block, Integer> cropLevels = new LinkedHashMap<>();
        List<Double> worths = new ArrayList<>();
        Set<Item> vanillaHarvest = new HashSet<>();
        for (Map.Entry<Block, List<Item>> hv : harvests.entrySet()) {
            Block block = hv.getKey();
            CropCatalog.CropInfo info = CropCatalog.identify(block.defaultBlockState());
            List<Item> harvest = hv.getValue();
            Item picture = pictureOf(block, harvest);
            double weakest = Double.MAX_VALUE;
            for (Item dish : reachableDishes(harvest, madeFrom, dishes)) {
                double s = strength.getOrDefault(dish, 0.0);
                if (s > 0) {
                    weakest = Math.min(weakest, s);
                }
            }
            double worth = weakest == Double.MAX_VALUE ? ownWorth(harvest, strength) : weakest;
            crops.add(new Crop(block, info, harvest, picture, worth));
            if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft")) {
                vanillaHarvest.add(picture);
            } else if (worth > 0) {
                worths.add(worth);
            }
        }
        double middle = worths.isEmpty() ? 1 : median(worths);
        // one group per harvest; a modded plant giving a vanilla harvest (wild carrots) is as open as the vanilla crop
        record Group(Item picture, List<Crop> members, double worth, int tier) {
        }
        Map<Item, List<Crop>> byPicture = new LinkedHashMap<>();
        for (Crop c : crops) {
            if (BuiltInRegistries.BLOCK.getKey(c.block).getNamespace().equals("minecraft") || vanillaHarvest.contains(c.picture)) {
                cropLevels.put(c.block, 0);
            } else {
                byPicture.computeIfAbsent(c.picture, k -> new ArrayList<>()).add(c);
            }
        }
        List<Group> groups = new ArrayList<>();
        for (Map.Entry<Item, List<Crop>> e : byPicture.entrySet()) {
            double worth = Double.MAX_VALUE;
            int tier = CropCatalog.MAX_TIER;
            for (Crop c : e.getValue()) {
                worth = Math.min(worth, c.worth > 0 ? c.worth : middle);
                tier = Math.min(tier, c.info.tier());
            }
            groups.add(new Group(e.getKey(), e.getValue(), worth, tier));
        }
        List<Double> sortedWorths = groups.stream().map(Group::worth).sorted().toList();
        Map<Group, Double> order = new HashMap<>();
        for (Group g : groups) {
            double pct = sortedWorths.size() < 2 ? 0 : sortedWorths.indexOf(g.worth) / (double) (sortedWorths.size() - 1);
            order.put(g, 0.7 * pct + 0.3 * (g.tier - CropCatalog.MIN_TIER) / (double) (CropCatalog.MAX_TIER - CropCatalog.MIN_TIER));
        }
        groups.sort(Comparator.<Group>comparingDouble(order::get).thenComparing(g -> key(g.picture).toString()));
        int farmSteps = Unlocks.STEPS.length - 1; // farmer steps start at level 1: field crops are the open ones
        for (int i = 0; i < groups.size(); i++) {
            int step = 1 + Math.min(farmSteps - 1, i * farmSteps / groups.size());
            for (Crop c : groups.get(i).members) {
                cropLevels.put(c.block, Unlocks.STEPS[step]);
            }
        }
        applyBlockOverrides(UnlockOverrides.farmer, cropLevels);

        // 4. what plants each crop, and one picture of each crop for the chart
        Map<ResourceLocation, Integer> plants = new LinkedHashMap<>();
        Map<ResourceLocation, Integer> pictures = new LinkedHashMap<>();
        for (Crop c : crops) {
            Integer level = cropLevels.get(c.block);
            Item picture = pictureOf(c.block, c.harvest);
            if (picture != Items.AIR) {
                pictures.merge(key(picture), level, Math::min);
            }
        }
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof BlockItem bi)) {
                continue;
            }
            Integer level = cropLevels.get(bi.getBlock());
            if (level == null) {
                level = saplingLevel(item, cropLevels);
            }
            if (level != null) {
                plants.merge(key(item), level, Math::min);
            }
        }
        applyItemOverrides(onlyItems(UnlockOverrides.farmer), plants);

        Unlocks.SERVER.dishes = Map.copyOf(dishLevels);
        Unlocks.SERVER.plants = Map.copyOf(plants);
        Unlocks.SERVER.crops = Map.copyOf(pictures);
        Unlocks.SERVER.cropBlocks = Map.copyOf(cropLevels);
        Unlocks.SERVER.forged = Map.copyOf(com.example.mod_template.smith.ForgingRecipes.SERVER.levels());
        ModTemplate.LOGGER.info("Unlocks: {} dishes ({} with a buff), {} crops, {} planting items in {} ms",
            dishLevels.size(), rated.size(), cropLevels.size(), plants.size(), System.currentTimeMillis() - t0);
    }

    // ------------------------------------------------------------------ recipes

    private static Set<Item> inputsOf(Recipe<?> recipe) {
        Set<Item> out = new LinkedHashSet<>();
        for (Ingredient ing : recipe.getIngredients()) {
            ItemStack[] stacks = ing.getItems();
            for (int i = 0; i < Math.min(stacks.length, 64); i++) {
                if (!stacks[i].isEmpty()) {
                    out.add(stacks[i].getItem());
                }
            }
        }
        return out;
    }

    private static boolean isNonCookRecipeType(Recipe<?> recipe) {
        var type = recipe.getType();
        if (type == net.ledok.potions_ld.recipe.PotionBrewingRecipeType.INSTANCE
            || type == com.example.mod_template.smith.BookRecipe.FORGING
            || type == com.example.mod_template.smith.BookRecipe.JEWELCRAFT) {
            return true;
        }
        ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(type);
        return typeId != null && typeId.getPath().contains("brewing");
    }

    private static boolean isUnpacking(Set<Item> inputs) {
        if (inputs.size() != 1) {
            return false;
        }
        String path = key(inputs.iterator().next()).getPath();
        for (String word : PACKED) {
            if (path.contains(word)) {
                return true; // a crate, sack or block of it: unpacking, not cooking
            }
        }
        return false;
    }

    /** True for potions, elixirs, alchemy flasks, Loot &amp; Explore consumables, and raw animal drops that are never Cook dishes. */
    static boolean isExcludedFromCook(ItemStack out) {
        Item item = out.getItem();
        if (RAW_NON_DISHES.contains(item)
            || item instanceof net.minecraft.world.item.PotionItem
            || item instanceof net.ledok.potions_ld.items.PercentageHealItem
            || out.has(net.minecraft.core.component.DataComponents.POTION_CONTENTS)) {
            return true;
        }
        ResourceLocation id = key(item);
        String ns = id.getNamespace();
        if (NON_COOK_NAMESPACES.contains(ns) || ns.startsWith("lne_")) {
            return true;
        }
        String path = id.getPath();
        if (path.equals("herbal_infusion") || path.equals("blood_bottle")) {
            return true;
        }
        for (String part : path.split("_")) {
            if (POTION_WORDS.contains(part)) {
                return true;
            }
        }
        return false;
    }

    /** Distinct non-neutral ingredient groups in a recipe (ignoring bowls, bottles, salt, water, knives &amp; utensils). */
    private static List<Set<Item>> nonNeutralGroups(Recipe<?> recipe) {
        List<Set<Item>> groups = new ArrayList<>();
        for (Ingredient ing : recipe.getIngredients()) {
            ItemStack[] stacks = ing.getItems();
            if (stacks.length == 0) {
                continue;
            }
            Set<Item> group = new LinkedHashSet<>();
            int limit = Math.min(stacks.length, 64);
            for (int i = 0; i < limit; i++) {
                ItemStack s = stacks[i];
                if (!s.isEmpty() && !isNeutralStack(s)) {
                    group.add(s.getItem());
                }
            }
            if (group.isEmpty()) {
                continue;
            }
            // Repeated identical slots (e.g. 8x beef in beef_jerky or 2x egg in sunny_side_eggs) count as 1 ingredient type.
            boolean duplicate = false;
            for (Set<Item> existing : groups) {
                if (existing.equals(group)) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                groups.add(group);
            }
        }
        return groups;
    }

    private static boolean isNeutralStack(ItemStack s) {
        if (s.is(CookRules.NEUTRAL)) {
            return true;
        }
        String path = key(s.getItem()).getPath();
        return path.equals("salt") || path.equals("water_bottle") || path.equals("frying_pan")
            || path.equals("cooking_pot") || path.equals("food_press") || path.equals("mortar_and_pestle")
            || path.equals("rolling_pin") || path.equals("knife") || path.endsWith("_knife");
    }

    /** A food or drink that is cooked: not a raw harvest, not a potion/LNE drink, not taken out of a crate or a bag. */
    private static boolean isDish(ItemStack out, Set<Item> inputs) {
        if (isExcludedFromCook(out)) {
            return false;
        }
        boolean food = out.has(net.minecraft.core.component.DataComponents.FOOD) || out.getUseAnimation() == UseAnim.DRINK
            || CookRules.isDishBlock(out);
        if (!food || out.is(CookRules.NEUTRAL) || CropCatalog.itemTiers().containsKey(key(out.getItem()))) {
            return false;
        }
        return !isUnpacking(inputs);
    }

    private static Map<Item, Double> strengthOf(Set<Item> items) {
        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            try {
                return BuffStrength.of(items);
            } catch (LinkageError | RuntimeException e) {
                ModTemplate.LOGGER.warn("FloraFare buffs could not be read for unlocks: {}", e.toString());
            }
        }
        // no FloraFare: how filling the food is stands in for its buff
        Map<Item, Double> out = new HashMap<>();
        for (Item item : items) {
            var food = new ItemStack(item).get(net.minecraft.core.component.DataComponents.FOOD);
            out.put(item, food == null ? 0.0 : food.nutrition() * (1 + food.saturation()));
        }
        return out;
    }

    /** What a dish put on the table is served as: {@code pizza} → {@code pizza_slice}, {@code roast_chicken_block} → {@code roast_chicken}. */
    private static List<Item> servingsOf(Item dish) {
        ResourceLocation id = key(dish);
        String base = id.getPath().replace("unripe_", ""); // a cheese still ripening opens with its wedges
        for (String suffix : new String[] {"_block", "_wheel", "_pot", "_feast"}) {
            if (base.endsWith(suffix)) {
                base = base.substring(0, base.length() - suffix.length());
                break;
            }
        }
        List<Item> out = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation other = key(item);
            if (item != dish && other.getNamespace().equals(id.getNamespace()) && other.getPath().startsWith(base)
                && new ItemStack(item).has(net.minecraft.core.component.DataComponents.FOOD)) {
                out.add(item);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ crops

    /** The harvest of a crop: what its loot table gives, then its own block item. */
    private static List<Item> harvestOf(Block block) {
        List<Item> out = new ArrayList<>();
        for (ResourceLocation id : CropCatalog.lootItems(block)) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR && !out.contains(item)) {
                out.add(item);
            }
        }
        if (block.asItem() != Items.AIR && !out.contains(block.asItem())) {
            out.add(block.asItem());
        }
        return out;
    }

    /** Dishes made from these items, up to three recipes on (the harvest itself counts when it is a dish). */
    private static Set<Item> reachableDishes(List<Item> start, Map<Item, Set<Item>> madeFrom, Set<Item> dishes) {
        Set<Item> seen = new HashSet<>(start);
        Set<Item> found = new HashSet<>();
        ArrayDeque<Item> frontier = new ArrayDeque<>(start);
        for (int depth = 0; depth < 3 && !frontier.isEmpty(); depth++) {
            ArrayDeque<Item> next = new ArrayDeque<>();
            for (Item item : frontier) {
                for (Item out : madeFrom.getOrDefault(item, Set.of())) {
                    if (dishes.contains(out)) {
                        found.add(out);
                    }
                    if (seen.add(out) && !dishes.contains(out)) {
                        next.add(out); // follow intermediates (flour, dough, sauce), not dish into dish
                    }
                }
            }
            frontier = next;
        }
        return found;
    }

    /** A crop used in no dish is worth its own buff (a fruit eaten raw), if it has one. */
    private static double ownWorth(List<Item> harvest, Map<Item, Double> strength) {
        double best = 0;
        for (Item item : harvest) {
            best = Math.max(best, strength.getOrDefault(item, 0.0));
        }
        return best;
    }

    /** The item that stands for a crop on the chart: its edible harvest, else any harvest that is no seed, else a seed. */
    private static Item pictureOf(Block block, List<Item> harvest) {
        Item seed = Items.AIR;
        Item other = Items.AIR;
        for (Item item : harvest) {
            ItemStack stack = new ItemStack(item);
            if (FarmerRules.isSeed(stack) || item == block.asItem()) {
                seed = seed == Items.AIR ? item : seed;
            } else if (stack.has(net.minecraft.core.component.DataComponents.FOOD)) {
                return item;
            } else if (other == Items.AIR && !(item instanceof BlockItem bi && bi.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock)) {
                other = item;
            }
        }
        return other != Items.AIR ? other : seed;
    }

    /** A sapling of a fruit tree: {@code croptopia:apple_sapling} grows {@code croptopia:apple_crop}. */
    @org.jetbrains.annotations.Nullable
    private static Integer saplingLevel(Item item, Map<Block, Integer> cropLevels) {
        ResourceLocation id = key(item);
        if (!id.getPath().endsWith("_sapling")) {
            return null;
        }
        String base = id.getPath().replace("_tree_sapling", "").replace("_sapling", "");
        for (Map.Entry<Block, Integer> e : cropLevels.entrySet()) {
            ResourceLocation crop = BuiltInRegistries.BLOCK.getKey(e.getKey());
            if (crop.getNamespace().equals(id.getNamespace())) {
                String cb = crop.getPath().replace("_leaf_crop", "").replace("_crop", "").replace("_leaves", "");
                if (cb.equals(base)) {
                    return e.getValue();
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ hand-set levels

    private static void applyItemOverrides(Map<String, Integer> set, Map<ResourceLocation, Integer> into) {
        for (Map.Entry<String, Integer> e : set.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(k.substring(1));
                if (tag != null) {
                    for (Holder<Item> h : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, tag))) {
                        into.put(key(h.value()), e.getValue());
                    }
                }
            } else {
                ResourceLocation id = ResourceLocation.tryParse(k);
                if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                    into.put(id, e.getValue());
                }
            }
        }
    }

    private static void applyBlockOverrides(Map<String, Integer> set, Map<Block, Integer> into) {
        for (Map.Entry<String, Integer> e : set.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(k.substring(1));
                if (tag != null) {
                    for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, tag))) {
                        if (into.containsKey(h.value())) {
                            into.put(h.value(), e.getValue());
                        }
                    }
                }
            } else {
                ResourceLocation id = ResourceLocation.tryParse(k);
                if (id != null && BuiltInRegistries.BLOCK.containsKey(id) && into.containsKey(BuiltInRegistries.BLOCK.get(id))) {
                    into.put(BuiltInRegistries.BLOCK.get(id), e.getValue());
                }
            }
        }
    }

    /** Farmer keys that name items, not crop blocks (a seed set by hand). */
    private static Map<String, Integer> onlyItems(Map<String, Integer> set) {
        Map<String, Integer> out = new LinkedHashMap<>();
        set.forEach((k, v) -> {
            ResourceLocation id = ResourceLocation.tryParse(k.startsWith("#") ? k.substring(1) : k);
            if (id == null) {
                return;
            }
            boolean block = k.startsWith("#") ? false
                : BuiltInRegistries.BLOCK.containsKey(id) && CropCatalog.identify(BuiltInRegistries.BLOCK.get(id).defaultBlockState()) != null;
            if (!block && (k.startsWith("#") || BuiltInRegistries.ITEM.containsKey(id))) {
                out.put(k, v);
            }
        });
        return out;
    }

    private static ResourceLocation key(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    private static double median(List<Double> values) {
        List<Double> v = new ArrayList<>(values);
        v.sort(Double::compare);
        return v.get(v.size() / 2);
    }
}

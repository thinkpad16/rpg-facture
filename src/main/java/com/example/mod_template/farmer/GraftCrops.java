package com.example.mod_template.farmer;

import com.example.mod_template.unlock.Unlocks;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Explicit families of compatible food crops. IDs are the ordinary edible drops,
 * never arbitrary names from a seed's custom data or the first entry in a loot table.
 * Optional mods are resolved lazily, after their registries and crop tags load.
 */
public final class GraftCrops {
    private record Entry(String family, ResourceLocation seed, ResourceLocation plant, ResourceLocation fruit) {}
    private static final Map<String, Entry> BY_FRUIT = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Entry> BY_SEED = new LinkedHashMap<>();

    static {
        croptopia("nightshade", "tomato eggplant tomatillo bellpepper chile_pepper");
        croptopia("grain", "barley corn oat rice");
        croptopia("brassica", "broccoli cabbage cauliflower kale radish rutabaga turnip");
        croptopia("legume", "blackbean greenbean soybean peanut");
        croptopia("berry", "blackberry blueberry cranberry currant elderberry raspberry strawberry");
        croptopia("gourd", "cantaloupe cucumber honeydew squash zucchini");
        croptopia("allium", "garlic greenonion leek onion");
        croptopia("rhizome", "ginger turmeric");
        croptopia("tuber", "sweetpotato yam");
        croptopia("leaf", "basil lettuce spinach");
        croptopia("root", "celery");
        croptopia("vine", "grape");
        add("grain", "minecraft", "wheat_seeds", "wheat", "wheat");
        add("nightshade", "minecraft", "potato", "potatoes", "potato");
        add("root", "minecraft", "beetroot_seeds", "beetroots", "beetroot");
        add("root", "minecraft", "carrot", "carrots", "carrot");
        add("nightshade", "farmersdelight", "tomato_seeds", "tomatoes", "tomato");
        add("brassica", "farmersdelight", "cabbage_seeds", "cabbages", "cabbage");
        add("allium", "farmersdelight", "onion", "onions", "onion");
        add("rhizome", "snowyspirit", "ginger", "ginger", "ginger");
        add("rhizome", "ubesdelight", "ginger", "ginger_crop", "ginger");
        add("allium", "ubesdelight", "garlic", "garlic_crop", "garlic");
        add("tuber", "ubesdelight", "ube", "ube_crop", "ube");
        add("infusion", "herbalbrews", "yerba_mate_leaf", "yerba_mate_plant", "yerba_mate_leaf");
        add("infusion", "herbalbrews", "rooibos_leaf", "rooibos_plant", "rooibos_leaf");
        for (String color : new String[]{"red", "white"}) {
            add("vine", "vinery", color + "_grape_seeds", color + "_grape_bush", color + "_grape");
            for (String biome : new String[]{"jungle", "savanna", "taiga"}) {
                add("vine", "vinery", biome + "_grape_seeds_" + color,
                    biome + "_grape_bush_" + color, biome + "_grape_" + color);
            }
        }
    }

    private GraftCrops() {}

    private static void croptopia(String family, String names) {
        for (String name : names.split(" ")) {
            add(family, "croptopia", name + "_seed", name + "_crop", name);
        }
    }

    private static void add(String family, String mod, String seed, String plant, String fruit) {
        Entry entry = new Entry(family, ResourceLocation.fromNamespaceAndPath(mod, seed),
            ResourceLocation.fromNamespaceAndPath(mod, plant), ResourceLocation.fromNamespaceAndPath(mod, fruit));
        BY_FRUIT.put(entry.fruit.toString(), entry);
        BY_SEED.put(entry.seed, entry);
    }

    private static boolean present(Entry entry) {
        return entry != null && BuiltInRegistries.ITEM.containsKey(entry.fruit)
            && BuiltInRegistries.ITEM.get(entry.seed) instanceof BlockItem
            && BuiltInRegistries.BLOCK.containsKey(entry.plant);
    }

    public static String id(ItemStack seed) {
        if (seed.isEmpty()) return "";
        Entry entry = BY_SEED.get(BuiltInRegistries.ITEM.getKey(seed.getItem()));
        return present(entry) ? entry.fruit.toString() : "";
    }

    public static java.util.List<String> registered() {
        return BY_FRUIT.entrySet().stream().filter(entry -> present(entry.getValue())).map(Map.Entry::getKey).toList();
    }

    public static ItemStack seed(String id) {
        Entry entry = BY_FRUIT.get(id);
        return present(entry) ? new ItemStack(BuiltInRegistries.ITEM.get(entry.seed)) : ItemStack.EMPTY;
    }

    public static int unlockLevel(String id, Unlocks.Table table) {
        Entry entry = BY_FRUIT.get(id);
        if (!present(entry)) return Integer.MAX_VALUE;
        int level = table.cropLevel(BuiltInRegistries.BLOCK.get(entry.plant));
        if (level < 0) return Integer.MAX_VALUE;
        return Math.max(level, table.plantLevel(BuiltInRegistries.ITEM.get(entry.seed)));
    }

    public static boolean matchesSeed(String id, ItemStack stack) {
        return !id.isEmpty() && id.equals(id(stack));
    }

    public static boolean compatible(String a, String b) {
        Entry first = BY_FRUIT.get(a);
        Entry second = BY_FRUIT.get(b);
        return present(first) && present(second) && first.family.equals(second.family)
            && !first.fruit.getPath().equals(second.fruit.getPath());
    }

    public static CropCatalog.CropInfo crop(String id) {
        Entry entry = BY_FRUIT.get(id);
        return present(entry) ? CropCatalog.identify(BuiltInRegistries.BLOCK.get(entry.plant).defaultBlockState()) : null;
    }

    public static boolean canPlant(ServerPlayer farmer, String id) {
        Entry entry = BY_FRUIT.get(id);
        CropCatalog.CropInfo info = crop(id);
        return info != null && FarmerRules.knows(farmer, info)
            && Unlocks.canPlant(farmer, BuiltInRegistries.ITEM.get(entry.seed));
    }

    public static ItemStack fruit(String id) {
        Entry entry = BY_FRUIT.get(id);
        return present(entry) ? new ItemStack(BuiltInRegistries.ITEM.get(entry.fruit)) : ItemStack.EMPTY;
    }

    public static boolean isFruit(String id, ItemStack drop) {
        Entry entry = BY_FRUIT.get(id);
        return !drop.isEmpty() && present(entry) && drop.is(BuiltInRegistries.ITEM.get(entry.fruit));
    }
}

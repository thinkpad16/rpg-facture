package com.example.mod_template.farmer;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * Knows which blocks of the whole modpack are crops, how they are harvested and how hard they are to grow well.
 *
 * <p>The pack has hundreds of crops (Croptopia, the Farmer's Delight family, Vinery, HerbalBrews…), so nothing is
 * listed by hand: a crop is recognised by how it grows (an {@code age} that ripens, a crop/bush/leaves base class).
 * Datapack tags only correct the exceptions:
 * <ul>
 *   <li>{@code mod_template:farmer/ignored} — never a crop (sugar cane, cactus… things that farm themselves);</li>
 *   <li>{@code mod_template:farmer/crops} — a crop the rules would miss;</li>
 *   <li>{@code mod_template:farmer/fruit_blocks} — a fruit that grows as its own block (pumpkin, melon);</li>
 *   <li>{@code mod_template:farmer/tier_1} … {@code tier_4} — the crop's rank, overriding the automatic one.</li>
 * </ul>
 */
public final class CropCatalog {

    /** How a crop is harvested; decides which hook catches it. */
    public enum Kind {
        /** A bed crop broken when ripe (wheat, most Croptopia, garlic, rice). */
        BED("bed"),
        /** A bush or vine picked with a right click and left standing (berries, tomatoes, tea, grapes). */
        BUSH("bush"),
        /** Fruit hanging on leaves (Croptopia and Vinery fruit trees). */
        ORCHARD("orchard"),
        /** A fruit that grows as its own block next to a stem (pumpkin, melon). */
        FRUIT("fruit"),
        /** A pod on a log or soul sand, broken when ripe (cocoa, nether wart). */
        POD("pod");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public String translationKey() {
            return "crop_kind.mod_template." + id;
        }
    }

    /** Ranks of crops: I field, II garden, III orchard and spice, IV rare. */
    public static final int MIN_TIER = 1;
    public static final int MAX_TIER = 4;

    /** Farmer level that knows how to grow a crop of each rank well (index = rank). */
    private static final int[] KNOWLEDGE_LEVEL = {0, 1, 15, 35, 60};

    /**
     * Farmer level needed to grow a crop of this rank with quality: I 1, II 15, III 35, IV 60. Below it the crop still
     * grows and can be gathered, but always comes in plain and pays only a crumb of experience.
     */
    public static int knowledgeLevel(int tier) {
        return KNOWLEDGE_LEVEL[Math.max(MIN_TIER, Math.min(MAX_TIER, tier))];
    }

    /**
     * What the catalog knows about one block.
     *
     * @param automatic false when a tag decided (recognition or rank), for the inspection command
     */
    public record CropInfo(Block block, ResourceLocation id, Kind kind, int tier, boolean automatic) {
        public String tierKey() {
            return "crop_tier.mod_template." + tier;
        }
    }

    public static final TagKey<Block> IGNORED = tag("ignored");
    public static final TagKey<Block> CROPS = tag("crops");
    public static final TagKey<Block> FRUIT_BLOCKS = tag("fruit_blocks");
    private static final java.util.List<TagKey<Block>> TIER_TAGS =
        java.util.List.of(tag("tier_1"), tag("tier_2"), tag("tier_3"), tag("tier_4"));

    /** Mods whose plants belong to other professions (the gatherer's herbs, the alchemist's bushes). */
    private static final Set<String> FOREIGN_NAMESPACES = Set.of(ModTemplate.MOD_ID, "potions_ld");
    /** Mods whose every crop is an orchard, vineyard or tea garden: rank III unless a tag says otherwise. */
    private static final Set<String> ORCHARD_NAMESPACES = Set.of("vinery", "herbalbrews", "eternal_starlight");

    /** No entry = not looked at yet; {@link #NOT_A_CROP} = looked at, not a crop. Cleared when tags reload. */
    private static final Map<Block, CropInfo> CACHE = new ConcurrentHashMap<>();
    private static final CropInfo NOT_A_CROP = new CropInfo(null, null, Kind.BED, 0, true);

    private CropCatalog() {
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ModTemplate.id("farmer/" + path));
    }

    /** Forgets every decision (datapacks were reloaded, tags may have changed). */
    public static void clearCache() {
        CACHE.clear();
        itemTiers = null;
    }

    /** A planted base or juvenile block whose eventual harvest comes from a different block. */
    public static boolean isNursery(BlockState state) {
        return switch (BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()) {
            case "farmersdelight:budding_tomatoes", "farmersdelight:rice",
                "eternal_starlight:nocturnal_millet_stalk" -> !state.is(IGNORED);
            default -> false;
        };
    }

    public static BlockPos plantRoot(Level level, BlockPos pos) {
        return plantRoot(level, pos, level.getBlockState(pos));
    }

    /** Match both halves so a neighbouring crop cannot accidentally lend its selection to another plant. */
    public static BlockPos plantRoot(Level level, BlockPos pos, BlockState state) {
        String base = switch (BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()) {
            case "farmersdelight:rice_panicles" -> "farmersdelight:rice";
            case "eternal_starlight:nocturnal_millet_panicle" -> "eternal_starlight:nocturnal_millet_stalk";
            default -> null;
        };
        if (base != null && BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos.below()).getBlock()).toString().equals(base)) {
            return pos.below();
        }
        return pos;
    }

    /** Property names that suggest a block grows or bears fruit; used only to report plants the rules miss. */
    private static final Set<String> GROWTH_HINTS = Set.of("age", "stage", "growth", "ripe", "mature", "berries",
        "fruit", "has_fruit", "has_berries", "bloom", "harvestable", "fruiting");

    /**
     * Re-reads every block of the pack, logs a summary and writes the full report: every recognised crop, and every
     * block that looks like a plant but was not recognised (so nothing in the pack is missed silently).
     *
     * @return the report file, or null when it could not be written
     */
    @Nullable
    public static java.nio.file.Path writeReport() {
        clearCache();
        int[] byTier = new int[MAX_TIER + 1];
        java.util.Set<String> mods = new java.util.TreeSet<>();
        java.util.List<String> crops = new java.util.ArrayList<>();
        java.util.List<String> missed = new java.util.ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockState state = block.defaultBlockState();
            CropInfo info = identify(state);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (info != null) {
                byTier[info.tier()]++;
                mods.add(id.getNamespace());
                crops.add(id + "\t" + info.tier() + "\t" + info.kind().id() + "\t" + (info.automatic() ? "auto" : "tag")
                    + "\t" + block.getClass().getSimpleName());
            } else if (looksLikePlant(state)) {
                String why = notACropReason(state, id);
                missed.add(id + "\t" + why + "\t" + block.getClass().getSimpleName() + "\t" + propertyNames(state));
            }
        }
        java.util.Collections.sort(crops);
        java.util.Collections.sort(missed);
        long reallyMissed = missed.stream().filter(l -> l.contains("\tMISSED\t")).count();
        ModTemplate.LOGGER.info("Farmer: recognised {} crops (I {}, II {}, III {}, IV {}) from {}; {} plant-like blocks not recognised",
            crops.size(), byTier[1], byTier[2], byTier[3], byTier[4], mods, reallyMissed);

        java.nio.file.Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir()
            .resolve(ModTemplate.MOD_ID).resolve("farmer_crops.txt");
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("# Crops the farmer recognises: block, rank, harvest, decided by (auto/tag), block class");
        out.addAll(crops);
        out.add("");
        out.add("# Plant-like blocks that are NOT crops: block, reason, block class, properties");
        out.add("#   MISSED = looks like a plant but no rule took it: add it to mod_template:farmer/crops or /ignored");
        out.addAll(missed);
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.write(file, out, java.nio.charset.StandardCharsets.UTF_8);
            return file;
        } catch (java.io.IOException e) {
            ModTemplate.LOGGER.warn("Could not write the crop report", e);
            return null;
        }
    }

    private static boolean looksLikePlant(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock || block instanceof SweetBerryBushBlock || block instanceof CocoaBlock
            || block instanceof NetherWartBlock || block instanceof StemBlock) {
            return true;
        }
        for (Property<?> p : state.getProperties()) {
            if (GROWTH_HINTS.contains(p.getName())) {
                return true;
            }
        }
        return false;
    }

    private static String propertyNames(BlockState state) {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (Property<?> p : state.getProperties()) {
            names.add(p.getName());
        }
        return String.join(",", names);
    }

    /** What this block is as a crop, or null when it is none. */
    @Nullable
    public static CropInfo identify(BlockState state) {
        CropInfo info = CACHE.computeIfAbsent(state.getBlock(), b -> {
            CropInfo found = classify(state);
            return found == null ? NOT_A_CROP : found;
        });
        return info == NOT_A_CROP ? null : info;
    }

    /** True when the crop in this state is ready to harvest (always true for a fruit block or a tagged crop without age). */
    public static boolean isRipe(BlockState state) {
        BooleanProperty fruit = fruitProperty(state);
        if (fruit != null) {
            return state.getValue(fruit);
        }
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        IntegerProperty age = ageProperty(state);
        return age == null || state.getValue(age) >= maxValue(age);
    }

    /** Current and maximum age as "3/7", or "—" when the block has no age. */
    public static String ageText(BlockState state) {
        BooleanProperty fruit = fruitProperty(state);
        if (fruit != null) {
            return fruit.getName() + "=" + state.getValue(fruit);
        }
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.getAge(state) + "/" + crop.getMaxAge();
        }
        IntegerProperty age = ageProperty(state);
        return age == null ? "—" : state.getValue(age) + "/" + maxValue(age);
    }

    @Nullable
    private static CropInfo classify(BlockState state) {
        Block block = state.getBlock();
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (state.is(IGNORED) || FOREIGN_NAMESPACES.contains(id.getNamespace())) {
            return null;
        }
        boolean tagged = false;
        Kind kind;
        if (state.is(FRUIT_BLOCKS)) {
            kind = Kind.FRUIT;
            tagged = true;
        } else {
            kind = kindOf(state);
            if (kind == null) {
                if (!state.is(CROPS)) {
                    return null;
                }
                kind = block instanceof CropBlock ? Kind.BED : Kind.BUSH;
                tagged = true;
            }
        }
        for (int t = MAX_TIER; t >= MIN_TIER; t--) {
            if (state.is(TIER_TAGS.get(t - 1))) {
                return new CropInfo(block, id, kind, t, false);
            }
        }
        return new CropInfo(block, id, kind, autoTier(id.getNamespace(), kind), !tagged);
    }

    /**
     * How a block grows; null when it is not a crop. A block counts when its harvest depends on ripeness:
     * <ul>
     *   <li>a crop, berry bush, cocoa or nether wart (their base classes say so);</li>
     *   <li>fruit on leaves that ripens (an {@code age} on a leaves block);</li>
     *   <li>anything that bears fruit or berries (a {@code berries} / {@code fruit} switch: glow berries, cactus fruit);</li>
     *   <li>any other bush or vine with an {@code age}, but only when its loot table pays out by that age — kelp, hanging
     *   vines and mosses also have an age, yet it only measures their length.</li>
     * </ul>
     */
    @Nullable
    static Kind kindOf(BlockState state) {
        Block block = state.getBlock();
        boolean hasAge = ageProperty(state) != null;
        boolean bearsFruit = fruitProperty(state) != null;
        if (block instanceof SaplingBlock || block instanceof StemBlock || block.getClass().getSimpleName().contains("Sapling")) {
            return null;
        }
        if (!hasAge && !bearsFruit) {
            return block instanceof CropBlock ? Kind.BED : null;
        }
        String simple = block.getClass().getSimpleName();
        if ((hasAge || bearsFruit) && (block instanceof LeavesBlock || simple.contains("Leaf") || simple.contains("Leaves"))) {
            return Kind.ORCHARD;
        }
        if (block instanceof CocoaBlock || block instanceof NetherWartBlock) {
            return Kind.POD;
        }
        if (bearsFruit || block instanceof SweetBerryBushBlock) {
            return Kind.BUSH;
        }
        if (hasAge && hasProperty(state, "grape")) {
            return Kind.BUSH; // Vinery grape vines on a stem or lattice: grapes are picked, the vine stays
        }
        if (block instanceof GrowingPlantBlock) {
            return null; // kelp, twisting vines: the age is their length
        }
        if (block instanceof CropBlock) {
            return Kind.BED;
        }
        if ((block instanceof BushBlock || block instanceof BonemealableBlock || state.is(net.minecraft.tags.BlockTags.CROPS))
            && lootDependsOnAge(block)) {
            return Kind.BUSH;
        }
        return null;
    }

    /** Why a plant-looking block is not a crop, for the report; "MISSED" when no rule explains it. */
    private static String notACropReason(BlockState state, ResourceLocation id) {
        Block block = state.getBlock();
        if (state.is(IGNORED)) {
            return "ignored-tag";
        }
        if (FOREIGN_NAMESPACES.contains(id.getNamespace())) {
            return "other-profession";
        }
        if (block instanceof SaplingBlock || block.getClass().getSimpleName().contains("Sapling")) {
            return "sapling";
        }
        if (block instanceof GrowingPlantBlock) {
            return "grows-in-length";
        }
        if ((block instanceof BushBlock || block instanceof BonemealableBlock) && ageProperty(state) != null) {
            return "harvest-not-by-age";
        }
        return "MISSED";
    }

    /** Server whose loot tables are read; set while a server runs. */
    @Nullable
    private static volatile MinecraftServer server;

    public static void setServer(@Nullable MinecraftServer running) {
        server = running;
        clearCache();
    }

    /** True when the block's loot table checks its {@code age}: what it drops depends on how ripe it is. */
    private static boolean lootDependsOnAge(Block block) {
        IntegerProperty age = ageProperty(block.defaultBlockState());
        if (age == null) {
            return false;
        }
        com.google.gson.JsonElement json = lootJson(block);
        return json != null && json.toString().contains("\"" + age.getName() + "\"");
    }

    /** The block's loot table as JSON, or null without a server or a table. */
    @Nullable
    private static com.google.gson.JsonElement lootJson(Block block) {
        MinecraftServer srv = server;
        if (srv == null) {
            return null;
        }
        try {
            LootTable table = srv.reloadableRegistries().getLootTable(block.getLootTable());
            if (table == LootTable.EMPTY) {
                return null;
            }
            return LootTable.DIRECT_CODEC.encodeStart(srv.registryAccess().createSerializationContext(JsonOps.INSTANCE), table)
                .result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Item → rank of the crop it comes from (the crop's own seed or block item, and every item its loot table names). */
    @Nullable
    private static volatile Map<ResourceLocation, Integer> itemTiers;

    /**
     * Rank of every item that is planted or harvested from a crop, for the tooltips on the client. When one item comes
     * from several crops, the lowest rank wins.
     */
    public static Map<ResourceLocation, Integer> itemTiers() {
        Map<ResourceLocation, Integer> cached = itemTiers;
        if (cached != null) {
            return cached;
        }
        Map<ResourceLocation, Integer> out = new java.util.HashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            CropInfo info = identify(block.defaultBlockState());
            if (info == null) {
                continue;
            }
            java.util.List<ResourceLocation> items = new java.util.ArrayList<>();
            if (block.asItem() != net.minecraft.world.item.Items.AIR) {
                items.add(BuiltInRegistries.ITEM.getKey(block.asItem()));
            }
            collectItemNames(lootJson(block), items);
            for (ResourceLocation item : items) {
                out.merge(item, info.tier(), Math::min);
            }
        }
        itemTiers = java.util.Collections.unmodifiableMap(out);
        return itemTiers;
    }

    /** Every item the block's loot table can give (its harvest and seeds), in table order; empty without a server. */
    public static java.util.List<ResourceLocation> lootItems(Block block) {
        java.util.List<ResourceLocation> out = new java.util.ArrayList<>();
        collectItemNames(lootJson(block), out);
        return out;
    }

    private static void collectItemNames(@Nullable com.google.gson.JsonElement json, java.util.List<ResourceLocation> out) {
        if (json == null) {
            return;
        }
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(e -> collectItemNames(e, out));
        } else if (json.isJsonObject()) {
            com.google.gson.JsonObject obj = json.getAsJsonObject();
            if (obj.has("type") && "minecraft:item".equals(obj.get("type").getAsString()) && obj.has("name")) {
                ResourceLocation id = ResourceLocation.tryParse(obj.get("name").getAsString());
                if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                    out.add(id);
                }
            }
            obj.entrySet().forEach(e -> collectItemNames(e.getValue(), out));
        }
    }

    private static boolean hasProperty(BlockState state, String name) {
        for (Property<?> p : state.getProperties()) {
            if (name.equals(p.getName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * A yes/no switch telling whether fruit or berries hang on the plant: {@code berries}, {@code fruit} and the like,
     * or on a plant any {@code has_...} switch ({@code has_apples} on Vinery's apple leaves, {@code has_cherries}…).
     */
    @Nullable
    private static BooleanProperty fruitProperty(BlockState state) {
        Block block = state.getBlock();
        boolean plant = block instanceof BushBlock || block instanceof BonemealableBlock || block instanceof LeavesBlock
            || block instanceof CropBlock;
        for (Property<?> p : state.getProperties()) {
            if (p instanceof BooleanProperty bp
                && (FRUIT_SWITCHES.contains(p.getName()) || (plant && (p.getName().startsWith("has_")
                    || p.getName().equals("ripe") || p.getName().equals("mature") || p.getName().equals("harvestable"))))) {
                return bp;
            }
        }
        return null;
    }

    /** The state of this crop at its ripest: highest age, fruit hanging. Used by tests and the self-check. */
    public static BlockState ripeState(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            // Use the mod’s own state factory only if its age property has an unrecognised name.
            if (ageProperty(state) == null) state = crop.getStateForAge(crop.getMaxAge());
        }
        IntegerProperty age = ageProperty(state);
        if (age != null) {
            state = state.setValue(age, maxValue(age));
        }
        BooleanProperty fruit = fruitProperty(state);
        if (fruit != null) {
            state = state.setValue(fruit, true);
        }
        return state;
    }

    private static final Set<String> FRUIT_SWITCHES = Set.of("berries", "has_berries", "fruit", "has_fruit", "fruiting");

    /**
     * Rank when no tag decides: vanilla crops are field crops (I); fruit trees, bushes and vines, and every crop of
     * Vinery and HerbalBrews are orchard crops (III); every other modded crop is a garden crop (II). Rank IV is only
     * ever given by a tag (the farmer's signature crops).
     */
    public static int autoTier(String namespace, Kind kind) {
        if ("minecraft".equals(namespace)) {
            return 1;
        }
        if (kind == Kind.ORCHARD || kind == Kind.BUSH || ORCHARD_NAMESPACES.contains(namespace)) {
            return 3;
        }
        return 2;
    }

    /** Advance only to a declared state and preserve facing, support, waterlogging and other mod flags. */
    static BlockState nextGrowthStage(BlockState state) {
        IntegerProperty age = ageProperty(state);
        if (age == null) return state;
        int now = state.getValue(age);
        int next = Integer.MAX_VALUE;
        for (int stage : age.getPossibleValues()) {
            if (stage > now && stage < next) next = stage;
        }
        return next == Integer.MAX_VALUE ? state : state.setValue(age, next);
    }

    @Nullable
    private static IntegerProperty ageProperty(BlockState state) {
        IntegerProperty alternate = null;
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty ip && "age".equals(p.getName())) {
                return ip;
            }
            if (p instanceof IntegerProperty ip && (p.getName().equals("growth") || p.getName().equals("growth_stage")
                || p.getName().equals("stage") || p.getName().equals("ripeness"))) {
                alternate = ip;
            }
        }
        return alternate;
    }

    private static int maxValue(IntegerProperty p) {
        int max = 0;
        for (int v : p.getPossibleValues()) {
            max = Math.max(max, v);
        }
        return max;
    }
}

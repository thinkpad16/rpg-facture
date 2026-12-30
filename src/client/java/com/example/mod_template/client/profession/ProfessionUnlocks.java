package com.example.mod_template.client.profession;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.jeweler.GemKind;
import com.example.mod_template.jeweler.JewelerContent;
import com.example.mod_template.jeweler.JewelerWork;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * What every level of a profession opens, for the profession screen: the plaques of the floors and the «Відкриття»
 * panel. Everything is read from what the client has right now — the forging and jewelcraft books the server sent,
 * the cook's and the farmer's tables, the game's recipes — so a data pack or DataRewriter change shows up here too.
 *
 * <p>Only what the unlock rules already tell the player is shown: the item and the level it opens at (the same as an
 * item's tooltip and EMI's list say), never the ingredients of a closed recipe.
 */
public final class ProfessionUnlocks {

    /** One thing a level opens: the item that stands for it, its name and a short line on what it means. */
    public record Entry(ItemStack icon, Component name, @Nullable Component note, String sortKey) {
    }

    private record Cached(Object source, int size, String lang, NavigableMap<Integer, List<Entry>> levels) {
    }

    private static final Map<Profession, Cached> CACHE = new EnumMap<>(Profession.class);
    private static final NavigableMap<Integer, List<Entry>> NONE = new TreeMap<>();

    private ProfessionUnlocks() {
    }

    /** Level → what opens exactly there, sorted; empty when nothing opens by level or the server has not sent it. */
    public static NavigableMap<Integer, List<Entry>> of(Profession profession) {
        Object source = source(profession);
        int size = sizeOf(source);
        String lang = Minecraft.getInstance().options.languageCode;
        Cached c = CACHE.get(profession);
        if (c != null && c.source == source && c.size == size && c.lang.equals(lang)) {
            return c.levels;
        }
        NavigableMap<Integer, List<Entry>> built;
        try {
            built = build(profession);
        } catch (RuntimeException e) {
            com.example.mod_template.ModTemplate.LOGGER.debug("Unlock list for {} failed: {}", profession, e.toString());
            built = NONE;
        }
        CACHE.put(profession, new Cached(source, size, lang, built));
        return built;
    }

    /** Whether this profession's list comes from the server and has not arrived yet. */
    public static boolean waiting(Profession profession) {
        return switch (profession) {
            case BLACKSMITH -> ForgingRecipes.CLIENT.all().isEmpty() && Unlocks.CLIENT.forged.isEmpty();
            case JEWELER -> ForgingRecipes.JEWEL_CLIENT.all().isEmpty();
            case COOK -> Unlocks.CLIENT.dishes.isEmpty();
            case FARMER -> Unlocks.CLIENT.crops.isEmpty();
            default -> false;
        };
    }

    /** Everything opening in {@code (from, to]} (or exactly at 0 when {@code to} is 0), level by level. */
    public static NavigableMap<Integer, List<Entry>> between(Profession profession, int from, int to) {
        NavigableMap<Integer, List<Entry>> all = of(profession);
        return to <= 0 ? all.subMap(0, true, 0, true) : all.subMap(from, false, to, true);
    }

    public static int count(NavigableMap<Integer, List<Entry>> levels) {
        int n = 0;
        for (List<Entry> list : levels.values()) {
            n += list.size();
        }
        return n;
    }

    // ---------------------------------------------------------------- sources

    /** The object whose identity changes when the list must be built again. */
    private static Object source(Profession profession) {
        return switch (profession) {
            case BLACKSMITH -> ForgingRecipes.CLIENT.all().isEmpty() ? Unlocks.CLIENT.forged : ForgingRecipes.CLIENT.all();
            case JEWELER -> ForgingRecipes.JEWEL_CLIENT.all();
            case COOK -> Unlocks.CLIENT.dishes;
            case FARMER -> Unlocks.CLIENT.crops;
            case ALCHEMIST -> {
                RecipeManager rm = recipes();
                yield rm == null ? NONE : rm;
            }
            default -> NONE;
        };
    }

    private static int sizeOf(Object source) {
        if (source instanceof RecipeManager rm) {
            return rm.getRecipes().size();
        }
        return source instanceof List<?> l ? l.size() : source instanceof Map<?, ?> m ? m.size() : 0;
    }

    @Nullable
    private static RecipeManager recipes() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.getRecipeManager();
    }

    private static NavigableMap<Integer, List<Entry>> build(Profession profession) {
        TreeMap<Integer, List<Entry>> out = new TreeMap<>();
        switch (profession) {
            case BLACKSMITH -> smith(out);
            case JEWELER -> jeweler(out);
            case MINER -> miner(out);
            case GATHERER -> gatherer(out);
            case ALCHEMIST -> alchemist(out);
            case COOK -> table(out, Unlocks.CLIENT.dishes, "cook");
            case FARMER -> table(out, Unlocks.CLIENT.crops, "farmer");
        }
        for (List<Entry> list : out.values()) {
            list.sort(Comparator.comparing(Entry::sortKey));
        }
        return out;
    }

    private static void smith(TreeMap<Integer, List<Entry>> out) {
        List<ForgingRecipe> book = ForgingRecipes.CLIENT.all();
        if (book.isEmpty()) {
            table(out, Unlocks.CLIENT.forged, "smith");
            return;
        }
        Component note = Component.translatable("ui.mod_template.unlocks.note.smith");
        for (ForgingRecipe r : book) {
            add(out, r.level(), new ItemStack(r.result()), null, note, r.kind());
        }
    }

    private static void jeweler(TreeMap<Integer, List<Entry>> out) {
        Component cut = Component.translatable("ui.mod_template.unlocks.note.cut");
        for (GemKind kind : GemKind.ALL) {
            Item gem = JewelerContent.CUT_GEMS.get(kind.id());
            if (gem == null || !BuiltInRegistries.ITEM.containsKey(kind.raw())) {
                continue; // a Jewelry gem without the Jewelry mod
            }
            add(out, kind.level(), new ItemStack(gem), null, cut, "0");
        }
        int[] sockets = JewelerWork.socketLevels();
        for (int i = 0; i < sockets.length; i++) {
            add(out, sockets[i], new ItemStack(Items.GOLD_INGOT),
                Component.translatable("ui.mod_template.unlocks.socket", i + 1),
                Component.translatable(i == 0 ? "ui.mod_template.unlocks.note.socket" : "ui.mod_template.unlocks.note.socket2"), "1");
        }
        Component piece = Component.translatable("ui.mod_template.unlocks.note.jewelcraft");
        for (ForgingRecipe r : ForgingRecipes.JEWEL_CLIENT.all()) {
            add(out, r.level(), new ItemStack(r.result()), null, piece, "2" + r.kind());
        }
    }

    private static void miner(TreeMap<Integer, List<Entry>> out) {
        Component vein = Component.translatable("ui.mod_template.unlocks.note.vein");
        Component eternal = Component.translatable("ui.mod_template.unlocks.note.eternal_vein");
        for (RpgOreTier tier : RpgOreTier.values()) {
            if (ModBlocks.oreFor(tier) != null) {
                add(out, Mining.level(tier, false), new ItemStack(ModBlocks.oreFor(tier)), null, vein, "0" + tier.ordinal());
            }
            if (ModBlocks.regeneratingOreFor(tier) != null) {
                add(out, Mining.level(tier, true), new ItemStack(ModBlocks.regeneratingOreFor(tier)),
                    Component.translatable("ui.mod_template.unlocks.eternal", ModBlocks.oreFor(tier) == null
                        ? Component.literal(tier.id()) : ModBlocks.oreFor(tier).getName()), eternal, "1" + tier.ordinal());
            }
        }
    }

    private static void gatherer(TreeMap<Integer, List<Entry>> out) {
        Component note = Component.translatable("ui.mod_template.unlocks.note.gather");
        for (GatherKind kind : GatherKind.values()) {
            for (int t = 0; t < kind.tiers(); t++) {
                Item drop = kind.drop(t);
                if (drop != null && drop != Items.AIR) {
                    add(out, kind.level(t), new ItemStack(drop), null, note, kind.ordinal() + "/" + t);
                }
            }
        }
    }

    private static void alchemist(TreeMap<Integer, List<Entry>> out) {
        RecipeManager rm = recipes();
        Minecraft mc = Minecraft.getInstance();
        if (rm == null || mc.level == null) {
            return;
        }
        Component note = Component.translatable("ui.mod_template.unlocks.note.alchemy");
        for (Map.Entry<String, Integer> e : Alchemy.LEVELS.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            Optional<RecipeHolder<?>> recipe = id == null ? Optional.empty() : rm.byKey(id);
            if (recipe.isEmpty()) {
                continue; // its mod is not there (the recipe is conditional)
            }
            ItemStack result = recipe.get().value().getResultItem(mc.level.registryAccess());
            if (!result.isEmpty()) {
                ItemStack icon = result.copy();
                icon.setCount(1);
                add(out, e.getValue(), icon, null, note, "0");
            }
        }
        // the brewing stand's mixes at the table (Alchemy.brewLevel): splash, lingering and glowstone open later
        add(out, 10, new ItemStack(Items.SPLASH_POTION), Component.translatable("ui.mod_template.unlocks.splash"),
            Component.translatable("ui.mod_template.unlocks.note.splash"), "1");
        add(out, 20, new ItemStack(Items.LINGERING_POTION), Component.translatable("ui.mod_template.unlocks.lingering"),
            Component.translatable("ui.mod_template.unlocks.note.lingering"), "1");
        add(out, 20, new ItemStack(Items.GLOWSTONE_DUST), Component.translatable("ui.mod_template.unlocks.glowstone"),
            Component.translatable("ui.mod_template.unlocks.note.glowstone"), "1");
        add(out, com.example.mod_template.alchemy.AlembicBlockEntity.BLEND_LEVEL, new ItemStack(com.example.mod_template.alchemy.AlchemyContent.ALEMBIC),
            Component.translatable("ui.mod_template.unlocks.blend"), Component.translatable("ui.mod_template.unlocks.note.blend"), "1");
    }

    private static void table(TreeMap<Integer, List<Entry>> out, Map<ResourceLocation, Integer> levels, String who) {
        Component note = Component.translatable("ui.mod_template.unlocks.note." + who);
        for (Map.Entry<ResourceLocation, Integer> e : levels.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(e.getKey());
            if (item != Items.AIR) {
                add(out, e.getValue(), new ItemStack(item), null, note, "");
            }
        }
    }

    private static void add(TreeMap<Integer, List<Entry>> out, int level, ItemStack icon, @Nullable Component name,
                            @Nullable Component note, String group) {
        if (icon.isEmpty()) {
            return;
        }
        Component shown = name != null ? name : icon.getHoverName();
        out.computeIfAbsent(Math.max(0, level), k -> new ArrayList<>())
            .add(new Entry(icon, shown, note, group + "\u0000" + shown.getString()));
    }
}

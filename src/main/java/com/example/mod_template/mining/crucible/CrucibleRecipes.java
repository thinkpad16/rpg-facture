package com.example.mod_template.mining.crucible;

import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Smeltable ore catalog for the Miner's 3D {@link CrucibleSmelterBlock} («Плавильня Шахтаря»).
 * Kept isolated in {@code mining.crucible} so it stays clean, testable, and easy to tune or toggle for servers.
 */
public final class CrucibleRecipes {

    /**
     * One raw ore → ingot smelting definition:
     * {@code meltTicks} is the base batch duration (6–9s), {@code xpPerOre} is Miner XP per smelted ore,
     * {@code moltenRgb} tints the 3D rising molten metal pool inside the crucible bowl.
     */
    public record Entry(Item raw, Item ingot, @Nullable RpgOreTier tier, int meltTicks, int xpPerOre, int moltenRgb) {
        public int requiredMinerLevel() {
            return tier == null ? 0 : com.example.mod_template.mining.Mining.level(tier, false);
        }
    }

    private CrucibleRecipes() {
    }

    /** One shared catalog for raw metals and Silk Touch ore blocks, initialized after item registration. */
    public static List<Entry> all() {
        return Catalog.ENTRIES;
    }

    private static final class Catalog {
        static final List<Entry> ENTRIES = buildEntries();
    }

    private static List<Entry> buildEntries() {
        List<Entry> list = new ArrayList<>(15);
        list.add(new Entry(ModItems.rawFor(RpgOreTier.SUNBRASS), ModItems.ingotFor(RpgOreTier.SUNBRASS),
            RpgOreTier.SUNBRASS, 120, 35, 0xFFB830));
        list.add(new Entry(ModItems.rawFor(RpgOreTier.GLACITE), ModItems.ingotFor(RpgOreTier.GLACITE),
            RpgOreTier.GLACITE, 135, 55, 0x48D8FF));
        list.add(new Entry(ModItems.rawFor(RpgOreTier.VERDANTITE), ModItems.ingotFor(RpgOreTier.VERDANTITE),
            RpgOreTier.VERDANTITE, 150, 80, 0x3CE080));
        list.add(new Entry(ModItems.rawFor(RpgOreTier.ASTRALITE), ModItems.ingotFor(RpgOreTier.ASTRALITE),
            RpgOreTier.ASTRALITE, 165, 110, 0xB858FF));
        list.add(new Entry(ModItems.rawFor(RpgOreTier.DRACONITE), ModItems.ingotFor(RpgOreTier.DRACONITE),
            RpgOreTier.DRACONITE, 180, 145, 0xFF3E26));
        addMetal(list, Items.COPPER_INGOT, 100, 22, 0xF2843C,
            Items.RAW_COPPER, Items.COPPER_ORE, Items.DEEPSLATE_COPPER_ORE);
        addMetal(list, Items.IRON_INGOT, 110, 28, 0xFF9642,
            Items.RAW_IRON, Items.IRON_ORE, Items.DEEPSLATE_IRON_ORE);
        addMetal(list, Items.GOLD_INGOT, 110, 34, 0xFFDA48,
            Items.RAW_GOLD, Items.GOLD_ORE, Items.DEEPSLATE_GOLD_ORE, Items.NETHER_GOLD_ORE);
        return List.copyOf(list);
    }

    private static void addMetal(List<Entry> list, Item ingot, int ticks, int xp, int color, Item... inputs) {
        for (Item input : inputs) list.add(new Entry(input, ingot, null, ticks, xp, color));
    }

    /** Only replace furnace routes that have a matching crucible conversion. */
    public static boolean replaces(net.minecraft.world.item.crafting.Recipe<?> recipe, ItemStack result) {
        var type = recipe.getType();
        if (type != net.minecraft.world.item.crafting.RecipeType.SMELTING
            && type != net.minecraft.world.item.crafting.RecipeType.BLASTING) return false;
        if (result.isEmpty() || recipe.getIngredients().size() != 1) return false;
        var input = recipe.getIngredients().get(0);
        for (Entry entry : all()) {
            if (result.is(entry.ingot()) && input.test(new ItemStack(entry.raw()))) return true;
        }
        return false;
    }

    @Nullable
    public static Entry forRaw(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        for (Entry e : all()) {
            if (e.raw() == item) {
                return e;
            }
        }
        return null;
    }

    /** Fuel burn ticks granted by an item inserted into the Crucible Smelter firebox (0 if not valid fuel). */
    public static int fuelTicks(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(Items.COAL)) return 260;
        if (stack.is(Items.CHARCOAL)) return 220;
        if (stack.is(Items.BLAZE_ROD)) return 520;
        if (stack.is(Items.COAL_BLOCK)) return 1800;
        if (stack.is(Items.LAVA_BUCKET)) return 2200;
        return 0;
    }
}

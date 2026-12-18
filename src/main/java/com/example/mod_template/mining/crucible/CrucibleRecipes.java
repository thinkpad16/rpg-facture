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

    /** Returns every smeltable raw ore → ingot entry (5 RPG tiers + 3 vanilla metals) for EMI and gameplay. */
    public static List<Entry> all() {
        List<Entry> list = new ArrayList<>(8);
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
        list.add(new Entry(Items.RAW_COPPER, Items.COPPER_INGOT, null, 100, 22, 0xF2843C));
        list.add(new Entry(Items.RAW_IRON, Items.IRON_INGOT, null, 110, 28, 0xFF9642));
        list.add(new Entry(Items.RAW_GOLD, Items.GOLD_INGOT, null, 110, 34, 0xFFDA48));
        return list;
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

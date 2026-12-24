package com.example.mod_template.mining.crucible;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * What the Miner's {@link CrucibleSmelterBlock} («Плавильня Шахтаря») smelts: the {@code mod_template:crucible} recipes
 * ({@code data/mod_template/recipe/crucible/}). {@code ticks} is the base batch duration (6–9s), {@code xp} is Miner XP
 * per smelted ore, {@code color} tints the molten metal inside the bowl. Furnaces still smelt metals (capped at ★★ by
 * FurnaceStarsMixin); the crucible keeps ★★★/★★★★.
 */
public final class CrucibleRecipes {

    /** Metals that always carry stars: poured from an ore without any they are ★★. */
    public static final TagKey<Item> GRADED_METALS = TagKey.create(Registries.ITEM, ModTemplate.id("graded_metals"));

    private CrucibleRecipes() {
    }

    public static List<StationRecipe> all() {
        return StationRecipes.of(StationRecipe.Kind.CRUCIBLE).stream().map(h -> h.value()).toList();
    }

    @Nullable
    public static StationRecipe forRaw(ItemStack stack) {
        return StationRecipes.taking(StationRecipe.Kind.CRUCIBLE, stack);
    }

    /** How long a batch of this many ores melts, before the miner's own speed. */
    public static int meltTicks(StationRecipe recipe, int ores) {
        return Math.max(20, recipe.numbers().ticks()) + Math.max(0, ores - 1) * 10;
    }

    /** Fuel burn ticks granted by an item inserted into the Crucible Smelter firebox (+20% fuel efficiency vs vanilla). */
    public static int fuelTicks(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(Items.COAL)) return 320;
        if (stack.is(Items.CHARCOAL)) return 270;
        if (stack.is(Items.BLAZE_ROD)) return 640;
        if (stack.is(Items.COAL_BLOCK)) return 2200;
        if (stack.is(Items.LAVA_BUCKET)) return 2700;
        return 0;
    }
}

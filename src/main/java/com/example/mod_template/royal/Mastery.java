package com.example.mod_template.royal;

import com.example.mod_template.craft.Maker;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * Mastery after level 100: five ranks a profession, each bought at the royal table with experience, royal materials and
 * coins ({@code data/<ns>/recipe/mastery/}). A rank gives no strength: a brand on the master's works and a richer light
 * of the traces they make ({@link WeaponTrace}).
 */
public final class Mastery {

    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V"};

    private Mastery() {
    }

    public static String roman(int rank) {
        return ROMAN[Math.max(0, Math.min(ROMAN.length - 1, rank))];
    }

    /** The recipe of a rank (1..5), null when the pack has none. */
    @Nullable
    public static RecipeHolder<StationRecipe> forRank(Profession profession, int rank) {
        for (RecipeHolder<StationRecipe> h : StationRecipes.of(StationRecipe.Kind.MASTERY)) {
            StationRecipe.Numbers n = h.value().numbers();
            if (n.level() == rank && n.profession().equals(profession.id())) {
                return h;
            }
        }
        return null;
    }

    /** «⚒ Клеймо: Коваль III», in the profession's colour. */
    public static Component brandLine(Maker.Brand brand) {
        MutableComponent name = Component.translatable(brand.profession().translationKey());
        return Component.translatable("tooltip.mod_template.brand", name, roman(brand.rank()))
            .withStyle(s -> s.withColor(brand.profession().color()));
    }

    /** The experience a rank costs. */
    public static long price(StationRecipe recipe) {
        return Math.round((double) recipe.numbers().xp());
    }
}

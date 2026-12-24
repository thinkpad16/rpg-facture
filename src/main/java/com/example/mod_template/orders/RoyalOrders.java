package com.example.mod_template.orders;

import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * What the king asks of a player today: a few orders for each profession they have, the same for everybody of their
 * level, changed at midnight by the server's clock. The only way to the royal materials.
 */
public final class RoyalOrders {

    /** From this level the rarer material is among the rewards. */
    static final int SECOND = 60;

    private RoyalOrders() {
    }

    /** {@code data}'s orders of this real day. */
    public static List<RecipeHolder<StationRecipe>> of(PlayerProfessions data, long day, int each) {
        List<RecipeHolder<StationRecipe>> out = new ArrayList<>();
        for (Profession profession : data.chosenProfessions()) {
            int level = data.level(profession);
            List<RecipeHolder<StationRecipe>> plain = new ArrayList<>();
            List<RecipeHolder<StationRecipe>> rare = new ArrayList<>();
            for (RecipeHolder<StationRecipe> h : StationRecipes.of(StationRecipe.Kind.ROYAL_ORDER)) {
                StationRecipe.Numbers n = h.value().numbers();
                if (n.profession().equals(profession.id()) && n.level() <= level) {
                    (n.level() >= SECOND ? rare : plain).add(h);
                }
            }
            Comparator<RecipeHolder<StationRecipe>> byDay = Comparator.comparingLong(h -> mix(day, h.id()));
            plain.sort(byDay);
            rare.sort(byDay);
            // one of each kind in turn, so both materials come every day
            for (int i = 0, p = 0, r = 0; i < each && p + r < plain.size() + rare.size(); i++) {
                boolean takeRare = r < rare.size() && (i % 2 == 1 || p >= plain.size());
                out.add(takeRare ? rare.get(r++) : p < plain.size() ? plain.get(p++) : rare.get(r++));
            }
        }
        return out;
    }

    public static List<RecipeHolder<StationRecipe>> today(PlayerProfessions data) {
        return of(data, MastersConfig.today(), MastersConfig.get().orders.royalPerProfession);
    }

    /** A number that jumps from day to day, so the list does not simply shift. */
    static long mix(long day, ResourceLocation id) {
        long h = day * 0x9E3779B97F4A7C15L ^ id.toString().hashCode() * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}

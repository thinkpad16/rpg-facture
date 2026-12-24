package com.example.mod_template.cook;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.TalentProbe;
import java.util.List;
import java.util.function.ToIntFunction;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** In-game: every cook's talent without and with it. */
public final class CookTalentTest {

    private CookTalentTest() {
    }

    private static long seed;

    private static CookRules.Outcome dish(ServerPlayer p, ItemStack result, CookRules.Station station, int... stars) {
        List<ItemStack> in = new java.util.ArrayList<>();
        for (int s : stars) {
            in.add(CookSelfTest.starred(in.isEmpty() ? Items.WHEAT : in.size() == 1 ? Items.CARROT : Items.POTATO, 1, s));
        }
        return CookRules.dish(p, in, result, station, seed++ * 7_919_113L);
    }

    /** What one talent adds to the bonus of a dish of these stars: {without, with}. */
    private static void bonus(TalentProbe t, ServerPlayer p, String perk, int rank, ItemStack result, CookRules.Station station,
                              int stars, int want, ToIntFunction<CookBonus> value) {
        int before = value.applyAsInt(dish(p, result, station, stars, stars, stars).bonus());
        t.rank(perk, rank);
        int with = value.applyAsInt(dish(p, result, station, stars, stars, stars).bonus());
        t.rank(perk, 0);
        t.ok(perk, "★" + stars + " +" + before + "→+" + with, before == 0 && with == want);
    }

    public static String run(ServerLevel level, ServerPlayer p) {
        TalentProbe t = new TalentProbe(p, Profession.COOK);
        ItemStack stew = new ItemStack(Items.RABBIT_STEW);
        ItemStack pie = new ItemStack(Items.PUMPKIN_PIE);
        ItemStack drink = new ItemStack(Items.HONEY_BOTTLE);
        for (String id : new String[] {"brewinandchewin:beer", "farmersdelight:apple_cider", "herbalbrews:green_tea"}) {
            ItemStack found = CookSelfTest.item(id);
            drink = found.isEmpty() ? drink : found;
        }
        ItemStack ale = drink;
        CookRules.Station grid = CookRules.Station.GRID;
        t.part("stars", () -> {
            // 2 + 2 + 3 → ★★ on average, its best ingredient ★★★
            t.chance("fine_taste", 5, 0, 20, 4000, () -> dish(p, stew, grid, 2, 2, 3).stars().level() == 3);
            t.chance("grandmas_recipe", 2, 0, 10, 4000, () -> dish(p, stew, grid, 1, 1, 3).stars().level() == 3);
            t.chance("delicacies", 3, 0, 30, 4000, () -> dish(p, pie, grid, 2, 2, 3).stars().level() == 3);
            t.chance("delicacies", 3, 0, 0, 500, () -> dish(p, stew, grid, 2, 2, 3).stars().level() == 3);
            if (CookRules.isDrink(ale)) {
                t.chance("tavern_keys", 1, 0, 15, 4000, () -> dish(p, ale, grid, 2, 2, 3).stars().level() == 3);
            }
            // never above the best ingredient
            t.rank("fine_taste", 5);
            t.rank("grandmas_recipe", 2);
            t.ok("fine_taste", "never above the best ingredient",
                TalentProbe.percent(1000, () -> dish(p, stew, grid, 2, 2, 2).stars().level() > 2) == 0);
            t.rank("fine_taste", 0);
            t.rank("grandmas_recipe", 0);
        });
        t.part("buffs", () -> {
            bonus(t, p, "pantry", 2, stew, grid, 1, 20, CookBonus::durationPercent);
            bonus(t, p, "white_toque", 1, stew, grid, 3, 25, CookBonus::durationPercent);
            bonus(t, p, "white_toque", 1, stew, grid, 2, 0, CookBonus::durationPercent);
            bonus(t, p, "hospitality", 1, stew, grid, 2, 15, CookBonus::durationPercent);
            bonus(t, p, "hospitality", 1, stew, grid, 1, 0, CookBonus::durationPercent);
            bonus(t, p, "grand_cook", 1, stew, grid, 4, 25, CookBonus::durationPercent);
            bonus(t, p, "grand_cook", 1, stew, grid, 4, 1, b -> b.clean() ? 1 : 0);
            bonus(t, p, "eastern_spices", 1, stew, grid, 3, 10, CookBonus::powerPercent);
            bonus(t, p, "eastern_spices", 1, stew, grid, 2, 0, CookBonus::powerPercent);
            bonus(t, p, "enchanted_sauce", 2, stew, grid, 3, 20, CookBonus::powerPercent);
            bonus(t, p, "royal_table", 2, stew, grid, 4, 30, CookBonus::powerPercent);
            bonus(t, p, "royal_table", 2, stew, grid, 3, 0, CookBonus::powerPercent);
            if (CookRules.isDrink(ale)) {
                bonus(t, p, "old_mead", 2, ale, grid, 2, 50, CookBonus::durationPercent);
                bonus(t, p, "old_mead", 2, stew, grid, 2, 0, CookBonus::durationPercent);
                bonus(t, p, "frothy_ale", 2, ale, grid, 2, 40, CookBonus::powerPercent);
                t.chance("tavern_legend", 1, 0, 25, 3000, () -> dish(p, ale, grid, 2, 2, 2).bonus().durationPercent() == 100);
                bonus(t, p, "tavern_legend", 1, ale, grid, 4, 1, b -> b.clean() ? 1 : 0);
            }
            t.chance("heros_meal", 2, 0, 30, 3000, () -> dish(p, stew, grid, 2, 2, 2).bonus().amplifier() == 1);
            t.chance("taster", 1, 0, 50, 3000, () -> dish(p, stew, grid, 2, 2, 2).bonus().clean());
            t.chance("taster", 2, 0, 100, 500, () -> dish(p, stew, grid, 2, 2, 2).bonus().clean());
        });
        t.part("campfire", () -> t.chance("travelers_fire", 3, 0, 30, 3000, () -> {
            ItemStack beef = CookSelfTest.starred(Items.BEEF, 1, 1);
            CookRules.campfirePlaced(p, beef);
            return CropQuality.readFromStack(beef).level() == 2;
        }));
        BlockPos at = p.blockPosition().offset(1, 2, 1);
        t.part("feast", () -> {
            level.setBlock(at, Blocks.CAKE.defaultBlockState(), Block.UPDATE_CLIENTS);
            t.chance("feast", 2, 0, 50, 600, () -> {
                DishMarks.placed(level, at, CookSelfTest.starred(Items.CAKE, 1, 1), p);
                ItemStack slice = new ItemStack(Items.PUMPKIN_PIE);
                if (!DishMarks.beginServing(level, at, p)) {
                    throw new IllegalStateException("the dish is not served");
                }
                CarryWork.produced(slice);
                DishMarks.endServing(level, at);
                return CropQuality.readFromStack(slice).level() == 2;
            });
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        });
        if (FabricLoader.getInstance().isModLoaded("farmersdelight")) {
            t.part("pot", () -> CookSelfTestCompat.potTalents(t, level, p, at));
        }
        if (FabricLoader.getInstance().isModLoaded("florafare")) {
            t.part("synergy", () -> CookSelfTestCompat.synergyTalents(t, p));
            t.part("spices", () -> CookSelfTestCompat.spices(t, p));
        }
        return t.report();
    }
}

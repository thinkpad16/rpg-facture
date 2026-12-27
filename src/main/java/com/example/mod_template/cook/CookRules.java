package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropCatalog;
import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.farmer.HarvestDiary;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.CakeBlock;
import org.jetbrains.annotations.Nullable;

/**
 * The cook: stars of a dish from the stars of what went into it.
 *
 * <ul>
 *   <li><b>Turning one product into another</b> (furnace, smoker, campfire, cutting board, skillet, a recipe of a single
 *   product like sugar from sugar cane) keeps its stars — for anyone. Nothing is mixed, there is nothing to cook.</li>
 *   <li><b>A dish of several products</b> (crafting grid, cooking pot) takes the average stars of its products,
 *   rounded to the nearest (a half goes down), and only in a cook's hands. Anyone else makes a plain dish.
 *   Bowls, buckets, water, salt and other things that cannot have stars do not count; a plain product counts as 0.</li>
 *   <li>The cook's level caps the stars: ★★ from level 1, ★★★ from 15, ★★★★ from 35.</li>
 *   <li>The cook's perks can add a star and put a {@link CookBonus} into the dish, which makes its FloraFare buff
 *   stronger ({@link FloraFareStars}).</li>
 * </ul>
 */
public final class CookRules {

    /** Products that can carry stars although they are not food: milk, eggs, flour, sugar… */
    public static final TagKey<Item> INGREDIENTS = TagKey.create(Registries.ITEM, ModTemplate.id("cook/ingredients"));
    /** Never counted, even when edible (e.g. a bucket of water from some mod that marks it edible). */
    public static final TagKey<Item> NEUTRAL = TagKey.create(Registries.ITEM, ModTemplate.id("cook/neutral"));

    /** Drinks, desserts and meat for the perks, besides what the item's name tells (a pack can add to these). */
    public static final TagKey<Item> DRINKS = TagKey.create(Registries.ITEM, ModTemplate.id("cook/drinks"));
    public static final TagKey<Item> DESSERTS = TagKey.create(Registries.ITEM, ModTemplate.id("cook/desserts"));
    public static final TagKey<Item> MEATS = TagKey.create(Registries.ITEM, ModTemplate.id("cook/meats"));

    public static final int[] STAR_CAP_LEVEL = {0, 1, 1, 15, 35};

    static final int[] FINE_TASTE = {0, 4, 8, 12, 16, 20};
    static final int[] GRANDMAS_RECIPE = {0, 5, 10};
    static final int[] DELICACIES = {0, 10, 20, 30};
    static final int TAVERN_KEYS = 15;
    static final int[] PANTRY = {0, 10, 20};
    static final int WHITE_TOQUE = 25;
    static final int SLOW_SIMMER = 50;
    static final int[] FROTHY_ALE = {0, 20, 40};
    static final int[] ROYAL_TABLE = {0, 15, 30};
    static final int[] HEROS_MEAL = {0, 15, 30};
    static final int[] TASTER = {0, 50, 100};
    static final int[] OLD_MEAD = {0, 25, 50};
    static final int EASTERN_SPICES = 10;
    static final int[] ENCHANTED_SAUCE = {0, 10, 20};
    static final int GRAND_COOK = 25;
    static final int HOSPITALITY = 15;
    static final int TAVERN_LEGEND = 25;
    static final int[] SHARP_BLADE = {0, 10, 20, 30};
    static final int[] TRAVELERS_FIRE = {0, 10, 20, 30};
    static final int PERFECT_SEAR = 25;
    static final int[] BIG_POT = {0, 15, 30, 45};
    static final int[] CLEAN_CAULDRON = {0, 10, 20};

    private static final Pattern DRINK = Pattern.compile(
        "(tea|juice|wine|ale|beer|mead|cider|coffee|espresso|cappuccino|soda|cocktail|liqueur|milk|smoothie|cocoa|lemonade|brew|punch|latte|tonic|nectar|kombucha|sake|vodka|whiskey|rum)");
    private static final Pattern DESSERT = Pattern.compile(
        "(cake|pie|cookie|lollipop|candies|marshmallow|caramel|tart|pudding|parfait|trifle|souffle|muffin|donut|doughnut|brownie|cupcake|pastry|candy|jelly|ice_cream|"
            + "chocolate|sweet|crumble|cobbler|strudel|macaron|waffle|pancake|crepe|fudge|meringue|eclair|cannoli|scone|churro)");
    private static final Pattern MEAT = Pattern.compile(
        "(beef|pork|chicken|mutton|rabbit|cod|salmon|fish|meat|steak|bacon|ham|sausage|mince|cutlet|fillet|shrimp|crab|squid|tentacle|duck|venison)");

    public enum Station { GRID, POT, OVEN, CAMPFIRE, BOARD, SKILLET }

    /** Stars and bonus of a dish, and how many products went into it. */
    public record Outcome(CropQuality stars, CookBonus bonus, int complexity, String cook) {
        public static final Outcome PLAIN = new Outcome(CropQuality.NONE, CookBonus.NONE, 0);

        public Outcome(CropQuality stars, CookBonus bonus, int complexity) {
            this(stars, bonus, complexity, "");
        }

        public ItemStack applyTo(ItemStack result) {
            if (result.isEmpty() || (stars == CropQuality.NONE && bonus.isEmpty()) || !isRatedResult(result)) {
                return result;
            }
            ItemStack copy = result.copy();
            CropQuality.writeToStack(copy, stars);
            CookBonus.write(copy, bonus);
            if (stars == CropQuality.FOUR_STARS && complexity <= 1) {
                // one ingredient turned into another: it keeps its stars, but not the ★★★★ buff (needs a real dish or the seal)
                FloraFareStars.markTransformed(copy);
            }
            if (!cook.isEmpty()) {
                // who cooked it, for the meal synergies of «Лицарський бенкет» and «Застільна пісня» (MealSynergy)
                net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA, copy,
                    t -> t.putString(MealSynergy.KEY, cook));
            }
            if (stars == CropQuality.FOUR_STARS && complexity >= 2) {
                // a legendary dish is won in the Seal of Legend; until then it is ★★★ awaiting it
                CookSeal.mark(copy);
            }
            return copy;
        }
    }

    /** The products of a dish: how many count, their stars together, the worst and the best. */
    public record Mix(int rated, int sum, int min, int max) {
    }

    private CookRules() {
    }

    public static boolean isCook(@Nullable Player player) {
        return player instanceof ServerPlayer sp && ProfessionXp.practises(sp, Profession.COOK);
    }

    /** Whether this product can carry stars (and so counts in a dish): food, drinks, ingredients, crops. */
    public static boolean isRated(ItemStack stack) {
        if (stack.isEmpty() || stack.is(NEUTRAL)) {
            return false;
        }
        return CropQuality.isGraded(stack) || stack.has(DataComponents.FOOD) || stack.is(INGREDIENTS)
            || stack.getUseAnimation() == UseAnim.DRINK
            || CropCatalog.itemTiers().containsKey(BuiltInRegistries.ITEM.getKey(stack.getItem()))
            || hasFloraFareBuff(stack);
    }

    private static final boolean FLORAFARE = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("florafare");

    /** Anything FloraFare gives a food buff for is food to the cook too (drinks of other mods often have no food data). */
    private static boolean hasFloraFareBuff(ItemStack stack) {
        return FLORAFARE && FloraFareStars.hasBuff(stack);
    }

    /** Whether a result of cooking takes stars: food, a product, or a dish you put on the table (cake, pie, feast). */
    public static boolean isRatedResult(ItemStack stack) {
        return isRated(stack) || isDishBlock(stack);
    }

    public static boolean isDishBlock(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem bi)) {
            return false;
        }
        String cls = bi.getBlock().getClass().getSimpleName();
        return bi.getBlock() instanceof CakeBlock || cls.contains("Feast") || cls.contains("Pie") || cls.contains("Cake")
            || cls.contains("CheeseWheel") || cls.contains("Pizza") || cls.contains("Fondue");
    }

    public static boolean isDrink(ItemStack stack) {
        return stack.is(DRINKS) || stack.getUseAnimation() == UseAnim.DRINK || DRINK.matcher(path(stack)).find();
    }

    public static boolean isDessert(ItemStack stack) {
        return stack.is(DESSERTS) || DESSERT.matcher(path(stack)).find();
    }

    public static boolean isMeat(ItemStack stack) {
        return stack.is(MEATS) || MEAT.matcher(path(stack)).find();
    }

    private static String path(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    /** The products among these inputs (one item of every stack: a recipe takes one from each slot). */
    public static Mix mix(List<ItemStack> inputs) {
        int rated = 0;
        int sum = 0;
        int min = CropQuality.MAX_STARS;
        int max = 0;
        for (ItemStack in : inputs) {
            if (!isRated(in)) {
                continue;
            }
            int s = CropQuality.readFromStack(in).level();
            rated++;
            sum += s;
            min = Math.min(min, s);
            max = Math.max(max, s);
        }
        return new Mix(rated, sum, rated == 0 ? 0 : min, max);
    }

    /** Average stars, rounded to the nearest; exactly a half rounds down (★★ + ★★★ → ★★). */
    public static int average(Mix mix) {
        if (mix.rated() == 0) {
            return 0;
        }
        return Math.max(0, Math.ceilDiv(2 * mix.sum() - mix.rated(), 2 * mix.rated()));
    }

    /** The highest stars a cook of this level can bring into a dish. */
    public static int maxStars(int cookLevel) {
        for (int s = CropQuality.MAX_STARS; s > 0; s--) {
            if (cookLevel >= STAR_CAP_LEVEL[s]) {
                return s;
            }
        }
        return 0;
    }

    /** The only product of a single-product recipe (sugar from cane…), or EMPTY. */
    @Nullable
    private static ItemStack single(List<ItemStack> inputs) {
        ItemStack only = null;
        for (ItemStack in : inputs) {
            if (isRated(in)) {
                if (only != null) {
                    return null;
                }
                only = in;
            }
        }
        return only;
    }

    /** One product turned into another: the stars (and bonus) stay. For anyone. */
    public static ItemStack carry(ItemStack from, ItemStack result) {
        if (from.isEmpty() || result.isEmpty() || !CropQuality.isGraded(from) || !isRatedResult(result)
            || CropQuality.isGraded(result)) {
            return result;
        }
        return new Outcome(CropQuality.readFromStack(from), CookBonus.read(from), 1).applyTo(result);
    }

    /**
     * Stars of a dish made of these inputs. {@code seed} makes the cook's chances the same every time the same dish is
     * looked at (the crafting result, a pot checking whether it can cook), so they cannot be re-rolled.
     */
    public static Outcome dish(@Nullable Player cook, List<ItemStack> inputs, ItemStack result, Station station, long seed) {
        Mix mix = mix(inputs);
        if (mix.rated() == 0 || result.isEmpty() || !isRatedResult(result)) {
            return Outcome.PLAIN;
        }
        ItemStack only = single(inputs);
        if (only != null) {
            return new Outcome(CropQuality.readFromStack(only), CookBonus.read(only), 1);
        }
        if (!isCook(cook)) {
            return new Outcome(CropQuality.NONE, CookBonus.NONE, mix.rated());
        }
        ServerPlayer sp = (ServerPlayer) cook;
        PlayerProfessions.Entry e = ProfessionService.get(sp).get(Profession.COOK);
        int s = average(mix);
        if (s == 0) {
            return new Outcome(CropQuality.NONE, CookBonus.NONE, mix.rated());
        }
        RandomSource r = RandomSource.create(seed);
        boolean drink = isDrink(result);
        if (r.nextInt(100) < at(FINE_TASTE, e.rank("fine_taste"))) {
            s++;
        }
        int palate = com.example.mod_template.alchemy.ProfessionEffects.level(sp,
            com.example.mod_template.alchemy.ProfessionEffects.CHEFS_PALATE);
        if (palate > 0 && r.nextInt(100) < 12 * palate) {
            s++;
        }
        if (isDessert(result) && r.nextInt(100) < at(DELICACIES, e.rank("delicacies"))) {
            s++;
        }
        if (drink && e.rank("tavern_keys") > 0 && r.nextInt(100) < TAVERN_KEYS) {
            s++;
        }
        // «Бабусин рецепт»: a chance to lift the dish to its best ingredient
        if (r.nextInt(100) < at(GRANDMAS_RECIPE, e.rank("grandmas_recipe"))) {
            s = Math.max(s, mix.max());
        }
        // Material ceiling, with no exception: perks lift a mixed dish toward its best ingredient's stars, never above,
        // and never above what the cook's level allows
        int ceiling = Math.min(mix.max(), Math.min(CropQuality.MAX_STARS, maxStars(e.level())));
        s = Math.min(s, ceiling);
        boolean master = false;
        // «Шедевр шефа»: once a day a dish surely reaches ★★★★, and like every legendary dish still wins them in the Seal of
        // Legend. The mark on the dish tells whoever takes it to count the day's use.
        if (e.rank("chefs_masterpiece") > 0 && ceiling >= CropQuality.MAX_STARS
            && HarvestDiary.of(sp).harvestsToday(HarvestDiary.gameDay(sp.server), MASTERPIECE_KEY) == 0) {
            master = s < CropQuality.MAX_STARS; // a dish that is ★★★★ by itself does not spend the day's use
            s = CropQuality.MAX_STARS;
        }
        CookBonus bonus = bonus(e, s, station, drink, r);
        boolean signs = e.rank(MealSynergy.KNIGHTS_BANQUET) > 0 || e.rank(MealSynergy.TABLE_SONG) > 0;
        return new Outcome(CropQuality.byLevel(s), master ? bonus.withMasterpiece() : bonus, mix.rated(),
            signs ? sp.getGameProfile().getName() : "");
    }

    public static final String MASTERPIECE_KEY = HarvestDiary.ONCE + "cook:masterpiece";

    /**
     * What the cook's perks add to a dish: only a stronger, longer or cleaner FloraFare buff — the cook gives no effects
     * of his own (docs/cook-plan.md).
     */
    private static CookBonus bonus(PlayerProfessions.Entry e, int s, Station station, boolean drink, RandomSource r) {
        boolean legend = e.rank("tavern_legend") > 0;
        boolean grand = s == 4 && e.rank("grand_cook") > 0;
        int dur = at(PANTRY, e.rank("pantry")) + (s >= 3 && e.rank("white_toque") > 0 ? WHITE_TOQUE : 0)
            + (station == Station.POT && e.rank("slow_simmer") > 0 ? SLOW_SIMMER : 0)
            + (drink ? at(OLD_MEAD, e.rank("old_mead")) : 0)
            + (s >= 2 && e.rank("hospitality") > 0 ? HOSPITALITY : 0)
            + (grand ? GRAND_COOK : 0);
        if (drink && legend && r.nextInt(100) < TAVERN_LEGEND) {
            dur += 100;
        }
        int pow = (drink ? at(FROTHY_ALE, e.rank("frothy_ale")) : 0) + (s == 4 ? at(ROYAL_TABLE, e.rank("royal_table")) : 0)
            + (s >= 3 && e.rank("eastern_spices") > 0 ? EASTERN_SPICES : 0)
            + (s >= 3 ? at(ENCHANTED_SAUCE, e.rank("enchanted_sauce")) : 0);
        int amp = r.nextInt(100) < at(HEROS_MEAL, e.rank("heros_meal")) ? 1 : 0;
        boolean clean = grand || r.nextInt(100) < at(TASTER, e.rank("taster")) || (drink && legend && s == 4);
        return new CookBonus(dur, pow, amp, 0, clean, false, 0, 0, 0, 0, false, false, false);
    }

    /** Perk chance in % (or bonus) for this rank, clamped to the table. */
    public static int at(int[] table, int rank) {
        return table[Math.max(0, Math.min(table.length - 1, rank))];
    }

    public static int rank(ServerPlayer cook, String perk) {
        return ProfessionService.get(cook).get(Profession.COOK).rank(perk);
    }

    /** Single-product bonuses may reach green. Premium grades require matching ingredients. */
    public static CropQuality perkQuality(CropQuality input) {
        return input == CropQuality.ONE_STAR ? CropQuality.TWO_STARS : input;
    }

    public static void upgrade(ItemStack stack) {
        CropQuality q = CropQuality.readFromStack(stack);
        if (q != perkQuality(q)) {
            CropQuality.writeToStack(stack, perkQuality(q));
        }
    }

    /**
     * Pays the cook for a dish (one craft, one pot batch, one take from an oven): the more products and the more stars,
     * the more; the same dish again and again the same day pays less ({@link HarvestDiary}).
     */
    public static void pay(ServerPlayer cook, String dishKey, int complexity, CropQuality stars) {
        if (!isCook(cook)) {
            return;
        }
        HarvestDiary diary = HarvestDiary.of(cook);
        long day = HarvestDiary.gameDay(cook.server);
        int tired = diary.record(day, "cook:" + dishKey);
        int diversity = HarvestDiary.diversityPercent(diary.cropsToday(day));
        int xp = HarvestDiary.apply(ProfessionXp.dish(complexity, stars.level()), tired, diversity, false);
        ProfessionXp.award(cook, Profession.COOK, xp);
        com.example.mod_template.profession.Deed.DISHES.done(cook);
    }

    /** «Ідеальне обсмаження»: meat and fish out of an oven may gain a star. */
    public static void sear(ServerPlayer cook, ItemStack stack) {
        if (isMeat(stack) && rank(cook, "perfect_sear") > 0 && cook.getRandom().nextInt(100) < PERFECT_SEAR) {
            upgrade(stack);
        }
    }

    /** A cook has taken starred food out of an oven: experience by its stars. */
    public static void ovenTaken(ServerPlayer cook, ItemStack stack) {
        pay(cook, key(stack) + ":oven", 0, CropQuality.readFromStack(stack));
    }

    /** A cook puts food on a campfire: «Вогнище мандрівника» may add a star to a starred product. */
    public static void campfirePlaced(ServerPlayer cook, ItemStack placed) {
        if (CropQuality.isGraded(placed) && cook.getRandom().nextInt(100) < at(TRAVELERS_FIRE, rank(cook, "travelers_fire"))) {
            upgrade(placed);
        }
    }

    /** A seed for a cook's chances on one dish: the same until the cook makes it (and the diary counts it). */
    public static long seed(ServerPlayer cook, String dishKey, long extra) {
        long day = HarvestDiary.gameDay(cook.server);
        int made = HarvestDiary.of(cook).harvestsToday(day, "cook:" + dishKey);
        return cook.getUUID().getMostSignificantBits() ^ cook.getUUID().getLeastSignificantBits() * 31
            ^ dishKey.hashCode() * 1_000_003L ^ day * 7919L ^ made * 104_729L ^ extra;
    }

    public static String key(ItemStack result) {
        return BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
    }
}

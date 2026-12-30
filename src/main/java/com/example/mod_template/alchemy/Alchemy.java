package com.example.mod_template.alchemy;

import com.example.mod_template.gather.GatherKind;
import com.example.mod_template.gather.Satchel;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.alchemy.PotionContents;
import net.ledok.potions_ld.items.PercentageHealItem;
import org.jetbrains.annotations.Nullable;

/**
 * The alchemist's rules in one place: perk ranks, which recipes open at which level, what quality a batch gets, and how
 * a brew is "baked" (its grade and the brewer's perks written into the potion).
 */
public final class Alchemy {

    /** Alchemy table recipes by level (every 5 levels a step, as the other professions). */
    public static final Map<String, Integer> LEVELS = new LinkedHashMap<>();

    static {
        level(0, "potions_ld:healing_potion_1", "mod_template:alchemy/night_vision");
        level(5, "mod_template:alchemy/swiftness");
        level(10, "mod_template:alchemy/water_breathing");
        level(15, "potions_ld:healing_potion_2");
        level(20, "mod_template:alchemy/fire_resistance");
        level(25, "mod_template:alchemy/poison_oil");
        level(30, "mod_template:alchemy/regeneration");
        level(35, "potions_ld:healing_potion_3");
        level(40, "mod_template:alchemy/strength");
        level(45, "mod_template:alchemy/fire_oil");
        level(50, "mod_template:alchemy/long_night_vision", "mod_template:alchemy/long_swiftness");
        level(55, "potions_ld:healing_potion_4", "mod_template:alchemy/weakness_oil");
        level(60, "mod_template:alchemy/long_water_breathing");
        level(65, "mod_template:alchemy/long_fire_resistance");
        level(70, "potions_ld:healing_potion_5");
        level(75, "mod_template:alchemy/long_regeneration", "mod_template:alchemy/frost_oil");
        level(80, "mod_template:alchemy/long_strength");
        level(85, "mod_template:alchemy/blessed_oil");
        // the oils on ether, and those of the RPG Series' chances
        level(20, "mod_template:alchemy/stone_oil");
        level(30, "mod_template:alchemy/wind_oil", "mod_template:alchemy/tide_oil");
        level(35, "mod_template:alchemy/hunter_oil");
        level(50, "mod_template:alchemy/arcane_oil", "mod_template:alchemy/blood_oil");
        level(60, "mod_template:alchemy/acid_oil");
        level(65, "mod_template:alchemy/thunder_oil");
        level(80, "mod_template:alchemy/leech_oil");
        level(90, "potions_ld:healing_potion_6");
        // the Loot n Explore drinks of the RPG Series (only when that mod is there: their recipes are conditional)
        level(5, "mod_template:alchemy/lne/apple_juice");
        level(10, "mod_template:alchemy/lne/sweet_berry_punch", "mod_template:alchemy/lne/orange_juice");
        level(15, "mod_template:alchemy/lne/watermelon_drink", "mod_template:alchemy/lne/cactus_juice");
        level(20, "mod_template:alchemy/lne/hot_chocolate", "mod_template:alchemy/lne/espresso");
        level(25, "mod_template:alchemy/lne/beet_rootbeer", "mod_template:alchemy/lne/malt_extract");
        level(30, "mod_template:alchemy/lne/mossflower_tea", "mod_template:alchemy/lne/blue_berry_punch");
        level(35, "mod_template:alchemy/lne/fruit_icewater", "mod_template:alchemy/lne/waldmeister");
        level(40, "mod_template:alchemy/lne/honey_met", "mod_template:alchemy/lne/vital_drink");
        level(45, "mod_template:alchemy/lne/holy_water", "mod_template:alchemy/lne/chorus_extract");
        level(50, "mod_template:alchemy/lne/enchanted_ale", "mod_template:alchemy/lne/inferno_chilli_oil");
        level(55, "mod_template:alchemy/lne/forrest_spirit", "mod_template:alchemy/lne/rivian_kriek");
        level(60, "mod_template:alchemy/lne/woodsnake_potion", "mod_template:alchemy/lne/svablods_brew", "mod_template:alchemy/lne/beauclair_white");
        level(65, "mod_template:alchemy/lne/the_unshakable", "mod_template:alchemy/lne/wizards_elixir");
        level(70, "mod_template:alchemy/lne/phantomstrike_tonic", "mod_template:alchemy/lne/butcher_of_blaviken");
        level(75, "mod_template:alchemy/lne/crusaders_rest");
        level(80, "mod_template:alchemy/lne/dettlaffs_blood", "mod_template:alchemy/lne/white_wolf");
        level(85, "mod_template:alchemy/lne/scarlet_essence");
        level(90, "mod_template:alchemy/lne/merlins_flask");
        // focused 1-buff profession potions & high-tier multi-buff Grand Elixirs (never at level 5 or 50!)
        level(10, "mod_template:alchemy/prof_smiths_precision");
        level(15, "mod_template:alchemy/prof_thermal_hold", "mod_template:alchemy/prof_craftsmen_insight");
        level(20, "mod_template:alchemy/prof_miners_focus");
        level(25, "mod_template:alchemy/prof_scorch_ward", "mod_template:alchemy/prof_herbalists_sight");
        level(30, "mod_template:alchemy/prof_harvest_blessing");
        level(35, "mod_template:alchemy/prof_miners_greed", "mod_template:alchemy/prof_jewelers_eye");
        level(40, "mod_template:alchemy/prof_chefs_palate");
        level(45, "mod_template:alchemy/prof_alchemists_clarity");
        level(65, "mod_template:alchemy/prof_grand_blacksmith");
        level(70, "mod_template:alchemy/prof_grand_gatherer");
        level(75, "mod_template:alchemy/prof_grand_artisan");
        // the bases a brew is boiled in instead of water
        level(15, "mod_template:alchemy/honey_base");
        level(25, "mod_template:alchemy/resin_base");
        level(40, "mod_template:alchemy/wine_base");
        level(55, "mod_template:alchemy/spirit_base");
        level(70, "mod_template:alchemy/dew_base");
    }

    private static void level(int level, String... ids) {
        for (String id : ids) {
            LEVELS.put(id, level);
        }
    }

    private Alchemy() {
    }

    // ---------------------------------------------------------------- perks and levels

    public static int rank(@Nullable Player player, String perk) {
        if (!(player instanceof ServerPlayer sp) || ProfessionXp.isMachine(sp)) {
            return 0;
        }
        var data = ProfessionService.get(sp);
        return data.isChosen(Profession.ALCHEMIST) ? data.get(Profession.ALCHEMIST).rank(perk) : 0;
    }

    public static boolean practises(Player player) {
        return player.getAbilities().instabuild
            || player instanceof ServerPlayer sp && ProfessionXp.practises(sp, Profession.ALCHEMIST);
    }

    /** Alchemist level (creative: everything open). */
    public static int level(@Nullable Player player) {
        return Unlocks.effectiveLevel(player, Profession.ALCHEMIST);
    }

    /** The alchemist level a table recipe needs; recipes not listed (other mods') are open to all. */
    public static int recipeLevel(ResourceLocation id) {
        Integer own = LEVELS.get(id.toString());
        if (own != null) {
            return own;
        }
        if (VanillaBrews.is(id)) {
            return brewLevel(id.getPath());
        }
        var formula = com.example.mod_template.alchemy.formula.Formula.of(id);
        if (formula != null) {
            return formula.level();
        }
        return 0;
    }

    /**
     * The level of a brewing stand mix at the table ({@code brewing/<container>/<potion>/<ingredient>}): plain mixes
     * are open to all; splash opens at 10, lingering at 20; a long potion with the level of the table's own long recipe
     * (else 10), a strong one at 20.
     */
    static int brewLevel(String path) {
        String[] part = path.split("/");
        if (part.length < 4) {
            return 0;
        }
        int level = 0;
        if (part[1].equals("lingering_potion") || part[3].equals("dragon_breath")) {
            level = 20;
        } else if (part[1].equals("splash_potion") || part[3].equals("gunpowder")) {
            level = 10;
        }
        if (part[3].equals("redstone") || part[3].equals("redstone_dust")) {
            Integer own = LEVELS.get("mod_template:alchemy/long_" + part[2]);
            level = Math.max(level, own != null ? own : 10);
        } else if (part[3].equals("glowstone_dust")) {
            level = Math.max(level, 20);
        }
        return level;
    }

    /** What a crafting game's grade 0..3 does to the experience of the work: ×0.6 / 0.8 / 1 / 1.2. */
    public static float gradeShare(int grade) {
        return 0.6f + 0.2f * Math.max(0, Math.min(3, grade));
    }

    /**
     * Experience for stirring a batch, by the level its recipe opens at: 20 for the first brews, 1559 for a level 90 one
     * (level 100 is about six thousand brews, each of the best recipe open).
     */
    public static int brewXp(int recipeLevel, int grade) {
        return Math.round((20f + 0.19f * recipeLevel * recipeLevel) * gradeShare(grade));
    }

    /**
     * The lowest level of the table's own recipes that brew this drink (the same item with the same effects); 0 when none
     * does. Plain brewing stand mixes are left out: without a gathered ingredient they never come out clear.
     */
    public static int levelOf(net.minecraft.world.level.Level level, ItemStack drink) {
        var formula = com.example.mod_template.alchemy.formula.ElixirItem.formula(drink);
        if (formula != null) {
            return formula.level();
        }
        int best = -1;
        for (var holder : level.getRecipeManager().getAllRecipesFor(net.ledok.potions_ld.recipe.PotionBrewingRecipeType.INSTANCE)) {
            ItemStack made = holder.value().getResultItem(level.registryAccess());
            if (LEVELS.containsKey(holder.id().toString()) && made.is(drink.getItem()) && effects(made).equals(effects(drink))) {
                int l = recipeLevel(holder.id());
                best = best < 0 ? l : Math.min(best, l);
            }
        }
        return Math.max(0, best);
    }

    private static java.util.Set<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> effects(ItemStack stack) {
        java.util.Set<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> out = new java.util.HashSet<>();
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc != null) {
            pc.getAllEffects().forEach(e -> out.add(e.getEffect()));
        }
        return out;
    }

    public static int openingAt(int level) {
        int n = 0;
        for (Map.Entry<String, Integer> e : LEVELS.entrySet()) {
            n += e.getValue() == level && level > 0 && present(e.getKey()) ? 1 : 0;
        }
        for (var e : com.example.mod_template.alchemy.ether.Ether.values()) {
            n += com.example.mod_template.alchemy.ether.EtherContent.level(e) == level ? 1 : 0;
        }
        for (var c : com.example.mod_template.alchemy.formula.Catalyst.present()) {
            n += c.level() == level ? 1 : 0;
        }
        return n;
    }

    /** A Loot n Explore drink opens only where that mod (and that drink) is there. */
    private static boolean present(String recipe) {
        int at = recipe.indexOf("/lne/");
        return at < 0 || net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(
            ResourceLocation.fromNamespaceAndPath("loot_n_explore", recipe.substring(at + 5)));
    }

    // ---------------------------------------------------------------- ingredients

    /** A gathered ingredient (an herb, resin, reed, a powder) carries a quality that goes into the brew. */
    public static boolean qualityIngredient(ItemStack stack) {
        return !stack.isEmpty() && (Satchel.fits(stack) || AlchemyContent.isPowder(stack.getItem())
            || com.example.mod_template.alchemy.ether.EtherContent.etherOf(stack) != null);
    }

    /**
     * The quality of a batch from what it used up: the average of its gathered ingredients (each counted as many times
     * as it was used), rounded; plain when none was gathered.
     */
    public static int batchQuality(List<ItemStack> used) {
        int sum = 0;
        int n = 0;
        for (ItemStack s : used) {
            if (qualityIngredient(s)) {
                int q = HerbQuality.readFromStack(s).level();
                sum += q * s.getCount();
                n += s.getCount();
            }
        }
        return n == 0 ? 1 : Math.max(0, Math.min(3, Math.round((float) sum / n)));
    }

    /** The powder a gathered plant grinds into, or null (vitality herbs go whole into healing potions). */
    @Nullable
    public static GatherKind grindKind(ItemStack stack) {
        if (stack.isEmpty() || AlchemyContent.isPowder(stack.getItem())) {
            return null;
        }
        for (GatherKind kind : GatherKind.values()) {
            if (kind == GatherKind.VITALITY) {
                continue;
            }
            for (int t = 0; t < kind.tiers(); t++) {
                if (kind.drop(t) == stack.getItem()) {
                    return kind;
                }
            }
        }
        return null;
    }

    public static int grindTier(ItemStack stack) {
        GatherKind kind = grindKind(stack);
        if (kind != null) {
            for (int t = 0; t < kind.tiers(); t++) {
                if (kind.drop(t) == stack.getItem()) {
                    return t;
                }
            }
        }
        return 0;
    }

    /** One quality step up with a chance, as the drying rack does. */
    public static int step(int quality, int grade, RandomSource random) {
        if (grade >= 3 || grade == 2 && random.nextBoolean()) {
            return Math.min(3, quality + 1);
        }
        return quality;
    }

    // ---------------------------------------------------------------- essences

    /** Duration bonus (percent) of a gathered essence by plant tier I..IV (V counts as IV). */
    public static final int[] ESSENCE_PERCENT = {10, 13, 16, 20};

    /** The tier (0..3) of a gatherer's essence, or -1 when the stack is none. Vitality seeds are not essences. */
    public static int essenceTier(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        for (GatherKind kind : GatherKind.values()) {
            if (kind == GatherKind.VITALITY) {
                continue;
            }
            for (int t = 0; t < kind.tiers(); t++) {
                if (kind.extra(t) == stack.getItem()) {
                    return Math.min(3, t);
                }
            }
        }
        return -1;
    }

    public static int essencePercent(int tier) {
        return tier < 0 ? 0 : ESSENCE_PERCENT[Math.min(3, tier)];
    }

    /**
     * An essence from the brew: the potion lasts longer (a healing potion heals more, another mod's drink gives its
     * effect longer, a weapon oil's effect lasts longer on what it strikes) by {@link #essencePercent}. It never touches
     * the grade, which the powders cap.
     */
    public static void applyEssence(ItemStack stack, int tier) {
        int pct = essencePercent(tier);
        if (pct <= 0) {
            return;
        }
        float k = 1f + pct / 100f;
        if (stack.getItem() instanceof WeaponOil) {
            // the oil reads its essence when it coats a blade (WeaponOil.effectTicks)
        } else if (stack.getItem() instanceof PercentageHealItem) {
            PotionGrade.setPotency(stack, PotionGrade.potency(stack) * k);
        } else if (!stack.has(DataComponents.POTION_CONTENTS)) {
            float time = PotionGrade.drinkTime(stack) * k;
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putFloat(PotionGrade.DRINK_TIME, time));
        } else {
            rewrite(stack, k, 0);
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(PotionGrade.ESSENCE, pct));
    }

    // ---------------------------------------------------------------- brewing

    /** The brewer's perks as they were when they stirred, kept with the batch. */
    public record Brewer(int sense, int seal, int strong, int twice, int spring, int medic, int journal, boolean stone) {
        public static final Brewer NONE = new Brewer(0, 0, 0, 0, 0, 0, 0, false);

        public static Brewer of(ServerPlayer player) {
            // Alchemist's Clarity lowers boil-over risk by 10% per tier (equivalent to 2 ranks of ingredient_sense).
            int claritySense = 2 * ProfessionEffects.level(player, ProfessionEffects.ALCHEMISTS_CLARITY);
            return new Brewer(rank(player, "ingredient_sense") + claritySense, rank(player, "brewer_seal"),
                rank(player, "strong_brew"), rank(player, "double_brew"), rank(player, "healing_spring"),
                rank(player, "field_medic"), rank(player, "alchemy_journal"), AlchemyContent.carriesStone(player));
        }

        public int[] pack() {
            return new int[]{sense, seal, strong, twice, spring, medic, journal, stone ? 1 : 0};
        }

        public static Brewer unpack(int[] a) {
            if (a.length < 8) {
                return NONE;
            }
            return new Brewer(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7] != 0);
        }
    }

    /**
     * The grade of a finished batch (strictly capped by ingredient quality {@code base}, never inventing higher tiers):
     * not stirred → at most plain; good/perfect stir ({@code >= 2}) preserves full ingredient grade {@code base};
     * weak stir ({@code 1}) risks boil-over ({@code -1}, reduced by «Чуття інгредієнтів» and prevented by the
     * Philosopher's Stone); spoiled stir ({@code 0}) drops {@code -1}.
     */
    public static PotionGrade batchGrade(int base, int stir, Brewer brewer, RandomSource random) {
        if (stir < 0) {
            return PotionGrade.of(Math.min(base, 1));
        }
        int q = base;
        if (stir == 0) {
            q--;
        } else if (stir == 1 && !brewer.stone() && random.nextInt(100) < Math.max(0, 25 - 5 * brewer.sense())) {
            q--;
        }
        return PotionGrade.of(Math.max(0, Math.min(base, q)));
    }

    /**
     * Writes the brew into a finished potion: its grade (its stars, plain included), and the brewer's perks. A vanilla
     * potion gets its effects written out (longer by grade and «Печать Зіллєвара», a level stronger with «Міцний
     * настій»), keeping its name and colour; a healing potion of Potions_LD gets its heal strength («Цілюще джерело») and
     * «Польовий лікар»; a weapon oil only its grade, which sets how strong and how long it works.
     */
    public static void bake(ItemStack stack, PotionGrade grade, Brewer brewer, RandomSource random) {
        float duration = grade.duration() * (1f + 0.15f * brewer.seal());
        // «Міцне варіння» works only with a clear or perfect batch, and never more than one level over the recipe
        int amp = brewer.strong() > 0 && grade.level() >= PotionGrade.CLEAR.level() && random.nextInt(100) < 10 * brewer.strong() ? 1 : 0;
        if (stack.getItem() instanceof WeaponOil) {
            // an oil is not drunk: its grade is all it carries
        } else if (stack.getItem() instanceof com.example.mod_template.alchemy.formula.ElixirItem) {
            com.example.mod_template.alchemy.formula.ElixirItem.bake(stack, grade, duration, amp);
        } else if (stack.getItem() instanceof PercentageHealItem) {
            PotionGrade.setPotency(stack, PotionGrade.brewPotency(grade.heal(), brewer.spring(), brewer.medic()));
            if (brewer.medic() > 0) {
                PotionGrade.flag(stack, PotionGrade.CLEANSE);
            }
        } else if (!stack.has(DataComponents.POTION_CONTENTS)) {
            // a drink of another mod (Loot n Explore): it gives its own effect, longer and stronger by the brew
            float time = duration;
            int strong = amp;
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
                t.putFloat(PotionGrade.DRINK_TIME, time);
                if (strong > 0) {
                    t.putInt(PotionGrade.DRINK_AMP, strong);
                    t.putBoolean(PotionGrade.AMP_BOOST, true);
                }
            });
        } else {
            rewrite(stack, duration, amp);
        }
        PotionGrade.write(stack, grade);
    }

    /**
     * Writes a potion's effects out as its own: durations × {@code duration}, levels + {@code amp}. A potion is raised
     * at most one level over its recipe in all: once it carries {@link PotionGrade#AMP_BOOST} a further {@code amp} is dropped.
     */
    public static void rewrite(ItemStack stack, float duration, int amp) {
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc == null || !pc.hasEffects()) {
            return;
        }
        if (amp > 0) {
            if (PotionGrade.ampBoosted(stack)) {
                amp = 0;
            } else {
                PotionGrade.flag(stack, PotionGrade.AMP_BOOST);
            }
        }
        List<MobEffectInstance> out = new ArrayList<>();
        for (MobEffectInstance e : pc.getAllEffects()) {
            boolean instant = e.getEffect().value().isInstantenous();
            int d = instant || e.isInfiniteDuration() ? e.getDuration() : Math.max(20, Math.round(e.getDuration() * duration));
            int a = Math.min(4, e.getAmplifier() + amp);
            out.add(new MobEffectInstance(e.getEffect(), d, a, e.isAmbient(), e.isVisible(), e.showIcon()));
        }
        if (!stack.has(DataComponents.ITEM_NAME) && !stack.has(DataComponents.CUSTOM_NAME)) {
            Component name = stack.getHoverName();
            stack.set(DataComponents.ITEM_NAME, name);
        }
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(pc.getColor()), out));
    }

    /**
     * Another mod's drink made a level stronger (a concentrate of it): it gives its effects one level up when drunk, at
     * most one level over the recipe in all (as {@link #rewrite} keeps a potion).
     */
    public static void raiseDrink(ItemStack stack) {
        if (stack.has(DataComponents.POTION_CONTENTS) || stack.getItem() instanceof WeaponOil
            || stack.getItem() instanceof PercentageHealItem || PotionGrade.ampBoosted(stack) || PotionGrade.drinkAmp(stack) > 0) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            t.putInt(PotionGrade.DRINK_AMP, 1);
            t.putBoolean(PotionGrade.AMP_BOOST, true);
        });
    }

    // ---------------------------------------------------------------- perks used while playing

    /** «Пояс алхіміка»: potions drink twice / four times as fast. */
    public static int quickUse(@Nullable LivingEntity entity, int ticks) {
        int r = entity instanceof Player p ? rank(p, "quick_belt") : 0;
        return r <= 0 ? ticks : Math.max(4, ticks >> r);
    }

    /** «Чиста колба»: 5/10/15% chance a drunk potion is not used up. */
    public static boolean cleanFlask(@Nullable LivingEntity entity) {
        int r = entity instanceof Player p ? rank(p, "clean_flask") : 0;
        return r > 0 && entity.getRandom().nextInt(100) < 5 * r;
    }

    /** «Розпилювач»: splash potions thrown by the alchemist reach half as far again. */
    public static double sprayReach(@Nullable Entity owner) {
        return owner instanceof Player p && rank(p, "sprayer") > 0 ? 1.5 : 1.0;
    }
}

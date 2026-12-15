package com.example.mod_template.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jetbrains.annotations.Nullable;

/**
 * The life of a forged piece: the materials laid on the anvil become a {@link ForgeBlankItem blank} ("заготовка"),
 * the blank is heated in the hearth and beaten on the anvil strike by strike, the last strike turns it into the hot
 * weapon or armour piece, and the quench in water settles its quality.
 *
 * <p>When the last step is struck, the forging's grade rolls the outcome ({@link #roll}): the piece's level, from the
 * maker's own level −3 to +10, and its stars ★–★★★★, both the likelier the better the game went. The materials cap the
 * stars (starred metal from the miner raises the cap, plain metal stops at ★★★); a roll of ★★★★ is legendary and
 * must be won in the {@link LegendFinale Seal of Legend} on the anvil, or it stays ★★★; a piece left to cool in the
 * air instead of quenched loses a star. Only a blacksmith forges stars; anyone else forges a rough piece without stars.
 * The stars add strength on top of the level: ★ +3 %, ★★ +10 %, ★★★ +17 %, ★★★★ +30 %, rough −5 %. They scale attack
 * damage, armour, spell power and the like, never attack speed.
 */
public final class ForgeWork {

    public static final String KEY = "mod_template_forge";
    /** Below this a quench no longer hardens the piece. */
    public static final float QUENCH_MIN_C = 450.0f;
    /** Marks a piece forged by a non-blacksmith: no stars, weaker than a plain levelled piece. */
    public static final String ROUGH_KEY = "mod_template_rough";
    /** The piece's level against the maker's: from this far below... */
    public static final int LEVEL_BELOW = 5;
    /** ...to this far above. */
    public static final int LEVEL_ABOVE = 10;
    /** The Seal of Legend: not played, waiting, won, lost. */
    public static final int LEGEND_NONE = 0;
    public static final int LEGEND_PENDING = 1;
    public static final int LEGEND_WON = 2;
    public static final int LEGEND_LOST = 3;

    private ForgeWork() {
    }

    /** A blank in progress, or a finished piece waiting for its quench. */
    public record Work(ResourceLocation recipe, Item metal, int strikes, int done, float accuracy, float material,
                       boolean smith, @Nullable CompoundTag base) {
        public float averageAccuracy() {
            return done == 0 ? 0 : accuracy / done;
        }
    }

    @Nullable
    public static Work read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag t = data.copyTag().getCompound(KEY);
        return new Work(ResourceLocation.parse(t.getString("recipe")), BuiltInRegistries.ITEM.get(ResourceLocation.parse(t.getString("metal"))),
            t.getInt("strikes"), t.getInt("done"), t.getFloat("acc"), t.getFloat("mat"), t.getBoolean("smith"),
            t.contains("base", Tag.TAG_COMPOUND) ? t.getCompound("base") : null);
    }

    private static void write(ItemStack stack, Work w) {
        CompoundTag t = new CompoundTag();
        t.putString("recipe", w.recipe().toString());
        t.putString("metal", BuiltInRegistries.ITEM.getKey(w.metal()).toString());
        t.putInt("strikes", w.strikes());
        t.putInt("done", w.done());
        t.putFloat("acc", w.accuracy());
        t.putFloat("mat", w.material());
        t.putBoolean("smith", w.smith());
        if (w.base() != null) {
            t.put("base", w.base());
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, t));
    }

    public static boolean isBlank(ItemStack stack) {
        return stack.is(ModItems.FORGE_BLANK) && read(stack) != null;
    }

    /** A piece that has been forged and not yet settled (quenched or cooled). */
    public static boolean isUnsettled(ItemStack stack) {
        return !stack.is(ModItems.FORGE_BLANK) && read(stack) != null;
    }

    @Nullable
    public static ForgingRecipe recipeOf(Work w, ForgingRecipes.Book book) {
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        return book.forResult(result);
    }

    /** The materials taken off the anvil become one blank. */
    public static ItemStack makeBlank(ForgingRecipe recipe, List<ItemStack> taken, boolean smith, HolderLookup.Provider registries) {
        float stars = 0;
        int counted = 0;
        float oreStars = 0;
        int ores = 0;
        ForgingRecipe.Part ore = recipe.orePart();
        CompoundTag base = null;
        for (ItemStack m : taken) {
            if (recipe.base() != null && m.is(recipe.base()) && base == null) {
                base = (CompoundTag) m.save(registries);
                continue;
            }
            if (m.is(recipe.metal())) {
                stars += Alloys.starsOf(m) * m.getCount();
                counted += m.getCount();
            } else if (ore != null && ore.test(m)) {
                oreStars += Alloys.starsOf(m) * m.getCount();
                ores += m.getCount();
            }
        }
        if (ores > 0) {
            // the miner's ore beaten in with the metal: it weighs more in the stars than the plain metal
            float metalAvg = counted == 0 ? 2.0f : stars / counted;
            stars = Alloys.blend(metalAvg, oreStars / ores);
            counted = 1;
        }
        ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
        write(blank, new Work(BuiltInRegistries.ITEM.getKey(recipe.result()), recipe.metal(), recipe.strikes(), 0, 0,
            counted == 0 ? 2.0f : stars / counted, smith, base));
        return blank;
    }

    /**
     * One worked step of the forging game (a mark struck or let pass, a tempering pass) with its grade 0..1. The blank
     * stays a blank: after the last step it is a forged blade, still metal, that becomes the piece only in the quench
     * ({@link #finish}).
     */
    public static ItemStack strike(ItemStack blank, float accuracy, ForgingRecipes.Book book, HolderLookup.Provider registries, long now) {
        Work w = read(blank);
        if (w == null || w.done() >= w.strikes()) {
            return blank;
        }
        write(blank, new Work(w.recipe(), w.metal(), w.strikes(), w.done() + 1, w.accuracy() + Math.max(0, Math.min(1, accuracy)),
            w.material(), w.smith(), w.base()));
        return blank;
    }

    /** A blank whose forging is done: a blade of metal waiting for its quench. */
    public static boolean isForged(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        return w != null && w.done() >= w.strikes() && !workTag(stack).getBoolean("bare");
    }

    /**
     * A blade that is forged and settled (quenched or cooled in the air), its stars decided, waiting cold on the anvil
     * for its fittings: the haft or grip, the wrap and straps, the stones, the trophy. Nothing of that goes in the fire.
     */
    public static boolean isBare(ItemStack stack) {
        return isBlank(stack) && workTag(stack).getBoolean("bare");
    }

    /** How many of a fitting (by its part key) are on the bare blade. */
    public static int fitted(ItemStack bare, String key) {
        return workTag(bare).getCompound("fitted").getInt(key);
    }

    /** Puts {@code n} of a fitting on the bare blade. */
    public static void fit(ItemStack bare, String key, int n) {
        editWork(bare, t -> {
            CompoundTag f = t.getCompound("fitted");
            f.putInt(key, f.getInt(key) + n);
            t.put("fitted", f);
        });
    }

    // ---------------------------------------------------------------- seating («Насадка»)

    /**
     * The stages of a smith's piece: its stars give their strength a third at a time. The forging and the quench give the
     * first third, the seating of the fittings up to a second ({@code seat}, 0..1), and the first sharpening (a weapon) or
     * oiling (the rest) up to the last ({@code finish}, 0..1).
     */
    public static final String STAGE_KEY = "mod_template_stage";

    /**
     * A fitting just put on by a smith sits loose until a hammer blow drives it home: {@code n} units of it, of the grip
     * or of the rest, put on by {@code by} at {@code time}.
     */
    public static void loosen(ItemStack bare, int n, boolean grip, java.util.UUID by, long time) {
        editWork(bare, t -> {
            CompoundTag l = new CompoundTag();
            l.putInt("n", n);
            l.putBoolean("grip", grip);
            l.putUUID("by", by);
            l.putLong("at", time);
            t.put("loose", l);
        });
    }

    /** The loose fitting on the bare blade: n, grip, by, at; or null when none waits to be seated. */
    @Nullable
    public static CompoundTag loose(ItemStack bare) {
        CompoundTag t = workTag(bare);
        return t.contains("loose") ? t.getCompound("loose") : null;
    }

    /** The loose fitting is driven home with this grade: 1 loose, 2 snug, 3 tight. */
    public static void seat(ItemStack bare, int grade) {
        editWork(bare, t -> {
            CompoundTag l = t.getCompound("loose");
            int n = Math.max(1, l.getInt("n"));
            t.remove("loose");
            t.putInt("seat_sum", t.getInt("seat_sum") + Math.max(1, Math.min(3, grade)) * n);
            t.putInt("seat_n", t.getInt("seat_n") + n);
        });
    }

    /** How tight the fittings were seated, 0 (all loose) .. 1 (all tight): the seating's share of its third. */
    public static float seatShare(ItemStack bare) {
        CompoundTag t = workTag(bare);
        int n = t.getInt("seat_n");
        if (n <= 0) {
            return 0f;
        }
        float avg = t.getInt("seat_sum") / (float) n;
        return Math.round(Mth.clamp((avg - 1f) / 2f, 0f, 1f) * 100f) / 100f;
    }

    /** The stages of a piece: {stars, seat, finish}, or null for a piece not made in stages. */
    @Nullable
    public static CompoundTag stage(ItemStack piece) {
        CustomData d = piece.get(DataComponents.CUSTOM_DATA);
        if (d == null) {
            return null;
        }
        CompoundTag t = d.copyTag();
        return t.contains(STAGE_KEY) ? t.getCompound(STAGE_KEY) : null;
    }

    /** How much of its stars' strength a piece has: a third for the forging, the rest from seating and finishing. */
    public static float share(float seat, float finish) {
        return (1f + seat + finish) / 3f;
    }

    /** The strength its stars give at this share of the stages. */
    public static double staged(int stars, float share) {
        double m = multiplier(stars);
        return stars <= 0 ? m : 1 + (m - 1) * share;
    }

    /** Whether the piece's last stage is the sharpening (a weapon) or the oiling (armour, shields, the rest). */
    public static boolean finishedBySharpening(ItemStack piece) {
        return SmithWorld.weapon(piece);
    }

    /**
     * The last stage, done at this grade (1..3): the first sharpening of a weapon or oiling of the rest sets the last third
     * of its stars for good (a better grade later raises it). Returns the share gained, 0 if nothing changed.
     */
    public static float finishStage(ItemStack piece, int grade) {
        CompoundTag st = stage(piece);
        if (st == null || grade <= 0) {
            return 0f;
        }
        float was = st.getFloat("finish");
        float now = Mth.clamp(grade / 3f, 0f, 1f);
        if (now <= was + 1e-4f) {
            return 0f;
        }
        int stars = st.getInt("stars");
        float seat = st.getFloat("seat");
        double k = staged(stars, share(seat, now)) / staged(stars, share(seat, was));
        rescaleOwn(piece, k);
        st.putFloat("finish", now);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, t -> t.put(STAGE_KEY, st));
        return now - was;
    }

    /** The fittings the bare blade still lacks, with the counts missing. */
    public static List<ForgingRecipe.Part> missingFittings(ItemStack bare, ForgingRecipes.Book book) {
        List<ForgingRecipe.Part> out = new java.util.ArrayList<>();
        Work w = read(bare);
        ForgingRecipe r = w == null ? null : recipeOf(w, book);
        if (r == null) {
            return out;
        }
        for (ForgingRecipe.Part p : book.fittings(r)) {
            int need = p.count() - fitted(bare, p.key());
            if (need > 0) {
                out.add(new ForgingRecipe.Part(p.ingredient(), need, p.key()));
            }
        }
        return out;
    }

    /**
     * How far the fitting has come, in units: {grip fitted, grip needed, stones and the rest fitted, needed}. The grip
     * is wood, leather, string, bone and fur ({@link ForgingRecipe#GRIPS}); the rest is set in the metal.
     */
    public static int[] fittedUnits(ItemStack bare, ForgingRecipes.Book book) {
        int[] u = new int[4];
        Work w = read(bare);
        ForgingRecipe r = w == null ? null : recipeOf(w, book);
        if (r == null) {
            return u;
        }
        for (ForgingRecipe.Part p : book.fittings(r)) {
            int k = p.grip() ? 0 : 2;
            u[k] += Math.min(p.count(), fitted(bare, p.key()));
            u[k + 1] += p.count();
        }
        return u;
    }

    /**
     * The forged blade is settled: quenched in water while hot, or left to cool in the air (one star less). A piece with
     * fittings stays a {@link #isBare bare blade} until they are on; then (or at once, for a piece of metal alone) it
     * becomes the piece. The tongs never hold a finished weapon.
     */
    public static ItemStack finish(ItemStack blade, boolean quenched, HolderLookup.Provider registries) {
        Work w = read(blade);
        if (w == null) {
            return blade;
        }
        ForgingRecipe recipe = recipeOf(w, ForgingRecipes.SERVER);
        if (isBare(blade)) {
            // the last fitting is on: how it was settled was decided at the quench
            quenched = workTag(blade).getBoolean("quenched_out");
        } else if (recipe != null && !ForgingRecipes.SERVER.fittings(recipe).isEmpty()) {
            // quenched (or cooled) it is still bare metal: the grip, the stones and the rest are fitted cold, on the anvil
            boolean q = quenched;
            editWork(blade, t -> {
                t.putBoolean("bare", true);
                t.putBoolean("quenched_out", q);
            });
            ForgeMetalLogic.clearStackTemperature(blade);
            return blade;
        }
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        // a piece with fittings seats them; one of bare metal has nothing to seat and takes that third whole
        float seat = isBare(blade) ? seatShare(blade) : 1f;
        ItemStack piece;
        if (w.base() != null) {
            // forged up from the earlier piece: it keeps its enchantments, name and the like, as on a smithing table
            ItemStack old = ItemStack.parseOptional(registries, w.base());
            piece = old.transmuteCopy(result, 1);
            // the new piece's own stats, not the old piece's (which its stars may have raised)
            piece.set(DataComponents.ATTRIBUTE_MODIFIERS, SmithPerks.modifiers(new ItemStack(result)));
            CropQuality.writeToStack(piece, CropQuality.NONE);
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> {
                tag.remove(ROUGH_KEY);
                tag.remove(STAGE_KEY);
            });
        } else {
            piece = new ItemStack(result);
        }
        // first the rolled level (an upgrade gets the higher of its old level and the new one)...
        int level = outcomeLevel(blade);
        if (w.base() != null) {
            level = Math.max(level, com.example.mod_template.compat.ItemLevels.levelOf(piece));
            com.example.mod_template.compat.ItemLevels.clear(piece);
        }
        com.example.mod_template.compat.ItemLevels.apply(piece, level);
        // ...then the stars add their strength on top of it
        applyStaged(piece, w.smith() ? Math.max(1, outcomeStars(blade, w) - (quenched ? 0 : 1)) : 0, seat);
        // ...and last the maker's perks stamped on the blank, and their name
        SmithPerks.bake(blade, piece, quenched, legend(blade) == LEGEND_WON, net.minecraft.util.RandomSource.create());
        com.example.mod_template.craft.Maker.sign(piece, workTag(blade).getString("maker_name"));
        return piece;
    }

    /** Notes on the blank the level of who forged it, for the finished piece. */
    public static void stampMaker(ItemStack blank, int level) {
        if (read(blank) != null && level > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, blank, tag -> {
                net.minecraft.nbt.CompoundTag work = tag.getCompound(KEY);
                work.putInt("maker_level", level);
                tag.put(KEY, work);
            });
        }
    }

    /** The level of who forged the blank, 0 if not noted. */
    public static int makerLevel(ItemStack blank) {
        return workTag(blank).getInt("maker_level");
    }

    private static CompoundTag workTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag().getCompound(KEY);
    }

    private static void editWork(ItemStack stack, java.util.function.Consumer<CompoundTag> edit) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag work = tag.getCompound(KEY);
            edit.accept(work);
            tag.put(KEY, work);
        });
    }

    /**
     * Rolls what the forged blade becomes, once its last step is struck: its level against the maker's ({@code makerLevel},
     * 0 for none: no level) and its stars. Both depend on the game's grade: a flawless game makes +10 levels and the
     * best stars the metal allows, a spoiled one −5 and ★. A roll of ★★★★ waits for the Seal of Legend.
     */
    public static void roll(ItemStack forged, int makerLevel, net.minecraft.util.RandomSource random) {
        roll(forged, makerLevel, "", random);
    }

    /** As {@link #roll(ItemStack, int, net.minecraft.util.RandomSource)}, noting who forged it for the finished piece. */
    public static void roll(ItemStack forged, int makerLevel, String makerName, net.minecraft.util.RandomSource random) {
        Work w = read(forged);
        if (w == null) {
            return;
        }
        float p = w.averageAccuracy();
        int offset = rollOffset(p, random.nextGaussian());
        int level = makerLevel <= 0 ? 0
            : Math.max(1, Math.min(com.example.mod_template.compat.ItemLevels.CAP, makerLevel + offset));
        int stars = w.smith() ? rollStars(p, starCap(w), random.nextGaussian()) : 0;
        editWork(forged, t -> {
            t.putInt("maker_level", makerLevel);
            if (!makerName.isEmpty()) {
                t.putString("maker_name", makerName);
            }
            t.putInt("level_out", level);
            t.putInt("stars_out", stars);
            t.putInt("legend", stars >= 4 ? LEGEND_PENDING : LEGEND_NONE);
        });
    }

    /**
     * The level against the maker's for a game graded {@code p} (0..1) and a normal deviate {@code g}: around
     * −5 + 15·p², spread wider the worse the game, within −5..+10.
     */
    public static int rollOffset(float p, double g) {
        double q = Math.max(0, Math.min(1, p));
        double mean = -LEVEL_BELOW + (LEVEL_BELOW + LEVEL_ABOVE) * q * q;
        double spread = 0.6 + 1.4 * (1 - q);
        return (int) Math.max(-LEVEL_BELOW, Math.min(LEVEL_ABOVE, Math.round(mean + g * spread)));
    }

    /** The stars for a game graded {@code p}: around 1 + 3·p, spread wider the worse the game, capped by the metal. */
    public static int rollStars(float p, int cap, double g) {
        double q = Math.max(0, Math.min(1, p));
        double spread = 0.15 + 0.55 * (1 - q);
        return (int) Math.max(1, Math.min(cap, Math.round(1 + 3 * q + g * spread)));
    }

    /** The most stars these materials allow: plain metal ★★★, starred metal ★★★★. */
    public static int starCap(Work w) {
        return Math.max(1, Math.min(4, Math.round(w.material()) + 1));
    }

    /** The level the forged blade comes out at: the rolled one, or the maker's for a blade forged before the roll. */
    public static int outcomeLevel(ItemStack blade) {
        CompoundTag t = workTag(blade);
        return t.contains("level_out") ? t.getInt("level_out") : t.getInt("maker_level");
    }

    /** The stars the forged blade comes out with, before the quench: a legendary roll only if its seal was won. */
    public static int outcomeStars(ItemStack blade, Work w) {
        CompoundTag t = workTag(blade);
        if (!t.contains("stars_out")) {
            return earnedStars(w);
        }
        int stars = t.getInt("stars_out");
        return stars >= 4 && t.getInt("legend") != LEGEND_WON ? 3 : stars;
    }

    /** A forged blade whose roll is legendary and whose Seal of Legend is still to be played. */
    public static boolean legendPending(ItemStack stack) {
        return isForged(stack) && workTag(stack).getInt("legend") == LEGEND_PENDING;
    }

    public static int legend(ItemStack stack) {
        return workTag(stack).getInt("legend");
    }

    /** The heat the blade had when its Seal of Legend began: the seal is played on it as it was, it does not cool. */
    public static void noteHeat(ItemStack stack, float temp) {
        editWork(stack, t -> t.putFloat("legend_temp", temp));
    }

    public static float notedHeat(ItemStack stack) {
        return workTag(stack).getFloat("legend_temp");
    }

    /** The Seal of Legend is played: won, the piece is legendary; lost, it stays ★★★. */
    public static void settleLegend(ItemStack stack, boolean won) {
        editWork(stack, t -> t.putInt("legend", won ? LEGEND_WON : LEGEND_LOST));
    }

    /**
     * The stars the forging earned, before the quench. Every step is graded 0..3 (spoiled, rough, fine, exquisite) as
     * in the forging game; the mean grade gives the stars: 2.5+ ★★★★, 1.75+ ★★★, 1+ ★★, below ★.
     */
    public static int earnedStars(Work w) {
        if (!w.smith()) {
            return 0;
        }
        float grade = w.averageAccuracy() * 3f;
        int stars = grade >= 2.5f ? 4 : grade >= 1.75f ? 3 : grade >= 1f ? 2 : 1;
        int cap = Math.min(4, Math.round(w.material()) + 1); // plain metal (2) → ★★★; ★★★ ingots → ★★★★
        return Math.max(1, Math.min(stars, cap));
    }

    /** Marks a hot unsettled piece as quenched in water. */
    public static void quenched(ItemStack piece, float tempBefore) {
        if (tempBefore < QUENCH_MIN_C || !isUnsettled(piece)) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.getCompound(KEY).putBoolean("quenched", true));
    }

    /**
     * Settles a forged piece once it is out of the tongs: stars, stronger stats, the work data gone. A piece that was
     * not quenched while hot loses a star.
     */
    public static void settle(ItemStack piece) {
        if (!isUnsettled(piece)) {
            return;
        }
        Work w = read(piece);
        boolean quenched = piece.get(DataComponents.CUSTOM_DATA).copyTag().getCompound(KEY).getBoolean("quenched");
        int stars = w == null ? 0 : outcomeStars(piece, w);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.remove(KEY));
        ForgeMetalLogic.clearStackTemperature(piece);
        if (w == null) {
            return;
        }
        applyStaged(piece, w.smith() ? Math.max(1, stars - (quenched ? 0 : 1)) : 0, 1f);
        SmithPerks.bake(piece, piece, quenched, false, net.minecraft.util.RandomSource.create());
    }

    /**
     * Writes the stars on a finished piece and scales its stats by them, on top of whatever level it already has. Zero
     * stars is a rough piece (a non-blacksmith's work), marked so and weaker than a plain one.
     */
    public static void applyStars(ItemStack piece, int stars) {
        CropQuality.writeToStack(piece, CropQuality.byLevel(stars));
        if (stars <= 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.putBoolean(ROUGH_KEY, true));
        }
        scaleStats(piece, multiplier(stars));
    }

    /**
     * A smith's piece fresh off the anvil: its stars written, but only the strength of the stages it has been through,
     * the forging's third and the seating's ({@code seat}, 0..1); the finishing gives the rest later. A rough piece is
     * made whole at once.
     */
    public static void applyStaged(ItemStack piece, int stars, float seat) {
        CropQuality.writeToStack(piece, CropQuality.byLevel(stars));
        if (stars <= 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.putBoolean(ROUGH_KEY, true));
            scaleStats(piece, multiplier(0));
            return;
        }
        CompoundTag st = new CompoundTag();
        st.putInt("stars", stars);
        st.putFloat("seat", seat);
        st.putFloat("finish", 0f);
        CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> tag.put(STAGE_KEY, st));
        scaleStats(piece, staged(stars, share(seat, 0f)));
    }

    /** Rescales what the stars scaled: the piece's own positive stats, not attack speed nor the smith's added perks. */
    private static void rescaleOwn(ItemStack piece, double k) {
        ItemAttributeModifiers mods = SmithPerks.modifiers(piece);
        if (mods.modifiers().isEmpty() || k == 1.0) {
            return;
        }
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            AttributeModifier m = e.modifier();
            boolean scale = m.amount() > 0 && !e.attribute().is(Attributes.ATTACK_SPEED)
                && !m.id().getNamespace().equals(com.example.mod_template.ModTemplate.MOD_ID);
            b.add(e.attribute(), scale ? new AttributeModifier(m.id(), m.amount() * k, m.operation()) : m, e.slot());
        }
        piece.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(mods.showInTooltip()));
    }

    /** A piece forged by a non-blacksmith. */
    public static boolean isRough(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(ROUGH_KEY);
    }

    /** Strength by stars, on top of the level: rough −5 %, ★ +3 %, ★★ +10 %, ★★★ +17 %, ★★★★ +30 %. */
    public static double multiplier(int stars) {
        return switch (stars) {
            case 0 -> 0.95;
            case 1 -> 1.08;
            case 2 -> 1.18;
            case 3 -> 1.30;
            case 4 -> 1.50;
            default -> 1.0;
        };
    }

    /** Scales the piece's own attack damage, armour, spell power and the like (not attack speed). */
    private static void scaleStats(ItemStack piece, double k) {
        if (k == 1.0) {
            return;
        }
        ItemAttributeModifiers mods = SmithPerks.modifiers(piece);
        if (mods.modifiers().isEmpty()) {
            return;
        }
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            AttributeModifier m = e.modifier();
            boolean scale = m.amount() > 0 && !e.attribute().is(Attributes.ATTACK_SPEED);
            b.add(e.attribute(), scale ? new AttributeModifier(m.id(), m.amount() * k, m.operation()) : m, e.slot());
        }
        piece.set(DataComponents.ATTRIBUTE_MODIFIERS, b.build().withTooltip(mods.showInTooltip()));
    }

    /** Blacksmith experience for a finished piece. */
    public static void award(ServerPlayer player, ForgingRecipe recipe, Work w) {
        int base = switch (recipe.tier()) {
            case 2 -> 14;
            case 3 -> 24;
            case 4 -> 36;
            default -> 55;
        };
        int xp = Math.round(base * (0.5f + 0.5f * w.averageAccuracy()) * (recipe.kind().equals("armor") ? 1.2f : 1f));
        ProfessionXp.award(player, Profession.BLACKSMITH, Math.max(1, xp));
    }
}

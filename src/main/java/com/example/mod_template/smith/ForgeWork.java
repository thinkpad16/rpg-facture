package com.example.mod_template.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.forge.ForgeFlame;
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

    /** Scorch thresholds (0..1) from leaving a blank overheated in the hearth or hammering it too hot. */
    public static final float SCORCH_SINGED = 0.15f;
    public static final float SCORCH_BURNT = 0.45f;
    public static final float SCORCH_RUINED = 0.85f;
    /** Slower cooling multiplier for heated metal bars bundled on the anvil awaiting the remaining batch from the hearth. */
    public static final float WELD_COOL_FACTOR = 0.45f;
    /** Mandatory post-assembly finishing stage markers stored in {@link #KEY}. */
    public static final String PHASE_SHARPEN = "sharpen";
    public static final String PHASE_OIL = "oil";

    /** Minimum temperature (°C) a metal/alloy bar or ore must reach before it can be forge-welded into a blank. */
    public static int minWeldTempC(@Nullable ForgeMetalLogic.MetalProfile profile) {
        int minForge = profile != null ? profile.minForgeTempC() : 820;
        return Math.max(360, Math.min(560, Math.round((minForge * 0.54f) / 10.0f) * 10));
    }

    /** Whether an input stack laid on the anvil must be heated in the hearth prior to forge-welding. */
    public static boolean requiresWeldHeat(ItemStack stack) {
        return !stack.isEmpty() && !stack.isDamageableItem() && !isBlank(stack) && ForgeMetalLogic.isHeatableMetal(stack);
    }

    /** Live temperature of a metal bar resting on the anvil for welding (retains heat longer while fetching batches). */
    public static float weldTempOf(ItemStack stack, long now) {
        return ForgeMetalLogic.readStackTemperature(stack, now, ForgeMetalLogic.AIR_COOL_C_PER_TICK * WELD_COOL_FACTOR);
    }

    /** Details about the coldest required metal/alloy part that is still too cool to forge-weld. */
    public record ColdMetal(ItemStack stack, float tempC, int minWeldC) { }

    /**
     * Checks all required metal/alloy parts of {@code recipe} against {@code materials} (consuming the hottest matching
     * stacks first). Returns the coldest required piece still below its forge-weld threshold, or {@code null} when ready.
     */
    @Nullable
    public static ColdMetal coldestUnheatedMetal(ForgingRecipe recipe, List<ItemStack> materials, long now) {
        int[] left = new int[materials.size()];
        float[] temps = new float[materials.size()];
        for (int i = 0; i < materials.size(); i++) {
            left[i] = materials.get(i).getCount();
            temps[i] = weldTempOf(materials.get(i), now);
        }
        ColdMetal worst = null;
        for (ForgingRecipe.Part part : recipe.forgedNeeds()) {
            int need = part.count();
            while (need > 0) {
                int bestIdx = -1;
                for (int i = 0; i < materials.size(); i++) {
                    if (left[i] > 0 && part.test(materials.get(i))) {
                        if (bestIdx < 0 || temps[i] > temps[bestIdx]) {
                            bestIdx = i;
                        }
                    }
                }
                if (bestIdx < 0) {
                    break;
                }
                ItemStack m = materials.get(bestIdx);
                int take = Math.min(need, left[bestIdx]);
                left[bestIdx] -= take;
                need -= take;
                if (requiresWeldHeat(m)) {
                    int req = minWeldTempC(ForgeMetalLogic.profileFor(m));
                    if (temps[bestIdx] < req && (worst == null || temps[bestIdx] < worst.tempC())) {
                        worst = new ColdMetal(m.copyWithCount(1), temps[bestIdx], req);
                    }
                }
            }
        }
        return worst;
    }

    /**
     * Forging complexity profile driven by the specific item being forged (weapon/armor class, mass, and fittings).
     * Controls mark speed/size, charge tolerance, cooling rate, number of tempering stages, and quench plunge cycles.
     */
    public enum ItemComplexity {
        LIGHT(1, "light", 1.10f, 1.10f, 0.92f, 0.0f),
        STANDARD(2, "standard", 1.00f, 1.00f, 1.00f, 0.0f),
        HEAVY(3, "heavy", 0.87f, 0.90f, 1.08f, 0.03f);

        private final int level;
        private final String key;
        private final float sizeFactor;
        private final float timeFactor;
        private final float coolFactor;
        private final float chargeTighten;

        ItemComplexity(int level, String key, float sizeFactor, float timeFactor, float coolFactor, float chargeTighten) {
            this.level = level;
            this.key = key;
            this.sizeFactor = sizeFactor;
            this.timeFactor = timeFactor;
            this.coolFactor = coolFactor;
            this.chargeTighten = chargeTighten;
        }

        public int level() { return level; }
        public String key() { return key; }
        public float sizeFactor() { return sizeFactor; }
        public float timeFactor() { return timeFactor; }
        public float coolFactor() { return coolFactor; }
        public float chargeTighten() { return chargeTighten; }

        public static ItemComplexity byLevel(int level) {
            return level >= 3 ? HEAVY : level <= 1 ? LIGHT : STANDARD;
        }
    }

    /** Classifies an item's forging complexity from its ID path, category, metal weight, and exotic trophy fittings. */
    public static ItemComplexity complexityOf(String itemPath, String kind, int metalCount, int trophyParts) {
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        if (metalCount >= 5 || trophyParts >= 2
            || p.contains("claymore") || p.contains("greatsword") || p.contains("greataxe") || p.contains("greathammer")
            || p.contains("warhammer") || p.contains("battleaxe") || p.contains("double_axe") || p.contains("halberd")
            || p.contains("glaive") || p.contains("lance") || p.contains("pike") || p.contains("scythe")
            || p.contains("flail") || p.contains("maul") || p.contains("morningstar") || p.contains("twinblade")
            || p.contains("spellblade") || p.contains("chestplate") || p.contains("cuirass") || p.contains("robe")
            || p.contains("brigandine") || p.contains("staff") || p.contains("tower_shield") || p.contains("kite_shield")
            || p.contains("aegis") || p.contains("longbow") || p.contains("heavy_crossbow")) {
            return ItemComplexity.HEAVY;
        }
        if (metalCount <= 3 && (p.contains("dagger") || p.contains("knife") || p.contains("sickle") || p.contains("sai")
            || p.contains("claw") || p.contains("knuckle") || p.contains("chakram") || p.contains("boots")
            || p.contains("helmet") || p.contains("hat") || p.contains("hood") || p.contains("cap")
            || p.contains("crown") || p.contains("gauntlet") || p.contains("glove") || p.contains("shovel")
            || p.contains("hoe") || p.contains("wand"))) {
            return ItemComplexity.LIGHT;
        }
        return ItemComplexity.STANDARD;
    }

    public static ItemComplexity complexityOf(ForgingRecipe recipe) {
        int trophies = 0;
        for (ForgingRecipe.Part part : recipe.ownFittings()) {
            if (!part.grip()) {
                trophies += part.count();
            }
        }
        String path = BuiltInRegistries.ITEM.getKey(recipe.result()).getPath();
        return complexityOf(path, recipe.kind(), recipe.metalCount(), trophies);
    }

    /** Total forging steps (marks + final tempering sweep), scaling strictly with tier (2..5) &amp; complexity (1..3): 7..17. */
    public static int strikesFor(int tier, int complexity) {
        int t = Mth.clamp(tier, 2, 5);
        int c = Mth.clamp(complexity, 1, 3);
        return 7 + (t - 2) * 2 + (c - 1) * 2;
    }

    /** Number of alternating thermal tempering passes on the anvil (3..6, scaled by item complexity &amp; recipe tier). */
    public static int temperingStagesFor(int tier, int complexity) {
        int c = Math.max(1, Math.min(3, complexity));
        if (c <= 1) {
            return tier >= 5 ? 5 : tier >= 4 ? 4 : 3;
        }
        if (c == 2) {
            return tier >= 5 ? 5 : tier >= 3 ? 4 : 3;
        }
        return tier >= 4 ? 6 : tier >= 3 ? 5 : 4;
    }

    /** Number of hot water-barrel plunge cycles needed to fully harden a forged blade (2..4 by complexity &amp; tier). */
    public static int quenchDipsFor(int tier, int complexity) {
        int c = Math.max(1, Math.min(3, complexity));
        if (c <= 1) {
            return tier >= 5 ? 3 : 2;
        }
        if (c == 2) {
            return tier >= 5 ? 4 : tier >= 3 ? 3 : 2;
        }
        return tier >= 4 ? 4 : 3;
    }

    /** Number of mandatory forge-heat cycles (reheats in the hearth) per craft (2..5). */
    public static int heatCyclesFor(int tier, int complexity) {
        int c = Mth.clamp(complexity, 1, 3);
        if (tier <= 2) {
            return c >= 3 ? 3 : 2;
        }
        if (tier == 3) {
            return c >= 3 ? 4 : 3;
        }
        if (tier == 4) {
            return c <= 1 ? 3 : 4;
        }
        return c >= 3 ? 5 : 4;
    }

    /** Ordered sequence of elemental hearth flames required across each heat cycle of a craft. */
    public static ForgeFlame[] flameSequence(int tier, int complexity, int level, String itemPath) {
        int n = heatCyclesFor(tier, complexity);
        ForgeFlame[] seq = new ForgeFlame[n];
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        boolean dragonBoss = p.contains("dragon") || p.contains("dracon") || p.contains("wither")
            || p.contains("ender") || p.contains("abyss") || level >= 75;
        for (int i = 0; i < n; i++) {
            if (tier <= 2) {
                seq[i] = ForgeFlame.COAL;
            } else if (tier == 3) {
                seq[i] = i == 0 ? ForgeFlame.COAL : ForgeFlame.SOUL;
            } else if (tier == 4) {
                seq[i] = i == 0 ? ForgeFlame.COAL : i == 1 ? ForgeFlame.SOUL : ForgeFlame.AMETHYST;
            } else {
                seq[i] = switch (i) {
                    case 0 -> ForgeFlame.COAL;
                    case 1 -> ForgeFlame.SOUL;
                    case 2 -> ForgeFlame.AMETHYST;
                    case 3 -> (n == 4 && dragonBoss) ? ForgeFlame.DRAGON : ForgeFlame.BLAZE;
                    default -> ForgeFlame.DRAGON;
                };
            }
        }
        return seq;
    }

    public static ForgeFlame[] flameSequence(ForgingRecipe recipe) {
        String path = BuiltInRegistries.ITEM.getKey(recipe.result()).getPath();
        return flameSequence(recipe.tier(), complexityOf(recipe).level(), recipe.level(), path);
    }

    /** Zero-based heat cycle index for {@code done} completed steps out of {@code strikes}. */
    public static int cycleOf(int done, int strikes, int totalCycles) {
        int c = Math.max(1, totalCycles);
        int s = Math.max(1, strikes);
        return Math.min(c - 1, (Math.max(0, done) * c) / s);
    }

    public static int totalCycles(ItemStack stack) {
        return isBlank(stack) ? heatCyclesFor(tier(stack), complexityLevel(stack)) : 1;
    }

    public static int currentCycle(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        return w == null ? 0 : cycleOf(w.done(), w.strikes(), totalCycles(stack));
    }

    /** Required elemental hearth flame for the blank's current heat cycle. */
    public static ForgeFlame requiredFlame(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        if (w == null || isBare(stack) || isFinishing(stack)) {
            return ForgeFlame.COAL;
        }
        int lvl = workTag(stack).getInt("recipe_level");
        ForgeFlame[] seq = flameSequence(tier(stack), complexityLevel(stack), lvl, w.recipe().getPath());
        int idx = cycleOf(w.done(), w.strikes(), seq.length);
        return seq[Math.min(idx, seq.length - 1)];
    }

    public static ForgeFlame heatedFlame(ItemStack stack) {
        return isBlank(stack) ? ForgeFlame.byId(workTag(stack).getInt("heated_flame")) : ForgeFlame.COAL;
    }

    public static void setHeatedFlame(ItemStack stack, ForgeFlame flame) {
        if (read(stack) != null && flame != null) {
            editWork(stack, t -> t.putInt("heated_flame", flame.id()));
        }
    }

    public static boolean needsReheat(ItemStack stack) {
        return isBlank(stack) && !isForged(stack) && !isFinishing(stack) && workTag(stack).getBoolean("needs_reheat");
    }

    public static void setNeedsReheat(ItemStack stack, boolean value) {
        if (read(stack) != null) {
            editWork(stack, t -> t.putBoolean("needs_reheat", value));
        }
    }

    /** Temperature offset (°C) added to a blank's forging window when working on an infused elemental flame. */
    public static int flameTempOffset(@Nullable ForgeFlame flame) {
        if (flame == null) {
            return 0;
        }
        return switch (flame) {
            case SOUL -> 140;
            case AMETHYST -> 260;
            case BLAZE -> 360;
            case DRAGON -> 480;
            default -> 0;
        };
    }

    public static int effectiveOverheatTemp(ItemStack stack, @Nullable ForgeMetalLogic.MetalProfile prof) {
        int base = prof != null ? prof.overheatTempC() : 1210;
        if (!isBlank(stack) || isBare(stack) || isFinishing(stack)) {
            return base;
        }
        ForgeFlame f = requiredFlame(stack);
        int ceil = Math.round(f.maxBlastTempC()) - 15;
        return Math.min(ceil, base + flameTempOffset(f));
    }

    public static int effectiveMaxForgeTemp(ItemStack stack, @Nullable ForgeMetalLogic.MetalProfile prof) {
        int base = prof != null ? prof.maxForgeTempC() : 1130;
        if (!isBlank(stack) || isBare(stack) || isFinishing(stack)) {
            return base;
        }
        ForgeFlame f = requiredFlame(stack);
        int over = effectiveOverheatTemp(stack, prof);
        return Math.min(over - 45, base + flameTempOffset(f));
    }

    public static int effectiveMinForgeTemp(ItemStack stack, @Nullable ForgeMetalLogic.MetalProfile prof) {
        int base = prof != null ? prof.minForgeTempC() : 850;
        if (!isBlank(stack) || isBare(stack) || isFinishing(stack)) {
            return base;
        }
        ForgeFlame f = requiredFlame(stack);
        int max = effectiveMaxForgeTemp(stack, prof);
        return Math.min(max - 140, Math.max(450, base + flameTempOffset(f)));
    }

    /** Required Hammer Force anvil calibration (1=Light, 2=Medium, 3=Heavy) dialed on the anvil face. */
    public static int requiredForce(String itemPath, String kind, int complexity) {
        if (complexity <= 1) {
            return 1;
        }
        if (complexity >= 3) {
            return 3;
        }
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("rapier") || p.contains("katana") || p.contains("sabre") || p.contains("scimitar")
            || p.contains("bow") || p.contains("wand") || p.contains("cutlass") || p.contains("estoc")) {
            return 1;
        }
        if (p.contains("mace") || p.contains("axe") || p.contains("hammer") || p.contains("pickaxe")
            || p.contains("shield") || p.contains("morningstar") || p.contains("club") || p.contains("cleaver")) {
            return 3;
        }
        return 2;
    }

    /** Required Balance/Style anvil calibration (1=Agile, 2=Balanced, 3=Massive) dialed on the anvil horn. */
    public static int requiredBalance(String itemPath, String kind, int tier) {
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("dagger") || p.contains("knife") || p.contains("rapier") || p.contains("katana")
            || p.contains("sabre") || p.contains("scimitar") || p.contains("twinblade") || p.contains("claw")
            || p.contains("sai") || p.contains("chakram") || p.contains("sickle") || p.contains("boots")
            || p.contains("glove") || p.contains("gauntlet") || p.contains("hood") || p.contains("hat")
            || (p.contains("bow") && !p.contains("heavy"))) {
            return 1;
        }
        if (p.contains("warhammer") || p.contains("greathammer") || p.contains("maul") || p.contains("greataxe")
            || p.contains("double_axe") || p.contains("battleaxe") || p.contains("claymore") || p.contains("greatsword")
            || p.contains("halberd") || p.contains("flail") || p.contains("morningstar") || p.contains("mace")
            || p.contains("hammer") || p.contains("chestplate") || p.contains("cuirass") || p.contains("brigandine")
            || p.contains("shield") || p.contains("aegis") || p.contains("heavy_crossbow") || p.contains("lance")
            || p.contains("pike")) {
            return 3;
        }
        if (tier >= 5 && "armor".equals(kind)) {
            return 3;
        }
        return 2;
    }

    public static int requiredForce(ForgingRecipe recipe) {
        return requiredForce(BuiltInRegistries.ITEM.getKey(recipe.result()).getPath(), recipe.kind(), complexityOf(recipe).level());
    }

    public static int requiredBalance(ForgingRecipe recipe) {
        return requiredBalance(BuiltInRegistries.ITEM.getKey(recipe.result()).getPath(), recipe.kind(), recipe.tier());
    }

    public static int targetForce(ItemStack stack) {
        int v = workTag(stack).getInt("target_force");
        return v >= 1 && v <= 3 ? v : 2;
    }

    public static int targetBalance(ItemStack stack) {
        int v = workTag(stack).getInt("target_balance");
        return v >= 1 && v <= 3 ? v : 2;
    }

    public static String forceKey(int force) {
        return "spec.mod_template.force." + Mth.clamp(force, 1, 3);
    }

    public static String balanceKey(int balance) {
        return "spec.mod_template.balance." + Mth.clamp(balance, 1, 3);
    }

    /** Stored complexity level (1..3) recorded on a blank (defaults to STANDARD = 2 for legacy blanks). */
    public static int complexityLevel(ItemStack stack) {
        int c = workTag(stack).getInt("complexity");
        return c >= 1 && c <= 3 ? c : ItemComplexity.STANDARD.level();
    }

    public static int quenchDipsNeeded(ItemStack stack) {
        return isBlank(stack) ? quenchDipsFor(tier(stack), complexityLevel(stack)) : 1;
    }

    public static int quenchDipsDone(ItemStack stack) {
        return isBlank(stack) ? Math.max(0, workTag(stack).getInt("quench_dips")) : 0;
    }

    public static long lastQuenchTick(ItemStack stack) {
        return isBlank(stack) ? workTag(stack).getLong("last_quench_tick") : 0L;
    }

    /** Records one intermediate water-barrel quench plunge on a forged blade; returns the new completed dip count. */
    public static int recordQuenchDip(ItemStack stack, long gameTime) {
        if (!isBlank(stack)) {
            return 1;
        }
        int next = quenchDipsDone(stack) + 1;
        editWork(stack, t -> {
            t.putInt("quench_dips", next);
            t.putLong("last_quench_tick", gameTime);
        });
        return next;
    }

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
        // Preserve extra keys (scorch, flipped, maker perks/level, etc.) already stored under KEY.
        CompoundTag t = workTag(stack);
        t.putString("recipe", w.recipe().toString());
        t.putString("metal", BuiltInRegistries.ITEM.getKey(w.metal()).toString());
        t.putInt("strikes", w.strikes());
        t.putInt("done", w.done());
        t.putFloat("acc", w.accuracy());
        t.putFloat("mat", w.material());
        t.putBoolean("smith", w.smith());
        if (w.base() != null) {
            t.put("base", w.base());
        } else {
            t.remove("base");
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, t));
    }

    /** Number of marking strikes in a piece of {@code strikes} steps (the last step is tempering). */
    public static int marksOf(int strikes) {
        return Math.max(1, strikes - 1);
    }

    /** Strike indices where the blank must be flipped (1 flip for standard gear, 2 for Epic, 3 for long Legendary pieces). */
    public static int[] flipPoints(int strikes, int tier) {
        int marks = marksOf(strikes);
        if (marks < 2) {
            return new int[0];
        }
        if (tier >= 5 && marks >= 11) {
            return new int[] {marks / 4, marks / 2, (3 * marks) / 4};
        }
        if ((tier >= 4 && marks >= 6) || marks >= 9) {
            int first = (marks + 1) / 3;
            int second = (2 * marks + 1) / 3;
            if (second > first && second < marks) {
                return new int[] {first, second};
            }
        }
        return new int[] {(marks + 1) / 2};
    }

    /** First flip index for standard pieces (or -1 if too short). */
    public static int flipAt(int strikes) {
        int[] pts = flipPoints(strikes, 2);
        return pts.length > 0 ? pts[0] : -1;
    }

    /** Number of flips required once {@code done} strikes have been completed. */
    public static int flipsNeededBy(int done, int strikes, int tier) {
        int n = 0;
        for (int p : flipPoints(strikes, tier)) {
            if (done >= p) {
                n++;
            }
        }
        return n;
    }

    /** Recipe tier recorded on the blank (defaults to 2 for legacy blanks). */
    public static int tier(ItemStack stack) {
        int t = workTag(stack).getInt("tier");
        return t > 0 ? t : 2;
    }

    /** How many times this blank has been flipped over during forging. */
    public static int flipsDone(ItemStack stack) {
        CompoundTag t = workTag(stack);
        if (t.contains("flips")) {
            return Math.max(0, t.getInt("flips"));
        }
        return t.getBoolean("flipped") ? 1 : 0;
    }

    public static boolean flipped(ItemStack stack) {
        return (flipsDone(stack) & 1) == 1;
    }

    public static void setFlipped(ItemStack stack, boolean value) {
        if (read(stack) != null) {
            editWork(stack, t -> {
                t.putBoolean("flipped", value);
                t.putInt("flips", value ? Math.max(1, t.getInt("flips")) : 0);
            });
        }
    }

    /** Records one flip onto the opposite side and returns the new total flip count. */
    public static int recordFlip(ItemStack stack) {
        if (read(stack) == null) {
            return 0;
        }
        int next = flipsDone(stack) + 1;
        editWork(stack, t -> {
            t.putInt("flips", next);
            t.putBoolean("flipped", (next & 1) == 1);
        });
        return next;
    }

    /** True whenever the blank reached a flip checkpoint and must be turned over before the next strike. */
    public static boolean needsFlip(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        if (w == null || isBare(stack) || isForged(stack)) {
            return false;
        }
        return flipsDone(stack) < flipsNeededBy(w.done(), w.strikes(), tier(stack));
    }

    /** Accumulated overheat scorch on a blank (0 = clean, 1 = completely charred). */
    public static float scorch(ItemStack stack) {
        return isBlank(stack) ? Mth.clamp(workTag(stack).getFloat("scorch"), 0f, 1f) : 0f;
    }

    public static void setScorch(ItemStack stack, float value) {
        if (read(stack) != null) {
            editWork(stack, t -> t.putFloat("scorch", Mth.clamp(value, 0f, 1f)));
        }
    }

    public static float addScorch(ItemStack stack, float delta) {
        if (delta <= 0f || read(stack) == null) {
            return scorch(stack);
        }
        float next = Mth.clamp(scorch(stack) + delta, 0f, 1f);
        setScorch(stack, next);
        return next;
    }

    /** 0 clean, 1 singed, 2 burnt, 3 ruined. */
    public static int scorchStage(float scorch) {
        return scorch >= SCORCH_RUINED ? 3 : scorch >= SCORCH_BURNT ? 2 : scorch >= SCORCH_SINGED ? 1 : 0;
    }

    public static boolean isRuined(ItemStack stack) {
        return isBlank(stack) && !isBare(stack) && scorch(stack) >= SCORCH_RUINED;
    }

    /** Accuracy deduction caused by overheat scale/burning. */
    public static float scorchAccuracyPenalty(float scorch) {
        return switch (scorchStage(scorch)) {
            case 1 -> 0.08f;
            case 2 -> 0.22f;
            case 3 -> 0.50f;
            default -> 0f;
        };
    }

    /** Starting durability loss fraction applied when finishing a scorched blank. */
    public static float scorchDamageFraction(float scorch) {
        return switch (scorchStage(scorch)) {
            case 1 -> 0.10f;
            case 2 -> 0.30f;
            case 3 -> 0.55f;
            default -> 0f;
        };
    }

    /**
     * Steeper blacksmith mastery curve (preserves 0→0 and 1→1 endpoints while making Epic/Legendary high stars very demanding).
     */
    public static float effectiveForgingScore(float averageAccuracy, float scorch) {
        return effectiveForgingScore(averageAccuracy, scorch, 2);
    }

    /** Tier-aware mastery curve: standard {@code x^1.40}, Epic (tier 4) {@code x^1.65}, Legendary (tier 5+) {@code x^1.85}. */
    public static float effectiveForgingScore(float averageAccuracy, float scorch, int tier) {
        float adj = Mth.clamp(averageAccuracy - scorchAccuracyPenalty(scorch), 0f, 1f);
        double exp = tier >= 5 ? 1.85 : tier == 4 ? 1.65 : 1.40;
        return (float) Math.pow(adj, exp);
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
        int comp = complexityOf(recipe).level();
        int totalStrikes = strikesFor(recipe.tier(), comp);
        write(blank, new Work(BuiltInRegistries.ITEM.getKey(recipe.result()), recipe.metal(), totalStrikes, 0, 0,
            counted == 0 ? 2.0f : stars / counted, smith, null));
        int reqForce = requiredForce(recipe);
        int reqBalance = requiredBalance(recipe);
        editWork(blank, t -> {
            t.putInt("tier", recipe.tier());
            t.putInt("complexity", comp);
            t.putInt("recipe_level", recipe.level());
            t.putInt("target_force", reqForce);
            t.putInt("target_balance", reqBalance);
            t.putInt("heated_flame", ForgeFlame.COAL.id());
            t.putBoolean("needs_reheat", false);
        });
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

    /** A blank whose forging is done: a blade of metal waiting for its quench (not yet bare or finishing). */
    public static boolean isForged(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        return w != null && w.done() >= w.strikes() && !workTag(stack).getBoolean("bare") && !isFinishing(stack);
    }

    /**
     * A blade that is forged and settled (quenched or cooled in the air), its stars decided, waiting cold on the anvil
     * for its fittings: the haft or grip, the wrap and straps, the stones, the trophy. Nothing of that goes in the fire.
     */
    public static boolean isBare(ItemStack stack) {
        return isBlank(stack) && workTag(stack).getBoolean("bare");
    }

    /** An assembled forged weapon awaiting its mandatory sharpening pass on a Grindstone. */
    public static boolean needsSharpen(ItemStack stack) {
        return isBlank(stack) && PHASE_SHARPEN.equals(workTag(stack).getString("finish_phase"));
    }

    /** An assembled forged weapon, armor piece, or shield awaiting its mandatory Forge Oil coat. */
    public static boolean needsOil(ItemStack stack) {
        return isBlank(stack) && PHASE_OIL.equals(workTag(stack).getString("finish_phase"));
    }

    /** True while an assembled forged blank is in its mandatory post-assembly finishing stages (sharpen or oil). */
    public static boolean isFinishing(ItemStack stack) {
        if (!isBlank(stack)) {
            return false;
        }
        String phase = workTag(stack).getString("finish_phase");
        return PHASE_SHARPEN.equals(phase) || PHASE_OIL.equals(phase);
    }

    /** The target finished item a blank represents, or {@code stack.getItem()} for normal stacks. */
    public static Item targetItem(ItemStack stack) {
        if (isBlank(stack)) {
            Work w = read(stack);
            if (w != null) {
                return BuiltInRegistries.ITEM.get(w.recipe());
            }
        }
        return stack.getItem();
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
     * Advances a forged blank after quenching or final fitting:
     * <ol>
     *   <li>If fittings remain, enters {@link #isBare bare blade} state for cold assembly &amp; «Насадка».</li>
     *   <li>Otherwise enters mandatory finishing: {@link #PHASE_SHARPEN} for weapons/melee gear (Grindstone), or
     *       {@link #PHASE_OIL} for armor/shields/ranged gear (Forge Oil).</li>
     * </ol>
     * Call {@link #completeSharpen} then {@link #finalizePiece} once those in-world stages are complete.
     */
    public static ItemStack finish(ItemStack blade, boolean quenched, HolderLookup.Provider registries) {
        Work w = read(blade);
        if (w == null) {
            return blade;
        }
        if (isFinishing(blade)) {
            return blade;
        }
        boolean wasBare = isBare(blade);
        if (wasBare) {
            // legacy bare blade from an earlier save: advance straight into finishing with full seat share
            quenched = workTag(blade).getBoolean("quenched_out");
        }
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        boolean q = quenched;
        float seat = 1f;
        String nextPhase = finishedBySharpening(new ItemStack(result)) ? PHASE_SHARPEN : PHASE_OIL;
        editWork(blade, t -> {
            t.putBoolean("bare", false);
            t.remove("loose");
            t.putBoolean("quenched_out", q);
            t.putFloat("seat_out", seat);
            t.putString("finish_phase", nextPhase);
        });
        ForgeMetalLogic.clearStackTemperature(blade);
        return blade;
    }

    /** Completes the mandatory Grindstone sharpening stage (grade 1..3) and advances the blank to mandatory oiling. */
    public static void completeSharpen(ItemStack blank, int grade) {
        if (!needsSharpen(blank) || grade <= 0) {
            return;
        }
        int g = Math.max(1, Math.min(3, grade));
        editWork(blank, t -> {
            t.putInt("sharpen_grade", g);
            t.putString("finish_phase", PHASE_OIL);
        });
    }

    /**
     * Completes the mandatory Forge Oil stage (grade 1..3) and transforms the finished blank into the actual weapon,
     * armor piece, or shield with full rolled level, staged stars, baked perks, sharpening buff, oil coat, and signature.
     */
    public static ItemStack finalizePiece(ItemStack blade, int oilGrade, HolderLookup.Provider registries) {
        Work w = read(blade);
        if (w == null) {
            return blade;
        }
        CompoundTag wt = workTag(blade);
        boolean quenched = wt.getBoolean("quenched_out");
        float seat = wt.contains("seat_out") ? wt.getFloat("seat_out") : (isBare(blade) ? seatShare(blade) : 1f);
        int sharpGrade = wt.getInt("sharpen_grade");
        int oGrade = Math.max(1, Math.min(3, oilGrade));
        int finishGrade = sharpGrade > 0 ? Math.max(1, Math.min(3, Math.round((sharpGrade + oGrade) / 2.0f))) : oGrade;
        float finishShare = Mth.clamp(finishGrade / 3.0f, 0f, 1f);
        Item result = BuiltInRegistries.ITEM.get(w.recipe());
        ItemStack piece;
        if (w.base() != null) {
            // forged up from the earlier piece: keeps its enchantments and custom name, clears old forge marks/coats
            ItemStack old = ItemStack.parseOptional(registries, w.base());
            piece = old.transmuteCopy(result, 1);
            piece.set(DataComponents.ATTRIBUTE_MODIFIERS, SmithPerks.modifiers(new ItemStack(result)));
            CropQuality.writeToStack(piece, CropQuality.NONE);
            CustomData.update(DataComponents.CUSTOM_DATA, piece, tag -> {
                tag.remove(ROUGH_KEY);
                tag.remove(STAGE_KEY);
                tag.remove(SmithPerks.MARK);
                tag.remove(SmithCombat.SHARP);
                tag.remove(SmithOil.KEY);
            });
        } else {
            piece = new ItemStack(result);
        }
        int level = outcomeLevel(blade);
        if (w.base() != null) {
            level = Math.max(level, com.example.mod_template.compat.ItemLevels.levelOf(piece));
            com.example.mod_template.compat.ItemLevels.clear(piece);
        }
        com.example.mod_template.compat.ItemLevels.apply(piece, level);
        int stars = w.smith() ? Math.max(1, outcomeStars(blade, w) - (quenched ? 0 : 1)) : 0;
        applyStaged(piece, stars, seat);
        if (stars > 0 && finishShare > 0f) {
            finishStage(piece, finishGrade);
        }
        SmithPerks.bake(blade, piece, quenched, legend(blade) == LEGEND_WON, net.minecraft.util.RandomSource.create());
        // Apply fresh sharpening edge buff & protective oil coat earned during mandatory finishing stages
        if (sharpGrade > 0 && SmithWorld.weapon(piece)) {
            SmithWorld.applySharpBuff(piece, sharpGrade);
        }
        SmithOil.applyOilCoat(piece, oGrade);
        float burnWear = scorchDamageFraction(scorch(blade));
        if (burnWear > 0f && piece.isDamageableItem()) {
            int max = piece.getMaxDamage();
            int wear = Math.max(1, Math.round(max * burnWear));
            piece.setDamageValue(Math.min(max - 1, piece.getDamageValue() + wear));
        }
        com.example.mod_template.craft.Maker.sign(piece, wt.getString("maker_name"));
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
        float burn = scorch(forged);
        int itemTier = tier(forged);
        float p = effectiveForgingScore(w.averageAccuracy(), burn, itemTier);
        int offset = rollOffset(p, random.nextGaussian());
        int level = makerLevel <= 0 ? 0
            : Math.max(1, Math.min(com.example.mod_template.compat.ItemLevels.CAP, makerLevel + offset));
        int cap = starCap(w);
        int stage = scorchStage(burn);
        // Legendary-tier weapons/armor (tier 5+ or legendary recipe) also unlock the Seal of Legend on a near-flawless run!
        boolean legendaryRecipe = itemTier >= 5 || w.recipe().getPath().contains("legendary");
        if (stage == 0 && legendaryRecipe && p >= 0.94f) {
            cap = 4;
        }
        if (stage >= 2) {
            cap = Math.min(cap, 2);
        }
        if (stage >= 3) {
            cap = 1;
        }
        int stars = w.smith() ? rollStars(p, cap, random.nextGaussian()) : 0;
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

    /**
     * Skill-driven star roll for a forging minigame graded {@code p} (0..1):
     * <ul>
     *   <li>{@code p >= 0.86} (with {@code cap >= 4}): reliably earns {@code ★★★★} (unlocking the Seal of Legend);</li>
     *   <li>{@code p < 0.82}: strictly capped at {@code ★★★} so Legendary cannot be luck-rolled on a weak run;</li>
     *   <li>{@code ★ / ★★ / ★★★}: tightly anchored to minigame accuracy with minimal variance.</li>
     * </ul>
     */
    public static int rollStars(float p, int cap, double g) {
        double q = Math.max(0, Math.min(1, p));
        if (cap >= 4 && q >= 0.86) {
            return 4;
        }
        int maxAllowed = q < 0.82 ? Math.min(cap, 3) : cap;
        double spread = 0.08 + 0.18 * (1 - q);
        return (int) Math.max(1, Math.min(maxAllowed, Math.round(1 + 2.75 * q + g * spread)));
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

    /** Strength by stars, on top of the level: rough −5 %, ★ +8 %, ★★ +18 %, ★★★ +30 %, ★★★★ +50 %. */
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

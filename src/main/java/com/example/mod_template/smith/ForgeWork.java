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

    /** Total forging steps (marks + final tempering sweep), scaling cleanly with tier (2..5) &amp; complexity (1..3): 6..12. */
    public static int strikesFor(int tier, int complexity) {
        int t = Mth.clamp(tier, 2, 5);
        int c = Mth.clamp(complexity, 1, 3);
        return 5 + (t - 2) + c + (t >= 5 && c >= 3 ? 1 : 0);
    }

    /** Number of alternating thermal tempering passes on the anvil (3..6, +1 for Legendary metal up to 7). */
    public static int temperingStagesFor(int tier, int complexity) {
        return temperingStagesFor(tier, complexity, 2.0f);
    }

    public static int temperingStagesFor(int tier, int complexity, float materialStars) {
        int c = Math.max(1, Math.min(3, complexity));
        int base;
        if (tier <= 2) {
            base = c >= 3 ? 4 : 3;
        } else if (tier == 3) {
            base = c >= 3 ? 5 : c == 2 ? 4 : 3;
        } else if (tier == 4) {
            base = c >= 2 ? 5 : 4;
        } else {
            base = c >= 3 ? 6 : 5;
        }
        int legendExtra = materialStars >= 3.25f ? 1 : 0;
        return Math.min(tier >= 5 && c >= 3 ? 7 : 6, base + legendExtra);
    }

    /** Number of tempering passes for {@code recipe}, respecting datapack {@code stages.tempering} ({@code 0..10}). */
    public static int temperingStagesFor(ForgingRecipe recipe, float materialStars) {
        if (recipe.stages().tempering() >= 0) {
            return Mth.clamp(recipe.stages().tempering(), 0, 10);
        }
        return temperingStagesFor(recipe.tier(), complexityOf(recipe).level(), materialStars);
    }

    /** Stored tempering passes for a forged blank (0 skips tempering cleanly; falls back to auto formula for legacy blanks). */
    public static int temperingStagesFor(ItemStack stack) {
        if (!isBlank(stack)) {
            return 0;
        }
        CompoundTag t = workTag(stack);
        if (t.contains("temper_stages")) {
            return Mth.clamp(t.getInt("temper_stages"), 0, 10);
        }
        Work w = read(stack);
        return w == null ? 3 : temperingStagesFor(tier(stack), complexityLevel(stack), w.material());
    }

    /** Single crisp plunge into water hardens a forged blade — no repetitive multi-dip clicking or water minigame. */
    public static int quenchDipsFor(int tier, int complexity) {
        return 1;
    }

    public static int quenchDipsFor(int tier, int complexity, float materialStars) {
        return 1;
    }

    /** Number of mandatory forge-heat cycles (reheats in the hearth) per craft (1..4, strictly gradated by tier &amp; difficulty). */
    public static int heatCyclesFor(int tier, int complexity) {
        return heatCyclesFor(tier, complexity, defaultLevelForTier(tier), "");
    }

    public static int heatCyclesFor(int tier, int complexity, int level, String itemPath) {
        return flameSequence(tier, complexity, level, itemPath).length;
    }

    private static int defaultLevelForTier(int tier) {
        return switch (Mth.clamp(tier, 2, 5)) {
            case 2 -> 5;
            case 3 -> 25;
            case 4 -> 45;
            default -> 75;
        };
    }

    /**
     * Ordered sequence of elemental hearth flames required across each heat cycle of a craft — cleanly gradated by
     * recipe tier, item level, and complexity so lower crafts stay snappy while mid/high tiers weave multi-stage
     * forging → mid-quench → reheat → forging rhythms:
     * <ul>
     *   <li>Tier 2 Light (Starter dagger): Coal (1 cycle);</li>
     *   <li>Tier 2 Standard / Heavy (Iron sword/armor/claymore): Coal → Coal (2 cycles with 1 mid-forge quench);</li>
     *   <li>Tier 3 (Diamond/Rare): Coal → Soul Sand (2 cycles; Heavy adds a 3rd Soul cycle);</li>
     *   <li>Tier 4 (Epic): Coal → Soul Sand → Amethyst (3 cycles with 2 mid-forge quenches);</li>
     *   <li>Tier 5 lvl &lt; 75 (Masterwork): Coal → Amethyst → Magma (3 cycles);</li>
     *   <li>Tier 5 lvl 75+ / Boss Relic: Coal → Magma → Dragon (3 cycles; lvl 85+ Heavy/Boss adds Amethyst for 4 cycles).</li>
     * </ul>
     */
    public static ForgeFlame[] flameSequence(int tier, int complexity, int level, String itemPath) {
        int c = Mth.clamp(complexity, 1, 3);
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        boolean bossRelic = p.contains("dragon") || p.contains("dracon") || p.contains("wither")
            || p.contains("ender") || p.contains("abyss") || p.contains("legendary");
        if (tier <= 2) {
            return c >= 2
                ? new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.COAL}
                : new ForgeFlame[] {ForgeFlame.COAL};
        }
        if (tier == 3) {
            return c >= 3
                ? new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.SOUL, ForgeFlame.SOUL}
                : new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.SOUL};
        }
        if (tier == 4) {
            return new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.SOUL, ForgeFlame.AMETHYST};
        }
        // Tier 5: split cleanly into Masterwork (lvl < 75 -> Amethyst/Magma) vs Endgame / Dragon-forged (lvl >= 75 or boss -> Dragon)
        if (level < 75 && !bossRelic) {
            return new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.AMETHYST, ForgeFlame.BLAZE};
        }
        if (c >= 3 && (level >= 85 || bossRelic)) {
            return new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.AMETHYST, ForgeFlame.BLAZE, ForgeFlame.DRAGON};
        }
        return new ForgeFlame[] {ForgeFlame.COAL, ForgeFlame.BLAZE, ForgeFlame.DRAGON};
    }

    public static ForgeFlame[] flameSequence(ForgingRecipe recipe) {
        if (recipe.stages().flames() != null && !recipe.stages().flames().isEmpty()) {
            return recipe.stages().flames().toArray(ForgeFlame[]::new);
        }
        String path = BuiltInRegistries.ITEM.getKey(recipe.result()).getPath();
        return flameSequence(recipe.tier(), complexityOf(recipe).level(), recipe.level(), path);
    }

    /** Stored elemental hearth flame sequence for a blank (respecting datapack {@code flames} overrides). */
    public static ForgeFlame[] flameSequence(ItemStack stack) {
        Work w = isBlank(stack) ? read(stack) : null;
        if (w == null) {
            return new ForgeFlame[] {ForgeFlame.COAL};
        }
        CompoundTag t = workTag(stack);
        if (t.contains("flame_seq", Tag.TAG_INT_ARRAY)) {
            int[] ids = t.getIntArray("flame_seq");
            if (ids.length > 0) {
                ForgeFlame[] seq = new ForgeFlame[ids.length];
                for (int i = 0; i < ids.length; i++) {
                    seq[i] = ForgeFlame.byId(ids[i]);
                }
                return seq;
            }
        }
        int lvl = t.getInt("recipe_level");
        return flameSequence(tier(stack), complexityLevel(stack), lvl, w.recipe().getPath());
    }

    /** Zero-based heat cycle index for {@code done} completed steps out of {@code strikes}. */
    public static int cycleOf(int done, int strikes, int totalCycles) {
        int c = Math.max(1, totalCycles);
        int s = Math.max(1, strikes);
        return Math.min(c - 1, (Math.max(0, done) * c) / s);
    }

    public static int totalCycles(ItemStack stack) {
        return isBlank(stack) && read(stack) != null ? flameSequence(stack).length : 1;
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
        ForgeFlame[] seq = flameSequence(stack);
        int idx = cycleOf(w.done(), w.strikes(), seq.length);
        return seq[Math.min(idx, seq.length - 1)];
    }

    /** Whether crossing between heat cycles requires a mid-forge water plunge (datapack {@code mid_quench}, default true). */
    public static boolean requiresMidQuench(ForgingRecipe recipe) {
        if (flameSequence(recipe).length <= 1) {
            return false;
        }
        return recipe.stages().midQuench() != null ? recipe.stages().midQuench() : true;
    }

    public static boolean requiresMidQuench(ItemStack stack) {
        if (!isBlank(stack) || totalCycles(stack) <= 1) {
            return false;
        }
        CompoundTag t = workTag(stack);
        return !t.contains("mid_quench_en") || t.getBoolean("mid_quench_en");
    }

    /** Whether final water-barrel quenching is required after anvil forging (datapack {@code quench}, default true). */
    public static boolean requiresFinalQuench(ForgingRecipe recipe) {
        return recipe.stages().quench() != null ? recipe.stages().quench() : true;
    }

    public static boolean requiresFinalQuench(ItemStack stack) {
        if (!isBlank(stack)) {
            return true;
        }
        CompoundTag t = workTag(stack);
        return !t.contains("final_quench_en") || t.getBoolean("final_quench_en");
    }

    /** Whether mandatory Grindstone sharpening runs after quench (datapack {@code sharpen}, default melee weapons only). */
    public static boolean requiresSharpen(ForgingRecipe recipe) {
        if (recipe.stages().sharpen() != null) {
            return recipe.stages().sharpen();
        }
        return finishedBySharpening(new ItemStack(recipe.result()));
    }

    public static boolean requiresSharpen(ItemStack stack) {
        if (!isBlank(stack)) {
            return finishedBySharpening(stack);
        }
        CompoundTag t = workTag(stack);
        if (t.contains("opt_sharpen")) {
            return t.getBoolean("opt_sharpen");
        }
        return finishedBySharpening(new ItemStack(targetItem(stack)));
    }

    /** Whether mandatory Forge Oil finishing runs before finalization (disabled for armor per Owner A3). */
    public static boolean requiresOil(ForgingRecipe recipe) {
        if (recipe.result() instanceof net.minecraft.world.item.ArmorItem) {
            return false;
        }
        return recipe.stages().oil() != null ? recipe.stages().oil() : true;
    }

    public static boolean requiresOil(ItemStack stack) {
        if (targetItem(stack) instanceof net.minecraft.world.item.ArmorItem) {
            return false;
        }
        if (!isBlank(stack)) {
            return true;
        }
        CompoundTag t = workTag(stack);
        return !t.contains("opt_oil") || t.getBoolean("opt_oil");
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

    /** True when a blank finished a forging cycle and must be quenched in the water barrel before its next reheat. */
    public static boolean needsMidQuench(ItemStack stack) {
        return isBlank(stack) && !isForged(stack) && !isFinishing(stack) && !isBare(stack)
            && workTag(stack).getBoolean("needs_mid_quench");
    }

    public static void setNeedsMidQuench(ItemStack stack, boolean value) {
        if (read(stack) != null) {
            editWork(stack, t -> {
                t.putBoolean("needs_mid_quench", value);
                if (!value) {
                    t.putInt("mid_quench_dips", 0);
                }
            });
        }
    }

    /** Single crisp plunge into water cools &amp; hardens a blank between forging stages (no tedious multi-dip water game). */
    public static int midQuenchDipsFor(int tier, int complexity, int completedCycleIdx, float materialStars) {
        return 1;
    }

    public static int midQuenchDipsNeeded(ItemStack stack) {
        return 1;
    }

    public static int midQuenchDipsDone(ItemStack stack) {
        return isBlank(stack) ? Math.max(0, workTag(stack).getInt("mid_quench_dips")) : 0;
    }

    /** Records one intermediate mid-forge water-barrel dip; returns the updated dip count for this mid-quench. */
    public static int recordMidQuenchDip(ItemStack stack, long gameTime) {
        if (!isBlank(stack)) {
            return 1;
        }
        int next = midQuenchDipsDone(stack) + 1;
        editWork(stack, t -> {
            t.putInt("mid_quench_dips", next);
            t.putLong("last_quench_tick", gameTime);
        });
        return next;
    }

    /** Temperature offset (°C) added to a blank's forging window when working on an infused elemental flame. */
    public static int flameTempOffset(@Nullable ForgeFlame flame) {
        if (flame == null) {
            return 0;
        }
        return switch (flame) {
            case SOUL -> 120;
            case AMETHYST -> 220;
            case BLAZE -> 320;
            case DRAGON -> 420;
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
        return Math.min(over - 55, base + flameTempOffset(f));
    }

    public static int effectiveMinForgeTemp(ItemStack stack, @Nullable ForgeMetalLogic.MetalProfile prof) {
        int base = prof != null ? prof.minForgeTempC() : 850;
        if (!isBlank(stack) || isBare(stack) || isFinishing(stack)) {
            return base;
        }
        ForgeFlame f = requiredFlame(stack);
        int max = effectiveMaxForgeTemp(stack, prof);
        return Math.min(max - 200, Math.max(450, base + flameTempOffset(f) - 25));
    }

    /**
     * True when this piece must be forged with the Heavy Blacksmith Sledgehammer
     * ({@code mod_template:heavy_forge_hammer}) instead of the Light Forge Hammer ({@code mod_template:forge_hammer}):
     * heavy two-handed weapons, shields, chestplates, and top-tier T5 armor.
     */
    public static boolean requiresHeavyHammer(String itemPath, String kind, int tier) {
        if ("shield".equals(kind)) {
            return true;
        }
        String p = itemPath == null ? "" : itemPath.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("warhammer") || p.contains("greathammer") || p.contains("great_hammer") || p.contains("maul")
            || p.contains("greataxe") || p.contains("double_axe") || p.contains("battleaxe") || p.contains("berserker_axe")
            || p.contains("claymore") || p.contains("greatsword") || p.contains("halberd") || p.contains("glaive")
            || p.contains("flail") || p.contains("morningstar") || p.contains("mace") || p.contains("hammer")
            || p.contains("chestplate") || p.contains("chest") || p.contains("cuirass") || p.contains("brigandine")
            || p.contains("shield") || p.contains("aegis") || p.contains("heavy_crossbow") || p.contains("lance")
            || p.contains("pike")) {
            return true;
        }
        return tier >= 5 && "armor".equals(kind);
    }

    public static boolean requiresHeavyHammer(ForgingRecipe recipe) {
        if (recipe.stages().heavyHammer() != null) {
            return recipe.stages().heavyHammer();
        }
        return requiresHeavyHammer(BuiltInRegistries.ITEM.getKey(recipe.result()).getPath(), recipe.kind(), recipe.tier());
    }

    public static boolean requiresHeavyHammer(ItemStack blank) {
        if (!isBlank(blank)) {
            return false;
        }
        CompoundTag t = workTag(blank);
        if (t.contains("needs_heavy")) {
            return t.getBoolean("needs_heavy");
        }
        Work w = read(blank);
        if (w != null) {
            return requiresHeavyHammer(w.recipe().getPath(), t.getInt("target_balance") >= 3 ? "shield" : "weapon", tier(blank));
        }
        return false;
    }

    public static Item requiredHammerItem(ForgingRecipe recipe) {
        return requiresHeavyHammer(recipe) ? ModItems.HEAVY_FORGE_HAMMER : ModItems.FORGE_HAMMER;
    }

    public static Item requiredHammerItem(ItemStack blank) {
        return requiresHeavyHammer(blank) ? ModItems.HEAVY_FORGE_HAMMER : ModItems.FORGE_HAMMER;
    }

    public static boolean matchesRequiredHammer(ItemStack blank, ItemStack held) {
        if (!(held.getItem() instanceof com.example.mod_template.forge.ForgeHammerItem hammer)) {
            return false;
        }
        return hammer.isHeavy() == requiresHeavyHammer(blank);
    }

    /** Legacy helper mapped cleanly onto the 2-hammer system (1 = Light Hammer, 3 = Heavy Sledgehammer). */
    public static int requiredForce(String itemPath, String kind, int complexity) {
        return requiresHeavyHammer(itemPath, kind, complexity >= 3 ? 5 : 2) ? 3 : 1;
    }

    /** Legacy helper mapped cleanly onto the 2-hammer system (1 = Light Hammer, 3 = Heavy Sledgehammer). */
    public static int requiredBalance(String itemPath, String kind, int tier) {
        return requiresHeavyHammer(itemPath, kind, tier) ? 3 : 1;
    }

    public static int requiredForce(ForgingRecipe recipe) {
        return requiresHeavyHammer(recipe) ? 3 : 1;
    }

    public static int requiredBalance(ForgingRecipe recipe) {
        return requiresHeavyHammer(recipe) ? 3 : 1;
    }

    public static int targetForce(ItemStack stack) {
        return requiresHeavyHammer(stack) ? 3 : 1;
    }

    public static int targetBalance(ItemStack stack) {
        return requiresHeavyHammer(stack) ? 3 : 1;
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
        return 1;
    }

    /** Highest individual star quality (1..4) among all materials welded into a blank (1 for plain unstarred metal). */
    public static int maxMaterialStar(ItemStack stack) {
        if (!isBlank(stack)) {
            int s = CropQuality.readFromStack(stack).level();
            return s > 0 ? s : 1;
        }
        int stored = workTag(stack).getInt("max_mat_star");
        if (stored >= 1 && stored <= 4) {
            return stored;
        }
        Work w = read(stack);
        return w == null ? 1 : Mth.clamp(Math.round(w.material()), 1, 4);
    }

    /**
     * Normalized 0..1 difficulty escalation driven by high-star / Legendary forging materials:
     * <ul>
     *   <li>Plain / ★★ alloys: {@code 0.0} (baseline);</li>
     *   <li>Mixed ★★★ or a single ★★★★ Legendary ingot: {@code 0.25..0.65};</li>
     *   <li>Full ★★★★ Legendary alloys: {@code 0.85..1.0} (harder, brisker minigames with extra tempering/quench).</li>
     * </ul>
     */
    public static float materialDifficulty(float materialStars, int maxMatStar) {
        float avgTerm = Mth.clamp((materialStars - 2.0f) / 2.0f, 0f, 1f);
        float peakTerm = maxMatStar >= 4 ? 0.35f : maxMatStar == 3 ? 0.15f : 0f;
        if (avgTerm <= 0.02f && peakTerm <= 0f) {
            return 0f;
        }
        return Mth.clamp(avgTerm * 0.80f + peakTerm, 0f, 1f);
    }

    public static float materialDifficulty(ItemStack stack) {
        if (isBlank(stack)) {
            Work w = read(stack);
            return w == null ? 0f : materialDifficulty(w.material(), maxMaterialStar(stack));
        }
        int stars = CropQuality.readFromStack(stack).level();
        return stars >= 3 ? materialDifficulty((float) stars, stars) : 0f;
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

    /** Number of marking strikes for a blank (equals {@code strikes} when datapack sets {@code tempering: 0}). */
    public static int marksOf(ItemStack blank) {
        Work w = isBlank(blank) ? read(blank) : null;
        if (w == null) {
            return 1;
        }
        return temperingStagesFor(blank) <= 0 ? Math.max(1, w.strikes()) : marksOf(w.strikes());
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

    /** Tier-aware mastery curve: standard {@code x^1.22}, Epic (tier 4) {@code x^1.30}, Legendary (tier 5+) {@code x^1.40}. */
    public static float effectiveForgingScore(float averageAccuracy, float scorch, int tier) {
        float adj = Mth.clamp(averageAccuracy - scorchAccuracyPenalty(scorch), 0f, 1f);
        double exp = tier >= 5 ? 1.40 : tier == 4 ? 1.30 : 1.22;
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

    private record MaterialGrade(float average, int peak) {}

    /** Preview the same stacks that the next weld will consume, without touching the anvil. */
    public static int previewStarCap(ForgingRecipe recipe, List<ItemStack> materials, long now) {
        List<ItemStack> copies = new java.util.ArrayList<>(materials.size());
        for (ItemStack stack : materials) {
            copies.add(stack.copy());
        }
        return materialStarCap(grade(recipe, ForgingRecipes.takeToForge(recipe, copies, now)).average());
    }

    private static MaterialGrade grade(ForgingRecipe recipe, List<ItemStack> taken) {
        float stars = 0;
        int counted = 0;
        boolean gradedBase = false;
        float oreStars = 0;
        int ores = 0;
        float extraStars = 0;
        int extras = 0;
        int maxStar = 0;
        ForgingRecipe.Part ore = recipe.orePart();
        boolean skippedBase = false;
        for (ItemStack m : taken) {
            if (recipe.base() != null && m.is(recipe.base()) && !skippedBase) {
                skippedBase = true;
                continue;
            }
            if (m.is(recipe.metal())) {
                float s = Alloys.starsOf(m);
                gradedBase |= Alloys.isExplicitlyGraded(m);
                stars += s * m.getCount();
                counted += m.getCount();
                maxStar = Math.max(maxStar, Math.round(s));
            } else if (ore != null && ore.test(m)) {
                float s = Alloys.starsOf(m);
                oreStars += s * m.getCount();
                ores += m.getCount();
                maxStar = Math.max(maxStar, Math.round(s));
            } else if (Alloys.isExplicitlyGraded(m)) {
                // Explicitly starred secondary metals/gems (e.g. ★★★★ diamond or secondary ingot) also enrich the blank
                float s = Alloys.starsOf(m);
                extraStars += s * m.getCount();
                extras += m.getCount();
                maxStar = Math.max(maxStar, Math.round(s));
            }
        }
        float materialAvg;
        if (ores > 0) {
            // The alloy sets the grade for ordinary vanilla stock. For mixed graded stock,
            // count every ingot so one exceptional ingot cannot stand in for the whole batch.
            float oreAvg = oreStars / ores;
            materialAvg = gradedBase ? Alloys.blend(stars / counted, oreAvg) : oreAvg;
        } else if (counted > 0) {
            materialAvg = stars / counted;
        } else {
            materialAvg = 1.0f;
        }
        if (extras > 0) {
            float extraAvg = extraStars / extras;
            materialAvg = (ores > 0 || counted > 0) ? (0.75f * materialAvg + 0.25f * extraAvg) : extraAvg;
        }
        if (maxStar <= 0) {
            maxStar = Math.max(1, Math.min(4, Math.round(materialAvg)));
        }
        return new MaterialGrade(materialAvg, maxStar);
    }

    /** The materials taken off the anvil become one blank. */
    public static ItemStack makeBlank(ForgingRecipe recipe, List<ItemStack> taken, boolean smith, HolderLookup.Provider registries) {
        MaterialGrade grade = grade(recipe, taken);
        float materialAvg = grade.average();
        ItemStack blank = new ItemStack(ModItems.FORGE_BLANK);
        int comp = complexityOf(recipe).level();
        int totalStrikes = recipe.stages().customStrikes() > 0 ? recipe.stages().customStrikes()
            : (recipe.strikes() > 0 ? recipe.strikes() : strikesFor(recipe.tier(), comp));
        write(blank, new Work(BuiltInRegistries.ITEM.getKey(recipe.result()), recipe.metal(), totalStrikes, 0, 0,
            materialAvg, smith, null));
        boolean needsHeavy = requiresHeavyHammer(recipe);
        int peakStar = grade.peak();
        ForgeFlame[] seq = flameSequence(recipe);
        int[] flameIds = new int[seq.length];
        for (int i = 0; i < seq.length; i++) {
            flameIds[i] = seq[i].id();
        }
        int temperStages = temperingStagesFor(recipe, materialAvg);
        boolean midQuenchEn = requiresMidQuench(recipe);
        boolean finalQuenchEn = requiresFinalQuench(recipe);
        boolean optSharpen = requiresSharpen(recipe);
        boolean optOil = requiresOil(recipe);
        editWork(blank, t -> {
            t.putInt("tier", recipe.tier());
            t.putInt("complexity", comp);
            t.putInt("recipe_level", recipe.level());
            t.putInt("max_mat_star", peakStar);
            t.putBoolean("needs_heavy", needsHeavy);
            t.putInt("target_force", needsHeavy ? 3 : 1);
            t.putInt("target_balance", needsHeavy ? 3 : 1);
            t.putIntArray("flame_seq", flameIds);
            t.putInt("temper_stages", temperStages);
            t.putBoolean("mid_quench_en", midQuenchEn);
            t.putBoolean("final_quench_en", finalQuenchEn);
            t.putBoolean("opt_sharpen", optSharpen);
            t.putBoolean("opt_oil", optOil);
            t.putInt("heated_flame", ForgeFlame.COAL.id());
            t.putBoolean("needs_reheat", false);
            t.putBoolean("needs_mid_quench", false);
            t.putInt("mid_quench_dips", 0);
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
        boolean q = quenched;
        float seat = 1f;
        boolean needSharpen = requiresSharpen(blade);
        boolean needOil = requiresOil(blade);
        if (!needSharpen && !needOil) {
            editWork(blade, t -> {
                t.putBoolean("bare", false);
                t.remove("loose");
                t.putBoolean("quenched_out", q);
                t.putFloat("seat_out", seat);
                t.remove("finish_phase");
            });
            ForgeMetalLogic.clearStackTemperature(blade);
            return finalizePiece(blade, 0, registries);
        }
        String nextPhase = needSharpen ? PHASE_SHARPEN : PHASE_OIL;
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

    /** Completes the mandatory Grindstone sharpening stage (grade 1..3) and advances the blank to mandatory oiling (if enabled). */
    public static void completeSharpen(ItemStack blank, int grade) {
        if (!needsSharpen(blank) || grade <= 0) {
            return;
        }
        int g = Math.max(1, Math.min(3, grade));
        boolean oilNext = requiresOil(blank);
        editWork(blank, t -> {
            t.putInt("sharpen_grade", g);
            if (oilNext) {
                t.putString("finish_phase", PHASE_OIL);
            } else {
                t.remove("finish_phase");
            }
        });
    }

    /**
     * Completes the mandatory Forge Oil stage (grade 1..3, or 0 when oiling is skipped by datapack) and transforms
     * the finished blank into the actual weapon, armor piece, or shield with full rolled level, staged stars, baked perks,
     * sharpening buff, optional oil coat, and signature.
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
        boolean applyOil = oilGrade > 0;
        int oGrade = applyOil ? Math.max(1, Math.min(3, oilGrade)) : 0;
        int finishGrade = (sharpGrade > 0 && applyOil)
            ? Math.max(1, Math.min(3, Math.round((sharpGrade + oGrade) / 2.0f)))
            : (sharpGrade > 0 ? Math.max(1, Math.min(3, sharpGrade)) : (applyOil ? oGrade : 3));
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
        if (applyOil) {
            SmithOil.applyOilCoat(piece, oGrade);
        }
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

    /** A new smith taking over unfinished work must supply their own perks. */
    public static void reassignSmith(ItemStack blank, boolean smith) {
        CustomData.update(DataComponents.CUSTOM_DATA, blank, tag -> {
            tag.getCompound(KEY).putBoolean("smith", smith);
            tag.remove(SmithPerks.MARK);
        });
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

    /**
     * Probability (0..1) that an exceptional pure-★★★★ craft ignites the rare Seal of Legend ({@code Печать Легенди}):
     * requires {@code p >= 0.90} (zero scorch, near-flawless forging), scaling from 22% at 0.90 to 50% at 1.00
     * (+10% for a level-100 Grand Forgemaster). Truly rare, never handed out cheaply!
     */
    public static float legendTriggerChance(float p, boolean grandForgemaster) {
        if (p < 0.90f) {
            return 0.0f;
        }
        float t = Mth.clamp((p - 0.90f) / 0.10f, 0f, 1f);
        return 0.22f + 0.28f * t + (grandForgemaster ? 0.10f : 0f);
    }

    /** Why a forged piece did not get its Seal: the metal, the hammering or only luck (a language key). */
    static String missedLegend(ItemStack forged, Work w) {
        float burn = scorch(forged);
        if (remainingStarCap(w.material(), burn) < 4) {
            return burn > 0f && starCap(w) >= 4 ? "message.mod_template.forge.missed_legend.scorch"
                : "message.mod_template.forge.missed_legend.metal";
        }
        return effectiveForgingScore(w.averageAccuracy(), burn, tier(forged)) < 0.90f
            ? "message.mod_template.forge.missed_legend" : "message.mod_template.forge.missed_legend.luck";
    }

    /** As {@link #roll(ItemStack, int, net.minecraft.util.RandomSource)}, noting who forged it for the finished piece. */
    public static void roll(ItemStack forged, int makerLevel, String makerName, net.minecraft.util.RandomSource random) {
        roll(forged, makerLevel, makerName, random, false);
    }

    /** Internal/test hook allowing deterministic Seal ignition while gameplay uses {@link #legendTriggerChance}. */
    static void roll(ItemStack forged, int makerLevel, String makerName, net.minecraft.util.RandomSource random, boolean forceLegend) {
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
        int stage = scorchStage(burn);
        int cap = remainingStarCap(w.material(), burn);
        // Master's Touch: a skilled Blacksmith with Master's Mark (lvl 60/85+) forging plain unstarred ★ metal flawlessly
        // with zero scorch can elevate it to ★★ — NEVER to ★★★ or ★★★★ (those strictly require graded materials!).
        int mastersRank = SmithPerks.mark(forged, "masters_mark");
        if (w.smith() && cap == 1 && stage == 0 && mastersRank > 0) {
            float masterThreshold = mastersRank >= 2 ? 0.80f : 0.88f;
            if (p >= masterThreshold) {
                cap = 2;
            }
        }
        int stars;
        if (!w.smith()) {
            stars = 0;
        } else if (cap >= 4) {
            boolean grand = SmithPerks.mark(forged, "grand_forgemaster") > 0;
            float chance = legendTriggerChance(p, grand);
            if (chance > 0f && (forceLegend || random.nextFloat() < chance)) {
                stars = 4;
            } else {
                stars = rollStars(p, 3, random.nextGaussian());
            }
        } else {
            stars = rollStars(p, cap, random.nextGaussian());
        }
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
     * Skill-and-material star roll for a forging minigame graded {@code p} (0..1) capped strictly at {@code cap} (1..4):
     * <ul>
     *   <li>Materials define the exact ceiling ({@code cap}): plain metal caps at {@code ★★} (never Blue {@code ★★★}!),
     *       Blue ({@code SELECT}) unlocks {@code ★★★}, and Gold ({@code PURE}) unlocks {@code ★★★★} + Seal of Legend;</li>
     *   <li>Minigame precision {@code p} determines how closely the forged piece reaches that material ceiling.</li>
     * </ul>
     */
    public static int rollStars(float p, int cap, double g) {
        int c = Math.max(1, Math.min(4, cap));
        double q = Math.max(0, Math.min(1, p));
        if (c == 1) {
            return 1;
        }
        if (c == 2) {
            return q + g * 0.04 >= 0.55 ? 2 : 1;
        }
        if (c == 3) {
            double v = q + g * 0.035;
            return v >= 0.78 ? 3 : v >= 0.42 ? 2 : 1;
        }
        // cap == 4 (Pure Gold materials): requires >= 0.90 precision (never luck-rolled on sloppy play)
        if (q >= 0.90 - 1e-5) {
            return 4;
        }
        double v = q + g * 0.03;
        return v >= 0.68 ? 3 : v >= 0.38 ? 2 : 1;
    }

    /**
     * The most stars these materials allow (strictly governed by material quality):
     * Plain/Unstarred or Fractured (&lt;1.5) → ★, Graded ★★ (1.5–2.49) → ★★, Select ★★★ (2.5–3.84) → ★★★,
     * Pure Legendary ★★★★ (&ge;3.85) → ★★★★ (no sneaking 1 lucky ingot into plain metal!).
     */
    public static int starCap(Work w) {
        return materialStarCap(w.material());
    }

    public static int remainingStarCap(float material, float scorch) {
        return Math.min(materialStarCap(material), Math.max(1, 4 - scorchStage(scorch)));
    }

    private static int materialStarCap(float m) {
        if (m >= 3.85f) {
            return 4;
        }
        if (m >= 2.5f) {
            return 3;
        }
        if (m >= 1.5f) {
            return 2;
        }
        return 1;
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
        int cap = starCap(w);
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

    /**
     * Blacksmith XP for completing a forge blank — tuned to the 100+12·L² curve so active play reaches
     * level 40 in ~1 week (~80 crafts) and level 100 in ~1 month (~370 crafts), while strongly rewarding forging
     * diverse weapons, shields, and armor ({@code ×2.0 XP} on first craft of each blueprint, tapering on back-to-back repeats).
     */
    public static void award(ServerPlayer player, ForgingRecipe recipe, Work w) {
        int lvl = recipe.level();
        int base;
        if (recipe.tier() <= 2) {
            base = 900 + Math.max(0, lvl) * 30;
        } else if (recipe.tier() == 3) {
            base = 2400 + Math.max(0, lvl - 20) * 35;
        } else if (recipe.tier() == 4) {
            base = 5000 + Math.max(0, lvl - 40) * 55;
        } else {
            base = 8800 + Math.max(0, lvl - 60) * 110;
        }
        float accScale = 0.55f + 0.55f * Mth.clamp(w.averageAccuracy(), 0f, 1f);
        boolean heavyOrArmor = "armor".equals(recipe.kind()) || complexityOf(recipe) == ItemComplexity.HEAVY;
        float effortScale = heavyOrArmor ? 1.15f : 1.0f;
        float matScale = w.material() >= 3.85f ? 1.35f : w.material() >= 2.5f ? 1.15f : 1.0f;
        int smithLvl = com.example.mod_template.unlock.Unlocks.level(player, Profession.BLACKSMITH);
        int over = Math.max(0, smithLvl - Math.max(lvl, Math.max(0, recipe.tier() - 2) * 20) - 25);
        float taper = Math.max(0.30f, 1.0f - over * 0.025f);
        SmithData.MasteryResult mastery = SmithData.of(player).recordForgedRecipe(recipe.id());
        float varietyScale = SmithData.varietyMultiplier(mastery.firstTime(), mastery.recentMatches());
        int xp = Math.max(25, Math.round(base * accScale * effortScale * matScale * taper * varietyScale));
        ProfessionXp.award(player, Profession.BLACKSMITH, xp);
        com.example.mod_template.profession.Deed.FORGED.done(player);
        if (mastery.firstTime()) {
            com.example.mod_template.profession.Deed.BLUEPRINTS.done(player);
            int total = Math.max(mastery.totalUnique(), ForgingRecipes.SERVER.all().size());
            player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.55f, 1.42f);
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                "message.mod_template.forge.first_craft",
                recipe.result().getDescription().copy().withStyle(net.minecraft.ChatFormatting.GOLD),
                mastery.totalUnique(), total).withStyle(net.minecraft.ChatFormatting.YELLOW));
        } else if (mastery.recentMatches() == 2) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                "message.mod_template.forge.repeat_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    /**
     * Announces a newly forged {@code ★★★★} Legendary item in server chat with dual opt-out:
     * <ul>
     *   <li>If the crafter disabled {@code /smith legend broadcast off}, nothing is sent to other players (only a subtle
     *       private confirmation with a 1-click re-enable link is shown to the crafter);</li>
     *   <li>Otherwise, every online player who has {@code /smith legend chat on} receives a golden announcement with item
     *       tooltip hover and a 1-click mute button.</li>
     * </ul>
     */
    public static void broadcastLegendary(ServerPlayer crafter, ItemStack finished) {
        if (crafter == null || finished.isEmpty() || crafter.getServer() == null) {
            return;
        }
        if (CropQuality.readFromStack(finished).level() < 4) {
            return;
        }
        com.example.mod_template.profession.Deed.LEGENDS.done(crafter);
        SmithData crafterData = SmithData.of(crafter);
        if (!crafterData.announceOwn()) {
            var enableBtn = net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.btn_enable_own")
                .withStyle(s -> s.withColor(net.minecraft.ChatFormatting.GRAY)
                    .withUnderlined(true)
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/smith legend broadcast on"))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                        net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                        net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.enable_own_hover"))));
            crafter.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                "chat.mod_template.legend.private", finished.getDisplayName())
                .withStyle(net.minecraft.ChatFormatting.GOLD)
                .append(net.minecraft.network.chat.Component.literal(" "))
                .append(enableBtn));
            return;
        }
        var baseMsg = net.minecraft.network.chat.Component.translatable(
            "chat.mod_template.legend.forged",
            crafter.getDisplayName().copy().withStyle(net.minecraft.ChatFormatting.YELLOW, net.minecraft.ChatFormatting.BOLD),
            finished.getDisplayName())
            .withStyle(net.minecraft.ChatFormatting.GOLD);
        var listenerMute = net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.btn_mute")
            .withStyle(s -> s.withColor(net.minecraft.ChatFormatting.DARK_GRAY)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                    net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/smith legend chat off"))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                    net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.mute_hover"))));
        var crafterHide = net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.btn_hide_own")
            .withStyle(s -> s.withColor(net.minecraft.ChatFormatting.DARK_GRAY)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                    net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/smith legend broadcast off"))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                    net.minecraft.network.chat.Component.translatable("chat.mod_template.legend.hide_own_hover"))));
        for (ServerPlayer listener : crafter.getServer().getPlayerList().getPlayers()) {
            boolean isSelf = listener.getUUID().equals(crafter.getUUID());
            if (!isSelf && !SmithData.of(listener).receiveLegendChat()) {
                continue;
            }
            listener.sendSystemMessage(baseMsg.copy()
                .append(net.minecraft.network.chat.Component.literal(" "))
                .append(isSelf ? crafterHide : listenerMute));
            if (!isSelf) {
                listener.playNotifySound(net.minecraft.sounds.SoundEvents.BELL_RESONATE,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.32f, 1.45f);
            }
        }
    }
}

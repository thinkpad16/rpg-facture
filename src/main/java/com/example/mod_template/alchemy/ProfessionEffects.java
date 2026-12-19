package com.example.mod_template.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.profession.Profession;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potion;
import org.jetbrains.annotations.Nullable;

/**
 * Focused single-buff profession effects and matching {@link Potion} registrations, plus rarer high-tier multi-buff
 * Grand Elixirs combining 4 synergistic effects in one flask. Brewed through the integrated
 * {@code potions_ld:potion_brewing} table so {@link PotionGrade}, stirring quality, {@link Alchemy.Brewer} perks,
 * and {@link AlembicBlockEntity} concentration scale every effect automatically.
 */
public final class ProfessionEffects {

    /** Base duration of each focused single-buff potion (5 minutes; up to 8 min at Perfect grade). */
    public static final int BASE_DURATION_TICKS = 20 * 60 * 5;
    /** Base duration of each high-tier multi-buff Grand Elixir (6 minutes; up to ~9.5 min at Perfect grade). */
    public static final int GRAND_DURATION_TICKS = 20 * 60 * 6;
    /** Extra profession experience percent of {@link #CRAFTSMEN_INSIGHT}: flat, whatever the effect level. */
    public static final int XP_PERCENT = 20;
    /** The same in a Grand Elixir. */
    public static final int XP_PERCENT_GRAND = 15;

    // 11 focused single-buff effects (each gives ONE clear mechanical bonus)
    public static Holder<MobEffect> SMITHS_PRECISION;
    public static Holder<MobEffect> THERMAL_HOLD;
    public static Holder<MobEffect> SCORCH_WARD;
    public static Holder<MobEffect> CRAFTSMEN_INSIGHT;
    /** The same insight as given by a Grand Elixir (+15% instead of +20%); one effect never stacks with the other. */
    public static Holder<MobEffect> CRAFTSMEN_INSIGHT_GRAND;
    public static Holder<MobEffect> MINERS_FOCUS;
    public static Holder<MobEffect> MINERS_GREED;
    public static Holder<MobEffect> HERBALISTS_SIGHT;
    public static Holder<MobEffect> HARVEST_BLESSING;
    public static Holder<MobEffect> JEWELERS_EYE;
    public static Holder<MobEffect> CHEFS_PALATE;
    public static Holder<MobEffect> ALCHEMISTS_CLARITY;

    // 11 single-buff potions
    public static Holder<Potion> SMITHS_PRECISION_POTION;
    public static Holder<Potion> THERMAL_HOLD_POTION;
    public static Holder<Potion> SCORCH_WARD_POTION;
    public static Holder<Potion> CRAFTSMEN_INSIGHT_POTION;
    public static Holder<Potion> MINERS_FOCUS_POTION;
    public static Holder<Potion> MINERS_GREED_POTION;
    public static Holder<Potion> HERBALISTS_SIGHT_POTION;
    public static Holder<Potion> HARVEST_BLESSING_POTION;
    public static Holder<Potion> JEWELERS_EYE_POTION;
    public static Holder<Potion> CHEFS_PALATE_POTION;
    public static Holder<Potion> ALCHEMISTS_CLARITY_POTION;

    // 3 high-tier multi-buff Grand Elixirs (lvl 65 / 70 / 75)
    public static Holder<Potion> GRAND_BLACKSMITH_ELIXIR;
    public static Holder<Potion> GRAND_GATHERER_ELIXIR;
    public static Holder<Potion> GRAND_ARTISAN_ELIXIR;

    private static List<Holder<Potion>> allPotions = List.of();
    private static boolean initialized;

    private ProfessionEffects() {
    }

    /** Registers all effects and potions during mod init (kept out of static init for unbootstrapped JUnit tests). */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        SMITHS_PRECISION = effect("smiths_precision", 0xF28A24);
        THERMAL_HOLD = effect("thermal_hold", 0xE84C1C);
        SCORCH_WARD = effect("scorch_ward", 0xD45E2A);
        CRAFTSMEN_INSIGHT = effect("craftsmen_insight", 0xF5C836);
        CRAFTSMEN_INSIGHT_GRAND = effect("craftsmen_insight_grand", 0xF5C836);
        MINERS_FOCUS = effect("miners_focus", 0x4EAEE0);
        MINERS_GREED = effect("miners_greed", 0x2EC49A);
        HERBALISTS_SIGHT = effect("herbalists_sight", 0x4EC258);
        HARVEST_BLESSING = effect("harvest_blessing", 0xEBC638);
        JEWELERS_EYE = effect("jewelers_eye", 0xE25CC8);
        CHEFS_PALATE = effect("chefs_palate", 0xC83A44);
        ALCHEMISTS_CLARITY = effect("alchemists_clarity", 0x8F4AE0);

        SMITHS_PRECISION_POTION = potion("smiths_precision", SMITHS_PRECISION);
        THERMAL_HOLD_POTION = potion("thermal_hold", THERMAL_HOLD);
        SCORCH_WARD_POTION = potion("scorch_ward", SCORCH_WARD);
        CRAFTSMEN_INSIGHT_POTION = potion("craftsmen_insight", CRAFTSMEN_INSIGHT);
        MINERS_FOCUS_POTION = potion("miners_focus", MINERS_FOCUS);
        MINERS_GREED_POTION = potion("miners_greed", MINERS_GREED);
        HERBALISTS_SIGHT_POTION = potion("herbalists_sight", HERBALISTS_SIGHT);
        HARVEST_BLESSING_POTION = potion("harvest_blessing", HARVEST_BLESSING);
        JEWELERS_EYE_POTION = potion("jewelers_eye", JEWELERS_EYE);
        CHEFS_PALATE_POTION = potion("chefs_palate", CHEFS_PALATE);
        ALCHEMISTS_CLARITY_POTION = potion("alchemists_clarity", ALCHEMISTS_CLARITY);

        GRAND_BLACKSMITH_ELIXIR = grandPotion("grand_blacksmith_elixir",
            SMITHS_PRECISION, THERMAL_HOLD, SCORCH_WARD, CRAFTSMEN_INSIGHT_GRAND);
        GRAND_GATHERER_ELIXIR = grandPotion("grand_gatherer_elixir",
            MINERS_FOCUS, MINERS_GREED, HERBALISTS_SIGHT, CRAFTSMEN_INSIGHT_GRAND);
        GRAND_ARTISAN_ELIXIR = grandPotion("grand_artisan_elixir",
            JEWELERS_EYE, CHEFS_PALATE, ALCHEMISTS_CLARITY, HARVEST_BLESSING);

        allPotions = List.of(
            SMITHS_PRECISION_POTION, THERMAL_HOLD_POTION, SCORCH_WARD_POTION, CRAFTSMEN_INSIGHT_POTION,
            MINERS_FOCUS_POTION, MINERS_GREED_POTION, HERBALISTS_SIGHT_POTION, HARVEST_BLESSING_POTION,
            JEWELERS_EYE_POTION, CHEFS_PALATE_POTION, ALCHEMISTS_CLARITY_POTION,
            GRAND_BLACKSMITH_ELIXIR, GRAND_GATHERER_ELIXIR, GRAND_ARTISAN_ELIXIR
        );
    }

    public static List<Holder<Potion>> allPotions() {
        return allPotions;
    }

    private static Holder<MobEffect> effect(String id, int color) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, ModTemplate.id(id),
            new MobEffect(MobEffectCategory.BENEFICIAL, color) { });
    }

    private static Holder<Potion> potion(String id, Holder<MobEffect> effect) {
        return Registry.registerForHolder(BuiltInRegistries.POTION, ModTemplate.id(id),
            new Potion(id, new MobEffectInstance(effect, BASE_DURATION_TICKS)));
    }

    @SafeVarargs
    private static Holder<Potion> grandPotion(String id, Holder<MobEffect>... effects) {
        MobEffectInstance[] instances = new MobEffectInstance[effects.length];
        for (int i = 0; i < effects.length; i++) {
            instances[i] = new MobEffectInstance(effects[i], GRAND_DURATION_TICKS);
        }
        return Registry.registerForHolder(BuiltInRegistries.POTION, ModTemplate.id(id), new Potion(id, instances));
    }

    /** Active tier (0 when absent, 1 for I, 2 for II, ...). */
    public static int level(@Nullable LivingEntity entity, @Nullable Holder<MobEffect> effect) {
        if (entity == null || effect == null) {
            return 0;
        }
        MobEffectInstance inst = entity.getEffect(effect);
        return inst == null ? 0 : Math.max(1, inst.getAmplifier() + 1);
    }

    /** Scales {@code amount} by active {@link #CRAFTSMEN_INSIGHT}: a flat +20% (+15% from a Grand Elixir), not growing with the level. */
    public static int scaleXp(@Nullable LivingEntity entity, Profession profession, int amount) {
        if (amount <= 0) {
            return 0;
        }
        int pct = xpPercent(entity);
        if (pct <= 0) {
            return amount;
        }
        return amount + Math.max(1, Math.round(amount * pct / 100f));
    }

    /** The flat experience bonus percent of an active Craftsmen's Insight: 20, or 15 when only a Grand Elixir gives it; 0 when none. */
    public static int xpPercent(@Nullable LivingEntity entity) {
        if (entity == null || CRAFTSMEN_INSIGHT == null) {
            return 0;
        }
        if (entity.hasEffect(CRAFTSMEN_INSIGHT)) {
            return XP_PERCENT;
        }
        return entity.hasEffect(CRAFTSMEN_INSIGHT_GRAND) ? XP_PERCENT_GRAND : 0;
    }

    /** Extra {@link CraftGame} ease bonus for the minigame's focused precision/ease potion. */
    public static float craftEaseBonus(@Nullable LivingEntity entity, int kind) {
        return switch (kind) {
            case CraftGame.STIR, CraftGame.GRIND, CraftGame.DISTILL, CraftGame.RUNES ->
                0.12f * level(entity, ALCHEMISTS_CLARITY);
            case CraftGame.PAN, CraftGame.POLISH ->
                0.12f * level(entity, MINERS_FOCUS);
            case CraftGame.CUT, CraftGame.ENGRAVE ->
                0.14f * level(entity, JEWELERS_EYE);
            case CraftGame.SET ->
                Math.max(0.14f * level(entity, JEWELERS_EYE), 0.12f * level(entity, SMITHS_PRECISION));
            case CraftGame.SHARPEN, CraftGame.OIL ->
                0.12f * level(entity, SMITHS_PRECISION);
            default -> 0f;
        };
    }

    // ---- Blacksmith forging factors (pure helpers for server, client & tests)

    /** Cooling rate multiplier on the anvil under {@link #THERMAL_HOLD} (1.0 normal, -18%/tier, floor 0.35). */
    public static float anvilCoolFactor(int thermalLevel) {
        return thermalLevel <= 0 ? 1f : Mth.clamp(1f - 0.18f * thermalLevel, 0.35f, 1f);
    }

    /** Overheat scorch accumulation multiplier under {@link #SCORCH_WARD} (1.0 normal, -40%/tier, floor 0.15). */
    public static float scorchResistFactor(int wardLevel) {
        return wardLevel <= 0 ? 1f : Mth.clamp(1f - 0.40f * wardLevel, 0.15f, 1f);
    }

    /** Forging mark / temper window size multiplier under {@link #SMITHS_PRECISION} (1.0 normal, +12%/tier, cap 1.48). */
    public static float forgeSizeFactor(int precisionLevel) {
        return precisionLevel <= 0 ? 1f : Mth.clamp(1f + 0.12f * precisionLevel, 1f, 1.48f);
    }

    /** Forging mark time multiplier under {@link #SMITHS_PRECISION} (1.0 normal, +10%/tier, cap 1.40). */
    public static float forgeTimeFactor(int precisionLevel) {
        return precisionLevel <= 0 ? 1f : Mth.clamp(1f + 0.10f * precisionLevel, 1f, 1.40f);
    }

    /** Tooltip translation key for a profession effect, or null if unrelated. */
    @Nullable
    public static String tooltipKey(@Nullable Holder<MobEffect> effect) {
        if (!initialized || effect == null) return null;
        MobEffect v = effect.value();
        if (v == SMITHS_PRECISION.value()) return "tooltip.mod_template.effect.smiths_precision";
        if (v == THERMAL_HOLD.value()) return "tooltip.mod_template.effect.thermal_hold";
        if (v == SCORCH_WARD.value()) return "tooltip.mod_template.effect.scorch_ward";
        if (v == CRAFTSMEN_INSIGHT.value() || v == CRAFTSMEN_INSIGHT_GRAND.value()) return "tooltip.mod_template.effect.craftsmen_insight";
        if (v == MINERS_FOCUS.value()) return "tooltip.mod_template.effect.miners_focus";
        if (v == MINERS_GREED.value()) return "tooltip.mod_template.effect.miners_greed";
        if (v == HERBALISTS_SIGHT.value()) return "tooltip.mod_template.effect.herbalists_sight";
        if (v == HARVEST_BLESSING.value()) return "tooltip.mod_template.effect.harvest_blessing";
        if (v == JEWELERS_EYE.value()) return "tooltip.mod_template.effect.jewelers_eye";
        if (v == CHEFS_PALATE.value()) return "tooltip.mod_template.effect.chefs_palate";
        if (v == ALCHEMISTS_CLARITY.value()) return "tooltip.mod_template.effect.alchemists_clarity";
        return null;
    }

    /** Numeric percentage argument displayed in the single-line tooltip for {@code effect} at {@code tier} (1 = I). */
    public static int tooltipPercent(@Nullable Holder<MobEffect> effect, int tier) {
        if (!initialized || effect == null || tier <= 0) return 0;
        MobEffect v = effect.value();
        if (v == SMITHS_PRECISION.value()) return Math.min(48, 12 * tier);
        if (v == THERMAL_HOLD.value()) return Math.min(65, 18 * tier);
        if (v == SCORCH_WARD.value()) return Math.min(85, 40 * tier);
        if (v == CRAFTSMEN_INSIGHT.value()) return XP_PERCENT;
        if (v == CRAFTSMEN_INSIGHT_GRAND.value()) return XP_PERCENT_GRAND;
        if (v == MINERS_FOCUS.value()) return 12 * tier;
        if (v == MINERS_GREED.value()) return 14 * tier;
        if (v == HERBALISTS_SIGHT.value()) return 16 * tier;
        if (v == HARVEST_BLESSING.value()) return 12 * tier;
        if (v == JEWELERS_EYE.value()) return 14 * tier;
        if (v == CHEFS_PALATE.value()) return 12 * tier;
        if (v == ALCHEMISTS_CLARITY.value()) return 12 * tier;
        return 0;
    }
}

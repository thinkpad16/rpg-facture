package com.example.mod_template.gather;

import com.example.mod_template.herb.HerbQuality;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Single server-authoritative source of truth for Gatherer minigame difficulty,
 * 100-point scoring (60 accuracy + 25 rhythm/speed + 15 clean series),
 * typical tier ceiling, single exceptional {@link HerbQuality#PRISTINE} roll,
 * and Vitality Bush 1% seed drop rate across all 7 plant families.
 */
public final class GatherBalance {

    /** Base action count per tier (0-based: I=3, II=4, III=5, IV=6, V=7). */
    public static final int[] BASE_ACTIONS = {3, 4, 5, 6, 7};

    /** Timing / aim window scale relative to Tier I (100% -> 80%). */
    public static final float[] WINDOW_SCALE = {1.00f, 0.95f, 0.90f, 0.85f, 0.80f};

    /** Minimum 0..100 score (with 0 misses) required to earn the single exceptional PRISTINE roll. */
    public static final int[] EXCEPTIONAL_MIN_SCORE = {90, 92, 94, 96, 97};

    /** Single-roll PRISTINE probability after a clean, high-accuracy manual harvest (I 5% .. V 1%). */
    public static final double[] EXCEPTIONAL_PRISTINE_CHANCE = {0.05, 0.04, 0.03, 0.02, 0.01};

    /** Target ticks per moss spot (timer starts on 1st cut): 1.40s (T1) down to 1.00s (T4). */
    public static final int[] MOSS_TARGET_TICKS_PER_SPOT = {28, 25, 23, 20};

    /** Exact Vitality Bush seed drop chance per completed harvest (1%). */
    public static final double VITALITY_SEED_CHANCE = 0.01;

    /** Bounded server-side lag compensation window in ticks for moving targets (never trusts client time). */
    public static final int SERVER_LAG_LOOKBACK_TICKS = 3;

    /** Forgiveness multiplier (+10%) applied to visible target hit radius on server validation. */
    public static final double AIM_FORGIVENESS = 1.10;

    public record ScoreResult(
        int score,
        HerbQuality quality,
        boolean eligibleForExceptional,
        boolean exceptionalWon,
        int requiredScore,
        int misses
    ) { }

    private GatherBalance() {
    }

    public static int clampTier(int tierIndex, int maxLen) {
        return Math.max(0, Math.min(maxLen - 1, tierIndex));
    }

    public static int actionsForTier(int tierIndex) {
        return BASE_ACTIONS[clampTier(tierIndex, BASE_ACTIONS.length)];
    }

    public static float windowScale(int tierIndex) {
        return WINDOW_SCALE[clampTier(tierIndex, WINDOW_SCALE.length)];
    }

    public static int exceptionalMinScore(int tierIndex) {
        return EXCEPTIONAL_MIN_SCORE[clampTier(tierIndex, EXCEPTIONAL_MIN_SCORE.length)];
    }

    public static double exceptionalPristineChance(int tierIndex) {
        return EXCEPTIONAL_PRISTINE_CHANCE[clampTier(tierIndex, EXCEPTIONAL_PRISTINE_CHANCE.length)];
    }

    public static int mossTargetTicksPerSpot(int tierIndex) {
        return MOSS_TARGET_TICKS_PER_SPOT[clampTier(tierIndex, MOSS_TARGET_TICKS_PER_SPOT.length)];
    }

    /**
     * Typical (non-exceptional) quality cap: Tier I -> STANDARD (1), Tier II+ -> CHOICE (2).
     * Even on Tier IV/V, normal harvesting never exceeds CHOICE before the single exceptional PRISTINE roll.
     */
    public static int typicalCeiling(int tierIndex) {
        return tierIndex <= 0 ? HerbQuality.STANDARD.level() : HerbQuality.CHOICE.level();
    }

    /** Computes normalized 0..100 harvest score: 60 accuracy + 25 rhythm/speed + 15 clean series. */
    public static int computeScore(double accuracyAvg, double rhythmAvg, int misses) {
        double acc = Math.max(0.0, Math.min(1.0, accuracyAvg));
        double rhy = Math.max(0.0, Math.min(1.0, rhythmAvg));
        int accPts = (int) Math.round(acc * 60.0);
        int rhyPts = (int) Math.round(rhy * 25.0);
        int seriesPts = misses <= 0 ? 15 : (misses == 1 ? 8 : (misses == 2 ? 3 : 0));
        return Math.max(0, Math.min(100, accPts + rhyPts + seriesPts));
    }

    /** Resolves final {@link HerbQuality} from normalized score, misses, and a single server random roll [0..1). */
    public static ScoreResult resolve(int tierIndex, int score, int misses, double pristineRoll) {
        int clampedScore = Math.max(0, Math.min(100, score));
        int safeMisses = Math.max(0, misses);
        int typicalCap = typicalCeiling(tierIndex);
        HerbQuality base;
        if (clampedScore < 45) {
            base = HerbQuality.CRUSHED;
        } else if (clampedScore < 75) {
            base = HerbQuality.STANDARD;
        } else {
            base = HerbQuality.byLevel(Math.min(typicalCap, HerbQuality.CHOICE.level()));
        }
        int req = exceptionalMinScore(tierIndex);
        boolean eligible = safeMisses == 0 && clampedScore >= req;
        boolean won = eligible && pristineRoll >= 0.0 && pristineRoll < exceptionalPristineChance(tierIndex);
        HerbQuality finalQuality = won ? HerbQuality.PRISTINE : base;
        return new ScoreResult(clampedScore, finalQuality, eligible, won, req, safeMisses);
    }

    /**
     * Resolves quality from cut counts and average rhythm/speed score [0..1].
     * A clean all-PERFECT series with crisp rhythm scores 100 and earns the single exceptional roll;
     * GOOD cuts contribute 62% spatial accuracy so higher tiers (94–97 threshold) demand near-perfect precision.
     */
    public static ScoreResult resolveFromCuts(
        int tierIndex,
        int totalCuts,
        int perfectCuts,
        int misses,
        double rhythmAvg,
        double pristineRoll
    ) {
        int safeTotal = Math.max(1, totalCuts);
        int safePerfect = Math.max(0, Math.min(safeTotal, perfectCuts));
        int goodCuts = safeTotal - safePerfect;
        double accuracyAvg = (safePerfect + goodCuts * 0.62) / safeTotal;
        int score = computeScore(accuracyAvg, rhythmAvg, misses);
        if (rhythmAvg <= 0.15) {
            score = Math.min(score, 74); // severe overtime caps normal run at STANDARD without zeroing drops
        }
        return resolve(tierIndex, score, misses, pristineRoll);
    }

    /**
     * Speed/rhythm factor [0.0..1.0] for Moss harvesting (timer starts on 1st cut).
     * Staying within {@code totalCuts * mossTargetTicksPerSpot(tier)} scores 1.0;
     * overtime gradually reduces quality without zeroing out drops.
     */
    public static double mossRhythmScore(int tierIndex, int totalCuts, long elapsedTicks) {
        int safeCuts = Math.max(1, totalCuts);
        double target = safeCuts * (double) mossTargetTicksPerSpot(tierIndex);
        if (elapsedTicks <= target) {
            return 1.0;
        }
        double overtime = (elapsedTicks - target) / (target * 1.4);
        return Math.max(0.0, 1.0 - overtime);
    }

    /** Default rhythm score [0.0..1.0] derived from miss count for non-timed plants (4+ misses -> 0.0 -> CRUSHED). */
    public static double rhythmFromMisses(int misses) {
        return Math.max(0.0, 1.0 - Math.max(0, misses) * 0.30);
    }

    /** Single server-authoritative 1% Vitality Bush seed roll (independent of fruit count, luck, or satchel). */
    public static int rollVitalitySeed(double roll) {
        return (roll >= 0.0 && roll < VITALITY_SEED_CHANCE) ? 1 : 0;
    }

    /** Sends a clear localized actionbar summary explaining the score and exceptional threshold. */
    public static void sendSummary(ServerPlayer player, ScoreResult res) {
        if (player == null || res == null) {
            return;
        }
        Component msg;
        if (res.quality() == HerbQuality.PRISTINE) {
            msg = Component.translatable("message.mod_template.gather.summary_pristine", res.score())
                .withStyle(ChatFormatting.LIGHT_PURPLE);
        } else if (res.eligibleForExceptional()) {
            msg = Component.translatable("message.mod_template.gather.summary_eligible",
                    Component.translatable(res.quality().translationKey()), res.score())
                .withStyle(ChatFormatting.AQUA);
        } else if (res.quality() == HerbQuality.CHOICE || res.quality() == HerbQuality.STANDARD) {
            msg = Component.translatable("message.mod_template.gather.summary_hint",
                    Component.translatable(res.quality().translationKey()), res.score(), res.requiredScore())
                .withStyle(res.quality() == HerbQuality.CHOICE ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        } else {
            msg = Component.translatable("message.mod_template.gather.summary_crushed", res.score())
                .withStyle(ChatFormatting.RED);
        }
        player.displayClientMessage(msg, true);
    }
}

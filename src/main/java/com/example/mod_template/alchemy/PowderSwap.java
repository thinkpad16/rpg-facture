package com.example.mod_template.alchemy;

import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

/**
 * The arithmetic of the circle's powder swap (four powders of one plant into three of another). Only
 * «Перетворення реагентів» ({@code ore_to_metal}) may spare an input here: rank 2/3 gives each batch a 15/30% chance to
 * take three powders instead of four. «Рівновага стихій» does not apply, so no batch ever costs less than three for three
 * out, and a round trip can never create powder.
 */
public final class PowderSwap {
    public static final int IN = 4;
    public static final int OUT = 3;
    /** The least a batch can ever cost: one powder in for one powder out. */
    public static final int MIN_IN = OUT;

    private PowderSwap() {
    }

    /** Chance (percent) a batch spares one powder at this reagent-perk rank. */
    public static int sparePercent(int rank) {
        return rank >= 2 ? 15 * (rank - 1) : 0;
    }

    /** Expected powders taken by one batch at this reagent-perk rank. */
    public static double expectedPerBatch(int rank) {
        return IN - sparePercent(rank) / 100.0;
    }

    /** Powders taken for {@code n} powders offered; {@code random} null asks only the full price of every batch. */
    public static int cost(int n, int rank, @Nullable RandomSource random) {
        int batches = n / IN;
        if (random == null) {
            return batches * IN;
        }
        int cost = 0;
        for (int i = 0; i < batches; i++) {
            cost += IN - (random.nextInt(100) < sparePercent(rank) ? 1 : 0);
        }
        return cost;
    }

    public static int output(int n) {
        return n / IN * OUT;
    }

    /**
     * Alchemist experience for a swap: small, never above what the mortar gives for the same powders (that is
     * {@code min(40, 2 + count / 2 + grade * 2)}), and none for lossless recycling.
     */
    public static int xp(int grade, int cost, int outCount) {
        return grade <= 0 || outCount <= 0 || cost <= outCount ? 0 : Math.min(4, 1 + grade);
    }
}

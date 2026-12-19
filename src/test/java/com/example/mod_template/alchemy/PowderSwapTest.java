package com.example.mod_template.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

class PowderSwapTest {

    @Test
    void expectedCostPerBatchNeverBelowThreeSevenTenths() {
        assertEquals(4.0, PowderSwap.expectedPerBatch(1), 1e-9);
        assertEquals(3.85, PowderSwap.expectedPerBatch(2), 1e-9);
        assertEquals(3.7, PowderSwap.expectedPerBatch(3), 1e-9);
        assertEquals(3, PowderSwap.MIN_IN);
    }

    @Test
    void simulatedBatchesAndFullStacksAcrossAllRanks() {
        RandomSource random = RandomSource.create(12345);
        for (int rank = 1; rank <= 3; rank++) {
            long taken = 0;
            long made = 0;
            int trials = 20000;
            for (int i = 0; i < trials; i++) {
                int c = PowderSwap.cost(4, rank, random);
                assertTrue(c == 3 || c == 4);
                taken += c;
                made += PowderSwap.output(4);
            }
            double per3 = taken * 3.0 / made;
            assertTrue(per3 >= 3.7 - 0.03, "rank " + rank + " consumed " + per3 + " per 3 out");
            // a full stack: never below three per three out, never above four
            for (int i = 0; i < 200; i++) {
                int cost = PowderSwap.cost(64, rank, random);
                int out = PowderSwap.output(64);
                assertEquals(48, out);
                assertTrue(cost >= out && cost <= 64);
            }
        }
    }

    @Test
    void roundTripNeverCreatesPowderForAnyRankPair() {
        RandomSource random = RandomSource.create(99);
        for (int a = 1; a <= 3; a++) {
            for (int b = 1; b <= 3; b++) {
                for (int i = 0; i < 2000; i++) {
                    int start = 64;
                    int cost = PowderSwap.cost(start, a, random);
                    int mid = PowderSwap.output(start);
                    int back = PowderSwap.output(mid);
                    int backCost = PowderSwap.cost(mid, b, random);
                    assertTrue(cost >= mid && backCost >= back);
                    assertTrue(back <= cost, "round trip made powder");
                }
            }
        }
        // the full-price query used before rolling anything
        assertEquals(16, PowderSwap.cost(16, 3, null));
        assertEquals(12, PowderSwap.output(16));
        assertEquals(9, PowderSwap.output(12));
    }

    @Test
    void swapXpIsSmallAndNeverForNothing() {
        assertEquals(0, PowderSwap.xp(3, 4, 0));
        assertEquals(0, PowderSwap.xp(3, 3, 3));
        assertEquals(0, PowderSwap.xp(3, 48, 48));
        assertEquals(4, PowderSwap.xp(3, 4, 3));
        assertEquals(4, PowderSwap.xp(3, 64, 48));
        for (int grade = 0; grade <= 3; grade++) {
            for (int out = 1; out <= 48; out++) {
                // the mortar gives min(40, 2 + count / 2 + grade * 2) for the same powders
                int mortar = Math.min(40, 2 + out / 2 + grade * 2);
                assertTrue(PowderSwap.xp(grade, out + 1, out) <= mortar);
                assertTrue(PowderSwap.xp(grade, out + 1, out) <= 4);
            }
        }
    }

    @Test
    void healingPotencyIsCappedAndConcentrateBaseIsNextTier() {
        float perfect = PotionGrade.PERFECT.heal();
        float p = PotionGrade.brewPotency(perfect, 2, 0);
        assertEquals(1.4f, p, 1e-6);
        assertEquals(0.49f, PotionGrade.healShare(0.35f, p), 1e-4);
        assertEquals(0.70f, PotionGrade.healShare(0.50f, p), 1e-4);
        assertEquals(0.84f, PotionGrade.healShare(0.60f, p), 1e-4);
        assertEquals(1.0f, PotionGrade.healShare(1.0f, p), 1e-4);
        // an old concentrate with x1.6 baked in is clamped on read
        assertEquals(0.84f, PotionGrade.healShare(0.60f, 1.4f * 1.6f), 1e-4);
        // a concentrate of tier V heals with 75 % at best x1.4 (capped at 100 %)
        assertEquals(1.0f, PotionGrade.healShare(0.75f, p), 1e-4);
        assertEquals(0.75f, PotionGrade.healShare(0.75f, 1f), 1e-4);
    }
}

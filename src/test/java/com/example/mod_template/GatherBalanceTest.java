package com.example.mod_template;

import com.example.mod_template.bamboo.BambooMinigameLogic;
import com.example.mod_template.bamboo.RpgBambooTier;
import com.example.mod_template.gather.GatherBalance;
import com.example.mod_template.herb.HerbMinigameLogic;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.herb.RpgHerbTier;
import com.example.mod_template.moss.MossMinigameLogic;
import com.example.mod_template.moss.RpgMossTier;
import com.example.mod_template.resin.ResinMinigameLogic;
import com.example.mod_template.resin.RpgResinTier;
import net.ledok.potions_ld.vitality.RpgVitalityTier;
import net.ledok.potions_ld.vitality.VitalityMinigameLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Statistical & behavioral verification for Stage 1 (Gatherer balance, 1% Vitality seeds,
 * Moss timer, Ambermorel/Moon difficulty, and server lag compensation).
 */
class GatherBalanceTest {

    @Test
    void exceptionalPristineRatesMatchSpecWithin4Sigma() {
        final int trials = 100_000;
        Random rng = new Random(20261223L);
        double[] expected = {0.05, 0.04, 0.03, 0.02, 0.01};

        for (int tier = 0; tier < expected.length; tier++) {
            int pristine = 0;
            int cuts = GatherBalance.actionsForTier(tier);
            for (int i = 0; i < trials; i++) {
                var res = GatherBalance.resolveFromCuts(tier, cuts, cuts, 0, 1.0, rng.nextDouble());
                if (res.quality() == HerbQuality.PRISTINE) {
                    pristine++;
                }
            }
            double p = expected[tier];
            double mean = trials * p;
            double sigma = Math.sqrt(trials * p * (1.0 - p));
            assertTrue(Math.abs(pristine - mean) <= 4.0 * sigma,
                "Tier " + (tier + 1) + " pristine=" + pristine + " expected=" + mean + " +/- " + (4.0 * sigma));
        }
    }

    @Test
    void vitalitySeedDropIsExactlyOnePercentWithin4Sigma() {
        final int trials = 100_000;
        Random rng = new Random(9912345L);
        int seeds = 0;
        for (int i = 0; i < trials; i++) {
            var res = VitalityMinigameLogic.computeDrops(
                RpgVitalityTier.TIER_5, 7, 7, 0, true, rng.nextFloat(), rng.nextDouble());
            seeds += res.seedCount();
        }
        double p = GatherBalance.VITALITY_SEED_CHANCE;
        double mean = trials * p;
        double sigma = Math.sqrt(trials * p * (1.0 - p));
        assertTrue(Math.abs(seeds - mean) <= 4.0 * sigma,
            "Vitality seeds=" + seeds + " expected=" + mean + " +/- " + (4.0 * sigma));
    }

    @Test
    void missedOrImperfectHarvestNeverDropsPristine() {
        for (int tier = 0; tier < 5; tier++) {
            int cuts = GatherBalance.actionsForTier(tier);
            var withMiss = GatherBalance.resolveFromCuts(tier, cuts, cuts, 1, 1.0, 0.0);
            assertNotEquals(HerbQuality.PRISTINE, withMiss.quality(), "Miss must block PRISTINE on tier " + tier);
            assertFalse(withMiss.eligibleForExceptional());

            var lowAcc = GatherBalance.resolveFromCuts(tier, cuts, 0, 0, 1.0, 0.0);
            assertNotEquals(HerbQuality.PRISTINE, lowAcc.quality(), "All-GOOD must not roll PRISTINE on tier " + tier);
        }
    }

    @Test
    void mossOvertimeLowersQualityWithoutZeroingDrops() {
        var fast = MossMinigameLogic.computeDrops(RpgMossTier.STARLIGHT, 4, 6, 6, 0, false, 0.5f, 90L, 0.99);
        var slow = MossMinigameLogic.computeDrops(RpgMossTier.STARLIGHT, 4, 6, 6, 0, false, 0.5f, 400L, 0.0);
        assertEquals(HerbQuality.CHOICE, fast.quality());
        assertTrue(slow.quality().level() < fast.quality().level(), "Overtime should reduce quality");
        assertTrue(slow.clumpCount() >= 1, "Overtime must never zero out drops");
    }

    @Test
    void resinLagCompensationAcceptsRecentPeakWithin3Ticks() {
        BlockPos pos = new BlockPos(10, 70, 10);
        // Find a tick where pineSwellRipeness is at peak (>= 0.95)
        float peakTick = 0f;
        for (int t = 10; t < 200; t++) {
            if (ResinMinigameLogic.pineSwellRipeness(t, 0) >= 0.98f) {
                peakTick = t;
                break;
            }
        }
        Vec3 pocket = ResinMinigameLogic.pocketCenterWorld(pos, Direction.SOUTH);
        var res = ResinMinigameLogic.evaluateCutCompensated(
            RpgResinTier.values()[0], pos, Direction.SOUTH, 1.0, 0, peakTick + 2.5f, false, pocket);
        assertEquals(ResinMinigameLogic.CutOutcome.PERFECT, res);
    }

    @Test
    void ambermorelDoesNotGrantFreePerfectOutOfPulse() {
        Vec3 cap = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.AMBERMOREL, 0, 1234L);
        boolean sawGood = false;
        boolean sawPerfect = false;
        for (int t = 0; t < 80; t++) {
            var out = HerbMinigameLogic.evaluateCut(RpgHerbTier.AMBERMOREL, 0, 1234L, t, false, cap);
            if (out == HerbMinigameLogic.CutOutcome.GOOD) sawGood = true;
            if (out == HerbMinigameLogic.CutOutcome.PERFECT) sawPerfect = true;
        }
        assertTrue(sawGood && sawPerfect, "Ambermorel must require pulse timing for PERFECT, not free PERFECT every tick");
    }

    @Test
    void staticCenterHitsRegister100OutOf100() {
        for (int i = 0; i < 100; i++) {
            Vec3 target = HerbMinigameLogic.activeTargetLocal(RpgHerbTier.BROWNCAP, i % 3, i);
            var out = HerbMinigameLogic.evaluateCut(RpgHerbTier.BROWNCAP, i % 3, i, 20f, false, target);
            assertEquals(HerbMinigameLogic.CutOutcome.PERFECT, out);
        }
    }
}

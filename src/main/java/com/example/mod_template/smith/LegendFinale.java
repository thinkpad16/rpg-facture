package com.example.mod_template.smith;

import java.util.Arrays;
import java.util.Random;

/**
 * «Печать Легенди» — the 2-phase finale from EdenProfessions, played on the anvil when the forging rolls a legendary
 * (★★★★) piece: pass it and the piece is legendary, fail it and it stays ★★★.
 *
 * <ol>
 *   <li><b>Phase 1 — Ancient Rune Memory («Пам'ять рун»)</b>: {@code memoryCount} arcane rune pixels ignite one by one along
 *       the piece in a glowing constellation sequence; once dark, the crafter must click the exact runes in order.</li>
 *   <li><b>Phase 2 — Dance of Sparks («Танець іскор», osu!-style rapid chain)</b>: {@code osuCount} numbered hit circles
 *       cascade across the piece with follow-points and shrinking approach rings; click each circle in order right as its
 *       approach ring locks onto the border.</li>
 * </ol>
 *
 * <p>Also defines the strict Legendary misclick integrity rules: every stray click, wrong rune, decoy, or missed target
 * cracks one of the piece's golden Integrity Seals ({@code maxSeals}), penalizing performance and strictly capping the
 * final grade. Pure logic: no Minecraft types.
 */
public final class LegendFinale {
    private LegendFinale() {}

    public static final int PHASE_MEMORY_SHOW = 0;
    public static final int PHASE_MEMORY_INPUT = 1;
    public static final int PHASE_OSU = 2;
    public static final int PHASE_DONE = 3;

    /** Brief banner pause before Rune #1 lights up (ticks). */
    public static final int INTRO_TICKS = 24;
    /** Brief beat between the last demo rune and the player's recall timer (ticks). */
    public static final int RECALL_LEAD_TICKS = 10;
    /** Dramatic banner pause between sealing Rune Memory and starting the osu! Spark Chain (ticks). */
    public static final int OSU_PAUSE_TICKS = 24;
    /** Maximum wrong clicks on the same memory step before that step fails and advances (prevents soft-locks). */
    public static final int MAX_STEP_FAILS = 2;

    /** Return codes for click handlers (0..3 are regular scores). */
    public static final int RESULT_IGNORED = -1;
    public static final int RESULT_STRAY = -2;

    /** Whether a craft triggers the Legendary Finale and strict Legendary misclick integrity rules. */
    public static boolean isLegendary(int tier, int bestStar, String recipePath) {
        return tier >= 5 || bestStar >= 4 || (recipePath != null && recipePath.contains("legendary"));
    }

    /** Number of golden Integrity Seals before grade drops to Rough (1): 3 for Tier-5 Legendaries, 4 for non-tier-5 ★★★★. */
    public static int sealsFor(int tier, String recipePath) {
        return (tier >= 5 || (recipePath != null && recipePath.contains("legendary"))) ? 3 : 4;
    }

    /**
     * Combines base crafting performance (0..1) and Legendary Finale performance (0..1) and applies strict misclick penalties.
     */
    public static double combinedPerformance(double basePerf, double finalePerf, int totalMisclicks, int maxSeals) {
        double raw = Math.max(0.0, Math.min(1.0, basePerf)) * 0.65 + Math.max(0.0, Math.min(1.0, finalePerf)) * 0.35;
        if (totalMisclicks <= 0) return raw;
        double penalty = totalMisclicks * 0.085 + Math.max(0, totalMisclicks - maxSeals + 1) * 0.075;
        return Math.max(0.0, raw - penalty);
    }

    /**
     * Computes final Legendary grade (0..3) with strict misclick caps:
     * <ul>
     *   <li>0 misclicks: full grade 3 unlocked (requires {@code finalPerf >= 0.85});</li>
     *   <li>1 misclick: grade 3 still reachable only if nearly everything else is flawless ({@code finalPerf >= 0.88});</li>
     *   <li>2 misclicks (or {@code maxSeals - 1}): strictly capped at grade 2 (cannot reach Exquisite);</li>
     *   <li>{@code >= maxSeals} (all seals shattered): strictly capped at grade 1 (Rough);</li>
     *   <li>{@code >= maxSeals + 2}: strictly capped at grade 0 (Spoiled).</li>
     * </ul>
     */
    public static int strictGrade(double finalPerf, int totalMisclicks, int maxSeals) {
        int grade;
        if (finalPerf >= 0.85) grade = 3;
        else if (finalPerf >= 0.60) grade = 2;
        else if (finalPerf >= 0.34) grade = 1;
        else grade = 0;

        if (totalMisclicks == 1 && finalPerf < 0.88) grade = Math.min(grade, 2);
        if (totalMisclicks >= Math.max(2, maxSeals - 1)) grade = Math.min(grade, 2);
        if (totalMisclicks >= maxSeals) grade = Math.min(grade, 1);
        if (totalMisclicks >= maxSeals + 2) grade = 0;
        return Math.max(0, Math.min(3, grade));
    }

    public record Spec(int memoryCount, int showTicks, int showGapTicks, int memoryInputTicks,
                       int osuCount, int osuInterval, int osuApproachTicks,
                       float osuPerfect, float osuGood, float osuOk,
                       int maxSeals, int lateTicks) {
        public Spec {
            if (memoryCount < 3 || memoryCount > 9) throw new IllegalArgumentException("memoryCount 3..9: " + memoryCount);
            if (showTicks < 6 || showGapTicks < 1 || memoryInputTicks < 40) throw new IllegalArgumentException("memory timings");
            if (osuCount < 3 || osuCount > 24) throw new IllegalArgumentException("osuCount 3..24: " + osuCount);
            if (osuInterval < 5 || osuApproachTicks < 10) throw new IllegalArgumentException("osu timings");
            if (!(osuPerfect > 0 && osuPerfect <= osuGood && osuGood <= osuOk)) throw new IllegalArgumentException("osu windows");
            if (maxSeals < 1 || maxSeals > 8 || lateTicks < 0) throw new IllegalArgumentException("seals/late");
        }

        public static Spec forCraft(int tier, int bestStar, String recipePath, double ease) {
            return forCraft(tier, bestStar, recipePath, ease, 2);
        }

        /** Complexity-aware Seal of Legend spec: Heavy masterworks demand faster, tighter precision than Light daggers. */
        public static Spec forCraft(int tier, int bestStar, String recipePath, double ease, int complexity) {
            boolean topLegend = tier >= 5 || (recipePath != null && recipePath.contains("legendary"));
            boolean fullLegend = topLegend && bestStar >= 4;
            int comp = Math.max(1, Math.min(3, complexity));
            double e = Math.max(0.0, Math.min(0.5, ease));

            int memCount = Math.max(4, Math.min(8, (fullLegend ? 7 : topLegend ? 6 : 5) + (comp == 3 ? 1 : comp == 1 ? -1 : 0)));
            int showTicks = (int) Math.round((comp == 3 ? 13 : comp == 1 ? 16 : 14) * (1.0 + e * 0.25));
            int showGap = 4;
            int inputTicks = (int) Math.round((140 + memCount * 24) * (1.0 + e * 0.25));

            // Fast, high-energy osu! spark chain scaled by BOTH tier and item complexity!
            int osuCount = Math.max(10, Math.min(20, (fullLegend ? 16 : topLegend ? 14 : 12) + (comp == 3 ? 2 : comp == 1 ? -2 : 0)));
            int baseInterval = (fullLegend ? 8 : topLegend ? 9 : 10) + (comp == 1 ? 1 : 0);
            int osuInterval = (int) Math.round(baseInterval * (1.0 + e * 0.16));
            int approachTicks = (int) Math.round((comp == 3 ? 18 : comp == 1 ? 21 : 19) * (1.0 + e * 0.16));
            float compWin = comp == 3 ? 0.90F : comp == 1 ? 1.12F : 1.0F;
            float perf = Math.round(3.6F * compWin * (1.0F + (float) e * 0.22F) * 10.0F) / 10.0F;
            float good = Math.round(6.8F * compWin * (1.0F + (float) e * 0.22F) * 10.0F) / 10.0F;
            float ok = Math.round(10.5F * compWin * (1.0F + (float) e * 0.22F) * 10.0F) / 10.0F;
            int seals = sealsFor(tier, recipePath);
            return new Spec(memCount, showTicks, showGap, inputTicks, osuCount, osuInterval, approachTicks, perf, good, ok, seals, 6);
        }
    }

    public static int[] pack(Spec spec) {
        return new int[]{
                spec.memoryCount(), spec.showTicks(), spec.showGapTicks(), spec.memoryInputTicks(),
                spec.osuCount(), spec.osuInterval(), spec.osuApproachTicks(),
                Math.round(spec.osuPerfect() * 10.0F), Math.round(spec.osuGood() * 10.0F), Math.round(spec.osuOk() * 10.0F),
                spec.maxSeals(), spec.lateTicks()
        };
    }

    public static Spec unpack(int[] p) {
        if (p == null || p.length != 12) throw new IllegalArgumentException("legendary spec length");
        return new Spec(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7] / 10.0F, p[8] / 10.0F, p[9] / 10.0F, p[10], p[11]);
    }

    /** Deterministic pixel anchors & rhythm intervals for both phases, shared by server and client. */
    public record Plan(float[] memUs, float[] memVs, float[] osuUs, float[] osuVs, int[] osuIntervals) {}

    public static Plan plan(Spec spec, long seed) {
        Random random = new Random(seed ^ 0x7E4D91C3B285A61FL);

        // Phase 1: well-separated constellation points along the piece (never overlapping)
        int m = spec.memoryCount();
        float[] memUs = new float[m];
        float[] memVs = new float[m];
        // Spread across longitudinal buckets first, then shuffle order so sequence hops unpredictably across the blade!
        int[] order = new int[m];
        for (int i = 0; i < m; i++) order[i] = i;
        for (int i = m - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int tmp = order[i];
            order[i] = order[j];
            order[j] = tmp;
        }
        float stepU = 0.80F / m;
        for (int i = 0; i < m; i++) {
            int bucket = order[i];
            float bestU = 0.10F + (bucket + 0.5F) * stepU;
            float bestV = 0.50F;
            float bestMinD = -1.0F;
            for (int tries = 0; tries < 24; tries++) {
                float u = Math.max(0.09F, Math.min(0.91F, 0.10F + (bucket + 0.20F + random.nextFloat() * 0.60F) * stepU));
                float v = 0.28F + random.nextFloat() * 0.44F;
                float minD = Float.MAX_VALUE;
                for (int prev = 0; prev < i; prev++) {
                    float d = (float) Math.hypot((u - memUs[prev]) * 1.15F, (v - memVs[prev]) * 0.70F);
                    if (d < minD) minD = d;
                }
                if (i == 0 || minD >= 0.14F) {
                    bestU = u;
                    bestV = v;
                    break;
                }
                if (minD > bestMinD) {
                    bestMinD = minD;
                    bestU = u;
                    bestV = v;
                }
            }
            memUs[i] = bestU;
            memVs[i] = bestV;
        }

        // Phase 2: rapid osu!-style hit-circle chain with fresh random positions inside the item's silhouette every craft!
        int o = spec.osuCount();
        float[] osuUs = new float[o];
        float[] osuVs = new float[o];
        int[] osuIntervals = new int[o];
        for (int i = 0; i < o; i++) {
            osuIntervals[i] = i == 0 ? 0 : Math.max(6, (int) Math.round(spec.osuInterval() * (0.78 + random.nextDouble() * 0.36)));
            float bestU = 0.09F + random.nextFloat() * 0.82F;
            float bestV = 0.16F + random.nextFloat() * 0.68F;
            if (i > 0) {
                float bestScore = -Float.MAX_VALUE;
                for (int tries = 0; tries < 32; tries++) {
                    float candU = 0.09F + random.nextFloat() * 0.82F;
                    float candV = 0.16F + random.nextFloat() * 0.68F;
                    float dPrev = (float) Math.hypot(candU - osuUs[i - 1], candV - osuVs[i - 1]);
                    float dPrev2 = i > 1 ? (float) Math.hypot(candU - osuUs[i - 2], candV - osuVs[i - 2]) : 1.0F;
                    // Stay strictly inside item bounds, never stack onto the previous circle(s), and keep rapid hops reachable
                    if (dPrev >= 0.17F && dPrev <= 0.62F && dPrev2 >= 0.13F) {
                        bestU = candU;
                        bestV = candV;
                        break;
                    }
                    float penalty = (dPrev < 0.17F ? (0.17F - dPrev) * 4.0F : 0.0F)
                            + (dPrev > 0.62F ? (dPrev - 0.62F) * 2.0F : 0.0F)
                            + (dPrev2 < 0.13F ? (0.13F - dPrev2) * 3.0F : 0.0F);
                    float score = -penalty;
                    if (score > bestScore) {
                        bestScore = score;
                        bestU = candU;
                        bestV = candV;
                    }
                }
            }
            osuUs[i] = bestU;
            osuVs[i] = bestV;
        }
        return new Plan(memUs, memVs, osuUs, osuVs, osuIntervals);
    }

    // ---- Shared deterministic timeline helpers ------------------------------------------------------------------------------

    public static double memoryShowStart(Spec spec, long start, int step) {
        return start + INTRO_TICKS + (double) step * (spec.showTicks() + spec.showGapTicks());
    }

    public static double memoryShowEnd(Spec spec, long start, int step) {
        return memoryShowStart(spec, start, step) + spec.showTicks();
    }

    public static double memoryInputStart(Spec spec, long start) {
        return start + INTRO_TICKS + (double) spec.memoryCount() * (spec.showTicks() + spec.showGapTicks()) + RECALL_LEAD_TICKS;
    }

    public static double memoryInputEnd(Spec spec, long start) {
        return memoryInputStart(spec, start) + spec.memoryInputTicks();
    }

    public static double osuStart(double memoryDoneAt) {
        return memoryDoneAt + OSU_PAUSE_TICKS;
    }

    public static double osuAppear(Plan plan, double memoryDoneAt, int node) {
        double t = osuStart(memoryDoneAt);
        for (int i = 0; i <= node && i < plan.osuIntervals().length; i++) {
            t += plan.osuIntervals()[i];
        }
        return t;
    }

    public static double osuIdeal(Spec spec, Plan plan, double memoryDoneAt, int node) {
        return osuAppear(plan, memoryDoneAt, node) + spec.osuApproachTicks();
    }

    public static double osuExpire(Spec spec, Plan plan, double memoryDoneAt, int node) {
        return osuIdeal(spec, plan, memoryDoneAt, node) + spec.lateTicks();
    }

    // ---- Server-authoritative Finale Run ------------------------------------------------------------------------------------

    public static final class Run {
        private final Spec spec;
        private final Plan plan;
        private final long start;
        private int phase = PHASE_MEMORY_SHOW;
        private int memoryStep = 0;
        private int stepFails = 0;
        private final int[] memoryScores;
        private double memoryDoneAt = -1.0;
        private final int[] osuScores;
        private int misclicks = 0;
        private int lastEventIndex = -1;

        public Run(Spec spec, Plan plan, long start) {
            this.spec = spec;
            this.plan = plan;
            this.start = start;
            this.memoryScores = new int[spec.memoryCount()];
            this.osuScores = new int[spec.osuCount()];
            Arrays.fill(memoryScores, -1);
            Arrays.fill(osuScores, -1);
        }

        public Spec spec() { return spec; }
        public Plan plan() { return plan; }
        public long start() { return start; }
        public int phase() { return phase; }
        public int memoryStep() { return memoryStep; }
        public int[] memoryScores() { return memoryScores.clone(); }
        public double memoryDoneAt() { return memoryDoneAt; }
        public int[] osuScores() { return osuScores.clone(); }
        public int misclicks() { return misclicks; }
        public int lastEventIndex() { return lastEventIndex; }
        public boolean finished() { return phase == PHASE_DONE; }

        /** Active (lowest unsettled) osu! circle index, or -1 if all circles are settled. */
        public int nextOsuNode() {
            for (int i = 0; i < osuScores.length; i++) {
                if (osuScores[i] < 0) return i;
            }
            return -1;
        }

        /**
         * Handles a click during Phase 1 (Ancient Rune Memory).
         * Pass {@code rune = -1} when the player clicked empty air off all rune sockets.
         * Returns {@code 1..3} on correct rune, {@code 0} when a step fails out after 2 errors,
         * {@link #RESULT_STRAY} (-2) on a wrong rune / empty click, or {@link #RESULT_IGNORED} (-1) outside recall.
         */
        public int clickMemory(int rune, double at) {
            if (phase == PHASE_MEMORY_SHOW && at >= memoryInputStart(spec, start)) {
                phase = PHASE_MEMORY_INPUT;
            }
            if (phase != PHASE_MEMORY_INPUT) return RESULT_IGNORED;
            if (at > memoryInputEnd(spec, start) + spec.lateTicks()) return RESULT_IGNORED;
            if (memoryStep >= spec.memoryCount()) return RESULT_IGNORED;

            if (rune < 0 || rune >= spec.memoryCount()) {
                misclicks++;
                lastEventIndex = -1;
                return RESULT_STRAY;
            }
            if (rune == memoryStep) {
                int score = stepFails == 0 ? 3 : 1;
                memoryScores[memoryStep] = score;
                lastEventIndex = memoryStep;
                memoryStep++;
                stepFails = 0;
                if (memoryStep >= spec.memoryCount()) {
                    memoryDoneAt = at;
                    phase = PHASE_OSU;
                }
                return score;
            }
            // Wrong rune clicked!
            misclicks++;
            stepFails++;
            lastEventIndex = rune;
            if (stepFails >= MAX_STEP_FAILS) {
                memoryScores[memoryStep] = 0;
                lastEventIndex = memoryStep;
                memoryStep++;
                stepFails = 0;
                if (memoryStep >= spec.memoryCount()) {
                    memoryDoneAt = at;
                    phase = PHASE_OSU;
                }
                return 0;
            }
            return RESULT_STRAY;
        }

        /**
         * Handles a click during Phase 2 (Dance of Sparks — osu! rapid hit circles).
         * Pass {@code node = -1} when the player clicked empty space off any circle.
         * Returns {@code 0..3} when the active circle settles, {@link #RESULT_STRAY} (-2) on a stray/out-of-order click,
         * or {@link #RESULT_IGNORED} (-1) before the chain starts.
         */
        public int clickOsu(int node, double at) {
            if (phase != PHASE_OSU || memoryDoneAt < 0) return RESULT_IGNORED;
            if (at < osuStart(memoryDoneAt)) return RESULT_IGNORED;
            int expected = nextOsuNode();
            if (expected < 0) {
                phase = PHASE_DONE;
                return RESULT_IGNORED;
            }
            if (node != expected) {
                misclicks++;
                lastEventIndex = node;
                return RESULT_STRAY;
            }
            double appear = osuAppear(plan, memoryDoneAt, expected);
            double ideal = osuIdeal(spec, plan, memoryDoneAt, expected);
            double end = osuExpire(spec, plan, memoryDoneAt, expected);
            if (at < appear || at > end) return RESULT_IGNORED;

            double diff = Math.abs(at - ideal);
            int score;
            if (diff <= spec.osuPerfect()) score = 3;
            else if (diff <= spec.osuGood()) score = 2;
            else if (diff <= spec.osuOk()) score = 1;
            else {
                score = 0;
                misclicks++;
            }
            osuScores[expected] = score;
            lastEventIndex = expected;
            if (nextOsuNode() < 0) phase = PHASE_DONE;
            return score;
        }

        /** Advances showcase -> input transition and expires timed-out memory runes or osu! circles. */
        public boolean expire(long now) {
            boolean changed = false;
            if (phase == PHASE_MEMORY_SHOW && now >= memoryInputStart(spec, start)) {
                phase = PHASE_MEMORY_INPUT;
                changed = true;
            }
            if (phase == PHASE_MEMORY_INPUT && now > memoryInputEnd(spec, start) + spec.lateTicks()) {
                for (int i = memoryStep; i < memoryScores.length; i++) {
                    if (memoryScores[i] < 0) {
                        memoryScores[i] = 0;
                        misclicks++;
                    }
                }
                memoryStep = memoryScores.length;
                memoryDoneAt = memoryInputEnd(spec, start);
                phase = PHASE_OSU;
                changed = true;
            }
            if (phase == PHASE_OSU && memoryDoneAt >= 0) {
                for (int i = 0; i < osuScores.length; i++) {
                    if (osuScores[i] >= 0) continue;
                    if (now > osuExpire(spec, plan, memoryDoneAt, i)) {
                        osuScores[i] = 0;
                        misclicks++;
                        lastEventIndex = i;
                        changed = true;
                    }
                }
                if (nextOsuNode() < 0) {
                    phase = PHASE_DONE;
                    changed = true;
                }
            }
            return changed;
        }

        /** Finale performance 0..1: 45% Rune Memory + 55% Dance of Sparks. */
        public double performance() {
            double memSum = 0.0;
            for (int s : memoryScores) if (s > 0) memSum += s;
            double memPerf = memoryScores.length == 0 ? 1.0 : memSum / (memoryScores.length * 3.0);

            double osuSum = 0.0;
            for (int s : osuScores) if (s > 0) osuSum += s;
            double osuPerf = osuScores.length == 0 ? 1.0 : osuSum / (osuScores.length * 3.0);

            return memPerf * 0.45 + osuPerf * 0.55;
        }
    }
}

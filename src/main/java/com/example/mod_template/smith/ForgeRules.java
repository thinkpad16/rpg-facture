package com.example.mod_template.smith;

import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.net.ForgePayloads;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.util.Mth;

/**
 * The rules of the games on the anvil, as pure sums: how long a mark runs, what a blow at this moment with this swing is
 * worth, where the hot spots of the tempering lie, how the Seal is judged. The client draws and answers by them, the
 * server ({@link ForgeReferee}) judges by the very same ones.
 */
public final class ForgeRules {

    public static final int LATE = 8;
    public static final int CHARGE_FULL_TICKS = 9;
    public static final float CHARGE_BAR_MAX = 1.35f;
    public static final int TEMPER_INTRO = 16;
    public static final int SWEEP_GAP = 10;
    private static final int[] MARK_TICKS = {48, 40};
    private static final int[] MARK_GAP = {10, 8};
    private static final float[] MARK_ZONE = {0.30f, 0.25f};
    private static final float[] MARK_CORE = {0.115f, 0.092f};
    private static final int SWEEP_TICKS = 58;
    private static final float SWEEP_ZONE = 0.22f;

    private ForgeRules() {
    }

    // ------------------------------------------------------------------ marking

    /** The first marks run calmer; after the blank was turned over they quicken. */
    public static int stage(ForgePayloads.Start s, int flipsDone) {
        return Math.min(1, Math.min(ForgeWork.flipPoints(s.strikes(), s.tier()).length, flipsDone));
    }

    public static int markGap(int stage) {
        return MARK_GAP[stage];
    }

    /** How long a mark runs from lighting to the heart. */
    public static int markTicks(ForgePayloads.Start s, int stage, int done) {
        float quicken = s.tier() >= 5 ? Math.max(0.86f, 1f - 0.014f * done)
            : s.tier() >= 4 ? Math.max(0.90f, 1f - 0.010f * done) : 1f;
        return Math.max(stage == 0 ? 30 : 26, Math.round(MARK_TICKS[stage] * s.time() * quicken));
    }

    public static float zone(ForgePayloads.Start s, int stage) {
        return Math.max(0.165f, MARK_ZONE[stage] * s.size());
    }

    public static float core(ForgePayloads.Start s, int stage) {
        return Math.max(0.060f, MARK_CORE[stage] * s.size());
    }

    public static float chargeMin(ForgePayloads.Start s) {
        float base = s.targetForce() >= 3 ? 0.50f : 0.26f;
        return Mth.clamp(base - 0.05f * s.potionLevel(), 0.16f, 0.60f);
    }

    public static float chargeMax(ForgePayloads.Start s) {
        float base = s.targetForce() >= 3 ? 1.08f : 0.80f;
        return Mth.clamp(base + 0.06f * s.potionLevel(), chargeMin(s) + 0.36f, 1.28f);
    }

    /** How full the swing is after so many ticks of winding up. */
    public static float charge(int ticks) {
        return Mth.clamp(ticks / (float) CHARGE_FULL_TICKS, 0f, CHARGE_BAR_MAX);
    }

    /** A blow's grade 1–3 and the word that says why. */
    public record Blow(int grade, String why) {
    }

    /**
     * A blow on a mark lit {@code since} ticks ago, wound up for {@code chargeTicks}, {@code off} hundredths of a pixel
     * from its heart.
     */
    public static Blow blow(ForgePayloads.Start s, int stage, int done, int since, int chargeTicks, int off, boolean tooHot) {
        float share = since / (float) markTicks(s, stage, done);
        float away = Math.abs(share - 0.5f);
        float zone = zone(s, stage);
        int grade = share > 1f ? 1 : away <= core(s, stage) / 2 ? 3 : away <= zone / 2 ? 2 : 1;
        float heart = s.tier() >= 5 ? 2.30f : s.tier() == 4 ? 2.50f : 2.80f;
        boolean aside = off / 100f > heart;
        if (aside) {
            grade = Math.max(1, grade - 1); // on the band but off the heart
        }
        float charge = charge(chargeTicks);
        boolean tap = charge < 0.22f && s.targetForce() > 1;
        boolean weak = !tap && charge < chargeMin(s);
        boolean over = charge > chargeMax(s) + 0.10f;
        if (tap) {
            grade = Math.min(2, grade);
        } else if (weak || over) {
            grade = Math.max(1, grade - 1);
        }
        if (tooHot) {
            return new Blow(Math.max(1, grade - 1), "overheat");
        }
        if (grade == 3) {
            return new Blow(3, "exquisite");
        }
        if (grade == 2) {
            return new Blow(2, weak ? "weak_ok" : over ? "overcharge" : "fine");
        }
        return new Blow(1, tap || weak ? "weak" : over ? "overcharge"
            : aside && away <= zone / 2 ? "off_heart" : share < 0.5f ? "early" : "late");
    }

    // ------------------------------------------------------------------ tempering

    /** The passes of light over the blade, each with its hot spots. */
    public static final class Temper {
        public final int sweeps;
        public final int spots;
        public final int sweepTicks;
        /** Two numbers to a hot spot: where along the blade it begins and ends. */
        public final float[] windows;
        private long hits;
        private int strays;
        private int last = -100;

        public Temper(ForgePayloads.Start s) {
            this.sweeps = s.temperStages() >= 0 ? Math.min(10, s.temperStages())
                : ForgeWork.temperingStagesFor(s.tier(), s.complexity(), s.materialStars());
            this.spots = Math.min(3, 1 + (s.tier() >= 4 ? 1 : 0)
                + (s.extraSpots() > 0 || (s.complexity() >= 3 && s.tier() >= 3) ? 1 : 0));
            this.sweepTicks = Math.max(40, Math.round(SWEEP_TICKS * s.time()));
            float zone = Mth.clamp(SWEEP_ZONE * s.size(), 0.15f, 0.34f);
            this.windows = sweeps > 0
                ? spotsFor(s.pos().asLong() ^ s.result().toString().hashCode() ^ s.done(), sweeps, spots, zone) : new float[0];
        }

        /** Ticks from the first spark to the last pass's end. */
        public int length() {
            return TEMPER_INTRO + sweeps * (sweepTicks + SWEEP_GAP);
        }

        /** The pass at this moment (ticks since the tempering began), or −1 between passes. */
        public int run(float at) {
            float into = at - TEMPER_INTRO;
            if (into < 0) {
                return -1;
            }
            int run = (int) Math.floor(into / (sweepTicks + SWEEP_GAP));
            return run < sweeps && into - run * (sweepTicks + SWEEP_GAP) <= sweepTicks ? run : -1;
        }

        /** The light's place along the blade: grip to tip on one pass, tip to grip on the next; −1 between passes. */
        public float line(float at) {
            int run = run(at);
            if (run < 0) {
                return -1;
            }
            float raw = Mth.clamp((at - TEMPER_INTRO - run * (sweepTicks + SWEEP_GAP)) / sweepTicks, 0f, 1f);
            return (run & 1) == 1 ? 1f - raw : raw;
        }

        /** A blow at this moment: the hot spot it tempered, −1 a stray, −2 not counted (between passes, too soon after the last). */
        public int blow(int at) {
            int run = run(at);
            if (run < 0 || at < last + 4) {
                return -2;
            }
            last = at;
            float line = line(at);
            for (int k = 0; k < spots; k++) {
                int w = run * spots + k;
                if (!hit(w) && line >= windows[w * 2] && line <= windows[w * 2 + 1]) {
                    hits |= 1L << w;
                    return w;
                }
            }
            strays++;
            return -1;
        }

        public boolean hit(int spot) {
            return (hits & (1L << spot)) != 0L;
        }

        public int hitCount() {
            return Long.bitCount(hits);
        }

        public int strays() {
            return strays;
        }

        /** The tempering's grade: the share of hot spots tempered, a stray taking half of one away. */
        public int grade() {
            float share = (hitCount() - strays * 0.5f) / Math.max(1, sweeps * spots);
            return share >= 0.62f ? 3 : share >= 0.42f ? 2 : share >= 0.22f ? 1 : 0;
        }
    }

    /** Hot spots for every pass: centres apart from each other, kept off the very grip and tip. */
    private static float[] spotsFor(long seed, int sweeps, int spots, float zone) {
        Random r = new Random(seed);
        float[] out = new float[sweeps * spots * 2];
        for (int run = 0; run < sweeps; run++) {
            float[] centres = new float[spots];
            for (int k = 0; k < spots; k++) {
                float c = 0;
                for (int tries = 0; tries < 20; tries++) {
                    c = 0.14f + zone / 2 + r.nextFloat() * (0.72f - zone);
                    boolean apart = true;
                    for (int j = 0; j < k; j++) {
                        apart &= Math.abs(centres[j] - c) > zone * 1.3f;
                    }
                    if (apart) {
                        break;
                    }
                }
                centres[k] = c;
            }
            Arrays.sort(centres);
            for (int k = 0; k < spots; k++) {
                int w = run * spots + k;
                out[w * 2] = centres[k] - zone / 2;
                out[w * 2 + 1] = centres[k] + zone / 2;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ the Seal of Legend

    /** The first number of the Seal's moves: played on the blade's own picture, or as sparks by the crosshair. */
    public static final int SEAL_BLADE = 0;
    public static final int SEAL_SPARKS = 1;

    public static LegendFinale.Run seal(ForgePayloads.Start s) {
        float matDiff = ForgeWork.materialDifficulty(s.materialStars(), s.maxMatStar());
        double ease = Math.max(0.0, Math.min(0.32, s.potionLevel() * 0.08 - matDiff * 0.08));
        LegendFinale.Spec spec = LegendFinale.Spec.forCraft(s.tier(), Math.max(4, s.maxMatStar()), s.result().getPath(), ease,
            s.complexity());
        return new LegendFinale.Run(spec, LegendFinale.plan(spec, s.pos().asLong() * 31 ^ s.result().toString().hashCode()), 0);
    }

    /**
     * The Seal played over from its moves: two numbers to a blow, the tick and the rune or spark it fell on (−1: beside).
     * Its grade 0–3; 0 when the moves do not finish it by {@code until}.
     */
    public static int judge(LegendFinale.Run run, int[] moves, int from, int until) {
        int last = 0;
        for (int i = from; i + 1 < moves.length; i += 2) {
            int at = moves[i];
            if (at < last || at > until) {
                return 0;
            }
            last = at;
            run.expire(at);
            if (run.phase() == LegendFinale.PHASE_OSU) {
                run.clickOsu(moves[i + 1], at);
            } else {
                run.clickMemory(moves[i + 1], at);
            }
        }
        run.expire(until);
        return run.finished() ? LegendFinale.strictGrade(run.performance(), run.misclicks(), run.spec().maxSeals()) : 0;
    }

    /** The Seal for a piece without a flat picture: five or six golden sparks, each struck as it crosses the middle. */
    public static final class Sparks {
        public static final int MAX_SEALS = 3;
        public final int count;
        private final int duration;
        public int beat;
        public int misses;
        /** Ticks into this spark, below nought before it lights. */
        public int tick = -16;
        private float score;

        public Sparks(ForgePayloads.Start s) {
            this.count = s.tier() >= 5 ? 6 : 5;
            this.duration = Math.max(26, Math.round((s.tier() >= 5 ? 36 : 42) * Mth.clamp(s.time(), 0.78f, 1.25f)));
        }

        public int duration() {
            return Math.max(20, duration - beat * 2);
        }

        /** One tick on; true when a spark burned out untouched. */
        public boolean step() {
            if (over() || ++tick <= duration() + 6) {
                return false;
            }
            misses++;
            next();
            return true;
        }

        /** A blow: 3 exquisite, 2 fine, 0 beside, −1 before the spark is lit. */
        public int blow() {
            if (over() || tick < 0) {
                return -1;
            }
            float off = Math.abs(Mth.clamp(tick / (float) duration(), 0f, 1f) - 0.5f);
            int g = off <= 0.09f ? 3 : off <= 0.19f ? 2 : 0;
            score += g == 3 ? 1.0f : g == 2 ? 0.65f : 0f;
            misses += g == 0 ? 1 : 0;
            next();
            return g;
        }

        private void next() {
            beat++;
            tick = -10;
        }

        public boolean over() {
            return beat >= count || misses >= MAX_SEALS;
        }

        public int grade() {
            return LegendFinale.strictGrade(score / count, misses, MAX_SEALS);
        }
    }

    /** The sparks played over: one number to a blow, its tick. */
    public static int judge(Sparks sparks, int[] moves, int from, int until) {
        int i = from;
        for (int t = 0; t <= until && !sparks.over(); t++) {
            if (t > 0) {
                sparks.step();
            }
            while (i < moves.length && moves[i] == t) {
                sparks.blow();
                i++;
            }
        }
        return sparks.over() ? sparks.grade() : 0;
    }

    // ------------------------------------------------------------------ «Насадка»: a fitting driven home

    /** The blows that drive a loose fitting home: how many, how long each mark runs, how wide it is. */
    public record Seat(int blows, int markTicks, float zone, float core, float heart) {

        public static final int LEAD_IN = 12;
        public static final int BLOW_GAP = 10;
        /** How far past the heart the mark waits before the blow is counted loose. */
        public static final float GIVE_UP = 1.3f;

        public static Seat of(int tier, int precision) {
            float time = ProfessionEffects.forgeTimeFactor(precision);
            float size = ProfessionEffects.forgeSizeFactor(precision);
            return new Seat(blowsForTier(tier),
                Math.max(15, Math.round((tier >= 5 ? 20 : tier == 4 ? 23 : 26) * time)),
                Math.min(0.36f, (tier >= 5 ? 0.21f : tier == 4 ? 0.24f : 0.30f) * size),
                Math.min(0.14f, (tier >= 5 ? 0.072f : tier == 4 ? 0.085f : 0.11f) * size),
                tier >= 5 ? 2.2f : tier == 4 ? 2.5f : 3.0f);
        }

        public static int blowsForTier(int tier) {
            return tier >= 5 ? 5 : tier == 4 ? 4 : 3;
        }

        /** Later blows of a fitting come a little brisker. */
        public int ticks(int blow) {
            return Math.max(14, Math.round(markTicks * Math.max(0.84f, 1.0f - 0.045f * blow)));
        }

        /** A blow {@code since} ticks after its mark lit, {@code off} hundredths of a pixel from it: 1 loose, 2 snug, 3 tight. */
        public int grade(int blow, int since, int off) {
            float share = since / (float) ticks(blow);
            float away = Math.abs(share - 0.5f);
            int g = share > 0.5f + zone / 2 ? 1 : away <= core / 2 ? 3 : away <= zone / 2 ? 2 : 1;
            return off / 100f > heart ? Math.max(1, g - 1) : g;
        }

        /** The whole fitting, two numbers to a blow (ticks since its mark lit, −1 let pass; how far aside): 0–1, or 0 if it is not whole. */
        public float judge(int[] moves) {
            if (moves.length != blows * 2) {
                return 0f;
            }
            int sum = 0;
            for (int i = 0; i < blows; i++) {
                sum += moves[i * 2] < 0 ? 1 : grade(i, moves[i * 2], moves[i * 2 + 1]);
            }
            return Mth.clamp(sum / (blows * 3f), 1f / 3f, 1f);
        }

        /** The ticks these blows must have taken at least. */
        public int length(int[] moves) {
            int sum = LEAD_IN;
            for (int i = 0; i * 2 < moves.length; i++) {
                sum += (i > 0 ? BLOW_GAP : 0) + (moves[i * 2] < 0 ? (int) (ticks(i) * GIVE_UP) : moves[i * 2]);
            }
            return sum;
        }
    }
}

package com.example.mod_template.alchemy.brew;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.gather.GatherKind;
import java.util.Random;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Work at the mortar: every plant is first made ready in its own way, twice, then ground under the pestle's beat. Both
 * count alike towards the grade. Something that is no plant of ours has nothing to be made ready and is only ground.
 */
public final class HandGrind extends HandWork {

    /** How a plant is made ready: at a moment (a click), or for a while (the button held and let go). */
    public enum Prep {
        /** A mushroom: the knife goes to and fro over it; cut on the line. */
        SLICE(false, 46, 0.13f),
        /** Moss: wrung until the water is out, and no further, or it tears. */
        WRING(true, 32, 0.13f),
        /** A lily: its petals lift and sink; one comes off clean only when it stands open. */
        PLUCK(false, 42, 0.13f),
        /** A reed: the blade slides up along it; split it at the knot. */
        SPLIT(false, 34, 0.12f),
        /** Resin: held over the flame till it runs, not till it burns. */
        MELT(true, 46, 0.12f),
        /** Bamboo: bent till it cracks. */
        SNAP(true, 20, 0.14f);

        public final boolean hold;
        /** Ticks of one swing there and back, or of holding until it is quite done. */
        public final int ticks;
        private final float wide;

        Prep(boolean hold, int ticks, float wide) {
            this.hold = hold;
            this.ticks = ticks;
            this.wide = wide;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Prep[] PREP = Prep.values();
    public static final int PREPS = 2;
    /** The hands rest this long between two actions; the pieces fall into the bowl. */
    private static final int PAUSE = 12;
    private static final int FIRST_BEAT = 24;
    private static final int BEAT = 20;
    /** The glass beside the bowl: all is to be done while its sand runs. */
    private static final int SAND = 20 * 17;
    /** A held thing is spoiled this far past being quite done. */
    private static final float SPOILED = 1.12f;

    @Nullable
    public final Prep prep;
    private final float[] marks = new float[PREPS];

    private int turnedAt = -100;
    private int done;
    /** When the open action was begun: the swing starts, or the first beat is counted from it. */
    private int since;
    private boolean holding;
    /** The button went down while the last piece was still falling: the holding begins as soon as the hands are free. */
    private boolean eager;
    private int heldFrom;
    private float held;
    /** Where the knife stood, or how far the thing was held, when the last action was done. */
    private float last;
    private int strike;
    private int beatAt;
    private int endAt = -1;
    private float got;
    /** How each of the actions came out: 0 not yet, 1 spoiled, 2 so-so, 3 good. */
    private final int[] came;

    HandGrind(int what, long seed, int size, float ease) {
        super(CraftGame.GRIND, what, seed, Mth.clamp(size, PREPS + 1, 32), ease);
        this.prep = what >= 0 && what < PREP.length ? PREP[what] : null;
        this.came = new int[this.size];
        Random random = new Random(seed);
        for (int i = 0; i < PREPS; i++) {
            float r = random.nextFloat();
            marks[i] = prep == null ? 0f : switch (prep) {
                case SLICE -> i == 0 ? 0.30f + 0.10f * r : 0.60f + 0.10f * r;
                case SPLIT -> 0.45f + 0.35f * r;
                case PLUCK -> 0.90f;
                default -> 0.78f;
            };
        }
        if (prep == null) {
            done = 0;
            beatAt = FIRST_BEAT;
        }
    }

    public static int prepOf(@Nullable GatherKind plant) {
        if (plant == null) {
            return -1;
        }
        return (switch (plant) {
            case HERB -> Prep.SLICE;
            case MOSS -> Prep.WRING;
            case LILY, VITALITY -> Prep.PLUCK;
            case REED -> Prep.SPLIT;
            case RESIN -> Prep.MELT;
            case BAMBOO -> Prep.SNAP;
        }).ordinal();
    }

    private int preps() {
        return prep == null ? 0 : PREPS;
    }

    public int strikes() {
        return size - preps();
    }

    // ------------------------------------------------------------------------------------------------- the rules

    @Override
    protected void step() {
        if (endAt >= 0) {
            over = t >= endAt;
            return;
        }
        if (begun && sand(0f) >= 1f) { // a plant left lying in pieces goes stale
            say(HandWord.SAND_OUT);
            cue("craft.grind_miss", 0.6f);
            endAt = t + 14;
            return;
        }
        if (preparing()) {
            if (eager && t >= since) {
                hold();
            }
            if (holding) {
                held = (t - heldFrom) / (float) prep.ticks;
                if (held > SPOILED) {
                    holding = false;
                    last = held;
                    settle(0f, HandWord.OVERDONE);
                }
            } else if (!begun) {
                turnedAt = -100; // nothing is counted before the first touch
            }
            return;
        }
        if (prep == null && !begun) {
            beatAt = t + FIRST_BEAT; // the beat waits for the first click, which only takes up the pestle
            return;
        }
        if (t - beatAt > interval() / 2) {
            cue("craft.grind_miss", 0.6f);
            strike(0f, HandWord.MISSED, beatAt + interval());
        }
    }

    @Override
    protected boolean hit(int part, int lag) {
        if (endAt >= 0) {
            return false;
        }
        if (preparing()) {
            if (holding || eager || t < since && !prep.hold) {
                return false; // the last piece is still falling
            }
            turnGlass();
            if (prep.hold) {
                eager = true;
                if (t >= since) {
                    hold();
                }
                return true;
            }
            acted();
            judge(swing(t - lag - since));
            return true;
        }
        if (prep == null && !begun) {
            acted();
            turnGlass();
            beatAt = t + FIRST_BEAT;
            return true;
        }
        int off = t - lag - beatAt;
        if (off < -interval() * 0.6f) {
            return false; // the pestle is still going up
        }
        acted();
        float wide = window();
        boolean perfect = Math.abs(off) <= wide * 0.5f;
        if (Math.abs(off) <= wide) {
            cue("craft.grind", 0.9f + 0.03f * strike);
            // a pestle that falls right goes up again the sooner
            strike(1f, perfect ? HandWord.PERFECT : HandWord.GOOD, t + interval() - (perfect ? 4 : 0));
        } else {
            cue("craft.grind_miss", 0.7f);
            strike(0.35f, off < 0 ? HandWord.EARLY : HandWord.LATE, t + interval());
        }
        return true;
    }

    private void hold() {
        eager = false;
        holding = true;
        heldFrom = t;
        held = 0f;
        acted();
        cue("prep." + prep.id(), 0.9f + 0.1f * done);
    }

    private void turnGlass() {
        if (turnedAt < 0) {
            turnedAt = t;
            cue("brew.sand", 1.2f);
        }
    }

    @Override
    protected boolean letGo(int lag) {
        if (!holding) {
            boolean waited = eager;
            eager = false;
            return waited;
        }
        holding = false;
        held = Math.max(0f, (t - lag - heldFrom) / (float) prep.ticks);
        judge(held);
        return true;
    }

    /** The knife, the petal, the blade or the held thing stands there: how good is it? */
    private void judge(float at) {
        last = at;
        float mark = marks[done];
        float wide = wide();
        float off = Math.abs(at - mark);
        if (off <= wide) {
            cue(prep.hold ? "prep.done" : "prep." + prep.id(), 0.95f + 0.1f * done);
            settle(1f, off <= wide * 0.5f ? HandWord.PERFECT : HandWord.GOOD);
        } else if (prep.hold) {
            settle(at < mark ? 0.35f : 0.1f, at < mark ? HandWord.UNDERDONE : HandWord.OVERDONE);
        } else {
            cue("prep." + prep.id(), 0.7f);
            settle(off < wide * 2f ? 0.35f : 0f, HandWord.MISSED);
        }
    }

    private void settle(float share, HandWord w) {
        if (share <= 0.1f) {
            cue("craft.grind_miss", 0.7f);
        }
        say(w);
        note(share);
        done++;
        since = t + PAUSE;
        held = 0f;
        if (done >= PREPS) {
            beatAt = t + FIRST_BEAT;
        }
    }

    private void strike(float share, HandWord w, int next) {
        say(w);
        note(share);
        strike++;
        beatAt = next;
        if (strike >= strikes()) {
            endAt = t + 14; // the pestle comes to rest, the powder is poured out
        }
    }

    private void note(float share) {
        int i = done + strike;
        if (i < came.length) {
            came[i] = share >= 0.8f ? 3 : share >= 0.3f ? 2 : 1;
        }
        got += share;
    }

    /** The best grade is for work without a slip; the middle ones forgive a little. */
    @Override
    public int grade() {
        return got >= size - 0.5f ? 3 : got >= size * 0.75f ? 2 : got >= size * 0.375f ? 1 : 0;
    }

    // -------------------------------------------------------------------------------------------------- the look

    /** The plant is still being made ready. */
    public boolean preparing() {
        return done < preps();
    }

    /** How many times it has been. */
    public int prepared() {
        return done;
    }

    public int struck() {
        return strike;
    }

    public int beatAt() {
        return beatAt;
    }

    public int interval() {
        return Math.round(BEAT * (1 + Math.max(0f, ease) * 0.3f));
    }

    public int endAt() {
        return endAt;
    }

    /** How long the sand runs: longer in a quiet hand. */
    private float glass() {
        return SAND * (1f + 0.4f * ease);
    }

    @Override
    public float sand(float partial) {
        return turnedAt < 0 ? 0f : Mth.clamp((t + partial - turnedAt) / glass(), 0f, 1f);
    }

    @Override
    public int turnedAt() {
        return turnedAt;
    }

    /** How the action numbered so came out: 0 not yet, 1 spoiled, 2 so-so, 3 good. */
    public int came(int i) {
        return i < came.length ? came[i] : 0;
    }

    @Override
    public boolean holding() {
        return holding || eager;
    }

    /** Where the knife, the petal, the blade stands, or how far the held thing is, 0..1 (over 1: spoiling). */
    public float value(float partial) {
        if (!preparing()) {
            return 0f;
        }
        return prep.hold ? holding ? (t + partial - heldFrom) / prep.ticks : 0f : swing(t + partial - since);
    }

    private float swing(float p) {
        if (p <= 0) {
            return 0f;
        }
        float f = p / prep.ticks;
        return prep == Prep.SPLIT ? Math.min(1f, Mth.frac(f * 0.8f) * 1.25f) // up, and a moment to start over
            : 0.5f - 0.5f * Mth.cos(f * Mth.TWO_PI);
    }

    /** Where the action before this one stopped. */
    public float last() {
        return last;
    }

    /** The hands rest: the cut-off piece is falling. */
    public boolean resting() {
        return t < since;
    }

    /** Where it should be for this action. */
    public float mark() {
        return mark(done);
    }

    public float mark(int i) {
        return marks[Math.min(i, PREPS - 1)];
    }

    /** Half the width of the good place around the mark. */
    public float wide() {
        return prep == null ? 0f : prep.wide * (1f + 1.2f * ease);
    }

    @Override
    public String step(boolean mine) {
        return endAt >= 0 ? null : preparing() ? prep.id() : "grind";
    }

    @Override
    protected void numbers(Numbers n) {
        super.numbers(n);
        turnedAt = n.n(turnedAt);
        done = n.n(done);
        since = n.n(since);
        holding = n.b(holding);
        eager = n.b(eager);
        heldFrom = n.n(heldFrom);
        held = n.f(held);
        last = n.f(last);
        strike = n.n(strike);
        beatAt = n.n(beatAt);
        endAt = n.n(endAt);
        got = n.f(got);
        for (int i = 0; i < came.length; i++) {
            came[i] = n.n(came[i]);
        }
    }
}

package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.brew.BrewPlan.Kind;
import com.example.mod_template.alchemy.brew.BrewPlan.Task;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * One batch brewed by hand at the alchemy table: the base and the ingredients, the fire and the bellows, the hourglass,
 * the ladle, the pouring. Every action leaves its mark on the grade (0..3), except the pouring, which is only about the
 * experience: a finished brew is never taken away. The server's copy decides; a client keeps one of its own, ticking by
 * the same rules between two updates, and draws it.
 *
 * <p>Nothing here ever stops for good: what is not done in time is let pass (and counts as missed), and a brew left
 * alone goes back to the table, which finishes it by itself as it always did.
 */
public final class HandBrew {

    public enum Phase {
        /** The base is in; the first ingredients are to be thrown, at leisure. */
        FILL,
        /** All in: the hourglass starts the brew. */
        START,
        /** The sand runs. */
        RUN,
        /** The sand has run out: the glass is to be turned. */
        TURN,
        /** The last sand has run out: the pot comes off the fire. */
        LIFT,
        POUR,
        DONE
    }

    /** How long the answer to the sand running out is as good as at once, and when the glass turns without a hand. */
    public static final int PROMPT = 32;
    public static final int TOO_LATE = 110;
    public static final int THROW_WINDOW = 50;
    /** The first stroke comes this long after it is asked for, the next ones one beat apart (an ether may have its own: {@link Temper}). */
    public static final int FIRST_BEAT = 18;
    public static final int BEAT = 16;
    /** The bellows need this long to fill again. */
    public static final int PUMP_TICKS = 7;
    /** Without a hand for this long the brew is left to the table. */
    public static final int LEFT_ALONE = 20 * 14;
    /** A bottle fills in this many ticks; it is right between {@link #FULL} and {@link #BRIM}. */
    public static final int BOTTLE_TICKS = 26;
    public static final float FULL = 0.80f;
    public static final float BRIM = 1.06f;

    /**
     * A golden bubble stays this long, and waits while the ladle goes round. It comes when nothing else is to be done sooner
     * than {@link #GOLD_ROOM}; a hasty brew that leaves no such rest gets it {@link #GOLD_PATIENCE} later all the same.
     */
    public static final int GOLD_LIFE = 38;
    private static final int GOLD_ROOM = 12;
    private static final float GOLD_PATIENCE = 0.1f;

    public static final float LIT = 0.40f;
    private static final float PUMP = 0.15f;
    private static final float COOLING = 0.0030f;
    /** The fire is in the right band between these: a simmer, a rolling boil. */
    private static final float[] SIMMER = {0.22f, 0.57f};
    private static final float[] BOIL = {0.60f, 0.93f};
    /** After a change of fire the brewer has this long to get there. */
    private static final int HEAT_GRACE = 60;

    private static final float STROKE_WEIGHT = 1f;
    private static final float THROW_WEIGHT = 1f;
    private static final float GLASS_WEIGHT = 1.5f;

    public final BrewPlan plan;
    /** The alchemist's ease (0..0.72): how much wider the mark of a stroke is. */
    public final float ease;

    private Phase phase = Phase.FILL;
    /** Ticks since the base went in, and when the phase began. */
    private int t;
    private int since;
    private int turn;
    private float clock;
    private int thrown;
    private int thrownAt = -100;
    private int task;
    /** When the open task was asked for, -1 none is open. */
    private int asked = -1;
    private int stroke;
    private int strokeAt = -100;
    private boolean strokeRight;
    private boolean strokeGood;
    private int turnedAt = -100;
    private float heat = LIT;
    private int pumpAt = -100;
    private int helperAt = -1000;
    private int heatOk;
    private int heatAll;
    private int heatFrom;
    private float foam;
    private float got;
    private float most;
    private int mistakes;
    private int bottle;
    private boolean pouring;
    private float fill;
    private int[] filled;
    private int good;
    private int lastAct;
    private boolean alone;
    @Nullable
    private HandWord word;
    private int wordAt = -100;
    private int seen;
    /** The golden bubble: at which part of the brew it may come (-1 never), when it came, whether it was caught (1) or is gone (2). */
    private float goldDue = -1f;
    private int goldFrom = -1;
    private int gold;
    /** The ether of life has healed the one mistake it heals. */
    private boolean mended;
    private int mendedAt = -100;

    public HandBrew(BrewPlan plan, float ease, boolean allIn) {
        this.plan = plan;
        this.ease = Math.max(-0.25f, Math.min(0.72f, ease));
        this.filled = new int[plan.bottles()];
        if (allIn) { // the table had already taken the ingredients: only the fire, the glass and the ladle are left
            thrown = plan.firstThrows();
            phase = Phase.START;
        } else if (plan.firstThrows() == 0) {
            phase = Phase.START;
        }
    }

    /** A golden bubble will rise in this brew once so much of it is done (0..1). */
    public HandBrew golden(float due) {
        goldDue = due;
        return this;
    }

    // ------------------------------------------------------------------------------------------------- the rules

    /** One tick. Returns whether something happened by itself that everyone should hear of. */
    public boolean tick() {
        int before = seen;
        t++;
        if (phase != Phase.FILL && phase != Phase.START) {
            // until the glass is turned the fire waits too; a fire too strong for a simmer settles by itself, and quickly
            heat += (0.05f - heat) * (!vigorous() && heat > SIMMER[1] ? COOLING * 4f : COOLING * plan.temper().cooling());
        }
        foam = Math.max(0f, foam - 0.008f);
        if (goldFrom >= 0 && gold == 0 && phase == Phase.RUN && open() != null && open().kind() == Kind.STIR) {
            goldFrom++;
        }
        if (goldFrom >= 0 && gold == 0 && t - goldFrom > GOLD_LIFE) {
            gold = 2;
            seen++;
        }
        switch (phase) {
            case RUN -> run();
            case TURN, LIFT -> {
                keepFire();
                if (t - since >= TOO_LATE) {
                    score(0f, GLASS_WEIGHT);
                    say(HandWord.OVERBOILED);
                    next();
                }
            }
            case POUR -> pour();
            default -> { }
        }
        if (phase != Phase.DONE && phase != Phase.POUR
            && t - lastAct > (phase == Phase.FILL || phase == Phase.START ? 20 * 60 : LEFT_ALONE)) {
            alone = true;
        }
        return before != seen;
    }

    private void run() {
        clock += keepFire();
        Task open = open();
        if (open == null) {
            Task next = task < plan.tasks().size() ? plan.tasks().get(task) : null;
            boolean here = next != null && next.turn() == turn;
            if (goldDue >= 0f && goldFrom < 0 && done() >= goldDue
                && (done() >= goldDue + GOLD_PATIENCE || (here ? next.at() : 1f) * plan.turnTicks() - clock >= GOLD_ROOM)) {
                goldFrom = t;
                seen++;
            }
            if (here) {
                if (clock >= next.at() * plan.turnTicks()) {
                    asked = t;
                    stroke = 0;
                    seen++;
                }
            } else if (clock >= plan.turnTicks()) {
                clock = plan.turnTicks();
                to(turn + 1 < plan.turns() ? Phase.TURN : Phase.LIFT);
            }
        } else if (open.kind() == Kind.THROW) {
            if (t - asked > THROW_WINDOW) {
                thrown++;
                thrownAt = t;
                score(0.35f, THROW_WEIGHT);
                say(HandWord.THROWN_LATE);
                close();
            }
        } else if (t - beat(stroke) > BEAT / 2) {
            score(0f, STROKE_WEIGHT);
            foam = Math.min(1f, foam + 0.22f);
            say(HandWord.MISSED);
            stroke(open);
        }
    }

    /** The fire's part of a tick: how much of the brew passes in it. */
    private float keepFire() {
        boolean boil = vigorous();
        float[] band = band();
        if (t - heatFrom > HEAT_GRACE) {
            heatAll++;
            heatOk += heat >= band[0] && heat <= band[1] ? 1 : 0;
        }
        if (heat > band[1] && t - heatFrom > HEAT_GRACE) {
            float over = foam;
            foam = Math.min(1f, foam + (boil ? 0.030f : 0.020f) * plan.temper().foam());
            if (over < 0.75f && foam >= 0.75f) {
                if (!mends()) {
                    got -= 1f; // some of it is lost in the fire
                    mistakes++;
                }
                say(HandWord.BOILS_OVER);
            }
            return 1f;
        }
        if (heat < band[0]) {
            if ((t - heatFrom & 63) == 63) {
                say(HandWord.WENT_COLD);
            }
            return 0.55f; // on a fire too low the sand runs, but the brew hardly moves: it is only time that is lost
        }
        return 1f;
    }

    private void pour() {
        if (pouring) {
            fill += 1f / BOTTLE_TICKS;
            if (fill > BRIM) {
                corked(false);
            }
        } else if (t - lastAct > 20 * 10) {
            corked(false); // nobody holds the pot: it is poured out as it comes
        }
    }

    private void corked(boolean clean) {
        filled[bottle] = clean ? 2 : 1;
        good += clean ? 1 : 0;
        say(clean ? HandWord.CORKED : HandWord.SPILLED);
        bottle++;
        fill = 0f;
        pouring = false;
        if (!clean && t - lastAct > 20 * 10) {
            lastAct = t - 20 * 10 + 12; // the next one follows soon
        }
        if (bottle >= plan.bottles()) {
            to(Phase.DONE);
        }
    }

    private void to(Phase next) {
        phase = next;
        since = t;
        seen++;
    }

    /** On from an empty glass: the next turn, or the pot is off the fire. */
    private void next() {
        if (phase == Phase.TURN) {
            turn++;
            clock = 0f;
            turnedAt = t;
            if (plan.vigorous()[turn] != plan.vigorous()[turn - 1]) {
                heatFrom = t;
            }
            if (plan.temper() == Temper.SOUL) {
                heat = Math.max(0.05f, heat - Temper.FED);
                heatFrom = t; // time to feed the fire again
            }
            to(Phase.RUN);
        } else {
            lastAct = Math.max(lastAct, t - 100);
            to(plan.bottles() > 0 ? Phase.POUR : Phase.DONE);
        }
    }

    private void close() {
        asked = -1;
        task++;
        seen++;
    }

    private void stroke(Task open) {
        stroke++;
        seen++;
        if (stroke >= open.strokes()) {
            close();
        }
    }

    private void score(float share, float weight) {
        if (share < 0.5f && mends()) {
            return; // as if it had not been
        }
        got += share * weight;
        most += weight;
        mistakes += share < 0.5f ? 1 : 0;
    }

    /** Whether the ether of life takes this mistake on itself: it does so once. */
    private boolean mends() {
        if (plan.temper() != Temper.LIFE || mended) {
            return false;
        }
        mended = true;
        mendedAt = t;
        return true;
    }

    private void say(HandWord w) {
        word = mendedAt == t && w.tone <= 1 ? HandWord.MENDED : w;
        wordAt = t;
        seen++;
    }

    // ------------------------------------------------------------------------------------------------- the hands

    /**
     * A click on the pot, on its right or left side as the player stands; {@code lag}: how many ticks ago the player saw
     * it. Returns whether the pot had a use for it.
     */
    public boolean pot(boolean right, int lag) {
        if (catches(lag)) {
            lastAct = t;
            gold = 1;
            say(HandWord.GOLDEN);
            return true;
        }
        switch (phase) {
            case FILL -> {
                lastAct = t;
                thrown++;
                thrownAt = t;
                say(HandWord.THROWN);
                if (thrown >= plan.firstThrows()) {
                    to(Phase.START);
                }
                return true;
            }
            case START, TURN -> {
                say(HandWord.NOT_YET);
                return false;
            }
            case RUN -> {
                return dip(right, lag);
            }
            case LIFT -> {
                lastAct = t;
                promptly(lag, HandWord.LIFTED);
                return true;
            }
            case POUR -> {
                lastAct = t;
                pouring = true;
                seen++;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Whether a click on the pot is for the golden bubble: always, but for a stroke that is due just now; so it never spoils one. */
    private boolean catches(int lag) {
        if (goldFrom < 0 || gold != 0 || t - lag - goldFrom > GOLD_LIFE || phase != Phase.RUN && phase != Phase.TURN && phase != Phase.LIFT) {
            return false;
        }
        Task open = open();
        return open == null || open.kind() == Kind.THROW || Math.abs(t - lag - beat(stroke)) > window() + 1f;
    }

    private boolean dip(boolean right, int lag) {
        Task open = open();
        if (open == null) {
            say(HandWord.NOT_YET);
            return false;
        }
        lastAct = t;
        if (open.kind() == Kind.THROW) {
            thrown++;
            thrownAt = t;
            score(1f, THROW_WEIGHT);
            say(HandWord.THROWN);
            close();
            return true;
        }
        int off = t - lag - beat(stroke);
        if (stroke == 0 && off < -BEAT) {
            return false; // the ladle is only being taken up
        }
        float wide = window();
        strokeAt = t;
        strokeRight = right;
        boolean wrong = right != open.clockwise(stroke);
        strokeGood = !wrong && Math.abs(off) <= wide;
        if (wrong) {
            score(-0.6f, STROKE_WEIGHT); // it undoes a good stroke
            foam = Math.min(1f, foam + 0.40f);
            say(HandWord.WRONG_WAY);
        } else if (Math.abs(off) <= wide * 0.5f) {
            score(1f, STROKE_WEIGHT);
            say(HandWord.PERFECT);
        } else if (Math.abs(off) <= wide) {
            score(0.85f, STROKE_WEIGHT);
            say(HandWord.GOOD);
        } else {
            score(0.35f, STROKE_WEIGHT);
            foam = Math.min(1f, foam + 0.10f);
            say(off < 0 ? HandWord.EARLY : HandWord.LATE);
        }
        stroke(open);
        return true;
    }

    /** The hourglass: starts the brew, turns it when the sand has run out. */
    public boolean glass(int lag) {
        if (phase == Phase.START) {
            lastAct = t;
            turnedAt = t;
            heatFrom = t;
            say(HandWord.TURNED);
            to(Phase.RUN);
            return true;
        }
        if (phase == Phase.TURN) {
            lastAct = t;
            promptly(lag, HandWord.TURNED);
            return true;
        }
        if (phase == Phase.RUN) {
            say(HandWord.SAND_RUNS);
        }
        return false;
    }

    private void promptly(int lag, HandWord well) {
        int late = Math.max(0, t - lag - since - PROMPT);
        float share = Mth.clamp(1f - late / 60f, 0.2f, 1f);
        score(share, GLASS_WEIGHT);
        say(share >= 0.7f ? well : HandWord.TURNED_LATE);
        next();
    }

    /** A stroke of the bellows, by the brewer or by somebody helping. */
    public boolean pump(boolean helper) {
        if (t - pumpAt < PUMP_TICKS || phase == Phase.POUR || phase == Phase.DONE) {
            return false;
        }
        pumpAt = t;
        heat = Math.min(1.15f, heat + PUMP);
        if (helper) {
            helperAt = t;
        } else {
            lastAct = t;
        }
        seen++;
        return true;
    }

    /** The pouring hand lets go. */
    public boolean release(int lag) {
        if (phase != Phase.POUR || !pouring) {
            return false;
        }
        lastAct = t;
        fill = Math.max(0f, fill - (float) lag / BOTTLE_TICKS);
        pouring = false;
        if (fill >= FULL) {
            corked(true);
        } else {
            seen++; // not full yet: hold on again
        }
        return true;
    }

    // -------------------------------------------------------------------------------------------------- the look

    public Phase phase() {
        return phase;
    }

    @Nullable
    public Task open() {
        return asked >= 0 && task < plan.tasks().size() ? plan.tasks().get(task) : null;
    }

    /** What comes after the open task in this turn, or in the turns after it. */
    @Nullable
    public Task upcoming() {
        int i = asked >= 0 ? task + 1 : task;
        return i < plan.tasks().size() ? plan.tasks().get(i) : null;
    }

    public int time() {
        return t;
    }

    public int since() {
        return since;
    }

    public int turn() {
        return turn;
    }

    /** How much of this turn's sand has run, 0..1. */
    public float sand() {
        return phase == Phase.RUN ? Mth.clamp(clock / plan.turnTicks(), 0f, 1f)
            : phase == Phase.FILL || phase == Phase.START ? 0f : 1f;
    }

    /** How much of the whole brew is done, 0..1. */
    public float done() {
        return switch (phase) {
            case FILL, START -> 0f;
            case RUN, TURN -> (turn + clock / plan.turnTicks()) / plan.turns();
            default -> 1f;
        };
    }

    public int thrown() {
        return thrown;
    }

    public int thrownAt() {
        return thrownAt;
    }

    public int turnedAt() {
        return turnedAt;
    }

    public int pumpAt() {
        return pumpAt;
    }

    public int strokeIndex() {
        return stroke;
    }

    public int strokeAt() {
        return strokeAt;
    }

    public boolean strokeRight() {
        return strokeRight;
    }

    public boolean strokeGood() {
        return strokeGood;
    }

    public int asked() {
        return asked;
    }

    /** When this stroke of the open stir is due. */
    public int beat(int stroke) {
        return asked + FIRST_BEAT + plan.temper().after(stroke);
    }

    /** How far off its beat a stroke may be and still be good, in ticks; wider while somebody keeps the bellows. */
    public float window() {
        return (3f + 4.5f * ease) * (helped() ? 1.35f : 1f) * plan.temper().wide();
    }

    public boolean helped() {
        return t - helperAt < 20 * 6;
    }

    public boolean vigorous() {
        return plan.vigorous()[Math.min(turn, plan.turns() - 1)];
    }

    /** The fire wanted now: from, to. */
    public float[] band() {
        return vigorous() ? BOIL : SIMMER;
    }

    public float heat() {
        return heat;
    }

    /** Whether it is time for the bellows: the fire is, or soon will be, too low. */
    public boolean wantsAir() {
        return phase != Phase.POUR && phase != Phase.DONE && phase != Phase.LIFT && heat < band()[0] + 0.04f;
    }

    public float foam() {
        return foam;
    }

    public int mistakes() {
        return mistakes;
    }

    public int bottle() {
        return bottle;
    }

    public boolean pouring() {
        return pouring;
    }

    public float fill() {
        return fill;
    }

    /** How a bottle came out: 0 not filled yet, 1 with a spill, 2 clean. */
    public int filled(int i) {
        return i < filled.length ? filled[i] : 0;
    }

    /** How far a golden bubble in the pot has come, 0..1; below 0 there is none. */
    public float goldAge() {
        return goldFrom < 0 || gold != 0 ? -1f : Math.min(1f, (float) (t - goldFrom) / GOLD_LIFE);
    }

    /** Whether the brewer caught it. */
    public boolean gold() {
        return gold == 1;
    }

    @Nullable
    public HandWord word() {
        return word;
    }

    public int wordAt() {
        return wordAt;
    }

    /** Nobody has touched it for long: the table finishes it as if it had never been stirred. */
    public boolean alone() {
        return alone;
    }

    /** The grade of the hands, 0..3, for everything done until now. */
    public int grade() {
        float share = share();
        return share >= 0.88f ? 3 : share >= 0.68f ? 2 : share >= 0.42f ? 1 : 0;
    }

    /** The share of what could have been done well that was, 0..1. */
    public float share() {
        boolean boils = false;
        for (boolean b : plan.vigorous()) {
            boils |= b;
        }
        float weight = heatAll == 0 ? 0f : boils ? 3f : 2f;
        float fire = heatAll == 0 ? 0f : (float) heatOk / heatAll;
        return most + weight == 0f ? 0f : Mth.clamp((got + fire * weight) / (most + weight), 0f, 1f);
    }

    /** What the pouring does to the experience: all of it when every bottle was filled clean. */
    public float poured() {
        return plan.bottles() == 0 ? 1f : 0.85f + 0.15f * good / plan.bottles();
    }

    // -------------------------------------------------------------------------------------------- saved and sent

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("i", new int[] {phase.ordinal(), t, since, turn, thrown, thrownAt, task, asked, stroke, strokeAt,
            strokeRight ? 1 : 0, strokeGood ? 1 : 0, turnedAt, pumpAt, helperAt, heatOk, heatAll, heatFrom, mistakes, bottle,
            pouring ? 1 : 0, good, lastAct, word == null ? -1 : word.ordinal(), wordAt, alone ? 1 : 0,
            goldFrom, gold, mended ? 1 : 0});
        tag.putIntArray("f", new int[] {bits(clock), bits(heat), bits(foam), bits(got), bits(most), bits(fill), bits(goldDue)});
        tag.putIntArray("filled", filled);
        return tag;
    }

    /** Takes over what {@link #save} wrote; a tag of another shape is left alone. */
    public boolean load(CompoundTag tag) {
        int[] i = tag.getIntArray("i");
        int[] f = tag.getIntArray("f");
        if (i.length != 29 || f.length != 7 || i[0] < 0 || i[0] >= Phase.values().length) {
            return false;
        }
        phase = Phase.values()[i[0]];
        t = i[1];
        since = i[2];
        turn = Mth.clamp(i[3], 0, plan.turns() - 1);
        thrown = i[4];
        thrownAt = i[5];
        task = Math.max(0, i[6]);
        asked = i[7];
        stroke = i[8];
        strokeAt = i[9];
        strokeRight = i[10] != 0;
        strokeGood = i[11] != 0;
        turnedAt = i[12];
        pumpAt = i[13];
        helperAt = i[14];
        heatOk = i[15];
        heatAll = i[16];
        heatFrom = i[17];
        mistakes = i[18];
        bottle = i[19];
        pouring = i[20] != 0;
        good = i[21];
        lastAct = i[22];
        word = i[23] < 0 || i[23] >= HandWord.values().length ? null : HandWord.values()[i[23]];
        wordAt = i[24];
        alone = i[25] != 0;
        goldFrom = i[26];
        gold = i[27];
        mended = i[28] != 0;
        goldDue = Float.intBitsToFloat(f[6]);
        clock = Float.intBitsToFloat(f[0]);
        heat = Float.intBitsToFloat(f[1]);
        foam = Float.intBitsToFloat(f[2]);
        got = Float.intBitsToFloat(f[3]);
        most = Float.intBitsToFloat(f[4]);
        fill = Float.intBitsToFloat(f[5]);
        filled = Arrays.copyOf(tag.getIntArray("filled"), plan.bottles());
        if (phase == Phase.POUR && bottle >= plan.bottles()) {
            phase = Phase.DONE;
        }
        return true;
    }

    private static int bits(float f) {
        return Float.floatToIntBits(f);
    }
}

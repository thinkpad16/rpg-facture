package com.example.mod_template.alchemy.brew;

import com.example.mod_template.craft.CraftGame;
import java.util.Random;
import net.minecraft.util.Mth;

/**
 * A run of the alembic: what drips from its beak is first the head, then the heart, then the tail, and only the heart
 * is wanted. The flask is changed twice, as the drops change their colour; meanwhile the fire is to be blown up before
 * it goes out, and not so much that the still spits.
 */
public final class HandDistill extends HandWork {

    public static final int FIRE = 0;
    public static final int FLASK = 1;

    /** The still warms up before the first drop. */
    private static final int WARM_UP = 24;
    /** The drops change their colour within this much of the run. */
    private static final float FADE = 14f;
    private static final int BLOW_TICKS = 7;
    private static final float COOLING = 0.0056f;
    private static final float BLOW = 0.28f;
    public static final float LOW = 0.32f;
    public static final float HIGH = 0.84f;
    private static final float CUT_WEIGHT = 3f;
    private static final float FIRE_WEIGHT = 2f;

    /** Where in the run the head ends and the tail begins. */
    private final float[] ends = new float[2];

    private float run;
    private float heat = 0.62f;
    private int blowAt = -100;
    private int flask;
    private int changedAt = -100;
    private int endAt = -1;
    private float got;
    private int fireOk;
    private int fireAll;
    private boolean spat;
    /** What has dripped into each flask, and how much of it does not belong there, in ticks of the run. */
    private final float[] full = new float[3];
    private final float[] foul = new float[3];

    HandDistill(int what, long seed, int size, float ease) {
        super(CraftGame.DISTILL, what, seed, Mth.clamp(size, 60, 400), ease);
        Random random = new Random(seed);
        ends[0] = this.size * (0.20f + 0.10f * random.nextFloat());
        ends[1] = this.size * (0.66f + 0.12f * random.nextFloat());
        begun = true; // the fire is lit
    }

    // ------------------------------------------------------------------------------------------------- the rules

    @Override
    protected void step() {
        if (endAt >= 0) {
            over = t >= endAt;
            return;
        }
        heat = Math.max(0.05f, heat - COOLING);
        if (t < WARM_UP) {
            return;
        }
        fireAll++;
        boolean good = heat >= LOW && heat <= HIGH;
        fireOk += good ? 1 : 0;
        if (heat > HIGH && !spat) {
            spat = true;
            cue("brew.boil_over", 1.3f);
            say(HandWord.SPITS);
        } else if (heat < HIGH - 0.1f) {
            spat = false;
        }
        if (heat < LOW && (t & 63) == 0) {
            say(HandWord.FIRE_LOW);
        }
        // a low fire only takes time; a wild one drives everything over together
        float pace = heat < LOW ? 0.35f : heat > HIGH ? 1.35f : 1f;
        float before = run;
        run = Math.min(size, run + pace);
        full[flask] += pace;
        foul[flask] += part() == flask ? 0f : pace;
        if ((int) (before / 12) != (int) (run / 12)) {
            cue("craft.drip", 1.35f - 0.2f * part());
        }
        if (flask < 2 && run - ends[flask] > size * 0.22f) {
            change(0f, HandWord.MISSED); // it could not wait any longer
        } else if (run >= size) {
            endAt = t + 16;
            changed();
        }
    }

    @Override
    protected boolean hit(int part, int lag) {
        if (endAt >= 0) {
            return false;
        }
        if (part != FLASK) {
            if (t - blowAt < BLOW_TICKS) {
                return false;
            }
            blowAt = t;
            heat = Math.min(1.1f, heat + BLOW);
            acted();
            cue("forge.bellows", 1.5f);
            return true;
        }
        if (flask >= 2 || run - ends[flask] < -size * 0.16f || t - changedAt < 10) {
            say(HandWord.NOT_YET);
            return false;
        }
        float off = run - lag - ends[flask];
        float wide = 2f * window();
        if (Math.abs(off) <= wide) {
            change(Math.abs(off) <= wide * 0.5f ? 1f : 0.88f, flask == 0 ? HandWord.HEAD_OFF : HandWord.HEART_KEPT);
        } else {
            change(Math.max(0.05f, 0.65f - (Math.abs(off) - wide) / 30f), HandWord.MIXED);
        }
        return true;
    }

    private void change(float share, HandWord w) {
        got += share * CUT_WEIGHT;
        flask++;
        changedAt = t;
        acted();
        cue("brew.cork", share > 0.8f ? 1.3f : 0.9f);
        say(w);
        if (flask == 2) {
            endAt = t + 30; // the tail runs out into the last flask, and that is all
        }
    }

    @Override
    public int grade() {
        float fire = fireAll == 0 ? 0f : (float) fireOk / fireAll;
        float share = (got + fire * FIRE_WEIGHT) / (2 * CUT_WEIGHT + FIRE_WEIGHT);
        return share >= 0.88f ? 3 : share >= 0.68f ? 2 : share >= 0.42f ? 1 : 0;
    }

    // -------------------------------------------------------------------------------------------------- the look

    /** The glass is set for a steady fire: with a poor one the drops, not the sand, tell when to change the flask. */
    @Override
    public float sand(float partial) {
        return Mth.clamp((t + partial - WARM_UP) / size, 0f, 1f);
    }

    @Override
    public int turnedAt() {
        return WARM_UP;
    }

    @Override
    public float[] marks() {
        return new float[] {ends[0] / size, ends[1] / size};
    }

    /** What drips now: 0 the head, 1 the heart, 2 the tail. */
    public int part() {
        return run < ends[0] ? 0 : run < ends[1] ? 1 : 2;
    }

    /** The colour of the drops, gliding from part to part: 0 the head's, 1 the heart's, 2 the tail's. */
    public float shade() {
        float a = Mth.clamp((run - ends[0]) / FADE + 1f, 0f, 1f);
        float b = Mth.clamp((run - ends[1]) / FADE + 1f, 0f, 1f);
        return a + b;
    }

    /** Whether the drops are no longer what this flask is for. */
    public boolean wantsFlask() {
        return endAt < 0 && flask < 2 && run >= ends[flask] - 2f;
    }

    public boolean wantsAir() {
        return endAt < 0 && heat < LOW + 0.08f;
    }

    public boolean drips() {
        return t >= WARM_UP && (endAt < 0 || flask == 2 && t < endAt - 10);
    }

    public float heat() {
        return heat;
    }

    public int blowAt() {
        return blowAt;
    }

    /** The flask under the beak: 0, 1 or 2. */
    public int flask() {
        return flask;
    }

    public int changedAt() {
        return changedAt;
    }

    /** How full a flask is, 0..1. */
    public float full(int i) {
        return Mth.clamp(full[i] / (size * 0.62f), 0f, 1f);
    }

    /** How much of what is in a flask does not belong there, 0..1. */
    public float foul(int i) {
        return full[i] <= 0 ? 0f : foul[i] / full[i];
    }

    /** How much of the run is done, 0..1. */
    public float done() {
        return run / size;
    }

    @Override
    public String step(boolean mine) {
        return endAt >= 0 ? null : wantsFlask() ? "flask" : wantsAir() ? "blow" : part() == 0 ? "head" : flask == 1 ? "heart" : "tail";
    }

    @Override
    protected void numbers(Numbers n) {
        super.numbers(n);
        run = n.f(run);
        heat = n.f(heat);
        blowAt = n.n(blowAt);
        flask = Mth.clamp(n.n(flask), 0, 2);
        changedAt = n.n(changedAt);
        endAt = n.n(endAt);
        got = n.f(got);
        fireOk = n.n(fireOk);
        fireAll = n.n(fireAll);
        spat = n.b(spat);
        for (int i = 0; i < 3; i++) {
            full[i] = n.f(full[i]);
            foul[i] = n.f(foul[i]);
        }
    }
}

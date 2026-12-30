package com.example.mod_template.alchemy.brew;

import com.example.mod_template.craft.CraftGame;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Mth;

/** The circle's runes: they light up one after another, and are then touched in the same order. */
public final class HandRunes extends HandWork {

    private static final int BEFORE = 16;
    private static final int GAP = 4;
    /** The sand for the touching: so much, and so much more for every rune. */
    private static final int SAND = 20 * 5;
    private static final int SAND_EACH = 20 * 2;
    /** So many wrong ones and the runes go out. */
    private static final int TOO_MANY = 4;

    private final int[] order;
    private int next;
    private int misses;
    private int wrong = -1;
    private int wrongAt = -100;
    private int endAt = -1;

    /** Fire, water, air, earth, aether. */
    private static final int[] COLOURS = {0xFF7A38, 0x4AA6FF, 0xC8F2FF, 0x86E05A, 0xD08CFF};

    public static int colour(int rune) {
        return COLOURS[Math.floorMod(rune, COLOURS.length)];
    }

    HandRunes(int what, long seed, int size, float ease) {
        super(CraftGame.RUNES, what, seed, Mth.clamp(size, 3, 5), ease);
        Random random = new Random(seed);
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < this.size; i++) {
            left.add(i);
        }
        order = new int[this.size];
        for (int i = 0; i < this.size; i++) {
            order[i] = left.remove(random.nextInt(left.size()));
        }
        begun = true;
    }

    // ------------------------------------------------------------------------------------------------- the rules

    @Override
    protected void step() {
        if (endAt >= 0) {
            over = t >= endAt;
            return;
        }
        if (t < shown()) {
            int turn = turn();
            if (t >= BEFORE && (t - BEFORE) % turn == 0) {
                cue("craft.rune", pitch(order[(t - BEFORE) / turn]));
            }
            return;
        }
        if (sand(0f) >= 1f) { // the runes burn as long as the sand runs
            cue("craft.rune_wrong", 0.6f);
            say(HandWord.CANDLES_OUT);
            endAt = t + 14;
        }
    }

    @Override
    protected boolean hit(int part, int lag) {
        if (endAt >= 0 || part < 0 || part >= size) {
            return false;
        }
        if (t - lag < shown()) {
            say(HandWord.WATCH);
            return false;
        }
        for (int i = 0; i < next; i++) {
            if (order[i] == part) {
                return false; // it is lit already
            }
        }
        acted();
        if (part == order[next]) {
            next++;
            cue("craft.rune", pitch(part));
            say(next == size && misses == 0 ? HandWord.PERFECT : HandWord.RUNE);
            if (next == size) {
                endAt = t + 14;
            }
        } else {
            cue("craft.rune_wrong", 0.7f);
            miss(part, HandWord.WRONG_RUNE);
        }
        return true;
    }

    private void miss(int part, HandWord w) {
        misses++;
        wrong = part;
        wrongAt = t;
        say(w);
        if (misses >= TOO_MANY) {
            endAt = t + 14;
        }
    }

    @Override
    public int grade() {
        return next < size ? 0 : misses == 0 ? 3 : misses == 1 ? 2 : misses == 2 ? 1 : 0;
    }

    private static float pitch(int rune) {
        return 0.8f + 0.12f * rune;
    }

    /** How long a rune stays lit while the order is shown. */
    private int show() {
        return Math.round(16 * (1 + ease * 0.5f));
    }

    private int turn() {
        return show() + GAP;
    }

    // -------------------------------------------------------------------------------------------------- the look

    /** When all have been shown and the hands may begin. */
    public int shown() {
        return BEFORE + size * turn();
    }

    @Override
    public float sand(float partial) {
        return Mth.clamp((t + partial - shown()) / ((SAND + SAND_EACH * size) * (1f + 0.4f * ease)), 0f, 1f);
    }

    @Override
    public int turnedAt() {
        return showing() ? -100 : shown();
    }

    public boolean showing() {
        return t < shown();
    }

    /** How bright a rune is now, 0..1: shown in its turn, or already touched. */
    public float light(int rune, float partial) {
        float now = t + partial;
        if (now < shown()) {
            float p = now - BEFORE;
            int i = Mth.floor(p / turn());
            if (p < 0 || i >= size || order[i] != rune) {
                return 0f;
            }
            float f = (p - i * turn()) / show();
            return f >= 1f ? 0f : Mth.clamp(Mth.sin(f * Mth.PI) * 1.8f, 0f, 1f);
        }
        if (touched(rune)) {
            return endAt >= 0 && next < size ? 0f : 1f;
        }
        // after a slip the right one flickers, as a reminder
        return endAt < 0 && next < size && order[next] == rune && now - wrongAt > 6 && now - wrongAt < 26
            ? 0.5f + 0.4f * Mth.sin(now * 1.1f) : 0f;
    }

    public boolean touched(int rune) {
        for (int i = 0; i < next; i++) {
            if (order[i] == rune) {
                return true;
            }
        }
        return false;
    }

    /** The rune touched as number {@code i}, or -1 when it has not come to that yet. */
    public int touchedAs(int i) {
        return i < next ? order[i] : -1;
    }

    /** The rune to be touched now. */
    public int wanted() {
        return next < size ? order[next] : -1;
    }

    public int touchedCount() {
        return next;
    }

    /** The rune that was just touched wrongly, for a short while; -1 none. */
    public int wrong() {
        return t - wrongAt < 12 ? wrong : -1;
    }

    public int endAt() {
        return endAt;
    }

    @Override
    public String step(boolean mine) {
        return endAt >= 0 ? null : showing() ? "watch" : "touch";
    }

    @Override
    protected void numbers(Numbers n) {
        super.numbers(n);
        next = Mth.clamp(n.n(next), 0, size);
        misses = n.n(misses);
        wrong = n.n(wrong);
        wrongAt = n.n(wrongAt);
        endAt = n.n(endAt);
    }
}

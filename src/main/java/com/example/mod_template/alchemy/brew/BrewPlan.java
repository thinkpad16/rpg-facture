package com.example.mod_template.alchemy.brew;

import java.util.ArrayList;
import java.util.List;

/**
 * What the hands have to do for one recipe of the alchemy table. Nothing is written into the recipes: the plan is worked
 * out from the recipe itself (its id, level, time, how many ingredients and bottles), always the same for the same
 * recipe, so every recipe of the table, a brewing stand's mix or another mod's has its own steps and the book can show
 * them beforehand.
 */
public record BrewPlan(int turns, int turnTicks, boolean[] vigorous, int firstThrows, List<Task> tasks, int bottles, Temper temper) {

    public enum Kind {
        /** The next ingredient goes in; {@code arg}: which one. */
        THROW,
        /** Strokes of the ladle; {@code arg}: see {@link Task#strokes} and {@link Task#clockwise}. */
        STIR
    }

    /** Something to do in a turn of the hourglass, asked for when that part {@code at} of its sand has run. */
    public record Task(Kind kind, int turn, float at, int arg) {

        public int strokes() {
            return kind == Kind.STIR ? arg >> 8 : 1;
        }

        /** Which way this stroke goes: clockwise is the right side of the pot as the brewer sees it. */
        public boolean clockwise(int stroke) {
            return (arg >> stroke & 1) != 0;
        }
    }

    /** A turn of the hourglass is never shorter than this: a task and a look around must fit in. */
    static final int SHORTEST_TURN = 88;
    static final int MOST_TURNS = 5;

    /**
     * @param id      the recipe's id: it settles which way each stir goes
     * @param level   the alchemist level the recipe opens at: higher ones ask for more strokes and turn the ladle back
     * @param time    how long the table would brew it by itself, in ticks
     * @param stuffs  how many ingredients are thrown in (bottles and a potion poured in as the base are not)
     * @param bottles how many bottles it fills, 0 when it makes no drink
     * @param strong  an oil, a strong potion: it needs a rolling boil all the way
     */
    public static BrewPlan of(String id, int level, int time, int stuffs, int bottles, boolean strong) {
        int hash = id.hashCode() * 0x9E3779B1;
        // the hands are at work before the sand and after it, so the sand itself is a little shorter than the bare brew
        int sand = Math.max(60, Math.round(time * 0.85f));
        int turns = Math.max(1, Math.min(MOST_TURNS, Math.round(sand / 105f)));
        while (turns > 1 && sand / turns < SHORTEST_TURN) {
            turns--;
        }
        boolean[] vigorous = new boolean[turns];
        for (int i = 0; i < turns; i++) {
            // a master's brew starts gently and ends gently; in between it rolls
            vigorous[i] = strong || level >= 40 && level < 60 && i > 0 || level >= 60 && (i & 1) == 1;
        }

        int room = turns * 2 - 1; // the first moment of the first turn is a stir: what went in first must not stick
        int late = Math.min(Math.max(0, stuffs - 1), Math.max(0, room / 2 + (turns > 1 ? 1 : 0)));
        int first = stuffs - late;
        List<Kind> order = new ArrayList<>();
        order.add(Kind.STIR);
        for (int i = 0; i < late; i++) {
            order.add(Kind.THROW);
            order.add(Kind.STIR);
        }
        while (order.size() > turns * 2) {
            order.remove(order.size() - 1);
        }
        while (order.size() < turns) {
            order.add(Kind.STIR);
        }
        List<Task> tasks = new ArrayList<>();
        int n = order.size();
        int thrown = first;
        int stirs = 0;
        for (int i = 0; i < n; i++) {
            int turn = i * turns / n;
            int inTurn = 0;
            int before = 0;
            for (int k = 0; k < n; k++) {
                if (k * turns / n == turn) {
                    inTurn++;
                    before += k < i ? 1 : 0;
                }
            }
            float at = inTurn == 1 ? 0.28f + 0.04f * (hash >>> 3 + i & 3) : before == 0 ? 0.12f : 0.52f;
            tasks.add(order.get(i) == Kind.THROW ? new Task(Kind.THROW, turn, at, thrown++)
                : new Task(Kind.STIR, turn, at, strokes(hash, level, stirs++)));
        }
        return new BrewPlan(turns, sand / turns, vigorous, first, List.copyOf(tasks), bottles, Temper.CALM);
    }

    /** The same steps with an ether in the pot. */
    public BrewPlan with(Temper ether) {
        return new BrewPlan(turns, turnTicks, vigorous, firstThrows, tasks, bottles, ether);
    }

    /** Two strokes for a beginner's recipe, three later, four for a master's; from level 30 one of them goes back. */
    private static int strokes(int hash, int level, int stir) {
        int n = level < 25 ? 2 : level < 60 ? 3 : 4;
        boolean clockwise = (hash >>> 7 + stir & 1) != 0;
        int back = level < 30 ? n : 1 + (hash >>> 11 + stir * 2 & 3) % (n - 1);
        int bits = 0;
        for (int i = 0; i < n; i++) {
            bits |= (clockwise ^ i >= back) ? 1 << i : 0;
        }
        return n << 8 | bits;
    }

    /** The whole of the sand, in ticks. */
    public int sand() {
        return turns * turnTicks;
    }
}

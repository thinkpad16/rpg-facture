package com.example.mod_template.alchemy.formula;

/**
 * How strong elixirs are on this server and how long they work ({@link com.example.mod_template.royal.MastersConfig}).
 * The client is told of both, so that bottles, the book and the cards say what is true here.
 */
public final class ElixirRules {

    public static final int STRENGTH = 100;
    public static final int MINUTES = Formula.TICKS / 1200;

    private static volatile int strength = STRENGTH;
    private static volatile int minutes = MINUTES;
    private static volatile int turn;

    private ElixirRules() {
    }

    public static void set(int percent, int length) {
        if (percent == strength && length == minutes) {
            return;
        }
        strength = percent;
        minutes = length;
        turn++;
        Formula.forget();
    }

    /** What every number of an elixir is multiplied by: 1 as it was made. */
    public static double strength() {
        return strength / 100.0;
    }

    /** How long an elixir of plain quality works. */
    public static int ticks() {
        return minutes * 1200;
    }

    /** Another one after every change. */
    public static int turn() {
        return turn;
    }
}

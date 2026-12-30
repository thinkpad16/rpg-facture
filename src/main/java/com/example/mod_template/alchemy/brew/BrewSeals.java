package com.example.mod_template.alchemy.brew;

/**
 * What a flawless hand leaves behind. A recipe brewed without a fault gets a wax seal in the brewer's book, later a silver
 * and a golden one; and the more recipes a master has sealed, the richer the table they brew at is adorned. No brew
 * becomes stronger by it, but the work gets kinder: a sealed recipe calls up golden bubbles more often, and an adorned
 * table has a bigger jug (see {@link BrewBase#room}).
 */
public final class BrewSeals {

    /** So many flawless brews of one recipe give its wax, silver and golden seal. */
    private static final int[] SEALS = {1, 5, 15};
    /** So many sealed recipes adorn the table: dried herbs, a cloth, brass fittings, gold on the pot. */
    private static final int[] ADORNED = {3, 15, 40, 80};

    public static final int GOLDEN = SEALS.length;
    public static final int RICHEST = ADORNED.length;

    private BrewSeals() {
    }

    /** The seal for so many flawless brews of a recipe: 0 none, 1 wax, 2 silver, 3 gold. */
    public static int of(int flawless) {
        return reached(SEALS, flawless);
    }

    /** How often, in percent, a golden bubble rises in a brew with this seal. */
    public static int goldenPercent(int seal) {
        return 20 + 10 * Math.max(0, Math.min(GOLDEN, seal));
    }

    /** How many more flawless brews the next seal takes; 0 when it is golden already. */
    public static int toNext(int flawless) {
        int seal = of(flawless);
        return seal == GOLDEN ? 0 : SEALS[seal] - flawless;
    }

    /** How richly a table is adorned for so many sealed recipes, 0..{@link #RICHEST}. */
    public static int adorned(int sealed) {
        return reached(ADORNED, sealed);
    }

    /** So many sealed recipes the next adornment takes in all; 0 when there is none left. */
    public static int nextAdorned(int sealed) {
        int now = adorned(sealed);
        return now == RICHEST ? 0 : ADORNED[now];
    }

    private static int reached(int[] steps, int n) {
        int i = 0;
        while (i < steps.length && n >= steps[i]) {
            i++;
        }
        return i;
    }
}

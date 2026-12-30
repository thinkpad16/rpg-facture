package com.example.mod_template.alchemy.brew;

import com.example.mod_template.alchemy.ether.Ether;
import java.util.Locale;
import org.jetbrains.annotations.Nullable;

/**
 * How an ether behaves in the pot: everything brewed on it, an elixir or an oil, asks the hands for something of its own.
 * None is harder all round; what one takes away it gives back elsewhere. A brew without ether is {@link #CALM}.
 */
public enum Temper {
    CALM(1f, 1f, 1f, HandBrew.BEAT),
    /** Keeps its heat by itself, and boils over sooner. */
    FIRE(0.35f, 1f, 1.7f, HandBrew.BEAT),
    /** Cools quickly, and hardly ever foams. */
    FROST(1.7f, 1f, 0.6f, HandBrew.BEAT),
    /** Hides which way the ladle is to go until the last moment: the book tells it beforehand. */
    ARCANE(1f, 1f, 0.8f, HandBrew.BEAT),
    /** Heals the first mistake. */
    LIFE(1f, 1f, 1f, HandBrew.BEAT),
    /** Light: the strokes follow one another quickly. */
    AIR(1f, 1f, 0.7f, 12),
    /** Thick: slow strokes, and a wide mark. */
    EARTH(0.9f, 1.2f, 0.8f, 20),
    /** Comes in waves, a long one and a short one. */
    WATER(1f, 1.1f, 0.6f, 20, 13),
    /** Strikes out of time. */
    STORM(1f, 1f, 1f, 11, 21, 14),
    /** The souls feed on the fire each time the glass is turned. */
    SOUL(1f, 1.1f, 0.8f, HandBrew.BEAT);

    /** The way of a stroke of {@link #ARCANE} shows so long before it is due. */
    public static final int VEIL = 11;
    /** What the souls take from the fire. */
    static final float FED = 0.16f;

    private final float cooling;
    private final float wide;
    private final float foam;
    private final int[] gaps;

    Temper(float cooling, float wide, float foam, int... gaps) {
        this.cooling = cooling;
        this.wide = wide;
        this.foam = foam;
        this.gaps = gaps;
    }

    /** Ethers and tempers go by the same names. */
    public static Temper of(Ether ether) {
        return valueOf(ether.name());
    }

    /** The ether that has this temper; null for {@link #CALM}. */
    @Nullable
    public Ether ether() {
        return this == CALM ? null : Ether.valueOf(name());
    }

    /** How many times faster than usual the fire dies down. */
    public float cooling() {
        return cooling;
    }

    /** How many times wider than usual the mark of a stroke is. */
    public float wide() {
        return wide;
    }

    /** How many times faster than usual a fire too strong raises the foam. */
    public float foam() {
        return foam;
    }

    /** Ticks between a stroke of a stir and the one before it; for the first, the time its light goes round the rim. */
    public int gap(int stroke) {
        return stroke <= 0 ? Math.min(HandBrew.FIRST_BEAT, gaps[0]) : gaps[(stroke - 1) % gaps.length];
    }

    /** How long after the first stroke this one is due. */
    int after(int stroke) {
        int sum = 0;
        for (int i = 1; i <= stroke; i++) {
            sum += gap(i);
        }
        return sum;
    }

    /** One short sentence: what it does, and what to do about it. */
    public String key() {
        return "message.mod_template.temper." + name().toLowerCase(Locale.ROOT);
    }
}

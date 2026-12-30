package com.example.mod_template.alchemy.brew;

import com.example.mod_template.craft.CraftGame;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * A piece of work done with ordinary clicks at one of the alchemist's small blocks: the mortar, the alembic, the circle.
 * As with {@link HandBrew}, the server's copy decides, and a client keeps one of its own that ticks by the same rules
 * between two updates and is what the block shows. It always comes to an end by itself, with whatever grade it has.
 */
public abstract class HandWork {

    /** Not begun for this long, it is given up and nothing is spent. */
    private static final int NOT_BEGUN = 20 * 60;

    /** {@link CraftGame#GRIND}, {@link CraftGame#DISTILL} or {@link CraftGame#RUNES}. */
    public final int kind;
    /** A number of the kind's own, known when the work begins (the mortar: how the plant is made ready). */
    public final int what;
    public final long seed;
    public final int size;
    /** The alchemist's ease (-0.25..0.72): wider marks. */
    public final float ease;

    protected int t;
    private int lastAct;
    /** When the hands last did something the block shows, and how many times they have. */
    protected int actAt = -100;
    protected int acts;
    protected boolean begun;
    protected boolean over;
    @Nullable
    private HandWord word;
    private int wordAt = -100;
    private int seen;
    private final List<Cue> cues = new ArrayList<>();

    /** A sound of the work, by its name in {@link com.example.mod_template.registry.ModSounds}. */
    public record Cue(String sound, float pitch) {
    }

    protected HandWork(int kind, int what, long seed, int size, float ease) {
        this.kind = kind;
        this.what = what;
        this.seed = seed;
        this.size = size;
        this.ease = Mth.clamp(ease, -0.25f, 0.72f);
    }

    public static HandWork of(int kind, int what, long seed, int size, float ease) {
        return switch (kind) {
            case CraftGame.DISTILL -> new HandDistill(what, seed, size, ease);
            case CraftGame.RUNES -> new HandRunes(what, seed, size, ease);
            default -> new HandGrind(what, seed, size, ease);
        };
    }

    // ------------------------------------------------------------------------------------------------- the rules

    /** One tick. Returns whether something happened by itself that everyone should hear of. */
    public final boolean tick() {
        int before = seen;
        t++;
        if (!over) {
            step();
        }
        return before != seen;
    }

    protected abstract void step();

    /**
     * A click on the block, on a part of it ({@link StationParts}); {@code lag}: how many ticks ago the player saw it.
     * Returns whether there was a use for it.
     */
    public final boolean press(int part, int lag) {
        if (over || !hit(part, lag)) {
            return false;
        }
        begun = true;
        lastAct = t;
        seen++;
        return true;
    }

    protected abstract boolean hit(int part, int lag);

    /** The button is up again. */
    public final boolean release(int lag) {
        if (over || !letGo(lag)) {
            return false;
        }
        lastAct = t;
        seen++;
        return true;
    }

    protected boolean letGo(int lag) {
        return false;
    }

    /** Whether the button is to be held, and is. */
    public boolean holding() {
        return false;
    }

    /** The grade of the hands, 0..3, for everything done until now; what is left undone counts as missed. */
    public abstract int grade();

    protected final void say(HandWord w) {
        word = w;
        wordAt = t;
        seen++;
    }

    protected final void cue(String sound, float pitch) {
        cues.add(new Cue(sound, pitch));
    }

    /** The hands did something to look at. */
    protected final void acted() {
        actAt = t;
        acts++;
    }

    protected final void changed() {
        seen++;
    }

    // -------------------------------------------------------------------------------------------------- the look

    /** The sounds since the last time this was asked. */
    public final List<Cue> takeCues() {
        if (cues.isEmpty()) {
            return List.of();
        }
        List<Cue> out = List.copyOf(cues);
        cues.clear();
        return out;
    }

    public final int time() {
        return t;
    }

    public final int actAt() {
        return actAt;
    }

    public final int acts() {
        return acts;
    }

    @Nullable
    public final HandWord word() {
        return word;
    }

    public final int wordAt() {
        return wordAt;
    }

    public final boolean begun() {
        return begun;
    }

    public final boolean over() {
        return over;
    }

    /** Put before the alchemist and never touched. */
    public final boolean forgotten() {
        return !begun && t - lastAct > NOT_BEGUN;
    }

    /** How near a moment has to be to its mark to be good, in ticks. */
    public final float window() {
        return 3f + 4.5f * ease;
    }

    /** How much of the sand of the glass beside the work has run, 0..1; when it is all down, what is not done is missed. */
    public abstract float sand(float partial);

    /** When the glass was last turned; below 0 while it still waits for the first touch. */
    public abstract int turnedAt();

    /** The moments of the sand at which something is to be done. */
    public float[] marks() {
        return new float[0];
    }

    /** The name of the picture of what is to be done now; null while there is nothing to do. */
    @Nullable
    public abstract String step(boolean mine);

    // -------------------------------------------------------------------------------------------- saved and sent

    /** The numbers of a work, written and read in one and the same order. */
    protected static final class Numbers {
        private int[] all;
        private int i;
        private final boolean write;

        Numbers(@Nullable int[] from) {
            write = from == null;
            all = write ? new int[48] : from;
        }

        int n(int v) {
            if (write) {
                if (i == all.length) {
                    all = Arrays.copyOf(all, i * 2);
                }
                all[i++] = v;
                return v;
            }
            return i < all.length ? all[i++] : v;
        }

        float f(float v) {
            return Float.intBitsToFloat(n(Float.floatToIntBits(v)));
        }

        boolean b(boolean v) {
            return n(v ? 1 : 0) != 0;
        }
    }

    protected void numbers(Numbers n) {
        t = n.n(t);
        lastAct = n.n(lastAct);
        actAt = n.n(actAt);
        acts = n.n(acts);
        begun = n.b(begun);
        over = n.b(over);
        int w = n.n(word == null ? -1 : word.ordinal());
        word = w < 0 || w >= HandWord.values().length ? null : HandWord.values()[w];
        wordAt = n.n(wordAt);
    }

    public final CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("of", new int[] {kind, what, size, Float.floatToIntBits(ease)});
        tag.putLong("seed", seed);
        Numbers n = new Numbers(null);
        numbers(n);
        tag.putIntArray("n", Arrays.copyOf(n.all, n.i));
        return tag;
    }

    @Nullable
    public static HandWork load(CompoundTag tag) {
        int[] of = tag.getIntArray("of");
        if (of.length != 4) {
            return null;
        }
        HandWork work = of(of[0], of[1], tag.getLong("seed"), of[2], Float.intBitsToFloat(of[3]));
        work.numbers(new Numbers(tag.getIntArray("n")));
        return work;
    }
}

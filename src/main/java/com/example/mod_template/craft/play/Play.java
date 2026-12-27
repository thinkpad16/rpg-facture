package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/**
 * The rules of a craft game, tick by tick, without a screen: the player's client runs it as it plays and writes down
 * what the player pressed ({@link #log}); the server runs the same game over from that list ({@link #replay}) and gives
 * the grade itself. The same seed, size and ease always play the same way.
 */
public abstract class Play {

    /** What the player does: the button down, let go, the pointer moved (a, b in eighths of a pixel), a rune picked (a), the rag dipped. */
    public static final int PRESS = 0;
    public static final int RELEASE = 1;
    public static final int AIM = 2;
    public static final int PICK = 3;
    public static final int DIP = 4;

    /** The most numbers a list may hold (four to a move), and the longest game, in ticks. */
    public static final int MAX_LOG = 4 * 2400;
    public static final int MAX_TICKS = CraftGame.ANSWER_TICKS;

    /** What the game tells the screen as it runs: a word to pop up, a sound to play. */
    public interface Ear {
        void word(boolean good, String word);

        void cue(String sound, float pitch);
    }

    private static final Ear DEAF = new Ear() {
        @Override
        public void word(boolean good, String word) {
        }

        @Override
        public void cue(String sound, float pitch) {
        }
    };

    public final int kind;
    public final long seed;
    public final int size;
    public final float ease;
    public Ear ear = DEAF;
    public int ticks;
    public boolean held;
    /** The grade 0–3 once the game is over, −1 while it runs. */
    public int grade = -1;
    private final IntArrayList log = new IntArrayList();

    protected Play(int kind, long seed, int size, float ease) {
        this.kind = kind;
        this.seed = seed;
        this.size = size;
        this.ease = Math.max(-0.25f, Math.min(0.72f, ease));
    }

    /** The game of this kind; {@code anvil}: a gem set on the forge anvil is played there, not at the jeweler's table. */
    public static Play of(int kind, boolean anvil, long seed, int size, float ease) {
        return switch (kind) {
            case CraftGame.PAN, CraftGame.POLISH, CraftGame.SMELT, CraftGame.CRYSTAL -> new BeatPlay(kind, seed, size, ease);
            case CraftGame.SHARPEN -> new SharpenPlay(seed, size, ease);
            case CraftGame.OIL -> new OilPlay(seed, size, ease);
            case CraftGame.SET -> anvil ? new ProngPlay(seed, size, ease) : new TablePlay(kind, seed, size, ease);
            default -> new TablePlay(kind, seed, size, ease);
        };
    }

    public final boolean over() {
        return grade >= 0;
    }

    public final void tick() {
        if (!over()) {
            ticks++;
            step();
        }
    }

    /** A move of the player, after the tick the game stands at. */
    public final void input(int code, int a, int b) {
        if (over()) {
            return;
        }
        if (log.size() < MAX_LOG) {
            log.add(ticks);
            log.add(code);
            log.add(a);
            log.add(b);
        }
        act(code, a, b);
    }

    public final void input(int code) {
        input(code, 0, 0);
    }

    /** Presses or lets go, if that is a change. */
    public final void hold(boolean down) {
        if (down != held) {
            input(down ? PRESS : RELEASE);
        }
    }

    /** Everything the player did so far, four numbers to a move: the tick, the move, its two values. */
    public final int[] log() {
        return log.toIntArray();
    }

    protected abstract void step();

    protected abstract void act(int code, int a, int b);

    /**
     * Plays the game over from the player's moves, up to {@code until} ticks. The grade it ended with; 0 when the moves
     * do not finish it, are out of order or are not a list of moves at all.
     */
    public static int replay(Play game, int[] log, int until) {
        if (log == null || log.length % 4 != 0 || log.length > MAX_LOG || until < 0 || until > MAX_TICKS) {
            return 0;
        }
        for (int i = 0; i < log.length; i += 4) {
            int at = log[i];
            if (at < game.ticks || at > until) {
                return 0;
            }
            while (game.ticks < at) {
                game.tick();
                if (game.over()) {
                    return game.grade;
                }
            }
            game.act(log[i + 1], log[i + 2], log[i + 3]);
            if (game.over()) {
                return game.grade;
            }
        }
        while (game.ticks < until && !game.over()) {
            game.tick();
        }
        return Math.max(0, game.grade);
    }

    /**
     * Whether a game of so many ticks fits in the time that has passed since it was sent. The clock on the wall is
     * asked, not the server's ticks, so a server that lags does not doubt an honest player.
     */
    public static boolean fits(int ticks, long sentNanos) {
        return ticks * 50L <= (System.nanoTime() - sentNanos) / 1_000_000L + 2500L;
    }
}

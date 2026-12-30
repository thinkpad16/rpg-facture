package com.example.mod_template.craft;

import net.minecraft.util.Mth;

/**
 * How a master stands at a kind of work, seen by everyone around. Only angles (radians, as the player's model takes
 * them: x below zero lifts an arm forward; y turns it, below zero the right one inwards, above zero the left one), so
 * the look needs no animation files and can be checked without the game.
 */
public enum WorkPose {
    NONE,
    /** The left hand holds the blank with the tongs; the right one swings the hammer by itself. */
    HAMMER,
    STIR,
    GRIND,
    /** A hand on the alembic's tap, eyes on the flask. */
    WATCH,
    /** Both palms over the circle. */
    RUNES,
    CUT,
    FINE,
    SHARPEN,
    OIL,
    PAN,
    POUR,
    /** A hand on the bellows under the alchemy table: down slowly, up at once. */
    BELLOWS,
    /** Wrings moss: the fists turn against each other. */
    WRING,
    /** Bends a stem till it cracks. */
    SNAP,
    /** Plucks petals: one hand holds, the other pulls away. */
    PLUCK,
    /** Holds a spoon over a flame. */
    MELT,
    /** Throws a pinch into the pot. */
    SPRINKLE,
    /** Turns the hourglass over. */
    TURN_GLASS;

    private static final WorkPose[] VALUES = values();

    public static WorkPose byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
    }

    /** The pose of a craft game's kind. */
    public static WorkPose of(int kind) {
        return switch (kind) {
            case CraftGame.STIR -> STIR;
            case CraftGame.GRIND -> GRIND;
            case CraftGame.DISTILL -> WATCH;
            case CraftGame.RUNES -> RUNES;
            case CraftGame.CUT, CraftGame.CRYSTAL -> CUT;
            case CraftGame.SET, CraftGame.ENGRAVE -> FINE;
            case CraftGame.SHARPEN, CraftGame.POLISH -> SHARPEN;
            case CraftGame.OIL -> OIL;
            case CraftGame.PAN -> PAN;
            case CraftGame.SMELT -> POUR;
            default -> NONE;
        };
    }

    /** An arm's turn at a moment (in ticks), {x, y, z}; null when the pose leaves this arm to the game. */
    public float[] arm(boolean right, float t) {
        float in = right ? -1f : 1f; // towards the other hand
        return switch (this) {
            case NONE -> null;
            case HAMMER -> right ? null : at(-0.95f, 0.35f, 0f);
            case STIR -> right ? at(-1.0f + 0.14f * Mth.sin(t * 0.32f), -0.22f + 0.24f * Mth.cos(t * 0.32f), 0f)
                : at(-0.70f, 0.40f, 0f);
            // the pestle goes up slowly and comes down at once
            case GRIND -> right ? at(-0.82f - 0.38f * lift(t, 14f), -0.30f, 0f) : at(-0.80f, 0.45f, 0f);
            case WATCH -> right ? at(-1.20f, -0.20f + 0.05f * Mth.sin(t * 0.12f), 0.10f * Mth.sin(t * 0.12f)) : at(-0.45f, 0.35f, 0f);
            case RUNES -> at(-1.25f + 0.10f * Mth.sin(t * 0.10f + (right ? 0f : 1.2f)), in * 0.10f, 0f);
            case CUT -> right ? at(-1.0f - 0.26f * lift(t, 18f), -0.42f, 0f) : at(-1.02f, 0.48f, 0f);
            case FINE -> at(-1.12f + (right ? 0.03f * Mth.sin(t * 0.45f) : 0f), in * (0.46f + (right ? 0.04f * Mth.sin(t * 0.21f) : 0f)), 0f);
            case SHARPEN -> at(-0.98f + 0.15f * Mth.sin(t * 0.38f), in * 0.24f, 0f);
            case OIL -> right ? at(-1.0f, -0.22f + 0.34f * Mth.sin(t * 0.28f), 0f) : at(-0.88f, 0.42f, 0f);
            case PAN -> at(-0.62f + 0.12f * Mth.sin(t * 0.40f), in * 0.22f + 0.12f * Mth.cos(t * 0.40f), 0f);
            case BELLOWS -> right ? at(-0.42f - 0.30f * (1f - lift(t, 12f)), -0.18f, 0f) : at(-0.55f, 0.35f, 0f);
            case WRING -> at(-1.05f, in * 0.42f, (right ? 0.38f : -0.38f) * Mth.sin(t * 0.22f));
            case SNAP -> at(-1.15f + 0.30f * lift(t, 20f), in * (0.55f - 0.25f * lift(t, 20f)), 0f);
            case PLUCK -> right ? at(-1.05f - 0.30f * lift(t, 22f), -0.40f + 0.35f * lift(t, 22f), 0f) : at(-0.95f, 0.45f, 0f);
            case MELT -> right ? at(-1.10f + 0.02f * Mth.sin(t * 0.7f), -0.25f, 0f) : at(-0.45f, 0.25f, 0f);
            case SPRINKLE -> right ? at(-1.35f, -0.20f + 0.05f * Mth.sin(t * 0.8f), 0.12f * Mth.sin(t * 0.8f)) : at(-0.40f, 0.25f, 0f);
            case TURN_GLASS -> right ? at(-1.15f, -0.10f, 0.38f * Mth.sin(Math.min(t % 24f, 16f) / 16f * Mth.PI)) : at(-0.40f, 0.25f, 0f);
            case POUR -> at(-1.18f + 0.05f * Mth.sin(t * 0.09f), in * 0.38f, right ? 0.14f + 0.12f * Mth.sin(t * 0.09f) : 0f);
        };
    }

    /** How far the head bends over the work. */
    public float headDown() {
        return switch (this) {
            case NONE -> 0f;
            case CUT, FINE, PLUCK -> 0.62f;
            case WATCH, RUNES -> 0.25f;
            default -> 0.45f;
        };
    }

    /** 0 → 1 over most of the beat, then a quick fall back to 0. */
    private static float lift(float t, float beat) {
        float f = Mth.positiveModulo(t, beat) / beat;
        return f < 0.72f ? Mth.sin(f / 0.72f * Mth.HALF_PI) : 1f - (f - 0.72f) / 0.28f;
    }

    private static float[] at(float x, float y, float z) {
        return new float[] {x, y, z};
    }
}

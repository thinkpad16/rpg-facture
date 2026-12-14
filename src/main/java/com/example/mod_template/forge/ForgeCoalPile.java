package com.example.mod_template.forge;

/**
 * The fuel heap in the forge hearth's lower opening: the same stepped coal mound the hearth always had, but it is only
 * there as far as there is fuel. Empty at first; every piece of coal laid in raises it a layer (up to half a stack, the
 * full mound), and it sinks back as it burns. Boxes are in the hearth's global pixel space (opening floor at GY 2.5).
 */
public final class ForgeCoalPile {

    public static final int MAX_LUMPS = 32;
    public static final int TICKS_PER_LUMP = 2400;

    private static final float FLOOR = 2.5f;
    private static final float FULL_TOP = 9.8f;

    /** The stepped mound, bottom to top: {x0, y0, z0, x1, y1, z1}. */
    public static final float[][] MOUND = new float[][] {
        {7.0f, 2.5f, 5.0f, 25.0f, 5.5f, 20.0f},
        {10.0f, 5.5f, 5.0f, 22.0f, 8.0f, 17.0f},
        {13.0f, 8.0f, 5.0f, 19.0f, 9.8f, 14.0f}
    };

    private ForgeCoalPile() {
    }

    /** How many pieces of coal this much fuel is (the top one partly burnt). */
    public static int lumps(int fuelTicks) {
        return Math.min(MAX_LUMPS, (Math.max(0, fuelTicks) + TICKS_PER_LUMP - 1) / TICKS_PER_LUMP);
    }

    /** The height the heap reaches with this much fuel; at the floor it is empty. */
    public static float top(int fuelTicks) {
        float fill = Math.min(1.0f, Math.max(0, fuelTicks) / (float) (MAX_LUMPS * TICKS_PER_LUMP));
        return FLOOR + (FULL_TOP - FLOOR) * fill;
    }

    /** A spot on the heap's surface for embers: {gx, gy, gz}, or null when it is empty. */
    public static float[] surface(int fuelTicks, float u, float v) {
        float top = top(fuelTicks);
        if (top <= FLOOR + 0.01f) {
            return null;
        }
        float[] box = MOUND[0];
        for (float[] b : MOUND) {
            if (top > b[1]) {
                box = b;
            }
        }
        return new float[] {box[0] + (box[3] - box[0]) * u, Math.min(top, box[4]), box[2] + (box[5] - box[2]) * v};
    }
}

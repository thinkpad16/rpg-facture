package com.example.mod_template.forge;

/** Dimensions in model pixels. The chamber terminates just inside the tilted oak paddle. */
public final class BellowsMotion {
    private BellowsMotion() {}

    public static float angle(float compression) { return 15f - 13f * compression; }
    public static float pivot(float compression) { return 20.9f - 2.45f * compression; }
    public static float slope(float degrees) { return (float) Math.tan(Math.toRadians(degrees)); }

    public static float edgeHeight(float x, float fraction, float pivot, float slope) {
        float underside = pivot + (x - 35f) * slope;
        return 17.18f + (underside + 0.04f - 17.18f) * fraction;
    }

    /** The new downstroke starts at the last displayed compression, even on a rapid second click. */
    public static float compression(int ticks, int duration, float start) {
        if (ticks <= 0) return 0f;
        float progress = 1f - Math.clamp(ticks / (float) duration, 0f, 1f);
        if (progress < 0.375f) {
            return start + (1f - start) * (float) Math.sin(progress / 0.375f * Math.PI / 2);
        }
        return (float) Math.cos((progress - 0.375f) / 0.625f * Math.PI / 2);
    }
}

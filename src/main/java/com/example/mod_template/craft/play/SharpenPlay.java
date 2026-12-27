package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import java.util.Arrays;
import net.minecraft.util.Mth;

/** The smith's grindstone: the blade is pressed so that the pressure keeps in a drifting band, one stretch of the edge after another. */
public final class SharpenPlay extends Play {

    /** How much good grinding a stretch of the edge takes. */
    public static final int ZONE_GOAL = 40;

    public final int totalZones;
    public final int[] zoneGrades;
    public final float halfBand;
    public float pressure = 0.20f;
    public float pressurePrev = 0.20f;
    public float bandCenter;
    public float zoneProgress;
    public float zoneProgressPrev;
    public int zoneIndex;
    public float overheat;
    public float overheatPrev;
    public boolean inCore;
    public boolean inBand;
    public boolean overPress;
    /** True on the tick the edge burned, and the grade of the stretch finished on this tick (0: none). */
    public boolean burned;
    public int zoneDone;
    private int zoneSweet;
    private int zoneCore;
    private int zoneOver;
    private int gradeSum;

    SharpenPlay(long seed, int size, float asked) {
        super(CraftGame.SHARPEN, seed, size, asked);
        this.totalZones = Mth.clamp(size, 3, 5);
        this.zoneGrades = new int[totalZones];
        Arrays.fill(zoneGrades, -1);
        this.halfBand = Mth.clamp(0.145f + ease * 0.095f, 0.115f, 0.23f);
        this.bandCenter = bandTarget(0);
    }

    private float bandTarget(int zone) {
        long h = seed ^ (zone * 0x9E3779B97F4A7C15L);
        float base = 0.40f + ((Math.abs((int) h) % 100) / 100f) * 0.22f;
        float freq = Mth.clamp(0.052f - ease * 0.018f, 0.038f, 0.064f);
        float drift = (Mth.sin(ticks * freq + zone * 1.7f) + 0.40f * Mth.sin(ticks * freq * 1.93f + zone * 3.1f)) * 0.070f;
        return Mth.clamp(base + drift, 0.26f, 0.78f);
    }

    @Override
    protected void act(int code, int a, int b) {
        if (code == PRESS || code == RELEASE) {
            held = code == PRESS;
        }
    }

    @Override
    protected void step() {
        pressurePrev = pressure;
        zoneProgressPrev = zoneProgress;
        overheatPrev = overheat;
        burned = false;
        zoneDone = 0;
        pressure = Mth.clamp(pressure + (held ? 0.040f : -0.030f), 0.02f, 1.0f);
        bandCenter = Mth.lerp(0.22f, bandCenter, bandTarget(zoneIndex));
        float diff = Math.abs(pressure - bandCenter);
        inCore = diff <= halfBand * 0.48f;
        inBand = diff <= halfBand;
        overPress = !inBand && ticks > 6 && pressure > bandCenter + halfBand + 0.09f;
        if (inBand) {
            overheat = Math.max(0f, overheat - 0.010f);
            zoneSweet++;
            zoneCore += inCore ? 1 : 0;
            zoneProgress += inCore ? 1.18f : 0.88f;
        } else if (overPress) {
            overheat = Math.min(1.0f, overheat + 0.015f);
            zoneOver++;
            if (overheat >= 0.99f) {
                overheat = 0.62f;
                zoneOver += 18;
                zoneProgress = Math.max(0f, zoneProgress - 10.0f);
                burned = true;
            }
        } else {
            overheat = Math.max(0f, overheat - 0.020f);
        }
        if (zoneProgress < ZONE_GOAL) {
            return;
        }
        float coreShare = zoneCore / (float) Math.max(1, zoneSweet);
        zoneDone = coreShare >= 0.38f && zoneOver <= 8 ? 3 : zoneOver <= 30 ? 2 : 1;
        zoneGrades[zoneIndex] = zoneDone;
        gradeSum += zoneDone;
        zoneIndex++;
        zoneProgress = 0f;
        zoneProgressPrev = 0f;
        zoneSweet = 0;
        zoneCore = 0;
        zoneOver = 0;
        if (zoneIndex >= totalZones) {
            grade = Mth.clamp(Math.round(gradeSum / (float) totalZones), 1, 3);
        }
    }
}

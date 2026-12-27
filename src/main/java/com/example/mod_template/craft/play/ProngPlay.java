package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import java.util.Arrays;
import net.minecraft.util.Mth;

/** A cut gem set on the forge anvil: each prong is tapped as the light crosses its mark. */
public final class ProngPlay extends Play {

    private static final int LEAD_IN = 10;
    private static final int GAP = 10;

    public final int totalZones;
    public final int[] zoneGrades;
    public final int prongTicks;
    public final float zone;
    public final float core;
    public int prongStartTick = LEAD_IN;
    public int zoneIndex;
    public int lockedProngs;
    /** What the last tap did: 0–3 the prong's grade, −1 too soon; {@link #taps} grows with each. */
    public int lastTap;
    public int taps;
    private int gradeSum;
    private int lastPress = -1;

    ProngPlay(long seed, int size, float asked) {
        super(CraftGame.SET, seed, size, asked);
        this.totalZones = Mth.clamp(size, 2, 4);
        this.zoneGrades = new int[totalZones];
        Arrays.fill(zoneGrades, -1);
        this.prongTicks = Math.max(20, Math.round(30f * (1f + ease * 0.35f)));
        this.zone = Mth.clamp(0.30f + ease * 0.09f, 0.24f, 0.38f);
        this.core = Mth.clamp(0.115f + ease * 0.045f, 0.085f, 0.16f);
    }

    /** How far the light has run over this prong (0.5: on its mark), or −1 before it starts. */
    public float share(float partial) {
        float t = ticks + partial - prongStartTick;
        return t < 0 ? -1f : t / prongTicks;
    }

    @Override
    protected void step() {
        if (share(0) > 1.24f) {
            record(0);
        }
    }

    @Override
    protected void act(int code, int a, int b) {
        if (code != PRESS || lastPress == ticks) {
            return;
        }
        lastPress = ticks;
        float sh = share(0);
        if (sh < 0f) {
            lastTap = -1;
            taps++;
            return;
        }
        float off = Math.abs(sh - 0.5f);
        record(off <= core / 2f ? 3 : off <= zone / 2f ? 2 : 1);
    }

    private void record(int g) {
        zoneGrades[zoneIndex] = g;
        gradeSum += g;
        lockedProngs += g >= 2 ? 1 : 0;
        zoneIndex++;
        lastTap = g;
        taps++;
        if (zoneIndex >= totalZones) {
            grade = gradeSum <= 0 ? 0 : Mth.clamp(Math.round(gradeSum / (float) totalZones), 1, 3);
        } else {
            prongStartTick = ticks + GAP;
        }
    }
}

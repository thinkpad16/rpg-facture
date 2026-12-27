package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import java.util.Arrays;
import net.minecraft.util.Mth;

/** The smith's oiling: the rag runs along the blade; it is pressed over dry steel, lifted over glossy, dipped when dry. */
public final class OilPlay extends Play {

    /** What the rag does on this tick. */
    public static final int LIFTED = 0;
    public static final int CLEAN = 1;
    public static final int SMUDGE = 2;
    public static final int DRY = 3;

    public final int totalZones;
    public final int[] zoneGrades;
    public final float[] zoneFill;
    private final float cursorSpeed;
    public float cursor;
    public float cursorPrev;
    private int cursorDir = 1;
    public int doneZones;
    public float ragOil = 1.0f;
    public boolean rubbing;
    public int rub;
    public boolean zoneDone;
    /** How many times the rag was dipped (the screen looks whether it grew). */
    public int dips;
    private int lastDip = -1;
    private int cleanRubs;
    private int smudges;

    OilPlay(long seed, int size, float asked) {
        super(CraftGame.OIL, seed, size, asked);
        this.totalZones = Mth.clamp(size, 3, 6);
        this.zoneGrades = new int[totalZones];
        Arrays.fill(zoneGrades, -1);
        this.zoneFill = new float[totalZones];
        this.cursorSpeed = Mth.clamp(0.022f - ease * 0.0055f, 0.016f, 0.026f);
    }

    @Override
    protected void act(int code, int a, int b) {
        if (code == PRESS || code == RELEASE) {
            held = code == PRESS;
        } else if (code == DIP && ticks >= 3 && ticks != lastDip && ragOil < 0.96f) {
            lastDip = ticks;
            ragOil = 1.0f;
            dips++;
        }
    }

    @Override
    protected void step() {
        cursorPrev = cursor;
        zoneDone = false;
        rub = LIFTED;
        cursor += cursorDir * cursorSpeed;
        if (cursor >= 1.0f) {
            cursor = 1.0f;
            cursorDir = -1;
        } else if (cursor <= 0.0f) {
            cursor = 0.0f;
            cursorDir = 1;
        }
        int z = Mth.clamp((int) (cursor * totalZones), 0, totalZones - 1);
        rubbing = held && ragOil > 0.02f;
        if (!rubbing) {
            rub = held ? DRY : LIFTED;
            return;
        }
        ragOil = Math.max(0f, ragOil - 0.007f);
        if (zoneFill[z] >= 1.0f) {
            smudges++;
            rub = SMUDGE;
            return;
        }
        rub = CLEAN;
        zoneFill[z] = Math.min(1.0f, zoneFill[z] + 0.095f);
        cleanRubs++;
        if (zoneFill[z] >= 1.0f) {
            doneZones++;
            zoneGrades[z] = 3;
            zoneDone = true;
            if (doneZones >= totalZones) {
                float ratio = cleanRubs / Math.max(1f, cleanRubs + smudges * 0.90f);
                grade = ratio >= 0.74f ? 3 : ratio >= 0.48f ? 2 : 1;
            }
        }
    }
}

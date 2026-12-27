package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import java.util.Arrays;
import net.minecraft.util.Mth;

/** The miner's games (panning, polishing, smelting): a needle runs over a bar and is struck as it crosses the bright band. */
public final class BeatPlay extends Play {

    private static final int LEAD_IN = 8;
    private static final int BEAT_GAP = 8;

    public final int totalBeats;
    public final int[] beatGrades;
    public final float zoneWidth;
    public final float coreWidth;
    private final float sweetCenter;
    private final int beatTicks;
    public int beatIndex;
    private int beatStartTick = LEAD_IN;
    private int lastPress = -10;

    BeatPlay(int kind, long seed, int size, float asked) {
        super(kind, seed, size, asked);
        this.totalBeats = switch (kind) {
            case CraftGame.PAN -> Mth.clamp(size, 8, 12);
            case CraftGame.POLISH, CraftGame.CRYSTAL -> Mth.clamp(size, 4, 6);
            default -> Mth.clamp(size, 3, 5);
        };
        this.beatGrades = new int[totalBeats];
        Arrays.fill(beatGrades, -1);
        switch (kind) {
            case CraftGame.PAN -> {
                // a long, calm river rhythm: 12 waves of ~50 ticks
                this.sweetCenter = 0.72f;
                this.zoneWidth = Mth.clamp(0.24f + ease * 0.12f, 0.20f, 0.36f);
                this.coreWidth = Mth.clamp(0.09f + ease * 0.05f, 0.07f, 0.15f);
                this.beatTicks = Math.round(Mth.clamp(48f + ease * 10f, 42f, 58f));
            }
            case CraftGame.POLISH -> {
                this.sweetCenter = 0.50f;
                this.zoneWidth = Mth.clamp(0.26f + ease * 0.14f, 0.20f, 0.40f);
                this.coreWidth = Mth.clamp(0.10f + ease * 0.06f, 0.07f, 0.17f);
                this.beatTicks = Math.round(Mth.clamp(28f + ease * 10f, 22f, 38f));
            }
            case CraftGame.CRYSTAL -> {
                this.sweetCenter = 0.50f;
                this.zoneWidth = Mth.clamp(0.25f + ease * 0.13f, 0.20f, 0.38f);
                this.coreWidth = Mth.clamp(0.10f + ease * 0.05f, 0.07f, 0.16f);
                this.beatTicks = Math.round(Mth.clamp(27f + ease * 9f, 22f, 36f));
            }
            default -> {
                this.sweetCenter = 0.52f;
                this.zoneWidth = Mth.clamp(0.28f + ease * 0.14f, 0.22f, 0.42f);
                this.coreWidth = Mth.clamp(0.12f + ease * 0.06f, 0.09f, 0.19f);
                this.beatTicks = Math.round(Mth.clamp(32f + ease * 10f, 25f, 42f));
            }
        }
    }

    /** Every other beat runs a touch quicker. */
    private int beatDuration() {
        return Math.max(20, beatTicks + ((beatIndex & 1) == 1 ? -2 : 0));
    }

    /** Where the needle is (0–1), or −1 before the beat begins. The pan's wave always runs one way, the others turn about. */
    public float cursor(float partial) {
        float age = ticks + partial - beatStartTick;
        if (age < 0f) {
            return -1f;
        }
        float frac = Mth.clamp(age / beatDuration(), 0f, 1f);
        return kind != CraftGame.PAN && (beatIndex & 1) == 1 ? 1f - frac : frac;
    }

    /** The middle of the bright band on this beat. */
    public float centre() {
        if (kind == CraftGame.PAN) {
            return sweetCenter + ((beatIndex % 3) - 1) * 0.05f;
        }
        if (kind == CraftGame.SMELT) {
            return beatIndex == 0 ? 0.50f : (beatIndex & 1) == 1 ? 0.56f : 0.44f;
        }
        return sweetCenter + ((beatIndex % 3) - 1) * 0.04f;
    }

    @Override
    protected void step() {
        if (ticks >= beatStartTick + beatDuration()) {
            record(0);
        }
    }

    @Override
    protected void act(int code, int a, int b) {
        if (code != PRESS || ticks - lastPress < 2) {
            return;
        }
        lastPress = ticks;
        float c = cursor(0f);
        if (c < 0f) {
            return;
        }
        float dist = Math.abs(c - centre());
        record(dist <= coreWidth * 0.5f ? 3 : dist <= zoneWidth * 0.5f ? 2 : dist <= zoneWidth * 0.78f ? 1 : 0);
    }

    private void record(int score) {
        beatGrades[beatIndex] = score;
        beatIndex++;
        ear.word(score > 0, score == 3 ? "perfect" : score == 2 ? "good" : score == 1 ? "rough" : "miss");
        if (beatIndex >= totalBeats) {
            grade = finalGrade();
        } else {
            beatStartTick = ticks + BEAT_GAP;
        }
    }

    private int finalGrade() {
        int sum = 0;
        int misses = 0;
        int perfects = 0;
        for (int g : beatGrades) {
            sum += g;
            misses += g == 0 ? 1 : 0;
            perfects += g == 3 ? 1 : 0;
        }
        float avg = sum / (float) totalBeats;
        if (misses == 0 && (avg >= 2.45f || perfects * 2 >= totalBeats)) {
            return 3;
        }
        // played to the end is at least rough: 0 is only for leaving half-way
        return avg >= 1.45f ? 2 : 1;
    }
}

package com.example.mod_template.craft.play;

import com.example.mod_template.craft.CraftGame;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Mth;

/**
 * The games played in a window: the alchemist's stirring, grinding, distilling and runes, the jeweler's cutting,
 * setting and engraving. What the window draws, it reads from here.
 */
public final class TablePlay extends Play {

    private final Random random;
    public int hits;
    public int misses;
    public int perfect;

    // Stir
    public float ladle;
    public float speed = 0.085f;
    public float zone;

    // Grind: pulse centres (in units of the bowl's radius) and whether each was taken (1 hit, -1 missed)
    public final float[][] pulses;
    public final int[] taken;

    // Distill
    public float heat = 0.3f;
    public float prevHeat = 0.3f;
    public int inBand;
    private final float phase;

    // Cut / Set / Engrave: one round per facet line / prong / stroke; result: 0 not yet, -1 miss, 1 good, 2 perfect
    public final float[] roundAngle;
    public final float[] roundTarget;
    public final int[] roundResult;
    public int round;
    private int roundStart;
    public float swing;
    public float bend;
    public float prevBend;
    private boolean wasHeld;

    // Engrave: strokes of the rune (points relative to the centre), the guide bead's place along the current one
    public float[][][] strokes = new float[0][][];
    private float[] strokeLen = new float[0];
    public float bead;
    public float prevBead;
    public int pauseUntil;
    /** Each stroke waits for the graver to be set on the light (button held on it), at most 8 s. */
    public boolean engraveArmed;
    private int strokeGood;
    private int strokeTicks;
    private boolean aimed;
    private float aimX;
    private float aimY;
    /** How near the guide the graver was on this tick: −1 lifted, 0 off, 1 on the line, 2 fine. */
    public int touch = -1;

    // Runes
    public final int[] order;
    public int next;
    public int wrongRune = -1;

    TablePlay(int kind, long seed, int size, float asked) {
        super(kind, seed, size, asked);
        this.random = new Random(seed);
        this.zone = random.nextFloat() * Mth.TWO_PI;
        this.ladle = zone + Mth.PI;
        this.phase = random.nextFloat() * 6f;
        int n = Math.max(1, Math.min(64, size));
        this.pulses = new float[kind == CraftGame.GRIND ? n : 0][2];
        this.taken = new int[pulses.length];
        for (float[] p : pulses) {
            float a = random.nextFloat() * Mth.TWO_PI;
            float r = 0.15f + random.nextFloat() * 0.4f;
            p[0] = Mth.cos(a) * r;
            p[1] = Mth.sin(a) * r;
        }
        int rounds = kind == CraftGame.CUT || kind == CraftGame.SET || kind == CraftGame.ENGRAVE ? n : 0;
        this.roundAngle = new float[rounds];
        this.roundTarget = new float[rounds];
        this.roundResult = new int[rounds];
        for (int i = 0; i < rounds; i++) {
            roundAngle[i] = random.nextFloat() * Mth.PI;
            roundTarget[i] = kind == CraftGame.CUT ? (random.nextFloat() - 0.5f) * 1.2f : 0.6f + random.nextFloat() * 0.25f;
        }
        if (kind == CraftGame.ENGRAVE) {
            buildStrokes(n);
        }
        int runes = kind == CraftGame.RUNES ? Math.max(3, n) : 0;
        this.order = new int[runes];
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < runes; i++) {
            left.add(i);
        }
        for (int i = 0; i < runes; i++) {
            order[i] = left.remove(random.nextInt(left.size()));
        }
    }

    // ------------------------------------------------------------------ timing per game

    /** Grind: when pulse i reaches its mark, and the window around it. */
    public int pulseAt(int i) {
        return 20 + i * Math.round(22 * (1 + ease * 0.3f));
    }

    public int pulseWindow() {
        return 3 + Math.round(ease * 4);
    }

    /** Runes: how long each rune of the shown sequence stays lit. */
    public int runeShow() {
        return Math.round(16 * (1 + ease * 0.5f));
    }

    public int showEnds() {
        return 20 + order.length * (runeShow() + 4);
    }

    /** Stir: half the bright arc, in radians. */
    public float stirZone() {
        return 0.36f + ease * 0.35f;
    }

    /** Cut: the blade's half-swing is 1; the window around the line, in the same units. */
    public float cutWindow() {
        return 0.10f + ease * 0.12f;
    }

    public float cutSpeed() {
        return 0.09f + 0.012f * round;
    }

    /** Set: the green band's half-width, and how fast a held prong bends. */
    public float setWindow() {
        return 0.06f + ease * 0.07f;
    }

    private float bendSpeed() {
        return 0.018f + 0.003f * round;
    }

    /** The drifting band at a moment between ticks, so it glides on screen instead of stepping. */
    public float band(float time) {
        return 0.5f + 0.25f * Mth.sin(time * 0.035f + phase) + 0.08f * Mth.sin(time * 0.11f + phase * 2);
    }

    public float bandHalf() {
        return 0.11f + ease * 0.08f;
    }

    /** How fast the guide runs (px a tick): faster each stroke, slower with skill. */
    private float beadSpeed() {
        return (2.3f + 0.18f * round) / (1 + ease * 0.8f);
    }

    /** How near the graver must keep to the guide (px): a perfect touch is within half of it. */
    public float engraveTol() {
        return 8.55f + ease * 9.5f;
    }

    public int limit() {
        return switch (kind) {
            case CraftGame.ENGRAVE -> 20 * 60;
            case CraftGame.CUT, CraftGame.SET -> 20 * (6 + 4 * roundResult.length);
            case CraftGame.STIR -> 20 * 20;
            case CraftGame.GRIND -> pulseAt(pulses.length - 1) + 30;
            case CraftGame.DISTILL -> Math.max(60, size);
            default -> showEnds() + 20 * 15;
        };
    }

    // ------------------------------------------------------------------ the clock

    @Override
    protected void step() {
        prevHeat = heat;
        prevBend = bend;
        switch (kind) {
            case CraftGame.STIR -> ladle += speed;
            case CraftGame.ENGRAVE -> stepEngrave();
            case CraftGame.GRIND -> {
                for (int i = 0; i < pulses.length; i++) {
                    if (taken[i] == 0 && ticks > pulseAt(i) + pulseWindow()) {
                        taken[i] = -1;
                        misses++;
                        ear.word(false, "late");
                    }
                }
                if (hits + misses >= pulses.length) {
                    finish();
                }
            }
            case CraftGame.CUT -> {
                swing += cutSpeed();
                if (ticks - roundStart > 20 * 6) {
                    ear.cue("craft.cut_spoiled", 0.6f);
                    scoreRound(99f, cutWindow(), "too_slow");
                }
            }
            case CraftGame.SET -> stepSet();
            case CraftGame.DISTILL -> {
                heat = Mth.clamp(heat + (held ? 0.022f : -0.016f), 0f, 1f);
                if (Math.abs(heat - band(ticks)) <= bandHalf()) {
                    inBand++;
                    if (ticks % 12 == 0) {
                        ear.cue("craft.drip", 1.2f);
                    }
                }
            }
            default -> {
                int turn = runeShow() + 4;
                if (ticks >= 20 && ticks < showEnds() && (ticks - 20) % turn == 0) {
                    ear.cue("craft.rune", 0.8f + 0.12f * order[(ticks - 20) / turn]);
                }
            }
        }
        if (!over() && ticks >= limit()) {
            if (kind == CraftGame.STIR) {
                misses = Math.max(misses, size - hits);
            } else if (kind == CraftGame.RUNES) {
                misses += order.length - next;
            }
            finish();
        }
    }

    private void stepSet() {
        if (held) {
            bend += bendSpeed();
            if (ticks % 3 == 0) {
                ear.cue("craft.prong_bend", 1.2f + bend);
            }
            if (bend >= 1f) {
                held = false;
            }
        }
        if (wasHeld && !held) {
            float err = Math.abs(bend - roundTarget[round]);
            String miss = bend < roundTarget[round] ? "too_little" : "too_much";
            ear.cue(err <= setWindow() ? "craft.prong_set" : "craft.prong_slip", 1.8f);
            scoreRound(err, setWindow(), miss);
            bend = 0f;
            prevBend = 0f;
        }
        wasHeld = held;
    }

    private void scoreRound(float err, float window, String missWord) {
        int r = err <= window / 3 ? 2 : err <= window ? 1 : -1;
        settle(r, missWord);
        roundStart = ticks;
        if (round >= roundResult.length) {
            finish();
        }
    }

    private void settle(int r, String missWord) {
        roundResult[round] = r;
        if (r > 0) {
            hits++;
            perfect += r == 2 ? 1 : 0;
            ear.word(true, r == 2 ? "perfect" : "good");
        } else {
            misses++;
            ear.word(false, missWord);
        }
        round++;
    }

    // ------------------------------------------------------------------ the player's moves

    @Override
    protected void act(int code, int a, int b) {
        switch (code) {
            case PRESS -> press();
            case RELEASE -> held = false;
            case AIM -> {
                aimed = true;
                aimX = a / 8f;
                aimY = b / 8f;
            }
            case PICK -> pick(a);
            default -> {
            }
        }
    }

    private void press() {
        switch (kind) {
            case CraftGame.STIR -> stir();
            case CraftGame.GRIND -> grind();
            case CraftGame.CUT -> {
                float pos = Mth.sin(swing);
                String miss = Mth.cos(swing) * (pos - roundTarget[round]) < 0 ? "early" : "late";
                ear.cue("craft.cut", 1.0f + 0.1f * round);
                scoreRound(Math.abs(pos - roundTarget[round]), cutWindow(), miss);
            }
            case CraftGame.DISTILL, CraftGame.SET, CraftGame.ENGRAVE -> held = true;
            default -> {
            }
        }
    }

    private void stir() {
        float turned = Mth.wrapDegrees((ladle - zone) * Mth.RAD_TO_DEG);
        float diff = Math.abs(turned) * Mth.DEG_TO_RAD;
        if (diff <= stirZone()) {
            hits++;
            ear.word(true, diff <= stirZone() / 3 ? "perfect" : "good");
            ear.cue("craft.stir", 1.2f + hits * 0.05f);
            zone = ladle + Mth.PI + (random.nextFloat() - 0.5f) * 1.6f;
            speed += 0.012f;
        } else {
            misses++;
            // before the mark or past it, by the way the ladle runs (it turns with growing angle)
            ear.word(false, turned < 0 ? "early" : "late");
            ear.cue("craft.splash", 1.3f);
        }
        if (hits + misses >= size) {
            finish();
        }
    }

    private void grind() {
        for (int i = 0; i < pulses.length; i++) {
            int off = Math.abs(ticks - pulseAt(i));
            if (taken[i] == 0 && off <= pulseWindow()) {
                taken[i] = 1;
                hits++;
                ear.word(true, off <= 1 ? "perfect" : "good");
                ear.cue("craft.grind", 0.95f);
                return;
            }
        }
        ear.word(false, "early");
        ear.cue("craft.grind_miss", 0.6f);
    }

    /** A rune picked from the ring, once the order has been shown. */
    private void pick(int r) {
        if (kind != CraftGame.RUNES || ticks < showEnds() || next >= order.length || r < 0 || r >= order.length) {
            return;
        }
        if (r == order[next]) {
            next++;
            ear.word(true, "good");
            ear.cue("craft.rune", 0.8f + 0.12f * r);
            if (next >= order.length) {
                finish();
            }
        } else {
            misses++;
            wrongRune = r;
            ear.word(false, "wrong_rune");
            ear.cue("craft.rune_wrong", 0.7f);
        }
    }

    /** The best grade asks for a game without a single slip; the middle ones forgive a little. */
    private void finish() {
        if (over()) {
            return;
        }
        grade = switch (kind) {
            case CraftGame.STIR -> misses == 0 && hits >= size ? 3 : hits >= size - 2 ? 2 : hits * 2 >= size ? 1 : 0;
            case CraftGame.GRIND -> hits >= pulses.length ? 3 : hits >= pulses.length - 2 ? 2
                : hits * 8 >= pulses.length * 3 ? 1 : 0;
            case CraftGame.CUT, CraftGame.SET, CraftGame.ENGRAVE -> {
                float ratio = (hits + perfect) / (2f * Math.max(1, roundResult.length));
                yield misses == 0 && ratio >= 0.75f ? 3 : ratio >= 0.5f ? 2 : ratio >= 0.25f ? 1 : 0;
            }
            case CraftGame.DISTILL -> {
                float share = inBand / (float) Math.max(1, limit());
                yield share >= 0.75f ? 3 : share >= 0.55f ? 2 : share >= 0.35f ? 1 : 0;
            }
            default -> misses == 0 ? 3 : misses == 1 ? 2 : misses == 2 ? 1 : 0;
        };
    }

    // ------------------------------------------------------------------ engrave

    /** The rune: n strokes, each a smooth curve through random points, bendier the more strokes there are. */
    private void buildStrokes(int n) {
        strokes = new float[n][][];
        strokeLen = new float[n];
        for (int i = 0; i < n; i++) {
            int ctrl = 3 + Math.min(3, n / 3);
            float[][] c = new float[ctrl][2];
            float x = -80 + random.nextFloat() * 30;
            for (int k = 0; k < ctrl; k++) {
                c[k][0] = Mth.clamp(x, -100f, 100f);
                c[k][1] = Mth.clamp((random.nextFloat() - 0.5f) * (70 + 8 * n), -(58 + 4 * n), 58 + 4 * n);
                x += (150f / (ctrl - 1)) * (0.75f + random.nextFloat() * 0.5f);
            }
            if (random.nextBoolean()) {          // some strokes run right to left
                for (int a = 0, b = ctrl - 1; a < b; a++, b--) {
                    float[] tmp = c[a];
                    c[a] = c[b];
                    c[b] = tmp;
                }
            }
            List<float[]> pts = new ArrayList<>();
            for (int k = 0; k < ctrl - 1; k++) {
                float[] p0 = c[Math.max(0, k - 1)];
                float[] p1 = c[k];
                float[] p2 = c[k + 1];
                float[] p3 = c[Math.min(ctrl - 1, k + 2)];
                for (int j = 0; j < 16; j++) {
                    float u = j / 16f;
                    pts.add(new float[]{catmull(p0[0], p1[0], p2[0], p3[0], u), catmull(p0[1], p1[1], p2[1], p3[1], u)});
                }
            }
            pts.add(c[ctrl - 1].clone());
            strokes[i] = pts.toArray(new float[0][]);
            float len = 0;
            for (int k = 1; k < strokes[i].length; k++) {
                len += far(strokes[i][k][0] - strokes[i][k - 1][0], strokes[i][k][1] - strokes[i][k - 1][1]);
            }
            strokeLen[i] = len;
        }
        pauseUntil = 25;
    }

    /** The square root is the same on every machine, unlike {@code hypot}: both sides must see one and the same line. */
    private static float far(float dx, float dy) {
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float catmull(float p0, float p1, float p2, float p3, float u) {
        float u2 = u * u;
        float u3 = u2 * u;
        return 0.5f * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** A point at arc length d along stroke i. */
    public float[] along(int i, float d) {
        float[][] pts = strokes[i];
        float left = Math.max(0, d);
        for (int k = 1; k < pts.length; k++) {
            float seg = far(pts[k][0] - pts[k - 1][0], pts[k][1] - pts[k - 1][1]);
            if (left <= seg || k == pts.length - 1) {
                float u = seg <= 0 ? 0 : Math.min(1, left / seg);
                return new float[]{Mth.lerp(u, pts[k - 1][0], pts[k][0]), Mth.lerp(u, pts[k - 1][1], pts[k][1])};
            }
            left -= seg;
        }
        return pts[pts.length - 1];
    }

    private void stepEngrave() {
        prevBead = bead;
        touch = -1;
        if (ticks < pauseUntil) {
            return;
        }
        boolean down = held && aimed;
        if (!engraveArmed) {
            float[] st = along(round, 0);
            boolean set = down && far(aimX - st[0], aimY - st[1]) <= engraveTol() * 1.4f;
            if (!set && ticks - pauseUntil < 20 * 8) {
                return;
            }
            engraveArmed = true;
            if (set) {
                ear.cue("craft.rune", 1.4f);
            }
        }
        bead += beadSpeed();
        if (down) {
            float[] at = along(round, bead);
            float d = far(aimX - at[0], aimY - at[1]);
            touch = d <= engraveTol() * 0.5f ? 2 : d <= engraveTol() ? 1 : 0;
        }
        strokeTicks++;
        if (touch > 0) {
            strokeGood += touch;
        } else if (held && strokeGood > 0) {
            // a brief slip off the line costs a little, it does not spoil the whole stroke
            strokeGood--;
        }
        if (touch > 0 && ticks % 3 == 0) {
            ear.cue("craft.engrave", 1.6f + 0.05f * round);
        } else if (held && touch <= 0 && ticks % 5 == 0) {
            ear.cue("craft.engrave_slip", 0.8f);
        }
        if (bead < strokeLen[round]) {
            return;
        }
        float share = strokeGood / (2f * Math.max(1, strokeTicks));
        // the stroke's grade: a fine line most of the way is perfect, a steady one good, else it is spoiled
        int r = share >= 0.7f ? 2 : share >= 0.45f ? 1 : -1;
        ear.cue(r > 0 ? "craft.engrave_done" : "craft.cut_spoiled", r > 0 ? 1.0f + 0.1f * round : 0.7f);
        settle(r, held ? "off_line" : "lifted");
        bead = 0;
        prevBead = 0;
        strokeGood = 0;
        strokeTicks = 0;
        pauseUntil = ticks + 18;
        engraveArmed = false;
        if (round >= roundResult.length) {
            finish();
        }
    }
}

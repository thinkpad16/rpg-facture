package com.example.mod_template.client.craft;

import com.example.mod_template.craft.CraftGame;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * The professions' little games on one parchment, each short and graded 0–3. Before each, a card tells the rules,
 * what earns the stars and how hard this one is; while playing, words pop up for every move (perfect, early, late...).
 * Among them:
 * <ul>
 * <li>«Помішування» (alchemy table): the ladle circles the cauldron; click as it passes the golden mark.</li>
 * <li>«Розтирання» (mortar): rings close on the herbs; click as each ring meets its mark.</li>
 * <li>«Перегонка» (alembic): hold to heat, let go to cool; keep the heat inside the moving band.</li>
 * <li>«Руни кола» (transmutation circle): the runes light in turn; touch them in the same order.</li>
 * <li>«Гравіювання» (jeweler's table): hold the button and follow the running guide along each stroke of the rune.</li>
 * </ul>
 */
public final class CraftGameScreen extends Screen {

    private static final int FRAME = 0xFF3A2A18;
    private static final int PAPER = 0xFFE8DCC0;
    private static final int INK = 0xFF3A2A18;
    private static final int SOFT_INK = 0xFF6A5A40;
    private static final int GOLD = 0xFFFFC83C;
    private static final int HIT = 0xFF4FB060;
    private static final int MISS = 0xFFC84640;

    private final CraftGame.Start start;
    private final Random random;
    private final int color;
    private int ticks;
    private boolean held;
    private int hits;
    private int misses;
    private int grade = -1;
    private int doneAt = -1;
    private boolean sent;
    private int flashAt = -100;
    private boolean flashGood;

    // Stir
    private float ladle;
    private float speed = 0.085f;
    private float zone;

    // Grind: pulse centres (in units of the bowl's radius) and whether each was taken (1 hit, -1 missed)
    private final float[][] pulses;
    private final int[] taken;

    // Distill
    private float heat = 0.3f;
    private float prevHeat = 0.3f;
    private int inBand;
    private final float phase;

    // Polish: which facets are done
    private final boolean[] facets = new boolean[6];
    private float marker;
    private float markerSpeed = 0.055f;

    // Cut / Set: one round per facet line / prong; result per round: 0 not yet, -1 miss, 1 good, 2 perfect
    private final float[] roundAngle;
    private final float[] roundTarget;
    private final int[] roundResult;
    private int round;
    private int roundStart;
    private float swing;
    private float bend;
    private float prevBend;
    private boolean wasHeld;
    private int perfect;

    // Sharpen: the blade's angle follows the mouse (0..1), the right angle drifts
    private float angle = 0.5f;
    private int ground;
    private double lastMouseY = -1;

    // Oil: the piece's own picture, each pixel how much oil it wants and has; the rag's oil; where the rag was
    private int[] oilColour = new int[0];
    private float[] oilNeed = new float[0];
    private float[] oilHave = new float[0];
    private int oilW;
    private int oilH;
    private int oilCells;
    private int oilPx = 1;
    private float rag = 1f;
    private boolean ragDryCued;
    private int oilCued;
    private double rubX = -1;
    private double rubY = -1;
    private final List<float[]> drips = new ArrayList<>();
    private net.minecraft.world.item.ItemStack oilItem = net.minecraft.world.item.ItemStack.EMPTY;

    // Engrave: strokes of the rune (points relative to the centre), the guide bead's place along the current one
    private float[][][] strokes = new float[0][][];
    private float[] strokeLen = new float[0];
    private float bead;
    private float prevBead;
    private int pauseUntil;
    // engraving: each stroke waits for the graver to be set on the light (button held on it), at most 8 s
    private boolean engraveArmed;
    private int strokeGood;
    private int strokeTicks;
    private double lastMouseX = -1;
    private final List<int[]> trail = new ArrayList<>();

    // the rules card before the game, the words that pop up, the streak of good moves
    private boolean intro = true;
    private int introTicks;
    private final List<Object[]> pops = new ArrayList<>();
    private int streak;
    private int bestStreak;

    // Runes
    private final int[] order;
    private final int[][] glyphs;
    private int next;
    private int wrongRune = -1;

    public CraftGameScreen(CraftGame.Start start) {
        super(Component.translatable("screen.mod_template.craft.game." + start.kind()));
        this.start = start;
        this.random = new Random(start.seed());
        this.color = 0xFF000000 | start.color();
        this.zone = random.nextFloat() * Mth.TWO_PI;
        this.ladle = zone + Mth.PI;
        this.phase = random.nextFloat() * 6f;
        int n = Math.max(1, start.size());
        this.pulses = new float[start.kind() == CraftGame.GRIND || start.kind() == CraftGame.PAN ? n : 0][2];
        this.taken = new int[pulses.length];
        for (float[] p : pulses) {
            float a = random.nextFloat() * Mth.TWO_PI;
            float r = 0.15f + random.nextFloat() * 0.4f;
            p[0] = Mth.cos(a) * r;
            p[1] = Mth.sin(a) * r;
        }
        int rounds = start.kind() == CraftGame.CUT || start.kind() == CraftGame.SET || start.kind() == CraftGame.ENGRAVE ? n : 0;
        this.roundAngle = new float[rounds];
        this.roundTarget = new float[rounds];
        this.roundResult = new int[rounds];
        for (int i = 0; i < rounds; i++) {
            roundAngle[i] = random.nextFloat() * Mth.PI;
            roundTarget[i] = start.kind() == CraftGame.CUT ? (random.nextFloat() - 0.5f) * 1.2f : 0.6f + random.nextFloat() * 0.25f;
        }
        if (start.kind() == CraftGame.ENGRAVE) {
            buildStrokes(n);
        }
        if (start.kind() == CraftGame.OIL) {
            buildOil();
        }
        int runes = start.kind() == CraftGame.RUNES ? Math.max(3, n) : 0;
        this.order = new int[runes];
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < runes; i++) {
            left.add(i);
        }
        for (int i = 0; i < runes; i++) {
            order[i] = left.remove(random.nextInt(left.size()));
        }
        this.glyphs = new int[runes][];
        for (int i = 0; i < runes; i++) {
            glyphs[i] = new int[]{random.nextInt(1 << 25) | 0x0421084 | 0x1000000};
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ timing per game

    /** Grind: when pulse i reaches its mark, and the window around it. */
    private int pulseAt(int i) {
        return 20 + i * Math.round(22 * (1 + start.ease() * 0.3f));
    }

    private int pulseWindow() {
        return 3 + Math.round(start.ease() * 4);
    }

    /** Runes: how long each rune of the shown sequence stays lit. */
    private int runeShow() {
        return Math.round(16 * (1 + start.ease() * 0.5f));
    }

    private int showEnds() {
        return 20 + order.length * (runeShow() + 4);
    }

    /** Pan: when grain i surfaces, and how fast grains slide to the rim (px a tick). */
    private int grainAt(int i) {
        return 15 + i * Math.round(26 * (1 + start.ease() * 0.3f));
    }

    private float grainSpeed() {
        return 1.5f / (1 + start.ease() * 0.6f);
    }

    private static final int PAN_R = 80;

    private float grainR(int i, float t) {
        return 8 + (t - grainAt(i)) * grainSpeed();
    }

    private float facetWindow() {
        return 0.17f + start.ease() * 0.16f;
    }

    /** Cut: the blade's half-swing is 1; the window around the line, in the same units. */
    private float cutWindow() {
        return 0.10f + start.ease() * 0.12f;
    }

    private float cutSpeed() {
        return 0.09f + 0.012f * round;
    }

    /** Set: the green band's half-width, and how fast a held prong bends. */
    private float setWindow() {
        return 0.06f + start.ease() * 0.07f;
    }

    private float bendSpeed() {
        return 0.018f + 0.003f * round;
    }

    /** The word a miss of this round shows (set by the game just before it is scored). */
    private String missWord = "miss";

    private void scoreRound(float err, float window) {
        int r = err <= window / 3 ? 2 : err <= window ? 1 : -1;
        roundResult[round] = r;
        if (r > 0) {
            hits++;
            perfect += r == 2 ? 1 : 0;
            flash(true, r == 2 ? "perfect" : "good");
        } else {
            misses++;
            flash(false, missWord);
        }
        missWord = "miss";
        round++;
        roundStart = ticks;
        if (round >= roundResult.length) {
            finish();
        }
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
                len += (float) Math.hypot(strokes[i][k][0] - strokes[i][k - 1][0], strokes[i][k][1] - strokes[i][k - 1][1]);
            }
            strokeLen[i] = len;
        }
        pauseUntil = 25;
    }

    private static float catmull(float p0, float p1, float p2, float p3, float u) {
        float u2 = u * u;
        float u3 = u2 * u;
        return 0.5f * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** A point at arc length d along stroke i. */
    private float[] along(int i, float d) {
        float[][] pts = strokes[i];
        float left = Math.max(0, d);
        for (int k = 1; k < pts.length; k++) {
            float seg = (float) Math.hypot(pts[k][0] - pts[k - 1][0], pts[k][1] - pts[k - 1][1]);
            if (left <= seg || k == pts.length - 1) {
                float u = seg <= 0 ? 0 : Math.min(1, left / seg);
                return new float[]{Mth.lerp(u, pts[k - 1][0], pts[k][0]), Mth.lerp(u, pts[k - 1][1], pts[k][1])};
            }
            left -= seg;
        }
        return pts[pts.length - 1];
    }

    /** How fast the guide runs (px a tick): faster each stroke, slower with skill. */
    private float beadSpeed() {
        return (2.3f + 0.18f * round) / (1 + start.ease() * 0.8f);
    }

    /** How near the graver must keep to the guide (px): a perfect touch is within half of it. */
    private float engraveTol() {
        return 8.55f + start.ease() * 9.5f;
    }

    private int engraveY() {
        return cy() - 4;
    }

    private void tickEngrave() {
        prevBead = bead;
        if (round >= roundResult.length) {
            return;
        }
        if (ticks < pauseUntil) {
            return;
        }
        if (!engraveArmed) {
            float[] st = along(round, 0);
            boolean set = held && lastMouseX >= 0
                && Math.hypot(lastMouseX - (cx() + st[0]), lastMouseY - (engraveY() + st[1])) <= engraveTol() * 1.4;
            if (!set && ticks - pauseUntil < 20 * 8) {
                return;
            }
            engraveArmed = true;
            if (set) {
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f);
            }
        }
        bead += beadSpeed();
        float[] at = along(round, bead);
        boolean on = false;
        boolean fine = false;
        if (held && lastMouseX >= 0) {
            double d = Math.hypot(lastMouseX - (cx() + at[0]), lastMouseY - (engraveY() + at[1]));
            on = d <= engraveTol();
            fine = d <= engraveTol() * 0.5;
            trail.add(new int[]{(int) Math.round(lastMouseX - cx()), (int) Math.round(lastMouseY - engraveY()), on ? (fine ? 2 : 1) : 0, round});
        }
        strokeTicks++;
        if (fine) {
            strokeGood += 2;
        } else if (on) {
            strokeGood += 1;
        } else if (held && strokeGood > 0) {
            // Brief off-line slip applies a small penalty without instantly spoiling the whole stroke
            strokeGood = Math.max(0, strokeGood - 1);
        }
        if (on && ticks % 3 == 0) {
            sound(SoundEvents.AMETHYST_BLOCK_HIT, 1.6f + 0.05f * round);
        } else if (held && !on && ticks % 5 == 0) {
            sound(SoundEvents.CHAIN_STEP, 0.8f);
        }
        if (bead >= strokeLen[round]) {
            float share = strokeGood / (2f * Math.max(1, strokeTicks));
            // the stroke's grade: a fine line most of the way is perfect, a steady one good, else it is spoiled
            int r = share >= 0.7f ? 2 : share >= 0.45f ? 1 : -1;
            roundResult[round] = r;
            if (r > 0) {
                hits++;
                perfect += r == 2 ? 1 : 0;
                flash(true, r == 2 ? "perfect" : "good");
                sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f + 0.1f * round);
            } else {
                misses++;
                flash(false, held ? "off_line" : "lifted");
                sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f);
            }
            round++;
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

    private int limit() {
        return switch (start.kind()) {
            case CraftGame.ENGRAVE -> 20 * 60;
            case CraftGame.CUT, CraftGame.SET -> 20 * (6 + 4 * roundResult.length);
            case CraftGame.SHARPEN -> Math.max(100, start.size());
            case CraftGame.OIL -> Math.round(20 * (8 + oilCells / 40f) * (1 + start.ease()));
            case CraftGame.STIR -> 20 * 20;
            case CraftGame.GRIND -> pulseAt(pulses.length - 1) + 30;
            case CraftGame.PAN -> grainAt(pulses.length - 1) + Math.round((PAN_R - 14) / grainSpeed()) + 10;
            case CraftGame.POLISH -> 20 * 18;
            case CraftGame.DISTILL -> Math.max(60, start.size());
            default -> showEnds() + 20 * 15;
        };
    }

    @Override
    public void tick() {
        pops.removeIf(p -> ticks + 1 - (int) p[2] > 22);
        if (intro) {
            // the rules card waits for a click, or starts by itself after ten seconds
            if (++introTicks > 200) {
                intro = false;
            }
            return;
        }
        ticks++;
        prevHeat = heat;
        prevBend = bend;
        if (doneAt >= 0) {
            if (ticks - doneAt > 30) {
                onClose();
            }
            return;
        }
        switch (start.kind()) {
            case CraftGame.STIR -> ladle += speed;
            case CraftGame.ENGRAVE -> tickEngrave();
            case CraftGame.GRIND -> {
                for (int i = 0; i < pulses.length; i++) {
                    if (taken[i] == 0 && ticks > pulseAt(i) + pulseWindow()) {
                        taken[i] = -1;
                        misses++;
                        flash(false, "late");
                    }
                }
                if (hits + misses >= pulses.length) {
                    finish();
                }
            }
            case CraftGame.PAN -> {
                for (int i = 0; i < pulses.length; i++) {
                    if (taken[i] == 0 && ticks >= grainAt(i) && grainR(i, ticks) > PAN_R - 12) {
                        taken[i] = -1;
                        misses++;
                        flash(false, "lost");
                        sound(SoundEvents.GENERIC_SPLASH, 1.5f);
                    }
                }
                if (hits + misses >= pulses.length) {
                    finish();
                }
            }
            case CraftGame.CUT -> {
                swing += cutSpeed();
                if (ticks - roundStart > 20 * 6) {
                    sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6f);
                    missWord = "too_slow";
                    scoreRound(99f, cutWindow());
                }
            }
            case CraftGame.SET -> {
                if (held) {
                    bend += bendSpeed();
                    if (ticks % 3 == 0) {
                        sound(SoundEvents.CHAIN_STEP, 1.2f + bend);
                    }
                    if (bend >= 1f) {
                        held = false;
                    }
                }
                if (wasHeld && !held) {
                    float err = Math.abs(bend - roundTarget[round]);
                    missWord = bend < roundTarget[round] ? "too_little" : "too_much";
                    sound(err <= setWindow() ? SoundEvents.ANVIL_USE : SoundEvents.CHAIN_BREAK, 1.8f);
                    scoreRound(err, setWindow());
                    bend = 0f;
                    prevBend = 0f;
                }
                wasHeld = held;
            }
            case CraftGame.SHARPEN -> {
                if (lastMouseY >= 0) {
                    angle = Mth.clamp((float) ((cy() + 70 - lastMouseY) / 140.0), 0f, 1f);
                }
                if (held && Math.abs(angle - band()) <= sharpHalf()) {
                    ground++;
                    if (ticks % 4 == 0) {
                        sound(SoundEvents.GRINDSTONE_USE, 1.4f + random.nextFloat() * 0.3f);
                    }
                } else if (held && ticks % 6 == 0) {
                    sound(SoundEvents.ANVIL_LAND, 2.0f);
                }
                if (ticks >= limit()) {
                    finish();
                }
            }
            case CraftGame.OIL -> {
                tickOil();
                if (ticks >= limit() || oilShare() >= 0.999f) {
                    finish();
                }
            }
            case CraftGame.POLISH -> {
                marker += markerSpeed;
                if (ticks % 6 == 0) {
                    sound(SoundEvents.GRINDSTONE_USE, 1.6f + markerSpeed * 2);
                }
            }
            case CraftGame.DISTILL -> {
                heat = Mth.clamp(heat + (held ? 0.022f : -0.016f), 0f, 1f);
                float c = band();
                float w = bandHalf();
                if (Math.abs(heat - c) <= w) {
                    inBand++;
                    if (ticks % 12 == 0) {
                        sound(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, 1.2f);
                    }
                }
                if (ticks >= limit()) {
                    finish();
                }
            }
            default -> {
                if (ticks < showEnds()) {
                    int step = (ticks - 20) / (runeShow() + 4);
                    if (ticks >= 20 && (ticks - 20) % (runeShow() + 4) == 0 && step < order.length) {
                        sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f + 0.12f * order[step]);
                    }
                }
            }
        }
        if (doneAt < 0 && ticks >= limit()) {
            if (start.kind() == CraftGame.STIR) {
                misses = Math.max(misses, start.size() - hits);
            } else if (start.kind() == CraftGame.RUNES) {
                misses += order.length - next;
            } else if (start.kind() == CraftGame.POLISH) {
                for (boolean f : facets) {
                    misses += f ? 0 : 1;
                }
            }
            finish();
        }
    }

    private float band() {
        return band(ticks);
    }

    /** The drifting band at a moment between ticks, so it glides on screen instead of stepping. */
    private float band(float time) {
        return 0.5f + 0.25f * Mth.sin(time * 0.035f + phase) + 0.08f * Mth.sin(time * 0.11f + phase * 2);
    }

    /** The blade's angle as the mouse holds it right now (drawn every frame, not every tick). */
    private float liveAngle() {
        return lastMouseY < 0 ? angle : Mth.clamp((float) ((cy() + 70 - lastMouseY) / 140.0), 0f, 1f);
    }

    private float bandHalf() {
        return 0.11f + start.ease() * 0.08f;
    }

    private void finish() {
        if (doneAt >= 0) {
            return;
        }
        doneAt = ticks;
        grade = switch (start.kind()) {
            // the best grade asks for a game without a single slip; the middle ones forgive a little
            case CraftGame.STIR -> misses == 0 && hits >= start.size() ? 3 : hits >= start.size() - 2 ? 2 : hits * 2 >= start.size() ? 1 : 0;
            case CraftGame.GRIND -> hits >= pulses.length ? 3 : hits >= pulses.length - 2 ? 2 : hits * 8 >= pulses.length * 3 ? 1 : 0;
            case CraftGame.PAN -> misses == 0 ? 3 : misses == 1 ? 2 : misses <= 3 ? 1 : 0;
            case CraftGame.SHARPEN -> {
                float share = ground / (float) Math.max(1, limit());
                yield share >= 0.65f ? 3 : share >= 0.45f ? 2 : share >= 0.25f ? 1 : 0;
            }
            case CraftGame.OIL -> {
                float share = oilShare();
                yield share >= 0.97f ? 3 : share >= 0.85f ? 2 : share >= 0.6f ? 1 : 0;
            }
            case CraftGame.CUT, CraftGame.SET, CraftGame.ENGRAVE -> {
                int n = Math.max(1, roundResult.length);
                float ratio = (hits + perfect) / (2f * n);
                yield misses == 0 && ratio >= 0.75f ? 3 : ratio >= 0.5f ? 2 : ratio >= 0.25f ? 1 : 0;
            }
            case CraftGame.DISTILL -> {
                float share = inBand / (float) Math.max(1, limit());
                yield share >= 0.75f ? 3 : share >= 0.55f ? 2 : share >= 0.35f ? 1 : 0;
            }
            default -> misses == 0 ? 3 : misses == 1 ? 2 : misses == 2 ? 1 : 0;
        };
        send(grade);
        boolean smithGame = start.kind() == CraftGame.SHARPEN || start.kind() == CraftGame.OIL || start.kind() == CraftGame.SET;
        if (grade >= 2) {
            sound(smithGame ? SoundEvents.BELL_RESONATE : SoundEvents.PLAYER_LEVELUP, smithGame ? 1.48f : 1.6f);
        } else {
            sound(SoundEvents.FIRE_EXTINGUISH, 1.15f);
        }
    }

    private void send(int g) {
        if (!sent) {
            sent = true;
            ClientPlayNetworking.send(new CraftGame.Result(start.token(), g));
        }
    }

    @Override
    public void onClose() {
        send(grade < 0 ? 0 : grade);
        super.onClose();
    }

    private void flash(boolean good) {
        flash(good, good ? "good" : "miss");
    }

    /** Lights the window's edges and pops a word up: what just happened, so the player sees why. */
    private void flash(boolean good, String word) {
        flashAt = ticks;
        flashGood = good;
        if (good) {
            streak++;
            bestStreak = Math.max(bestStreak, streak);
        } else {
            streak = 0;
        }
        int c = word.equals("perfect") ? GOLD : good ? 0xFF3E9E50 : MISS;
        pops.add(new Object[]{Component.translatable("screen.mod_template.craft.word." + word), c, ticks});
    }

    private static void sound(SoundEvent event, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, 0.7f));
    }

    // ------------------------------------------------------------------ input

    private void press(double mx, double my) {
        if (intro) {
            intro = false;
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f);
            return;
        }
        if (doneAt >= 0) {
            return;
        }
        switch (start.kind()) {
            case CraftGame.STIR -> {
                float diff = Math.abs(Mth.wrapDegrees((ladle - zone) * Mth.RAD_TO_DEG)) * Mth.DEG_TO_RAD;
                if (diff <= stirZone()) {
                    hits++;
                    flash(true, diff <= stirZone() / 3 ? "perfect" : "good");
                    sound(SoundEvents.BREWING_STAND_BREW, 1.2f + hits * 0.05f);
                    zone = ladle + Mth.PI + (random.nextFloat() - 0.5f) * 1.6f;
                    speed += 0.012f;
                } else {
                    misses++;
                    // before the mark or past it, by the way the ladle runs (it turns with growing angle)
                    flash(false, Mth.wrapDegrees((ladle - zone) * Mth.RAD_TO_DEG) < 0 ? "early" : "late");
                    sound(SoundEvents.GENERIC_SPLASH, 1.3f);
                }
                if (hits + misses >= start.size()) {
                    finish();
                }
            }
            case CraftGame.GRIND -> {
                for (int i = 0; i < pulses.length; i++) {
                    if (taken[i] == 0 && Math.abs(ticks - pulseAt(i)) <= pulseWindow()) {
                        taken[i] = 1;
                        hits++;
                        flash(true, Math.abs(ticks - pulseAt(i)) <= 1 ? "perfect" : "good");
                        sound(SoundEvents.STONE_HIT, 0.8f + random.nextFloat() * 0.3f);
                        return;
                    }
                }
                flash(false, "early");
                sound(SoundEvents.GRAVEL_STEP, 0.6f);
            }
            case CraftGame.DISTILL -> held = true;
            case CraftGame.SET -> {
                if (round < roundResult.length) {
                    held = true;
                }
            }
            case CraftGame.SHARPEN, CraftGame.ENGRAVE -> held = true;
            case CraftGame.OIL -> {
                if (overBottle(mx, my)) {
                    // the rag dipped in the bottle: wet again, a moment lost
                    rag = 1f;
                    ragDryCued = false;
                    flash(true, "dipped");
                    sound(SoundEvents.BOTTLE_FILL, 1.3f);
                } else {
                    held = true;
                    rubX = mx;
                    rubY = my;
                }
            }
            case CraftGame.CUT -> {
                if (round < roundResult.length) {
                    float pos = Mth.sin(swing);
                    missWord = Mth.cos(swing) * (pos - roundTarget[round]) < 0 ? "early" : "late";
                    sound(SoundEvents.AMETHYST_BLOCK_HIT, 1.0f + 0.1f * round);
                    scoreRound(Math.abs(pos - roundTarget[round]), cutWindow());
                }
            }
            case CraftGame.PAN -> {
                int best = -1;
                float bestD = 13;
                for (int i = 0; i < pulses.length; i++) {
                    if (taken[i] != 0 || ticks < grainAt(i)) {
                        continue;
                    }
                    float r = grainR(i, ticks);
                    float d = (float) Math.hypot(mx - (cx() + Mth.cos(pulses[i][0]) * r), my - (cy() + Mth.sin(pulses[i][0]) * r));
                    if (d < bestD) {
                        bestD = d;
                        best = i;
                    }
                }
                if (best >= 0) {
                    taken[best] = 1;
                    hits++;
                    flash(true);
                    sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f + random.nextFloat() * 0.4f);
                    if (hits + misses >= pulses.length) {
                        finish();
                    }
                } else {
                    sound(SoundEvents.FISH_SWIM, 1.4f);
                }
            }
            case CraftGame.POLISH -> {
                float seg = Mth.TWO_PI / facets.length;
                float a = Mth.positiveModulo(marker, Mth.TWO_PI);
                int f = Math.round(a / seg) % facets.length;
                float off = Math.abs(a - f * seg);
                off = Math.min(off, Mth.TWO_PI - off);
                if (!facets[f] && off <= facetWindow()) {
                    facets[f] = true;
                    hits++;
                    flash(true, off <= facetWindow() / 3 ? "perfect" : "good");
                    sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f + hits * 0.12f);
                    markerSpeed += 0.008f;
                } else {
                    misses++;
                    flash(false, facets[f] ? "done_already" : "miss");
                    sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f);
                }
                if (hits >= facets.length || misses >= 3) {
                    finish();
                }
            }
            default -> {
                if (ticks < showEnds() || next >= order.length) {
                    return;
                }
                int r = runeAt(mx, my);
                if (r < 0) {
                    return;
                }
                if (r == order[next]) {
                    next++;
                    flash(true);
                    sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f + 0.12f * r);
                    if (next >= order.length) {
                        finish();
                    }
                } else {
                    misses++;
                    wrongRune = r;
                    flash(false, "wrong_rune");
                    sound(SoundEvents.AMETHYST_BLOCK_BREAK, 0.7f);
                }
            }
        }
    }

    private float stirZone() {
        return 0.36f + start.ease() * 0.35f;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        press(mx, my);
        return true;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        lastMouseX = mx;
        lastMouseY = my;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        held = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            if (!held) {
                press(-1, -1);
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            held = false;
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    // ------------------------------------------------------------------ drawing

    private int cx() {
        return width / 2;
    }

    private int cy() {
        return height / 2 + 6;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x99000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int w = 250;
        int h = 230;
        int x0 = cx() - w / 2;
        int y0 = cy() - h / 2 - 6;
        float t = ticks + partial;
        drawWindow(g, x0, y0, w, h);
        g.drawCenteredString(font, title, cx(), y0 + 7, 0xFF5A2A8A);
        if (intro) {
            drawRules(g, x0, y0, w, h, introTicks + partial);
            return;
        }
        switch (start.kind()) {
            case CraftGame.ENGRAVE -> drawEngrave(g, t, partial);
            case CraftGame.STIR -> drawStir(g, t);
            case CraftGame.GRIND -> drawGrind(g, t);
            case CraftGame.DISTILL -> drawDistill(g, t);
            case CraftGame.PAN -> drawPan(g, t);
            case CraftGame.POLISH -> drawPolish(g, t);
            case CraftGame.CUT -> drawCut(g, t);
            case CraftGame.SET -> drawSet(g, t);
            case CraftGame.SHARPEN -> drawSharpen(g, t);
            case CraftGame.OIL -> drawOil(g, t, mouseX, mouseY);
            default -> drawRunes(g, t, mouseX, mouseY);
        }
        String hintKey = "screen.mod_template.craft.hint." + start.kind();
        if (start.kind() == CraftGame.RUNES && ticks < showEnds()) {
            hintKey += ".watch";
        }
        g.drawCenteredString(font, Component.translatable(hintKey), cx(), y0 + h - 14, SOFT_INK);
        drawScore(g, x0 + w - 8, y0 + 8);
        drawPops(g, y0, t);
        if (streak >= 3 && doneAt < 0) {
            g.drawString(font, Component.translatable("screen.mod_template.craft.streak", streak), x0 + 8, y0 + 8, 0xFFB07A18, false);
        }
        if (doneAt >= 0) {
            float k = Mth.clamp((t - doneAt) / 6f, 0f, 1f);
            float ease = 1 - (1 - k) * (1 - k) * (1 - k);
            int alpha = Math.round(200 * ease);
            int half = Math.round(18 * ease);
            g.fill(x0, cy() - half, x0 + w, cy() + half, (alpha << 24) | 0x201008);
            if (half > 2) {
                int edge = (Math.round(alpha * 0.8f) << 24) | 0xC89A40;
                g.fill(x0, cy() - half, x0 + w, cy() - half + 1, edge);
                g.fill(x0, cy() + half - 1, x0 + w, cy() + half, edge);
            }
            if (k >= 1f) {
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.grade." + grade), cx(), cy() - 8,
                    grade >= 2 ? GOLD : grade == 1 ? 0xFFE2DFD8 : 0xFFE07060);
                // the grade as stars: each pops in after the last
                for (int i = 0; i < 3; i++) {
                    float pop = Mth.clamp((t - doneAt - 6 - i * 3) / 4f, 0f, 1f);
                    int sx = cx() - 14 + i * 14;
                    int sy = cy() + 7;
                    int r = Math.round(4 * pop);
                    if (r > 0) {
                        star(g, sx, sy, r, i < grade ? GOLD : 0xFF5A4A38);
                    }
                }
            }
        }
        if (t - flashAt < 6) {
            int a = Mth.clamp(Math.round((6 - (t - flashAt)) * 14), 0, 255);
            g.fill(x0, y0, x0 + w, y0 + 3, (a << 24) | (flashGood ? 0x40C060 : 0xE04040));
            g.fill(x0, y0 + h - 3, x0 + w, y0 + h, (a << 24) | (flashGood ? 0x40C060 : 0xE04040));
        }
    }

    /** The game's window: a shadow, a dark wooden frame with a gold trim, paper that darkens toward its edges. */
    private void drawWindow(GuiGraphics g, int x0, int y0, int w, int h) {
        g.fill(x0 - 2, y0 + 2, x0 + w + 8, y0 + h + 9, 0x66000000);
        g.fill(x0 - 6, y0 - 6, x0 + w + 6, y0 + h + 6, 0xFF2A1C10);
        g.fill(x0 - 5, y0 - 5, x0 + w + 5, y0 + h + 5, FRAME);
        g.fill(x0 - 5, y0 - 5, x0 + w + 5, y0 - 4, 0xFF5A4028);         // the frame's lit top edge
        g.fill(x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 2, 0xFFC89A40);       // gold trim
        g.fill(x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, 0xFF7A5A28);
        g.fill(x0, y0, x0 + w, y0 + h, PAPER);
        for (int i = 0; i < 4; i++) {                                     // paper darkens toward the edges
            int a = (4 - i) * 9 << 24 | 0x6A4A20;
            g.fill(x0 + i, y0 + i, x0 + w - i, y0 + i + 1, a);
            g.fill(x0 + i, y0 + h - i - 1, x0 + w - i, y0 + h - i, a);
            g.fill(x0 + i, y0 + i + 1, x0 + i + 1, y0 + h - i - 1, a);
            g.fill(x0 + w - i - 1, y0 + i + 1, x0 + w - i, y0 + h - i - 1, a);
        }
        // the title ribbon
        int tw = font.width(title) / 2 + 14;
        g.fill(cx() - tw, y0 + 4, cx() + tw, y0 + 19, 0xFFF4ECD6);
        g.fill(cx() - tw, y0 + 19, cx() + tw, y0 + 20, 0xFFC8B48C);
        g.fill(cx() - tw - 4, y0 + 11, cx() - tw, y0 + 12, 0xFFC89A40);
        g.fill(cx() + tw, y0 + 11, cx() + tw + 4, y0 + 12, 0xFFC89A40);
        // studs in the corners
        int[][] studs = {{x0 - 4, y0 - 4}, {x0 + w + 1, y0 - 4}, {x0 - 4, y0 + h + 1}, {x0 + w + 1, y0 + h + 1}};
        for (int[] st : studs) {
            g.fill(st[0], st[1], st[0] + 3, st[1] + 3, 0xFFC89A40);
            g.fill(st[0], st[1], st[0] + 1, st[1] + 1, 0xFFFFE8A0);
        }
    }

    /** A small four-pointed star. */
    private static void star(GuiGraphics g, int x, int y, int r, int c) {
        for (int i = -r; i <= r; i++) {
            int span = Math.max(0, (r - Math.abs(i)) / 2);
            g.fill(x - span, y + i, x + span + 1, y + i + 1, c);
            g.fill(x + i, y - span, x + i + 1, y + span + 1, c);
        }
    }

    /** Small marks at the top right: one per stroke / pulse / rune, filled as they are won or lost. */
    private void drawScore(GuiGraphics g, int right, int y) {
        int n = switch (start.kind()) {
            case CraftGame.STIR -> start.size();
            case CraftGame.GRIND, CraftGame.PAN -> pulses.length;
            case CraftGame.RUNES -> 3;
            case CraftGame.POLISH -> facets.length;
            case CraftGame.CUT, CraftGame.SET, CraftGame.ENGRAVE -> roundResult.length;
            default -> 0;
        };
        for (int i = 0; i < n; i++) {
            int x = right - (n - i) * 8;
            int c;
            if (start.kind() == CraftGame.RUNES) {
                c = i < misses ? MISS : GOLD;
            } else if (start.kind() == CraftGame.CUT || start.kind() == CraftGame.SET || start.kind() == CraftGame.ENGRAVE) {
                c = roundResult[i] == 2 ? GOLD : roundResult[i] == 1 ? HIT : roundResult[i] < 0 ? MISS : 0xFFB8A888;
            } else if (start.kind() == CraftGame.GRIND || start.kind() == CraftGame.PAN) {
                c = taken[i] > 0 ? HIT : taken[i] < 0 ? MISS : 0xFFB8A888;
            } else {
                c = i < hits ? HIT : i < hits + misses ? MISS : 0xFFB8A888;
            }
            g.fill(x, y, x + 6, y + 6, c);
        }
    }

    private void drawStir(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int r = 70;
        disc(g, cx, cy + 4, r + 6, 0x55000000);
        disc(g, cx, cy, r + 6, 0xFF2B2B30);
        disc(g, cx, cy, r - 2, darker(color, 0.55f));
        disc(g, cx, cy, r - 8, color);
        float a = (ladle + speed * (t - ticks));
        for (int i = 0; i < 14; i++) {
            float sa = a * 0.6f + i * 0.9f;
            float sr = (r - 16) * (0.25f + 0.05f * i);
            int bx = cx + Math.round(Mth.cos(sa) * sr);
            int by = cy + Math.round(Mth.sin(sa) * sr);
            g.fill(bx - 1, by - 1, bx + 2, by + 2, lighter(color, 0.35f));
        }
        arc(g, cx, cy, r + 1, zone - stirZone(), zone + stirZone(), 5, GOLD);
        arc(g, cx, cy, r + 5, zone - stirZone(), zone + stirZone(), 1, 0xFFFFF0B0);
        int lx = cx + Math.round(Mth.cos(a) * (r + 2));
        int ly = cy + Math.round(Mth.sin(a) * (r + 2));
        line(g, cx + Math.round(Mth.cos(a) * 10), cy + Math.round(Mth.sin(a) * 10), lx, ly, 3, 0xFF6B4423);
        g.fill(lx - 4, ly - 4, lx + 5, ly + 5, 0xFF8B5A2B);
        g.fill(lx - 2, ly - 2, lx + 3, ly + 3, 0xFFC08850);
    }

    private void drawGrind(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int r = 78;
        disc(g, cx, cy + 5, r + 6, 0x55000000);
        disc(g, cx, cy, r + 6, 0xFF7C7C80);
        disc(g, cx, cy, r - 2, 0xFF55555A);
        disc(g, cx, cy, r - 10, 0xFF46464A);
        Random pile = new Random(start.seed() ^ 77);
        int ground = hits;
        for (int i = 0; i < 70; i++) {
            float a = pile.nextFloat() * Mth.TWO_PI;
            float d = pile.nextFloat() * (r - 20);
            int px = cx + Math.round(Mth.cos(a) * d);
            int py = cy + Math.round(Mth.sin(a) * d);
            int c = i < ground * 9 ? lighter(color, 0.25f) : darker(color, 0.75f + pile.nextFloat() * 0.25f);
            int s = i < ground * 9 ? 2 : 3;
            g.fill(px - s, py - s, px + s, py + s, c);
        }
        for (int i = 0; i < pulses.length; i++) {
            int px = cx + Math.round(pulses[i][0] * r);
            int py = cy + Math.round(pulses[i][1] * r);
            float until = pulseAt(i) - t;
            if (taken[i] != 0) {
                if (t - pulseAt(i) < 10) {
                    ring(g, px, py, 10 + Math.round((t - pulseAt(i)) * 2), 2, taken[i] > 0 ? 0xAAFFE080 : 0xAAE04040);
                }
                continue;
            }
            if (until > 26 || until < -pulseWindow()) {
                continue;
            }
            ring(g, px, py, 9, 2, 0xFFFFF0B0);
            int rr = 9 + Math.max(0, Math.round(until * 1.1f));
            ring(g, px, py, rr, 2, Math.abs(until) <= pulseWindow() ? GOLD : 0xFFE8DCC0);
        }
        int pestle = Math.round(Math.max(0f, 8f - (t - flashAt)) * 2f);
        g.fill(cx + r - 4, cy - r - 30 + pestle, cx + r + 8, cy - r + 16 + pestle, 0xFF8E8E92);
        g.fill(cx + r - 2, cy - r - 28 + pestle, cx + r + 6, cy - r + 14 + pestle, 0xFFA8A8AC);
    }

    private void drawDistill(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int bx = cx - 100;
        int top = cy - 74;
        int bh = 148;
        g.fill(bx - 3, top - 3, bx + 19, top + bh + 3, FRAME);
        g.fill(bx, top, bx + 16, top + bh, 0xFFD8CCB0);
        float c = band(t);
        float w = bandHalf();
        float hot = Mth.lerp(t - ticks, prevHeat, heat);
        int b0 = top + Math.round((1 - Mth.clamp(c + w, 0, 1)) * bh);
        int b1 = top + Math.round((1 - Mth.clamp(c - w, 0, 1)) * bh);
        g.fill(bx, b0, bx + 16, b1, 0xFF9AE6A0);
        int hy = top + Math.round((1 - hot) * bh);
        g.fill(bx + 4, hy, bx + 12, top + bh, Math.abs(hot - c) <= w ? 0xFF3FA050 : 0xFFD04030);
        g.fill(bx - 6, hy - 1, bx + 22, hy + 2, INK);
        int fx = cx - 20;
        int fy = cy + 30;
        int flame = held ? 11 + Math.round(2 * Mth.sin(t * 1.3f) + Mth.sin(t * 2.9f)) : 4 + Math.round(Mth.sin(t * 0.4f));
        g.fill(fx - 10, fy + 34 - flame, fx + 10, fy + 34, held ? 0xFFFF8A20 : 0xFF904020);
        g.fill(fx - 5, fy + 34 - flame - 4, fx + 5, fy + 34, held ? 0xFFFFD050 : 0xFFA05030);
        disc(g, fx, fy, 30, 0xFFB06A30);
        disc(g, fx, fy, 26, 0xFFD08A48);
        disc(g, fx, fy + 4, 20, color);
        line(g, fx, fy - 26, fx + 70, fy - 60, 5, 0xFFB06A30);
        line(g, fx + 70, fy - 60, fx + 90, fy - 20, 4, 0xFFB06A30);
        int ry = fy + 10;
        int rx = fx + 95;
        g.fill(rx - 20, ry - 30, rx + 20, ry + 30, 0x88FFFFFF);
        float share = inBand / (float) Math.max(1, limit());
        int fill = Math.round(share * 58);
        g.fill(rx - 19, ry + 29 - fill, rx + 19, ry + 29, color);
        float drip = t % 12f;
        if (Math.abs(hot - c) <= w && drip < 8f) {
            int dy = Math.round(drip * drip * 0.75f); // a drop falls faster as it goes
            g.fill(rx - 2, ry - 30 + dy, rx + 2, ry - 26 + dy, color);
        }
        float left = Math.max(0f, limit() - t);
        g.fill(cx - 60, cy + 82, cx - 60 + Math.round(120f * left / limit()), cy + 85, 0xFF9A7A50);
    }

    private void drawPan(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int r = PAN_R;
        disc(g, cx, cy + 5, r + 8, 0x55000000);
        disc(g, cx, cy, r + 8, 0xFF5A4630);
        disc(g, cx, cy, r + 4, 0xFF8A6E48);
        disc(g, cx, cy, r - 4, 0xFF6E8E9E);
        disc(g, cx, cy, r - 14, 0xFF7FA6B4);
        disc(g, cx, cy, 22, 0xFF8C8270);
        Random sand = new Random(start.seed() ^ 31);
        for (int i = 0; i < 60; i++) {
            float a = sand.nextFloat() * Mth.TWO_PI;
            float d = sand.nextFloat() * 20;
            int px = cx + Math.round(Mth.cos(a) * d);
            int py = cy + Math.round(Mth.sin(a) * d);
            g.fill(px - 1, py - 1, px + 2, py + 2, sand.nextBoolean() ? 0xFF9E957F : 0xFF6F6858);
        }
        float swirl = t * 0.05f;
        for (int i = 0; i < 18; i++) {
            float a = swirl + i * Mth.TWO_PI / 18;
            float d = 34 + (i % 3) * 14;
            int px = cx + Math.round(Mth.cos(a) * d);
            int py = cy + Math.round(Mth.sin(a) * d);
            g.fill(px - 2, py, px + 3, py + 1, 0xAAE0F4FA);
        }
        ring(g, cx, cy, r - 10, 1, 0x88E04040);
        for (int i = 0; i < pulses.length; i++) {
            if (t < grainAt(i)) {
                continue;
            }
            float gr = grainR(i, t);
            int px = cx + Math.round(Mth.cos(pulses[i][0]) * gr);
            int py = cy + Math.round(Mth.sin(pulses[i][0]) * gr);
            if (taken[i] != 0) {
                continue;
            }
            float danger = Mth.clamp((gr - (r - 40)) / 28f, 0, 1);
            if (ticks % 8 < 4 || danger < 0.5f) {
                ring(g, px, py, 7, 1, danger > 0.6f ? 0xFFE04040 : 0xFFFFF0B0);
            }
            g.fill(px - 3, py - 3, px + 4, py + 4, 0xFF8A6A10);
            g.fill(px - 2, py - 2, px + 3, py + 3, color);
            g.fill(px - 1, py - 2, px + 1, py, 0xFFFFFFE0);
        }
        int got = 0;
        for (int i = 0; i < pulses.length; i++) {
            if (taken[i] > 0) {
                int sx = cx - pulses.length * 6 + got * 12 + 6;
                g.fill(sx - 3, cy + r + 12, sx + 4, cy + r + 19, color);
                got++;
            }
        }
    }

    private void drawPolish(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int r = 62;
        disc(g, cx, cy + 4, r + 22, 0x55000000);
        disc(g, cx, cy, r + 22, 0xFF6C6A66);
        disc(g, cx, cy, r + 16, 0xFF8E8C86);
        float spin = t * 0.3f;
        for (int i = 0; i < 24; i++) {
            float a = spin + i * Mth.TWO_PI / 24;
            line(g, cx + Math.round(Mth.cos(a) * (r + 8)), cy + Math.round(Mth.sin(a) * (r + 8)),
                cx + Math.round(Mth.cos(a) * (r + 14)), cy + Math.round(Mth.sin(a) * (r + 14)), 1, 0xFF6C6A66);
        }
        float seg = Mth.TWO_PI / facets.length;
        for (int i = 0; i < facets.length; i++) {
            float a0 = i * seg - seg / 2;
            int x0 = cx + Math.round(Mth.cos(a0) * r);
            int y0 = cy + Math.round(Mth.sin(a0) * r);
            int x1 = cx + Math.round(Mth.cos(a0 + seg) * r);
            int y1 = cy + Math.round(Mth.sin(a0 + seg) * r);
            int base = facets[i] ? lighter(color, 0.25f) : darker(color, 0.55f + 0.08f * (i % 3));
            for (int k = 0; k <= 12; k++) {
                int ex = x0 + (x1 - x0) * k / 12;
                int ey = y0 + (y1 - y0) * k / 12;
                line(g, cx, cy, ex, ey, 3, base);
            }
            line(g, x0, y0, x1, y1, 2, facets[i] ? 0xFFFFFFFF : darker(color, 0.35f));
            if (!facets[i]) {
                arc(g, cx, cy, r + 4, i * seg - facetWindow(), i * seg + facetWindow(), 3, GOLD);
            } else {
                float tw = Mth.sin(t * 0.25f + i * 1.7f);
                if (tw > 0.2f) {
                    int sx = cx + Math.round(Mth.cos(i * seg) * r * 0.6f);
                    int sy = cy + Math.round(Mth.sin(i * seg) * r * 0.6f);
                    star(g, sx, sy, 2 + Math.round(tw * 3), 0xFFFFFFFF);
                }
            }
        }
        disc(g, cx, cy, 14, lighter(color, 0.45f));
        float m = marker + markerSpeed * (t - ticks);
        int mx = cx + Math.round(Mth.cos(m) * (r + 6));
        int my = cy + Math.round(Mth.sin(m) * (r + 6));
        line(g, cx + Math.round(Mth.cos(m) * (r - 10)), cy + Math.round(Mth.sin(m) * (r - 10)), mx, my, 3, INK);
        g.fill(mx - 3, my - 3, mx + 4, my + 4, 0xFFFFF0B0);
        float left = Math.max(0f, limit() - t);
        g.fill(cx - 60, cy + 84, cx - 60 + Math.round(120f * left / limit()), cy + 87, 0xFF9A7A50);
    }

    /** An octagonal gem; the facets already cut are drawn as lighter wedges cut along their lines. */
    private void drawCut(GuiGraphics g, float t) {
        int cx = cx();
        int cy = cy();
        int r = 70;
        disc(g, cx, cy + 5, r + 10, 0x55000000);
        disc(g, cx, cy, r + 10, 0xFF4A3A2A);
        disc(g, cx, cy, r + 6, 0xFF6E5A42);
        for (int k = 0; k < 8; k++) {
            float a0 = k * Mth.TWO_PI / 8 + Mth.PI / 8;
            float a1 = a0 + Mth.TWO_PI / 8;
            int base = darker(color, 0.62f + 0.1f * (k % 3));
            for (int s2 = 0; s2 <= 10; s2++) {
                line(g, cx, cy, cx + Math.round(Mth.cos(a0) * r + (Mth.cos(a1) - Mth.cos(a0)) * r * s2 / 10f),
                    cy + Math.round(Mth.sin(a0) * r + (Mth.sin(a1) - Mth.sin(a0)) * r * s2 / 10f), 3, base);
            }
        }
        for (int i = 0; i < round; i++) {
            if (roundResult[i] <= 0) {
                continue;
            }
            float a = roundAngle[i];
            float nx = -Mth.sin(a);
            float ny = Mth.cos(a);
            int ox = cx + Math.round(nx * roundTarget[i] * r * 0.8f);
            int oy = cy + Math.round(ny * roundTarget[i] * r * 0.8f);
            line(g, ox - Math.round(Mth.cos(a) * r * 0.75f), oy - Math.round(Mth.sin(a) * r * 0.75f),
                ox + Math.round(Mth.cos(a) * r * 0.75f), oy + Math.round(Mth.sin(a) * r * 0.75f), 2,
                roundResult[i] == 2 ? 0xFFFFFFFF : lighter(color, 0.5f));
        }
        if (round < roundResult.length) {
            float a = roundAngle[round];
            float nx = -Mth.sin(a);
            float ny = Mth.cos(a);
            float len = r * 0.9f;
            int tx = cx + Math.round(nx * roundTarget[round] * r * 0.8f);
            int ty = cy + Math.round(ny * roundTarget[round] * r * 0.8f);
            float w = cutWindow() * r * 0.8f;
            for (float d = -w; d <= w; d += 1f) {
                int bx = tx + Math.round(nx * d);
                int by = ty + Math.round(ny * d);
                line(g, bx - Math.round(Mth.cos(a) * len), by - Math.round(Mth.sin(a) * len),
                    bx + Math.round(Mth.cos(a) * len), by + Math.round(Mth.sin(a) * len), 1, 0x33FFE080);
            }
            line(g, tx - Math.round(Mth.cos(a) * len), ty - Math.round(Mth.sin(a) * len),
                tx + Math.round(Mth.cos(a) * len), ty + Math.round(Mth.sin(a) * len), 1, GOLD);
            float sw = Mth.sin(swing + cutSpeed() * (t - ticks));
            int bx = cx + Math.round(nx * sw * r * 0.8f);
            int by = cy + Math.round(ny * sw * r * 0.8f);
            line(g, bx - Math.round(Mth.cos(a) * (len + 12)), by - Math.round(Mth.sin(a) * (len + 12)),
                bx + Math.round(Mth.cos(a) * (len + 12)), by + Math.round(Mth.sin(a) * (len + 12)), 3, 0xFFD8D8E0);
            line(g, bx - Math.round(Mth.cos(a) * (len + 12)), by - Math.round(Mth.sin(a) * (len + 12)),
                bx + Math.round(Mth.cos(a) * (len + 12)), by + Math.round(Mth.sin(a) * (len + 12)), 1, INK);
        }
        disc(g, cx, cy, 8, lighter(color, 0.6f));
    }

    /** A gem in a ring with four prongs; the one being bent leans in, with its gauge at the side. */
    private void drawSet(GuiGraphics g, float t) {
        int cx = cx() + 20;
        int cy = cy();
        disc(g, cx, cy + 60, 52, 0x40000000);
        ring(g, cx, cy + 58, 46, 8, 0xFFD4A63A);
        ring(g, cx, cy + 58, 40, 2, 0xFFF2D27A);
        disc(g, cx, cy, 34, darker(color, 0.55f));
        disc(g, cx, cy - 2, 28, color);
        g.fill(cx - 12, cy - 18, cx - 4, cy - 10, lighter(color, 0.6f));
        for (int i = 0; i < roundResult.length; i++) {
            float a = -Mth.HALF_PI + i * Mth.TWO_PI / roundResult.length + Mth.PI / roundResult.length;
            float b = i < round ? (roundResult[i] > 0 ? 1f : 0.4f) : i == round ? Mth.lerp(t - ticks, prevBend, bend) / Math.max(0.01f, roundTarget[i]) : 0f;
            b = Math.min(1.2f, b);
            float out = 54 - 20 * b;
            int x0 = cx + Math.round(Mth.cos(a) * 58);
            int y0 = cy + Math.round(Mth.sin(a) * 58);
            int x1 = cx + Math.round(Mth.cos(a) * out);
            int y1 = cy + Math.round(Mth.sin(a) * out);
            int c = i < round ? (roundResult[i] < 0 ? MISS : 0xFFF2D27A) : i == round ? 0xFFFFE9A0 : 0xFFB8902E;
            line(g, x0, y0, x1, y1, 5, c);
        }
        int gx = cx() - 100;
        int top = cy() - 74;
        int gh = 148;
        g.fill(gx - 3, top - 3, gx + 19, top + gh + 3, FRAME);
        g.fill(gx, top, gx + 16, top + gh, 0xFFD8CCB0);
        if (round < roundResult.length) {
            float tg = roundTarget[round];
            float w = setWindow();
            g.fill(gx, top + Math.round((1 - Math.min(1, tg + w)) * gh), gx + 16, top + Math.round((1 - (tg - w)) * gh), 0xFF9AE6A0);
            g.fill(gx, top + Math.round((1 - (tg + w / 3)) * gh), gx + 16, top + Math.round((1 - (tg - w / 3)) * gh), 0xFF5FC870);
            int hy = top + Math.round((1 - Mth.clamp(Mth.lerp(t - ticks, prevBend, bend), 0, 1)) * gh);
            g.fill(gx + 4, hy, gx + 12, top + gh, 0xFFC89A30);
            g.fill(gx - 6, hy - 1, gx + 22, hy + 2, INK);
        }
    }

    private float sharpHalf() {
        return 0.09f + start.ease() * 0.08f;
    }

    /** A turning grindstone and a blade on it, its angle gauge at the side; sparks fly while it grinds true. */
    private void drawSharpen(GuiGraphics g, float t) {
        int cx = cx() + 25;
        int cy = cy() + 20;
        int r = 55;
        disc(g, cx, cy + 4, r + 4, 0x55000000);
        disc(g, cx, cy, r + 4, 0xFF5A5650);
        disc(g, cx, cy, r, 0xFF8E8A82);
        float spin = t * 0.35f;
        for (int i = 0; i < 16; i++) {
            float a = spin + i * Mth.TWO_PI / 16;
            line(g, cx + Math.round(Mth.cos(a) * (r - 14)), cy + Math.round(Mth.sin(a) * (r - 14)),
                cx + Math.round(Mth.cos(a) * (r - 3)), cy + Math.round(Mth.sin(a) * (r - 3)), 1, 0xFF6E6A62);
        }
        disc(g, cx, cy, 8, 0xFF4A3A2A);
        // the blade rests on the top of the stone at the chosen angle
        float aim = liveAngle();
        float tilt = (aim - 0.5f) * 1.2f;
        int bx = cx;
        int by = cy - r - 2;
        int ex = bx - Math.round(Mth.cos(tilt) * 78);
        int ey = by - Math.round(Mth.sin(tilt) * 78);
        line(g, bx + 10, by, ex, ey, 5, 0xFFD8D8E0);
        line(g, bx + 10, by - 2, ex, ey - 2, 1, 0xFFF4F4FA);  // the bevel catches the light
        line(g, bx + 10, by + 2, ex, ey + 2, 1, 0xFF9A9AA4);
        int gx0 = ex - Math.round(Mth.cos(tilt) * 4);
        int gy0 = ey - Math.round(Mth.sin(tilt) * 4);
        line(g, gx0 + Math.round(Mth.sin(tilt) * 7), gy0 - Math.round(Mth.cos(tilt) * 7),
            gx0 - Math.round(Mth.sin(tilt) * 7), gy0 + Math.round(Mth.cos(tilt) * 7), 3, 0xFFB08A3A); // guard
        int hx = ex - Math.round(Mth.cos(tilt) * 22);
        int hy = ey - Math.round(Mth.sin(tilt) * 22);
        line(g, gx0, gy0, hx, hy, 6, 0xFF6B4423);
        line(g, gx0, gy0 - 2, hx, hy - 2, 1, 0xFF8E5E30);
        boolean grinding = held && Math.abs(aim - band(t)) <= sharpHalf();
        if (held) {
            // sparks fly off the stone in arcs and fade; true contact throws more and hotter ones
            int n = grinding ? 14 : 4;
            for (int i = 0; i < n; i++) {
                float life = ((t * 0.07f) + i * 0.6180339f) % 1f;
                float dir = 3.6f + (i * 0.37f % 1f) * 1.0f;   // out to the left, slightly up
                float v = 26 + (i * 0.53f % 1f) * 30;
                float px = bx + 6 + Mth.cos(dir) * v * life;
                float py = by + Mth.sin(dir) * v * life + 38 * life * life;
                int col = life < 0.35f ? 0xFFFFF4C0 : life < 0.7f ? (grinding ? GOLD : 0xFFB8B0A0) : 0xFFE06020;
                int a = Math.round(255 * (1 - life));
                int sx = Math.round(px);
                int sy = Math.round(py);
                g.fill(sx, sy, sx + 2, sy + 2, (a << 24) | (col & 0xFFFFFF));
            }
            if (grinding) {
                disc(g, bx + 8, by, 4, 0x88FFD080);
            }
        }
        int gx = cx() - 110;
        int top = cy() - 70;
        int gh = 140;
        g.fill(gx - 3, top - 3, gx + 19, top + gh + 3, FRAME);
        g.fill(gx, top, gx + 16, top + gh, 0xFFD8CCB0);
        float c = band(t);
        float w = sharpHalf();
        int yTop = top + Math.round((1 - Math.min(1, c + w)) * gh);
        int yBot = top + Math.round((1 - Math.max(0, c - w)) * gh);
        g.fill(gx, yTop, gx + 16, yBot, 0xFF9AE6A0);
        // Sweet inner golden core for crisp angle alignment feedback
        int cTop = top + Math.round((1 - Math.min(1, c + w * 0.42f)) * gh);
        int cBot = top + Math.round((1 - Math.max(0, c - w * 0.42f)) * gh);
        g.fill(gx + 2, cTop, gx + 14, cBot, 0xFFE8D068);
        int ay = top + Math.round((1 - aim) * gh);
        g.fill(gx - 6, ay - 1, gx + 22, ay + 2, grinding ? 0xFF3FA050 : INK);
        float share = ground / (float) Math.max(1, limit());
        int px0 = cx() - 60;
        int py = cy() + 78;
        g.fill(px0 - 1, py - 1, px0 + 121, py + 4, FRAME);
        g.fill(px0, py, px0 + 120, py + 3, 0xFF3A2E24);
        g.fill(px0, py, px0 + Math.round(120f * Math.min(1f, share / 0.65f)), py + 3, GOLD);
        // Star threshold ticks (★ / ★★ / ★★★) on the sharpening bar
        for (float mark : new float[] {0.25f / 0.65f, 0.45f / 0.65f, 0.99f}) {
            int tx = px0 + Math.round(120f * Mth.clamp(mark, 0f, 1f));
            g.fill(tx, py - 1, tx + 1, py + 4, 0xFFFFF4C8);
        }
        float left = Math.max(0f, limit() - t);
        g.fill(px0, cy() + 84, px0 + Math.round(120f * left / limit()), cy() + 87, 0xFF9A7A50);
    }

    private int runeX(int i) {
        return cx() + Math.round(Mth.cos(-Mth.HALF_PI + i * Mth.TWO_PI / order.length) * 72);
    }

    private int runeY(int i) {
        return cy() + Math.round(Mth.sin(-Mth.HALF_PI + i * Mth.TWO_PI / order.length) * 72);
    }

    private int runeAt(double mx, double my) {
        for (int i = 0; i < order.length; i++) {
            if (Math.abs(mx - runeX(i)) <= 14 && Math.abs(my - runeY(i)) <= 14) {
                return i;
            }
        }
        return -1;
    }

    private void drawRunes(GuiGraphics g, float t, int mouseX, int mouseY) {
        int cx = cx();
        int cy = cy();
        ring(g, cx, cy, 90, 2, 0xFF5A4A8A);
        ring(g, cx, cy, 72, 1, 0xFF7A6AAA);
        ring(g, cx, cy, 40, 2, 0xFF5A4A8A);
        for (int i = 0; i < order.length; i++) {
            for (int j = i + 1; j < order.length; j++) {
                if ((j - i) % order.length == 2 || order.length == 3) {
                    line(g, runeX(i), runeY(i), runeX(j), runeY(j), 1, 0x665A4A8A);
                }
            }
        }
        int lit = -1;
        float glow = 0f;
        if (ticks >= 20 && ticks < showEnds()) {
            int step = (ticks - 20) / (runeShow() + 4);
            if ((ticks - 20) % (runeShow() + 4) < runeShow() && step < order.length) {
                lit = order[step];
                float in = ((t - 20) % (runeShow() + 4)) / runeShow();
                glow = Mth.clamp(Mth.sin(Mth.clamp(in, 0f, 1f) * Mth.PI) * 1.4f, 0f, 1f);
            }
        }
        boolean[] done = new boolean[order.length];
        for (int k = 0; k < next; k++) {
            done[order[k]] = true;
        }
        for (int i = 0; i < order.length; i++) {
            int x = runeX(i);
            int y = runeY(i);
            boolean hover = ticks >= showEnds() && Math.abs(mouseX - x) <= 14 && Math.abs(mouseY - y) <= 14;
            int bg = i == lit ? 0xFFF0E4FF : done[i] ? 0xFFE8C860 : i == wrongRune && ticks - flashAt < 10 ? 0xFFE07060
                : hover ? 0xFFC8B8F0 : 0xFF6A3CC8;
            if (i == lit) {
                int halo = Math.round(4 + 6 * glow);
                g.fill(x - 13 - halo, y - 13 - halo, x + 14 + halo, y + 14 + halo, Math.round(0x70 * glow) << 24 | 0xA070FF);
            } else if (done[i]) {
                float pulse = 0.6f + 0.4f * Mth.sin(t * 0.2f + i);
                g.fill(x - 16, y - 16, x + 17, y + 17, Math.round(0x55 * pulse) << 24 | 0xE8C860);
            }
            g.fill(x - 13, y - 13, x + 14, y + 14, FRAME);
            g.fill(x - 11, y - 11, x + 12, y + 12, bg);
            int bits = glyphs[i][0];
            for (int p = 0; p < 25; p++) {
                if ((bits >> p & 1) != 0) {
                    int gx = x - 8 + (p % 5) * 3 + 1;
                    int gy = y - 8 + (p / 5) * 3 + 1;
                    g.fill(gx, gy, gx + 3, gy + 3, i == lit ? 0xFF6A3CC8 : 0xFF241040);
                }
            }
        }
        float spin = t * 0.04f;
        for (int i = 0; i < 6; i++) {
            float a = spin + i * Mth.TWO_PI / 6;
            g.fill(cx + Math.round(Mth.cos(a) * 20) - 1, cy + Math.round(Mth.sin(a) * 20) - 1,
                cx + Math.round(Mth.cos(a) * 20) + 2, cy + Math.round(Mth.sin(a) * 20) + 2, 0xFF9B6BFF);
        }
    }

    // ------------------------------------------------------------------ shapes

    // ------------------------------------------------------------------ rules card, words

    /** Before the game: what to do, what earns the stars, how hard this one is; a click starts it. */
    private void drawRules(GuiGraphics g, int x0, int y0, int w, int h, float t) {
        int k = start.kind();
        int y = y0 + 30;
        g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.rules.head"), cx(), y, 0xFF8A5A18);
        y += 16;
        for (int i = 1; i <= 3; i++) {
            String key = "screen.mod_template.craft.rules." + k + "." + i;
            for (var line : font.split(Component.translatable(key), w - 30)) {
                g.drawString(font, line, x0 + 15, y, INK, false);
                y += 10;
            }
            y += 4;
        }
        y += 4;
        g.fill(x0 + 15, y, x0 + w - 15, y + 1, 0xFFC8B48C);
        y += 7;
        for (int st = 3; st >= 1; st--) {
            for (int i = 0; i < 3; i++) {
                star(g, x0 + 20 + i * 8, y + 3, 3, i < st ? GOLD : 0xFFB8A888);
            }
            for (var line : font.split(Component.translatable("screen.mod_template.craft.goal." + k + "." + st), w - 60)) {
                g.drawString(font, line, x0 + 48, y, SOFT_INK, false);
                y += 10;
            }
            y += 2;
        }
        // how hard: the more steps and the narrower the window, the more pips
        int steps = Math.max(1, start.size());
        int pips = Mth.clamp(Math.round(steps / 2f + (0.5f - start.ease()) * 4) - 1, 1, 5);
        int dy = y0 + h - 40;
        g.drawString(font, Component.translatable("screen.mod_template.craft.difficulty"), x0 + 15, dy, SOFT_INK, false);
        int px = x0 + 15 + font.width(Component.translatable("screen.mod_template.craft.difficulty")) + 6;
        for (int i = 0; i < 5; i++) {
            g.fill(px + i * 9, dy, px + i * 9 + 7, dy + 7, i < pips ? (pips >= 4 ? MISS : 0xFFC88A30) : 0xFFD8CCB0);
        }
        int a = 160 + Math.round(95 * (0.5f + 0.5f * Mth.sin(t * 0.25f)));
        g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.rules.start"), cx(), y0 + h - 22,
            (a << 24) | 0x3A7A2A);
    }

    /** The words that pop up over the game and drift away. */
    private void drawPops(GuiGraphics g, int y0, float t) {
        for (Object[] p : pops) {
            float age = t - (int) p[2];
            if (age < 0 || age > 22) {
                continue;
            }
            int alpha = Mth.clamp(Math.round(255 * (1 - age / 22f)), 16, 255);
            int c = ((int) p[1] & 0xFFFFFF) | alpha << 24;
            int y = y0 + 28 - Math.round(age * 0.6f);
            g.pose().pushPose();
            float scale = age < 3 ? 1f + (3 - age) * 0.12f : 1f;
            g.pose().translate(cx(), y, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, (Component) p[0], 0, 0, c);
            g.pose().popPose();
        }
    }

    // ------------------------------------------------------------------ oil

    /** The piece as the client draws it: its own picture, or a plain plate when it has none. */
    private void buildOil() {
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(start.color());
        oilItem = new net.minecraft.world.item.ItemStack(item);
        var pic = com.example.mod_template.client.smith.ForgePixels.picture(item);
        if (pic != null) {
            oilW = pic.w();
            oilH = pic.h();
            oilColour = new int[oilW * oilH];
            for (int i = 0; i < oilColour.length; i++) {
                oilColour[i] = pic.solid(i % oilW, i / oilW) ? pic.argb()[i] & 0xFFFFFF : -1;
            }
        } else {
            // no flat picture (a model): a plate of the item's size, oiled over its icon
            oilW = 14;
            oilH = 14;
            oilColour = new int[oilW * oilH];
            for (int i = 0; i < oilColour.length; i++) {
                int x = i % oilW;
                int y = i / oilW;
                boolean corner = (x < 2 || x > 11) && (y < 2 || y > 11);
                oilColour[i] = corner ? -1 : 0x9A9AA2;
            }
        }
        oilPx = Math.max(2, 150 / Math.max(oilW, oilH));
        oilNeed = new float[oilColour.length];
        oilHave = new float[oilColour.length];
        for (int i = 0; i < oilColour.length; i++) {
            if (oilColour[i] < 0) {
                continue;
            }
            oilCells++;
            oilNeed[i] = 1f;
        }
        // specks of scale from the quench: little clusters that want rubbing twice over
        int specks = 3 + oilCells / 45;
        for (int k = 0; k < specks * 10 && specks > 0; k++) {
            int i = random.nextInt(oilColour.length);
            if (oilColour[i] < 0 || oilNeed[i] > 1f) {
                continue;
            }
            specks--;
            for (int d = 0; d < 4; d++) {
                int j = i + (d == 0 ? 0 : d == 1 ? 1 : d == 2 ? oilW : -1);
                if (j >= 0 && j < oilColour.length && oilColour[j] >= 0 && random.nextFloat() < (d == 0 ? 1f : 0.6f)) {
                    oilNeed[j] = 2.2f;
                }
            }
        }
    }

    private int oilLeft() {
        return cx() - 18 - oilW * oilPx / 2;
    }

    private int oilTop() {
        return cy() - 2 - oilH * oilPx / 2;
    }

    private int bottleX() {
        return cx() + 98;
    }

    private int bottleY() {
        return cy() + 30;
    }

    private boolean overBottle(double mx, double my) {
        return Math.abs(mx - bottleX()) <= 12 && my >= bottleY() - 22 && my <= bottleY() + 16;
    }

    /** How much of the piece is oiled through. */
    private float oilShare() {
        if (oilCells == 0) {
            return 1f;
        }
        float sum = 0;
        for (int i = 0; i < oilNeed.length; i++) {
            if (oilNeed[i] > 0) {
                sum += Math.min(1f, oilHave[i] / oilNeed[i]);
            }
        }
        return sum / oilCells;
    }

    /** The rag rubs where it goes: the more it moves the more it spreads, the drier it is the less. */
    private void tickOil() {
        float before = oilShare();
        if (held && lastMouseX >= 0) {
            double moved = rubX < 0 ? 0 : Math.hypot(lastMouseX - rubX, lastMouseY - rubY);
            rubX = lastMouseX;
            rubY = lastMouseY;
            float wet = rag <= 0f ? 0f : rag < 0.15f ? rag / 0.15f : 1f;
            float motion = (float) Math.min(1.0, 0.3 + moved / 6.0);
            float radius = Math.max(1.3f, 13f / oilPx);
            float gx = (float) ((lastMouseX - oilLeft()) / oilPx);
            float gy = (float) ((lastMouseY - oilTop()) / oilPx);
            float spent = 0;
            boolean onPiece = false;
            for (int y = (int) Math.floor(gy - radius); y <= Math.ceil(gy + radius); y++) {
                for (int x = (int) Math.floor(gx - radius); x <= Math.ceil(gx + radius); x++) {
                    if (x < 0 || y < 0 || x >= oilW || y >= oilH) {
                        continue;
                    }
                    int i = y * oilW + x;
                    float d = (float) Math.hypot(x + 0.5f - gx, y + 0.5f - gy);
                    if (oilNeed[i] <= 0 || d > radius) {
                        continue;
                    }
                    onPiece = true;
                    float add = 0.34f * wet * motion * (1f - 0.5f * d / radius);
                    float room = Math.max(0f, oilNeed[i] - oilHave[i]);
                    oilHave[i] += add;
                    spent += Math.min(add, room) + 0.1f * Math.max(0f, add - room); // rubbing a done patch wastes a little
                }
            }
            // a full rag oils about two thirds of the piece before it wants dipping
            float budget = 0f;
            for (float n : oilNeed) {
                budget += n;
            }
            rag = Math.max(0f, rag - spent / Math.max(1f, budget * 0.62f));
            if (onPiece && ticks % 4 == 0 && wet > 0) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvents.WOOL_STEP, 1.08f + random.nextFloat() * 0.22f, 0.36f));
                if (ticks % 8 == 0) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                        SoundEvents.HONEY_BLOCK_SLIDE, 1.05f + random.nextFloat() * 0.15f, 0.16f));
                }
            }
            if (onPiece && wet > 0.5f && random.nextFloat() < 0.18f) {
                drips.add(new float[] {(float) lastMouseX + (random.nextFloat() - 0.5f) * 10, (float) lastMouseY + 4, ticks});
            }
            if (rag <= 0f && !ragDryCued) {
                ragDryCued = true;
                flash(false, "dry");
                sound(SoundEvents.WOOL_PLACE, 0.8f);
            }
        } else {
            rubX = -1;
        }
        drips.removeIf(d -> ticks - d[2] > 16);
        float after = oilShare();
        // the way there, told: half, nearly all
        if (oilCued == 0 && after >= 0.5f) {
            oilCued = 1;
            flash(true, "half");
        } else if (oilCued == 1 && after >= 0.85f) {
            oilCued = 2;
            flash(true, "good");
        } else if (oilCued == 2 && after >= 0.999f && before < 0.999f) {
            oilCued = 3;
            flash(true, "perfect");
        }
    }

    private void drawOil(GuiGraphics g, float t, int mouseX, int mouseY) {
        int left = oilLeft();
        int top = oilTop();
        int px = oilPx;
        boolean plain = oilColour.length > 0 && com.example.mod_template.client.smith.ForgePixels.picture(oilItem.getItem()) == null;
        // the piece lies on a dark cloth
        int pad = 8;
        g.fill(left - pad, top - pad, left + oilW * px + pad, top + oilH * px + pad, 0xFF3A3028);
        g.fill(left - pad + 2, top - pad + 2, left + oilW * px + pad - 2, top + oilH * px + pad - 2, 0xFF4A3E32);
        if (plain) {
            g.pose().pushPose();
            g.pose().translate(left + oilW * px / 2f - 8 * px * oilW / 16f, top + oilH * px / 2f - 8 * px * oilH / 16f, 0);
            g.pose().scale(px * oilW / 16f, px * oilH / 16f, 1);
            g.renderItem(oilItem, 0, 0);
            g.pose().popPose();
        }
        // the gloss: a band of light that sweeps over the oiled metal
        float sweep = (t * 0.018f) % 1.8f - 0.4f;
        for (int i = 0; i < oilColour.length; i++) {
            if (oilColour[i] < 0) {
                continue;
            }
            int x = i % oilW;
            int y = i / oilW;
            float k = Math.min(1f, oilHave[i] / oilNeed[i]);
            int own = plain ? 0x9A9AA2 : oilColour[i];
            int dull = shade(mix(own, 0x6E6A62, 0.62f), 0.6f); // dry metal: matte and grey
            int c = mix(dull, own, k);
            if (oilNeed[i] > 1f) {
                // scale: a dark crust that thins as it is rubbed
                float crust = Math.max(0f, 1f - oilHave[i] / (oilNeed[i] - 0.6f));
                c = mix(c, 0x2A221C, 0.75f * crust);
            }
            if (k > 0f && k < 1f) {
                c = mix(c, 0xE8B040, 0.22f * (1f - k)); // freshly wet, amber
            }
            if (k >= 1f) {
                float u = (x + y) / (float) (oilW + oilH);
                float band = 1f - Math.min(1f, Math.abs(u - sweep) / 0.07f);
                c = mix(c, 0xFFFFFF, 0.5f * band);
                boolean rim = (x == 0 || oilColour[i - 1] < 0) || (y == 0 || oilColour[i - oilW] < 0);
                if (rim) {
                    c = mix(c, 0xFFFFFF, 0.18f);
                }
            }
            int alpha = plain ? Math.round(255 * (1f - k) * 0.7f) : 255;
            if (plain && k >= 1f) {
                float u = (x + y) / (float) (oilW + oilH);
                float band = 1f - Math.min(1f, Math.abs(u - sweep) / 0.07f);
                alpha = Math.round(130 * band);
                c = 0xFFFFFF;
            }
            if (alpha > 0) {
                g.fill(left + x * px, top + y * px, left + (x + 1) * px, top + (y + 1) * px, (alpha << 24) | (c & 0xFFFFFF));
            }
        }
        // drops off the rag
        for (float[] d : drips) {
            float age = t - d[2];
            int dy = Math.round(age * age * 0.12f);
            int a = Math.round(220 * (1 - age / 16f));
            if (a > 0) {
                g.fill(Math.round(d[0]), Math.round(d[1]) + dy, Math.round(d[0]) + 2, Math.round(d[1]) + dy + 3, (a << 24) | 0xD89A28);
            }
        }
        // the bottle: its oil sinks as the game goes; pressed, the rag drinks
        int bx = bottleX();
        int by = bottleY();
        boolean hover = overBottle(mouseX, mouseY);
        g.fill(bx - 9, by - 12, bx + 10, by + 14, hover ? 0xFF9FC8CC : 0xFF5A7A80);
        g.fill(bx - 7, by - 10, bx + 8, by + 12, 0xFF8AB4BA);
        float level = Math.max(0.15f, 1f - ticks / (float) Math.max(1, limit()) * 0.6f);
        int oilTopY = by + 12 - Math.round(22 * level);
        g.fill(bx - 7, oilTopY, bx + 8, by + 12, 0xFFD08A24);
        g.fill(bx - 5, oilTopY + 1, bx - 3, by + 9, 0xFFF4C860);
        g.fill(bx - 3, by - 20, bx + 4, by - 12, 0xFF8AB4BA);
        g.fill(bx - 4, by - 24, bx + 5, by - 19, 0xFF7A4E2A);
        if (hover) {
            ring(g, bx, by, 18, 1, 0xFFFFC83C);
        } else if (rag < 0.15f && doneAt < 0) {
            int pulseR = 16 + Math.round(3 * (0.5f + 0.5f * Mth.sin(t * 0.4f)));
            ring(g, bx, by, pulseR, 2, ticks / 5 % 2 == 0 ? 0xFFFFD858 : 0xFFFF8830);
        }
        // the rag's oil, beside the bottle
        g.fill(bx - 9, by + 20, bx + 10, by + 24, 0xFF302820);
        g.fill(bx - 9, by + 20, bx - 9 + Math.round(19 * rag), by + 24, rag < 0.15f ? (ticks / 4 % 2 == 0 ? MISS : 0xFF902018) : 0xFFE8B040);
        // the rag under the mouse: a pale cloth, stained as deep as it is wet
        if (doneAt < 0 && !hover && mouseX > 0) {
            int r = Math.max(5, Math.round(Math.max(1.3f, 13f / px) * px));
            ring(g, mouseX, mouseY, r, 1, held ? 0xCCFFE8B0 : 0x88FFF4D8);
            int cloth = mix(0xD8CCB0, 0xC08A30, rag);
            g.fill(mouseX - 4, mouseY - 3, mouseX + 5, mouseY + 4, 0xFF000000 | cloth);
            g.fill(mouseX - 4, mouseY - 3, mouseX + 5, mouseY - 2, 0xFFF0E6D0);
        }
        // how much is oiled (gold, with ★ / ★★ / ★★★ threshold ticks) and the time left
        float share = oilShare();
        int ox0 = cx() - 60;
        int oy = cy() + 78;
        g.fill(ox0 - 1, oy - 1, ox0 + 121, oy + 4, FRAME);
        g.fill(ox0, oy, ox0 + 120, oy + 3, 0xFF3A2E24);
        g.fill(ox0, oy, ox0 + Math.round(120f * share), oy + 3, GOLD);
        for (float mark : new float[] {0.50f, 0.78f, 0.96f}) {
            int tx = ox0 + Math.round(120f * mark);
            g.fill(tx, oy - 1, tx + 1, oy + 4, 0xFFFFF4C8);
        }
        float tl = Math.max(0f, limit() - t);
        g.fill(ox0, cy() + 84, ox0 + Math.round(120f * tl / limit()), cy() + 87, 0xFF9A7A50);
    }

    private static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0f, 1f);
        int r = Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int gg = Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bb = Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (gg << 8) | bb;
    }

    private static int shade(int c, float k) {
        return (Math.round(((c >> 16) & 255) * k) << 16) | (Math.round(((c >> 8) & 255) * k) << 8) | Math.round((c & 255) * k);
    }

    // ------------------------------------------------------------------ engrave drawing

    private void drawEngrave(GuiGraphics g, float t, float partial) {
        int cx = cx();
        int cy = engraveY();
        // the plate: a polished metal slab with a bevel
        int pw = 112;
        int ph = 66 + 4 * strokes.length;
        g.fill(cx - pw - 3, cy - ph - 3, cx + pw + 3, cy + ph + 3, 0xFF5A4A30);
        g.fill(cx - pw, cy - ph, cx + pw, cy + ph, 0xFFB8AE98);
        g.fill(cx - pw, cy - ph, cx + pw, cy - ph + 2, 0xFFE0D8C4);
        g.fill(cx - pw, cy + ph - 2, cx + pw, cy + ph, 0xFF8A806A);
        // strokes already engraved, as ink; the current one as the guide; the rest faint
        for (int i = 0; i < strokes.length; i++) {
            int c = i < round ? (roundResult[i] > 0 ? darker(color, 0.6f) : 0xFF9A7A70) : i == round ? 0xFF6E6656 : 0x30605848;
            int thick = i == round ? 3 : 2;
            for (int k = 1; k < strokes[i].length; k++) {
                if (i == round && k % 2 == 0) {
                    continue;                   // the guide is dotted: it is to be followed, not yet cut
                }
                line(g, cx + Math.round(strokes[i][k - 1][0]), cy + Math.round(strokes[i][k - 1][1]),
                    cx + Math.round(strokes[i][k][0]), cy + Math.round(strokes[i][k][1]), thick, c);
            }
        }
        // the player's graver line in this stroke: gold when fine, ink when near, crisp white scratch when off-line
        boolean offLineNow = false;
        for (int[] p : trail) {
            if (p[3] != round) {
                continue;
            }
            int c = p[2] == 2 ? GOLD : p[2] == 1 ? lighter(color, 0.2f) : 0xFFF2F2F2;
            g.fill(cx + p[0] - 1, cy + p[1] - 1, cx + p[0] + 2, cy + p[1] + 2, c);
            offLineNow = (p[2] == 0);
        }
        if (round < strokes.length) {
            boolean waiting = ticks < pauseUntil || !engraveArmed;
            float d = waiting ? 0 : Mth.lerp(partial, prevBead, bead);
            float[] at = along(round, d);
            int bx = cx + Math.round(at[0]);
            int by = cy + Math.round(at[1]);
            int tol = Math.round(engraveTol());
            ring(g, bx, by, tol, 1, waiting ? 0x90FFFFFF : 0x80FFF0B0);
            ring(g, bx, by, Math.max(2, tol / 2), 1, 0xA0FFC83C);
            float pulse = 0.5f + 0.5f * Mth.sin(t * 0.6f);
            disc(g, bx, by, 3 + Math.round(pulse), lighter(color, 0.5f));
            disc(g, bx, by, 2, 0xFFFFFFFF);
            if (waiting) {
                // where the stroke goes: a small arrow along its first steps
                float[] ahead = along(round, 18);
                line(g, bx, by, cx + Math.round(ahead[0]), cy + Math.round(ahead[1]), 1, 0xFF3A7A2A);
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.engrave.ready"), cx, cy + ph + 6, 0xFF3A7A2A);
            } else if (!held) {
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.engrave.hold"), cx, cy + ph + 6, MISS);
            } else if (offLineNow) {
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.engrave.return_line"), cx, cy + ph + 6, 0xFFF2F2F2);
            }
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int thick, int c) {
        int ri = Math.max(0, r - thick);
        for (int dy = -r; dy <= r; dy++) {
            int dxo = (int) Math.sqrt(r * r - dy * dy);
            int dxi = Math.abs(dy) < ri ? (int) Math.sqrt(ri * ri - dy * dy) : -1;
            if (dxi < 0) {
                g.fill(cx - dxo, cy + dy, cx + dxo + 1, cy + dy + 1, c);
            } else {
                g.fill(cx - dxo, cy + dy, cx - dxi, cy + dy + 1, c);
                g.fill(cx + dxi + 1, cy + dy, cx + dxo + 1, cy + dy + 1, c);
            }
        }
    }

    private static void arc(GuiGraphics g, int cx, int cy, int r, float a0, float a1, int thick, int c) {
        int steps = Math.max(8, Math.round((a1 - a0) * r));
        for (int i = 0; i <= steps; i++) {
            float a = a0 + (a1 - a0) * i / steps;
            int x = cx + Math.round(Mth.cos(a) * r);
            int y = cy + Math.round(Mth.sin(a) * r);
            g.fill(x - thick / 2, y - thick / 2, x + (thick + 1) / 2 + 1, y + (thick + 1) / 2 + 1, c);
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int thick, int c) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / Math.max(1, steps);
            int y = y0 + (y1 - y0) * i / Math.max(1, steps);
            g.fill(x - thick / 2, y - thick / 2, x + (thick + 1) / 2, y + (thick + 1) / 2, c);
        }
    }

    private static int darker(int c, float k) {
        int r = Math.round(((c >> 16) & 0xFF) * k);
        int gg = Math.round(((c >> 8) & 0xFF) * k);
        int b = Math.round((c & 0xFF) * k);
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }

    private static int lighter(int c, float k) {
        int r = ((c >> 16) & 0xFF);
        int gg = ((c >> 8) & 0xFF);
        int b = (c & 0xFF);
        r += Math.round((255 - r) * k);
        gg += Math.round((255 - gg) * k);
        b += Math.round((255 - b) * k);
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }
}

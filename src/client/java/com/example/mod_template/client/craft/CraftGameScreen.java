package com.example.mod_template.client.craft;

import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.craft.play.Play;
import com.example.mod_template.craft.play.TablePlay;
import com.example.mod_template.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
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
    /** The game itself; the server plays it over from the same start and the moves this window sends. */
    private final TablePlay play;
    private final int color;
    private int ticks;
    private int doneAt = -1;
    private boolean sent;
    private double pointerX = -1;
    private double pointerY = -1;
    private int aimedX = Integer.MIN_VALUE;
    private int aimedY = Integer.MIN_VALUE;
    private boolean spaceDown;
    private int flashAt = -100;
    private boolean flashGood;
    private final List<int[]> trail = new ArrayList<>();

    // the rules card before the game, the words that pop up, the streak of good moves
    private boolean intro = true;
    private int introTicks;
    private final List<Object[]> pops = new ArrayList<>();
    private int streak;
    private int bestStreak;
    private final int[][] glyphs;

    public CraftGameScreen(CraftGame.Start start) {
        super(Component.translatable("screen.mod_template.craft.game." + start.kind()));
        this.start = start;
        this.color = 0xFF000000 | start.color();
        this.play = (TablePlay) Play.of(start.kind(), false, start.seed(), start.size(), start.ease());
        this.play.ear = new Play.Ear() {
            @Override
            public void word(boolean good, String word) {
                flash(good, word);
            }

            @Override
            public void cue(String sound, float pitch) {
                sound(sound, pitch);
            }
        };
        Random random = new Random(start.seed());
        this.glyphs = new int[play.order.length][];
        for (int i = 0; i < glyphs.length; i++) {
            glyphs[i] = new int[]{random.nextInt(1 << 25) | 0x0421084 | 0x1000000};
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int engraveY() {
        return cy() - 4;
    }

    @Override
    public void tick() {
        pops.removeIf(p -> ticks + 1 - (int) p[2] > 22);
        if (intro) {
            introTicks++; // the rules card waits for a click: no timer runs while the player reads
            return;
        }
        ticks++;
        if (doneAt >= 0) {
            play.prevHeat = play.heat;
            play.prevBend = play.bend;
            play.prevBead = play.bead;
            if (ticks - doneAt > 30) {
                onClose();
            }
            return;
        }
        if (start.kind() == CraftGame.ENGRAVE) {
            aim();
        }
        play.tick();
        if (play.touch >= 0 && play.round < play.strokes.length) {
            trail.add(new int[]{(int) Math.round(pointerX - cx()), (int) Math.round(pointerY - engraveY()), play.touch, play.round});
        }
        endIfOver();
    }

    /** Tells the game where the graver is, when it has moved. */
    private void aim() {
        int x = (int) Math.round((pointerX - cx()) * 8);
        int y = (int) Math.round((pointerY - engraveY()) * 8);
        if (pointerX >= 0 && (x != aimedX || y != aimedY)) {
            aimedX = x;
            aimedY = y;
            play.input(Play.AIM, x, y);
        }
    }

    private void endIfOver() {
        if (doneAt >= 0 || !play.over()) {
            return;
        }
        doneAt = ticks;
        send(CraftGame.Result.of(start.token(), play));
        boolean won = play.grade >= 2;
        sound(!won ? "craft.failed" : start.kind() == CraftGame.SET ? "forge.done" : "craft.done", won ? 1.5f : 1.15f);
    }

    private void send(CraftGame.Result result) {
        if (!sent) {
            sent = true;
            ClientPlayNetworking.send(result);
        }
    }

    @Override
    public void onClose() {
        // closed on the rules card: not played, nothing is spent
        send(intro ? CraftGame.Result.closed(start.token()) : CraftGame.Result.of(start.token(), play));
        super.onClose();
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

    private static void sound(String id, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get(id), pitch, 0.7f));
    }

    // ------------------------------------------------------------------ input

    private void press(double mx, double my) {
        if (intro) {
            intro = false;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
            return;
        }
        if (doneAt >= 0) {
            return;
        }
        if (start.kind() == CraftGame.RUNES) {
            int rune = play.ticks < play.showEnds() ? -1 : runeAt(mx, my);
            if (rune >= 0) {
                play.input(Play.PICK, rune, 0);
            }
        } else {
            play.input(Play.PRESS);
        }
        endIfOver();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        press(mx, my);
        return true;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        pointerX = mx;
        pointerY = my;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        play.hold(false);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            if (!spaceDown) {
                spaceDown = true;
                press(-1, -1);
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            spaceDown = false;
            play.hold(false);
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
            case CraftGame.CUT -> drawCut(g, t);
            case CraftGame.SET -> drawSet(g, t);
            default -> drawRunes(g, t, mouseX, mouseY);
        }
        String hintKey = "screen.mod_template.craft.hint." + start.kind();
        if (start.kind() == CraftGame.RUNES && ticks < play.showEnds()) {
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
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.grade." + play.grade), cx(), cy() - 8,
                    play.grade >= 2 ? GOLD : play.grade == 1 ? 0xFFE2DFD8 : 0xFFE07060);
                // the grade as stars: each pops in after the last
                for (int i = 0; i < 3; i++) {
                    float pop = Mth.clamp((t - doneAt - 6 - i * 3) / 4f, 0f, 1f);
                    int sx = cx() - 14 + i * 14;
                    int sy = cy() + 7;
                    int r = Math.round(4 * pop);
                    if (r > 0) {
                        star(g, sx, sy, r, i < play.grade ? GOLD : 0xFF5A4A38);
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
            case CraftGame.GRIND -> play.pulses.length;
            case CraftGame.RUNES -> 3;
            case CraftGame.CUT, CraftGame.SET, CraftGame.ENGRAVE -> play.roundResult.length;
            default -> 0;
        };
        for (int i = 0; i < n; i++) {
            int x = right - (n - i) * 8;
            int c;
            if (start.kind() == CraftGame.RUNES) {
                c = i < play.misses ? MISS : GOLD;
            } else if (start.kind() == CraftGame.CUT || start.kind() == CraftGame.SET || start.kind() == CraftGame.ENGRAVE) {
                c = play.roundResult[i] == 2 ? GOLD : play.roundResult[i] == 1 ? HIT : play.roundResult[i] < 0 ? MISS : 0xFFB8A888;
            } else if (start.kind() == CraftGame.GRIND) {
                c = play.taken[i] > 0 ? HIT : play.taken[i] < 0 ? MISS : 0xFFB8A888;
            } else {
                c = i < play.hits ? HIT : i < play.hits + play.misses ? MISS : 0xFFB8A888;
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
        float a = (play.ladle + play.speed * (t - ticks));
        for (int i = 0; i < 14; i++) {
            float sa = a * 0.6f + i * 0.9f;
            float sr = (r - 16) * (0.25f + 0.05f * i);
            int bx = cx + Math.round(Mth.cos(sa) * sr);
            int by = cy + Math.round(Mth.sin(sa) * sr);
            g.fill(bx - 1, by - 1, bx + 2, by + 2, lighter(color, 0.35f));
        }
        arc(g, cx, cy, r + 1, play.zone - play.stirZone(), play.zone + play.stirZone(), 5, GOLD);
        arc(g, cx, cy, r + 5, play.zone - play.stirZone(), play.zone + play.stirZone(), 1, 0xFFFFF0B0);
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
        int ground = play.hits;
        for (int i = 0; i < 70; i++) {
            float a = pile.nextFloat() * Mth.TWO_PI;
            float d = pile.nextFloat() * (r - 20);
            int px = cx + Math.round(Mth.cos(a) * d);
            int py = cy + Math.round(Mth.sin(a) * d);
            int c = i < ground * 9 ? lighter(color, 0.25f) : darker(color, 0.75f + pile.nextFloat() * 0.25f);
            int s = i < ground * 9 ? 2 : 3;
            g.fill(px - s, py - s, px + s, py + s, c);
        }
        for (int i = 0; i < play.pulses.length; i++) {
            int px = cx + Math.round(play.pulses[i][0] * r);
            int py = cy + Math.round(play.pulses[i][1] * r);
            float until = play.pulseAt(i) - t;
            if (play.taken[i] != 0) {
                if (t - play.pulseAt(i) < 10) {
                    ring(g, px, py, 10 + Math.round((t - play.pulseAt(i)) * 2), 2, play.taken[i] > 0 ? 0xAAFFE080 : 0xAAE04040);
                }
                continue;
            }
            if (until > 26 || until < -play.pulseWindow()) {
                continue;
            }
            ring(g, px, py, 9, 2, 0xFFFFF0B0);
            int rr = 9 + Math.max(0, Math.round(until * 1.1f));
            ring(g, px, py, rr, 2, Math.abs(until) <= play.pulseWindow() ? GOLD : 0xFFE8DCC0);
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
        float c = play.band(t);
        float w = play.bandHalf();
        float hot = Mth.lerp(t - ticks, play.prevHeat, play.heat);
        int b0 = top + Math.round((1 - Mth.clamp(c + w, 0, 1)) * bh);
        int b1 = top + Math.round((1 - Mth.clamp(c - w, 0, 1)) * bh);
        g.fill(bx, b0, bx + 16, b1, 0xFF9AE6A0);
        int hy = top + Math.round((1 - hot) * bh);
        g.fill(bx + 4, hy, bx + 12, top + bh, Math.abs(hot - c) <= w ? 0xFF3FA050 : 0xFFD04030);
        g.fill(bx - 6, hy - 1, bx + 22, hy + 2, INK);
        int fx = cx - 20;
        int fy = cy + 30;
        int flame = play.held ? 11 + Math.round(2 * Mth.sin(t * 1.3f) + Mth.sin(t * 2.9f)) : 4 + Math.round(Mth.sin(t * 0.4f));
        g.fill(fx - 10, fy + 34 - flame, fx + 10, fy + 34, play.held ? 0xFFFF8A20 : 0xFF904020);
        g.fill(fx - 5, fy + 34 - flame - 4, fx + 5, fy + 34, play.held ? 0xFFFFD050 : 0xFFA05030);
        disc(g, fx, fy, 30, 0xFFB06A30);
        disc(g, fx, fy, 26, 0xFFD08A48);
        disc(g, fx, fy + 4, 20, color);
        line(g, fx, fy - 26, fx + 70, fy - 60, 5, 0xFFB06A30);
        line(g, fx + 70, fy - 60, fx + 90, fy - 20, 4, 0xFFB06A30);
        int ry = fy + 10;
        int rx = fx + 95;
        g.fill(rx - 20, ry - 30, rx + 20, ry + 30, 0x88FFFFFF);
        float share = play.inBand / (float) Math.max(1, play.limit());
        int fill = Math.round(share * 58);
        g.fill(rx - 19, ry + 29 - fill, rx + 19, ry + 29, color);
        float drip = t % 12f;
        if (Math.abs(hot - c) <= w && drip < 8f) {
            int dy = Math.round(drip * drip * 0.75f); // a drop falls faster as it goes
            g.fill(rx - 2, ry - 30 + dy, rx + 2, ry - 26 + dy, color);
        }
        float left = Math.max(0f, play.limit() - t);
        g.fill(cx - 60, cy + 82, cx - 60 + Math.round(120f * left / play.limit()), cy + 85, 0xFF9A7A50);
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
        for (int i = 0; i < play.round; i++) {
            if (play.roundResult[i] <= 0) {
                continue;
            }
            float a = play.roundAngle[i];
            float nx = -Mth.sin(a);
            float ny = Mth.cos(a);
            int ox = cx + Math.round(nx * play.roundTarget[i] * r * 0.8f);
            int oy = cy + Math.round(ny * play.roundTarget[i] * r * 0.8f);
            line(g, ox - Math.round(Mth.cos(a) * r * 0.75f), oy - Math.round(Mth.sin(a) * r * 0.75f),
                ox + Math.round(Mth.cos(a) * r * 0.75f), oy + Math.round(Mth.sin(a) * r * 0.75f), 2,
                play.roundResult[i] == 2 ? 0xFFFFFFFF : lighter(color, 0.5f));
        }
        if (play.round < play.roundResult.length) {
            float a = play.roundAngle[play.round];
            float nx = -Mth.sin(a);
            float ny = Mth.cos(a);
            float len = r * 0.9f;
            int tx = cx + Math.round(nx * play.roundTarget[play.round] * r * 0.8f);
            int ty = cy + Math.round(ny * play.roundTarget[play.round] * r * 0.8f);
            float w = play.cutWindow() * r * 0.8f;
            for (float d = -w; d <= w; d += 1f) {
                int bx = tx + Math.round(nx * d);
                int by = ty + Math.round(ny * d);
                line(g, bx - Math.round(Mth.cos(a) * len), by - Math.round(Mth.sin(a) * len),
                    bx + Math.round(Mth.cos(a) * len), by + Math.round(Mth.sin(a) * len), 1, 0x33FFE080);
            }
            line(g, tx - Math.round(Mth.cos(a) * len), ty - Math.round(Mth.sin(a) * len),
                tx + Math.round(Mth.cos(a) * len), ty + Math.round(Mth.sin(a) * len), 1, GOLD);
            float sw = Mth.sin(play.swing + play.cutSpeed() * (t - ticks));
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
        for (int i = 0; i < play.roundResult.length; i++) {
            float a = -Mth.HALF_PI + i * Mth.TWO_PI / play.roundResult.length + Mth.PI / play.roundResult.length;
            float b = i < play.round ? (play.roundResult[i] > 0 ? 1f : 0.4f) : i == play.round ? Mth.lerp(t - ticks, play.prevBend, play.bend) / Math.max(0.01f, play.roundTarget[i]) : 0f;
            b = Math.min(1.2f, b);
            float out = 54 - 20 * b;
            int x0 = cx + Math.round(Mth.cos(a) * 58);
            int y0 = cy + Math.round(Mth.sin(a) * 58);
            int x1 = cx + Math.round(Mth.cos(a) * out);
            int y1 = cy + Math.round(Mth.sin(a) * out);
            int c = i < play.round ? (play.roundResult[i] < 0 ? MISS : 0xFFF2D27A) : i == play.round ? 0xFFFFE9A0 : 0xFFB8902E;
            line(g, x0, y0, x1, y1, 5, c);
        }
        int gx = cx() - 100;
        int top = cy() - 74;
        int gh = 148;
        g.fill(gx - 3, top - 3, gx + 19, top + gh + 3, FRAME);
        g.fill(gx, top, gx + 16, top + gh, 0xFFD8CCB0);
        if (play.round < play.roundResult.length) {
            float tg = play.roundTarget[play.round];
            float w = play.setWindow();
            g.fill(gx, top + Math.round((1 - Math.min(1, tg + w)) * gh), gx + 16, top + Math.round((1 - (tg - w)) * gh), 0xFF9AE6A0);
            g.fill(gx, top + Math.round((1 - (tg + w / 3)) * gh), gx + 16, top + Math.round((1 - (tg - w / 3)) * gh), 0xFF5FC870);
            int hy = top + Math.round((1 - Mth.clamp(Mth.lerp(t - ticks, play.prevBend, play.bend), 0, 1)) * gh);
            g.fill(gx + 4, hy, gx + 12, top + gh, 0xFFC89A30);
            g.fill(gx - 6, hy - 1, gx + 22, hy + 2, INK);
        }
    }

    private int runeX(int i) {
        return cx() + Math.round(Mth.cos(-Mth.HALF_PI + i * Mth.TWO_PI / play.order.length) * 72);
    }

    private int runeY(int i) {
        return cy() + Math.round(Mth.sin(-Mth.HALF_PI + i * Mth.TWO_PI / play.order.length) * 72);
    }

    private int runeAt(double mx, double my) {
        for (int i = 0; i < play.order.length; i++) {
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
        for (int i = 0; i < play.order.length; i++) {
            for (int j = i + 1; j < play.order.length; j++) {
                if ((j - i) % play.order.length == 2 || play.order.length == 3) {
                    line(g, runeX(i), runeY(i), runeX(j), runeY(j), 1, 0x665A4A8A);
                }
            }
        }
        int lit = -1;
        float glow = 0f;
        if (ticks >= 20 && ticks < play.showEnds()) {
            int step = (ticks - 20) / (play.runeShow() + 4);
            if ((ticks - 20) % (play.runeShow() + 4) < play.runeShow() && step < play.order.length) {
                lit = play.order[step];
                float in = ((t - 20) % (play.runeShow() + 4)) / play.runeShow();
                glow = Mth.clamp(Mth.sin(Mth.clamp(in, 0f, 1f) * Mth.PI) * 1.4f, 0f, 1f);
            }
        }
        boolean[] done = new boolean[play.order.length];
        for (int k = 0; k < play.next; k++) {
            done[play.order[k]] = true;
        }
        for (int i = 0; i < play.order.length; i++) {
            int x = runeX(i);
            int y = runeY(i);
            boolean hover = ticks >= play.showEnds() && Math.abs(mouseX - x) <= 14 && Math.abs(mouseY - y) <= 14;
            int bg = i == lit ? 0xFFF0E4FF : done[i] ? 0xFFE8C860 : i == play.wrongRune && ticks - flashAt < 10 ? 0xFFE07060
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

    // ------------------------------------------------------------------ engrave drawing

    private void drawEngrave(GuiGraphics g, float t, float partial) {
        int cx = cx();
        int cy = engraveY();
        // the plate: a polished metal slab with a bevel
        int pw = 112;
        int ph = 66 + 4 * play.strokes.length;
        g.fill(cx - pw - 3, cy - ph - 3, cx + pw + 3, cy + ph + 3, 0xFF5A4A30);
        g.fill(cx - pw, cy - ph, cx + pw, cy + ph, 0xFFB8AE98);
        g.fill(cx - pw, cy - ph, cx + pw, cy - ph + 2, 0xFFE0D8C4);
        g.fill(cx - pw, cy + ph - 2, cx + pw, cy + ph, 0xFF8A806A);
        // strokes already engraved, as ink; the current one as the guide; the rest faint
        for (int i = 0; i < play.strokes.length; i++) {
            int c = i < play.round ? (play.roundResult[i] > 0 ? darker(color, 0.6f) : 0xFF9A7A70) : i == play.round ? 0xFF6E6656 : 0x30605848;
            int thick = i == play.round ? 3 : 2;
            for (int k = 1; k < play.strokes[i].length; k++) {
                if (i == play.round && k % 2 == 0) {
                    continue;                   // the guide is dotted: it is to be followed, not yet cut
                }
                line(g, cx + Math.round(play.strokes[i][k - 1][0]), cy + Math.round(play.strokes[i][k - 1][1]),
                    cx + Math.round(play.strokes[i][k][0]), cy + Math.round(play.strokes[i][k][1]), thick, c);
            }
        }
        // the player's graver line in this stroke: gold when fine, ink when near, crisp white scratch when off-line
        boolean offLineNow = false;
        for (int[] p : trail) {
            if (p[3] != play.round) {
                continue;
            }
            int c = p[2] == 2 ? GOLD : p[2] == 1 ? lighter(color, 0.2f) : 0xFFF2F2F2;
            g.fill(cx + p[0] - 1, cy + p[1] - 1, cx + p[0] + 2, cy + p[1] + 2, c);
            offLineNow = (p[2] == 0);
        }
        if (play.round < play.strokes.length) {
            boolean waiting = ticks < play.pauseUntil || !play.engraveArmed;
            float d = waiting ? 0 : Mth.lerp(partial, play.prevBead, play.bead);
            float[] at = play.along(play.round, d);
            int bx = cx + Math.round(at[0]);
            int by = cy + Math.round(at[1]);
            int tol = Math.round(play.engraveTol());
            ring(g, bx, by, tol, 1, waiting ? 0x90FFFFFF : 0x80FFF0B0);
            ring(g, bx, by, Math.max(2, tol / 2), 1, 0xA0FFC83C);
            float pulse = 0.5f + 0.5f * Mth.sin(t * 0.6f);
            disc(g, bx, by, 3 + Math.round(pulse), lighter(color, 0.5f));
            disc(g, bx, by, 2, 0xFFFFFFFF);
            if (waiting) {
                // where the stroke goes: a small arrow along its first steps
                float[] ahead = play.along(play.round, 18);
                line(g, bx, by, cx + Math.round(ahead[0]), cy + Math.round(ahead[1]), 1, 0xFF3A7A2A);
                g.drawCenteredString(font, Component.translatable("screen.mod_template.craft.engrave.ready"), cx, cy + ph + 6, 0xFF3A7A2A);
            } else if (!play.held) {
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

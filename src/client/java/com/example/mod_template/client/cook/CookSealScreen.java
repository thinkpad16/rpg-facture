package com.example.mod_template.client.cook;

import com.example.mod_template.client.smith.ForgePixels;
import com.example.mod_template.cook.CookSeal;
import com.example.mod_template.smith.LegendFinale;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The cook's Seal of Legend: the legendary dish drawn large, and on it the two phases of
 * {@link LegendFinale} (as on the anvil). Runes light up one by one on the dish; once they are dark, click them in the
 * same order. Then sparks: click each as its closing ring meets the frame. Every miss cracks one of the gold seals at
 * the top. The seal cannot be closed half-way, and it ends by itself if nothing is clicked.
 */
public final class CookSealScreen extends Screen {

    private static final int RUNE_SOCKET = 0xFF6A3CC8;
    private static final int RUNE_LIT = 0xFFF0E4FF;
    private static final int RUNE_GLOW = 0x88A070FF;
    private static final int[] SCORE = {0xFFC84640, 0xFFC88C42, 0xFFE2DFD8, 0xFFFFD048};

    private final CookSeal.Start start;
    private final ItemStack dish;
    private final LegendFinale.Spec spec;
    private final LegendFinale.Run run;
    /** The dish's pixels (16 across by default) and the rune and spark places on them, in pixel units. */
    private final int gridW;
    private final int gridH;
    private final float[][] runes;
    private final float[][] sparks;
    private int ticks;
    private int lastRuneCued = -1;
    private int lastSparkCued = -1;
    private int strayAt = -100;
    private int sentAt = -1;
    private int grade = -1;
    /** What is won and what is lost, told before the runes light up; a click starts them. */
    private boolean intro = true;

    public CookSealScreen(CookSeal.Start start) {
        super(Component.translatable("screen.mod_template.cook_seal"));
        this.start = start;
        this.dish = new ItemStack(BuiltInRegistries.ITEM.get(start.item()));
        this.spec = cookSpec(start.ease());
        LegendFinale.Plan plan = LegendFinale.plan(spec, start.seed());
        this.run = new LegendFinale.Run(spec, plan, 0);
        ForgePixels.Picture pic = ForgePixels.picture(dish.getItem());
        this.gridW = pic == null ? 16 : pic.w();
        this.gridH = pic == null ? 16 : pic.h();
        this.runes = places(pic, plan.memUs(), plan.memVs());
        this.sparks = places(pic, plan.osuUs(), plan.osuVs());
    }

    /**
     * The cook's seal is shorter and kinder than the smith's: 4 runes and 8 sparks (about 15 seconds), the hit
     * windows a little wider; a high cook level ({@code ease}) slows it down a little more.
     */
    private static LegendFinale.Spec cookSpec(float ease) {
        double e = Math.max(0, Math.min(0.5, ease));
        float k = 1f + (float) e * 0.22f;
        return new LegendFinale.Spec(4, (int) Math.round(16 * (1 + e * 0.25)), 5, (int) Math.round(200 * (1 + e * 0.25)),
            8, (int) Math.round(12 * (1 + e * 0.16)), (int) Math.round(21 * (1 + e * 0.16)),
            Math.round(4.2f * k * 10) / 10f, Math.round(7.8f * k * 10) / 10f, Math.round(12f * k * 10) / 10f, 4, 8);
    }

    /** The plan's places on the dish, moved onto its nearest drawn pixel, each its own. */
    private float[][] places(@Nullable ForgePixels.Picture pic, float[] us, float[] vs) {
        float[][] out = new float[us.length][2];
        List<Integer> used = new ArrayList<>();
        for (int i = 0; i < us.length; i++) {
            float x = us[i] * gridW;
            float y = vs[i] * gridH;
            if (pic != null) {
                int best = -1;
                float bestD = Float.MAX_VALUE;
                for (int p = 0; p < gridW * gridH; p++) {
                    if (!pic.solid(p % gridW, p / gridW) || used.contains(p)) {
                        continue;
                    }
                    float d = (float) Math.hypot(p % gridW + 0.5f - x, p / gridW + 0.5f - y);
                    if (d < bestD) {
                        bestD = d;
                        best = p;
                    }
                }
                if (best >= 0) {
                    used.add(best);
                    x = best % gridW + 0.5f;
                    y = best / gridW + 0.5f;
                }
            }
            out[i][0] = x;
            out[i][1] = y;
        }
        return out;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return intro; // once the runes light up the seal is played to the end
    }

    private float scale() {
        return Math.max(4f, Math.min(width, height) * 0.62f / Math.max(gridW, gridH));
    }

    private float originX() {
        return width / 2f - gridW * scale() / 2f;
    }

    private float originY() {
        return height / 2f - gridH * scale() / 2f + 8;
    }

    private float now(float partial) {
        return ticks + partial;
    }

    @Override
    public void tick() {
        if (intro) {
            return;
        }
        ticks++;
        if (sentAt >= 0) {
            if (ticks - sentAt > 36) {
                onClose();
            }
            return;
        }
        run.expire(ticks);
        for (int i = 0; i < spec.memoryCount(); i++) {
            if (i > lastRuneCued && ticks >= LegendFinale.memoryShowStart(spec, run.start(), i)) {
                lastRuneCued = i;
                play(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f + 0.1f * i);
            }
        }
        if (run.phase() == LegendFinale.PHASE_OSU) {
            int node = run.nextOsuNode();
            if (node > lastSparkCued && ticks >= LegendFinale.osuAppear(run.plan(), run.memoryDoneAt(), node)) {
                lastSparkCued = node;
                play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
            }
        }
        if (run.finished()) {
            grade = LegendFinale.strictGrade(run.performance(), run.misclicks(), spec.maxSeals());
            sentAt = ticks;
            ClientPlayNetworking.send(new CookSeal.Result(start.item(), grade));
            play(grade >= 2 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.GLASS_BREAK, grade >= 2 ? 1.4f : 0.8f);
        }
    }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(sound, 0.8f, pitch);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (sentAt >= 0 || button != 0) {
            return true;
        }
        if (intro) {
            intro = false;
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f);
            return true;
        }
        float s = scale();
        float px = (float) (mx - originX()) / s;
        float py = (float) (my - originY()) / s;
        float at = now(0);
        int result;
        if (run.phase() == LegendFinale.PHASE_OSU) {
            int node = run.nextOsuNode();
            boolean on = node >= 0 && Math.hypot(px - sparks[node][0], py - sparks[node][1]) <= 1.9f;
            result = run.clickOsu(on ? node : -1, at);
        } else {
            int rune = -1;
            float best = 1.6f;
            for (int i = 0; i < runes.length; i++) {
                float d = (float) Math.hypot(px - runes[i][0], py - runes[i][1]);
                if (d < best) {
                    best = d;
                    rune = i;
                }
            }
            result = run.clickMemory(rune, at);
        }
        if (result == LegendFinale.RESULT_STRAY) {
            strayAt = ticks;
            play(SoundEvents.CHAIN_BREAK, 0.7f);
        } else if (result >= 0) {
            play(result >= 3 ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f + 0.2f * result);
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        float t = now(partial);
        float s = scale();
        float ox = originX();
        float oy = originY();
        // a golden plate under the dish, breathing
        float breathe = 0.5f + 0.5f * Mth.sin(t * 0.2f);
        int pad = Math.round(s * 1.5f);
        g.fill(Math.round(ox) - pad, Math.round(oy) - pad, Math.round(ox + gridW * s) + pad, Math.round(oy + gridH * s) + pad,
            argb(0x60 + Math.round(0x30 * breathe), 0x3A2A10));
        if (ticks - strayAt < 6) {
            g.fill(0, 0, width, height, argb(Math.round(0x50 * (1 - (ticks - strayAt) / 6f)), 0xC02020));
        }
        // the dish
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(gridW * s / 16f, gridH * s / 16f, 1);
        g.renderItem(dish, 0, 0);
        g.pose().popPose();

        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        if (intro) {
            drawRules(g);
            g.pose().popPose();
            return;
        }
        if (run.phase() == LegendFinale.PHASE_MEMORY_SHOW || run.phase() == LegendFinale.PHASE_MEMORY_INPUT) {
            drawRunes(g, t, s, ox, oy, breathe);
        } else {
            drawSparks(g, t, s, ox, oy);
        }
        drawSeals(g);
        // the phase's name and its hint
        Component title;
        Component hint;
        if (sentAt >= 0) {
            title = Component.translatable(grade >= 3 ? "screen.mod_template.cook_seal.won"
                    : grade == 2 ? "screen.mod_template.cook_seal.half" : "screen.mod_template.cook_seal.lost")
                .withStyle(grade >= 2 ? ChatFormatting.GOLD : ChatFormatting.RED);
            hint = Component.empty();
        } else if (run.phase() == LegendFinale.PHASE_OSU) {
            title = Component.translatable("screen.mod_template.cook_seal.sparks").withStyle(ChatFormatting.GOLD);
            hint = Component.translatable("screen.mod_template.cook_seal.sparks.hint").withStyle(ChatFormatting.GRAY);
        } else {
            boolean recall = t >= LegendFinale.memoryInputStart(spec, run.start());
            title = Component.translatable("screen.mod_template.cook_seal.runes").withStyle(ChatFormatting.LIGHT_PURPLE);
            hint = Component.translatable(recall ? "screen.mod_template.cook_seal.runes.recall" : "screen.mod_template.cook_seal.runes.watch")
                .withStyle(ChatFormatting.GRAY);
        }
        if (sentAt < 0 && run.phase() == LegendFinale.PHASE_MEMORY_SHOW) {
            g.drawCenteredString(font, Component.translatable("screen.mod_template.cook_seal.share"), width / 2, 46, 0xFFC8B890);
        }
        g.drawCenteredString(font, this.title, width / 2, 10, 0xFFE8C060);
        g.drawCenteredString(font, title, width / 2, 34, 0xFFFFFFFF);
        g.drawCenteredString(font, hint, width / 2, Math.round(oy + gridH * s) + pad + 8, 0xFFFFFFFF);
        g.pose().popPose();
    }

    private void drawRules(GuiGraphics g) {
        int w = Math.min(width - 20, 300);
        int x0 = width / 2 - w / 2;
        java.util.List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
        for (String key : new String[] {"share", "runes.watch", "sparks.hint", "later"}) {
            lines.addAll(font.split(Component.translatable("screen.mod_template.cook_seal." + key), w - 16));
        }
        int h = 42 + lines.size() * 11;
        int y = Math.max(4, height / 2 - h / 2);
        g.fill(x0 - 1, y - 1, x0 + w + 1, y + h + 1, 0xFFC89838);
        g.fill(x0, y, x0 + w, y + h, 0xF41A1208);
        g.drawCenteredString(font, this.title, width / 2, y + 8, 0xFFE8C060);
        int yy = y + 23;
        for (var line : lines) {
            g.drawCenteredString(font, line, width / 2, yy, 0xFFE8DCC0);
            yy += 11;
        }
        g.drawCenteredString(font, Component.translatable("screen.mod_template.cook_seal.start"), width / 2, yy + 4, 0xFF9CDC78);
    }

    private void drawRunes(GuiGraphics g, float t, float s, float ox, float oy, float breathe) {
        int[] scores = run.memoryScores();
        boolean recall = t >= LegendFinale.memoryInputStart(spec, run.start());
        int lit = -1;
        for (int i = 0; i < spec.memoryCount(); i++) {
            if (t >= LegendFinale.memoryShowStart(spec, run.start(), i) && t < LegendFinale.memoryShowEnd(spec, run.start(), i)) {
                lit = i;
            }
        }
        for (int i = 0; i < runes.length; i++) {
            float cx = ox + runes[i][0] * s;
            float cy = oy + runes[i][1] * s;
            float r = s * 0.55f;
            if (i == lit) {
                square(g, cx, cy, s * 1.6f, RUNE_GLOW);
                square(g, cx, cy, r * 1.2f, RUNE_LIT);
            } else if (scores[i] >= 0) {
                square(g, cx, cy, r, SCORE[scores[i]]);
            } else {
                int c = recall ? lerp(RUNE_SOCKET, 0xFFB890FF, 0.55f * breathe) : RUNE_SOCKET;
                frame(g, cx, cy, r + 1, 0xFF1A1030);
                square(g, cx, cy, r, c);
            }
        }
    }

    private void drawSparks(GuiGraphics g, float t, float s, float ox, float oy) {
        int[] scores = run.osuScores();
        for (int i = 0; i < sparks.length; i++) {
            if (scores[i] >= 0) {
                square(g, ox + sparks[i][0] * s, oy + sparks[i][1] * s, s * 0.35f, SCORE[scores[i]]);
            }
        }
        int node = run.nextOsuNode();
        if (node < 0 || run.memoryDoneAt() < 0) {
            return;
        }
        double appear = LegendFinale.osuAppear(run.plan(), run.memoryDoneAt(), node);
        if (node + 1 < sparks.length) {
            frame(g, ox + sparks[node + 1][0] * s, oy + sparks[node + 1][1] * s, s * 0.7f, 0x907A6430);
        }
        if (t < appear) {
            return;
        }
        float cx = ox + sparks[node][0] * s;
        float cy = oy + sparks[node][1] * s;
        float target = s * 0.9f;
        // the ring closes from far out onto the frame at the ideal moment, then on into the heart
        float k = (float) ((t - appear) / spec.osuApproachTicks());
        float ring = k <= 1 ? target + target * 2.5f * (1 - k) : target * Math.max(0, 1 - (k - 1) * 2.5f);
        boolean core = Math.abs(k - 1) * spec.osuApproachTicks() <= spec.osuPerfect();
        square(g, cx, cy, target, core ? 0xC856E878 : 0xA0388050);
        frame(g, cx, cy, target, core ? 0xFFFFF8C8 : 0xFFD8B848);
        square(g, cx, cy, s * 0.3f, 0xFFFFFFFF);
        frame(g, cx, cy, ring, k > 1 ? 0xFFE85A34 : 0xFFFFE070);
        g.drawCenteredString(font, String.valueOf(node + 1), Math.round(cx), Math.round(cy - target - 11), 0xFFFFE8A0);
    }

    private void drawSeals(GuiGraphics g) {
        int n = spec.maxSeals();
        int cracked = Math.min(n, run.misclicks());
        int size = 7;
        int x0 = width / 2 - (n * (size + 5)) / 2;
        for (int i = 0; i < n; i++) {
            int x = x0 + i * (size + 5);
            boolean whole = i < n - cracked;
            g.fill(x - 1, 21, x + size + 1, 23 + size, 0xFF1A1208);
            g.fill(x, 22, x + size, 22 + size, whole ? 0xFFFFC838 : 0xFFB02820);
        }
    }

    private static void square(GuiGraphics g, float cx, float cy, float r, int colour) {
        g.fill(Math.round(cx - r), Math.round(cy - r), Math.round(cx + r), Math.round(cy + r), colour);
    }

    private static void frame(GuiGraphics g, float cx, float cy, float r, int colour) {
        int x0 = Math.round(cx - r);
        int y0 = Math.round(cy - r);
        int x1 = Math.round(cx + r);
        int y1 = Math.round(cy + r);
        g.fill(x0, y0, x1, y0 + 1, colour);
        g.fill(x0, y1 - 1, x1, y1, colour);
        g.fill(x0, y0, x0 + 1, y1, colour);
        g.fill(x1 - 1, y0, x1, y1, colour);
    }

    private static int argb(int a, int rgb) {
        return (Mth.clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int lerp(int a, int b, float k) {
        int r = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 0xFF;
            int cb = (b >>> sh) & 0xFF;
            r |= Math.round(ca + (cb - ca) * k) << sh;
        }
        return r;
    }
}
